package com.amil.treblewave.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Plain non-State bounds holder read only in draw/callbacks to prevent onGloballyPositioned recomposition loops. */
class BoundsHolder(var value: Rect? = null)

/** Plain non-State offset holder read only in draw/placement to prevent onGloballyPositioned recomposition loops. */
class OffsetHolder(var value: Offset = Offset.Zero)

/**
 * Global toggle for TrebleWave's Liquid Glass UI/UX styling across floating chrome,
 * navigation bars, mini-player pill, chips, cards, menus, dialogs, and player controls.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

/**
 * Global toggle for the scroll-behind progressive vertical blur Top App Bar.
 */
val LocalProgressiveBlurTopBarEnabled = compositionLocalOf { false }

/**
 * Tracks whether the full-screen Now Playing player sheet is currently expanded so underlying
 * screens disable their own BackHandlers and Back gestures ALWAYS close Now Playing first.
 */
val LocalIsNowPlayingExpanded = compositionLocalOf { false }

/**
 * Reports whether a full-screen hardware WebView (such as Google Sign-In) is currently active,
 * so the root Scaffold pauses offscreen `GraphicsLayer` backdrop capture and hides floating
 * glass chrome to prevent Android Chromium WebView compositing flicker.
 */
val LocalFullScreenWebViewActiveSetter = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

/**
 * Controller that coordinates root-screen backdrop blur behind modal overlays
 * (`OpaqueModalDialog`, `LiquidGlassDropdownMenuCard`) whenever Liquid Glass is enabled.
 */
@Stable
class ModalBlurController {
    var activeModalCount: Int by mutableIntStateOf(0)
        private set

    val hasDiscreteModal: Boolean
        get() = activeModalCount > 0

    fun acquire() {
        activeModalCount++
    }

    fun release() {
        if (activeModalCount > 0) activeModalCount--
    }
}

val LocalModalBackdropBlurController = compositionLocalOf<ModalBlurController?> { null }

/**
 * Holds a Kyant0 [LayerBackdrop] capturing live GPU scene content so floating Liquid Glass
 * controls can refract, disperse, and illuminate the real pixels directly behind them at 60/120Hz.
 */
@Stable
class LiquidGlassBackdropState(
    val backdrop: LayerBackdrop
) {
    val layer: GraphicsLayer get() = backdrop.graphicsLayer
    val originInWindow: Offset get() = backdrop.originInWindow
    val hasRecordedContent: Boolean get() = backdrop.hasRecordedContent
    val isReady: Boolean get() = backdrop.isReady
    val isRecording: Boolean get() = backdrop.isRecording
    val version: Long get() = backdrop.version

    /** Forces the next draw pass to capture a fresh GPU snapshot (e.g. when a new menu opens). */
    fun invalidate() {
        backdrop.invalidateSnapshot()
    }
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Dedicated live GPU backdrop captured from the expanded Now Playing gradient/blurred canvas
 * so Now Playing & Lyrics controls refract live album artwork and scrolling lyrics cleanly.
 */
val LocalNowPlayingLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Dedicated live GPU backdrop capturing the Now Playing full-screen/4:3 cover artwork & animated
 * looping video layer on top of [LocalNowPlayingLiquidGlassBackdrop], so glass buttons like ♡ and ⋮
 * refract actual artwork flames, textures, and live video motion right behind them.
 */
val LocalNowPlayingArtworkBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Safe non-recursive backdrop provided inside floating overlays (dialogs & bottom sheets) so
 * glass buttons inside overlays refract the frozen screen behind the overlay automatically.
 */
val LocalLiquidGlassOverlayBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Optical clarity tiers calibrated to Apple Music iOS 26 Liquid Glass:
 * - [CLEAR_FLOATING]: crystal-clear low diffusion (`~1.5dp`) + ultra-light tint + strong convex rim
 *   refraction + subtle adaptive bright-area protection so flames/artwork show crisply through buttons.
 * - [PRIMARY_LUMINOUS]: luminous prominent glass for primary CTA pills (Play, Stories, confirm actions)
 *   with a brighter translucent lens and crisp specular rim while remaining see-through.
 * - [ELEVATED_READABLE]: higher optical diffusion (`~9.5dp`) + balanced readability tint for dense text
 *   overlays such as dropdown menus, bottom sheets, search suggestions, and modal dialogs.
 */
enum class LiquidGlassTier {
    CLEAR_FLOATING,
    PRIMARY_LUMINOUS,
    ELEVATED_READABLE
}

/**
 * Lightweight throttled refresh ticker (~30fps by default) for refracting live animated cover videos
 * (`TextureView`) inside Liquid Glass buttons. Stays completely idle (0 ticks / 0 GPU captures) when
 * [isVideoActivelyPlaying] is false (paused or static artwork).
 */
@Composable
fun rememberVideoBackdropRefreshTick(
    isVideoActivelyPlaying: Boolean,
    fps: Int = 30
): Long {
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isVideoActivelyPlaying, fps) {
        if (!isVideoActivelyPlaying) return@LaunchedEffect
        val frameDelayMs = (1000L / fps.coerceIn(10, 60)).coerceAtLeast(16L)
        while (true) {
            delay(frameDelayMs)
            tick++
        }
    }
    return tick
}

/**
 * Tracks pointer press state for subtle elastic spring feedback on Liquid Glass controls.
 */
@Stable
class LiquidGlassTouchState {
    var isPressed: Boolean by mutableStateOf(false)
}

@Composable
fun rememberLiquidGlassTouchState(): LiquidGlassTouchState = remember { LiquidGlassTouchState() }

/**
 * Disabled touch press observer (kept as a zero-overhead no-op so Liquid Glass buttons & pills
 * never shrink/bounce when tapped).
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.liquidGlassTouchObserver(
    touchState: LiquidGlassTouchState,
    enabled: Boolean = true
): Modifier = this

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layerBackdrop = rememberLayerBackdrop()
    return remember(layerBackdrop) { LiquidGlassBackdropState(layerBackdrop) }
}

/**
 * Records the decorated content into Kyant0's [LayerBackdrop] when [enabled] is true so floating
 * Liquid Glass components above it can optically refract the live scene via [drawBackdrop].
 */
fun Modifier.captureLiquidGlassBackdrop(
    state: LiquidGlassBackdropState,
    enabled: Boolean,
    snapshotKey: Any? = null,
    freeze: Boolean = false,
    @Suppress("UNUSED_PARAMETER") drawLiveContent: Boolean = false,
    refreshTick: Long = 0L
): Modifier {
    return this.layerBackdrop(
        backdrop = state.backdrop,
        enabled = enabled,
        snapshotKey = snapshotKey,
        freeze = freeze,
        refreshTick = refreshTick
    )
}

/**
 * Optical Liquid Glass styling tokens & helpers across the entire app (bars, menus, dropdowns,
 * search bars, top-corner floating buttons, chips, cards, and dialogs).
 */
object LiquidGlassStyle {

    fun floatingBarFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF0E1118), 0.52f).copy(alpha = 0.54f)
        } else {
            Color(0xFFF1F2F6).copy(alpha = 0.92f)
        }
    }

    fun floatingOpticalTint(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF0F131C), 0.66f)
        } else {
            Color(0xFFF7F8FB)
        }
    }

    fun floatingCornerButtonFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            Color.White.copy(alpha = 0.12f)
        } else {
            Color(0xFFF0F1F5).copy(alpha = 0.94f)
        }
    }

    fun primaryButtonFill(isDark: Boolean): Color {
        return if (isDark) {
            Color.White.copy(alpha = 0.24f)
        } else {
            Color(0xFF141822).copy(alpha = 0.78f)
        }
    }

    fun primaryOpticalTint(isDark: Boolean): Color {
        return if (isDark) Color.White else Color(0xFF141822)
    }

    fun menuFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF121620), 0.56f).copy(alpha = 0.88f)
        } else {
            Color.White.copy(alpha = 0.92f)
        }
    }

    fun sheetFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF121620), 0.56f).copy(alpha = 0.90f)
        } else {
            Color.White.copy(alpha = 0.94f)
        }
    }

    fun cardFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF151923), 0.40f).copy(alpha = 0.62f)
        } else {
            Color(0xFFF4F5F8).copy(alpha = 0.96f)
        }
    }

    fun dialogFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF121620), 0.54f).copy(alpha = 0.90f)
        } else {
            Color(0xFFFBFBFD).copy(alpha = 0.97f)
        }
    }

    fun chipFill(cs: ColorScheme, isDark: Boolean, selected: Boolean): Color {
        return when {
            selected && isDark -> lerp(cs.secondaryContainer, Color.White, 0.22f).copy(alpha = 0.62f)
            selected -> Color(0xFFDFDFE6).copy(alpha = 0.96f)
            isDark -> Color(0xFF181C26).copy(alpha = 0.56f)
            else -> Color(0xFFF2F3F7).copy(alpha = 0.94f)
        }
    }

    fun activeNavLensBrush(cs: ColorScheme, isDark: Boolean): Brush {
        return if (isDark) {
            val base = lerp(Color(0xFF181D28), cs.secondaryContainer, 0.38f)
            Brush.verticalGradient(
                0.0f to lerp(base, Color.White, 0.24f).copy(alpha = 0.58f),
                0.50f to base.copy(alpha = 0.42f),
                1.0f to lerp(base, Color.White, 0.14f).copy(alpha = 0.50f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.96f),
                0.50f to Color(0xFFF2F3F7).copy(alpha = 0.88f),
                1.0f to Color.White.copy(alpha = 0.92f)
            )
        }
    }

    fun playerGlassControlFill(isDarkBackdrop: Boolean, selected: Boolean = false): Color {
        return when {
            isDarkBackdrop && selected -> Color.White.copy(alpha = 0.26f)
            isDarkBackdrop -> Color.White.copy(alpha = 0.14f)
            selected -> Color.Black.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.72f)
        }
    }

    fun playerOpticalTint(isDarkBackdrop: Boolean, selected: Boolean = false): Color {
        return when {
            isDarkBackdrop && selected -> Color(0xFF282E3A)
            isDarkBackdrop -> Color(0xFF141822)
            selected -> Color(0xFFE4E8F0)
            else -> Color.White
        }
    }

    fun rimBrush(isDark: Boolean, strength: Float = 1f): Brush {
        val s = strength.coerceIn(0f, 1.5f)
        return if (isDark) {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (0.48f * s).coerceAtMost(0.84f)),
                    0.30f to Color.White.copy(alpha = (0.16f * s).coerceAtMost(0.38f)),
                    0.68f to Color.White.copy(alpha = (0.10f * s).coerceAtMost(0.28f)),
                    1.0f to Color.White.copy(alpha = (0.34f * s).coerceAtMost(0.62f))
                )
            )
        } else {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF8B92A0).copy(alpha = (0.34f * s).coerceAtMost(0.56f)),
                    0.34f to Color(0xFF7B8291).copy(alpha = (0.20f * s).coerceAtMost(0.40f)),
                    0.72f to Color(0xFF6B7280).copy(alpha = (0.24f * s).coerceAtMost(0.44f)),
                    1.0f to Color(0xFF8B92A0).copy(alpha = (0.38f * s).coerceAtMost(0.58f))
                )
            )
        }
    }

    fun rimBorder(isDark: Boolean, width: Dp = 0.9.dp, strength: Float = 1f): BorderStroke {
        return BorderStroke(width = width, brush = rimBrush(isDark = isDark, strength = strength))
    }

    fun sheenBrush(isDark: Boolean, strength: Float = 1f): Brush {
        val s = strength.coerceIn(0f, 1.4f)
        return if (isDark) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.18f * s).coerceAtMost(0.34f)),
                0.24f to Color.White.copy(alpha = (0.04f * s).coerceAtMost(0.11f)),
                0.78f to Color.Transparent,
                1.0f to Color.White.copy(alpha = (0.09f * s).coerceAtMost(0.18f))
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.52f * s).coerceAtMost(0.72f)),
                0.34f to Color.White.copy(alpha = (0.14f * s).coerceAtMost(0.24f)),
                0.76f to Color.Transparent,
                1.0f to Color(0xFF8E95A3).copy(alpha = (0.08f * s).coerceAtMost(0.14f))
            )
        }
    }
}

