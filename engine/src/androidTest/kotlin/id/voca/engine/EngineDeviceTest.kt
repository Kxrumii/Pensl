package id.voca.engine

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import id.voca.dsp.LoudnessNormalizer
import id.voca.dsp.NoiseFloorAnalyzer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tes perangkat mesin audio. Dijalankan di HP (Task 10), bukan di emulator: mengukur xrun, capture real-time,
 * dan pembukaan ulang stream butuh perangkat audio sungguhan. Tidak menyentuh data aplikasi lain.
 */
@RunWith(AndroidJUnit4::class)
class EngineDeviceTest {
    private lateinit var dir: File
    private val engines = mutableListOf<AudioEngine>()

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        dir = File(ctx.cacheDir, "engine-device-test").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    @After
    fun tearDown() {
        engines.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun newEngine() = AudioEngine().also { engines += it }

    private fun noiseSource(seconds: Int, name: String = "src.fxpc", seed: Int = 1): Pair<File, Int> {
        val frames = seconds * 48_000
        var s = seed
        fun next(): Float {
            s = s * 1664525 + 1013904223
            return ((s ushr 8).toFloat() / 8388608f - 1f) * 0.5f
        }
        val l = FloatArray(frames) { next() }
        val r = FloatArray(frames) { next() }
        val f = File(dir, name)
        PcmCache.write(f, l, r)
        return f to frames
    }

    /** Nilai [p] menimpa parameter awal; sisanya memakai bawaan. */
    private fun node(id: Int, t: NodeType, vararg p: Float) = NodeSpec(id, t, false, t.defaults().also { p.copyInto(it) })

    /** Gain + Pan di satu cabang, Delay di cabang lain, bertemu di Mix. */
    private fun parityGraph() = GraphSpec(
        listOf(
            node(0, NodeType.SOURCE),
            node(1, NodeType.GAIN, -3f),
            node(2, NodeType.PAN, 0.4f),
            node(3, NodeType.DELAY, 120f, 0.5f, 0.4f),
            node(4, NodeType.MIX),
            node(5, NodeType.OUTPUT),
        ),
        listOf(
            EdgeSpec(0, 1), EdgeSpec(1, 2), EdgeSpec(2, 4, 0),
            EdgeSpec(0, 3), EdgeSpec(3, 4, 1), EdgeSpec(4, 5),
        ),
    )

    /** Rantai 40 node (38 efek) campuran Gain, Pan, Delay, dan Mix. */
    private fun largeGraph(): GraphSpec {
        val nodes = mutableListOf(node(0, NodeType.SOURCE))
        val edges = mutableListOf<EdgeSpec>()
        var prev = 0
        for (i in 1..38) {
            val t = when (i % 4) {
                0 -> NodeType.DELAY
                1 -> NodeType.GAIN
                2 -> NodeType.PAN
                else -> NodeType.MIX
            }
            nodes += node(i, t)
            edges += EdgeSpec(prev, i, 0)
            prev = i
        }
        nodes += node(39, NodeType.OUTPUT)
        edges += EdgeSpec(prev, 39, 0)
        return GraphSpec(nodes, edges)
    }

    /** Mencatat statistik apa adanya ke logcat (tag EngineDevice) untuk dokumentasi hasil uji. */
    @Test
    fun resamplerThroughJniKeepsLengthAndLevel() {
        val input = FloatArray(44_100 * 2) { 0.5f }
        var frames = 0
        var middle = 0f
        AudioResampler(44_100, 48_000, 2).use { r ->
            val out = r.process(input, 44_100)
            if (out.isNotEmpty()) middle = out[out.size / 2]
            frames = (out.size + r.finish().size) / 2
        }
        assertEquals(48_000, frames)
        assertEquals(0.5f, middle, 1e-3f)
    }

    private fun log(test: String, s: EngineStats) = Log.i(
        "EngineDevice",
        "$test callbacks=${s.callbacks} avgUs=${"%.1f".format(s.avgMicros)} maxUs=${"%.1f".format(s.maxMicros)} " +
            "underrun=${s.underrunFrames} xruns=${s.xruns} pos=${s.positionFrames} rate=${s.sampleRate} " +
            "burst=${s.framesPerBurst} buffer=${s.bufferFrames} latencyMs=${"%.1f".format(s.latencyMs)} api=${s.audioApi} " +
            "perf=${s.performanceMode} share=${s.sharingMode} reopen=${s.reopenCount} " +
            "graphLatency=${s.graphLatencyFrames} graphTail=${s.graphTailFrames}",
    )

    private fun waitFor(timeoutMs: Long, cond: () -> Boolean): Boolean {
        val end = System.nanoTime() + timeoutMs * 1_000_000
        while (System.nanoTime() < end) {
            if (cond()) return true
            Thread.sleep(20)
        }
        return cond()
    }

    @Test
    fun playbackContinuesAfterTheOutputIsSuspended() {
        val (source, _) = noiseSource(seconds = 5, name = "suspend.fxpc")
        val engine = newEngine()
        engine.loadSource(source)
        engine.setGraph(parityGraph())
        engine.play()
        assertTrue(waitFor(3_000) { engine.stats().positionFrames > 4_800 })

        engine.suspendOutput()
        val stoppedAt = engine.stats().positionFrames
        engine.play()

        assertTrue(waitFor(3_000) { engine.stats().positionFrames > stoppedAt + 4_800 })
    }

    @Test
    fun nativeParamTablesMatchKotlin() {
        for (t in NodeType.entries) {
            if (t == NodeType.SOURCE || t == NodeType.OUTPUT || t.kotlinOnly) continue  // Kotlin-only tidak dikenal mesin
            assertEquals("jumlah parameter ${t.name}", t.params.size, NativeEngine.paramCount(t.id))
            val info = NativeEngine.paramInfo(t.id)
            assertNotNull("paramInfo ${t.name}", info)
            assertEquals("panjang paramInfo ${t.name}", t.params.size * 3, info!!.size)
            t.params.forEachIndexed { i, def ->
                assertEquals("${t.name}.${def.name} default", def.default, info[i * 3], 0f)
                assertEquals("${t.name}.${def.name} min", def.min, info[i * 3 + 1], 0f)
                assertEquals("${t.name}.${def.name} max", def.max, info[i * 3 + 2], 0f)
            }
        }
        assertEquals(-1, NativeEngine.paramCount(NodeType.NOISE_REDUCTION.id))  // dan memang ditolak mesin
        assertEquals(-1, NativeEngine.paramCount(9999))
        assertNull(NativeEngine.paramInfo(9999))
    }

    @Test
    fun captureMatchesOfflineRender() {
        val (src, frames) = noiseSource(5)
        val graph = parityGraph()
        val outWav = File(dir, "offline.wav")
        val outcome = runBlocking { OfflineExport.render(graph, src, outWav) }
        assertTrue("render offline: $outcome", outcome is RenderOutcome.Success)
        val wav = ByteBuffer.wrap(outWav.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val offline = FloatArray((wav.capacity() - 44) / 4)
        wav.position(44)
        for (i in offline.indices) offline[i] = wav.getFloat()

        val engine = newEngine()
        val want = 2 * 48_000
        val extra = 4096  // ruang untuk latensi graf
        engine.enableCapture(want + extra)
        engine.loadSource(src)
        assertTrue(engine.setGraph(graph).isEmpty())
        engine.play()
        val inter = FloatArray((want + extra) * 2)
        var got = 0
        val tmp = FloatArray(8192 * 2)
        assertTrue(
            "capture tidak penuh",
            waitFor(15_000) {
                val n = engine.readCapture(tmp, 8192)
                if (n > 0 && got + n <= want + extra) {
                    System.arraycopy(tmp, 0, inter, got * 2, n * 2)
                    got += n
                }
                got >= want + extra
            },
        )
        val stats = engine.stats()
        log("capture", stats)
        assertEquals("underrun saat capture", 0L, stats.underrunFrames)
        val latency = stats.graphLatencyFrames
        var mismatches = 0
        for (i in 0 until want) {
            val l = inter[(latency + i) * 2]
            val r = inter[(latency + i) * 2 + 1]
            // Offline berupa interleaved L,R juga (WAV).
            if (l.toRawBits() != offline[i * 2].toRawBits() || r.toRawBits() != offline[i * 2 + 1].toRawBits()) mismatches++
        }
        assertEquals("frame berbeda antara capture real-time dan render offline (sumber $frames frame)", 0, mismatches)
    }

    @Test
    fun noXrunsWithLargeGraphFor10Seconds() {
        val (src, frames) = noiseSource(5)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setLoop(0, frames.toLong()))
        assertTrue(engine.setGraph(largeGraph()).isEmpty())
        engine.play(2)
        Thread.sleep(10_000)
        val s = engine.stats()
        log("large40", s)
        assertEquals("xruns", 0, s.xruns)
        assertTrue("callbacks=${s.callbacks}", s.callbacks > 1500)
    }

    /**
     * Gate Tahap 2: graf preset studio penuh (9 node) diputar 10 detik di buffer 2x burst tanpa xrun, dan rata-rata
     * waktu callback di bawah 25% anggaran (frame per burst / sample rate). Parameter AutoLevel diisi nilai tidak nol
     * supaya semua node benar-benar bekerja.
     */
    @Test
    fun presetGraphRunsWithoutXruns() {
        val (src, frames) = noiseSource(5)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setLoop(0, frames.toLong()))
        val graph = StudioPresets.graph(StudioPresetId.PODCAST_WARM, AutoLevelResult(-30.0, 6.0, -45.0, 3.0))
        assertTrue(engine.setGraph(graph).isEmpty())
        engine.play(2)
        Thread.sleep(1_000)
        val early = engine.stats()
        Thread.sleep(9_000)
        val s = engine.stats()
        log("preset9-1s", early)
        log("preset9", s)
        val budgetMicros = s.framesPerBurst * 1_000_000.0 / s.sampleRate
        Log.i("EngineDevice", "preset9 budgetUs=${"%.1f".format(budgetMicros)} avgShare=${"%.3f".format(s.avgMicros / budgetMicros)}")
        // Awal putar (sumber belum terisi penuh) boleh menghasilkan satu xrun dan underrun dua burst di Infinix; itu dicatat di
        // log. Setelah detik pertama, termasuk di loop wrap, keduanya tidak boleh bertambah.
        assertTrue("xruns awal ${early.xruns}", early.xruns <= 1)
        assertEquals("xruns bertambah setelah detik pertama", early.xruns, s.xruns)
        assertEquals("underrun bertambah setelah detik pertama", early.underrunFrames, s.underrunFrames)
        assertTrue("callbacks=${s.callbacks}", s.callbacks > 1500)
        assertTrue("rata-rata ${s.avgMicros} us melewati 25% anggaran $budgetMicros us", s.avgMicros < 0.25 * budgetMicros)
    }

