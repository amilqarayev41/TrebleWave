package com.amil.treblewave.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * True Binaural 3D Spatial Audio DSP processor implemented as a Media3 [AudioProcessor].
 *
 * Implements a complete psychoacoustic 5.1 virtual loudspeaker + parametric HRTF + virtual
 * listening room (BRIR) pipeline running in real time on every stereo audio frame:
 *
 * 1. **Sub-bass LFE Anchor (< 115 Hz)**: Keeps kick and low-end tight, punchy, and phase-coherent
 *    while preventing muddy bass phase smear in the binaural field.
 * 2. **Active Stereo-to-5.1 Matrix Upmixer**:
 *    - **Center (0°)**: Adaptive center-dominance extraction isolates lead vocals & snare so they
 *      project forward outside the forehead instead of sitting inside the skull.
 *    - **Front L/R (±30°)**: Energy-preserving stereo stems (`dryUpper - center`) rendered as
 *      physical virtual studio monitors ahead of the listener.
 *    - **Surround L/R (±110°)**: Stereo ambient/side energy passed through asymmetric short
 *      phase-decorrelation all-pass filters (1.9 ms / 2.7 ms) so instruments wrap seamlessly
 *      around and behind the listener without comb-filtering the direct front mix.
 * 3. **Woodworth-Schlosberg Parametric HRTF (ITD + ILD + Pinna Spectral Cues)**:
 *    - **Frontal externalization**: Concha resonance (+2.2 dB @ 2.8 kHz) + frontal pinna notch
 *      (-3.6 dB @ 7.8 kHz, Q = 2.6) for authentic out-of-head front projection.
 *    - **Front ±30° binaural crossfeed**: 0.26 ms interaural time delay (ITD) + 1.75 kHz spherical
 *      head-shadow diffraction (ILD) to the contralateral ear.
 *    - **Surround ±110° wrap-around & elevation**: Lateral pinna dip (-4.2 dB @ 4.6 kHz, Q = 2.0),
 *      height-air elevation peak (+3.4 dB @ 10.4 kHz, Q = 1.5), 0.68 ms ITD, and 1.05 kHz far-ear
 *      head-shadow diffraction.
 * 4. **Binaural Virtual Listening Room (BRIR Early Reflections + 4×4 Unitary Hadamard FDN)**:
 *    - Cross-coupled early wall/ceiling reflections (8.7..24.7 ms) with head-shadow damping.
 *    - 4 mutually prime delay lines (19.1, 27.7, 37.3, 49.9 ms) mixed every sample via an exact
 *      orthogonal 4×4 Hadamard matrix with 4.2 kHz air-absorption damping (`RT60 ≈ 0.35 s`) and
 *      decorrelated binaural output taps (`IACC -> 0`) for natural out-of-head Listener Envelopment.
 * 5. **Loudness-Matched Output & Soft-Knee Limiter**: Click-free 60 ms live wet/dry crossfade,
 *    zero allocations in [queueInput], and transparent soft-knee limiting above 0.90.
 */
@OptIn(UnstableApi::class)
class SpatialAudioProcessor : BaseAudioProcessor() {

    private class Biquad {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        var z1 = 0.0
        var z2 = 0.0

        fun setPeaking(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
            val safeFreq = freqHz.coerceIn(40.0, sampleRate * 0.44)
            val safeQ = q.coerceAtLeast(0.35)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * safeQ)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * cosW0) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        inline fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    @Volatile
    private var enabled: Boolean = false

    private var currentSampleRate: Int = 48_000
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    // Click-free 60 ms wet/dry crossfade state
    private var currentMix: Double = 0.0
    private var mixStepPerSample: Double = 1.0 / 2880.0

    // 1-pole filter coefficients
    private var alphaLfe: Double = 0.015
    private var alphaEnv: Double = 0.0012
    private var alphaFrontShadow: Double = 0.20
    private var alphaSurroundShadow: Double = 0.13
    private var alphaEarlyDamp: Double = 0.37
    private var alphaFdnDamp: Double = 0.42

