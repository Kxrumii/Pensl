package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import android.util.Log
import id.voca.dsp.DspProcessResult
import id.voca.dsp.LoudnessNormalizer
import id.voca.dsp.NoiseFloorAnalyzer
import id.voca.dsp.PeakTracker
import id.voca.dsp.RawFloatFileSink
import id.voca.dsp.RawFloatFileSource
import id.voca.dsp.SampleSource
import id.voca.dsp.StreamingDspResult
import id.voca.dsp.StreamingNoiseFloorMeter
import id.voca.dsp.StreamingPassThrough
import id.voca.dsp.StreamingProgress
import id.voca.dsp.StreamingStudioDspChain
import id.voca.dsp.Wav16StreamSink
import id.voca.dsp.WavStreamSource
import id.voca.dsp.forEachBlock
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import id.voca.dsp.StudioDspChain
import id.voca.dsp.StudioDspConfig
import id.voca.dsp.StudioPreset
import id.voca.dsp.WavCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class ProcessingReport(
    val rawFile: File,
    val studioFile: File,
    val preset: StudioPreset,
    val aiDenoiserRequested: Boolean,
    val aiDenoiserUsed: Boolean,
    val aiCacheHit: Boolean,
    val aiStatusMessage: UiText,
    val aiDiagnosticNote: String? = null,
    val aiDiffRatioDb: Double? = null,
    val rawNoiseFloorDb: Double,
    val postAiNoiseFloorDb: Double,
    val preGainDb: Double = 0.0,
    val effectiveExpanderThresholdDb: Double,
    val denoiseMs: Long,
    val dspMs: Long,
    val totalMs: Long,
    val inputLufs: Double,
    val outputLufs: Double,
    val peakAfterLimitDb: Double,
    val durationMs: Long,
    /** False pada mode "Noise Reduction saja": hanya pemotongan puncak, tanpa rantai DSP. */
    val dspApplied: Boolean = true,
)

data class BenchmarkModelEntry(
    val key: String,
    val displayName: String,
    val family: String,
    val fileName: String,
    val aiUsed: Boolean,
    val statusMessage: String,
    val diagnosticNote: String?,
    val denoiseMs: Long,
    val dspMs: Long,
    val totalMs: Long,
    val rtf: Double,
    val rawNoiseFloorDb: Double,
    val postAiNoiseFloorDb: Double,
    val aiDiffRatioDb: Double?,
    val inputLufs: Double,
    val outputLufs: Double,
    val peakAfterLimitDb: Double,
    val aiWavFileName: String?,
    val studioWavFileName: String,
)

data class BenchmarkSummary(
    val outputDir: File,
    val summaryJsonFile: File,
    val durationMs: Long,
    val rawNoiseFloorDb: Double,
    val entries: List<BenchmarkModelEntry>,
)

/**
 * Coordinates offline post-recording processing with intermediate AI denoiser caching and
 * automatic post-AI expander thresholding across Sherpa-ONNX and MossFormer2.
 */
