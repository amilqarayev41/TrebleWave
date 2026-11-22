package com.amil.treblewave.domain.model

enum class SearchFilter(val label: String) {
    ALL("All"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    SONGS("Songs")
}

data class SearchResults(
    val artists: List<ArtistItem> = emptyList(),
    val albums: List<Playlist> = emptyList(),
    val songs: List<Track> = emptyList()
) {
    val isEmpty: Boolean
        get() = artists.isEmpty() && albums.isEmpty() && songs.isEmpty()
}
