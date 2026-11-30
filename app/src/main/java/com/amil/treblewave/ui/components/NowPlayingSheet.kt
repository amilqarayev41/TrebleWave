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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
    onFetchLyrics: (suspend (Track) -> Result<TrackLyrics>)? = null,
    onFetchRelated: (suspend (Track) -> Result<RelatedContent>)? = null,
    onPlayTrackFromRelated: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenArtistFromRelated: (ArtistItem) -> Unit = {},
    onOpenAlbumOrPlaylistFromRelated: (Playlist) -> Unit = {},
    onGoToArtist: ((Track) -> Unit)? = null,
    onGoToAlbum: ((Track) -> Unit)? = null,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    isCurrentTrackLiked: Boolean? = null,
    backgroundStyle: NowPlayingBackgroundStyle = NowPlayingBackgroundStyle.DEFAULT,
    lyricsProvider: LyricsProvider = LyricsProvider.LRCLIB,
    dynamicColorsEnabled: Boolean = true,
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

    val audioOutputState = rememberAudioOutputState(context)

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
    var trackLyrics by remember(track.videoId, lyricsProvider) { mutableStateOf<TrackLyrics?>(null) }
    var isLoadingLyrics by remember(track.videoId, lyricsProvider) { mutableStateOf(false) }
    LaunchedEffect(track.videoId, lyricsProvider) {
        if (onFetchLyrics != null && trackLyrics == null) {
            isLoadingLyrics = true
            trackLyrics = onFetchLyrics(track).getOrNull()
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
                    onDismiss()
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

    // Simple mode ambient gradient or neutral fallback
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
        val base = TrebleWaveColors.Black
        val bottomTint = lerp(base, TrebleWaveColors.Gray20, 0.35f)
        Brush.verticalGradient(
            0.0f to base,
            0.65f to base,
            1.0f to bottomTint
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
            color = TrebleWaveColors.Black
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
                        targetValue = if (selectedTab != NowPlayingTab.PLAYER) 0.20f else 0f,
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 260),
                        label = "now_playing_panel_dim"
                    )

                    // Tone down bright/white covers while keeping colors rich & saturated
                    val brightnessScale = (0.90f - (animatedLuminance - 0.28f).coerceAtLeast(0f) * 0.52f)
                        .coerceIn(0.48f, 0.90f)
                    val colorFilter = remember(brightnessScale) {
                        val saturationMatrix = ColorMatrix().apply { setToSaturation(1.16f) }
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
                                Modifier.blur(22.dp)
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
                                        scaleX = 1.20f
                                        scaleY = 1.20f
                                    }
                                    .then(blurMod)
                            )
                        }
                    }

                    // Adaptive readability scrim: automatically deepens on bright album covers
                    // and adds extra contrast when Lyrics / Queue / Related panels are open
                    val topAlpha = (0.42f + animatedLuminance * 0.34f + panelDimExtra).coerceIn(0.42f, 0.86f)
                    val midAlpha = (0.50f + animatedLuminance * 0.32f + panelDimExtra).coerceIn(0.50f, 0.88f)
                    val lowerAlpha = (0.64f + animatedLuminance * 0.24f + panelDimExtra * 0.7f).coerceIn(0.64f, 0.92f)
                    val bottomAlpha = (0.76f + animatedLuminance * 0.16f + panelDimExtra * 0.5f).coerceIn(0.76f, 0.94f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = topAlpha),
                                    0.42f to Color.Black.copy(alpha = midAlpha),
                                    0.76f to Color.Black.copy(alpha = lowerAlpha),
                                    1.0f to Color.Black.copy(alpha = bottomAlpha)
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Compact mini header shown ONLY when viewing Lyrics, Up Next, or Related panels
                    if (selectedTab != NowPlayingTab.PLAYER) {
                        CompactPlayingHeader(
                            track = track,
                            isPlaying = playerState.isPlaying,
                            isBuffering = playerState.isBuffering,
                            onClickHeader = { selectedTab = NowPlayingTab.PLAYER },
                            onTogglePlayPause = onTogglePlayPause,
                            onOpenTrackMenu = { showTrackOptionsSheet = true },
                            onDragDownDelta = ::onSheetVerticalDragDelta,
                            onDragDownRelease = ::onSheetVerticalDragRelease
                        )
                        if (selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED) {
                            QueueRelatedTabSwitcher(
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it }
                            )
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
                                            onDismiss()
                                            goToArtist(track)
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
                                    onSeekTo = onSeekTo
                                )
                            }

                            NowPlayingTab.RELATED -> {
                                RelatedPanel(
                                    relatedContent = relatedContent,
                                    isLoading = isLoadingRelated,
                                    currentPlayingVideoId = track.videoId,
                                    downloadProgressMap = downloadProgressMap,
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

                // Bottom 3-Icon Action Row: Lyrics | Audio Output Device | Queue/Related
                NowPlayingBottomActionBar(
                    selectedTab = selectedTab,
                    audioOutputState = audioOutputState,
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
                cornerRadius = 8.dp,
                targetSizePx = 512,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.cleanArtist,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onTogglePlayPause) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = TrebleWaveColors.White
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) MaterialSymbolsRounded.Pause else MaterialSymbolsRounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = TrebleWaveColors.White,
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
                    tint = TrebleWaveColors.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    }
}