/**
 * Draws a real-time Kyant0 `Backdrop` optical Liquid Glass surface sampling [backdrop] (and
 * optional [underlayBackdrop]) with 7-band chromatic dispersion lens refraction, vibrancy,
 * directional specular highlight, and subtle inner shadow.
 */
fun Modifier.liquidGlassBackdropSurface(
    backdrop: LiquidGlassBackdropState?,
    isDark: Boolean,
    tintColor: Color,
    cornerRadius: Dp,
    enabled: Boolean = true,
    strength: Float = 1f,
    blurRadius: Dp = if (isDark) 4.dp else 8.dp,
    bezelWidth: Dp = 18.dp,
    refractionAmount: Dp = 24.dp,
    dispersionAmount: Dp = 2.6.dp,
    tintAlpha: Float = if (isDark) 0.24f else 0.56f,
    adaptiveDarken: Float = if (isDark) 0.36f else 0.42f,
    vibrancy: Float = if (isDark) 1.24f else 1.10f,
    @Suppress("UNUSED_PARAMETER") explicitOriginInWindow: Offset? = null,
    underlayBackdrop: LiquidGlassBackdropState? = null
): Modifier = composed {
    val readyPrimary = backdrop?.takeIf { it.isReady }
    val readyUnderlay = underlayBackdrop?.takeIf { it.isReady }
    val clampedStrength = strength.coerceIn(0f, 1f)
    if (!enabled || (backdrop == null && underlayBackdrop == null) || clampedStrength <= 0.01f) {
        return@composed this
    }

    val fallbackBg = MaterialTheme.colorScheme.background
    val surfaceShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    if (readyPrimary == null && readyUnderlay == null) {
        return@composed this.background(
            color = tintColor.copy(alpha = (tintAlpha * clampedStrength).coerceIn(0f, 0.85f)),
            shape = surfaceShape
        )
    }
    val resolvedBackdrop: Backdrop = when {
        readyPrimary != null && readyUnderlay != null ->
            rememberCombinedBackdrop(readyUnderlay.backdrop, readyPrimary.backdrop)
        readyPrimary != null -> readyPrimary.backdrop
        readyUnderlay != null -> readyUnderlay.backdrop
        else -> emptyBackdrop()
    }
    val useDispersion = dispersionAmount > 0.1.dp

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val shapeBlock = remember(surfaceShape) { { surfaceShape } }
        val effectsBlock: BackdropEffectScope.() -> Unit = remember(
            isDark, clampedStrength, blurRadius, bezelWidth, refractionAmount, useDispersion, adaptiveDarken, vibrancy
        ) {
            {
                if (vibrancy > 1.01f) {
                    vibrancy()
                }
                if (!isDark && adaptiveDarken > 0.01f) {
                    colorControls(brightness = (0.14f * adaptiveDarken * clampedStrength).coerceAtMost(0.18f))
                }
                val blurPx = blurRadius.toPx() * clampedStrength
                if (blurPx > 0.5f) {
                    blur(blurPx)
                }
                val refractH = bezelWidth.toPx() * clampedStrength
                val refractAmt = refractionAmount.toPx() * clampedStrength
                if (refractH > 0.5f && refractAmt > 0.5f) {
                    lens(
                        refractionHeight = refractH,
                        refractionAmount = refractAmt,
                        depthEffect = true,
                        chromaticAberration = useDispersion
                    )
                }
            }
        }
        val highlightBlock: () -> Highlight = remember(isDark, clampedStrength) {
            val h = if (isDark) {
                Highlight.Default.copy(alpha = (0.76f * clampedStrength).coerceIn(0f, 1f))
            } else {
                Highlight.Ambient.copy(alpha = (0.68f * clampedStrength).coerceIn(0f, 1f))
            }
            val block: () -> Highlight = { h }
            block
        }
        val innerShadowBlock: () -> InnerShadow = remember(isDark, clampedStrength) {
            val s = InnerShadow(
                radius = 8.dp * clampedStrength,
                color = Color.Black.copy(alpha = if (isDark) 0.14f else 0.06f),
                alpha = clampedStrength
            )
            val block: () -> InnerShadow = { s }
            block
        }
        val onDrawBackdropBlock: DrawScope.(DrawScope.() -> Unit) -> Unit = remember(fallbackBg) {
            val block: DrawScope.(DrawScope.() -> Unit) -> Unit = { drawBackdrop ->
                drawRect(fallbackBg)
                drawBackdrop()
            }
            block
        }
        val onDrawSurfaceBlock: DrawScope.() -> Unit = remember(tintColor, tintAlpha, clampedStrength) {
            val effectiveAlpha = (tintAlpha * clampedStrength).coerceIn(0f, 0.90f)
            val surfaceColor = tintColor.copy(alpha = effectiveAlpha)
            val block: DrawScope.() -> Unit = {
                if (effectiveAlpha > 0.005f) {
                    drawRect(surfaceColor)
                }
            }
            block
        }
        this.drawBackdrop(
            backdrop = resolvedBackdrop,
            shape = shapeBlock,
            effects = effectsBlock,
            highlight = highlightBlock,
            shadow = null,
            innerShadow = innerShadowBlock,
            onDrawBackdrop = onDrawBackdropBlock,
            onDrawSurface = onDrawSurfaceBlock,
            backdropScale = 0.33f
        )
    } else {
        this.background(
            color = tintColor.copy(alpha = (tintAlpha * 1.2f * clampedStrength).coerceIn(0f, 0.85f)),
            shape = surfaceShape
        )
    }
}

/**
 * Adds a lightweight GPU specular glass sheen overlay over a clipped surface.
 */
fun Modifier.liquidGlassSheen(
    isDark: Boolean,
    strength: Float = 1f
): Modifier = this.drawWithContent {
    drawContent()
    if (strength > 0.01f) {
        drawRect(brush = LiquidGlassStyle.sheenBrush(isDark = isDark, strength = strength))
        val topHighlightAlpha = (if (isDark) 0.28f else 0.64f) * strength.coerceIn(0f, 1f)
        drawLine(
            brush = Brush.horizontalGradient(
                0.0f to Color.Transparent,
                0.16f to Color.White.copy(alpha = topHighlightAlpha),
                0.84f to Color.White.copy(alpha = topHighlightAlpha),
                1.0f to Color.Transparent
            ),
            start = Offset(0f, 0.75f),
            end = Offset(size.width, 0.75f),
            strokeWidth = 1.5f
        )
    }
}

/**
 * Kyant0 `Backdrop` Liquid Glass modifier for pill controls, buttons, search bars, menus, dialogs,
 * bottom sheets, and floating containers. Uses Kyant0's real `drawBackdrop` optical engine on
 * Android 12+ when [backdrop] or [underlayBackdrop] is supplied, with clean glass fallback otherwise.
 *
 * When animating scale/translation on floating overlays (dropdown menus, sheets, dialogs), pass
 * the transform through [layerBlock] so Kyant0's `InverseLayerScope` maps the entire underlying
 * screen accurately without right-side clipping or coordinate shifts.
 */
