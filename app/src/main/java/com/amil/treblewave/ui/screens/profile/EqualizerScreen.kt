package com.amil.treblewave.ui.screens.profile

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.ParametricEqPreset
import com.amil.treblewave.data.preferences.TenBandEqPreset
import com.amil.treblewave.media.EqMode
import com.amil.treblewave.media.FilterType
import com.amil.treblewave.media.ParametricBand
import com.amil.treblewave.media.TenBandEqualizerAudioProcessor
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.KyantLiquidSlider
import com.amil.treblewave.ui.theme.KyantVerticalLiquidEqSlider
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassSwitch
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.horizontalEdgeFade
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt

private const val GRAPH_MIN_FREQ = 20.0
private const val GRAPH_MAX_FREQ = 20_000.0
private const val GRAPH_MIN_DB = -15f
private const val GRAPH_MAX_DB = 15f
private val GRAPH_FREQ_TICKS = listOf(
    20.0 to "20",
    50.0 to "50",
    100.0 to "100",
    200.0 to "200",
    500.0 to "500",
    1000.0 to "1k",
    2000.0 to "2k",
    5000.0 to "5k",
    10000.0 to "10k",
    20000.0 to "20k"
)
private val GRAPH_DB_TICKS = listOf(15f, 10f, 5f, 0f, -5f, -10f, -15f)
private val GRAPH_DB_LABELS = listOf(15f to "+15", 0f to "0", -15f to "-15")

private fun freqToNorm(freqHz: Float): Float {
    val safe = freqHz.toDouble().coerceIn(GRAPH_MIN_FREQ, GRAPH_MAX_FREQ)
    val minLog = ln(GRAPH_MIN_FREQ)
    val maxLog = ln(GRAPH_MAX_FREQ)
    return ((ln(safe) - minLog) / (maxLog - minLog)).toFloat().coerceIn(0f, 1f)
}

private fun normToFreq(norm: Float): Float {
    val clamped = norm.coerceIn(0f, 1f).toDouble()
    val minLog = ln(GRAPH_MIN_FREQ)
    val maxLog = ln(GRAPH_MAX_FREQ)
    return exp(minLog + (maxLog - minLog) * clamped).toFloat().coerceIn(
        TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_FREQ_HZ,
        TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_FREQ_HZ
    )
}

private fun qToNorm(q: Float): Float {
    val minLog = ln(TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_Q.toDouble())
    val maxLog = ln(TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_Q.toDouble())
    val safe = q.toDouble().coerceIn(
        TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_Q.toDouble(),
        TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_Q.toDouble()
    )
    return ((ln(safe) - minLog) / (maxLog - minLog)).toFloat().coerceIn(0f, 1f)
}

private fun normToQ(norm: Float): Float {
    val minLog = ln(TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_Q.toDouble())
    val maxLog = ln(TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_Q.toDouble())
    val clamped = norm.coerceIn(0f, 1f).toDouble()
    val raw = exp(minLog + (maxLog - minLog) * clamped).toFloat()
    val rounded = (raw * 100f).roundToInt() / 100f
    return rounded.coerceIn(
        TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_Q,
        TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_Q
    )
}

private fun formatFrequency(freqHz: Float): String {
    return when {
        freqHz >= 10_000f -> String.format(Locale.US, "%.1f kHz", freqHz / 1000f)
        freqHz >= 1_000f -> String.format(Locale.US, "%.2f kHz", freqHz / 1000f)
        else -> "${freqHz.roundToInt()} Hz"
    }
}

private fun formatSignedDb(db: Float): String = when {
    db > 0.05f -> String.format(Locale.US, "+%.1f dB", db)
    db < -0.05f -> String.format(Locale.US, "%.1f dB", db)
    else -> "0.0 dB"
}

private fun formatQ(q: Float): String = String.format(Locale.US, "%.2f", q)

private fun stepFrequency(currentHz: Float, deltaSign: Int): Float {
    val step = when {
        currentHz < 60f -> 1f
        currentHz < 200f -> 5f
        currentHz < 1000f -> 10f
        currentHz < 5000f -> 50f
        else -> 250f
    }
    return (currentHz + deltaSign * step).coerceIn(
        TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_FREQ_HZ,
        TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_FREQ_HZ
    )
}

private fun stepQ(currentQ: Float, deltaSign: Int): Float {
    val step = when {
        currentQ < 1.0f -> 0.05f
        currentQ < 4.0f -> 0.1f
        else -> 0.5f
    }
    val next = ((currentQ + deltaSign * step) * 100f).roundToInt() / 100f
    return next.coerceIn(
        TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_Q,
        TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_Q
    )
}

