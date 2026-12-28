package com.amil.treblewave.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.amil.treblewave.ui.motion.pressScale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Global toggle for TrebleWave's Liquid Glass UI/UX styling across floating chrome,
 * navigation bars, mini-player pill, chips, cards, menus, dialogs, and player controls.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

/**
 * Global toggle for the scroll-behind progressive vertical blur Top App Bar.
 */
val LocalProgressiveBlurTopBarEnabled = compositionLocalOf { true }

/**
 * Tracks whether the full-screen Now Playing player sheet is currently expanded so underlying
 * screens disable their own BackHandlers and Back gestures ALWAYS close Now Playing first.
 */
val LocalIsNowPlayingExpanded = compositionLocalOf { false }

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
 * Holds a live GPU-recorded [GraphicsLayer] of the underlying screen content and its window
 * origin so floating Liquid Glass chrome can refract, disperse, and illuminate the real pixels
 * directly behind it at 60/120Hz with zero CPU bitmap readbacks.
 */
@Stable
class LiquidGlassBackdropState(
    val layer: GraphicsLayer
) {
    var originInWindow: Offset by mutableStateOf(Offset.Zero)
    var hasRecordedContent: Boolean by mutableStateOf(false)
    var isRecording: Boolean = false
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Records the decorated content (typically the root navigation viewport) into [state] when
 * [enabled] is true so floating Liquid Glass pills above it can optically refract the live scene.
 */
fun Modifier.captureLiquidGlassBackdrop(
    state: LiquidGlassBackdropState,
    enabled: Boolean
): Modifier {
    if (!enabled) return this
    return this
        .onGloballyPositioned { coords ->
            state.originInWindow = coords.positionInWindow()
        }
        .drawWithContent {
            if (size.width >= 1f && size.height >= 1f) {
                state.isRecording = true
                try {
                    state.layer.record {
                        this@drawWithContent.drawContent()
                    }
                } finally {
                    state.isRecording = false
                }
                state.hasRecordedContent = true
                drawLayer(state.layer)
            } else {
                drawContent()
            }
        }
}

/**
 * AGSL shader simulating physical curved optical glass over a live backdrop:
 * - Analytical rounded-capsule SDF + smooth outward normal
 * - Convex meniscus bezel refraction (Snell's law edge bending)
 * - Subtle prismatic RGB chromatic dispersion along the curved rim
 * - Adaptive vibrancy boost so underlying artwork colors glow through the glass
 * - Directional studio specular rim highlight + soft inner bevel illumination
 */
private const val LIQUID_GLASS_SURFACE_AGSL = """
uniform shader content;
uniform float2 size;
uniform float cornerRadius;
uniform float bezelWidth;
uniform float refractionPx;
uniform float dispersionPx;
uniform float isDark;
uniform float3 tintColor;
uniform float tintAlpha;
uniform float vibrancy;
uniform float strength;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 safeSize = max(size, float2(2.0));
    float2 halfSize = safeSize * 0.5;
    float2 p = fragCoord - halfSize;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));

    float sdf = sdRoundedBox(p, halfSize, r);

    // Smooth central-difference outward normal (zero corner seam artifacts)
    float eps = 1.25;
    float gx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
    float gy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
    float2 grad = float2(gx, gy);
    float gLen = length(grad);
    float2 n = (gLen > 0.0001) ? (grad / gLen) : float2(0.0, -1.0);

    // Distance inward from outer glass rim
    float edgeDist = max(-sdf, 0.0);
    float bw = max(bezelWidth, 1.0);
    float u = clamp(1.0 - edgeDist / bw, 0.0, 1.0);

    // Convex spherical dome slope: steep optical bending along curved bezel, clear window inside
    float u2 = u * u;
    float domeFactor = u2 * (3.0 - 2.0 * u);
    float lensSlope = u / sqrt(max(1.0 - u2 * 0.86, 0.10));

    // Inward meniscus refraction pulls adjacent pixels around the curved rim
    float2 refractVec = -n * (refractionPx * lensSlope * 0.52 * strength);
    float2 chromaVec = -n * (dispersionPx * domeFactor * strength);

    float2 minPt = float2(0.5);
    float2 maxPt = safeSize - float2(0.5);

    float2 posR = clamp(fragCoord + refractVec + chromaVec, minPt, maxPt);
    float2 posG = clamp(fragCoord + refractVec,             minPt, maxPt);
    float2 posB = clamp(fragCoord + refractVec - chromaVec, minPt, maxPt);

    half4 sR = content.eval(posR);
    half4 sG = content.eval(posG);
    half4 sB = content.eval(posB);
    float3 rgb = float3(sR.r, sG.g, sB.b);

    // Vibrancy boost so colorful album art blooms vividly through the liquid glass
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    float3 vivid = clamp(mix(float3(luma), rgb, mix(1.0, vibrancy, strength)), 0.0, 1.0);

    // Adaptive optical body tint (clearer than frosted glass, higher legibility)
    float bodyTint = tintAlpha * strength;
    float3 body = mix(vivid, tintColor, bodyTint);

    // Subtle internal glass thickness shading near the outer curve (ultra-light in Light mode so edges stay airy)
    float edgeShadow = smoothstep(bw * 0.9, 0.0, edgeDist) * (1.0 - smoothstep(bw * 0.22, 0.0, edgeDist));
    float shadowFactor = mix(0.008, 0.14, isDark) * edgeShadow * strength;
    body = clamp(body - float3(shadowFactor), 0.0, 1.0);

    // Directional studio specular highlights along the curved glass rim
    float topLeftLight = clamp(dot(n, normalize(float2(-0.42, -0.91))), 0.0, 1.0);
    float bottomRightBounce = clamp(dot(n, normalize(float2(0.42, 0.91))), 0.0, 1.0);
    float rimMask = smoothstep(3.4, 0.0, edgeDist);
    float bevelGlowMask = smoothstep(bw * 0.45, 0.0, edgeDist);

    float rimSpec = (pow(topLeftLight, 1.45) * 0.90 + pow(bottomRightBounce, 1.9) * 0.48 + 0.16);
    float rimLight = mix(0.86, 0.40, isDark) * rimSpec * rimMask * strength;
    float innerBevel = mix(0.24, 0.10, isDark) * (topLeftLight * 0.72 + bottomRightBounce * 0.28) * bevelGlowMask * strength;

    // Faint prismatic caustic glint right on the rim corners
    float cornerHighlight = pow(u, 3.0) * (topLeftLight + bottomRightBounce) * 0.12 * strength;
    float3 causticTint = float3(cornerHighlight * 1.10, cornerHighlight * 0.98, cornerHighlight * 1.15);

    float3 outRgb = clamp(body + float3(rimLight + innerBevel) + causticTint, 0.0, 1.0);
    return half4(outRgb, 1.0);
}
"""

/**
 * AGSL shader for the interactive Liquid Glass active tab lens capsule:
 * - Razor-sharp, 100% readable icon & label inside the center window (zero vertical smearing!)
 * - Crisp, delicate curved glass rim with subtle specular highlight at rest
 * - Tasteful optical rim bending & subtle chromatic edge glint ONLY along the outer bevel
 *   while sliding/dragging across tabs (`interactionBoost`)
 */
private const val LIQUID_GLASS_LENS_DROPLET_AGSL = """
uniform shader content;
uniform float2 size;
uniform float cornerRadius;
uniform float bezelWidth;
uniform float refractionPx;
uniform float dispersionPx;
uniform float magnification;
uniform float isDark;
uniform float interactionBoost;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 safeSize = max(size, float2(2.0));
    float2 halfSize = safeSize * 0.5;
    float2 p = fragCoord - halfSize;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));

    float sdf = sdRoundedBox(p, halfSize, r);

    float eps = 1.25;
    float gx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
    float gy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
    float2 grad = float2(gx, gy);
    float gLen = length(grad);
    float2 n = (gLen > 0.0001) ? (grad / gLen) : float2(0.0, -1.0);

    float edgeDist = max(-sdf, 0.0);
    float bw = max(bezelWidth, 1.0);
    // Keep distortion strictly on the outer curved rim; center stays optically flat & razor-sharp
    float u = clamp(1.0 - edgeDist / bw, 0.0, 1.0);
    float rimCurve = u * u * u;

    // Gentle magnification only during active glide/drag
    float effMag = mix(1.0, max(magnification, 1.0), interactionBoost);
    float2 zoomCoord = halfSize + p / effMag;

    // Refined refraction: near-zero at rest so text/icons stay crystal clear; smooth optical bend on drag
    float activeRefract = refractionPx * (0.14 + 0.86 * interactionBoost);
    float2 refractVec = -n * (activeRefract * rimCurve * 0.55);

    // Delicate chromatic edge sheen only at the extreme rim (never bleeds across letters)
    float activeDisp = dispersionPx * (0.12 + 0.88 * interactionBoost);
    float2 chromaVec = -n * (activeDisp * rimCurve * u);

    float2 minPt = float2(0.5);
    float2 maxPt = safeSize - float2(0.5);

    float2 posR = clamp(zoomCoord + refractVec + chromaVec, minPt, maxPt);
    float2 posG = clamp(zoomCoord + refractVec,             minPt, maxPt);
    float2 posB = clamp(zoomCoord + refractVec - chromaVec, minPt, maxPt);

    half4 sR = content.eval(posR);
    half4 sG = content.eval(posG);
    half4 sB = content.eval(posB);

    float3 rgb = float3(sR.r, sG.g, sB.b);
    float alpha = max(sG.a, max(sR.a, sB.a));

    // Crystal-clear glass lens highlight so the selected white icon/label stays bright white (never dimmed to gray)
    float3 glassTint = mix(float3(1.0, 1.0, 1.0), float3(0.88, 0.92, 1.0), isDark);
    float centerTintAlpha = mix(0.24, 0.08, isDark) * (1.0 - interactionBoost * 0.25);
    rgb = mix(rgb, glassTint, centerTintAlpha);

    // Crisp studio specular rim highlight along top-left & subtle bottom-right bounce
    float topLight = clamp(dot(n, normalize(float2(-0.35, -0.94))), 0.0, 1.0);
    float bottomBounce = clamp(dot(n, normalize(float2(0.35, 0.94))), 0.0, 1.0);
    float rimMask = smoothstep(2.8, 0.0, edgeDist);
    float innerSheen = smoothstep(bw * 0.65, 0.0, edgeDist);

    float rimSpec = pow(topLight, 1.4) * 0.90 + pow(bottomBounce, 1.8) * 0.50 + 0.16;
    float rimGlow = mix(0.86, 0.44, isDark) * rimSpec * rimMask;
    float domeGlow = mix(0.18, 0.09, isDark) * (topLight * 0.70 + bottomBounce * 0.30) * innerSheen;

    float3 finalRgb = clamp(rgb + float3(rimGlow + domeGlow), 0.0, 1.0);
    return half4(finalRgb, max(alpha, 0.94));
}
"""

/**
 * Optical Liquid Glass styling tokens & helpers across the entire app (bars, menus, dropdowns,
 * search bars, top-corner floating buttons, chips, cards, and dialogs).
 */
object LiquidGlassStyle {

    fun floatingBarFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF0C0E14), 0.58f).copy(alpha = 0.72f)
        } else {
            Color.White.copy(alpha = 0.80f)
        }
    }

    fun floatingOpticalTint(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF0A0C12), 0.70f)
        } else {
            lerp(Color.White, cs.primaryContainer, 0.06f)
        }
    }

    fun floatingCornerButtonFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            Color(0xFF141720).copy(alpha = 0.68f)
        } else {
            Color.White.copy(alpha = 0.84f)
        }
    }

    fun menuFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF10131B), 0.56f).copy(alpha = 0.92f)
        } else {
            Color.White.copy(alpha = 0.93f)
        }
    }

    fun sheetFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF10131B), 0.56f).copy(alpha = 0.93f)
        } else {
            Color.White.copy(alpha = 0.95f)
        }
    }

    fun cardFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF161922), 0.34f).copy(alpha = 0.66f)
        } else {
            Color.White.copy(alpha = 0.94f)
        }
    }

    fun dialogFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF11141C), 0.54f).copy(alpha = 0.93f)
        } else {
            Color.White.copy(alpha = 0.96f)
        }
    }

    fun chipFill(cs: ColorScheme, isDark: Boolean, selected: Boolean): Color {
        return when {
            selected && isDark -> lerp(cs.secondaryContainer, Color.White, 0.16f).copy(alpha = 0.68f)
            selected -> lerp(cs.secondaryContainer, Color.White, 0.22f).copy(alpha = 0.86f)
            isDark -> cs.surfaceContainerHigh.copy(alpha = 0.54f)
            else -> Color.White.copy(alpha = 0.84f)
        }
    }

    fun activeNavLensBrush(cs: ColorScheme, isDark: Boolean): Brush {
        return if (isDark) {
            val base = lerp(Color(0xFF141822), cs.secondaryContainer, 0.44f)
            Brush.verticalGradient(
                0.0f to lerp(base, Color.White, 0.16f).copy(alpha = 0.60f),
                0.50f to base.copy(alpha = 0.46f),
                1.0f to lerp(base, Color.White, 0.08f).copy(alpha = 0.52f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.88f),
                0.50f to Color.White.copy(alpha = 0.68f),
                1.0f to Color.White.copy(alpha = 0.78f)
            )
        }
    }

    fun playerGlassControlFill(isDarkBackdrop: Boolean, selected: Boolean = false): Color {
        return when {
            isDarkBackdrop && selected -> Color.White.copy(alpha = 0.28f)
            isDarkBackdrop -> Color.White.copy(alpha = 0.15f)
            selected -> Color.Black.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.72f)
        }
    }

    fun rimBrush(isDark: Boolean, strength: Float = 1f): Brush {
        val s = strength.coerceIn(0f, 1.4f)
        return if (isDark) {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (0.38f * s).coerceAtMost(0.72f)),
                    0.35f to Color.White.copy(alpha = (0.14f * s).coerceAtMost(0.36f)),
                    0.72f to Color.White.copy(alpha = (0.08f * s).coerceAtMost(0.26f)),
                    1.0f to Color.White.copy(alpha = (0.24f * s).coerceAtMost(0.50f))
                )
            )
        } else {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (0.96f * s).coerceAtMost(0.99f)),
                    0.45f to Color.White.copy(alpha = (0.68f * s).coerceAtMost(0.84f)),
                    0.82f to Color(0xFFBCC4D4).copy(alpha = (0.34f * s).coerceAtMost(0.48f)),
                    1.0f to Color.White.copy(alpha = (0.86f * s).coerceAtMost(0.94f))
                )
            )
        }
    }

    fun rimBorder(isDark: Boolean, width: Dp = 1.dp, strength: Float = 1f): BorderStroke {
        return BorderStroke(width = width, brush = rimBrush(isDark = isDark, strength = strength))
    }

    fun sheenBrush(isDark: Boolean, strength: Float = 1f): Brush {
        val s = strength.coerceIn(0f, 1.4f)
        return if (isDark) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.16f * s).coerceAtMost(0.32f)),
                0.26f to Color.White.copy(alpha = (0.03f * s).coerceAtMost(0.10f)),
                0.76f to Color.Transparent,
                1.0f to Color.White.copy(alpha = (0.07f * s).coerceAtMost(0.16f))
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.48f * s).coerceAtMost(0.68f)),
                0.32f to Color.White.copy(alpha = (0.12f * s).coerceAtMost(0.22f)),
                0.78f to Color.Transparent,
                1.0f to Color.White.copy(alpha = (0.20f * s).coerceAtMost(0.34f))
            )
        }
    }
}

