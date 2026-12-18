package id.voca.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class StftFrames(
    val numFrames: Int,
    val numBins: Int,
    val real: FloatArray,
    val imag: FloatArray,
)

data class MaskStats(
    val min: Float,
    val mean: Float,
    val max: Float,
    val suppressedRatio: Float,
    val nonFiniteCount: Int,
)

/**
 * Pure-Kotlin 48 kHz frontend for ClearerVoice MossFormer2_SE_48K ONNX models:
 * - Kaldi 60-bin Mel filterbank + delta + delta-delta ([F, 180])
 * - Mixed-radix 1920-point STFT & masked iSTFT (hop 384, symmetric Hamming window)
 */
object MossFormer2Frontend {
    const val SAMPLE_RATE = 48_000
    const val WIN_LEN = 1920
    const val HOP_LEN = 384
    const val NUM_BINS = WIN_LEN / 2 + 1 // 961
    const val FBANK_FFT_LEN = 2048
    const val FBANK_BINS = FBANK_FFT_LEN / 2 + 1 // 1025
    const val NUM_MELS = 60
    const val FEATURE_DIM = NUM_MELS * 3 // 180
    private const val SCALE_IN = 32768.0
    private const val PREEMPHASIS = 0.97
    private const val FBANK_ENERGY_FLOOR = 1.1920929e-7

    private val hammingWindow = DoubleArray(WIN_LEN) { n ->
        0.54 - 0.46 * cos(2.0 * PI * n / (WIN_LEN - 1))
    }

    private val melFilters: Array<DoubleArray> = buildKaldiMelFilters()

    // Precomputed twiddle tables for 1920 = 128 x 15 mixed-radix FFT
    private val twiddle1920Re = Array(15) { k ->
        DoubleArray(128) { q -> cos(-2.0 * PI * (k * q) / WIN_LEN) }
    }
    private val twiddle1920Im = Array(15) { k ->
        DoubleArray(128) { q -> sin(-2.0 * PI * (k * q) / WIN_LEN) }
    }
    private val dft15Re = Array(15) { p ->
        DoubleArray(15) { k -> cos(-2.0 * PI * (p * k) / 15.0) }
    }
    private val dft15Im = Array(15) { p ->
        DoubleArray(15) { k -> sin(-2.0 * PI * (p * k) / 15.0) }
    }

    fun frameCount(sampleCount: Int): Int {
        if (sampleCount < WIN_LEN) return 0
        return 1 + (sampleCount - WIN_LEN) / HOP_LEN
    }

    fun extractFeatures(window: FloatArray): FloatArray {
        val frames = frameCount(window.size)
        require(frames > 0) { "Window length (${window.size}) must be >= $WIN_LEN" }

        val fbank = FloatArray(frames * NUM_MELS)
        val rawFrame = DoubleArray(WIN_LEN)
        val fftRe = DoubleArray(FBANK_FFT_LEN)
        val fftIm = DoubleArray(FBANK_FFT_LEN)
        val power = DoubleArray(FBANK_BINS)

        for (f in 0 until frames) {
            val offset = f * HOP_LEN
            var mean = 0.0
            for (n in 0 until WIN_LEN) {
                val v = window[offset + n].toDouble() * SCALE_IN
                rawFrame[n] = v
                mean += v
            }
            mean /= WIN_LEN

            for (n in 0 until WIN_LEN) {
                rawFrame[n] -= mean
            }

            // Kaldi pre-emphasis (in reverse order) + Hamming window + zero-pad to 2048
            fftRe.fill(0.0)
            fftIm.fill(0.0)
            for (n in WIN_LEN - 1 downTo 1) {
                val pre = rawFrame[n] - PREEMPHASIS * rawFrame[n - 1]
                fftRe[n] = pre * hammingWindow[n]
            }
            fftRe[0] = (rawFrame[0] * (1.0 - PREEMPHASIS)) * hammingWindow[0]

            fftRadix2(fftRe, fftIm)
            for (k in 0 until FBANK_BINS) {
                power[k] = fftRe[k] * fftRe[k] + fftIm[k] * fftIm[k]
            }

            val rowOffset = f * NUM_MELS
            for (m in 0 until NUM_MELS) {
                val filter = melFilters[m]
                var energy = 0.0
                for (k in 0 until FBANK_BINS) {
                    val w = filter[k]
                    if (w != 0.0) {
                        energy += power[k] * w
                    }
                }
                fbank[rowOffset + m] = ln(max(energy, FBANK_ENERGY_FLOOR)).toFloat()
            }
        }

        val delta1 = computeDeltas(fbank, frames, NUM_MELS)
        val delta2 = computeDeltas(delta1, frames, NUM_MELS)

        val out = FloatArray(frames * FEATURE_DIM)
        for (f in 0 until frames) {
            val srcOff = f * NUM_MELS
            val dstOff = f * FEATURE_DIM
            System.arraycopy(fbank, srcOff, out, dstOff, NUM_MELS)
            System.arraycopy(delta1, srcOff, out, dstOff + NUM_MELS, NUM_MELS)
            System.arraycopy(delta2, srcOff, out, dstOff + NUM_MELS * 2, NUM_MELS)
        }
        return out
    }

