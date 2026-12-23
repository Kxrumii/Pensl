package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import id.voca.engine.GraphSpec
import id.voca.engine.RenderOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class ExportFormat(val extension: String, val mimeType: String) {
    WAV16("wav", "audio/wav"),
    M4A("m4a", "audio/mp4"),
}

/** [target] adalah URI dokumen yang dipilih pengguna. */
data class ExportRequest(val projectId: Long, val format: ExportFormat, val target: String)

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val projectId: Long, val progress: Float) : ExportState
    data class Done(val projectId: Long) : ExportState
    data class Failed(val projectId: Long, val reason: UiText) : ExportState
    data class Cancelled(val byTimeout: Boolean) : ExportState
}

/** Dokumen tujuan, dipisah supaya [ExportCoordinator] bisa dites tanpa Android. */
interface ExportTarget {
    suspend fun write(file: File, uri: String)

    fun delete(uri: String)

    /** `true` hanya bila dokumennya pasti kosong, artinya baru dibuat oleh pemilih berkas. */
    fun isEmpty(uri: String): Boolean
}

/**
 * Satu ekspor dalam satu waktu: render offline ke berkas sementara di [workDir], ubah ke format tujuan, lalu tulis ke
 * dokumen pilihan pengguna. Bila gagal atau dibatalkan, berkas sementara dihapus. Dokumennya ikut dihapus hanya bila
 * baru dibuat (masih kosong) atau sudah mulai ditimpa; berkas lama yang belum disentuh dibiarkan.
 */
@OptIn(DelicateCoroutinesApi::class)
class ExportCoordinator(
    private val scope: CoroutineScope,
    private val plan: suspend (Long, (Float) -> Unit) -> RenderPlan,
    private val render: suspend (GraphSpec, File, File, (Float) -> Unit) -> RenderOutcome,
    private val encodeM4a: suspend (pcm16Wav: File, out: File) -> Unit,
    private val target: ExportTarget,
    private val workDir: File,
    private val freeBytes: () -> Long,
    private val onStarted: () -> Unit = {},
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutableState = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = mutableState.asStateFlow()

    private var job: Job? = null
    private var currentTarget: String? = null
    private var timedOut = false

    @Synchronized
    fun start(request: ExportRequest): Boolean {
        if (job?.isActive == true) {
            // Pemilih berkas sudah membuat dokumen kosong untuk permintaan yang ditolak ini.
            if (request.target != currentTarget && target.isEmpty(request.target)) target.delete(request.target)
            return false
        }
        timedOut = false
        currentTarget = request.target
        mutableState.value = ExportState.Running(request.projectId, 0f)
        onStarted()
        // ATOMIC: badannya tetap jalan walau dibatalkan sebelum sempat mulai, supaya dokumennya dibersihkan.
        job = scope.launch(dispatcher, start = CoroutineStart.ATOMIC) { run(request) }
        return true
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
    }

    @Synchronized
    fun cancelByTimeout() {
        if (job?.isActive != true) return
        timedOut = true
        job?.cancel()
    }

    /** Membuang hasil yang sudah dilihat pengguna. */
    fun acknowledge() {
        mutableState.update { if (it is ExportState.Running) it else ExportState.Idle }
    }

    private suspend fun run(request: ExportRequest) {
        workDir.mkdirs()
        val id = UUID.randomUUID().toString()
        val rendered = File(workDir, "$id-float.wav")
        val pcm16 = File(workDir, "$id.wav")
        val encoded = File(workDir, "$id.m4a")
        var done = false
        var writing = false
        val created = target.isEmpty(request.target)
        try {
            val job = currentCoroutineContext()
            job.ensureActive()
            val planned = plan(request.projectId) { report(it * PLAN_END) }
            // Render float 8 byte per frame, lalu PCM 16-bit 4 byte per frame, ditambah hasil akhirnya.
            val needed = planned.durationMs * FRAMES_PER_MS * BYTES_PER_FRAME + SPARE_BYTES
            if (freeBytes() < needed) throw ExportException(UiText.of(R.string.export_no_space))

            val outcome = render(planned.graph, planned.source, rendered) {
                report(PLAN_END + it * (RENDER_END - PLAN_END))
            }
            if (outcome !is RenderOutcome.Success) {
                if (outcome is RenderOutcome.Cancelled) throw CancellationException("render dibatalkan")
                throw ExportException(UiText.of(R.string.export_failed))
            }
            Pcm16Writer.convert(rendered, pcm16) { job.ensureActive() }
            rendered.delete()
            report(CONVERT_END)

            val result = when (request.format) {
                ExportFormat.WAV16 -> pcm16
                ExportFormat.M4A -> encoded.also { encodeM4a(pcm16, it) }
            }
            report(ENCODE_END)
            writing = true
            target.write(result, request.target)
            job.ensureActive()
            done = true
            mutableState.value = ExportState.Done(request.projectId)
        } catch (e: CancellationException) {
            mutableState.value = ExportState.Cancelled(byTimeout = timedOut)
            throw e
        } catch (e: ExportException) {
            mutableState.value = ExportState.Failed(request.projectId, e.reason)
        } catch (_: Exception) {
            val reason = if (freeBytes() < SPARE_BYTES) R.string.export_no_space else R.string.export_failed
            mutableState.value = ExportState.Failed(request.projectId, UiText.of(reason))
        } finally {
            rendered.delete()
            File(rendered.path + ".part").delete()
            pcm16.delete()
            encoded.delete()
            if (!done && (created || writing)) target.delete(request.target)
        }
    }

    private fun report(progress: Float) {
        mutableState.update {
            if (it is ExportState.Running && progress > it.progress) it.copy(progress = progress) else it
        }
    }

    private companion object {
        const val FRAMES_PER_MS = 48L
        const val BYTES_PER_FRAME = 16L
        const val SPARE_BYTES = 50L shl 20
        const val PLAN_END = 0.3f
        const val RENDER_END = 0.8f
        const val CONVERT_END = 0.85f
        const val ENCODE_END = 0.95f
    }
}
