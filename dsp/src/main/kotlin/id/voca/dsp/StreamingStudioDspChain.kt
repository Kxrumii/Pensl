package id.voca.dsp

import kotlin.math.pow

data class StreamingDspResult(
    val sampleCount: Long,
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
 * Rantai DSP Studio yang sama dengan [StudioDspChain], tetapi dibaca dan ditulis per potongan
 * sehingga memori tetap kecil berapa pun durasinya. Hasilnya setara dengan [StudioDspChain.process].
 *
 * Beberapa tahap butuh statistik seluruh rekaman, jadi sinyal dibaca beberapa kali dari [SampleSource]:
 * 1. loudness masukan, loudness dan puncak setelah HPF (untuk pre-gain),
 * 2. noise floor setelah pre-gain (untuk ambang expander otomatis),
 * 3. loudness setelah kompresor (untuk normalisasi),
 * 4. lintasan akhir: normalisasi, limiter, dan penulisan ke [SampleSink].
 * Filter dan detektor membawa state antar potongan, jadi tidak ada klik di sambungan.
 */
object StreamingStudioDspChain {
    const val DEFAULT_BLOCK_SAMPLES = 48_000

    fun process(
        source: SampleSource,
        sink: SampleSink,
        config: StudioDspConfig,
        blockSamples: Int = DEFAULT_BLOCK_SAMPLES,
        progress: StreamingProgress? = null,
    ): StreamingDspResult {
        require(blockSamples > 0) { "blockSamples must be positive" }
        val startNanos = System.nanoTime()
        val sampleRate = source.sampleRate
        // Lintasan 2 hanya berjalan bila ambang expander dihitung otomatis.
        val runsFloorPass = config.expander.enabled && config.autoExpanderThreshold
        val passCount = if (runsFloorPass) 4 else 3
        var passIndex = 0

        // Lintasan 1: statistik masukan dan setelah HPF.
        val inputMeter = StreamingLoudnessMeter(sampleRate)
        val postHpfMeter = StreamingLoudnessMeter(sampleRate)
        val postHpfPeak = PeakTracker()
        var sampleCount = 0L
        run {
            val hpf = hpfOrNull(sampleRate, config)
            progress?.begin(passIndex++, passCount)
            source.forEachBlock(blockSamples) { block ->
                progress?.advance(block.size)
                sampleCount += block.size
                inputMeter.add(block)
                val work = block.copyOf()
                hpf?.processInPlace(work)
                postHpfMeter.add(work)
                postHpfPeak.add(work)
            }
        }
        val inputLufs = inputMeter.integratedLufs()

        var preGainDb = 0.0
        if (config.autoPreGainEnabled) {
            val postHpfLufs = postHpfMeter.integratedLufs()
            if (postHpfLufs.isFinite() && postHpfLufs < config.preGainTargetLufs) {
                val peakBefore = postHpfPeak.peakDb()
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
                if (preGainDb <= 0.05) preGainDb = 0.0
            }
        }
        val linearPreGain = if (preGainDb > 0.0) 10.0.pow(preGainDb / 20.0).toFloat() else 1.0f

        // Lintasan 2: ambang expander otomatis dari noise floor sinyal yang sudah di-level.
        var effectiveExpanderThresholdDb = config.expander.thresholdDb
        if (runsFloorPass) {
            val floorMeter = StreamingNoiseFloorMeter(sampleRate)
            val front = FrontStages(sampleRate, config, linearPreGain, expanderThresholdDb = null)
            progress?.begin(passIndex++, passCount)
            source.forEachBlock(blockSamples) { block ->
                progress?.advance(block.size)
                floorMeter.add(front.run(block))
            }
            effectiveExpanderThresholdDb =
                NoiseFloorAnalyzer.computePostAiExpanderThresholdDb(floorMeter.noiseFloorDb())
        }

        // Lintasan 3: loudness setelah kompresor, lalu gain normalisasi.
        val preNormMeter = StreamingLoudnessMeter(sampleRate)
        run {
            val stages = FrontStages(sampleRate, config, linearPreGain, effectiveExpanderThresholdDb)
            progress?.begin(passIndex++, passCount)
            source.forEachBlock(blockSamples) { block ->
                progress?.advance(block.size)
                preNormMeter.add(stages.run(block))
            }
        }
        val preNormLufs = preNormMeter.integratedLufs()
        val appliedGainDb = if (preNormLufs.isFinite()) {
            (config.targetLufs - preNormLufs).coerceIn(-MAX_NORMALIZE_GAIN_DB, MAX_NORMALIZE_GAIN_DB)
        } else {
            0.0
        }
        val linearGain = if (preNormLufs.isFinite()) Math.pow(10.0, appliedGainDb / 20.0).toFloat() else 1.0f

        // Lintasan 4: normalisasi, limiter, dan tulis hasil.
        val peakBeforeLimit = PeakTracker()
        val peakAfterLimit = PeakTracker()
        val outputMeter = StreamingLoudnessMeter(sampleRate)
        run {
            val stages = FrontStages(sampleRate, config, linearPreGain, effectiveExpanderThresholdDb)
            val limiter = PeakLimiter(sampleRate = sampleRate, ceilingDb = config.limiterCeilingDb).newStream()
            val reader = source.open()
            val buffer = FloatArray(blockSamples)
            progress?.begin(passIndex++, passCount)
            reader.use {
                var pending: FloatArray? = null
                while (true) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    if (n == 0) continue
                    progress?.advance(n)
                    val block = stages.run(if (n == buffer.size) buffer.copyOf() else buffer.copyOf(n))
                    if (preNormLufs.isFinite()) {
                        for (i in block.indices) block[i] = block[i] * linearGain
                    }
                    peakBeforeLimit.add(block)
                    pending?.let { emit(limiter.process(it, last = false), peakAfterLimit, outputMeter, sink) }
                    pending = block
                }
                val tail = limiter.process(pending ?: FloatArray(0), last = true)
                emit(tail, peakAfterLimit, outputMeter, sink)
            }
        }

        return StreamingDspResult(
            sampleCount = sampleCount,
            inputLufs = inputLufs,
            outputLufs = outputMeter.integratedLufs(),
            peakBeforeLimitDb = peakBeforeLimit.peakDb(),
            peakAfterLimitDb = peakAfterLimit.peakDb(),
            preGainDb = preGainDb,
            effectiveExpanderThresholdDb = effectiveExpanderThresholdDb,
            appliedGainDb = appliedGainDb,
            elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L,
        )
    }

    private fun emit(
        out: FloatArray,
        peakAfter: PeakTracker,
        meter: StreamingLoudnessMeter,
        sink: SampleSink,
    ) {
        if (out.isEmpty()) return
        peakAfter.add(out)
        meter.add(out)
        sink.write(out)
    }

    private fun hpfOrNull(sampleRate: Int, config: StudioDspConfig): HighPassFilter? =
        if (config.hpfEnabled) HighPassFilter(sampleRate = sampleRate, cutoffHz = config.hpfCutoffHz) else null

    /** Tahap 1 sampai 5 rantai (HPF, pre-gain, expander, EQ, de-esser, kompresor) dengan state per lintasan. */
    private class FrontStages(
        sampleRate: Int,
        private val config: StudioDspConfig,
        private val linearPreGain: Float,
        expanderThresholdDb: Double?,
    ) {
        private val hpf = hpfOrNull(sampleRate, config)
        private val expander = if (expanderThresholdDb != null && config.expander.enabled) {
            SoftExpander(sampleRate, config.expander.copy(thresholdDb = expanderThresholdDb))
        } else {
            null
        }
        private val eq = if (expanderThresholdDb != null && config.eqEnabled) {
            ParametricEq3Band(sampleRate, config.lowBand, config.midBand, config.highBand)
        } else {
            null
        }
        private val deEsser = if (expanderThresholdDb != null && config.deEsser.enabled) {
            DeEsser(sampleRate, config.deEsser)
        } else {
            null
        }
        private val compressor = if (expanderThresholdDb != null && config.compressorEnabled) {
            DynamicRangeCompressor(sampleRate, config.compressor)
        } else {
            null
        }

        fun run(block: FloatArray): FloatArray {
            hpf?.processInPlace(block)
            if (linearPreGain != 1.0f) {
                for (i in block.indices) block[i] *= linearPreGain
            }
            expander?.processInPlace(block)
            eq?.processInPlace(block)
            deEsser?.processInPlace(block)
            compressor?.processInPlace(block)
            return block
        }
    }

    private const val MAX_NORMALIZE_GAIN_DB = 24.0
}
