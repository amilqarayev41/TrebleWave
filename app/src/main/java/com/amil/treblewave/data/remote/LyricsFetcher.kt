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
import java.util.concurrent.atomic.AtomicReference

/**
 * Multi-provider lyrics resolver supporting:
 * - **LRCLIB** (synced LRC + plain lyrics)
 * - **LyricFind** (public lookup / fallback)
 * - **Genius** (public search API + lyrics container extraction)
 * - **Musixmatch** (public desktop token + synced subtitles / plain lyrics)
 * - **YouTube Music** (InnerTube `/next` -> `MPLYt_...` `/browse`)
 *
 * Always attempts the user's preferred [LyricsProvider] first, then falls back cleanly
 * to secondary providers if the chosen provider has no match for the track.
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
        preferredProvider: LyricsProvider
    ): TrackLyrics = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = cleanQueryText(track.cleanArtist)
        val orderedProviders = buildProviderOrder(preferredProvider)

        var bestFallback: TrackLyrics? = null
        for (provider in orderedProviders) {
            val result = runCatching {
                when (provider) {
                    LyricsProvider.LRCLIB -> fetchFromLrcLib(track)
                    LyricsProvider.YOUTUBE_MUSIC -> fetchFromYouTubeMusic(track)
                    LyricsProvider.GENIUS -> fetchFromGenius(track.videoId, cleanTitle, cleanArtist)
                    LyricsProvider.MUSIXMATCH -> fetchFromMusixmatch(track, cleanTitle, cleanArtist)
                    LyricsProvider.LYRICFIND -> fetchFromLyricFind(track, cleanTitle, cleanArtist)
                }
            }.getOrNull()

            if (result != null && !result.isEmpty) {
                // If the user explicitly selected this provider, return it immediately!
                if (provider == preferredProvider) {
                    return@withContext result
                }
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

    private fun buildProviderOrder(preferred: LyricsProvider): List<LyricsProvider> {
        val all = listOf(
            LyricsProvider.LRCLIB,
            LyricsProvider.YOUTUBE_MUSIC,
            LyricsProvider.MUSIXMATCH,
            LyricsProvider.GENIUS,
            LyricsProvider.LYRICFIND
        )
        return listOf(preferred) + all.filter { it != preferred }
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
            .get()
            .build()

        val songUrl = okHttpClient.newCall(searchReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val root = json.parseToJsonElement(body).jsonObject
            val hits = root["response"]?.jsonObject
                ?.get("sections")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("hits")?.jsonArray
                ?: return null
            hits.firstNotNullOfOrNull { hit ->
                val resultObj = hit.jsonObject["result"]?.jsonObject ?: return@firstNotNullOfOrNull null
                val url = resultObj["url"]?.jsonPrimitive?.contentOrNull
                url?.takeIf { it.startsWith("https://genius.com/") }
            }
        } ?: return null

        val pageReq = Request.Builder()
            .url(songUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()

        val html = okHttpClient.newCall(pageReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        } ?: return null

        val containerMatches = GENIUS_LYRICS_CONTAINER_REGEX.findAll(html).toList()
        if (containerMatches.isEmpty()) return null

        val extracted = buildString {
            for (match in containerMatches) {
                val rawChunk = match.groupValues.getOrNull(1).orEmpty()
                    .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("""<div[^>]*data-exclude-from-selection="true"[^>]*>.*?</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
                    .replace(Regex("""<[^>]+>"""), "")
                val decoded = decodeHtmlEntities(rawChunk).trim()
                if (decoded.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append(decoded)
                }
            }
        }.replace(Regex("""\n{3,}"""), "\n\n").trim()

        if (extracted.length < 20) return null
        return TrackLyrics(
            videoId = videoId,
            syncedLines = emptyList(),
            plainLyrics = extracted,
            source = "Source: Genius"
        )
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
            .header("Cookie", "x-mxm-user-id=")
            .get()
            .build()

        return okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val root = json.parseToJsonElement(body).jsonObject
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
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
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
        if (title.isNotBlank() && artist.isNotBlank()) {
            val url = "https://api.lyrics.ovh/v1/${Uri.encode(artist)}/${Uri.encode(title)}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
                .build()
            val plain = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val root = json.parseToJsonElement(body).jsonObject
                    root["lyrics"]?.jsonPrimitive?.contentOrNull
                        ?.replace("\r\n", "\n")
                        ?.replace(Regex("""\n{3,}"""), "\n\n")
                        ?.trim()
                        ?.takeIf { it.length >= 20 }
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

        private val GENIUS_LYRICS_CONTAINER_REGEX = Regex(
            """<div[^>]*data-lyrics-container="true"[^>]*>(.*?)</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
    }
}
