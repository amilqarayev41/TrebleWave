package com.amil.treblewave.media

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class EqMode(val label: String) {
    GRAPHIC("Graphic EQ"),
    PARAMETRIC("Parametric EQ");

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: EqMode = GRAPHIC): EqMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class FilterType(val label: String, val supportsGain: Boolean) {
    PEAKING("Peaking", supportsGain = true),
    LOW_SHELF("Low Shelf", supportsGain = true),
    HIGH_SHELF("High Shelf", supportsGain = true),
    LOW_PASS("Low Pass", supportsGain = false),
    HIGH_PASS("High Pass", supportsGain = false);

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: FilterType = PEAKING): FilterType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

data class ParametricBand(
    val id: Int,
    val enabled: Boolean = true,
    val type: FilterType = FilterType.PEAKING,
    val frequencyHz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = 1.0f
) {
    fun sanitized(): ParametricBand = copy(
        frequencyHz = frequencyHz.coerceIn(
            TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_FREQ_HZ,
            TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_FREQ_HZ
        ),
        gainDb = gainDb.coerceIn(
            TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_GAIN_DB,
            TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_GAIN_DB
        ),
        q = q.coerceIn(
            TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_Q,
            TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_Q
        )
    )
}

/**
 * Real-time dual-mode Media3 [AudioProcessor] supporting both:
 * - [EqMode.GRAPHIC]: 10-band ISO octave peaking equalizer (`31 Hz – 16 kHz`, `Q = 1.41421356`).
 * - [EqMode.PARAMETRIC]: Up to 10 manual parametric biquad bands supporting all 5 Robert
 *   Bristow-Johnson filter topologies (`PEAKING`, `LOW_SHELF`, `HIGH_SHELF`, `LOW_PASS`,
 *   `HIGH_PASS`, `20 Hz – 20 kHz`, `-15..+15 dB`, `Q = 0.1..18.0`).
 *
 * Updates biquad coefficients atomically without clearing per-channel `z1`/`z2` delay states
 * during live drags for click-free frequency/gain/Q sweeps, supports optional spectrum-aware
 * Auto-Preamp headroom protection, and finishes with a transparent `tanh` soft-clipping knee
 * above `-0.7 dBFS` (`0.92`).
 */
@OptIn(UnstableApi::class)
class TenBandEqualizerAudioProcessor : BaseAudioProcessor() {

