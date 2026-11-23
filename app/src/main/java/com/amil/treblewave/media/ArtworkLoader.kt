package com.amil.treblewave.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.amil.treblewave.domain.util.ThumbnailUtils
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class ArtworkLoader(
    context: Context,
    private val okHttpClient: OkHttpClient
) : BitmapLoader {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Cap concurrent image downloads so Home/Search/Playlist bursts never trigger CDN 429s or socket drops
    private val networkSemaphore = Semaphore(permits = 8)

    /**
     * Permanent cover storage for offline-downloaded tracks (`filesDir/ytm_artwork_cache/<videoId>.jpg`).
     */
    private val offlineArtworkDir: File by lazy {
        File(appContext.filesDir, "ytm_artwork_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * Persistent disk cache for all browsed/streamed thumbnails (songs, albums, artists, playlists).
     */
    private val diskCacheDir: File by lazy {
        File(appContext.cacheDir, "treblewave_image_disk_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    private val memoryCacheBytes: Int = run {
        val maxHeap = Runtime.getRuntime().maxMemory().takeIf { it > 0L } ?: (256L * 1024L * 1024L)
        maxOf(64 * 1024 * 1024, (maxHeap / 5L).toInt())
    }

    // In-memory LRU cache for decoded Bitmaps
    private val memoryCache = object : LruCache<String, Bitmap>(memoryCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount
        }
    }

    // Deduplicates concurrent network fetches for the same image URL
    private val inFlightFetches = ConcurrentHashMap<String, Deferred<ByteArray?>>()
    private val inFlightLock = Any()

    fun getLocalArtworkFile(videoId: String): File {
        return File(offlineArtworkDir, "$videoId.jpg")
    }

    fun hasLocalArtwork(videoId: String): Boolean {
        val file = getLocalArtworkFile(videoId)
        return file.exists() && file.length() > 0L
    }

    private fun getDiskCacheFileForUrl(url: String): File {
        val hash = sha256Hex(url)
        return File(diskCacheDir, "$hash.jpg")
    }

    /**
     * Returns a local `file://` URI if offline artwork is saved for [videoId],
     * otherwise returns the upscaled 1080x1080 remote HTTPS URI.
     */
    fun getEffectiveArtworkUri(videoId: String, remoteUrl: String?): Uri? {
        if (hasLocalArtwork(videoId)) {
            return Uri.fromFile(getLocalArtworkFile(videoId))
        }
        return ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)?.let(Uri::parse)
            ?: ThumbnailUtils.normalizeUrl(remoteUrl)?.let(Uri::parse)
    }

    /**
     * Returns true if the in-memory [LruCache] already holds a bitmap decoded at the exact [size]
     * (or at full `1080` resolution).
     */
    fun hasExactMemoryCached(videoId: String?, remoteUrl: String?, size: Int = 1080): Boolean {
        buildCacheKey(videoId, remoteUrl, size)?.let { key ->
            if (memoryCache.get(key) != null) return true
        }
        if (size < 1080) {
            buildCacheKey(videoId, remoteUrl, 1080)?.let { fullKey ->
                if (memoryCache.get(fullKey) != null) return true
            }
        }
        return false
    }

    /**
     * Synchronously checks the in-memory [LruCache] for an already-decoded [Bitmap].
     * Checks the requested [size], full `1080` size, and `512` list-thumbnail size so detail headers
     * and players can render an already-loaded cover immediately on initial composition.
     */
    fun getMemoryCached(videoId: String?, remoteUrl: String?, size: Int = 1080): Bitmap? {
        buildCacheKey(videoId, remoteUrl, size)?.let { key ->
            memoryCache.get(key)?.let { return it }
        }
        if (size != 1080) {
            buildCacheKey(videoId, remoteUrl, 1080)?.let { fullKey ->
                memoryCache.get(fullKey)?.let { return it }
            }
        }
        if (size != 512) {
            buildCacheKey(videoId, remoteUrl, 512)?.let { previewKey ->
                memoryCache.get(previewKey)?.let { return it }
            }
        }
        if (!videoId.isNullOrBlank()) {
            memoryCache.get("local:$videoId")?.let { return it }
        }
        return null
    }

    /**
     * Loads a [Bitmap] for in-app Compose views or notifications:
     * 1. Checks in-memory [LruCache] at the exact requested [size] (or 1080).
     * 2. Checks permanent offline artwork file (`filesDir/ytm_artwork_cache/<videoId>.jpg`).
     * 3. Checks persistent disk cache (`cacheDir/treblewave_image_disk_cache/<sha256>.jpg`).
     * 4. Fetches from network (throttled & deduplicated, falling back cleanly from upscaled URL
     *    to the unmodified raw URL, 544px URL, and `i.ytimg.com` track cover), validates decoding,
     *    persists to disk cache, and caches in memory.
     */
    suspend fun loadBitmapForTrack(
        videoId: String?,
        remoteUrl: String?,
        size: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        buildCacheKey(videoId, remoteUrl, size)?.let { key ->
            memoryCache.get(key)?.let { return@withContext it }
        }
        if (size < 1080) {
            buildCacheKey(videoId, remoteUrl, 1080)?.let { fullKey ->
                memoryCache.get(fullKey)?.let { return@withContext it }
            }
        }

        val cacheKey = buildCacheKey(videoId, remoteUrl, size) ?: return@withContext null

        // 1. Check permanent offline file for downloaded tracks
        if (!videoId.isNullOrBlank() && hasLocalArtwork(videoId)) {
            val localFile = getLocalArtworkFile(videoId)
            val localBitmap = decodeSampledFile(localFile, size)
            if (localBitmap != null) {
                memoryCache.put(cacheKey, localBitmap)
                memoryCache.put("local:$videoId", localBitmap)
                return@withContext localBitmap
            }
        }

        val candidateUrls = ThumbnailUtils.buildCandidateUrls(
            rawUrl = remoteUrl,
            videoId = videoId,
            requestedSize = size
        )
        if (candidateUrls.isEmpty()) return@withContext null

        val canonicalDiskKeyUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
            ?: candidateUrls.first()
        val diskFilePrimary = getDiskCacheFileForUrl(canonicalDiskKeyUrl)

        // 2. Check persistent disk cache across primary & candidate URLs
        val existingDiskFile = (listOf(canonicalDiskKeyUrl) + candidateUrls)
            .distinct()
            .map(::getDiskCacheFileForUrl)
            .firstOrNull { it.exists() && it.length() > 0L }

        if (existingDiskFile != null) {
            val diskBitmap = decodeSampledFile(existingDiskFile, size)
            if (diskBitmap != null) {
                memoryCache.put(cacheKey, diskBitmap)
                return@withContext diskBitmap
            } else {
                // Corrupted disk file; delete so it can be re-fetched cleanly
                runCatching { existingDiskFile.delete() }
            }
        }

        // 3. Fetch from network across candidate fallback URLs, verifying each response decodes cleanly
        val (bytes, decoded) = fetchAndDecodeWithFallback(
            candidateUrls = candidateUrls,
            targetSizePx = size
        ) ?: return@withContext null

        persistToDiskCache(diskFilePrimary, bytes)
        memoryCache.put(cacheKey, decoded)
        decoded
    }

    /**
     * Downloads and saves the 1080x1080 cover image locally alongside a downloaded track
     * so offline playback shows full-resolution artwork in-app and in the system notification.
     */
    suspend fun downloadAndSaveOfflineArtwork(videoId: String, remoteUrl: String?): File? =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext null
            val targetFile = getLocalArtworkFile(videoId)
            if (targetFile.exists() && targetFile.length() > 0L) {
                return@withContext targetFile
            }

            val candidateUrls = ThumbnailUtils.buildCandidateUrls(
                rawUrl = remoteUrl,
                videoId = videoId,
                requestedSize = 1080
            )
            if (candidateUrls.isEmpty()) return@withContext null

            val diskCachedFile = getDiskCacheFileForUrl(candidateUrls.first())
            val pair: Pair<ByteArray, Bitmap>? = if (diskCachedFile.exists() && diskCachedFile.length() > 0L) {
                val diskBytes = runCatching { diskCachedFile.readBytes() }.getOrNull()
                val diskBmp = diskBytes?.let { decodeSampledBytes(it, 1080) }
                if (diskBytes != null && diskBmp != null) {
                    diskBytes to diskBmp
                } else {
                    fetchAndDecodeWithFallback(candidateUrls, 1080)
                }
            } else {
                fetchAndDecodeWithFallback(candidateUrls, 1080)
            }
            val (bytes, bitmap) = pair ?: return@withContext null

            runCatching {
                val tempFile = File(offlineArtworkDir, "$videoId.jpg.tmp")
                tempFile.writeBytes(bytes)
                tempFile.renameTo(targetFile)
                persistToDiskCache(diskCachedFile, bytes)
                buildCacheKey(videoId, remoteUrl, 1080)?.let { key ->
                    memoryCache.put(key, bitmap)
                }
                memoryCache.put("local:$videoId", bitmap)
                targetFile
            }.getOrNull()
        }

    fun removeOfflineArtwork(videoId: String) {
        runCatching {
            val file = getLocalArtworkFile(videoId)
            if (file.exists()) file.delete()
        }
    }

    fun clearAllOfflineArtwork() {
        runCatching {
            offlineArtworkDir.listFiles()?.forEach { it.delete() }
        }
    }

    // --- Media3 BitmapLoader implementation for MediaSession & System Notification ---

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/")
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        return scope.future {
            decodeSampledBytes(data, 1080)
                ?: throw IOException("Failed to decode artwork byte array")
        }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        return scope.future {
            if (uri.scheme == "file") {
                val path = uri.path ?: throw IOException("Missing file path in URI: $uri")
                val file = File(path)
                val videoId = file.nameWithoutExtension
                val key = "local:$videoId"
                memoryCache.get(key)?.let { return@future it }

                val decoded = decodeSampledFile(file, 1080)
                    ?: throw IOException("Failed to decode offline artwork file: $path")
                memoryCache.put(key, decoded)
                return@future decoded
            }

            val rawUrl = uri.toString()
            val candidateUrls = ThumbnailUtils.buildCandidateUrls(
                rawUrl = rawUrl,
                videoId = null,
                requestedSize = 1080
            )
            val primaryUrl = candidateUrls.firstOrNull() ?: rawUrl
            val cacheKey = buildCacheKey(null, rawUrl, 1080) ?: primaryUrl
            memoryCache.get(cacheKey)?.let { return@future it }

            val diskFile = getDiskCacheFileForUrl(primaryUrl)
            if (diskFile.exists() && diskFile.length() > 0L) {
                decodeSampledFile(diskFile, 1080)?.let { diskBmp ->
                    memoryCache.put(cacheKey, diskBmp)
                    return@future diskBmp
                }
            }

            val (bytes, decoded) = fetchAndDecodeWithFallback(candidateUrls, 1080)
                ?: throw IOException("Failed to load notification artwork: $primaryUrl")
            persistToDiskCache(diskFile, bytes)
            memoryCache.put(cacheKey, decoded)
            decoded
        }
    }

    private suspend fun fetchAndDecodeWithFallback(
        candidateUrls: List<String>,
        targetSizePx: Int
    ): Pair<ByteArray, Bitmap>? {
        val uniqueCandidates = candidateUrls.distinct()
        for (attempt in 0..1) {
            for (url in uniqueCandidates) {
                val bytes = fetchImageBytesDeduplicated(url)
                if (bytes != null && bytes.isNotEmpty()) {
                    val decoded = decodeSampledBytes(bytes, targetSizePx)
                    if (decoded != null) {
                        return bytes to decoded
                    }
                }
            }
            if (attempt == 0) {
                delay(350L)
            }
        }
        return null
    }

    private suspend fun fetchImageBytesDeduplicated(url: String): ByteArray? {
        val deferred = synchronized(inFlightLock) {
            inFlightFetches[url] ?: scope.async {
                try {
                    networkSemaphore.withPermit {
                        fetchImageBytes(url)
                    }
                } finally {
                    synchronized(inFlightLock) {
                        inFlightFetches.remove(url)
                    }
                }
            }.also { created ->
                inFlightFetches[url] = created
            }
        }
        return try {
            deferred.await()
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private fun fetchImageBytes(url: String): ByteArray? {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .get()
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    private fun persistToDiskCache(targetFile: File, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        runCatching {
            if (!targetFile.exists() || targetFile.length() == 0L) {
                val tmp = File(diskCacheDir, "${targetFile.name}.${System.nanoTime()}.tmp")
                tmp.writeBytes(bytes)
                tmp.renameTo(targetFile)
            }
        }
    }

    private fun decodeSampledFile(file: File, targetSizePx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetSizePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, options)?.let(::trimLetterboxBarsIfNeeded)
        }.getOrNull()
    }

    private fun decodeSampledBytes(bytes: ByteArray, targetSizePx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetSizePx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let(::trimLetterboxBarsIfNeeded)
        }.getOrNull()
    }

    /**
     * Crops top and bottom black letterbox bars from 4:3 YouTube video thumbnails (`hqdefault.jpg`)
     * to a clean 16:9 frame so both 1:1 center-cropped song cards and 16:9 video cards render
     * edge-to-edge without black bars.
     */
    private fun trimLetterboxBarsIfNeeded(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 120 || h < 90 || w <= h) return bitmap
        val ratio = w.toFloat() / h.toFloat()
        if (ratio !in 1.28f..1.40f) return bitmap

        val targetHeight = (w * 9) / 16
        val barHeight = (h - targetHeight) / 2
        if (barHeight <= 4) return bitmap

        fun isDarkSample(x: Int, y: Int): Boolean {
            val pixel = bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            return r < 22 && g < 22 && b < 22
        }

        val sampleXs = listOf(w / 5, (w * 2) / 5, w / 2, (w * 3) / 5, (w * 4) / 5)
        val topY = (barHeight / 2).coerceAtLeast(2)
        val bottomY = (h - 1 - barHeight / 2).coerceAtMost(h - 3)
        val hasDarkBars = sampleXs.all { x -> isDarkSample(x, topY) && isDarkSample(x, bottomY) }
        if (!hasDarkBars) return bitmap

        return runCatching {
            Bitmap.createBitmap(bitmap, 0, barHeight, w, targetHeight)
        }.getOrDefault(bitmap)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        if (reqSize <= 0 || width <= 0 || height <= 0) return 1
        var inSampleSize = 1
        val maxDim = maxOf(width, height)
        if (maxDim > reqSize) {
            val halfDim = maxDim / 2
            while ((halfDim / inSampleSize) >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun buildCacheKey(videoId: String?, remoteUrl: String?, size: Int): String? {
        val canonicalBase = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
            ?: ThumbnailUtils.normalizeUrl(remoteUrl)
        return when {
            !canonicalBase.isNullOrBlank() -> "$canonicalBase@$size"
            !videoId.isNullOrBlank() -> "local:$videoId@$size"
            else -> null
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
