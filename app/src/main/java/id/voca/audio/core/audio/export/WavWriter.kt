package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import id.voca.dsp.WavHeader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong
import kotlin.random.Random

/** Keterangan yang ditanam di berkas hasil. Kolom kosong tidak ditulis. */
data class AudioMetadata(val title: String, val artist: String = "", val album: String = "")

/**
 * Menulis [PcmSource] menjadi WAV PCM 16-bit, 24-bit, atau float 32-bit. Tanpa metadata, header-nya tepat
 * 44 byte; metadata ditaruh di chunk `LIST/INFO` sesudah data.
 *
 * Skala bilangan bulatnya sama dengan pembacaannya (2^15 dan 2^23), sehingga tanpa dither sumber 16-bit dan
 * 24-bit keluar persis sama.
 */
object WavWriter {
    private const val BLOCK_FRAMES = 8_192
    private const val FORMAT_FLOAT = 3

    /** Ukuran RIFF hanya 32-bit; disisakan 1 MB untuk header dan metadata. */
    private const val MAX_DATA_BYTES = 0xFFFFFFFFL - (1L shl 20)

    fun write(
        source: PcmSource,
        out: File,
        depth: BitDepth,
        dither: Boolean,
        metadata: AudioMetadata?,
        onProgress: (Float) -> Unit = {},
        checkCancelled: () -> Unit = {},
        maxDataBytes: Long = MAX_DATA_BYTES,
    ) {
        val bytesPerSample = when (depth) {
            BitDepth.PCM16 -> 2
            BitDepth.PCM24 -> 3
            BitDepth.FLOAT32 -> 4
        }
        var finished = false
        try {
            var dataBytes = 0L
            out.outputStream().buffered().use { output ->
                output.write(header(source, bytesPerSample, depth, 0L))
                val samples = FloatArray(BLOCK_FRAMES * source.channels)
                val bytes = ByteBuffer.allocate(samples.size * bytesPerSample).order(ByteOrder.LITTLE_ENDIAN)
                var framesDone = 0L
                while (true) {
                    checkCancelled()
                    val frames = source.read(samples)
                    if (frames == 0) break
                    val count = frames * source.channels
                    dataBytes += count.toLong() * bytesPerSample
                    if (dataBytes > maxDataBytes) throw ExportException(UiText.of(R.string.export_wav_too_large))
                    bytes.clear()
                    encode(samples, count, depth, dither, bytes)
                    output.write(bytes.array(), 0, bytes.position())
                    framesDone += frames
                    if (source.totalFrames > 0) onProgress(minOf(1f, framesDone.toFloat() / source.totalFrames))
                }
                if (dataBytes % 2 == 1L) output.write(0)
                metadata?.let { output.write(infoChunk(it)) }
            }
            RandomAccessFile(out, "rw").use { it.write(header(source, bytesPerSample, depth, dataBytes, out.length())) }
            onProgress(1f)
            finished = true
        } finally {
            if (!finished) out.delete()
        }
    }

    private fun header(
        source: PcmSource,
        bytesPerSample: Int,
        depth: BitDepth,
        dataBytes: Long,
        fileBytes: Long = WavHeader.HEADER_SIZE_BYTES.toLong(),
    ): ByteArray {
        val header = WavHeader.buildHeader(source.sampleRate, source.channels, bytesPerSample * 8, dataBytes)
        val view = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        view.putInt(4, (fileBytes - 8).toInt())
        if (depth == BitDepth.FLOAT32) view.putShort(20, FORMAT_FLOAT.toShort())
        return header
    }

    private fun encode(samples: FloatArray, count: Int, depth: BitDepth, dither: Boolean, out: ByteBuffer) {
        for (i in 0 until count) {
            val sample = if (samples[i].isNaN()) 0f else samples[i]
            when (depth) {
                BitDepth.PCM16 -> out.putShort(quantize(sample, 32_768, dither).toShort())
                BitDepth.PCM24 -> {
                    val value = quantize(sample, 8_388_608, dither)
                    out.put(value.toByte()).put((value shr 8).toByte()).put((value shr 16).toByte())
                }
                BitDepth.FLOAT32 -> out.putFloat(sample)
            }
        }
    }

    /** Dua acak seragam dikurangkan menghasilkan dither segitiga selebar ±1 LSB. */
    internal fun quantize(sample: Float, scale: Int, dither: Boolean): Int {
        var value = sample.coerceIn(-2f, 2f).toDouble() * scale
        if (dither) value += (Random.nextFloat() - Random.nextFloat()).toDouble()
        return value.roundToLong().coerceIn(-scale.toLong(), scale - 1L).toInt()
    }

    private fun infoChunk(metadata: AudioMetadata): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("INFO".toByteArray(Charsets.US_ASCII))
        listOf("INAM" to metadata.title, "IART" to metadata.artist, "IPRD" to metadata.album)
            .filter { it.second.isNotBlank() }
            .forEach { (tag, value) ->
                val text = value.toByteArray(Charsets.UTF_8)
                val size = text.size + 1
                body.write(tag.toByteArray(Charsets.US_ASCII))
                body.write(littleEndian(size))
                body.write(text)
                repeat(1 + size % 2) { body.write(0) }
            }
        if (body.size() == 4) return ByteArray(0)
        return "LIST".toByteArray(Charsets.US_ASCII) + littleEndian(body.size()) + body.toByteArray()
    }

    private fun littleEndian(value: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
}
