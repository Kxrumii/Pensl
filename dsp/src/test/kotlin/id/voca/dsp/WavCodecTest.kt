package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

class WavCodecTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeAndReadMono16BitRoundTripsCleanly() {
        val sampleRate = 48_000
        val input = FloatArray(4800) { i ->
            (0.6 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
        }

        val wavFile = tempFolder.newFile("test.wav")
        WavCodec.writeMono16Bit(wavFile, input, sampleRate)

        assertEquals(WavHeader.HEADER_SIZE_BYTES + input.size * 2L, wavFile.length())

        val decoded = WavCodec.readMono16Bit(wavFile)
        assertEquals(sampleRate, decoded.sampleRate)
        assertEquals(1, decoded.channels)
        assertEquals(input.size, decoded.samples.size)

        for (i in input.indices) {
            assertEquals(input[i], decoded.samples[i], 1.5e-4f)
        }
    }

    @Test
    fun streamingPlaceholderAndPatchSizesProducesValidWav() {
        val sampleRate = 48_000
        val wavFile = tempFolder.newFile("streamed.wav")
        val pcmPayload = ByteArray(1600) { idx -> (idx % 127).toByte() }

        FileOutputStream(wavFile).use { out ->
            WavHeader.writePlaceholder(out, sampleRate = sampleRate, channels = 1)
            out.write(pcmPayload)
        }
        WavHeader.patchSizes(wavFile, pcmPayload.size.toLong())

        val decoded = WavCodec.readMono16Bit(wavFile)
        assertEquals(sampleRate, decoded.sampleRate)
        assertEquals(pcmPayload.size / 2, decoded.samples.size)
    }
}