/**
 * Draws a real-time optical Liquid Glass surface sampling the live [LiquidGlassBackdropState]
 * directly behind this composable and passing it through:
 * - Subtle optical diffusion blur (`RenderEffect.createBlurEffect`)
 * - Physical SDF rounded-capsule refraction, chromatic RGB dispersion, vibrancy, and
 *   directional specular rim highlights (`RuntimeShader` on Android 13+)
 *
 * Gracefully degrades to hardware backdrop blur on Android 12 and translucent specular sheen
 * on older versions.
 */
fun Modifier.liquidGlassBackdropSurface(
    backdrop: LiquidGlassBackdropState?,
    isDark: Boolean,
    tintColor: Color,
    cornerRadius: Dp,
    enabled: Boolean = true,
    strength: Float = 1f,
    blurRadius: Dp = if (isDark) 7.dp else 6.5.dp,
    bezelWidth: Dp = 18.dp,
    refractionAmount: Dp = 15.dp,
    dispersionAmount: Dp = 2.4.dp,
    tintAlpha: Float = if (isDark) 0.44f else 0.56f,
    vibrancy: Float = if (isDark) 1.18f else 1.14f,
    explicitOriginInWindow: Offset? = null
): Modifier = composed {
    if (!enabled || backdrop == null || strength <= 0.01f) {
        return@composed this
    }

    val density = LocalDensity.current
    val fallbackBackgroundColor = MaterialTheme.colorScheme.background
    val surfaceLayer = rememberGraphicsLayer()
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_SURFACE_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    var myOriginInWindow by remember { mutableStateOf(Offset.Zero) }

    val cornerPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }
    val bezelPx = with(density) { bezelWidth.toPx() }
    val refractionPx = with(density) { refractionAmount.toPx() }
    val dispersionPx = with(density) { dispersionAmount.toPx() }

    this
        .onGloballyPositioned { coords ->
            if (explicitOriginInWindow == null) {
                myOriginInWindow = coords.positionInWindow()
            }
        }
        .drawWithContent {
            val w = size.width
            val h = size.height
            if (backdrop.hasRecordedContent && !backdrop.isRecording && w >= 2f && h >= 2f && strength > 0.01f) {
                val origin = explicitOriginInWindow ?: myOriginInWindow
                val relX = origin.x - backdrop.originInWindow.x
                val relY = origin.y - backdrop.originInWindow.y

                surfaceLayer.record(
                    size = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
                ) {
                    // Paint solid page canvas underneath so transparent backdrop regions never sample as black
                    drawRect(color = fallbackBackgroundColor)
                    translate(left = -relX, top = -relY) {
                        drawLayer(backdrop.layer)
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
                    applySurfaceLiquidGlassEffect(
                        layer = surfaceLayer,
                        shader = runtimeShader,
                        width = w,
                        height = h,
                        cornerRadiusPx = cornerPx,
                        bezelWidthPx = bezelPx,
                        refractionPx = refractionPx,
                        dispersionPx = dispersionPx,
                        blurRadiusPx = blurPx * strength,
                        isDark = isDark,
                        tintColor = tintColor,
                        tintAlpha = tintAlpha,
                        vibrancy = vibrancy,
                        strength = strength
                    )
                    drawLayer(surfaceLayer)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val effectiveBlur = (blurPx * 1.6f * strength).coerceAtLeast(0.5f)
                    surfaceLayer.renderEffect = RenderEffect.createBlurEffect(
                        effectiveBlur,
                        effectiveBlur,
                        Shader.TileMode.CLAMP
                    ).asComposeRenderEffect()
                    drawLayer(surfaceLayer)
                    drawRect(color = tintColor.copy(alpha = (tintAlpha * 1.3f * strength).coerceIn(0f, 0.85f)))
                }
            }
            drawContent()
        }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun applySurfaceLiquidGlassEffect(
    layer: GraphicsLayer,
    shader: RuntimeShader,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    bezelWidthPx: Float,
    refractionPx: Float,
    dispersionPx: Float,
    blurRadiusPx: Float,
    isDark: Boolean,
    tintColor: Color,
    tintAlpha: Float,
    vibrancy: Float,
    strength: Float
) {
    shader.setFloatUniform("size", width, height)
    shader.setFloatUniform("cornerRadius", cornerRadiusPx)
    shader.setFloatUniform("bezelWidth", bezelWidthPx)
    shader.setFloatUniform("refractionPx", refractionPx)
    shader.setFloatUniform("dispersionPx", dispersionPx)
    shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
    shader.setFloatUniform("tintColor", tintColor.red, tintColor.green, tintColor.blue)
    shader.setFloatUniform("tintAlpha", tintAlpha)
    shader.setFloatUniform("vibrancy", vibrancy)
    shader.setFloatUniform("strength", strength)

    val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    val finalEffect = if (blurRadiusPx > 0.5f) {
        val blurEffect = RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.CLAMP
        )
        // Chain order: blurEffect runs FIRST (inner), shaderEffect runs SECOND (outer)
        // so refraction & specular rim highlights stay razor-sharp!
        RenderEffect.createChainEffect(shaderEffect, blurEffect)
    } else {
        shaderEffect
    }
    layer.renderEffect = finalEffect.asComposeRenderEffect()
}

