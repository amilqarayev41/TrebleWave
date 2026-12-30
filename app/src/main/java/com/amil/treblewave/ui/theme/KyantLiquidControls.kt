package com.amil.treblewave.ui.theme

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ported from Kyant0/AndroidLiquidGlass catalog (`DampedDragAnimation.kt`, Apache-2.0):
 * Spring-damped drag & press-scale physics driving interactive Liquid Glass tabs, toggles,
 * and sliders with velocity-based squash-and-stretch.
 */
class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedFloatingPointRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float,
    val pressedScale: Float,
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    val onDragStopped: DampedDragAnimation.() -> Unit,
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
) {
    private val safeSpan: Float
        get() = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)

    private val valueAnimationSpec =
        spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec =
        spring(0.5f, 300f, (visibilityThreshold * 10f).coerceAtLeast(0.01f))
    private val pressProgressAnimationSpec =
        spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec =
        spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec =
        spring(0.7f, 250f, 0.001f)

    private val valueAnimation =
        Animatable(initialValue.coerceIn(valueRange), visibilityThreshold)
    private val velocityAnimation =
        Animatable(0f, 5f)
    private val pressProgressAnimation =
        Animatable(0f, 0.001f)
    private val scaleXAnimation =
        Animatable(initialScale, 0.001f)
    private val scaleYAnimation =
        Animatable(initialScale, 0.001f)

    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()

    val value: Float get() = valueAnimation.value
    val progress: Float get() = ((value - valueRange.start) / safeSpan).coerceIn(0f, 1f)
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        inspectDragGestures(
            onDragStart = { down ->
                onDragStarted(down.position)
                press()
            },
            onDragEnd = {
                onDragStopped()
                release()
            },
            onDragCancel = {
                onDragStopped()
                release()
            }
        ) { _, dragAmount ->
            onDrag(size, dragAmount)
        }
    }

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            awaitFrame()
            if (value != targetValue) {
                val threshold = safeSpan * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    fun snapToValue(value: Float) {
        val target = value.coerceIn(valueRange)
        animationScope.launch {
            valueAnimation.snapTo(target)
        }
    }

    fun updateValue(value: Float) {
        val target = value.coerceIn(valueRange)
        animationScope.launch {
            launch { valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() } }
        }
    }

    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val target = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(target, valueAnimationSpec) }
                if (velocity != 0f) {
                    launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                }
                release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(
            System.currentTimeMillis(),
            Offset(value, 0f)
        )
        val targetVelocity = velocityTracker.calculateVelocity().x / safeSpan
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
    }
}

suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val initialDown = awaitFirstDown(false, PointerEventPass.Initial)
        val down = awaitFirstDown(false)
        val drag = initialDown

        onDragStart(down)
        onDrag(drag, Offset.Zero)
        val upEvent =
            inspectDrag(
                pointerId = drag.id,
                onDrag = { onDrag(it, it.positionChange()) }
            )
        if (upEvent == null) {
            onDragCancel()
        } else {
            onDragEnd(upEvent)
        }
    }
}

private suspend inline fun AwaitPointerEventScope.inspectDrag(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit
): PointerInputChange? {
    val isPointerUp = currentEvent.changes.fastFirstOrNull { it.id == pointerId }?.pressed != true
    if (isPointerUp) {
        return null
    }
    var pointer = pointerId
    while (true) {
        val change = awaitInspectDragOrUp(pointer) ?: return null
        if (change.isConsumed) {
            return null
        }
        if (change.changedToUpIgnoreConsumed()) {
            return change
        }
        onDrag(change)
        pointer = change.id
    }
}

private suspend inline fun AwaitPointerEventScope.awaitInspectDragOrUp(
    pointerId: PointerId
): PointerInputChange? {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val dragEvent = event.changes.fastFirstOrNull { it.id == pointer } ?: return null
        if (dragEvent.changedToUpIgnoreConsumed()) {
            val otherDown = event.changes.fastFirstOrNull { it.pressed }
            if (otherDown == null) {
                return dragEvent
            } else {
                pointer = otherDown.id
            }
        } else {
            val hasDragged = dragEvent.previousPosition != dragEvent.position
            if (hasDragged) {
                return dragEvent
            }
        }
    }
}

