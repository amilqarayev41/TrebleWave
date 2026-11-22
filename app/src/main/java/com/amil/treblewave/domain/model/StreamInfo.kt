package com.amil.treblewave.domain.model

data class StreamInfo(
    val videoId: String,
    val streamUrl: String,
    val mimeType: String,
    val bitrate: Int,
    val contentLength: Long?,
    val durationSeconds: Int?,
    val expiresAtEpochMs: Long,
    val userAgent: String
) {
    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        // Refresh 5 minutes before actual expiration to prevent mid-playback 403s
        return nowEpochMs >= (expiresAtEpochMs - 5 * 60 * 1000L)
    }
}
