package id.voca.dsp

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class LongPauseSegment(
    val timestampMs: Long,
    val durationMs: Long,
)

data class PracticeAnalysisResult(
    val durationMs: Long,
    val activeSpeakingDurationMs: Long,
    val pauseRatio: Float,
    val noiseFloorDb: Double,
    val speechThresholdDb: Double,
    val waveformPeaks: List<Float>,
    val longPauses: List<LongPauseSegment>,
)

/**
 * Offline analyzer for practice/studio WAV buffers: extracts normalized waveform peaks,
 * adaptive VAD speaking duration, pause ratio, and long pauses between speech segments.
 */
object PracticeAudioAnalyzer {
    private const val FRAME_MS = 20
    private const val HANGOVER_FRAMES = 7 // 140 ms inter-syllable gap bridging
    private const val MIN_MEAN_SQUARE = 1e-12

    fun analyze(
        samples: FloatArray,
        sampleRate: Int,
        peakBucketCount: Int = 200,
        longPauseThresholdMs: Long = 1_500L,
    ): PracticeAnalysisResult {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        require(peakBucketCount > 0) { "peakBucketCount must be positive, got $peakBucketCount" }
        require(longPauseThresholdMs > 0L) { "longPauseThresholdMs must be positive, got $longPauseThresholdMs" }

        if (samples.isEmpty()) {
            return PracticeAnalysisResult(
                durationMs = 0L,
                activeSpeakingDurationMs = 0L,
                pauseRatio = 0f,
                noiseFloorDb = -120.0,
                speechThresholdDb = -45.0,
                waveformPeaks = emptyList(),
                longPauses = emptyList(),
            )
        }

        val durationMs = (samples.size.toLong() * 1_000L) / sampleRate
        val noiseFloorDb = NoiseFloorAnalyzer.measureNoiseFloorDb(samples, sampleRate)
        val speechThresholdDb = if (noiseFloorDb <= -100.0) {
            -45.0
        } else {
            (noiseFloorDb + 8.0).coerceIn(-50.0, -28.0)
        }

        val frameSamples = ((sampleRate * FRAME_MS) / 1000).coerceAtLeast(1)
        val frameCount = (samples.size + frameSamples - 1) / frameSamples
        val isSpeech = BooleanArray(frameCount)

        for (frameIdx in 0 until frameCount) {
            val start = frameIdx * frameSamples
            val end = min(start + frameSamples, samples.size)
            var sumSq = 0.0
            for (i in start until end) {
                val s = samples[i].toDouble()
                sumSq += s * s
            }
            val meanSq = max(sumSq / (end - start).coerceAtLeast(1), MIN_MEAN_SQUARE)
            val frameDb = 10.0 * log10(meanSq)
            isSpeech[frameIdx] = frameDb >= speechThresholdDb
        }

        val bridgedSpeech = bridgeShortSilentGaps(isSpeech, HANGOVER_FRAMES)

        var speechFrames = 0
        var firstSpeechIdx = -1
        var lastSpeechIdx = -1
        for (idx in bridgedSpeech.indices) {
            if (bridgedSpeech[idx]) {
                speechFrames++
                if (firstSpeechIdx == -1) firstSpeechIdx = idx
                lastSpeechIdx = idx
            }
        }

        val activeSpeakingDurationMs = min(durationMs, speechFrames.toLong() * FRAME_MS)
        val pauseRatio = if (durationMs > 0L) {
            (1.0 - (activeSpeakingDurationMs.toDouble() / durationMs.toDouble())).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        val longPauses = if (firstSpeechIdx != -1 && lastSpeechIdx > firstSpeechIdx) {
            detectLongPauses(
                isSpeech = bridgedSpeech,
                firstSpeechIdx = firstSpeechIdx,
                lastSpeechIdx = lastSpeechIdx,
                longPauseThresholdMs = longPauseThresholdMs,
            )
        } else {
            emptyList()
        }

        val waveformPeaks = extractWaveformPeaks(samples, peakBucketCount)

        return PracticeAnalysisResult(
            durationMs = durationMs,
            activeSpeakingDurationMs = activeSpeakingDurationMs,
            pauseRatio = pauseRatio,
            noiseFloorDb = noiseFloorDb,
            speechThresholdDb = speechThresholdDb,
            waveformPeaks = waveformPeaks,
            longPauses = longPauses,
        )
    }

    fun peaksToCsv(peaks: List<Float>): String =
        peaks.joinToString(separator = ",") { peak ->
            String.format(Locale.US, "%.4f", peak.coerceIn(0f, 1f))
        }

    fun csvToPeaks(csv: String?): List<Float> {
        if (csv.isNullOrBlank()) return emptyList()
        return csv.split(',')
            .mapNotNull { token -> token.trim().toFloatOrNull()?.coerceIn(0f, 1f) }
    }

    private fun bridgeShortSilentGaps(rawSpeech: BooleanArray, maxGapFrames: Int): BooleanArray {
        val result = rawSpeech.copyOf()
        var idx = 0
        while (idx < result.size) {
            if (!result[idx]) {
                val gapStart = idx
                while (idx < result.size && !result[idx]) {
                    idx++
                }
                val gapLen = idx - gapStart
                val hasSpeechBefore = gapStart > 0 && result[gapStart - 1]
                val hasSpeechAfter = idx < result.size && result[idx]
                if (hasSpeechBefore && hasSpeechAfter && gapLen < maxGapFrames) {
                    for (fill in gapStart until idx) {
                        result[fill] = true
                    }
                }
            } else {
                idx++
            }
        }
        return result
    }

    private fun detectLongPauses(
        isSpeech: BooleanArray,
        firstSpeechIdx: Int,
        lastSpeechIdx: Int,
        longPauseThresholdMs: Long,
    ): List<LongPauseSegment> {
        val pauses = ArrayList<LongPauseSegment>()
        var idx = firstSpeechIdx
        while (idx <= lastSpeechIdx) {
            if (!isSpeech[idx]) {
                val runStart = idx
                while (idx <= lastSpeechIdx && !isSpeech[idx]) {
                    idx++
                }
                val runDurationMs = (idx - runStart).toLong() * FRAME_MS
                if (runDurationMs >= longPauseThresholdMs) {
                    pauses.add(
                        LongPauseSegment(
                            timestampMs = runStart.toLong() * FRAME_MS,
                            durationMs = runDurationMs,
                        ),
                    )
                }
            } else {
                idx++
            }
        }
        return pauses
    }

    private fun extractWaveformPeaks(samples: FloatArray, bucketCount: Int): List<Float> {
        val count = min(bucketCount, samples.size)
        if (count <= 0) return emptyList()
        return List(count) { bucket ->
            val start = ((bucket.toLong() * samples.size) / count).toInt()
            val end = max(start + 1, (((bucket + 1).toLong() * samples.size) / count).toInt())
                .coerceAtMost(samples.size)
            var peak = 0f
            for (i in start until end) {
                val a = abs(samples[i])
                if (a > peak) peak = a
            }
            peak.coerceIn(0f, 1f)
        }
    }
}
