package id.voca.audio.importer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.export.AudioEncoder
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.WavPcmSource
import id.voca.audio.core.audio.importer.DecodeException
import id.voca.audio.core.audio.importer.MediaCodecDecoder
import id.voca.dsp.WavCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class MediaCodecDecoderTest {
    @get:org.junit.Rule val foreground = id.voca.audio.ForegroundTestRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.cacheDir, "decoder-test").apply { mkdirs() }

    private fun wav(rate: Int) = File(dir, "nada_$rate.wav").apply {
        WavCodec.writeMono16Bit(this, FloatArray(rate) { (0.5 * sin(2 * PI * 440 * it / rate)).toFloat() }, rate)
    }

    private fun decode(file: File): Triple<Int, Int, FloatArray> = MediaCodecDecoder().open(file).use { stream ->
        val all = ArrayList<FloatArray>()
        while (true) all += stream.read() ?: break
        Triple(stream.sampleRate, stream.channels, all.fold(FloatArray(0)) { a, b -> a + b })
    }

    @Test
    fun wav_is_read_at_its_own_rate() {
        val (rate, channels, samples) = decode(wav(44_100))

        assertEquals(44_100, rate)
        assertEquals(1, channels)
        assertEquals(44_100, samples.size)
        assertEquals(0.5f, samples.maxOf { abs(it) }, 0.01f)
    }

    @Test
    fun m4a_goes_through_the_codec() = runBlocking {
        val m4a = File(dir, "nada.m4a")
        WavPcmSource(wav(48_000)).use { AudioEncoder().encode(it, m4a, ExportSettings(ExportCodec.AAC), null) {} }

        val (rate, channels, samples) = decode(m4a)

        assertEquals(48_000, rate)
        // AAC menambah sedikit sampel di awal dan akhir.
        assertTrue(samples.size / channels in 47_000..52_000)
        assertEquals(0.5f, samples.maxOf { abs(it) }, 0.1f)
    }

    @Test
    fun a_file_that_is_not_audio_is_rejected() {
        val junk = File(dir, "rusak.mp3").apply { writeText("bukan audio") }

        assertThrows(DecodeException::class.java) { MediaCodecDecoder().open(junk) }
    }
}
