package id.voca.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class DspProcessResult(
    val samples: FloatArray,
    val inputLufs: Double,
    val outputLufs: Double,
    val peakBeforeLimitDb: Double,
    val peakAfterLimitDb: Double,
    val preGainDb: Double,
    val effectiveExpanderThresholdDb: Double,
    val appliedGainDb: Double,
    val elapsedMs: Long,
)

/**
 * Pure-Kotlin post-recording Studio DSP Chain:
 * High-Pass Filter -> Soft Expander -> 3-Band Parametric EQ -> De-Esser ->
 * Dynamic Range Compressor -> Loudness Normalization (-16 LUFS) -> Peak Limiter (-1.0 dBFS).
 */
object StudioDspChain {
    fun process(
        inputSamples: FloatArray,
        sampleRate: Int,
        preset: StudioPreset,
    ): DspProcessResult = process(inputSamples, sampleRate, preset.toDspConfig())

    fun process(
        inputSamples: FloatArray,
        sampleRate: Int,
        config: StudioDspConfig,
    ): DspProcessResult {
        val startNanos = System.nanoTime()
        val inputLufs = LoudnessNormalizer.measureIntegratedLufs(inputSamples, sampleRate)

        val work = inputSamples.copyOf()

        // 1. High-Pass Filter (~80-100 Hz)
        if (config.hpfEnabled) {
            HighPassFilter(sampleRate = sampleRate, cutoffHz = config.hpfCutoffHz).processInPlace(work)
        }

        // 1.5 Auto Pre-Gain Staging (brings quiet UNPROCESSED mic signals up so De-Esser & Compressor engage)
        var preGainDb = 0.0
        if (config.autoPreGainEnabled) {
            val postHpfLufs = LoudnessNormalizer.measureIntegratedLufs(work, sampleRate)
            if (postHpfLufs.isFinite() && postHpfLufs < config.preGainTargetLufs) {
                val peakBefore = measurePeakDb(work)
                val peakHeadroomGain = if (peakBefore.isFinite()) {
                    (6.0 - peakBefore).coerceAtLeast(0.0)
                } else {
                    config.maxPreGainDb
                }
                preGainDb = minOf(
                    config.preGainTargetLufs - postHpfLufs,
                    config.maxPreGainDb,
                    peakHeadroomGain,
                ).coerceAtLeast(0.0)
                if (preGainDb > 0.05) {
                    val linearPreGain = 10.0.pow(preGainDb / 20.0).toFloat()
                    for (i in work.indices) {
                        work[i] *= linearPreGain
                    }
                } else {
                    preGainDb = 0.0
                }
            }
        }

        // 2. Soft Expander (gentle pause noise attenuation)
        var effectiveExpanderThresholdDb = config.expander.thresholdDb
        if (config.expander.enabled) {
            if (config.autoExpanderThreshold) {
                val leveledNoiseFloorDb = NoiseFloorAnalyzer.measureNoiseFloorDb(work, sampleRate)
                effectiveExpanderThresholdDb = NoiseFloorAnalyzer.computePostAiExpanderThresholdDb(leveledNoiseFloorDb)
            }
            SoftExpander(
                sampleRate = sampleRate,
                config = config.expander.copy(thresholdDb = effectiveExpanderThresholdDb),
            ).processInPlace(work)
        }

        // 3. Parametric EQ 3-Band
        if (config.eqEnabled) {
            ParametricEq3Band(
                sampleRate = sampleRate,
                lowBand = config.lowBand,
                midBand = config.midBand,
                highBand = config.highBand,
            ).processInPlace(work)
        }

        // 4. Split-band De-Esser
        if (config.deEsser.enabled) {
            DeEsser(sampleRate = sampleRate, config = config.deEsser).processInPlace(work)
        }

        // 5. Dynamic Range Compressor
        if (config.compressorEnabled) {
            DynamicRangeCompressor(
                sampleRate = sampleRate,
                config = config.compressor,
            ).processInPlace(work)
        }

        // 6. Loudness Normalization (default -16 LUFS)
        val normResult = LoudnessNormalizer.normalize(
            samples = work,
            sampleRate = sampleRate,
            targetLufs = config.targetLufs,
        )
        val normalized = normResult.samples
        val peakBeforeLimitDb = measurePeakDb(normalized)

        // 7. Peak Limiter (-1.0 dBFS ceiling)
        PeakLimiter(
            sampleRate = sampleRate,
            ceilingDb = config.limiterCeilingDb,
        ).processInPlace(normalized)

        val peakAfterLimitDb = measurePeakDb(normalized)
        val outputLufs = LoudnessNormalizer.measureIntegratedLufs(normalized, sampleRate)
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L

        return DspProcessResult(
            samples = normalized,
            inputLufs = inputLufs,
            outputLufs = outputLufs,
            peakBeforeLimitDb = peakBeforeLimitDb,
            peakAfterLimitDb = peakAfterLimitDb,
            preGainDb = preGainDb,
            effectiveExpanderThresholdDb = effectiveExpanderThresholdDb,
            appliedGainDb = normResult.appliedGainDb,
            elapsedMs = elapsedMs,
        )
    }

    fun measurePeakDb(samples: FloatArray): Double {
        var maxAbs = 0.0
        for (s in samples) {
            val a = abs(s.toDouble())
            if (a > maxAbs) maxAbs = a
        }
        return if (maxAbs <= 1e-12) Double.NEGATIVE_INFINITY else 20.0 * log10(max(maxAbs, 1e-12))
    }
}
