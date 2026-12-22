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
        val errors = GraphValidator.validate(graph)
        if (errors.isNotEmpty()) return RenderOutcome.Failed("Graf tidak valid: $errors")
        val enc = GraphCodec.encode(graph)
        val job = NativeEngine.renderCreate(enc.ints, enc.floats, source.path, output.path, startFrame, endFrame)
        if (job == 0L) return RenderOutcome.Failed("Render gagal disiapkan")
        try {
            return coroutineScope {
                val reporter = launch(start = CoroutineStart.UNDISPATCHED) {
                    while (isActive) {
                        onProgress(NativeEngine.renderProgress(job))
                        delay(PROGRESS_INTERVAL_MS)
                    }
                }
                try {
                    val code = withContext(Dispatchers.Default) {
                        // renderRun memblokir thread ini, jadi pembatalan coroutine ditangkap anak coroutine di thread
                        // lain yang menyalakan bendera batal native; renderRun lalu kembali dalam beberapa milidetik.
                        val finished = AtomicBoolean(false)
                        val watcher = launch {
                            try {
                                awaitCancellation()
                            } finally {
                                if (!finished.get()) NativeEngine.renderCancel(job)
                            }
                        }
                        try {
                            NativeEngine.renderRun(job)
                        } finally {
                            finished.set(true)
                            watcher.cancel()
                        }
                    }
                    when (code) {
                        0 -> {
                            onProgress(1f)
                            RenderOutcome.Success(NativeEngine.renderFrames(job))
                        }
                        1 -> RenderOutcome.Cancelled
                        else -> RenderOutcome.Failed(NativeEngine.renderMessage(job).ifEmpty { "Render gagal (kode $code)" })
                    }
                } finally {
                    reporter.cancel()
                }
            }
        } finally {
            NativeEngine.renderDestroy(job)
        }
    }
}
