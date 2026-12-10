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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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

/**
 * Apple Music-inspired syllable-synced lyrics renderer with:
 * - Smooth 60/120fps frame-interpolated playback clock (`withFrameNanos`)
 * - Progressive left-to-right per-syllable sweep gradient fill + gentle active lift & glow
 * - Zero-reflow GPU line scaling (`TransformOrigin(0f, 0.5f)`) & distance-based opacity choreography
 * - Animated breathing interlude dots (`• • •`) during instrumental gaps (`>= 4.5s`)
 * - Fluid upper-third auto-scroll with manual scroll pause and floating `Sync` pill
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

    val enrichedLines = remember(syncedLines) {
        InnerTubeParser.enrichLinesWithSyllableTimings(syncedLines)
    }

    // 60/120fps frame-interpolated playback position so syllable sweeps glide effortlessly
    val smoothPositionMs = rememberSmoothLyricsClockMs(
        trackKey = trackKey,
        reportedPositionMs = currentPositionMs,
        isPlaying = isPlaying,
        reducedMotion = reducedMotion
    )

    val activeIndex = remember(smoothPositionMs, enrichedLines) {
        if (enrichedLines.isEmpty()) {
            -1
        } else {
            // Slight +120ms visual anticipation feels natural for singing along
            val lookaheadMs = smoothPositionMs + 120L
            val idx = enrichedLines.indexOfLast { it.timeMs <= lookaheadMs }
            idx
        }
    }

    val listState = rememberLazyListState()
    var isProgrammaticScroll by remember(trackKey) { mutableStateOf(false) }
    var isAutoScrollPaused by remember(trackKey) { mutableStateOf(false) }
    var lastManualScrollTimestamp by remember(trackKey) { mutableLongStateOf(0L) }

    val verticalEdgeFadeModifier = Modifier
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

    // Detect manual scrolling and pause auto-scroll cleanly
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            isAutoScrollPaused = true
            lastManualScrollTimestamp = System.currentTimeMillis()
        } else if (!listState.isScrollInProgress && isAutoScrollPaused) {
            lastManualScrollTimestamp = System.currentTimeMillis()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Keep active lyric positioned gracefully in the upper ~24% of viewport
        val upperAnchorOffsetPx = with(density) { (maxHeight * 0.22f).toPx().roundToInt() }

        suspend fun scrollToActiveLine(targetLineIdx: Int) {
            if (enrichedLines.isEmpty()) return
            // Item 0 is optional intro interlude slot -> line i is at item index i + 1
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

        // Auto-resume scrolling 4.5s after user stops dragging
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
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f
                )
            } else {
                null
            }
        }

        val firstLineStartMs = enrichedLines.firstOrNull()?.timeMs ?: 0L
        val showIntroDots = firstLineStartMs >= 4_200L && smoothPositionMs < firstLineStartMs - 180L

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
                    val introProgress = (smoothPositionMs.toFloat() / firstLineStartMs.coerceAtLeast(1L).toFloat())
                        .coerceIn(0f, 1f)
                    InterludeBreathingDots(
                        progress = introProgress,
                        color = onBackdrop,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            itemsIndexed(
                items = enrichedLines,
                key = { index, line -> "syl_${trackKey}_${line.timeMs}_$index" }
            ) { index, line ->
                val isActive = index == activeIndex
                val isPast = activeIndex >= 0 && index < activeIndex
                val distance = if (activeIndex < 0) index else abs(index - activeIndex)
                val lineEndMs = line.endTimeMs
                    ?: enrichedLines.getOrNull(index + 1)?.timeMs
                    ?: (line.timeMs + 3_500L)
                val nextLineStartMs = enrichedLines.getOrNull(index + 1)?.timeMs
                val gapAfterMs = if (nextLineStartMs != null) nextLineStartMs - lineEndMs else 0L
                val isInInterludeAfter = gapAfterMs >= 4_200L &&
                    smoothPositionMs >= lineEndMs + 120L &&
                    nextLineStartMs != null &&
                    smoothPositionMs < nextLineStartMs - 150L

                val isLineActivelySweeping = isActive && smoothPositionMs <= lineEndMs + 350L

                Column(modifier = Modifier.fillMaxWidth()) {
                    SyllableLyricLineRow(
                        line = line,
                        isActive = isLineActivelySweeping,
                        isPast = isPast || (isActive && !isLineActivelySweeping),
                        distanceFromActive = distance,
                        smoothPositionMs = smoothPositionMs,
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

                    // Breathing interlude dots between verses during long instrumental breaks
                    if (gapAfterMs >= 4_200L && nextLineStartMs != null) {
                        AnimatedVisibility(
                            visible = isInInterludeAfter,
                            enter = fadeIn(tween(280)) + expandVertically(tween(280)),
                            exit = fadeOut(tween(240)) + shrinkVertically(tween(260))
                        ) {
                            val gapProgress = ((smoothPositionMs - lineEndMs).toFloat() /
                                gapAfterMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                            InterludeBreathingDots(
                                progress = gapProgress,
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
 * 60/120fps monotonic interpolated playback clock for silky syllable illumination.
 */
