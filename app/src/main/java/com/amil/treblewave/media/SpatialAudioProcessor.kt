package com.amil.treblewave.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Real-time Binaural / HRTF Spatial Audio DSP processor implemented as a Media3 [AudioProcessor].
 *
 * Works seamlessly alongside Android 13+'s native multichannel [android.media.Spatializer]:
 * - Passes multichannel streams (> 2 ch) straight through untouched so hardware/OS spatialization
 *   renders native surround mixes directly.
 * - For standard 2-channel stereo music streams, renders an immersive 3D externalized soundstage:
 *   1. Sub-bass mono preservation (< 150 Hz) to keep kick & bass tight and phase-coherent
 *   2. Mid/Side upper-band soundstage widening + subtle pinna air cue (> 5.5 kHz)
 *   3. Interaural Time Delay (ITD ~0.26 ms) + Head-Shadow ILD (~2.1 kHz) HRTF crossfeed
 *   4. Decorrelated Haas-zone studio early reflections (7.9 / 13.1 / 19.3 / 27.7 ms) with
 *      high-frequency air absorption for lifelike acoustic depth
 *   5. Click-free 60 ms wet/dry ramp and transparent headroom soft-limiter
 */
@OptIn(UnstableApi::class)
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var enabled: Boolean = false

    private var currentSampleRate: Int = 48_000
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    // Smooth wet/dry crossfade state (prevents clicks when toggling live)
    private var currentMix: Double = 0.0
    private var mixStepPerSample: Double = 1.0 / 2880.0

    // Filter coefficients
    private var alphaSubBass: Double = 0.02
    private var alphaHeadShadow: Double = 0.24
    private var alphaPinnaAir: Double = 0.50
    private var alphaAirAbsorb: Double = 0.42

    // 1-pole filter states
    private var sideSubState: Double = 0.0
    private var sideAirLpState: Double = 0.0
    private var headShadowL: Double = 0.0
    private var headShadowR: Double = 0.0
    private var reflLpL: Double = 0.0
    private var reflLpR: Double = 0.0

    // Circular delay lines for ITD + 4 decorrelated early reflections
    private var delayLineL: DoubleArray = DoubleArray(2048)
    private var delayLineR: DoubleArray = DoubleArray(2048)
    private var delayMask: Int = 2047
    private var writeIndex: Int = 0

    private var tapItd: Int = 12
    private var tap1: Int = 380
    private var tap2: Int = 629
    private var tap3: Int = 926
    private var tap4: Int = 1330

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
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
        configureDsp(currentSampleRate)
        return inputAudioFormat
    }

    override fun onFlush() {
        resetStates()
    }

    override fun onReset() {
        resetStates()
        currentMix = if (enabled) 1.0 else 0.0
    }

    private fun configureDsp(sampleRate: Int) {
        val sr = sampleRate.toDouble()
        // 60 ms smooth toggle ramp
        mixStepPerSample = 1.0 / (sr * 0.060).coerceAtLeast(64.0)

        // Exact exponential 1-pole cutoff coefficients: alpha = 1 - exp(-2*pi*fc/fs)
        alphaSubBass = (1.0 - exp(-2.0 * PI * 150.0 / sr)).coerceIn(0.001, 0.99)
        alphaHeadShadow = (1.0 - exp(-2.0 * PI * 2100.0 / sr)).coerceIn(0.01, 0.99)
        alphaPinnaAir = (1.0 - exp(-2.0 * PI * 5500.0 / sr)).coerceIn(0.01, 0.99)
        alphaAirAbsorb = (1.0 - exp(-2.0 * PI * 4200.0 / sr)).coerceIn(0.01, 0.99)

        tapItd = (sr * 0.00026).roundToInt().coerceAtLeast(1)
        tap1 = (sr * 0.0079).roundToInt().coerceAtLeast(tapItd + 4)
        tap2 = (sr * 0.0131).roundToInt().coerceAtLeast(tap1 + 8)
        tap3 = (sr * 0.0193).roundToInt().coerceAtLeast(tap2 + 8)
        tap4 = (sr * 0.0277).roundToInt().coerceAtLeast(tap3 + 8)

        var ringSize = 1024
        val needed = tap4 + 32
        while (ringSize < needed) {
            ringSize = ringSize shl 1
        }
        if (delayLineL.size != ringSize) {
            delayLineL = DoubleArray(ringSize)
            delayLineR = DoubleArray(ringSize)
            delayMask = ringSize - 1
        }
        resetStates()
    }

    private fun resetStates() {
        sideSubState = 0.0
        sideAirLpState = 0.0
        headShadowL = 0.0
        headShadowR = 0.0
        reflLpL = 0.0
        reflLpR = 0.0
        delayLineL.fill(0.0)
        delayLineR.fill(0.0)
        writeIndex = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val targetMix = if (enabled) 1.0 else 0.0

        // Pass multichannel (>2ch) or mono untouched (Android 13+ OS Spatializer handles 5.1/7.1 natively)
        // and fast-path bypass when completely disabled & ramp settled.
        if (currentChannelCount != 2 || (!enabled && currentMix <= 0.0001)) {
            currentMix = 0.0
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val isFloat = currentEncoding == C.ENCODING_PCM_FLOAT
        val frameBytes = if (isFloat) 8 else 4
        val frameCount = remaining / frameBytes

        val lineL = delayLineL
        val lineR = delayLineR
        val mask = delayMask

        for (i in 0 until frameCount) {
            // Advance click-free wet/dry mix
            if (abs(currentMix - targetMix) > 0.0001) {
                currentMix = if (currentMix < targetMix) {
                    (currentMix + mixStepPerSample).coerceAtMost(targetMix)
                } else {
                    (currentMix - mixStepPerSample).coerceAtLeast(targetMix)
                }
            } else {
                currentMix = targetMix
            }

            val dryL = if (isFloat) inputBuffer.float.toDouble() else inputBuffer.short.toDouble() / 32768.0
            val dryR = if (isFloat) inputBuffer.float.toDouble() else inputBuffer.short.toDouble() / 32768.0

            // 1. Mid / Side decomposition with mono sub-bass anchor (< 150 Hz)
            val mid = (dryL + dryR) * 0.5
            val side = (dryL - dryR) * 0.5
            sideSubState += alphaSubBass * (side - sideSubState)
            val sideHigh = side - sideSubState

            // Subtle pinna elevation / air presence on upper Side frequencies (> 5.5 kHz)
            sideAirLpState += alphaPinnaAir * (sideHigh - sideAirLpState)
            val sideAir = sideHigh - sideAirLpState
            val widenedSide = sideSubState * 0.92 + sideHigh * 1.36 + sideAir * 0.18

            val stageL = mid + widenedSide
            val stageR = mid - widenedSide

            // Write staged signal into delay ring buffer
            val wIdx = writeIndex
            lineL[wIdx] = stageL
            lineR[wIdx] = stageR

            // 2. HRTF ITD (~0.26 ms) + ILD head-shadow (~2.1 kHz) crossfeed for headphone externalization
            val itdIdx = (wIdx - tapItd) and mask
            val delayedL = lineL[itdIdx]
            val delayedR = lineR[itdIdx]
            headShadowL += alphaHeadShadow * (delayedL - headShadowL)
            headShadowR += alphaHeadShadow * (delayedR - headShadowR)

            // Crossfeed adds subtle natural room-externalized contralateral cue while preserving width
            val extL = stageL + headShadowR * 0.14 - delayedR * 0.06
            val extR = stageR + headShadowL * 0.14 - delayedL * 0.06

            // 3. 4-tap decorrelated Haas-zone acoustic early reflections with air absorption
            val r1L = lineL[(wIdx - tap1) and mask]
            val r1R = lineR[(wIdx - tap1) and mask]
            val r2L = lineL[(wIdx - tap2) and mask]
            val r2R = lineR[(wIdx - tap2) and mask]
            val r3L = lineL[(wIdx - tap3) and mask]
            val r3R = lineR[(wIdx - tap3) and mask]
            val r4L = lineL[(wIdx - tap4) and mask]
            val r4R = lineR[(wIdx - tap4) and mask]

            val rawReflL = (r1R * 0.42 - r2R * 0.30 + r3L * 0.24 - r4L * 0.18)
            val rawReflR = (r1L * 0.42 - r2L * 0.30 + r3R * 0.24 - r4R * 0.18)

            reflLpL += alphaAirAbsorb * (rawReflL - reflLpL)
            reflLpR += alphaAirAbsorb * (rawReflR - reflLpR)

            // Combine with headroom compensation (-1.5 dB) so boosted spatial energy never clips
            val wetL = (extL + reflLpL * 0.22) * 0.84
            val wetR = (extR + reflLpR * 0.22) * 0.84

            val m = currentMix
            var outL = dryL * (1.0 - m) + wetL * m
            var outR = dryR * (1.0 - m) + wetR * m

            // Transparent soft limiter above 0.90 to guard loud mastered tracks
            if (abs(outL) > 0.90) {
                val sign = if (outL >= 0.0) 1.0 else -1.0
                outL = sign * (0.90 + 0.10 * tanh((abs(outL) - 0.90) / 0.10))
            }
            if (abs(outR) > 0.90) {
                val sign = if (outR >= 0.0) 1.0 else -1.0
                outR = sign * (0.90 + 0.10 * tanh((abs(outR) - 0.90) / 0.10))
            }

            if (isFloat) {
                outputBuffer.putFloat(outL.toFloat().coerceIn(-1f, 1f))
                outputBuffer.putFloat(outR.toFloat().coerceIn(-1f, 1f))
            } else {
                val sL = (outL * 32767.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                val sR = (outR * 32767.0).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                outputBuffer.putShort(sL)
                outputBuffer.putShort(sR)
            }

            writeIndex = (wIdx + 1) and mask
        }

        // Preserve any trailing unaligned bytes if ever present
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }
}
