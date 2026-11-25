package com.amil.treblewave.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.media.PlayerConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import android.content.Context
import com.amil.treblewave.data.local.LocalAudioScanner

enum class LibraryTab(val title: String) {
    DOWNLOADS("Downloads"),
    PLAYLISTS("Playlists"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    LOCAL_FILES("Local files")
}

enum class DownloadsSubView(val label: String) {
    ALL_SONGS("All Songs"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    CACHED_SONGS("Cached Songs")
}

enum class LibrarySortOrder(val label: String) {
    RECENTLY_ADDED("Recently added"),
    LAST_LISTENED("Last listened"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    MOST_TRACKS("Most tracks")
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.DOWNLOADS,
    val selectedDownloadsSubView: DownloadsSubView = DownloadsSubView.ALL_SONGS,
    val selectedSortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_ADDED,
    val isSyncing: Boolean = false,
    val syncMessage: String? = null,
    val selectedPlaylist: Playlist? = null,
    val playlistTracks: List<Track> = emptyList(),
    val isLoadingPlaylistTracks: Boolean = false,
    val playlistErrorMessage: String? = null,
    val selectedArtist: ArtistItem? = null,
    val artistPage: ArtistPage? = null,
    val isLoadingArtistPage: Boolean = false,
    val artistErrorMessage: String? = null,
    val localAudioTracks: List<Track> = emptyList(),
    val isScanningLocalFiles: Boolean = false
)

class LibraryViewModel(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val authManager: AuthManager,
    private val playerConnection: PlayerConnection,
    private val artworkLoader: ArtworkLoader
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

    val cachedTracks: StateFlow<List<Track>> = downloadRepository.observeCachedTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<Playlist>> = musicRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val subscribedArtists: StateFlow<List<ArtistItem>> = musicRepository.observeSubscribedArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlistTrackCrossRefs: StateFlow<List<PlaylistTrackCrossRef>> =
        musicRepository.observeAllPlaylistTrackCrossRefs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlistLastListened: StateFlow<Map<String, Long>> = musicRepository.playlistLastListened
    val recentVideoIds: StateFlow<List<String>> = musicRepository.recentVideoIds

    private var hasAutoSyncedSession = false

    init {
        viewModelScope.launch {
            authManager.authState.collect { state ->
                if (state is AuthState.SignedIn && !hasAutoSyncedSession) {
                    hasAutoSyncedSession = true
                    launch { runCatching { musicRepository.fetchAccountProfile() } }
                    syncLibrary()
                } else if (state is AuthState.SignedOut) {
                    hasAutoSyncedSession = false
                }
            }
        }
        // Pre-warm Library playlist, album, artist, and song covers from persistent disk cache
        viewModelScope.launch {
            allPlaylists.collect { items ->
                if (items.isNotEmpty()) {
                    artworkLoader.warmFromDiskOrPrefetch(
                        items = items.take(40).map { null to it.thumbnailUrl },
                        size = 512,
                        fetchMissingFromNetwork = true
                    )
                }
            }
        }
        viewModelScope.launch {
            subscribedArtists.collect { artists ->
                if (artists.isNotEmpty()) {
                    artworkLoader.warmFromDiskOrPrefetch(
                        items = artists.take(30).map { null to it.thumbnailUrl },
                        size = 512,
                        fetchMissingFromNetwork = true
                    )
                }
            }
        }
        viewModelScope.launch {
            likedTracks.collect { tracks ->
                if (tracks.isNotEmpty()) {
                    artworkLoader.warmFromDiskOrPrefetch(
                        items = tracks.take(30).map { it.videoId to it.thumbnailUrl },
                        size = 512,
                        fetchMissingFromNetwork = true
                    )
                }
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        if (tab == LibraryTab.DOWNLOADS) {
            downloadRepository.refreshCacheSize()
        }
        _uiState.update {
            it.copy(
                selectedTab = tab,
                selectedPlaylist = null,
                playlistErrorMessage = null,
                selectedArtist = null,
                artistErrorMessage = null
            )
        }
    }

    fun selectSortOrder(order: LibrarySortOrder) {
        _uiState.update { it.copy(selectedSortOrder = order) }
    }

    fun scanLocalAudioFiles(context: Context) {
        if (_uiState.value.isScanningLocalFiles) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningLocalFiles = true) }
            val scanned = LocalAudioScanner.scanDeviceAudioTracks(context)
            _uiState.update {
                it.copy(
                    localAudioTracks = scanned,
                    isScanningLocalFiles = false
                )
            }
        }
    }

