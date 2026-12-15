package com.amil.treblewave.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.preferences.NowPlayingBackgroundStyle
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.RelatedContent
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.liquidGlassBackdropSurface
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val SHARED_SKIP_BOX_SIZE = 58.dp
private val SHARED_SKIP_ICON_SIZE = 44.dp
private val SHARED_PODCAST_SKIP_ICON_SIZE = 38.dp
private val SHARED_PLAY_BOX_SIZE = 72.dp
private val SHARED_PLAY_ICON_SIZE = 60.dp
private val SHARED_BUFFERING_ICON_SIZE = 38.dp

private fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private data class SharedBottomControlGaps(
    val scrubberToTransportGapDp: Dp,
    val transportBottomGapDp: Dp,
    val estimatedPlayCenterYPx: Float
)

private fun computeSharedBottomControlGaps(
    screenHeightPx: Float,
    navBarInsetBottomPx: Float,
    unifiedControlsTopPx: Float,
    density: androidx.compose.ui.unit.Density
): SharedBottomControlGaps = with(density) {
    val availableBelowLyricDp = (screenHeightPx - navBarInsetBottomPx - unifiedControlsTopPx).toDp() - 104.dp
    // Scrubber+timestamps (~48dp) + min gap (10dp) + transport (72dp) + action bar (~72dp) = 202dp
    val excessDp = (availableBelowLyricDp - 202.dp).coerceAtLeast(0.dp)
    val transportBottomGapDp = (14.dp + excessDp * 0.44f).coerceIn(14.dp, 52.dp)
    val scrubberToTransportGapDp = (10.dp + excessDp * 0.10f).coerceIn(10.dp, 18.dp)
    // Exact fallback center Y of Play/Pause button inside the full-screen ExpandedNowPlayingLayer
    val actionBarEstimatePx = 72.dp.toPx()
    val estimatedPlayCenterYPx = (
        screenHeightPx -
            navBarInsetBottomPx -
            actionBarEstimatePx -
            transportBottomGapDp.toPx() -
            (SHARED_PLAY_BOX_SIZE.toPx() * 0.5f)
        ).coerceAtLeast(unifiedControlsTopPx + 140.dp.toPx())
    SharedBottomControlGaps(
        scrubberToTransportGapDp = scrubberToTransportGapDp,
        transportBottomGapDp = transportBottomGapDp,
        estimatedPlayCenterYPx = estimatedPlayCenterYPx
    )
}

enum class PlayerSheetAnchor {
    Collapsed,
    Expanded
}

private enum class UnifiedDragAxis {
    NONE,
    HORIZONTAL,
    VERTICAL,
    IGNORED
}

data class PlayerContainerConfig(
    val backgroundStyle: NowPlayingBackgroundStyle = NowPlayingBackgroundStyle.DEFAULT,
    val lyricsProvider: LyricsProvider = LyricsProvider.AUTO,
    val dynamicColorsEnabled: Boolean = true,
    val edgeToEdgeArtwork: Boolean = true,
    val animatedCoverArtEnabled: Boolean = false,
    val preferredAudioDeviceId: Int? = null
)

data class PlayerContainerActions(
    val onTogglePlayPause: () -> Unit,
    val onSkipPrevious: () -> Unit,
    val onSwipePrevious: () -> Unit = onSkipPrevious,
    val onSkipNext: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onDismissError: () -> Unit,
    val onToggleShuffle: () -> Unit = {},
    val onCycleRepeatMode: () -> Unit = {},
    val onToggleAutoplay: () -> Unit = {},
    val onSelectQueueIndex: (Int) -> Unit = {},
    val onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    val onRemoveQueueItem: (Int) -> Unit = {},
    val onClearQueue: () -> Unit = {},
    val onStartRadio: (Track) -> Unit = {},
    val onSetSleepTimerMinutes: (Int) -> Unit = {},
    val onSetSleepTimerEndOfTrack: () -> Unit = {},
    val onCancelSleepTimer: () -> Unit = {},
    val onFetchLyrics: (suspend (Track, LyricsProvider, Boolean) -> Result<TrackLyrics>)? = null,
    val onSelectLyricsProvider: (LyricsProvider) -> Unit = {},
    val onFetchRelated: (suspend (Track) -> Result<RelatedContent>)? = null,
    val onFetchAnimatedCoverUrl: (suspend (Track) -> String?)? = null,
    val onPlayTrackFromRelated: (Track, List<Track>) -> Unit = { _, _ -> },
    val onOpenArtistFromRelated: (ArtistItem) -> Unit = {},
    val onOpenAlbumOrPlaylistFromRelated: (Playlist) -> Unit = {},
    val onGoToArtist: ((Track) -> Unit)? = null,
    val onGoToArtistByName: ((Track, String) -> Unit)? = null,
    val onGoToAlbum: ((Track) -> Unit)? = null,
    val onToggleLike: (Track) -> Unit = {},
    val onToggleDownload: (Track) -> Unit = {},
    val onSelectAudioOutputDevice: (Int?) -> Unit = {}
)

val FLOATING_NAV_BAR_HEIGHT = 68.dp
val MINI_PLAYER_HEIGHT = 51.dp // Exact 0.75x of FLOATING_NAV_BAR_HEIGHT (68.dp)
val MINI_PLAYER_HORIZONTAL_PADDING = 14.dp
val MINI_PLAYER_CORNER_RADIUS = 25.5.dp // Full pill matching floating nav bar
val FLOATING_NAV_BOTTOM_PADDING = 8.dp
val MINI_PLAYER_NAV_GAP = 8.dp