@Composable
fun Modifier.liquidGlassPill(
    shape: Shape,
    fillColor: Color,
    isDark: Boolean,
    borderWidth: Dp = 0.9.dp,
    strength: Float = 1f,
    backdrop: LiquidGlassBackdropState? = null,
    underlayBackdrop: LiquidGlassBackdropState? = null,
    tier: LiquidGlassTier = LiquidGlassTier.CLEAR_FLOATING,
    @Suppress("UNUSED_PARAMETER") cornerRadius: Dp = 24.dp,
    tintColor: Color = fillColor.copy(alpha = 1f),
    @Suppress("UNUSED_PARAMETER") explicitOriginInWindow: Offset? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null
): Modifier {
    val readyPrimary = backdrop?.takeIf { it.isReady }
    val readyUnderlay = underlayBackdrop?.takeIf { it.isReady }
    val useOptical = (readyPrimary != null || readyUnderlay != null) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return if (useOptical) {
        val fallbackBg = MaterialTheme.colorScheme.background
        val resolvedBackdrop: Backdrop = when {
            readyPrimary != null && readyUnderlay != null ->
                rememberCombinedBackdrop(readyUnderlay.backdrop, readyPrimary.backdrop)
            readyPrimary != null -> readyPrimary.backdrop
            readyUnderlay != null -> readyUnderlay.backdrop
            else -> emptyBackdrop()
        }
        val opticalStrength = strength.coerceIn(0f, 1f)

        val blurDp = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> if (isDark) 2.dp else 4.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> if (isDark) 2.5.dp else 3.dp
            LiquidGlassTier.ELEVATED_READABLE -> if (isDark) 10.dp else 16.dp
        }
        val refractHeightDp = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> 12.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> 14.dp
            LiquidGlassTier.ELEVATED_READABLE -> 20.dp
        }
        val refractAmountDp = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> 24.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> 24.dp
            LiquidGlassTier.ELEVATED_READABLE -> 36.dp
        }
        val surfaceTintAlpha = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> if (isDark) 0.16f else 0.56f
            LiquidGlassTier.PRIMARY_LUMINOUS -> if (isDark) 0.24f else 0.74f
            LiquidGlassTier.ELEVATED_READABLE -> if (isDark) 0.58f else 0.72f
        }
        val lightBrightnessBoost = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> 0.08f
            LiquidGlassTier.PRIMARY_LUMINOUS -> 0.0f
            LiquidGlassTier.ELEVATED_READABLE -> 0.18f
        }
        val rimStrength = when (tier) {
            LiquidGlassTier.PRIMARY_LUMINOUS -> strength * if (isDark) 1.32f else 1.15f
            else -> strength
        }

        val shapeBlock = remember(shape) { { shape } }
        val effectsBlock: BackdropEffectScope.() -> Unit = remember(
            isDark, tier, opticalStrength, blurDp, refractHeightDp, refractAmountDp, lightBrightnessBoost
        ) {
            {
                if (isDark || tier != LiquidGlassTier.ELEVATED_READABLE) {
                    vibrancy()
                }
                if (!isDark && lightBrightnessBoost > 0f) {
                    colorControls(brightness = lightBrightnessBoost * opticalStrength)
                }
                val blurPx = blurDp.toPx() * opticalStrength
                if (blurPx > 0.5f) {
                    blur(blurPx)
                }
                lens(
                    refractionHeight = refractHeightDp.toPx() * opticalStrength,
                    refractionAmount = refractAmountDp.toPx() * opticalStrength,
                    depthEffect = true,
                    chromaticAberration = true
                )
            }
        }
        val highlightBlock: () -> Highlight = remember(tier, isDark, opticalStrength) {
            val h = when {
                tier == LiquidGlassTier.ELEVATED_READABLE && !isDark ->
                    Highlight.Plain.copy(alpha = 0.65f * opticalStrength)
                isDark ->
                    Highlight.Default.copy(
                        alpha = (if (tier == LiquidGlassTier.PRIMARY_LUMINOUS) 0.90f else 0.76f) * opticalStrength
                    )
                else ->
                    Highlight.Ambient.copy(alpha = 0.72f * opticalStrength)
            }
            val block: () -> Highlight = { h }
            block
        }
        val shadowBlock: (() -> Shadow?)? = remember(tier, isDark) {
            when {
                tier == LiquidGlassTier.ELEVATED_READABLE -> {
                    val s = Shadow(
                        radius = if (isDark) 18.dp else 12.dp,
                        color = Color.Black.copy(alpha = if (isDark) 0.42f else 0.14f)
                    )
                    val block: () -> Shadow? = { s }
                    block
                }
                tier == LiquidGlassTier.CLEAR_FLOATING && !isDark -> {
                    val s = Shadow(
                        radius = 8.dp,
                        color = Color.Black.copy(alpha = 0.09f)
                    )
                    val block: () -> Shadow? = { s }
                    block
                }
                else -> null
            }
        }
        val innerShadowBlock: (() -> InnerShadow?)? = remember(tier, isDark, opticalStrength) {
            if (tier != LiquidGlassTier.ELEVATED_READABLE) {
                val s = InnerShadow(
                    radius = 6.dp * opticalStrength,
                    color = Color.Black.copy(alpha = if (isDark) 0.12f else 0.05f),
                    alpha = opticalStrength
                )
                val block: () -> InnerShadow? = { s }
                block
            } else {
                null
            }
        }
        val backdropBaseFill = if (tier == LiquidGlassTier.ELEVATED_READABLE) fallbackBg else fillColor
        val onDrawBackdropBlock: DrawScope.(DrawScope.() -> Unit) -> Unit = remember(backdropBaseFill) {
            { drawBackdrop ->
                drawRect(backdropBaseFill)
                drawBackdrop()
            }
        }
        val surfaceOverlayColor = tintColor.copy(alpha = (surfaceTintAlpha * opticalStrength).coerceIn(0f, 0.90f))
        val onDrawSurfaceBlock: DrawScope.() -> Unit = remember(surfaceOverlayColor) {
            {
                drawRect(surfaceOverlayColor)
            }
        }
        val rimStroke = remember(isDark, borderWidth, rimStrength) {
            LiquidGlassStyle.rimBorder(isDark = isDark, width = borderWidth, strength = rimStrength)
        }

        this
            .drawBackdrop(
                backdrop = resolvedBackdrop,
                shape = shapeBlock,
                effects = effectsBlock,
                highlight = highlightBlock,
                shadow = shadowBlock,
                innerShadow = innerShadowBlock,
                layerBlock = layerBlock,
                onDrawBackdrop = onDrawBackdropBlock,
                onDrawSurface = onDrawSurfaceBlock,
                backdropScale = if (tier == LiquidGlassTier.ELEVATED_READABLE) 0.33f else 0.50f
            )
            .border(rimStroke, shape)
    } else {
        val rimStrength = when (tier) {
            LiquidGlassTier.PRIMARY_LUMINOUS -> strength * if (isDark) 1.30f else 1.12f
            else -> strength
        }
        this
            .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
            .clip(shape)
            .background(fillColor, shape)
            .liquidGlassSheen(
                isDark = isDark,
                strength = if (tier == LiquidGlassTier.PRIMARY_LUMINOUS) strength * 1.15f else strength
            )
            .border(LiquidGlassStyle.rimBorder(isDark = isDark, width = borderWidth, strength = rimStrength), shape)
    }
}

/**
 * Optical Liquid Glass chrome for ModalBottomSheet body content (subtle upper specular gleam
 * and luminous rim over translucent sheet container).
 */
fun Modifier.liquidGlassSheetChrome(
    enabled: Boolean,
    isDark: Boolean,
    shape: Shape
): Modifier {
    if (!enabled) return this
    return this
        .clip(shape)
        .liquidGlassSheen(isDark = isDark, strength = 0.78f)
        .border(LiquidGlassStyle.rimBorder(isDark = isDark, width = 1.dp, strength = 0.85f), shape)
}

/**
 * Registers an active modal overlay (`ModalBottomSheet`, `OpaqueModalDialog`, `DropdownMenu`)
 * with [LocalModalBackdropBlurController] so the root screen smoothly blurs behind the overlay
 * whenever Liquid Glass is enabled.
 */
@Composable
fun RegisterLiquidGlassModalBlur(active: Boolean = true) {
    val controller = LocalModalBackdropBlurController.current
    val enabled = LocalLiquidGlassEnabled.current
    DisposableEffect(controller, enabled, active) {
        if (controller != null && enabled && active) {
            controller.acquire()
            onDispose { controller.release() }
        } else {
            onDispose { }
        }
    }
}

/**
 * Applies native Android 12+ cross-window background blur (`FLAG_BLUR_BEHIND` + `blurBehindRadius`
 * + `setBackgroundBlurRadius`) to a Compose `Dialog` or `ModalBottomSheet` window, AND registers
 * with [LocalModalBackdropBlurController] so underlying content is genuinely blurred on every
 * Android 12+ device even when OEM window blur is disabled.
 */
@Composable
fun ApplyLiquidGlassWindowBlur(
    enabled: Boolean = LocalLiquidGlassEnabled.current,
    isDark: Boolean = LocalIsDarkTheme.current,
    blurRadiusPx: Int = 56,
    dimAmount: Float = if (isDark) 0.56f else 0.40f
) {
    RegisterLiquidGlassModalBlur(active = enabled)
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(dimAmount)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                window.attributes = lp
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                run {
                    window.isStatusBarContrastEnforced = false
                }
                window.isNavigationBarContrastEnforced = false
            }
            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val lp = window.attributes
                    lp.blurBehindRadius = blurRadiusPx
                    window.attributes = lp
                    window.setBackgroundBlurRadius(blurRadiusPx)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val lp = window.attributes
                    lp.blurBehindRadius = 0
                    window.attributes = lp
                    window.setBackgroundBlurRadius(0)
                }
            }
        }
    }
}

/**
 * Shared reusable **Progressive Blur Top App Bar** overlay:
 * - Overlays scrollable lists/grids with a transparent background and zero bottom divider.
 * - Records an opaque [MaterialTheme.colorScheme.background] base beneath the live [backdrop]
 *   layer so scrolled sharp text NEVER bleeds through transparent gaps.
 * - Uses dual-pass optical Gaussian blur on Android 12+ (`heavyBlur` across the full status bar +
 *   header content, transitioning through `softBlur` across [extraFadeHeight] down to 0% blur)
 *   so the entire sticky header stack is continuously blurred and fades smoothly with zero hard edge.
 * - Layers a rich vertical readability scrim fading to 0% transparent at the bottom of the fade tail.
 * - Respects [LocalProgressiveBlurTopBarEnabled]; when turned off in Settings, falls back cleanly
 *   to a standard solid [solidBackgroundColor] header.
 */
