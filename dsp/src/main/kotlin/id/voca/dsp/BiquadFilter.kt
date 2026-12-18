package id.voca.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Second-order IIR biquad filter using Direct Form II Transposed with Double precision state.
 */
class BiquadFilter(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun processSample(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun processInPlace(samples: FloatArray) {
        for (i in samples.indices) {
            samples[i] = processSample(samples[i].toDouble()).toFloat()
        }
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    companion object {
        private const val BUTTERWORTH_Q = 0.7071067811865476

        fun fromCoefficients(
            b0: Double,
            b1: Double,
            b2: Double,
            a0: Double,
            a1: Double,
            a2: Double,
        ): BiquadFilter {
            require(a0 != 0.0) { "a0 must be non-zero" }
            return BiquadFilter(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0,
            )
        }

        fun highPass(
            sampleRate: Int,
            frequencyHz: Double,
            q: Double = BUTTERWORTH_Q,
        ): BiquadFilter {
            validateParams(sampleRate, frequencyHz, q)
            val w0 = 2.0 * PI * frequencyHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val b0 = (1.0 + cosW0) * 0.5
            val b1 = -(1.0 + cosW0)
            val b2 = (1.0 + cosW0) * 0.5
            val a0 = 1.0 + alpha
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha

            return fromCoefficients(b0, b1, b2, a0, a1, a2)
        }

        fun lowShelf(
            sampleRate: Int,
            frequencyHz: Double,
            gainDb: Double,
            q: Double = BUTTERWORTH_Q,
        ): BiquadFilter {
            validateParams(sampleRate, frequencyHz, q)
            if (gainDb == 0.0) return bypass()

            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * frequencyHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

            return fromCoefficients(b0, b1, b2, a0, a1, a2)
        }

        fun peakingEq(
            sampleRate: Int,
            frequencyHz: Double,
            gainDb: Double,
            q: Double,
        ): BiquadFilter {
            validateParams(sampleRate, frequencyHz, q)
            if (gainDb == 0.0) return bypass()

            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * frequencyHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cosW0
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha / a

            return fromCoefficients(b0, b1, b2, a0, a1, a2)
        }

        fun highShelf(
            sampleRate: Int,
            frequencyHz: Double,
            gainDb: Double,
            q: Double = BUTTERWORTH_Q,
        ): BiquadFilter {
            validateParams(sampleRate, frequencyHz, q)
            if (gainDb == 0.0) return bypass()

            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * frequencyHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

            return fromCoefficients(b0, b1, b2, a0, a1, a2)
        }

        fun bandPass(
            sampleRate: Int,
            frequencyHz: Double,
            q: Double,
        ): BiquadFilter {
            validateParams(sampleRate, frequencyHz, q)
            val w0 = 2.0 * PI * frequencyHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val b0 = alpha
            val b1 = 0.0
            val b2 = -alpha
            val a0 = 1.0 + alpha
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha

            return fromCoefficients(b0, b1, b2, a0, a1, a2)
        }

        fun bypass(): BiquadFilter = BiquadFilter(1.0, 0.0, 0.0, 0.0, 0.0)

        private fun validateParams(sampleRate: Int, frequencyHz: Double, q: Double) {
            require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
            require(frequencyHz > 0.0 && frequencyHz < sampleRate * 0.5) {
                "frequencyHz ($frequencyHz) must be within (0, Nyquist=${sampleRate * 0.5})"
            }
            require(q > 0.0) { "q must be positive, got $q" }
        }
    }
}
