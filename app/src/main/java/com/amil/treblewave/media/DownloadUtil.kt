package com.amil.treblewave.media

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.scheduler.Requirements
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.TreeSet
import java.util.concurrent.Executors
import kotlin.math.min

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

    val databaseProvider: DatabaseProvider by lazy {
        StandaloneDatabaseProvider(appContext)
    }

    /**
     * Permanent cache EXCLUSIVELY for explicit Offline Downloads managed by [DownloadManager].
     * Uses [NoOpCacheEvictor] so offline downloads are never evicted and are untouched by Clear Audio Cache.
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
     * from [streamAudioCache] when a song is explicitly downloaded for offline storage.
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
     * offline downloads in [downloadCache].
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
        return runCatching { downloadCache.cacheSpace.coerceAtLeast(0L) }.getOrDefault(0L)
    }

    /**
     * Measures ONLY cached audio bytes in [downloadCache] belonging to [validKeys] (actual tracked
     * offline downloads from Room / DownloadManager), preventing legacy or orphaned spans in
     * `ytm_audio_cache` from inflating Offline Downloads storage.
     */
    fun getTrackedOfflineDownloadsSizeBytes(validKeys: Set<String>): Long {
        if (validKeys.isEmpty()) return 0L
        return runCatching {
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
    }

    /**
     * Safely deletes any orphaned/unreferenced audio spans inside [downloadCache] whose cache keys
     * are not tracked in [validKeys] (e.g. legacy streamed audio spans left behind from older versions
     * or partially removed downloads).
     */
    fun pruneOrphanedDownloadCacheEntries(validKeys: Set<String>): Int {
        return runCatching {
            var removed = 0
            for (key in downloadCache.keys.toList()) {
                if (key !in validKeys) {
                    runCatching {
                        downloadCache.removeResource(key)
                        removed++
                    }
                }
            }
            removed
        }.getOrDefault(0)
    }

    fun getAudioCacheSizeBytes(): Long {
        return runCatching { streamAudioCache.cacheSpace.coerceAtLeast(0L) }.getOrDefault(0L)
    }

    /**
     * Returns ONLY track `videoId`s that are **100% fully cached** in [streamAudioCache]
     * (`contentLength > 0 && streamAudioCache.isCached(key, 0, contentLength)`), strictly
     * excluding local files and any tracks already permanently downloaded in [downloadCache].
     */
    fun getCachedStreamVideoIds(downloadedVideoIds: Set<String> = emptySet()): Set<String> {
        return runCatching {
            val permanentKeys = buildSet {
                addAll(downloadCache.keys)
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

    /**
     * Chunked HTTP `Range` DataSource factory (512 KB sequential `Range: bytes=start-end` requests)
     * that bypasses YouTube's single-GET `googlevideo.com` throttle (~35 KB/s -> ~7+ MB/s) while
     * reporting exact total content length so download progress updates smoothly to 100%.
     */
    private val chunkedHttpDataSourceFactory: DataSource.Factory by lazy {
        DataSource.Factory { ChunkedRangeDataSource(okHttpClient) }
    }

    private fun createResolvingDataSourceFactory(isDownload: Boolean): DataSource.Factory {
        return ResolvingDataSource.Factory(
            chunkedHttpDataSourceFactory,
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
                        streamInfo.extraHeaders.forEach { (k, v) ->
                            if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                        }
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

                override fun resolveReportedUri(uri: Uri): Uri {
                    // Do not report transient googlevideo redirect URIs back to CacheDataSource
                    return uri
                }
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
     * Direct HTTP DataSource for external DASH (`.mpd`) and HLS (`.m3u8`) add-on streams
     * (e.g., Tidal Hi-Res FLAC) that bypass single-file `SimpleCache`.
     */
    private val directAddonHttpDataSourceFactory: DataSource.Factory by lazy {
        androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("TrebleWave/1.2.0")
    }

    /**
     * Resolves `ytm://track/<videoId>` URIs for offline downloads using configured Download Audio Quality.
     */
    private val downloadResolvingDataSourceFactory: DataSource.Factory by lazy {
        createResolvingDataSourceFactory(isDownload = true)
    }

    /**
     * Primary [DataSource.Factory] used by ExoPlayer:
     * 1. Routes direct `http://` / `https://` URIs (e.g., DASH/HLS add-on manifests & segments)
     *    directly to [directAddonHttpDataSourceFactory].
     * 2. For `ytm://` URIs, checks permanent [downloadCache] first in READ-ONLY mode, then falls
     *    back to [streamAudioCache] backed by [resolvingUpstreamDataSourceFactory].
     * (Local `content://` / `file://` files are handled by `DefaultDataSource` before reaching this factory.)
     */
    val mediaDataSourceFactory: DataSource.Factory by lazy {
        val streamCachingFactory = CacheDataSource.Factory()
            .setCache(streamAudioCache)
            .setCacheKeyFactory(cacheKeyFactory)
            .setUpstreamDataSourceFactory(resolvingUpstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val cachedYtmFactory = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setCacheKeyFactory(cacheKeyFactory)
            .setCacheWriteDataSinkFactory(null) // Read-only check against permanent downloads!
            .setUpstreamDataSourceFactory(streamCachingFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        DataSource.Factory {
            SchemeRoutingDataSource(
                ytmDataSource = cachedYtmFactory.createDataSource(),
                directHttpDataSource = directAddonHttpDataSourceFactory.createDataSource()
            )
        }
    }

    val downloadNotificationHelper: DownloadNotificationHelper by lazy {
        DownloadNotificationHelper(appContext, DOWNLOAD_NOTIFICATION_CHANNEL_ID)
    }

    val downloadManager: DownloadManager by lazy {
        DownloadManager(
            appContext,
            databaseProvider,
            downloadCache,
            downloadResolvingDataSourceFactory,
            Executors.newFixedThreadPool(3)
        ).apply {
            maxParallelDownloads = 3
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
     * GET requests to ~35–40 KB/s.
     */
    private class ChunkedRangeDataSource(
        private val okHttpClient: OkHttpClient
    ) : BaseDataSource(/* isNetwork = */ true) {

        private var currentDataSpec: DataSpec? = null
        private var opened = false
        private var requestUrl: String = ""
        private var wireHeaders: Map<String, String> = emptyMap()
        private var totalContentLength: Long = C.LENGTH_UNSET.toLong()
        private var currentPosition: Long = 0L
        private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
        private var currentResponse: Response? = null
        private var currentInputStream: InputStream? = null
        private var currentChunkRemaining: Long = 0L
        private var serverSupportsRange: Boolean = true

        override fun open(dataSpec: DataSpec): Long {
            transferInitializing(dataSpec)
            currentDataSpec = dataSpec
            requestUrl = dataSpec.uri.toString()

            val hintedLength = dataSpec.httpRequestHeaders[HEADER_CONTENT_LENGTH_HINT]?.toLongOrNull()
                ?.takeIf { it > 0L }
            wireHeaders = dataSpec.httpRequestHeaders
                .filterKeys { !it.equals(HEADER_CONTENT_LENGTH_HINT, ignoreCase = true) && !it.equals("Range", ignoreCase = true) }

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

            if (!openNextChunk(retryOnFailure = true)) {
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
                    if (!openNextChunk(retryOnFailure = true)) {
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
                        // Retry the current chunk once from currentPosition on transient connection reset
                        closeCurrentChunk()
                        if (openNextChunk(retryOnFailure = false)) {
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

        private fun openNextChunk(retryOnFailure: Boolean): Boolean {
            if (totalContentLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalContentLength) {
                return false
            }

            var lastError: IOException? = null
            val maxAttempts = if (retryOnFailure) 2 else 1

            for (attempt in 0 until maxAttempts) {
                try {
                    val isGoogleVideo = requestUrl.contains("googlevideo.com", ignoreCase = true)
                    val reqBuilder = Request.Builder()
                        .url(requestUrl)
                        .get()
                    var endByte = -1L
                    if (isGoogleVideo) {
                        endByte = currentPosition + RANGE_CHUNK_SIZE_BYTES - 1L
                        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                            endByte = min(endByte, currentPosition + bytesRemaining - 1L)
                        }
                        if (totalContentLength != C.LENGTH_UNSET.toLong()) {
                            endByte = min(endByte, totalContentLength - 1L)
                        }
                        if (endByte < currentPosition) return false
                        reqBuilder.header("Range", "bytes=$currentPosition-$endByte")
                    } else if (currentPosition > 0L || bytesRemaining != C.LENGTH_UNSET.toLong()) {
                        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                            endByte = currentPosition + bytesRemaining - 1L
                            reqBuilder.header("Range", "bytes=$currentPosition-$endByte")
                        } else {
                            reqBuilder.header("Range", "bytes=$currentPosition-")
                        }
                    }
                    wireHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

                    val response = okHttpClient.newCall(reqBuilder.build()).execute()
                    val code = response.code
                    if (code == 416) {
                        response.close()
                        return false
                    }
                    if (code !in 200..299) {
                        response.close()
                        throw IOException("HTTP $code while fetching stream at $currentPosition")
                    }

                    val body = response.body ?: run {
                        response.close()
                        throw IOException("Empty HTTP body at $currentPosition")
                    }

                    if (code == 206) {
                        serverSupportsRange = isGoogleVideo
                        val contentRange = response.header("Content-Range")
                        val parsedTotal = parseTotalLengthFromContentRange(contentRange)
                        if (parsedTotal != null && parsedTotal > 0L) {
                            totalContentLength = parsedTotal
                        }
                        val chunkLen = body.contentLength().takeIf { it > 0L }
                            ?: if (endByte >= currentPosition) (endByte - currentPosition + 1L) else C.LENGTH_UNSET.toLong()
                        currentResponse = response
                        currentInputStream = body.byteStream()
                        currentChunkRemaining = chunkLen
                        return true
                    } else {
                        // Server sent full 200 OK stream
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
                }
            }
            throw lastError ?: IOException("Failed to open HTTP range chunk at $currentPosition")
        }

        private fun parseTotalLengthFromContentRange(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx >= header.lastIndex) return null
            val totalStr = header.substring(slashIdx + 1).trim()
            if (totalStr == "*") return null
            return totalStr.toLongOrNull()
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

    /**
     * Routes `ytm://` URIs through TrebleWave's cached resolving pipeline and `http(s)://`
     * URIs (used for DASH/HLS add-on manifests & segments) straight to OkHttpDataSource.
     */
    private class SchemeRoutingDataSource(
        private val ytmDataSource: DataSource,
        private val directHttpDataSource: DataSource
    ) : DataSource {
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            ytmDataSource.addTransferListener(transferListener)
            directHttpDataSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase()
            val delegate = if (scheme == "http" || scheme == "https") {
                directHttpDataSource
            } else {
                ytmDataSource
            }
            active = delegate
            return delegate.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = active?.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            active?.responseHeaders ?: emptyMap()

        override fun close() {
            try {
                active?.close()
            } finally {
                active = null
            }
        }
    }

    companion object {
        const val YTM_URI_SCHEME = "ytm"
        const val YTM_TRACK_HOST = "track"
        const val YTM_VIDEO_HOST = "video"
        const val DOWNLOAD_NOTIFICATION_CHANNEL_ID = "ytm_download_channel"
        private const val HEADER_CONTENT_LENGTH_HINT = "X-TrebleWave-Content-Length"
        private const val RANGE_CHUNK_SIZE_BYTES = 512L * 1024L // 512 KB chunks bypass googlevideo throttling
        private const val MIN_CACHED_STREAM_BYTES = 32 * 1024L // 32 KB minimum to count as cached audio

        fun buildTrackUri(videoId: String): Uri =
            Uri.parse("$YTM_URI_SCHEME://$YTM_TRACK_HOST/$videoId")

        fun buildVideoUri(videoId: String): Uri =
            Uri.parse("$YTM_URI_SCHEME://$YTM_VIDEO_HOST/$videoId")
    }
}
