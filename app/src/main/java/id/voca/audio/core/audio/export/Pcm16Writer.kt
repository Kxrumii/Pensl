package id.voca.audio.core.audio.export

import id.voca.dsp.WavHeader
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.random.Random

/** WAV float 32-bit (keluaran render offline) menjadi WAV PCM 16-bit dengan dither TPDF. */
object Pcm16Writer {
    private const val BLOCK_BYTES = 64 * 1024

    fun convert(floatWav: File, out: File, checkCancelled: () -> Unit = {}) {
        DataInputStream(floatWav.inputStream().buffered()).use { input ->
            val format = readUpToData(input)
            val samples = format.dataBytes / 4
            out.outputStream().buffered().use { output ->
                output.write(WavHeader.buildHeader(format.sampleRate, format.channels, 16, samples * 2))
                val source = ByteBuffer.allocate(BLOCK_BYTES).order(ByteOrder.LITTLE_ENDIAN)
                val target = ByteBuffer.allocate(BLOCK_BYTES / 2).order(ByteOrder.LITTLE_ENDIAN)
                var left = samples
                while (left > 0) {
                    checkCancelled()
                    val count = minOf(left, (BLOCK_BYTES / 4).toLong()).toInt()
                    input.readFully(source.array(), 0, count * 4)
                    target.clear()
                    for (i in 0 until count) target.putShort(quantize(source.getFloat(i * 4)))
                    output.write(target.array(), 0, count * 2)
                    left -= count
                }
            }
        }
    }

    /** Dua acak seragam dikurangkan menghasilkan dither segitiga selebar ±1 LSB. */
    private fun quantize(sample: Float): Short {
        val value = if (sample.isNaN()) 0f else sample.coerceIn(-2f, 2f)
        val dither = Random.nextFloat() - Random.nextFloat()
        return (value * 32_767f + dither).roundToInt().coerceIn(-32_768, 32_767).toShort()
    }

    private class FloatFormat(val sampleRate: Int, val channels: Int, val dataBytes: Long)

    /** Membaca header sampai awal chunk `data`. */
    private fun readUpToData(input: DataInputStream): FloatFormat {
        val riff = ByteArray(12).also { input.readFully(it) }
        if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF") throw IOException("bukan WAV")
        var sampleRate = 0
        var channels = 0
        val chunk = ByteArray(8)
        while (true) {
            input.readFully(chunk)
            val id = String(chunk, 0, 4, Charsets.US_ASCII)
            val size = ByteBuffer.wrap(chunk, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            if (id == "data") {
                if (channels == 0) throw IOException("chunk fmt tidak ada")
                return FloatFormat(sampleRate, channels, size)
            }
            val body = ByteArray((size + size % 2).toInt()).also { input.readFully(it) }
            if (id == "fmt ") {
                val fmt = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
                if (fmt.getShort(0).toInt() != 3 || fmt.getShort(14).toInt() != 32) throw IOException("bukan float 32-bit")
                channels = fmt.getShort(2).toInt()
                sampleRate = fmt.getInt(4)
            }
        }
    }
}
