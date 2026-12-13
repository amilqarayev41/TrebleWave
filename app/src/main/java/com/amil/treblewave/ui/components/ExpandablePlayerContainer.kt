package com.amil.treblewave.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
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
import com.amil.treblewave.ui.theme.liquidGlassSheen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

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

    // Predictive Back / Android Back: closes open modal or sub-tab first, then smoothly collapses 1f -> 0f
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

    PredictiveBackHandler(enabled = isBackEnabled) { backEvents ->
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
    // Smoothly ramp to 100% opaque within first 30% of expansion so underlying content never bleeds through
    val opaqueProgress = (effectiveProgress / 0.30f).coerceIn(0f, 1f)
    val containerBaseColor = lerp(collapsedBaseColor, expandedOpaqueBase, opaqueProgress)
    val collapsedGlassStrength = if (liquidGlass) (1f - effectiveProgress / 0.28f).coerceIn(0f, 1f) else 0f
    val collapsedBorderAlpha = (1f - effectiveProgress / 0.30f).coerceIn(0f, 1f) * 0.55f
    val collapsedShadowDp = lerp(6.dp, 0.dp, (effectiveProgress / 0.35f).coerceIn(0f, 1f))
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
                clip = false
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
                            blurRadius = if (isDarkTheme) 6.5.dp else 4.5.dp,
                            bezelWidth = 17.dp,
                            refractionAmount = 15.dp,
                            dispersionAmount = 2.6.dp,
                            tintAlpha = if (isDarkTheme) 0.42f else 0.24f,
                            vibrancy = if (isDarkTheme) 1.18f else 1.28f
                        )
                        // Smoothly crossfade to 100% opaque as user expands so underlying content never bleeds through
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
        // --- Layer 1: Expanded Opaque Now Playing Backdrop (crossfades cleanly over opaque base) ---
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

        // --- Layer 2: Full-Screen Now Playing Controls (mounted down to 0.01f for uninterrupted drags) ---
        if (effectiveProgress > 0.01f) {
            ExpandedNowPlayingLayer(
                state = ExpandedNowPlayingState(
                    track = track,
                    playerState = playerState,
                    durationMs = durationMs,
                    effectiveProgress = effectiveProgress,
                    compactSubTabProgress = compactSubTabProgress,
                    expandedControlsInteractive = expandedControlsInteractive,
                    controlsTopPaddingDp = controlsTopPaddingDp,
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
                onOpenTrackMenu = { showTrackOptionsSheet = true },
                onOpenAudioOutput = { showAudioOutputSheet = true },
                onCollapsePlayer = ::collapsePlayer,
                onDragDownDelta = { dy -> anchoredState.dispatchRawDelta(dy) },
                onDragDownRelease = { vy -> scope.launch { anchoredState.settle(vy) } }
            )
        }

        // --- Layer 3: Mini-Player Controls Layer (delayed fade-in below 0.14f so artwork never overlaps title) ---
        val miniAlpha = (1f - effectiveProgress / 0.14f).coerceIn(0f, 1f)
        if (miniAlpha > 0.005f) {
            CollapsedMiniPlayerLayer(
                track = track,
                prevTrack = prevTrack,
                nextTrack = nextTrack,
                isPlaying = playerState.isPlaying,
                isBuffering = playerState.isBuffering,
                miniAlpha = miniAlpha,
                effectiveProgress = effectiveProgress,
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

        // --- Layer 4: SINGLE SHARED MORPHING ALBUM ARTWORK (Zero Duplicate Covers!) ---
        val currentSwipePx = if (effectiveProgress > 0.85f && selectedTab == NowPlayingTab.PLAYER) {
            artworkSwipeAnim.value
        } else {
            0f
        }
        SharedMorphingArtworkLayer(
            track = track,
            prevTrack = prevTrack,
            nextTrack = nextTrack,
            geometry = SharedArtworkGeometry(
                miniPlayerHeightPx = miniPlayerHeightPx,
                statusBarInsetTopPx = statusBarInsetTopPx,
                screenWidthPx = screenWidthPx,
                edgeArtworkHeightPx = edgeArtworkHeightPx,
                classicArtSizePx = classicArtSizePx,
                classicArtTopPx = classicArtTopPx,
                swipePageSpacingPx = swipePageSpacingPx
            ),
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
    val expandedControlsInteractive: Boolean,
    val controlsTopPaddingDp: Dp,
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
            }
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
            }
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
                alpha = (effectiveProgress / 0.65f).coerceIn(0f, 1f)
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
    onOpenTrackMenu: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onCollapsePlayer: () -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: (Float) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    val isDarkTheme = LocalIsDarkTheme.current

    val track = state.track
    val playerState = state.playerState
    val durationMs = state.durationMs
    val selectedTab = state.selectedTab
    val npPalette = state.npPalette
    val expandedControlsInteractive = state.expandedControlsInteractive

    // Collect playback position ONLY while ExpandedNowPlayingLayer is mounted so collapsed
    // Home/Search/Library scrolling experiences ZERO 350ms recompositions.
    val livePositionMs by positionMsFlow.collectAsStateWithLifecycle(initialValue = playerState.positionMs)
    var isDraggingSlider by remember(track.videoId) { mutableStateOf(false) }
    var sliderPositionMs by remember(track.videoId) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(track.videoId) { mutableStateOf<Long?>(null) }

    LaunchedEffect(livePositionMs, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (abs(livePositionMs - target) <= 1500L) {
            pendingSeekTargetMs = null
        } else {
            delay(850L)
            if (pendingSeekTargetMs == target) {
                pendingSeekTargetMs = null
            }
        }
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

    // Gradual smooth fade-out as user drags down (never snaps invisible immediately on drag start)
    val expandedAlpha = FastOutSlowInEasing.transform(
        ((state.effectiveProgress - 0.34f) / 0.66f).coerceIn(0f, 1f)
    )

    // Stage transitions cleanly from compactSubTabProgress (0 = PLAYER, 1 = LYRICS/UP_NEXT/RELATED):
    // - Outgoing PLAYER controls fade out across 0.0 -> 0.36 BEFORE sub-tab content appears
    // - Compact header title, Up Next/Related pill, and sub-tab panel fade in ONLY across 0.46 -> 1.0
    //   after the shrinking artwork has cleared the title and top pills!
    val subTabProgress = state.compactSubTabProgress
    val playerControlsAlpha = (1f - subTabProgress / 0.36f).coerceIn(0f, 1f)
    val subTabAlpha = ((subTabProgress - 0.46f) / 0.54f).coerceIn(0f, 1f)
    var lastSubTab by remember { mutableStateOf(NowPlayingTab.LYRICS) }
    if (selectedTab != NowPlayingTab.PLAYER) {
        lastSubTab = selectedTab
    }
    val showSubTabLayer = selectedTab != NowPlayingTab.PLAYER || subTabProgress > 0.46f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = expandedAlpha }
            .navigationBarsPadding()
    ) {
        // Compact mini header shown ONLY when viewing Lyrics, Up Next, or Related panels
        // Fades in cleanly AFTER shrinking artwork has docked clear of the header title & pills!
        if (showSubTabLayer) {
            Column(modifier = Modifier.statusBarsPadding()) {
                CompactPlayingHeader(
                    track = track,
                    isPlaying = playerState.isPlaying,
                    isBuffering = playerState.isBuffering,
                    palette = npPalette,
                    onClickHeader = {
                        if (expandedControlsInteractive && subTabAlpha > 0.5f) onSelectTab(NowPlayingTab.PLAYER)
                    },
                    onTogglePlayPause = {
                        if (expandedControlsInteractive && subTabAlpha > 0.5f) actions.onTogglePlayPause()
                    },
                    onOpenTrackMenu = {
                        if (expandedControlsInteractive && subTabAlpha > 0.5f) onOpenTrackMenu()
                    },
                    onDragDownDelta = onDragDownDelta,
                    onDragDownRelease = onDragDownRelease,
                    renderOwnArtwork = false,
                    contentAlpha = subTabAlpha
                )
                if (lastSubTab == NowPlayingTab.UP_NEXT || lastSubTab == NowPlayingTab.RELATED) {
                    Box(modifier = Modifier.graphicsLayer { alpha = subTabAlpha }) {
                        QueueRelatedTabSwitcher(
                            selectedTab = if (selectedTab != NowPlayingTab.PLAYER) selectedTab else lastSubTab,
                            palette = npPalette,
                            onSelectTab = {
                                if (expandedControlsInteractive && subTabAlpha > 0.5f) onSelectTab(it)
                            }
                        )
                    }
                }
            }
        }

        // Main Body Area (Staged Player lower controls vs Sub-Tab panels — ZERO collision mid-morph!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // Stage A: Full-screen PLAYER controls (fade out cleanly during 0.0 -> 0.36)
            if (playerControlsAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = playerControlsAlpha }
                ) {
                    UnifiedPlayerControlsContent(
                        track = track,
                        playerState = playerState,
                        displayPositionMs = displayPositionMs,
                        durationMs = durationMs,
                        lyricsPreviewText = lyricsPreviewText,
                        palette = npPalette,
                        controlsTopPadding = state.controlsTopPaddingDp,
                        edgeToEdgeArtwork = config.edgeToEdgeArtwork,
                        interactive = expandedControlsInteractive && selectedTab == NowPlayingTab.PLAYER,
                        onCollapse = onCollapsePlayer,
                        onOpenLyrics = { onSelectTab(NowPlayingTab.LYRICS) },
                        onOpenTrackMenu = onOpenTrackMenu,
                        onSliderDragChange = { newVal ->
                            isDraggingSlider = true
                            sliderPositionMs = newVal
                        },
                        onSliderDragFinished = {
                            val targetMs = sliderPositionMs.toLong().coerceIn(0L, durationMs)
                            pendingSeekTargetMs = targetMs
                            isDraggingSlider = false
                            actions.onSeekTo(targetMs)
                        },
                        onSeekDirect = { targetMs ->
                            val clamped = targetMs.coerceIn(0L, durationMs)
                            pendingSeekTargetMs = clamped
                            isDraggingSlider = false
                            actions.onSeekTo(clamped)
                        },
                        onTogglePlayPause = actions.onTogglePlayPause,
                        onSkipPrevious = actions.onSkipPrevious,
                        onSkipNext = actions.onSkipNext,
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

            // Stage B: Sub-Tab Panels (Up Next / Lyrics / Related — fade in ONLY after 0.46)
            if (subTabAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = subTabAlpha }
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
                                    shuffleEnabled = playerState.shuffleEnabled,
                                    repeatMode = playerState.repeatMode,
                                    autoplayEnabled = playerState.autoplayEnabled,
                                    isFetchingRadio = playerState.isFetchingRadio,
                                    palette = npPalette,
                                    onToggleShuffle = actions.onToggleShuffle,
                                    onCycleRepeatMode = actions.onCycleRepeatMode,
                                    onToggleAutoplay = actions.onToggleAutoplay,
                                    onClearQueue = actions.onClearQueue,
                                    onSelectQueueIndex = actions.onSelectQueueIndex,
                                    onMoveQueueItem = actions.onMoveQueueItem,
                                    onRemoveQueueItem = actions.onRemoveQueueItem
                                )
                            }

                            NowPlayingTab.LYRICS -> {
                                LyricsPanel(
                                    trackKey = track.videoId,
                                    lyrics = state.trackLyrics,
                                    isLoading = state.isLoadingLyrics,
                                    currentPositionMs = displayPositionMs,
                                    isPlaying = playerState.isPlaying,
                                    activeProvider = state.activeLyricsProvider,
                                    palette = npPalette,
                                    onSelectProvider = onSelectLyricsProvider,
                                    onSeekTo = actions.onSeekTo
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
                                        onToggleDownload = actions.onToggleDownload
                                    )
                                }
                            }

                            NowPlayingTab.PLAYER -> Unit
                        }
                    }
                }
            }
        }

        // Bottom 3-Icon Action Row: Lyrics | Audio Output Device | Queue/Related
        NowPlayingBottomActionBar(
            selectedTab = selectedTab,
            audioOutputState = state.audioOutputState,
            palette = npPalette,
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
            }
        )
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
    effectiveProgress: Float,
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
    val density = LocalDensity.current
    val miniTapSource = remember { MutableInteractionSource() }
    val miniPlaySource = remember { MutableInteractionSource() }
    val pageW = miniTextPageWidthPx.coerceAtLeast(160f)
    // Shift mini-player text slightly rightward as artwork shrinks in so they NEVER touch or overlap
    val morphClearancePx = (effectiveProgress / 0.14f).coerceIn(0f, 1f) * with(density) { 26.dp.toPx() }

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
                                translationX = miniTextSwipePx - pageW + morphClearancePx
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
                            translationX = miniTextSwipePx + morphClearancePx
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
                                translationX = miniTextSwipePx + pageW + morphClearancePx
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
    // Interpolates center-X smoothly so the cover stays balanced & centered mid-morph (no huge right blank gap!)
    // before gliding cleanly into its left 34.dp mini-player dock in the final phase.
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
                val collapsedCenterX = collapsedArtXPx + collapsedArtSizePx * 0.5f
                val expandedCenterX = expandedArtXPx + expandedArtWidthPx * 0.5f
                val centerFrac = FastOutSlowInEasing.transform(((p - 0.04f) / 0.62f).coerceIn(0f, 1f))
                val centerX = lerpFloat(collapsedCenterX, expandedCenterX, centerFrac)
                val x = (centerX - wPx * 0.5f).coerceAtLeast(0f).roundToInt()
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
 * Expanded Now Playing controls (top collapse affordance, marquee title/artist, Heart, overflow,
 * live inline lyrics preview, PillSeekBar, and M3 Expressive transport controls with squircle-to-circle Play/Pause morph).
 */