/**
 * Creates the single `AnchoredDraggableState` driving the unified mini-player <-> Now Playing morph.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberExpandablePlayerState(
    reducedMotion: Boolean = LocalReducedMotion.current
): AnchoredDraggableState<PlayerSheetAnchor> {
    val density = LocalDensity.current
    val decaySpec = rememberSplineBasedDecay<Float>()
    val snapSpec: androidx.compose.animation.core.AnimationSpec<Float> = remember(reducedMotion) {
        if (reducedMotion) {
            tween<Float>(durationMillis = 0)
        } else {
            spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        }
    }
    return remember(density, decaySpec, snapSpec) {
        AnchoredDraggableState(
            initialValue = PlayerSheetAnchor.Collapsed,
            positionalThreshold = { totalDistance: Float -> totalDistance * 0.22f },
            velocityThreshold = { with(density) { 420.dp.toPx() } },
            snapAnimationSpec = snapSpec,
            decayAnimationSpec = decaySpec
        )
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

/**
 * Single unified, 1:1 morphing player surface:
 * - One container morphing continuously (`0f` = Collapsed Mini-Player -> `1f` = Edge-to-Edge Now Playing)
 * - One single shared album artwork composable smoothly interpolating size, X/Y position, and corner radius
 * - Two-stage opacity crossfades (mini controls fade 0..0.22, full controls fade 0.62..1.0)
 * - Strict directional axis locking (`|dx|` vs `|dy|` past `touchSlop`) with floor clamp at `0f`
 * - Zero collapsed recompositions on playback position ticks (`positionMsFlow` only collected when expanded)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun androidx.compose.foundation.layout.BoxScope.ExpandablePlayerContainer(
    playerState: PlayerUiState,
    anchoredState: AnchoredDraggableState<PlayerSheetAnchor>,
    screenWidthPx: Float,
    screenHeightPx: Float,
    likedTrackIds: Set<String>,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    config: PlayerContainerConfig,
    actions: PlayerContainerActions,
    positionMsFlow: Flow<Long> = flowOf(playerState.positionMs),
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val artworkLoader = LocalArtworkLoader.current
    val actionHandler = LocalTrackActionHandler.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val cs = MaterialTheme.colorScheme
    val isDarkTheme = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val liquidGlassBackdrop = LocalLiquidGlassBackdrop.current

    val navBarInsetBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val statusBarInsetTopPx = WindowInsets.statusBars.getTop(density).toFloat()

    val miniPlayerHeightPx = with(density) { MINI_PLAYER_HEIGHT.toPx() }
    val collapsedHorizontalPaddingPx = with(density) { MINI_PLAYER_HORIZONTAL_PADDING.toPx() }
    val floatingNavTotalHeightPx = with(density) {
        (FLOATING_NAV_BAR_HEIGHT + FLOATING_NAV_BOTTOM_PADDING + MINI_PLAYER_NAV_GAP).toPx()
    } + navBarInsetBottomPx
    val collapsedBottomOffsetPx = floatingNavTotalHeightPx
    val travelPx = (screenHeightPx - collapsedBottomOffsetPx - miniPlayerHeightPx).coerceAtLeast(240f)

    // Keep anchors synchronized with exact viewport height & system insets
    SideEffect {
        val currentExpanded = anchoredState.anchors.positionOf(PlayerSheetAnchor.Expanded)
        val currentCollapsed = anchoredState.anchors.positionOf(PlayerSheetAnchor.Collapsed)
        if (currentExpanded != 0f || abs(currentCollapsed - travelPx) > 1f) {
            anchoredState.updateAnchors(
                newAnchors = DraggableAnchors {
                    PlayerSheetAnchor.Expanded at 0f
                    PlayerSheetAnchor.Collapsed at travelPx
                },
                newTarget = anchoredState.targetValue
            )
        }
    }

    val rawTrack = playerState.currentTrack
    val expansionProgress by remember(anchoredState, travelPx) {
        derivedStateOf {
            val offset = anchoredState.offset
            if (offset.isNaN() || travelPx <= 0f) {
                if (anchoredState.currentValue == PlayerSheetAnchor.Expanded) 1f else 0f
            } else {
                (1f - (offset / travelPx)).coerceIn(0f, 1f)
            }
        }
    }

    // Reset to collapsed if playback is cleared
    LaunchedEffect(rawTrack == null) {
        if (rawTrack == null && anchoredState.currentValue != PlayerSheetAnchor.Collapsed) {
            anchoredState.snapTo(PlayerSheetAnchor.Collapsed)
        }
    }

    // Error banner floats cleanly above the mini-player (or above floating nav bar if no track)
    if (playerState.errorMessage != null) {
        val errorBottomOffsetPx = if (rawTrack != null) {
            collapsedBottomOffsetPx + miniPlayerHeightPx + with(density) { 8.dp.toPx() }
        } else {
            collapsedBottomOffsetPx
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(52f)
                .fillMaxWidth()
                .padding(horizontal = MINI_PLAYER_HORIZONTAL_PADDING)
                .padding(bottom = with(density) { errorBottomOffsetPx.toDp() })
                .graphicsLayer {
                    alpha = (1f - expansionProgress / 0.20f).coerceIn(0f, 1f)
                },
            shape = MaterialTheme.shapes.large,
            color = cs.errorContainer,
            contentColor = cs.onErrorContainer,
            tonalElevation = 3.dp,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = playerState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onErrorContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = actions.onDismissError,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Close,
                        contentDescription = "Dismiss error",
                        tint = cs.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (rawTrack == null) return

    val effectiveIsLiked = rawTrack.videoId in likedTrackIds
    val track = remember(rawTrack, effectiveIsLiked) {
        if (rawTrack.isLiked == effectiveIsLiked) rawTrack else rawTrack.copy(isLiked = effectiveIsLiked)
    }

    val resolvedGoToArtist: ((Track) -> Unit)? = actions.onGoToArtist ?: actionHandler?.onGoToArtist
    val resolvedGoToAlbum: ((Track) -> Unit)? = actions.onGoToAlbum ?: actionHandler?.onGoToAlbum
    val downloadProgress = downloadProgressMap[track.videoId]
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState

    var selectedTab by remember { mutableStateOf(NowPlayingTab.PLAYER) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showTrackOptionsSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var trackMenuAnchorBounds by remember { mutableStateOf<Rect?>(null) }

    // Return to main PLAYER tab automatically after fully collapsing
    LaunchedEffect(anchoredState.currentValue) {
        if (anchoredState.currentValue == PlayerSheetAnchor.Collapsed && selectedTab != NowPlayingTab.PLAYER) {
            selectedTab = NowPlayingTab.PLAYER
        }
    }

    val audioOutputState = rememberAudioOutputState(context, config.preferredAudioDeviceId)

    // Resolve optional animated cover art stream URL when toggle is enabled
    var animatedCoverUrl by remember(track.videoId, config.animatedCoverArtEnabled) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(track.videoId, config.animatedCoverArtEnabled, actions.onFetchAnimatedCoverUrl) {
        if (!config.animatedCoverArtEnabled) {
            animatedCoverUrl = null
            return@LaunchedEffect
        }
        val fetcher = actions.onFetchAnimatedCoverUrl ?: return@LaunchedEffect
        animatedCoverUrl = fetcher(track)
    }

    // Blurred full-screen artwork bitmap for Default background mode
    var blurredBgBitmap by remember(track.videoId, config.backgroundStyle) {
        mutableStateOf(
            if (config.backgroundStyle == NowPlayingBackgroundStyle.DEFAULT) {
                artworkLoader?.getCachedBlurredBackground(track.videoId, track.thumbnailUrl)
            } else {
                null
            }
        )
    }
    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader, config.backgroundStyle) {
        if (config.backgroundStyle == NowPlayingBackgroundStyle.DEFAULT && artworkLoader != null) {
            blurredBgBitmap = artworkLoader.loadBlurredBackgroundBitmap(track.videoId, track.thumbnailUrl)
        } else {
            blurredBgBitmap = null
        }
    }

    // Ambient gradient color for Simple mode (or while blurred bitmap loads)
    var rawAmbientColor by remember(track.videoId, config.dynamicColorsEnabled) {
        mutableStateOf(
            if (config.dynamicColorsEnabled) {
                extractAmbientColor(
                    artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 256)
                )
            } else {
                TrebleWaveColors.Black
            }
        )
    }
    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader, config.dynamicColorsEnabled) {
        if (!config.dynamicColorsEnabled) {
            rawAmbientColor = TrebleWaveColors.Black
            return@LaunchedEffect
        }
        val cached = artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 256)
        if (cached != null) {
            rawAmbientColor = extractAmbientColor(cached)
        } else if (artworkLoader != null) {
            val loaded = artworkLoader.loadBitmapForTrack(track.videoId, track.thumbnailUrl, 256)
            rawAmbientColor = extractAmbientColor(loaded)
        }
    }
    val animatedAmbientColor by animateColorAsState(
        targetValue = if (config.dynamicColorsEnabled) rawAmbientColor else TrebleWaveColors.Black,
        animationSpec = TrebleMotion.effectDefault(reducedMotion),
        label = "unified_ambient_cover_color"
    )

    // Preload lyrics for the current track & re-fetch immediately when LyricsProvider changes
    var activeLyricsProvider by remember(track.videoId, config.lyricsProvider) {
        mutableStateOf(config.lyricsProvider)
    }
    var explicitProviderPick by remember(track.videoId) { mutableStateOf(false) }
    var trackLyrics by remember(track.videoId) { mutableStateOf<TrackLyrics?>(null) }
    var isLoadingLyrics by remember(track.videoId) { mutableStateOf(false) }
    LaunchedEffect(track.videoId, activeLyricsProvider, explicitProviderPick) {
        val fetcher = actions.onFetchLyrics
        if (fetcher != null) {
            isLoadingLyrics = true
            val allowFallback = activeLyricsProvider == LyricsProvider.AUTO || !explicitProviderPick
            trackLyrics = fetcher(track, activeLyricsProvider, allowFallback).getOrNull()
            isLoadingLyrics = false
        }
    }

    // Related content state for current track
    var relatedContent by remember(track.videoId) { mutableStateOf<RelatedContent?>(null) }
    var isLoadingRelated by remember(track.videoId) { mutableStateOf(false) }
    LaunchedEffect(track.videoId, selectedTab) {
        val fetcher = actions.onFetchRelated
        if (selectedTab == NowPlayingTab.RELATED && relatedContent == null && fetcher != null) {
            isLoadingRelated = true
            relatedContent = fetcher(track).getOrNull()
            isLoadingRelated = false
        }
    }

    val durationMs = playerState.durationMs.takeIf { it > 0L }
        ?: ((track.durationSeconds ?: 0) * 1000L)

    fun expandPlayer() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        scope.launch {
            anchoredState.animateTo(PlayerSheetAnchor.Expanded)
        }
    }

    fun collapsePlayer() {
        scope.launch {
            anchoredState.animateTo(PlayerSheetAnchor.Collapsed)
        }
    }

    // Predictive Back / Android Back: compose conditionally inside `if (isBackEnabled)` so
    // the callback ALWAYS registers at the top of Android's LIFO OnBackPressedDispatcher
    // ahead of deeper screen BackHandlers (Artist/Album/Settings/Equalizer).
    val isBackEnabled by remember(anchoredState, showSleepTimerSheet, showTrackOptionsSheet, showAudioOutputSheet) {
        derivedStateOf {
            showSleepTimerSheet ||
                showTrackOptionsSheet ||
                showAudioOutputSheet ||
                expansionProgress > 0.02f ||
                anchoredState.targetValue == PlayerSheetAnchor.Expanded
        }
    }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }

    if (isBackEnabled) {
        PredictiveBackHandler(enabled = true) { backEvents ->
            try {
                backEvents.collect { event ->
                    predictiveBackProgress = if (
                        selectedTab == NowPlayingTab.PLAYER &&
                        !showSleepTimerSheet &&
                        !showTrackOptionsSheet &&
                        !showAudioOutputSheet &&
                        !reducedMotion
                    ) {
                        event.progress.coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                }
                predictiveBackProgress = 0f
                when {
                    showTrackOptionsSheet -> showTrackOptionsSheet = false
                    showAudioOutputSheet -> showAudioOutputSheet = false
                    showSleepTimerSheet -> showSleepTimerSheet = false
                    selectedTab != NowPlayingTab.PLAYER -> selectedTab = NowPlayingTab.PLAYER
                    else -> collapsePlayer()
                }
            } catch (_: CancellationException) {
                predictiveBackProgress = 0f
            }
        }
    }

    // Modal sub-sheets (extracted to keep ExpandablePlayerContainer register count low)
    PlayerModalSheets(
        track = track,
        playerState = playerState,
        effectiveDownloadState = effectiveDownloadState,
        downloadProgress = downloadProgress,
        audioOutputState = audioOutputState,
        showSleepTimerSheet = showSleepTimerSheet,
        showAudioOutputSheet = showAudioOutputSheet,
        showTrackOptionsSheet = showTrackOptionsSheet,
        trackMenuAnchorBounds = trackMenuAnchorBounds,
        actions = actions,
        actionHandler = actionHandler,
        resolvedGoToArtist = resolvedGoToArtist,
        resolvedGoToAlbum = resolvedGoToAlbum,
        onDismissSleepTimer = { showSleepTimerSheet = false },
        onDismissAudioOutput = { showAudioOutputSheet = false },
        onDismissTrackOptions = { showTrackOptionsSheet = false },
        onOpenSleepTimerFromOptions = {
            showTrackOptionsSheet = false
            showSleepTimerSheet = true
        },
        onCollapsePlayer = ::collapsePlayer
    )

    // Palette & opaque backgrounds
    val isDarkBackdrop = (config.backgroundStyle == NowPlayingBackgroundStyle.DEFAULT) ||
        config.dynamicColorsEnabled ||
        isDarkTheme

    val npPalette = remember(isDarkBackdrop, cs) {
        if (isDarkBackdrop) {
            NowPlayingPalette(
                isDarkBackdrop = true,
                onBackdrop = Color.White,
                onBackdropVariant = Color.White.copy(alpha = 0.74f),
                onBackdropMuted = Color.White.copy(alpha = 0.46f),
                chipContainer = Color.White.copy(alpha = 0.14f),
                chipSelectedContainer = Color.White.copy(alpha = 0.28f),
                divider = Color.White.copy(alpha = 0.10f),
                playButtonBg = Color.White,
                playButtonContent = Color(0xFF101014),
                skipButtonBg = Color.White.copy(alpha = 0.14f),
                lyricsPillBg = Color.Black.copy(alpha = 0.28f),
                activeRowBg = Color.White.copy(alpha = 0.14f),
                draggedRowBg = Color(0xFF282832),
                seekTrackInactive = Color.White.copy(alpha = 0.24f),
                seekTrackActive = Color.White,
                useTextShadow = true
            )
        } else {
            NowPlayingPalette(
                isDarkBackdrop = false,
                onBackdrop = cs.onSurface,
                onBackdropVariant = cs.onSurfaceVariant,
                onBackdropMuted = cs.onSurfaceVariant.copy(alpha = 0.65f),
                chipContainer = cs.surfaceContainerHigh,
                chipSelectedContainer = cs.secondaryContainer,
                divider = cs.outlineVariant.copy(alpha = 0.45f),
                playButtonBg = cs.primaryContainer,
                playButtonContent = cs.onPrimaryContainer,
                skipButtonBg = cs.surfaceContainerHigh,
                lyricsPillBg = cs.surfaceContainerHigh,
                activeRowBg = cs.secondaryContainer.copy(alpha = 0.55f),
                draggedRowBg = cs.surfaceContainerHighest,
                seekTrackInactive = cs.surfaceContainerHighest,
                seekTrackActive = cs.primary,
                useTextShadow = false
            )
        }
    }

    val simpleBackgroundBrush = if (config.dynamicColorsEnabled) {
        val ambientTop = animatedAmbientColor
        val ambientMid = lerp(animatedAmbientColor, Color(0xFF101010), 0.62f)
        val ambientDeep = lerp(animatedAmbientColor, Color(0xFF0E0E0E), 0.72f)
        val ambientBottom = lerp(animatedAmbientColor, Color(0xFF1C1C1C), 0.50f)
        Brush.verticalGradient(
            0.0f to ambientTop,
            0.42f to ambientMid,
            0.78f to ambientDeep,
            1.0f to ambientBottom
        )
    } else {
        val base = cs.background
        val bottomTint = cs.surfaceContainerLow
        Brush.verticalGradient(
            0.0f to base,
            0.65f to base,
            1.0f to bottomTint
        )
    }

    val darkBackdropScheme = remember(cs) {
        darkColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            primaryContainer = Color.White.copy(alpha = 0.22f),
            onPrimaryContainer = Color.White,
            secondaryContainer = Color.White.copy(alpha = 0.16f),
            onSecondaryContainer = Color.White,
            background = Color(0xFF101014),
            onBackground = Color.White,
            surface = Color(0xFF141418),
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFC4C6D0),
            surfaceContainerLow = Color.White.copy(alpha = 0.08f),
            surfaceContainer = Color.White.copy(alpha = 0.12f),
            surfaceContainerHigh = Color.White.copy(alpha = 0.16f),
            surfaceContainerHighest = Color.White.copy(alpha = 0.22f),
            outlineVariant = Color.White.copy(alpha = 0.14f)
        )
    }

    // Horizontal swipe state: 1:1 mini-player track-name peek & expanded artwork swipe peek
    val miniTextSwipeAnim = remember(track.videoId) { Animatable(0f) }
    var miniTextPageWidthPx by remember { mutableFloatStateOf(with(density) { 220.dp.toPx() }) }
    val latestMiniTextPageWidthPx by rememberUpdatedState(miniTextPageWidthPx.coerceAtLeast(160f))
    val artworkSwipeAnim = remember(track.videoId) { Animatable(0f) }
    val prevTrack = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex - 1)
    }
    val nextTrack = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex + 1)
    }
    val latestHasPrev by rememberUpdatedState(prevTrack != null)
    val latestHasNext by rememberUpdatedState(nextTrack != null)
    val latestSelectedTab by rememberUpdatedState(selectedTab)
    val latestEdgeToEdge by rememberUpdatedState(config.edgeToEdgeArtwork)

    // Precompute exact Expanded hero artwork geometry so single shared cover lands pixel-perfect
    // and Now Playing metadata, lyrics preview, seekbar, and transport buttons stay in the EXACT
    // same position & size whether Edge-to-Edge Album Art is ON or OFF.
    val bottomActionBarReservePx = with(density) { 64.dp.toPx() } + navBarInsetBottomPx
    val expandedBodyHeightPx = (screenHeightPx - bottomActionBarReservePx).coerceAtLeast(320f)
    val classicArtSizePx = min(
        (screenWidthPx - with(density) { 56.dp.toPx() }).coerceAtLeast(with(density) { 200.dp.toPx() }),
        (expandedBodyHeightPx - with(density) { 332.dp.toPx() }).coerceAtLeast(with(density) { 210.dp.toPx() })
    )
    val classicArtTopPx = statusBarInsetTopPx + with(density) { 32.dp.toPx() }
    val unifiedControlsTopPx = (classicArtTopPx + classicArtSizePx + with(density) { 22.dp.toPx() })
        .coerceAtLeast(with(density) { 250.dp.toPx() })
    val edgeArtworkHeightPx = min(
        screenWidthPx,
        (unifiedControlsTopPx + with(density) { 2.dp.toPx() })
    ).coerceAtLeast(with(density) { 240.dp.toPx() })
    val controlsTopPaddingDp = with(density) { unifiedControlsTopPx.toDp() }
    val swipePageSpacingPx = if (config.edgeToEdgeArtwork) {
        screenWidthPx.coerceAtLeast(240f)
    } else {
        (classicArtSizePx + with(density) { 20.dp.toPx() }).coerceAtLeast(240f)
    }

    // Smoothly morph the single shared artwork between hero cover (PLAYER) and 44dp header thumbnail (sub-tabs)
    val compactSubTabProgress by animateFloatAsState(
        targetValue = if (selectedTab != NowPlayingTab.PLAYER) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = 320, easing = FastOutSlowInEasing)
        },
        label = "unified_art_subtab_morph"
    )

    // Effective progress incorporating subtle predictive back gesture preview
    val effectiveProgress = (expansionProgress * (1f - predictiveBackProgress * 0.14f)).coerceIn(0f, 1f)
    val miniControlsInteractive by remember {
        derivedStateOf { expansionProgress <= 0.08f }
    }
    val expandedControlsInteractive by remember {
        derivedStateOf { expansionProgress >= 0.55f }
    }

    // Exact container rect in screen coordinates (tight hit-test bounds so touches outside pass straight through!)
    val currentHPadPx = lerpFloat(collapsedHorizontalPaddingPx, 0f, effectiveProgress)
    val currentBottomPx = lerpFloat(collapsedBottomOffsetPx, 0f, effectiveProgress)
    val currentContainerWPx = (screenWidthPx - 2f * currentHPadPx).coerceAtLeast(1f)
    val currentContainerHPx = lerpFloat(miniPlayerHeightPx, screenHeightPx, effectiveProgress).coerceAtLeast(1f)
    val currentContainerTopPx = (screenHeightPx - currentBottomPx - currentContainerHPx).coerceAtLeast(0f)
    val currentContainerLeftPx = currentHPadPx.coerceAtLeast(0f)

    val latestContainerLeftPx by rememberUpdatedState(currentContainerLeftPx)
    val latestContainerTopPx by rememberUpdatedState(currentContainerTopPx)

    val containerCornerDp: Dp = lerp(MINI_PLAYER_CORNER_RADIUS, 0.dp, effectiveProgress)
    val containerShape = RoundedCornerShape(containerCornerDp)
    val expandedOpaqueBase = if (isDarkBackdrop) Color.Black else cs.background
    val collapsedBaseColor = if (liquidGlass) {
        LiquidGlassStyle.floatingBarFill(cs, isDarkTheme)
    } else {
        cs.surfaceContainerHigh
    }
    // Sync container opacity smoothly with expansion so no empty dark slab pops in mid-drag
    val opaqueProgress = FastOutSlowInEasing.transform((effectiveProgress / 0.58f).coerceIn(0f, 1f))
    val containerBaseColor = lerp(collapsedBaseColor, expandedOpaqueBase, opaqueProgress)
    val collapsedGlassStrength = if (liquidGlass) (1f - effectiveProgress / 0.42f).coerceIn(0f, 1f) else 0f
    val collapsedBorderAlpha = (1f - effectiveProgress / 0.36f).coerceIn(0f, 1f) * if (isDarkTheme) 0.55f else 0.32f
    val collapsedShadowDp = lerp(
        if (isDarkTheme) 6.dp else 4.dp,
        0.dp,
        (effectiveProgress / 0.38f).coerceIn(0f, 1f)
    )
    val subTabHeaderHeightPx = statusBarInsetTopPx + with(density) { 116.dp.toPx() }

    // Strict axis-locked gesture detector in SCREEN coordinates (zero self-feedback while container moves!)
    // Also handles swipe-down from the CompactPlayingHeader when in Lyrics/Queue/Related and guarantees
    // `anchoredState.settle(...)` via try/finally so the sheet can NEVER freeze half-collapsed.
    val unifiedGestureModifier = Modifier.pointerInput(
        track.videoId,
        travelPx,
        swipePageSpacingPx,
        edgeArtworkHeightPx,
        classicArtSizePx,
        classicArtTopPx,
        subTabHeaderHeightPx
    ) {
        val touchSlop = viewConfiguration.touchSlop
        val velocityTracker = VelocityTracker()

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startLocalPos = down.position
            var lastScreenPos = Offset(
                x = down.position.x + latestContainerLeftPx,
                y = down.position.y + latestContainerTopPx
            )
            val startedCollapsed = expansionProgress < 0.08f
            val startedOnPlayerTab = latestSelectedTab == NowPlayingTab.PLAYER
            val startedOnSubTabHeader = !startedCollapsed && !startedOnPlayerTab &&
                startLocalPos.y <= subTabHeaderHeightPx
            val startedInArtworkRegion = if (!startedCollapsed && startedOnPlayerTab) {
                if (latestEdgeToEdge) {
                    startLocalPos.y <= edgeArtworkHeightPx
                } else {
                    startLocalPos.y in (classicArtTopPx - 12f)..(classicArtTopPx + classicArtSizePx + 12f)
                }
            } else {
                false
            }

            var axis = UnifiedDragAxis.NONE
            var didSettleVertical = false
            var totalDx = 0f
            var totalDy = 0f
            velocityTracker.resetTracking()
            velocityTracker.addPosition(down.uptimeMillis, lastScreenPos)

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                        ?: break

                    val currentScreenPos = Offset(
                        x = change.position.x + latestContainerLeftPx,
                        y = change.position.y + latestContainerTopPx
                    )
                    val screenDelta = currentScreenPos - lastScreenPos

                    if (!change.pressed) {
                        when (axis) {
                            UnifiedDragAxis.VERTICAL -> {
                                didSettleVertical = true
                                val vy = velocityTracker.calculateVelocity().y
                                scope.launch {
                                    anchoredState.settle(vy)
                                }
                            }
                            UnifiedDragAxis.HORIZONTAL -> {
                                if (startedCollapsed) {
                                    val vx = velocityTracker.calculateVelocity().x
                                    val pageW = latestMiniTextPageWidthPx
                                    val offset = miniTextSwipeAnim.value
                                    val triggerThreshold = pageW * 0.28f
                                    val goNext = (offset < -triggerThreshold || (vx < -650f && offset < -18f)) && latestHasNext
                                    val goPrev = (offset > triggerThreshold || (vx > 650f && offset > 18f)) && latestHasPrev
                                    val goPrevRestart = (offset > triggerThreshold || (vx > 650f && offset > 18f)) && !latestHasPrev
                                    when {
                                        goNext -> {
                                            scope.launch {
                                                miniTextSwipeAnim.animateTo(
                                                    targetValue = -pageW,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 130)
                                                )
                                                actions.onSkipNext()
                                                miniTextSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrev -> {
                                            scope.launch {
                                                miniTextSwipeAnim.animateTo(
                                                    targetValue = pageW,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 130)
                                                )
                                                actions.onSwipePrevious()
                                                miniTextSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrevRestart -> {
                                            actions.onSwipePrevious()
                                            scope.launch {
                                                miniTextSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                            }
                                        }
                                        else -> {
                                            scope.launch {
                                                miniTextSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                            }
                                        }
                                    }
                                } else {
                                    val vx = velocityTracker.calculateVelocity().x
                                    val offset = artworkSwipeAnim.value
                                    val triggerThreshold = swipePageSpacingPx * 0.24f
                                    val goNext = (offset < -triggerThreshold || (vx < -750f && offset < -24f)) && latestHasNext
                                    val goPrev = (offset > triggerThreshold || (vx > 750f && offset > 24f)) && latestHasPrev
                                    val goPrevRestart = (offset > triggerThreshold || (vx > 750f && offset > 24f)) && !latestHasPrev
                                    when {
                                        goNext -> {
                                            scope.launch {
                                                artworkSwipeAnim.animateTo(
                                                    targetValue = -swipePageSpacingPx,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 140)
                                                )
                                                actions.onSkipNext()
                                                artworkSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrev -> {
                                            scope.launch {
                                                artworkSwipeAnim.animateTo(
                                                    targetValue = swipePageSpacingPx,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 140)
                                                )
                                                actions.onSwipePrevious()
                                                artworkSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrevRestart -> {
                                            actions.onSwipePrevious()
                                            scope.launch {
                                                artworkSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                            }
                                        }
                                        else -> {
                                            scope.launch {
                                                artworkSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                            }
                                        }
                                    }
                                }
                            }
                            UnifiedDragAxis.NONE, UnifiedDragAxis.IGNORED -> Unit
                        }
                        break
                    }

                    // Respect children that already claimed the gesture (PillSeekBar horizontal scrub, LazyColumn scroll)
                    if (axis == UnifiedDragAxis.NONE && change.isConsumed) {
                        axis = UnifiedDragAxis.IGNORED
                        lastScreenPos = currentScreenPos
                        continue
                    }
                    if (axis == UnifiedDragAxis.IGNORED) {
                        lastScreenPos = currentScreenPos
                        continue
                    }

                    lastScreenPos = currentScreenPos
                    if (screenDelta == Offset.Zero) continue

                    totalDx += screenDelta.x
                    totalDy += screenDelta.y

                    if (axis == UnifiedDragAxis.NONE) {
                        val dist = hypot(totalDx, totalDy)
                        if (dist >= touchSlop) {
                            if (startedCollapsed) {
                                when {
                                    abs(totalDx) > abs(totalDy) -> {
                                        axis = UnifiedDragAxis.HORIZONTAL
                                        val pageW = latestMiniTextPageWidthPx
                                        val resistance = when {
                                            totalDx > 0f && !latestHasPrev -> 0.25f
                                            totalDx < 0f && !latestHasNext -> 0.25f
                                            else -> 1f
                                        }
                                        val initialVal = (totalDx * resistance).coerceIn(-pageW, pageW)
                                        scope.launch {
                                            miniTextSwipeAnim.stop()
                                            miniTextSwipeAnim.snapTo(initialVal)
                                        }
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                        change.consume()
                                    }
                                    totalDy < 0f -> {
                                        // Upward drag on collapsed mini-player -> expand 1:1
                                        axis = UnifiedDragAxis.VERTICAL
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        anchoredState.dispatchRawDelta(screenDelta.y)
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                        change.consume()
                                    }
                                    else -> {
                                        // Floor clamp: ignore downward drags on collapsed mini-player
                                        axis = UnifiedDragAxis.IGNORED
                                    }
                                }
                            } else {
                                // Expanded state (Player tab anywhere, or compact header when on Lyrics/Queue/Related)
                                when {
                                    startedInArtworkRegion && abs(totalDx) > abs(totalDy) -> {
                                        axis = UnifiedDragAxis.HORIZONTAL
                                        scope.launch { artworkSwipeAnim.stop() }
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                    }
                                    (startedOnPlayerTab || startedOnSubTabHeader) && abs(totalDy) >= abs(totalDx) -> {
                                        axis = UnifiedDragAxis.VERTICAL
                                        anchoredState.dispatchRawDelta(screenDelta.y)
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                        change.consume()
                                    }
                                    else -> {
                                        axis = UnifiedDragAxis.IGNORED
                                    }
                                }
                            }
                        }
                    } else {
                        when (axis) {
                            UnifiedDragAxis.VERTICAL -> {
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                anchoredState.dispatchRawDelta(screenDelta.y)
                            }
                            UnifiedDragAxis.HORIZONTAL -> {
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                if (startedCollapsed) {
                                    val pageW = latestMiniTextPageWidthPx
                                    val cur = miniTextSwipeAnim.value
                                    val resistance = when {
                                        (cur + screenDelta.x) > 0f && !latestHasPrev -> 0.25f
                                        (cur + screenDelta.x) < 0f && !latestHasNext -> 0.25f
                                        else -> 1f
                                    }
                                    val nextVal = (cur + screenDelta.x * resistance).coerceIn(-pageW, pageW)
                                    scope.launch { miniTextSwipeAnim.snapTo(nextVal) }
                                } else {
                                    val cur = artworkSwipeAnim.value
                                    val resistance = when {
                                        (cur + screenDelta.x) > 0f && !latestHasPrev -> 0.25f
                                        (cur + screenDelta.x) < 0f && !latestHasNext -> 0.25f
                                        else -> 1f
                                    }
                                    val nextVal = (cur + screenDelta.x * resistance)
                                        .coerceIn(-swipePageSpacingPx, swipePageSpacingPx)
                                    scope.launch { artworkSwipeAnim.snapTo(nextVal) }
                                }
                            }
                            UnifiedDragAxis.NONE, UnifiedDragAxis.IGNORED -> Unit
                        }
                    }
                }
            } finally {
                // Guarantee settle even if pointer stream is interrupted/cancelled mid-drag
                if (axis == UnifiedDragAxis.VERTICAL && !didSettleVertical) {
                    val vy = runCatching { velocityTracker.calculateVelocity().y }.getOrDefault(0f)
                    scope.launch { anchoredState.settle(vy) }
                }
            }
        }
    }

    val useHardwareLiquidGlass = liquidGlass &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        liquidGlassBackdrop != null
    val touchShieldSource = remember { MutableInteractionSource() }

    val sharedBottomGaps = remember(screenHeightPx, navBarInsetBottomPx, unifiedControlsTopPx, density) {
        computeSharedBottomControlGaps(
            screenHeightPx = screenHeightPx,
            navBarInsetBottomPx = navBarInsetBottomPx,
            unifiedControlsTopPx = unifiedControlsTopPx,
            density = density
        )
    }
    var measuredExpandedPlayCenterYPx by remember(screenHeightPx, navBarInsetBottomPx) {
        mutableFloatStateOf(0f)
    }
    val resolvedExpandedPlayCenterYPx = if (measuredExpandedPlayCenterYPx > 1f) {
        measuredExpandedPlayCenterYPx
    } else {
        sharedBottomGaps.estimatedPlayCenterYPx
    }

    val sharedArtworkGeometry = remember(
        miniPlayerHeightPx,
        statusBarInsetTopPx,
        screenWidthPx,
        edgeArtworkHeightPx,
        classicArtSizePx,
        classicArtTopPx,
        swipePageSpacingPx
    ) {
        SharedArtworkGeometry(
            miniPlayerHeightPx = miniPlayerHeightPx,
            statusBarInsetTopPx = statusBarInsetTopPx,
            screenWidthPx = screenWidthPx,
            edgeArtworkHeightPx = edgeArtworkHeightPx,
            classicArtSizePx = classicArtSizePx,
            classicArtTopPx = classicArtTopPx,
            swipePageSpacingPx = swipePageSpacingPx
        )
    }

    // Strictly mutually exclusive morph flag (ZERO opacity overlap between mini, morph, and expanded):
    // - Collapsed rest (p <= 0.002): CollapsedMiniPlayerLayer ONLY
    // - Active drag/animation (0.002 < p < 0.998 on PLAYER tab): ContinuousPlayerMorphOverlay ONLY
    // - Expanded rest (p >= 0.998): ExpandedNowPlayingLayer Title/Artist & Play/Pause ONLY
    val isContinuousPlayerMorphing = selectedTab == NowPlayingTab.PLAYER &&
        effectiveProgress > 0.002f &&
        effectiveProgress < 0.998f

    // Single unified morphing container sized & positioned with exact tight bounds (never blocks underlying UI when collapsed)
    Box(
        modifier = modifier
            .align(Alignment.TopStart)
            .zIndex(50f)
            .offset {
                IntOffset(
                    x = currentContainerLeftPx.roundToInt(),
                    y = currentContainerTopPx.roundToInt()
                )
            }
            .size(
                width = with(density) { currentContainerWPx.toDp() },
                height = with(density) { currentContainerHPx.toDp() }
            )
            .shadow(
                elevation = collapsedShadowDp,
                shape = containerShape,
                clip = false,
                ambientColor = if (isDarkTheme) Color.Black else Color.Black.copy(alpha = 0.08f),
                spotColor = if (isDarkTheme) Color.Black else Color.Black.copy(alpha = 0.14f)
            )
            .clip(containerShape)
            .then(
                if (useHardwareLiquidGlass && collapsedGlassStrength > 0.01f) {
                    Modifier
                        .liquidGlassBackdropSurface(
                            backdrop = liquidGlassBackdrop,
                            isDark = isDarkTheme,
                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkTheme),
                            cornerRadius = containerCornerDp,
                            enabled = true,
                            strength = collapsedGlassStrength,
                            blurRadius = if (isDarkTheme) 6.5.dp else 7.dp,
                            bezelWidth = 17.dp,
                            refractionAmount = 15.dp,
                            dispersionAmount = 2.6.dp,
                            tintAlpha = if (isDarkTheme) 0.42f else 0.54f,
                            vibrancy = if (isDarkTheme) 1.18f else 1.12f
                        )
                        // Smoothly crossfade to opaque base in sync with backdrop so no empty dark void hangs mid-drag
                        .background(expandedOpaqueBase.copy(alpha = opaqueProgress))
                        .border(
                            border = LiquidGlassStyle.rimBorder(
                                isDark = isDarkTheme,
                                width = 1.dp,
                                strength = collapsedGlassStrength
                            ),
                            shape = containerShape
                        )
                } else {
                    Modifier
                        .background(containerBaseColor)
                        .then(
                            if (collapsedGlassStrength > 0.01f) {
                                Modifier
                                    .liquidGlassSheen(isDark = isDarkTheme, strength = collapsedGlassStrength)
                                    .border(
                                        border = LiquidGlassStyle.rimBorder(
                                            isDark = isDarkTheme,
                                            width = 1.dp,
                                            strength = collapsedGlassStrength
                                        ),
                                        shape = containerShape
                                    )
                            } else if (collapsedBorderAlpha > 0.01f) {
                                Modifier.border(
                                    width = 0.75.dp,
                                    color = cs.outlineVariant.copy(alpha = collapsedBorderAlpha),
                                    shape = containerShape
                                )
                            } else {
                                Modifier
                            }
                        )
                }
            )
            // Absorb unhandled taps while expanded or animating so touches NEVER pass through to screens below
            .clickable(
                enabled = effectiveProgress > 0.05f,
                interactionSource = touchShieldSource,
                indication = null,
                onClick = {}
            )
            .then(unifiedGestureModifier)
    ) {
        // --- Layer 1: Expanded Opaque Now Playing Backdrop (synced smoothly across 0f..1f) ---
        if (effectiveProgress > 0.01f) {
            ExpandedBackdropLayer(
                effectiveProgress = effectiveProgress,
                simpleBackgroundBrush = simpleBackgroundBrush,
                backgroundStyle = config.backgroundStyle,
                blurredBgBitmap = blurredBgBitmap,
                isSubTabOpen = selectedTab != NowPlayingTab.PLAYER,
                reducedMotion = reducedMotion
            )
        }

        // --- Layer 2: Fixed Full-Screen Now Playing Controls (NEVER compressed inside the shrinking card!) ---
        if (effectiveProgress > 0.01f) {
            Box(
                modifier = Modifier.layout { measurable, _ ->
                    val w = screenWidthPx.roundToInt().coerceAtLeast(1)
                    val h = screenHeightPx.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    val xOff = ((currentContainerWPx - screenWidthPx) * 0.5f).roundToInt()
                    layout(w, h) {
                        placeable.placeRelative(xOff, 0)
                    }
                }
            ) {
                ExpandedNowPlayingLayer(
                    state = ExpandedNowPlayingState(
                        track = track,
                        playerState = playerState,
                        durationMs = durationMs,
                        effectiveProgress = effectiveProgress,
                        compactSubTabProgress = compactSubTabProgress,
                        isMorphingPlayer = isContinuousPlayerMorphing,
                        expandedControlsInteractive = expandedControlsInteractive,
                        controlsTopPaddingDp = controlsTopPaddingDp,
                        scrubberToTransportGapDp = sharedBottomGaps.scrubberToTransportGapDp,
                        transportBottomGapDp = sharedBottomGaps.transportBottomGapDp,
                        selectedTab = selectedTab,
                        npPalette = npPalette,
                        isDarkBackdrop = isDarkBackdrop,
                        darkBackdropScheme = darkBackdropScheme,
                        audioOutputState = audioOutputState,
                        trackLyrics = trackLyrics,
                        isLoadingLyrics = isLoadingLyrics,
                        activeLyricsProvider = activeLyricsProvider,
                        relatedContent = relatedContent,
                        isLoadingRelated = isLoadingRelated,
                        downloadProgressMap = downloadProgressMap
                    ),
                    config = config,
                    actions = actions,
                    positionMsFlow = positionMsFlow,
                    resolvedGoToArtist = resolvedGoToArtist,
                    resolvedGoToAlbum = resolvedGoToAlbum,
                    onSelectTab = { selectedTab = it },
                    onSelectLyricsProvider = { chosen ->
                        activeLyricsProvider = chosen
                        explicitProviderPick = true
                        actions.onSelectLyricsProvider(chosen)
                    },
                    onOpenTrackMenu = { anchor ->
                        trackMenuAnchorBounds = anchor
                        showTrackOptionsSheet = true
                    },
                    onOpenAudioOutput = { showAudioOutputSheet = true },
                    onCollapsePlayer = ::collapsePlayer,
                    onDragDownDelta = { dy -> anchoredState.dispatchRawDelta(dy) },
                    onDragDownRelease = { vy -> scope.launch { anchoredState.settle(vy) } },
                    onExpandedPlayCenterYMeasured = { yPx ->
                        if (yPx > 1f) measuredExpandedPlayCenterYPx = yPx
                    }
                )
            }
        }

        // --- Layer 3: Collapsed Mini-Player Controls Layer (strictly hidden during PLAYER morph -> zero ghost text) ---
        val miniAlpha = when {
            isContinuousPlayerMorphing -> 0f
            selectedTab == NowPlayingTab.PLAYER -> if (effectiveProgress <= 0.002f) 1f else 0f
            else -> (1f - effectiveProgress / 0.16f).coerceIn(0f, 1f)
        }
        if (miniAlpha > 0.005f) {
            CollapsedMiniPlayerLayer(
                track = track,
                prevTrack = prevTrack,
                nextTrack = nextTrack,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                miniAlpha = miniAlpha,
                interactive = miniControlsInteractive,
                miniTextSwipePx = miniTextSwipeAnim.value,
                miniTextPageWidthPx = miniTextPageWidthPx,
                reducedMotion = reducedMotion,
                onPageWidthChanged = { miniTextPageWidthPx = it },
                onExpand = ::expandPlayer,
                onTogglePlayPause = actions.onTogglePlayPause,
                modifier = Modifier.align(Alignment.TopStart)
            )
        }

        // --- Layer 3B: Single-Source-of-Truth Continuous Title/Artist + Play/Pause Morph ---
        if (isContinuousPlayerMorphing) {
            ContinuousPlayerMorphOverlay(
                track = track,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                effectiveProgress = effectiveProgress,
                geometry = sharedArtworkGeometry,
                edgeToEdgeArtwork = config.edgeToEdgeArtwork,
                containerWidthPx = currentContainerWPx,
                containerHeightPx = currentContainerHPx,
                expandedControlsTopPx = unifiedControlsTopPx,
                expandedPlayCenterYPx = resolvedExpandedPlayCenterYPx,
                collapsedTitleColor = cs.onSurface,
                collapsedArtistColor = cs.onSurfaceVariant,
                expandedTitleColor = npPalette.onBackdrop,
                expandedArtistColor = npPalette.onBackdropVariant
            )
        }

        // --- Layer 4: SINGLE SHARED MORPHING ALBUM ARTWORK (Direct diagonal path!) ---
        val currentSwipePx = if (effectiveProgress > 0.85f && selectedTab == NowPlayingTab.PLAYER) {
            artworkSwipeAnim.value
        } else {
            0f
        }
        SharedMorphingArtworkLayer(
            track = track,
            prevTrack = prevTrack,
            nextTrack = nextTrack,
            geometry = sharedArtworkGeometry,
            effectiveProgress = effectiveProgress,
            compactSubTabProgress = compactSubTabProgress,
            currentSwipePx = currentSwipePx,
            edgeToEdgeArtwork = config.edgeToEdgeArtwork,
            animatedCoverArtEnabled = config.animatedCoverArtEnabled,
            animatedCoverUrl = animatedCoverUrl,
            isPlaying = playerState.isPlaying,
            selectedTab = selectedTab
        )
    }
}

private class ExpandedNowPlayingState(
    val track: Track,
    val playerState: PlayerUiState,
    val durationMs: Long,
    val effectiveProgress: Float,
    val compactSubTabProgress: Float,
    val isMorphingPlayer: Boolean,
    val expandedControlsInteractive: Boolean,
    val controlsTopPaddingDp: Dp,
    val scrubberToTransportGapDp: Dp,
    val transportBottomGapDp: Dp,
    val selectedTab: NowPlayingTab,
    val npPalette: NowPlayingPalette,
    val isDarkBackdrop: Boolean,
    val darkBackdropScheme: ColorScheme,
    val audioOutputState: AudioOutputState,
    val trackLyrics: TrackLyrics?,
    val isLoadingLyrics: Boolean,
    val activeLyricsProvider: LyricsProvider,
    val relatedContent: RelatedContent?,
    val isLoadingRelated: Boolean,
    val downloadProgressMap: Map<String, TrackDownloadProgress>
)

private class SharedArtworkGeometry(
    val miniPlayerHeightPx: Float,
    val statusBarInsetTopPx: Float,
    val screenWidthPx: Float,
    val edgeArtworkHeightPx: Float,
    val classicArtSizePx: Float,
    val classicArtTopPx: Float,
    val swipePageSpacingPx: Float
)

@Composable
private fun PlayerModalSheets(
    track: Track,
    playerState: PlayerUiState,
    effectiveDownloadState: DownloadState,
    downloadProgress: TrackDownloadProgress?,
    audioOutputState: AudioOutputState,
    showSleepTimerSheet: Boolean,
    showAudioOutputSheet: Boolean,
    showTrackOptionsSheet: Boolean,
    trackMenuAnchorBounds: Rect?,
    actions: PlayerContainerActions,
    actionHandler: TrackActionHandler?,
    resolvedGoToArtist: ((Track) -> Unit)?,
    resolvedGoToAlbum: ((Track) -> Unit)?,
    onDismissSleepTimer: () -> Unit,
    onDismissAudioOutput: () -> Unit,
    onDismissTrackOptions: () -> Unit,
    onOpenSleepTimerFromOptions: () -> Unit,
    onCollapsePlayer: () -> Unit
) {
    val context = LocalContext.current

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingMs = playerState.sleepTimerRemainingMs,
            isEndOfTrackActive = playerState.sleepTimerEndOfTrack,
            onDismiss = onDismissSleepTimer,
            onSelectMinutes = { mins ->
                actions.onSetSleepTimerMinutes(mins)
                onDismissSleepTimer()
            },
            onSelectEndOfTrack = {
                actions.onSetSleepTimerEndOfTrack()
                onDismissSleepTimer()
            },
            onCancelTimer = {
                actions.onCancelSleepTimer()
                onDismissSleepTimer()
            },
            anchorBoundsInWindow = trackMenuAnchorBounds
        )
    }

    if (showAudioOutputSheet) {
        AudioOutputBottomSheet(
            outputState = audioOutputState,
            onDismiss = onDismissAudioOutput,
            onSelectDevice = { deviceId ->
                actions.onSelectAudioOutputDevice(deviceId)
                onDismissAudioOutput()
            },
            onOpenSystemAudioSettings = {
                onDismissAudioOutput()
                val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_SOUND_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }
            }
        )
    }

    if (showTrackOptionsSheet) {
        val sleepTimerBadge = when {
            playerState.sleepTimerEndOfTrack -> "End of track"
            playerState.sleepTimerRemainingMs != null -> formatMillis(playerState.sleepTimerRemainingMs)
            else -> null
        }

        TrackOptionsBottomSheet(
            track = track,
            effectiveDownloadState = effectiveDownloadState,
            downloadProgress = downloadProgress,
            onDismiss = onDismissTrackOptions,
            onPlayNext = actionHandler?.let { handler ->
                {
                    onDismissTrackOptions()
                    handler.onPlayNext(track)
                }
            },
            onAddToQueue = actionHandler?.let { handler ->
                {
                    onDismissTrackOptions()
                    handler.onAddToQueue(track)
                }
            },
            onAddToPlaylist = actionHandler?.let { handler ->
                {
                    onDismissTrackOptions()
                    handler.onAddToPlaylist(track)
                }
            },
            onToggleLike = {
                actions.onToggleLike(track)
                onDismissTrackOptions()
            },
            onToggleDownload = {
                actions.onToggleDownload(track)
                onDismissTrackOptions()
            },
            onSleepTimerClick = onOpenSleepTimerFromOptions,
            sleepTimerBadge = sleepTimerBadge,
            onGoToArtist = resolvedGoToArtist?.let { goToArtist ->
                {
                    onDismissTrackOptions()
                    goToArtist(track)
                }
            },
            onGoToAlbum = resolvedGoToAlbum?.let { goToAlbum ->
                {
                    onDismissTrackOptions()
                    onCollapsePlayer()
                    goToAlbum(track)
                }
            },
            onStartRadio = {
                onDismissTrackOptions()
                actions.onStartRadio(track)
            },
            onShareTrack = actionHandler?.let { handler ->
                {
                    onDismissTrackOptions()
                    handler.onShareTrack(track)
                }
            },
            anchorBoundsInWindow = trackMenuAnchorBounds
        )
    }
}

@Composable
private fun ExpandedBackdropLayer(
    effectiveProgress: Float,
    simpleBackgroundBrush: Brush,
    backgroundStyle: NowPlayingBackgroundStyle,
    blurredBgBitmap: Bitmap?,
    isSubTabOpen: Boolean,
    reducedMotion: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = FastOutSlowInEasing.transform((effectiveProgress / 0.72f).coerceIn(0f, 1f))
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(simpleBackgroundBrush)
        )

        if (backgroundStyle == NowPlayingBackgroundStyle.DEFAULT) {
            val rawLuminance = remember(blurredBgBitmap) {
                computeBitmapLuminance(blurredBgBitmap)
            }
            val animatedLuminance by animateFloatAsState(
                targetValue = rawLuminance,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 420),
                label = "unified_np_bg_luminance"
            )
            val panelDimExtra by animateFloatAsState(
                targetValue = if (isSubTabOpen) 0.24f else 0f,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 260),
                label = "unified_np_panel_dim"
            )

            val brightnessScale = (0.94f - (animatedLuminance - 0.36f).coerceAtLeast(0f) * 0.42f)
                .coerceIn(0.58f, 0.94f)
            val colorFilter = remember(brightnessScale) {
                val saturationMatrix = ColorMatrix().apply { setToSaturation(1.28f) }
                val brightnessMatrix = ColorMatrix(
                    floatArrayOf(
                        brightnessScale, 0f, 0f, 0f, 0f,
                        0f, brightnessScale, 0f, 0f, 0f,
                        0f, 0f, brightnessScale, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                saturationMatrix.timesAssign(brightnessMatrix)
                ColorFilter.colorMatrix(saturationMatrix)
            }

            Crossfade(
                targetState = blurredBgBitmap,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 480),
                label = "unified_np_blurred_bg_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { bmp ->
                val img = remember(bmp) { bmp?.asImageBitmap() }
                if (img != null) {
                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(10.dp)
                    } else {
                        Modifier
                    }
                    Image(
                        bitmap = img,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.12f
                                scaleY = 1.12f
                            }
                            .then(blurMod)
                    )
                }
            }

            val topAlpha = (0.08f + animatedLuminance * 0.14f + panelDimExtra).coerceIn(0.08f, 0.60f)
            val midAlpha = (0.16f + animatedLuminance * 0.24f + panelDimExtra).coerceIn(0.16f, 0.72f)
            val lowerAlpha = (0.28f + animatedLuminance * 0.24f + panelDimExtra * 0.8f).coerceIn(0.28f, 0.80f)
            val bottomAlpha = (0.40f + animatedLuminance * 0.22f + panelDimExtra * 0.6f).coerceIn(0.40f, 0.86f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = topAlpha),
                            0.46f to Color.Black.copy(alpha = midAlpha),
                            0.76f to Color.Black.copy(alpha = lowerAlpha),
                            1.0f to Color.Black.copy(alpha = bottomAlpha)
                        )
                    )
            )
        }
    }
}

@Composable
private fun ExpandedNowPlayingLayer(
    state: ExpandedNowPlayingState,
    config: PlayerContainerConfig,
    actions: PlayerContainerActions,
    positionMsFlow: Flow<Long>,
    resolvedGoToArtist: ((Track) -> Unit)?,
    resolvedGoToAlbum: ((Track) -> Unit)?,
    onSelectTab: (NowPlayingTab) -> Unit,
    onSelectLyricsProvider: (LyricsProvider) -> Unit,
    onOpenTrackMenu: (Rect?) -> Unit,
    onOpenAudioOutput: () -> Unit,
    onCollapsePlayer: () -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: (Float) -> Unit,
    onExpandedPlayCenterYMeasured: (Float) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val cs = MaterialTheme.colorScheme
    val isDarkTheme = LocalIsDarkTheme.current

    val track = state.track
    val playerState = state.playerState
    val durationMs = state.durationMs
    val selectedTab = state.selectedTab
    val npPalette = state.npPalette
    val expandedControlsInteractive = state.expandedControlsInteractive
    val navBarInsetBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()

    // Collect playback position ONLY while ExpandedNowPlayingLayer is mounted so collapsed
    // Home/Search/Library scrolling experiences ZERO 120ms recompositions.
    val livePositionMs by positionMsFlow.collectAsStateWithLifecycle(initialValue = playerState.positionMs)
    var isDraggingSlider by remember(track.videoId) { mutableStateOf(false) }
    var sliderPositionMs by remember(track.videoId) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(track.videoId) { mutableStateOf<Long?>(null) }
    var seekNonce by remember(track.videoId) { mutableLongStateOf(0L) }

    LaunchedEffect(livePositionMs, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (abs(livePositionMs - target) <= 650L) {
            pendingSeekTargetMs = null
        } else {
            delay(750L)
            if (pendingSeekTargetMs == target) {
                pendingSeekTargetMs = null
            }
        }
    }

    val performSeek: (Long) -> Unit = { targetMs ->
        val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        pendingSeekTargetMs = clamped
        isDraggingSlider = false
        seekNonce++
        actions.onSeekTo(clamped)
    }

    val displayPositionMs = when {
        isDraggingSlider -> sliderPositionMs.toLong()
        pendingSeekTargetMs != null -> pendingSeekTargetMs!!
        else -> livePositionMs
    }

    val lyricsPreviewText = remember(state.trackLyrics, displayPositionMs, strings.lyricsPreview) {
        val lyrics = state.trackLyrics
        if (lyrics != null && lyrics.hasSyncedLyrics) {
            val idx = lyrics.syncedLines.indexOfLast { it.timeMs <= displayPositionMs + 250L }
            val lineText = if (idx >= 0) lyrics.syncedLines[idx].text.trim() else ""
            lineText.ifBlank { strings.lyricsPreview }
        } else {
            strings.lyricsPreview
        }
    }

    // Auto-hide bottom playback chrome while scrolling down through Queue / Lyrics / Related
    var hideBottomChrome by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab, track.videoId) {
        hideBottomChrome = false
    }
    LaunchedEffect(state.effectiveProgress < 0.25f) {
        if (state.effectiveProgress < 0.25f) {
            hideBottomChrome = false
        }
    }
    val effectiveHideChrome = hideBottomChrome && selectedTab != NowPlayingTab.PLAYER
    val chromeHideProgress by animateFloatAsState(
        targetValue = if (effectiveHideChrome) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = 240, easing = FastOutSlowInEasing)
        },
        label = "np_bottom_chrome_auto_hide"
    )

    // Secondary full-player controls stay anchored to their fixed full-screen layout and fade out
    // smoothly once progress drops below ~0.68..0.64 so they never linger or collide during drags.
    val secondaryExpandedAlpha = FastOutSlowInEasing.transform(
        ((state.effectiveProgress - 0.64f) / 0.30f).coerceIn(0f, 1f)
    )
    // Mutually exclusive handoff for Title/Artist & Play/Pause: strictly 0f while morph overlay is active
    val morphHandoffAlpha = when {
        state.isMorphingPlayer -> 0f
        selectedTab == NowPlayingTab.PLAYER -> if (state.effectiveProgress >= 0.998f) 1f else 0f
        else -> secondaryExpandedAlpha
    }

    // Gapless continuous sub-tab transitions (ZERO dark empty gap between PLAYER and Lyrics/Queue):
    val subTabProgress = state.compactSubTabProgress
    val playerMetaAlpha = (1f - subTabProgress / 0.50f).coerceIn(0f, 1f)
    val subTabHeaderAlpha = ((subTabProgress - 0.18f) / 0.60f).coerceIn(0f, 1f)
    val subTabBodyAlpha = ((subTabProgress - 0.12f) / 0.60f).coerceIn(0f, 1f)
    val headerTitleSlidePx = (1f - FastOutSlowInEasing.transform(subTabProgress)) * with(density) { 36.dp.toPx() }
    val playerMetaSlidePx = -FastOutSlowInEasing.transform(subTabProgress) * with(density) { 44.dp.toPx() }

    var lastSubTab by remember { mutableStateOf(NowPlayingTab.LYRICS) }
    if (selectedTab != NowPlayingTab.PLAYER) {
        lastSubTab = selectedTab
    }
    val showSubTabLayer = selectedTab != NowPlayingTab.PLAYER || subTabProgress > 0.05f
    var rootTopInWindowY by remember { mutableFloatStateOf(0f) }
    var measuredCompactHeaderHeightPx by remember { mutableFloatStateOf(0f) }
    var measuredBottomChromeHeightPx by remember { mutableFloatStateOf(with(density) { 244.dp.toPx() }) }
    val compactHeaderTopPaddingDp = with(density) { measuredCompactHeaderHeightPx.toDp() }
    val sharedBaseChromeDp = 48.dp + state.scrubberToTransportGapDp + SHARED_PLAY_BOX_SIZE +
        state.transportBottomGapDp + 74.dp
    val subTabBottomPaddingDp = if (lastSubTab == NowPlayingTab.UP_NEXT) {
        sharedBaseChromeDp + 64.dp
    } else {
        sharedBaseChromeDp + 20.dp
    }
    val scrimColor = if (npPalette.isDarkBackdrop) Color.Black else cs.background
    val subTabScrimAlpha = subTabProgress.coerceIn(0f, 1f) *
        (1f - chromeHideProgress).coerceIn(0f, 1f) *
        secondaryExpandedAlpha

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootTopInWindowY = coords.boundsInWindow().top
            }
    ) {
        // --- Layer A: Full-screen PLAYER metadata + live lyrics preview (fades & rides upward cleanly) ---
        if (playerMetaAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = playerMetaAlpha
                        translationY = playerMetaSlidePx
                    }
            ) {
                UnifiedPlayerMetadataAndPreview(
                    track = track,
                    lyricsPreviewText = lyricsPreviewText,
                    palette = npPalette,
                    controlsTopPadding = state.controlsTopPaddingDp,
                    titleAlpha = morphHandoffAlpha,
                    secondaryAlpha = secondaryExpandedAlpha,
                    interactive = expandedControlsInteractive && selectedTab == NowPlayingTab.PLAYER,
                    onOpenLyrics = { onSelectTab(NowPlayingTab.LYRICS) },
                    onOpenTrackMenu = onOpenTrackMenu,
                    onToggleLike = { actions.onToggleLike(track) },
                    onGoToArtist = resolvedGoToArtist?.let { goToArtist ->
                        { goToArtist(track) }
                    },
                    onGoToArtistByName = actions.onGoToArtistByName?.let { goToSpecific ->
                        { artistName ->
                            onCollapsePlayer()
                            goToSpecific(track, artistName)
                        }
                    },
                    onGoToAlbum = resolvedGoToAlbum?.let { goToAlbum ->
                        {
                            onCollapsePlayer()
                            goToAlbum(track)
                        }
                    }
                )
            }
        }

        // --- Layer B: Sub-Tab Viewport (Lyrics / Up Next / Related) with smooth bottom alpha fade mask ---
        if (showSubTabLayer && subTabBodyAlpha > 0.01f) {
            val chromeVisibleFraction = (1f - chromeHideProgress).coerceIn(0f, 1f) * subTabProgress.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = compactHeaderTopPaddingDp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = subTabBodyAlpha * secondaryExpandedAlpha
                    }
                    .drawWithContent {
                        drawContent()
                        val h = size.height
                        if (h > 8f) {
                            val hiddenFadePx = 36.dp.toPx()
                            val visibleFadePx = (measuredBottomChromeHeightPx + navBarInsetBottomPx + 42.dp.toPx())
                                .coerceAtMost(h * 0.56f)
                            val activeFadePx = lerpFloat(hiddenFadePx, visibleFadePx, chromeVisibleFraction)
                            val fadeStart = (1f - activeFadePx / h).coerceIn(0.38f, 0.96f)
                            val fadeSpan = (1f - fadeStart).coerceAtLeast(0.02f)
                            // Dissolve list items cleanly ABOVE the persistent controls so text/art never clash
                            val midDissolveStop = (fadeStart + fadeSpan * 0.28f).coerceAtMost(0.98f)
                            val fullClearStop = (fadeStart + fadeSpan * 0.56f).coerceAtMost(0.995f)
                            val endAlpha = lerpFloat(0.18f, 0f, chromeVisibleFraction)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.00f to Color.Black,
                                    fadeStart to Color.Black,
                                    midDissolveStop to Color.Black.copy(alpha = lerpFloat(0.65f, 0.34f, chromeVisibleFraction)),
                                    fullClearStop to Color.Black.copy(alpha = endAlpha),
                                    1.00f to Color.Black.copy(alpha = endAlpha)
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            ) {
                val activeSubTab = if (selectedTab != NowPlayingTab.PLAYER) selectedTab else lastSubTab
                AnimatedContent(
                    targetState = activeSubTab,
                    transitionSpec = {
                        val dur = if (reducedMotion) 0 else 160
                        fadeIn(tween(dur)).togetherWith(fadeOut(tween(dur)))
                    },
                    label = "unified_np_subtab_switch"
                ) { tabToRender ->
                    when (tabToRender) {
                        NowPlayingTab.UP_NEXT -> {
                            UpNextQueuePanel(
                                queue = playerState.queue,
                                currentQueueIndex = playerState.currentQueueIndex,
                                palette = npPalette,
                                onClearQueue = actions.onClearQueue,
                                onSelectQueueIndex = actions.onSelectQueueIndex,
                                onMoveQueueItem = actions.onMoveQueueItem,
                                onRemoveQueueItem = actions.onRemoveQueueItem,
                                onScrollDirectionChange = { hide -> hideBottomChrome = hide },
                                bottomContentPadding = subTabBottomPaddingDp
                            )
                        }

                        NowPlayingTab.LYRICS -> {
                            LyricsPanel(
                                trackKey = track.videoId,
                                lyrics = state.trackLyrics,
                                isLoading = state.isLoadingLyrics,
                                currentPositionMs = displayPositionMs,
                                isPlaying = playerState.isPlaying,
                                isBuffering = playerState.isBuffering,
                                isSeeking = pendingSeekTargetMs != null || isDraggingSlider,
                                seekNonce = seekNonce,
                                activeProvider = state.activeLyricsProvider,
                                palette = npPalette,
                                onSelectProvider = onSelectLyricsProvider,
                                onSeekTo = performSeek,
                                onScrollDirectionChange = { hide -> hideBottomChrome = hide },
                                bottomContentPadding = subTabBottomPaddingDp
                            )
                        }

                        NowPlayingTab.RELATED -> {
                            MaterialTheme(
                                colorScheme = if (state.isDarkBackdrop && !isDarkTheme) state.darkBackdropScheme else cs
                            ) {
                                RelatedPanel(
                                    relatedContent = state.relatedContent,
                                    isLoading = state.isLoadingRelated,
                                    currentPlayingVideoId = track.videoId,
                                    downloadProgressMap = state.downloadProgressMap,
                                    palette = npPalette,
                                    onTrackClick = actions.onPlayTrackFromRelated,
                                    onAlbumOrPlaylistClick = { item ->
                                        onCollapsePlayer()
                                        actions.onOpenAlbumOrPlaylistFromRelated(item)
                                    },
                                    onArtistClick = { artist ->
                                        onCollapsePlayer()
                                        actions.onOpenArtistFromRelated(artist)
                                    },
                                    onToggleLike = actions.onToggleLike,
                                    onToggleDownload = actions.onToggleDownload,
                                    onScrollDirectionChange = { hide -> hideBottomChrome = hide },
                                    bottomContentPadding = subTabBottomPaddingDp
                                )
                            }
                        }

                        NowPlayingTab.PLAYER -> Unit
                    }
                }
            }
        }

        // --- Layer C: Top Compact Header (for Lyrics / Queue / Related) ---
        if (showSubTabLayer) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { measuredCompactHeaderHeightPx = it.height.toFloat() }
                    .statusBarsPadding()
            ) {
                CompactPlayingHeader(
                    track = track,
                    palette = npPalette,
                    onClickHeader = {
                        if (expandedControlsInteractive && subTabHeaderAlpha > 0.35f) {
                            onSelectTab(NowPlayingTab.PLAYER)
                        }
                    },
                    onOpenTrackMenu = { anchor ->
                        if (expandedControlsInteractive && subTabHeaderAlpha > 0.35f) {
                            onOpenTrackMenu(anchor)
                        }
                    },
                    onDragDownDelta = onDragDownDelta,
                    onDragDownRelease = onDragDownRelease,
                    renderOwnArtwork = false,
                    contentAlpha = subTabHeaderAlpha * secondaryExpandedAlpha,
                    titleTranslationY = headerTitleSlidePx
                )
                if (lastSubTab == NowPlayingTab.UP_NEXT || lastSubTab == NowPlayingTab.RELATED) {
                    Box(modifier = Modifier.graphicsLayer { alpha = subTabHeaderAlpha * secondaryExpandedAlpha }) {
                        QueueRelatedTabSwitcher(
                            selectedTab = if (selectedTab != NowPlayingTab.PLAYER) selectedTab else lastSubTab,
                            palette = npPalette,
                            onSelectTab = {
                                if (expandedControlsInteractive && subTabHeaderAlpha > 0.35f) onSelectTab(it)
                            }
                        )
                    }
                }
            }
        }

        // --- Layer D0: Dedicated Smooth Bottom Fade Scrim Behind Queue & Lyrics Controls ---
        // Extends generously above the scrubber/Queue toggles and fades out smoothly when controls auto-hide.
        if (subTabScrimAlpha > 0.01f) {
            val scrimHeightDp = with(density) {
                (measuredBottomChromeHeightPx + navBarInsetBottomPx).toDp()
            } + 56.dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(scrimHeightDp)
                    .graphicsLayer { alpha = subTabScrimAlpha }
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.18f to scrimColor.copy(alpha = 0.24f),
                            0.38f to scrimColor.copy(alpha = 0.62f),
                            0.62f to scrimColor.copy(alpha = 0.86f),
                            0.84f to scrimColor.copy(alpha = 0.94f),
                            1.00f to scrimColor.copy(alpha = 0.97f)
                        )
                    )
            )
        }

        // --- Layer D: Shared Persistent Bottom Playback Chrome (Locked to exact same Y across all views) ---
        PersistentPlaybackChrome(
            track = track,
            playerState = playerState,
            displayPositionMs = displayPositionMs,
            durationMs = durationMs,
            selectedTab = selectedTab,
            audioOutputState = state.audioOutputState,
            palette = npPalette,
            scrubberToTransportGapDp = state.scrubberToTransportGapDp,
            transportBottomGapDp = state.transportBottomGapDp,
            secondaryAlpha = secondaryExpandedAlpha,
            playButtonAlpha = morphHandoffAlpha,
            chromeHideProgress = chromeHideProgress,
            measuredHeightPx = measuredBottomChromeHeightPx,
            interactive = expandedControlsInteractive && chromeHideProgress < 0.35f,
            onMeasuredHeight = { h -> if (h > 0f) measuredBottomChromeHeightPx = h },
            onPlayCenterYInWindow = { centerYInWindow ->
                if (state.effectiveProgress >= 0.98f && chromeHideProgress < 0.01f) {
                    val relativeY = centerYInWindow - rootTopInWindowY
                    if (relativeY > 1f) {
                        onExpandedPlayCenterYMeasured(relativeY)
                    }
                }
            },
            onSliderDragChange = { newVal ->
                isDraggingSlider = true
                sliderPositionMs = newVal
            },
            onSliderDragFinished = {
                performSeek(sliderPositionMs.toLong())
            },
            onSeekDirect = performSeek,
            onTogglePlayPause = actions.onTogglePlayPause,
            onSkipPrevious = actions.onSkipPrevious,
            onSkipNext = actions.onSkipNext,
            onToggleShuffle = actions.onToggleShuffle,
            onCycleRepeatMode = actions.onCycleRepeatMode,
            onToggleAutoplay = actions.onToggleAutoplay,
            onToggleLyrics = {
                if (expandedControlsInteractive) {
                    onSelectTab(
                        if (selectedTab == NowPlayingTab.LYRICS) {
                            NowPlayingTab.PLAYER
                        } else {
                            NowPlayingTab.LYRICS
                        }
                    )
                }
            },
            onOpenAudioOutput = {
                if (expandedControlsInteractive) onOpenAudioOutput()
            },
            onToggleQueue = {
                if (expandedControlsInteractive) {
                    onSelectTab(
                        if (selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED) {
                            NowPlayingTab.PLAYER
                        } else {
                            NowPlayingTab.UP_NEXT
                        }
                    )
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )
    }
}

@Composable
private fun PersistentPlaybackChrome(
    track: Track,
    playerState: PlayerUiState,
    displayPositionMs: Long,
    durationMs: Long,
    selectedTab: NowPlayingTab,
    audioOutputState: AudioOutputState,
    palette: NowPlayingPalette,
    scrubberToTransportGapDp: Dp,
    transportBottomGapDp: Dp,
    secondaryAlpha: Float,
    playButtonAlpha: Float,
    chromeHideProgress: Float,
    measuredHeightPx: Float,
    interactive: Boolean,
    onMeasuredHeight: (Float) -> Unit,
    onPlayCenterYInWindow: (Float) -> Unit,
    onSliderDragChange: (Float) -> Unit,
    onSliderDragFinished: () -> Unit,
    onSeekDirect: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val subtleTextShadow = remember(palette.useTextShadow) {
        if (palette.useTextShadow) {
            Shadow(
                color = Color.Black.copy(alpha = 0.42f),
                offset = Offset(0f, 1.5f),
                blurRadius = 8f
            )
        } else {
            null
        }
    }

    val chromeAlpha = (1f - chromeHideProgress).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onMeasuredHeight(it.height.toFloat()) }
            .graphicsLayer {
                translationY = chromeHideProgress * (measuredHeightPx + 64f)
                alpha = chromeAlpha
            }
    ) {
        // Inline thumb-zone Queue toggles expand UPWARD above the scrubber so scrubber & transport
        // remain locked at the exact same vertical offset across Now Playing, Lyrics, and Queue.
        AnimatedVisibility(
            visible = selectedTab == NowPlayingTab.UP_NEXT,
            enter = fadeIn(tween(if (reducedMotion) 0 else 180)) + expandVertically(tween(if (reducedMotion) 0 else 200)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 140)) + shrinkVertically(tween(if (reducedMotion) 0 else 180))
        ) {
            QueueThumbZoneTogglesRow(
                shuffleEnabled = playerState.shuffleEnabled,
                repeatMode = playerState.repeatMode,
                autoplayEnabled = playerState.autoplayEnabled,
                isFetchingRadio = playerState.isFetchingRadio,
                palette = palette,
                interactive = interactive,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeatMode = onCycleRepeatMode,
                onToggleAutoplay = onToggleAutoplay,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = secondaryAlpha }
                    .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 10.dp)
            )
        }

        // Shared Persistent PillSeekBar + Timestamps (locked vertical offset on all tabs)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = secondaryAlpha }
                .padding(horizontal = 24.dp)
        ) {
            PillSeekBar(
                positionMs = displayPositionMs,
                durationMs = durationMs,
                palette = palette,
                onDragPositionMs = onSliderDragChange,
                onDragFinished = onSliderDragFinished,
                onTapSeekMs = onSeekDirect
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMillis(displayPositionMs),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = subtleTextShadow),
                    color = palette.onBackdropVariant
                )
                Text(
                    text = formatMillis(durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = subtleTextShadow),
                    color = palette.onBackdropVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(scrubberToTransportGapDp))

        // Shared Persistent Transport Controls (identical size & vertical centering across Now Playing, Lyrics, Queue)
        val isPodcastEpisode = track.isPodcastEpisode
        val skipIconSize = if (isPodcastEpisode) SHARED_PODCAST_SKIP_ICON_SIZE else SHARED_SKIP_ICON_SIZE

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SHARED_PLAY_BOX_SIZE)
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val prevInteractionSource = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SHARED_SKIP_BOX_SIZE)
                    .graphicsLayer { alpha = secondaryAlpha }
                    .clip(CircleShape)
                    .clickable(
                        enabled = interactive,
                        interactionSource = prevInteractionSource,
                        indication = null,
                        onClick = {
                            if (isPodcastEpisode) {
                                onSeekDirect((displayPositionMs - 10_000L).coerceAtLeast(0L))
                            } else {
                                onSkipPrevious()
                            }
                        }
                    )
                    .pressScale(
                        interactionSource = prevInteractionSource,
                        pressedScale = 0.86f
                    )
            ) {
                Icon(
                    imageVector = if (isPodcastEpisode) {
                        MaterialSymbolsRounded.Replay10
                    } else {
                        MaterialSymbolsRounded.FastRewind
                    },
                    contentDescription = if (isPodcastEpisode) "Replay 10 seconds" else "Previous",
                    tint = palette.onBackdrop,
                    modifier = Modifier.size(skipIconSize)
                )
            }

            val playInteractionSource = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SHARED_PLAY_BOX_SIZE)
                    .onGloballyPositioned { coords ->
                        onPlayCenterYInWindow(coords.boundsInWindow().center.y)
                    }
                    .graphicsLayer { alpha = playButtonAlpha }
                    .clip(CircleShape)
                    .clickable(
                        enabled = interactive,
                        interactionSource = playInteractionSource,
                        indication = null,
                        onClick = onTogglePlayPause
                    )
                    .pressScale(
                        interactionSource = playInteractionSource,
                        pressedScale = 0.86f
                    )
            ) {
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(SHARED_BUFFERING_ICON_SIZE),
                        color = palette.onBackdrop,
                        trackColor = palette.onBackdrop.copy(alpha = 0.22f),
                        strokeWidth = 3.5.dp
                    )
                } else {
                    AnimatedContent(
                        targetState = playerState.isPlaying,
                        transitionSpec = {
                            val dur = if (reducedMotion) 0 else 150
                            (fadeIn(tween(dur)) + scaleIn(initialScale = 0.78f, animationSpec = tween(dur)))
                                .togetherWith(
                                    fadeOut(tween(dur)) + scaleOut(targetScale = 0.78f, animationSpec = tween(dur))
                                )
                        },
                        label = "unified_play_pause_icon_morph"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) {
                                MaterialSymbolsRounded.Pause
                            } else {
                                MaterialSymbolsRounded.PlayArrow
                            },
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = palette.onBackdrop,
                            modifier = Modifier.size(SHARED_PLAY_ICON_SIZE)
                        )
                    }
                }
            }

            val nextInteractionSource = remember { MutableInteractionSource() }
            val rightButtonEnabled = interactive && if (isPodcastEpisode) durationMs > 0L else playerState.hasNext
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SHARED_SKIP_BOX_SIZE)
                    .graphicsLayer { alpha = secondaryAlpha }
                    .clip(CircleShape)
                    .clickable(
                        enabled = rightButtonEnabled,
                        interactionSource = nextInteractionSource,
                        indication = null,
                        onClick = {
                            if (isPodcastEpisode) {
                                val target = (displayPositionMs + 30_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                                onSeekDirect(target)
                            } else {
                                onSkipNext()
                            }
                        }
                    )
                    .pressScale(
                        interactionSource = nextInteractionSource,
                        pressedScale = 0.86f,
                        enabled = rightButtonEnabled
                    )
            ) {
                Icon(
                    imageVector = if (isPodcastEpisode) {
                        MaterialSymbolsRounded.Forward30
                    } else {
                        MaterialSymbolsRounded.FastForward
                    },
                    contentDescription = if (isPodcastEpisode) "Forward 30 seconds" else "Next",
                    tint = if (rightButtonEnabled) palette.onBackdrop else palette.onBackdropMuted,
                    modifier = Modifier.size(skipIconSize)
                )
            }
        }

        Spacer(modifier = Modifier.height(transportBottomGapDp))

        // Bottom 3-Icon Action Row: Lyrics | Audio Output Device | Queue/Related
        Box(modifier = Modifier.graphicsLayer { alpha = secondaryAlpha }) {
            NowPlayingBottomActionBar(
                selectedTab = selectedTab,
                audioOutputState = audioOutputState,
                palette = palette,
                onToggleLyrics = onToggleLyrics,
                onOpenAudioOutput = onOpenAudioOutput,
                onToggleQueue = onToggleQueue
            )
        }
    }
}

@Composable
private fun QueueThumbZoneTogglesRow(
    shuffleEnabled: Boolean,
    repeatMode: Int,
    autoplayEnabled: Boolean,
    isFetchingRadio: Boolean,
    palette: NowPlayingPalette,
    interactive: Boolean,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleAutoplay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val outerCapsuleShape = RoundedCornerShape(percent = 50)
    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
        MaterialSymbolsRounded.RepeatOne
    } else {
        MaterialSymbolsRounded.Repeat
    }

    val outerFill = if (liquidGlass) {
        LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop)
    } else {
        palette.chipContainer
    }
    val outerBorderColor = if (palette.isDarkBackdrop) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.Black.copy(alpha = 0.10f)
    }

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(outerCapsuleShape)
            .background(outerFill, outerCapsuleShape)
            .border(width = 0.85.dp, color = outerBorderColor, shape = outerCapsuleShape)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QueueToggleCapsule(
            icon = MaterialSymbolsRounded.Shuffle,
            label = strings.actionShuffle,
            contentDescription = strings.actionShuffle,
            isActive = shuffleEnabled,
            isLoading = false,
            palette = palette,
            interactive = interactive,
            onClick = onToggleShuffle,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        QueueToggleCapsule(
            icon = repeatIcon,
            label = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> "1"
                Player.REPEAT_MODE_ALL -> "All"
                else -> "Repeat"
            },
            contentDescription = "Repeat",
            isActive = isRepeatActive,
            isLoading = false,
            palette = palette,
            interactive = interactive,
            onClick = onCycleRepeatMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        QueueToggleCapsule(
            icon = MaterialSymbolsRounded.Radio,
            label = if (autoplayEnabled) strings.autoplayOn else strings.autoplayOff,
            contentDescription = null,
            isActive = autoplayEnabled,
            isLoading = isFetchingRadio,
            palette = palette,
            interactive = interactive,
            onClick = onToggleAutoplay,
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun QueueToggleCapsule(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String?,
    isActive: Boolean,
    isLoading: Boolean,
    palette: NowPlayingPalette,
    interactive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val capsuleShape = RoundedCornerShape(percent = 50)
    val interactionSource = remember { MutableInteractionSource() }
    val activeFill = if (palette.isDarkBackdrop) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.Black.copy(alpha = 0.14f)
    }
    val activeBorder = if (palette.isDarkBackdrop) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.Black.copy(alpha = 0.12f)
    }
    val bgColor by animateColorAsState(
        targetValue = if (isActive) activeFill else Color.Transparent,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 160),
        label = "queue_toggle_capsule_bg"
    )
    val contentTint = if (isActive) palette.onBackdrop else palette.onBackdropVariant

    Row(
        modifier = modifier
            .clip(capsuleShape)
            .background(color = bgColor, shape = capsuleShape)
            .then(
                if (isActive) {
                    Modifier.border(width = 0.75.dp, color = activeBorder, shape = capsuleShape)
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = interactive,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .pressScale(interactionSource = interactionSource, pressedScale = 0.94f, enabled = interactive)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentTint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isLoading) {
            Spacer(modifier = Modifier.width(4.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                strokeWidth = 1.5.dp,
                color = palette.onBackdrop
            )
        }
    }
}

/**
 * Single-source-of-truth morph overlay for Track Title/Artist and Play/Pause during drags
 * (`0.002f < effectiveProgress < 0.998f` on PLAYER tab):
 * - Drawn at solid `alpha = 1f` with strictly mutually exclusive visibility against both
 *   [CollapsedMiniPlayerLayer] and [ExpandedNowPlayingLayer] (zero ghost text, zero 4-bar Pause).
 * - Keeps the title/artist rect strictly clear of the diagonal album art rect and the morphing
 *   Play/Pause button at every progress value.
 * - Matches exact mini-player typography/bounds at `0f` and exact full-player typography/bounds
 *   and Play/Pause center Y (aligned with Prev/Next) at `1f`.
 */
