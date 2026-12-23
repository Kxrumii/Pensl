package id.voca.engine

import java.io.File

/** Pembacaan meter: puncak (sejak pembacaan terakhir) dan RMS potongan terakhir, per kanal. */
data class EngineMeters(val peakL: Float, val peakR: Float, val rmsL: Float, val rmsR: Float)

/** Statistik mesin dan stream. [positionFrames] adalah posisi baca sumber, belum dikurangi latensi graf. */
data class EngineStats(
    val callbacks: Long,
    val avgMicros: Double,
    val maxMicros: Double,
    val underrunFrames: Long,
    val positionFrames: Long,
    val sampleRate: Int,
    val framesPerBurst: Int,
    val bufferFrames: Int,
    val xruns: Int,
    val latencyMs: Double,
    val audioApi: Int,
    val performanceMode: Int,
    val sharingMode: Int,
    val reopenCount: Int,
    val graphLatencyFrames: Int,
    val graphTailFrames: Int,
    val running: Boolean,
    /** Sumber sudah habis dan ekor efek sudah selesai diputar. */
    val finished: Boolean,
) {
    companion object {
        internal fun from(v: DoubleArray) = EngineStats(
            callbacks = v[0].toLong(),
            avgMicros = v[1],
            maxMicros = v[2],
            underrunFrames = v[3].toLong(),
            positionFrames = v[4].toLong(),
            sampleRate = v[5].toInt(),
            framesPerBurst = v[6].toInt(),
            bufferFrames = v[7].toInt(),
            xruns = v[8].toInt(),
            latencyMs = v[9],
            audioApi = v[10].toInt(),
            performanceMode = v[11].toInt(),
            sharingMode = v[12].toInt(),
            reopenCount = v[13].toInt(),
            graphLatencyFrames = v[14].toInt(),
            graphTailFrames = v[15].toInt(),
            running = v[16] != 0.0,
            finished = v[17] != 0.0,
        )
    }
}

/**
 * Mesin audio real-time. Semua pemanggil kontrol diserialisasi dengan satu kunci (antrean ke thread audio
 * hanya boleh punya satu produsen). [close] idempoten dan aman dipanggil saat stream berjalan; pemanggilan
 * lain sesudah close melempar [IllegalStateException].
 *
 * Catatan perilaku: graf pertama langsung aktif tanpa fade-in (sama dengan render offline), dan jeda hanya
 * membuat keluaran senyap tanpa menutup stream.
 */
class AudioEngine : AutoCloseable {
    private val lock = Any()
    private var handle: Long = NativeEngine.create()
    private var closed = false
    private var hasSource = false

    init {
        check(handle != 0L) { "Mesin audio gagal dibuat" }
    }

    private inline fun <T> locked(block: (Long) -> T): T = synchronized(lock) {
        check(!closed) { "AudioEngine sudah ditutup" }
        block(handle)
    }

    /** Berkas harus berformat cache PCM ([PcmCache]). Gagal bila tidak valid atau belum siap dalam 500 ms. */
    fun loadSource(file: File) = locked { h ->
        if (!NativeEngine.loadSource(h, file.path)) {
            throw IllegalStateException("Sumber audio gagal dimuat: ${NativeEngine.lastError(h)}")
        }
        hasSource = true
    }

    /**
     * Mengganti graf. Graf divalidasi dulu; yang tidak valid tidak dikirim dan daftar galatnya dikembalikan.
     * Daftar kosong berarti graf diterima. Melempar bila mesin menolak graf yang valid (antrean penuh).
     */
    fun setGraph(spec: GraphSpec): List<GraphError> = locked { h ->
        val errors = GraphValidator.validate(spec)
        if (errors.isNotEmpty()) return@locked errors
        val enc = GraphCodec.encode(spec)
        val code = NativeEngine.setGraph(h, enc.ints, enc.floats)
        check(code == 0) { "Mesin menolak graf (kode $code); coba lagi" }
        emptyList()
    }

    /** false bila antrean pesan penuh; nilai dikirim ulang oleh pemanggil bila perlu. */
    fun setParam(nodeId: Int, index: Int, value: Float): Boolean = locked { NativeEngine.setParam(it, nodeId, index, value) }

    fun setNodeBypass(nodeId: Int, bypass: Boolean): Boolean = locked { NativeEngine.setNodeBypass(it, nodeId, bypass) }

    fun setGlobalBypass(bypass: Boolean): Boolean = locked { NativeEngine.setGlobalBypass(it, bypass) }

    /** Memulai stream bila belum berjalan. Melempar bila belum ada sumber atau stream tidak bisa dibuka. */
    fun play(burstMultiplier: Int = 2) = locked { h ->
        check(hasSource) { "Belum ada sumber audio; panggil loadSource dulu" }
        if (!NativeEngine.play(h, burstMultiplier)) {
            throw IllegalStateException("Pemutaran gagal dimulai: ${NativeEngine.lastError(h)}")
        }
    }

    fun pause() = locked { NativeEngine.pause(it) }

    /** Berhenti dan menutup stream keluaran; [play] berikutnya membukanya lagi. Posisi dan graf bertahan. */
    fun suspendOutput() = locked { NativeEngine.suspendOutput(it) }

    fun seek(frame: Long): Boolean = locked { NativeEngine.seek(it, frame) }

    fun setLoop(start: Long, end: Long): Boolean = locked { NativeEngine.setLoop(it, start, end) }

    fun clearLoop(): Boolean = locked { NativeEngine.clearLoop(it) }

    fun meters(): EngineMeters = locked { h ->
        val m = NativeEngine.meters(h)
        EngineMeters(m[0], m[1], m[2], m[3])
    }

    fun stats(): EngineStats = locked { EngineStats.from(NativeEngine.stats(it)) }

    /**
     * Siapkan penangkapan [frames] frame keluaran pertama. Harus dipanggil sebelum [play] pertama.
     * Melempar [IllegalStateException] bila stream sudah dibuka, karena thread audio sedang menulis ke buffer capture.
     */
    fun enableCapture(frames: Int) = locked {
        check(NativeEngine.enableCapture(it, frames)) { "enableCapture harus dipanggil sebelum play pertama" }
    }

    /** Membaca frame tangkapan berikutnya ke [out] (interleaved L,R); mengembalikan jumlah frame. */
    fun readCapture(out: FloatArray, maxFrames: Int): Int = locked { NativeEngine.readCapture(it, out, maxFrames) }

    internal fun debugForceReopen() = locked { NativeEngine.debugForceReopen(it) }

    internal fun debugHoldReopen(ms: Int) = locked { NativeEngine.debugHoldReopen(it, ms) }

    internal fun debugInjectXruns(n: Int) = locked { NativeEngine.debugInjectXruns(it, n) }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            val h = handle
            handle = 0L
            NativeEngine.destroy(h)  // menghentikan stream sebelum EngineCore dihancurkan
        }
    }
}
