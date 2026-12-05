package com.amil.treblewave.data.remote

import android.net.Uri
import android.text.Html
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream

/**
 * Multi-provider lyrics resolver supporting:
 * - **Auto** (tries best available providers in priority order with strict validation & fallback)
 * - **LRCLIB** (synced LRC + plain lyrics)
 * - **YouTube Music** (InnerTube `/next` -> `MPLYt_...` `/browse`)
 * - **Genius** (public search API + balanced `<div>` lyrics container extraction)
 * - **Musixmatch** (public desktop token + synced subtitles / plain lyrics)
 * - **LyricFind** (YouTube Music LyricFind source + public lookup fallback)
 *
 * Every response is validated for HTTP success, expected Content-Type, clean UTF-8 / gzip decoding,
 * and strict lyrics sanity (rejecting HTML, JS, Cloudflare challenges, JSON dumps, and garbled binary noise).
 */
class LyricsFetcher(
    private val okHttpClient: OkHttpClient,
    private val innerTubeClient: InnerTubeClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val musixmatchToken = AtomicReference<String?>(null)

    suspend fun fetchLyrics(
        track: Track,
        preferredProvider: LyricsProvider,
        allowFallback: Boolean = true
    ): TrackLyrics = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = cleanQueryText(track.cleanArtist)
        val orderedProviders = buildProviderOrder(preferredProvider, allowFallback)

        var bestFallback: TrackLyrics? = null
        for (provider in orderedProviders) {
            val rawResult = runCatching {
                when (provider) {
                    LyricsProvider.AUTO -> null
                    LyricsProvider.LRCLIB -> fetchFromLrcLib(track)
                    LyricsProvider.YOUTUBE_MUSIC -> fetchFromYouTubeMusic(track)
                    LyricsProvider.GENIUS -> fetchFromGenius(track.videoId, cleanTitle, cleanArtist)
                    LyricsProvider.MUSIXMATCH -> fetchFromMusixmatch(track, cleanTitle, cleanArtist)
                    LyricsProvider.LYRICFIND -> fetchFromLyricFind(track, cleanTitle, cleanArtist)
                }
            }.getOrNull()

            val result = rawResult?.let(::sanitizeAndValidateTrackLyrics)
            if (result != null && !result.isEmpty) {
                // If the user explicitly selected this concrete provider, return it immediately
                if (preferredProvider != LyricsProvider.AUTO && provider == preferredProvider) {
                    return@withContext result
                }
                // In Auto mode or fallback, immediately return synced lyrics; otherwise hold best plain
                if (result.hasSyncedLyrics) {
                    return@withContext result
                }
                if (bestFallback == null) {
                    bestFallback = result
                }
            }
        }

        bestFallback ?: TrackLyrics(videoId = track.videoId)
    }

    private fun buildProviderOrder(
        preferred: LyricsProvider,
        allowFallback: Boolean
    ): List<LyricsProvider> {
        val defaultOrder = listOf(
            LyricsProvider.LRCLIB,
            LyricsProvider.MUSIXMATCH,
            LyricsProvider.YOUTUBE_MUSIC,
            LyricsProvider.GENIUS,
            LyricsProvider.LYRICFIND
        )
        if (preferred == LyricsProvider.AUTO) {
            return defaultOrder
        }
        return if (allowFallback) {
            listOf(preferred) + defaultOrder.filter { it != preferred }
        } else {
            listOf(preferred)
        }
    }

    private suspend fun fetchFromLrcLib(track: Track): TrackLyrics? {
        val lrcPair = innerTubeClient.fetchLrcLibLyrics(
            trackTitle = track.title,
            artistName = track.cleanArtist,
            durationSeconds = track.durationSeconds
        ) ?: return null
        val synced = InnerTubeParser.parseLrcSyncedLyrics(lrcPair.first)
        val plain = lrcPair.second?.takeIf { it.isNotBlank() }
            ?: synced.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text }
        if (synced.isEmpty() && plain.isNullOrBlank()) return null
        return TrackLyrics(
            videoId = track.videoId,
            syncedLines = synced,
            plainLyrics = plain,
            source = "Source: LRCLIB"
        )
    }

    private suspend fun fetchFromYouTubeMusic(track: Track): TrackLyrics? {
        if (track.isLocalFile) return null
        val nextRoot = innerTubeClient.next(
            videoId = track.videoId,
            playlistId = "RDAMVM${track.videoId}",
            includeAuth = false
        )
        val nextData = InnerTubeParser.parseNextResponse(
            root = nextRoot,
            excludeVideoId = track.videoId
        )
        val lyricsBrowseId = nextData.lyricsBrowseId ?: return null
        val browseRoot = innerTubeClient.browse(
            browseId = lyricsBrowseId,
            includeAuth = false
        )
        val ytmPair = InnerTubeParser.parseLyricsBrowse(browseRoot) ?: return null
        val plain = ytmPair.first.takeIf { it.isNotBlank() } ?: return null
        return TrackLyrics(
            videoId = track.videoId,
            syncedLines = emptyList(),
            plainLyrics = plain,
            source = ytmPair.second?.takeIf { it.isNotBlank() } ?: "Source: YouTube Music"
        )
    }

    private fun fetchFromGenius(
        videoId: String,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val query = Uri.encode("$title $artist".trim())
        val searchUrl = "https://genius.com/api/search/song?q=$query&per_page=5"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        val songUrl = okHttpClient.newCall(searchReq).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = "application/json")
                ?: return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return null
            val hits = root["response"]?.jsonObject
                ?.get("sections")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("hits")?.jsonArray
                ?: return null

            val normTitle = normalizeMatchToken(title)
            val normArtist = normalizeMatchToken(artist)
            hits.firstNotNullOfOrNull { hit ->
                val resultObj = hit.jsonObject["result"]?.jsonObject ?: return@firstNotNullOfOrNull null
                val url = resultObj["url"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.startsWith("https://genius.com/") }
                    ?: return@firstNotNullOfOrNull null
                val hitTitle = normalizeMatchToken(resultObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
                val hitArtist = normalizeMatchToken(
                    resultObj["artist_names"]?.jsonPrimitive?.contentOrNull
                        ?: resultObj["primary_artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                )
                val titleOk = normTitle.isBlank() ||
                    hitTitle.contains(normTitle) ||
                    normTitle.contains(hitTitle)
                val artistOk = normArtist.isBlank() ||
                    artist.equals("Unknown Artist", ignoreCase = true) ||
                    hitArtist.contains(normArtist) ||
                    normArtist.contains(hitArtist)
                if (titleOk && artistOk) url else null
            }
        } ?: return null

        val pageReq = Request.Builder()
            .url(songUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        val html = okHttpClient.newCall(pageReq).execute().use { resp ->
            readDecodedTextResponse(resp, expectedContentTypePrefix = "text/html")
        } ?: return null

        if (isChallengeOrErrorPage(html)) return null

        val chunks = extractGeniusLyricsContainers(html)
        if (chunks.isEmpty()) return null

        val extracted = buildString {
            for (rawHtmlChunk in chunks) {
                val cleaned = rawHtmlChunk
                    .replace(SCRIPT_OR_STYLE_BLOCK_REGEX, "")
                    .replace(GENIUS_EXCLUDED_DIV_REGEX, "")
                    .replace(HTML_BR_REGEX, "\n")
                    .replace(HTML_BLOCK_END_REGEX, "\n")
                    .replace(HTML_TAG_REGEX, "")
                val decoded = decodeHtmlEntities(cleaned)
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .lines()
                    .map { it.trimEnd() }
                    .joinToString("\n")
                    .replace(Regex("""\n{3,}"""), "\n\n")
                    .trim()
                if (decoded.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append(decoded)
                }
            }
        }.trim()

        if (!isValidLyricsText(extracted)) return null
        return TrackLyrics(
            videoId = videoId,
            syncedLines = emptyList(),
            plainLyrics = extracted,
            source = "Source: Genius"
        )
    }

    /**
     * Extracts all `<div ... data-lyrics-container="true" ...>...</div>` blocks using balanced
     * tag depth tracking so nested `<div>` elements (headers, contributor bars, annotations)
     * never truncate or corrupt extracted lyrics.
     */
    private fun extractGeniusLyricsContainers(html: String): List<String> {
        val results = mutableListOf<String>()
        var searchIndex = 0
        while (searchIndex < html.length) {
            val startMatch = GENIUS_CONTAINER_OPEN_REGEX.find(html, searchIndex) ?: break
            val contentStart = startMatch.range.last + 1
            var depth = 1
            var cursor = contentStart
            while (cursor < html.length && depth > 0) {
                val nextTag = DIV_TAG_TOKEN_REGEX.find(html, cursor) ?: break
                val tagText = nextTag.value
                if (tagText.startsWith("</", ignoreCase = true)) {
                    depth--
                    if (depth == 0) {
                        results.add(html.substring(contentStart, nextTag.range.first))
                        cursor = nextTag.range.last + 1
                        break
                    }
                } else if (!tagText.endsWith("/>")) {
                    depth++
                }
                cursor = nextTag.range.last + 1
            }
            searchIndex = cursor.coerceAtLeast(contentStart)
        }
        return results
    }

    private fun fetchFromMusixmatch(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val token = getOrFetchMusixmatchToken() ?: return null
        val url = "https://apic-desktop.musixmatch.com/ws/1.1/macro.subtitles.get" +
            "?format=json&namespace=lyrics_richsynched&subtitle_format=lrc&app_id=web-desktop-app-v1.0" +
            "&usertoken=${Uri.encode(token)}" +
            "&q_track=${Uri.encode(title)}" +
            "&q_artist=${Uri.encode(artist)}" +
            (track.durationSeconds?.takeIf { it > 0 }?.let { "&f_subtitle_length=$it" }.orEmpty())

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .header("Cookie", "x-mxm-user-id=")
            .get()
            .build()

        return okHttpClient.newCall(req).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return null
            val trimmed = body.trimStart()
            if (!trimmed.startsWith("{")) return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val statusCode = root["message"]?.jsonObject
                ?.get("header")?.jsonObject
                ?.get("status_code")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            if (statusCode == 401 || statusCode == 402) {
                musixmatchToken.set(null)
                return null
            }

            val macroCalls = root["message"]?.jsonObject
                ?.get("body")?.jsonObject
                ?.get("macro_calls")?.jsonObject
                ?: return null

            val subtitleBody = macroCalls["track.subtitles.get"]?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("body")?.jsonObject
                ?.get("subtitle_list")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("subtitle")?.jsonObject
                ?.get("subtitle_body")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }

            val plainBody = macroCalls["track.lyrics.get"]?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("body")?.jsonObject
                ?.get("lyrics")?.jsonObject
                ?.get("lyrics_body")?.jsonPrimitive?.contentOrNull
                ?.substringBefore("******* This Lyrics is NOT for Commercial use")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            val synced = InnerTubeParser.parseLrcSyncedLyrics(subtitleBody)
            val effectivePlain = plainBody
                ?: synced.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text }

            if (synced.isEmpty() && effectivePlain.isNullOrBlank()) return null
            TrackLyrics(
                videoId = track.videoId,
                syncedLines = synced,
                plainLyrics = effectivePlain,
                source = "Source: Musixmatch"
            )
        }
    }

    private fun getOrFetchMusixmatchToken(): String? {
        musixmatchToken.get()?.takeIf { it.isNotBlank() }?.let { return it }
        val req = Request.Builder()
            .url("https://apic-desktop.musixmatch.com/ws/1.1/token.get?app_id=web-desktop-app-v1.0")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return null
                if (!body.trimStart().startsWith("{")) return null
                val root = json.parseToJsonElement(body).jsonObject
                val token = root["message"]?.jsonObject
                    ?.get("body")?.jsonObject
                    ?.get("user_token")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() && !it.contains("UpgradeOnly", ignoreCase = true) }
                if (token != null) {
                    musixmatchToken.set(token)
                }
                token
            }
        }.getOrNull()
    }

    private suspend fun fetchFromLyricFind(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        // 1. Check YouTube Music lyrics first when its official source is LyricFind
        val ytm = runCatching { fetchFromYouTubeMusic(track) }.getOrNull()
        if (ytm != null && !ytm.isEmpty && ytm.source?.contains("LyricFind", ignoreCase = true) == true) {
            return ytm
        }

        // 2. Public lyrics.ovh / LyricFind-indexed catalog lookup
        if (title.isNotBlank() && artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
            val url = "https://api.lyrics.ovh/v1/${Uri.encode(artist)}/${Uri.encode(title)}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            val plain = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    val body = readDecodedTextResponse(resp, expectedContentTypePrefix = "application/json")
                        ?: return@use null
                    val root = json.parseToJsonElement(body).jsonObject
                    root["lyrics"]?.jsonPrimitive?.contentOrNull
                        ?.replace("\r\n", "\n")
                        ?.replace(Regex("""\n{3,}"""), "\n\n")
                        ?.trim()
                        ?.takeIf { isValidLyricsText(it) }
                }
            }.getOrNull()

            if (!plain.isNullOrBlank()) {
                return TrackLyrics(
                    videoId = track.videoId,
                    syncedLines = emptyList(),
                    plainLyrics = plain,
                    source = "Source: LyricFind"
                )
            }
        }

        return ytm
    }

    /**
     * Safely decodes an OkHttp [Response] into a UTF-8 string:
     * - Verifies `response.isSuccessful`
     * - Verifies expected `Content-Type` when provided (rejecting unexpected HTML/binary pages)
     * - Transparently handles gzip/deflate decompression if a server still sends a `Content-Encoding` header
     * - Rejects unsupported binary/brotli streams instead of decoding compressed bytes into gibberish
     */
    private fun readDecodedTextResponse(
        response: Response,
        expectedContentTypePrefix: String?
    ): String? {
        if (!response.isSuccessful) return null
        val contentType = response.header("Content-Type")?.lowercase().orEmpty()
        if (!expectedContentTypePrefix.isNullOrBlank() &&
            contentType.isNotBlank() &&
            !contentType.contains(expectedContentTypePrefix, ignoreCase = true)
        ) {
            return null
        }
        val encoding = response.header("Content-Encoding")?.trim()?.lowercase().orEmpty()
        val rawBytes = response.body?.bytes() ?: return null
        if (rawBytes.isEmpty()) return null

        val decodedBytes = when {
            encoding.isEmpty() || encoding == "identity" -> {
                // Guard against raw gzip magic bytes (0x1F 0x8B) even if header was stripped
                if (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte()) {
                    runCatching { GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() } }
                        .getOrNull() ?: return null
                } else {
                    rawBytes
                }
            }
            encoding == "gzip" -> runCatching {
                GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
            }.getOrNull() ?: return null
            encoding == "deflate" -> runCatching {
                InflaterInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
            }.getOrNull() ?: return null
            else -> {
                // Reject br / zstd / unknown compressed streams rather than rendering binary gibberish
                return null
            }
        }

        val charset: Charset = response.body?.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        return runCatching { String(decodedBytes, charset) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private fun sanitizeAndValidateTrackLyrics(candidate: TrackLyrics): TrackLyrics? {
        val validSynced = candidate.syncedLines.filter { line ->
            val t = line.text.trim()
            t.isEmpty() || !containsGarbageOrMarkup(t)
        }
        val syncedCombined = validSynced.joinToString("\n") { it.text }.trim()
        val syncedOk = validSynced.size >= 2 && isValidLyricsText(syncedCombined)

        val cleanPlain = candidate.plainLyrics?.trim()?.takeIf { isValidLyricsText(it) }
        val finalSynced = if (syncedOk) validSynced else emptyList()
        val finalPlain = cleanPlain ?: if (syncedOk) syncedCombined else null

        if (finalSynced.isEmpty() && finalPlain.isNullOrBlank()) return null
        return candidate.copy(
            syncedLines = finalSynced,
            plainLyrics = finalPlain
        )
    }

    private fun isChallengeOrErrorPage(html: String): Boolean {
        val head = html.take(4096).lowercase()
        return head.contains("just a moment...") ||
            head.contains("cf-browser-verification") ||
            head.contains("checking your browser") ||
            head.contains("attention required") ||
            head.contains("captcha")
    }

    private fun containsGarbageOrMarkup(text: String): Boolean {
        val lower = text.lowercase()
        if (lower.contains("<html") ||
            lower.contains("<!doctype") ||
            lower.contains("<script") ||
            lower.contains("</script>") ||
            lower.contains("<style") ||
            lower.contains("<head>") ||
            lower.contains("just a moment...") ||
            lower.contains("cf-browser-verification") ||
            lower.contains("window.__") ||
            lower.contains("function(") ||
            lower.contains("{\"message\":") ||
            lower.contains("{\"error\":")
        ) {
            return true
        }
        return false
    }

    /**
     * Strict sanity validator for lyrics text:
     * - Rejects blank or tiny strings (< 16 chars)
     * - Rejects HTML/JS/JSON/Cloudflare fragments
     * - Rejects garbled binary / gzip noise (replacement chars `\uFFFD`, control chars, or low letter ratio)
     */
    internal fun isValidLyricsText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 16) return false
        if (containsGarbageOrMarkup(trimmed)) return false

        var replacementCount = 0
        var controlCount = 0
        var letterOrDigitCount = 0
        var nonWhitespaceCount = 0

        for (ch in trimmed) {
            if (ch == '\uFFFD') {
                replacementCount++
            }
            if (!ch.isWhitespace()) {
                nonWhitespaceCount++
                if (ch.isLetterOrDigit()) {
                    letterOrDigitCount++
                } else if (ch.code < 0x20 || ch.code in 0x7F..0x9F) {
                    controlCount++
                }
            }
        }

        if (nonWhitespaceCount == 0) return false
        val badRatio = (replacementCount + controlCount).toFloat() / nonWhitespaceCount.toFloat()
        if (replacementCount >= 3 || badRatio > 0.02f) return false

        val alnumRatio = letterOrDigitCount.toFloat() / nonWhitespaceCount.toFloat()
        if (alnumRatio < 0.45f) return false

        return true
    }

    private fun normalizeMatchToken(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanQueryText(raw: String): String {
        return raw
            .replace(Regex("""\s*\([^)]*(official|audio|video|lyric|hd|4k|remaster|explicit)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[[^\]]*(official|audio|video|lyric|hd|4k|remaster|explicit)[^\]]*\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*(feat\.|ft\.)\s+.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        return runCatching {
            Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString()
        }.getOrDefault(input)
    }

    companion object {
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val GENIUS_CONTAINER_OPEN_REGEX = Regex(
            """<div\b[^>]*data-lyrics-container="true"[^>]*>""",
            RegexOption.IGNORE_CASE
        )
        private val DIV_TAG_TOKEN_REGEX = Regex(
            """</?div\b[^>]*>""",
            RegexOption.IGNORE_CASE
        )
        private val SCRIPT_OR_STYLE_BLOCK_REGEX = Regex(
            """<(script|style)\b[^>]*>.*?</\1>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val GENIUS_EXCLUDED_DIV_REGEX = Regex(
            """<div\b[^>]*data-exclude-from-selection="true"[^>]*>.*?</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val HTML_BR_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
        private val HTML_BLOCK_END_REGEX = Regex("""</(p|div|li|h[1-6])>""", RegexOption.IGNORE_CASE)
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    }
}
