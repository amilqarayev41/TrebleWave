package com.amil.treblewave.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val title: String) {
    LIKED_SONGS("Liked"),
    DOWNLOADS("Downloads"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums")
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.LIKED_SONGS,
    val isSyncing: Boolean = false,
    val syncMessage: String? = null,
    val selectedPlaylist: Playlist? = null,
    val playlistTracks: List<Track> = emptyList(),
    val isLoadingPlaylistTracks: Boolean = false,
    val playlistErrorMessage: String? = null
)

class LibraryViewModel(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val authManager: AuthManager,
    private val playerConnection: PlayerConnection
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    val authState: StateFlow<AuthState> = authManager.authState
    val playerState = playerConnection.uiState
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> =
        downloadRepository.downloadProgress

    val likedTracks: StateFlow<List<Track>> = musicRepository.observeLikedTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedTracks: StateFlow<List<Track>> = musicRepository.observeDownloadedTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<Playlist>> = musicRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var hasAutoSyncedSession = false

    init {
        viewModelScope.launch {
            authManager.authState.collect { state ->
                if (state is AuthState.SignedIn && !hasAutoSyncedSession) {
                    hasAutoSyncedSession = true
                    syncLibrary()
                } else if (state is AuthState.SignedOut) {
                    hasAutoSyncedSession = false
                }
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                selectedPlaylist = null,
                playlistErrorMessage = null
            )
        }
    }

    fun syncLibrary() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    syncMessage = "Syncing library..."
                )
            }
            val result = musicRepository.syncLibrary()
            result.fold(
                onSuccess = { summary ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Synced ${summary.likedSongsCount} liked, " +
                                "${summary.playlistsCount} playlists, ${summary.albumsCount} albums"
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Sync error: ${error.localizedMessage ?: "Failed"}"
                        )
                    }
                }
            )
        }
    }

    fun openPlaylist(playlist: Playlist) {
        _uiState.update {
            it.copy(
                selectedPlaylist = playlist,
                playlistTracks = emptyList(),
                isLoadingPlaylistTracks = true,
                playlistErrorMessage = null
            )
        }
        viewModelScope.launch {
            val result = musicRepository.fetchPlaylistTracks(playlist)
            result.fold(
                onSuccess = { tracks ->
                    _uiState.update {
                        it.copy(
                            isLoadingPlaylistTracks = false,
                            playlistTracks = tracks,
                            playlistErrorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingPlaylistTracks = false,
                            playlistErrorMessage = error.localizedMessage ?: "Failed to load tracks"
                        )
                    }
                }
            )
        }
    }

    fun closePlaylistDetail() {
        _uiState.update {
            it.copy(
                selectedPlaylist = null,
                playlistTracks = emptyList(),
                isLoadingPlaylistTracks = false,
                playlistErrorMessage = null
            )
        }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        playerConnection.playTrack(track = track, queue = queue)
    }

    fun shuffleTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playerConnection.playShuffled(tracks)
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            musicRepository.toggleLike(track)
            _uiState.update { state ->
                state.copy(
                    playlistTracks = state.playlistTracks.map { item ->
                        if (item.videoId == track.videoId) {
                            item.copy(isLiked = !item.isLiked)
                        } else {
                            item
                        }
                    }
                )
            }
        }
    }

    fun toggleDownload(track: Track) {
        downloadRepository.toggleDownload(track)
    }

    fun downloadAll(tracks: List<Track>) {
        downloadRepository.downloadTracks(tracks)
    }

    companion object {
        fun provideFactory(
            musicRepository: MusicRepository,
            downloadRepository: DownloadRepository,
            authManager: AuthManager,
            playerConnection: PlayerConnection
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    authManager = authManager,
                    playerConnection = playerConnection
                ) as T
            }
        }
    }
}
