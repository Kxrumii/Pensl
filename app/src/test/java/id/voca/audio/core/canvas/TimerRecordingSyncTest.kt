package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.PageToolEntity
import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerRecordingSyncTest {
    private fun tool(
        id: Long,
        type: ToolType = ToolType.TIMER,
        linkedTo: Long? = null,
        follows: Boolean = true,
    ) = PageToolEntity(
        id = id,
        pageId = 1,
        type = type.name,
        slotIndex = id.toInt(),
        linkedTimerToolId = linkedTo,
        timerStartsWithRecording = follows,
        createdAt = 0,
        updatedAt = 0,
    )

    @Test
    fun followedSourcesSkipsLinkedOptedOutAndNonTimerTools() {
        val tools = listOf(
            tool(1),
            tool(2, follows = false),
            tool(3, linkedTo = 1),
            tool(4, type = ToolType.TEXT),
        )
        assertEquals(setOf(1L), TimerRecordingSync.followedSources(tools))
    }

    @Test
    fun startedResetsAndStartsOnlyFollowedTimers() {
        val finishedBefore = TimerState.create(TimerMode.STOPWATCH, 0).start(0).pause(5_000)
        val other = TimerState.create(TimerMode.COUNTDOWN, 60)
        val next = TimerRecordingSync.apply(mapOf(1L to finishedBefore, 2L to other), setOf(1L), RecordingEvent.STARTED, 10_000)
        assertTrue(next.getValue(1L).isRunning)
        assertEquals(0L, next.getValue(1L).elapsedMs(10_000))
        assertFalse(next.getValue(2L).isRunning)
    }

    @Test
    fun pauseResumeAndStopKeepElapsedTime() {
        val start = TimerRecordingSync.apply(mapOf(1L to TimerState.create(TimerMode.STOPWATCH, 0)), setOf(1L), RecordingEvent.STARTED, 0)
        val paused = TimerRecordingSync.apply(start, setOf(1L), RecordingEvent.PAUSED, 4_000)
        assertFalse(paused.getValue(1L).isRunning)
        assertEquals(4_000L, paused.getValue(1L).elapsedMs(9_000))
        val resumed = TimerRecordingSync.apply(paused, setOf(1L), RecordingEvent.RESUMED, 10_000)
        assertTrue(resumed.getValue(1L).isRunning)
        val stopped = TimerRecordingSync.apply(resumed, setOf(1L), RecordingEvent.STOPPED, 13_000)
        assertFalse(stopped.getValue(1L).isRunning)
        assertEquals(7_000L, stopped.getValue(1L).elapsedMs(99_000))
    }

    @Test
    fun countdownRestartsFromTargetOnNewTake() {
        val target = TimerState.create(TimerMode.COUNTDOWN, 30)
        val first = TimerRecordingSync.apply(mapOf(1L to target), setOf(1L), RecordingEvent.STARTED, 0)
        val finished = TimerRecordingSync.apply(first, setOf(1L), RecordingEvent.STOPPED, 35_000)
        val second = TimerRecordingSync.apply(finished, setOf(1L), RecordingEvent.STARTED, 100_000)
        assertTrue(second.getValue(1L).isRunning)
        assertEquals(30_000L, second.getValue(1L).displayMs(100_000))
    }

    @Test
    fun noFollowedTimersLeavesStatesUntouched() {
        val states = mapOf(1L to TimerState.create(TimerMode.STOPWATCH, 0))
        assertEquals(states, TimerRecordingSync.apply(states, emptySet(), RecordingEvent.STARTED, 0))
    }
}
