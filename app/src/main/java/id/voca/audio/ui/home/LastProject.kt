package id.voca.audio.ui.home

import id.voca.audio.core.data.local.PracticeSessionEntity
import id.voca.audio.core.data.local.ProjectEntity

/**
 * Project yang ditawarkan di kartu "Lanjutkan": project dari sesi terbaru yang masih punya project,
 * atau project yang paling baru diubah bila belum pernah berlatih. [projects] dan [sessions]
 * diurutkan dari yang terbaru, seperti yang dikembalikan DAO.
 */
fun pickLastProject(projects: List<ProjectEntity>, sessions: List<PracticeSessionEntity>): ProjectEntity? {
    val lastTrainedId = sessions.firstOrNull { it.projectId != null }?.projectId
    return projects.firstOrNull { it.id == lastTrainedId } ?: projects.firstOrNull()
}
