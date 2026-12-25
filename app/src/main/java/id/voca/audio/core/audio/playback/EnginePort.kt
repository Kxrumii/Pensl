package id.voca.audio.core.audio.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.core.content.ContextCompat
import id.voca.engine.AudioEngine
import id.voca.engine.GraphSpec
import java.io.File

/** Posisi baca sumber dalam frame 48 kHz. [finished]: sumber habis dan ekor efek sudah selesai diputar. */
data class EnginePosition(val frames: Long, val finished: Boolean, val tailFrames: Int = 0)

/** Bagian [AudioEngine] yang dipakai pemutaran, dipisah supaya [PlaybackController] bisa dites di JVM. */
interface EnginePort : AutoCloseable {
    fun loadSource(file: File)
    fun setGraph(spec: GraphSpec)
    fun play()
    fun pause()
    /** Menutup stream keluaran; [play] membukanya lagi. */
    fun suspendOutput()
    fun seek(frame: Long)
    fun setNodeBypass(id: Int, bypass: Boolean): Boolean = false
    fun trySeek(frame: Long): Boolean { seek(frame); return true }
    fun tryBypass(bypass: Boolean): Boolean { setGlobalBypass(bypass); return true }
    fun setParam(id: Int, index: Int, value: Float): Boolean = false
    fun setGlobalBypass(bypass: Boolean)
    fun setLoop(start: Long, end: Long): Boolean = false
    fun clearLoop(): Boolean = false
    fun position(): EnginePosition
}

class AudioEnginePort(private val engine: AudioEngine = AudioEngine()) : EnginePort {
    override fun loadSource(file: File) = engine.loadSource(file)
    override fun setGraph(spec: GraphSpec) {
        val errors = engine.setGraph(spec)
        check(errors.isEmpty()) { "Graf tidak valid: $errors" }
    }
    override fun play() = engine.play()
    override fun pause() = engine.pause()
    override fun suspendOutput() {
        engine.suspendOutput()
    }
    override fun setNodeBypass(id: Int, bypass: Boolean) = engine.setNodeBypass(id, bypass)
    override fun trySeek(frame: Long) = engine.seek(frame)
    override fun tryBypass(bypass: Boolean) = engine.setGlobalBypass(bypass)
    override fun seek(frame: Long) {
        engine.seek(frame)
    }
    override fun setParam(id: Int, index: Int, value: Float) = engine.setParam(id, index, value)
    override fun setGlobalBypass(bypass: Boolean) {
        engine.setGlobalBypass(bypass)
    }
    override fun setLoop(start: Long, end: Long) = engine.setLoop(start, end)
    override fun clearLoop() = engine.clearLoop()
    override fun position(): EnginePosition = engine.stats().let { EnginePosition(it.positionFrames, it.finished, it.graphTailFrames) }
    override fun close() = engine.close()
}

/** Fokus audio sistem. */
interface AudioFocusPort {
    /** `false` bila ditolak, misalnya saat sedang menelepon. */
    fun request(): Boolean
    fun abandon()
}

/** Fokus hilang (sementara maupun tetap, termasuk permintaan mengecilkan suara) menghentikan pemutaran. */
class SystemAudioFocus(context: Context, onLost: () -> Unit) : AudioFocusPort {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { change -> if (change < 0) onLost() }
        .build()

    override fun request(): Boolean = manager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    override fun abandon() {
        manager.abandonAudioFocusRequest(focusRequest)
    }
}

/**
 * Memanggil [onNoisy] saat keluaran akan pindah ke speaker (headphone dicabut). Mengembalikan fungsi untuk
 * melepas penerimanya.
 */
fun registerNoisyReceiver(context: Context, onNoisy: () -> Unit): () -> Unit {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onNoisy()
    }
    ContextCompat.registerReceiver(
        context,
        receiver,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    return { context.unregisterReceiver(receiver) }
}
