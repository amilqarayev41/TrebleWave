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
    val downloadState: DownloadState = DownloadState.NOT_DOWNLOADED,
    val preserveOriginalVideo: Boolean = false,
    val localContentUri: String? = null
) {
    val isLocalFile: Boolean
        get() = !localContentUri.isNullOrBlank() || videoId.startsWith(LOCAL_TRACK_PREFIX)

    val isOfficialAudio: Boolean
        get() = musicVideoType == MUSIC_VIDEO_TYPE_ATV

    val isVideoType: Boolean
        get() = musicVideoType == MUSIC_VIDEO_TYPE_OMV ||
            musicVideoType == MUSIC_VIDEO_TYPE_UGC

    val isPodcastEpisode: Boolean
        get() = musicVideoType == MUSIC_VIDEO_TYPE_PODCAST_EPISODE ||
            musicVideoType == MUSIC_VIDEO_TYPE_NON_MUSIC_AUDIO ||
            albumId?.startsWith("MPSPP") == true ||
            albumId?.startsWith("MPSP") == true

    /**
     * Sanitized artist string with any trailing/leading dangling connectors (`&`, `,`, `•`) removed.
     */
    val cleanArtist: String
        get() = sanitizeDisplayMetadata(artist) ?: "Unknown Artist"

    /**
     * Sanitized album string (`null` if empty or a dangling connector token like `"&"`).
     */
    val cleanAlbum: String?
        get() = sanitizeDisplayMetadata(album)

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
        const val LOCAL_TRACK_PREFIX = "local_"
        const val MUSIC_VIDEO_TYPE_ATV = "MUSIC_VIDEO_TYPE_ATV"
        const val MUSIC_VIDEO_TYPE_OMV = "MUSIC_VIDEO_TYPE_OMV"
        const val MUSIC_VIDEO_TYPE_UGC = "MUSIC_VIDEO_TYPE_UGC"
        const val MUSIC_VIDEO_TYPE_PODCAST_EPISODE = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"
        const val MUSIC_VIDEO_TYPE_NON_MUSIC_AUDIO = "MUSIC_VIDEO_TYPE_NON_MUSIC_AUDIO"

        private val DANGLING_CONNECTORS = setOf("&", ",", "+", "•", "·", "|", "-", "–", "—", "/", ":", ";", "and")
        private val EDGE_JUNK_REGEX = Regex("""^[\s•·|,&+/:;\-–—]+|[\s•·|,&+/:;\-–—]+$""")

        fun sanitizeDisplayMetadata(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw
                .replace(Regex("""\s+"""), " ")
                .replace(EDGE_JUNK_REGEX, "")
                .trim()
            if (cleaned.isEmpty() || cleaned.lowercase() in DANGLING_CONNECTORS) {
                return null
            }
            return cleaned
        }
    }
}
