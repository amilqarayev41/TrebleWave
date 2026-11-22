package com.amil.treblewave.data.repository

import android.content.Context
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.local.dao.PlaylistDao
import com.amil.treblewave.data.local.dao.TrackDao
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.local.entity.TrackEntity
import com.amil.treblewave.data.local.entity.toEntity
import com.amil.treblewave.data.remote.InnerTubeClient
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.HomeFeed
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.SearchResults
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

data class LibrarySyncSummary(
    val likedSongsCount: Int,
    val playlistsCount: Int,
    val albumsCount: Int
)

class MusicRepository(
    context: Context,
    private val innerTubeClient: InnerTubeClient,
    private val authManager: AuthManager,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao
) {

    private val recentPrefs = context.applicationContext
        .getSharedPreferences(RECENT_PREFS_NAME, Context.MODE_PRIVATE)

    private val _recentVideoIds = MutableStateFlow(loadRecentVideoIds())
    val recentVideoIds: StateFlow<List<String>> = _recentVideoIds.asStateFlow()

    private fun loadRecentVideoIds(): List<String> {
        val raw = recentPrefs.getString(KEY_RECENT_VIDEO_IDS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    suspend fun recordRecentTrack(track: Track) {
        saveTrack(track)
        val updated = (listOf(track.videoId) + _recentVideoIds.value)
            .distinct()
            .take(MAX_RECENT_TRACKS)
        _recentVideoIds.value = updated
        recentPrefs.edit().putString(KEY_RECENT_VIDEO_IDS, updated.joinToString(",")).apply()
    }

    suspend fun getLocalRecentTracks(): List<Track> {
        val ids = _recentVideoIds.value
        if (ids.isEmpty()) return emptyList()
        val byId = trackDao.getTracksByIds(ids).associateBy { it.videoId }
        return ids.mapNotNull { byId[it]?.toDomain() }
    }

    /**
     * Fetches the 5 sections of the Home page (`Recents`, `Top picks for you`,
     * `Your favourite artists`, `Albums you might like`, `Playlists from YouTube Music`).
     */
    suspend fun fetchHomeFeed(): Result<HomeFeed> = runCatching {
        coroutineScope {
            val homeDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_HOME)
                    InnerTubeParser.parseBrowseMixedEntities(root)
                }.getOrDefault(InnerTubeParser.BrowseEntities())
            }
            val exploreDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_EXPLORE)
                    InnerTubeParser.parseBrowseMixedEntities(root)
                }.getOrDefault(InnerTubeParser.BrowseEntities())
            }
            val chartsDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_CHARTS)
                    InnerTubeParser.parseBrowseMixedEntities(root)
                }.getOrDefault(InnerTubeParser.BrowseEntities())
            }
            val historyDeferred = async {
                if (authManager.isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_HISTORY)
                        InnerTubeParser.parseBrowseTracks(root)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            val likedArtistsDeferred = async {
                if (authManager.isSignedIn) {
                    runCatching {
                        val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_ARTISTS)
                        InnerTubeParser.parseBrowseMixedEntities(root).artists
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

            val home = homeDeferred.await()
            val explore = exploreDeferred.await()
            val charts = chartsDeferred.await()
            val remoteHistory = historyDeferred.await()
            val remoteLikedArtists = likedArtistsDeferred.await()

            val localRecents = getLocalRecentTracks()

            val allRemoteTracks = (remoteHistory + home.tracks + explore.tracks)
                .distinctBy { it.videoId }
            val mergedRemoteTracks = mergeWithLocalState(allRemoteTracks)
            if (mergedRemoteTracks.isNotEmpty()) {
                trackDao.upsertTracks(mergedRemoteTracks.map { it.toEntity() })
            }
            val mergedById = mergedRemoteTracks.associateBy { it.videoId }

            val resolvedHistory = remoteHistory.map { mergedById[it.videoId] ?: it }
            val resolvedHomeTracks = home.tracks.map { mergedById[it.videoId] ?: it }
            val resolvedExploreTracks = explore.tracks.map { mergedById[it.videoId] ?: it }

            val recents = (localRecents + resolvedHistory + resolvedHomeTracks)
                .distinctBy { it.videoId }
                .take(16)

            val topPicks = (resolvedHomeTracks + resolvedExploreTracks)
                .distinctBy { it.videoId }
                .take(16)

            val favouriteArtists = (remoteLikedArtists + home.artists + charts.artists)
                .distinctBy { it.artistId }
                .take(16)

            val recommendedAlbums = (home.albums + explore.albums)
                .distinctBy { it.playlistId }
                .take(16)

            val featuredPlaylists = (home.playlists + charts.playlists)
                .distinctBy { it.playlistId }
                .take(16)

            HomeFeed(
                recents = recents,
                topPicks = topPicks,
                favouriteArtists = favouriteArtists,
                recommendedAlbums = recommendedAlbums,
                featuredPlaylists = featuredPlaylists
            )
        }
    }

    /**
     * Searches YouTube Music for Songs, Artists, and Albums matching [query] and [filter].
     * Merges any existing local state (liked / download status) from Room for tracks.
     */
    suspend fun searchAll(
        query: String,
        filter: SearchFilter = SearchFilter.ALL
    ): Result<SearchResults> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(SearchResults())

        return runCatching {
            val rawResults = when (filter) {
                SearchFilter.ALL -> coroutineScope {
                    val unfilteredDeferred = async {
                        val root = innerTubeClient.search(trimmed, params = null)
                        InnerTubeParser.parseSearchResults(root)
                    }
                    val songsDeferred = async {
                        runCatching {
                            val root = innerTubeClient.search(
                                trimmed,
                                params = InnerTubeClient.SONGS_SEARCH_PARAMS
                            )
                            InnerTubeParser.parseSearchResults(root).songs
                        }.getOrDefault(emptyList())
                    }
                    val artistsDeferred = async {
                        runCatching {
                            val root = innerTubeClient.search(
                                trimmed,
                                params = InnerTubeClient.ARTISTS_SEARCH_PARAMS
                            )
                            InnerTubeParser.parseSearchResults(root).artists
                        }.getOrDefault(emptyList())
                    }
                    val albumsDeferred = async {
                        runCatching {
                            val root = innerTubeClient.search(
                                trimmed,
                                params = InnerTubeClient.ALBUMS_SEARCH_PARAMS
                            )
                            InnerTubeParser.parseSearchResults(root).albums
                        }.getOrDefault(emptyList())
                    }

                    val unfiltered = unfilteredDeferred.await()
                    val extraSongs = songsDeferred.await()
                    val extraArtists = artistsDeferred.await()
                    val extraAlbums = albumsDeferred.await()

                    val combinedSongs = (unfiltered.songs + extraSongs)
                        .distinctBy { it.videoId }
                        .take(20)
                    val combinedArtists = (unfiltered.artists + extraArtists)
                        .distinctBy { it.artistId }
                        .take(15)
                    val combinedAlbums = (unfiltered.albums + extraAlbums)
                        .distinctBy { it.playlistId }
                        .take(15)

                    SearchResults(
                        songs = combinedSongs,
                        artists = combinedArtists,
                        albums = combinedAlbums
                    )
                }

                SearchFilter.SONGS -> {
                    val root = innerTubeClient.search(
                        trimmed,
                        params = InnerTubeClient.SONGS_SEARCH_PARAMS
                    )
                    SearchResults(songs = InnerTubeParser.parseSearchResults(root).songs)
                }

                SearchFilter.ARTISTS -> {
                    val root = innerTubeClient.search(
                        trimmed,
                        params = InnerTubeClient.ARTISTS_SEARCH_PARAMS
                    )
                    SearchResults(artists = InnerTubeParser.parseSearchResults(root).artists)
                }

                SearchFilter.ALBUMS -> {
                    val root = innerTubeClient.search(
                        trimmed,
                        params = InnerTubeClient.ALBUMS_SEARCH_PARAMS
                    )
                    SearchResults(albums = InnerTubeParser.parseSearchResults(root).albums)
                }
            }

            if (rawResults.songs.isEmpty()) {
                rawResults
            } else {
                val mergedSongs = mergeWithLocalState(rawResults.songs)
                trackDao.upsertTracks(mergedSongs.map { it.toEntity() })
                rawResults.copy(songs = mergedSongs)
            }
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
     * Fetches a dedicated [AlbumPage] (cover art, artist, release year, and ordered tracklist)
     * from YouTube Music, caches tracks in Room, and falls back to locally cached tracks if offline.
     */
    suspend fun fetchAlbumPage(
        albumId: String,
        fallbackAlbum: Playlist? = null
    ): Result<AlbumPage> {
        val browseId = normalizeBrowseId(albumId)
        val networkAttempt = runCatching {
            val response = innerTubeClient.browse(browseId)
            val parsedPage = InnerTubeParser.parseAlbumPage(
                albumId = albumId,
                root = response,
                fallbackAlbum = fallbackAlbum
            )
            val mergedTracks = mergeWithLocalState(parsedPage.tracks)
            if (mergedTracks.isNotEmpty()) {
                trackDao.upsertTracks(mergedTracks.map { it.toEntity() })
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
            parsedPage.copy(tracks = mergedTracks)
        }

        if (networkAttempt.isSuccess) {
            return networkAttempt
        }

        val cachedTracks = playlistDao.getTracksForPlaylist(albumId).map(TrackEntity::toDomain)
        return if (cachedTracks.isNotEmpty()) {
            Result.success(
                AlbumPage(
                    albumId = albumId,
                    title = fallbackAlbum?.title ?: cachedTracks.firstOrNull()?.album ?: "Album",
                    artistName = cachedTracks.firstOrNull()?.artist ?: "Unknown Artist",
                    yearOrSubtitle = fallbackAlbum?.subtitle,
                    thumbnailUrl = fallbackAlbum?.highResThumbnailUrl
                        ?: cachedTracks.firstOrNull()?.highResThumbnailUrl,
                    tracks = cachedTracks
                )
            )
        } else {
            networkAttempt
        }
    }

    /**
     * Fetches a dedicated [ArtistPage] (banner, bio, subscriber count, top songs, and discography)
     * from YouTube Music and merges local state for top songs.
     */
    suspend fun fetchArtistPage(
        artistId: String,
        fallbackArtist: ArtistItem? = null
    ): Result<ArtistPage> {
        return runCatching {
            val response = innerTubeClient.browse(artistId)
            val parsedPage = InnerTubeParser.parseArtistPage(
                artistId = artistId,
                root = response,
                fallbackArtist = fallbackArtist
            )
            val mergedTopSongs = mergeWithLocalState(parsedPage.topSongs)
            if (mergedTopSongs.isNotEmpty()) {
                trackDao.upsertTracks(mergedTopSongs.map { it.toEntity() })
            }
            parsedPage.copy(topSongs = mergedTopSongs)
        }
    }

    /**
     * Fetches the authenticated user's Google/YTM display name and updates [AuthManager].
     */
    suspend fun fetchAccountProfile(): Result<String> {
        return runCatching {
            val response = innerTubeClient.accountMenu()
            val accountName = InnerTubeParser.parseAccountName(response)
                ?: "YouTube Music Account"
            authManager.updateAccountName(accountName)
            accountName
        }
    }

    /**
     * Synchronizes the authenticated user's Liked Songs, Saved Playlists, and Saved Albums
     * from YouTube Music into Room.
     */
    suspend fun syncLibrary(): Result<LibrarySyncSummary> = runCatching {
        coroutineScope {
            val likedDeferred = async {
                val primary = runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS)
                    InnerTubeParser.parseBrowseTracks(root)
                }.getOrDefault(emptyList())

                if (primary.isNotEmpty()) {
                    primary
                } else {
                    runCatching {
                        val fallbackRoot = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS_FALLBACK)
                        InnerTubeParser.parseBrowseTracks(fallbackRoot)
                    }.getOrDefault(emptyList())
                }
            }
            val playlistsDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_PLAYLISTS)
                    InnerTubeParser.parseBrowsePlaylists(root, isAlbum = false)
                }.getOrDefault(emptyList())
            }
            val albumsDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_ALBUMS)
                    InnerTubeParser.parseBrowsePlaylists(root, isAlbum = true)
                }.getOrDefault(emptyList())
            }

            val remoteLiked = likedDeferred.await()
            val remotePlaylists = playlistsDeferred.await()
            val remoteAlbums = albumsDeferred.await()

            if (remoteLiked.isNotEmpty()) {
                val existingById = trackDao
                    .getTracksByIds(remoteLiked.map { it.videoId })
                    .associateBy { it.videoId }

                val likedEntities = remoteLiked.map { remote ->
                    val local = existingById[remote.videoId]?.toDomain()
                    remote.copy(
                        isLiked = true,
                        downloadState = local?.downloadState ?: DownloadState.NOT_DOWNLOADED
                    ).toEntity()
                }
                trackDao.upsertTracks(likedEntities)
            }

            if (remotePlaylists.isNotEmpty()) {
                playlistDao.clearPlaylistsByType(isAlbum = false)
                playlistDao.upsertPlaylists(remotePlaylists.map { it.toEntity() })
            }

            if (remoteAlbums.isNotEmpty()) {
                playlistDao.clearPlaylistsByType(isAlbum = true)
                playlistDao.upsertPlaylists(remoteAlbums.map { it.toEntity() })
            }

            LibrarySyncSummary(
                likedSongsCount = remoteLiked.size,
                playlistsCount = remotePlaylists.size,
                albumsCount = remoteAlbums.size
            )
        }
    }

    /**
     * Fetches tracks belonging to a [Playlist] or Album from YouTube Music, caches them in Room,
     * and falls back to locally cached playlist tracks if offline.
     */
    suspend fun fetchPlaylistTracks(playlist: Playlist): Result<List<Track>> {
        val browseId = normalizeBrowseId(playlist.playlistId)
        val networkAttempt = runCatching {
            val response = innerTubeClient.browse(browseId)
            val remoteTracks = InnerTubeParser.parseBrowseTracks(
                root = response,
                fallbackAlbum = if (playlist.isAlbum) playlist.title else null,
                fallbackThumbnailUrl = playlist.highResThumbnailUrl
            )
            val merged = mergeWithLocalState(remoteTracks)
            if (merged.isNotEmpty()) {
                trackDao.upsertTracks(merged.map { it.toEntity() })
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

    suspend fun getTrackById(videoId: String): Track? {
        return trackDao.getTrackById(videoId)?.toDomain()
    }

    suspend fun saveTrack(track: Track) {
        val existing = trackDao.getTrackById(track.videoId)?.toDomain()
        val merged = if (existing != null) {
            track.copy(
                isLiked = existing.isLiked,
                downloadState = existing.downloadState
            )
        } else {
            track
        }
        trackDao.upsertTrack(merged.toEntity())
    }

    suspend fun toggleLike(track: Track) {
        val existing = trackDao.getTrackById(track.videoId)
        val newLiked = !(existing?.isLiked ?: track.isLiked)
        if (existing == null) {
            trackDao.upsertTrack(track.copy(isLiked = newLiked).toEntity())
        } else {
            trackDao.updateLikedState(track.videoId, newLiked)
        }

        if (authManager.isSignedIn) {
            runCatching {
                innerTubeClient.setTrackLikeRemote(track.videoId, newLiked)
            }
        }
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

    private suspend fun mergeWithLocalState(remoteTracks: List<Track>): List<Track> {
        if (remoteTracks.isEmpty()) return emptyList()
        val existingById = trackDao
            .getTracksByIds(remoteTracks.map { it.videoId })
            .associateBy { it.videoId }

        return remoteTracks.map { remote ->
            val local = existingById[remote.videoId]?.toDomain()
            if (local != null) {
                remote.copy(
                    thumbnailUrl = remote.highResThumbnailUrl ?: local.highResThumbnailUrl,
                    isLiked = local.isLiked,
                    downloadState = local.downloadState
                )
            } else {
                remote.copy(thumbnailUrl = remote.highResThumbnailUrl)
            }
        }
    }

    private fun normalizeBrowseId(playlistId: String): String {
        return when {
            playlistId.startsWith("VL") ||
                playlistId.startsWith("MPREb_") ||
                playlistId.startsWith("UC") ||
                playlistId.startsWith("FE") -> playlistId
            else -> "VL$playlistId"
        }
    }

    companion object {
        private const val RECENT_PREFS_NAME = "treblewave_recents_prefs"
        private const val KEY_RECENT_VIDEO_IDS = "recent_video_ids"
        private const val MAX_RECENT_TRACKS = 32
    }
}
