package com.amil.treblewave.data.remote

import com.amil.treblewave.domain.model.StreamInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class StreamResolver(
    private val innerTubeClient: InnerTubeClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val streamCache = ConcurrentHashMap<String, StreamInfo>()
    private val inFlightResolutions = ConcurrentHashMap<String, Deferred<Result<StreamInfo>>>()

    private val clientProfiles = listOf(
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_02,
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_03,
        InnerTubeClient.PlayerClientProfile.VISIONOS_1_01,
        InnerTubeClient.PlayerClientProfile.ANDROID_20_10,
        InnerTubeClient.PlayerClientProfile.IOS_20_10
    )

    init {
        // Pre-warm visitorData on startup so the first stream resolution has zero handshake delay
        scope.launch {
            runCatching { innerTubeClient.ensureVisitorData() }
        }
    }

    fun getCachedStream(videoId: String): StreamInfo? {
        val cached = streamCache[videoId] ?: return null
        if (cached.isExpired()) {
            streamCache.remove(videoId)
            return null
        }
        return cached
    }

    fun invalidate(videoId: String) {
        streamCache.remove(videoId)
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
     * Resolves an ad-free audio-only stream for [videoId], deduplicating concurrent requests
     * for the same [videoId] and caching the resolved URL until shortly before expiration.
     */
    suspend fun resolveAudioStream(videoId: String): Result<StreamInfo> {
        getCachedStream(videoId)?.let { return Result.success(it) }

        inFlightResolutions[videoId]?.let { existing ->
            return runCatching { existing.await() }.getOrElse { err ->
                Result.failure(err)
            }
        }

        val deferred = scope.async {
            try {
                performResolution(videoId)
            } finally {
                inFlightResolutions.remove(videoId)
            }
        }
        inFlightResolutions[videoId] = deferred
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
}