@Composable
fun ProgressiveBlurTopBarOverlay(
    backdrop: LiquidGlassBackdropState?,
    modifier: Modifier = Modifier,
    enabled: Boolean = LocalProgressiveBlurTopBarEnabled.current,
    isDark: Boolean = LocalIsDarkTheme.current,
    solidBackgroundColor: Color = MaterialTheme.colorScheme.background,
    solidFallbackColor: Color? = null,
    scrimTopAlpha: Float? = null,
    extraFadeHeight: Dp = 36.dp,
    blurRadius: Dp = 26.dp,
    blurStrength: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val clampedStrength = blurStrength.coerceIn(0f, 1f)
    val effectiveSolidColor = solidFallbackColor ?: solidBackgroundColor
    val effectiveTopScrimAlpha = scrimTopAlpha ?: if (isDark) 0.78f else 0.88f
    val canUseBackdropBlur = enabled &&
        clampedStrength > 0.01f &&
        backdrop != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val softBlurLayer = rememberGraphicsLayer()
    val heavyBlurLayer = rememberGraphicsLayer()
    val originHolder = remember { OffsetHolder() }
    val heavyBlurPx = with(density) { blurRadius.toPx() } * clampedStrength
    val softBlurPx = (heavyBlurPx * 0.44f).coerceAtLeast(0f)
    val extraFadePx = with(density) { extraFadeHeight.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val statusBarDimTailPx = with(density) { 26.dp.toPx() }
    val statusBarMinHeightDp = with(density) { (statusBarTopPx + statusBarDimTailPx).toDp() }

    // Restore fast 0.35x downscaled GPU blur fill (~8x lighter) with cached RenderEffects.
    val blurDownScale = 0.35f
    val quantizedSoftPx = ((softBlurPx * blurDownScale) * 2f).roundToInt() / 2f
    val quantizedHeavyPx = ((heavyBlurPx * blurDownScale) * 2f).roundToInt() / 2f
    val cachedSoftRenderEffect = remember(quantizedSoftPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && quantizedSoftPx > 0.5f) {
            RenderEffect.createBlurEffect(
                quantizedSoftPx,
                quantizedSoftPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        } else {
            null
        }
    }
    val cachedHeavyRenderEffect = remember(quantizedHeavyPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && quantizedHeavyPx > 0.5f) {
            RenderEffect.createBlurEffect(
                quantizedHeavyPx,
                quantizedHeavyPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!enabled && effectiveSolidColor.alpha <= 0.01f && statusBarTopPx > 0f) {
                    Modifier.heightIn(min = statusBarMinHeightDp)
                } else {
                    Modifier
                }
            )
            .onGloballyPositioned { coords ->
                originHolder.value = coords.positionInWindow()
            }
            .then(
                if (enabled) {
                    Modifier.drawWithContent {
                        val w = size.width
                        val h = size.height
                        if (h >= 2f && w >= 2f && clampedStrength > 0.01f) {
                            val fadeFrac = (extraFadePx / h).coerceIn(0.14f, 0.58f)
                            val contentEnd = (1f - fadeFrac).coerceIn(0.42f, 0.88f)
                            val midTail = (contentEnd + fadeFrac * 0.50f).coerceIn(contentEnd, 0.99f)
                            val upperTail = (contentEnd + fadeFrac * 0.25f).coerceIn(contentEnd, 0.99f)
                            val heavyHold = (contentEnd * 0.88f).coerceIn(0.25f, contentEnd)

                            if (canUseBackdropBlur && backdrop.hasRecordedContent && !backdrop.isRecording) {
                                val overlayOrigin = originHolder.value
                                val relX = overlayOrigin.x - backdrop.originInWindow.x
                                val relY = overlayOrigin.y - backdrop.originInWindow.y
                                val layerSize = IntSize(
                                    (w * blurDownScale).roundToInt().coerceAtLeast(1),
                                    (h * blurDownScale).roundToInt().coerceAtLeast(1)
                                )

                                // Pass 1: Soft base blur using screen's true background color (downscaled 0.35x = 8x lighter GPU fill)
                                softBlurLayer.record(size = layerSize) {
                                    drawRect(color = solidBackgroundColor)
                                    drawContext.canvas.save()
                                    drawContext.canvas.scale(blurDownScale, blurDownScale)
                                    translate(left = -relX, top = -relY) {
                                        drawLayer(backdrop.layer)
                                    }
                                    drawContext.canvas.restore()
                                }
                                softBlurLayer.renderEffect = cachedSoftRenderEffect
                                drawContext.canvas.saveLayer(
                                    Rect(0f, 0f, w, h),
                                    androidx.compose.ui.graphics.Paint()
                                )
                                drawContext.canvas.save()
                                drawContext.canvas.scale(1f / blurDownScale, 1f / blurDownScale)
                                drawLayer(softBlurLayer)
                                drawContext.canvas.restore()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.00f to Color.Black.copy(alpha = clampedStrength),
                                        contentEnd to Color.Black.copy(alpha = 0.96f * clampedStrength),
                                        midTail to Color.Black.copy(alpha = 0.48f * clampedStrength),
                                        1.00f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                                drawContext.canvas.restore()

                                // Pass 2: Heavy progressive upper blur (pure optical blur, zero dark rectangle scrim)
                                heavyBlurLayer.record(size = layerSize) {
                                    drawRect(color = solidBackgroundColor)
                                    drawContext.canvas.save()
                                    drawContext.canvas.scale(blurDownScale, blurDownScale)
                                    translate(left = -relX, top = -relY) {
                                        drawLayer(backdrop.layer)
                                    }
                                    drawContext.canvas.restore()
                                }
                                heavyBlurLayer.renderEffect = cachedHeavyRenderEffect
                                drawContext.canvas.saveLayer(
                                    Rect(0f, 0f, w, h),
                                    androidx.compose.ui.graphics.Paint()
                                )
                                drawContext.canvas.save()
                                drawContext.canvas.scale(1f / blurDownScale, 1f / blurDownScale)
                                drawLayer(heavyBlurLayer)
                                drawContext.canvas.restore()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.00f to Color.Black.copy(alpha = clampedStrength),
                                        heavyHold to Color.Black.copy(alpha = 0.96f * clampedStrength),
                                        upperTail to Color.Black.copy(alpha = 0.30f * clampedStrength),
                                        1.00f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                                drawContext.canvas.restore()
                            } else {
                                // Android < 12 fallback when native RenderEffect blur is unavailable
                                val scrimBase = if (isDark) solidBackgroundColor else lerp(cs.background, Color.White, 0.24f)
                                val topAlpha = (effectiveTopScrimAlpha + 0.10f).coerceAtMost(0.92f) * clampedStrength
                                val holdAlpha = (effectiveTopScrimAlpha * 0.80f).coerceAtMost(0.84f) * clampedStrength
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.00f to scrimBase.copy(alpha = topAlpha),
                                        contentEnd to scrimBase.copy(alpha = holdAlpha),
                                        midTail to scrimBase.copy(alpha = holdAlpha * 0.32f),
                                        1.00f to Color.Transparent
                                    )
                                )
                            }
                        }
                        drawContent()
                    }
                } else if (effectiveSolidColor.alpha > 0.01f && clampedStrength > 0.01f) {
                    Modifier.background(
                        effectiveSolidColor.copy(alpha = (effectiveSolidColor.alpha * clampedStrength).coerceIn(0f, 1f))
                    )
                } else if (statusBarTopPx > 0f) {
                    // Progressive Blur OFF: theme-adaptive soft vertical gradiental dim behind the status bar
                    Modifier.drawWithContent {
                        val scrimH = (statusBarTopPx + statusBarDimTailPx).coerceAtMost(size.height)
                        if (scrimH > 1f && size.width > 1f) {
                            val dimBrush = if (isDark) {
                                Brush.verticalGradient(
                                    0.00f to Color.Black.copy(alpha = 0.62f),
                                    0.52f to Color.Black.copy(alpha = 0.36f),
                                    0.80f to Color.Black.copy(alpha = 0.12f),
                                    1.00f to Color.Transparent,
                                    startY = 0f,
                                    endY = scrimH
                                )
                            } else {
                                Brush.verticalGradient(
                                    0.00f to cs.background.copy(alpha = 0.90f),
                                    0.54f to cs.background.copy(alpha = 0.64f),
                                    0.82f to cs.background.copy(alpha = 0.20f),
                                    1.00f to Color.Transparent,
                                    startY = 0f,
                                    endY = scrimH
                                )
                            }
                            drawRect(
                                brush = dimBrush,
                                size = Size(size.width, scrimH)
                            )
                        }
                        drawContent()
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (enabled) extraFadeHeight else 0.dp),
            content = content
        )
    }
}

/**
 * Apple Music–style airy progressive blur & soft vertical fade behind the floating Mini-Player
 * and Bottom Navigation Bar. Gently diffuses scrolling album covers behind the floating pills
 * while peaking around ~58–62% opacity at the very bottom edge so vibrant cover colors still
 * travel behind and refract cleanly through both clear Liquid Glass bars.
 */
@Composable
fun ProgressiveBlurBottomChromeBackdrop(
    backdrop: LiquidGlassBackdropState?,
    scrimColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = LocalLiquidGlassEnabled.current,
    blurRadius: Dp = 11.dp,
    maxScrimAlpha: Float = 0.60f
) {
    val density = LocalDensity.current
    val blurLayer = rememberGraphicsLayer()
    val originHolder = remember { OffsetHolder() }
    val blurPx = with(density) { blurRadius.toPx() }
    val canBlur = enabled && backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurDownScale = 0.35f
    val scaledBlurPx = blurPx * blurDownScale
    val cachedBlurRenderEffect = remember(scaledBlurPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && scaledBlurPx > 0.5f) {
            RenderEffect.createBlurEffect(
                scaledBlurPx,
                scaledBlurPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                originHolder.value = coords.positionInWindow()
            }
            .drawWithContent {
                val w = size.width
                val h = size.height
                if (w >= 2f && h >= 2f) {
                    if (canBlur && backdrop.hasRecordedContent && !backdrop.isRecording && scaledBlurPx > 0.5f) {
                        val origin = originHolder.value
                        val relX = origin.x - backdrop.originInWindow.x
                        val relY = origin.y - backdrop.originInWindow.y
                        val layerSize = IntSize(
                            (w * blurDownScale).roundToInt().coerceAtLeast(1),
                            (h * blurDownScale).roundToInt().coerceAtLeast(1)
                        )
                        blurLayer.record(size = layerSize) {
                            drawRect(color = scrimColor)
                            drawContext.canvas.save()
                            drawContext.canvas.scale(blurDownScale, blurDownScale)
                            translate(left = -relX, top = -relY) {
                                drawLayer(backdrop.layer)
                            }
                            drawContext.canvas.restore()
                        }
                        blurLayer.renderEffect = cachedBlurRenderEffect
                        drawContext.canvas.saveLayer(
                            Rect(0f, 0f, w, h),
                            androidx.compose.ui.graphics.Paint()
                        )
                        drawContext.canvas.save()
                        drawContext.canvas.scale(1f / blurDownScale, 1f / blurDownScale)
                        drawLayer(blurLayer)
                        drawContext.canvas.restore()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.22f to Color.Black.copy(alpha = 0.24f),
                                0.52f to Color.Black.copy(alpha = 0.62f),
                                0.80f to Color.Black.copy(alpha = 0.86f),
                                1.00f to Color.Black.copy(alpha = 0.94f)
                            ),
                            blendMode = BlendMode.DstIn
                        )
                        drawContext.canvas.restore()
                    }

                    // Airy bottom luminance fade (soft enough for cover colors to shine through glass)
                    val peak = maxScrimAlpha.coerceIn(0f, 1f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.26f to scrimColor.copy(alpha = peak * 0.24f),
                            0.58f to scrimColor.copy(alpha = peak * 0.62f),
                            0.84f to scrimColor.copy(alpha = peak * 0.88f),
                            1.00f to scrimColor.copy(alpha = peak)
                        )
                    )
                }
                drawContent()
            }
    )
}

