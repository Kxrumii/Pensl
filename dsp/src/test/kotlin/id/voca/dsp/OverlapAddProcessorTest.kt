package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.abs

class OverlapAddProcessorTest {
    private val sampleRate = 16_000

    private fun noise(n: Int, seed: Long = 1L): FloatArray {
        val rnd = Random(seed)
        return FloatArray(n) { (rnd.nextDouble() * 1.6 - 0.8).toFloat() }
    }

    private fun run(input: FloatArray, window: Int, overlap: Int, fn: (FloatArray) -> FloatArray): Pair<FloatArray, Int> {
        val sink = ArraySampleSink()
        var windows = 0
        OverlapAddProcessor.process(
            source = ArraySampleSource(input, sampleRate),
            sink = sink,
            windowSamples = window,
            overlapSamples = overlap,
            beforeWindow = { windows++ },
            windowFn = fn,
        )
        return sink.toFloatArray() to windows
    }

    @Test
    fun identityKeepsSignalForAnyLengthAroundWindowBoundaries() {
        val window = 1_000
        val overlap = 100
        val step = window - overlap
        for (n in listOf(0, 1, 99, 100, 101, 999, 1_000, 1_001, 1_000 + step, 1_000 + step + 1, 3 * step + 50, 10_007)) {
            val input = noise(n)
            val (out, _) = run(input, window, overlap) { it.copyOf() }
            assertEquals("n=$n panjang", input.size, out.size)
            for (i in input.indices) assertEquals("n=$n i=$i", input[i], out[i], 1e-6f)
        }
    }

    @Test
    fun shortSignalIsProcessedInOneWindowExactlyLikeWholeSignal() {
        val input = noise(800)
        val (out, windows) = run(input, 1_000, 100) { w -> FloatArray(w.size) { w[it] * 0.5f } }
        assertEquals(1, windows)
        for (i in input.indices) assertEquals(input[i] * 0.5f, out[i], 0f)
    }

    @Test
    fun differentGainPerWindowIsCrossfadedWithoutJumpsAtSeams() {
        val input = FloatArray(20_000) { 0.5f }
        var call = 0
        val (out, windows) = run(input, 1_000, 200) { w ->
            val gain = if (call++ % 2 == 0) 1.0f else 0.6f
            FloatArray(w.size) { w[it] * gain }
        }
        assertTrue(windows > 10)
        assertEquals(input.size, out.size)
        var maxJump = 0.0
        for (i in 1 until out.size) maxJump = maxOf(maxJump, abs(out[i] - out[i - 1]).toDouble())
        // Beda gain 0.2 (0.5 * 0.4) dilunakkan lewat 200 sampel: lompatan per sampel kecil, bukan satu loncatan.
        assertTrue("lompatan maksimum $maxJump", maxJump < 0.005)
    }

    @Test
    fun windowFnLengthMismatchIsRejected() {
        val ex = runCatching { run(noise(3_000), 1_000, 100) { it.copyOf(it.size - 1) } }.exceptionOrNull()
        assertTrue(ex is IllegalArgumentException)
    }

    @Test
    fun wavFileStreamsRoundTripLikeWavCodec() {
        val dir = File(System.getProperty("java.io.tmpdir"), "voca-stream-${System.nanoTime()}").apply { mkdirs() }
        try {
            val samples = noise(23_457, seed = 5L)
            val reference = File(dir, "ref.wav")
            WavCodec.writeMono16Bit(reference, samples, sampleRate)

            val streamed = File(dir, "stream.wav")
            Wav16StreamSink(streamed, sampleRate).use { sink ->
                var off = 0
                for (chunk in intArrayOf(1, 999, 10_000)) {
                    val end = minOf(off + chunk, samples.size)
                    sink.write(samples.copyOfRange(off, end)); off = end
                }
                sink.write(samples.copyOfRange(off, samples.size))
            }
            assertTrue("berkas WAV hasil streaming harus identik", reference.readBytes().contentEquals(streamed.readBytes()))

            val source = WavStreamSource(reference)
            assertEquals(sampleRate, source.sampleRate)
            assertEquals(samples.size.toLong(), source.sampleCount)
            val expected = WavCodec.readMono16Bit(reference).samples
            val sink = ArraySampleSink()
            source.open().use { reader ->
                val buf = FloatArray(4_001)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    sink.write(buf.copyOf(n))
                }
            }
            assertTrue(expected.contentEquals(sink.toFloatArray()))

            val raw = File(dir, "x.f32")
            RawFloatFileSink(raw).use { it.write(samples) }
            val back = ArraySampleSink()
            RawFloatFileSource(raw, sampleRate).open().use { r ->
                val buf = FloatArray(5_000)
                while (true) { val n = r.read(buf); if (n < 0) break; back.write(buf.copyOf(n)) }
            }
            assertTrue(samples.contentEquals(back.toFloatArray()))
        } finally {
            dir.deleteRecursively()
        }
    }
}
