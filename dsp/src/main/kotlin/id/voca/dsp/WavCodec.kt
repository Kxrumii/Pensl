package id.voca.dsp

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class WavData(
    val sampleRate: Int,
    val channels: Int,
    val samples: FloatArray,
)

/**
 * Hasil pemulihan header WAV yang tidak sempat difinalisasi (mis. proses mati saat merekam).
 */
data class RecoveredWav(
    val sampleRate: Int,
    val channels: Int,
    val dataBytes: Long,
) {
    val durationMs: Long
        get() = if (sampleRate <= 0 || channels <= 0) 0L else (dataBytes / (2L * channels)) * 1_000L / sampleRate
}

/**
 * Streaming RIFF/WAVE header writer and patcher for PCM 16-bit recording.
 */
object WavHeader {
    const val HEADER_SIZE_BYTES = 44

    /**
     * Memperbaiki ukuran RIFF dan data dari panjang file untuk WAV PCM 16-bit berheader 44 byte
     * yang ditulis [writePlaceholder] tetapi tidak pernah diselesaikan oleh [patchSizes].
     *
     * Mengembalikan `null` tanpa mengubah file bila isinya bukan WAV PCM 16-bit seperti itu.
     * Byte sisa yang tidak membentuk satu frame penuh diabaikan.
     */
    fun recoverFromFileLength(file: File): RecoveredWav? {
        if (file.length() < HEADER_SIZE_BYTES) return null
        val header = ByteArray(HEADER_SIZE_BYTES)
        RandomAccessFile(file, "r").use { it.readFully(header) }

        fun tag(offset: Int) = String(header, offset, 4, Charsets.US_ASCII)
        if (tag(0) != "RIFF" || tag(8) != "WAVE" || tag(12) != "fmt " || tag(36) != "data") return null

        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val fmtSize = bb.getInt(16)
        val audioFormat = bb.getShort(20).toInt() and 0xFFFF
        val channels = bb.getShort(22).toInt() and 0xFFFF
        val sampleRate = bb.getInt(24)
        val bitsPerSample = bb.getShort(34).toInt() and 0xFFFF
        if (fmtSize != 16 || audioFormat != 1 || bitsPerSample != 16 || channels < 1 || sampleRate <= 0) return null

        val frameBytes = 2L * channels
        val payload = file.length() - HEADER_SIZE_BYTES
        val dataBytes = (payload / frameBytes) * frameBytes
        patchSizes(file, dataBytes)
        return RecoveredWav(sampleRate = sampleRate, channels = channels, dataBytes = dataBytes)
    }

    fun writePlaceholder(
        output: OutputStream,
        sampleRate: Int,
        channels: Int = 1,
        bitsPerSample: Int = 16,
    ) {
        output.write(buildHeader(sampleRate, channels, bitsPerSample, dataSizeBytes = 0L))
    }

    fun patchSizes(
        file: File,
        dataByteCount: Long,
    ) {
        require(dataByteCount >= 0L) { "dataByteCount must be non-negative" }
        val riffChunkSize = (36L + dataByteCount).coerceAtMost(0xFFFFFFFFL).toInt()
        val dataSize = dataByteCount.coerceAtMost(0xFFFFFFFFL).toInt()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(4L)
            raf.write(intToLittleEndian(riffChunkSize))
            raf.seek(40L)
            raf.write(intToLittleEndian(dataSize))
        }
    }

    fun buildHeader(
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        dataSizeBytes: Long,
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val riffSize = (36L + dataSizeBytes).toInt()
        val dataSize = dataSizeBytes.toInt()

        return ByteBuffer.allocate(HEADER_SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('R'.code.toByte())
            put('I'.code.toByte())
            put('F'.code.toByte())
            put('F'.code.toByte())
            putInt(riffSize)
            put('W'.code.toByte())
            put('A'.code.toByte())
            put('V'.code.toByte())
            put('E'.code.toByte())
            put('f'.code.toByte())
            put('m'.code.toByte())
            put('t'.code.toByte())
            put(' '.code.toByte())
            putInt(16) // PCM fmt chunk size
            putShort(1.toShort()) // AudioFormat = 1 (PCM)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put('d'.code.toByte())
            put('a'.code.toByte())
            put('t'.code.toByte())
            put('a'.code.toByte())
            putInt(dataSize)
        }.array()
    }

    private fun intToLittleEndian(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
}

