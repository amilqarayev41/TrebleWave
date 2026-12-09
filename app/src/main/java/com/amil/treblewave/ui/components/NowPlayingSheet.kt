package com.amil.treblewave.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.amil.treblewave.ui.motion.AnimatedEqualizerBars
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.motion.sharedContainerBounds
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.preferences.NowPlayingBackgroundStyle
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.RelatedContent
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class NowPlayingTab {
    PLAYER,
    UP_NEXT,
    LYRICS,
    RELATED
}

private enum class ArtworkDragAxis {
    NONE,
    HORIZONTAL,
    VERTICAL
}

private data class AudioOutputDeviceUi(
    val deviceId: Int?,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val isActive: Boolean
)

private data class AudioOutputState(
    val activeLabel: String,
    val activeIcon: ImageVector,
    val devices: List<AudioOutputDeviceUi>
)

private data class NowPlayingPalette(
    val isDarkBackdrop: Boolean,
    val onBackdrop: Color,
    val onBackdropVariant: Color,
    val onBackdropMuted: Color,
    val chipContainer: Color,
    val chipSelectedContainer: Color,
    val divider: Color,
    val playButtonBg: Color,
    val playButtonContent: Color,
    val skipButtonBg: Color,
    val lyricsPillBg: Color,
    val activeRowBg: Color,
    val draggedRowBg: Color,
    val seekTrackInactive: Color,
    val seekTrackActive: Color,
    val useTextShadow: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    playerState: PlayerUiState,
    downloadProgress: TrackDownloadProgress?,
    downloadProgressMap: Map<String, TrackDownloadProgress> = emptyMap(),
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeatMode: () -> Unit = {},
    onToggleAutoplay: () -> Unit = {},
    onSelectQueueIndex: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItem: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onStartRadio: (Track) -> Unit = {},
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onFetchLyrics: (suspend (Track, LyricsProvider, Boolean) -> Result<TrackLyrics>)? = null,
    onSelectLyricsProvider: (LyricsProvider) -> Unit = {},
    onFetchRelated: (suspend (Track) -> Result<RelatedContent>)? = null,
    onPlayTrackFromRelated: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenArtistFromRelated: (ArtistItem) -> Unit = {},
    onOpenAlbumOrPlaylistFromRelated: (Playlist) -> Unit = {},
    onGoToArtist: ((Track) -> Unit)? = null,
    onGoToArtistByName: ((Track, String) -> Unit)? = null,
    onGoToAlbum: ((Track) -> Unit)? = null,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    isCurrentTrackLiked: Boolean? = null,
    backgroundStyle: NowPlayingBackgroundStyle = NowPlayingBackgroundStyle.DEFAULT,
    lyricsProvider: LyricsProvider = LyricsProvider.AUTO,
    dynamicColorsEnabled: Boolean = true,
    edgeToEdgeArtwork: Boolean = true,
    preferredAudioDeviceId: Int? = null,
    onSelectAudioOutputDevice: (Int?) -> Unit = {},
    onVerticalDragDelta: ((Float) -> Unit)? = null,
    onVerticalDragEnd: ((Float) -> Unit)? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val rawTrack = playerState.currentTrack ?: return
    val effectiveIsLiked = isCurrentTrackLiked ?: rawTrack.isLiked
    val track = remember(rawTrack, effectiveIsLiked) {
        if (rawTrack.isLiked == effectiveIsLiked) rawTrack else rawTrack.copy(isLiked = effectiveIsLiked)
    }
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
    val artworkLoader = LocalArtworkLoader.current
    val actionHandler = LocalTrackActionHandler.current
    val resolvedGoToArtist: ((Track) -> Unit)? = onGoToArtist ?: actionHandler?.onGoToArtist
    val resolvedGoToAlbum: ((Track) -> Unit)? = onGoToAlbum ?: actionHandler?.onGoToAlbum
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState

    var selectedTab by remember { mutableStateOf(NowPlayingTab.PLAYER) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showTrackOptionsSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }

    var isDraggingSlider by remember(track.videoId) { mutableStateOf(false) }
    var sliderPositionMs by remember(track.videoId) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(track.videoId) { mutableStateOf<Long?>(null) }

    val audioOutputState = rememberAudioOutputState(context, preferredAudioDeviceId)

    // Blurred full-screen artwork bitmap for Default background mode (low-RAM cached ~112x112)
    var blurredBgBitmap by remember(track.videoId, backgroundStyle) {
        mutableStateOf(
            if (backgroundStyle == NowPlayingBackgroundStyle.DEFAULT) {
                artworkLoader?.getCachedBlurredBackground(track.videoId, track.thumbnailUrl)
            } else {
                null
            }
        )
    }
    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader, backgroundStyle) {
        if (backgroundStyle == NowPlayingBackgroundStyle.DEFAULT && artworkLoader != null) {
            blurredBgBitmap = artworkLoader.loadBlurredBackgroundBitmap(track.videoId, track.thumbnailUrl)
        } else {
            blurredBgBitmap = null
        }
    }

    // Extract ambient gradient color for Simple mode (or while blurred bitmap loads)
    var rawAmbientColor by remember(track.videoId, dynamicColorsEnabled) {
        mutableStateOf(
            if (dynamicColorsEnabled) {
                extractAmbientColor(
                    artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 256)
                )
            } else {
                TrebleWaveColors.Black
            }
        )
    }
    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader, dynamicColorsEnabled) {
        if (!dynamicColorsEnabled) {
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
        targetValue = if (dynamicColorsEnabled) rawAmbientColor else TrebleWaveColors.Black,
        animationSpec = TrebleMotion.effectDefault(reducedMotion),
        label = "AmbientCoverColor"
    )

    // Preload lyrics for the current track & re-fetch immediately when LyricsProvider changes
    var activeLyricsProvider by remember(track.videoId, lyricsProvider) {
        mutableStateOf(lyricsProvider)
    }
    var explicitProviderPick by remember(track.videoId) { mutableStateOf(false) }
    var trackLyrics by remember(track.videoId) { mutableStateOf<TrackLyrics?>(null) }
    var isLoadingLyrics by remember(track.videoId) { mutableStateOf(false) }
    LaunchedEffect(track.videoId, activeLyricsProvider, explicitProviderPick) {
        if (onFetchLyrics != null) {
            isLoadingLyrics = true
            val allowFallback = activeLyricsProvider == LyricsProvider.AUTO || !explicitProviderPick
            trackLyrics = onFetchLyrics(track, activeLyricsProvider, allowFallback).getOrNull()
            isLoadingLyrics = false
        }
    }

    // Related content state for current track
    var relatedContent by remember(track.videoId) { mutableStateOf<RelatedContent?>(null) }
    var isLoadingRelated by remember(track.videoId) { mutableStateOf(false) }
    LaunchedEffect(track.videoId, selectedTab) {
        if (selectedTab == NowPlayingTab.RELATED && relatedContent == null && onFetchRelated != null) {
            isLoadingRelated = true
            relatedContent = onFetchRelated(track).getOrNull()
            isLoadingRelated = false
        }
    }

    val durationMs = playerState.durationMs.takeIf { it > 0L }
        ?: ((track.durationSeconds ?: 0) * 1000L)

    LaunchedEffect(playerState.positionMs, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (abs(playerState.positionMs - target) <= 1500L) {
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
        else -> playerState.positionMs
    }

    val lyricsPreviewText = remember(trackLyrics, displayPositionMs, strings.lyricsPreview) {
        val lyrics = trackLyrics
        if (lyrics != null && lyrics.hasSyncedLyrics) {
            val idx = lyrics.syncedLines.indexOfLast { it.timeMs <= displayPositionMs + 250L }
            val lineText = if (idx >= 0) lyrics.syncedLines[idx].text.trim() else ""
            lineText.ifBlank { strings.lyricsPreview }
        } else {
            strings.lyricsPreview
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingMs = playerState.sleepTimerRemainingMs,
            isEndOfTrackActive = playerState.sleepTimerEndOfTrack,
            onDismiss = { showSleepTimerSheet = false },
            onSelectMinutes = { mins ->
                onSetSleepTimerMinutes(mins)
                showSleepTimerSheet = false
            },
            onSelectEndOfTrack = {
                onSetSleepTimerEndOfTrack()
                showSleepTimerSheet = false
            },
            onCancelTimer = {
                onCancelSleepTimer()
                showSleepTimerSheet = false
            }
        )
    }

    if (showAudioOutputSheet) {
        AudioOutputBottomSheet(
            outputState = audioOutputState,
            onDismiss = { showAudioOutputSheet = false },
            onSelectDevice = { deviceId ->
                onSelectAudioOutputDevice(deviceId)
                showAudioOutputSheet = false
            },
            onOpenSystemAudioSettings = {
                showAudioOutputSheet = false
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

    val sleepTimerBadge = when {
        playerState.sleepTimerEndOfTrack -> "End of track"
        playerState.sleepTimerRemainingMs != null -> formatMillis(playerState.sleepTimerRemainingMs)
        else -> null
    }

    if (showTrackOptionsSheet) {
        TrackOptionsBottomSheet(
            track = track,
            effectiveDownloadState = effectiveDownloadState,
            downloadProgress = downloadProgress,
            onDismiss = { showTrackOptionsSheet = false },
            onPlayNext = actionHandler?.let { handler ->
                {
                    showTrackOptionsSheet = false
                    handler.onPlayNext(track)
                }
            },
            onAddToQueue = actionHandler?.let { handler ->
                {
                    showTrackOptionsSheet = false
                    handler.onAddToQueue(track)
                }
            },
            onAddToPlaylist = actionHandler?.let { handler ->
                {
                    showTrackOptionsSheet = false
                    handler.onAddToPlaylist(track)
                }
            },
            onToggleLike = {
                onToggleLike(track)
                showTrackOptionsSheet = false
            },
            onToggleDownload = {
                onToggleDownload(track)
                showTrackOptionsSheet = false
            },
            onSleepTimerClick = {
                showTrackOptionsSheet = false
                showSleepTimerSheet = true
            },
            sleepTimerBadge = sleepTimerBadge,
            onGoToArtist = resolvedGoToArtist?.let { goToArtist ->
                {
                    showTrackOptionsSheet = false
                    goToArtist(track)
                }
            },
            onGoToAlbum = resolvedGoToAlbum?.let { goToAlbum ->
                {
                    showTrackOptionsSheet = false
                    onDismiss()
                    goToAlbum(track)
                }
            },
            onStartRadio = {
                showTrackOptionsSheet = false
                onStartRadio(track)
            },
            onShareTrack = actionHandler?.let { handler ->
                {
                    showTrackOptionsSheet = false
                    handler.onShareTrack(track)
                }
            }
        )
    }

    val sheetScope = rememberCoroutineScope()
    val sheetDragOffsetY = remember { Animatable(0f) }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }

    PredictiveBackHandler { backEvents ->
        try {
            backEvents.collect { event ->
                predictiveBackProgress = if (selectedTab == NowPlayingTab.PLAYER && !reducedMotion) {
                    event.progress.coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
            predictiveBackProgress = 0f
            if (selectedTab != NowPlayingTab.PLAYER) {
                selectedTab = NowPlayingTab.PLAYER
            } else {
                onDismiss()
            }
        } catch (e: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    val cs = MaterialTheme.colorScheme
    val isDarkTheme = LocalIsDarkTheme.current
    val isDarkBackdrop = (backgroundStyle == NowPlayingBackgroundStyle.DEFAULT) ||
        dynamicColorsEnabled ||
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

    // Simple mode ambient gradient or M3 tonal surface fallback
    val simpleBackgroundBrush = if (dynamicColorsEnabled) {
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
    ) {
        val density = LocalDensity.current
        val maxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val dismissThresholdPx = with(density) { 140.dp.toPx() }
        val isExternallyDriven = onVerticalDragDelta != null && onVerticalDragEnd != null
        val localDragFraction = if (isExternallyDriven) 0f else (sheetDragOffsetY.value / (maxHeightPx * 0.55f)).coerceIn(0f, 1f)
        val combinedDismissProgress = max(localDragFraction, predictiveBackProgress * 0.65f)
        val cornerRadiusDp = (combinedDismissProgress * 28f).dp
        val dragOffsetYPx = if (isExternallyDriven) {
            (predictiveBackProgress * maxHeightPx * 0.10f).roundToInt()
        } else {
            (sheetDragOffsetY.value + predictiveBackProgress * maxHeightPx * 0.10f).roundToInt()
        }

        fun onSheetVerticalDragDelta(deltaY: Float) {
            if (onVerticalDragDelta != null) {
                onVerticalDragDelta(deltaY)
                return
            }
            sheetScope.launch {
                val next = (sheetDragOffsetY.value + deltaY).coerceAtLeast(0f)
                sheetDragOffsetY.snapTo(next)
            }
        }

        fun onSheetVerticalDragRelease(velocityY: Float) {
            if (onVerticalDragEnd != null) {
                onVerticalDragEnd(velocityY)
                return
            }
            sheetScope.launch {
                val shouldMinimize = sheetDragOffsetY.value >= dismissThresholdPx || velocityY > 850f
                if (shouldMinimize) {
                    onDismiss()
                } else {
                    sheetDragOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = TrebleMotion.spatialDefault(reducedMotion)
                    )
                }
            }
        }

        val sheetShape = RoundedCornerShape(topStart = cornerRadiusDp, topEnd = cornerRadiusDp)

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, dragOffsetYPx) }
                .clip(sheetShape),
            color = if (isDarkBackdrop) Color.Black else cs.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Full-bleed edge-to-edge background layer (extends behind camera cutout & nav bar)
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
                        label = "now_playing_bg_luminance"
                    )
                    val panelDimExtra by animateFloatAsState(
                        targetValue = if (selectedTab != NowPlayingTab.PLAYER) 0.24f else 0f,
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 260),
                        label = "now_playing_panel_dim"
                    )

                    // Rich, luminous blurred cover hues matching BitChord / Apple Music while protecting white text on bright covers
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
                        label = "now_playing_blurred_bg_crossfade",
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

                    // Soft luminous adaptive scrim: preserves creamy blurred album hues under controls
                    // while keeping white text & icons effortless to read on bright covers and panels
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

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    // Compact mini header shown ONLY when viewing Lyrics, Up Next, or Related panels
                    if (selectedTab != NowPlayingTab.PLAYER) {
                        Column(modifier = Modifier.statusBarsPadding()) {
                            CompactPlayingHeader(
                                track = track,
                                isPlaying = playerState.isPlaying,
                                isBuffering = playerState.isBuffering,
                                palette = npPalette,
                                onClickHeader = { selectedTab = NowPlayingTab.PLAYER },
                                onTogglePlayPause = onTogglePlayPause,
                                onOpenTrackMenu = { showTrackOptionsSheet = true },
                                onDragDownDelta = ::onSheetVerticalDragDelta,
                                onDragDownRelease = ::onSheetVerticalDragRelease
                            )
                            if (selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED) {
                                QueueRelatedTabSwitcher(
                                    selectedTab = selectedTab,
                                    palette = npPalette,
                                    onSelectTab = { selectedTab = it }
                                )
                            }
                        }
                    }

                    // Main Body Area (Player / Up Next / Lyrics / Related) with smooth no-flash AnimatedContent
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                                } else {
                                    val slideDir = if (targetState == NowPlayingTab.PLAYER) -1 else 1
                                    (fadeIn(tween(180)) + slideInVertically(
                                        initialOffsetY = { slideDir * (it / 18) },
                                        animationSpec = TrebleMotion.spatialFast(false)
                                    )).togetherWith(
                                        fadeOut(tween(140)) + slideOutVertically(
                                            targetOffsetY = { -slideDir * (it / 24) },
                                            animationSpec = TrebleMotion.spatialFast(false)
                                        )
                                    )
                                }
                            },
                            label = "now_playing_tab_switch"
                        ) { activeTab ->
                            when (activeTab) {
                                NowPlayingTab.PLAYER -> {
                                    FullPlayerMainContent(
                                        track = track,
                                        playerState = playerState,
                                        displayPositionMs = displayPositionMs,
                                        durationMs = durationMs,
                                        lyricsPreviewText = lyricsPreviewText,
                                        palette = npPalette,
                                        edgeToEdgeArtwork = edgeToEdgeArtwork,
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        onOpenLyrics = { selectedTab = NowPlayingTab.LYRICS },
                                        onOpenTrackMenu = { showTrackOptionsSheet = true },
                                        onSliderDragChange = { newVal ->
                                            isDraggingSlider = true
                                            sliderPositionMs = newVal
                                        },
                                        onSliderDragFinished = {
                                            val targetMs = sliderPositionMs.toLong().coerceIn(0L, durationMs)
                                            pendingSeekTargetMs = targetMs
                                            isDraggingSlider = false
                                            onSeekTo(targetMs)
                                        },
                                        onSeekDirect = { targetMs ->
                                            val clamped = targetMs.coerceIn(0L, durationMs)
                                            pendingSeekTargetMs = clamped
                                            isDraggingSlider = false
                                            onSeekTo(clamped)
                                        },
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSkipPrevious = onSkipPrevious,
                                        onSkipNext = onSkipNext,
                                        onToggleLike = { onToggleLike(track) },
                                        onGoToArtist = resolvedGoToArtist?.let { goToArtist ->
                                            {
                                                goToArtist(track)
                                            }
                                        },
                                        onGoToArtistByName = onGoToArtistByName?.let { goToSpecific ->
                                            { artistName ->
                                                onDismiss()
                                                goToSpecific(track, artistName)
                                            }
                                        },
                                        onGoToAlbum = resolvedGoToAlbum?.let { goToAlbum ->
                                            {
                                                onDismiss()
                                                goToAlbum(track)
                                            }
                                        },
                                        onSheetDragDownDelta = ::onSheetVerticalDragDelta,
                                        onSheetDragDownRelease = ::onSheetVerticalDragRelease
                                    )
                                }

                                NowPlayingTab.UP_NEXT -> {
                                    UpNextQueuePanel(
                                        queue = playerState.queue,
                                        currentQueueIndex = playerState.currentQueueIndex,
                                        shuffleEnabled = playerState.shuffleEnabled,
                                        repeatMode = playerState.repeatMode,
                                        autoplayEnabled = playerState.autoplayEnabled,
                                        isFetchingRadio = playerState.isFetchingRadio,
                                        palette = npPalette,
                                        onToggleShuffle = onToggleShuffle,
                                        onCycleRepeatMode = onCycleRepeatMode,
                                        onToggleAutoplay = onToggleAutoplay,
                                        onClearQueue = onClearQueue,
                                        onSelectQueueIndex = onSelectQueueIndex,
                                        onMoveQueueItem = onMoveQueueItem,
                                        onRemoveQueueItem = onRemoveQueueItem
                                    )
                                }

                                NowPlayingTab.LYRICS -> {
                                    LyricsPanel(
                                        lyrics = trackLyrics,
                                        isLoading = isLoadingLyrics,
                                        currentPositionMs = displayPositionMs,
                                        activeProvider = activeLyricsProvider,
                                        palette = npPalette,
                                        onSelectProvider = { chosen ->
                                            activeLyricsProvider = chosen
                                            explicitProviderPick = true
                                            onSelectLyricsProvider(chosen)
                                        },
                                        onSeekTo = onSeekTo
                                    )
                                }

                                NowPlayingTab.RELATED -> {
                                    MaterialTheme(
                                        colorScheme = if (isDarkBackdrop && !isDarkTheme) darkBackdropScheme else cs
                                    ) {
                                        RelatedPanel(
                                            relatedContent = relatedContent,
                                            isLoading = isLoadingRelated,
                                            currentPlayingVideoId = track.videoId,
                                            downloadProgressMap = downloadProgressMap,
                                            palette = npPalette,
                                            onTrackClick = { clicked, queue ->
                                                onPlayTrackFromRelated(clicked, queue)
                                            },
                                            onAlbumOrPlaylistClick = { item ->
                                                onDismiss()
                                                onOpenAlbumOrPlaylistFromRelated(item)
                                            },
                                            onArtistClick = { artist ->
                                                onDismiss()
                                                onOpenArtistFromRelated(artist)
                                            },
                                            onToggleLike = onToggleLike,
                                            onToggleDownload = onToggleDownload
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom 3-Icon Action Row: Lyrics | Audio Output Device | Queue/Related
                    NowPlayingBottomActionBar(
                        selectedTab = selectedTab,
                        audioOutputState = audioOutputState,
                        palette = npPalette,
                        onToggleLyrics = {
                            selectedTab = if (selectedTab == NowPlayingTab.LYRICS) {
                                NowPlayingTab.PLAYER
                            } else {
                                NowPlayingTab.LYRICS
                            }
                        },
                        onOpenAudioOutput = { showAudioOutputSheet = true },
                        onToggleQueue = {
                            selectedTab = if (selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED) {
                                NowPlayingTab.PLAYER
                            } else {
                                NowPlayingTab.UP_NEXT
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactPlayingHeader(
    track: Track,
    isPlaying: Boolean,
    isBuffering: Boolean,
    palette: NowPlayingPalette,
    onClickHeader: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenTrackMenu: () -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(track.videoId) {
                    val velocityTracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = { velocityTracker.resetTracking() },
                        onDragCancel = {
                            velocityTracker.resetTracking()
                            onDragDownRelease(0f)
                        },
                        onDragEnd = {
                            val vy = velocityTracker.calculateVelocity().y
                            velocityTracker.resetTracking()
                            onDragDownRelease(vy)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            onDragDownDelta(dragAmount)
                        }
                    )
                }
                .clickable(onClick = onClickHeader)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 10.dp,
                targetSizePx = 512,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.onBackdrop,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1200,
                            repeatDelayMillis = 2000,
                            velocity = 36.dp
                        )
                )
                Text(
                    text = track.cleanArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onBackdropVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onTogglePlayPause) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = palette.onBackdrop
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) MaterialSymbolsRounded.Pause else MaterialSymbolsRounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            IconButton(
                onClick = onOpenTrackMenu,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.MoreVert,
                    contentDescription = "Track options",
                    tint = palette.onBackdrop,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        HorizontalDivider(color = palette.divider)
    }
}

@Composable
private fun QueueRelatedTabSwitcher(
    selectedTab: NowPlayingTab,
    palette: NowPlayingPalette,
    onSelectTab: (NowPlayingTab) -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(palette.chipContainer)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tabs = listOf(
            NowPlayingTab.UP_NEXT to strings.tabUpNext,
            NowPlayingTab.RELATED to strings.tabRelated
        )
        tabs.forEach { (tab, label) ->
            val isSelected = selectedTab == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(if (isSelected) palette.chipSelectedContainer else Color.Transparent)
                    .clickable { onSelectTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) palette.onBackdrop else palette.onBackdropVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun FullPlayerMainContent(
    track: Track,
    playerState: PlayerUiState,
    displayPositionMs: Long,
    durationMs: Long,
    lyricsPreviewText: String,
    palette: NowPlayingPalette,
    edgeToEdgeArtwork: Boolean,
    animatedVisibilityScope: AnimatedVisibilityScope?,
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
    onGoToAlbum: (() -> Unit)?,
    onSheetDragDownDelta: (Float) -> Unit,
    onSheetDragDownRelease: (Float) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val artSwipeScope = rememberCoroutineScope()
    val artworkSwipeAnim = remember(track.videoId) { Animatable(0f) }
    var artworkDragAxis by remember(track.videoId) { mutableStateOf(ArtworkDragAxis.NONE) }

    val prevTrack = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex - 1)
    }
    val nextTrack = remember(playerState.queue, playerState.currentQueueIndex) {
        playerState.queue.getOrNull(playerState.currentQueueIndex + 1)
    }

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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(track.videoId) {
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onDragCancel = {
                        velocityTracker.resetTracking()
                        onSheetDragDownRelease(0f)
                    },
                    onDragEnd = {
                        val vy = velocityTracker.calculateVelocity().y
                        velocityTracker.resetTracking()
                        onSheetDragDownRelease(vy)
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        onSheetDragDownDelta(dragAmount)
                    }
                )
            }
    ) {
        val density = LocalDensity.current
        // Exact 1:1 edge-to-edge artwork height (prevents left/right crop overflow on square album art)
        val artworkHeight = minOf(
            maxWidth,
            (maxHeight - 268.dp).coerceAtLeast(240.dp)
        )
        val classicArtSize = minOf(
            (maxWidth - 56.dp).coerceAtLeast(200.dp),
            (maxHeight - 340.dp).coerceAtLeast(210.dp)
        )
        val controlsTopPadding = if (edgeToEdgeArtwork) {
            (artworkHeight - 2.dp).coerceAtLeast(200.dp)
        } else {
            (classicArtSize + 86.dp).coerceAtLeast(250.dp)
        }
        val swipePageSpacingPx = with(density) {
            if (edgeToEdgeArtwork) maxWidth.toPx() else (classicArtSize + 20.dp).toPx()
        }.coerceAtLeast(240f)

        val latestHasPrev by rememberUpdatedState(prevTrack != null)
        val latestHasNext by rememberUpdatedState(nextTrack != null)

        val artworkGestureModifier = Modifier.pointerInput(track.videoId, swipePageSpacingPx) {
            val velocityTracker = VelocityTracker()
            detectDragGestures(
                onDragStart = {
                    artworkDragAxis = ArtworkDragAxis.NONE
                    artSwipeScope.launch { artworkSwipeAnim.stop() }
                    velocityTracker.resetTracking()
                },
                onDragCancel = {
                    if (artworkDragAxis == ArtworkDragAxis.VERTICAL) {
                        onSheetDragDownRelease(0f)
                    } else if (artworkDragAxis == ArtworkDragAxis.HORIZONTAL) {
                        artSwipeScope.launch {
                            artworkSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                        }
                    }
                    artworkDragAxis = ArtworkDragAxis.NONE
                    velocityTracker.resetTracking()
                },
                onDragEnd = {
                    when (artworkDragAxis) {
                        ArtworkDragAxis.HORIZONTAL -> {
                            val vx = velocityTracker.calculateVelocity().x
                            val offset = artworkSwipeAnim.value
                            val triggerThreshold = swipePageSpacingPx * 0.24f
                            val goNext = (offset < -triggerThreshold || (vx < -750f && offset < -24f)) && latestHasNext
                            val goPrev = (offset > triggerThreshold || (vx > 750f && offset > 24f)) && latestHasPrev
                            val goPrevRestart = (offset > triggerThreshold || (vx > 750f && offset > 24f)) && !latestHasPrev
                            when {
                                goNext -> {
                                    artSwipeScope.launch {
                                        artworkSwipeAnim.animateTo(
                                            targetValue = -swipePageSpacingPx,
                                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 140)
                                        )
                                        onSkipNext()
                                        artworkSwipeAnim.snapTo(0f)
                                    }
                                }
                                goPrev -> {
                                    artSwipeScope.launch {
                                        artworkSwipeAnim.animateTo(
                                            targetValue = swipePageSpacingPx,
                                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 140)
                                        )
                                        onSkipPrevious()
                                        artworkSwipeAnim.snapTo(0f)
                                    }
                                }
                                goPrevRestart -> {
                                    onSkipPrevious()
                                    artSwipeScope.launch {
                                        artworkSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                    }
                                }
                                else -> {
                                    artSwipeScope.launch {
                                        artworkSwipeAnim.animateTo(0f, TrebleMotion.spatialDefault(reducedMotion))
                                    }
                                }
                            }
                        }
                        ArtworkDragAxis.VERTICAL -> {
                            val vy = velocityTracker.calculateVelocity().y
                            onSheetDragDownRelease(vy)
                        }
                        ArtworkDragAxis.NONE -> Unit
                    }
                    artworkDragAxis = ArtworkDragAxis.NONE
                    velocityTracker.resetTracking()
                },
                onDrag = { change, dragAmount ->
                    if (artworkDragAxis == ArtworkDragAxis.NONE) {
                        if (abs(dragAmount.x) > 5f || abs(dragAmount.y) > 5f) {
                            artworkDragAxis = if (abs(dragAmount.x) >= abs(dragAmount.y)) {
                                ArtworkDragAxis.HORIZONTAL
                            } else {
                                ArtworkDragAxis.VERTICAL
                            }
                        }
                    }
                    when (artworkDragAxis) {
                        ArtworkDragAxis.HORIZONTAL -> {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val cur = artworkSwipeAnim.value
                            val resistance = when {
                                (cur + dragAmount.x) > 0f && !latestHasPrev -> 0.25f
                                (cur + dragAmount.x) < 0f && !latestHasNext -> 0.25f
                                else -> 1f
                            }
                            val nextVal = (cur + dragAmount.x * resistance)
                                .coerceIn(-swipePageSpacingPx, swipePageSpacingPx)
                            artSwipeScope.launch { artworkSwipeAnim.snapTo(nextVal) }
                        }
                        ArtworkDragAxis.VERTICAL -> {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            onSheetDragDownDelta(dragAmount.y)
                        }
                        ArtworkDragAxis.NONE -> Unit
                    }
                }
            )
        }

        val currentSwipePx = artworkSwipeAnim.value

        if (edgeToEdgeArtwork) {
            val edgeDissolveModifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                            0.60f to Color.Black,
                            0.76f to Color.Black.copy(alpha = 0.78f),
                            0.89f to Color.Black.copy(alpha = 0.30f),
                            0.96f to Color.Black.copy(alpha = 0.08f),
                            1.00f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }

            // 1A. Edge-to-Edge 1:1 Full-Bleed Album Art with Horizontal Prev/Next Peek & Alpha Dissolve
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(artworkHeight)
                    .align(Alignment.TopCenter)
                    .clipToBounds()
                    .then(artworkGestureModifier)
            ) {
                if (currentSwipePx > 1f && prevTrack != null) {
                    ArtworkImage(
                        videoId = prevTrack.videoId,
                        thumbnailUrl = prevTrack.thumbnailUrl,
                        contentDescription = prevTrack.title,
                        cornerRadius = 0.dp,
                        targetSizePx = 1080,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset((currentSwipePx - swipePageSpacingPx).roundToInt(), 0) }
                            .then(edgeDissolveModifier)
                    )
                }

                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 0.dp,
                    targetSizePx = 1080,
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(currentSwipePx.roundToInt(), 0) }
                        .then(edgeDissolveModifier)
                )

                if (currentSwipePx < -1f && nextTrack != null) {
                    ArtworkImage(
                        videoId = nextTrack.videoId,
                        thumbnailUrl = nextTrack.thumbnailUrl,
                        contentDescription = nextTrack.title,
                        cornerRadius = 0.dp,
                        targetSizePx = 1080,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset((currentSwipePx + swipePageSpacingPx).roundToInt(), 0) }
                            .then(edgeDissolveModifier)
                    )
                }

                // Subtle top status-bar protection gradient so system clock/battery stay crisp on bright covers
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.28f),
                                1.0f to Color.Transparent
                            )
                        )
                )
            }
        } else {
            // 1B. Optional Classic Centered Rounded-Square Album Art with Horizontal Prev/Next Peek
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 28.dp)
                    .align(Alignment.TopCenter)
                    .clipToBounds()
                    .then(artworkGestureModifier),
                contentAlignment = Alignment.Center
            ) {
                if (currentSwipePx > 1f && prevTrack != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 14.dp,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(classicArtSize)
                            .offset { IntOffset((currentSwipePx - swipePageSpacingPx).roundToInt(), 0) }
                    ) {
                        ArtworkImage(
                            videoId = prevTrack.videoId,
                            thumbnailUrl = prevTrack.thumbnailUrl,
                            contentDescription = prevTrack.title,
                            cornerRadius = 18.dp,
                            targetSizePx = 1080,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 14.dp,
                    color = Color.Transparent,
                    modifier = Modifier
                        .size(classicArtSize)
                        .offset { IntOffset(currentSwipePx.roundToInt(), 0) }
                ) {
                    ArtworkImage(
                        videoId = track.videoId,
                        thumbnailUrl = track.thumbnailUrl,
                        contentDescription = track.title,
                        cornerRadius = 18.dp,
                        targetSizePx = 1080,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (currentSwipePx < -1f && nextTrack != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 14.dp,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(classicArtSize)
                            .offset { IntOffset((currentSwipePx + swipePageSpacingPx).roundToInt(), 0) }
                    ) {
                        ArtworkImage(
                            videoId = nextTrack.videoId,
                            thumbnailUrl = nextTrack.thumbnailUrl,
                            contentDescription = nextTrack.title,
                            cornerRadius = 18.dp,
                            targetSizePx = 1080,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // 2. Lower Controls Column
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

                // Only fade the trailing RIGHT edge when text overflows; NEVER fade the left edge!
                fun rightEdgeOnlyFade(textWidthPx: Float): Modifier = Modifier
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        if (textWidthPx > size.width + 2f && size.width > 0f) {
                            val fadePx = 18.dp.toPx().coerceAtMost(size.width * 0.18f)
                            val edgeFrac = (fadePx / size.width).coerceIn(0.02f, 0.18f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Black,
                                    (1f - edgeFrac) to Color.Black,
                                    1.0f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = track.title,
                            style = titleStyle,
                            color = palette.onBackdrop,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (onGoToAlbum != null && !track.isLocalFile) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onGoToAlbum
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(rightEdgeOnlyFade(measuredTitleWidthPx))
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1500,
                                    repeatDelayMillis = 2000,
                                    velocity = 36.dp
                                )
                        )
                    }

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

                // Circular translucent Heart button (BitChord / Apple Music style)
                val likeInteractionSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = onToggleLike,
                    interactionSource = likeInteractionSource,
                    shape = CircleShape,
                    color = palette.chipContainer,
                    contentColor = palette.onBackdrop,
                    modifier = Modifier
                        .size(38.dp)
                        .pressScale(
                            interactionSource = likeInteractionSource,
                            pressedScale = 0.88f
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Crossfade(
                            targetState = track.isLiked,
                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                            label = "now_playing_heart_crossfade"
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
                    onClick = onOpenTrackMenu,
                    interactionSource = menuInteractionSource,
                    shape = CircleShape,
                    color = palette.chipContainer,
                    contentColor = palette.onBackdrop,
                    modifier = Modifier
                        .size(38.dp)
                        .pressScale(
                            interactionSource = menuInteractionSource,
                            pressedScale = 0.90f
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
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

            // 3. Clean Borderless Live Synced Lyrics Preview Line (Regular weight, tap to open full Lyrics)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenLyrics)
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
                    label = "lyrics_preview_soft_fade",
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

            // 4. Sleek 1.25x Pill Progress Bar + Timestamps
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

            // 5. Sculptural 1.25x Floating White Transport Controls (Podcast mode uses Replay10 / Forward30)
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

                val playInteractionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .clickable(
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
                            label = "now_playing_play_pause_morph"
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
                val rightButtonEnabled = if (isPodcastEpisode) durationMs > 0L else playerState.hasNext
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

@Composable
private fun PillSeekBar(
    positionMs: Long,
    durationMs: Long,
    palette: NowPlayingPalette,
    onDragPositionMs: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onTapSeekMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var isScrubbing by remember { mutableStateOf(false) }
    val barHeight by animateDpAsState(
        targetValue = if (isScrubbing) 12.5.dp else 7.5.dp,
        animationSpec = tween(durationMillis = 120),
        label = "pill_seekbar_height"
    )

    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnDragPositionMs by rememberUpdatedState(onDragPositionMs)
    val latestOnDragFinished by rememberUpdatedState(onDragFinished)
    val latestOnTapSeekMs by rememberUpdatedState(onTapSeekMs)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val dur = latestDurationMs
                    if (dur > 0L && size.width > 0) {
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        latestOnTapSeekMs((frac * dur).toLong())
                    }
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val dur = latestDurationMs
                        if (dur > 0L && size.width > 0) {
                            isScrubbing = true
                            val frac = (startOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            latestOnDragPositionMs(frac * dur.toFloat())
                        }
                    },
                    onDragCancel = {
                        isScrubbing = false
                        latestOnDragFinished()
                    },
                    onDragEnd = {
                        isScrubbing = false
                        latestOnDragFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        val dur = latestDurationMs
                        if (dur > 0L && size.width > 0) {
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            latestOnDragPositionMs(frac * dur.toFloat())
                        }
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackMaxWidth = maxWidth
        val filledWidth = if (progressFraction > 0f) {
            (trackMaxWidth * progressFraction).coerceAtLeast(barHeight)
        } else {
            0.dp
        }

        // Inactive full-pill track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(palette.seekTrackInactive)
        ) {
            // Active full-pill progress fill
            if (filledWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(filledWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(palette.seekTrackActive)
                )
            }
        }
    }
}

@Composable
private fun NowPlayingBottomActionBar(
    selectedTab: NowPlayingTab,
    audioOutputState: AudioOutputState,
    palette: NowPlayingPalette,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleQueue: () -> Unit
) {
    val isLyricsActive = selectedTab == NowPlayingTab.LYRICS
    val isQueueActive = selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top
    ) {
        // Left: Lyrics toggle
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleLyrics
                )
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isLyricsActive) palette.chipSelectedContainer else Color.Transparent)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.LyricsFilled,
                    contentDescription = "Lyrics",
                    tint = if (isLyricsActive) palette.onBackdrop else palette.onBackdropVariant,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        // Center: Active Audio Output Device (aligned on exact same 34.dp icon row as Lyrics & Queue)
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenAudioOutput
                )
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = audioOutputState.activeIcon,
                    contentDescription = audioOutputState.activeLabel,
                    tint = palette.onBackdrop.copy(alpha = 0.90f),
                    modifier = Modifier.size(23.dp)
                )
            }
            Text(
                text = audioOutputState.activeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.onBackdropMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        // Right: Up Next / Queue & Related toggle
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleQueue
                )
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isQueueActive) palette.chipSelectedContainer else Color.Transparent)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.List,
                    contentDescription = "Up Next queue",
                    tint = if (isQueueActive) palette.onBackdrop else palette.onBackdropVariant,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}

