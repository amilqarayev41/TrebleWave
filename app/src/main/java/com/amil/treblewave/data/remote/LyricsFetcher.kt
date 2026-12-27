package com.amil.treblewave.data.remote

import android.net.Uri
import android.text.Html
import android.util.Base64
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import kotlin.math.abs

/**
 * Multi-provider lyrics resolver supporting:
 * - **Auto** (tries best synced providers in priority order with strict validation & fallback)
 * - **YouTube Music** (official `ANDROID_MUSIC` time-synced lyrics with `WEB_REMIX` plain fallback)
 * - **LRCLIB** (open synced LRC + plain lyrics)
 * - **SimpMusic** (synced YouTube Music LRC API by `videoId`)
 * - **NetEase** (NetEase Cloud Music synced LRC & international catalog)
 * - **KuGou** (KuGou synced LRC catalog)
 * - **Musixmatch** (public desktop token + synced subtitles / plain lyrics)
 * - **Genius** (public search API + balanced `<div>` lyrics container extraction)
 * - **LyricFind** (YouTube Music LyricFind source + public lookup fallback)
 *
 * Every response is strictly validated for HTTP success, expected Content-Type, clean UTF-8 / gzip
 * decoding, and lyrics sanity (rejecting HTML, JS, Cloudflare challenges, JSON dumps, mojibake,
 * and garbled binary noise so missing lyrics never display gibberish).
 */
