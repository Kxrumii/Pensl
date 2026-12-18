package id.voca.audio.core.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PageOrderingTest {
    private val items = listOf(10L, 20L, 30L, 40L)

    @Test
    fun movesDownAndUp() {
        assertEquals(listOf(20L, 10L, 30L, 40L), PageOrdering.move(items, 10L, 1))
        assertEquals(listOf(10L, 20L, 40L, 30L), PageOrdering.move(items, 40L, -1))
    }

    @Test
    fun clampsAtEdgesAndKeepsListWhenNothingChanges() {
        assertSame(items, PageOrdering.move(items, 10L, -1))
        assertSame(items, PageOrdering.move(items, 40L, 1))
        assertSame(items, PageOrdering.move(items, 99L, 1))
        assertSame(items, PageOrdering.move(items, 20L, 0))
        assertEquals(listOf(20L, 30L, 40L, 10L), PageOrdering.move(items, 10L, 10))
    }

    @Test
    fun nextPositionAppendsAfterHighest() {
        assertEquals(0, PageOrdering.nextPosition(emptyList()))
        assertEquals(5, PageOrdering.nextPosition(listOf(0, 4, 2)))
        assertEquals(3, PageOrdering.displayNumber(2))
    }
}