@Composable
private fun ContinuousPlayerMorphOverlay(
    track: Track,
    isPlaying: Boolean,
    isBuffering: Boolean,
    effectiveProgress: Float,
    geometry: SharedArtworkGeometry,
    edgeToEdgeArtwork: Boolean,
    containerWidthPx: Float,
    containerHeightPx: Float,
    expandedControlsTopPx: Float,
    expandedPlayCenterYPx: Float,
    collapsedTitleColor: Color,
    collapsedArtistColor: Color,
    expandedTitleColor: Color,
    expandedArtistColor: Color
) {
    val density = LocalDensity.current
    val p = effectiveProgress.coerceIn(0f, 1f)
    val titleColor = lerp(collapsedTitleColor, expandedTitleColor, p)
    val artistColor = lerp(collapsedArtistColor, expandedArtistColor, p)

    // Compute the exact diagonal album art rect at progress `p` (identical to SharedMorphingArtworkLayer)
    val collapsedArtSizePx = with(density) { 34.dp.toPx() }
    val collapsedArtXPx = with(density) { 12.dp.toPx() }
    val collapsedArtYPx = ((geometry.miniPlayerHeightPx - collapsedArtSizePx) / 2f).coerceAtLeast(0f)

    val heroArtWidthPx = if (edgeToEdgeArtwork) geometry.screenWidthPx else geometry.classicArtSizePx
    val heroArtHeightPx = if (edgeToEdgeArtwork) geometry.edgeArtworkHeightPx else geometry.classicArtSizePx
    val heroArtXPx = if (edgeToEdgeArtwork) 0f else ((geometry.screenWidthPx - geometry.classicArtSizePx) / 2f)
    val heroArtYPx = if (edgeToEdgeArtwork) 0f else geometry.classicArtTopPx

    val artLeftPx = lerpFloat(collapsedArtXPx, heroArtXPx, p).coerceAtLeast(0f)
    val artTopPx = lerpFloat(collapsedArtYPx, heroArtYPx, p)
    val artWidthPx = lerpFloat(collapsedArtSizePx, heroArtWidthPx, p)
    val artHeightPx = lerpFloat(collapsedArtSizePx, heroArtHeightPx, p)
    val artRightPx = artLeftPx + artWidthPx
    val artBottomPx = artTopPx + artHeightPx

    // Play/Pause button geometry: mini-player trailing center -> exact full-player Prev/Play/Next center
    val startPlayCenterXPx = containerWidthPx - with(density) { 28.dp.toPx() }
    val endPlayCenterXPx = containerWidthPx * 0.5f
    val startPlayCenterYPx = geometry.miniPlayerHeightPx * 0.5f
    val playBoxPx = with(density) { SHARED_PLAY_ICON_SIZE.toPx() }
    val playScale = lerpFloat(26f / SHARED_PLAY_ICON_SIZE.value, 1f, p)
    val curPlayHalfPx = playBoxPx * playScale * 0.5f
    val curPlayCenterXPx = lerpFloat(startPlayCenterXPx, endPlayCenterXPx, p)
    val curPlayCenterYPx = lerpFloat(startPlayCenterYPx, expandedPlayCenterYPx, p)
        .coerceIn(startPlayCenterYPx, (containerHeightPx - curPlayHalfPx - with(density) { 4.dp.toPx() }).coerceAtLeast(startPlayCenterYPx))

    // Title & Artist geometry: strictly clear of [artLeft..artRight, artTop..artBottom] and Play button
    val startTitleXPx = with(density) { 56.dp.toPx() }
    val endTitleXPx = with(density) { 24.dp.toPx() }
    val startTitleYPx = ((geometry.miniPlayerHeightPx - with(density) { 36.dp.toPx() }) * 0.5f).coerceAtLeast(2f)
    val endTitleYPx = expandedControlsTopPx
    val startTextWidthPx = (containerWidthPx - with(density) { 108.dp.toPx() }).coerceAtLeast(with(density) { 80.dp.toPx() })
    val endTextWidthPx = (geometry.screenWidthPx - with(density) { 154.dp.toPx() }).coerceAtLeast(with(density) { 100.dp.toPx() })

    val endGapBelowArtPx = endTitleYPx - (heroArtYPx + heroArtHeightPx)
    val minBelowArtGapPx = lerpFloat(
        with(density) { 10.dp.toPx() },
        endGapBelowArtPx,
        smoothstep((p - 0.55f) / 0.45f)
    )
    val belowArtYPx = artBottomPx + minBelowArtGapPx
    val linearTitleYPx = lerpFloat(startTitleYPx, endTitleYPx, p)
    val targetClearYPx = max(linearTitleYPx, belowArtYPx)
    val dropBlend = smoothstep((p - 0.06f) / 0.18f)
    val estBlockHeightPx = with(density) { lerpFloat(36f, 52f, p).dp.toPx() }
    val maxSafeTitleYPx = (containerHeightPx - estBlockHeightPx - with(density) { 6.dp.toPx() })
        .coerceAtLeast(startTitleYPx)
    val curTitleYPx = lerpFloat(startTitleYPx, targetClearYPx.coerceAtMost(maxSafeTitleYPx), dropBlend)

    // Keep text strictly to the right of art while vertically beside it; once below art, glide cleanly left
    val baseTitleXPx = lerpFloat(startTitleXPx, endTitleXPx, p)
    val artClearXPx = artRightPx + with(density) { 10.dp.toPx() }
    val isVerticallyClearOfArt = curTitleYPx >= artBottomPx + with(density) { 2.dp.toPx() }
    val rightAvoidBlend = if (!isVerticallyClearOfArt) {
        1f
    } else {
        1f - smoothstep((p - 0.24f) / 0.20f)
    }
    val curTitleXPx = lerpFloat(baseTitleXPx, max(baseTitleXPx, artClearXPx), rightAvoidBlend)

    // Constrain width so long titles never collide with the container edge or the morphing Play/Pause icon
    val playOverlapsTitleRow = (curPlayCenterYPx - curPlayHalfPx) < (curTitleYPx + estBlockHeightPx + with(density) { 4.dp.toPx() }) &&
        (curPlayCenterYPx + curPlayHalfPx) > (curTitleYPx - with(density) { 4.dp.toPx() })
    val maxTextRightPx = if (playOverlapsTitleRow) {
        min(
            containerWidthPx - with(density) { 16.dp.toPx() },
            curPlayCenterXPx - curPlayHalfPx - with(density) { 10.dp.toPx() }
        )
    } else {
        containerWidthPx - with(density) { 24.dp.toPx() }
    }
    val curTextWidthPx = min(
        lerpFloat(startTextWidthPx, endTextWidthPx, p),
        (maxTextRightPx - curTitleXPx).coerceAtLeast(with(density) { 64.dp.toPx() })
    )
    val curTextWidthDp = with(density) { curTextWidthPx.toDp() }

    val titleFontSizeSp = lerpFloat(14f, 21f, p).sp
    val titleLineHeightSp = lerpFloat(20f, 27f, p).sp
    val artistFontSizeSp = lerpFloat(12f, 16f, p).sp
    val artistLineHeightSp = lerpFloat(16f, 22f, p).sp
    val titleArtistGapDp = lerp(0.dp, 2.dp, p)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .offset { IntOffset(curTitleXPx.roundToInt(), curTitleYPx.roundToInt()) }
                .width(curTextWidthDp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = titleFontSizeSp,
                    lineHeight = titleLineHeightSp,
                    fontWeight = if (p > 0.45f) FontWeight.Bold else FontWeight.Medium
                ),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (titleArtistGapDp > 0.2.dp) {
                Spacer(modifier = Modifier.height(titleArtistGapDp))
            }
            Text(
                text = track.cleanArtist,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = artistFontSizeSp,
                    lineHeight = artistLineHeightSp,
                    fontWeight = FontWeight.Normal
                ),
                color = artistColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (curPlayCenterXPx - playBoxPx * 0.5f).roundToInt(),
                        y = (curPlayCenterYPx - playBoxPx * 0.5f).roundToInt()
                    )
                }
                .size(SHARED_PLAY_ICON_SIZE)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                },
            contentAlignment = Alignment.Center
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(SHARED_BUFFERING_ICON_SIZE),
                    strokeWidth = 3.5.dp,
                    color = titleColor
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) {
                        MaterialSymbolsRounded.Pause
                    } else {
                        MaterialSymbolsRounded.PlayArrow
                    },
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier.size(SHARED_PLAY_ICON_SIZE)
                )
            }
        }
    }
}

