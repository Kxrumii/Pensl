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
        if (samples.isEmpty()) return
        val out = Stream().process(samples, last = true)
        System.arraycopy(out, 0, samples, 0, samples.size)
    }

    /**
     * Versi streaming: menerima sinyal per potongan dan menghasilkan keluaran yang sama persis dengan
     * [processInPlace] pada sinyal utuh. Karena limiter melihat [lookaheadSamples] ke depan, sampel
     * terakhir tiap potongan ditahan sampai potongan berikutnya datang. Potongan terakhir harus
     * dipanggil dengan `last = true` untuk mengeluarkan sisanya.
     */
    fun newStream(): Stream = Stream()

    inner class Stream internal constructor() {
        private var carry = FloatArray(0)
        private var smoothedGain = 1.0

        fun process(input: FloatArray, last: Boolean): FloatArray {
            val local = if (carry.isEmpty()) input else carry + input
            val n = local.size
            val emit = if (last) n else (n - lookaheadSamples).coerceAtLeast(0)
            if (emit == 0) {
                carry = local.copyOf()
                return FloatArray(0)
            }

            val requiredGain = DoubleArray(n) { i ->
                val mag = abs(local[i].toDouble())
                if (mag > ceilingLinear) ceilingLinear / mag else 1.0
            }

            // Sliding-window minimum over [i .. min(n - 1, i + lookaheadSamples)] in O(n)
            val lookaheadMinGain = DoubleArray(emit)
            val deque = IntArray(n)
            var head = 0
            var tail = 0

            for (j in 0 until min(lookaheadSamples, n)) {
                while (tail > head && requiredGain[deque[tail - 1]] >= requiredGain[j]) {
                    tail--
                }
                deque[tail++] = j
            }

            for (i in 0 until emit) {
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

            val out = FloatArray(emit)
            for (i in 0 until emit) {
                val targetGain = lookaheadMinGain[i]
                smoothedGain = if (targetGain < smoothedGain) {
                    attackCoeff * smoothedGain + (1.0 - attackCoeff) * targetGain
                } else {
                    releaseCoeff * smoothedGain + (1.0 - releaseCoeff) * targetGain
                }
                val effectiveGain = min(smoothedGain, requiredGain[i])
                val limited = (local[i].toDouble() * effectiveGain).coerceIn(-ceilingLinear, ceilingLinear)
                out[i] = limited.toFloat()
            }
            carry = if (emit < n) local.copyOfRange(emit, n) else FloatArray(0)
            return out
        }
    }

    companion object {
        const val DEFAULT_CEILING_DB = -1.0
    }
}
