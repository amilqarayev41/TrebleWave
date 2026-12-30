package com.amil.treblewave.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapTo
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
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
import com.amil.treblewave.data.remote.AnimatedCoverResult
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
import com.amil.treblewave.ui.theme.LiquidGlassTier
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalNowPlayingArtworkBackdrop
import com.amil.treblewave.ui.theme.LocalNowPlayingLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassBackdropSurface
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import com.amil.treblewave.ui.theme.liquidGlassTouchObserver
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.rememberLiquidGlassTouchState
import com.amil.treblewave.ui.theme.rememberVideoBackdropRefreshTick
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val SHARED_SKIP_BOX_SIZE = 54.dp
private val SHARED_SKIP_ICON_SIZE = 42.dp
private val SHARED_PODCAST_SKIP_ICON_SIZE = 36.dp
private val SHARED_PLAY_BOX_SIZE = 60.dp
private val SHARED_PLAY_ICON_SIZE = 42.dp
private val SHARED_BUFFERING_ICON_SIZE = 34.dp
private val SHARED_SIDE_TOGGLE_BOX_SIZE = 44.dp
private val SHARED_SIDE_TOGGLE_ICON_SIZE = 22.dp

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
    // Space below Title/Artist header (~56dp) and lyric preview (~42dp) above scrubber
    val availableBelowMetaDp = (screenHeightPx - navBarInsetBottomPx - unifiedControlsTopPx).toDp() - 102.dp
    // Scrubber+timestamps (~48dp) + min gap (12dp) + transport (72dp) + action bar (~72dp) = 204dp
    val excessDp = (availableBelowMetaDp - 204.dp).coerceAtLeast(0.dp)
    val transportBottomGapDp = (16.dp + excessDp * 0.42f).coerceIn(16.dp, 46.dp)
    val scrubberToTransportGapDp = (12.dp + excessDp * 0.12f).coerceIn(12.dp, 20.dp)
    // Exact fallback center Y of Play/Pause button inside the full-screen ExpandedNowPlayingLayer
    val actionBarEstimatePx = 74.dp.toPx()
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
    val availableLyricsProviders: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
    val showLyricsPreview: Boolean = true,
    val dynamicColorsEnabled: Boolean = true,
    val edgeToEdgeArtwork: Boolean = true,
    val animatedCoverArtEnabled: Boolean = false,
    val tallCoverArtEnabled: Boolean = false,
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
    val onSetSleepTimerDurationMs: (Long) -> Unit = {},
    val onSetSleepTimerEndOfTrack: () -> Unit = {},
    val onSetSleepTimerSmoothFade: (Boolean) -> Unit = {},
    val onCancelSleepTimer: () -> Unit = {},
    val onStepAbLoop: () -> Unit = {},
    val onClearAbLoop: () -> Unit = {},
    val onLyricsOffsetChange: (String, Long) -> Unit = { _, _ -> },
    val onFetchLyrics: (suspend (Track, LyricsProvider, Boolean) -> Result<TrackLyrics>)? = null,
    val onSelectLyricsProvider: (LyricsProvider) -> Unit = {},
    val onFetchRelated: (suspend (Track) -> Result<RelatedContent>)? = null,
    val onFetchAnimatedCover: (suspend (Track, Boolean) -> AnimatedCoverResult?)? = null,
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
                stiffness = 225f // 0.75x speed vs StiffnessMediumLow (400f) for smoother morph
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
    lyricsOffsetMs: Long = 0L,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val artworkLoader = LocalArtworkLoader.current
    val actionHandler = LocalTrackActionHandler.current
    val focusManager = LocalFocusManager.current
    val hapticFeedback = LocalHapticFeedback.current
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

    // Error banner floats above mini-player when collapsed, and cleanly below the status bar when
    // Now Playing is expanded so mid-playback errors are always readable & dismissible.
    if (playerState.errorMessage != null) {
        PlayerErrorBanner(
            errorMessage = playerState.errorMessage,
            hasCurrentTrack = rawTrack != null,
            expansionProgress = expansionProgress,
            collapsedBottomOffsetPx = collapsedBottomOffsetPx,
            miniPlayerHeightPx = miniPlayerHeightPx,
            onDismissError = actions.onDismissError
        )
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
    var isLyricsSelectionMode by remember(track.videoId) { mutableStateOf(false) }
    var selectedLyricIndices by remember(track.videoId) { mutableStateOf<Set<Int>>(emptySet()) }
    var lyricsSelectionLimitHitNonce by remember(track.videoId) { mutableIntStateOf(0) }
    var lyricsSharePreviewLines by remember(track.videoId) { mutableStateOf<List<String>?>(null) }

    // Return to main PLAYER tab automatically after fully collapsing
    LaunchedEffect(anchoredState.currentValue) {
        if (anchoredState.currentValue == PlayerSheetAnchor.Collapsed && selectedTab != NowPlayingTab.PLAYER) {
            selectedTab = NowPlayingTab.PLAYER
        }
    }

    // Reset lyrics share selection when switching tabs or collapsing Now Playing
    LaunchedEffect(selectedTab, anchoredState.currentValue) {
        if (selectedTab != NowPlayingTab.LYRICS || anchoredState.currentValue == PlayerSheetAnchor.Collapsed) {
            isLyricsSelectionMode = false
            selectedLyricIndices = emptySet()
            lyricsSharePreviewLines = null
        }
    }

    val audioOutputState = rememberAudioOutputState(context, config.preferredAudioDeviceId)

    // Resolve optional animated cover art (prefer tall 3:4 editorial motion art whenever enabled,
    // falling back to 1:1 square motion art if no tall editorial variant exists).
    var animatedCover by remember(track.videoId, config.animatedCoverArtEnabled) {
        mutableStateOf<AnimatedCoverResult?>(null)
    }
    var isTallEditorialVideoReady by remember(track.videoId, animatedCover?.url) {
        mutableStateOf(false)
    }
    LaunchedEffect(
        track.videoId,
        config.animatedCoverArtEnabled,
        actions.onFetchAnimatedCover
    ) {
        if (!config.animatedCoverArtEnabled) {
            animatedCover = null
            isTallEditorialVideoReady = false
            return@LaunchedEffect
        }
        val fetcher = actions.onFetchAnimatedCover ?: return@LaunchedEffect
        animatedCover = fetcher(track, true)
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
    LaunchedEffect(track.videoId, activeLyricsProvider, explicitProviderPick, config.availableLyricsProviders) {
        val fetcher = actions.onFetchLyrics
        if (fetcher != null) {
            isLoadingLyrics = true
            val allowFallback = activeLyricsProvider == LyricsProvider.AUTO || !explicitProviderPick
            trackLyrics = fetcher(track, activeLyricsProvider, allowFallback).getOrNull()
            isLoadingLyrics = false
        }
    }
    // Quietly prefetch the next track's lyrics in the background so skipping feels instant (0 ms)
    val upcomingTrackForLyrics = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex + 1)
    }
    LaunchedEffect(upcomingTrackForLyrics?.videoId, config.lyricsProvider) {
        val upcoming = upcomingTrackForLyrics ?: return@LaunchedEffect
        val fetcher = actions.onFetchLyrics ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1_000L)
        runCatching { fetcher(upcoming, config.lyricsProvider, true) }
    }
    LaunchedEffect(trackLyrics) {
        if (isLyricsSelectionMode) {
            selectedLyricIndices = emptySet()
            lyricsSharePreviewLines = null
        }
    }

    fun resolveSelectedLyricLines(): List<String> {
        val lyr = trackLyrics ?: return emptyList()
        val sortedIndices = selectedLyricIndices.sorted()
        return if (lyr.hasSyncedLyrics) {
            sortedIndices.mapNotNull { idx ->
                lyr.syncedLines.getOrNull(idx)?.text?.trim()?.takeIf { isShareableLyricLine(it) }
            }
        } else {
            val plainLines = lyr.plainLyrics
                ?.replace("\r\n", "\n")
                ?.replace('\r', '\n')
                ?.split('\n')
                ?: emptyList()
            sortedIndices.mapNotNull { idx ->
                plainLines.getOrNull(idx)?.trim()?.takeIf { isShareableLyricLine(it) }
            }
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

    // Standard Android Back: compose conditionally inside `if (isBackEnabled)` so
    // the callback ALWAYS registers at the top of Android's LIFO OnBackPressedDispatcher
    // ahead of deeper screen BackHandlers (Artist/Album/Settings/Equalizer).
    val isBackEnabled by remember(
        anchoredState,
        showSleepTimerSheet,
        showTrackOptionsSheet,
        showAudioOutputSheet,
        isLyricsSelectionMode,
        lyricsSharePreviewLines
    ) {
        derivedStateOf {
            lyricsSharePreviewLines != null ||
                isLyricsSelectionMode ||
                showSleepTimerSheet ||
                showTrackOptionsSheet ||
                showAudioOutputSheet ||
                expansionProgress > 0.02f ||
                anchoredState.targetValue == PlayerSheetAnchor.Expanded
        }
    }

    if (isBackEnabled) {
        BackHandler(enabled = true) {
            when {
                lyricsSharePreviewLines != null -> lyricsSharePreviewLines = null
                isLyricsSelectionMode -> {
                    isLyricsSelectionMode = false
                    selectedLyricIndices = emptySet()
                }
                showTrackOptionsSheet -> showTrackOptionsSheet = false
                showAudioOutputSheet -> showAudioOutputSheet = false
                showSleepTimerSheet -> showSleepTimerSheet = false
                selectedTab != NowPlayingTab.PLAYER -> selectedTab = NowPlayingTab.PLAYER
                else -> collapsePlayer()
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

    // Palette & opaque backgrounds (extracted to keep ExpandablePlayerContainer register count low)
    val isDarkBackdrop = (config.backgroundStyle == NowPlayingBackgroundStyle.DEFAULT) ||
        config.dynamicColorsEnabled ||
        isDarkTheme
    val npPalette = rememberNowPlayingPalette(isDarkBackdrop = isDarkBackdrop, cs = cs)
    val simpleBackgroundBrush = rememberSimpleNowPlayingBrush(
        dynamicColorsEnabled = config.dynamicColorsEnabled,
        animatedAmbientColor = animatedAmbientColor,
        cs = cs
    )
    val darkBackdropScheme = rememberDarkBackdropScheme(cs)

    // Horizontal swipe state: 1:1 mini-player track-name peek & expanded artwork swipe peek
    val miniTextSwipeAnim = remember(track.videoId) { Animatable(0f) }
    var miniTextPageWidthPx by remember { mutableFloatStateOf(with(density) { 220.dp.toPx() }) }
    val artworkSwipeAnim = remember(track.videoId) { Animatable(0f) }
    val compactHeaderSwipeAnim = remember(track.videoId) { Animatable(0f) }
    val prevTrack = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex - 1)
    }
    val nextTrack = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex + 1)
    }
    val isTallEditorialCandidate = config.animatedCoverArtEnabled && animatedCover?.isTall == true
    val useDirectTallStaticCover = config.edgeToEdgeArtwork && config.tallCoverArtEnabled
    val isTallCoverLayoutActive = useDirectTallStaticCover || (isTallEditorialCandidate && isTallEditorialVideoReady)

    // Precompute exact Expanded hero artwork geometry so single shared cover lands pixel-perfect
    // and Now Playing scrubber & transport buttons stay anchored at one consistent vertical height.
    val bottomActionBarReservePx = with(density) { 64.dp.toPx() } + navBarInsetBottomPx
    val expandedBodyHeightPx = (screenHeightPx - bottomActionBarReservePx).coerceAtLeast(320f)
    val classicArtSizePx = min(
        (screenWidthPx - with(density) { 56.dp.toPx() }).coerceAtLeast(with(density) { 200.dp.toPx() }),
        (expandedBodyHeightPx - with(density) { 332.dp.toPx() }).coerceAtLeast(with(density) { 210.dp.toPx() })
    )
    val classicArtTopPx = statusBarInsetTopPx + with(density) { 32.dp.toPx() }
    val baseUnifiedControlsTopPx = (classicArtTopPx + classicArtSizePx + with(density) { 22.dp.toPx() })
        .coerceAtLeast(with(density) { 250.dp.toPx() })
    val sharedBottomGaps = remember(screenHeightPx, navBarInsetBottomPx, baseUnifiedControlsTopPx, density) {
        computeSharedBottomControlGaps(
            screenHeightPx = screenHeightPx,
            navBarInsetBottomPx = navBarInsetBottomPx,
            unifiedControlsTopPx = baseUnifiedControlsTopPx,
            density = density
        )
    }
    // When Lyrics Preview is OFF, shift Title, Artist, Like & 3-dot smoothly downward toward the
    // lyrics preview position: a fuller shift on tall 4:3 covers (which fill right behind the header),
    // and a balanced moderated shift on 1:1 square covers so there is no excessive blank gap.
    val lyricsOffShiftDp by animateDpAsState(
        targetValue = if (!config.showLyricsPreview) {
            if (isTallCoverLayoutActive) 44.dp else 28.dp
        } else {
            0.dp
        },
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = 220, easing = FastOutSlowInEasing)
        },
        label = "lyrics_off_title_shift_dp"
    )
    val approxBottomChromeHeightPx = with(density) {
        (48.dp + sharedBottomGaps.scrubberToTransportGapDp + SHARED_PLAY_BOX_SIZE +
            sharedBottomGaps.transportBottomGapDp + 74.dp).toPx()
    }
    val maxSafeControlsTopPx = (
        screenHeightPx - navBarInsetBottomPx - approxBottomChromeHeightPx - with(density) { 78.dp.toPx() }
        ).coerceAtLeast(baseUnifiedControlsTopPx)
    val unifiedControlsTopPx = (baseUnifiedControlsTopPx + with(density) { lyricsOffShiftDp.toPx() })
        .coerceAtMost(maxSafeControlsTopPx)
    val edgeArtworkHeightPx = min(
        screenWidthPx,
        (baseUnifiedControlsTopPx + with(density) { 2.dp.toPx() })
    ).coerceAtLeast(with(density) { 240.dp.toPx() })
    val controlsTopPaddingDp = with(density) { unifiedControlsTopPx.toDp() }
    val tallHeroHeightPx = max(
        screenWidthPx * (4f / 3f),
        unifiedControlsTopPx + with(density) { 100.dp.toPx() }
    ).coerceAtMost(screenHeightPx * 0.72f)
    val swipePageSpacingPx = if (config.edgeToEdgeArtwork) {
        screenWidthPx.coerceAtLeast(240f)
    } else {
        (classicArtSizePx + with(density) { 20.dp.toPx() }).coerceAtLeast(240f)
    }

    // Smooth critically-damped spring morph between hero cover (PLAYER) and 44dp header thumbnail
    // (Lyrics / Queue / Related), using the EXACT same spring stiffness (225f) as the
    // Mini-Player <-> Now Playing morph so both transitions share one unified feel.
    val compactSubTabProgress by animateFloatAsState(
        targetValue = if (selectedTab != NowPlayingTab.PLAYER) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 225f
            )
        },
        label = "unified_art_subtab_morph"
    )

    val effectiveProgress = expansionProgress.coerceIn(0f, 1f)
    val miniControlsInteractive by remember {
        derivedStateOf { expansionProgress <= 0.08f }
    }
    val expandedControlsInteractive by remember {
        derivedStateOf { expansionProgress >= 0.55f }
    }

    // Exact container rect in screen coordinates:
    // - Curved topProgress keeps mini-player height & element alignment compact on low drags (0..0.25)
    // - Bottom closes over 0..0.50 in tight lockstep with the floating nav bar (zero overlap, zero bottom leak)
    // - Horizontal padding interpolates smoothly across 0..0.88 in sync with edge-to-edge full-bleed artwork
    val currentHPadPx = lerpFloat(
        collapsedHorizontalPaddingPx,
        0f,
        FastOutSlowInEasing.transform((effectiveProgress / 0.88f).coerceIn(0f, 1f))
    )
    val topProgress = effectiveProgress * effectiveProgress * 0.55f + effectiveProgress * 0.45f
    val bottomCloseProgress = FastOutSlowInEasing.transform((effectiveProgress / 0.50f).coerceIn(0f, 1f))
    val currentBottomPx = lerpFloat(collapsedBottomOffsetPx, 0f, bottomCloseProgress)
    val currentContainerWPx = (screenWidthPx - 2f * currentHPadPx).coerceAtLeast(1f)
    val currentContainerTopPx = lerpFloat(travelPx, 0f, topProgress).coerceAtLeast(0f)
    val currentContainerHPx = (screenHeightPx - currentContainerTopPx - currentBottomPx)
        .coerceAtLeast(miniPlayerHeightPx)
    val currentContainerLeftPx = currentHPadPx.coerceAtLeast(0f)

    val latestExpansionProgress by rememberUpdatedState(expansionProgress)
    var isVerticalDragActive by remember { mutableStateOf(false) }
    val settleVelocityThresholdPx = with(density) { 420.dp.toPx() }

    fun settlePlayerSheet(velocityY: Float, startedFromCollapsed: Boolean) {
        val progress = latestExpansionProgress
        val target = when {
            velocityY <= -settleVelocityThresholdPx -> PlayerSheetAnchor.Expanded
            velocityY >= settleVelocityThresholdPx -> PlayerSheetAnchor.Collapsed
            startedFromCollapsed -> if (progress >= 0.24f) PlayerSheetAnchor.Expanded else PlayerSheetAnchor.Collapsed
            else -> if (progress <= 0.76f) PlayerSheetAnchor.Collapsed else PlayerSheetAnchor.Expanded
        }
        scope.launch {
            anchoredState.animateTo(target)
        }
    }

    // Safety guard: after any light drag or interrupted gesture, guarantee the sheet settles cleanly
    // to Collapsed (0f) or Expanded (1f) and can NEVER stick hovering at an intermediate height.
    LaunchedEffect(isVerticalDragActive, anchoredState.isAnimationRunning, expansionProgress) {
        if (!isVerticalDragActive &&
            !anchoredState.isAnimationRunning &&
            expansionProgress > 0.005f &&
            expansionProgress < 0.995f
        ) {
            delay(50L)
            if (!isVerticalDragActive &&
                !anchoredState.isAnimationRunning &&
                expansionProgress > 0.005f &&
                expansionProgress < 0.995f
            ) {
                val target = if (expansionProgress >= 0.45f) {
                    PlayerSheetAnchor.Expanded
                } else {
                    PlayerSheetAnchor.Collapsed
                }
                anchoredState.animateTo(target)
            }
        }
    }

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
    val subTabHeaderHeightPx = statusBarInsetTopPx + with(density) { 74.dp.toPx() }
    val compactSongRowBottomPx = statusBarInsetTopPx + with(density) { 74.dp.toPx() }
    val compactHeaderSwipePageWidthPx = (screenWidthPx - with(density) { 126.dp.toPx() }).coerceAtLeast(160f)

    // Strict axis-locked gesture detector in SCREEN coordinates (extracted to keep register count low)
    val unifiedGestureModifier = rememberUnifiedPlayerGestureModifier(
        trackVideoId = track.videoId,
        travelPx = travelPx,
        swipePageSpacingPx = swipePageSpacingPx,
        edgeArtworkHeightPx = edgeArtworkHeightPx,
        classicArtSizePx = classicArtSizePx,
        classicArtTopPx = classicArtTopPx,
        subTabHeaderHeightPx = subTabHeaderHeightPx,
        compactSongRowBottomPx = compactSongRowBottomPx,
        compactHeaderSwipePageWidthPx = compactHeaderSwipePageWidthPx,
        unifiedControlsTopPx = unifiedControlsTopPx,
        currentContainerLeftPx = currentContainerLeftPx,
        currentContainerTopPx = currentContainerTopPx,
        expansionProgress = expansionProgress,
        hasPrev = prevTrack != null,
        hasNext = nextTrack != null,
        selectedTab = selectedTab,
        edgeToEdgeArtwork = config.edgeToEdgeArtwork,
        isTallCoverLayoutActive = isTallCoverLayoutActive,
        miniTextPageWidthPx = miniTextPageWidthPx,
        anchoredState = anchoredState,
        miniTextSwipeAnim = miniTextSwipeAnim,
        artworkSwipeAnim = artworkSwipeAnim,
        compactHeaderSwipeAnim = compactHeaderSwipeAnim,
        reducedMotion = reducedMotion,
        onVerticalDragActiveChange = { isVerticalDragActive = it },
        onSettleSheet = ::settlePlayerSheet,
        onSkipNext = actions.onSkipNext,
        onSwipePrevious = actions.onSwipePrevious
    )

    val useHardwareLiquidGlass = liquidGlass &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        liquidGlassBackdrop != null
    val touchShieldSource = remember { MutableInteractionSource() }

    var measuredExpandedPlayCenterYPx by remember(screenHeightPx, navBarInsetBottomPx) {
        mutableFloatStateOf(0f)
    }
    // Horizontally exact screen-space centers (zero child-before-parent layout skew or rightward drift!)
    val resolvedExpandedPlayCenterXPx = screenWidthPx * 0.5f
    val resolvedExpandedPlayCenterYPx = if (measuredExpandedPlayCenterYPx > 1f) {
        measuredExpandedPlayCenterYPx
    } else {
        sharedBottomGaps.estimatedPlayCenterYPx
    }
    val resolvedMiniPlayScreenXPx = screenWidthPx - collapsedHorizontalPaddingPx - with(density) { 28.dp.toPx() }
    val resolvedMiniPlayScreenYPx = travelPx + miniPlayerHeightPx * 0.5f
    var isSubTabChromeHidden by remember { mutableStateOf(false) }

    val sharedArtworkGeometry = remember(
        miniPlayerHeightPx,
        statusBarInsetTopPx,
        screenWidthPx,
        screenHeightPx,
        edgeArtworkHeightPx,
        tallHeroHeightPx,
        unifiedControlsTopPx,
        classicArtSizePx,
        classicArtTopPx,
        swipePageSpacingPx
    ) {
        SharedArtworkGeometry(
            miniPlayerHeightPx = miniPlayerHeightPx,
            statusBarInsetTopPx = statusBarInsetTopPx,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            edgeArtworkHeightPx = edgeArtworkHeightPx,
            tallHeroHeightPx = tallHeroHeightPx,
            controlsTopPx = unifiedControlsTopPx,
            classicArtSizePx = classicArtSizePx,
            classicArtTopPx = classicArtTopPx,
            swipePageSpacingPx = swipePageSpacingPx
        )
    }

    // Single-source-of-truth layer ownership across ALL tabs (PLAYER, LYRICS, QUEUE, RELATED):
    // - Collapsed rest + entire morph (p < 0.998): UnifiedMiniAndMorphControlsLayer ONLY
    //   (Zero composable swap on touch/drag start -> zero 1-frame resize or position snap!)
    // - Expanded rest (p >= 0.998): ExpandedNowPlayingLayer Title/Artist & Play/Pause ONLY
    val isContinuousPlayerMorphing = effectiveProgress > 0.002f && effectiveProgress < 0.998f
    val showUnifiedMiniAndMorph = effectiveProgress < 0.998f
    val nowPlayingBackdrop = rememberLiquidGlassBackdropState()
    val nowPlayingArtworkBackdrop = rememberLiquidGlassBackdropState()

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
            // Keep unifiedGestureModifier BEFORE any progress-dependent visual modifiers so crossing
            // collapsedGlassStrength / clickable thresholds NEVER tears down the active gesture coroutine
            // mid-drag — the mini-player stays locked 1:1 to your thumb until release.
            .then(unifiedGestureModifier)
            .then(
                if (useHardwareLiquidGlass && collapsedGlassStrength > 0.01f) {
                    Modifier
                        .liquidGlassBackdropSurface(
                            backdrop = liquidGlassBackdrop,
                            isDark = isDarkTheme,
                            tintColor = if (isDarkTheme) Color(0xFF121212) else Color(0xFFFAFAFA),
                            cornerRadius = containerCornerDp,
                            enabled = true,
                            strength = collapsedGlassStrength,
                            blurRadius = if (isDarkTheme) 6.dp else 8.dp,
                            bezelWidth = 22.dp,
                            refractionAmount = 24.dp,
                            dispersionAmount = 2.8.dp,
                            tintAlpha = if (isDarkTheme) 0.36f else 0.62f,
                            adaptiveDarken = if (isDarkTheme) 0.36f else 0.90f,
                            vibrancy = 1.5f
                        )
                        // Smoothly crossfade to opaque base in sync with backdrop so no empty dark void hangs mid-drag
                        .background(expandedOpaqueBase.copy(alpha = opaqueProgress))
                        .border(
                            border = LiquidGlassStyle.rimBorder(
                                isDark = isDarkTheme,
                                width = 0.9.dp,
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
                                    .liquidGlassSheen(
                                        isDark = isDarkTheme,
                                        strength = collapsedGlassStrength
                                    )
                                    .border(
                                        border = LiquidGlassStyle.rimBorder(
                                            isDark = isDarkTheme,
                                            width = 0.9.dp,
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
    ) {
        // --- Layer 1: Expanded Opaque Now Playing Backdrop (cached GPU snapshot per track/cover for locked 120fps) ---
        var npBackdropSettleTick by remember { mutableIntStateOf(0) }
        val isNpExpandedBackdropActive = useHardwareLiquidGlass && effectiveProgress > 0.55f
        LaunchedEffect(
            track.videoId,
            blurredBgBitmap,
            config.backgroundStyle,
            selectedTab,
            isNpExpandedBackdropActive
        ) {
            if (!isNpExpandedBackdropActive) return@LaunchedEffect
            npBackdropSettleTick++
            // Re-capture once ExpandedBackdropLayer's 260ms Queue/Lyrics dim scrim fade finishes
            // so closing Queue never freezes the dimmed dark scrim inside the Heart / 3-dot glass.
            delay(320L)
            npBackdropSettleTick++
        }
        if (effectiveProgress > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .captureLiquidGlassBackdrop(
                        state = nowPlayingBackdrop,
                        enabled = isNpExpandedBackdropActive,
                        snapshotKey = listOf<Any?>(
                            track.videoId,
                            blurredBgBitmap,
                            config.backgroundStyle,
                            selectedTab != NowPlayingTab.PLAYER,
                            npBackdropSettleTick
                        )
                    )
            ) {
                ExpandedBackdropLayer(
                    effectiveProgress = effectiveProgress,
                    simpleBackgroundBrush = simpleBackgroundBrush,
                    backgroundStyle = config.backgroundStyle,
                    blurredBgBitmap = blurredBgBitmap,
                    isSubTabOpen = selectedTab != NowPlayingTab.PLAYER,
                    reducedMotion = reducedMotion
                )
            }
        }

        // --- Layer 1B: SINGLE SHARED MORPHING ALBUM ARTWORK ---
        // Behind Layer 2 on PLAYER tab so 4:3 static covers dissolve smoothly behind title/controls,
        // and elevated cleanly ABOVE Layer 2 (zIndex = 2f) while shrinking/expanding into Lyrics or Queue
        // so the album art ALWAYS sits on top of the lyrics source / offset / share buttons & header.
        val currentSwipePx = if (effectiveProgress > 0.85f && selectedTab == NowPlayingTab.PLAYER) {
            artworkSwipeAnim.value
        } else {
            0f
        }
        val subTabAnimatedFade = FastOutSlowInEasing.transform(
            (1f - compactSubTabProgress / 0.42f).coerceIn(0f, 1f)
        )
        val tallGestureGate = if (isTallEditorialCandidate) {
            ((effectiveProgress - 0.74f) / 0.26f).coerceIn(0f, 1f) * subTabAnimatedFade
        } else {
            0f
        }
        val tallReadyAlpha by animateFloatAsState(
            targetValue = if (isTallEditorialCandidate && isTallEditorialVideoReady) 1f else 0f,
            animationSpec = tween(durationMillis = if (isTallEditorialVideoReady && !reducedMotion) 450 else 0),
            label = "tall_editorial_ready_alpha"
        )
        val tallEditorialVisualAlpha = (tallReadyAlpha * tallGestureGate).coerceIn(0f, 1f)
        val squareAnimatedUrl = animatedCover?.takeUnless { it.isTall }?.url
        val tallEditorialCover = animatedCover?.takeIf { isTallEditorialCandidate }

        // Refract live animated artwork (~30fps while playing) and automatically settle static Coil covers
        // into nowPlayingArtworkBackdrop so ♡, ⋮, and A-B Loop glass buttons refract actual flames/cover art!
        val activeMenuOverlay = com.amil.treblewave.ui.theme.LocalLiquidGlassMenuOverlay.current
        val activeDialogOverlay = com.amil.treblewave.ui.theme.LocalLiquidGlassDialogOverlay.current
        val isAnyNpOverlayOpen = activeMenuOverlay?.isOverlayVisible == true ||
            activeDialogOverlay?.isOverlayVisible == true
        val isNpArtworkLayerEnabled = useHardwareLiquidGlass && effectiveProgress > 0.55f
        val isNpArtworkCaptureActive = isNpArtworkLayerEnabled &&
            selectedTab == NowPlayingTab.PLAYER &&
            compactSubTabProgress < 0.05f
        val isAnyNpAnimatedVideoPlaying = isNpArtworkCaptureActive &&
            !isAnyNpOverlayOpen &&
            playerState.isPlaying &&
            config.animatedCoverArtEnabled &&
            ((tallEditorialCover != null && tallEditorialVisualAlpha > 0.02f) || !squareAnimatedUrl.isNullOrBlank())
        val npVideoRefreshTick = rememberVideoBackdropRefreshTick(
            isVideoActivelyPlaying = isAnyNpAnimatedVideoPlaying,
            fps = 30
        )
        var artworkSettleTick by remember { mutableIntStateOf(0) }
        LaunchedEffect(
            track.videoId,
            track.thumbnailUrl,
            blurredBgBitmap,
            config.edgeToEdgeArtwork,
            useDirectTallStaticCover,
            tallEditorialVisualAlpha > 0.02f,
            selectedTab,
            isNpArtworkCaptureActive
        ) {
            if (!isNpArtworkCaptureActive) return@LaunchedEffect
            artworkSettleTick++
            delay(160L)
            artworkSettleTick++
            delay(360L)
            artworkSettleTick++
        }
        val artworkBackdropKey = remember(
            track.videoId,
            blurredBgBitmap,
            artworkSettleTick,
            config.edgeToEdgeArtwork,
            useDirectTallStaticCover,
            (effectiveProgress * 40f).roundToInt(),
            (tallEditorialVisualAlpha * 24f).roundToInt(),
            (currentSwipePx * 0.5f).roundToInt()
        ) {
            listOf<Any?>(
                track.videoId,
                blurredBgBitmap,
                artworkSettleTick,
                config.edgeToEdgeArtwork,
                useDirectTallStaticCover,
                (effectiveProgress * 40f).roundToInt(),
                (tallEditorialVisualAlpha * 24f).roundToInt(),
                (currentSwipePx * 0.5f).roundToInt()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (compactSubTabProgress > 0.01f && effectiveProgress > 0.85f) 2f else 0f)
                .captureLiquidGlassBackdrop(
                    state = nowPlayingArtworkBackdrop,
                    enabled = isNpArtworkLayerEnabled,
                    snapshotKey = artworkBackdropKey,
                    freeze = isAnyNpOverlayOpen || !isNpArtworkCaptureActive,
                    drawLiveContent = true,
                    refreshTick = npVideoRefreshTick
                )
        ) {
            SharedMorphingArtworkLayer(
                track = track,
                prevTrack = prevTrack,
                nextTrack = nextTrack,
                geometry = sharedArtworkGeometry,
                effectiveProgress = effectiveProgress,
                compactSubTabProgress = compactSubTabProgress,
                currentSwipePx = currentSwipePx,
                edgeToEdgeArtwork = config.edgeToEdgeArtwork,
                useTallStaticCover = useDirectTallStaticCover,
                useSolidBlackBackdrop = config.backgroundStyle == NowPlayingBackgroundStyle.SIMPLE && !config.dynamicColorsEnabled,
                fallbackAmbientColor = rawAmbientColor,
                animatedCoverArtEnabled = config.animatedCoverArtEnabled,
                squareAnimatedCoverUrl = squareAnimatedUrl,
                currentCoverAlpha = (1f - tallEditorialVisualAlpha).coerceIn(0f, 1f),
                isPlaying = playerState.isPlaying
            )

            // Optional tall 3:4 animated video cover (fades in/out cleanly ONLY when animated cover art exists)
            if (tallEditorialCover != null && effectiveProgress > 0.35f) {
                PlayerTallEditorialCoversHost(
                    track = track,
                    tallEditorialCover = tallEditorialCover,
                    isPlaying = playerState.isPlaying && compactSubTabProgress < 0.55f,
                    useSolidBlackBackdrop = config.backgroundStyle == NowPlayingBackgroundStyle.SIMPLE && !config.dynamicColorsEnabled,
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = screenHeightPx,
                    currentContainerLeftPx = currentContainerLeftPx,
                    currentContainerTopPx = currentContainerTopPx,
                    controlsTopPx = unifiedControlsTopPx,
                    currentSwipePx = currentSwipePx,
                    fallbackAmbientColor = rawAmbientColor,
                    tallEditorialVisualAlpha = tallEditorialVisualAlpha,
                    onTallVideoReadyChanged = { ready -> isTallEditorialVideoReady = ready }
                )
            }
        }

        // --- Layer 2: Fixed Full-Screen Now Playing Controls anchored strictly to screen-space (0, 0) ---
        // Returns parent constraints size (never larger!) so Compose applies ZERO centering offset,
        // keeping lower controls & timestamps locked to fixed full-player coordinates throughout every drag.
        if (effectiveProgress > 0.01f) {
            val fullTitleBlockHalfPx = with(density) { 26.dp.toPx() }
            val miniTitleCenterScreenY = travelPx + miniPlayerHeightPx * 0.5f
            val fullTitleCenterScreenY = unifiedControlsTopPx + fullTitleBlockHalfPx
            val liveTitleRowOffsetYPx = if (isContinuousPlayerMorphing && selectedTab == NowPlayingTab.PLAYER) {
                lerpFloat(miniTitleCenterScreenY, fullTitleCenterScreenY, effectiveProgress) - fullTitleCenterScreenY
            } else {
                0f
            }
            Box(
                modifier = Modifier.layout { measurable, constraints ->
                    val w = screenWidthPx.roundToInt().coerceAtLeast(1)
                    val h = screenHeightPx.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    val layoutW = constraints.maxWidth.coerceAtLeast(1)
                    val layoutH = constraints.maxHeight.coerceAtLeast(1)
                    layout(layoutW, layoutH) {
                        placeable.placeRelative(
                            x = (-currentContainerLeftPx).roundToInt(),
                            y = (-currentContainerTopPx).roundToInt()
                        )
                    }
                }
            ) {
                CompositionLocalProvider(
                    LocalNowPlayingLiquidGlassBackdrop provides nowPlayingBackdrop,
                    LocalNowPlayingArtworkBackdrop provides if (isNpArtworkCaptureActive) nowPlayingArtworkBackdrop else null
                ) {
                    ExpandedNowPlayingLayer(
                    state = ExpandedNowPlayingState(
                        track = track,
                        prevTrack = prevTrack,
                        nextTrack = nextTrack,
                        compactHeaderSwipePx = if (effectiveProgress > 0.85f && selectedTab != NowPlayingTab.PLAYER) {
                            compactHeaderSwipeAnim.value
                        } else {
                            0f
                        },
                        playerState = playerState,
                        durationMs = durationMs,
                        effectiveProgress = effectiveProgress,
                        compactSubTabProgress = compactSubTabProgress,
                        isMorphingPlayer = isContinuousPlayerMorphing,
                        expandedControlsInteractive = expandedControlsInteractive,
                        controlsTopPaddingDp = controlsTopPaddingDp,
                        scrubberToTransportGapDp = sharedBottomGaps.scrubberToTransportGapDp,
                        transportBottomGapDp = sharedBottomGaps.transportBottomGapDp,
                        titleRowOffsetYPx = liveTitleRowOffsetYPx,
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
                        downloadProgressMap = downloadProgressMap,
                        isLyricsSelectionMode = isLyricsSelectionMode,
                        selectedLyricIndices = selectedLyricIndices,
                        lyricsSelectionLimitHitNonce = lyricsSelectionLimitHitNonce,
                        lyricsOffsetMs = lyricsOffsetMs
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
                    onEnterLyricsSelectionMode = {
                        selectedLyricIndices = emptySet()
                        isLyricsSelectionMode = true
                    },
                    onCancelLyricsSelectionMode = {
                        isLyricsSelectionMode = false
                        selectedLyricIndices = emptySet()
                    },
                    onToggleSelectLyricLine = { lineIdx ->
                        if (lineIdx in selectedLyricIndices) {
                            selectedLyricIndices = selectedLyricIndices - lineIdx
                        } else if (selectedLyricIndices.size < MAX_LYRICS_SHARE_LINES) {
                            selectedLyricIndices = selectedLyricIndices + lineIdx
                        } else {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            lyricsSelectionLimitHitNonce++
                        }
                    },
                    onConfirmLyricsSelection = {
                        val lines = resolveSelectedLyricLines()
                        if (lines.isNotEmpty()) {
                            lyricsSharePreviewLines = lines
                        }
                    },
                    onOpenTrackMenu = { anchor ->
                        trackMenuAnchorBounds = anchor
                        showTrackOptionsSheet = true
                    },
                    onOpenAudioOutput = { showAudioOutputSheet = true },
                    onCollapsePlayer = ::collapsePlayer,
                    onDragDownDelta = { dy ->
                        isVerticalDragActive = true
                        anchoredState.dispatchRawDelta(dy)
                    },
                    onDragDownRelease = { vy ->
                        isVerticalDragActive = false
                        settlePlayerSheet(vy, startedFromCollapsed = false)
                    },
                    onExpandedPlayCenterMeasured = { _, yPx ->
                        if (yPx > 1f) measuredExpandedPlayCenterYPx = yPx
                    },
                    onBottomChromeHiddenChange = { hidden -> isSubTabChromeHidden = hidden }
                )
                }
            }
        }

        // Subtle, compact top status-bar black fade keeping time, Wi-Fi, signal & battery icons legible
        // over bright album covers on Now Playing (extracted + GPU-alpha faded, zero per-frame Pair arrays).
        val topStatusScrimAlpha = ((effectiveProgress - 0.65f) / 0.35f).coerceIn(0f, 1f)
        if (topStatusScrimAlpha > 0.01f && npPalette.isDarkBackdrop) {
            Box(modifier = Modifier.fillMaxSize().zIndex(4f)) {
                NowPlayingTopStatusBarScrim(
                    statusBarInsetTopPx = statusBarInsetTopPx,
                    scrimAlpha = topStatusScrimAlpha
                )
            }
        }

        // --- Layer 4: SINGLE Unified Resting Mini-Player + Continuous Morph Overlay (above artwork) ---
        // Rendered continuously for all `effectiveProgress < 0.998f` (including resting `0f`) so
        // touching or dragging upward never swaps composables, never resizes text, and never jumps.
        if (showUnifiedMiniAndMorph) {
            Box(modifier = Modifier.fillMaxSize().zIndex(5f)) {
                UnifiedMiniAndMorphControlsLayer(
                track = track,
                prevTrack = prevTrack,
                nextTrack = nextTrack,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                effectiveProgress = effectiveProgress,
                compactSubTabProgress = compactSubTabProgress,
                edgeToEdgeArtwork = config.edgeToEdgeArtwork,
                isBottomChromeHidden = isSubTabChromeHidden && selectedTab != NowPlayingTab.PLAYER,
                interactive = miniControlsInteractive,
                miniTextSwipePx = miniTextSwipeAnim.value,
                miniTextPageWidthPx = miniTextPageWidthPx,
                reducedMotion = reducedMotion,
                geometry = sharedArtworkGeometry,
                collapsedHorizontalPaddingPx = collapsedHorizontalPaddingPx,
                travelPx = travelPx,
                containerLeftPx = currentContainerLeftPx,
                containerTopPx = currentContainerTopPx,
                containerHeightPx = currentContainerHPx,
                expandedControlsTopPx = unifiedControlsTopPx,
                miniPlayScreenXPx = resolvedMiniPlayScreenXPx,
                miniPlayScreenYPx = resolvedMiniPlayScreenYPx,
                expandedPlayCenterXPx = resolvedExpandedPlayCenterXPx,
                expandedPlayCenterYPx = resolvedExpandedPlayCenterYPx,
                collapsedTitleColor = cs.onSurface,
                collapsedArtistColor = if (isDarkTheme) cs.onSurfaceVariant else Color(0xFF1C1C1E).copy(alpha = 0.76f),
                expandedTitleColor = npPalette.onBackdrop,
                expandedArtistColor = npPalette.onBackdropVariant,
                onPageWidthChanged = { miniTextPageWidthPx = it },
                onExpand = ::expandPlayer,
                onTogglePlayPause = actions.onTogglePlayPause
                )
            }
        }
    }

    // Full-screen 9:16 Lyrics Share Card Preview overlay (above Now Playing & system gestures)
    LyricsSharePreviewHost(
        track = track,
        previewLines = lyricsSharePreviewLines,
        effectiveProgress = effectiveProgress,
        reducedMotion = reducedMotion,
        onBackToSelection = { lyricsSharePreviewLines = null },
        onDismissAll = {
            lyricsSharePreviewLines = null
            isLyricsSelectionMode = false
            selectedLyricIndices = emptySet()
        }
    )
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PlayerErrorBanner(
    errorMessage: String,
    hasCurrentTrack: Boolean,
    expansionProgress: Float,
    collapsedBottomOffsetPx: Float,
    miniPlayerHeightPx: Float,
    onDismissError: () -> Unit
) {
    val density = LocalDensity.current
    val cs = MaterialTheme.colorScheme
    val showAtTop = expansionProgress >= 0.5f
    val errorBottomOffsetPx = if (hasCurrentTrack) {
        collapsedBottomOffsetPx + miniPlayerHeightPx + with(density) { 8.dp.toPx() }
    } else {
        collapsedBottomOffsetPx
    }
    val bannerAlpha = if (showAtTop) {
        ((expansionProgress - 0.5f) / 0.25f).coerceIn(0f, 1f)
    } else {
        (1f - (expansionProgress - 0.25f) / 0.25f).coerceIn(0f, 1f)
    }
    Surface(
        modifier = Modifier
            .align(if (showAtTop) Alignment.TopCenter else Alignment.BottomCenter)
            .zIndex(62f)
            .fillMaxWidth()
            .then(
                if (showAtTop) {
                    Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                } else {
                    Modifier
                        .padding(horizontal = MINI_PLAYER_HORIZONTAL_PADDING)
                        .padding(bottom = with(density) { errorBottomOffsetPx.toDp() })
                }
            )
            .graphicsLayer { alpha = bannerAlpha },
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
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismissError,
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

@Composable
private fun rememberNowPlayingPalette(
    isDarkBackdrop: Boolean,
    cs: ColorScheme
): NowPlayingPalette = remember(isDarkBackdrop, cs) {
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
            seekTrackInactive = Color(0x80FFFFFF),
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

@Composable
private fun rememberSimpleNowPlayingBrush(
    dynamicColorsEnabled: Boolean,
    animatedAmbientColor: Color,
    cs: ColorScheme
): Brush {
    return if (dynamicColorsEnabled) {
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
}

@Composable
private fun rememberDarkBackdropScheme(cs: ColorScheme): ColorScheme = remember(cs) {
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

@Composable
private fun androidx.compose.foundation.layout.BoxScope.NowPlayingTopStatusBarScrim(
    statusBarInsetTopPx: Float,
    scrimAlpha: Float
) {
    val density = LocalDensity.current
    val staticTopScrimBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.44f),
            0.56f to Color.Black.copy(alpha = 0.16f),
            1.0f to Color.Transparent
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(with(density) { statusBarInsetTopPx.toDp() } + 24.dp)
            .align(Alignment.TopCenter)
            .graphicsLayer { alpha = scrimAlpha.coerceIn(0f, 1f) }
            .background(staticTopScrimBrush)
    )
}

@Composable
private fun PlayerTallEditorialCoversHost(
    track: Track,
    tallEditorialCover: AnimatedCoverResult,
    isPlaying: Boolean,
    useSolidBlackBackdrop: Boolean,
    screenWidthPx: Float,
    screenHeightPx: Float,
    currentContainerLeftPx: Float,
    currentContainerTopPx: Float,
    controlsTopPx: Float,
    currentSwipePx: Float,
    fallbackAmbientColor: Color,
    tallEditorialVisualAlpha: Float,
    onTallVideoReadyChanged: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier.layout { measurable, constraints ->
            val w = screenWidthPx.roundToInt().coerceAtLeast(1)
            val h = screenHeightPx.roundToInt().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(w, h))
            val layoutW = constraints.maxWidth.coerceAtLeast(1)
            val layoutH = constraints.maxHeight.coerceAtLeast(1)
            layout(layoutW, layoutH) {
                placeable.placeRelative(
                    x = (-currentContainerLeftPx).roundToInt(),
                    y = (-currentContainerTopPx).roundToInt()
                )
            }
        }
    ) {
        TallEditorialAnimatedCoverLayer(
            trackVideoId = track.videoId,
            animatedCover = tallEditorialCover,
            isPlaying = isPlaying,
            useSolidBlackBackdrop = useSolidBlackBackdrop,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            controlsTopPx = controlsTopPx,
            currentSwipePx = currentSwipePx,
            fallbackAmbientColor = fallbackAmbientColor,
            visualAlpha = tallEditorialVisualAlpha,
            onReadyChanged = onTallVideoReadyChanged
        )
    }
}

@Composable
private fun LyricsSharePreviewHost(
    track: Track,
    previewLines: List<String>?,
    effectiveProgress: Float,
    reducedMotion: Boolean,
    onBackToSelection: () -> Unit,
    onDismissAll: () -> Unit
) {
    var cachedPreviewLines by remember(track.videoId) { mutableStateOf<List<String>>(emptyList()) }
    if (previewLines != null && previewLines.isNotEmpty()) {
        cachedPreviewLines = previewLines
    }
    AnimatedVisibility(
        visible = previewLines != null && effectiveProgress >= 0.90f,
        enter = fadeIn(tween(if (reducedMotion) 0 else 200)),
        exit = fadeOut(tween(if (reducedMotion) 0 else 160)),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(65f)
    ) {
        if (cachedPreviewLines.isNotEmpty()) {
            LyricsSharePreviewOverlay(
                track = track,
                selectedLines = cachedPreviewLines,
                onBackToSelection = onBackToSelection,
                onDismissAll = onDismissAll
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberUnifiedPlayerGestureModifier(
    trackVideoId: String,
    travelPx: Float,
    swipePageSpacingPx: Float,
    edgeArtworkHeightPx: Float,
    classicArtSizePx: Float,
    classicArtTopPx: Float,
    subTabHeaderHeightPx: Float,
    compactSongRowBottomPx: Float,
    compactHeaderSwipePageWidthPx: Float,
    unifiedControlsTopPx: Float,
    currentContainerLeftPx: Float,
    currentContainerTopPx: Float,
    expansionProgress: Float,
    hasPrev: Boolean,
    hasNext: Boolean,
    selectedTab: NowPlayingTab,
    edgeToEdgeArtwork: Boolean,
    isTallCoverLayoutActive: Boolean,
    miniTextPageWidthPx: Float,
    anchoredState: AnchoredDraggableState<PlayerSheetAnchor>,
    miniTextSwipeAnim: Animatable<Float, *>,
    artworkSwipeAnim: Animatable<Float, *>,
    compactHeaderSwipeAnim: Animatable<Float, *>,
    reducedMotion: Boolean,
    onVerticalDragActiveChange: (Boolean) -> Unit,
    onSettleSheet: (velocityY: Float, startedFromCollapsed: Boolean) -> Unit,
    onSkipNext: () -> Unit,
    onSwipePrevious: () -> Unit
): Modifier {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val latestContainerLeftPx by rememberUpdatedState(currentContainerLeftPx)
    val latestContainerTopPx by rememberUpdatedState(currentContainerTopPx)
    val latestExpansionProgress by rememberUpdatedState(expansionProgress)
    val latestHasPrev by rememberUpdatedState(hasPrev)
    val latestHasNext by rememberUpdatedState(hasNext)
    val latestSelectedTab by rememberUpdatedState(selectedTab)
    val latestEdgeToEdge by rememberUpdatedState(edgeToEdgeArtwork)
    val latestTallEditorialActive by rememberUpdatedState(isTallCoverLayoutActive)
    val latestControlsTopPx by rememberUpdatedState(unifiedControlsTopPx)
    val latestMiniTextPageWidthPx by rememberUpdatedState(miniTextPageWidthPx.coerceAtLeast(160f))
    val latestOnVerticalDragActiveChange by rememberUpdatedState(onVerticalDragActiveChange)
    val latestOnSettleSheet by rememberUpdatedState(onSettleSheet)
    val latestOnSkipNext by rememberUpdatedState(onSkipNext)
    val latestOnSwipePrevious by rememberUpdatedState(onSwipePrevious)

    return Modifier.pointerInput(
        trackVideoId,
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
            val startedCollapsed = latestExpansionProgress < 0.08f
            val startedOnPlayerTab = latestSelectedTab == NowPlayingTab.PLAYER
            val startedOnSubTabHeader = !startedCollapsed && !startedOnPlayerTab &&
                startLocalPos.y <= subTabHeaderHeightPx
            val startedOnCompactSongRow = !startedCollapsed && !startedOnPlayerTab &&
                startLocalPos.y <= compactSongRowBottomPx
            if (!startedCollapsed && !startedOnPlayerTab && !startedOnSubTabHeader) {
                return@awaitEachGesture
            }
            val startedInArtworkRegion = if (!startedCollapsed && startedOnPlayerTab) {
                if (latestEdgeToEdge || latestTallEditorialActive) {
                    startLocalPos.y <= latestControlsTopPx
                } else {
                    startLocalPos.y in (classicArtTopPx - 12f)..(classicArtTopPx + classicArtSizePx + 12f)
                }
            } else {
                false
            }

            var axis = UnifiedDragAxis.NONE
            var didSettleVertical = false
            var didSettleHorizontal = false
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
                                latestOnVerticalDragActiveChange(false)
                                val vy = velocityTracker.calculateVelocity().y
                                latestOnSettleSheet(vy, startedCollapsed)
                            }
                            UnifiedDragAxis.HORIZONTAL -> {
                                didSettleHorizontal = true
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
                                                latestOnSkipNext()
                                                miniTextSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrev -> {
                                            scope.launch {
                                                miniTextSwipeAnim.animateTo(
                                                    targetValue = pageW,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 130)
                                                )
                                                latestOnSwipePrevious()
                                                miniTextSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrevRestart -> {
                                            latestOnSwipePrevious()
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
                                } else if (startedOnCompactSongRow) {
                                    val vx = velocityTracker.calculateVelocity().x
                                    val pageW = compactHeaderSwipePageWidthPx
                                    val offset = compactHeaderSwipeAnim.value
                                    val triggerThreshold = pageW * 0.25f
                                    val goNext = (offset < -triggerThreshold || (vx < -600f && offset < -18f)) && latestHasNext
                                    val goPrev = (offset > triggerThreshold || (vx > 600f && offset > 18f)) && latestHasPrev
                                    val goPrevRestart = (offset > triggerThreshold || (vx > 600f && offset > 18f)) && !latestHasPrev
                                    when {
                                        goNext -> {
                                            scope.launch {
                                                compactHeaderSwipeAnim.animateTo(
                                                    targetValue = -pageW,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 135)
                                                )
                                                latestOnSkipNext()
                                                compactHeaderSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrev -> {
                                            scope.launch {
                                                compactHeaderSwipeAnim.animateTo(
                                                    targetValue = pageW,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 135)
                                                )
                                                latestOnSwipePrevious()
                                                compactHeaderSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrevRestart -> {
                                            latestOnSwipePrevious()
                                            scope.launch {
                                                compactHeaderSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                            }
                                        }
                                        else -> {
                                            scope.launch {
                                                compactHeaderSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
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
                                                latestOnSkipNext()
                                                artworkSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrev -> {
                                            scope.launch {
                                                artworkSwipeAnim.animateTo(
                                                    targetValue = swipePageSpacingPx,
                                                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 140)
                                                )
                                                latestOnSwipePrevious()
                                                artworkSwipeAnim.snapTo(0f)
                                            }
                                        }
                                        goPrevRestart -> {
                                            latestOnSwipePrevious()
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
                                        axis = UnifiedDragAxis.VERTICAL
                                        latestOnVerticalDragActiveChange(true)
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        anchoredState.dispatchRawDelta(screenDelta.y)
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                        change.consume()
                                    }
                                    else -> {
                                        axis = UnifiedDragAxis.IGNORED
                                    }
                                }
                            } else {
                                when {
                                    startedInArtworkRegion && abs(totalDx) > abs(totalDy) -> {
                                        axis = UnifiedDragAxis.HORIZONTAL
                                        scope.launch { artworkSwipeAnim.stop() }
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                    }
                                    startedOnCompactSongRow && abs(totalDx) > abs(totalDy) -> {
                                        axis = UnifiedDragAxis.HORIZONTAL
                                        val pageW = compactHeaderSwipePageWidthPx
                                        val resistance = when {
                                            totalDx > 0f && !latestHasPrev -> 0.25f
                                            totalDx < 0f && !latestHasNext -> 0.25f
                                            else -> 1f
                                        }
                                        val initialVal = (totalDx * resistance).coerceIn(-pageW, pageW)
                                        scope.launch {
                                            compactHeaderSwipeAnim.stop()
                                            compactHeaderSwipeAnim.snapTo(initialVal)
                                        }
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, currentScreenPos)
                                    }
                                    (startedOnPlayerTab || startedOnSubTabHeader) && abs(totalDy) >= abs(totalDx) -> {
                                        axis = UnifiedDragAxis.VERTICAL
                                        latestOnVerticalDragActiveChange(true)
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
                                } else if (startedOnCompactSongRow) {
                                    val pageW = compactHeaderSwipePageWidthPx
                                    val cur = compactHeaderSwipeAnim.value
                                    val resistance = when {
                                        (cur + screenDelta.x) > 0f && !latestHasPrev -> 0.25f
                                        (cur + screenDelta.x) < 0f && !latestHasNext -> 0.25f
                                        else -> 1f
                                    }
                                    val nextVal = (cur + screenDelta.x * resistance).coerceIn(-pageW, pageW)
                                    scope.launch { compactHeaderSwipeAnim.snapTo(nextVal) }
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
                if (axis == UnifiedDragAxis.VERTICAL) {
                    latestOnVerticalDragActiveChange(false)
                    if (!didSettleVertical) {
                        val vy = runCatching { velocityTracker.calculateVelocity().y }.getOrDefault(0f)
                        latestOnSettleSheet(vy, startedCollapsed)
                    }
                } else if (axis == UnifiedDragAxis.HORIZONTAL && !didSettleHorizontal) {
                    scope.launch {
                        when {
                            startedCollapsed -> miniTextSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                            startedOnCompactSongRow -> compactHeaderSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                            else -> artworkSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                        }
                    }
                }
            }
        }
    }
}

private class ExpandedNowPlayingState(
    val track: Track,
    val prevTrack: Track?,
    val nextTrack: Track?,
    val compactHeaderSwipePx: Float,
    val playerState: PlayerUiState,
    val durationMs: Long,
    val effectiveProgress: Float,
    val compactSubTabProgress: Float,
    val isMorphingPlayer: Boolean,
    val expandedControlsInteractive: Boolean,
    val controlsTopPaddingDp: Dp,
    val scrubberToTransportGapDp: Dp,
    val transportBottomGapDp: Dp,
    val titleRowOffsetYPx: Float,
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
    val downloadProgressMap: Map<String, TrackDownloadProgress>,
    val isLyricsSelectionMode: Boolean,
    val selectedLyricIndices: Set<Int>,
    val lyricsSelectionLimitHitNonce: Int,
    val lyricsOffsetMs: Long = 0L
)

private class SharedArtworkGeometry(
    val miniPlayerHeightPx: Float,
    val statusBarInsetTopPx: Float,
    val screenWidthPx: Float,
    val screenHeightPx: Float,
    val edgeArtworkHeightPx: Float,
    val tallHeroHeightPx: Float,
    val controlsTopPx: Float,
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
    val strings = LocalAppStrings.current

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingMs = playerState.sleepTimerRemainingMs,
            isEndOfTrackActive = playerState.sleepTimerEndOfTrack,
            onDismiss = onDismissSleepTimer,
            onSelectMinutes = { mins ->
                actions.onSetSleepTimerMinutes(mins)
                onDismissSleepTimer()
            },
            onSelectCustomDurationMs = { durationMs ->
                actions.onSetSleepTimerDurationMs(durationMs)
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
            playerState.sleepTimerEndOfTrack -> strings.sleepTimerEndOfTrack
            playerState.sleepTimerRemainingMs != null -> formatMillis(playerState.sleepTimerRemainingMs)
            else -> null
        }
        val loopA = playerState.loopStartMs
        val loopB = playerState.loopEndMs
        val abLoopLabel = when {
            loopA == null -> "${strings.abLoopTitle} • ${strings.abLoopSetA}"
            loopB == null -> "${strings.abLoopTitle} • ${strings.abLoopSetB} (${formatMillis(loopA)})"
            else -> "${strings.abLoopClear} (${formatMillis(loopA)}–${formatMillis(loopB)})"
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
            autoplayEnabled = playerState.autoplayEnabled,
            onToggleAutoplay = {
                actions.onToggleAutoplay()
                onDismissTrackOptions()
            },
            onSleepTimerClick = onOpenSleepTimerFromOptions,
            sleepTimerBadge = sleepTimerBadge,
            abLoopLabel = abLoopLabel,
            onAbLoopClick = {
                actions.onStepAbLoop()
                onDismissTrackOptions()
            },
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
            onShowSongInfo = actionHandler?.let { handler ->
                {
                    onDismissTrackOptions()
                    handler.onShowSongInfo(track)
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
    onEnterLyricsSelectionMode: () -> Unit,
    onCancelLyricsSelectionMode: () -> Unit,
    onToggleSelectLyricLine: (Int) -> Unit,
    onConfirmLyricsSelection: () -> Unit,
    onOpenTrackMenu: (Rect?) -> Unit,
    onOpenAudioOutput: () -> Unit,
    onCollapsePlayer: () -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: (Float) -> Unit,
    onExpandedPlayCenterMeasured: (Float, Float) -> Unit,
    onBottomChromeHiddenChange: (Boolean) -> Unit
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
    val statusBarInsetTopPx = WindowInsets.statusBars.getTop(density).toFloat()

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

    val effectivePreviewPositionMs = (displayPositionMs - state.lyricsOffsetMs).coerceAtLeast(0L)
    val lyricsPreviewText = remember(state.trackLyrics, effectivePreviewPositionMs, strings.lyricsPreview) {
        val lyrics = state.trackLyrics
        if (lyrics != null && lyrics.hasSyncedLyrics) {
            val idx = lyrics.syncedLines.indexOfLast { it.timeMs <= effectivePreviewPositionMs + 250L }
            val lineText = if (idx >= 0) lyrics.syncedLines[idx].text.trim() else ""
            lineText.ifBlank { strings.lyricsPreview }
        } else {
            strings.lyricsPreview
        }
    }

    // Auto-hide bottom playback chrome on scroll-down OR after 3.5s of inactivity in Lyrics / Queue / Related;
    // bring back smoothly on tap or scroll-up and reset the timer on every touch, scroll, tap, or scrub.
    var hideBottomChrome by remember { mutableStateOf(false) }
    var isQueueItemDragging by remember { mutableStateOf(false) }
    var chromeActivityNonce by remember { mutableLongStateOf(0L) }
    var isAnyPointerDown by remember { mutableStateOf(false) }
    fun revealAndResetChromeTimer() {
        hideBottomChrome = false
        chromeActivityNonce++
    }
    fun bumpChromeTimer() {
        chromeActivityNonce++
    }

    // Pre-warm visible Queue thumbnails into ArtworkLoader's shared 256px memory cache whenever
    // Now Playing expands or the queue updates so opening Queue never flashes empty placeholders.
    val queueArtworkLoader = LocalArtworkLoader.current
    LaunchedEffect(playerState.queue, playerState.currentQueueIndex, state.effectiveProgress >= 0.5f, queueArtworkLoader) {
        val loader = queueArtworkLoader ?: return@LaunchedEffect
        if (state.effectiveProgress < 0.5f || playerState.queue.isEmpty()) return@LaunchedEffect
        val start = (playerState.currentQueueIndex - 4).coerceAtLeast(0)
        val end = (playerState.currentQueueIndex + 16).coerceAtMost(playerState.queue.lastIndex)
        val itemsToWarm = (start..end).map { idx ->
            val t = playerState.queue[idx]
            t.videoId to t.thumbnailUrl
        }
        loader.warmFromDiskOrPrefetch(items = itemsToWarm, size = 256, fetchMissingFromNetwork = false)
    }

    LaunchedEffect(selectedTab, track.videoId) {
        hideBottomChrome = false
        isQueueItemDragging = false
        isAnyPointerDown = false
        chromeActivityNonce++
    }
    LaunchedEffect(state.effectiveProgress < 0.25f) {
        if (state.effectiveProgress < 0.25f) {
            hideBottomChrome = false
            isQueueItemDragging = false
            isAnyPointerDown = false
        }
    }
    LaunchedEffect(hideBottomChrome, isQueueItemDragging) {
        onBottomChromeHiddenChange(hideBottomChrome || isQueueItemDragging)
    }
    val isSheetFullyExpanded = state.effectiveProgress >= 0.96f
    LaunchedEffect(
        selectedTab,
        track.videoId,
        hideBottomChrome,
        isQueueItemDragging,
        chromeActivityNonce,
        isAnyPointerDown,
        isDraggingSlider,
        isSheetFullyExpanded
    ) {
        if (selectedTab != NowPlayingTab.PLAYER &&
            !hideBottomChrome &&
            !isQueueItemDragging &&
            !isAnyPointerDown &&
            !isDraggingSlider &&
            isSheetFullyExpanded
        ) {
            delay(3_500L)
            if (selectedTab != NowPlayingTab.PLAYER && !isAnyPointerDown && !isDraggingSlider) {
                hideBottomChrome = true
            }
        }
    }

    val effectiveHideChrome = (hideBottomChrome ||
        isQueueItemDragging ||
        (state.isLyricsSelectionMode && selectedTab == NowPlayingTab.LYRICS)) &&
        selectedTab != NowPlayingTab.PLAYER
    val chromeHideProgress by animateFloatAsState(
        targetValue = if (effectiveHideChrome) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = 240, easing = FastOutSlowInEasing)
        },
        label = "np_bottom_chrome_auto_hide"
    )

    // Secondary full-player controls stay locked at fixed full-screen coordinates and bloom in
    // smoothly across 0.68..0.98 so the lower card never sits as an empty grey slab mid-drag.
    val secondaryExpandedAlpha = FastOutSlowInEasing.transform(
        ((state.effectiveProgress - 0.68f) / 0.30f).coerceIn(0f, 1f)
    )
    // Sub-tab body & chrome fade out cleanly when dragging down from Lyrics/Queue
    val subTabDismissFade = FastOutSlowInEasing.transform(
        ((state.effectiveProgress - 0.72f) / 0.26f).coerceIn(0f, 1f)
    )
    // Mutually exclusive handoff for Title/Artist & Play/Pause: strictly 0f while morph overlay is active
    val morphHandoffAlpha = if (state.isMorphingPlayer || state.effectiveProgress < 0.998f) 0f else 1f

    // Gapless continuous sub-tab transitions with zero ghost Now Playing controls:
    // - Opening Queue/Lyrics: fade Now Playing title row, heart/overflow, and lyric preview out immediately
    //   in the first ~14% so zero faint ghost controls linger mid-screen while the cover shrinks.
    // - Closing Queue/Lyrics: bring them back smoothly once the cover has expanded back past mid-travel.
    val subTabProgress = state.compactSubTabProgress
    val playerMetaAlpha = if (selectedTab != NowPlayingTab.PLAYER) {
        (1f - subTabProgress / 0.14f).coerceIn(0f, 1f)
    } else {
        FastOutSlowInEasing.transform(((1f - subTabProgress - 0.55f) / 0.45f).coerceIn(0f, 1f))
    }
    val subTabHeaderAlpha = FastOutSlowInEasing.transform(((subTabProgress - 0.52f) / 0.42f).coerceIn(0f, 1f))
    val subTabBodyAlpha = FastOutSlowInEasing.transform(((subTabProgress - 0.36f) / 0.52f).coerceIn(0f, 1f))
    val headerTitleSlidePx = (1f - FastOutSlowInEasing.transform(((subTabProgress - 0.52f) / 0.48f).coerceIn(0f, 1f))) *
        with(density) { 12.dp.toPx() }
    val playerMetaSlidePx = -FastOutSlowInEasing.transform((subTabProgress / 0.20f).coerceIn(0f, 1f)) *
        with(density) { 14.dp.toPx() }

    var lastSubTab by remember { mutableStateOf(NowPlayingTab.LYRICS) }
    if (selectedTab != NowPlayingTab.PLAYER) {
        lastSubTab = selectedTab
    }
    val showSubTabLayer = selectedTab != NowPlayingTab.PLAYER || subTabProgress > 0.05f
    var rootLeftInWindowX by remember { mutableFloatStateOf(0f) }
    var rootTopInWindowY by remember { mutableFloatStateOf(0f) }
    var rootOriginMeasured by remember { mutableStateOf(false) }
    val fallbackCompactHeaderPx = statusBarInsetTopPx + with(density) { 65.dp.toPx() }
    var measuredCompactHeaderHeightPx by remember {
        mutableFloatStateOf(fallbackCompactHeaderPx)
    }
    val sharedBaseChromeDp = 48.dp + state.scrubberToTransportGapDp + SHARED_PLAY_BOX_SIZE +
        state.transportBottomGapDp + 74.dp
    var measuredBottomChromeHeightPx by remember(sharedBaseChromeDp) {
        mutableFloatStateOf(with(density) { sharedBaseChromeDp.toPx() })
    }
    val compactHeaderTopPaddingDp = with(density) {
        measuredCompactHeaderHeightPx.coerceAtLeast(fallbackCompactHeaderPx).toDp()
    }
    val subTabBottomPaddingDp = sharedBaseChromeDp + 56.dp
    val scrimColor = if (npPalette.isDarkBackdrop) Color.Black else cs.background
    // Ramp scrim immediately ahead of subTabBodyAlpha (0.36..0.88) so queue rows NEVER bleed
    // faintly behind the bottom playback controls on frame 1 of opening Queue.
    val subTabScrimAlpha = ((subTabProgress / 0.28f).coerceIn(0f, 1f)) *
        (1f - chromeHideProgress).coerceIn(0f, 1f) *
        subTabDismissFade
    val visibleQueueBottomChromeDp = with(density) {
        ((measuredBottomChromeHeightPx + navBarInsetBottomPx) * (1f - chromeHideProgress).coerceIn(0f, 1f)).toDp()
    }

    val latestHideChrome by rememberUpdatedState(hideBottomChrome)
    val latestSelectedTab by rememberUpdatedState(selectedTab)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                // Use unclipped positionInWindow() so container clip bounds never corrupt relative coordinates
                val origin = coords.positionInWindow()
                rootLeftInWindowX = origin.x
                rootTopInWindowY = origin.y
                rootOriginMeasured = true
            }
            // Root-level non-consuming touch monitor: resets the 3.5s idle auto-hide timer on EVERY
            // touch, scroll, tap, or scrub across Queue & Lyrics and starts counting only after release.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    isAnyPointerDown = true
                    if (latestSelectedTab != NowPlayingTab.PLAYER && !latestHideChrome) {
                        bumpChromeTimer()
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            if (event.changes.none { it.pressed }) {
                                break
                            }
                        }
                    } finally {
                        isAnyPointerDown = false
                        if (latestSelectedTab != NowPlayingTab.PLAYER && !latestHideChrome) {
                            bumpChromeTimer()
                        }
                    }
                }
            }
    ) {
        // --- Layer A: Full-screen PLAYER Title/Artist + Heart + Overflow (fades & rides upward cleanly) ---
        if (playerMetaAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = playerMetaAlpha
                        translationY = playerMetaSlidePx
                    }
            ) {
                UnifiedPlayerMetadataHeader(
                    track = track,
                    palette = npPalette,
                    controlsTopPadding = state.controlsTopPaddingDp,
                    titleAlpha = morphHandoffAlpha,
                    secondaryAlpha = secondaryExpandedAlpha,
                    actionButtonsTranslationY = state.titleRowOffsetYPx,
                    isAtRestExpanded = !state.isMorphingPlayer &&
                        selectedTab == NowPlayingTab.PLAYER &&
                        state.effectiveProgress >= 0.995f,
                    interactive = expandedControlsInteractive && selectedTab == NowPlayingTab.PLAYER,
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

        // --- Layer B: Sub-Tab Viewport (Lyrics / Up Next / Related) with raised bottom alpha fade mask ---
        if (showSubTabLayer && subTabBodyAlpha > 0.01f) {
            val isLyricsSelectActive = state.isLyricsSelectionMode && selectedTab == NowPlayingTab.LYRICS
            val chromeVisibleFraction = (1f - chromeHideProgress).coerceIn(0f, 1f) * subTabProgress.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = compactHeaderTopPaddingDp)
                    .clipToBounds()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = subTabBodyAlpha * subTabDismissFade
                    }
                    .drawWithContent {
                        drawContent()
                        val h = size.height
                        if (h > 12f) {
                            // Dissolve tracks & lyric lines completely ABOVE the progress bar OR selection bar
                            val controlsTopFromBottomPx = measuredBottomChromeHeightPx + navBarInsetBottomPx
                            val dissolveBandPx = 88.dp.toPx()
                            val visibleClearEndY = (h - controlsTopFromBottomPx - 8.dp.toPx()).coerceAtLeast(h * 0.34f)
                            val visibleFadeStartY = (visibleClearEndY - dissolveBandPx).coerceAtLeast(h * 0.22f)

                            val hiddenClearEndY = if (isLyricsSelectActive) {
                                (h - (88.dp.toPx() + navBarInsetBottomPx)).coerceAtLeast(h * 0.45f)
                            } else {
                                h
                            }
                            val hiddenFadeStartY = if (isLyricsSelectActive) {
                                (hiddenClearEndY - 64.dp.toPx()).coerceAtLeast(h * 0.32f)
                            } else {
                                (h - 30.dp.toPx()).coerceAtLeast(h * 0.85f)
                            }

                            val clearEndY = lerpFloat(hiddenClearEndY, visibleClearEndY, chromeVisibleFraction)
                            val fadeStartY = lerpFloat(hiddenFadeStartY, visibleFadeStartY, chromeVisibleFraction)
                            val startFrac = (fadeStartY / h).coerceIn(0.20f, 0.96f)
                            val endFrac = (clearEndY / h).coerceIn(startFrac + 0.02f, 1.0f)
                            val span = (endFrac - startFrac).coerceAtLeast(0.02f)
                            val endAlpha = if (isLyricsSelectActive) 0f else lerpFloat(0.18f, 0f, chromeVisibleFraction)

                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.00f to Color.Black,
                                    startFrac to Color.Black,
                                    (startFrac + span * 0.38f).coerceAtMost(0.99f) to Color.Black.copy(
                                        alpha = lerpFloat(0.66f, 0.56f, chromeVisibleFraction)
                                    ),
                                    (startFrac + span * 0.74f).coerceAtMost(0.995f) to Color.Black.copy(
                                        alpha = lerpFloat(0.36f, 0.16f, chromeVisibleFraction)
                                    ),
                                    endFrac to Color.Black.copy(alpha = endAlpha),
                                    1.00f to Color.Black.copy(alpha = endAlpha)
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            ) {
                val activeSubTab = if (selectedTab != NowPlayingTab.PLAYER) selectedTab else lastSubTab
                // Sequential non-overlapping transition prevents Lyrics <-> Queue bleed-through
                AnimatedContent(
                    targetState = activeSubTab,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                        } else {
                            fadeIn(tween(durationMillis = 120, delayMillis = 85, easing = FastOutSlowInEasing))
                                .togetherWith(fadeOut(tween(durationMillis = 85, easing = FastOutSlowInEasing)))
                        }
                    },
                    label = "unified_np_subtab_switch"
                ) { tabToRender ->
                    when (tabToRender) {
                        NowPlayingTab.UP_NEXT -> {
                            UpNextQueuePanel(
                                queue = playerState.queue,
                                queueItemIds = playerState.queueItemIds,
                                currentQueueIndex = playerState.currentQueueIndex,
                                palette = npPalette,
                                onSelectQueueIndex = actions.onSelectQueueIndex,
                                onMoveQueueItem = actions.onMoveQueueItem,
                                onRemoveQueueItem = actions.onRemoveQueueItem,
                                onScrollDirectionChange = { hide ->
                                    if (hide) {
                                        hideBottomChrome = true
                                    } else {
                                        revealAndResetChromeTimer()
                                    }
                                },
                                onDraggingStateChange = { dragging ->
                                    isQueueItemDragging = dragging
                                    if (dragging) {
                                        hideBottomChrome = true
                                    }
                                },
                                visibleBottomChromeDp = visibleQueueBottomChromeDp,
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
                                availableProviders = config.availableLyricsProviders,
                                palette = npPalette,
                                onSelectProvider = onSelectLyricsProvider,
                                onSeekTo = { posMs ->
                                    bumpChromeTimer()
                                    performSeek(posMs)
                                },
                                onScrollDirectionChange = { hide ->
                                    if (hide) {
                                        hideBottomChrome = true
                                    } else {
                                        revealAndResetChromeTimer()
                                    }
                                },
                                isBottomChromeVisible = !effectiveHideChrome,
                                bottomContentPadding = if (state.isLyricsSelectionMode) 116.dp else subTabBottomPaddingDp,
                                isSelectionMode = state.isLyricsSelectionMode,
                                selectedLineIndices = state.selectedLyricIndices,
                                onEnterSelectionMode = onEnterLyricsSelectionMode,
                                onToggleSelectLine = onToggleSelectLyricLine,
                                lyricsOffsetMs = state.lyricsOffsetMs,
                                onLyricsOffsetChange = { newOffsetMs ->
                                    bumpChromeTimer()
                                    actions.onLyricsOffsetChange(track.videoId, newOffsetMs)
                                }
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
                                    onScrollDirectionChange = { hide ->
                                        if (hide) {
                                            hideBottomChrome = true
                                        } else {
                                            revealAndResetChromeTimer()
                                        }
                                    },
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
                    prevTrack = state.prevTrack,
                    nextTrack = state.nextTrack,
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
                    contentAlpha = subTabHeaderAlpha * subTabDismissFade,
                    titleTranslationY = headerTitleSlidePx,
                    horizontalSwipePx = state.compactHeaderSwipePx,
                    hideTitleForMorph = state.isMorphingPlayer,
                    showOverflowMenu = !(state.isLyricsSelectionMode && selectedTab == NowPlayingTab.LYRICS)
                )
            }
        }

        // --- Layer D0: Raised Opaque-Backed Bottom Gradient Scrim Behind Queue & Lyrics Controls ---
        // Begins cleanly ABOVE the progress bar & timestamps and turns fully opaque over the controls
        // zone from frame 1 of opening Queue so rows never bleed faintly behind the controls.
        if (subTabScrimAlpha > 0.01f) {
            val scrimHeightDp = with(density) {
                (measuredBottomChromeHeightPx + navBarInsetBottomPx).toDp()
            } + 96.dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(scrimHeightDp)
                    .graphicsLayer {
                        alpha = subTabScrimAlpha
                    }
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.12f to scrimColor.copy(alpha = 0.28f),
                            0.26f to scrimColor.copy(alpha = 0.72f),
                            0.40f to scrimColor.copy(alpha = 0.96f),
                            0.52f to scrimColor,
                            1.00f to scrimColor
                        )
                    )
            )
        }

        // --- Layer D1: Live Synced Lyrics Preview anchored cleanly right above the scrubber on PLAYER tab ---
        if (config.showLyricsPreview && playerMetaAlpha > 0.01f && secondaryExpandedAlpha > 0.01f) {
            val previewBottomOffsetDp = with(density) { measuredBottomChromeHeightPx.toDp() } + 10.dp
            NowPlayingLiveLyricsPreviewRow(
                lyricsPreviewText = lyricsPreviewText,
                palette = npPalette,
                interactive = expandedControlsInteractive && selectedTab == NowPlayingTab.PLAYER,
                onOpenLyrics = { onSelectTab(NowPlayingTab.LYRICS) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = previewBottomOffsetDp, start = 24.dp, end = 24.dp)
                    .graphicsLayer {
                        translationY = playerMetaSlidePx
                        alpha = playerMetaAlpha * secondaryExpandedAlpha
                    }
            )
        }

        // --- Layer D2: Shared Persistent Bottom Playback Chrome ---
        // Completely unmounted once auto-hidden (chromeHideProgress >= 0.995f) and non-interactive while
        // exiting so invisible hitboxes NEVER block vertical scrolling from the bottom third of Queue/Lyrics.
        if (chromeHideProgress < 0.995f) {
            val chromeInteractive = expandedControlsInteractive && chromeHideProgress < 0.05f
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
                interactive = chromeInteractive,
                onMeasuredHeight = { h -> if (h > 0f) measuredBottomChromeHeightPx = h },
                onUserInteraction = { bumpChromeTimer() },
                onPlayCenterInWindow = { centerInWindow ->
                    if (rootOriginMeasured && chromeHideProgress < 0.01f) {
                        val relativeX = centerInWindow.x - rootLeftInWindowX
                        val relativeY = centerInWindow.y - rootTopInWindowY
                        if (relativeX > 1f && relativeY > 1f) {
                            onExpandedPlayCenterMeasured(relativeX, relativeY)
                        }
                    }
                },
                onSliderDragChange = { newVal ->
                    bumpChromeTimer()
                    isDraggingSlider = true
                    sliderPositionMs = newVal
                },
                onSliderDragFinished = {
                    bumpChromeTimer()
                    performSeek(sliderPositionMs.toLong())
                },
                onSeekDirect = { targetMs ->
                    bumpChromeTimer()
                    performSeek(targetMs)
                },
                onTogglePlayPause = {
                    bumpChromeTimer()
                    actions.onTogglePlayPause()
                },
                onSkipPrevious = {
                    bumpChromeTimer()
                    actions.onSkipPrevious()
                },
                onSkipNext = {
                    bumpChromeTimer()
                    actions.onSkipNext()
                },
                onToggleShuffle = {
                    bumpChromeTimer()
                    actions.onToggleShuffle()
                },
                onCycleRepeatMode = {
                    bumpChromeTimer()
                    actions.onCycleRepeatMode()
                },
                onStepAbLoop = {
                    bumpChromeTimer()
                    actions.onStepAbLoop()
                },
                onClearAbLoop = {
                    bumpChromeTimer()
                    actions.onClearAbLoop()
                },
                onToggleLyrics = {
                    if (expandedControlsInteractive) {
                        revealAndResetChromeTimer()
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
                    if (expandedControlsInteractive) {
                        bumpChromeTimer()
                        onOpenAudioOutput()
                    }
                },
                onToggleQueue = {
                    if (expandedControlsInteractive) {
                        revealAndResetChromeTimer()
                        onSelectTab(
                            if (selectedTab == NowPlayingTab.UP_NEXT) {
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

        // --- Layer D3: Compact Lyrics Share Selection Bar (replaces playback chrome in Selection Mode) ---
        AnimatedVisibility(
            visible = state.isLyricsSelectionMode &&
                selectedTab == NowPlayingTab.LYRICS &&
                state.effectiveProgress >= 0.90f,
            enter = fadeIn(tween(if (reducedMotion) 0 else 200)) + slideInVertically(
                animationSpec = tween(if (reducedMotion) 0 else 220, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 2 }
            ),
            exit = fadeOut(tween(if (reducedMotion) 0 else 160)) + slideOutVertically(
                animationSpec = tween(if (reducedMotion) 0 else 180, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 2 }
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.24f to Color.Black.copy(alpha = 0.68f),
                            0.52f to Color.Black.copy(alpha = 0.92f),
                            1.00f to Color.Black
                        )
                    )
                    .padding(top = 28.dp)
                    .navigationBarsPadding()
            ) {
                LyricsSelectionActionBar(
                    selectedCount = state.selectedLyricIndices.size,
                    limitHitNonce = state.lyricsSelectionLimitHitNonce,
                    onCancel = onCancelLyricsSelectionMode,
                    onContinue = onConfirmLyricsSelection
                )
            }
        }
    }
}

@Composable
private fun NowPlayingLiveLyricsPreviewRow(
    lyricsPreviewText: String,
    palette: NowPlayingPalette,
    interactive: Boolean,
    onOpenLyrics: () -> Unit,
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
    Row(
        modifier = modifier
            .fillMaxWidth()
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
                    (slideInVertically(
                        animationSpec = tween(durationMillis = 250, delayMillis = 55, easing = FastOutSlowInEasing),
                        initialOffsetY = { (it * 0.65f).roundToInt() }
                    ) + fadeIn(tween(durationMillis = 190, delayMillis = 70, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            slideOutVertically(
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                targetOffsetY = { -(it * 0.65f).roundToInt() }
                            ) + fadeOut(tween(durationMillis = 120, easing = FastOutSlowInEasing))
                        )
                        .using(androidx.compose.animation.SizeTransform(clip = true))
                }
            },
            label = "unified_lyrics_preview_slide",
            modifier = Modifier.weight(1f)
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
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
            contentDescription = "Open lyrics",
            tint = if (palette.isDarkBackdrop) Color(0x80FFFFFF) else palette.onBackdropVariant,
            modifier = Modifier.size(18.dp)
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
    onUserInteraction: () -> Unit,
    onPlayCenterInWindow: (Offset) -> Unit,
    onSliderDragChange: (Float) -> Unit,
    onSliderDragFinished: () -> Unit,
    onSeekDirect: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onStepAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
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
    val latestOnUserInteraction by rememberUpdatedState(onUserInteraction)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onMeasuredHeight(it.height.toFloat()) }
            .then(
                if (interactive) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            latestOnUserInteraction()
                        }
                    }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                translationY = chromeHideProgress * (measuredHeightPx + 64f)
                alpha = chromeAlpha
            }
    ) {
        // Shared Persistent PillSeekBar + Timestamps (locked vertical offset across Now Playing, Lyrics, Queue)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = secondaryAlpha }
                .padding(horizontal = 24.dp)
        ) {
            val loopStartMs = playerState.loopStartMs
            val loopEndMs = playerState.loopEndMs
            AnimatedVisibility(
                visible = loopStartMs != null,
                enter = fadeIn(tween(if (reducedMotion) 0 else 180)) + expandVertically(
                    animationSpec = tween(if (reducedMotion) 0 else 180)
                ),
                exit = fadeOut(tween(if (reducedMotion) 0 else 140)) + shrinkVertically(
                    animationSpec = tween(if (reducedMotion) 0 else 140)
                )
            ) {
                val safeA = loopStartMs ?: 0L
                val isFullLoop = loopEndMs != null
                val liquidGlass = LocalLiquidGlassEnabled.current
                val pillShape = RoundedCornerShape(50)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val abBackdrop = LocalNowPlayingLiquidGlassBackdrop.current
                    val abArtBackdrop = LocalNowPlayingArtworkBackdrop.current
                    val abTouchState = rememberLiquidGlassTouchState()
                    val abScale by animateFloatAsState(
                        targetValue = if (!reducedMotion && abTouchState.isPressed && interactive) 0.94f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "ab_loop_scale"
                    )
                    val abInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .height(28.dp)
                            .graphicsLayer {
                                scaleX = abScale
                                scaleY = abScale
                            }
                            .liquidGlassTouchObserver(abTouchState, enabled = interactive && liquidGlass)
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = pillShape,
                                        fillColor = LiquidGlassStyle.playerGlassControlFill(
                                            isDarkBackdrop = palette.isDarkBackdrop,
                                            selected = isFullLoop
                                        ),
                                        isDark = palette.isDarkBackdrop,
                                        borderWidth = 0.85.dp,
                                        strength = if (isFullLoop) 1.12f else 0.96f,
                                        backdrop = abArtBackdrop ?: abBackdrop,
                                        underlayBackdrop = if (abArtBackdrop != null) abBackdrop else null,
                                        tier = LiquidGlassTier.CLEAR_FLOATING,
                                        cornerRadius = 14.dp,
                                        tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop, selected = isFullLoop)
                                    )
                                } else {
                                    Modifier
                                        .clip(pillShape)
                                        .background(palette.chipSelectedContainer, pillShape)
                                        .border(BorderStroke(1.dp, palette.divider), pillShape)
                                }
                            )
                            .clickable(
                                enabled = interactive,
                                interactionSource = abInteraction,
                                indication = null,
                                onClick = {
                                    if (isFullLoop) onClearAbLoop() else onStepAbLoop()
                                }
                            )
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.AbLoop,
                            contentDescription = strings.abLoopTitle,
                            tint = palette.onBackdrop,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isFullLoop) {
                                "A ${formatMillis(safeA)} – B ${formatMillis(loopEndMs!!)}"
                            } else {
                                "A ${formatMillis(safeA)} • ${strings.abLoopSetB}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onBackdrop,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = MaterialSymbolsRounded.Close,
                            contentDescription = strings.abLoopClear,
                            tint = palette.onBackdrop.copy(alpha = 0.80f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable(enabled = interactive, onClick = onClearAbLoop)
                        )
                    }
                }
            }

            PillSeekBar(
                positionMs = displayPositionMs,
                durationMs = durationMs,
                palette = palette,
                onDragPositionMs = onSliderDragChange,
                onDragFinished = onSliderDragFinished,
                onTapSeekMs = onSeekDirect,
                enabled = interactive,
                loopStartMs = loopStartMs,
                loopEndMs = loopEndMs
            )
            val timestampColor = if (palette.isDarkBackdrop) Color(0x80FFFFFF) else palette.onBackdropVariant
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMillis(displayPositionMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Normal,
                        shadow = subtleTextShadow
                    ),
                    color = timestampColor
                )
                Text(
                    text = formatMillis(durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Normal,
                        shadow = subtleTextShadow
                    ),
                    color = timestampColor
                )
            }
        }

        Spacer(modifier = Modifier.height(scrubberToTransportGapDp))

        // Permanent 5-button Transport Row: Shuffle | Prev | Play/Pause (dead center) | Next | Repeat
        val isPodcastEpisode = track.isPodcastEpisode
        val skipIconSize = if (isPodcastEpisode) SHARED_PODCAST_SKIP_ICON_SIZE else SHARED_SKIP_ICON_SIZE
        val isRepeatActive = playerState.repeatMode != Player.REPEAT_MODE_OFF
        val repeatIcon = if (playerState.repeatMode == Player.REPEAT_MODE_ONE) {
            MaterialSymbolsRounded.RepeatOne
        } else {
            MaterialSymbolsRounded.Repeat
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SHARED_PLAY_BOX_SIZE)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Outer-left: Shuffle toggle
            TransportSideToggleButton(
                icon = MaterialSymbolsRounded.Shuffle,
                contentDescription = strings.actionShuffle,
                isActive = playerState.shuffleEnabled,
                palette = palette,
                alpha = secondaryAlpha,
                interactive = interactive,
                onClick = onToggleShuffle
            )

            Spacer(modifier = Modifier.weight(1f))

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

            Spacer(modifier = Modifier.width(12.dp))

            val playInteractionSource = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SHARED_PLAY_BOX_SIZE)
                    .onGloballyPositioned { coords ->
                        // Unclipped positionInWindow + half-size guarantees exact baseline even while container clips
                        val topLeft = coords.positionInWindow()
                        val unclippedCenter = Offset(
                            x = topLeft.x + coords.size.width * 0.5f,
                            y = topLeft.y + coords.size.height * 0.5f
                        )
                        onPlayCenterInWindow(unclippedCenter)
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

            Spacer(modifier = Modifier.width(12.dp))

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

            Spacer(modifier = Modifier.weight(1f))

            // Outer-right: Repeat toggle
            TransportSideToggleButton(
                icon = repeatIcon,
                contentDescription = "Repeat",
                isActive = isRepeatActive,
                palette = palette,
                alpha = secondaryAlpha,
                interactive = interactive,
                onClick = onCycleRepeatMode
            )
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
                onToggleQueue = onToggleQueue,
                enabled = interactive
            )
        }
    }
}