/**
 * Authentic Kyant0 `LiquidToggle` adapted to TrebleWave's monochrome AMOLED Dark & Light palette:
 * pressing or dragging smoothly melts the capsule thumb into a crystal-clear optical glass droplet
 * with 7-band chromatic dispersion refracting the track underneath via [rememberCombinedBackdrop].
 */
@Composable
fun KyantLiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: Backdrop? = null
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    if (!liquidGlass) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = modifier
        )
        return
    }

    val isDark = LocalIsDarkTheme.current
    val resolvedBackdrop = backdrop ?: LocalLiquidGlassBackdrop.current?.backdrop ?: emptyBackdrop()
    val checkedTrackColor = if (isDark) Color(0xFF686870) else Color(0xFF1C1C1E)
    val uncheckedTrackColor = if (isDark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.22f)

    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val dragWidth = with(density) { 20f.dp.toPx() }
    val animationScope = rememberCoroutineScope()
    val latestChecked by rememberUpdatedState(checked)
    val latestOnChange by rememberUpdatedState(onCheckedChange)
    val latestEnabled by rememberUpdatedState(enabled)

    var didDrag by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }

    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.48f,
            onDragStarted = {},
            onDragStopped = {
                if (!latestEnabled) {
                    didDrag = false
                    return@DampedDragAnimation
                }
                if (didDrag) {
                    fraction = if (targetValue >= 0.5f) 1f else 0f
                    val next = fraction == 1f
                    if (next != latestChecked) latestOnChange(next)
                    didDrag = false
                } else {
                    val next = !latestChecked
                    fraction = if (next) 1f else 0f
                    latestOnChange(next)
                }
            },
            onDrag = { _, dragAmount ->
                if (!latestEnabled) return@DampedDragAnimation
                if (!didDrag && abs(dragAmount.x) > 1.5f) {
                    didDrag = true
                }
                if (didDrag) {
                    val delta = dragAmount.x / dragWidth
                    fraction =
                        if (isLtr) (fraction + delta).coerceIn(0f, 1f)
                        else (fraction - delta).coerceIn(0f, 1f)
                }
            }
        )
    }

    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction }
            .collectLatest { f ->
                dampedDragAnimation.updateValue(f)
            }
    }
    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        if (target != fraction) {
            fraction = target
            dampedDragAnimation.animateToValue(target)
        }
    }

    val trackBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(
        resolvedBackdrop,
        rememberBackdrop(trackBackdrop) { drawBackdrop ->
            val progress = dampedDragAnimation.pressProgress
            val scaleX = lerp(2f / 3f, 0.78f, progress)
            val scaleY = lerp(0f, 0.78f, progress)
            scale(scaleX, scaleY) {
                drawBackdrop()
            }
        }
    )

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .semantics { role = Role.Switch }
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop)
                .clip(CircleShape)
                .drawBehind {
                    val f = dampedDragAnimation.value
                    drawRect(lerp(uncheckedTrackColor, checkedTrackColor, f))
                }
                .size(60.dp, 28.dp)
        )

        Box(
            Modifier
                .graphicsLayer {
                    val f = dampedDragAnimation.value
                    val padding = 2f.dp.toPx()
                    translationX =
                        if (isLtr) lerp(padding, padding + dragWidth, f)
                        else lerp(-padding, -(padding + dragWidth), f)
                }
                .then(if (enabled) dampedDragAnimation.modifier else Modifier)
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { CircleShape },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                blur(8f.dp.toPx() * (1f - progress))
                                lens(
                                    refractionHeight = 5f.dp.toPx() * progress,
                                    refractionAmount = 10f.dp.toPx() * progress,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Ambient.copy(
                                    width = Highlight.Ambient.width / 1.5f,
                                    blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                    alpha = progress
                                )
                            },
                            shadow = {
                                Shadow(
                                    radius = 4f.dp,
                                    color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.12f)
                                )
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress
                                InnerShadow(
                                    radius = 4f.dp * progress,
                                    alpha = progress
                                )
                            },
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val vel = dampedDragAnimation.velocity / 50f
                                scaleX /= 1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(Color.White.copy(alpha = 1f - progress))
                            }
                        )
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                    }
                )
                .size(36.dp, 24.dp)
        )
    }
}

