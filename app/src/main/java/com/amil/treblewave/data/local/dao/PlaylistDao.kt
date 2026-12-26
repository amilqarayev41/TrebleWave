package com.amil.treblewave.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.amil.treblewave.data.local.entity.PlaylistEntity
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY isAlbum ASC, title COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE isAlbum = :isAlbum ORDER BY title COLLATE NOCASE ASC")
    suspend fun getPlaylistsByType(isAlbum: Boolean): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE playlistId = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: String): PlaylistEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE playlistId = :playlistId OR playlistId = 'VL' || :playlistId)")
    fun observeIsPlaylistSaved(playlistId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Query("UPDATE playlists SET title = :newTitle, updatedAtEpochMs = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistTitle(
        playlistId: String,
        newTitle: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE playlists SET title = :newTitle, subtitle = COALESCE(:newSubtitle, subtitle), thumbnailUrl = COALESCE(:newThumbnailUrl, thumbnailUrl), updatedAtEpochMs = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistDetails(
        playlistId: String,
        newTitle: String,
        newSubtitle: String? = null,
        newThumbnailUrl: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE playlists SET trackCount = :trackCount, thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl), updatedAtEpochMs = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistMeta(
        playlistId: String,
        trackCount: Int,
        thumbnailUrl: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId OR playlistId = 'VL' || :playlistId")
    suspend fun deletePlaylistById(playlistId: String)

    @Query("DELETE FROM playlists WHERE isAlbum = :isAlbum AND playlistId NOT LIKE 'LOCAL_PL_%' AND playlistId NOT LIKE 'LOCAL_FILES_PL_%'")
    suspend fun clearRemotePlaylistsByType(isAlbum: Boolean)

    @Query("DELETE FROM playlists WHERE isAlbum = :isAlbum")
    suspend fun clearPlaylistsByType(isAlbum: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTrackCrossRefs(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun deletePlaylistTrackCrossRef(playlistId: String, videoId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: String)

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistTrackCrossRefs(): Flow<List<PlaylistTrackCrossRef>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.videoId = pt.videoId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.videoId = pt.videoId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    suspend fun getTracksForPlaylist(playlistId: String): List<TrackEntity>

    @Query(
        """
        SELECT DISTINCT pt.playlistId FROM playlist_tracks pt
        INNER JOIN tracks t ON t.videoId = pt.videoId
        WHERE t.downloadState = 'DOWNLOADED'
        """
    )
    suspend fun getPlaylistIdsWithDownloadedTracks(): List<String>
}
