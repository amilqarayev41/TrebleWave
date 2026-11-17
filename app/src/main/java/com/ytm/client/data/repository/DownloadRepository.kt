package com.ytm.client.data.repository

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.ytm.client.data.local.dao.TrackDao
import com.ytm.client.data.local.entity.TrackEntity
import com.ytm.client.data.local.entity.toEntity
import com.ytm.client.domain.model.DownloadState
import com.ytm.client.domain.model.Track
import com.ytm.client.media.DownloadUtil
import com.ytm.client.media.OfflineDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    private val trackDao: TrackDao
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _downloadProgress = MutableStateFlow<Map<String, TrackDownloadProgress>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> = _downloadProgress.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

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
                refreshCacheSize()
            }
        }

        override fun onIdle(downloadManager: DownloadManager) {
            stopProgressTicker()
            refreshCacheSize()
        }
    }

    init {
        downloadUtil.downloadManager.addListener(downloadListener)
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
     * Starts an offline download for [track], persisting its metadata in Room and dispatching
     * a [DownloadRequest] to [OfflineDownloadService] / [DownloadManager].
     */
    fun downloadTrack(track: Track) {
        scope.launch {
            val existing = trackDao.getTrackById(track.videoId)?.toDomain()
            val entity = (existing ?: track).copy(
                title = track.title,
                artist = track.artist,
                album = track.album ?: existing?.album,
                durationSeconds = track.durationSeconds ?: existing?.durationSeconds,
                thumbnailUrl = track.thumbnailUrl ?: existing?.thumbnailUrl,
                isLiked = existing?.isLiked ?: track.isLiked,
                downloadState = DownloadState.DOWNLOADING
            ).toEntity()
            trackDao.upsertTrack(entity)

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
                // Fallback direct enqueue if background service launch is restricted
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
            .filter { it.downloadState != DownloadState.DOWNLOADED && it.downloadState != DownloadState.DOWNLOADING }
            .forEach(::downloadTrack)
    }

    /**
     * Toggles download for [track]: starts download if not downloaded/failed, or removes it if
     * currently downloading or already downloaded.
     */
    fun toggleDownload(track: Track) {
        val liveState = _downloadProgress.value[track.videoId]?.state ?: track.downloadState
        when (liveState) {
            DownloadState.NOT_DOWNLOADED, DownloadState.FAILED -> downloadTrack(track)
            DownloadState.DOWNLOADING, DownloadState.DOWNLOADED -> removeDownload(track.videoId)
        }
    }

    /**
     * Cancels/removes a single track's offline download and evicts its cached bytes from [SimpleCache].
     */
    fun removeDownload(videoId: String) {
        scope.launch {
            _downloadProgress.update { it - videoId }
            trackDao.updateDownloadState(videoId, DownloadState.NOT_DOWNLOADED.name)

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
     * Removes all offline downloads and clears their cached audio bytes.
     */
    fun removeAllDownloads(tracks: List<Track>) {
        scope.launch {
            tracks.forEach { track ->
                trackDao.updateDownloadState(track.videoId, DownloadState.NOT_DOWNLOADED.name)
                runCatching { downloadUtil.downloadCache.removeResource(track.videoId) }
            }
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

    fun refreshCacheSize() {
        runCatching {
            _cacheSizeBytes.value = downloadUtil.downloadCache.cacheSpace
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
                delay(500L)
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
}
