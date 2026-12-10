package com.amil.treblewave.ui.components

import android.os.SystemClock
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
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
 * Locked 60/120fps Apple Music-inspired lyrics view:
 * - Global list & inactive lines stay strictly driven by the throttled `currentPositionMs` (zero 60Hz list recomposition).
 * - **ONLY the currently active native syllable-synced line** runs a lightweight vsync `withFrameMillis`
 *   clock anchored to `(anchorPositionMs, anchorElapsedRealtimeMs, playbackSpeed)` and paints every
 *   syllable purely inside the **draw phase** (`Canvas` + cached `TextLayoutResult` + `drawText`)
 *   with a soft 24.dp feathered gradient sweep, organic `-1.8.dp` eased vertical lift, and subtle soft glow.
 * - Line-synced tracks (no provider syllable timings) render cleanly line-by-line with zero-reflow GPU scaling.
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
    playbackSpeed: Float = 1f,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val preparedLines = remember(syncedLines) {
        InnerTubeParser.fillLineEndTimes(syncedLines)
    }

    // Active line index driven by throttled ExoPlayer position (never triggers 60Hz list recompositions!)
    val activeIndex = remember(currentPositionMs, preparedLines) {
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
            // Item 0: Optional intro breathing dots when song starts with an instrumental intro
            item(key = "lyrics_intro_dots") {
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

                val isInInterludeAfter = isActive &&
                    gapAfterMs >= 4_200L &&
                    nextLineStartMs != null &&
                    currentPositionMs >= lineEndMs + 120L &&
                    currentPositionMs < nextLineStartMs - 150L

                Column(modifier = Modifier.fillMaxWidth()) {
                    LyricLineItem(
                        line = line,
                        isActive = isActive && !isInInterludeAfter,
                        isPast = isPast || isInInterludeAfter,
                        distanceFromActive = distance,
                        reportedPositionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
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
                                reportedPositionMs = currentPositionMs,
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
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

@Composable
private fun LyricLineItem(
    line: SyncedLyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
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

    val targetScale = when {
        isActive -> 1.0f
        distanceFromActive == 1 -> 0.88f
        else -> 0.84f
    }
    val targetAlpha = when {
        isActive -> 1.0f
        isPast -> 0.36f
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
        if (isNativeSyllableActive) {
            ActiveSyllableLineCanvas(
                line = line,
                reportedPositionMs = reportedPositionMs,
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                onBackdrop = onBackdrop,
                baseShadow = baseShadow,
                reducedMotion = reducedMotion
            )
        } else {
            Text(
                text = displayText,
                fontFamily = InterFontFamily,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = if (isActive) onBackdrop else onBackdropVariant,
                style = TextStyle(shadow = if (isActive) baseShadow else null),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Isolated vsync-interpolated active syllable line:
 * - Runs `withFrameMillis` ONLY while this single active line is mounted and playing.
 * - Anchors playback to `(anchorPositionMs, anchorElapsedRealtimeMs, playbackSpeed)` and resyncs
 *   cleanly on seeks or drift > 60ms so motion glides at a locked 60/120fps.
 * - Measures every syllable token ONCE via `rememberTextMeasurer()` and paints all tokens inside
 *   a single `Canvas` draw pass (ZERO per-frame recompositions!) with:
 *   - 24.dp soft feathered leading gradient sweep (bright white 1.0f -> dim unsung 0.38f)
 *   - Smooth eased vertical float/lift (`-1.8.dp`) on currently sung syllables
 *   - Subtle soft luminance glow on active syllables
 */
@Composable
private fun ActiveSyllableLineCanvas(
    line: SyncedLyricLine,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onBackdrop: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    // Anchor state for monotonic 60/120fps elapsedRealtime interpolation (resyncs on seek or >60ms drift)
    val anchorPosRef = remember(line.timeMs) { mutableLongStateOf(reportedPositionMs) }
    val anchorElapsedRef = remember(line.timeMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // Frame tick state read ONLY inside Canvas draw lambda -> ZERO per-frame recomposition!
    val frameElapsedState = remember(line.timeMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }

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

    LaunchedEffect(line.timeMs, isPlaying, reducedMotion) {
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

    val textStyle = remember {
        TextStyle(
            fontFamily = InterFontFamily,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold
        )
    }

    val topLiftPadPx = with(density) { 3.dp.toPx() }
    val lineStepPx = with(density) { 32.sp.toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

        // Pre-measure & wrap all syllable tokens ONCE for this (line, width) — zero per-frame layout work!
        val layoutData = remember(line.words, maxWidthPx, textStyle) {
            measureAndWrapSyllableTokens(
                words = line.words,
                textStyle = textStyle,
                maxWidthPx = maxWidthPx,
                lineStepPx = lineStepPx,
                topOffsetPx = topLiftPadPx,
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
        val litColor = onBackdrop
        val unlitColor = remember(onBackdrop) { onBackdrop.copy(alpha = 0.38f) }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
        ) {
            // Read frameElapsedState strictly in the DRAW PHASE (zero recomposition!)
            val nowElapsed = frameElapsedState.longValue
            val smoothPosMs = if (isPlaying && !reducedMotion) {
                anchorPosRef.longValue + ((nowElapsed - anchorElapsedRef.longValue) * playbackSpeed).toLong()
            } else {
                anchorPosRef.longValue
            }

            val featherPx = 24.dp.toPx()
            val maxLiftPx = if (reducedMotion) 0f else 1.8.dp.toPx()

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

                // Organic Apple Music vertical lift: cubic ease-out rise while singing + gentle settle over 320ms
                val inv = 1f - rawProgress
                val easeOut = 1f - inv * inv * inv
                val postDecay = if (smoothPosMs > token.endTimeMs) {
                    (1f - ((smoothPosMs - token.endTimeMs).toFloat() / 320f).coerceIn(0f, 1f))
                } else {
                    1f
                }
                val floatAmount = (easeOut * postDecay).coerceIn(0f, 1f)
                val liftY = -maxLiftPx * floatAmount

                val activeShadow = if (!reducedMotion && floatAmount > 0.06f) {
                    Shadow(
                        color = litColor.copy(alpha = (0.34f * floatAmount).coerceIn(0f, 0.34f)),
                        offset = Offset.Zero,
                        blurRadius = 14f * floatAmount + 2f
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
                    // Smooth 24.dp feathered leading edge gliding across the syllable width
                    val sweepCenter = (-featherPx * 0.5f) + (token.width + featherPx) * rawProgress
                    val gradStartX = sweepCenter - featherPx * 0.5f
                    val gradEndX = sweepCenter + featherPx * 0.5f
                    val sweepBrush = Brush.horizontalGradient(
                        colors = listOf(litColor, unlitColor),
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
 * (`isSpaceAfter == false`) glued together inside indivisible word clusters.
 */
private fun measureAndWrapSyllableTokens(
    words: List<SyncedLyricWord>,
    textStyle: TextStyle,
    maxWidthPx: Float,
    lineStepPx: Float,
    topOffsetPx: Float,
    measureToken: (String) -> TextLayoutResult
): MeasuredSyllableLineLayout {
    if (words.isEmpty()) return MeasuredSyllableLineLayout(emptyList(), lineStepPx)

    // Group consecutive syllables with isSpaceAfter == false into word clusters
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

    val measuredTokens = ArrayList<MeasuredSyllableToken>(words.size)
    var cursorX = 0f
    var cursorY = topOffsetPx
    var maxBottom = topOffsetPx + lineStepPx

    for (cluster in clusters) {
        val layouts = cluster.map { syl ->
            val piece = if (syl.isSpaceAfter) "${syl.text} " else syl.text
            syl to measureToken(piece)
        }
        val clusterWidth = layouts.sumOf { it.second.size.width }.toFloat()

        // Wrap entire word cluster onto next visual row if it overflows remaining width
        if (cursorX > 0f && cursorX + clusterWidth > maxWidthPx) {
            cursorX = 0f
            cursorY += lineStepPx
        }

        for ((syl, layout) in layouts) {
            val w = layout.size.width.toFloat()
            val h = layout.size.height.toFloat()
            measuredTokens.add(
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

    return MeasuredSyllableLineLayout(
        tokens = measuredTokens,
        totalHeightPx = maxBottom
    )
}

/**
 * Apple Music-style 3-dot instrumental interlude indicator with isolated vsync Canvas animation.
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
    val anchorPosRef = remember(startMs) { mutableLongStateOf(reportedPositionMs) }
    val anchorElapsedRef = remember(startMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val frameElapsedState = remember(startMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }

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

    LaunchedEffect(startMs, isPlaying, reducedMotion) {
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
            .width(56.dp)
            .height(16.dp)
    ) {
        val nowElapsed = frameElapsedState.longValue
        val smoothPosMs = if (isPlaying && !reducedMotion) {
            anchorPosRef.longValue + ((nowElapsed - anchorElapsedRef.longValue) * playbackSpeed).toLong()
        } else {
            anchorPosRef.longValue
        }
        val totalDur = (endMs - startMs).coerceAtLeast(1L).toFloat()
        val progress = ((smoothPosMs - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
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
