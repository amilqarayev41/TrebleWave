package com.amil.treblewave.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Global toggle for TrebleWave's Liquid Glass UI/UX styling across floating chrome,
 * navigation bars, mini-player pill, chips, cards, menus, dialogs, and player controls.
 */
val LocalLiquidGlassEnabled = compositionLocalOf { false }

/**
 * Translucent refractive Liquid Glass styling primitives engineered for locked 60/120Hz fluidity:
 * - Translucent tinted glass body with ambient light refraction
 * - Directional specular rim border (top-left bright gleam -> soft bottom-right bounce)
 * - Soft upper-edge glass sheen overlay
 */
object LiquidGlassStyle {

    fun floatingBarFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF1A1D24), 0.32f).copy(alpha = 0.66f)
        } else {
            lerp(cs.surfaceContainerHigh, Color.White, 0.52f).copy(alpha = 0.72f)
        }
    }

    fun cardFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerLow, Color(0xFF181B22), 0.25f).copy(alpha = 0.68f)
        } else {
            lerp(cs.surfaceContainerLow, Color.White, 0.48f).copy(alpha = 0.76f)
        }
    }

    fun dialogFill(cs: ColorScheme, isDark: Boolean): Color {
        return if (isDark) {
            lerp(cs.surfaceContainerHigh, Color(0xFF161920), 0.30f).copy(alpha = 0.84f)
        } else {
            lerp(cs.surfaceContainerHigh, Color.White, 0.45f).copy(alpha = 0.88f)
        }
    }

    fun chipFill(cs: ColorScheme, isDark: Boolean, selected: Boolean): Color {
        return when {
            selected && isDark -> lerp(cs.secondaryContainer, Color.White, 0.14f).copy(alpha = 0.68f)
            selected -> lerp(cs.secondaryContainer, Color.White, 0.22f).copy(alpha = 0.80f)
            isDark -> cs.surfaceContainerHigh.copy(alpha = 0.56f)
            else -> lerp(cs.surfaceContainerHigh, Color.White, 0.45f).copy(alpha = 0.68f)
        }
    }

    fun activeNavLensBrush(cs: ColorScheme, isDark: Boolean): Brush {
        return if (isDark) {
            Brush.verticalGradient(
                0.0f to lerp(cs.secondaryContainer, Color.White, 0.24f).copy(alpha = 0.58f),
                0.48f to cs.secondaryContainer.copy(alpha = 0.42f),
                1.0f to lerp(cs.secondaryContainer, Color.White, 0.10f).copy(alpha = 0.48f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.86f),
                0.50f to lerp(cs.secondaryContainer, Color.White, 0.28f).copy(alpha = 0.74f),
                1.0f to cs.secondaryContainer.copy(alpha = 0.68f)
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
                    0.0f to Color.White.copy(alpha = (0.34f * s).coerceAtMost(0.65f)),
                    0.35f to Color.White.copy(alpha = (0.12f * s).coerceAtMost(0.35f)),
                    0.72f to Color.White.copy(alpha = (0.06f * s).coerceAtMost(0.25f)),
                    1.0f to Color.White.copy(alpha = (0.20f * s).coerceAtMost(0.45f))
                )
            )
        } else {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (0.85f * s).coerceAtMost(0.95f)),
                    0.45f to Color.White.copy(alpha = (0.36f * s).coerceAtMost(0.60f)),
                    0.82f to Color.Black.copy(alpha = (0.08f * s).coerceAtMost(0.18f)),
                    1.0f to Color.White.copy(alpha = (0.55f * s).coerceAtMost(0.80f))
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
                0.0f to Color.White.copy(alpha = (0.18f * s).coerceAtMost(0.35f)),
                0.28f to Color.White.copy(alpha = (0.04f * s).coerceAtMost(0.12f)),
                0.76f to Color.Transparent,
                1.0f to Color.White.copy(alpha = (0.07f * s).coerceAtMost(0.18f))
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.46f * s).coerceAtMost(0.70f)),
                0.34f to Color.White.copy(alpha = (0.10f * s).coerceAtMost(0.24f)),
                0.78f to Color.Transparent,
                1.0f to Color.White.copy(alpha = (0.18f * s).coerceAtMost(0.35f))
            )
        }
    }
}

/**
 * Adds a lightweight GPU specular glass sheen overlay over a clipped surface without
 * allocating offscreen layers or hurting 120Hz scroll frame times.
 */
fun Modifier.liquidGlassSheen(
    isDark: Boolean,
    strength: Float = 1f
): Modifier = this.drawWithContent {
    drawContent()
    if (strength > 0.01f) {
        drawRect(brush = LiquidGlassStyle.sheenBrush(isDark = isDark, strength = strength))
        // Subtle crisp upper specular highlight line
        val topHighlightAlpha = (if (isDark) 0.24f else 0.60f) * strength.coerceIn(0f, 1f)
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
 * Full Liquid Glass modifier for pill controls, buttons, and floating containers.
 */
@Composable
fun Modifier.liquidGlassPill(
    shape: Shape,
    fillColor: Color,
    isDark: Boolean,
    borderWidth: Dp = 1.dp,
    strength: Float = 1f
): Modifier {
    return this
        .clip(shape)
        .background(fillColor, shape)
        .liquidGlassSheen(isDark = isDark, strength = strength)
        .border(LiquidGlassStyle.rimBorder(isDark = isDark, width = borderWidth, strength = strength), shape)
}