@Composable
fun EqualizerScreen(
    appPreferences: AppPreferences,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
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

    val enabled = settings.eqEnabled
    val eqMode = settings.eqMode
    val graphicBands = settings.eqBandGainsDb
    val parametricBands = settings.parametricBands
    val autoPreamp = settings.eqAutoPreamp
    val preampDb = settings.eqPreampDb.coerceIn(
        TenBandEqualizerAudioProcessor.MIN_PREAMP_DB,
        TenBandEqualizerAudioProcessor.MAX_PREAMP_DB
    )

    var selectedBandId by rememberSaveable {
        mutableIntStateOf(parametricBands.firstOrNull()?.id ?: 1)
    }
    LaunchedEffect(parametricBands) {
        if (parametricBands.none { it.id == selectedBandId }) {
            selectedBandId = parametricBands.firstOrNull()?.id ?: 1
        }
    }

    val autoReductionDb = remember(enabled, eqMode, autoPreamp, graphicBands, parametricBands) {
        if (enabled && autoPreamp) {
            TenBandEqualizerAudioProcessor.computeAutoPreampReductionDb(
                mode = eqMode,
                graphicBandsDb = graphicBands,
                parametricBands = parametricBands
            )
        } else {
            0f
        }
    }

    val eqScrollState = rememberScrollState()
    val eqDensity = LocalDensity.current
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
            // Scrollable Page Title + Reset row (scrolls away naturally; only Back button stays pinned)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.equalizerTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassActionPillButton(
                    onClick = {
                        appPreferences.resetEqualizerToFlat()
                        if (eqMode == EqMode.PARAMETRIC) {
                            selectedBandId = ParametricEqPreset.FLAT.bands.first().id
                        }
                    },
                    height = 36.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    contentColor = cs.primary
                ) {
                    Text(
                        text = strings.actionReset,
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary
                    )
                }
            }

            // 1. Master EQ Enabled Switch Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = if (enabled) cs.primaryContainer else cs.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (enabled) cs.primary.copy(alpha = 0.24f) else cs.outlineVariant.copy(alpha = 0.30f)
                )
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
                        imageVector = MaterialSymbolsRounded.Faders,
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
                        val statusText = if (enabled) {
                            if (eqMode == EqMode.GRAPHIC) {
                                val presetDisplay = if (settings.eqPresetName == TenBandEqPreset.CUSTOM_PRESET_NAME) {
                                    strings.equalizerCustomPreset
                                } else {
                                    settings.eqPresetName
                                }
                                "${strings.eqStatusActive} • ${strings.eqModeGraphic} • $presetDisplay (31 Hz – 16 kHz)"
                            } else {
                                val activeCount = parametricBands.count { it.enabled }
                                val presetDisplay = if (settings.parametricPresetName == ParametricEqPreset.CUSTOM_PRESET_NAME) {
                                    strings.equalizerCustomPreset
                                } else {
                                    settings.parametricPresetName
                                }
                                "${strings.eqStatusActive} • ${strings.eqModeParametric} • $presetDisplay ($activeCount/${parametricBands.size} ${strings.eqBandsUnit})"
                            }
                        } else {
                            if (eqMode == EqMode.GRAPHIC) {
                                "${strings.eqStatusBypassed} • ${strings.eqGraphicReady}"
                            } else {
                                "${strings.eqStatusBypassed} • ${strings.eqParametricReady}"
                            }
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerContentColor.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LiquidGlassSwitch(
                        checked = enabled,
                        onCheckedChange = appPreferences::setEqEnabled
                    )
                }
            }

            // 2. Frosted Segmented Mode Switcher (Graphic EQ | Parametric EQ)
            EqModeSegmentedPill(
                selectedMode = eqMode,
                onSelectMode = appPreferences::setEqMode
            )

            if (eqMode == EqMode.GRAPHIC) {
                // --- Graphic EQ Mode ---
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
                            val isSelected = enabled &&
                                settings.eqPresetName.equals(preset.presetName, ignoreCase = true)
                            PresetFilterChip(
                                label = preset.presetName,
                                selected = isSelected,
                                onClick = { appPreferences.applyEqPreset(preset) }
                            )
                        }
                    }
                }

                // Real-Time 10-Band Curve Visualizer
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
                            Text("+12 dB", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text("0 dB", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text("-12 dB", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FrequencyResponseCurve(
                            gainsDb = graphicBands,
                            enabled = enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                        )
                    }
                }

                // 10-Band Vertical Graphic Equalizer Sliders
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
                            val gainDb = graphicBands.getOrElse(bandIdx) { 0f }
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

                // Shared Preamp & Auto-Gain Card (Graphic mode)
                PreampAndBandActionsCard(
                    enabled = enabled,
                    preampDb = preampDb,
                    autoPreamp = autoPreamp,
                    autoReductionDb = autoReductionDb,
                    preampLabelTitle = strings.equalizerPreampLabel,
                    showParametricActions = false,
                    canAddBand = false,
                    bandCount = 0,
                    onPreampChange = appPreferences::setEqPreampDb,
                    onAutoPreampChange = appPreferences::setEqAutoPreamp,
                    onAddBand = {},
                    onResetToFlat = appPreferences::resetEqualizerToFlat
                )
            } else {
                // --- Parametric EQ Mode ---
                val selectedIndex = parametricBands.indexOfFirst { it.id == selectedBandId }
                    .coerceAtLeast(0)
                val selectedBand = parametricBands.getOrElse(selectedIndex) {
                    ParametricEqPreset.FLAT.bands.first()
                }

                // Built-in Manual Parametric Presets Strip (NO AutoEQ, NO import)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.equalizerPresetsLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    val paraPresetsScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalEdgeFade(paraPresetsScroll)
                            .horizontalScroll(paraPresetsScroll),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isCustomActive = enabled && settings.parametricPresetName.equals(
                            ParametricEqPreset.CUSTOM_PRESET_NAME,
                            ignoreCase = true
                        )
                        PresetFilterChip(
                            label = strings.equalizerCustomPreset,
                            selected = isCustomActive,
                            onClick = { appPreferences.setEqEnabled(true) }
                        )
                        ParametricEqPreset.entries.forEach { preset ->
                            val isSelected = enabled && settings.parametricPresetName.equals(
                                preset.presetName,
                                ignoreCase = true
                            )
                            PresetFilterChip(
                                label = preset.presetName,
                                selected = isSelected,
                                onClick = {
                                    appPreferences.applyParametricPreset(preset)
                                    selectedBandId = preset.bands.firstOrNull()?.id ?: 1
                                }
                            )
                        }
                    }
                }

                // Interactive Logarithmic Frequency Response Graph (20 Hz – 20 kHz, -15..+15 dB)
                ParametricResponseGraphCard(
                    bands = parametricBands,
                    selectedBandId = selectedBand.id,
                    enabled = enabled,
                    onSelectBand = { id -> selectedBandId = id },
                    onUpdateBand = appPreferences::updateParametricBand
                )

                // Selected Band Inspector Card
                SelectedBandInspectorCard(
                    band = selectedBand,
                    bandIndex = selectedIndex,
                    bandCount = parametricBands.size,
                    eqEnabled = enabled,
                    onPrevBand = {
                        if (parametricBands.isNotEmpty()) {
                            val prevIdx = (selectedIndex - 1 + parametricBands.size) % parametricBands.size
                            selectedBandId = parametricBands[prevIdx].id
                        }
                    },
                    onNextBand = {
                        if (parametricBands.isNotEmpty()) {
                            val nextIdx = (selectedIndex + 1) % parametricBands.size
                            selectedBandId = parametricBands[nextIdx].id
                        }
                    },
                    onDeleteBand = {
                        if (parametricBands.size > 1) {
                            val nextFallbackIdx = (selectedIndex - 1).coerceAtLeast(0)
                            val fallbackId = parametricBands
                                .filterNot { it.id == selectedBand.id }
                                .getOrNull(nextFallbackIdx)?.id
                                ?: parametricBands.firstOrNull { it.id != selectedBand.id }?.id
                            appPreferences.removeParametricBand(selectedBand.id)
                            if (fallbackId != null) {
                                selectedBandId = fallbackId
                            }
                        }
                    },
                    onUpdateBand = appPreferences::updateParametricBand
                )

                // Bottom Preamp & Band Actions Card
                PreampAndBandActionsCard(
                    enabled = enabled,
                    preampDb = preampDb,
                    autoPreamp = autoPreamp,
                    autoReductionDb = autoReductionDb,
                    preampLabelTitle = strings.equalizerPreampLabel,
                    showParametricActions = true,
                    canAddBand = parametricBands.size < TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_BANDS,
                    bandCount = parametricBands.size,
                    onPreampChange = appPreferences::setEqPreampDb,
                    onAutoPreampChange = appPreferences::setEqAutoPreamp,
                    onAddBand = {
                        val addedId = appPreferences.addParametricBand()
                        if (addedId != null) {
                            selectedBandId = addedId
                        }
                    },
                    onResetToFlat = {
                        appPreferences.resetParametricToFlat()
                        selectedBandId = ParametricEqPreset.FLAT.bands.first().id
                    }
                )
            }
        }

        // Pure Progressive Blur Top App Bar overlay (ONLY Back button follows scroll; no black scrim)
        ProgressiveBlurTopBarOverlay(
            backdrop = eqBackdrop,
            enabled = progressiveBlurTopBar,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
            blurStrength = if (progressiveBlurTopBar) eqScrollBlurStrength else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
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
            }
        }
    }
}