    // 1-pole filter states
    private var midLfeState: Double = 0.0
    private var sideLfeState: Double = 0.0
    private var midEnvState: Double = 0.0
    private var sideEnvState: Double = 0.0
    private var frontCrossLpL: Double = 0.0
    private var frontCrossLpR: Double = 0.0
    private var surrCrossLpL: Double = 0.0
    private var surrCrossLpR: Double = 0.0
    private var earlyLpL: Double = 0.0
    private var earlyLpR: Double = 0.0

    // Parametric HRTF Pinna Biquad Filters
    private val centerConcha = Biquad()     // +2.2 dB @ 2.8 kHz (frontal externalization)
    private val centerPinnaNotch = Biquad() // -3.6 dB @ 7.8 kHz (frontal pinna notch)
    private val frontPresL = Biquad()       // +1.4 dB @ 3.2 kHz (front ±30° presence)
    private val frontPresR = Biquad()
    private val surrPinnaDipL = Biquad()    // -4.2 dB @ 4.6 kHz (lateral ±110° pinna notch)
    private val surrPinnaDipR = Biquad()
    private val surrHeightAirL = Biquad()   // +3.4 dB @ 10.4 kHz (elevated height cue)
    private val surrHeightAirR = Biquad()

    // Woodworth-Schlosberg ITD delay rings (front ±30° = 0.26 ms, surround ±110° = 0.68 ms)
    private var itdFrontL = DoubleArray(128)
    private var itdFrontR = DoubleArray(128)
    private var itdSurrL = DoubleArray(128)
    private var itdSurrR = DoubleArray(128)
    private var itdMask = 127
    private var itdIdx = 0
    private var tapItdFront = 12
    private var tapItdSurr = 33

    // Asymmetric surround phase-decorrelation all-pass buffers (1.9 ms / 2.7 ms)
    private var decorrBufL = DoubleArray(256)
    private var decorrBufR = DoubleArray(256)
    private var decorrMask = 255
    private var decorrIdx = 0
    private var tapDecorrL = 91
    private var tapDecorrR = 130

    // Early binaural room reflection buffer (8.7, 13.1, 18.3, 24.7 ms)
    private var earlyBufL = DoubleArray(2048)
    private var earlyBufR = DoubleArray(2048)
    private var earlyMask = 2047
    private var earlyIdx = 0
    private var tapEr1 = 418
    private var tapEr2 = 629
    private var tapEr3 = 878
    private var tapEr4 = 1186

    // 4×4 Unitary Hadamard Feedback Delay Network (FDN) virtual listening room
    // Mutually prime lengths (~19.1 ms, 27.7 ms, 37.3 ms, 49.9 ms)
    private var fdn0 = DoubleArray(2048)
    private var fdn1 = DoubleArray(2048)
    private var fdn2 = DoubleArray(4096)
    private var fdn3 = DoubleArray(4096)
    private var fdnLen0 = 919
    private var fdnLen1 = 1327
    private var fdnLen2 = 1789
    private var fdnLen3 = 2393
    private var fdnIdx0 = 0
    private var fdnIdx1 = 0
    private var fdnIdx2 = 0
    private var fdnIdx3 = 0
    private var fdnLp0 = 0.0
    private var fdnLp1 = 0.0
    private var fdnLp2 = 0.0
    private var fdnLp3 = 0.0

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

    private fun nextPow2(minSize: Int): Int {
        var n = 64
        while (n < minSize) n = n shl 1
        return n
    }

