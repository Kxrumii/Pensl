package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.core.data.local.ToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyProjectMapperTest {
    private fun project(
        script: String = "",
        target: Int = 0,
        refType: ReferenceType = ReferenceType.NONE,
        refFile: String? = null,
    ) = ProjectEntity(
        id = 1, presetId = null, title = "P", scriptText = script, targetDurationSec = target,
        referenceType = refType.name, referenceFileName = refFile, referenceDisplayName = refFile?.let { "tampil-$it" },
        createdAt = 1, updatedAt = 1,
    )

    @Test
    fun emptyProjectHasNoTools() {
        assertTrue(LegacyProjectMapper.defaultTools(project()).isEmpty())
    }

    @Test
    fun fullProjectMapsTimerTextAndReferenceInOrder() {
        val tools = LegacyProjectMapper.defaultTools(project("Halo", 300, ReferenceType.PDF, "a.pdf"))
        assertEquals(listOf(ToolType.TIMER, ToolType.TEXT, ToolType.PDF), tools.map { it.type })
        assertEquals(listOf(0, 1, 2), tools.map { it.slotIndex })
        assertEquals(300, tools[0].timerTargetSec)
        assertEquals("Halo", tools[1].textContent)
        assertEquals("a.pdf", tools[2].mediaFileName)
        assertEquals("tampil-a.pdf", tools[2].mediaDisplayName)
    }

    @Test
    fun blankScriptVideoAndMissingFileAreSkipped() {
        assertTrue(LegacyProjectMapper.defaultTools(project("   ", 0)).isEmpty())
        assertTrue(LegacyProjectMapper.defaultTools(project(refType = ReferenceType.VIDEO, refFile = "v.mp4")).isEmpty())
        assertTrue(LegacyProjectMapper.defaultTools(project(refType = ReferenceType.IMAGE, refFile = null)).isEmpty())
    }

    @Test
    fun imageAndAudioReferencesMapToTheirTool() {
        assertEquals(
            ToolType.IMAGE,
            LegacyProjectMapper.defaultTools(project(refType = ReferenceType.IMAGE, refFile = "x.jpg")).single().type,
        )
        assertEquals(
            ToolType.AUDIO,
            LegacyProjectMapper.defaultTools(project(refType = ReferenceType.AUDIO, refFile = "x.m4a")).single().type,
        )
    }
}
