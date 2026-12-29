package com.amil.treblewave.ui.screens.profile

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.AppleMusicPink
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassBottomSheet
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.resolveAccentColor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class AccentColorPreset(
    val argb: Int,
    val isMonochrome: Boolean = false
)

private val ACCENT_PRESETS = listOf(
    AccentColorPreset(AppPreferences.DEFAULT_ACCENT_COLOR_ARGB), // Apple Music Pink #FA2D48
    AccentColorPreset(AppPreferences.MONOCHROME_ACCENT_ARGB, isMonochrome = true),
    AccentColorPreset(0xFFFF5E3A.toInt()), // Coral Orange
    AccentColorPreset(0xFFFFB300.toInt()), // Amber Gold
    AccentColorPreset(0xFF30D158.toInt()), // Emerald Green
    AccentColorPreset(0xFF0A84FF.toInt()), // Apple Blue
    AccentColorPreset(0xFF5E5CE6.toInt()), // Indigo
    AccentColorPreset(0xFFBF5AF2.toInt())  // Violet
)

@Composable
internal fun AccentColorPickerSheet(
    currentAccentArgb: Int,
    onAccentChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current

    fun argbToHsv(argb: Int): Triple<Float, Float, Float> {
        val resolved = if (argb == AppPreferences.MONOCHROME_ACCENT_ARGB) {
            AppPreferences.DEFAULT_ACCENT_COLOR_ARGB
        } else {
            (0xFF000000L or (argb.toLong() and 0x00FFFFFFL)).toInt()
        }
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(resolved, hsv)
        return Triple(hsv[0], hsv[1], hsv[2].coerceIn(0.35f, 1f))
    }

    val initialHsv = remember(currentAccentArgb) { argbToHsv(currentAccentArgb) }
    var hue by remember { mutableFloatStateOf(initialHsv.first) }
    var saturation by remember { mutableFloatStateOf(initialHsv.second) }
    var brightness by remember { mutableFloatStateOf(initialHsv.third) }
    var isMonochromeSelected by remember {
        mutableStateOf(currentAccentArgb == AppPreferences.MONOCHROME_ACCENT_ARGB)
    }

    val activeColor = if (isMonochromeSelected) {
        resolveAccentColor(AppPreferences.MONOCHROME_ACCENT_ARGB, isDark)
    } else {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    }
    val hexLabel = when {
        isMonochromeSelected -> strings.accentColorMonochrome
        activeColor.toArgb() == AppPreferences.DEFAULT_ACCENT_COLOR_ARGB -> strings.accentColorApplePink
        else -> String.format(Locale.US, "#%06X", activeColor.toArgb() and 0x00FFFFFF)
    }
    val isDefaultPink = !isMonochromeSelected &&
        (activeColor.toArgb() and 0x00FFFFFF) == (AppPreferences.DEFAULT_ACCENT_COLOR_ARGB and 0x00FFFFFF)

    fun emitHsvColor(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        saturation = s.coerceIn(0f, 1f)
        brightness = v.coerceIn(0.35f, 1f)
        isMonochromeSelected = false
        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
        onAccentChange(argb)
    }

    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: Title + live swatch badge + Reset to Apple Music Pink
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(activeColor, CircleShape)
                        .border(
                            width = 1.5.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.22f),
                            shape = CircleShape
                        )
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.accentColorTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Text(
                        text = hexLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                LiquidGlassActionPillButton(
                    onClick = {
                        val defHsv = argbToHsv(AppPreferences.DEFAULT_ACCENT_COLOR_ARGB)
                        hue = defHsv.first
                        saturation = defHsv.second
                        brightness = defHsv.third
                        isMonochromeSelected = false
                        onAccentChange(AppPreferences.DEFAULT_ACCENT_COLOR_ARGB)
                    },
                    enabled = !isDefaultPink,
                    height = 34.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = strings.lyricsOffsetReset,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Interactive 2D HSV Color Wheel (pure GPU sweep + radial gradient for locked 120fps)
            val sweepHueColors = remember {
                listOf(
                    Color(0xFFFF0000), // 0° Red
                    Color(0xFFFFFF00), // 60° Yellow
                    Color(0xFF00FF00), // 120° Green
                    Color(0xFF00FFFF), // 180° Cyan
                    Color(0xFF0000FF), // 240° Blue
                    Color(0xFFFF00FF), // 300° Magenta
                    Color(0xFFFF0000)  // 360° Red
                )
            }
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            fun handleOffset(pos: Offset) {
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f
                                val maxR = minOf(cx, cy).coerceAtLeast(1f)
                                val dx = pos.x - cx
                                val dy = pos.y - cy
                                val dist = hypot(dx, dy)
                                val sat = (dist / maxR).coerceIn(0f, 1f)
                                var angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                                if (angleDeg < 0f) angleDeg += 360f
                                emitHsvColor(angleDeg, sat, brightness)
                            }
                            handleOffset(down.position)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) break
                                handleOffset(change.position)
                                change.consume()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension * 0.5f
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)

                    // 1. Hue sweep
                    drawCircle(
                        brush = Brush.sweepGradient(colors = sweepHueColors, center = center),
                        radius = radius,
                        center = center
                    )
                    // 2. White saturation center fade
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                    // 3. Brightness attenuation
                    if (brightness < 0.999f) {
                        drawCircle(
                            color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.65f)),
                            radius = radius,
                            center = center
                        )
                    }
                    // 4. Crisp outer bezel stroke
                    drawCircle(
                        color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f),
                        radius = radius - 1.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    // 5. Draggable color thumb (hidden only when Monochrome preset is active)
                    if (!isMonochromeSelected) {
                        val angleRad = hue * PI / 180.0
                        val thumbR = (radius - 13.dp.toPx()).coerceAtLeast(1f) * saturation
                        val thumbCenter = Offset(
                            x = center.x + (cos(angleRad) * thumbR).toFloat(),
                            y = center.y + (sin(angleRad) * thumbR).toFloat()
                        )
                        val knobRadius = 13.dp.toPx()
                        // Subtle shadow ring
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.42f),
                            radius = knobRadius + 1.5.dp.toPx(),
                            center = thumbCenter
                        )
                        // Fill with live selected color
                        drawCircle(
                            color = activeColor,
                            radius = knobRadius,
                            center = thumbCenter
                        )
                        // Crisp white ring
                        drawCircle(
                            color = Color.White,
                            radius = knobRadius,
                            center = thumbCenter,
                            style = Stroke(width = 2.6.dp.toPx())
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Brightness slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.accentColorBrightness,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant
                )
                val brightThumbColor = if (isMonochromeSelected) AppleMusicPink else activeColor
                Slider(
                    value = brightness,
                    onValueChange = { nextV ->
                        emitHsvColor(hue, saturation, nextV)
                    },
                    valueRange = 0.35f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = brightThumbColor,
                        activeTrackColor = brightThumbColor,
                        inactiveTrackColor = cs.onSurface.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick preset swatches (Apple Music Pink default + Monochrome + curated vibrant accents)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ACCENT_PRESETS.forEach { preset ->
                    val isSelected = if (preset.isMonochrome) {
                        isMonochromeSelected
                    } else {
                        !isMonochromeSelected &&
                            (activeColor.toArgb() and 0x00FFFFFF) == (preset.argb and 0x00FFFFFF)
                    }
                    val swatchColor = Color(preset.argb)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .then(
                                if (preset.isMonochrome) {
                                    Modifier.background(
                                        Brush.linearGradient(
                                            0.0f to Color.White,
                                            0.49f to Color.White,
                                            0.51f to Color(0xFF141416),
                                            1.0f to Color(0xFF141416)
                                        ),
                                        CircleShape
                                    )
                                } else {
                                    Modifier.background(swatchColor, CircleShape)
                                }
                            )
                            .border(
                                width = if (isSelected) 2.2.dp else 1.dp,
                                color = when {
                                    isSelected && isDark -> Color.White
                                    isSelected -> Color.Black
                                    isDark -> Color.White.copy(alpha = 0.24f)
                                    else -> Color.Black.copy(alpha = 0.16f)
                                },
                                shape = CircleShape
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (preset.isMonochrome) {
                                    isMonochromeSelected = true
                                    onAccentChange(AppPreferences.MONOCHROME_ACCENT_ARGB)
                                } else {
                                    val hsv = argbToHsv(preset.argb)
                                    hue = hsv.first
                                    saturation = hsv.second
                                    brightness = hsv.third
                                    isMonochromeSelected = false
                                    onAccentChange(preset.argb)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            val checkTint = when {
                                preset.isMonochrome -> if (isDark) Color.Black else Color.White
                                swatchColor.luminance() > 0.56f -> Color.Black
                                else -> Color.White
                            }
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = null,
                                tint = checkTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            LiquidGlassActionPillButton(
                onClick = onDismiss,
                primary = true,
                height = 44.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.actionDone,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
