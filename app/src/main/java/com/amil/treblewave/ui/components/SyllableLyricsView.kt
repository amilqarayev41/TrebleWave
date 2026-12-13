package com.amil.treblewave.ui.components

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.domain.model.SyncedLyricLine
import com.amil.treblewave.domain.model.SyncedLyricWord
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.liquidGlassSheen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private data class MeasuredSyllableToken(
    val layoutResult: TextLayoutResult,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val startTimeMs: Long,
    val endTimeMs: Long
)

private data class MeasuredSyllableLineLayout(
    val tokens: List<MeasuredSyllableToken>,
    val totalHeightPx: Float
)

/**
 * Locked 60/120fps syllable-synced lyrics view with:
 * - Dynamic AnimatedVisibility expand/collapse for background vocals / ad-libs (hidden on inactive lines)
 * - Duet voice alignment (left-aligned v1, right-aligned v2 including their background vocals)
 * - Progressive distance-based depth-of-field blur on API 31+ (instantly un-blurring on touch/scroll)
 * - Bold top-anchored typography (27.sp Bold main, 20.sp SemiBold background, anchored ~22% from top)
 * - Width-clamped feathered sweep + immediate onset luminance & soft luminous glow so narrow
 *   single-character sustained words ("I", "a") illuminate right on cue
 */
