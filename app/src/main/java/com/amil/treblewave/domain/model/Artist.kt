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

    /**
     * Returns a clean audience/subscriber subtitle (e.g., "65.1M monthly audience" or "12.4M subscribers")
     * without a redundant leading "Artist • " label.
     */
    val cleanAudienceSubtitle: String
        get() {
            val raw = subtitle?.trim().orEmpty()
            val stripped = raw
                .removePrefix("Artist • ")
                .removePrefix("Artist •")
                .removePrefix("Artist")
                .trim()
            return stripped.ifEmpty { "Artist" }
        }
}

data class ArtistPage(
    val artistId: String,
    val name: String,
    val description: String? = null,
    val monthlyListenersText: String? = null,
    val subscriberCountText: String? = null,
    val bannerUrl: String? = null,
    val topSongs: List<Track> = emptyList(),
    val albums: List<Playlist> = emptyList(),
    val singlesAndEps: List<Playlist> = emptyList(),
    val featuredOn: List<Playlist> = emptyList(),
    val albumsBrowseId: String? = null,
    val albumsParams: String? = null,
    val singlesBrowseId: String? = null,
    val singlesParams: String? = null,
    val topSongsBrowseId: String? = null,
    val topSongsParams: String? = null,
    val similarArtists: List<ArtistItem> = emptyList()
) {
    val highResBannerUrl: String?
        get() = ThumbnailUtils.toHighResUrl(bannerUrl, size = 1080)

    val discography: List<Playlist>
        get() = (albums + singlesAndEps).distinctBy { it.playlistId }
}
