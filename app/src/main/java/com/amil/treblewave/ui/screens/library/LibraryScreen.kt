package com.amil.treblewave.ui.screens.library

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.amil.treblewave.ui.components.TreblePullToRefreshIndicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.FullDiscographyView
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.components.opaqueDialogTextFieldColors
import com.amil.treblewave.ui.components.pressableLongClickable
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import com.amil.treblewave.ui.theme.BoundsHolder
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.RegisterLiquidGlassModalBlur
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.horizontalEdgeFade
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.standardTopCornerCircle
import kotlinx.coroutines.delay

private sealed class LibraryDestination {
    data object Main : LibraryDestination()
    data object History : LibraryDestination()
    data class Detail(val detail: SearchDetailDestination) : LibraryDestination()
}

private sealed class LibraryEntry {
    abstract val stableKey: String
    abstract val sortTitle: String

    data class PlaylistEntry(
        val playlist: Playlist,
        val downloadedTracksInCollection: List<Track>,
        val downloadPercent: Int,
        val isDownloading: Boolean,
        val isOfflineReady: Boolean,
        val offlineCount: Int,
        val trackCountForSort: Int,
        val lastListenedMs: Long
    ) : LibraryEntry() {
        override val stableKey: String = "pl_${playlist.playlistId}"
        override val sortTitle: String = playlist.title
    }

    data class AlbumEntry(
        val album: Playlist,
        val downloadedTracksInCollection: List<Track>,
        val downloadPercent: Int,
        val isDownloading: Boolean,
        val isOfflineReady: Boolean,
        val offlineCount: Int,
        val trackCountForSort: Int,
        val lastListenedMs: Long
    ) : LibraryEntry() {
        override val stableKey: String = "alb_${album.playlistId}"
        override val sortTitle: String = album.title
    }

    data class ArtistEntry(
        val artist: ArtistItem
    ) : LibraryEntry() {
        override val stableKey: String = "art_${artist.artistId}"
        override val sortTitle: String = artist.name
    }

    data class SongEntry(
        val track: Track,
        val queue: List<Track>,
        val isCached: Boolean = false
    ) : LibraryEntry() {
        override val stableKey: String = "song_${track.videoId}_${if (isCached) "c" else "l"}"
        override val sortTitle: String = track.title
    }

    data class DownloadedCollectionEntry(
        val collection: Playlist,
        val offlineTracks: List<Track>,
        val isAlbum: Boolean,
        val lastListenedMs: Long = 0L
    ) : LibraryEntry() {
        override val stableKey: String = "dl_col_${collection.playlistId}"
        override val sortTitle: String = collection.title
    }

