package id.voca.audio.ui.home

import id.voca.audio.core.data.local.PracticeSessionEntity
import id.voca.audio.core.data.local.ProjectEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastProjectTest {
    private fun project(id: Long) = ProjectEntity(id = id, presetId = null, title = "P$id", targetDurationSec = 60, createdAt = 1, updatedAt = 1)
    private fun session(id: Long, projectId: Long?) = PracticeSessionEntity(id = id, projectId = projectId, startedAt = id)

    @Test
    fun noProjectsMeansNoCard() {
        assertNull(pickLastProject(emptyList(), emptyList()))
        assertNull(pickLastProject(emptyList(), listOf(session(1, 5))))
    }

    @Test
    fun neverTrainedFallsBackToMostRecentlyEditedProject() {
        assertEquals(3L, pickLastProject(listOf(project(3), project(2)), emptyList())?.id)
    }

    @Test
    fun usesTheProjectOfTheLatestSession() {
        val projects = listOf(project(3), project(2), project(1))
        val sessions = listOf(session(9, 1), session(8, 2)) // terbaru dulu
        assertEquals(1L, pickLastProject(projects, sessions)?.id)
    }

    @Test
    fun skipsSessionsWithoutProjectAndDeletedProjects() {
        val projects = listOf(project(3), project(2))
        // Sesi terbaru tanpa project, berikutnya milik project 7 yang sudah terhapus.
        val sessions = listOf(session(9, null), session(8, 7))
        assertEquals(3L, pickLastProject(projects, sessions)?.id)
    }
}