@Composable
private fun CollapsedMiniPlayerLayer(
    track: Track,
    prevTrack: Track?,
    nextTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    miniAlpha: Float,
    interactive: Boolean,
    miniTextSwipePx: Float,
    miniTextPageWidthPx: Float,
    reducedMotion: Boolean,
    onPageWidthChanged: (Float) -> Unit,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val miniTapSource = remember { MutableInteractionSource() }
    val miniPlaySource = remember { MutableInteractionSource() }
    val pageW = miniTextPageWidthPx.coerceAtLeast(160f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MINI_PLAYER_HEIGHT)
            .graphicsLayer { alpha = miniAlpha }
            .clickable(
                enabled = interactive,
                interactionSource = miniTapSource,
                indication = null,
                onClick = onExpand
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Reserve exact 34.dp slot where the single shared morphing artwork docks at 0f
            Spacer(modifier = Modifier.size(34.dp))
            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { size ->
                        if (size.width > 0) {
                            onPageWidthChanged(size.width.toFloat())
                        }
                    }
                    .clipToBounds(),
                contentAlignment = Alignment.CenterStart
            ) {
                if (miniTextSwipePx > 1f && prevTrack != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = miniTextSwipePx - pageW
                                alpha = (miniTextSwipePx / pageW).coerceIn(0.35f, 1f)
                            },
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = prevTrack.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = prevTrack.cleanArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = miniTextSwipePx
                            alpha = (1f - (abs(miniTextSwipePx) / pageW) * 0.45f).coerceIn(0.55f, 1f)
                        },
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.cleanArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (miniTextSwipePx < -1f && nextTrack != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = miniTextSwipePx + pageW
                                alpha = (-miniTextSwipePx / pageW).coerceIn(0.35f, 1f)
                            },
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = nextTrack.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = nextTrack.cleanArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Single clean borderless Play / Pause button
            IconButton(
                onClick = { if (interactive) onTogglePlayPause() },
                enabled = interactive,
                interactionSource = miniPlaySource,
                modifier = Modifier
                    .size(40.dp)
                    .pressScale(interactionSource = miniPlaySource, pressedScale = 0.88f)
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = cs.onSurface
                    )
                } else {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            val dur = if (reducedMotion) 0 else TrebleMotion.DURATION_SHORT_3
                            (fadeIn(tween(dur)) + scaleIn(initialScale = 0.82f, animationSpec = tween(dur)))
                                .togetherWith(
                                    fadeOut(tween(dur)) + scaleOut(targetScale = 0.82f, animationSpec = tween(dur))
                                )
                        },
                        label = "unified_mini_play_pause_morph"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) {
                                MaterialSymbolsRounded.Pause
                            } else {
                                MaterialSymbolsRounded.PlayArrow
                            },
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = cs.onSurface,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedMorphingArtworkLayer(
    track: Track,
    prevTrack: Track?,
    nextTrack: Track?,
    geometry: SharedArtworkGeometry,
    effectiveProgress: Float,
    compactSubTabProgress: Float,
    currentSwipePx: Float,
    edgeToEdgeArtwork: Boolean,
    animatedCoverArtEnabled: Boolean,
    animatedCoverUrl: String?,
    isPlaying: Boolean,
    selectedTab: NowPlayingTab
) {
    val density = LocalDensity.current
    val collapsedArtSizePx = with(density) { 34.dp.toPx() }
    val collapsedArtXPx = with(density) { 12.dp.toPx() }
    val collapsedArtYPx = ((geometry.miniPlayerHeightPx - collapsedArtSizePx) / 2f).coerceAtLeast(0f)

    val compactHeaderArtSizePx = with(density) { 44.dp.toPx() }
    val compactHeaderArtXPx = with(density) { 16.dp.toPx() }
    val compactHeaderArtYPx = geometry.statusBarInsetTopPx + with(density) { 10.dp.toPx() }

    val heroArtWidthPx = if (edgeToEdgeArtwork) geometry.screenWidthPx else geometry.classicArtSizePx
    val heroArtHeightPx = if (edgeToEdgeArtwork) geometry.edgeArtworkHeightPx else geometry.classicArtSizePx
    val heroArtXPx = if (edgeToEdgeArtwork) 0f else ((geometry.screenWidthPx - geometry.classicArtSizePx) / 2f)
    val heroArtYPx = if (edgeToEdgeArtwork) 0f else geometry.classicArtTopPx
    val heroArtCornerDp = if (edgeToEdgeArtwork) 0.dp else 18.dp

    val expandedArtWidthPx = lerpFloat(heroArtWidthPx, compactHeaderArtSizePx, compactSubTabProgress)
    val expandedArtHeightPx = lerpFloat(heroArtHeightPx, compactHeaderArtSizePx, compactSubTabProgress)
    val expandedArtXPx = lerpFloat(heroArtXPx, compactHeaderArtXPx, compactSubTabProgress)
    val expandedArtYPx = lerpFloat(heroArtYPx, compactHeaderArtYPx, compactSubTabProgress)
    val expandedArtCornerDp = lerp(heroArtCornerDp, 10.dp, compactSubTabProgress)

    val artCornerDp = lerp(8.dp, expandedArtCornerDp, effectiveProgress)
    val artShape = RoundedCornerShape(artCornerDp)

    val dissolveStrength = if (edgeToEdgeArtwork && compactSubTabProgress < 0.15f) {
        ((effectiveProgress - 0.55f) / 0.45f).coerceIn(0f, 1f) * (1f - compactSubTabProgress / 0.15f).coerceIn(0f, 1f)
    } else {
        0f
    }

    val edgeDissolveModifier = if (dissolveStrength > 0.01f) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val minAlpha = 1f - dissolveStrength
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Black,
                        0.60f to Color.Black,
                        0.76f to Color.Black.copy(alpha = lerpFloat(1f, 0.78f, dissolveStrength)),
                        0.89f to Color.Black.copy(alpha = lerpFloat(1f, 0.30f, dissolveStrength)),
                        0.96f to Color.Black.copy(alpha = lerpFloat(1f, 0.08f, dissolveStrength)),
                        1.00f to Color.Black.copy(alpha = minAlpha)
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    } else {
        Modifier
    }

    // Optional Prev/Next peek artworks rendered ONLY during active expanded horizontal swipe
    if (currentSwipePx > 1f && prevTrack != null) {
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val w = expandedArtWidthPx.roundToInt().coerceAtLeast(1)
                    val h = expandedArtHeightPx.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) {
                        placeable.placeRelative(
                            (expandedArtXPx + currentSwipePx - geometry.swipePageSpacingPx).roundToInt(),
                            expandedArtYPx.roundToInt()
                        )
                    }
                }
                .clip(artShape)
                .then(edgeDissolveModifier)
        ) {
            ArtworkImage(
                videoId = prevTrack.videoId,
                thumbnailUrl = prevTrack.thumbnailUrl,
                contentDescription = prevTrack.title,
                cornerRadius = 0.dp,
                targetSizePx = 1080,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (currentSwipePx < -1f && nextTrack != null) {
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val w = expandedArtWidthPx.roundToInt().coerceAtLeast(1)
                    val h = expandedArtHeightPx.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) {
                        placeable.placeRelative(
                            (expandedArtXPx + currentSwipePx + geometry.swipePageSpacingPx).roundToInt(),
                            expandedArtYPx.roundToInt()
                        )
                    }
                }
                .clip(artShape)
                .then(edgeDissolveModifier)
        ) {
            ArtworkImage(
                videoId = nextTrack.videoId,
                thumbnailUrl = nextTrack.thumbnailUrl,
                contentDescription = nextTrack.title,
                cornerRadius = 0.dp,
                targetSizePx = 1080,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // THE SINGLE SHARED ALBUM ARTWORK COMPOSABLE
    // Direct diagonal linear interpolation for left, top, width, height, and corner radius
    // from the mini-player thumbnail rect straight to the full-player cover bounds.
    val classicShadowElevation = if (!edgeToEdgeArtwork && compactSubTabProgress < 0.25f) {
        lerp(0.dp, 14.dp, effectiveProgress) * (1f - compactSubTabProgress * 4f).coerceIn(0f, 1f)
    } else {
        0.dp
    }
    Box(
        modifier = Modifier
            .layout { measurable, _ ->
                val p = effectiveProgress
                val wPx = lerpFloat(collapsedArtSizePx, expandedArtWidthPx, p)
                val hPx = lerpFloat(collapsedArtSizePx, expandedArtHeightPx, p)
                val x = lerpFloat(collapsedArtXPx, expandedArtXPx, p).coerceAtLeast(0f).roundToInt()
                val y = lerpFloat(collapsedArtYPx, expandedArtYPx, p).roundToInt()
                val w = wPx.roundToInt().coerceAtLeast(1)
                val h = hPx.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.placeRelative(x, y)
                }
            }
            .graphicsLayer {
                translationX = currentSwipePx
            }
            .shadow(
                elevation = classicShadowElevation,
                shape = artShape,
                clip = false
            )
            .clip(artShape)
            .then(edgeDissolveModifier)
    ) {
        ArtworkImage(
            videoId = track.videoId,
            thumbnailUrl = track.thumbnailUrl,
            contentDescription = track.title,
            cornerRadius = 0.dp,
            targetSizePx = 1080,
            modifier = Modifier.fillMaxSize()
        )

        // Optional muted looping Animated Cover Art (mounts only when expanded on PLAYER tab)
        val animatedCoverVisibilityAlpha = if (
            animatedCoverArtEnabled &&
            animatedCoverUrl != null &&
            selectedTab == NowPlayingTab.PLAYER &&
            compactSubTabProgress < 0.15f
        ) {
            ((effectiveProgress - 0.72f) / 0.28f).coerceIn(0f, 1f) *
                (1f - compactSubTabProgress / 0.15f).coerceIn(0f, 1f)
        } else {
            0f
        }
        if (
            animatedCoverArtEnabled &&
            animatedCoverUrl != null &&
            effectiveProgress > 0.35f &&
            selectedTab == NowPlayingTab.PLAYER &&
            compactSubTabProgress < 0.15f
        ) {
            AnimatedCoverVideo(
                hlsUrl = animatedCoverUrl,
                isPlaying = isPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = animatedCoverVisibilityAlpha }
            )
        }

        // Subtle top status-bar protection gradient for edge-to-edge full-bleed cover
        if (dissolveStrength > 0.05f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = dissolveStrength }
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.28f),
                            1.0f to Color.Transparent
                        )
                    )
            )
        }
    }
}

