package com.amil.treblewave.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.amil.treblewave.data.local.entity.ListeningStatsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningStatsDao {

    @Query("SELECT * FROM listening_stats WHERE listenedMs > 0 ORDER BY listenedMs DESC")
    fun observeAllStats(): Flow<List<ListeningStatsEntity>>

    @Query("SELECT * FROM listening_stats WHERE videoId = :videoId LIMIT 1")
    suspend fun getByVideoId(videoId: String): ListeningStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ListeningStatsEntity)

    @Query(
        """
        UPDATE listening_stats
        SET genre = COALESCE(:genre, genre),
            genreResolved = 1,
            album = CASE
                WHEN (album IS NULL OR TRIM(album) = '') AND :resolvedAlbum IS NOT NULL AND TRIM(:resolvedAlbum) != ''
                THEN :resolvedAlbum
                ELSE album
            END
        WHERE videoId = :videoId
        """
    )
    suspend fun updateResolvedMetadata(
        videoId: String,
        genre: String?,
        resolvedAlbum: String?
    )

    @Query("SELECT * FROM listening_stats WHERE genreResolved = 0 AND listenedMs > 0 ORDER BY listenedMs DESC LIMIT :limit")
    suspend fun getUnresolvedGenreEntries(limit: Int = 25): List<ListeningStatsEntity>

    @Query("DELETE FROM listening_stats")
    suspend fun clearAll()
}
