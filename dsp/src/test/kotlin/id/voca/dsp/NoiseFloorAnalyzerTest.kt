package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class NoiseFloorAnalyzerTest {
    private val sampleRate = 48_000

    @Test
    fun measuresSteadyNoiseFloorAccurately() {
        // Sine with peak -40 dBFS at 250 Hz (above 85 Hz HPF) has RMS = -43.01 dBFS
        val amp = 10.0.pow(-40.0 / 20.0)
        val samples = FloatArray(sampleRate * 2) { i ->
            (amp * sin(2.0 * PI * 250.0 * i / sampleRate)).toFloat()
        }

        val measuredDb = NoiseFloorAnalyzer.measureNoiseFloorDb(samples, sampleRate)
        assertEquals(-43.01, measuredDb, 0.4)
    }

    @Test
    fun rejectsLeadingDigitalZerosAndSubBassRumble() {
        val roomAmp = 10.0.pow(-39.0 / 20.0) // RMS = -42.01 dBFS
        val subBassAmp = 10.0.pow(-20.0 / 20.0)
        val leadingZeros = (sampleRate * 0.35).toInt()
        val total = sampleRate * 2

        val samples = FloatArray(total) { i ->
            if (i < leadingZeros) {
                0.0f
            } else {
                val room = roomAmp * sin(2.0 * PI * 400.0 * i / sampleRate)
                val rumble = subBassAmp * sin(2.0 * PI * 35.0 * i / sampleRate)
                (room + rumble).toFloat()
            }
        }

        val roomToneDb = NoiseFloorAnalyzer.measureRoomToneDb(samples, sampleRate)
        assertEquals(-42.01, roomToneDb, 0.7)
    }

    @Test
    fun ignoresLoudSpeechBurstsWhenMeasuringQuietPauses() {
        val noiseAmp = 10.0.pow(-55.0 / 20.0)
        val speechAmp = 10.0.pow(-10.0 / 20.0)
        val samples = FloatArray(sampleRate * 2) { i ->
            val amp = if (i in (sampleRate / 2)..(sampleRate * 3 / 2)) speechAmp else noiseAmp
            (amp * sin(2.0 * PI * 300.0 * i / sampleRate)).toFloat()
        }

        val measuredDb = NoiseFloorAnalyzer.measureNoiseFloorDb(samples, sampleRate)
        assertEquals(-58.01, measuredDb, 0.6)
    }

    @Test
    fun distinguishesQuietModerateAndLoudRooms() {
        fun tone(peakDb: Double) = FloatArray(sampleRate) { i ->
            (10.0.pow(peakDb / 20.0) * sin(2.0 * PI * 250.0 * i / sampleRate)).toFloat()
        }

        val quietCal = NoiseFloorAnalyzer.analyzeRoom(tone(-63.0), sampleRate) // ~ -66 dBFS
        val modCal = NoiseFloorAnalyzer.analyzeRoom(tone(-51.0), sampleRate)   // ~ -54 dBFS
        val loudCal = NoiseFloorAnalyzer.analyzeRoom(tone(-37.0), sampleRate)  // ~ -40 dBFS

        assertEquals("Ruangan Hening", quietCal.roomLabel)
        assertEquals("Noise Ringan–Sedang", modCal.roomLabel)
        assertEquals("Noise Keras", loudCal.roomLabel)

        assertTrue(quietCal.recommendedAttenuationLimitDb < modCal.recommendedAttenuationLimitDb)
        assertTrue(modCal.recommendedAttenuationLimitDb < loudCal.recommendedAttenuationLimitDb)
        assertTrue(quietCal.recommendedWetMix < modCal.recommendedWetMix)
        assertTrue(modCal.recommendedWetMix < loudCal.recommendedWetMix)
    }

    @Test
    fun computesClampedPostAiExpanderThreshold() {
        assertEquals(-52.0, NoiseFloorAnalyzer.computePostAiExpanderThresholdDb(Double.NEGATIVE_INFINITY), 0.01)
        assertEquals(-56.0, NoiseFloorAnalyzer.computePostAiExpanderThresholdDb(-70.0), 0.01)
        assertEquals(-46.0, NoiseFloorAnalyzer.computePostAiExpanderThresholdDb(-52.0), 0.01)
        assertEquals(-42.0, NoiseFloorAnalyzer.computePostAiExpanderThresholdDb(-35.0), 0.01)
    }
}