/**
 * Interactive magnifying & refracting Liquid Glass lens droplet modifier.
 * Samples [sourceLayer] (for example, the bottom navigation bar's icon & label layer) at
 * `(offsetInSourceX, offsetInSourceY)` and renders a crystal-clear optical glass capsule
 * with refined outer-bezel refraction during drags/glides.
 */
fun Modifier.liquidGlassLensDroplet(
    sourceLayer: GraphicsLayer,
    offsetInSourceX: Float,
    offsetInSourceY: Float,
    isDark: Boolean,
    interactionBoost: Float = 0f,
    bezelWidth: Dp = 8.dp,
    refractionAmount: Dp = 8.dp,
    dispersionAmount: Dp = 1.6.dp,
    magnification: Float = 1.04f
): Modifier = composed {
    val density = LocalDensity.current
    val lensLayer = rememberGraphicsLayer()
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_LENS_DROPLET_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val bezelPx = with(density) { bezelWidth.toPx() }
    val refractionPx = with(density) { refractionAmount.toPx() }
    val dispersionPx = with(density) { dispersionAmount.toPx() }

    this.drawWithContent {
        val w = size.width
        val h = size.height
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null && w >= 2f && h >= 2f) {
            lensLayer.record(
                size = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
            ) {
                translate(left = -offsetInSourceX, top = -offsetInSourceY) {
                    drawLayer(sourceLayer)
                }
            }
            applyLensDropletEffect(
                layer = lensLayer,
                shader = runtimeShader,
                width = w,
                height = h,
                cornerRadiusPx = h * 0.5f,
                bezelWidthPx = bezelPx,
                refractionPx = refractionPx,
                dispersionPx = dispersionPx,
                magnification = magnification,
                isDark = isDark,
                interactionBoost = interactionBoost.coerceIn(0f, 1f)
            )
            drawLayer(lensLayer)
        }
        drawContent()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun applyLensDropletEffect(
    layer: GraphicsLayer,
    shader: RuntimeShader,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    bezelWidthPx: Float,
    refractionPx: Float,
    dispersionPx: Float,
    magnification: Float,
    isDark: Boolean,
    interactionBoost: Float
) {
    shader.setFloatUniform("size", width, height)
    shader.setFloatUniform("cornerRadius", cornerRadiusPx)
    shader.setFloatUniform("bezelWidth", bezelWidthPx)
    shader.setFloatUniform("refractionPx", refractionPx)
    shader.setFloatUniform("dispersionPx", dispersionPx)
    shader.setFloatUniform("magnification", magnification)
    shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
    shader.setFloatUniform("interactionBoost", interactionBoost)
    layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
        .asComposeRenderEffect()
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
        val topHighlightAlpha = (if (isDark) 0.24f else 0.62f) * strength.coerceIn(0f, 1f)
        drawLine(
            brush = Brush.horizontalGradient(
                0.0f to Color.Transparent,
                0.18f to Color.White.copy(alpha = topHighlightAlpha),
                0.82f to Color.White.copy(alpha = topHighlightAlpha),
                1.0f to Color.Transparent
            ),
            start = Offset(0f, 0.75f),
            end = Offset(size.width, 0.75f),
            strokeWidth = 1.5f
        )
    }
}

