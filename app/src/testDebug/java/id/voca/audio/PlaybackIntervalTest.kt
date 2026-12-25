package id.voca.audio

import id.voca.engine.EngineStats
import org.junit.Assert.*
import org.junit.Test

class PlaybackIntervalTest {
    private val start = EngineStats(100, 100.0, 200.0, 0, 0, 48000, 192, 384, 0, 0.0, 0, 0, 0, 0, 0, 0, true, false)
    private val next = start.copy(callbacks = 200)

    @Test fun checksEachInterval() {
        assertNull(playbackFault(start, next))
        assertNotNull(playbackFault(next, next))
        assertNotNull(playbackFault(next, start))
    }

    @Test fun slowIntervalCannotHideBehindEarlierCallbacks() {
        // 100 awal @ 100 us dan 100 berikutnya @ 2800 us menghasilkan rerata kumulatif 1450 us.
        assertTrue(overBudget(start, next.copy(avgMicros = 1450.0)))
        assertFalse(overBudget(start, next.copy(avgMicros = 1449.0)))
    }

    @Test fun shortSpikeIsReportedSeparatelyFromWholeRunAverage() {
        val spike = next.copy(avgMicros = 1500.0)
        val end = next.copy(callbacks = 400, avgMicros = 900.0)
        assertTrue(overBudget(start, spike))
        assertNull(playbackFault(start, spike))
        assertFalse(overBudget(start, end))
        assertTrue(overBudget(start, end.copy(avgMicros = 2125.0)))
    }

    @Test fun rejectsBadStreamOrTiming() {
        listOf(next.copy(sampleRate = 0), next.copy(framesPerBurst = 0), next.copy(avgMicros = Double.NaN),
            next.copy(avgMicros = -1.0), next.copy(sampleRate = 44100), next.copy(xruns = 1), next.copy(underrunFrames = 1),
            next.copy(running = false), next.copy(reopenCount = 1)).forEach {
            assertNotNull(playbackFault(start, it))
        }
    }
}
