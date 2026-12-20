package com.amil.treblewave.domain.model

data class SongInfo(
    val videoId: String,
    val title: String,
    val albumName: String? = null,
    val releaseDate: String? = null,
    val streamingCount: String? = null,
    val likeCount: String? = null,
    val artists: List<String> = emptyList(),
    val compositionAndLyrics: List<String> = emptyList(),
    val productionAndEngineering: List<String> = emptyList(),
    val informationSource: String? = null
)
