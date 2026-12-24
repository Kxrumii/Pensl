package id.voca.engine

import java.io.File
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Nilai bawaan sama dengan `StudioDspConfig` v1. */
data class AutoLevelOptions(
    val preGainTargetLufs: Double = -20.0,
    val maxPreGainDb: Double = 24.0,
    val autoExpanderThreshold: Boolean = false,
    val targetLufs: Double = -16.0,
)

/**
 * @property inputLufs loudness sumber asli; `-Infinity` bila senyap atau di bawah gerbang
 * @property preGainDb isi Gain pra-penguatan (0 bila tidak perlu)
 * @property expanderThresholdDb ambang expander efektif (preset atau otomatis)
 * @property normalizeGainDb isi Gain normalisasi menuju target loudness, dijepit ±24 dB
 */
data class AutoLevelResult(
    val inputLufs: Double,
    val preGainDb: Double,
    val expanderThresholdDb: Double,
    val normalizeGainDb: Double,
)

/**
 * Pengganti tahap analisis seluruh-sinyal di `StudioDspChain` v1. Normalisasi LUFS dan pre-gain bukan node (butuh
 * seluruh sinyal), jadi di sini dirender prefiks rantai ke WAV sementara, diukur, lalu hasilnya diisi ke parameter
 * Gain di graf preset. Urutan dan rumusnya mengikuti v1: pre-gain dari LUFS pasca-HPF dan puncak, ambang expander
 * dari noise floor pasca pre-gain, normalisasi dari LUFS pasca-kompresor.
 */
object AutoLevel {
    private const val PRE_GAIN_MIN_DB = 0.05
    private const val PEAK_HEADROOM_DB = 6.0
    private const val NORMALIZE_LIMIT_DB = 24.0

    /**
     * @throws IllegalArgumentException bila [source] tidak ada
     * @throws IllegalStateException bila render atau pengukuran gagal (pesan dari mesin native ikut dilaporkan)
     * @throws CancellationException bila dibatalkan; berkas sementara selalu dihapus
     */
    suspend fun compute(
        source: File,
        id: StudioPresetId,
        options: AutoLevelOptions = AutoLevelOptions(),
        onProgress: (Float) -> Unit = {},
    ): AutoLevelResult =
        computeWith(NativeRenderBackend, NativeAnalysisBackend, source, id, options, onProgress)

