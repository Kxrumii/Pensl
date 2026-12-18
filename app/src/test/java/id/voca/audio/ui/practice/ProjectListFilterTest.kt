package id.voca.audio.ui.practice

import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ProjectUsage
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectListFilterTest {
    private fun project(id: Long, title: String = "P$id", description: String = "", updatedAt: Long = id) =
        ProjectEntity(id = id, presetId = null, title = title, description = description, targetDurationSec = 60, createdAt = 1, updatedAt = updatedAt)

    private fun usage(vararg pairs: Pair<Long, Long>) =
        pairs.associate { (id, last) -> id to ProjectUsage(projectId = id, sessionCount = 1, lastStartedAt = last) }

    private val projects = listOf(project(1), project(2), project(3), project(4))

    @Test
    fun allKeepsEveryProjectWithTrainedFirstThenByEditTime() {
        val result = filterProjects(projects, usage(2L to 100L, 4L to 300L), ProjectFilter.ALL, "")
        assertEquals(listOf(4L, 2L, 3L, 1L), result.map { it.id })
    }

    @Test
    fun trainedAndUntrainedSplitTheList() {
        val u = usage(2L to 100L, 4L to 300L)
        assertEquals(listOf(4L, 2L), filterProjects(projects, u, ProjectFilter.TRAINED, "").map { it.id })
        assertEquals(listOf(3L, 1L), filterProjects(projects, u, ProjectFilter.UNTRAINED, "").map { it.id })
    }

    @Test
    fun queryMatchesTitleAndDescriptionIgnoringCase() {
        val list = listOf(
            project(1, title = "Sidang skripsi"),
            project(2, title = "Podcast", description = "Naskah SIDANG cadangan"),
            project(3, title = "Lagu"),
        )
        assertEquals(listOf(2L, 1L), filterProjects(list, emptyMap(), ProjectFilter.ALL, "  sidang ").map { it.id })
    }

    @Test
    fun filterAndQueryCombine() {
        val list = listOf(project(1, title = "Sidang A"), project(2, title = "Sidang B"))
        val result = filterProjects(list, usage(2L to 10L), ProjectFilter.UNTRAINED, "sidang")
        assertEquals(listOf(1L), result.map { it.id })
    }

    @Test
    fun emptyUsageFallsBackToEditTimeThenId() {
        val list = listOf(project(1, updatedAt = 5), project(2, updatedAt = 5), project(3, updatedAt = 9))
        assertEquals(listOf(3L, 2L, 1L), filterProjects(list, emptyMap(), ProjectFilter.ALL, "").map { it.id })
    }
}