@Composable
private fun TransportSideToggleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    palette: NowPlayingPalette,
    alpha: Float,
    interactive: Boolean,
    onClick: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val activeTint = if (palette.isDarkBackdrop) Color.White else cs.primary
    val inactiveTint = if (palette.isDarkBackdrop) Color(0x80FFFFFF) else palette.onBackdropVariant
    val iconTint by animateColorAsState(
        targetValue = if (isActive) activeTint else inactiveTint,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
        label = "transport_side_toggle_tint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SHARED_SIDE_TOGGLE_BOX_SIZE)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .clickable(
                enabled = interactive,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .pressScale(interactionSource = interactionSource, pressedScale = 0.88f, enabled = interactive)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(SHARED_SIDE_TOGGLE_ICON_SIZE)
        )
    }
}

/**
 * Single unified resting Mini-Player (`progress == 0f`) AND continuous morphing overlay (`0f..0.998f`):
 * - Eliminates the `progress == 0f` composable swap completely so the resting Mini-Player IS the
 *   `p == 0f` state of the morph — guaranteeing zero 1-frame resize, zero font-scale snap, and
 *   zero Play/Pause shrink or position jump on touch-down or initial upward drag.
 * - Uses unbounded custom layout measurement for both Title/Artist and the `60.dp` Play/Pause icon
 *   so the `51.dp` collapsed pill height NEVER squashes or clamps child constraints.
 * - Independently GPU-scales Title (`13.sp -> 21.sp`) and Artist (`11.sp -> 16.sp`) with
 *   `PlatformTextStyle(includeFontPadding = false)` and exact top-left `TransformOrigin(0f, 0f)`
 *   so vertical centering and pixel-for-pixel handoff at both `0f` and `1f` are exact.
 */
