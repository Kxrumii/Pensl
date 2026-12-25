package id.voca.audio.core.audio.playback

import id.voca.engine.GraphSpec
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackControllerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val engine = FakeEngine()
    private val focus = FakeFocus()
    private val graph = GraphSpec(emptyList(), emptyList())

    private class FakeFocus : AudioFocusPort {
        var allow = true
        var held = false
        override fun request(): Boolean {
            held = allow
            return allow
        }
        override fun abandon() {
            held = false
        }
    }

    private class FakeEngine : EnginePort {
        val calls = mutableListOf<String>()
        var position = 0L
        var finished = false
        var tailFrames = 0
        override fun loadSource(file: java.io.File) { calls += "load ${file.name}" }
        var lastGraph: GraphSpec? = null
        override fun setGraph(spec: GraphSpec) { calls += "graph"; lastGraph = spec }
        override fun play() { calls += "play" }
        override fun pause() { calls += "pause" }
        override fun suspendOutput() { calls += "suspend" }
        override fun seek(frame: Long) {
            calls += "seek $frame"
            position = frame
            finished = false
        }
        override fun setNodeBypass(id: Int, bypass: Boolean): Boolean {
            calls += "node $id $bypass"
            return true
        }
        override fun setGlobalBypass(bypass: Boolean) { calls += "bypass $bypass" }
        override fun setLoop(start: Long, end: Long): Boolean {
            calls += "loop $start..$end"
            return true
        }
        override fun clearLoop(): Boolean {
            calls += "clearLoop"
            return true
        }
        override fun position() = EnginePosition(position, finished, tailFrames)
        override fun close() { calls += "close" }
    }

    /** Cache PCM mono palsu sepanjang [seconds]: hanya header yang dibaca pengendali. */
    private fun cache(seconds: Int = 10) = tmp.newFile().also { file ->
        id.voca.engine.PcmCache.write(file, FloatArray(48_000 * seconds))
    }

    private fun TestScope.controller() =
        PlaybackController(engine, focus, backgroundScope, StandardTestDispatcher(testScheduler))

    @Test
    fun failed_replacement_does_not_stop_playback_or_lose_the_old_source() = runTest {
        var fail = false
        val replacement = object : EnginePort by engine {
            override fun loadSource(file: java.io.File) { if (fail) error("unreadable") }
        }
        val controller = PlaybackController(FakeEngine(), focus, backgroundScope,
            StandardTestDispatcher(testScheduler), sourceFactory = { if (fail) replacement else engine })
        controller.load(cache(), graph)
        controller.play()
        fail = true
        assertTrue(runCatching { controller.load(cache(4), graph) }.isFailure)
        assertTrue(controller.state.value.playing)
        assertEquals(10000L, controller.state.value.durationMs)
        controller.pause()
    }

    @Test
    fun node_bypass_is_delivered_without_recompiling_the_graph() {
        val port = PendingPlayback(engine)
        val gain = id.voca.engine.NodeSpec(2, id.voca.engine.NodeType.GAIN)
        port.setGraph(GraphSpec(listOf(gain), emptyList()))
        port.play()
        port.setGraph(GraphSpec(listOf(gain.copy(bypass = true)), emptyList()))
        assertEquals(listOf("graph", "play", "node 2 true"), engine.calls)
    }

    @Test
    fun dragging_while_paused_cannot_exhaust_the_native_queue() {
        val port = PendingPlayback(engine)
        port.loadSource(cache())
        repeat(3000) {
            port.seek(it.toLong())
            port.setGlobalBypass(it % 2 != 0)
            port.setGraph(graph)
        }
        engine.calls.clear()
        port.play()
        assertEquals(listOf("graph", "seek 2999", "bypass true", "play"), engine.calls)
        port.seek(4100)
        assertEquals(4100L, engine.position)
    }

    @Test
    fun a_new_source_clears_deferred_seek_and_live_edits_are_folded_into_the_graph() {
        val port = PendingPlayback(engine)
        port.loadSource(cache())
        port.seek(100)
        port.loadSource(cache())
        val gain = id.voca.engine.NodeSpec(2, id.voca.engine.NodeType.GAIN)
        port.setGraph(GraphSpec(listOf(gain), emptyList()))
        repeat(3000) { assertTrue(port.setParam(2, 0, it / 1000f)) }
        port.play()
        assertEquals(0L, engine.position)
        assertEquals(2.999f, engine.lastGraph!!.nodes.single().params[0])
        assertEquals(0f, gain.params[0])
    }

    @Test
    fun play_requests_focus_and_is_refused_without_it() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        focus.allow = false

        controller.play()

        assertFalse(controller.state.value.playing)
        assertFalse("play" in engine.calls)

        focus.allow = true
        controller.play()

        assertTrue(controller.state.value.playing)
        assertTrue(focus.held)
    }

    @Test
    fun focus_loss_noisy_and_stop_all_pause() = runTest {
        val controller = controller()
        controller.load(cache(), graph)

        val events = listOf(
            controller::onFocusLost to listOf("pause"),
            controller::onNoisy to listOf("pause"),
            controller::onStop to listOf("pause", "suspend"),
        )
        events.forEach { (event, expected) ->
            controller.play()
            engine.calls.clear()

            event()

            assertEquals(expected, engine.calls)
            assertFalse(controller.state.value.playing)
            assertFalse(focus.held)
        }
    }

    @Test
    fun seek_maps_fraction_to_frames() = runTest {
        val controller = controller()
        controller.load(cache(seconds = 10), graph)

        controller.seek(0.25f)

        assertEquals("seek 120000", engine.calls.last())
        assertEquals(2_500L, controller.state.value.positionMs)
        assertEquals(10_000L, controller.state.value.durationMs)
    }

    @Test
    fun original_toggles_global_bypass() = runTest {
        val controller = controller()
        controller.load(cache(), graph)

        controller.setOriginal(true)
        controller.setOriginal(false)

        assertEquals(listOf("bypass true", "bypass false"), engine.calls.takeLast(2))
        assertFalse(controller.state.value.original)
    }

    @Test
    fun changing_graph_keeps_position() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        controller.seek(0.5f)
        engine.calls.clear()

        controller.setGraph(graph)

        assertEquals(listOf("graph"), engine.calls)
        assertEquals(5_000L, controller.state.value.positionMs)
    }

    @Test
    fun position_follows_the_engine_while_playing() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        controller.play()
        engine.position = 96_000L

        advanceTimeBy(100)
        runCurrent()

        assertEquals(2_000L, controller.state.value.positionMs)
    }

    @Test
    fun reaching_the_end_stops_and_play_starts_over() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        controller.play()
        engine.position = 480_000L
        engine.finished = true

        advanceTimeBy(100)
        runCurrent()

        assertFalse(controller.state.value.playing)
        assertFalse(focus.held)

        engine.calls.clear()
        controller.play()

        assertEquals(listOf("seek 0", "play"), engine.calls)
    }

    @Test
    fun close_is_idempotent() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        controller.play()

        controller.close()
        controller.close()

        assertEquals(1, engine.calls.count { it == "close" })
        assertFalse(focus.held)
        controller.play()
        assertFalse(controller.state.value.playing)
    }

    @Test
    fun loading_a_new_source_while_playing_pauses_first() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        controller.play()
        engine.calls.clear()

        controller.load(cache(5), graph)

        assertEquals("pause", engine.calls.first())
        assertFalse(controller.state.value.playing)
        assertFalse(focus.held)
        assertEquals(5_000L, controller.state.value.durationMs)
    }

    @Test
    fun unplugging_headphones_pauses_without_any_screen() = runTest {
        var unplug: (() -> Unit)? = null
        var watching = 0
        val controller = PlaybackController(engine, focus, backgroundScope, StandardTestDispatcher(testScheduler)) {
            unplug = it
            watching++
            { watching-- }
        }
        controller.load(cache(), graph)
        controller.play()
        assertEquals(1, watching)

        unplug!!.invoke()

        assertFalse(controller.state.value.playing)
        assertEquals(0, watching)
    }

    @Test
    fun going_to_the_background_closes_the_output() = runTest {
        val controller = controller()
        controller.load(cache(), graph)
        controller.play()
        controller.pause()

        controller.onStop()

        assertEquals("suspend", engine.calls.last())
    }

    @Test
    fun play_from_end_or_tail_rewinds_to_zero() = runTest {
        val controller = controller()
        controller.load(cache(seconds = 4), graph)
        controller.seek(1f)
        engine.calls.clear()

        controller.play()
        assertEquals(listOf("seek 0", "play"), engine.calls)

        engine.position = 192_000L
        engine.tailFrames = 96_000
        engine.finished = false
        advanceTimeBy(100)
        runCurrent()
        assertTrue(controller.state.value.inTail)
        assertTrue(controller.state.value.positionMs > 4_000L)

        controller.pause()
        engine.calls.clear()
        controller.play()
        assertEquals(listOf("seek 0", "play"), engine.calls)
        assertFalse(controller.state.value.inTail)
    }

    @Test
    fun looping_sets_engine_loop_and_clears_when_disabled() = runTest {
        val controller = controller()
        controller.load(cache(seconds = 4), graph)
        engine.calls.clear()

        controller.setLooping(true)
        assertTrue(controller.state.value.looping)
        assertEquals(listOf("loop 0..192000"), engine.calls)

        controller.setLooping(false)
        assertFalse(controller.state.value.looping)
        assertEquals("clearLoop", engine.calls.last())
    }

    @Test
    fun switching_to_original_during_tail_stops_cleanly_and_next_play_starts_from_zero() = runTest {
        val controller = controller()
        controller.load(cache(seconds = 4), graph)
        controller.play()
        engine.position = 192_000L
        engine.tailFrames = 96_000
        engine.finished = false
        advanceTimeBy(100)
        runCurrent()
        assertTrue(controller.state.value.inTail)

        controller.setOriginal(true)
        assertFalse(controller.state.value.playing)
        assertFalse(controller.state.value.inTail)
        assertTrue(controller.state.value.original)
        assertEquals(4_000L, controller.state.value.positionMs)

        engine.calls.clear()
        controller.play()
        assertEquals(listOf("seek 0", "play"), engine.calls)
    }

    @Test
    fun pending_playback_buffers_loop_while_paused_and_flushes_on_play() {
        val port = PendingPlayback(engine)
        port.loadSource(cache())
        port.setGraph(graph)
        port.setLoop(0L, 48_000L)
        port.clearLoop()
        port.setLoop(0L, 96_000L)
        engine.calls.clear()

        port.play()
        assertEquals(listOf("graph", "loop 0..96000", "play"), engine.calls)
    }
}
