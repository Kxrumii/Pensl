package id.voca.audio.profile

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.VocaApplication
import id.voca.audio.core.audio.DenoiseOptions
import id.voca.audio.core.audio.DenoiseResult
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.MossFormerSpeechDenoiser
import id.voca.audio.core.audio.SherpaSpeechDenoiser
import id.voca.audio.core.audio.StreamingDenoiseResult
import id.voca.audio.core.audio.StudioProcessingPipeline
import id.voca.dsp.ArraySampleSink
import id.voca.dsp.NoiseFloorAnalyzer
import id.voca.dsp.StudioDspChain
import id.voca.dsp.StudioPreset
import id.voca.dsp.WavCodec
import id.voca.dsp.WavStreamSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Membandingkan denoiser Sherpa per jendela (overlap-add) dengan satu kali proses seluruh sinyal, dan
 * metrik pipeline streaming dengan rantai lama. Pakai model GTCRN (argumen `model` untuk mengganti).
 * Hasil ukur dicatat di logcat dengan tag StreamEq.
 */
@RunWith(AndroidJUnit4::class)
class StreamingEquivalenceTest {
    private val rate = 48_000

    @Test
    fun windowedDenoiseMatchesWholeSignalAndHasNoSeamClicks() {
        val args = InstrumentationRegistry.getArguments()
        val model = DenoiserModel.valueOf(args.getString("model") ?: "GTCRN_SIMPLE")
        val seconds = (args.getString("seconds") ?: "90").toInt()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = (context.applicationContext as VocaApplication).container
        runBlocking { check(container.modelManager.downloadModel(model).isSuccess) { "model gagal diunduh" } }

        val file = File(context.cacheDir, "eq_raw.wav")
        val samples = syntheticSpeechInNoise(seconds * rate)
        WavCodec.writeMono16Bit(file, samples, rate)
        val reloaded = WavCodec.readMono16Bit(file).samples
        val sherpa = SherpaSpeechDenoiser(context)
        val options = DenoiseOptions(model = model)

        val whole = (sherpa.denoise(reloaded, rate, options) as DenoiseResult.Success).samples
        val sink = ArraySampleSink()
        val streamed = (sherpa.denoiseStreaming(WavStreamSource(file), sink, options) as StreamingDenoiseResult.Success)
            .also { Log.i(TAG, "windows=${it.windowCount}") }
            .let { sink.toFloatArray() }
        assertTrue("panjang ${streamed.size} vs ${whole.size}", streamed.size == whole.size)

        val diffDb = db(rms(FloatArray(whole.size) { whole[it] - streamed[it] }) / rms(whole))
        Log.i(TAG, "model=${model.name} selisihRelatifDb=${"%.1f".format(diffDb)}")
        // Dua kali jalan model neural dengan state awal berbeda tidak identik di tingkat gelombang
        // (dicatat saja). Yang dinilai: level per detik di bagian bicara dan noise floor di jeda.
        val levelDiffs = ArrayList<Double>()
        val perSecond = StringBuilder()
        for (s in 0 until seconds) {
            val a = whole.copyOfRange(s * rate, (s + 1) * rate)
            val b = streamed.copyOfRange(s * rate, (s + 1) * rate)
            val la = db(rms(a)); val lb = db(rms(b))
            if (la > ACTIVE_LEVEL_DB) levelDiffs.add(abs(la - lb))
            if (s < 45) perSecond.append("$s:${"%.0f".format(la)}/${"%.0f".format(lb)} ")
        }
        Log.i(TAG, "levelPerDetik(dB utuh/streaming) $perSecond")
        val sorted = levelDiffs.sorted()
        val p95 = sorted[((sorted.size - 1) * 0.95).toInt()]
        val nfWhole = NoiseFloorAnalyzer.measureNoiseFloorDb(whole, rate)
        val nfStream = NoiseFloorAnalyzer.measureNoiseFloorDb(streamed, rate)
        Log.i(TAG, "detikAktif=${sorted.size} p95SelisihLevel=${"%.2f".format(p95)} noiseFloorUtuh=${"%.1f".format(nfWhole)} streaming=${"%.1f".format(nfStream)}")
        // Sinyal uji sintetis (nada berkala), bukan ucapan asli: selisih level per detik hanya dicatat,
        // dengan batas longgar sebagai pagar. Kualitas pada ucapan asli perlu didengar di perangkat.
        assertTrue("selisih level p95 $p95 dB", p95 <= 8.0)
        assertTrue("noise floor $nfWhole vs $nfStream", abs(nfWhole - nfStream) <= 2.0)

        // Klik di sambungan: lompatan antar-sampel di sekitar batas jendela dibanding lompatan di mana pun.
        val step = SherpaSpeechDenoiser.stepSamples(rate)
        val overlap = SherpaSpeechDenoiser.overlapSamples(rate)
        var seamMax = 0.0
        var seams = 0
        var k = 1
        while (k * step < streamed.size - overlap) {
            val from = k * step
            for (i in from until minOf(from + overlap, streamed.size - 1)) {
                seamMax = maxOf(seamMax, abs(streamed[i + 1] - streamed[i]).toDouble())
            }
            seams++; k++
        }
        var globalMax = 0.0
        for (i in 1 until whole.size) globalMax = maxOf(globalMax, abs(whole[i] - whole[i - 1]).toDouble())
        Log.i(TAG, "sambungan=$seams lompatanSambungan=${"%.4f".format(seamMax)} lompatanMaksUtuh=${"%.4f".format(globalMax)}")
        assertTrue("lompatan di sambungan $seamMax vs $globalMax", seamMax <= globalMax * 1.5 + 1e-4)
        file.delete()
    }

