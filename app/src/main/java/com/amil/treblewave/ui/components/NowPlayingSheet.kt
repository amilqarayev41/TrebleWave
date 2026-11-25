package com.amil.treblewave.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.RelatedContent
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.model.TrackLyrics
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class NowPlayingTab(val label: String) {
    PLAYER("Player"),
    UP_NEXT("Up Next"),
    LYRICS("Lyrics"),
    RELATED("Related");

    companion object {
        val BOTTOM_BAR_TABS = listOf(UP_NEXT, LYRICS, RELATED)
    }
}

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
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val track = playerState.currentTrack ?: return
    val artworkLoader = LocalArtworkLoader.current
    val actionHandler = LocalTrackActionHandler.current
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState

    var selectedTab by remember { mutableStateOf(NowPlayingTab.PLAYER) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showTrackOptionsSheet by remember { mutableStateOf(false) }

    var isDraggingSlider by remember(track.videoId) { mutableStateOf(false) }
    var sliderPositionMs by remember(track.videoId) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(track.videoId) { mutableStateOf<Long?>(null) }

    // Extract ambient gradient color from current track's album art
    var rawAmbientColor by remember(track.videoId) {
        mutableStateOf(
            extractAmbientColor(
                artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 512)
            )
        )
    }
    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader) {
        val cached = artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 512)
        if (cached != null) {
            rawAmbientColor = extractAmbientColor(cached)
        } else if (artworkLoader != null) {
            val loaded = artworkLoader.loadBitmapForTrack(track.videoId, track.thumbnailUrl, 512)
            rawAmbientColor = extractAmbientColor(loaded)
        }
    }
    val animatedAmbientColor by animateColorAsState(
        targetValue = rawAmbientColor,
        animationSpec = tween(durationMillis = 550),
        label = "AmbientCoverColor"
    )

    // Lyrics state for current track
    var trackLyrics by remember(track.videoId) { mutableStateOf<TrackLyrics?>(null) }
    var isLoadingLyrics by remember(track.videoId) { mutableStateOf(false) }
    LaunchedEffect(track.videoId, selectedTab) {
        if (selectedTab == NowPlayingTab.LYRICS && trackLyrics == null && onFetchLyrics != null) {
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
            onGoToArtist = actionHandler?.let { handler ->
                {
                    showTrackOptionsSheet = false
                    onDismiss()
                    handler.onGoToArtist(track)
                }
            },
            onGoToAlbum = actionHandler?.let { handler ->
                {
                    showTrackOptionsSheet = false
                    onDismiss()
                    handler.onGoToAlbum(track)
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

    BackHandler {
        if (selectedTab != NowPlayingTab.PLAYER) {
            selectedTab = NowPlayingTab.PLAYER
        } else {
            onDismiss()
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        0.0f to animatedAmbientColor,
        0.52f to TrebleWaveColors.Black,
        1.0f to TrebleWaveColors.Black
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
    ) {
        val density = LocalDensity.current
        val maxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val dismissThresholdPx = with(density) { 120.dp.toPx() }
        val dragFraction = (sheetDragOffsetY.value / maxHeightPx).coerceIn(0f, 1f)
        val cornerRadiusDp = (dragFraction * 28f).dp

        fun onSheetVerticalDragDelta(deltaY: Float) {
            sheetScope.launch {
                val next = (sheetDragOffsetY.value + deltaY).coerceAtLeast(0f)
                sheetDragOffsetY.snapTo(next)
            }
        }

        fun onSheetVerticalDragRelease() {
            sheetScope.launch {
                if (sheetDragOffsetY.value >= dismissThresholdPx) {
                    sheetDragOffsetY.animateTo(
                        targetValue = maxHeightPx,
                        animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
                    )
                    onDismiss()
                } else {
                    sheetDragOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = sheetDragOffsetY.value
                }
                .clip(RoundedCornerShape(topStart = cornerRadiusDp, topEnd = cornerRadiusDp)),
            color = TrebleWaveColors.Black
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundBrush)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // 1. Clean Top Bar: Collapse button on left, ⋮ Options Menu on right (no "NOW PLAYING" text, Sleep timer inside ⋮ menu)
                NowPlayingTopBar(
                    onCollapse = onDismiss,
                    onOpenTrackMenu = { showTrackOptionsSheet = true },
                    onDragDownDelta = ::onSheetVerticalDragDelta,
                    onDragDownRelease = ::onSheetVerticalDragRelease
                )

                // Compact mini track header when viewing Up Next, Lyrics, or Related tabs
                if (selectedTab != NowPlayingTab.PLAYER) {
                    CompactPlayingHeader(
                        track = track,
                        isPlaying = playerState.isPlaying,
                        isBuffering = playerState.isBuffering,
                        onClickHeader = { selectedTab = NowPlayingTab.PLAYER },
                        onTogglePlayPause = onTogglePlayPause,
                        onDragDownDelta = ::onSheetVerticalDragDelta,
                        onDragDownRelease = ::onSheetVerticalDragRelease
                    )
                }

                // 2. Main Body Area (Player / Up Next / Lyrics / Related)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedTab) {
                        NowPlayingTab.PLAYER -> {
                            FullPlayerMainContent(
                                track = track,
                                playerState = playerState,
                                displayPositionMs = displayPositionMs,
                                durationMs = durationMs,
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
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipPrevious = onSkipPrevious,
                                onSkipNext = onSkipNext,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeatMode = onCycleRepeatMode,
                                onToggleLike = { onToggleLike(track) },
                                onGoToArtist = actionHandler?.let { handler ->
                                    {
                                        onDismiss()
                                        handler.onGoToArtist(track)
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
                                autoplayEnabled = playerState.autoplayEnabled,
                                isFetchingRadio = playerState.isFetchingRadio,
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

                // 3. Bottom Tab Selector (Up Next | Lyrics | Related — tapping active tab again returns to Player)
                NowPlayingBottomTabBar(
                    selectedTab = selectedTab,
                    onToggleTab = { clickedTab ->
                        selectedTab = if (selectedTab == clickedTab) {
                            NowPlayingTab.PLAYER
                        } else {
                            clickedTab
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun NowPlayingTopBar(
    onCollapse: () -> Unit,
    onOpenTrackMenu: () -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragCancel = { onDragDownRelease() },
                    onDragEnd = { onDragDownRelease() },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        onDragDownDelta(dragAmount)
                    }
                )
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onCollapse) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Collapse player",
                tint = TrebleWaveColors.White,
                modifier = Modifier.size(30.dp)
            )
        }

        // Subtle drag-down handle pill (no redundant "NOW PLAYING" text)
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(TrebleWaveColors.Gray40)
        )

        IconButton(onClick = onOpenTrackMenu) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options",
                tint = TrebleWaveColors.White,
                modifier = Modifier.size(24.dp)
            )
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
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(track.videoId) {
                    detectVerticalDragGestures(
                        onDragCancel = { onDragDownRelease() },
                        onDragEnd = { onDragDownRelease() },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            onDragDownDelta(dragAmount)
                        }
                    )
                }
                .clickable(onClick = onClickHeader)
                .padding(horizontal = 16.dp, vertical = 8.dp),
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
                    color = TrebleWaveColors.Gray80,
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
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = TrebleWaveColors.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = TrebleWaveColors.Gray20)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullPlayerMainContent(
    track: Track,
    playerState: PlayerUiState,
    displayPositionMs: Long,
    durationMs: Long,
    onSliderDragChange: (Float) -> Unit,
    onSliderDragFinished: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleLike: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onSheetDragDownDelta: (Float) -> Unit,
    onSheetDragDownRelease: () -> Unit
) {
    var artworkSwipeOffsetPx by remember(track.videoId) { mutableFloatStateOf(0f) }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(track.videoId) {
                detectVerticalDragGestures(
                    onDragCancel = { onSheetDragDownRelease() },
                    onDragEnd = { onSheetDragDownRelease() },
                    onVerticalDrag = { change, dragAmount ->
                        if (scrollState.value == 0 && dragAmount > 0f) {
                            change.consume()
                            onSheetDragDownDelta(dragAmount)
                        } else if (scrollState.value == 0 && dragAmount < 0f) {
                            onSheetDragDownDelta(dragAmount)
                        }
                    }
                )
            }
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Album Art with Horizontal Swipe Gestures (Previous/Next) and Vertical Swipe Down (Minimize)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1f)
                .offset { IntOffset((artworkSwipeOffsetPx * 0.35f).roundToInt(), 0) }
                .pointerInput(track.videoId) {
                    detectHorizontalDragGestures(
                        onDragStart = { artworkSwipeOffsetPx = 0f },
                        onDragCancel = { artworkSwipeOffsetPx = 0f },
                        onDragEnd = {
                            when {
                                artworkSwipeOffsetPx < -110f -> onSkipNext()
                                artworkSwipeOffsetPx > 110f -> onSkipPrevious()
                            }
                            artworkSwipeOffsetPx = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            artworkSwipeOffsetPx += dragAmount
                        }
                    )
                }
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

        Spacer(modifier = Modifier.height(22.dp))

        // Track Title + Artist Name ONLY (no album name) + Like button ONLY (Radio & Download live in ⋮ menu)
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
                    maxLines = 2,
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
                        fontSize = 15.sp,
                        color = TrebleWaveColors.Gray80,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (track.isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                    tint = if (track.isLiked) TrebleWaveColors.White else TrebleWaveColors.Gray80,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Seekbar & Timestamps
        Column(modifier = Modifier.fillMaxWidth()) {
            val safeDuration = durationMs.coerceAtLeast(1L)
            val sliderColors = SliderDefaults.colors(
                thumbColor = TrebleWaveColors.White,
                activeTrackColor = TrebleWaveColors.White,
                inactiveTrackColor = TrebleWaveColors.Gray40
            )

            Slider(
                value = displayPositionMs.toFloat().coerceIn(0f, safeDuration.toFloat()),
                onValueChange = onSliderDragChange,
                onValueChangeFinished = onSliderDragFinished,
                valueRange = 0f..safeDuration.toFloat(),
                enabled = durationMs > 0L,
                colors = sliderColors,
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(TrebleWaveColors.White, CircleShape)
                    )
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = sliderColors,
                        thumbTrackGapSize = 0.dp,
                        drawStopIndicator = null,
                        modifier = Modifier.height(4.dp)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMillis(displayPositionMs),
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = TrebleWaveColors.Gray80
                )
                Text(
                    text = formatMillis(durationMs),
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = TrebleWaveColors.Gray80
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transport Controls: Shuffle | Previous | Play/Pause | Next | Repeat (Off / All / One)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.size(44.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Toggle shuffle",
                        tint = if (playerState.shuffleEnabled) {
                            TrebleWaveColors.White
                        } else {
                            TrebleWaveColors.Gray80
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    if (playerState.shuffleEnabled) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(TrebleWaveColors.White, CircleShape)
                        )
                    }
                }
            }

            IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = TrebleWaveColors.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            FilledIconButton(
                onClick = onTogglePlayPause,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = TrebleWaveColors.White,
                    contentColor = Color.Black
                ),
                modifier = Modifier.size(68.dp)
            ) {
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color.Black,
                        trackColor = Color.Black.copy(alpha = 0.16f),
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        imageVector = if (playerState.isPlaying) {
                            Icons.Rounded.Pause
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            IconButton(
                onClick = onSkipNext,
                enabled = playerState.hasNext,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = if (playerState.hasNext) {
                        TrebleWaveColors.White
                    } else {
                        TrebleWaveColors.Gray80
                    },
                    modifier = Modifier.size(36.dp)
                )
            }

            val isRepeatActive = playerState.repeatMode != Player.REPEAT_MODE_OFF
            val repeatIcon = if (playerState.repeatMode == Player.REPEAT_MODE_ONE) {
                Icons.Rounded.RepeatOne
            } else {
                Icons.Rounded.Repeat
            }
            IconButton(
                onClick = onCycleRepeatMode,
                modifier = Modifier.size(44.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Cycle repeat mode",
                        tint = if (isRepeatActive) {
                            TrebleWaveColors.White
                        } else {
                            TrebleWaveColors.Gray80
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    if (isRepeatActive) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(TrebleWaveColors.White, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingBottomTabBar(
    selectedTab: NowPlayingTab,
    onToggleTab: (NowPlayingTab) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(50))
                .background(TrebleWaveColors.Gray20)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NowPlayingTab.BOTTOM_BAR_TABS.forEach { tab ->
                val isSelected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isSelected) TrebleWaveColors.Gray40 else Color.Transparent)
                        .clickable { onToggleTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) TrebleWaveColors.White else TrebleWaveColors.Gray80,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
    autoplayEnabled: Boolean,
    isFetchingRadio: Boolean,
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
        // Queue Count + Controls Header: Queue count, Autoplay toggle, Clear Queue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (queue.size == 1) "Up Next • 1 song" else "Up Next • ${queue.size} songs",
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = TrebleWaveColors.Gray80
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (autoplayEnabled) TrebleWaveColors.Gray40 else TrebleWaveColors.Gray20)
                        .clickable(onClick = onToggleAutoplay)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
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
                            .background(TrebleWaveColors.Gray20)
                            .clickable(onClick = onClearQueue)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ClearAll,
                            contentDescription = "Clear Queue",
                            tint = TrebleWaveColors.Gray80,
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

        HorizontalDivider(color = TrebleWaveColors.Gray20)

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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                                imageVector = Icons.Rounded.DragHandle,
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
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Now playing",
                                        tint = TrebleWaveColors.White,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .padding(end = 4.dp)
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
                                imageVector = Icons.Rounded.Close,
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
                    imageVector = Icons.Rounded.Lyrics,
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
                            fontSize = if (isActive) 20.sp else 16.sp,
                            lineHeight = if (isActive) 28.sp else 24.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = if (isActive) TrebleWaveColors.White else TrebleWaveColors.Gray80,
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
                                color = TrebleWaveColors.Gray80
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
                                0.0f to TrebleWaveColors.Black.copy(alpha = 0.72f),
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
                            .background(TrebleWaveColors.Gray40)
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
                            imageVector = Icons.Rounded.Lyrics,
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
                        color = TrebleWaveColors.White
                    )
                }
                lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                    item(key = "plain_lyrics_footer") {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = src,
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = TrebleWaveColors.Gray80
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
                                            Icons.Rounded.Album
                                        } else {
                                            Icons.AutoMirrored.Rounded.QueueMusic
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
                                        placeholderIcon = Icons.Rounded.Person,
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

private fun formatMillis(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
