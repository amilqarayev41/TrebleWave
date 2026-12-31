package com.amil.treblewave.ui.screens.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.local.LocalAudioScanner
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.media.PlayerConnection
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val title: String) {
    DOWNLOADS("Downloads"),
    PLAYLISTS("Playlists"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    LOCAL_FILES("Local files")
}

enum class DownloadsSubView(val label: String) {
    PLAYLISTS("Playlists"),
    ALL_SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    CACHED_SONGS("Cached songs")
}

enum class LocalFilesSubView(val label: String) {
    PLAYLISTS("Playlists"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

enum class LibrarySortOrder(val label: String) {
    RECENTLY_ADDED("Recently added"),
    LAST_LISTENED("Last listened"),
    NAME("Name"),
    MOST_TRACKS("Most tracks")
}

data class LibraryUiState(
    val selectedTab: LibraryTab? = LibraryTab.PLAYLISTS,
    val selectedDownloadsSubView: DownloadsSubView? = DownloadsSubView.PLAYLISTS,
    val selectedLocalFilesSubView: LocalFilesSubView? = LocalFilesSubView.PLAYLISTS,
    val tabSortOrders: Map<String, Pair<LibrarySortOrder, Boolean>> = emptyMap(),
    val tabGridViews: Map<String, Boolean> = emptyMap(),
    val isLibrarySearchOpen: Boolean = false,
    val librarySearchQuery: String = "",
    val showHistoryScreen: Boolean = false,
    val historyEntries: List<com.amil.treblewave.data.repository.ListeningHistoryEntry> = emptyList(),
    val isLoadingHistory: Boolean = false,
    val isSyncing: Boolean = false,
    val syncMessage: String? = null,
    val detailStack: List<SearchDetailDestination> = emptyList(),
    val localAudioTracks: List<Track> = emptyList(),
    val isScanningLocalFiles: Boolean = false
) {
    val activeDetail: SearchDetailDestination?
        get() = detailStack.lastOrNull()

    val activeGridTabKey: String
        get() = selectedTab?.name ?: "ALL"

    val activeViewModeKey: String
        get() = when {
            selectedTab == LibraryTab.DOWNLOADS && selectedDownloadsSubView != null ->
                "DOWNLOADS_${selectedDownloadsSubView.name}"
            selectedTab == LibraryTab.LOCAL_FILES && selectedLocalFilesSubView != null ->
                "LOCAL_FILES_${selectedLocalFilesSubView.name}"
            else -> activeGridTabKey
        }

    val isGridView: Boolean
        get() = tabGridViews[activeViewModeKey] ?: tabGridViews[activeGridTabKey] ?: true

    val selectedSortOrder: LibrarySortOrder
        get() = tabSortOrders[activeGridTabKey]?.first ?: LibrarySortOrder.RECENTLY_ADDED

    val isSortAscending: Boolean
        get() = tabSortOrders[activeGridTabKey]?.second ?: false
}

class LibraryViewModel(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val authManager: AuthManager,
    private val playerConnection: PlayerConnection,
    private val artworkLoader: ArtworkLoader,
    private val appPreferences: AppPreferences
) : ViewModel() {

    private fun loadSavedSortForTab(tabKey: String): Pair<LibrarySortOrder, Boolean> {
        val savedName = appPreferences.getLibraryTabSortOrderName(tabKey)
        val (order, legacyAsc) = when {
            savedName.equals("NAME_ASC", ignoreCase = true) -> LibrarySortOrder.NAME to true
            savedName.equals("NAME_DESC", ignoreCase = true) -> LibrarySortOrder.NAME to false
            else -> (LibrarySortOrder.entries.firstOrNull { it.name == savedName }
                ?: LibrarySortOrder.RECENTLY_ADDED) to null
        }
        val defaultAsc = legacyAsc ?: (order == LibrarySortOrder.NAME)
        val asc = legacyAsc ?: appPreferences.isLibraryTabSortAscending(tabKey, defaultAsc)
        return order to asc
    }

    private val _uiState = MutableStateFlow(
        LibraryUiState(
            tabSortOrders = buildMap {
                put("ALL", loadSavedSortForTab("ALL"))
                LibraryTab.entries.forEach { tab ->
                    put(tab.name, loadSavedSortForTab(tab.name))
                }
            },
            tabGridViews = buildMap {
                put("ALL", appPreferences.isLibraryTabGridView("ALL", defaultGrid = true))
                LibraryTab.entries.forEach { tab ->
                    put(tab.name, appPreferences.isLibraryTabGridView(tab.name, defaultGrid = true))
                }
                val dlDefault = appPreferences.isLibraryTabGridView(LibraryTab.DOWNLOADS.name, defaultGrid = true)
                DownloadsSubView.entries.forEach { sub ->
                    val k = "DOWNLOADS_${sub.name}"
                    put(k, appPreferences.isLibraryTabGridView(k, defaultGrid = dlDefault))
                }
                val localDefault = appPreferences.isLibraryTabGridView(LibraryTab.LOCAL_FILES.name, defaultGrid = true)
                LocalFilesSubView.entries.forEach { sub ->
                    val k = "LOCAL_FILES_${sub.name}"
                    put(k, appPreferences.isLibraryTabGridView(k, defaultGrid = localDefault))
                }
            }
        )
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    val authState: StateFlow<AuthState> = authManager.authState
    val playerState = playerConnection.uiState
    val currentPlayingVideoId: StateFlow<String?> = playerConnection.currentPlayingVideoId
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
    val downloadedCollectionIds: StateFlow<Set<String>> = musicRepository.downloadedCollectionIds
    val pinnedPlaylistIds: StateFlow<List<String>> = appPreferences.pinnedPlaylistIds
    val pinnedDownloadPlaylistIds: StateFlow<List<String>> = appPreferences.pinnedDownloadPlaylistIds
    val libraryFilterOrder: StateFlow<List<String>> = appPreferences.settings
        .map { it.libraryFilterOrder }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), appPreferences.settings.value.libraryFilterOrder)
    val hiddenLibraryFilters: StateFlow<Set<String>> = appPreferences.settings
        .map { it.hiddenLibraryFilters }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), appPreferences.settings.value.hiddenLibraryFilters)

    private var hasAutoSyncedSession = false
    private var hasAutoSwitchedOffline = false
    private var detailJob: Job? = null
    private var historyJob: Job? = null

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
        // Pre-warm ALL Library playlist, album, artist, and song covers from persistent disk cache
        // at full card resolution (512px) so covers render immediately on frame 0 across restarts
        viewModelScope.launch {
            allPlaylists.collect { items ->
                if (items.isNotEmpty()) {
                    artworkLoader.warmFromDiskOrPrefetch(
                        items = items.map { ArtworkLoader.playlistCoverKey(it.playlistId) to it.thumbnailUrl },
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
                        items = artists.map { null to it.thumbnailUrl },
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
                        items = tracks.take(40).map { it.videoId to it.thumbnailUrl },
                        size = 512,
                        fetchMissingFromNetwork = true
                    )
                }
            }
        }
        viewModelScope.launch {
            downloadedTracks.collect { tracks ->
                if (tracks.isNotEmpty()) {
                    artworkLoader.warmFromDiskOrPrefetch(
                        items = tracks.take(60).map { it.videoId to it.thumbnailUrl },
                        size = 512,
                        fetchMissingFromNetwork = false
                    )
                }
            }
        }
    }

    fun selectTab(tab: LibraryTab?) {
        val nextTab = tab ?: return
        if (_uiState.value.selectedTab == nextTab && _uiState.value.detailStack.isEmpty()) return
        if (nextTab == LibraryTab.DOWNLOADS) {
            downloadRepository.refreshCacheSize()
        }
        detailJob?.cancel()
        _uiState.update {
            it.copy(
                selectedTab = nextTab,
                selectedDownloadsSubView = if (nextTab == LibraryTab.DOWNLOADS) {
                    it.selectedDownloadsSubView ?: DownloadsSubView.PLAYLISTS
                } else {
                    it.selectedDownloadsSubView
                },
                selectedLocalFilesSubView = if (nextTab == LibraryTab.LOCAL_FILES) {
                    it.selectedLocalFilesSubView ?: LocalFilesSubView.PLAYLISTS
                } else {
                    it.selectedLocalFilesSubView
                },
                detailStack = emptyList()
            )
        }
    }

    fun ensureDownloadsSelectedWhenOffline(isOnline: Boolean) {
        if (isOnline) {
            hasAutoSwitchedOffline = false
            return
        }
        if (!hasAutoSwitchedOffline &&
            _uiState.value.selectedTab != LibraryTab.DOWNLOADS &&
            _uiState.value.selectedTab != LibraryTab.LOCAL_FILES
        ) {
            hasAutoSwitchedOffline = true
            downloadRepository.refreshCacheSize()
            _uiState.update {
                it.copy(
                    selectedTab = LibraryTab.DOWNLOADS,
                    selectedDownloadsSubView = it.selectedDownloadsSubView ?: DownloadsSubView.PLAYLISTS
                )
            }
        }
    }

    fun toggleViewMode() {
        _uiState.update { state ->
            val viewKey = state.activeViewModeKey
            val nextGrid = !state.isGridView
            appPreferences.setLibraryTabGridView(viewKey, nextGrid)
            state.copy(tabGridViews = state.tabGridViews + (viewKey to nextGrid))
        }
    }

    fun openLibrarySearch() {
        _uiState.update { it.copy(isLibrarySearchOpen = true) }
    }

    fun closeLibrarySearch() {
        _uiState.update { it.copy(isLibrarySearchOpen = false, librarySearchQuery = "") }
    }

    fun updateLibrarySearchQuery(query: String) {
        _uiState.update { it.copy(librarySearchQuery = query) }
    }

    fun openHistory() {
        _uiState.update { it.copy(showHistoryScreen = true) }
        refreshHistory()
    }

    fun closeHistory() {
        _uiState.update { it.copy(showHistoryScreen = false) }
    }

    fun refreshHistory() {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true) }
            val loaded = runCatching { musicRepository.fetchListeningHistory() }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    historyEntries = loaded,
                    isLoadingHistory = false
                )
            }
        }
    }

    fun selectSortOrder(order: LibrarySortOrder) {
        val defaultAscending = when (order) {
            LibrarySortOrder.NAME -> true
            LibrarySortOrder.RECENTLY_ADDED,
            LibrarySortOrder.LAST_LISTENED,
            LibrarySortOrder.MOST_TRACKS -> false
        }
        _uiState.update { state ->
            val tabKey = state.activeGridTabKey
            appPreferences.setLibraryTabSort(tabKey, order.name, defaultAscending)
            state.copy(tabSortOrders = state.tabSortOrders + (tabKey to (order to defaultAscending)))
        }
    }

    fun toggleSortDirection() {
        _uiState.update { state ->
            val tabKey = state.activeGridTabKey
            val nextOrder = state.selectedSortOrder
            val nextAsc = !state.isSortAscending
            appPreferences.setLibraryTabSort(tabKey, nextOrder.name, nextAsc)
            state.copy(tabSortOrders = state.tabSortOrders + (tabKey to (nextOrder to nextAsc)))
        }
    }

    val localAudioSettingsKey: StateFlow<Pair<Boolean, List<String>>> = appPreferences.settings
        .let { settingsFlow ->
            val initial = settingsFlow.value.let { it.hideShortLocalAudio to it.localAudioDirectories }
            kotlinx.coroutines.flow.MutableStateFlow(initial).also { out ->
                viewModelScope.launch {
                    settingsFlow.collect { s ->
                        out.value = s.hideShortLocalAudio to s.localAudioDirectories
                    }
                }
            }
        }

    fun scanLocalAudioFiles(context: Context) {
        if (_uiState.value.isScanningLocalFiles) return
        val settings = appPreferences.settings.value
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningLocalFiles = true) }
            val scanned = LocalAudioScanner.scanDeviceAudioTracks(
                context = context,
                includeShortTracks = !settings.hideShortLocalAudio,
                includedDirectories = settings.localAudioDirectories
            )
            _uiState.update {
                it.copy(
                    localAudioTracks = scanned,
                    isScanningLocalFiles = false
                )
            }
        }
    }

    fun selectDownloadsSubView(subView: DownloadsSubView?) {
        val next = subView ?: return
        if (_uiState.value.selectedDownloadsSubView == next) return
        if (next == DownloadsSubView.CACHED_SONGS) {
            downloadRepository.refreshCacheSize()
        }
        _uiState.update { it.copy(selectedDownloadsSubView = next) }
    }

    fun selectLocalFilesSubView(subView: LocalFilesSubView?) {
        val next = subView ?: return
        if (_uiState.value.selectedLocalFilesSubView == next) return
        _uiState.update { it.copy(selectedLocalFilesSubView = next) }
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
                            syncMessage = "${summary.likedSongsCount} liked • " +
                                "${summary.playlistsCount} playlists • " +
                                "${summary.albumsCount} albums • " +
                                "${summary.artistsCount} artists"
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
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
                    if (error is CancellationException) throw error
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

    fun openVirtualDownloadPlaylist(playlist: Playlist, offlineTracks: List<Track>) {
        detailJob?.cancel()
        val isPl = !playlist.isAlbum ||
            playlist.playlistId.startsWith("VL") ||
            playlist.playlistId.startsWith("PL") ||
            playlist.playlistId.startsWith("RDCLAK5uy_") ||
            MusicRepository.isOfflineLocalPlaylistId(playlist.playlistId)
        val page = AlbumPage(
            albumId = playlist.playlistId,
            title = playlist.title,
            artistName = playlist.cleanArtistSubtitle,
            yearOrSubtitle = playlist.subtitle,
            thumbnailUrl = playlist.highResThumbnailUrl ?: offlineTracks.firstOrNull()?.highResThumbnailUrl,
            isExplicit = !isPl && (playlist.isExplicit || offlineTracks.any { it.isExplicit }),
            isPlaylist = isPl,
            tracks = offlineTracks
        )
        val destination = SearchDetailDestination.Album(
            albumItem = playlist,
            page = page,
            isLoading = false,
            errorMessage = null
        )
        _uiState.update { state ->
            state.copy(detailStack = state.detailStack + destination)
        }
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
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    updateTopDetail { current ->
                        if (current is SearchDetailDestination.Artist &&
                            current.artistItem.artistId == artist.artistId
                        ) {
                            current.copy(
                                page = null,
                                isLoading = false,
                                errorMessage = err.localizedMessage ?: "Failed to load artist"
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

    private fun updateTopDetail(transform: (SearchDetailDestination) -> SearchDetailDestination) {
        _uiState.update { state ->
            if (state.detailStack.isEmpty()) state
            else {
                val updated = state.detailStack.dropLast(1) + transform(state.detailStack.last())
                state.copy(detailStack = updated)
            }
        }
    }

    fun createPlaylist(
        title: String,
        description: String = "",
        privacyStatus: String = "PRIVATE",
        localFilesOnly: Boolean = false,
        onCreated: ((Playlist) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = musicRepository.createPlaylist(
                title = title,
                description = description,
                privacyStatus = privacyStatus,
                localFilesOnly = localFilesOnly
            )
            result.onSuccess { created ->
                onCreated?.invoke(created)
            }
        }
    }

    fun renamePlaylist(playlist: Playlist, newTitle: String) {
        val trimmed = newTitle.trim()
        viewModelScope.launch {
            val result = musicRepository.renamePlaylist(playlist, trimmed)
            result.onSuccess {
                _uiState.update { state ->
                    val updatedStack = state.detailStack.map { dest ->
                        if (dest is SearchDetailDestination.Album &&
                            dest.albumItem.playlistId == playlist.playlistId
                        ) {
                            dest.copy(
                                albumItem = dest.albumItem.copy(title = trimmed),
                                page = dest.page?.copy(title = trimmed)
                            )
                        } else {
                            dest
                        }
                    }
                    state.copy(detailStack = updatedStack)
                }
            }
        }
    }

    fun editPlaylistDetails(
        playlist: Playlist,
        newTitle: String,
        newDescription: String?,
        customCoverUri: Uri?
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
                _uiState.update { state ->
                    val updatedStack = state.detailStack.map { dest ->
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
                    state.copy(detailStack = updatedStack)
                }
            }
        }
    }

    fun togglePinPlaylist(playlistId: String, inDownloads: Boolean): Boolean? {
        return appPreferences.togglePinPlaylist(playlistId, inDownloads)
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            val result = musicRepository.deletePlaylist(playlist)
            result.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        detailStack = state.detailStack.filterNot { dest ->
                            dest is SearchDetailDestination.Album &&
                                dest.albumItem.playlistId == playlist.playlistId
                        }
                    )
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

    suspend fun searchSongsToAdd(query: String): List<Track> {
        val trimmed = query.trim()
        val activePlaylistId = (_uiState.value.activeDetail as? SearchDetailDestination.Album)
            ?.albumItem?.playlistId
        if (activePlaylistId?.startsWith(MusicRepository.LOCAL_FILES_PLAYLIST_PREFIX) == true) {
            val local = _uiState.value.localAudioTracks
            if (trimmed.isEmpty()) return local
            return local.filter { track ->
                track.title.contains(trimmed, ignoreCase = true) ||
                    track.artist.contains(trimmed, ignoreCase = true) ||
                    (track.album?.contains(trimmed, ignoreCase = true) == true)
            }
        }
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
                        dest.copy(
                            page = page.copy(tracks = page.tracks + track)
                        )
                    }
                } else {
                    dest
                }
            }
        }
    }

    fun toggleSaveAlbum(album: Playlist, albumPage: AlbumPage? = null) {
        viewModelScope.launch {
            musicRepository.toggleSaveAlbum(album, albumPage)
        }
    }

    fun toggleSubscribeArtist(artist: ArtistItem) {
        viewModelScope.launch {
            musicRepository.toggleArtistSubscription(artist)
        }
    }

    fun playTrack(track: Track, queue: List<Track>, preserveShuffle: Boolean = true) {
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.recordPlaylistListened(it.albumItem.playlistId)
        }
        playerConnection.playTrack(track = track, queue = queue, preserveShuffle = preserveShuffle)
    }

    fun playAllTracks(tracks: List<Track>) {
        val first = tracks.firstOrNull() ?: return
        playTrack(track = first, queue = tracks, preserveShuffle = false)
    }

    fun shuffleTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.let {
            musicRepository.recordPlaylistListened(it.albumItem.playlistId)
        }
        playerConnection.playShuffled(tracks)
    }

    fun startRadio(track: Track) {
        playerConnection.startRadio(track)
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            val newLiked = musicRepository.toggleLike(track)
            playerConnection.updateTrackLikedState(track.videoId, newLiked)
            _uiState.update { state ->
                val updatedStack = state.detailStack.map { dest ->
                    when (dest) {
                        is SearchDetailDestination.Album -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(
                                page = page.copy(
                                    tracks = page.tracks.map { item ->
                                        if (item.videoId == track.videoId) item.copy(isLiked = newLiked) else item
                                    }
                                )
                            )
                        }
                        is SearchDetailDestination.Artist -> {
                            val page = dest.page ?: return@map dest
                            dest.copy(
                                page = page.copy(
                                    topSongs = page.topSongs.map { item ->
                                        if (item.videoId == track.videoId) item.copy(isLiked = newLiked) else item
                                    }
                                )
                            )
                        }
                        is SearchDetailDestination.Discography -> dest
                    }
                }
                state.copy(detailStack = updatedStack)
            }
        }
    }

    fun clearDetailStack() {
        detailJob?.cancel()
        _uiState.update { state ->
            if (state.detailStack.isEmpty() && !state.showHistoryScreen) state
            else state.copy(detailStack = emptyList(), showHistoryScreen = false)
        }
    }

    fun toggleDownload(track: Track) {
        downloadRepository.toggleDownload(track)
    }

    fun downloadAll(tracks: List<Track>) {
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

    fun deleteDownloadedCollection(tracks: List<Track>, collectionId: String? = null) {
        val targetId = collectionId
            ?: (_uiState.value.activeDetail as? SearchDetailDestination.Album)?.albumItem?.playlistId
        if (!targetId.isNullOrBlank()) {
            musicRepository.unmarkCollectionDownloaded(targetId)
        }
        downloadRepository.deleteDownloadsForTracks(tracks)
    }

    companion object {
        fun provideFactory(
            musicRepository: MusicRepository,
            downloadRepository: DownloadRepository,
            authManager: AuthManager,
            playerConnection: PlayerConnection,
            artworkLoader: ArtworkLoader,
            appPreferences: AppPreferences
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    authManager = authManager,
                    playerConnection = playerConnection,
                    artworkLoader = artworkLoader,
                    appPreferences = appPreferences
                ) as T
            }
        }
    }
}