internal data class LiquidGlassMenuOverlayEntry(
    val token: Any,
    val anchorBoundsInWindow: Rect?,
    val minWidth: Dp,
    val maxWidth: Dp,
    val maxHeight: Dp,
    val alignment: Alignment,
    val dimBackdrop: Boolean,
    val shape: Shape,
    val cornerRadius: Dp,
    val isBottomSheet: Boolean = false,
    val forceDark: Boolean = false,
    val peekHeader: (@Composable () -> Unit)? = null,
    val onDismissRequest: () -> Unit,
    val content: @Composable ColumnScope.() -> Unit
)

/**
 * In-window host state allowing any dropdown menu, floating context card, or Liquid Glass
 * bottom sheet anywhere in the composable tree to render inside the main Activity window directly
 * over the live [LiquidGlassBackdropState].
 */
@Stable
class LiquidGlassMenuOverlayState {
    internal var activeEntry: LiquidGlassMenuOverlayEntry? by mutableStateOf(null)
        private set

    internal var isOverlayVisible: Boolean by mutableStateOf(false)

    val hasActiveMenu: Boolean
        get() = activeEntry != null

    internal fun show(entry: LiquidGlassMenuOverlayEntry) {
        activeEntry = entry
        isOverlayVisible = true
    }

    internal fun dismiss(token: Any) {
        if (activeEntry?.token === token) {
            activeEntry = null
        }
    }
}

val LocalLiquidGlassMenuOverlay = compositionLocalOf<LiquidGlassMenuOverlayState?> { null }

/**
 * In-window modal pop-up dialog entry rendered edge-to-edge inside the main Activity window
 * (covering & dimming seamlessly across the status bar and navigation bar with zero cutout gap)
 * and sampling the live [LiquidGlassBackdropState] through [liquidGlassPill].
 */
data class LiquidGlassDialogOverlayEntry(
    val token: Any,
    val minWidth: Dp = 280.dp,
    val maxWidth: Dp = 420.dp,
    val cornerRadius: Dp = 28.dp,
    val dismissOnClickOutside: Boolean = true,
    val dismissOnBackPress: Boolean = true,
    val onDismissRequest: () -> Unit,
    val content: @Composable ColumnScope.() -> Unit
)

@Stable
class LiquidGlassDialogOverlayState {
    internal var activeEntry: LiquidGlassDialogOverlayEntry? by mutableStateOf(null)
        private set

    internal var isOverlayVisible: Boolean by mutableStateOf(false)

    val hasActiveDialog: Boolean
        get() = activeEntry != null

    fun show(entry: LiquidGlassDialogOverlayEntry) {
        activeEntry = entry
        isOverlayVisible = true
    }

    fun dismiss(token: Any) {
        if (activeEntry?.token === token) {
            activeEntry = null
        }
    }
}

val LocalLiquidGlassDialogOverlay = compositionLocalOf<LiquidGlassDialogOverlayState?> { null }

/**
 * Root-level edge-to-edge Liquid Glass modal pop-up dialog host.
 * Renders directly in the main Activity window above both [Scaffold], [ExpandablePlayerContainer],
 * and [LiquidGlassMenuHostOverlay], so every pop-up dialog:
 * 1. Dims and blurs seamlessly across the entire display including behind the status bar & cutout.
 * 2. Uses true live-refractive optical Liquid Glass ([liquidGlassPill]) matching the dropdown menus.
 */
@Composable
fun LiquidGlassDialogHostOverlay(
    state: LiquidGlassDialogOverlayState,
    backdrop: LiquidGlassBackdropState?,
    modifier: Modifier = Modifier
) {
    val activeEntry = state.activeEntry
    var renderedEntry by remember { mutableStateOf<LiquidGlassDialogOverlayEntry?>(null) }
    val openProgress = remember { Animatable(0f) }

    RegisterLiquidGlassModalBlur(active = activeEntry != null)

    LaunchedEffect(activeEntry?.token) {
        if (activeEntry != null) {
            val isSwitching = renderedEntry != null && renderedEntry?.token !== activeEntry.token
            renderedEntry = activeEntry
            state.isOverlayVisible = true
            if (isSwitching) {
                openProgress.snapTo(0f)
            }
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 248f // 0.75x speed vs 440f for smoother dialog reveal
                )
            )
        } else if (renderedEntry != null) {
            openProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 215,
                    easing = FastOutSlowInEasing
                )
            )
            renderedEntry = null
            state.isOverlayVisible = false
        }
    }

    SideEffect {
        if (activeEntry != null && renderedEntry?.token === activeEntry.token) {
            renderedEntry = activeEntry
        }
    }

    val entry = renderedEntry ?: return
    val p = openProgress.value
    val pClamped = p.coerceIn(0f, 1f)
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val shape = RoundedCornerShape(entry.cornerRadius)

    if (activeEntry != null && entry.dismissOnBackPress) {
        BackHandler(onBack = entry.onDismissRequest)
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge dim scrim reaching physical y = 0 (dimming across status bar & cutout)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Color.Black.copy(
                        alpha = (if (liquidGlass) (if (isDark) 0.56f else 0.40f) else 0.60f) * pClamped
                    )
                )
                .then(
                    if (activeEntry != null && entry.dismissOnClickOutside) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = entry.onDismissRequest
                        )
                    } else {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                    }
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = entry.minWidth, max = entry.maxWidth)
                    .fillMaxWidth()
            ) {
                val dialogLayerBlock: GraphicsLayerScope.() -> Unit = {
                    val safeP = p.coerceAtLeast(0f)
                    val scale = 0.86f + 0.14f * safeP
                    scaleX = scale
                    scaleY = scale
                    alpha = (safeP / 0.50f).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin.Center
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = shape,
                                    fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                    isDark = isDark,
                                    backdrop = backdrop,
                                    tier = LiquidGlassTier.ELEVATED_READABLE,
                                    cornerRadius = entry.cornerRadius,
                                    tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                    layerBlock = dialogLayerBlock
                                )
                            } else {
                                Modifier
                                    .graphicsLayer(dialogLayerBlock)
                                    .shadow(
                                        elevation = 12.dp * pClamped,
                                        shape = shape,
                                        clip = false,
                                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                                    )
                                    .clip(shape)
                                    .background(cs.surfaceContainerHigh)
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { /* consume taps inside modal card */ }
                        )
                ) {
                    CompositionLocalProvider(
                        LocalContentColor provides cs.onSurface,
                        LocalLiquidGlassOverlayBackdrop provides null
                    ) {
                        entry.content(this)
                    }
                }
            }
        }
    }
}

/**
 * Root-level overlay rendered in-window above both the main [Scaffold] and the expandable player
 * so every anchored dropdown menu, floating card, and Liquid Glass bottom sheet samples [backdrop]
 * live via [liquidGlassPill] and animates smoothly.
 */
