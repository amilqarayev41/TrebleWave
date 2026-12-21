package com.amil.treblewave.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class NowPlayingTab {
    PLAYER,
    UP_NEXT,
    LYRICS,
    RELATED
}

internal data class AudioOutputDeviceUi(
    val deviceId: Int?,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val isActive: Boolean
)

internal data class AudioOutputState(
    val activeLabel: String,
    val activeIcon: ImageVector,
    val devices: List<AudioOutputDeviceUi>
)

internal data class NowPlayingPalette(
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

@Composable
internal fun CompactPlayingHeader(
    track: Track,
    palette: NowPlayingPalette,
    onClickHeader: () -> Unit,
    onOpenTrackMenu: (Rect?) -> Unit,
    onDragDownDelta: (Float) -> Unit,
    onDragDownRelease: (Float) -> Unit,
    prevTrack: Track? = null,
    nextTrack: Track? = null,
    renderOwnArtwork: Boolean = false,
    contentAlpha: Float = 1f,
    titleTranslationY: Float = 0f,
    horizontalSwipePx: Float = 0f,
    hideTitleForMorph: Boolean = false,
    showOverflowMenu: Boolean = true
) {
    var menuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    var textSlotWidthPx by remember { mutableFloatStateOf(220f) }
    val pageW = textSlotWidthPx.coerceAtLeast(160f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = contentAlpha }
    ) {
        val headerDragModifier = if (renderOwnArtwork) {
            Modifier.pointerInput(track.videoId) {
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
        } else {
            Modifier
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier)
                .clickable(enabled = contentAlpha > 0.35f, onClick = onClickHeader)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (renderOwnArtwork) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 10.dp,
                    targetSizePx = 512,
                    modifier = Modifier.size(44.dp)
                )
            } else {
                // Single shared artwork from ExpandablePlayerContainer glides directly into this 44.dp slot
                Spacer(modifier = Modifier.size(44.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { if (it.width > 0) textSlotWidthPx = it.width.toFloat() }
                    .clipToBounds()
                    .graphicsLayer {
                        translationY = titleTranslationY
                        alpha = if (hideTitleForMorph) 0f else 1f
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                if (horizontalSwipePx > 1f && prevTrack != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = horizontalSwipePx - pageW
                                alpha = (horizontalSwipePx / pageW).coerceIn(0.35f, 1f)
                            }
                    ) {
                        Text(
                            text = prevTrack.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onBackdrop,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (prevTrack.isExplicit) {
                                ExplicitBadge(
                                    size = 13.dp,
                                    containerColor = palette.onBackdropVariant.copy(alpha = 0.85f),
                                    contentColor = if (palette.isDarkBackdrop) Color(0xFF101014) else MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.padding(end = 5.dp)
                                )
                            }
                            Text(
                                text = prevTrack.cleanArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onBackdropVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = horizontalSwipePx
                            alpha = (1f - (kotlin.math.abs(horizontalSwipePx) / pageW) * 0.45f).coerceIn(0.55f, 1f)
                        }
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.onBackdrop,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (kotlin.math.abs(horizontalSwipePx) < 1f) {
                                    Modifier.basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 1200,
                                        repeatDelayMillis = 2000,
                                        spacing = MarqueeSpacing(36.dp),
                                        velocity = 36.dp
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (track.isExplicit) {
                            ExplicitBadge(
                                size = 13.dp,
                                containerColor = palette.onBackdropVariant.copy(alpha = 0.85f),
                                contentColor = if (palette.isDarkBackdrop) Color(0xFF101014) else MaterialTheme.colorScheme.surface,
                                modifier = Modifier.padding(end = 5.dp)
                            )
                        }
                        Text(
                            text = track.cleanArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onBackdropVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (kotlin.math.abs(horizontalSwipePx) < 1f) {
                                        Modifier.basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1200,
                                            repeatDelayMillis = 2000,
                                            spacing = MarqueeSpacing(36.dp),
                                            velocity = 36.dp
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                }

                if (horizontalSwipePx < -1f && nextTrack != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = horizontalSwipePx + pageW
                                alpha = (-horizontalSwipePx / pageW).coerceIn(0.35f, 1f)
                            }
                    ) {
                        Text(
                            text = nextTrack.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onBackdrop,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (nextTrack.isExplicit) {
                                ExplicitBadge(
                                    size = 13.dp,
                                    containerColor = palette.onBackdropVariant.copy(alpha = 0.85f),
                                    contentColor = if (palette.isDarkBackdrop) Color(0xFF101014) else MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.padding(end = 5.dp)
                                )
                            }
                            Text(
                                text = nextTrack.cleanArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onBackdropVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            if (showOverflowMenu) {
                IconButton(
                    onClick = { onOpenTrackMenu(menuAnchorBounds) },
                    modifier = Modifier
                        .size(38.dp)
                        .onGloballyPositioned { menuAnchorBounds = it.boundsInWindow() }
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.MoreVert,
                        contentDescription = "Track options",
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = palette.divider)
    }
}

@Composable
internal fun QueueRelatedTabSwitcher(
    selectedTab: NowPlayingTab,
    palette: NowPlayingPalette,
    onSelectTab: (NowPlayingTab) -> Unit
) {
    val strings = LocalAppStrings.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(40.dp)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = pillShape,
                        fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                        isDark = palette.isDarkBackdrop
                    )
                } else {
                    Modifier
                        .clip(pillShape)
                        .background(palette.chipContainer)
                }
            )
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
                    .then(
                        if (isSelected && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.75.dp
                            )
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(if (isSelected) palette.chipSelectedContainer else Color.Transparent)
                        }
                    )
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
internal fun PillSeekBar(
    positionMs: Long,
    durationMs: Long,
    palette: NowPlayingPalette,
    onDragPositionMs: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onTapSeekMs: (Long) -> Unit,
    enabled: Boolean = true,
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
            .then(
                if (enabled) {
                    Modifier.pointerInput(safeDuration) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val dur = latestDurationMs
                            if (dur <= 0L || size.width <= 0) return@awaitEachGesture

                            var isDragging = false
                            var cancelled = false
                            var lastX = down.position.x

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break

                                    if (!change.pressed) {
                                        lastX = change.position.x
                                        break
                                    }

                                    if (!isDragging) {
                                        val dx = abs(change.position.x - down.position.x)
                                        val dy = abs(change.position.y - down.position.y)
                                        if (dx > touchSlop && dx >= dy) {
                                            isDragging = true
                                            isScrubbing = true
                                            change.consume()
                                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                            latestOnDragPositionMs(frac * dur.toFloat())
                                        } else if (dy > touchSlop * 1.5f) {
                                            cancelled = true
                                            break
                                        }
                                    } else {
                                        change.consume()
                                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        latestOnDragPositionMs(frac * dur.toFloat())
                                    }
                                    lastX = change.position.x
                                }

                                if (isDragging) {
                                    isDragging = false
                                    isScrubbing = false
                                    latestOnDragFinished()
                                } else if (!cancelled) {
                                    val frac = (lastX / size.width.toFloat()).coerceIn(0f, 1f)
                                    latestOnTapSeekMs((frac * dur).toLong())
                                }
                            } finally {
                                if (isDragging) {
                                    isScrubbing = false
                                    latestOnDragFinished()
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            ),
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
internal fun NowPlayingBottomActionBar(
    selectedTab: NowPlayingTab,
    audioOutputState: AudioOutputState,
    palette: NowPlayingPalette,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    enabled: Boolean = true
) {
    val isLyricsActive = selectedTab == NowPlayingTab.LYRICS
    val isQueueActive = selectedTab == NowPlayingTab.UP_NEXT || selectedTab == NowPlayingTab.RELATED
    val liquidGlass = LocalLiquidGlassEnabled.current
    val pillShape = RoundedCornerShape(50)
    // Half-transparent white (#80FFFFFF) on Now Playing dark backdrop so bottom controls blend cleanly
    val bottomIconDefaultTint = if (palette.isDarkBackdrop) {
        Color(0x80FFFFFF)
    } else {
        palette.onBackdropVariant
    }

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
                    enabled = enabled,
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
                    .then(
                        if (isLyricsActive && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.75.dp
                            )
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(if (isLyricsActive) palette.chipSelectedContainer else Color.Transparent)
                        }
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.LyricsFilled,
                    contentDescription = "Lyrics",
                    tint = if (isLyricsActive) palette.onBackdrop else bottomIconDefaultTint,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        // Center: Active Audio Output Device (aligned on exact same 34.dp icon row as Lyrics & Queue)
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    enabled = enabled,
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
                    tint = bottomIconDefaultTint,
                    modifier = Modifier.size(23.dp)
                )
            }
            Text(
                text = audioOutputState.activeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = bottomIconDefaultTint,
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
                    enabled = enabled,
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
                    .then(
                        if (isQueueActive && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.75.dp
                            )
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(if (isQueueActive) palette.chipSelectedContainer else Color.Transparent)
                        }
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.List,
                    contentDescription = "Up Next queue",
                    tint = if (isQueueActive) palette.onBackdrop else bottomIconDefaultTint,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}

@Composable
internal fun rememberAudioOutputState(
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

@Composable
internal fun AudioOutputBottomSheet(
    outputState: AudioOutputState,
    onDismiss: () -> Unit,
    onSelectDevice: (Int?) -> Unit,
    onOpenSystemAudioSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val primaryTextColor = if (isDark) Color.White else Color.Black
    val secondaryTextColor = if (isDark) Color.White.copy(alpha = 0.68f) else Color.Black.copy(alpha = 0.62f)
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current

    com.amil.treblewave.ui.theme.LiquidGlassBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Text(
                text = strings.audioOutputTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = primaryTextColor,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

            outputState.devices.forEach { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice(device.deviceId) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (device.isActive) {
                                    primaryTextColor.copy(alpha = 0.14f)
                                } else {
                                    primaryTextColor.copy(alpha = 0.06f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = device.icon,
                            contentDescription = null,
                            tint = primaryTextColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (device.isActive) FontWeight.SemiBold else FontWeight.Medium,
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor
                        )
                    }
                    if (device.isActive) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Check,
                            contentDescription = "Active output",
                            tint = primaryTextColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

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
                    tint = primaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = strings.audioOutputTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = primaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = secondaryTextColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}


// --- Tab 2: Up Next / Queue Panel with Drag-to-Reorder, Smooth Swipe-to-Remove & Clear Queue ---

private data class QueueRowEntry(
    val stableKey: String,
    val track: Track
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UpNextQueuePanel(
    queue: List<Track>,
    queueItemIds: List<Long> = emptyList(),
    currentQueueIndex: Int,
    palette: NowPlayingPalette,
    onClearQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onScrollDirectionChange: (hideBottomChrome: Boolean) -> Unit = {},
    bottomContentPadding: Dp = 200.dp
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val initialQueueIndex = currentQueueIndex.coerceIn(0, queue.lastIndex.coerceAtLeast(0))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialQueueIndex)
    var hasInitialPositioned by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val rowHeightPx = with(density) { 62.dp.toPx() }
    val edgeHotzonePx = with(density) { 78.dp.toPx() }
    val swipeTriggerPx = with(density) { 92.dp.toPx() }
    val latestOnScrollDirectionChange by rememberUpdatedState(onScrollDirectionChange)

    val hideThresholdPx = with(density) { 28.dp.toPx() }
    val showThresholdPx = with(density) { 20.dp.toPx() }
    val minDeltaPx = with(density) { 1.25.dp.toPx() }
    val scrollChromeConnection = remember(listState, hideThresholdPx, showThresholdPx, minDeltaPx) {
        object : NestedScrollConnection {
            private var accumulatedDy = 0f
            private var lastEmittedHidden: Boolean? = null
            private var lastToggleElapsedMs = 0L

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    val dy = available.y
                    if (abs(dy) < minDeltaPx) return Offset.Zero
                    if (dy < 0f) {
                        accumulatedDy = if (accumulatedDy > 0f) dy else (accumulatedDy + dy)
                        if (accumulatedDy <= -hideThresholdPx) {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (lastEmittedHidden != false || now - lastToggleElapsedMs >= 240L) {
                                lastEmittedHidden = true
                                lastToggleElapsedMs = now
                                accumulatedDy = 0f
                                latestOnScrollDirectionChange(true)
                            }
                        }
                    } else if (dy > 0f) {
                        accumulatedDy = if (accumulatedDy < 0f) dy else (accumulatedDy + dy)
                        if (accumulatedDy >= showThresholdPx) {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (lastEmittedHidden != true || now - lastToggleElapsedMs >= 180L) {
                                lastEmittedHidden = false
                                lastToggleElapsedMs = now
                                accumulatedDy = 0f
                                latestOnScrollDirectionChange(false)
                            }
                        }
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (available.y > 350f) {
                    lastEmittedHidden = false
                    lastToggleElapsedMs = android.os.SystemClock.elapsedRealtime()
                    accumulatedDy = 0f
                    latestOnScrollDirectionChange(false)
                }
                return Velocity.Zero
            }
        }
    }

    // Reliably restore bottom playback controls once when the user scrolls/flings back to the top of Queue
    // (one-shot on transition from scrolled -> top so it never defeats the 3.5s idle auto-hide timer).
    LaunchedEffect(listState) {
        var wasScrolledAway = false
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.canScrollBackward
            )
        }.collect { (idx, off, canScrollBack) ->
            val atTop = (idx == 0 && off <= 4) || !canScrollBack
            if (!atTop) {
                wasScrolledAway = true
            } else if (wasScrolledAway) {
                wasScrolledAway = false
                latestOnScrollDirectionChange(false)
            }
        }
    }

    // Use each queue slot's immutable unique instanceId as its stable composable key so:
    // 1. Swiping/removing one duplicate never shifts keys onto the surviving original copy.
    // 2. Dragging/reordering rows mid-gesture never cancels active pointerInput gestures.
    val queueEntries = remember(queue, queueItemIds) {
        val counts = mutableMapOf<String, Int>()
        queue.mapIndexed { idx, track ->
            val instId = queueItemIds.getOrNull(idx)
            val occ = (counts[track.videoId] ?: 0) + 1
            counts[track.videoId] = occ
            QueueRowEntry(
                stableKey = if (instId != null) {
                    "queue_inst_$instId"
                } else {
                    "queue_item_${track.videoId}_$occ"
                },
                track = track
            )
        }
    }

    var draggedStableKey by remember { mutableStateOf<String?>(null) }
    var dragVisualOffsetY by remember { mutableFloatStateOf(0f) }
    val latestQueueEntries by rememberUpdatedState(queueEntries)
    val latestOnMoveQueueItem by rememberUpdatedState(onMoveQueueItem)

    // Safety guard: never leave LazyColumn userScrollEnabled stuck false if the dragged item disappears
    LaunchedEffect(queueEntries) {
        val activeKey = draggedStableKey
        if (activeKey != null && queueEntries.none { it.stableKey == activeKey }) {
            draggedStableKey = null
            dragVisualOffsetY = 0f
        }
    }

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
                        val swapThreshold = rowHeightPx * 0.50f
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

    // Pre-position instantaneously before first reveal and sync immediately when the active track changes
    // (keyed strictly on currentQueueIndex so deleting a track further down never snaps scroll back to top).
    LaunchedEffect(currentQueueIndex) {
        if (draggedStableKey != null) return@LaunchedEffect
        val entries = latestQueueEntries
        if (currentQueueIndex in entries.indices) {
            listState.scrollToItem(index = currentQueueIndex, scrollOffset = 0)
        }
        hasInitialPositioned = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean single-row header (Shuffle & Repeat live on the transport row; Autoplay lives in 3-dot menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val songUnit = if (queue.size == 1) strings.labelSongSingular else strings.labelSongsUnit
            Text(
                text = "${strings.tabUpNext} • ${queue.size} $songUnit",
                style = MaterialTheme.typography.labelLarge,
                color = palette.onBackdropVariant
            )

            if (queue.size > 1) {
                val liquidGlass = LocalLiquidGlassEnabled.current
                val clearPillShape = RoundedCornerShape(50)
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = clearPillShape,
                                    fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                                    isDark = palette.isDarkBackdrop,
                                    borderWidth = 0.75.dp
                                )
                            } else {
                                Modifier
                                    .clip(clearPillShape)
                                    .background(palette.chipContainer)
                            }
                        )
                        .clickable(onClick = onClearQueue)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ClearAll,
                        contentDescription = strings.actionClearQueue,
                        tint = palette.onBackdrop,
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
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (hasInitialPositioned) 1f else 0f }
                    .nestedScroll(scrollChromeConnection),
                contentPadding = PaddingValues(
                    start = 8.dp,
                    end = 8.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding
                )
            ) {
                itemsIndexed(
                    items = queueEntries,
                    key = { _, entry -> entry.stableKey }
                ) { index, entry ->
                    val item = entry.track
                    val isCurrent = index == currentQueueIndex
                    val isBeingDragged = draggedStableKey == entry.stableKey
                    val latestIndex by rememberUpdatedState(index)
                    val swipeOffset = remember(entry.stableKey) { Animatable(0f) }
                    val rowAlpha = remember(entry.stableKey) { Animatable(1f) }
                    val rowHeightFraction = remember(entry.stableKey) { Animatable(1f) }
                    var rowWidthPx by remember(entry.stableKey) { mutableFloatStateOf(0f) }
                    var rowHeightMeasuredPx by remember(entry.stableKey) {
                        mutableFloatStateOf(with(density) { 60.dp.toPx() })
                    }
                    var isDismissing by remember(entry.stableKey) { mutableStateOf(false) }

                    DisposableEffect(entry.stableKey) {
                        onDispose {
                            if (draggedStableKey == entry.stableKey) {
                                draggedStableKey = null
                                dragVisualOffsetY = 0f
                            }
                        }
                    }

                    fun triggerSmoothRemove(directionSign: Float) {
                        if (isDismissing) return
                        // Immediately hides the red swipe-to-delete backdrop & trash icon (zero red ghost box!)
                        isDismissing = true
                        scope.launch {
                            val exitTarget = (rowWidthPx.takeIf { it > 0f } ?: 900f) * directionSign
                            launch {
                                swipeOffset.animateTo(
                                    targetValue = exitTarget,
                                    animationSpec = tween(
                                        durationMillis = if (reducedMotion) 0 else 150,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                            launch {
                                rowAlpha.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = if (reducedMotion) 0 else 130,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                            rowHeightFraction.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = if (reducedMotion) 0 else 190,
                                    easing = FastOutSlowInEasing
                                )
                            )
                            val liveIdx = latestQueueEntries.indexOfFirst { it.stableKey == entry.stableKey }
                            if (liveIdx >= 0) {
                                onRemoveQueueItem(liveIdx)
                            }
                        }
                    }

                    val currentSwipeX = swipeOffset.value
                    val queueRevealDeadzonePx = with(density) { 6.dp.toPx() }
                    val showLeftDelete = currentSwipeX < -queueRevealDeadzonePx && !isBeingDragged && !isDismissing
                    val showRightDelete = currentSwipeX > queueRevealDeadzonePx && !isBeingDragged && !isDismissing
                    val showSwipeDelete = showLeftDelete || showRightDelete
                    val swipeFrac = if (showSwipeDelete) {
                        ((abs(currentSwipeX) - queueRevealDeadzonePx) / (swipeTriggerPx - queueRevealDeadzonePx).coerceAtLeast(1f))
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    // No container box around a swiped song; only dragged or currently-playing rows carry a surface fill
                    val rowSurfaceColor = when {
                        isBeingDragged -> palette.draggedRowBg
                        isCurrent -> palette.activeRowBg
                        else -> Color.Transparent
                    }

                    var handleCoords by remember(entry.stableKey) { mutableStateOf<LayoutCoordinates?>(null) }
                    var rowBoundsInWindow by remember(entry.stableKey) { mutableStateOf<Rect?>(null) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isBeingDragged) 1f else 0f)
                            .animateItem(
                                fadeInSpec = tween(if (reducedMotion) 0 else 160),
                                placementSpec = if (isBeingDragged) {
                                    null
                                } else {
                                    spring(
                                        dampingRatio = 0.86f,
                                        stiffness = 420f
                                    )
                                },
                                fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                            )
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val collapsedH = (placeable.height * rowHeightFraction.value).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, collapsedH) {
                                    if (collapsedH > 0) {
                                        placeable.placeRelative(0, 0)
                                    }
                                }
                            }
                            .then(if (isDismissing || rowHeightFraction.value < 0.999f) Modifier.clipToBounds() else Modifier)
                            .onGloballyPositioned { rowBoundsInWindow = it.boundsInWindow() }
                            .onSizeChanged {
                                if (it.width > 0) rowWidthPx = it.width.toFloat()
                                if (it.height > 0 && !isDismissing) rowHeightMeasuredPx = it.height.toFloat()
                            }
                            .graphicsLayer {
                                alpha = rowAlpha.value
                                translationY = if (isBeingDragged) dragVisualOffsetY else 0f
                                scaleX = if (isBeingDragged) 1.02f else 1f
                                scaleY = if (isBeingDragged) 1.02f else 1f
                            }
                    ) {
                        // Two-way (swipe left OR right) full-height red delete reveal sized cleanly to the song row
                        if (showSwipeDelete) {
                            val revealedWidthDp = with(density) { abs(currentSwipeX).coerceAtLeast(0f).toDp() }
                            val fullRowHeightDp = with(density) { rowHeightMeasuredPx.toDp() }
                            val isSwipingRight = showRightDelete
                            Box(
                                modifier = Modifier
                                    .align(if (isSwipingRight) Alignment.CenterStart else Alignment.CenterEnd)
                                    .width(revealedWidthDp)
                                    .height(fullRowHeightDp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Color(0xFFD93025).copy(
                                            alpha = (0.34f + 0.58f * swipeFrac).coerceIn(0f, 0.92f)
                                        )
                                    )
                                    .padding(
                                        start = if (isSwipingRight) 18.dp else 0.dp,
                                        end = if (isSwipingRight) 0.dp else 18.dp
                                    ),
                                contentAlignment = if (isSwipingRight) Alignment.CenterStart else Alignment.CenterEnd
                            ) {
                                if (revealedWidthDp >= 32.dp) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Delete,
                                        contentDescription = "Remove from queue",
                                        tint = Color.White.copy(alpha = (0.45f + 0.55f * swipeFrac).coerceIn(0f, 1f)),
                                        modifier = Modifier
                                            .size(22.dp)
                                            .graphicsLayer {
                                                val s = 0.82f + 0.22f * swipeFrac
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = rowSurfaceColor,
                            shadowElevation = if (isBeingDragged) 10.dp else 0.dp,
                            tonalElevation = if (isBeingDragged) 6.dp else 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = currentSwipeX
                                }
                                .pointerInput(entry.stableKey, isBeingDragged, isDismissing) {
                                    if (isBeingDragged || isDismissing) return@pointerInput
                                    val touchSlop = viewConfiguration.touchSlop
                                    val velocityTracker = VelocityTracker()
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var lockedHorizontal = false
                                        var didSettleSwipe = false
                                        var totalDx = 0f
                                        var totalDy = 0f
                                        var crossedThreshold = false
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                    ?: event.changes.firstOrNull()
                                                    ?: break

                                                if (!change.pressed) {
                                                    if (lockedHorizontal) {
                                                        didSettleSwipe = true
                                                        val vx = velocityTracker.calculateVelocity().x
                                                        val cur = swipeOffset.value
                                                        val removeLeft = cur <= -swipeTriggerPx ||
                                                            (vx < -950f && cur < -swipeTriggerPx * 0.45f)
                                                        val removeRight = cur >= swipeTriggerPx ||
                                                            (vx > 950f && cur > swipeTriggerPx * 0.45f)
                                                        when {
                                                            removeLeft -> triggerSmoothRemove(-1f)
                                                            removeRight -> triggerSmoothRemove(1f)
                                                            else -> {
                                                                scope.launch {
                                                                    swipeOffset.animateTo(
                                                                        targetValue = 0f,
                                                                        animationSpec = tween(
                                                                            durationMillis = if (reducedMotion) 0 else 185,
                                                                            easing = FastOutSlowInEasing
                                                                        )
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    break
                                                }

                                                if (!lockedHorizontal && change.isConsumed) {
                                                    break
                                                }

                                                val delta = change.positionChange()
                                                totalDx += delta.x
                                                totalDy += delta.y

                                                if (!lockedHorizontal) {
                                                    // Strict horizontal touch-slop lock for two-way swipe-to-remove;
                                                    // yield immediately on vertical movement so LazyColumn scroll is never blocked.
                                                    if (abs(totalDy) > touchSlop * 0.55f) {
                                                        break
                                                    } else if (abs(totalDx) > touchSlop * 1.25f && abs(totalDx) > abs(totalDy) * 1.8f) {
                                                        lockedHorizontal = true
                                                        change.consume()
                                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                        scope.launch {
                                                            swipeOffset.stop()
                                                            swipeOffset.snapTo(totalDx)
                                                        }
                                                    }
                                                } else {
                                                    change.consume()
                                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                    val nextVal = swipeOffset.value + delta.x
                                                    val nowCrossed = abs(nextVal) >= swipeTriggerPx
                                                    if (nowCrossed && !crossedThreshold) {
                                                        crossedThreshold = true
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    } else if (!nowCrossed && crossedThreshold) {
                                                        crossedThreshold = false
                                                    }
                                                    scope.launch { swipeOffset.snapTo(nextVal) }
                                                }
                                            }
                                        } finally {
                                            if (lockedHorizontal && !didSettleSwipe && !isDismissing && swipeOffset.value != 0f) {
                                                scope.launch {
                                                    swipeOffset.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = tween(
                                                            durationMillis = if (reducedMotion) 0 else 185,
                                                            easing = FastOutSlowInEasing
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                .combinedClickable(
                                    enabled = !isBeingDragged && !isDismissing,
                                    onClick = { onSelectQueueIndex(latestIndex) },
                                    onLongClick = {
                                        if (itemMenuHandler != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            itemMenuHandler.openTrack(item, rowBoundsInWindow)
                                        }
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Drag handle (`=`) tracks pointer in untransformed window coordinates so
                                // graphicsLayer translationY never cancels drag deltas and swaps commit cleanly.
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .onGloballyPositioned { handleCoords = it }
                                        .pointerInput(entry.stableKey) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val startCoords = handleCoords ?: return@awaitEachGesture
                                                var lastWindowY = startCoords.localToWindow(down.position).y
                                                down.consume()
                                                draggedStableKey = entry.stableKey
                                                dragVisualOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == down.id }
                                                            ?: event.changes.firstOrNull()
                                                            ?: break
                                                        if (!change.pressed) break
                                                        val curCoords = handleCoords ?: break
                                                        val curWindowY = curCoords.localToWindow(change.position).y
                                                        val windowDeltaY = curWindowY - lastWindowY
                                                        lastWindowY = curWindowY
                                                        change.consume()
                                                        if (windowDeltaY == 0f) continue

                                                        dragVisualOffsetY += windowDeltaY
                                                        val threshold = rowHeightPx * 0.50f
                                                        var curIdx = latestQueueEntries.indexOfFirst { it.stableKey == entry.stableKey }
                                                        val lastIdx = latestQueueEntries.lastIndex
                                                        while (curIdx in 0..lastIdx) {
                                                            if (dragVisualOffsetY >= threshold && curIdx < lastIdx) {
                                                                latestOnMoveQueueItem(curIdx, curIdx + 1)
                                                                curIdx++
                                                                dragVisualOffsetY -= rowHeightPx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            } else if (dragVisualOffsetY <= -threshold && curIdx > 0) {
                                                                latestOnMoveQueueItem(curIdx, curIdx - 1)
                                                                curIdx--
                                                                dragVisualOffsetY += rowHeightPx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            } else {
                                                                break
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    if (draggedStableKey == entry.stableKey) {
                                                        draggedStableKey = null
                                                        dragVisualOffsetY = 0f
                                                    }
                                                }
                                            }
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
                                                    spacing = MarqueeSpacing(36.dp),
                                                    velocity = 36.dp
                                                )
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (item.isExplicit) {
                                                ExplicitBadge(
                                                    size = 13.dp,
                                                    containerColor = palette.onBackdropVariant.copy(alpha = 0.85f),
                                                    contentColor = if (palette.isDarkBackdrop) Color(0xFF101014) else MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier.padding(end = 5.dp)
                                                )
                                            }
                                            Text(
                                                text = item.cleanArtist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.onBackdropVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .basicMarquee(
                                                        iterations = Int.MAX_VALUE,
                                                        initialDelayMillis = 1200,
                                                        repeatDelayMillis = 2000,
                                                        spacing = MarqueeSpacing(36.dp),
                                                        velocity = 36.dp
                                                    )
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = palette.onBackdrop,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (item.isExplicit) {
                                                ExplicitBadge(
                                                    size = 13.dp,
                                                    containerColor = palette.onBackdropVariant.copy(alpha = 0.85f),
                                                    contentColor = if (palette.isDarkBackdrop) Color(0xFF101014) else MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier.padding(end = 5.dp)
                                                )
                                            }
                                            Text(
                                                text = item.cleanArtist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.onBackdropVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { triggerSmoothRemove(-1f) },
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
}

// --- Tab 3: Lyrics Panel (Time-Synced LRC Auto-Scroll with 5s Manual Scroll Pause + Static Fallback) ---

@Composable
private fun LyricsProviderChipDropdown(
    activeProvider: LyricsProvider,
    availableProviders: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
    isLoading: Boolean,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkTheme.current
    val menuItemColor = if (isDark) Color.White else Color.Black
    val menuSubtitleColor = menuItemColor.copy(alpha = 0.65f)
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    fun providerLabel(p: LyricsProvider): String =
        if (p == LyricsProvider.AUTO) strings.labelProviderAuto else p.label
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier = modifier.onGloballyPositioned { anchorBounds = it.boundsInWindow() }
    ) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(50),
            color = if (liquidGlass) {
                LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop)
            } else {
                palette.chipContainer
            },
            contentColor = palette.onBackdrop,
            border = if (liquidGlass) {
                LiquidGlassStyle.rimBorder(isDark = palette.isDarkBackdrop, width = 1.dp)
            } else {
                BorderStroke(1.dp, palette.divider)
            },
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier
                    .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = palette.isDarkBackdrop) else Modifier)
                    .padding(horizontal = 12.dp),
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

        com.amil.treblewave.ui.theme.LiquidGlassAnchoredDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            anchorBoundsInWindow = anchorBounds,
            minWidth = 224.dp,
            maxWidth = 280.dp,
            maxHeight = 420.dp
        ) {
            val displayedProviders = buildList {
                add(LyricsProvider.AUTO)
                availableProviders.forEach { p ->
                    if (p != LyricsProvider.AUTO && p !in this) add(p)
                }
            }
            displayedProviders.forEach { provider ->
                val isSelected = provider == activeProvider
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = providerLabel(provider),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = menuItemColor
                            )
                            Text(
                                text = provider.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = menuSubtitleColor,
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
                                tint = menuItemColor,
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
internal fun LyricsPanel(
    trackKey: String,
    lyrics: TrackLyrics?,
    isLoading: Boolean,
    currentPositionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isSeeking: Boolean = false,
    seekNonce: Long = 0L,
    activeProvider: LyricsProvider,
    availableProviders: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    onSeekTo: (Long) -> Unit,
    onScrollDirectionChange: (hideBottomChrome: Boolean) -> Unit = {},
    isBottomChromeVisible: Boolean = true,
    bottomContentPadding: Dp = 200.dp,
    isSelectionMode: Boolean = false,
    selectedLineIndices: Set<Int> = emptySet(),
    onEnterSelectionMode: () -> Unit = {},
    onToggleSelectLine: (Int) -> Unit = {}
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    var chromeInteractionNonce by remember(trackKey) { mutableStateOf(0) }
    var isProviderBarDimmed by remember(trackKey) { mutableStateOf(false) }
    val latestOnScrollDirectionChange by rememberUpdatedState(onScrollDirectionChange)
    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)

    val plainLines = remember(trackKey, lyrics?.plainLyrics) {
        lyrics?.plainLyrics
            ?.replace("\r\n", "\n")
            ?.replace('\r', '\n')
            ?.split('\n')
            ?: emptyList()
    }
    val hasShareableLyrics = remember(lyrics, plainLines) {
        when {
            lyrics == null || lyrics.isEmpty -> false
            lyrics.hasSyncedLyrics -> lyrics.syncedLines.any { isShareableLyricLine(it.text) }
            else -> plainLines.any { isShareableLyricLine(it) }
        }
    }

    LaunchedEffect(trackKey, isPlaying, isLoading, chromeInteractionNonce, lyrics?.hasSyncedLyrics, isSelectionMode) {
        isProviderBarDimmed = false
        if (!isSelectionMode && isPlaying && !isLoading && lyrics?.hasSyncedLyrics == true) {
            delay(3_000L)
            isProviderBarDimmed = true
        }
    }

    val providerBarAlpha by animateFloatAsState(
        targetValue = if (isProviderBarDimmed && !isSelectionMode) 0.40f else 1.0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else if (isProviderBarDimmed) 420 else 160),
        label = "lyrics_provider_bar_dim"
    )

    // Full clearance cleanly below the Auto/Sync pill row (0..68.dp transparent) + smooth dissolve
    // so manually scrolled plain lyrics dissolve well below the pills instead of passing behind them.
    val density = LocalDensity.current
    val plainVerticalEdgeFadeModifier = Modifier
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val h = size.height
            val pillClearancePx = 68.dp.toPx().coerceAtMost(h * 0.20f)
            val topFadeEndPx = 152.dp.toPx().coerceAtMost(h * 0.40f)
            val bottomFadePx = 24.dp.toPx().coerceAtMost(h * 0.08f)
            if (h > topFadeEndPx + bottomFadePx + 4f) {
                val clearFrac = (pillClearancePx / h).coerceIn(0.06f, 0.22f)
                val topEndFrac = (topFadeEndPx / h).coerceIn(clearFrac + 0.08f, 0.42f)
                val fadeSpan = (topEndFrac - clearFrac).coerceAtLeast(0.04f)
                val bottomFrac = (1f - bottomFadePx / h).coerceIn(topEndFrac + 0.10f, 0.98f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        clearFrac to Color.Transparent,
                        (clearFrac + fadeSpan * 0.30f) to Color.Black.copy(alpha = 0.24f),
                        (clearFrac + fadeSpan * 0.68f) to Color.Black.copy(alpha = 0.72f),
                        topEndFrac to Color.Black,
                        bottomFrac to Color.Black,
                        1.00f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }

    val plainHideThresholdPx = with(density) { 30.dp.toPx() }
    val plainShowThresholdPx = with(density) { 44.dp.toPx() }
    val plainMinDeltaPx = with(density) { 1.25.dp.toPx() }
    val plainScrollChromeConnection = remember(trackKey, plainHideThresholdPx, plainShowThresholdPx, plainMinDeltaPx) {
        object : NestedScrollConnection {
            private var accumulatedDy = 0f
            private var lastEmittedHidden: Boolean? = null
            private var lastToggleElapsedMs = 0L

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && !latestIsSelectionMode) {
                    val dy = available.y
                    if (abs(dy) < plainMinDeltaPx) return Offset.Zero
                    if (dy < 0f) {
                        accumulatedDy = if (accumulatedDy > 0f) dy else (accumulatedDy + dy)
                        if (accumulatedDy <= -plainHideThresholdPx) {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (lastEmittedHidden != false || now - lastToggleElapsedMs >= 260L) {
                                lastEmittedHidden = true
                                lastToggleElapsedMs = now
                                accumulatedDy = 0f
                                latestOnScrollDirectionChange(true)
                            }
                        }
                    } else if (dy > 0f) {
                        accumulatedDy = if (accumulatedDy < 0f) dy else (accumulatedDy + dy)
                        if (accumulatedDy >= plainShowThresholdPx) {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (lastEmittedHidden != true || now - lastToggleElapsedMs >= 280L) {
                                lastEmittedHidden = false
                                lastToggleElapsedMs = now
                                accumulatedDy = 0f
                                latestOnScrollDirectionChange(false)
                            }
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }

    // Unified Box: lyrics viewport spans full height while the Auto provider pill floats cleanly
    // above the 0..52.dp clearance + 52..132.dp top alpha dissolve so exiting lines vanish before reaching buttons.
    Box(modifier = Modifier.fillMaxSize()) {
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
                        .padding(horizontal = 32.dp)
                        .padding(bottom = bottomContentPadding * 0.45f),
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
                            availableProviders = availableProviders,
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
                SyllableLyricsView(
                    trackKey = trackKey,
                    syncedLines = lyrics.syncedLines,
                    sourceLabel = lyrics.source,
                    currentPositionMs = currentPositionMs,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isSeeking = isSeeking,
                    seekNonce = seekNonce,
                    onBackdrop = palette.onBackdrop,
                    onBackdropVariant = palette.onBackdropVariant,
                    onBackdropMuted = palette.onBackdropMuted,
                    isDarkBackdrop = palette.isDarkBackdrop,
                    chipSelectedContainer = palette.chipSelectedContainer,
                    useTextShadow = palette.useTextShadow,
                    onSeekTo = onSeekTo,
                    onUserInteraction = { chromeInteractionNonce++ },
                    onScrollDirectionChange = onScrollDirectionChange,
                    isBottomChromeVisible = isBottomChromeVisible,
                    bottomContentPadding = bottomContentPadding,
                    topContentPadding = 60.dp,
                    isSelectionMode = isSelectionMode,
                    selectedLineIndices = selectedLineIndices,
                    onToggleSelectLine = onToggleSelectLine,
                    syncPillEndPadding = if (hasShareableLyrics) 62.dp else 20.dp,
                    modifier = Modifier.fillMaxSize()
                )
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
                val plainPillShape = remember { RoundedCornerShape(14.dp) }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(plainScrollChromeConnection)
                        .then(plainVerticalEdgeFadeModifier),
                    contentPadding = PaddingValues(
                        top = 108.dp,
                        bottom = bottomContentPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (isSelectionMode) 6.dp else 4.dp)
                ) {
                    itemsIndexed(
                        items = plainLines,
                        key = { idx, _ -> "plain_${trackKey}_$idx" }
                    ) { idx, rawLine ->
                        val trimmed = rawLine.trim()
                        if (trimmed.isEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                        } else {
                            val isSelectable = remember(trimmed) { isShareableLyricLine(trimmed) }
                            val isSelected = isSelectionMode && idx in selectedLineIndices
                            val lineAlpha by animateFloatAsState(
                                targetValue = when {
                                    !isSelectionMode -> 0.94f
                                    isSelected -> 1.0f
                                    !isSelectable -> 0.24f
                                    else -> 0.46f
                                },
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                                label = "plain_lyric_sel_alpha"
                            )
                            val selBg by animateColorAsState(
                                targetValue = if (isSelected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                                label = "plain_lyric_sel_bg"
                            )
                            val selBorder by animateColorAsState(
                                targetValue = if (isSelected) Color.White.copy(alpha = 0.26f) else Color.Transparent,
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                                label = "plain_lyric_sel_border"
                            )
                            val lineInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .graphicsLayer { alpha = lineAlpha }
                                    .background(selBg, plainPillShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(1.dp, selBorder, plainPillShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(
                                        if (isSelectionMode && isSelectable) {
                                            Modifier.clickable(
                                                interactionSource = lineInteraction,
                                                indication = null,
                                                onClick = { onToggleSelectLine(idx) }
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = if (isSelectionMode) 6.dp else 1.dp)
                            ) {
                                Text(
                                    text = rawLine,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        lineHeight = 25.sp,
                                        shadow = plainLyricShadow
                                    ),
                                    color = palette.onBackdrop
                                )
                            }
                        }
                    }
                    lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
                        item(key = "plain_lyrics_footer") {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = src,
                                style = MaterialTheme.typography.labelSmall.copy(shadow = plainLyricShadow),
                                color = palette.onBackdropMuted,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating Lyrics top bar: Provider switcher + Share button (or centered Selection Mode hint pill)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .graphicsLayer { alpha = providerBarAlpha }
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isSelectionMode) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            if (isSelectionMode) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF1A1A1A).copy(alpha = 0.86f),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.height(34.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tap up to $MAX_LYRICS_SHARE_LINES lines to share",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                LyricsProviderChipDropdown(
                    activeProvider = activeProvider,
                    availableProviders = availableProviders,
                    isLoading = isLoading,
                    palette = palette,
                    onSelectProvider = { chosen ->
                        chromeInteractionNonce++
                        onSelectProvider(chosen)
                    }
                )

                if (hasShareableLyrics) {
                    Surface(
                        onClick = {
                            chromeInteractionNonce++
                            onEnterSelectionMode()
                        },
                        shape = CircleShape,
                        color = if (liquidGlass) {
                            LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop)
                        } else {
                            palette.chipContainer
                        },
                        contentColor = palette.onBackdrop,
                        border = if (liquidGlass) {
                            LiquidGlassStyle.rimBorder(isDark = palette.isDarkBackdrop, width = 1.dp)
                        } else {
                            BorderStroke(1.dp, palette.divider)
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = palette.isDarkBackdrop) else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Share,
                                contentDescription = "Share lyrics",
                                tint = palette.onBackdrop,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- Tab 4: Related Content Panel ---

@Composable
internal fun RelatedPanel(
    relatedContent: RelatedContent?,
    isLoading: Boolean,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    palette: NowPlayingPalette,
    onTrackClick: (Track, List<Track>) -> Unit,
    onAlbumOrPlaylistClick: (Playlist) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onScrollDirectionChange: (hideBottomChrome: Boolean) -> Unit = {},
    bottomContentPadding: Dp = 200.dp
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val latestOnScrollDirectionChange by rememberUpdatedState(onScrollDirectionChange)
    val scrollChromeConnection = remember {
        object : NestedScrollConnection {
            private var accumulatedDy = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    val dy = available.y
                    if (dy < -1.5f) {
                        accumulatedDy = (accumulatedDy + dy).coerceAtMost(0f)
                        if (accumulatedDy < -26f) {
                            latestOnScrollDirectionChange(true)
                            accumulatedDy = 0f
                        }
                    } else if (dy > 1.5f) {
                        accumulatedDy = (accumulatedDy + dy).coerceAtLeast(0f)
                        if (accumulatedDy > 22f) {
                            latestOnScrollDirectionChange(false)
                            accumulatedDy = 0f
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }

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
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollChromeConnection),
                contentPadding = PaddingValues(bottom = bottomContentPadding)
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

// --- Sleep Timer Dropdown ---

@Composable
internal fun SleepTimerBottomSheet(
    remainingMs: Long?,
    isEndOfTrackActive: Boolean,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    anchorBoundsInWindow: Rect? = null
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val menuItemColor = if (isDark) Color.White else Color.Black
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val presetMinutes = listOf(5, 15, 30, 45, 60)

    com.amil.treblewave.ui.theme.LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismiss,
        anchorBoundsInWindow = anchorBoundsInWindow,
        minWidth = 248.dp,
        maxWidth = 304.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.menuSleepTimer,
                    style = MaterialTheme.typography.titleMedium,
                    color = menuItemColor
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
                        color = menuItemColor.copy(alpha = 0.78f)
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))

            presetMinutes.forEach { mins ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "$mins min",
                            style = MaterialTheme.typography.bodyMedium,
                            color = menuItemColor
                        )
                    },
                    onClick = { onSelectMinutes(mins) }
                )
            }

            DropdownMenuItem(
                text = {
                    Text(
                        text = strings.sleepTimerEndOfTrack,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isEndOfTrackActive) FontWeight.SemiBold else FontWeight.Normal,
                        color = menuItemColor
                    )
                },
                onClick = onSelectEndOfTrack
            )

            if (remainingMs != null || isEndOfTrackActive) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.sleepTimerOff,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = menuItemColor
                        )
                    },
                    onClick = onCancelTimer
                )
            }
        }
    }
}

/**
 * Extracts a dark, OLED-friendly ambient color from [bitmap] for the top gradient
 * of the full-screen Now Playing screen, blending smoothly into pure black (#000000).
 */
internal fun extractAmbientColor(bitmap: Bitmap?): Color {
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
internal fun computeBitmapLuminance(bitmap: Bitmap?): Float {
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

internal fun formatMillis(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