/**
 * Full-player Title, Artist, Heart, anchored Overflow button, and live inline lyrics preview.
 * Scrubber, timestamps, and Play/Prev/Next transport controls live persistently in [PersistentPlaybackChrome].
 */
@Composable
private fun UnifiedPlayerMetadataAndPreview(
    track: Track,
    lyricsPreviewText: String,
    palette: NowPlayingPalette,
    controlsTopPadding: Dp,
    titleAlpha: Float,
    secondaryAlpha: Float,
    interactive: Boolean,
    onOpenLyrics: () -> Unit,
    onOpenTrackMenu: (Rect?) -> Unit,
    onToggleLike: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onGoToArtistByName: ((String) -> Unit)?,
    onGoToAlbum: (() -> Unit)?
) {
    val reducedMotion = LocalReducedMotion.current
    var menuAnchorBounds by remember { mutableStateOf<Rect?>(null) }

    // Crisp spring pop when toggling the Heart (Like) button
    val likeScale = remember { Animatable(1f) }
    var previousLikedState by remember(track.videoId) { mutableStateOf(track.isLiked) }
    LaunchedEffect(track.isLiked) {
        if (track.isLiked != previousLikedState) {
            previousLikedState = track.isLiked
            if (!reducedMotion) {
                likeScale.snapTo(if (track.isLiked) 0.72f else 0.88f)
                likeScale.animateTo(
                    targetValue = 1f,
                    animationSpec = TrebleMotion.spatialExpressive(false)
                )
            } else {
                likeScale.snapTo(1f)
            }
        }
    }

    val subtleTextShadow = remember(palette.useTextShadow) {
        if (palette.useTextShadow) {
            Shadow(
                color = Color.Black.copy(alpha = 0.42f),
                offset = Offset(0f, 1.5f),
                blurRadius = 8f
            )
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = controlsTopPadding)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Title + Artist (left) and Circular Translucent Heart + More Buttons (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val textMeasurer = rememberTextMeasurer()
            val titleStyle = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                shadow = subtleTextShadow
            )
            val artistStyle = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                shadow = subtleTextShadow
            )
            val measuredTitleWidthPx = remember(track.title, titleStyle) {
                textMeasurer.measure(
                    text = track.title,
                    style = titleStyle,
                    maxLines = 1,
                    softWrap = false
                ).size.width.toFloat()
            }
            val measuredArtistWidthPx = remember(track.cleanArtist, artistStyle) {
                textMeasurer.measure(
                    text = track.cleanArtist,
                    style = artistStyle,
                    maxLines = 1,
                    softWrap = false
                ).size.width.toFloat()
            }

            var titleMarqueeScrolling by remember(track.videoId, track.title) { mutableStateOf(false) }
            LaunchedEffect(track.videoId, track.title) {
                titleMarqueeScrolling = false
                delay(1_550L)
                titleMarqueeScrolling = true
            }
            val leadingMarqueeFade by animateFloatAsState(
                targetValue = if (titleMarqueeScrolling) 1f else 0f,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 240),
                label = "np_title_marquee_leading_fade"
            )

            fun rightEdgeOnlyFade(
                textWidthPx: Float,
                leadingFadeStrength: Float = 0f
            ): Modifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (textWidthPx > size.width + 2f && size.width > 0f) {
                        val trailFadePx = 24.dp.toPx().coerceAtMost(size.width * 0.22f)
                        val trailFrac = (trailFadePx / size.width).coerceIn(0.03f, 0.22f)
                        val leadFadePx = 14.dp.toPx().coerceAtMost(size.width * 0.14f)
                        val leadFrac = (leadFadePx / size.width).coerceIn(0.02f, 0.14f)
                        val leadStartColor = Color.Black.copy(alpha = (1f - leadingFadeStrength).coerceIn(0f, 1f))
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to leadStartColor,
                                leadFrac to Color.Black,
                                (1f - trailFrac) to Color.Black,
                                1.0f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
                    .graphicsLayer { alpha = titleAlpha },
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = track.title,
                    style = titleStyle,
                    color = palette.onBackdrop,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onGoToAlbum != null && !track.isLocalFile) {
                                Modifier.clickable(
                                    enabled = interactive,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onGoToAlbum
                                )
                            } else {
                                Modifier
                            }
                        )
                        .then(rightEdgeOnlyFade(measuredTitleWidthPx, leadingFadeStrength = leadingMarqueeFade))
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1500,
                            repeatDelayMillis = 2000,
                            velocity = 36.dp
                        )
                )

                Spacer(modifier = Modifier.height(2.dp))

                val artistSegments = remember(track.cleanArtist) {
                    Track.parseArtistSegments(track.cleanArtist)
                }
                val distinctArtists = remember(track.cleanArtist) {
                    Track.splitArtistNames(track.cleanArtist)
                }

                if (distinctArtists.size > 1 && onGoToArtistByName != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(rightEdgeOnlyFade(measuredArtistWidthPx))
                            .horizontalScroll(rememberScrollState())
                    ) {
                        artistSegments.forEach { segment ->
                            if (segment.isArtist) {
                                Text(
                                    text = segment.text,
                                    style = artistStyle,
                                    color = palette.onBackdropVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.clickable(
                                        enabled = interactive,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onGoToArtistByName(segment.text) }
                                    )
                                )
                            } else {
                                Text(
                                    text = segment.text,
                                    style = artistStyle,
                                    color = palette.onBackdropVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = track.cleanArtist,
                        style = artistStyle,
                        color = palette.onBackdropVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onGoToArtist != null && !track.cleanArtist.equals("Unknown Artist", ignoreCase = true)) {
                                    Modifier.clickable(
                                        enabled = interactive,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onGoToArtist
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .then(rightEdgeOnlyFade(measuredArtistWidthPx))
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1500,
                                repeatDelayMillis = 2000,
                                velocity = 36.dp
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Circular translucent Heart button
            val liquidGlass = LocalLiquidGlassEnabled.current
            val likeInteractionSource = remember { MutableInteractionSource() }
            Surface(
                onClick = { if (interactive) onToggleLike() },
                enabled = interactive,
                interactionSource = likeInteractionSource,
                shape = CircleShape,
                color = if (liquidGlass) {
                    LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop)
                } else {
                    palette.chipContainer
                },
                contentColor = palette.onBackdrop,
                border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = palette.isDarkBackdrop) else null,
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer { alpha = secondaryAlpha }
                    .pressScale(
                        interactionSource = likeInteractionSource,
                        pressedScale = 0.88f
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = palette.isDarkBackdrop) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Crossfade(
                        targetState = track.isLiked,
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                        label = "unified_np_heart_crossfade"
                    ) { liked ->
                        Icon(
                            imageVector = if (liked) {
                                MaterialSymbolsRounded.FavoriteFilled
                            } else {
                                MaterialSymbolsRounded.Favorite
                            },
                            contentDescription = if (liked) "Remove from Liked Songs" else "Add to Liked Songs",
                            tint = palette.onBackdrop,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    val s = likeScale.value
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Circular translucent Overflow button (reports exact window anchor bounds so dropdown expands from it!)
            val menuInteractionSource = remember { MutableInteractionSource() }
            Surface(
                onClick = { if (interactive) onOpenTrackMenu(menuAnchorBounds) },
                enabled = interactive,
                interactionSource = menuInteractionSource,
                shape = CircleShape,
                color = if (liquidGlass) {
                    LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop)
                } else {
                    palette.chipContainer
                },
                contentColor = palette.onBackdrop,
                border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = palette.isDarkBackdrop) else null,
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer { alpha = secondaryAlpha }
                    .onGloballyPositioned { menuAnchorBounds = it.boundsInWindow() }
                    .pressScale(
                        interactionSource = menuInteractionSource,
                        pressedScale = 0.90f
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = palette.isDarkBackdrop) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.MoreVert,
                        contentDescription = "Track options",
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Clean Borderless Live Synced Lyrics Preview Line (tap to open full Syllable Lyrics)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = secondaryAlpha }
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = interactive, onClick = onOpenLyrics)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = lyricsPreviewText,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    } else {
                        fadeIn(animationSpec = tween(durationMillis = 320))
                            .togetherWith(fadeOut(animationSpec = tween(durationMillis = 240)))
                    }
                },
                label = "unified_lyrics_preview_fade",
                modifier = Modifier.weight(1f, fill = false)
            ) { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = subtleTextShadow
                    ),
                    color = palette.onBackdrop.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                contentDescription = "Open lyrics",
                tint = palette.onBackdropVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