/**
 * Authentic Kyant0 `LiquidSlider` with optical crystal-droplet thumb refraction (magnifying the
 * track and optional [trackOverlay] such as A-B Loop markers right through the thumb while dragging).
 * Falls back cleanly to standard Material 3 [Slider] when Liquid Glass is disabled in Settings.
 */
@Composable
fun KyantLiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    steps: Int = 0,
    backdrop: Backdrop? = null,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color = if (LocalIsDarkTheme.current) {
        Color(0xFF787880).copy(alpha = 0.36f)
    } else {
        Color(0xFF787878).copy(alpha = 0.22f)
    },
    thumbColor: Color = Color.White,
    trackHeight: Dp = 6.dp,
    thumbWidth: Dp = 36.dp,
    thumbHeight: Dp = 22.dp,
    trackOverlay: (@Composable BoxScope.(trackWidthDp: Dp) -> Unit)? = null
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    if (!liquidGlass && trackOverlay == null) {
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = thumbColor,
                activeTrackColor = activeTrackColor,
                inactiveTrackColor = inactiveTrackColor
            ),
            modifier = modifier
        )
        return
    }

    val isDark = LocalIsDarkTheme.current
    val resolvedBackdrop = backdrop
        ?: LocalLiquidGlassBackdrop.current?.backdrop
        ?: emptyBackdrop()
    val safeSpan = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestRange by rememberUpdatedState(valueRange)

    val trackBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidthPx = constraints.maxWidth.coerceAtLeast(1)
        val trackWidthDp = maxWidth
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var isDraggingThumb by remember { mutableStateOf(false) }

        val dampedDragAnimation = remember(animationScope, valueRange.start, valueRange.endInclusive) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = clampedValue,
                valueRange = valueRange,
                visibilityThreshold = (safeSpan * 0.002f).coerceAtLeast(0.0005f),
                initialScale = 1f,
                pressedScale = 1.42f,
                onDragStarted = {
                    if (latestEnabled) {
                        isDraggingThumb = true
                    }
                },
                onDragStopped = {
                    if (isDraggingThumb) {
                        isDraggingThumb = false
                        latestOnChange(targetValue)
                        latestOnFinished?.invoke()
                    }
                },
                onDrag = { _, dragAmount ->
                    if (!latestEnabled) return@DampedDragAnimation
                    val range = latestRange
                    val span = (range.endInclusive - range.start).coerceAtLeast(1e-5f)
                    val delta = span * (dragAmount.x / trackWidthPx.toFloat())
                    val next = (if (isLtr) targetValue + delta else targetValue - delta)
                        .coerceIn(range.start, range.endInclusive)
                    updateValue(next)
                    latestOnChange(next)
                }
            )
        }

        LaunchedEffect(clampedValue, isDraggingThumb) {
            if (!isDraggingThumb && abs(dampedDragAnimation.targetValue - clampedValue) > safeSpan * 0.001f) {
                dampedDragAnimation.updateValue(clampedValue)
            }
        }

        // Track layer captured into trackBackdrop so the crystal glass thumb refracts it live
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layerBackdrop(trackBackdrop),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(inactiveTrackColor)
                    .then(
                        if (enabled) {
                            Modifier.pointerInput(animationScope, valueRange.start, valueRange.endInclusive, trackWidthPx) {
                                detectTapGestures { position ->
                                    val frac = (position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                                    val target = (if (isLtr) {
                                        valueRange.start + safeSpan * frac
                                    } else {
                                        valueRange.endInclusive - safeSpan * frac
                                    }).coerceIn(valueRange.start, valueRange.endInclusive)
                                    dampedDragAnimation.animateToValue(target)
                                    latestOnChange(target)
                                    latestOnFinished?.invoke()
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
                    .height(trackHeight)
                    .fillMaxWidth()
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(activeTrackColor)
                    .height(trackHeight)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val w = (constraints.maxWidth * dampedDragAnimation.progress)
                            .roundToInt()
                            .coerceIn(0, constraints.maxWidth)
                        layout(w, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
            )

            if (trackOverlay != null) {
                trackOverlay(trackWidthDp)
            }
        }

        val combinedBackdrop = rememberCombinedBackdrop(
            resolvedBackdrop,
            rememberBackdrop(trackBackdrop) { drawBackdrop ->
                val progress = dampedDragAnimation.pressProgress
                val sX = lerp(2f / 3f, 1f, progress)
                val sY = lerp(0f, 1f, progress)
                scale(sX, sY) {
                    drawBackdrop()
                }
            }
        )

        // Refracting Liquid Glass capsule thumb
        Box(
            modifier = Modifier
                .graphicsLayer {
                    if (size.isSpecified) {
                        val rawX = (-size.width / 2f + trackWidthPx * dampedDragAnimation.progress)
                            .coerceIn(-size.width / 4f, trackWidthPx - size.width * 3f / 4f)
                        translationX = rawX * if (isLtr) 1f else -1f
                    }
                }
                .then(if (enabled) dampedDragAnimation.modifier else Modifier)
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { CircleShape },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                blur(8f.dp.toPx() * (1f - progress))
                                lens(
                                    refractionHeight = 10f.dp.toPx() * progress,
                                    refractionAmount = 14f.dp.toPx() * progress,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Ambient.copy(
                                    width = Highlight.Ambient.width / 1.5f,
                                    blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                    alpha = progress
                                )
                            },
                            shadow = {
                                Shadow(
                                    radius = 5f.dp,
                                    color = Color.Black.copy(alpha = if (isDark) 0.28f else 0.14f)
                                )
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress
                                InnerShadow(
                                    radius = 4f.dp * progress,
                                    alpha = progress
                                )
                            },
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val vel = dampedDragAnimation.velocity / 10f
                                scaleX /= 1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(thumbColor.copy(alpha = 1f - progress))
                            }
                        )
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(thumbColor)
                    }
                )
                .size(thumbWidth, thumbHeight)
        )
    }
}

