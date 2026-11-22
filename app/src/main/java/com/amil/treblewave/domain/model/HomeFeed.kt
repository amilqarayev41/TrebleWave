package com.amil.treblewave.domain.model

data class HomeFeed(
    val recents: List<Track> = emptyList(),
    val topPicks: List<Track> = emptyList(),
    val favouriteArtists: List<ArtistItem> = emptyList(),
    val recommendedAlbums: List<Playlist> = emptyList(),
    val featuredPlaylists: List<Playlist> = emptyList()
) {
    val isEmpty: Boolean
        get() = recents.isEmpty() &&
            topPicks.isEmpty() &&
            favouriteArtists.isEmpty() &&
            recommendedAlbums.isEmpty() &&
            featuredPlaylists.isEmpty()
}