    fun stft1920(window: FloatArray): StftFrames {
        val frames = frameCount(window.size)
        require(frames > 0) { "Window length (${window.size}) must be >= $WIN_LEN" }

        val outRe = FloatArray(frames * NUM_BINS)
        val outIm = FloatArray(frames * NUM_BINS)
        val frameRe = DoubleArray(WIN_LEN)
        val frameIm = DoubleArray(WIN_LEN)
        val scratch = Fft1920Scratch()

        for (f in 0 until frames) {
            val offset = f * HOP_LEN
            for (n in 0 until WIN_LEN) {
                frameRe[n] = window[offset + n].toDouble() * SCALE_IN * hammingWindow[n]
                frameIm[n] = 0.0
            }
            fft1920(frameRe, frameIm, scratch)

            val dstOff = f * NUM_BINS
            for (k in 0 until NUM_BINS) {
                outRe[dstOff + k] = frameRe[k].toFloat()
                outIm[dstOff + k] = frameIm[k].toFloat()
            }
        }
        return StftFrames(frames, NUM_BINS, outRe, outIm)
    }

    fun maskedIstft1920(
        stft: StftFrames,
        mask: FloatArray,
        outputLength: Int,
    ): FloatArray {
        val frames = stft.numFrames
        require(mask.size >= frames * NUM_BINS) {
            "Mask size (${mask.size}) < required (${frames * NUM_BINS})"
        }

        val acc = DoubleArray(outputLength)
        val winSqSum = DoubleArray(outputLength)
        val specRe = DoubleArray(WIN_LEN)
        val specIm = DoubleArray(WIN_LEN)
        val scratch = Fft1920Scratch()

        for (f in 0 until frames) {
            val binOff = f * NUM_BINS
            val dcMask = mask[binOff].let { if (it.isFinite()) it.toDouble() else 0.0 }
            specRe[0] = stft.real[binOff].toDouble() * dcMask
            specIm[0] = 0.0

            val nyqIdx = WIN_LEN / 2
            val nyqMask = mask[binOff + nyqIdx].let { if (it.isFinite()) it.toDouble() else 0.0 }
            specRe[nyqIdx] = stft.real[binOff + nyqIdx].toDouble() * nyqMask
            specIm[nyqIdx] = 0.0

            for (k in 1 until nyqIdx) {
                val rawM = mask[binOff + k]
                val m = if (rawM.isFinite()) rawM.toDouble() else 0.0
                val re = stft.real[binOff + k].toDouble() * m
                val im = stft.imag[binOff + k].toDouble() * m
                specRe[k] = re
                specIm[k] = im
                specRe[WIN_LEN - k] = re
                specIm[WIN_LEN - k] = -im
            }

            ifft1920(specRe, specIm, scratch)

            val outOffset = f * HOP_LEN
            val limit = min(WIN_LEN, outputLength - outOffset)
            for (n in 0 until limit) {
                val w = hammingWindow[n]
                acc[outOffset + n] += specRe[n] * w
                winSqSum[outOffset + n] += w * w
            }
        }

        return FloatArray(outputLength) { i ->
            val denom = max(winSqSum[i], 1e-8)
            ((acc[i] / denom) / SCALE_IN).toFloat().coerceIn(-1.0f, 1.0f)
        }
    }

    internal fun fft1920(re: DoubleArray, im: DoubleArray, scratch: Fft1920Scratch = Fft1920Scratch()) {
        val colRe = scratch.colRe
        val colIm = scratch.colIm
        val subRe = scratch.subRe
        val subIm = scratch.subIm

        for (k in 0 until 15) {
            for (m in 0 until 128) {
                val idx = 15 * m + k
                subRe[m] = re[idx]
                subIm[m] = im[idx]
            }
            fftRadix2(subRe, subIm)
            val twRe = twiddle1920Re[k]
            val twIm = twiddle1920Im[k]
            val colOff = k * 128
            for (q in 0 until 128) {
                val ar = subRe[q]
                val ai = subIm[q]
                val wr = twRe[q]
                val wi = twIm[q]
                colRe[colOff + q] = ar * wr - ai * wi
                colIm[colOff + q] = ar * wi + ai * wr
            }
        }

        for (q in 0 until 128) {
            for (p in 0 until 15) {
                val dRe = dft15Re[p]
                val dIm = dft15Im[p]
                var sumRe = 0.0
                var sumIm = 0.0
                for (k in 0 until 15) {
                    val idx = k * 128 + q
                    val xr = colRe[idx]
                    val xi = colIm[idx]
                    val wr = dRe[k]
                    val wi = dIm[k]
                    sumRe += xr * wr - xi * wi
                    sumIm += xr * wi + xi * wr
                }
                val outIdx = 128 * p + q
                re[outIdx] = sumRe
                im[outIdx] = sumIm
            }
        }
    }