class LyricsFetcher(
    okHttpClient: OkHttpClient,
    private val innerTubeClient: InnerTubeClient
) {
    // Dedicated tight-timeout client sharing the same OkHttp connection pool/dispatcher so
    // a single slow or unreachable lyrics API never stalls the entire lyrics screen for 15–30s.
    private val okHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(3_500L, TimeUnit.MILLISECONDS)
        .readTimeout(4_500L, TimeUnit.MILLISECONDS)
        .writeTimeout(3_500L, TimeUnit.MILLISECONDS)
        .callTimeout(5_200L, TimeUnit.MILLISECONDS)
        .build()

    private val raceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val musixmatchToken = AtomicReference<String?>(null)

    suspend fun fetchLyrics(
        track: Track,
        preferredProvider: LyricsProvider,
        allowFallback: Boolean = true,
        customOrder: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
        hiddenProviders: Set<LyricsProvider> = emptySet()
    ): TrackLyrics = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryText(track.title)
        val cleanArtist = cleanQueryText(track.cleanArtist)

        val orderedProviders = buildProviderOrder(
            preferred = preferredProvider,
            allowFallback = allowFallback,
            customOrder = customOrder,
            hiddenProviders = hiddenProviders
        )
        if (orderedProviders.isEmpty()) {
            return@withContext TrackLyrics(videoId = track.videoId)
        }

        // Explicit single-provider pick (no fallback): query just that source directly
        if (preferredProvider != LyricsProvider.AUTO && !allowFallback) {
            val single = runCatching {
                fetchFromProvider(preferredProvider, track, cleanTitle, cleanArtist)
            }.getOrNull()?.let(::sanitizeAndValidateTrackLyrics)
            return@withContext if (single != null && !single.isEmpty) {
                single
            } else {
                TrackLyrics(videoId = track.videoId)
            }
        }

        // Partition into fast Wave 1 (all syllable/line-synced providers) and Wave 2 (HTML plain scrapers)
        val staticScrapers = setOf(LyricsProvider.GENIUS, LyricsProvider.LYRICFIND)
        val wave1 = orderedProviders.filter { it !in staticScrapers || it == preferredProvider }
            .ifEmpty { orderedProviders }
        val wave2 = orderedProviders.filter { it !in wave1 }

        val wave1Winner = raceProvidersInParallel(
            providers = wave1,
            preferredProvider = preferredProvider,
            track = track,
            cleanTitle = cleanTitle,
            cleanArtist = cleanArtist,
            overallBudgetMs = 5_000L
        )
        if (wave1Winner != null && !wave1Winner.isEmpty) {
            return@withContext wave1Winner
        }

        if (wave2.isNotEmpty()) {
            val wave2Winner = raceProvidersInParallel(
                providers = wave2,
                preferredProvider = preferredProvider,
                track = track,
                cleanTitle = cleanTitle,
                cleanArtist = cleanArtist,
                overallBudgetMs = 4_000L
            )
            if (wave2Winner != null && !wave2Winner.isEmpty) {
                return@withContext wave2Winner
            }
        }

        TrackLyrics(videoId = track.videoId)
    }

    private suspend fun fetchFromProvider(
        provider: LyricsProvider,
        track: Track,
        cleanTitle: String,
        cleanArtist: String
    ): TrackLyrics? = when (provider) {
        LyricsProvider.AUTO -> null
        LyricsProvider.LYRICS_PLUS -> fetchFromLyricsPlus(track, cleanTitle, cleanArtist)
        LyricsProvider.BETTER_LYRICS -> fetchFromBetterLyrics(track, cleanTitle, cleanArtist)
        LyricsProvider.BINI_LYRICS -> fetchFromBiniLyrics(track, cleanTitle, cleanArtist)
        LyricsProvider.LRC_RED -> fetchFromLrcRed(track, cleanTitle, cleanArtist)
        LyricsProvider.YOUTUBE_MUSIC -> fetchFromYouTubeMusic(track)
        LyricsProvider.LRCLIB -> fetchFromLrcLib(track)
        LyricsProvider.SIMPMUSIC -> fetchFromSimpMusic(track)
        LyricsProvider.NETEASE -> fetchFromNetEase(track, cleanTitle, cleanArtist)
        LyricsProvider.KUGOU -> fetchFromKuGou(track, cleanTitle, cleanArtist)
        LyricsProvider.MUSIXMATCH -> fetchFromMusixmatch(track, cleanTitle, cleanArtist)
        LyricsProvider.GENIUS -> fetchFromGenius(track.videoId, cleanTitle, cleanArtist)
        LyricsProvider.LYRICFIND -> fetchFromLyricFind(track, cleanTitle, cleanArtist)
    }

    /**
     * Launches all [providers] concurrently and returns the moment the highest-quality match
     * settles (strictly prioritizing Syllable-Synced > Line-Synced > Static, respecting user's
     * source order within each tier) without ever blocking on lagging/dead providers.
     */
    private suspend fun raceProvidersInParallel(
        providers: List<LyricsProvider>,
        preferredProvider: LyricsProvider,
        track: Track,
        cleanTitle: String,
        cleanArtist: String,
        overallBudgetMs: Long
    ): TrackLyrics? {
        if (providers.isEmpty()) return null
        val syllableCapable = setOf(
            LyricsProvider.LYRICS_PLUS,
            LyricsProvider.BETTER_LYRICS,
            LyricsProvider.BINI_LYRICS,
            LyricsProvider.LRC_RED,
            LyricsProvider.LRCLIB,
            LyricsProvider.SIMPMUSIC,
            LyricsProvider.NETEASE,
            LyricsProvider.MUSIXMATCH,
            LyricsProvider.KUGOU
        )

        val channel = Channel<Pair<Int, TrackLyrics?>>(capacity = Channel.UNLIMITED)
        val jobs = providers.mapIndexed { idx, provider ->
            raceScope.launch {
                val res = runCatching {
                    fetchFromProvider(provider, track, cleanTitle, cleanArtist)
                }.getOrNull()?.let(::sanitizeAndValidateTrackLyrics)
                    ?.takeUnless { it.isEmpty }
                channel.trySend(idx to res)
            }
        }

        val results = arrayOfNulls<TrackLyrics?>(providers.size)
        val done = BooleanArray(providers.size)
        var completed = 0
        val startMs = android.os.SystemClock.elapsedRealtime()
        var firstSyllableAtMs = 0L
        var firstSyncedAtMs = 0L

        fun pickBestAvailable(): TrackLyrics? {
            if (preferredProvider != LyricsProvider.AUTO) {
                val prefIdx = providers.indexOf(preferredProvider)
                if (prefIdx >= 0 && results[prefIdx] != null) return results[prefIdx]
            }
            for (i in providers.indices) {
                val r = results[i]
                if (r != null && r.hasNativeSyllableSync) return r
            }
            for (i in providers.indices) {
                val r = results[i]
                if (r != null && r.hasSyncedLyrics) return r
            }
            for (i in providers.indices) {
                val r = results[i]
                if (r != null) return r
            }
            return null
        }

        try {
            while (completed < providers.size) {
                val now = android.os.SystemClock.elapsedRealtime()
                val overallRemaining = overallBudgetMs - (now - startMs)
                if (overallRemaining <= 0L) break

                // Compute tight early-exit deadline once a strong match is already in hand
                var stepTimeout = overallRemaining
                if (firstSyllableAtMs > 0L) {
                    val syllableGraceLeft = 350L - (now - firstSyllableAtMs)
                    if (syllableGraceLeft <= 0L) break
                    stepTimeout = minOf(stepTimeout, syllableGraceLeft)
                } else if (firstSyncedAtMs > 0L) {
                    val syncedGraceLeft = 1_350L - (now - firstSyncedAtMs)
                    if (syncedGraceLeft <= 0L) break
                    stepTimeout = minOf(stepTimeout, syncedGraceLeft)
                }

                val arrival = withTimeoutOrNull(stepTimeout.coerceAtLeast(1L)) {
                    channel.receive()
                } ?: break

                val (idx, res) = arrival
                if (!done[idx]) {
                    done[idx] = true
                    results[idx] = res
                    completed++
                }

                val arrivalNow = android.os.SystemClock.elapsedRealtime()
                if (res != null) {
                    if (preferredProvider != LyricsProvider.AUTO && providers[idx] == preferredProvider) {
                        return res
                    }
                    if (res.hasNativeSyllableSync && firstSyllableAtMs == 0L) {
                        firstSyllableAtMs = arrivalNow
                    } else if (res.hasSyncedLyrics && firstSyncedAtMs == 0L) {
                        firstSyncedAtMs = arrivalNow
                    }
                }

                // Instant zero-wait exit if the highest-priority syllable provider has won
                val bestSylIdx = providers.indices.firstOrNull { results[it]?.hasNativeSyllableSync == true }
                if (bestSylIdx != null) {
                    val allHigherSyllableDone = (0 until bestSylIdx).all { j ->
                        done[j] || providers[j] !in syllableCapable
                    }
                    if (allHigherSyllableDone) {
                        return results[bestSylIdx]
                    }
                }

                // Instant exit if all syllable-capable providers finished and we already have a top line-synced match
                val bestSyncedIdx = providers.indices.firstOrNull { results[it]?.hasSyncedLyrics == true }
                if (bestSyncedIdx != null && bestSylIdx == null) {
                    val allSyllableDone = providers.indices.all { j ->
                        done[j] || providers[j] !in syllableCapable
                    }
                    val allHigherDone = (0 until bestSyncedIdx).all { done[it] }
                    if (allSyllableDone && allHigherDone) {
                        return results[bestSyncedIdx]
                    }
                }
            }
            return pickBestAvailable()
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }
    }

    private fun buildProviderOrder(
        preferred: LyricsProvider,
        allowFallback: Boolean,
        customOrder: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
        hiddenProviders: Set<LyricsProvider> = emptySet()
    ): List<LyricsProvider> {
        val baseOrder = customOrder
            .filter { it != LyricsProvider.AUTO && it !in hiddenProviders }
            .ifEmpty {
                LyricsProvider.DEFAULT_SOURCE_ORDER.filter { it !in hiddenProviders }
                    .ifEmpty { LyricsProvider.DEFAULT_SOURCE_ORDER }
            }
        if (preferred == LyricsProvider.AUTO) {
            return baseOrder
        }
        return if (allowFallback) {
            listOf(preferred) + baseOrder.filter { it != preferred }
        } else {
            listOf(preferred)
        }
    }

    /**
     * Queries LyricsPlus v2 (`lyricsplus.binimum.org`) for syllable-synced lyrics with
     * simultaneous background vocal/ad-lib metadata and line-synced fallback.
     */
    private fun fetchFromLyricsPlus(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val album = track.cleanAlbum?.takeIf { it.isNotBlank() }?.let(::cleanQueryText).orEmpty()
        val durationParam = track.durationSeconds?.takeIf { it > 0 }?.let { "&duration=$it" }.orEmpty()
        val primaryUrl = buildString {
            append("https://lyricsplus.binimum.org/v2/lyrics/get?title=")
            append(Uri.encode(title))
            if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                append("&artist=").append(Uri.encode(artist))
            }
            if (album.isNotBlank()) {
                append("&album=").append(Uri.encode(album))
            }
            append(durationParam)
        }
        val fallbackUrl = if (album.isNotBlank()) {
            buildString {
                append("https://lyricsplus.binimum.org/v2/lyrics/get?title=")
                append(Uri.encode(title))
                if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                    append("&artist=").append(Uri.encode(artist))
                }
                append(durationParam)
            }
        } else {
            null
        }

        val urls = listOfNotNull(primaryUrl, fallbackUrl)
        for (url in urls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            val parsed = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null)
                        ?: return@use null
                    if (!body.trimStart().startsWith("{")) return@use null
                    val lines = InnerTubeParser.parseLyricsPlusJson(body)
                    if (lines.isEmpty()) return@use null
                    val plain = lines.joinToString("\n") { it.text }.trim()
                    val hasSyllable = lines.any { it.isNativeSyllableSynced }
                    TrackLyrics(
                        videoId = track.videoId,
                        syncedLines = lines,
                        plainLyrics = plain.takeIf { it.isNotBlank() },
                        source = if (hasSyllable) "Source: LyricsPlus (Syllable Sync)" else "Source: LyricsPlus"
                    )
                }
            }.getOrNull()
            if (parsed != null && !parsed.isEmpty) return parsed
        }
        return null
    }

    /**
     * Queries BetterLyrics (`api.betterlyrics.org`) for TTML syllable-synced lyrics (with full
     * `ttm:role="x-bg"` background vocal support), sending song, artist, album, duration, and videoId
     * so cached entries match accurately.
     */
    private fun fetchFromBetterLyrics(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val album = track.cleanAlbum?.takeIf { it.isNotBlank() }?.let(::cleanQueryText).orEmpty()
        val dur = track.durationSeconds?.takeIf { it > 0 }
        val videoParam = if (!track.isLocalFile && track.videoId.isNotBlank()) {
            "&v=${Uri.encode(track.videoId)}"
        } else {
            ""
        }

        val paramsWithAlbum = buildString {
            append("s=").append(Uri.encode(title))
            if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                append("&a=").append(Uri.encode(artist))
            }
            if (album.isNotBlank()) {
                append("&al=").append(Uri.encode(album))
            }
            if (dur != null) {
                append("&d=").append(dur)
            }
        }
        val paramsNoAlbum = buildString {
            append("s=").append(Uri.encode(title))
            if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                append("&a=").append(Uri.encode(artist))
            }
            if (dur != null) {
                append("&d=").append(dur)
            }
        }

        val candidateUrls = buildList {
            add("https://api.betterlyrics.org/getLyrics?$paramsWithAlbum$videoParam")
            if (album.isNotBlank()) {
                add("https://api.betterlyrics.org/getLyrics?$paramsNoAlbum$videoParam")
            }
            add("https://api.betterlyrics.org/ttml/getLyrics?$paramsWithAlbum")
        }

        for (url in candidateUrls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            val parsed = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null)
                        ?: return@use null
                    if (!body.trimStart().startsWith("{")) return@use null
                    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                        ?: return@use null
                    val ttml = (root["ttml"] ?: root["lyrics"])?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: return@use null
                    val lines = InnerTubeParser.parseTtmlSyllableLyrics(ttml)
                    if (lines.isEmpty()) return@use null
                    val plain = lines.joinToString("\n") { it.text }.trim()
                    val hasSyllable = lines.any { it.isNativeSyllableSynced }
                    TrackLyrics(
                        videoId = track.videoId,
                        syncedLines = lines,
                        plainLyrics = plain.takeIf { it.isNotBlank() },
                        source = if (hasSyllable) "Source: BetterLyrics (Syllable Sync)" else "Source: BetterLyrics"
                    )
                }
            }.getOrNull()
            if (parsed != null && !parsed.isEmpty) return parsed
        }
        return null
    }

    private data class BiniLyricsMatch(
        val isrc: String?,
        val lyricsUrl: String?
    )

    private fun searchBiniLyricsCatalog(
        track: Track,
        title: String,
        artist: String
    ): BiniLyricsMatch? {
        if (title.isBlank()) return null
        val url = buildString {
            append("https://lyrics-api.binimum.org/?track=").append(Uri.encode(title))
            if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                append("&artist=").append(Uri.encode(artist))
            }
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val normTitle = normalizeMatchToken(title)
        val normArtist = normalizeMatchToken(artist)

        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null)
                    ?: return@use null
                if (!body.trimStart().startsWith("{")) return@use null
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: return@use null
                val results = root["results"] as? kotlinx.serialization.json.JsonArray ?: return@use null
                val candidates = results.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
                val best = candidates.mapNotNull { obj ->
                    val rTrack = normalizeMatchToken(obj["track_name"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val rArtist = normalizeMatchToken(obj["artist_name"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val titleOk = normTitle.isBlank() || rTrack.contains(normTitle) || normTitle.contains(rTrack)
                    val artistOk = normArtist.isBlank() ||
                        artist.equals("Unknown Artist", ignoreCase = true) ||
                        rArtist.contains(normArtist) ||
                        normArtist.contains(rArtist)
                    if (!titleOk || !artistOk) return@mapNotNull null

                    val rDur = obj["duration"]?.jsonPrimitive?.intOrNull
                    val durPenalty = if (track.durationSeconds != null && rDur != null && rDur > 0) {
                        val diff = abs(track.durationSeconds - rDur)
                        if (diff > 18) return@mapNotNull null
                        diff
                    } else {
                        5
                    }
                    val timing = obj["timing_type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val score = (if (timing.equals("word", ignoreCase = true)) 100 else 40) +
                        (if (rTrack == normTitle) 30 else 0) +
                        (if (rArtist == normArtist) 20 else 0) -
                        durPenalty
                    score to obj
                }.maxByOrNull { it.first }?.second ?: return@use null

                val isrc = (best["isrc"] ?: best["id"])?.jsonPrimitive?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                val lyricsUrl = best["lyricsUrl"]?.jsonPrimitive?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.startsWith("http") }
                if (isrc == null && lyricsUrl == null) null else BiniLyricsMatch(isrc = isrc, lyricsUrl = lyricsUrl)
            }
        }.getOrNull()
    }

    /**
     * Queries BiniLyrics (`lyrics-api.binimum.org`) metadata catalog and fetches its syllable-synced TTML.
     */
    private fun fetchFromBiniLyrics(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        val match = searchBiniLyricsCatalog(track, title, artist) ?: return null
        val targetUrls = buildList {
            match.lyricsUrl?.let { add(it) }
            match.isrc?.let { isrc ->
                val storageUrl = "https://lyrics-storage.binimum.org/${Uri.encode(isrc)}.ttml"
                if (storageUrl !in this) add(storageUrl)
                val lrcRedUrl = "https://lrc.red/s/${Uri.encode(isrc)}.ttml"
                if (lrcRedUrl !in this) add(lrcRedUrl)
            }
        }
        for (url in targetUrls) {
            val lyrics = fetchTtmlOrLrcFromUrl(
                url = url,
                videoId = track.videoId,
                providerLabel = "BiniLyrics"
            )
            if (lyrics != null && !lyrics.isEmpty) return lyrics
        }
        return null
    }

    /**
     * Resolves track ISRC (via BiniLyrics index or Deezer public API fallback) and fetches
     * syllable-synced TTML directly from `https://lrc.red/s/{ISRC}.ttml`.
     */
    private fun fetchFromLrcRed(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val isrc = searchBiniLyricsCatalog(track, title, artist)?.isrc
            ?: resolveIsrcViaDeezer(track, title, artist)
            ?: return null
        val url = "https://lrc.red/s/${Uri.encode(isrc)}.ttml"
        return fetchTtmlOrLrcFromUrl(
            url = url,
            videoId = track.videoId,
            providerLabel = "lrc.red"
        )
    }

    private fun resolveIsrcViaDeezer(
        track: Track,
        title: String,
        artist: String
    ): String? {
        val q = if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
            "artist:\"$artist\" track:\"$title\""
        } else {
            title
        }
        val searchUrl = "https://api.deezer.com/search?q=${Uri.encode(q)}&limit=5"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        val normTitle = normalizeMatchToken(title)
        val normArtist = normalizeMatchToken(artist)
        val deezerTrackId = runCatching {
            okHttpClient.newCall(searchReq).execute().use { resp ->
                val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return@use null
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@use null
                val data = root["data"] as? kotlinx.serialization.json.JsonArray ?: return@use null
                data.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
                    .firstNotNullOfOrNull { item ->
                        val id = item["id"]?.jsonPrimitive?.contentOrNull ?: return@firstNotNullOfOrNull null
                        val itemTitle = normalizeMatchToken(item["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val itemArtist = normalizeMatchToken(
                            item["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                        )
                        val titleOk = normTitle.isBlank() || itemTitle.contains(normTitle) || normTitle.contains(itemTitle)
                        val artistOk = normArtist.isBlank() ||
                            artist.equals("Unknown Artist", ignoreCase = true) ||
                            itemArtist.contains(normArtist) ||
                            normArtist.contains(itemArtist)
                        val dur = item["duration"]?.jsonPrimitive?.intOrNull
                        val durOk = track.durationSeconds == null || dur == null || dur <= 0 ||
                            abs(track.durationSeconds - dur) <= 15
                        if (titleOk && artistOk && durOk) id else null
                    }
            }
        }.getOrNull() ?: return null

        val detailReq = Request.Builder()
            .url("https://api.deezer.com/track/$deezerTrackId")
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(detailReq).execute().use { resp ->
                val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return@use null
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@use null
                root["isrc"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.length >= 10 }
            }
        }.getOrNull()
    }

    private fun fetchTtmlOrLrcFromUrl(
        url: String,
        videoId: String,
        providerLabel: String
    ): TrackLyrics? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", APP_USER_AGENT)
            .header("Accept", "application/ttml+xml, application/xml, text/xml, text/plain, */*")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null)
                    ?: return@use null
                val trimmed = body.trim()
                if (trimmed.isEmpty() || isChallengeOrErrorPage(trimmed)) return@use null
                val lines = if (trimmed.contains("<p", ignoreCase = true)) {
                    InnerTubeParser.parseTtmlSyllableLyrics(trimmed)
                } else {
                    InnerTubeParser.parseLrcSyncedLyrics(trimmed)
                }
                if (lines.isEmpty()) return@use null
                val plain = lines.joinToString("\n") { it.text }.trim()
                val hasSyllable = lines.any { it.isNativeSyllableSynced }
                TrackLyrics(
                    videoId = videoId,
                    syncedLines = lines,
                    plainLyrics = plain.takeIf { it.isNotBlank() },
                    source = if (hasSyllable) "Source: $providerLabel (Syllable Sync)" else "Source: $providerLabel"
                )
            }
        }.getOrNull()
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
        val hasSyllable = synced.any { it.isNativeSyllableSynced }
        return TrackLyrics(
            videoId = track.videoId,
            syncedLines = synced,
            plainLyrics = plain,
            source = if (hasSyllable) "Source: LRCLIB (Syllable Sync)" else "Source: LRCLIB"
        )
    }

    /**
     * Fetches official YouTube Music lyrics — trying mobile `ANDROID_MUSIC` first so tracks
     * with official timed lyrics play **line-by-line synced** just like the YouTube Music app,
     * falling back cleanly to `WEB_REMIX` plain lyrics when timed lyrics are not available.
     */
    private suspend fun fetchFromYouTubeMusic(track: Track): TrackLyrics? {
        if (track.isLocalFile) return null

        // 1. Obtain lyrics browseId (MPLYt_...) from ANDROID_MUSIC /next (fallback to WEB_REMIX /next)
        val mobileNext = runCatching { innerTubeClient.nextAndroidMusic(track.videoId) }.getOrNull()
        val mobileBrowseId = mobileNext?.let {
            InnerTubeParser.parseNextResponse(it, excludeVideoId = track.videoId).lyricsBrowseId
        }
        val lyricsBrowseId = mobileBrowseId ?: runCatching {
            val webNext = innerTubeClient.next(
                videoId = track.videoId,
                playlistId = "RDAMVM${track.videoId}",
                includeAuth = false
            )
            InnerTubeParser.parseNextResponse(webNext, excludeVideoId = track.videoId).lyricsBrowseId
        }.getOrNull() ?: return null

        // 2. Query ANDROID_MUSIC /browse for official time-synced lyrics (`timedLyricsModel`)
        val mobileBrowse = runCatching { innerTubeClient.browseAndroidMusic(lyricsBrowseId) }.getOrNull()
        if (mobileBrowse != null) {
            val timedPair = InnerTubeParser.parseSyncedYtmLyricsBrowse(mobileBrowse)
            if (timedPair != null && timedPair.first.isNotEmpty()) {
                val synced = timedPair.first
                val plain = synced.joinToString("\n") { it.text }.trim()
                return TrackLyrics(
                    videoId = track.videoId,
                    syncedLines = synced,
                    plainLyrics = plain.takeIf { it.isNotBlank() },
                    source = timedPair.second?.takeIf { it.isNotBlank() } ?: "Source: YouTube Music"
                )
            }
            // Some tracks on ANDROID_MUSIC return plain musicDescriptionShelfRenderer directly
            val mobilePlain = InnerTubeParser.parseLyricsBrowse(mobileBrowse)
            if (mobilePlain != null && mobilePlain.first.isNotBlank()) {
                return TrackLyrics(
                    videoId = track.videoId,
                    syncedLines = emptyList(),
                    plainLyrics = mobilePlain.first,
                    source = mobilePlain.second?.takeIf { it.isNotBlank() } ?: "Source: YouTube Music"
                )
            }
        }

        // 3. Fallback to WEB_REMIX /browse plain lyrics
        val webBrowse = runCatching {
            innerTubeClient.browse(browseId = lyricsBrowseId, includeAuth = false)
        }.getOrNull() ?: return null
        val ytmPair = InnerTubeParser.parseLyricsBrowse(webBrowse) ?: return null
        val plain = ytmPair.first.takeIf { it.isNotBlank() } ?: return null
        return TrackLyrics(
            videoId = track.videoId,
            syncedLines = emptyList(),
            plainLyrics = plain,
            source = ytmPair.second?.takeIf { it.isNotBlank() } ?: "Source: YouTube Music"
        )
    }

    /**
     * Queries SimpMusic's public synced lyrics API directly by YouTube Music `videoId`,
     * automatically preferring rich/syllable-synced lyrics when available over line-synced.
     */
    private fun fetchFromSimpMusic(track: Track): TrackLyrics? {
        if (track.isLocalFile || track.videoId.isBlank()) return null
        val url = "https://api-lyrics.simpmusic.org/v1/${Uri.encode(track.videoId)}"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        return okHttpClient.newCall(req).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = "application/json")
                ?: return null
            val trimmed = body.trimStart()
            if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null
            val rootEl = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
            val items = when {
                rootEl is kotlinx.serialization.json.JsonArray -> rootEl.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
                rootEl is kotlinx.serialization.json.JsonObject -> {
                    val dataArr = rootEl["data"] as? kotlinx.serialization.json.JsonArray
                    if (dataArr != null) {
                        dataArr.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
                    } else {
                        listOf(rootEl)
                    }
                }
                else -> emptyList()
            }
            if (items.isEmpty()) return null

            val enhancedTagRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
            val best = items.maxByOrNull { obj ->
                val rich = obj["richSyncLyrics"]?.jsonPrimitive?.contentOrNull
                val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                val plain = (obj["plainLyrics"] ?: obj["plainLyric"])?.jsonPrimitive?.contentOrNull
                when {
                    !rich.isNullOrBlank() -> 300
                    !synced.isNullOrBlank() && enhancedTagRegex.containsMatchIn(synced) -> 250
                    !synced.isNullOrBlank() -> 100
                    !plain.isNullOrBlank() -> 30
                    else -> 0
                }
            } ?: return null

            val rawRich = best["richSyncLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val rawSynced = best["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val rawPlain = (best["plainLyrics"] ?: best["plainLyric"])?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val richParsed = InnerTubeParser.parseLrcSyncedLyrics(rawRich)
            val synced = if (richParsed.any { it.isNativeSyllableSynced }) {
                richParsed
            } else {
                InnerTubeParser.parseLrcSyncedLyrics(rawSynced)
            }
            val effectivePlain = rawPlain ?: synced.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text }
            if (synced.isEmpty() && effectivePlain.isNullOrBlank()) return null

            val hasSyllable = synced.any { it.isNativeSyllableSynced }
            TrackLyrics(
                videoId = track.videoId,
                syncedLines = synced,
                plainLyrics = effectivePlain,
                source = if (hasSyllable) "Source: SimpMusic (Syllable Sync)" else "Source: SimpMusic"
            )
        }
    }

    /**
     * Queries NetEase Cloud Music's public search & LRC lyrics API for broad international synced lyrics.
     */
    private fun fetchFromNetEase(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val query = Uri.encode("$title $artist".trim())
        val searchUrl = "https://music.163.com/api/search/get?s=$query&type=1&limit=5&offset=0"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Referer", "https://music.163.com/")
            .header("Accept", "application/json")
            .get()
            .build()

        val normTitle = normalizeMatchToken(title)
        val normArtist = normalizeMatchToken(artist)

        val songId = okHttpClient.newCall(searchReq).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return null
            if (!body.trimStart().startsWith("{")) return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val songs = root["result"]?.jsonObject?.get("songs")?.jsonArray ?: return null

            songs.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
                .firstNotNullOfOrNull { song ->
                    val id = song["id"]?.jsonPrimitive?.contentOrNull ?: return@firstNotNullOfOrNull null
                    val name = normalizeMatchToken(song["name"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val artistNames = song["artists"]?.jsonArray?.joinToString(" ") { a ->
                        (a as? kotlinx.serialization.json.JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                    }.orEmpty()
                    val normSongArtists = normalizeMatchToken(artistNames)
                    val titleOk = normTitle.isBlank() || name.contains(normTitle) || normTitle.contains(name)
                    val artistOk = normArtist.isBlank() ||
                        artist.equals("Unknown Artist", ignoreCase = true) ||
                        normSongArtists.contains(normArtist) ||
                        normArtist.contains(normSongArtists)
                    val durMs = song["duration"]?.jsonPrimitive?.intOrNull
                    val durOk = track.durationSeconds == null || durMs == null || durMs <= 0 ||
                        abs(track.durationSeconds - (durMs / 1000)) <= 15
                    if (titleOk && artistOk && durOk) id else null
                }
        } ?: return null

        val lyricUrl = "https://music.163.com/api/song/lyric?id=$songId&lv=1&kv=1&tv=-1&yv=1&ytv=-1"
        val lyricReq = Request.Builder()
            .url(lyricUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Referer", "https://music.163.com/")
            .header("Accept", "application/json")
            .get()
            .build()

        return okHttpClient.newCall(lyricReq).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return null
            if (!body.trimStart().startsWith("{")) return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val yrcRaw = root["yrc"]?.jsonObject?.get("lyric")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
            val lrc = root["lrc"]?.jsonObject?.get("lyric")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }

            val yrcSynced = yrcRaw?.let(InnerTubeParser::parseNetEaseYrcLyrics).orEmpty()
            val synced = if (yrcSynced.isNotEmpty()) {
                yrcSynced
            } else {
                InnerTubeParser.parseLrcSyncedLyrics(lrc)
            }
            val plain = when {
                synced.isNotEmpty() -> synced.joinToString("\n") { it.text }.trim()
                !lrc.isNullOrBlank() -> lrc.replace(Regex("""\[[^\]]*\]"""), "").trim()
                else -> ""
            }
            if (synced.isEmpty() && plain.isBlank()) return null
            TrackLyrics(
                videoId = track.videoId,
                syncedLines = synced,
                plainLyrics = plain.takeIf { it.isNotBlank() },
                source = if (yrcSynced.isNotEmpty()) "Source: NetEase (Syllable Sync)" else "Source: NetEase"
            )
        }
    }

    /**
     * Queries KuGou's synced LRC endpoint and safely decodes base64 UTF-8 LRC payloads.
     */
    private fun fetchFromKuGou(
        track: Track,
        title: String,
        artist: String
    ): TrackLyrics? {
        if (title.isBlank()) return null
        val keyword = Uri.encode("$artist - $title".trim(' ', '-'))
        val durParam = track.durationSeconds?.takeIf { it > 0 }?.let { "&duration=${it * 1000}" }.orEmpty()
        val searchUrl = "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=$keyword$durParam"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val candidate = okHttpClient.newCall(searchReq).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return null
            if (!body.trimStart().startsWith("{")) return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val list = root["candidates"]?.jsonArray ?: return null
            list.firstNotNullOfOrNull { el ->
                val obj = el as? kotlinx.serialization.json.JsonObject ?: return@firstNotNullOfOrNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@firstNotNullOfOrNull null
                val accesskey = obj["accesskey"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@firstNotNullOfOrNull null
                id to accesskey
            }
        } ?: return null

        val dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=${Uri.encode(candidate.first)}" +
            "&accesskey=${Uri.encode(candidate.second)}&fmt=lrc&charset=utf8"
        val dlReq = Request.Builder()
            .url(dlUrl)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        return okHttpClient.newCall(dlReq).execute().use { resp ->
            val body = readDecodedTextResponse(resp, expectedContentTypePrefix = null) ?: return null
            if (!body.trimStart().startsWith("{")) return null
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            val encodedContent = root["content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val decodedBytes = runCatching { Base64.decode(encodedContent, Base64.DEFAULT) }.getOrNull()
                ?: return null
            val lrcText = String(decodedBytes, Charsets.UTF_8).removePrefix("\uFEFF").trim()
            if (lrcText.isBlank()) return null

            val synced = InnerTubeParser.parseLrcSyncedLyrics(lrcText)
            val plain = if (synced.isNotEmpty()) {
                synced.joinToString("\n") { it.text }.trim()
            } else {
                lrcText.replace(Regex("""\[[^\]]*\]"""), "").trim()
            }
            if (synced.isEmpty() && plain.isBlank()) return null
            TrackLyrics(
                videoId = track.videoId,
                syncedLines = synced,
                plainLyrics = plain.takeIf { it.isNotBlank() },
                source = "Source: KuGou"
            )
        }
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

            // 1. Verify matcher.track.get metadata (reject restricted, instrumental, or mismatched songs)
            val matchedTrack = macroCalls["matcher.track.get"]?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("body")?.jsonObject
                ?.get("track")?.jsonObject
            if (matchedTrack != null) {
                val trackRestricted = matchedTrack["restricted"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() == 1
                val trackInstrumental = matchedTrack["instrumental"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() == 1
                if (trackRestricted || trackInstrumental) return null

                val matchedName = matchedTrack["track_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (matchedName.isNotBlank()) {
                    val reqTokens = normalizeMatchToken(title).split(' ').filter { it.length >= 2 }.toSet()
                    val gotTokens = normalizeMatchToken(matchedName).split(' ').filter { it.length >= 2 }.toSet()
                    if (reqTokens.isNotEmpty() && gotTokens.isNotEmpty() && reqTokens.intersect(gotTokens).isEmpty()) {
                        return null
                    }
                }
            }

            // 2A. Check track.richsync.get for authentic syllable/word-synced Musixmatch lyrics
            val richSyncMsg = macroCalls["track.richsync.get"]?.jsonObject?.get("message")?.jsonObject
            val richSyncStatus = richSyncMsg?.get("header")?.jsonObject
                ?.get("status_code")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 404
            val richSyncObj = if (richSyncStatus == 200) {
                richSyncMsg?.get("body")?.jsonObject?.get("richsync")?.jsonObject
            } else {
                null
            }
            val richSyncRestricted = richSyncObj?.get("restricted")?.jsonPrimitive?.contentOrNull?.toIntOrNull() == 1
            val richSyncBody = if (!richSyncRestricted) {
                richSyncObj?.get("richsync_body")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val richSynced = InnerTubeParser.parseMusixmatchRichSync(richSyncBody)

            // 2B. Verify track.subtitles.get status and restricted flag
            val subtitlesMsg = macroCalls["track.subtitles.get"]?.jsonObject?.get("message")?.jsonObject
            val subtitlesStatus = subtitlesMsg?.get("header")?.jsonObject
                ?.get("status_code")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 200
            val subtitleObj = if (subtitlesStatus == 200) {
                subtitlesMsg?.get("body")?.jsonObject
                    ?.get("subtitle_list")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("subtitle")?.jsonObject
            } else {
                null
            }
            val subtitleRestricted = subtitleObj?.get("restricted")?.jsonPrimitive?.contentOrNull?.toIntOrNull() == 1
            val subtitleBody = if (!subtitleRestricted) {
                subtitleObj?.get("subtitle_body")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            } else {
                null
            }

            // 3. Verify track.lyrics.get status, restricted, and instrumental flags
            val lyricsMsg = macroCalls["track.lyrics.get"]?.jsonObject?.get("message")?.jsonObject
            val lyricsStatus = lyricsMsg?.get("header")?.jsonObject
                ?.get("status_code")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 200
            val lyricsObj = if (lyricsStatus == 200) {
                lyricsMsg?.get("body")?.jsonObject?.get("lyrics")?.jsonObject
            } else {
                null
            }
            val lyricsRestricted = lyricsObj?.get("restricted")?.jsonPrimitive?.contentOrNull?.toIntOrNull() == 1
            val lyricsInstrumental = lyricsObj?.get("instrumental")?.jsonPrimitive?.contentOrNull?.toIntOrNull() == 1
            val plainBody = if (!lyricsRestricted && !lyricsInstrumental) {
                lyricsObj?.get("lyrics_body")?.jsonPrimitive?.contentOrNull
                    ?.substringBefore("******* This Lyrics is NOT for Commercial use")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            } else {
                null
            }

            val synced = if (richSynced.isNotEmpty()) {
                richSynced
            } else {
                InnerTubeParser.parseLrcSyncedLyrics(subtitleBody)
            }
            val effectivePlain = plainBody
                ?: synced.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text }

            if (synced.isEmpty() && effectivePlain.isNullOrBlank()) return null
            TrackLyrics(
                videoId = track.videoId,
                syncedLines = synced,
                plainLyrics = effectivePlain,
                source = if (richSynced.isNotEmpty()) "Source: Musixmatch (Syllable Sync)" else "Source: Musixmatch"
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
        val ytm = runCatching { fetchFromYouTubeMusic(track) }.getOrNull()
        if (ytm != null && !ytm.isEmpty && ytm.source?.contains("LyricFind", ignoreCase = true) == true) {
            return ytm
        }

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
            else -> return null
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
        val nonEmptySyncedLines = validSynced.filter { it.text.isNotBlank() }
        val syncedCombined = nonEmptySyncedLines.joinToString("\n") { it.text }.trim()
        val syncedOk = nonEmptySyncedLines.size >= 2 && isValidLyricsText(syncedCombined)

        val cleanPlain = candidate.plainLyrics?.trim()?.takeIf { isValidLyricsText(it) }
        val finalSynced = if (syncedOk) {
            InnerTubeParser.fillLineEndTimes(validSynced)
        } else {
            emptyList()
        }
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
            lower.contains("{\"error\":") ||
            lower.contains("no lyrics found") ||
            lower.contains("lyrics not found") ||
            lower.contains("instrumental only") ||
            lower.contains("纯音乐，请欣赏")
        ) {
            return true
        }
        return false
    }

    /**
     * Strict sanity validator rejecting HTML/JS/JSON/Cloudflare, binary/gzip noise, mojibake
     * (UTF-8 decoded as Latin-1 like `Ã©`, `Ð°`), and symbol-heavy gibberish while preserving
     * all legitimate Unicode scripts (Latin, Azerbaijani, Turkish, Cyrillic, CJK, Hindi, Arabic).
     */
    internal fun isValidLyricsText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 20) return false
        if (containsGarbageOrMarkup(trimmed)) return false

        // Reject common UTF-8-as-Latin-1 mojibake patterns
        val mojibakeHits = MOJIBAKE_REGEX.findAll(trimmed).count()
        if (mojibakeHits >= 4) return false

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
                } else if (ch.code < 0x20 || ch.code in 0x7F..0x9F || ch.code in 0xE000..0xF8FF) {
                    controlCount++
                }
            }
        }

        if (nonWhitespaceCount < 16) return false
        val badRatio = (replacementCount + controlCount).toFloat() / nonWhitespaceCount.toFloat()
        if (replacementCount >= 2 || badRatio > 0.015f) return false

        val alnumRatio = letterOrDigitCount.toFloat() / nonWhitespaceCount.toFloat()
        if (alnumRatio < 0.50f) return false

        if (isSyntheticAlternatingSyllableGibberish(trimmed)) return false

        return true
    }

    /**
     * Detects anti-scraping pseudo-word payloads (notably Musixmatch's restricted obfuscation like
     * `"Wob gopini den / Tefe woxica fero / Gogoh vudob wiya / Vuqew qazaqo kimi"`) where nearly
     * every token is a unique, 3–7 character pure ASCII word strictly alternating single consonants
     * and single vowels with almost zero short function words or chorus repetition.
     */
    private fun isSyntheticAlternatingSyllableGibberish(text: String): Boolean {
        val rawTokens = text
            .split(Regex("""\s+"""))
            .map { it.trim { ch -> !ch.isLetter() } }
            .filter { it.isNotEmpty() }
        if (rawTokens.size < 10) return false

        var asciiWordCount = 0
        var strictCvWordCount = 0
        var shortWordCount = 0
        val uniqueWords = HashSet<String>(rawTokens.size)

        for (token in rawTokens) {
            val lower = token.lowercase()
            if (lower.all { it in 'a'..'z' }) {
                asciiWordCount++
                uniqueWords.add(lower)
                if (lower.length <= 2) {
                    shortWordCount++
                } else if (isStrictlyAlternatingConsonantVowel(lower)) {
                    strictCvWordCount++
                }
            }
        }

        // Only applies to pure ASCII Latin pseudo-word streams
        val asciiRatio = asciiWordCount.toFloat() / rawTokens.size.toFloat()
        if (asciiWordCount < 10 || asciiRatio < 0.90f) return false

        val strictCvRatio = strictCvWordCount.toFloat() / asciiWordCount.toFloat()
        val uniqueRatio = uniqueWords.size.toFloat() / asciiWordCount.toFloat()
        val shortRatio = shortWordCount.toFloat() / asciiWordCount.toFloat()

        // Musixmatch obfuscation scores ~0.95-1.00 strictCvRatio, ~0.90-1.00 uniqueRatio, ~0.00 shortRatio
        if (strictCvRatio >= 0.78f && uniqueRatio >= 0.80f && shortRatio <= 0.08f) {
            return true
        }
        return false
    }

    private fun isStrictlyAlternatingConsonantVowel(word: String): Boolean {
        if (word.length < 3) return false
        var prevIsVowel = word[0] in "aeiouy"
        for (i in 1 until word.length) {
            val isVowel = word[i] in "aeiouy"
            if (isVowel == prevIsVowel) return false
            prevIsVowel = isVowel
        }
        return true
    }

    private fun normalizeMatchToken(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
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
        private const val APP_USER_AGENT = "TrebleWave/1.1.6 (Android)"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val MOJIBAKE_REGEX = Regex("""(?:Ã[\u0080-\u00BF]|Â[\u0080-\u00BF]|â[\u0080-\u00BF]{2}|Ð[\u0080-\u00BF]|Ñ[\u0080-\u00BF])""")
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
