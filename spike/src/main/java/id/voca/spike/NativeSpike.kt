package id.voca.spike

/** Jembatan JNI ke mesin spike. Sekali pakai. */
object NativeSpike {
    init {
        System.loadLibrary("spike")
    }

    external fun start(repeat: Int, burstMultiplier: Int): Boolean

    external fun stop()

    /** [avgLoad, maxLoad, xruns, latencyMs, burst, bufferFrames, sampleRate, misses, perfMode, sharing, nodes, api] */
    external fun stats(): FloatArray
}
