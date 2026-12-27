package com.amil.treblewave.data.repository

import android.content.Context
import com.amil.treblewave.data.local.dao.ArtistDao
import com.amil.treblewave.data.local.dao.ListeningStatsDao
import com.amil.treblewave.data.local.entity.ListeningStatsEntity
import com.amil.treblewave.data.remote.ArtistMediaFetcher
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class RankedStatItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val listenedMs: Long,
    val playCount: Int = 0,
    val album: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val sampleVideoId: String? = null
)

data class ListeningStatsSummary(
    val totalListenedMs: Long = 0L,
    val uniqueSongsCount: Int = 0,
    val totalPlaysCount: Int = 0,
    val topSongs: List<RankedStatItem> = emptyList(),
    val topAlbums: List<RankedStatItem> = emptyList(),
    val topArtists: List<RankedStatItem> = emptyList(),
    val topGenres: List<RankedStatItem> = emptyList(),
    val heroArtworkUrl: String? = null
) {
    val isEmpty: Boolean
        get() = totalListenedMs <= 0L || topSongs.isEmpty()
}

/**
 * Tracks fresh, device-wide All-Time listening statistics in Room (`listening_stats`):
 * - Counts actual listened milliseconds of YouTube Music streams (strictly excluding Local Files & podcasts).
 * - Clamps per-tick elapsed wall time so seeks, pauses, or device sleep never inflate listening time.
 * - Quietly resolves & caches each track's genre (and missing album name) in the background via iTunes Search.
 */
