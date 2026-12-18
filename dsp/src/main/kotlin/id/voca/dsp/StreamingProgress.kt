package id.voca.dsp

/**
 * Pemantau pemrosesan per potongan: melaporkan kemajuan dan memberi kesempatan membatalkan.
 *
 * [checkCancelled] dipanggil tiap potongan dan boleh melempar (mis. `CancellationException`)
 * untuk menghentikan proses. [onProgress] menerima urutan lintasan (mulai dari 0), jumlah
 * lintasan, dan bagian lintasan yang sudah selesai (0..1).
 */
class StreamingProgress(
    val totalSamples: Long,
    val onProgress: (pass: Int, passCount: Int, fractionInPass: Float) -> Unit = { _, _, _ -> },
    val checkCancelled: () -> Unit = {},
) {
    private var pass = 0
    private var passCount = 1
    private var done = 0L

    internal fun begin(pass: Int, passCount: Int) {
        this.pass = pass
        this.passCount = passCount
        done = 0L
        checkCancelled()
        onProgress(pass, passCount, 0f)
    }

    internal fun advance(samples: Int) {
        done += samples
        checkCancelled()
        val fraction = if (totalSamples > 0L) (done.toDouble() / totalSamples).toFloat().coerceIn(0f, 1f) else 0f
        onProgress(pass, passCount, fraction)
    }
}
