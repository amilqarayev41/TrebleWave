package com.amil.treblewave.domain.model

import com.amil.treblewave.domain.util.ThumbnailUtils

data class ArtistItem(
    val artistId: String,
    val name: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null
) {
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)
}

data class ArtistPage(
    val artistId: String,
    val name: String,
    val description: String? = null,
    val subscriberCountText: String? = null,
    val bannerUrl: String? = null,
    val topSongs: List<Track> = emptyList(),
    val albums: List<Playlist> = emptyList(),
    val singlesAndEps: List<Playlist> = emptyList()
) {
    val highResBannerUrl: String?
        get() = ThumbnailUtils.toHighResUrl(bannerUrl, size = 1080)

    val discography: List<Playlist>
        get() = (albums + singlesAndEps).distinctBy { it.playlistId }
}
