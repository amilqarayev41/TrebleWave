package com.amil.treblewave.data.repository

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.amil.treblewave.data.local.OfflineLyricsStore
import com.amil.treblewave.data.local.dao.TrackDao
import com.amil.treblewave.data.local.entity.TrackEntity
import com.amil.treblewave.data.local.entity.toEntity
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.remote.LyricsFetcher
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

data class TrackDownloadProgress(
    val videoId: String,
    val state: DownloadState,
    val percentDownloaded: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val failureReason: String? = null
)

data class StorageBreakdown(
    val offlineDownloadsBytes: Long = 0L,
    val audioCacheBytes: Long = 0L,
    val imageCacheBytes: Long = 0L
) {
    val totalBytes: Long
        get() = offlineDownloadsBytes + audioCacheBytes + imageCacheBytes
}

@OptIn(UnstableApi::class)
class DownloadRepository(
    context: Context,
    private val downloadUtil: DownloadUtil,
    private val artworkLoader: ArtworkLoader,
    private val streamResolver: StreamResolver,
    private val trackDao: TrackDao,
    private val lyricsFetcher: LyricsFetcher? = null,
    private val offlineLyricsStore: OfflineLyricsStore? = null,
    private val appPreferences: AppPreferences? = null
) {
    private val appContext = context.applicationContext
    private val cachedOrderPrefs = appContext.getSharedPreferences(CACHED_ORDER_PREFS_NAME, Context.MODE_PRIVATE)
    private val firstCachedAtMap = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lyricsPrefetchSemaphore = Semaphore(permits = 3)

    private val _downloadProgress = MutableStateFlow<Map<String, TrackDownloadProgress>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> = _downloadProgress.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _storageBreakdown = MutableStateFlow(StorageBreakdown())
    val storageBreakdown: StateFlow<StorageBreakdown> = _storageBreakdown.asStateFlow()

    private val _cachedVideoIds = MutableStateFlow<Set<String>>(emptySet())
    val cachedVideoIds: StateFlow<Set<String>> = _cachedVideoIds.asStateFlow()

    private var progressTickerJob: Job? = null

    private fun prefetchOfflineLyrics(track: Track) {
        if (lyricsFetcher == null || offlineLyricsStore == null) return
        if (track.isLocalFile || track.isPodcastEpisode) return
        val wifiOnly = appPreferences?.settings?.value?.downloadOverWifiOnly == true
        if (wifiOnly && !downloadUtil.isOnUnmeteredNetwork()) return
        scope.launch(Dispatchers.IO) {
            if (offlineLyricsStore.hasLyrics(track.videoId)) return@launch
            lyricsPrefetchSemaphore.withPermit {
                if (offlineLyricsStore.hasLyrics(track.videoId)) return@withPermit
                val preferred = appPreferences?.settings?.value?.lyricsProvider ?: LyricsProvider.AUTO
                val fetched = runCatching {
                    lyricsFetcher.fetchLyrics(
                        track = track,
                        preferredProvider = preferred,
                        allowFallback = true
                    )
                }.getOrNull()
                if (fetched != null && !fetched.isEmpty) {
                    offlineLyricsStore.save(track.videoId, fetched)
                }
            }
        }
    }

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

            val failureReason = if (mappedState == DownloadState.FAILED) {
                val resolvedReason = downloadUtil.getFailureReason(videoId)
                    ?: DownloadUtil.classifyFailureReason(finalException)
                Log.e(
                    TAG,
                    "Track download FAILED [videoId=$videoId, reason=$resolvedReason, " +
                        "bytes=${download.bytesDownloaded}, percent=${"%.1f".format(percent)}%, " +
                        "stopReason=${download.stopReason}, failReason=${download.failureReason}, " +
                        "ex=${finalException?.javaClass?.simpleName}: ${finalException?.message}]",
                    finalException
                )
                resolvedReason
            } else {
                if (mappedState == DownloadState.DOWNLOADED) {
                    downloadUtil.clearFailureReason(videoId)
                }
                null
            }

            _downloadProgress.update { current ->
                current + (
                    videoId to TrackDownloadProgress(
                        videoId = videoId,
                        state = mappedState,
                        percentDownloaded = if (mappedState == DownloadState.DOWNLOADED) 100f else percent,
                        bytesDownloaded = download.bytesDownloaded,
                        failureReason = failureReason
                    )
                )
            }

            scope.launch {
                trackDao.updateDownloadState(videoId, mappedState.name)
                if (mappedState == DownloadState.DOWNLOADED) {
                    // Evict any redundant entry from the streaming cache so storage is never duplicated
                    downloadUtil.evictFromStreamCache(videoId)
                    clearCachedOrderEntry(videoId)
                    val savedTrack = trackDao.getTrackById(videoId)?.toDomain()
                    if (!artworkLoader.hasLocalArtwork(videoId)) {
                        artworkLoader.downloadAndSaveOfflineArtwork(videoId, savedTrack?.thumbnailUrl)
                    }
                    if (savedTrack != null && offlineLyricsStore?.hasLyrics(videoId) != true) {
                        prefetchOfflineLyrics(savedTrack)
                    }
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
                runCatching { downloadUtil.removeOfflineAudio(videoId) }
                artworkLoader.removeOfflineArtwork(videoId)
                offlineLyricsStore?.delete(videoId)
                refreshCacheSize()
            }
        }

        override fun onIdle(downloadManager: DownloadManager) {
            stopProgressTicker()
            scope.launch { refreshCacheSize() }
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
        appPreferences?.let { prefs ->
            scope.launch {
                prefs.settings
                    .map { it.downloadOverWifiOnly }
                    .distinctUntilChanged()
                    .collect { wifiOnly ->
                        downloadUtil.applyDownloadWifiOnly(wifiOnly)
                    }
            }
        }
        downloadUtil.onStreamAccessedCallback = {
            scope.launch {
                delay(3_000L)
                refreshCacheSize()
                delay(10_000L)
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
     * Observes tracks whose audio streams are **100% fully cached** in [DownloadUtil.streamAudioCache]
     * from recent streaming — strictly excluding local files and already-downloaded tracks — sorted
     * by immutable initial `firstCachedAt` timestamp descending (with alphabetical title + videoId
     * tie-breakers) so tapping or replaying a song never reshuffles or jumps the list.
     */
    fun observeCachedTracks(): Flow<List<Track>> {
        return combine(
            trackDao.observeAllTracksStable(),
            _cachedVideoIds,
            _downloadProgress
        ) { entities, cachedIds, progressMap ->
            if (cachedIds.isEmpty()) {
                emptyList()
            } else {
                entities.mapNotNull { entity ->
                    if (entity.videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return@mapNotNull null
                    val liveDownloadState = progressMap[entity.videoId]?.state
                    val isDownloadedOrDownloading = entity.downloadState == DownloadState.DOWNLOADED.name ||
                        entity.downloadState == DownloadState.DOWNLOADING.name ||
                        liveDownloadState == DownloadState.DOWNLOADED ||
                        liveDownloadState == DownloadState.DOWNLOADING
                    if (isDownloadedOrDownloading) return@mapNotNull null

                    val effectiveKey = streamResolver.getEffectiveCacheKey(entity.videoId)
                    val isCachedInStreamCache = entity.videoId in cachedIds || effectiveKey in cachedIds
                    if (isCachedInStreamCache) {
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
     * Starts an offline download for [track], persisting its metadata in Room, evicting any
     * duplicate entry from the stream cache, saving its 1080x1080 cover artwork locally, and
     * dispatching a [DownloadRequest] to [OfflineDownloadService].
     */
    fun downloadTrack(track: Track) {
        if (track.isLocalFile) return
        scope.launch {
            streamResolver.registerTrack(track)
            downloadUtil.clearFailureReason(track.videoId)
            // Keep any active playback spans in streamAudioCache intact while downloading;
            // redundant stream-cache eviction happens once the offline file is atomically committed.
            clearCachedOrderEntry(track.videoId)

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

            // Download and save the 1080x1080 cover image locally alongside the track (respecting Wi-Fi-only)
            val wifiOnly = appPreferences?.settings?.value?.downloadOverWifiOnly == true
            if (!wifiOnly || downloadUtil.isOnUnmeteredNetwork()) {
                launch {
                    artworkLoader.downloadAndSaveOfflineArtwork(track.videoId, rawThumb)
                }
            }

            // Automatically fetch and cache lyrics for offline playback alongside the track
            prefetchOfflineLyrics(entity.toDomain())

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

            // Start in foreground dataSync mode on Android 14/15 & HyperOS so the OS doesn't kill
            // download sockets mid-transfer; gracefully fall back if background-restricted.
            val startedForeground = runCatching {
                DownloadService.sendAddDownload(
                    appContext,
                    OfflineDownloadService::class.java,
                    request,
                    /* foreground = */ true
                )
            }.isSuccess

            if (!startedForeground) {
                runCatching {
                    DownloadService.sendAddDownload(
                        appContext,
                        OfflineDownloadService::class.java,
                        request,
                        /* foreground = */ false
                    )
                }.onFailure { err ->
                    Log.w(TAG, "Falling back to direct DownloadManager enqueue for ${track.videoId}: ${err.message}")
                    downloadUtil.downloadManager.addDownload(request)
                    downloadUtil.downloadManager.resumeDownloads()
                }
            }

            refreshCacheSize()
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
     * and deletes its locally saved cover artwork and offline lyrics.
     */
    fun removeDownload(videoId: String) {
        scope.launch {
            _downloadProgress.update { it - videoId }
            trackDao.updateDownloadState(videoId, DownloadState.NOT_DOWNLOADED.name)
            artworkLoader.removeOfflineArtwork(videoId)
            offlineLyricsStore?.delete(videoId)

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
                downloadUtil.removeOfflineAudio(videoId)
            }
            pruneOrphanedOfflineFiles()
            refreshCacheSize()
        }
    }

    /**
     * Deletes offline downloads for the given collection's [tracks] at once without deleting
     * the playlist or album itself.
     */
    fun deleteDownloadsForTracks(tracks: List<Track>) {
        val targetIds = tracks
            .filter { !it.isLocalFile }
            .map { it.videoId }
            .distinct()
        if (targetIds.isEmpty()) return

        scope.launch {
            _downloadProgress.update { current -> current - targetIds.toSet() }
            targetIds.forEach { videoId ->
                trackDao.updateDownloadState(videoId, DownloadState.NOT_DOWNLOADED.name)
                artworkLoader.removeOfflineArtwork(videoId)
                offlineLyricsStore?.delete(videoId)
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
                    downloadUtil.removeOfflineAudio(videoId)
                }
            }
            pruneOrphanedOfflineFiles()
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
                runCatching { downloadUtil.removeOfflineAudio(track.videoId) }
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
            downloadUtil.pruneOrphanedDownloadCacheEntries(emptySet())
            refreshCacheSize()
        }
    }

    private fun clearCachedOrderEntry(videoId: String) {
        val effectiveKey = streamResolver.getEffectiveCacheKey(videoId)
        firstCachedAtMap.remove(videoId)
        firstCachedAtMap.remove(effectiveKey)
        runCatching {
            cachedOrderPrefs.edit()
                .remove(videoId)
                .remove(effectiveKey)
                .apply()
        }
    }

    fun removeCachedStream(videoId: String) {
        scope.launch {
            clearCachedOrderEntry(videoId)
            downloadUtil.evictFromStreamCache(videoId)
            refreshCacheSize()
        }
    }

    /**
     * Clears ALL temporary streamed audio cache entries without touching permanent offline downloads.
     */
    fun clearAudioCache(onDone: (() -> Unit)? = null) {
        scope.launch {
            downloadUtil.clearAudioCache()
            firstCachedAtMap.clear()
            runCatching { cachedOrderPrefs.edit().clear().apply() }
            refreshCacheSize()
            onDone?.invoke()
        }
    }

    /**
     * Clears ALL cached remote artwork from disk & memory without touching permanent offline covers.
     */
    fun clearImageCache(onDone: (() -> Unit)? = null) {
        scope.launch {
            artworkLoader.clearImageCache()
            refreshCacheSize()
            onDone?.invoke()
        }
    }

    fun applyAudioCacheLimit(maxBytes: Long) {
        scope.launch {
            downloadUtil.applyAudioCacheLimit(maxBytes)
            refreshCacheSize()
        }
    }

    fun applyImageCacheLimit(maxBytes: Long) {
        scope.launch {
            artworkLoader.applyDiskCacheLimit(maxBytes)
            refreshCacheSize()
        }
    }

    private suspend fun collectValidTrackedDownloadIdsAndKeys(): Pair<Set<String>, Set<String>> {
        val validIds = mutableSetOf<String>()
        runCatching {
            downloadUtil.downloadManager.downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) {
                    val dl = cursor.download
                    if (dl.state == Download.STATE_COMPLETED ||
                        dl.state == Download.STATE_DOWNLOADING ||
                        dl.state == Download.STATE_QUEUED ||
                        dl.state == Download.STATE_RESTARTING
                    ) {
                        validIds.add(dl.request.id)
                    }
                }
            }
        }
        runCatching {
            _downloadProgress.value.forEach { (id, progress) ->
                if (progress.state == DownloadState.DOWNLOADED || progress.state == DownloadState.DOWNLOADING) {
                    validIds.add(id)
                }
            }
        }
        val validKeys = mutableSetOf<String>()
        for (id in validIds) {
            validKeys.add(id)
            val effective = streamResolver.getEffectiveCacheKey(id)
            if (effective.isNotBlank()) validKeys.add(effective)
            validKeys.add("${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$id")
        }
        return validIds to validKeys
    }

    private suspend fun pruneOrphanedOfflineFiles() {
        runCatching {
            val (validIds, validKeys) = collectValidTrackedDownloadIdsAndKeys()
            downloadUtil.pruneOrphanedDownloadCacheEntries(validKeys)
            artworkLoader.pruneOrphanedOfflineArtwork(validIds)
        }
    }

    fun refreshCacheSize() {
        scope.launch {
            runCatching {
                val (validIds, validKeys) = collectValidTrackedDownloadIdsAndKeys()
                val offlineAudioBytes = downloadUtil.getTrackedOfflineDownloadsSizeBytes(validKeys)
                val offlineArtBytes = artworkLoader.getTrackedOfflineArtworkSizeBytes(validIds)
                val audioCacheBytes = downloadUtil.getAudioCacheSizeBytes()
                val imageCacheBytes = artworkLoader.getImageCacheSizeBytes()

                _cacheSizeBytes.value = offlineAudioBytes + audioCacheBytes
                _storageBreakdown.value = StorageBreakdown(
                    offlineDownloadsBytes = offlineAudioBytes + offlineArtBytes,
                    audioCacheBytes = audioCacheBytes,
                    imageCacheBytes = imageCacheBytes
                )

                val currentCachedIds = downloadUtil.getCachedStreamVideoIds(downloadedVideoIds = validIds)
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
                        bytesDownloaded = download.bytesDownloaded,
                        failureReason = if (state == DownloadState.FAILED) downloadUtil.getFailureReason(videoId) else null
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
        _downloadProgress.value = loadedProgress
        // Clean up any orphaned/legacy spans in downloadCache & offlineArtworkDir
        pruneOrphanedOfflineFiles()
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
                        val existingReason = current[id]?.failureReason
                        updated[id] = TrackDownloadProgress(
                            videoId = id,
                            state = state,
                            percentDownloaded = percent,
                            bytesDownloaded = download.bytesDownloaded,
                            failureReason = if (state == DownloadState.FAILED) {
                                downloadUtil.getFailureReason(id) ?: existingReason
                            } else {
                                null
                            }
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
        private const val TAG = "DownloadRepository"
        private const val CACHED_ORDER_PREFS_NAME = "treblewave_cached_songs_order"
    }
}