@Composable
fun LiquidGlassMenuHostOverlay(
    state: LiquidGlassMenuOverlayState,
    backdrop: LiquidGlassBackdropState?,
    modifier: Modifier = Modifier
) {
    val activeEntry = state.activeEntry
    var renderedEntry by remember { mutableStateOf<LiquidGlassMenuOverlayEntry?>(null) }
    val openProgress = remember { Animatable(0f) }

    // Blur the full underlying screen smoothly whenever a Hold-to-Open Peek Context Menu is active
    RegisterLiquidGlassModalBlur(active = activeEntry?.peekHeader != null)

    LaunchedEffect(activeEntry?.token) {
        if (activeEntry != null) {
            val isSwitching = renderedEntry != null && renderedEntry?.token !== activeEntry.token
            renderedEntry = activeEntry
            state.isOverlayVisible = true
            if (isSwitching) {
                openProgress.snapTo(0f)
            }
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (activeEntry.isBottomSheet) {
                    spring(
                        dampingRatio = 0.86f,
                        stiffness = 215f // 0.75x speed vs 380f
                    )
                } else {
                    spring(
                        dampingRatio = 0.78f,
                        stiffness = 260f // 0.75x speed vs 460f for smoother dropdown expansion
                    )
                }
            )
        } else if (renderedEntry != null) {
            openProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = if (renderedEntry?.isBottomSheet == true) 265 else 220,
                    easing = FastOutSlowInEasing
                )
            )
            renderedEntry = null
            state.isOverlayVisible = false
        }
    }

    // Keep entry content fresh while open (e.g. live Like / Download / Audio Device state toggles)
    SideEffect {
        if (activeEntry != null && renderedEntry?.token === activeEntry.token) {
            renderedEntry = activeEntry
        }
    }

    val entry = renderedEntry ?: return
    val p = openProgress.value
    val pClamped = p.coerceIn(0f, 1f)
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    if (activeEntry != null) {
        BackHandler(onBack = entry.onDismissRequest)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val screenW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val marginPx = with(density) { 12.dp.toPx() }
        val anchorGapPx = with(density) { 6.dp.toPx() }

        val hostOriginHolder = remember { OffsetHolder() }
        var cardSize by remember(entry.token) { mutableStateOf(IntSize.Zero) }

        if (entry.isBottomSheet) {
            val effectiveSheetDark = isDark || entry.forceDark
            val sheetDragOffsetPx = remember(entry.token) { Animatable(0f) }
            var sheetHeightPx by remember(entry.token) { mutableFloatStateOf(with(density) { 360.dp.toPx() }) }
            val latestDismiss by rememberUpdatedState(entry.onDismissRequest)

            val dragFraction = (sheetDragOffsetPx.value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val scrimStrength = (pClamped * (1f - dragFraction)).coerceIn(0f, 1f)
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOriginHolder.value = it.positionInWindow() }
                    .background(
                        Color.Black.copy(
                            alpha = (if (entry.dimBackdrop) {
                                if (effectiveSheetDark) 0.48f else 0.28f
                            } else {
                                0.04f
                            }) * scrimStrength
                        )
                    )
                    .then(
                        if (activeEntry != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = entry.onDismissRequest
                            )
                        } else {
                            Modifier
                        }
                    )
            )

            val sheetLayerBlock: GraphicsLayerScope.() -> Unit = {
                val baseSlide = (1f - pClamped) * sheetHeightPx
                translationY = (baseSlide + sheetDragOffsetPx.value).coerceAtLeast(0f)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged {
                        if (it.height > 0) sheetHeightPx = it.height.toFloat()
                    }
                    .pointerInput(entry.token) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                val threshold = (sheetHeightPx * 0.28f).coerceAtLeast(with(density) { 72.dp.toPx() })
                                if (sheetDragOffsetPx.value > threshold) {
                                    latestDismiss()
                                } else {
                                    scope.launch {
                                        sheetDragOffsetPx.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { sheetDragOffsetPx.animateTo(0f) }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                val next = (sheetDragOffsetPx.value + dragAmount).coerceAtLeast(0f)
                                if (next > 0f || dragAmount > 0f) {
                                    change.consume()
                                    scope.launch { sheetDragOffsetPx.snapTo(next) }
                                }
                            }
                        )
                    }
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = sheetShape,
                                fillColor = LiquidGlassStyle.sheetFill(cs, effectiveSheetDark),
                                isDark = effectiveSheetDark,
                                backdrop = backdrop,
                                tier = LiquidGlassTier.ELEVATED_READABLE,
                                cornerRadius = 28.dp,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, effectiveSheetDark),
                                layerBlock = sheetLayerBlock
                            )
                        } else {
                            Modifier
                                .graphicsLayer(sheetLayerBlock)
                                .shadow(
                                    elevation = 14.dp * scrimStrength,
                                    shape = sheetShape,
                                    clip = false,
                                    ambientColor = if (effectiveSheetDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                                    spotColor = if (effectiveSheetDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                                )
                                .clip(sheetShape)
                                .background(if (effectiveSheetDark) Color(0xFF161618) else cs.surfaceContainerHigh)
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* consume taps inside sheet */ }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                ) {
                    // Drag handle pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (effectiveSheetDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.20f)
                                )
                        )
                    }
                    CompositionLocalProvider(LocalLiquidGlassOverlayBackdrop provides null) {
                        entry.content(this)
                    }
                }
            }
            return@BoxWithConstraints
        }

        // Apple Music / BitChord–style Hold-to-Open Highlighted Peek Context Menu:
        // Full-bleed edge-to-edge dimmed + blurred backdrop, elevated Liquid Glass preview card
        // that smoothly shifts upward when needed so both preview & action menu fit comfortably,
        // and blooming Liquid Glass menu directly beneath the highlighted card.
        val peekHeaderContent = entry.peekHeader
        if (peekHeaderContent != null) {
            var peekCardSize by remember(entry.token) { mutableStateOf(IntSize.Zero) }
            var peekMenuSize by remember(entry.token) { mutableStateOf(IntSize.Zero) }
            val sideMarginPx = with(density) { 16.dp.toPx() }
            val topSafePx = statusTopPx + with(density) { 18.dp.toPx() }
            val bottomSafePx = screenH - navBottomPx - with(density) { 18.dp.toPx() }
            val availableH = (bottomSafePx - topSafePx).coerceAtLeast(240f)
            val gapPx = with(density) { 12.dp.toPx() }

            val estCardH = if (peekCardSize.height > 0) peekCardSize.height.toFloat() else with(density) { 82.dp.toPx() }
            val maxAllowedMenuH = (availableH - estCardH - gapPx).coerceAtLeast(with(density) { 180.dp.toPx() })
            val estMenuH = if (peekMenuSize.height > 0) {
                peekMenuSize.height.toFloat().coerceAtMost(maxAllowedMenuH)
            } else {
                with(density) { 360.dp.toPx() }.coerceAtMost(maxAllowedMenuH)
            }
            val totalBlockH = estCardH + gapPx + estMenuH

            val maxMenuHDp = with(density) { maxAllowedMenuH.toDp() }
            val cardShape = RoundedCornerShape(20.dp)
            val menuShape = RoundedCornerShape(24.dp)

            fun computePeekTopY(): Float {
                val anchorTopRel = entry.anchorBoundsInWindow?.let { it.top - hostOriginHolder.value.y }
                val startTopY = (anchorTopRel ?: (topSafePx + (availableH - totalBlockH).coerceAtLeast(0f) * 0.42f))
                    .coerceIn(topSafePx, (bottomSafePx - estCardH).coerceAtLeast(topSafePx))
                val targetTopY = if (startTopY + totalBlockH > bottomSafePx) {
                    (bottomSafePx - totalBlockH).coerceAtLeast(topSafePx)
                } else {
                    startTopY
                }
                return startTopY + (targetTopY - startTopY) * pClamped
            }

            // Full-bleed edge-to-edge dim scrim (reaches y = 0 behind status bar & cutout)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOriginHolder.value = it.positionInWindow() }
                    .background(
                        Color.Black.copy(
                            alpha = (if (isDark) 0.68f else 0.40f) * pClamped
                        )
                    )
                    .then(
                        if (activeEntry != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = entry.onDismissRequest
                            )
                        } else {
                            Modifier
                        }
                    )
            )

            // 1. Elevated Highlighted Preview Card
            val peekCardLayerBlock: GraphicsLayerScope.() -> Unit = {
                val safeP = p.coerceAtLeast(0f)
                val scale = 0.94f + 0.06f * safeP
                scaleX = scale
                scaleY = scale
                alpha = (safeP / 0.35f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(sideMarginPx.roundToInt(), computePeekTopY().roundToInt()) }
                    .width(with(density) { (screenW - sideMarginPx * 2f).coerceAtLeast(1f).toDp() })
                    .onSizeChanged { peekCardSize = it }
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = cardShape,
                                fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                isDark = isDark,
                                borderWidth = 1.dp,
                                strength = 1.18f,
                                backdrop = backdrop,
                                tier = LiquidGlassTier.ELEVATED_READABLE,
                                cornerRadius = 20.dp,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                layerBlock = peekCardLayerBlock
                            )
                        } else {
                            Modifier
                                .graphicsLayer(peekCardLayerBlock)
                                .shadow(
                                    elevation = 12.dp * pClamped,
                                    shape = cardShape,
                                    clip = false,
                                    ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.16f),
                                    spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
                                )
                                .clip(cardShape)
                                .background(cs.surfaceContainerHigh)
                                .border(1.dp, cs.outlineVariant.copy(alpha = 0.45f), cardShape)
                        }
                    )
            ) {
                CompositionLocalProvider(LocalContentColor provides cs.onSurface) {
                    peekHeaderContent()
                }
            }

            // 2. Blooming Liquid Glass Action Menu directly beneath the highlighted card
            val peekMenuLayerBlock: GraphicsLayerScope.() -> Unit = {
                val safeP = p.coerceAtLeast(0f)
                scaleX = 0.48f + 0.52f * safeP
                scaleY = 0.34f + 0.66f * safeP
                alpha = (safeP / 0.48f).coerceIn(0f, 1f)
                translationY = (1f - pClamped) * (-with(density) { 12.dp.toPx() })
                transformOrigin = TransformOrigin(0.20f, 0.0f)
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(sideMarginPx.roundToInt(), (computePeekTopY() + estCardH + gapPx).roundToInt()) }
                    .onSizeChanged { peekMenuSize = it }
                    .widthIn(min = entry.minWidth, max = entry.maxWidth)
                    .heightIn(max = maxMenuHDp)
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = menuShape,
                                fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                isDark = isDark,
                                backdrop = backdrop,
                                tier = LiquidGlassTier.ELEVATED_READABLE,
                                cornerRadius = 24.dp,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                layerBlock = peekMenuLayerBlock
                            )
                        } else {
                            Modifier
                                .graphicsLayer(peekMenuLayerBlock)
                                .shadow(
                                    elevation = 10.dp * pClamped,
                                    shape = menuShape,
                                    clip = false,
                                    ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                                    spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                                )
                                .clip(menuShape)
                                .background(cs.surfaceContainerHigh)
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* consume taps inside menu */ }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    content = entry.content
                )
            }
            return@BoxWithConstraints
        }

        // Transparent (or smoothly animated dimmed) tap-to-dismiss scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { hostOriginHolder.value = it.positionInWindow() }
                .background(
                    if (entry.dimBackdrop) {
                        Color.Black.copy(alpha = (if (isDark) 0.36f else 0.22f) * pClamped)
                    } else {
                        Color.Transparent
                    }
                )
                .then(
                    if (activeEntry != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = entry.onDismissRequest
                        )
                    } else {
                        Modifier
                    }
                )
        )

        val anchor = entry.anchorBoundsInWindow
        if (anchor != null) {
            val estimatedW = if (cardSize.width > 0) cardSize.width.toFloat() else with(density) { entry.minWidth.toPx() }
            val estimatedH = if (cardSize.height > 0) cardSize.height.toFloat() else with(density) { 220.dp.toPx() }
            val maxBottomY = screenH - navBottomPx - marginPx
            val minTopY = statusTopPx + marginPx
            val emergenceShiftPx = with(density) { 10.dp.toPx() }

            fun computeAnchoredLayout(): Triple<Float, Float, Pair<Float, Boolean>> {
                val hostOrigin = hostOriginHolder.value
                val relLeft = anchor.left - hostOrigin.x
                val relRight = anchor.right - hostOrigin.x
                val relTop = anchor.top - hostOrigin.y
                val relBottom = anchor.bottom - hostOrigin.y
                val preferRightAlign = (relLeft + relRight) * 0.5f > screenW * 0.52f
                val rawX = if (preferRightAlign) relRight - estimatedW else relLeft
                val clampedX = rawX.coerceIn(marginPx, (screenW - estimatedW - marginPx).coerceAtLeast(marginPx))
                val belowY = relBottom + anchorGapPx
                val aboveY = relTop - estimatedH - anchorGapPx
                val opensAbove = belowY + estimatedH > maxBottomY && aboveY >= minTopY
                val clampedY = when {
                    !opensAbove && belowY + estimatedH <= maxBottomY -> belowY
                    opensAbove -> aboveY
                    else -> belowY.coerceIn(minTopY, (maxBottomY - estimatedH).coerceAtLeast(minTopY))
                }
                val anchorCenterX = (relLeft + relRight) * 0.5f
                val originX = if (estimatedW > 1f) {
                    ((anchorCenterX - clampedX) / estimatedW).coerceIn(0.06f, 0.94f)
                } else {
                    if (preferRightAlign) 0.92f else 0.08f
                }
                return Triple(clampedX, clampedY, originX to opensAbove)
            }

            val anchoredLayerBlock: GraphicsLayerScope.() -> Unit = {
                val (_, _, pivotInfo) = computeAnchoredLayout()
                val (originX, opensAbove) = pivotInfo
                val originY = if (opensAbove) 0.96f else 0.04f
                val safeP = p.coerceAtLeast(0f)
                scaleX = 0.28f + 0.72f * safeP
                scaleY = 0.22f + 0.78f * safeP
                alpha = (safeP / 0.52f).coerceIn(0f, 1f)
                translationY = (1f - pClamped) * if (opensAbove) emergenceShiftPx else -emergenceShiftPx
                transformOrigin = TransformOrigin(originX, originY)
            }
            Box(
                modifier = Modifier
                    .offset {
                        val (clampedX, clampedY, _) = computeAnchoredLayout()
                        IntOffset(clampedX.roundToInt(), clampedY.roundToInt())
                    }
                    .onSizeChanged { cardSize = it }
                    .widthIn(min = entry.minWidth, max = entry.maxWidth)
                    .heightIn(max = entry.maxHeight)
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = entry.shape,
                                fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                isDark = isDark,
                                backdrop = backdrop,
                                tier = LiquidGlassTier.ELEVATED_READABLE,
                                cornerRadius = entry.cornerRadius,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                layerBlock = anchoredLayerBlock
                            )
                        } else {
                            Modifier
                                .graphicsLayer(anchoredLayerBlock)
                                .shadow(
                                    elevation = 8.dp * pClamped,
                                    shape = entry.shape,
                                    clip = false,
                                    ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                                    spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                                )
                                .clip(entry.shape)
                                .background(cs.surfaceContainerHigh)
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* consume taps inside menu */ }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    content = entry.content
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = entry.alignment
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = entry.minWidth, max = entry.maxWidth)
                        .fillMaxWidth()
                ) {
                    val centeredLayerBlock: GraphicsLayerScope.() -> Unit = {
                        val safeP = p.coerceAtLeast(0f)
                        val scale = 0.80f + 0.20f * safeP
                        scaleX = scale
                        scaleY = scale
                        alpha = (safeP / 0.55f).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin.Center
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = entry.shape,
                                        fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                        isDark = isDark,
                                        backdrop = backdrop,
                                        tier = LiquidGlassTier.ELEVATED_READABLE,
                                        cornerRadius = entry.cornerRadius,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                        layerBlock = centeredLayerBlock
                                    )
                                } else {
                                    Modifier
                                        .graphicsLayer(centeredLayerBlock)
                                        .shadow(
                                            elevation = 10.dp * pClamped,
                                            shape = entry.shape,
                                            clip = false,
                                            ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                                            spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                                        )
                                        .clip(entry.shape)
                                        .background(cs.surfaceContainerHigh)
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { /* consume taps inside menu */ }
                            ),
                        content = entry.content
                    )
                }
            }
        }
    }
}

