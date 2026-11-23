package com.amil.treblewave.domain.model

import com.amil.treblewave.domain.util.ThumbnailUtils

data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    val durationSeconds: Int? = null,
    val thumbnailUrl: String? = null,
    val isExplicit: Boolean = false,
    val musicVideoType: String? = null,
    val isLiked: Boolean = false,
    val downloadState: DownloadState = DownloadState.NOT_DOWNLOADED
) {
    val isOfficialAudio: Boolean
        get() = musicVideoType == MUSIC_VIDEO_TYPE_ATV

    val isVideoType: Boolean
        get() = musicVideoType == MUSIC_VIDEO_TYPE_OMV ||
            musicVideoType == MUSIC_VIDEO_TYPE_UGC

    /**
     * Always returns an upscaled 1080x1080 artwork URL even if an older small thumbnail
     * was previously cached in Room.
     */
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)

    val formattedDuration: String?
        get() = durationSeconds?.takeIf { it > 0 }?.let { total ->
            val minutes = total / 60
            val seconds = total % 60
            "%d:%02d".format(minutes, seconds)
        }

    companion object {
        const val MUSIC_VIDEO_TYPE_ATV = "MUSIC_VIDEO_TYPE_ATV"
        const val MUSIC_VIDEO_TYPE_OMV = "MUSIC_VIDEO_TYPE_OMV"
        const val MUSIC_VIDEO_TYPE_UGC = "MUSIC_VIDEO_TYPE_UGC"
        const val MUSIC_VIDEO_TYPE_PODCAST_EPISODE = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"
        const val MUSIC_VIDEO_TYPE_NON_MUSIC_AUDIO = "MUSIC_VIDEO_TYPE_NON_MUSIC_AUDIO"
    }
}
