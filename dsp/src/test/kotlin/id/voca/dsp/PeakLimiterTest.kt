package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class PeakLimiterTest {
    private val sampleRate = 48_000

    @Test
    fun enforcesBrickwallCeilingOnOvershootingBursts() {
        val ceilingDb = -1.0
        val ceilingLinear = 10.0.pow(ceilingDb / 20.0).toFloat()

        val input = FloatArray(sampleRate) { i ->
            val env = if (i in 10_000..15_000) 2.2f else 0.2f
            (env * sin(2.0 * PI * 500.0 * i / sampleRate)).toFloat()
        }

        val limiter = PeakLimiter(sampleRate = sampleRate, ceilingDb = ceilingDb)
        val output = limiter.process(input)

        assertEquals(input.size, output.size)
        val maxAbs = output.maxOf { abs(it) }
        assertTrue(
            "Peak $maxAbs exceeded ceiling $ceilingLinear",
            maxAbs <= ceilingLinear + 1e-6f,
        )
    }

    @Test
    fun leavesSignalBelowCeilingUntouchedAndPreservesAlignment() {
        val limiter = PeakLimiter(sampleRate = sampleRate, ceilingDb = -1.0)
        val input = FloatArray(4096) { i ->
            (0.35 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
        }

        val output = limiter.process(input)
        assertEquals(input.size, output.size)
        for (i in input.indices) {
            assertEquals("Sample mismatch at index $i", input[i], output[i], 1e-6f)
        }
    }
}