@Composable
private fun EqModeSegmentedPill(
    selectedMode: EqMode,
    onSelectMode: (EqMode) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.34f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EqMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) cs.primaryContainer else Color.Transparent
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 1.dp,
                                    color = cs.primary.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelectMode(mode) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val modeStrings = LocalAppStrings.current
                    Text(
                        text = if (mode == EqMode.GRAPHIC) modeStrings.eqModeGraphic else modeStrings.eqModeParametric,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ParametricResponseGraphCard(
    bands: List<ParametricBand>,
    selectedBandId: Int,
    enabled: Boolean,
    onSelectBand: (Int) -> Unit,
    onUpdateBand: (ParametricBand) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current

    val selectedIndex = bands.indexOfFirst { it.id == selectedBandId }.coerceAtLeast(0)
    val selectedBand = bands.getOrNull(selectedIndex)

    val compiledAll = remember(bands) {
        TenBandEqualizerAudioProcessor.compileParametricBiquads(bands)
    }
    val selectedPreviewBiquad = remember(selectedBand) {
        if (selectedBand == null) {
            null
        } else {
            val safe = selectedBand.sanitized()
            if (safe.type.supportsGain && abs(safe.gainDb) < 0.05f) {
                null
            } else {
                TenBandEqualizerAudioProcessor.computeBiquad(
                    type = safe.type,
                    sampleRate = 48_000.0,
                    centerFreqHz = safe.frequencyHz.toDouble(),
                    gainDb = safe.gainDb.toDouble(),
                    q = safe.q.toDouble()
                )
            }
        }
    }

    val latestBands by rememberUpdatedState(bands)
    val latestOnSelect by rememberUpdatedState(onSelectBand)
    val latestOnUpdate by rememberUpdatedState(onUpdateBand)

    val axisTextColorArgb = cs.onSurfaceVariant.copy(alpha = 0.78f).toArgb()
    val nodeTextSelectedArgb = cs.onPrimary.toArgb()
    val nodeTextDefaultArgb = cs.onSurface.toArgb()
    val nodeTextDisabledArgb = cs.onSurfaceVariant.copy(alpha = 0.65f).toArgb()

    val axisPaint = remember(axisTextColorArgb, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisTextColorArgb
            textSize = with(density) { 10.dp.toPx() }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
    }
    val yAxisPaint = remember(axisTextColorArgb, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisTextColorArgb
            textSize = with(density) { 9.5.dp.toPx() }
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.DEFAULT
        }
    }
    val nodeLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.5.dp.toPx() }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }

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
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            // Compact floating readout pill for active band
            if (selectedBand != null) {
                val readoutDetail = if (selectedBand.type.supportsGain) {
                    formatSignedDb(selectedBand.gainDb)
                } else {
                    "Q ${formatQ(selectedBand.q)}"
                }
                val bypassSuffix = if (!selectedBand.enabled) " • Off" else ""
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.38f))
                    ) {
                        Text(
                            text = "Band ${selectedIndex + 1} • ${selectedBand.type.label} • ${formatFrequency(selectedBand.frequencyHz)} • $readoutDetail$bypassSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (selectedBand.enabled && enabled) cs.onSurface else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            val leftPadPx = with(density) { 30.dp.toPx() }
            val rightPadPx = with(density) { 12.dp.toPx() }
            val topPadPx = with(density) { 12.dp.toPx() }
            val bottomPadPx = with(density) { 22.dp.toPx() }
            val hitRadiusPx = with(density) { 28.dp.toPx() }
            val selectedNodeRadiusPx = with(density) { 12.dp.toPx() }
            val regularNodeRadiusPx = with(density) { 10.dp.toPx() }

            val curveColor = if (enabled) cs.primary else cs.onSurfaceVariant
            val selectedCurveColor = if (enabled) cs.onSurface.copy(alpha = 0.42f) else cs.onSurfaceVariant.copy(alpha = 0.25f)
            val isDarkEq = LocalIsDarkTheme.current
            val gridColor = if (isDarkEq) cs.outlineVariant.copy(alpha = 0.32f) else cs.outline.copy(alpha = 0.28f)
            val zeroLineColor = if (isDarkEq) cs.outlineVariant.copy(alpha = 0.72f) else cs.outline.copy(alpha = 0.62f)
            val nodeFillDefault = cs.surfaceContainerHighest
            val nodeStrokeColor = if (isDarkEq) cs.outlineVariant.copy(alpha = 0.75f) else cs.outline.copy(alpha = 0.75f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .pointerInput(Unit) {
                        var lastTapBandId = -1
                        var lastTapTimeMs = 0L

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val plotW = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                            val plotH = (size.height - topPadPx - bottomPadPx).coerceAtLeast(1f)

                            fun bandCenter(b: ParametricBand): Offset {
                                val x = leftPadPx + freqToNorm(b.frequencyHz) * plotW
                                val effectiveDb = if (b.type.supportsGain) {
                                    b.gainDb.coerceIn(GRAPH_MIN_DB, GRAPH_MAX_DB)
                                } else {
                                    0f
                                }
                                val yNorm = (GRAPH_MAX_DB - effectiveDb) / (GRAPH_MAX_DB - GRAPH_MIN_DB)
                                val y = topPadPx + yNorm * plotH
                                return Offset(x, y)
                            }

                            val snapshot = latestBands
                            var hitBand: ParametricBand? = null
                            var bestDist = hitRadiusPx
                            for (b in snapshot) {
                                val c = bandCenter(b)
                                val d = hypot(down.position.x - c.x, down.position.y - c.y)
                                if (d <= bestDist) {
                                    bestDist = d
                                    hitBand = b
                                }
                            }

                            if (hitBand == null) {
                                return@awaitEachGesture
                            }

                            val activeBandId = hitBand.id
                            latestOnSelect(activeBandId)
                            down.consume()

                            var dragged = false
                            var totalMove = 0f
                            val touchSlop = viewConfiguration.touchSlop * 0.5f

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val delta = change.positionChange()
                                change.consume()
                                totalMove += hypot(delta.x, delta.y)
                                if (totalMove > touchSlop) {
                                    dragged = true
                                }
                                if (dragged) {
                                    val liveBand = latestBands.firstOrNull { it.id == activeBandId } ?: continue
                                    val xNorm = ((change.position.x - leftPadPx) / plotW).coerceIn(0f, 1f)
                                    val newFreq = normToFreq(xNorm)
                                    val newGain = if (liveBand.type.supportsGain) {
                                        val yNorm = ((change.position.y - topPadPx) / plotH).coerceIn(0f, 1f)
                                        val rawDb = GRAPH_MAX_DB - yNorm * (GRAPH_MAX_DB - GRAPH_MIN_DB)
                                        val snapped = (rawDb * 10f).roundToInt() / 10f
                                        if (abs(snapped) < 0.25f) 0f else snapped.coerceIn(GRAPH_MIN_DB, GRAPH_MAX_DB)
                                    } else {
                                        liveBand.gainDb
                                    }
                                    latestOnUpdate(
                                        liveBand.copy(
                                            frequencyHz = newFreq,
                                            gainDb = newGain
                                        )
                                    )
                                }
                            }

                            if (!dragged) {
                                val nowMs = down.uptimeMillis
                                if (lastTapBandId == activeBandId && (nowMs - lastTapTimeMs) <= 320L) {
                                    val liveBand = latestBands.firstOrNull { it.id == activeBandId }
                                    if (liveBand != null && liveBand.type.supportsGain) {
                                        latestOnUpdate(liveBand.copy(gainDb = 0f))
                                    }
                                    lastTapBandId = -1
                                    lastTapTimeMs = 0L
                                } else {
                                    lastTapBandId = activeBandId
                                    lastTapTimeMs = nowMs
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val plotW = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                    val plotH = (size.height - topPadPx - bottomPadPx).coerceAtLeast(1f)
                    val zeroY = topPadPx + plotH * 0.5f

                    fun dbToY(db: Float): Float {
                        val clamped = db.coerceIn(GRAPH_MIN_DB, GRAPH_MAX_DB)
                        val norm = (GRAPH_MAX_DB - clamped) / (GRAPH_MAX_DB - GRAPH_MIN_DB)
                        return topPadPx + norm * plotH
                    }

                    // 1. Horizontal dB gridlines + 0 dB reference line
                    for (db in GRAPH_DB_TICKS) {
                        val y = dbToY(db)
                        val isZero = db == 0f
                        drawLine(
                            color = if (isZero) zeroLineColor else gridColor,
                            start = Offset(leftPadPx, y),
                            end = Offset(leftPadPx + plotW, y),
                            strokeWidth = if (isZero) 1.6f else 1f
                        )
                    }
                    // Left Y-axis labels (+15, 0, -15)
                    val yMetricsOffset = (yAxisPaint.descent() + yAxisPaint.ascent()) * 0.5f
                    for ((db, label) in GRAPH_DB_LABELS) {
                        val y = dbToY(db) - yMetricsOffset
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            leftPadPx - 6.dp.toPx(),
                            y,
                            yAxisPaint
                        )
                    }

                    // 2. Vertical logarithmic frequency gridlines + X-axis labels
                    val xLabelY = size.height - 4.dp.toPx()
                    for ((freq, label) in GRAPH_FREQ_TICKS) {
                        val x = leftPadPx + freqToNorm(freq.toFloat()) * plotW
                        drawLine(
                            color = gridColor,
                            start = Offset(x, topPadPx),
                            end = Offset(x, topPadPx + plotH),
                            strokeWidth = 1f
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            x,
                            xLabelY,
                            axisPaint
                        )
                    }

                    // 3. Selected band's individual biquad response curve (faint outline)
                    if (selectedPreviewBiquad != null && selectedBand != null) {
                        val indivPath = Path()
                        val steps = 120
                        for (i in 0..steps) {
                            val frac = i.toFloat() / steps
                            val freq = normToFreq(frac).toDouble()
                            val db = TenBandEqualizerAudioProcessor.evaluateBiquadDb(
                                selectedPreviewBiquad,
                                freq
                            ).toFloat()
                            val x = leftPadPx + frac * plotW
                            val y = dbToY(db)
                            if (i == 0) indivPath.moveTo(x, y) else indivPath.lineTo(x, y)
                        }
                        drawPath(
                            path = indivPath,
                            color = selectedCurveColor.copy(alpha = if (selectedBand.enabled) 0.50f else 0.24f),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }

                    // 4. Combined real-time magnitude response curve + soft gradient fill
                    val combinedPath = Path()
                    val steps = 150
                    var firstX = leftPadPx
                    var lastX = leftPadPx + plotW
                    for (i in 0..steps) {
                        val frac = i.toFloat() / steps
                        val freq = normToFreq(frac).toDouble()
                        val db = TenBandEqualizerAudioProcessor.evaluateCombinedResponseDb(
                            compiledAll,
                            freq
                        ).toFloat()
                        val x = leftPadPx + frac * plotW
                        val y = dbToY(db)
                        if (i == 0) {
                            firstX = x
                            combinedPath.moveTo(x, y)
                        } else {
                            combinedPath.lineTo(x, y)
                        }
                        lastX = x
                    }

                    val fillPath = Path().apply {
                        addPath(combinedPath)
                        lineTo(lastX, zeroY)
                        lineTo(firstX, zeroY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                curveColor.copy(alpha = 0.26f),
                                curveColor.copy(alpha = 0.04f),
                                curveColor.copy(alpha = 0.16f)
                            ),
                            startY = topPadPx,
                            endY = topPadPx + plotH
                        )
                    )
                    drawPath(
                        path = combinedPath,
                        color = curveColor,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // 5. Draggable numbered circular nodes (draw unselected first, selected on top)
                    val nodeMetricsOffset = (nodeLabelPaint.descent() + nodeLabelPaint.ascent()) * 0.5f
                    val drawOrder = bands.indices.sortedBy { idx ->
                        if (bands[idx].id == selectedBandId) 1 else 0
                    }
                    for (idx in drawOrder) {
                        val band = bands[idx]
                        val isSelected = band.id == selectedBandId
                        val isBandActive = band.enabled && enabled
                        val cx = leftPadPx + freqToNorm(band.frequencyHz) * plotW
                        val cy = dbToY(if (band.type.supportsGain) band.gainDb else 0f)
                        val radius = if (isSelected) selectedNodeRadiusPx else regularNodeRadiusPx

                        if (isSelected) {
                            drawCircle(
                                color = curveColor.copy(alpha = if (isBandActive) 0.22f else 0.10f),
                                radius = radius + 5.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }

                        val fillColor = when {
                            isSelected && isBandActive -> curveColor
                            isSelected -> nodeFillDefault
                            isBandActive -> nodeFillDefault
                            else -> nodeFillDefault.copy(alpha = 0.45f)
                        }
                        val ringColor = when {
                            isSelected && isBandActive -> Color.White.copy(alpha = 0.85f)
                            isSelected -> curveColor.copy(alpha = 0.65f)
                            isBandActive -> curveColor.copy(alpha = 0.72f)
                            else -> nodeStrokeColor.copy(alpha = 0.40f)
                        }

                        drawCircle(
                            color = fillColor,
                            radius = radius,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = ringColor,
                            radius = radius,
                            center = Offset(cx, cy),
                            style = Stroke(
                                width = if (isSelected) 2.dp.toPx() else 1.4.dp.toPx(),
                                pathEffect = if (!band.enabled) {
                                    PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                                } else {
                                    null
                                }
                            )
                        )

                        nodeLabelPaint.color = when {
                            isSelected && isBandActive -> nodeTextSelectedArgb
                            isBandActive -> nodeTextDefaultArgb
                            else -> nodeTextDisabledArgb
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            "${idx + 1}",
                            cx,
                            cy - nodeMetricsOffset,
                            nodeLabelPaint
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = LocalAppStrings.current.eqDragNodesHint,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.70f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SelectedBandInspectorCard(
    band: ParametricBand,
    bandIndex: Int,
    bandCount: Int,
    eqEnabled: Boolean,
    onPrevBand: () -> Unit,
    onNextBand: () -> Unit,
    onDeleteBand: () -> Unit,
    onUpdateBand: (ParametricBand) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val controlsActive = eqEnabled && band.enabled
    val canDelete = bandCount > 1

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (eqEnabled) 1f else 0.55f),
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: < Band X of N >, Delete, Active switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FrostedMiniCircleButton(
                        enabled = bandCount > 1,
                        onClick = onPrevBand
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                            contentDescription = "Previous band",
                            tint = cs.onSurface,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = 180f }
                        )
                    }
                    Text(
                        text = "${strings.eqBandLabel} ${bandIndex + 1} ${strings.eqBandOfWord} $bandCount",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    FrostedMiniCircleButton(
                        enabled = bandCount > 1,
                        onClick = onNextBand
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                            contentDescription = "Next band",
                            tint = cs.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrostedMiniCircleButton(
                        enabled = canDelete,
                        onClick = onDeleteBand
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Delete,
                            contentDescription = "Delete band",
                            tint = if (canDelete) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = strings.eqStatusActive,
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    LiquidGlassSwitch(
                        checked = band.enabled,
                        onCheckedChange = { checked ->
                            onUpdateBand(band.copy(enabled = checked))
                        }
                    )
                }
            }

            // Filter Type Pill Chips
            val typeScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalEdgeFade(typeScroll)
                    .horizontalScroll(typeScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterType.entries.forEach { filterType ->
                    PresetFilterChip(
                        label = filterType.label,
                        selected = band.type == filterType,
                        onClick = { onUpdateBand(band.copy(type = filterType)) }
                    )
                }
            }

            // Frequency Precision Control (Logarithmic 20 Hz – 20 kHz)
            PrecisionParameterRow(
                label = strings.eqFrequencyLabel,
                valueText = formatFrequency(band.frequencyHz),
                sliderValue = freqToNorm(band.frequencyHz),
                sliderRange = 0f..1f,
                enabled = controlsActive,
                canTapValueReset = false,
                onTapValueReset = {},
                onSliderChange = { norm ->
                    onUpdateBand(band.copy(frequencyHz = normToFreq(norm)))
                },
                onStepDown = {
                    onUpdateBand(band.copy(frequencyHz = stepFrequency(band.frequencyHz, -1)))
                },
                onStepUp = {
                    onUpdateBand(band.copy(frequencyHz = stepFrequency(band.frequencyHz, +1)))
                }
            )

            // Gain Precision Control (-15 dB .. +15 dB, disabled for Low Pass / High Pass)
            val gainEnabled = controlsActive && band.type.supportsGain
            PrecisionParameterRow(
                label = strings.eqGainLabel,
                valueText = if (band.type.supportsGain) formatSignedDb(band.gainDb) else "N/A",
                sliderValue = if (band.type.supportsGain) band.gainDb else 0f,
                sliderRange = TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_GAIN_DB..TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_GAIN_DB,
                enabled = gainEnabled,
                canTapValueReset = gainEnabled && abs(band.gainDb) > 0.05f,
                onTapValueReset = { onUpdateBand(band.copy(gainDb = 0f)) },
                onSliderChange = { raw ->
                    val snapped = (raw * 10f).roundToInt() / 10f
                    onUpdateBand(
                        band.copy(gainDb = if (abs(snapped) < 0.2f) 0f else snapped)
                    )
                },
                onStepDown = {
                    val next = ((band.gainDb - 0.5f) * 2f).roundToInt() / 2f
                    onUpdateBand(
                        band.copy(
                            gainDb = next.coerceIn(
                                TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_GAIN_DB,
                                TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_GAIN_DB
                            )
                        )
                    )
                },
                onStepUp = {
                    val next = ((band.gainDb + 0.5f) * 2f).roundToInt() / 2f
                    onUpdateBand(
                        band.copy(
                            gainDb = next.coerceIn(
                                TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_GAIN_DB,
                                TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_GAIN_DB
                            )
                        )
                    )
                }
            )

            // Q-Factor Precision Control (Logarithmic 0.1 – 18.0)
            PrecisionParameterRow(
                label = "Q-Factor",
                valueText = formatQ(band.q),
                sliderValue = qToNorm(band.q),
                sliderRange = 0f..1f,
                enabled = controlsActive,
                canTapValueReset = controlsActive && abs(band.q - 1.0f) > 0.02f,
                onTapValueReset = {
                    val defaultQ = if (band.type == FilterType.PEAKING) 1.0f else 0.71f
                    onUpdateBand(band.copy(q = defaultQ))
                },
                onSliderChange = { norm ->
                    onUpdateBand(band.copy(q = normToQ(norm)))
                },
                onStepDown = {
                    onUpdateBand(band.copy(q = stepQ(band.q, -1)))
                },
                onStepUp = {
                    onUpdateBand(band.copy(q = stepQ(band.q, +1)))
                }
            )
        }
    }
}

@Composable
private fun PrecisionParameterRow(
    label: String,
    valueText: String,
    sliderValue: Float,
    sliderRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    canTapValueReset: Boolean,
    onTapValueReset: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onStepDown: () -> Unit,
    onStepUp: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface
            )
            Surface(
                shape = CircleShape,
                color = if (canTapValueReset) cs.primaryContainer else cs.surfaceContainerHigh,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = canTapValueReset, onClick = onTapValueReset)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (canTapValueReset) cs.onPrimaryContainer else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FrostedMiniCircleButton(
                enabled = enabled,
                onClick = onStepDown
            ) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
            }
            KyantLiquidSlider(
                value = sliderValue.coerceIn(sliderRange.start, sliderRange.endInclusive),
                onValueChange = onSliderChange,
                valueRange = sliderRange,
                enabled = enabled,
                modifier = Modifier.weight(1f)
            )
            FrostedMiniCircleButton(
                enabled = enabled,
                onClick = onStepUp
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
            }
        }
    }
}

