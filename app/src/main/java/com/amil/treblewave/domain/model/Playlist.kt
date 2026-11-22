package com.amil.treblewave.domain.model

import com.amil.treblewave.domain.util.ThumbnailUtils

data class Playlist(
    val playlistId: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val trackCount: Int? = null,
    val isAlbum: Boolean = false
) {
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)
}
