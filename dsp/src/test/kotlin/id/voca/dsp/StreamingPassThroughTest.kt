package id.voca.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class StreamingPassThroughTest {
    private val sampleRate = 48_000

    private fun tone(seconds: Double, amplitude: Float): FloatArray =
        FloatArray((seconds * sampleRate).toInt()) { i ->
            (amplitude * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
        }

    @Test
    fun signalWithinRangeIsCopiedUnchanged() {
        val input = tone(2.0, 0.5f)
        val sink = ArraySampleSink()
        val result = StreamingPassThrough.copy(ArraySampleSource(input, sampleRate), sink, blockSamples = 7_001)
        assertArrayEquals(input, sink.toFloatArray(), 0f)
        assertEquals(input.size.toLong(), result.sampleCount)
        assertEquals(0L, result.clippedSamples)
        // Nada 0,5 penuh skala: puncak sekitar -6 dBFS.
        assertEquals(-6.02, result.peakDb, 0.05)
    }

    @Test
    fun loudnessMatchesBatchMeter() {
        val input = tone(3.0, 0.3f)
        val result = StreamingPassThrough.copy(ArraySampleSource(input, sampleRate), ArraySampleSink())
        val expected = LoudnessNormalizer.measureIntegratedLufs(input, sampleRate)
        assertEquals(expected, result.outputLufs, 0.05)
    }

    @Test
    fun overshootIsClampedAndCounted() {
        val input = tone(1.0, 1.4f)
        val sink = ArraySampleSink()
        val result = StreamingPassThrough.copy(ArraySampleSource(input, sampleRate), sink)
        val out = sink.toFloatArray()
        assertTrue(out.all { it in -1.0f..1.0f })
        assertTrue(result.clippedSamples > 0)
        assertEquals(0.0, result.peakDb, 0.001)
    }

    @Test
    fun silenceGivesNegativeInfinityAndEmptyInputIsHandled() {
        val silent = StreamingPassThrough.copy(ArraySampleSource(FloatArray(sampleRate), sampleRate), ArraySampleSink())
        assertEquals(Double.NEGATIVE_INFINITY, silent.outputLufs, 0.0)
        assertEquals(Double.NEGATIVE_INFINITY, silent.peakDb, 0.0)
        val empty = StreamingPassThrough.copy(ArraySampleSource(FloatArray(0), sampleRate), ArraySampleSink())
        assertEquals(0L, empty.sampleCount)
    }

    @Test
    fun progressGoesFromZeroToOneAndCancelStopsWriting() {
        val input = tone(4.0, 0.4f)
        val fractions = mutableListOf<Float>()
        StreamingPassThrough.copy(
            ArraySampleSource(input, sampleRate), ArraySampleSink(), blockSamples = 12_000,
            progress = StreamingProgress(input.size.toLong(), { _, count, f -> assertEquals(1, count); fractions += f }),
        )
        assertEquals(0f, fractions.first(), 0f)
        assertEquals(1f, fractions.last(), 1e-4f)
        assertTrue(fractions.zipWithNext().all { (a, b) -> b >= a })

        var calls = 0
        val sink = ArraySampleSink()
        try {
            StreamingPassThrough.copy(
                ArraySampleSource(input, sampleRate), sink, blockSamples = 12_000,
                progress = StreamingProgress(input.size.toLong(), checkCancelled = { if (++calls > 3) throw IllegalStateException("batal") }),
            )
        } catch (_: IllegalStateException) {
        }
        assertTrue(sink.toFloatArray().size < input.size)
    }
}
