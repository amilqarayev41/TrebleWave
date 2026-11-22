package com.amil.treblewave.data.local.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "videoId"],
    indices = [Index("videoId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val videoId: String,
    val position: Int
)
