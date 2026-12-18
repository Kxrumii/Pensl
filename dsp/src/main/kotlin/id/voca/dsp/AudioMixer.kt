package id.voca.dsp

/**
 * Sample-accurate dry/wet parallel mixer used to preserve natural vocal harmonics
 * alongside AI speech enhancement.
 */
object AudioMixer {
    fun blend(
        dry: FloatArray,
        wet: FloatArray,
        wetMix: Float,
    ): FloatArray {
        val clampedWet = wetMix.coerceIn(0f, 1f)
        if (clampedWet <= 0f) return dry.copyOf()
        if (clampedWet >= 1f && wet.size == dry.size) return wet.copyOf()

        val dryGain = 1f - clampedWet
        val common = minOf(dry.size, wet.size)
        return FloatArray(dry.size) { i ->
            if (i < common) {
                dry[i] * dryGain + wet[i] * clampedWet
            } else {
                dry[i] * dryGain
            }
        }
    }
}
