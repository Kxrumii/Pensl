package id.voca.audio

import id.voca.engine.EngineStats

// avgMicros merupakan rata-rata kumulatif sejak stream dimulai.
internal fun intervalMicros(previous: EngineStats, current: EngineStats): Double =
    (current.avgMicros * current.callbacks - previous.avgMicros * previous.callbacks) /
        (current.callbacks - previous.callbacks)

internal fun overBudget(previous: EngineStats, current: EngineStats): Boolean =
    intervalMicros(previous, current) >= current.framesPerBurst * 700_000.0 / current.sampleRate

internal fun playbackFault(previous: EngineStats, current: EngineStats): String? = when {
    previous.sampleRate <= 0 || previous.framesPerBurst <= 0 ||
        current.sampleRate <= 0 || current.framesPerBurst <= 0 -> "invalid stream"
    previous.sampleRate != current.sampleRate || previous.framesPerBurst != current.framesPerBurst -> "stream format changed"
    !current.running || current.reopenCount != previous.reopenCount -> "stream interrupted"
    current.callbacks <= previous.callbacks -> "callbacks stalled or reset"
    current.xruns != previous.xruns -> "xrun"
    current.underrunFrames != previous.underrunFrames -> "underrun"
    else -> {
        val micros = intervalMicros(previous, current)
        if (!micros.isFinite() || micros < 0) "invalid callback time" else null
    }
}
