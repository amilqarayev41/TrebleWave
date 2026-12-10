package com.amil.treblewave.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.domain.model.SyncedLyricLine
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.theme.InterFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private data class MappedSyllableSpan(
    val startChar: Int,
    val endChar: Int,
    val startTimeMs: Long,
    val endTimeMs: Long
)

/**
 * High-performance Apple Music-inspired lyrics view:
 * - **Native Syllable-Synced Lyrics** (TTML / NetEase YRC / Musixmatch RichSync / Enhanced LRC):
 *   Renders silky 60/120fps progressive per-syllable sweep illumination purely in the **GPU draw phase**
 *   (`drawWithContent` + `BlendMode.DstIn`), causing **ZERO per-frame recompositions**!
 * - **Line-Synced Lyrics** (when no provider supplies native syllable timings):
 *   Never fakes syllable timings — renders clean, fluid Apple Music line-by-line illumination
 *   with zero-reflow GPU scale choreography (`TransformOrigin(0f, 0.5f)`), distance opacity fade,
 *   breathing interlude dots (`• • •`), and smooth upper-third auto-scroll.
 */
@Composable
internal fun AppleStyleSyllableLyricsView(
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
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Populate missing line end times WITHOUT ever synthesizing fake syllable timings
    val preparedLines = remember(syncedLines) {
        InnerTubeParser.fillLineEndTimes(syncedLines)
    }
    val hasAnyNativeSyllables = remember(preparedLines) {
        preparedLines.any { it.isNativeSyllableSynced && it.words.isNotEmpty() }
    }

    // Frame-interpolated clock runs ONLY when playing AND (track has native syllable sync OR intro/interlude dots are active)
    val smoothClockState = rememberSmoothLyricsClockState(
        trackKey = trackKey,
        reportedPositionMs = currentPositionMs,
        isPlaying = isPlaying,
        enableFrameClock = hasAnyNativeSyllables && !reducedMotion
    )

    // Discrete active line index: recomposes ONLY when active line changes (~every 2–4 seconds), NOT every frame!
    val activeIndex by remember(preparedLines, smoothClockState) {
        derivedStateOf {
            if (preparedLines.isEmpty()) {
                -1
            } else {
                val lookaheadMs = smoothClockState.value + 120L
                preparedLines.indexOfLast { it.timeMs <= lookaheadMs }
            }
        }
    }

    val firstLineStartMs = preparedLines.firstOrNull()?.timeMs ?: 0L
    val showIntroDots by remember(firstLineStartMs, smoothClockState) {
        derivedStateOf {
            firstLineStartMs >= 4_200L && smoothClockState.value < firstLineStartMs - 180L
        }
    }

    val listState = rememberLazyListState()
    var isProgrammaticScroll by remember(trackKey) { mutableStateOf(false) }
    var isAutoScrollPaused by remember(trackKey) { mutableStateOf(false) }
    var lastManualScrollTimestamp by remember(trackKey) { mutableLongStateOf(0L) }

    val verticalEdgeFadeModifier = remember {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val fadePx = 46.dp.toPx().coerceAtMost(size.height * 0.16f)
                if (size.height > fadePx * 2f) {
                    val edgeFrac = (fadePx / size.height).coerceIn(0.03f, 0.18f)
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
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            isAutoScrollPaused = true
            lastManualScrollTimestamp = System.currentTimeMillis()
        } else if (!listState.isScrollInProgress && isAutoScrollPaused) {
            lastManualScrollTimestamp = System.currentTimeMillis()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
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
                scrollToActiveLine(activeIndex)
            }
        }

        LaunchedEffect(activeIndex, trackKey) {
            if (!isAutoScrollPaused && !listState.isScrollInProgress && activeIndex >= 0) {
                scrollToActiveLine(activeIndex)
            }
        }

        val baseShadow = remember(useTextShadow) {
            if (useTextShadow) {
                Shadow(
                    color = Color.Black.copy(alpha = 0.50f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f
                )
            } else {
                null
            }
        }

        val positionMsProvider = remember(smoothClockState) { { smoothClockState.value } }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(verticalEdgeFadeModifier),
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = 34.dp,
                bottom = 140.dp
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Item 0: Optional intro breathing dots when song begins with a long instrumental intro
            item(key = "lyrics_intro_dots") {
                AnimatedVisibility(
                    visible = showIntroDots,
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(240)) + shrinkVertically(tween(260))
                ) {
                    InterludeBreathingDots(
                        startMs = 0L,
                        endMs = firstLineStartMs.coerceAtLeast(1L),
                        positionMsProvider = positionMsProvider,
                        color = onBackdrop,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            itemsIndexed(
                items = preparedLines,
                key = { index, line -> "lyr_${trackKey}_${line.timeMs}_$index" }
            ) { index, line ->
                val isActive = index == activeIndex
                val isPast = activeIndex >= 0 && index < activeIndex
                val distance = if (activeIndex < 0) index else abs(index - activeIndex)
                val lineEndMs = line.endTimeMs
                    ?: preparedLines.getOrNull(index + 1)?.timeMs
                    ?: (line.timeMs + 3_500L)
                val nextLineStartMs = preparedLines.getOrNull(index + 1)?.timeMs
                val gapAfterMs = if (nextLineStartMs != null) nextLineStartMs - lineEndMs else 0L

                val isInInterludeAfter by remember(isActive, gapAfterMs, lineEndMs, nextLineStartMs, smoothClockState) {
                    derivedStateOf {
                        isActive &&
                            gapAfterMs >= 4_200L &&
                            nextLineStartMs != null &&
                            smoothClockState.value >= lineEndMs + 120L &&
                            smoothClockState.value < nextLineStartMs - 150L
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    LyricLineItem(
                        line = line,
                        isActive = isActive && !isInInterludeAfter,
                        isPast = isPast || isInInterludeAfter,
                        distanceFromActive = distance,
                        positionMsProvider = positionMsProvider,
                        onBackdrop = onBackdrop,
                        onBackdropVariant = onBackdropVariant,
                        baseShadow = baseShadow,
                        reducedMotion = reducedMotion,
                        onClickLine = {
                            isAutoScrollPaused = false
                            onSeekTo(line.timeMs)
                            scope.launch { scrollToActiveLine(index) }
                        }
                    )

                    if (gapAfterMs >= 4_200L && nextLineStartMs != null) {
                        AnimatedVisibility(
                            visible = isInInterludeAfter,
                            enter = fadeIn(tween(280)) + expandVertically(tween(280)),
                            exit = fadeOut(tween(240)) + shrinkVertically(tween(260))
                        ) {
                            InterludeBreathingDots(
                                startMs = lineEndMs,
                                endMs = nextLineStartMs,
                                positionMsProvider = positionMsProvider,
                                color = onBackdrop,
                                modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)
                            )
                        }
                    }
                }
            }

            sourceLabel?.takeIf { it.isNotBlank() }?.let { src ->
                item(key = "lyrics_source_footer") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = src,
                        style = MaterialTheme.typography.labelSmall.copy(shadow = baseShadow),
                        color = onBackdropMuted
                    )
                }
            }
        }

        // Floating M3 "Sync" pill when manual scroll has paused auto-scroll
        AnimatedVisibility(
            visible = isAutoScrollPaused,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.90f, animationSpec = tween(160)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 16.dp)
        ) {
            Surface(
                onClick = {
                    isAutoScrollPaused = false
                    scope.launch { scrollToActiveLine(activeIndex) }
                },
                shape = RoundedCornerShape(50),
                color = if (isDarkBackdrop) Color.Black.copy(alpha = 0.72f) else chipSelectedContainer,
                contentColor = onBackdrop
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

/**
 * Returns a `State<Long>` that updates smoothly at display refresh rate ONLY when [enableFrameClock]
 * is true (i.e. track has genuine native syllable-synced lyrics). For line-synced tracks, simply
 * tracks [reportedPositionMs] with zero extra frame work.
 */
@Composable
private fun rememberSmoothLyricsClockState(
    trackKey: String,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    enableFrameClock: Boolean
): State<Long> {
    val clockState = remember(trackKey) { mutableLongStateOf(reportedPositionMs) }
    val latestReported by rememberUpdatedState(reportedPositionMs)

    LaunchedEffect(trackKey, reportedPositionMs, isPlaying, enableFrameClock) {
        if (!enableFrameClock || !isPlaying || abs(clockState.longValue - reportedPositionMs) > 260L) {
            clockState.longValue = reportedPositionMs
        }
    }

    LaunchedEffect(trackKey, isPlaying, enableFrameClock) {
        if (!enableFrameClock || !isPlaying) return@LaunchedEffect
        var lastFrameNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val dtMs = ((nowNanos - lastFrameNanos) / 1_000_000L).coerceIn(0L, 64L)
            lastFrameNanos = nowNanos

            val predicted = clockState.longValue + dtMs
            val anchor = latestReported
            val drift = anchor - predicted
            clockState.longValue = when {
                abs(drift) > 280L -> anchor
                drift > 20L -> predicted + (drift * 0.14f).roundToInt()
                drift < -60L -> predicted + (drift * 0.12f).roundToInt()
                else -> predicted
            }.coerceAtLeast(0L)
        }
    }

    return clockState
}

@Composable
private fun LyricLineItem(
    line: SyncedLyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    positionMsProvider: () -> Long,
    onBackdrop: Color,
    onBackdropVariant: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean,
    onClickLine: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isNativeSyllableActive = isActive && line.isNativeSyllableSynced && line.words.isNotEmpty() && line.text.isNotBlank()

    val targetScale = when {
        isActive -> 1.0f
        distanceFromActive == 1 -> 0.88f
        else -> 0.84f
    }
    val targetAlpha = when {
        isActive -> 1.0f
        isPast -> 0.34f
        distanceFromActive == 1 -> 0.56f
        distanceFromActive == 2 -> 0.42f
        else -> 0.30f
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
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280),
        label = "lyric_line_alpha"
    )

    val displayText = line.text.ifBlank { "♪" }

    // Precompute exact character ranges for native syllables ONCE per line (zero per-frame work!)
    val mappedSpans = remember(line.text, line.words, isNativeSyllableActive) {
        if (!isNativeSyllableActive) {
            emptyList()
        } else {
            buildMappedSyllableSpans(line.text, line)
        }
    }
    var textLayoutResult by remember(line.text, isNativeSyllableActive) {
        mutableStateOf<TextLayoutResult?>(null)
    }

    val syllableSweepModifier = if (isNativeSyllableActive && mappedSpans.isNotEmpty()) {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val layout = textLayoutResult ?: return@drawWithContent
                val nowMs = positionMsProvider()
                val featherPx = 24.dp.toPx()
                val unlitMask = Color.Black.copy(alpha = 0.34f)
                val litMask = Color.Black

                for (visualLine in 0 until layout.lineCount) {
                    val lineStartChar = layout.getLineStart(visualLine)
                    val lineEndChar = layout.getLineEnd(visualLine, visibleEnd = true)
                    val lineTop = layout.getLineTop(visualLine)
                    val lineBottom = layout.getLineBottom(visualLine)
                    val lineLeft = layout.getLineLeft(visualLine)
                    val lineRight = layout.getLineRight(visualLine)
                    val lineWidth = (lineRight - lineLeft).coerceAtLeast(1f)
                    val lineHeight = (lineBottom - lineTop).coerceAtLeast(1f)

                    // Find where the live vocal sweep X currently sits on this visual line
                    var sweepX = lineLeft
                    var hasAnySpanOnLine = false
                    var allCompletedOnLine = true

                    for (span in mappedSpans) {
                        if (span.endChar <= lineStartChar || span.startChar >= lineEndChar) continue
                        hasAnySpanOnLine = true
                        val clampedStart = span.startChar.coerceIn(lineStartChar, lineEndChar)
                        val clampedEnd = span.endChar.coerceIn(clampedStart, lineEndChar)
                        val spanLeft = layout.getHorizontalPosition(clampedStart, usePrimaryDirection = true)
                        val spanRight = if (clampedEnd >= lineEndChar) {
                            lineRight
                        } else {
                            layout.getHorizontalPosition(clampedEnd, usePrimaryDirection = true)
                        }.coerceAtLeast(spanLeft)

                        when {
                            nowMs >= span.endTimeMs -> {
                                sweepX = maxOf(sweepX, spanRight)
                            }
                            nowMs <= span.startTimeMs -> {
                                allCompletedOnLine = false
                            }
                            else -> {
                                allCompletedOnLine = false
                                val dur = (span.endTimeMs - span.startTimeMs).coerceAtLeast(40L).toFloat()
                                val p = ((nowMs - span.startTimeMs).toFloat() / dur).coerceIn(0f, 1f)
                                val curX = spanLeft + (spanRight - spanLeft) * p
                                sweepX = maxOf(sweepX, curX)
                            }
                        }
                    }

                    if (!hasAnySpanOnLine) continue

                    if (allCompletedOnLine) {
                        // Entire visual line already sung -> keep 100% lit (no mask darkening needed)
                        continue
                    }

                    if (sweepX <= lineLeft + 0.5f) {
                        // Nothing sung on this visual line yet -> uniform unlit mask
                        drawRect(
                            color = unlitMask,
                            topLeft = Offset(lineLeft - 2f, lineTop),
                            size = Size(lineWidth + 4f, lineHeight),
                            blendMode = BlendMode.DstIn
                        )
                    } else {
                        val gradStartX = (sweepX - featherPx * 0.45f).coerceIn(lineLeft, lineRight)
                        val gradEndX = (sweepX + featherPx * 0.55f).coerceIn(gradStartX + 1f, lineRight + featherPx)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(litMask, unlitMask),
                                startX = gradStartX,
                                endX = gradEndX
                            ),
                            topLeft = Offset(lineLeft - 2f, lineTop),
                            size = Size(lineWidth + 4f, lineHeight),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
            }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource = interactionSource, pressedScale = 0.97f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClickLine
            )
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
                alpha = animatedAlpha
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .padding(vertical = 3.dp)
    ) {
        Text(
            text = displayText,
            fontFamily = InterFontFamily,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            color = if (isActive) onBackdrop else onBackdropVariant,
            style = TextStyle(shadow = if (isActive) baseShadow else null),
            onTextLayout = if (isNativeSyllableActive) {
                { layout -> textLayoutResult = layout }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(syllableSweepModifier)
        )
    }
}