@Composable
private fun QueueRelatedTabSwitcher(
    selectedTab: NowPlayingTab,
    onSelectTab: (NowPlayingTab) -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(3.dp),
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
                    .background(if (isSelected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelectTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) TrebleWaveColors.White else Color.White.copy(alpha = 0.65f),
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
    onSheetDragDownDelta: (Float) -> Unit,
    onSheetDragDownRelease: (Float) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    var artworkSwipeOffsetPx by remember(track.videoId) { mutableFloatStateOf(0f) }
    var artworkDragAxis by remember(track.videoId) { mutableStateOf(ArtworkDragAxis.NONE) }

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
            .padding(horizontal = 24.dp)
    ) {
        val horizontalAvailable = maxWidth
        // Keep artwork large & square on standard phones while scaling gracefully on compact screens
        val artworkSize = minOf(
            horizontalAvailable,
            (maxHeight - 310.dp).coerceAtLeast(210.dp)
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            // 1. Large Rounded Square Album Art (Horizontal Skip + 1:1 Vertical Minimize)
            Box(
                modifier = Modifier
                    .size(artworkSize)
                    .aspectRatio(1f)
                    .offset { IntOffset((artworkSwipeOffsetPx * 0.35f).roundToInt(), 0) }
                    .pointerInput(track.videoId) {
                        val velocityTracker = VelocityTracker()
                        detectDragGestures(
                            onDragStart = {
                                artworkDragAxis = ArtworkDragAxis.NONE
                                artworkSwipeOffsetPx = 0f
                                velocityTracker.resetTracking()
                            },
                            onDragCancel = {
                                if (artworkDragAxis == ArtworkDragAxis.VERTICAL) {
                                    onSheetDragDownRelease(0f)
                                }
                                artworkDragAxis = ArtworkDragAxis.NONE
                                artworkSwipeOffsetPx = 0f
                                velocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                when (artworkDragAxis) {
                                    ArtworkDragAxis.HORIZONTAL -> {
                                        when {
                                            artworkSwipeOffsetPx < -110f -> onSkipNext()
                                            artworkSwipeOffsetPx > 110f -> onSkipPrevious()
                                        }
                                    }
                                    ArtworkDragAxis.VERTICAL -> {
                                        val vy = velocityTracker.calculateVelocity().y
                                        onSheetDragDownRelease(vy)
                                    }
                                    ArtworkDragAxis.NONE -> Unit
                                }
                                artworkDragAxis = ArtworkDragAxis.NONE
                                artworkSwipeOffsetPx = 0f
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
                                        artworkSwipeOffsetPx += dragAmount.x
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
            ) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 20.dp,
                    targetSizePx = 1080,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // 2. Title + Artist (left) and Heart + ⋮ Menu (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = track.title,
                        fontFamily = InterFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = if (onGoToArtist != null && !track.cleanArtist.equals("Unknown Artist", ignoreCase = true)) {
                            Modifier.clickable(onClick = onGoToArtist)
                        } else {
                            Modifier
                        }
                    ) {
                        if (track.isExplicit) {
                            ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                        }
                        Text(
                            text = track.cleanArtist,
                            fontFamily = InterFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val likeInteractionSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onToggleLike,
                    interactionSource = likeInteractionSource,
                    modifier = Modifier
                        .size(40.dp)
                        .pressScale(
                            interactionSource = likeInteractionSource,
                            pressedScale = 0.88f
                        )
                ) {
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
                            tint = TrebleWaveColors.White,
                            modifier = Modifier
                                .size(26.dp)
                                .graphicsLayer {
                                    val s = likeScale.value
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                    }
                }

                val menuInteractionSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onOpenTrackMenu,
                    interactionSource = menuInteractionSource,
                    modifier = Modifier
                        .size(34.dp)
                        .pressScale(
                            interactionSource = menuInteractionSource,
                            pressedScale = 0.90f
                        )
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.MoreVert,
                        contentDescription = "Track options",
                        tint = TrebleWaveColors.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 3. Interactive "Lyrics preview >" Row with soft fade in-out transition & high contrast
            val subtleTextShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.65f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 6f
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(onClick = onOpenLyrics)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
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
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.94f),
                        style = TextStyle(shadow = subtleTextShadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                    contentDescription = "Open lyrics",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4. Chunky Pill-Shaped Progress Bar (No Circle Thumb) + Timestamps
            PillSeekBar(
                positionMs = displayPositionMs,
                durationMs = durationMs,
                onDragPositionMs = onSliderDragChange,
                onDragFinished = onSliderDragFinished,
                onTapSeekMs = onSeekDirect
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMillis(displayPositionMs),
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    style = TextStyle(shadow = subtleTextShadow)
                )
                Text(
                    text = formatMillis(durationMs),
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    style = TextStyle(shadow = subtleTextShadow)
                )
            }

            Spacer(modifier = Modifier.weight(0.9f))

            // 5. Three Large Minimalist Borderless White Transport Controls with tactile pressScale
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val prevInteractionSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onSkipPrevious,
                    interactionSource = prevInteractionSource,
                    modifier = Modifier
                        .size(64.dp)
                        .pressScale(
                            interactionSource = prevInteractionSource,
                            pressedScale = 0.90f
                        )
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.FastRewind,
                        contentDescription = "Previous",
                        tint = TrebleWaveColors.White,
                        modifier = Modifier.size(50.dp)
                    )
                }

                val playInteractionSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onTogglePlayPause,
                    interactionSource = playInteractionSource,
                    modifier = Modifier
                        .size(72.dp)
                        .pressScale(
                            interactionSource = playInteractionSource,
                            pressedScale = 0.90f
                        )
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(36.dp),
                            color = TrebleWaveColors.White,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeWidth = 3.dp
                        )
                    } else {
                        AnimatedContent(
                            targetState = playerState.isPlaying,
                            transitionSpec = {
                                val dur = if (reducedMotion) 0 else 150
                                (fadeIn(tween(dur)) + scaleIn(initialScale = 0.80f, animationSpec = tween(dur)))
                                    .togetherWith(
                                        fadeOut(tween(dur)) + scaleOut(targetScale = 0.80f, animationSpec = tween(dur))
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
                                tint = TrebleWaveColors.White,
                                modifier = Modifier.size(58.dp)
                            )
                        }
                    }
                }

                val nextInteractionSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onSkipNext,
                    enabled = playerState.hasNext,
                    interactionSource = nextInteractionSource,
                    modifier = Modifier
                        .size(64.dp)
                        .pressScale(
                            interactionSource = nextInteractionSource,
                            pressedScale = 0.90f,
                            enabled = playerState.hasNext
                        )
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.FastForward,
                        contentDescription = "Next",
                        tint = if (playerState.hasNext) {
                            TrebleWaveColors.White
                        } else {
                            Color.White.copy(alpha = 0.36f)
                        },
                        modifier = Modifier.size(50.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.75f))
        }
    }
}

