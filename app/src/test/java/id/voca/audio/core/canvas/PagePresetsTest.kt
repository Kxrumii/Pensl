package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PagePresetsTest {
    @Test
    fun hasTheFourBuiltInPresetsWithUniqueCodes() {
        assertEquals(
            listOf("PRESENTATION", "VOICE_ACTING", "SINGING", "QUICK"),
            PagePresets.all.map { it.code },
        )
        assertEquals(PagePresets.all.size, PagePresets.all.map { it.code }.toSet().size)
        assertNotNull(PagePresets.byCode(PagePresets.QUICK))
        assertNull(PagePresets.byCode("TIDAK_ADA"))
    }

    @Test
    fun everyToolUsesAnAllowedSizeForItsType() {
        for (preset in PagePresets.all) {
            for (tool in preset.tools) {
                assertTrue(
                    "${preset.code}: ${tool.type} tidak boleh ${tool.size}",
                    tool.size in ToolRegistry.spec(tool.type).allowedSizes,
                )
            }
        }
    }

    @Test
    fun presetsFitTheGridWithoutOverlapInBothOrientations() {
        for (preset in PagePresets.all) {
            for (columns in listOf(CanvasGridLayout.COLUMNS_PORTRAIT, CanvasGridLayout.COLUMNS_LANDSCAPE)) {
                val result = CanvasGridLayout.place(preset.tools.map { it.size }, columns)
                val cells = HashSet<Pair<Int, Int>>()
                for (p in result.placements) {
                    for (dr in 0 until p.rowSpan) for (dc in 0 until p.columnSpan) {
                        assertTrue("${preset.code} tumpang tindih", cells.add((p.row + dr) to (p.column + dc)))
                    }
                }
            }
        }
    }

    @Test
    fun timerTargetsAreOnlySetForCountdownAndMatchProjectDefaults() {
        for (preset in PagePresets.all) {
            for (tool in preset.tools.filter { it.type == ToolType.TIMER }) {
                if (tool.timerMode == TimerMode.STOPWATCH) assertEquals(0, tool.timerTargetSec)
            }
            assertTrue(preset.defaultTargetSec > 0)
        }
        val presentation = PagePresets.byCode(PagePresets.PRESENTATION)!!
        assertEquals(presentation.defaultTargetSec, presentation.tools.first { it.type == ToolType.TIMER }.timerTargetSec)
    }

    @Test
    fun noPresetHasMoreThanOneUnlinkedTimerlessMonitoringDuplicates() {
        for (preset in PagePresets.all) {
            assertTrue(preset.tools.count { it.type == ToolType.MONITORING } <= 1)
            assertTrue(preset.tools.isNotEmpty())
        }
    }
}
