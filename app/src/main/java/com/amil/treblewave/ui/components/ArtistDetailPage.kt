package com.amil.treblewave.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import kotlinx.coroutines.CancellationException

/**
 * Fetches the full discography (all Albums or all Singles & EPs) for an artist when tapping
 * "Show all" on an artist's discography carousel.
 */
val LocalArtistDiscographyFetcher =
    staticCompositionLocalOf<(suspend (browseId: String, params: String?, artistName: String?) -> List<Playlist>)? > { null }

data class FullDiscographyRequest(
    val title: String,
    val initialItems: List<Playlist>,
    val browseId: String?,
    val params: String?
)

@Composable
fun ArtistDetailPage(
    artistPage: ArtistPage?,
    isLoading: Boolean,
    errorMessage: String?,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onPlayTopSongs: (List<Track>) -> Unit,
    onAlbumClick: (Playlist) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onArtistClick: ((ArtistItem) -> Unit)? = null,
    isSubscribed: Boolean = false,
    onToggleSubscribe: (() -> Unit)? = null,
    onShuffleTopSongs: ((List<Track>) -> Unit)? = null,
    onStartArtistRadio: ((Track) -> Unit)? = null,
    onOpenFullDiscography: ((FullDiscographyRequest) -> Unit)? = null,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    initialScrollIndex: Int = 0,
    initialScrollOffset: Int = 0,
    onScrollPositionChanged: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var fullDiscographyRequest by remember(artistPage?.artistId) {
        mutableStateOf<FullDiscographyRequest?>(null)
    }

    val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
    PredictiveBackHandler(enabled = fullDiscographyRequest == null && !isNowPlayingExpanded) { backEvents ->
        try {
            backEvents.collect { event ->
                predictiveBackProgress = if (reducedMotion) 0f else event.progress.coerceIn(0f, 1f)
            }
            predictiveBackProgress = 0f
            onBack()
        } catch (e: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    var isBioExpanded by remember(artistPage?.artistId) { mutableStateOf(false) }
    var isBioTruncated by remember(artistPage?.artistId, artistPage?.description) {
        mutableStateOf(false)
    }

    val isDarkTheme = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val pageBackdrop = rememberLiquidGlassBackdropState()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollIndex,
        initialFirstVisibleItemScrollOffset = initialScrollOffset
    )
    LaunchedEffect(listState, onScrollPositionChanged) {
        if (onScrollPositionChanged != null) {
            androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                if (!scrolling) {
                    onScrollPositionChanged(
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset
                    )
                }
            }
        }
    }
    DisposableEffect(listState, onScrollPositionChanged) {
        onDispose {
            onScrollPositionChanged?.invoke(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
    }
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 230.dp.toPx() }
    val isBarCollapsed by remember(listState, collapseThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }
    val collapsedBarAlpha by animateFloatAsState(
        targetValue = if (isBarCollapsed) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 200),
        label = "artist_top_bar_alpha"
    )

    fun shareArtist() {
        val page = artistPage ?: return
        val shareText = "${page.name}\nhttps://music.youtube.com/channel/${page.artistId}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, page.name)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, strings.menuShare))
        }
    }

    val backScale = 1f - (predictiveBackProgress * 0.05f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .graphicsLayer {
                scaleX = backScale
                scaleY = backScale
                translationX = predictiveBackProgress * 36f
            }
    ) {
        when {
            isLoading && artistPage == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = cs.primary)
                }
            }

            errorMessage != null && artistPage == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = cs.errorContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = errorMessage,
                                color = cs.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            FilledTonalButton(onClick = onRetry) {
                                Text(strings.actionRetry)
                            }
                        }
                    }
                }
            }

            artistPage != null -> {
                val topSongs = artistPage.topSongs
                val albums = artistPage.albums
                val singlesAndEps = artistPage.singlesAndEps
                val bannerUrl = artistPage.bannerUrl
                    ?: topSongs.firstOrNull()?.thumbnailUrl
                val formattedSubscribers = remember(artistPage.subscriberCountText) {
                    InnerTubeParser.formatSubscriberCount(artistPage.subscriberCountText)
                }

                val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .captureLiquidGlassBackdrop(pageBackdrop, enabled = liquidGlass || progressiveBlurTopBar),
                    contentPadding = PaddingValues(bottom = floatingBottomInset + 24.dp)
                ) {
                    item(key = "artist_banner_header", contentType = "header") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Full-bleed edge-to-edge artist hero banner behind status bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(344.dp)
                                    .background(cs.surfaceContainerHigh)
                            ) {
                                ArtworkImage(
                                    videoId = null,
                                    thumbnailUrl = bannerUrl,
                                    contentDescription = artistPage.name,
                                    cornerRadius = 0.dp,
                                    targetSizePx = 1080,
                                    placeholderIcon = MaterialSymbolsRounded.Person,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .sharedArtworkElement(
                                            key = sharedArtworkKey,
                                            animatedVisibilityScope = animatedVisibilityScope
                                        )
                                )

                                // Top subtle scrim for status bar & floating circular buttons
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(108.dp)
                                        .align(Alignment.TopCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to if (isDarkTheme) {
                                                        Color.Black.copy(alpha = 0.34f)
                                                    } else {
                                                        cs.background.copy(alpha = 0.42f)
                                                    },
                                                    1.0f to Color.Transparent
                                                )
                                            )
                                        )
                                )

                                // Smooth bottom gradient dissolving seamlessly into cs.background
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to Color.Transparent,
                                                    0.42f to Color.Transparent,
                                                    0.70f to cs.background.copy(alpha = 0.70f),
                                                    0.88f to cs.background.copy(alpha = 0.96f),
                                                    1.0f to cs.background
                                                )
                                            )
                                        )
                                )

                                Text(
                                    text = artistPage.name,
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontSize = 34.sp,
                                        lineHeight = 38.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = cs.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                                )
                            }

                            formattedSubscribers?.let { subs ->
                                Text(
                                    text = subs,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Action Row: [Play] [Shuffle] (Radio)  <--->  [Subscribe / Subscribed]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (topSongs.isNotEmpty()) {
                                    val playInteraction = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = { onPlayTopSongs(topSongs) },
                                        interactionSource = playInteraction,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = cs.onBackground,
                                            contentColor = cs.background
                                        ),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .pressScale(playInteraction)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = strings.actionPlay,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }

                                    com.amil.treblewave.ui.theme.LiquidGlassCircleButton(
                                        onClick = {
                                            if (onShuffleTopSongs != null) {
                                                onShuffleTopSongs(topSongs)
                                            } else {
                                                onPlayTopSongs(topSongs.shuffled())
                                            }
                                        },
                                        size = 44.dp,
                                        contentColor = cs.onSurface
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Shuffle,
                                            contentDescription = strings.actionShuffle,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    com.amil.treblewave.ui.theme.LiquidGlassCircleButton(
                                        onClick = {
                                            val seed = topSongs.firstOrNull() ?: return@LiquidGlassCircleButton
                                            if (onStartArtistRadio != null) {
                                                onStartArtistRadio(seed)
                                            } else {
                                                onPlayTopSongs(topSongs)
                                            }
                                        },
                                        size = 44.dp,
                                        contentColor = cs.onSurface
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Radio,
                                            contentDescription = strings.menuStartRadio,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                if (onToggleSubscribe != null) {
                                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                        onClick = onToggleSubscribe,
                                        height = 44.dp,
                                        selected = isSubscribed,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                        contentColor = if (isSubscribed) cs.primary else cs.onSurface
                                    ) {
                                        Icon(
                                            imageVector = if (isSubscribed) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isSubscribed) strings.actionSubscribed else strings.actionSubscribe,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            artistPage.description?.takeIf { it.isNotBlank() }?.let { bio ->
                                Spacer(modifier = Modifier.height(14.dp))
                                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Text(
                                        text = bio,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                        maxLines = if (isBioExpanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { layoutResult ->
                                            if (!isBioExpanded && layoutResult.hasVisualOverflow) {
                                                isBioTruncated = true
                                            }
                                        },
                                        modifier = Modifier.clickable {
                                            if (isBioTruncated || isBioExpanded) {
                                                isBioExpanded = !isBioExpanded
                                            }
                                        }
                                    )
                                    if (isBioTruncated || isBioExpanded || bio.length > 140) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (isBioExpanded) strings.actionShowLess else strings.actionShowMore,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = cs.primary,
                                            modifier = Modifier
                                                .clickable { isBioExpanded = !isBioExpanded }
                                                .padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isLoading && topSongs.isEmpty() && albums.isEmpty() && singlesAndEps.isEmpty()) {
                        item(key = "artist_loading_body") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        }
                    }

                    if (topSongs.isNotEmpty()) {
                        item(key = "top_songs_section", contentType = "top_songs_shelf") {
                            val topSongColumns = remember(topSongs) {
                                topSongs.take(20).chunked(5)
                            }
                            val topSongsRowState = rememberLazyListState()
                            val topSongsSnapFling = rememberSnapFlingBehavior(
                                lazyListState = topSongsRowState,
                                snapPosition = SnapPosition.Start
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = strings.artistTopSongs,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 20.dp,
                                        bottom = 8.dp
                                    )
                                )
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val colWidth = if (topSongColumns.size > 1) {
                                        maxWidth * 0.89f
                                    } else {
                                        maxWidth
                                    }
                                    val trailingSnapPadding = if (topSongColumns.size > 1) {
                                        (maxWidth - colWidth).coerceAtLeast(16.dp)
                                    } else {
                                        0.dp
                                    }
                                    LazyRow(
                                        state = topSongsRowState,
                                        flingBehavior = topSongsSnapFling,
                                        contentPadding = PaddingValues(end = trailingSnapPadding),
                                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        itemsIndexed(
                                            items = topSongColumns,
                                            key = { colIdx, col -> "artist_top_col_${colIdx}_${col.firstOrNull()?.videoId}" },
                                            contentType = { _, _ -> "top_songs_col" }
                                        ) { colIdx, columnTracks ->
                                            Column(modifier = Modifier.width(colWidth)) {
                                                columnTracks.forEach { track ->
                                                    TrackListItem(
                                                        track = track,
                                                        trackNumber = null,
                                                        isCurrentTrack = currentPlayingVideoId == track.videoId,
                                                        showDivider = false,
                                                        onTrackClick = { clicked -> onTrackClick(clicked, topSongs) },
                                                        onToggleLike = onToggleLike,
                                                        onToggleDownload = onToggleDownload,
                                                        downloadProgress = downloadProgressMap[track.videoId],
                                                        endPadding = if (topSongColumns.size > 1) 0.dp else 16.dp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (albums.isNotEmpty()) {
                        item(key = "discography_albums_section", contentType = "carousel") {
                            DiscographyCarouselSection(
                                title = strings.tabAlbums,
                                items = albums,
                                onAlbumClick = onAlbumClick,
                                onShowAllClick = {
                                    val req = FullDiscographyRequest(
                                        title = strings.tabAlbums,
                                        initialItems = albums,
                                        browseId = artistPage.albumsBrowseId,
                                        params = artistPage.albumsParams
                                    )
                                    if (onOpenFullDiscography != null) {
                                        onOpenFullDiscography(req)
                                    } else {
                                        fullDiscographyRequest = req
                                    }
                                }
                            )
                        }
                    }

                    if (singlesAndEps.isNotEmpty()) {
                        item(key = "discography_singles_section", contentType = "carousel") {
                            DiscographyCarouselSection(
                                title = strings.artistSingles,
                                items = singlesAndEps,
                                onAlbumClick = onAlbumClick,
                                onShowAllClick = {
                                    val req = FullDiscographyRequest(
                                        title = strings.artistSingles,
                                        initialItems = singlesAndEps,
                                        browseId = artistPage.singlesBrowseId,
                                        params = artistPage.singlesParams
                                    )
                                    if (onOpenFullDiscography != null) {
                                        onOpenFullDiscography(req)
                                    } else {
                                        fullDiscographyRequest = req
                                    }
                                }
                            )
                        }
                    }

                    if (artistPage.similarArtists.isNotEmpty()) {
                        item(key = "artist_fans_also_like_section", contentType = "carousel") {
                            SimilarArtistsCarouselSection(
                                title = strings.artistFansAlsoLike,
                                artists = artistPage.similarArtists,
                                onArtistClick = { similar -> onArtistClick?.invoke(similar) }
                            )
                        }
                    }

                    item(key = "artist_bottom_spacer") {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }

        // Floating circular Back & Share controls transitioning smoothly into a strong progressive blur sticky top bar
        val blurRampPx = with(density) { 140.dp.toPx() }.coerceAtLeast(1f)
        val liveTopBarBlurStrength by remember(listState, blurRampPx) {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) {
                    1f
                } else {
                    (listState.firstVisibleItemScrollOffset / blurRampPx).coerceIn(0f, 1f)
                }
            }
        }
        val effectiveBarBlurStrength = if (progressiveBlurTopBar) {
            maxOf(collapsedBarAlpha, liveTopBarBlurStrength)
        } else {
            collapsedBarAlpha
        }
        val buttonBgAlpha = 0.45f * (1f - collapsedBarAlpha)
        val buttonIconTint = if (isDarkTheme) {
            if (liquidGlass) Color.White else lerp(Color.White, cs.onSurface, collapsedBarAlpha)
        } else {
            Color(0xFF111111)
        }
        val cornerBtnTint = LiquidGlassStyle.floatingOpticalTint(cs, isDarkTheme)
        ProgressiveBlurTopBarOverlay(
            backdrop = pageBackdrop,
            enabled = progressiveBlurTopBar,
            isDark = isDarkTheme,
            solidBackgroundColor = cs.background,
            scrimTopAlpha = if (isDarkTheme) 0.82f else 0.88f,
            extraFadeHeight = 20.dp,
            blurRadius = 26.dp,
            blurStrength = effectiveBarBlurStrength,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkTheme),
                                    isDark = isDarkTheme,
                                    backdrop = pageBackdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = cornerBtnTint
                                )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isDarkTheme) {
                                            Color.Black.copy(alpha = buttonBgAlpha)
                                        } else {
                                            Color.White.copy(alpha = 0.86f * (1f - collapsedBarAlpha))
                                        }
                                    )
                            }
                        )
                        .clickable(onClick = onBack)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = buttonIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = artistPage?.name ?: strings.labelArtist,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .graphicsLayer { alpha = collapsedBarAlpha }
                )

                if (artistPage != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = CircleShape,
                                        fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkTheme),
                                        isDark = isDarkTheme,
                                        backdrop = pageBackdrop,
                                        cornerRadius = 21.dp,
                                        tintColor = cornerBtnTint
                                    )
                                } else {
                                    Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isDarkTheme) {
                                                Color.Black.copy(alpha = buttonBgAlpha)
                                            } else {
                                                Color.White.copy(alpha = 0.86f * (1f - collapsedBarAlpha))
                                            }
                                        )
                                }
                            )
                            .clickable { shareArtist() }
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Share,
                            contentDescription = strings.menuShare,
                            tint = buttonIconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Full Discography ("Show all") overlay screen
        fullDiscographyRequest?.let { req ->
            FullDiscographyView(
                artistName = artistPage?.name.orEmpty(),
                request = req,
                onClose = { fullDiscographyRequest = null },
                onAlbumClick = onAlbumClick
            )
        }
    }
}