@Composable
private fun UnifiedMiniAndMorphControlsLayer(
    track: Track,
    prevTrack: Track?,
    nextTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    effectiveProgress: Float,
    compactSubTabProgress: Float,
    edgeToEdgeArtwork: Boolean,
    isBottomChromeHidden: Boolean,
    interactive: Boolean,
    miniTextSwipePx: Float,
    miniTextPageWidthPx: Float,
    reducedMotion: Boolean,
    geometry: SharedArtworkGeometry,
    collapsedHorizontalPaddingPx: Float,
    travelPx: Float,
    containerLeftPx: Float,
    containerTopPx: Float,
    containerHeightPx: Float,
    expandedControlsTopPx: Float,
    miniPlayScreenXPx: Float,
    miniPlayScreenYPx: Float,
    expandedPlayCenterXPx: Float,
    expandedPlayCenterYPx: Float,
    collapsedTitleColor: Color,
    collapsedArtistColor: Color,
    expandedTitleColor: Color,
    expandedArtistColor: Color,
    onPageWidthChanged: (Float) -> Unit,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit
) {
    val density = LocalDensity.current
    val p = effectiveProgress.coerceIn(0f, 1f)
    val subTab = compactSubTabProgress.coerceIn(0f, 1f)
    val artDockP = FastOutSlowInEasing.transform((subTab / 0.85f).coerceIn(0f, 1f))
    val isCompactSubTab = subTab > 0.5f
    val titleColor = lerp(collapsedTitleColor, expandedTitleColor, p)
    val artistColor = lerp(collapsedArtistColor, expandedArtistColor, p)

    // Exact 1:1 square album art vertical bounds (identical to SharedMorphingArtworkLayer -> ALWAYS square!)
    val collapsedArtSizePx = with(density) { 34.dp.toPx() }
    val collapsedArtYPx = ((geometry.miniPlayerHeightPx - collapsedArtSizePx) / 2f).coerceAtLeast(0f)

    val compactHeaderArtSizePx = with(density) { 44.dp.toPx() }
    val compactHeaderArtYPx = geometry.statusBarInsetTopPx + with(density) { 10.dp.toPx() }

    val heroSquareSizePx = if (edgeToEdgeArtwork) geometry.screenWidthPx else geometry.classicArtSizePx
    val heroArtYPx = if (edgeToEdgeArtwork) 0f else geometry.classicArtTopPx

    val expandedArtSizePx = lerpFloat(heroSquareSizePx, compactHeaderArtSizePx, artDockP)
    val expandedArtYPx = lerpFloat(heroArtYPx, compactHeaderArtYPx, artDockP)

    val artSizePx = lerpFloat(collapsedArtSizePx, expandedArtSizePx, p)
    val artTopPx = lerpFloat(collapsedArtYPx, expandedArtYPx, p)
    val artBottomPx = artTopPx + artSizePx

    // Independent exact GPU scales for Title (13.sp -> 21.sp / 16.sp) & Artist (11.sp -> 16.sp / 12.sp)
    val fullTitleSp = if (isCompactSubTab) 16f else 21f
    val fullTitleLineSp = if (isCompactSubTab) 22f else 28f
    val fullArtistSp = if (isCompactSubTab) 12f else 16f
    val fullArtistLineSp = if (isCompactSubTab) 16f else 22f
    val miniTitleSp = 13f
    val miniArtistSp = 11f
    val titleScale = lerpFloat(miniTitleSp / fullTitleSp, 1f, p)
    val artistScale = lerpFloat(miniArtistSp / fullArtistSp, 1f, p)
    val fullGapPx = with(density) { (if (isCompactSubTab) 0.dp else 2.dp).toPx() }
    val visualGapPx = lerpFloat(0f, fullGapPx, p)

    val startTitleScreenXPx = collapsedHorizontalPaddingPx + with(density) { 56.dp.toPx() }
    val startCenterScreenYPx = travelPx + geometry.miniPlayerHeightPx * 0.5f

    val miniVisualTextWidthPx = (
        geometry.screenWidthPx -
            2f * collapsedHorizontalPaddingPx -
            with(density) { 108.dp.toPx() }
        ).coerceAtLeast(with(density) { 100.dp.toPx() })

    SideEffect {
        if (miniVisualTextWidthPx > 0f && abs(miniVisualTextWidthPx - miniTextPageWidthPx) > 1f) {
            onPageWidthChanged(miniVisualTextWidthPx)
        }
    }

    val playerEndTitleScreenXPx = with(density) { 24.dp.toPx() }
    val playerEndTextWidthPx = (geometry.screenWidthPx - with(density) { 154.dp.toPx() })
        .coerceAtLeast(with(density) { 120.dp.toPx() })

    val compactEndTitleScreenXPx = with(density) { 72.dp.toPx() }
    val compactEndCenterScreenYPx = geometry.statusBarInsetTopPx + with(density) { 10.dp.toPx() + 22.dp.toPx() }
    val compactEndTextWidthPx = (geometry.screenWidthPx - with(density) { 122.dp.toPx() })
        .coerceAtLeast(with(density) { 120.dp.toPx() })

    val endTitleScreenXPx = lerpFloat(playerEndTitleScreenXPx, compactEndTitleScreenXPx, subTab)
    val endVisualTextWidthPx = lerpFloat(playerEndTextWidthPx, compactEndTextWidthPx, subTab)
    val targetVisualWidthPx = lerpFloat(miniVisualTextWidthPx, endVisualTextWidthPx, p)
    val titleLayoutWidthPx = (targetVisualWidthPx / titleScale.coerceAtLeast(0.1f)).roundToInt().coerceAtLeast(1)
    val artistLayoutWidthPx = (targetVisualWidthPx / artistScale.coerceAtLeast(0.1f)).roundToInt().coerceAtLeast(1)

    // Pure continuous horizontal interpolation in screen space (ZERO sideways snap!)
    val curTitleXPx = (lerpFloat(startTitleScreenXPx, endTitleScreenXPx, smoothstep(p)) - containerLeftPx)
        .coerceAtLeast(with(density) { 12.dp.toPx() })

    // Pure straight-line screen-space interpolation for Play/Pause (ZERO horizontal or vertical jumps!)
    val playBoxPx = with(density) { SHARED_PLAY_ICON_SIZE.toPx() }
    val playHitBoxPx = with(density) { 40.dp.toPx() }
    val playScale = lerpFloat(22f / SHARED_PLAY_ICON_SIZE.value, 1f, p)
    val curPlayScreenXPx = lerpFloat(miniPlayScreenXPx, expandedPlayCenterXPx, p)
    val curPlayScreenYPx = lerpFloat(miniPlayScreenYPx, expandedPlayCenterYPx, p)
    val curPlayLocalXPx = curPlayScreenXPx - containerLeftPx
    val curPlayLocalYPx = curPlayScreenYPx - containerTopPx

    val playAlpha = if (isBottomChromeHidden) {
        (1f - ((p - 0.55f) / 0.35f).coerceIn(0f, 1f))
    } else {
        1f
    }

    val titleStyle = MaterialTheme.typography.headlineSmall.copy(
        fontSize = fullTitleSp.sp,
        lineHeight = fullTitleLineSp.sp,
        fontWeight = if (isCompactSubTab) FontWeight.Medium else FontWeight.Bold,
        letterSpacing = 0.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val artistStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = fullArtistSp.sp,
        lineHeight = fullArtistLineSp.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.35.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )

    val textMeasurer = rememberTextMeasurer()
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

    val activeSwipePx = if (p <= 0.02f) miniTextSwipePx else 0f
    val pageW = miniTextPageWidthPx.coerceAtLeast(160f)
    val miniMarqueeActive = p <= 0.001f && interactive && !reducedMotion && abs(activeSwipePx) < 1f
    val swipeFadeAlpha = if (abs(activeSwipePx) > 0.5f) {
        (1f - (abs(activeSwipePx) / pageW) * 0.45f).coerceIn(0.55f, 1f)
    } else {
        1f
    }

    fun scaledRightEdgeFade(textWidthPx: Float, scale: Float): Modifier = Modifier
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            if (textWidthPx > size.width + 2f && size.width > 0f) {
                val trailFadePx = (18.dp.toPx() / scale.coerceAtLeast(0.1f)).coerceAtMost(size.width * 0.22f)
                val trailFrac = (trailFadePx / size.width).coerceIn(0.03f, 0.22f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Black,
                        (1f - trailFrac) to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }

    val miniTapSource = remember { MutableInteractionSource() }
    val miniPlaySource = remember { MutableInteractionSource() }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full resting Mini-Player tap-to-expand target (active only while collapsed; zero press visual shift)
        if (interactive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MINI_PLAYER_HEIGHT)
                    .clickable(
                        interactionSource = miniTapSource,
                        indication = null,
                        onClick = onExpand
                    )
            )
        }

        // 2. Clipped horizontal viewport matching the exact live visual text slot [curTitleXPx .. +targetVisualWidthPx]
        Box(
            modifier = Modifier
                .offset { IntOffset(curTitleXPx.roundToInt(), 0) }
                .size(
                    width = with(density) { targetVisualWidthPx.toDp() },
                    height = with(density) { containerHeightPx.toDp() }
                )
                .clipToBounds()
        ) {
            // Optional Prev track horizontal-swipe peek at rest
            if (p <= 0.02f && activeSwipePx > 1f && prevTrack != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MINI_PLAYER_HEIGHT)
                        .graphicsLayer {
                            translationX = activeSwipePx - pageW
                            alpha = (activeSwipePx / pageW).coerceIn(0.35f, 1f)
                        },
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = prevTrack.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = collapsedTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = prevTrack.cleanArtist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = collapsedArtistColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Current Track Title & Artist measured UNBOUNDED vertically and placed with exact GPU scaling
            Layout(
                content = {
                    // Child 0: Title (unscaled fullTitleSp, GPU-scaled around top-left (0, 0))
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = titleScale
                                scaleY = titleScale
                                translationX = activeSwipePx
                                alpha = swipeFadeAlpha
                            }
                    ) {
                        Text(
                            text = track.title,
                            style = titleStyle,
                            color = titleColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(scaledRightEdgeFade(measuredTitleWidthPx, titleScale))
                                .then(
                                    if (miniMarqueeActive) {
                                        Modifier.basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1500,
                                            repeatDelayMillis = 2000,
                                            spacing = MarqueeSpacing((36f / titleScale).dp),
                                            velocity = (36f / titleScale).dp
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }

                    // Child 1: Artist (+ ExplicitBadge smoothly revealed ONLY near full expansion, never on Mini-Player)
                    val morphExplicitAlpha = ((p - 0.68f) / 0.32f).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = artistScale
                                scaleY = artistScale
                                translationX = activeSwipePx
                                alpha = swipeFadeAlpha
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (track.isExplicit && morphExplicitAlpha > 0.01f) {
                            val badgeSlotDp = (if (isCompactSubTab) 18.dp else 21.dp) * morphExplicitAlpha
                            Box(
                                modifier = Modifier
                                    .width(badgeSlotDp)
                                    .graphicsLayer { alpha = morphExplicitAlpha },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                ExplicitBadge(
                                    size = if (isCompactSubTab) 13.dp else 15.dp,
                                    containerColor = artistColor.copy(alpha = 0.85f),
                                    contentColor = Color(0xFF101014)
                                )
                            }
                        }
                        Text(
                            text = track.cleanArtist,
                            style = artistStyle,
                            color = artistColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .weight(1f)
                                .then(scaledRightEdgeFade(measuredArtistWidthPx, artistScale))
                                .then(
                                    if (miniMarqueeActive) {
                                        Modifier.basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1500,
                                            repeatDelayMillis = 2000,
                                            spacing = MarqueeSpacing((36f / artistScale).dp),
                                            velocity = (36f / artistScale).dp
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                }
            ) { measurables, constraints ->
                val titlePlaceable = measurables[0].measure(
                    Constraints(
                        minWidth = titleLayoutWidthPx,
                        maxWidth = titleLayoutWidthPx,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity
                    )
                )
                val artistPlaceable = measurables[1].measure(
                    Constraints(
                        minWidth = artistLayoutWidthPx,
                        maxWidth = artistLayoutWidthPx,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity
                    )
                )

                val visualTitleH = titlePlaceable.height * titleScale
                val visualArtistH = artistPlaceable.height * artistScale
                val totalVisualH = visualTitleH + visualGapPx + visualArtistH
                val curScaledHalfHeightPx = totalVisualH * 0.5f

                val playerEndCenterScreenYPx = expandedControlsTopPx + curScaledHalfHeightPx
                val endCenterScreenYPx = lerpFloat(playerEndCenterScreenYPx, compactEndCenterScreenYPx, subTab)

                val curCenterYPx = if (isCompactSubTab) {
                    (lerpFloat(startCenterScreenYPx, endCenterScreenYPx, p) - containerTopPx)
                        .coerceIn(
                            curScaledHalfHeightPx + 4f,
                            (containerHeightPx - curScaledHalfHeightPx - 4f).coerceAtLeast(curScaledHalfHeightPx + 4f)
                        )
                } else {
                    val baseLocalY = lerpFloat(startCenterScreenYPx, endCenterScreenYPx, p) - containerTopPx
                    val belowArtLocalY = artBottomPx + with(density) { 10.dp.toPx() } + curScaledHalfHeightPx
                    val clearWeight = smoothstep((p / 0.28f).coerceIn(0f, 1f)) *
                        (1f - smoothstep(((p - 0.78f) / 0.22f).coerceIn(0f, 1f)))
                    val smoothLocalY = lerpFloat(baseLocalY, max(baseLocalY, belowArtLocalY), clearWeight)
                    val maxSafeCenterY = (containerHeightPx - curScaledHalfHeightPx - with(density) { 6.dp.toPx() })
                        .coerceAtLeast(geometry.miniPlayerHeightPx * 0.5f)
                    smoothLocalY.coerceAtMost(maxSafeCenterY)
                }

                val titleTopY = curCenterYPx - curScaledHalfHeightPx
                val artistTopY = titleTopY + visualTitleH + visualGapPx

                layout(constraints.maxWidth, constraints.maxHeight) {
                    titlePlaceable.placeRelative(x = 0, y = titleTopY.roundToInt())
                    artistPlaceable.placeRelative(x = 0, y = artistTopY.roundToInt())
                }
            }

            // Optional Next track horizontal-swipe peek at rest
            if (p <= 0.02f && activeSwipePx < -1f && nextTrack != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MINI_PLAYER_HEIGHT)
                        .graphicsLayer {
                            translationX = activeSwipePx + pageW
                            alpha = (-activeSwipePx / pageW).coerceIn(0.35f, 1f)
                        },
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = nextTrack.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = collapsedTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nextTrack.cleanArtist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = collapsedArtistColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 3. Single Unified Play/Pause Icon (measured UNBOUNDED at exact 60.dp so 51.dp pill NEVER clamps/shrinks it!)
        if (playAlpha > 0.01f) {
            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                                alpha = playAlpha
                                transformOrigin = TransformOrigin.Center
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
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    val dur = if (reducedMotion || p > 0.02f) 0 else TrebleMotion.DURATION_SHORT_3
                                    (fadeIn(tween(dur)) + scaleIn(initialScale = 0.82f, animationSpec = tween(dur)))
                                        .togetherWith(
                                            fadeOut(tween(dur)) + scaleOut(targetScale = 0.82f, animationSpec = tween(dur))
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
                                    tint = titleColor,
                                    modifier = Modifier.size(SHARED_PLAY_ICON_SIZE)
                                )
                            }
                        }
                    }
                }
            ) { measurables, constraints ->
                val side = playBoxPx.roundToInt().coerceAtLeast(1)
                val placeable = measurables[0].measure(Constraints.fixed(side, side))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative(
                        x = (curPlayLocalXPx - side * 0.5f).roundToInt(),
                        y = (curPlayLocalYPx - side * 0.5f).roundToInt()
                    )
                }
            }

            // Dedicated 40.dp Play/Pause tap hitbox active only while collapsed (native bounds, zero pressScale shrink)
            if (interactive) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (curPlayLocalXPx - playHitBoxPx * 0.5f).roundToInt(),
                                y = (curPlayLocalYPx - playHitBoxPx * 0.5f).roundToInt()
                            )
                        }
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = miniPlaySource,
                            indication = null,
                            role = Role.Button,
                            onClick = onTogglePlayPause
                        )
                )
            }
        }
    }
}

