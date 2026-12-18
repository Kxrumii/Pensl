package id.voca.audio.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min
import kotlin.math.roundToInt

enum class AbSource {
    ORIGINAL,
    STUDIO,
}

data class AbPlaybackState(
    val isLoaded: Boolean = false,
    val isPlaying: Boolean = false,
    val activeSource: AbSource = AbSource.STUDIO,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/**
 * Sample-accurate synchronized A/B player driving a single 48 kHz AudioTrack from two WAV files
 * at an identical sample cursor, with a 5 ms linear crossfade when toggling Original <-> Studio.
 */
class SyncedAbAudioPlayer(
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(AbPlaybackState())
    val state: StateFlow<AbPlaybackState> = _state.asStateFlow()

    private var rawLocation: WavDataChunk? = null
    private var studioLocation: WavDataChunk? = null
    private var totalSamples: Long = 0L
    private var sampleRate: Int = 48_000

    private val cursorSample = AtomicLong(0L)
    private val requestedSource = AtomicReference(AbSource.STUDIO)
    private val playingFlag = AtomicBoolean(false)
    private var lastRenderedSource = AbSource.STUDIO
    private var crossfadeRemaining = 0

    private var playbackJob: Job? = null

    @Synchronized
    fun load(rawFile: File, studioFile: File) {
        stop()
        val rawInfo = inspectWavDataChunk(rawFile)
        val studioInfo = inspectWavDataChunk(studioFile)
        require(rawInfo.sampleRate == studioInfo.sampleRate) {
            "Sample rate mismatch: ${rawInfo.sampleRate} vs ${studioInfo.sampleRate}"
        }

        rawLocation = rawInfo
        studioLocation = studioInfo
        sampleRate = rawInfo.sampleRate
        totalSamples = min(rawInfo.sampleCount, studioInfo.sampleCount)
        cursorSample.set(0L)
        lastRenderedSource = requestedSource.get()
        crossfadeRemaining = 0

        val durationMs = (totalSamples * 1000L) / sampleRate
        _state.update {
            it.copy(
                isLoaded = totalSamples > 0L,
                isPlaying = false,
                positionMs = 0L,
                durationMs = durationMs,
            )
        }
    }

    fun selectSource(source: AbSource) {
        requestedSource.set(source)
        _state.update { it.copy(activeSource = source) }
    }

    fun play() {
        if (!_state.value.isLoaded || playingFlag.get()) return
        if (cursorSample.get() >= totalSamples) {
            cursorSample.set(0L)
        }
        playingFlag.set(true)
        _state.update { it.copy(isPlaying = true) }
        startPlaybackLoop()
    }

    fun pause() {
        if (!playingFlag.getAndSet(false)) return
        playbackJob?.cancel()
        playbackJob = null
        _state.update { it.copy(isPlaying = false) }
    }

    fun stop() {
        playingFlag.set(false)
        playbackJob?.cancel()
        playbackJob = null
        cursorSample.set(0L)
        _state.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    fun seekToMs(positionMs: Long) {
        if (!_state.value.isLoaded) return
        val clampedMs = positionMs.coerceIn(0L, _state.value.durationMs)
        val targetSample = ((clampedMs * sampleRate) / 1000L).coerceIn(0L, totalSamples)
        cursorSample.set(targetSample)
        _state.update { it.copy(positionMs = clampedMs) }
    }

    fun release() {
        stop()
        rawLocation = null
        studioLocation = null
        _state.value = AbPlaybackState()
    }

    private fun startPlaybackLoop() {
        val rawInfo = rawLocation ?: return
        val studioInfo = studioLocation ?: return

        playbackJob?.cancel()
        playbackJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuf * 2)
                .build()

            val chunkSamples = 1024
            val rawBytes = ByteArray(chunkSamples * 2)
            val studioBytes = ByteArray(chunkSamples * 2)
            val outBytes = ByteArray(chunkSamples * 2)
            val crossfadeTotalSamples = (sampleRate * 5) / 1000 // 5 ms crossfade

            try {
                RandomAccessFile(rawInfo.file, "r").use { rawRaf ->
                    RandomAccessFile(studioInfo.file, "r").use { studioRaf ->
                        track.play()

                        while (isActive && playingFlag.get()) {
                            val currentSample = cursorSample.get()
                            if (currentSample >= totalSamples) {
                                playingFlag.set(false)
                                cursorSample.set(0L)
                                _state.update { it.copy(isPlaying = false, positionMs = 0L) }
                                break
                            }

                            val toRead = min(chunkSamples.toLong(), totalSamples - currentSample).toInt()
                            val byteOffset = currentSample * 2L
                            val bytesToRead = toRead * 2

                            rawRaf.seek(rawInfo.dataOffsetBytes + byteOffset)
                            rawRaf.readFully(rawBytes, 0, bytesToRead)

                            studioRaf.seek(studioInfo.dataOffsetBytes + byteOffset)
                            studioRaf.readFully(studioBytes, 0, bytesToRead)

                            val desired = requestedSource.get()
                            if (desired != lastRenderedSource) {
                                crossfadeRemaining = crossfadeTotalSamples
                                lastRenderedSource = desired
                            }

                            mixAndWriteBuffer(
                                rawBytes = rawBytes,
                                studioBytes = studioBytes,
                                outBytes = outBytes,
                                sampleCount = toRead,
                                targetSource = desired,
                                crossfadeTotal = crossfadeTotalSamples,
                            )

                            val written = track.write(outBytes, 0, bytesToRead, AudioTrack.WRITE_BLOCKING)
                            if (written > 0) {
                                val nextSample = currentSample + (written / 2)
                                cursorSample.compareAndSet(currentSample, nextSample)
                                val posMs = (nextSample * 1000L) / sampleRate
                                _state.update { it.copy(positionMs = posMs) }
                            }
                        }
                    }
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                }
                track.release()
            }
        }
    }

    private fun mixAndWriteBuffer(
        rawBytes: ByteArray,
        studioBytes: ByteArray,
        outBytes: ByteArray,
        sampleCount: Int,
        targetSource: AbSource,
        crossfadeTotal: Int,
    ) {
        if (crossfadeRemaining <= 0) {
            val chosen = if (targetSource == AbSource.ORIGINAL) rawBytes else studioBytes
            System.arraycopy(chosen, 0, outBytes, 0, sampleCount * 2)
            return
        }

        for (i in 0 until sampleCount) {
            val rawS = readLittleEndianShort(rawBytes, i * 2)
            val studioS = readLittleEndianShort(studioBytes, i * 2)

            val outS: Int = if (crossfadeRemaining > 0) {
                val progress = 1.0f - (crossfadeRemaining.toFloat() / crossfadeTotal.toFloat())
                crossfadeRemaining--
                val fromS = if (targetSource == AbSource.STUDIO) rawS else studioS
                val toS = if (targetSource == AbSource.STUDIO) studioS else rawS
                (fromS * (1.0f - progress) + toS * progress).roundToInt().coerceIn(-32768, 32767)
            } else {
                if (targetSource == AbSource.ORIGINAL) rawS else studioS
            }

            outBytes[i * 2] = (outS and 0xFF).toByte()
            outBytes[i * 2 + 1] = ((outS ushr 8) and 0xFF).toByte()
        }
    }

    private fun readLittleEndianShort(buf: ByteArray, offset: Int): Int {
        val lo = buf[offset].toInt() and 0xFF
        val hi = buf[offset + 1].toInt()
        return ((hi shl 8) or lo).toShort().toInt()
    }

    private data class WavDataChunk(
        val file: File,
        val sampleRate: Int,
        val dataOffsetBytes: Long,
        val sampleCount: Long,
    )

    private fun inspectWavDataChunk(file: File): WavDataChunk {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            require(String(header, 0, 4, Charsets.US_ASCII) == "RIFF") { "Invalid RIFF header" }
            require(String(header, 8, 4, Charsets.US_ASCII) == "WAVE") { "Invalid WAVE header" }

            var sampleRate = 48_000
            val chunkHeader = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHeader, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                when (id) {
                    "fmt " -> {
                        val fmt = ByteArray(size.toInt())
                        raf.readFully(fmt)
                        sampleRate = ByteBuffer.wrap(fmt, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    }
                    "data" -> {
                        return WavDataChunk(
                            file = file,
                            sampleRate = sampleRate,
                            dataOffsetBytes = raf.filePointer,
                            sampleCount = size / 2L,
                        )
                    }
                    else -> {
                        raf.seek(raf.filePointer + size)
                    }
                }
                if (size % 2L == 1L && raf.filePointer < raf.length()) {
                    raf.seek(raf.filePointer + 1L)
                }
            }
            error("No data chunk found in ${file.name}")
        }
    }
}
