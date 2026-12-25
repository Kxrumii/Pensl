package id.voca.engine

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RenderOutcome {
    /** [frames] = jumlah frame yang ditulis ke WAV (panjang rentang + ekor efek). */
    data class Success(val frames: Long) : RenderOutcome

    data object Cancelled : RenderOutcome

    data class Failed(val message: String) : RenderOutcome
}

/** Pintu masuk ke render native, dipisah supaya perilaku pembatalan bisa diuji di JVM dengan backend palsu. */
internal interface RenderBackend {
    fun create(ints: IntArray, floats: FloatArray, source: String, output: String, startFrame: Long, endFrame: Long): Long

    /** Memblokir sampai selesai. 0 = sukses, 1 = dibatalkan, lainnya = gagal. */
    fun run(job: Long): Int

    fun progress(job: Long): Float

    fun frames(job: Long): Long

    fun message(job: Long): String

    fun cancel(job: Long)

    fun destroy(job: Long)
}

internal object NativeRenderBackend : RenderBackend {
    override fun create(ints: IntArray, floats: FloatArray, source: String, output: String, startFrame: Long, endFrame: Long) =
        NativeEngine.renderCreate(ints, floats, source, output, startFrame, endFrame)

    override fun run(job: Long) = NativeEngine.renderRun(job)

    override fun progress(job: Long) = NativeEngine.renderProgress(job)

    override fun frames(job: Long) = NativeEngine.renderFrames(job)

    override fun message(job: Long) = NativeEngine.renderMessage(job)

    override fun cancel(job: Long) = NativeEngine.renderCancel(job)

    override fun destroy(job: Long) = NativeEngine.renderDestroy(job)
}

/** Render offline: graf yang sama dengan pratinjau, keluaran WAV float 32-bit stereo 48 kHz. */
object OfflineExport {
    private const val PROGRESS_INTERVAL_MS = 100L

    /**
     * [source] harus berformat cache PCM ([PcmCache]). Hasil ditulis ke [output] hanya bila selesai penuh; saat
     * batal atau gagal tidak ada berkas tersisa. Pembatalan coroutine membatalkan render native lalu
     * melempar [CancellationException] (render berhenti dalam hitungan milidetik); handle native selalu dibebaskan.
     * [endFrame] < 0 berarti sampai akhir sumber.
     */
    suspend fun render(
        graph: GraphSpec,
        source: File,
        output: File,
        onProgress: (Float) -> Unit = {},
        startFrame: Long = 0,
        endFrame: Long = -1,
    ): RenderOutcome {
        return renderWith(NativeRenderBackend, graph, source, output, onProgress, startFrame, endFrame)
    }

    internal suspend fun renderWith(
        backend: RenderBackend,
        graph: GraphSpec,
        source: File,
        output: File,
        onProgress: (Float) -> Unit = {},
        startFrame: Long = 0,
        endFrame: Long = -1,
    ): RenderOutcome {
        val errors = GraphValidator.validate(graph)
        if (errors.isNotEmpty()) return RenderOutcome.Failed("Graf tidak valid: $errors")
        val enc = GraphCodec.encode(graph)
        val job = backend.create(enc.ints, enc.floats, source.path, output.path, startFrame, endFrame)
        if (job == 0L) return RenderOutcome.Failed("Render gagal disiapkan")
        try {
            return coroutineScope {
                val reporter = launch(start = CoroutineStart.UNDISPATCHED) {
                    while (isActive) {
                        onProgress(backend.progress(job))
                        delay(PROGRESS_INTERVAL_MS)
                    }
                }
                try {
                    var wroteOutput = false
                    val code = try {
                        withContext(Dispatchers.Default) {
                            // run() memblokir thread ini, jadi pembatalan ditangkap anak coroutine yang menyalakan bendera
                            // batal native. Watcher dimulai UNDISPATCHED (sudah terpasang sebelum run) dan dilanjutkan lewat
                            // Unconfined (jalan di thread yang membatalkan, tanpa menunggu thread Default yang bebas).
                            val finished = AtomicBoolean(false)
                            val watcher = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                                try {
                                    awaitCancellation()
                                } finally {
                                    if (!finished.get()) backend.cancel(job)
                                }
                            }
                            try {
                                backend.run(job).also { wroteOutput = it == 0 }
                            } finally {
                                finished.set(true)
                                watcher.cancel()
                            }
                        }
                    } catch (e: CancellationException) {
                        // Dibatalkan tepat setelah render selesai: berkas yang baru ditulis tidak boleh tertinggal.
                        if (wroteOutput) output.delete()
                        throw e
                    }
                    when (code) {
                        0 -> {
                            onProgress(1f)
                            RenderOutcome.Success(backend.frames(job))
                        }
                        1 -> RenderOutcome.Cancelled
                        else -> RenderOutcome.Failed(backend.message(job).ifEmpty { "Render gagal (kode $code)" })
                    }
                } finally {
                    reporter.cancel()
                }
            }
        } finally {
            backend.destroy(job)
        }
    }
}