    data class DownloadedArtistEntry(
        val artistName: String,
        val artistId: String?,
        val thumbnailUrl: String?,
        val offlineTracks: List<Track>
    ) : LibraryEntry() {
        override val stableKey: String = "dl_art_${artistName.lowercase()}"
        override val sortTitle: String = artistName
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onNavigateToAccount: () -> Unit,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val currentPlayingVideoId by viewModel.currentPlayingVideoId.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val cachedTracks by viewModel.cachedTracks.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val playlistTrackCrossRefs by viewModel.playlistTrackCrossRefs.collectAsStateWithLifecycle()
    val playlistLastListened by viewModel.playlistLastListened.collectAsStateWithLifecycle()
    val recentVideoIds by viewModel.recentVideoIds.collectAsStateWithLifecycle()
    val downloadedCollectionIds by viewModel.downloadedCollectionIds.collectAsStateWithLifecycle()
    val pinnedPlaylistIds by viewModel.pinnedPlaylistIds.collectAsStateWithLifecycle()
    val pinnedDownloadPlaylistIds by viewModel.pinnedDownloadPlaylistIds.collectAsStateWithLifecycle()
    val libraryFilterOrder by viewModel.libraryFilterOrder.collectAsStateWithLifecycle()
    val hiddenLibraryFilters by viewModel.hiddenLibraryFilters.collectAsStateWithLifecycle()
    val localAudioSettingsKey by viewModel.localAudioSettingsKey.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.selectedTab, localAudioSettingsKey) {
        if (uiState.selectedTab == LibraryTab.LOCAL_FILES) {
            val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                viewModel.scanLocalAudioFiles(context)
            }
        }
    }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    // Single unified scroll state for LibraryMainContent so switching between Downloads, Playlists,
    // Songs, Albums, Artists, Local files, or Grid/List never swaps containers or shifts the header.
    val libraryGridState = rememberLazyGridState()
    val historyListState = rememberLazyListState()

    // Stack-based scroll reset: fresh entry into History starts at top (no exit-fade jump),
    // while going deeper (History -> Artist -> Back) preserves scroll because showHistoryScreen stays true.
    var prevShowHistory by remember { mutableStateOf(uiState.showHistoryScreen) }
    LaunchedEffect(uiState.showHistoryScreen) {
        if (uiState.showHistoryScreen && !prevShowHistory) {
            historyListState.scrollToItem(0)
        }
        prevShowHistory = uiState.showHistoryScreen
    }

    // Monitor network connectivity and automatically select Downloads when offline
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        fun checkOnline(): Boolean {
            val net = cm?.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        viewModel.ensureDownloadsSelectedWhenOffline(checkOnline())

        if (cm == null) {
            onDispose { }
        } else {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) {
                    if (!checkOnline()) {
                        viewModel.ensureDownloadsSelectedWhenOffline(false)
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            runCatching { cm.registerNetworkCallback(request, callback) }
            onDispose {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    var lastHandledRetap by remember { mutableIntStateOf(retapTrigger) }
    LaunchedEffect(retapTrigger) {
        if (retapTrigger > lastHandledRetap) {
            lastHandledRetap = retapTrigger
            libraryGridState.animateScrollToItem(0)
        }
    }

    if (showCreatePlaylistDialog) {
        val creatingInLocalFiles = uiState.selectedTab == LibraryTab.LOCAL_FILES
        CreatePlaylistDialog(
            isLocalFilesPlaylist = creatingInLocalFiles,
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { title, description, privacyStatus ->
                showCreatePlaylistDialog = false
                viewModel.createPlaylist(
                    title = title,
                    description = description,
                    privacyStatus = privacyStatus,
                    localFilesOnly = creatingInLocalFiles
                )
            }
        )
    }

    val destination: LibraryDestination = when {
        uiState.activeDetail != null -> LibraryDestination.Detail(uiState.activeDetail!!)
        uiState.showHistoryScreen -> LibraryDestination.History
        else -> LibraryDestination.Main
    }

    AnimatedContent(
        targetState = destination,
        contentKey = { dest ->
            when (dest) {
                is LibraryDestination.Detail -> when (val d = dest.detail) {
                    is SearchDetailDestination.Album -> "lib_album_${d.albumItem.playlistId}"
                    is SearchDetailDestination.Artist -> "lib_artist_${d.artistItem.artistId}"
                    is SearchDetailDestination.Discography ->
                        "lib_disco_${d.artistName}_${d.request.title}_${d.request.browseId}"
                }
                LibraryDestination.History -> "lib_history"
                LibraryDestination.Main -> "lib_main"
            }
        },
        transitionSpec = {
            if (reducedMotion) {
                androidx.compose.animation.ContentTransform(
                    targetContentEnter = fadeIn(tween(0)),
                    initialContentExit = fadeOut(tween(0))
                )
            } else {
                val targetIsDisco = (targetState as? LibraryDestination.Detail)?.detail is SearchDetailDestination.Discography
                val initialIsDisco = (initialState as? LibraryDestination.Detail)?.detail is SearchDetailDestination.Discography
                val isPushing = (targetState !is LibraryDestination.Main && initialState is LibraryDestination.Main) ||
                    (targetIsDisco && !initialIsDisco)
                if (isPushing) {
                    androidx.compose.animation.ContentTransform(
                        targetContentEnter = fadeIn(tween(TrebleMotion.DETAIL_FADE_MS)) + scaleIn(
                            initialScale = 0.97f,
                            animationSpec = TrebleMotion.spatialDefault(false)
                        ),
                        initialContentExit = androidx.compose.animation.ExitTransition.None,
                        targetContentZIndex = 1f
                    )
                } else {
                    androidx.compose.animation.ContentTransform(
                        targetContentEnter = androidx.compose.animation.EnterTransition.None,
                        initialContentExit = fadeOut(tween(TrebleMotion.DETAIL_FADE_MS - 20)) + scaleOut(
                            targetScale = 0.97f,
                            animationSpec = TrebleMotion.spatialFast(false)
                        ),
                        targetContentZIndex = 0f
                    )
                }
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "library_destination_transition"
    ) { activeDest ->
        val animatedVisibilityScope = this
        when (activeDest) {
            is LibraryDestination.History -> {
                HistoryScreen(
                    entries = uiState.historyEntries,
                    isLoading = uiState.isLoadingHistory,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    onBack = viewModel::closeHistory,
                    onRefresh = viewModel::refreshHistory,
                    onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                    onToggleLike = viewModel::toggleLike,
                    onToggleDownload = viewModel::toggleDownload,
                    historyListState = historyListState,
                    modifier = Modifier.fillMaxSize()
                )
            }

            is LibraryDestination.Detail -> {
                when (val activeDetail = activeDest.detail) {
                    is SearchDetailDestination.Album -> {
                        val selectedPlaylist = activeDetail.albumItem
                        val isPlaylist = activeDetail.page?.isPlaylist ?: (
                            !selectedPlaylist.isAlbum ||
                                selectedPlaylist.playlistId.startsWith("VL") ||
                                selectedPlaylist.playlistId.startsWith("PL") ||
                                selectedPlaylist.playlistId.startsWith("RDCLAK5uy_") ||
                                selectedPlaylist.playlistId.startsWith("LOCAL_PL_")
                            )

                        val isSavedAlbum = allPlaylists.any {
                            it.playlistId == selectedPlaylist.playlistId ||
                                it.playlistId == "VL${selectedPlaylist.playlistId}" ||
                                "VL${it.playlistId}" == selectedPlaylist.playlistId
                        }

                        val currentAlbumItem = activeDetail.page?.let { page ->
                            selectedPlaylist.copy(
                                title = page.title,
                                subtitle = page.yearOrSubtitle?.takeIf { it.isNotBlank() } ?: page.artistName,
                                thumbnailUrl = page.thumbnailUrl ?: selectedPlaylist.thumbnailUrl,
                                trackCount = page.tracks.size.takeIf { it > 0 } ?: selectedPlaylist.trackCount,
                                isAlbum = !page.isPlaylist,
                                isExplicit = false
                            )
                        } ?: selectedPlaylist

                        val rawPid = selectedPlaylist.playlistId
                        val isLocalFilesPlaylist = rawPid.startsWith(
                            com.amil.treblewave.data.repository.MusicRepository.LOCAL_FILES_PLAYLIST_PREFIX
                        )
                        val isEditableUserPlaylist = isPlaylist &&
                            !rawPid.startsWith("RDCLAK5uy_") &&
                            !rawPid.startsWith("RDTMAK5uy_") &&
                            !rawPid.startsWith("RDEM") &&
                            !rawPid.startsWith("OLAK5uy_") &&
                            !rawPid.startsWith("DL_ARTIST_") &&
                            !rawPid.startsWith("DL_ALBUM_") &&
                            !rawPid.startsWith("LOCAL_ALBUM_") &&
                            !rawPid.startsWith("LOCAL_ARTIST_") &&
                            rawPid != "LM" &&
                            rawPid != "VLLM"
                        val ownerDisplayName = if (isLocalFilesPlaylist) {
                            strings.tabLocalFiles
                        } else {
                            (authState as? AuthState.SignedIn)
                                ?.accountName
                                ?.substringBefore(" (")
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }
                        }

                        AlbumDetailPage(
                            albumPage = activeDetail.page,
                            isLoading = activeDetail.isLoading,
                            errorMessage = activeDetail.errorMessage,
                            currentPlayingVideoId = currentPlayingVideoId,
                            downloadProgressMap = downloadProgressMap,
                            onBack = viewModel::navigateBackFromDetail,
                            onRetry = viewModel::retryActiveAlbum,
                            onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                            onPlayAll = viewModel::playAllTracks,
                            onShuffleAll = viewModel::shuffleTracks,
                            onDownloadAll = viewModel::downloadAll,
                            onDeleteDownloadedCollection = { tracks ->
                                viewModel.deleteDownloadedCollection(tracks, selectedPlaylist.playlistId)
                            },
                            onToggleLike = viewModel::toggleLike,
                            onToggleDownload = viewModel::toggleDownload,
                            onArtistClick = viewModel::openArtist,
                            onAlbumClick = viewModel::openPlaylist,
                            isSaved = isSavedAlbum,
                            onToggleSaveAlbum = if (!isPlaylist && !rawPid.startsWith("DL_") && !rawPid.startsWith("LOCAL_")) {
                                { viewModel.toggleSaveAlbum(currentAlbumItem, activeDetail.page) }
                            } else {
                                null
                            },
                            onRenamePlaylist = if (isEditableUserPlaylist) {
                                { newTitle -> viewModel.renamePlaylist(selectedPlaylist, newTitle) }
                            } else {
                                null
                            },
                            onEditPlaylist = if (isEditableUserPlaylist) {
                                { newTitle, newDesc, customCoverUri ->
                                    viewModel.editPlaylistDetails(
                                        playlist = selectedPlaylist,
                                        newTitle = newTitle,
                                        newDescription = newDesc,
                                        customCoverUri = customCoverUri
                                    )
                                }
                            } else {
                                null
                            },
                            onDeletePlaylist = if (isEditableUserPlaylist) {
                                { viewModel.deletePlaylist(selectedPlaylist) }
                            } else {
                                null
                            },
                            onRemoveTrackFromPlaylist = if (isEditableUserPlaylist) {
                                { track -> viewModel.removeTrackFromSelectedPlaylist(track) }
                            } else {
                                null
                            },
                            ownerDisplayName = if (isEditableUserPlaylist) ownerDisplayName else null,
                            hideSuggestions = uiState.selectedTab == LibraryTab.DOWNLOADS,
                            onAddTrackToPlaylist = if (isEditableUserPlaylist) {
                                { track -> viewModel.addTrackToSelectedPlaylist(track) }
                            } else {
                                null
                            },
                            onSearchSongsToAdd = if (isEditableUserPlaylist) {
                                { query -> viewModel.searchSongsToAdd(query) }
                            } else {
                                null
                            },
                            suggestedSongsToAdd = when {
                                isLocalFilesPlaylist -> uiState.localAudioTracks
                                isEditableUserPlaylist -> likedTracks
                                else -> emptyList()
                            },
                            sharedArtworkKey = "artwork_${selectedPlaylist.playlistId}",
                            animatedVisibilityScope = animatedVisibilityScope,
                            initialScrollIndex = activeDetail.savedScrollIndex,
                            initialScrollOffset = activeDetail.savedScrollOffset,
                            onScrollPositionChanged = { idx, off ->
                                viewModel.updateAlbumScroll(selectedPlaylist.playlistId, idx, off)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    is SearchDetailDestination.Artist -> {
                        val selectedArtist = activeDetail.artistItem
                        val isSubscribed = subscribedArtists.any { it.artistId == selectedArtist.artistId }
                        val currentArtistItem = activeDetail.page?.let { page ->
                            selectedArtist.copy(
                                name = page.name,
                                subtitle = page.subscriberCountText ?: selectedArtist.subtitle,
                                thumbnailUrl = page.bannerUrl ?: selectedArtist.thumbnailUrl
                            )
                        } ?: selectedArtist

                        ArtistDetailPage(
                            artistPage = activeDetail.page,
                            isLoading = activeDetail.isLoading,
                            errorMessage = activeDetail.errorMessage,
                            currentPlayingVideoId = currentPlayingVideoId,
                            downloadProgressMap = downloadProgressMap,
                            onBack = viewModel::navigateBackFromDetail,
                            onRetry = viewModel::retryActiveArtist,
                            onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                            onPlayTopSongs = viewModel::playAllTracks,
                            onShuffleTopSongs = viewModel::shuffleTracks,
                            onToggleLike = viewModel::toggleLike,
                            onToggleDownload = viewModel::toggleDownload,
                            onAlbumClick = viewModel::openPlaylist,
                            onArtistClick = viewModel::openArtist,
                            onOpenFullDiscography = { request ->
                                viewModel.openDiscography(
                                    artistName = currentArtistItem.name,
                                    request = request
                                )
                            },
                            onStartArtistRadio = viewModel::startRadio,
                            isSubscribed = isSubscribed,
                            onToggleSubscribe = { viewModel.toggleSubscribeArtist(currentArtistItem) },
                            sharedArtworkKey = "artwork_${selectedArtist.artistId}",
                            animatedVisibilityScope = animatedVisibilityScope,
                            initialScrollIndex = activeDetail.savedScrollIndex,
                            initialScrollOffset = activeDetail.savedScrollOffset,
                            onScrollPositionChanged = { idx, off ->
                                viewModel.updateArtistScroll(selectedArtist.artistId, idx, off)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    is SearchDetailDestination.Discography -> {
                        FullDiscographyView(
                            artistName = activeDetail.artistName,
                            request = activeDetail.request,
                            onClose = viewModel::navigateBackFromDetail,
                            onAlbumClick = viewModel::openPlaylist,
                            initialScrollIndex = activeDetail.savedScrollIndex,
                            initialScrollOffset = activeDetail.savedScrollOffset,
                            onScrollPositionChanged = { idx, off ->
                                viewModel.updateDiscographyScroll(
                                    artistName = activeDetail.artistName,
                                    requestTitle = activeDetail.request.title,
                                    browseId = activeDetail.request.browseId,
                                    index = idx,
                                    offset = off
                                )
                            },
                            onItemsLoaded = { loadedItems ->
                                viewModel.updateDiscographyItems(
                                    artistName = activeDetail.artistName,
                                    requestTitle = activeDetail.request.title,
                                    browseId = activeDetail.request.browseId,
                                    items = loadedItems
                                )
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            LibraryDestination.Main -> {
                LibraryMainContent(
                    uiState = uiState,
                    authState = authState,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    likedTracks = likedTracks,
                    downloadedTracks = downloadedTracks,
                    cachedTracks = cachedTracks,
                    allPlaylists = allPlaylists,
                    subscribedArtists = subscribedArtists,
                    playlistTrackCrossRefs = playlistTrackCrossRefs,
                    playlistLastListened = playlistLastListened,
                    recentVideoIds = recentVideoIds,
                    downloadedCollectionIds = downloadedCollectionIds,
                    pinnedPlaylistIds = pinnedPlaylistIds,
                    pinnedDownloadPlaylistIds = pinnedDownloadPlaylistIds,
                    libraryFilterOrder = libraryFilterOrder,
                    hiddenLibraryFilters = hiddenLibraryFilters,
                    gridState = libraryGridState,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onNavigateToAccount = onNavigateToAccount,
                    onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                    onOpenHistoryClick = viewModel::openHistory,
                    onOpenSearchClick = viewModel::openLibrarySearch,
                    onCloseSearchClick = {
                        viewModel.closeLibrarySearch()
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    },
                    onSearchQueryChange = viewModel::updateLibrarySearchQuery,
                    onSelectTab = viewModel::selectTab,
                    onSelectDownloadsSubView = viewModel::selectDownloadsSubView,
                    onSelectLocalFilesSubView = viewModel::selectLocalFilesSubView,
                    onSelectSortOrder = viewModel::selectSortOrder,
                    onToggleSortDirection = viewModel::toggleSortDirection,
                    onToggleViewMode = viewModel::toggleViewMode,
                    onSyncLibrary = viewModel::syncLibrary,
                    onScanLocalFiles = { viewModel.scanLocalAudioFiles(context) },
                    onOpenPlaylist = viewModel::openPlaylist,
                    onOpenVirtualDownloadCollection = viewModel::openVirtualDownloadPlaylist,
                    onOpenArtist = viewModel::openArtist,
                    onPlayTrack = viewModel::playTrack,
                    onShuffleTracks = viewModel::shuffleTracks,
                    onToggleLike = viewModel::toggleLike,
                    onToggleDownload = viewModel::toggleDownload
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryMainContent(
    uiState: LibraryUiState,
    authState: AuthState,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    likedTracks: List<Track>,
    downloadedTracks: List<Track>,
    cachedTracks: List<Track>,
    allPlaylists: List<Playlist>,
    subscribedArtists: List<ArtistItem>,
    playlistTrackCrossRefs: List<PlaylistTrackCrossRef>,
    playlistLastListened: Map<String, Long>,
    recentVideoIds: List<String>,
    downloadedCollectionIds: Set<String>,
    pinnedPlaylistIds: List<String>,
    pinnedDownloadPlaylistIds: List<String>,
    libraryFilterOrder: List<String>,
    hiddenLibraryFilters: Set<String>,
    gridState: LazyGridState,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onNavigateToAccount: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onOpenHistoryClick: () -> Unit,
    onOpenSearchClick: () -> Unit,
    onCloseSearchClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectTab: (LibraryTab?) -> Unit,
    onSelectDownloadsSubView: (DownloadsSubView?) -> Unit,
    onSelectLocalFilesSubView: (LocalFilesSubView?) -> Unit,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
    onToggleSortDirection: () -> Unit,
    onToggleViewMode: () -> Unit,
    onSyncLibrary: () -> Unit,
    onScanLocalFiles: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenVirtualDownloadCollection: (Playlist, List<Track>) -> Unit,
    onOpenArtist: (ArtistItem) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleTracks: (List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    var showSortMenu by remember { mutableStateOf(false) }
    val mainTabsScrollState = rememberScrollState()
    val downloadsSubScrollState = rememberScrollState()
    val localFilesSubScrollState = rememberScrollState()

    val localAudioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
    var hasLocalAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, localAudioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasTriggeredInitialLocalScan by remember { mutableStateOf(false) }
    val localAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocalAudioPermission = granted
        if (granted) {
            hasTriggeredInitialLocalScan = true
            onScanLocalFiles()
        }
    }
    LaunchedEffect(uiState.selectedTab, hasLocalAudioPermission) {
        if (uiState.selectedTab == LibraryTab.LOCAL_FILES &&
            hasLocalAudioPermission &&
            !hasTriggeredInitialLocalScan &&
            uiState.localAudioTracks.isEmpty() &&
            !uiState.isScanningLocalFiles
        ) {
            hasTriggeredInitialLocalScan = true
            onScanLocalFiles()
        }
    }

    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    BackHandler(enabled = uiState.isLibrarySearchOpen && !isNowPlayingExpanded) {
        onCloseSearchClick()
    }

    LaunchedEffect(uiState.isLibrarySearchOpen) {
        if (uiState.isLibrarySearchOpen) {
            delay(50L)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    // Separate regular playlists vs dedicated Local Files playlists vs saved albums
    val localFilesPlaylistPrefix = com.amil.treblewave.data.repository.MusicRepository.LOCAL_FILES_PLAYLIST_PREFIX
    val rawPlaylists = remember(allPlaylists) {
        allPlaylists.filter {
            !it.playlistId.startsWith(localFilesPlaylistPrefix) &&
                (!it.isAlbum ||
                    it.playlistId.startsWith("VL") ||
                    it.playlistId.startsWith("PL") ||
                    it.playlistId.startsWith("RDCLAK5uy_") ||
                    it.playlistId.startsWith("LOCAL_PL_")) &&
                !it.playlistId.startsWith("MPREb_") &&
                !it.playlistId.startsWith("OLAK5uy_")
        }
    }
    val rawLocalFilesPlaylists = remember(allPlaylists) {
        allPlaylists.filter { it.playlistId.startsWith(localFilesPlaylistPrefix) }
    }
    val rawAlbums = remember(allPlaylists) {
        allPlaylists.filter {
            it.isAlbum &&
                !it.playlistId.startsWith("VL") &&
                !it.playlistId.startsWith("PL") &&
                !it.playlistId.startsWith("RDCLAK5uy_") &&
                !it.playlistId.startsWith("LOCAL_PL_") &&
                !it.playlistId.startsWith(localFilesPlaylistPrefix)
        }
    }

    val downloadedById = remember(downloadedTracks) { downloadedTracks.associateBy { it.videoId } }
    val refsByCanonicalId = remember(playlistTrackCrossRefs) {
        playlistTrackCrossRefs.groupBy { it.playlistId.removePrefix("VL") }
    }
    val recentRankMap = remember(recentVideoIds) {
        recentVideoIds.mapIndexed { idx, vid -> vid to idx }.toMap()
    }

    val query = uiState.librarySearchQuery.trim()
    val sortOrder = uiState.selectedSortOrder

    fun matchesTrackQuery(t: Track): Boolean {
        if (query.isEmpty()) return true
        return t.title.contains(query, ignoreCase = true) ||
            t.artist.contains(query, ignoreCase = true) ||
            (t.album?.contains(query, ignoreCase = true) == true)
    }

    fun matchesPlaylistQuery(p: Playlist): Boolean {
        if (query.isEmpty()) return true
        return p.title.contains(query, ignoreCase = true) ||
            (p.subtitle?.contains(query, ignoreCase = true) == true)
    }

    fun matchesArtistQuery(a: ArtistItem): Boolean {
        if (query.isEmpty()) return true
        return a.name.contains(query, ignoreCase = true)
    }

    // Build Playlist & Album enriched entries
    val playlistEntries = remember(rawPlaylists, refsByCanonicalId, downloadedById, downloadProgressMap, playlistLastListened, query) {
        rawPlaylists.filter(::matchesPlaylistQuery).map { pl ->
            val refs = refsByCanonicalId[pl.playlistId.removePrefix("VL")].orEmpty()
            val dlTracks = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            var dlCount = 0
            var activeDownloading = 0
            var sumPct = 0f
            for (ref in refs) {
                val prog = downloadProgressMap[ref.videoId]
                val st = prog?.state ?: downloadedById[ref.videoId]?.downloadState
                when (st) {
                    DownloadState.DOWNLOADED -> {
                        dlCount++
                        sumPct += 100f
                    }
                    DownloadState.DOWNLOADING -> {
                        activeDownloading++
                        sumPct += (prog?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                    }
                    else -> Unit
                }
            }
            val pct = if (refs.isNotEmpty()) (sumPct / refs.size.toFloat()).toInt() else 0
            val listened = playlistLastListened[pl.playlistId]
                ?: playlistLastListened[pl.playlistId.removePrefix("VL")]
                ?: 0L
            LibraryEntry.PlaylistEntry(
                playlist = pl,
                downloadedTracksInCollection = dlTracks,
                downloadPercent = pct,
                isDownloading = activeDownloading > 0,
                isOfflineReady = dlCount > 0 && refs.isNotEmpty() && dlCount == refs.size,
                offlineCount = dlCount,
                trackCountForSort = pl.trackCount ?: refs.size,
                lastListenedMs = listened
            )
        }
    }

    val albumEntries = remember(rawAlbums, refsByCanonicalId, downloadedById, downloadProgressMap, playlistLastListened, query) {
        rawAlbums.filter(::matchesPlaylistQuery).map { alb ->
            val refs = refsByCanonicalId[alb.playlistId.removePrefix("VL")].orEmpty()
            val dlTracks = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            var dlCount = 0
            var activeDownloading = 0
            var sumPct = 0f
            for (ref in refs) {
                val prog = downloadProgressMap[ref.videoId]
                val st = prog?.state ?: downloadedById[ref.videoId]?.downloadState
                when (st) {
                    DownloadState.DOWNLOADED -> {
                        dlCount++
                        sumPct += 100f
                    }
                    DownloadState.DOWNLOADING -> {
                        activeDownloading++
                        sumPct += (prog?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                    }
                    else -> Unit
                }
            }
            val pct = if (refs.isNotEmpty()) (sumPct / refs.size.toFloat()).toInt() else 0
            val listened = playlistLastListened[alb.playlistId]
                ?: playlistLastListened[alb.playlistId.removePrefix("VL")]
                ?: 0L
            LibraryEntry.AlbumEntry(
                album = alb,
                downloadedTracksInCollection = dlTracks,
                downloadPercent = pct,
                isDownloading = activeDownloading > 0,
                isOfflineReady = dlCount > 0 && refs.isNotEmpty() && dlCount == refs.size,
                offlineCount = dlCount,
                trackCountForSort = alb.trackCount ?: refs.size,
                lastListenedMs = listened
            )
        }
    }

    val artistEntries = remember(subscribedArtists, query) {
        subscribedArtists.filter(::matchesArtistQuery).map { LibraryEntry.ArtistEntry(it) }
    }

    val filteredLikedTracks = remember(likedTracks, query) {
        likedTracks.filter(::matchesTrackQuery)
    }

    val filteredDownloadedTracks = remember(downloadedTracks, query) {
        downloadedTracks.filter(::matchesTrackQuery)
    }

    val filteredCachedTracks = remember(cachedTracks, downloadedById, query) {
        cachedTracks.filter { it.videoId !in downloadedById && matchesTrackQuery(it) }
    }

    val filteredLocalFiles = remember(uiState.localAudioTracks, query) {
        uiState.localAudioTracks.filter(::matchesTrackQuery)
    }

    // Downloaded Playlists (strictly explicitly downloaded or >=80% legacy downloaded, deduplicated)
    val downloadedPlaylistEntries = remember(
        rawPlaylists,
        refsByCanonicalId,
        downloadedById,
        downloadedCollectionIds,
        query
    ) {
        val result = mutableListOf<LibraryEntry.DownloadedCollectionEntry>()
        val seenCanonicalIds = mutableSetOf<String>()
        for (pl in rawPlaylists) {
            if (!matchesPlaylistQuery(pl)) continue
            val canonicalId = pl.playlistId.removePrefix("VL")
            if (!seenCanonicalIds.add(canonicalId)) continue
            val refs = refsByCanonicalId[canonicalId].orEmpty()
            val totalRefCount = refs.map { it.videoId }.distinct().size
            val tracksInPl = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            if (tracksInPl.isEmpty()) continue
            val isExplicitlyDownloaded = canonicalId in downloadedCollectionIds
            val expectedTotal = maxOf(totalRefCount, pl.trackCount ?: 0)
            val isLegacyFullyDownloaded = if (expectedTotal <= 1) {
                totalRefCount == 1 && tracksInPl.size == 1 && (pl.trackCount == null || pl.trackCount <= 1)
            } else {
                tracksInPl.size.toFloat() / expectedTotal.toFloat() >= 0.80f
            }
            if (isExplicitlyDownloaded || isLegacyFullyDownloaded) {
                result.add(LibraryEntry.DownloadedCollectionEntry(pl, tracksInPl, isAlbum = false))
            }
        }
        result
    }

    // Downloaded Albums
    val downloadedAlbumEntries = remember(rawAlbums, refsByCanonicalId, downloadedTracks, downloadedById, query) {
        val result = mutableListOf<LibraryEntry.DownloadedCollectionEntry>()
        val coveredIds = mutableSetOf<String>()
        for (alb in rawAlbums) {
            val refs = refsByCanonicalId[alb.playlistId.removePrefix("VL")].orEmpty()
            val tracksInAlb = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            if (tracksInAlb.isNotEmpty()) {
                if (matchesPlaylistQuery(alb)) {
                    result.add(LibraryEntry.DownloadedCollectionEntry(alb, tracksInAlb, isAlbum = true))
                }
                tracksInAlb.forEach { coveredIds.add(it.videoId) }
            }
        }
        val remainingByAlbum = downloadedTracks
            .filter { it.videoId !in coveredIds && !it.album.isNullOrBlank() }
            .groupBy { it.album!!.trim() }
        for ((albumName, albumTracks) in remainingByAlbum) {
            val first = albumTracks.first()
            val virtualAlbum = Playlist(
                playlistId = first.albumId ?: "DL_ALBUM_${albumName.lowercase()}",
                title = albumName,
                subtitle = first.cleanArtist,
                thumbnailUrl = first.highResThumbnailUrl,
                trackCount = albumTracks.size,
                isAlbum = true
            )
            if (matchesPlaylistQuery(virtualAlbum)) {
                result.add(LibraryEntry.DownloadedCollectionEntry(virtualAlbum, albumTracks, isAlbum = true))
            }
        }
        result
    }

    // Downloaded Artists (grouped by artist name across downloaded tracks)
    val downloadedArtistEntries = remember(downloadedTracks, subscribedArtists, query) {
        val subByName = subscribedArtists.associateBy { it.name.lowercase() }
        downloadedTracks
            .groupBy { it.cleanArtist.trim().ifEmpty { "Unknown Artist" } }
            .mapNotNull { (artistName, tracks) ->
                if (query.isNotEmpty() && !artistName.contains(query, ignoreCase = true)) return@mapNotNull null
                val matchedSub = subByName[artistName.lowercase()]
                LibraryEntry.DownloadedArtistEntry(
                    artistName = artistName,
                    artistId = matchedSub?.artistId ?: tracks.firstNotNullOfOrNull { it.artistId },
                    thumbnailUrl = matchedSub?.highResThumbnailUrl ?: tracks.firstOrNull()?.highResThumbnailUrl,
                    offlineTracks = tracks
                )
            }
    }

    // Local Files sub-filter entries (dedicated Local Files playlists + virtual local albums & artists)
    val localTracksById = remember(uiState.localAudioTracks) {
        uiState.localAudioTracks.associateBy { it.videoId }
    }
    val localPlaylistEntries = remember(
        rawLocalFilesPlaylists,
        refsByCanonicalId,
        localTracksById,
        playlistLastListened,
        query
    ) {
        rawLocalFilesPlaylists.filter(::matchesPlaylistQuery).map { pl ->
            val refs = refsByCanonicalId[pl.playlistId.removePrefix("VL")].orEmpty()
            val localTracksInPl = refs.mapNotNull { localTracksById[it.videoId] }.distinctBy { it.videoId }
            val listened = playlistLastListened[pl.playlistId]
                ?: playlistLastListened[pl.playlistId.removePrefix("VL")]
                ?: 0L
            LibraryEntry.PlaylistEntry(
                playlist = pl.copy(
                    trackCount = maxOf(pl.trackCount ?: 0, refs.size),
                    thumbnailUrl = pl.thumbnailUrl ?: localTracksInPl.firstOrNull()?.highResThumbnailUrl
                ),
                downloadedTracksInCollection = localTracksInPl,
                downloadPercent = 100,
                isDownloading = false,
                isOfflineReady = true,
                offlineCount = localTracksInPl.size,
                trackCountForSort = maxOf(pl.trackCount ?: 0, refs.size),
                lastListenedMs = listened
            )
        }
    }
    val localAlbumEntries = remember(filteredLocalFiles, query) {
        filteredLocalFiles
            .groupBy { it.album?.trim()?.takeIf { alb -> alb.isNotBlank() } ?: "Unknown Album" }
            .mapNotNull { (albumName, albumTracks) ->
                val first = albumTracks.first()
                val virtualAlbum = Playlist(
                    playlistId = "LOCAL_ALBUM_${albumName.lowercase()}",
                    title = albumName,
                    subtitle = first.cleanArtist,
                    thumbnailUrl = first.highResThumbnailUrl,
                    trackCount = albumTracks.size,
                    isAlbum = true
                )
                if (!matchesPlaylistQuery(virtualAlbum)) return@mapNotNull null
                LibraryEntry.DownloadedCollectionEntry(virtualAlbum, albumTracks, isAlbum = true)
            }
    }
    val localArtistEntries = remember(filteredLocalFiles, query) {
        filteredLocalFiles
            .groupBy { it.cleanArtist.trim().ifEmpty { "Unknown Artist" } }
            .mapNotNull { (artistName, artistTracks) ->
                if (query.isNotEmpty() && !artistName.contains(query, ignoreCase = true)) return@mapNotNull null
                LibraryEntry.DownloadedArtistEntry(
                    artistName = artistName,
                    artistId = null,
                    thumbnailUrl = artistTracks.firstOrNull()?.highResThumbnailUrl,
                    offlineTracks = artistTracks
                )
            }
    }

    val activePinnedOrder = remember(uiState.selectedTab, pinnedPlaylistIds, pinnedDownloadPlaylistIds) {
        val list = if (uiState.selectedTab == LibraryTab.DOWNLOADS) {
            pinnedDownloadPlaylistIds
        } else {
            pinnedPlaylistIds
        }
        list.mapIndexed { idx, id -> id.removePrefix("VL") to idx }.toMap()
    }
    val activePinnedCanonicalIds = remember(activePinnedOrder) { activePinnedOrder.keys }

    fun sortEntries(entries: List<LibraryEntry>): List<LibraryEntry> {
        val ascending = uiState.isSortAscending
        val baseSorted = when (sortOrder) {
            LibrarySortOrder.RECENTLY_ADDED -> if (ascending) entries.asReversed() else entries
            LibrarySortOrder.LAST_LISTENED -> {
                fun lastListenedKey(entry: LibraryEntry): Long = when (entry) {
                    is LibraryEntry.PlaylistEntry -> entry.lastListenedMs
                    is LibraryEntry.AlbumEntry -> entry.lastListenedMs
                    is LibraryEntry.DownloadedCollectionEntry -> {
                        if (entry.lastListenedMs > 0L) entry.lastListenedMs
                        else playlistLastListened[entry.collection.playlistId]
                            ?: playlistLastListened[entry.collection.playlistId.removePrefix("VL")]
                            ?: 0L
                    }
                    is LibraryEntry.SongEntry -> {
                        val rank = recentRankMap[entry.track.videoId]
                        if (rank != null) Long.MAX_VALUE - rank else 0L
                    }
                    else -> 0L
                }
                if (ascending) {
                    entries.sortedBy { lastListenedKey(it) }
                } else {
                    entries.sortedByDescending { lastListenedKey(it) }
                }
            }
            LibrarySortOrder.NAME -> if (ascending) {
                entries.sortedBy { it.sortTitle.lowercase() }
            } else {
                entries.sortedByDescending { it.sortTitle.lowercase() }
            }
            LibrarySortOrder.MOST_TRACKS -> {
                fun countKey(entry: LibraryEntry): Int = when (entry) {
                    is LibraryEntry.PlaylistEntry -> entry.trackCountForSort
                    is LibraryEntry.AlbumEntry -> entry.trackCountForSort
                    is LibraryEntry.DownloadedCollectionEntry -> entry.offlineTracks.size
                    is LibraryEntry.DownloadedArtistEntry -> entry.offlineTracks.size
                    else -> 0
                }
                if (ascending) {
                    entries.sortedBy { countKey(it) }
                } else {
                    entries.sortedByDescending { countKey(it) }
                }
            }
        }
        if (activePinnedOrder.isEmpty()) return baseSorted
        val pinned = mutableListOf<Pair<Int, LibraryEntry>>()
        val unpinned = mutableListOf<LibraryEntry>()
        for (entry in baseSorted) {
            val canonicalId = when (entry) {
                is LibraryEntry.PlaylistEntry -> entry.playlist.playlistId.removePrefix("VL")
                is LibraryEntry.DownloadedCollectionEntry -> if (!entry.isAlbum) entry.collection.playlistId.removePrefix("VL") else null
                else -> null
            }
            val pinRank = canonicalId?.let { activePinnedOrder[it] }
            if (pinRank != null) {
                pinned.add(pinRank to entry)
            } else {
                unpinned.add(entry)
            }
        }
        if (pinned.isEmpty()) return baseSorted
        pinned.sortBy { it.first }
        return pinned.map { it.second } + unpinned
    }

    // Compute the exact items to display for the active filter (default unselected shows Playlists)
    val displayedEntries: List<LibraryEntry> = remember(
        uiState.selectedTab,
        uiState.selectedDownloadsSubView,
        uiState.selectedLocalFilesSubView,
        playlistEntries,
        albumEntries,
        artistEntries,
        filteredLikedTracks,
        filteredDownloadedTracks,
        filteredCachedTracks,
        filteredLocalFiles,
        downloadedPlaylistEntries,
        downloadedAlbumEntries,
        downloadedArtistEntries,
        localPlaylistEntries,
        localAlbumEntries,
        localArtistEntries,
        sortOrder,
        uiState.isSortAscending,
        playlistLastListened,
        recentRankMap,
        activePinnedOrder
    ) {
        val raw: List<LibraryEntry> = when (uiState.selectedTab) {
            null -> playlistEntries

            LibraryTab.DOWNLOADS -> when (uiState.selectedDownloadsSubView) {
                null -> {
                    val dlSongEntries = filteredDownloadedTracks.map { t ->
                        LibraryEntry.SongEntry(track = t, queue = filteredDownloadedTracks)
                    }
                    buildList {
                        addAll(downloadedPlaylistEntries)
                        addAll(downloadedAlbumEntries)
                        addAll(downloadedArtistEntries)
                        addAll(dlSongEntries)
                    }
                }
                DownloadsSubView.PLAYLISTS -> downloadedPlaylistEntries
                DownloadsSubView.ALL_SONGS -> filteredDownloadedTracks.map {
                    LibraryEntry.SongEntry(track = it, queue = filteredDownloadedTracks)
                }
                DownloadsSubView.ALBUMS -> downloadedAlbumEntries
                DownloadsSubView.ARTISTS -> downloadedArtistEntries
                DownloadsSubView.CACHED_SONGS -> filteredCachedTracks.map {
                    LibraryEntry.SongEntry(track = it, queue = filteredCachedTracks, isCached = true)
                }
            }

            LibraryTab.PLAYLISTS -> playlistEntries
            LibraryTab.SONGS -> filteredLikedTracks.map {
                LibraryEntry.SongEntry(track = it, queue = filteredLikedTracks)
            }
            LibraryTab.ALBUMS -> albumEntries
            LibraryTab.ARTISTS -> artistEntries
            LibraryTab.LOCAL_FILES -> when (uiState.selectedLocalFilesSubView) {
                null -> {
                    val localSongEntries = filteredLocalFiles.map { t ->
                        LibraryEntry.SongEntry(track = t, queue = filteredLocalFiles)
                    }
                    buildList {
                        addAll(localPlaylistEntries)
                        addAll(localAlbumEntries)
                        addAll(localArtistEntries)
                        addAll(localSongEntries)
                    }
                }
                LocalFilesSubView.PLAYLISTS -> localPlaylistEntries
                LocalFilesSubView.SONGS -> filteredLocalFiles.map {
                    LibraryEntry.SongEntry(track = it, queue = filteredLocalFiles)
                }
                LocalFilesSubView.ALBUMS -> localAlbumEntries
                LocalFilesSubView.ARTISTS -> localArtistEntries
            }
        }
        sortEntries(raw)
    }

    val sortOptionLabel: (LibrarySortOrder) -> String = { option ->
        val isTrackOnly = uiState.selectedTab == LibraryTab.SONGS ||
            (uiState.selectedTab == LibraryTab.DOWNLOADS &&
                (uiState.selectedDownloadsSubView == DownloadsSubView.ALL_SONGS ||
                    uiState.selectedDownloadsSubView == DownloadsSubView.CACHED_SONGS)) ||
            (uiState.selectedTab == LibraryTab.LOCAL_FILES &&
                uiState.selectedLocalFilesSubView == LocalFilesSubView.SONGS)
        when (option) {
            LibrarySortOrder.RECENTLY_ADDED -> strings.sortRecentlyAdded
            LibrarySortOrder.LAST_LISTENED -> strings.sortLastListened
            LibrarySortOrder.NAME -> strings.sortName
            LibrarySortOrder.MOST_TRACKS -> if (isTrackOnly) strings.sortArtistAsc else strings.sortMostSongs
        }
    }

    val isDarkLib = LocalIsDarkTheme.current
    val liquidGlassLib = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val libraryBackdrop = rememberLiquidGlassBackdropState()
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val visibleLibraryTabs = remember(libraryFilterOrder, hiddenLibraryFilters) {
        val ordered = com.amil.treblewave.data.preferences.UserSettings
            .normalizeLibraryFilterOrder(libraryFilterOrder)
            .mapNotNull { key -> LibraryTab.entries.firstOrNull { it.name == key } }
        ordered.filter { it.name !in hiddenLibraryFilters }.ifEmpty { listOf(LibraryTab.PLAYLISTS) }
    }
    LaunchedEffect(uiState.selectedTab, visibleLibraryTabs) {
        if (uiState.selectedTab == null || uiState.selectedTab !in visibleLibraryTabs) {
            val defaultTab = visibleLibraryTabs.firstOrNull { it == LibraryTab.PLAYLISTS }
                ?: visibleLibraryTabs.first()
            onSelectTab(defaultTab)
        }
    }

    val supportsGridView = uiState.selectedTab == null ||
        uiState.selectedTab == LibraryTab.PLAYLISTS ||
        uiState.selectedTab == LibraryTab.ALBUMS ||
        uiState.selectedTab == LibraryTab.ARTISTS ||
        (uiState.selectedTab == LibraryTab.DOWNLOADS && (
            uiState.selectedDownloadsSubView == DownloadsSubView.PLAYLISTS ||
                uiState.selectedDownloadsSubView == DownloadsSubView.ALBUMS ||
                uiState.selectedDownloadsSubView == DownloadsSubView.ARTISTS
            )) ||
        (uiState.selectedTab == LibraryTab.LOCAL_FILES && (
            uiState.selectedLocalFilesSubView == LocalFilesSubView.PLAYLISTS ||
                uiState.selectedLocalFilesSubView == LocalFilesSubView.ALBUMS ||
                uiState.selectedLocalFilesSubView == LocalFilesSubView.ARTISTS
            ))

    // Scrollable Library header (scrolls naturally with content — ONLY pure progressive blur sits pinned at top!)
    // Uses identical full-width screen-edge padding across Grid, List, and Empty states so switching
    // between filters & sub-filters NEVER shifts top icons, chips, or the Sort button by even 1px.
    val libraryScrollableHeader: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // 1. Top Header Bar: Username + [+] [History] [Search] (morphs into inline Search bar)
            AnimatedContent(
                targetState = uiState.isLibrarySearchOpen,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    } else {
                        fadeIn(tween(180)).togetherWith(fadeOut(tween(140)))
                    }
                },
                label = "library_header_search_morph"
            ) { searching ->
                if (searching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val backCircleShape = CircleShape
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .then(
                                    if (liquidGlassLib && !isDarkLib) {
                                        Modifier.shadow(
                                            elevation = 3.dp,
                                            shape = backCircleShape,
                                            clip = false,
                                            ambientColor = Color.Black.copy(alpha = 0.06f),
                                            spotColor = Color.Black.copy(alpha = 0.10f)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (liquidGlassLib) {
                                        Modifier.liquidGlassPill(
                                            shape = backCircleShape,
                                            fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkLib),
                                            isDark = isDarkLib,
                                            backdrop = null,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkLib)
                                        )
                                    } else {
                                        Modifier.standardTopCornerCircle()
                                    }
                                )
                                .clickable(onClick = onCloseSearchClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.ArrowBack,
                                contentDescription = "Close search",
                                tint = if (isDarkLib) Color.White else Color(0xFF111111),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val libSearchShape = RoundedCornerShape(50)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .then(
                                    if (liquidGlassLib && !isDarkLib) {
                                        Modifier.shadow(
                                            elevation = 3.dp,
                                            shape = libSearchShape,
                                            clip = false,
                                            ambientColor = Color.Black.copy(alpha = 0.06f),
                                            spotColor = Color.Black.copy(alpha = 0.10f)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (liquidGlassLib) {
                                        Modifier.liquidGlassPill(
                                            shape = libSearchShape,
                                            fillColor = LiquidGlassStyle.floatingBarFill(cs, isDarkLib),
                                            isDark = isDarkLib,
                                            backdrop = null,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkLib)
                                        )
                                    } else {
                                        Modifier
                                            .clip(libSearchShape)
                                            .background(cs.surfaceContainerHigh)
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Search,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (uiState.librarySearchQuery.isEmpty()) {
                                        Text(
                                            text = strings.searchLibraryPlaceholder,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = uiState.librarySearchQuery,
                                        onValueChange = onSearchQueryChange,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                                        cursorBrush = SolidColor(cs.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                    )
                                }
                                if (uiState.librarySearchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Close,
                                            contentDescription = strings.actionClear,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 16.dp,
                                end = 6.dp,
                                top = 10.dp,
                                bottom = 4.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val headerTitle = when (val state = authState) {
                            is AuthState.SignedIn -> {
                                state.accountName
                                    .substringBefore(" (")
                                    .trim()
                                    .ifEmpty { state.accountName }
                            }
                            AuthState.SignedOut -> strings.libraryTitle
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        IconButton(onClick = onCreatePlaylistClick) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Add,
                                contentDescription = strings.actionNewPlaylist,
                                tint = cs.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        IconButton(onClick = onOpenHistoryClick) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.History,
                                contentDescription = strings.historyTitle,
                                tint = cs.onSurface,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        IconButton(onClick = onOpenSearchClick) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Search,
                                contentDescription = strings.searchLibraryPlaceholder,
                                tint = cs.onSurface,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }
            }

            // 2. Visible Horizontal Filter Chip Bar (respects hiddenLibraryFilters from Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalEdgeFade(mainTabsScrollState)
                    .horizontalScroll(mainTabsScrollState)
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleLibraryTabs.forEach { tab ->
                    val tabTitle = when (tab) {
                        LibraryTab.DOWNLOADS -> strings.tabDownloads
                        LibraryTab.PLAYLISTS -> strings.tabPlaylists
                        LibraryTab.SONGS -> strings.tabSongs
                        LibraryTab.ALBUMS -> strings.tabAlbums
                        LibraryTab.ARTISTS -> strings.tabArtists
                        LibraryTab.LOCAL_FILES -> strings.tabLocalFiles
                    }
                    val isSelected = uiState.selectedTab == tab
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectTab(tab) },
                        label = {
                            Text(
                                text = tabTitle,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = if (liquidGlassLib) {
                                LiquidGlassStyle.chipFill(cs, isDarkLib, selected = false)
                            } else {
                                cs.surfaceContainerLow
                            },
                            labelColor = cs.onSurfaceVariant,
                            selectedContainerColor = if (liquidGlassLib) {
                                LiquidGlassStyle.chipFill(cs, isDarkLib, selected = true)
                            } else {
                                cs.primaryContainer
                            },
                            selectedLabelColor = cs.onPrimaryContainer
                        ),
                        border = if (liquidGlassLib) {
                            LiquidGlassStyle.rimBorder(
                                isDark = isDarkLib,
                                width = 0.9.dp,
                                strength = if (isSelected) 1.15f else 0.85f
                            )
                        } else {
                            FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = cs.outlineVariant.copy(alpha = 0.5f),
                                selectedBorderColor = Color.Transparent
                            )
                        }
                    )
                }
            }

            // 3. Conditional Downloads Sub-Filter Bar
            AnimatedVisibility(
                visible = uiState.selectedTab == LibraryTab.DOWNLOADS,
                enter = fadeIn(tween(150)) + expandVertically(),
                exit = fadeOut(tween(120)) + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalEdgeFade(downloadsSubScrollState)
                        .horizontalScroll(downloadsSubScrollState)
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DownloadsSubView.entries.forEach { subView ->
                        val isSelected = uiState.selectedDownloadsSubView == subView
                        val subLabel = when (subView) {
                            DownloadsSubView.PLAYLISTS -> strings.tabPlaylists
                            DownloadsSubView.ALL_SONGS -> strings.tabSongs
                            DownloadsSubView.ALBUMS -> strings.tabAlbums
                            DownloadsSubView.ARTISTS -> strings.tabArtists
                            DownloadsSubView.CACHED_SONGS -> strings.subViewCachedFiles
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectDownloadsSubView(subView) },
                            label = {
                                Text(
                                    text = subLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = if (liquidGlassLib) {
                                    LiquidGlassStyle.chipFill(cs, isDarkLib, selected = false)
                                } else {
                                    cs.surfaceContainerLow
                                },
                                labelColor = cs.onSurfaceVariant,
                                selectedContainerColor = if (liquidGlassLib) {
                                    LiquidGlassStyle.chipFill(cs, isDarkLib, selected = true)
                                } else {
                                    cs.tertiaryContainer
                                },
                                selectedLabelColor = cs.onTertiaryContainer
                            ),
                            border = if (liquidGlassLib) {
                                LiquidGlassStyle.rimBorder(
                                    isDark = isDarkLib,
                                    width = 0.9.dp,
                                    strength = if (isSelected) 1.15f else 0.85f
                                )
                            } else {
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = cs.outlineVariant.copy(alpha = 0.5f),
                                    selectedBorderColor = Color.Transparent
                                )
                            }
                        )
                    }
                }
            }

            // 3b. Conditional Local Files Sub-Filter Bar
            AnimatedVisibility(
                visible = uiState.selectedTab == LibraryTab.LOCAL_FILES,
                enter = fadeIn(tween(150)) + expandVertically(),
                exit = fadeOut(tween(120)) + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalEdgeFade(localFilesSubScrollState)
                        .horizontalScroll(localFilesSubScrollState)
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LocalFilesSubView.entries.forEach { subView ->
                        val isSelected = uiState.selectedLocalFilesSubView == subView
                        val subLabel = when (subView) {
                            LocalFilesSubView.PLAYLISTS -> strings.tabPlaylists
                            LocalFilesSubView.SONGS -> strings.tabSongs
                            LocalFilesSubView.ALBUMS -> strings.tabAlbums
                            LocalFilesSubView.ARTISTS -> strings.tabArtists
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectLocalFilesSubView(subView) },
                            label = {
                                Text(
                                    text = subLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = if (liquidGlassLib) {
                                    LiquidGlassStyle.chipFill(cs, isDarkLib, selected = false)
                                } else {
                                    cs.surfaceContainerLow
                                },
                                labelColor = cs.onSurfaceVariant,
                                selectedContainerColor = if (liquidGlassLib) {
                                    LiquidGlassStyle.chipFill(cs, isDarkLib, selected = true)
                                } else {
                                    cs.tertiaryContainer
                                },
                                selectedLabelColor = cs.onTertiaryContainer
                            ),
                            border = if (liquidGlassLib) {
                                LiquidGlassStyle.rimBorder(
                                    isDark = isDarkLib,
                                    width = 0.9.dp,
                                    strength = if (isSelected) 1.15f else 0.85f
                                )
                            } else {
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = cs.outlineVariant.copy(alpha = 0.5f),
                                    selectedBorderColor = Color.Transparent
                                )
                            }
                        )
                    }
                }
            }

            // 4. Subheader Utility Row: fixed 42.dp height & identical 16.dp insets across Grid/List
            //    so switching between Playlists, Songs, Albums, and Artists NEVER shifts the Sort button.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val sortAnchorHolder = remember { BoundsHolder() }
                Box(
                    modifier = Modifier.onGloballyPositioned { sortAnchorHolder.value = it.boundsInWindow() }
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showSortMenu = true }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Sort,
                            contentDescription = "Sort library",
                            tint = cs.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = sortOptionLabel(sortOrder),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    com.amil.treblewave.ui.theme.LiquidGlassAnchoredDropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        anchorBoundsInWindow = sortAnchorHolder.value,
                        minWidth = 220.dp,
                        maxWidth = 264.dp,
                        maxHeight = 360.dp
                    ) {
                        val sortMenuItemColor = if (isDarkLib) Color.White else Color.Black
                        LibrarySortOrder.entries.forEach { option ->
                            val isActive = option == sortOrder
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = sortOptionLabel(option),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                        color = sortMenuItemColor
                                    )
                                },
                                trailingIcon = if (isActive) {
                                    {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Check,
                                            contentDescription = "Selected",
                                            tint = sortMenuItemColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    showSortMenu = false
                                    if (isActive) {
                                        onToggleSortDirection()
                                    } else {
                                        onSelectSortOrder(option)
                                    }
                                }
                            )
                        }

                        HorizontalDivider(
                            color = sortMenuItemColor.copy(alpha = 0.14f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ascBg = if (uiState.isSortAscending) {
                                sortMenuItemColor.copy(alpha = 0.16f)
                            } else {
                                Color.Transparent
                            }
                            val descBg = if (!uiState.isSortAscending) {
                                sortMenuItemColor.copy(alpha = 0.16f)
                            } else {
                                Color.Transparent
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ascBg)
                                    .clickable {
                                        if (!uiState.isSortAscending) {
                                            onToggleSortDirection()
                                        }
                                        showSortMenu = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.ArrowUp,
                                    contentDescription = "Sort ascending",
                                    tint = sortMenuItemColor.copy(alpha = if (uiState.isSortAscending) 1f else 0.65f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.sortAscShort,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (uiState.isSortAscending) FontWeight.SemiBold else FontWeight.Normal,
                                    color = sortMenuItemColor.copy(alpha = if (uiState.isSortAscending) 1f else 0.72f),
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(descBg)
                                    .clickable {
                                        if (uiState.isSortAscending) {
                                            onToggleSortDirection()
                                        }
                                        showSortMenu = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.ArrowDown,
                                    contentDescription = "Sort descending",
                                    tint = sortMenuItemColor.copy(alpha = if (!uiState.isSortAscending) 1f else 0.65f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.sortDescShort,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (!uiState.isSortAscending) FontWeight.SemiBold else FontWeight.Normal,
                                    color = sortMenuItemColor.copy(alpha = if (!uiState.isSortAscending) 1f else 0.72f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (supportsGridView) {
                    IconButton(
                        onClick = onToggleViewMode,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.isGridView) {
                                MaterialSymbolsRounded.ListDashes
                            } else {
                                MaterialSymbolsRounded.GridView
                            },
                            contentDescription = if (uiState.isGridView) strings.viewList else strings.viewGrid,
                            tint = cs.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(38.dp))
                }
            }

            // Guest mode subtle sign-in banner when signed out and not filtering Downloads/Local
            if (authState !is AuthState.SignedIn &&
                uiState.selectedTab != LibraryTab.DOWNLOADS &&
                uiState.selectedTab != LibraryTab.LOCAL_FILES
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.guestModeSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = onNavigateToAccount,
                        primary = true,
                        height = 34.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = strings.actionSignInWithGoogle,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    val blurRampPx = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val libraryScrollBlurStrength by remember(gridState, blurRampPx) {
        derivedStateOf {
            if (gridState.firstVisibleItemIndex > 0) 1f
            else (gridState.firstVisibleItemScrollOffset.toFloat() / blurRampPx).coerceIn(0f, 1f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        val pullRefreshState = rememberPullToRefreshState()

        PullToRefreshBox(
            isRefreshing = uiState.isSyncing || (uiState.selectedTab == LibraryTab.LOCAL_FILES && uiState.isScanningLocalFiles),
            onRefresh = {
                if (uiState.selectedTab == LibraryTab.LOCAL_FILES) {
                    if (hasLocalAudioPermission) {
                        onScanLocalFiles()
                    }
                } else if (authState is AuthState.SignedIn) {
                    onSyncLibrary()
                }
            },
            state = pullRefreshState,
            indicator = {
                TreblePullToRefreshIndicator(
                    state = pullRefreshState,
                    isRefreshing = uiState.isSyncing || (uiState.selectedTab == LibraryTab.LOCAL_FILES && uiState.isScanningLocalFiles),
                    containerColor = cs.surfaceContainerHigh,
                    color = cs.primary,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTop + 12.dp)
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(
                    libraryBackdrop,
                    enabled = progressiveBlurTopBar && libraryScrollBlurStrength > 0.01f
                )
        ) {
            val usingLibraryGrid = supportsGridView && uiState.isGridView
            val trackActionQueue: List<Track>? = when {
                uiState.selectedTab == LibraryTab.SONGS -> filteredLikedTracks
                uiState.selectedTab == LibraryTab.DOWNLOADS &&
                    uiState.selectedDownloadsSubView == DownloadsSubView.ALL_SONGS -> filteredDownloadedTracks
                uiState.selectedTab == LibraryTab.DOWNLOADS &&
                    uiState.selectedDownloadsSubView == DownloadsSubView.CACHED_SONGS -> filteredCachedTracks
                else -> null
            }
            val contextMenu = LocalItemContextMenuHandler.current
            val floatingBottomInset = LocalFloatingBottomInset.current
            val inDownloadsContext = uiState.selectedTab == LibraryTab.DOWNLOADS

            // Single unified LazyVerticalGrid across ALL tabs, sub-views, Grid/List, Local Files,
            // and empty states: libraryScrollableHeader stays permanently mounted at item 0 so
            // switching filters NEVER shifts icons, filter chips, chip scroll, or the Sort button.
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 0.dp,
                    bottom = floatingBottomInset + 24.dp
                )
            ) {
                item(
                    key = "library_unified_scrollable_header",
                    span = { GridItemSpan(2) },
                    contentType = "library_header"
                ) {
                    libraryScrollableHeader()
                }

                when {
                    uiState.selectedTab == LibraryTab.LOCAL_FILES && !hasLocalAudioPermission -> {
                        item(
                            key = "library_local_permission",
                            span = { GridItemSpan(2) },
                            contentType = "state_card"
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 72.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = cs.surfaceContainerHigh,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.FolderOpen,
                                                contentDescription = null,
                                                tint = cs.primary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = strings.tabLocalFiles,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = cs.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                        onClick = { localAudioPermissionLauncher.launch(localAudioPermission) },
                                        primary = true,
                                        height = 42.dp,
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
                                    ) {
                                        Text(
                                            text = strings.actionAllowAudioAccess,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    uiState.selectedTab == LibraryTab.LOCAL_FILES &&
                        uiState.isScanningLocalFiles &&
                        filteredLocalFiles.isEmpty() -> {
                        item(
                            key = "library_local_scanning",
                            span = { GridItemSpan(2) },
                            contentType = "state_card"
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 84.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = cs.primary,
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                    }

                    displayedEntries.isEmpty() -> {
                        item(
                            key = "library_empty_state",
                            span = { GridItemSpan(2) },
                            contentType = "state_card"
                        ) {
                            val isLocalSearchEmpty = uiState.selectedTab == LibraryTab.LOCAL_FILES &&
                                uiState.selectedLocalFilesSubView != null &&
                                uiState.selectedLocalFilesSubView != LocalFilesSubView.PLAYLISTS &&
                                filteredLocalFiles.isNotEmpty()
                            val isLocalPlaylistsEmpty = uiState.selectedTab == LibraryTab.LOCAL_FILES &&
                                uiState.selectedLocalFilesSubView == LocalFilesSubView.PLAYLISTS &&
                                query.isEmpty()
                            val (icon, titleText) = when {
                                isLocalPlaylistsEmpty -> MaterialSymbolsRounded.QueueMusic to strings.tabPlaylists
                                query.isNotEmpty() || isLocalSearchEmpty -> MaterialSymbolsRounded.Search to strings.searchNoResults
                                uiState.selectedTab == LibraryTab.DOWNLOADS -> MaterialSymbolsRounded.DownloadDone to strings.emptyDownloadsTitle
                                uiState.selectedTab == LibraryTab.LOCAL_FILES -> MaterialSymbolsRounded.FolderOpen to strings.emptyLocalFilesTitle
                                uiState.selectedTab == LibraryTab.SONGS -> MaterialSymbolsRounded.FavoriteFilled to strings.emptyLikedSongsTitle
                                uiState.selectedTab == LibraryTab.PLAYLISTS -> MaterialSymbolsRounded.QueueMusic to strings.tabPlaylists
                                uiState.selectedTab == LibraryTab.ALBUMS -> MaterialSymbolsRounded.Album to strings.tabAlbums
                                uiState.selectedTab == LibraryTab.ARTISTS -> MaterialSymbolsRounded.Person to strings.tabArtists
                                else -> MaterialSymbolsRounded.LibraryMusic to strings.libraryTitle
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 72.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = cs.surfaceContainerHigh,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                if (isLocalPlaylistsEmpty) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                        onClick = onCreatePlaylistClick,
                                        primary = true,
                                        height = 42.dp,
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.actionCreate,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (!trackActionQueue.isNullOrEmpty()) {
                            item(
                                key = "library_shuffle_header",
                                span = { GridItemSpan(2) },
                                contentType = "shuffle_header"
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    CompactTrackActionHeader(
                                        count = trackActionQueue.size,
                                        unitLabel = when {
                                            uiState.selectedTab == LibraryTab.DOWNLOADS &&
                                                uiState.selectedDownloadsSubView == DownloadsSubView.CACHED_SONGS ->
                                                strings.labelCachedUnit
                                            uiState.selectedTab == LibraryTab.DOWNLOADS -> strings.labelDownloadedUnit
                                            else -> strings.labelLikedUnit
                                        },
                                        onShuffleAll = { onShuffleTracks(trackActionQueue) }
                                    )
                                }
                            }
                        }

                        if (usingLibraryGrid) {
                            itemsIndexed(
                                items = displayedEntries,
                                key = { _, it -> "grid_${it.stableKey}" },
                                contentType = { _, entry -> "grid_${entry::class.simpleName}" }
                            ) { idx, entry ->
                                val isPinned = when (entry) {
                                    is LibraryEntry.PlaylistEntry -> entry.playlist.playlistId.removePrefix("VL") in activePinnedCanonicalIds
                                    is LibraryEntry.DownloadedCollectionEntry -> !entry.isAlbum && entry.collection.playlistId.removePrefix("VL") in activePinnedCanonicalIds
                                    else -> false
                                }
                                val isLeftCol = idx % 2 == 0
                                Box(
                                    modifier = Modifier.padding(
                                        start = if (isLeftCol) 16.dp else 7.dp,
                                        end = if (isLeftCol) 7.dp else 16.dp,
                                        top = if (idx < 2) 6.dp else 0.dp,
                                        bottom = 18.dp
                                    )
                                ) {
                                    LibraryGridCard(
                                        entry = entry,
                                        isPinned = isPinned,
                                        currentPlayingVideoId = currentPlayingVideoId,
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        onOpenPlaylist = onOpenPlaylist,
                                        onOpenVirtualDownloadCollection = onOpenVirtualDownloadCollection,
                                        onOpenArtist = onOpenArtist,
                                        onPlayTrack = onPlayTrack,
                                        onOpenTrackMenu = { track, anchor -> contextMenu?.openTrack(track, anchor) },
                                        onOpenCollectionMenu = { pl, tracks, anchor ->
                                            val isPinEligiblePlaylist = !pl.isAlbum &&
                                                !pl.playlistId.startsWith("DL_ARTIST_") &&
                                                !pl.playlistId.startsWith("DL_ALBUM_") &&
                                                !pl.playlistId.startsWith("LOCAL_ALBUM_") &&
                                                !pl.playlistId.startsWith("LOCAL_ARTIST_")
                                            if (isPinEligiblePlaylist && contextMenu?.onOpenLibraryCollectionMenu != null) {
                                                contextMenu.openLibraryCollection(pl, tracks, inDownloadsContext, anchor)
                                            } else {
                                                contextMenu?.openCollection(pl, tracks, anchor)
                                            }
                                        },
                                        onOpenArtistMenu = { artist, anchor -> contextMenu?.openArtist(artist, anchor) }
                                    )
                                }
                            }
                        } else {
                            items(
                                items = displayedEntries,
                                key = { "list_${it.stableKey}" },
                                span = { GridItemSpan(2) },
                                contentType = { entry -> "list_${entry::class.simpleName}" }
                            ) { entry ->
                                val isPinned = when (entry) {
                                    is LibraryEntry.PlaylistEntry -> entry.playlist.playlistId.removePrefix("VL") in activePinnedCanonicalIds
                                    is LibraryEntry.DownloadedCollectionEntry -> !entry.isAlbum && entry.collection.playlistId.removePrefix("VL") in activePinnedCanonicalIds
                                    else -> false
                                }
                                LibraryListRow(
                                    entry = entry,
                                    isPinned = isPinned,
                                    currentPlayingVideoId = currentPlayingVideoId,
                                    downloadProgressMap = downloadProgressMap,
                                    onOpenPlaylist = onOpenPlaylist,
                                    onOpenVirtualDownloadCollection = onOpenVirtualDownloadCollection,
                                    onOpenArtist = onOpenArtist,
                                    onPlayTrack = onPlayTrack,
                                    onToggleLike = onToggleLike,
                                    onToggleDownload = onToggleDownload,
                                    onOpenCollectionMenu = { pl, tracks, anchor, fromLongPress ->
                                        val isPinEligiblePlaylist = !pl.isAlbum &&
                                            !pl.playlistId.startsWith("DL_ARTIST_") &&
                                            !pl.playlistId.startsWith("DL_ALBUM_") &&
                                            !pl.playlistId.startsWith("LOCAL_ALBUM_") &&
                                            !pl.playlistId.startsWith("LOCAL_ARTIST_")
                                        if (isPinEligiblePlaylist && contextMenu?.onOpenLibraryCollectionMenu != null) {
                                            contextMenu.openLibraryCollection(pl, tracks, inDownloadsContext, anchor, fromLongPress)
                                        } else {
                                            contextMenu?.openCollection(pl, tracks, anchor, fromLongPress)
                                        }
                                    },
                                    onOpenArtistMenu = { artist, anchor -> contextMenu?.openArtist(artist, anchor) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pure Progressive Blur Top Bar (or theme-adaptive soft status-bar gradient dim when OFF)
        ProgressiveBlurTopBarOverlay(
            backdrop = libraryBackdrop,
            enabled = progressiveBlurTopBar,
            isDark = isDarkLib,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 32.dp,
            blurRadius = 28.dp,
            blurStrength = if (progressiveBlurTopBar) libraryScrollBlurStrength else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(if (progressiveBlurTopBar) 38.dp else 0.dp)
            )
        }
    }
}

@Composable
private fun CompactTrackActionHeader(
    count: Int,
    unitLabel: String,
    onShuffleAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$count $unitLabel",
            style = MaterialTheme.typography.titleSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1
        )
        com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
            onClick = onShuffleAll,
            height = 36.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            contentColor = cs.onSurface
        ) {
            Icon(
                imageVector = MaterialSymbolsRounded.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = strings.actionShuffle,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun LibraryGridCard(
    entry: LibraryEntry,
    isPinned: Boolean = false,
    currentPlayingVideoId: String?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenVirtualDownloadCollection: (Playlist, List<Track>) -> Unit,
    onOpenArtist: (ArtistItem) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenTrackMenu: (Track, androidx.compose.ui.geometry.Rect?) -> Unit,
    onOpenCollectionMenu: (Playlist, List<Track>?, androidx.compose.ui.geometry.Rect?) -> Unit,
    onOpenArtistMenu: (ArtistItem, androidx.compose.ui.geometry.Rect?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current

    when (entry) {
        is LibraryEntry.ArtistEntry -> {
            val cardBoundsHolder = remember { BoundsHolder() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
                    .pressableLongClickable(
                        pressedScale = 0.96f,
                        onLongClick = { onOpenArtistMenu(entry.artist, cardBoundsHolder.value) },
                        onClick = { onOpenArtist(entry.artist) }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArtworkImage(
                    videoId = null,
                    thumbnailUrl = entry.artist.highResThumbnailUrl,
                    contentDescription = entry.artist.name,
                    cornerRadius = 999.dp,
                    targetSizePx = 512,
                    placeholderIcon = MaterialSymbolsRounded.Person,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = entry.artist.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = strings.labelArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        is LibraryEntry.DownloadedArtistEntry -> {
            val virtualPlaylist = remember(entry) {
                Playlist(
                    playlistId = "DL_ARTIST_${entry.artistName.lowercase()}",
                    title = entry.artistName,
                    subtitle = "${entry.offlineTracks.size} ${strings.labelSongsUnit}",
                    thumbnailUrl = entry.thumbnailUrl,
                    trackCount = entry.offlineTracks.size,
                    isAlbum = false
                )
            }
            val cardBoundsHolder = remember { BoundsHolder() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
                    .pressableLongClickable(
                        pressedScale = 0.96f,
                        onLongClick = { onOpenCollectionMenu(virtualPlaylist, entry.offlineTracks, cardBoundsHolder.value) },
                        onClick = { onOpenVirtualDownloadCollection(virtualPlaylist, entry.offlineTracks) }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArtworkImage(
                    videoId = entry.offlineTracks.firstOrNull()?.videoId,
                    thumbnailUrl = entry.thumbnailUrl,
                    contentDescription = entry.artistName,
                    cornerRadius = 999.dp,
                    targetSizePx = 512,
                    placeholderIcon = MaterialSymbolsRounded.Person,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = entry.artistName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${entry.offlineTracks.size} ${strings.labelSongsUnit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        is LibraryEntry.PlaylistEntry -> {
            val pl = entry.playlist
            val coverKey = ArtworkLoader.playlistCoverKey(pl.playlistId)
            val subtitle = buildList {
                add(strings.labelPlaylist)
                pl.cleanArtistSubtitle?.takeIf { it.isNotBlank() && !it.equals(strings.labelPlaylist, ignoreCase = true) }?.let {
                    add(it)
                }
            }.joinToString(" • ")

            SquareLibraryGridCard(
                artworkVideoId = coverKey,
                artworkUrl = pl.thumbnailUrl,
                title = pl.title,
                subtitle = subtitle,
                placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                isHighlighted = false,
                isPinned = isPinned,
                onClick = { onOpenPlaylist(pl) },
                onLongClick = { anchor ->
                    onOpenCollectionMenu(pl, entry.downloadedTracksInCollection.takeIf { it.isNotEmpty() }, anchor)
                }
            )
        }

        is LibraryEntry.AlbumEntry -> {
            val alb = entry.album
            val coverKey = ArtworkLoader.playlistCoverKey(alb.playlistId)
            val subtitle = buildList {
                add(strings.labelAlbum)
                alb.cleanArtistSubtitle?.takeIf { it.isNotBlank() && !it.equals(strings.labelAlbum, ignoreCase = true) }?.let {
                    add(it)
                }
            }.joinToString(" • ")

            SquareLibraryGridCard(
                artworkVideoId = coverKey,
                artworkUrl = alb.thumbnailUrl,
                title = alb.title,
                subtitle = subtitle,
                placeholderIcon = MaterialSymbolsRounded.Album,
                isHighlighted = false,
                onClick = { onOpenPlaylist(alb) },
                onLongClick = { anchor ->
                    onOpenCollectionMenu(alb, entry.downloadedTracksInCollection.takeIf { it.isNotEmpty() }, anchor)
                }
            )
        }

        is LibraryEntry.DownloadedCollectionEntry -> {
            val col = entry.collection
            val coverKey = ArtworkLoader.playlistCoverKey(col.playlistId)
            val subtitle = "${if (entry.isAlbum) strings.labelAlbum else strings.labelPlaylist} • ${entry.offlineTracks.size} ${strings.labelSongsUnit}"

            SquareLibraryGridCard(
                artworkVideoId = coverKey,
                artworkUrl = col.thumbnailUrl ?: entry.offlineTracks.firstOrNull()?.thumbnailUrl,
                title = col.title,
                subtitle = subtitle,
                placeholderIcon = if (entry.isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                isHighlighted = false,
                isPinned = isPinned,
                onClick = { onOpenVirtualDownloadCollection(col, entry.offlineTracks) },
                onLongClick = { anchor -> onOpenCollectionMenu(col, entry.offlineTracks, anchor) }
            )
        }

        is LibraryEntry.SongEntry -> {
            val track = entry.track
            val isCurrent = track.videoId == currentPlayingVideoId
            SquareLibraryGridCard(
                artworkVideoId = track.videoId,
                artworkUrl = track.thumbnailUrl,
                title = track.title,
                subtitle = "${strings.labelSong} • ${track.cleanArtist}",
                placeholderIcon = MaterialSymbolsRounded.MusicNote,
                isHighlighted = isCurrent,
                isExplicit = track.isExplicit,
                onClick = { onPlayTrack(track, entry.queue) },
                onLongClick = { anchor -> onOpenTrackMenu(track, anchor) }
            )
        }
    }
}

@Composable
private fun SquareLibraryGridCard(
    artworkVideoId: String?,
    artworkUrl: String?,
    title: String,
    subtitle: String,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector,
    isHighlighted: Boolean,
    isPinned: Boolean = false,
    isExplicit: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (androidx.compose.ui.geometry.Rect?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val cardBoundsHolder = remember { BoundsHolder() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = { onLongClick(cardBoundsHolder.value) },
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(
                videoId = artworkVideoId,
                thumbnailUrl = artworkUrl,
                contentDescription = title,
                cornerRadius = 7.dp,
                targetSizePx = 512,
                placeholderIcon = placeholderIcon,
                modifier = Modifier.fillMaxSize()
            )
            if (isHighlighted) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.46f)),
                    contentAlignment = Alignment.Center
                ) {
                    com.amil.treblewave.ui.motion.AnimatedEqualizerBars(
                        color = Color.White,
                        barWidth = 4.5.dp,
                        maxHeight = 24.dp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        val gridTitleStyle = MaterialTheme.typography.titleMedium.copy(
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (isHighlighted) {
            Text(
                text = title,
                style = gridTitleStyle,
                color = cs.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 1200,
                        repeatDelayMillis = 2000,
                        spacing = MarqueeSpacing(32.dp),
                        velocity = 36.dp
                    )
            )
        } else {
            Text(
                text = title,
                style = gridTitleStyle,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (subtitle.isNotBlank() || isPinned || isExplicit) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPinned) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.KeepFilled,
                        contentDescription = "Pinned",
                        tint = cs.primary,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(13.dp)
                    )
                }
                if (isExplicit) {
                    com.amil.treblewave.ui.components.ExplicitBadge(
                        size = 13.dp,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryListRow(
    entry: LibraryEntry,
    isPinned: Boolean = false,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenVirtualDownloadCollection: (Playlist, List<Track>) -> Unit,
    onOpenArtist: (ArtistItem) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onOpenCollectionMenu: (Playlist, List<Track>?, androidx.compose.ui.geometry.Rect?, Boolean) -> Unit,
    onOpenArtistMenu: (ArtistItem, androidx.compose.ui.geometry.Rect?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current

    when (entry) {
        is LibraryEntry.SongEntry -> {
            TrackListItem(
                track = entry.track,
                isCurrentTrack = currentPlayingVideoId == entry.track.videoId,
                downloadProgress = downloadProgressMap[entry.track.videoId],
                isCachedOffline = entry.isCached,
                showDivider = false,
                onTrackClick = { clicked -> onPlayTrack(clicked, entry.queue) },
                onToggleLike = onToggleLike,
                onToggleDownload = onToggleDownload
            )
        }

        is LibraryEntry.PlaylistEntry -> {
            val pl = entry.playlist
            val openLongMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(pl, entry.downloadedTracksInCollection.takeIf { it.isNotEmpty() }, anchor, true)
            }
            val openMoreMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(pl, entry.downloadedTracksInCollection.takeIf { it.isNotEmpty() }, anchor, false)
            }
            val subText = buildList {
                add(strings.labelPlaylist)
                pl.cleanArtistSubtitle?.takeIf { it.isNotBlank() && !it.equals(strings.labelPlaylist, ignoreCase = true) }?.let {
                    add(it)
                }
                when {
                    entry.isDownloading -> add("${strings.labelDownloading.removeSuffix("...")} ${entry.downloadPercent}%")
                    entry.isOfflineReady -> add(strings.labelOffline)
                    entry.offlineCount > 0 -> add("${entry.offlineCount} ${strings.labelOffline.lowercase()}")
                }
            }.joinToString(" • ")

            CollectionListRow(
                artworkVideoId = ArtworkLoader.playlistCoverKey(pl.playlistId),
                artworkUrl = pl.thumbnailUrl,
                title = pl.title,
                subtitle = subText,
                placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                isCircular = false,
                isPinned = isPinned,
                isDownloading = entry.isDownloading,
                downloadPercent = entry.downloadPercent,
                hasOfflineTracks = entry.offlineCount > 0,
                onClick = { onOpenPlaylist(pl) },
                onLongClick = openLongMenu,
                onMoreClick = openMoreMenu
            )
        }

        is LibraryEntry.AlbumEntry -> {
            val alb = entry.album
            val openLongMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(alb, entry.downloadedTracksInCollection.takeIf { it.isNotEmpty() }, anchor, true)
            }
            val openMoreMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(alb, entry.downloadedTracksInCollection.takeIf { it.isNotEmpty() }, anchor, false)
            }
            val subText = buildList {
                add(strings.labelAlbum)
                alb.cleanArtistSubtitle?.takeIf { it.isNotBlank() && !it.equals(strings.labelAlbum, ignoreCase = true) }?.let {
                    add(it)
                }
                when {
                    entry.isDownloading -> add("${strings.labelDownloading.removeSuffix("...")} ${entry.downloadPercent}%")
                    entry.isOfflineReady -> add(strings.labelOffline)
                    entry.offlineCount > 0 -> add("${entry.offlineCount} ${strings.labelOffline.lowercase()}")
                }
            }.joinToString(" • ")

            CollectionListRow(
                artworkVideoId = ArtworkLoader.playlistCoverKey(alb.playlistId),
                artworkUrl = alb.thumbnailUrl,
                title = alb.title,
                subtitle = subText,
                placeholderIcon = MaterialSymbolsRounded.Album,
                isCircular = false,
                isDownloading = entry.isDownloading,
                downloadPercent = entry.downloadPercent,
                hasOfflineTracks = entry.offlineCount > 0,
                onClick = { onOpenPlaylist(alb) },
                onLongClick = openLongMenu,
                onMoreClick = openMoreMenu
            )
        }

        is LibraryEntry.DownloadedCollectionEntry -> {
            val col = entry.collection
            val openLongMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(col, entry.offlineTracks, anchor, true)
            }
            val openMoreMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(col, entry.offlineTracks, anchor, false)
            }
            val subText = "${if (entry.isAlbum) strings.labelAlbum else strings.labelPlaylist} • ${entry.offlineTracks.size} ${strings.labelSongsUnit}"

            CollectionListRow(
                artworkVideoId = ArtworkLoader.playlistCoverKey(col.playlistId),
                artworkUrl = col.thumbnailUrl ?: entry.offlineTracks.firstOrNull()?.thumbnailUrl,
                title = col.title,
                subtitle = subText,
                placeholderIcon = if (entry.isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                isCircular = false,
                isPinned = isPinned,
                isDownloading = false,
                downloadPercent = 100,
                hasOfflineTracks = true,
                onClick = { onOpenVirtualDownloadCollection(col, entry.offlineTracks) },
                onLongClick = openLongMenu,
                onMoreClick = openMoreMenu
            )
        }

        is LibraryEntry.ArtistEntry -> {
            val artist = entry.artist
            val openMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenArtistMenu(artist, anchor)
            }
            val formattedSubs = remember(artist.subtitle, strings.labelArtist) {
                InnerTubeParser.formatSubscriberCount(artist.subtitle) ?: strings.labelArtist
            }
            CollectionListRow(
                artworkVideoId = null,
                artworkUrl = artist.highResThumbnailUrl,
                title = artist.name,
                subtitle = formattedSubs,
                placeholderIcon = MaterialSymbolsRounded.Person,
                isCircular = true,
                isDownloading = false,
                downloadPercent = 0,
                hasOfflineTracks = false,
                onClick = { onOpenArtist(artist) },
                onLongClick = openMenu,
                onMoreClick = openMenu
            )
        }

        is LibraryEntry.DownloadedArtistEntry -> {
            val virtualPlaylist = remember(entry) {
                Playlist(
                    playlistId = "DL_ARTIST_${entry.artistName.lowercase()}",
                    title = entry.artistName,
                    subtitle = "${entry.offlineTracks.size} ${strings.labelSongsUnit}",
                    thumbnailUrl = entry.thumbnailUrl,
                    trackCount = entry.offlineTracks.size,
                    isAlbum = false
                )
            }
            val openLongMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(virtualPlaylist, entry.offlineTracks, anchor, true)
            }
            val openMoreMenu: (androidx.compose.ui.geometry.Rect?) -> Unit = { anchor ->
                onOpenCollectionMenu(virtualPlaylist, entry.offlineTracks, anchor, false)
            }
            CollectionListRow(
                artworkVideoId = entry.offlineTracks.firstOrNull()?.videoId,
                artworkUrl = entry.thumbnailUrl,
                title = entry.artistName,
                subtitle = "${strings.labelArtist} • ${entry.offlineTracks.size} ${strings.labelSongsUnit}",
                placeholderIcon = MaterialSymbolsRounded.Person,
                isCircular = true,
                isDownloading = false,
                downloadPercent = 100,
                hasOfflineTracks = true,
                onClick = { onOpenVirtualDownloadCollection(virtualPlaylist, entry.offlineTracks) },
                onLongClick = openLongMenu,
                onMoreClick = openMoreMenu
            )
        }
    }
}

@Composable
private fun CollectionListRow(
    artworkVideoId: String?,
    artworkUrl: String?,
    title: String,
    subtitle: String,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector,
    isCircular: Boolean,
    isPinned: Boolean = false,
    isDownloading: Boolean,
    downloadPercent: Int,
    hasOfflineTracks: Boolean,
    onClick: () -> Unit,
    onLongClick: (androidx.compose.ui.geometry.Rect?) -> Unit,
    onMoreClick: (androidx.compose.ui.geometry.Rect?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val rowBoundsHolder = remember { BoundsHolder() }
    val moreAnchorHolder = remember { BoundsHolder() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = { onLongClick(rowBoundsHolder.value) },
                onClick = onClick
            )
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = artworkVideoId,
            thumbnailUrl = artworkUrl,
            contentDescription = title,
            cornerRadius = if (isCircular) 26.dp else 6.dp,
            targetSizePx = 256,
            placeholderIcon = placeholderIcon,
            modifier = Modifier
                .size(52.dp)
                .then(if (isCircular) Modifier.clip(CircleShape) else Modifier)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank() || isPinned) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPinned) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.KeepFilled,
                            contentDescription = "Pinned",
                            tint = cs.primary,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(14.dp)
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (isDownloading) {
            CircularProgressIndicator(
                progress = { (downloadPercent / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(18.dp),
                strokeWidth = 2.dp,
                color = cs.primary,
                trackColor = cs.surfaceContainerHighest
            )
        } else if (hasOfflineTracks) {
            Icon(
                imageVector = MaterialSymbolsRounded.DownloadDone,
                contentDescription = strings.labelOffline,
                tint = cs.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(17.dp)
            )
        }
        IconButton(
            onClick = { onMoreClick(moreAnchorHolder.value) },
            modifier = Modifier
                .size(32.dp)
                .onGloballyPositioned { moreAnchorHolder.value = it.boundsInWindow() }
        ) {
            Icon(
                imageVector = MaterialSymbolsRounded.MoreVert,
                contentDescription = strings.actionMore,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    isLocalFilesPlaylist: Boolean = false,
    onDismiss: () -> Unit,
    onCreate: (title: String, description: String, privacyStatus: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var privacyStatus by remember { mutableStateOf("PRIVATE") }

    OpaqueModalDialog(
        title = if (isLocalFilesPlaylist) {
            "${strings.actionNewPlaylist} (${strings.tabLocalFiles})"
        } else {
            strings.actionNewPlaylist
        },
        onDismissRequest = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text(strings.labelPlaylist) },
                    colors = opaqueDialogTextFieldColors(),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    maxLines = 2,
                    label = { Text(strings.artistAbout) },
                    colors = opaqueDialogTextFieldColors(),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isLocalFilesPlaylist) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.playlistPrivacyTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant
                        )
                        val privacyOptions = listOf(
                            Triple("PRIVATE", strings.playlistPrivacyPrivate, MaterialSymbolsRounded.Lock),
                            Triple("UNLISTED", strings.playlistPrivacyUnlisted, MaterialSymbolsRounded.Link),
                            Triple("PUBLIC", strings.playlistPrivacyPublic, MaterialSymbolsRounded.Language)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            privacyOptions.forEach { (code, label, icon) ->
                                val selected = privacyStatus == code
                                val pillShape = RoundedCornerShape(12.dp)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(pillShape)
                                        .background(
                                            if (selected) {
                                                cs.primaryContainer
                                            } else {
                                                cs.surfaceContainerHighest.copy(alpha = 0.65f)
                                            },
                                            pillShape
                                        )
                                        .border(
                                            width = if (selected) 1.dp else 0.75.dp,
                                            color = if (selected) {
                                                cs.primary.copy(alpha = 0.65f)
                                            } else {
                                                cs.outlineVariant.copy(alpha = 0.45f)
                                            },
                                            shape = pillShape
                                        )
                                        .clickable { privacyStatus = code }
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        actions = {
            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                onClick = onDismiss,
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) {
                Text(strings.actionCancel, style = MaterialTheme.typography.labelLarge)
            }
            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                enabled = title.trim().isNotEmpty(),
                primary = true,
                onClick = { onCreate(title.trim(), description.trim(), privacyStatus) },
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) {
                Text(
                    strings.actionCreate,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
