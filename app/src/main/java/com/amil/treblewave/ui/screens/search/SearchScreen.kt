package com.amil.treblewave.ui.screens.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.SearchTopResult
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.ExplicitBadge
import com.amil.treblewave.ui.components.FullDiscographyView
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.LocalTrackActionHandler
import com.amil.treblewave.ui.components.SwipeableTrackRow
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.components.pressableLongClickable
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.iosElasticOverscroll
import com.amil.treblewave.ui.motion.pressableClickable
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassBackdropState
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.horizontalEdgeFade
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState

private const val INITIAL_SECTION_LIMIT = 5

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val currentPlayingVideoId by viewModel.currentPlayingVideoId.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
    val recentSearchesListState = rememberLazyListState()
    val filterResultListStates = SearchFilter.entries.associateWith { filter ->
        androidx.compose.runtime.key("search_results_${filter.name}") { rememberLazyListState() }
    }
    val resultsListState = filterResultListStates.getValue(uiState.selectedFilter)

    // Double-tapping the active Search bottom nav button automatically focuses the search bar & shows keyboard
    var lastHandledRetap by remember { mutableIntStateOf(retapTrigger) }
    LaunchedEffect(retapTrigger) {
        if (retapTrigger > lastHandledRetap) {
            lastHandledRetap = retapTrigger
            kotlinx.coroutines.delay(60L)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    AnimatedContent(
        targetState = uiState.activeDetail,
        contentKey = { detail ->
            when (detail) {
                is SearchDetailDestination.Artist -> "search_artist_${detail.artistItem.artistId}"
                is SearchDetailDestination.Album -> "search_album_${detail.albumItem.playlistId}"
                is SearchDetailDestination.Discography ->
                    "search_disco_${detail.artistName}_${detail.request.title}_${detail.request.browseId}"
                null -> "search_main"
            }
        },
        transitionSpec = {
            if (reducedMotion) {
                androidx.compose.animation.ContentTransform(
                    targetContentEnter = fadeIn(tween(0)),
                    initialContentExit = fadeOut(tween(0))
                )
            } else {
                val targetIsDisco = targetState is SearchDetailDestination.Discography
                val initialIsDisco = initialState is SearchDetailDestination.Discography
                val isPushing = (targetState != null && initialState == null) ||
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
        label = "search_detail_transition"
    ) { activeDetail ->
        val animatedVisibilityScope = this
        when (activeDetail) {
            is SearchDetailDestination.Artist -> {
                val isSubscribed = subscribedArtists.any { it.artistId == activeDetail.artistItem.artistId }
                val currentArtistItem = activeDetail.page?.let { page ->
                    activeDetail.artistItem.copy(
                        name = page.name,
                        subtitle = page.subscriberCountText ?: activeDetail.artistItem.subtitle,
                        thumbnailUrl = page.bannerUrl ?: activeDetail.artistItem.thumbnailUrl
                    )
                } ?: activeDetail.artistItem
                val artistId = activeDetail.artistItem.artistId
                ArtistDetailPage(
                    artistPage = activeDetail.page,
                    isLoading = activeDetail.isLoading,
                    errorMessage = activeDetail.errorMessage,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    onBack = viewModel::navigateBackFromDetail,
                    onRetry = viewModel::retryActiveArtist,
                    onTrackClick = { track, queue -> viewModel.onTrackSelected(track, queue) },
                    onPlayTopSongs = viewModel::playAllTracks,
                    onShuffleTopSongs = viewModel::shuffleAllTracks,
                    onStartArtistRadio = viewModel::startRadio,
                    isSubscribed = isSubscribed,
                    onToggleSubscribe = { viewModel.toggleSubscribeArtist(currentArtistItem) },
                    onAlbumClick = viewModel::openAlbum,
                    onArtistClick = viewModel::openArtist,
                    onOpenFullDiscography = { request ->
                        viewModel.openDiscography(
                            artistName = currentArtistItem.name,
                            request = request
                        )
                    },
                    onToggleLike = viewModel::onToggleLike,
                    onToggleDownload = viewModel::onToggleDownload,
                    sharedArtworkKey = "artwork_$artistId",
                    animatedVisibilityScope = animatedVisibilityScope,
                    initialScrollIndex = activeDetail.savedScrollIndex,
                    initialScrollOffset = activeDetail.savedScrollOffset,
                    onScrollPositionChanged = { idx, off ->
                        viewModel.updateArtistScroll(artistId, idx, off)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            is SearchDetailDestination.Discography -> {
                FullDiscographyView(
                    artistName = activeDetail.artistName,
                    request = activeDetail.request,
                    onClose = viewModel::navigateBackFromDetail,
                    onAlbumClick = viewModel::openAlbum,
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

            is SearchDetailDestination.Album -> {
                val albumId = activeDetail.albumItem.playlistId
                val isSaved = savedPlaylists.any {
                    it.playlistId == albumId || it.playlistId == "VL$albumId" || "VL${it.playlistId}" == albumId
                }
                val isPlaylist = activeDetail.page?.isPlaylist ?: (
                    !activeDetail.albumItem.isAlbum ||
                        albumId.startsWith("VL") ||
                        albumId.startsWith("PL") ||
                        albumId.startsWith("MPSP") ||
                        albumId.startsWith("RDCLAK5uy_") ||
                        albumId.startsWith("RDTMAK5uy_") ||
                        albumId.startsWith("RDEM") ||
                        albumId.startsWith("LOCAL_PL_")
                    )
                val isEditableUserPlaylist = isPlaylist && isSaved &&
                    !albumId.startsWith("MPSP") &&
                    !albumId.startsWith("RDCLAK5uy_") &&
                    !albumId.startsWith("RDTMAK5uy_") &&
                    !albumId.startsWith("RDEM") &&
                    !albumId.startsWith("OLAK5uy_") &&
                    albumId != "LM" &&
                    albumId != "VLLM"
                val currentAlbumItem = activeDetail.page?.let { page ->
                    activeDetail.albumItem.copy(
                        title = page.title,
                        subtitle = page.yearOrSubtitle?.takeIf { it.isNotBlank() } ?: page.artistName,
                        thumbnailUrl = page.thumbnailUrl ?: activeDetail.albumItem.thumbnailUrl,
                        trackCount = page.tracks.size.takeIf { it > 0 } ?: activeDetail.albumItem.trackCount,
                        isAlbum = !page.isPlaylist,
                        isExplicit = page.isExplicit
                    )
                } ?: activeDetail.albumItem
                AlbumDetailPage(
                    albumPage = activeDetail.page,
                    isLoading = activeDetail.isLoading,
                    errorMessage = activeDetail.errorMessage,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    onBack = viewModel::navigateBackFromDetail,
                    onRetry = viewModel::retryActiveAlbum,
                    onTrackClick = { track, queue -> viewModel.onTrackSelected(track, queue) },
                    onPlayAll = viewModel::playAllTracks,
                    onShuffleAll = viewModel::shuffleAllTracks,
                    onDownloadAll = viewModel::onDownloadAll,
                    onDeleteDownloadedCollection = viewModel::onDeleteDownloadedCollection,
                    onToggleLike = viewModel::onToggleLike,
                    onToggleDownload = viewModel::onToggleDownload,
                    onArtistClick = viewModel::openArtist,
                    onAlbumClick = viewModel::openAlbum,
                    isSaved = isSaved,
                    onToggleSaveAlbum = { viewModel.toggleSaveAlbum(currentAlbumItem, activeDetail.page) },
                    onRemoveTrackFromPlaylist = if (isEditableUserPlaylist) {
                        { track -> viewModel.removeTrackFromSelectedPlaylist(track) }
                    } else {
                        null
                    },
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
                    sharedArtworkKey = "artwork_$albumId",
                    animatedVisibilityScope = animatedVisibilityScope,
                    initialScrollIndex = activeDetail.savedScrollIndex,
                    initialScrollOffset = activeDetail.savedScrollOffset,
                    onScrollPositionChanged = { idx, off ->
                        viewModel.updateAlbumScroll(albumId, idx, off)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            null -> {
                val cs = MaterialTheme.colorScheme
                val isDarkTheme = LocalIsDarkTheme.current
                val liquidGlass = LocalLiquidGlassEnabled.current
                val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
                val searchBackdrop = rememberLiquidGlassBackdropState()
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val searchBarClearanceDp = statusBarTop + 76.dp

                val filterChipScrollState = rememberScrollState()
                val filterChipsRow: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalEdgeFade(filterChipScrollState)
                            .horizontalScroll(filterChipScrollState)
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SearchFilter.entries.forEach { filter ->
                            val isSelected = uiState.selectedFilter == filter
                            val filterLabel = when (filter) {
                                SearchFilter.ALL -> strings.filterAll
                                SearchFilter.SONGS -> strings.filterSongs
                                SearchFilter.ARTISTS -> strings.filterArtists
                                SearchFilter.ALBUMS -> strings.filterAlbums
                                SearchFilter.COMMUNITY_PLAYLISTS -> strings.filterCommunityPlaylists
                                SearchFilter.FEATURED_PLAYLISTS -> strings.filterFeaturedPlaylists
                                SearchFilter.VIDEOS -> strings.filterVideos
                                SearchFilter.PODCASTS -> strings.filterPodcasts
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.onFilterSelected(filter)
                                },
                                label = {
                                    Text(
                                        text = filterLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = if (liquidGlass) {
                                        LiquidGlassStyle.chipFill(cs, isDarkTheme, selected = false)
                                    } else {
                                        cs.surfaceContainerLow
                                    },
                                    labelColor = cs.onSurfaceVariant,
                                    selectedContainerColor = if (liquidGlass) {
                                        LiquidGlassStyle.chipFill(cs, isDarkTheme, selected = true)
                                    } else {
                                        cs.primaryContainer
                                    },
                                    selectedLabelColor = cs.onPrimaryContainer
                                ),
                                border = if (liquidGlass) {
                                    LiquidGlassStyle.rimBorder(
                                        isDark = isDarkTheme,
                                        width = 0.9.dp,
                                        strength = if (isSelected) 1.15f else 0.85f
                                    )
                                } else {
                                    FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = cs.outlineVariant,
                                        selectedBorderColor = Color.Transparent
                                    )
                                }
                            )
                        }
                    }
                }

                val floatingSearchHeader: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        // 1. Sticky Floating Pill Search Bar (56dp height; real live optical Liquid Glass when enabled)
                        val searchBarShape = MaterialTheme.shapes.extraLarge
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
                                .height(56.dp)
                                .then(
                                    if (liquidGlass && !isDarkTheme) {
                                        Modifier.shadow(
                                            elevation = 4.dp,
                                            shape = searchBarShape,
                                            clip = false,
                                            ambientColor = Color.Black.copy(alpha = 0.06f),
                                            spotColor = Color.Black.copy(alpha = 0.11f)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (liquidGlass) {
                                        Modifier.liquidGlassPill(
                                            shape = searchBarShape,
                                            fillColor = LiquidGlassStyle.floatingBarFill(cs, isDarkTheme),
                                            isDark = isDarkTheme,
                                            backdrop = searchBackdrop,
                                            cornerRadius = 28.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkTheme)
                                        )
                                    } else {
                                        Modifier
                                            .clip(searchBarShape)
                                            .background(cs.surfaceContainerHigh)
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 16.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Search,
                                    contentDescription = "Search",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Box(modifier = Modifier.weight(1f)) {
                                    if (uiState.query.isEmpty()) {
                                        Text(
                                            text = strings.searchPlaceholder,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = uiState.query,
                                        onValueChange = viewModel::onQueryChange,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                                        cursorBrush = SolidColor(cs.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                viewModel.performSearch(recordInHistory = true, hideSuggestions = true)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                    )
                                }

                                if (uiState.query.isNotEmpty()) {
                                    IconButton(onClick = viewModel::clearQuery) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Close,
                                            contentDescription = "Clear search",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(cs.background)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .captureLiquidGlassBackdrop(
                                searchBackdrop,
                                enabled = liquidGlass || progressiveBlurTopBar
                            )
                    ) {
                        val isResultsListMode = !uiState.query.isBlank() &&
                            !uiState.isLoading &&
                            uiState.errorMessage == null &&
                            !uiState.searchResults.isEmpty
                        if (!isResultsListMode) {
                            Spacer(modifier = Modifier.height(searchBarClearanceDp))
                            filterChipsRow()
                        }

                        when {
            uiState.query.isBlank() -> {
                if (recentSearches.isNotEmpty()) {
                    RecentSearchesList(
                        recentSearches = recentSearches,
                        listState = recentSearchesListState,
                        onRecentClick = { recent ->
                            keyboardController?.hide()
                            viewModel.onRecentSearchSelected(recent)
                        },
                        onFillClick = viewModel::onFillSuggestion,
                        onDeleteClick = viewModel::onRemoveRecentSearch,
                        onClearAllClick = viewModel::onClearAllRecentSearches
                    )
                } else {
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
                            Icon(
                                imageVector = MaterialSymbolsRounded.Search,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = strings.searchEmptyPrompt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = cs.primary)
                }
            }

            uiState.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = cs.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.errorMessage ?: "Error loading search results",
                            color = cs.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = { viewModel.retrySearch() },
                        primary = true,
                        height = 40.dp,
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = strings.actionRetry,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            uiState.searchResults.isEmpty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (uiState.hasSearched) {
                            "${strings.searchNoResults}: \"${uiState.query}\""
                        } else {
                            strings.searchEmptyPrompt
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            else -> {
                val results = uiState.searchResults
                val isAllMode = uiState.selectedFilter == SearchFilter.ALL
                val searchTrackActionHandler = LocalTrackActionHandler.current

                LazyColumn(
                    state = resultsListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .iosElasticOverscroll(),
                    contentPadding = PaddingValues(
                        top = searchBarClearanceDp,
                        bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp
                    )
                ) {
                    item(key = "search_filter_chips", contentType = "filter_chips") {
                        filterChipsRow()
                    }
                    // Section 0: Top Result (musicCardShelfRenderer) in All tab framed in an M3 tonal Card
                    val topResult = results.topResult

                    if (isAllMode && topResult != null) {
                        item(key = "section_header_top_result", contentType = "section_header") {
                            SearchSectionHeader(title = strings.searchTopResult)
                        }
                        item(key = "top_result_card", contentType = "top_result") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(20.dp),
                                color = cs.surfaceContainerLow,
                                tonalElevation = 1.dp
                            ) {
                                Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                    when (topResult) {
                                        is SearchTopResult.TrackResult -> {
                                            SwipeableTrackRow(
                                                itemKey = "search_top_${topResult.track.videoId}",
                                                onSwipeRight = searchTrackActionHandler?.let { handler ->
                                                    { handler.onPlayNext(topResult.track) }
                                                },
                                                onSwipeLeft = searchTrackActionHandler?.let { handler ->
                                                    { handler.onAddToPlaylist(topResult.track) }
                                                }
                                            ) {
                                                TrackListItem(
                                                    track = topResult.track,
                                                    isCurrentTrack = currentPlayingVideoId == topResult.track.videoId,
                                                    onTrackClick = { clicked ->
                                                        keyboardController?.hide()
                                                        val queue = (listOf(clicked) + results.songs).distinctBy { it.videoId }
                                                        viewModel.onTrackSelected(clicked, queue)
                                                    },
                                                    onToggleLike = viewModel::onToggleLike,
                                                    onToggleDownload = viewModel::onToggleDownload,
                                                    downloadProgress = downloadProgressMap[topResult.track.videoId]
                                                )
                                            }
                                        }
                                        is SearchTopResult.ArtistResult -> {
                                            ArtistSearchResultRow(
                                                artist = topResult.artist,
                                                onClick = {
                                                    keyboardController?.hide()
                                                    viewModel.openArtist(topResult.artist)
                                                }
                                            )
                                        }
                                        is SearchTopResult.AlbumResult -> {
                                            AlbumSearchResultRow(
                                                album = topResult.album,
                                                onClick = {
                                                    keyboardController?.hide()
                                                    viewModel.openAlbum(topResult.album)
                                                }
                                            )
                                        }
                                        is SearchTopResult.PlaylistResult -> {
                                            PlaylistSearchResultRow(
                                                playlist = topResult.playlist,
                                                onClick = {
                                                    keyboardController?.hide()
                                                    viewModel.openAlbum(topResult.playlist)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 1: Songs
                    if (results.songs.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.SONGS)
                    ) {
                        item(key = "section_header_songs", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterSongs)
                        }
                        val displayedSongs = if (isAllMode && !uiState.expandedSongs) {
                            results.songs.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.songs
                        }
                        items(
                            items = displayedSongs,
                            key = { "song_${it.videoId}" },
                            contentType = { "track_row" }
                        ) { track ->
                            SwipeableTrackRow(
                                itemKey = "search_song_${track.videoId}",
                                onSwipeRight = searchTrackActionHandler?.let { handler ->
                                    { handler.onPlayNext(track) }
                                },
                                onSwipeLeft = searchTrackActionHandler?.let { handler ->
                                    { handler.onAddToPlaylist(track) }
                                }
                            ) {
                                TrackListItem(
                                    track = track,
                                    isCurrentTrack = currentPlayingVideoId == track.videoId,
                                    onTrackClick = { clicked ->
                                        keyboardController?.hide()
                                        viewModel.onTrackSelected(clicked, results.songs)
                                    },
                                    onToggleLike = viewModel::onToggleLike,
                                    onToggleDownload = viewModel::onToggleDownload,
                                    downloadProgress = downloadProgressMap[track.videoId]
                                )
                            }
                        }
                        if (isAllMode && results.songs.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_songs_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedSongs,
                                    onClick = viewModel::toggleExpandSongs
                                )
                            }
                        }
                    }

                    // Section 2: Artists
                    if (results.artists.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.ARTISTS)
                    ) {
                        item(key = "section_header_artists", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterArtists)
                        }
                        val displayedArtists = if (isAllMode && !uiState.expandedArtists) {
                            results.artists.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.artists
                        }
                        items(
                            items = displayedArtists,
                            key = { "artist_${it.artistId}" },
                            contentType = { "artist_row" }
                        ) { artist ->
                            ArtistSearchResultRow(
                                artist = artist,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openArtist(artist)
                                }
                            )
                        }
                        if (isAllMode && results.artists.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_artists_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedArtists,
                                    onClick = viewModel::toggleExpandArtists
                                )
                            }
                        }
                    }

                    // Section 3: Albums
                    if (results.albums.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.ALBUMS)
                    ) {
                        item(key = "section_header_albums", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterAlbums)
                        }
                        val displayedAlbums = if (isAllMode && !uiState.expandedAlbums) {
                            results.albums.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.albums
                        }
                        items(
                            items = displayedAlbums,
                            key = { "album_${it.playlistId}" },
                            contentType = { "album_row" }
                        ) { album ->
                            AlbumSearchResultRow(
                                album = album,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openAlbum(album)
                                }
                            )
                        }
                        if (isAllMode && results.albums.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_albums_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedAlbums,
                                    onClick = viewModel::toggleExpandAlbums
                                )
                            }
                        }
                    }

                    // Section 4A: Featured playlists (curated by YouTube Music)
                    if (results.featuredPlaylists.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.FEATURED_PLAYLISTS)
                    ) {
                        item(key = "section_header_featured_playlists", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterFeaturedPlaylists)
                        }
                        val displayedFeatured = if (isAllMode && !uiState.expandedFeaturedPlaylists) {
                            results.featuredPlaylists.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.featuredPlaylists
                        }
                        items(
                            items = displayedFeatured,
                            key = { "featured_playlist_${it.playlistId}" },
                            contentType = { "playlist_row" }
                        ) { playlist ->
                            PlaylistSearchResultRow(
                                playlist = playlist,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openAlbum(playlist)
                                }
                            )
                        }
                        if (isAllMode && results.featuredPlaylists.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_featured_playlists_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedFeaturedPlaylists,
                                    onClick = viewModel::toggleExpandFeaturedPlaylists
                                )
                            }
                        }
                    }

                    // Section 4B: Community playlists
                    if (results.playlists.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.COMMUNITY_PLAYLISTS)
                    ) {
                        item(key = "section_header_playlists", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterCommunityPlaylists)
                        }
                        val displayedPlaylists = if (isAllMode && !uiState.expandedPlaylists) {
                            results.playlists.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.playlists
                        }
                        items(
                            items = displayedPlaylists,
                            key = { "playlist_${it.playlistId}" },
                            contentType = { "playlist_row" }
                        ) { playlist ->
                            PlaylistSearchResultRow(
                                playlist = playlist,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openAlbum(playlist)
                                }
                            )
                        }
                        if (isAllMode && results.playlists.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_playlists_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedPlaylists,
                                    onClick = viewModel::toggleExpandPlaylists
                                )
                            }
                        }
                    }

                    // Section 5: Podcasts (Shows + Episodes)
                    if (results.podcasts.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.PODCASTS)
                    ) {
                        item(key = "section_header_podcasts", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterPodcasts)
                        }
                        val displayedPodcasts = if (isAllMode && !uiState.expandedPodcasts) {
                            results.podcasts.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.podcasts
                        }
                        items(
                            items = displayedPodcasts,
                            key = { "podcast_${it.playlistId}" },
                            contentType = { "playlist_row" }
                        ) { podcast ->
                            PlaylistSearchResultRow(
                                playlist = podcast,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openAlbum(podcast)
                                }
                            )
                        }
                        if (isAllMode && results.podcasts.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_podcasts_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedPodcasts,
                                    onClick = viewModel::toggleExpandPodcasts
                                )
                            }
                        }
                    }

                    if (results.podcastEpisodes.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.PODCASTS)
                    ) {
                        item(key = "section_header_podcast_episodes", contentType = "section_header") {
                            SearchSectionHeader(title = strings.labelEpisodes)
                        }
                        val displayedEpisodes = if (isAllMode && !uiState.expandedPodcastEpisodes) {
                            results.podcastEpisodes.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.podcastEpisodes
                        }
                        items(
                            items = displayedEpisodes,
                            key = { "episode_${it.videoId}" },
                            contentType = { "track_row" }
                        ) { episode ->
                            SwipeableTrackRow(
                                itemKey = "search_episode_${episode.videoId}",
                                onSwipeRight = searchTrackActionHandler?.let { handler ->
                                    { handler.onPlayNext(episode) }
                                },
                                onSwipeLeft = searchTrackActionHandler?.let { handler ->
                                    { handler.onAddToPlaylist(episode) }
                                }
                            ) {
                                TrackListItem(
                                    track = episode,
                                    isCurrentTrack = currentPlayingVideoId == episode.videoId,
                                    onTrackClick = { clicked ->
                                        keyboardController?.hide()
                                        viewModel.onTrackSelected(clicked, results.podcastEpisodes)
                                    },
                                    onToggleLike = viewModel::onToggleLike,
                                    onToggleDownload = viewModel::onToggleDownload,
                                    downloadProgress = downloadProgressMap[episode.videoId]
                                )
                            }
                        }
                        if (isAllMode && results.podcastEpisodes.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_episodes_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedPodcastEpisodes,
                                    onClick = viewModel::toggleExpandPodcastEpisodes
                                )
                            }
                        }
                    }

                    // Section 6: Videos (16:9 widescreen thumbnail framing)
                    if (results.videos.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.VIDEOS)
                    ) {
                        item(key = "section_header_videos", contentType = "section_header") {
                            SearchSectionHeader(title = strings.filterVideos)
                        }
                        val displayedVideos = if (isAllMode && !uiState.expandedVideos) {
                            results.videos.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.videos
                        }
                        items(
                            items = displayedVideos,
                            key = { "video_${it.videoId}" },
                            contentType = { "video_row" }
                        ) { video ->
                            val explicitVideo = video.copy(preserveOriginalVideo = true)
                            SwipeableTrackRow(
                                itemKey = "search_video_${video.videoId}",
                                onSwipeRight = searchTrackActionHandler?.let { handler ->
                                    { handler.onPlayNext(explicitVideo) }
                                },
                                onSwipeLeft = searchTrackActionHandler?.let { handler ->
                                    { handler.onAddToPlaylist(explicitVideo) }
                                }
                            ) {
                                VideoSearchResultRow(
                                    track = video,
                                    isCurrentTrack = currentPlayingVideoId == video.videoId,
                                    onClick = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        val explicitVideoQueue = results.videos.map { it.copy(preserveOriginalVideo = true) }
                                        viewModel.onTrackSelected(explicitVideo, explicitVideoQueue)
                                    }
                                )
                            }
                        }
                        if (isAllMode && results.videos.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_videos_button", contentType = "more_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedVideos,
                                    onClick = viewModel::toggleExpandVideos
                                )
                            }
                        }
                    }
                }
            }
        }
                    }

                    val searchDensity = androidx.compose.ui.platform.LocalDensity.current
                    val searchBlurRampPx = with(searchDensity) { 28.dp.toPx() }.coerceAtLeast(1f)
                    val activeBlurListState = if (uiState.query.isBlank()) recentSearchesListState else resultsListState
                    val searchScrollBlur by remember(activeBlurListState, searchBlurRampPx) {
                        androidx.compose.runtime.derivedStateOf {
                            if (activeBlurListState.firstVisibleItemIndex > 0) 1f
                            else (activeBlurListState.firstVisibleItemScrollOffset / searchBlurRampPx).coerceIn(0f, 1f)
                        }
                    }
                    ProgressiveBlurTopBarOverlay(
                        backdrop = searchBackdrop,
                        enabled = progressiveBlurTopBar,
                        solidFallbackColor = Color.Transparent,
                        extraFadeHeight = 28.dp,
                        blurRadius = 28.dp,
                        blurStrength = if (progressiveBlurTopBar) searchScrollBlur else 1f,
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        floatingSearchHeader()
                    }

                    // Live Autocomplete Search Suggestions floating below the search bar
                    // with real optical Liquid Glass backdrop refraction matching playlist menus
                    AnimatedVisibility(
                        visible = uiState.showSuggestions && uiState.suggestions.isNotEmpty() && uiState.query.isNotBlank(),
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(110)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = searchBarClearanceDp)
                    ) {
                        LiveSuggestionsPanel(
                            suggestions = uiState.suggestions.take(6),
                            backdrop = searchBackdrop,
                            onSuggestionClick = { suggestion ->
                                keyboardController?.hide()
                                viewModel.onSuggestionSelected(suggestion)
                            },
                            onFillClick = viewModel::onFillSuggestion
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSuggestionsPanel(
    suggestions: List<String>,
    backdrop: LiquidGlassBackdropState,
    onSuggestionClick: (String) -> Unit,
    onFillClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val panelShape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .shadow(
                elevation = if (liquidGlass) (if (isDark) 16.dp else 10.dp) else 6.dp,
                shape = panelShape,
                clip = false,
                ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
            )
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = panelShape,
                        fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                        isDark = isDark,
                        backdrop = backdrop,
                        tier = com.amil.treblewave.ui.theme.LiquidGlassTier.ELEVATED_READABLE,
                        cornerRadius = 20.dp,
                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark)
                    )
                } else {
                    Modifier
                        .clip(panelShape)
                        .background(cs.surfaceContainerHigh)
                }
            )
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            suggestions.forEachIndexed { index, suggestion ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSuggestionClick(suggestion) }
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Search,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onFillClick(suggestion) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.NorthWest,
                            contentDescription = "Fill query",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (index < suggestions.lastIndex) {
                    HorizontalDivider(
                        color = cs.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentSearchesList(
    recentSearches: List<String>,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    onRecentClick: (String) -> Unit,
    onFillClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
    onClearAllClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .iosElasticOverscroll(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
    ) {
        item(key = "recent_searches_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.searchRecentSearches,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                TextButton(onClick = onClearAllClick) {
                    Text(
                        text = strings.searchClearAll,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        items(
            items = recentSearches,
            key = { "recent_search_$it" }
        ) { query ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRecentClick(query) }
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.History,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = query,
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onFillClick(query) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.NorthWest,
                        contentDescription = "Edit search query",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onDeleteClick(query) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Close,
                        contentDescription = "Remove from recent searches",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun SectionMoreButton(
    expanded: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        TextButton(onClick = onClick) {
            Icon(
                imageVector = if (expanded) {
                    MaterialSymbolsRounded.KeyboardArrowUp
                } else {
                    MaterialSymbolsRounded.KeyboardArrowDown
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (expanded) strings.actionShowLess else strings.actionShowMore,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun ArtistSearchResultRow(
    artist: ArtistItem,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val rowBoundsHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.openArtist(artist, rowBoundsHolder.value) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = artist.thumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 26.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.Person,
            modifier = Modifier
                .size(52.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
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
                text = artist.cleanAudienceSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlbumSearchResultRow(
    album: Playlist,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val rowBoundsHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.openCollection(album, null, rowBoundsHolder.value) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = album.thumbnailUrl,
            contentDescription = album.title,
            cornerRadius = 12.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.Album,
            modifier = Modifier
                .size(52.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (album.isExplicit) {
                    ExplicitBadge(
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
                Text(
                    text = album.cleanArtistSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PlaylistSearchResultRow(
    playlist: Playlist,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val rowBoundsHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.openCollection(playlist, null, rowBoundsHolder.value) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            cornerRadius = 12.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.QueueMusic,
            modifier = Modifier
                .size(52.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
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
            Text(
                text = playlist.subtitle?.takeIf { it.isNotBlank() } ?: playlist.cleanArtistSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoSearchResultRow(
    track: Track,
    isCurrentTrack: Boolean,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val rowBoundsHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.openTrack(track, rowBoundsHolder.value) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(92.dp)
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 10.dp,
                targetSizePx = 256,
                placeholderIcon = MaterialSymbolsRounded.OndemandVideo,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrentTrack) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    com.amil.treblewave.ui.motion.AnimatedEqualizerBars(
                        color = Color.White,
                        barWidth = 3.2.dp,
                        maxHeight = 18.dp
                    )
                }
            }
            track.formattedDuration?.let { duration ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = duration,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrentTrack) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.GraphicEq,
                        contentDescription = "Currently playing",
                        tint = cs.primary,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp)
                    )
                }
                if (isCurrentTrack) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .weight(1f)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1200,
                                repeatDelayMillis = 2000,
                                spacing = MarqueeSpacing(36.dp),
                                velocity = 36.dp
                            )
                    )
                } else {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) {
                    ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                }
                val subtitle = listOfNotNull(
                    track.artist,
                    track.album?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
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