/**
 * In-window anchored optical Liquid Glass dropdown menu replacing Material 3's separate-window
 * `DropdownMenu`. Samples the live app scene directly through the AGSL optical glass shader so
 * song 3-dot menus, sort menus, and provider menus match the playlist 3-dot Liquid Glass menu.
 */
@Composable
fun LiquidGlassAnchoredDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBoundsInWindow: Rect?,
    minWidth: Dp = 200.dp,
    maxWidth: Dp = 280.dp,
    maxHeight: Dp = 440.dp,
    cornerRadius: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val host = LocalLiquidGlassMenuOverlay.current
    val token = remember { Any() }

    SideEffect {
        if (host != null) {
            if (expanded) {
                host.show(
                    LiquidGlassMenuOverlayEntry(
                        token = token,
                        anchorBoundsInWindow = anchorBoundsInWindow,
                        minWidth = minWidth,
                        maxWidth = maxWidth,
                        maxHeight = maxHeight,
                        alignment = Alignment.Center,
                        dimBackdrop = false,
                        shape = RoundedCornerShape(cornerRadius),
                        cornerRadius = cornerRadius,
                        onDismissRequest = onDismissRequest,
                        content = content
                    )
                )
            } else {
                host.dismiss(token)
            }
        }
    }

    DisposableEffect(host) {
        onDispose {
            host?.dismiss(token)
        }
    }
}

/**
 * Crash-free, draggable in-window Liquid Glass bottom sheet (used for Audio Output on Now Playing).
 * Slides smoothly up from the bottom edge while sampling live optical glass refraction directly
 * over the current scene, and supports drag-down-to-dismiss and Back gesture dismissal.
 */
@Composable
fun LiquidGlassBottomSheet(
    onDismissRequest: () -> Unit,
    dimBackdrop: Boolean = true,
    forceDark: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val host = LocalLiquidGlassMenuOverlay.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.show(
                LiquidGlassMenuOverlayEntry(
                    token = token,
                    anchorBoundsInWindow = null,
                    minWidth = 280.dp,
                    maxWidth = 600.dp,
                    maxHeight = 620.dp,
                    alignment = Alignment.BottomCenter,
                    dimBackdrop = dimBackdrop,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    cornerRadius = 28.dp,
                    isBottomSheet = true,
                    forceDark = forceDark,
                    onDismissRequest = onDismissRequest,
                    content = content
                )
            )
        }
        DisposableEffect(host) {
            onDispose {
                host.dismiss(token)
            }
        }
        return
    }

    LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismissRequest,
        alignment = Alignment.BottomCenter,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        content = content
    )
}

/**
 * Apple Music / BitChord–style Hold-to-Open Highlighted Peek Context Menu.
 * Blurs & dims the full screen edge-to-edge, elevates [peekHeader] as a highlighted Liquid Glass
 * preview card (shifting higher automatically when needed so both card and menu fit comfortably),
 * and blooms the Liquid Glass action menu cleanly underneath.
 */
@Composable
fun LiquidGlassPeekContextMenu(
    onDismissRequest: () -> Unit,
    anchorBoundsInWindow: Rect? = null,
    minWidth: Dp = 252.dp,
    maxWidth: Dp = 304.dp,
    peekHeader: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val host = LocalLiquidGlassMenuOverlay.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.show(
                LiquidGlassMenuOverlayEntry(
                    token = token,
                    anchorBoundsInWindow = anchorBoundsInWindow,
                    minWidth = minWidth,
                    maxWidth = maxWidth,
                    maxHeight = 520.dp,
                    alignment = Alignment.Center,
                    dimBackdrop = true,
                    shape = RoundedCornerShape(24.dp),
                    cornerRadius = 24.dp,
                    peekHeader = peekHeader,
                    onDismissRequest = onDismissRequest,
                    content = content
                )
            )
        }
        DisposableEffect(host) {
            onDispose {
                host.dismiss(token)
            }
        }
        return
    }

    LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismissRequest,
        anchorBoundsInWindow = anchorBoundsInWindow,
        minWidth = minWidth,
        maxWidth = maxWidth,
        content = content
    )
}

/**
 * Crash-free floating Liquid Glass dropdown menu card used for context menus, options menus,
 * playlist pickers, and sleep timer.
 *
 * When [anchorBoundsInWindow] is provided, blooms smoothly directly from its trigger button inside
 * [LocalLiquidGlassMenuOverlay] with live AGSL optical glass refraction.
 */
@Composable
fun LiquidGlassDropdownMenuCard(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchorBoundsInWindow: Rect? = null,
    alignment: Alignment = Alignment.Center,
    minWidth: Dp = 248.dp,
    maxWidth: Dp = 328.dp,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val host = LocalLiquidGlassMenuOverlay.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.show(
                LiquidGlassMenuOverlayEntry(
                    token = token,
                    anchorBoundsInWindow = anchorBoundsInWindow,
                    minWidth = minWidth,
                    maxWidth = maxWidth,
                    maxHeight = if (anchorBoundsInWindow != null) 480.dp else 600.dp,
                    alignment = alignment,
                    dimBackdrop = anchorBoundsInWindow == null,
                    shape = shape,
                    cornerRadius = if (anchorBoundsInWindow != null) 18.dp else 22.dp,
                    onDismissRequest = onDismissRequest,
                    content = content
                )
            )
        }
        DisposableEffect(host) {
            onDispose {
                host.dismiss(token)
            }
        }
        return
    }

    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ApplyLiquidGlassWindowBlur(
            enabled = liquidGlass,
            isDark = isDark,
            blurRadiusPx = 44,
            dimAmount = if (isDark) 0.50f else 0.34f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            contentAlignment = alignment
        ) {
            Column(
                modifier = modifier
                    .widthIn(min = minWidth, max = maxWidth)
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (liquidGlass) 18.dp else 10.dp,
                        shape = shape,
                        clip = false
                    )
                    .clip(shape)
                    .background(
                        if (liquidGlass) LiquidGlassStyle.menuFill(cs, isDark) else cs.surfaceContainerHigh
                    )
                    .then(
                        if (liquidGlass) {
                            Modifier
                                .liquidGlassSheen(isDark = isDark, strength = 0.72f)
                                .border(
                                    border = LiquidGlassStyle.rimBorder(
                                        isDark = isDark,
                                        width = 1.dp,
                                        strength = 0.90f
                                    ),
                                    shape = shape
                                )
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { /* consume clicks inside dropdown card */ }
                    ),
                content = content
            )
        }
    }
}

