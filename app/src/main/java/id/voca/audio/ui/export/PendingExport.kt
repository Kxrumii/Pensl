package id.voca.audio.ui.export

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import id.voca.audio.core.audio.export.AudioMetadata
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.JobSource
import id.voca.audio.core.audio.export.JobTarget
import id.voca.audio.core.settings.decodeExportSettings
import id.voca.audio.core.settings.encode

/**
 * Pilihan saat pemilih berkas dibuka. Disimpan bersama layarnya, karena proses bisa dimatikan sistem sebelum
 * pengguna selesai memilih, dan isian form sesudah dibuat ulang masih bawaan.
 */
data class PendingExport(val settings: ExportSettings, val metadata: AudioMetadata, val snapshot: String? = null) {
    fun job(projectId: Long, uri: String) =
        ExportJob(JobSource.Project(projectId, snapshot), settings, JobTarget.Document(uri), metadata)

    companion object {
        val Saver: Saver<PendingExport?, Any> = listSaver<PendingExport?, String>(
            save = { pending ->
                if (pending == null) {
                    emptyList()
                } else {
                    val tags = pending.metadata
                    listOf(pending.settings.encode(), tags.title, tags.artist, tags.album, pending.snapshot.orEmpty())
                }
            },
            restore = { fields ->
                decodeExportSettings(fields[0])?.let { PendingExport(it, AudioMetadata(fields[1], fields[2], fields[3]), fields.getOrNull(4)?.ifEmpty { null }) }
            },
        )
    }
}
