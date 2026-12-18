package id.voca.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Zero-latency-compensated lookahead brickwall peak limiter.
 * Guarantees output.size == input.size (no timing shift for synced A/B playback)
 * and |output[i]| <= 10^(ceilingDb / 20).
 */
class PeakLimiter(
    sampleRate: Int,
    val ceilingDb: Double = DEFAULT_CEILING_DB,
    lookaheadMs: Double = 5.0,
    releaseMs: Double = 50.0,
) {
    private val ceilingLinear = 10.0.pow(ceilingDb / 20.0)
    private val lookaheadSamples = ((lookaheadMs * 0.001) * sampleRate).roundToInt().coerceAtLeast(1)
    private val attackCoeff = exp(-2.2 / lookaheadSamples)
    private val releaseCoeff = exp(-1.0 / (releaseMs * 0.001 * sampleRate))

    init {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        require(ceilingDb <= 0.0) { "ceilingDb must be <= 0.0 dBFS, got $ceilingDb" }
    }

    fun process(samples: FloatArray): FloatArray {
        val out = samples.copyOf()
        processInPlace(out)
        return out
    }

    fun processInPlace(samples: FloatArray) {
        val n = samples.size
        if (n == 0) return

        val requiredGain = DoubleArray(n) { i ->
            val mag = abs(samples[i].toDouble())
            if (mag > ceilingLinear) ceilingLinear / mag else 1.0
        }

        // Sliding-window minimum over [i .. min(n - 1, i + lookaheadSamples)] in O(n)
        val lookaheadMinGain = DoubleArray(n)
        val deque = IntArray(n)
        var head = 0
        var tail = 0

        for (j in 0 until min(lookaheadSamples, n)) {
            while (tail > head && requiredGain[deque[tail - 1]] >= requiredGain[j]) {
                tail--
            }
            deque[tail++] = j
        }

        for (i in 0 until n) {
            val windowEnd = i + lookaheadSamples
            if (windowEnd < n) {
                while (tail > head && requiredGain[deque[tail - 1]] >= requiredGain[windowEnd]) {
                    tail--
                }
                deque[tail++] = windowEnd
            }
            while (head < tail && deque[head] < i) {
                head++
            }
            lookaheadMinGain[i] = requiredGain[deque[head]]
        }

        var smoothedGain = 1.0
        for (i in 0 until n) {
            val targetGain = lookaheadMinGain[i]
            smoothedGain = if (targetGain < smoothedGain) {
                attackCoeff * smoothedGain + (1.0 - attackCoeff) * targetGain
            } else {
                releaseCoeff * smoothedGain + (1.0 - releaseCoeff) * targetGain
            }
            val effectiveGain = min(smoothedGain, requiredGain[i])
            val limited = (samples[i].toDouble() * effectiveGain).coerceIn(-ceilingLinear, ceilingLinear)
            samples[i] = limited.toFloat()
        }
    }

    companion object {
        const val DEFAULT_CEILING_DB = -1.0
    }
}
