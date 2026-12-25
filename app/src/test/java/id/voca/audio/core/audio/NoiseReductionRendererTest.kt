package id.voca.audio.core.audio

import id.voca.dsp.SampleSink
import id.voca.dsp.SampleSource
import id.voca.engine.NoiseReductionRequest
import id.voca.engine.PcmCacheReader
import id.voca.engine.PcmCacheWriter
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Renderer Noise Reduction dengan mesin denoiser palsu: model asli (sherpa-onnx, onnxruntime) tidak bisa jalan di JVM.
 * Yang diuji: downmix ke mid, penulisan mono, cache (pakai, basi, rusak), pembatalan, dan tanpa sisa berkas.
 */
class NoiseReductionRendererTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var cacheDir: File
    private lateinit var source: File
    private val request = NoiseReductionRequest(modelIndex = 2, attenuationLimitDb = 24f, wetMix = 0.8f)

    @Before
    fun setUp() {
        cacheDir = File(tmp.root, "cache")
        source = File(tmp.root, "source.fxpc")
    }

    private fun pattern(n: Int, seed: Int) = FloatArray(n) { ((it * 31 + seed) % 2001 - 1000) / 1000f }

    private fun writeSource(l: FloatArray, r: FloatArray?, modified: Long = 1_000_000L) {
        PcmCacheWriter(source, if (r == null) 1 else 2).use {
            it.write(l, r, l.size)
            it.finish()
        }
        source.setLastModified(modified)
    }

    /** Mesin palsu: membaca seluruh sumber per blok, mencatat masukannya, dan menulis `transform(blok)` ke sink. */
    private class FakeEngine(
        var result: SpeechDenoiseResult = SpeechDenoiseResult.Success,
        var transform: (FloatArray) -> FloatArray = { it },
        var blockSize: Int = 10_000,
        var progress: List<Float>? = null,
        var afterBlock: (Int) -> Unit = {},
        var dropLast: Int = 0,
    ) : SpeechDenoiseEngine {
        var calls = 0
        var lastRequest: NoiseReductionRequest? = null
        var lastTotal = -1L
        val received = ArrayList<Float>()

        override fun denoise(
            source: SampleSource,
            sink: SampleSink,
            request: NoiseReductionRequest,
            totalSamples: Long,
            onProgress: (Float) -> Unit,
            checkCancelled: () -> Unit,
        ): SpeechDenoiseResult {
            calls++
            lastRequest = request
            lastTotal = totalSamples
            val buffer = FloatArray(blockSize)
            var block = 0
            source.open().use { reader ->
                while (true) {
                    checkCancelled()
                    val n = reader.read(buffer)
                    if (n < 0) break
                    val chunk = buffer.copyOf(n)
                    chunk.forEach { received += it }
                    val out = transform(chunk)
                    sink.write(if (dropLast > 0 && out.size > dropLast) out.copyOf(out.size - dropLast) else out)
                    block++
                    progress?.getOrNull(block - 1)?.let(onProgress) ?: onProgress(received.size.toFloat() / totalSamples)
                    afterBlock(block)
                }
            }
            return result
        }
    }

    private fun renderer(engine: SpeechDenoiseEngine) = NoiseReductionRenderer(engine, cacheDir)

    private fun readCache(file: File): Triple<Long, FloatArray, FloatArray> =
        PcmCacheReader(file).use { r ->
            val l = FloatArray(r.frames.toInt())
            val rr = FloatArray(r.frames.toInt())
            var pos = 0
            val bl = FloatArray(4096)
            val br = FloatArray(4096)
            while (true) {
                val n = r.read(bl, br, 4096)
                if (n < 0) break
                System.arraycopy(bl, 0, l, pos, n)
                System.arraycopy(br, 0, rr, pos, n)
                pos += n
            }
            assertEquals(1, r.channels)
            Triple(r.frames, l, rr)
        }

    private fun leftovers() = cacheDir.list()?.toList() ?: emptyList()

    private fun success(o: NoiseReductionOutcome) = o as NoiseReductionOutcome.Success

    @Test
    fun refuses_to_run_inference_without_space_for_the_mono_cache() = runBlocking {
        writeSource(pattern(1000, 2), null)
        val engine = FakeEngine()
        val renderer = NoiseReductionRenderer(engine, cacheDir, freeBytes = { 1000L })
        assertTrue(renderer.render(source, request) {} is NoiseReductionOutcome.Failure)
        assertEquals(0, engine.calls)
        assertTrue(leftovers().isEmpty())
    }

    @Test
    fun opposite_stereo_channels_cancel_during_speech_cleanup() = runBlocking {
        val channel = pattern(1000, 7)
        writeSource(channel, FloatArray(channel.size) { -channel[it] })
        val engine = FakeEngine()
        success(renderer(engine).render(source, request) {})
        assertEquals(1000, engine.received.size)
        assertTrue(engine.received.all { it == 0f })
    }

    @Test
    fun cache_key_changes_with_model_identity() {
        writeSource(pattern(100, 1), null)
        val old = NoiseReductionRenderer(FakeEngine(), cacheDir) { "model-lama" }
        val new = NoiseReductionRenderer(FakeEngine(), cacheDir) { "model-baru" }
        assertNotEquals(old.cacheFileFor(source, request), new.cacheFileFor(source, request))
    }

    @Test
    fun non_finite_model_output_is_zeroed() = runBlocking {
        writeSource(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f), null)
        val engine = FakeEngine(transform = { block ->
            block.copyOf().also {
                it[1] = Float.NaN
                it[2] = Float.POSITIVE_INFINITY
            }
        })
        val out = success(renderer(engine).render(source, request) {})
        assertArrayEquals(floatArrayOf(0.1f, 0f, 0f, 0.4f), readCache(out.cacheFile).second, 0f)
    }

    @Test
    fun prune_removes_tmp_leftovers_and_oldest_first() {
        cacheDir.mkdirs()
        fun file(name: String, modified: Long) = File(cacheDir, name).also {
            it.writeBytes(ByteArray(1000))
            it.setLastModified(modified)
        }
        val leftover = file("nr-aa.fxpc.1.abc.tmp", 9_000_000L)
        val old = file("nr-old.fxpc", 1_000_000L)
        val recent = file("nr-new.fxpc", 2_000_000L)
        val other = file("lain.bin", 500_000L)

        renderer(FakeEngine()).pruneCache(maxBytes = 1000L)

        assertFalse(leftover.exists())
        assertFalse(old.exists())
        assertTrue(recent.exists())
        assertTrue("berkas di luar cache Noise Reduction tidak disentuh", other.exists())
    }

    @Test
    fun prune_keeps_the_newest_cache_even_when_larger_than_budget() {
        cacheDir.mkdirs()
        val old = File(cacheDir, "nr-old.fxpc").also {
            it.writeBytes(ByteArray(1000))
            it.setLastModified(1_000_000L)
        }
        val recent = File(cacheDir, "nr-new.fxpc").also {
            it.writeBytes(ByteArray(1000))
            it.setLastModified(2_000_000L)
        }

        renderer(FakeEngine()).pruneCache(maxBytes = 10L)

        assertFalse(old.exists())
        assertTrue(recent.exists())
    }

    @Test
    fun render_prunes_older_caches_over_budget() = runBlocking {
        cacheDir.mkdirs()
        writeSource(pattern(200, 1), null)
        val old = File(cacheDir, "nr-old.fxpc").also {
            it.writeBytes(ByteArray(1000))
            it.setLastModified(1_000_000L)
        }
        val renderer = NoiseReductionRenderer(FakeEngine(), cacheDir, maxCacheBytes = 500L)

        val out = success(renderer.render(source, request) {})

        assertTrue(out.cacheFile.exists())
        assertFalse(old.exists())
    }

    @Test
    fun cache_hit_counts_as_recent_use() = runBlocking {
        writeSource(pattern(100, 1), null)
        val engine = FakeEngine()
        val first = success(renderer(engine).render(source, request) {}).cacheFile
        first.setLastModified(2_000_000L)
        success(renderer(engine).render(source, request) {})
        assertTrue(first.lastModified() > 2_000_000L)
    }

    @Test
    fun downmixes_to_mid_and_writes_mono() {
        val l = pattern(30_000, 3)
        val r = pattern(30_000, 17)
        writeSource(l, r)
        val engine = FakeEngine(transform = { b -> FloatArray(b.size) { b[it] * 0.5f } })
        val out = success(runBlocking { renderer(engine).render(source, request) {} })
        assertEquals(30_000L, out.frames)
        assertFalse(out.cacheHit)
        assertEquals(1, engine.calls)
        assertEquals(request, engine.lastRequest)
        assertEquals(30_000L, engine.lastTotal)
        // Masukan mesin = (L + R) / 2 persis.
        val mid = FloatArray(30_000) { (l[it] + r[it]) * 0.5f }
        assertArrayEquals(mid, engine.received.toFloatArray(), 0f)
        // Keluaran mono = hasil denoiser; mesin audio yang menggandakannya ke dua kanal.
        val (frames, gotL) = readCache(out.cacheFile)
        assertEquals(30_000L, frames)
        assertArrayEquals(FloatArray(30_000) { mid[it] * 0.5f }, gotL, 0f)
        assertEquals(renderer(engine).cacheFileFor(source, request), out.cacheFile)
        assertEquals(listOf(out.cacheFile.name), leftovers())
    }

    @Test
    fun mono_source_passes_through_unchanged_to_engine() {
        val l = pattern(12_345, 5)
        writeSource(l, null)
        val engine = FakeEngine()
        success(runBlocking { renderer(engine).render(source, request) {} })
        assertArrayEquals(l, engine.received.toFloatArray(), 0f)
    }

    @Test
    fun cache_hit_skips_engine() {
        writeSource(pattern(20_000, 1), pattern(20_000, 2))
        val engine = FakeEngine()
        val first = success(runBlocking { renderer(engine).render(source, request) {} })
        assertFalse(first.cacheHit)
        val second = success(runBlocking { renderer(engine).render(source, request) {} })
        assertTrue(second.cacheHit)
        assertEquals(1, engine.calls)
        assertEquals(first.cacheFile, second.cacheFile)
        assertEquals(20_000L, second.frames)
    }

    @Test
    fun cache_invalidated_when_source_or_request_changes() {
        // Review Focus 7: sumber atau parameter berubah -> cache basi tidak dipakai.
        writeSource(pattern(20_000, 1), pattern(20_000, 2))
        val engine = FakeEngine()
        val base = renderer(engine)
        val baseName = base.cacheFileFor(source, request)
        success(runBlocking { base.render(source, request) {} })
        assertEquals(1, engine.calls)

        assertNotEquals(baseName, base.cacheFileFor(source, request.copy(wetMix = 0.5f)))
        assertNotEquals(baseName, base.cacheFileFor(source, request.copy(modelIndex = 3)))
        assertNotEquals(baseName, base.cacheFileFor(source, request.copy(attenuationLimitDb = 12f)))  // DPDFNet memakai batas
        // GTCRN (0) dan MossFormer (4) mengabaikan batas atenuasi, jadi kuncinya tidak berubah (sama dengan v1).
        for (model in listOf(0, 4)) {
            assertEquals(
                base.cacheFileFor(source, request.copy(modelIndex = model, attenuationLimitDb = 5f)),
                base.cacheFileFor(source, request.copy(modelIndex = model, attenuationLimitDb = 40f)),
            )
        }

        // lastModified berubah.
        source.setLastModified(source.lastModified() + 5_000)
        assertNotEquals(baseName, base.cacheFileFor(source, request))
        success(runBlocking { base.render(source, request) {} })
        assertEquals(2, engine.calls)

        // Panjang berubah.
        writeSource(pattern(20_001, 1), pattern(20_001, 2), modified = 9_000_000L)
        assertNotEquals(baseName, base.cacheFileFor(source, request))
        val rerun = success(runBlocking { base.render(source, request) {} })
        assertEquals(3, engine.calls)
        assertEquals(20_001L, rerun.frames)

        // Permintaan berbeda memanggil mesin lagi.
        success(runBlocking { base.render(source, request.copy(wetMix = 0.5f)) {} })
        assertEquals(4, engine.calls)
    }

    @Test
    fun stale_or_corrupt_cache_is_regenerated() {
        writeSource(pattern(20_000, 1), pattern(20_000, 2))
        val engine = FakeEngine()
        val r = renderer(engine)
        val cache = success(runBlocking { r.render(source, request) {} }).cacheFile
        assertEquals(1, engine.calls)

        // Lebih tua dari sumber: tidak dipakai.
        cache.setLastModified(source.lastModified() - 10_000)
        assertFalse(success(runBlocking { r.render(source, request) {} }).cacheHit)
        assertEquals(2, engine.calls)

        // Rusak (bukan cache sah): diganti.
        cache.writeBytes(ByteArray(100) { 7 })
        cache.setLastModified(System.currentTimeMillis())
        val fixed = success(runBlocking { r.render(source, request) {} })
        assertFalse(fixed.cacheHit)
        assertEquals(3, engine.calls)
        assertEquals(20_000L, readCache(fixed.cacheFile).first)

        // Frame tidak sama dengan sumber: diganti.
        PcmCacheWriter(cache, 2).use {
            it.write(FloatArray(5), FloatArray(5), 5)
            it.finish()
        }
        cache.setLastModified(System.currentTimeMillis())
        assertFalse(success(runBlocking { r.render(source, request) {} }).cacheHit)
        assertEquals(4, engine.calls)
    }

    @Test
    fun failure_leaves_no_cache() {
        writeSource(pattern(20_000, 1), pattern(20_000, 2))
        val reason = id.voca.audio.core.text.UiText.plain("model hilang")
        val engine = FakeEngine(result = SpeechDenoiseResult.Failure(reason))
        val out = runBlocking { renderer(engine).render(source, request) {} }
        assertEquals(NoiseReductionOutcome.Failure(reason), out)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun engine_exception_becomes_failure_without_leftovers() {
        writeSource(pattern(20_000, 1), pattern(20_000, 2))
        val engine = FakeEngine(afterBlock = { if (it == 1) throw IllegalStateException("onnx meledak") })
        val out = runBlocking { renderer(engine).render(source, request) {} }
        assertTrue(out.toString(), out is NoiseReductionOutcome.Failure)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun length_mismatch_is_failure() {
        writeSource(pattern(20_000, 1), pattern(20_000, 2))
        val engine = FakeEngine(dropLast = 100)
        val out = runBlocking { renderer(engine).render(source, request) {} }
        assertTrue(out.toString(), out is NoiseReductionOutcome.Failure)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun cancel_removes_partial() {
        writeSource(pattern(50_000, 1), pattern(50_000, 2))
        // 1) Mesin sendiri melempar CancellationException di tengah (seperti checkCancelled).
        val engine = FakeEngine(afterBlock = { if (it == 2) throw CancellationException("batal") })
        var caught: Throwable? = null
        try {
            runBlocking { renderer(engine).render(source, request) {} }
        } catch (e: CancellationException) {
            caught = e
        }
        assertTrue("CancellationException harus diteruskan", caught != null)
        assertEquals(emptyList<String>(), leftovers())

        // 2) Pembatalan coroutine mencapai mesin lewat checkCancelled.
        var reached = 0
        val engine2 = FakeEngine(blockSize = 5_000)
        var job: Job? = null
        engine2.afterBlock = { b ->
            reached = b
            if (b == 2) job!!.cancel()
        }
        var outcome: NoiseReductionOutcome? = null
        runBlocking {
            job = launch { outcome = renderer(engine2).render(source, request) {} }
            job!!.join()
        }
        assertTrue("render dibatalkan, tidak selesai", outcome == null)
        assertTrue("berhenti segera setelah dibatalkan (blok $reached dari 10)", reached in 2..3)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun empty_and_short_sources() {
        // 0 frame: gagal jelas, mesin tidak dipanggil, tidak ada cache.
        writeSource(FloatArray(0), FloatArray(0))
        val engine = FakeEngine()
        val empty = runBlocking { renderer(engine).render(source, request) {} }
        assertTrue(empty.toString(), empty is NoiseReductionOutcome.Failure)
        assertEquals(0, engine.calls)
        assertEquals(emptyList<String>(), leftovers())

        // 100 frame lolos.
        writeSource(pattern(100, 1), pattern(100, 2), modified = 2_000_000L)
        val short = success(runBlocking { renderer(engine).render(source, request) {} })
        assertEquals(100L, short.frames)
        assertEquals(1, engine.calls)
        assertEquals(100, engine.received.size)
        assertEquals(100L, readCache(short.cacheFile).first)
    }

    @Test
    fun unreadable_source_is_failure_without_engine_call() {
        source.writeBytes(ByteArray(500) { 3 })
        val engine = FakeEngine()
        val out = runBlocking { renderer(engine).render(source, request) {} }
        assertTrue(out.toString(), out is NoiseReductionOutcome.Failure)
        assertEquals(0, engine.calls)
        val missing = runBlocking { renderer(engine).render(File(tmp.root, "tidak-ada.fxpc"), request) {} }
        assertTrue(missing is NoiseReductionOutcome.Failure)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun progress_is_monotonic_and_ends_at_one() {
        writeSource(pattern(40_000, 1), pattern(40_000, 2))
        // Mesin melaporkan nilai yang mundur dan di luar rentang; yang diteruskan harus naik terus dalam 0..1.
        val engine = FakeEngine(progress = listOf(0.5f, 0.3f, 1.7f, -0.2f))
        val seen = ArrayList<Float>()
        success(runBlocking { renderer(engine).render(source, request) { seen += it } })
        assertTrue(seen.isNotEmpty())
        for (i in 1 until seen.size) assertTrue("naik terus: $seen", seen[i] >= seen[i - 1])
        assertTrue(seen.all { it in 0f..1f })
        assertEquals(1f, seen.last(), 0f)
        // Cache hit juga berakhir di 1.
        val hitSeen = ArrayList<Float>()
        assertTrue(success(runBlocking { renderer(engine).render(source, request) { hitSeen += it } }).cacheHit)
        assertEquals(1f, hitSeen.last(), 0f)
    }

    @Test
    fun cache_directory_is_created_and_request_is_not_mutated() {
        writeSource(pattern(1000, 1), pattern(1000, 2))
        assertFalse(cacheDir.exists())
        val engine = FakeEngine()
        success(runBlocking { renderer(engine).render(source, request) {} })
        assertTrue(cacheDir.isDirectory)
        assertEquals(NoiseReductionRequest(2, 24f, 0.8f), request)
    }

    @Test
    fun request_maps_to_denoise_options_by_model_order() {
        // modelIndex = urutan DenoiserModel (GTCRN_SIMPLE, DPDFNET_BASELINE, DPDFNET2_48K, DPDFNET8_16K, MF2_48K_INT8).
        val expected = listOf(
            DenoiserModel.GTCRN_SIMPLE, DenoiserModel.DPDFNET_BASELINE, DenoiserModel.DPDFNET2_48K,
            DenoiserModel.DPDFNET8_16K, DenoiserModel.MF2_48K_INT8,
        )
        assertEquals(expected, DenoiserModel.entries.toList())
        for ((i, model) in expected.withIndex()) {
            val o = NoiseReductionModels.optionsFor(NoiseReductionRequest(i, 18f, 0.6f))!!
            assertEquals(model, o.model)
            assertEquals(18f, o.attenuationLimitDb, 0f)
            assertEquals(0.6f, o.wetMix, 0f)
        }
        assertEquals(null, NoiseReductionModels.optionsFor(NoiseReductionRequest(-1, 18f, 0.6f)))
        assertEquals(null, NoiseReductionModels.optionsFor(NoiseReductionRequest(5, 18f, 0.6f)))
    }

    @Test
    fun cache_name_carries_the_source_name() {
        writeSource(pattern(100, 1), null)

        val name = NoiseReductionRenderer(FakeEngine(), cacheDir) { "model" }.cacheFileFor(source, request).name

        assertTrue(name, name.startsWith("nr-source.fxpc-"))
    }

    @Test
    fun two_requests_for_the_same_audio_run_the_model_once() = runBlocking {
        writeSource(pattern(100, 1), null)
        val running = AtomicInteger()
        val most = AtomicInteger()
        val engine = FakeEngine(
            afterBlock = {
                most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                Thread.sleep(150)
                running.decrementAndGet()
            },
        )
        val renderer = NoiseReductionRenderer(engine, cacheDir) { "model" }

        val outcomes = List(2) { async(Dispatchers.Default) { renderer.render(source, request) {} } }.awaitAll()

        assertEquals(1, engine.calls)
        assertEquals(1, most.get())
        assertTrue(outcomes.all { it is NoiseReductionOutcome.Success })
    }
}
