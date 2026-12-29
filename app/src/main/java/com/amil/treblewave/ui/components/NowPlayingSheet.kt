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
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.amil.treblewave.data.preferences.AppPreferences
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
import com.amil.treblewave.ui.theme.KyantLiquidSlider
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassBackdropState
import com.amil.treblewave.ui.theme.LiquidGlassBottomSheet
import com.amil.treblewave.ui.theme.LiquidGlassCircleButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassSwitch
import com.amil.treblewave.ui.theme.LiquidGlassTier
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalNowPlayingLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassTouchObserver
import com.amil.treblewave.ui.theme.rememberLiquidGlassTouchState
import java.util.Locale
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
            val compactTitleStyle = MaterialTheme.typography.titleMedium.copy(
                lineHeight = 20.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
            val compactArtistStyle = MaterialTheme.typography.bodySmall.copy(
                lineHeight = 17.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { if (it.width > 0) textSlotWidthPx = it.width.toFloat() }
                    .clipToBounds()
                    .padding(vertical = 2.dp)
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
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = prevTrack.title,
                            style = compactTitleStyle,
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
                                style = compactArtistStyle,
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
                        },
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = track.title,
                        style = compactTitleStyle,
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
                            style = compactArtistStyle,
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
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = nextTrack.title,
                            style = compactTitleStyle,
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
                                style = compactArtistStyle,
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
internal fun PillSeekBar(
    positionMs: Long,
    durationMs: Long,
    palette: NowPlayingPalette,
    onDragPositionMs: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onTapSeekMs: (Long) -> Unit,
    enabled: Boolean = true,
    loopStartMs: Long? = null,
    loopEndMs: Long? = null,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFraction = if (durationMs > 0L) {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val liquidGlass = LocalLiquidGlassEnabled.current
    if (liquidGlass) {
        val npBackdrop = com.amil.treblewave.ui.theme.LocalNowPlayingLiquidGlassBackdrop.current?.backdrop
        val loopStartFrac = if (loopStartMs != null && durationMs > 0L) {
            (loopStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        val loopEndFrac = if (loopEndMs != null && durationMs > 0L) {
            (loopEndMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

        KyantLiquidSlider(
            value = positionMs.toFloat().coerceIn(0f, safeDuration.toFloat()),
            onValueChange = { nextMs ->
                onDragPositionMs(nextMs)
            },
            onValueChangeFinished = {
                onDragFinished()
            },
            valueRange = 0f..safeDuration.toFloat(),
            enabled = enabled && durationMs > 0L,
            backdrop = npBackdrop,
            activeTrackColor = palette.seekTrackActive,
            inactiveTrackColor = palette.seekTrackInactive,
            thumbColor = Color.White,
            trackHeight = 7.dp,
            thumbWidth = 34.dp,
            thumbHeight = 20.dp,
            modifier = modifier,
            trackOverlay = { trackMaxWidth ->
                if (loopStartFrac != null && loopEndFrac != null && loopEndFrac > loopStartFrac) {
                    val segStartDp = trackMaxWidth * loopStartFrac
                    val segWidthDp = (trackMaxWidth * (loopEndFrac - loopStartFrac)).coerceAtLeast(3.dp)
                    Box(
                        modifier = Modifier
                            .offset(x = segStartDp)
                            .width(segWidthDp)
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.34f),
                                        Color.White.copy(alpha = 0.56f),
                                        Color.White.copy(alpha = 0.34f)
                                    )
                                )
                            )
                    )
                }
                if (loopStartFrac != null) {
                    val tickX = (trackMaxWidth * loopStartFrac - 3.dp).coerceIn(0.dp, (trackMaxWidth - 6.dp).coerceAtLeast(0.dp))
                    Box(
                        modifier = Modifier
                            .offset(x = tickX)
                            .width(6.dp)
                            .height(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.28f))
                        )
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                        )
                    }
                }
                if (loopEndFrac != null) {
                    val tickX = (trackMaxWidth * loopEndFrac - 3.dp).coerceIn(0.dp, (trackMaxWidth - 6.dp).coerceAtLeast(0.dp))
                    Box(
                        modifier = Modifier
                            .offset(x = tickX)
                            .width(6.dp)
                            .height(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.28f))
                        )
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                        )
                    }
                }
            }
        )
        return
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

        val loopStartFrac = if (loopStartMs != null && durationMs > 0L) {
            (loopStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        val loopEndFrac = if (loopEndMs != null && durationMs > 0L) {
            (loopEndMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

        // Inactive full-pill track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(palette.seekTrackInactive)
        ) {
            // Highlighted A-B loop segment inside track
            if (loopStartFrac != null && loopEndFrac != null && loopEndFrac > loopStartFrac) {
                val segStartDp = trackMaxWidth * loopStartFrac
                val segWidthDp = (trackMaxWidth * (loopEndFrac - loopStartFrac)).coerceAtLeast(3.dp)
                Box(
                    modifier = Modifier
                        .offset(x = segStartDp)
                        .width(segWidthDp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.34f),
                                    Color.White.copy(alpha = 0.52f),
                                    Color.White.copy(alpha = 0.34f)
                                )
                            )
                        )
                )
            }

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

        // Glowing A and B vertical tick markers directly over the seek bar
        if (loopStartFrac != null) {
            val tickX = (trackMaxWidth * loopStartFrac - 3.dp).coerceIn(0.dp, (trackMaxWidth - 6.dp).coerceAtLeast(0.dp))
            Box(
                modifier = Modifier
                    .offset(x = tickX)
                    .width(6.dp)
                    .height(barHeight + 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.28f))
                )
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(barHeight + 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                )
            }
        }
        if (loopEndFrac != null) {
            val tickX = (trackMaxWidth * loopEndFrac - 3.dp).coerceIn(0.dp, (trackMaxWidth - 6.dp).coerceAtLeast(0.dp))
            Box(
                modifier = Modifier
                    .offset(x = tickX)
                    .width(6.dp)
                    .height(barHeight + 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.28f))
                )
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(barHeight + 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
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
            val npBottomBackdrop = LocalNowPlayingLiquidGlassBackdrop.current
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .then(
                        if (isLyricsActive && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.85.dp,
                                strength = 1.05f,
                                backdrop = npBottomBackdrop,
                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                cornerRadius = 17.dp,
                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop, selected = true)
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
                    imageVector = if (isLyricsActive) MaterialSymbolsRounded.LyricsFilled else MaterialSymbolsRounded.Lyrics,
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
            val npQueueBackdrop = LocalNowPlayingLiquidGlassBackdrop.current
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .then(
                        if (isQueueActive && liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = pillShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop, selected = true),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.85.dp,
                                strength = 1.05f,
                                backdrop = npQueueBackdrop,
                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                cornerRadius = 17.dp,
                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop, selected = true)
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
                    imageVector = MaterialSymbolsRounded.QueueMusic,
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
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onScrollDirectionChange: (hideBottomChrome: Boolean) -> Unit = {},
    onDraggingStateChange: (isDragging: Boolean) -> Unit = {},
    visibleBottomChromeDp: Dp = 0.dp,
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
    val defaultRowHeightPx = with(density) { 60.dp.toPx() }
    val edgeHotzonePx = with(density) { 74.dp.toPx() }
    val maxAutoScrollSpeedPxPerSec = with(density) { 980.dp.toPx() }
    val swipeTriggerPx = with(density) { 92.dp.toPx() }
    val dragHandleHitEndPx = with(density) { 52.dp.toPx() }
    val latestOnScrollDirectionChange by rememberUpdatedState(onScrollDirectionChange)
    val latestOnDraggingStateChange by rememberUpdatedState(onDraggingStateChange)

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

    // Use each queue slot's immutable unique instanceId as its stable composable key so:
    // 1. Swiping/removing one duplicate never shifts keys onto the surviving original copy.
    // 2. Dragging/reordering rows never loses identity or snaps back on index-0 swaps.
    val sourceEntries = remember(queue, queueItemIds) {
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

    // Optimistic local working copy during an active drag so swaps apply synchronously with zero
    // round-trip jitter and commit cleanly once to PlayerConnection on drag end.
    val dragWorkingEntries = remember { mutableStateListOf<QueueRowEntry>() }
    var draggedStableKey by remember { mutableStateOf<String?>(null) }
    var draggedEntrySnapshot by remember { mutableStateOf<QueueRowEntry?>(null) }
    var dragOriginIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragDisplayCurrentQueueIndex by remember { mutableIntStateOf(currentQueueIndex) }
    var dragOverlayTopPx by remember { mutableFloatStateOf(0f) }
    var dragRowHeightPx by remember { mutableFloatStateOf(defaultRowHeightPx) }
    var listViewportHeightPx by remember { mutableFloatStateOf(0f) }
    var suppressNextAutoScrollIndex by remember { mutableStateOf<Int?>(null) }

    val isDraggingActive = draggedStableKey != null
    val displayEntries: List<QueueRowEntry> = if (isDraggingActive) dragWorkingEntries else sourceEntries
    val effectiveCurrentQueueIndex = if (isDraggingActive) dragDisplayCurrentQueueIndex else currentQueueIndex

    val latestSourceEntries by rememberUpdatedState(sourceEntries)
    val latestCurrentQueueIndex by rememberUpdatedState(currentQueueIndex)
    val latestOnMoveQueueItem by rememberUpdatedState(onMoveQueueItem)
    val latestIsDraggingActive by rememberUpdatedState(isDraggingActive)

    // Reliably restore bottom playback controls once when the user scrolls/flings back to the top of Queue
    // (ignored during active drag so bottom controls remain collapsed throughout reordering).
    LaunchedEffect(listState) {
        var wasScrolledAway = false
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.canScrollBackward
            )
        }.collect { (idx, off, canScrollBack) ->
            if (latestIsDraggingActive) return@collect
            val atTop = (idx == 0 && off <= 4) || !canScrollBack
            if (!atTop) {
                wasScrolledAway = true
            } else if (wasScrolledAway) {
                wasScrolledAway = false
                latestOnScrollDirectionChange(false)
            }
        }
    }

    // Safety guard: never leave drag state stuck if queue clears externally
    LaunchedEffect(sourceEntries) {
        val activeKey = draggedStableKey
        if (activeKey != null && sourceEntries.none { it.stableKey == activeKey }) {
            draggedStableKey = null
            draggedEntrySnapshot = null
            dragOriginIndex = -1
            dragCurrentIndex = -1
            dragWorkingEntries.clear()
            latestOnDraggingStateChange(false)
        }
    }

    fun swapWorkingItem(fromIdx: Int, toIdx: Int) {
        if (fromIdx == toIdx) return
        if (fromIdx !in dragWorkingEntries.indices || toIdx !in dragWorkingEntries.indices) return
        val savedFirstIdx = listState.firstVisibleItemIndex
        val savedFirstOff = listState.firstVisibleItemScrollOffset

        val moved = dragWorkingEntries.removeAt(fromIdx)
        dragWorkingEntries.add(toIdx, moved)
        dragCurrentIndex = toIdx

        dragDisplayCurrentQueueIndex = when (dragDisplayCurrentQueueIndex) {
            fromIdx -> toIdx
            in (fromIdx + 1)..toIdx -> dragDisplayCurrentQueueIndex - 1
            in toIdx until fromIdx -> dragDisplayCurrentQueueIndex + 1
            else -> dragDisplayCurrentQueueIndex
        }

        // Critical index-0 / first-visible anchor lock: prevent LazyColumn from scrolling downward
        // to chase the key that just moved out of firstVisibleItemIndex (especially index 0).
        if (fromIdx == savedFirstIdx || toIdx == savedFirstIdx || fromIdx == 0 || toIdx == 0) {
            listState.requestScrollToItem(savedFirstIdx, savedFirstOff)
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun evaluateSwapForOverlayPosition() {
        val activeKey = draggedStableKey ?: return
        val curIdx = dragCurrentIndex
        if (curIdx !in dragWorkingEntries.indices) return
        val overlayCenterY = dragOverlayTopPx + dragRowHeightPx * 0.5f
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return

        // Find the visible item whose vertical span currently contains the floating overlay center
        val targetItem = visibleItems.firstOrNull { info ->
            info.key != activeKey &&
                overlayCenterY >= info.offset.toFloat() &&
                overlayCenterY <= (info.offset + info.size).toFloat()
        }
        if (targetItem != null && targetItem.index in dragWorkingEntries.indices && targetItem.index != curIdx) {
            swapWorkingItem(curIdx, targetItem.index)
            return
        }

        // Also handle dragging cleanly above the very first visible item or below the last visible item
        val firstVis = visibleItems.first()
        val lastVis = visibleItems.last()
        if (overlayCenterY < firstVis.offset.toFloat() && curIdx > firstVis.index && firstVis.index in dragWorkingEntries.indices) {
            swapWorkingItem(curIdx, firstVis.index)
        } else if (overlayCenterY > (lastVis.offset + lastVis.size).toFloat() && curIdx < lastVis.index && lastVis.index in dragWorkingEntries.indices) {
            swapWorkingItem(curIdx, lastVis.index)
        }
    }

    // Continuous withFrameNanos auto-scroll loop while dragging inside the visible top/bottom edge
    // hot zones — keeps scrolling smoothly even when the finger is held stationary, never stalls near top.
    LaunchedEffect(draggedStableKey) {
        val activeKey = draggedStableKey ?: return@LaunchedEffect
        var lastFrameNs = 0L
        while (draggedStableKey == activeKey) {
            val frameNs = withFrameNanos { it }
            val dtSec = if (lastFrameNs == 0L) {
                0.016f
            } else {
                ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            }
            lastFrameNs = frameNs

            val vpHeight = listViewportHeightPx
            if (vpHeight > dragRowHeightPx + 1f) {
                val overlayTop = dragOverlayTopPx
                val overlayBottom = overlayTop + dragRowHeightPx

                val scrollSpeedPxPerSec = when {
                    overlayTop < edgeHotzonePx && listState.canScrollBackward -> {
                        val intensity = ((edgeHotzonePx - overlayTop) / edgeHotzonePx).coerceIn(0.12f, 1.0f)
                        -(maxAutoScrollSpeedPxPerSec * intensity * intensity.coerceAtLeast(0.35f))
                    }
                    overlayBottom > vpHeight - edgeHotzonePx && listState.canScrollForward -> {
                        val intensity = ((overlayBottom - (vpHeight - edgeHotzonePx)) / edgeHotzonePx).coerceIn(0.12f, 1.0f)
                        +(maxAutoScrollSpeedPxPerSec * intensity * intensity.coerceAtLeast(0.35f))
                    }
                    else -> 0f
                }

                if (scrollSpeedPxPerSec != 0f) {
                    val consumed = listState.scrollBy(scrollSpeedPxPerSec * dtSec)
                    if (consumed != 0f) {
                        evaluateSwapForOverlayPosition()
                    }
                }
            }
        }
    }

    // Pre-position instantaneously before first reveal and sync on actual track changes
    // (skipping when dragging or when currentQueueIndex shifted due to our own committed reorder).
    LaunchedEffect(currentQueueIndex) {
        if (draggedStableKey != null) return@LaunchedEffect
        val suppressed = suppressNextAutoScrollIndex
        if (suppressed != null && suppressed == currentQueueIndex) {
            suppressNextAutoScrollIndex = null
            hasInitialPositioned = true
            return@LaunchedEffect
        }
        suppressNextAutoScrollIndex = null
        val entries = latestSourceEntries
        if (currentQueueIndex in entries.indices) {
            listState.scrollToItem(index = currentQueueIndex, scrollOffset = 0)
        }
        hasInitialPositioned = true
    }

    // Soft top-edge dissolve right below the header matching the bottom fade (fades in smoothly as user scrolls down)
    val showTopListFade by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 2
        }
    }
    val topListFadeAlpha by animateFloatAsState(
        targetValue = if (showTopListFade) 1f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 160),
        label = "queue_top_edge_fade_alpha"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        if (displayEntries.isEmpty()) {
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
            // Constrain the Queue list viewport cleanly ABOVE visible bottom playback controls
            // (expands automatically to full height the moment controls collapse on drag start!)
            val effectiveViewportBottomPad = if (isDraggingActive) 0.dp else visibleBottomChromeDp
            val listInnerBottomPad = if (effectiveViewportBottomPad > 1.dp) {
                20.dp
            } else {
                bottomContentPadding.coerceAtMost(96.dp)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = effectiveViewportBottomPad)
                    .onSizeChanged { sz ->
                        if (sz.height > 0) listViewportHeightPx = sz.height.toFloat()
                    }
                    // Parent-level drag-handle gesture detector: survives all LazyColumn swaps/edge scrolls
                    // and works strictly in exact viewport-local coordinates with zero interference outside the handle.
                    .pointerInput(listState) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.position.x > dragHandleHitEndPx) {
                                return@awaitEachGesture
                            }
                            val hitItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                down.position.y >= info.offset.toFloat() &&
                                    down.position.y <= (info.offset + info.size).toFloat()
                            } ?: return@awaitEachGesture

                            val snapshot = latestSourceEntries
                            if (hitItem.index !in snapshot.indices) return@awaitEachGesture
                            val targetEntry = snapshot[hitItem.index]

                            down.consume()
                            dragWorkingEntries.clear()
                            dragWorkingEntries.addAll(snapshot)
                            dragOriginIndex = hitItem.index
                            dragCurrentIndex = hitItem.index
                            dragDisplayCurrentQueueIndex = latestCurrentQueueIndex
                            draggedEntrySnapshot = targetEntry
                            dragRowHeightPx = hitItem.size.toFloat().coerceAtLeast(defaultRowHeightPx)
                            val fingerOffsetInRow = (down.position.y - hitItem.offset.toFloat())
                                .coerceIn(0f, dragRowHeightPx)
                            val maxTop = (listViewportHeightPx - dragRowHeightPx).coerceAtLeast(0f)
                            dragOverlayTopPx = hitItem.offset.toFloat().coerceIn(0f, maxTop)
                            draggedStableKey = targetEntry.stableKey

                            // Auto-collapse bottom playback controls the moment a drag begins
                            latestOnDraggingStateChange(true)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) break
                                    change.consume()

                                    val liveMaxTop = (listViewportHeightPx - dragRowHeightPx).coerceAtLeast(0f)
                                    val nextTop = (change.position.y - fingerOffsetInRow).coerceIn(0f, liveMaxTop)
                                    if (abs(nextTop - dragOverlayTopPx) > 0.25f) {
                                        dragOverlayTopPx = nextTop
                                        evaluateSwapForOverlayPosition()
                                    }
                                }
                            } finally {
                                val finalFrom = dragOriginIndex
                                val finalTo = dragCurrentIndex
                                val projectedCurrent = dragDisplayCurrentQueueIndex
                                draggedStableKey = null
                                draggedEntrySnapshot = null
                                dragOriginIndex = -1
                                dragCurrentIndex = -1
                                dragWorkingEntries.clear()
                                latestOnDraggingStateChange(false)

                                if (finalFrom >= 0 && finalTo >= 0 && finalFrom != finalTo) {
                                    suppressNextAutoScrollIndex = projectedCurrent
                                    latestOnMoveQueueItem(finalFrom, finalTo)
                                }
                            }
                        }
                    }
            ) {
                // Soft top-edge vertical alpha dissolve right under the Queue header
                LazyColumn(
                    state = listState,
                    userScrollEnabled = !isDraggingActive,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            alpha = if (hasInitialPositioned) 1f else 0f
                        }
                        .drawWithContent {
                            drawContent()
                            if (topListFadeAlpha > 0.01f && size.height > 28f) {
                                val fadePx = 24.dp.toPx().coerceAtMost(size.height * 0.16f)
                                val fadeFrac = (fadePx / size.height).coerceIn(0.02f, 0.20f)
                                val topAlpha = 1f - topListFadeAlpha
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.00f to Color.Black.copy(alpha = topAlpha),
                                        (fadeFrac * 0.45f) to Color.Black.copy(alpha = (topAlpha + 0.55f * topListFadeAlpha).coerceIn(0f, 1f)),
                                        fadeFrac to Color.Black,
                                        1.00f to Color.Black
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                        .nestedScroll(scrollChromeConnection),
                    contentPadding = PaddingValues(
                        start = 8.dp,
                        end = 8.dp,
                        top = 6.dp,
                        bottom = listInnerBottomPad
                    )
                ) {
                    itemsIndexed(
                        items = displayEntries,
                        key = { _, entry -> entry.stableKey }
                    ) { index, entry ->
                        val item = entry.track
                        val isCurrent = index == effectiveCurrentQueueIndex
                        val isHistory = index < effectiveCurrentQueueIndex
                        val isBeingDragged = draggedStableKey == entry.stableKey
                        val latestIndex by rememberUpdatedState(index)
                        val swipeOffset = remember(entry.stableKey) { Animatable(0f) }
                        val rowAlpha = remember(entry.stableKey) { Animatable(1f) }
                        val rowHeightFraction = remember(entry.stableKey) { Animatable(1f) }
                        var rowWidthPx by remember(entry.stableKey) { mutableFloatStateOf(0f) }
                        var rowHeightMeasuredPx by remember(entry.stableKey) {
                            mutableFloatStateOf(defaultRowHeightPx)
                        }
                        var isDismissing by remember(entry.stableKey) { mutableStateOf(false) }

                        fun triggerSmoothRemove(directionSign: Float) {
                            if (isDismissing || isDraggingActive) return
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
                                val liveIdx = latestSourceEntries.indexOfFirst { it.stableKey == entry.stableKey }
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

                        val hierarchyAlpha = when {
                            isBeingDragged -> 0f // Exact single-row-height blank slot while elevated overlay renders above
                            isHistory -> 0.50f
                            else -> 1f
                        }
                        val rowSurfaceColor = if (isCurrent && !isBeingDragged) palette.activeRowBg else Color.Transparent
                        var rowBoundsInWindow by remember(entry.stableKey) { mutableStateOf<Rect?>(null) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isBeingDragged) {
                                        Modifier
                                    } else {
                                        Modifier.animateItem(
                                            fadeInSpec = tween(if (reducedMotion) 0 else 150),
                                            placementSpec = spring(
                                                dampingRatio = 0.88f,
                                                stiffness = 460f
                                            ),
                                            fadeOutSpec = tween(if (reducedMotion) 0 else 130)
                                        )
                                    }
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
                                    alpha = rowAlpha.value * hierarchyAlpha
                                }
                        ) {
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
                                border = if (isCurrent && !isBeingDragged) {
                                    BorderStroke(0.75.dp, palette.onBackdrop.copy(alpha = 0.14f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationX = currentSwipeX
                                    }
                                    .pointerInput(entry.stableKey, isDraggingActive, isDismissing) {
                                        if (isDraggingActive || isDismissing) return@pointerInput
                                        val touchSlop = viewConfiguration.touchSlop
                                        val velocityTracker = VelocityTracker()
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            if (down.position.x <= with(density) { 44.dp.toPx() }) {
                                                return@awaitEachGesture
                                            }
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
                                        enabled = !isDraggingActive && !isDismissing,
                                        onClick = { onSelectQueueIndex(latestIndex) },
                                        onLongClick = {
                                            if (itemMenuHandler != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                itemMenuHandler.openTrack(item, rowBoundsInWindow)
                                            }
                                        }
                                    )
                            ) {
                                QueueTrackRowContent(
                                    track = item,
                                    isCurrent = isCurrent,
                                    isFloatingDragged = false,
                                    palette = palette,
                                    onRemoveClick = { triggerSmoothRemove(-1f) }
                                )
                            }
                        }
                    }
                }

                // Dedicated elevated floating overlay layer for the actively dragged row:
                // stays strictly clamped inside the visible list viewport, never flickers or recycles at edges!
                val activeDraggedEntry = draggedEntrySnapshot
                if (isDraggingActive && activeDraggedEntry != null) {
                    val isDraggedCurrent = dragCurrentIndex == effectiveCurrentQueueIndex
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .offset { IntOffset(0, dragOverlayTopPx.roundToInt()) }
                            .zIndex(10f)
                            .graphicsLayer {
                                scaleX = 1.02f
                                scaleY = 1.02f
                            }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.draggedRowBg,
                            shadowElevation = 14.dp,
                            tonalElevation = 8.dp,
                            border = BorderStroke(1.dp, palette.onBackdrop.copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QueueTrackRowContent(
                                track = activeDraggedEntry.track,
                                isCurrent = isDraggedCurrent,
                                isFloatingDragged = true,
                                palette = palette,
                                onRemoveClick = {}
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRowContent(
    track: Track,
    isCurrent: Boolean,
    isFloatingDragged: Boolean,
    palette: NowPlayingPalette,
    onRemoveClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MaterialSymbolsRounded.DragHandle,
                contentDescription = "Drag to reorder",
                tint = if (isFloatingDragged) palette.onBackdrop else palette.onBackdropMuted,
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
            // Match TrackListItem's 256px shared memory cache key so visible Queue covers render on frame 0
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 10.dp,
                targetSizePx = 256,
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
            if (isCurrent && !isFloatingDragged) {
                Text(
                    text = track.title,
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
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent || isFloatingDragged) FontWeight.SemiBold else FontWeight.Medium,
                    color = palette.onBackdrop,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        IconButton(
            onClick = onRemoveClick,
            enabled = !isFloatingDragged,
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

// --- Tab 3: Lyrics Panel (Time-Synced LRC Auto-Scroll with 5s Manual Scroll Pause + Static Fallback) ---

@Composable
private fun LyricsProviderChipDropdown(
    activeProvider: LyricsProvider,
    availableProviders: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
    isLoading: Boolean,
    palette: NowPlayingPalette,
    onSelectProvider: (LyricsProvider) -> Unit,
    backdrop: LiquidGlassBackdropState? = null,
    underlayBackdrop: LiquidGlassBackdropState? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkTheme.current
    val menuItemColor = if (isDark) Color.White else Color.Black
    val menuSubtitleColor = menuItemColor.copy(alpha = 0.65f)
    val liquidGlass = LocalLiquidGlassEnabled.current
    val reducedMotion = com.amil.treblewave.ui.motion.LocalReducedMotion.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    fun providerLabel(p: LyricsProvider): String =
        if (p == LyricsProvider.AUTO) strings.labelProviderAuto else p.label
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    val chipTouchState = rememberLiquidGlassTouchState()
    val chipScale by animateFloatAsState(
        targetValue = if (!reducedMotion && chipTouchState.isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lyrics_provider_scale"
    )
    val chipInteraction = remember { MutableInteractionSource() }
    val chipShape = RoundedCornerShape(50)
    Box(
        modifier = modifier.onGloballyPositioned { anchorBounds = it.boundsInWindow() }
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .graphicsLayer {
                        scaleX = chipScale
                        scaleY = chipScale
                    }
                    .liquidGlassTouchObserver(chipTouchState, enabled = liquidGlass)
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = chipShape,
                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                                isDark = palette.isDarkBackdrop,
                                borderWidth = 0.9.dp,
                                strength = 1.0f,
                                backdrop = backdrop,
                                underlayBackdrop = underlayBackdrop,
                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                cornerRadius = 18.dp,
                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop)
                            )
                        } else {
                            Modifier
                                .clip(chipShape)
                                .background(palette.chipContainer, chipShape)
                                .border(BorderStroke(1.dp, palette.divider), chipShape)
                        }
                    )
                    .clickable(
                        interactionSource = chipInteraction,
                        indication = null,
                        onClick = { expanded = true }
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 1.8.dp,
                        color = palette.onBackdrop
                    )
                } else {
                    Icon(
                        imageVector = MaterialSymbolsRounded.LyricsFilled,
                        contentDescription = null,
                        tint = palette.onBackdrop,
                        modifier = Modifier.size(16.dp)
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
    onToggleSelectLine: (Int) -> Unit = {},
    lyricsOffsetMs: Long = 0L,
    onLyricsOffsetChange: (Long) -> Unit = {}
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    var chromeInteractionNonce by remember(trackKey) { mutableStateOf(0) }
    var isProviderBarDimmed by remember(trackKey) { mutableStateOf(false) }
    var showLyricsOffsetSheet by remember(trackKey) { mutableStateOf(false) }
    var offsetChangeNonce by remember(trackKey) { mutableLongStateOf(0L) }
    val latestOnScrollDirectionChange by rememberUpdatedState(onScrollDirectionChange)
    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)

    LaunchedEffect(lyricsOffsetMs) {
        offsetChangeNonce++
    }
    LaunchedEffect(isSelectionMode) {
        if (isSelectionMode) {
            showLyricsOffsetSheet = false
        }
    }

    val effectiveLyricsPositionMs = (currentPositionMs - lyricsOffsetMs).coerceAtLeast(0L)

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

    var isLyricsSyncPaused by remember(trackKey) { mutableStateOf(false) }
    var syncTriggerNonce by remember(trackKey) { mutableIntStateOf(0) }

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

    // Unified Box: lyrics viewport spans full height while top pills sample the cached
    // [nowPlayingGlassBackdrop] directly (zero 120Hz full-screen LazyColumn re-recording!).
    val nowPlayingGlassBackdrop = LocalNowPlayingLiquidGlassBackdrop.current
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
                        imageVector = MaterialSymbolsRounded.LyricsFilled,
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
                            onSelectProvider = onSelectProvider,
                            backdrop = null,
                            underlayBackdrop = nowPlayingGlassBackdrop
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
                    currentPositionMs = effectiveLyricsPositionMs,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isSeeking = isSeeking,
                    seekNonce = seekNonce + offsetChangeNonce,
                    onBackdrop = palette.onBackdrop,
                    onBackdropVariant = palette.onBackdropVariant,
                    onBackdropMuted = palette.onBackdropMuted,
                    isDarkBackdrop = palette.isDarkBackdrop,
                    chipSelectedContainer = palette.chipSelectedContainer,
                    useTextShadow = palette.useTextShadow,
                    onSeekTo = { lineTimeMs ->
                        onSeekTo((lineTimeMs + lyricsOffsetMs).coerceAtLeast(0L))
                    },
                    onUserInteraction = { chromeInteractionNonce++ },
                    onScrollDirectionChange = onScrollDirectionChange,
                    isBottomChromeVisible = isBottomChromeVisible,
                    bottomContentPadding = bottomContentPadding,
                    topContentPadding = 60.dp,
                    isSelectionMode = isSelectionMode,
                    selectedLineIndices = selectedLineIndices,
                    onToggleSelectLine = onToggleSelectLine,
                    syncToActiveNonce = syncTriggerNonce,
                    onAutoScrollPausedChange = { paused -> isLyricsSyncPaused = paused },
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

        // Floating Lyrics top bar: Provider switcher (Auto), Sync pill, Offset, and Share button
        // All live in the exact same Row with identical 36.dp height and true optical Liquid Glass refraction.
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isSelectionMode) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            if (isSelectionMode) {
                val selPromptShape = RoundedCornerShape(50)
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = selPromptShape,
                                    fillColor = Color(0xFF1A1A1A).copy(alpha = 0.86f),
                                    isDark = true,
                                    borderWidth = 0.9.dp,
                                    backdrop = nowPlayingGlassBackdrop,
                                    tier = LiquidGlassTier.ELEVATED_READABLE,
                                    cornerRadius = 18.dp,
                                    tintColor = Color(0xFF121620)
                                )
                            } else {
                                Modifier
                                    .clip(selPromptShape)
                                    .background(Color(0xFF1A1A1A).copy(alpha = 0.86f), selPromptShape)
                                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)), selPromptShape)
                            }
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = com.amil.treblewave.ui.i18n.LocalAppStrings.current.lyricsSelectPrompt,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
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
                    },
                    backdrop = nowPlayingGlassBackdrop,
                    modifier = Modifier.graphicsLayer { alpha = providerBarAlpha }
                )

                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(
                            visible = isLyricsSyncPaused && lyrics?.hasSyncedLyrics == true,
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.90f, animationSpec = tween(180)),
                            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.90f, animationSpec = tween(160))
                        ) {
                            val pillShape = RoundedCornerShape(50)
                            val syncTouch = rememberLiquidGlassTouchState()
                            val syncScale by animateFloatAsState(
                                targetValue = if (!reducedMotion && syncTouch.isPressed) 0.94f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                label = "lyrics_sync_scale"
                            )
                            val syncInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .graphicsLayer {
                                        scaleX = syncScale
                                        scaleY = syncScale
                                    }
                                    .liquidGlassTouchObserver(syncTouch, enabled = liquidGlass)
                                    .then(
                                        if (liquidGlass) {
                                            Modifier.liquidGlassPill(
                                                shape = pillShape,
                                                fillColor = LiquidGlassStyle.playerGlassControlFill(
                                                    isDarkBackdrop = palette.isDarkBackdrop,
                                                    selected = true
                                                ),
                                                isDark = palette.isDarkBackdrop,
                                                borderWidth = 0.9.dp,
                                                strength = 1.12f,
                                                backdrop = nowPlayingGlassBackdrop,
                                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                                cornerRadius = 18.dp,
                                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop, selected = true)
                                            )
                                        } else {
                                            Modifier
                                                .clip(pillShape)
                                                .background(
                                                    if (palette.isDarkBackdrop) Color.Black.copy(alpha = 0.72f) else palette.chipSelectedContainer,
                                                    pillShape
                                                )
                                                .border(BorderStroke(1.dp, palette.divider), pillShape)
                                        }
                                    )
                                    .clickable(
                                        interactionSource = syncInteraction,
                                        indication = null,
                                        onClick = {
                                            chromeInteractionNonce++
                                            syncTriggerNonce++
                                        }
                                    )
                                    .padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.LyricsFilled,
                                    contentDescription = strings.actionSyncLyrics,
                                    tint = palette.onBackdrop,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = strings.actionSyncLyrics,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.onBackdrop,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (lyrics?.hasSyncedLyrics == true) {
                            val hasCustomOffset = lyricsOffsetMs != 0L
                            val offsetPillShape = if (hasCustomOffset) RoundedCornerShape(50) else CircleShape
                            val offsetTouch = rememberLiquidGlassTouchState()
                            val offsetScale by animateFloatAsState(
                                targetValue = if (!reducedMotion && offsetTouch.isPressed) 0.92f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                label = "lyrics_offset_scale"
                            )
                            val offsetInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .then(
                                        if (hasCustomOffset) {
                                            Modifier.height(36.dp)
                                        } else {
                                            Modifier.size(36.dp)
                                        }
                                    )
                                    .graphicsLayer {
                                        alpha = if (hasCustomOffset) 1f else providerBarAlpha
                                        scaleX = offsetScale
                                        scaleY = offsetScale
                                    }
                                    .liquidGlassTouchObserver(offsetTouch, enabled = liquidGlass)
                                    .then(
                                        if (liquidGlass) {
                                            Modifier.liquidGlassPill(
                                                shape = offsetPillShape,
                                                fillColor = LiquidGlassStyle.playerGlassControlFill(
                                                    isDarkBackdrop = palette.isDarkBackdrop,
                                                    selected = hasCustomOffset
                                                ),
                                                isDark = palette.isDarkBackdrop,
                                                borderWidth = 0.9.dp,
                                                strength = if (hasCustomOffset) 1.12f else 1.0f,
                                                backdrop = nowPlayingGlassBackdrop,
                                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                                cornerRadius = 18.dp,
                                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop, selected = hasCustomOffset)
                                            )
                                        } else {
                                            Modifier
                                                .clip(offsetPillShape)
                                                .background(
                                                    if (hasCustomOffset) palette.chipSelectedContainer else palette.chipContainer,
                                                    offsetPillShape
                                                )
                                                .border(BorderStroke(1.dp, palette.divider), offsetPillShape)
                                        }
                                    )
                                    .clickable(
                                        interactionSource = offsetInteraction,
                                        indication = null,
                                        onClick = {
                                            chromeInteractionNonce++
                                            showLyricsOffsetSheet = true
                                        }
                                    )
                                    .padding(horizontal = if (hasCustomOffset) 11.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Timer,
                                    contentDescription = strings.lyricsOffsetTitle,
                                    tint = palette.onBackdrop,
                                    modifier = Modifier.size(16.dp)
                                )
                                if (hasCustomOffset) {
                                    val sign = if (lyricsOffsetMs >= 0L) "+" else "-"
                                    val badgeText = String.format(
                                        Locale.US,
                                        "%s%.1fs",
                                        sign,
                                        abs(lyricsOffsetMs) / 1000.0
                                    )
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.onBackdrop,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (hasShareableLyrics) {
                            val shareTouch = rememberLiquidGlassTouchState()
                            val shareScale by animateFloatAsState(
                                targetValue = if (!reducedMotion && shareTouch.isPressed) 0.90f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                label = "lyrics_share_scale"
                            )
                            val shareInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .graphicsLayer {
                                        alpha = providerBarAlpha
                                        scaleX = shareScale
                                        scaleY = shareScale
                                    }
                                    .liquidGlassTouchObserver(shareTouch, enabled = liquidGlass)
                                    .then(
                                        if (liquidGlass) {
                                            Modifier.liquidGlassPill(
                                                shape = CircleShape,
                                                fillColor = LiquidGlassStyle.playerGlassControlFill(palette.isDarkBackdrop),
                                                isDark = palette.isDarkBackdrop,
                                                borderWidth = 0.9.dp,
                                                strength = 1.0f,
                                                backdrop = nowPlayingGlassBackdrop,
                                                tier = LiquidGlassTier.CLEAR_FLOATING,
                                                cornerRadius = 18.dp,
                                                tintColor = LiquidGlassStyle.playerOpticalTint(palette.isDarkBackdrop)
                                            )
                                        } else {
                                            Modifier
                                                .clip(CircleShape)
                                                .background(palette.chipContainer, CircleShape)
                                                .border(BorderStroke(1.dp, palette.divider), CircleShape)
                                        }
                                    )
                                    .clickable(
                                        interactionSource = shareInteraction,
                                        indication = null,
                                        onClick = {
                                            chromeInteractionNonce++
                                            onEnterSelectionMode()
                                        }
                                    ),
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

    if (showLyricsOffsetSheet && lyrics?.hasSyncedLyrics == true && !isSelectionMode) {
        LyricsOffsetBottomSheet(
            offsetMs = lyricsOffsetMs,
            onOffsetChange = { newOffsetMs ->
                chromeInteractionNonce++
                onLyricsOffsetChange(newOffsetMs)
            },
            onDismiss = { showLyricsOffsetSheet = false }
        )
    }
}

@Composable
private fun LyricsOffsetBottomSheet(
    offsetMs: Long,
    onOffsetChange: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    val maxMs = AppPreferences.MAX_LYRICS_OFFSET_MS
    val clampedOffsetMs = offsetMs.coerceIn(-maxMs, maxMs)
    val sign = if (clampedOffsetMs >= 0L) "+" else "-"
    val formattedReadout = String.format(Locale.US, "%s%.1f s", sign, abs(clampedOffsetMs) / 1000.0)

    LiquidGlassBottomSheet(
        onDismissRequest = onDismiss,
        dimBackdrop = false,
        forceDark = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(top = 6.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.lyricsOffsetTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.lyricsOffsetHelper,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                }

                LiquidGlassActionPillButton(
                    onClick = { onOffsetChange(0L) },
                    enabled = clampedOffsetMs != 0L,
                    forceDarkGlass = true,
                    height = 34.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    contentColor = Color.White
                ) {
                    Text(
                        text = strings.lyricsOffsetReset,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = formattedReadout,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassCircleButton(
                    onClick = { onOffsetChange((clampedOffsetMs - 100L).coerceIn(-maxMs, maxMs)) },
                    enabled = clampedOffsetMs > -maxMs,
                    size = 38.dp,
                    forceDarkGlass = true,
                    contentColor = Color.White
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Minus,
                        contentDescription = "-0.1s",
                        modifier = Modifier.size(18.dp)
                    )
                }

                KyantLiquidSlider(
                    value = (clampedOffsetMs / 100L).toFloat(),
                    onValueChange = { step ->
                        val nextMs = (step.roundToInt() * 100L).coerceIn(-maxMs, maxMs)
                        if (nextMs != clampedOffsetMs) {
                            onOffsetChange(nextMs)
                        }
                    },
                    valueRange = -(maxMs / 100L).toFloat()..(maxMs / 100L).toFloat(),
                    backdrop = com.amil.treblewave.ui.theme.LocalNowPlayingLiquidGlassBackdrop.current?.backdrop,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                    thumbColor = Color.White,
                    modifier = Modifier.weight(1f)
                )

                LiquidGlassCircleButton(
                    onClick = { onOffsetChange((clampedOffsetMs + 100L).coerceIn(-maxMs, maxMs)) },
                    enabled = clampedOffsetMs < maxMs,
                    size = 38.dp,
                    forceDarkGlass = true,
                    contentColor = Color.White
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Add,
                        contentDescription = "+0.1s",
                        modifier = Modifier.size(18.dp)
                    )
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
    onSelectCustomDurationMs: (Long) -> Unit = { ms ->
        val mins = ((ms + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        onSelectMinutes(mins)
    },
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    anchorBoundsInWindow: Rect? = null
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val menuItemColor = if (isDark) Color.White else Color.Black
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val presetMinutes = listOf(5, 15, 30, 45, 60)
    var showCustomDialog by remember { mutableStateOf(false) }

    if (showCustomDialog) {
        var minutesInput by remember { mutableStateOf("") }
        var secondsInput by remember { mutableStateOf("") }
        val mins = minutesInput.toLongOrNull()?.coerceIn(0L, 999L) ?: 0L
        val secs = secondsInput.toLongOrNull()?.coerceIn(0L, 999L) ?: 0L
        val totalMs = (mins * 60L + secs) * 1_000L

        OpaqueModalDialog(
            title = strings.sleepTimerCustom,
            onDismissRequest = { showCustomDialog = false },
            content = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = minutesInput,
                        onValueChange = { raw ->
                            minutesInput = raw.filter { it.isDigit() }.take(3)
                        },
                        label = { Text(strings.sleepTimerMinutesLabel) },
                        placeholder = { Text("0") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = opaqueDialogTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = secondsInput,
                        onValueChange = { raw ->
                            secondsInput = raw.filter { it.isDigit() }.take(2)
                        },
                        label = { Text(strings.sleepTimerSecondsLabel) },
                        placeholder = { Text("0") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = opaqueDialogTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
            },
            actions = {
                LiquidGlassActionPillButton(
                    onClick = { showCustomDialog = false },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(strings.actionCancel, style = MaterialTheme.typography.labelLarge)
                }
                LiquidGlassActionPillButton(
                    onClick = {
                        if (totalMs > 0L) {
                            showCustomDialog = false
                            onSelectCustomDurationMs(totalMs)
                        }
                    },
                    enabled = totalMs > 0L,
                    primary = true,
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = strings.sleepTimerStart,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
        return
    }

    com.amil.treblewave.ui.theme.LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismiss,
        anchorBoundsInWindow = anchorBoundsInWindow,
        minWidth = 264.dp,
        maxWidth = 320.dp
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

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Timer,
                            contentDescription = null,
                            tint = menuItemColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.sleepTimerCustom,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = menuItemColor
                        )
                    }
                },
                onClick = { showCustomDialog = true }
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
