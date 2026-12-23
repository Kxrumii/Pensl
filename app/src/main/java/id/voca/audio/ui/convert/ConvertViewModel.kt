package id.voca.audio.ui.convert

import androidx.lifecycle.ViewModel
import id.voca.audio.core.audio.export.AudioMetadata
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.audio.export.FileNamePattern
import id.voca.audio.core.audio.export.JobResult
import id.voca.audio.core.audio.export.JobSource
import id.voca.audio.core.audio.export.JobTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** Berkas audio atau video dari luar yang akan diubah formatnya. */
data class ConvertFile(val uri: String, val displayName: String)

/**
 * @property folder URI folder tujuan
 * @property limitHit sebagian berkas tidak ditambahkan karena antreannya penuh
 */
data class ConvertState(
    val files: List<ConvertFile> = emptyList(),
    val folder: String? = null,
    val limitHit: Boolean = false,
) {
    val canStart: Boolean get() = files.isNotEmpty() && folder != null
}

data class ConvertReport(
    val saved: Int,
    val failed: List<JobResult>,
    val cancelled: Boolean,
    val byTimeout: Boolean = false,
)

/** Laporan antrean converter, `null` bila [state] bukan akhir sebuah antrean berkas luar. */
fun convertReport(state: ExportState): ConvertReport? {
    val results = when (state) {
        is ExportState.Done -> state.results
        is ExportState.Cancelled -> state.results
        else -> return null
    }
    // Hasil yang punya project ditampilkan di layar project itu, bukan di sini.
    if (results.any { it.projectId != null }) return null
    val byTimeout = state is ExportState.Cancelled && state.byTimeout
    if (results.isEmpty() && !byTimeout) return null
    return ConvertReport(
        saved = results.count { it.failure == null },
        failed = results.filter { it.failure != null },
        cancelled = state is ExportState.Cancelled,
        byTimeout = byTimeout,
    )
}

/** Daftar berkas dan folder tujuan converter. Antreannya sendiri dijalankan oleh [startExport]. */
class ConvertViewModel(
    private val startExport: (List<ExportJob>) -> Boolean,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ConvertState())
    val state: StateFlow<ConvertState> = mutableState.asStateFlow()

    /** Berkas antrean yang sedang atau terakhir dijalankan, urutannya sama dengan hasilnya. */
    private var batch = emptyList<ConvertFile>()

    fun add(files: List<ConvertFile>) = mutableState.update { current ->
        val all = (current.files + files).distinctBy { it.uri }
        current.copy(files = all.take(MAX_FILES), limitHit = all.size > MAX_FILES)
    }

    fun remove(uri: String) = mutableState.update { current ->
        current.copy(files = current.files.filterNot { it.uri == uri }, limitHit = false)
    }

    fun setFolder(uri: String) = mutableState.update { it.copy(folder = uri) }

    fun start(settings: ExportSettings, pattern: String, artist: String, album: String) {
        val current = state.value
        val folder = current.folder ?: return
        if (current.files.isEmpty()) return
        // Huruf besar kecil disamakan: penyimpanan bersama di Android tidak membedakannya.
        val taken = mutableSetOf<String>()
        val date = today()
        val jobs = current.files.map { file ->
            val title = file.displayName.substringBeforeLast('.').ifBlank { file.displayName }
            val base = FileNamePattern.apply(pattern, title, preset = "", date = date)
            var name = "$base.${settings.codec.extension}"
            var number = 2
            while (!taken.add(name.lowercase())) name = "$base (${number++}).${settings.codec.extension}"
            ExportJob(
                source = JobSource.External(file.uri, file.displayName),
                settings = settings,
                target = JobTarget.Folder(folder, name),
                metadata = AudioMetadata(title, artist, album),
            )
        }
        if (startExport(jobs)) batch = current.files
    }

    /** Dipanggil saat laporan ditutup: yang sudah tersimpan keluar dari daftar, sisanya bisa dicoba lagi. */
    fun finished(results: List<JobResult>) {
        val saved = batch.zip(results).filter { (_, result) -> result.failure == null }.map { it.first.uri }.toSet()
        batch = emptyList()
        mutableState.update { current ->
            current.copy(files = current.files.filterNot { it.uri in saved }, limitHit = false)
        }
    }

    companion object {
        /** Sama dengan batas berkas dari menu Bagikan; URI-nya ikut dikirim ke service dalam satu intent. */
        const val MAX_FILES = 100
    }
}
