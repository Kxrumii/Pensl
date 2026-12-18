package id.voca.dsp

/**
 * Sumber sampel mono float yang dibaca per potongan, supaya audio panjang tidak perlu dimuat
 * seluruhnya ke memori. Sumber boleh dibuka beberapa kali (tiap lintasan membaca dari awal).
 */
interface SampleSource {
    val sampleRate: Int

    fun open(): SampleReader
}

interface SampleReader : AutoCloseable {
    /** Mengisi [buffer] dari awal. Mengembalikan jumlah sampel yang terisi, atau -1 bila sudah habis. */
    fun read(buffer: FloatArray): Int

    override fun close() = Unit
}

/** Tujuan hasil proses. [write] dipanggil berurutan dan potongannya digabung menjadi sinyal utuh. */
interface SampleSink {
    fun write(samples: FloatArray)
}

class ArraySampleSource(
    private val samples: FloatArray,
    override val sampleRate: Int,
) : SampleSource {
    override fun open(): SampleReader = object : SampleReader {
        private var position = 0

        override fun read(buffer: FloatArray): Int {
            if (position >= samples.size) return -1
            val count = minOf(buffer.size, samples.size - position)
            System.arraycopy(samples, position, buffer, 0, count)
            position += count
            return count
        }
    }
}

/** Mengumpulkan hasil ke memori. Hanya untuk tes dan sinyal pendek. */
class ArraySampleSink : SampleSink {
    private var data = FloatArray(0)
    private var size = 0

    override fun write(samples: FloatArray) {
        if (size + samples.size > data.size) {
            data = data.copyOf(maxOf(data.size * 2, size + samples.size))
        }
        System.arraycopy(samples, 0, data, size, samples.size)
        size += samples.size
    }

    fun toFloatArray(): FloatArray = data.copyOf(size)
}
