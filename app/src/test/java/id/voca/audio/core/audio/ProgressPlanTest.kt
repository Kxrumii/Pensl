package id.voca.audio.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressPlanTest {
    private fun collect(withNr: Boolean, drive: (ProgressPlan) -> Unit): List<ProcessingProgress> {
        val seen = ArrayList<ProcessingProgress>()
        drive(ProgressPlan(withNr) { seen += it })
        return seen
    }

    @Test
    fun fullRunWithNoiseReductionNeverGoesBackwardsAndEndsAtOne() {
        val seen = collect(withNr = true) { plan ->
            plan.report(0, 0f); plan.report(0, 1f)
            plan.report(1, 0.5f); plan.skip(1)
            plan.report(2, 0.5f); plan.skip(2)
            plan.report(3, 0.25f); plan.report(3, 1f)
        }
        val fractions = seen.map { it.fraction!! }
        assertTrue(fractions.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(1f, fractions.last(), 1e-4f)
        assertEquals(ProcessingStage.DSP, seen.last().stage)
    }

    @Test
    fun dspOnlyPlanGivesMostWeightToDsp() {
        val seen = collect(withNr = false) { plan ->
            plan.skip(0)
            plan.report(3, 0.5f)
        }
        assertEquals(0.08f + 0.92f * 0.5f, seen.last().fraction!!, 1e-4f)
    }

    @Test
    fun lowerReportsAreDroppedSoTheBarNeverShrinks() {
        val seen = collect(withNr = true) { plan ->
            plan.report(1, 1f)
            plan.report(0, 0.5f)
        }
        assertEquals(1, seen.size)
    }

    @Test
    fun skippedSegmentsMoveTheBarForward() {
        val seen = collect(withNr = true) { plan ->
            plan.skip(0)
            plan.skip(1)
        }
        assertEquals(0.04f + 0.46f, seen.last().fraction!!, 1e-4f)
    }
}
