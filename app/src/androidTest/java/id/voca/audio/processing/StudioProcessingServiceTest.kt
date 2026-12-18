package id.voca.audio.processing

import android.app.ActivityManager
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.VocaApplication
import id.voca.audio.core.audio.StudioProcessingCoordinator
import id.voca.audio.core.audio.StudioProcessingRequest
import id.voca.audio.core.audio.StudioProcessingService
import id.voca.audio.core.audio.StudioProcessingState
import id.voca.dsp.StudioPreset
import id.voca.dsp.WavCodec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * Memastikan pemrosesan Studio jalan lewat foreground service (tipe mediaProcessing/dataSync),
 * melaporkan progres yang tidak pernah turun, dan bersih saat dibatalkan.
 */
@RunWith(AndroidJUnit4::class)
class StudioProcessingServiceTest {
    private val rate = 48_000
    private lateinit var context: Context
    private lateinit var coordinator: StudioProcessingCoordinator
    private lateinit var raw: File
    private lateinit var studio: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        coordinator = (context.applicationContext as VocaApplication).container.studioProcessing
        raw = File(context.cacheDir, "svc_test_raw.wav")
        studio = File(context.cacheDir, "svc_test_studio.wav")
        studio.delete()
        File(context.cacheDir, "svc_test_studio.wav.tmp").delete()
        val seconds = 8 * 60
        val samples = FloatArray(rate * seconds) { i ->
            val t = i.toDouble() / rate
            val envelope = if ((t % 3.0) < 1.6) 1.0 else 0.0
            (0.15 * envelope * sin(2.0 * PI * 180.0 * t) + 0.003 * sin(2.0 * PI * 3_100.0 * t)).toFloat()
        }
        WavCodec.writeMono16Bit(raw, samples, rate)
    }

    @After
    fun tearDown() {
        coordinator.cancel()
        raw.delete()
        studio.delete()
    }

    private fun request() = StudioProcessingRequest(
        sessionId = 0L,
        rawFile = raw,
        preset = StudioPreset.NATURAL_CLEAN,
        denoise = null,
        autoPostAiExpander = true,
    )

    @Suppress("DEPRECATION")
    private fun serviceIsForeground(): Boolean {
        val manager = context.getSystemService(ActivityManager::class.java)
        return manager.getRunningServices(200).any {
            it.service.className == StudioProcessingService::class.java.name && it.foreground
        }
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(100)
        }
        return condition()
    }

    @Test
    fun processingRunsInForegroundServiceAndFinishes() {
        val req = request()
        assertTrue(coordinator.start(req))
        assertTrue(StudioProcessingService.start(context).isSuccess)

        assertTrue("service harus naik ke foreground", waitUntil(10_000, ::serviceIsForeground))

        val fractions = ArrayList<Float>()
        val done = runBlocking {
            withTimeout(180_000) {
                var last: StudioProcessingState? = null
                coordinator.state.first { s ->
                    last = s
                    if (s is StudioProcessingState.Running) s.progress.fraction?.let { fractions += it }
                    s is StudioProcessingState.Done || s is StudioProcessingState.Failed
                }
                last
            }
        }

        assertTrue("hasil harus Done tetapi $done", done is StudioProcessingState.Done)
        assertTrue("berkas studio harus ada", studio.exists() && studio.length() > 0L)
        assertTrue("progres tidak boleh turun", fractions.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("progres harus terlapor lebih dari sekali", fractions.size > 3)
        assertTrue("service harus berhenti setelah selesai", waitUntil(10_000) { !serviceIsForeground() })
        coordinator.acknowledge(req)
    }

    @Test
    fun cancelStopsServiceAndLeavesNoPartialFile() {
        val req = request()
        assertTrue(coordinator.start(req))
        assertTrue(StudioProcessingService.start(context).isSuccess)

        runBlocking {
            withTimeout(60_000) {
                coordinator.state.first { it is StudioProcessingState.Running && (it.progress.fraction ?: 0f) > 0.08f }
            }
        }
        coordinator.cancel()
        val end = runBlocking {
            withTimeout(30_000) { coordinator.state.first { it !is StudioProcessingState.Running } }
        }

        assertTrue("harus Cancelled tetapi $end", end is StudioProcessingState.Cancelled)
        assertFalse("berkas studio tidak boleh ada", studio.exists())
        assertFalse("berkas sementara tidak boleh tersisa", File(studio.parentFile, studio.name + ".tmp").exists())
        assertTrue("service harus berhenti", waitUntil(10_000) { !serviceIsForeground() })
        coordinator.acknowledge(req)
    }
}