class ListeningStatsRepository(
    context: Context,
    private val statsDao: ListeningStatsDao,
    private val artistDao: ArtistDao,
    private val playerConnection: PlayerConnection,
    private val okHttpClient: OkHttpClient,
    private val artistMediaFetcher: ArtistMediaFetcher,
    private val youtubeArtistPhotoResolver: suspend (artistName: String, artistId: String?) -> String? = { _, _ -> null }
) {
    private val artistPhotoPrefs = context.applicationContext.getSharedPreferences(
        ARTIST_PHOTO_PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbMutex = Mutex()
    private val inFlightGenres = ConcurrentHashMap.newKeySet<String>()
    private val inFlightArtistPhotos = ConcurrentHashMap.newKeySet<String>()
    private val failedArtistPhotoTimestamps = ConcurrentHashMap<String, Long>()
    private val artistGenreCache = ConcurrentHashMap<String, String>()
    private val resolvedArtistPhotos = MutableStateFlow<Map<String, String>>(loadPersistedArtistPhotos())

    private fun loadPersistedArtistPhotos(): Map<String, String> {
        val out = linkedMapOf<String, String>()
        for ((k, v) in artistPhotoPrefs.all) {
            val url = v as? String
            if (!url.isNullOrBlank()) {
                out[k] = url
            }
        }
        return out
    }

    private fun scheduleArtistPhotoResolution(artistKey: String, artistName: String, artistId: String?) {
        if (artistKey.isBlank() || artistName.isBlank()) return
        if (resolvedArtistPhotos.value.containsKey(artistKey)) return
        val lastFail = failedArtistPhotoTimestamps[artistKey]
        if (lastFail != null && System.currentTimeMillis() - lastFail < ARTIST_PHOTO_RETRY_COOLDOWN_MS) {
            return
        }
        if (!inFlightArtistPhotos.add(artistKey)) return

        scope.launch {
            try {
                // 1. Apple Music official artist portrait (circleArtwork)
                val applePortrait = runCatching {
                    artistMediaFetcher.fetchArtistMedia(artistName).portraitUrl
                }.getOrNull()?.takeIf { it.isNotBlank() }

                // 2. Fallback to YouTube Music official artist profile photo
                val resolvedUrl = applePortrait ?: runCatching {
                    youtubeArtistPhotoResolver(artistName, artistId)
                }.getOrNull()?.takeIf { it.isNotBlank() }

                if (!resolvedUrl.isNullOrBlank()) {
                    artistPhotoPrefs.edit().putString(artistKey, resolvedUrl).apply()
                    resolvedArtistPhotos.update { it + (artistKey to resolvedUrl) }
                } else {
                    failedArtistPhotoTimestamps[artistKey] = System.currentTimeMillis()
                }
            } finally {
                inFlightArtistPhotos.remove(artistKey)
            }
        }
    }

    @Volatile
    private var started = false

    private var activeTrack: Track? = null
    private var activeQueueItemId: Long? = null
    private var lastTickWallMs: Long = 0L
    private var pendingFlushMs: Long = 0L
    private var sessionListenedMs: Long = 0L
    private var pendingPlayCount: Int = 0
    private var countedPlayForCurrentSession: Boolean = false

    fun start() {
        if (started) return
        started = true

        // Quietly backfill genres for any previously un-resolved rows (e.g. played while offline)
        scope.launch {
            runCatching {
                val unresolved = statsDao.getUnresolvedGenreEntries(limit = 30)
                for (entry in unresolved) {
                    scheduleGenreResolution(
                        videoId = entry.videoId,
                        title = entry.title,
                        artist = entry.artist
                    )
                }
            }
        }

        scope.launch {
            playerConnection.uiState.collect { state ->
                val track = state.currentTrack
                val nowWallMs = System.currentTimeMillis()

                // Strictly exclude Local Files and Podcast episodes
                if (track == null || track.isLocalFile || track.isPodcastEpisode) {
                    flushActiveSessionAsync()
                    resetSessionState()
                    return@collect
                }

                val currentQueueId = state.queueItemIds.getOrNull(state.currentQueueIndex)
                val isNewSession = activeTrack?.videoId != track.videoId ||
                    (currentQueueId != null && currentQueueId != activeQueueItemId)

                if (isNewSession) {
                    flushActiveSessionAsync()
                    activeTrack = track
                    activeQueueItemId = currentQueueId
                    lastTickWallMs = nowWallMs
                    pendingFlushMs = 0L
                    sessionListenedMs = 0L
                    pendingPlayCount = 0
                    countedPlayForCurrentSession = false
                } else {
                    // Keep metadata fresh (e.g., if album or high-res thumbnail becomes known)
                    activeTrack = track
                }

                if (state.isPlaying && !state.isBuffering) {
                    val rawDelta = nowWallMs - lastTickWallMs
                    lastTickWallMs = nowWallMs
                    if (rawDelta in 1L..MAX_VALID_TICK_MS) {
                        pendingFlushMs += rawDelta
                        sessionListenedMs += rawDelta
                        if (!countedPlayForCurrentSession && sessionListenedMs >= PLAY_COUNT_THRESHOLD_MS) {
                            countedPlayForCurrentSession = true
                            pendingPlayCount += 1
                        }
                        if (pendingFlushMs >= FLUSH_INTERVAL_MS) {
                            flushActiveSessionAsync()
                        }
                    }
                } else {
                    lastTickWallMs = nowWallMs
                    if (pendingFlushMs >= MIN_FLUSH_ON_PAUSE_MS || pendingPlayCount > 0) {
                        flushActiveSessionAsync()
                    }
                }
            }
        }
    }

    private fun resetSessionState() {
        activeTrack = null
        activeQueueItemId = null
        lastTickWallMs = 0L
        pendingFlushMs = 0L
        sessionListenedMs = 0L
        pendingPlayCount = 0
        countedPlayForCurrentSession = false
    }

    private fun flushActiveSessionAsync() {
        val trackSnap = activeTrack ?: return
        val deltaMs = pendingFlushMs
        val deltaPlays = pendingPlayCount
        if (deltaMs <= 0L && deltaPlays <= 0) return

        pendingFlushMs = 0L
        pendingPlayCount = 0

        scope.launch {
            persistListeningDelta(trackSnap, deltaMs, deltaPlays)
        }
    }

    private suspend fun persistListeningDelta(track: Track, deltaMs: Long, deltaPlays: Int) {
        if (track.isLocalFile || track.videoId.isBlank()) return
        val now = System.currentTimeMillis()
        var needsGenreLookup = false
        val cleanArtist = track.cleanArtist.trim().ifEmpty { track.artist.trim() }
        val cleanAlbum = track.cleanAlbum?.trim()?.takeIf { it.isNotEmpty() }
        val artwork = track.highResThumbnailUrl ?: track.thumbnailUrl

        dbMutex.withLock {
            val existing = statsDao.getByVideoId(track.videoId)
            val merged = if (existing != null) {
                existing.copy(
                    title = track.title.trim().ifEmpty { existing.title },
                    artist = cleanArtist.ifEmpty { existing.artist },
                    album = existing.album?.takeIf { it.isNotBlank() } ?: cleanAlbum,
                    albumId = existing.albumId?.takeIf { it.isNotBlank() } ?: track.albumId,
                    artistId = existing.artistId?.takeIf { it.isNotBlank() } ?: track.artistId,
                    thumbnailUrl = artwork ?: existing.thumbnailUrl,
                    listenedMs = existing.listenedMs + deltaMs,
                    playCount = existing.playCount + deltaPlays,
                    lastPlayedAtEpochMs = now
                )
            } else {
                ListeningStatsEntity(
                    videoId = track.videoId,
                    title = track.title.trim().ifEmpty { "Unknown Track" },
                    artist = cleanArtist.ifEmpty { "Unknown Artist" },
                    album = cleanAlbum,
                    albumId = track.albumId,
                    artistId = track.artistId,
                    thumbnailUrl = artwork,
                    genre = null,
                    genreResolved = false,
                    listenedMs = deltaMs,
                    playCount = deltaPlays,
                    lastPlayedAtEpochMs = now
                )
            }
            statsDao.upsert(merged)
            needsGenreLookup = !merged.genreResolved
        }

        if (needsGenreLookup) {
            scheduleGenreResolution(
                videoId = track.videoId,
                title = track.title,
                artist = cleanArtist
            )
        }
    }

    private fun scheduleGenreResolution(videoId: String, title: String, artist: String) {
        if (videoId.isBlank()) return
        if (!inFlightGenres.add(videoId)) return

        scope.launch {
            try {
                val resolved = lookupGenreAndAlbumFromItunes(title = title, artist = artist)
                if (resolved != null) {
                    dbMutex.withLock {
                        statsDao.updateResolvedMetadata(
                            videoId = videoId,
                            genre = resolved.genre,
                            resolvedAlbum = resolved.album
                        )
                    }
                }
            } finally {
                inFlightGenres.remove(videoId)
            }
        }
    }

    private data class ResolvedTrackMeta(
        val genre: String?,
        val album: String?
    )

    /**
     * Queries iTunes Search API quietly for accurate genre & missing album name.
     * Returns `null` ONLY on network/HTTP failure so offline tracks retry later;
     * returns `ResolvedTrackMeta(genre, album)` on HTTP 200 so misses don't hammer the API.
     */
    private fun lookupGenreAndAlbumFromItunes(title: String, artist: String): ResolvedTrackMeta? {
        val primaryArtist = Track.splitArtistNames(artist).firstOrNull()?.trim().orEmpty()
            .ifEmpty { artist.trim() }
        val cleanTitle = cleanQueryTitle(title)
        val query = "$primaryArtist $cleanTitle".trim()
        if (query.isBlank()) return ResolvedTrackMeta(genre = null, album = null)

        val normArtist = normalizeForMatch(primaryArtist)
        val normTitle = normalizeForMatch(cleanTitle)

        // 1. Song search on iTunes
        val songJson = executeItunesSearch(term = query, entity = "song", limit = 6)
            ?: return null // Network failure: retry next launch

        val results = songJson.optJSONArray("results")
        var bestGenre: String? = null
        var bestAlbum: String? = null
        var bestScore = -1

        if (results != null) {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val resArtist = item.optString("artistName").trim()
                val resTitle = item.optString("trackName").trim()
                val resGenre = normalizeGenreName(item.optString("primaryGenreName"))
                val resAlbum = cleanItunesAlbumName(item.optString("collectionName"))

                val normResArtist = normalizeForMatch(resArtist)
                val normResTitle = normalizeForMatch(cleanQueryTitle(resTitle))

                var score = 0
                if (normArtist.isNotEmpty() && (normResArtist == normArtist || normResArtist.contains(normArtist) || normArtist.contains(normResArtist))) {
                    score += 5
                }
                if (normTitle.isNotEmpty() && (normResTitle == normTitle || normResTitle.contains(normTitle) || normTitle.contains(normResTitle))) {
                    score += 5
                }
                if (resGenre != null) score += 2
                if (resAlbum != null) score += 1

                if (score > bestScore && score >= 5) {
                    bestScore = score
                    bestGenre = resGenre
                    bestAlbum = resAlbum
                }
            }
        }

        // 2. Fallback to artist-level genre lookup if song search didn't yield a genre
        if (bestGenre == null && primaryArtist.isNotBlank()) {
            val cachedArtistGenre = artistGenreCache[normArtist]
            if (cachedArtistGenre != null) {
                bestGenre = cachedArtistGenre
            } else {
                val artistJson = executeItunesSearch(term = primaryArtist, entity = "musicArtist", limit = 3)
                val artistResults = artistJson?.optJSONArray("results")
                if (artistResults != null) {
                    for (i in 0 until artistResults.length()) {
                        val item = artistResults.optJSONObject(i) ?: continue
                        val resName = normalizeForMatch(item.optString("artistName"))
                        val g = normalizeGenreName(item.optString("primaryGenreName"))
                        if (g != null && (resName == normArtist || resName.contains(normArtist) || normArtist.contains(resName))) {
                            bestGenre = g
                            break
                        }
                    }
                }
            }
        }

        if (bestGenre != null && normArtist.isNotEmpty()) {
            artistGenreCache[normArtist] = bestGenre
        }

        return ResolvedTrackMeta(genre = bestGenre, album = bestAlbum)
    }

    private fun executeItunesSearch(term: String, entity: String, limit: Int): JSONObject? {
        return runCatching {
            val encoded = URLEncoder.encode(term, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&entity=$entity&limit=$limit&country=US"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) null else JSONObject(body)
            }
        }.getOrNull()
    }

    fun observeSummary(): Flow<ListeningStatsSummary> {
        return combine(
            statsDao.observeAllStats(),
            artistDao.observeSubscribedArtists(),
            resolvedArtistPhotos
        ) { entries, subscribedArtists, cachedArtistPhotos ->
            if (entries.isEmpty()) {
                return@combine ListeningStatsSummary()
            }

            val subscribedArtById = subscribedArtists
                .filter { !it.thumbnailUrl.isNullOrBlank() }
                .associate { it.artistId.removePrefix("MPLA").trim() to it.thumbnailUrl!! }
            val subscribedArtByName = subscribedArtists
                .filter { !it.thumbnailUrl.isNullOrBlank() }
                .associate { it.name.trim().lowercase(Locale.ROOT) to it.thumbnailUrl!! }

            val totalListenedMs = entries.sumOf { it.listenedMs }
            val totalPlaysCount = entries.sumOf { it.playCount.coerceAtLeast(if (it.listenedMs >= PLAY_COUNT_THRESHOLD_MS) 1 else 0) }

            // Top 5 Songs
            val topSongs = entries
                .sortedByDescending { it.listenedMs }
                .take(5)
                .map { e ->
                    RankedStatItem(
                        id = e.videoId,
                        title = e.title,
                        subtitle = e.artist,
                        thumbnailUrl = e.thumbnailUrl,
                        listenedMs = e.listenedMs,
                        playCount = e.playCount,
                        album = e.album,
                        albumId = e.albumId,
                        artistId = e.artistId,
                        sampleVideoId = e.videoId
                    )
                }

            // Top 5 Albums (grouped by albumId or normalized album + primary artist)
            data class AlbumBucket(
                val key: String,
                var title: String,
                var artist: String,
                var albumId: String?,
                var artistId: String?,
                var sampleVideoId: String?,
                var thumbnailUrl: String?,
                var listenedMs: Long,
                var playCount: Int
            )
            val albumBuckets = linkedMapOf<String, AlbumBucket>()
            for (e in entries) {
                val rawAlbum = e.album?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val primaryArtist = Track.splitArtistNames(e.artist).firstOrNull()?.trim().orEmpty()
                    .ifEmpty { e.artist.trim() }
                val key = e.albumId?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "${rawAlbum.lowercase(Locale.ROOT)}|${primaryArtist.lowercase(Locale.ROOT)}"
                val existing = albumBuckets[key]
                if (existing == null) {
                    albumBuckets[key] = AlbumBucket(
                        key = key,
                        title = rawAlbum,
                        artist = primaryArtist,
                        albumId = e.albumId?.trim()?.takeIf { it.isNotEmpty() },
                        artistId = e.artistId?.trim()?.takeIf { it.isNotEmpty() },
                        sampleVideoId = e.videoId,
                        thumbnailUrl = e.thumbnailUrl,
                        listenedMs = e.listenedMs,
                        playCount = e.playCount
                    )
                } else {
                    existing.listenedMs += e.listenedMs
                    existing.playCount += e.playCount
                    if (existing.albumId.isNullOrBlank() && !e.albumId.isNullOrBlank()) {
                        existing.albumId = e.albumId.trim()
                    }
                    if (existing.artistId.isNullOrBlank() && !e.artistId.isNullOrBlank()) {
                        existing.artistId = e.artistId.trim()
                    }
                    if (existing.thumbnailUrl.isNullOrBlank() && !e.thumbnailUrl.isNullOrBlank()) {
                        existing.thumbnailUrl = e.thumbnailUrl
                    }
                }
            }
            val topAlbums = albumBuckets.values
                .sortedByDescending { it.listenedMs }
                .take(5)
                .map { b ->
                    RankedStatItem(
                        id = b.key,
                        title = b.title,
                        subtitle = b.artist,
                        thumbnailUrl = b.thumbnailUrl,
                        listenedMs = b.listenedMs,
                        playCount = b.playCount,
                        album = b.title,
                        albumId = b.albumId,
                        artistId = b.artistId,
                        sampleVideoId = b.sampleVideoId
                    )
                }

            // Top 5 Artists (grouped by primary artist name)
            data class ArtistBucket(
                val key: String,
                var displayName: String,
                var artistId: String?,
                var sampleVideoId: String?,
                var topTrackThumb: String?,
                var topTrackMs: Long,
                var listenedMs: Long,
                var playCount: Int
            )
            val artistBuckets = linkedMapOf<String, ArtistBucket>()
            for (e in entries) {
                val primaryArtist = Track.splitArtistNames(e.artist).firstOrNull()?.trim().orEmpty()
                    .ifEmpty { e.artist.trim() }
                if (primaryArtist.isBlank()) continue
                val key = primaryArtist.lowercase(Locale.ROOT)
                val existing = artistBuckets[key]
                if (existing == null) {
                    artistBuckets[key] = ArtistBucket(
                        key = key,
                        displayName = primaryArtist,
                        artistId = e.artistId?.trim()?.takeIf { it.isNotEmpty() },
                        sampleVideoId = e.videoId,
                        topTrackThumb = e.thumbnailUrl,
                        topTrackMs = e.listenedMs,
                        listenedMs = e.listenedMs,
                        playCount = e.playCount
                    )
                } else {
                    existing.listenedMs += e.listenedMs
                    existing.playCount += e.playCount
                    if (existing.artistId.isNullOrBlank() && !e.artistId.isNullOrBlank()) {
                        existing.artistId = e.artistId.trim()
                    }
                    if (e.listenedMs > existing.topTrackMs && !e.thumbnailUrl.isNullOrBlank()) {
                        existing.topTrackMs = e.listenedMs
                        existing.topTrackThumb = e.thumbnailUrl
                        existing.sampleVideoId = e.videoId
                    }
                }
            }
            val topArtists = artistBuckets.values
                .sortedByDescending { it.listenedMs }
                .take(5)
                .map { b ->
                    val cleanArtistId = b.artistId?.removePrefix("MPLA")?.trim()?.takeIf { it.isNotEmpty() }
                    val artistPhoto = cleanArtistId?.let { subscribedArtById[it] }
                        ?: subscribedArtByName[b.key]
                        ?: cachedArtistPhotos[b.key]
                        ?: artistMediaFetcher.getCached(b.displayName)?.portraitUrl
                    if (artistPhoto.isNullOrBlank()) {
                        // Never display a song's album cover as an artist portrait; fetch the real portrait asynchronously
                        scheduleArtistPhotoResolution(
                            artistKey = b.key,
                            artistName = b.displayName,
                            artistId = cleanArtistId
                        )
                    }
                    RankedStatItem(
                        id = cleanArtistId ?: b.key,
                        title = b.displayName,
                        subtitle = null,
                        thumbnailUrl = artistPhoto,
                        listenedMs = b.listenedMs,
                        playCount = b.playCount,
                        artistId = cleanArtistId,
                        sampleVideoId = b.sampleVideoId
                    )
                }

            // Top 5 Genres
            data class GenreBucket(
                val key: String,
                val displayName: String,
                var listenedMs: Long,
                var playCount: Int
            )
            val genreBuckets = linkedMapOf<String, GenreBucket>()
            for (e in entries) {
                val g = e.genre?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val key = g.lowercase(Locale.ROOT)
                val existing = genreBuckets[key]
                if (existing == null) {
                    genreBuckets[key] = GenreBucket(
                        key = key,
                        displayName = g,
                        listenedMs = e.listenedMs,
                        playCount = e.playCount
                    )
                } else {
                    existing.listenedMs += e.listenedMs
                    existing.playCount += e.playCount
                }
            }
            val topGenres = genreBuckets.values
                .sortedByDescending { it.listenedMs }
                .take(5)
                .map { b ->
                    RankedStatItem(
                        id = b.key,
                        title = b.displayName,
                        subtitle = null,
                        thumbnailUrl = null,
                        listenedMs = b.listenedMs,
                        playCount = b.playCount
                    )
                }

            ListeningStatsSummary(
                totalListenedMs = totalListenedMs,
                uniqueSongsCount = entries.size,
                totalPlaysCount = totalPlaysCount,
                topSongs = topSongs,
                topAlbums = topAlbums,
                topArtists = topArtists,
                topGenres = topGenres,
                heroArtworkUrl = topSongs.firstOrNull()?.thumbnailUrl
            )
        }
    }

    private fun cleanQueryTitle(raw: String): String {
        return raw
            .replace(Regex("""\s*[\(\[]\s*(?:feat\.?|ft\.?|official\s+(?:video|audio|music\s+video|lyric\s+video)|lyrics?|audio|visualizer|hd|hq|4k|remaster(?:ed)?(?:\s+\d{4})?|explicit|clean)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+feat\.?\s+.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun cleanItunesAlbumName(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return cleaned
            .replace(Regex("""\s*-\s*(?:Single|EP)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun normalizeGenreName(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("Music", ignoreCase = true)) return null
        return trimmed
    }

    private fun normalizeForMatch(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    companion object {
        private const val ARTIST_PHOTO_PREFS_NAME = "treblewave_stats_artist_photos"
        private const val ARTIST_PHOTO_RETRY_COOLDOWN_MS = 10L * 60L * 1000L
        private const val MAX_VALID_TICK_MS = 2_500L
        private const val FLUSH_INTERVAL_MS = 5_000L
        private const val MIN_FLUSH_ON_PAUSE_MS = 1_000L
        private const val PLAY_COUNT_THRESHOLD_MS = 5_000L

        /**
         * Formats listened milliseconds cleanly as hours/minutes (or seconds when under 1 minute),
         * e.g. `"4h 12m"`, `"38m"`, `"1h"`, `"45s"`.
         */
        fun formatDuration(ms: Long): String {
            if (ms <= 0L) return "0m"
            val totalSeconds = ms / 1_000L
            if (totalSeconds < 60L) {
                return "${totalSeconds.coerceAtLeast(1L)}s"
            }
            val totalMinutes = totalSeconds / 60L
            val hours = totalMinutes / 60L
            val mins = totalMinutes % 60L
            return when {
                hours <= 0L -> "${totalMinutes}m"
                mins == 0L -> "${hours}h"
                else -> "${hours}h ${mins}m"
            }
        }
    }
}