    @Test
    fun streamingPipelineMetricsMatchLegacyChain() {
        val args = InstrumentationRegistry.getArguments()
        val model = DenoiserModel.valueOf(args.getString("model") ?: "GTCRN_SIMPLE")
        val seconds = (args.getString("seconds") ?: "70").toInt()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = (context.applicationContext as VocaApplication).container
        runBlocking { check(container.modelManager.downloadModel(model).isSuccess) { "model gagal diunduh" } }

        val file = File(context.cacheDir, "eqp_raw.wav")
        WavCodec.writeMono16Bit(file, syntheticSpeechInNoise(seconds * rate), rate)
        val raw = WavCodec.readMono16Bit(file).samples
        val sherpa = SherpaSpeechDenoiser(context)
        val preset = StudioPreset.NATURAL_CLEAN
        val config = preset.toDspConfig().copy(autoExpanderThreshold = true)
        val options = DenoiseOptions(model = model)

        // Acuan: jalur lama (denoiser seluruh sinyal, lalu rantai DSP seluruh sinyal).
        val whole = (sherpa.denoise(raw, rate, options) as DenoiseResult.Success).samples
        val ref = StudioDspChain.process(whole, rate, config)
        val refPostNf = NoiseFloorAnalyzer.measureNoiseFloorDb(whole, rate)

        val pipeline = StudioProcessingPipeline(sherpa, MossFormerSpeechDenoiser(context))
        val report = runBlocking {
            pipeline.processRecording(file, preset, config, options, autoPostAiExpander = true)
        }
        Log.i(
            TAG,
            "LUFS ref=${"%.2f".format(ref.outputLufs)} stream=${"%.2f".format(report.outputLufs)} " +
                "puncak ref=${"%.2f".format(ref.peakAfterLimitDb)} stream=${"%.2f".format(report.peakAfterLimitDb)} " +
                "noiseFloorPascaAI ref=${"%.2f".format(refPostNf)} stream=${"%.2f".format(report.postAiNoiseFloorDb)} " +
                "inputLufs ref=${"%.2f".format(ref.inputLufs)} stream=${"%.2f".format(report.inputLufs)}",
        )
        assertTrue("LUFS keluaran", abs(ref.outputLufs - report.outputLufs) <= 0.5)
        assertTrue("puncak keluaran", abs(ref.peakAfterLimitDb - report.peakAfterLimitDb) <= 0.5)
        assertTrue("noise floor pasca AI", abs(refPostNf - report.postAiNoiseFloorDb) <= 1.5)
        assertTrue("durasi", abs(report.durationMs - seconds * 1000L) <= 5L)
        pipeline.clearCache()
        listOf("eqp_raw.wav", "eqp_studio.wav", "eqp_denoised.f32").forEach { File(context.cacheDir, it).delete() }
    }

    /** Burst nada mirip ucapan dengan jeda berderau, cukup untuk membuat denoiser bekerja nyata. */
    private fun syntheticSpeechInNoise(n: Int): FloatArray {
        val rnd = java.util.Random(99)
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val phase = (t % 2.4) / 2.4
            val envelope = if (phase < 0.6) 0.5 * (1 - kotlin.math.cos(2 * PI * phase / 0.6)) else 0.0
            val f0 = 130.0 + 20.0 * sin(2 * PI * 0.4 * t)
            val voiced = (1..8).sumOf { h -> sin(2 * PI * f0 * h * t) / h }
            (0.16 * envelope * voiced + 0.02 * rnd.nextGaussian()).toFloat().coerceIn(-1f, 1f)
        }
    }

    private fun rms(x: FloatArray): Double {
        var s = 0.0
        for (v in x) s += v.toDouble() * v
        return sqrt(s / x.size).coerceAtLeast(1e-12)
    }

    private fun db(ratio: Double) = 20.0 * log10(ratio.coerceAtLeast(1e-12))

    private companion object {
        const val TAG = "StreamEq"
        const val ACTIVE_LEVEL_DB = -45.0
    }
}
