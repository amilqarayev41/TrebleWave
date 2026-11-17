package com.ytm.client.data.remote

import com.ytm.client.domain.model.StreamInfo
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class StreamResolver(
    private val innerTubeClient: InnerTubeClient
) {
    private val streamCache = ConcurrentHashMap<String, StreamInfo>()

    private val clientProfiles = listOf(
        InnerTubeClient.PlayerClientProfile.ANDROID_VR,
        InnerTubeClient.PlayerClientProfile.IOS,
        InnerTubeClient.PlayerClientProfile.ANDROID_TESTSUITE
    )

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
     * Resolves an ad-free audio-only stream for [videoId], trying multiple InnerTube client profiles
     * and caching the resolved URL in memory until shortly before expiration.
     */
    suspend fun resolveAudioStream(videoId: String): Result<StreamInfo> {
        getCachedStream(videoId)?.let { return Result.success(it) }

        val errors = mutableListOf<String>()

        for (profile in clientProfiles) {
            // Try unauthenticated first (fastest & avoids account-specific client restrictions on VR/iOS),
            // then authenticated if needed
            for (useAuth in listOf(false, true)) {
                val attempt = runCatching {
                    val response = innerTubeClient.player(
                        videoId = videoId,
                        profile = profile,
                        includeAuth = useAuth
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
                    errors.add("${profile.clientName}(auth=$useAuth): $msg")
                }
            }
        }

        return Result.failure(
            IOException("Unable to resolve audio stream for $videoId. Attempts: ${errors.joinToString("; ")}")
        )
    }
}