/**
 * Full Liquid Glass modifier for pill controls, buttons, search bars, and floating containers.
 * When [backdrop] is provided on API 31+, uses live GPU optical backdrop refraction; otherwise
 * applies clean translucent glass fill + specular sheen + directional rim border.
 */
@Composable
fun Modifier.liquidGlassPill(
    shape: Shape,
    fillColor: Color,
    isDark: Boolean,
    borderWidth: Dp = 1.dp,
    strength: Float = 1f,
    backdrop: LiquidGlassBackdropState? = null,
    cornerRadius: Dp = 24.dp,
    tintColor: Color = fillColor.copy(alpha = 1f),
    explicitOriginInWindow: Offset? = null
): Modifier {
    val useOptical = backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return if (useOptical) {
        this
            .clip(shape)
            .liquidGlassBackdropSurface(
                backdrop = backdrop,
                isDark = isDark,
                tintColor = tintColor,
                cornerRadius = cornerRadius,
                enabled = true,
                strength = strength,
                blurRadius = if (isDark) 6.dp else 6.5.dp,
                bezelWidth = 12.dp,
                refractionAmount = 10.dp,
                dispersionAmount = 1.6.dp,
                tintAlpha = if (isDark) 0.44f else 0.56f,
                vibrancy = if (isDark) 1.16f else 1.12f,
                explicitOriginInWindow = explicitOriginInWindow
            )
            .border(LiquidGlassStyle.rimBorder(isDark = isDark, width = borderWidth, strength = strength), shape)
    } else {
        this
            .clip(shape)
            .background(fillColor, shape)
            .liquidGlassSheen(isDark = isDark, strength = strength)
            .border(LiquidGlassStyle.rimBorder(isDark = isDark, width = borderWidth, strength = strength), shape)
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
    var overlayOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    val heavyBlurPx = with(density) { blurRadius.toPx() } * clampedStrength
    val softBlurPx = (heavyBlurPx * 0.44f).coerceAtLeast(0f)
    val extraFadePx = with(density) { extraFadeHeight.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                overlayOriginInWindow = coords.positionInWindow()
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

                            if (canUseBackdropBlur && backdrop != null && backdrop.hasRecordedContent && !backdrop.isRecording) {
                                val relX = overlayOriginInWindow.x - backdrop.originInWindow.x
                                val relY = overlayOriginInWindow.y - backdrop.originInWindow.y
                                val layerSize = IntSize(
                                    w.roundToInt().coerceAtLeast(1),
                                    h.roundToInt().coerceAtLeast(1)
                                )
                                // Pass 1: Soft base blur using screen's true background color so zero sharp pixels bleed through
                                softBlurLayer.record(size = layerSize) {
                                    drawRect(color = solidBackgroundColor)
                                    translate(left = -relX, top = -relY) {
                                        drawLayer(backdrop.layer)
                                    }
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && softBlurPx > 0.5f) {
                                    softBlurLayer.renderEffect = RenderEffect.createBlurEffect(
                                        softBlurPx,
                                        softBlurPx,
                                        Shader.TileMode.CLAMP
                                    ).asComposeRenderEffect()
                                } else {
                                    softBlurLayer.renderEffect = null
                                }
                                drawContext.canvas.saveLayer(
                                    androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                                    androidx.compose.ui.graphics.Paint()
                                )
                                drawLayer(softBlurLayer)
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
                                    translate(left = -relX, top = -relY) {
                                        drawLayer(backdrop.layer)
                                    }
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && heavyBlurPx > 0.5f) {
                                    heavyBlurLayer.renderEffect = RenderEffect.createBlurEffect(
                                        heavyBlurPx,
                                        heavyBlurPx,
                                        Shader.TileMode.CLAMP
                                    ).asComposeRenderEffect()
                                } else {
                                    heavyBlurLayer.renderEffect = null
                                }
                                drawContext.canvas.saveLayer(
                                    androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                                    androidx.compose.ui.graphics.Paint()
                                )
                                drawLayer(heavyBlurLayer)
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
                } else {
                    Modifier.background(effectiveSolidColor.copy(alpha = clampedStrength))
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

        var cardOriginInWindow by remember(entry.token) { mutableStateOf<Offset?>(null) }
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
                    .onGloballyPositioned { coords ->
                        cardOriginInWindow = coords.positionInWindow()
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val safeP = p.coerceAtLeast(0f)
                            val scale = 0.86f + 0.14f * safeP
                            scaleX = scale
                            scaleY = scale
                            alpha = (safeP / 0.50f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin.Center
                        }
                        .shadow(
                            elevation = if (liquidGlass) (if (isDark) 20.dp else 12.dp) * pClamped else 12.dp * pClamped,
                            shape = shape,
                            clip = false,
                            ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                            spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                        )
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = shape,
                                    fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                    isDark = isDark,
                                    backdrop = backdrop,
                                    cornerRadius = entry.cornerRadius,
                                    tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                    explicitOriginInWindow = cardOriginInWindow
                                )
                            } else {
                                Modifier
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
                    CompositionLocalProvider(LocalContentColor provides cs.onSurface) {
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

        var hostOriginInWindow by remember { mutableStateOf(Offset.Zero) }
        var cardSize by remember(entry.token) { mutableStateOf(IntSize.Zero) }

        if (entry.isBottomSheet) {
            val sheetDragOffsetPx = remember(entry.token) { Animatable(0f) }
            var sheetHeightPx by remember(entry.token) { mutableFloatStateOf(with(density) { 360.dp.toPx() }) }
            var sheetOriginInWindow by remember(entry.token) { mutableStateOf<Offset?>(null) }
            val latestDismiss by rememberUpdatedState(entry.onDismissRequest)

            val dragFraction = (sheetDragOffsetPx.value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val scrimStrength = (pClamped * (1f - dragFraction)).coerceIn(0f, 1f)
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOriginInWindow = it.positionInWindow() }
                    .background(
                        Color.Black.copy(
                            alpha = (if (entry.dimBackdrop) {
                                if (isDark) 0.48f else 0.28f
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

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged {
                        if (it.height > 0) sheetHeightPx = it.height.toFloat()
                    }
                    .onGloballyPositioned { coords ->
                        sheetOriginInWindow = coords.positionInWindow()
                    }
                    .graphicsLayer {
                        val baseSlide = (1f - pClamped) * sheetHeightPx
                        translationY = (baseSlide + sheetDragOffsetPx.value).coerceAtLeast(0f)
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
                    .shadow(
                        elevation = if (liquidGlass) 20.dp * scrimStrength else 14.dp * scrimStrength,
                        shape = sheetShape,
                        clip = false,
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                    )
                    .then(
                        if (liquidGlass) {
                            val dynamicOrigin = sheetOriginInWindow?.let { base ->
                                val baseSlide = (1f - pClamped) * sheetHeightPx
                                Offset(base.x, base.y + (baseSlide + sheetDragOffsetPx.value).coerceAtLeast(0f))
                            }
                            Modifier.liquidGlassPill(
                                shape = sheetShape,
                                fillColor = LiquidGlassStyle.sheetFill(cs, isDark),
                                isDark = isDark,
                                backdrop = backdrop,
                                cornerRadius = 28.dp,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                explicitOriginInWindow = dynamicOrigin
                            )
                        } else {
                            Modifier
                                .clip(sheetShape)
                                .background(cs.surfaceContainerHigh)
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
                                    if (isDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.20f)
                                )
                        )
                    }
                    entry.content(this)
                }
            }
            return@BoxWithConstraints
        }

        // Transparent (or smoothly animated dimmed) tap-to-dismiss scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { hostOriginInWindow = it.positionInWindow() }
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
            val relLeft = anchor.left - hostOriginInWindow.x
            val relRight = anchor.right - hostOriginInWindow.x
            val relTop = anchor.top - hostOriginInWindow.y
            val relBottom = anchor.bottom - hostOriginInWindow.y

            val estimatedW = if (cardSize.width > 0) cardSize.width.toFloat() else with(density) { entry.minWidth.toPx() }
            val estimatedH = if (cardSize.height > 0) cardSize.height.toFloat() else with(density) { 220.dp.toPx() }

            // Align right edge when anchor is on right half (e.g. 3-dot buttons), left edge otherwise (e.g. Sort button)
            val preferRightAlign = (relLeft + relRight) * 0.5f > screenW * 0.52f
            val rawX = if (preferRightAlign) relRight - estimatedW else relLeft
            val clampedX = rawX.coerceIn(marginPx, (screenW - estimatedW - marginPx).coerceAtLeast(marginPx))

            // Open cleanly below anchor when space fits; flip above if near bottom edge
            val belowY = relBottom + anchorGapPx
            val aboveY = relTop - estimatedH - anchorGapPx
            val maxBottomY = screenH - navBottomPx - marginPx
            val minTopY = statusTopPx + marginPx
            val opensAbove = belowY + estimatedH > maxBottomY && aboveY >= minTopY
            val clampedY = when {
                !opensAbove && belowY + estimatedH <= maxBottomY -> belowY
                opensAbove -> aboveY
                else -> belowY.coerceIn(minTopY, (maxBottomY - estimatedH).coerceAtLeast(minTopY))
            }

            // Pivot right on the 3-dot / trigger corner so the glass menu blooms smoothly out of the button
            val anchorCenterX = (relLeft + relRight) * 0.5f
            val originX = if (estimatedW > 1f) {
                ((anchorCenterX - clampedX) / estimatedW).coerceIn(0.06f, 0.94f)
            } else {
                if (preferRightAlign) 0.92f else 0.08f
            }
            val originY = if (opensAbove) 0.96f else 0.04f
            val emergenceShiftPx = with(density) { 10.dp.toPx() }

            val exactCardOriginInWindow = Offset(
                x = hostOriginInWindow.x + clampedX,
                y = hostOriginInWindow.y + clampedY
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .onSizeChanged { cardSize = it }
                    .graphicsLayer {
                        val safeP = p.coerceAtLeast(0f)
                        scaleX = 0.28f + 0.72f * safeP
                        scaleY = 0.22f + 0.78f * safeP
                        alpha = (safeP / 0.52f).coerceIn(0f, 1f)
                        translationY = (1f - pClamped) * if (opensAbove) emergenceShiftPx else -emergenceShiftPx
                        transformOrigin = TransformOrigin(originX, originY)
                    }
                    .widthIn(min = entry.minWidth, max = entry.maxWidth)
                    .heightIn(max = entry.maxHeight)
                    .shadow(
                        elevation = if (liquidGlass) (if (isDark) 16.dp else 10.dp) * pClamped else 8.dp * pClamped,
                        shape = entry.shape,
                        clip = false,
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                    )
                    .then(
                        if (liquidGlass) {
                            Modifier.liquidGlassPill(
                                shape = entry.shape,
                                fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                isDark = isDark,
                                backdrop = backdrop,
                                cornerRadius = entry.cornerRadius,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                explicitOriginInWindow = exactCardOriginInWindow
                            )
                        } else {
                            Modifier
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
            var centeredCardOriginInWindow by remember(entry.token) { mutableStateOf<Offset?>(null) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = entry.alignment
            ) {
                // Measure unscaled slot coordinates outside the animated graphicsLayer
                Box(
                    modifier = Modifier
                        .widthIn(min = entry.minWidth, max = entry.maxWidth)
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            centeredCardOriginInWindow = coords.positionInWindow()
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val safeP = p.coerceAtLeast(0f)
                                val scale = 0.80f + 0.20f * safeP
                                scaleX = scale
                                scaleY = scale
                                alpha = (safeP / 0.55f).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin.Center
                            }
                            .shadow(
                                elevation = if (liquidGlass) (if (isDark) 18.dp else 10.dp) * pClamped else 10.dp * pClamped,
                                shape = entry.shape,
                                clip = false,
                                ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                                spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                            )
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = entry.shape,
                                        fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                        isDark = isDark,
                                        backdrop = backdrop,
                                        cornerRadius = entry.cornerRadius,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                        explicitOriginInWindow = centeredCardOriginInWindow
                                    )
                                } else {
                                    Modifier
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
 * Reusable Liquid Glass pill action button matching the top-corner back / 3-dot optical glass look
 * for secondary action buttons (Shuffle, Subscribe, Switch Account, Sign Out, Add Folder, etc.).
 * Solid white Play buttons intentionally stay opaque for primary CTA emphasis.
 */
@Composable
fun LiquidGlassActionPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    backdrop: LiquidGlassBackdropState? = null,
    height: Dp = 44.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    contentColor: Color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pillShape = CircleShape
    val cornerRad = height * 0.5f

    val fill = when {
        liquidGlass && selected -> LiquidGlassStyle.chipFill(cs, isDark, selected = true)
        liquidGlass -> LiquidGlassStyle.floatingCornerButtonFill(cs, isDark)
        selected -> cs.secondaryContainer
        else -> cs.surfaceContainerHigh
    }
    val tint = if (selected) lerp(LiquidGlassStyle.floatingOpticalTint(cs, isDark), cs.primary, 0.24f) else LiquidGlassStyle.floatingOpticalTint(cs, isDark)

    Row(
        modifier = modifier
            .height(height)
            .pressScale(interactionSource)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = pillShape,
                        fillColor = fill,
                        isDark = isDark,
                        borderWidth = 1.dp,
                        strength = if (selected) 1.15f else 0.95f,
                        backdrop = backdrop,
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
 * Reusable circular Liquid Glass icon button matching the top-corner back / 3-dot optical glass look
 * for circular action buttons (Edit, Download, Save, Shuffle icon, Radio icon, etc.).
 */
@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    enabled: Boolean = true,
    selected: Boolean = false,
    backdrop: LiquidGlassBackdropState? = null,
    contentColor: Color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    content: @Composable BoxScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val fill = when {
        liquidGlass && selected -> LiquidGlassStyle.chipFill(cs, isDark, selected = true)
        liquidGlass -> LiquidGlassStyle.floatingCornerButtonFill(cs, isDark)
        selected -> cs.secondaryContainer
        else -> cs.surfaceContainerHigh
    }
    val tint = if (selected) lerp(LiquidGlassStyle.floatingOpticalTint(cs, isDark), cs.primary, 0.24f) else LiquidGlassStyle.floatingOpticalTint(cs, isDark)

    Box(
        modifier = modifier
            .size(size)
            .pressScale(interactionSource, pressedScale = 0.92f)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = CircleShape,
                        fillColor = fill,
                        isDark = isDark,
                        borderWidth = 1.dp,
                        strength = if (selected) 1.15f else 0.95f,
                        backdrop = backdrop,
                        cornerRadius = size * 0.5f,
                        tintColor = tint
                    )
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(fill, CircleShape)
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

    if (expanded) {
        BackHandler(onBack = onDismissRequest)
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

        var slotOriginInWindow by remember { mutableStateOf<Offset?>(null) }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = topPadding, end = endPadding)
                .onGloballyPositioned { slotOriginInWindow = it.positionInWindow() }
        ) {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(175)) + scaleIn(
                    initialScale = 0.34f,
                    transformOrigin = TransformOrigin(0.92f, 0.04f),
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = 260f // 0.75x speed vs 460f
                    )
                ),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)) + scaleOut(
                    targetScale = 0.42f,
                    transformOrigin = TransformOrigin(0.92f, 0.04f),
                    animationSpec = tween(215, easing = FastOutSlowInEasing)
                )
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 200.dp, max = 272.dp)
                        .shadow(
                            elevation = if (liquidGlass) 14.dp else 8.dp,
                            shape = menuShape,
                            clip = false
                        )
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = menuShape,
                                    fillColor = LiquidGlassStyle.menuFill(cs, isDark),
                                    isDark = isDark,
                                    backdrop = backdrop,
                                    cornerRadius = 18.dp,
                                    tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                                    explicitOriginInWindow = slotOriginInWindow
                                )
                            } else {
                                Modifier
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
}

/**
 * Liquid Glass toggle switch for Settings & Equalizer screens.
 * When [LocalLiquidGlassEnabled] is true, renders a sleek capsule optical glass switch with
 * luminous specular rim, translucent tinted glass track, and spring-animated convex glass thumb.
 * When Liquid Glass is off, delegates directly to standard Material 3 [Switch].
 */
@Composable
fun LiquidGlassSwitch(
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

    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }

    val trackColor by animateColorAsState(
        targetValue = when {
            checked && isDark -> lerp(cs.primary, Color.White, 0.14f).copy(alpha = 0.72f)
            checked -> cs.primary.copy(alpha = 0.80f)
            isDark -> Color.White.copy(alpha = 0.16f)
            else -> Color.Black.copy(alpha = 0.12f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "lg_switch_track"
    )
    val thumbOffsetX by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "lg_switch_thumb_x"
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(trackColor)
            .liquidGlassSheen(isDark = isDark, strength = if (checked) 1.05f else 0.75f)
            .border(
                border = LiquidGlassStyle.rimBorder(
                    isDark = isDark,
                    width = 1.dp,
                    strength = if (checked) 1.15f else 0.85f
                ),
                shape = CircleShape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffsetX)
                .size(24.dp)
                .shadow(elevation = 4.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White,
                        0.65f to if (isDark) Color(0xFFE8ECF4) else Color(0xFFF6F8FC),
                        1.0f to if (isDark) Color(0xFFD0D8E8) else Color(0xFFE5EAF3)
                    )
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        0.0f to Color.White,
                        1.0f to Color.Black.copy(alpha = 0.14f)
                    ),
                    shape = CircleShape
                )
        )
    }
}

