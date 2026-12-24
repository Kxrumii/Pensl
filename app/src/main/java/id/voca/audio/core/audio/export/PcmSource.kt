package id.voca.audio.core.audio.export

import id.voca.audio.core.audio.importer.DecodeStream
import id.voca.audio.core.audio.importer.PcmCacheProvider
import id.voca.audio.core.audio.importer.RateConverter
import id.voca.engine.AudioResampler
import java.io.Closeable
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Aliran PCM float berselang-seling yang akan diubah formatnya atau di-encode. */
interface PcmSource : Closeable {
    val sampleRate: Int
    val channels: Int

    /** Perkiraan untuk progres; 0 bila tidak diketahui. */
    val totalFrames: Long

    /**
     * Mengisi [buffer] dari awal dan mengembalikan jumlah frame yang terisi, 0 hanya bila sudah habis.
     * [buffer] minimal selebar satu frame.
     */
    fun read(buffer: FloatArray): Int
}

/** Potongan berukuran bebas dari [next] (`null` = habis) dibaca ulang seukuran buffer pemanggil. */
private abstract class ChunkedSource : PcmSource {
    private var chunk = FloatArray(0)
    private var at = 0
    private var ended = false

    protected abstract fun next(): FloatArray?

    final override fun read(buffer: FloatArray): Int {
        val wanted = buffer.size / channels * channels
        var filled = 0
        while (filled < wanted) {
            if (at == chunk.size) {
                if (ended) break
                val more = next()
                if (more == null) {
                    ended = true
                    break
                }
                chunk = more
                at = 0
                continue
            }
            val count = minOf(wanted - filled, chunk.size - at)
            chunk.copyInto(buffer, filled, at, at + count)
            at += count
            filled += count
        }
        return filled / channels
    }
}

/** Keluaran dekoder. Lebih dari dua kanal dilipat ke stereo, sama seperti saat diimpor. */
class DecoderPcmSource(private val stream: DecodeStream) : PcmSource by DecodedChunks(stream)

private class DecodedChunks(private val stream: DecodeStream) : ChunkedSource() {
    private val inChannels = stream.channels
    override val sampleRate = stream.sampleRate
    override val channels = minOf(inChannels, 2)
    override val totalFrames = stream.durationMs * sampleRate / 1_000L

    override fun next(): FloatArray? = stream.read()?.let { PcmCacheProvider.downmix(it, inChannels) }

    override fun close() = stream.close()
}

/** WAV PCM 16/24-bit atau float 32-bit, termasuk keluaran render offline. */
class WavPcmSource private constructor(private val wav: OpenWav) : PcmSource by wav {
    constructor(file: File) : this(OpenWav.open(file))
}