@Composable
private fun TallEditorialAnimatedCoverLayer(
    trackVideoId: String,
    animatedCover: AnimatedCoverResult,
    isPlaying: Boolean,
    useSolidBlackBackdrop: Boolean,
    screenWidthPx: Float,
    screenHeightPx: Float,
    controlsTopPx: Float,
    currentSwipePx: Float,
    fallbackAmbientColor: Color,
    visualAlpha: Float,
    onReadyChanged: (Boolean) -> Unit
) {
    val density = LocalDensity.current
    // Render tall editorial motion art at its natural 3:4 portrait aspect ratio (width * 4/3),
    // extending past the title/artist row into the lyrics preview zone with zero top/bottom crop.
    val tallVideoHeightPx = max(
        screenWidthPx * (4f / 3f),
        controlsTopPx + with(density) { 100.dp.toPx() }
    ).coerceAtMost(screenHeightPx * 0.72f)
    val tallVideoHeightDp = with(density) { tallVideoHeightPx.toDp() }

    val titleStartInVideoFrac = (controlsTopPx / tallVideoHeightPx).coerceIn(0.60f, 0.84f)
    val videoFadeStartFrac = (titleStartInVideoFrac - 0.14f).coerceIn(0.46f, 0.72f)
    val videoMidFadeFrac = lerpFloat(titleStartInVideoFrac, 1f, 0.45f)
    val videoLowFadeFrac = lerpFloat(titleStartInVideoFrac, 1f, 0.78f)

    val titleStartInScreenFrac = (controlsTopPx / screenHeightPx.coerceAtLeast(1f)).coerceIn(0.38f, 0.62f)
    val editorialTintColor = remember(animatedCover.backgroundHex, fallbackAmbientColor, useSolidBlackBackdrop) {
        if (useSolidBlackBackdrop) {
            Color.Black
        } else {
            resolveEditorialBackdropColor(animatedCover.backgroundHex, fallbackAmbientColor)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Crisp 3:4 tall looping motion video with smooth feathered bottom dissolve behind Title/Artist
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(tallVideoHeightDp)
                .align(Alignment.TopStart)
                .graphicsLayer {
                    translationX = currentSwipePx
                    alpha = visualAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                            videoFadeStartFrac to Color.Black,
                            titleStartInVideoFrac to Color.Black.copy(alpha = 0.82f),
                            videoMidFadeFrac to Color.Black.copy(alpha = 0.46f),
                            videoLowFadeFrac to Color.Black.copy(alpha = 0.14f),
                            1.00f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            AnimatedCoverVideo(
                hlsUrl = animatedCover.url,
                isPlaying = isPlaying,
                trackKey = trackVideoId,
                internalFadeEnabled = false,
                onReadyChanged = onReadyChanged,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Seamless color-matched atmospheric veil melting the tall video's lower reflection
        //    into the deep blurred lower canvas behind Lyrics Preview, Scrubber, and Transport.
        if (visualAlpha > 0.005f) {
            val veilStartFrac = (titleStartInScreenFrac - 0.09f).coerceIn(0.28f, 0.54f)
            val veilBridgeFrac = (titleStartInScreenFrac + 0.11f).coerceIn(veilStartFrac + 0.10f, 0.78f)
            val veilDeepFrac = (titleStartInScreenFrac + 0.24f).coerceIn(veilBridgeFrac + 0.08f, 0.90f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = visualAlpha }
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            veilStartFrac to Color.Transparent,
                            titleStartInScreenFrac to editorialTintColor.copy(alpha = 0.22f),
                            veilBridgeFrac to editorialTintColor.copy(alpha = 0.62f),
                            veilDeepFrac to editorialTintColor.copy(alpha = 0.80f),
                            1.00f to editorialTintColor.copy(alpha = 0.88f)
                        )
                    )
            )
        }
    }
}