@Composable
private fun PillSeekBar(
    positionMs: Long,
    durationMs: Long,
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
        targetValue = if (isScrubbing) 11.dp else 9.dp,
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
            .height(28.dp)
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
                .background(Color.White.copy(alpha = 0.24f))
        ) {
            // Active white full-pill progress fill
            if (filledWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(filledWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(TrebleWaveColors.White)
                )
            }
        }
    }
}

@Composable
private fun NowPlayingBottomActionBar(
    selectedTab: NowPlayingTab,
    audioOutputState: AudioOutputState,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleQueue: () -> Unit
) {
    val isLyricsActive = selectedTab == NowPlayingTab.LYRICS
    val isQueueActive = selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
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
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = MaterialSymbolsRounded.LyricsFilled,
                contentDescription = "Lyrics",
                tint = if (isLyricsActive) TrebleWaveColors.White else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(24.dp)
            )
            if (isLyricsActive) {
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(TrebleWaveColors.White, CircleShape)
                )
            }
        }

        // Center: Active Audio Output Device (icon + device name underneath)
        Column(
            modifier = Modifier
                .weight(1.2f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenAudioOutput
                )
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = audioOutputState.activeIcon,
                contentDescription = audioOutputState.activeLabel,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = audioOutputState.activeLabel,
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.45f),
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
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = MaterialSymbolsRounded.FormatListBulleted,
                contentDescription = "Up Next queue",
                tint = if (isQueueActive) TrebleWaveColors.White else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(24.dp)
            )
            if (isQueueActive) {
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(TrebleWaveColors.White, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun rememberAudioOutputState(context: Context): AudioOutputState {
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var state by remember(audioManager) {
        mutableStateOf(queryAudioOutputState(audioManager))
    }

    DisposableEffect(audioManager) {
        if (audioManager == null) {
            onDispose { }
        } else {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    state = queryAudioOutputState(audioManager)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    state = queryAudioOutputState(audioManager)
                }
            }
            audioManager.registerAudioDeviceCallback(callback, null)
            state = queryAudioOutputState(audioManager)
            onDispose {
                audioManager.unregisterAudioDeviceCallback(callback)
            }
        }
    }

    return state
}

