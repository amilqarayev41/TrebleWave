package com.amil.treblewave.data.repository

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.amil.treblewave.data.local.dao.TrackDao
import com.amil.treblewave.data.local.entity.TrackEntity
import com.amil.treblewave.data.local.entity.toEntity
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.media.DownloadUtil
import com.amil.treblewave.media.OfflineDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class TrackDownloadProgress(
    val videoId: String,
    val state: DownloadState,
    val percentDownloaded: Float = 0f,
    val bytesDownloaded: Long = 0L
)

@OptIn(UnstableApi::class)
class DownloadRepository(
    context: Context,
    private val downloadUtil: DownloadUtil,
    private val artworkLoader: ArtworkLoader,
    private val streamResolver: StreamResolver,
    private val trackDao: TrackDao
) {
    private val appContext = context.applicationContext
    private val cachedOrderPrefs = appContext.getSharedPreferences(CACHED_ORDER_PREFS_NAME, Context.MODE_PRIVATE)
    private val firstCachedAtMap = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _downloadProgress = MutableStateFlow<Map<String, TrackDownloadProgress>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> = _downloadProgress.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _cachedVideoIds = MutableStateFlow<Set<String>>(emptySet())
    val cachedVideoIds: StateFlow<Set<String>> = _cachedVideoIds.asStateFlow()

    private var progressTickerJob: Job? = null

    private val downloadListener = object : DownloadManager.Listener {
        override fun onInitialized(downloadManager: DownloadManager) {
            scope.launch {
                syncExistingDownloadsFromIndex(downloadManager)
                refreshCacheSize()
            }
        }

        override fun onDownloadChanged(
            downloadManager: DownloadManager,
            download: Download,
            finalException: Exception?
        ) {
            val videoId = download.request.id
            val mappedState = mapMedia3DownloadState(download.state)
            val percent = download.percentDownloaded.takeIf { it != C.PERCENTAGE_UNSET.toFloat() }
                ?.coerceIn(0f, 100f) ?: 0f

            _downloadProgress.update { current ->
                current + (
                    videoId to TrackDownloadProgress(
                        videoId = videoId,
                        state = mappedState,
                        percentDownloaded = if (mappedState == DownloadState.DOWNLOADED) 100f else percent,
                        bytesDownloaded = download.bytesDownloaded
                    )
                )
            }

            scope.launch {
                trackDao.updateDownloadState(videoId, mappedState.name)
                if (mappedState == DownloadState.DOWNLOADED && !artworkLoader.hasLocalArtwork(videoId)) {
                    val savedTrack = trackDao.getTrackById(videoId)?.toDomain()
                    artworkLoader.downloadAndSaveOfflineArtwork(videoId, savedTrack?.thumbnailUrl)
                }
                refreshCacheSize()
            }

            if (downloadManager.currentDownloads.isNotEmpty()) {
                startProgressTicker()
            }
        }

        override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
            val videoId = download.request.id
            _downloadProgress.update { it - videoId }
            scope.launch {
                trackDao.updateDownloadState(videoId, DownloadState.NOT_DOWNLOADED.name)
                runCatching { downloadUtil.downloadCache.removeResource(videoId) }
                artworkLoader.removeOfflineArtwork(videoId)
                refreshCacheSize()
            }
        }

        override fun onIdle(downloadManager: DownloadManager) {
            stopProgressTicker()
            refreshCacheSize()
        }
    }

    init {
        runCatching {
            cachedOrderPrefs.all.forEach { (key, value) ->
                if (value is Long && value > 0L) {
                    firstCachedAtMap[key] = value
                }
            }
        }
        downloadUtil.downloadManager.addListener(downloadListener)
        downloadUtil.onStreamAccessedCallback = {
            scope.launch {
                delay(2_500L)
                refreshCacheSize()
            }
        }
        scope.launch {
            syncExistingDownloadsFromIndex(downloadUtil.downloadManager)
            refreshCacheSize()
        }
    }

    /**
     * Observes all tracks in Room that are downloaded, currently downloading, or failed.
     */
    fun observeOfflineTracks(): Flow<List<Track>> {
        return trackDao.observeDownloadedTracks().map { entities ->
            entities.map(TrackEntity::toDomain)
        }
    }

    /**
     * Observes tracks whose audio streams are cached in ExoPlayer's persistent [SimpleCache]
     * from recent streaming, sorted by immutable initial `firstCachedAt` timestamp descending
     * (with alphabetical title + videoId tie-breakers) so tapping or replaying a song never
     * reshuffles or jumps the list.
     */
    fun observeCachedTracks(): Flow<List<Track>> {
        return combine(
            trackDao.observeAllTracksStable(),
            _cachedVideoIds
        ) { entities, cachedIds ->
            if (cachedIds.isEmpty()) {
                emptyList()
            } else {
                entities.mapNotNull { entity ->
                    val effectiveKey = streamResolver.getEffectiveCacheKey(entity.videoId)
                    val isCachedInSimpleCache = entity.videoId in cachedIds || effectiveKey in cachedIds
                    if (isCachedInSimpleCache) {
                        entity.toDomain()
                    } else {
                        null
                    }
                }.sortedWith(
                    compareByDescending<Track> { track ->
                        val effectiveKey = streamResolver.getEffectiveCacheKey(track.videoId)
                        firstCachedAtMap[track.videoId]
                            ?: firstCachedAtMap[effectiveKey]
                            ?: 0L
                    }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                        .thenBy { it.videoId }
                )
            }
        }.distinctUntilChanged()
    }

    /**
     * Starts an offline download for [track], persisting its metadata in Room, saving its
     * 1080x1080 cover artwork locally, and dispatching a [DownloadRequest] to [OfflineDownloadService].
     */
    fun downloadTrack(track: Track) {
        if (track.isLocalFile) return
        scope.launch {
            streamResolver.registerTrack(track)
            val existingEntity = trackDao.getTrackById(track.videoId)
            val existing = existingEntity?.toDomain()
            val rawThumb = track.thumbnailUrl ?: existing?.thumbnailUrl
            val now = System.currentTimeMillis()
            val stableDownloadedAt = existingEntity?.downloadedAtEpochMs?.takeIf { it > 0L } ?: now
            val entity = (existing ?: track).copy(
                title = track.title,
                artist = track.artist,
                album = track.album ?: existing?.album,
                artistId = track.artistId ?: existing?.artistId,
                albumId = track.albumId ?: existing?.albumId,
                durationSeconds = track.durationSeconds ?: existing?.durationSeconds,
                thumbnailUrl = rawThumb,
                musicVideoType = track.musicVideoType ?: existing?.musicVideoType,
                isLiked = existing?.isLiked ?: track.isLiked,
                downloadState = DownloadState.DOWNLOADING
            ).toEntity(
                downloadedAtEpochMs = stableDownloadedAt,
                updatedAtEpochMs = existingEntity?.updatedAtEpochMs ?: now
            )
            trackDao.upsertTrack(entity)

            // Download and save the 1080x1080 cover image locally alongside the track
            launch {
                artworkLoader.downloadAndSaveOfflineArtwork(track.videoId, rawThumb)
            }

            _downloadProgress.update { current ->
                current + (
                    track.videoId to TrackDownloadProgress(
                        videoId = track.videoId,
                        state = DownloadState.DOWNLOADING,
                        percentDownloaded = 0f,
                        bytesDownloaded = 0L
                    )
                )
            }

            val request = DownloadRequest.Builder(
                /* id = */ track.videoId,
                /* uri = */ DownloadUtil.buildTrackUri(track.videoId)
            )
                .setCustomCacheKey(track.videoId)
                .setData(track.title.toByteArray(Charsets.UTF_8))
                .build()

            runCatching {
                DownloadService.sendAddDownload(
                    appContext,
                    OfflineDownloadService::class.java,
                    request,
                    /* foreground = */ false
                )
            }.onFailure {
                downloadUtil.downloadManager.addDownload(request)
                downloadUtil.downloadManager.resumeDownloads()
            }

            startProgressTicker()
        }
    }

    /**
     * Enqueues all non-downloaded tracks in [tracks] for offline caching.
     */
    fun downloadTracks(tracks: List<Track>) {
        tracks
            .filter { !it.isLocalFile && it.downloadState != DownloadState.DOWNLOADED && it.downloadState != DownloadState.DOWNLOADING }
            .forEach(::downloadTrack)
    }

    /**
     * Toggles download for [track]: starts download if not downloaded/failed, or removes it if
     * currently downloading or already downloaded.
     */
    fun toggleDownload(track: Track) {
        if (track.isLocalFile) return
        val liveState = _downloadProgress.value[track.videoId]?.state ?: track.downloadState
        when (liveState) {
            DownloadState.NOT_DOWNLOADED, DownloadState.FAILED -> downloadTrack(track)
            DownloadState.DOWNLOADING, DownloadState.DOWNLOADED -> removeDownload(track.videoId)
        }
    }

    /**
     * Cancels/removes a single track's offline download, evicts its cached audio from [SimpleCache],
     * and deletes its locally saved cover artwork.
     */
    fun removeDownload(videoId: String) {
        scope.launch {
            _downloadProgress.update { it - videoId }
            trackDao.updateDownloadState(videoId, DownloadState.NOT_DOWNLOADED.name)
            artworkLoader.removeOfflineArtwork(videoId)

            runCatching {
                DownloadService.sendRemoveDownload(
                    appContext,
                    OfflineDownloadService::class.java,
                    videoId,
                    /* foreground = */ false
                )
            }.onFailure {
                downloadUtil.downloadManager.removeDownload(videoId)
            }

            runCatching {
                downloadUtil.downloadCache.removeResource(videoId)
            }
            refreshCacheSize()
        }
    }

    /**
     * Removes all offline downloads and clears their cached audio bytes and cover images.
     */
    fun removeAllDownloads(tracks: List<Track>) {
        scope.launch {
            tracks.forEach { track ->
                trackDao.updateDownloadState(track.videoId, DownloadState.NOT_DOWNLOADED.name)
                runCatching { downloadUtil.downloadCache.removeResource(track.videoId) }
                artworkLoader.removeOfflineArtwork(track.videoId)
            }
            artworkLoader.clearAllOfflineArtwork()
            _downloadProgress.value = emptyMap()

            runCatching {
                DownloadService.sendRemoveAllDownloads(
                    appContext,
                    OfflineDownloadService::class.java,
                    /* foreground = */ false
                )
            }.onFailure {
                downloadUtil.downloadManager.removeAllDownloads()
            }
            refreshCacheSize()
        }
    }

    fun removeCachedStream(videoId: String) {
        scope.launch {
            val effectiveKey = streamResolver.getEffectiveCacheKey(videoId)
            firstCachedAtMap.remove(videoId)
            firstCachedAtMap.remove(effectiveKey)
            runCatching {
                cachedOrderPrefs.edit()
                    .remove(videoId)
                    .remove(effectiveKey)
                    .apply()
            }
            runCatching { downloadUtil.downloadCache.removeResource(videoId) }
            runCatching { downloadUtil.downloadCache.removeResource(effectiveKey) }
            refreshCacheSize()
        }
    }

    fun refreshCacheSize() {
        runCatching {
            _cacheSizeBytes.value = downloadUtil.downloadCache.cacheSpace
            val currentCachedIds = downloadUtil.getCachedStreamVideoIds()
            if (currentCachedIds.isNotEmpty()) {
                val now = System.currentTimeMillis()
                var changedPrefs = false
                val editor = cachedOrderPrefs.edit()
                currentCachedIds.sorted().forEachIndexed { idx, id ->
                    if (!firstCachedAtMap.containsKey(id)) {
                        val assigned = now - idx
                        firstCachedAtMap[id] = assigned
                        editor.putLong(id, assigned)
                        changedPrefs = true
                    }
                }
                if (changedPrefs) {
                    editor.apply()
                }
            }
            _cachedVideoIds.value = currentCachedIds
        }
    }

    private suspend fun syncExistingDownloadsFromIndex(downloadManager: DownloadManager) {
        val loadedProgress = mutableMapOf<String, TrackDownloadProgress>()
        runCatching {
            downloadManager.downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) {
                    val download = cursor.download
                    val videoId = download.request.id
                    val state = mapMedia3DownloadState(download.state)
                    val percent = download.percentDownloaded
                        .takeIf { it != C.PERCENTAGE_UNSET.toFloat() }
                        ?.coerceIn(0f, 100f) ?: 0f

                    loadedProgress[videoId] = TrackDownloadProgress(
                        videoId = videoId,
                        state = state,
                        percentDownloaded = if (state == DownloadState.DOWNLOADED) 100f else percent,
                        bytesDownloaded = download.bytesDownloaded
                    )
                    trackDao.updateDownloadState(videoId, state.name)

                    if (state == DownloadState.DOWNLOADED && !artworkLoader.hasLocalArtwork(videoId)) {
                        val savedTrack = trackDao.getTrackById(videoId)?.toDomain()
                        if (savedTrack != null) {
                            scope.launch {
                                artworkLoader.downloadAndSaveOfflineArtwork(
                                    videoId,
                                    savedTrack.highResThumbnailUrl
                                )
                            }
                        }
                    }
                }
            }
        }
        if (loadedProgress.isNotEmpty()) {
            _downloadProgress.update { it + loadedProgress }
        }
    }

    private fun startProgressTicker() {
        if (progressTickerJob?.isActive == true) return
        progressTickerJob = scope.launch {
            while (isActive) {
                val activeDownloads = downloadUtil.downloadManager.currentDownloads
                if (activeDownloads.isEmpty()) break

                _downloadProgress.update { current ->
                    val updated = current.toMutableMap()
                    for (download in activeDownloads) {
                        val id = download.request.id
                        val state = mapMedia3DownloadState(download.state)
                        val percent = download.percentDownloaded
                            .takeIf { it != C.PERCENTAGE_UNSET.toFloat() }
                            ?.coerceIn(0f, 100f) ?: 0f
                        updated[id] = TrackDownloadProgress(
                            videoId = id,
                            state = state,
                            percentDownloaded = percent,
                            bytesDownloaded = download.bytesDownloaded
                        )
                    }
                    updated
                }
                refreshCacheSize()
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    private fun mapMedia3DownloadState(state: Int): DownloadState {
        return when (state) {
            Download.STATE_COMPLETED -> DownloadState.DOWNLOADED
            Download.STATE_DOWNLOADING,
            Download.STATE_QUEUED,
            Download.STATE_RESTARTING -> DownloadState.DOWNLOADING
            Download.STATE_FAILED -> DownloadState.FAILED
            else -> DownloadState.NOT_DOWNLOADED
        }
    }

    companion object {
        private const val CACHED_ORDER_PREFS_NAME = "treblewave_cached_songs_order"
    }
}
