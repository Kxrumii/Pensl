package id.voca.audio.core.audio.playback

import id.voca.engine.GraphSpec
import id.voca.engine.PcmCacheReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlaybackState(
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val tailDurationMs: Long = 0L,
    val inTail: Boolean = false,
    val looping: Boolean = false,
    /** `true` saat yang terdengar audio asli tanpa efek (pembanding A/B). */
    val original: Boolean = false,
)

/**
 * Pemutaran satu audio lewat mesin efek: fokus audio, posisi, dan pembanding A/B. Dipakai dari thread utama;
 * [load] boleh dari thread latar selama belum ada panggilan lain.
 *
 * Pemutaran berhenti saat fokus hilang, headphone dicabut, atau aplikasi ke belakang, dan tidak menyala lagi
 * sendiri.
 */
class PlaybackController(
    initial: EnginePort?,
    private val focus: AudioFocusPort,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val sourceFactory: (() -> EnginePort)? = null,
    private val watchNoisy: (onNoisy: () -> Unit) -> (() -> Unit) = { {} },
) : AutoCloseable {
    private val mutableState = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    private var current = initial
    private val engine: EnginePort get() = checkNotNull(current)
    private var totalFrames = 0L
    private var ended = false
    private var tailElapsedMs = 0L
    private var closed = false
    private var poll: Job? = null
    private var unwatchNoisy: (() -> Unit)? = null

    /** Pertahankan sesi lama selama sumber baru dibuka agar gagal atau batal tidak menghilangkan playback. */
    suspend fun load(cache: File, graph: GraphSpec): PlaybackState {
        check(!closed)
        var prepared: EnginePort? = null
        fun prepare(port: EnginePort): Long {
            val frames = PcmCacheReader(cache).use { it.frames }
            port.loadSource(cache)
            port.setGraph(graph)
            return frames
        }
        try {
            val singleSession = mutableState.value
            if (sourceFactory == null) pause()
            val frames = if (sourceFactory != null) withContext(Dispatchers.IO) {
                prepare(sourceFactory.invoke().also { prepared = it })
            } else prepare(engine)
            check(!closed)
            val before = if (sourceFactory == null) singleSession else mutableState.value
            pause()
            if (prepared != null) {
                current?.close()
                current = prepared
                prepared = null
                if (before.original) engine.setGlobalBypass(true)
            }
            totalFrames = frames
            ended = false
            tailElapsedMs = 0L
            if (before.looping && frames > 0L) engine.setLoop(0L, frames)
            mutableState.value = PlaybackState(
                durationMs = millis(frames),
                looping = before.looping,
                original = before.original,
            )
            return before
        } finally {
            prepared?.close()
        }
    }

    fun setParam(id: Int, index: Int, value: Float) = !closed && engine.setParam(id, index, value)

    fun setGraph(graph: GraphSpec) {
        if (!closed) engine.setGraph(graph)
    }

    /** `false` bila fokus audio ditolak atau keluaran audio tidak bisa dibuka. */
    fun play(): Boolean {
        if (closed || totalFrames == 0L) return false
        if (mutableState.value.playing) return true
        if (!focus.request()) return false
        val currentState = mutableState.value
        if (ended || currentState.inTail || (currentState.durationMs > 0L && currentState.positionMs >= currentState.durationMs)) {
            seek(0f)
        }
        try {
            engine.play()
        } catch (_: IllegalStateException) {
            focus.abandon()
            return false
        }
        mutableState.update { it.copy(playing = true) }
        // Selama berbunyi, headphone yang dicabut menghentikan pemutaran, apa pun layar yang sedang tampil.
        unwatchNoisy = watchNoisy(::onNoisy)
        poll = scope.launch(dispatcher) {
            while (true) {
                delay(POLL_MS)
                val position = engine.position()
                val snapshot = mutableState.value
                val tailMs = if (snapshot.original) 0L else millis(position.tailFrames.toLong().coerceAtLeast(0L))
                val drainingTail = !snapshot.looping && position.frames >= totalFrames && !position.finished && tailMs > 0L
                if (drainingTail) {
                    tailElapsedMs = (tailElapsedMs + POLL_MS).coerceAtMost(tailMs)
                    mutableState.update {
                        it.copy(
                            positionMs = it.durationMs + tailElapsedMs,
                            tailDurationMs = tailMs,
                            inTail = true,
                        )
                    }
                } else {
                    tailElapsedMs = 0L
                    mutableState.update {
                        it.copy(
                            positionMs = millis(minOf(position.frames, totalFrames)),
                            tailDurationMs = tailMs,
                            inTail = false,
                        )
                    }
                }
                if (position.finished) {
                    ended = true
                    tailElapsedMs = 0L
                    mutableState.update { it.copy(inTail = false) }
                    pause()
                }
            }
        }
        return true
    }

    fun pause() {
        if (closed || !mutableState.value.playing) return
        poll?.cancel()
        unwatchNoisy?.invoke()
        unwatchNoisy = null
        engine.pause()
        focus.abandon()
        mutableState.update { it.copy(playing = false) }
    }

    /** [fraction] 0..1 dari panjang audio. */
    fun seek(fraction: Float) {
        if (closed) return
        val frame = (fraction.coerceIn(0f, 1f).toDouble() * totalFrames).toLong()
        engine.seek(frame)
        ended = false
        tailElapsedMs = 0L
        mutableState.update { it.copy(positionMs = millis(frame), inTail = false) }
    }

    fun setLooping(enabled: Boolean) {
        if (closed || enabled == mutableState.value.looping) return
        if (enabled && totalFrames > 0L) {
            engine.setLoop(0L, totalFrames)
            val snapshot = mutableState.value
            if (snapshot.inTail || ended || (snapshot.durationMs > 0L && snapshot.positionMs >= snapshot.durationMs)) {
                seek(0f)
            }
        } else if (!enabled) {
            engine.clearLoop()
        }
        mutableState.update { it.copy(looping = enabled, inTail = if (enabled) false else it.inTail) }
    }

    fun setOriginal(on: Boolean) {
        if (closed) return
        val snapshot = mutableState.value
        val pastSourceEnd = snapshot.inTail || (snapshot.playing && snapshot.durationMs > 0L && snapshot.positionMs >= snapshot.durationMs)
        engine.setGlobalBypass(on)
        if (on && pastSourceEnd) {
            ended = true
            tailElapsedMs = 0L
            pause()
            mutableState.update { it.copy(positionMs = it.durationMs, inTail = false, original = true) }
        } else {
            mutableState.update { it.copy(original = on) }
        }
    }

    fun onFocusLost() = pause()

    fun onNoisy() = pause()

    /** Layar tidak lagi terlihat: berhenti dan lepaskan stream keluaran supaya tidak memakan baterai. */
    fun onStop() {
        if (closed) return
        pause()
        current?.suspendOutput()
    }

    override fun close() {
        if (closed) return
        pause()
        closed = true
        current?.close()
    }

    private fun millis(frames: Long) = frames * 1_000L / SAMPLE_RATE

    private companion object {
        const val SAMPLE_RATE = 48_000L
        const val POLL_MS = 50L
    }
}