@Composable
private fun UnifiedPlayerControlsContent(
    track: Track,
    playerState: PlayerUiState,
    displayPositionMs: Long,
    durationMs: Long,
    lyricsPreviewText: String,
    palette: NowPlayingPalette,
    controlsTopPadding: Dp,
    edgeToEdgeArtwork: Boolean,
    interactive: Boolean,
    onCollapse: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenTrackMenu: () -> Unit,
    onSliderDragChange: (Float) -> Unit,
    onSliderDragFinished: () -> Unit,
    onSeekDirect: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleLike: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onGoToArtistByName: ((String) -> Unit)?,
    onGoToAlbum: (() -> Unit)?
) {
    val reducedMotion = LocalReducedMotion.current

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

    Box(modifier = Modifier.fillMaxSize()) {
        // Lower Controls Column positioned identically beneath the album artwork in both artwork modes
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
                        .padding(end = 10.dp),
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

                // Circular translucent Overflow button
                val menuInteractionSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = { if (interactive) onOpenTrackMenu() },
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

            Spacer(modifier = Modifier.height(22.dp))

            // Clean Borderless Live Synced Lyrics Preview Line (tap to open full Syllable Lyrics)
            Row(
                modifier = Modifier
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

            Spacer(modifier = Modifier.height(10.dp))

            // Sleek Pill Progress Bar + Timestamps (exclusive horizontal scrubbing)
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

            Spacer(modifier = Modifier.weight(1f))

            // Sculptural borderless floating transport controls (Podcast mode uses Replay10 / Forward30)
            val isPodcastEpisode = track.isPodcastEpisode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val prevInteractionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(66.dp)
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
                        modifier = Modifier.size(if (isPodcastEpisode) 44.dp else 52.dp)
                    )
                }

                // Clean borderless floating Play / Pause button (no background container)
                val playInteractionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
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
                            modifier = Modifier.size(42.dp),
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
                                modifier = Modifier.size(70.dp)
                            )
                        }
                    }
                }

                val nextInteractionSource = remember { MutableInteractionSource() }
                val rightButtonEnabled = interactive && if (isPodcastEpisode) durationMs > 0L else playerState.hasNext
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(66.dp)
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
                        tint = if (rightButtonEnabled) {
                            palette.onBackdrop
                        } else {
                            palette.onBackdropMuted
                        },
                        modifier = Modifier.size(if (isPodcastEpisode) 44.dp else 52.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.7f))
        }
    }
}
