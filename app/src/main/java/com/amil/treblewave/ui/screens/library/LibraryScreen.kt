package com.amil.treblewave.ui.screens.library

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.pressableClickable
import com.amil.treblewave.ui.motion.sharedArtworkElement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.local.entity.PlaylistTrackCrossRef
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.ExplicitBadge
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.components.opaqueDialogTextFieldColors
import com.amil.treblewave.ui.components.pressableLongClickable
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onNavigateToAccount: () -> Unit,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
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

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }

    val songsListState = rememberLazyListState()
    val downloadsListState = rememberLazyListState()
    val downloadedCollectionsListState = rememberLazyListState()
    val playlistsListState = rememberLazyListState()
    val albumsListState = rememberLazyListState()
    val artistsListState = rememberLazyListState()
    val localFilesListState = rememberLazyListState()

    LaunchedEffect(retapTrigger) {
        if (retapTrigger > 0) {
            when (uiState.selectedTab) {
                LibraryTab.DOWNLOADS -> when (uiState.selectedDownloadsSubView) {
                    DownloadsSubView.ALL_SONGS,
                    DownloadsSubView.CACHED_SONGS -> downloadsListState.animateScrollToItem(0)
                    DownloadsSubView.PLAYLISTS,
                    DownloadsSubView.ALBUMS -> downloadedCollectionsListState.animateScrollToItem(0)
                }
                LibraryTab.PLAYLISTS -> playlistsListState.animateScrollToItem(0)
                LibraryTab.SONGS -> songsListState.animateScrollToItem(0)
                LibraryTab.ALBUMS -> albumsListState.animateScrollToItem(0)
                LibraryTab.ARTISTS -> artistsListState.animateScrollToItem(0)
                LibraryTab.LOCAL_FILES -> localFilesListState.animateScrollToItem(0)
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { title, description ->
                showCreatePlaylistDialog = false
                viewModel.createPlaylist(title, description)
            }
        )
    }

    playlistToRename?.let { target ->
        RenamePlaylistDialog(
            playlist = target,
            onDismiss = { playlistToRename = null },
            onRename = { newTitle ->
                playlistToRename = null
                viewModel.renamePlaylist(target, newTitle)
            }
        )
    }

    playlistToDelete?.let { target ->
        DeletePlaylistConfirmDialog(
            playlist = target,
            onDismiss = { playlistToDelete = null },
            onConfirmDelete = {
                playlistToDelete = null
                viewModel.deletePlaylist(target)
            }
        )
    }

    val reducedMotion = LocalReducedMotion.current

    AnimatedContent(
        targetState = uiState.activeDetail,
        contentKey = { detail ->
            when (detail) {
                is com.amil.treblewave.ui.screens.search.SearchDetailDestination.Album ->
                    "lib_album_${detail.albumItem.playlistId}"
                is com.amil.treblewave.ui.screens.search.SearchDetailDestination.Artist ->
                    "lib_artist_${detail.artistItem.artistId}"
                null -> "lib_main"
            }
        },
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
            } else if (targetState != null) {
                (fadeIn(tween(TrebleMotion.DETAIL_FADE_MS)) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = TrebleMotion.spatialDefault(false)
                )).togetherWith(
                    fadeOut(tween(TrebleMotion.DETAIL_FADE_MS - 40)) + scaleOut(
                        targetScale = 0.98f,
                        animationSpec = TrebleMotion.spatialFast(false)
                    )
                )
            } else {
                (fadeIn(tween(TrebleMotion.DETAIL_FADE_MS)) + scaleIn(
                    initialScale = 0.98f,
                    animationSpec = TrebleMotion.spatialDefault(false)
                )).togetherWith(
                    fadeOut(tween(TrebleMotion.DETAIL_FADE_MS - 30)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = TrebleMotion.spatialFast(false)
                    )
                )
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "library_detail_transition"
    ) { activeDetail ->
        val animatedVisibilityScope = this
        when (activeDetail) {
            is com.amil.treblewave.ui.screens.search.SearchDetailDestination.Album -> {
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
                        isExplicit = page.isExplicit
                    )
                } ?: selectedPlaylist

                val rawPid = selectedPlaylist.playlistId
                val isEditableUserPlaylist = isPlaylist &&
                    !rawPid.startsWith("RDCLAK5uy_") &&
                    !rawPid.startsWith("RDTMAK5uy_") &&
                    !rawPid.startsWith("RDEM") &&
                    !rawPid.startsWith("OLAK5uy_") &&
                    rawPid != "LM" &&
                    rawPid != "VLLM"
                val ownerDisplayName = (authState as? AuthState.SignedIn)
                    ?.accountName
                    ?.substringBefore(" (")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }

                AlbumDetailPage(
                    albumPage = activeDetail.page,
                    isLoading = activeDetail.isLoading,
                    errorMessage = activeDetail.errorMessage,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    onBack = viewModel::navigateBackFromDetail,
                    onRetry = viewModel::retryActiveAlbum,
                    onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                    onPlayAll = { tracks ->
                        tracks.firstOrNull()?.let { first ->
                            viewModel.playTrack(first, tracks)
                        }
                    },
                    onShuffleAll = viewModel::shuffleTracks,
                    onDownloadAll = viewModel::downloadAll,
                    onDeleteDownloadedCollection = viewModel::deleteDownloadedCollection,
                    onToggleLike = viewModel::toggleLike,
                    onToggleDownload = viewModel::toggleDownload,
                    onArtistClick = viewModel::openArtist,
                    onAlbumClick = viewModel::openPlaylist,
                    isSaved = isSavedAlbum,
                    onToggleSaveAlbum = if (!isPlaylist) {
                        { viewModel.toggleSaveAlbum(currentAlbumItem, activeDetail.page) }
                    } else {
                        null
                    },
                    onRenamePlaylist = if (isEditableUserPlaylist) {
                        { newTitle -> viewModel.renamePlaylist(selectedPlaylist, newTitle) }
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
                    suggestedSongsToAdd = if (isEditableUserPlaylist) likedTracks else emptyList(),
                    sharedArtworkKey = "artwork_${selectedPlaylist.playlistId}",
                    animatedVisibilityScope = animatedVisibilityScope,
                    modifier = Modifier.fillMaxSize()
                )
            }

            is com.amil.treblewave.ui.screens.search.SearchDetailDestination.Artist -> {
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
                    onPlayTopSongs = { tracks ->
                        tracks.firstOrNull()?.let { first -> viewModel.playTrack(first, tracks) }
                    },
                    onShuffleTopSongs = viewModel::shuffleTracks,
                    onStartArtistRadio = viewModel::startRadio,
                    isSubscribed = isSubscribed,
                    onToggleSubscribe = { viewModel.toggleSubscribeArtist(currentArtistItem) },
                    onAlbumClick = viewModel::openPlaylist,
                    onToggleLike = viewModel::toggleLike,
                    onToggleDownload = viewModel::toggleDownload,
                    sharedArtworkKey = "artwork_${selectedArtist.artistId}",
                    animatedVisibilityScope = animatedVisibilityScope,
                    modifier = Modifier.fillMaxSize()
                )
            }

            null -> {

    val rawPlaylists = allPlaylists.filter {
        !it.isAlbum &&
            !it.playlistId.startsWith("MPREb_") &&
            !it.playlistId.startsWith("OLAK5uy_")
    }
    val rawAlbums = allPlaylists.filter {
        it.isAlbum &&
            !it.playlistId.startsWith("VL") &&
            !it.playlistId.startsWith("PL") &&
            !it.playlistId.startsWith("RDCLAK5uy_") &&
            !it.playlistId.startsWith("LOCAL_PL_")
    }

    val sortOrder = uiState.selectedSortOrder
    val recentRankMap = remember(recentVideoIds) {
        recentVideoIds.mapIndexed { idx, vid -> vid to idx }.toMap()
    }
    val crossRefCounts = remember(playlistTrackCrossRefs) {
        playlistTrackCrossRefs.groupingBy { it.playlistId }.eachCount()
    }

    fun sortPlaylistsOrAlbums(list: List<Playlist>): List<Playlist> {
        return when (sortOrder) {
            LibrarySortOrder.RECENTLY_ADDED -> list
            LibrarySortOrder.LAST_LISTENED -> list.sortedWith(
                compareByDescending<Playlist> { pl ->
                    playlistLastListened[pl.playlistId]
                        ?: playlistLastListened[pl.playlistId.removePrefix("VL")]
                        ?: 0L
                }
            )
            LibrarySortOrder.NAME_ASC -> list.sortedBy { it.title.lowercase() }
            LibrarySortOrder.NAME_DESC -> list.sortedByDescending { it.title.lowercase() }
            LibrarySortOrder.MOST_TRACKS -> list.sortedByDescending { pl ->
                pl.trackCount
                    ?: crossRefCounts[pl.playlistId]
                    ?: crossRefCounts[pl.playlistId.removePrefix("VL")]
                    ?: 0
            }
        }
    }

    fun sortTracks(list: List<Track>): List<Track> {
        return when (sortOrder) {
            LibrarySortOrder.RECENTLY_ADDED -> list
            LibrarySortOrder.LAST_LISTENED -> list.sortedBy { recentRankMap[it.videoId] ?: Int.MAX_VALUE }
            LibrarySortOrder.NAME_ASC -> list.sortedBy { it.title.lowercase() }
            LibrarySortOrder.NAME_DESC -> list.sortedByDescending { it.title.lowercase() }
            LibrarySortOrder.MOST_TRACKS -> list.sortedWith(
                compareBy<Track> { it.cleanArtist.lowercase() }.thenBy { it.title.lowercase() }
            )
        }
    }

    val playlists = remember(rawPlaylists, sortOrder, playlistLastListened, crossRefCounts) {
        sortPlaylistsOrAlbums(rawPlaylists)
    }
    val albums = remember(rawAlbums, sortOrder, playlistLastListened, crossRefCounts) {
        sortPlaylistsOrAlbums(rawAlbums)
    }
    val sortedLikedTracks = remember(likedTracks, sortOrder, recentRankMap) {
        sortTracks(likedTracks)
    }
    val sortedDownloadedTracks = remember(downloadedTracks, sortOrder, recentRankMap) {
        sortTracks(downloadedTracks)
    }
    val sortedLocalFiles = remember(uiState.localAudioTracks, sortOrder, recentRankMap) {
        sortTracks(uiState.localAudioTracks)
    }
    val sortedArtists = remember(subscribedArtists, sortOrder) {
        when (sortOrder) {
            LibrarySortOrder.NAME_ASC -> subscribedArtists.sortedBy { it.name.lowercase() }
            LibrarySortOrder.NAME_DESC -> subscribedArtists.sortedByDescending { it.name.lowercase() }
            else -> subscribedArtists
        }
    }

    val context = LocalContext.current
    var showSortMenu by remember { mutableStateOf(false) }

    val sortOptionLabel: (LibrarySortOrder) -> String = { option ->
        val isTrackTab = uiState.selectedTab == LibraryTab.SONGS ||
            uiState.selectedTab == LibraryTab.DOWNLOADS ||
            uiState.selectedTab == LibraryTab.LOCAL_FILES
        when (option) {
            LibrarySortOrder.RECENTLY_ADDED -> strings.sortRecentlyAdded
            LibrarySortOrder.LAST_LISTENED -> strings.sortLastListened
            LibrarySortOrder.NAME_ASC -> strings.sortNameAsc
            LibrarySortOrder.NAME_DESC -> strings.sortNameDesc
            LibrarySortOrder.MOST_TRACKS -> if (isTrackTab) strings.sortArtistAsc else strings.sortMostSongs
        }
    }

    val activeTabItemCount = when (uiState.selectedTab) {
        LibraryTab.DOWNLOADS -> when (uiState.selectedDownloadsSubView) {
            DownloadsSubView.ALL_SONGS -> sortedDownloadedTracks.size
            DownloadsSubView.PLAYLISTS -> playlists.size
            DownloadsSubView.ALBUMS -> albums.size
            DownloadsSubView.CACHED_SONGS -> cachedTracks.size
        }
        LibraryTab.PLAYLISTS -> playlists.size
        LibraryTab.SONGS -> sortedLikedTracks.size
        LibraryTab.ALBUMS -> albums.size
        LibraryTab.ARTISTS -> sortedArtists.size
        LibraryTab.LOCAL_FILES -> sortedLocalFiles.size
    }

    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Clean top app bar (full-width username + sync/sign-in action only so display name never clips)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (authState !is AuthState.SignedIn) {
                FilledTonalButton(
                    onClick = onNavigateToAccount,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = strings.actionSignInWithGoogle,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Official M3 scrollable FilterChip row for primary Library tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryTab.entries.forEach { tab ->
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
                    onClick = { viewModel.selectTab(tab) },
                    label = {
                        Text(
                            text = tabTitle,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        }
                    } else null,
                    shape = MaterialTheme.shapes.small,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = cs.surfaceContainerLow,
                        labelColor = cs.onSurfaceVariant,
                        selectedContainerColor = cs.secondaryContainer,
                        selectedLabelColor = cs.onSecondaryContainer,
                        selectedLeadingIconColor = cs.onSecondaryContainer
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = cs.outlineVariant.copy(alpha = 0.55f),
                        selectedBorderColor = Color.Transparent
                    )
                )
            }
        }

        // Dedicated compact sort subheader row below FilterChips so username never truncates
        if (activeTabItemCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Box {
                    Surface(
                        onClick = { showSortMenu = true },
                        shape = RoundedCornerShape(50),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Sort,
                                contentDescription = "Sort library",
                                tint = cs.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = sortOptionLabel(sortOrder),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = MaterialSymbolsRounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        containerColor = cs.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.large
                    ) {
                        LibrarySortOrder.entries.forEach { option ->
                            val isActive = option == sortOrder
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = sortOptionLabel(option),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isActive) cs.primary else cs.onSurface
                                    )
                                },
                                trailingIcon = if (isActive) {
                                    {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Check,
                                            contentDescription = "Selected",
                                            tint = cs.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    showSortMenu = false
                                    viewModel.selectSortOrder(option)
                                }
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            color = cs.outlineVariant.copy(alpha = 0.4f),
            thickness = 1.dp
        )

        val pullRefreshState = rememberPullToRefreshState()

        PullToRefreshBox(
            isRefreshing = uiState.isSyncing || (uiState.selectedTab == LibraryTab.LOCAL_FILES && uiState.isScanningLocalFiles),
            onRefresh = {
                if (uiState.selectedTab == LibraryTab.LOCAL_FILES) {
                    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_AUDIO
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.scanLocalAudioFiles(context)
                    }
                } else if (authState is AuthState.SignedIn) {
                    viewModel.syncLibrary()
                }
            },
            state = pullRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = uiState.isSyncing || (uiState.selectedTab == LibraryTab.LOCAL_FILES && uiState.isScanningLocalFiles),
                    containerColor = cs.surfaceContainerHigh,
                    color = cs.primary,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when (uiState.selectedTab) {
                LibraryTab.DOWNLOADS -> {
                    OrganizedDownloadsSection(
                        selectedSubView = uiState.selectedDownloadsSubView,
                        onSelectSubView = viewModel::selectDownloadsSubView,
                        downloadedTracks = sortedDownloadedTracks,
                        cachedTracks = cachedTracks,
                        playlists = playlists,
                        albums = albums,
                        crossRefs = playlistTrackCrossRefs,
                        currentPlayingVideoId = currentPlayingVideoId,
                        downloadProgressMap = downloadProgressMap,
                        songsListState = downloadsListState,
                        collectionsListState = downloadedCollectionsListState,
                        onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                        onShuffleAll = viewModel::shuffleTracks,
                        onOpenDownloadedCollection = { collection, tracks ->
                            viewModel.openVirtualDownloadPlaylist(collection, tracks)
                        },
                        onDeleteDownloadedCollection = viewModel::deleteDownloadedCollection,
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload
                    )
                }

                LibraryTab.PLAYLISTS -> {
                    PlaylistsList(
                        items = playlists,
                        isPlaylistsTab = true,
                        downloadedTracks = downloadedTracks,
                        crossRefs = playlistTrackCrossRefs,
                        downloadProgressMap = downloadProgressMap,
                        listState = playlistsListState,
                        emptyMessage = if (authState is AuthState.SignedIn) {
                            "No saved playlists found. Tap '+ New Playlist' above or pull down to sync from YouTube Music."
                        } else {
                            "Tap '+ New Playlist' above to create a playlist or sign in to sync your YouTube Music playlists."
                        },
                        onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                        onPlaylistClick = viewModel::openPlaylist,
                        onRenamePlaylistClick = { playlistToRename = it },
                        onDeletePlaylistClick = { playlistToDelete = it },
                        onDeleteDownloadedCollection = viewModel::deleteDownloadedCollection,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                }

                LibraryTab.SONGS -> {
                    LikedSongsList(
                        tracks = sortedLikedTracks,
                        currentPlayingVideoId = currentPlayingVideoId,
                        downloadProgressMap = downloadProgressMap,
                        listState = songsListState,
                        onTrackClick = { track -> viewModel.playTrack(track, sortedLikedTracks) },
                        onShuffleAll = { viewModel.shuffleTracks(sortedLikedTracks) },
                        onDownloadAll = { viewModel.downloadAll(sortedLikedTracks) },
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload
                    )
                }

                LibraryTab.ALBUMS -> {
                    PlaylistsList(
                        items = albums,
                        isPlaylistsTab = false,
                        downloadedTracks = downloadedTracks,
                        crossRefs = playlistTrackCrossRefs,
                        downloadProgressMap = downloadProgressMap,
                        listState = albumsListState,
                        emptyMessage = if (authState is AuthState.SignedIn) {
                            "No saved albums found. Tap 'Save' on any album page or pull down to sync from YouTube Music."
                        } else {
                            "Tap 'Save' on any album page to add it to your library or sign in to sync from YouTube Music."
                        },
                        onCreatePlaylistClick = null,
                        onPlaylistClick = viewModel::openPlaylist,
                        onRenamePlaylistClick = null,
                        onDeletePlaylistClick = { viewModel.toggleSaveAlbum(it) },
                        onDeleteDownloadedCollection = viewModel::deleteDownloadedCollection,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                }

                LibraryTab.ARTISTS -> {
                    SavedArtistsList(
                        artists = sortedArtists,
                        listState = artistsListState,
                        emptyMessage = if (authState is AuthState.SignedIn) {
                            "No subscribed artists yet. Tap 'Subscribe' on any artist page or pull down to sync."
                        } else {
                            "Tap 'Subscribe' on any artist page to save them to your library."
                        },
                        onArtistClick = viewModel::openArtist,
                        onUnsubscribeClick = viewModel::toggleSubscribeArtist,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                }

                LibraryTab.LOCAL_FILES -> {
                    LocalFilesSection(
                        tracks = sortedLocalFiles,
                        isScanning = uiState.isScanningLocalFiles,
                        currentPlayingVideoId = currentPlayingVideoId,
                        listState = localFilesListState,
                        onScanLocalFiles = { viewModel.scanLocalAudioFiles(context) },
                        onTrackClick = { track -> viewModel.playTrack(track, sortedLocalFiles) },
                        onShuffleAll = { viewModel.shuffleTracks(sortedLocalFiles) }
                    )
                }
            }
        }
    }
            }
        }
    }
}