@Composable
private fun DiscographyCarouselSection(
    title: String,
    items: List<Playlist>,
    onAlbumClick: (Playlist) -> Unit,
    onShowAllClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface
            )

            if (onShowAllClick != null) {
                Text(
                    text = strings.historyShowAll,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onShowAllClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val itemMenuHandler = LocalItemContextMenuHandler.current
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = items,
                key = { it.playlistId }
            ) { album ->
                var cardBounds by remember { mutableStateOf<Rect?>(null) }
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .onGloballyPositioned { cardBounds = it.boundsInWindow() }
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.openCollection(album, null, cardBounds) } },
                            onClick = { onAlbumClick(album) }
                        )
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = album.highResThumbnailUrl,
                        contentDescription = album.title,
                        cornerRadius = 14.dp,
                        targetSizePx = 320,
                        placeholderIcon = MaterialSymbolsRounded.Album,
                        modifier = Modifier.size(146.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    album.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sub,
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
}

@Composable
private fun SimilarArtistsCarouselSection(
    title: String,
    artists: List<ArtistItem>,
    onArtistClick: (ArtistItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val itemMenuHandler = LocalItemContextMenuHandler.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(
                items = artists,
                key = { "similar_artist_${it.artistId}" }
            ) { similar ->
                var cardBounds by remember { mutableStateOf<Rect?>(null) }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(108.dp)
                        .onGloballyPositioned { cardBounds = it.boundsInWindow() }
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.openArtist(similar, cardBounds) } },
                            onClick = { onArtistClick(similar) }
                        )
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = similar.highResThumbnailUrl ?: similar.thumbnailUrl,
                        contentDescription = similar.name,
                        cornerRadius = 54.dp,
                        targetSizePx = 320,
                        placeholderIcon = MaterialSymbolsRounded.Person,
                        modifier = Modifier.size(108.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = similar.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun FullDiscographyView(
    artistName: String,
    request: FullDiscographyRequest,
    onClose: () -> Unit,
    onAlbumClick: (Playlist) -> Unit,
    initialScrollIndex: Int = 0,
    initialScrollOffset: Int = 0,
    onScrollPositionChanged: ((Int, Int) -> Unit)? = null,
    onItemsLoaded: ((List<Playlist>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val fetcher = LocalArtistDiscographyFetcher.current
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current
    val discographyLiquidGlass = LocalLiquidGlassEnabled.current
    val discographyDark = LocalIsDarkTheme.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val discoBackdrop = rememberLiquidGlassBackdropState()

    val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded, onBack = onClose)

    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = initialScrollIndex,
        initialFirstVisibleItemScrollOffset = initialScrollOffset
    )
    LaunchedEffect(gridState, onScrollPositionChanged) {
        if (onScrollPositionChanged != null) {
            androidx.compose.runtime.snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
                if (!scrolling) {
                    onScrollPositionChanged(
                        gridState.firstVisibleItemIndex,
                        gridState.firstVisibleItemScrollOffset
                    )
                }
            }
        }
    }
    DisposableEffect(gridState, onScrollPositionChanged) {
        onDispose {
            onScrollPositionChanged?.invoke(
                gridState.firstVisibleItemIndex,
                gridState.firstVisibleItemScrollOffset
            )
        }
    }

    var items by remember(request.title, request.browseId, request.params) { mutableStateOf(request.initialItems) }
    var isLoadingMore by remember(request.title, request.browseId, request.params) {
        mutableStateOf(request.browseId != null && fetcher != null)
    }

    LaunchedEffect(request.title, request.browseId, request.params, fetcher) {
        val browseId = request.browseId
        if (browseId != null && fetcher != null) {
            isLoadingMore = true
            val fetched = runCatching {
                fetcher(browseId, request.params, artistName.ifBlank { null })
            }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                val merged = (fetched + request.initialItems).distinctBy { it.playlistId }
                items = merged
                onItemsLoaded?.invoke(merged)
            }
            isLoadingMore = false
        } else {
            isLoadingMore = false
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTop + 66.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topBarClearance + 10.dp,
                bottom = floatingBottomInset + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(discoBackdrop, enabled = discographyLiquidGlass || progressiveBlurTopBar)
        ) {
            gridItems(
                items = items,
                key = { "full_disco_${it.playlistId}" }
            ) { album ->
                var cardBounds by remember { mutableStateOf<Rect?>(null) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { cardBounds = it.boundsInWindow() }
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.openCollection(album, null, cardBounds) } },
                            onClick = { onAlbumClick(album) }
                        )
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = album.highResThumbnailUrl,
                        contentDescription = album.title,
                        cornerRadius = 14.dp,
                        targetSizePx = 512,
                        placeholderIcon = MaterialSymbolsRounded.Album,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    album.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val discoDensity = LocalDensity.current
        val discoBlurRampPx = with(discoDensity) { 28.dp.toPx() }.coerceAtLeast(1f)
        val discoScrollBlur by remember(gridState, discoBlurRampPx) {
            derivedStateOf {
                if (gridState.firstVisibleItemIndex > 0) 1f
                else (gridState.firstVisibleItemScrollOffset / discoBlurRampPx).coerceIn(0f, 1f)
            }
        }
        ProgressiveBlurTopBarOverlay(
            backdrop = discoBackdrop,
            enabled = progressiveBlurTopBar,
            isDark = discographyDark,
            solidBackgroundColor = cs.background,
            extraFadeHeight = 20.dp,
            blurRadius = 26.dp,
            blurStrength = if (progressiveBlurTopBar) discoScrollBlur else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                if (discographyLiquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = CircleShape,
                                        fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, discographyDark),
                                        isDark = discographyDark,
                                        backdrop = discoBackdrop,
                                        cornerRadius = 21.dp,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, discographyDark)
                                    )
                                } else {
                                    Modifier.clip(CircleShape)
                                }
                            )
                            .clickable(onClick = onClose)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.ArrowBack,
                            contentDescription = "Back",
                            tint = if (discographyDark) Color.White else Color(0xFF111111),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (artistName.isNotBlank()) {
                            Text(
                                text = artistName,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isLoadingMore) {
                    LinearProgressIndicator(
                        color = cs.primary,
                        trackColor = cs.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }
        }
    }
}

