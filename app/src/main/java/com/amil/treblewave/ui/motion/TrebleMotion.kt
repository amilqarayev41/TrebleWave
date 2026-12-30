package com.amil.treblewave.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reflects the system animator duration scale (true when animations are turned off in
 * Android Developer Options or Accessibility > Remove animations).
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * Live playback active state so row-level micro-indicators (such as [AnimatedEqualizerBars])
 * automatically animate while audio is playing and settle calmly when paused.
 */
val LocalIsPlaying = compositionLocalOf { false }

/**
 * Root [SharedTransitionScope] provided by `YtmNavHost` so Mini-Player <-> Now Playing and
 * card <-> detail header transitions share artwork/container bounds without prop drilling.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * Reads Android's global animator duration scale to detect system reduced-motion preference.
 */
fun isSystemReducedMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

/**
 * Centralized Material Design 3 Expressive motion tokens for TrebleWave.
 *
 * - Official M3 Emphasized easing curves & duration tokens (`Short4`, `Medium1`, `Medium2`, `Long1`).
 * - M3 Expressive spatial springs drive movement, resizing, pill gliding, and shared-element bounds.
 * - M3 effect springs drive color/alpha fades with [Spring.DampingRatioNoBouncy] (zero overshoot).
 */
object TrebleMotion {

    // Official Material Design 3 Emphasized Easing Curves
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    // Official Material Design 3 Duration Tokens
    const val DURATION_SHORT_3 = 150
    const val DURATION_SHORT_4 = 200
    const val DURATION_MEDIUM_1 = 250
    const val DURATION_MEDIUM_2 = 300
    const val DURATION_LONG_1 = 450

    const val TAB_FADE_MS = DURATION_SHORT_4
    const val DETAIL_FADE_MS = DURATION_MEDIUM_1
    const val IMAGE_CROSSFADE_MS = DURATION_SHORT_4

    fun <T> spatialFast(reducedMotion: Boolean = false) =
        if (reducedMotion) snap<T>() else spring<T>(
            dampingRatio = 0.88f,
            stiffness = 800f
        )

    fun <T> spatialDefault(reducedMotion: Boolean = false) =
        if (reducedMotion) snap<T>() else spring<T>(
            dampingRatio = 0.85f,
            stiffness = 460f
        )

    fun <T> spatialExpressive(reducedMotion: Boolean = false) =
        if (reducedMotion) snap<T>() else spring<T>(
            dampingRatio = 0.62f,
            stiffness = 600f
        )

    fun <T> effectFast(reducedMotion: Boolean = false) =
        if (reducedMotion) snap<T>() else spring<T>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 950f
        )

    fun <T> effectDefault(reducedMotion: Boolean = false) =
        if (reducedMotion) snap<T>() else spring<T>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 420f
        )

    @OptIn(ExperimentalSharedTransitionApi::class)
    fun sharedBoundsTransform(reducedMotion: Boolean = false): BoundsTransform =
        BoundsTransform { _, _ -> spatialDefault(reducedMotion) }
}

/**
 * GPU-only spring press feedback scaling a component smoothly to [pressedScale] on touch down
 * without triggering relayout passes. Respects [LocalReducedMotion].
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = TrebleMotion.spatialFast(reducedMotion),
        label = "treble_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Convenience modifier combining [pressScale] and [clickable] using a shared [MutableInteractionSource].
 */
fun Modifier.pressableClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .pressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            enabled = enabled
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * Safely attaches a Compose [SharedTransitionScope.sharedElement] modifier for artwork morphing
 * when both [LocalSharedTransitionScope] and [animatedVisibilityScope] are available.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedArtworkElement(
    key: String?,
    animatedVisibilityScope: AnimatedVisibilityScope?
): Modifier = composed {
    val sharedScope = LocalSharedTransitionScope.current
    val reducedMotion = LocalReducedMotion.current
    if (sharedScope == null || animatedVisibilityScope == null || key.isNullOrBlank() || reducedMotion) {
        this
    } else {
        with(sharedScope) {
            this@composed.sharedElement(
                state = rememberSharedContentState(key = key),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = TrebleMotion.sharedBoundsTransform(reducedMotion)
            )
        }
    }
}

