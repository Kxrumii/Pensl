package id.voca.audio.ui.convert

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import id.voca.audio.core.audio.importer.SharedFiles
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
    val rejectedFiles: Int = 0,
    val filesNeedingAccess: Set<String> = emptySet(),
    val folderNeedsAccess: Boolean = false,
) {
    val canStart: Boolean get() = files.isNotEmpty() && folder != null && filesNeedingAccess.isEmpty() && !folderNeedsAccess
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
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow(restoreSelection())
    val state: StateFlow<ConvertState> = mutableState.asStateFlow()

    /** Berkas antrean yang sedang atau terakhir dijalankan, urutannya sama dengan hasilnya. */
    private var batch = emptyList<ConvertFile>()

    fun add(files: List<ConvertFile>) = updateSelection { current ->
        val proposed = files.distinctBy { it.uri }
        val accepted = proposed.filter { it.uri.length <= MAX_URI_LENGTH }
        val all = (current.files + accepted).distinctBy { it.uri }
        val selected = all.take(MAX_FILES)
        current.copy(
            files = selected.map { it.copy(displayName = it.displayName.take(MAX_NAME_LENGTH)) },
            limitHit = all.size > MAX_FILES,
            rejectedFiles = proposed.size - accepted.size + all.size - selected.size,
            filesNeedingAccess = current.filesNeedingAccess - accepted.map { it.uri }.toSet(),
        )
    }

    fun remove(uri: String) = updateSelection { current ->
        current.copy(
            files = current.files.filterNot { it.uri == uri },
            limitHit = false,
            rejectedFiles = 0,
            filesNeedingAccess = current.filesNeedingAccess - uri,
        )
    }

    fun clearFiles() = updateSelection { current ->
        current.copy(
            files = emptyList(),
            limitHit = false,
            rejectedFiles = 0,
            filesNeedingAccess = emptySet(),
        )
    }

    fun setFolder(uri: String) = updateSelection {
        val bounded = uri.takeIf { it.length <= MAX_URI_LENGTH }
        it.copy(folder = bounded, folderNeedsAccess = bounded == null)
    }

    /** Izin dokumen bisa hilang walau URI dan nama masih ada di state. */
    fun checkRestoredAccess(readableFiles: Set<String>, writableFolder: String?) = updateSelection {
        it.copy(
            filesNeedingAccess = it.filesNeedingAccess - readableFiles,
            folderNeedsAccess = it.folderNeedsAccess && (writableFolder == null || writableFolder != it.folder),
        )
    }

    private fun restoreSelection(): ConvertState {
        val files = savedState.get<ArrayList<String>>(SAVED_FILES).orEmpty().chunked(2)
            .filter { it.size == 2 && it[0].length <= MAX_URI_LENGTH }
            .take(MAX_FILES)
            .map { ConvertFile(it[0], it[1].take(MAX_NAME_LENGTH)) }
        val folder = savedState.get<String>(SAVED_FOLDER)?.takeIf { it.length <= MAX_URI_LENGTH }
        return ConvertState(
            files = files,
            folder = folder,
            filesNeedingAccess = files.map { it.uri }.toSet(),
            folderNeedsAccess = folder != null,
        )
    }

    private fun updateSelection(update: (ConvertState) -> ConvertState) {
        val selection = update(mutableState.value)
        savedState[SAVED_FILES] = ArrayList(selection.files.flatMap { listOf(it.uri, it.displayName) })
        savedState[SAVED_FOLDER] = selection.folder
        mutableState.value = selection
    }

    fun start(settings: ExportSettings, pattern: String, artist: String, album: String) {
        val current = state.value
        if (!current.canStart) return
        val folder = current.folder ?: return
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
        updateSelection { current ->
            current.copy(
                files = current.files.filterNot { it.uri in saved },
                limitHit = false,
                rejectedFiles = 0,
                filesNeedingAccess = current.filesNeedingAccess - saved,
            )
        }
    }

    companion object {
        const val MAX_FILES = SharedFiles.MAX_FILES

        // Maksimal sekitar 256 KiB untuk URI dan nama di Bundle, termasuk 100 berkas.
        internal const val MAX_URI_LENGTH = 1_024
        private const val MAX_NAME_LENGTH = 256
        private const val SAVED_FILES = "convertFiles"
        private const val SAVED_FOLDER = "convertFolder"
    }
}
