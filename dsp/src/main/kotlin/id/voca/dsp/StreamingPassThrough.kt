package id.voca.dsp

data class PassThroughResult(
    val sampleCount: Long,
    val outputLufs: Double,
    val peakDb: Double,
    /** Jumlah sampel yang melewati ±1.0 dan dipotong. */
    val clippedSamples: Long,
    val elapsedMs: Long,
)

/**
 * Menyalin [SampleSource] ke [SampleSink] tanpa efek apa pun, dipakai untuk mode "Noise Reduction saja"
 * (tanpa rantai DSP). Satu-satunya perubahan adalah pemotongan puncak ke ±1.0 supaya hasilnya tidak
 * pecah saat ditulis sebagai PCM 16-bit. Loudness dan puncak keluaran dihitung dalam lintasan yang sama.
 */
object StreamingPassThrough {
    fun copy(
        source: SampleSource,
        sink: SampleSink,
        blockSamples: Int = StreamingStudioDspChain.DEFAULT_BLOCK_SAMPLES,
        progress: StreamingProgress? = null,
    ): PassThroughResult {
        require(blockSamples > 0) { "blockSamples must be positive" }
        val startNanos = System.nanoTime()
        val meter = StreamingLoudnessMeter(source.sampleRate)
        val peak = PeakTracker()
        var sampleCount = 0L
        var clipped = 0L
        progress?.begin(0, 1)
        source.forEachBlock(blockSamples) { block ->
            progress?.advance(block.size)
            val out = block.copyOf()
            for (i in out.indices) {
                val v = out[i]
                if (v > 1.0f) {
                    out[i] = 1.0f
                    clipped++
                } else if (v < -1.0f) {
                    out[i] = -1.0f
                    clipped++
                }
            }
            meter.add(out)
            peak.add(out)
            sink.write(out)
            sampleCount += out.size
        }
        return PassThroughResult(
            sampleCount = sampleCount,
            outputLufs = meter.integratedLufs(),
            peakDb = peak.peakDb(),
            clippedSamples = clipped,
            elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L,
        )
    }
}
