package id.voca.audio.export

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.AudioExporter
import id.voca.dsp.WavHeader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class M4aExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun stereo_wav_becomes_stereo_m4a_of_the_same_length() = runBlocking {
        val frames = 96_000
        val pcm = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            pcm.putShort((sin(2 * PI * 440 * i / 48_000) * 10_000).toInt().toShort())
            pcm.putShort((sin(2 * PI * 660 * i / 48_000) * 10_000).toInt().toShort())
        }
        val wav = File(context.cacheDir, "uji-ekspor.wav")
        wav.outputStream().use {
            it.write(WavHeader.buildHeader(48_000, 2, 16, pcm.capacity().toLong()))
            it.write(pcm.array())
        }
        val out = File(context.cacheDir, "uji-ekspor.m4a")
        try {
            AudioExporter(context).encodeM4a(wav, out)

            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(out.path)
                val format = extractor.getTrackFormat(0)
                assertEquals(2, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                assertEquals(48_000, format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                val seconds = format.getLong(MediaFormat.KEY_DURATION) / 1_000_000.0
                assertTrue("durasi $seconds", seconds in 1.9..2.2)
            } finally {
                extractor.release()
            }
        } finally {
            wav.delete()
            out.delete()
        }
    }
}
