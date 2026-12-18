package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

class WavHeaderRecoveryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeUnfinalized(name: String, sampleRate: Int, pcmBytes: Int): File {
        val file = tempFolder.newFile(name)
        FileOutputStream(file).use { out ->
            WavHeader.writePlaceholder(out, sampleRate = sampleRate, channels = 1)
            out.write(ByteArray(pcmBytes) { (it % 100).toByte() })
        }
        return file
    }

    @Test
    fun recoversUnfinalizedRecordingFromFileLength() {
        val sampleRate = 48_000
        val file = writeUnfinalized("crash.wav", sampleRate, pcmBytes = sampleRate * 2 * 2) // 2 detik

        val recovered = WavHeader.recoverFromFileLength(file)

        assertNotNull(recovered)
        assertEquals(sampleRate, recovered!!.sampleRate)
        assertEquals(1, recovered.channels)
        assertEquals(sampleRate * 2 * 2L, recovered.dataBytes)
        assertEquals(2_000L, recovered.durationMs)

        val decoded = WavCodec.readMono16Bit(file)
        assertEquals(sampleRate * 2, decoded.samples.size)
    }

    @Test
    fun trailingOddByteIsIgnoredForAlignment() {
        val file = writeUnfinalized("odd.wav", 48_000, pcmBytes = 9_601) // 4800 sampel + 1 byte sisa

        val recovered = WavHeader.recoverFromFileLength(file)

        assertEquals(9_600L, recovered!!.dataBytes)
        assertEquals(100L, recovered.durationMs)
        assertEquals(4_800, WavCodec.readMono16Bit(file).samples.size)
    }

    @Test
    fun alreadyFinalizedFileIsReportedUnchanged() {
        val file = tempFolder.newFile("ok.wav")
        WavCodec.writeMono16Bit(file, FloatArray(4_800) { 0.1f }, sampleRate = 48_000)

        val recovered = WavHeader.recoverFromFileLength(file)

        assertEquals(9_600L, recovered!!.dataBytes)
        assertEquals(4_800, WavCodec.readMono16Bit(file).samples.size)
    }

    @Test
    fun headerOnlyFileHasZeroDuration() {
        val file = writeUnfinalized("empty.wav", 48_000, pcmBytes = 0)

        val recovered = WavHeader.recoverFromFileLength(file)

        assertEquals(0L, recovered!!.dataBytes)
        assertEquals(0L, recovered.durationMs)
    }

    @Test
    fun fileShorterThanHeaderIsNotRecoverable() {
        val file = tempFolder.newFile("tiny.wav").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertNull(WavHeader.recoverFromFileLength(file))
    }

    @Test
    fun nonWavContentIsNotRecoverableAndLeftUntouched() {
        val bytes = ByteArray(200) { 7 }
        val file = tempFolder.newFile("junk.wav").apply { writeBytes(bytes) }

        assertNull(WavHeader.recoverFromFileLength(file))
        assertEquals(bytes.toList(), file.readBytes().toList())
    }

    @Test
    fun unsupportedFormatIsNotRecoverable() {
        val header = WavHeader.buildHeader(sampleRate = 48_000, channels = 1, bitsPerSample = 8, dataSizeBytes = 0L)
        val file = tempFolder.newFile("eight.wav").apply { writeBytes(header + ByteArray(100)) }

        assertNull(WavHeader.recoverFromFileLength(file))
    }
}
