package id.voca.audio.core.audio.export

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class AudioEncoderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val calls = mutableListOf<String>()

    private fun path(name: String) = EncodePath { _, out, _, _, dither, onProgress, _ ->
        calls += "$name dither=$dither"
        out.writeText(name)
        onProgress(1f)
    }

    private fun encoder(codec: EncodePath = path("mediacodec")) =
        AudioEncoder(wav = path("wav"), mp3 = path("mp3"), mediaCodec = codec)

    private val source = object : PcmSource {
        override val sampleRate = 48_000
        override val channels = 2
        override val totalFrames = 0L
        override fun read(buffer: FloatArray) = 0
        override fun close() = Unit
    }

    @Test
    fun each_codec_takes_its_own_path() = runTest {
        ExportCodec.entries.forEach {
            encoder().encode(source, tmp.newFile(), ExportSettings(it), metadata = null) {}
        }

        assertEquals(
            listOf("wav dither=true", "mediacodec dither=true", "mediacodec dither=true", "mediacodec dither=true", "mp3 dither=true"),
            calls,
        )
    }

    @Test
    fun dither_can_be_turned_off_for_untouched_audio() = runTest {
        encoder().encode(source, tmp.newFile(), ExportSettings(ExportCodec.FLAC), null, dither = false) {}

        assertEquals(listOf("mediacodec dither=false"), calls)
    }

    @Test
    fun a_failed_encode_leaves_no_file() {
        val out = tmp.newFile()
        val failing = EncodePath { _, target, _, _, _, _, _ ->
            target.writeText("setengah")
            throw IOException("codec rusak")
        }

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking {
                encoder(failing).encode(source, out, ExportSettings(ExportCodec.AAC), null) {}
            }
        }

        assertFalse(out.exists())
    }
}
