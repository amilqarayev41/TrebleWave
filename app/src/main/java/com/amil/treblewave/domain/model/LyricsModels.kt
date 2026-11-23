package com.amil.treblewave.domain.model

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

data class TrackLyrics(
    val videoId: String,
    val syncedLines: List<SyncedLyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val source: String? = null
) {
    val hasSyncedLyrics: Boolean
        get() = syncedLines.isNotEmpty()

    val isEmpty: Boolean
        get() = syncedLines.isEmpty() && plainLyrics.isNullOrBlank()
}

data class RelatedContent(
    val tracks: List<Track> = emptyList(),
    val albumsAndPlaylists: List<Playlist> = emptyList(),
    val artists: List<ArtistItem> = emptyList()
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albumsAndPlaylists.isEmpty() && artists.isEmpty()
}
