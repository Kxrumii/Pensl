package id.voca.audio.profile

import android.os.Debug
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.VocaApplication
import id.voca.audio.core.audio.DenoiseOptions
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.MossFormerSpeechDenoiser
import id.voca.audio.core.audio.SherpaSpeechDenoiser
import id.voca.audio.core.audio.StudioProcessingPipeline
import id.voca.dsp.StudioPreset
import id.voca.dsp.WavCodec
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pengukur puncak heap pipeline Studio (issue #8). Bukan tes lulus/gagal: hasilnya dibaca dari
 * logcat dengan tag HeapProbe. Durasi dan model diatur lewat instrumentation argument
 * `minutes` (daftar dipisah koma), `model` (DSP atau nama DenoiserModel), dan `guard=real` untuk
 * memakai guard memori sungguhan.
 */
@RunWith(AndroidJUnit4::class)
class StudioHeapProfileTest {
    private val rate = 48_000

    @Test
    fun measure() {
        val args = InstrumentationRegistry.getArguments()
        val minutes = (args.getString("minutes") ?: "1,2,4").split(',').map { it.trim().toDouble() }
        val modelName = args.getString("model") ?: "DSP"

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = (context.applicationContext as VocaApplication).container
        // guard=real memakai batas memori sebenarnya; defaultnya dimatikan supaya puncak bisa diukur.
        val useRealGuard = args.getString("guard") == "real"
        val pipeline = StudioProcessingPipeline(
            sherpaDenoiser = SherpaSpeechDenoiser(context),
            mossFormerDenoiser = MossFormerSpeechDenoiser(context),
            maxMemoryProvider = if (useRealGuard) {
                { Runtime.getRuntime().maxMemory() }
            } else {
                { Long.MAX_VALUE }
            },
        )

        val options = if (modelName == "DSP") {
            null
        } else {
            val model = DenoiserModel.valueOf(modelName)
            runBlocking {
                val result = container.modelManager.downloadModel(model)
                Log.i(TAG, "download $modelName ok=${result.isSuccess} ${result.exceptionOrNull()?.message ?: ""}")
                check(result.isSuccess) { "Model $modelName gagal diunduh" }
            }
            DenoiseOptions(model = model)
        }

        Log.i(TAG, "mulai model=$modelName maxHeapMb=${Runtime.getRuntime().maxMemory() / MB}")
        for (m in minutes) {
            val file = File(context.cacheDir, "probe_${m}_raw.wav")
            writeSyntheticWav(file, (m * 60 * rate).toInt())
            val samples = (m * 60 * rate).toLong()
            forceGc()
            val baseJava = usedJava()
            val baseNative = Debug.getNativeHeapAllocatedSize()
            val running = java.util.concurrent.atomic.AtomicBoolean(true)
            val peaks = LongArray(2).also { it[0] = baseJava; it[1] = baseNative }
            val sampler = thread(isDaemon = true) {
                while (running.get()) {
                    peaks[0] = maxOf(peaks[0], usedJava())
                    peaks[1] = maxOf(peaks[1], Debug.getNativeHeapAllocatedSize())
                    Thread.sleep(15)
                }
            }
            val started = System.nanoTime()
            val outcome = try {
                runBlocking {
                    pipeline.processRecording(
                        rawWavFile = file,
                        preset = StudioPreset.values().first(),
                        dspConfig = StudioPreset.values().first().toDspConfig(),
                        denoiseOptions = options,
                    )
                }
                "ok"
            } catch (t: Throwable) {
                "GAGAL ${t.javaClass.simpleName}: ${t.message}"
            } finally {
                running.set(false)
                sampler.join()
            }
            val peakJava = peaks[0]
            val peakNative = peaks[1]
            val ms = (System.nanoTime() - started) / 1_000_000L
            val javaMb = (peakJava - baseJava) / MB
            val nativeMb = (peakNative - baseNative) / MB
            Log.i(
                TAG,
                "HASIL model=$modelName menit=$m sampel=$samples hasil=$outcome " +
                    "puncakJavaMb=$javaMb byteJavaPerSampel=${"%.1f".format((peakJava - baseJava).toDouble() / samples)} " +
                    "puncakNativeMb=$nativeMb waktuMs=$ms",
            )
            pipeline.clearCache()
            file.delete()
            File(context.cacheDir, "probe_${m}_studio.wav").delete()
            File(context.cacheDir, "probe_${m}_denoised.wav").delete()
            File(context.cacheDir, "probe_${m}_denoised.f32").delete()
            forceGc()
        }
    }

    private fun usedJava(): Long = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }

    private fun forceGc() {
        repeat(3) { Runtime.getRuntime().gc(); System.runFinalization(); Thread.sleep(80) }
    }

    /** Sinyal mirip bicara: dengung harmonik bermodulasi ditambah derau, supaya DSP dan denoiser bekerja nyata. */
    private fun writeSyntheticWav(file: File, sampleCount: Int) {
        val rnd = java.util.Random(42)
        val data = FloatArray(sampleCount)
        for (i in data.indices) {
            val t = i.toDouble() / rate
            val envelope = (0.5 + 0.5 * sin(2 * PI * 0.7 * t)).coerceIn(0.0, 1.0)
            val f0 = 120.0 + 25.0 * sin(2 * PI * 0.3 * t)
            val voiced = (1..8).sumOf { h -> sin(2 * PI * f0 * h * t) / h }
            data[i] = (0.18 * envelope * voiced + 0.01 * rnd.nextGaussian()).toFloat().coerceIn(-1f, 1f)
        }
        WavCodec.writeMono16Bit(file, data, rate)
    }

    private companion object {
        const val TAG = "HeapProbe"
        const val MB = 1024L * 1024L
    }
}
