package id.voca.dsp

/**
 * 4th-order Butterworth High-Pass Filter (24 dB/octave) implemented as two cascaded
 * 2nd-order biquad sections for sub-bass rumble, plosive, and handling-noise removal.
 */
class HighPassFilter(
    sampleRate: Int,
    val cutoffHz: Double = DEFAULT_CUTOFF_HZ,
) {
    private val stage1 = BiquadFilter.highPass(sampleRate, cutoffHz, BUTTERWORTH_4TH_Q1)
    private val stage2 = BiquadFilter.highPass(sampleRate, cutoffHz, BUTTERWORTH_4TH_Q2)

    fun process(samples: FloatArray): FloatArray {
        val out = samples.copyOf()
        processInPlace(out)
        return out
    }

    fun processInPlace(samples: FloatArray) {
        stage1.processInPlace(samples)
        stage2.processInPlace(samples)
    }

    fun reset() {
        stage1.reset()
        stage2.reset()
    }

    companion object {
        const val DEFAULT_CUTOFF_HZ = 85.0
        private const val BUTTERWORTH_4TH_Q1 = 0.541196100146197
        private const val BUTTERWORTH_4TH_Q2 = 1.3065629648763766
    }
}
