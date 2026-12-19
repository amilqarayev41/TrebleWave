package com.amil.treblewave.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time 10-band ISO octave graphic equalizer implemented as a Media3 [AudioProcessor]
 * using Robert Bristow-Johnson 2nd-order peaking biquad IIR filters (`Q = 1.414`).
 *
 * Uses gentle perceptual loudness-preserving gain trim combined with a smooth stereo-linked
 * dynamic peak limiter so boosting bands sounds punchy without collapsing overall volume,
 * cutting bands preserves perceived loudness, and high boosts never clip or distort.
 */
@OptIn(UnstableApi::class)
class TenBandEqualizerAudioProcessor : BaseAudioProcessor() {

    private data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
        val active: Boolean
    )

    private data class FilterConfig(
        val enabled: Boolean,
        val preampLinear: Double,
        val bandsDb: List<Float>
    )

    private data class CompiledFilters(
        val enabled: Boolean,
        val preampLinear: Double,
        val sampleRate: Int,
        val bands: Array<BiquadCoeffs>
    )

    private val desiredConfig = AtomicReference(
        FilterConfig(
            enabled = false,
            preampLinear = 1.0,
            bandsDb = List(BAND_COUNT) { 0f }
        )
    )

    @Volatile
    private var compiledFilters: CompiledFilters = compileFilters(
        config = desiredConfig.get(),
        sampleRate = 48_000
    )

    // Filter delay states: [channel][band]
    private var x1: Array<DoubleArray> = emptyArray()
    private var x2: Array<DoubleArray> = emptyArray()
    private var y1: Array<DoubleArray> = emptyArray()
    private var y2: Array<DoubleArray> = emptyArray()
    private var frameBuffer: DoubleArray = DoubleArray(2)

    // Stereo-linked dynamic peak limiter state
    private var limiterEnvelope: Double = 0.0
    private var limiterAttackCoeff: Double = computeCoeff(LIMITER_ATTACK_SEC, 48_000)
    private var limiterReleaseCoeff: Double = computeCoeff(LIMITER_RELEASE_SEC, 48_000)

    private var currentSampleRate: Int = 48_000
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    fun updateSettings(
        enabled: Boolean,
        bandGainsDb: List<Float>,
        preampDb: Float = 0f
    ) {
        val normalizedBands = List(BAND_COUNT) { idx ->
            (bandGainsDb.getOrNull(idx) ?: 0f).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
        val anyBandNonZero = normalizedBands.any { abs(it) >= 0.05f }

        // Perceptual loudness-preserving trim:
        // Instead of attenuating the entire track by -peakBoostDb (which makes boosting one band
        // drop overall volume dramatically), compensate softly using the loudness-weighted mean
        // across all 10 bands, and let the smooth stereo-linked peak limiter protect transients.
        val weightedMeanDb = if (enabled && anyBandNonZero) {
            var sum = 0.0
            for (i in 0 until BAND_COUNT) {
                sum += normalizedBands[i].toDouble() * BAND_LOUDNESS_WEIGHTS[i]
            }
            sum
        } else {
            0.0
        }
        val perceptualTrimDb = if (enabled && anyBandNonZero) {
            (-weightedMeanDb * 0.50).coerceIn(-3.0, 2.5)
        } else {
            0.0
        }
        val manualPreampDb = if (enabled) {
            preampDb.toDouble().coerceIn(MIN_PREAMP_DB.toDouble(), MAX_PREAMP_DB.toDouble())
        } else {
            0.0
        }
        val totalPreampDb = (perceptualTrimDb + manualPreampDb).coerceIn(-9.0, 6.0)
        val preampLinear = 10.0.pow(totalPreampDb / 20.0)

        val newConfig = FilterConfig(
            enabled = enabled,
            preampLinear = preampLinear,
            bandsDb = normalizedBands
        )
        desiredConfig.set(newConfig)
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
        limiterAttackCoeff = computeCoeff(LIMITER_ATTACK_SEC, currentSampleRate)
        limiterReleaseCoeff = computeCoeff(LIMITER_RELEASE_SEC, currentSampleRate)
        compiledFilters = compileFilters(desiredConfig.get(), currentSampleRate)
        allocateFilterStates(currentChannelCount)
        limiterEnvelope = 0.0
        return inputAudioFormat
    }

    override fun onFlush() {
        allocateFilterStates(currentChannelCount)
        limiterEnvelope = 0.0
    }

    override fun onReset() {
        x1 = emptyArray()
        x2 = emptyArray()
        y1 = emptyArray()
        y2 = emptyArray()
        limiterEnvelope = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val filters = compiledFilters
        if (filters.sampleRate != currentSampleRate) {
            compiledFilters = compileFilters(desiredConfig.get(), currentSampleRate)
        }
        val activeFilters = compiledFilters

        val outputBuffer = replaceOutputBuffer(remaining)

        val anyBandActive = activeFilters.enabled &&
            (abs(activeFilters.preampLinear - 1.0) > 0.002 || activeFilters.bands.any { it.active })

        if (!anyBandActive) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val channels = currentChannelCount
        if (x1.size != channels || frameBuffer.size != channels) {
            allocateFilterStates(channels)
        }

        val bands = activeFilters.bands
        val preamp = activeFilters.preampLinear
        val isFloatPcm = currentEncoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloatPcm) 4 else 2
        val bytesPerFrame = bytesPerSample * channels
        val frameCount = remaining / bytesPerFrame
        val attack = limiterAttackCoeff
        val release = limiterReleaseCoeff
        var env = limiterEnvelope
        val buf = frameBuffer

        for (f in 0 until frameCount) {
            var framePeak = 0.0

            // 1. Run all active biquads per channel for this interleaved frame
            for (ch in 0 until channels) {
                var sample = if (isFloatPcm) {
                    inputBuffer.float.toDouble() * preamp
                } else {
                    (inputBuffer.short.toDouble() / 32768.0) * preamp
                }

                val chX1 = x1[ch]
                val chX2 = x2[ch]
                val chY1 = y1[ch]
                val chY2 = y2[ch]

                for (b in 0 until BAND_COUNT) {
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
                    chY1[b] = if (y0.isFinite()) y0 else 0.0
                    sample = chY1[b]
                }

                buf[ch] = sample
                val mag = abs(sample)
                if (mag > framePeak) framePeak = mag
            }

            // 2. Stereo-linked smooth peak limiter: unity gain below -1.1 dBFS, smooth soft-knee above
            val coeff = if (framePeak > env) attack else release
            env = coeff * env + (1.0 - coeff) * framePeak

            val limiterGain = if (env > LIMITER_THRESHOLD) {
                val excess = env - LIMITER_THRESHOLD
                val compressedPeak = LIMITER_THRESHOLD + LIMITER_KNEE * tanh(excess / LIMITER_KNEE)
                (compressedPeak / env).coerceIn(0.05, 1.0)
            } else {
                1.0
            }

            // 3. Apply shared gain & write interleaved frame with transparent safety ceiling
            for (ch in 0 until channels) {
                var out = buf[ch] * limiterGain
                val absOut = abs(out)
                if (absOut > SAFETY_THRESHOLD) {
                    val sign = if (out >= 0.0) 1.0 else -1.0
                    out = sign * (SAFETY_THRESHOLD + SAFETY_HEADROOM * tanh((absOut - SAFETY_THRESHOLD) / SAFETY_HEADROOM))
                }
                if (isFloatPcm) {
                    outputBuffer.putFloat(out.toFloat().coerceIn(-1f, 1f))
                } else {
                    val outInt = (out * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    outputBuffer.putShort(outInt.toShort())
                }
            }
        }

        // Preserve any trailing partial-frame bytes cleanly (should be 0 for standard PCM)
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }

        limiterEnvelope = if (env.isFinite()) max(0.0, env) else 0.0
        outputBuffer.flip()
    }

    private fun allocateFilterStates(channels: Int) {
        val safeChannels = channels.coerceIn(1, 8)
        x1 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        x2 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        y1 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        y2 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        frameBuffer = DoubleArray(safeChannels)
    }

    private fun compileFilters(config: FilterConfig, sampleRate: Int): CompiledFilters {
        val nyquist = sampleRate * 0.48
        val bands = Array(BAND_COUNT) { idx ->
            val gainDb = config.bandsDb.getOrElse(idx) { 0f }
            val freq = BAND_FREQUENCIES_HZ[idx].toDouble()
            if (!config.enabled || abs(gainDb) < 0.05f || freq >= nyquist) {
                BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0, active = false)
            } else {
                computePeakingBiquad(
                    sampleRate = sampleRate.toDouble(),
                    centerFreqHz = freq,
                    gainDb = gainDb.toDouble(),
                    q = DEFAULT_Q
                )
            }
        }
        return CompiledFilters(
            enabled = config.enabled,
            preampLinear = config.preampLinear,
            sampleRate = sampleRate,
            bands = bands
        )
    }

    private fun computePeakingBiquad(
        sampleRate: Double,
        centerFreqHz: Double,
        gainDb: Double,
        q: Double
    ): BiquadCoeffs {
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * centerFreqHz / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha / a

        return BiquadCoeffs(
            b0 = b0 / a0,
            b1 = b1 / a0,
            b2 = b2 / a0,
            a1 = a1 / a0,
            a2 = a2 / a0,
            active = true
        )
    }

    companion object {
        const val BAND_COUNT = 10
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f
        const val MIN_PREAMP_DB = -6f
        const val MAX_PREAMP_DB = 6f
        private const val DEFAULT_Q = 1.41421356 // 1-octave Q for ISO 10-band graphic EQ

        // Perceptual loudness weights emphasizing vocal/midrange energy (125 Hz - 4 kHz)
        private val BAND_LOUDNESS_WEIGHTS = doubleArrayOf(
            0.06, 0.09, 0.11, 0.13, 0.15, 0.15, 0.12, 0.09, 0.06, 0.04
        )

        private const val LIMITER_THRESHOLD = 0.88   // -1.1 dBFS
        private const val LIMITER_KNEE = 0.105       // Smooth ceiling ~0.985 (-0.13 dBFS)
        private const val LIMITER_ATTACK_SEC = 0.0004
        private const val LIMITER_RELEASE_SEC = 0.140
        private const val SAFETY_THRESHOLD = 0.97
        private const val SAFETY_HEADROOM = 0.029

        private fun computeCoeff(timeSec: Double, sampleRate: Int): Double {
            val sr = sampleRate.coerceAtLeast(8_000).toDouble()
            return exp(-1.0 / (timeSec * sr))
        }

        val BAND_FREQUENCIES_HZ = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )

        val BAND_LABELS = listOf(
            "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
        )
    }
}
