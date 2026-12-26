package com.amil.treblewave.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.SearchResults
import com.amil.treblewave.domain.model.SearchTopResult
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerConnection
import com.amil.treblewave.ui.components.FullDiscographyRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SearchDetailDestination {
    val savedScrollIndex: Int
    val savedScrollOffset: Int

    data class Artist(
        val artistItem: ArtistItem,
        val page: ArtistPage? = null,
        val isLoading: Boolean = true,
        val errorMessage: String? = null,
        override val savedScrollIndex: Int = 0,
        override val savedScrollOffset: Int = 0
    ) : SearchDetailDestination

    data class Album(
        val albumItem: Playlist,
        val page: AlbumPage? = null,
        val isLoading: Boolean = true,
        val errorMessage: String? = null,
        override val savedScrollIndex: Int = 0,
        override val savedScrollOffset: Int = 0
    ) : SearchDetailDestination

    data class Discography(
        val artistName: String,
        val request: FullDiscographyRequest,
        override val savedScrollIndex: Int = 0,
        override val savedScrollOffset: Int = 0
    ) : SearchDetailDestination
}

data class SearchUiState(
    val query: String = "",
    val selectedFilter: SearchFilter = SearchFilter.ALL,
    val isLoading: Boolean = false,
    val searchResults: SearchResults = SearchResults(),
    val suggestions: List<String> = emptyList(),
    val showSuggestions: Boolean = false,
    val expandedSongs: Boolean = false,
    val expandedArtists: Boolean = false,
    val expandedAlbums: Boolean = false,
    val expandedPlaylists: Boolean = false,
    val expandedFeaturedPlaylists: Boolean = false,
    val expandedVideos: Boolean = false,
    val expandedPodcasts: Boolean = false,
    val expandedPodcastEpisodes: Boolean = false,
    val errorMessage: String? = null,
    val hasSearched: Boolean = false,
    val detailStack: List<SearchDetailDestination> = emptyList()
) {
    val activeDetail: SearchDetailDestination?
        get() = detailStack.lastOrNull()
}

