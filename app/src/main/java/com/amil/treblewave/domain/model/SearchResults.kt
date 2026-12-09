package com.amil.treblewave.domain.model

enum class SearchFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    COMMUNITY_PLAYLISTS("Community playlists"),
    FEATURED_PLAYLISTS("Featured playlists"),
    VIDEOS("Videos"),
    PODCASTS("Podcasts")
}

sealed interface SearchTopResult {
    data class TrackResult(
        val track: Track,
        val typeLabel: String = if (track.isPodcastEpisode) "Episode" else if (track.isVideoType) "Video" else "Song"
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
    val featuredPlaylists: List<Playlist> = emptyList(),
    val videos: List<Track> = emptyList(),
    val podcasts: List<Playlist> = emptyList(),
    val podcastEpisodes: List<Track> = emptyList()
) {
    val isEmpty: Boolean
        get() = topResult == null &&
            songs.isEmpty() &&
            artists.isEmpty() &&
            albums.isEmpty() &&
            playlists.isEmpty() &&
            featuredPlaylists.isEmpty() &&
            videos.isEmpty() &&
            podcasts.isEmpty() &&
            podcastEpisodes.isEmpty()
}
