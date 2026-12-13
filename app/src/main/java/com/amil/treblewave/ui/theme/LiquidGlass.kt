package com.amil.treblewave.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Global toggle for TrebleWave's Liquid Glass UI/UX styling across floating chrome,
 * navigation bars, mini-player pill, chips, cards, menus, dialogs, and player controls.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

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
                state.layer.record {
                    this@drawWithContent.drawContent()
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

    // Subtle internal glass thickness shading near the outer curve
    float edgeShadow = smoothstep(bw * 0.9, 0.0, edgeDist) * (1.0 - smoothstep(bw * 0.22, 0.0, edgeDist));
    float shadowFactor = mix(0.055, 0.14, isDark) * edgeShadow * strength;
    body = clamp(body - float3(shadowFactor), 0.0, 1.0);

    // Directional studio specular highlights along the curved glass rim
    float topLeftLight = clamp(dot(n, normalize(float2(-0.42, -0.91))), 0.0, 1.0);
    float bottomRightBounce = clamp(dot(n, normalize(float2(0.42, 0.91))), 0.0, 1.0);
    float rimMask = smoothstep(3.4, 0.0, edgeDist);
    float bevelGlowMask = smoothstep(bw * 0.45, 0.0, edgeDist);

    float rimSpec = (pow(topLeftLight, 1.45) * 0.90 + pow(bottomRightBounce, 1.9) * 0.48 + 0.16);
    float rimLight = mix(0.76, 0.40, isDark) * rimSpec * rimMask * strength;
    float innerBevel = mix(0.20, 0.10, isDark) * (topLeftLight * 0.72 + bottomRightBounce * 0.28) * bevelGlowMask * strength;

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

    // Clean translucent glass capsule fill so active tab reads clearly in both light & dark modes
    float3 glassTint = mix(float3(1.0, 1.0, 1.0), float3(0.24, 0.27, 0.34), isDark);
    float centerTintAlpha = mix(0.22, 0.24, isDark) * (1.0 - interactionBoost * 0.30);
    rgb = mix(rgb, glassTint, centerTintAlpha);

    // Crisp studio specular rim highlight along top-left & subtle bottom-right bounce
    float topLight = clamp(dot(n, normalize(float2(-0.35, -0.94))), 0.0, 1.0);
    float bottomBounce = clamp(dot(n, normalize(float2(0.35, 0.94))), 0.0, 1.0);
    float rimMask = smoothstep(2.8, 0.0, edgeDist);
    float innerSheen = smoothstep(bw * 0.65, 0.0, edgeDist);

    float rimSpec = pow(topLight, 1.4) * 0.90 + pow(bottomBounce, 1.8) * 0.50 + 0.16;
    float rimGlow = mix(0.80, 0.44, isDark) * rimSpec * rimMask;
    float domeGlow = mix(0.14, 0.09, isDark) * (topLight * 0.70 + bottomBounce * 0.30) * innerSheen;

    float3 finalRgb = clamp(rgb + float3(rimGlow + domeGlow), 0.0, 1.0);
    return half4(finalRgb, max(alpha, 0.94));
}
"""

/**
 * Optical Liquid Glass styling tokens & helpers across the entire app (bars, menus, bottom sheets,
 * search bars, top-corner floating buttons, chips, cards, and dialogs).
 */
object LiquidGlassStyle {

    fun floatingBarFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF14161C), 0.42f).copy(alpha = 0.56f)
        } else {
            lerp(cs.surfaceContainerHigh, Color.White, 0.62f).copy(alpha = 0.44f)
        }
    }

    fun floatingOpticalTint(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF101218), 0.55f)
        } else {
            lerp(cs.surfaceContainerHigh, Color.White, 0.78f)
        }
    }

    fun floatingCornerButtonFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            Color(0xFF161922).copy(alpha = 0.62f)
        } else {
            Color.White.copy(alpha = 0.72f)
        }
    }

    fun menuFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF141720), 0.42f).copy(alpha = 0.88f)
        } else {
            lerp(cs.surfaceContainerHigh, Color.White, 0.60f).copy(alpha = 0.90f)
        }
    }

    fun sheetFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF13161E), 0.44f).copy(alpha = 0.90f)
        } else {
            lerp(cs.surfaceContainerLow, Color.White, 0.58f).copy(alpha = 0.92f)
        }
    }

    fun cardFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF161922), 0.34f).copy(alpha = 0.66f)
        } else {
            lerp(cs.surfaceContainerLow, Color.White, 0.54f).copy(alpha = 0.72f)
        }
    }

    fun dialogFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF141720), 0.36f).copy(alpha = 0.86f)
        } else {
            lerp(cs.surfaceContainerHigh, Color.White, 0.50f).copy(alpha = 0.90f)
        }
    }

    fun chipFill(cs: ColorScheme, isDark: Boolean, selected: Boolean): Color {
        return when {
            selected && isDark -> lerp(cs.secondaryContainer, Color.White, 0.16f).copy(alpha = 0.68f)
            selected -> lerp(cs.secondaryContainer, Color.White, 0.26f).copy(alpha = 0.78f)
            isDark -> cs.surfaceContainerHigh.copy(alpha = 0.54f)
            else -> lerp(cs.surfaceContainerHigh, Color.White, 0.50f).copy(alpha = 0.64f)
        }
    }

    fun activeNavLensBrush(cs: ColorScheme, isDark: Boolean): Brush {
        return if (isDark) {
            Brush.verticalGradient(
                0.0f to lerp(cs.secondaryContainer, Color.White, 0.22f).copy(alpha = 0.46f),
                0.50f to cs.secondaryContainer.copy(alpha = 0.30f),
                1.0f to lerp(cs.secondaryContainer, Color.White, 0.12f).copy(alpha = 0.38f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.72f),
                0.50f to Color.White.copy(alpha = 0.38f),
                1.0f to Color.White.copy(alpha = 0.52f)
            )
        }
    }

    fun playerGlassControlFill(isDarkBackdrop: Boolean, selected: Boolean = false): Color {
        return when {
            isDarkBackdrop && selected -> Color.White.copy(alpha = 0.28f)
            isDarkBackdrop -> Color.White.copy(alpha = 0.15f)
            selected -> Color.Black.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.62f)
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
                    0.0f to Color.White.copy(alpha = (0.92f * s).coerceAtMost(0.98f)),
                    0.45f to Color.White.copy(alpha = (0.42f * s).coerceAtMost(0.68f)),
                    0.82f to Color.Black.copy(alpha = (0.07f * s).coerceAtMost(0.16f)),
                    1.0f to Color.White.copy(alpha = (0.64f * s).coerceAtMost(0.86f))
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
                0.0f to Color.White.copy(alpha = (0.42f * s).coerceAtMost(0.65f)),
                0.32f to Color.White.copy(alpha = (0.08f * s).coerceAtMost(0.20f)),
                0.78f to Color.Transparent,
                1.0f to Color.White.copy(alpha = (0.16f * s).coerceAtMost(0.32f))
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
    blurRadius: Dp = if (isDark) 7.dp else 5.dp,
    bezelWidth: Dp = 18.dp,
    refractionAmount: Dp = 15.dp,
    dispersionAmount: Dp = 2.4.dp,
    tintAlpha: Float = if (isDark) 0.44f else 0.28f,
    vibrancy: Float = if (isDark) 1.18f else 1.26f
): Modifier = composed {
    if (!enabled || backdrop == null || strength <= 0.01f) {
        return@composed this
    }

    val density = LocalDensity.current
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
            myOriginInWindow = coords.positionInWindow()
        }
        .drawWithContent {
            val w = size.width
            val h = size.height
            if (backdrop.hasRecordedContent && w >= 2f && h >= 2f && strength > 0.01f) {
                val relX = myOriginInWindow.x - backdrop.originInWindow.x
                val relY = myOriginInWindow.y - backdrop.originInWindow.y

                surfaceLayer.record(
                    size = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
                ) {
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
    tintColor: Color = fillColor.copy(alpha = 1f)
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
                blurRadius = if (isDark) 6.dp else 4.5.dp,
                bezelWidth = 12.dp,
                refractionAmount = 10.dp,
                dispersionAmount = 1.6.dp,
                tintAlpha = if (isDark) 0.44f else 0.30f,
                vibrancy = if (isDark) 1.16f else 1.22f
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
