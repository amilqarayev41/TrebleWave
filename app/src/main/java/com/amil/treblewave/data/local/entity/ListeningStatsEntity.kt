package com.amil.treblewave.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "listening_stats")
data class ListeningStatsEntity(
    @PrimaryKey
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val thumbnailUrl: String? = null,
    val genre: String? = null,
    val genreResolved: Boolean = false,
    val listenedMs: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAtEpochMs: Long = System.currentTimeMillis()
)
