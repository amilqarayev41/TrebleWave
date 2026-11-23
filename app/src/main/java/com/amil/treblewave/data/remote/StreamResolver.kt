package com.amil.treblewave.data.remote

import android.content.Context
import com.amil.treblewave.domain.model.StreamInfo
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class StreamResolver(
    context: Context,
    private val innerTubeClient: InnerTubeClient
) {
    private val appContext = context.applicationContext
    private val atvPrefs = appContext.getSharedPreferences(ATV_PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val streamCache = ConcurrentHashMap<String, StreamInfo>()
    private val inFlightResolutions = ConcurrentHashMap<String, Deferred<Result<StreamInfo>>>()

    // Maps original (OMV/UGC) videoId -> official MUSIC_VIDEO_TYPE_ATV videoId
    private val resolvedAtvIdCache = ConcurrentHashMap<String, String>()
    private val inFlightAtvLookups = ConcurrentHashMap<String, Deferred<String>>()
    private val trackRegistry = ConcurrentHashMap<String, Track>()

    private val clientProfiles = listOf(
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_02,
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_03,
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_01,
        InnerTubeClient.PlayerClientProfile.ANDROID_20_10,
        InnerTubeClient.PlayerClientProfile.IOS_20_10
    )

    init {
        // Hydrate persisted OMV -> ATV mappings so repeat plays are instant
        runCatching {
            atvPrefs.all.forEach { (key, value) ->
                if (value is String && value.isNotBlank()) {
                    resolvedAtvIdCache[key] = value
                }
            }
        }
        // Pre-warm visitorData on startup so the first stream resolution has zero handshake delay
        scope.launch {
            runCatching { innerTubeClient.ensureVisitorData() }
        }
    }

    fun registerTrack(track: Track) {
        if (track.videoId.isBlank()) return
        val existing = trackRegistry[track.videoId]
        val merged = if (existing != null) {
            track.copy(
                album = track.album ?: existing.album,
                durationSeconds = track.durationSeconds ?: existing.durationSeconds,
                musicVideoType = track.musicVideoType ?: existing.musicVideoType
            )
        } else {
            track
        }
        trackRegistry[track.videoId] = merged
        if (merged.isOfficialAudio) {
            resolvedAtvIdCache[merged.videoId] = merged.videoId
        }
    }

    fun registerTracks(tracks: Collection<Track>) {
        tracks.forEach(::registerTrack)
    }

    fun getCachedAtvVideoId(videoId: String): String? {
        return resolvedAtvIdCache[videoId]?.takeIf { it.isNotBlank() }
    }

    /**
     * Returns the official ATV videoId if one has been resolved for [videoId], ensuring
     * `SimpleCache` never serves stale cached OMV audio when an ATV stream exists.
     */
    fun getEffectiveCacheKey(videoId: String): String {
        return resolvedAtvIdCache[videoId]?.takeIf { it.isNotBlank() } ?: videoId
    }

    fun getCachedStream(videoId: String): StreamInfo? {
        val effectiveId = getEffectiveCacheKey(videoId)
        val cached = streamCache[effectiveId] ?: streamCache[videoId] ?: return null
        if (cached.isExpired()) {
            streamCache.remove(effectiveId)
            streamCache.remove(videoId)
            return null
        }
        return cached
    }

    fun invalidate(videoId: String) {
        val effectiveId = getEffectiveCacheKey(videoId)
        streamCache.remove(videoId)
        streamCache.remove(effectiveId)
    }

    /**
     * Resolves the official Album/Topic Audio (`MUSIC_VIDEO_TYPE_ATV`) `videoId` for [track].
     * 1. Returns immediately if [track] is already `MUSIC_VIDEO_TYPE_ATV` or cached.
     * 2. Checks InnerTube `/next` (`playlistPanelVideoWrapperRenderer.counterpart`) for a linked ATV track.
     * 3. Searches YouTube Music with the `Songs` filter (`"{title} {artist} {album}"`), matching
     *    title, artist, album, explicitness, and duration, and caches the resolved ATV ID persistently.
     */
    suspend fun resolveOfficialAudioVideoId(track: Track): String {
        registerTrack(track)
        if (track.isOfficialAudio) {
            return track.videoId
        }
        resolvedAtvIdCache[track.videoId]?.let { return it }

        inFlightAtvLookups[track.videoId]?.let { existing ->
            return runCatching { existing.await() }.getOrDefault(track.videoId)
        }

        val deferred = scope.async {
            try {
                performAtvLookup(track)
            } finally {
                inFlightAtvLookups.remove(track.videoId)
            }
        }
        inFlightAtvLookups[track.videoId] = deferred
        return runCatching { deferred.await() }.getOrDefault(track.videoId)
    }

    private suspend fun performAtvLookup(track: Track): String {
        // 1. Check /next counterpart wrapper first
        val counterpartAtvId = runCatching {
            val nextRoot = innerTubeClient.next(
                videoId = track.videoId,
                includeAuth = false
            )
            InnerTubeParser.extractCounterpartAtvVideoId(
                root = nextRoot,
                targetVideoId = track.videoId
            )
        }.getOrNull()

        if (!counterpartAtvId.isNullOrBlank()) {
            cacheAtvMapping(originalVideoId = track.videoId, resolvedAtvId = counterpartAtvId, sourceTrack = track)
            return counterpartAtvId
        }

        // 2. Query YouTube Music Songs-filtered search ("{title} {artist} {album}") without user cookies
        val cleanTitle = cleanSearchSegment(track.title)
        val cleanArtist = track.artist
            .takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            ?.let(::cleanSearchSegment)
            .orEmpty()
        val cleanAlbum = track.album
            ?.takeIf {
                it.isNotBlank() &&
                    !it.equals("Album", ignoreCase = true) &&
                    !it.equals("Single", ignoreCase = true) &&
                    !it.equals("Playlist", ignoreCase = true)
            }
            ?.let(::cleanSearchSegment)
            .orEmpty()

        val primaryQuery = listOf(cleanTitle, cleanArtist, cleanAlbum)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val fallbackQuery = listOf(cleanTitle, cleanArtist)
            .filter { it.isNotBlank() }
            .joinToString(" ")

        val queries = listOf(primaryQuery, fallbackQuery)
            .filter { it.isNotBlank() }
            .distinct()

        for (query in queries) {
            val candidates = runCatching {
                val searchRoot = innerTubeClient.search(
                    query = query,
                    params = InnerTubeClient.SONGS_SEARCH_PARAMS,
                    includeAuth = false
                )
                InnerTubeParser.parseSearchResults(searchRoot).songs
            }.getOrDefault(emptyList())

            val bestAtv = candidates
                .filter { it.isOfficialAudio && it.videoId.isNotBlank() }
                .map { candidate -> candidate to scoreAtvCandidate(target = track, candidate = candidate) }
                .maxByOrNull { it.second }

            if (bestAtv != null && bestAtv.second >= MIN_ATV_MATCH_SCORE) {
                val resolvedId = bestAtv.first.videoId
                cacheAtvMapping(
                    originalVideoId = track.videoId,
                    resolvedAtvId = resolvedId,
                    sourceTrack = track
                )
                return resolvedId
            }
        }

        // No official ATV counterpart found (e.g. YouTube-only upload/remix); keep original videoId
        cacheAtvMapping(
            originalVideoId = track.videoId,
            resolvedAtvId = track.videoId,
            sourceTrack = track
        )
        return track.videoId
    }

    private fun cacheAtvMapping(
        originalVideoId: String,
        resolvedAtvId: String,
        sourceTrack: Track
    ) {
        resolvedAtvIdCache[originalVideoId] = resolvedAtvId
        resolvedAtvIdCache[resolvedAtvId] = resolvedAtvId
        trackRegistry[resolvedAtvId] = sourceTrack.copy(
            videoId = resolvedAtvId,
            musicVideoType = Track.MUSIC_VIDEO_TYPE_ATV
        )
        runCatching {
            atvPrefs.edit().putString(originalVideoId, resolvedAtvId).apply()
        }
    }

    private fun scoreAtvCandidate(target: Track, candidate: Track): Int {
        val targetTitleFull = normalizeText(target.title)
        val candidateTitleFull = normalizeText(candidate.title)
        val targetTitleBase = normalizeText(stripTitleDecorations(target.title))
        val candidateTitleBase = normalizeText(stripTitleDecorations(candidate.title))

        val titleScore = when {
            targetTitleFull.isNotEmpty() && targetTitleFull == candidateTitleFull -> 60
            targetTitleBase.isNotEmpty() && targetTitleBase == candidateTitleBase -> 50
            targetTitleBase.isNotEmpty() &&
                candidateTitleBase.isNotEmpty() &&
                (candidateTitleBase.contains(targetTitleBase) || targetTitleBase.contains(candidateTitleBase)) -> 35
            wordOverlapRatio(targetTitleBase, candidateTitleBase) >= 0.70 -> 25
            else -> return -1000
        }

        var score = titleScore

        // Artist match
        val targetArtists = splitNormalizedArtists(target.artist)
        val candidateArtists = splitNormalizedArtists(candidate.artist)
        if (targetArtists.isNotEmpty() && candidateArtists.isNotEmpty()) {
            val primaryTarget = targetArtists.first()
            val artistMatches = candidateArtists.any { cand ->
                cand == primaryTarget || cand.contains(primaryTarget) || primaryTarget.contains(cand)
            } || targetArtists.any { t ->
                candidateArtists.any { c -> c == t || c.contains(t) || t.contains(c) }
            }
            if (artistMatches) {
                score += 40
            } else {
                return -1000
            }
        }

        // Album match
        val targetAlbum = normalizeText(target.album.orEmpty())
        val candidateAlbum = normalizeText(candidate.album.orEmpty())
        if (targetAlbum.isNotEmpty() && candidateAlbum.isNotEmpty()) {
            when {
                targetAlbum == candidateAlbum -> score += 25
                candidateAlbum.contains(targetAlbum) || targetAlbum.contains(candidateAlbum) -> score += 18
            }
        }

        // Explicitness match (prefer matching explicit vs clean album release)
        if (candidate.isExplicit == target.isExplicit) {
            score += 15
        } else {
            score -= 15
        }

        // Duration proximity when both durations are known
        val targetDur = target.durationSeconds
        val candidateDur = candidate.durationSeconds
        if (targetDur != null && candidateDur != null && targetDur > 0 && candidateDur > 0) {
            val diff = abs(targetDur - candidateDur)
            when {
                diff <= 5 -> score += 20
                diff <= 15 -> score += 10
                diff > 35 -> score -= 10
            }
        }

        // Penalize karaoke / instrumental / slowed / sped-up covers unless requested in target title
        val lowerCand = candidate.title.lowercase()
        val lowerTarget = target.title.lowercase()
        for (unwanted in UNWANTED_VARIANT_KEYWORDS) {
            if (lowerCand.contains(unwanted) && !lowerTarget.contains(unwanted)) {
                score -= 50
            }
        }

        return score
    }

    /**
     * Asynchronously pre-resolves the official ATV videoId and audio stream URL for [track]
     * in the background so playback starts immediately when ExoPlayer opens the data source.
     */
    fun prefetchTrackAsync(track: Track) {
        registerTrack(track)
        if (track.videoId.isBlank()) return
        scope.launch {
            val effectiveId = resolveOfficialAudioVideoId(track)
            prefetchAsync(effectiveId)
        }
    }

    /**
     * Asynchronously pre-resolves the audio stream URL for [videoId] in the background
     * so playback starts immediately when ExoPlayer opens the data source.
     */
    fun prefetchAsync(videoId: String) {
        if (videoId.isBlank() || getCachedStream(videoId) != null) return
        if (inFlightResolutions.containsKey(videoId)) return
        scope.launch {
            resolveAudioStream(videoId)
        }
    }

    /**
     * Resolves an ad-free official audio-only stream for [videoId] directly via InnerTube `/player`.
     * If [videoId] corresponds to a non-ATV track (e.g. `MUSIC_VIDEO_TYPE_OMV`), it first resolves
     * and switches to the official `MUSIC_VIDEO_TYPE_ATV` `videoId`.
     */
    suspend fun resolveAudioStream(videoId: String): Result<StreamInfo> {
        val registeredTrack = trackRegistry[videoId]
        val effectiveVideoId = when {
            resolvedAtvIdCache[videoId] != null -> resolvedAtvIdCache[videoId]!!
            registeredTrack != null && !registeredTrack.isOfficialAudio -> {
                resolveOfficialAudioVideoId(registeredTrack)
            }
            else -> videoId
        }

        getCachedStream(effectiveVideoId)?.let { return Result.success(it) }

        inFlightResolutions[effectiveVideoId]?.let { existing ->
            return runCatching { existing.await() }.getOrElse { err ->
                Result.failure(err)
            }
        }

        val deferred = scope.async {
            try {
                performResolution(effectiveVideoId)
            } finally {
                inFlightResolutions.remove(effectiveVideoId)
            }
        }
        inFlightResolutions[effectiveVideoId] = deferred
        return deferred.await()
    }

    private suspend fun performResolution(videoId: String): Result<StreamInfo> {
        val errors = mutableListOf<String>()

        for (profile in clientProfiles) {
            val attempt = runCatching {
                val response = innerTubeClient.player(
                    videoId = videoId,
                    profile = profile
                )
                InnerTubeParser.parsePlayerStreamInfo(
                    videoId = videoId,
                    root = response,
                    userAgent = profile.userAgent
                ).getOrThrow()
            }

            if (attempt.isSuccess) {
                val info = attempt.getOrThrow()
                streamCache[videoId] = info
                return Result.success(info)
            } else {
                val msg = attempt.exceptionOrNull()?.message ?: "unknown error"
                errors.add("${profile.clientName}(${profile.clientVersion}): $msg")
            }
        }

        // If all profiles failed due to a stale visitorData token, refresh visitorData once and retry VISIONOS_1_02
        innerTubeClient.ensureVisitorData(forceRefresh = true)
        val retryAttempt = runCatching {
            val profile = InnerTubeClient.PlayerClientProfile.VISIONOS_1_02
            val response = innerTubeClient.player(videoId = videoId, profile = profile)
            InnerTubeParser.parsePlayerStreamInfo(
                videoId = videoId,
                root = response,
                userAgent = profile.userAgent
            ).getOrThrow()
        }
        if (retryAttempt.isSuccess) {
            val info = retryAttempt.getOrThrow()
            streamCache[videoId] = info
            return Result.success(info)
        }

        return Result.failure(
            IOException("Unable to resolve audio stream for $videoId. Attempts: ${errors.joinToString("; ")}")
        )
    }

    private fun cleanSearchSegment(text: String): String {
        return text
            .replace(OFFICIAL_VIDEO_SUFFIX_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun stripTitleDecorations(title: String): String {
        return title
            .replace(PAREN_BRACKET_REGEX, " ")
            .replace(OFFICIAL_VIDEO_SUFFIX_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed
            .replace(DIACRITICS_REGEX, "")
            .lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun splitNormalizedArtists(artist: String): List<String> {
        if (artist.isBlank() || artist.equals("Unknown Artist", ignoreCase = true)) return emptyList()
        return artist
            .split(ARTIST_SPLIT_REGEX)
            .map(::normalizeText)
            .filter { it.isNotBlank() && it != "topic" }
            .map { it.removeSuffix(" topic").trim() }
            .filter { it.isNotBlank() }
    }

    private fun wordOverlapRatio(a: String, b: String): Double {
        val wordsA = a.split(" ").filter { it.isNotBlank() }.toSet()
        val wordsB = b.split(" ").filter { it.isNotBlank() }.toSet()
        if (wordsA.isEmpty() || wordsB.isEmpty()) return 0.0
        val overlap = wordsA.intersect(wordsB).size
        return overlap.toDouble() / minOf(wordsA.size, wordsB.size).toDouble()
    }

    companion object {
        private const val ATV_PREFS_NAME = "treblewave_atv_video_id_cache"
        private const val MIN_ATV_MATCH_SCORE = 60
        private val PAREN_BRACKET_REGEX = Regex("""\s*[\(\[][^\)\]]*[\)\]]""")
        private val OFFICIAL_VIDEO_SUFFIX_REGEX = Regex(
            """\b(official\s+(music\s+)?video|official\s+audio|lyric\s+video|music\s+video|hd|4k)\b""",
            RegexOption.IGNORE_CASE
        )
        private val DIACRITICS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")
        private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
        private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(?:,|&|feat\.?|ft\.?|×|•)\s*""")
        private val UNWANTED_VARIANT_KEYWORDS = listOf(
            "karaoke", "instrumental", "slowed", "sped up", "nightcore", "8d audio", "tribute", "cover"
        )
    }
}
