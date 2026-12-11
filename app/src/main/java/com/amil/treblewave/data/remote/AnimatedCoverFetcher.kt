package com.amil.treblewave.data.remote

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves looping animated album cover HLS streams for tracks when Animated Cover Art is enabled.
 *
 * Uses a two-tier cache (in-memory LRU + persistent JSON file in `filesDir`) so each album is
 * resolved at most once, including negative caching for releases without motion artwork.
 */
class AnimatedCoverFetcher(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private data class CacheEntry(
        val url: String?, // null means confirmed no animated cover available
        val cachedAtMs: Long
    )

    private val cacheFile = File(context.applicationContext.filesDir, "animated_cover_cache.json")
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val memoryCache = LruCache<String, CacheEntry>(160)
    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()
    private val diskWriteLock = Any()

    @Volatile
    private var diskCacheLoaded = false

    suspend fun fetchAnimatedCoverUrl(track: Track): String? = withContext(Dispatchers.IO) {
        if (track.isLocalFile || track.isPodcastEpisode) return@withContext null
        val artist = cleanQuery(track.cleanArtist)
        val album = track.cleanAlbum?.takeIf { it.isNotBlank() }?.let(::cleanQuery).orEmpty()
        val title = cleanQuery(track.title)
        if (title.isBlank() && album.isBlank()) return@withContext null

        ensureDiskCacheLoaded()

        val cacheKey = buildCacheKey(artist = artist, album = album, title = title)
        val now = System.currentTimeMillis()
        getValidCachedEntry(cacheKey, now)?.let { return@withContext it.url }

        val mutex = inFlightLocks.computeIfAbsent(cacheKey) { Mutex() }
        mutex.withLock {
            getValidCachedEntry(cacheKey, System.currentTimeMillis())?.let { return@withLock it.url }

            val resolvedUrl = runCatching {
                resolveMotionArtworkHls(artist = artist, album = album, title = title)
            }.getOrNull()

            val entry = CacheEntry(url = resolvedUrl, cachedAtMs = System.currentTimeMillis())
            synchronized(memoryCache) {
                memoryCache.put(cacheKey, entry)
            }
            persistDiskCacheAsync()
            resolvedUrl
        }
    }

    private fun getValidCachedEntry(key: String, nowMs: Long): CacheEntry? {
        val entry = synchronized(memoryCache) { memoryCache.get(key) } ?: return null
        val ttl = if (entry.url != null) POSITIVE_TTL_MS else NEGATIVE_TTL_MS
        return if (nowMs - entry.cachedAtMs <= ttl) entry else null
    }

    private fun ensureDiskCacheLoaded() {
        if (diskCacheLoaded) return
        synchronized(diskWriteLock) {
            if (diskCacheLoaded) return
            diskCacheLoaded = true
            if (!cacheFile.exists() || cacheFile.length() <= 4L) return
            runCatching {
                val root = json.parseToJsonElement(cacheFile.readText(Charsets.UTF_8)).jsonObject
                val entries = root["entries"] as? JsonArray ?: return
                val now = System.currentTimeMillis()
                synchronized(memoryCache) {
                    for (el in entries) {
                        val obj = el as? JsonObject ?: continue
                        val key = obj["k"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                        val url = obj["u"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                        val ts = obj["t"]?.jsonPrimitive?.longOrNull ?: continue
                        val ttl = if (url != null) POSITIVE_TTL_MS else NEGATIVE_TTL_MS
                        if (now - ts <= ttl) {
                            memoryCache.put(key, CacheEntry(url = url, cachedAtMs = ts))
                        }
                    }
                }
            }
        }
    }

    private fun persistDiskCacheAsync() {
        synchronized(diskWriteLock) {
            runCatching {
                val snapshot = synchronized(memoryCache) { memoryCache.snapshot() }
                val root = buildJsonObject {
                    putJsonArray("entries") {
                        for ((k, v) in snapshot) {
                            addJsonObject {
                                put("k", k)
                                v.url?.let { put("u", it) }
                                put("t", v.cachedAtMs)
                            }
                        }
                    }
                }
                val encoded = json.encodeToString(JsonObject.serializer(), root)
                val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(cacheFile)) {
                    cacheFile.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    private fun resolveMotionArtworkHls(artist: String, album: String, title: String): String? {
        val catalogPageUrl = lookupCatalogAlbumUrl(artist = artist, album = album, title = title)
            ?: return null

        val htmlReq = Request.Builder()
            .url(catalogPageUrl)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        val html = okHttpClient.newCall(htmlReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string().orEmpty()
        }
        if (html.isBlank()) return null

        val hlsCandidates = MVOD_HLS_REGEX.findAll(html)
            .map { it.value.replace("\\u002F", "/").replace("\\/", "/") }
            .distinct()
            .toList()
        if (hlsCandidates.isEmpty()) return null
        if (hlsCandidates.size == 1) return hlsCandidates.first()

        // Prefer 1:1 square editorial motion loop over 3:4 portrait when both are present
        for (candidate in hlsCandidates) {
            val isSquare = inspectHlsIsSquare(candidate)
            if (isSquare == true) return candidate
        }
        return hlsCandidates.first()
    }

    private fun lookupCatalogAlbumUrl(artist: String, album: String, title: String): String? {
        val normArtist = normalizeToken(artist)
        val normAlbum = normalizeToken(album)
        val normTitle = normalizeToken(title)

        // 1. Direct album lookup when album metadata is available
        if (album.isNotBlank()) {
            val albumTerm = if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                "$artist $album"
            } else {
                album
            }
            val albumUrl = queryCatalogSearch(
                term = albumTerm,
                entity = "album",
                normArtist = normArtist,
                normTarget = normAlbum,
                fieldName = "collectionName"
            )
            if (albumUrl != null) return albumUrl
        }

        // 2. Track lookup -> collectionViewUrl (handles singles or tracks without album metadata)
        val songTerm = if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
            "$artist $title"
        } else {
            title
        }
        return queryCatalogSearch(
            term = songTerm,
            entity = "song",
            normArtist = normArtist,
            normTarget = normTitle,
            fieldName = "trackName"
        )
    }

    private fun queryCatalogSearch(
        term: String,
        entity: String,
        normArtist: String,
        normTarget: String,
        fieldName: String
    ): String? {
        if (term.isBlank()) return null
        val url = "https://itunes.apple.com/search?term=${Uri.encode(term)}&entity=$entity&limit=6"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "application/json")
            .get()
            .build()

        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string()?.takeIf { it.trimStart().startsWith("{") } ?: return@use null
                val root = json.parseToJsonElement(body).jsonObject
                val results = root["results"] as? JsonArray ?: return@use null

                results.mapNotNull { it as? JsonObject }
                    .mapNotNull { obj ->
                        val viewUrl = obj["collectionViewUrl"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("https://") }
                            ?: return@mapNotNull null
                        val rArtist = normalizeToken(obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val rTarget = normalizeToken(obj[fieldName]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val artistOk = normArtist.isBlank() ||
                            rArtist.contains(normArtist) ||
                            normArtist.contains(rArtist)
                        val targetOk = normTarget.isBlank() ||
                            rTarget.contains(normTarget) ||
                            normTarget.contains(rTarget)
                        if (!artistOk || !targetOk) return@mapNotNull null

                        var score = 0
                        if (rTarget == normTarget) score += 50 else score += 20
                        if (rArtist == normArtist) score += 40 else score += 15
                        score to viewUrl
                    }
                    .maxByOrNull { it.first }
                    ?.second
            }
        }.getOrNull()
    }

    private fun inspectHlsIsSquare(hlsUrl: String): Boolean? {
        val req = Request.Builder()
            .url(hlsUrl)
            .header("User-Agent", DESKTOP_UA)
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val playlist = resp.body?.string().orEmpty()
                val match = HLS_RESOLUTION_REGEX.find(playlist) ?: return@use null
                val w = match.groupValues[1].toIntOrNull() ?: return@use null
                val h = match.groupValues[2].toIntOrNull() ?: return@use null
                w > 0 && h > 0 && kotlin.math.abs(w - h) <= 32
            }
        }.getOrNull()
    }

    private fun buildCacheKey(artist: String, album: String, title: String): String {
        val primary = if (album.isNotBlank()) "alb:${normalizeToken(album)}" else "trk:${normalizeToken(title)}"
        return "${normalizeToken(artist)}|$primary"
    }

    private fun normalizeToken(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanQuery(raw: String): String {
        return raw
            .replace(Regex("""\s*\([^)]*(official|audio|video|lyric|hd|4k|remaster|explicit|deluxe)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[[^\]]*(official|audio|video|lyric|hd|4k|remaster|explicit|deluxe)[^\]]*\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*(feat\.|ft\.)\s+.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    companion object {
        private const val POSITIVE_TTL_MS = 14L * 24L * 60L * 60L * 1000L // 14 days
        private const val NEGATIVE_TTL_MS = 7L * 24L * 60L * 60L * 1000L  // 7 days
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val MVOD_HLS_REGEX = Regex(
            """https://mvod\.itunes\.apple\.com/[^\s"'<>\\]+?\.m3u8""",
            RegexOption.IGNORE_CASE
        )
        private val HLS_RESOLUTION_REGEX = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
    }
}
