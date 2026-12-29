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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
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
    var version: Long by mutableLongStateOf(0L)
        internal set
    internal var lastSnapshotKey: Any? = null
    internal var lastRefreshTick: Long = -1L
    internal var lastRecordedSize: IntSize = IntSize.Zero

    /** Forces the next draw pass to capture a fresh GPU snapshot (e.g. when a new menu opens). */
    fun invalidate() {
        hasRecordedContent = false
        lastSnapshotKey = null
        lastRefreshTick = -1L
        lastRecordedSize = IntSize.Zero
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
 * Non-consuming touch observer (`PointerEventPass.Initial`) that feeds press state
 * into [LiquidGlassTouchState] for subtle press-scale feedback without interfering with clicks,
 * drags, or parent scrollables.
 */
fun Modifier.liquidGlassTouchObserver(
    touchState: LiquidGlassTouchState,
    enabled: Boolean = true
): Modifier {
    if (!enabled) return this
    return this.pointerInput(touchState) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            touchState.isPressed = true
            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                        ?: break
                    if (!change.pressed) break
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    if (dx * dx + dy * dy > slop * slop * 4f) {
                        touchState.isPressed = false
                        break
                    }
                }
            } finally {
                touchState.isPressed = false
            }
        }
    }
}

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Records the decorated content (typically the root navigation viewport) into [state] when
 * [enabled] is true so floating Liquid Glass pills above it can optically refract the live scene.
 *
 * - When [snapshotKey] is non-null (static/slow-changing backdrops like Now Playing blurred artwork
 *   or detail page gradients), the layer is recorded ONLY when [snapshotKey] or layout size changes,
 *   eliminating redundant 60/120Hz full-screen GPU recordings.
 * - When [freeze] is true (e.g. root backdrop captured for an open dropdown menu, bottom sheet, or
 *   modal dialog), captures ONE fresh GPU snapshot on the first frame after activation/invalidation
 *   and reuses it while letting live underlying content continue drawing smoothly at 120fps.
 */
fun Modifier.captureLiquidGlassBackdrop(
    state: LiquidGlassBackdropState,
    enabled: Boolean,
    snapshotKey: Any? = null,
    freeze: Boolean = false,
    drawLiveContent: Boolean = false,
    refreshTick: Long = 0L
): Modifier {
    if (!enabled) return this
    return this
        .onGloballyPositioned { coords ->
            state.originInWindow = coords.positionInWindow()
        }
        .drawWithContent {
            // Read refreshTick inside draw scope so throttled ~30fps video ticks re-capture TextureView frames
            val tick = refreshTick
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (w >= 1 && h >= 1) {
                val curSize = IntSize(w, h)
                val sizeChanged = curSize != state.lastRecordedSize
                when {
                    freeze -> {
                        if (!state.hasRecordedContent || sizeChanged) {
                            state.isRecording = true
                            try {
                                state.layer.record(size = curSize) {
                                    this@drawWithContent.drawContent()
                                }
                            } finally {
                                state.isRecording = false
                            }
                            state.lastRecordedSize = curSize
                            state.lastRefreshTick = tick
                            state.hasRecordedContent = true
                            state.version++
                            drawLayer(state.layer)
                        } else {
                            // Keep live underlying scene (e.g. synced lyrics) animating at 120fps
                            // while overlays sample the crisp frozen GPU backdrop snapshot!
                            drawContent()
                        }
                    }
                    snapshotKey != null -> {
                        if (!state.hasRecordedContent || sizeChanged || state.lastSnapshotKey != snapshotKey || state.lastRefreshTick != tick) {
                            state.isRecording = true
                            try {
                                state.layer.record(size = curSize) {
                                    this@drawWithContent.drawContent()
                                }
                            } finally {
                                state.isRecording = false
                            }
                            state.lastSnapshotKey = snapshotKey
                            state.lastRefreshTick = tick
                            state.lastRecordedSize = curSize
                            state.hasRecordedContent = true
                            state.version++
                        }
                        if (drawLiveContent) {
                            drawContent()
                        } else {
                            drawLayer(state.layer)
                        }
                    }
                    else -> {
                        state.isRecording = true
                        try {
                            state.layer.record(size = curSize) {
                                this@drawWithContent.drawContent()
                            }
                        } finally {
                            state.isRecording = false
                        }
                        state.lastRefreshTick = tick
                        state.lastRecordedSize = curSize
                        state.hasRecordedContent = true
                        state.version++
                        if (drawLiveContent) {
                            drawContent()
                        } else {
                            drawLayer(state.layer)
                        }
                    }
                }
            } else {
                drawContent()
            }
        }
}

/**
 * AGSL shader matching Apple Music iOS 26 Clear-Adaptive Liquid Glass:
 * - Samples an overscanned live GPU backdrop (`overscan`) so curved-bezel refraction pulls real
 *   surrounding pixels from outside the glass boundary (zero dark clamping seam)
 * - Analytical rounded-capsule SDF + smooth central-difference outward normal
 * - Steep Snell's-law convex meniscus refraction confined to the curved bezel, leaving the center
 *   window crisp and optically clear
 * - Delicate prismatic RGB chromatic dispersion restricted to the outer curved bevel
 * - Adaptive per-pixel luminance protection so white text/icons stay legible over bright artwork
 *   while keeping glass airy and transparent over dark regions
 * - Razor-thin dual-angle studio specular rim highlights + grazing Fresnel bounce
 */
