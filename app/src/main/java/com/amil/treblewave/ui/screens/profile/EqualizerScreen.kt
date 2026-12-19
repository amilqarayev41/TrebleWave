package com.amil.treblewave.ui.screens.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.TenBandEqPreset
import com.amil.treblewave.media.TenBandEqualizerAudioProcessor
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassSwitch
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.horizontalEdgeFade
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    appPreferences: AppPreferences,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded, onBack = onBack)

    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val eqBackdrop = rememberLiquidGlassBackdropState()
    val strings = LocalAppStrings.current
    val settings by appPreferences.settings.collectAsStateWithLifecycle()
    val floatingBottomInset = LocalFloatingBottomInset.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTop + 62.dp
    val bands = settings.eqBandGainsDb
    val enabled = settings.eqEnabled
    val eqScrollState = rememberScrollState()
    val eqDensity = androidx.compose.ui.platform.LocalDensity.current
    val eqBlurRampPx = with(eqDensity) { 28.dp.toPx() }.coerceAtLeast(1f)
    val eqScrollBlurStrength = (eqScrollState.value.toFloat() / eqBlurRampPx).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(eqBackdrop, enabled = liquidGlass || progressiveBlurTopBar)
                .verticalScroll(eqScrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarClearance + 10.dp,
                    bottom = floatingBottomInset + 28.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Official M3 Main Switch Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = if (enabled) cs.primaryContainer else cs.surfaceContainerHigh
            ) {
                val bannerContentColor = if (enabled) cs.onPrimaryContainer else cs.onSurface
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { appPreferences.setEqEnabled(!enabled) }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.GraphicEq,
                        contentDescription = null,
                        tint = bannerContentColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.equalizerEnableLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = bannerContentColor
                        )
                        Text(
                            text = if (enabled) {
                                val presetDisplay = if (settings.eqPresetName == TenBandEqPreset.CUSTOM_PRESET_NAME) {
                                    strings.equalizerCustomPreset
                                } else {
                                    settings.eqPresetName
                                }
                                "Active • $presetDisplay (31 Hz – 16 kHz)"
                            } else {
                                "Bypassed • 10-band DSP ready"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerContentColor.copy(alpha = 0.78f)
                        )
                    }
                    LiquidGlassSwitch(
                        checked = enabled,
                        onCheckedChange = appPreferences::setEqEnabled
                    )
                }
            }

            // 2. Presets Horizontal M3 FilterChip Strip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.equalizerPresetsLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                val presetsScrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalEdgeFade(presetsScrollState)
                        .horizontalScroll(presetsScrollState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (settings.eqPresetName == TenBandEqPreset.CUSTOM_PRESET_NAME) {
                        PresetFilterChip(
                            label = strings.equalizerCustomPreset,
                            selected = enabled,
                            onClick = { appPreferences.setEqEnabled(true) }
                        )
                    }
                    TenBandEqPreset.entries.forEach { preset ->
                        val isSelected = enabled && settings.eqPresetName.equals(preset.presetName, ignoreCase = true)
                        PresetFilterChip(
                            label = preset.presetName,
                            selected = isSelected,
                            onClick = { appPreferences.applyEqPreset(preset) }
                        )
                    }
                }
            }

            // 3. Real-Time Frequency Response Curve Visualizer
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.45f),
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "+12 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "0 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "-12 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FrequencyResponseCurve(
                        gainsDb = bands,
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp)
                    )
                }
            }

            // 4. 10-Band Vertical Graphic Equalizer Sliders
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.55f),
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (bandIdx in 0 until TenBandEqualizerAudioProcessor.BAND_COUNT) {
                        val gainDb = bands.getOrElse(bandIdx) { 0f }
                        val freqLabel = TenBandEqualizerAudioProcessor.BAND_LABELS[bandIdx]
                        VerticalEqBandColumn(
                            freqLabel = freqLabel,
                            gainDb = gainDb,
                            enabled = enabled,
                            onGainChange = { newGain ->
                                appPreferences.setEqBandGain(bandIdx, newGain)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5. Manual Preamp Slider (-24 dB .. +24 dB)
            val preampDb = settings.eqPreampDb.coerceIn(
                TenBandEqualizerAudioProcessor.MIN_PREAMP_DB,
                TenBandEqualizerAudioProcessor.MAX_PREAMP_DB
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.55f),
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.equalizerPreampLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        val preampLabel = when {
                            preampDb > 0.05f -> String.format(Locale.US, "+%.1f dB", preampDb)
                            preampDb < -0.05f -> String.format(Locale.US, "%.1f dB", preampDb)
                            else -> "0.0 dB"
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (enabled && kotlin.math.abs(preampDb) > 0.05f) {
                                cs.primaryContainer
                            } else {
                                cs.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = enabled && kotlin.math.abs(preampDb) > 0.05f) {
                                    appPreferences.setEqPreampDb(0f)
                                }
                        ) {
                            Text(
                                text = preampLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (enabled && kotlin.math.abs(preampDb) > 0.05f) {
                                    cs.onPrimaryContainer
                                } else {
                                    cs.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Slider(
                        value = preampDb,
                        onValueChange = { raw ->
                            val snapped = (raw * 2f).roundToInt() / 2f
                            appPreferences.setEqPreampDb(
                                if (kotlin.math.abs(snapped) < 0.25f) 0f else snapped
                            )
                        },
                        valueRange = TenBandEqualizerAudioProcessor.MIN_PREAMP_DB..TenBandEqualizerAudioProcessor.MAX_PREAMP_DB,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "-24 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "0 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "+24 dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Progressive Blur Top App Bar overlay (ramps from 0 at scroll 0 so Enable Equalizer stays sharp)
        ProgressiveBlurTopBarOverlay(
            backdrop = eqBackdrop,
            enabled = progressiveBlurTopBar,
            solidFallbackColor = cs.background.copy(alpha = 0.96f),
            extraFadeHeight = 20.dp,
            blurRadius = 26.dp,
            blurStrength = if (progressiveBlurTopBar) eqScrollBlurStrength else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = CircleShape,
                                        fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark),
                                        isDark = isDark,
                                        backdrop = eqBackdrop,
                                        cornerRadius = 21.dp,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark)
                                    )
                                } else {
                                    Modifier.clip(CircleShape)
                                }
                            )
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.ArrowBack,
                            contentDescription = "Back",
                            tint = if (isDark) Color.White else Color(0xFF111111),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.equalizer10BandTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassActionPillButton(
                        onClick = appPreferences::resetEqualizerToFlat,
                        backdrop = eqBackdrop,
                        height = 36.dp,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        contentColor = cs.primary
                    ) {
                        Text(
                            text = strings.actionReset,
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary
                        )
                    }
                }
                if (!progressiveBlurTopBar) {
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun PresetFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false
            )
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = cs.surfaceContainerLow,
            labelColor = cs.onSurfaceVariant,
            selectedContainerColor = cs.primaryContainer,
            selectedLabelColor = cs.onPrimaryContainer
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = cs.outlineVariant.copy(alpha = 0.55f),
            selectedBorderColor = Color.Transparent
        )
    )
}

