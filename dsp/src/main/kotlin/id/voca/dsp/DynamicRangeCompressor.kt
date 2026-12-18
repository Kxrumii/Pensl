package id.voca.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class CompressorConfig(
    val thresholdDb: Double,
    val ratio: Double,
    val kneeDb: Double = 6.0,
    val attackMs: Double = 10.0,
    val releaseMs: Double = 120.0,
    val makeupGainDb: Double = 0.0,
) {
    init {
        require(ratio >= 1.0) { "ratio must be >= 1.0, got $ratio" }
        require(kneeDb >= 0.0) { "kneeDb must be >= 0.0, got $kneeDb" }
        require(attackMs > 0.0 && releaseMs > 0.0) { "attackMs and releaseMs must be > 0" }
    }
}

/**
 * Feed-forward decoupled smooth dynamic range compressor with quadratic soft knee
 * (Giannoulis et al., 2012) operating in the dB domain.
 */
class DynamicRangeCompressor(
    sampleRate: Int,
    private val config: CompressorConfig,
) {
    private val alphaAttack = exp(-1.0 / (config.attackMs * 0.001 * sampleRate))
    private val alphaRelease = exp(-1.0 / (config.releaseMs * 0.001 * sampleRate))
    private var smoothedGainReductionDb = 0.0

    init {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
    }

    fun process(samples: FloatArray): FloatArray {
        val out = samples.copyOf()
        processInPlace(out)
        return out
    }

    fun processInPlace(samples: FloatArray) {
        for (i in samples.indices) {
            val x = samples[i].toDouble()
            val xDb = 20.0 * log10(max(abs(x), EPSILON))
            val targetGrDb = computeGainReductionDb(xDb)

            smoothedGainReductionDb = if (targetGrDb > smoothedGainReductionDb) {
                alphaAttack * smoothedGainReductionDb + (1.0 - alphaAttack) * targetGrDb
            } else {
                alphaRelease * smoothedGainReductionDb + (1.0 - alphaRelease) * targetGrDb
            }

            val totalGainDb = -smoothedGainReductionDb + config.makeupGainDb
            val linearGain = 10.0.pow(totalGainDb / 20.0)
            samples[i] = (x * linearGain).toFloat()
        }
    }

    fun reset() {
        smoothedGainReductionDb = 0.0
    }

    private fun computeGainReductionDb(inputDb: Double): Double {
        val overshoot = inputDb - config.thresholdDb
        val slope = 1.0 - 1.0 / config.ratio

        if (config.kneeDb <= 0.0) {
            return if (overshoot > 0.0) overshoot * slope else 0.0
        }

        val halfKnee = config.kneeDb * 0.5
        return when {
            overshoot <= -halfKnee -> 0.0
            overshoot >= halfKnee -> overshoot * slope
            else -> {
                val delta = overshoot + halfKnee
                slope * (delta * delta) / (2.0 * config.kneeDb)
            }
        }
    }

    companion object {
        private const val EPSILON = 1e-9
    }
}
