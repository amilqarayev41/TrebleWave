package com.amil.treblewave.ui.theme

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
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

/**
 * Ported from Kyant0/AndroidLiquidGlass catalog (`DampedDragAnimation.kt`, Apache-2.0):
 * Spring-damped drag & press-scale physics driving interactive Liquid Glass tabs and toggles
 * with velocity-based squash-and-stretch.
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
    val lockVerticalScrollOnHorizontalDrag: Boolean = false,
    val onDragCancelled: (DampedDragAnimation.() -> Unit)? = null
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

    val modifier: Modifier = Modifier.pointerInput(lockVerticalScrollOnHorizontalDrag) {
        if (lockVerticalScrollOnHorizontalDrag) {
            inspectHorizontalLockedDragGestures(
                onDragStart = { down ->
                    onDragStarted(down.position)
                    press()
                },
                onDragEnd = {
                    onDragStopped()
                    release()
                },
                onDragCancel = {
                    (onDragCancelled ?: onDragStopped).invoke(this@DampedDragAnimation)
                    release()
                }
            ) { _, dragAmount ->
                onDrag(size, dragAmount)
            }
        } else {
            var didStartDrag = false
            inspectDragGestures(
                onDragStart = { down ->
                    didStartDrag = false
                    onDragStarted(down.position)
                },
                onDragEnd = {
                    if (didStartDrag) {
                        onDragStopped()
                        release()
                    }
                },
                onDragCancel = {
                    if (didStartDrag) {
                        (onDragCancelled ?: onDragStopped).invoke(this@DampedDragAnimation)
                        release()
                    }
                }
            ) { _, dragAmount ->
                if (!didStartDrag && abs(dragAmount.x) > 1.5f) {
                    didStartDrag = true
                    press()
                }
                if (didStartDrag) {
                    onDrag(size, dragAmount)
                }
            }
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
                val target = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(target, valueAnimationSpec) }
                if (velocity != 0f) {
                    launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                }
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

suspend fun PointerInputScope.inspectHorizontalLockedDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onDragStart(down)
        var pointer = down.id
        var totalDx = 0f
        var totalDy = 0f
        var horizontalLocked = false
        var endedNormally: PointerInputChange? = null

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.fastFirstOrNull { it.id == pointer } ?: break
            if (change.changedToUpIgnoreConsumed()) {
                val otherDown = event.changes.fastFirstOrNull { it.pressed }
                if (otherDown == null) {
                    if (horizontalLocked) change.consume()
                    endedNormally = change
                    break
                } else {
                    pointer = otherDown.id
                    continue
                }
            }
            if (!horizontalLocked && change.isConsumed) {
                break
            }
            val delta = change.positionChange()
            if (delta != Offset.Zero) {
                totalDx += delta.x
                totalDy += delta.y
                if (!horizontalLocked) {
                    when {
                        // Lock horizontal axis early (before parent verticalScroll hits touch slop)
                        // so sliding the toggle horizontally completely locks vertical screen scroll.
                        abs(totalDx) >= 3f && abs(totalDx) >= abs(totalDy) * 0.75f -> {
                            horizontalLocked = true
                            change.consume()
                            onDrag(change, Offset(totalDx, 0f))
                        }
                        abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx) * 1.4f -> {
                            // Clear vertical scroll intent — let parent scroll smoothly
                            break
                        }
                    }
                } else {
                    // Consume every event while dragging horizontally so parent verticalScroll stays locked
                    change.consume()
                    onDrag(change, delta)
                }
            }
        }

        if (endedNormally != null) {
            onDragEnd(endedNormally)
        } else {
            onDragCancel()
        }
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
 * - At rest (`pressProgress <= 0.005f`), renders a crisp zero-overhead white capsule (zero GPU
 *   shader passes and completely safe inside scrolled screens with parent `LayerBackdrop`s).
 * - While pressed or dragged, captures ONLY its sibling track pill into `trackBackdrop` (never
 *   sampling ancestor `Scaffold` backdrops, preventing cyclic `RenderNode` crashes) and melts the
 *   thumb into a crystal-clear chromatic refracting glass droplet.
 */
