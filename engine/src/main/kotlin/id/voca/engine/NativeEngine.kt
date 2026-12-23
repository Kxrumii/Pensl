package id.voca.engine

/**
 * Pintu JNI ke mesin native (libengine.so). Semua handle adalah `Long` (0 = tidak valid). Panggilan kontrol ke
 * satu handle harus diserialisasi pemanggil ([AudioEngine] melakukannya). Tidak ada panggilan balik dari thread
 * native ke JVM. Gunakan [AudioEngine] dan [OfflineExport], bukan objek ini langsung.
 */
internal object NativeEngine {
    init {
        System.loadLibrary("engine")
    }

    // ---- Engine real-time ----
    @JvmStatic external fun create(): Long
    @JvmStatic external fun destroy(handle: Long)
    @JvmStatic external fun loadSource(handle: Long, path: String): Boolean

    /** Kode `GraphError` native; 0 = Ok, 11 = antrean penuh, 98 = handle salah, 99 = galat tak dikenal. */
    @JvmStatic external fun setGraph(handle: Long, ints: IntArray, floats: FloatArray): Int
    @JvmStatic external fun setParam(handle: Long, node: Int, index: Int, value: Float): Boolean
    @JvmStatic external fun setNodeBypass(handle: Long, node: Int, bypass: Boolean): Boolean
    @JvmStatic external fun setGlobalBypass(handle: Long, bypass: Boolean): Boolean
    @JvmStatic external fun play(handle: Long, burstMultiplier: Int): Boolean
    @JvmStatic external fun pause(handle: Long)
    @JvmStatic external fun suspendOutput(handle: Long)
    @JvmStatic external fun seek(handle: Long, frame: Long): Boolean
    @JvmStatic external fun setLoop(handle: Long, start: Long, end: Long): Boolean
    @JvmStatic external fun clearLoop(handle: Long): Boolean

    /** [peakL, peakR, rmsL, rmsR]; puncak direset tiap pembacaan. */
    @JvmStatic external fun meters(handle: Long): FloatArray

    /** Lihat [EngineStats.from] untuk arti tiap indeks. */
    @JvmStatic external fun stats(handle: Long): DoubleArray
    @JvmStatic external fun lastError(handle: Long): String
    @JvmStatic external fun enableCapture(handle: Long, frames: Int): Boolean

    /** Mengisi [out] dengan frame interleaved (L,R); mengembalikan jumlah frame. */
    @JvmStatic external fun readCapture(handle: Long, out: FloatArray, maxFrames: Int): Int

    /** Jumlah parameter tipe node di mesin native, atau -1 bila tipe tidak dikenal. */
    @JvmStatic external fun paramCount(type: Int): Int

    /** `[default0, min0, max0, default1, ...]` tiap parameter tipe node, atau `null` bila tipe tidak dikenal. */
    @JvmStatic external fun paramInfo(type: Int): FloatArray?

    /**
     * Mengukur LUFS, puncak, noise floor, dan room tone frame `[startFrame, endFrame)` dari berkas cache PCM (FXPC) atau
     * WAV float hasil render. `endFrame < 0` = sampai akhir. Hasil `[lufs, peakDb, noiseFloorDb, roomToneDb, frames]`,
     * `-Infinity` dipertahankan; `null` bila gagal (pesan di [analyzeError] pada thread yang sama). Memakai file I/O,
     * jadi jangan dipanggil dari thread utama.
     */
    @JvmStatic external fun analyze(
        path: String,
        startFrame: Long,
        endFrame: Long,
        monoMode: Boolean,
        truePeak: Boolean,
    ): DoubleArray?

    /** Pesan galat panggilan [analyze] terakhir di thread ini; kosong bila panggilan terakhir berhasil. */
    @JvmStatic external fun analyzeError(): String

    // ---- Resampler offline ([AudioResampler]) ----
    @JvmStatic external fun resamplerCreate(inRate: Int, outRate: Int, channels: Int): Long
    @JvmStatic external fun resamplerProcess(handle: Long, input: FloatArray, frames: Int): FloatArray?
    @JvmStatic external fun resamplerFinish(handle: Long): FloatArray?
    @JvmStatic external fun resamplerDestroy(handle: Long)

    /** Langkah master offline; lihat [AudioMaster]. 0 bila gagal disiapkan. */
    @JvmStatic external fun masterOpen(input: String, output: String, mono: Boolean, gainDb: Double, limit: Boolean, ceilingDb: Double): Long
    /** 0 = masih ada, 1 = selesai, 2 = gagal. */
    @JvmStatic external fun masterStep(job: Long): Int
    @JvmStatic external fun masterProgress(job: Long): Float
    @JvmStatic external fun masterClose(job: Long)

    /** Encoder MP3 (LAME); lihat [Mp3Encoder]. 0 bila setelannya tidak didukung. */
    @JvmStatic external fun mp3Create(sampleRate: Int, channels: Int, bitrateKbps: Int, vbrQuality: Int): Long
    @JvmStatic external fun mp3Encode(handle: Long, input: FloatArray, frames: Int): ByteArray?
    @JvmStatic external fun mp3Finish(handle: Long): ByteArray?
    @JvmStatic external fun mp3Header(handle: Long): ByteArray?
    @JvmStatic external fun mp3Destroy(handle: Long)

    // ---- Kait uji (hanya dipakai androidTest) ----
    @JvmStatic external fun debugForceReopen(handle: Long)

    @JvmStatic external fun debugHoldReopen(handle: Long, ms: Int)
    @JvmStatic external fun debugInjectXruns(handle: Long, n: Int)

    // ---- Render offline ----
    @JvmStatic external fun renderCreate(
        ints: IntArray,
        floats: FloatArray,
        sourcePath: String,
        outputPath: String,
        startFrame: Long,
        endFrame: Long,
    ): Long

    /** Blocking. 0 Ok, 1 Cancelled, 2 IoError, 3 BadInput, 4 galat tak terduga. */
    @JvmStatic external fun renderRun(job: Long): Int
    @JvmStatic external fun renderProgress(job: Long): Float
    @JvmStatic external fun renderFrames(job: Long): Long
    @JvmStatic external fun renderMessage(job: Long): String
    @JvmStatic external fun renderCancel(job: Long)
    @JvmStatic external fun renderDestroy(job: Long)
}
