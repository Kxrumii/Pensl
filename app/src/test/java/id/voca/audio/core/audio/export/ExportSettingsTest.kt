package id.voca.audio.core.audio.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExportSettingsTest {

    @Test
    fun sample_rates_per_codec() {
        val lossless = listOf(22_050, 44_100, 48_000, 96_000)
        assertEquals(lossless, ExportOptions.sampleRates(ExportCodec.WAV))
        assertEquals(lossless, ExportOptions.sampleRates(ExportCodec.FLAC))
        assertEquals(listOf(44_100, 48_000), ExportOptions.sampleRates(ExportCodec.AAC))
        assertEquals(listOf(44_100, 48_000), ExportOptions.sampleRates(ExportCodec.MP3))
        assertEquals(listOf(48_000), ExportOptions.sampleRates(ExportCodec.OPUS))
    }

    @Test
    fun bitrates_and_depths_per_codec() {
        assertEquals(listOf(96, 128, 192, 256, 320), ExportOptions.bitrates(ExportCodec.AAC))
        assertEquals(listOf(64, 96, 128, 192), ExportOptions.bitrates(ExportCodec.OPUS))
        assertEquals(listOf(128, 192, 256, 320), ExportOptions.bitrates(ExportCodec.MP3))
        assertEquals(emptyList<Int>(), ExportOptions.bitrates(ExportCodec.WAV))
        assertEquals(listOf(BitDepth.PCM16, BitDepth.PCM24, BitDepth.FLOAT32), ExportOptions.bitDepths(ExportCodec.WAV))
        assertEquals(listOf(BitDepth.PCM16), ExportOptions.bitDepths(ExportCodec.FLAC))
    }

    @Test
    fun normalize_fixes_values_the_codec_cannot_do() {
        val opus = ExportOptions.normalize(ExportSettings(ExportCodec.OPUS, sampleRateHz = 44_100, bitrateKbps = 320))
        assertEquals(48_000, opus.sampleRateHz)
        assertEquals(192, opus.bitrateKbps)
        val flac = ExportOptions.normalize(ExportSettings(ExportCodec.FLAC, bitDepth = BitDepth.FLOAT32, vbrQuality = 2))
        assertEquals(BitDepth.PCM16, flac.bitDepth)
        assertNull(flac.vbrQuality)
        val mp3 = ExportOptions.normalize(ExportSettings(ExportCodec.MP3, sampleRateHz = 96_000, vbrQuality = 7))
        assertEquals(48_000, mp3.sampleRateHz)
        assertEquals(4, mp3.vbrQuality)
    }

    @Test
    fun normalize_keeps_source_rate_marker() {
        assertEquals(0, ExportOptions.normalize(ExportSettings(ExportCodec.OPUS, sampleRateHz = 0)).sampleRateHz)
    }

    @Test
    fun loudness_target_brings_a_true_peak_ceiling() {
        val podcast = ExportOptions.normalize(ExportSettings(ExportCodec.MP3, loudness = LoudnessTarget.PODCAST))
        assertEquals(-1.0, podcast.ceilingDbtp!!, 0.0)
        assertNull(ExportOptions.normalize(ExportSettings(ExportCodec.MP3)).ceilingDbtp)
        val own = ExportSettings(ExportCodec.WAV, loudness = LoudnessTarget.BROADCAST, ceilingDbtp = -2.0)
        assertEquals(-2.0, ExportOptions.normalize(own).ceilingDbtp!!, 0.0)
        assertEquals(-16.0, LoudnessTarget.PODCAST.lufs!!, 0.0)
        assertEquals(-14.0, LoudnessTarget.STREAMING.lufs!!, 0.0)
        assertEquals(-23.0, LoudnessTarget.BROADCAST.lufs!!, 0.0)
    }

    @Test
    fun codecs_follow_android_version_and_encoders() {
        assertEquals(ExportCodec.entries.toList(), ExportOptions.codecs(36) { true })
        assertEquals(
            listOf(ExportCodec.WAV, ExportCodec.FLAC, ExportCodec.AAC, ExportCodec.MP3),
            ExportOptions.codecs(28) { true },
        )
        assertEquals(listOf(ExportCodec.WAV, ExportCodec.MP3), ExportOptions.codecs(36) { false })
    }
}