private const val LIQUID_GLASS_SURFACE_AGSL = """
uniform shader content;
uniform float2 size;
uniform float overscan;
uniform float cornerRadius;
uniform float bezelWidth;
uniform float refractionPx;
uniform float dispersionPx;
uniform float isDark;
uniform float3 tintColor;
uniform float tintAlpha;
uniform float adaptiveDarken;
uniform float vibrancy;
uniform float strength;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 safeSize = max(size, float2(2.0));
    float2 halfSize = safeSize * 0.5;
    float2 localCoord = fragCoord - float2(overscan);
    float2 p = localCoord - halfSize;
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

    // Apple iOS 26 convex meniscus profile: flat/crystal center, steep Snell bending along curved rim
    float u2 = u * u;
    float smoothU = u2 * (3.0 - 2.0 * u);
    float rimLens = pow(u, 1.85) / sqrt(max(1.0 - u2 * 0.89, 0.09));

    // Gentle optical magnification across the center + dramatic meniscus wrap along the bezel
    float2 centerLift = (p / max(halfSize, float2(1.0))) * (1.0 - smoothU) * (-1.35 * strength);
    float2 refractVec = centerLift - n * (refractionPx * rimLens * 0.60 * strength);

    // Prismatic RGB dispersion strictly on the curved outer bezel (never blurs center text)
    float2 chromaVec = -n * (dispersionPx * pow(u, 2.35) * strength);

    float2 totalBounds = safeSize + float2(overscan * 2.0);
    float2 minPt = float2(0.5);
    float2 maxPt = totalBounds - float2(0.5);

    float2 posR = clamp(fragCoord + refractVec + chromaVec, minPt, maxPt);
    float2 posG = clamp(fragCoord + refractVec,             minPt, maxPt);
    float2 posB = clamp(fragCoord + refractVec - chromaVec, minPt, maxPt);

    half4 sR = content.eval(posR);
    half4 sG = content.eval(posG);
    half4 sB = content.eval(posB);
    float3 rgb = float3(sR.r, sG.g, sB.b);

    // Vibrant optical transmission so album artwork colors bloom crisply through clear glass
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    float3 vivid = clamp(mix(float3(luma), rgb, mix(1.0, vibrancy, strength)), 0.0, 1.0);

    // Per-pixel adaptive luminance protection:
    // - Dark mode: keeps vibrant dark artwork clear while gently darkening very bright highlights
    // - Light mode: keeps bright pages airy while lifting/frosting dark covers & dark detail pages
    //   so dark icons & labels stay effortlessly readable over any background
    float baseTint = clamp(tintAlpha * strength, 0.0, 0.88);
    float3 body = mix(vivid, tintColor, baseTint);
    float brightProtect = smoothstep(0.46, 0.94, luma) * adaptiveDarken * isDark * strength;
    body = mix(body, float3(0.05, 0.07, 0.11), clamp(brightProtect, 0.0, 0.42));
    float darkProtect = (1.0 - smoothstep(0.05, 0.56, luma)) * adaptiveDarken * (1.0 - isDark) * strength;
    body = mix(body, float3(0.96, 0.97, 0.99), clamp(darkProtect, 0.0, 0.54));

    // Subtle glass-thickness depth trough just inside the outer bevel
    float edgeTrough = smoothstep(bw * 0.85, 0.0, edgeDist) * (1.0 - smoothstep(bw * 0.24, 0.0, edgeDist));
    float troughFactor = mix(0.032, 0.068, isDark) * edgeTrough * strength;
    body = clamp(body - float3(troughFactor), 0.0, 1.0);

    // Razor-thin dual-angle studio specular rim + grazing Fresnel illumination
    float topLeftLight = clamp(dot(n, normalize(float2(-0.38, -0.925))), 0.0, 1.0);
    float bottomRightBounce = clamp(dot(n, normalize(float2(0.38, 0.925))), 0.0, 1.0);
    float razorRimMask = smoothstep(2.6, 0.0, edgeDist);
    float softRimMask = smoothstep(bw * 0.36, 0.0, edgeDist);
    float fresnelRim = pow(u, 3.4);

    float rimSpec = pow(topLeftLight, 1.35) * 1.05 + pow(bottomRightBounce, 1.75) * 0.58 + 0.14;
    float rimLight = mix(0.92, 0.54, isDark) * rimSpec * razorRimMask * strength;
    float innerBevel = mix(0.24, 0.11, isDark) * (topLeftLight * 0.72 + bottomRightBounce * 0.28) * softRimMask * strength;
    float grazingSheen = mix(0.14, 0.065, isDark) * fresnelRim * strength;

    // Subtle prismatic specular caustic glint on curved corners
    float causticPower = pow(u, 3.2) * (topLeftLight + bottomRightBounce * 0.85) * 0.13 * strength;
    float3 causticTint = float3(causticPower * 1.12, causticPower * 0.98, causticPower * 1.18);

    float3 outRgb = clamp(body + float3(rimLight + innerBevel + grazingSheen) + causticTint, 0.0, 1.0);
    return half4(outRgb, 1.0);
}
"""

