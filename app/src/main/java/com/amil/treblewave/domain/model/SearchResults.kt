package com.amil.treblewave.domain.model

enum class SearchFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums")
}

data class SearchResults(
    val songs: List<Track> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val albums: List<Playlist> = emptyList()
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty()
}