@Composable
private fun LikedSongsList(
    tracks: List<Track>,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    listState: LazyListState,
    onTrackClick: (Track) -> Unit,
    onShuffleAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Favorite,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = strings.emptyLikedSongsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.guestModeSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
    ) {
        item(key = "liked_play_all_header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tracks.size} ${strings.labelLikedUnit}",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant,
                    maxLines = 1
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onDownloadAll,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Download,
                            contentDescription = strings.menuDownload,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    FilledTonalButton(
                        onClick = onShuffleAll,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.actionShuffle,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = { onTrackClick(tracks.first()) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.actionPlayAll,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        }

        items(
            items = tracks,
            key = { "liked_${it.videoId}" },
            contentType = { "track_row" }
        ) { track ->
            val reducedMotion = LocalReducedMotion.current
            TrackListItem(
                track = track,
                isCurrentTrack = currentPlayingVideoId == track.videoId,
                onTrackClick = onTrackClick,
                onToggleLike = onToggleLike,
                onToggleDownload = onToggleDownload,
                downloadProgress = downloadProgressMap[track.videoId],
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(if (reducedMotion) 0 else 170),
                    placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                    fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                )
            )
        }
    }
}

@Composable
private fun OrganizedDownloadsSection(
    selectedSubView: DownloadsSubView,
    onSelectSubView: (DownloadsSubView) -> Unit,
    downloadedTracks: List<Track>,
    cachedTracks: List<Track>,
    playlists: List<Playlist>,
    albums: List<Playlist>,
    crossRefs: List<PlaylistTrackCrossRef>,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    songsListState: LazyListState,
    collectionsListState: LazyListState,
    onTrackClick: (Track, List<Track>) -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onOpenDownloadedCollection: (Playlist, List<Track>) -> Unit,
    onDeleteDownloadedCollection: (List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val downloadedById = remember(downloadedTracks) {
        downloadedTracks.associateBy { it.videoId }
    }

    // Group downloaded tracks by saved Playlists (plus fallback synthesis from crossRefs
    // so downloaded playlists always remain grouped when completely offline)
    val downloadedPlaylistGroups = remember(playlists, albums, crossRefs, downloadedById) {
        val result = mutableListOf<Pair<Playlist, List<Track>>>()
        val seenKeys = mutableSetOf<String>()
        val albumIdKeys = albums.flatMap { listOf(it.playlistId, it.playlistId.removePrefix("VL")) }.toSet()
        val refsByPlaylist = crossRefs.groupBy { it.playlistId }

        for (pl in playlists) {
            val refs = refsByPlaylist[pl.playlistId]
                ?: refsByPlaylist["VL${pl.playlistId}"]
                ?: refsByPlaylist[pl.playlistId.removePrefix("VL")]
                ?: emptyList()
            val tracksInPlaylist = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            if (tracksInPlaylist.isNotEmpty()) {
                result.add(pl to tracksInPlaylist)
                seenKeys.add(pl.playlistId)
                seenKeys.add(pl.playlistId.removePrefix("VL"))
                seenKeys.add("VL${pl.playlistId.removePrefix("VL")}")
            }
        }

        // Safety net: if any downloaded tracks belong to playlist_tracks crossRefs whose parent
        // playlist row was previously cleared while offline, still display them as a downloaded playlist.
        var fallbackIndex = 1
        for ((plId, refs) in refsByPlaylist) {
            val cleanId = plId.removePrefix("VL")
            val isAlbumId = cleanId.startsWith("MPREb_") || cleanId.startsWith("OLAK5uy_") ||
                plId in albumIdKeys || cleanId in albumIdKeys
            if (isAlbumId || plId in seenKeys || cleanId in seenKeys) continue
            val tracksInPlaylist = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            if (tracksInPlaylist.isNotEmpty()) {
                val firstTrack = tracksInPlaylist.first()
                val fallbackPlaylist = Playlist(
                    playlistId = plId,
                    title = "Downloaded Playlist $fallbackIndex",
                    subtitle = "${tracksInPlaylist.size} downloaded",
                    thumbnailUrl = firstTrack.highResThumbnailUrl,
                    trackCount = tracksInPlaylist.size,
                    isAlbum = false,
                    isExplicit = false
                )
                fallbackIndex++
                result.add(fallbackPlaylist to tracksInPlaylist)
                seenKeys.add(plId)
                seenKeys.add(cleanId)
            }
        }
        result
    }

    // Group downloaded tracks by Album (using saved albums + track.album metadata)
    val downloadedAlbumGroups = remember(albums, crossRefs, downloadedTracks, downloadedById) {
        val result = mutableListOf<Pair<Playlist, List<Track>>>()
        val coveredTrackIds = mutableSetOf<String>()
        val refsByPlaylist = crossRefs.groupBy { it.playlistId }

        for (alb in albums) {
            val refs = refsByPlaylist[alb.playlistId].orEmpty()
            val tracksInAlbum = refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
            if (tracksInAlbum.isNotEmpty()) {
                result.add(alb to tracksInAlbum)
                tracksInAlbum.forEach { coveredTrackIds.add(it.videoId) }
            }
        }

        // Group remaining downloaded tracks that have an album name
        val remainingByAlbumName = downloadedTracks
            .filter { it.videoId !in coveredTrackIds && !it.album.isNullOrBlank() }
            .groupBy { it.album!!.trim() }

        for ((albumName, albumTracks) in remainingByAlbumName) {
            val first = albumTracks.first()
            val virtualAlbum = Playlist(
                playlistId = first.albumId ?: "DL_ALBUM_${albumName.lowercase()}",
                title = albumName,
                subtitle = first.artist,
                thumbnailUrl = first.highResThumbnailUrl,
                trackCount = albumTracks.size,
                isAlbum = true,
                isExplicit = albumTracks.any { it.isExplicit }
            )
            result.add(virtualAlbum to albumTracks)
        }
        result
    }

    // Filter cachedTracks to show stream-cached songs that aren't already explicitly downloaded
    val streamCachedOnly = remember(cachedTracks, downloadedById) {
        cachedTracks.filter { it.videoId !in downloadedById }
    }

    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxSize()) {
        // Official M3 Sub-view Filter Chips: All Songs | Playlists | Albums | Cached Songs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DownloadsSubView.entries.forEach { subView ->
                val selected = selectedSubView == subView
                val countBadge = when (subView) {
                    DownloadsSubView.ALL_SONGS -> downloadedTracks.size
                    DownloadsSubView.PLAYLISTS -> downloadedPlaylistGroups.size
                    DownloadsSubView.ALBUMS -> downloadedAlbumGroups.size
                    DownloadsSubView.CACHED_SONGS -> streamCachedOnly.size
                }
                val subLabel = when (subView) {
                    DownloadsSubView.ALL_SONGS -> strings.subViewAllSongs
                    DownloadsSubView.PLAYLISTS -> strings.tabPlaylists
                    DownloadsSubView.ALBUMS -> strings.tabAlbums
                    DownloadsSubView.CACHED_SONGS -> strings.subViewCachedSongs
                }
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSubView(subView) },
                    label = {
                        Text(
                            text = "$subLabel ($countBadge)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    leadingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        }
                    } else null,
                    shape = MaterialTheme.shapes.small,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = cs.surfaceContainerLow,
                        labelColor = cs.onSurfaceVariant,
                        selectedContainerColor = cs.tertiaryContainer,
                        selectedLabelColor = cs.onTertiaryContainer,
                        selectedLeadingIconColor = cs.onTertiaryContainer
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = cs.outlineVariant.copy(alpha = 0.45f),
                        selectedBorderColor = Color.Transparent
                    )
                )
            }
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f), thickness = 1.dp)

        when (selectedSubView) {
            DownloadsSubView.ALL_SONGS -> {
                DownloadedSongsList(
                    tracks = downloadedTracks,
                    isCachedSection = false,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    listState = songsListState,
                    onTrackClick = { track -> onTrackClick(track, downloadedTracks) },
                    onShuffleAll = { onShuffleAll(downloadedTracks) },
                    onToggleLike = onToggleLike,
                    onToggleDownload = onToggleDownload
                )
            }

            DownloadsSubView.PLAYLISTS -> {
                DownloadedCollectionsList(
                    groups = downloadedPlaylistGroups,
                    listState = collectionsListState,
                    emptyTitle = "No downloaded playlists yet",
                    emptySubtitle = "Open any playlist and tap the download button to save its songs for offline listening.",
                    onGroupClick = onOpenDownloadedCollection,
                    onDeleteDownloadedCollection = onDeleteDownloadedCollection
                )
            }

            DownloadsSubView.ALBUMS -> {
                DownloadedCollectionsList(
                    groups = downloadedAlbumGroups,
                    listState = collectionsListState,
                    emptyTitle = "No downloaded albums yet",
                    emptySubtitle = "Download songs from an album or tap the download button on an album header to see it organized here.",
                    onGroupClick = onOpenDownloadedCollection,
                    onDeleteDownloadedCollection = onDeleteDownloadedCollection
                )
            }

            DownloadsSubView.CACHED_SONGS -> {
                DownloadedSongsList(
                    tracks = streamCachedOnly,
                    isCachedSection = true,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    listState = songsListState,
                    onTrackClick = { track -> onTrackClick(track, streamCachedOnly) },
                    onShuffleAll = { onShuffleAll(streamCachedOnly) },
                    onToggleLike = onToggleLike,
                    onToggleDownload = onToggleDownload
                )
            }
        }
    }
}

