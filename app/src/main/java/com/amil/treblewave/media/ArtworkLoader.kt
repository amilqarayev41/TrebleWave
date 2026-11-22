package com.amil.treblewave.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.amil.treblewave.domain.util.ThumbnailUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

@OptIn(UnstableApi::class)
class ArtworkLoader(
    context: Context,
    private val okHttpClient: OkHttpClient
) : BitmapLoader {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val artworkCacheDir: File by lazy {
        File(appContext.filesDir, "ytm_artwork_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    // 32 MB in-memory LRU cache for decoded Bitmaps
    private val memoryCache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount
        }
    }

    fun getLocalArtworkFile(videoId: String): File {
        return File(artworkCacheDir, "$videoId.jpg")
    }

    fun hasLocalArtwork(videoId: String): Boolean {
        val file = getLocalArtworkFile(videoId)
        return file.exists() && file.length() > 0L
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

    fun getMemoryCached(videoId: String?, remoteUrl: String?, size: Int = 1080): Bitmap? {
        val key = buildCacheKey(videoId, remoteUrl, size) ?: return null
        return memoryCache.get(key)
    }

    /**
     * Loads a high-resolution [Bitmap] for in-app Compose views or notifications:
     * 1. Checks in-memory [LruCache].
     * 2. Checks local offline artwork file (`filesDir/ytm_artwork_cache/<videoId>.jpg`).
     * 3. Fetches the upscaled high-res URL from network via [OkHttpClient].
     */
    suspend fun loadBitmapForTrack(
        videoId: String?,
        remoteUrl: String?,
        size: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = buildCacheKey(videoId, remoteUrl, size) ?: return@withContext null
        memoryCache.get(cacheKey)?.let { return@withContext it }

        // Check local offline file first
        if (!videoId.isNullOrBlank() && hasLocalArtwork(videoId)) {
            val localFile = getLocalArtworkFile(videoId)
            val localBitmap = runCatching {
                BitmapFactory.decodeFile(localFile.absolutePath)
            }.getOrNull()
            if (localBitmap != null) {
                memoryCache.put(cacheKey, localBitmap)
                return@withContext localBitmap
            }
        }

        val highResUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = size)
            ?: return@withContext null

        val bytes = fetchImageBytes(highResUrl) ?: return@withContext null
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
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
            val bytes = fetchImageBytes(highResUrl) ?: return@withContext null

            // Validate that the bytes decode to a valid bitmap before persisting
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return@withContext null

            runCatching {
                val tempFile = File(artworkCacheDir, "$videoId.jpg.tmp")
                tempFile.writeBytes(bytes)
                tempFile.renameTo(targetFile)
                buildCacheKey(videoId, remoteUrl, 1080)?.let { key ->
                    memoryCache.put(key, bitmap)
                }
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
            artworkCacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    // --- Media3 BitmapLoader implementation for MediaSession & System Notification ---

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/")
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        return scope.future {
            BitmapFactory.decodeByteArray(data, 0, data.size)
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

                val decoded = BitmapFactory.decodeFile(file.absolutePath)
                    ?: throw IOException("Failed to decode offline artwork file: $path")
                memoryCache.put(key, decoded)
                return@future decoded
            }

            val upscaledUrl = ThumbnailUtils.toHighResUrl(uri.toString(), size = 1080)
                ?: uri.toString()
            memoryCache.get(upscaledUrl)?.let { return@future it }

            val bytes = fetchImageBytes(upscaledUrl)
                ?: throw IOException("Failed to download notification artwork: $upscaledUrl")
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IOException("Failed to decode notification artwork: $upscaledUrl")
            memoryCache.put(upscaledUrl, decoded)
            decoded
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
                if (!response.isSuccessful) null else response.body?.bytes()
            }
        }.getOrNull()
    }

    private fun buildCacheKey(videoId: String?, remoteUrl: String?, size: Int): String? {
        val highRes = ThumbnailUtils.toHighResUrl(remoteUrl, size = size)
        return when {
            !highRes.isNullOrBlank() -> highRes
            !videoId.isNullOrBlank() -> "local:$videoId"
            else -> null
        }
    }
}