/**
 * Reusable Liquid Glass pill action button matching Apple Music iOS 26 optical glass with
 * subtle elastic spring press/release.
 *
 * When [primary] is true, renders the brighter luminous clear-glass CTA variant (with crisp specular
 * rim and bold white text/icon) so primary actions like Play, Stories, and dialog confirmations stand
 * out cleanly while staying see-through.
 */
@Composable
fun LiquidGlassActionPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    primary: Boolean = false,
    forceDarkGlass: Boolean = false,
    backdrop: LiquidGlassBackdropState? = null,
    underlayBackdrop: LiquidGlassBackdropState? = null,
    tier: LiquidGlassTier = if (primary) LiquidGlassTier.PRIMARY_LUMINOUS else LiquidGlassTier.CLEAR_FLOATING,
    height: Dp = 44.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    contentColor: Color = when {
        primary -> if (LocalLiquidGlassEnabled.current) Color.White else MaterialTheme.colorScheme.onPrimary
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    },
    content: @Composable RowScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current || forceDarkGlass
    val liquidGlass = LocalLiquidGlassEnabled.current
    val reducedMotion = LocalReducedMotion.current
    val effectiveBackdrop = backdrop ?: LocalLiquidGlassOverlayBackdrop.current
    val interactionSource = remember { MutableInteractionSource() }
    val touchState = rememberLiquidGlassTouchState()
    val elasticScaleX by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lg_pill_scale_x"
    )
    val elasticScaleY by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.945f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lg_pill_scale_y"
    )
    val pillShape = CircleShape
    val cornerRad = height * 0.5f

    val fill = when {
        liquidGlass && primary -> LiquidGlassStyle.primaryButtonFill(isDark)
        liquidGlass && selected -> LiquidGlassStyle.chipFill(cs, isDark, selected = true)
        liquidGlass -> LiquidGlassStyle.floatingCornerButtonFill(cs, isDark)
        primary -> cs.primary
        selected -> cs.secondaryContainer
        else -> cs.surfaceContainerHigh
    }
    val tint = when {
        primary -> LiquidGlassStyle.primaryOpticalTint(isDark)
        selected -> lerp(LiquidGlassStyle.floatingOpticalTint(cs, isDark), cs.primary, 0.24f)
        else -> LiquidGlassStyle.floatingOpticalTint(cs, isDark)
    }

    Row(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = elasticScaleX
                scaleY = elasticScaleY
            }
            .liquidGlassTouchObserver(touchState, enabled = enabled && liquidGlass)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = pillShape,
                        fillColor = fill,
                        isDark = isDark,
                        borderWidth = if (primary) 1.1.dp else 0.9.dp,
                        strength = when {
                            primary -> 1.18f
                            selected -> 1.15f
                            else -> 1.0f
                        },
                        backdrop = effectiveBackdrop,
                        underlayBackdrop = underlayBackdrop,
                        tier = tier,
                        cornerRadius = cornerRad,
                        tintColor = tint
                    )
                } else {
                    Modifier
                        .clip(pillShape)
                        .background(fill, pillShape)
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.45f)) {
            content()
        }
    }
}

/**
 * Reusable circular Liquid Glass icon button matching Apple Music iOS 26 optical glass with
 * subtle elastic spring press/release.
 */
@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    enabled: Boolean = true,
    selected: Boolean = false,
    forceDarkGlass: Boolean = false,
    backdrop: LiquidGlassBackdropState? = null,
    underlayBackdrop: LiquidGlassBackdropState? = null,
    tier: LiquidGlassTier = LiquidGlassTier.CLEAR_FLOATING,
    contentColor: Color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    content: @Composable BoxScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current || forceDarkGlass
    val liquidGlass = LocalLiquidGlassEnabled.current
    val effectiveBackdrop = backdrop ?: LocalLiquidGlassOverlayBackdrop.current
    val interactionSource = remember { MutableInteractionSource() }
    val fill = when {
        liquidGlass && forceDarkGlass && selected -> Color.White.copy(alpha = 0.20f)
        liquidGlass && forceDarkGlass -> Color.White.copy(alpha = 0.14f)
        liquidGlass && selected -> LiquidGlassStyle.chipFill(cs, isDark, selected = true)
        liquidGlass -> LiquidGlassStyle.floatingCornerButtonFill(cs, isDark)
        forceDarkGlass && selected -> Color.White.copy(alpha = 0.18f)
        forceDarkGlass -> Color.White.copy(alpha = 0.12f)
        selected -> cs.secondaryContainer
        else -> cs.surfaceContainerHigh
    }
    val nonGlassBorderColor = when {
        forceDarkGlass && selected -> Color.White.copy(alpha = 0.28f)
        forceDarkGlass -> Color.White.copy(alpha = 0.20f)
        else -> null
    }
    val tint = when {
        forceDarkGlass -> Color(0xFF141822)
        selected -> lerp(LiquidGlassStyle.floatingOpticalTint(cs, isDark), cs.primary, 0.24f)
        else -> LiquidGlassStyle.floatingOpticalTint(cs, isDark)
    }

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = CircleShape,
                        fillColor = fill,
                        isDark = isDark,
                        borderWidth = 0.9.dp,
                        strength = if (selected) 1.15f else 1.0f,
                        backdrop = effectiveBackdrop,
                        underlayBackdrop = underlayBackdrop,
                        tier = tier,
                        cornerRadius = size * 0.5f,
                        tintColor = tint
                    )
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(fill, CircleShape)
                        .then(
                            if (nonGlassBorderColor != null) {
                                Modifier.border(0.75.dp, nonGlassBorderColor, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.45f)) {
            content()
        }
    }
}

/**
 * Applies a subtle GPU alpha fade-out mask along the trailing edge (and leading edge once scrolled)
 * of a horizontally scrollable row so filter chips never hard-clip against the screen edge.
 */
fun Modifier.horizontalEdgeFade(
    scrollState: ScrollState,
    fadeWidth: Dp = 24.dp
): Modifier = this
    .graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    .drawWithContent {
        drawContent()
        val w = size.width
        val maxScroll = scrollState.maxValue
        if (w > 2f && maxScroll > 0) {
            val maxFadePx = fadeWidth.toPx().coerceAtMost(w * 0.28f)
            val scrollVal = scrollState.value.coerceIn(0, maxScroll)
            val leftFadePx = scrollVal.toFloat().coerceAtMost(maxFadePx)
            val rightFadePx = (maxScroll - scrollVal).toFloat().coerceAtMost(maxFadePx)
            if (leftFadePx > 0.5f || rightFadePx > 0.5f) {
                val leftFrac = (leftFadePx / w).coerceIn(0f, 0.45f)
                val rightStartFrac = (1f - rightFadePx / w).coerceIn(leftFrac, 1f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to if (leftFadePx > 0.5f) Color.Transparent else Color.Black,
                        leftFrac to Color.Black,
                        rightStartFrac to Color.Black,
                        1.0f to if (rightFadePx > 0.5f) Color.Transparent else Color.Black
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }
    }

/**
 * In-window localized Liquid Glass overflow menu anchored below top-right 3-dot buttons.
 *
 * Samples the live in-window [backdrop] strictly inside the rounded menu card bounds via
 * [liquidGlassPill], eliminating separate-window unblurred flashes on open and lingering
 * full-screen blur on close.
 */
@Composable
fun LiquidGlassInWindowOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    backdrop: LiquidGlassBackdropState?,
    modifier: Modifier = Modifier,
    topPadding: Dp = 60.dp,
    endPadding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val menuShape = RoundedCornerShape(18.dp)
    val openProgress = remember { Animatable(0f) }
    var keepMounted by remember { mutableStateOf(expanded) }

    LaunchedEffect(expanded) {
        if (expanded) {
            keepMounted = true
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 260f
                )
            )
        } else if (keepMounted) {
            openProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(215, easing = FastOutSlowInEasing)
            )
            keepMounted = false
        }
    }

    if (!keepMounted) return

    if (expanded) {
        BackHandler(onBack = onDismissRequest)
    }

    val p = openProgress.value
    val pClamped = p.coerceIn(0f, 1f)
    val overflowLayerBlock: GraphicsLayerScope.() -> Unit = {
        val safeP = p.coerceAtLeast(0f)
        val scale = 0.34f + 0.66f * safeP
        scaleX = scale
        scaleY = scale
        alpha = (safeP / 0.52f).coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(0.92f, 0.04f)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    )
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = topPadding, end = endPadding)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 272.dp)
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = menuShape,
                                fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                isDark = isDark,
                                backdrop = backdrop,
                                tier = LiquidGlassTier.ELEVATED_READABLE,
                                cornerRadius = 18.dp,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                layerBlock = overflowLayerBlock
                            )
                        } else {
                            Modifier
                                .graphicsLayer(overflowLayerBlock)
                                .shadow(
                                    elevation = 8.dp * pClamped,
                                    shape = menuShape,
                                    clip = false
                                )
                                .clip(menuShape)
                                .background(cs.surfaceContainerHigh)
                        }
                    )
                    .padding(vertical = 6.dp),
                content = content
            )
        }
    }
}

/**
 * Context-aware persistent circular container for top-left Back and top-right 3-dot buttons
 * when Liquid Glass is OFF:
 * - Over dark full-bleed cover headers ([overDarkMedia] = true): translucent dark circle with
 *   a subtle white hairline border, staying visible while scrolling.
 * - On standard screens ([overDarkMedia] = false): theme-matched [ColorScheme.surfaceContainerHigh]
 *   circle with a subtle hairline border.
 */
@Composable
fun Modifier.standardTopCornerCircle(
    overDarkMedia: Boolean = false
): Modifier {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val fillColor = if (overDarkMedia) Color.Black.copy(alpha = 0.44f) else cs.surfaceContainerHigh
    val borderColor = when {
        overDarkMedia -> Color.White.copy(alpha = 0.16f)
        isDark -> Color.White.copy(alpha = 0.12f)
        else -> cs.outlineVariant.copy(alpha = 0.45f)
    }
    return this
        .clip(CircleShape)
        .background(fillColor, CircleShape)
        .border(0.75.dp, borderColor, CircleShape)
}

/**
 * Authentic Kyant0 `LiquidToggle` switch for Settings & Equalizer screens.
 * Delegates to [KyantLiquidToggle] when Liquid Glass is enabled, or standard Material 3 Switch when off.
 */
@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    KyantLiquidToggle(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled
    )
}

