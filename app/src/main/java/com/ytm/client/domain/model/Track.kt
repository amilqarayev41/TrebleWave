package com.ytm.client.domain.model

data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Int? = null,
    val thumbnailUrl: String? = null,
    val isLiked: Boolean = false,
    val downloadState: DownloadState = DownloadState.NOT_DOWNLOADED
) {
    val formattedDuration: String?
        get() = durationSeconds?.takeIf { it > 0 }?.let { total ->
            val minutes = total / 60
            val seconds = total % 60
            "%d:%02d".format(minutes, seconds)
        }
}
