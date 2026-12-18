package id.voca.dsp

data class NormalizationResult(
    val samples: FloatArray,
    val inputLufs: Double,
    val appliedGainDb: Double,
)

/**
 * ITU-R BS.1770-4 integrated loudness (LUFS) measurement and gain normalizer.
 */
object LoudnessNormalizer {
    private const val ABSOLUTE_GATE_LUFS = -70.0
    private const val SILENCE_MEAN_SQUARE = 1e-12

    fun measureIntegratedLufs(samples: FloatArray, sampleRate: Int): Double {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        if (samples.isEmpty()) return Double.NEGATIVE_INFINITY

        val weighted = applyKWeighting(samples, sampleRate)
        val blockSize = (0.4 * sampleRate).toInt().coerceAtLeast(1)
        val hopSize = (0.1 * sampleRate).toInt().coerceAtLeast(1)

        if (weighted.size < blockSize) {
            val meanSquare = meanSquareRange(weighted, 0, weighted.size)
            return if (meanSquare <= SILENCE_MEAN_SQUARE) {
                Double.NEGATIVE_INFINITY
            } else {
                -0.691 + 10.0 * kotlin.math.log10(meanSquare)
            }
        }

        val blockPowers = ArrayList<Double>((weighted.size - blockSize) / hopSize + 1)
        var start = 0
        while (start + blockSize <= weighted.size) {
            val ms = meanSquareRange(weighted, start, start + blockSize)
            if (ms > SILENCE_MEAN_SQUARE) {
                val blockLufs = -0.691 + 10.0 * kotlin.math.log10(ms)
                if (blockLufs > ABSOLUTE_GATE_LUFS) {
                    blockPowers.add(ms)
                }
            }
            start += hopSize
        }

        if (blockPowers.isEmpty()) return Double.NEGATIVE_INFINITY

        val ungatedMeanPower = blockPowers.average()
        val relativeThresholdLufs = -0.691 + 10.0 * kotlin.math.log10(ungatedMeanPower) - 10.0

        var gatedSum = 0.0
        var gatedCount = 0
        for (power in blockPowers) {
            val blockLufs = -0.691 + 10.0 * kotlin.math.log10(power)
            if (blockLufs > relativeThresholdLufs) {
                gatedSum += power
                gatedCount++
            }
        }

        if (gatedCount == 0) return Double.NEGATIVE_INFINITY
        return -0.691 + 10.0 * kotlin.math.log10(gatedSum / gatedCount)
    }

    fun normalize(
        samples: FloatArray,
        sampleRate: Int,
        targetLufs: Double = -16.0,
        maxGainDb: Double = 24.0,
    ): NormalizationResult {
        val inputLufs = measureIntegratedLufs(samples, sampleRate)
        if (!inputLufs.isFinite()) {
            return NormalizationResult(samples.copyOf(), inputLufs, 0.0)
        }

        val gainDb = (targetLufs - inputLufs).coerceIn(-maxGainDb, maxGainDb)
        val linearGain = Math.pow(10.0, gainDb / 20.0).toFloat()
        val out = FloatArray(samples.size) { idx -> samples[idx] * linearGain }
        return NormalizationResult(out, inputLufs, gainDb)
    }

    /** Dua tahap K-weighting BS.1770-4. Dipakai juga oleh pengukur streaming. */
    internal fun createKWeightingFilters(sampleRate: Int): Pair<BiquadFilter, BiquadFilter> {
        val stage1: BiquadFilter
        val stage2: BiquadFilter

        if (sampleRate == 48_000) {
            // Exact ITU-R BS.1770-4 48 kHz Stage 1 (pre-filter shelf) & Stage 2 (RLB high-pass)
            stage1 = BiquadFilter(
                b0 = 1.53512485958697,
                b1 = -2.69169618940638,
                b2 = 1.19839281085285,
                a1 = -1.69065929318241,
                a2 = 0.73248077421585,
            )
            stage2 = BiquadFilter(
                b0 = 1.0,
                b1 = -2.0,
                b2 = 1.0,
                a1 = -1.99004745483398,
                a2 = 0.99007225036621,
            )
        } else {
            // Bilinear fallback for other sample rates
            stage1 = BiquadFilter.highShelf(
                sampleRate = sampleRate,
                frequencyHz = 1681.974450955533,
                gainDb = 3.999843853973347,
                q = 0.7071752369554196,
            )
            stage2 = BiquadFilter.highPass(
                sampleRate = sampleRate,
                frequencyHz = 38.13547087602444,
                q = 0.5003270373238773,
            )
        }
        return stage1 to stage2
    }

    private fun applyKWeighting(samples: FloatArray, sampleRate: Int): DoubleArray {
        val (stage1, stage2) = createKWeightingFilters(sampleRate)
        val out = DoubleArray(samples.size)
        for (i in samples.indices) {
            val s1 = stage1.processSample(samples[i].toDouble())
            out[i] = stage2.processSample(s1)
        }
        return out
    }

    private fun meanSquareRange(data: DoubleArray, start: Int, end: Int): Double {
        var sum = 0.0
        for (i in start until end) {
            val v = data[i]
            sum += v * v
        }
        return sum / (end - start)
    }
}