/**
 * AGSL shader for the interactive Apple Music Liquid Glass active tab lens droplet:
 * - Overscan sampling (`overscan`) pulls real surrounding nav-bar content around the outer bevel
 * - Razor-sharp, optically flat center window so active icon & label stay 100% legible
 * - Velocity-enhanced convex rim refraction, subtle optical magnification, and crisp chromatic rim
 *   bloom during glides and drags across tabs
 */
private const val LIQUID_GLASS_LENS_DROPLET_AGSL = """
uniform shader content;
uniform float2 size;
uniform float overscan;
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
    float2 localCoord = fragCoord - float2(overscan);
    float2 p = localCoord - halfSize;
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
    float u = clamp(1.0 - edgeDist / bw, 0.0, 1.0);
    float rimCurve = pow(u, 2.45);

    // Gentle optical magnification that blooms during active horizontal drag/glide
    float effMag = mix(1.0, max(magnification, 1.0), interactionBoost);
    float2 zoomCoord = float2(overscan) + halfSize + p / effMag;

    // Minimal distortion at rest for razor-sharp labels; strong fluid lens bend on glide/drag
    float activeRefract = refractionPx * (0.08 + 0.92 * interactionBoost);
    float2 refractVec = -n * (activeRefract * rimCurve * 0.65);

    // Delicate prismatic chromatic fringe along extreme outer bezel during interaction
    float activeDisp = dispersionPx * (0.10 + 0.90 * interactionBoost);
    float2 chromaVec = -n * (activeDisp * rimCurve * u);

    float2 totalBounds = safeSize + float2(overscan * 2.0);
    float2 minPt = float2(0.5);
    float2 maxPt = totalBounds - float2(0.5);

    float2 posR = clamp(zoomCoord + refractVec + chromaVec, minPt, maxPt);
    float2 posG = clamp(zoomCoord + refractVec,             minPt, maxPt);
    float2 posB = clamp(zoomCoord + refractVec - chromaVec, minPt, maxPt);

    half4 sR = content.eval(posR);
    half4 sG = content.eval(posG);
    half4 sB = content.eval(posB);

    float3 rgb = float3(sR.r, sG.g, sB.b);
    float alpha = max(sG.a, max(sR.a, sB.a));

    // Luminous crystal lens body so the selected icon & label pop cleanly
    float3 glassTint = mix(float3(1.0, 1.0, 1.0), float3(0.92, 0.95, 1.0), isDark);
    float centerTintAlpha = mix(0.32, 0.13, isDark) * (1.0 - interactionBoost * 0.30);
    rgb = mix(rgb, glassTint, centerTintAlpha);

    // Crisp dual-angle studio specular rim highlight + soft dome sheen
    float topLight = clamp(dot(n, normalize(float2(-0.35, -0.94))), 0.0, 1.0);
    float bottomBounce = clamp(dot(n, normalize(float2(0.35, 0.94))), 0.0, 1.0);
    float rimMask = smoothstep(2.6, 0.0, edgeDist);
    float innerSheen = smoothstep(bw * 0.58, 0.0, edgeDist);

    float rimSpec = pow(topLight, 1.35) * 1.0 + pow(bottomBounce, 1.75) * 0.56 + 0.15;
    float rimGlow = mix(0.45, 0.52, isDark) * rimSpec * rimMask * (1.0 + interactionBoost * 0.25);
    float domeGlow = mix(0.14, 0.10, isDark) * (topLight * 0.72 + bottomBounce * 0.28) * innerSheen;
    // Subtle neutral graphite outer edge definition in Light Mode so the droplet rim reads crisply on white
    float lightRimEdge = (1.0 - isDark) * smoothstep(2.4, 0.0, edgeDist) * (0.12 + 0.05 * interactionBoost);

    float3 finalRgb = clamp(rgb + float3(rimGlow + domeGlow) - float3(lightRimEdge), 0.0, 1.0);
    return half4(finalRgb, max(alpha, 0.96));
}
"""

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
 * Draws a real-time optical Liquid Glass surface sampling the live [LiquidGlassBackdropState]
 * (and optional [underlayBackdrop], e.g. Now Playing blurred cover behind scrolling Lyrics) with
 * an overscanned GPU recording margin so curved-bezel refraction pulls real surrounding pixels
 * from outside the glass rim at 60/120Hz.
 */
