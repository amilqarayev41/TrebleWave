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
     * Synchronously checks the in-memory [LruCache] for an already-decoded [Bitmap].
     * Checks both the requested [size] and the full `1080` size so previously loaded
     * full-res covers are reused immediately without flickering.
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
        if (!videoId.isNullOrBlank()) {
            memoryCache.get("local:$videoId")?.let { return it }
        }
        return null
    }

    /**
     * Loads a [Bitmap] for in-app Compose views or notifications:
     * 1. Checks in-memory [LruCache].
     * 2. Checks permanent offline artwork file (`filesDir/ytm_artwork_cache/<videoId>.jpg`).
     * 3. Checks persistent disk cache (`cacheDir/treblewave_image_disk_cache/<sha256>.jpg`).
     * 4. Fetches from network (deduplicated across concurrent callers), saves to disk cache,
     *    decodes, and caches in memory.
     */
    suspend fun loadBitmapForTrack(
        videoId: String?,
        remoteUrl: String?,
        size: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        getMemoryCached(videoId, remoteUrl, size)?.let { return@withContext it }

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

        val canonical1080Url = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
        val fetchUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = size) ?: canonical1080Url
            ?: return@withContext null

        // 2. Check persistent disk cache (check both requested size URL and canonical 1080 URL)
        val diskFilePrimary = getDiskCacheFileForUrl(fetchUrl)
        val diskFileCanonical = canonical1080Url?.let(::getDiskCacheFileForUrl)

        val existingDiskFile = when {
            diskFilePrimary.exists() && diskFilePrimary.length() > 0L -> diskFilePrimary
            diskFileCanonical != null && diskFileCanonical.exists() && diskFileCanonical.length() > 0L -> diskFileCanonical
            else -> null
        }

        if (existingDiskFile != null) {
            val diskBitmap = decodeSampledFile(existingDiskFile, size)
            if (diskBitmap != null) {
                memoryCache.put(cacheKey, diskBitmap)
                return@withContext diskBitmap
            }
        }

        // 3. Fetch from network with in-flight deduplication and persist to disk cache
        val bytes = fetchImageBytesDeduplicated(fetchUrl) ?: return@withContext null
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

            val highResUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
                ?: return@withContext null

            val diskCachedFile = getDiskCacheFileForUrl(highResUrl)
            val bytes = if (diskCachedFile.exists() && diskCachedFile.length() > 0L) {
                runCatching { diskCachedFile.readBytes() }.getOrNull()
            } else {
                fetchImageBytesDeduplicated(highResUrl)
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

            val upscaledUrl = ThumbnailUtils.toHighResUrl(uri.toString(), size = 1080)
                ?: uri.toString()
            memoryCache.get(upscaledUrl)?.let { return@future it }

            val diskFile = getDiskCacheFileForUrl(upscaledUrl)
            if (diskFile.exists() && diskFile.length() > 0L) {
                decodeSampledFile(diskFile, 1080)?.let { diskBmp ->
                    memoryCache.put(upscaledUrl, diskBmp)
                    return@future diskBmp
                }
            }

            val bytes = fetchImageBytesDeduplicated(upscaledUrl)
                ?: throw IOException("Failed to download notification artwork: $upscaledUrl")
            val decoded = decodeSampledBytes(bytes, 1080)
                ?: throw IOException("Failed to decode notification artwork: $upscaledUrl")
            persistToDiskCache(diskFile, bytes)
            memoryCache.put(upscaledUrl, decoded)
            decoded
        }
    }

    private suspend fun fetchImageBytesDeduplicated(url: String): ByteArray? {
        val existing = inFlightFetches[url]
        if (existing != null) {
            return runCatching { existing.await() }.getOrNull()
        }
        val deferred = scope.async {
            try {
                fetchImageBytes(url)
            } finally {
                inFlightFetches.remove(url)
            }
        }
        inFlightFetches[url] = deferred
        return runCatching { deferred.await() }.getOrNull()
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
                if (!response.isSuccessful) null else response.body?.bytes()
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
        val highRes = ThumbnailUtils.toHighResUrl(remoteUrl, size = size)
        return when {
            !highRes.isNullOrBlank() -> "$highRes@$size"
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
