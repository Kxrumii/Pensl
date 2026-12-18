package id.voca.dsp

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Membaca WAV mono 16-bit per potongan langsung dari berkas. Konversi ke float sama dengan
 * [WavCodec.readMono16Bit] (`pcm / 32768`), jadi hasil proses streaming dan mode utuh setara.
 */
class WavStreamSource(private val file: File) : SampleSource {
    override val sampleRate: Int
    val sampleCount: Long
    private val dataOffset: Long

    init {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            require(String(header, 0, 4, Charsets.US_ASCII) == "RIFF") { "Not a RIFF file" }
            require(String(header, 8, 4, Charsets.US_ASCII) == "WAVE") { "Not a WAVE file" }

            var rate = 0
            var offset = -1L
            var size = 0L
            val chunkHeader = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                require(chunkSize >= 0) { "Unsupported WAV chunk size: $chunkSize" }
                when (id) {
                    "fmt " -> {
                        val fmt = ByteArray(chunkSize)
                        raf.readFully(fmt)
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        val audioFormat = bb.short.toInt() and 0xFFFF
                        val channels = bb.short.toInt() and 0xFFFF
                        rate = bb.int
                        bb.int
                        bb.short
                        val bits = bb.short.toInt() and 0xFFFF
                        require(audioFormat == 1) { "Only PCM WAV is supported, got format=$audioFormat" }
                        require(channels == 1) { "Only mono WAV is supported, got channels=$channels" }
                        require(bits == 16) { "Only 16-bit WAV is supported, got bits=$bits" }
                    }
                    "data" -> {
                        offset = raf.filePointer
                        size = minOf(chunkSize.toLong(), raf.length() - offset)
                        break
                    }
                    else -> raf.seek(raf.filePointer + chunkSize + (chunkSize and 1))
                }
            }
            require(rate > 0) { "Missing fmt chunk in WAV file" }
            require(offset >= 0) { "Missing data chunk in WAV file" }
            sampleRate = rate
            dataOffset = offset
            sampleCount = size / 2
        }
    }

    override fun open(): SampleReader = object : SampleReader {
        private val raf = RandomAccessFile(file, "r").also { it.seek(dataOffset) }
        private var remaining = sampleCount
        private var bytes = ByteArray(0)

        override fun read(buffer: FloatArray): Int {
            if (remaining <= 0L) return -1
            val count = minOf(buffer.size.toLong(), remaining).toInt()
            if (bytes.size < count * 2) bytes = ByteArray(count * 2)
            raf.readFully(bytes, 0, count * 2)
            for (i in 0 until count) {
                val lo = bytes[i * 2].toInt() and 0xFF
                val hi = bytes[i * 2 + 1].toInt()
                buffer[i] = ((hi shl 8) or lo).toShort() / 32768.0f
            }
            remaining -= count
            return count
        }

        override fun close() = raf.close()
    }
}

/**
 * Menulis WAV mono 16-bit per potongan. Isi berkas sama dengan [WavCodec.writeMono16Bit]
 * (kuantisasi sama). Panggil [close] agar ukuran di header diperbarui.
 */
class Wav16StreamSink(
    private val file: File,
    private val sampleRate: Int,
) : SampleSink, Closeable {
    private val out: BufferedOutputStream
    private var written = 0L
    private var closed = false

    init {
        file.parentFile?.mkdirs()
        out = BufferedOutputStream(FileOutputStream(file), 1 shl 16)
        WavHeader.writePlaceholder(out, sampleRate)
    }

    override fun write(samples: FloatArray) {
        val bytes = ByteArray(samples.size * 2)
        var offset = 0
        for (sample in samples) {
            val clamped = sample.coerceIn(-1.0f, 1.0f)
            val pcm = (clamped * 32767.0f).roundToInt().coerceIn(-32768, 32767)
            bytes[offset++] = (pcm and 0xFF).toByte()
            bytes[offset++] = ((pcm ushr 8) and 0xFF).toByte()
        }
        out.write(bytes)
        written += samples.size
    }

    override fun close() {
        if (closed) return
        closed = true
        out.close()
        WavHeader.patchSizes(file, written * 2L)
    }
}

/** Berkas sementara float32 little-endian tanpa header, untuk hasil antara yang tidak boleh terkuantisasi. */
class RawFloatFileSource(
    private val file: File,
    override val sampleRate: Int,
) : SampleSource {
    val sampleCount: Long get() = file.length() / 4

    override fun open(): SampleReader = object : SampleReader {
        private val raf = RandomAccessFile(file, "r")
        private var remaining = sampleCount
        private var bytes = ByteArray(0)

        override fun read(buffer: FloatArray): Int {
            if (remaining <= 0L) return -1
            val count = minOf(buffer.size.toLong(), remaining).toInt()
            if (bytes.size < count * 4) bytes = ByteArray(count * 4)
            raf.readFully(bytes, 0, count * 4)
            ByteBuffer.wrap(bytes, 0, count * 4).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(buffer, 0, count)
            remaining -= count
            return count
        }

        override fun close() = raf.close()
    }
}

class RawFloatFileSink(file: File) : SampleSink, Closeable {
    private val out = BufferedOutputStream(FileOutputStream(file.also { it.parentFile?.mkdirs() }), 1 shl 16)

    override fun write(samples: FloatArray) {
        val bb = ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.asFloatBuffer().put(samples)
        out.write(bb.array())
    }

    override fun close() = out.close()
}