private fun queryAudioOutputState(audioManager: AudioManager?): AudioOutputState {
    if (audioManager == null) {
        return AudioOutputState(
            activeLabel = "Phone speaker",
            activeIcon = MaterialSymbolsRounded.Speaker,
            devices = listOf(
                AudioOutputDeviceUi(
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

    val activeIcon: ImageVector
    val activeLabel: String
    when {
        btDevice != null -> {
            activeIcon = MaterialSymbolsRounded.Earbuds
            val name = btDevice.productName?.toString()?.trim().orEmpty()
            activeLabel = if (name.isNotBlank() && !name.equals(Build.MODEL, ignoreCase = true)) {
                name
            } else {
                "Your earbuds"
            }
        }
        wiredDevice != null -> {
            activeIcon = MaterialSymbolsRounded.Headphones
            val name = wiredDevice.productName?.toString()?.trim().orEmpty()
            activeLabel = if (name.isNotBlank() && !name.equals(Build.MODEL, ignoreCase = true)) {
                name
            } else {
                "Headphones"
            }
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
                    label = activeLabel,
                    subtitle = "Bluetooth audio",
                    icon = MaterialSymbolsRounded.Earbuds,
                    isActive = true
                )
            )
        }
        if (wiredDevice != null) {
            val wiredName = wiredDevice.productName?.toString()?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals(Build.MODEL, ignoreCase = true) }
                ?: "Headphones"
            add(
                AudioOutputDeviceUi(
                    label = wiredName,
                    subtitle = "Wired audio",
                    icon = MaterialSymbolsRounded.Headphones,
                    isActive = btDevice == null
                )
            )
        }
        add(
            AudioOutputDeviceUi(
                label = "Phone speaker",
                subtitle = "Built-in speaker",
                icon = MaterialSymbolsRounded.Speaker,
                isActive = btDevice == null && wiredDevice == null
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
    onOpenSystemAudioSettings: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TrebleWaveColors.Gray20,
        contentColor = TrebleWaveColors.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "Audio Output",
                fontFamily = InterFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TrebleWaveColors.White,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )

            HorizontalDivider(color = TrebleWaveColors.Gray40)

            outputState.devices.forEach { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = device.icon,
                        contentDescription = null,
                        tint = if (device.isActive) TrebleWaveColors.White else TrebleWaveColors.Gray80,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.label,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = if (device.isActive) FontWeight.Bold else FontWeight.Normal,
                            color = TrebleWaveColors.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.subtitle,
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = TrebleWaveColors.Gray80
                        )
                    }
                    if (device.isActive) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Check,
                            contentDescription = "Active output",
                            tint = TrebleWaveColors.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = TrebleWaveColors.Gray40)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSystemAudioSettings)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Earbuds,
                    contentDescription = null,
                    tint = TrebleWaveColors.White,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Bluetooth & audio devices",
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = TrebleWaveColors.White,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TrebleWaveColors.Gray80,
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
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    val rowHeightPx = with(LocalDensity.current) { 62.dp.toPx() }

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
                    text = if (queue.size == 1) "Up Next • 1 song" else "Up Next • ${queue.size} songs",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.65f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Shuffle,
                                contentDescription = "Toggle shuffle",
                                tint = if (shuffleEnabled) TrebleWaveColors.White else Color.White.copy(alpha = 0.50f),
                                modifier = Modifier.size(20.dp)
                            )
                            if (shuffleEnabled) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(3.5.dp)
                                        .background(TrebleWaveColors.White, CircleShape)
                                )
                            }
                        }
                    }

                    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
                    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        MaterialSymbolsRounded.RepeatOne
                    } else {
                        MaterialSymbolsRounded.Repeat
                    }
                    IconButton(
                        onClick = onCycleRepeatMode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = repeatIcon,
                                contentDescription = "Cycle repeat mode",
                                tint = if (isRepeatActive) TrebleWaveColors.White else Color.White.copy(alpha = 0.50f),
                                modifier = Modifier.size(20.dp)
                            )
                            if (isRepeatActive) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(3.5.dp)
                                        .background(TrebleWaveColors.White, CircleShape)
                                )
                            }
                        }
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
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (autoplayEnabled) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onToggleAutoplay)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Radio,
                        contentDescription = "Autoplay",
                        tint = TrebleWaveColors.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (autoplayEnabled) "Autoplay: ON" else "Autoplay: OFF",
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (autoplayEnabled) FontWeight.Bold else FontWeight.Normal,
                        color = TrebleWaveColors.White
                    )
                    if (isFetchingRadio) {
                        Spacer(modifier = Modifier.width(6.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = TrebleWaveColors.White
                        )
                    }
                }

                if (queue.size > 1) {
                    Row(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable(onClick = onClearQueue)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.ClearAll,
                            contentDescription = "Clear Queue",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Clear Queue",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = TrebleWaveColors.White
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        if (queueEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Queue is empty",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = TrebleWaveColors.Gray80
                )
            }
        } else {
            LazyColumn(
                state = listState,
                userScrollEnabled = draggedStableKey == null,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(if (reducedMotion) 0 else 160),
                                placementSpec = if (isBeingDragged) null else TrebleMotion.spatialFast(reducedMotion),
                                fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                            )
                            .zIndex(if (isBeingDragged) 4f else 0f)
                            .graphicsLayer {
                                translationX = swipeX
                                translationY = if (isBeingDragged) dragVisualOffsetY else 0f
                                scaleX = if (isBeingDragged) 1.02f else 1f
                                scaleY = if (isBeingDragged) 1.02f else 1f
                            }
                            .background(
                                when {
                                    isBeingDragged -> Color(0xFF2C2C2C)
                                    isCurrent -> TrebleWaveColors.Gray20.copy(alpha = 0.85f)
                                    else -> Color.Transparent
                                }
                            )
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
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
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
                                tint = if (isBeingDragged) TrebleWaveColors.White else TrebleWaveColors.Gray80,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        ArtworkImage(
                            videoId = item.videoId,
                            thumbnailUrl = item.thumbnailUrl,
                            contentDescription = item.title,
                            cornerRadius = 8.dp,
                            targetSizePx = 512,
                            modifier = Modifier.size(44.dp)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isCurrent) {
                                    AnimatedEqualizerBars(
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                                Text(
                                    text = item.title,
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = TrebleWaveColors.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (item.isExplicit) {
                                    ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                                }
                                Text(
                                    text = item.cleanArtist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    color = TrebleWaveColors.Gray80,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { onRemoveQueueItem(latestIndex) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Close,
                                contentDescription = "Remove from queue",
                                tint = TrebleWaveColors.Gray80,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- Tab 3: Lyrics Panel (Time-Synced LRC Auto-Scroll with 5s Manual Scroll Pause + Static Fallback) ---

@Composable
private fun LyricsPanel(
    lyrics: TrackLyrics?,
    isLoading: Boolean,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit
) {
    when {
        isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TrebleWaveColors.White)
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
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No lyrics available for this song",
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Lyrics will appear here automatically when available.",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = TrebleWaveColors.Gray80,
                    textAlign = TextAlign.Center
                )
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

            val lyricShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.65f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 34.dp,
                        bottom = 36.dp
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
                            fontSize = if (isActive) 21.sp else 16.sp,
                            lineHeight = if (isActive) 29.sp else 24.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) Color.White else Color.White.copy(alpha = 0.68f),
                            style = TextStyle(shadow = lyricShadow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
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
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.68f),
                                style = TextStyle(shadow = lyricShadow)
                            )
                        }
                    }
                }

                // Subtle top fade below the sticky CompactPlayingHeader
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.60f),
                                1.0f to Color.Transparent
                            )
                        )
                )

                // Floating "Sync" pill when manual scroll has paused auto-scroll
                if (isAutoScrollPaused) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 12.dp, end = 16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .clickable {
                                isAutoScrollPaused = false
                                scope.launch {
                                    val scrollTarget = (activeIndex - 2).coerceAtLeast(0)
                                    isProgrammaticScroll = true
                                    runCatching { listState.animateScrollToItem(scrollTarget) }
                                    isProgrammaticScroll = false
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Lyrics,
                            contentDescription = "Re-sync lyrics",
                            tint = TrebleWaveColors.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sync",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White
                        )
                    }
                }
            }
        }

        else -> {
            val plainLyricShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.65f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 26.dp)
            ) {
                item(key = "plain_lyrics_body") {
                    Text(
                        text = lyrics.plainLyrics.orEmpty(),
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        color = Color.White.copy(alpha = 0.94f),
                        style = TextStyle(shadow = plainLyricShadow)
                    )
                }
                lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                    item(key = "plain_lyrics_footer") {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = src,
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.68f),
                            style = TextStyle(shadow = plainLyricShadow)
                        )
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
    onTrackClick: (Track, List<Track>) -> Unit,
    onAlbumOrPlaylistClick: (Playlist) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    when {
        isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TrebleWaveColors.White)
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
                    text = "No related tracks found.",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = TrebleWaveColors.Gray80,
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
                            text = "Similar songs",
                            fontFamily = InterFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White,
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
                            text = "Related albums & playlists",
                            fontFamily = InterFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 18.dp,
                                bottom = 10.dp
                            )
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                items = relatedContent.albumsAndPlaylists,
                                key = { "rel_pl_${it.playlistId}" }
                            ) { pl ->
                                Column(
                                    modifier = Modifier
                                        .width(116.dp)
                                        .clickable { onAlbumOrPlaylistClick(pl) }
                                ) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = pl.thumbnailUrl,
                                        contentDescription = pl.title,
                                        cornerRadius = 12.dp,
                                        targetSizePx = 512,
                                        placeholderIcon = if (pl.isAlbum) {
                                            MaterialSymbolsRounded.Album
                                        } else {
                                            MaterialSymbolsRounded.QueueMusic
                                        },
                                        modifier = Modifier.size(116.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = pl.title,
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrebleWaveColors.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pl.cleanArtistSubtitle,
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        color = TrebleWaveColors.Gray80,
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
                            text = "Similar artists",
                            fontFamily = InterFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White,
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
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrebleWaveColors.White,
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presetMinutes = listOf(5, 15, 30, 45, 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TrebleWaveColors.Gray20,
        contentColor = TrebleWaveColors.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sleep Timer",
                    fontFamily = InterFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White
                )
                if (remainingMs != null || isEndOfTrackActive) {
                    val statusText = if (isEndOfTrackActive) {
                        "Active: End of song"
                    } else {
                        "Active: ${formatMillis(remainingMs ?: 0L)}"
                    }
                    Text(
                        text = statusText,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = TrebleWaveColors.Gray80
                    )
                }
            }

            HorizontalDivider(color = TrebleWaveColors.Gray40)

            presetMinutes.forEach { mins ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMinutes(mins) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$mins minutes",
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        color = TrebleWaveColors.White
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectEndOfTrack)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "End of current track",
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = if (isEndOfTrackActive) FontWeight.Bold else FontWeight.Normal,
                    color = TrebleWaveColors.White
                )
            }

            if (remainingMs != null || isEndOfTrackActive) {
                HorizontalDivider(color = TrebleWaveColors.Gray40)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onCancelTimer)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Turn off sleep timer",
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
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
