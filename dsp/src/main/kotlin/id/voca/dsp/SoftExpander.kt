package id.voca.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ExpanderConfig(
    val enabled: Boolean = true,
    val thresholdDb: Double = -44.0,
    val ratio: Double = 2.2,
    val maxRangeDb: Double = 14.0,
    val kneeDb: Double = 6.0,
    val attackMs: Double = 5.0,
    val releaseMs: Double = 140.0,
) {
    init {
        require(ratio >= 1.0) { "ratio must be >= 1.0, got $ratio" }
        require(maxRangeDb >= 0.0) { "maxRangeDb must be >= 0.0, got $maxRangeDb" }
        require(kneeDb >= 0.0) { "kneeDb must be >= 0.0, got $kneeDb" }
        require(attackMs > 0.0 && releaseMs > 0.0) { "attackMs and releaseMs must be > 0" }
    }
}

/**
 * Downward soft-knee expander that gently attenuates residual room noise during speech pauses
 * while opening rapidly on vocal onset.
 */
class SoftExpander(
    sampleRate: Int,
    private val config: ExpanderConfig,
) {
    private val alphaAttack = exp(-1.0 / (config.attackMs * 0.001 * sampleRate))
    private val alphaRelease = exp(-1.0 / (config.releaseMs * 0.001 * sampleRate))
    private var smoothedGrDb = 0.0

    init {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
    }

    fun process(samples: FloatArray): FloatArray {
        val out = samples.copyOf()
        processInPlace(out)
        return out
    }

    fun processInPlace(samples: FloatArray) {
        if (!config.enabled) return

        for (i in samples.indices) {
            val x = samples[i].toDouble()
            val xDb = 20.0 * log10(max(abs(x), EPSILON))
            val targetGrDb = computeGainReductionDb(xDb)

            // Fast attack when voice opens the gate (gain reduction drops toward 0);
            // slower release when signal falls into pause (gain reduction increases).
            smoothedGrDb = if (targetGrDb < smoothedGrDb) {
                alphaAttack * smoothedGrDb + (1.0 - alphaAttack) * targetGrDb
            } else {
                alphaRelease * smoothedGrDb + (1.0 - alphaRelease) * targetGrDb
            }

            val linearGain = 10.0.pow(-smoothedGrDb / 20.0)
            samples[i] = (x * linearGain).toFloat()
        }
    }

    fun reset() {
        smoothedGrDb = 0.0
    }

    private fun computeGainReductionDb(inputDb: Double): Double {
        val slope = 1.0 - 1.0 / config.ratio
        if (slope <= 0.0 || config.maxRangeDb <= 0.0) return 0.0

        val halfKnee = config.kneeDb * 0.5
        val rawGrDb = if (config.kneeDb <= 0.0) {
            if (inputDb < config.thresholdDb) {
                (config.thresholdDb - inputDb) * slope
            } else {
                0.0
            }
        } else {
            val upper = config.thresholdDb + halfKnee
            val lower = config.thresholdDb - halfKnee
            when {
                inputDb >= upper -> 0.0
                inputDb <= lower -> (config.thresholdDb - inputDb) * slope
                else -> {
                    val delta = upper - inputDb
                    slope * (delta * delta) / (2.0 * config.kneeDb)
                }
            }
        }

        return min(rawGrDb, config.maxRangeDb).coerceAtLeast(0.0)
    }

    companion object {
        private const val EPSILON = 1e-9
    }
}
