package com.amil.treblewave.domain.model

data class StreamInfo(
    val videoId: String,
    val streamUrl: String,
    val mimeType: String,
    val bitrate: Int,
    val contentLength: Long?,
    val durationSeconds: Int?,
    val expiresAtEpochMs: Long,
    val userAgent: String,
    val resolvedAtEpochMs: Long = System.currentTimeMillis(),
    val transport: String? = null,
    val extraHeaders: Map<String, String> = emptyMap(),
    val sourceLabel: String? = null,
    val isFromAddon: Boolean = false
) {
    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        // Refresh 5 minutes before actual expiration OR after 3 hours max age to prevent mid-playback 403s
        val expiryLimit = expiresAtEpochMs - 5L * 60L * 1000L
        val maxAgeLimit = resolvedAtEpochMs + 3L * 60L * 60L * 1000L
        return nowEpochMs >= minOf(expiryLimit, maxAgeLimit)
    }
}