    private fun configureDsp(sampleRate: Int) {
        val sr = sampleRate.toDouble()
        mixStepPerSample = 1.0 / (sr * 0.060).coerceAtLeast(64.0)

        // 1-pole crossover, envelope, head-shadow diffraction & room air-absorption coefficients
        alphaLfe = (1.0 - exp(-2.0 * PI * 115.0 / sr)).coerceIn(0.001, 0.95)
        alphaEnv = (1.0 - exp(-1.0 / (sr * 0.018).coerceAtLeast(16.0))).coerceIn(0.0002, 0.5)
        alphaFrontShadow = (1.0 - exp(-2.0 * PI * 1750.0 / sr)).coerceIn(0.01, 0.95)
        alphaSurroundShadow = (1.0 - exp(-2.0 * PI * 1050.0 / sr)).coerceIn(0.01, 0.95)
        alphaEarlyDamp = (1.0 - exp(-2.0 * PI * 3600.0 / sr)).coerceIn(0.01, 0.95)
        alphaFdnDamp = (1.0 - exp(-2.0 * PI * 4200.0 / sr)).coerceIn(0.01, 0.95)

        // Parametric Pinna HRTF EQ curves
        centerConcha.setPeaking(sr, 2800.0, 1.4, 2.2)
        centerPinnaNotch.setPeaking(sr, 7800.0, 2.6, -3.6)
        frontPresL.setPeaking(sr, 3200.0, 1.3, 1.4)
        frontPresR.setPeaking(sr, 3200.0, 1.3, 1.4)
        surrPinnaDipL.setPeaking(sr, 4600.0, 2.0, -4.2)
        surrPinnaDipR.setPeaking(sr, 4600.0, 2.0, -4.2)
        surrHeightAirL.setPeaking(sr, 10400.0, 1.5, 3.4)
        surrHeightAirR.setPeaking(sr, 10400.0, 1.5, 3.4)

        // Woodworth-Schlosberg ITD taps (0.26 ms @ ±30°, 0.68 ms @ ±110°)
        tapItdFront = (sr * 0.00026).roundToInt().coerceAtLeast(1)
        tapItdSurr = (sr * 0.00068).roundToInt().coerceAtLeast(tapItdFront + 2)
        val itdSize = nextPow2(tapItdSurr + 16)
        if (itdFrontL.size != itdSize) {
            itdFrontL = DoubleArray(itdSize)
            itdFrontR = DoubleArray(itdSize)
            itdSurrL = DoubleArray(itdSize)
            itdSurrR = DoubleArray(itdSize)
            itdMask = itdSize - 1
        }

        // Asymmetric surround phase-decorrelation all-pass delays (1.9 ms / 2.7 ms)
        tapDecorrL = (sr * 0.0019).roundToInt().coerceAtLeast(8)
        tapDecorrR = (sr * 0.0027).roundToInt().coerceAtLeast(tapDecorrL + 4)
        val decorrSize = nextPow2(tapDecorrR + 16)
        if (decorrBufL.size != decorrSize) {
            decorrBufL = DoubleArray(decorrSize)
            decorrBufR = DoubleArray(decorrSize)
            decorrMask = decorrSize - 1
        }

        // Early binaural room reflections (8.7, 13.1, 18.3, 24.7 ms)
        tapEr1 = (sr * 0.0087).roundToInt().coerceAtLeast(16)
        tapEr2 = (sr * 0.0131).roundToInt().coerceAtLeast(tapEr1 + 8)
        tapEr3 = (sr * 0.0183).roundToInt().coerceAtLeast(tapEr2 + 8)
        tapEr4 = (sr * 0.0247).roundToInt().coerceAtLeast(tapEr3 + 8)
        val earlySize = nextPow2(tapEr4 + 32)
        if (earlyBufL.size != earlySize) {
            earlyBufL = DoubleArray(earlySize)
            earlyBufR = DoubleArray(earlySize)
            earlyMask = earlySize - 1
        }

        // 4×4 Hadamard FDN delay line lengths (~19.1, 27.7, 37.3, 49.9 ms)
        fdnLen0 = ((sr * 0.0191).roundToInt() or 1).coerceAtLeast(67)
        fdnLen1 = ((sr * 0.0277).roundToInt() or 1).coerceAtLeast(fdnLen0 + 40)
        fdnLen2 = ((sr * 0.0373).roundToInt() or 1).coerceAtLeast(fdnLen1 + 40)
        fdnLen3 = ((sr * 0.0499).roundToInt() or 1).coerceAtLeast(fdnLen2 + 40)
        if (fdn0.size < fdnLen0) fdn0 = DoubleArray(fdnLen0 + 16)
        if (fdn1.size < fdnLen1) fdn1 = DoubleArray(fdnLen1 + 16)
        if (fdn2.size < fdnLen2) fdn2 = DoubleArray(fdnLen2 + 16)
        if (fdn3.size < fdnLen3) fdn3 = DoubleArray(fdnLen3 + 16)

        resetStates()
        currentMix = if (enabled) 1.0 else 0.0
    }