@Composable
private fun rememberSmoothLyricsClockMs(
    trackKey: String,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    reducedMotion: Boolean
): Long {
    var smoothMs by remember(trackKey) { mutableLongStateOf(reportedPositionMs) }
    val latestReported by rememberUpdatedState(reportedPositionMs)

    // Immediately snap when user seeks or playback pauses
    LaunchedEffect(trackKey, reportedPositionMs, isPlaying) {
        if (!isPlaying || reducedMotion || abs(smoothMs - reportedPositionMs) > 260L) {
            smoothMs = reportedPositionMs
        }
    }

    LaunchedEffect(trackKey, isPlaying, reducedMotion) {
        if (!isPlaying || reducedMotion) return@LaunchedEffect
        var lastFrameNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val dtMs = ((nowNanos - lastFrameNanos) / 1_000_000L).coerceIn(0L, 64L)
            lastFrameNanos = nowNanos

            val predicted = smoothMs + dtMs
            val anchor = latestReported
            val drift = anchor - predicted
            smoothMs = when {
                abs(drift) > 280L -> anchor
                // Gently converge tiny clock drift without backward jump
                drift > 20L -> predicted + (drift * 0.14f).roundToInt()
                drift < -60L -> predicted + (drift * 0.12f).roundToInt()
                else -> predicted
            }.coerceAtLeast(0L)
        }
    }

    return smoothMs
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyllableLyricLineRow(
    line: SyncedLyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    smoothPositionMs: Long,
    onBackdrop: Color,
    onBackdropVariant: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean,
    onClickLine: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    val targetScale = when {
        isActive -> 1.0f
        distanceFromActive == 1 -> 0.87f
        else -> 0.83f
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
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 320),
        label = "lyric_line_alpha"
    )

    val wordClusters = remember(line.words) {
        groupSyllablesIntoWordClusters(line.words)
    }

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
        if (isActive && wordClusters.isNotEmpty() && line.text.isNotBlank()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                wordClusters.forEach { cluster ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        cluster.forEach { syllable ->
                            SyllableTokenText(
                                word = syllable,
                                smoothPositionMs = smoothPositionMs,
                                litColor = onBackdrop,
                                unlitColor = onBackdrop.copy(alpha = 0.34f),
                                baseShadow = baseShadow,
                                reducedMotion = reducedMotion
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                text = displayText,
                fontFamily = InterFontFamily,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = if (isActive) onBackdrop else onBackdropVariant,
                style = TextStyle(shadow = baseShadow)
            )
        }
    }
}

/**
 * Renders a single syllable or word with Apple Music's signature progressive horizontal sweep
 * illumination, gentle upward float arc while active, and soft luminance bloom.
 */
@Composable
private fun SyllableTokenText(
    word: SyncedLyricWord,
    smoothPositionMs: Long,
    litColor: Color,
    unlitColor: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean
) {
    val duration = (word.endTimeMs - word.startTimeMs).coerceAtLeast(60L).toFloat()
    val rawProgress = ((smoothPositionMs - word.startTimeMs).toFloat() / duration).coerceIn(0f, 1f)
    val displayText = if (word.isSpaceAfter) "${word.text} " else word.text

    // Smooth sinusoidal lift & subtle micro-scale peak mid-syllable
    val activeArc = if (!reducedMotion && rawProgress in 0.005f..0.995f) {
        sin(rawProgress * PI.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val activeGlowShadow = if (activeArc > 0.05f) {
        Shadow(
            color = litColor.copy(alpha = (0.44f * activeArc).coerceIn(0f, 0.44f)),
            offset = Offset.Zero,
            blurRadius = 14f * activeArc + 2f
        )
    } else if (rawProgress >= 0.995f) {
        baseShadow
    } else {
        null
    }

    val tokenModifier = Modifier.graphicsLayer {
        if (!reducedMotion && activeArc > 0f) {
            translationY = -2.2.dp.toPx() * activeArc
            val s = 1f + 0.025f * activeArc
            scaleX = s
            scaleY = s
        }
    }

    when {
        rawProgress <= 0.001f -> {
            Text(
                text = displayText,
                fontFamily = InterFontFamily,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = unlitColor,
                modifier = tokenModifier
            )
        }

        rawProgress >= 0.999f -> {
            Text(
                text = displayText,
                fontFamily = InterFontFamily,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = litColor,
                style = TextStyle(shadow = activeGlowShadow),
                modifier = tokenModifier
            )
        }

        else -> {
            val feather = 0.14f
            val leadStart = (rawProgress - feather).coerceIn(0f, 1f)
            val leadEnd = (rawProgress + feather).coerceIn(leadStart + 0.001f, 1f)
            val sweepBrush = Brush.horizontalGradient(
                0f to litColor,
                leadStart to litColor,
                leadEnd to unlitColor,
                1f to unlitColor
            )
            Text(
                text = displayText,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    brush = sweepBrush,
                    shadow = activeGlowShadow
                ),
                modifier = tokenModifier
            )
        }
    }
}

/**
 * Apple Music-style 3-dot instrumental interlude indicator that fills and pulses sequentially.
 */
@Composable
private fun InterludeBreathingDots(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 3) {
            val segStart = i / 3f
            val segProgress = ((progress - segStart) * 3f).coerceIn(0f, 1f)
            val pulse = if (segProgress in 0.01f..0.99f) {
                sin(segProgress * PI.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val dotAlpha = (0.28f + 0.72f * segProgress).coerceIn(0.28f, 1f)
            val dotScale = 0.86f + 0.28f * pulse + 0.12f * segProgress
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                        alpha = dotAlpha
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Groups consecutive intra-word syllables (`isSpaceAfter == false`) into indivisible word clusters
 * so `FlowRow` never splits a single word across two lines while each syllable still sweeps
 * with its own exact timing.
 */
private fun groupSyllablesIntoWordClusters(
    words: List<SyncedLyricWord>
): List<List<SyncedLyricWord>> {
    if (words.isEmpty()) return emptyList()
    val clusters = mutableListOf<List<SyncedLyricWord>>()
    val current = mutableListOf<SyncedLyricWord>()
    for (word in words) {
        current.add(word)
        if (word.isSpaceAfter) {
            clusters.add(current.toList())
            current.clear()
        }
    }
    if (current.isNotEmpty()) {
        clusters.add(current.toList())
    }
    return clusters
}