    internal suspend fun computeWith(
        render: RenderBackend,
        analysis: AnalysisBackend,
        source: File,
        id: StudioPresetId,
        options: AutoLevelOptions = AutoLevelOptions(),
        onProgress: (Float) -> Unit = {},
    ): AutoLevelResult {
        require(source.isFile) { "Berkas sumber tidak ada: ${source.path}" }
        val spec = StudioPresets.spec(id)
        val dir = source.absoluteFile.parentFile
        var last = -1f
        fun report(value: Float) {
            val clamped = value.coerceIn(0f, 1f)
            if (clamped >= last) {
                last = clamped
                onProgress(clamped)
            }
        }
        fun stageProgress(start: Float, end: Float): (Float) -> Unit = { p ->
            report(start + (end - start) * p.coerceIn(0f, 1f))
        }
        val input = measure(analysis, source)
        if (input.frames == 0L) {
            report(1f)
            return AutoLevelResult(input.lufs, 0.0, spec.expanderThresholdDb, 0.0)
        }

        val stage1End = if (options.autoExpanderThreshold) 1f / 3f else 0.5f
        val stage2Start = if (options.autoExpanderThreshold) 2f / 3f else 0.5f

        // Tahap 1: sesudah HPF, dasar pre-gain dan ambang expander otomatis.
        val postHpf = renderAndMeasure(
            render, analysis, source, File(dir, "autolevel-${UUID.randomUUID()}.wav"),
            StudioPresets.chain(spec, 0.0, spec.expanderThresholdDb, 0.0, ChainStop.HPF),
            stageProgress(0f, stage1End),
        )
        report(stage1End)
        val preGainDb = preGain(postHpf, options)
        val threshold = if (options.autoExpanderThreshold) {
            // v1 mengukur noise floor sesudah pre-gain. Pengukur membuang jendela di bawah -105 dB, jadi floor sebelum
            // gain ditambah gain tidak setara; dengan pre-gain aktif, prefiks HPF + pre-gain dirender dan diukur sendiri.
            val floorDb = if (preGainDb > 0.0) {
                renderAndMeasure(
                    render, analysis, source, File(dir, "autolevel-${UUID.randomUUID()}.wav"),
                    StudioPresets.chain(spec, preGainDb, spec.expanderThresholdDb, 0.0, ChainStop.PRE_GAIN),
                    stageProgress(stage1End, stage2Start),
                ).noiseFloorDb
            } else {
                postHpf.noiseFloorDb
            }
            report(stage2Start)
            postAiExpanderThresholdDb(floorDb)
        } else {
            spec.expanderThresholdDb
        }

        // Tahap 2: sampai kompresor, dasar normalisasi.
        val postCompressor = renderAndMeasure(
            render, analysis, source, File(dir, "autolevel-${UUID.randomUUID()}.wav"),
            StudioPresets.chain(spec, preGainDb, threshold, 0.0, ChainStop.COMPRESSOR),
            stageProgress(stage2Start, 1f),
        )
        val normalizeGainDb = if (postCompressor.lufs.isFinite()) {
            (options.targetLufs - postCompressor.lufs).coerceIn(-NORMALIZE_LIMIT_DB, NORMALIZE_LIMIT_DB)
        } else {
            0.0
        }
        report(1f)
        return AutoLevelResult(input.lufs, preGainDb, threshold, normalizeGainDb)
    }

    /** `StudioDspChain` v1: hanya bila LUFS pasca-HPF terbatas dan di bawah target; dijepit puncak +6 dB dan batas. */
    private fun preGain(postHpf: AnalysisResult, o: AutoLevelOptions): Double {
        if (!postHpf.lufs.isFinite() || postHpf.lufs >= o.preGainTargetLufs) return 0.0
        val headroom = if (postHpf.peakDb.isFinite()) max(PEAK_HEADROOM_DB - postHpf.peakDb, 0.0) else o.maxPreGainDb
        val gain = max(min(o.preGainTargetLufs - postHpf.lufs, min(o.maxPreGainDb, headroom)), 0.0)
        return if (gain > PRE_GAIN_MIN_DB) gain else 0.0
    }

    /** `NoiseFloorAnalyzer.computePostAiExpanderThresholdDb` v1. */
    internal fun postAiExpanderThresholdDb(noiseFloorDb: Double): Double {
        if (!noiseFloorDb.isFinite() || noiseFloorDb <= -100.0) return -52.0
        return (noiseFloorDb + 6.0).coerceIn(-56.0, -42.0)
    }

    private suspend fun renderAndMeasure(
        render: RenderBackend,
        analysis: AnalysisBackend,
        source: File,
        output: File,
        graph: GraphSpec,
        onProgress: (Float) -> Unit = {},
    ): AnalysisResult {
        try {
            when (val r = OfflineExport.renderWith(render, graph, source, output, onProgress)) {
                is RenderOutcome.Success -> Unit
                RenderOutcome.Cancelled -> throw CancellationException("Render AutoLevel dibatalkan")
                is RenderOutcome.Failed -> throw IllegalStateException("Render AutoLevel gagal: ${r.message}")
            }
            return measure(analysis, output)
        } finally {
            output.delete()
            File(output.path + ".part").delete()
        }
    }

    private suspend fun measure(analysis: AnalysisBackend, file: File): AnalysisResult = withContext(Dispatchers.IO) {
        analysis.analyze(file, true, 0, -1, truePeak = false)
            ?: throw IllegalStateException("Analisis AutoLevel gagal untuk ${file.name}: ${analysis.lastError()}")
    }
}
