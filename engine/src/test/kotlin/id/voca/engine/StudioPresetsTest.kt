package id.voca.engine

import id.voca.dsp.StudioPreset
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Preset graf studio dan AutoLevel. Render dan pengukuran native tidak bisa jalan di JVM, jadi AutoLevel diuji dengan
 * backend palsu; paritas numerik terhadap rantai v1 diuji di perangkat (StudioChainParityTest).
 */
class StudioPresetsTest {
    private lateinit var dir: File
    private lateinit var source: File

    @Before
    fun setUp() {
        dir = java.nio.file.Files.createTempDirectory("studio-presets").toFile()
        source = File(dir, "source.fxpc").apply { writeText("bukan audio sungguhan; backend palsu tidak membacanya") }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    // ---- Preset ----

    @Test
    fun values_equal_dsp_presets() {
        for (id in StudioPresetId.entries) {
            val v1 = StudioPreset.valueOf(id.name)
            val s = StudioPresets.spec(id)
            assertEquals("$id hpf", v1.hpfHz, s.hpfCutoffHz, 0.0)
            assertEquals("$id low freq", v1.lowBand.frequencyHz, s.lowFreqHz, 0.0)
            assertEquals("$id low gain", v1.lowBand.gainDb, s.lowGainDb, 0.0)
            assertEquals("$id low q", 0.7071067811865476, v1.lowBand.q, 0.0)  // Q shelf tetap Butterworth di node EQ3
            assertEquals("$id mid freq", v1.midBand.frequencyHz, s.midFreqHz, 0.0)
            assertEquals("$id mid gain", v1.midBand.gainDb, s.midGainDb, 0.0)
            assertEquals("$id mid q", v1.midBand.q, s.midQ, 0.0)
            assertEquals("$id high freq", v1.highBand.frequencyHz, s.highFreqHz, 0.0)
            assertEquals("$id high gain", v1.highBand.gainDb, s.highGainDb, 0.0)
            assertEquals("$id high q", 0.7071067811865476, v1.highBand.q, 0.0)
            val e = v1.expanderConfig
            assertEquals("$id exp thr", e.thresholdDb, s.expanderThresholdDb, 0.0)
            assertEquals("$id exp ratio", e.ratio, s.expanderRatio, 0.0)
            assertEquals("$id exp range", e.maxRangeDb, s.expanderMaxRangeDb, 0.0)
            assertEquals("$id exp knee", e.kneeDb, s.expanderKneeDb, 0.0)
            assertEquals("$id exp attack", e.attackMs, s.expanderAttackMs, 0.0)
            assertEquals("$id exp release", e.releaseMs, s.expanderReleaseMs, 0.0)
            val d = v1.deEsserConfig
            assertEquals("$id des freq", d.centerFreqHz, s.deEsserCenterHz, 0.0)
            assertEquals("$id des q", d.q, s.deEsserQ, 0.0)
            assertEquals("$id des thr", d.thresholdDb, s.deEsserThresholdDb, 0.0)
            assertEquals("$id des max", d.maxReductionDb, s.deEsserMaxReductionDb, 0.0)
            assertEquals("$id des attack", d.attackMs, s.deEsserAttackMs, 0.0)
            assertEquals("$id des release", d.releaseMs, s.deEsserReleaseMs, 0.0)
            val c = v1.compressorConfig
            assertEquals("$id cmp thr", c.thresholdDb, s.compressorThresholdDb, 0.0)
            assertEquals("$id cmp ratio", c.ratio, s.compressorRatio, 0.0)
            assertEquals("$id cmp knee", c.kneeDb, s.compressorKneeDb, 0.0)
            assertEquals("$id cmp attack", c.attackMs, s.compressorAttackMs, 0.0)
            assertEquals("$id cmp release", c.releaseMs, s.compressorReleaseMs, 0.0)
            assertEquals("$id cmp makeup", c.makeupGainDb, s.compressorMakeupDb, 0.0)
            assertEquals("$id target", v1.targetLufs, s.targetLufs, 0.0)
            assertEquals("$id ceiling", v1.limiterCeilingDb, s.limiterCeilingDb, 0.0)
        }
    }

    @Test
    fun graph_is_valid_and_ordered() {
        val expectedOrder = listOf(
            NodeType.SOURCE, NodeType.HPF, NodeType.GAIN, NodeType.EXPANDER, NodeType.EQ3, NodeType.DEESSER,
            NodeType.COMPRESSOR, NodeType.GAIN, NodeType.LIMITER, NodeType.OUTPUT,
        )
        for (id in StudioPresetId.entries) {
            val spec = StudioPresets.spec(id)
            val g = StudioPresets.graph(id)
            assertTrue("$id valid", GraphValidator.validate(g).isEmpty())
            assertEquals(expectedOrder, g.nodes.map { it.type })
            assertEquals((0..9).toList(), g.nodes.map { it.id })
            assertEquals(g.nodes.zipWithNext { a, b -> EdgeSpec(a.id, b.id) }, g.edges)
            // Tanpa auto: kedua Gain 0 dB dan ambang dari preset.
            assertEquals(0f, g.nodes[2].params[0], 0f)
            assertEquals(0f, g.nodes[7].params[0], 0f)
            assertEquals(spec.expanderThresholdDb.toFloat(), g.nodes[3].params[0], 0f)
            assertEquals(spec.hpfCutoffHz.toFloat(), g.nodes[1].params[0], 0f)
            assertEquals(
                listOf(spec.lowFreqHz, spec.lowGainDb, spec.midFreqHz, spec.midGainDb, spec.midQ, spec.highFreqHz, spec.highGainDb)
                    .map { it.toFloat() },
                g.nodes[4].params.toList(),
            )
            assertEquals(spec.deEsserThresholdDb.toFloat(), g.nodes[5].params[2], 0f)
            assertEquals(spec.compressorRatio.toFloat(), g.nodes[6].params[1], 0f)
            assertEquals(spec.limiterCeilingDb.toFloat(), g.nodes[8].params[0], 0f)
            // Dengan auto: nilai masuk ke Gain dan ambang expander.
            val a = StudioPresets.graph(id, AutoLevelResult(-30.0, 8.5, -50.0, 3.25))
            assertTrue(GraphValidator.validate(a).isEmpty())
            assertEquals(8.5f, a.nodes[2].params[0], 0f)
            assertEquals(-50f, a.nodes[3].params[0], 0f)
            assertEquals(3.25f, a.nodes[7].params[0], 0f)
        }
    }

    // ---- AutoLevel ----

    private class FakeRender(private val code: Int = 0, private val msg: String = "") : RenderBackend {
        val graphs = mutableListOf<Pair<IntArray, FloatArray>>()
        val outputs = mutableListOf<File>()
        var destroyed = 0
        var peakFiles = 0

        override fun create(ints: IntArray, floats: FloatArray, source: String, output: String, startFrame: Long, endFrame: Long): Long {
            graphs += ints to floats
            outputs += File(output).also { it.writeText("hasil render palsu") }
            peakFiles = maxOf(peakFiles, outputs.count { it.exists() })
            return graphs.size.toLong()
        }

        override fun run(job: Long) = code

        override fun progress(job: Long) = 0f

        override fun frames(job: Long) = 1000L

        override fun message(job: Long) = msg

        override fun cancel(job: Long) {}

        override fun destroy(job: Long) {
            destroyed++
        }
    }

    private class ScriptedAnalysis(private vararg val results: AnalysisResult?) : AnalysisBackend {
        val asked = mutableListOf<File>()
        var error = "pesan galat palsu"

        override fun analyze(file: File, monoMode: Boolean, startFrame: Long, endFrame: Long, truePeak: Boolean): AnalysisResult? {
            check(!truePeak) { "auto-level tidak butuh true peak" }
            asked += file
            return results.getOrNull(asked.size - 1)
        }

        override fun lastError() = error
    }

    private fun res(lufs: Double, peak: Double = -10.0, floor: Double = -60.0, frames: Long = 48_000) =
        AnalysisResult(lufs, peak, floor, floor + 20.0, frames)

    private val inf = Double.NEGATIVE_INFINITY

    private fun compute(
        analysis: AnalysisBackend,
        render: FakeRender = FakeRender(),
        id: StudioPresetId = StudioPresetId.NATURAL_CLEAN,
        options: AutoLevelOptions = AutoLevelOptions(),
    ): AutoLevelResult = runBlocking { AutoLevel.computeWith(render, analysis, source, id, options) }

    private fun leftovers(): List<String> = dir.list()!!.filter { it != source.name }

    @Test
    fun autolevel_edge_cases() {
        // -inf pada semua tahap: semua gain 0, ambang dari preset, berkas sementara bersih.
        val render = FakeRender()
        val silent = ScriptedAnalysis(res(inf, inf), res(inf, inf), res(inf, inf))
        val r = compute(silent, render)
        assertEquals(inf, r.inputLufs, 0.0)
        assertEquals(0.0, r.preGainDb, 0.0)
        assertEquals(0.0, r.normalizeGainDb, 0.0)
        assertEquals(StudioPresets.spec(StudioPresetId.NATURAL_CLEAN).expanderThresholdDb, r.expanderThresholdDb, 0.0)
        assertEquals(3, silent.asked.size)
        assertEquals(2, render.graphs.size)
        assertEquals(2, render.destroyed)
        assertEquals(emptyList<String>(), leftovers())

        // Berkas sumber tidak ada: galat yang menyebut jalurnya, tanpa render.
        val missing = File(dir, "tidak-ada.fxpc")
        val noRender = FakeRender()
        val e = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AutoLevel.computeWith(noRender, ScriptedAnalysis(), missing, StudioPresetId.PODCAST_WARM) }
        }
        assertTrue(e.message!!, e.message!!.contains("tidak-ada.fxpc"))
        assertEquals(0, noRender.graphs.size)