private class OpenWav(
    private val input: DataInputStream,
    override val sampleRate: Int,
    override val channels: Int,
    private val bytesPerSample: Int,
    dataBytes: Long,
) : PcmSource {
    override val totalFrames = dataBytes / (bytesPerSample.toLong() * channels)
    private var framesLeft = totalFrames
    private var bytes = ByteArray(0)

    override fun read(buffer: FloatArray): Int {
        val frames = minOf(framesLeft, (buffer.size / channels).toLong()).toInt()
        if (frames == 0) return 0
        val samples = frames * channels
        val size = samples * bytesPerSample
        if (bytes.size < size) bytes = ByteArray(size)
        input.readFully(bytes, 0, size)
        val data = ByteBuffer.wrap(bytes, 0, size).order(ByteOrder.LITTLE_ENDIAN)
        when (bytesPerSample) {
            2 -> for (i in 0 until samples) buffer[i] = data.short / 32_768f
            3 -> for (i in 0 until samples) {
                val low = data.get().toInt() and 0xFF
                val mid = data.get().toInt() and 0xFF
                val high = data.get().toInt()
                buffer[i] = ((high shl 16) or (mid shl 8) or low) / 8_388_608f
            }
            else -> for (i in 0 until samples) buffer[i] = data.float
        }
        framesLeft -= frames
        return frames
    }

    override fun close() = input.close()

    companion object {
        fun open(file: File): OpenWav {
            val input = DataInputStream(file.inputStream().buffered())
            try {
                return readUpToData(input)
            } catch (e: Throwable) {
                input.close()
                throw e
            }
        }

        /** Membaca header sampai awal chunk `data`. */
        private fun readUpToData(input: DataInputStream): OpenWav {
            val riff = ByteArray(12).also { input.readFully(it) }
            if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF") throw IOException("bukan WAV")
            var sampleRate = 0
            var channels = 0
            var bytesPerSample = 0
            val chunk = ByteArray(8)
            while (true) {
                input.readFully(chunk)
                val id = String(chunk, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunk, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                if (id == "data") {
                    if (channels == 0) throw IOException("chunk fmt tidak ada")
                    return OpenWav(input, sampleRate, channels, bytesPerSample, size)
                }
                if (size > MAX_CHUNK_BYTES) throw IOException("chunk $id terlalu besar")
                val body = ByteArray((size + size % 2).toInt()).also { input.readFully(it) }
                if (id == "fmt ") {
                    val fmt = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
                    val format = fmt.getShort(0).toInt()
                    val bits = fmt.getShort(14).toInt()
                    if (!(format == 1 && (bits == 16 || bits == 24)) && !(format == 3 && bits == 32)) {
                        throw IOException("format WAV tidak didukung")
                    }
                    channels = fmt.getShort(2).toInt()
                    sampleRate = fmt.getInt(4)
                    bytesPerSample = bits / 8
                    if (channels < 1 || sampleRate < 1) throw IOException("chunk fmt tidak sah")
                }
            }
        }

        private const val MAX_CHUNK_BYTES = 1L shl 20
    }
}

/** Rata-rata semua kanal. Sumber mono dikembalikan apa adanya. */
fun PcmSource.downmixed(): PcmSource = if (channels == 1) this else Downmixed(this)

/** Gandakan sumber mono ke stereo L/R. Sumber stereo atau lebih dikembalikan apa adanya. */
fun PcmSource.upmixedToStereo(): PcmSource = if (channels >= 2) this else UpmixedToStereo(this)

private class UpmixedToStereo(private val inner: PcmSource) : PcmSource {
    override val sampleRate get() = inner.sampleRate
    override val channels = 2
    override val totalFrames get() = inner.totalFrames
    private var scratch = FloatArray(0)

    override fun read(buffer: FloatArray): Int {
        val framesRequested = buffer.size / 2
        if (scratch.size != framesRequested) scratch = FloatArray(framesRequested)
        val frames = inner.read(scratch)
        for (i in 0 until frames) {
            val s = scratch[i]
            buffer[i * 2] = s
            buffer[i * 2 + 1] = s
        }
        return frames
    }

    override fun close() = inner.close()
}

private class Downmixed(private val inner: PcmSource) : PcmSource {
    override val sampleRate get() = inner.sampleRate
    override val channels = 1
    override val totalFrames get() = inner.totalFrames
    private var scratch = FloatArray(0)

    override fun read(buffer: FloatArray): Int {
        val inChannels = inner.channels
        val size = buffer.size * inChannels
        if (scratch.size != size) scratch = FloatArray(size)
        val frames = inner.read(scratch)
        for (i in 0 until frames) {
            var sum = 0f
            for (c in 0 until inChannels) sum += scratch[i * inChannels + c]
            buffer[i] = sum / inChannels
        }
        return frames
    }

    override fun close() = inner.close()
}

/** Sumber pada sample rate [rate]. Bila sudah sama, dikembalikan apa adanya tanpa resampler. */
fun PcmSource.resampled(
    rate: Int,
    factory: (inRate: Int, outRate: Int, channels: Int) -> RateConverter = ::engineResampler,
): PcmSource = if (rate == sampleRate) this else Resampled(this, rate, factory(sampleRate, rate, channels))

internal fun engineResampler(inRate: Int, outRate: Int, channels: Int): RateConverter {
    val resampler = AudioResampler(inRate, outRate, channels)
    return object : RateConverter {
        override fun process(interleaved: FloatArray, frames: Int) = resampler.process(interleaved, frames)
        override fun finish() = resampler.finish()
        override fun close() = resampler.close()
    }
}

private class Resampled(
    private val inner: PcmSource,
    override val sampleRate: Int,
    private val converter: RateConverter,
) : ChunkedSource() {
    override val channels = inner.channels
    override val totalFrames = inner.totalFrames * sampleRate / inner.sampleRate
    private val input = FloatArray(BLOCK_FRAMES * channels)
    private var drained = false

    override fun next(): FloatArray? {
        if (drained) return null
        val frames = inner.read(input)
        if (frames == 0) {
            drained = true
            return converter.finish()
        }
        return converter.process(input, frames)
    }

    override fun close() {
        converter.close()
        inner.close()
    }

    private companion object {
        const val BLOCK_FRAMES = 4_096
    }
}
