package com.amil.treblewave.data.remote

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Rich visual assets for an Artist page fetched from Apple Music's public catalog:
 * - [portraitUrl]: High-resolution official artist portrait (`circleArtwork`)
 * - [logoUrl]: Transparent official artist wordmark PNG (`artistLogo`)
 * - [logoAspectRatio]: Natural `width / height` ratio of [logoUrl]
 * - [squareVideoUrl]: Looping 1:1 square artist motion video HLS `.m3u8` (`motionArtistSquare1x1`)
 * - [wideVideoUrl]: Looping 16:9 artist motion video HLS `.m3u8` (`motionArtistFullscreen16x9`)
 * - [accentHex]: 6-char hex background color extracted from Apple Music metadata (optional)
 */
data class ArtistMediaAssets(
    val portraitUrl: String? = null,
    val logoUrl: String? = null,
    val logoAspectRatio: Float? = null,
    val squareVideoUrl: String? = null,
    val wideVideoUrl: String? = null,
    val accentHex: String? = null
) {
    val preferredLoopingVideoUrl: String?
        get() = squareVideoUrl ?: wideVideoUrl

    val hasAnyAsset: Boolean
        get() = !portraitUrl.isNullOrBlank() ||
            !logoUrl.isNullOrBlank() ||
            !preferredLoopingVideoUrl.isNullOrBlank()
}

/**
 * Fetches and caches official Apple Music Artist visual assets:
 * 1. Official transparent Artist Logos (`artistLogo`)
 * 2. Official looping Artist motion videos (`motionArtistSquare1x1` / `motionArtistFullscreen16x9`)
 * 3. Official Artist portraits (`circleArtwork`) for Listening Stats & Artist fallbacks
 *
 * Uses in-memory + persistent SharedPreferences caching with 14-day TTL for hits and
 * short 20-minute TTL for misses, plus in-flight request deduplication.
 */
