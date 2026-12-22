package id.voca.spike

/** Jembatan JNI ke mesin spike. Sekali pakai. */
object NativeSpike {
    init {
        System.loadLibrary("spike")
    }

    external fun start(repeat: Int, burstMultiplier: Int, flags: Int): Boolean   // bit0 = ADPF, bit1 = DSP dioptimasi, bit2 = shimmer Signalsmith

    /** Render offline ke WAV 16-bit stereo untuk didengarkan. repeat = 0 berarti sinyal kering. */
    external fun render(path: String, repeat: Int, flags: Int, seconds: Float): Boolean

    external fun stop()

    /** [avgLoad, maxLoad, xruns, latencyMs, burst, bufferFrames, sampleRate, misses, perfMode, sharing, nodes, api, avgUs] */
    external fun stats(): FloatArray
}