@Composable
private fun FrequencyResponseCurve(
    gainsDb: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val lineColor = if (enabled) cs.primary else cs.onSurfaceVariant
    val gridColor = cs.outlineVariant.copy(alpha = 0.6f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padY = 10f
        val usableH = (h - padY * 2f).coerceAtLeast(1f)
        val centerY = padY + usableH / 2f

        // Horizontal grid lines (+12, 0, -12 dB)
        drawLine(gridColor, Offset(0f, padY), Offset(w, padY), strokeWidth = 1f)
        drawLine(gridColor.copy(alpha = 0.85f), Offset(0f, centerY), Offset(w, centerY), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(0f, h - padY), Offset(w, h - padY), strokeWidth = 1f)

        val count = TenBandEqualizerAudioProcessor.BAND_COUNT
        val points = List(count) { i ->
            val gain = gainsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f)
            val x = if (count <= 1) w / 2f else (i.toFloat() / (count - 1)) * w
            val norm = (12f - gain) / 24f // 0 at +12dB, 0.5 at 0dB, 1 at -12dB
            val y = padY + norm * usableH
            Offset(x, y)
        }

        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(points.last().x, centerY)
            lineTo(points.first().x, centerY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.24f),
                    lineColor.copy(alpha = 0.03f)
                )
            )
        )
        drawPath(
            path = strokePath,
            color = lineColor,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
        points.forEach { pt ->
            drawCircle(
                color = lineColor,
                radius = 4.5f,
                center = pt
            )
        }
    }
}

@Composable
private fun VerticalEqBandColumn(
    freqLabel: String,
    gainDb: Float,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val activeColor = if (enabled) cs.primary else cs.onSurfaceVariant
    val trackColor = cs.surfaceContainerHighest
    val notchColor = cs.outlineVariant

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val roundedInt = gainDb.roundToInt()
        val gainLabel = when {
            roundedInt > 0 -> "+$roundedInt"
            else -> "$roundedInt"
        }
        Text(
            text = gainLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (gainDb != 0f && enabled) cs.primary else cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
                .pointerInput(freqLabel) {
                    fun updateFromY(yPx: Float) {
                        val pad = 12f
                        val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                        val fraction = ((yPx - pad) / usable).coerceIn(0f, 1f)
                        val rawDb = 12f - (fraction * 24f)
                        val snapped = (rawDb * 2f).roundToInt() / 2f
                        onGainChange(snapped.coerceIn(-12f, 12f))
                    }
                    detectTapGestures { offset ->
                        updateFromY(offset.y)
                    }
                }
                .pointerInput(freqLabel) {
                    fun updateFromY(yPx: Float) {
                        val pad = 12f
                        val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                        val fraction = ((yPx - pad) / usable).coerceIn(0f, 1f)
                        val rawDb = 12f - (fraction * 24f)
                        val snapped = (rawDb * 2f).roundToInt() / 2f
                        onGainChange(snapped.coerceIn(-12f, 12f))
                    }
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            updateFromY(change.position.y)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackWidth = 4.5.dp.toPx()
                val centerX = size.width / 2f
                val padY = 12f
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val midY = padY + usableH / 2f

                // Background rail
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(centerX - trackWidth / 2f, padY),
                    size = Size(trackWidth, usableH),
                    cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                )

                // Subtle 0 dB center notch
                drawLine(
                    color = notchColor,
                    start = Offset(centerX - 6.dp.toPx(), midY),
                    end = Offset(centerX + 6.dp.toPx(), midY),
                    strokeWidth = 1.5f
                )

                // Active fill between 0 dB center line and thumb
                val norm = (12f - gainDb.coerceIn(-12f, 12f)) / 24f
                val thumbY = padY + norm * usableH
                val topY = minOf(midY, thumbY)
                val fillH = kotlin.math.abs(thumbY - midY)
                if (fillH > 0.5f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(centerX - trackWidth / 2f, topY),
                        size = Size(trackWidth, fillH),
                        cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    )
                }

                // M3 Thumb dot
                drawCircle(
                    color = activeColor,
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

