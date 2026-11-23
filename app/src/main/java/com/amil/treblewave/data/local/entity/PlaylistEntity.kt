package com.amil.treblewave.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.amil.treblewave.domain.model.Playlist

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey
    val playlistId: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val trackCount: Int? = null,
    val isAlbum: Boolean = false,
    val isExplicit: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): Playlist = Playlist(
        playlistId = playlistId,
        title = title,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl,
        trackCount = trackCount,
        isAlbum = isAlbum,
        isExplicit = isExplicit
    )
}

fun Playlist.toEntity(
    updatedAtEpochMs: Long = System.currentTimeMillis()
): PlaylistEntity = PlaylistEntity(
    playlistId = playlistId,
    title = title,
    subtitle = subtitle,
    thumbnailUrl = thumbnailUrl,
    trackCount = trackCount,
    isAlbum = isAlbum,
    isExplicit = isExplicit,
    updatedAtEpochMs = updatedAtEpochMs
)
