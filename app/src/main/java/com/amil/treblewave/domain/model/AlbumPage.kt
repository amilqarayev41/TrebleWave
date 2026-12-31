package com.amil.treblewave.domain.model

import com.amil.treblewave.domain.util.ThumbnailUtils

data class AlbumPage(
    val albumId: String,
    val title: String,
    val artistName: String,
    val artistId: String? = null,
    val artists: List<ArtistItem> = emptyList(),
    val yearOrSubtitle: String? = null,
    val secondSubtitle: String? = null,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val isExplicit: Boolean = false,
    val isPlaylist: Boolean = false,
    val audioPlaylistId: String? = null,
    val addToLibraryFeedbackToken: String? = null,
    val removeFromLibraryFeedbackToken: String? = null,
    val tracks: List<Track> = emptyList(),
    val otherVersions: List<Playlist> = emptyList()
) {
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)
}
