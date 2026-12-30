package com.amil.treblewave.ui.components

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.remote.ArtistMediaAssets
import com.amil.treblewave.data.remote.InnerTubeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.iosElasticOverscroll
import com.amil.treblewave.ui.motion.iosHeroContentOverscrollShift
import com.amil.treblewave.ui.motion.iosHeroOverscrollExtend
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.rememberIosOverscrollState
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.theme.BoundsHolder
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassAnchoredDropdownMenu
import com.amil.treblewave.ui.theme.LiquidGlassCircleButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassTouchObserver
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.rememberLiquidGlassTouchState
import com.amil.treblewave.ui.theme.rememberVideoBackdropRefreshTick
import com.amil.treblewave.ui.theme.standardTopCornerCircle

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
    var fullDiscographyRequest by remember(artistPage?.artistId) {
        mutableStateOf<FullDiscographyRequest?>(null)
    }

    val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
    BackHandler(enabled = fullDiscographyRequest == null && !isNowPlayingExpanded) {
        onBack()
    }

    var isBioExpanded by remember(artistPage?.artistId) { mutableStateOf(false) }
    var isBioTruncated by remember(artistPage?.artistId, artistPage?.description) {
        mutableStateOf(false)
    }
    var showArtistMenu by remember(artistPage?.artistId) { mutableStateOf(false) }
    val artistMenuAnchorHolder = remember { BoundsHolder() }

    val isDarkTheme = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val artworkLoader = LocalArtworkLoader.current
    val artistLogosEnabled = LocalArtistLogosEnabled.current
    val loopingArtistVideoEnabled = LocalLoopingArtistVideoEnabled.current
    val artistMediaFetcher = LocalArtistMediaFetcher.current
    val pageBackdrop = rememberLiquidGlassBackdropState()

    val artistIdKey = artistPage?.artistId.orEmpty()
    val resolvedArtistName = artistPage?.name
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("Artist", ignoreCase = true) }

    // Fetch Apple Music official artist assets: transparent Artist Logo, looping motion video, & portrait
    var artistMediaAssets by remember(artistIdKey, resolvedArtistName, artistMediaFetcher) {
        mutableStateOf(
            if (resolvedArtistName != null && artistMediaFetcher != null) {
                artistMediaFetcher.getCached(resolvedArtistName)
            } else {
                null
            }
        )
    }
    var isFetchingArtistMedia by remember(artistIdKey, resolvedArtistName) {
        mutableStateOf(resolvedArtistName != null && artistMediaAssets == null)
    }
    LaunchedEffect(artistIdKey, resolvedArtistName, artistMediaFetcher) {
        if (resolvedArtistName == null || artistMediaFetcher == null) {
            isFetchingArtistMedia = false
            return@LaunchedEffect
        }
        val cached = artistMediaFetcher.getCached(resolvedArtistName)
        if (cached != null) {
            artistMediaAssets = cached
            isFetchingArtistMedia = false
            return@LaunchedEffect
        }
        isFetchingArtistMedia = true
        artistMediaAssets = artistMediaFetcher.fetchArtistMedia(resolvedArtistName)
        isFetchingArtistMedia = false
    }

    // Never fall back to a track's album cover for the artist hero banner
    val effectiveBannerUrl = artistPage?.bannerUrl?.takeIf { it.isNotBlank() }
        ?: artistMediaAssets?.portraitUrl?.takeIf { it.isNotBlank() }

    val initialHeroCached = remember(artistIdKey, effectiveBannerUrl, artworkLoader) {
        if (!effectiveBannerUrl.isNullOrBlank()) {
            artworkLoader?.getMemoryCached(null, effectiveBannerUrl, 1080)
        } else {
            null
        }
    }
    var heroBitmap by remember(artistIdKey) { mutableStateOf<Bitmap?>(initialHeroCached) }
    var heroStartedFromCache by remember(artistIdKey) { mutableStateOf(initialHeroCached != null) }
    var isHeroImageLoading by remember(artistIdKey, effectiveBannerUrl) {
        mutableStateOf(!effectiveBannerUrl.isNullOrBlank() && heroBitmap == null)
    }

    LaunchedEffect(artistIdKey, effectiveBannerUrl, artworkLoader) {
        if (artworkLoader == null || effectiveBannerUrl.isNullOrBlank()) {
            isHeroImageLoading = false
            return@LaunchedEffect
        }
        val cached = artworkLoader.getMemoryCached(null, effectiveBannerUrl, 1080)
        if (cached != null && heroBitmap == null) {
            heroBitmap = cached
            heroStartedFromCache = true
        }
        val hasExact = artworkLoader.hasExactMemoryCached(null, effectiveBannerUrl, 1080)
        if (heroBitmap != null && hasExact) {
            isHeroImageLoading = false
            return@LaunchedEffect
        }
        isHeroImageLoading = (heroBitmap == null)
        var loaded = artworkLoader.loadBitmapForTrack(
            videoId = null,
            remoteUrl = effectiveBannerUrl,
            size = 1080
        )
        if (loaded == null && heroBitmap == null) {
            kotlinx.coroutines.delay(550L)
            loaded = artworkLoader.loadBitmapForTrack(
                videoId = null,
                remoteUrl = effectiveBannerUrl,
                size = 1080
            )
        }
        if (loaded != null) {
            heroBitmap = loaded
        }
        isHeroImageLoading = false
    }

    // Load transparent Artist Logo PNG when enabled and available
    val logoUrl = if (artistLogosEnabled) artistMediaAssets?.logoUrl?.takeIf { it.isNotBlank() } else null
    val initialLogoCached = remember(logoUrl, artworkLoader) {
        artworkLoader?.getCachedTransparentPng(logoUrl)
    }
    var artistLogoBitmap by remember(artistIdKey, logoUrl) { mutableStateOf<Bitmap?>(initialLogoCached) }
    var artistLogoNeedsWhiteTint by remember(artistIdKey, logoUrl) {
        mutableStateOf(initialLogoCached?.let { isArtistLogoVeryDark(it) } ?: false)
    }
    LaunchedEffect(artistIdKey, logoUrl, artworkLoader) {
        if (artworkLoader == null || logoUrl.isNullOrBlank()) {
            artistLogoBitmap = null
            artistLogoNeedsWhiteTint = false
            return@LaunchedEffect
        }
        val cached = artworkLoader.getCachedTransparentPng(logoUrl)
        val bmp = cached ?: artworkLoader.loadTransparentPng(logoUrl, maxSizePx = 1200)
        if (bmp != null) {
            val veryDark = withContext(Dispatchers.Default) { isArtistLogoVeryDark(bmp) }
            artistLogoBitmap = bmp
            artistLogoNeedsWhiteTint = veryDark
        }
    }

    val loopingVideoUrl = if (loopingArtistVideoEnabled) {
        artistMediaAssets?.preferredLoopingVideoUrl?.takeIf { it.isNotBlank() }
    } else {
        null
    }

    // Adaptive hero-matched background color (matching Album & Playlist detail pages)
    var rawBackdropColor by remember(artistIdKey) {
        mutableStateOf(
            extractCollectionBackdropColor(
                bitmap = initialHeroCached,
                editorialBgHex = artistMediaAssets?.accentHex
            )
        )
    }
    LaunchedEffect(artistIdKey, heroBitmap, artistMediaAssets?.accentHex, loopingVideoUrl) {
        val hexForVideo = if (!loopingVideoUrl.isNullOrBlank()) artistMediaAssets?.accentHex else null
        val computed = withContext(Dispatchers.Default) {
            extractCollectionBackdropColor(
                bitmap = if (hexForVideo == null) heroBitmap else null,
                editorialBgHex = hexForVideo ?: if (heroBitmap == null) artistMediaAssets?.accentHex else null
            )
        }
        rawBackdropColor = computed
    }
    val animatedBackdropColor by animateColorAsState(
        targetValue = if (heroBitmap != null || !artistMediaAssets?.accentHex.isNullOrBlank()) {
            rawBackdropColor
        } else {
            Color(0xFF121216)
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 420),
        label = "artist_backdrop_color"
    )
    val pageTopColor = animatedBackdropColor
    val pageMidColor = lerp(animatedBackdropColor, Color(0xFF0A0A0C), 0.34f)
    val pageBottomColor = lerp(animatedBackdropColor, Color(0xFF060608), 0.56f)
    val pageBackdropBrush = remember(pageTopColor, pageMidColor, pageBottomColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to pageTopColor,
                0.52f to pageTopColor,
                0.78f to pageMidColor,
                1.0f to pageBottomColor
            )
        )
    }
    val bottomScrimController = LocalFloatingChromeScrimController.current
    LaunchedEffect(bottomScrimController, pageBottomColor) {
        bottomScrimController?.color = pageBottomColor
    }
    DisposableEffect(bottomScrimController) {
        onDispose {
            bottomScrimController?.color = null
        }
    }
    val readablePageColorScheme = remember(cs, pageTopColor) {
        val readablePrimary = if (cs.primary.luminance() < 0.14f) Color.White else cs.primary
        cs.copy(
            primary = readablePrimary,
            background = pageTopColor,
            surface = pageTopColor,
            surfaceContainer = Color.White.copy(alpha = 0.08f),
            surfaceContainerHigh = Color.White.copy(alpha = 0.12f),
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.72f),
            outlineVariant = Color.White.copy(alpha = 0.16f)
        )
    }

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

    val shareStoryHandler = LocalShareStoryHandler.current

    fun shareArtist() {
        val page = artistPage ?: return
        if (shareStoryHandler != null) {
            val subtitle = page.monthlyListenersText?.takeIf { it.isNotBlank() }
                ?: page.subscriberCountText?.takeIf { it.isNotBlank() }
            shareStoryHandler.onShareArtist(
                ArtistSharePayload(
                    artistId = page.artistId,
                    name = page.name,
                    subtitle = subtitle,
                    imageUrl = effectiveBannerUrl,
                    logoUrl = artistMediaAssets?.logoUrl
                )
            )
            return
        }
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

    MaterialTheme(colorScheme = readablePageColorScheme) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackdropBrush)
    ) {
        when {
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
                            LiquidGlassActionPillButton(
                                onClick = onRetry,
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
            }

            else -> {
                val topSongs = artistPage?.topSongs.orEmpty()
                val albums = artistPage?.albums.orEmpty()
                val singlesAndEps = artistPage?.singlesAndEps.orEmpty()
                val featuredOn = artistPage?.featuredOn.orEmpty()
                val formattedSubscribers = remember(artistPage?.subscriberCountText) {
                    artistPage?.subscriberCountText?.let { InnerTubeParser.formatSubscriberCount(it) }
                }
                val monthlyListenersText = artistPage?.monthlyListenersText
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val showFallbackPersonIcon = !isLoading &&
                    !isHeroImageLoading &&
                    !isFetchingArtistMedia &&
                    heroBitmap == null &&
                    loopingVideoUrl.isNullOrBlank()

                val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current
                val actionAmbientBackdrop = rememberLiquidGlassBackdropState()
                if (liquidGlass) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .captureLiquidGlassBackdrop(actionAmbientBackdrop, enabled = true, snapshotKey = pageTopColor)
                            .background(pageBackdropBrush)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        lerp(pageTopColor, Color.White, 0.22f).copy(alpha = 0.28f),
                                        Color.Transparent
                                    ),
                                    radius = 900f
                                )
                            )
                    )
                }
                val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
                val isArtistVideoPlaying = !loopingVideoUrl.isNullOrBlank() && !isNowPlayingExpanded
                val artistVideoRefreshTick = rememberVideoBackdropRefreshTick(
                    isVideoActivelyPlaying = isArtistVideoPlaying && liquidGlass,
                    fps = 30
                )
                val overscrollState = rememberIosOverscrollState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .captureLiquidGlassBackdrop(
                            state = pageBackdrop,
                            enabled = liquidGlass || progressiveBlurTopBar,
                            drawLiveContent = isArtistVideoPlaying,
                            refreshTick = artistVideoRefreshTick
                        )
                        .background(pageBackdropBrush)
                        .iosElasticOverscroll(
                            state = overscrollState,
                            translateTop = false
                        ),
                    contentPadding = PaddingValues(bottom = floatingBottomInset + 24.dp)
                ) {
                    item(key = "artist_banner_header", contentType = "header") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Full-bleed edge-to-edge fixed-height artist hero banner (extends smoothly from y = 0 on downward pull)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(404.dp)
                                    .background(pageTopColor)
                            ) {
                                // Hero photo / looping video / gradients scale uniformly from top-center (y = 0)
                                // so pulling downward extends the backdrop cleanly without detaching or warping.
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .iosHeroOverscrollExtend(overscrollState)
                                ) {
                                // Smooth dark gradient shimmer while loading — never flashes track cover or Person icon
                                val heroAlpha by animateFloatAsState(
                                    targetValue = if (heroBitmap != null) 1f else 0f,
                                    animationSpec = tween(
                                        durationMillis = if (heroStartedFromCache || reducedMotion) 0 else 320
                                    ),
                                    label = "artist_hero_crossfade"
                                )
                                if (heroAlpha < 0.99f && !showFallbackPersonIcon) {
                                    ArtistHeroShimmerPlaceholder(
                                        baseColor = pageTopColor,
                                        reducedMotion = reducedMotion,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                // Real artist photo with direct 0 -> 1 crossfade over dark shimmer
                                val loadedHero = heroBitmap
                                if (loadedHero != null) {
                                    val heroImageBitmap = remember(loadedHero) { loadedHero.asImageBitmap() }
                                    Image(
                                        bitmap = heroImageBitmap,
                                        contentDescription = artistPage?.name,
                                        contentScale = ContentScale.Crop,
                                        alignment = BiasAlignment(0f, -0.22f),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = heroAlpha }
                                            .sharedArtworkElement(
                                                key = sharedArtworkKey,
                                                animatedVisibilityScope = animatedVisibilityScope
                                            )
                                    )
                                }

                                // Fallback Person icon ONLY if artist truly has no photo URL or request failed
                                if (showFallbackPersonIcon) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0xFF1A1A20)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Person,
                                            contentDescription = artistPage?.name,
                                            tint = Color.White.copy(alpha = 0.45f),
                                            modifier = Modifier.size(64.dp)
                                        )
                                    }
                                }

                                // Looping official Apple Music artist video (smoothly fades in on first rendered frame)
                                if (!loopingVideoUrl.isNullOrBlank()) {
                                    AnimatedCoverVideo(
                                        hlsUrl = loopingVideoUrl,
                                        isPlaying = !isNowPlayingExpanded,
                                        trackKey = "artist_vid_${artistIdKey}_$loopingVideoUrl",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                // Top status-bar scrim for legibility over bright artist banners/videos
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .align(Alignment.TopCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to Color.Black.copy(alpha = 0.64f),
                                                    0.36f to Color.Black.copy(alpha = 0.38f),
                                                    0.70f to Color.Black.copy(alpha = 0.14f),
                                                    1.0f to Color.Transparent
                                                )
                                            )
                                        )
                                )

                                // Smooth multi-stop ease-out bottom dissolve seamlessly into pageTopColor
                                // (extends cleanly over both static photos and looping videos with zero seam)
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.00f to Color.Transparent,
                                                    0.36f to Color.Transparent,
                                                    0.50f to pageTopColor.copy(alpha = 0.14f),
                                                    0.62f to pageTopColor.copy(alpha = 0.36f),
                                                    0.74f to pageTopColor.copy(alpha = 0.64f),
                                                    0.84f to pageTopColor.copy(alpha = 0.86f),
                                                    0.92f to pageTopColor.copy(alpha = 0.96f),
                                                    0.97f to pageTopColor,
                                                    1.00f to pageTopColor
                                                )
                                            )
                                        )
                                )

                                // Centered official Artist Logo (when enabled & available) or bold Artist Name text
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .iosHeroContentOverscrollShift(overscrollState)
                                        .padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    val displayLogo = if (artistLogosEnabled) artistLogoBitmap else null
                                    Crossfade(
                                        targetState = displayLogo,
                                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 260),
                                        label = "artist_logo_title_crossfade"
                                    ) { logoBmp ->
                                        if (logoBmp != null) {
                                            val logoImage = remember(logoBmp) { logoBmp.asImageBitmap() }
                                            Image(
                                                bitmap = logoImage,
                                                contentDescription = artistPage?.name,
                                                contentScale = ContentScale.Fit,
                                                colorFilter = if (artistLogoNeedsWhiteTint) {
                                                    ColorFilter.tint(Color.White)
                                                } else {
                                                    null
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth(0.78f)
                                                    .heightIn(min = 38.dp, max = 78.dp)
                                            )
                                        } else {
                                            Text(
                                                text = artistPage?.name.orEmpty(),
                                                style = MaterialTheme.typography.displaySmall.copy(
                                                    fontSize = 34.sp,
                                                    lineHeight = 38.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = Color.White,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }

                            // Always reserve the fixed-height Action Row during loading so title & buttons NEVER shift
                            if (isLoading || topSongs.isNotEmpty() || onToggleSubscribe != null) {
                                Spacer(modifier = Modifier.height(16.dp))

                                val hasPlayableSongs = topSongs.isNotEmpty()
                                // Centered Action Row: (Shuffle)  [ Play ]  (Subscribe)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .iosHeroContentOverscrollShift(overscrollState)
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (hasPlayableSongs || isLoading) {
                                        LiquidGlassCircleButton(
                                            onClick = {
                                                if (!hasPlayableSongs) return@LiquidGlassCircleButton
                                                if (onShuffleTopSongs != null) {
                                                    onShuffleTopSongs(topSongs)
                                                } else {
                                                    onPlayTopSongs(topSongs.shuffled())
                                                }
                                            },
                                            size = 48.dp,
                                            forceDarkGlass = true,
                                            backdrop = actionAmbientBackdrop,
                                            contentColor = Color.White.copy(alpha = if (hasPlayableSongs) 1f else 0.45f)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Shuffle,
                                                contentDescription = strings.actionShuffle,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }

                                        val playInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = {
                                                if (hasPlayableSongs) onPlayTopSongs(topSongs)
                                            },
                                            enabled = hasPlayableSongs,
                                            interactionSource = playInteraction,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color(0xFF0E0E10),
                                                disabledContainerColor = Color.White.copy(alpha = 0.55f),
                                                disabledContentColor = Color(0xFF0E0E10).copy(alpha = 0.55f)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 30.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .widthIn(min = 148.dp)
                                                .pressScale(playInteraction)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.actionPlay,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    if (onToggleSubscribe != null) {
                                        LiquidGlassCircleButton(
                                            onClick = onToggleSubscribe,
                                            size = 48.dp,
                                            selected = isSubscribed,
                                            forceDarkGlass = true,
                                            backdrop = actionAmbientBackdrop,
                                            contentColor = Color.White
                                        ) {
                                            Icon(
                                                imageVector = if (isSubscribed) {
                                                    MaterialSymbolsRounded.PersonAddFilled
                                                } else {
                                                    MaterialSymbolsRounded.PersonAdd
                                                },
                                                contentDescription = if (isSubscribed) {
                                                    strings.actionSubscribed
                                                } else {
                                                    strings.actionSubscribe
                                                },
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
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
                                    .iosHeroContentOverscrollShift(overscrollState)
                                    .padding(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = readablePageColorScheme.primary)
                            }
                        }
                    }

                    if (topSongs.isNotEmpty()) {
                        item(key = "top_songs_section", contentType = "top_songs_shelf") {
                            // 5 pages × 4 songs, strict 1-page-at-a-time snapping
                            val topSongColumns = remember(topSongs) {
                                topSongs.take(20).chunked(4)
                            }
                            val topSongsPagerState = rememberPagerState(pageCount = { topSongColumns.size })
                            val topSongsSnapFling = PagerDefaults.flingBehavior(
                                state = topSongsPagerState,
                                pagerSnapDistance = PagerSnapDistance.atMost(1)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .iosHeroContentOverscrollShift(overscrollState)
                            ) {
                                Text(
                                    text = strings.artistTopSongs,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = readablePageColorScheme.onSurface,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 20.dp,
                                        bottom = 8.dp
                                    )
                                )
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val hasMultiplePages = topSongColumns.size > 1
                                    val colWidth = if (hasMultiplePages) maxWidth * 0.89f else maxWidth
                                    val trailingSnapPadding = if (hasMultiplePages) {
                                        (maxWidth - colWidth).coerceAtLeast(16.dp)
                                    } else {
                                        0.dp
                                    }
                                    HorizontalPager(
                                        state = topSongsPagerState,
                                        pageSize = PageSize.Fixed(colWidth),
                                        contentPadding = PaddingValues(end = trailingSnapPadding),
                                        flingBehavior = topSongsSnapFling,
                                        beyondViewportPageCount = 1,
                                        key = { pageIdx ->
                                            "artist_top_col_${pageIdx}_${topSongColumns.getOrNull(pageIdx)?.firstOrNull()?.videoId}"
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { pageIdx ->
                                        val columnTracks = topSongColumns.getOrNull(pageIdx) ?: return@HorizontalPager
                                        Column(modifier = Modifier.fillMaxWidth()) {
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
                                                    endPadding = if (hasMultiplePages) 0.dp else 4.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (albums.isNotEmpty()) {
                        item(key = "discography_albums_section", contentType = "carousel") {
                            Box(modifier = Modifier.fillMaxWidth().iosHeroContentOverscrollShift(overscrollState)) {
                                DiscographyCarouselSection(
                                    title = strings.tabAlbums,
                                    items = albums,
                                    onAlbumClick = onAlbumClick,
                                    onShowAllClick = {
                                        val req = FullDiscographyRequest(
                                            title = strings.tabAlbums,
                                            initialItems = albums,
                                            browseId = artistPage?.albumsBrowseId,
                                            params = artistPage?.albumsParams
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
                    }

                    if (singlesAndEps.isNotEmpty()) {
                        item(key = "discography_singles_section", contentType = "carousel") {
                            Box(modifier = Modifier.fillMaxWidth().iosHeroContentOverscrollShift(overscrollState)) {
                                DiscographyCarouselSection(
                                    title = strings.artistSingles,
                                    items = singlesAndEps,
                                    onAlbumClick = onAlbumClick,
                                    onShowAllClick = {
                                        val req = FullDiscographyRequest(
                                            title = strings.artistSingles,
                                            initialItems = singlesAndEps,
                                            browseId = artistPage?.singlesBrowseId,
                                            params = artistPage?.singlesParams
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
                    }

                    if (featuredOn.isNotEmpty()) {
                        item(key = "discography_featured_on_section", contentType = "carousel") {
                            Box(modifier = Modifier.fillMaxWidth().iosHeroContentOverscrollShift(overscrollState)) {
                                DiscographyCarouselSection(
                                    title = strings.artistFeaturedOn,
                                    items = featuredOn,
                                    onAlbumClick = onAlbumClick,
                                    onShowAllClick = {
                                        val req = FullDiscographyRequest(
                                            title = strings.artistFeaturedOn,
                                            initialItems = featuredOn,
                                            browseId = "${com.amil.treblewave.data.repository.MusicRepository.ARTIST_FEATURED_ON_BROWSE_PREFIX}${artistPage?.artistId.orEmpty()}",
                                            params = artistPage?.name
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
                    }

                    val similarArtists = artistPage?.similarArtists.orEmpty()
                    if (similarArtists.isNotEmpty()) {
                        item(key = "artist_fans_also_like_section", contentType = "carousel") {
                            Box(modifier = Modifier.fillMaxWidth().iosHeroContentOverscrollShift(overscrollState)) {
                                SimilarArtistsCarouselSection(
                                    title = strings.artistFansAlsoLike,
                                    artists = similarArtists,
                                    onArtistClick = { similar -> onArtistClick?.invoke(similar) }
                                )
                            }
                        }
                    }

                    val bioText = artistPage?.description?.trim()?.takeIf { it.isNotEmpty() }
                    if (bioText != null || monthlyListenersText != null || formattedSubscribers != null) {
                        item(key = "artist_about_section", contentType = "about") {
                            Box(modifier = Modifier.fillMaxWidth().iosHeroContentOverscrollShift(overscrollState)) {
                                ArtistAboutSection(
                                    monthlyListenersText = monthlyListenersText,
                                    subscriberCountText = formattedSubscribers,
                                    description = bioText,
                                    isBioExpanded = isBioExpanded,
                                    isBioTruncated = isBioTruncated,
                                    onBioTruncated = { isBioTruncated = true },
                                    onToggleBioExpanded = { isBioExpanded = !isBioExpanded },
                                    showMoreLabel = strings.actionShowMore,
                                    showLessLabel = strings.actionShowLess
                                )
                            }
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
        val buttonIconTint = Color.White
        ProgressiveBlurTopBarOverlay(
            backdrop = pageBackdrop,
            enabled = progressiveBlurTopBar,
            isDark = true,
            solidBackgroundColor = pageTopColor,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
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
                val backTouch = rememberLiquidGlassTouchState()
                val backScale by animateFloatAsState(
                    targetValue = if (!reducedMotion && backTouch.isPressed) 0.90f else 1f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    ),
                    label = "artist_back_scale"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = backScale
                            scaleY = backScale
                        }
                        .liquidGlassTouchObserver(backTouch, enabled = liquidGlass)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark = true),
                                    isDark = true,
                                    backdrop = pageBackdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = Color(0xFF141822)
                                )
                            } else {
                                Modifier.standardTopCornerCircle(overDarkMedia = true)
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

                // Only top-left Back & top-right 3-dot buttons follow during scroll
                Spacer(modifier = Modifier.weight(1f))

                if (artistPage != null) {
                    val moreTouch = rememberLiquidGlassTouchState()
                    val moreScale by animateFloatAsState(
                        targetValue = if (!reducedMotion && moreTouch.isPressed) 0.90f else 1f,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                        ),
                        label = "artist_more_scale"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .graphicsLayer {
                                scaleX = moreScale
                                scaleY = moreScale
                            }
                            .onGloballyPositioned { artistMenuAnchorHolder.value = it.boundsInWindow() }
                            .liquidGlassTouchObserver(moreTouch, enabled = liquidGlass)
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = CircleShape,
                                        fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark = true),
                                        isDark = true,
                                        backdrop = pageBackdrop,
                                        cornerRadius = 21.dp,
                                        tintColor = Color(0xFF141822)
                                    )
                                } else {
                                    Modifier.standardTopCornerCircle(overDarkMedia = true)
                                }
                            )
                            .clickable { showArtistMenu = true }
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.MoreVert,
                            contentDescription = "More options",
                            tint = buttonIconTint,
                            modifier = Modifier.size(21.dp)
                        )
                        LiquidGlassAnchoredDropdownMenu(
                            expanded = showArtistMenu,
                            onDismissRequest = { showArtistMenu = false },
                            anchorBoundsInWindow = artistMenuAnchorHolder.value,
                            minWidth = 210.dp,
                            maxWidth = 264.dp,
                            maxHeight = 280.dp
                        ) {
                            val menuItemColor = if (isDarkTheme) Color.White else Color.Black
                            if (artistPage.topSongs.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = strings.menuStartRadio,
                                            color = menuItemColor
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Radio,
                                            contentDescription = null,
                                            tint = menuItemColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showArtistMenu = false
                                        val seed = artistPage.topSongs.firstOrNull()
                                        if (seed != null) {
                                            if (onStartArtistRadio != null) {
                                                onStartArtistRadio(seed)
                                            } else {
                                                onPlayTopSongs(artistPage.topSongs)
                                            }
                                        }
                                    }
                                )
                            }
                            if (onToggleSubscribe != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isSubscribed) strings.actionSubscribed else strings.actionSubscribe,
                                            color = menuItemColor
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isSubscribed) MaterialSymbolsRounded.PersonAddFilled else MaterialSymbolsRounded.PersonAdd,
                                            contentDescription = null,
                                            tint = menuItemColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showArtistMenu = false
                                        onToggleSubscribe()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = strings.menuShare,
                                        color = menuItemColor
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Share,
                                        contentDescription = null,
                                        tint = menuItemColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showArtistMenu = false
                                    shareArtist()
                                }
                            )
                        }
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
}

@Composable
private fun ArtistHeroShimmerPlaceholder(
    baseColor: Color,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val highlight = lerp(baseColor, Color.White, 0.08f)
    val deepBase = lerp(baseColor, Color(0xFF0A0A0E), 0.35f)
    if (reducedMotion) {
        Box(
            modifier = modifier.background(
                Brush.verticalGradient(listOf(highlight, deepBase))
            )
        )
        return
    }
    val infiniteTransition = rememberInfiniteTransition(label = "artist_hero_shimmer")
    val shift by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "artist_shimmer_shift"
    )
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to deepBase,
                    0.35f to deepBase,
                    0.50f to highlight,
                    0.65f to deepBase,
                    1.0f to deepBase
                ),
                start = Offset(shift * 900f - 450f, 0f),
                end = Offset(shift * 900f + 450f, 900f)
            )
        )
    )
}

/**
 * Samples opaque pixels of a transparent artist logo PNG to determine if the wordmark uses
 * very dark ink (< 0.16 average luminance) that would blend into a dark hero dissolve scrim.
 */
private fun isArtistLogoVeryDark(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val stepX = (w / 24).coerceAtLeast(1)
    val stepY = (h / 12).coerceAtLeast(1)
    var lumSum = 0.0
    var opaqueCount = 0
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val argb = bitmap.getPixel(x, y)
            val alpha = (argb ushr 24) and 0xFF
            if (alpha > 80) {
                val r = ((argb shr 16) and 0xFF) / 255.0
                val g = ((argb shr 8) and 0xFF) / 255.0
                val b = (argb and 0xFF) / 255.0
                lumSum += 0.2126 * r + 0.7152 * g + 0.0722 * b
                opaqueCount++
            }
            x += stepX
        }
        y += stepY
    }
    return opaqueCount > 8 && (lumSum / opaqueCount.toDouble()) < 0.16
}

private val LEADING_STAT_COUNT_REGEX = Regex("""^\s*([0-9][0-9.,]*\s*[KMBkmb]?\+?)""")

@Composable
private fun ArtistAboutSection(
    monthlyListenersText: String?,
    subscriberCountText: String?,
    description: String?,
    isBioExpanded: Boolean,
    isBioTruncated: Boolean,
    onBioTruncated: () -> Unit,
    onToggleBioExpanded: () -> Unit,
    showMoreLabel: String,
    showLessLabel: String
) {
    val cs = MaterialTheme.colorScheme
    val monthlyValue = remember(monthlyListenersText) {
        monthlyListenersText?.let { raw ->
            LEADING_STAT_COUNT_REGEX.find(raw)?.groupValues?.getOrNull(1)?.trim() ?: raw
        }
    }
    val subscribersValue = remember(subscriberCountText) {
        subscriberCountText?.let { raw ->
            LEADING_STAT_COUNT_REGEX.find(raw)?.groupValues?.getOrNull(1)?.trim() ?: raw
        }
    }

    val aboutStrings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 26.dp)
    ) {
        Text(
            text = aboutStrings.artistAbout,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface
        )

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (monthlyValue != null || subscribersValue != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (monthlyValue != null) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = monthlyValue,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = aboutStrings.artistMonthlyListeners,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (subscribersValue != null) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = subscribersValue,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = aboutStrings.artistSubscribers,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if ((monthlyValue != null || subscribersValue != null) && !description.isNullOrBlank()) {
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                }

                if (!description.isNullOrBlank()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = if (isBioExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { layoutResult ->
                                if (!isBioExpanded && layoutResult.hasVisualOverflow) {
                                    onBioTruncated()
                                }
                            },
                            modifier = Modifier.clickable {
                                if (isBioTruncated || isBioExpanded || description.length > 160) {
                                    onToggleBioExpanded()
                                }
                            }
                        )
                        if (isBioTruncated || isBioExpanded || description.length > 160) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isBioExpanded) showLessLabel else showMoreLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                                modifier = Modifier
                                    .clickable(onClick = onToggleBioExpanded)
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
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
                val cardBoundsHolder = remember { BoundsHolder() }
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.openCollection(album, null, cardBoundsHolder.value) } },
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
                val cardBoundsHolder = remember { BoundsHolder() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(108.dp)
                        .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.openArtist(similar, cardBoundsHolder.value) } },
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
                        fontWeight = FontWeight.Bold,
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
                val merged = (request.initialItems + fetched).distinctBy { it.playlistId }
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
                .iosElasticOverscroll()
        ) {
            item(span = { GridItemSpan(2) }, key = "discography_scrollable_title") {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text(
                        text = request.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (artistName.isNotBlank()) {
                        Text(
                            text = artistName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            gridItems(
                items = items,
                key = { "full_disco_${it.playlistId}" }
            ) { album ->
                val cardBoundsHolder = remember { BoundsHolder() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { cardBoundsHolder.value = it.boundsInWindow() }
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.openCollection(album, null, cardBoundsHolder.value) } },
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
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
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
                                    Modifier.standardTopCornerCircle()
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