@Composable
internal fun SyllableLyricsView(
    trackKey: String,
    syncedLines: List<SyncedLyricLine>,
    sourceLabel: String?,
    currentPositionMs: Long,
    isPlaying: Boolean,
    onBackdrop: Color,
    onBackdropVariant: Color,
    onBackdropMuted: Color,
    isDarkBackdrop: Boolean,
    chipSelectedContainer: Color,
    useTextShadow: Boolean,
    onSeekTo: (Long) -> Unit,
    onUserInteraction: () -> Unit = {},
    playbackSpeed: Float = 1f,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val preparedLines = remember(syncedLines) {
        InnerTubeParser.fillLineEndTimes(syncedLines)
    }

    // Primary anchor index driven by throttled ExoPlayer position (controls auto-scroll & distance blur)
    val primaryActiveIndex = remember(currentPositionMs, preparedLines) {
        if (preparedLines.isEmpty()) {
            -1
        } else {
            val lookaheadMs = currentPositionMs + 140L
            preparedLines.indexOfLast { it.timeMs <= lookaheadMs }
        }
    }

    val firstLineStartMs = preparedLines.firstOrNull()?.timeMs ?: 0L
    val showIntroDots = firstLineStartMs >= 4_200L && currentPositionMs < firstLineStartMs - 180L

    val listState = rememberLazyListState()
    var isProgrammaticScroll by remember(trackKey) { mutableStateOf(false) }
    var isAutoScrollPaused by remember(trackKey) { mutableStateOf(false) }
    var isUserTouching by remember(trackKey) { mutableStateOf(false) }
    var lastManualScrollTimestamp by remember(trackKey) { mutableLongStateOf(0L) }

    val firstVisibleLineIndex by remember(listState) {
        derivedStateOf { (listState.firstVisibleItemIndex - 1).coerceAtLeast(0) }
    }

    // Un-blur every line instantly while user touches, manually scrolls, or browses ahead
    val suppressBlur = isAutoScrollPaused || isUserTouching || (listState.isScrollInProgress && !isProgrammaticScroll)

    val verticalEdgeFadeModifier = remember {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val topFadePx = 46.dp.toPx().coerceAtMost(size.height * 0.14f)
                val bottomFadePx = 56.dp.toPx().coerceAtMost(size.height * 0.18f)
                if (size.height > topFadePx + bottomFadePx + 4f) {
                    val topFrac = (topFadePx / size.height).coerceIn(0.03f, 0.16f)
                    val bottomFrac = (bottomFadePx / size.height).coerceIn(0.04f, 0.20f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            topFrac to Color.Black,
                            (1f - bottomFrac) to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
            }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            isAutoScrollPaused = true
            lastManualScrollTimestamp = System.currentTimeMillis()
            onUserInteraction()
        } else if (!listState.isScrollInProgress && isAutoScrollPaused) {
            lastManualScrollTimestamp = System.currentTimeMillis()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(trackKey) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    isUserTouching = true
                    onUserInteraction()
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        if (event.changes.none { it.pressed }) {
                            isUserTouching = false
                            break
                        }
                    }
                }
            }
    ) {
        // Top-anchored focal position (~22% down from top so ~78% showcases upcoming lyrics)
        val upperAnchorOffsetPx = with(density) { (maxHeight * 0.22f).toPx().roundToInt() }

        suspend fun scrollToActiveLine(targetLineIdx: Int) {
            if (preparedLines.isEmpty()) return
            val itemIndex = (targetLineIdx.coerceAtLeast(0) + 1)
            isProgrammaticScroll = true
            runCatching {
                listState.animateScrollToItem(
                    index = itemIndex,
                    scrollOffset = -upperAnchorOffsetPx
                )
            }
            isProgrammaticScroll = false
        }

        LaunchedEffect(isAutoScrollPaused, lastManualScrollTimestamp, listState.isScrollInProgress) {
            if (isAutoScrollPaused && !listState.isScrollInProgress) {
                delay(4_500L)
                isAutoScrollPaused = false
                scrollToActiveLine(primaryActiveIndex)
            }
        }

        LaunchedEffect(primaryActiveIndex, trackKey) {
            if (!isAutoScrollPaused && !listState.isScrollInProgress && primaryActiveIndex >= 0) {
                scrollToActiveLine(primaryActiveIndex)
            }
        }

        val baseShadow = remember(useTextShadow) {
            if (useTextShadow) {
                Shadow(
                    color = Color.Black.copy(alpha = 0.48f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f
                )
            } else {
                null
            }
        }

        val activeInterludeAfterIndex = remember(primaryActiveIndex, currentPositionMs, preparedLines) {
            if (primaryActiveIndex !in preparedLines.indices) {
                -1
            } else {
                val cur = preparedLines[primaryActiveIndex]
                val nextStart = preparedLines.getOrNull(primaryActiveIndex + 1)?.timeMs
                val curEnd = cur.endTimeMs ?: nextStart ?: (cur.timeMs + 3_500L)
                val gap = if (nextStart != null) nextStart - curEnd else 0L
                if (gap >= 4_200L && nextStart != null &&
                    currentPositionMs >= curEnd + 120L &&
                    currentPositionMs < nextStart - 150L
                ) {
                    primaryActiveIndex
                } else {
                    -1
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(verticalEdgeFadeModifier),
            contentPadding = PaddingValues(
                top = 24.dp,
                bottom = 220.dp
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Item 0: Optional intro breathing dots when song starts with an instrumental intro
            item(key = "lyrics_intro_dots", contentType = "intro_dots") {
                AnimatedVisibility(
                    visible = showIntroDots,
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(240)) + shrinkVertically(tween(260))
                ) {
                    InterludeBreathingDots(
                        startMs = 0L,
                        endMs = firstLineStartMs.coerceAtLeast(1L),
                        reportedPositionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        color = onBackdrop,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
            }

            itemsIndexed(
                items = preparedLines,
                key = { index, line -> "lyr_${trackKey}_${line.timeMs}_$index" },
                contentType = { _, line -> if (line.hasBackgroundVocal) "lyric_line_bg" else "lyric_line" }
            ) { index, line ->
                val lineEndMs = line.endTimeMs
                    ?: preparedLines.getOrNull(index + 1)?.timeMs
                    ?: (line.timeMs + 3_500L)
                val nextLineStartMs = preparedLines.getOrNull(index + 1)?.timeMs
                val gapAfterMs = if (nextLineStartMs != null) nextLineStartMs - lineEndMs else 0L

                val isPrimary = index == primaryActiveIndex
                val isOverlappingActive = primaryActiveIndex >= 0 &&
                    line.isNativeSyllableSynced &&
                    currentPositionMs + 140L >= line.timeMs &&
                    currentPositionMs <= lineEndMs + 140L

                val isInInterludeAfter = index == activeInterludeAfterIndex

                val isActive = (isPrimary || isOverlappingActive) && !isInInterludeAfter
                val isPast = (primaryActiveIndex >= 0 && index < primaryActiveIndex && !isOverlappingActive) || isInInterludeAfter

                // Strict visual distance from the current focal element (active line OR active interlude dots)
                val distance = when {
                    isActive -> 0
                    activeInterludeAfterIndex >= 0 -> {
                        if (index <= activeInterludeAfterIndex) {
                            (activeInterludeAfterIndex - index) + 1
                        } else {
                            index - activeInterludeAfterIndex
                        }
                    }
                    showIntroDots -> index + 1
                    primaryActiveIndex < 0 -> index
                    else -> abs(index - primaryActiveIndex)
                }

                // Dynamic background vocal lifecycle:
                // - Expands smoothly ~280ms before bgStartMs (or right when parent line activates)
                // - Stays visible until BOTH parent line AND background vocal finish (+420ms grace),
                //   even when entering an interlude gap
                // - When a past line above the active focal line finishes its sub-lyric, we fade its
                //   opacity to 0 while holding layout height until it scrolls off the top viewport edge,
                //   completely eliminating upward layout jumps and clipped/squished frames!
                val bgStartMs = line.backgroundStartTimeMs ?: line.timeMs
                val bgEndMs = line.backgroundEndTimeMs ?: lineEndMs
                val bgFinishMs = maxOf(bgEndMs, lineEndMs)
                val bgContentActive = line.hasBackgroundVocal && (
                    (isActive && bgStartMs <= line.timeMs + 420L) ||
                        (currentPositionMs >= bgStartMs - 280L && currentPositionMs <= bgFinishMs + 420L)
                    )
                val isDepartingAboveFocal = primaryActiveIndex >= 0 &&
                    index < primaryActiveIndex &&
                    index >= firstVisibleLineIndex &&
                    currentPositionMs > bgFinishMs + 420L &&
                    currentPositionMs < bgFinishMs + 4_500L
                val holdBackgroundSlot = line.hasBackgroundVocal && (bgContentActive || isDepartingAboveFocal)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (line.isOppositeVoice) Alignment.End else Alignment.Start
                ) {
                    LyricLineItem(
                        line = line,
                        isActive = isActive,
                        isPast = isPast,
                        distanceFromActive = distance,
                        suppressBlur = suppressBlur,
                        showBackgroundSlot = holdBackgroundSlot,
                        backgroundVisibleAlpha = if (bgContentActive) 1f else 0f,
                        reportedPositionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        onBackdrop = onBackdrop,
                        onBackdropVariant = onBackdropVariant,
                        baseShadow = baseShadow,
                        reducedMotion = reducedMotion,
                        onClickLine = {
                            isAutoScrollPaused = false
                            onUserInteraction()
                            onSeekTo(line.timeMs)
                            scope.launch { scrollToActiveLine(index) }
                        }
                    )

                    if (gapAfterMs >= 4_200L && nextLineStartMs != null) {
                        AnimatedVisibility(
                            visible = isInInterludeAfter,
                            enter = fadeIn(tween(300)) + expandVertically(
                                expandFrom = Alignment.Top,
                                clip = false,
                                animationSpec = tween(300, easing = FastOutSlowInEasing)
                            ),
                            exit = fadeOut(tween(240)) + shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                clip = false,
                                animationSpec = tween(260, easing = FastOutSlowInEasing)
                            )
                        ) {
                            InterludeBreathingDots(
                                startMs = lineEndMs,
                                endMs = nextLineStartMs,
                                reportedPositionMs = currentPositionMs,
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
                                color = onBackdrop,
                                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 4.dp)
                            )
                        }
                    }
                }
            }

            sourceLabel?.takeIf { it.isNotBlank() }?.let { src ->
                item(key = "lyrics_source_footer", contentType = "footer") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = src,
                        style = MaterialTheme.typography.labelSmall.copy(shadow = baseShadow),
                        color = onBackdropMuted,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        }

        // Floating "Sync" pill when manual scroll has paused auto-scroll
        AnimatedVisibility(
            visible = isAutoScrollPaused,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.90f, animationSpec = tween(160)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 16.dp)
        ) {
            val pillShape = RoundedCornerShape(50)
            Surface(
                onClick = {
                    isAutoScrollPaused = false
                    onUserInteraction()
                    scope.launch { scrollToActiveLine(primaryActiveIndex) }
                },
                shape = pillShape,
                color = if (liquidGlass) {
                    LiquidGlassStyle.playerGlassControlFill(isDarkBackdrop = isDarkBackdrop, selected = true)
                } else if (isDarkBackdrop) {
                    Color.Black.copy(alpha = 0.72f)
                } else {
                    chipSelectedContainer
                },
                contentColor = onBackdrop,
                border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = isDarkBackdrop) else null
            ) {
                Row(
                    modifier = Modifier
                        .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = isDarkBackdrop) else Modifier)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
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

@Composable
private fun LyricLineItem(
    line: SyncedLyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    suppressBlur: Boolean,
    showBackgroundSlot: Boolean,
    backgroundVisibleAlpha: Float,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onBackdrop: Color,
    onBackdropVariant: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean,
    onClickLine: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isNativeSyllableActive = isActive && line.isNativeSyllableSynced && line.words.isNotEmpty() && line.text.isNotBlank()
    val rightAlign = line.isOppositeVoice

    val targetScale = when {
        isActive -> 1.0f
        suppressBlur -> 0.94f
        distanceFromActive == 1 -> 0.92f
        else -> 0.88f
    }
    val targetAlpha = when {
        isActive -> 1.0f
        suppressBlur -> if (isPast) 0.58f else 0.76f
        distanceFromActive <= 1 -> if (isPast) 0.48f else 0.56f
        distanceFromActive == 2 -> if (isPast) 0.36f else 0.42f
        distanceFromActive == 3 -> 0.28f
        else -> 0.22f
    }
    val targetBlurDp = when {
        reducedMotion || suppressBlur || isActive || distanceFromActive <= 0 -> 0.dp
        distanceFromActive == 1 -> 1.6.dp
        distanceFromActive == 2 -> 3.2.dp
        distanceFromActive == 3 -> 4.8.dp
        else -> 6.2.dp
    }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessLow
            )
        },
        label = "lyric_line_scale"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else if (suppressBlur) 170 else 280),
        label = "lyric_line_alpha"
    )
    val animatedBlurDp by animateDpAsState(
        targetValue = targetBlurDp,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else if (suppressBlur) 170 else 280),
        label = "lyric_line_blur"
    )
    val animatedBgAlpha by animateFloatAsState(
        targetValue = backgroundVisibleAlpha,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 320, easing = FastOutSlowInEasing),
        label = "lyric_bg_alpha"
    )

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && animatedBlurDp > 0.1.dp) {
        Modifier.blur(radius = animatedBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    val displayText = line.text.ifBlank { "♪" }
    val cleanBgText = remember(line.backgroundText) {
        line.backgroundText
            ?.trim()
            ?.removePrefix("[bg:")?.removeSuffix("]")?.trim()
            ?.removeSurrounding("(", ")")?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource = interactionSource, pressedScale = 0.97f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClickLine
            )
            .then(blurModifier)
            .padding(horizontal = 24.dp, vertical = 3.dp)
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
                alpha = animatedAlpha
                clip = false
                transformOrigin = TransformOrigin(if (rightAlign) 1f else 0f, 0.5f)
            },
        horizontalAlignment = if (rightAlign) Alignment.End else Alignment.Start
    ) {
        // Main vocal line (27.sp Bold, tight 33.sp lineHeight, -0.3.sp letter spacing)
        if (isNativeSyllableActive) {
            SyllableTokenCanvas(
                lineKey = "main_${line.timeMs}",
                words = line.words,
                reportedPositionMs = reportedPositionMs,
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                isBackground = false,
                rightAlign = rightAlign,
                onBackdrop = onBackdrop,
                baseShadow = baseShadow,
                reducedMotion = reducedMotion
            )
        } else {
            Text(
                text = displayText,
                fontFamily = InterFontFamily,
                fontSize = 27.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.3).sp,
                fontWeight = FontWeight.Bold,
                textAlign = if (rightAlign) TextAlign.End else TextAlign.Start,
                color = if (isActive) onBackdrop else onBackdropVariant,
                style = TextStyle(shadow = if (isActive) baseShadow else null),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Smooth non-clipping background vocal sub-line (expands smoothly on cue, stays visible until
        // parent finishes, and fades out without jumping layout upward when departing past lines exit)
        if (line.hasBackgroundVocal) {
            AnimatedVisibility(
                visible = showBackgroundSlot,
                enter = if (reducedMotion) {
                    fadeIn(tween(0))
                } else {
                    expandVertically(
                        expandFrom = Alignment.Top,
                        clip = false,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(durationMillis = 260, easing = FastOutSlowInEasing))
                },
                exit = if (reducedMotion) {
                    fadeOut(tween(0))
                } else {
                    shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        clip = false,
                        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(durationMillis = 240, easing = FastOutSlowInEasing))
                }
            ) {
                val bgWordsToRender = remember(line.backgroundWords, cleanBgText, line.backgroundStartTimeMs, line.backgroundEndTimeMs, line.timeMs, line.endTimeMs) {
                    when {
                        line.backgroundWords.isNotEmpty() -> line.backgroundWords
                        !cleanBgText.isNullOrBlank() -> {
                            val s = line.backgroundStartTimeMs ?: line.timeMs
                            val e = line.backgroundEndTimeMs ?: line.endTimeMs ?: (s + 2_000L)
                            listOf(
                                SyncedLyricWord(
                                    text = cleanBgText,
                                    startTimeMs = s,
                                    endTimeMs = e.coerceAtLeast(s + 100L),
                                    isSpaceAfter = false
                                )
                            )
                        }
                        else -> emptyList()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .graphicsLayer { alpha = animatedBgAlpha }
                ) {
                    if (bgWordsToRender.isNotEmpty() && line.isNativeSyllableSynced) {
                        SyllableTokenCanvas(
                            lineKey = "bg_${line.timeMs}_${line.backgroundStartTimeMs ?: 0L}",
                            words = bgWordsToRender,
                            reportedPositionMs = reportedPositionMs,
                            isPlaying = isPlaying,
                            playbackSpeed = playbackSpeed,
                            isBackground = true,
                            rightAlign = rightAlign,
                            onBackdrop = onBackdrop,
                            baseShadow = baseShadow,
                            reducedMotion = reducedMotion
                        )
                    } else if (!cleanBgText.isNullOrBlank()) {
                        Text(
                            text = cleanBgText,
                            fontFamily = InterFontFamily,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            letterSpacing = (-0.15).sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = if (rightAlign) TextAlign.End else TextAlign.Start,
                            color = onBackdrop.copy(alpha = 0.78f),
                            style = TextStyle(shadow = baseShadow),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/**
 * Isolated vsync-interpolated syllable renderer running purely inside the GPU draw phase
 * (zero per-frame recompositions):
 * - Width-clamped feather width (`min(maxFeatherPx, max(4f, width * 0.65f))`) + immediate onset
 *   luminance ramp so narrow single-character sustained words ("I", "a") illuminate right at startMs
 * - Soft luminous white halo/glow (~8.dp) and organic -1.8.dp vertical float on actively sung syllables
 * - Full support for left-aligned primary vocals (`v1`) and right-aligned duet vocals (`v2`)
 */
@Composable
private fun SyllableTokenCanvas(
    lineKey: String,
    words: List<SyncedLyricWord>,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    isBackground: Boolean,
    rightAlign: Boolean,
    onBackdrop: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val anchorPosRef = remember(lineKey) { mutableLongStateOf(reportedPositionMs) }
    val anchorElapsedRef = remember(lineKey) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val frameElapsedState = remember(lineKey) { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(reportedPositionMs, isPlaying, playbackSpeed) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val predicted = if (isPlaying) {
            anchorPosRef.longValue + ((nowElapsed - anchorElapsedRef.longValue) * playbackSpeed).toLong()
        } else {
            anchorPosRef.longValue
        }
        if (!isPlaying || abs(reportedPositionMs - predicted) > 60L) {
            anchorPosRef.longValue = reportedPositionMs
            anchorElapsedRef.longValue = nowElapsed
            frameElapsedState.longValue = nowElapsed
        }
    }

    LaunchedEffect(lineKey, isPlaying, reducedMotion) {
        if (!isPlaying || reducedMotion) {
            frameElapsedState.longValue = SystemClock.elapsedRealtime()
            return@LaunchedEffect
        }
        while (true) {
            withFrameMillis {
                frameElapsedState.longValue = SystemClock.elapsedRealtime()
            }
        }
    }

    val textStyle = remember(isBackground) {
        if (isBackground) {
            TextStyle(
                fontFamily = InterFontFamily,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            TextStyle(
                fontFamily = InterFontFamily,
                fontSize = 27.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.3).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    val topLiftPadPx = with(density) { 3.dp.toPx() }
    val lineStepPx = with(density) { (if (isBackground) 25.sp else 33.sp).toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

        val layoutData = remember(words, maxWidthPx, textStyle, rightAlign) {
            measureAndWrapSyllableTokens(
                words = words,
                maxWidthPx = maxWidthPx,
                lineStepPx = lineStepPx,
                topOffsetPx = topLiftPadPx,
                rightAlign = rightAlign,
                measureToken = { text ->
                    textMeasurer.measure(
                        text = text,
                        style = textStyle,
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints(maxWidth = maxWidthPx.roundToInt().coerceAtLeast(1))
                    )
                }
            )
        }

        val totalHeightDp = with(density) { (layoutData.totalHeightPx + topLiftPadPx).toDp() }
        val litColor = remember(onBackdrop, isBackground) {
            if (isBackground) onBackdrop.copy(alpha = 0.86f) else onBackdrop
        }
        val unlitColor = remember(onBackdrop, isBackground) {
            if (isBackground) onBackdrop.copy(alpha = 0.30f) else onBackdrop.copy(alpha = 0.36f)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
        ) {
            val nowElapsed = frameElapsedState.longValue
            val smoothPosMs = if (isPlaying && !reducedMotion) {
                anchorPosRef.longValue + ((nowElapsed - anchorElapsedRef.longValue) * playbackSpeed).toLong()
            } else {
                anchorPosRef.longValue
            }

            val maxFeatherPx = if (isBackground) 18.dp.toPx() else 22.dp.toPx()
            val maxLiftPx = if (reducedMotion) 0f else (if (isBackground) 1.4.dp else 1.9.dp).toPx()
            val maxGlowBlurPx = if (isBackground) 7.dp.toPx() else 9.dp.toPx()

            for (token in layoutData.tokens) {
                val dur = (token.endTimeMs - token.startTimeMs).coerceAtLeast(1L).toFloat()
                val rawProgress = ((smoothPosMs - token.startTimeMs).toFloat() / dur).coerceIn(0f, 1f)

                if (rawProgress <= 0.001f) {
                    drawText(
                        textLayoutResult = token.layoutResult,
                        color = unlitColor,
                        topLeft = Offset(token.x, token.y)
                    )
                    continue
                }

                // Organic ease-out vertical lift while singing + smooth settle over 320ms
                val inv = 1f - rawProgress
                val easeOut = 1f - inv * inv * inv
                val postDecay = if (smoothPosMs > token.endTimeMs) {
                    (1f - ((smoothPosMs - token.endTimeMs).toFloat() / 320f).coerceIn(0f, 1f))
                } else {
                    1f
                }
                val floatAmount = (easeOut * postDecay).coerceIn(0f, 1f)
                val liftY = -maxLiftPx * floatAmount

                // Soft luminous white glow/halo scaled by active singing progress
                val activeShadow = if (!reducedMotion && floatAmount > 0.04f) {
                    val glowAlphaMax = if (isBackground) 0.25f else 0.34f
                    Shadow(
                        color = litColor.copy(alpha = (glowAlphaMax * floatAmount).coerceIn(0f, glowAlphaMax)),
                        offset = Offset.Zero,
                        blurRadius = (maxGlowBlurPx * floatAmount).coerceAtLeast(2f)
                    )
                } else {
                    baseShadow
                }

                if (rawProgress >= 0.999f) {
                    drawText(
                        textLayoutResult = token.layoutResult,
                        color = litColor,
                        topLeft = Offset(token.x, token.y + liftY),
                        shadow = activeShadow
                    )
                } else {
                    // Width-clamped feather width + immediate onset start so narrow sustained words
                    // ("I", "a") illuminate right at startMs with zero leading empty-space lag!
                    val segWidth = token.width.coerceAtLeast(2f)
                    val effectiveFeather = min(maxFeatherPx, (segWidth * 0.65f).coerceAtLeast(4f))
                    val sweepEdgeX = (segWidth + effectiveFeather) * rawProgress
                    val gradStartX = sweepEdgeX - effectiveFeather
                    val gradEndX = sweepEdgeX

                    // Immediate per-syllable onset luminance lift so short glyphs glow from millisecond 0
                    val onsetLift = (rawProgress / 0.14f).coerceIn(0f, 1f) * 0.32f
                    val effectiveUnlit = lerp(unlitColor, litColor, onsetLift)

                    val sweepBrush = Brush.horizontalGradient(
                        colors = listOf(litColor, effectiveUnlit),
                        startX = gradStartX,
                        endX = gradEndX
                    )
                    drawText(
                        textLayoutResult = token.layoutResult,
                        brush = sweepBrush,
                        topLeft = Offset(token.x, token.y + liftY),
                        shadow = activeShadow
                    )
                }
            }
        }
    }
}

/**
 * Measures and wraps syllable tokens into visual lines while keeping intra-word syllables
 * (`isSpaceAfter == false`) glued together inside indivisible word clusters, with optional
 * right-alignment per visual row for duet secondary vocalists (`v2`).
 */
private fun measureAndWrapSyllableTokens(
    words: List<SyncedLyricWord>,
    maxWidthPx: Float,
    lineStepPx: Float,
    topOffsetPx: Float,
    rightAlign: Boolean,
    measureToken: (String) -> TextLayoutResult
): MeasuredSyllableLineLayout {
    if (words.isEmpty()) return MeasuredSyllableLineLayout(emptyList(), topOffsetPx + lineStepPx)

    val clusters = mutableListOf<List<SyncedLyricWord>>()
    var currentCluster = mutableListOf<SyncedLyricWord>()
    for (w in words) {
        currentCluster.add(w)
        if (w.isSpaceAfter) {
            clusters.add(currentCluster)
            currentCluster = mutableListOf()
        }
    }
    if (currentCluster.isNotEmpty()) {
        clusters.add(currentCluster)
    }

    // Group measured tokens into visual rows so rightAlign shifts each row cleanly to the right edge
    val rows = mutableListOf<MutableList<MeasuredSyllableToken>>()
    var currentRow = mutableListOf<MeasuredSyllableToken>()
    var cursorX = 0f
    var cursorY = topOffsetPx
    var maxBottom = topOffsetPx + lineStepPx

    for (cluster in clusters) {
        val layouts = cluster.map { syl ->
            val piece = if (syl.isSpaceAfter) "${syl.text} " else syl.text
            syl to measureToken(piece)
        }
        val clusterWidth = layouts.sumOf { it.second.size.width }.toFloat()

        if (cursorX > 0f && cursorX + clusterWidth > maxWidthPx) {
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            currentRow = mutableListOf()
            cursorX = 0f
            cursorY += lineStepPx
        }

        for ((syl, layout) in layouts) {
            val w = layout.size.width.toFloat()
            val h = layout.size.height.toFloat()
            currentRow.add(
                MeasuredSyllableToken(
                    layoutResult = layout,
                    x = cursorX,
                    y = cursorY,
                    width = w,
                    height = h,
                    startTimeMs = syl.startTimeMs,
                    endTimeMs = syl.endTimeMs.coerceAtLeast(syl.startTimeMs + 1L)
                )
            )
            cursorX += w
            if (cursorY + h > maxBottom) {
                maxBottom = cursorY + h
            }
        }
    }
    if (currentRow.isNotEmpty()) rows.add(currentRow)

    val finalTokens = ArrayList<MeasuredSyllableToken>(words.size)
    for (row in rows) {
        if (rightAlign && row.isNotEmpty()) {
            val rowRight = row.last().let { it.x + it.width }
            val shiftX = (maxWidthPx - rowRight).coerceAtLeast(0f)
            for (tok in row) {
                finalTokens.add(tok.copy(x = tok.x + shiftX))
            }
        } else {
            finalTokens.addAll(row)
        }
    }

    return MeasuredSyllableLineLayout(
        tokens = finalTokens,
        totalHeightPx = maxBottom
    )
}

/**
 * 3-dot instrumental interlude indicator with isolated 60/120fps vsync Canvas animation:
 * combines smooth left-to-right progress across the full instrumental gap with a gentle
 * continuous breathing scale/alpha pulse and soft exhale right before the next lyric enters.
 */
@Composable
private fun InterludeBreathingDots(
    startMs: Long,
    endMs: Long,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val anchorPosRef = remember(startMs, endMs) { mutableLongStateOf(reportedPositionMs) }
    val anchorElapsedRef = remember(startMs, endMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val frameElapsedState = remember(startMs, endMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(reportedPositionMs, isPlaying, playbackSpeed, startMs, endMs) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val predicted = if (isPlaying) {
            anchorPosRef.longValue + ((nowElapsed - anchorElapsedRef.longValue) * playbackSpeed).toLong()
        } else {
            anchorPosRef.longValue
        }
        if (!isPlaying || abs(reportedPositionMs - predicted) > 60L) {
            anchorPosRef.longValue = reportedPositionMs
            anchorElapsedRef.longValue = nowElapsed
            frameElapsedState.longValue = nowElapsed
        }
    }

    LaunchedEffect(startMs, endMs, isPlaying, reducedMotion) {
        if (!isPlaying || reducedMotion) {
            frameElapsedState.longValue = SystemClock.elapsedRealtime()
            return@LaunchedEffect
        }
        while (true) {
            withFrameMillis {
                frameElapsedState.longValue = SystemClock.elapsedRealtime()
            }
        }
    }

    Canvas(
        modifier = modifier
            .width(64.dp)
            .height(20.dp)
    ) {
        val nowElapsed = frameElapsedState.longValue
        val smoothPosMs = if (isPlaying && !reducedMotion) {
            anchorPosRef.longValue + ((nowElapsed - anchorElapsedRef.longValue) * playbackSpeed).toLong()
        } else {
            anchorPosRef.longValue
        }
        val totalDur = (endMs - startMs).coerceAtLeast(1L).toFloat()
        val progress = ((smoothPosMs - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
        // Subtle exhale right before the next vocal line enters (final 350ms)
        val remainingMs = (endMs - smoothPosMs).coerceAtLeast(0L).toFloat()
        val endScaleFactor = if (remainingMs < 360f) {
            (0.75f + 0.25f * (remainingMs / 360f)).coerceIn(0.75f, 1f)
        } else {
            1f
        }
        val breathePhaseSec = (nowElapsed % 60_000L) / 1000f
        val baseRadius = 4.8.dp.toPx()
        val spacing = 19.dp.toPx()
        val centerY = size.height / 2f

        for (i in 0 until 3) {
            val segStart = i / 3f
            val segProgress = ((progress - segStart) * 3f).coerceIn(0f, 1f)
            // Continuous gentle staggered breathing wave so dots feel alive even during long gaps
            val breatheWave = if (isPlaying && !reducedMotion) {
                0.5f + 0.5f * sin(breathePhaseSec * 2.8f - i * 0.85f)
            } else {
                0.5f
            }
            val activeSegPulse = if (segProgress in 0.01f..0.99f) {
                sin(segProgress * PI.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val dotAlpha = (0.26f + 0.62f * segProgress + 0.12f * breatheWave).coerceIn(0.24f, 1f)
            val dotScale = (0.80f + 0.16f * segProgress + 0.14f * breatheWave + 0.16f * activeSegPulse) * endScaleFactor
            drawCircle(
                color = color.copy(alpha = dotAlpha),
                radius = baseRadius * dotScale,
                center = Offset(baseRadius * 1.4f + i * spacing, centerY)
            )
        }
    }
}
