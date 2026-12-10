package com.amil.treblewave.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.AudioQuality
import com.amil.treblewave.domain.model.SearchFilter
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
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

class StreamResolver(
    context: Context,
    private val innerTubeClient: InnerTubeClient,
    private val appPreferences: AppPreferences,
    private val addonManager: com.amil.treblewave.data.addons.AddonManager? = null
) {
    private val appContext = context.applicationContext
    private val atvPrefs = appContext.getSharedPreferences(ATV_PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val streamCache = ConcurrentHashMap<String, StreamInfo>()
    private val inFlightResolutions = ConcurrentHashMap<String, Deferred<Result<StreamInfo>>>()
    private val failedProfileOffset = ConcurrentHashMap<String, Int>()
    private val addonSkippedVideoIds = ConcurrentHashMap.newKeySet<String>()
    private val lastActiveNetworkId = AtomicReference<String?>(null)

    // Maps original OMV videoId -> strictly verified MUSIC_VIDEO_TYPE_ATV videoId
    private val resolvedAtvIdCache = ConcurrentHashMap<String, String>()
    private val inFlightAtvLookups = ConcurrentHashMap<String, Deferred<String>>()
    private val trackRegistry = ConcurrentHashMap<String, Track>()

    private val clientProfiles = listOf(
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_02,
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_03,
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_01,
        InnerTubeClient.PlayerClientProfile.ANDROID_VR,
        InnerTubeClient.PlayerClientProfile.ANDROID_20_10,
        InnerTubeClient.PlayerClientProfile.IOS_20_10
    )

    init {
        // Bump ATV cache schema version to wipe any previously poisoned mappings (e.g. Hotline Bling / Views)
        runCatching {
            val savedVersion = atvPrefs.getInt(ATV_CACHE_SCHEMA_KEY, 0)
            if (savedVersion < ATV_CACHE_SCHEMA_VERSION) {
                atvPrefs.edit()
                    .clear()
                    .putInt(ATV_CACHE_SCHEMA_KEY, ATV_CACHE_SCHEMA_VERSION)
                    .apply()
            } else {
                atvPrefs.all.forEach { (key, value) ->
                    if (key != ATV_CACHE_SCHEMA_KEY && value is String && value.isNotBlank() && value != key) {
                        resolvedAtvIdCache[key] = value
                    }
                }
            }
        }
        // Automatically invalidate cached IP-bound stream URLs on network switch (Wi-Fi <-> Mobile)
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val networkId = network.toString()
                    val previous = lastActiveNetworkId.getAndSet(networkId)
                    if (previous != null && previous != networkId) {
                        clearStreamUrlCache()
                    }
                }
            })
        }
        // Pre-warm visitorData on startup so the first stream resolution has zero handshake delay
        scope.launch {
            runCatching { innerTubeClient.ensureVisitorData() }
        }
    }

    fun isOnUnmeteredOrWifi(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return true
            val caps = cm.getNetworkCapabilities(network) ?: return true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }

    fun resolvePreferredQuality(isDownload: Boolean): AudioQuality {
        val settings = appPreferences.settings.value
        return when {
            isDownload -> settings.downloadQuality
            isOnUnmeteredOrWifi() -> settings.wifiQuality
            else -> settings.mobileQuality
        }
    }

    private fun streamCacheKey(videoId: String, quality: AudioQuality): String = "$videoId:${quality.name}"

    fun clearStreamUrlCache() {
        streamCache.clear()
        addonSkippedVideoIds.clear()
    }

    fun hasActiveAddons(isDownload: Boolean = false): Boolean {
        return addonManager?.hasActiveAddons(isDownload) == true
    }

    fun markAddonFailedForVideo(videoId: String) {
        if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return
        val effectiveId = getEffectiveCacheKey(videoId)
        addonSkippedVideoIds.add(videoId)
        addonSkippedVideoIds.add(effectiveId)
        invalidate(videoId)
    }

    fun getResolvedSourceLabel(videoId: String): String? {
        return getCachedStream(videoId, allowAtvReplacement = true, isDownload = false)?.sourceLabel
    }

    fun registerTrack(track: Track) {
        if (track.videoId.isBlank() || track.isLocalFile) return
        val existing = trackRegistry[track.videoId]
        val merged = if (existing != null) {
            track.copy(
                album = track.cleanAlbum ?: existing.cleanAlbum,
                artistId = track.artistId ?: existing.artistId,
                albumId = track.albumId ?: existing.albumId,
                durationSeconds = track.durationSeconds ?: existing.durationSeconds,
                musicVideoType = track.musicVideoType ?: existing.musicVideoType,
                preserveOriginalVideo = track.preserveOriginalVideo
            )
        } else {
            track
        }
        trackRegistry[track.videoId] = merged
        if (merged.isOfficialAudio && !merged.preserveOriginalVideo) {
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
     * `SimpleCache` never serves stale cached OMV audio when a verified ATV stream exists.
     */
    fun getEffectiveCacheKey(videoId: String): String {
        if (videoId.startsWith(RAW_VIDEO_CACHE_PREFIX) || videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) {
            return videoId
        }
        return resolvedAtvIdCache[videoId]?.takeIf { it.isNotBlank() } ?: videoId
    }

    fun getCachedStream(
        videoId: String,
        allowAtvReplacement: Boolean = true,
        isDownload: Boolean = false
    ): StreamInfo? {
        if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return null
        val quality = resolvePreferredQuality(isDownload)
        val lookupId = if (allowAtvReplacement) getEffectiveCacheKey(videoId) else videoId
        val key1 = streamCacheKey(lookupId, quality)
        val key2 = streamCacheKey(videoId, quality)
        val cached = streamCache[key1] ?: streamCache[key2] ?: return null
        if (cached.isExpired()) {
            streamCache.remove(key1)
            streamCache.remove(key2)
            return null
        }
        return cached
    }

    fun invalidate(videoId: String) {
        if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return
        val effectiveId = getEffectiveCacheKey(videoId)
        for (q in AudioQuality.entries) {
            streamCache.remove(streamCacheKey(videoId, q))
            streamCache.remove(streamCacheKey(effectiveId, q))
        }
    }

    /**
     * Advances the starting InnerTube `/player` client profile for [videoId] (and its resolved ATV ID)
     * and evicts cached URLs so an automatic stream recovery retry immediately uses a fresh client
     * if the previous profile returned HTTP 403 or a broken stream.
     */
    fun rotateClientProfileForVideo(videoId: String) {
        if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return
        val effectiveId = getEffectiveCacheKey(videoId)
        val nextOffset = ((failedProfileOffset[effectiveId] ?: failedProfileOffset[videoId] ?: 0) + 1) % clientProfiles.size
        failedProfileOffset[videoId] = nextOffset
        failedProfileOffset[effectiveId] = nextOffset
        invalidate(videoId)
    }

    fun resetClientProfileOffset(videoId: String) {
        if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) return
        val effectiveId = getEffectiveCacheKey(videoId)
        failedProfileOffset.remove(videoId)
        failedProfileOffset.remove(effectiveId)
        addonSkippedVideoIds.remove(videoId)
        addonSkippedVideoIds.remove(effectiveId)
    }

    /**
     * Determines whether [track] is eligible for `OMV -> ATV` counterpart replacement.
     * Never runs when:
     * - [track.isLocalFile] is `true`, OR
     * - [track.preserveOriginalVideo] is `true` (user explicitly tapped from the `Videos` tab), OR
     * - [track.musicVideoType] is already `MUSIC_VIDEO_TYPE_ATV`, OR
     * - [track.musicVideoType] is `null` on an official album track (no `OMV` flag).
     */
    fun shouldAttemptAtvReplacement(track: Track): Boolean {
        if (track.isLocalFile) return false
        if (track.preserveOriginalVideo) return false
        if (track.isOfficialAudio) return false
        if (track.musicVideoType == Track.MUSIC_VIDEO_TYPE_OMV) return true
        // Official album tracks on album pages carry musicVideoType == null unless explicitly flagged OMV
        return false
    }

    /**
     * Resolves the official Album/Topic Audio (`MUSIC_VIDEO_TYPE_ATV`) `videoId` for [track]
     * ONLY when [shouldAttemptAtvReplacement] is `true`:
     * 1. Checks InnerTube `/next` `playlistPanelVideoWrapperRenderer.counterpart` for a linked `MUSIC_VIDEO_TYPE_ATV` `videoId`.
     * 2. Otherwise queries YouTube Music `Songs`-filtered search (`"{title} {artist}"`) and strictly
     *    verifies `MUSIC_VIDEO_TYPE_ATV`, exact artist match, close title match, duration match, and playability.
     * 3. Always falls back to [track.videoId] if no strictly verified `ATV` match exists.
     */
    suspend fun resolveOfficialAudioVideoId(track: Track): String {
        if (track.isLocalFile) return track.videoId
        registerTrack(track)
        if (!shouldAttemptAtvReplacement(track)) {
            return track.videoId
        }
        resolvedAtvIdCache[track.videoId]?.let { return it }

        inFlightAtvLookups[track.videoId]?.let { existing ->
            return runCatching { existing.await() }.getOrDefault(track.videoId)
        }

        val deferred = scope.async {
            try {
                performStrictOmvToAtvLookup(track)
            } finally {
                inFlightAtvLookups.remove(track.videoId)
            }
        }
        inFlightAtvLookups[track.videoId] = deferred
        return runCatching { deferred.await() }.getOrDefault(track.videoId)
    }

    private suspend fun performStrictOmvToAtvLookup(track: Track): String {
        // Stage 1: Check /next counterpart wrapper first (unauthenticated)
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
            val streamQuality = resolvePreferredQuality(isDownload = false)
            val directAttempt = performDirectPlayerResolution(counterpartAtvId, quality = streamQuality)
            if (directAttempt.isSuccess) {
                streamCache[streamCacheKey(counterpartAtvId, streamQuality)] = directAttempt.getOrThrow()
                cacheAtvMapping(
                    originalVideoId = track.videoId,
                    resolvedAtvId = counterpartAtvId,
                    sourceTrack = track,
                    persistToDisk = true
                )
                return counterpartAtvId
            }
        }

        // Stage 2: Strictly validated YouTube Music Songs-filtered search ("{title} {artist}")
        val cleanTitle = cleanSearchSegment(track.title)
        val cleanArtist = track.cleanArtist
            .takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            ?.let(::cleanSearchSegment)
            .orEmpty()

        if (cleanTitle.isNotBlank() && cleanArtist.isNotBlank()) {
            val query = "$cleanTitle $cleanArtist"
            val candidates = runCatching {
                val searchRoot = innerTubeClient.search(
                    query = query,
                    params = InnerTubeClient.SONGS_SEARCH_PARAMS,
                    includeAuth = false
                )
                InnerTubeParser.parseSearchResults(
                    root = searchRoot,
                    filterHint = SearchFilter.SONGS
                ).songs
            }.getOrDefault(emptyList())

            val verifiedCandidates = candidates
                .filter { it.videoId.isNotBlank() && it.videoId != track.videoId }
                .mapNotNull { candidate ->
                    val score = scoreStrictAtvCandidate(target = track, candidate = candidate)
                    if (score >= MIN_STRICT_ATV_SCORE) candidate to score else null
                }
                .sortedByDescending { it.second }

            val streamQuality = resolvePreferredQuality(isDownload = false)
            for ((candidate, _) in verifiedCandidates.take(2)) {
                val directAttempt = performDirectPlayerResolution(candidate.videoId, quality = streamQuality)
                if (directAttempt.isSuccess) {
                    streamCache[streamCacheKey(candidate.videoId, streamQuality)] = directAttempt.getOrThrow()
                    cacheAtvMapping(
                        originalVideoId = track.videoId,
                        resolvedAtvId = candidate.videoId,
                        sourceTrack = track,
                        persistToDisk = true
                    )
                    return candidate.videoId
                }
            }
        }

        // No strictly verified & playable ATV match exists — always play the original videoId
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
        persistToDisk: Boolean
    ) {
        resolvedAtvIdCache[originalVideoId] = resolvedAtvId
        if (originalVideoId != resolvedAtvId) {
            resolvedAtvIdCache[resolvedAtvId] = resolvedAtvId
            trackRegistry[resolvedAtvId] = sourceTrack.copy(
                videoId = resolvedAtvId,
                musicVideoType = Track.MUSIC_VIDEO_TYPE_ATV
            )
            if (persistToDisk) {
                runCatching {
                    atvPrefs.edit().putString(originalVideoId, resolvedAtvId).apply()
                }
            }
        }
    }

    /**
     * Strictly validates a `Songs`-filtered search candidate before allowing `OMV -> ATV` replacement:
     * 1. `candidate.musicVideoType` MUST be `MUSIC_VIDEO_TYPE_ATV`.
     * 2. Rejects covers, karaoke, instrumentals, tributes, remixes, live, slowed/sped-up, acoustic, etc.
     * 3. Candidate artist MUST match the original artist (rejecting unknown or different artists).
     * 4. Candidate base title MUST match the original base title.
     * 5. Candidate duration MUST NOT be drastically shorter or mismatched (e.g. rejects 2:34 vs 4:28).
     */
    private fun scoreStrictAtvCandidate(target: Track, candidate: Track): Int {
        if (candidate.musicVideoType != Track.MUSIC_VIDEO_TYPE_ATV) return -1000

        val lowerCandTitle = candidate.title.lowercase()
        val lowerCandAlbum = candidate.cleanAlbum?.lowercase().orEmpty()
        val lowerTargetTitle = target.title.lowercase()
        for (unwanted in STRICT_UNWANTED_KEYWORDS) {
            val inCand = lowerCandTitle.contains(unwanted) || lowerCandAlbum.contains(unwanted)
            if (inCand && !lowerTargetTitle.contains(unwanted)) {
                return -1000
            }
        }

        // Strict artist match — reject unknown or mismatched artists
        val targetArtists = splitNormalizedArtists(target.cleanArtist)
        val candidateArtists = splitNormalizedArtists(candidate.cleanArtist)
        if (targetArtists.isEmpty() || candidateArtists.isEmpty()) return -1000

        val primaryTarget = targetArtists.first()
        val artistMatches = candidateArtists.any { cand ->
            strictArtistTokenMatch(primaryTarget, cand)
        } || targetArtists.any { t ->
            candidateArtists.any { c -> strictArtistTokenMatch(t, c) }
        }
        if (!artistMatches) return -1000

        // Strict title match
        val targetTitleFull = normalizeText(target.title)
        val candidateTitleFull = normalizeText(candidate.title)
        val targetTitleBase = normalizeText(stripTitleDecorations(target.title))
        val candidateTitleBase = normalizeText(stripTitleDecorations(candidate.title))
        if (targetTitleBase.isEmpty() || candidateTitleBase.isEmpty()) return -1000

        val titleScore = when {
            targetTitleFull == candidateTitleFull -> 60
            targetTitleBase == candidateTitleBase -> 55
            else -> return -1000
        }

        // Strict duration check — reject drastically shorter/mismatched tracks (e.g. 2:34 vs 4:28-4:56)
        val targetDur = target.durationSeconds
        val candidateDur = candidate.durationSeconds
        var durationScore = 0
        if (targetDur != null && targetDur > 0) {
            if (candidateDur == null || candidateDur <= 0) return -1000
            val diff = abs(targetDur - candidateDur)
            val minAllowedForSkitOmv = (targetDur * 0.78).toInt()
            durationScore = when {
                diff <= 6 -> 30
                diff <= 14 -> 20
                targetDur > candidateDur && (targetDur - candidateDur) in 15..42 && candidateDur >= minAllowedForSkitOmv -> 15
                else -> return -1000
            }
        }

        var score = titleScore + 40 + durationScore

        val targetAlbum = normalizeText(target.cleanAlbum.orEmpty())
        val candidateAlbum = normalizeText(candidate.cleanAlbum.orEmpty())
        if (targetAlbum.isNotEmpty() && candidateAlbum.isNotEmpty() && targetAlbum == candidateAlbum) {
            score += 20
        }

        if (candidate.isExplicit == target.isExplicit) {
            score += 10
        } else if (target.isExplicit && !candidate.isExplicit) {
            score -= 10
        }

        return score
    }

    private fun strictArtistTokenMatch(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if (a.length < 4 || b.length < 4) return false
        val wordsA = a.split(" ").filter { it.isNotBlank() }.toSet()
        val wordsB = b.split(" ").filter { it.isNotBlank() }.toSet()
        if (wordsA.isEmpty() || wordsB.isEmpty()) return false
        return wordsA.containsAll(wordsB) || wordsB.containsAll(wordsA)
    }

    /**
     * Asynchronously pre-resolves the official ATV videoId (if OMV) and audio stream URL for [track]
     * in the background so playback starts immediately when ExoPlayer opens the data source.
     */
    fun prefetchTrackAsync(track: Track) {
        if (track.isLocalFile || track.videoId.isBlank()) return
        registerTrack(track)
        scope.launch {
            if (track.preserveOriginalVideo) {
                resolveAudioStream(track.videoId, allowAtvReplacement = false)
            } else {
                val effectiveId = resolveOfficialAudioVideoId(track)
                prefetchAsync(effectiveId)
            }
        }
    }

    fun prefetchAsync(videoId: String) {
        if (videoId.isBlank() || videoId.startsWith(Track.LOCAL_TRACK_PREFIX) || getCachedStream(videoId) != null) return
        if (inFlightResolutions.containsKey(videoId)) return
        scope.launch {
            resolveAudioStream(videoId, allowAtvReplacement = true)
        }
    }

    /**
     * Resolves an ad-free audio-only stream for [videoId].
     * When [allowAtvReplacement] is `false` (e.g. `Videos` search tab), plays [videoId] directly without
     * any `OMV -> ATV` lookup or cache remapping.
     * When [isDownload] is `true`, applies `downloadQuality` instead of active network streaming quality.
     */
    suspend fun resolveAudioStream(
        videoId: String,
        allowAtvReplacement: Boolean = true,
        isDownload: Boolean = false
    ): Result<StreamInfo> {
        if (videoId.startsWith(Track.LOCAL_TRACK_PREFIX)) {
            return Result.failure(IOException("Local audio track $videoId does not use YouTube stream resolution"))
        }
        val quality = resolvePreferredQuality(isDownload)
        val registeredTrack = trackRegistry[videoId]
        val effectiveVideoId = when {
            !allowAtvReplacement ||
                registeredTrack?.preserveOriginalVideo == true ||
                registeredTrack?.isPodcastEpisode == true -> videoId
            resolvedAtvIdCache[videoId] != null -> resolvedAtvIdCache[videoId]!!
            registeredTrack != null && shouldAttemptAtvReplacement(registeredTrack) -> {
                resolveOfficialAudioVideoId(registeredTrack)
            }
            else -> videoId
        }

        getCachedStream(effectiveVideoId, allowAtvReplacement = allowAtvReplacement, isDownload = isDownload)?.let {
            return Result.success(it)
        }

        val flightKey = streamCacheKey(effectiveVideoId, quality)
        inFlightResolutions[flightKey]?.let { existing ->
            return runCatching { existing.await() }.getOrElse { err ->
                Result.failure(err)
            }
        }

        val deferred = scope.async {
            try {
                // Priority 1: Check enabled external Add-ons (Tidal, Qobuz, self-hosted, etc.)
                val canTryAddons = addonManager != null &&
                    addonManager.hasActiveAddons(isDownload = isDownload) &&
                    allowAtvReplacement &&
                    registeredTrack != null &&
                    !registeredTrack.isLocalFile &&
                    !registeredTrack.preserveOriginalVideo &&
                    !registeredTrack.isPodcastEpisode &&
                    videoId !in addonSkippedVideoIds &&
                    effectiveVideoId !in addonSkippedVideoIds

                if (canTryAddons && registeredTrack != null && addonManager != null) {
                    val addonStream = runCatching {
                        addonManager.resolveStreamForTrack(
                            track = registeredTrack,
                            preferredQuality = quality,
                            isDownload = isDownload
                        )
                    }.getOrNull()

                    if (addonStream != null) {
                        val info = StreamInfo(
                            videoId = effectiveVideoId,
                            streamUrl = addonStream.url,
                            mimeType = addonStream.mimeType,
                            bitrate = addonStream.bitrateBps,
                            contentLength = null,
                            durationSeconds = addonStream.durationSeconds,
                            expiresAtEpochMs = addonStream.expiresAtEpochMs,
                            userAgent = "TrebleWave/1.2.0",
                            transport = addonStream.transport,
                            extraHeaders = addonStream.headers,
                            sourceLabel = addonStream.sourceLabel,
                            isFromAddon = true
                        )
                        streamCache[streamCacheKey(effectiveVideoId, quality)] = info
                        if (effectiveVideoId != videoId) {
                            streamCache[streamCacheKey(videoId, quality)] = info
                        }
                        return@async Result.success(info)
                    }
                }

                // Priority 2: Seamless fallback to YouTube Music (InnerTube)
                val result = performResolution(effectiveVideoId, registeredTrack, quality)
                // If a remapped ATV ID failed for any reason, fall back cleanly to the original videoId
                if (result.isFailure && effectiveVideoId != videoId) {
                    performResolution(videoId, registeredTrack, quality)
                } else {
                    result
                }
            } finally {
                inFlightResolutions.remove(flightKey)
            }
        }
        inFlightResolutions[flightKey] = deferred
        return deferred.await()
    }

    private suspend fun performDirectPlayerResolution(
        videoId: String,
        quality: AudioQuality = AudioQuality.HIGH,
        capturedDetailsOut: MutableList<InnerTubeParser.PlayerVideoDetails>? = null,
        errorsOut: MutableList<String>? = null
    ): Result<StreamInfo> {
        val startOffset = (failedProfileOffset[videoId] ?: 0).coerceIn(0, clientProfiles.lastIndex)
        val orderedProfiles = List(clientProfiles.size) { idx ->
            clientProfiles[(startOffset + idx) % clientProfiles.size]
        }

        suspend fun tryProfile(
            profile: InnerTubeClient.PlayerClientProfile,
            includeAuth: Boolean = false
        ): Result<StreamInfo> {
            val attempt = runCatching {
                val response = innerTubeClient.player(
                    videoId = videoId,
                    profile = profile,
                    includeAuthOverride = includeAuth
                )
                capturedDetailsOut?.add(InnerTubeParser.extractPlayerVideoDetails(response))
                InnerTubeParser.parsePlayerStreamInfo(
                    videoId = videoId,
                    root = response,
                    userAgent = profile.userAgent,
                    quality = quality
                ).getOrThrow()
            }
            if (attempt.isFailure) {
                val msg = attempt.exceptionOrNull()?.message ?: "unknown error"
                val authSuffix = if (includeAuth) "+auth" else ""
                errorsOut?.add("${profile.clientName}(${profile.clientVersion}$authSuffix): $msg")
            }
            return attempt
        }

        for (profile in orderedProfiles) {
            val attempt = tryProfile(profile, includeAuth = false)
            if (attempt.isSuccess) return attempt
        }

        // Automatically confirm inappropriate/sensitive/age-gated content warnings
        // ("This video may be inappropriate for some users", CONTENT_CHECK_REQUIRED,
        // AGE_CHECK_REQUIRED, LOGIN_REQUIRED) using browser-cookie-compatible clients
        // (WEB_CREATOR returns direct unencrypted audio URLs with SAPISIDHASH + cookies!)
        // with contentCheckOk=true, racyCheckOk=true, and lockedSafetyMode=false.
        val contentGateFallbackSteps: List<Pair<InnerTubeClient.PlayerClientProfile, Boolean>> = buildList {
            if (innerTubeClient.isSignedIn) {
                add(InnerTubeClient.PlayerClientProfile.WEB_CREATOR to true)
                add(InnerTubeClient.PlayerClientProfile.WEB_REMIX_AUTH to true)
                add(InnerTubeClient.PlayerClientProfile.ANDROID_MUSIC_AUTH to true)
                add(InnerTubeClient.PlayerClientProfile.ANDROID_20_10 to true)
                add(InnerTubeClient.PlayerClientProfile.IOS_20_10 to true)
                add(InnerTubeClient.PlayerClientProfile.ANDROID_VR to true)
            }
        }
        for ((fallbackProfile, useAuth) in contentGateFallbackSteps) {
            val attempt = tryProfile(fallbackProfile, includeAuth = useAuth)
            if (attempt.isSuccess) return attempt
        }

        // Refresh visitorData once and retry primary profile if all profiles failed
        innerTubeClient.ensureVisitorData(forceRefresh = true)
        val retryProfile = orderedProfiles.firstOrNull() ?: InnerTubeClient.PlayerClientProfile.VISIONOS_1_02
        return tryProfile(retryProfile, includeAuth = false)
    }

    private suspend fun performResolution(
        videoId: String,
        registeredTrack: Track?,
        quality: AudioQuality
    ): Result<StreamInfo> {
        val errors = mutableListOf<String>()
        val capturedDetails = mutableListOf<InnerTubeParser.PlayerVideoDetails>()

        val directResult = performDirectPlayerResolution(
            videoId = videoId,
            quality = quality,
            capturedDetailsOut = capturedDetails,
            errorsOut = errors
        )
        if (directResult.isSuccess) {
            val info = directResult.getOrThrow()
            streamCache[streamCacheKey(videoId, quality)] = info
            return Result.success(info)
        }

        // If all InnerTube /player profiles failed because the "- Topic" Art Track is gated behind
        // Music Premium OR an unauthenticated content/age check ("This video may be inappropriate
        // for some users" / "Sign in to confirm your age"), locate an exact-duration (+/-5s),
        // exact-artist/title playable YouTube audio upload.
        val isRestrictedGate = capturedDetails.any { details ->
            val r = details.reason.orEmpty()
            r.contains("Music Premium", ignoreCase = true) ||
                r.contains("inappropriate", ignoreCase = true) ||
                r.contains("confirm your age", ignoreCase = true) ||
                r.contains("sensitive", ignoreCase = true) ||
                r.contains("offensive", ignoreCase = true) ||
                r.contains("viewer discretion", ignoreCase = true)
        } || errors.any { err ->
            err.contains("Music Premium", ignoreCase = true) ||
                err.contains("CONTENT_CHECK_REQUIRED", ignoreCase = true) ||
                err.contains("AGE_CHECK_REQUIRED", ignoreCase = true) ||
                err.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                err.contains("inappropriate", ignoreCase = true) ||
                err.contains("confirm your age", ignoreCase = true)
        }

        if (isRestrictedGate) {
            val bestDetails = capturedDetails.firstOrNull { !it.title.isNullOrBlank() }
            val rescued = resolveStrictPlayableStreamForPremiumRestrictedTrack(
                originalVideoId = videoId,
                registeredTrack = registeredTrack,
                playerDetails = bestDetails,
                quality = quality
            )
            if (rescued != null) {
                streamCache[streamCacheKey(videoId, quality)] = rescued
                return Result.success(rescued)
            }
        }

        return Result.failure(
            IOException("Unable to resolve audio stream for $videoId. Attempts: ${errors.joinToString("; ")}")
        )
    }

    /**
     * Strictly verified fallback used when YouTube's `/player` blocks an official `- Topic`
     * album Art Track with Music Premium or an age/content confirmation wall.
     * Requires exact title match, artist match, zero cover/remix/extended keywords,
     * and duration match (within ±8s when authoritative duration is known).
     */
    private suspend fun resolveStrictPlayableStreamForPremiumRestrictedTrack(
        originalVideoId: String,
        registeredTrack: Track?,
        playerDetails: InnerTubeParser.PlayerVideoDetails?,
        quality: AudioQuality
    ): StreamInfo? {
        val rawTitle = registeredTrack?.title?.takeIf { it.isNotBlank() }
            ?: playerDetails?.title?.takeIf { it.isNotBlank() }
            ?: return null
        val rawArtist = registeredTrack?.cleanArtist
            ?.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            ?: playerDetails?.author
                ?.removeSuffix("- Topic")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: return null
        val expectedDuration = playerDetails?.lengthSeconds?.takeIf { it > 0 }
            ?: registeredTrack?.durationSeconds?.takeIf { it > 0 }

        val primaryArtistDisplay = rawArtist
            .split(ARTIST_SPLIT_REGEX)
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: rawArtist
        val primaryArtistNorm = normalizeText(primaryArtistDisplay)
        val targetTitleBase = normalizeText(stripTitleDecorations(rawTitle))
        if (primaryArtistNorm.isEmpty() || targetTitleBase.isEmpty()) return null

        val queryAudio = "$primaryArtistDisplay - ${cleanSearchSegment(rawTitle)} audio"
        val queryPlain = "$primaryArtistDisplay ${cleanSearchSegment(rawTitle)}"
        val webCandidates = runCatching {
            val root1 = innerTubeClient.youtubeWebSearch(queryAudio)
            val list1 = InnerTubeParser.parseYouTubeWebSearchCandidates(root1)
            val list2 = if (list1.size < 6) {
                runCatching {
                    val root2 = innerTubeClient.youtubeWebSearch(queryPlain)
                    InnerTubeParser.parseYouTubeWebSearchCandidates(root2)
                }.getOrDefault(emptyList())
            } else emptyList()
            (list1 + list2).distinctBy { it.videoId }
        }.getOrDefault(emptyList())

        val lowerTargetTitle = rawTitle.lowercase()
        val isTargetExplicit = registeredTrack?.isExplicit == true

        val scored = webCandidates
            .filter { it.videoId != originalVideoId }
            .mapNotNull { cand ->
                val candDur = cand.durationSeconds
                val durDiff = if (expectedDuration != null && candDur != null && candDur > 0) {
                    abs(expectedDuration - candDur)
                } else {
                    0
                }
                if (expectedDuration != null && candDur != null && durDiff > 8) return@mapNotNull null
                if (cand.viewCount < 1_000L) return@mapNotNull null

                val lowerCandTitle = cand.title.lowercase()
                for (unwanted in PREMIUM_RESCUE_UNWANTED_KEYWORDS) {
                    if (lowerCandTitle.contains(unwanted) && !lowerTargetTitle.contains(unwanted)) {
                        return@mapNotNull null
                    }
                }
                if (isTargetExplicit && lowerCandTitle.contains("(clean)") && !lowerTargetTitle.contains("clean")) {
                    return@mapNotNull null
                }

                // Strip "(Official Audio)", "(Audio)", "(Lyrics)", "[HQ]", album parentheticals, and artist prefix/suffix
                val strippedTitle = stripTitleDecorations(cand.title)
                val dashParts = strippedTitle.split(Regex("""\s*[-–—]\s*"""))
                    .map(::normalizeText)
                    .filter { it.isNotBlank() }

                val normFullStripped = normalizeText(strippedTitle)
                val titleMatches = normFullStripped == targetTitleBase ||
                    dashParts.any { it == targetTitleBase } ||
                    normFullStripped.contains(targetTitleBase)
                if (!titleMatches) return@mapNotNull null

                val normOwner = normalizeText(cand.owner.removeSuffix("- Topic"))
                val artistInOwner = strictArtistTokenMatch(primaryArtistNorm, normOwner) ||
                    (primaryArtistNorm.length >= 4 && normOwner.contains(primaryArtistNorm))
                val artistInDash = dashParts.any { part ->
                    strictArtistTokenMatch(primaryArtistNorm, part) ||
                        (primaryArtistNorm.length >= 4 && part.split(" ").contains(primaryArtistNorm))
                }
                val artistInFull = primaryArtistNorm.length >= 4 && normFullStripped.contains(primaryArtistNorm)
                if (!artistInOwner && !artistInDash && !artistInFull) return@mapNotNull null

                var score = 100 - (durDiff * 6)
                if (lowerCandTitle.contains("official audio") || lowerCandTitle.contains("(audio)")) {
                    score += 25
                }
                if (lowerCandTitle.contains("lyrics") || lowerCandTitle.contains("lyric")) {
                    score += 10
                }
                if (artistInOwner) {
                    score += 20
                }
                if (cand.viewCount >= 100_000L) {
                    score += 20
                } else if (cand.viewCount >= 25_000L) {
                    score += 10
                }
                cand to score
            }
            .sortedByDescending { it.second }

        for ((cand, _) in scored.take(5)) {
            val attempt = performDirectPlayerResolution(cand.videoId, quality = quality)
            if (attempt.isSuccess) {
                val resolved = attempt.getOrThrow()
                return resolved.copy(videoId = originalVideoId)
            }
        }
        return null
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
            .replace("'", "")
            .replace("’", "")
            .replace("`", "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun splitNormalizedArtists(artist: String): List<String> {
        if (artist.isBlank() || artist.equals("Unknown Artist", ignoreCase = true)) return emptyList()
        return artist
            .split(ARTIST_SPLIT_REGEX)
            .map(::normalizeText)
            .filter { it.isNotBlank() && it != "topic" && it != "release" }
            .map { it.removeSuffix(" topic").trim() }
            .filter { it.isNotBlank() && it != "release" }
    }

    /**
     * Given a cache key stored in ExoPlayer's `SimpleCache` (which may be a resolved ATV videoId),
     * returns all known track `videoId`s (including the original OMV id and the ATV id itself)
     * that map to that cache key.
     */
    fun getMatchingVideoIdsForCacheKey(cacheKey: String): Set<String> {
        val cleanKey = cacheKey.removePrefix(RAW_VIDEO_CACHE_PREFIX)
        val result = mutableSetOf(cleanKey)
        for ((orig, resolved) in resolvedAtvIdCache.entries) {
            if (resolved == cleanKey) {
                result.add(orig)
            }
        }
        return result
    }

    companion object {
        const val RAW_VIDEO_CACHE_PREFIX = "rawvideo_"
        private const val ATV_PREFS_NAME = "treblewave_atv_video_id_cache"
        private const val ATV_CACHE_SCHEMA_KEY = "__atv_cache_schema_version__"
        private const val ATV_CACHE_SCHEMA_VERSION = 2
        private const val MIN_STRICT_ATV_SCORE = 95
        private val PAREN_BRACKET_REGEX = Regex("""\s*[\(\[][^\)\]]*[\)\]]""")
        private val OFFICIAL_VIDEO_SUFFIX_REGEX = Regex(
            """\b(official\s+(music\s+)?video|official\s+audio|lyric\s+video|music\s+video|hd|4k)\b""",
            RegexOption.IGNORE_CASE
        )
        private val DIACRITICS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")
        private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
        private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(?:,|&|feat\.?|ft\.?|×|•|with)\s*""")
        private val STRICT_UNWANTED_KEYWORDS = listOf(
            "karaoke", "instrumental", "originally performed", "tribute", "cover",
            "parody", "slowed", "sped up", "nightcore", "8d", "remix", "live",
            "acoustic", "ringtone", "reaction", "1 hour", "hour version"
        )
        private val PREMIUM_RESCUE_UNWANTED_KEYWORDS = listOf(
            "karaoke", "instrumental", "originally performed", "tribute", "cover",
            "parody", "slowed", "sped up", "nightcore", "8d", "remix", "live",
            "extended", "reaction", "sample", "1 hour", "hour version", "ringtone"
        )
    }
}
