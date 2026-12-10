package com.amil.treblewave.data.spotify

import com.amil.treblewave.data.addons.TrackMatcher
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

sealed interface SpotifyTransferState {
    data object Idle : SpotifyTransferState

    data class FetchingPlaylist(
        val message: String
    ) : SpotifyTransferState

    data class MatchingTracks(
        val playlistTitle: String,
        val completed: Int,
        val total: Int,
        val matchedCount: Int
    ) : SpotifyTransferState

    data class SavingPlaylist(
        val playlistTitle: String,
        val matchedCount: Int
    ) : SpotifyTransferState

    data class Completed(
        val playlist: Playlist,
        val totalTracks: Int,
        val matchedCount: Int,
        val unmatchedTracks: List<SpotifyTrackItem>
    ) : SpotifyTransferState

    data class Failed(
        val message: String
    ) : SpotifyTransferState
}

/**
 * Coordinates end-to-end Spotify playlist transfers into TrebleWave + YouTube Music:
 * 1. Fetches track list (either from a public Spotify link or signed-in Spotify library).
 * 2. Matches each track against YouTube Music Songs search using [TrackMatcher] with bounded concurrency.
 * 3. Creates the playlist in Room + YouTube Music (when signed in) and batch-adds all matched tracks.
 */
class SpotifyTransferManager(
    private val spotifyClient: SpotifyClient,
    private val spotifyAuthManager: SpotifyAuthManager,
    private val musicRepository: MusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<SpotifyTransferState>(SpotifyTransferState.Idle)
    val state: StateFlow<SpotifyTransferState> = _state.asStateFlow()

    private var activeJob: Job? = null

    fun resetState() {
        if (activeJob?.isActive != true) {
            _state.value = SpotifyTransferState.Idle
        }
    }

    fun cancelActiveTransfer() {
        activeJob?.cancel()
        activeJob = null
        _state.value = SpotifyTransferState.Idle
    }

    /**
     * Imports a public Spotify playlist from a pasted link or URI without requiring Spotify login.
     */
    fun transferFromPublicUrl(rawUrl: String) {
        activeJob?.cancel()
        activeJob = scope.launch {
            try {
                _state.value = SpotifyTransferState.FetchingPlaylist("Reading Spotify link...")
                val playlistId = spotifyClient.resolvePlaylistId(rawUrl)
                    ?: throw IllegalArgumentException("Paste a valid Spotify playlist link (open.spotify.com/playlist/...)")

                _state.value = SpotifyTransferState.FetchingPlaylist("Loading tracks from Spotify...")
                val details = spotifyClient.fetchPublicPlaylist(playlistId)
                executeTransfer(
                    playlistTitle = details.title,
                    description = details.description,
                    tracks = details.tracks
                )
            } catch (ce: CancellationException) {
                _state.value = SpotifyTransferState.Idle
                throw ce
            } catch (e: Throwable) {
                _state.value = SpotifyTransferState.Failed(
                    e.message?.takeIf { it.isNotBlank() } ?: "Failed to import Spotify playlist"
                )
            }
        }
    }

    /**
     * Transfers one of the signed-in user's Spotify playlists (including Liked Songs & private playlists).
     */
    fun transferUserPlaylist(summary: SpotifyPlaylistSummary) {
        activeJob?.cancel()
        activeJob = scope.launch {
            try {
                val bearer = spotifyAuthManager.getBearerToken()
                    ?: throw SpotifySessionExpiredException()
                val clientToken = spotifyAuthManager.getClientToken()

                _state.value = SpotifyTransferState.FetchingPlaylist("Fetching \"${summary.name}\" from Spotify...")
                val tracks = spotifyClient.fetchUserPlaylistTracks(
                    playlistId = summary.id,
                    bearerToken = bearer,
                    clientToken = clientToken
                )
                if (tracks.isEmpty()) {
                    throw IllegalStateException("\"${summary.name}\" has no tracks to transfer.")
                }

                val targetTitle = if (summary.id == SpotifyClient.LIKED_ID) {
                    "Spotify Liked Songs"
                } else {
                    summary.name
                }
                executeTransfer(
                    playlistTitle = targetTitle,
                    description = "Transferred from Spotify",
                    tracks = tracks
                )
            } catch (ce: CancellationException) {
                _state.value = SpotifyTransferState.Idle
                throw ce
            } catch (expired: SpotifySessionExpiredException) {
                spotifyAuthManager.invalidateAccessToken()
                _state.value = SpotifyTransferState.Failed(expired.message ?: "Spotify session expired")
            } catch (e: Throwable) {
                _state.value = SpotifyTransferState.Failed(
                    e.message?.takeIf { it.isNotBlank() } ?: "Failed to transfer playlist"
                )
            }
        }
    }

    private suspend fun executeTransfer(
        playlistTitle: String,
        description: String,
        tracks: List<SpotifyTrackItem>
    ) {
        val total = tracks.size
        val completed = AtomicInteger(0)
        val matchedCounter = AtomicInteger(0)
        val semaphore = Semaphore(4)

        _state.value = SpotifyTransferState.MatchingTracks(
            playlistTitle = playlistTitle,
            completed = 0,
            total = total,
            matchedCount = 0
        )

        val results: List<Pair<Track?, SpotifyTrackItem?>> = coroutineScope {
            tracks.map { spotifyTrack ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val matched = matchSpotifyTrackToYtm(spotifyTrack)
                        if (matched != null) {
                            matchedCounter.incrementAndGet()
                        }
                        val done = completed.incrementAndGet()
                        _state.value = SpotifyTransferState.MatchingTracks(
                            playlistTitle = playlistTitle,
                            completed = done,
                            total = total,
                            matchedCount = matchedCounter.get()
                        )
                        if (matched != null) Pair(matched, null) else Pair(null, spotifyTrack)
                    }
                }
            }.awaitAll()
        }

        val matchedTracks = results.mapNotNull { it.first }.distinctBy { it.videoId }
        val unmatchedTracks = results.mapNotNull { it.second }

        if (matchedTracks.isEmpty()) {
            throw IllegalStateException("Could not match any tracks from \"$playlistTitle\" on YouTube Music.")
        }

        _state.value = SpotifyTransferState.SavingPlaylist(
            playlistTitle = playlistTitle,
            matchedCount = matchedTracks.size
        )

        val createdPlaylist = musicRepository.createPlaylist(
            title = playlistTitle,
            description = description
        ).getOrThrow()

        val savedPlaylist = musicRepository.addTracksToPlaylist(
            playlist = createdPlaylist,
            tracks = matchedTracks
        )

        _state.value = SpotifyTransferState.Completed(
            playlist = savedPlaylist,
            totalTracks = total,
            matchedCount = matchedTracks.size,
            unmatchedTracks = unmatchedTracks
        )
    }

    private suspend fun matchSpotifyTrackToYtm(track: SpotifyTrackItem): Track? {
        val primaryArtist = track.artist.split(",", "&").firstOrNull()?.trim().orEmpty()
        val query = listOf(track.title.trim(), primaryArtist.ifEmpty { track.artist.trim() })
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        if (query.isBlank()) return null

        val songsResults = musicRepository.searchAll(query, SearchFilter.SONGS)
            .getOrNull()
            ?.songs
            .orEmpty()

        val candidates: List<Track> = if (songsResults.isNotEmpty()) {
            songsResults
        } else {
            val fallback = musicRepository.searchAll(query, SearchFilter.ALL).getOrNull()
            (fallback?.songs.orEmpty() + fallback?.videos.orEmpty()).distinctBy { it.videoId }
        }
        if (candidates.isEmpty()) return null

        val target = TrackMatcher.Target(
            title = track.title,
            artist = track.artist,
            durationSec = track.durationMs.takeIf { it > 0 }?.div(1000),
            album = track.album
        )

        val matcherCandidates = candidates.map { ytTrack ->
            TrackMatcher.Candidate(
                item = ytTrack,
                title = ytTrack.title,
                artist = ytTrack.cleanArtist,
                durationSec = ytTrack.durationSeconds,
                album = ytTrack.cleanAlbum,
                bonusScore = if (ytTrack.isOfficialAudio) 10 else 0
            )
        }

        return TrackMatcher.best(
            candidates = matcherCandidates,
            target = target,
            strictLength = target.durationSec != null,
            maxDurationDriftSec = 12,
            requireSharedArtist = track.artist.isNotBlank()
        ) ?: TrackMatcher.best(
            candidates = matcherCandidates,
            target = target,
            strictLength = false,
            requireSharedArtist = false
        ) ?: candidates.firstOrNull()
    }
}
