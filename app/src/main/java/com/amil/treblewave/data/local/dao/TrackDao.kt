package com.amil.treblewave.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.amil.treblewave.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    @Query("SELECT * FROM tracks WHERE videoId = :videoId LIMIT 1")
    suspend fun getTrackById(videoId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE videoId IN (:videoIds)")
    suspend fun getTracksByIds(videoIds: List<String>): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE videoId = :videoId LIMIT 1")
    fun observeTrackById(videoId: String): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE isLiked = 1 ORDER BY updatedAtEpochMs DESC")
    fun observeLikedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isLiked = 1")
    suspend fun getLikedTrackEntities(): List<TrackEntity>

    @Query(
        """
        SELECT * FROM tracks
        WHERE downloadState IN ('DOWNLOADED', 'DOWNLOADING', 'FAILED')
        ORDER BY CASE WHEN downloadedAtEpochMs > 0 THEN downloadedAtEpochMs ELSE updatedAtEpochMs END DESC,
                 title COLLATE NOCASE ASC
        """
    )
    fun observeDownloadedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY updatedAtEpochMs DESC, videoId ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC, videoId ASC")
    fun observeAllTracksStable(): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query(
        """
        UPDATE tracks
        SET downloadState = :state,
            downloadedAtEpochMs = CASE
                WHEN :state = 'NOT_DOWNLOADED' THEN 0
                WHEN downloadedAtEpochMs > 0 THEN downloadedAtEpochMs
                ELSE :updatedAt
            END
        WHERE videoId = :videoId
        """
    )
    suspend fun updateDownloadState(
        videoId: String,
        state: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE tracks SET isLiked = :isLiked, updatedAtEpochMs = :updatedAt WHERE videoId = :videoId")
    suspend fun updateLikedState(
        videoId: String,
        isLiked: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT videoId FROM tracks WHERE isLiked = 1")
    suspend fun getLikedTrackIds(): List<String>

    @Query("UPDATE tracks SET isLiked = 0 WHERE videoId IN (:videoIds)")
    suspend fun clearLikedForIds(videoIds: List<String>)

    @Query("UPDATE tracks SET isLiked = 0 WHERE isLiked = 1")
    suspend fun clearAllLikedStates()
}
