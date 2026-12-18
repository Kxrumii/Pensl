package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.ProjectEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastProjectTest {
    private fun project(id: Long) = ProjectEntity(id = id, presetId = null, title = "P$id", targetDurationSec = 60, createdAt = 1, updatedAt = 1)

    @Test
    fun noProjectsMeansNoCard() {
        assertNull(pickLastProject(null, null))
    }

    @Test
    fun neverTrainedFallsBackToMostRecentlyEditedProject() {
        assertEquals(3L, pickLastProject(null, project(3))?.id)
    }

    @Test
    fun trainedProjectWinsOverMoreRecentlyEditedOne() {
        assertEquals(1L, pickLastProject(project(1), project(3))?.id)
    }
}
