package com.amil.treblewave.domain.model

import com.amil.treblewave.domain.util.ThumbnailUtils

data class Playlist(
    val playlistId: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val trackCount: Int? = null,
    val isAlbum: Boolean = false,
    val isExplicit: Boolean = false
) {
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)

    /**
     * Returns the artist name or clean subtitle without leading "Album • ", "Single • ", or "EP • " prefixes.
     */
    val cleanArtistSubtitle: String
        get() {
            val raw = subtitle?.trim().orEmpty()
            if (raw.isEmpty()) return if (isAlbum) "Album" else "Playlist"
            val parts = raw.split("•").map { it.trim() }.filter {
                it.isNotEmpty() &&
                    !it.equals("Album", ignoreCase = true) &&
                    !it.equals("Single", ignoreCase = true) &&
                    !it.equals("EP", ignoreCase = true) &&
                    !it.equals("Explicit", ignoreCase = true)
            }
            return parts.firstOrNull() ?: raw
        }
}