/**
 * Vertical Kyant0 `LiquidSlider` built for the 10-band Graphic Equalizer (`-12 dB .. +12 dB`),
 * turning the vertical band knob into a live refracting optical glass droplet while dragging.
 */
@Composable
fun KyantVerticalLiquidEqSlider(
    gainDb: Float,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val resolvedBackdrop = backdrop ?: LocalLiquidGlassBackdrop.current?.backdrop ?: emptyBackdrop()
    val activeColor = if (enabled) cs.primary else cs.onSurfaceVariant
    val trackColor = if (isDark) Color(0xFF787880).copy(alpha = 0.34f) else Color(0xFF787878).copy(alpha = 0.20f)
    val latestOnGain by rememberUpdatedState(onGainChange)
    val latestEnabled by rememberUpdatedState(enabled)

    val trackBackdrop = rememberLayerBackdrop()
    val animationScope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(178.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = LocalDensity.current
        val padPx = with(density) { 14.dp.toPx() }
        val usablePx = (totalHeightPx - padPx * 2f).coerceAtLeast(1f)

        var isDragging by remember { mutableStateOf(false) }
        val damped = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = gainDb.coerceIn(-12f, 12f),
                valueRange = -12f..12f,
                visibilityThreshold = 0.05f,
                initialScale = 1f,
                pressedScale = 1.42f,
                onDragStarted = {
                    if (latestEnabled) isDragging = true
                },
                onDragStopped = {
                    if (isDragging) {
                        isDragging = false
                        val snapped = (targetValue * 2f).roundToInt() / 2f
                        latestOnGain(if (abs(snapped) < 0.35f) 0f else snapped)
                    }
                },
                onDrag = { _, dragAmount ->
                    if (!latestEnabled) return@DampedDragAnimation
                    val deltaDb = -24f * (dragAmount.y / usablePx)
                    val next = (targetValue + deltaDb).coerceIn(-12f, 12f)
                    updateValue(next)
                    val snapped = (next * 2f).roundToInt() / 2f
                    latestOnGain(if (abs(snapped) < 0.35f) 0f else snapped)
                }
            )
        }

        LaunchedEffect(gainDb, isDragging) {
            if (!isDragging && abs(damped.targetValue - gainDb) > 0.05f) {
                damped.updateValue(gainDb.coerceIn(-12f, 12f))
            }
        }

        val normFromTop = ((12f - damped.value) / 24f).coerceIn(0f, 1f)
        val centerY = padPx + usablePx * 0.5f
        val thumbCenterY = padPx + normFromTop * usablePx

        // Vertical track captured into trackBackdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .layerBackdrop(trackBackdrop)
                .then(
                    if (enabled) {
                        Modifier.pointerInput(animationScope, usablePx) {
                            detectTapGestures { pos ->
                                val norm = ((pos.y - padPx) / usablePx).coerceIn(0f, 1f)
                                val raw = 12f - norm * 24f
                                val snapped = (raw * 2f).roundToInt() / 2f
                                val finalDb = if (abs(snapped) < 0.35f) 0f else snapped
                                damped.animateToValue(finalDb)
                                latestOnGain(finalDb)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .drawBehind {
                    val cx = size.width * 0.5f
                    val trackW = 5.dp.toPx()
                    drawLine(
                        color = trackColor,
                        start = Offset(cx, padPx),
                        end = Offset(cx, padPx + usablePx),
                        strokeWidth = trackW,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    // 0 dB reference notch
                    drawLine(
                        color = cs.outline.copy(alpha = 0.55f),
                        start = Offset(cx - 7.dp.toPx(), centerY),
                        end = Offset(cx + 7.dp.toPx(), centerY),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    // Active fill from 0 dB center to thumb
                    drawLine(
                        color = activeColor,
                        start = Offset(cx, centerY),
                        end = Offset(cx, thumbCenterY),
                        strokeWidth = trackW,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
        )

        val combinedBackdrop = rememberCombinedBackdrop(
            resolvedBackdrop,
            rememberBackdrop(trackBackdrop) { drawBackdrop ->
                val p = damped.pressProgress
                scale(lerp(0f, 1f, p), lerp(2f / 3f, 1f, p)) {
                    drawBackdrop()
                }
            }
        )

        Box(
            modifier = Modifier
                .graphicsLayer {
                    if (size.isSpecified) {
                        translationY = thumbCenterY - size.height * 0.5f
                    }
                }
                .then(if (enabled) damped.modifier else Modifier)
                .then(
                    if (liquidGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { CircleShape },
                            effects = {
                                val p = damped.pressProgress
                                blur(6f.dp.toPx() * (1f - p))
                                lens(
                                    refractionHeight = 6f.dp.toPx() * p,
                                    refractionAmount = 10f.dp.toPx() * p,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                val p = damped.pressProgress
                                Highlight.Ambient.copy(
                                    width = Highlight.Ambient.width / 1.5f,
                                    blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                    alpha = p
                                )
                            },
                            shadow = {
                                Shadow(
                                    radius = 4f.dp,
                                    color = Color.Black.copy(alpha = if (isDark) 0.30f else 0.16f)
                                )
                            },
                            innerShadow = {
                                val p = damped.pressProgress
                                InnerShadow(radius = 3.5.dp * p, alpha = p)
                            },
                            layerBlock = {
                                scaleX = damped.scaleX
                                scaleY = damped.scaleY
                            },
                            onDrawSurface = {
                                val p = damped.pressProgress
                                drawRect(Color.White.copy(alpha = 1f - p))
                            }
                        )
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(activeColor)
                    }
                )
                .size(20.dp, 26.dp)
        )
    }
}
