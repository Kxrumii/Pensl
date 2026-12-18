package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Memastikan [StreamingStudioDspChain] setara dengan [StudioDspChain] (mode utuh) pada berbagai
 * ukuran potongan, preset, dan sinyal, termasuk sinyal yang sangat pendek dan hening.
 */
class StreamingStudioDspChainTest {
    private val sampleRate = 48_000

    /** Ucapan sintetis: tiga burst bernada dengan jeda berderau dan sedikit desis di atasnya. */
    private fun synthesizeSpeechLike(durationSec: Double, seed: Long = 7L): FloatArray {
        val n = (sampleRate * durationSec).toInt()
        val rnd = Random(seed)
        return FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            val phase = (t % 3.0) / 3.0
            val envelope = if (phase < 0.55) 0.5 * (1.0 - kotlin.math.cos(2.0 * PI * phase / 0.55)) else 0.0
            val voice = envelope * (
                0.12 * sin(2.0 * PI * 165.0 * t) +
                    0.06 * sin(2.0 * PI * 330.0 * t) +
                    0.03 * sin(2.0 * PI * 2400.0 * t) +
                    0.015 * sin(2.0 * PI * 6800.0 * t)
                )
            val rumble = 0.02 * sin(2.0 * PI * 40.0 * t)
            val noise = 0.004 * (rnd.nextDouble() * 2.0 - 1.0)
            (voice + rumble + noise).toFloat()
        }
    }

    private fun runStreaming(input: FloatArray, config: StudioDspConfig, block: Int): Pair<FloatArray, StreamingDspResult> {
        val sink = ArraySampleSink()
        val result = StreamingStudioDspChain.process(ArraySampleSource(input, sampleRate), sink, config, block)
        return sink.toFloatArray() to result
    }

    private fun assertEquivalent(input: FloatArray, config: StudioDspConfig, block: Int, label: String) {
        val reference = StudioDspChain.process(input, sampleRate, config)
        val (streamed, result) = runStreaming(input, config, block)

        assertEquals("$label panjang", reference.samples.size, streamed.size)
        var maxDiff = 0.0
        for (i in streamed.indices) {
            maxDiff = maxOf(maxDiff, abs(streamed[i].toDouble() - reference.samples[i].toDouble()))
        }
        assertTrue("$label selisih sampel maksimum $maxDiff", maxDiff <= 1e-5)
        assertClose("$label inputLufs", reference.inputLufs, result.inputLufs)
        assertClose("$label outputLufs", reference.outputLufs, result.outputLufs)
        assertClose("$label peakBeforeLimit", reference.peakBeforeLimitDb, result.peakBeforeLimitDb)
        assertClose("$label peakAfterLimit", reference.peakAfterLimitDb, result.peakAfterLimitDb)
        assertClose("$label preGain", reference.preGainDb, result.preGainDb)
        assertClose("$label expanderThreshold", reference.effectiveExpanderThresholdDb, result.effectiveExpanderThresholdDb)
        assertClose("$label appliedGain", reference.appliedGainDb, result.appliedGainDb)
        assertEquals(input.size.toLong(), result.sampleCount)
    }

    private fun assertClose(label: String, expected: Double, actual: Double) {
        if (!expected.isFinite() || !actual.isFinite()) {
            assertEquals("$label (tak hingga)", expected, actual, 0.0)
        } else {
            assertEquals(label, expected, actual, 1e-6)
        }
    }

    @Test
    fun streamingMatchesFullChainForAllPresetsAndBlockSizes() {
        val input = synthesizeSpeechLike(durationSec = 9.0)
        for (preset in StudioPreset.entries) {
            val config = preset.toDspConfig().copy(autoExpanderThreshold = true)
            for (block in intArrayOf(4_800, 48_000, 7_777, 1_000_000)) {
                assertEquivalent(input, config, block, "${preset.name} block=$block")
            }
        }
    }

    @Test
    fun streamingMatchesFullChainWithAutoStagesDisabled() {
        val input = synthesizeSpeechLike(durationSec = 5.0, seed = 11L)
        val base = StudioPreset.NATURAL_CLEAN.toDspConfig()
        val configs = listOf(
            base.copy(autoPreGainEnabled = false, autoExpanderThreshold = false),
            base.copy(hpfEnabled = false, eqEnabled = false, compressorEnabled = false),
            base.copy(expander = base.expander.copy(enabled = false), deEsser = base.deEsser.copy(enabled = false)),
        )
        for ((index, config) in configs.withIndex()) {
            assertEquivalent(input, config, 12_345, "config#$index")
        }
    }

    @Test
    fun streamingMatchesFullChainOnVeryShortAndSilentSignals() {
        val config = StudioPreset.PODCAST_WARM.toDspConfig().copy(autoExpanderThreshold = true)
        assertEquivalent(synthesizeSpeechLike(durationSec = 0.05), config, 480, "50 ms")
        assertEquivalent(synthesizeSpeechLike(durationSec = 0.3), config, 5_000, "300 ms")
        assertEquivalent(FloatArray(sampleRate * 2), config, 9_600, "hening")
    }

    @Test
    fun streamingLimiterKeepsCeilingAndHasNoSeamClicks() {
        // Sinyal keras (sering menyentuh limiter) dipotong tepat di titik puncak.
        val input = FloatArray(sampleRate * 3) { i ->
            (0.9 * sin(2.0 * PI * 220.0 * i / sampleRate) + 0.5 * sin(2.0 * PI * 3300.0 * i / sampleRate)).toFloat()
        }
        val config = StudioPreset.VOICEOVER_CRISP.toDspConfig()
        val block = 4_800
        val (streamed, result) = runStreaming(input, config, block)
        assertTrue("puncak ${result.peakAfterLimitDb} dBFS", result.peakAfterLimitDb <= -0.99)

        // Lompatan antar-sampel di sambungan tidak boleh melebihi lompatan terbesar di dalam potongan.
        var maxInside = 0.0
        var maxAtSeam = 0.0
        for (i in 1 until streamed.size) {
            val jump = abs(streamed[i].toDouble() - streamed[i - 1].toDouble())
            if (i % block == 0) maxAtSeam = maxOf(maxAtSeam, jump) else maxInside = maxOf(maxInside, jump)
        }
        assertTrue("seam $maxAtSeam vs dalam $maxInside", maxAtSeam <= maxInside * 1.05 + 1e-6)
    }

    @Test
    fun streamingLimiterEqualsBatchLimiter() {
        val input = FloatArray(40_000) { i -> (1.4 * sin(2.0 * PI * 500.0 * i / sampleRate)).toFloat() }
        val limiter = PeakLimiter(sampleRate)
        val expected = limiter.process(input)
        val stream = limiter.newStream()
        val sink = ArraySampleSink()
        var offset = 0
        for (chunk in intArrayOf(1, 7, 300, 1_000, 5_000, 20_000)) {
            val end = minOf(offset + chunk, input.size)
            sink.write(stream.process(input.copyOfRange(offset, end), last = false))
            offset = end
        }
        sink.write(stream.process(input.copyOfRange(offset, input.size), last = true))
        val actual = sink.toFloatArray()
        assertEquals(expected.size, actual.size)
        for (i in expected.indices) assertEquals("i=$i", expected[i], actual[i], 0f)
    }

    @Test
    fun streamingMetersMatchBatchAnalyzers() {
        val input = synthesizeSpeechLike(durationSec = 6.0, seed = 3L)
        val loudness = StreamingLoudnessMeter(sampleRate)
        val floor = StreamingNoiseFloorMeter(sampleRate)
        val room = StreamingNoiseFloorMeter(sampleRate, percentile = 0.50)
        var offset = 0
        for (chunk in intArrayOf(333, 10_000, 48_000, 100_000, 400_000)) {
            val end = minOf(offset + chunk, input.size)
            val part = input.copyOfRange(offset, end)
            loudness.add(part); floor.add(part); room.add(part)
            offset = end
        }
        loudness.add(input.copyOfRange(offset, input.size))
        floor.add(input.copyOfRange(offset, input.size))
        room.add(input.copyOfRange(offset, input.size))

        assertEquals(LoudnessNormalizer.measureIntegratedLufs(input, sampleRate), loudness.integratedLufs(), 1e-9)
        assertEquals(NoiseFloorAnalyzer.measureNoiseFloorDb(input, sampleRate), floor.noiseFloorDb(), 1e-9)
        assertEquals(NoiseFloorAnalyzer.measureRoomToneDb(input, sampleRate), room.noiseFloorDb(), 1e-9)
    }

    @Test
    fun progressReportsEveryPassFromZeroToOneInOrder() {
        val input = synthesizeSpeechLike(durationSec = 5.0, seed = 11L)
        val config = StudioPreset.NATURAL_CLEAN.toDspConfig()
        val seen = ArrayList<Triple<Int, Int, Float>>()
        val progress = StreamingProgress(
            totalSamples = input.size.toLong(),
            onProgress = { pass, count, fraction -> seen += Triple(pass, count, fraction) },
        )
        StreamingStudioDspChain.process(
            ArraySampleSource(input, sampleRate), ArraySampleSink(), config, blockSamples = 12_000, progress = progress,
        )

        val passes = seen.map { it.first }.distinct()
        assertEquals("lintasan harus berurutan dari 0", passes.indices.toList(), passes)
        assertEquals(seen.first().second, passes.size)
        for (pass in passes) {
            val fractions = seen.filter { it.first == pass }.map { it.third }
            assertEquals("lintasan $pass mulai dari 0", 0f, fractions.first(), 0f)
            assertEquals("lintasan $pass selesai di 1", 1f, fractions.last(), 1e-4f)
            assertTrue("lintasan $pass tidak turun", fractions.zipWithNext().all { (a, b) -> b >= a })
        }
    }

    @Test
    fun cancelCallbackStopsProcessingAndNothingMoreIsWritten() {
        val input = synthesizeSpeechLike(durationSec = 5.0, seed = 12L)
        val config = StudioPreset.NATURAL_CLEAN.toDspConfig()
        var checks = 0
        val sink = ArraySampleSink()
        val progress = StreamingProgress(
            totalSamples = input.size.toLong(),
            checkCancelled = { if (++checks > 6) throw IllegalStateException("dibatalkan") },
        )
        val error = runCatching {
            StreamingStudioDspChain.process(
                ArraySampleSource(input, sampleRate), sink, config, blockSamples = 12_000, progress = progress,
            )
        }.exceptionOrNull()
        assertTrue("harus berhenti oleh pembatalan", error is IllegalStateException)
        assertEquals("tidak ada sampel yang sempat ditulis", 0, sink.toFloatArray().size)
    }

    @Test
    fun skippedExpanderPassReducesPassCount() {
        val input = synthesizeSpeechLike(durationSec = 3.0, seed = 13L)
        val config = StudioPreset.NATURAL_CLEAN.toDspConfig().copy(autoExpanderThreshold = false)
        var passCount = 0
        val progress = StreamingProgress(
            totalSamples = input.size.toLong(),
            onProgress = { _, count, _ -> passCount = count },
        )
        StreamingStudioDspChain.process(
            ArraySampleSource(input, sampleRate), ArraySampleSink(), config, blockSamples = 12_000, progress = progress,
        )
        assertEquals(3, passCount)
    }
}