/**
 * Maps each native [SyncedLyricWord] onto its exact character range in [lineText] ONCE per line.
 */
private fun buildMappedSyllableSpans(
    lineText: String,
    line: SyncedLyricLine
): List<MappedSyllableSpan> {
    if (lineText.isEmpty() || line.words.isEmpty()) return emptyList()
    val spans = ArrayList<MappedSyllableSpan>(line.words.size)
    var searchCursor = 0
    for (word in line.words) {
        val token = word.text
        if (token.isEmpty()) continue
        val foundAt = lineText.indexOf(token, startIndex = searchCursor, ignoreCase = false)
            .takeIf { it >= 0 }
            ?: lineText.indexOf(token, startIndex = searchCursor, ignoreCase = true)
            .takeIf { it >= 0 }
        if (foundAt != null) {
            val endChar = (foundAt + token.length).coerceAtMost(lineText.length)
            spans.add(
                MappedSyllableSpan(
                    startChar = foundAt,
                    endChar = endChar,
                    startTimeMs = word.startTimeMs,
                    endTimeMs = word.endTimeMs.coerceAtLeast(word.startTimeMs + 40L)
                )
            )
            searchCursor = endChar
        }
    }
    return spans
}

/**
 * Apple Music-style 3-dot instrumental interlude indicator drawn strictly in GPU Canvas (zero recompositions).
 */
@Composable
private fun InterludeBreathingDots(
    startMs: Long,
    endMs: Long,
    positionMsProvider: () -> Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .width(56.dp)
            .height(16.dp)
    ) {
        val totalDur = (endMs - startMs).coerceAtLeast(1L).toFloat()
        val progress = ((positionMsProvider() - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
        val baseRadius = 4.6.dp.toPx()
        val spacing = 18.dp.toPx()
        val centerY = size.height / 2f

        for (i in 0 until 3) {
            val segStart = i / 3f
            val segProgress = ((progress - segStart) * 3f).coerceIn(0f, 1f)
            val pulse = if (segProgress in 0.01f..0.99f) {
                sin(segProgress * PI.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val dotAlpha = (0.28f + 0.72f * segProgress).coerceIn(0.28f, 1f)
            val dotScale = 0.86f + 0.24f * pulse + 0.12f * segProgress
            drawCircle(
                color = color.copy(alpha = dotAlpha),
                radius = baseRadius * dotScale,
                center = Offset(baseRadius + i * spacing, centerY)
            )
        }
    }
}
