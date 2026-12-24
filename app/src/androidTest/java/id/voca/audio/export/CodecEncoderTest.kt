package id.voca.audio.export

import id.voca.audio.ForegroundTestRule
import org.junit.Rule
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.export.AudioEncoder
import id.voca.audio.core.audio.export.AudioMetadata
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.PcmSource
import id.voca.audio.core.audio.importer.MediaCodecDecoder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Tiap codec diperiksa di perangkat: hasilnya terbaca dengan rate, channel, dan durasi yang benar. */
@RunWith(AndroidJUnit4::class)
class CodecEncoderTest {
    @get:Rule val foreground = ForegroundTestRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Dua detik sinus stereo pada grid 16-bit, supaya bisa dibandingkan persis. */
    private val pcm16 = ShortArray(48_000 * 2 * 2) {
        val hz = if (it % 2 == 0) 440.0 else 660.0
        (sin(2 * PI * hz * (it / 2) / 48_000) * 12_000).roundToInt().toShort()
    }

    private fun source() = object : PcmSource {
        private var at = 0
        override val sampleRate = 48_000
        override val channels = 2
        override val totalFrames = pcm16.size / 2L

        override fun read(buffer: FloatArray): Int {
            val count = minOf(buffer.size / 2 * 2, pcm16.size - at)
            for (i in 0 until count) buffer[i] = pcm16[at + i] / 32_768f
            at += count
            return count / 2
        }

        override fun close() = Unit
    }

    private fun encode(codec: ExportCodec, metadata: AudioMetadata? = null): File {
        val out = File(context.cacheDir, "codec_test.${codec.extension}").apply { delete() }
        runBlocking { AudioEncoder().encode(source(), out, ExportSettings(codec), metadata, dither = false) {} }
        return out
    }

    private fun check(codec: ExportCodec) {
        val out = encode(codec)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(out.path)
            val format = extractor.getTrackFormat(0)
            assertEquals(48_000, format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
            assertEquals(2, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
            val durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1_000
            assertEquals(2_000.0, durationMs.toDouble(), 100.0)
        } finally {
            extractor.release()
            out.delete()
        }
    }

    @Test
    fun wav_is_readable() = check(ExportCodec.WAV)

    @Test
    fun aac_is_readable() = check(ExportCodec.AAC)

    @Test
    fun mp3_is_readable() = check(ExportCodec.MP3)

    @Test
    fun opus_is_readable() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        repeat(3) { check(ExportCodec.OPUS) }
    }

    @Test
    fun tags_are_readable() {
        val codecs = ExportCodec.entries.filter { it != ExportCodec.OPUS || Build.VERSION.SDK_INT >= 29 }
        // WAV tidak diperiksa: MediaMetadataRetriever tidak membaca LIST/INFO.
        for (codec in codecs - ExportCodec.WAV) {
            val out = encode(codec, AudioMetadata("Senja 🌅", artist = "Ani", album = "Demo"))
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(out.path)
                assertEquals(codec.name, "Senja 🌅", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE))
                assertEquals(codec.name, "Ani", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST))
                assertEquals(codec.name, "Demo", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
            } finally {
                retriever.release()
                out.delete()
            }
        }
    }

    @Test
    fun flac_decodes_to_the_same_samples() {
        val out = encode(ExportCodec.FLAC)
        val decoded = ArrayList<Short>(pcm16.size)
        MediaCodecDecoder().open(out).use { stream ->
            assertEquals(48_000, stream.sampleRate)
            assertEquals(2, stream.channels)
            while (true) {
                val chunk = stream.read() ?: break
                chunk.forEach { decoded.add((it * 32_768f).roundToInt().toShort()) }
            }
        }
        out.delete()

        assertArrayEquals(pcm16, decoded.toShortArray())
    }
}
