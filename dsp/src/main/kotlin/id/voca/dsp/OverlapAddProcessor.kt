package id.voca.dsp

import kotlin.math.PI
import kotlin.math.cos

/**
 * Menjalankan pemroses per jendela (mis. denoiser neural) pada sinyal panjang tanpa memuatnya utuh.
 * Jendela berurutan saling tumpang [overlapSamples] sampel dan sambungannya di-crossfade dengan
 * kurva cosinus, sehingga transien awal tiap jendela (state model mulai dari nol) tidak terdengar
 * dan tidak ada klik di sambungan.
 *
 * Pada rekaman yang lebih pendek dari satu jendela, hasilnya sama persis dengan menjalankan
 * [windowFn] sekali pada seluruh sinyal.
 */
object OverlapAddProcessor {
    fun process(
        source: SampleSource,
        sink: SampleSink,
        windowSamples: Int,
        overlapSamples: Int,
        beforeWindow: () -> Unit = {},
        windowFn: (FloatArray) -> FloatArray,
    ) {
        require(overlapSamples >= 0) { "overlapSamples must not be negative" }
        require(windowSamples > overlapSamples * 2) { "windowSamples must be larger than twice the overlap" }
        val step = windowSamples - overlapSamples

        source.open().use { reader ->
            var carried = FloatArray(0)
            var tail = FloatArray(0)
            var first = true

            while (true) {
                val wanted = if (first) windowSamples else step
                val input = readExactly(reader, carried, wanted)
                if (input == null) break // sumber habis tepat di akhir jendela sebelumnya
                beforeWindow()
                val isLast = input.size < carried.size + wanted
                val out = windowFn(input)
                require(out.size == input.size) { "windowFn harus mengembalikan panjang yang sama (${out.size} != ${input.size})" }

                if (!first) crossfadeHead(out, tail)
                if (isLast || input.size <= overlapSamples * 2) {
                    sink.write(out)
                    tail = FloatArray(0)
                    carried = FloatArray(0)
                    break
                }
                sink.write(out.copyOfRange(0, out.size - overlapSamples))
                tail = out.copyOfRange(out.size - overlapSamples, out.size)
                carried = input.copyOfRange(input.size - overlapSamples, input.size)
                first = false
            }
            if (tail.isNotEmpty()) sink.write(tail)
        }
    }

    /** Membaca sampai [wanted] sampel baru di belakang [carried]. Mengembalikan null bila tidak ada sampel baru. */
    private fun readExactly(reader: SampleReader, carried: FloatArray, wanted: Int): FloatArray? {
        val total = FloatArray(carried.size + wanted)
        System.arraycopy(carried, 0, total, 0, carried.size)
        var filled = 0
        while (filled < wanted) {
            val buffer = FloatArray(minOf(READ_CHUNK_SAMPLES, wanted - filled))
            val n = reader.read(buffer)
            if (n < 0) break
            System.arraycopy(buffer, 0, total, carried.size + filled, n)
            filled += n
        }
        if (filled == 0) return null
        return if (filled == wanted) total else total.copyOf(carried.size + filled)
    }

    private fun crossfadeHead(out: FloatArray, previousTail: FloatArray) {
        val n = minOf(previousTail.size, out.size)
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(PI * (i + 0.5) / previousTail.size)
            out[i] = (previousTail[i] * (1.0 - w) + out[i] * w).toFloat()
        }
    }

    private const val READ_CHUNK_SAMPLES = 1 shl 16
}
