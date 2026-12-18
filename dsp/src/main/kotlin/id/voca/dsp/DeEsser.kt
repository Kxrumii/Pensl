package id.voca.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class DeEsserConfig(
    val enabled: Boolean = true,
    val centerFreqHz: Double = 6500.0,
    val q: Double = 1.6,
    val thresholdDb: Double = -22.0,
    val maxReductionDb: Double = 6.0,
    val attackMs: Double = 2.0,
    val releaseMs: Double = 45.0,
) {
    init {
        require(centerFreqHz > 0.0) { "centerFreqHz must be positive" }
        require(q > 0.0) { "q must be positive" }
        require(maxReductionDb >= 0.0) { "maxReductionDb must be >= 0.0" }
        require(attackMs > 0.0 && releaseMs > 0.0) { "attackMs and releaseMs must be > 0" }
    }
}

/**
 * Split-band dynamic De-Esser that isolates harsh sibilance around 5-8 kHz via a bandpass
 * filter and attenuates only the excess sibilant energy above thresholdDb.
 */
class DeEsser(
    sampleRate: Int,
    private val config: DeEsserConfig,
) {
    private val sibilanceFilter = BiquadFilter.bandPass(sampleRate, config.centerFreqHz, config.q)
    private val alphaAttack = exp(-1.0 / (config.attackMs * 0.001 * sampleRate))
    private val alphaRelease = exp(-1.0 / (config.releaseMs * 0.001 * sampleRate))
    private var smoothedReductionDb = 0.0

    init {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
    }

    fun process(samples: FloatArray): FloatArray {
        val out = samples.copyOf()
        processInPlace(out)
        return out
    }

    fun processInPlace(samples: FloatArray) {
        if (!config.enabled || config.maxReductionDb <= 0.0) return

        for (i in samples.indices) {
            val x = samples[i].toDouble()
            val sib = sibilanceFilter.processSample(x)
            val sibDb = 20.0 * log10(max(abs(sib), EPSILON))
            val overshoot = sibDb - config.thresholdDb
            val targetReductionDb = if (overshoot > 0.0) {
                min(overshoot * 0.75, config.maxReductionDb)
            } else {
                0.0
            }

            smoothedReductionDb = if (targetReductionDb > smoothedReductionDb) {
                alphaAttack * smoothedReductionDb + (1.0 - alphaAttack) * targetReductionDb
            } else {
                alphaRelease * smoothedReductionDb + (1.0 - alphaRelease) * targetReductionDb
            }

            val bandGain = 10.0.pow(-smoothedReductionDb / 20.0)
            samples[i] = (x - sib * (1.0 - bandGain)).toFloat()
        }
    }

    fun reset() {
        sibilanceFilter.reset()
        smoothedReductionDb = 0.0
    }

    companion object {
        private const val EPSILON = 1e-9
    }
}