        // Dibatalkan di tengah render: CancellationException dan tidak ada berkas sementara tersisa.
        val cancelling = FakeRender(code = 1)
        assertThrows(CancellationException::class.java) { compute(ScriptedAnalysis(res(-30.0)), cancelling) }
        assertEquals(1, cancelling.outputs.size)
        assertFalse(cancelling.outputs[0].exists())
        assertEquals(emptyList<String>(), leftovers())

        // Render gagal: pesan dari mesin ikut dilaporkan.
        val failing = FakeRender(code = 2, msg = "penyimpanan penuh")
        val f = assertThrows(IllegalStateException::class.java) { compute(ScriptedAnalysis(res(-30.0)), failing) }
        assertTrue(f.message!!, f.message!!.contains("penyimpanan penuh"))
        assertEquals(emptyList<String>(), leftovers())

        // Pengukuran gagal: pesan galat native ikut dilaporkan, dan berkas sementara tetap dibersihkan.
        val broken = ScriptedAnalysis(res(-30.0), null)
        val a = assertThrows(IllegalStateException::class.java) { compute(broken) }
        assertTrue(a.message!!, a.message!!.contains("pesan galat palsu"))
        assertEquals(emptyList<String>(), leftovers())

        // Sumber kosong (0 frame): semua nol dan tidak ada render.
        val empty = FakeRender()
        val z = compute(ScriptedAnalysis(res(inf, inf, -120.0, 0)), empty)
        assertEquals(0.0, z.preGainDb, 0.0)
        assertEquals(0.0, z.normalizeGainDb, 0.0)
        assertEquals(0, empty.graphs.size)
    }

    @Test
    fun long_analyses_report_progress_and_only_keep_one_temporary_render() = runBlocking {
        val backend = FakeRender()
        val progress = mutableListOf<Float>()
        val analysis = ScriptedAnalysis(res(-24.0), res(-24.0), res(-17.0))
        AutoLevel.computeWith(backend, analysis, source, StudioPresetId.PODCAST_WARM, onProgress = { progress += it })
        assertEquals(1, backend.peakFiles)
        assertEquals(progress.sorted(), progress)
        assertTrue(progress.any { it > 0f && it < 1f })
        assertEquals(1f, progress.last())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun autolevel_computes_pregain_and_normalize_like_v1() {
        // input -30, pasca-HPF -28 LUFS puncak -20 dB: min(-20+28 = 8, 24, 6+20 = 26) = 8. Pasca-kompresor -22: +6.
        val render = FakeRender()
        val r = compute(ScriptedAnalysis(res(-30.0), res(-28.0, peak = -20.0), res(-22.0)), render)
        assertEquals(-30.0, r.inputLufs, 0.0)
        assertEquals(8.0, r.preGainDb, 1e-12)
        assertEquals(6.0, r.normalizeGainDb, 1e-12)
        // Graf tahap 1 = SOURCE, HPF, OUTPUT; tahap 2 = SOURCE sampai kompresor lalu OUTPUT dengan pre-gain 8 dB.
        assertEquals(3, render.graphs[0].first[1])
        assertEquals(8, render.graphs[1].first[1])
        assertEquals(0f, render.graphs[0].second[0] - 85f, 0f)  // HPF NATURAL_CLEAN 85 Hz
        assertEquals(8f, render.graphs[1].second[1], 0f)        // parameter Gain pra-penguatan
    }

    @Test
    fun autolevel_pregain_rules() {
        fun pre(lufs: Double, peak: Double): Double =
            compute(ScriptedAnalysis(res(-40.0), res(lufs, peak = peak), res(-16.0))).preGainDb
        assertEquals(6.0, pre(-30.0, 0.0), 1e-12)          // dijepit headroom puncak: 6 - 0
        assertEquals(0.0, pre(-30.0, 12.0), 1e-12)         // puncak sudah di atas +6 dB: headroom 0
        assertEquals(0.0, pre(-20.03, -10.0), 1e-12)       // 0,03 dB <= 0,05: tidak dipakai
        assertEquals(0.0, pre(-18.0, -10.0), 1e-12)        // sudah lebih keras dari target
        assertEquals(0.0, pre(-20.0, -10.0), 1e-12)        // tepat di target
        assertEquals(24.0, pre(-60.0, -80.0), 1e-12)       // dijepit maxPreGain 24
        assertEquals(24.0, pre(-60.0, inf), 1e-12)         // puncak -inf: headroom = maxPreGain
        assertEquals(0.0, pre(inf, -10.0), 1e-12)          // LUFS -inf
    }

    @Test
    fun autolevel_normalize_is_clamped() {
        fun norm(lufs: Double) = compute(ScriptedAnalysis(res(-30.0), res(-18.0), res(lufs))).normalizeGainDb
        assertEquals(24.0, norm(-60.0), 1e-12)   // -16 - (-60) = 44 -> 24
        assertEquals(-24.0, norm(10.0), 1e-12)   // -16 - 10 = -26 -> -24
        assertEquals(0.0, norm(-16.0), 1e-12)
        assertEquals(0.0, norm(inf), 1e-12)
        val custom = compute(
            ScriptedAnalysis(res(-30.0), res(-18.0), res(-23.0)),
            options = AutoLevelOptions(targetLufs = -14.0),
        )
        assertEquals(9.0, custom.normalizeGainDb, 1e-12)
    }

    @Test
    fun autolevel_auto_expander_threshold() {
        val on = AutoLevelOptions(autoExpanderThreshold = true)
        // Hasil ketiga dipakai sebagai ukuran sesudah pre-gain bila pre-gain aktif, selain itu sebagai ukuran pasca-kompresor.
        fun thr(lufs: Double, floor: Double, leveled: Double = floor + 8.0) = compute(
            ScriptedAnalysis(res(-40.0), res(lufs, peak = -20.0, floor = floor), res(-30.0, floor = leveled), res(-16.0)),
            options = on,
        ).expanderThresholdDb
        // lufs -28 -> pre 8; noise floor sesudah pre-gain -42 -> -36 -> dijepit -42.
        assertEquals(-42.0, thr(-28.0, -50.0), 1e-12)
        // lufs -18 (>= target) -> pre 0; floor -70 -> -64 -> dijepit -56.
        assertEquals(-56.0, thr(-18.0, -70.0), 1e-12)
        // lufs -18, floor -58 -> -52 tanpa penjepitan.
        assertEquals(-52.0, thr(-18.0, -58.0), 1e-12)
        // Noise floor -120 (kosong) atau -inf: -52.
        assertEquals(-52.0, thr(-18.0, -120.0), 1e-12)
        assertEquals(-52.0, thr(-18.0, inf), 1e-12)
        // Opsi mati: ambang preset.
        val off = compute(ScriptedAnalysis(res(-40.0), res(-18.0, floor = -58.0), res(-16.0)))
        assertEquals(-46.0, off.expanderThresholdDb, 0.0)
    }

    @Test
    fun autolevel_expander_floor_is_measured_after_pregain() {
        // v1 mengukur noise floor pada sinyal yang sudah dikali pre-gain. Jendela jeda sangat pelan (di bawah -105 dB) dibuang
        // pengukur, jadi floor sebelum gain + gain tidak sama dengan floor sesudah gain: jeda -112 dB + 12 dB = -100 dB ikut
        // terhitung di v1 (ambang -52), tetapi tidak di sebelum gain (floor -54,4 + 12 = -42,4, ambang -42).
        val on = AutoLevelOptions(autoExpanderThreshold = true)
        val render = FakeRender()
        val analysis = ScriptedAnalysis(
            res(-40.0),
            res(-32.0, peak = -30.0, floor = -54.4),   // pasca-HPF: pre-gain 12 dB
            res(-20.0, floor = -100.1),                // pasca-HPF dan pre-gain
            res(-16.0),                                // pasca-kompresor
        )
        val r = compute(analysis, render, options = on)
        assertEquals(12.0, r.preGainDb, 1e-12)
        assertEquals(-52.0, r.expanderThresholdDb, 1e-12)
        // Tiga render: HPF, HPF + pre-gain, lalu sampai kompresor.
        assertEquals(3, render.graphs.size)
        assertEquals(3, render.graphs[0].first[1])
        assertEquals(4, render.graphs[1].first[1])
        assertEquals(12f, render.graphs[1].second[1], 0f)
        assertEquals(8, render.graphs[2].first[1])
        assertEquals(emptyList<String>(), leftovers())

        // Tanpa pre-gain atau saat opsi mati, tidak ada render tambahan.
        val flat = FakeRender()
        compute(ScriptedAnalysis(res(-40.0), res(-18.0, floor = -58.0), res(-16.0)), flat, options = on)
        assertEquals(2, flat.graphs.size)
        val offRender = FakeRender()
        compute(ScriptedAnalysis(res(-40.0), res(-28.0, peak = -20.0), res(-16.0)), offRender)
        assertEquals(2, offRender.graphs.size)
    }
}
