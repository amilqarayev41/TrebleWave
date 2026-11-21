package com.ytm.client.data.repository

import com.ytm.client.data.auth.AuthManager
import com.ytm.client.data.local.dao.PlaylistDao
import com.ytm.client.data.local.dao.TrackDao
import com.ytm.client.data.local.entity.PlaylistTrackCrossRef
import com.ytm.client.data.local.entity.TrackEntity
import com.ytm.client.data.local.entity.toEntity
import com.ytm.client.data.remote.InnerTubeClient
import com.ytm.client.data.remote.InnerTubeParser
import com.ytm.client.domain.model.DownloadState
import com.ytm.client.domain.model.Playlist
import com.ytm.client.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class LibrarySyncSummary(
    val likedSongsCount: Int,
    val playlistsCount: Int,
    val albumsCount: Int
)

class MusicRepository(
    private val innerTubeClient: InnerTubeClient,
    private val authManager: AuthManager,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao
) {

    /**
     * Searches YouTube Music for songs matching [query], merges any existing local state
     * (liked / download status) from Room, caches track metadata locally, and returns the list.
     */
    suspend fun searchTracks(query: String): Result<List<Track>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())

        return runCatching {
            val response = innerTubeClient.search(trimmed)
            val remoteTracks = InnerTubeParser.parseSearchTracks(response)
            if (remoteTracks.isEmpty()) return@runCatching emptyList()

            val mergedTracks = mergeWithLocalState(remoteTracks)
            trackDao.upsertTracks(mergedTracks.map { it.toEntity() })
            mergedTracks
        }
    }

    /**
     * Fetches the authenticated user's Google/YTM display name and updates [AuthManager].
     */
    suspend fun fetchAccountProfile(): Result<String> {
        return runCatching {
            val response = innerTubeClient.accountMenu()
            val accountName = InnerTubeParser.parseAccountName(response)
                ?: "YouTube Music Account"
            authManager.updateAccountName(accountName)
            accountName
        }
    }

    /**
     * Synchronizes the authenticated user's Liked Songs, Saved Playlists, and Saved Albums
     * from YouTube Music into Room.
     */
    suspend fun syncLibrary(): Result<LibrarySyncSummary> = runCatching {
        coroutineScope {
            val likedDeferred = async {
                val primary = runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS)
                    InnerTubeParser.parseBrowseTracks(root)
                }.getOrDefault(emptyList())

                if (primary.isNotEmpty()) {
                    primary
                } else {
                    runCatching {
                        val fallbackRoot = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_SONGS_FALLBACK)
                        InnerTubeParser.parseBrowseTracks(fallbackRoot)
                    }.getOrDefault(emptyList())
                }
            }
            val playlistsDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_PLAYLISTS)
                    InnerTubeParser.parseBrowsePlaylists(root, isAlbum = false)
                }.getOrDefault(emptyList())
            }
            val albumsDeferred = async {
                runCatching {
                    val root = innerTubeClient.browse(InnerTubeClient.BROWSE_LIKED_ALBUMS)
                    InnerTubeParser.parseBrowsePlaylists(root, isAlbum = true)
                }.getOrDefault(emptyList())
            }

            val remoteLiked = likedDeferred.await()
            val remotePlaylists = playlistsDeferred.await()
            val remoteAlbums = albumsDeferred.await()

            if (remoteLiked.isNotEmpty()) {
                val existingById = trackDao
                    .getTracksByIds(remoteLiked.map { it.videoId })
                    .associateBy { it.videoId }

                val likedEntities = remoteLiked.map { remote ->
                    val local = existingById[remote.videoId]?.toDomain()
                    remote.copy(
                        isLiked = true,
                        downloadState = local?.downloadState ?: DownloadState.NOT_DOWNLOADED
                    ).toEntity()
                }
                trackDao.upsertTracks(likedEntities)
            }

            if (remotePlaylists.isNotEmpty()) {
                playlistDao.clearPlaylistsByType(isAlbum = false)
                playlistDao.upsertPlaylists(remotePlaylists.map { it.toEntity() })
            }

            if (remoteAlbums.isNotEmpty()) {
                playlistDao.clearPlaylistsByType(isAlbum = true)
                playlistDao.upsertPlaylists(remoteAlbums.map { it.toEntity() })
            }

            LibrarySyncSummary(
                likedSongsCount = remoteLiked.size,
                playlistsCount = remotePlaylists.size,
                albumsCount = remoteAlbums.size
            )
        }
    }

    /**
     * Fetches tracks belonging to a [Playlist] or Album from YouTube Music, caches them in Room,
     * and falls back to locally cached playlist tracks if offline.
     */
    suspend fun fetchPlaylistTracks(playlist: Playlist): Result<List<Track>> {
        val browseId = normalizeBrowseId(playlist.playlistId)
        val networkAttempt = runCatching {
            val response = innerTubeClient.browse(browseId)
            val remoteTracks = InnerTubeParser.parseBrowseTracks(
                root = response,
                fallbackAlbum = if (playlist.isAlbum) playlist.title else null,
                fallbackThumbnailUrl = playlist.highResThumbnailUrl
            )
            val merged = mergeWithLocalState(remoteTracks)
            if (merged.isNotEmpty()) {
                trackDao.upsertTracks(merged.map { it.toEntity() })
                val crossRefs = merged.mapIndexed { index, track ->
                    PlaylistTrackCrossRef(
                        playlistId = playlist.playlistId,
                        videoId = track.videoId,
                        position = index
                    )
                }
                playlistDao.clearPlaylistTracks(playlist.playlistId)
                playlistDao.upsertPlaylistTrackCrossRefs(crossRefs)
            }
            merged
        }

        if (networkAttempt.isSuccess) {
            return networkAttempt
        }

        // Offline fallback: return cached tracks from Room if available
        val cached = playlistDao.getTracksForPlaylist(playlist.playlistId).map(TrackEntity::toDomain)
        return if (cached.isNotEmpty()) {
            Result.success(cached)
        } else {
            networkAttempt
        }
    }

    fun observeTracksForPlaylist(playlistId: String): Flow<List<Track>> {
        return playlistDao.observeTracksForPlaylist(playlistId).map { list ->
            list.map(TrackEntity::toDomain)
        }
    }

    suspend fun getTrackById(videoId: String): Track? {
        return trackDao.getTrackById(videoId)?.toDomain()
    }

    suspend fun saveTrack(track: Track) {
        val existing = trackDao.getTrackById(track.videoId)?.toDomain()
        val merged = if (existing != null) {
            track.copy(
                isLiked = existing.isLiked,
                downloadState = existing.downloadState
            )
        } else {
            track
        }
        trackDao.upsertTrack(merged.toEntity())
    }

    suspend fun toggleLike(track: Track) {
        val existing = trackDao.getTrackById(track.videoId)
        val newLiked = !(existing?.isLiked ?: track.isLiked)
        if (existing == null) {
            trackDao.upsertTrack(track.copy(isLiked = newLiked).toEntity())
        } else {
            trackDao.updateLikedState(track.videoId, newLiked)
        }

        if (authManager.isSignedIn) {
            runCatching {
                innerTubeClient.setTrackLikeRemote(track.videoId, newLiked)
            }
        }
    }

    suspend fun updateDownloadState(videoId: String, state: DownloadState) {
        trackDao.updateDownloadState(videoId, state.name)
    }

    fun observeLikedTracks(): Flow<List<Track>> {
        return trackDao.observeLikedTracks().map { list ->
            list.map(TrackEntity::toDomain)
        }
    }

    fun observeDownloadedTracks(): Flow<List<Track>> {
        return trackDao.observeDownloadedTracks().map { list ->
            list.map(TrackEntity::toDomain)
        }
    }

    fun observePlaylists(): Flow<List<Playlist>> {
        return playlistDao.observePlaylists().map { list ->
            list.map { it.toDomain() }
        }
    }

    private suspend fun mergeWithLocalState(remoteTracks: List<Track>): List<Track> {
        if (remoteTracks.isEmpty()) return emptyList()
        val existingById = trackDao
            .getTracksByIds(remoteTracks.map { it.videoId })
            .associateBy { it.videoId }

        return remoteTracks.map { remote ->
            val local = existingById[remote.videoId]?.toDomain()
            if (local != null) {
                remote.copy(
                    thumbnailUrl = remote.highResThumbnailUrl ?: local.highResThumbnailUrl,
                    isLiked = local.isLiked,
                    downloadState = local.downloadState
                )
            } else {
                remote.copy(thumbnailUrl = remote.highResThumbnailUrl)
            }
        }
    }

    private fun normalizeBrowseId(playlistId: String): String {
        return when {
            playlistId.startsWith("VL") ||
                playlistId.startsWith("MPREb_") ||
                playlistId.startsWith("FE") -> playlistId
            else -> "VL$playlistId"
        }
    }
}