class ArtistMediaFetcher(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ArtistMediaAssets>>()

    private data class CacheEntry(
        val assets: ArtistMediaAssets,
        val timestampMs: Long
    )

    fun getCached(artistName: String): ArtistMediaAssets? {
        val key = buildCacheKey(artistName)
        if (key.isEmpty()) return null
        val now = System.currentTimeMillis()
        memoryCache[key]?.let { entry ->
            if (!isExpired(entry, now)) return entry.assets
        }
        val disk = readFromDisk(key, now) ?: return null
        memoryCache[key] = disk
        return disk.assets
    }

    suspend fun fetchArtistMedia(artistName: String): ArtistMediaAssets {
        val cleaned = cleanArtistQuery(artistName)
        val key = buildCacheKey(cleaned)
        if (key.isEmpty()) return ArtistMediaAssets()

        val now = System.currentTimeMillis()
        memoryCache[key]?.let { cached ->
            if (!isExpired(cached, now)) return cached.assets
        }
        readFromDisk(key, now)?.let { disk ->
            memoryCache[key] = disk
            return disk.assets
        }

        val existing = inFlight[key]
        if (existing != null) {
            return existing.await()
        }

        val deferred = CompletableDeferred<ArtistMediaAssets>()
        val previous = inFlight.putIfAbsent(key, deferred)
        if (previous != null) {
            return previous.await()
        }

        return try {
            val resolved = withContext(Dispatchers.IO) {
                resolveArtistMediaNetwork(cleaned)
            }
            val entry = CacheEntry(resolved, System.currentTimeMillis())
            memoryCache[key] = entry
            writeToDisk(key, entry)
            deferred.complete(resolved)
            resolved
        } catch (_: Throwable) {
            val empty = ArtistMediaAssets()
            deferred.complete(empty)
            empty
        } finally {
            inFlight.remove(key, deferred)
        }
    }

    private fun resolveArtistMediaNetwork(artistName: String): ArtistMediaAssets {
        val deviceCountry = Locale.getDefault().country
            .lowercase(Locale.US)
            .takeIf { it.length == 2 && it.all { ch -> ch in 'a'..'z' } }
        val storefronts = buildList {
            add("us")
            if (deviceCountry != null && deviceCountry != "us") {
                add(deviceCountry)
            }
        }

        val targetNorm = normalizeForMatch(artistName)
        if (targetNorm.isEmpty()) return ArtistMediaAssets()

        var bestFallback = ArtistMediaAssets()
        val visitedUrls = HashSet<String>()

        for (storefront in storefronts) {
            val candidates = searchArtistCandidates(artistName, storefront)
            if (candidates.isEmpty()) continue

            val scored = candidates.mapIndexedNotNull { index, candidate ->
                val score = scoreArtistMatch(targetNorm, artistName, candidate.name, index)
                if (score >= MIN_MATCH_SCORE) candidate to score else null
            }.sortedByDescending { it.second }

            // Scan top 2 exact/strong matching artist pages in case an artist has duplicate catalog entries
            for ((candidate, _) in scored.take(2)) {
                val pageUrl = candidate.linkUrl.substringBefore("?").trim()
                if (pageUrl.isEmpty() || !visitedUrls.add(pageUrl)) continue

                val html = fetchPageHtml(pageUrl) ?: continue
                val parsed = parseArtistPageAssets(html)
                if (!parsed.logoUrl.isNullOrBlank() && !parsed.preferredLoopingVideoUrl.isNullOrBlank()) {
                    return parsed
                }
                bestFallback = mergeAssets(bestFallback, parsed)
                // If we already found a logo or looping video plus portrait on the primary match, stop early
                if (!bestFallback.portraitUrl.isNullOrBlank() &&
                    (!bestFallback.logoUrl.isNullOrBlank() || !bestFallback.preferredLoopingVideoUrl.isNullOrBlank())
                ) {
                    return bestFallback
                }
            }
            if (bestFallback.hasAnyAsset && storefront == "us") {
                // US storefront already yielded official assets; no need for extra regional request
                break
            }
        }

        return bestFallback
    }

    private fun mergeAssets(primary: ArtistMediaAssets, secondary: ArtistMediaAssets): ArtistMediaAssets {
        return ArtistMediaAssets(
            portraitUrl = primary.portraitUrl ?: secondary.portraitUrl,
            logoUrl = primary.logoUrl ?: secondary.logoUrl,
            logoAspectRatio = primary.logoAspectRatio ?: secondary.logoAspectRatio,
            squareVideoUrl = primary.squareVideoUrl ?: secondary.squareVideoUrl,
            wideVideoUrl = primary.wideVideoUrl ?: secondary.wideVideoUrl,
            accentHex = primary.accentHex ?: secondary.accentHex
        )
    }

    private data class ItunesArtistCandidate(
        val name: String,
        val linkUrl: String
    )

    private fun searchArtistCandidates(artistName: String, storefront: String): List<ItunesArtistCandidate> {
        return runCatching {
            val encoded = URLEncoder.encode(artistName, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&entity=musicArtist&limit=6&country=${storefront.uppercase(Locale.US)}"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", SAFARI_UA)
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()
                val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("artistName").trim()
                        val link = obj.optString("artistLinkUrl").trim()
                        if (name.isNotEmpty() && link.startsWith("https://music.apple.com/")) {
                            add(ItunesArtistCandidate(name = name, linkUrl = link))
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun scoreArtistMatch(
        targetNorm: String,
        targetRaw: String,
        candidateRaw: String,
        rankIndex: Int
    ): Int {
        val candNorm = normalizeForMatch(candidateRaw)
        if (candNorm.isEmpty()) return 0
        val rankBonus = (6 - rankIndex).coerceAtLeast(0)
        return when {
            candidateRaw.equals(targetRaw, ignoreCase = true) -> 100 + rankBonus
            candNorm == targetNorm -> 95 + rankBonus
            candNorm.replace(" ", "") == targetNorm.replace(" ", "") -> 90 + rankBonus
            // Allow leading "the " difference (e.g. "Weeknd" vs "The Weeknd")
            candNorm.removePrefix("the ").trim() == targetNorm.removePrefix("the ").trim() -> 85 + rankBonus
            else -> 0
        }
    }

    private fun fetchPageHtml(url: String): String? {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", SAFARI_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun parseArtistPageAssets(html: String): ArtistMediaAssets {
        // 1. Official transparent Artist Logo (wordmark PNG)
        val logoBlock = extractJsonObjectAfterKey(html, "\"artistLogo\"")
        val logoDict = logoBlock?.let { extractJsonObjectAfterKey(it, "\"dictionary\"") } ?: logoBlock
        var logoUrl: String? = null
        var logoAspectRatio: Float? = null
        if (logoDict != null) {
            val template = extractJsonString(logoDict, "url")
            val width = extractJsonInt(logoDict, "width")
            val height = extractJsonInt(logoDict, "height")
            val cropStyle = logoBlock?.let { extractJsonString(it, "cropStyle") }
                ?.takeIf { it.isNotBlank() }
                ?: "bb"
            if (!template.isNullOrBlank()) {
                val targetW = 1200
                val targetH = if (width != null && height != null && width > 0 && height > 0) {
                    logoAspectRatio = (width.toFloat() / height.toFloat()).coerceIn(0.6f, 10f)
                    ((targetW.toLong() * height.toLong()) / width.toLong()).toInt().coerceIn(160, 900)
                } else {
                    600
                }
                logoUrl = resolveArtworkTemplate(
                    template = template,
                    width = targetW,
                    height = targetH,
                    cropStyle = cropStyle,
                    format = "png"
                )
            }
        }

        // 2. Official high-resolution Artist Portrait (`circleArtwork`, fallback `editorialArtwork`)
        val portraitBlock = extractJsonObjectAfterKey(html, "\"circleArtwork\"")
            ?: extractJsonObjectAfterKey(html, "\"avatarArtwork\"")
        val portraitDict = portraitBlock?.let { extractJsonObjectAfterKey(it, "\"dictionary\"") } ?: portraitBlock
        val portraitUrl = portraitDict?.let { dict ->
            val template = extractJsonString(dict, "url")
            if (!template.isNullOrBlank()) {
                resolveArtworkTemplate(
                    template = template,
                    width = 800,
                    height = 800,
                    cropStyle = "cc",
                    format = "jpg"
                )
            } else {
                null
            }
        }
        val portraitBgHex = portraitDict?.let { extractJsonString(it, "bgColor") }
            ?.takeIf { it.length == 6 }

        // 3. Official looping Artist Motion Video (`motionArtistSquare1x1` & `motionArtistFullscreen16x9`)
        val squareBlock = extractJsonObjectAfterKey(html, "\"motionArtistSquare1x1\"")
        val squareVideoUrl = squareBlock?.let { extractM3u8Url(it) }
        val squareBgHex = squareBlock?.let { extractJsonString(it, "bgColor") }
            ?.takeIf { it.length == 6 }

        val wideBlock = extractJsonObjectAfterKey(html, "\"motionArtistFullscreen16x9\"")
            ?: extractJsonObjectAfterKey(html, "\"motionArtistWide16x9\"")
        val wideVideoUrl = wideBlock?.let { extractM3u8Url(it) }
        val wideBgHex = wideBlock?.let { extractJsonString(it, "bgColor") }
            ?.takeIf { it.length == 6 }

        return ArtistMediaAssets(
            portraitUrl = portraitUrl,
            logoUrl = logoUrl,
            logoAspectRatio = logoAspectRatio,
            squareVideoUrl = squareVideoUrl,
            wideVideoUrl = wideVideoUrl,
            accentHex = squareBgHex ?: wideBgHex ?: portraitBgHex
        )
    }

    private fun extractM3u8Url(block: String): String? {
        val raw = extractJsonString(block, "video")
            ?: M3U8_REGEX.find(block)?.value
            ?: return null
        val unescaped = raw.replace("\\/", "/").trim()
        return unescaped.takeIf {
            it.startsWith("https://") && it.contains(".m3u8", ignoreCase = true)
        }
    }

    private fun resolveArtworkTemplate(
        template: String,
        width: Int,
        height: Int,
        cropStyle: String,
        format: String
    ): String {
        val clean = template.replace("\\/", "/").trim()
        return clean
            .replace("{w}", width.toString())
            .replace("{h}", height.toString())
            .replace("{c}", cropStyle)
            .replace("{f}", format)
    }

    /**
     * Finds the balanced JSON `{ ... }` object immediately following `"key":` in the serialized
     * Apple Music page payload without allocating a full HTML/JSON DOM tree.
     */
    private fun extractJsonObjectAfterKey(source: String, quotedKey: String): String? {
        var searchFrom = 0
        while (searchFrom < source.length) {
            val keyIdx = source.indexOf(quotedKey, searchFrom)
            if (keyIdx < 0) return null
            var i = keyIdx + quotedKey.length
            while (i < source.length && (source[i] == ' ' || source[i] == '\t' || source[i] == '\n' || source[i] == '\r')) {
                i++
            }
            if (i >= source.length || source[i] != ':') {
                searchFrom = keyIdx + quotedKey.length
                continue
            }
            i++
            while (i < source.length && (source[i] == ' ' || source[i] == '\t' || source[i] == '\n' || source[i] == '\r')) {
                i++
            }
            if (i >= source.length || source[i] != '{') {
                searchFrom = keyIdx + quotedKey.length
                continue
            }
            val start = i
            var depth = 0
            var inString = false
            var escaped = false
            val limit = (start + 16_000).coerceAtMost(source.length)
            while (i < limit) {
                val ch = source[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                return source.substring(start, i + 1)
                            }
                        }
                    }
                }
                i++
            }
            searchFrom = keyIdx + quotedKey.length
        }
        return null
    }

    private fun extractJsonString(jsonBlock: String, key: String): String? {
        val pattern = "\"$key\":\""
        val start = jsonBlock.indexOf(pattern)
        if (start < 0) return null
        val sb = StringBuilder()
        var i = start + pattern.length
        var escaped = false
        while (i < jsonBlock.length) {
            val ch = jsonBlock[i]
            if (escaped) {
                sb.append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                return sb.toString()
            } else {
                sb.append(ch)
            }
            i++
        }
        return null
    }

    private fun extractJsonInt(jsonBlock: String, key: String): Int? {
        val regex = Regex("\"$key\"\\s*:\\s*(\\d+)")
        return regex.find(jsonBlock)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun cleanArtistQuery(raw: String): String {
        return raw
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun normalizeForMatch(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('ı', 'i')
            .replace('İ', 'i')
        return decomposed
            .lowercase(Locale.ROOT)
            .replace('&', ' ')
            .replace(Regex("""[^a-z0-9\u0400-\u04ff\u3040-\u30ff\u4e00-\u9fff]+"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun buildCacheKey(artistName: String): String {
        val norm = normalizeForMatch(artistName)
        return if (norm.isEmpty()) "" else "v${CACHE_VERSION}_$norm"
    }

    private fun isExpired(entry: CacheEntry, nowMs: Long): Boolean {
        val ttl = if (entry.assets.hasAnyAsset) HIT_TTL_MS else MISS_TTL_MS
        return (nowMs - entry.timestampMs) > ttl
    }

    private fun readFromDisk(key: String, nowMs: Long): CacheEntry? {
        val raw = prefs.getString(key, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val ts = obj.optLong("ts", 0L)
            if (ts <= 0L) return null
            val assets = ArtistMediaAssets(
                portraitUrl = obj.optString("portrait").takeIf { it.isNotBlank() },
                logoUrl = obj.optString("logo").takeIf { it.isNotBlank() },
                logoAspectRatio = if (obj.has("logoAr")) obj.optDouble("logoAr", 0.0).toFloat().takeIf { it > 0f } else null,
                squareVideoUrl = obj.optString("sqVid").takeIf { it.isNotBlank() },
                wideVideoUrl = obj.optString("wideVid").takeIf { it.isNotBlank() },
                accentHex = obj.optString("accent").takeIf { it.isNotBlank() }
            )
            val entry = CacheEntry(assets, ts)
            if (isExpired(entry, nowMs)) null else entry
        }.getOrNull()
    }

    private fun writeToDisk(key: String, entry: CacheEntry) {
        runCatching {
            val obj = JSONObject().apply {
                put("ts", entry.timestampMs)
                entry.assets.portraitUrl?.let { put("portrait", it) }
                entry.assets.logoUrl?.let { put("logo", it) }
                entry.assets.logoAspectRatio?.let { put("logoAr", it.toDouble()) }
                entry.assets.squareVideoUrl?.let { put("sqVid", it) }
                entry.assets.wideVideoUrl?.let { put("wideVid", it) }
                entry.assets.accentHex?.let { put("accent", it) }
            }
            prefs.edit().putString(key, obj.toString()).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "treblewave_artist_media_cache"
        private const val CACHE_VERSION = 1
        private const val MIN_MATCH_SCORE = 85
        private const val HIT_TTL_MS = 14L * 24L * 60L * 60L * 1000L // 14 days
        private const val MISS_TTL_MS = 20L * 60L * 1000L            // 20 minutes
        private const val SAFARI_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.6 Safari/605.1.15"
        private val M3U8_REGEX = Regex("""https://mvod\.itunes\.apple\.com/[^"\\]+\.m3u8""")
    }
}
