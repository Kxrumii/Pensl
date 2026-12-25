package id.voca.engine

import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Loudness dan puncak hasil akhir. [lufs] bernilai `-Infinity` untuk sinyal senyap. */
data class MasterResult(val lufs: Double, val truePeakDb: Double)

/** Pintu masuk ke langkah master native, dipisah supaya logikanya bisa diuji di JVM. */
internal interface MasterBackend {
    /** 0 bila gagal disiapkan. */
    fun open(input: File, output: File, mono: Boolean, gainDb: Double, ceilingDbtp: Double?): Long

    /** Satu blok. 0 = masih ada, 1 = selesai, lainnya = gagal. */
    fun step(job: Long): Int

    fun progress(job: Long): Float

    /** Membuang hasil sebagian bila belum selesai. */
    fun close(job: Long)
}

internal object NativeMasterBackend : MasterBackend {
    override fun open(input: File, output: File, mono: Boolean, gainDb: Double, ceilingDbtp: Double?): Long =
        NativeEngine.masterOpen(input.path, output.path, mono, gainDb, ceilingDbtp != null, ceilingDbtp ?: 0.0)

    override fun step(job: Long) = NativeEngine.masterStep(job)

    override fun progress(job: Long) = NativeEngine.masterProgress(job)

    override fun close(job: Long) = NativeEngine.masterClose(job)
}

/**
 * Langkah master sebelum ekspor: downmix, gain menuju target loudness, dan limiter true peak. Masukan dan keluaran
 * WAV float 48 kHz. Bila limiter membuat loudness meleset lebih dari 0,3 LU, diulang sekali dengan gain terkoreksi.
 */
object AudioMaster {
    private const val GAIN_LIMIT_DB = 24.0
    private const val TOLERANCE_LU = 0.3

    /**
     * @param ceilingDbtp `null` = tanpa limiter
     * @throws IllegalStateException bila pengukuran atau pemrosesan gagal
     * @throws kotlin.coroutines.cancellation.CancellationException bila dibatalkan; [output] tidak ditinggalkan
     */
    suspend fun process(
        input: File,
        output: File,
        mono: Boolean,
        targetLufs: Double?,
        ceilingDbtp: Double?,
        onProgress: (Float) -> Unit = {},
    ): MasterResult =
        processWith(NativeMasterBackend, NativeAnalysisBackend, input, output, mono, targetLufs, ceilingDbtp, onProgress)

    internal suspend fun processWith(
        master: MasterBackend,
        analysis: AnalysisBackend,
        input: File,
        output: File,
        mono: Boolean,
        targetLufs: Double?,
        ceilingDbtp: Double?,
        onProgress: (Float) -> Unit = {},
    ): MasterResult = withContext(Dispatchers.Default) {
        var done = false
        try {
            val before = measure(analysis, input, mono)
            val gainDb = if (targetLufs != null && before.lufs.isFinite()) {
                (targetLufs - before.lufs).coerceIn(-GAIN_LIMIT_DB, GAIN_LIMIT_DB)
            } else {
                0.0
            }
            run(master, input, output, mono, gainDb, ceilingDbtp, onProgress)
            var after = measure(analysis, output, mono)
            if (targetLufs != null && ceilingDbtp != null && after.lufs.isFinite() &&
                abs(targetLufs - after.lufs) > TOLERANCE_LU
            ) {
                val corrected = (gainDb + targetLufs - after.lufs).coerceIn(-GAIN_LIMIT_DB, GAIN_LIMIT_DB)
                if (corrected != gainDb) {
                    run(master, input, output, mono, corrected, ceilingDbtp, onProgress)
                    after = measure(analysis, output, mono)
                }
            }
            done = true
            MasterResult(after.lufs, after.truePeakDb)
        } finally {
            if (!done) output.delete()
        }
    }

    private suspend fun run(
        master: MasterBackend,
        input: File,
        output: File,
        mono: Boolean,
        gainDb: Double,
        ceilingDbtp: Double?,
        onProgress: (Float) -> Unit,
    ) {
        val job = master.open(input, output, mono, gainDb, ceilingDbtp)
        check(job != 0L) { "Master gagal disiapkan" }
        try {
            do {
                currentCoroutineContext().ensureActive()
                val state = master.step(job)
                check(state == 0 || state == 1) { "Master gagal" }
                onProgress(master.progress(job))
            } while (state == 0)
            currentCoroutineContext().ensureActive()
        } finally {
            master.close(job)
        }
    }

    private fun measure(analysis: AnalysisBackend, file: File, mono: Boolean): AnalysisResult =
        analysis.analyze(file, mono, 0, -1, truePeak = true)
            ?: throw IllegalStateException("Analisis gagal untuk ${file.name}: ${analysis.lastError()}")
}