fun Modifier.liquidGlassBackdropSurface(
    backdrop: LiquidGlassBackdropState?,
    isDark: Boolean,
    tintColor: Color,
    cornerRadius: Dp,
    enabled: Boolean = true,
    strength: Float = 1f,
    blurRadius: Dp = if (isDark) 3.2.dp else 3.5.dp,
    bezelWidth: Dp = 17.dp,
    refractionAmount: Dp = 18.dp,
    dispersionAmount: Dp = 2.6.dp,
    tintAlpha: Float = if (isDark) 0.22f else 0.42f,
    adaptiveDarken: Float = if (isDark) 0.34f else 0.0f,
    vibrancy: Float = if (isDark) 1.24f else 1.15f,
    explicitOriginInWindow: Offset? = null,
    underlayBackdrop: LiquidGlassBackdropState? = null
): Modifier = composed {
    val hasPrimary = backdrop != null
    val hasUnderlay = underlayBackdrop != null
    if (!enabled || (!hasPrimary && !hasUnderlay) || strength <= 0.01f) {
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
    val overscanPx = ceil(max(refractionPx, blurPx) + 6f).coerceIn(8f, 44f)
    val overscanInt = overscanPx.roundToInt()

    // Texture cache signature: skips redundant surfaceLayer.record + RenderEffect churn when
    // neither the captured backdrop version nor this pill's geometry changed.
    val cacheState = remember {
        object {
            var initialized = false
            var primaryVer = -1L
            var underlayVer = -1L
            var w = 0
            var h = 0
            var originX = Float.NaN
            var originY = Float.NaN
            var strength = Float.NaN
            var tintArgb = 0
            var isDark = false
            var blurPx = Float.NaN
        }
    }

    this
        .onGloballyPositioned { coords ->
            if (explicitOriginInWindow == null) {
                myOriginInWindow = coords.positionInWindow()
            }
        }
        .drawWithContent {
            val w = size.width
            val h = size.height
            val canDrawPrimary = backdrop != null && backdrop.hasRecordedContent && !backdrop.isRecording
            val canDrawUnderlay = underlayBackdrop != null && underlayBackdrop.hasRecordedContent && !underlayBackdrop.isRecording
            if ((canDrawPrimary || canDrawUnderlay) && w >= 2f && h >= 2f && strength > 0.01f) {
                val origin = explicitOriginInWindow ?: myOriginInWindow
                val wInt = w.roundToInt().coerceAtLeast(1)
                val hInt = h.roundToInt().coerceAtLeast(1)
                val pVer = if (canDrawPrimary) backdrop.version else -1L
                val uVer = if (canDrawUnderlay) underlayBackdrop.version else -1L
                val tintHash = tintColor.hashCode()

                val needsRedraw = !cacheState.initialized ||
                    cacheState.primaryVer != pVer ||
                    cacheState.underlayVer != uVer ||
                    cacheState.w != wInt ||
                    cacheState.h != hInt ||
                    abs(cacheState.originX - origin.x) > 0.5f ||
                    abs(cacheState.originY - origin.y) > 0.5f ||
                    abs(cacheState.strength - strength) > 0.005f ||
                    cacheState.tintArgb != tintHash ||
                    cacheState.isDark != isDark ||
                    abs(cacheState.blurPx - blurPx) > 0.25f

                if (needsRedraw) {
                    val recordW = (wInt + overscanInt * 2).coerceAtLeast(1)
                    val recordH = (hInt + overscanInt * 2).coerceAtLeast(1)

                    surfaceLayer.record(
                        size = IntSize(recordW, recordH)
                    ) {
                        // Paint solid page canvas underneath so transparent backdrop regions never sample as black
                        drawRect(color = fallbackBackgroundColor)
                        if (canDrawUnderlay) {
                            val uRelX = origin.x - underlayBackdrop.originInWindow.x
                            val uRelY = origin.y - underlayBackdrop.originInWindow.y
                            translate(left = overscanPx - uRelX, top = overscanPx - uRelY) {
                                drawLayer(underlayBackdrop.layer)
                            }
                        }
                        if (canDrawPrimary) {
                            val relX = origin.x - backdrop.originInWindow.x
                            val relY = origin.y - backdrop.originInWindow.y
                            translate(left = overscanPx - relX, top = overscanPx - relY) {
                                drawLayer(backdrop.layer)
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
                        applySurfaceLiquidGlassEffect(
                            layer = surfaceLayer,
                            shader = runtimeShader,
                            width = w,
                            height = h,
                            overscanPx = overscanPx,
                            cornerRadiusPx = cornerPx,
                            bezelWidthPx = bezelPx,
                            refractionPx = refractionPx,
                            dispersionPx = dispersionPx,
                            blurRadiusPx = blurPx * strength,
                            isDark = isDark,
                            tintColor = tintColor,
                            tintAlpha = tintAlpha,
                            adaptiveDarken = adaptiveDarken,
                            vibrancy = vibrancy,
                            strength = strength
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val effectiveBlur = (blurPx * 1.5f * strength).coerceAtLeast(0.5f)
                        surfaceLayer.renderEffect = RenderEffect.createBlurEffect(
                            effectiveBlur,
                            effectiveBlur,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }

                    cacheState.initialized = true
                    cacheState.primaryVer = pVer
                    cacheState.underlayVer = uVer
                    cacheState.w = wInt
                    cacheState.h = hInt
                    cacheState.originX = origin.x
                    cacheState.originY = origin.y
                    cacheState.strength = strength
                    cacheState.tintArgb = tintHash
                    cacheState.isDark = isDark
                    cacheState.blurPx = blurPx
                }

                translate(left = -overscanPx, top = -overscanPx) {
                    drawLayer(surfaceLayer)
                }
                if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S until Build.VERSION_CODES.TIRAMISU) {
                    drawRect(color = tintColor.copy(alpha = ((tintAlpha + adaptiveDarken * 0.35f) * 1.15f * strength).coerceIn(0f, 0.82f)))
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
    overscanPx: Float,
    cornerRadiusPx: Float,
    bezelWidthPx: Float,
    refractionPx: Float,
    dispersionPx: Float,
    blurRadiusPx: Float,
    isDark: Boolean,
    tintColor: Color,
    tintAlpha: Float,
    adaptiveDarken: Float,
    vibrancy: Float,
    strength: Float
) {
    shader.setFloatUniform("size", width, height)
    shader.setFloatUniform("overscan", overscanPx)
    shader.setFloatUniform("cornerRadius", cornerRadiusPx)
    shader.setFloatUniform("bezelWidth", bezelWidthPx)
    shader.setFloatUniform("refractionPx", refractionPx)
    shader.setFloatUniform("dispersionPx", dispersionPx)
    shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
    shader.setFloatUniform("tintColor", tintColor.red, tintColor.green, tintColor.blue)
    shader.setFloatUniform("tintAlpha", tintAlpha)
    shader.setFloatUniform("adaptiveDarken", adaptiveDarken)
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
        // so refraction & razor-thin specular rim highlights stay razor-sharp!
        RenderEffect.createChainEffect(shaderEffect, blurEffect)
    } else {
        shaderEffect
    }
    layer.renderEffect = finalEffect.asComposeRenderEffect()
}

/**
 * Interactive magnifying & refracting Liquid Glass lens droplet modifier.
 * Samples [sourceLayer] (for example, the bottom navigation bar's icon & label layer) with
 * overscan padding around `(offsetInSourceX, offsetInSourceY)` so curved-bezel refraction
 * smoothly bends surrounding navigation icons and background colors during drags/glides.
 */
fun Modifier.liquidGlassLensDroplet(
    sourceLayer: GraphicsLayer,
    offsetInSourceX: Float,
    offsetInSourceY: Float,
    isDark: Boolean,
    interactionBoost: Float = 0f,
    bezelWidth: Dp = 9.dp,
    refractionAmount: Dp = 11.dp,
    dispersionAmount: Dp = 2.0.dp,
    magnification: Float = 1.065f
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
    val overscanPx = ceil(refractionPx + 6f).coerceIn(8f, 32f)
    val overscanInt = overscanPx.roundToInt()

    this.drawWithContent {
        val w = size.width
        val h = size.height
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null && w >= 2f && h >= 2f) {
            lensLayer.record(
                size = IntSize(
                    (w.roundToInt() + overscanInt * 2).coerceAtLeast(1),
                    (h.roundToInt() + overscanInt * 2).coerceAtLeast(1)
                )
            ) {
                translate(left = overscanPx - offsetInSourceX, top = overscanPx - offsetInSourceY) {
                    drawLayer(sourceLayer)
                }
            }
            applyLensDropletEffect(
                layer = lensLayer,
                shader = runtimeShader,
                width = w,
                height = h,
                overscanPx = overscanPx,
                cornerRadiusPx = h * 0.5f,
                bezelWidthPx = bezelPx,
                refractionPx = refractionPx,
                dispersionPx = dispersionPx,
                magnification = magnification,
                isDark = isDark,
                interactionBoost = interactionBoost.coerceIn(0f, 1f)
            )
            translate(left = -overscanPx, top = -overscanPx) {
                drawLayer(lensLayer)
            }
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
    overscanPx: Float,
    cornerRadiusPx: Float,
    bezelWidthPx: Float,
    refractionPx: Float,
    dispersionPx: Float,
    magnification: Float,
    isDark: Boolean,
    interactionBoost: Float
) {
    shader.setFloatUniform("size", width, height)
    shader.setFloatUniform("overscan", overscanPx)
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
 * Full Apple Music Liquid Glass modifier for pill controls, buttons, search bars, and floating containers.
 * When [backdrop] or [underlayBackdrop] is provided on API 31+, uses live GPU overscan optical refraction
 * calibrated by [tier]; otherwise applies clean translucent glass fill + specular sheen + directional rim border.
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
    cornerRadius: Dp = 24.dp,
    tintColor: Color = fillColor.copy(alpha = 1f),
    explicitOriginInWindow: Offset? = null
): Modifier {
    val useOptical = (backdrop != null || underlayBackdrop != null) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return if (useOptical) {
        val blur = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> if (isDark) 1.5.dp else 4.5.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> if (isDark) 1.8.dp else 2.6.dp
            LiquidGlassTier.ELEVATED_READABLE -> if (isDark) 9.5.dp else 10.5.dp
        }
        val bezel = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> 14.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> 15.dp
            LiquidGlassTier.ELEVATED_READABLE -> 20.dp
        }
        val refract = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> 20.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> 19.dp
            LiquidGlassTier.ELEVATED_READABLE -> 15.dp
        }
        val dispersion = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> 2.6.dp
            LiquidGlassTier.PRIMARY_LUMINOUS -> 2.6.dp
            LiquidGlassTier.ELEVATED_READABLE -> 2.0.dp
        }
        val tAlpha = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> if (isDark) 0.10f else 0.56f
            LiquidGlassTier.PRIMARY_LUMINOUS -> if (isDark) 0.22f else 0.72f
            LiquidGlassTier.ELEVATED_READABLE -> if (isDark) 0.48f else 0.78f
        }
        val adaptiveDark = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> if (isDark) 0.24f else 0.36f
            LiquidGlassTier.PRIMARY_LUMINOUS -> if (isDark) 0.26f else 0.18f
            LiquidGlassTier.ELEVATED_READABLE -> if (isDark) 0.26f else 0.42f
        }
        val vib = when (tier) {
            LiquidGlassTier.CLEAR_FLOATING -> if (isDark) 1.30f else 1.10f
            LiquidGlassTier.PRIMARY_LUMINOUS -> if (isDark) 1.26f else 1.10f
            LiquidGlassTier.ELEVATED_READABLE -> if (isDark) 1.18f else 1.06f
        }
        val rimStrength = when (tier) {
            LiquidGlassTier.PRIMARY_LUMINOUS -> strength * if (isDark) 1.32f else 1.15f
            else -> strength
        }
        this
            .clip(shape)
            .liquidGlassBackdropSurface(
                backdrop = backdrop,
                underlayBackdrop = underlayBackdrop,
                isDark = isDark,
                tintColor = tintColor,
                cornerRadius = cornerRadius,
                enabled = true,
                strength = strength,
                blurRadius = blur,
                bezelWidth = bezel,
                refractionAmount = refract,
                dispersionAmount = dispersion,
                tintAlpha = tAlpha,
                adaptiveDarken = adaptiveDark,
                vibrancy = vib,
                explicitOriginInWindow = explicitOriginInWindow
            )
            .border(LiquidGlassStyle.rimBorder(isDark = isDark, width = borderWidth, strength = rimStrength), shape)
    } else {
        val rimStrength = when (tier) {
            LiquidGlassTier.PRIMARY_LUMINOUS -> strength * if (isDark) 1.30f else 1.12f
            else -> strength
        }
        this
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

                            if (canUseBackdropBlur && backdrop.hasRecordedContent && !backdrop.isRecording) {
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
                } else if (effectiveSolidColor.alpha > 0.01f && clampedStrength > 0.01f) {
                    Modifier.background(
                        effectiveSolidColor.copy(alpha = (effectiveSolidColor.alpha * clampedStrength).coerceIn(0f, 1f))
                    )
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
    var originInWindow by remember { mutableStateOf(Offset.Zero) }
    val blurPx = with(density) { blurRadius.toPx() }
    val canBlur = enabled && backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                originInWindow = coords.positionInWindow()
            }
            .drawWithContent {
                val w = size.width
                val h = size.height
                if (w >= 2f && h >= 2f) {
                    if (canBlur && backdrop.hasRecordedContent && !backdrop.isRecording && blurPx > 0.5f) {
                        val relX = originInWindow.x - backdrop.originInWindow.x
                        val relY = originInWindow.y - backdrop.originInWindow.y
                        val layerSize = IntSize(
                            w.roundToInt().coerceAtLeast(1),
                            h.roundToInt().coerceAtLeast(1)
                        )
                        blurLayer.record(size = layerSize) {
                            drawRect(color = scrimColor)
                            translate(left = -relX, top = -relY) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            blurLayer.renderEffect = RenderEffect.createBlurEffect(
                                blurPx,
                                blurPx,
                                Shader.TileMode.CLAMP
                            ).asComposeRenderEffect()
                        }
                        drawContext.canvas.saveLayer(
                            androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                            androidx.compose.ui.graphics.Paint()
                        )
                        drawLayer(blurLayer)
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
                                    tier = LiquidGlassTier.ELEVATED_READABLE,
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

        var hostOriginInWindow by remember { mutableStateOf(Offset.Zero) }
        var cardSize by remember(entry.token) { mutableStateOf(IntSize.Zero) }

        if (entry.isBottomSheet) {
            val effectiveSheetDark = isDark || entry.forceDark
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
                        ambientColor = if (effectiveSheetDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                        spotColor = if (effectiveSheetDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                    )
                    .then(
                        if (liquidGlass) {
                            val dynamicOrigin = sheetOriginInWindow?.let { base ->
                                val baseSlide = (1f - pClamped) * sheetHeightPx
                                Offset(base.x, base.y + (baseSlide + sheetDragOffsetPx.value).coerceAtLeast(0f))
                            }
                            Modifier.liquidGlassPill(
                                shape = sheetShape,
                                fillColor = LiquidGlassStyle.sheetFill(cs, effectiveSheetDark),
                                isDark = effectiveSheetDark,
                                backdrop = backdrop,
                                tier = LiquidGlassTier.ELEVATED_READABLE,
                                cornerRadius = 28.dp,
                                tintColor = LiquidGlassStyle.floatingOpticalTint(cs, effectiveSheetDark),
                                explicitOriginInWindow = dynamicOrigin
                            )
                        } else {
                            Modifier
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

            val anchorTopRel = entry.anchorBoundsInWindow?.let { it.top - hostOriginInWindow.y }
            val startTopY = (anchorTopRel ?: (topSafePx + (availableH - totalBlockH).coerceAtLeast(0f) * 0.42f))
                .coerceIn(topSafePx, (bottomSafePx - estCardH).coerceAtLeast(topSafePx))
            val targetTopY = if (startTopY + totalBlockH > bottomSafePx) {
                (bottomSafePx - totalBlockH).coerceAtLeast(topSafePx)
            } else {
                startTopY
            }
            val animatedTopY = startTopY + (targetTopY - startTopY) * pClamped
            val menuTopY = animatedTopY + estCardH + gapPx
            val maxMenuHDp = with(density) { maxAllowedMenuH.toDp() }
            val cardShape = RoundedCornerShape(20.dp)
            val menuShape = RoundedCornerShape(24.dp)

            // Full-bleed edge-to-edge dim scrim (reaches y = 0 behind status bar & cutout)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOriginInWindow = it.positionInWindow() }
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
            val exactPreviewOrigin = Offset(
                x = hostOriginInWindow.x + sideMarginPx,
                y = hostOriginInWindow.y + animatedTopY
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(sideMarginPx.roundToInt(), animatedTopY.roundToInt()) }
                    .width(with(density) { (screenW - sideMarginPx * 2f).coerceAtLeast(1f).toDp() })
                    .onSizeChanged { peekCardSize = it }
                    .graphicsLayer {
                        val safeP = p.coerceAtLeast(0f)
                        val scale = 0.94f + 0.06f * safeP
                        scaleX = scale
                        scaleY = scale
                        alpha = (safeP / 0.35f).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .shadow(
                        elevation = if (liquidGlass) (if (isDark) 22.dp else 14.dp) * pClamped else 12.dp * pClamped,
                        shape = cardShape,
                        clip = false,
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.16f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
                    )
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
                                explicitOriginInWindow = exactPreviewOrigin
                            )
                        } else {
                            Modifier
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
            val exactMenuOrigin = Offset(
                x = hostOriginInWindow.x + sideMarginPx,
                y = hostOriginInWindow.y + menuTopY
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(sideMarginPx.roundToInt(), menuTopY.roundToInt()) }
                    .onSizeChanged { peekMenuSize = it }
                    .graphicsLayer {
                        val safeP = p.coerceAtLeast(0f)
                        scaleX = 0.48f + 0.52f * safeP
                        scaleY = 0.34f + 0.66f * safeP
                        alpha = (safeP / 0.48f).coerceIn(0f, 1f)
                        translationY = (1f - pClamped) * (-with(density) { 12.dp.toPx() })
                        transformOrigin = TransformOrigin(0.20f, 0.0f)
                    }
                    .widthIn(min = entry.minWidth, max = entry.maxWidth)
                    .heightIn(max = maxMenuHDp)
                    .shadow(
                        elevation = if (liquidGlass) (if (isDark) 20.dp else 12.dp) * pClamped else 10.dp * pClamped,
                        shape = menuShape,
                        clip = false,
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                    )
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
                                explicitOriginInWindow = exactMenuOrigin
                            )
                        } else {
                            Modifier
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
                                tier = LiquidGlassTier.ELEVATED_READABLE,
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
                                        tier = LiquidGlassTier.ELEVATED_READABLE,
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
    val reducedMotion = LocalReducedMotion.current
    val effectiveBackdrop = backdrop ?: LocalLiquidGlassOverlayBackdrop.current
    val interactionSource = remember { MutableInteractionSource() }
    val touchState = rememberLiquidGlassTouchState()
    val elasticScale by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.91f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lg_circle_scale"
    )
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
            .graphicsLayer {
                scaleX = elasticScale
                scaleY = elasticScale
            }
            .liquidGlassTouchObserver(touchState, enabled = enabled && liquidGlass)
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
                                    tier = LiquidGlassTier.ELEVATED_READABLE,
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
 * iOS 26 Apple Liquid Glass toggle switch for Settings & Equalizer screens.
 * - Supports both crisp tapping and 1:1 horizontal scrubbing across the capsule track.
 * - While pressed or dragged, the thumb smoothly elongates into a crystal-clear translucent
 *   liquid glass droplet with bright dual-angle specular rim highlights so the colored track
 *   shines right through it, then snaps back elastically to a crisp convex pill on release.
 * - When Liquid Glass is off, delegates directly to standard Material 3 [Switch].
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
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val latestChecked by rememberUpdatedState(checked)
    val latestOnChange by rememberUpdatedState(onCheckedChange)

    val trackWidthDp = 54.dp
    val trackHeightDp = 30.dp
    val innerPadDp = 3.dp
    val innerWidthDp = trackWidthDp - innerPadDp * 2
    val restThumbWidthDp = 24.dp
    val dropletThumbWidthDp = 34.dp
    val thumbHeightDp = 24.dp
    val innerWidthPx = with(density) { innerWidthDp.toPx() }
    val innerPadPx = with(density) { innerPadDp.toPx() }

    var isPressedOrDragging by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }

    LaunchedEffect(checked) {
        if (!isDragging) {
            dragFraction = if (checked) 1f else 0f
        }
    }

    val targetFraction = if (isDragging) dragFraction else if (checked) 1f else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (isDragging || reducedMotion) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "lg_switch_fraction"
    )
    val dropletProgress by animateFloatAsState(
        targetValue = if (isPressedOrDragging && enabled) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "lg_switch_droplet"
    )

    val visualChecked = animatedFraction >= 0.5f
    val trackColor by animateColorAsState(
        targetValue = when {
            visualChecked && isDark -> lerp(cs.primary, Color.White, 0.14f).copy(alpha = 0.78f)
            visualChecked -> cs.primary.copy(alpha = 0.84f)
            isDark -> Color.White.copy(alpha = 0.16f)
            else -> Color.Black.copy(alpha = 0.12f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "lg_switch_track"
    )

    val thumbWidthDp = restThumbWidthDp + (dropletThumbWidthDp - restThumbWidthDp) * dropletProgress
    val maxTravelDp = (innerWidthDp - thumbWidthDp).coerceAtLeast(0.dp)
    val thumbOffsetX = maxTravelDp * animatedFraction.coerceIn(0f, 1f)
    val dropletScaleY = 1f + 0.10f * dropletProgress

    val gestureModifier = if (enabled) {
        Modifier.pointerInput(innerWidthPx, innerPadPx) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                isPressedOrDragging = true
                var dragging = false
                var currentFrac = if (latestChecked) 1f else 0f
                dragFraction = currentFrac
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) {
                            val nextChecked = if (dragging) {
                                currentFrac >= 0.5f
                            } else {
                                !latestChecked
                            }
                            if (nextChecked != latestChecked) {
                                latestOnChange(nextChecked)
                            }
                            break
                        }
                        val dx = change.position.x - startX
                        if (!dragging && abs(dx) > slop * 0.55f) {
                            dragging = true
                            isDragging = true
                        }
                        if (dragging) {
                            change.consume()
                            val usablePx = (innerWidthPx - with(density) { dropletThumbWidthDp.toPx() }).coerceAtLeast(1f)
                            val rel = (change.position.x - innerPadPx - with(density) { (dropletThumbWidthDp * 0.5f).toPx() }) / usablePx
                            currentFrac = rel.coerceIn(0f, 1f)
                            dragFraction = currentFrac
                        }
                    }
                } finally {
                    isPressedOrDragging = false
                    isDragging = false
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .width(trackWidthDp)
            .height(trackHeightDp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(gestureModifier),
        contentAlignment = Alignment.CenterStart
    ) {
        // Capsule glass track
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(trackColor)
                .liquidGlassSheen(isDark = isDark, strength = if (visualChecked) 1.05f else 0.72f)
                .border(
                    border = LiquidGlassStyle.rimBorder(
                        isDark = isDark,
                        width = 0.9.dp,
                        strength = if (visualChecked) 1.15f else 0.85f
                    ),
                    shape = CircleShape
                )
        )

        // Thumb: crisp convex white pill at rest -> crystal-clear elongated Liquid Glass droplet on touch/drag
        val opaqueAlpha = (1f - dropletProgress * 0.80f).coerceIn(0.18f, 1f)
        Box(
            modifier = Modifier
                .padding(horizontal = innerPadDp)
                .offset(x = thumbOffsetX)
                .width(thumbWidthDp)
                .height(thumbHeightDp)
                .graphicsLayer {
                    scaleY = dropletScaleY
                }
                .shadow(
                    elevation = 4.dp + 4.dp * dropletProgress,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = opaqueAlpha),
                        0.55f to (if (isDark) Color(0xFFE6ECF6) else Color(0xFFF6F8FC)).copy(alpha = opaqueAlpha * 0.92f),
                        1.0f to (if (isDark) Color(0xFFCCD6E8) else Color(0xFFE4EAF4)).copy(alpha = opaqueAlpha * 0.88f)
                    )
                )
                .then(
                    if (dropletProgress > 0.02f) {
                        Modifier.drawWithContent {
                            drawContent()
                            // Crystal liquid dome specular highlights + subtle prismatic lens sheen inside droplet
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.42f * dropletProgress),
                                        Color(0xFFC8E4FF).copy(alpha = 0.14f * dropletProgress),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.34f, size.height * 0.24f),
                                    radius = size.width * 0.75f
                                )
                            )
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.22f to Color.White.copy(alpha = 0.88f * dropletProgress),
                                    0.78f to Color.White.copy(alpha = 0.88f * dropletProgress),
                                    1.0f to Color.Transparent
                                ),
                                start = Offset(0f, 1.5f),
                                end = Offset(size.width, 1.5f),
                                strokeWidth = 2.2f
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .border(
                    width = (0.85f + 0.55f * dropletProgress).dp,
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = (0.95f).coerceAtMost(1f)),
                        0.38f to Color.White.copy(alpha = 0.32f + 0.35f * dropletProgress),
                        0.72f to Color(0xFFAAD4FF).copy(alpha = 0.16f + 0.30f * dropletProgress),
                        1.0f to Color.White.copy(alpha = 0.55f + 0.35f * dropletProgress)
                    ),
                    shape = CircleShape
                )
        )
    }
}

