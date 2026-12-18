package id.voca.audio.core.audio

/**
 * Cek awal sebelum Studio memuat rekaman ke memori. Pipeline menyimpan audio sebagai `FloatArray`
 * dan beberapa salinannya hidup bersamaan (mentah, hasil denoiser, salinan kerja DSP, cache), jadi
 * rekaman panjang bisa memicu OutOfMemoryError di perangkat dengan heap kecil.
 *
 * Angka di sini estimasi statis, belum hasil ukur di perangkat. Setelah profil heap 10 dan 20 menit
 * (issue #8), [PEAK_BYTES_PER_SAMPLE] dan [SAFE_HEAP_FRACTION] disesuaikan.
 */
object StudioMemoryGuard {
    /** Perkiraan konservatif puncak memori per sampel: sekitar 4 salinan float ditambah buffer antara. */
    const val PEAK_BYTES_PER_SAMPLE = 20L

    /** Bagian heap yang boleh dipakai pipeline; sisanya untuk UI, player, dan runtime. */
    const val SAFE_HEAP_FRACTION = 0.6

    /** Rekaman Studio selalu 48 kHz mono (lihat AudioCaptureEngine.SAMPLE_RATE). */
    const val ASSUMED_SAMPLE_RATE_HZ = AudioCaptureEngine.SAMPLE_RATE

    private const val WAV_HEADER_BYTES = 44L
    private const val BYTES_PER_PCM16_SAMPLE = 2L

    sealed interface Verdict {
        data object Ok : Verdict

        data class TooLong(val actualDurationMs: Long, val maxDurationMs: Long) : Verdict
    }

    fun maxSafeSamples(maxMemoryBytes: Long): Long =
        (maxMemoryBytes * SAFE_HEAP_FRACTION).toLong() / PEAK_BYTES_PER_SAMPLE

    fun sampleCountFromWavLength(fileLengthBytes: Long): Long =
        ((fileLengthBytes - WAV_HEADER_BYTES).coerceAtLeast(0L)) / BYTES_PER_PCM16_SAMPLE

    fun check(sampleCount: Long, sampleRateHz: Int, maxMemoryBytes: Long): Verdict {
        val limit = maxSafeSamples(maxMemoryBytes)
        if (sampleCount <= limit) return Verdict.Ok
        return Verdict.TooLong(
            actualDurationMs = sampleCount * 1_000L / sampleRateHz,
            maxDurationMs = limit * 1_000L / sampleRateHz,
        )
    }
}

/** Dilempar sebelum rekaman dimuat bila estimasi memorinya melebihi batas aman perangkat. */
class StudioInputTooLongException(
    val actualDurationMs: Long,
    val maxDurationMs: Long,
) : IllegalStateException(
    "Rekaman ${actualDurationMs / 1_000L} detik melebihi batas aman ${maxDurationMs / 1_000L} detik",
)
