package id.voca.audio.core.audio

/**
 * Cek awal sebelum Studio memuat rekaman ke memori. Sejak pemrosesan per potongan (#27), guard hanya
 * dipakai di jalur lama yang masih memuat seluruh rekaman (MossFormer2).
 *
 * Jalur lama menyimpan audio sebagai `FloatArray`
 * dan beberapa salinannya hidup bersamaan (mentah, hasil denoiser, salinan kerja DSP, cache), jadi
 * rekaman panjang bisa memicu OutOfMemoryError di perangkat dengan heap kecil.
 *
 * Angka dikalibrasi dari hasil ukur di emulator (batas heap 192 MB, Android 37, `StudioHeapProfileTest`):
 * puncak heap Java 32 byte per sampel untuk DSP saja, 36 untuk DPDFNet 48 kHz, 44 untuk GTCRN.
 * Rekaman 2 menit sudah menembus batas di model manapun, dan 1 menit memakai 45% sampai 62% heap.
 */
object StudioMemoryGuard {
    /** Puncak terukur terbesar (GTCRN, 44 byte) dibulatkan ke atas sebagai margin. */
    const val PEAK_BYTES_PER_SAMPLE = 48L

    /** Bagian heap yang boleh dipakai pipeline; sisanya untuk UI, player, fragmentasi, dan runtime. */
    const val SAFE_HEAP_FRACTION = 0.75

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
