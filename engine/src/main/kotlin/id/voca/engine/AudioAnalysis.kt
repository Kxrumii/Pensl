package id.voca.engine

import java.io.File

/** Pintu masuk ke pengukur native, dipisah supaya logika di atasnya bisa diuji di JVM dengan backend palsu. */
internal interface AnalysisBackend {
    /**
     * `null` bila gagal; pesannya lewat [lastError] pada thread yang sama. Tanpa [truePeak] (jauh lebih cepat),
     * [AnalysisResult.truePeakDb] sama dengan puncak sampel.
     */
    fun analyze(file: File, monoMode: Boolean, startFrame: Long, endFrame: Long, truePeak: Boolean): AnalysisResult?

    fun lastError(): String
}

internal object NativeAnalysisBackend : AnalysisBackend {
    override fun analyze(file: File, monoMode: Boolean, startFrame: Long, endFrame: Long, truePeak: Boolean): AnalysisResult? {
        val v = NativeEngine.analyze(file.path, startFrame, endFrame, monoMode, truePeak) ?: return null
        return AnalysisResult(v[0], v[1], v[2], v[3], v[4].toLong(), v[5])
    }

    override fun lastError(): String = NativeEngine.analyzeError()
}

/** Pengukuran seluruh-sinyal (LUFS, puncak, noise floor) pada berkas cache PCM atau WAV float hasil render. */
object AudioAnalysis {
    /**
     * Mengukur frame `[startFrame, endFrame)` ([endFrame] < 0 = sampai akhir). [monoMode] = true menganalisis
     * `mid = (L + R) / 2`, sama dengan v1 untuk sumber dual-mono. Mengembalikan `null` bila berkas hilang, rusak,
     * atau rentang tidak valid; pesannya di [lastError]. Memakai file I/O, jadi jangan dipanggil dari thread utama.
     */
    fun measure(file: File, monoMode: Boolean = true, startFrame: Long = 0, endFrame: Long = -1): AnalysisResult? =
        NativeAnalysisBackend.analyze(file, monoMode, startFrame, endFrame, truePeak = false)

    /** Pesan galat [measure] terakhir pada thread ini. */
    fun lastError(): String = NativeAnalysisBackend.lastError()
}
