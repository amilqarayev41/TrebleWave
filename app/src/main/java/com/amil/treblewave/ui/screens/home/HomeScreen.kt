package com.amil.treblewave.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressableClickable
import com.amil.treblewave.ui.motion.sharedArtworkElement
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.amil.treblewave.ui.components.TreblePullToRefreshIndicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.R
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.ExplicitBadge
import com.amil.treblewave.ui.components.FullDiscographyView
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.components.pressableLongClickable
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import com.amil.treblewave.ui.screens.stats.ListeningStatsScreen
import com.amil.treblewave.ui.screens.stats.StatsShareCardType
import com.amil.treblewave.data.repository.ListeningStatsRepository
import com.amil.treblewave.data.repository.ListeningStatsSummary
import com.amil.treblewave.ui.theme.BoundsHolder
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    visibleHomeSections: List<com.amil.treblewave.data.preferences.HomeSection> =
        com.amil.treblewave.data.preferences.HomeSection.DEFAULT_ORDER,
    listeningStatsRepository: ListeningStatsRepository? = null,
    onShareListeningStats: (ListeningStatsSummary, StatsShareCardType) -> Unit = { _, _ -> },
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val currentPlayingVideoId by viewModel.currentPlayingVideoId.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()

    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
    val homeListState = rememberLazyListState()
    val statsListState = rememberLazyListState()
    var showListeningStats by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    // Stack-based scroll reset: fresh entry into Listening Stats starts at top (no exit-fade jump),
    // while going deeper (Stats -> Artist/Album -> Back) preserves scroll because showListeningStats stays true.
    var prevShowStats by remember { mutableStateOf(showListeningStats) }
    LaunchedEffect(showListeningStats) {
        if (showListeningStats && !prevShowStats) {
            statsListState.scrollToItem(0)
        }
        prevShowStats = showListeningStats
    }

    var lastHandledRetap by remember { mutableIntStateOf(retapTrigger) }
    LaunchedEffect(retapTrigger) {
        if (retapTrigger > lastHandledRetap) {
            lastHandledRetap = retapTrigger
            showListeningStats = false
            homeListState.animateScrollToItem(0)
        }
    }

    AnimatedContent(
        targetState = uiState.activeDetail to (showListeningStats && listeningStatsRepository != null),
        contentKey = { (detail, showingStats) ->
            when {
                detail is SearchDetailDestination.Artist -> "artist_${detail.artistItem.artistId}"
                detail is SearchDetailDestination.Album -> "album_${detail.albumItem.playlistId}"
                detail is SearchDetailDestination.Discography ->
                    "home_disco_${detail.artistName}_${detail.request.title}_${detail.request.browseId}"
                showingStats -> "listening_stats"
                else -> "home_feed"
            }
        },
        transitionSpec = {
            if (reducedMotion) {
                androidx.compose.animation.ContentTransform(
                    targetContentEnter = fadeIn(tween(0)),
                    initialContentExit = fadeOut(tween(0))
                )
            } else {
                val targetIsDiscography = targetState.first is SearchDetailDestination.Discography
                val initialIsDiscography = initialState.first is SearchDetailDestination.Discography
                val isPushing = (targetState.first != null && initialState.first == null) ||
                    (targetState.second && !initialState.second) ||
                    (targetIsDiscography && !initialIsDiscography)
                if (isPushing) {
                    // Opaque-on-top transition: keep exiting Artist/Home solid underneath while
                    // entering screen fades smoothly over it -> zero flicker, zero video flash, zero bottom leak.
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
        label = "home_detail_transition"
    ) { (activeDetail, showingStats) ->
        val animatedVisibilityScope = this
        when {
            activeDetail is SearchDetailDestination.Artist -> {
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
                    onAlbumClick = viewModel::openAlbumOrPlaylist,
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

            activeDetail is SearchDetailDestination.Discography -> {
                FullDiscographyView(
                    artistName = activeDetail.artistName,
                    request = activeDetail.request,
                    onClose = viewModel::navigateBackFromDetail,
                    onAlbumClick = viewModel::openAlbumOrPlaylist,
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

            activeDetail is SearchDetailDestination.Album -> {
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
                val ownerDisplayName = (authState as? com.amil.treblewave.data.auth.AuthState.SignedIn)
                    ?.accountName
                    ?.substringBefore(" (")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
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
                    onAlbumClick = viewModel::openAlbumOrPlaylist,
                    isSaved = isSaved,
                    onToggleSaveAlbum = { viewModel.toggleSaveAlbum(currentAlbumItem, activeDetail.page) },
                    onEditPlaylist = if (isEditableUserPlaylist) {
                        { newTitle, newDesc, customCoverUri ->
                            viewModel.editPlaylistDetails(
                                playlist = currentAlbumItem,
                                newTitle = newTitle,
                                newDescription = newDesc,
                                customCoverUri = customCoverUri
                            )
                        }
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

            showingStats && listeningStatsRepository != null -> {
                ListeningStatsScreen(
                    listeningStatsRepository = listeningStatsRepository,
                    onBack = { showListeningStats = false },
                    onShareStats = onShareListeningStats,
                    onSongClick = viewModel::playListeningStatsSong,
                    onAlbumClick = viewModel::openListeningStatsAlbum,
                    onArtistClick = viewModel::openListeningStatsArtist,
                    listState = statsListState,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                val isDarkHome = LocalIsDarkTheme.current
                val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
                val homeBackdrop = rememberLiquidGlassBackdropState()
                when {
                    uiState.isLoading && uiState.feed.isEmpty -> {
                        HomeLoadingSkeletonFeed(
                            moodChips = uiState.feed.moodChips,
                            selectedMood = uiState.selectedMood,
                            onMoodSelected = viewModel::onMoodSelected,
                            onBrandHeaderClick = {
                                if (listeningStatsRepository != null) showListeningStats = true
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        )
                    }

                    uiState.errorMessage != null && uiState.feed.isEmpty -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            TrebleWaveBrandHeader(
                                onClick = {
                                    if (listeningStatsRepository != null) showListeningStats = true
                                }
                            )
                            HomeMoodChipsRow(
                                moodChips = uiState.feed.moodChips,
                                selectedMood = uiState.selectedMood,
                                onMoodSelected = viewModel::onMoodSelected
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = uiState.errorMessage ?: "Unable to load Home feed",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                    onClick = { viewModel.loadHomeFeed() },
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
                    }

                    else -> {
                        val feed = uiState.feed
                        val recentColumns = remember(feed.recents) {
                            feed.recents.take(20).chunked(4)
                        }
                        val pullRefreshState = rememberPullToRefreshState()

                        val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        val recentsListState = rememberLazyListState()
                        val recentsSnapFling = rememberSnapFlingBehavior(
                            lazyListState = recentsListState,
                            snapPosition = SnapPosition.Start
                        )
                        val homeDensity = androidx.compose.ui.platform.LocalDensity.current
                        val homeBlurRampPx = with(homeDensity) { 28.dp.toPx() }.coerceAtLeast(1f)
                        val homeScrollBlur by remember(homeListState, homeBlurRampPx) {
                            androidx.compose.runtime.derivedStateOf {
                                if (homeListState.firstVisibleItemIndex > 0) 1f
                                else (homeListState.firstVisibleItemScrollOffset / homeBlurRampPx).coerceIn(0f, 1f)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            PullToRefreshBox(
                                isRefreshing = uiState.isRefreshing,
                                onRefresh = viewModel::refreshHomeFeed,
                                state = pullRefreshState,
                                indicator = {
                                    TreblePullToRefreshIndicator(
                                        state = pullRefreshState,
                                        isRefreshing = uiState.isRefreshing,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .statusBarsPadding()
                                    )
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                LazyColumn(
                                    state = homeListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .captureLiquidGlassBackdrop(
                                            homeBackdrop,
                                            enabled = progressiveBlurTopBar && homeScrollBlur > 0.01f
                                        ),
                                    contentPadding = PaddingValues(
                                        top = statusBarTopPadding,
                                        bottom = LocalFloatingBottomInset.current + 20.dp
                                    )
                                ) {
                                item(key = "home_brand_header", contentType = "brand_header") {
                                    TrebleWaveBrandHeader(
                                        onClick = {
                                            if (listeningStatsRepository != null) showListeningStats = true
                                        }
                                    )
                                }

                                visibleHomeSections.forEach { homeSection ->
                                    when (homeSection) {
                                        com.amil.treblewave.data.preferences.HomeSection.MOOD_CHIPS -> {
                                            item(key = "home_mood_chips", contentType = "mood_chips") {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    HomeMoodChipsRow(
                                                        moodChips = feed.moodChips,
                                                        selectedMood = uiState.selectedMood,
                                                        onMoodSelected = viewModel::onMoodSelected
                                                    )
                                                    if (uiState.isMoodLoading) {
                                                        LinearProgressIndicator(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                                                .height(2.dp)
                                                                .clip(RoundedCornerShape(1.dp))
                                                        )
                                                    } else {
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.RECENTS -> {
                                            if (recentColumns.isNotEmpty()) {
                                                item(key = "section_recents", contentType = "recents_shelf") {
                                                    HomeSectionTitle(title = strings.sectionRecents)
                                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                                        val hasMultiplePages = recentColumns.size > 1
                                                        // 16dp left edge -> art == 16dp 3-dot -> peeking art (~28dp peek)
                                                        // Last page: 16dp left edge -> art == 16dp 3-dot -> right screen edge
                                                        val peekColWidth = (maxWidth - 60.dp).coerceAtLeast(220.dp)
                                                        val fullColWidth = (maxWidth - 32.dp).coerceAtLeast(220.dp)
                                                        LazyRow(
                                                            state = recentsListState,
                                                            flingBehavior = recentsSnapFling,
                                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            itemsIndexed(
                                                                items = recentColumns,
                                                                key = { pageIdx, columnTracks ->
                                                                    "recent_col_${pageIdx}_${columnTracks.firstOrNull()?.videoId}"
                                                                }
                                                            ) { pageIdx, columnTracks ->
                                                                val isLastPage = pageIdx == recentColumns.lastIndex
                                                                val colWidth = if (hasMultiplePages && !isLastPage) {
                                                                    peekColWidth
                                                                } else {
                                                                    fullColWidth
                                                                }
                                                                Column(modifier = Modifier.width(colWidth)) {
                                                                    columnTracks.forEach { track ->
                                                                        TrackListItem(
                                                                            track = track,
                                                                            isCurrentTrack = currentPlayingVideoId == track.videoId,
                                                                            onTrackClick = { clicked ->
                                                                                viewModel.onTrackSelected(clicked, feed.recents)
                                                                            },
                                                                            onToggleLike = viewModel::onToggleLike,
                                                                            onToggleDownload = viewModel::onToggleDownload,
                                                                            downloadProgress = downloadProgressMap[track.videoId],
                                                                            showDuration = false,
                                                                            alignMoreVertToEnd = true,
                                                                            titleFontWeight = FontWeight.Bold,
                                                                            startPadding = 0.dp,
                                                                            endPadding = 0.dp
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.NEW_RELEASES -> {
                                            if (feed.newReleases.isNotEmpty()) {
                                                item(key = "section_new_releases", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionNewReleases)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.newReleases,
                                                            key = { "new_rel_${it.playlistId}" },
                                                            contentType = { "album_card" }
                                                        ) { release ->
                                                            HomeAlbumCard(
                                                                album = release,
                                                                onClick = { viewModel.openAlbumOrPlaylist(release) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.TOP_PICKS -> {
                                            if (feed.topPicks.isNotEmpty()) {
                                                item(key = "section_top_picks", contentType = "media_shelf") {
                                                    val title = uiState.activeFeedMood?.let { "${it.title} • ${strings.sectionTopPicks}" }
                                                        ?: strings.sectionTopPicks
                                                    HomeSectionTitle(title = title)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.topPicks,
                                                            key = { "top_pick_${it.videoId}" },
                                                            contentType = { "song_card" }
                                                        ) { track ->
                                                            TopPickSongCard(
                                                                track = track,
                                                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                                                onClick = { viewModel.onTrackSelected(track, feed.topPicks) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.FAVOURITE_ARTISTS -> {
                                            if (feed.favouriteArtists.isNotEmpty()) {
                                                item(key = "section_favourite_artists", contentType = "artist_shelf") {
                                                    HomeSectionTitle(title = strings.sectionFavouriteArtists)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                                    ) {
                                                        items(
                                                            items = feed.favouriteArtists,
                                                            key = { "fav_artist_${it.artistId}" },
                                                            contentType = { "artist_circle" }
                                                        ) { artist ->
                                                            FavouriteArtistCircleItem(
                                                                artist = artist,
                                                                onClick = { viewModel.openArtist(artist) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.RECOMMENDED_ALBUMS -> {
                                            if (feed.recommendedAlbums.isNotEmpty()) {
                                                item(key = "section_recommended_albums", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionRecommendedAlbums)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.recommendedAlbums,
                                                            key = { "rec_album_${it.playlistId}" },
                                                            contentType = { "album_card" }
                                                        ) { album ->
                                                            HomeAlbumCard(
                                                                album = album,
                                                                onClick = { viewModel.openAlbumOrPlaylist(album) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.FROM_YOUR_LIBRARY -> {
                                            if (feed.fromYourLibrary.isNotEmpty()) {
                                                item(key = "section_from_your_library", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionFromYourLibrary)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.fromYourLibrary,
                                                            key = { "from_lib_${it.playlistId}" },
                                                            contentType = { if (it.isAlbum) "album_card" else "playlist_card" }
                                                        ) { item ->
                                                            if (item.isAlbum) {
                                                                HomeAlbumCard(
                                                                    album = item,
                                                                    onClick = { viewModel.openAlbumOrPlaylist(item) }
                                                                )
                                                            } else {
                                                                HomePlaylistCard(
                                                                    playlist = item,
                                                                    onClick = { viewModel.openAlbumOrPlaylist(item) }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.FROM_THE_COMMUNITY -> {
                                            if (feed.fromTheCommunity.isNotEmpty()) {
                                                item(key = "section_from_the_community", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionFromTheCommunity)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.fromTheCommunity,
                                                            key = { "community_${it.playlistId}" },
                                                            contentType = { "playlist_card" }
                                                        ) { playlist ->
                                                            HomePlaylistCard(
                                                                playlist = playlist,
                                                                onClick = { viewModel.openAlbumOrPlaylist(playlist) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.FORGOTTEN_FAVORITES -> {
                                            if (feed.forgottenFavorites.isNotEmpty()) {
                                                item(key = "section_forgotten_favorites", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionForgottenFavorites)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.forgottenFavorites,
                                                            key = { "forgotten_${it.videoId}" },
                                                            contentType = { "song_card" }
                                                        ) { track ->
                                                            TopPickSongCard(
                                                                track = track,
                                                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                                                onClick = { viewModel.onTrackSelected(track, feed.forgottenFavorites) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.FEATURED_PLAYLISTS -> {
                                            if (feed.featuredPlaylists.isNotEmpty()) {
                                                item(key = "section_featured_playlists", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionFeaturedPlaylists)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.featuredPlaylists,
                                                            key = { "feat_playlist_${it.playlistId}" },
                                                            contentType = { "playlist_card" }
                                                        ) { playlist ->
                                                            HomePlaylistCard(
                                                                playlist = playlist,
                                                                onClick = { viewModel.openAlbumOrPlaylist(playlist) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.MIXES_FOR_YOU -> {
                                            if (feed.mixesForYou.isNotEmpty()) {
                                                item(key = "section_mixes_for_you", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionMixesForYou)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.mixesForYou,
                                                            key = { "mix_${it.playlistId}" },
                                                            contentType = { "playlist_card" }
                                                        ) { mix ->
                                                            HomePlaylistCard(
                                                                playlist = mix,
                                                                onClick = { viewModel.openAlbumOrPlaylist(mix) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        com.amil.treblewave.data.preferences.HomeSection.PODCASTS -> {
                                            if (feed.podcasts.isNotEmpty()) {
                                                item(key = "section_podcasts", contentType = "media_shelf") {
                                                    HomeSectionTitle(title = strings.sectionPodcasts)
                                                    LazyRow(
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                                    ) {
                                                        items(
                                                            items = feed.podcasts,
                                                            key = { "podcast_${it.playlistId}" },
                                                            contentType = { "playlist_card" }
                                                        ) { podcast ->
                                                            HomePlaylistCard(
                                                                playlist = podcast,
                                                                onClick = { viewModel.openAlbumOrPlaylist(podcast) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Show pulsing gray loading placeholders for remote sections while
                                // initial YouTube Music feed is still loading (e.g. when local Recents loaded first)
                                if (uiState.isLoading && !uiState.hasLoadedRemoteFeed) {
                                    item(key = "remote_sections_loading_skeleton", contentType = "skeleton") {
                                        HomeRemoteSectionsSkeletonBlock()
                                    }
                                }
                            }
                        }

                            // Subtle status-bar progressive blur (or soft gradient dim when Progressive Blur is off)
                            ProgressiveBlurTopBarOverlay(
                                backdrop = homeBackdrop,
                                enabled = progressiveBlurTopBar,
                                isDark = isDarkHome,
                                solidFallbackColor = Color.Transparent,
                                extraFadeHeight = 32.dp,
                                blurRadius = 28.dp,
                                blurStrength = if (progressiveBlurTopBar) homeScrollBlur else 1f,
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
                }
            }
        }
    }
}

@Composable
private fun HomeRemoteSectionsSkeletonBlock() {
    val cs = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition(label = "home_inline_skeleton_pulse")
    val placeholderColor by infiniteTransition.animateColor(
        initialValue = cs.surfaceContainerHigh,
        targetValue = cs.surfaceContainerHighest,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home_inline_skeleton_color"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonSectionTitleBar(widthDp = 175, color = placeholderColor)
        SkeletonSquareCardRow(color = placeholderColor)

        SkeletonSectionTitleBar(widthDp = 200, color = placeholderColor)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            userScrollEnabled = false
        ) {
            items(5) {
                Column(
                    modifier = Modifier.width(104.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(placeholderColor)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(13.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(placeholderColor)
                    )
                }
            }
        }

        SkeletonSectionTitleBar(widthDp = 210, color = placeholderColor)
        SkeletonSquareCardRow(color = placeholderColor)

        SkeletonSectionTitleBar(widthDp = 185, color = placeholderColor)
        SkeletonSquareCardRow(color = placeholderColor)
    }
}

@Composable
private fun HomeLoadingSkeletonFeed(
    moodChips: List<HomeMoodChip>,
    selectedMood: HomeMoodChip?,
    onMoodSelected: (HomeMoodChip?) -> Unit,
    onBrandHeaderClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition(label = "home_skeleton_pulse")
    val placeholderColor by infiniteTransition.animateColor(
        initialValue = cs.surfaceContainerHigh,
        targetValue = cs.surfaceContainerHighest,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home_skeleton_color"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalFloatingBottomInset.current + 20.dp),
        userScrollEnabled = false
    ) {
        item(key = "skel_header") {
            TrebleWaveBrandHeader(onClick = onBrandHeaderClick)
            HomeMoodChipsRow(
                moodChips = moodChips,
                selectedMood = selectedMood,
                onMoodSelected = onMoodSelected
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        item(key = "skel_recents") {
            SkeletonSectionTitleBar(widthDp = 110, color = placeholderColor)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(placeholderColor)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(170.dp)
                                    .height(14.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(placeholderColor)
                            )
                            Box(
                                modifier = Modifier
                                    .width(115.dp)
                                    .height(11.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(placeholderColor)
                            )
                        }
                    }
                }
            }
        }

        item(key = "skel_top_picks") {
            SkeletonSectionTitleBar(widthDp = 175, color = placeholderColor)
            SkeletonSquareCardRow(color = placeholderColor)
        }

        item(key = "skel_artists") {
            SkeletonSectionTitleBar(widthDp = 200, color = placeholderColor)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                userScrollEnabled = false
            ) {
                items(5) {
                    Column(
                        modifier = Modifier.width(104.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .background(placeholderColor)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(13.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(placeholderColor)
                        )
                    }
                }
            }
        }

        item(key = "skel_albums") {
            SkeletonSectionTitleBar(widthDp = 210, color = placeholderColor)
            SkeletonSquareCardRow(color = placeholderColor)
        }

        item(key = "skel_playlists") {
            SkeletonSectionTitleBar(widthDp = 185, color = placeholderColor)
            SkeletonSquareCardRow(color = placeholderColor)
        }
    }
}

@Composable
private fun SkeletonSectionTitleBar(widthDp: Int, color: Color) {
    Box(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 14.dp)
            .width(widthDp.dp)
            .height(22.dp)
            .clip(MaterialTheme.shapes.small)
            .background(color)
    )
}

@Composable
private fun SkeletonSquareCardRow(color: Color) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        items(5) {
            Column(modifier = Modifier.width(136.dp)) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(color)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .height(14.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(color)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(11.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(color)
                )
            }
        }
    }
}

@Composable
private fun HomeMoodChipsRow(
    moodChips: List<HomeMoodChip>,
    selectedMood: HomeMoodChip?,
    onMoodSelected: (HomeMoodChip?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val isDark = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
    val liquidGlass = com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "mood_chip_all", contentType = "mood_chip") {
            val isAllSelected = selectedMood == null
            FilterChip(
                selected = isAllSelected,
                onClick = { onMoodSelected(null) },
                label = {
                    Text(
                        text = strings.filterAll,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = if (liquidGlass) {
                        com.amil.treblewave.ui.theme.LiquidGlassStyle.chipFill(cs, isDark, selected = false)
                    } else {
                        cs.surfaceContainerLow
                    },
                    labelColor = cs.onSurfaceVariant,
                    selectedContainerColor = if (liquidGlass) {
                        com.amil.treblewave.ui.theme.LiquidGlassStyle.chipFill(cs, isDark, selected = true)
                    } else {
                        cs.primaryContainer
                    },
                    selectedLabelColor = cs.onPrimaryContainer
                ),
                border = if (liquidGlass) {
                    com.amil.treblewave.ui.theme.LiquidGlassStyle.rimBorder(
                        isDark = isDark,
                        width = 0.9.dp,
                        strength = if (isAllSelected) 1.15f else 0.85f
                    )
                } else {
                    FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isAllSelected,
                        borderColor = cs.outlineVariant.copy(alpha = 0.5f),
                        selectedBorderColor = Color.Transparent
                    )
                }
            )
        }

        items(
            items = moodChips,
            key = { "mood_chip_${it.title}" },
            contentType = { "mood_chip" }
        ) { chip ->
            val isSelected = selectedMood?.title.equals(chip.title, ignoreCase = true)
            FilterChip(
                selected = isSelected,
                onClick = { onMoodSelected(chip) },
                label = {
                    Text(
                        text = chip.title,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = if (liquidGlass) {
                        com.amil.treblewave.ui.theme.LiquidGlassStyle.chipFill(cs, isDark, selected = false)
                    } else {
                        cs.surfaceContainerLow
                    },
                    labelColor = cs.onSurfaceVariant,
                    selectedContainerColor = if (liquidGlass) {
                        com.amil.treblewave.ui.theme.LiquidGlassStyle.chipFill(cs, isDark, selected = true)
                    } else {
                        cs.primaryContainer
                    },
                    selectedLabelColor = cs.onPrimaryContainer
                ),
                border = if (liquidGlass) {
                    com.amil.treblewave.ui.theme.LiquidGlassStyle.rimBorder(
                        isDark = isDark,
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

@Composable
private fun TrebleWaveBrandHeader(
    onClick: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_music_note),
                contentDescription = "TrebleWave Logo",
                tint = if (isDark) Color.White else Color.Black,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "TrebleWave",
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onSurface
            )
        }
    }
}

@Composable
private fun HomeSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp)
    )
}

@Composable
private fun TopPickSongCard(
    track: Track,
    isCurrentTrack: Boolean = false,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val cardBoundsHolder = remember { BoundsHolder() }
    Column(
        modifier = Modifier
            .width(132.dp)
            .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.openTrack(track, cardBoundsHolder.value) } },
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 7.dp,
                targetSizePx = 320,
                modifier = Modifier.size(132.dp)
            )
            if (isCurrentTrack) {
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .background(Color.Black.copy(alpha = 0.46f)),
                    contentAlignment = Alignment.Center
                ) {
                    com.amil.treblewave.ui.motion.AnimatedEqualizerBars(
                        color = Color.White,
                        barWidth = 4.dp,
                        maxHeight = 22.dp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (isCurrentTrack) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = cs.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {}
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
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (track.isExplicit) {
                ExplicitBadge(
                    size = 13.dp,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Text(
                text = track.cleanArtist,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FavouriteArtistCircleItem(
    artist: ArtistItem,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val cardBoundsHolder = remember { BoundsHolder() }
    Column(
        modifier = Modifier
            .width(104.dp)
            .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.openArtist(artist, cardBoundsHolder.value) } },
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = artist.thumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 52.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.Person,
            modifier = Modifier.size(104.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeAlbumCard(
    album: Playlist,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val cardBoundsHolder = remember { BoundsHolder() }
    Column(
        modifier = Modifier
            .width(132.dp)
            .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.openCollection(album, null, cardBoundsHolder.value) } },
                onClick = onClick
            )
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = album.thumbnailUrl,
            contentDescription = album.title,
            cornerRadius = 7.dp,
            targetSizePx = 320,
            placeholderIcon = MaterialSymbolsRounded.Album,
            modifier = Modifier.size(132.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = album.cleanArtistSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomePlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    val cardBoundsHolder = remember { BoundsHolder() }
    Column(
        modifier = Modifier
            .width(132.dp)
            .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.openCollection(playlist, null, cardBoundsHolder.value) } },
                onClick = onClick
            )
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            cornerRadius = 7.dp,
            targetSizePx = 320,
            placeholderIcon = MaterialSymbolsRounded.QueueMusic,
            modifier = Modifier.size(132.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
