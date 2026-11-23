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
import kotlinx.coroutines.guava.future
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
     * 4. Fetches from network (deduplicated across concurrent callers, with fallback to raw URL
     *    and transient retry), saves to disk cache, decodes, and caches in memory.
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

        val rawNormalizedUrl = ThumbnailUtils.normalizeUrl(remoteUrl)
        val canonical1080Url = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
        val fetchUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = size)
            ?: canonical1080Url
            ?: rawNormalizedUrl
            ?: return@withContext null

        // 2. Check persistent disk cache across candidate URLs
        val candidateUrls = listOfNotNull(canonical1080Url, fetchUrl, rawNormalizedUrl).distinct()
        val diskFilePrimary = getDiskCacheFileForUrl(canonical1080Url ?: fetchUrl)

        val existingDiskFile = candidateUrls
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

        // 3. Fetch from network with in-flight deduplication, fallback to raw URL, and persist to disk
        val bytes = fetchImageBytesWithFallback(
            primaryUrl = fetchUrl,
            fallbackUrls = listOfNotNull(canonical1080Url, rawNormalizedUrl)
        ) ?: return@withContext null

        val decoded = decodeSampledBytes(bytes, size) ?: return@withContext null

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

            val rawNormalizedUrl = ThumbnailUtils.normalizeUrl(remoteUrl)
            val highResUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
                ?: rawNormalizedUrl
                ?: return@withContext null

            val diskCachedFile = getDiskCacheFileForUrl(highResUrl)
            val bytes = if (diskCachedFile.exists() && diskCachedFile.length() > 0L) {
                runCatching { diskCachedFile.readBytes() }.getOrNull()
            } else {
                fetchImageBytesWithFallback(
                    primaryUrl = highResUrl,
                    fallbackUrls = listOfNotNull(rawNormalizedUrl)
                )
            } ?: return@withContext null

            val bitmap = decodeSampledBytes(bytes, 1080) ?: return@withContext null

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
            val upscaledUrl = ThumbnailUtils.toHighResUrl(rawUrl, size = 1080) ?: rawUrl
            val cacheKey = buildCacheKey(null, rawUrl, 1080) ?: upscaledUrl
            memoryCache.get(cacheKey)?.let { return@future it }

            val diskFile = getDiskCacheFileForUrl(upscaledUrl)
            if (diskFile.exists() && diskFile.length() > 0L) {
                decodeSampledFile(diskFile, 1080)?.let { diskBmp ->
                    memoryCache.put(cacheKey, diskBmp)
                    return@future diskBmp
                }
            }

            val bytes = fetchImageBytesWithFallback(
                primaryUrl = upscaledUrl,
                fallbackUrls = listOf(rawUrl)
            ) ?: throw IOException("Failed to download notification artwork: $upscaledUrl")
            val decoded = decodeSampledBytes(bytes, 1080)
                ?: throw IOException("Failed to decode notification artwork: $upscaledUrl")
            persistToDiskCache(diskFile, bytes)
            memoryCache.put(cacheKey, decoded)
            decoded
        }
    }

    private suspend fun fetchImageBytesWithFallback(
        primaryUrl: String,
        fallbackUrls: List<String>
    ): ByteArray? {
        val candidates = (listOf(primaryUrl) + fallbackUrls).distinct()
        for (url in candidates) {
            val bytes = fetchImageBytesDeduplicated(url)
            if (bytes != null && bytes.isNotEmpty()) {
                return bytes
            }
        }
        // Retry once after a short delay for transient network failures
        kotlinx.coroutines.delay(250L)
        for (url in candidates) {
            val bytes = fetchImageBytesDeduplicated(url)
            if (bytes != null && bytes.isNotEmpty()) {
                return bytes
            }
        }
        return null
    }

    private suspend fun fetchImageBytesDeduplicated(url: String): ByteArray? {
        val deferred = synchronized(inFlightLock) {
            inFlightFetches[url] ?: scope.async {
                try {
                    fetchImageBytes(url)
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
            BitmapFactory.decodeFile(file.absolutePath, options)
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
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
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