    internal data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
        val active: Boolean
    )

    private data class FilterConfig(
        val enabled: Boolean,
        val monoAudio: Boolean,
        val mode: EqMode,
        val manualPreampDb: Double,
        val autoPreamp: Boolean,
        val graphicBandsDb: List<Float>,
        val parametricBands: List<ParametricBand>
    )

    private data class CompiledFilters(
        val enabled: Boolean,
        val monoAudio: Boolean,
        val mode: EqMode,
        val preampLinear: Double,
        val sampleRate: Int,
        val bands: Array<BiquadCoeffs>
    )

    private val desiredConfig = AtomicReference(
        FilterConfig(
            enabled = false,
            monoAudio = false,
            mode = EqMode.GRAPHIC,
            manualPreampDb = 0.0,
            autoPreamp = true,
            graphicBandsDb = List(BAND_COUNT) { 0f },
            parametricBands = emptyList()
        )
    )

    @Volatile
    private var compiledFilters: CompiledFilters = compileFilters(
        config = desiredConfig.get(),
        sampleRate = DEFAULT_SAMPLE_RATE
    )

    // Filter delay states: [channel][bandSlot] — preserved across live coefficient updates for click-free sweeps
    private var x1: Array<DoubleArray> = emptyArray()
    private var x2: Array<DoubleArray> = emptyArray()
    private var y1: Array<DoubleArray> = emptyArray()
    private var y2: Array<DoubleArray> = emptyArray()
    private var activeSlotMask: BooleanArray = BooleanArray(MAX_BAND_SLOTS)
    private var lastProcessedMode: EqMode = EqMode.GRAPHIC

    private var currentSampleRate: Int = DEFAULT_SAMPLE_RATE
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    // Zero-permission real-time bass energy analyzer (~40–150 Hz band-limited single-pole RMS)
    private val _beatIntensity = MutableStateFlow(0f)
    val beatIntensity: StateFlow<Float> = _beatIntensity.asStateFlow()

    @Volatile
    private var beatAnalysisEnabled: Boolean = false
    private var bassLpState: Double = 0.0
    private var bassHpPrevIn: Double = 0.0
    private var bassHpState: Double = 0.0
    private var bassRollingPeak: Double = 0.045
    private var bassBaselineRms: Double = 0.0
    private var bassSmoothedEnvelope: Double = 0.0
    private var lastBeatEmitElapsedMs: Long = 0L

    fun setBeatAnalysisEnabled(enabled: Boolean) {
        if (beatAnalysisEnabled == enabled) return
        beatAnalysisEnabled = enabled
        if (!enabled) {
            resetBeatEnergy()
        }
    }

    fun resetBeatEnergy() {
        bassLpState = 0.0
        bassHpPrevIn = 0.0
        bassHpState = 0.0
        bassRollingPeak = 0.045
        bassBaselineRms = 0.0
        bassSmoothedEnvelope = 0.0
        lastBeatEmitElapsedMs = 0L
        if (_beatIntensity.value != 0f) {
            _beatIntensity.value = 0f
        }
    }

    fun updateSettings(
        enabled: Boolean,
        bandGainsDb: List<Float>,
        preampDb: Float = 0f,
        mode: EqMode = EqMode.GRAPHIC,
        parametricBands: List<ParametricBand> = emptyList(),
        autoPreamp: Boolean = true,
        monoAudio: Boolean = false,
        beatAnalysisEnabled: Boolean = this.beatAnalysisEnabled
    ) {
        setBeatAnalysisEnabled(beatAnalysisEnabled)
        val normalizedGraphic = List(BAND_COUNT) { idx ->
            (bandGainsDb.getOrNull(idx) ?: 0f).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
        val normalizedParametric = parametricBands
            .take(MAX_PARAMETRIC_BANDS)
            .map { it.sanitized() }
        val manualPreampDb = if (enabled) {
            preampDb.toDouble().coerceIn(MIN_PREAMP_DB.toDouble(), MAX_PREAMP_DB.toDouble())
        } else {
            0.0
        }

        val newConfig = FilterConfig(
            enabled = enabled,
            monoAudio = monoAudio,
            mode = mode,
            manualPreampDb = manualPreampDb,
            autoPreamp = autoPreamp,
            graphicBandsDb = normalizedGraphic,
            parametricBands = normalizedParametric
        )
        desiredConfig.set(newConfig)
        // Atomic swap of compiled coefficients ONLY — delay states remain untouched for click-free sweeps
        compiledFilters = compileFilters(newConfig, currentSampleRate)
    }

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        currentEncoding = inputAudioFormat.encoding
        currentSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        currentChannelCount = inputAudioFormat.channelCount.coerceIn(1, 8)
        compiledFilters = compileFilters(desiredConfig.get(), currentSampleRate)
        allocateFilterStates(currentChannelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        allocateFilterStates(currentChannelCount)
        resetBeatEnergy()
    }

    override fun onReset() {
        x1 = emptyArray()
        x2 = emptyArray()
        y1 = emptyArray()
        y2 = emptyArray()
        activeSlotMask = BooleanArray(MAX_BAND_SLOTS)
        resetBeatEnergy()
    }

    private fun analyzeBassBuffer(buffer: ByteBuffer, startPos: Int, byteLength: Int) {
        if (!beatAnalysisEnabled || byteLength <= 0) return
        val channels = currentChannelCount.coerceAtLeast(1)
        val isFloatPcm = currentEncoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloatPcm) 4 else 2
        val bytesPerFrame = bytesPerSample * channels
        val frameCount = byteLength / bytesPerFrame
        if (frameCount <= 0) return

        val fs = currentSampleRate.coerceAtLeast(8_000).toDouble()
        // Band-limit ~40–150 Hz using cascaded single-pole HPF (~38 Hz) + LPF (~140 Hz)
        val lpAlpha = 1.0 - exp(-2.0 * PI * 140.0 / fs)
        val hpAlpha = exp(-2.0 * PI * 38.0 / fs)
        val invChannels = 1.0 / channels.toDouble()

        var lp = bassLpState
        var hpPrev = bassHpPrevIn
        var hp = bassHpState
        var sumSq = 0.0

        var offset = startPos
        for (f in 0 until frameCount) {
            var mono = 0.0
            for (c in 0 until channels) {
                mono += if (isFloatPcm) {
                    buffer.getFloat(offset).toDouble()
                } else {
                    buffer.getShort(offset).toDouble() / 32768.0
                }
                offset += bytesPerSample
            }
            mono *= invChannels
            // Single-pole high-pass (DC / sub-rumble reject ~38 Hz)
            val hpOut = hpAlpha * (hp + mono - hpPrev)
            hpPrev = mono
            hp = if (hpOut.isFinite()) hpOut else 0.0
            // Single-pole low-pass (~140 Hz bass isolation)
            lp += lpAlpha * (hp - lp)
            if (!lp.isFinite()) lp = 0.0
            sumSq += lp * lp
        }

        bassLpState = lp
        bassHpPrevIn = hpPrev
        bassHpState = hp

        val rms = sqrt(sumSq / frameCount.toDouble())
        val bufferDurationSec = frameCount.toDouble() / fs

        // Adaptive rolling peak (~1.8 s decay, noise floor 0.024) + slow bass baseline (~0.42 s)
        // Combining normalized level + kick-drum transient delta makes every beat hit read clearly
        // instead of flattening out on loud mastered tracks.
        val peakDecay = exp(-bufferDurationSec / 1.8)
        val decayedPeak = (bassRollingPeak * peakDecay).coerceAtLeast(0.024)
        bassRollingPeak = max(rms, decayedPeak)

        val baselineCoeff = 1.0 - exp(-bufferDurationSec / 0.42)
        bassBaselineRms += (rms - bassBaselineRms) * baselineCoeff

        val normLevel = (rms / bassRollingPeak.coerceAtLeast(0.024)).coerceIn(0.0, 1.0)
        val transientDelta = ((rms - bassBaselineRms * 0.68) / (bassRollingPeak * 0.42).coerceAtLeast(0.020))
            .coerceIn(0.0, 1.0)
        val shaped = (normLevel * 0.42 + transientDelta.pow(0.82) * 0.80).coerceIn(0.0, 1.0)

        // Snappy kick attack (~18 ms), punchy musical release (~185 ms)
        val attackCoeff = 1.0 - exp(-bufferDurationSec / 0.018)
        val releaseCoeff = 1.0 - exp(-bufferDurationSec / 0.185)
        val env = bassSmoothedEnvelope
        val nextEnv = if (shaped > env) {
            env + (shaped - env) * attackCoeff
        } else {
            env + (shaped - env) * releaseCoeff
        }
        bassSmoothedEnvelope = nextEnv.coerceIn(0.0, 1.0)

        // Emit up to ~60 Hz (every 16 ms) for crisp animation on 120Hz/144Hz displays
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastBeatEmitElapsedMs >= 16L) {
            lastBeatEmitElapsedMs = nowMs
            _beatIntensity.value = bassSmoothedEnvelope.toFloat()
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val inputStartPos = inputBuffer.position()
        val filters = compiledFilters
        if (filters.sampleRate != currentSampleRate) {
            compiledFilters = compileFilters(desiredConfig.get(), currentSampleRate)
        }
        val activeFilters = compiledFilters

        if (beatAnalysisEnabled) {
            analyzeBassBuffer(inputBuffer, inputStartPos, remaining)
        }

        val outputBuffer = replaceOutputBuffer(remaining)

        val anyBandActive = activeFilters.enabled &&
            (abs(activeFilters.preampLinear - 1.0) > 0.002 || activeFilters.bands.any { it.active })
        val monoDownmixActive = activeFilters.monoAudio && currentChannelCount >= 2

        if (!anyBandActive && !monoDownmixActive) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val channels = currentChannelCount
        if (x1.size != channels) {
            allocateFilterStates(channels)
        }

        val bands = activeFilters.bands
        // Reset delay lines cleanly only when switching between Graphic <-> Parametric modes
        // (never during live band sweeps within the same mode)
        if (lastProcessedMode != activeFilters.mode) {
            lastProcessedMode = activeFilters.mode
            clearAllDelayStates(channels)
        } else {
            // Clear delay state only for slots that were just turned off so re-enabling starts clean
            for (b in 0 until MAX_BAND_SLOTS) {
                val nowActive = bands[b].active
                if (!nowActive && activeSlotMask[b]) {
                    for (c in 0 until channels) {
                        x1[c][b] = 0.0
                        x2[c][b] = 0.0
                        y1[c][b] = 0.0
                        y2[c][b] = 0.0
                    }
                }
                activeSlotMask[b] = nowActive
            }
        }

        val preamp = if (anyBandActive) activeFilters.preampLinear else 1.0
        val isFloatPcm = currentEncoding == C.ENCODING_PCM_FLOAT
        val sampleCount = if (isFloatPcm) remaining / 4 else remaining / 2

        if (monoDownmixActive) {
            val frameCount = sampleCount / channels
            val invChannels = 1.0 / channels.toDouble()
            val chX1 = x1[0]
            val chX2 = x2[0]
            val chY1 = y1[0]
            val chY2 = y2[0]
            for (f in 0 until frameCount) {
                var sum = 0.0
                for (c in 0 until channels) {
                    sum += if (isFloatPcm) {
                        inputBuffer.float.toDouble()
                    } else {
                        inputBuffer.short.toDouble() / 32768.0
                    }
                }
                var sample = (sum * invChannels) * preamp
                if (anyBandActive) {
                    for (b in 0 until MAX_BAND_SLOTS) {
                        val coeff = bands[b]
                        if (!coeff.active) continue
                        val x0 = sample
                        val y0 = coeff.b0 * x0 +
                            coeff.b1 * chX1[b] +
                            coeff.b2 * chX2[b] -
                            coeff.a1 * chY1[b] -
                            coeff.a2 * chY2[b]
                        chX2[b] = chX1[b]
                        chX1[b] = x0
                        chY2[b] = chY1[b]
                        val safeY = if (y0.isFinite()) y0 else 0.0
                        chY1[b] = safeY
                        sample = safeY
                    }
                }
                val limited = softClip(sample)
                if (isFloatPcm) {
                    val outF = limited.toFloat()
                    for (c in 0 until channels) {
                        outputBuffer.putFloat(outF)
                    }
                } else {
                    val outShort = (limited * 32767.0)
                        .roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    for (c in 0 until channels) {
                        outputBuffer.putShort(outShort)
                    }
                }
            }
        } else {
            var ch = 0
            for (i in 0 until sampleCount) {
                var sample = if (isFloatPcm) {
                    inputBuffer.float.toDouble() * preamp
                } else {
                    (inputBuffer.short.toDouble() / 32768.0) * preamp
                }

                val chX1 = x1[ch]
                val chX2 = x2[ch]
                val chY1 = y1[ch]
                val chY2 = y2[ch]

                for (b in 0 until MAX_BAND_SLOTS) {
                    val coeff = bands[b]
                    if (!coeff.active) continue
                    val x0 = sample
                    val y0 = coeff.b0 * x0 +
                        coeff.b1 * chX1[b] +
                        coeff.b2 * chX2[b] -
                        coeff.a1 * chY1[b] -
                        coeff.a2 * chY2[b]

                    chX2[b] = chX1[b]
                    chX1[b] = x0
                    chY2[b] = chY1[b]
                    val safeY = if (y0.isFinite()) y0 else 0.0
                    chY1[b] = safeY
                    sample = safeY
                }

                // Transparent tanh soft-clipping safety knee above 0.92 (~-0.7 dBFS)
                val limited = softClip(sample)
                if (isFloatPcm) {
                    outputBuffer.putFloat(limited.toFloat())
                } else {
                    val outInt = (limited * 32767.0)
                        .roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    outputBuffer.putShort(outInt.toShort())
                }

                ch++
                if (ch >= channels) ch = 0
            }
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }

        outputBuffer.flip()
    }

    private fun allocateFilterStates(channels: Int) {
        val safeChannels = channels.coerceIn(1, 8)
        x1 = Array(safeChannels) { DoubleArray(MAX_BAND_SLOTS) }
        x2 = Array(safeChannels) { DoubleArray(MAX_BAND_SLOTS) }
        y1 = Array(safeChannels) { DoubleArray(MAX_BAND_SLOTS) }
        y2 = Array(safeChannels) { DoubleArray(MAX_BAND_SLOTS) }
        activeSlotMask = BooleanArray(MAX_BAND_SLOTS)
    }

    private fun clearAllDelayStates(channels: Int) {
        for (c in 0 until channels) {
            x1[c].fill(0.0)
            x2[c].fill(0.0)
            y1[c].fill(0.0)
            y2[c].fill(0.0)
        }
        activeSlotMask.fill(false)
    }

    private fun compileFilters(config: FilterConfig, sampleRate: Int): CompiledFilters {
        val fs = sampleRate.coerceAtLeast(8_000).toDouble()
        val bands = when {
            !config.enabled -> Array(MAX_BAND_SLOTS) { IDENTITY_BIQUAD }
            config.mode == EqMode.GRAPHIC -> compileGraphicBiquads(config.graphicBandsDb, fs)
            else -> compileParametricBiquads(config.parametricBands, fs)
        }

        val autoReductionDb = if (config.enabled && config.autoPreamp) {
            val probeFreqs = if (config.mode == EqMode.GRAPHIC) {
                BAND_FREQUENCIES_HZ.map { it.toDouble() }
            } else {
                config.parametricBands.filter { it.enabled }.map { it.frequencyHz.toDouble() }
            }
            computePeakBoostDb(bands, fs, probeFreqs)
        } else {
            0.0
        }

        // When Auto-Gain is ON, manual preamp is locked out and Auto-Gain solely controls headroom
        val effectivePreampDb = when {
            !config.enabled -> 0.0
            config.autoPreamp -> (-autoReductionDb).coerceIn(-36.0, 0.0)
            else -> config.manualPreampDb.coerceIn(MIN_PREAMP_DB.toDouble(), MAX_PREAMP_DB.toDouble())
        }

        return CompiledFilters(
            enabled = config.enabled,
            monoAudio = config.monoAudio,
            mode = config.mode,
            preampLinear = 10.0.pow(effectivePreampDb / 20.0),
            sampleRate = sampleRate,
            bands = bands
        )
    }

    companion object {
        const val BAND_COUNT = 10
        const val MAX_BAND_SLOTS = 10
        const val MAX_PARAMETRIC_BANDS = 10
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f
        const val MIN_PARAMETRIC_GAIN_DB = -15f
        const val MAX_PARAMETRIC_GAIN_DB = 15f
        const val MIN_PARAMETRIC_FREQ_HZ = 20f
        const val MAX_PARAMETRIC_FREQ_HZ = 20_000f
        const val MIN_PARAMETRIC_Q = 0.1f
        const val MAX_PARAMETRIC_Q = 18.0f
        const val MIN_PREAMP_DB = -24f
        const val MAX_PREAMP_DB = 24f

        private const val DEFAULT_SAMPLE_RATE = 48_000
        private const val DEFAULT_Q = 1.41421356 // 1-octave Q for ISO 10-band graphic EQ
        private const val SOFT_CLIP_KNEE = 0.92 // ~ -0.7 dBFS transparent soft-clipping threshold
        private const val AUTO_PREAMP_GRID_POINTS = 96

        val BAND_FREQUENCIES_HZ = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )

        val BAND_LABELS = listOf(
            "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
        )

        private val IDENTITY_BIQUAD = BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0, active = false)

        private val LOG_SWEEP_FREQS_HZ: DoubleArray by lazy {
            val minLog = ln(20.0)
            val maxLog = ln(20_000.0)
            DoubleArray(AUTO_PREAMP_GRID_POINTS) { i ->
                val frac = i.toDouble() / (AUTO_PREAMP_GRID_POINTS - 1)
                kotlin.math.exp(minLog + (maxLog - minLog) * frac)
            }
        }

        /**
         * Transparent C1-continuous soft clipper: unity pass-through for `|x| <= 0.92` (`-0.7 dBFS`),
         * smoothly approaching `±1.0` via `tanh` above the knee to avoid harsh digital clipping.
         */
        private fun softClip(sample: Double): Double {
            val absVal = abs(sample)
            if (absVal <= SOFT_CLIP_KNEE) return sample
            val headroom = 1.0 - SOFT_CLIP_KNEE
            val shaped = SOFT_CLIP_KNEE + headroom * tanh((absVal - SOFT_CLIP_KNEE) / headroom)
            return if (sample >= 0.0) shaped else -shaped
        }

        internal fun compileGraphicBiquads(
            graphicBandsDb: List<Float>,
            sampleRate: Double = DEFAULT_SAMPLE_RATE.toDouble()
        ): Array<BiquadCoeffs> {
            val nyquistLimit = sampleRate * 0.45
            return Array(MAX_BAND_SLOTS) { idx ->
                val gainDb = graphicBandsDb.getOrElse(idx) { 0f }
                val freq = BAND_FREQUENCIES_HZ[idx].toDouble().coerceAtMost(nyquistLimit)
                if (abs(gainDb) < 0.05f) {
                    IDENTITY_BIQUAD
                } else {
                    computeBiquad(
                        type = FilterType.PEAKING,
                        sampleRate = sampleRate,
                        centerFreqHz = freq,
                        gainDb = gainDb.toDouble(),
                        q = DEFAULT_Q
                    )
                }
            }
        }

        internal fun compileParametricBiquads(
            parametricBands: List<ParametricBand>,
            sampleRate: Double = DEFAULT_SAMPLE_RATE.toDouble()
        ): Array<BiquadCoeffs> {
            val nyquistLimit = sampleRate * 0.45
            return Array(MAX_BAND_SLOTS) { slot ->
                val band = parametricBands.getOrNull(slot)
                if (band == null || !band.enabled) {
                    IDENTITY_BIQUAD
                } else {
                    val safeBand = band.sanitized()
                    val clampedFreq = safeBand.frequencyHz.toDouble().coerceIn(20.0, nyquistLimit)
                    if (safeBand.type.supportsGain && abs(safeBand.gainDb) < 0.05f) {
                        IDENTITY_BIQUAD
                    } else {
                        computeBiquad(
                            type = safeBand.type,
                            sampleRate = sampleRate,
                            centerFreqHz = clampedFreq,
                            gainDb = safeBand.gainDb.toDouble(),
                            q = safeBand.q.toDouble()
                        )
                    }
                }
            }
        }

        /**
         * Robert Bristow-Johnson (RBJ) Audio EQ Cookbook 2nd-order biquad filter coefficients.
         */
        internal fun computeBiquad(
            type: FilterType,
            sampleRate: Double,
            centerFreqHz: Double,
            gainDb: Double,
            q: Double
        ): BiquadCoeffs {
            val safeFreq = centerFreqHz.coerceIn(20.0, sampleRate * 0.45)
            val safeQ = q.coerceIn(MIN_PARAMETRIC_Q.toDouble(), MAX_PARAMETRIC_Q.toDouble())
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * safeQ)

            val b0: Double
            val b1: Double
            val b2: Double
            val a0: Double
            val a1: Double
            val a2: Double

            when (type) {
                FilterType.PEAKING -> {
                    val a = 10.0.pow(gainDb / 40.0)
                    b0 = 1.0 + alpha * a
                    b1 = -2.0 * cosW
                    b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a
                    a1 = -2.0 * cosW
                    a2 = 1.0 - alpha / a
                }

                FilterType.LOW_SHELF -> {
                    val a = 10.0.pow(gainDb / 40.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
                    a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
                    a2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha
                }

                FilterType.HIGH_SHELF -> {
                    val a = 10.0.pow(gainDb / 40.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)
                    a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
                    a2 = (a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha
                }

                FilterType.LOW_PASS -> {
                    b0 = (1.0 - cosW) * 0.5
                    b1 = 1.0 - cosW
                    b2 = (1.0 - cosW) * 0.5
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW
                    a2 = 1.0 - alpha
                }

                FilterType.HIGH_PASS -> {
                    b0 = (1.0 + cosW) * 0.5
                    b1 = -(1.0 + cosW)
                    b2 = (1.0 + cosW) * 0.5
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW
                    a2 = 1.0 - alpha
                }
            }

            if (!a0.isFinite() || abs(a0) < 1e-12) return IDENTITY_BIQUAD
            return BiquadCoeffs(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0,
                active = true
            )
        }

        /**
         * Evaluates the exact dB magnitude response `20 * log10(|H(e^{jω})|)` of a single biquad at [freqHz].
         */
        internal fun evaluateBiquadDb(
            coeff: BiquadCoeffs,
            freqHz: Double,
            sampleRate: Double = DEFAULT_SAMPLE_RATE.toDouble()
        ): Double {
            if (!coeff.active) return 0.0
            val phi = 2.0 * PI * freqHz / sampleRate
            val cos1 = cos(phi)
            val sin1 = sin(phi)
            val cos2 = 2.0 * cos1 * cos1 - 1.0
            val sin2 = 2.0 * sin1 * cos1

            val numRe = coeff.b0 + coeff.b1 * cos1 + coeff.b2 * cos2
            val numIm = -(coeff.b1 * sin1 + coeff.b2 * sin2)
            val denRe = 1.0 + coeff.a1 * cos1 + coeff.a2 * cos2
            val denIm = -(coeff.a1 * sin1 + coeff.a2 * sin2)

            val numSq = numRe * numRe + numIm * numIm
            val denSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
            return 10.0 * log10((numSq / denSq).coerceAtLeast(1e-12))
        }

        /**
         * Evaluates the combined dB magnitude response across all active biquads at [freqHz].
         */
        internal fun evaluateCombinedResponseDb(
            bands: Array<BiquadCoeffs>,
            freqHz: Double,
            sampleRate: Double = DEFAULT_SAMPLE_RATE.toDouble()
        ): Double {
            var totalDb = 0.0
            for (coeff in bands) {
                if (coeff.active) {
                    totalDb += evaluateBiquadDb(coeff, freqHz, sampleRate)
                }
            }
            return totalDb
        }

        /**
         * Computes the highest positive boost peak (in dB >= 0) across the audible spectrum
         * (20 Hz – 20 kHz plus exact band center frequencies so narrow high-Q spikes are captured).
         */
        private fun computePeakBoostDb(
            bands: Array<BiquadCoeffs>,
            sampleRate: Double,
            extraProbeFreqs: List<Double>
        ): Double {
            var maxBoost = 0.0
            val nyquistCap = sampleRate * 0.45
            for (f in LOG_SWEEP_FREQS_HZ) {
                if (f > nyquistCap) break
                val db = evaluateCombinedResponseDb(bands, f, sampleRate)
                if (db > maxBoost) maxBoost = db
            }
            for (f in extraProbeFreqs) {
                if (f in 20.0..nyquistCap) {
                    val db = evaluateCombinedResponseDb(bands, f, sampleRate)
                    if (db > maxBoost) maxBoost = db
                }
            }
            return max(0.0, maxBoost)
        }

        /**
         * Public helper for UI readout of the active Auto-Preamp headroom reduction (positive dB value).
         */
        fun computeAutoPreampReductionDb(
            mode: EqMode,
            graphicBandsDb: List<Float>,
            parametricBands: List<ParametricBand>,
            sampleRate: Int = DEFAULT_SAMPLE_RATE
        ): Float {
            val fs = sampleRate.coerceAtLeast(8_000).toDouble()
            val biquads = if (mode == EqMode.GRAPHIC) {
                compileGraphicBiquads(graphicBandsDb, fs)
            } else {
                compileParametricBiquads(parametricBands, fs)
            }
            val probes = if (mode == EqMode.GRAPHIC) {
                BAND_FREQUENCIES_HZ.map { it.toDouble() }
            } else {
                parametricBands.filter { it.enabled }.map { it.frequencyHz.toDouble() }
            }
            return computePeakBoostDb(biquads, fs, probes).toFloat()
        }
    }
}
