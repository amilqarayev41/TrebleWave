package com.amil.treblewave.ui.screens.profile

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.TenBandEqPreset
import com.amil.treblewave.media.TenBandEqualizerAudioProcessor
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    appPreferences: AppPreferences,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val settings by appPreferences.settings.collectAsStateWithLifecycle()
    val floatingBottomInset = LocalFloatingBottomInset.current
    val bands = settings.eqBandGainsDb
    val enabled = settings.eqEnabled

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TrebleWaveColors.Black)
            .statusBarsPadding()
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = MaterialSymbolsRounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TrebleWaveColors.White
                )
            }
            Text(
                text = strings.equalizer10BandTitle,
                fontFamily = InterFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TrebleWaveColors.White,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = appPreferences::resetEqualizerToFlat) {
                Text(
                    text = strings.actionReset,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White
                )
            }
        }

        HorizontalDivider(color = TrebleWaveColors.Gray20)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = floatingBottomInset + 28.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Master Enable Toggle Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = TrebleWaveColors.Gray20
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { appPreferences.setEqEnabled(!enabled) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.GraphicEq,
                        contentDescription = null,
                        tint = TrebleWaveColors.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.equalizerEnableLabel,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White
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
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = TrebleWaveColors.Gray80
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = appPreferences::setEqEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TrebleWaveColors.OnAccent,
                            checkedTrackColor = TrebleWaveColors.Accent,
                            uncheckedThumbColor = TrebleWaveColors.Gray80,
                            uncheckedTrackColor = TrebleWaveColors.Black,
                            uncheckedBorderColor = TrebleWaveColors.Gray40
                        )
                    )
                }
            }

            // 2. Presets Horizontal Strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.equalizerPresetsLabel,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.Gray80,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (settings.eqPresetName == TenBandEqPreset.CUSTOM_PRESET_NAME) {
                        PresetPillChip(
                            label = strings.equalizerCustomPreset,
                            selected = enabled,
                            onClick = { appPreferences.setEqEnabled(true) }
                        )
                    }
                    TenBandEqPreset.entries.forEach { preset ->
                        val isSelected = enabled && settings.eqPresetName.equals(preset.presetName, ignoreCase = true)
                        PresetPillChip(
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
                shape = RoundedCornerShape(18.dp),
                color = TrebleWaveColors.Gray20
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "+12 dB",
                            fontFamily = InterFontFamily,
                            fontSize = 10.sp,
                            color = TrebleWaveColors.Gray80
                        )
                        Text(
                            text = "0 dB",
                            fontFamily = InterFontFamily,
                            fontSize = 10.sp,
                            color = TrebleWaveColors.Gray80
                        )
                        Text(
                            text = "-12 dB",
                            fontFamily = InterFontFamily,
                            fontSize = 10.sp,
                            color = TrebleWaveColors.Gray80
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FrequencyResponseCurve(
                        gainsDb = bands,
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                    )
                }
            }

            // 4. 10-Band Vertical Graphic Equalizer Sliders
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.55f),
                shape = RoundedCornerShape(18.dp),
                color = TrebleWaveColors.Gray20
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 14.dp),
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

            // 5. Preamp Gain Slider (-6 dB to +6 dB)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.55f),
                shape = RoundedCornerShape(18.dp),
                color = TrebleWaveColors.Gray20
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.equalizerPreampLabel,
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White
                        )
                        val sign = if (settings.eqPreampDb > 0.05f) "+" else ""
                        Text(
                            text = String.format(Locale.US, "%s%.1f dB", sign, settings.eqPreampDb),
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.Accent
                        )
                    }
                    Slider(
                        value = settings.eqPreampDb,
                        onValueChange = { raw ->
                            val snapped = (raw * 2f).roundToInt() / 2f
                            appPreferences.setEqPreampDb(snapped)
                        },
                        valueRange = TenBandEqualizerAudioProcessor.MIN_PREAMP_DB..TenBandEqualizerAudioProcessor.MAX_PREAMP_DB,
                        colors = SliderDefaults.colors(
                            thumbColor = TrebleWaveColors.Accent,
                            activeTrackColor = TrebleWaveColors.Accent,
                            inactiveTrackColor = TrebleWaveColors.Gray40
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) TrebleWaveColors.Accent else TrebleWaveColors.Gray20)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) TrebleWaveColors.OnAccent else TrebleWaveColors.White,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun FrequencyResponseCurve(
    gainsDb: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = if (enabled) TrebleWaveColors.Accent else TrebleWaveColors.Gray80
    val gridColor = TrebleWaveColors.Gray40.copy(alpha = 0.55f)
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
    val activeColor = if (enabled) TrebleWaveColors.Accent else TrebleWaveColors.Gray80
    val trackColor = TrebleWaveColors.Gray40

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
            fontFamily = InterFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (gainDb != 0f && enabled) TrebleWaveColors.White else TrebleWaveColors.Gray80,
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
                val trackWidth = 4.dp.toPx()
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
                    color = TrebleWaveColors.Gray80.copy(alpha = 0.7f),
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

                // Thumb dot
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
            fontFamily = InterFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = TrebleWaveColors.Gray80,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
