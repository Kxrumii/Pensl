package id.voca.audio.ui.practice

import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ProjectUsage

enum class ProjectFilter { ALL, TRAINED, UNTRAINED }

/**
 * Menyaring dan mengurutkan project untuk daftar Latihan. Project yang pernah dilatih tampil
 * lebih dulu, yang terbaru dilatih paling atas, lalu sisanya berdasarkan waktu diubah.
 * [query] mencocokkan judul dan deskripsi tanpa membedakan huruf besar kecil.
 */
fun filterProjects(
    projects: List<ProjectEntity>,
    usage: Map<Long, ProjectUsage>,
    filter: ProjectFilter,
    query: String,
): List<ProjectEntity> {
    val needle = query.trim()
    return projects
        .filter { project ->
            when (filter) {
                ProjectFilter.ALL -> true
                ProjectFilter.TRAINED -> usage.containsKey(project.id)
                ProjectFilter.UNTRAINED -> !usage.containsKey(project.id)
            }
        }
        .filter { project ->
            needle.isEmpty() ||
                project.title.contains(needle, ignoreCase = true) ||
                project.description.contains(needle, ignoreCase = true)
        }
        .sortedWith(
            compareByDescending<ProjectEntity> { usage[it.id]?.lastStartedAt ?: Long.MIN_VALUE }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id },
        )
}