    internal fun ifft1920(re: DoubleArray, im: DoubleArray, scratch: Fft1920Scratch = Fft1920Scratch()) {
        for (i in 0 until WIN_LEN) {
            im[i] = -im[i]
        }
        fft1920(re, im, scratch)
        val invN = 1.0 / WIN_LEN
        for (i in 0 until WIN_LEN) {
            re[i] *= invN
            im[i] = -im[i] * invN
        }
    }

    internal fun fftRadix2(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val half = len shr 1
            val angle = -2.0 * PI / len
            val wStepRe = cos(angle)
            val wStepIm = sin(angle)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vIdx = i + k + half
                    val vRe = re[vIdx] * wRe - im[vIdx] * wIm
                    val vIm = re[vIdx] * wIm + im[vIdx] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[vIdx] = uRe - vRe
                    im[vIdx] = uIm - vIm
                    val nextWRe = wRe * wStepRe - wIm * wStepIm
                    wIm = wRe * wStepIm + wIm * wStepRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun computeDeltas(input: FloatArray, frames: Int, bins: Int): FloatArray {
        val out = FloatArray(frames * bins)
        val denom = 10.0 // 2 * (1^2 + 2^2) for win_length = 5
        for (t in 0 until frames) {
            val tm2 = (t - 2).coerceIn(0, frames - 1) * bins
            val tm1 = (t - 1).coerceIn(0, frames - 1) * bins
            val tp1 = (t + 1).coerceIn(0, frames - 1) * bins
            val tp2 = (t + 2).coerceIn(0, frames - 1) * bins
            val dst = t * bins
            for (b in 0 until bins) {
                val v = (-2.0 * input[tm2 + b] - input[tm1 + b] + input[tp1 + b] + 2.0 * input[tp2 + b]) / denom
                out[dst + b] = v.toFloat()
            }
        }
        return out
    }

    private fun buildKaldiMelFilters(): Array<DoubleArray> {
        fun hzToMel(hz: Double) = 1127.0 * ln(1.0 + hz / 700.0)
        val melLow = hzToMel(20.0)
        val melHigh = hzToMel(SAMPLE_RATE * 0.5)
        val melStep = (melHigh - melLow) / (NUM_MELS + 1)
        val fftBinWidth = SAMPLE_RATE.toDouble() / FBANK_FFT_LEN

        return Array(NUM_MELS) { m ->
            val leftMel = melLow + m * melStep
            val centerMel = melLow + (m + 1) * melStep
            val rightMel = melLow + (m + 2) * melStep
            DoubleArray(FBANK_BINS) { k ->
                val mel = hzToMel(k * fftBinWidth)
                val up = (mel - leftMel) / (centerMel - leftMel)
                val down = (rightMel - mel) / (rightMel - centerMel)
                max(0.0, min(up, down))
            }
        }
    }

    fun computeMaskStats(mask: FloatArray): MaskStats {
        if (mask.isEmpty()) {
            return MaskStats(min = 0f, mean = 0f, max = 0f, suppressedRatio = 0f, nonFiniteCount = 0)
        }
        var minVal = Float.POSITIVE_INFINITY
        var maxVal = Float.NEGATIVE_INFINITY
        var sum = 0.0
        var finiteCount = 0
        var suppressedCount = 0
        var nonFiniteCount = 0
        for (v in mask) {
            if (v.isFinite()) {
                if (v < minVal) minVal = v
                if (v > maxVal) maxVal = v
                sum += v.toDouble()
                finiteCount++
                if (v < 0.5f) suppressedCount++
            } else {
                nonFiniteCount++
            }
        }
        if (finiteCount == 0) {
            return MaskStats(
                min = 0f,
                mean = 0f,
                max = 0f,
                suppressedRatio = 0f,
                nonFiniteCount = nonFiniteCount,
            )
        }
        return MaskStats(
            min = minVal,
            mean = (sum / finiteCount).toFloat(),
            max = maxVal,
            suppressedRatio = suppressedCount.toFloat() / finiteCount.toFloat(),
            nonFiniteCount = nonFiniteCount,
        )
    }

    internal class Fft1920Scratch {
        val colRe = DoubleArray(WIN_LEN)
        val colIm = DoubleArray(WIN_LEN)
        val subRe = DoubleArray(128)
        val subIm = DoubleArray(128)
    }
}
