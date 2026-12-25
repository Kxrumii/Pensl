package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.text.UiText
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

sealed interface ExportState {
    data object Idle : ExportState

    /**
     * @property index pekerjaan yang sedang jalan, mulai dari 0
     * @property progress progres pekerjaan itu saja
     * @property projectId project asalnya, `null` untuk berkas luar
     */
    data class Running(
        val label: String,
        val index: Int,
        val count: Int,
        val progress: Float,
        val projectId: Long? = null,
    ) : ExportState

    data class Done(val results: List<JobResult>) : ExportState

    /**
     * @property results pekerjaan yang sudah selesai sebelum dibatalkan
     * @property external antreannya berisi berkas luar (converter), bukan ekspor project
     */
    data class Cancelled(
        val byTimeout: Boolean,
        val results: List<JobResult> = emptyList(),
        val external: Boolean = false,
    ) : ExportState
}

/** Dokumen tujuan, dipisah supaya [ExportCoordinator] bisa dites tanpa Android. */
interface ExportTarget {
    /** [onOpened] dipanggil sesudah dokumen terbuka, saat isi lamanya sudah mulai ditimpa. */
    suspend fun write(file: File, uri: String, onOpened: () -> Unit)

    /** Membuat berkas baru di folder [treeUri] dan mengembalikan URI-nya. */
    fun create(treeUri: String, fileName: String, mimeType: String): String

    fun delete(uri: String)

    /** `true` hanya bila dokumennya pasti kosong, artinya baru dibuat oleh pemilih berkas. */
    fun isEmpty(uri: String): Boolean
}

/**
 * Antrean ekspor, satu antrean dalam satu waktu. Tiap pekerjaan diolah jadi berkas di [workDir] lalu ditulis ke
 * tujuannya; yang gagal dicatat dan antrean lanjut. Bila gagal atau dibatalkan, berkas sementara dihapus.
 * Pembersihan tujuan terbatas pada dokumen baru dari pemilih berkas atau dokumen yang dibuat di folder tujuan.
 */
@OptIn(DelicateCoroutinesApi::class)
class ExportCoordinator(
    private val scope: CoroutineScope,
    private val produce: suspend (ExportJob, File, (Float) -> Unit) -> File,
    private val target: ExportTarget,
    private val workDir: File,
    private val freeBytes: () -> Long,
    private val onStarted: (readUris: List<String>, writeUris: List<String>) -> Unit = { _, _ -> },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutableState = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = mutableState.asStateFlow()

    private val mutableBatchReport = MutableStateFlow<ExportState?>(null)

    /**
     * Hasil antrean converter yang terakhir, terpisah dari [state] supaya tidak tertimpa ekspor berikutnya
     * sebelum dilihat pengguna.
     */
    val batchReport: StateFlow<ExportState?> = mutableBatchReport.asStateFlow()

    private var job: Job? = null
    private var currentTargets = emptySet<String>()
    private var timedOut = false

    @Synchronized
    fun start(jobs: List<ExportJob>): Boolean {
        require(jobs.isNotEmpty())
        val documents = jobs.mapNotNull { (it.target as? JobTarget.Document)?.uri }
        if (job?.isActive == true) {
            // Pemilih berkas sudah membuat dokumen kosong untuk permintaan yang ditolak ini.
            documents.filter { it !in currentTargets && target.isEmpty(it) }.forEach(target::delete)
            return false
        }
        timedOut = false
        currentTargets = documents.toSet()
        mutableState.value = running(jobs, 0)
        onStarted(
            jobs.mapNotNull { (it.source as? JobSource.External)?.uri }.distinct(),
            (documents + jobs.mapNotNull { (it.target as? JobTarget.Folder)?.treeUri }).distinct(),
        )
        // ATOMIC: badannya tetap jalan walau dibatalkan sebelum sempat mulai, supaya dokumennya dibersihkan.
        job = scope.launch(dispatcher, start = CoroutineStart.ATOMIC) { run(jobs) }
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

    fun acknowledgeBatch() {
        mutableBatchReport.value = null
    }

    private fun running(jobs: List<ExportJob>, index: Int) =
        ExportState.Running(jobs[index].label, index, jobs.size, 0f, jobs[index].projectId)

    private suspend fun run(jobs: List<ExportJob>) {
        // Dicatat sebelum apa pun ditulis: hanya dokumen yang masih kosong yang boleh dihapus tanpa ditimpa.
        val fresh = jobs.map { job -> (job.target as? JobTarget.Document)?.let { target.isEmpty(it.uri) } == true }
        val results = mutableListOf<JobResult>()
        var entered = 0
        val external = jobs.all { it.projectId == null }
        fun end(outcome: ExportState) {
            if (external) mutableBatchReport.value = outcome
            mutableState.value = outcome
        }
        try {
            val context = currentCoroutineContext()
            while (entered < jobs.size) {
                context.ensureActive()
                mutableState.value = running(jobs, entered)
                val index = entered++
                results += runOne(jobs[index], fresh[index])
            }
            end(ExportState.Done(results))
        } catch (e: CancellationException) {
            // Dokumen kosong milik pekerjaan yang belum sempat jalan.
            for (i in entered until jobs.size) {
                if (fresh[i]) {
                    val uri = (jobs[i].target as JobTarget.Document).uri
                    if (target.isEmpty(uri)) target.delete(uri)
                }
            }
            end(ExportState.Cancelled(byTimeout = timedOut, results = results.toList(), external = external))
            throw e
        }
    }

    private suspend fun runOne(job: ExportJob, fresh: Boolean): JobResult {
        val dir = File(workDir, UUID.randomUUID().toString())
        var uri = (job.target as? JobTarget.Document)?.uri
        var emptyAtStart = fresh
        var createdInFolder = false
        var opened = false
        var done = false
        fun result(failure: UiText?) = JobResult(job.label, failure, job.projectId)
        return try {
            val context = currentCoroutineContext()
            dir.mkdirs()
            val file = produce(job, dir) { report(it * PRODUCE_END) }
            context.ensureActive()
            // Berkas di folder baru dibuat sesudah hasilnya jadi, supaya kegagalan tidak meninggalkan berkas kosong.
            val destination = when (val to = job.target) {
                is JobTarget.Document -> {
                    if (emptyAtStart && !target.isEmpty(to.uri)) {
                        emptyAtStart = false
                        throw ExportException(UiText.of(R.string.export_failed))
                    }
                    to.uri
                }
                is JobTarget.Folder -> createIn(to, job.settings.codec.mimeType).also {
                    uri = it
                    createdInFolder = true
                }
            }
            target.write(file, destination) { opened = true }
            context.ensureActive()
            done = true
            result(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExportException) {
            result(e.reason)
        } catch (e: Exception) {
            val full = freeBytes() < SPARE_BYTES || e.message?.contains("ENOSPC") == true
            result(UiText.of(if (full) R.string.export_no_space else R.string.export_failed))
        } finally {
            dir.deleteRecursively()
            if (!done && uri != null && (createdInFolder || (emptyAtStart && (opened || target.isEmpty(uri))))) {
                target.delete(uri)
            }
        }
    }

    private fun createIn(to: JobTarget.Folder, mimeType: String): String = try {
        target.create(to.treeUri, to.fileName, mimeType)
    } catch (e: Exception) {
        throw ExportException(UiText.of(R.string.export_folder_gone))
    }

    private fun report(progress: Float) {
        mutableState.update {
            if (it is ExportState.Running && progress > it.progress) it.copy(progress = progress) else it
        }
    }

    private companion object {
        const val SPARE_BYTES = 50L shl 20
        const val PRODUCE_END = 0.95f
    }
}
