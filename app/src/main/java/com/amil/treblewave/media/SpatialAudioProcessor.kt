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
 * Real-time 3D Binaural Spatial Audio DSP processor implemented as a Media3 [AudioProcessor].
 *
 * Works seamlessly on headphones, Bluetooth earbuds, and speakers, and passes multichannel (> 2 ch)
 * streams straight through so Android 13+'s native [android.media.Spatializer] can render native
 * surround mixes directly:
 * 1. Sub-bass mono anchor (< 130 Hz) keeps kick & bass tight, punchy, and phase-coherent.
 * 2. Wide Mid/Side 3D soundstage expansion with pinna elevation presence (> 3.8 kHz) and
 *    subtle asymmetric micro-Haas stereo decorrelation (~0.75 ms) so instruments wrap around
 *    the listener outside the head while lead vocals remain focused in front.
 * 3. 6-tap cross-coupled 3D acoustic room early reflections (9.3..53.9 ms) with warm air
 *    absorption (~3.6 kHz) and gentle Schroeder all-pass diffusion for natural spatial depth.
 * 4. Loudness-matched output with click-free 55 ms live wet/dry crossfade and transparent
 *    soft-knee limiter so toggling Spatial Audio on/off is immediately audible and distortion-free.
 */
@OptIn(UnstableApi::class)
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var enabled: Boolean = false

    private var currentSampleRate: Int = 48_000
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    // Click-free wet/dry ramp state
    private var currentMix: Double = 0.0
    private var mixStepPerSample: Double = 1.0 / 2640.0

    // 1-pole filter coefficients
    private var alphaSubBass: Double = 0.017
    private var alphaPinnaPresence: Double = 0.38
    private var alphaAirAbsorb: Double = 0.37
    private var alphaHeadShadow: Double = 0.22

    // Filter states
    private var sideSubState: Double = 0.0
    private var sidePresLpState: Double = 0.0
    private var reflLpL: Double = 0.0
    private var reflLpR: Double = 0.0
    private var crossLpL: Double = 0.0
    private var crossLpR: Double = 0.0

    // Circular delay buffers for micro-Haas + 6-tap 3D room early reflections
    private var delayLineL: DoubleArray = DoubleArray(4096)
    private var delayLineR: DoubleArray = DoubleArray(4096)
    private var delayMask: Int = 4095
    private var writeIndex: Int = 0

    // Short all-pass diffuser buffers for smooth spatial tail without metallic ringing
    private var apBufL: DoubleArray = DoubleArray(512)
    private var apBufR: DoubleArray = DoubleArray(512)
    private var apMask: Int = 511
    private var apIndex: Int = 0
    private var apTapL: Int = 211
    private var apTapR: Int = 263

    private var tapHaasL: Int = 18
    private var tapHaasR: Int = 34
    private var tapCross: Int = 14
    private var tap1: Int = 446
    private var tap2: Int = 754
    private var tap3: Int = 1109
    private var tap4: Int = 1522
    private var tap5: Int = 1982
    private var tap6: Int = 2587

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
        // 55 ms smooth click-free toggle ramp
        mixStepPerSample = 1.0 / (sr * 0.055).coerceAtLeast(64.0)

        alphaSubBass = (1.0 - exp(-2.0 * PI * 130.0 / sr)).coerceIn(0.001, 0.99)
        alphaPinnaPresence = (1.0 - exp(-2.0 * PI * 3600.0 / sr)).coerceIn(0.01, 0.99)
        alphaAirAbsorb = (1.0 - exp(-2.0 * PI * 3400.0 / sr)).coerceIn(0.01, 0.99)
        alphaHeadShadow = (1.0 - exp(-2.0 * PI * 1800.0 / sr)).coerceIn(0.01, 0.99)

        tapCross = (sr * 0.00029).roundToInt().coerceAtLeast(1)
        tapHaasL = (sr * 0.00038).roundToInt().coerceAtLeast(2)
        tapHaasR = (sr * 0.00072).roundToInt().coerceAtLeast(tapHaasL + 2)
        tap1 = (sr * 0.0093).roundToInt().coerceAtLeast(tapHaasR + 8)
        tap2 = (sr * 0.0157).roundToInt().coerceAtLeast(tap1 + 12)
        tap3 = (sr * 0.0231).roundToInt().coerceAtLeast(tap2 + 12)
        tap4 = (sr * 0.0317).roundToInt().coerceAtLeast(tap3 + 12)
        tap5 = (sr * 0.0413).roundToInt().coerceAtLeast(tap4 + 12)
        tap6 = (sr * 0.0539).roundToInt().coerceAtLeast(tap5 + 12)

        var ringSize = 2048
        val needed = tap6 + 64
        while (ringSize < needed) {
            ringSize = ringSize shl 1
        }
        if (delayLineL.size != ringSize) {
            delayLineL = DoubleArray(ringSize)
            delayLineR = DoubleArray(ringSize)
            delayMask = ringSize - 1
        }

        apTapL = (sr * 0.0043).roundToInt().coerceAtLeast(16)
        apTapR = (sr * 0.0055).roundToInt().coerceAtLeast(20)
        var apSize = 256
        while (apSize < apTapR + 16) {
            apSize = apSize shl 1
        }
        if (apBufL.size != apSize) {
            apBufL = DoubleArray(apSize)
            apBufR = DoubleArray(apSize)
            apMask = apSize - 1
        }

        resetStates()
        currentMix = if (enabled) 1.0 else 0.0
    }

    private fun resetStates() {
        sideSubState = 0.0
        sidePresLpState = 0.0
        reflLpL = 0.0
        reflLpR = 0.0
        crossLpL = 0.0
        crossLpR = 0.0
        delayLineL.fill(0.0)
        delayLineR.fill(0.0)
        apBufL.fill(0.0)
        apBufR.fill(0.0)
        writeIndex = 0
        apIndex = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val targetMix = if (enabled) 1.0 else 0.0

        // Pass multichannel (>2ch) or mono untouched, and zero-cost bypass when off & settled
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
        val apL = apBufL
        val apR = apBufR
        val aMask = apMask

        for (i in 0 until frameCount) {
            // Smooth live wet/dry crossfade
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

            // 1. Mid / Side decomposition with tight mono sub-bass (< 130 Hz)
            val mid = (dryL + dryR) * 0.5
            val side = (dryL - dryR) * 0.5
            sideSubState += alphaSubBass * (side - sideSubState)
            val sideUpper = side - sideSubState

            // Pinna elevation air/presence cue (> 3.6 kHz) on upper Side energy
            sidePresLpState += alphaPinnaPresence * (sideUpper - sidePresLpState)
            val sideAir = sideUpper - sidePresLpState

            // Expansive 3D stereo soundstage width while keeping center vocal image grounded
            val widenedSide = sideSubState * 0.90 + sideUpper * 1.68 + sideAir * 0.42
            val stageL = mid * 0.96 + widenedSide
            val stageR = mid * 0.96 - widenedSide

            val wIdx = writeIndex
            lineL[wIdx] = stageL
            lineR[wIdx] = stageR

            // 2. Micro-Haas binaural decorrelation + subtle HRTF head-shadow externalization
            val haasSideL = lineL[(wIdx - tapHaasL) and mask] - lineR[(wIdx - tapHaasL) and mask]
            val haasSideR = lineR[(wIdx - tapHaasR) and mask] - lineL[(wIdx - tapHaasR) and mask]

            val crossIdx = (wIdx - tapCross) and mask
            crossLpL += alphaHeadShadow * (lineL[crossIdx] - crossLpL)
            crossLpR += alphaHeadShadow * (lineR[crossIdx] - crossLpR)

            val directL = stageL + haasSideL * 0.14 + crossLpR * 0.07
            val directR = stageR + haasSideR * 0.14 + crossLpL * 0.07

            // 3. 6-tap cross-coupled 3D acoustic early reflections + Schroeder all-pass diffusion
            val r1L = lineL[(wIdx - tap1) and mask]
            val r1R = lineR[(wIdx - tap1) and mask]
            val r2L = lineL[(wIdx - tap2) and mask]
            val r2R = lineR[(wIdx - tap2) and mask]
            val r3L = lineL[(wIdx - tap3) and mask]
            val r3R = lineR[(wIdx - tap3) and mask]
            val r4L = lineL[(wIdx - tap4) and mask]
            val r4R = lineR[(wIdx - tap4) and mask]
            val r5L = lineL[(wIdx - tap5) and mask]
            val r5R = lineR[(wIdx - tap5) and mask]
            val r6L = lineL[(wIdx - tap6) and mask]
            val r6R = lineR[(wIdx - tap6) and mask]

            // Opposite-ear priority early reflections create unmistakable 3D spatial envelopment
            val rawReflL = r1R * 0.42 - r2L * 0.34 + r3R * 0.28 - r4L * 0.23 + r5R * 0.18 - r6L * 0.14
            val rawReflR = r1L * 0.42 - r2R * 0.34 + r3L * 0.28 - r4R * 0.23 + r5L * 0.18 - r6R * 0.14

            reflLpL += alphaAirAbsorb * (rawReflL - reflLpL)
            reflLpR += alphaAirAbsorb * (rawReflR - reflLpR)

            // 1st-order all-pass diffuser (g = 0.52) turns discrete taps into smooth 3D air
            val aIdx = apIndex
            val apDelL = apL[(aIdx - apTapL) and aMask]
            val apInL = reflLpL + apDelL * 0.52
            apL[aIdx] = apInL
            val diffL = apDelL - apInL * 0.52

            val apDelR = apR[(aIdx - apTapR) and aMask]
            val apInR = reflLpR + apDelR * 0.52
            apR[aIdx] = apInR
            val diffR = apDelR - apInR * 0.52

            // Loudness-matched blend (no volume drop when Spatial Audio turns on)
            val wetL = (directL + diffL * 0.34) * 0.94
            val wetR = (directR + diffR * 0.34) * 0.94

            val m = currentMix
            var outL = dryL * (1.0 - m) + wetL * m
            var outR = dryR * (1.0 - m) + wetR * m

            // Transparent soft-knee limiter above 0.88 for loud mastered tracks
            if (abs(outL) > 0.88) {
                val sign = if (outL >= 0.0) 1.0 else -1.0
                outL = sign * (0.88 + 0.12 * tanh((abs(outL) - 0.88) / 0.12))
            }
            if (abs(outR) > 0.88) {
                val sign = if (outR >= 0.0) 1.0 else -1.0
                outR = sign * (0.88 + 0.12 * tanh((abs(outR) - 0.88) / 0.12))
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
            apIndex = (aIdx + 1) and aMask
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }
}