class SearchViewModel(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val playerConnection: PlayerConnection
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val recentSearches: StateFlow<List<String>> = musicRepository.recentSearches
    val playerState = playerConnection.uiState
    val currentPlayingVideoId: StateFlow<String?> = playerConnection.currentPlayingVideoId
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> =
        downloadRepository.downloadProgress

    val subscribedArtists: StateFlow<List<ArtistItem>> =
        musicRepository.observeSubscribedArtists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val likedTracks: StateFlow<List<Track>> =
        musicRepository.observeLikedTracks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedPlaylists: StateFlow<List<Playlist>> =
        musicRepository.observePlaylists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var searchJob: Job? = null
    private var debounceJob: Job? = null
    private var suggestionsJob: Job? = null
    private var detailJob: Job? = null

    private var cachedResultsQuery: String = ""
    private val filterResultsCache = mutableMapOf<SearchFilter, SearchResults>()

    fun onQueryChange(newQuery: String) {
        val trimmed = newQuery.trim()
        if (!trimmed.equals(cachedResultsQuery, ignoreCase = true)) {
            cachedResultsQuery = ""
            filterResultsCache.clear()
        }
        _uiState.update {
            it.copy(
                query = newQuery,
                showSuggestions = trimmed.isNotEmpty(),
                errorMessage = null
            )
        }
        debounceJob?.cancel()
        suggestionsJob?.cancel()
        if (trimmed.isEmpty()) {
            searchJob?.cancel()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    searchResults = SearchResults(),
                    suggestions = emptyList(),
                    showSuggestions = false,
                    hasSearched = false
                )
            }
            return
        }
        suggestionsJob = viewModelScope.launch {
            delay(220L)
            val suggestions = musicRepository.fetchSearchSuggestions(trimmed).getOrDefault(emptyList())
                .filterNot { it.equals(trimmed, ignoreCase = true) }
            _uiState.update { state ->
                if (state.query.trim() == trimmed && state.showSuggestions) {
                    state.copy(suggestions = suggestions)
                } else {
                    state
                }
            }
        }
        // Only trigger lightweight 1-request live preview after a deliberate pause so typing
        // never triggers multi-request bursts or YouTube Music 429 rate-limits.
        if (trimmed.length >= 2) {
            debounceJob = viewModelScope.launch {
                delay(680L)
                performSearch(recordInHistory = false, hideSuggestions = false, lightweight = true)
            }
        }
    }

    fun onSuggestionSelected(suggestion: String) {
        val cleaned = suggestion.trim()
        if (cleaned.isEmpty()) return
        if (!cleaned.equals(cachedResultsQuery, ignoreCase = true)) {
            cachedResultsQuery = ""
            filterResultsCache.clear()
        }
        suggestionsJob?.cancel()
        debounceJob?.cancel()
        _uiState.update {
            it.copy(
                query = cleaned,
                showSuggestions = false,
                suggestions = emptyList()
            )
        }
        performSearch(recordInHistory = true, hideSuggestions = true)
    }

    fun onFillSuggestion(suggestion: String) {
        onQueryChange(suggestion)
    }

    fun dismissSuggestions() {
        suggestionsJob?.cancel()
        _uiState.update { it.copy(showSuggestions = false, suggestions = emptyList()) }
    }

    fun onRecentSearchSelected(recentQuery: String) {
        val cleaned = recentQuery.trim()
        if (cleaned.isEmpty()) return
        if (!cleaned.equals(cachedResultsQuery, ignoreCase = true)) {
            cachedResultsQuery = ""
            filterResultsCache.clear()
        }
        suggestionsJob?.cancel()
        debounceJob?.cancel()
        _uiState.update {
            it.copy(
                query = cleaned,
                showSuggestions = false,
                suggestions = emptyList()
            )
        }
        performSearch(recordInHistory = true, hideSuggestions = true)
    }

    fun onRemoveRecentSearch(recentQuery: String) {
        musicRepository.removeRecentSearch(recentQuery)
    }

    fun onClearAllRecentSearches() {
        musicRepository.clearRecentSearches()
    }

    fun onFilterSelected(filter: SearchFilter) {
        if (_uiState.value.selectedFilter == filter && _uiState.value.detailStack.isEmpty()) return
        suggestionsJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        val normalizedQuery = currentQuery.lowercase()
        val cachedForTab = if (normalizedQuery.isNotEmpty() && normalizedQuery == cachedResultsQuery) {
            filterResultsCache[filter]
        } else {
            null
        }
        if (cachedForTab != null) {
            searchJob?.cancel()
            detailJob?.cancel()
            _uiState.update {
                it.copy(
                    selectedFilter = filter,
                    isLoading = false,
                    errorMessage = null,
                    hasSearched = true,
                    searchResults = cachedForTab,
                    showSuggestions = false,
                    suggestions = emptyList(),
                    expandedSongs = false,
                    expandedArtists = false,
                    expandedAlbums = false,
                    expandedPlaylists = false,
                    expandedFeaturedPlaylists = false,
                    expandedVideos = false,
                    expandedPodcasts = false,
                    expandedPodcastEpisodes = false,
                    detailStack = emptyList()
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                selectedFilter = filter,
                showSuggestions = false,
                suggestions = emptyList(),
                detailStack = emptyList()
            )
        }
        if (currentQuery.isNotBlank()) {
            performSearch(recordInHistory = false, hideSuggestions = true)
        }
    }

    fun toggleExpandSongs() {
        _uiState.update { it.copy(expandedSongs = !it.expandedSongs) }
    }

    fun toggleExpandArtists() {
        _uiState.update { it.copy(expandedArtists = !it.expandedArtists) }
    }

    fun toggleExpandAlbums() {
        _uiState.update { it.copy(expandedAlbums = !it.expandedAlbums) }
    }

    fun toggleExpandPlaylists() {
        _uiState.update { it.copy(expandedPlaylists = !it.expandedPlaylists) }
    }

    fun toggleExpandFeaturedPlaylists() {
        _uiState.update { it.copy(expandedFeaturedPlaylists = !it.expandedFeaturedPlaylists) }
    }

    fun toggleExpandVideos() {
        _uiState.update { it.copy(expandedVideos = !it.expandedVideos) }
    }

    fun toggleExpandPodcasts() {
        _uiState.update { it.copy(expandedPodcasts = !it.expandedPodcasts) }
    }

    fun toggleExpandPodcastEpisodes() {
        _uiState.update { it.copy(expandedPodcastEpisodes = !it.expandedPodcastEpisodes) }
    }

    fun clearQuery() {
        debounceJob?.cancel()
        suggestionsJob?.cancel()
        searchJob?.cancel()
        detailJob?.cancel()
        cachedResultsQuery = ""
        filterResultsCache.clear()
        _uiState.update {
            it.copy(
                query = "",
                searchResults = SearchResults(),
                suggestions = emptyList(),
                showSuggestions = false,
                expandedSongs = false,
                expandedArtists = false,
                expandedAlbums = false,
                expandedPlaylists = false,
                expandedFeaturedPlaylists = false,
                expandedVideos = false,
                expandedPodcasts = false,
                expandedPodcastEpisodes = false,
                isLoading = false,
                errorMessage = null,
                hasSearched = false,
                detailStack = emptyList()
            )
        }
    }

    fun retrySearch() {
        debounceJob?.cancel()
        suggestionsJob?.cancel()
        searchJob?.cancel()
        detailJob?.cancel()
        filterResultsCache.remove(_uiState.value.selectedFilter)
        performSearch(recordInHistory = false, hideSuggestions = true, forceRefreshVisitor = true)
    }

    fun performSearch(
        recordInHistory: Boolean = true,
        hideSuggestions: Boolean = true,
        forceRefreshVisitor: Boolean = false,
        lightweight: Boolean = false
    ) {
        debounceJob?.cancel()
        if (hideSuggestions) {
            suggestionsJob?.cancel()
        }
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.isEmpty()) return
        val normalizedQuery = currentQuery.lowercase()
        val filter = _uiState.value.selectedFilter

        if (recordInHistory) {
            musicRepository.addRecentSearch(currentQuery)
        }

        if (!forceRefreshVisitor && !lightweight && normalizedQuery == cachedResultsQuery) {
            val cached = filterResultsCache[filter]
            if (cached != null) {
                searchJob?.cancel()
                detailJob?.cancel()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        hasSearched = true,
                        searchResults = cached,
                        showSuggestions = if (hideSuggestions) false else it.showSuggestions,
                        suggestions = if (hideSuggestions) emptyList() else it.suggestions,
                        detailStack = emptyList()
                    )
                }
                return
            }
        }

        searchJob?.cancel()
        detailJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    hasSearched = true,
                    showSuggestions = if (hideSuggestions) false else it.showSuggestions,
                    suggestions = if (hideSuggestions) emptyList() else it.suggestions,
                    expandedSongs = false,
                    expandedArtists = false,
                    expandedAlbums = false,
                    expandedPlaylists = false,
                    expandedFeaturedPlaylists = false,
                    expandedVideos = false,
                    expandedPodcasts = false,
                    expandedPodcastEpisodes = false,
                    detailStack = emptyList()
                )
            }

            val result = try {
                kotlinx.coroutines.withTimeout(18_000L) {
                    if (forceRefreshVisitor) {
                        kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                            musicRepository.refreshVisitorData()
                        }
                    }
                    musicRepository.searchAll(currentQuery, filter, lightweight = lightweight)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                if (ce is kotlinx.coroutines.TimeoutCancellationException) {
                    Result.failure(Exception("Search timed out. Check your connection and tap Retry."))
                } else {
                    throw ce
                }
            }

            result.fold(
                onSuccess = { results ->
                    if (!lightweight) {
                        if (cachedResultsQuery != normalizedQuery) {
                            cachedResultsQuery = normalizedQuery
                            filterResultsCache.clear()
                        }
                        filterResultsCache[filter] = results
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            searchResults = results,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    val rawMsg = error.localizedMessage.orEmpty()
                    val cleanMsg = if (rawMsg.contains("<html", ignoreCase = true) ||
                        rawMsg.contains("<!doctype", ignoreCase = true) ||
                        rawMsg.contains("<title>", ignoreCase = true) ||
                        rawMsg.isBlank()
                    ) {
                        "YouTube Music temporarily blocked this request. Tap Retry."
                    } else {
                        rawMsg
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = cleanMsg
                        )
                    }
                }
            )
        }
    }

    private fun recordCurrentQueryInHistory() {
        val current = _uiState.value.query.trim()
        if (current.isNotEmpty()) {
            musicRepository.addRecentSearch(current)
        }
        _uiState.update { it.copy(showSuggestions = false) }
    }

    fun openArtist(artist: ArtistItem) {
        recordCurrentQueryInHistory()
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
        updateTopDetail {
            active.copy(isLoading = true, errorMessage = null)
        }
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
                            current.copy(
                                page = page,
                                isLoading = false,
                                errorMessage = null
                            )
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
                                errorMessage = error.localizedMessage ?: "Failed to load artist page"
                            )
                        } else {
                            current
                        }
                    }
                }
            )
        }
    }

    fun openAlbum(album: Playlist) {
        recordCurrentQueryInHistory()
        val isPlaylist = !album.isAlbum ||
            album.playlistId.startsWith("VL") ||
            album.playlistId.startsWith("PL") ||
            album.playlistId.startsWith("RDCLAK5uy_") ||
            album.playlistId.startsWith("RDTMAK5uy_") ||
            album.playlistId.startsWith("RDEM") ||
            MusicRepository.isOfflineLocalPlaylistId(album.playlistId)
        val initialPage = AlbumPage(
            albumId = album.playlistId,
            title = album.title,
            artistName = album.cleanArtistSubtitle,
            yearOrSubtitle = album.subtitle,
            thumbnailUrl = album.highResThumbnailUrl,
            isExplicit = if (isPlaylist) false else album.isExplicit,
            isPlaylist = isPlaylist
        )
        val destination = SearchDetailDestination.Album(
            albumItem = album,
            page = initialPage,
            isLoading = true,
            errorMessage = null
        )
        _uiState.update { state ->
            val currentTop = state.detailStack.lastOrNull()
            val nextStack = if (currentTop is SearchDetailDestination.Album &&
                currentTop.albumItem.playlistId == album.playlistId
            ) {
                state.detailStack.dropLast(1) + destination
            } else {
                state.detailStack + destination
            }
            state.copy(detailStack = nextStack)
        }
        loadAlbumDestination(album)
    }

    fun retryActiveAlbum() {
        val active = _uiState.value.activeDetail as? SearchDetailDestination.Album ?: return
        updateTopDetail {
            active.copy(isLoading = true, errorMessage = null)
        }
        loadAlbumDestination(active.albumItem)
    }

    private fun loadAlbumDestination(album: Playlist) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val result = musicRepository.fetchAlbumPage(
                albumId = album.playlistId,
                fallbackAlbum = album
            )
            result.fold(
                onSuccess = { page ->
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Album &&
                            current.albumItem.playlistId == album.playlistId
                        ) {
                            current.copy(
                                page = page,
                                isLoading = false,
                                errorMessage = null
                            )
                        } else {
                            current
                        }
                    }
                },
                onFailure = { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Album &&
                            current.albumItem.playlistId == album.playlistId
                        ) {
                            current.copy(
                                page = null,
                                isLoading = false,
                                errorMessage = error.localizedMessage ?: "Failed to load album"
                            )
                        } else {
                            current
                        }
                    }
                }
            )
        }
    }

    fun openDiscography(artistName: String, request: FullDiscographyRequest) {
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
            if (state.detailStack.isEmpty()) {
                state
            } else {
                state.copy(detailStack = state.detailStack.dropLast(1))
            }
        }
    }

    private fun updateTopDetail(transform: (SearchDetailDestination) -> SearchDetailDestination) {
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) {
                state
            } else {
                val updated = state.detailStack.dropLast(1) + transform(state.detailStack.last())
                state.copy(detailStack = updated)
            }
        }
    }

    fun onTrackSelected(track: Track, queueOverride: List<Track>? = null) {
        recordCurrentQueryInHistory()
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.recordPlaylistListened(it.albumItem.playlistId)
        }
        val queue = queueOverride
            ?.takeIf { it.isNotEmpty() }
            ?: _uiState.value.searchResults.songs.ifEmpty { listOf(track) }
        playerConnection.playTrack(track = track, queue = queue)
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

    fun onToggleLike(track: Track) {
        viewModelScope.launch {
            val newLiked = musicRepository.toggleLike(track)
            playerConnection.updateTrackLikedState(track.videoId, newLiked)
            _uiState.update { state ->
                val updatedSongs = state.searchResults.songs.map { item ->
                    if (item.videoId == track.videoId) item.copy(isLiked = newLiked) else item
                }
                val updatedVideos = state.searchResults.videos.map { item ->
                    if (item.videoId == track.videoId) item.copy(isLiked = newLiked) else item
                }
                val updatedStack = state.detailStack.map { dest ->
                    when (dest) {
                        is SearchDetailDestination.Artist -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(
                                page = page.copy(
                                    topSongs = page.topSongs.map { item ->
                                        if (item.videoId == track.videoId) {
                                            item.copy(isLiked = newLiked)
                                        } else {
                                            item
                                        }
                                    }
                                )
                            )
                        }
                        is SearchDetailDestination.Album -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(
                                page = page.copy(
                                    tracks = page.tracks.map { item ->
                                        if (item.videoId == track.videoId) {
                                            item.copy(isLiked = newLiked)
                                        } else {
                                            item
                                        }
                                    }
                                )
                            )
                        }
                        is SearchDetailDestination.Discography -> dest
                    }
                }
                val updatedTopResult = when (val top = state.searchResults.topResult) {
                    is SearchTopResult.TrackResult -> {
                        if (top.track.videoId == track.videoId) {
                            top.copy(track = top.track.copy(isLiked = newLiked))
                        } else {
                            top
                        }
                    }
                    else -> top
                }
                state.copy(
                    searchResults = state.searchResults.copy(
                        topResult = updatedTopResult,
                        songs = updatedSongs,
                        videos = updatedVideos
                    ),
                    detailStack = updatedStack
                )
            }
        }
    }

    fun clearDetailStack() {
        detailJob?.cancel()
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) state else state.copy(detailStack = emptyList())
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
            filter = SearchFilter.SONGS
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

    companion object {
        fun provideFactory(
            musicRepository: MusicRepository,
            downloadRepository: DownloadRepository,
            playerConnection: PlayerConnection
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SearchViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    playerConnection = playerConnection
                ) as T
            }
        }
    }
}
