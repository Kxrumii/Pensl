package id.voca.engine

/**
 * Pengubah sample rate offline untuk impor audio (sinc berjendela Kaiser di kode native). Sampel berselang-seling per
 * channel. Dipakai dari satu thread: panggil [process] per blok, lalu [finish] sekali, lalu [close].
 */
class AudioResampler(inRate: Int, outRate: Int = 48_000, private val channels: Int) : AutoCloseable {

    private var handle: Long

    init {
        require(inRate in RATES && outRate in RATES) { "Sample rate di luar jangkauan: $inRate ke $outRate" }
        require(channels in 1..8) { "Jumlah channel tidak didukung: $channels" }
        handle = NativeEngine.resamplerCreate(inRate, outRate, channels)
        check(handle != 0L) { "Resampler gagal dibuat" }
    }

    /** Mengolah [frames] frame pertama di [interleaved] dan mengembalikan keluaran yang sudah siap. */
    fun process(interleaved: FloatArray, frames: Int): FloatArray {
        check(handle != 0L) { "Resampler sudah ditutup" }
        require(frames >= 0 && frames.toLong() * channels <= interleaved.size) { "Jumlah frame melebihi array" }
        return checkNotNull(NativeEngine.resamplerProcess(handle, interleaved, frames)) { "Resampling gagal" }
    }

    /** Sisa keluaran di ujung berkas. */
    fun finish(): FloatArray {
        check(handle != 0L) { "Resampler sudah ditutup" }
        return checkNotNull(NativeEngine.resamplerFinish(handle)) { "Resampling gagal" }
    }

    override fun close() {
        if (handle != 0L) NativeEngine.resamplerDestroy(handle)
        handle = 0L
    }

    private companion object {
        val RATES = 1_000..768_000
    }
}
