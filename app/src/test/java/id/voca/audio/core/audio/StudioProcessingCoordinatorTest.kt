package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import id.voca.dsp.StudioPreset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class StudioProcessingCoordinatorTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() = scope.cancel()

    private fun request(sessionId: Long = 7L, name: String = "a_raw.wav") = StudioProcessingRequest(
        sessionId = sessionId,
        rawFile = File(name),
        preset = StudioPreset.NATURAL_CLEAN,
        denoise = null,
        autoPostAiExpander = true,
    )

    private fun report(request: StudioProcessingRequest) = ProcessingReport(
        rawFile = request.rawFile,
        studioFile = File("a_studio.wav"),
        preset = request.preset,
        aiDenoiserRequested = false,
        aiDenoiserUsed = false,
        aiCacheHit = false,
        aiStatusMessage = UiText.of(R.string.denoise_disabled),
        rawNoiseFloorDb = -60.0,
        postAiNoiseFloorDb = -60.0,
        effectiveExpanderThresholdDb = -50.0,
        denoiseMs = 0L,
        dspMs = 1L,
        totalMs = 1L,
        inputLufs = -30.0,
        outputLufs = -16.0,
        peakAfterLimitDb = -1.0,
        durationMs = 1_000L,
    )

    private fun coordinator(
        persisted: AtomicInteger = AtomicInteger(),
        process: suspend (StudioProcessingRequest, (ProcessingProgress) -> Unit) -> ProcessingReport,
    ) = StudioProcessingCoordinator(
        scope = scope,
        process = process,
        persist = { _, _ -> persisted.incrementAndGet() },
        logError = { _, _ -> },
    )

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(5_000) { block() } }

    @Test
    fun successfulRunReportsProgressPersistsAndEndsDone() {
        val persisted = AtomicInteger()
        val req = request()
        val coordinator = coordinator(persisted) { r, onProgress ->
            onProgress(ProcessingProgress(ProcessingStage.DSP, 0.5f))
            report(r)
        }

        assertTrue(coordinator.start(req))
        val done = await { coordinator.state.first { it is StudioProcessingState.Done } } as StudioProcessingState.Done

        assertEquals(req, done.request)
        assertEquals(1, persisted.get())
    }

    @Test
    fun secondStartIsRejectedWhileRunning() {
        val gate = CompletableDeferred<Unit>()
        val coordinator = coordinator { r, _ ->
            gate.await()
            report(r)
        }

        assertTrue(coordinator.start(request(name = "one_raw.wav")))
        assertFalse(coordinator.start(request(name = "two_raw.wav")))
        gate.complete(Unit)
        await { coordinator.state.first { it is StudioProcessingState.Done } }
    }

    @Test
    fun cancelEndsCancelledAndNeverPersists() {
        val persisted = AtomicInteger()
        val started = CompletableDeferred<Unit>()
        val coordinator = coordinator(persisted) { r, _ ->
            started.complete(Unit)
            delay(60_000)
            report(r)
        }

        coordinator.start(request())
        await { started.await() }
        coordinator.cancel()
        val cancelled = await { coordinator.state.first { it is StudioProcessingState.Cancelled } }

        assertFalse((cancelled as StudioProcessingState.Cancelled).byTimeout)
        assertEquals(0, persisted.get())
    }

    @Test
    fun cancelByTimeoutIsMarkedAsTimeout() {
        val started = CompletableDeferred<Unit>()
        val coordinator = coordinator { r, _ ->
            started.complete(Unit)
            delay(60_000)
            report(r)
        }

        coordinator.start(request())
        await { started.await() }
        coordinator.cancelByTimeout()
        val cancelled = await { coordinator.state.first { it is StudioProcessingState.Cancelled } }

        assertTrue((cancelled as StudioProcessingState.Cancelled).byTimeout)
    }

    @Test
    fun failureEndsFailedWithTheOriginalError() {
        val boom = IllegalStateException("boom")
        val coordinator = coordinator { _, _ -> throw boom }

        coordinator.start(request())
        val failed = await { coordinator.state.first { it is StudioProcessingState.Failed } } as StudioProcessingState.Failed

        assertEquals(boom, failed.error)
    }

    @Test
    fun acknowledgeOnlyClearsTheMatchingFinishedRequest() {
        val first = request(name = "first_raw.wav")
        val coordinator = coordinator { r, _ -> report(r) }
        coordinator.start(first)
        await { coordinator.state.first { it is StudioProcessingState.Done } }

        coordinator.acknowledge(request(name = "other_raw.wav"))
        assertTrue(coordinator.state.value is StudioProcessingState.Done)

        coordinator.acknowledge(first)
        assertEquals(StudioProcessingState.Idle, coordinator.state.value)
        assertTrue("setelah Idle boleh mulai lagi", coordinator.start(first))
        await { coordinator.state.first { it is StudioProcessingState.Done } }
    }

    @Test
    fun progressUpdatesOnlyApplyToTheRunningRequest() {
        val gate = CompletableDeferred<Unit>()
        val coordinator = coordinator { r, onProgress ->
            onProgress(ProcessingProgress(ProcessingStage.NOISE_REDUCTION, 0.4f))
            gate.await()
            report(r)
        }

        coordinator.start(request())
        val running = await {
            coordinator.state.first { it is StudioProcessingState.Running && it.progress.fraction == 0.4f }
        } as StudioProcessingState.Running

        assertEquals(ProcessingStage.NOISE_REDUCTION, running.progress.stage)
        assertEquals(40, running.progress.percent)
        gate.complete(Unit)
        await { coordinator.state.first { it is StudioProcessingState.Done } }
    }
}
