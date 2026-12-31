package com.amil.treblewave.data.repository

import android.content.Context
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.local.HomeFeedCache
import com.amil.treblewave.data.local.OfflineLyricsStore
import com.amil.treblewave.data.local.dao.ArtistDao
import com.amil.treblewave.data.local.dao.PlaylistDao
import com.amil.treblewave.data.local.dao.TrackDao
import com.amil.treblewave.data.local.entity.ArtistEntity
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.local.entity.TrackEntity
import com.amil.treblewave.data.local.entity.toEntity
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.ExportedLocalPlaylist
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.remote.InnerTubeClient
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.data.remote.LyricsFetcher
import com.amil.treblewave.data.remote.SongInfoParser
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.HomeFeed
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.RelatedContent
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.SearchResults
import com.amil.treblewave.domain.model.SearchTopResult
import com.amil.treblewave.domain.model.SongInfo
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import com.amil.treblewave.media.ArtworkLoader
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class LibrarySyncSummary(
    val likedSongsCount: Int,
    val playlistsCount: Int,
    val albumsCount: Int,
    val artistsCount: Int = 0
)

data class ListeningHistoryEntry(
    val track: Track,
    val playedAtEpochMs: Long,
    val remoteBucketLabel: String? = null
)

class MusicRepository(
    context: Context,
    private val innerTubeClient: InnerTubeClient,
    private val authManager: AuthManager,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val artistDao: ArtistDao,
    private val appPreferences: AppPreferences,
    private val lyricsFetcher: LyricsFetcher,
    private val streamResolver: StreamResolver? = null,
    private val artworkLoader: ArtworkLoader? = null,
    private val offlineLyricsStore: OfflineLyricsStore? = null,
    private val onAutoDownloadTracks: ((List<Track>) -> Unit)? = null,
    private val onTrackLikeChanged: ((Track, Boolean) -> Unit)? = null
) {

    private val appContext = context.applicationContext

    private val recentPrefs = appContext
        .getSharedPreferences(RECENT_PREFS_NAME, Context.MODE_PRIVATE)

    private val _recentVideoIds = MutableStateFlow(loadRecentVideoIds())
    val recentVideoIds: StateFlow<List<String>> = _recentVideoIds.asStateFlow()

    private val _recentSearches = MutableStateFlow(loadRecentSearches())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _playlistLastListened = MutableStateFlow(loadPlaylistLastListened())
    val playlistLastListened: StateFlow<Map<String, Long>> = _playlistLastListened.asStateFlow()

    private val _playHistoryRecords = MutableStateFlow(loadPlayHistoryRecords())
    val playHistoryRecords: StateFlow<List<Pair<String, Long>>> = _playHistoryRecords.asStateFlow()

    private val historySyncScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    @Volatile
    private var lastHistoryReportedVideoId: String? = null
    @Volatile
    private var lastHistoryReportedAtMs: Long = 0L

    // Caches each visited artist's own album/single IDs & normalized titles so "Featured on -> Show all"
    // strictly excludes the artist's own discography without an extra artist browse call.
    private val artistOwnDiscographyCache = ConcurrentHashMap<String, Pair<Set<String>, Set<String>>>()
    private val songInfoCache = ConcurrentHashMap<String, SongInfo>()
    private val homeRefreshCounter = java.util.concurrent.atomic.AtomicInteger(0)
    private val lastSeenCommunityIds = ConcurrentHashMap.newKeySet<String>()
    private val lastSeenFeaturedIds = ConcurrentHashMap.newKeySet<String>()
    private val lastSeenMixIds = ConcurrentHashMap.newKeySet<String>()

    private fun accountCacheKey(): String {
        val state = authManager.authState.value
        return if (state is AuthState.SignedIn) {
            "signed_in_${state.sapisid.take(12)}"
        } else {
            "signed_out"
        }
    }

    private fun loadRecentVideoIds(): List<String> {
        val raw = recentPrefs.getString(KEY_RECENT_VIDEO_IDS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun loadRecentSearches(): List<String> {
        val raw = recentPrefs.getString(KEY_RECENT_SEARCHES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun loadPlaylistLastListened(): Map<String, Long> {
        val raw = recentPrefs.getString(KEY_PLAYLIST_LAST_LISTENED, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, Long>()
        for (entry in raw.split(",")) {
            val idx = entry.indexOf(':')
            if (idx > 0) {
                val id = entry.substring(0, idx).trim()
                val ts = entry.substring(idx + 1).trim().toLongOrNull()
                if (id.isNotEmpty() && ts != null && ts > 0L) {
                    result[id] = ts
                }
            }
        }
        return result
    }

    fun recordPlaylistListened(playlistId: String) {
        val cleanId = playlistId.trim()
        if (cleanId.isEmpty()) return
        val now = System.currentTimeMillis()
        val updated = _playlistLastListened.value.toMutableMap()
        updated[cleanId] = now
        val normalized = cleanId.removePrefix("VL")
        if (normalized != cleanId) {
            updated[normalized] = now
        }
        _playlistLastListened.value = updated
        val serialized = updated.entries
            .sortedByDescending { it.value }
            .take(200)
            .joinToString(",") { "${it.key}:${it.value}" }
        recentPrefs.edit().putString(KEY_PLAYLIST_LAST_LISTENED, serialized).apply()
    }

    fun addRecentSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        val updated = (listOf(cleaned) + _recentSearches.value.filterNot { it.equals(cleaned, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        _recentSearches.value = updated
        recentPrefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString("\n")).apply()
    }

    fun removeRecentSearch(query: String) {
        val updated = _recentSearches.value.filterNot { it.equals(query.trim(), ignoreCase = true) }
        _recentSearches.value = updated
        recentPrefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString("\n")).apply()
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        recentPrefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchSearchSuggestions(query: String): Result<List<String>> = runCatchingCancellable {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@runCatchingCancellable emptyList()
        val root = innerTubeClient.getSearchSuggestions(trimmed, includeAuth = false)
        InnerTubeParser.parseSearchSuggestions(root)
    }

    private fun loadPlayHistoryRecords(): List<Pair<String, Long>> {
        val raw = recentPrefs.getString(KEY_PLAY_HISTORY_LOG, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { token ->
            val parts = token.split("|")
            val vid = parts.getOrNull(0)?.trim().orEmpty()
            val ts = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: return@mapNotNull null
            if (vid.isNotEmpty() && ts > 0L) vid to ts else null
        }.take(MAX_HISTORY_RECORDS)
    }

    suspend fun recordRecentTrack(track: Track) {
        if (track.isLocalFile) return
        saveTrack(track)
        val now = System.currentTimeMillis()
        val updated = (listOf(track.videoId) + _recentVideoIds.value)
            .distinct()
            .take(MAX_RECENT_TRACKS)
        _recentVideoIds.value = updated

        val currentHistory = _playHistoryRecords.value
        val latest = currentHistory.firstOrNull()
        val updatedHistory = if (latest != null && latest.first == track.videoId && (now - latest.second) < 5 * 60_000L) {
            listOf(track.videoId to now) + currentHistory.drop(1)
        } else {
            (listOf(track.videoId to now) + currentHistory).take(MAX_HISTORY_RECORDS)
        }
        _playHistoryRecords.value = updatedHistory

        recentPrefs.edit()
            .putString(KEY_RECENT_VIDEO_IDS, updated.joinToString(","))
            .putString(
                KEY_PLAY_HISTORY_LOG,
                updatedHistory.joinToString(",") { "${it.first}|${it.second}" }
            )
            .apply()

        // Sync listening history directly to YouTube Music (playbackTracking stats endpoint)
        if (authManager.isSignedIn && track.videoId.isNotBlank()) {
            val effectiveId = streamResolver?.getCachedAtvVideoId(track.videoId) ?: track.videoId
            val isDuplicateWindow = lastHistoryReportedVideoId == effectiveId &&
                (now - lastHistoryReportedAtMs) < 30_000L
            if (!isDuplicateWindow) {
                lastHistoryReportedVideoId = effectiveId
                lastHistoryReportedAtMs = now
                historySyncScope.launch {
                    runCatching {
                        innerTubeClient.reportPlaybackHistory(
                            videoId = effectiveId,
                            durationSeconds = track.durationSeconds
                        )
                    }
                }
            }
        }
    }

    suspend fun getLocalRecentTracks(): List<Track> {
        val ids = _recentVideoIds.value
        if (ids.isEmpty()) return emptyList()
        val byId = trackDao.getTracksByIds(ids).associateBy { it.videoId }
        return ids.mapNotNull { byId[it]?.toDomain() }
    }

    /**
     * Loads full listening history combining timestamped local plays (always available offline)
     * with remote YouTube Music `FEmusic_history` when signed in and online.
     */
    suspend fun fetchListeningHistory(): List<ListeningHistoryEntry> = withContext(Dispatchers.IO) {
        val localRecords = _playHistoryRecords.value
        val fallbackRecentIds = if (localRecords.isEmpty()) _recentVideoIds.value else emptyList()
        val allLocalIds = (localRecords.map { it.first } + fallbackRecentIds).distinct()
        val byId = if (allLocalIds.isNotEmpty()) {
            trackDao.getTracksByIds(allLocalIds).associateBy { it.videoId }
        } else {
            emptyMap()
        }

        val entries = mutableListOf<ListeningHistoryEntry>()
        val now = System.currentTimeMillis()
        if (localRecords.isNotEmpty()) {
            for ((vid, ts) in localRecords) {
                val track = byId[vid]?.toDomain() ?: continue
                entries.add(ListeningHistoryEntry(track = track, playedAtEpochMs = ts))
            }
        } else if (fallbackRecentIds.isNotEmpty()) {
            fallbackRecentIds.forEachIndexed { index, vid ->
                val track = byId[vid]?.toDomain() ?: return@forEachIndexed
                entries.add(ListeningHistoryEntry(track = track, playedAtEpochMs = now - index * 60_000L))
            }
        }

        if (authManager.isSignedIn) {
            runCatchingCancellable {
                val root = innerTubeClient.browse("FEmusic_history", includeAuth = true)
                val remoteTracks = mergeWithLocalState(InnerTubeParser.parseBrowseTracks(root))
                if (remoteTracks.isNotEmpty()) {
                    val existingLocalTodayIds = entries
                        .filter { now - it.playedAtEpochMs < 24 * 60 * 60 * 1000L }
                        .mapTo(mutableSetOf()) { it.track.videoId }
                    remoteTracks.forEachIndexed { idx, track ->
                        if (track.videoId !in existingLocalTodayIds) {
                            // Spread remote history smoothly below local plays if timestamps aren't local
                            val syntheticTs = (entries.lastOrNull()?.playedAtEpochMs ?: now) - (idx + 1) * 180_000L
                            entries.add(
                                ListeningHistoryEntry(
                                    track = track,
                                    playedAtEpochMs = syntheticTs.coerceAtLeast(1L)
                                )
                            )
                        }
                    }
                }
            }
        }

        entries.sortedByDescending { it.playedAtEpochMs }
    }

    /**
     * Loads the last persisted [HomeFeed] snapshot from local app storage so the Home screen
     * displays immediately on launch while a fresh feed loads silently in the background.
     */
    suspend fun loadCachedHomeFeed(): HomeFeed? = withContext(Dispatchers.IO) {
        val cached = HomeFeedCache.load(appContext, accountCacheKey()) ?: return@withContext null
        val localRecents = getLocalRecentTracks()
        val mergedRecents = if (localRecents.isNotEmpty()) {
            (localRecents + cached.recents).distinctBy { it.videoId }.take(20)
        } else {
            cached.recents.take(20)
        }
        cached.copy(recents = mergedRecents)
    }

    /**
     * Fetches the exact 11 YouTube Music Home sections:
     * 1. Recents
     * 2. New releases
     * 3. Top picks for you
     * 4. Your favourite artists
     * 5. Albums you might like
     * 6. Trendings for you
     * 7. From your library
     * 8. From the community
     * 9. Forgotten favorites
     * 10. Featured playlists
     * 11. Mixes for you
     */
    suspend fun fetchHomeFeed(
        selectedMood: HomeMoodChip? = null,
        forceRefresh: Boolean = false
    ): Result<HomeFeed> = runCatchingCancellable {
        if (authManager.isSignedIn) {
            innerTubeClient.syncAuthenticatedSessionConfig()
        }
        val refreshCycle = if (forceRefresh) {
            homeRefreshCounter.incrementAndGet()
        } else {
            homeRefreshCounter.get()
        }
        if (selectedMood != null) {
            return@runCatchingCancellable fetchMoodFilteredHomeFeed(selectedMood, forceRefresh = forceRefresh, refreshCycle = refreshCycle)
        }
        coroutineScope {
            val isSignedIn = authManager.isSignedIn
            val homePagesDeferred = async {
                fetchMultiPageHomeEntities(maxContinuationPages = if (forceRefresh) 4 else 2)
            }
            val newReleasesDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(
                        InnerTubeClient.BROWSE_NEW_RELEASES_ALBUMS,
                        includeAuth = isSignedIn
                    )
                    InnerTubeParser.parseBrowseMixedEntities(root)
                }.getOrDefault(InnerTubeParser.BrowseEntities())
            }
            val exploreDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_EXPLORE, includeAuth = isSignedIn)
                    InnerTubeParser.parseBrowseMixedEntities(root)
                }.getOrDefault(InnerTubeParser.BrowseEntities())
            }
            val chartsDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_CHARTS, includeAuth = isSignedIn)
                    InnerTubeParser.parseBrowseMixedEntities(root)
                }.getOrDefault(InnerTubeParser.BrowseEntities())
            }
            val historyDeferred = async {
                if (isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_HISTORY)
                        InnerTubeParser.parseBrowseMixedEntities(root)
                    }.getOrDefault(InnerTubeParser.BrowseEntities())
                } else {
                    InnerTubeParser.BrowseEntities()
                }
            }
            val likedSongsDeferred = async {
                if (isSignedIn) {
                    val primary = runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS)
                        InnerTubeParser.parseBrowseMixedEntities(root)
                    }.getOrDefault(InnerTubeParser.BrowseEntities())
                    if (primary.tracks.isNotEmpty()) {
                        primary
                    } else {
                        runCatching {
                            val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS_FALLBACK)
                            InnerTubeParser.parseBrowseMixedEntities(root)
                        }.getOrDefault(InnerTubeParser.BrowseEntities())
                    }
                } else {
                    InnerTubeParser.BrowseEntities()
                }
            }
            // Fetch user's own subscribed/library artists in parallel (never global charts!)
            val likedSubsArtistsDeferred = async {
                if (isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_ARTISTS_SUBSCRIPTIONS)
                        InnerTubeParser.parseBrowseMixedEntities(root).artists
                    }.getOrDefault(emptyList())
                } else emptyList()
            }
            val corpusArtistsDeferred = async {
                if (isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_ARTISTS)
                        InnerTubeParser.parseBrowseMixedEntities(root).artists
                    }.getOrDefault(emptyList())
                } else emptyList()
            }
            val trackedArtistsDeferred = async {
                if (isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse("FEmusic_tracked_artists")
                        InnerTubeParser.parseBrowseMixedEntities(root).artists
                    }.getOrDefault(emptyList())
                } else emptyList()
            }
            val likedAlbumsDeferred = async {
                if (isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_ALBUMS)
                        InnerTubeParser.parseBrowsePlaylists(root, isAlbum = true)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            val likedPlaylistsDeferred = async {
                if (isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_PLAYLISTS)
                        InnerTubeParser.parseBrowsePlaylists(root, isAlbum = false)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

            val home = homePagesDeferred.await()
            val newReleasesBrowse = newReleasesDeferred.await()
            val explore = exploreDeferred.await()
            val charts = chartsDeferred.await()
            val history = historyDeferred.await()
            val liked = likedSongsDeferred.await()
            val localSubscribedArtists = artistDao.getSubscribedArtists().map(ArtistEntity::toDomain)
            val remoteLikedArtists = (
                likedSubsArtistsDeferred.await() +
                    trackedArtistsDeferred.await() +
                    corpusArtistsDeferred.await() +
                    localSubscribedArtists
                ).distinctBy { it.artistId }
            val remoteLikedAlbums = likedAlbumsDeferred.await()
            val remoteLikedPlaylists = likedPlaylistsDeferred.await()

            val localRecents = getLocalRecentTracks()
            val homeShelves = home.shelves
            val allShelves = home.shelves + explore.shelves + charts.shelves

            fun homeShelvesMatching(vararg keywords: String): List<InnerTubeParser.ParsedHomeShelf> {
                return homeShelves.filter { shelf ->
                    val t = shelf.title.lowercase()
                    keywords.any { kw -> t.contains(kw) }
                }
            }

            fun shelvesMatching(vararg keywords: String): List<InnerTubeParser.ParsedHomeShelf> {
                return allShelves.filter { shelf ->
                    val t = shelf.title.lowercase()
                    keywords.any { kw -> t.contains(kw) }
                }
            }

            val allRemoteTracks = (
                history.tracks +
                    home.tracks +
                    explore.tracks +
                    charts.tracks +
                    liked.tracks
                ).distinctBy { it.videoId }
            val mergedRemoteTracks = mergeWithLocalState(allRemoteTracks)
            if (mergedRemoteTracks.isNotEmpty()) {
                upsertTracksPreservingTimestamps(mergedRemoteTracks)
            }
            val mergedById = mergedRemoteTracks.associateBy { it.videoId }
            fun resolveTrack(t: Track): Track = mergedById[t.videoId] ?: t

            val resolvedHistoryTracks = history.tracks.map(::resolveTrack)
            val resolvedHomeTracks = home.tracks.map(::resolveTrack)
            val resolvedExploreTracks = explore.tracks.map(::resolveTrack)
            val resolvedChartsTracks = charts.tracks.map(::resolveTrack)
            val resolvedLikedTracks = liked.tracks.map(::resolveTrack)

            // 1. Recents (Listen again shelf + local recents + YouTube Music listening history)
            val listenAgainTracks = homeShelvesMatching("listen again", "recent", "speed dial")
                .flatMap { it.tracks }
                .map(::resolveTrack)
            val recents = (localRecents + listenAgainTracks + resolvedHistoryTracks + resolvedLikedTracks.take(6) + resolvedHomeTracks)
                .distinctBy { it.videoId }
                .take(20)

            // 2. New releases (Strictly genuine new releases from FEmusic_new_releases_albums + explicit
            //    "New releases" / "New albums & singles" shelves; never old albums from 2006/2014!)
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val minRecentReleaseYear = currentYear - 1
            fun isGenuineNewRelease(item: Playlist): Boolean {
                val sub = item.subtitle.orEmpty()
                val foundYear = RELEASE_YEAR_REGEX.find(sub)?.value?.toIntOrNull()
                return foundYear == null || foundYear >= minRecentReleaseYear
            }
            val explicitNewReleaseShelves = (home.shelves + explore.shelves).filter { shelf ->
                val t = shelf.title.lowercase()
                t.contains("new release") || t.contains("new album") || t.contains("new single")
            }
            val newReleases = mergeAlbumLists(
                newReleasesBrowse.albums.filter(::isGenuineNewRelease),
                explicitNewReleaseShelves
                    .flatMap { it.albums }
                    .filter(::isGenuineNewRelease)
            ).distinctBy { it.playlistId }.take(16)

            // 3. Top picks for you (Quick picks / Top picks shelves + personalized home tracks)
            val topFourRecentIds = recents.take(4).map { it.videoId }.toSet()
            val shelfQuickPicks = homeShelvesMatching("quick pick", "top pick", "pick", "recommended song")
                .flatMap { it.tracks }
                .map(::resolveTrack)
            val topPicksCandidates = (shelfQuickPicks + resolvedHomeTracks + resolvedHistoryTracks + resolvedLikedTracks)
                .distinctBy { it.videoId }
            val topPicks = (
                topPicksCandidates.filter { it.videoId !in topFourRecentIds } +
                    topPicksCandidates.filter { it.videoId in topFourRecentIds }
                ).distinctBy { it.videoId }.take(16)

            // Extract user's actual listened artists (prioritizing local plays, history, liked songs, Listen Again)
            val personalListeningTracks = localRecents + resolvedHistoryTracks + resolvedLikedTracks + listenAgainTracks
            val topTasteArtistNames = extractTopArtistNames(
                tracks = personalListeningTracks.ifEmpty { resolvedHomeTracks },
                limit = 10
            )
            val topTasteRank = topTasteArtistNames
                .mapIndexed { idx, name -> name.lowercase() to idx }
                .toMap()

            // 4. Your favourite artists — STRICTLY from the user's own listening history, liked songs,
            //    subscribed/library artists, and personal home artist shelves (NEVER global charts!)
            val personalHomeArtists = homeShelves
                .filter { shelf ->
                    val t = shelf.title.lowercase()
                    (t.contains("your fav") || t.contains("artists you") || t.contains("from your library") || t.contains("listen again")) &&
                        !t.contains("top artist") &&
                        !t.contains("chart")
                }
                .flatMap { it.artists }

            val candidateKnownArtists = (remoteLikedArtists + personalHomeArtists)
                .distinctBy { it.artistId }

            // Sort known artists so artists the user actually listens to most come first
            val rankedKnownArtists = candidateKnownArtists.sortedBy { artist ->
                topTasteRank[artist.name.lowercase()] ?: Int.MAX_VALUE
            }

            // Prepare any sparse Wave-2 lookups to run CONCURRENTLY in one single wave
            val existingKnownNamesLower = rankedKnownArtists.map { it.name.lowercase() }.toSet()
            val missingTasteArtistNames = topTasteArtistNames
                .filter { it.lowercase() !in existingKnownNamesLower }
                .take(if (rankedKnownArtists.size < 6) 6 else 4)

            val newReleaseIds = newReleases.map { it.playlistId }.toSet()
            val shelfRecommendedAlbums = homeShelvesMatching("album for you", "albums you might", "recommended album", "similar to")
                .flatMap { it.albums }
            val initialRecommendedAlbums = mergeAlbumLists(
                shelfRecommendedAlbums +
                    home.albums.filter { it.playlistId !in newReleaseIds } +
                    history.referencedAlbums +
                    liked.referencedAlbums,
                home.referencedAlbums
            )

            val communityShelfItems = shelvesMatching("community")
                .flatMap { it.playlists + it.albums }
                .distinctBy { it.playlistId }

            // Wave 2: All supplemental lookups run in parallel (bounded to a single round-trip!)
            val wave2ArtistsDeferred = missingTasteArtistNames.map { artistName ->
                async {
                    runCatching {
                        val root = innerTubeClient.search(
                            artistName,
                            params = InnerTubeClient.ARTISTS_SEARCH_PARAMS
                        )
                        InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ARTISTS)
                            .artists
                            .firstOrNull { candidate ->
                                candidate.name.equals(artistName, ignoreCase = true) ||
                                    candidate.name.contains(artistName, ignoreCase = true) ||
                                    artistName.contains(candidate.name, ignoreCase = true)
                            }
                            ?: InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ARTISTS)
                                .artists
                                .firstOrNull()
                    }.getOrNull()
                }
            }
            val wave2AlbumsDeferred = if (initialRecommendedAlbums.size < 8 && topTasteArtistNames.isNotEmpty()) {
                topTasteArtistNames.take(3).map { artistName ->
                    async {
                        runCatching {
                            val root = innerTubeClient.search(
                                artistName,
                                params = InnerTubeClient.ALBUMS_SEARCH_PARAMS
                            )
                            InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ALBUMS).albums.take(2)
                        }.getOrDefault(emptyList())
                    }
                }
            } else {
                emptyList()
            }
            val rotatingDiscoverySeeds = listOf(
                "top hits", "chill vibes", "indie", "hip hop", "pop",
                "late night", "throwback", "workout", "electronic", "acoustic"
            )
            val rotatedTasteArtists = if (topTasteArtistNames.isNotEmpty()) {
                topTasteArtistNames.indices.map { idx ->
                    topTasteArtistNames[(idx + refreshCycle) % topTasteArtistNames.size]
                }
            } else {
                emptyList()
            }
            val rotatingSeedA = rotatedTasteArtists.getOrNull(0)
                ?: rotatingDiscoverySeeds[refreshCycle % rotatingDiscoverySeeds.size]
            val rotatingSeedB = rotatedTasteArtists.getOrNull(1)
                ?: rotatingDiscoverySeeds[(refreshCycle + 3) % rotatingDiscoverySeeds.size]
            val rotatingSeedC = rotatedTasteArtists.getOrNull(2)
                ?: rotatingDiscoverySeeds[(refreshCycle + 6) % rotatingDiscoverySeeds.size]

            val wave2CommunityDeferred: kotlinx.coroutines.Deferred<List<Playlist>>? =
                if (forceRefresh || communityShelfItems.size < 6) {
                    async {
                        val communityQuery = if (refreshCycle % 2 == 0) {
                            "$rotatingSeedA playlist"
                        } else {
                            "$rotatingSeedB best songs playlist"
                        }
                        runCatching {
                            val root = innerTubeClient.search(
                                query = communityQuery,
                                params = InnerTubeClient.COMMUNITY_PLAYLISTS_SEARCH_PARAMS,
                                includeAuth = false
                            )
                            InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.COMMUNITY_PLAYLISTS).playlists
                        }.getOrDefault(emptyList())
                    }
                } else {
                    null
                }
            val wave2FeaturedDeferred: kotlinx.coroutines.Deferred<List<Playlist>>? =
                if (forceRefresh) {
                    async {
                        val featuredQuery = if (refreshCycle % 2 == 0) {
                            rotatingSeedB
                        } else {
                            rotatingDiscoverySeeds[(refreshCycle + 2) % rotatingDiscoverySeeds.size]
                        }
                        runCatching {
                            val root = innerTubeClient.search(
                                query = featuredQuery,
                                params = InnerTubeClient.FEATURED_PLAYLISTS_SEARCH_PARAMS,
                                includeAuth = false
                            )
                            val parsed = InnerTubeParser.parseSearchResults(
                                root,
                                filterHint = SearchFilter.FEATURED_PLAYLISTS
                            )
                            parsed.featuredPlaylists.ifEmpty { parsed.playlists }
                        }.getOrDefault(emptyList())
                    }
                } else {
                    null
                }
            val wave2MixesDeferred: kotlinx.coroutines.Deferred<List<Playlist>>? =
                if (forceRefresh) {
                    async {
                        val mixQuery = if (refreshCycle % 2 == 0) {
                            "$rotatingSeedC mix"
                        } else {
                            "$rotatingSeedA radio mix"
                        }
                        runCatching {
                            val root = innerTubeClient.search(
                                query = mixQuery,
                                params = InnerTubeClient.PLAYLISTS_SEARCH_PARAMS,
                                includeAuth = false
                            )
                            val parsed = InnerTubeParser.parseSearchResults(
                                root,
                                filterHint = SearchFilter.COMMUNITY_PLAYLISTS
                            )
                            (parsed.playlists + parsed.featuredPlaylists).distinctBy { it.playlistId }
                        }.getOrDefault(emptyList())
                    }
                } else {
                    null
                }
            val initialPodcasts = (
                shelvesMatching("podcast", "show").flatMap { it.podcasts } +
                    home.podcasts +
                    explore.podcasts
                ).distinctBy { it.playlistId }
            val wave2PodcastsDeferred: kotlinx.coroutines.Deferred<List<Playlist>>? = if (initialPodcasts.size < 6) {
                async {
                    val browsePodcasts = runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_PODCASTS, includeAuth = false)
                        InnerTubeParser.parseBrowseMixedEntities(root).podcasts
                    }.getOrDefault(emptyList())
                    if (browsePodcasts.isNotEmpty()) {
                        browsePodcasts
                    } else {
                        runCatching {
                            val root = innerTubeClient.search(
                                query = "podcast",
                                params = InnerTubeClient.PODCASTS_SEARCH_PARAMS,
                                includeAuth = false
                            )
                            InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.PODCASTS).podcasts
                        }.getOrDefault(emptyList())
                    }
                }
            } else {
                null
            }

            val lookedUpTasteArtists = wave2ArtistsDeferred.mapNotNull { it.await() }
            // Combine user's top listened artists first, then remaining subscribed/personal artists
            val favouriteArtists = (lookedUpTasteArtists + rankedKnownArtists)
                .distinctBy { it.artistId }
                .distinctBy { it.name.lowercase() }
                .sortedBy { artist ->
                    topTasteRank[artist.name.lowercase()] ?: Int.MAX_VALUE
                }
                .ifEmpty { home.artists.distinctBy { it.artistId } }
                .take(16)

            // 5. Albums you might like
            val extraAlbums = wave2AlbumsDeferred.flatMap { it.await() }
            val recommendedAlbums = mergeAlbumLists(initialRecommendedAlbums, extraAlbums)
                .distinctBy { it.playlistId }
                .take(16)

            // 6. Trendings for you (Trending shelves from Home / Explore / Charts)
            val trendingShelfTracks = shelvesMatching("trending", "top song", "chart", "hotlist", "viral")
                .flatMap { it.tracks }
                .map(::resolveTrack)
            val trendingsForYou = (trendingShelfTracks + resolvedChartsTracks + resolvedExploreTracks + resolvedHomeTracks.asReversed())
                .distinctBy { it.videoId }
                .take(16)

            // 7. From your library (Home "From your library" shelf + user's synced albums & playlists)
            val libraryShelfItems = homeShelvesMatching("from your library", "your library")
                .flatMap { it.albums + it.playlists }
            val fromYourLibrary = (libraryShelfItems + remoteLikedAlbums + remoteLikedPlaylists)
                .distinctBy { it.playlistId }
                .take(16)

            // 8. From the community (Home "From the community" shelf + fresh rotating YTM community playlists)
            val extraCommunity = wave2CommunityDeferred?.await().orEmpty()
            val fromTheCommunity = prioritizeFreshPlaylists(
                candidates = if (forceRefresh) extraCommunity + communityShelfItems else communityShelfItems + extraCommunity,
                previouslySeen = lastSeenCommunityIds,
                isRefresh = forceRefresh,
                limit = 16
            )

            // 9. Forgotten favorites (Home "Forgotten favorites" shelf + older history / liked tracks)
            val forgottenShelfTracks = homeShelvesMatching("forgotten", "throwback", "revisit", "back in")
                .flatMap { it.tracks }
                .map(::resolveTrack)
            val recentIdSet = recents.take(8).map { it.videoId }.toSet()
            val olderLikedAndHistory = (resolvedLikedTracks.drop(8).asReversed() + resolvedHistoryTracks.drop(10).asReversed())
                .filter { it.videoId !in recentIdSet }
            val forgottenFavorites = (forgottenShelfTracks + olderLikedAndHistory)
                .distinctBy { it.videoId }
                .take(16)

            // 10. Mixes for you (Home "Mixed for you" / "Your mixes" shelves + rotating taste mixes)
            val mixesShelfItems = shelvesMatching("mixed for you", "mixes for you", "your mix", "mix")
                .flatMap { it.playlists }
            val allHomePlaylists = home.playlists + charts.playlists + explore.playlists
            val detectedMixes = allHomePlaylists.filter { pl ->
                pl.title.contains("mix", ignoreCase = true) ||
                    pl.playlistId.startsWith("RDTMAK5uy_") ||
                    pl.playlistId.startsWith("RDEM")
            }
            val extraMixes = wave2MixesDeferred?.await().orEmpty()
            val mixesForYou = prioritizeFreshPlaylists(
                candidates = if (forceRefresh) extraMixes + mixesShelfItems + detectedMixes else mixesShelfItems + detectedMixes + extraMixes,
                previouslySeen = lastSeenMixIds,
                isRefresh = forceRefresh,
                limit = 16
            )
            val mixIds = mixesForYou.map { it.playlistId }.toSet()
            val communityIds = fromTheCommunity.map { it.playlistId }.toSet()

            // 11. Featured playlists (Home "Featured playlists" / "All hits" + fresh rotating editorial playlists)
            val savedThumbById = remoteLikedPlaylists
                .mapNotNull { pl -> pl.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { pl.playlistId to it } }
                .toMap()
            val featuredShelfItems = shelvesMatching("featured", "all hits", "playlist", "mood", "energy", "feel good", "essential")
                .filterNot { it.title.contains("community", ignoreCase = true) || it.title.contains("mix", ignoreCase = true) }
                .flatMap { it.playlists }
            val extraFeatured = wave2FeaturedDeferred?.await().orEmpty()
            val featuredCandidates = (
                (if (forceRefresh) extraFeatured + featuredShelfItems else featuredShelfItems + extraFeatured) +
                    allHomePlaylists.filter { it.playlistId !in mixIds && it.playlistId !in communityIds }
                )
                .distinctBy { it.playlistId }
                .filter { it.playlistId !in mixIds && it.playlistId !in communityIds }
                .map { pl ->
                    val preferredThumb = savedThumbById[pl.playlistId] ?: pl.thumbnailUrl
                    if (preferredThumb != pl.thumbnailUrl) pl.copy(thumbnailUrl = preferredThumb) else pl
                }
            val featuredPlaylists = prioritizeFreshPlaylists(
                candidates = featuredCandidates,
                previouslySeen = lastSeenFeaturedIds,
                isRefresh = forceRefresh,
                limit = 16
            )

            // 12. Podcasts
            val extraPodcasts = wave2PodcastsDeferred?.await().orEmpty()
            val homePodcasts = (initialPodcasts + extraPodcasts)
                .distinctBy { it.playlistId }
                .take(16)

            val resultFeed = HomeFeed(
                recents = recents,
                newReleases = newReleases,
                topPicks = topPicks,
                favouriteArtists = favouriteArtists,
                recommendedAlbums = recommendedAlbums,
                trendingsForYou = trendingsForYou,
                fromYourLibrary = fromYourLibrary,
                fromTheCommunity = fromTheCommunity,
                forgottenFavorites = forgottenFavorites,
                featuredPlaylists = featuredPlaylists,
                mixesForYou = mixesForYou,
                podcasts = homePodcasts,
                moodChips = home.moodChips.ifEmpty { HomeMoodChip.DEFAULT_MOOD_CHIPS }
            )
            HomeFeedCache.save(appContext, accountCacheKey(), resultFeed)
            resultFeed
        }
    }

    private fun prioritizeFreshPlaylists(
        candidates: List<Playlist>,
        previouslySeen: MutableSet<String>,
        isRefresh: Boolean,
        limit: Int = 16
    ): List<Playlist> {
        val distinct = candidates.distinctBy { it.playlistId }
        if (distinct.isEmpty()) return emptyList()
        val ordered = if (isRefresh && previouslySeen.isNotEmpty()) {
            val fresh = distinct.filter { it.playlistId !in previouslySeen }.shuffled()
            val seen = distinct.filter { it.playlistId in previouslySeen }.shuffled()
            (fresh + seen).take(limit)
        } else {
            distinct.take(limit)
        }
        if (previouslySeen.size > 64) {
            previouslySeen.clear()
        }
        ordered.take(8).forEach { previouslySeen.add(it.playlistId) }
        return ordered
    }

    private suspend fun fetchMoodFilteredHomeFeed(
        mood: HomeMoodChip,
        forceRefresh: Boolean = false,
        refreshCycle: Int = 0
    ): HomeFeed = coroutineScope {
        val moodBrowseDeferred = async {
            fetchMultiPageHomeEntities(
                browseId = mood.browseId,
                params = mood.params,
                maxContinuationPages = if (forceRefresh) 3 else 2
            )
        }
        val moodSongsDeferred = async {
            runCatching {
                val root = innerTubeClient.search(
                    query = "${mood.title} music",
                    params = InnerTubeClient.SONGS_SEARCH_PARAMS,
                    includeAuth = false
                )
                InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.SONGS).songs
            }.getOrDefault(emptyList())
        }
        val moodAlbumsDeferred = async {
            runCatching {
                val root = innerTubeClient.search(
                    query = "${mood.title} music",
                    params = InnerTubeClient.ALBUMS_SEARCH_PARAMS,
                    includeAuth = false
                )
                InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ALBUMS).albums
            }.getOrDefault(emptyList())
        }
        val moodCommunityDeferred = async {
            runCatching {
                val root = innerTubeClient.search(
                    query = "${mood.title} playlist",
                    params = InnerTubeClient.COMMUNITY_PLAYLISTS_SEARCH_PARAMS,
                    includeAuth = false
                )
                InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.COMMUNITY_PLAYLISTS).playlists
            }.getOrDefault(emptyList())
        }

        val moodBrowse = moodBrowseDeferred.await()
        val extraMoodSongs = moodSongsDeferred.await()
        val extraMoodAlbums = moodAlbumsDeferred.await()
        val extraCommunity = moodCommunityDeferred.await()
        val localRecents = getLocalRecentTracks()

        val combinedTracks = mergeTrackLists(moodBrowse.tracks, extraMoodSongs).take(20)
        val mergedTracks = mergeWithLocalState(combinedTracks)
        if (mergedTracks.isNotEmpty()) {
            upsertTracksPreservingTimestamps(mergedTracks)
        }

        val topArtistNames = extractTopArtistNames(mergedTracks, limit = 8)
        var moodArtists = moodBrowse.artists
        if (moodArtists.size < 8 && topArtistNames.isNotEmpty()) {
            val lookedUp = topArtistNames.take(6).map { artistName ->
                async {
                    runCatching {
                        val root = innerTubeClient.search(
                            artistName,
                            params = InnerTubeClient.ARTISTS_SEARCH_PARAMS
                        )
                        InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ARTISTS).artists.firstOrNull()
                    }.getOrNull()
                }
            }.mapNotNull { it.await() }
            moodArtists = (moodArtists + lookedUp).distinctBy { it.artistId }
        }

        val moodAlbums = mergeAlbumLists(
            moodBrowse.albums + moodBrowse.referencedAlbums,
            extraMoodAlbums
        ).take(16)

        val moodMixesRaw = moodBrowse.playlists.filter { pl ->
            pl.title.contains("mix", ignoreCase = true) || pl.playlistId.startsWith("RDTMAK5uy_")
        }
        val moodMixes = prioritizeFreshPlaylists(
            candidates = if (forceRefresh && refreshCycle > 0) moodMixesRaw.shuffled() else moodMixesRaw,
            previouslySeen = lastSeenMixIds,
            isRefresh = forceRefresh,
            limit = 16
        )
        val mixIds = moodMixes.map { it.playlistId }.toSet()
        val moodCommunity = prioritizeFreshPlaylists(
            candidates = moodBrowse.shelves
                .filter { it.title.contains("community", ignoreCase = true) }
                .flatMap { it.playlists } + extraCommunity,
            previouslySeen = lastSeenCommunityIds,
            isRefresh = forceRefresh,
            limit = 16
        )
        val moodFeatured = prioritizeFreshPlaylists(
            candidates = moodBrowse.playlists.filter { it.playlistId !in mixIds },
            previouslySeen = lastSeenFeaturedIds,
            isRefresh = forceRefresh,
            limit = 16
        )

        HomeFeed(
            recents = (localRecents + mergedTracks).distinctBy { it.videoId }.take(20),
            newReleases = moodBrowse.shelves
                .filter { it.title.contains("new", ignoreCase = true) }
                .flatMap { it.albums + it.playlists }
                .distinctBy { it.playlistId }
                .take(12),
            topPicks = mergedTracks.take(16),
            favouriteArtists = moodArtists.take(16),
            recommendedAlbums = moodAlbums,
            trendingsForYou = mergedTracks.drop(4).ifEmpty { mergedTracks }.take(16),
            fromYourLibrary = emptyList(),
            fromTheCommunity = moodCommunity,
            forgottenFavorites = emptyList(),
            featuredPlaylists = moodFeatured,
            mixesForYou = moodMixes,
            podcasts = moodBrowse.podcasts.distinctBy { it.playlistId }.take(16),
            moodChips = moodBrowse.moodChips.ifEmpty { HomeMoodChip.DEFAULT_MOOD_CHIPS }
        )
    }

    private suspend fun fetchMultiPageHomeEntities(
        browseId: String = InnerTubeClient.BROWSE_HOME,
        params: String? = null,
        maxContinuationPages: Int
    ): InnerTubeParser.BrowseEntities {
        val allTracks = mutableListOf<Track>()
        val allArtists = mutableListOf<ArtistItem>()
        val allAlbums = mutableListOf<Playlist>()
        val allPlaylists = mutableListOf<Playlist>()
        val allPodcasts = mutableListOf<Playlist>()
        val allReferencedAlbums = mutableListOf<Playlist>()
        val allShelves = mutableListOf<InnerTubeParser.ParsedHomeShelf>()

        val firstPage = runCatching {
            val root = innerTubeClient.browse(browseId = browseId, params = params)
            InnerTubeParser.parseBrowseMixedEntities(root)
        }.getOrNull() ?: return InnerTubeParser.BrowseEntities()

        allTracks.addAll(firstPage.tracks)
        allArtists.addAll(firstPage.artists)
        allAlbums.addAll(firstPage.albums)
        allPlaylists.addAll(firstPage.playlists)
        allPodcasts.addAll(firstPage.podcasts)
        allReferencedAlbums.addAll(firstPage.referencedAlbums)
        allShelves.addAll(firstPage.shelves)

        var nextToken = firstPage.nextContinuationToken
        var pageCount = 0
        while (!nextToken.isNullOrBlank() && pageCount < maxContinuationPages) {
            pageCount++
            val tokenToFetch = nextToken
            val nextPage = runCatching {
                val root = innerTubeClient.browseContinuation(tokenToFetch)
                InnerTubeParser.parseBrowseMixedEntities(root)
            }.getOrNull() ?: break

            allTracks.addAll(nextPage.tracks)
            allArtists.addAll(nextPage.artists)
            allAlbums.addAll(nextPage.albums)
            allPlaylists.addAll(nextPage.playlists)
            allPodcasts.addAll(nextPage.podcasts)
            allReferencedAlbums.addAll(nextPage.referencedAlbums)
            allShelves.addAll(nextPage.shelves)
            nextToken = nextPage.nextContinuationToken
        }

        return InnerTubeParser.BrowseEntities(
            tracks = mergeTrackLists(allTracks, emptyList()),
            artists = InnerTubeParser.deduplicateOfficialArtists(allArtists.distinctBy { it.artistId }),
            albums = mergeAlbumLists(allAlbums, emptyList()),
            playlists = allPlaylists.distinctBy { it.playlistId },
            podcasts = allPodcasts.distinctBy { it.playlistId },
            referencedAlbums = mergeAlbumLists(allReferencedAlbums, emptyList()),
            moodChips = firstPage.moodChips,
            shelves = allShelves,
            nextContinuationToken = nextToken
        )
    }

    private fun extractTopArtistNames(tracks: List<Track>, limit: Int): List<String> {
        if (tracks.isEmpty()) return emptyList()
        val counts = linkedMapOf<String, Int>()
        val displayNames = linkedMapOf<String, String>()

        for (track in tracks) {
            val primaryArtist = track.artist
                .split(",", "&", "feat.", "ft.", "•")
                .firstOrNull()
                ?.trim()
                .orEmpty()
            if (primaryArtist.isBlank() ||
                primaryArtist.equals("Unknown Artist", ignoreCase = true) ||
                primaryArtist.equals("Various Artists", ignoreCase = true)
            ) {
                continue
            }
            val key = primaryArtist.lowercase()
            counts[key] = (counts[key] ?: 0) + 1
            if (key !in displayNames) {
                displayNames[key] = primaryArtist
            }
        }

        return counts.entries
            .sortedByDescending { it.value }
            .mapNotNull { displayNames[it.key] }
            .take(limit)
    }

    private fun mergeTrackLists(primary: List<Track>, secondary: List<Track>): List<Track> {
        val byId = linkedMapOf<String, Track>()
        for (track in primary + secondary) {
            val existing = byId[track.videoId]
            byId[track.videoId] = if (existing == null) {
                track
            } else {
                InnerTubeParser.mergeDuplicateTracks(existing, track)
            }
        }
        return byId.values.toList()
    }

    private fun mergeAlbumLists(primary: List<Playlist>, secondary: List<Playlist>): List<Playlist> {
        val byId = linkedMapOf<String, Playlist>()
        for (album in primary + secondary) {
            val existing = byId[album.playlistId]
            byId[album.playlistId] = if (existing == null) {
                album
            } else {
                InnerTubeParser.mergeDuplicateAlbums(existing, album)
            }
        }
        return byId.values.toList()
    }

    suspend fun refreshVisitorData() {
        runCatching { innerTubeClient.ensureVisitorData(forceRefresh = true) }
    }

    /**
     * Searches YouTube Music for Songs, Artists, Albums, Playlists, and Videos matching [query] and [filter].
     * Merges any existing local state (liked / download status) from Room for tracks.
     *
     * Avoids firing 8–10 parallel requests per search (which saturated OkHttp's per-host pool and
     * triggered YouTube Music HTTP 429 rate-limits):
     * - `SearchFilter.ALL` executes only the primary unfiltered `/search` plus a single bounded
     *   `SONGS` call (for official ATV audio upgrades) unless [lightweight] is true (live typing
     *   preview), in which case it uses only 1 single unfiltered call.
     * - Secondary enrichment (`enrichAlbumsWithOtherVersions`) and extra pagination pages are
     *   strictly bounded with short timeouts so one slow auxiliary call never times out a search.
     */
    suspend fun searchAll(
        query: String,
        filter: SearchFilter = SearchFilter.ALL,
        lightweight: Boolean = false
    ): Result<SearchResults> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(SearchResults())

        return runCatchingCancellable {
            val rawResults = when (filter) {
                SearchFilter.ALL -> coroutineScope {
                    val unfilteredDeferred = async {
                        val root = innerTubeClient.search(trimmed, params = null)
                        InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ALL)
                    }
                    val songsDeferred = if (lightweight) {
                        null
                    } else {
                        async {
                            withTimeoutOrNull(7_000L) {
                                runCatchingCancellable {
                                    val root = innerTubeClient.search(
                                        trimmed,
                                        params = InnerTubeClient.SONGS_SEARCH_PARAMS
                                    )
                                    InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.SONGS).songs
                                }.getOrDefault(emptyList())
                            }.orEmpty()
                        }
                    }

                    val unfiltered = unfilteredDeferred.await()
                    val extraSongs = songsDeferred?.await().orEmpty()

                    val combinedSongs = InnerTubeParser.deduplicateSongsPreferringOfficialAudio(
                        mergeTrackLists(extraSongs, unfiltered.songs)
                    ).take(25)
                    val combinedArtists = InnerTubeParser.deduplicateOfficialArtists(
                        unfiltered.artists.distinctBy { it.artistId }
                    ).take(15)
                    val combinedAlbums = if (lightweight || unfiltered.albums.isEmpty()) {
                        unfiltered.albums.take(20)
                    } else {
                        withTimeoutOrNull(2_500L) {
                            enrichAlbumsWithOtherVersions(unfiltered.albums, maxInspect = 1)
                        }?.take(20) ?: unfiltered.albums.take(20)
                    }
                    val combinedFeaturedPlaylists = unfiltered.featuredPlaylists
                        .distinctBy { it.playlistId }
                        .take(15)
                    val featuredIds = combinedFeaturedPlaylists.mapTo(mutableSetOf()) { it.playlistId }
                    val combinedCommunityPlaylists = unfiltered.playlists
                        .filter { it.playlistId !in featuredIds }
                        .distinctBy { it.playlistId }
                        .take(15)
                    val combinedVideos = unfiltered.videos.take(15)
                    val combinedPodcasts = unfiltered.podcasts
                        .distinctBy { it.playlistId }
                        .take(15)
                    val combinedPodcastEpisodes = unfiltered.podcastEpisodes.take(15)

                    // Ensure Search All "Top result" song cards resolve consistently to official ATV audio
                    val upgradedTopResult = when (val top = unfiltered.topResult) {
                        is SearchTopResult.TrackResult -> {
                            val matchedAtv = InnerTubeParser.findMatchingOfficialAudioTrack(
                                candidate = top.track,
                                officialSongs = combinedSongs
                            )
                            val upgradedTrack = if (matchedAtv != null) {
                                InnerTubeParser.mergeDuplicateTracks(matchedAtv, top.track).copy(
                                    videoId = matchedAtv.videoId,
                                    musicVideoType = Track.MUSIC_VIDEO_TYPE_ATV,
                                    preserveOriginalVideo = false
                                )
                            } else {
                                top.track.copy(
                                    musicVideoType = top.track.musicVideoType ?: Track.MUSIC_VIDEO_TYPE_OMV,
                                    preserveOriginalVideo = false
                                )
                            }
                            top.copy(track = upgradedTrack)
                        }
                        else -> top
                    }

                    SearchResults(
                        topResult = upgradedTopResult,
                        songs = combinedSongs,
                        artists = combinedArtists,
                        albums = combinedAlbums,
                        playlists = combinedCommunityPlaylists,
                        featuredPlaylists = combinedFeaturedPlaylists,
                        videos = combinedVideos,
                        podcasts = combinedPodcasts,
                        podcastEpisodes = combinedPodcastEpisodes
                    )
                }

                SearchFilter.SONGS -> coroutineScope {
                    val filteredDeferred = async {
                        paginateFilteredSearch(
                            query = trimmed,
                            params = InnerTubeClient.SONGS_SEARCH_PARAMS,
                            filterHint = SearchFilter.SONGS,
                            maxExtraPages = if (lightweight) 0 else 1
                        ).songs
                    }
                    val unfilteredDeferred = if (lightweight) {
                        null
                    } else {
                        async {
                            withTimeoutOrNull(6_000L) {
                                runCatchingCancellable {
                                    val root = innerTubeClient.search(trimmed, params = null)
                                    InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ALL).songs
                                }.getOrDefault(emptyList())
                            }.orEmpty()
                        }
                    }
                    val filteredSongs = filteredDeferred.await()
                    val unfilteredSongs = unfilteredDeferred?.await().orEmpty()
                    val officialUnfiltered = unfilteredSongs.filter { !it.artistId.isNullOrBlank() || it.isOfficialAudio }
                    val mergedSongs = mergeTrackLists(filteredSongs, officialUnfiltered)
                    SearchResults(
                        songs = InnerTubeParser.deduplicateSongsPreferringOfficialAudio(mergedSongs)
                    )
                }

                SearchFilter.ARTISTS -> {
                    val paginated = paginateFilteredSearch(
                        query = trimmed,
                        params = InnerTubeClient.ARTISTS_SEARCH_PARAMS,
                        filterHint = SearchFilter.ARTISTS,
                        maxExtraPages = if (lightweight) 0 else 1
                    )
                    SearchResults(
                        artists = InnerTubeParser.deduplicateOfficialArtists(paginated.artists)
                    )
                }

                SearchFilter.ALBUMS -> {
                    val paginated = paginateFilteredSearch(
                        query = trimmed,
                        params = InnerTubeClient.ALBUMS_SEARCH_PARAMS,
                        filterHint = SearchFilter.ALBUMS,
                        maxExtraPages = if (lightweight) 0 else 1
                    )
                    val enrichedAlbums = if (lightweight || paginated.albums.isEmpty()) {
                        paginated.albums
                    } else {
                        withTimeoutOrNull(3_000L) {
                            enrichAlbumsWithOtherVersions(paginated.albums, maxInspect = 2)
                        } ?: paginated.albums
                    }
                    SearchResults(albums = enrichedAlbums)
                }

                SearchFilter.COMMUNITY_PLAYLISTS -> {
                    val primary = paginateFilteredSearch(
                        query = trimmed,
                        params = InnerTubeClient.COMMUNITY_PLAYLISTS_SEARCH_PARAMS,
                        filterHint = SearchFilter.COMMUNITY_PLAYLISTS,
                        maxExtraPages = if (lightweight) 0 else 1
                    ).playlists
                    val effectivePlaylists = if (primary.isNotEmpty()) {
                        primary
                    } else {
                        runCatchingCancellable {
                            paginateFilteredSearch(
                                query = trimmed,
                                params = InnerTubeClient.PLAYLISTS_SEARCH_PARAMS,
                                filterHint = SearchFilter.COMMUNITY_PLAYLISTS,
                                maxExtraPages = 1
                            ).playlists
                        }.getOrDefault(emptyList())
                    }
                    SearchResults(playlists = effectivePlaylists)
                }

                SearchFilter.FEATURED_PLAYLISTS -> {
                    val paginated = paginateFilteredSearch(
                        query = trimmed,
                        params = InnerTubeClient.FEATURED_PLAYLISTS_SEARCH_PARAMS,
                        filterHint = SearchFilter.FEATURED_PLAYLISTS,
                        maxExtraPages = if (lightweight) 0 else 1
                    )
                    SearchResults(
                        featuredPlaylists = paginated.featuredPlaylists.ifEmpty { paginated.playlists }
                    )
                }

                SearchFilter.VIDEOS -> {
                    val paginated = paginateFilteredSearch(
                        query = trimmed,
                        params = InnerTubeClient.VIDEOS_SEARCH_PARAMS,
                        filterHint = SearchFilter.VIDEOS,
                        maxExtraPages = if (lightweight) 0 else 1
                    )
                    SearchResults(videos = paginated.videos)
                }

                SearchFilter.PODCASTS -> coroutineScope {
                    val showsDeferred = async {
                        withTimeoutOrNull(9_000L) {
                            runCatchingCancellable {
                                paginateFilteredSearch(
                                    query = trimmed,
                                    params = InnerTubeClient.PODCASTS_SEARCH_PARAMS,
                                    filterHint = SearchFilter.PODCASTS,
                                    maxExtraPages = 1
                                )
                            }.getOrDefault(SearchResults())
                        } ?: SearchResults()
                    }
                    val episodesDeferred = async {
                        withTimeoutOrNull(9_000L) {
                            runCatchingCancellable {
                                paginateFilteredSearch(
                                    query = trimmed,
                                    params = InnerTubeClient.PODCAST_EPISODES_SEARCH_PARAMS,
                                    filterHint = SearchFilter.PODCASTS,
                                    maxExtraPages = 1
                                )
                            }.getOrDefault(SearchResults())
                        } ?: SearchResults()
                    }
                    val showsResult = showsDeferred.await()
                    val episodesResult = episodesDeferred.await()
                    SearchResults(
                        podcasts = (showsResult.podcasts + episodesResult.podcasts)
                            .distinctBy { it.playlistId },
                        podcastEpisodes = mergeTrackLists(
                            showsResult.podcastEpisodes,
                            episodesResult.podcastEpisodes
                        )
                    )
                }
            }

            val mergedSongs = if (rawResults.songs.isEmpty()) {
                emptyList()
            } else {
                mergeWithLocalState(rawResults.songs).also { list ->
                    upsertTracksPreservingTimestamps(list)
                }
            }
            val mergedVideos = if (rawResults.videos.isEmpty()) {
                emptyList()
            } else {
                mergeWithLocalState(rawResults.videos)
            }
            val mergedPodcastEpisodes = if (rawResults.podcastEpisodes.isEmpty()) {
                emptyList()
            } else {
                mergeWithLocalState(rawResults.podcastEpisodes).also { list ->
                    upsertTracksPreservingTimestamps(list)
                }
            }
            val mergedTopResult = when (val top = rawResults.topResult) {
                is SearchTopResult.TrackResult -> {
                    val mergedTrack = mergeWithLocalState(listOf(top.track)).firstOrNull() ?: top.track
                    top.copy(track = mergedTrack)
                }
                else -> top
            }
            rawResults.copy(
                topResult = mergedTopResult,
                songs = mergedSongs,
                videos = mergedVideos,
                podcastEpisodes = mergedPodcastEpisodes
            )
        }
    }

    /**
     * Searches YouTube Music for songs matching [query], merges any existing local state
     * (liked / download status) from Room, caches track metadata locally, and returns the list.
     */
    suspend fun searchTracks(query: String): Result<List<Track>> {
        return searchAll(query, SearchFilter.SONGS).map { it.songs }
    }

    /**
     * Fetches the first filtered `/search` page plus up to [maxExtraPages] continuation pages
     * so filtered tabs (Songs, Albums, Artists, Playlists, Videos, Podcasts) show 60–80+ results.
     */
    private suspend fun paginateFilteredSearch(
        query: String,
        params: String?,
        filterHint: SearchFilter,
        maxExtraPages: Int
    ): SearchResults {
        val firstRoot = innerTubeClient.search(query, params = params)
        val firstParsed = InnerTubeParser.parseSearchResults(root = firstRoot, filterHint = filterHint)

        val songs = firstParsed.songs.toMutableList()
        val artists = firstParsed.artists.toMutableList()
        val albums = firstParsed.albums.toMutableList()
        val playlists = firstParsed.playlists.toMutableList()
        val featuredPlaylists = firstParsed.featuredPlaylists.toMutableList()
        val videos = firstParsed.videos.toMutableList()
        val podcasts = firstParsed.podcasts.toMutableList()
        val podcastEpisodes = firstParsed.podcastEpisodes.toMutableList()

        val seenSongs = songs.mapTo(mutableSetOf()) { it.videoId }
        val seenArtists = artists.mapTo(mutableSetOf()) { it.artistId }
        val seenAlbums = albums.mapTo(mutableSetOf()) { it.playlistId }
        val seenPlaylists = playlists.mapTo(mutableSetOf()) { it.playlistId }
        val seenFeatured = featuredPlaylists.mapTo(mutableSetOf()) { it.playlistId }
        val seenVideos = videos.mapTo(mutableSetOf()) { it.videoId }
        val seenPodcasts = podcasts.mapTo(mutableSetOf()) { it.playlistId }
        val seenEpisodes = podcastEpisodes.mapTo(mutableSetOf()) { it.videoId }

        var nextToken = InnerTubeParser.extractContinuationToken(firstRoot)
        val visitedTokens = mutableSetOf<String>()
        var page = 0
        while (!nextToken.isNullOrBlank() && visitedTokens.add(nextToken) && page < maxExtraPages) {
            val tokenToFetch = nextToken
            page++
            val nextRoot = withTimeoutOrNull(5_000L) {
                runCatchingCancellable {
                    innerTubeClient.searchContinuation(tokenToFetch)
                }.getOrNull()
            } ?: break
            val nextParsed = InnerTubeParser.parseSearchResults(root = nextRoot, filterHint = filterHint)

            var addedAny = false
            nextParsed.songs.forEach { if (seenSongs.add(it.videoId)) { songs.add(it); addedAny = true } }
            nextParsed.artists.forEach { if (seenArtists.add(it.artistId)) { artists.add(it); addedAny = true } }
            nextParsed.albums.forEach { if (seenAlbums.add(it.playlistId)) { albums.add(it); addedAny = true } }
            nextParsed.playlists.forEach { if (seenPlaylists.add(it.playlistId)) { playlists.add(it); addedAny = true } }
            nextParsed.featuredPlaylists.forEach { if (seenFeatured.add(it.playlistId)) { featuredPlaylists.add(it); addedAny = true } }
            nextParsed.videos.forEach { if (seenVideos.add(it.videoId)) { videos.add(it); addedAny = true } }
            nextParsed.podcasts.forEach { if (seenPodcasts.add(it.playlistId)) { podcasts.add(it); addedAny = true } }
            nextParsed.podcastEpisodes.forEach { if (seenEpisodes.add(it.videoId)) { podcastEpisodes.add(it); addedAny = true } }
            if (!addedAny) break
            nextToken = InnerTubeParser.extractContinuationToken(nextRoot)
        }

        return SearchResults(
            topResult = firstParsed.topResult,
            songs = songs,
            artists = artists,
            albums = albums,
            playlists = playlists,
            featuredPlaylists = featuredPlaylists,
            videos = videos,
            podcasts = podcasts,
            podcastEpisodes = podcastEpisodes
        )
    }

    /**
     * Fetches YouTube Music's `"Other versions"` shelf (e.g., *Relapse*, *Relapse (Deluxe)*,
     * *Relapse: Refill*) for the top [maxInspect] albums in parallel and places alternate editions
     * directly in the Search results list so users don't have to open one edition to find another.
     */
    private suspend fun enrichAlbumsWithOtherVersions(
        albums: List<Playlist>,
        maxInspect: Int
    ): List<Playlist> = coroutineScope {
        if (albums.isEmpty() || maxInspect <= 0) return@coroutineScope albums
        val toInspect = albums.filter { it.playlistId.startsWith("MPREb_") }.take(maxInspect)
        if (toInspect.isEmpty()) return@coroutineScope albums

        val versionsByParentId = toInspect.map { parent ->
            async {
                val others = runCatchingCancellable {
                    val root = innerTubeClient.browse(parent.playlistId, includeAuth = false)
                    InnerTubeParser.parseAlbumPage(parent.playlistId, root, fallbackAlbum = parent).otherVersions
                }.getOrDefault(emptyList())
                parent.playlistId to others
            }
        }.associate { it.await() }

        val enriched = mutableListOf<Playlist>()
        val seenIds = mutableSetOf<String>()
        for (album in albums) {
            if (seenIds.add(album.playlistId)) {
                enriched.add(album)
            }
            versionsByParentId[album.playlistId].orEmpty().forEach { version ->
                if (seenIds.add(version.playlistId)) {
                    enriched.add(version.copy(isAlbum = true))
                }
            }
        }
        enriched
    }

    /**
     * Fetches a dedicated [AlbumPage] (cover art, artist, release year, and ordered tracklist)
     * from YouTube Music, caches tracks in Room, and falls back to locally cached tracks if offline.
     */
    suspend fun fetchAlbumPage(
        albumId: String,
        fallbackAlbum: Playlist? = null
    ): Result<AlbumPage> {
        if (isOfflineLocalPlaylistId(albumId)) {
            val localPlaylist = playlistDao.getPlaylistById(albumId)?.toDomain() ?: fallbackAlbum
            val localTracks = playlistDao.getTracksForPlaylist(albumId).map(TrackEntity::toDomain)
            autoDownloadIfCollectionDownloaded(albumId, localTracks)
            return Result.success(
                AlbumPage(
                    albumId = albumId,
                    title = localPlaylist?.title ?: "Playlist",
                    artistName = localPlaylist?.cleanArtistSubtitle ?: "Local Playlist",
                    yearOrSubtitle = "${localTracks.size} songs",
                    thumbnailUrl = localPlaylist?.thumbnailUrl ?: localTracks.firstOrNull()?.thumbnailUrl,
                    isPlaylist = true,
                    tracks = localTracks
                )
            )
        }

        val isPodcastShow = albumId.startsWith("MPSP")
        val isPublicAlbum = albumId.startsWith("MPREb_") ||
            albumId.startsWith("OLAK5uy_") ||
            isPodcastShow
        val browseId = normalizeBrowseId(albumId)
        val networkAttempt = runCatchingCancellable {
            val response = if (isPublicAlbum) {
                runCatchingCancellable {
                    innerTubeClient.browse(browseId, includeAuth = false)
                }.getOrElse {
                    innerTubeClient.browse(browseId, includeAuth = true)
                }
            } else {
                innerTubeClient.browse(browseId, includeAuth = true)
            }
            val parsedPage = InnerTubeParser.parseAlbumPage(
                albumId = albumId,
                root = response,
                fallbackAlbum = fallbackAlbum
            )
            val allRemoteTracks = parsedPage.tracks.toMutableList()
            val seenTrackIds = allRemoteTracks.mapTo(mutableSetOf()) { it.videoId }
            val shouldPaginateTracks = parsedPage.isPlaylist ||
                isPodcastShow ||
                albumId.startsWith("VL") ||
                albumId.startsWith("PL") ||
                albumId.startsWith("RDCLAK5uy_") ||
                albumId.startsWith("RDTMAK5uy_") ||
                albumId.startsWith("RDEM")
            if (shouldPaginateTracks) {
                var nextToken = InnerTubeParser.extractPlaylistTrackContinuationToken(response)
                val visitedTokens = mutableSetOf<String>()
                var contPage = 0
                while (!nextToken.isNullOrBlank() &&
                    visitedTokens.add(nextToken) &&
                    contPage < MAX_PLAYLIST_CONTINUATION_PAGES
                ) {
                    contPage++
                    val nextRoot = runCatchingCancellable {
                        innerTubeClient.browseContinuation(
                            continuation = nextToken,
                            includeAuth = !isPublicAlbum
                        )
                    }.getOrNull() ?: break

                    val pageTracks = InnerTubeParser.parseBrowseTracks(
                        root = nextRoot,
                        fallbackArtist = if (isPodcastShow) parsedPage.artistName.ifBlank { parsedPage.title } else null,
                        fallbackAlbum = if (isPodcastShow) parsedPage.title else null,
                        fallbackAlbumId = if (isPodcastShow) albumId else null,
                        fallbackThumbnailUrl = parsedPage.thumbnailUrl,
                        allowPodcastEpisodes = isPodcastShow
                    ).let { list ->
                        if (isPodcastShow) {
                            list.map { ep ->
                                ep.copy(
                                    musicVideoType = Track.MUSIC_VIDEO_TYPE_PODCAST_EPISODE,
                                    preserveOriginalVideo = true
                                )
                            }
                        } else {
                            list
                        }
                    }
                    var addedAny = false
                    for (t in pageTracks) {
                        if (seenTrackIds.add(t.videoId)) {
                            allRemoteTracks.add(t)
                            addedAny = true
                        }
                    }
                    if (!addedAny) break
                    nextToken = InnerTubeParser.extractPlaylistTrackContinuationToken(nextRoot)
                }
            }
            val mergedTracks = mergeWithLocalState(allRemoteTracks)
            if (mergedTracks.isNotEmpty()) {
                upsertTracksPreservingTimestamps(mergedTracks)
                val crossRefs = mergedTracks.mapIndexed { index, track ->
                    PlaylistTrackCrossRef(
                        playlistId = albumId,
                        videoId = track.videoId,
                        position = index
                    )
                }
                playlistDao.clearPlaylistTracks(albumId)
                playlistDao.upsertPlaylistTrackCrossRefs(crossRefs)
            }
            val customCover = playlistDao.getPlaylistById(albumId)?.thumbnailUrl
                ?.takeIf { it.startsWith("file://") }
            parsedPage.copy(
                thumbnailUrl = customCover ?: parsedPage.thumbnailUrl,
                tracks = mergedTracks
            )
        }

        if (networkAttempt.isSuccess) {
            networkAttempt.getOrNull()?.let { page ->
                autoDownloadIfCollectionDownloaded(albumId, page.tracks)
            }
            return networkAttempt
        }

        val cachedTracks = playlistDao.getTracksForPlaylist(albumId).map(TrackEntity::toDomain)
        val isPlaylist = (fallbackAlbum != null && !fallbackAlbum.isAlbum) ||
            isPodcastShow ||
            albumId.startsWith("VL") ||
            albumId.startsWith("PL") ||
            albumId.startsWith("RDCLAK5uy_")
        return if (cachedTracks.isNotEmpty()) {
            Result.success(
                AlbumPage(
                    albumId = albumId,
                    title = fallbackAlbum?.title ?: cachedTracks.firstOrNull()?.album ?: if (isPlaylist) "Playlist" else "Album",
                    artistName = if (isPlaylist) {
                        fallbackAlbum?.cleanArtistSubtitle ?: if (isPodcastShow) "Podcast" else "Playlist"
                    } else {
                        cachedTracks.firstOrNull()?.artist ?: fallbackAlbum?.cleanArtistSubtitle ?: "Unknown Artist"
                    },
                    yearOrSubtitle = fallbackAlbum?.subtitle,
                    thumbnailUrl = fallbackAlbum?.thumbnailUrl
                        ?: cachedTracks.firstOrNull()?.thumbnailUrl,
                    isPlaylist = isPlaylist,
                    tracks = cachedTracks
                )
            )
        } else {
            networkAttempt
        }
    }

    /**
     * Fetches a dedicated [ArtistPage] (banner, bio, subscriber count, top songs, and discography)
     * from YouTube Music (unauthenticated public catalog first) and merges local state for top songs.
     */
    suspend fun fetchArtistPage(
        artistId: String,
        fallbackArtist: ArtistItem? = null
    ): Result<ArtistPage> {
        return runCatchingCancellable {
            val response = runCatchingCancellable {
                innerTubeClient.browse(artistId, includeAuth = false)
            }.getOrElse {
                innerTubeClient.browse(artistId, includeAuth = true)
            }
            val parsedPage = InnerTubeParser.parseArtistPage(
                artistId = artistId,
                root = response,
                fallbackArtist = fallbackArtist
            )
            val (expandedTopSongs, featuredOnReleases) = coroutineScope {
                val topSongsDeferred = async {
                    if (
                        parsedPage.topSongs.size < 20 &&
                        !parsedPage.topSongsBrowseId.isNullOrBlank()
                    ) {
                        val extra = runCatchingCancellable {
                            val songsResp = runCatchingCancellable {
                                innerTubeClient.browse(
                                    browseId = parsedPage.topSongsBrowseId,
                                    params = parsedPage.topSongsParams,
                                    includeAuth = false
                                )
                            }.getOrElse {
                                innerTubeClient.browse(
                                    browseId = parsedPage.topSongsBrowseId,
                                    params = parsedPage.topSongsParams,
                                    includeAuth = true
                                )
                            }
                            InnerTubeParser.extractAllResponsiveTrackItems(
                                element = songsResp["contents"],
                                fallbackArtist = parsedPage.name
                            )
                        }.getOrDefault(emptyList())
                        (parsedPage.topSongs + extra)
                            .distinctBy { it.videoId }
                            .take(20)
                    } else {
                        parsedPage.topSongs.take(20)
                    }
                }
                val featuredOnDeferred = async {
                    val ownIds = (parsedPage.albums + parsedPage.singlesAndEps)
                        .mapTo(hashSetOf()) { it.playlistId }
                    val ownTitles = (parsedPage.albums + parsedPage.singlesAndEps)
                        .map { normalizeFeaturedKey(it.title) }
                        .filter { it.isNotEmpty() }
                        .toHashSet()
                    artistOwnDiscographyCache[artistId.removePrefix("MPLA")] = ownIds to ownTitles
                    fetchArtistFeaturedOnReleases(
                        artistId = artistId,
                        artistName = parsedPage.name,
                        ownAlbumIds = ownIds,
                        ownAlbumTitles = ownTitles,
                        maxResults = 16,
                        maxExtraPages = 0
                    )
                }
                topSongsDeferred.await() to featuredOnDeferred.await()
            }
            val mergedTopSongs = mergeWithLocalState(expandedTopSongs)
            if (mergedTopSongs.isNotEmpty()) {
                upsertTracksPreservingTimestamps(mergedTopSongs)
            }
            parsedPage.copy(
                topSongs = mergedTopSongs,
                featuredOn = featuredOnReleases
            )
        }
    }

    private fun normalizeFeaturedKey(raw: String): String = raw
        .lowercase()
        .replace(Regex("""\(.*?\)|\[.*?\]"""), " ")
        .replace(Regex("""[^a-z0-9]+"""), " ")
        .trim()

    /**
     * Resolves albums, singles, and EPs by other artists that feature [artistName] by querying
     * YouTube Music's public catalog for featured songs and featured album/single releases,
     * strictly excluding the artist's own discography. Supports search continuation pagination
     * when [maxExtraPages] > 0 (used by the "Featured on -> Show all" full grid view).
     */
    private suspend fun fetchArtistFeaturedOnReleases(
        artistId: String,
        artistName: String,
        ownAlbumIds: Set<String>,
        ownAlbumTitles: Set<String>,
        maxResults: Int = 16,
        maxExtraPages: Int = 0
    ): List<Playlist> {
        val trimmedName = artistName.trim()
        if (trimmedName.isBlank() || trimmedName.equals("Artist", ignoreCase = true)) {
            return emptyList()
        }

        val normalizedSelfId = artistId.removePrefix("MPLA")
        val normSelfName = normalizeFeaturedKey(trimmedName)
        if (normSelfName.length < 2) return emptyList()

        val artistMentionRegex = Regex(
            pattern = """(?<![a-z0-9])${Regex.escape(normSelfName)}(?![a-z0-9])"""
        )

        fun mentionsArtist(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            val simplified = raw.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()
            return artistMentionRegex.containsMatchIn(simplified)
        }

        suspend fun searchSongsPaged(query: String, extraPages: Int): List<Track> {
            return runCatchingCancellable {
                val firstRoot = innerTubeClient.search(
                    query = query,
                    params = InnerTubeClient.SONGS_SEARCH_PARAMS,
                    includeAuth = false
                )
                val allSongs = InnerTubeParser.parseSearchResults(firstRoot, filterHint = SearchFilter.SONGS)
                    .songs.toMutableList()
                val seenVids = allSongs.mapTo(hashSetOf()) { it.videoId }
                var nextToken = InnerTubeParser.extractContinuationToken(firstRoot)
                val visited = hashSetOf<String>()
                var page = 0
                while (!nextToken.isNullOrBlank() && visited.add(nextToken) && page < extraPages) {
                    page++
                    val nextRoot = runCatchingCancellable {
                        innerTubeClient.searchContinuation(nextToken, includeAuth = false)
                    }.getOrNull() ?: break
                    val more = InnerTubeParser.parseSearchResults(nextRoot, filterHint = SearchFilter.SONGS).songs
                    var added = false
                    for (t in more) {
                        if (seenVids.add(t.videoId)) {
                            allSongs.add(t)
                            added = true
                        }
                    }
                    if (!added) break
                    nextToken = InnerTubeParser.extractContinuationToken(nextRoot)
                }
                allSongs
            }.getOrDefault(emptyList())
        }

        suspend fun searchAlbumsPaged(query: String, extraPages: Int): List<Playlist> {
            return runCatchingCancellable {
                val firstRoot = innerTubeClient.search(
                    query = query,
                    params = InnerTubeClient.ALBUMS_SEARCH_PARAMS,
                    includeAuth = false
                )
                val allAlbums = InnerTubeParser.parseSearchResults(firstRoot, filterHint = SearchFilter.ALBUMS)
                    .albums.toMutableList()
                val seenAlbIds = allAlbums.mapTo(hashSetOf()) { it.playlistId }
                var nextToken = InnerTubeParser.extractContinuationToken(firstRoot)
                val visited = hashSetOf<String>()
                var page = 0
                while (!nextToken.isNullOrBlank() && visited.add(nextToken) && page < extraPages) {
                    page++
                    val nextRoot = runCatchingCancellable {
                        innerTubeClient.searchContinuation(nextToken, includeAuth = false)
                    }.getOrNull() ?: break
                    val more = InnerTubeParser.parseSearchResults(nextRoot, filterHint = SearchFilter.ALBUMS).albums
                    var added = false
                    for (a in more) {
                        if (seenAlbIds.add(a.playlistId)) {
                            allAlbums.add(a)
                            added = true
                        }
                    }
                    if (!added) break
                    nextToken = InnerTubeParser.extractContinuationToken(nextRoot)
                }
                allAlbums
            }.getOrDefault(emptyList())
        }

        val (featuredSongs, featuredAlbums) = coroutineScope {
            val featSongsDeferred = async {
                searchSongsPaged("feat. $trimmedName", maxExtraPages)
            }
            val withSongsDeferred = if (maxExtraPages > 0) {
                async { searchSongsPaged("with $trimmedName", (maxExtraPages - 1).coerceAtLeast(1)) }
            } else {
                null
            }
            val albumsDeferred = async {
                searchAlbumsPaged("feat. $trimmedName", maxExtraPages)
            }
            val combinedSongs = buildList {
                addAll(featSongsDeferred.await())
                if (withSongsDeferred != null) addAll(withSongsDeferred.await())
            }
            combinedSongs to albumsDeferred.await()
        }

        val collected = mutableListOf<Playlist>()
        val seenIds = mutableSetOf<String>()
        val seenTitles = mutableSetOf<String>()

        fun tryAdd(candidate: Playlist) {
            if (collected.size >= maxResults) return
            val id = candidate.playlistId
            if (!id.startsWith("MPREb_") && !id.startsWith("OLAK5uy_")) return
            if (id in ownAlbumIds || !seenIds.add(id)) return
            val titleKey = normalizeFeaturedKey(candidate.title)
            if (titleKey.isEmpty() || titleKey in ownAlbumTitles || !seenTitles.add(titleKey)) return
            collected.add(candidate)
        }

        for (track in featuredSongs) {
            val albumId = track.albumId?.takeIf {
                it.startsWith("MPREb_") || it.startsWith("OLAK5uy_")
            } ?: continue
            val albumTitle = track.cleanAlbum?.takeIf { it.isNotBlank() } ?: continue
            val artists = Track.splitArtistNames(track.artist)
            val primaryArtist = artists.firstOrNull().orEmpty()
            val primaryNorm = normalizeFeaturedKey(primaryArtist)
            if (primaryNorm == normSelfName) continue
            if (track.artistId?.removePrefix("MPLA") == normalizedSelfId) continue

            val creditedAsSecondary = artists.drop(1).any { normalizeFeaturedKey(it) == normSelfName }
            val mentionedInTitle = mentionsArtist(track.title)
            if (!creditedAsSecondary && !mentionedInTitle) continue

            tryAdd(
                Playlist(
                    playlistId = albumId,
                    title = albumTitle,
                    subtitle = primaryArtist.ifBlank { track.cleanArtist },
                    thumbnailUrl = track.thumbnailUrl,
                    isAlbum = true,
                    isExplicit = track.isExplicit
                )
            )
        }

        for (album in featuredAlbums) {
            val artistParts = Track.splitArtistNames(album.cleanArtistSubtitle)
            val primaryNorm = artistParts.firstOrNull()?.let(::normalizeFeaturedKey).orEmpty()
            if (primaryNorm == normSelfName) continue

            val creditedAsSecondary = artistParts.drop(1).any { normalizeFeaturedKey(it) == normSelfName }
            val mentionedInTitle = mentionsArtist(album.title)
            if (!creditedAsSecondary && !mentionedInTitle) continue

            tryAdd(album.copy(isAlbum = true))
        }

        return collected
    }

    /**
     * Fetches the complete discography (all Albums, all Singles & EPs, or all Featured on releases)
     * for an artist, paginating continuation tokens so every release is returned.
     */
    suspend fun fetchArtistDiscography(
        browseId: String,
        params: String?,
        fallbackArtist: String? = null
    ): Result<List<Playlist>> {
        if (browseId.startsWith(ARTIST_FEATURED_ON_BROWSE_PREFIX)) {
            return runCatchingCancellable {
                val targetArtistId = browseId.removePrefix(ARTIST_FEATURED_ON_BROWSE_PREFIX)
                val targetName = params?.takeIf { it.isNotBlank() } ?: fallbackArtist.orEmpty()
                val cachedOwn = artistOwnDiscographyCache[targetArtistId.removePrefix("MPLA")]
                fetchArtistFeaturedOnReleases(
                    artistId = targetArtistId,
                    artistName = targetName,
                    ownAlbumIds = cachedOwn?.first.orEmpty(),
                    ownAlbumTitles = cachedOwn?.second.orEmpty(),
                    maxResults = 60,
                    maxExtraPages = 3
                )
            }
        }
        return runCatchingCancellable {
            val response = runCatchingCancellable {
                innerTubeClient.browse(browseId = browseId, params = params, includeAuth = false)
            }.getOrElse {
                innerTubeClient.browse(browseId = browseId, params = params, includeAuth = true)
            }
            val (firstPage, firstToken) = InnerTubeParser.parseArtistDiscographyBrowse(
                root = response,
                fallbackArtist = fallbackArtist
            )
            val releases = firstPage.toMutableList()
            val seenIds = releases.mapTo(mutableSetOf()) { it.playlistId }

            var nextToken = firstToken
            val visitedTokens = mutableSetOf<String>()
            var page = 0
            while (!nextToken.isNullOrBlank() && visitedTokens.add(nextToken) && page < 8) {
                page++
                val nextRoot = runCatchingCancellable {
                    innerTubeClient.browseContinuation(continuation = nextToken, includeAuth = false)
                }.getOrNull() ?: break
                val (more, followingToken) = InnerTubeParser.parseArtistDiscographyBrowse(
                    root = nextRoot,
                    fallbackArtist = fallbackArtist
                )
                var addedAny = false
                for (item in more) {
                    if (seenIds.add(item.playlistId)) {
                        releases.add(item)
                        addedAny = true
                    }
                }
                if (!addedAny) break
                nextToken = followingToken
            }
            releases
        }
    }

    /**
     * Fetches the authenticated user's Google/YTM display name, handle, and avatar URL and updates [AuthManager].
     */
    suspend fun fetchAccountProfile(): Result<String> {
        return runCatchingCancellable {
            innerTubeClient.syncAuthenticatedSessionConfig()
            val response = innerTubeClient.accountMenu()
            val profile = InnerTubeParser.parseAccountProfile(response)
            if (profile != null) {
                authManager.updateAccountProfile(
                    accountName = profile.displayName,
                    accountHandle = profile.handle,
                    avatarUrl = profile.avatarUrl
                )
                appPreferences.addSyncLog("Account profile refreshed: ${profile.displayName}")
                profile.displayName
            } else {
                val fallbackName = InnerTubeParser.parseAccountName(response)
                    ?: "YouTube Music Account"
                authManager.updateAccountName(fallbackName)
                fallbackName
            }
        }
    }

    /**
     * Clears only remote-synced account state (liked flags, subscribed artists, non-downloaded
     * remote playlists/albums, and cached Home feed) when switching Google accounts or signing out,
     * while preserving all offline Downloads, Local Files playlists, and App Settings.
     */
    suspend fun clearRemoteSyncedAccountLibrary() {
        withContext(Dispatchers.IO) {
            runCatching {
                HomeFeedCache.clear(appContext)
                trackDao.clearAllLikedStates()
                artistDao.clearAllSubscribedArtists()
                val downloadedCollectionIds = playlistDao.getPlaylistIdsWithDownloadedTracks().toSet()

                val existingPlaylists = playlistDao.getPlaylistsByType(isAlbum = false)
                val preservedPlaylists = existingPlaylists.filter { entity ->
                    !isOfflineLocalPlaylistId(entity.playlistId) &&
                        (entity.playlistId in downloadedCollectionIds ||
                            entity.playlistId.removePrefix("VL") in downloadedCollectionIds)
                }
                playlistDao.clearRemotePlaylistsByType(isAlbum = false)
                if (preservedPlaylists.isNotEmpty()) {
                    playlistDao.upsertPlaylists(preservedPlaylists)
                }

                val existingAlbums = playlistDao.getPlaylistsByType(isAlbum = true)
                val preservedAlbums = existingAlbums.filter { entity ->
                    entity.playlistId in downloadedCollectionIds ||
                        entity.playlistId.removePrefix("VL") in downloadedCollectionIds
                }
                playlistDao.clearRemotePlaylistsByType(isAlbum = true)
                if (preservedAlbums.isNotEmpty()) {
                    playlistDao.upsertPlaylists(preservedAlbums)
                }
            }
        }
    }

    /**
     * Synchronizes the authenticated user's Liked Songs (`FEmusic_liked_videos` / `VLLM` / `LM`),
     * Saved Playlists (`FEmusic_liked_playlists`), Saved Albums (`FEmusic_liked_albums`),
     * and Subscribed Artists (`FEmusic_liked_artists`) from YouTube Music into Room, cleanly
     * reconciling removed/unsaved tracks and unsubscribed artists so local state never goes stale.
     */
    suspend fun syncLibrary(): Result<LibrarySyncSummary> = runCatchingCancellable {
        innerTubeClient.syncAuthenticatedSessionConfig()
        coroutineScope {
            val likedResultDeferred = async {
                val candidates = listOf(
                    InnerTubeClient.BROWSE_LIKED_SONGS,
                    InnerTubeClient.BROWSE_LIKED_SONGS_FALLBACK,
                    InnerTubeClient.BROWSE_LIKED_SONGS_LM
                )
                var fetchedAnyResponse = false
                var resultEntities = InnerTubeParser.BrowseEntities()
                for (browseId in candidates) {
                    val (succeeded, fetched) = fetchMultiPageBrowseEntitiesChecked(
                        browseId = browseId,
                        maxContinuationPages = 15
                    )
                    if (succeeded) {
                        fetchedAnyResponse = true
                    }
                    if (fetched.tracks.isNotEmpty()) {
                        resultEntities = fetched
                        break
                    }
                }
                fetchedAnyResponse to resultEntities
            }

            val playlistsDeferred = async {
                val (primaryOk, primary) = fetchMultiPagePlaylistsChecked(
                    browseId = InnerTubeClient.BROWSE_LIKED_PLAYLISTS,
                    isAlbum = false,
                    maxContinuationPages = 1
                )
                val (ok, source) = if (primaryOk && primary.isNotEmpty()) {
                    true to primary
                } else {
                    val fallbackResult = runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIBRARY_LANDING)
                        InnerTubeParser.parseBrowsePlaylists(root, isAlbum = false)
                    }
                    if (fallbackResult.isSuccess) {
                        true to fallbackResult.getOrDefault(emptyList())
                    } else {
                        primaryOk to primary
                    }
                }
                val filtered = source
                    .filter { item ->
                        !item.playlistId.startsWith("MPREb_") &&
                            !item.playlistId.startsWith("OLAK5uy_")
                    }
                    .map { it.copy(isAlbum = false, isExplicit = false) }
                    .distinctBy { it.playlistId }
                ok to filtered
            }

            val albumsDeferred = async {
                val (albumsOk, rawAlbums) = fetchMultiPagePlaylistsChecked(
                    browseId = InnerTubeClient.BROWSE_LIKED_ALBUMS,
                    isAlbum = true,
                    maxContinuationPages = 1
                )
                val filtered = rawAlbums
                    .filter { item ->
                        item.playlistId.startsWith("MPREb_") ||
                            item.playlistId.startsWith("OLAK5uy_")
                    }
                    .map { it.copy(isAlbum = true) }
                    .distinctBy { it.playlistId }
                albumsOk to filtered
            }

            // Query authoritative Subscriptions endpoint (FEmusic_liked_artists) so unsubscribed
            // artists never get re-added from track/album corpus endpoints.
            val artistsDeferred = async {
                val (subsOk, subsEntities) = fetchMultiPageBrowseEntitiesChecked(
                    browseId = InnerTubeClient.BROWSE_LIKED_ARTISTS_SUBSCRIPTIONS,
                    maxContinuationPages = 1
                )
                if (subsOk) {
                    val normalized = subsEntities.artists
                        .map { it.copy(artistId = it.artistId.removePrefix("MPLA").trim()) }
                        .distinctBy { it.artistId }
                    true to normalized
                } else {
                    val (fallbackOk, fallbackEntities) = fetchMultiPageBrowseEntitiesChecked(
                        browseId = InnerTubeClient.BROWSE_SUBSCRIBED_ARTISTS,
                        maxContinuationPages = 1
                    )
                    val normalized = fallbackEntities.artists
                        .map { it.copy(artistId = it.artistId.removePrefix("MPLA").trim()) }
                        .distinctBy { it.artistId }
                    fallbackOk to normalized
                }
            }

            val (likedFetchSucceeded, likedBrowse) = likedResultDeferred.await()
            val remoteLiked = likedBrowse.tracks
            val (playlistsFetchSucceeded, remotePlaylists) = playlistsDeferred.await()
            val playlistIdSet = remotePlaylists.map { it.playlistId }.toSet()
            val (albumsFetchSucceeded, rawRemoteAlbums) = albumsDeferred.await()
            val remoteAlbums = rawRemoteAlbums.filter { it.playlistId !in playlistIdSet }
            val (artistsFetchSucceeded, remoteArtists) = artistsDeferred.await()

            val now = System.currentTimeMillis()
            recentlyUnlikedAtMs.entries.removeIf { (_, ts) -> (now - ts) > 120_000L }
            recentlyRemovedAlbumAtMs.entries.removeIf { (_, ts) -> (now - ts) > 120_000L }
            recentlyUnsubscribedArtistAtMs.entries.removeIf { (_, ts) -> (now - ts) > 120_000L }

            // Reconcile liked/library songs cleanly so unsaving an album or unliking songs
            // never leaves orphaned stale tracks in Library -> Songs.
            if (likedFetchSucceeded) {
                val effectiveRemoteLiked = remoteLiked.filter { track ->
                    val unlikedTs = recentlyUnlikedAtMs[track.videoId]
                    if (unlikedTs != null && (now - unlikedTs) <= 120_000L) {
                        // YouTube's read replica may lag briefly; re-confirm removal server-side
                        runCatchingCancellable {
                            innerTubeClient.setTrackLikeRemote(track.videoId, false)
                            innerTubeClient.removeTrackFromPlaylistRemote("LM", track.videoId)
                        }
                        false
                    } else {
                        true
                    }
                }
                if (effectiveRemoteLiked.isEmpty()) {
                    trackDao.clearAllLikedStates()
                } else {
                    val remoteLikedIdSet = effectiveRemoteLiked.map { it.videoId }.toSet()
                    val existingById = trackDao
                        .getTracksByIds(effectiveRemoteLiked.map { it.videoId })
                        .associateBy { it.videoId }

                    val likedEntities = effectiveRemoteLiked.mapIndexed { index, remote ->
                        val existingEntity = existingById[remote.videoId]
                        val local = existingEntity?.toDomain()
                        remote.copy(
                            thumbnailUrl = remote.highResThumbnailUrl ?: local?.highResThumbnailUrl,
                            isLiked = true,
                            downloadState = local?.downloadState ?: DownloadState.NOT_DOWNLOADED
                        ).toEntity(
                            downloadedAtEpochMs = existingEntity?.downloadedAtEpochMs ?: 0L,
                            updatedAtEpochMs = existingEntity?.updatedAtEpochMs ?: (now - index)
                        )
                    }
                    trackDao.upsertTracks(likedEntities)

                    val staleLikedIds = trackDao.getLikedTrackIds().filter { it !in remoteLikedIdSet }
                    for (chunk in staleLikedIds.chunked(500)) {
                        trackDao.clearLikedForIds(chunk)
                    }
                }
            }

            val downloadedCollectionIds = playlistDao.getPlaylistIdsWithDownloadedTracks().toSet()

            // Only update playlists when the network fetch actually succeeded — never wipe cached
            // playlists while offline! Always preserve playlists that contain downloaded tracks.
            if (playlistsFetchSucceeded) {
                val existingPlaylists = playlistDao.getPlaylistsByType(isAlbum = false)
                val customCoverById = existingPlaylists
                    .filter { it.thumbnailUrl?.startsWith("file://") == true }
                    .associate { it.playlistId to it.thumbnailUrl!! }
                val remoteIds = remotePlaylists.map { it.playlistId }.toSet()
                val preservedDownloadedPlaylists = existingPlaylists.filter { entity ->
                    entity.playlistId !in remoteIds &&
                        !isOfflineLocalPlaylistId(entity.playlistId) &&
                        (entity.playlistId in downloadedCollectionIds ||
                            entity.playlistId.removePrefix("VL") in downloadedCollectionIds)
                }
                playlistDao.clearRemotePlaylistsByType(isAlbum = false)
                if (remotePlaylists.isNotEmpty()) {
                    playlistDao.upsertPlaylists(
                        remotePlaylists.map { pl ->
                            val custom = customCoverById[pl.playlistId]
                                ?: customCoverById[pl.playlistId.removePrefix("VL")]
                                ?: customCoverById["VL${pl.playlistId}"]
                            (if (custom != null) pl.copy(thumbnailUrl = custom) else pl).toEntity()
                        }
                    )
                }
                if (preservedDownloadedPlaylists.isNotEmpty()) {
                    playlistDao.upsertPlaylists(preservedDownloadedPlaylists)
                }
            }

            if (albumsFetchSucceeded) {
                val effectiveRemoteAlbums = remoteAlbums.filter { album ->
                    val removedTs = recentlyRemovedAlbumAtMs[album.playlistId]
                        ?: recentlyRemovedAlbumAtMs[album.playlistId.removePrefix("VL")]
                    if (removedTs != null && (now - removedTs) <= 45_000L) {
                        runCatchingCancellable {
                            syncAlbumSaveRemote(albumId = album.playlistId, albumPage = null, save = false)
                        }
                        false
                    } else {
                        true
                    }
                }
                val existingAlbums = playlistDao.getPlaylistsByType(isAlbum = true)
                val remoteAlbumIds = effectiveRemoteAlbums.map { it.playlistId }.toSet()
                val preservedDownloadedAlbums = existingAlbums.filter { entity ->
                    val isRecentlyRemoved = recentlyRemovedAlbumAtMs.containsKey(entity.playlistId) ||
                        recentlyRemovedAlbumAtMs.containsKey(entity.playlistId.removePrefix("VL"))
                    !isRecentlyRemoved &&
                        entity.playlistId !in remoteAlbumIds &&
                        (entity.playlistId in downloadedCollectionIds ||
                            entity.playlistId.removePrefix("VL") in downloadedCollectionIds)
                }
                playlistDao.clearRemotePlaylistsByType(isAlbum = true)
                if (effectiveRemoteAlbums.isNotEmpty()) {
                    playlistDao.upsertPlaylists(effectiveRemoteAlbums.map { it.toEntity() })
                }
                if (preservedDownloadedAlbums.isNotEmpty()) {
                    playlistDao.upsertPlaylists(preservedDownloadedAlbums)
                }
            }

            // Reconcile subscribed artists cleanly against server truth
            if (artistsFetchSucceeded) {
                val effectiveRemoteArtists = remoteArtists.filter { artist ->
                    val cleanId = artist.artistId.removePrefix("MPLA").trim()
                    val unsubTs = recentlyUnsubscribedArtistAtMs[cleanId]
                    if (unsubTs != null && (now - unsubTs) <= 45_000L) {
                        runCatchingCancellable {
                            unsubscribeArtistRemoteBestEffort(cleanId)
                        }
                        false
                    } else {
                        true
                    }
                }
                artistDao.clearAllSubscribedArtists()
                if (effectiveRemoteArtists.isNotEmpty()) {
                    val artistEntities = effectiveRemoteArtists.mapIndexed { idx, artist ->
                        ArtistEntity(
                            artistId = artist.artistId.removePrefix("MPLA").trim(),
                            name = artist.name,
                            subtitle = artist.subtitle,
                            thumbnailUrl = artist.highResThumbnailUrl,
                            isSubscribed = true,
                            updatedAtEpochMs = now - idx
                        )
                    }
                    artistDao.upsertArtists(artistEntities)
                }
            }

            val totalArtistsCount = artistDao.getSubscribedArtists().size

            LibrarySyncSummary(
                likedSongsCount = remoteLiked.size,
                playlistsCount = remotePlaylists.size,
                albumsCount = remoteAlbums.size,
                artistsCount = totalArtistsCount
            ).also { summary ->
                appPreferences.addSyncLog(
                    "Library synced: ${summary.likedSongsCount} liked, " +
                        "${summary.playlistsCount} playlists, ${summary.albumsCount} albums, " +
                        "${summary.artistsCount} artists"
                )
            }
        }
    }.onFailure { err ->
        if (err !is CancellationException) {
            appPreferences.addSyncLog("Library sync error: ${err.localizedMessage ?: "Failed"}")
        }
    }

    private suspend fun fetchMultiPageBrowseEntitiesChecked(
        browseId: String,
        maxContinuationPages: Int
    ): Pair<Boolean, InnerTubeParser.BrowseEntities> {
        val allTracks = mutableListOf<Track>()
        val allArtists = mutableListOf<ArtistItem>()
        val allAlbums = mutableListOf<Playlist>()
        val allPlaylists = mutableListOf<Playlist>()
        val allReferencedAlbums = mutableListOf<Playlist>()

        val firstPage = runCatching {
            val root = innerTubeClient.browse(browseId)
            val mixed = InnerTubeParser.parseBrowseMixedEntities(root)
            val fallbackTracks = if (mixed.tracks.isEmpty()) {
                InnerTubeParser.parseBrowseTracks(root)
            } else {
                mixed.tracks
            }
            mixed.copy(tracks = fallbackTracks)
        }.getOrNull() ?: return (false to InnerTubeParser.BrowseEntities())

        allTracks.addAll(firstPage.tracks)
        allArtists.addAll(firstPage.artists)
        allAlbums.addAll(firstPage.albums)
        allPlaylists.addAll(firstPage.playlists)
        allReferencedAlbums.addAll(firstPage.referencedAlbums)

        var nextToken = firstPage.nextContinuationToken
        var pageCount = 0
        while (!nextToken.isNullOrBlank() && pageCount < maxContinuationPages) {
            pageCount++
            val tokenToFetch = nextToken
            val nextPage = runCatching {
                val root = innerTubeClient.browseContinuation(tokenToFetch)
                InnerTubeParser.parseBrowseMixedEntities(root)
            }.getOrNull() ?: break

            allTracks.addAll(nextPage.tracks)
            allArtists.addAll(nextPage.artists)
            allAlbums.addAll(nextPage.albums)
            allPlaylists.addAll(nextPage.playlists)
            allReferencedAlbums.addAll(nextPage.referencedAlbums)
            nextToken = nextPage.nextContinuationToken
        }

        return true to InnerTubeParser.BrowseEntities(
            tracks = allTracks.distinctBy { it.videoId },
            artists = allArtists.distinctBy { it.artistId },
            albums = allAlbums.distinctBy { it.playlistId },
            playlists = allPlaylists.distinctBy { it.playlistId },
            referencedAlbums = allReferencedAlbums.distinctBy { it.playlistId },
            nextContinuationToken = nextToken
        )
    }

    private suspend fun fetchMultiPageBrowseEntities(
        browseId: String,
        maxContinuationPages: Int
    ): InnerTubeParser.BrowseEntities {
        val allTracks = mutableListOf<Track>()
        val allArtists = mutableListOf<ArtistItem>()
        val allAlbums = mutableListOf<Playlist>()
        val allPlaylists = mutableListOf<Playlist>()
        val allReferencedAlbums = mutableListOf<Playlist>()

        val firstPage = runCatching {
            val root = innerTubeClient.browse(browseId)
            val mixed = InnerTubeParser.parseBrowseMixedEntities(root)
            val fallbackTracks = if (mixed.tracks.isEmpty()) {
                InnerTubeParser.parseBrowseTracks(root)
            } else {
                mixed.tracks
            }
            mixed.copy(tracks = fallbackTracks)
        }.getOrNull() ?: return InnerTubeParser.BrowseEntities()

        allTracks.addAll(firstPage.tracks)
        allArtists.addAll(firstPage.artists)
        allAlbums.addAll(firstPage.albums)
        allPlaylists.addAll(firstPage.playlists)
        allReferencedAlbums.addAll(firstPage.referencedAlbums)

        var nextToken = firstPage.nextContinuationToken
        var pageCount = 0
        while (!nextToken.isNullOrBlank() && pageCount < maxContinuationPages) {
            pageCount++
            val tokenToFetch = nextToken
            val nextPage = runCatching {
                val root = innerTubeClient.browseContinuation(tokenToFetch)
                InnerTubeParser.parseBrowseMixedEntities(root)
            }.getOrNull() ?: break

            allTracks.addAll(nextPage.tracks)
            allArtists.addAll(nextPage.artists)
            allAlbums.addAll(nextPage.albums)
            allPlaylists.addAll(nextPage.playlists)
            allReferencedAlbums.addAll(nextPage.referencedAlbums)
            nextToken = nextPage.nextContinuationToken
        }

        return InnerTubeParser.BrowseEntities(
            tracks = allTracks.distinctBy { it.videoId },
            artists = allArtists.distinctBy { it.artistId },
            albums = allAlbums.distinctBy { it.playlistId },
            playlists = allPlaylists.distinctBy { it.playlistId },
            referencedAlbums = allReferencedAlbums.distinctBy { it.playlistId },
            nextContinuationToken = nextToken
        )
    }

    private suspend fun fetchMultiPagePlaylistsChecked(
        browseId: String,
        isAlbum: Boolean,
        maxContinuationPages: Int
    ): Pair<Boolean, List<Playlist>> {
        val all = mutableListOf<Playlist>()
        val firstRoot = runCatching { innerTubeClient.browse(browseId) }.getOrNull()
            ?: return false to emptyList()
        all.addAll(InnerTubeParser.parseBrowsePlaylists(firstRoot, isAlbum = isAlbum))

        var nextToken = InnerTubeParser.extractContinuationToken(firstRoot)
        var pageCount = 0
        while (!nextToken.isNullOrBlank() && pageCount < maxContinuationPages) {
            pageCount++
            val tokenToFetch = nextToken
            val nextRoot = runCatching { innerTubeClient.browseContinuation(tokenToFetch) }.getOrNull()
                ?: break
            all.addAll(InnerTubeParser.parseBrowsePlaylists(nextRoot, isAlbum = isAlbum))
            nextToken = InnerTubeParser.extractContinuationToken(nextRoot)
        }
        return true to all.distinctBy { it.playlistId }
    }

    private suspend fun fetchMultiPagePlaylists(
        browseId: String,
        isAlbum: Boolean,
        maxContinuationPages: Int
    ): List<Playlist> = fetchMultiPagePlaylistsChecked(
        browseId = browseId,
        isAlbum = isAlbum,
        maxContinuationPages = maxContinuationPages
    ).second

    val downloadedCollectionIds: StateFlow<Set<String>> = appPreferences.downloadedCollectionIds

    fun unmarkCollectionDownloaded(playlistId: String) {
        appPreferences.unmarkCollectionDownloaded(playlistId)
    }

    /**
     * Ensures a downloaded playlist or album and its track memberships are persisted in Room
     * so they always remain visible under Downloads -> Playlists / Albums when completely offline.
     */
    suspend fun ensureCollectionCachedForOffline(
        playlist: Playlist,
        tracks: List<Track>
    ) = withContext(Dispatchers.IO) {
        if (playlist.playlistId.isBlank() || tracks.isEmpty()) return@withContext
        appPreferences.markCollectionDownloaded(playlist.playlistId)
        val existing = playlistDao.getPlaylistById(playlist.playlistId)
        val truePlaylistCoverUrl = playlist.highResThumbnailUrl ?: existing?.thumbnailUrl
        val mergedPlaylist = playlist.copy(
            title = playlist.title.ifBlank { existing?.title ?: "Playlist" },
            subtitle = playlist.subtitle ?: existing?.subtitle,
            thumbnailUrl = truePlaylistCoverUrl ?: tracks.firstOrNull()?.highResThumbnailUrl,
            trackCount = maxOf(playlist.trackCount ?: 0, tracks.size)
        )
        playlistDao.upsertPlaylist(mergedPlaylist.toEntity())
        // Save the collection's own cover offline under its dedicated `pl_` key so it is never
        // overwritten by the first track's album art when viewed offline.
        if (!truePlaylistCoverUrl.isNullOrBlank()) {
            runCatching {
                artworkLoader?.downloadAndSaveOfflineArtwork(
                    videoId = ArtworkLoader.playlistCoverKey(playlist.playlistId),
                    remoteUrl = truePlaylistCoverUrl
                )
            }
        }
        upsertTracksPreservingTimestamps(tracks)
        val crossRefs = tracks.mapIndexed { index, track ->
            PlaylistTrackCrossRef(
                playlistId = playlist.playlistId,
                videoId = track.videoId,
                position = index
            )
        }
        playlistDao.clearPlaylistTracks(playlist.playlistId)
        playlistDao.upsertPlaylistTrackCrossRefs(crossRefs)
    }

    /**
     * Fetches tracks belonging to a [Playlist] or Album from YouTube Music (paginating past 100 songs),
     * caches them in Room, and falls back to locally cached playlist tracks if offline.
     */
    suspend fun fetchPlaylistTracks(playlist: Playlist): Result<List<Track>> {
        if (isOfflineLocalPlaylistId(playlist.playlistId)) {
            val localTracks = playlistDao.getTracksForPlaylist(playlist.playlistId).map(TrackEntity::toDomain)
            return Result.success(localTracks)
        }

        val browseId = normalizeBrowseId(playlist.playlistId)
        val networkAttempt = runCatching {
            val response = innerTubeClient.browse(browseId)
            val allRemoteTracks = InnerTubeParser.parseBrowseTracks(
                root = response,
                fallbackAlbum = if (playlist.isAlbum) playlist.title else null,
                fallbackThumbnailUrl = playlist.highResThumbnailUrl
            ).toMutableList()
            val seenIds = allRemoteTracks.mapTo(mutableSetOf()) { it.videoId }
            if (!playlist.isAlbum) {
                var nextToken = InnerTubeParser.extractPlaylistTrackContinuationToken(response)
                val visitedTokens = mutableSetOf<String>()
                var contPage = 0
                while (!nextToken.isNullOrBlank() &&
                    visitedTokens.add(nextToken) &&
                    contPage < MAX_PLAYLIST_CONTINUATION_PAGES
                ) {
                    contPage++
                    val nextRoot = runCatchingCancellable {
                        innerTubeClient.browseContinuation(nextToken, includeAuth = true)
                    }.getOrNull() ?: break
                    val pageTracks = InnerTubeParser.parseBrowseTracks(
                        root = nextRoot,
                        fallbackAlbum = null,
                        fallbackThumbnailUrl = playlist.highResThumbnailUrl
                    )
                    var addedAny = false
                    for (t in pageTracks) {
                        if (seenIds.add(t.videoId)) {
                            allRemoteTracks.add(t)
                            addedAny = true
                        }
                    }
                    if (!addedAny) break
                    nextToken = InnerTubeParser.extractPlaylistTrackContinuationToken(nextRoot)
                }
            }
            val merged = mergeWithLocalState(allRemoteTracks)
            if (merged.isNotEmpty()) {
                upsertTracksPreservingTimestamps(merged)
                val crossRefs = merged.mapIndexed { index, track ->
                    PlaylistTrackCrossRef(
                        playlistId = playlist.playlistId,
                        videoId = track.videoId,
                        position = index
                    )
                }
                playlistDao.clearPlaylistTracks(playlist.playlistId)
                playlistDao.upsertPlaylistTrackCrossRefs(crossRefs)
            }
            merged
        }

        if (networkAttempt.isSuccess) {
            networkAttempt.getOrNull()?.let { fetchedTracks ->
                autoDownloadIfCollectionDownloaded(playlist.playlistId, fetchedTracks)
            }
            return networkAttempt
        }

        // Offline fallback: return cached tracks from Room if available
        val cached = playlistDao.getTracksForPlaylist(playlist.playlistId).map(TrackEntity::toDomain)
        return if (cached.isNotEmpty()) {
            Result.success(cached)
        } else {
            networkAttempt
        }
    }

    fun observeTracksForPlaylist(playlistId: String): Flow<List<Track>> {
        return playlistDao.observeTracksForPlaylist(playlistId).map { list ->
            list.map(TrackEntity::toDomain)
        }
    }

    fun observeAllPlaylistTrackCrossRefs(): Flow<List<PlaylistTrackCrossRef>> {
        return playlistDao.observeAllPlaylistTrackCrossRefs()
    }

    suspend fun getTrackById(videoId: String): Track? {
        return trackDao.getTrackById(videoId)?.toDomain()
    }

    /**
     * Returns recently played tracks (falling back to liked tracks) so Android OS MediaSession
     * `onPlaybackResumption()` and the Home Screen Widget can resume playback cleanly after process death.
     */
    suspend fun getRecentTracksForResumption(limit: Int = 15): List<Track> = withContext(Dispatchers.IO) {
        val recentIds = _recentVideoIds.value.take(limit)
        if (recentIds.isNotEmpty()) {
            val byId = trackDao.getTracksByIds(recentIds).associateBy { it.videoId }
            val ordered = recentIds.mapNotNull { id -> byId[id]?.toDomain() }
            if (ordered.isNotEmpty()) return@withContext ordered
        }
        val likedIds = trackDao.getLikedTrackIds().take(limit)
        if (likedIds.isNotEmpty()) {
            val byId = trackDao.getTracksByIds(likedIds).associateBy { it.videoId }
            return@withContext likedIds.mapNotNull { id -> byId[id]?.toDomain() }
        }
        emptyList()
    }

    /**
     * Upserts a single [track] while preserving its existing `isLiked`, `downloadState`,
     * `downloadedAtEpochMs`, and `updatedAtEpochMs` so playing a downloaded or liked song
     * never re-sorts `Library -> Downloads` or `Library -> Liked`.
     */
    suspend fun saveTrack(track: Track) {
        val existingEntity = trackDao.getTrackById(track.videoId)
        val existing = existingEntity?.toDomain()
        val now = System.currentTimeMillis()
        val merged = if (existing != null) {
            track.copy(
                album = track.album ?: existing.album,
                artistId = track.artistId ?: existing.artistId,
                albumId = track.albumId ?: existing.albumId,
                durationSeconds = track.durationSeconds ?: existing.durationSeconds,
                thumbnailUrl = track.thumbnailUrl ?: existing.thumbnailUrl,
                musicVideoType = track.musicVideoType ?: existing.musicVideoType,
                isLiked = existing.isLiked,
                downloadState = existing.downloadState
            )
        } else {
            track
        }
        trackDao.upsertTrack(
            merged.toEntity(
                downloadedAtEpochMs = existingEntity?.downloadedAtEpochMs ?: 0L,
                updatedAtEpochMs = existingEntity?.updatedAtEpochMs ?: now
            )
        )
    }

    private suspend fun upsertTracksPreservingTimestamps(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val existingById = trackDao
            .getTracksByIds(tracks.map { it.videoId })
            .associateBy { it.videoId }
        val now = System.currentTimeMillis()
        val entities = tracks.mapIndexed { idx, track ->
            val existingEntity = existingById[track.videoId]
            val existing = existingEntity?.toDomain()
            val merged = if (existing != null) {
                track.copy(
                    album = track.album ?: existing.album,
                    artistId = track.artistId ?: existing.artistId,
                    albumId = track.albumId ?: existing.albumId,
                    durationSeconds = track.durationSeconds ?: existing.durationSeconds,
                    thumbnailUrl = track.thumbnailUrl ?: existing.thumbnailUrl,
                    musicVideoType = track.musicVideoType ?: existing.musicVideoType,
                    isLiked = existing.isLiked,
                    downloadState = existing.downloadState
                )
            } else {
                track
            }
            merged.toEntity(
                downloadedAtEpochMs = existingEntity?.downloadedAtEpochMs ?: 0L,
                updatedAtEpochMs = existingEntity?.updatedAtEpochMs ?: (now - idx)
            )
        }
        trackDao.upsertTracks(entities)
    }

    private val mutationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentlyUnlikedAtMs = ConcurrentHashMap<String, Long>()
    private val recentlyRemovedAlbumAtMs = ConcurrentHashMap<String, Long>()
    private val recentlyUnsubscribedArtistAtMs = ConcurrentHashMap<String, Long>()

    suspend fun toggleLike(track: Track): Boolean {
        val existing = trackDao.getTrackById(track.videoId)
        val newLiked = !(existing?.isLiked ?: track.isLiked)
        if (existing == null) {
            trackDao.upsertTrack(track.copy(isLiked = newLiked).toEntity())
        } else {
            trackDao.updateLikedState(track.videoId, newLiked)
        }

        if (newLiked) {
            recentlyUnlikedAtMs.remove(track.videoId)
            autoDownloadIfCollectionDownloaded("LM", listOf(track))
        } else {
            recentlyUnlikedAtMs[track.videoId] = System.currentTimeMillis()
        }
        onTrackLikeChanged?.invoke(track, newLiked)

        if (authManager.isSignedIn && !track.isLocalFile) {
            // Execute remote mutation on an independent non-cancellable IO scope so UI navigation,
            // sheet dismissal, or app switching NEVER aborts an in-flight unlike sync!
            mutationScope.launch {
                val remoteIds = linkedSetOf(track.videoId)
                var removeLikeParams: String? = null
                val removeFeedbackTokens = linkedSetOf<String>()
                val setVideoIdByTrack = linkedMapOf<String, String>()
                val alreadyUnlikedIds = linkedSetOf<String>()

                runCatchingCancellable {
                    innerTubeClient.syncAuthenticatedSessionConfig()
                }

                // Include any cached ATV/OMV counterpart IDs immediately
                if (!newLiked) {
                    streamResolver?.getEffectiveCacheKey(track.videoId)
                        ?.takeIf { it.isNotBlank() && !it.startsWith(StreamResolver.RAW_VIDEO_CACHE_PREFIX) }
                        ?.let { remoteIds.add(it) }
                    streamResolver?.getMatchingVideoIdsForCacheKey(track.videoId)
                        ?.filter { it.isNotBlank() && !it.startsWith(Track.LOCAL_TRACK_PREFIX) }
                        ?.let { remoteIds.addAll(it) }
                }

                var anySucceeded = false
                var lastError: Throwable? = null

                // Step 1 (IMMEDIATE, 0ms pre-fetch delay!): Fire like/like or like/removelike right away
                for (vid in remoteIds.toList()) {
                    val res = runCatchingCancellable {
                        innerTubeClient.setTrackLikeRemote(
                            videoId = vid,
                            isLiked = newLiked,
                            removeLikeParams = null
                        )
                    }
                    if (res.isSuccess) {
                        anySucceeded = true
                        if (!newLiked) {
                            alreadyUnlikedIds.add(vid)
                            recentlyUnlikedAtMs[vid] = System.currentTimeMillis()
                        } else {
                            recentlyUnlikedAtMs.remove(vid)
                        }
                    } else {
                        lastError = res.exceptionOrNull()
                    }
                }

                // Step 2 (UNLIKE ONLY): Authoritative counterpart discovery + LM playlist removal
                // Catches OMV vs ATV videoId mismatches, server removeLikeParams, library feedback tokens,
                // and exact playlistSetVideoId entries in Liked Music ("LM").
                if (!newLiked) {
                    coroutineScope {
                        val nextDeferred = async {
                            runCatchingCancellable {
                                val authNextRoot = innerTubeClient.next(
                                    videoId = track.videoId,
                                    playlistId = "RDAMVM${track.videoId}",
                                    includeAuth = true
                                )
                                val meta = InnerTubeParser.extractTrackUnlikeMetaFromNext(authNextRoot, track.videoId)
                                val atvId = InnerTubeParser.extractCounterpartAtvVideoId(authNextRoot, track.videoId)
                                meta to atvId
                            }.getOrNull()
                        }
                        val likedBrowseDeferred = async {
                            runCatchingCancellable {
                                val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS, includeAuth = true)
                                InnerTubeParser.extractTrackRemoveMetaFromLibraryBrowse(
                                    root = root,
                                    targetVideoIds = remoteIds,
                                    matchTitle = track.title,
                                    matchArtist = track.cleanArtist
                                )
                            }.getOrNull()
                        }
                        val vllmBrowseDeferred = async {
                            runCatchingCancellable {
                                val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS_FALLBACK, includeAuth = true)
                                InnerTubeParser.extractTrackRemoveMetaFromLibraryBrowse(
                                    root = root,
                                    targetVideoIds = remoteIds,
                                    matchTitle = track.title,
                                    matchArtist = track.cleanArtist
                                )
                            }.getOrNull()
                        }

                        nextDeferred.await()?.let { (meta, atvId) ->
                            remoteIds.addAll(meta.candidateVideoIds)
                            if (removeLikeParams == null) removeLikeParams = meta.removeLikeParams
                            meta.removeFeedbackToken?.takeIf { it.isNotBlank() }?.let { removeFeedbackTokens.add(it) }
                            atvId?.takeIf { it.isNotBlank() }?.let { remoteIds.add(it) }
                        }
                        listOfNotNull(likedBrowseDeferred.await(), vllmBrowseDeferred.await()).forEach { meta ->
                            remoteIds.addAll(meta.matchedVideoIds)
                            removeFeedbackTokens.addAll(meta.feedbackTokens)
                            setVideoIdByTrack.putAll(meta.setVideoIds)
                        }
                    }

                    for (id in remoteIds) {
                        if (id != track.videoId) {
                            runCatching { trackDao.updateLikedState(id, false) }
                        }
                        recentlyUnlikedAtMs[id] = System.currentTimeMillis()
                    }

                    if (removeFeedbackTokens.isNotEmpty()) {
                        val fbRes = runCatchingCancellable {
                            innerTubeClient.sendFeedback(removeFeedbackTokens.toList())
                        }
                        if (fbRes.isSuccess) {
                            anySucceeded = true
                        } else {
                            lastError = fbRes.exceptionOrNull()
                        }
                    }

                    // Send like/removelike for any newly discovered counterpart IDs OR with server removeLikeParams
                    for (vid in remoteIds) {
                        val needsParamsOrNewId = (vid !in alreadyUnlikedIds) || !removeLikeParams.isNullOrBlank()
                        if (needsParamsOrNewId) {
                            val res = runCatchingCancellable {
                                innerTubeClient.setTrackLikeRemote(
                                    videoId = vid,
                                    isLiked = false,
                                    removeLikeParams = removeLikeParams
                                )
                            }
                            if (res.isSuccess) {
                                anySucceeded = true
                                recentlyUnlikedAtMs[vid] = System.currentTimeMillis()
                            } else {
                                lastError = res.exceptionOrNull()
                            }
                        }

                        val setId = setVideoIdByTrack[vid]
                        val lmRes = runCatchingCancellable {
                            innerTubeClient.removeTrackFromPlaylistRemote("LM", vid, setVideoId = setId)
                        }
                        if (lmRes.isSuccess) {
                            anySucceeded = true
                        }
                    }

                    // If NO other liked songs remain from this track's artist, clean up orphaned artist subscription
                    runCatchingCancellable {
                        val remainingLiked = trackDao.getLikedTrackEntities().map(TrackEntity::toDomain)
                        val targetArtistId = track.artistId?.removePrefix("MPLA")?.trim()?.takeIf { it.isNotBlank() }
                        val primaryArtistLower = track.cleanArtist
                            .split(",", "&", "feat.", "ft.", "•")
                            .firstOrNull()?.trim()?.lowercase().orEmpty()
                        val stillHasLikedSongForArtist = remainingLiked.any { other ->
                            val otherAid = other.artistId?.removePrefix("MPLA")?.trim()
                            val matchesId = targetArtistId != null && otherAid == targetArtistId
                            val matchesName = primaryArtistLower.isNotBlank() &&
                                other.cleanArtist.lowercase().contains(primaryArtistLower)
                            matchesId || matchesName
                        }
                        if (!stillHasLikedSongForArtist && targetArtistId != null) {
                            val subscribed = artistDao.getArtistById(targetArtistId)
                            if (subscribed != null) {
                                recentlyUnsubscribedArtistAtMs[targetArtistId] = System.currentTimeMillis()
                                artistDao.deleteArtistById(targetArtistId)
                                unsubscribeArtistRemoteBestEffort(targetArtistId)
                            }
                        }
                    }
                }

                if (anySucceeded) {
                    val action = if (newLiked) "Liked" else "Removed like on"
                    appPreferences.addSyncLog("$action ${track.title} (${remoteIds.joinToString()})")
                } else {
                    val action = if (newLiked) "Like" else "Unlike"
                    appPreferences.addSyncLog("$action failed for ${track.title}: ${lastError?.localizedMessage}")
                }
            }
        }
        return newLiked
    }

    suspend fun updateDownloadState(videoId: String, state: DownloadState) {
        trackDao.updateDownloadState(videoId, state.name)
    }

    fun observeLikedTracks(): Flow<List<Track>> {
        return trackDao.observeLikedTracks().map { list ->
            list.map(TrackEntity::toDomain)
        }
    }

    fun observeDownloadedTracks(): Flow<List<Track>> {
        return trackDao.observeDownloadedTracks().map { list ->
            list.map(TrackEntity::toDomain)
        }
    }

    fun observePlaylists(): Flow<List<Playlist>> {
        return playlistDao.observePlaylists().map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeSubscribedArtists(): Flow<List<ArtistItem>> {
        return artistDao.observeSubscribedArtists().map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeIsArtistSubscribed(artistId: String): Flow<Boolean> {
        return artistDao.observeIsArtistSubscribed(artistId)
    }

    private suspend fun unsubscribeArtistRemoteBestEffort(cleanArtistId: String) {
        if (!cleanArtistId.startsWith("UC")) return
        var channelIds: List<String>? = null
        var unsubParams: String? = null
        runCatchingCancellable {
            val authBrowse = innerTubeClient.browse(cleanArtistId, includeAuth = true)
            val endpoints = InnerTubeParser.extractArtistSubscriptionEndpoints(authBrowse)
            channelIds = endpoints.channelIds.takeIf { it.isNotEmpty() }
            unsubParams = endpoints.unsubscribeParams
        }
        innerTubeClient.setArtistSubscriptionRemote(
            artistChannelId = cleanArtistId,
            subscribe = false,
            params = unsubParams,
            channelIdsOverride = channelIds
        )
    }

    suspend fun toggleArtistSubscription(artist: ArtistItem): Boolean {
        val cleanArtistId = artist.artistId.removePrefix("MPLA").trim()
        val existing = artistDao.getArtistById(cleanArtistId)
            ?: artistDao.getArtistById(artist.artistId)
            ?: artistDao.getArtistById("MPLA$cleanArtistId")
        val newSubscribed = !(existing?.isSubscribed == true)
        if (newSubscribed) {
            recentlyUnsubscribedArtistAtMs.remove(cleanArtistId)
            artistDao.upsertArtist(
                ArtistEntity(
                    artistId = cleanArtistId,
                    name = artist.name,
                    subtitle = artist.subtitle ?: existing?.subtitle,
                    thumbnailUrl = artist.highResThumbnailUrl ?: existing?.thumbnailUrl,
                    isSubscribed = true,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        } else {
            recentlyUnsubscribedArtistAtMs[cleanArtistId] = System.currentTimeMillis()
            artistDao.deleteArtistById(cleanArtistId)
            artistDao.deleteArtistById("MPLA$cleanArtistId")
            if (cleanArtistId != artist.artistId) {
                artistDao.deleteArtistById(artist.artistId)
            }
        }

        if (authManager.isSignedIn && cleanArtistId.startsWith("UC")) {
            val remoteResult = runCatchingCancellable {
                innerTubeClient.syncAuthenticatedSessionConfig()
                var channelIds: List<String>? = null
                var subParams: String? = null
                // Fetch authoritative channelIds + subscribe/unsubscribe params from authenticated artist page
                runCatchingCancellable {
                    val authBrowse = innerTubeClient.browse(cleanArtistId, includeAuth = true)
                    val endpoints = InnerTubeParser.extractArtistSubscriptionEndpoints(authBrowse)
                    channelIds = endpoints.channelIds.takeIf { it.isNotEmpty() }
                    subParams = if (newSubscribed) endpoints.subscribeParams else endpoints.unsubscribeParams
                }
                innerTubeClient.setArtistSubscriptionRemote(
                    artistChannelId = cleanArtistId,
                    subscribe = newSubscribed,
                    params = subParams,
                    channelIdsOverride = channelIds
                )
            }
            remoteResult.fold(
                onSuccess = {
                    val action = if (newSubscribed) "Subscribed to" else "Unsubscribed from"
                    appPreferences.addSyncLog("$action ${artist.name} ($cleanArtistId)")
                },
                onFailure = { err ->
                    val action = if (newSubscribed) "Subscribe" else "Unsubscribe"
                    appPreferences.addSyncLog("$action failed for ${artist.name}: ${err.localizedMessage}")
                }
            )
        }
        return newSubscribed
    }

    fun observeIsPlaylistOrAlbumSaved(playlistId: String): Flow<Boolean> {
        return playlistDao.observeIsPlaylistSaved(playlistId)
    }

    /**
     * Saves or removes an Album in both Room and the user's YouTube Music Library:
     * - Preserves rich album metadata (artist, year, trackCount, explicitness, cover art) locally.
     * - Syncs with YouTube Music via authenticated `/feedback` (`addToLibraryFeedbackToken` /
     *   `removeFromLibraryFeedbackToken`) AND `/like/like` / `/like/removelike` targeting the album's
     *   `audioPlaylistId` (`OLAK5uy_...`) with server-provided params.
     */
    suspend fun toggleSaveAlbum(
        album: Playlist,
        albumPage: AlbumPage? = null
    ): Boolean {
        val cleanId = album.playlistId.removePrefix("VL")
        val existing = playlistDao.getPlaylistById(album.playlistId)
            ?: playlistDao.getPlaylistById("VL$cleanId")
            ?: playlistDao.getPlaylistById(cleanId)
        val newSaved = existing == null

        val enrichedAlbum = buildEnrichedAlbumForSave(album, albumPage)
        if (newSaved) {
            recentlyRemovedAlbumAtMs.remove(album.playlistId)
            recentlyRemovedAlbumAtMs.remove(cleanId)
            playlistDao.upsertPlaylist(
                enrichedAlbum.copy(isAlbum = true).toEntity()
            )
        } else {
            val now = System.currentTimeMillis()
            recentlyRemovedAlbumAtMs[album.playlistId] = now
            recentlyRemovedAlbumAtMs[cleanId] = now
            playlistDao.deletePlaylistById(album.playlistId)
            playlistDao.deletePlaylistById(cleanId)
        }

        if (authManager.isSignedIn) {
            val res = runCatchingCancellable {
                innerTubeClient.syncAuthenticatedSessionConfig()
                syncAlbumSaveRemote(
                    albumId = album.playlistId,
                    albumPage = albumPage,
                    save = newSaved
                )
            }
            res.fold(
                onSuccess = {
                    val action = if (newSaved) "Saved album" else "Removed album"
                    appPreferences.addSyncLog("$action ${album.title}")
                },
                onFailure = { err ->
                    val action = if (newSaved) "Save album" else "Remove album"
                    appPreferences.addSyncLog("$action failed for ${album.title}: ${err.localizedMessage}")
                }
            )
        }
        return newSaved
    }

    private fun buildEnrichedAlbumForSave(album: Playlist, page: AlbumPage?): Playlist {
        if (page == null) return album
        val yearMatch = RELEASE_YEAR_REGEX.find(page.yearOrSubtitle.orEmpty())?.value
            ?: RELEASE_YEAR_REGEX.find(album.subtitle.orEmpty())?.value
        val artistPart = page.artistName.takeIf {
            it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true)
        } ?: album.cleanArtistSubtitle
        val richSubtitle = buildList {
            if (artistPart.isNotBlank()) add(artistPart)
            if (!yearMatch.isNullOrBlank() && !artistPart.contains(yearMatch)) add(yearMatch)
        }.joinToString(" • ").ifBlank { page.yearOrSubtitle ?: album.subtitle }

        return album.copy(
            title = page.title.ifBlank { album.title },
            subtitle = richSubtitle,
            thumbnailUrl = page.thumbnailUrl ?: album.thumbnailUrl,
            trackCount = page.tracks.size.takeIf { it > 0 } ?: album.trackCount,
            isAlbum = true,
            isExplicit = page.isExplicit || album.isExplicit
        )
    }

    private suspend fun syncAlbumSaveRemote(
        albumId: String,
        albumPage: AlbumPage?,
        save: Boolean
    ) {
        var audioPlaylistId = albumPage?.audioPlaylistId?.takeIf { it.startsWith("OLAK5uy_") }
            ?: albumId.removePrefix("VL").takeIf { it.startsWith("OLAK5uy_") }
        var feedbackToken = if (save) {
            albumPage?.addToLibraryFeedbackToken
        } else {
            albumPage?.removeFromLibraryFeedbackToken
        }
        var removeLikeParams: String? = null

        // Always fetch authenticated album browse when feedbackToken is missing (especially for
        // un-saving an album, because unauthenticated fetchAlbumPage never returns user-scoped
        // removeFromLibraryFeedbackToken or removeLikeParams!).
        if (feedbackToken.isNullOrBlank() || audioPlaylistId.isNullOrBlank() || !save) {
            val authBrowseRoot = runCatchingCancellable {
                innerTubeClient.browse(normalizeBrowseId(albumId), includeAuth = true)
            }.getOrNull()
            if (authBrowseRoot != null) {
                val parsedAuthPage = InnerTubeParser.parseAlbumPage(
                    albumId = albumId,
                    root = authBrowseRoot
                )
                if (audioPlaylistId.isNullOrBlank()) {
                    audioPlaylistId = parsedAuthPage.audioPlaylistId?.takeIf { it.startsWith("OLAK5uy_") }
                }
                if (feedbackToken.isNullOrBlank()) {
                    feedbackToken = if (save) {
                        parsedAuthPage.addToLibraryFeedbackToken
                    } else {
                        parsedAuthPage.removeFromLibraryFeedbackToken
                    }
                }
                if (!save) {
                    removeLikeParams = InnerTubeParser.extractAlbumRemoveLikeParams(authBrowseRoot)
                }
            }
        }

        if (save) {
            if (!feedbackToken.isNullOrBlank()) {
                val fbResult = runCatchingCancellable {
                    innerTubeClient.sendFeedback(listOf(feedbackToken!!))
                }
                if (fbResult.isSuccess) return
            }
            if (!audioPlaylistId.isNullOrBlank()) {
                innerTubeClient.setPlaylistOrAlbumLikeRemote(audioPlaylistId!!, isSaved = true)
            }
        } else {
            // For removing an album, execute BOTH the feedback token AND like/removelike when
            // available because YouTube Music may hold the album via either library feedback
            // or playlist like state depending on how it was originally added.
            var anySuccess = false
            var lastErr: Throwable? = null
            if (!feedbackToken.isNullOrBlank()) {
                val fbResult = runCatchingCancellable {
                    innerTubeClient.sendFeedback(listOf(feedbackToken!!))
                }
                if (fbResult.isSuccess) anySuccess = true else lastErr = fbResult.exceptionOrNull()
            }
            if (!audioPlaylistId.isNullOrBlank()) {
                val likeResult = runCatchingCancellable {
                    innerTubeClient.setPlaylistOrAlbumLikeRemote(
                        playlistId = audioPlaylistId!!,
                        isSaved = false,
                        params = removeLikeParams
                    )
                }
                if (likeResult.isSuccess) anySuccess = true else lastErr = likeResult.exceptionOrNull()
            }
            if (!anySuccess && lastErr != null) {
                throw lastErr
            }
        }
    }

    /**
     * Creates a new playlist (syncing with YouTube Music when signed in and [localFilesOnly] is false;
     * when [localFilesOnly] is true, creates a dedicated offline Local Files playlist separate from
     * online/regular playlists).
     */
    suspend fun createPlaylist(
        title: String,
        description: String = "",
        privacyStatus: String = "PRIVATE",
        localFilesOnly: Boolean = false
    ): Result<Playlist> = runCatchingCancellable {
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "Playlist title cannot be empty" }
        val normalizedPrivacy = when (privacyStatus.trim().uppercase()) {
            "PUBLIC", "UNLISTED", "PRIVATE" -> privacyStatus.trim().uppercase()
            else -> "PRIVATE"
        }

        val remoteId = if (!localFilesOnly && authManager.isSignedIn) {
            runCatchingCancellable {
                innerTubeClient.createPlaylistRemote(
                    title = trimmedTitle,
                    description = description.trim(),
                    privacyStatus = normalizedPrivacy
                )
            }.getOrNull()
        } else {
            null
        }

        val playlistId = when {
            localFilesOnly -> "$LOCAL_FILES_PLAYLIST_PREFIX${System.currentTimeMillis()}"
            !remoteId.isNullOrBlank() -> if (remoteId.startsWith("VL")) remoteId else "VL$remoteId"
            else -> "$LOCAL_PLAYLIST_PREFIX${System.currentTimeMillis()}"
        }

        val created = Playlist(
            playlistId = playlistId,
            title = trimmedTitle,
            subtitle = description.trim().takeIf { it.isNotEmpty() }
                ?: if (localFilesOnly) "Local playlist" else null,
            thumbnailUrl = null,
            trackCount = 0,
            isAlbum = false,
            isExplicit = false
        )
        playlistDao.upsertPlaylist(created.toEntity())
        created
    }

    suspend fun exportLocalPlaylistsForBackup(): List<ExportedLocalPlaylist> = withContext(Dispatchers.IO) {
        val localPlaylists = playlistDao.getPlaylistsByType(isAlbum = false)
            .filter { isOfflineLocalPlaylistId(it.playlistId) }
        localPlaylists.map { entity ->
            val tracks = playlistDao.getTracksForPlaylist(entity.playlistId)
            ExportedLocalPlaylist(
                playlistId = entity.playlistId,
                title = entity.title,
                trackVideoIds = tracks.map { it.videoId }
            )
        }
    }

    suspend fun restoreLocalPlaylistsFromBackup(
        playlists: List<ExportedLocalPlaylist>
    ) = withContext(Dispatchers.IO) {
        for (item in playlists) {
            val playlistId = if (isOfflineLocalPlaylistId(item.playlistId)) {
                item.playlistId
            } else {
                "$LOCAL_PLAYLIST_PREFIX${item.playlistId}"
            }
            val restored = Playlist(
                playlistId = playlistId,
                title = item.title,
                subtitle = null,
                thumbnailUrl = null,
                trackCount = item.trackVideoIds.size,
                isAlbum = false,
                isExplicit = false
            )
            playlistDao.upsertPlaylist(restored.toEntity())
            if (item.trackVideoIds.isNotEmpty()) {
                val refs = item.trackVideoIds.mapIndexed { idx, vid ->
                    PlaylistTrackCrossRef(
                        playlistId = playlistId,
                        videoId = vid,
                        position = idx
                    )
                }
                playlistDao.clearPlaylistTracks(playlistId)
                playlistDao.upsertPlaylistTrackCrossRefs(refs)
            }
        }
    }

    /**
     * Renames an existing playlist in Room and syncs with YouTube Music when signed in.
     */
    suspend fun renamePlaylist(
        playlist: Playlist,
        newTitle: String
    ): Result<Unit> = editPlaylistDetails(
        playlist = playlist,
        newTitle = newTitle,
        newDescription = null,
        customCoverUri = null
    ).map { Unit }

    /**
     * Updates a playlist's title, optional description, and optional custom cover image
     * in Room + local offline artwork store, and syncs title + description to YouTube Music.
     */
    suspend fun editPlaylistDetails(
        playlist: Playlist,
        newTitle: String,
        newDescription: String? = null,
        customCoverUri: android.net.Uri? = null
    ): Result<Playlist> = runCatchingCancellable {
        val trimmed = newTitle.trim()
        require(trimmed.isNotEmpty()) { "Playlist name cannot be empty" }
        val savedCoverUrl = if (customCoverUri != null) {
            artworkLoader?.saveCustomPlaylistCover(playlist.playlistId, customCoverUri)
        } else {
            null
        }
        val cleanDescription = newDescription?.trim()
        playlistDao.updatePlaylistDetails(
            playlistId = playlist.playlistId,
            newTitle = trimmed,
            newSubtitle = cleanDescription?.takeIf { it.isNotEmpty() },
            newThumbnailUrl = savedCoverUrl
        )

        if (authManager.isSignedIn && !isOfflineLocalPlaylistId(playlist.playlistId)) {
            runCatchingCancellable {
                innerTubeClient.renamePlaylistRemote(
                    playlistId = playlist.playlistId,
                    newTitle = trimmed,
                    newDescription = cleanDescription
                )
            }
        }
        playlist.copy(
            title = trimmed,
            subtitle = cleanDescription?.takeIf { it.isNotEmpty() } ?: playlist.subtitle,
            thumbnailUrl = savedCoverUrl ?: playlist.thumbnailUrl
        )
    }

    /**
     * Deletes a playlist from Room and removes it from YouTube Music when signed in.
     */
    suspend fun deletePlaylist(playlist: Playlist): Result<Unit> = runCatchingCancellable {
        playlistDao.clearPlaylistTracks(playlist.playlistId)
        playlistDao.deletePlaylistById(playlist.playlistId)

        if (authManager.isSignedIn && !isOfflineLocalPlaylistId(playlist.playlistId)) {
            runCatchingCancellable {
                innerTubeClient.deletePlaylistRemote(playlist.playlistId)
            }
        }
    }

    private val lyricsCache = ConcurrentHashMap<String, TrackLyrics>()
    private val inFlightLyricsJobs = ConcurrentHashMap<String, kotlinx.coroutines.Deferred<TrackLyrics>>()
    private val relatedCache = ConcurrentHashMap<String, RelatedContent>()

    /**
     * Fetches lyrics using [providerOverride] or the user's selected [LyricsProvider]
     * (`Auto`, `LRCLIB`, `YouTube Music`, `Genius`, `Musixmatch`, or `LyricFind`),
     * with clean fallback when the primary provider has no valid match.
     */
    suspend fun fetchTrackLyrics(
        track: Track,
        providerOverride: LyricsProvider? = null,
        allowFallback: Boolean = true
    ): Result<TrackLyrics> = runCatchingCancellable {
        val currentSettings = appPreferences.settings.value
        val provider = providerOverride ?: currentSettings.lyricsProvider
        val enabledOrder = currentSettings.enabledLyricsProvidersInOrder
        val orderSignature = enabledOrder.joinToString(",") { it.name }
        val cacheKey = "${provider.name}:${allowFallback}:${orderSignature}:${track.videoId}"
        lyricsCache[cacheKey]?.let { return@runCatchingCancellable it }

        // Check persistent local disk cache first:
        // - If offline, serve any cached lyrics immediately.
        // - If Auto mode & cached lyrics already have synced/syllable lines, serve immediately (0 ms!).
        val offlineSaved = withContext(Dispatchers.IO) { offlineLyricsStore?.load(track.videoId) }
        if (offlineSaved != null && !offlineSaved.isEmpty) {
            val isOffline = !isNetworkAvailable()
            val isAutoSyncedHit = provider == LyricsProvider.AUTO &&
                (offlineSaved.hasNativeSyllableSync || offlineSaved.hasSyncedLyrics)
            if (isOffline || isAutoSyncedHit) {
                lyricsCache[cacheKey] = offlineSaved
                return@runCatchingCancellable offlineSaved
            }
        }

        // Deduplicate concurrent fetches for the same track (e.g. next-track prefetch + UI open)
        val existingDeferred = inFlightLyricsJobs[cacheKey]
        if (existingDeferred != null && existingDeferred.isActive) {
            return@runCatchingCancellable existingDeferred.await()
        }

        val deferred = historySyncScope.async {
            try {
                val remoteResult = runCatchingCancellable {
                    lyricsFetcher.fetchLyrics(
                        track = track,
                        preferredProvider = provider,
                        allowFallback = allowFallback,
                        customOrder = currentSettings.lyricsProviderOrder,
                        hiddenProviders = currentSettings.hiddenLyricsProviders
                    )
                }.getOrNull()

                if (remoteResult != null && !remoteResult.isEmpty) {
                    lyricsCache[cacheKey] = remoteResult
                    // Persist fetched lyrics locally for instant repeat playback & offline availability
                    if (provider == LyricsProvider.AUTO || offlineSaved != null ||
                        track.downloadState == DownloadState.DOWNLOADED
                    ) {
                        withContext(Dispatchers.IO) {
                            offlineLyricsStore?.save(track.videoId, remoteResult)
                        }
                    }
                    return@async remoteResult
                }

                // Fall back to offline cached lyrics when network fails or provider returns empty
                if (offlineSaved != null && !offlineSaved.isEmpty && (providerOverride == null || allowFallback)) {
                    lyricsCache[cacheKey] = offlineSaved
                    return@async offlineSaved
                }

                remoteResult ?: TrackLyrics(videoId = track.videoId)
            } finally {
                inFlightLyricsJobs.remove(cacheKey)
            }
        }
        inFlightLyricsJobs[cacheKey] = deferred
        deferred.await()
    }

    private fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    /**
     * Resolves a [Track] from a raw YouTube / YouTube Music `videoId` (e.g., from an incoming
     * "Open With" or "Share To" deep link), checking Room first and falling back to InnerTube
     * `/next` + `/player` while preserving official ATV audio resolution.
     */
    suspend fun fetchTrackByVideoId(videoId: String): Result<Track> = runCatchingCancellable {
        val cleanId = videoId.trim()
        require(cleanId.isNotEmpty()) { "Missing videoId" }

        trackDao.getTrackById(cleanId)?.toDomain()?.let { cached ->
            if (!cached.title.isBlank()) return@runCatchingCancellable cached
        }

        // 1. Try InnerTube /next to get YTM track metadata + linked ATV counterpart
        val nextRoot = runCatchingCancellable {
            innerTubeClient.next(
                videoId = cleanId,
                playlistId = "RDAMVM$cleanId",
                includeAuth = false
            )
        }.getOrNull()

        val counterpartAtvId = nextRoot?.let {
            InnerTubeParser.extractCounterpartAtvVideoId(it, cleanId)
        }?.takeIf { it.isNotBlank() }

        val targetId = counterpartAtvId ?: cleanId
        val playerRoot = runCatchingCancellable {
            innerTubeClient.player(
                videoId = targetId,
                profile = InnerTubeClient.PlayerClientProfile.VISIONOS_1_02
            )
        }.getOrNull() ?: runCatchingCancellable {
            innerTubeClient.player(
                videoId = cleanId,
                profile = InnerTubeClient.PlayerClientProfile.VISIONOS_1_02
            )
        }.getOrNull()

        val details = playerRoot?.let { InnerTubeParser.extractPlayerVideoDetails(it) }
        val albumPair = nextRoot?.let { InnerTubeParser.extractTrackAlbumFromNext(it, cleanId) }

        val rawTitle = details?.title?.takeIf { it.isNotBlank() } ?: "YouTube Music Track"
        val rawArtist = details?.author
            ?.removeSuffix(" - Topic")
            ?.removeSuffix("- Topic")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Unknown Artist"

        val resolvedTrack = Track(
            videoId = targetId,
            title = rawTitle,
            artist = rawArtist,
            album = albumPair?.second,
            albumId = albumPair?.first,
            durationSeconds = details?.lengthSeconds?.takeIf { it > 0 },
            thumbnailUrl = "https://i.ytimg.com/vi/$targetId/hqdefault.jpg",
            musicVideoType = if (counterpartAtvId != null) {
                Track.MUSIC_VIDEO_TYPE_ATV
            } else {
                Track.MUSIC_VIDEO_TYPE_OMV
            },
            preserveOriginalVideo = false
        )
        val merged = mergeWithLocalState(listOf(resolvedTrack)).firstOrNull() ?: resolvedTrack
        saveTrack(merged)
        merged
    }

    /**
     * Fetches similar tracks, related albums/playlists, and similar artists for [track]
     * from YouTube Music `/next` (`MPTRt_...` Related tab + Automix radio tracks).
     */
    suspend fun fetchRelatedContent(track: Track): Result<RelatedContent> = runCatchingCancellable {
        relatedCache[track.videoId]?.let { return@runCatchingCancellable it }

        val nextRoot = innerTubeClient.next(
            videoId = track.videoId,
            playlistId = "RDAMVM${track.videoId}",
            includeAuth = false
        )
        val nextData = InnerTubeParser.parseNextResponse(
            root = nextRoot,
            excludeVideoId = track.videoId
        )

        val relatedEntities = nextData.relatedBrowseId?.let { browseId ->
            runCatchingCancellable {
                val browseRoot = innerTubeClient.browse(
                    browseId = browseId,
                    includeAuth = false
                )
                InnerTubeParser.parseBrowseMixedEntities(browseRoot)
            }.getOrNull()
        }

        val combinedTracks = mergeTrackLists(
            relatedEntities?.tracks.orEmpty(),
            nextData.radioTracks
        )
            .filter { it.videoId != track.videoId }
            .take(24)
        val mergedTracks = mergeWithLocalState(combinedTracks)

        val albumsAndPlaylists = (
            relatedEntities?.albums.orEmpty() +
                relatedEntities?.playlists.orEmpty()
            )
            .distinctBy { it.playlistId }
            .take(16)

        val artists = relatedEntities?.artists.orEmpty()
            .distinctBy { it.artistId }
            .take(16)

        RelatedContent(
            tracks = mergedTracks,
            albumsAndPlaylists = albumsAndPlaylists,
            artists = artists
        ).also { resolved ->
            if (!resolved.isEmpty) {
                relatedCache[track.videoId] = resolved
            }
        }
    }

    /**
     * Fetches YouTube Music Automix / Radio tracks (`RDAMVM<videoId>`) for Autoplay and Start Radio.
     */
    suspend fun fetchRadioTracks(
        seedTrack: Track,
        excludeVideoIds: Set<String> = emptySet()
    ): Result<List<Track>> = runCatchingCancellable {
        val nextRoot = innerTubeClient.next(
            videoId = seedTrack.videoId,
            playlistId = "RDAMVM${seedTrack.videoId}",
            includeAuth = false
        )
        val nextData = InnerTubeParser.parseNextResponse(
            root = nextRoot,
            excludeVideoId = seedTrack.videoId
        )
        val filtered = nextData.radioTracks
            .filter { it.videoId != seedTrack.videoId && it.videoId !in excludeVideoIds }
            .take(25)
        mergeWithLocalState(filtered)
    }

    /**
     * Fetches similar song suggestions for a playlist based on its existing tracks (or liked/recent
     * songs when the playlist is still empty), excluding tracks already in [excludeVideoIds].
     * Rotates seed tracks by [seedOffset] so tapping Refresh returns a fresh set of suggestions.
     */
    suspend fun fetchPlaylistSuggestions(
        playlistTracks: List<Track>,
        excludeVideoIds: Set<String>,
        seedOffset: Int = 0
    ): List<Track> = withContext(Dispatchers.IO) {
        val onlineSeeds = playlistTracks
            .filter { !it.isLocalFile && it.videoId.isNotBlank() }
            .distinctBy { it.videoId }

        val seedPool = if (onlineSeeds.isNotEmpty()) {
            onlineSeeds
        } else {
            val liked = runCatching {
                trackDao.getLikedTrackEntities().map { it.toDomain() }
            }.getOrDefault(emptyList())
                .filter { !it.isLocalFile && it.videoId.isNotBlank() }
            val recentIds = _recentVideoIds.value.take(12)
            val recents = if (recentIds.isNotEmpty()) {
                runCatching {
                    trackDao.getTracksByIds(recentIds).map { it.toDomain() }
                }.getOrDefault(emptyList())
                    .filter { !it.isLocalFile && it.videoId.isNotBlank() }
            } else {
                emptyList()
            }
            (liked + recents).distinctBy { it.videoId }
        }
        if (seedPool.isEmpty()) return@withContext emptyList()

        val seedCount = minOf(3, seedPool.size)
        val startOffset = (seedOffset * seedCount).coerceAtLeast(0)
        val selectedSeeds = (0 until seedCount).map { idx ->
            seedPool[(startOffset + idx) % seedPool.size]
        }.distinctBy { it.videoId }

        val seenIds = HashSet<String>(excludeVideoIds)
        val seenSignatures = HashSet<String>(
            playlistTracks.map {
                "${it.title.trim().lowercase()}|${it.cleanArtist.trim().lowercase()}"
            }
        )
        val collected = mutableListOf<Track>()

        for (seed in selectedSeeds) {
            val candidates = buildList {
                fetchRelatedContent(seed).getOrNull()?.tracks?.let { addAll(it) }
                if (size < 6) {
                    fetchRadioTracks(seed, excludeVideoIds = seenIds).getOrNull()?.let { addAll(it) }
                }
            }
            for (cand in candidates) {
                if (cand.videoId.isBlank() || cand.videoId in seenIds) continue
                val sig = "${cand.title.trim().lowercase()}|${cand.cleanArtist.trim().lowercase()}"
                if (sig in seenSignatures) continue
                seenIds.add(cand.videoId)
                seenSignatures.add(sig)
                collected.add(cand)
                if (collected.size >= 16) break
            }
            if (collected.size >= 16) break
        }
        collected.take(15)
    }

    private fun autoDownloadIfCollectionDownloaded(collectionId: String, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val canonical = collectionId.removePrefix("VL").trim()
        if (canonical.isEmpty()) return
        if (canonical !in appPreferences.downloadedCollectionIds.value) return
        val missing = tracks.filter {
            !it.isLocalFile &&
                it.downloadState != DownloadState.DOWNLOADED &&
                it.downloadState != DownloadState.DOWNLOADING
        }
        if (missing.isNotEmpty()) {
            onAutoDownloadTracks?.invoke(missing)
        }
    }

    /**
     * Adds [track] to a saved or local playlist in Room (`PlaylistTrackCrossRef`)
     * and syncs with YouTube Music when signed in. Automatically enqueues download
     * when the target playlist is already downloaded for offline listening.
     */
    suspend fun addTrackToLocalPlaylist(playlist: Playlist, track: Track) {
        saveTrack(track)
        val existingTracks = playlistDao.getTracksForPlaylist(playlist.playlistId)
        if (existingTracks.none { it.videoId == track.videoId }) {
            val newCount = existingTracks.size + 1
            playlistDao.upsertPlaylistTrackCrossRefs(
                listOf(
                    PlaylistTrackCrossRef(
                        playlistId = playlist.playlistId,
                        videoId = track.videoId,
                        position = existingTracks.size
                    )
                )
            )
            playlistDao.updatePlaylistMeta(
                playlistId = playlist.playlistId,
                trackCount = newCount,
                thumbnailUrl = track.highResThumbnailUrl
            )
        }

        val currentTrackState = trackDao.getTrackById(track.videoId)?.toDomain() ?: track
        autoDownloadIfCollectionDownloaded(playlist.playlistId, listOf(currentTrackState))

        if (authManager.isSignedIn && !isOfflineLocalPlaylistId(playlist.playlistId)) {
            runCatchingCancellable {
                innerTubeClient.addTrackToPlaylistRemote(
                    playlistId = playlist.playlistId,
                    videoId = track.videoId
                )
            }
        }
    }

    /**
     * Batch-adds [tracks] to [playlist] in Room and syncs them to YouTube Music in 50-track chunks
     * when signed in (used by Spotify playlist transfer).
     */
    suspend fun addTracksToPlaylist(
        playlist: Playlist,
        tracks: List<Track>
    ): Playlist = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext playlist
        val uniqueTracks = tracks.distinctBy { it.videoId }
        val merged = mergeWithLocalState(uniqueTracks)
        upsertTracksPreservingTimestamps(merged)

        val existing = playlistDao.getTracksForPlaylist(playlist.playlistId)
        val existingIds = existing.map { it.videoId }.toHashSet()
        val toInsert = merged.filter { it.videoId !in existingIds }

        val startPos = existing.size
        if (toInsert.isNotEmpty()) {
            val refs = toInsert.mapIndexed { idx, track ->
                PlaylistTrackCrossRef(
                    playlistId = playlist.playlistId,
                    videoId = track.videoId,
                    position = startPos + idx
                )
            }
            playlistDao.upsertPlaylistTrackCrossRefs(refs)
        }

        val finalCount = existing.size + toInsert.size
        val cover = playlist.thumbnailUrl ?: merged.firstOrNull()?.highResThumbnailUrl
        playlistDao.updatePlaylistMeta(
            playlistId = playlist.playlistId,
            trackCount = finalCount,
            thumbnailUrl = cover
        )

        if (toInsert.isNotEmpty()) {
            autoDownloadIfCollectionDownloaded(playlist.playlistId, toInsert)
        }

        if (authManager.isSignedIn && !isOfflineLocalPlaylistId(playlist.playlistId) && toInsert.isNotEmpty()) {
            runCatchingCancellable {
                innerTubeClient.addTracksToPlaylistRemote(
                    playlistId = playlist.playlistId,
                    videoIds = toInsert.map { it.videoId }
                )
            }
        }

        playlist.copy(trackCount = finalCount, thumbnailUrl = cover)
    }

    /**
     * Removes [track] from a saved or local playlist in Room (`PlaylistTrackCrossRef`)
     * and syncs with YouTube Music when signed in.
     */
    suspend fun removeTrackFromPlaylist(
        playlistId: String,
        track: Track
    ): Result<Unit> = runCatchingCancellable {
        playlistDao.deletePlaylistTrackCrossRef(playlistId, track.videoId)
        val remaining = playlistDao.getTracksForPlaylist(playlistId)
        playlistDao.updatePlaylistMeta(
            playlistId = playlistId,
            trackCount = remaining.size,
            thumbnailUrl = remaining.firstOrNull()?.thumbnailUrl
        )

        if (authManager.isSignedIn && !isOfflineLocalPlaylistId(playlistId)) {
            runCatchingCancellable {
                innerTubeClient.removeTrackFromPlaylistRemote(
                    playlistId = playlistId,
                    videoId = track.videoId
                )
            }
        }
    }

    /**
     * Resolves an [ArtistItem] for [track] (using `track.artistId` directly when available,
     * otherwise looking up the primary artist via Room or YouTube Music `Artists` search).
     */
    suspend fun resolveArtistForTrack(track: Track): Result<ArtistItem> = runCatchingCancellable {
        if (track.isLocalFile) {
            throw IllegalStateException("Artist page is not available for local files")
        }
        val primaryName = track.cleanArtist
            .split(",", "&", "feat.", "ft.", "•")
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("Unknown Artist", ignoreCase = true) }
            ?: track.cleanArtist

        val directArtistId = track.artistId?.removePrefix("MPLA")?.takeIf { it.startsWith("UC") }
            ?: trackDao.getTrackById(track.videoId)?.artistId?.removePrefix("MPLA")?.takeIf { it.startsWith("UC") }
        if (!directArtistId.isNullOrBlank()) {
            return@runCatchingCancellable ArtistItem(
                artistId = directArtistId,
                name = primaryName,
                thumbnailUrl = null
            )
        }

        val root = innerTubeClient.search(
            query = primaryName,
            params = InnerTubeClient.ARTISTS_SEARCH_PARAMS,
            includeAuth = false
        )
        InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ARTISTS)
            .artists
            .firstOrNull()
            ?: throw IllegalStateException("Artist not found for ${track.artist}")
    }

    /**
     * Resolves the EXACT Album [Playlist] (`MPREb_...`) for [track]:
     * 1. Uses `track.albumId` (`MPREb_...`) directly when available.
     * 2. Checks the cached Room record for `track.videoId`.
     * 3. Falls back to fetching the track's exact `albumBrowseId` (`MPREb_...`) from InnerTube `/next`
     *    (`playlistPanelVideoRenderer` `longBylineText` / `menu` / ATV counterpart).
     * Never guesses an album via loose text search.
     */
    suspend fun resolveAlbumForTrack(track: Track): Result<Playlist> = runCatchingCancellable {
        if (track.isLocalFile) {
            throw IllegalStateException("Album page is not available for local files")
        }

        val directAlbumId = track.albumId?.takeIf { it.startsWith("MPREb_") }
        if (directAlbumId != null) {
            return@runCatchingCancellable Playlist(
                playlistId = directAlbumId,
                title = track.cleanAlbum ?: track.title,
                subtitle = track.cleanArtist,
                thumbnailUrl = track.thumbnailUrl,
                isAlbum = true,
                isExplicit = track.isExplicit
            )
        }

        val cachedTrack = trackDao.getTrackById(track.videoId)?.toDomain()
        val cachedAlbumId = cachedTrack?.albumId?.takeIf { it.startsWith("MPREb_") }
        if (cachedAlbumId != null) {
            return@runCatchingCancellable Playlist(
                playlistId = cachedAlbumId,
                title = cachedTrack.cleanAlbum ?: track.cleanAlbum ?: track.title,
                subtitle = track.cleanArtist,
                thumbnailUrl = track.thumbnailUrl ?: cachedTrack.thumbnailUrl,
                isAlbum = true,
                isExplicit = track.isExplicit
            )
        }

        val nextRoot = innerTubeClient.next(
            videoId = track.videoId,
            playlistId = "RDAMVM${track.videoId}",
            includeAuth = false
        )
        var resolvedPair = InnerTubeParser.extractTrackAlbumFromNext(nextRoot, track.videoId)

        // If the primary track was an OMV without direct album metadata, check its ATV counterpart's /next
        if (resolvedPair == null) {
            val counterpartAtvId = InnerTubeParser.extractCounterpartAtvVideoId(
                root = nextRoot,
                targetVideoId = track.videoId
            )
            if (!counterpartAtvId.isNullOrBlank() && counterpartAtvId != track.videoId) {
                val atvNextRoot = innerTubeClient.next(
                    videoId = counterpartAtvId,
                    playlistId = "RDAMVM$counterpartAtvId",
                    includeAuth = false
                )
                resolvedPair = InnerTubeParser.extractTrackAlbumFromNext(atvNextRoot, counterpartAtvId)
            }
        }

        val (exactAlbumId, exactAlbumTitle) = resolvedPair
            ?: throw IllegalStateException("Album not available for ${track.title}")

        saveTrack(
            track.copy(
                albumId = exactAlbumId,
                album = exactAlbumTitle ?: track.album
            )
        )

        Playlist(
            playlistId = exactAlbumId,
            title = exactAlbumTitle ?: track.cleanAlbum ?: track.title,
            subtitle = track.cleanArtist,
            thumbnailUrl = track.thumbnailUrl,
            isAlbum = true,
            isExplicit = track.isExplicit
        )
    }

    /**
     * Fetches comprehensive song metadata & credits (album, release date, streaming count,
     * like count, artists, composition & lyrics, production & engineering, and information source)
     * from YouTube Music's `MPTC` track credits endpoint and YouTube's `/next` endpoint,
     * falling back to an official ATV counterpart when invoked on a music video (`OMV`).
     */
    suspend fun fetchSongInfo(track: Track): Result<SongInfo> = runCatchingCancellable {
        if (track.isLocalFile) {
            return@runCatchingCancellable SongInfo(
                videoId = track.videoId,
                title = track.title,
                albumName = track.cleanAlbum,
                artists = Track.parseArtistSegments(track.cleanArtist)
                    .filter { it.isArtist }
                    .map { it.text.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { listOf(track.cleanArtist) },
                informationSource = "Local device file"
            )
        }

        songInfoCache[track.videoId]?.let { cached ->
            return@runCatchingCancellable cached
        }

        val resolved = coroutineScope {
            val mptcDeferred = async {
                runCatching {
                    innerTubeClient.browse("MPTC${track.videoId}", includeAuth = false)
                }.getOrNull()
            }
            val ytWebNextDeferred = async {
                runCatching {
                    innerTubeClient.youtubeWebNext(track.videoId)
                }.getOrNull()
            }
            val ytmNextDeferred = async {
                runCatching {
                    innerTubeClient.next(
                        videoId = track.videoId,
                        playlistId = "RDAMVM${track.videoId}",
                        includeAuth = false
                    )
                }.getOrNull()
            }

            val primaryMptc = SongInfoParser.parseMptcCredits(mptcDeferred.await())
            val primaryWeb = SongInfoParser.parseYoutubeWebNext(ytWebNextDeferred.await())
            val ytmNextRoot = ytmNextDeferred.await()

            var albumTitle = ytmNextRoot?.let {
                InnerTubeParser.extractTrackAlbumFromNext(it, track.videoId)?.second
            }

            var fallbackMptc: com.amil.treblewave.data.remote.ParsedMptcCredits? = null
            var fallbackWeb: com.amil.treblewave.data.remote.ParsedYoutubeWebInfo? = null

            val needsAtvEnrichment = !primaryMptc.hasAnyCredits ||
                (primaryWeb.ddexComposition.isEmpty() && primaryWeb.ddexProduction.isEmpty()) ||
                (albumTitle.isNullOrBlank() && track.cleanAlbum.isNullOrBlank())

            if (needsAtvEnrichment && ytmNextRoot != null) {
                val counterpartAtvId = InnerTubeParser.extractCounterpartAtvVideoId(
                    root = ytmNextRoot,
                    targetVideoId = track.videoId
                )
                if (!counterpartAtvId.isNullOrBlank() && counterpartAtvId != track.videoId) {
                    val atvMptcDef = async {
                        runCatching {
                            innerTubeClient.browse("MPTC$counterpartAtvId", includeAuth = false)
                        }.getOrNull()
                    }
                    val atvWebDef = async {
                        runCatching {
                            innerTubeClient.youtubeWebNext(counterpartAtvId)
                        }.getOrNull()
                    }
                    val atvNextDef = if (albumTitle.isNullOrBlank() && track.cleanAlbum.isNullOrBlank()) {
                        async {
                            runCatching {
                                innerTubeClient.next(
                                    videoId = counterpartAtvId,
                                    playlistId = "RDAMVM$counterpartAtvId",
                                    includeAuth = false
                                )
                            }.getOrNull()
                        }
                    } else null

                    fallbackMptc = SongInfoParser.parseMptcCredits(atvMptcDef.await())
                    fallbackWeb = SongInfoParser.parseYoutubeWebNext(atvWebDef.await())
                    if (albumTitle.isNullOrBlank()) {
                        albumTitle = atvNextDef?.await()?.let {
                            InnerTubeParser.extractTrackAlbumFromNext(it, counterpartAtvId)?.second
                        }
                    }
                }
            }

            SongInfoParser.buildSongInfo(
                track = track,
                primaryMptc = primaryMptc,
                fallbackMptc = fallbackMptc,
                primaryWeb = primaryWeb,
                fallbackWeb = fallbackWeb,
                ytmNextAlbumTitle = albumTitle
            )
        }

        songInfoCache[track.videoId] = resolved
        resolved
    }

    private suspend fun mergeWithLocalState(remoteTracks: List<Track>): List<Track> {
        if (remoteTracks.isEmpty()) return emptyList()
        val existingById = trackDao
            .getTracksByIds(remoteTracks.map { it.videoId })
            .associateBy { it.videoId }

        return remoteTracks.map { remote ->
            val local = existingById[remote.videoId]?.toDomain()
            if (local != null) {
                remote.copy(
                    album = remote.album ?: local.album,
                    artistId = remote.artistId ?: local.artistId,
                    albumId = remote.albumId ?: local.albumId,
                    thumbnailUrl = remote.thumbnailUrl ?: local.thumbnailUrl,
                    musicVideoType = remote.musicVideoType ?: local.musicVideoType,
                    isLiked = local.isLiked,
                    downloadState = local.downloadState
                )
            } else {
                remote
            }
        }
    }

    private fun normalizeBrowseId(playlistId: String): String {
        return when {
            playlistId.startsWith("VL") ||
                playlistId.startsWith("MPREb_") ||
                playlistId.startsWith("MPSP") ||
                playlistId.startsWith("UC") ||
                playlistId.startsWith("FE") -> playlistId
            else -> "VL$playlistId"
        }
    }

    companion object {
        const val LOCAL_PLAYLIST_PREFIX = "LOCAL_PL_"
        const val LOCAL_FILES_PLAYLIST_PREFIX = "LOCAL_FILES_PL_"

        fun isOfflineLocalPlaylistId(playlistId: String): Boolean =
            playlistId.startsWith(LOCAL_PLAYLIST_PREFIX) ||
                playlistId.startsWith(LOCAL_FILES_PLAYLIST_PREFIX)

        const val ARTIST_FEATURED_ON_BROWSE_PREFIX = "FEATURED_ON:"
        private const val RECENT_PREFS_NAME = "treblewave_recents_prefs"
        private const val KEY_RECENT_VIDEO_IDS = "recent_video_ids"
        private const val KEY_PLAY_HISTORY_LOG = "play_history_timestamp_log"
        private const val KEY_RECENT_SEARCHES = "recent_search_queries"
        private const val KEY_PLAYLIST_LAST_LISTENED = "playlist_last_listened_ms"
        private const val MAX_RECENT_TRACKS = 32
        private const val MAX_HISTORY_RECORDS = 300
        private const val MAX_RECENT_SEARCHES = 20
        private const val MAX_PLAYLIST_CONTINUATION_PAGES = 25
        private val RELEASE_YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
    }
}
