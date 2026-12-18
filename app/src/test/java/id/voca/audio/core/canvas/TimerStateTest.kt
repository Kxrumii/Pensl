package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerStateTest {
    private fun countdown(sec: Int) = TimerState.create(TimerMode.COUNTDOWN, sec)
    private fun stopwatch() = TimerState.create(TimerMode.STOPWATCH, 0)

    @Test
    fun countdownRunsDownAndStopsAtZero() {
        val t = countdown(60).start(1_000)
        assertEquals(60_000, t.displayMs(1_000))
        assertEquals(45_000, t.displayMs(16_000))
        assertFalse(t.isFinished(60_999))
        assertTrue(t.isFinished(61_000))
        assertEquals(0, t.displayMs(500_000)) // tidak negatif
    }

    @Test
    fun pauseKeepsElapsedAndResumeContinues() {
        val running = countdown(100).start(0)
        val paused = running.pause(30_000)
        assertFalse(paused.isRunning)
        assertEquals(30_000, paused.elapsedMs(999_999)) // diam saat dijeda
        val resumed = paused.start(100_000)
        assertEquals(40_000, resumed.elapsedMs(110_000))
    }

    @Test
    fun startingFinishedOrRunningTimerChangesNothing() {
        val running = countdown(10).start(0)
        assertSame(running, running.start(5_000))
        val finished = countdown(10).start(0).pause(10_000)
        assertSame(finished, finished.start(20_000))
        val idle = countdown(10)
        assertSame(idle, idle.pause(5_000))
    }

    @Test
    fun resetClearsElapsedAndAlarmFlag() {
        val t = countdown(10).start(0).pause(12_000).markAlarmed()
        assertTrue(t.alarmed)
        val r = t.reset()
        assertEquals(0, r.elapsedMs(50_000))
        assertFalse(r.alarmed)
        assertFalse(r.isRunning)
    }

    @Test
    fun stopwatchCountsUpAndNeverFinishes() {
        val t = stopwatch().start(1_000)
        assertEquals(90_000, t.displayMs(91_000))
        assertFalse(t.isFinished(Long.MAX_VALUE / 2))
    }

    @Test
    fun countdownWithoutTargetNeverFinishes() {
        assertFalse(countdown(0).start(0).isFinished(1_000_000))
    }

    @Test
    fun clockGoingBackwardsDoesNotProduceNegativeTime() {
        val t = countdown(60).start(10_000)
        assertEquals(0, t.elapsedMs(5_000))
        assertEquals(60_000, t.displayMs(5_000))
    }

    @Test
    fun formatsMinutesAndHours() {
        assertEquals("1:00", formatTimerMs(60_000))
        assertEquals("0:01", formatTimerMs(1))   // dibulatkan ke atas supaya 0:00 hanya saat benar-benar habis
        assertEquals("0:00", formatTimerMs(0))
        assertEquals("1:01:05", formatElapsedMs(3_665_000))
        assertEquals("0:59", formatElapsedMs(59_999))
    }

    @Test
    fun takeNumberingStartsAtOne() {
        assertEquals(1, TakeNumbering.next(0))
        assertEquals(4, TakeNumbering.next(3))
        assertEquals(1, TakeNumbering.next(-2))
    }
}
