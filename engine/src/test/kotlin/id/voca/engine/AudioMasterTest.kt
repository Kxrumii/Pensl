package id.voca.engine

import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioMasterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private data class Call(val mono: Boolean, val gainDb: Double, val ceiling: Double?)

    private class FakeMaster(private val steps: Int = 3, private val onStep: () -> Unit = {}) : MasterBackend {
        val calls = mutableListOf<Call>()
        var closed = 0
        private var left = 0

        override fun open(input: File, output: File, mono: Boolean, gainDb: Double, ceilingDbtp: Double?): Long {
            calls += Call(mono, gainDb, ceilingDbtp)
            output.writeText("hasil")
            left = steps
            return 1L
        }

        override fun step(job: Long): Int {
            onStep()
            return if (--left > 0) 0 else 1
        }

        override fun progress(job: Long): Float = 0.5f

        override fun close(job: Long) {
            closed++
        }
    }

    private class Loudness(vararg values: Double) : AnalysisBackend {
        private val queue = ArrayDeque(values.toList())
        val truePeakAsked = mutableListOf<Boolean>()
        override fun analyze(file: File, monoMode: Boolean, startFrame: Long, endFrame: Long, truePeak: Boolean): AnalysisResult {
            truePeakAsked += truePeak
            val lufs = queue.removeFirst()
            return AnalysisResult(lufs, -6.0, -90.0, -80.0, 48_000, -5.5)
        }

        override fun lastError(): String = ""
    }

    private fun process(master: MasterBackend, analysis: AnalysisBackend, target: Double?, ceiling: Double? = -1.0) =
        runBlocking {
            AudioMaster.processWith(
                master, analysis, folder.newFile("in.wav"), File(folder.root, "out.wav"),
                mono = false, targetLufs = target, ceilingDbtp = ceiling,
            )
        }

    @Test
    fun gain_reaches_target() {
        val master = FakeMaster()
        val analysis = Loudness(-26.0, -16.1)
        val result = process(master, analysis, target = -16.0)
        assertEquals(listOf(true, true), analysis.truePeakAsked)
        assertEquals(listOf(Call(false, 10.0, -1.0)), master.calls)
        assertEquals(-16.1, result.lufs, 1e-9)
        assertEquals(-5.5, result.truePeakDb, 1e-9)
        assertEquals(1, master.closed)
    }

    @Test
    fun second_pass_when_limiter_lowers_loudness() {
        val master = FakeMaster()
        process(master, Loudness(-26.0, -16.8, -16.0), target = -16.0)
        assertEquals(2, master.calls.size)
        assertEquals(10.8, master.calls[1].gainDb, 1e-9)
        assertEquals(2, master.closed)
    }

    @Test
    fun silence_gets_no_gain() {
        val master = FakeMaster()
        val result = process(master, Loudness(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY), target = -14.0)
        assertEquals(listOf(Call(false, 0.0, -1.0)), master.calls)
        assertTrue(result.lufs.isInfinite())
        assertTrue(File(folder.root, "out.wav").exists())
    }

    @Test
    fun gain_clamped() {
        val master = FakeMaster()
        process(master, Loudness(-60.0, -36.0), target = -16.0)
        assertEquals(1, master.calls.size)
        assertEquals(24.0, master.calls[0].gainDb, 1e-9)
    }

    @Test
    fun without_target_only_limits() {
        val master = FakeMaster()
        process(master, Loudness(-26.0, -26.0), target = null, ceiling = null)
        assertEquals(0.0, master.calls.single().gainDb, 1e-9)
        assertNull(master.calls.single().ceiling)
    }

    @Test
    fun cancel_removes_partial_output() = runBlocking {
        val input = folder.newFile("in.wav")
        val output = File(folder.root, "out.wav")
        var cancel: () -> Unit = {}
        val master = FakeMaster(steps = 100) { cancel() }
        var thrown = false
        coroutineScope {
            val job = launch {
                try {
                    AudioMaster.processWith(master, Loudness(-26.0), input, output, false, -16.0, -1.0)
                } catch (e: CancellationException) {
                    thrown = true
                    throw e
                }
            }
            cancel = { job.cancel() }
        }
        assertTrue(thrown)
        assertFalse(output.exists())
        assertEquals(1, master.closed)
    }
}
