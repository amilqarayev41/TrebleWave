package com.amil.treblewave.media

import android.content.Context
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
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executors
import kotlin.math.min

@OptIn(UnstableApi::class)
class DownloadUtil(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val streamResolver: StreamResolver
) {
    private val appContext = context.applicationContext

    @Volatile
    var onStreamAccessedCallback: (() -> Unit)? = null

    val databaseProvider: DatabaseProvider by lazy {
        StandaloneDatabaseProvider(appContext)
    }

    /**
     * Persistent cache for downloaded and streamed audio tracks, keyed by `videoId`.
     * Uses [NoOpCacheEvictor] so offline downloads and cached streams persist across app restarts.
     */
    val downloadCache: SimpleCache by lazy {
        val cacheDir = File(appContext.filesDir, "ytm_audio_cache")
        SimpleCache(cacheDir, NoOpCacheEvictor(), databaseProvider)
    }

    /**
     * Returns all track `videoId`s (including original OMV IDs mapped to ATV cache keys)
     * that currently have at least [MIN_CACHED_STREAM_BYTES] stored in [downloadCache].
     */
    fun getCachedStreamVideoIds(): Set<String> {
        return runCatching {
            val keys = downloadCache.keys.toList()
            val matchedIds = mutableSetOf<String>()
            for (key in keys) {
                val cachedBytes = downloadCache.getCachedBytes(key, 0L, C.LENGTH_UNSET.toLong())
                if (cachedBytes >= MIN_CACHED_STREAM_BYTES) {
                    matchedIds.addAll(streamResolver.getMatchingVideoIdsForCacheKey(key))
                }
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

    /**
     * Resolves `ytm://track/<videoId>` and `ytm://video/<videoId>` URIs into real adaptive audio
     * stream URLs right before network opens.
     */
    val resolvingUpstreamDataSourceFactory: DataSource.Factory by lazy {
        ResolvingDataSource.Factory(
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
                            allowAtvReplacement = !isExplicitVideo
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
     * Primary [DataSource.Factory] used by ExoPlayer.
     * Checks [downloadCache] by `videoId` first (allowing 100% offline playback of cached tracks)
     * and falls back to [resolvingUpstreamDataSourceFactory] when streaming online.
     */
    val mediaDataSourceFactory: DataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(downloadCache)
            .setCacheKeyFactory(cacheKeyFactory)
            .setUpstreamDataSourceFactory(resolvingUpstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    val downloadNotificationHelper: DownloadNotificationHelper by lazy {
        DownloadNotificationHelper(appContext, DOWNLOAD_NOTIFICATION_CHANNEL_ID)
    }

    val downloadManager: DownloadManager by lazy {
        DownloadManager(
            appContext,
            databaseProvider,
            downloadCache,
            resolvingUpstreamDataSourceFactory,
            Executors.newFixedThreadPool(3)
        ).apply {
            maxParallelDownloads = 3
        }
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
                    var endByte = currentPosition + RANGE_CHUNK_SIZE_BYTES - 1L
                    if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                        endByte = min(endByte, currentPosition + bytesRemaining - 1L)
                    }
                    if (totalContentLength != C.LENGTH_UNSET.toLong()) {
                        endByte = min(endByte, totalContentLength - 1L)
                    }
                    if (endByte < currentPosition) return false

                    val reqBuilder = Request.Builder()
                        .url(requestUrl)
                        .get()
                        .header("Range", "bytes=$currentPosition-$endByte")
                    wireHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

                    val response = okHttpClient.newCall(reqBuilder.build()).execute()
                    val code = response.code
                    if (code == 416) {
                        response.close()
                        return false
                    }
                    if (code !in 200..299) {
                        response.close()
                        throw IOException("HTTP $code while fetching range $currentPosition-$endByte")
                    }

                    val body = response.body ?: run {
                        response.close()
                        throw IOException("Empty HTTP body for range $currentPosition-$endByte")
                    }

                    if (code == 206) {
                        serverSupportsRange = true
                        val contentRange = response.header("Content-Range")
                        val parsedTotal = parseTotalLengthFromContentRange(contentRange)
                        if (parsedTotal != null && parsedTotal > 0L) {
                            totalContentLength = parsedTotal
                        }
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