class StudioProcessingPipeline(
    private val sherpaDenoiser: SherpaSpeechDenoiser,
    private val mossFormerDenoiser: MossFormerSpeechDenoiser,
    private val maxMemoryProvider: () -> Long = { Runtime.getRuntime().maxMemory() },
) {
    private data class DenoiseCacheKey(
        val rawPath: String,
        val rawLastModified: Long,
        val rawLength: Long,
        val model: DenoiserModel,
        val attenuationLimitDb: Float,
        val wetMix: Float,
    )

    private data class CachedDenoise(
        val key: DenoiseCacheKey,
        val memorySamples: FloatArray?,
        val diskFile: File?,
        val diagnosticNote: String?,
    )

    private data class CachedStreamingDenoise(
        val key: DenoiseCacheKey,
        val file: File,
        val diagnosticNote: String?,
    )

    @Volatile
    private var cachedDenoise: CachedDenoise? = null

    @Volatile
    private var cachedStreamingDenoise: CachedStreamingDenoise? = null

    fun clearCache() {
        cachedDenoise?.diskFile?.delete()
        cachedDenoise = null
        cachedStreamingDenoise?.file?.delete()
        cachedStreamingDenoise = null
    }

    suspend fun processRecording(
        rawWavFile: File,
        preset: StudioPreset,
        dspConfig: StudioDspConfig,
        denoiseOptions: DenoiseOptions?,
        autoPostAiExpander: Boolean = true,
        applyDsp: Boolean = true,
        onProgress: (ProcessingProgress) -> Unit = {},
    ): ProcessingReport = withContext(Dispatchers.Default) {
        // Tanpa DSP dan tanpa denoiser tidak ada yang dikerjakan; UI mencegahnya, di sini dijaga juga.
        require(applyDsp || denoiseOptions != null) { "Mode tanpa DSP butuh model Noise Reduction" }
        val totalStartNanos = System.nanoTime()
        // Jalur streaming (memori tetap kecil): DSP-only dan denoiser Sherpa (GTCRN, DPDFNet).
        // MossFormer2 masih memuat seluruh rekaman, jadi tetap dibatasi guard memori.
        if (denoiseOptions == null || denoiseOptions.model.backend != DenoiserBackend.MOSSFORMER2) {
            return@withContext processRecordingStreaming(
                rawWavFile = rawWavFile,
                preset = preset,
                dspConfig = dspConfig,
                denoiseOptions = denoiseOptions,
                autoPostAiExpander = autoPostAiExpander,
                applyDsp = applyDsp,
                totalStartNanos = totalStartNanos,
                job = coroutineContext[Job],
                onProgress = onProgress,
            )
        }
        ensureFitsInMemory(rawWavFile)
        onProgress(ProcessingProgress(ProcessingStage.ANALYZING, 0.02f))
        val wavData = WavCodec.readMono16Bit(rawWavFile)
        val rawSamples = wavData.samples
        val sampleRate = wavData.sampleRate
        val rawNoiseFloorDb = NoiseFloorAnalyzer.measureNoiseFloorDb(rawSamples, sampleRate)
        var workingSamples = rawSamples

        var aiUsed = false
        var aiCacheHit = false
        var denoiseMs = 0L
        var aiDiagnosticNote: String? = null
        val aiStatusMessage: UiText

        if (denoiseOptions != null) {
            val supportsAttenLimit = denoiseOptions.model.backend == DenoiserBackend.SHERPA_DPDFNET
            val effectiveLimit = if (supportsAttenLimit) denoiseOptions.attenuationLimitDb else 0f

            val cacheKey = DenoiseCacheKey(
                rawPath = rawWavFile.absolutePath,
                rawLastModified = rawWavFile.lastModified(),
                rawLength = rawWavFile.length(),
                model = denoiseOptions.model,
                attenuationLimitDb = effectiveLimit,
                wetMix = denoiseOptions.wetMix,
            )

            val cached = loadFromCache(cacheKey)
            if (cached != null) {
                workingSamples = cached.first
                aiDiagnosticNote = cached.second
                aiUsed = true
                aiCacheHit = true
                aiStatusMessage = UiText.of(R.string.denoise_cache_hit_fmt, denoiseOptions.model.displayName)
            } else {
                coroutineContext.ensureActive()
                onProgress(ProcessingProgress(ProcessingStage.NOISE_REDUCTION, null))
                val result = when (denoiseOptions.model.backend) {
                    DenoiserBackend.SHERPA_GTCRN,
                    DenoiserBackend.SHERPA_DPDFNET,
                    -> sherpaDenoiser.denoise(workingSamples, sampleRate, denoiseOptions)
                    DenoiserBackend.MOSSFORMER2 ->
                        mossFormerDenoiser.denoise(workingSamples, sampleRate, denoiseOptions)
                }

                when (result) {
                    is DenoiseResult.Success -> {
                        workingSamples = result.samples
                        denoiseMs = result.elapsedMs
                        aiDiagnosticNote = result.diagnosticNote
                        aiUsed = true
                        saveToCache(cacheKey, rawWavFile, result.samples, sampleRate, result.diagnosticNote)
                        val mixPct = (denoiseOptions.wetMix * 100f).toInt()
                        aiStatusMessage = if (!supportsAttenLimit) {
                            UiText.of(R.string.denoise_active_mix_fmt, result.model.displayName, mixPct, result.elapsedMs)
                        } else {
                            val limit = if (denoiseOptions.attenuationLimitDb <= 0f) {
                                UiText.of(R.string.denoise_limit_max)
                            } else {
                                UiText.of(R.string.denoise_limit_db_fmt, denoiseOptions.attenuationLimitDb.toInt())
                            }
                            UiText.of(R.string.denoise_active_limit_fmt, result.model.displayName, limit, mixPct, result.elapsedMs)
                        }
                    }
                    is DenoiseResult.FallbackDspOnly -> {
                        denoiseMs = result.elapsedMs
                        aiStatusMessage = result.reason
                    }
                }
            }
        } else {
            aiStatusMessage = UiText.of(R.string.denoise_disabled)
        }

        val postAiNoiseFloorDb = if (aiUsed) {
            NoiseFloorAnalyzer.measureNoiseFloorDb(workingSamples, sampleRate)
        } else {
            rawNoiseFloorDb
        }
        val aiDiffRatioDb = if (aiUsed) {
            computeDiffRatioDb(rawSamples, workingSamples)
        } else {
            null
        }
        Log.i(
            TAG,
            "Pipeline summary: aiUsed=$aiUsed status=\"${aiStatusMessage.toString()}\" " +
                "noiseFloor=${String.format(Locale.US, "%.1f->%.1f", rawNoiseFloorDb, postAiNoiseFloorDb)}dBFS " +
                "aiDelta=${aiDiffRatioDb?.let { String.format(Locale.US, "%.1f dB", it) } ?: "N/A"} " +
                "diag=${aiDiagnosticNote ?: "none"}",
        )

        val effectiveConfig = dspConfig.copy(autoExpanderThreshold = autoPostAiExpander)

        coroutineContext.ensureActive()
        onProgress(ProcessingProgress(ProcessingStage.DSP, null))
        val dspResult = if (applyDsp) {
            StudioDspChain.process(
                inputSamples = workingSamples,
                sampleRate = sampleRate,
                config = effectiveConfig,
            )
        } else {
            noDspResult(workingSamples, sampleRate)
        }

        val studioFile = File(
            rawWavFile.parentFile,
            rawWavFile.nameWithoutExtension.removeSuffix("_raw") + "_studio.wav",
        )
        WavCodec.writeMono16Bit(studioFile, dspResult.samples, sampleRate)

        val totalMs = (System.nanoTime() - totalStartNanos) / 1_000_000L
        val durationMs = (dspResult.samples.size * 1000L) / sampleRate

        ProcessingReport(
            rawFile = rawWavFile,
            studioFile = studioFile,
            preset = preset,
            aiDenoiserRequested = denoiseOptions != null,
            aiDenoiserUsed = aiUsed,
            aiCacheHit = aiCacheHit,
            aiStatusMessage = aiStatusMessage,
            aiDiagnosticNote = aiDiagnosticNote,
            aiDiffRatioDb = aiDiffRatioDb,
            rawNoiseFloorDb = rawNoiseFloorDb,
            postAiNoiseFloorDb = postAiNoiseFloorDb,
            preGainDb = dspResult.preGainDb,
            effectiveExpanderThresholdDb = dspResult.effectiveExpanderThresholdDb,
            denoiseMs = denoiseMs,
            dspMs = dspResult.elapsedMs,
            totalMs = totalMs,
            inputLufs = dspResult.inputLufs,
            outputLufs = dspResult.outputLufs,
            peakAfterLimitDb = dspResult.peakAfterLimitDb,
            durationMs = durationMs,
            dspApplied = applyDsp,
        )
    }

    /**
     * Pemrosesan per potongan: audio dibaca dari berkas dan ditulis ke berkas, jadi puncak heap tidak
     * bergantung pada durasi rekaman. Hasilnya setara dengan jalur lama (lihat tes kesetaraan di `:dsp`).
     * Denoiser Sherpa jalan per jendela dengan overlap-add, dan hasil antaranya disimpan sebagai berkas
     * float32 (cache) supaya penyetelan DSP berikutnya tidak mengulang denoiser.
     */
    private fun processRecordingStreaming(
        rawWavFile: File,
        preset: StudioPreset,
        dspConfig: StudioDspConfig,
        denoiseOptions: DenoiseOptions?,
        autoPostAiExpander: Boolean,
        applyDsp: Boolean,
        totalStartNanos: Long,
        job: Job?,
        onProgress: (ProcessingProgress) -> Unit,
    ): ProcessingReport {
        val rawSource = WavStreamSource(rawWavFile)
        val sampleRate = rawSource.sampleRate
        val totalSamples = rawSource.sampleCount
        val plan = ProgressPlan(withNoiseReduction = denoiseOptions != null, sink = onProgress)
        plan.report(0, 0f)
        val rawNoiseFloorDb = noiseFloorOf(rawSource, totalSamples, job) { plan.report(0, it) }
        var workingSource: SampleSource = rawSource

        var aiUsed = false
        var aiCacheHit = false
        var denoiseMs = 0L
        var aiDiagnosticNote: String? = null
        val aiStatusMessage: UiText

        if (denoiseOptions != null) {
            val supportsAttenLimit = denoiseOptions.model.backend == DenoiserBackend.SHERPA_DPDFNET
            val effectiveLimit = if (supportsAttenLimit) denoiseOptions.attenuationLimitDb else 0f
            val cacheKey = DenoiseCacheKey(
                rawPath = rawWavFile.absolutePath,
                rawLastModified = rawWavFile.lastModified(),
                rawLength = rawWavFile.length(),
                model = denoiseOptions.model,
                attenuationLimitDb = effectiveLimit,
                wetMix = denoiseOptions.wetMix,
            )

            val cached = cachedStreamingDenoise?.takeIf { it.key == cacheKey && it.file.exists() }
            if (cached != null) {
                workingSource = RawFloatFileSource(cached.file, sampleRate)
                aiDiagnosticNote = cached.diagnosticNote
                aiUsed = true
                aiCacheHit = true
                aiStatusMessage = UiText.of(R.string.denoise_cache_hit_fmt, denoiseOptions.model.displayName)
                plan.skip(1)
            } else {
                cachedStreamingDenoise?.file?.delete()
                cachedStreamingDenoise = null
                val denoisedFile = File(
                    rawWavFile.parentFile,
                    rawWavFile.nameWithoutExtension.removeSuffix("_raw") + "_denoised.f32",
                )
                val tmpFile = File(denoisedFile.parentFile, denoisedFile.name + ".tmp")
                val result = try {
                    RawFloatFileSink(tmpFile).use { sink ->
                        sherpaDenoiser.denoiseStreaming(
                            source = rawSource,
                            sink = sink,
                            options = denoiseOptions,
                            totalSamples = totalSamples,
                            onProgress = { plan.report(1, it) },
                        ) { job?.ensureActive() }
                    }
                } catch (e: Throwable) {
                    tmpFile.delete()
                    throw e
                }

                when (result) {
                    is StreamingDenoiseResult.Success -> {
                        denoisedFile.delete()
                        if (!tmpFile.renameTo(denoisedFile)) {
                            tmpFile.copyTo(denoisedFile, overwrite = true)
                            tmpFile.delete()
                        }
                        workingSource = RawFloatFileSource(denoisedFile, sampleRate)
                        denoiseMs = result.elapsedMs
                        aiDiagnosticNote = result.diagnosticNote
                        aiUsed = true
                        cachedStreamingDenoise = CachedStreamingDenoise(cacheKey, denoisedFile, result.diagnosticNote)
                        val mixPct = (denoiseOptions.wetMix * 100f).toInt()
                        aiStatusMessage = if (!supportsAttenLimit) {
                            UiText.of(R.string.denoise_active_mix_fmt, result.model.displayName, mixPct, result.elapsedMs)
                        } else {
                            val limit = if (denoiseOptions.attenuationLimitDb <= 0f) {
                                UiText.of(R.string.denoise_limit_max)
                            } else {
                                UiText.of(R.string.denoise_limit_db_fmt, denoiseOptions.attenuationLimitDb.toInt())
                            }
                            UiText.of(R.string.denoise_active_limit_fmt, result.model.displayName, limit, mixPct, result.elapsedMs)
                        }
                    }
                    is StreamingDenoiseResult.Failure -> {
                        tmpFile.delete()
                        denoiseMs = result.elapsedMs
                        aiStatusMessage = result.reason
                    }
                }
                plan.skip(1)
            }
        } else {
            aiStatusMessage = UiText.of(R.string.denoise_disabled)
        }

        val postAiNoiseFloorDb = if (aiUsed) {
            noiseFloorOf(workingSource, totalSamples, job) { plan.report(2, it * 0.5f) }
        } else {
            rawNoiseFloorDb
        }
        val aiDiffRatioDb = if (aiUsed) {
            diffRatioDb(rawSource, workingSource, totalSamples, job) { plan.report(2, 0.5f + it * 0.5f) }
        } else {
            null
        }
        plan.skip(2)
        Log.i(
            TAG,
            "Pipeline (streaming) summary: aiUsed=$aiUsed status=\"${aiStatusMessage}\" " +
                "noiseFloor=${String.format(Locale.US, "%.1f->%.1f", rawNoiseFloorDb, postAiNoiseFloorDb)}dBFS " +
                "aiDelta=${aiDiffRatioDb?.let { String.format(Locale.US, "%.1f dB", it) } ?: "N/A"} " +
                "diag=${aiDiagnosticNote ?: "none"}",
        )

        val effectiveConfig = dspConfig.copy(autoExpanderThreshold = autoPostAiExpander)
        val studioFile = File(
            rawWavFile.parentFile,
            rawWavFile.nameWithoutExtension.removeSuffix("_raw") + "_studio.wav",
        )
        // Ditulis ke berkas sementara dulu supaya hasil studio sebelumnya tetap utuh bila proses dibatalkan.
        val studioTmp = File(studioFile.parentFile, studioFile.name + ".tmp")
        val dspProgress = StreamingProgress(
            totalSamples = totalSamples,
            onProgress = { pass, count, fraction -> plan.report(3, (pass + fraction) / count) },
            checkCancelled = { job?.ensureActive() },
        )
        val dspResult = try {
            Wav16StreamSink(studioTmp, sampleRate).use { sink ->
                if (applyDsp) {
                    StreamingStudioDspChain.process(
                        source = workingSource,
                        sink = sink,
                        config = effectiveConfig,
                        progress = dspProgress,
                    )
                } else {
                    val copied = StreamingPassThrough.copy(source = workingSource, sink = sink, progress = dspProgress)
                    Log.i(TAG, "DSP dilewati (Noise Reduction saja): dipotong=${copied.clippedSamples} sampel, puncak=${copied.peakDb} dB")
                    StreamingDspResult(
                        sampleCount = copied.sampleCount,
                        inputLufs = copied.outputLufs,
                        outputLufs = copied.outputLufs,
                        peakBeforeLimitDb = copied.peakDb,
                        peakAfterLimitDb = copied.peakDb,
                        preGainDb = 0.0,
                        effectiveExpanderThresholdDb = Double.NaN,
                        appliedGainDb = 0.0,
                        elapsedMs = copied.elapsedMs,
                    )
                }
            }
        } catch (e: Throwable) {
            studioTmp.delete()
            throw e
        }
        studioFile.delete()
        if (!studioTmp.renameTo(studioFile)) {
            studioTmp.copyTo(studioFile, overwrite = true)
            studioTmp.delete()
        }
        plan.report(3, 1f)

        val totalMs = (System.nanoTime() - totalStartNanos) / 1_000_000L
        val durationMs = (dspResult.sampleCount * 1000L) / sampleRate

        return ProcessingReport(
            rawFile = rawWavFile,
            studioFile = studioFile,
            preset = preset,
            aiDenoiserRequested = denoiseOptions != null,
            aiDenoiserUsed = aiUsed,
            aiCacheHit = aiCacheHit,
            aiStatusMessage = aiStatusMessage,
            aiDiagnosticNote = aiDiagnosticNote,
            aiDiffRatioDb = aiDiffRatioDb,
            rawNoiseFloorDb = rawNoiseFloorDb,
            postAiNoiseFloorDb = postAiNoiseFloorDb,
            preGainDb = dspResult.preGainDb,
            effectiveExpanderThresholdDb = dspResult.effectiveExpanderThresholdDb,
            denoiseMs = denoiseMs,
            dspMs = dspResult.elapsedMs,
            totalMs = totalMs,
            inputLufs = dspResult.inputLufs,
            outputLufs = dspResult.outputLufs,
            peakAfterLimitDb = dspResult.peakAfterLimitDb,
            durationMs = durationMs,
            dspApplied = applyDsp,
        )
    }

    /** Hasil tanpa DSP untuk jalur lama (MossFormer2): hanya pemotongan puncak ke ±1.0, plus pengukuran. */
    private fun noDspResult(samples: FloatArray, sampleRate: Int): DspProcessResult {
        val startNanos = System.nanoTime()
        val out = FloatArray(samples.size) { samples[it].coerceIn(-1.0f, 1.0f) }
        val peak = PeakTracker().also { it.add(out) }.peakDb()
        val lufs = LoudnessNormalizer.measureIntegratedLufs(out, sampleRate)
        return DspProcessResult(
            samples = out,
            inputLufs = lufs,
            outputLufs = lufs,
            peakBeforeLimitDb = peak,
            peakAfterLimitDb = peak,
            preGainDb = 0.0,
            effectiveExpanderThresholdDb = Double.NaN,
            appliedGainDb = 0.0,
            elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L,
        )
    }

    private fun noiseFloorOf(
        source: SampleSource,
        totalSamples: Long = 0L,
        job: Job? = null,
        onFraction: (Float) -> Unit = {},
    ): Double {
        val meter = StreamingNoiseFloorMeter(source.sampleRate)
        var done = 0L
        source.forEachBlock(STREAM_BLOCK_SAMPLES) {
            job?.ensureActive()
            meter.add(it)
            done += it.size
            if (totalSamples > 0L) onFraction((done.toDouble() / totalSamples).toFloat())
        }
        return meter.noiseFloorDb()
    }

    /** Sama dengan [computeDiffRatioDb] tetapi membaca dua sumber per potongan. */
    private fun diffRatioDb(
        raw: SampleSource,
        processed: SampleSource,
        totalSamples: Long = 0L,
        job: Job? = null,
        onFraction: (Float) -> Unit = {},
    ): Double {
        var count = 0L
        var rawSq = 0.0
        var diffSq = 0.0
        val a = FloatArray(STREAM_BLOCK_SAMPLES)
        val b = FloatArray(STREAM_BLOCK_SAMPLES)
        raw.open().use { ra ->
            processed.open().use { rb ->
                while (true) {
                    val na = ra.read(a)
                    val nb = rb.read(b)
                    if (na < 0 || nb < 0) break
                    val n = minOf(na, nb)
                    for (i in 0 until n) {
                        val r = a[i].toDouble()
                        val d = b[i].toDouble() - r
                        rawSq += r * r
                        diffSq += d * d
                    }
                    count += n
                    job?.ensureActive()
                    if (totalSamples > 0L) onFraction((count.toDouble() / totalSamples).toFloat())
                }
            }
        }
        if (count == 0L) return -96.0
        val rawRms = sqrt(rawSq / count)
        val diffRms = sqrt(diffSq / count)
        val ratio = diffRms / max(rawRms, 1e-12)
        if (ratio <= 1e-12) return -96.0
        return (20.0 * log10(ratio)).coerceIn(-96.0, 24.0)
    }

    suspend fun runBatchBenchmark(
        rawWavFile: File,
        outputRootDir: File,
        models: List<DenoiserModel>,
        preset: StudioPreset,
        dspConfig: StudioDspConfig,
        attenuationLimitDb: Float,
        autoPostAiExpander: Boolean = true,
        deviceSummary: String,
        onProgress: (stepIndex: Int, totalSteps: Int, label: String) -> Unit,
    ): BenchmarkSummary = withContext(Dispatchers.Default) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val benchDir = File(outputRootDir, "bench_$stamp").apply { mkdirs() }
        rawWavFile.copyTo(File(benchDir, "raw.wav"), overwrite = true)

        val wavData = WavCodec.readMono16Bit(rawWavFile)
        val rawSamples = wavData.samples
        val sampleRate = wavData.sampleRate
        val durationMs = (rawSamples.size * 1000L) / sampleRate
        val rawNoiseFloorDb = NoiseFloorAnalyzer.measureNoiseFloorDb(rawSamples, sampleRate)

        val totalSteps = models.size + 1
        val entries = ArrayList<BenchmarkModelEntry>(totalSteps)

        val batchDspConfig = dspConfig.copy(autoExpanderThreshold = autoPostAiExpander)

        // Step 1: DSP-only baseline
        onProgress(1, totalSteps, "DSP-only")
        val dspOnlyRes = StudioDspChain.process(rawSamples, sampleRate, batchDspConfig)
        val dspOnlyFile = "dsp_only_studio.wav"
        WavCodec.writeMono16Bit(File(benchDir, dspOnlyFile), dspOnlyRes.samples, sampleRate)
        entries += BenchmarkModelEntry(
            key = "dsp_only",
            displayName = "DSP-only (Tanpa AI)",
            family = "DSP",
            fileName = "",
            aiUsed = false,
            statusMessage = "AI Denoiser dimatikan (baseline DSP-only)",
            diagnosticNote = null,
            denoiseMs = 0L,
            dspMs = dspOnlyRes.elapsedMs,
            totalMs = dspOnlyRes.elapsedMs,
            rtf = 0.0,
            rawNoiseFloorDb = rawNoiseFloorDb,
            postAiNoiseFloorDb = rawNoiseFloorDb,
            aiDiffRatioDb = null,
            inputLufs = dspOnlyRes.inputLufs,
            outputLufs = dspOnlyRes.outputLufs,
            peakAfterLimitDb = dspOnlyRes.peakAfterLimitDb,
            aiWavFileName = null,
            studioWavFileName = dspOnlyFile,
        )
        Log.i(TAG, "Benchmark [1/$totalSteps] DSP-only selesai (${dspOnlyRes.elapsedMs} ms)")

        // Steps 2..N+1: Every installed AI model at 100% wetMix
        for ((idx, model) in models.withIndex()) {
            val step = idx + 2
            onProgress(step, totalSteps, model.displayName)
            val key = model.name.lowercase(Locale.US)
            val opts = DenoiseOptions(
                model = model,
                attenuationLimitDb = attenuationLimitDb,
                wetMix = 1.0f,
            )

            val runStartNanos = System.nanoTime()
            val result = runCatching {
                when (model.backend) {
                    DenoiserBackend.SHERPA_GTCRN,
                    DenoiserBackend.SHERPA_DPDFNET,
                    -> sherpaDenoiser.denoise(rawSamples, sampleRate, opts)
                    DenoiserBackend.MOSSFORMER2 ->
                        mossFormerDenoiser.denoise(rawSamples, sampleRate, opts)
                }
            }.getOrElse { err ->
                DenoiseResult.FallbackDspOnly(
                    samples = rawSamples,
                    reason = UiText.plain("Exception ${err.javaClass.simpleName}: ${err.message}"),
                    elapsedMs = (System.nanoTime() - runStartNanos) / 1_000_000L,
                )
            }

            val aiUsed: Boolean
            val workingSamples: FloatArray
            val denoiseMs: Long
            val statusMsg: String
            val diagNote: String?
            val aiWavName: String?
            val postAiNoiseFloorDb: Double
            val aiDiffRatioDb: Double?

            when (result) {
                is DenoiseResult.Success -> {
                    aiUsed = true
                    workingSamples = result.samples
                    denoiseMs = result.elapsedMs
                    statusMsg = "${model.displayName} aktif (100% mix, ${result.elapsedMs} ms)"
                    diagNote = result.diagnosticNote
                    aiWavName = "${key}_ai.wav"
                    WavCodec.writeMono16Bit(File(benchDir, aiWavName), workingSamples, sampleRate)
                    postAiNoiseFloorDb = NoiseFloorAnalyzer.measureNoiseFloorDb(workingSamples, sampleRate)
                    aiDiffRatioDb = computeDiffRatioDb(rawSamples, workingSamples)
                }
                is DenoiseResult.FallbackDspOnly -> {
                    aiUsed = false
                    workingSamples = rawSamples
                    denoiseMs = result.elapsedMs
                    statusMsg = result.reason.toString()
                    diagNote = null
                    aiWavName = null
                    postAiNoiseFloorDb = rawNoiseFloorDb
                    aiDiffRatioDb = null
                }
            }

            val dspRes = StudioDspChain.process(workingSamples, sampleRate, batchDspConfig)
            val studioWavName = "${key}_studio.wav"
            WavCodec.writeMono16Bit(File(benchDir, studioWavName), dspRes.samples, sampleRate)

            val totalMs = denoiseMs + dspRes.elapsedMs
            val rtf = denoiseMs.toDouble() / durationMs.coerceAtLeast(1L).toDouble()
            entries += BenchmarkModelEntry(
                key = key,
                displayName = model.displayName,
                family = model.family.shortName,
                fileName = model.fileName,
                aiUsed = aiUsed,
                statusMessage = statusMsg,
                diagnosticNote = diagNote,
                denoiseMs = denoiseMs,
                dspMs = dspRes.elapsedMs,
                totalMs = totalMs,
                rtf = rtf,
                rawNoiseFloorDb = rawNoiseFloorDb,
                postAiNoiseFloorDb = postAiNoiseFloorDb,
                aiDiffRatioDb = aiDiffRatioDb,
                inputLufs = dspRes.inputLufs,
                outputLufs = dspRes.outputLufs,
                peakAfterLimitDb = dspRes.peakAfterLimitDb,
                aiWavFileName = aiWavName,
                studioWavFileName = studioWavName,
            )
            Log.i(
                TAG,
                "Benchmark [$step/$totalSteps] ${model.displayName} aiUsed=$aiUsed " +
                    "denoise=${denoiseMs}ms rtf=${String.format(Locale.US, "%.2f", rtf)} " +
                    "nf=${String.format(Locale.US, "%.1f->%.1f", rawNoiseFloorDb, postAiNoiseFloorDb)}dBFS",
            )
        }

        val summaryFile = File(benchDir, "summary.json")
        summaryFile.writeText(
            buildBenchmarkJson(
                timestamp = stamp,
                rawFileName = rawWavFile.name,
                sampleRate = sampleRate,
                durationMs = durationMs,
                rawNoiseFloorDb = rawNoiseFloorDb,
                preset = preset,
                attenuationLimitDb = attenuationLimitDb,
                autoPostAiExpander = autoPostAiExpander,
                deviceSummary = deviceSummary,
                entries = entries,
            ),
        )

        BenchmarkSummary(
            outputDir = benchDir,
            summaryJsonFile = summaryFile,
            durationMs = durationMs,
            rawNoiseFloorDb = rawNoiseFloorDb,
            entries = entries,
        )
    }

    private fun buildBenchmarkJson(
        timestamp: String,
        rawFileName: String,
        sampleRate: Int,
        durationMs: Long,
        rawNoiseFloorDb: Double,
        preset: StudioPreset,
        attenuationLimitDb: Float,
        autoPostAiExpander: Boolean,
        deviceSummary: String,
        entries: List<BenchmarkModelEntry>,
    ): String = buildString {
        appendLine("{")
        appendLine("""  "timestamp": "${jsonEscape(timestamp)}",""")
        appendLine("""  "rawFile": "${jsonEscape(rawFileName)}",""")
        appendLine("""  "sampleRate": $sampleRate,""")
        appendLine("""  "durationMs": $durationMs,""")
        appendLine(String.format(Locale.US, """  "rawNoiseFloorDb": %.3f,""", rawNoiseFloorDb))
        appendLine("""  "preset": "${jsonEscape(preset.name)}",""")
        appendLine(String.format(Locale.US, """  "attenuationLimitDb": %.2f,""", attenuationLimitDb))
        appendLine("""  "benchmarkWetMix": 1.0,""")
        appendLine("""  "autoPostAiExpander": $autoPostAiExpander,""")
        appendLine("""  "deviceSummary": "${jsonEscape(deviceSummary)}",""")
        appendLine("""  "entries": [""")
        entries.forEachIndexed { idx, e ->
            appendLine("    {")
            appendLine("""      "key": "${jsonEscape(e.key)}",""")
            appendLine("""      "displayName": "${jsonEscape(e.displayName)}",""")
            appendLine("""      "family": "${jsonEscape(e.family)}",""")
            appendLine("""      "fileName": "${jsonEscape(e.fileName)}",""")
            appendLine("""      "aiUsed": ${e.aiUsed},""")
            appendLine("""      "statusMessage": "${jsonEscape(e.statusMessage)}",""")
            appendLine("""      "diagnosticNote": ${e.diagnosticNote?.let { "\"${jsonEscape(it)}\"" } ?: "null"},""")
            appendLine("""      "denoiseMs": ${e.denoiseMs},""")
            appendLine("""      "dspMs": ${e.dspMs},""")
            appendLine("""      "totalMs": ${e.totalMs},""")
            appendLine(String.format(Locale.US, """      "rtf": %.4f,""", e.rtf))
            appendLine(String.format(Locale.US, """      "rawNoiseFloorDb": %.3f,""", e.rawNoiseFloorDb))
            appendLine(String.format(Locale.US, """      "postAiNoiseFloorDb": %.3f,""", e.postAiNoiseFloorDb))
            appendLine("""      "aiDiffRatioDb": ${e.aiDiffRatioDb?.let { String.format(Locale.US, "%.3f", it) } ?: "null"},""")
            appendLine(String.format(Locale.US, """      "inputLufs": %.3f,""", e.inputLufs))
            appendLine(String.format(Locale.US, """      "outputLufs": %.3f,""", e.outputLufs))
            appendLine(String.format(Locale.US, """      "peakAfterLimitDb": %.3f,""", e.peakAfterLimitDb))
            appendLine("""      "aiWavFileName": ${e.aiWavFileName?.let { "\"${jsonEscape(it)}\"" } ?: "null"},""")
            appendLine("""      "studioWavFileName": "${jsonEscape(e.studioWavFileName)}"""")
            val comma = if (idx < entries.lastIndex) "," else ""
            appendLine("    }$comma")
        }
        appendLine("  ]")
        appendLine("}")
    }

    private fun jsonEscape(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun computeDiffRatioDb(raw: FloatArray, processed: FloatArray): Double {
        val count = minOf(raw.size, processed.size)
        if (count == 0) return -96.0
        var rawSq = 0.0
        var diffSq = 0.0
        for (i in 0 until count) {
            val r = raw[i].toDouble()
            val d = processed[i].toDouble() - r
            rawSq += r * r
            diffSq += d * d
        }
        val rawRms = sqrt(rawSq / count)
        val diffRms = sqrt(diffSq / count)
        val ratio = diffRms / max(rawRms, 1e-12)
        if (ratio <= 1e-12) return -96.0
        return (20.0 * log10(ratio)).coerceIn(-96.0, 24.0)
    }

    /** Menolak rekaman yang terlalu panjang sebelum dimuat, supaya tidak berakhir di OutOfMemoryError. */
    private fun ensureFitsInMemory(rawWavFile: File) {
        val samples = StudioMemoryGuard.sampleCountFromWavLength(rawWavFile.length())
        val verdict = StudioMemoryGuard.check(samples, StudioMemoryGuard.ASSUMED_SAMPLE_RATE_HZ, maxMemoryProvider())
        if (verdict is StudioMemoryGuard.Verdict.TooLong) {
            throw StudioInputTooLongException(verdict.actualDurationMs, verdict.maxDurationMs)
        }
    }

    private fun loadFromCache(key: DenoiseCacheKey): Pair<FloatArray, String?>? {
        val current = cachedDenoise ?: return null
        if (current.key != key) return null
        current.memorySamples?.let { return it to current.diagnosticNote }
        val file = current.diskFile ?: return null
        return if (file.exists()) {
            WavCodec.readMono16Bit(file).samples to current.diagnosticNote
        } else {
            null
        }
    }

    private fun saveToCache(
        key: DenoiseCacheKey,
        rawWavFile: File,
        samples: FloatArray,
        sampleRate: Int,
        diagnosticNote: String?,
    ) {
        cachedDenoise?.diskFile?.delete()
        if (samples.size <= MAX_IN_MEMORY_CACHE_SAMPLES) {
            cachedDenoise = CachedDenoise(
                key = key,
                memorySamples = samples,
                diskFile = null,
                diagnosticNote = diagnosticNote,
            )
        } else {
            val cacheFile = File(
                rawWavFile.parentFile,
                rawWavFile.nameWithoutExtension.removeSuffix("_raw") + "_denoised.wav",
            )
            WavCodec.writeMono16Bit(cacheFile, samples, sampleRate)
            cachedDenoise = CachedDenoise(
                key = key,
                memorySamples = null,
                diskFile = cacheFile,
                diagnosticNote = diagnosticNote,
            )
        }
    }

    companion object {
        private const val TAG = "VocaDenoiser"
        private const val MAX_IN_MEMORY_CACHE_SAMPLES = 48_000 * 180
        private const val STREAM_BLOCK_SAMPLES = 48_000
    }
}
