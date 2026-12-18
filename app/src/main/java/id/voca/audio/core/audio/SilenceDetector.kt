package id.voca.audio.core.audio

import kotlin.math.abs

/**
 * Mendeteksi mikrofon yang dibisukan sistem. Saat aplikasi lain (mis. panggilan atau WhatsApp)
 * mengambil mikrofon, `AudioRecord` tetap mengembalikan sampel tetapi bernilai nol, jadi rekaman
 * tidak gagal dan tidak berhenti, hanya hening. Ruangan yang sangat sepi tetap menghasilkan
 * derau kecil, sehingga rentetan sampel nol yang panjang menandakan mikrofon dibisukan.
 */
class SilenceDetector(
    private val sampleRateHz: Int,
    private val thresholdMs: Long = DEFAULT_THRESHOLD_MS,
    private val peakCeiling: Int = DEFAULT_PEAK_CEILING,
) {
    private var silentSamples = 0L

    /** Memproses satu blok sampel dan mengembalikan true bila sudah hening cukup lama. */
    fun feed(buffer: ShortArray, count: Int): Boolean {
        var peak = 0
        for (i in 0 until count) {
            val v = abs(buffer[i].toInt())
            if (v > peak) peak = v
        }
        if (peak > peakCeiling) {
            silentSamples = 0L
        } else {
            silentSamples += count
        }
        return isSilent()
    }

    fun isSilent(): Boolean = silentSamples * 1_000L >= thresholdMs * sampleRateHz

    fun reset() {
        silentSamples = 0L
    }

    companion object {
        const val DEFAULT_THRESHOLD_MS = 3_000L
        const val DEFAULT_PEAK_CEILING = 1
    }
}