private fun resolveEditorialBackdropColor(hex: String?, fallback: Color): Color {
    val parsed = hex?.takeIf { it.length == 6 }?.let { raw ->
        runCatching { Color(android.graphics.Color.parseColor("#$raw")) }.getOrNull()
    }
    val base = parsed ?: fallback
    val lum = (0.2126f * base.red + 0.7152f * base.green + 0.0722f * base.blue).coerceIn(0f, 1f)
    return if (lum > 0.24f) {
        val darkenFactor = ((lum - 0.24f) / 0.76f * 0.72f + 0.28f).coerceIn(0.28f, 0.86f)
        androidx.compose.ui.graphics.lerp(base, Color(0xFF0E1016), darkenFactor)
    } else {
        base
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
    useTallStaticCover: Boolean,
    useSolidBlackBackdrop: Boolean,
    fallbackAmbientColor: Color,
    animatedCoverArtEnabled: Boolean,
    squareAnimatedCoverUrl: String?,
    currentCoverAlpha: Float,
    isPlaying: Boolean
) {
    val density = LocalDensity.current
    val collapsedArtSizePx = with(density) { 34.dp.toPx() }
    val collapsedArtXPx = with(density) { 12.dp.toPx() }
    val collapsedArtYPx = ((geometry.miniPlayerHeightPx - collapsedArtSizePx) / 2f).coerceAtLeast(0f)

    val compactHeaderArtSizePx = with(density) { 44.dp.toPx() }
    val compactHeaderArtXPx = with(density) { 16.dp.toPx() }
    val compactHeaderArtYPx = geometry.statusBarInsetTopPx + with(density) { 10.dp.toPx() }

    // Expanded hero dimensions:
    // - When 4:3 static cover art is active (under Full-screen album art), morph directly between
    //   full-bleed 4:3 portrait bounds and the 1:1 mini-player / compact header thumbnail with ZERO fade!
    // - Otherwise stay strictly 1:1 square at every progress value (0f..1f).
    val heroArtWidthPx = if (edgeToEdgeArtwork) geometry.screenWidthPx else geometry.classicArtSizePx
    val heroArtHeightPx = if (useTallStaticCover) geometry.tallHeroHeightPx else heroArtWidthPx
    val heroArtXPx = if (edgeToEdgeArtwork) 0f else ((geometry.screenWidthPx - geometry.classicArtSizePx) / 2f)
    val heroArtYPx = if (edgeToEdgeArtwork) 0f else geometry.classicArtTopPx
    val heroArtCornerDp = if (edgeToEdgeArtwork) 0.dp else 18.dp

    // Direct 1:1 spring docking into top-left 44dp square slot matching Mini-Player <-> Now Playing
    val artDockP = compactSubTabProgress.coerceIn(0f, 1f)
    val expandedArtWidthPx = lerpFloat(heroArtWidthPx, compactHeaderArtSizePx, artDockP)
    val expandedArtHeightPx = lerpFloat(heroArtHeightPx, compactHeaderArtSizePx, artDockP)
    val expandedArtXPx = lerpFloat(heroArtXPx, compactHeaderArtXPx, artDockP)
    val expandedArtYPx = lerpFloat(heroArtYPx, compactHeaderArtYPx, artDockP)
    val expandedArtCornerDp = lerp(heroArtCornerDp, 10.dp, artDockP)

    val artCornerDp = lerp(8.dp, expandedArtCornerDp, effectiveProgress)
    val artShape = RoundedCornerShape(artCornerDp)

    // Continuous smooth bottom alpha dissolve across 0f..1f
    val dissolveStrength = if (edgeToEdgeArtwork && artDockP < 0.25f) {
        FastOutSlowInEasing.transform(effectiveProgress.coerceIn(0f, 1f)) *
            (1f - artDockP / 0.25f).coerceIn(0f, 1f)
    } else {
        0f
    }

    val titleStartInTallFrac = (geometry.controlsTopPx / geometry.tallHeroHeightPx.coerceAtLeast(1f))
        .coerceIn(0.60f, 0.84f)
    val tallFadeStartFrac = (titleStartInTallFrac - 0.14f).coerceIn(0.46f, 0.72f)
    val tallMidFadeFrac = lerpFloat(titleStartInTallFrac, 1f, 0.45f)
    val tallLowFadeFrac = lerpFloat(titleStartInTallFrac, 1f, 0.78f)

    val edgeDissolveModifier = if (dissolveStrength > 0.01f) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val minAlpha = 1f - dissolveStrength
                if (useTallStaticCover) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                            tallFadeStartFrac to Color.Black,
                            titleStartInTallFrac to Color.Black.copy(alpha = lerpFloat(1f, 0.82f, dissolveStrength)),
                            tallMidFadeFrac to Color.Black.copy(alpha = lerpFloat(1f, 0.46f, dissolveStrength)),
                            tallLowFadeFrac to Color.Black.copy(alpha = lerpFloat(1f, 0.14f, dissolveStrength)),
                            1.00f to Color.Black.copy(alpha = minAlpha)
                        ),
                        blendMode = BlendMode.DstIn
                    )
                } else {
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
            }
    } else {
        Modifier
    }

    // Optional Prev/Next peek artworks rendered ONLY during active expanded horizontal swipe
    if (currentSwipePx > 1f && prevTrack != null) {
        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val w = expandedArtWidthPx.roundToInt().coerceAtLeast(1)
                    val h = expandedArtHeightPx.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(constraints.maxWidth.coerceAtLeast(1), constraints.maxHeight.coerceAtLeast(1)) {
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
                .layout { measurable, constraints ->
                    val w = expandedArtWidthPx.roundToInt().coerceAtLeast(1)
                    val h = expandedArtHeightPx.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(constraints.maxWidth.coerceAtLeast(1), constraints.maxHeight.coerceAtLeast(1)) {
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

    // THE SINGLE SHARED ALBUM ARTWORK COMPOSABLE (morphs directly from 1:1 or 4:3 down into mini-player!)
    val classicShadowElevation = if (!edgeToEdgeArtwork && artDockP < 0.25f) {
        lerp(0.dp, 14.dp, effectiveProgress) * (1f - artDockP * 4f).coerceIn(0f, 1f)
    } else {
        0.dp
    }
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val p = effectiveProgress
                val w = lerpFloat(collapsedArtSizePx, expandedArtWidthPx, p).roundToInt().coerceAtLeast(1)
                val h = lerpFloat(collapsedArtSizePx, expandedArtHeightPx, p).roundToInt().coerceAtLeast(1)
                val x = lerpFloat(collapsedArtXPx, expandedArtXPx, p).coerceAtLeast(0f).roundToInt()
                val y = lerpFloat(collapsedArtYPx, expandedArtYPx, p).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth.coerceAtLeast(1), constraints.maxHeight.coerceAtLeast(1)) {
                    placeable.placeRelative(x, y)
                }
            }
            .graphicsLayer {
                translationX = currentSwipePx
                alpha = currentCoverAlpha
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

        // Optional muted looping square-only Animated Cover Art (fades cleanly on drag-down so static art remains)
        val subTabSquareFade = FastOutSlowInEasing.transform(
            (1f - compactSubTabProgress / 0.42f).coerceIn(0f, 1f)
        )
        val squareAnimatedVisibilityAlpha = if (
            animatedCoverArtEnabled &&
            squareAnimatedCoverUrl != null
        ) {
            ((effectiveProgress - 0.72f) / 0.28f).coerceIn(0f, 1f) * subTabSquareFade
        } else {
            0f
        }
        if (
            animatedCoverArtEnabled &&
            squareAnimatedCoverUrl != null &&
            effectiveProgress > 0.35f
        ) {
            AnimatedCoverVideo(
                hlsUrl = squareAnimatedCoverUrl,
                isPlaying = isPlaying && compactSubTabProgress < 0.55f,
                trackKey = track.videoId,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = squareAnimatedVisibilityAlpha }
            )
        }
    }

    // Seamless color-matched atmospheric veil below the dissolved 4:3 cover edge (strictly behind Layer 2)
    val tallVeilAlpha = if (useTallStaticCover && currentCoverAlpha > 0.01f) {
        (FastOutSlowInEasing.transform(((effectiveProgress - 0.55f) / 0.45f).coerceIn(0f, 1f)) *
            (1f - artDockP).coerceIn(0f, 1f) *
            currentCoverAlpha).coerceIn(0f, 1f)
    } else {
        0f
    }
    if (tallVeilAlpha > 0.005f) {
        val editorialTintColor = remember(fallbackAmbientColor, useSolidBlackBackdrop) {
            if (useSolidBlackBackdrop) Color.Black else resolveEditorialBackdropColor(null, fallbackAmbientColor)
        }
        val titleStartInScreenFrac = (geometry.controlsTopPx / geometry.screenHeightPx.coerceAtLeast(1f))
            .coerceIn(0.38f, 0.62f)
        val veilStartFrac = (titleStartInScreenFrac - 0.09f).coerceIn(0.28f, 0.54f)
        val veilBridgeFrac = (titleStartInScreenFrac + 0.11f).coerceIn(veilStartFrac + 0.10f, 0.78f)
        val veilDeepFrac = (titleStartInScreenFrac + 0.24f).coerceIn(veilBridgeFrac + 0.08f, 0.90f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = tallVeilAlpha }
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        veilStartFrac to Color.Transparent,
                        titleStartInScreenFrac to editorialTintColor.copy(alpha = 0.22f),
                        veilBridgeFrac to editorialTintColor.copy(alpha = 0.62f),
                        veilDeepFrac to editorialTintColor.copy(alpha = 0.80f),
                        1.00f to editorialTintColor.copy(alpha = 0.88f)
                    )
                )
        )
    }
}

