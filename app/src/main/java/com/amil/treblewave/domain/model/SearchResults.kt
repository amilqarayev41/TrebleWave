package com.amil.treblewave.domain.model

enum class SearchFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
    VIDEOS("Videos")
}

sealed interface SearchTopResult {
    data class TrackResult(
        val track: Track,
        val typeLabel: String = if (track.isVideoType) "Video" else "Song"
    ) : SearchTopResult

    data class ArtistResult(val artist: ArtistItem) : SearchTopResult
    data class AlbumResult(val album: Playlist) : SearchTopResult
    data class PlaylistResult(val playlist: Playlist) : SearchTopResult
}

data class SearchResults(
    val topResult: SearchTopResult? = null,
    val songs: List<Track> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val albums: List<Playlist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val videos: List<Track> = emptyList()
) {
    val isEmpty: Boolean
        get() = topResult == null &&
            songs.isEmpty() &&
            artists.isEmpty() &&
            albums.isEmpty() &&
            playlists.isEmpty() &&
            videos.isEmpty()
}