/**
 * Safely attaches a Compose [SharedTransitionScope.sharedBounds] modifier for container morphing
 * (such as Mini-Player <-> Now Playing surface expansion).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedContainerBounds(
    key: String?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    clipShape: Shape? = null
): Modifier = composed {
    val sharedScope = LocalSharedTransitionScope.current
    val reducedMotion = LocalReducedMotion.current
    if (sharedScope == null || animatedVisibilityScope == null || key.isNullOrBlank() || reducedMotion) {
        this
    } else {
        with(sharedScope) {
            val base = this@composed.sharedBounds(
                sharedContentState = rememberSharedContentState(key = key),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = TrebleMotion.sharedBoundsTransform(reducedMotion),
                clipInOverlayDuringTransition = if (clipShape != null) {
                    OverlayClip(clipShape)
                } else {
                    OverlayClip(RoundedCornerShape(0.dp))
                }
            )
            base
        }
    }
}

/**
 * Material Design 3 tonal shimmer surface for loading artwork & skeleton cards.
 * Adapts seamlessly across Light Mode, Dark Mode, OLED, and Material You palettes.
 */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    highlightColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(baseColor)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "treble_shimmer")
    val progress by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "treble_shimmer_offset"
    )

    val brush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(progress * 320f, 0f),
        end = Offset(progress * 320f + 220f, 180f)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

/**
 * Animated 3-bar active-track equalizer indicator driven purely via GPU [graphicsLayer] scaleY.
 * Animates smoothly while [isPlaying] is true and rests cleanly at low bars when paused.
 */
@Composable
fun AnimatedEqualizerBars(
    modifier: Modifier = Modifier,
    isPlaying: Boolean = LocalIsPlaying.current,
    color: Color = MaterialTheme.colorScheme.primary,
    barWidth: Dp = 2.5.dp,
    maxHeight: Dp = 13.dp
) {
    val reducedMotion = LocalReducedMotion.current
    val active = isPlaying && !reducedMotion

    val bar1Provider: () -> Float
    val bar2Provider: () -> Float
    val bar3Provider: () -> Float

    if (active) {
        val transition = rememberInfiniteTransition(label = "treble_eq_bars")
        val anim1 = transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_bar_1"
        )
        val anim2 = transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 540, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_bar_2"
        )
        val anim3 = transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eq_bar_3"
        )
        bar1Provider = { anim1.value }
        bar2Provider = { anim2.value }
        bar3Provider = { anim3.value }
    } else {
        val calm1 = animateFloatAsState(
            targetValue = if (isPlaying) 0.55f else 0.32f,
            animationSpec = TrebleMotion.effectFast(reducedMotion),
            label = "eq_rest_1"
        )
        val calm2 = animateFloatAsState(
            targetValue = if (isPlaying) 0.90f else 0.55f,
            animationSpec = TrebleMotion.effectFast(reducedMotion),
            label = "eq_rest_2"
        )
        val calm3 = animateFloatAsState(
            targetValue = if (isPlaying) 0.45f else 0.36f,
            animationSpec = TrebleMotion.effectFast(reducedMotion),
            label = "eq_rest_3"
        )
        bar1Provider = { calm1.value }
        bar2Provider = { calm2.value }
        bar3Provider = { calm3.value }
    }

    // Isolate continuous bar animation in its own hardware layer so idle playback
    // never bubbles draw invalidation into a parent screen-level backdrop GraphicsLayer.
    Row(
        modifier = modifier
            .height(maxHeight)
            .graphicsLayer {},
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        EqualizerBar(scaleYProvider = bar1Provider, width = barWidth, color = color)
        EqualizerBar(scaleYProvider = bar2Provider, width = barWidth, color = color)
        EqualizerBar(scaleYProvider = bar3Provider, width = barWidth, color = color)
    }
}

@Composable
private fun EqualizerBar(
    scaleYProvider: () -> Float,
    width: Dp,
    color: Color
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .graphicsLayer {
                this.scaleY = scaleYProvider().coerceIn(0.18f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clip(RoundedCornerShape(50))
            .background(color)
    )
}