@Composable
private fun rememberAudioOutputState(
    context: Context,
    preferredAudioDeviceId: Int? = null
): AudioOutputState {
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var state by remember(audioManager, preferredAudioDeviceId) {
        mutableStateOf(queryAudioOutputState(audioManager, preferredAudioDeviceId))
    }

    DisposableEffect(audioManager, preferredAudioDeviceId) {
        if (audioManager == null) {
            onDispose { }
        } else {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    state = queryAudioOutputState(audioManager, preferredAudioDeviceId)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    state = queryAudioOutputState(audioManager, preferredAudioDeviceId)
                }
            }
            audioManager.registerAudioDeviceCallback(callback, null)
            state = queryAudioOutputState(audioManager, preferredAudioDeviceId)
            onDispose {
                audioManager.unregisterAudioDeviceCallback(callback)
            }
        }
    }

    return state
}

private fun queryAudioOutputState(
    audioManager: AudioManager?,
    preferredAudioDeviceId: Int? = null
): AudioOutputState {
    if (audioManager == null) {
        return AudioOutputState(
            activeLabel = "Phone speaker",
            activeIcon = MaterialSymbolsRounded.Speaker,
            devices = listOf(
                AudioOutputDeviceUi(
                    deviceId = null,
                    label = "Phone speaker",
                    subtitle = "Built-in speaker",
                    icon = MaterialSymbolsRounded.Speaker,
                    isActive = true
                )
            )
        )
    }

    val outputs = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
    }.getOrDefault(emptyList())

    val bluetoothTypes = buildSet {
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            add(AudioDeviceInfo.TYPE_HEARING_AID)
        }
    }

    val wiredHeadsetTypes = buildSet {
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        add(AudioDeviceInfo.TYPE_USB_DEVICE)
    }

    val btDevice = outputs.firstOrNull { it.type in bluetoothTypes }
    val wiredDevice = outputs.firstOrNull { it.type in wiredHeadsetTypes }
    val speakerDevice = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

    val btLabel = btDevice?.let { dev ->
        val name = dev.productName?.toString()?.trim().orEmpty()
        if (name.isNotBlank() && !name.equals(Build.MODEL, ignoreCase = true)) name else "Your earbuds"
    }
    val wiredLabel = wiredDevice?.let { dev ->
        val name = dev.productName?.toString()?.trim().orEmpty()
        if (name.isNotBlank() && !name.equals(Build.MODEL, ignoreCase = true)) name else "Headphones"
    }

    // Determine which output is currently active (honoring explicit user override when connected)
    val preferredMatch = preferredAudioDeviceId?.let { id ->
        when {
            btDevice != null && btDevice.id == id -> "bt"
            wiredDevice != null && wiredDevice.id == id -> "wired"
            speakerDevice != null && speakerDevice.id == id -> "speaker"
            else -> null
        }
    }
    val activeKey = preferredMatch ?: when {
        btDevice != null -> "bt"
        wiredDevice != null -> "wired"
        else -> "speaker"
    }

    val activeIcon: ImageVector
    val activeLabel: String
    when (activeKey) {
        "bt" -> {
            activeIcon = MaterialSymbolsRounded.Earbuds
            activeLabel = btLabel ?: "Your earbuds"
        }
        "wired" -> {
            activeIcon = MaterialSymbolsRounded.Headphones
            activeLabel = wiredLabel ?: "Headphones"
        }
        else -> {
            activeIcon = MaterialSymbolsRounded.Speaker
            activeLabel = "Phone speaker"
        }
    }

    val deviceItems = buildList {
        if (btDevice != null) {
            add(
                AudioOutputDeviceUi(
                    deviceId = btDevice.id,
                    label = btLabel ?: "Your earbuds",
                    subtitle = "Bluetooth audio",
                    icon = MaterialSymbolsRounded.Earbuds,
                    isActive = activeKey == "bt"
                )
            )
        }
        if (wiredDevice != null) {
            add(
                AudioOutputDeviceUi(
                    deviceId = wiredDevice.id,
                    label = wiredLabel ?: "Headphones",
                    subtitle = "Wired audio",
                    icon = MaterialSymbolsRounded.Headphones,
                    isActive = activeKey == "wired"
                )
            )
        }
        add(
            AudioOutputDeviceUi(
                deviceId = speakerDevice?.id,
                label = "Phone speaker",
                subtitle = "Built-in speaker",
                icon = MaterialSymbolsRounded.Speaker,
                isActive = activeKey == "speaker"
            )
        )
    }

    return AudioOutputState(
        activeLabel = activeLabel,
        activeIcon = activeIcon,
        devices = deviceItems
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioOutputBottomSheet(
    outputState: AudioOutputState,
    onDismiss: () -> Unit,
    onSelectDevice: (Int?) -> Unit,
    onOpenSystemAudioSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
            Text(
                text = strings.audioOutputTitle,
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
            )

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            outputState.devices.forEach { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice(device.deviceId) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = device.icon,
                        contentDescription = null,
                        tint = if (device.isActive) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (device.isActive) cs.primary else cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (device.isActive) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Check,
                            contentDescription = "Active output",
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSystemAudioSettings)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Earbuds,
                    contentDescription = null,
                    tint = cs.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = strings.audioOutputTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}


// --- Tab 2: Up Next / Queue Panel with Drag-to-Reorder, Swipe-to-Remove & Clear Queue ---

private data class QueueRowEntry(
    val stableKey: String,
    val track: Track
)

@Composable
private fun UpNextQueuePanel(
    queue: List<Track>,
    currentQueueIndex: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    autoplayEnabled: Boolean,
    isFetchingRadio: Boolean,
    palette: NowPlayingPalette,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 62.dp.toPx() }
    val edgeHotzonePx = with(density) { 78.dp.toPx() }

    // Build stable keys per occurrence of a videoId so swapping two rows mid-drag
    // never changes a row's composable key or cancels its active pointerInput gesture.
    val queueEntries = remember(queue) {
        val counts = mutableMapOf<String, Int>()
        queue.map { track ->
            val occ = (counts[track.videoId] ?: 0) + 1
            counts[track.videoId] = occ
            QueueRowEntry(
                stableKey = "queue_item_${track.videoId}_$occ",
                track = track
            )
        }
    }

    var draggedStableKey by remember { mutableStateOf<String?>(null) }
    var dragVisualOffsetY by remember { mutableFloatStateOf(0f) }
    val latestQueueEntries by rememberUpdatedState(queueEntries)
    val latestOnMoveQueueItem by rememberUpdatedState(onMoveQueueItem)

    // Continuous smooth auto-scroll when dragging a track near the top or bottom viewport edge
    LaunchedEffect(draggedStableKey) {
        val activeKey = draggedStableKey ?: return@LaunchedEffect
        while (draggedStableKey == activeKey) {
            val layoutInfo = listState.layoutInfo
            val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
            if (draggedInfo != null) {
                val viewportStart = layoutInfo.viewportStartOffset.toFloat()
                val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
                val visualTop = draggedInfo.offset.toFloat() + dragVisualOffsetY
                val visualBottom = visualTop + draggedInfo.size.toFloat()

                val scrollDelta = when {
                    visualTop < viewportStart + edgeHotzonePx && listState.canScrollBackward -> {
                        val intensity = ((viewportStart + edgeHotzonePx - visualTop) / edgeHotzonePx)
                            .coerceIn(0.15f, 1.5f)
                        -(intensity * 20f)
                    }
                    visualBottom > viewportEnd - edgeHotzonePx && listState.canScrollForward -> {
                        val intensity = ((visualBottom - (viewportEnd - edgeHotzonePx)) / edgeHotzonePx)
                            .coerceIn(0.15f, 1.5f)
                        +(intensity * 20f)
                    }
                    else -> 0f
                }

                if (scrollDelta != 0f) {
                    val consumed = listState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        dragVisualOffsetY += consumed
                        val entriesSnapshot = latestQueueEntries
                        var curIdx = entriesSnapshot.indexOfFirst { it.stableKey == activeKey }
                        val swapThreshold = rowHeightPx * 0.72f
                        while (curIdx in entriesSnapshot.indices) {
                            if (dragVisualOffsetY >= swapThreshold && curIdx < entriesSnapshot.lastIndex) {
                                latestOnMoveQueueItem(curIdx, curIdx + 1)
                                curIdx++
                                dragVisualOffsetY -= rowHeightPx
                            } else if (dragVisualOffsetY <= -swapThreshold && curIdx > 0) {
                                latestOnMoveQueueItem(curIdx, curIdx - 1)
                                curIdx--
                                dragVisualOffsetY += rowHeightPx
                            } else {
                                break
                            }
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    LaunchedEffect(currentQueueIndex) {
        if (draggedStableKey == null && currentQueueIndex in queue.indices) {
            listState.animateScrollToItem((currentQueueIndex - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Queue Count + Controls Header: Queue count, Shuffle, Repeat, Autoplay toggle, Clear Queue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.tabUpNext} • ${queue.size} ${strings.labelSongsUnit}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.onBackdropVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (shuffleEnabled) palette.chipSelectedContainer else Color.Transparent)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Shuffle,
                            contentDescription = strings.actionShuffle,
                            tint = if (shuffleEnabled) palette.onBackdrop else palette.onBackdropMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        MaterialSymbolsRounded.RepeatOne
                    } else {
                        MaterialSymbolsRounded.Repeat
                    }
                    IconButton(
                        onClick = onCycleRepeatMode,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isRepeatActive) palette.chipSelectedContainer else Color.Transparent)
                    ) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "Cycle repeat mode",
                            tint = if (isRepeatActive) palette.onBackdrop else palette.onBackdropMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (autoplayEnabled) palette.chipSelectedContainer else palette.chipContainer)
                        .clickable(onClick = onToggleAutoplay)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Radio,
                        contentDescription = null,
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (autoplayEnabled) strings.autoplayOn else strings.autoplayOff,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (autoplayEnabled) FontWeight.SemiBold else FontWeight.Medium,
                        color = palette.onBackdrop
                    )
                    if (isFetchingRadio) {
                        Spacer(modifier = Modifier.width(6.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = palette.onBackdrop
                        )
                    }
                }

                if (queue.size > 1) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.chipContainer)
                            .clickable(onClick = onClearQueue)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.ClearAll,
                            contentDescription = strings.actionClearQueue,
                            tint = palette.onBackdropVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.actionClearQueue,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.onBackdrop
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = palette.divider)

        if (queueEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.queueEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackdropVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                userScrollEnabled = draggedStableKey == null,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                itemsIndexed(
                    items = queueEntries,
                    key = { _, entry -> entry.stableKey }
                ) { index, entry ->
                    val item = entry.track
                    val isCurrent = index == currentQueueIndex
                    val isBeingDragged = draggedStableKey == entry.stableKey
                    val latestIndex by rememberUpdatedState(index)
                    val latestQueueLastIndex by rememberUpdatedState(queueEntries.lastIndex)
                    var swipeX by remember(entry.stableKey) { mutableFloatStateOf(0f) }

                    val reducedMotion = LocalReducedMotion.current
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isBeingDragged) palette.draggedRowBg else Color.Transparent,
                        shadowElevation = if (isBeingDragged) 8.dp else 0.dp,
                        tonalElevation = if (isBeingDragged) 4.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(if (reducedMotion) 0 else 160),
                                placementSpec = if (isBeingDragged) null else TrebleMotion.spatialFast(reducedMotion),
                                fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                            )
                            .zIndex(if (isBeingDragged) 10f else 0f)
                            .graphicsLayer {
                                translationX = swipeX
                                translationY = if (isBeingDragged) dragVisualOffsetY else 0f
                                scaleX = if (isBeingDragged) 1.02f else 1f
                                scaleY = if (isBeingDragged) 1.02f else 1f
                            }
                            .pointerInput(entry.stableKey) {
                                detectHorizontalDragGestures(
                                    onDragStart = { swipeX = 0f },
                                    onDragCancel = { swipeX = 0f },
                                    onDragEnd = {
                                        if (abs(swipeX) > 130f) {
                                            onRemoveQueueItem(latestIndex)
                                        }
                                        swipeX = 0f
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        swipeX += dragAmount
                                    }
                                )
                            }
                            .clickable(enabled = !isBeingDragged) { onSelectQueueIndex(latestIndex) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        // Drag handle (`=`) for smooth drag-to-reorder without fighting LazyColumn scroll
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .pointerInput(entry.stableKey) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggedStableKey = entry.stableKey
                                            dragVisualOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedStableKey = null
                                            dragVisualOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            draggedStableKey = null
                                            dragVisualOffsetY = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragVisualOffsetY += dragAmount
                                            val threshold = rowHeightPx * 0.75f
                                            if (dragVisualOffsetY >= threshold && latestIndex < latestQueueLastIndex) {
                                                val from = latestIndex
                                                val to = (from + 1).coerceAtMost(latestQueueLastIndex)
                                                if (to != from) {
                                                    onMoveQueueItem(from, to)
                                                    dragVisualOffsetY -= rowHeightPx
                                                }
                                            } else if (dragVisualOffsetY <= -threshold && latestIndex > 0) {
                                                val from = latestIndex
                                                val to = (from - 1).coerceAtLeast(0)
                                                if (to != from) {
                                                    onMoveQueueItem(from, to)
                                                    dragVisualOffsetY += rowHeightPx
                                                }
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (isBeingDragged) palette.onBackdrop else palette.onBackdropMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            ArtworkImage(
                                videoId = item.videoId,
                                thumbnailUrl = item.thumbnailUrl,
                                contentDescription = item.title,
                                cornerRadius = 10.dp,
                                targetSizePx = 512,
                                modifier = Modifier.size(44.dp)
                            )
                            if (isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color.Black.copy(alpha = 0.48f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedEqualizerBars(
                                        color = Color.White,
                                        barWidth = 3.dp,
                                        maxHeight = 16.dp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            if (isCurrent) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.onBackdrop,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1200,
                                            repeatDelayMillis = 2000,
                                            velocity = 36.dp
                                        )
                                )
                            } else {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.onBackdrop,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = item.cleanArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onBackdropVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onRemoveQueueItem(latestIndex) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Close,
                                contentDescription = "Remove from queue",
                                tint = palette.onBackdropVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}

// --- Tab 3: Lyrics Panel (Time-Synced LRC Auto-Scroll with 5s Manual Scroll Pause + Static Fallback) ---

@Composable
private fun LyricsProviderChipDropdown(
    activeProvider: LyricsProvider,
    isLoading: Boolean,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    fun providerLabel(p: LyricsProvider): String =
        if (p == LyricsProvider.AUTO) strings.labelProviderAuto else p.label
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(50),
            color = palette.chipContainer,
            contentColor = palette.onBackdrop,
            border = BorderStroke(1.dp, palette.divider),
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.8.dp,
                        color = palette.onBackdrop
                    )
                } else {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Lyrics,
                        contentDescription = null,
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = providerLabel(activeProvider),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onBackdrop,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowDown,
                    contentDescription = strings.lyricsProviderTitle,
                    tint = palette.onBackdropVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = cs.surfaceContainerHigh,
            shape = MaterialTheme.shapes.large
        ) {
            LyricsProvider.entries.forEach { provider ->
                val isSelected = provider == activeProvider
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = providerLabel(provider),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) cs.primary else cs.onSurface
                            )
                            Text(
                                text = provider.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectProvider(provider)
                    }
                )
            }
        }
    }
}