    fun selectDownloadsSubView(subView: DownloadsSubView) {
        if (subView == DownloadsSubView.CACHED_SONGS) {
            downloadRepository.refreshCacheSize()
        }
        _uiState.update { it.copy(selectedDownloadsSubView = subView) }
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
            launch { runCatching { musicRepository.fetchAccountProfile() } }
            val result = musicRepository.syncLibrary()
            result.fold(
                onSuccess = { summary ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Synced ${summary.likedSongsCount} liked, " +
                                "${summary.playlistsCount} playlists, ${summary.albumsCount} albums, " +
                                "${summary.artistsCount} artists"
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
        musicRepository.recordPlaylistListened(playlist.playlistId)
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

    fun openVirtualDownloadPlaylist(playlist: Playlist, offlineTracks: List<Track>) {
        _uiState.update {
            it.copy(
                selectedPlaylist = playlist,
                playlistTracks = offlineTracks,
                isLoadingPlaylistTracks = false,
                playlistErrorMessage = null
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

    fun openArtist(artist: ArtistItem) {
        val initialPage = ArtistPage(
            artistId = artist.artistId,
            name = artist.name,
            subscriberCountText = artist.subtitle,
            bannerUrl = artist.highResThumbnailUrl
        )
        _uiState.update {
            it.copy(
                selectedArtist = artist,
                artistPage = initialPage,
                isLoadingArtistPage = true,
                artistErrorMessage = null,
                selectedPlaylist = null
            )
        }
        viewModelScope.launch {
            val result = musicRepository.fetchArtistPage(
                artistId = artist.artistId,
                fallbackArtist = artist
            )
            result.fold(
                onSuccess = { page ->
                    _uiState.update {
                        if (it.selectedArtist?.artistId == artist.artistId) {
                            it.copy(
                                artistPage = page,
                                isLoadingArtistPage = false,
                                artistErrorMessage = null
                            )
                        } else {
                            it
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        if (it.selectedArtist?.artistId == artist.artistId) {
                            it.copy(
                                artistPage = null,
                                isLoadingArtistPage = false,
                                artistErrorMessage = err.localizedMessage ?: "Failed to load artist"
                            )
                        } else {
                            it
                        }
                    }
                }
            )
        }
    }

    fun closeArtistDetail() {
        _uiState.update {
            it.copy(
                selectedArtist = null,
                artistPage = null,
                isLoadingArtistPage = false,
                artistErrorMessage = null
            )
        }
    }

    fun createPlaylist(
        title: String,
        description: String = "",
        onCreated: ((Playlist) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = musicRepository.createPlaylist(title, description)
            result.onSuccess { created ->
                onCreated?.invoke(created)
            }
        }
    }

    fun renamePlaylist(playlist: Playlist, newTitle: String) {
        viewModelScope.launch {
            val result = musicRepository.renamePlaylist(playlist, newTitle)
            result.onSuccess {
                _uiState.update { state ->
                    if (state.selectedPlaylist?.playlistId == playlist.playlistId) {
                        state.copy(selectedPlaylist = state.selectedPlaylist.copy(title = newTitle.trim()))
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            val result = musicRepository.deletePlaylist(playlist)
            result.onSuccess {
                _uiState.update { state ->
                    if (state.selectedPlaylist?.playlistId == playlist.playlistId) {
                        state.copy(
                            selectedPlaylist = null,
                            playlistTracks = emptyList()
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun removeTrackFromSelectedPlaylist(track: Track) {
        val currentPlaylist = _uiState.value.selectedPlaylist ?: return
        viewModelScope.launch {
            val result = musicRepository.removeTrackFromPlaylist(currentPlaylist.playlistId, track)
            result.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        playlistTracks = state.playlistTracks.filterNot { it.videoId == track.videoId }
                    )
                }
            }
        }
    }

    fun toggleSaveAlbum(album: Playlist) {
        viewModelScope.launch {
            musicRepository.toggleSaveAlbum(album)
        }
    }

    fun toggleSubscribeArtist(artist: ArtistItem) {
        viewModelScope.launch {
            musicRepository.toggleArtistSubscription(artist)
        }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        _uiState.value.selectedPlaylist?.let { musicRepository.recordPlaylistListened(it.playlistId) }
        playerConnection.playTrack(track = track, queue = queue)
    }

    fun shuffleTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        _uiState.value.selectedPlaylist?.let { musicRepository.recordPlaylistListened(it.playlistId) }
        playerConnection.playShuffled(tracks)
    }

    fun startRadio(track: Track) {
        playerConnection.startRadio(track)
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
                    },
                    artistPage = state.artistPage?.let { page ->
                        page.copy(
                            topSongs = page.topSongs.map { item ->
                                if (item.videoId == track.videoId) {
                                    item.copy(isLiked = !item.isLiked)
                                } else {
                                    item
                                }
                            }
                        )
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
            playerConnection: PlayerConnection,
            artworkLoader: ArtworkLoader
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    authManager = authManager,
                    playerConnection = playerConnection,
                    artworkLoader = artworkLoader
                ) as T
            }
        }
    }
}
