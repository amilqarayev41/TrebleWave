package com.amil.treblewave.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.amil.treblewave.data.local.entity.ArtistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtistDao {

    @Query("SELECT * FROM artists WHERE isSubscribed = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeSubscribedArtists(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists WHERE isSubscribed = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun getSubscribedArtists(): List<ArtistEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM artists WHERE (artistId = :artistId OR artistId = REPLACE(:artistId, 'MPLA', '')) AND isSubscribed = 1)")
    fun observeIsArtistSubscribed(artistId: String): Flow<Boolean>

    @Query("SELECT * FROM artists WHERE artistId = :artistId LIMIT 1")
    suspend fun getArtistById(artistId: String): ArtistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtist(artist: ArtistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtists(artists: List<ArtistEntity>)

    @Query("DELETE FROM artists WHERE artistId = :artistId")
    suspend fun deleteArtistById(artistId: String)

    @Query("DELETE FROM artists WHERE isSubscribed = 1")
    suspend fun clearAllSubscribedArtists()
}