@Composable
private fun DownloadedCollectionsList(
    groups: List<Pair<Playlist, List<Track>>>,
    listState: LazyListState,
    emptyTitle: String,
    emptySubtitle: String,
    onGroupClick: (Playlist, List<Track>) -> Unit,
    onDeleteDownloadedCollection: (List<Track>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val contextMenu = LocalItemContextMenuHandler.current
    var pendingDeleteGroup by remember { mutableStateOf<Pair<Playlist, List<Track>>?>(null) }

    pendingDeleteGroup?.let { (collection, offlineTracks) ->
        val isAlbum = collection.isAlbum &&
            !collection.playlistId.startsWith("VL") &&
            !collection.playlistId.startsWith("PL") &&
            !collection.playlistId.startsWith("LOCAL_PL_")
        OpaqueModalDialog(
            title = if (isAlbum) strings.menuDeleteDownloadedAlbum else strings.menuDeleteDownloadedPlaylist,
            onDismissRequest = { pendingDeleteGroup = null },
            content = {
                Text(
                    text = "${collection.title} (${offlineTracks.size} ${strings.labelSongsUnit})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                TextButton(onClick = { pendingDeleteGroup = null }) {
                    Text(strings.actionCancel, color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = {
                        pendingDeleteGroup = null
                        onDeleteDownloadedCollection(offlineTracks)
                    }
                ) {
                    Text(
                        text = strings.actionDelete,
                        color = cs.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    if (groups.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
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
                        imageVector = MaterialSymbolsRounded.DownloadDone,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = emptyTitle,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = emptySubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
    ) {
        items(
            items = groups,
            key = { "dl_group_${it.first.playlistId}" },
            contentType = { "dl_collection_row" }
        ) { (collection, offlineTracks) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressableLongClickable(
                        pressedScale = 0.98f,
                        onLongClick = { contextMenu?.onOpenCollectionMenu?.invoke(collection, offlineTracks) },
                        onClick = { onGroupClick(collection, offlineTracks) }
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = offlineTracks.firstOrNull()?.videoId,
                    thumbnailUrl = collection.thumbnailUrl ?: offlineTracks.firstOrNull()?.thumbnailUrl,
                    contentDescription = collection.title,
                    cornerRadius = 12.dp,
                    targetSizePx = 256,
                    placeholderIcon = if (collection.isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${collection.cleanArtistSubtitle} • ${offlineTracks.size} ${strings.labelDownloadedUnit}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { pendingDeleteGroup = collection to offlineTracks },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Delete,
                        contentDescription = if (collection.isAlbum) strings.menuDeleteDownloadedAlbum else strings.menuDeleteDownloadedPlaylist,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = { contextMenu?.onOpenCollectionMenu?.invoke(collection, offlineTracks) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.MoreVert,
                        contentDescription = strings.actionMore,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
        }
    }
}

@Composable
private fun DownloadedSongsList(
    tracks: List<Track>,
    isCachedSection: Boolean,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    listState: LazyListState,
    onTrackClick: (Track) -> Unit,
    onShuffleAll: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    if (tracks.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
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
                        imageVector = if (isCachedSection) MaterialSymbolsRounded.Storage else MaterialSymbolsRounded.DownloadDone,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = strings.emptyDownloadsTitle,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
    ) {
        item(key = "downloads_play_all_header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isCachedSection) {
                        "${tracks.size} ${strings.labelCachedUnit}"
                    } else {
                        "${tracks.size} ${strings.labelDownloadedUnit}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onShuffleAll,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.actionShuffle,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = { onTrackClick(tracks.first()) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.actionPlayAll,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        }

        items(
            items = tracks,
            key = { "download_${if (isCachedSection) "cache" else "dl"}_${it.videoId}" },
            contentType = { "track_row" }
        ) { track ->
            val reducedMotion = LocalReducedMotion.current
            TrackListItem(
                track = track,
                isCurrentTrack = currentPlayingVideoId == track.videoId,
                onTrackClick = onTrackClick,
                onToggleLike = onToggleLike,
                onToggleDownload = onToggleDownload,
                downloadProgress = downloadProgressMap[track.videoId],
                isCachedOffline = isCachedSection,
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(if (reducedMotion) 0 else 170),
                    placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                    fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                )
            )
        }
    }
}

@Composable
private fun PlaylistsList(
    items: List<Playlist>,
    isPlaylistsTab: Boolean,
    downloadedTracks: List<Track>,
    crossRefs: List<PlaylistTrackCrossRef>,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    listState: LazyListState,
    emptyMessage: String,
    onCreatePlaylistClick: (() -> Unit)?,
    onPlaylistClick: (Playlist) -> Unit,
    onRenamePlaylistClick: ((Playlist) -> Unit)?,
    onDeletePlaylistClick: ((Playlist) -> Unit)?,
    onDeleteDownloadedCollection: ((List<Track>) -> Unit)? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val contextMenu = LocalItemContextMenuHandler.current
    val downloadedById = remember(downloadedTracks) {
        downloadedTracks.associateBy { it.videoId }
    }
    val refsByPlaylist = remember(crossRefs) {
        crossRefs.groupBy { it.playlistId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isPlaylistsTab && onCreatePlaylistClick != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${items.size} ${strings.tabPlaylists.lowercase()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onCreatePlaylistClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.actionNewPlaylist,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaylistsTab) MaterialSymbolsRounded.QueueMusic else MaterialSymbolsRounded.Album,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
        ) {
            items(
                items = items,
                key = { it.playlistId },
                contentType = { "collection_row" }
            ) { playlist ->
                var showRowMenu by remember { mutableStateOf(false) }

                val refs = refsByPlaylist[playlist.playlistId]
                    ?: refsByPlaylist["VL${playlist.playlistId}"]
                    ?: refsByPlaylist[playlist.playlistId.removePrefix("VL")]
                    ?: emptyList()

                val downloadedInCollection = remember(refs, downloadedById) {
                    refs.mapNotNull { downloadedById[it.videoId] }.distinctBy { it.videoId }
                }

                var dlCount = 0
                var activeDownloadingCount = 0
                var progressSum = 0f
                for (ref in refs) {
                    val prog = downloadProgressMap[ref.videoId]
                    val state = prog?.state ?: downloadedById[ref.videoId]?.downloadState
                    when (state) {
                        DownloadState.DOWNLOADED -> {
                            dlCount++
                            progressSum += 100f
                        }
                        DownloadState.DOWNLOADING -> {
                            activeDownloadingCount++
                            progressSum += (prog?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                        }
                        else -> Unit
                    }
                }
                val totalKnown = refs.size
                val aggregatePct = if (totalKnown > 0) (progressSum / totalKnown.toFloat()).toInt() else 0

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(if (reducedMotion) 0 else 170),
                            placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                            fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                        )
                        .pressableLongClickable(
                            pressedScale = 0.98f,
                            onLongClick = {
                                contextMenu?.onOpenCollectionMenu?.invoke(
                                    playlist,
                                    downloadedInCollection.takeIf { it.isNotEmpty() }
                                )
                            },
                            onClick = { onPlaylistClick(playlist) }
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(
                            videoId = refs.firstOrNull()?.videoId,
                            thumbnailUrl = playlist.thumbnailUrl,
                            contentDescription = playlist.title,
                            cornerRadius = 12.dp,
                            targetSizePx = 256,
                            placeholderIcon = if (playlist.isAlbum) {
                                MaterialSymbolsRounded.Album
                            } else {
                                MaterialSymbolsRounded.QueueMusic
                            },
                            modifier = Modifier.size(54.dp)
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subText = buildList {
                                add(playlist.cleanArtistSubtitle)
                                when {
                                    activeDownloadingCount > 0 -> add("${strings.labelDownloading.removeSuffix("...")} $aggregatePct%")
                                    dlCount > 0 && totalKnown > 0 && dlCount == totalKnown -> add(strings.labelOffline)
                                    dlCount > 0 -> add("$dlCount ${strings.labelOffline.lowercase()}")
                                }
                            }.joinToString(" • ")

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (playlist.isAlbum && playlist.isExplicit) {
                                    ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                }
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (activeDownloadingCount > 0) {
                            CircularProgressIndicator(
                                progress = { (aggregatePct / 100f).coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(18.dp),
                                strokeWidth = 2.dp,
                                color = cs.primary,
                                trackColor = cs.surfaceContainerHighest
                            )
                        } else if (dlCount > 0) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.DownloadDone,
                                contentDescription = strings.labelOffline,
                                tint = cs.primary,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(17.dp)
                            )
                        }

                        if (onRenamePlaylistClick != null || onDeletePlaylistClick != null || (downloadedInCollection.isNotEmpty() && onDeleteDownloadedCollection != null)) {
                            Box {
                                IconButton(
                                    onClick = { showRowMenu = true },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.MoreVert,
                                        contentDescription = strings.actionMore,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showRowMenu,
                                    onDismissRequest = { showRowMenu = false },
                                    containerColor = cs.surfaceContainerHigh,
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    if (downloadedInCollection.isNotEmpty() && onDeleteDownloadedCollection != null) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (playlist.isAlbum) strings.menuDeleteDownloadedAlbum else strings.menuDeleteDownloadedPlaylist,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = cs.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = MaterialSymbolsRounded.Delete,
                                                    contentDescription = null,
                                                    tint = cs.error
                                                )
                                            },
                                            onClick = {
                                                showRowMenu = false
                                                onDeleteDownloadedCollection(downloadedInCollection)
                                            }
                                        )
                                    }
                                    if (onRenamePlaylistClick != null) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = strings.actionRename,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = cs.onSurface
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = MaterialSymbolsRounded.Edit,
                                                    contentDescription = null,
                                                    tint = cs.onSurfaceVariant
                                                )
                                            },
                                            onClick = {
                                                showRowMenu = false
                                                onRenamePlaylistClick(playlist)
                                            }
                                        )
                                    }
                                    if (onDeletePlaylistClick != null) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (playlist.isAlbum) strings.menuRemoveFromLibrary else strings.actionDelete,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = cs.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = MaterialSymbolsRounded.Delete,
                                                    contentDescription = null,
                                                    tint = cs.error
                                                )
                                            },
                                            onClick = {
                                                showRowMenu = false
                                                onDeletePlaylistClick(playlist)
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Icon(
                                imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
                }
            }
        }
    }
}

@Composable
private fun SavedArtistsList(
    artists: List<ArtistItem>,
    listState: LazyListState,
    emptyMessage: String,
    onArtistClick: (ArtistItem) -> Unit,
    onUnsubscribeClick: (ArtistItem) -> Unit,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val contextMenu = LocalItemContextMenuHandler.current
    if (artists.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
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
                        imageVector = MaterialSymbolsRounded.Person,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
    ) {
        items(
            items = artists,
            key = { "lib_artist_${it.artistId}" },
            contentType = { "artist_row" }
        ) { artist ->
            var showMenu by remember { mutableStateOf(false) }
            val formattedSubs = remember(artist.subtitle, strings.labelArtist) {
                InnerTubeParser.formatSubscriberCount(artist.subtitle) ?: strings.labelArtist
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        fadeInSpec = tween(if (reducedMotion) 0 else 170),
                        placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                        fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                    )
                    .pressableLongClickable(
                        pressedScale = 0.98f,
                        onLongClick = { contextMenu?.onOpenArtistMenu?.invoke(artist) },
                        onClick = { onArtistClick(artist) }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = artist.highResThumbnailUrl,
                        contentDescription = artist.name,
                        cornerRadius = 27.dp,
                        targetSizePx = 256,
                        placeholderIcon = MaterialSymbolsRounded.Person,
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formattedSubs,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.MoreVert,
                                contentDescription = strings.actionMore,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = cs.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.large
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = strings.actionUnsubscribe,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Delete,
                                        contentDescription = null,
                                        tint = cs.error
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onUnsubscribeClick(artist)
                                }
                            )
                        }
                    }
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, description: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    OpaqueModalDialog(
        title = strings.actionNewPlaylist,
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
            }
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text(strings.actionCancel, color = cs.onSurfaceVariant)
            }
            TextButton(
                enabled = title.trim().isNotEmpty(),
                onClick = { onCreate(title.trim(), description.trim()) }
            ) {
                Text(strings.actionCreate, color = cs.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun RenamePlaylistDialog(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    var title by remember(playlist.title) { mutableStateOf(playlist.title) }
    OpaqueModalDialog(
        title = strings.actionRename,
        onDismissRequest = onDismiss,
        content = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text(strings.labelPlaylist) },
                colors = opaqueDialogTextFieldColors(),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text(strings.actionCancel, color = cs.onSurfaceVariant)
            }
            TextButton(
                enabled = title.trim().isNotEmpty(),
                onClick = { onRename(title.trim()) }
            ) {
                Text(strings.actionSave, color = cs.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun DeletePlaylistConfirmDialog(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    OpaqueModalDialog(
        title = "${strings.actionDelete}?",
        onDismissRequest = onDismiss,
        content = {
            Text(
                text = "\"${playlist.title}\"",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text(strings.actionCancel, color = cs.onSurfaceVariant)
            }
            TextButton(onClick = onConfirmDelete) {
                Text(strings.actionDelete, color = cs.error, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun LocalFilesSection(
    tracks: List<Track>,
    isScanning: Boolean,
    currentPlayingVideoId: String?,
    listState: LazyListState,
    onScanLocalFiles: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onShuffleAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasTriggeredInitialScan by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            hasTriggeredInitialScan = true
            onScanLocalFiles()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && !hasTriggeredInitialScan && tracks.isEmpty() && !isScanning) {
            hasTriggeredInitialScan = true
            onScanLocalFiles()
        }
    }

    if (!hasPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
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
                Button(onClick = { permissionLauncher.launch(audioPermission) }) {
                    Text(
                        text = strings.actionAllowAudioAccess,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        return
    }

    if (isScanning && tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    color = cs.primary,
                    strokeWidth = 2.5.dp
                )
            }
        }
        return
    }

    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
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
                    text = strings.emptyLocalFilesTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                FilledTonalButton(onClick = onScanLocalFiles) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.actionRescan,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
    ) {
        item(key = "local_files_header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${tracks.size} ${strings.labelLocalFilesUnit}",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1
                    )
                    FilledTonalButton(
                        onClick = onScanLocalFiles,
                        enabled = !isScanning,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Refresh,
                            contentDescription = strings.actionRescan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.actionRescan,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onTrackClick(tracks.first()) },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.actionPlayAll,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    FilledTonalButton(
                        onClick = onShuffleAll,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.actionShuffle,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        }

        items(
            items = tracks,
            key = { "local_${it.videoId}" },
            contentType = { "track_row" }
        ) { track ->
            val reducedMotion = LocalReducedMotion.current
            TrackListItem(
                track = track,
                isCurrentTrack = currentPlayingVideoId == track.videoId,
                onTrackClick = onTrackClick,
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(if (reducedMotion) 0 else 170),
                    placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                    fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                )
            )
        }
    }
}


