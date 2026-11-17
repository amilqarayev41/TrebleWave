package com.ytm.client.domain.model

data class Playlist(
    val playlistId: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val trackCount: Int? = null,
    val isAlbum: Boolean = false
)