    private fun resetStates() {
        midLfeState = 0.0
        sideLfeState = 0.0
        midEnvState = 0.0
        sideEnvState = 0.0
        frontCrossLpL = 0.0
        frontCrossLpR = 0.0
        surrCrossLpL = 0.0
        surrCrossLpR = 0.0
        earlyLpL = 0.0
        earlyLpR = 0.0

        centerConcha.reset()
        centerPinnaNotch.reset()
        frontPresL.reset()
        frontPresR.reset()
        surrPinnaDipL.reset()
        surrPinnaDipR.reset()
        surrHeightAirL.reset()
        surrHeightAirR.reset()

        itdFrontL.fill(0.0)
        itdFrontR.fill(0.0)
        itdSurrL.fill(0.0)
        itdSurrR.fill(0.0)
        itdIdx = 0

        decorrBufL.fill(0.0)
        decorrBufR.fill(0.0)
        decorrIdx = 0

        earlyBufL.fill(0.0)
        earlyBufR.fill(0.0)
        earlyIdx = 0

        fdn0.fill(0.0)
        fdn1.fill(0.0)
        fdn2.fill(0.0)
        fdn3.fill(0.0)
        fdnIdx0 = 0
        fdnIdx1 = 0
        fdnIdx2 = 0
        fdnIdx3 = 0
        fdnLp0 = 0.0
        fdnLp1 = 0.0
        fdnLp2 = 0.0
        fdnLp3 = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val targetMix = if (enabled) 1.0 else 0.0

        // Pass multichannel (> 2ch) or mono untouched; zero-cost bypass when off & crossfade settled
        if (currentChannelCount != 2 || (!enabled && currentMix <= 0.0001)) {
            currentMix = 0.0
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val isFloat = currentEncoding == C.ENCODING_PCM_FLOAT
        val frameBytes = if (isFloat) 8 else 4
        val frameCount = remaining / frameBytes

        val iFrontL = itdFrontL
        val iFrontR = itdFrontR
        val iSurrL = itdSurrL
        val iSurrR = itdSurrR
        val iMask = itdMask

        val dBufL = decorrBufL
        val dBufR = decorrBufR
        val dMask = decorrMask

        val erL = earlyBufL
        val erR = earlyBufR
        val erMask = earlyMask

        val f0 = fdn0
        val f1 = fdn1
        val f2 = fdn2
        val f3 = fdn3
        val len0 = fdnLen0
        val len1 = fdnLen1
        val len2 = fdnLen2
        val len3 = fdnLen3

        // Studio listening room FDN feedback (RT60 ≈ 0.35 s: spacious, holographic, never muddy)
        val fdnFeedback = 0.42
        val decorrG = 0.55

        for (i in 0 until frameCount) {
            // Smooth 60 ms click-free wet/dry crossfade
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

            // 1. Sub-bass LFE (< 115 Hz) separation
            val mid = (dryL + dryR) * 0.5
            val side = (dryL - dryR) * 0.5
            midLfeState += alphaLfe * (mid - midLfeState)
            sideLfeState += alphaLfe * (side - sideLfeState)
            val lfe = midLfeState
            val midUpper = mid - lfe
            val sideUpper = side - sideLfeState

            // 2. Active Stereo-to-5.1 Matrix Upmix (energy-preserving C + FL/FR + decorrelated SL/SR)
            midEnvState += alphaEnv * (abs(midUpper) - midEnvState)
            sideEnvState += alphaEnv * (abs(sideUpper) - sideEnvState)
            val centerDominance = (midEnvState / (midEnvState + sideEnvState + 1e-6)).coerceIn(0.28, 0.82)

            val centerRaw = midUpper * centerDominance
            val flRaw = (midUpper - centerRaw) + sideUpper
            val frRaw = (midUpper - centerRaw) - sideUpper

            // Asymmetric Schroeder all-pass decorrelation for ±110° surround field
            val dIdx = decorrIdx
            val dlDelayed = dBufL[(dIdx - tapDecorrL) and dMask]
            val slIn = sideUpper
            val dlW = slIn + decorrG * dlDelayed
            dBufL[dIdx] = dlW
            val slDecorr = dlDelayed - decorrG * dlW

            val drDelayed = dBufR[(dIdx - tapDecorrR) and dMask]
            val srIn = -sideUpper
            val drW = srIn + decorrG * drDelayed
            dBufR[dIdx] = drW
            val srDecorr = drDelayed - decorrG * drW
            decorrIdx = (dIdx + 1) and dMask

            // 3. Parametric HRTF Pinna Spectral Shaping
            val centerExt = centerPinnaNotch.process(centerConcha.process(centerRaw))
            val flShaped = frontPresL.process(flRaw)
            val frShaped = frontPresR.process(frRaw)
            val slPinna = surrHeightAirL.process(surrPinnaDipL.process(slDecorr))
            val srPinna = surrHeightAirR.process(surrPinnaDipR.process(srDecorr))

            // 4. Woodworth-Schlosberg ITD + Head-Shadow ILD Binaural Synthesis
            val wItd = itdIdx
            iFrontL[wItd] = flShaped
            iFrontR[wItd] = frShaped
            iSurrL[wItd] = slPinna
            iSurrR[wItd] = srPinna

            // Front ±30° far-ear ITD (0.26 ms) + 1.75 kHz head-shadow ILD
            val frontDelayIdx = (wItd - tapItdFront) and iMask
            frontCrossLpL += alphaFrontShadow * (iFrontL[frontDelayIdx] - frontCrossLpL)
            frontCrossLpR += alphaFrontShadow * (iFrontR[frontDelayIdx] - frontCrossLpR)
            val frontBinL = flShaped + frontCrossLpR * 0.24
            val frontBinR = frShaped + frontCrossLpL * 0.24

            // Surround ±110° far-ear ITD (0.68 ms) + 1.05 kHz head-shadow ILD
            val surrDelayIdx = (wItd - tapItdSurr) and iMask
            surrCrossLpL += alphaSurroundShadow * (iSurrL[surrDelayIdx] - surrCrossLpL)
            surrCrossLpR += alphaSurroundShadow * (iSurrR[surrDelayIdx] - surrCrossLpR)
            val surrBinL = slPinna * 0.72 + surrCrossLpR * 0.22
            val surrBinR = srPinna * 0.72 + surrCrossLpL * 0.22
            itdIdx = (wItd + 1) and iMask

            // 5. Binaural Virtual Listening Room: Early Wall/Ceiling Reflections
            val erW = earlyIdx
            erL[erW] = flRaw + centerRaw * 0.55 + slDecorr * 0.45
            erR[erW] = frRaw + centerRaw * 0.55 + srDecorr * 0.45
            val r1L = erL[(erW - tapEr1) and erMask]
            val r1R = erR[(erW - tapEr1) and erMask]
            val r2L = erL[(erW - tapEr2) and erMask]
            val r2R = erR[(erW - tapEr2) and erMask]
            val r3L = erL[(erW - tapEr3) and erMask]
            val r3R = erR[(erW - tapEr3) and erMask]
            val r4L = erL[(erW - tapEr4) and erMask]
            val r4R = erR[(erW - tapEr4) and erMask]
            earlyIdx = (erW + 1) and erMask

            val rawEarlyL = r1R * 0.44 - r2L * 0.34 + r3R * 0.26 - r4L * 0.20
            val rawEarlyR = r1L * 0.44 - r2R * 0.34 + r3L * 0.26 - r4R * 0.20
            earlyLpL += alphaEarlyDamp * (rawEarlyL - earlyLpL)
            earlyLpR += alphaEarlyDamp * (rawEarlyR - earlyLpR)

            // 6. 4×4 Unitary Hadamard FDN Virtual Listening Room (decorrelated LEV envelopment)
            val d0 = f0[fdnIdx0]
            val d1 = f1[fdnIdx1]
            val d2 = f2[fdnIdx2]
            val d3 = f3[fdnIdx3]

            // Air-absorption low-pass damping per FDN line
            fdnLp0 += alphaFdnDamp * (d0 - fdnLp0)
            fdnLp1 += alphaFdnDamp * (d1 - fdnLp1)
            fdnLp2 += alphaFdnDamp * (d2 - fdnLp2)
            fdnLp3 += alphaFdnDamp * (d3 - fdnLp3)

            // Exact orthogonal 4×4 Hadamard matrix H4 * 0.5
            val h0 = (fdnLp0 + fdnLp1 + fdnLp2 + fdnLp3) * 0.5
            val h1 = (fdnLp0 - fdnLp1 + fdnLp2 - fdnLp3) * 0.5
            val h2 = (fdnLp0 + fdnLp1 - fdnLp2 - fdnLp3) * 0.5
            val h3 = (fdnLp0 - fdnLp1 - fdnLp2 + fdnLp3) * 0.5

            val in0 = flRaw * 0.65 + slDecorr * 0.55
            val in1 = frRaw * 0.65 + srDecorr * 0.55
            val in2 = centerRaw * 0.45 + slDecorr * 0.60
            val in3 = centerRaw * 0.45 - srDecorr * 0.60

            f0[fdnIdx0] = in0 + h0 * fdnFeedback
            f1[fdnIdx1] = in1 + h1 * fdnFeedback
            f2[fdnIdx2] = in2 + h2 * fdnFeedback
            f3[fdnIdx3] = in3 + h3 * fdnFeedback

            fdnIdx0 = if (fdnIdx0 + 1 >= len0) 0 else fdnIdx0 + 1
            fdnIdx1 = if (fdnIdx1 + 1 >= len1) 0 else fdnIdx1 + 1
            fdnIdx2 = if (fdnIdx2 + 1 >= len2) 0 else fdnIdx2 + 1
            fdnIdx3 = if (fdnIdx3 + 1 >= len3) 0 else fdnIdx3 + 1

            // Orthogonal binaural room readout (minimal IACC for immersive envelopment)
            val fdnOutL = (d0 - d1 + d2 - d3) * 0.35
            val fdnOutR = (d0 + d1 - d2 - d3) * 0.35

            // 7. Loudness-matched binaural sum
            val wetL = (
                lfe * 1.04 + sideLfeState * 0.60 +
                centerExt * 0.88 +
                frontBinL * 0.90 +
                surrBinL +
                earlyLpL * 0.22 +
                fdnOutL * 0.24
            ) * 0.92
            val wetR = (
                lfe * 1.04 - sideLfeState * 0.60 +
                centerExt * 0.88 +
                frontBinR * 0.90 +
                surrBinR +
                earlyLpR * 0.22 +
                fdnOutR * 0.24
            ) * 0.92

            val m = currentMix
            val outL = softLimit(dryL + (wetL - dryL) * m)
            val outR = softLimit(dryR + (wetR - dryR) * m)

            if (isFloat) {
                outputBuffer.putFloat(outL.toFloat())
                outputBuffer.putFloat(outR.toFloat())
            } else {
                outputBuffer.putShort((outL * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
                outputBuffer.putShort((outR * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
            }
        }

        outputBuffer.flip()
    }

    private fun softLimit(sample: Double): Double {
        val absVal = abs(sample)
        if (absVal <= 0.90) return sample
        val sign = if (sample >= 0.0) 1.0 else -1.0
        return sign * (0.90 + 0.095 * tanh((absVal - 0.90) / 0.14))
    }
}
