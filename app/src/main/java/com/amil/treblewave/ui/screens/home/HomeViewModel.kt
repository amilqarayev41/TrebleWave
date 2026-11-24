package com.amil.treblewave.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.HomeFeed
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerConnection
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val hasLoadedRemoteFeed: Boolean = false,
    val isRefreshing: Boolean = false,
    val isMoodLoading: Boolean = false,
    val selectedMood: HomeMoodChip? = null,
    val activeFeedMood: HomeMoodChip? = null,
    val feed: HomeFeed = HomeFeed(),
    val errorMessage: String? = null,
    val detailStack: List<SearchDetailDestination> = emptyList()
) {
    val activeDetail: SearchDetailDestination?
        get() = detailStack.lastOrNull()
}

class HomeViewModel(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val authManager: AuthManager,
    private val playerConnection: PlayerConnection
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val playerState = playerConnection.uiState
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> =
        downloadRepository.downloadProgress

    val subscribedArtists: StateFlow<List<ArtistItem>> =
        musicRepository.observeSubscribedArtists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedPlaylists: StateFlow<List<Playlist>> =
        musicRepository.observePlaylists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var feedJob: Job? = null
    private var detailJob: Job? = null

    init {
        viewModelScope.launch {
            authManager.authState
                .distinctUntilChangedBy { state ->
                    (state as? AuthState.SignedIn)?.sapisid ?: "signed_out"
                }
                .collect {
                    loadHomeFeed()
                }
        }
        viewModelScope.launch {
            musicRepository.recentVideoIds.collect {
                val localRecents = musicRepository.getLocalRecentTracks()
                if (localRecents.isNotEmpty()) {
                    _uiState.update { state ->
                        val updatedRecents = (localRecents + state.feed.recents)
                            .distinctBy { it.videoId }
                            .take(16)
                        state.copy(feed = state.feed.copy(recents = updatedRecents))
                    }
                }
            }
        }
    }

    fun onMoodSelected(mood: HomeMoodChip?) {
        val current = _uiState.value.selectedMood
        val nextMood = if (mood != null && current?.title.equals(mood.title, ignoreCase = true)) {
            null
        } else {
            mood
        }
        _uiState.update { it.copy(selectedMood = nextMood) }
        loadHomeFeed(isPullRefresh = false, isMoodSwitch = true)
    }

    fun refreshHomeFeed() {
        loadHomeFeed(isPullRefresh = true, isMoodSwitch = false)
    }

    fun loadHomeFeed(
        isPullRefresh: Boolean = false,
        isMoodSwitch: Boolean = false
    ) {
        feedJob?.cancel()
        val requestedMood = _uiState.value.selectedMood
        feedJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isPullRefresh && !isMoodSwitch && !it.hasLoadedRemoteFeed,
                    isRefreshing = isPullRefresh,
                    isMoodLoading = isMoodSwitch,
                    errorMessage = null
                )
            }
            val result = musicRepository.fetchHomeFeed(selectedMood = requestedMood)
            result.fold(
                onSuccess = { homeFeed ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            hasLoadedRemoteFeed = true,
                            isRefreshing = false,
                            isMoodLoading = false,
                            activeFeedMood = requestedMood,
                            feed = homeFeed,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            hasLoadedRemoteFeed = true,
                            isRefreshing = false,
                            isMoodLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to load Home feed"
                        )
                    }
                }
            )
        }
    }

    fun onTrackSelected(track: Track, queue: List<Track>) {
        val effectiveQueue = queue.ifEmpty { listOf(track) }
        playerConnection.playTrack(track = track, queue = effectiveQueue)
    }

    fun playAllTracks(tracks: List<Track>) {
        val first = tracks.firstOrNull() ?: return
        playerConnection.playTrack(track = first, queue = tracks)
    }

    fun shuffleAllTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playerConnection.playShuffled(tracks)
    }

    fun openArtist(artist: ArtistItem) {
        val initialPage = ArtistPage(
            artistId = artist.artistId,
            name = artist.name,
            subscriberCountText = artist.subtitle,
            bannerUrl = artist.highResThumbnailUrl
        )
        val destination = SearchDetailDestination.Artist(
            artistItem = artist,
            page = initialPage,
            isLoading = true,
            errorMessage = null
        )
        _uiState.update { state ->
            state.copy(detailStack = state.detailStack + destination)
        }
        loadArtistDestination(artist)
    }

    fun retryActiveArtist() {
        val active = _uiState.value.activeDetail as? SearchDetailDestination.Artist ?: return
        updateTopDetail { active.copy(isLoading = true, errorMessage = null) }
        loadArtistDestination(active.artistItem)
    }

    private fun loadArtistDestination(artist: ArtistItem) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val result = musicRepository.fetchArtistPage(
                artistId = artist.artistId,
                fallbackArtist = artist
            )
            result.fold(
                onSuccess = { page ->
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Artist &&
                            current.artistItem.artistId == artist.artistId
                        ) {
                            current.copy(page = page, isLoading = false, errorMessage = null)
                        } else {
                            current
                        }
                    }
                },
                onFailure = { error ->
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Artist &&
                            current.artistItem.artistId == artist.artistId
                        ) {
                            current.copy(
                                page = null,
                                isLoading = false,
                                errorMessage = error.localizedMessage ?: "Failed to load artist"
                            )
                        } else {
                            current
                        }
                    }
                }
            )
        }
    }

    fun openAlbumOrPlaylist(playlist: Playlist) {
        val initialPage = AlbumPage(
            albumId = playlist.playlistId,
            title = playlist.title,
            artistName = playlist.cleanArtistSubtitle,
            yearOrSubtitle = playlist.subtitle,
            thumbnailUrl = playlist.highResThumbnailUrl,
            isExplicit = if (playlist.isAlbum) playlist.isExplicit else false,
            isPlaylist = !playlist.isAlbum
        )
        val destination = SearchDetailDestination.Album(
            albumItem = playlist,
            page = initialPage,
            isLoading = true,
            errorMessage = null
        )
        _uiState.update { state ->
            state.copy(detailStack = state.detailStack + destination)
        }
        loadAlbumOrPlaylistDestination(playlist)
    }

    fun retryActiveAlbum() {
        val active = _uiState.value.activeDetail as? SearchDetailDestination.Album ?: return
        updateTopDetail { active.copy(isLoading = true, errorMessage = null) }
        loadAlbumOrPlaylistDestination(active.albumItem)
    }

    private fun loadAlbumOrPlaylistDestination(playlist: Playlist) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val result = musicRepository.fetchAlbumPage(
                albumId = playlist.playlistId,
                fallbackAlbum = playlist
            )
            result.fold(
                onSuccess = { page ->
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Album &&
                            current.albumItem.playlistId == playlist.playlistId
                        ) {
                            current.copy(page = page, isLoading = false, errorMessage = null)
                        } else {
                            current
                        }
                    }
                },
                onFailure = { error ->
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Album &&
                            current.albumItem.playlistId == playlist.playlistId
                        ) {
                            current.copy(
                                page = null,
                                isLoading = false,
                                errorMessage = error.localizedMessage ?: "Failed to load tracks"
                            )
                        } else {
                            current
                        }
                    }
                }
            )
        }
    }

    fun navigateBackFromDetail() {
        detailJob?.cancel()
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) state
            else state.copy(detailStack = state.detailStack.dropLast(1))
        }
    }

    private fun updateTopDetail(transform: (SearchDetailDestination) -> SearchDetailDestination) {
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) state
            else {
                val updated = state.detailStack.dropLast(1) + transform(state.detailStack.last())
                state.copy(detailStack = updated)
            }
        }
    }

    fun onToggleLike(track: Track) {
        viewModelScope.launch {
            musicRepository.toggleLike(track)
            _uiState.update { state ->
                fun List<Track>.toggleId(): List<Track> = map {
                    if (it.videoId == track.videoId) it.copy(isLiked = !it.isLiked) else it
                }
                val updatedFeed = state.feed.copy(
                    recents = state.feed.recents.toggleId(),
                    topPicks = state.feed.topPicks.toggleId()
                )
                val updatedStack = state.detailStack.map { dest ->
                    when (dest) {
                        is SearchDetailDestination.Artist -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(page = page.copy(topSongs = page.topSongs.toggleId()))
                        }
                        is SearchDetailDestination.Album -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(page = page.copy(tracks = page.tracks.toggleId()))
                        }
                    }
                }
                state.copy(feed = updatedFeed, detailStack = updatedStack)
            }
        }
    }

    fun onToggleDownload(track: Track) {
        downloadRepository.toggleDownload(track)
    }

    fun onDownloadAll(tracks: List<Track>) {
        downloadRepository.downloadTracks(tracks)
    }

    fun startRadio(track: Track) {
        playerConnection.startRadio(track)
    }

    fun toggleSubscribeArtist(artist: ArtistItem) {
        viewModelScope.launch {
            musicRepository.toggleArtistSubscription(artist)
        }
    }

    fun toggleSaveAlbum(album: Playlist) {
        viewModelScope.launch {
            musicRepository.toggleSaveAlbum(album)
        }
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
                return HomeViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    authManager = authManager,
                    playerConnection = playerConnection
                ) as T
            }
        }
    }
}
