package com.amil.treblewave.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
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

private data class FullDiscographyRequest(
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
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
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

    PredictiveBackHandler(enabled = fullDiscographyRequest == null) { backEvents ->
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
    val pageBackdrop = rememberLiquidGlassBackdropState()
    val listState = rememberLazyListState()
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
                        .captureLiquidGlassBackdrop(pageBackdrop, enabled = liquidGlass),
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
                                                    0.0f to Color.Black.copy(alpha = 0.34f),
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

                                    val shuffleInteraction = remember { MutableInteractionSource() }
                                    FilledTonalIconButton(
                                        onClick = {
                                            if (onShuffleTopSongs != null) {
                                                onShuffleTopSongs(topSongs)
                                            } else {
                                                onPlayTopSongs(topSongs.shuffled())
                                            }
                                        },
                                        interactionSource = shuffleInteraction,
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = cs.surfaceContainerHigh,
                                            contentColor = cs.onSurface
                                        ),
                                        modifier = Modifier
                                            .size(44.dp)
                                            .pressScale(shuffleInteraction, pressedScale = 0.92f)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Shuffle,
                                            contentDescription = strings.actionShuffle,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    val radioInteraction = remember { MutableInteractionSource() }
                                    FilledTonalIconButton(
                                        onClick = {
                                            val seed = topSongs.firstOrNull() ?: return@FilledTonalIconButton
                                            if (onStartArtistRadio != null) {
                                                onStartArtistRadio(seed)
                                            } else {
                                                onPlayTopSongs(topSongs)
                                            }
                                        },
                                        interactionSource = radioInteraction,
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = cs.surfaceContainerHigh,
                                            contentColor = cs.onSurface
                                        ),
                                        modifier = Modifier
                                            .size(44.dp)
                                            .pressScale(radioInteraction, pressedScale = 0.92f)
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
                                    val subInteraction = remember { MutableInteractionSource() }
                                    FilledTonalButton(
                                        onClick = onToggleSubscribe,
                                        interactionSource = subInteraction,
                                        shape = CircleShape,
                                        colors = if (isSubscribed) {
                                            ButtonDefaults.filledTonalButtonColors(
                                                containerColor = cs.secondaryContainer,
                                                contentColor = cs.onSecondaryContainer
                                            )
                                        } else {
                                            ButtonDefaults.filledTonalButtonColors(
                                                containerColor = cs.surfaceContainerHigh,
                                                contentColor = cs.onSurface
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .pressScale(subInteraction)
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
                        item(key = "top_songs_header", contentType = "section_title") {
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
                        }

                        itemsIndexed(
                            items = topSongs,
                            key = { _, track -> "artist_song_${track.videoId}" },
                            contentType = { _, _ -> "track_row" }
                        ) { index, track ->
                            TrackListItem(
                                track = track,
                                trackNumber = index + 1,
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                showDivider = false,
                                onTrackClick = { clicked -> onTrackClick(clicked, topSongs) },
                                onToggleLike = onToggleLike,
                                onToggleDownload = onToggleDownload,
                                downloadProgress = downloadProgressMap[track.videoId]
                            )
                        }
                    }

                    if (albums.isNotEmpty()) {
                        item(key = "discography_albums_section", contentType = "carousel") {
                            DiscographyCarouselSection(
                                title = strings.tabAlbums,
                                items = albums,
                                onAlbumClick = onAlbumClick,
                                onShowAllClick = {
                                    fullDiscographyRequest = FullDiscographyRequest(
                                        title = strings.tabAlbums,
                                        initialItems = albums,
                                        browseId = artistPage.albumsBrowseId,
                                        params = artistPage.albumsParams
                                    )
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
                                    fullDiscographyRequest = FullDiscographyRequest(
                                        title = strings.artistSingles,
                                        initialItems = singlesAndEps,
                                        browseId = artistPage.singlesBrowseId,
                                        params = artistPage.singlesParams
                                    )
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

        // Floating circular Back & Share controls transitioning smoothly into a collapsible sticky top bar
        val buttonBgAlpha = 0.45f * (1f - collapsedBarAlpha)
        val buttonIconTint = if (liquidGlass) {
            if (isDarkTheme) Color.White else lerp(Color.White, cs.onSurface, (collapsedBarAlpha + 0.35f).coerceAtMost(1f))
        } else {
            lerp(Color.White, cs.onSurface, collapsedBarAlpha)
        }
        val cornerBtnTint = LiquidGlassStyle.floatingOpticalTint(cs, isDarkTheme)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(cs.background.copy(alpha = (if (liquidGlass) 0.72f else 0.94f) * collapsedBarAlpha))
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
                                .background(Color.Black.copy(alpha = buttonBgAlpha))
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
                                    .background(Color.Black.copy(alpha = buttonBgAlpha))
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
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(album, null) } },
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(108.dp)
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.onOpenArtistMenu(similar) } },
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
private fun FullDiscographyView(
    artistName: String,
    request: FullDiscographyRequest,
    onClose: () -> Unit,
    onAlbumClick: (Playlist) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val fetcher = LocalArtistDiscographyFetcher.current
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current

    BackHandler(onBack = onClose)

    var items by remember(request) { mutableStateOf(request.initialItems) }
    var isLoadingMore by remember(request) { mutableStateOf(request.browseId != null && fetcher != null) }

    LaunchedEffect(request, fetcher) {
        val browseId = request.browseId
        if (browseId != null && fetcher != null) {
            isLoadingMore = true
            val fetched = runCatching {
                fetcher(browseId, request.params, artistName.ifBlank { null })
            }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                val merged = (fetched + request.initialItems).distinctBy { it.playlistId }
                items = merged
            }
            isLoadingMore = false
        } else {
            isLoadingMore = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val discographyLiquidGlass = LocalLiquidGlassEnabled.current
            val discographyDark = LocalIsDarkTheme.current
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .then(
                        if (discographyLiquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = CircleShape,
                                fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, discographyDark),
                                isDark = discographyDark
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
                    tint = cs.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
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

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = floatingBottomInset + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            gridItems(
                items = items,
                key = { "full_disco_${it.playlistId}" }
            ) { album ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(album, null) } },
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
    }
}

