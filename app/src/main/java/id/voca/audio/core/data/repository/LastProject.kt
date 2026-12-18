package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.ProjectEntity

/**
 * Project yang ditawarkan di kartu "Lanjutkan": project dari sesi latihan terbaru yang masih punya
 * project, atau project yang paling baru diubah bila belum pernah berlatih. Bila project dari sesi
 * terbaru sudah dihapus, [lastTrained] kosong dan kartu jatuh ke [lastEdited].
 */
fun pickLastProject(lastTrained: ProjectEntity?, lastEdited: ProjectEntity?): ProjectEntity? =
    lastTrained ?: lastEdited
