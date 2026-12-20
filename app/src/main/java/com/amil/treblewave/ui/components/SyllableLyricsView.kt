package com.amil.treblewave.ui.components

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import androidx.compose.ui.unit.Dp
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
    val lineIndex: Int,
    val wordIndex: Int,
    val startChar: Int,
    val endChar: Int,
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
 * - Strict per-(lineIndex, wordIndex, startChar..endChar) unshared TextLayoutResult rendering
 *   so repeating words never share AndroidTextPaint shadow/halo state
 * - Monotonic bounded local clock extrapolation that pauses during seeking/buffering
 * - Tap-to-seek target line locking + small positive seek offset so keyframe rounding never
 *   flashes index - 1 solid white
 * - Single-line ownership across overlapping boundaries with crisp outgoing dim/blur transitions
 * - Generous Offscreen + DstIn top/bottom vertical alpha fade masks so lines dissolve softly
 *   beneath the floating Auto provider pill
 * - Instant pre-positioning to the active line before reveal so earlier verses never flash on open
 */
@Composable
internal fun SyllableLyricsView(
    trackKey: String,
    syncedLines: List<SyncedLyricLine>,
    sourceLabel: String?,
    currentPositionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isSeeking: Boolean = false,
    seekNonce: Long = 0L,
    onBackdrop: Color,
    onBackdropVariant: Color,
    onBackdropMuted: Color,
    isDarkBackdrop: Boolean,
    chipSelectedContainer: Color,
    useTextShadow: Boolean,
    onSeekTo: (Long) -> Unit,
    onUserInteraction: () -> Unit = {},
    onScrollDirectionChange: (hideBottomChrome: Boolean) -> Unit = {},
    isBottomChromeVisible: Boolean = true,
    bottomContentPadding: Dp = 220.dp,
    topContentPadding: Dp = 64.dp,
    playbackSpeed: Float = 1f,
    isSelectionMode: Boolean = false,
    selectedLineIndices: Set<Int> = emptySet(),
    onToggleSelectLine: (Int) -> Unit = {},
    syncPillEndPadding: Dp = 20.dp,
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

    // Tap-to-seek line lock prevents brief previous-line white flash while ExoPlayer settles on keyframe
    var seekLockedLineIndex by remember(trackKey) { mutableStateOf<Int?>(null) }
    var seekLockTargetLineStartMs by remember(trackKey) { mutableLongStateOf(0L) }
    var seekLockStartedElapsedMs by remember(trackKey) { mutableLongStateOf(0L) }
    var lastTapSeekElapsedMs by remember(trackKey) { mutableLongStateOf(0L) }
    var localSeekNonce by remember(trackKey) { mutableLongStateOf(0L) }
    val effectiveSeekNonce = seekNonce + localSeekNonce

    LaunchedEffect(currentPositionMs, seekLockedLineIndex, seekLockStartedElapsedMs) {
        val locked = seekLockedLineIndex ?: return@LaunchedEffect
        val targetStart = seekLockTargetLineStartMs
        val targetEnd = preparedLines.getOrNull(locked)?.let { ln ->
            ln.endTimeMs ?: preparedLines.getOrNull(locked + 1)?.timeMs ?: (ln.timeMs + 3_500L)
        } ?: (targetStart + 3_500L)
        if (currentPositionMs >= targetStart - 15L && currentPositionMs <= targetEnd + 250L) {
            seekLockedLineIndex = null
        } else {
            val remaining = (900L - (SystemClock.elapsedRealtime() - seekLockStartedElapsedMs)).coerceAtLeast(50L)
            delay(remaining)
            if (seekLockedLineIndex == locked) {
                seekLockedLineIndex = null
            }
        }
    }

    // Primary active line index: avoids advancing early before current line's final word finishes highlighting
    val computedActiveIndex = remember(currentPositionMs, preparedLines) {
        if (preparedLines.isEmpty()) {
            -1
        } else {
            val lookaheadMs = currentPositionMs + 20L
            val candidate = preparedLines.indexOfLast { it.timeMs <= lookaheadMs }
            if (candidate > 0) {
                val prevLine = preparedLines[candidate - 1]
                val nextStart = preparedLines[candidate].timeMs
                val prevLastWordEnd = prevLine.words.lastOrNull()?.endTimeMs
                // Hold previous line until its final native syllable word finishes (capped at +220ms past nextStart)
                if (prevLine.isNativeSyllableSynced &&
                    prevLastWordEnd != null &&
                    currentPositionMs < prevLastWordEnd - 25L &&
                    currentPositionMs < nextStart + 220L
                ) {
                    candidate - 1
                } else {
                    candidate
                }
            } else {
                candidate
            }
        }
    }

    val primaryActiveIndex = seekLockedLineIndex?.takeIf { it in preparedLines.indices } ?: computedActiveIndex

    val firstLineStartMs = preparedLines.firstOrNull()?.timeMs ?: 0L
    val showIntroDots = seekLockedLineIndex == null &&
        firstLineStartMs >= 4_200L &&
        currentPositionMs < firstLineStartMs - 140L

    val initialItemIndex = remember(trackKey, preparedLines.isNotEmpty()) {
        if (primaryActiveIndex >= 0) primaryActiveIndex + 1 else 0
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialItemIndex)
    var hasInitialPositioned by remember(trackKey, preparedLines.isNotEmpty()) { mutableStateOf(false) }
    var isProgrammaticScroll by remember(trackKey) { mutableStateOf(false) }
    var isAutoScrollPaused by remember(trackKey) { mutableStateOf(false) }
    var isUserTouching by remember(trackKey) { mutableStateOf(false) }
    var lastManualScrollTimestamp by remember(trackKey) { mutableLongStateOf(0L) }
    var lastScrolledLineIndex by remember(trackKey) { mutableIntStateOf(-1) }

    val firstVisibleLineIndex by remember(listState) {
        derivedStateOf { (listState.firstVisibleItemIndex - 1).coerceAtLeast(0) }
    }

    // Pause auto-scroll while Selection Mode is active so lines stay anchored while picking
    LaunchedEffect(isSelectionMode) {
        if (isSelectionMode) {
            isAutoScrollPaused = true
        } else {
            isAutoScrollPaused = false
        }
    }

    // Un-blur every line instantly while user touches, manually scrolls, browses ahead, or selects lines
    val suppressBlur = isAutoScrollPaused || isSelectionMode || isUserTouching || (listState.isScrollInProgress && !isProgrammaticScroll)

    // Top alpha mask clears the 0..46.dp Auto/Sync pill row completely, then ramps crisply into full
    // opacity by 62.dp so the active line anchored right at 60.dp sits cleanly as the FIRST visible line.
    val verticalEdgeFadeModifier = remember {
        Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val h = size.height
                val pillClearancePx = 46.dp.toPx().coerceAtMost(h * 0.14f)
                val topFadeEndPx = 62.dp.toPx().coerceAtMost(h * 0.20f)
                val bottomFadePx = 24.dp.toPx().coerceAtMost(h * 0.08f)
                if (h > topFadeEndPx + bottomFadePx + 4f) {
                    val clearFrac = (pillClearancePx / h).coerceIn(0.04f, 0.16f)
                    val topEndFrac = (topFadeEndPx / h).coerceIn(clearFrac + 0.02f, 0.24f)
                    val fadeSpan = (topEndFrac - clearFrac).coerceAtLeast(0.02f)
                    val bottomFrac = (bottomFadePx / h).coerceIn(0.02f, 0.08f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            clearFrac to Color.Transparent,
                            (clearFrac + fadeSpan * 0.45f) to Color.Black.copy(alpha = 0.35f),
                            topEndFrac to Color.Black,
                            (1f - bottomFrac) to Color.Black,
                            1.00f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
            }
    }

    val latestIsProgrammatic by rememberUpdatedState(isProgrammaticScroll)
    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
    val latestOnScrollDir by rememberUpdatedState(onScrollDirectionChange)
    val hideThresholdPx = with(density) { 30.dp.toPx() }
    val showThresholdPx = with(density) { 44.dp.toPx() }
    val minDeltaDeadzonePx = with(density) { 1.25.dp.toPx() }
    val nestedScrollConnection = remember(trackKey, hideThresholdPx, showThresholdPx, minDeltaDeadzonePx) {
        object : NestedScrollConnection {
            private var accumulatedDy = 0f
            private var lastEmittedHidden: Boolean? = null
            private var lastToggleElapsedMs = 0L

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && !latestIsProgrammatic && !latestIsSelectionMode) {
                    val dy = available.y
                    if (abs(dy) < minDeltaDeadzonePx) return Offset.Zero
                    if (dy < 0f) {
                        // Scrolling down (content moves up): accumulate downward intent
                        accumulatedDy = if (accumulatedDy > 0f) dy else (accumulatedDy + dy)
                        if (accumulatedDy <= -hideThresholdPx) {
                            val now = SystemClock.elapsedRealtime()
                            if (lastEmittedHidden != false || now - lastToggleElapsedMs >= 260L) {
                                lastEmittedHidden = true
                                lastToggleElapsedMs = now
                                accumulatedDy = 0f
                                latestOnScrollDir(true)
                            }
                        }
                    } else if (dy > 0f) {
                        // Scrolling up (content moves down): require sustained upward drag so
                        // thumb wobble or lift-off jitter never flickers bottom controls back in
                        accumulatedDy = if (accumulatedDy < 0f) dy else (accumulatedDy + dy)
                        if (accumulatedDy >= showThresholdPx) {
                            val now = SystemClock.elapsedRealtime()
                            if (lastEmittedHidden != true || now - lastToggleElapsedMs >= 280L) {
                                lastEmittedHidden = false
                                lastToggleElapsedMs = now
                                accumulatedDy = 0f
                                latestOnScrollDir(false)
                            }
                        }
                    }
                }
                return Offset.Zero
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
            .nestedScroll(nestedScrollConnection)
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
        // Position the active lyric right at the top of the lyrics viewport (immediately below the
        // Auto/Sync pills) so it renders as the VERY FIRST visible line on screen!
        val upperAnchorOffsetPx = with(density) {
            val anchorDp = if (isBottomChromeVisible) 60.dp else 66.dp
            anchorDp.toPx().roundToInt()
        }

        // Pre-position instantaneously BEFORE first reveal so an earlier verse NEVER flashes on open
        LaunchedEffect(trackKey, preparedLines.isNotEmpty(), upperAnchorOffsetPx) {
            if (preparedLines.isNotEmpty() && !hasInitialPositioned) {
                val targetItem = (primaryActiveIndex.coerceAtLeast(0) + 1)
                isProgrammaticScroll = true
                runCatching {
                    listState.scrollToItem(
                        index = targetItem,
                        scrollOffset = -upperAnchorOffsetPx
                    )
                }
                lastScrolledLineIndex = primaryActiveIndex
                isProgrammaticScroll = false
                hasInitialPositioned = true
            } else if (preparedLines.isEmpty()) {
                hasInitialPositioned = true
            }
        }

        // Smooth pixel-accurate auto-scroll & tap-to-seek scroll (avoids abrupt LazyListState jump snaps)
        suspend fun scrollToActiveLine(targetLineIdx: Int) {
            if (preparedLines.isEmpty()) return
            val clampedLine = targetLineIdx.coerceAtLeast(0)
            val itemIndex = clampedLine + 1
            isProgrammaticScroll = true
            try {
                if (reducedMotion) {
                    listState.scrollToItem(index = itemIndex, scrollOffset = -upperAnchorOffsetPx)
                } else {
                    val visibleInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                    if (visibleInfo != null) {
                        val deltaPx = (visibleInfo.offset - upperAnchorOffsetPx).toFloat()
                        if (abs(deltaPx) > 2f) {
                            listState.animateScrollBy(
                                value = deltaPx,
                                animationSpec = tween(
                                    durationMillis = 480,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        }
                    } else {
                        val firstVis = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                        val avgSize = listState.layoutInfo.visibleItemsInfo
                            .map { it.size }
                            .takeIf { it.isNotEmpty() }
                            ?.average()?.toFloat()
                            ?: with(density) { 84.dp.toPx() }
                        val indexGap = if (firstVis != null) abs(itemIndex - firstVis.index) else 99
                        if (firstVis != null && indexGap <= 5) {
                            val estTargetOffset = firstVis.offset + (itemIndex - firstVis.index) * (avgSize + with(density) { 22.dp.toPx() })
                            val deltaPx = estTargetOffset - upperAnchorOffsetPx
                            listState.animateScrollBy(
                                value = deltaPx,
                                animationSpec = tween(
                                    durationMillis = 520,
                                    easing = FastOutSlowInEasing
                                )
                            )
                            // Final gentle alignment once target enters visible layout
                            val landedInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                            if (landedInfo != null && abs(landedInfo.offset - upperAnchorOffsetPx) > 4) {
                                listState.animateScrollBy(
                                    value = (landedInfo.offset - upperAnchorOffsetPx).toFloat(),
                                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                                )
                            }
                        } else {
                            listState.animateScrollToItem(
                                index = itemIndex,
                                scrollOffset = -upperAnchorOffsetPx
                            )
                        }
                    }
                }
            } catch (_: Throwable) {
                // Ignore cancellation when a newer target arrives
            } finally {
                lastScrolledLineIndex = clampedLine
                isProgrammaticScroll = false
            }
        }

        LaunchedEffect(isAutoScrollPaused, lastManualScrollTimestamp, listState.isScrollInProgress, isSelectionMode) {
            if (!isSelectionMode && isAutoScrollPaused && !listState.isScrollInProgress) {
                delay(4_500L)
                isAutoScrollPaused = false
                scrollToActiveLine(primaryActiveIndex)
            }
        }

        LaunchedEffect(primaryActiveIndex, trackKey, hasInitialPositioned, isSelectionMode) {
            if (hasInitialPositioned &&
                !isSelectionMode &&
                !isAutoScrollPaused &&
                !listState.isScrollInProgress &&
                primaryActiveIndex >= 0 &&
                primaryActiveIndex != lastScrolledLineIndex
            ) {
                scrollToActiveLine(primaryActiveIndex)
            }
        }

        // Gently re-center active lyric when bottom controls show/hide so multi-line lyrics glide clear of the scrubber
        LaunchedEffect(isBottomChromeVisible, isSelectionMode) {
            if (hasInitialPositioned &&
                !isSelectionMode &&
                !isAutoScrollPaused &&
                !isUserTouching &&
                !listState.isScrollInProgress &&
                primaryActiveIndex >= 0
            ) {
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

        val activeInterludeAfterIndex = remember(primaryActiveIndex, currentPositionMs, preparedLines, seekLockedLineIndex) {
            if (seekLockedLineIndex != null || primaryActiveIndex !in preparedLines.indices) {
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

        val primaryLineObj = preparedLines.getOrNull(primaryActiveIndex)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (hasInitialPositioned) 1f else 0f }
                .then(verticalEdgeFadeModifier),
            contentPadding = PaddingValues(
                top = topContentPadding,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Item 0: Optional intro breathing dots when song starts with an instrumental intro
            item(key = "lyrics_intro_dots", contentType = "intro_dots") {
                AnimatedVisibility(
                    visible = showIntroDots && !isSelectionMode,
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(240)) + shrinkVertically(tween(260))
                ) {
                    InterludeBreathingDots(
                        startMs = 0L,
                        endMs = firstLineStartMs.coerceAtLeast(1L),
                        reportedPositionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        isSeeking = isSeeking || seekLockedLineIndex != null,
                        seekNonce = effectiveSeekNonce,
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
                // Only allow simultaneous secondary highlight for genuine overlapping opposite-voice duets
                // (never letting consecutive same-voice lines stay full bright white at once!)
                val isTrueDuetOverlap = !isPrimary &&
                    seekLockedLineIndex == null &&
                    primaryLineObj != null &&
                    line.isOppositeVoice != primaryLineObj.isOppositeVoice &&
                    line.isNativeSyllableSynced &&
                    currentPositionMs >= line.timeMs &&
                    currentPositionMs < lineEndMs

                val isInInterludeAfter = index == activeInterludeAfterIndex

                val isActive = (isPrimary || isTrueDuetOverlap) && !isInInterludeAfter
                val isPast = (primaryActiveIndex >= 0 && index < primaryActiveIndex && !isTrueDuetOverlap) || isInInterludeAfter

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

                // Dynamic background vocal lifecycle
                val bgStartMs = line.backgroundStartTimeMs ?: line.timeMs
                val bgEndMs = line.backgroundEndTimeMs ?: lineEndMs
                val bgFinishMs = maxOf(bgEndMs, lineEndMs)
                val bgContentActive = line.hasBackgroundVocal && (
                    (isActive && bgStartMs <= line.timeMs + 420L) ||
                        (currentPositionMs >= bgStartMs - 240L && currentPositionMs <= bgFinishMs + 280L)
                    )
                val isDepartingAboveFocal = primaryActiveIndex >= 0 &&
                    index < primaryActiveIndex &&
                    index >= firstVisibleLineIndex &&
                    currentPositionMs > bgFinishMs + 280L &&
                    currentPositionMs < bgFinishMs + 4_500L
                val holdBackgroundSlot = line.hasBackgroundVocal && (bgContentActive || isDepartingAboveFocal)

                val isSelectableLine = remember(line.text) { isShareableLyricLine(line.text) }
                val isSelectedLine = isSelectionMode && index in selectedLineIndices

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (line.isOppositeVoice) Alignment.End else Alignment.Start
                ) {
                    LyricLineItem(
                        lineIndex = index,
                        line = line,
                        isActive = isActive,
                        isPast = isPast,
                        distanceFromActive = distance,
                        suppressBlur = suppressBlur,
                        showBackgroundSlot = holdBackgroundSlot && !isSelectionMode,
                        backgroundVisibleAlpha = if (bgContentActive && !isSelectionMode) 1f else 0f,
                        reportedPositionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        isSeeking = isSeeking || seekLockedLineIndex != null,
                        seekNonce = effectiveSeekNonce,
                        playbackSpeed = playbackSpeed,
                        onBackdrop = onBackdrop,
                        onBackdropVariant = onBackdropVariant,
                        baseShadow = baseShadow,
                        reducedMotion = reducedMotion,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelectedLine,
                        isSelectable = isSelectableLine,
                        onClickLine = {
                            if (isSelectionMode) {
                                if (isSelectableLine) {
                                    onUserInteraction()
                                    onToggleSelectLine(index)
                                }
                                return@LyricLineItem
                            }
                            val nowTap = SystemClock.elapsedRealtime()
                            if (nowTap - lastTapSeekElapsedMs < 120L) return@LyricLineItem
                            lastTapSeekElapsedMs = nowTap
                            isAutoScrollPaused = false
                            onUserInteraction()
                            // Positive offset past startTimeMs + active target line lock prevents keyframe rounding flash
                            val safeSeekMs = (line.timeMs + 45L).coerceAtMost((lineEndMs - 20L).coerceAtLeast(line.timeMs))
                            seekLockedLineIndex = index
                            seekLockTargetLineStartMs = line.timeMs
                            seekLockStartedElapsedMs = nowTap
                            localSeekNonce++
                            onSeekTo(safeSeekMs)
                            scope.launch { scrollToActiveLine(index) }
                        }
                    )

                    if (gapAfterMs >= 4_200L && nextLineStartMs != null) {
                        AnimatedVisibility(
                            visible = isInInterludeAfter && !isSelectionMode,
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
                                isBuffering = isBuffering,
                                isSeeking = isSeeking || seekLockedLineIndex != null,
                                seekNonce = effectiveSeekNonce,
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

        // Floating "Sync" pill when manual scroll has paused auto-scroll (hidden during Selection Mode)
        AnimatedVisibility(
            visible = isAutoScrollPaused && !isSelectionMode,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.90f, animationSpec = tween(160)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = syncPillEndPadding)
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
    lineIndex: Int,
    line: SyncedLyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    suppressBlur: Boolean,
    showBackgroundSlot: Boolean,
    backgroundVisibleAlpha: Float,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isSeeking: Boolean,
    seekNonce: Long,
    playbackSpeed: Float,
    onBackdrop: Color,
    onBackdropVariant: Color,
    baseShadow: Shadow?,
    reducedMotion: Boolean,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isSelectable: Boolean = true,
    onClickLine: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isNativeSyllableActive = !isSelectionMode && isActive && line.isNativeSyllableSynced && line.words.isNotEmpty() && line.text.isNotBlank()
    val rightAlign = line.isOppositeVoice

    val targetScale = if (isSelectionMode) {
        if (isSelected) 1.0f else 0.96f
    } else {
        when {
            isActive -> 1.0f
            suppressBlur -> 0.94f
            distanceFromActive == 1 -> 0.92f
            else -> 0.88f
        }
    }
    val targetAlpha = if (isSelectionMode) {
        when {
            isSelected -> 1.0f
            !isSelectable -> 0.20f
            else -> 0.46f
        }
    } else {
        when {
            isActive -> 1.0f
            suppressBlur -> if (isPast) 0.58f else 0.76f
            distanceFromActive <= 1 -> if (isPast) 0.44f else 0.54f
            distanceFromActive == 2 -> if (isPast) 0.34f else 0.40f
            distanceFromActive == 3 -> 0.26f
            else -> 0.20f
        }
    }
    val targetBlurDp = when {
        isSelectionMode || reducedMotion || suppressBlur || isActive || distanceFromActive <= 0 -> 0.dp
        distanceFromActive == 1 -> 1.7.dp
        distanceFromActive == 2 -> 3.2.dp
        distanceFromActive == 3 -> 4.8.dp
        else -> 6.2.dp
    }

    // Tighten outgoing dim & blur transition (175ms) when advancing past a line so outgoing lines never linger bright
    val transitionMs = when {
        reducedMotion -> 0
        suppressBlur -> 150
        !isActive && isPast -> 175
        else -> 220
    }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (!isActive && isPast) Spring.StiffnessMediumLow else Spring.StiffnessLow
            )
        },
        label = "lyric_line_scale"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = transitionMs, easing = FastOutSlowInEasing),
        label = "lyric_line_alpha"
    )
    val animatedBlurDp by animateDpAsState(
        targetValue = targetBlurDp,
        animationSpec = tween(durationMillis = transitionMs, easing = FastOutSlowInEasing),
        label = "lyric_line_blur"
    )
    val animatedBgAlpha by animateFloatAsState(
        targetValue = backgroundVisibleAlpha,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280, easing = FastOutSlowInEasing),
        label = "lyric_bg_alpha"
    )

    val selectionBgColor by animateColorAsState(
        targetValue = if (isSelectionMode && isSelected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 160),
        label = "lyric_sel_bg"
    )
    val selectionBorderColor by animateColorAsState(
        targetValue = if (isSelectionMode && isSelected) Color.White.copy(alpha = 0.26f) else Color.Transparent,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 160),
        label = "lyric_sel_border"
    )
    val selectionPillShape = remember { RoundedCornerShape(14.dp) }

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
            .pressScale(
                interactionSource = interactionSource,
                pressedScale = if (isSelectionMode && !isSelectable) 1f else 0.97f
            )
            .clickable(
                enabled = !isSelectionMode || isSelectable,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClickLine
            )
            .then(blurModifier)
            .padding(horizontal = 12.dp, vertical = 1.dp)
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
                alpha = animatedAlpha
                clip = false
                transformOrigin = TransformOrigin(if (rightAlign) 1f else 0f, 0.5f)
            }
            .background(selectionBgColor, selectionPillShape)
            .then(
                if (isSelectionMode && isSelected) {
                    Modifier.border(1.dp, selectionBorderColor, selectionPillShape)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = if (isSelectionMode) 6.dp else 2.dp),
        horizontalAlignment = if (rightAlign) Alignment.End else Alignment.Start
    ) {
        // Main vocal line (27.sp Bold, tight 33.sp lineHeight, -0.3.sp letter spacing)
        if (isNativeSyllableActive) {
            SyllableTokenCanvas(
                lineIndex = lineIndex,
                lineKey = "main_${lineIndex}_${line.timeMs}",
                words = line.words,
                reportedPositionMs = reportedPositionMs,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                isSeeking = isSeeking,
                seekNonce = seekNonce,
                playbackSpeed = playbackSpeed,
                isBackground = false,
                rightAlign = rightAlign,
                onBackdrop = onBackdrop,
                baseShadow = baseShadow,
                reducedMotion = reducedMotion
            )
        } else {
            val isHighlighted = if (isSelectionMode) isSelected else isActive
            Text(
                text = displayText,
                fontFamily = InterFontFamily,
                fontSize = 27.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.3).sp,
                fontWeight = FontWeight.Bold,
                textAlign = if (rightAlign) TextAlign.End else TextAlign.Start,
                color = if (isHighlighted) onBackdrop else onBackdropVariant,
                style = TextStyle(shadow = if (isHighlighted) baseShadow else null),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Smooth non-clipping background vocal sub-line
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
                            lineIndex = lineIndex,
                            lineKey = "bg_${lineIndex}_${line.timeMs}_${line.backgroundStartTimeMs ?: 0L}",
                            words = bgWordsToRender,
                            reportedPositionMs = reportedPositionMs,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            isSeeking = isSeeking,
                            seekNonce = seekNonce,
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
 * Isolated vsync-interpolated syllable renderer running purely inside the GPU draw phase:
 * - Every word token is keyed strictly by `(lineIndex, wordIndex, startChar..endChar)` and measured
 *   with `skipCache = true` so duplicate words in the same line NEVER share an underlying
 *   `TextLayoutResult` / `AndroidTextPaint` halo state.
 * - Pauses extrapolation while seeking/buffering, clamps max extrapolation ahead of the last sync
 *   anchor to 200ms, and reconciles drift smoothly & monotonically without rollback stutter.
 */
@Composable
private fun SyllableTokenCanvas(
    lineIndex: Int,
    lineKey: String,
    words: List<SyncedLyricWord>,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isSeeking: Boolean,
    seekNonce: Long,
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
    val lastSeekNonceRef = remember(lineKey) { mutableLongStateOf(seekNonce) }
    val lastRenderedPosRef = remember(lineKey) { mutableLongStateOf(reportedPositionMs) }

    val canExtrapolate = isPlaying && !isBuffering && !isSeeking && !reducedMotion

    LaunchedEffect(reportedPositionMs, isPlaying, isBuffering, isSeeking, seekNonce, playbackSpeed) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val seekOccurred = seekNonce != lastSeekNonceRef.longValue
        lastSeekNonceRef.longValue = seekNonce

        if (!canExtrapolate || seekOccurred) {
            anchorPosRef.longValue = reportedPositionMs
            anchorElapsedRef.longValue = nowElapsed
            lastRenderedPosRef.longValue = reportedPositionMs
            frameElapsedState.longValue = nowElapsed
            return@LaunchedEffect
        }

        val clampedElapsed = (nowElapsed - anchorElapsedRef.longValue).coerceIn(0L, 200L)
        val predicted = anchorPosRef.longValue + (clampedElapsed * playbackSpeed).toLong()
        val drift = reportedPositionMs - predicted

        when {
            // Large jump (e.g. external seek or track restart): resync immediately
            abs(drift) > 420L -> {
                anchorPosRef.longValue = reportedPositionMs
                anchorElapsedRef.longValue = nowElapsed
                lastRenderedPosRef.longValue = reportedPositionMs
                frameElapsedState.longValue = nowElapsed
            }
            // Player is ahead of local prediction: advance smoothly without stalling
            drift > 20L -> {
                val reconciled = predicted + (drift * 0.65f).toLong()
                anchorPosRef.longValue = maxOf(reconciled, lastRenderedPosRef.longValue)
                anchorElapsedRef.longValue = nowElapsed
            }
            // Local prediction slightly overshot player: hold monotonically at current visual position
            // until real playback catches up (zero backward rollback stutter!)
            drift < -20L -> {
                anchorPosRef.longValue = maxOf(reportedPositionMs, lastRenderedPosRef.longValue)
                anchorElapsedRef.longValue = nowElapsed
            }
        }
    }

    LaunchedEffect(lineKey, canExtrapolate) {
        if (!canExtrapolate) {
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

        val layoutData = remember(lineIndex, words, maxWidthPx, textStyle, rightAlign) {
            measureAndWrapSyllableTokens(
                lineIndex = lineIndex,
                words = words,
                maxWidthPx = maxWidthPx,
                lineStepPx = lineStepPx,
                topOffsetPx = topLiftPadPx,
                rightAlign = rightAlign,
                measureToken = { text ->
                    // skipCache = true guarantees every (lineIndex, wordIndex) gets its OWN isolated
                    // TextLayoutResult / AndroidTextPaint so repeating words NEVER share shadow/halo state!
                    textMeasurer.measure(
                        text = text,
                        style = textStyle,
                        maxLines = 1,
                        softWrap = false,
                        skipCache = true,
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
        val effectiveBaseShadow = baseShadow ?: Shadow.None

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
        ) {
            val nowElapsed = frameElapsedState.longValue
            val smoothPosMs = if (canExtrapolate) {
                val deltaElapsed = (nowElapsed - anchorElapsedRef.longValue).coerceIn(0L, 200L)
                val extrapolated = anchorPosRef.longValue + (deltaElapsed * playbackSpeed).toLong()
                maxOf(extrapolated, lastRenderedPosRef.longValue)
            } else {
                anchorPosRef.longValue
            }
            lastRenderedPosRef.longValue = smoothPosMs

            val maxFeatherPx = if (isBackground) 18.dp.toPx() else 22.dp.toPx()
            val maxLiftPx = if (reducedMotion) 0f else (if (isBackground) 1.4.dp else 1.9.dp).toPx()
            val maxGlowBlurPx = if (isBackground) 7.dp.toPx() else 9.dp.toPx()

            for (token in layoutData.tokens) {
                // Strictly per-(lineIndex, wordIndex, startChar..endChar) timing & halo evaluation
                val dur = (token.endTimeMs - token.startTimeMs).coerceAtLeast(1L).toFloat()
                val rawProgress = ((smoothPosMs - token.startTimeMs).toFloat() / dur).coerceIn(0f, 1f)

                if (rawProgress <= 0.001f) {
                    drawText(
                        textLayoutResult = token.layoutResult,
                        color = unlitColor,
                        topLeft = Offset(token.x, token.y),
                        shadow = Shadow.None
                    )
                    continue
                }

                // Organic ease-out vertical lift while singing + smooth settle over 300ms
                val inv = 1f - rawProgress
                val easeOut = 1f - inv * inv * inv
                val postDecay = if (smoothPosMs > token.endTimeMs) {
                    (1f - ((smoothPosMs - token.endTimeMs).toFloat() / 300f).coerceIn(0f, 1f))
                } else {
                    1f
                }
                val floatAmount = (easeOut * postDecay).coerceIn(0f, 1f)
                val liftY = -maxLiftPx * floatAmount

                // Soft luminous white halo strictly scoped to this (lineIndex, wordIndex) token
                val activeShadow = if (!reducedMotion && floatAmount > 0.04f) {
                    val glowAlphaMax = if (isBackground) 0.25f else 0.34f
                    Shadow(
                        color = litColor.copy(alpha = (glowAlphaMax * floatAmount).coerceIn(0f, glowAlphaMax)),
                        offset = Offset.Zero,
                        blurRadius = (maxGlowBlurPx * floatAmount).coerceAtLeast(2f)
                    )
                } else {
                    effectiveBaseShadow
                }

                if (rawProgress >= 0.999f) {
                    drawText(
                        textLayoutResult = token.layoutResult,
                        color = litColor,
                        topLeft = Offset(token.x, token.y + liftY),
                        shadow = activeShadow
                    )
                } else {
                    val segWidth = token.width.coerceAtLeast(2f)
                    val effectiveFeather = min(maxFeatherPx, (segWidth * 0.65f).coerceAtLeast(4f))
                    val sweepEdgeX = (segWidth + effectiveFeather) * rawProgress
                    val gradStartX = sweepEdgeX - effectiveFeather
                    val gradEndX = sweepEdgeX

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

private data class IndexedSyllableWord(
    val wordIndex: Int,
    val startChar: Int,
    val endChar: Int,
    val word: SyncedLyricWord
)

/**
 * Measures and wraps syllable tokens into visual lines while assigning each token a unique
 * `(lineIndex, wordIndex, startChar..endChar)` identity and keeping intra-word syllables
 * (`isSpaceAfter == false`) glued together inside indivisible word clusters.
 */
private fun measureAndWrapSyllableTokens(
    lineIndex: Int,
    words: List<SyncedLyricWord>,
    maxWidthPx: Float,
    lineStepPx: Float,
    topOffsetPx: Float,
    rightAlign: Boolean,
    measureToken: (String) -> TextLayoutResult
): MeasuredSyllableLineLayout {
    if (words.isEmpty()) return MeasuredSyllableLineLayout(emptyList(), topOffsetPx + lineStepPx)

    val clusters = mutableListOf<List<IndexedSyllableWord>>()
    var currentCluster = mutableListOf<IndexedSyllableWord>()
    var charCursor = 0
    words.forEachIndexed { wIdx, w ->
        val startChar = charCursor
        val endChar = startChar + w.text.length
        charCursor = endChar + if (w.isSpaceAfter) 1 else 0
        currentCluster.add(
            IndexedSyllableWord(
                wordIndex = wIdx,
                startChar = startChar,
                endChar = endChar,
                word = w
            )
        )
        if (w.isSpaceAfter) {
            clusters.add(currentCluster)
            currentCluster = mutableListOf()
        }
    }
    if (currentCluster.isNotEmpty()) {
        clusters.add(currentCluster)
    }

    val rows = mutableListOf<MutableList<MeasuredSyllableToken>>()
    var currentRow = mutableListOf<MeasuredSyllableToken>()
    var cursorX = 0f
    var cursorY = topOffsetPx
    var maxBottom = topOffsetPx + lineStepPx

    for (cluster in clusters) {
        val layouts = cluster.map { indexed ->
            val piece = if (indexed.word.isSpaceAfter) "${indexed.word.text} " else indexed.word.text
            indexed to measureToken(piece)
        }
        val clusterWidth = layouts.sumOf { it.second.size.width }.toFloat()

        if (cursorX > 0f && cursorX + clusterWidth > maxWidthPx) {
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            currentRow = mutableListOf()
            cursorX = 0f
            cursorY += lineStepPx
        }

        for ((indexed, layout) in layouts) {
            val w = layout.size.width.toFloat()
            val h = layout.size.height.toFloat()
            val syl = indexed.word
            currentRow.add(
                MeasuredSyllableToken(
                    lineIndex = lineIndex,
                    wordIndex = indexed.wordIndex,
                    startChar = indexed.startChar,
                    endChar = indexed.endChar,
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
 * pauses extrapolation during seeking/buffering and reconciles drift monotonically.
 */
@Composable
private fun InterludeBreathingDots(
    startMs: Long,
    endMs: Long,
    reportedPositionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isSeeking: Boolean = false,
    seekNonce: Long = 0L,
    playbackSpeed: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val anchorPosRef = remember(startMs, endMs) { mutableLongStateOf(reportedPositionMs) }
    val anchorElapsedRef = remember(startMs, endMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val frameElapsedState = remember(startMs, endMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val lastSeekNonceRef = remember(startMs, endMs) { mutableLongStateOf(seekNonce) }

    val canExtrapolate = isPlaying && !isBuffering && !isSeeking && !reducedMotion

    LaunchedEffect(reportedPositionMs, isPlaying, isBuffering, isSeeking, seekNonce, playbackSpeed, startMs, endMs) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val seekOccurred = seekNonce != lastSeekNonceRef.longValue
        lastSeekNonceRef.longValue = seekNonce

        if (!canExtrapolate || seekOccurred) {
            anchorPosRef.longValue = reportedPositionMs
            anchorElapsedRef.longValue = nowElapsed
            frameElapsedState.longValue = nowElapsed
            return@LaunchedEffect
        }
        val clampedElapsed = (nowElapsed - anchorElapsedRef.longValue).coerceIn(0L, 200L)
        val predicted = anchorPosRef.longValue + (clampedElapsed * playbackSpeed).toLong()
        if (abs(reportedPositionMs - predicted) > 60L) {
            anchorPosRef.longValue = reportedPositionMs
            anchorElapsedRef.longValue = nowElapsed
            frameElapsedState.longValue = nowElapsed
        }
    }

    LaunchedEffect(startMs, endMs, canExtrapolate) {
        if (!canExtrapolate) {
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
        val smoothPosMs = if (canExtrapolate) {
            val deltaElapsed = (nowElapsed - anchorElapsedRef.longValue).coerceIn(0L, 200L)
            anchorPosRef.longValue + (deltaElapsed * playbackSpeed).toLong()
        } else {
            anchorPosRef.longValue
        }
        val totalDur = (endMs - startMs).coerceAtLeast(1L).toFloat()
        val progress = ((smoothPosMs - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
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
            val breatheWave = if (canExtrapolate) {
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
