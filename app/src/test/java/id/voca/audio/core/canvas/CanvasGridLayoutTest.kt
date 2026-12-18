package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasGridLayoutTest {
    @Test
    fun emptyPageHasNoRows() {
        val result = CanvasGridLayout.place(emptyList(), 2)
        assertTrue(result.placements.isEmpty())
        assertEquals(0, result.rowCount)
    }

    @Test
    fun smallToolsShareARowInPortrait() {
        val r = CanvasGridLayout.place(listOf(ToolSize.S, ToolSize.S, ToolSize.S), 2)
        assertEquals(GridPlacement(0, 0, 0, 1, 1), r.placements[0])
        assertEquals(GridPlacement(1, 0, 1, 1, 1), r.placements[1])
        assertEquals(GridPlacement(2, 1, 0, 1, 1), r.placements[2])
        assertEquals(2, r.rowCount)
    }

    @Test
    fun mediumTakesFullRowInPortraitAndHalfInLandscape() {
        val portrait = CanvasGridLayout.place(listOf(ToolSize.M, ToolSize.M), 2)
        assertEquals(1, portrait.placements[1].row)
        val landscape = CanvasGridLayout.place(listOf(ToolSize.M, ToolSize.M), 4)
        assertEquals(0, landscape.placements[1].row)
        assertEquals(2, landscape.placements[1].column)
    }

    @Test
    fun largeToolLeavesGapThatLaterSmallToolFills() {
        // Dua kolom: S di (0,0); L (2 kolom) tidak muat di baris 0 sehingga turun ke baris 1.
        val r = CanvasGridLayout.place(listOf(ToolSize.S, ToolSize.L, ToolSize.S), 2)
        assertEquals(GridPlacement(1, 1, 0, 2, 2), r.placements[1])
        // S berikutnya mengisi sel kosong di sebelah S pertama.
        assertEquals(GridPlacement(2, 0, 1, 1, 1), r.placements[2])
        assertEquals(3, r.rowCount)
    }

    @Test
    fun fullSpansAllColumnsAndFourRows() {
        val r = CanvasGridLayout.place(listOf(ToolSize.FULL), 4)
        assertEquals(GridPlacement(0, 0, 0, 4, 4), r.placements[0])
        assertEquals(4, r.rowCount)
    }

    @Test
    fun noPlacementsOverlapForMixedSizes() {
        val sizes = listOf(ToolSize.S, ToolSize.M, ToolSize.L, ToolSize.S, ToolSize.FULL, ToolSize.M, ToolSize.S)
        for (columns in listOf(2, 4)) {
            val r = CanvasGridLayout.place(sizes, columns)
            val cells = HashSet<Pair<Int, Int>>()
            for (p in r.placements) {
                assertTrue(p.column + p.columnSpan <= columns)
                for (dr in 0 until p.rowSpan) for (dc in 0 until p.columnSpan) {
                    assertTrue("sel tumpang tindih", cells.add((p.row + dr) to (p.column + dc)))
                }
            }
        }
    }

    @Test
    fun registryCoversEveryToolTypeAndDefaultSizeIsAllowed() {
        for (type in ToolType.entries) {
            val spec = ToolRegistry.spec(type)
            assertTrue(spec.defaultSize in spec.allowedSizes)
        }
        assertEquals(ToolType.entries.size, ToolRegistry.all.size)
    }

    @Test
    fun unknownOrDisallowedSizeFallsBackToDefault() {
        assertEquals(ToolSize.M, ToolRegistry.sanitizeSize(ToolType.TIMER, "NGAWUR"))
        // Timer tidak boleh FULL.
        assertEquals(ToolSize.M, ToolRegistry.sanitizeSize(ToolType.TIMER, "FULL"))
        assertEquals(ToolSize.FULL, ToolRegistry.sanitizeSize(ToolType.TEXT, "FULL"))
        assertNull(ToolRegistry.spec("TIDAK_ADA"))
        assertNotNull(ToolRegistry.spec("PDF"))
    }
}
