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
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time 10-band ISO octave graphic equalizer implemented as a Media3 [AudioProcessor]
 * using Robert Bristow-Johnson 2nd-order peaking biquad IIR filters (`Q = 1.414`).
 *
 * Works identically on every Android device (speakers, wired headphones, Bluetooth, USB DAC)
 * without relying on the system's legacy 5-band hardware equalizer.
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

    private var currentSampleRate: Int = 48_000
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    fun updateSettings(
        enabled: Boolean,
        bandGainsDb: List<Float>,
        @Suppress("UNUSED_PARAMETER") preampDb: Float = 0f
    ) {
        val normalizedBands = List(BAND_COUNT) { idx ->
            (bandGainsDb.getOrNull(idx) ?: 0f).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
        // Automatically compensate headroom based on peak & adjacent boosted bands so EQ boosts
        // never clip or distort audio, removing the need for a manual preamp slider.
        val positiveBoosts = normalizedBands.filter { it > 0f }.sortedDescending()
        val peakBoostDb = positiveBoosts.firstOrNull() ?: 0f
        val overlapBoostDb = if (positiveBoosts.size > 1) {
            positiveBoosts.drop(1).take(3).sum() * 0.16f
        } else {
            0f
        }
        val autoHeadroomDb = if (enabled && peakBoostDb > 0.05f) {
            -(peakBoostDb + overlapBoostDb).coerceAtMost(15f)
        } else {
            0f
        }
        val preampLinear = 10.0.pow(autoHeadroomDb.toDouble() / 20.0)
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
        compiledFilters = compileFilters(desiredConfig.get(), currentSampleRate)
        allocateFilterStates(currentChannelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        allocateFilterStates(currentChannelCount)
    }

    override fun onReset() {
        x1 = emptyArray()
        x2 = emptyArray()
        y1 = emptyArray()
        y2 = emptyArray()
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
        if (x1.size != channels) {
            allocateFilterStates(channels)
        }

        val bands = activeFilters.bands
        val preamp = activeFilters.preampLinear
        val isFloatPcm = currentEncoding == C.ENCODING_PCM_FLOAT
        val sampleCount = if (isFloatPcm) remaining / 4 else remaining / 2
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

            // Soft-clipping limiter above 0.92 full-scale to prevent harsh digital clipping on boosts
            val limited = if (abs(sample) > 0.92) {
                0.92 * (if (sample >= 0.0) 1.0 else -1.0) +
                    0.08 * tanh((sample - (if (sample >= 0.0) 0.92 else -0.92)) / 0.08)
            } else {
                sample
            }

            if (isFloatPcm) {
                outputBuffer.putFloat(limited.toFloat().coerceIn(-1f, 1f))
            } else {
                val outInt = (limited * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outputBuffer.putShort(outInt.toShort())
            }

            ch++
            if (ch >= channels) ch = 0
        }

        outputBuffer.flip()
    }

    private fun allocateFilterStates(channels: Int) {
        val safeChannels = channels.coerceIn(1, 8)
        x1 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        x2 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        y1 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
        y2 = Array(safeChannels) { DoubleArray(BAND_COUNT) }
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

        val BAND_FREQUENCIES_HZ = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )

        val BAND_LABELS = listOf(
            "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
        )
    }
}