@Composable
private fun LyricsPanel(
    lyrics: TrackLyrics?,
    isLoading: Boolean,
    currentPositionMs: Long,
    activeProvider: LyricsProvider,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val verticalEdgeFadeModifier = Modifier
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val fadePx = 38.dp.toPx().coerceAtMost(size.height * 0.14f)
            if (size.height > fadePx * 2f) {
                val edgeFrac = (fadePx / size.height).coerceIn(0.02f, 0.16f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        edgeFrac to Color.Black,
                        (1f - edgeFrac) to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact M3 Lyrics Header Bar with inline Lyrics Provider Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LyricsProviderChipDropdown(
                activeProvider = activeProvider,
                isLoading = isLoading,
                palette = palette,
                onSelectProvider = onSelectProvider
            )

            lyrics?.source?.takeIf { it.isNotBlank() && !isLoading }?.let { src ->
                Text(
                    text = src,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onBackdropMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                isLoading && (lyrics == null || lyrics.isEmpty) -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = palette.onBackdrop)
                    }
                }

                lyrics == null || lyrics.isEmpty -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Lyrics,
                            contentDescription = null,
                            tint = palette.onBackdropVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (activeProvider == LyricsProvider.AUTO) {
                                strings.noLyricsFound
                            } else {
                                "${strings.noLyricsFound} (${activeProvider.label})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onBackdrop,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LyricsProviderChipDropdown(
                                activeProvider = activeProvider,
                                isLoading = isLoading,
                                palette = palette,
                                onSelectProvider = onSelectProvider
                            )
                            if (activeProvider != LyricsProvider.AUTO) {
                                Surface(
                                    onClick = { onSelectProvider(LyricsProvider.AUTO) },
                                    shape = RoundedCornerShape(50),
                                    color = palette.chipSelectedContainer,
                                    contentColor = palette.onBackdrop,
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = strings.actionTryAuto,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.onBackdrop,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                lyrics.hasSyncedLyrics -> {
                    val syncedLines = lyrics.syncedLines
                    val activeIndex = remember(currentPositionMs, syncedLines) {
                        syncedLines.indexOfLast { it.timeMs <= currentPositionMs + 250L }
                            .coerceAtLeast(0)
                    }
                    val listState = rememberLazyListState()
                    val scope = rememberCoroutineScope()

                    var isProgrammaticScroll by remember { mutableStateOf(false) }
                    var isAutoScrollPaused by remember { mutableStateOf(false) }
                    var lastManualScrollTimestamp by remember { mutableLongStateOf(0L) }

                    // Detect user-initiated manual scrolling and pause auto-scroll
                    LaunchedEffect(listState.isScrollInProgress) {
                        if (listState.isScrollInProgress && !isProgrammaticScroll) {
                            isAutoScrollPaused = true
                            lastManualScrollTimestamp = System.currentTimeMillis()
                        } else if (!listState.isScrollInProgress && isAutoScrollPaused) {
                            lastManualScrollTimestamp = System.currentTimeMillis()
                        }
                    }

                    // Resume auto-scroll 5 seconds after manual scrolling stops
                    LaunchedEffect(isAutoScrollPaused, lastManualScrollTimestamp, listState.isScrollInProgress) {
                        if (isAutoScrollPaused && !listState.isScrollInProgress) {
                            delay(5_000L)
                            isAutoScrollPaused = false
                            val scrollTarget = (activeIndex - 2).coerceAtLeast(0)
                            isProgrammaticScroll = true
                            runCatching { listState.animateScrollToItem(scrollTarget) }
                            isProgrammaticScroll = false
                        }
                    }

                    LaunchedEffect(activeIndex) {
                        if (!isAutoScrollPaused && !listState.isScrollInProgress) {
                            val scrollTarget = (activeIndex - 2).coerceAtLeast(0)
                            isProgrammaticScroll = true
                            runCatching { listState.animateScrollToItem(scrollTarget) }
                            isProgrammaticScroll = false
                        }
                    }

                    val lyricShadow = remember(palette.useTextShadow) {
                        if (palette.useTextShadow) {
                            Shadow(
                                color = Color.Black.copy(alpha = 0.65f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 8f
                            )
                        } else {
                            null
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(verticalEdgeFadeModifier),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = 36.dp,
                                bottom = 48.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(
                                items = syncedLines,
                                key = { index, line -> "lyric_${line.timeMs}_$index" }
                            ) { index, line ->
                                val isActive = index == activeIndex
                                val displayLine = line.text.ifBlank { "♪" }
                                Text(
                                    text = displayLine,
                                    fontFamily = InterFontFamily,
                                    fontSize = if (isActive) 21.sp else 15.5.sp,
                                    lineHeight = if (isActive) 29.sp else 23.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) palette.onBackdrop else palette.onBackdropVariant,
                                    style = TextStyle(shadow = lyricShadow),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable {
                                            isAutoScrollPaused = false
                                            onSeekTo(line.timeMs)
                                        }
                                        .padding(vertical = 4.dp)
                                )
                            }

                            lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                                item(key = "lyrics_source_footer") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = src,
                                        style = MaterialTheme.typography.labelSmall.copy(shadow = lyricShadow),
                                        color = palette.onBackdropMuted
                                    )
                                }
                            }
                        }

                        // Floating M3 "Sync" pill when manual scroll has paused auto-scroll
                        if (isAutoScrollPaused) {
                            Surface(
                                onClick = {
                                    isAutoScrollPaused = false
                                    scope.launch {
                                        val scrollTarget = (activeIndex - 2).coerceAtLeast(0)
                                        isProgrammaticScroll = true
                                        runCatching { listState.animateScrollToItem(scrollTarget) }
                                        isProgrammaticScroll = false
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                color = if (palette.isDarkBackdrop) Color.Black.copy(alpha = 0.72f) else palette.chipSelectedContainer,
                                contentColor = palette.onBackdrop,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 12.dp, end = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Lyrics,
                                        contentDescription = strings.actionSyncLyrics,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.actionSyncLyrics,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    val plainLyricShadow = remember(palette.useTextShadow) {
                        if (palette.useTextShadow) {
                            Shadow(
                                color = Color.Black.copy(alpha = 0.65f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 8f
                            )
                        } else {
                            null
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(verticalEdgeFadeModifier),
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = 32.dp,
                            bottom = 44.dp
                        )
                    ) {
                        item(key = "plain_lyrics_body") {
                            Text(
                                text = lyrics.plainLyrics.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    lineHeight = 25.sp,
                                    shadow = plainLyricShadow
                                ),
                                color = palette.onBackdrop.copy(alpha = 0.94f)
                            )
                        }
                        lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                            item(key = "plain_lyrics_footer") {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = src,
                                    style = MaterialTheme.typography.labelSmall.copy(shadow = plainLyricShadow),
                                    color = palette.onBackdropMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Tab 4: Related Content Panel ---

@Composable
private fun RelatedPanel(
    relatedContent: RelatedContent?,
    isLoading: Boolean,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    palette: NowPlayingPalette,
    onTrackClick: (Track, List<Track>) -> Unit,
    onAlbumOrPlaylistClick: (Playlist) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    when {
        isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = palette.onBackdrop)
            }
        }

        relatedContent == null || relatedContent.isEmpty -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.searchNoResults,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackdropVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (relatedContent.tracks.isNotEmpty()) {
                    item(key = "related_tracks_header") {
                        Text(
                            text = strings.tabSongs,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onBackdrop,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 14.dp,
                                bottom = 6.dp
                            )
                        )
                    }
                    items(
                        items = relatedContent.tracks.take(12),
                        key = { "rel_track_${it.videoId}" }
                    ) { item ->
                        TrackListItem(
                            track = item,
                            isCurrentTrack = currentPlayingVideoId == item.videoId,
                            onTrackClick = { clicked ->
                                onTrackClick(clicked, relatedContent.tracks)
                            },
                            onToggleLike = onToggleLike,
                            onToggleDownload = onToggleDownload,
                            downloadProgress = downloadProgressMap[item.videoId]
                        )
                    }
                }

                if (relatedContent.albumsAndPlaylists.isNotEmpty()) {
                    item(key = "related_albums_playlists_section") {
                        Text(
                            text = "${strings.tabAlbums} & ${strings.tabPlaylists}",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onBackdrop,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 18.dp,
                                bottom = 10.dp
                            )
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = relatedContent.albumsAndPlaylists,
                                key = { "rel_pl_${it.playlistId}" }
                            ) { pl ->
                                Column(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .clickable { onAlbumOrPlaylistClick(pl) }
                                ) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = pl.thumbnailUrl,
                                        contentDescription = pl.title,
                                        cornerRadius = 14.dp,
                                        targetSizePx = 512,
                                        placeholderIcon = if (pl.isAlbum) {
                                            MaterialSymbolsRounded.Album
                                        } else {
                                            MaterialSymbolsRounded.QueueMusic
                                        },
                                        modifier = Modifier.size(120.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = pl.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.onBackdrop,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pl.cleanArtistSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onBackdropVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (relatedContent.artists.isNotEmpty()) {
                    item(key = "related_artists_section") {
                        Text(
                            text = strings.tabArtists,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onBackdrop,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 18.dp,
                                bottom = 10.dp
                            )
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(
                                items = relatedContent.artists,
                                key = { "rel_artist_${it.artistId}" }
                            ) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(92.dp)
                                        .clickable { onArtistClick(artist) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = artist.thumbnailUrl,
                                        contentDescription = artist.name,
                                        cornerRadius = 46.dp,
                                        targetSizePx = 512,
                                        placeholderIcon = MaterialSymbolsRounded.Person,
                                        modifier = Modifier.size(92.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.onBackdrop,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Sleep Timer Bottom Sheet ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerBottomSheet(
    remainingMs: Long?,
    isEndOfTrackActive: Boolean,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presetMinutes = listOf(5, 15, 30, 45, 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.menuSleepTimer,
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                if (remainingMs != null || isEndOfTrackActive) {
                    val statusText = if (isEndOfTrackActive) {
                        strings.sleepTimerEndOfTrack
                    } else {
                        formatMillis(remainingMs ?: 0L)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            presetMinutes.forEach { mins ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMinutes(mins) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$mins min",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectEndOfTrack)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.sleepTimerEndOfTrack,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isEndOfTrackActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isEndOfTrackActive) cs.primary else cs.onSurface
                )
            }

            if (remainingMs != null || isEndOfTrackActive) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onCancelTimer)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.sleepTimerOff,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.error
                    )
                }
            }
        }
    }
}

/**
 * Extracts a dark, OLED-friendly ambient color from [bitmap] for the top gradient
 * of the full-screen Now Playing screen, blending smoothly into pure black (#000000).
 */
private fun extractAmbientColor(bitmap: Bitmap?): Color {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
        return Color(0xFF1E1E1E)
    }
    return runCatching {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L

        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 7).coerceAtLeast(1)
        val stepY = (h / 7).coerceAtLeast(1)

        var x = stepX
        while (x < w - stepX) {
            var y = stepY
            while (y < h - stepY) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val maxCh = max(r, max(g, b))
                val minCh = min(r, min(g, b))
                // Favor colorful mid-tone pixels over near-black or washed-out white
                if (maxCh in 30..240) {
                    val weight = if (maxCh - minCh > 25) 3L else 1L
                    rSum += r * weight
                    gSum += g * weight
                    bSum += b * weight
                    count += weight
                }
                y += stepY
            }
            x += stepX
        }

        if (count == 0L) return@runCatching Color(0xFF1E1E1E)

        // Clamp luminance to a subtle, dark-friendly OLED ambient shade (max ~42% brightness)
        val avgR = (rSum / count).toInt()
        val avgG = (gSum / count).toInt()
        val avgB = (bSum / count).toInt()
        val scale = 0.44f
        Color(
            red = (avgR * scale).toInt().coerceIn(18, 115),
            green = (avgG * scale).toInt().coerceIn(18, 115),
            blue = (avgB * scale).toInt().coerceIn(18, 115)
        )
    }.getOrDefault(Color(0xFF1E1E1E))
}

/**
 * Computes average perceptual luminance (0f = pure black, 1f = pure white) of [bitmap]
 * using a fast 8x8 pixel grid so bright album covers automatically receive deeper scrimming
 * and brightness scaling for effortless text and lyrics legibility.
 */
private fun computeBitmapLuminance(bitmap: Bitmap?): Float {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return 0.25f
    return runCatching {
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var lumSum = 0.0
        var peakSum = 0.0
        var count = 0
        var x = stepX / 2
        while (x < w) {
            var y = stepY / 2
            while (y < h) {
                val px = bitmap.getPixel(x, y)
                val r = ((px shr 16) and 0xFF) / 255.0
                val g = ((px shr 8) and 0xFF) / 255.0
                val b = (px and 0xFF) / 255.0
                val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
                lumSum += lum
                if (lum > 0.65) peakSum += (lum - 0.65) * 0.5
                count++
                y += stepY
            }
            x += stepX
        }
        if (count == 0) return@runCatching 0.25f
        val avg = (lumSum / count) + (peakSum / count)
        avg.toFloat().coerceIn(0f, 1f)
    }.getOrDefault(0.25f)
}

private fun formatMillis(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
