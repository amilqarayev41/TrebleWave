package com.amil.treblewave.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.domain.util.ThumbnailUtils
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class ArtworkLoader(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val appPreferences: AppPreferences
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
     * Persistent disk cache for all browsed/streamed covers (songs, albums, artists, playlists).
     * Stored in `filesDir` so Android cache-cleaner never purges covers between app launches.
     */
    private val diskCacheDir: File by lazy {
        File(appContext.filesDir, "treblewave_artwork_disk_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * Legacy cache dir kept as a read-through fallback so previously cached images aren't wasted.
     */
    private val legacyDiskCacheDir: File by lazy {
        File(appContext.cacheDir, "treblewave_image_disk_cache")
    }

    private val memoryCacheBytes: Int = run {
        val maxHeap = Runtime.getRuntime().maxMemory().takeIf { it > 0L } ?: (256L * 1024L * 1024L)
        minOf(72 * 1024 * 1024, maxOf(36 * 1024 * 1024, (maxHeap / 5L).toInt()))
    }

    // In-memory LRU cache for decoded Bitmaps
    private val memoryCache = object : LruCache<String, Bitmap>(memoryCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount
        }
    }

    // Small dedicated cache for blurred full-screen Now Playing background bitmaps (~60 KB each)
    private val blurredBgCache = object : LruCache<String, Bitmap>(12) {}

    // Deduplicates concurrent network fetches for the same image URL
    private val inFlightFetches = ConcurrentHashMap<String, Deferred<ByteArray?>>()
    private val inFlightLock = Any()

    // Persists stableIds that have already been fetched at the CDN's maximum available resolution
    // so 544px-capped playlist collages, album covers, and artist photos are NEVER re-fetched.
    private val maxResPrefs =
        appContext.getSharedPreferences("treblewave_artwork_maxres_v1", Context.MODE_PRIVATE)
    private val maxResKnownKeys = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var writesSinceLastPrune = 0

    private fun isMaxResKnownInternal(stableId: String): Boolean {
        val hash = sha256Hex(stableId)
        maxResKnownKeys[hash]?.let { return it }
        val stored = maxResPrefs.getBoolean(hash, false)
        if (stored) maxResKnownKeys[hash] = true
        return stored
    }

    private fun markMaxResKnownInternal(stableId: String) {
        val hash = sha256Hex(stableId)
        if (maxResKnownKeys.put(hash, true) != true) {
            maxResPrefs.edit().putBoolean(hash, true).apply()
        }
    }

    fun isKnownMaxRes(videoId: String?, remoteUrl: String?): Boolean {
        val effectiveVid = videoId?.takeUnless { it.startsWith(PLAYLIST_COVER_PREFIX) }
        val stableId = ThumbnailUtils.stableCacheId(remoteUrl, effectiveVid) ?: return false
        return isMaxResKnownInternal(stableId)
    }

    fun getLocalArtworkFile(videoId: String): File {
        return File(offlineArtworkDir, "$videoId.jpg")
    }

    fun hasLocalArtwork(videoId: String): Boolean {
        val file = getLocalArtworkFile(videoId)
        return file.exists() && file.length() > 0L
    }

    private fun getDiskCacheFileForKey(stableKey: String): File {
        val hash = sha256Hex(stableKey)
        return File(diskCacheDir, "$hash.jpg")
    }

    private fun getLegacyDiskCacheFileForUrl(url: String): File {
        val hash = sha256Hex(url)
        return File(legacyDiskCacheDir, "$hash.jpg")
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
     * (or at full `1080` resolution) AND whose actual pixel dimensions satisfy [size].
     */
    fun hasExactMemoryCached(videoId: String?, remoteUrl: String?, size: Int = 1080): Boolean {
        val requiredSize = effectiveRequestedSize(size)
        val knownMax = isKnownMaxRes(videoId, remoteUrl)
        buildCacheKey(videoId, remoteUrl, requiredSize)?.let { key ->
            val bmp = memoryCache.get(key)
            if (bmp != null && (knownMax || isSufficientResolution(bmp.width, bmp.height, requiredSize))) return true
        }
        if (requiredSize < 1080) {
            buildCacheKey(videoId, remoteUrl, 1080)?.let { fullKey ->
                val bmp = memoryCache.get(fullKey)
                if (bmp != null && (knownMax || isSufficientResolution(bmp.width, bmp.height, requiredSize))) return true
            }
        }
        if (knownMax) {
            buildCacheKey(videoId, remoteUrl, 512)?.let { key512 ->
                if (memoryCache.get(key512) != null) return true
            }
        }
        return false
    }

    /**
     * Synchronously checks the in-memory [LruCache] for an already-decoded [Bitmap].
     * Checks the requested [size], full `1080` size, `512`, `320`, and `256` list-thumbnail sizes so
     * detail headers and players can render an already-loaded cover immediately on initial composition
     * while asynchronously upgrading to true HD when needed.
     */
    fun getMemoryCached(videoId: String?, remoteUrl: String?, size: Int = 1080): Bitmap? {
        buildCacheKey(videoId, remoteUrl, size)?.let { key ->
            memoryCache.get(key)?.let { return it }
        }
        for (fallbackSize in intArrayOf(1080, 512, 320, 256, 192)) {
            if (fallbackSize != size) {
                buildCacheKey(videoId, remoteUrl, fallbackSize)?.let { key ->
                    memoryCache.get(key)?.let { return it }
                }
            }
        }
        if (!videoId.isNullOrBlank()) {
            memoryCache.get("local:$videoId@1080")?.let { return it }
            memoryCache.get("local:$videoId")?.let { return it }
        }
        return null
    }

    private fun isSufficientResolution(width: Int, height: Int, requestedSize: Int): Boolean {
        val maxDim = maxOf(width, height)
        return when {
            requestedSize >= 720 -> maxDim >= 520
            requestedSize >= 480 -> maxDim >= 400
            else -> maxDim > 0
        }
    }

    private fun readFileMaxDimension(file: File): Int {
        if (!file.exists() || file.length() <= 0L) return 0
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(0)
        }.getOrDefault(0)
    }

    private fun readBytesMaxDimension(bytes: ByteArray): Int {
        if (bytes.isEmpty()) return 0
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(0)
        }.getOrDefault(0)
    }

    /**
     * Synchronously returns a cached blurred background bitmap for Now Playing if already computed.
     */
    fun getCachedBlurredBackground(videoId: String?, remoteUrl: String?): Bitmap? {
        val key = buildCacheKey(videoId, remoteUrl, 128) ?: return null
        return blurredBgCache.get(key)
    }

    /**
     * Loads or computes a fast, smooth, ultra-low-RAM blurred version of the album art (~128x128)
     * that works consistently on ALL Android versions (API 26–35+) without GPU stalls.
     */
    suspend fun loadBlurredBackgroundBitmap(videoId: String?, remoteUrl: String?): Bitmap? {
        val key = buildCacheKey(videoId, remoteUrl, 128) ?: return null
        blurredBgCache.get(key)?.let { return it }
        val source = getMemoryCached(videoId, remoteUrl, 256)
            ?: loadBitmapForTrack(videoId, remoteUrl, 256)
            ?: return null
        val blurred = withContext(Dispatchers.Default) {
            createFastBlurredBitmap(source, targetDim = 144, radius = 7)
        }
        blurredBgCache.put(key, blurred)
        return blurred
    }

    private fun createFastBlurredBitmap(source: Bitmap, targetDim: Int, radius: Int): Bitmap {
        val w = targetDim.coerceAtLeast(16)
        val h = targetDim.coerceAtLeast(16)
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
            scaled
        } else {
            val copy = scaled.copy(Bitmap.Config.ARGB_8888, true)
            if (scaled !== source) scaled.recycle()
            copy
        }
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        // 2-pass separable box blur approximates a smooth Gaussian blur in ~2ms on 112x112
        repeat(2) {
            boxBlurHorizontal(pixels, temp, w, h, radius)
            boxBlurVertical(temp, pixels, w, h, radius)
        }
        argb.setPixels(pixels, 0, w, 0, 0, w, h)
        return argb
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = src[rowOffset + i.coerceIn(0, w - 1)]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                dst[rowOffset + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outIdx = (x - r).coerceIn(0, w - 1)
                val inIdx = (x + r + 1).coerceIn(0, w - 1)
                val pOut = src[rowOffset + outIdx]
                val pIn = src[rowOffset + inIdx]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (p shr 16) and 0xFF
                gSum += (p shr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outY = (y - r).coerceIn(0, h - 1)
                val inY = (y + r + 1).coerceIn(0, h - 1)
                val pOut = src[outY * w + x]
                val pIn = src[inY * w + x]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }

    /**
     * Pre-warms in-memory bitmaps from the persistent disk cache (instantaneous, zero network)
     * and optionally prefetches uncached covers in the background so Home & Library covers appear
     * without waiting on subsequent launches.
     */
    fun warmFromDiskOrPrefetch(
        items: List<Pair<String?, String?>>,
        size: Int = 512,
        fetchMissingFromNetwork: Boolean = true
    ) {
        if (items.isEmpty()) return
        val distinctItems = items
            .filter { !it.first.isNullOrBlank() || !it.second.isNullOrBlank() }
            .distinctBy {
                val effVid = it.first?.takeUnless { id -> id.startsWith(PLAYLIST_COVER_PREFIX) }
                ThumbnailUtils.stableCacheId(it.second, effVid) ?: "${it.first}:${it.second}"
            }

        scope.launch {
            // Pass 1: Fast disk-only warmup for ALL already-cached covers into RAM
            val missing = mutableListOf<Pair<String?, String?>>()
            for ((vid, url) in distinctItems) {
                if (hasExactMemoryCached(vid, url, size)) continue
                val loadedFromDisk = loadBitmapFromDiskOnly(vid, url, size)
                if (loadedFromDisk == null) {
                    missing.add(vid to url)
                }
            }
            // Pass 2: Prefetch missing covers in background (throttled safely by networkSemaphore)
            if (fetchMissingFromNetwork && missing.isNotEmpty()) {
                for ((vid, url) in missing.take(120)) {
                    scope.launch {
                        runCatching { loadBitmapForTrack(vid, url, size) }
                    }
                }
            }
        }
    }

    /**
     * Fast disk-only lookup (~1-3ms on IO) so cached playlist covers, album art, and artist photos
     * render immediately without waiting on network requests or showing placeholders.
     */
    suspend fun loadFromDiskOnly(
        videoId: String?,
        remoteUrl: String?,
        size: Int = 512
    ): Bitmap? = withContext(Dispatchers.IO) {
        loadBitmapFromDiskOnly(videoId, remoteUrl, effectiveRequestedSize(size))
    }

    private fun loadBitmapFromDiskOnly(videoId: String?, remoteUrl: String?, size: Int): Bitmap? {
        val cacheKey = buildCacheKey(videoId, remoteUrl, size) ?: return null
        memoryCache.get(cacheKey)?.let { return it }

        if (!videoId.isNullOrBlank() && hasLocalArtwork(videoId)) {
            decodeSampledFile(getLocalArtworkFile(videoId), size)?.let { bmp ->
                memoryCache.put(cacheKey, bmp)
                memoryCache.put("local:$videoId", bmp)
                return bmp
            }
        }

        val normalizedRemote = ThumbnailUtils.normalizeUrl(remoteUrl)
        if (normalizedRemote != null && normalizedRemote.startsWith("file://")) {
            val filePath = Uri.parse(normalizedRemote).path
            val targetFile = filePath?.let(::File)
            if (targetFile != null && targetFile.exists() && targetFile.length() > 0L) {
                decodeSampledFile(targetFile, size)?.let { bmp ->
                    memoryCache.put(cacheKey, bmp)
                    return bmp
                }
            }
        }

        val effectiveVideoIdForUrl = videoId?.takeUnless { it.startsWith(PLAYLIST_COVER_PREFIX) }
        val stableId = ThumbnailUtils.stableCacheId(remoteUrl, effectiveVideoIdForUrl)
        val diskFile = stableId?.let(::getDiskCacheFileForKey)
        if (diskFile != null && diskFile.exists() && diskFile.length() > 0L) {
            decodeSampledFile(diskFile, size)?.let { bmp ->
                diskFile.setLastModified(System.currentTimeMillis())
                memoryCache.put(cacheKey, bmp)
                return bmp
            }
        }

        // Fallback to legacy disk cache dir so older cached covers also hit instantly
        val canonicalLegacyUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080) ?: normalizedRemote
        if (canonicalLegacyUrl != null) {
            val legacyFile = getLegacyDiskCacheFileForUrl(canonicalLegacyUrl)
            if (legacyFile.exists() && legacyFile.length() > 0L) {
                decodeSampledFile(legacyFile, size)?.let { bmp ->
                    memoryCache.put(cacheKey, bmp)
                    return bmp
                }
            }
        }
        return null
    }

    /**
     * Loads a [Bitmap] for in-app Compose views or notifications:
     * 1. Checks in-memory [LruCache] at the exact requested [size] (or 1080).
     * 2. Checks permanent offline artwork file (`filesDir/ytm_artwork_cache/<videoId>.jpg`).
     * 3. Checks persistent disk cache (`filesDir/treblewave_artwork_disk_cache/<sha256(stableId)>.jpg`).
     * 4. Loads local `content://` artwork via ContentResolver or fetches from network across candidate
     *    fallback URLs, validates decoding, persists to disk cache, and caches in memory.
     */
    suspend fun loadBitmapForTrack(
        videoId: String?,
        remoteUrl: String?,
        size: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        val targetSize = effectiveRequestedSize(size)
        val knownMax = isKnownMaxRes(videoId, remoteUrl)
        buildCacheKey(videoId, remoteUrl, targetSize)?.let { key ->
            val cached = memoryCache.get(key)
            if (cached != null && (knownMax || isSufficientResolution(cached.width, cached.height, targetSize))) {
                return@withContext cached
            }
        }
        if (targetSize < 1080) {
            buildCacheKey(videoId, remoteUrl, 1080)?.let { fullKey ->
                memoryCache.get(fullKey)?.let { return@withContext it }
            }
        }

        val cacheKey = buildCacheKey(videoId, remoteUrl, targetSize) ?: return@withContext null

        // 1. Check permanent offline file for downloaded tracks
        var fallbackLowResBitmap: Bitmap? = null
        if (!videoId.isNullOrBlank() && hasLocalArtwork(videoId)) {
            val localFile = getLocalArtworkFile(videoId)
            val localBitmap = decodeSampledFile(localFile, targetSize)
            if (localBitmap != null) {
                if (isSufficientResolution(localBitmap.width, localBitmap.height, targetSize)) {
                    memoryCache.put(cacheKey, localBitmap)
                    if (targetSize >= 720) {
                        memoryCache.put("local:$videoId@1080", localBitmap)
                    } else {
                        memoryCache.put("local:$videoId", localBitmap)
                    }
                    return@withContext localBitmap
                } else {
                    fallbackLowResBitmap = localBitmap
                }
            }
        }

        // 1b. Handle Android content:// and local file:// URIs (e.g. local device audio art or custom playlist covers)
        val normalizedRemote = ThumbnailUtils.normalizeUrl(remoteUrl)
        if (normalizedRemote != null && normalizedRemote.startsWith("content://")) {
            val bytes = runCatching {
                appContext.contentResolver.openInputStream(Uri.parse(normalizedRemote))?.use { it.readBytes() }
            }.getOrNull()
            val decoded = bytes?.let { decodeSampledBytes(it, targetSize) }
            if (decoded != null) {
                memoryCache.put(cacheKey, decoded)
            }
            return@withContext decoded ?: fallbackLowResBitmap
        }
        if (normalizedRemote != null && normalizedRemote.startsWith("file://")) {
            val filePath = Uri.parse(normalizedRemote).path
            val targetFile = filePath?.let(::File)
            if (targetFile != null && targetFile.exists() && targetFile.length() > 0L) {
                val decoded = decodeSampledFile(targetFile, targetSize)
                if (decoded != null) {
                    memoryCache.put(cacheKey, decoded)
                    return@withContext decoded
                }
            }
        }

        val effectiveVideoIdForUrl = videoId?.takeUnless { it.startsWith(PLAYLIST_COVER_PREFIX) }
        val candidateUrls = ThumbnailUtils.buildCandidateUrls(
            rawUrl = remoteUrl,
            videoId = effectiveVideoIdForUrl,
            requestedSize = targetSize
        )
        if (candidateUrls.isEmpty()) return@withContext fallbackLowResBitmap

        val stableId = ThumbnailUtils.stableCacheId(remoteUrl, effectiveVideoIdForUrl)
            ?: ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080)
            ?: candidateUrls.first()
        val diskFilePrimary = getDiskCacheFileForKey(stableId)

        // 2. Check persistent disk cache — serve immediately with ZERO network wait!
        //    If a tiny (< 400px) thumbnail was cached earlier and a full HD hero is requested,
        //    still return it right away and silently upgrade on disk in the background once.
        if (diskFilePrimary.exists() && diskFilePrimary.length() > 0L) {
            val diskMaxDim = readFileMaxDimension(diskFilePrimary)
            val diskBitmap = decodeSampledFile(diskFilePrimary, targetSize)
            if (diskBitmap != null) {
                diskFilePrimary.setLastModified(System.currentTimeMillis())
                memoryCache.put(cacheKey, diskBitmap)
                val needsSilentUpgrade = !isMaxResKnownInternal(stableId) &&
                    targetSize >= 720 &&
                    diskMaxDim < 520
                if (needsSilentUpgrade) {
                    scope.launch {
                        val upgraded = fetchAndDecodeWithFallback(candidateUrls, targetSize)
                        markMaxResKnownInternal(stableId)
                        if (upgraded != null) {
                            persistToDiskCache(diskFilePrimary, upgraded.first)
                            if (maxOf(upgraded.second.width, upgraded.second.height) > diskMaxDim) {
                                memoryCache.put(cacheKey, upgraded.second)
                            }
                        }
                    }
                }
                return@withContext diskBitmap
            } else {
                runCatching { diskFilePrimary.delete() }
            }
        }

        val canonicalLegacyUrl = ThumbnailUtils.toHighResUrl(remoteUrl, size = 1080) ?: candidateUrls.first()
        val legacyFile = (listOf(canonicalLegacyUrl) + candidateUrls)
            .distinct()
            .map(::getLegacyDiskCacheFileForUrl)
            .firstOrNull { it.exists() && it.length() > 0L }

        if (legacyFile != null) {
            val legacyBytes = runCatching { legacyFile.readBytes() }.getOrNull()
            val legacyBitmap = legacyBytes?.let { decodeSampledBytes(it, targetSize) }
            if (legacyBytes != null && legacyBitmap != null) {
                persistToDiskCache(diskFilePrimary, legacyBytes)
                memoryCache.put(cacheKey, legacyBitmap)
                return@withContext legacyBitmap
            }
        }

        // 3. Fetch from network across candidate fallback URLs, verifying each response decodes cleanly
        val fetched = fetchAndDecodeWithFallback(
            candidateUrls = candidateUrls,
            targetSizePx = targetSize
        )
        if (fetched == null) {
            return@withContext fallbackLowResBitmap
        }
        val (bytes, decoded) = fetched

        persistToDiskCache(diskFilePrimary, bytes)
        if (targetSize >= 512) {
            markMaxResKnownInternal(stableId)
        }
        // If this track already had a low-res offline cover, upgrade it to HD in-place!
        if (!videoId.isNullOrBlank() && hasLocalArtwork(videoId) && targetSize >= 720) {
            val localFile = getLocalArtworkFile(videoId)
            val existingMax = readFileMaxDimension(localFile)
            val newMax = readBytesMaxDimension(bytes)
            if (newMax > existingMax) {
                runCatching {
                    val tmp = File(offlineArtworkDir, "$videoId.jpg.tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(localFile)
                }
                memoryCache.put("local:$videoId@1080", decoded)
            }
        }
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
            if (targetFile.exists() && targetFile.length() > 0L && readFileMaxDimension(targetFile) >= 640) {
                return@withContext targetFile
            }

            val isPlaylistCover = videoId.startsWith(PLAYLIST_COVER_PREFIX)
            val candidateUrls = ThumbnailUtils.buildCandidateUrls(
                rawUrl = remoteUrl,
                videoId = if (isPlaylistCover) null else videoId,
                requestedSize = 1080
            )
            if (candidateUrls.isEmpty()) return@withContext targetFile.takeIf { it.exists() && it.length() > 0L }

            val stableId = ThumbnailUtils.stableCacheId(remoteUrl, if (isPlaylistCover) null else videoId)
                ?: candidateUrls.first()
            val diskCachedFile = getDiskCacheFileForKey(stableId)
            val pair: Pair<ByteArray, Bitmap>? = if (
                diskCachedFile.exists() &&
                diskCachedFile.length() > 0L &&
                readFileMaxDimension(diskCachedFile) >= 640
            ) {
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
            val (bytes, bitmap) = pair ?: return@withContext targetFile.takeIf { it.exists() && it.length() > 0L }

            runCatching {
                val tempFile = File(offlineArtworkDir, "$videoId.jpg.tmp")
                tempFile.writeBytes(bytes)
                tempFile.renameTo(targetFile)
                persistToDiskCache(diskCachedFile, bytes)
                buildCacheKey(videoId, remoteUrl, 1080)?.let { key ->
                    memoryCache.put(key, bitmap)
                }
                memoryCache.put("local:$videoId@1080", bitmap)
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
                val key = "local:$videoId@1080"
                memoryCache.get(key)?.let { return@future it }

                val decoded = decodeSampledFile(file, 1080)
                    ?: throw IOException("Failed to decode offline artwork file: $path")
                memoryCache.put(key, decoded)
                return@future decoded
            }

            if (uri.scheme == "content") {
                val key = "content:$uri"
                memoryCache.get(key)?.let { return@future it }
                val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IOException("Failed to open content URI: $uri")
                val decoded = decodeSampledBytes(bytes, 1080)
                    ?: throw IOException("Failed to decode content artwork: $uri")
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
            memoryCache.get(cacheKey)
                ?.takeIf { maxOf(it.width, it.height) >= 640 }
                ?.let { return@future it }

            val stableId = ThumbnailUtils.stableCacheId(rawUrl, null) ?: primaryUrl
            val diskFile = getDiskCacheFileForKey(stableId)
            var fallbackDiskBmp: Bitmap? = null
            if (diskFile.exists() && diskFile.length() > 0L) {
                val diskMax = readFileMaxDimension(diskFile)
                val diskBmp = decodeSampledFile(diskFile, 1080)
                if (diskBmp != null) {
                    if (diskMax >= 640) {
                        diskFile.setLastModified(System.currentTimeMillis())
                        memoryCache.put(cacheKey, diskBmp)
                        return@future diskBmp
                    } else {
                        fallbackDiskBmp = diskBmp
                    }
                }
            }

            val fetched = fetchAndDecodeWithFallback(candidateUrls, 1080)
            if (fetched == null) {
                return@future fallbackDiskBmp
                    ?: throw IOException("Failed to load notification artwork: $primaryUrl")
            }
            val (bytes, decoded) = fetched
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

    fun effectiveRequestedSize(requestedSize: Int): Int {
        return if (appPreferences.settings.value.highResArtwork) {
            requestedSize
        } else {
            requestedSize.coerceAtMost(512)
        }
    }

    fun getOfflineArtworkSizeBytes(): Long {
        return runCatching {
            offlineArtworkDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".tmp") }
                ?.sumOf { it.length() }
                ?: 0L
        }.getOrDefault(0L)
    }

    fun getTrackedOfflineArtworkSizeBytes(validVideoIds: Set<String>): Long {
        if (validVideoIds.isEmpty()) return 0L
        return runCatching {
            offlineArtworkDir.listFiles()
                ?.filter { file ->
                    file.isFile &&
                        !file.name.endsWith(".tmp") &&
                        (file.nameWithoutExtension in validVideoIds || file.nameWithoutExtension.startsWith(PLAYLIST_COVER_PREFIX))
                }
                ?.sumOf { it.length() }
                ?: 0L
        }.getOrDefault(0L)
    }

    fun pruneOrphanedOfflineArtwork(validVideoIds: Set<String>): Int {
        return runCatching {
            var removed = 0
            offlineArtworkDir.listFiles()?.forEach { file ->
                val isTracked = file.isFile &&
                    !file.name.endsWith(".tmp") &&
                    (file.nameWithoutExtension in validVideoIds || file.nameWithoutExtension.startsWith(PLAYLIST_COVER_PREFIX))
                if (!isTracked) {
                    if (file.delete()) removed++
                }
            }
            removed
        }.getOrDefault(0)
    }

    /**
     * Loads and encodes a crisp JPEG byte array (e.g. for Media3 `MediaMetadata.artworkData`,
     * lock screen, Android Auto, and KWGT `$mi(cover)$` integration).
     */
    suspend fun loadArtworkJpegBytes(
        videoId: String?,
        remoteUrl: String?,
        targetSizePx: Int = 1080
    ): ByteArray? = withContext(Dispatchers.IO) {
        val bitmap = loadBitmapForTrack(
            videoId = videoId,
            remoteUrl = remoteUrl,
            size = targetSizePx
        ) ?: return@withContext null
        runCatching {
            val out = java.io.ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            out.toByteArray().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun getImageCacheSizeBytes(): Long {
        return runCatching {
            val primary = diskCacheDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".tmp") }
                ?.sumOf { it.length() }
                ?: 0L
            val legacy = legacyDiskCacheDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".tmp") }
                ?.sumOf { it.length() }
                ?: 0L
            primary + legacy
        }.getOrDefault(0L)
    }

    /**
     * Clears cached remote cover art from persistent disk cache, legacy cache, and in-memory LRU
     * without touching permanent offline downloaded covers in [offlineArtworkDir].
     */
    fun clearImageCache() {
        runCatching {
            diskCacheDir.listFiles()?.forEach { it.delete() }
            legacyDiskCacheDir.listFiles()?.forEach { it.delete() }
            maxResKnownKeys.clear()
            maxResPrefs.edit().clear().apply()
            memoryCache.evictAll()
        }
    }

    fun applyDiskCacheLimit(maxBytes: Long) {
        pruneDiskCacheIfNeeded(maxBytesOverride = maxBytes)
    }

    private fun persistToDiskCache(targetFile: File, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        runCatching {
            val existingMax = if (targetFile.exists() && targetFile.length() > 0L) {
                readFileMaxDimension(targetFile)
            } else {
                0
            }
            val newMax = readBytesMaxDimension(bytes)
            // Write if missing/empty OR if the newly fetched image is higher resolution than what was cached
            if (existingMax == 0 || newMax > existingMax) {
                val tmp = File(diskCacheDir, "${targetFile.name}.${System.nanoTime()}.tmp")
                tmp.writeBytes(bytes)
                if (targetFile.exists()) targetFile.delete()
                tmp.renameTo(targetFile)
                writesSinceLastPrune++
                if (writesSinceLastPrune >= 30) {
                    writesSinceLastPrune = 0
                    scope.launch { pruneDiskCacheIfNeeded() }
                }
            }
        }
    }

    private fun pruneDiskCacheIfNeeded(maxBytesOverride: Long? = null) {
        runCatching {
            val limitBytes = (maxBytesOverride ?: appPreferences.settings.value.imageCacheLimitBytes)
                .coerceAtLeast(96L * 1024L * 1024L)
            val files = (
                diskCacheDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }.orEmpty() +
                    legacyDiskCacheDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }.orEmpty()
                )
            var totalBytes = files.sumOf { it.length() }
            if (totalBytes <= limitBytes) return
            val targetBytes = (limitBytes * 8L) / 10L
            for (file in files.sortedBy { it.lastModified() }) {
                if (totalBytes <= targetBytes) break
                val len = file.length()
                if (file.delete()) {
                    totalBytes -= len
                }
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
     * Synchronously returns an already-decoded transparent PNG from the in-memory LRU cache.
     */
    fun getCachedTransparentPng(url: String?): Bitmap? {
        val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return memoryCache.get("png:$cleanUrl")
    }

    /**
     * Fetches and decodes a transparent PNG (e.g. official Apple Music Artist Logo wordmarks)
     * preserving full ARGB_8888 alpha transparency and original aspect ratio — never re-encoding
     * to JPEG and never running letterbox cropping.
     */
    suspend fun loadTransparentPng(url: String?, maxSizePx: Int = 1200): Bitmap? {
        val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val memKey = "png:$cleanUrl"
        memoryCache.get(memKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            memoryCache.get(memKey)?.let { return@withContext it }
            val diskFile = File(diskCacheDir, "${sha256Hex(memKey)}.png")

            fun decodePreservingAlpha(bytes: ByteArray): Bitmap? = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxSizePx)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }.getOrNull()

            if (diskFile.exists() && diskFile.length() > 0L) {
                val diskBytes = runCatching { diskFile.readBytes() }.getOrNull()
                if (diskBytes != null && diskBytes.isNotEmpty()) {
                    decodePreservingAlpha(diskBytes)?.let { bmp ->
                        memoryCache.put(memKey, bmp)
                        return@withContext bmp
                    }
                }
            }

            val bytes = networkSemaphore.withPermit {
                runCatching {
                    val req = Request.Builder()
                        .url(cleanUrl)
                        .header("User-Agent", "TrebleWave/1.2.1 (https://github.com/amilqarayev41/TrebleWave)")
                        .build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        resp.body?.bytes()?.takeIf { it.isNotEmpty() }
                    }
                }.getOrNull()
            } ?: return@withContext null

            val decoded = decodePreservingAlpha(bytes) ?: return@withContext null
            memoryCache.put(memKey, decoded)
            runCatching {
                val tmp = File(diskCacheDir, "${diskFile.name}.tmp")
                FileOutputStream(tmp).use { it.write(bytes) }
                if (!tmp.renameTo(diskFile)) {
                    tmp.copyTo(diskFile, overwrite = true)
                    tmp.delete()
                }
            }
            decoded
        }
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
        if (!videoId.isNullOrBlank() && videoId.startsWith(PLAYLIST_COVER_PREFIX)) {
            val stableId = ThumbnailUtils.stableCacheId(remoteUrl, null)
            return "pl:$videoId:${stableId ?: "local"}@$size"
        }
        val stableId = ThumbnailUtils.stableCacheId(remoteUrl, videoId)
        return when {
            !stableId.isNullOrBlank() -> "$stableId@$size"
            !videoId.isNullOrBlank() -> "local:$videoId@$size"
            else -> null
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Reads a user-selected image [sourceUri], center-crops/scales to crisp 1080px HD JPEG,
     * persists it as the playlist's dedicated offline cover (`pl_<id>.jpg`), evicts stale
     * memory cache entries, and returns its `file://` URI (with cache-busting query? no, pure file URI).
     */
    suspend fun saveCustomPlaylistCover(playlistId: String, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = appContext.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return@runCatching null
            val decoded = decodeSampledBytes(rawBytes, 1080) ?: return@runCatching null
            val minSide = minOf(decoded.width, decoded.height).coerceAtLeast(1)
            val square = if (decoded.width != decoded.height) {
                val left = (decoded.width - minSide) / 2
                val top = (decoded.height - minSide) / 2
                Bitmap.createBitmap(decoded, left, top, minSide, minSide)
            } else {
                decoded
            }
            val coverKey = playlistCoverKey(playlistId)
            val outFile = getLocalArtworkFile(coverKey)
            val tmpFile = File(offlineArtworkDir, "${coverKey}_${System.currentTimeMillis()}.tmp")
            FileOutputStream(tmpFile).use { fos ->
                square.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            memoryCache.evictAll()
            "file://${outFile.absolutePath}?t=${System.currentTimeMillis()}"
        }.getOrNull()
    }

    companion object {
        const val PLAYLIST_COVER_PREFIX = "pl_"
        private const val MAX_DISK_CACHE_BYTES = 160L * 1024L * 1024L // 160 MB persistent cover cache

        fun playlistCoverKey(playlistId: String): String {
            val canonical = playlistId.removePrefix("VL").trim()
            val safe = canonical.replace(Regex("""[^A-Za-z0-9_\-]"""), "_")
            return "$PLAYLIST_COVER_PREFIX$safe"
        }
    }
}
