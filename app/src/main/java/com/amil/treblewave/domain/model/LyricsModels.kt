package com.amil.treblewave.domain.model

data class SyncedLyricWord(
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val isSpaceAfter: Boolean = true
)

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long? = null,
    val words: List<SyncedLyricWord> = emptyList(),
    val isNativeSyllableSynced: Boolean = false,
    val backgroundText: String? = null,
    val backgroundWords: List<SyncedLyricWord> = emptyList(),
    val backgroundStartTimeMs: Long? = null,
    val backgroundEndTimeMs: Long? = null,
    val isOppositeVoice: Boolean = false
) {
    val hasSyllableTimings: Boolean
        get() = words.isNotEmpty()

    val hasBackgroundVocal: Boolean
        get() = !backgroundText.isNullOrBlank() || backgroundWords.isNotEmpty()
}

data class TrackLyrics(
    val videoId: String,
    val syncedLines: List<SyncedLyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val source: String? = null
) {
    val hasSyncedLyrics: Boolean
        get() = syncedLines.isNotEmpty()

    val hasNativeSyllableSync: Boolean
        get() = syncedLines.any { it.isNativeSyllableSynced && it.words.isNotEmpty() }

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
