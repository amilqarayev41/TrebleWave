package com.ytm.client.domain.model

import com.ytm.client.domain.util.ThumbnailUtils

data class AlbumPage(
    val albumId: String,
    val title: String,
    val artistName: String,
    val artistId: String? = null,
    val yearOrSubtitle: String? = null,
    val secondSubtitle: String? = null,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val tracks: List<Track> = emptyList()
) {
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)
}
