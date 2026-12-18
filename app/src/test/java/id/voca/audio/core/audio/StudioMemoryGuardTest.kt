package id.voca.audio.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioMemoryGuardTest {
    private val rate = 48_000
    private val mb = 1024L * 1024L

    private fun samplesFor(minutes: Int): Long = minutes * 60L * rate

    @Test
    fun shortRecordingPassesOnSmallHeap() {
        val verdict = StudioMemoryGuard.check(samplesFor(1), rate, maxMemoryBytes = 256 * mb)
        assertTrue(verdict is StudioMemoryGuard.Verdict.Ok)
    }

    @Test
    fun longRecordingIsRejectedOnSmallHeapWithUsableLimit() {
        val verdict = StudioMemoryGuard.check(samplesFor(20), rate, maxMemoryBytes = 256 * mb)
        verdict as StudioMemoryGuard.Verdict.TooLong
        assertTrue(verdict.maxDurationMs > 0L)
        assertTrue(verdict.maxDurationMs < samplesFor(20) * 1000L / rate)
        assertEquals(samplesFor(20) * 1000L / rate, verdict.actualDurationMs)
    }

    @Test
    fun limitScalesWithHeapSize() {
        val small = StudioMemoryGuard.maxSafeSamples(256 * mb)
        val large = StudioMemoryGuard.maxSafeSamples(512 * mb)
        assertTrue(kotlin.math.abs(large - small * 2) <= small / 100)
    }

    @Test
    fun recordingAtTheLimitPassesAndOneSampleOverFails() {
        val limit = StudioMemoryGuard.maxSafeSamples(256 * mb)
        assertTrue(StudioMemoryGuard.check(limit, rate, 256 * mb) is StudioMemoryGuard.Verdict.Ok)
        assertTrue(StudioMemoryGuard.check(limit + 1, rate, 256 * mb) is StudioMemoryGuard.Verdict.TooLong)
    }

    @Test
    fun sampleCountFromFileLengthSkipsHeaderAndFloorsToFrames() {
        assertEquals(0L, StudioMemoryGuard.sampleCountFromWavLength(40L))
        assertEquals(0L, StudioMemoryGuard.sampleCountFromWavLength(44L))
        assertEquals(1_000L, StudioMemoryGuard.sampleCountFromWavLength(44L + 2_000L))
        assertEquals(1_000L, StudioMemoryGuard.sampleCountFromWavLength(44L + 2_001L))
    }
}