/**
 * Full-player Title, Artist, Heart, and anchored Overflow button.
 * Live lyrics preview is anchored cleanly right above the scrubber in [ExpandedNowPlayingLayer],
 * and Scrubber + 5-button Transport live persistently in [PersistentPlaybackChrome].
 */
@Composable
private fun UnifiedPlayerMetadataHeader(
    track: Track,
    palette: NowPlayingPalette,
    controlsTopPadding: Dp,
    titleAlpha: Float,
    secondaryAlpha: Float,
    actionButtonsTranslationY: Float,
    isAtRestExpanded: Boolean,
    interactive: Boolean,
    onOpenTrackMenu: (Rect?) -> Unit,
    onToggleLike: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onGoToArtistByName: ((String) -> Unit)?,
    onGoToAlbum: (() -> Unit)?
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val menuAnchorHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }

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
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp,
                shadow = subtleTextShadow,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
            val artistStyle = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.35.sp,
                shadow = subtleTextShadow,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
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

            fun rightEdgeOnlyFade(textWidthPx: Float): Modifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (textWidthPx > size.width + 2f && size.width > 0f) {
                        val trailFadePx = 24.dp.toPx().coerceAtMost(size.width * 0.22f)
                        val trailFrac = (trailFadePx / size.width).coerceIn(0.03f, 0.22f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Black,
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
                        .then(rightEdgeOnlyFade(measuredTitleWidthPx))
                        .then(
                            if (isAtRestExpanded && !reducedMotion) {
                                Modifier.basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1500,
                                    repeatDelayMillis = 2000,
                                    spacing = MarqueeSpacing(40.dp),
                                    velocity = 36.dp
                                )
                            } else {
                                Modifier
                            }
                        )
                )

                Spacer(modifier = Modifier.height(2.dp))

                val artistSegments = remember(track.cleanArtist) {
                    Track.parseArtistSegments(track.cleanArtist)
                }
                val distinctArtists = remember(track.cleanArtist) {
                    Track.splitArtistNames(track.cleanArtist)
                }

                // Stationary ExplicitBadge on the left so long artist names scroll cleanly in a loop without moving the badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (track.isExplicit) {
                        ExplicitBadge(
                            size = 15.dp,
                            containerColor = palette.onBackdropVariant.copy(alpha = 0.85f),
                            contentColor = if (palette.isDarkBackdrop) Color(0xFF101014) else MaterialTheme.colorScheme.surface,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }

                    if (distinctArtists.size > 1 && onGoToArtistByName != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .then(rightEdgeOnlyFade(measuredArtistWidthPx))
                                .then(
                                    if (isAtRestExpanded && !reducedMotion) {
                                        Modifier.basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1500,
                                            repeatDelayMillis = 2000,
                                            spacing = MarqueeSpacing(40.dp),
                                            velocity = 36.dp
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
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
                                .weight(1f)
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
                                .then(
                                    if (isAtRestExpanded && !reducedMotion) {
                                        Modifier.basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1500,
                                            repeatDelayMillis = 2000,
                                            spacing = MarqueeSpacing(40.dp),
                                            velocity = 36.dp
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Circular true-optical Liquid Glass Heart button (refracts live 4:3/animated artwork + backdrop!)
            val liquidGlass = LocalLiquidGlassEnabled.current
            val npGlassBackdrop = LocalNowPlayingLiquidGlassBackdrop.current
            val npArtBackdrop = LocalNowPlayingArtworkBackdrop.current
            val likeInteractionSource = remember { MutableInteractionSource() }
            val likeTouchState = rememberLiquidGlassTouchState()
            val likePressScale by animateFloatAsState(
                targetValue = if (!reducedMotion && likeTouchState.isPressed && interactive) 0.88f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "np_like_press_scale"
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer {
                        alpha = secondaryAlpha
                        translationY = actionButtonsTranslationY
                        scaleX = likePressScale
                        scaleY = likePressScale
                    }
                    .liquidGlassTouchObserver(likeTouchState, enabled = interactive && liquidGlass)
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = CircleShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.9.dp,
                                strength = 1.0f,
                                backdrop = npArtBackdrop ?: npGlassBackdrop,
                                underlayBackdrop = if (npArtBackdrop != null) npGlassBackdrop else null,
                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                cornerRadius = 19.dp,
                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop)
                            )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(palette.chipContainer, CircleShape)
                        }
                    )
                    .clickable(
                        enabled = interactive,
                        interactionSource = likeInteractionSource,
                        indication = null,
                        onClick = onToggleLike
                    ),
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

            Spacer(modifier = Modifier.width(8.dp))

            // Circular true-optical Liquid Glass Overflow button (reports exact window anchor bounds so dropdown blooms from it)
            val menuInteractionSource = remember { MutableInteractionSource() }
            val menuTouchState = rememberLiquidGlassTouchState()
            val menuPressScale by animateFloatAsState(
                targetValue = if (!reducedMotion && menuTouchState.isPressed && interactive) 0.90f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "np_menu_press_scale"
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer {
                        alpha = secondaryAlpha
                        translationY = actionButtonsTranslationY
                        scaleX = menuPressScale
                        scaleY = menuPressScale
                    }
                    .onGloballyPositioned { menuAnchorHolder.value = it.boundsInWindow() }
                    .liquidGlassTouchObserver(menuTouchState, enabled = interactive && liquidGlass)
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = CircleShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.9.dp,
                                strength = 1.0f,
                                backdrop = npArtBackdrop ?: npGlassBackdrop,
                                underlayBackdrop = if (npArtBackdrop != null) npGlassBackdrop else null,
                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                cornerRadius = 19.dp,
                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop)
                            )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(palette.chipContainer, CircleShape)
                        }
                    )
                    .clickable(
                        enabled = interactive,
                        interactionSource = menuInteractionSource,
                        indication = null,
                        onClick = { onOpenTrackMenu(menuAnchorHolder.value) }
                    ),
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
}
