package com.amil.treblewave.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.lastfm.LastFmAuthManager
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.RankedStatItem
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.HomeFeed
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.media.PlayerConnection
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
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
    private val playerConnection: PlayerConnection,
    private val artworkLoader: ArtworkLoader,
    private val lastFmAuthManager: LastFmAuthManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val playerState = playerConnection.uiState
    val currentPlayingVideoId: StateFlow<String?> = playerConnection.currentPlayingVideoId
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> =
        downloadRepository.downloadProgress

    val subscribedArtists: StateFlow<List<ArtistItem>> =
        musicRepository.observeSubscribedArtists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val authState: StateFlow<AuthState> = authManager.authState
    val likedTracks: StateFlow<List<Track>> =
        musicRepository.observeLikedTracks()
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
                    (state as? AuthState.SignedIn)?.let {
                        "${it.sapisid}_${it.delegatedSessionId.orEmpty()}_${it.sessionIndex}"
                    } ?: "signed_out"
                }
                .collect {
                    val cached = musicRepository.loadCachedHomeFeed()
                    if (cached != null && !cached.isEmpty) {
                        warmFeedCovers(cached, fetchMissingFromNetwork = false)
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                hasLoadedRemoteFeed = true,
                                feed = cached,
                                errorMessage = null
                            )
                        }
                    }
                    loadHomeFeed()
                }
        }
        // Reload Home automatically whenever Last.fm connects, disconnects, or toggles Home recommendations
        if (lastFmAuthManager != null) {
            viewModelScope.launch {
                lastFmAuthManager.state
                    .map { Triple(it.isConnected, it.homeRecommendationsEnabled, it.username) }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect {
                        loadHomeFeed(isPullRefresh = false, isMoodSwitch = false)
                    }
            }
        }
        viewModelScope.launch {
            musicRepository.recentVideoIds.collect {
                val localRecents = musicRepository.getLocalRecentTracks()
                if (localRecents.isNotEmpty()) {
                    _uiState.update { state ->
                        val updatedRecents = (localRecents + state.feed.recents)
                            .distinctBy { it.videoId }
                            .take(20)
                        state.copy(feed = state.feed.copy(recents = updatedRecents))
                    }
                }
            }
        }
    }

    private fun warmFeedCovers(feed: HomeFeed, fetchMissingFromNetwork: Boolean) {
        val coverPairs = buildList<Pair<String?, String?>> {
            feed.recents.take(12).forEach { add(it.videoId to it.thumbnailUrl) }
            feed.newReleases.take(10).forEach { add(null to it.thumbnailUrl) }
            feed.topPicks.take(10).forEach { add(it.videoId to it.thumbnailUrl) }
            feed.favouriteArtists.take(10).forEach { add(null to it.thumbnailUrl) }
            feed.recommendedAlbums.take(10).forEach { add(null to it.thumbnailUrl) }
            feed.trendingsForYou.take(8).forEach { add(it.videoId to it.thumbnailUrl) }
            feed.fromYourLibrary.take(10).forEach { add(null to it.thumbnailUrl) }
            feed.fromTheCommunity.take(8).forEach { add(null to it.thumbnailUrl) }
            feed.forgottenFavorites.take(8).forEach { add(it.videoId to it.thumbnailUrl) }
            feed.featuredPlaylists.take(10).forEach { add(null to it.thumbnailUrl) }
            feed.mixesForYou.take(10).forEach { add(null to it.thumbnailUrl) }
        }
        artworkLoader.warmFromDiskOrPrefetch(
            items = coverPairs,
            size = 512,
            fetchMissingFromNetwork = fetchMissingFromNetwork
        )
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
            val result = musicRepository.fetchHomeFeed(
                selectedMood = requestedMood,
                forceRefresh = isPullRefresh
            )
            result.fold(
                onSuccess = { homeFeed ->
                    warmFeedCovers(homeFeed, fetchMissingFromNetwork = true)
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
                    if (err is kotlinx.coroutines.CancellationException) throw err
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
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.recordPlaylistListened(it.albumItem.playlistId)
        }
        val effectiveQueue = queue.ifEmpty { listOf(track) }
        playerConnection.playTrack(track = track, queue = effectiveQueue)
    }

    fun playAllTracks(tracks: List<Track>) {
        val first = tracks.firstOrNull() ?: return
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.recordPlaylistListened(it.albumItem.playlistId)
        }
        playerConnection.playTrack(track = first, queue = tracks, preserveShuffle = false)
    }

    fun shuffleAllTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.recordPlaylistListened(it.albumItem.playlistId)
        }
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
            val currentTop = state.detailStack.lastOrNull()
            val nextStack = if (currentTop is SearchDetailDestination.Artist &&
                currentTop.artistItem.artistId == artist.artistId
            ) {
                state.detailStack.dropLast(1) + destination
            } else {
                state.detailStack + destination
            }
            state.copy(detailStack = nextStack)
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
                    if (error is kotlinx.coroutines.CancellationException) throw error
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
        val isPl = !playlist.isAlbum ||
            playlist.playlistId.startsWith("VL") ||
            playlist.playlistId.startsWith("PL") ||
            playlist.playlistId.startsWith("RDCLAK5uy_") ||
            playlist.playlistId.startsWith("RDTMAK5uy_") ||
            playlist.playlistId.startsWith("RDEM") ||
            MusicRepository.isOfflineLocalPlaylistId(playlist.playlistId)
        val initialPage = AlbumPage(
            albumId = playlist.playlistId,
            title = playlist.title,
            artistName = playlist.cleanArtistSubtitle,
            yearOrSubtitle = playlist.subtitle,
            thumbnailUrl = playlist.highResThumbnailUrl,
            isExplicit = if (!isPl) playlist.isExplicit else false,
            isPlaylist = isPl
        )
        val destination = SearchDetailDestination.Album(
            albumItem = playlist,
            page = initialPage,
            isLoading = true,
            errorMessage = null
        )
        _uiState.update { state ->
            val currentTop = state.detailStack.lastOrNull()
            val nextStack = if (currentTop is SearchDetailDestination.Album &&
                currentTop.albumItem.playlistId == playlist.playlistId
            ) {
                state.detailStack.dropLast(1) + destination
            } else {
                state.detailStack + destination
            }
            state.copy(detailStack = nextStack)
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
                    if (error is kotlinx.coroutines.CancellationException) throw error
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

    fun openDiscography(artistName: String, request: com.amil.treblewave.ui.components.FullDiscographyRequest) {
        val destination = SearchDetailDestination.Discography(
            artistName = artistName,
            request = request
        )
        _uiState.update { state ->
            val currentTop = state.detailStack.lastOrNull()
            val nextStack = if (currentTop is SearchDetailDestination.Discography &&
                currentTop.artistName == artistName &&
                currentTop.request.title == request.title &&
                currentTop.request.browseId == request.browseId
            ) {
                state.detailStack.dropLast(1) + destination
            } else {
                state.detailStack + destination
            }
            state.copy(detailStack = nextStack)
        }
    }

    fun updateDiscographyItems(
        artistName: String,
        requestTitle: String,
        browseId: String?,
        items: List<Playlist>
    ) {
        _uiState.update { state ->
            val idx = state.detailStack.indexOfLast { dest ->
                dest is SearchDetailDestination.Discography &&
                    dest.artistName == artistName &&
                    dest.request.title == requestTitle &&
                    dest.request.browseId == browseId
            }
            if (idx < 0) return@update state
            val target = state.detailStack[idx] as SearchDetailDestination.Discography
            if (target.request.initialItems == items) return@update state
            val mutable = state.detailStack.toMutableList()
            mutable[idx] = target.copy(request = target.request.copy(initialItems = items))
            state.copy(detailStack = mutable)
        }
    }

    fun updateArtistScroll(artistId: String, index: Int, offset: Int) {
        _uiState.update { state ->
            val idx = state.detailStack.indexOfLast { dest ->
                dest is SearchDetailDestination.Artist && dest.artistItem.artistId == artistId
            }
            if (idx < 0) return@update state
            val target = state.detailStack[idx] as SearchDetailDestination.Artist
            if (target.savedScrollIndex == index && target.savedScrollOffset == offset) return@update state
            val mutable = state.detailStack.toMutableList()
            mutable[idx] = target.copy(savedScrollIndex = index, savedScrollOffset = offset)
            state.copy(detailStack = mutable)
        }
    }

    fun updateAlbumScroll(playlistId: String, index: Int, offset: Int) {
        _uiState.update { state ->
            val idx = state.detailStack.indexOfLast { dest ->
                dest is SearchDetailDestination.Album && dest.albumItem.playlistId == playlistId
            }
            if (idx < 0) return@update state
            val target = state.detailStack[idx] as SearchDetailDestination.Album
            if (target.savedScrollIndex == index && target.savedScrollOffset == offset) return@update state
            val mutable = state.detailStack.toMutableList()
            mutable[idx] = target.copy(savedScrollIndex = index, savedScrollOffset = offset)
            state.copy(detailStack = mutable)
        }
    }

    fun updateDiscographyScroll(
        artistName: String,
        requestTitle: String,
        browseId: String?,
        index: Int,
        offset: Int
    ) {
        _uiState.update { state ->
            val idx = state.detailStack.indexOfLast { dest ->
                dest is SearchDetailDestination.Discography &&
                    dest.artistName == artistName &&
                    dest.request.title == requestTitle &&
                    dest.request.browseId == browseId
            }
            if (idx < 0) return@update state
            val target = state.detailStack[idx] as SearchDetailDestination.Discography
            if (target.savedScrollIndex == index && target.savedScrollOffset == offset) return@update state
            val mutable = state.detailStack.toMutableList()
            mutable[idx] = target.copy(savedScrollIndex = index, savedScrollOffset = offset)
            state.copy(detailStack = mutable)
        }
    }

    fun navigateBackFromDetail() {
        detailJob?.cancel()
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) state
            else state.copy(detailStack = state.detailStack.dropLast(1))
        }
    }

    fun clearDetailStack() {
        detailJob?.cancel()
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) state else state.copy(detailStack = emptyList())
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
            val newLiked = musicRepository.toggleLike(track)
            playerConnection.updateTrackLikedState(track.videoId, newLiked)
            _uiState.update { state ->
                fun List<Track>.applyLiked(): List<Track> = map {
                    if (it.videoId == track.videoId) it.copy(isLiked = newLiked) else it
                }
                val updatedFeed = state.feed.copy(
                    recents = state.feed.recents.applyLiked(),
                    topPicks = state.feed.topPicks.applyLiked(),
                    trendingsForYou = state.feed.trendingsForYou.applyLiked(),
                    forgottenFavorites = state.feed.forgottenFavorites.applyLiked()
                )
                val updatedStack = state.detailStack.map { dest ->
                    when (dest) {
                        is SearchDetailDestination.Artist -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(page = page.copy(topSongs = page.topSongs.applyLiked()))
                        }
                        is SearchDetailDestination.Album -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(page = page.copy(tracks = page.tracks.applyLiked()))
                        }
                        is SearchDetailDestination.Discography -> dest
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
        val activeAlbum = _uiState.value.activeDetail as? SearchDetailDestination.Album
        if (activeAlbum != null && tracks.isNotEmpty()) {
            val page = activeAlbum.page
            val enriched = activeAlbum.albumItem.copy(
                title = page?.title?.takeIf { it.isNotBlank() } ?: activeAlbum.albumItem.title,
                subtitle = page?.yearOrSubtitle ?: activeAlbum.albumItem.subtitle,
                thumbnailUrl = page?.thumbnailUrl ?: activeAlbum.albumItem.thumbnailUrl,
                isAlbum = if (page != null) !page.isPlaylist else activeAlbum.albumItem.isAlbum,
                trackCount = maxOf(activeAlbum.albumItem.trackCount ?: 0, tracks.size)
            )
            viewModelScope.launch {
                musicRepository.ensureCollectionCachedForOffline(enriched, tracks)
            }
        }
        downloadRepository.downloadTracks(tracks)
    }

    fun onDeleteDownloadedCollection(tracks: List<Track>) {
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.unmarkCollectionDownloaded(it.albumItem.playlistId)
        }
        downloadRepository.deleteDownloadsForTracks(tracks)
    }

    fun startRadio(track: Track) {
        playerConnection.startRadio(track)
    }

    fun playListeningStatsSong(
        clicked: RankedStatItem,
        topSongs: List<RankedStatItem>
    ) {
        viewModelScope.launch {
            val resolvedQueue = topSongs.map { item ->
                musicRepository.getTrackById(item.id) ?: Track(
                    videoId = item.id,
                    title = item.title,
                    artist = item.subtitle.orEmpty().ifBlank { "Unknown Artist" },
                    album = item.album,
                    albumId = item.albumId,
                    artistId = item.artistId,
                    thumbnailUrl = item.thumbnailUrl
                )
            }
            val targetTrack = resolvedQueue.firstOrNull { it.videoId == clicked.id }
                ?: resolvedQueue.firstOrNull()
                ?: return@launch
            playerConnection.playTrack(
                track = targetTrack,
                queue = resolvedQueue,
                preserveShuffle = false
            )
        }
    }

    fun openListeningStatsAlbum(item: RankedStatItem) {
        val directId = item.albumId?.trim()?.takeIf { it.isNotEmpty() }
        if (directId != null) {
            openAlbumOrPlaylist(
                Playlist(
                    playlistId = directId,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    isAlbum = true
                )
            )
            return
        }
        viewModelScope.launch {
            val query = listOfNotNull(item.title, item.subtitle)
                .joinToString(" ")
                .trim()
            val results = musicRepository.searchAll(
                query = query,
                filter = com.amil.treblewave.domain.model.SearchFilter.ALBUMS
            ).getOrNull()?.albums.orEmpty()
            val matched = results.firstOrNull { candidate ->
                candidate.title.equals(item.title, ignoreCase = true)
            } ?: results.firstOrNull()
            if (matched != null) {
                openAlbumOrPlaylist(matched)
            } else {
                val sampleTrack = item.sampleVideoId?.let { musicRepository.getTrackById(it) }
                if (sampleTrack != null) {
                    val resolvedId = sampleTrack.albumId?.takeIf { it.isNotBlank() }
                    if (resolvedId != null) {
                        openAlbumOrPlaylist(
                            Playlist(
                                playlistId = resolvedId,
                                title = item.title,
                                subtitle = item.subtitle,
                                thumbnailUrl = item.thumbnailUrl,
                                isAlbum = true
                            )
                        )
                    }
                }
            }
        }
    }

    fun openListeningStatsArtist(item: RankedStatItem) {
        val directId = item.artistId?.removePrefix("MPLA")?.trim()?.takeIf { it.isNotEmpty() }
        if (directId != null) {
            openArtist(
                ArtistItem(
                    artistId = directId,
                    name = item.title,
                    thumbnailUrl = item.thumbnailUrl
                )
            )
            return
        }
        viewModelScope.launch {
            val results = musicRepository.searchAll(
                query = item.title.trim(),
                filter = com.amil.treblewave.domain.model.SearchFilter.ARTISTS
            ).getOrNull()?.artists.orEmpty()
            val matched = results.firstOrNull { candidate ->
                candidate.name.equals(item.title, ignoreCase = true)
            } ?: results.firstOrNull()
            if (matched != null) {
                openArtist(matched)
            }
        }
    }

    fun toggleSubscribeArtist(artist: ArtistItem) {
        viewModelScope.launch {
            musicRepository.toggleArtistSubscription(artist)
        }
    }

    fun toggleSaveAlbum(album: Playlist, albumPage: AlbumPage? = null) {
        viewModelScope.launch {
            musicRepository.toggleSaveAlbum(album, albumPage)
        }
    }

    suspend fun searchSongsToAdd(query: String): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return musicRepository.searchAll(
            query = trimmed,
            filter = com.amil.treblewave.domain.model.SearchFilter.SONGS
        ).getOrNull()?.songs.orEmpty()
    }

    fun addTrackToSelectedPlaylist(track: Track) {
        val activeAlbum = _uiState.value.activeDetail as? SearchDetailDestination.Album ?: return
        val playlist = activeAlbum.albumItem
        val playlistId = playlist.playlistId
        viewModelScope.launch {
            runCatching { musicRepository.addTrackToLocalPlaylist(playlist, track) }
            updateTopDetail { dest ->
                if (dest is SearchDetailDestination.Album &&
                    dest.albumItem.playlistId == playlistId
                ) {
                    val page = dest.page ?: return@updateTopDetail dest
                    if (page.tracks.any { it.videoId == track.videoId }) {
                        dest
                    } else {
                        dest.copy(page = page.copy(tracks = page.tracks + track))
                    }
                } else {
                    dest
                }
            }
        }
    }

    fun removeTrackFromSelectedPlaylist(track: Track) {
        val activeAlbum = _uiState.value.activeDetail as? SearchDetailDestination.Album ?: return
        val playlistId = activeAlbum.albumItem.playlistId
        viewModelScope.launch {
            val result = musicRepository.removeTrackFromPlaylist(playlistId, track)
            result.onSuccess {
                updateTopDetail { dest ->
                    if (dest is SearchDetailDestination.Album &&
                        dest.albumItem.playlistId == playlistId
                    ) {
                        val updatedPage = dest.page?.copy(
                            tracks = dest.page.tracks.filterNot { it.videoId == track.videoId }
                        )
                        dest.copy(page = updatedPage)
                    } else {
                        dest
                    }
                }
            }
        }
    }

    fun editPlaylistDetails(
        playlist: Playlist,
        newTitle: String,
        newDescription: String?,
        customCoverUri: android.net.Uri?
    ) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        val descTrimmed = newDescription?.trim()
        viewModelScope.launch {
            val result = musicRepository.editPlaylistDetails(
                playlist = playlist,
                newTitle = trimmed,
                newDescription = descTrimmed,
                customCoverUri = customCoverUri
            )
            result.onSuccess { updated ->
                updateTopDetail { dest ->
                    if (dest is SearchDetailDestination.Album &&
                        dest.albumItem.playlistId == playlist.playlistId
                    ) {
                        dest.copy(
                            albumItem = updated,
                            page = dest.page?.copy(
                                title = updated.title,
                                description = descTrimmed?.takeIf { it.isNotBlank() } ?: dest.page.description,
                                thumbnailUrl = updated.thumbnailUrl ?: dest.page.thumbnailUrl
                            )
                        )
                    } else {
                        dest
                    }
                }
            }
        }
    }

    companion object {
        fun provideFactory(
            musicRepository: MusicRepository,
            downloadRepository: DownloadRepository,
            authManager: AuthManager,
            playerConnection: PlayerConnection,
            artworkLoader: ArtworkLoader,
            lastFmAuthManager: LastFmAuthManager? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    authManager = authManager,
                    playerConnection = playerConnection,
                    artworkLoader = artworkLoader,
                    lastFmAuthManager = lastFmAuthManager
                ) as T
            }
        }
    }
}