    /** SOURCE -> nodes[0] -> nodes[1] -> ... -> OUTPUT; id node mengikuti urutan. */
    private fun series(vararg nodes: NodeSpec): GraphSpec {
        val all = listOf(node(0, NodeType.SOURCE)) + nodes + node(nodes.size + 1, NodeType.OUTPUT)
        return GraphSpec(all, (0 until all.size - 1).map { EdgeSpec(it, it + 1) })
    }

    /** Putar graf dengan buffer 2x burst; kembalikan statistik pada detik pertama dan di akhir. */
    private fun measure(name: String, graph: GraphSpec, seconds: Int): Pair<EngineStats, EngineStats> {
        val (src, frames) = noiseSource(5)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setLoop(0, frames.toLong()))
        // Pengukuran panjang dengan sinyal uji tetap menggerakkan DSP pada level normal.
        // Redam hanya keluaran menuju speaker, tanpa mengubah volume perangkat.
        val quiet = InstrumentationRegistry.getArguments().getString("quietOutput") == "true"
        val measuredGraph = if (quiet) {
            val output = graph.nodes.single { it.type == NodeType.OUTPUT }
            val id = graph.nodes.maxOf { it.id } + 1
            GraphSpec(
                graph.nodes + NodeSpec(id, NodeType.GAIN, params = floatArrayOf(-60f)),
                graph.edges.map { if (it.to == output.id) it.copy(to = id) else it } + EdgeSpec(id, output.id),
            )
        } else graph
        assertEquals(name, emptyList<GraphError>(), engine.setGraph(measuredGraph))
        engine.play(2)
        Thread.sleep(1_000)
        val early = engine.stats()
        // Uji panjang dipecah per menit supaya arah beban dan xrun (mis. saat HP memanas) ikut tercatat.
        var left = seconds - 1
        while (left > 0) {
            val step = minOf(left, 60)
            Thread.sleep(step * 1_000L)
            left -= step
            if (left > 0) {
                val now = engine.stats()
                Log.i("EngineDevice", "cost $name sisaDetik=$left avgUs=${"%.1f".format(now.avgMicros)} xruns=${now.xruns}")
            }
        }
        val s = engine.stats()
        engine.close()
        engines -= engine
        val budget = s.framesPerBurst * 1_000_000.0 / s.sampleRate
        Log.i(
            "EngineDevice",
            "cost $name avgUs=${"%.1f".format(s.avgMicros)} maxUs=${"%.1f".format(s.maxMicros)} " +
                "budgetUs=${"%.1f".format(budget)} avgShare=${"%.3f".format(s.avgMicros / budget)} " +
                "xrunsEarly=${early.xruns} xruns=${s.xruns} underrunEarly=${early.underrunFrames} underrun=${s.underrunFrames} " +
                "latency=${s.graphLatencyFrames}",
        )
        return early to s
    }

    /** Beban tiap node kreatif sendirian. Hanya mencatat angka ke logcat; gate ada di tes graf. */
    @Test
    fun creativeNodeCost() {
        // Pitch diberi transposisi bukan nol supaya jalur pemetaan frekuensi ikut bekerja.
        val cases = listOf(
            "gain" to node(1, NodeType.GAIN, -3f),
            "saturation" to node(1, NodeType.SATURATION, 15f),
            "tremolo" to node(1, NodeType.TREMOLO),
            "filter" to node(1, NodeType.FILTER, 0f, 900f, 2f, 0.3f, 1.5f),
            "chorus" to node(1, NodeType.CHORUS),
            "doubler" to node(1, NodeType.DOUBLER),
            "delay" to node(1, NodeType.DELAY, 300f, 0.5f, 0.4f, 1f, 200f, 6000f, 0.3f),
            "reverb" to node(1, NodeType.REVERB),
            "pitch-granular" to node(1, NodeType.PITCH, 4f),
            "pitch-signalsmith" to node(1, NodeType.PITCH_HQ, 4f),
            // size, decayS, damping, amount, direction, mix, algorithm, duck
            "shimmer-granular-naik" to node(1, NodeType.SHIMMER, 0.7f, 4f, 0.4f, 0.5f, 0f, 0.4f, 0f),
            "shimmer-signalsmith-naik" to node(1, NodeType.SHIMMER, 0.7f, 4f, 0.4f, 0.5f, 0f, 0.4f, 1f),
            "shimmer-signalsmith-dua-arah" to node(1, NodeType.SHIMMER, 0.7f, 4f, 0.4f, 0.5f, 2f, 0.4f, 1f),
            "pendar" to node(1, NodeType.PENDAR),
        )
        for ((name, n) in cases) {
            val (_, s) = measure(name, series(n), 5)
            assertTrue("$name: callbacks=${s.callbacks}", s.callbacks > 500)
        }
    }

    /** Graf bercabang berisi efek kreatif; [shimmerAlgorithm] 0 = granular, 1 = Signalsmith. */
    private fun creativeGraph(shimmerAlgorithm: Float) = GraphSpec(
            listOf(
                node(0, NodeType.SOURCE),
                node(1, NodeType.CHORUS),
                node(2, NodeType.SHIMMER, 0.7f, 4f, 0.4f, 0.5f, 0f, 0.4f, shimmerAlgorithm),
                node(3, NodeType.DOUBLER),
                node(4, NodeType.DELAY, 300f, 0.45f, 0.35f, 1f, 200f, 6000f),
                node(5, NodeType.FILTER, 0f, 4000f),
                node(6, NodeType.MIX),
                node(7, NodeType.SATURATION, 9f),
                node(8, NodeType.REVERB),
                node(9, NodeType.LIMITER),
                node(10, NodeType.OUTPUT),
            ),
            listOf(
                EdgeSpec(0, 1), EdgeSpec(1, 2), EdgeSpec(2, 6, 0),
                EdgeSpec(0, 3), EdgeSpec(3, 4), EdgeSpec(4, 5), EdgeSpec(5, 6, 1),
                EdgeSpec(6, 7), EdgeSpec(7, 8), EdgeSpec(8, 9), EdgeSpec(9, 10),
            ),
        )

    /**
     * Gate Tahap 3c (D-084): preset Pendar diputar tanpa xrun sesudah detik pertama, dengan rata-rata callback di
     * bawah 70% anggaran. Batasnya longgar karena angka di callback ikut clock CPU yang turun saat beban ringan.
     * Untuk menutup gate, jalankan 10 menit dengan argumen instrumentasi `soakSeconds=600`; bawaannya 10 detik.
     */
    @Test
    fun creativeGraphRunsWithoutXruns() {
        val seconds = InstrumentationRegistry.getArguments().getString("soakSeconds")?.toInt() ?: 10
        val (early, s) = measure("preset-pendar", CreativePresets.pendar(), seconds)
        val budget = s.framesPerBurst * 1_000_000.0 / s.sampleRate
        assertEquals("xruns bertambah setelah detik pertama", early.xruns, s.xruns)
        assertEquals("underrun bertambah setelah detik pertama", early.underrunFrames, s.underrunFrames)
        assertTrue("rata-rata ${s.avgMicros} us melewati 70% anggaran $budget us", s.avgMicros < 0.7 * budget)
    }

    /** Graf kreatif Tahap 3 dengan shimmer granular, sebagai pembanding antarsesi. Hanya dicatat. */
    @Test
    fun creativeGraphGranularCost() {
        measure("graf-kreatif", creativeGraph(0f), 10)
    }

    /**
     * Graf kreatif Tahap 3 dengan shimmer Signalsmith. Hanya dicatat: di Infinix rata-ratanya sekitar 60% anggaran,
     * di atas batas gate, dan keputusannya masih terbuka.
     */
    @Test
    fun creativeGraphSignalsmithCost() {
        measure("graf-kreatif-signalsmith", creativeGraph(1f), 10)
    }

    /** Kasus berat yang diizinkan validator: dua shimmer Signalsmith, atau dua Pendar, semuanya dua arah. Hanya dicatat. */
    @Test
    fun creativeWorstCaseCost() {
        val shimmer = floatArrayOf(0.7f, 4f, 0.4f, 0.5f, 2f, 0.4f, 1f)
        measure(
            "dua-shimmer-signalsmith-dua-arah",
            series(node(1, NodeType.SHIMMER, *shimmer), node(2, NodeType.SHIMMER, *shimmer), node(3, NodeType.LIMITER)),
            10,
        )
        // drift, width, tail, bright, blend, mix, shimmer, direction
        val pendar = floatArrayOf(0.45f, 0.7f, 8f, 0.7f, 0.5f, 0.5f, 0.88f, 2f)
        measure(
            "dua-pendar-dua-arah",
            series(node(1, NodeType.PENDAR, *pendar), node(2, NodeType.PENDAR, *pendar), node(3, NodeType.LIMITER)),
            10,
        )
    }

    @Test
    fun closeWhilePlayingDoesNotCrash() {
        val (src, _) = noiseSource(2)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setGraph(parityGraph()).isEmpty())
        engine.play()
        Thread.sleep(300)
        engine.close()
    }

    @Test
    fun doubleCloseIsSafe() {
        val engine = newEngine()
        engine.close()
        engine.close()
    }

    @Test
    fun streamReopenKeepsPositionAndGraph() {
        val (src, _) = noiseSource(10)
        val engine = newEngine()
        engine.loadSource(src)
        val graph = parityGraph()
        assertTrue(engine.setGraph(graph).isEmpty())
        engine.play()
        Thread.sleep(600)
        val before = engine.stats()
        assertTrue("posisi harus maju sebelum uji", before.positionFrames > 0)
        engine.debugForceReopen()
        assertTrue("stream tidak dibuka ulang", waitFor(5_000) { engine.stats().reopenCount >= 1 && engine.stats().running })
        Thread.sleep(500)
        val after = engine.stats()
        log("reopen-before", before)
        log("reopen-after", after)
        assertTrue("posisi kembali ke nol: ${before.positionFrames} -> ${after.positionFrames}", after.positionFrames > before.positionFrames)
        assertEquals("graf berubah setelah buka ulang", before.graphTailFrames, after.graphTailFrames)
        assertTrue("callback tidak berjalan lagi", after.callbacks > before.callbacks)
        engine.meters()  // buang puncak lama
        Thread.sleep(300)
        assertTrue("graf tidak menghasilkan suara setelah buka ulang", engine.meters().peakL > 0f)
    }

    @Test
    fun bufferGrowsOnXrunsAndIsBounded() {
        val (src, _) = noiseSource(10)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setGraph(parityGraph()).isEmpty())
        engine.play(2)
        Thread.sleep(400)
        val start = engine.stats()
        assertTrue(start.framesPerBurst > 0)
        val max = 4 * start.framesPerBurst
        repeat(8) {
            engine.debugInjectXruns(3)
            Thread.sleep(320)  // lebih lama dari interval polling 250 ms
            assertTrue("buffer melewati 4x burst", engine.stats().bufferFrames <= max)
        }
        val end = engine.stats()
        log("buffer-start", start)
        log("buffer-end", end)
        assertTrue("buffer tidak membesar: ${start.bufferFrames} -> ${end.bufferFrames}", end.bufferFrames > start.bufferFrames)
        assertEquals("buffer harus berhenti di 4x burst", max, end.bufferFrames)
    }

    @Test
    fun playWhileStreamIsReopeningStillStartsPlayback() {
        // Review akhir, temuan 2: play() saat stream sedang dibuka ulang dulu melempar "stream sudah berjalan".
        val (src, _) = noiseSource(10)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setGraph(parityGraph()).isEmpty())
        engine.play()
        Thread.sleep(400)
        engine.pause()
        engine.debugHoldReopen(1_200)
        engine.debugForceReopen()
        assertTrue("stream tidak sempat tertutup", waitFor(2_000) { !engine.stats().running })
        engine.play()  // jangan melempar
        assertTrue("stream tidak dibuka ulang", waitFor(5_000) { engine.stats().running && engine.stats().reopenCount >= 1 })
        val at = engine.stats().positionFrames
        Thread.sleep(500)
        assertTrue("pemutaran tidak jalan setelah buka ulang", engine.stats().positionFrames > at)
    }

    @Test
    fun enableCaptureAfterPlayIsRejected() {
        val (src, _) = noiseSource(2)
        val engine = newEngine()
        engine.loadSource(src)
        assertTrue(engine.setGraph(parityGraph()).isEmpty())
        engine.enableCapture(1000)  // sebelum play: boleh
        engine.play()
        assertThrows(IllegalStateException::class.java) { engine.enableCapture(1_000_000) }
    }

    @Test
    fun analyzeMatchesDsp() {
        // 8 detik sintetis: dua level berbeda supaya gerbang relatif dan persentil noise floor bekerja.
        val frames = 8 * 48_000
        var seed = 99
        val x = FloatArray(frames) { i ->
            seed = seed * 1664525 + 1013904223
            val noise = (seed ushr 8).toDouble() / 8388608.0 - 1.0
            val level = if (i < frames / 2) 0.02 else 0.4
            (level * (0.8 * Math.sin(2.0 * Math.PI * 220.0 * i / 48_000.0) + 0.05 * noise)).toFloat()
        }
        val f = File(dir, "analysis.fxpc")
        PcmCache.write(f, x)

        val r = NativeEngine.analyze(f.path, 0, -1, true, truePeak = true)
        assertNotNull(NativeEngine.analyzeError(), r)
        val got = AnalysisResult(r!![0], r[1], r[2], r[3], r[4].toLong(), r[5])
        val lufs = LoudnessNormalizer.measureIntegratedLufs(x, 48_000)
        val floor = NoiseFloorAnalyzer.measureNoiseFloorDb(x, 48_000)
        val tone = NoiseFloorAnalyzer.measureRoomToneDb(x, 48_000)
        val peak = x.maxOf { Math.abs(it.toDouble()) }
        assertEquals(frames.toLong(), got.frames)
        assertEquals(lufs, got.lufs, 0.01)
        assertEquals(20.0 * Math.log10(peak), got.peakDb, 0.05)
        // Puncak antarsampel tidak pernah di bawah puncak sampel, dan untuk sinyal ini hanya sedikit di atasnya.
        assertTrue("true peak ${got.truePeakDb}", got.truePeakDb in (got.peakDb - 0.001)..(got.peakDb + 1.0))
        assertEquals(floor, got.noiseFloorDb, 0.05)
        assertEquals(tone, got.roomToneDb, 0.05)
    }

    @Test
    fun analyzeReportsErrorForMissingFile() {
        assertNull(NativeEngine.analyze(File(dir, "tidak-ada.fxpc").path, 0, -1, true, truePeak = false))
        assertTrue(NativeEngine.analyzeError().isNotEmpty())
    }
}