/**
 * Pure-Kotlin PCM 16-bit WAV codec.
 */
object WavCodec {
    fun writeMono16Bit(
        file: File,
        samples: FloatArray,
        sampleRate: Int,
    ) {
        file.parentFile?.mkdirs()
        val dataSizeBytes = samples.size.toLong() * 2L
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            out.write(
                WavHeader.buildHeader(
                    sampleRate = sampleRate,
                    channels = 1,
                    bitsPerSample = 16,
                    dataSizeBytes = dataSizeBytes,
                ),
            )
            val buffer = ByteArray(8192)
            var offset = 0
            for (sample in samples) {
                val clamped = sample.coerceIn(-1.0f, 1.0f)
                val pcm = (clamped * 32767.0f).roundToInt().coerceIn(-32768, 32767)
                buffer[offset++] = (pcm and 0xFF).toByte()
                buffer[offset++] = ((pcm ushr 8) and 0xFF).toByte()
                if (offset == buffer.size) {
                    out.write(buffer, 0, offset)
                    offset = 0
                }
            }
            if (offset > 0) {
                out.write(buffer, 0, offset)
            }
        }
    }

    fun readMono16Bit(file: File): WavData {
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            val riff = ByteArray(4)
            input.readFully(riff)
            require(String(riff, Charsets.US_ASCII) == "RIFF") { "Not a RIFF file" }
            readIntLe(input) // file size - 8
            val wave = ByteArray(4)
            input.readFully(wave)
            require(String(wave, Charsets.US_ASCII) == "WAVE") { "Not a WAVE file" }

            var audioFormat = 0
            var channels = 0
            var sampleRate = 0
            var bitsPerSample = 0
            var pcmBytes: ByteArray? = null

            while (input.available() >= 8) {
                val chunkIdBytes = ByteArray(4)
                val readCount = input.read(chunkIdBytes)
                if (readCount < 4) break
                val chunkId = String(chunkIdBytes, Charsets.US_ASCII)
                val chunkSize = readIntLe(input)
                require(chunkSize >= 0) { "Unsupported WAV chunk size: $chunkSize" }

                when (chunkId) {
                    "fmt " -> {
                        val fmtBytes = ByteArray(chunkSize)
                        input.readFully(fmtBytes)
                        val bb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = bb.short.toInt() and 0xFFFF
                        channels = bb.short.toInt() and 0xFFFF
                        sampleRate = bb.int
                        bb.int // byteRate
                        bb.short // blockAlign
                        bitsPerSample = bb.short.toInt() and 0xFFFF
                    }
                    "data" -> {
                        pcmBytes = ByteArray(chunkSize)
                        input.readFully(pcmBytes)
                        break
                    }
                    else -> {
                        skipFully(input, chunkSize.toLong())
                    }
                }
                if (chunkSize % 2 == 1 && input.available() > 0) {
                    input.readByte()
                }
            }

            require(audioFormat == 1) { "Only PCM WAV is supported, got format=$audioFormat" }
            require(channels == 1) { "Only mono WAV is supported, got channels=$channels" }
            require(bitsPerSample == 16) { "Only 16-bit WAV is supported, got bits=$bitsPerSample" }
            val raw = requireNotNull(pcmBytes) { "Missing data chunk in WAV file" }

            val sampleCount = raw.size / 2
            val samples = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val lo = raw[i * 2].toInt() and 0xFF
                val hi = raw[i * 2 + 1].toInt()
                val s = ((hi shl 8) or lo).toShort()
                samples[i] = s / 32768.0f
            }
            return WavData(sampleRate = sampleRate, channels = channels, samples = samples)
        }
    }

    private fun readIntLe(input: DataInputStream): Int {
        val b = ByteArray(4)
        input.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun skipFully(input: DataInputStream, bytes: Long) {
        var remaining = bytes
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped <= 0) {
                if (input.read() == -1) break
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }
}
