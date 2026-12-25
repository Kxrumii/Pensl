package id.voca.engine

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.dsp.StudioDspChain
import id.voca.dsp.StudioPreset
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Paritas rantai studio V2 (graf preset + mesin native) terhadap `StudioDspChain` v1 (Kotlin) di HP.
 * Sumber: ucapan sintetis 8 detik L = R. Tidak menyentuh data aplikasi lain.
 */
@RunWith(AndroidJUnit4::class)
class StudioChainParityTest {
    private lateinit var dir: File
    private lateinit var source: File
    private lateinit var x: FloatArray
    private var keepAlive: AudioEngine? = null

    // 1,0 = sekitar -15 LUFS (pre-gain tidak aktif); 0,1 = 20 dB lebih pelan (pre-gain aktif, ambang expander otomatis diuji).
    private val scales = listOf(1.0f, 0.1f)

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        dir = File(ctx.cacheDir, "studio-parity").apply {
            deleteRecursively()
            mkdirs()
        }
        // Infinix membekukan proses tes yang tidak memutar audio lebih dari beberapa detik (do_freezer_trap), padahal tes
        // ini murni komputasi. Pemutaran hening berulang menjaga proses tetap aktif tanpa suara.
        val silence = FloatArray(48_000)
        val idleFile = File(dir, "keepalive.fxpc")
        PcmCache.write(idleFile, silence, silence)
        keepAlive = AudioEngine().also {
            it.loadSource(idleFile)
            it.setLoop(0, silence.size.toLong())
            it.play(2)
        }
    }

    private fun useSignal(scale: Float) {
        val base = syntheticSpeech()
        x = FloatArray(base.size) { base[it] * scale }
        source = File(dir, "speech-$scale.fxpc")
        PcmCache.write(source, x)
    }

    @After
    fun tearDown() {
        keepAlive?.close()
        keepAlive = null
        dir.deleteRecursively()
    }

    /** 16 segmen 0,5 detik pada level berbeda: sinus 220 Hz, derau, dan semburan 6,5 kHz di sepertiga tengah. */
    private fun syntheticSpeech(): FloatArray {
        val levelsDb = doubleArrayOf(-45.0, -28.0, -14.0, -6.0, -38.0, -20.0, -10.0, -32.0, -48.0, -25.0, -12.0, -4.0, -40.0, -18.0, -8.0, -30.0)
        val segment = 24_000
        val out = FloatArray(segment * levelsDb.size)
        var seed = 20_241_223L
        for (k in levelsDb.indices) {
            val amp = Math.pow(10.0, levelsDb[k] / 20.0)
            for (j in 0 until segment) {
                val n = k * segment + j
                seed = (seed * 1_664_525L + 1_013_904_223L) and 0xFFFF_FFFFL
                val noise = (seed ushr 8).toDouble() / 8_388_608.0 - 1.0
                val tone = Math.sin(2.0 * Math.PI * 220.0 * n / 48_000.0)
                val burst = if (j in segment / 3 until 2 * segment / 3) 0.5 * Math.sin(2.0 * Math.PI * 6_500.0 * n / 48_000.0) else 0.0
                out[n] = (amp * (0.7 * tone + 0.08 * noise + burst)).toFloat()
            }
        }
        return out
    }

    /** Kanal kiri WAV float32 stereo berheader 44 byte (hasil render). */
    private fun readLeft(wav: File): FloatArray {
        val bb = ByteBuffer.wrap(wav.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val frames = (bb.remaining() - 44) / 8
        return FloatArray(frames) { bb.getFloat(44 + 8 * it) }
    }

    @Test
    fun chain_matches_dsp() {
        for (scale in scales) for (id in StudioPresetId.entries) {
            useSignal(scale)
            val ref = StudioDspChain.process(x, 48_000, StudioPreset.valueOf(id.name))
            val auto = AutoLevelResult(ref.inputLufs, ref.preGainDb, ref.effectiveExpanderThresholdDb, ref.appliedGainDb)
            val out = File(dir, "$id-$scale.wav")
            val outcome = runBlocking { OfflineExport.render(StudioPresets.graph(id, auto), source, out) }
            assertTrue("$id x$scale: $outcome", outcome is RenderOutcome.Success)
            val got = readLeft(out)
            assertTrue("$id x$scale: keluaran lebih pendek dari sumber (${got.size} < ${x.size})", got.size >= x.size)
            var maxAbs = 0.0
            var sumSq = 0.0
            for (i in x.indices) {
                val d = (got[i] - ref.samples[i]).toDouble()
                maxAbs = maxOf(maxAbs, abs(d))
                sumSq += d * d
            }
            val rmsDb = 20.0 * log10(maxOf(sqrt(sumSq / x.size), 1e-12))
            val msg = "$id x$scale: pre ${"%.3f".format(ref.preGainDb)} dB, norm ${"%.3f".format(ref.appliedGainDb)} dB, " +
                "selisih maks ${"%.3e".format(maxAbs)}, RMS selisih ${"%.1f".format(rmsDb)} dB, ekor ${got.size - x.size} frame"
            Log.i("StudioParity", msg)
            // Terukur di Infinix X6871: maks 2,1e-7 dan RMS -156 dB; batas dipasang ~50x di atasnya (rencana: 1e-3 dan -80 dB).
            assertTrue("$msg: selisih maksimum melebihi 1e-5", maxAbs <= 1e-5)
            assertTrue("$msg: RMS selisih di atas -130 dB", rmsDb <= -130.0)
        }
    }

    @Test
    fun autolevel_matches_dsp() {
        for (scale in scales) for (id in StudioPresetId.entries) {
            useSignal(scale)
            val preset = StudioPreset.valueOf(id.name)
            val ref = StudioDspChain.process(x, 48_000, preset)
            val got = runBlocking { AutoLevel.compute(source, id) }
            Log.i("StudioParity", "$id x$scale autolevel: pre ${got.preGainDb}/${ref.preGainDb}, norm ${got.normalizeGainDb}/${ref.appliedGainDb}, input ${got.inputLufs}/${ref.inputLufs}")
            assertEquals("$id x$scale inputLufs", ref.inputLufs, got.inputLufs, 0.01)
            assertEquals("$id x$scale preGainDb", ref.preGainDb, got.preGainDb, 0.05)
            assertEquals("$id x$scale normalizeGainDb", ref.appliedGainDb, got.normalizeGainDb, 0.05)

            val autoRef = StudioDspChain.process(x, 48_000, preset.toDspConfig().copy(autoExpanderThreshold = true))
            val autoGot = runBlocking { AutoLevel.compute(source, id, AutoLevelOptions(autoExpanderThreshold = true)) }
            Log.i("StudioParity", "$id x$scale ambang expander otomatis: ${autoGot.expanderThresholdDb}/${autoRef.effectiveExpanderThresholdDb}")
            assertEquals("$id x$scale ambang expander otomatis", autoRef.effectiveExpanderThresholdDb, autoGot.expanderThresholdDb, 0.1)
        }
        assertTrue("berkas sementara tertinggal: ${dir.list()!!.toList()}", dir.list()!!.none { it.startsWith("autolevel-") })
    }
    /**
     * Jeda hampir senyap (sekitar -112 dBFS) di antara ucapan pelan. v1 mengukur noise floor sesudah pre-gain, jadi jeda yang
     * naik di atas -105 dB ikut terhitung; mengukur sebelum gain lalu menambah gain membuang jeda itu dan menggeser ambang.
     */
    @Test
    fun autolevel_quiet_gaps_matches_dsp() {
        val segment = 24_000
        var seed = 77L
        x = FloatArray(segment * 20) { n ->
            seed = (seed * 1_664_525L + 1_013_904_223L) and 0xFFFF_FFFFL
            val noise = (seed ushr 8).toDouble() / 8_388_608.0 - 1.0
            val speech = (n / segment) % 2 == 0
            val amp = if (speech) 0.01 else 2.5e-6
            (amp * (0.7 * Math.sin(2.0 * Math.PI * 300.0 * n / 48_000.0) + 0.3 * noise)).toFloat()
        }
        source = File(dir, "gaps.fxpc")
        PcmCache.write(source, x)
        for (id in StudioPresetId.entries) {
            val preset = StudioPreset.valueOf(id.name)
            val ref = StudioDspChain.process(x, 48_000, preset.toDspConfig().copy(autoExpanderThreshold = true))
            val got = runBlocking { AutoLevel.compute(source, id, AutoLevelOptions(autoExpanderThreshold = true)) }
            Log.i("StudioParity", "$id jeda pelan: pre ${got.preGainDb}/${ref.preGainDb}, ambang ${got.expanderThresholdDb}/${ref.effectiveExpanderThresholdDb}")
            assertTrue("$id: pre-gain harus aktif agar kasus ini berarti (${ref.preGainDb})", ref.preGainDb > 1.0)
            assertEquals("$id preGainDb", ref.preGainDb, got.preGainDb, 0.05)
            assertEquals("$id ambang expander otomatis", ref.effectiveExpanderThresholdDb, got.expanderThresholdDb, 0.1)
        }
    }
}
