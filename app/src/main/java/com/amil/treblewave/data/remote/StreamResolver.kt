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
        // Hydrate persisted OMV -> ATV mappings so repeat plays are instant.
        // Ignore identity mappings (key == value) from older sessions so previously unresolved
        // OMV tracks can be upgraded by the 3-stage ATV resolver.
        runCatching {
            atvPrefs.all.forEach { (key, value) ->
                if (value is String && value.isNotBlank() && value != key) {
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
                artistId = track.artistId ?: existing.artistId,
                albumId = track.albumId ?: existing.albumId,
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

    fun getRegisteredTrack(videoId: String): Track? {
        return trackRegistry[videoId]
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
     * 2. Fetches InnerTube `/next` (with the album's `OLAK5uy_...` playlistId or `RDAMVM<videoId>`)
     *    and inspects `playlistPanelVideoWrapperRenderer` for a `MUSIC_VIDEO_TYPE_ATV` `primaryRenderer` or `counterpart`.
     * 3. Searches YouTube Music with the `Songs` filter (`"{title} {artist} {album}"` and `"{title} {artist}"`).
     * 4. As a final fallback for tracks whose ATV entry is hidden from `Songs` search (e.g. Drake - "Hotline Bling"),
     *    searches for the auto-generated Art Track / Official Album Audio (`"{title}" "{artist}" "Provided to YouTube"`
     *    and `"{artist} {title} Official Audio"`), matching title, artist, and album duration (~4:27 vs 4:56 OMV).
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
        // Stage 1: Check /next counterpart wrapper first (with OLAK5uy_... album audioPlaylistId or RDAMVM radio playlistId)
        val nextPlaylistId = track.albumId?.takeIf { it.startsWith("OLAK5uy_") }
            ?: "RDAMVM${track.videoId}"
        val counterpartAtvId = runCatching {
            val nextRoot = innerTubeClient.next(
                videoId = track.videoId,
                playlistId = nextPlaylistId,
                includeAuth = false
            )
            InnerTubeParser.extractCounterpartAtvVideoId(
                root = nextRoot,
                targetVideoId = track.videoId
            )
        }.getOrNull()

        if (!counterpartAtvId.isNullOrBlank() && counterpartAtvId != track.videoId) {
            cacheAtvMapping(
                originalVideoId = track.videoId,
                resolvedAtvId = counterpartAtvId,
                sourceTrack = track,
                persistToDisk = true
            )
            return counterpartAtvId
        }

        // Stage 2: Query YouTube Music Songs-filtered search ("{title} {artist} {album}" and "{title} {artist}") without user cookies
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
                InnerTubeParser.parseSearchResults(searchRoot, filterHint = com.amil.treblewave.domain.model.SearchFilter.SONGS).songs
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
                    sourceTrack = track,
                    persistToDisk = true
                )
                return resolvedId
            }
        }

        // Stage 3: Final fallback for edge-case tracks (e.g. Drake - "Hotline Bling") whose official album audio
        // is not indexed under `MUSIC_VIDEO_TYPE_ATV` in Songs search.
        if (cleanTitle.isNotBlank() && cleanArtist.isNotBlank()) {
            val artTrackQueries = listOf(
                "\"$cleanTitle\" \"$cleanArtist\" \"Provided to YouTube\"",
                "$cleanArtist $cleanTitle Official Audio"
            )
            for (artQuery in artTrackQueries) {
                val parsed = runCatching {
                    val searchRoot = innerTubeClient.search(
                        query = artQuery,
                        params = null,
                        includeAuth = false
                    )
                    InnerTubeParser.parseSearchResults(searchRoot)
                }.getOrNull() ?: continue

                val allCandidates = (parsed.songs + parsed.videos)
                    .distinctBy { it.videoId }
                    .filter { it.videoId.isNotBlank() && it.videoId != track.videoId }

                val bestFallback = allCandidates
                    .map { candidate ->
                        candidate to scoreOfficialAudioFallbackCandidate(target = track, candidate = candidate)
                    }
                    .maxByOrNull { it.second }

                if (bestFallback != null && bestFallback.second >= MIN_OFFICIAL_AUDIO_FALLBACK_SCORE) {
                    val resolvedId = bestFallback.first.videoId
                    cacheAtvMapping(
                        originalVideoId = track.videoId,
                        resolvedAtvId = resolvedId,
                        sourceTrack = track,
                        persistToDisk = true
                    )
                    return resolvedId
                }
            }
        }

        // No separate ATV/Official Audio counterpart found; keep original videoId in session memory only
        cacheAtvMapping(
            originalVideoId = track.videoId,
            resolvedAtvId = track.videoId,
            sourceTrack = track,
            persistToDisk = false
        )
        return track.videoId
    }

    private fun cacheAtvMapping(
        originalVideoId: String,
        resolvedAtvId: String,
        sourceTrack: Track,
        persistToDisk: Boolean = true
    ) {
        resolvedAtvIdCache[originalVideoId] = resolvedAtvId
        resolvedAtvIdCache[resolvedAtvId] = resolvedAtvId
        trackRegistry[resolvedAtvId] = sourceTrack.copy(
            videoId = resolvedAtvId,
            musicVideoType = Track.MUSIC_VIDEO_TYPE_ATV
        )
        if (persistToDisk && originalVideoId != resolvedAtvId) {
            runCatching {
                atvPrefs.edit().putString(originalVideoId, resolvedAtvId).apply()
            }
        }
    }

    private fun scoreOfficialAudioFallbackCandidate(target: Track, candidate: Track): Int {
        val lowerCandTitle = candidate.title.lowercase()
        val lowerTargetTitle = target.title.lowercase()

        // Reject covers, remixes, karaoke, instrumentals, slowed, sped-up, parody, live, etc.
        for (unwanted in FALLBACK_UNWANTED_KEYWORDS) {
            if (lowerCandTitle.contains(unwanted) && !lowerTargetTitle.contains(unwanted)) {
                return -1000
            }
        }

        // Candidate must either be ATV, a "- Topic" channel, or explicitly labeled "(Official Audio)" / "Official Audio"
        val isExplicitOfficialAudio = candidate.isOfficialAudio ||
            candidate.artist.endsWith("- Topic", ignoreCase = true) ||
            candidate.artist.equals("Release - Topic", ignoreCase = true) ||
            lowerCandTitle.contains("official audio") ||
            lowerCandTitle.contains("(audio)")
        if (!isExplicitOfficialAudio) {
            return -1000
        }

        val targetArtists = splitNormalizedArtists(target.artist)
        val primaryTargetArtist = targetArtists.firstOrNull().orEmpty()
        if (primaryTargetArtist.isEmpty()) return -1000

        // Strip leading "Artist - " prefix from candidate title (e.g. "Drake - Hotline Bling (Official Audio)")
        val normalizedCandRawTitle = normalizeText(candidate.title)
        val strippedCandTitle = normalizeText(
            stripTitleDecorations(candidate.title)
                .replace(Regex("""^(?i)\Q${target.artist.trim()}\E\s*[-–—:]\s*"""), "")
        )
        val targetTitleBase = normalizeText(stripTitleDecorations(target.title))

        val titleMatches = strippedCandTitle == targetTitleBase ||
            (targetTitleBase.isNotEmpty() && strippedCandTitle.contains(targetTitleBase))
        if (!titleMatches) {
            return -1000
        }

        val candidateArtists = splitNormalizedArtists(candidate.artist)
        val artistMatchesInChannel = candidateArtists.any { cand ->
            cand == primaryTargetArtist || cand.contains(primaryTargetArtist) || primaryTargetArtist.contains(cand)
        }
        val artistMatchesInTitle = normalizedCandRawTitle.startsWith("$primaryTargetArtist ") ||
            normalizedCandRawTitle.contains(" $primaryTargetArtist ")

        if (!artistMatchesInChannel && !artistMatchesInTitle) {
            return -1000
        }

        var score = 60
        if (strippedCandTitle == targetTitleBase) score += 25
        if (lowerCandTitle.contains("official audio")) score += 25
        if (candidate.isOfficialAudio || candidate.artist.endsWith("- Topic", ignoreCase = true)) score += 25

        val targetDur = target.durationSeconds
        val candidateDur = candidate.durationSeconds
        if (targetDur != null && candidateDur != null && targetDur > 0 && candidateDur > 0) {
            val diff = abs(targetDur - candidateDur)
            when {
                // Exact match to album track duration (e.g. Views lists Hotline Bling as 4:28 / 268s)
                diff <= 5 -> score += 25
                // Or ~15-40s shorter than an OMV with an intro/outro skit (e.g. 4:28 audio vs 4:56 OMV)
                targetDur > candidateDur && (targetDur - candidateDur) in 12..45 -> score += 20
                diff > 60 -> score -= 40
            }
        }

        return score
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

    /**
     * Given a cache key stored in ExoPlayer's `SimpleCache` (which may be a resolved ATV videoId),
     * returns all known track `videoId`s (including the original OMV id and the ATV id itself)
     * that map to that cache key.
     */
    fun getMatchingVideoIdsForCacheKey(cacheKey: String): Set<String> {
        val result = mutableSetOf(cacheKey)
        for ((orig, resolved) in resolvedAtvIdCache.entries) {
            if (resolved == cacheKey) {
                result.add(orig)
            }
        }
        return result
    }

    companion object {
        private const val ATV_PREFS_NAME = "treblewave_atv_video_id_cache"
        private const val MIN_ATV_MATCH_SCORE = 60
        private const val MIN_OFFICIAL_AUDIO_FALLBACK_SCORE = 85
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
        private val FALLBACK_UNWANTED_KEYWORDS = listOf(
            "karaoke", "instrumental", "slowed", "sped up", "nightcore", "8d audio", "tribute",
            "cover", "parody", "remix", "live", "reaction", "1 hour", "hour version", "ringtone"
        )
    }
}
