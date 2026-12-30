package com.amil.treblewave.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private val OvershootDecelEasing = CubicBezierEasing(0.18f, 0.88f, 0.30f, 1.0f)
private const val RUBBER_BAND_COEFFICIENT = 0.55f

/**
 * State holder for iOS-style elastic rubber-band vertical overscroll using rigid-body vertical
 * translation (zero pixel stretching). Exposes [offsetPx] for GPU-phase reads inside
 * `graphicsLayer` so scrolling, pulling, and rebounding trigger zero recompositions.
 */
@Stable
class IosOverscrollState internal constructor(
    internal val scope: CoroutineScope,
    internal val maxOffsetPx: Float
) {
    private val animOffset = Animatable(0f)
    private var reboundJob: Job? = null
    internal var rawPullPx: Float = 0f

    /** Current rigid-body vertical overscroll displacement in pixels (>0 = pulled down at top, <0 = pulled up at bottom). */
    val offsetPx: Float
        get() = animOffset.value

    internal fun rubberBand(rawPx: Float): Float {
        if (rawPx == 0f || maxOffsetPx <= 0f) return 0f
        val sign = if (rawPx >= 0f) 1f else -1f
        val absPull = abs(rawPx)
        return sign * (RUBBER_BAND_COEFFICIENT * absPull * maxOffsetPx) /
            (maxOffsetPx + RUBBER_BAND_COEFFICIENT * absPull)
    }

    internal fun inverseRubberBand(visualPx: Float): Float {
        if (visualPx == 0f || maxOffsetPx <= 0f) return 0f
        val sign = if (visualPx >= 0f) 1f else -1f
        val clamped = abs(visualPx).coerceAtMost(maxOffsetPx * 0.96f)
        return sign * (clamped * maxOffsetPx) /
            (RUBBER_BAND_COEFFICIENT * (maxOffsetPx - clamped))
    }

    internal fun cancelReboundAndSyncRawPull() {
        if (reboundJob?.isActive == true) {
            reboundJob?.cancel()
            reboundJob = null
            rawPullPx = inverseRubberBand(animOffset.value)
        }
    }

    internal fun snapToRawPull(newRawPullPx: Float) {
        rawPullPx = newRawPullPx
        val visual = rubberBand(newRawPullPx)
        scope.launch {
            animOffset.snapTo(visual)
        }
    }

    internal fun reboundSpring() {
        reboundJob?.cancel()
        rawPullPx = 0f
        if (abs(animOffset.value) < 0.25f) {
            scope.launch { animOffset.snapTo(0f) }
            return
        }
        reboundJob = scope.launch {
            animOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 240f,
                    visibilityThreshold = 0.25f
                )
            )
            animOffset.snapTo(0f)
        }
    }

    internal fun flingOvershootAndRebound(leftoverVelocityY: Float) {
        reboundJob?.cancel()
        rawPullPx = 0f
        val impulseRaw = leftoverVelocityY * 0.042f
        val peakPx = rubberBand(impulseRaw).coerceIn(-maxOffsetPx * 0.65f, maxOffsetPx * 0.65f)
        if (abs(peakPx) < 2f) {
            reboundSpring()
            return
        }
        val overshootDurationMs = (95 + (abs(peakPx) / maxOffsetPx * 65f).toInt()).coerceIn(95, 160)
        reboundJob = scope.launch {
            animOffset.animateTo(
                targetValue = peakPx,
                animationSpec = tween(
                    durationMillis = overshootDurationMs,
                    easing = OvershootDecelEasing
                )
            )
            animOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 240f,
                    visibilityThreshold = 0.25f
                )
            )
            animOffset.snapTo(0f)
        }
    }
}

@Composable
fun rememberIosOverscrollState(
    maxOverscrollDp: Float = 148f
): IosOverscrollState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxOffsetPx = with(density) { maxOverscrollDp.dp.toPx() }.coerceAtLeast(1f)
    return remember(scope, maxOffsetPx) {
        IosOverscrollState(scope = scope, maxOffsetPx = maxOffsetPx)
    }
}