@Composable
fun KyantLiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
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
    val checkedTrackColor = if (isDark) Color(0xFF686870) else Color(0xFF1C1C1E)
    val uncheckedTrackColor = if (isDark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.22f)
    val trackBackdropFallback = if (isDark) Color(0xFF141720) else Color(0xFFF4F5F8)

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
            pressedScale = 1.44f,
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
            },
            lockVerticalScrollOnHorizontalDrag = true,
            onDragCancelled = {
                didDrag = false
                val currentTarget = if (latestChecked) 1f else 0f
                fraction = currentTarget
                updateValue(currentTarget)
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

    val isInteractiveGlass = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        dampedDragAnimation.pressProgress > 0.005f
    val trackBackdrop = rememberLayerBackdrop()
    val scaledTrackBackdrop = rememberBackdrop(trackBackdrop) { drawBackdrop ->
        val progress = dampedDragAnimation.pressProgress
        val sX = lerp(2f / 3f, 0.78f, progress)
        val sY = lerp(0.25f, 0.78f, progress)
        scale(sX, sY) {
            drawBackdrop()
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .semantics { role = Role.Switch }
            .then(if (enabled) dampedDragAnimation.modifier else Modifier),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop, enabled = isInteractiveGlass)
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
                .size(36.dp, 24.dp)
        ) {
            if (isInteractiveGlass) {
                val thumbShapeBlock = remember { { CircleShape } }
                val thumbEffectsBlock = remember(dampedDragAnimation) {
                    { scope: com.kyant.backdrop.BackdropEffectScope ->
                        with(scope) {
                            val progress = dampedDragAnimation.pressProgress
                            blur(8f.dp.toPx() * (1f - progress))
                            lens(
                                refractionHeight = 5f.dp.toPx() * progress,
                                refractionAmount = 10f.dp.toPx() * progress,
                                chromaticAberration = true
                            )
                        }
                    }
                }
                val thumbHighlightBlock = remember(dampedDragAnimation) {
                    {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = progress
                        )
                    }
                }
                val thumbShadowBlock = remember(isDark) {
                    {
                        Shadow(
                            radius = 4f.dp,
                            color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.12f)
                        )
                    }
                }
                val thumbInnerShadowBlock = remember(dampedDragAnimation) {
                    {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 4f.dp * progress,
                            alpha = progress
                        )
                    }
                }
                val thumbLayerBlock = remember(dampedDragAnimation) {
                    { scope: androidx.compose.ui.graphics.GraphicsLayerScope ->
                        with(scope) {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            val vel = dampedDragAnimation.velocity / 50f
                            scaleX /= 1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f)
                        }
                    }
                }
                val thumbOnDrawBackdrop = remember(trackBackdropFallback) {
                    { scope: androidx.compose.ui.graphics.drawscope.DrawScope, drawBackdrop: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit ->
                        with(scope) {
                            drawRect(trackBackdropFallback)
                            drawBackdrop()
                        }
                    }
                }
                val thumbOnDrawSurface = remember(dampedDragAnimation) {
                    { scope: androidx.compose.ui.graphics.drawscope.DrawScope ->
                        val progress = dampedDragAnimation.pressProgress
                        scope.drawRect(Color.White.copy(alpha = 1f - progress))
                    }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBackdrop(
                            backdrop = scaledTrackBackdrop,
                            shape = thumbShapeBlock,
                            effects = thumbEffectsBlock,
                            highlight = thumbHighlightBlock,
                            shadow = thumbShadowBlock,
                            innerShadow = thumbInnerShadowBlock,
                            layerBlock = thumbLayerBlock,
                            onDrawBackdrop = thumbOnDrawBackdrop,
                            onDrawSurface = thumbOnDrawSurface,
                            backdropScale = 0.5f
                        )
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .shadow(
                            elevation = 3.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.16f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.16f)
                        )
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    }
}
