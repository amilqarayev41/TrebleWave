package com.amil.treblewave.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    val durationSeconds: Int? = null,
    val thumbnailUrl: String? = null,
    val isExplicit: Boolean = false,
    val musicVideoType: String? = null,
    val isLiked: Boolean = false,
    val downloadState: String = DownloadState.NOT_DOWNLOADED.name,
    val downloadedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): Track = Track(
        videoId = videoId,
        title = title,
        artist = Track.sanitizeDisplayMetadata(artist) ?: "Unknown Artist",
        album = Track.sanitizeDisplayMetadata(album),
        artistId = artistId,
        albumId = albumId,
        durationSeconds = durationSeconds,
        thumbnailUrl = thumbnailUrl,
        isExplicit = isExplicit,
        musicVideoType = musicVideoType,
        isLiked = isLiked,
        downloadState = runCatching { DownloadState.valueOf(downloadState) }
            .getOrDefault(DownloadState.NOT_DOWNLOADED)
    )
}

fun Track.toEntity(
    downloadedAtEpochMs: Long = 0L,
    updatedAtEpochMs: Long = System.currentTimeMillis()
): TrackEntity = TrackEntity(
    videoId = videoId,
    title = title,
    artist = artist,
    album = album,
    artistId = artistId,
    albumId = albumId,
    durationSeconds = durationSeconds,
    thumbnailUrl = thumbnailUrl,
    isExplicit = isExplicit,
    musicVideoType = musicVideoType,
    isLiked = isLiked,
    downloadState = downloadState.name,
    downloadedAtEpochMs = downloadedAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)