@Composable
private fun FrostedMiniCircleButton(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(cs.surfaceContainerHigh.copy(alpha = if (enabled) 0.90f else 0.45f))
            .border(
                width = 1.dp,
                color = cs.outlineVariant.copy(alpha = if (enabled) 0.42f else 0.20f),
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PreampAndBandActionsCard(
    enabled: Boolean,
    preampDb: Float,
    autoPreamp: Boolean,
    autoReductionDb: Float,
    preampLabelTitle: String,
    showParametricActions: Boolean,
    canAddBand: Boolean,
    bandCount: Int,
    onPreampChange: (Float) -> Unit,
    onAutoPreampChange: (Boolean) -> Unit,
    onAddBand: () -> Unit,
    onResetToFlat: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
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
            // Manual Preamp block: disabled & grayed out whenever Auto-Gain is ON
            val manualPreampActive = enabled && !autoPreamp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (manualPreampActive) 1f else 0.38f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preampLabelTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    val preampLabel = if (autoPreamp) {
                        if (enabled && autoReductionDb > 0.05f) {
                            String.format(Locale.US, "Auto %.1f dB", -autoReductionDb)
                        } else {
                            "Auto"
                        }
                    } else {
                        formatSignedDb(preampDb)
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (manualPreampActive && abs(preampDb) > 0.05f) {
                            cs.primaryContainer
                        } else {
                            cs.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = manualPreampActive && abs(preampDb) > 0.05f) {
                                onPreampChange(0f)
                            }
                    ) {
                        Text(
                            text = preampLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (manualPreampActive && abs(preampDb) > 0.05f) {
                                cs.onPrimaryContainer
                            } else {
                                cs.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                KyantLiquidSlider(
                    value = if (autoPreamp) (-autoReductionDb).coerceIn(
                        TenBandEqualizerAudioProcessor.MIN_PREAMP_DB,
                        TenBandEqualizerAudioProcessor.MAX_PREAMP_DB
                    ) else preampDb,
                    onValueChange = { raw ->
                        val snapped = (raw * 2f).roundToInt() / 2f
                        onPreampChange(if (abs(snapped) < 0.25f) 0f else snapped)
                    },
                    valueRange = TenBandEqualizerAudioProcessor.MIN_PREAMP_DB..TenBandEqualizerAudioProcessor.MAX_PREAMP_DB,
                    enabled = manualPreampActive,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("-24 dB", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text("0 dB", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text("+24 dB", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.24f))
            Spacer(modifier = Modifier.height(10.dp))

            // Auto-Gain (Auto-Preamp) anti-clipping toggle (no rounded corner clip on left text edge!)
            val eqStrings = LocalAppStrings.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onAutoPreampChange(!autoPreamp) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = eqStrings.eqAutoGainTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurface
                    )
                    val subtitle = if (autoPreamp && enabled && autoReductionDb > 0.05f) {
                        String.format(
                            Locale.US,
                            "%s (%.1f dB %s)",
                            eqStrings.eqAutoGainPreventing,
                            -autoReductionDb,
                            eqStrings.eqAutoGainHeadroom
                        )
                    } else if (autoPreamp) {
                        eqStrings.eqAutoGainAutoSub
                    } else {
                        eqStrings.eqAutoGainManualSub
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                LiquidGlassSwitch(
                    checked = autoPreamp,
                    onCheckedChange = onAutoPreampChange
                )
            }

            if (showParametricActions) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (canAddBand) cs.primaryContainer else cs.surfaceContainerHigh.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            if (canAddBand) cs.primary.copy(alpha = 0.28f) else cs.outlineVariant.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable(enabled = canAddBand, onClick = onAddBand)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Add,
                                contentDescription = null,
                                tint = if (canAddBand) cs.onPrimaryContainer else cs.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${eqStrings.eqAddBand} ($bandCount/${TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_BANDS})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (canAddBand) cs.onPrimaryContainer else cs.onSurfaceVariant.copy(alpha = 0.45f),
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.38f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable(onClick = onResetToFlat)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = eqStrings.eqResetToFlat,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1
                            )
                        }
                    }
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

        if (LocalLiquidGlassEnabled.current) {
            KyantVerticalLiquidEqSlider(
                gainDb = gainDb,
                enabled = enabled,
                onGainChange = onGainChange,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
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
                    val fillH = abs(thumbY - midY)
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