/**
 * Applies iOS-style elastic rubber-band vertical overscroll using rigid-body vertical translation
 * (`graphicsLayer { translationY }`) with progressive edge resistance, leftover fling momentum
 * overshoot, and damped spring rebound.
 *
 * - Set [passThroughTopPull] = `true` on screens wrapped in Material 3 `PullToRefreshBox` so
 *   downward top pulls both rubber-band the list smoothly AND drive the refresh indicator cleanly.
 * - Set [translateTop] = `false` on detail screens with full-bleed top hero backdrops that extend
 *   from `y = 0` via [iosHeroOverscrollExtend] + [iosHeroContentOverscrollShift].
 */
fun Modifier.iosElasticOverscroll(
    state: IosOverscrollState? = null,
    enabled: Boolean = true,
    enableTop: Boolean = true,
    enableBottom: Boolean = true,
    passThroughTopPull: Boolean = false,
    translateTop: Boolean = true,
    translateBottom: Boolean = true
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    if (!enabled || reducedMotion) return@composed this

    val effectiveState = state ?: rememberIosOverscrollState()

    val connection = remember(effectiveState, enableTop, enableBottom, passThroughTopPull) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy == 0f) return Offset.Zero

                effectiveState.cancelReboundAndSyncRawPull()
                val curRaw = effectiveState.rawPullPx
                if (curRaw == 0f) return Offset.Zero

                // User reversed direction while overscrolled: unwind the rubber band cleanly
                // before letting the underlying list resume normal scrolling.
                if (curRaw > 0f && dy < 0f) {
                    val nextRaw = (curRaw + dy).coerceAtLeast(0f)
                    val consumedY = nextRaw - curRaw // negative value equal to how much we unwound
                    effectiveState.snapToRawPull(nextRaw)
                    return if (passThroughTopPull) Offset.Zero else Offset(0f, consumedY)
                }
                if (curRaw < 0f && dy > 0f) {
                    val nextRaw = (curRaw + dy).coerceAtMost(0f)
                    val consumedY = nextRaw - curRaw // positive value
                    effectiveState.snapToRawPull(nextRaw)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy == 0f) return Offset.Zero

                if (dy > 0f && !enableTop) return Offset.Zero
                if (dy < 0f && !enableBottom) return Offset.Zero

                effectiveState.cancelReboundAndSyncRawPull()
                effectiveState.snapToRawPull(effectiveState.rawPullPx + dy)
                // When wrapped inside PullToRefreshBox, let top downward pull pass through to
                // the refresh state while still translating the content elastically.
                return if (dy > 0f && passThroughTopPull) Offset.Zero else Offset(0f, dy)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val curOffset = effectiveState.offsetPx
                if (abs(curOffset) > 0.5f) {
                    val wasTopPull = curOffset > 0f
                    effectiveState.reboundSpring()
                    // Allow PullToRefreshBox to receive top fling release so refresh triggers cleanly
                    return if (wasTopPull && passThroughTopPull) Velocity.Zero else available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val vy = available.y
                val allowOvershoot = (vy > 80f && enableTop) || (vy < -80f && enableBottom)
                if (allowOvershoot) {
                    effectiveState.flingOvershootAndRebound(vy)
                    return available
                }
                if (abs(effectiveState.offsetPx) > 0.5f) {
                    effectiveState.reboundSpring()
                }
                return Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(connection)
        .graphicsLayer {
            val offset = effectiveState.offsetPx
            translationY = when {
                offset > 0f && !translateTop -> 0f
                offset < 0f && !translateBottom -> 0f
                else -> offset
            }
        }
}

/**
 * Anchors a full-bleed detail screen hero backdrop/cover smoothly to the physical top edge (`y = 0`)
 * during downward rubber-band pulls, extending uniformly (`scaleX == scaleY`, zero warping and
 * zero detachment) in exact 1:1 lockstep with [iosHeroContentOverscrollShift].
 */
fun Modifier.iosHeroOverscrollExtend(state: IosOverscrollState): Modifier =
    this.graphicsLayer {
        val pull = state.offsetPx.coerceAtLeast(0f)
        if (pull > 0.01f && size.height > 1f) {
            val scale = (size.height + pull) / size.height
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
    }

/**
 * Rigidly translates detail screen content below a full-bleed hero artwork downward during top
 * rubber-band pulls so it moves in exact lockstep with the extending bottom edge of the hero.
 */
fun Modifier.iosHeroContentOverscrollShift(state: IosOverscrollState): Modifier =
    this.graphicsLayer {
        val pull = state.offsetPx.coerceAtLeast(0f)
        if (pull > 0.01f) {
            translationY = pull
        }
    }
