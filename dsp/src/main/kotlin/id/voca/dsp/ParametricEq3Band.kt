package id.voca.dsp

enum class EqBandType {
    LOW_SHELF,
    PEAKING,
    HIGH_SHELF,
}

data class EqBandConfig(
    val type: EqBandType,
    val frequencyHz: Double,
    val gainDb: Double,
    val q: Double = 0.7071067811865476,
)

/**
 * 3-band parametric equalizer cascading Low, Mid, and High biquad stages in series.
 */
class ParametricEq3Band(
    sampleRate: Int,
    lowBand: EqBandConfig,
    midBand: EqBandConfig,
    highBand: EqBandConfig,
) {
    private val lowFilter = createBandFilter(sampleRate, lowBand)
    private val midFilter = createBandFilter(sampleRate, midBand)
    private val highFilter = createBandFilter(sampleRate, highBand)

    fun process(samples: FloatArray): FloatArray {
        val out = samples.copyOf()
        processInPlace(out)
        return out
    }

    fun processInPlace(samples: FloatArray) {
        lowFilter.processInPlace(samples)
        midFilter.processInPlace(samples)
        highFilter.processInPlace(samples)
    }

    fun reset() {
        lowFilter.reset()
        midFilter.reset()
        highFilter.reset()
    }

    companion object {
        private fun createBandFilter(sampleRate: Int, config: EqBandConfig): BiquadFilter {
            return when (config.type) {
                EqBandType.LOW_SHELF ->
                    BiquadFilter.lowShelf(sampleRate, config.frequencyHz, config.gainDb, config.q)
                EqBandType.PEAKING ->
                    BiquadFilter.peakingEq(sampleRate, config.frequencyHz, config.gainDb, config.q)
                EqBandType.HIGH_SHELF ->
                    BiquadFilter.highShelf(sampleRate, config.frequencyHz, config.gainDb, config.q)
            }
        }
    }
}
