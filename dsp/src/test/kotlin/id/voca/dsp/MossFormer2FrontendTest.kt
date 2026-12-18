package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class MossFormer2FrontendTest {
    @Test
    fun mixedRadix1920FftAndIfftRoundTripsAccurately() {
        val re = DoubleArray(MossFormer2Frontend.WIN_LEN) { i ->
            0.5 * sin(2.0 * PI * 440.0 * i / MossFormer2Frontend.SAMPLE_RATE) +
                0.25 * sin(2.0 * PI * 3100.0 * i / MossFormer2Frontend.SAMPLE_RATE)
        }
        val orig = re.copyOf()
        val im = DoubleArray(MossFormer2Frontend.WIN_LEN)

        MossFormer2Frontend.fft1920(re, im)
        MossFormer2Frontend.ifft1920(re, im)

        var maxErr = 0.0
        for (i in orig.indices) {
            val err = abs(re[i] - orig[i])
            if (err > maxErr) maxErr = err
            assertEquals(0.0, im[i], 1e-9)
        }
        assertTrue("1920-point FFT/IFFT error $maxErr exceeded 1e-6", maxErr < 1e-6)
    }

    @Test
    fun stftAndMaskedIstftWithUnityMaskReconstructsSignal() {
        val len = 48_000
        val signal = FloatArray(len) { i ->
            (0.4 * sin(2.0 * PI * 350.0 * i / 48_000.0) +
                0.2 * sin(2.0 * PI * 2400.0 * i / 48_000.0)).toFloat()
        }

        val stft = MossFormer2Frontend.stft1920(signal)
        val unityMask = FloatArray(stft.numFrames * MossFormer2Frontend.NUM_BINS) { 1.0f }
        val reconstructed = MossFormer2Frontend.maskedIstft1920(stft, unityMask, len)

        assertEquals(len, reconstructed.size)
        val margin = MossFormer2Frontend.WIN_LEN
        var maxErr = 0.0f
        for (i in margin until (len - margin)) {
            val err = abs(reconstructed[i] - signal[i])
            if (err > maxErr) maxErr = err
        }
        assertTrue("STFT/iSTFT reconstruction error $maxErr exceeded 1e-3", maxErr < 1e-3f)
    }

    @Test
    fun extractFeaturesProducesExact4SecondShapeAndFiniteValues() {
        val samples4s = 192_000
        val signal = FloatArray(samples4s) { i ->
            (0.3 * sin(2.0 * PI * 600.0 * i / 48_000.0)).toFloat()
        }

        val features = MossFormer2Frontend.extractFeatures(signal)
        assertEquals(496 * 180, features.size)
        assertTrue(features.all { it.isFinite() })
    }

    @Test
    fun extractFeaturesOnZeroSignalRemainsFinite() {
        val zeros = FloatArray(MossFormer2Frontend.WIN_LEN * 2)
        val features = MossFormer2Frontend.extractFeatures(zeros)
        assertTrue(features.isNotEmpty())
        assertTrue(features.all { it.isFinite() })
    }

    @Test
    fun maskedIstftHandlesNonFiniteMaskValuesSafely() {
        val len = 4_800
        val signal = FloatArray(len) { i ->
            (0.3 * sin(2.0 * PI * 440.0 * i / 48_000.0)).toFloat()
        }
        val stft = MossFormer2Frontend.stft1920(signal)
        val corruptedMask = FloatArray(stft.numFrames * MossFormer2Frontend.NUM_BINS) { 0.8f }
        corruptedMask[0] = Float.NaN
        corruptedMask[10] = Float.POSITIVE_INFINITY
        corruptedMask[MossFormer2Frontend.WIN_LEN / 2] = Float.NEGATIVE_INFINITY

        val reconstructed = MossFormer2Frontend.maskedIstft1920(stft, corruptedMask, len)
        assertEquals(len, reconstructed.size)
        assertTrue(reconstructed.all { it.isFinite() })
    }

    @Test
    fun computeMaskStatsReportsRangeMeanSuppressionAndNonFiniteCount() {
        val mask = floatArrayOf(0.0f, 0.25f, 0.5f, 1.0f, Float.NaN, Float.POSITIVE_INFINITY)
        val stats = MossFormer2Frontend.computeMaskStats(mask)
        assertEquals(0.0f, stats.min, 1e-6f)
        assertEquals(1.0f, stats.max, 1e-6f)
        assertEquals(0.4375f, stats.mean, 1e-6f)
        assertEquals(0.5f, stats.suppressedRatio, 1e-6f)
        assertEquals(2, stats.nonFiniteCount)
    }
}
