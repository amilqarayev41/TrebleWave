package com.amil.treblewave.media

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.Downloader
import androidx.media3.exoplayer.offline.DownloaderFactory
import androidx.media3.exoplayer.scheduler.Requirements
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.StreamInfo
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.EOFException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.TreeSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import kotlin.math.min

/**
 * Typed download failure carrying concise user-facing diagnostics plus HTTP code and progress
 * so Logcat and the Downloads UI report exact failure reasons instead of a generic error.
 */
class DownloadFailureException(
    val shortReason: String,
    val httpCode: Int? = null,
    val bytesDownloaded: Long = 0L,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

@OptIn(UnstableApi::class)
class DownloadUtil(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val streamResolver: StreamResolver,
    private val appPreferences: AppPreferences
) {
    private val appContext = context.applicationContext

    @Volatile
    var onStreamAccessedCallback: (() -> Unit)? = null

    private val lastFailureReasons = ConcurrentHashMap<String, String>()

    /**
     * Dedicated directory for atomically committed offline audio files (`<videoId>.audio`).
     * Keeping offline files outside [SimpleCache] prevents span lock collisions with actively
     * playing or partially cached tracks while remaining 100% compatible with legacy entries in
     * [downloadCache].
     */
    private val offlineAudioDir: File by lazy {
        File(appContext.filesDir, OFFLINE_AUDIO_DIR_NAME).apply { mkdirs() }
    }

    /**
     * Staging directory for resumable in-progress downloads (`<videoId>.part` + `<videoId>.meta`).
     */
    private val downloadStagingDir: File by lazy {
        File(appContext.filesDir, DOWNLOAD_STAGING_DIR_NAME).apply { mkdirs() }
    }

    /**
     * Dedicated [OkHttpClient] for offline audio downloads with generous connect/read timeouts
     * and connection retry enabled so throttled mobile networks and `googlevideo.com` stalls
     * don't abort mid-file.
     */
    private val downloadOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Dedicated [OkHttpClient] for online chunked streaming with generous timeouts.
     */
    private val streamingOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val databaseProvider: DatabaseProvider by lazy {
        StandaloneDatabaseProvider(appContext)
    }

    /**
     * Legacy/fallback permanent cache for previously downloaded tracks stored inside Media3
     * `SimpleCache`. New downloads write atomically to [offlineAudioDir]; both are served
     * transparently during offline playback and accounted for in storage breakdown.
     */
    val downloadCache: SimpleCache by lazy {
        val cacheDir = File(appContext.filesDir, "ytm_audio_cache")
        SimpleCache(cacheDir, NoOpCacheEvictor(), databaseProvider)
    }

    private val streamCacheEvictor: DynamicLruCacheEvictor by lazy {
        DynamicLruCacheEvictor(appPreferences.settings.value.audioCacheLimitBytes)
    }

    /**
     * Separate LRU-bounded cache EXCLUSIVELY for streamed remote audio tracks.
     * Downloaded tracks and local files are never written here.
     */
    val streamAudioCache: SimpleCache by lazy {
        val cacheDir = File(appContext.filesDir, "ytm_stream_cache")
        SimpleCache(cacheDir, streamCacheEvictor, databaseProvider)
    }

    fun getFailureReason(videoId: String): String? = lastFailureReasons[videoId]

    fun clearFailureReason(videoId: String) {
        lastFailureReasons.remove(videoId)
    }

    private fun recordFailureReason(videoId: String, reason: String) {
        lastFailureReasons[videoId] = reason
    }

    private fun safeFileId(videoId: String): String {
        return videoId.replace(SAFE_FILE_ID_REGEX, "_")
    }

    private fun offlineAudioFileFor(videoId: String): File {
        return File(offlineAudioDir, "${safeFileId(videoId)}$OFFLINE_AUDIO_EXT")
    }

    private fun stagingPartFileFor(videoId: String): File {
        return File(downloadStagingDir, "${safeFileId(videoId)}$STAGING_PART_EXT")
    }

    private fun stagingMetaFileFor(videoId: String): File {
        return File(downloadStagingDir, "${safeFileId(videoId)}$STAGING_META_EXT")
    }

    fun getCompletedOfflineFile(videoId: String): File? {
        if (videoId.isBlank() || videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return null
        val direct = offlineAudioFileFor(videoId)
        if (direct.isFile && direct.length() > 0L) return direct
        val effective = streamResolver.getEffectiveCacheKey(videoId)
        if (effective != videoId) {
            val mapped = offlineAudioFileFor(effective)
            if (mapped.isFile && mapped.length() > 0L) return mapped
        }
        return null
    }

    /**
     * Removes any committed offline audio file, staging temp files, and legacy [downloadCache]
     * spans associated with [videoId].
     */
    fun removeOfflineAudio(videoId: String) {
        if (videoId.isBlank() || videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return
        clearFailureReason(videoId)
        val effective = streamResolver.getEffectiveCacheKey(videoId)
        runCatching { offlineAudioFileFor(videoId).delete() }
        runCatching { stagingPartFileFor(videoId).delete() }
        runCatching { stagingMetaFileFor(videoId).delete() }
        if (effective != videoId) {
            runCatching { offlineAudioFileFor(effective).delete() }
            runCatching { stagingPartFileFor(effective).delete() }
            runCatching { stagingMetaFileFor(effective).delete() }
        }
        runCatching { downloadCache.removeResource(videoId) }
        if (effective != videoId) {
            runCatching { downloadCache.removeResource(effective) }
        }
    }

    /**
     * Applies a new user-selected Audio Cache size limit (`Long.MAX_VALUE` for Unlimited)
     * and immediately evicts least-recently-used spans if the cache currently exceeds the limit.
     */
    fun applyAudioCacheLimit(maxBytes: Long) {
        runCatching {
            streamCacheEvictor.updateMaxBytes(streamAudioCache, maxBytes)
        }
    }

    /**
     * Removes any redundant cached stream bytes for [videoId] (and its resolved ATV key)
     * from [streamAudioCache] once a song is permanently downloaded for offline storage.
     */
    fun evictFromStreamCache(videoId: String) {
        if (videoId.isBlank() || videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return
        runCatching {
            val effectiveKey = streamResolver.getEffectiveCacheKey(videoId)
            streamAudioCache.removeResource(videoId)
            if (effectiveKey != videoId) {
                streamAudioCache.removeResource(effectiveKey)
            }
            val rawKey = "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$videoId"
            streamAudioCache.removeResource(rawKey)
        }
    }

    /**
     * Clears ALL temporary streamed audio from [streamAudioCache] without touching permanent
     * offline downloads in [offlineAudioDir] or [downloadCache].
     */
    fun clearAudioCache() {
        runCatching {
            val keys = streamAudioCache.keys.toList()
            for (key in keys) {
                runCatching { streamAudioCache.removeResource(key) }
            }
        }
    }

    fun getOfflineDownloadsAudioSizeBytes(): Long {
        val fileBytes = runCatching {
            offlineAudioDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(OFFLINE_AUDIO_EXT) }
                ?.sumOf { it.length().coerceAtLeast(0L) }
                ?: 0L
        }.getOrDefault(0L)
        val cacheBytes = runCatching { downloadCache.cacheSpace.coerceAtLeast(0L) }.getOrDefault(0L)
        return (fileBytes + cacheBytes).coerceAtLeast(0L)
    }

    /**
     * Measures ONLY offline audio bytes belonging to [validKeys] across both [offlineAudioDir]
     * and legacy [downloadCache] spans.
     */
    fun getTrackedOfflineDownloadsSizeBytes(validKeys: Set<String>): Long {
        if (validKeys.isEmpty()) return 0L
        val safeValidKeys = validKeys.mapTo(HashSet(validKeys.size * 2)) { safeFileId(it) }
        val fileBytes = runCatching {
            offlineAudioDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(OFFLINE_AUDIO_EXT) }
                ?.sumOf { file ->
                    val id = file.name.removeSuffix(OFFLINE_AUDIO_EXT)
                    if (id in safeValidKeys) file.length().coerceAtLeast(0L) else 0L
                }
                ?: 0L
        }.getOrDefault(0L)

        val legacyCacheBytes = runCatching {
            var total = 0L
            for (key in downloadCache.keys.toList()) {
                if (key in validKeys) {
                    val spans = downloadCache.getCachedSpans(key)
                    for (span in spans) {
                        if (span.isCached) {
                            total += span.length.coerceAtLeast(0L)
                        }
                    }
                }
            }
            total.coerceAtLeast(0L)
        }.getOrDefault(0L)

        return (fileBytes + legacyCacheBytes).coerceAtLeast(0L)
    }

    /**
     * Safely deletes orphaned offline audio files, staging files, and legacy [downloadCache]
     * spans not present in [validKeys].
     */
    fun pruneOrphanedDownloadCacheEntries(validKeys: Set<String>): Int {
        val safeValidKeys = validKeys.mapTo(HashSet(validKeys.size * 2)) { safeFileId(it) }
        var removed = 0
        runCatching {
            for (key in downloadCache.keys.toList()) {
                if (key !in validKeys) {
                    runCatching {
                        downloadCache.removeResource(key)
                        removed++
                    }
                }
            }
        }
        runCatching {
            offlineAudioDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(OFFLINE_AUDIO_EXT)) {
                    val id = file.name.removeSuffix(OFFLINE_AUDIO_EXT)
                    if (id !in safeValidKeys && file.delete()) {
                        removed++
                    }
                }
            }
        }
        runCatching {
            downloadStagingDir.listFiles()?.forEach { file ->
                val id = file.name
                    .removeSuffix(STAGING_PART_EXT)
                    .removeSuffix(STAGING_META_EXT)
                if (id !in safeValidKeys) {
                    file.delete()
                }
            }
        }
        return removed
    }

    fun getAudioCacheSizeBytes(): Long {
        return runCatching { streamAudioCache.cacheSpace.coerceAtLeast(0L) }.getOrDefault(0L)
    }

    /**
     * Returns ONLY track `videoId`s that are **100% fully cached** in [streamAudioCache]
     * (`contentLength > 0 && streamAudioCache.isCached(key, 0, contentLength)`), strictly
     * excluding local files and any tracks already permanently downloaded.
     */
    fun getCachedStreamVideoIds(downloadedVideoIds: Set<String> = emptySet()): Set<String> {
        return runCatching {
            val permanentKeys = buildSet {
                addAll(downloadCache.keys)
                offlineAudioDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(OFFLINE_AUDIO_EXT) && file.length() > 0L) {
                        add(file.name.removeSuffix(OFFLINE_AUDIO_EXT))
                    }
                }
                for (id in downloadedVideoIds) {
                    add(id)
                    add(streamResolver.getEffectiveCacheKey(id))
                }
            }
            val keys = streamAudioCache.keys.toList()
            val matchedIds = mutableSetOf<String>()
            for (key in keys) {
                if (key.startsWith(Track.LOCAL_TRACK_PREFIX)) continue
                if (key in permanentKeys) continue

                val contentLength = ContentMetadata.getContentLength(streamAudioCache.getContentMetadata(key))
                if (contentLength <= 0L) continue
                if (!streamAudioCache.isCached(key, 0L, contentLength)) continue

                val matchingIds = streamResolver.getMatchingVideoIdsForCacheKey(key)
                if (matchingIds.any { it.startsWith(Track.LOCAL_TRACK_PREFIX) || it in permanentKeys }) {
                    continue
                }
                matchedIds.addAll(matchingIds)
            }
            matchedIds
        }.getOrDefault(emptySet())
    }

    private val cacheKeyFactory = CacheKeyFactory { dataSpec: DataSpec ->
        val rawKey = dataSpec.key
            ?: dataSpec.uri.lastPathSegment
            ?: dataSpec.uri.toString()
        if (dataSpec.uri.host == YTM_VIDEO_HOST || rawKey.startsWith(StreamResolver.RAW_VIDEO_CACHE_PREFIX)) {
            val cleanId = rawKey.removePrefix(StreamResolver.RAW_VIDEO_CACHE_PREFIX)
            "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$cleanId"
        } else {
            streamResolver.getEffectiveCacheKey(rawKey)
        }
    }

    private fun createResolvingDataSourceFactory(isDownload: Boolean): DataSource.Factory {
        val httpClient = if (isDownload) downloadOkHttpClient else streamingOkHttpClient
        val chunkedFactory = DataSource.Factory {
            ChunkedRangeDataSource(
                okHttpClient = httpClient,
                onReResolveStream = { videoId, allowAtvReplacement, failedHttpCode, failedItag ->
                    runBlocking {
                        if (failedHttpCode == 403 || failedHttpCode == 429) {
                            streamResolver.refreshVisitorData()
                            if (isOpusItag(failedItag)) {
                                streamResolver.markPreferM4aFallback(videoId)
                            }
                        }
                        streamResolver.rotateClientProfileForVideo(videoId)
                        streamResolver.resolveAudioStream(
                            videoId = videoId,
                            allowAtvReplacement = allowAtvReplacement,
                            isDownload = isDownload
                        ).getOrNull()
                    }
                }
            )
        }
        return ResolvingDataSource.Factory(
            chunkedFactory,
            object : ResolvingDataSource.Resolver {
                override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                    val isExplicitVideo = isExplicitVideoRequest(dataSpec)
                    val videoId = extractVideoId(dataSpec)
                        ?: throw IOException("Missing videoId in DataSpec: ${dataSpec.uri}")

                    if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) {
                        throw IOException("Local track $videoId must be played directly via MediaStore content URI")
                    }

                    val streamInfo = runBlocking {
                        streamResolver.resolveAudioStream(
                            videoId = videoId,
                            allowAtvReplacement = !isExplicitVideo,
                            isDownload = isDownload
                        ).getOrElse { error ->
                            throw IOException(
                                "Stream resolution failed for $videoId: ${error.message}",
                                error
                            )
                        }
                    }

                    onStreamAccessedCallback?.invoke()

                    val resolvedCacheKey = if (isExplicitVideo) {
                        "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$videoId"
                    } else {
                        streamInfo.videoId
                    }

                    val headers = buildMap {
                        put("User-Agent", streamInfo.userAgent)
                        put(HEADER_VIDEO_ID_HINT, videoId)
                        put(HEADER_ALLOW_ATV_HINT, (!isExplicitVideo).toString())
                        streamInfo.contentLength?.takeIf { it > 0L }?.let { len ->
                            put(HEADER_CONTENT_LENGTH_HINT, len.toString())
                        }
                    }

                    return dataSpec.buildUpon()
                        .setUri(Uri.parse(streamInfo.streamUrl))
                        .setKey(resolvedCacheKey)
                        .setHttpRequestHeaders(headers)
                        .build()
                }

                override fun resolveReportedUri(uri: Uri): Uri = uri
            }
        )
    }

    /**
     * Resolves `ytm://track/<videoId>` and `ytm://video/<videoId>` URIs for online streaming
     * using active network quality (Wi-Fi vs Mobile Data).
     */
    val resolvingUpstreamDataSourceFactory: DataSource.Factory by lazy {
        createResolvingDataSourceFactory(isDownload = false)
    }

    /**
     * Primary [DataSource.Factory] used by ExoPlayer:
     * 1. Checks atomically committed offline files in [offlineAudioDir] FIRST via direct
     *    read-only [FileDataSource] (zero `SimpleCache` span lock contention!).
     * 2. Falls back to legacy [downloadCache] in READ-ONLY mode for tracks downloaded on older versions.
     * 3. Falls back to [streamAudioCache] (read+write LRU cache) backed by
     *    [resolvingUpstreamDataSourceFactory] for non-downloaded remote tracks.
     */
    val mediaDataSourceFactory: DataSource.Factory by lazy {
        val streamCachingFactory = CacheDataSource.Factory()
            .setCache(streamAudioCache)
            .setCacheKeyFactory(cacheKeyFactory)
            .setUpstreamDataSourceFactory(resolvingUpstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val legacyDownloadCacheFactory = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setCacheKeyFactory(cacheKeyFactory)
            .setCacheWriteDataSinkFactory(null) // Read-only check against legacy permanent downloads
            .setUpstreamDataSourceFactory(streamCachingFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        DataSource.Factory {
            OfflineFileFirstDataSource(
                fallbackDataSource = legacyDownloadCacheFactory.createDataSource()
            )
        }
    }

    val downloadNotificationHelper: DownloadNotificationHelper by lazy {
        DownloadNotificationHelper(appContext, DOWNLOAD_NOTIFICATION_CHANNEL_ID)
    }

    private val downloaderFactory: DownloaderFactory by lazy {
        DownloaderFactory { request -> ResilientTrackDownloader(request) }
    }

    val downloadManager: DownloadManager by lazy {
        DownloadManager(
            appContext,
            DefaultDownloadIndex(databaseProvider),
            downloaderFactory
        ).apply {
            maxParallelDownloads = 3
            minRetryCount = 1
            requirements = Requirements(
                if (appPreferences.settings.value.downloadOverWifiOnly) {
                    Requirements.NETWORK_UNMETERED
                } else {
                    Requirements.NETWORK
                }
            )
        }
    }

    fun applyDownloadWifiOnly(wifiOnly: Boolean) {
        runCatching {
            downloadManager.requirements = Requirements(
                if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK
            )
        }
    }

    fun isOnUnmeteredNetwork(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }

    private fun isExplicitVideoRequest(dataSpec: DataSpec): Boolean {
        if (dataSpec.uri.scheme == YTM_URI_SCHEME && dataSpec.uri.host == YTM_VIDEO_HOST) {
            return true
        }
        return dataSpec.key?.startsWith(StreamResolver.RAW_VIDEO_CACHE_PREFIX) == true
    }

    private fun extractVideoId(dataSpec: DataSpec): String? {
        dataSpec.key
            ?.removePrefix(StreamResolver.RAW_VIDEO_CACHE_PREFIX)
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        if (dataSpec.uri.scheme == YTM_URI_SCHEME) {
            return dataSpec.uri.lastPathSegment
                ?.removePrefix(StreamResolver.RAW_VIDEO_CACHE_PREFIX)
                ?.takeIf { it.isNotBlank() }
        }
        return null
    }

    /**
     * Serves completed offline files from [offlineAudioDir] directly via [FileDataSource] before
     * delegating to legacy [downloadCache] / [streamAudioCache] / network.
     */
    private inner class OfflineFileFirstDataSource(
        private val fallbackDataSource: DataSource
    ) : DataSource {
        private val fileDataSource = FileDataSource()
        private var activeSource: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            fileDataSource.addTransferListener(transferListener)
            fallbackDataSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val isExplicitVideo = isExplicitVideoRequest(dataSpec)
            val videoId = if (!isExplicitVideo) extractVideoId(dataSpec) else null
            val offlineFile = videoId?.let(::getCompletedOfflineFile)
            return if (offlineFile != null) {
                val fileSpec = dataSpec.buildUpon()
                    .setUri(Uri.fromFile(offlineFile))
                    .build()
                activeSource = fileDataSource
                fileDataSource.open(fileSpec)
            } else {
                activeSource = fallbackDataSource
                fallbackDataSource.open(dataSpec)
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return activeSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = activeSource?.uri

        override fun getResponseHeaders(): Map<String, List<String>> {
            return activeSource?.responseHeaders ?: emptyMap()
        }

        override fun close() {
            try {
                activeSource?.close()
            } finally {
                activeSource = null
            }
        }
    }

    /**
     * Resilient chunked downloader plugged directly into Media3 [DownloadManager]:
     * - Resolves audio streams via the exact same [StreamResolver], client profiles, and `User-Agent`
     *   used by live audio playback.
     * - Downloads in bounded 512 KB byte-range chunks (`Range: bytes=start-end`, with automatic
     *   `&range=start-end` fallback for `googlevideo.com` URLs on HTTP 403/416).
     * - Writes to a staging temp file (`ytm_download_staging/<videoId>.part`) and atomically renames
     *   to `ytm_offline_audio/<videoId>.audio` only when 100% complete (never colliding with
     *   actively playing `SimpleCache` spans).
     * - Retries mid-download `IOException`, `SocketTimeoutException`, premature `EOF`, HTTP `403`,
     *   `416`, `429`, and `5xx` with exponential backoff—resuming from the last written byte offset
     *   and rotating InnerTube client profiles to re-resolve fresh URLs on `403` or repeated failure.
     */
    private inner class ResilientTrackDownloader(
        private val request: DownloadRequest
    ) : Downloader {

        private val canceled = AtomicBoolean(false)

        @Volatile
        private var activeCall: Call? = null

        override fun download(progressListener: Downloader.ProgressListener?) {
            val videoId = request.id
            if (videoId.isBlank() || videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) {
                throw DownloadFailureException(
                    shortReason = "Invalid track",
                    message = "Cannot download local or blank track id: $videoId"
                )
            }

            clearFailureReason(videoId)
            val finalFile = offlineAudioFileFor(videoId)
            if (finalFile.isFile && finalFile.length() > 0L) {
                val len = finalFile.length()
                progressListener?.onProgress(len, len, 100f)
                return
            }

            // Ensure directories exist cleanly (detect storage errors explicitly).
            try {
                if (!offlineAudioDir.exists() && !offlineAudioDir.mkdirs()) {
                    throw IOException("Failed to create offline audio directory")
                }
                if (!downloadStagingDir.exists() && !downloadStagingDir.mkdirs()) {
                    throw IOException("Failed to create download staging directory")
                }
            } catch (e: IOException) {
                val failure = DownloadFailureException(
                    shortReason = "Storage error",
                    message = "Storage error preparing download folders for $videoId: ${e.message}",
                    cause = e
                )
                logAndRecordFailure(videoId, failure)
                throw failure
            }

            val partFile = stagingPartFileFor(videoId)
            val metaFile = stagingMetaFileFor(videoId)

            var streamInfo = resolveStreamOrThrow(videoId, forceRotate = false, bytesDownloaded = partFile.length())
            var activeItag = extractItag(streamInfo.streamUrl)
            var activeMime = streamInfo.mimeType
            var totalLength = streamInfo.contentLength?.takeIf { it > 0L } ?: C.LENGTH_UNSET.toLong()
            // Prefer YouTube's native `&range=start-end` query param on googlevideo.com URLs
            // (avoids GVS HTTP 403 rejections that trigger on chunk 1/2 with `Range:` headers).
            var useQueryRangeParam = isGoogleVideoUrl(streamInfo.streamUrl)

            // Validate any existing .part staging file for safe resume vs format mismatch.
            val existingMeta = readStagingMeta(metaFile)
            var bytesWritten = if (partFile.isFile && partFile.length() > 0L) {
                val withinTotal = totalLength <= 0L || partFile.length() <= totalLength
                val compatible = withinTotal && isStagingMetaCompatible(
                    meta = existingMeta,
                    itag = activeItag,
                    mimeType = activeMime,
                    totalLength = totalLength
                )
                if (compatible) {
                    if (totalLength <= 0L && existingMeta != null && existingMeta.totalLength > 0L) {
                        totalLength = existingMeta.totalLength
                    }
                    partFile.length()
                } else {
                    partFile.delete()
                    metaFile.delete()
                    0L
                }
            } else {
                0L
            }

            writeStagingMeta(metaFile, StagingMeta(totalLength, activeItag, activeMime))
            reportProgress(progressListener, totalLength, bytesWritten)

            var consecutiveErrors = 0
            var totalRecoveries = 0
            val copyBuffer = ByteArray(DOWNLOAD_BUFFER_SIZE)

            try {
                while (true) {
                    checkCanceled()
                    if (totalLength > 0L && bytesWritten >= totalLength) {
                        break
                    }

                    // Proactively re-resolve if stream URL is near expiration mid-download.
                    if (streamInfo.isExpired()) {
                        val refreshed = resolveStreamOrThrow(videoId, forceRotate = false, bytesDownloaded = bytesWritten)
                        val refreshedItag = extractItag(refreshed.streamUrl)
                        val refreshedTotal = refreshed.contentLength?.takeIf { it > 0L } ?: C.LENGTH_UNSET.toLong()
                        if (!isFormatCompatible(activeItag, activeMime, totalLength, refreshedItag, refreshed.mimeType, refreshedTotal)) {
                            partFile.delete()
                            bytesWritten = 0L
                        }
                        streamInfo = refreshed
                        activeItag = refreshedItag
                        activeMime = refreshed.mimeType
                        if (refreshedTotal > 0L) totalLength = refreshedTotal
                        useQueryRangeParam = isGoogleVideoUrl(refreshed.streamUrl)
                        writeStagingMeta(metaFile, StagingMeta(totalLength, activeItag, activeMime))
                    }

                    val chunkStart = bytesWritten
                    var chunkEnd = chunkStart + RANGE_CHUNK_SIZE_BYTES - 1L
                    if (totalLength > 0L) {
                        chunkEnd = min(chunkEnd, totalLength - 1L)
                    }
                    if (chunkEnd < chunkStart) break

                    try {
                        val result = downloadSingleChunk(
                            streamInfo = streamInfo,
                            chunkStart = chunkStart,
                            chunkEnd = chunkEnd,
                            useQueryRangeParam = useQueryRangeParam,
                            partFile = partFile,
                            copyBuffer = copyBuffer,
                            currentTotalLength = totalLength,
                            onBytesWritten = { newTotalBytes, knownTotal ->
                                bytesWritten = newTotalBytes
                                if (knownTotal > 0L && totalLength <= 0L) {
                                    totalLength = knownTotal
                                    writeStagingMeta(metaFile, StagingMeta(totalLength, activeItag, activeMime))
                                }
                                reportProgress(progressListener, totalLength, bytesWritten)
                            }
                        )

                        if (result.totalLength > 0L && totalLength <= 0L) {
                            totalLength = result.totalLength
                            writeStagingMeta(metaFile, StagingMeta(totalLength, activeItag, activeMime))
                        }

                        // Reset consecutive counter whenever forward progress is made!
                        if (result.bytesReceived > 0L) {
                            consecutiveErrors = 0
                        }

                        if (result.reachedEndOfFile) {
                            break
                        }

                        // If a chunk ended prematurely before chunkEnd and before totalLength,
                        // treat as premature EOF and loop with retry/resume instead of silently
                        // truncating the track.
                        val expectedChunkBytes = (chunkEnd - chunkStart + 1L)
                        if (result.bytesReceived < expectedChunkBytes) {
                            if (totalLength > 0L && bytesWritten >= totalLength) {
                                break
                            }
                            if (result.bytesReceived == 0L) {
                                throw DownloadFailureException(
                                    shortReason = "Connection reset",
                                    bytesDownloaded = bytesWritten,
                                    message = "Premature EOF at offset $bytesWritten (0 bytes received for range $chunkStart-$chunkEnd)"
                                )
                            }
                            // Partial chunk received (e.g. connection closed mid-chunk): we already
                            // saved the bytes written so far; continue from new `bytesWritten`!
                            Log.w(
                                TAG,
                                "Partial chunk for $videoId (${result.bytesReceived}/$expectedChunkBytes bytes at offset $bytesWritten); resuming"
                            )
                        }
                    } catch (ie: InterruptedException) {
                        throw ie
                    } catch (ioe: IOException) {
                        checkCanceled()

                        // Storage write errors are non-retryable network faults: surface immediately.
                        if (isStorageException(ioe)) {
                            val storageFail = DownloadFailureException(
                                shortReason = "Storage error",
                                bytesDownloaded = bytesWritten,
                                message = "Storage error at $bytesWritten bytes for $videoId: ${ioe.message}",
                                cause = ioe
                            )
                            logAndRecordFailure(videoId, storageFail)
                            throw storageFail
                        }

                        consecutiveErrors++
                        totalRecoveries++
                        val httpCode = (ioe as? DownloadFailureException)?.httpCode
                        val reason = classifyFailureReason(ioe)
                        Log.w(
                            TAG,
                            "Chunk failure #$consecutiveErrors (total=$totalRecoveries) for $videoId at $bytesWritten/$totalLength bytes " +
                                "(reason=$reason, http=$httpCode, useQueryRange=$useQueryRangeParam): ${ioe.message}"
                        )

                        if (consecutiveErrors > MAX_CHUNK_RETRIES || totalRecoveries > MAX_TOTAL_RECOVERIES) {
                            val finalFail = if (ioe is DownloadFailureException) {
                                DownloadFailureException(
                                    shortReason = ioe.shortReason,
                                    httpCode = ioe.httpCode,
                                    bytesDownloaded = bytesWritten,
                                    message = "Download failed for $videoId after $bytesWritten/$totalLength bytes: ${ioe.message}",
                                    cause = ioe
                                )
                            } else {
                                DownloadFailureException(
                                    shortReason = reason,
                                    httpCode = httpCode,
                                    bytesDownloaded = bytesWritten,
                                    message = "Download failed for $videoId after $bytesWritten/$totalLength bytes (${ioe::class.java.simpleName}): ${ioe.message}",
                                    cause = ioe
                                )
                            }
                            logAndRecordFailure(videoId, finalFail)
                            throw finalFail
                        }

                        // Step 1 on googlevideo HTTP 403/416: toggle between `&range=` query param and `Range:` header once
                        val canToggleRangeMode = isGoogleVideoUrl(streamInfo.streamUrl) &&
                            (httpCode == 403 || httpCode == 416) &&
                            consecutiveErrors == 1

                        if (canToggleRangeMode) {
                            useQueryRangeParam = !useQueryRangeParam
                            sleepBackoff(RETRY_BACKOFF_MS[0])
                            continue
                        }

                        // Backoff before retrying/re-resolving.
                        val backoffMs = RETRY_BACKOFF_MS[(consecutiveErrors - 1).coerceIn(0, RETRY_BACKOFF_MS.lastIndex)]
                        sleepBackoff(backoffMs)

                        // Re-resolve a fresh URL (rotating client profile, refreshing visitorData, and
                        // falling back from Opus itag 251 -> AAC M4A itag 140 on HTTP 403).
                        val shouldRotateUrl = httpCode == 403 ||
                            httpCode == 410 ||
                            httpCode == 416 ||
                            httpCode == 429 ||
                            consecutiveErrors >= 2

                        if (shouldRotateUrl) {
                            if (httpCode == 403 || httpCode == 429) {
                                runBlocking { streamResolver.refreshVisitorData() }
                                if (isOpusItag(activeItag)) {
                                    streamResolver.markPreferM4aFallback(videoId)
                                }
                            }
                            val fresh = resolveStreamOrThrow(
                                videoId = videoId,
                                forceRotate = true,
                                bytesDownloaded = bytesWritten
                            )
                            val freshItag = extractItag(fresh.streamUrl)
                            val freshTotal = fresh.contentLength?.takeIf { it > 0L } ?: C.LENGTH_UNSET.toLong()
                            val formatMatches = isFormatCompatible(
                                oldItag = activeItag,
                                oldMime = activeMime,
                                oldTotal = totalLength,
                                newItag = freshItag,
                                newMime = fresh.mimeType,
                                newTotal = freshTotal
                            )
                            if (!formatMatches && bytesWritten > 0L) {
                                Log.i(
                                    TAG,
                                    "Rotated stream format changed for $videoId ($activeItag/$totalLength -> $freshItag/$freshTotal); restarting cleanly from 0"
                                )
                                partFile.delete()
                                bytesWritten = 0L
                            }
                            streamInfo = fresh
                            activeItag = freshItag
                            activeMime = fresh.mimeType
                            totalLength = if (freshTotal > 0L) freshTotal else totalLength
                            useQueryRangeParam = isGoogleVideoUrl(fresh.streamUrl)
                            writeStagingMeta(metaFile, StagingMeta(totalLength, activeItag, activeMime))
                            reportProgress(progressListener, totalLength, bytesWritten)
                        }
                    }
                }

                // Final integrity verification before atomic commit.
                val finalSize = partFile.length()
                if (finalSize <= 0L || (totalLength > 0L && finalSize < totalLength)) {
                    val incompleteFail = DownloadFailureException(
                        shortReason = "Incomplete download",
                        bytesDownloaded = finalSize,
                        message = "Download incomplete for $videoId: got $finalSize of $totalLength bytes"
                    )
                    logAndRecordFailure(videoId, incompleteFail)
                    throw incompleteFail
                }

                commitAtomically(partFile = partFile, finalFile = finalFile, videoId = videoId, bytesWritten = finalSize)
                metaFile.delete()
                streamResolver.resetClientProfileOffset(videoId)
                clearFailureReason(videoId)
                reportProgress(progressListener, finalSize, finalSize)
            } finally {
                activeCall = null
            }
        }

        private fun downloadSingleChunk(
            streamInfo: StreamInfo,
            chunkStart: Long,
            chunkEnd: Long,
            useQueryRangeParam: Boolean,
            partFile: File,
            copyBuffer: ByteArray,
            currentTotalLength: Long,
            onBytesWritten: (newBytesWritten: Long, knownTotalLength: Long) -> Unit
        ): ChunkResult {
            checkCanceled()

            val reqBuilder = Request.Builder()
                .get()
                .header("User-Agent", streamInfo.userAgent)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")

            if (useQueryRangeParam && isGoogleVideoUrl(streamInfo.streamUrl)) {
                val rangedUrl = appendOrReplaceQueryParam(
                    streamInfo.streamUrl,
                    "range",
                    "$chunkStart-$chunkEnd"
                )
                reqBuilder.url(rangedUrl)
            } else {
                reqBuilder
                    .url(streamInfo.streamUrl)
                    .header("Range", "bytes=$chunkStart-$chunkEnd")
            }

            val call = downloadOkHttpClient.newCall(reqBuilder.build())
            activeCall = call

            val response = try {
                call.execute()
            } catch (ioe: IOException) {
                if (canceled.get()) throw InterruptedException("Download canceled")
                throw ioe
            }

            response.use { resp ->
                val code = resp.code
                if (code == 416) {
                    val contentRangeTotal = parseTotalLengthFromContentRange(resp.header("Content-Range"))
                    if (contentRangeTotal != null && contentRangeTotal > 0L && chunkStart >= contentRangeTotal) {
                        return ChunkResult(
                            bytesReceived = 0L,
                            totalLength = contentRangeTotal,
                            reachedEndOfFile = true
                        )
                    }
                    throw DownloadFailureException(
                        shortReason = "HTTP 416",
                        httpCode = 416,
                        bytesDownloaded = chunkStart,
                        message = "HTTP 416 Range Not Satisfiable for $chunkStart-$chunkEnd (Content-Range=${resp.header("Content-Range")})"
                    )
                }

                if (code !in 200..299) {
                    throw DownloadFailureException(
                        shortReason = "HTTP $code",
                        httpCode = code,
                        bytesDownloaded = chunkStart,
                        message = "HTTP $code while downloading range $chunkStart-$chunkEnd"
                    )
                }

                val body = resp.body ?: throw DownloadFailureException(
                    shortReason = "Empty response",
                    httpCode = code,
                    bytesDownloaded = chunkStart,
                    message = "Empty HTTP body (HTTP $code) for range $chunkStart-$chunkEnd"
                )

                var resolvedTotal = currentTotalLength
                var writeOffset = chunkStart
                var singleFullStream = false

                if (code == 206) {
                    val parsedTotal = parseTotalLengthFromContentRange(resp.header("Content-Range"))
                    if (parsedTotal != null && parsedTotal > 0L) {
                        resolvedTotal = parsedTotal
                    }
                } else if (useQueryRangeParam) {
                    // `googlevideo.com` `&range=start-end` responds 200 OK with just the requested slice.
                    val sliceLen = body.contentLength()
                    if (sliceLen == 0L) {
                        return ChunkResult(0L, resolvedTotal, reachedEndOfFile = true)
                    }
                } else {
                    // Server ignored `Range:` header and returned the full file from byte 0.
                    singleFullStream = true
                    val fullLen = body.contentLength()
                    if (fullLen > 0L) {
                        resolvedTotal = fullLen
                    }
                    writeOffset = 0L
                }

                var chunkBytes = 0L
                var currentFilePos = writeOffset
                var lastReportedPos = writeOffset

                try {
                    RandomAccessFile(partFile, "rw").use { raf ->
                        if (singleFullStream && writeOffset == 0L && raf.length() > 0L) {
                            raf.setLength(0L)
                        }
                        raf.seek(writeOffset)

                        val input = body.byteStream()
                        while (true) {
                            checkCanceled()
                            val n = try {
                                input.read(copyBuffer)
                            } catch (ioe: IOException) {
                                if (canceled.get()) throw InterruptedException("Download canceled")
                                // Flush whatever we already wrote so resume starts right here!
                                if (currentFilePos > lastReportedPos) {
                                    onBytesWritten(currentFilePos, resolvedTotal)
                                }
                                throw ioe
                            }
                            if (n == -1) break
                            if (n > 0) {
                                raf.write(copyBuffer, 0, n)
                                chunkBytes += n
                                currentFilePos += n
                                if (currentFilePos - lastReportedPos >= PROGRESS_REPORT_STEP_BYTES) {
                                    lastReportedPos = currentFilePos
                                    onBytesWritten(currentFilePos, resolvedTotal)
                                }
                            }
                        }
                    }
                } catch (ie: InterruptedException) {
                    throw ie
                }

                if (currentFilePos > lastReportedPos || chunkBytes > 0L) {
                    onBytesWritten(currentFilePos, resolvedTotal)
                }

                val eof = when {
                    singleFullStream -> resolvedTotal <= 0L || currentFilePos >= resolvedTotal
                    resolvedTotal > 0L && currentFilePos >= resolvedTotal -> true
                    useQueryRangeParam && chunkBytes < (chunkEnd - chunkStart + 1L) && resolvedTotal <= 0L -> true
                    else -> false
                }
                return ChunkResult(
                    bytesReceived = chunkBytes,
                    totalLength = resolvedTotal,
                    reachedEndOfFile = eof
                )
            }
        }

        private fun resolveStreamOrThrow(
            videoId: String,
            forceRotate: Boolean,
            bytesDownloaded: Long
        ): StreamInfo {
            checkCanceled()
            if (forceRotate) {
                streamResolver.rotateClientProfileForVideo(videoId)
            }
            val result = runBlocking {
                streamResolver.resolveAudioStream(
                    videoId = videoId,
                    allowAtvReplacement = true,
                    isDownload = true
                )
            }
            return result.getOrElse { err ->
                val reason = classifyFailureReason(err)
                val fail = DownloadFailureException(
                    shortReason = if (reason == "Download error") "Stream unavailable" else reason,
                    bytesDownloaded = bytesDownloaded,
                    message = "Stream resolution failed for $videoId: ${err.message}",
                    cause = err
                )
                logAndRecordFailure(videoId, fail)
                throw fail
            }
        }

        private fun commitAtomically(
            partFile: File,
            finalFile: File,
            videoId: String,
            bytesWritten: Long
        ) {
            try {
                // Flush OS page cache to storage before atomic rename.
                RandomAccessFile(partFile, "rw").use { it.fd.sync() }
                if (finalFile.exists()) {
                    finalFile.delete()
                }
                if (!partFile.renameTo(finalFile)) {
                    // Fallback copy + delete if rename across paths fails on OEM storage layer.
                    partFile.inputStream().use { input ->
                        finalFile.outputStream().use { output ->
                            input.copyTo(output, DOWNLOAD_BUFFER_SIZE)
                            output.fd.sync()
                        }
                    }
                    partFile.delete()
                }
            } catch (e: IOException) {
                val storageFail = DownloadFailureException(
                    shortReason = "Storage error",
                    bytesDownloaded = bytesWritten,
                    message = "Failed committing offline file for $videoId: ${e.message}",
                    cause = e
                )
                logAndRecordFailure(videoId, storageFail)
                throw storageFail
            }
        }

        private fun reportProgress(
            listener: Downloader.ProgressListener?,
            totalLength: Long,
            bytesDownloaded: Long
        ) {
            if (listener == null) return
            val percent = if (totalLength > 0L) {
                ((bytesDownloaded.toDouble() / totalLength.toDouble()) * 100.0)
                    .toFloat()
                    .coerceIn(0f, 100f)
            } else {
                C.PERCENTAGE_UNSET.toFloat()
            }
            listener.onProgress(totalLength, bytesDownloaded, percent)
        }

        private fun checkCanceled() {
            if (canceled.get() || Thread.currentThread().isInterrupted) {
                throw InterruptedException("Download canceled for ${request.id}")
            }
        }

        private fun sleepBackoff(delayMs: Long) {
            checkCanceled()
            Thread.sleep(delayMs)
            checkCanceled()
        }

        private fun logAndRecordFailure(videoId: String, failure: DownloadFailureException) {
            recordFailureReason(videoId, failure.shortReason)
            Log.e(
                TAG,
                "Download FAILED [videoId=$videoId, reason=${failure.shortReason}, http=${failure.httpCode}, " +
                    "bytes=${failure.bytesDownloaded}, cause=${failure.cause?.javaClass?.simpleName}]: ${failure.message}",
                failure
            )
        }

        override fun cancel() {
            canceled.set(true)
            runCatching { activeCall?.cancel() }
        }

        override fun remove() {
            cancel()
            removeOfflineAudio(request.id)
        }
    }

    private data class ChunkResult(
        val bytesReceived: Long,
        val totalLength: Long,
        val reachedEndOfFile: Boolean
    )

    private data class StagingMeta(
        val totalLength: Long,
        val itag: String?,
        val mimeType: String
    )

    private fun readStagingMeta(metaFile: File): StagingMeta? {
        if (!metaFile.isFile) return null
        return runCatching {
            val lines = metaFile.readLines(Charsets.UTF_8)
            val total = lines.getOrNull(0)?.toLongOrNull() ?: C.LENGTH_UNSET.toLong()
            val itag = lines.getOrNull(1)?.takeIf { it.isNotBlank() }
            val mime = lines.getOrNull(2).orEmpty()
            StagingMeta(totalLength = total, itag = itag, mimeType = mime)
        }.getOrNull()
    }

    private fun writeStagingMeta(metaFile: File, meta: StagingMeta) {
        runCatching {
            metaFile.writeText(
                "${meta.totalLength}\n${meta.itag.orEmpty()}\n${meta.mimeType}",
                Charsets.UTF_8
            )
        }
    }

    private fun isStagingMetaCompatible(
        meta: StagingMeta?,
        itag: String?,
        mimeType: String,
        totalLength: Long
    ): Boolean {
        if (meta == null) return false
        return isFormatCompatible(
            oldItag = meta.itag,
            oldMime = meta.mimeType,
            oldTotal = meta.totalLength,
            newItag = itag,
            newMime = mimeType,
            newTotal = totalLength
        )
    }

    private fun isFormatCompatible(
        oldItag: String?,
        oldMime: String,
        oldTotal: Long,
        newItag: String?,
        newMime: String,
        newTotal: Long
    ): Boolean {
        if (oldTotal > 0L && newTotal > 0L && oldTotal != newTotal) return false
        if (!oldItag.isNullOrBlank() && !newItag.isNullOrBlank() && oldItag != newItag) return false
        if (oldMime.isNotBlank() && newMime.isNotBlank() && oldMime != newMime) return false
        return true
    }

    /**
     * Thread-safe LRU [CacheEvictor] whose byte ceiling can be updated dynamically at runtime
     * from Settings (256 MB, 512 MB, 1 GB, 2 GB, or Unlimited).
     */
    private class DynamicLruCacheEvictor(
        @Volatile private var maxBytes: Long
    ) : CacheEvictor {
        private val lock = Any()
        private val leastRecentlyUsed = TreeSet<CacheSpan> { lhs, rhs ->
            val cmp = lhs.lastTouchTimestamp.compareTo(rhs.lastTouchTimestamp)
            if (cmp != 0) cmp else lhs.compareTo(rhs)
        }
        private var currentSize: Long = 0L

        override fun requiresCacheSpanTouches(): Boolean = true

        override fun onCacheInitialized() = Unit

        override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
            val required = if (length == C.LENGTH_UNSET.toLong()) 0L else length.coerceAtLeast(0L)
            evictCache(cache, required)
        }

        override fun onSpanAdded(cache: Cache, span: CacheSpan) {
            synchronized(lock) {
                leastRecentlyUsed.add(span)
                currentSize += span.length
            }
            evictCache(cache, 0L)
        }

        override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
            synchronized(lock) {
                leastRecentlyUsed.remove(span)
                currentSize = (currentSize - span.length).coerceAtLeast(0L)
            }
        }

        override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
            synchronized(lock) {
                leastRecentlyUsed.remove(oldSpan)
                currentSize = (currentSize - oldSpan.length).coerceAtLeast(0L)
                leastRecentlyUsed.add(newSpan)
                currentSize += newSpan.length
            }
            evictCache(cache, 0L)
        }

        fun updateMaxBytes(cache: Cache, newMaxBytes: Long) {
            maxBytes = newMaxBytes
            evictCache(cache, 0L)
        }

        private fun evictCache(cache: Cache, requiredSpace: Long) {
            val limit = maxBytes
            if (limit == Long.MAX_VALUE) return
            while (true) {
                val oldest: CacheSpan = synchronized(lock) {
                    if (currentSize + requiredSpace <= limit || leastRecentlyUsed.isEmpty()) {
                        return
                    }
                    leastRecentlyUsed.first()
                }
                cache.removeSpan(oldest)
            }
        }
    }

    /**
     * Streams HTTP audio in sequential 512 KB `Range: bytes=start-end` chunks via [OkHttpClient]
     * so YouTube's `googlevideo.com` CDN serves at full line speed instead of throttling unbroken
     * GET requests to ~35–40 KB/s, with mid-stream chunk retries and fresh URL re-resolution on 403.
     */
    private class ChunkedRangeDataSource(
        private val okHttpClient: OkHttpClient,
        private val onReResolveStream: ((videoId: String, allowAtvReplacement: Boolean, failedHttpCode: Int?, failedItag: String?) -> StreamInfo?)? = null
    ) : BaseDataSource(/* isNetwork = */ true) {

        private var currentDataSpec: DataSpec? = null
        private var opened = false
        private var requestUrl: String = ""
        private var videoIdHint: String? = null
        private var allowAtvHint: Boolean = true
        private var wireHeaders: Map<String, String> = emptyMap()
        private var totalContentLength: Long = C.LENGTH_UNSET.toLong()
        private var currentPosition: Long = 0L
        private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
        private var currentResponse: Response? = null
        private var currentInputStream: InputStream? = null
        private var currentChunkRemaining: Long = 0L
        private var serverSupportsRange: Boolean = true
        private var useQueryRangeParam: Boolean = false
        private var activeItag: String? = null

        override fun open(dataSpec: DataSpec): Long {
            transferInitializing(dataSpec)
            currentDataSpec = dataSpec
            requestUrl = dataSpec.uri.toString()
            activeItag = extractItag(requestUrl)
            // Prefer YouTube's native `&range=` query param on googlevideo.com URLs to avoid chunk-1/2 403s
            useQueryRangeParam = isGoogleVideoUrl(requestUrl)

            val hintedLength = dataSpec.httpRequestHeaders[HEADER_CONTENT_LENGTH_HINT]?.toLongOrNull()
                ?.takeIf { it > 0L }
            videoIdHint = dataSpec.httpRequestHeaders[HEADER_VIDEO_ID_HINT]?.takeIf { it.isNotBlank() }
            allowAtvHint = dataSpec.httpRequestHeaders[HEADER_ALLOW_ATV_HINT]?.toBooleanStrictOrNull() ?: true

            wireHeaders = dataSpec.httpRequestHeaders
                .filterKeys { key ->
                    !key.equals(HEADER_CONTENT_LENGTH_HINT, ignoreCase = true) &&
                        !key.equals(HEADER_VIDEO_ID_HINT, ignoreCase = true) &&
                        !key.equals(HEADER_ALLOW_ATV_HINT, ignoreCase = true) &&
                        !key.equals("Range", ignoreCase = true) &&
                        !key.equals("Accept-Encoding", ignoreCase = true)
                }

            totalContentLength = hintedLength ?: C.LENGTH_UNSET.toLong()
            currentPosition = dataSpec.position.coerceAtLeast(0L)
            bytesRemaining = dataSpec.length
            serverSupportsRange = true

            if (totalContentLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalContentLength) {
                bytesRemaining = 0L
                opened = true
                transferStarted(dataSpec)
                return 0L
            }

            if (!openNextChunk(maxRetries = 3)) {
                bytesRemaining = 0L
                opened = true
                transferStarted(dataSpec)
                return 0L
            }

            val resolvedRemaining = when {
                dataSpec.length != C.LENGTH_UNSET.toLong() -> {
                    if (totalContentLength != C.LENGTH_UNSET.toLong()) {
                        min(dataSpec.length, (totalContentLength - currentPosition).coerceAtLeast(0L))
                    } else {
                        dataSpec.length
                    }
                }
                totalContentLength != C.LENGTH_UNSET.toLong() -> {
                    (totalContentLength - currentPosition).coerceAtLeast(0L)
                }
                else -> C.LENGTH_UNSET.toLong()
            }
            bytesRemaining = resolvedRemaining
            opened = true
            transferStarted(dataSpec)
            return resolvedRemaining
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

            while (true) {
                if (currentInputStream == null || (serverSupportsRange && currentChunkRemaining == 0L)) {
                    closeCurrentChunk()
                    if (!serverSupportsRange) return C.RESULT_END_OF_INPUT
                    if (totalContentLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalContentLength) {
                        return C.RESULT_END_OF_INPUT
                    }
                    if (!openNextChunk(maxRetries = 3)) {
                        return C.RESULT_END_OF_INPUT
                    }
                }

                var maxToRead = length.toLong()
                if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                    maxToRead = min(maxToRead, bytesRemaining)
                }
                if (serverSupportsRange && currentChunkRemaining > 0L) {
                    maxToRead = min(maxToRead, currentChunkRemaining)
                }
                val readSize = maxToRead.toInt()
                if (readSize <= 0) return C.RESULT_END_OF_INPUT

                val bytesRead = try {
                    currentInputStream!!.read(buffer, offset, readSize)
                } catch (ioe: IOException) {
                    if (serverSupportsRange) {
                        closeCurrentChunk()
                        if (openNextChunk(maxRetries = 3)) {
                            currentInputStream!!.read(buffer, offset, readSize)
                        } else {
                            throw ioe
                        }
                    } else {
                        throw ioe
                    }
                }

                if (bytesRead == -1) {
                    closeCurrentChunk()
                    if (!serverSupportsRange) return C.RESULT_END_OF_INPUT
                    if (totalContentLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalContentLength) {
                        return C.RESULT_END_OF_INPUT
                    }
                    continue
                }

                currentPosition += bytesRead
                if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                    bytesRemaining = (bytesRemaining - bytesRead).coerceAtLeast(0L)
                }
                if (currentChunkRemaining > 0L) {
                    currentChunkRemaining = (currentChunkRemaining - bytesRead).coerceAtLeast(0L)
                }
                bytesTransferred(bytesRead)
                return bytesRead
            }
        }

        private fun openNextChunk(maxRetries: Int): Boolean {
            if (totalContentLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalContentLength) {
                return false
            }

            var lastError: IOException? = null
            val totalAttempts = maxRetries.coerceAtLeast(1) + 1

            for (attempt in 0 until totalAttempts) {
                try {
                    var endByte = currentPosition + RANGE_CHUNK_SIZE_BYTES - 1L
                    if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                        endByte = min(endByte, currentPosition + bytesRemaining - 1L)
                    }
                    if (totalContentLength != C.LENGTH_UNSET.toLong()) {
                        endByte = min(endByte, totalContentLength - 1L)
                    }
                    if (endByte < currentPosition) return false

                    val reqBuilder = Request.Builder()
                        .get()
                        .header("Accept", "*/*")
                        .header("Accept-Encoding", "identity")
                    wireHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

                    if (useQueryRangeParam && isGoogleVideoUrl(requestUrl)) {
                        reqBuilder.url(
                            appendOrReplaceQueryParam(requestUrl, "range", "$currentPosition-$endByte")
                        )
                    } else {
                        reqBuilder
                            .url(requestUrl)
                            .header("Range", "bytes=$currentPosition-$endByte")
                    }

                    val response = okHttpClient.newCall(reqBuilder.build()).execute()
                    val code = response.code
                    if (code == 416) {
                        response.close()
                        return false
                    }
                    if (code !in 200..299) {
                        response.close()
                        if ((code == 403 || code == 416) && attempt == 0 && isGoogleVideoUrl(requestUrl)) {
                            useQueryRangeParam = !useQueryRangeParam
                            continue
                        }
                        if ((code == 403 || code == 410 || code >= 500) && attempt < totalAttempts - 1) {
                            val swapped = tryReResolveStreamIfCompatible(failedHttpCode = code)
                            // If a 403 forced a format change (e.g. Opus 251 -> M4A 140) mid-stream,
                            // surface immediately so PlaybackService seamlessly seeks & resumes on M4A.
                            if (!swapped && code == 403 && currentPosition > 0L) {
                                throw DownloadFailureException(
                                    shortReason = "HTTP 403",
                                    httpCode = 403,
                                    bytesDownloaded = currentPosition,
                                    message = "HTTP 403 mid-stream format switch required at $currentPosition"
                                )
                            }
                            Thread.sleep(RETRY_BACKOFF_MS[attempt.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)])
                            continue
                        }
                        throw DownloadFailureException(
                            shortReason = "HTTP $code",
                            httpCode = code,
                            bytesDownloaded = currentPosition,
                            message = "HTTP $code while fetching range $currentPosition-$endByte"
                        )
                    }

                    val body = response.body ?: run {
                        response.close()
                        throw IOException("Empty HTTP body for range $currentPosition-$endByte")
                    }

                    if (code == 206) {
                        serverSupportsRange = true
                        val parsedTotal = parseTotalLengthFromContentRange(response.header("Content-Range"))
                        if (parsedTotal != null && parsedTotal > 0L) {
                            totalContentLength = parsedTotal
                        }
                        val chunkLen = body.contentLength().takeIf { it > 0L }
                            ?: (endByte - currentPosition + 1L)
                        currentResponse = response
                        currentInputStream = body.byteStream()
                        currentChunkRemaining = chunkLen
                        return true
                    } else if (useQueryRangeParam) {
                        serverSupportsRange = true
                        val chunkLen = body.contentLength().takeIf { it > 0L }
                            ?: (endByte - currentPosition + 1L)
                        currentResponse = response
                        currentInputStream = body.byteStream()
                        currentChunkRemaining = chunkLen
                        return true
                    } else {
                        // Server ignored Range header and sent full 200 OK stream
                        serverSupportsRange = false
                        val fullLen = body.contentLength().takeIf { it > 0L }
                        if (fullLen != null) {
                            totalContentLength = fullLen
                        }
                        val stream = body.byteStream()
                        if (currentPosition > 0L) {
                            skipFully(stream, currentPosition)
                        }
                        currentResponse = response
                        currentInputStream = stream
                        currentChunkRemaining = if (fullLen != null) {
                            (fullLen - currentPosition).coerceAtLeast(0L)
                        } else {
                            C.LENGTH_UNSET.toLong()
                        }
                        return true
                    }
                } catch (ioe: IOException) {
                    lastError = ioe
                    if (attempt < totalAttempts - 1) {
                        if (attempt >= 1) {
                            tryReResolveStreamIfCompatible(failedHttpCode = (ioe as? DownloadFailureException)?.httpCode)
                        }
                        runCatching {
                            Thread.sleep(RETRY_BACKOFF_MS[attempt.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)])
                        }
                    }
                }
            }
            throw lastError ?: IOException("Failed to open HTTP range chunk at $currentPosition")
        }

        private fun tryReResolveStreamIfCompatible(failedHttpCode: Int? = null): Boolean {
            val vid = videoIdHint ?: return false
            val resolver = onReResolveStream ?: return false
            val fresh = runCatching { resolver(vid, allowAtvHint, failedHttpCode, activeItag) }.getOrNull() ?: return false
            val freshItag = extractItag(fresh.streamUrl)
            val freshLen = fresh.contentLength?.takeIf { it > 0L }
            val sameFormat = (activeItag.isNullOrBlank() || freshItag.isNullOrBlank() || activeItag == freshItag) &&
                (totalContentLength <= 0L || freshLen == null || freshLen == totalContentLength)
            if (currentPosition == 0L || sameFormat) {
                requestUrl = fresh.streamUrl
                activeItag = freshItag
                useQueryRangeParam = isGoogleVideoUrl(fresh.streamUrl)
                wireHeaders = wireHeaders.toMutableMap().apply {
                    put("User-Agent", fresh.userAgent)
                }
                if (freshLen != null) {
                    totalContentLength = freshLen
                }
                return true
            }
            return false
        }

        private fun skipFully(stream: InputStream, bytesToSkip: Long) {
            var remaining = bytesToSkip
            val scratch = ByteArray(8192)
            while (remaining > 0L) {
                val read = stream.read(scratch, 0, min(scratch.size.toLong(), remaining).toInt())
                if (read == -1) break
                remaining -= read
            }
        }

        private fun closeCurrentChunk() {
            runCatching { currentInputStream?.close() }
            runCatching { currentResponse?.close() }
            currentInputStream = null
            currentResponse = null
            currentChunkRemaining = 0L
        }

        override fun getUri(): Uri? = currentDataSpec?.uri

        override fun close() {
            closeCurrentChunk()
            currentDataSpec = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    companion object {
        private const val TAG = "TrebleWaveDownload"

        const val YTM_URI_SCHEME = "ytm"
        const val YTM_TRACK_HOST = "track"
        const val YTM_VIDEO_HOST = "video"
        const val DOWNLOAD_NOTIFICATION_CHANNEL_ID = "ytm_download_channel"

        private const val OFFLINE_AUDIO_DIR_NAME = "ytm_offline_audio"
        private const val DOWNLOAD_STAGING_DIR_NAME = "ytm_download_staging"
        private const val OFFLINE_AUDIO_EXT = ".audio"
        private const val STAGING_PART_EXT = ".part"
        private const val STAGING_META_EXT = ".meta"

        private const val HEADER_CONTENT_LENGTH_HINT = "X-TrebleWave-Content-Length"
        private const val HEADER_VIDEO_ID_HINT = "X-TrebleWave-Video-Id"
        private const val HEADER_ALLOW_ATV_HINT = "X-TrebleWave-Allow-Atv"

        private const val RANGE_CHUNK_SIZE_BYTES = 512L * 1024L // 512 KB chunks bypass googlevideo throttling
        private const val DOWNLOAD_BUFFER_SIZE = 32 * 1024
        private const val PROGRESS_REPORT_STEP_BYTES = 32L * 1024L
        private const val MAX_CHUNK_RETRIES = 6
        private const val MAX_TOTAL_RECOVERIES = 12
        private val RETRY_BACKOFF_MS = longArrayOf(400L, 900L, 1_600L, 2_500L, 3_500L, 4_500L)

        private val SAFE_FILE_ID_REGEX = Regex("""[^A-Za-z0-9._-]""")
        private val HTTP_CODE_REGEX = Regex("""\bHTTP\s+(\d{3})\b""", RegexOption.IGNORE_CASE)

        fun buildTrackUri(videoId: String): Uri =
            Uri.parse("$YTM_URI_SCHEME://$YTM_TRACK_HOST/$videoId")

        fun buildVideoUri(videoId: String): Uri =
            Uri.parse("$YTM_URI_SCHEME://$YTM_VIDEO_HOST/$videoId")

        fun parseTotalLengthFromContentRange(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx >= header.lastIndex) return null
            val totalStr = header.substring(slashIdx + 1).trim()
            if (totalStr == "*") return null
            return totalStr.toLongOrNull()
        }

        fun extractItag(url: String): String? {
            return runCatching {
                url.toHttpUrlOrNull()?.queryParameter("itag")
                    ?: Uri.parse(url).getQueryParameter("itag")
            }.getOrNull()
        }

        fun isOpusItag(itag: String?): Boolean {
            return itag == "251" || itag == "250" || itag == "249"
        }

        fun isGoogleVideoUrl(url: String): Boolean {
            return url.contains("googlevideo.com", ignoreCase = true)
        }

        fun appendOrReplaceQueryParam(url: String, name: String, value: String): String {
            val parsed = url.toHttpUrlOrNull()
            if (parsed != null) {
                return parsed.newBuilder()
                    .setQueryParameter(name, value)
                    .build()
                    .toString()
            }
            val sep = if (url.contains('?')) '&' else '?'
            return "$url$sep$name=$value"
        }

        fun isStorageException(throwable: Throwable?): Boolean {
            var cur = throwable
            while (cur != null) {
                if (cur is FileNotFoundException) return true
                val msg = cur.message.orEmpty()
                if (msg.contains("ENOSPC", ignoreCase = true) ||
                    msg.contains("No space left", ignoreCase = true) ||
                    msg.contains("Read-only file system", ignoreCase = true) ||
                    msg.contains("Permission denied", ignoreCase = true) ||
                    msg.contains("EACCES", ignoreCase = true) ||
                    msg.contains("EROFS", ignoreCase = true)
                ) {
                    return true
                }
                cur = cur.cause
            }
            return false
        }

        /**
         * Maps a download [Throwable] chain into a concise actionable diagnostic label
         * (e.g., `HTTP 403`, `Timeout`, `Connection reset`, `Storage error`, `No internet`).
         */
        fun classifyFailureReason(throwable: Throwable?): String {
            if (throwable == null) return "Unknown error"
            var cur: Throwable? = throwable
            while (cur != null) {
                if (cur is DownloadFailureException && cur.shortReason.isNotBlank()) {
                    return cur.shortReason
                }
                cur = cur.cause
            }

            if (isStorageException(throwable)) return "Storage error"

            cur = throwable
            while (cur != null) {
                when (cur) {
                    is SocketTimeoutException, is InterruptedIOException -> return "Timeout"
                    is UnknownHostException -> return "No internet"
                    is ConnectException -> return "Connection failed"
                    is SSLException -> return "TLS error"
                    is EOFException, is SocketException, is ProtocolException -> return "Connection reset"
                }
                val msg = cur.message.orEmpty()
                val httpMatch = HTTP_CODE_REGEX.find(msg)
                if (httpMatch != null) {
                    return "HTTP ${httpMatch.groupValues[1]}"
                }
                if (msg.contains("Playability", ignoreCase = true) ||
                    msg.contains("Unable to resolve audio stream", ignoreCase = true)
                ) {
                    return "Stream unavailable"
                }
                cur = cur.cause
            }

            return throwable.javaClass.simpleName.ifBlank { "Download error" }
        }
    }
}
