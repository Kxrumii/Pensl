package id.voca.audio.core.audio.export

import id.voca.audio.core.text.UiText

sealed interface JobSource {
    /** Project di Library: dirender dengan grafnya. */
    data class Project(val id: Long, val snapshot: String? = null) : JobSource

    /** Berkas audio atau video dari luar: hanya diubah formatnya. */
    data class External(val uri: String, val displayName: String) : JobSource
}

sealed interface JobTarget {
    /** Dokumen yang sudah dibuat lewat pemilih berkas. */
    data class Document(val uri: String) : JobTarget

    /** Berkas baru di folder pilihan pengguna. */
    data class Folder(val treeUri: String, val fileName: String) : JobTarget
}

data class ExportJob(
    val source: JobSource,
    val settings: ExportSettings,
    val target: JobTarget,
    val metadata: AudioMetadata,
) {
    /** Nama yang dipakai di progres dan laporan. */
    val label: String get() = (source as? JobSource.External)?.displayName ?: metadata.title

    val projectId: Long? get() = (source as? JobSource.Project)?.id
}

/** @property failure `null` = berhasil */
data class JobResult(val name: String, val failure: UiText?, val projectId: Long? = null)
