package id.voca.audio.core.audio

import android.util.Log
import id.voca.audio.R
import id.voca.audio.core.audio.importer.PcmCacheProvider
import id.voca.audio.core.text.UiText
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import id.voca.dsp.WavHeader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

data class CaptureState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val levelNormalized: Float = 0f,
    val audioSourceLabel: String = "",
    val activeFile: File? = null,
    val lastRecordedFile: File? = null,
    val lastRecordedBytes: Long = 0L,
    val errorMessage: UiText? = null,
    /** True bila sampel yang masuk nol selama beberapa detik (mikrofon dibisukan sistem). */
    val micSilenced: Boolean = false,
)

data class CapturedAudioResult(
    val file: File,
    val durationMs: Long,
    val sizeBytes: Long,
    val sampleRateHz: Int,
)

/**
 * Captures 48 kHz mono PCM 16-bit audio via AudioRecord and streams directly to a private WAV file.
 */
class AudioCaptureEngine(
    private val context: Context,
    private val scope: CoroutineScope,
) : CaptureSource {
    private val _state = MutableStateFlow(CaptureState())
    override val state: StateFlow<CaptureState> = _state.asStateFlow()

    private var recordJob: Job? = null
    private val pausedFlag = AtomicBoolean(false)
    private val discardOnStopFlag = AtomicBoolean(false)
    private var lastDurationMs: Long = 0L

    @SuppressLint("MissingPermission")
    override fun startRecording(targetFile: File?, onEnded: () -> Unit) {
        if (_state.value.isRecording) return

        val (audioRecord, sourceLabel) = createAudioRecord() ?: run {
            _state.update { it.copy(errorMessage = UiText.of(R.string.recording_init_failed)) }
            return
        }

        val resolvedFile = targetFile?.also { it.parentFile?.mkdirs() } ?: run {
            val recordingsDir = File(context.filesDir, "recordings").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            File(recordingsDir, "rec_${timestamp}_raw.wav")
        }

        pausedFlag.set(false)
        discardOnStopFlag.set(false)
        lastDurationMs = 0L

        _state.update {
            it.copy(
                isRecording = true,
                isPaused = false,
                elapsedMs = 0L,
                levelNormalized = 0f,
                audioSourceLabel = sourceLabel,
                activeFile = resolvedFile,
                lastRecordedFile = null,
                lastRecordedBytes = 0L,
                errorMessage = null,
                micSilenced = false,
            )
        }

        recordJob = scope.launch(Dispatchers.IO) {
            var dataBytesWritten = 0L
            val minBufBytes = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
            val buffer = ShortArray(minBufBytes / 2)
            val byteBuffer = ByteArray(buffer.size * 2)
            val silenceDetector = SilenceDetector(SAMPLE_RATE)

            try {
                BufferedOutputStream(FileOutputStream(resolvedFile)).use { out ->
                    WavHeader.writePlaceholder(out, sampleRate = SAMPLE_RATE, channels = 1)
                    audioRecord.startRecording()

                    while (isActive && _state.value.isRecording) {
                        val readSamples = audioRecord.read(buffer, 0, buffer.size)
                        if (readSamples > 0) {
                            if (pausedFlag.get()) {
                                if (_state.value.levelNormalized != 0f) {
                                    _state.update { it.copy(levelNormalized = 0f) }
                                }
                                continue
                            }

                            var sumSq = 0.0
                            var byteIdx = 0
                            for (i in 0 until readSamples) {
                                val s = buffer[i].toInt()
                                byteBuffer[byteIdx++] = (s and 0xFF).toByte()
                                byteBuffer[byteIdx++] = ((s ushr 8) and 0xFF).toByte()
                                val norm = s / 32768.0
                                sumSq += norm * norm
                            }
                            out.write(byteBuffer, 0, readSamples * 2)
                            dataBytesWritten += readSamples * 2L

                            val silenced = silenceDetector.feed(buffer, readSamples)

                            val rms = sqrt(sumSq / readSamples).coerceAtLeast(1e-6)
                            val db = 20.0 * log10(rms)
                            val meter = ((db + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
                            val elapsedMs = ((dataBytesWritten / 2L) * 1_000L) / SAMPLE_RATE

                            _state.update {
                                it.copy(
                                    elapsedMs = elapsedMs,
                                    levelNormalized = meter,
                                    micSilenced = silenced,
                                )
                            }
                            if (recordingLimitReached(dataBytesWritten)) {
                                _state.update { it.copy(errorMessage = UiText.of(R.string.recording_limit_reached)) }
                                break
                            }
                        } else if (readSamples < 0) {
                            throw IllegalStateException("AudioRecord.read error code: $readSamples")
                        }
                    }
                    out.flush()
                }
            } catch (t: Throwable) {
                Log.e("VocaRecorder", "Recording failed", t)
                _state.update { it.copy(errorMessage = UiText.of(R.string.recording_failed)) }
            } finally {
                runCatching {
                    if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        audioRecord.stop()
                    }
                }
                audioRecord.release()

                val shouldDiscard = discardOnStopFlag.getAndSet(false)
                pausedFlag.set(false)

                if (!shouldDiscard && dataBytesWritten > 0L) {
                    WavHeader.patchSizes(resolvedFile, dataBytesWritten)
                    val durationMs = ((dataBytesWritten / 2L) * 1_000L) / SAMPLE_RATE
                    lastDurationMs = durationMs
                    _state.update {
                        it.copy(
                            isRecording = false,
                            isPaused = false,
                            elapsedMs = durationMs,
                            levelNormalized = 0f,
                            micSilenced = false,
                            activeFile = null,
                            lastRecordedFile = resolvedFile,
                            lastRecordedBytes = resolvedFile.length(),
                        )
                    }
                } else {
                    resolvedFile.delete()
                    lastDurationMs = 0L
                    _state.update {
                        it.copy(
                            isRecording = false,
                            isPaused = false,
                            elapsedMs = 0L,
                            levelNormalized = 0f,
                            micSilenced = false,
                            activeFile = null,
                            lastRecordedFile = null,
                            lastRecordedBytes = 0L,
                        )
                    }
                }
                onEnded()
            }
        }
    }

    override fun pauseRecording() {
        if (!_state.value.isRecording || pausedFlag.get()) return
        pausedFlag.set(true)
        _state.update { it.copy(isPaused = true, levelNormalized = 0f) }
    }

    override fun resumeRecording() {
        if (!_state.value.isRecording || !pausedFlag.get()) return
        pausedFlag.set(false)
        _state.update { it.copy(isPaused = false) }
    }

    suspend fun stopRecording(): File? = stopRecordingWithResult()?.file

    override suspend fun stopRecordingWithResult(): CapturedAudioResult? {
        if (_state.value.isRecording) {
            _state.update { it.copy(isRecording = false, isPaused = false) }
            withContext(Dispatchers.IO) {
                recordJob?.join()
            }
            recordJob = null
        }
        val file = _state.value.lastRecordedFile ?: return null
        return CapturedAudioResult(
            file = file,
            durationMs = lastDurationMs,
            sizeBytes = _state.value.lastRecordedBytes,
            sampleRateHz = SAMPLE_RATE,
        )
    }

    override suspend fun cancelAndDelete() {
        val activeTarget = _state.value.activeFile
        if (_state.value.isRecording) {
            discardOnStopFlag.set(true)
            _state.update { it.copy(isRecording = false, isPaused = false) }
            withContext(Dispatchers.IO) {
                recordJob?.join()
            }
            recordJob = null
        }
        activeTarget?.delete()
    }

    /**
     * Captures a short 48 kHz mono buffer in memory (without creating a WAV file)
     * for optional 1-2 second room noise floor calibration.
     */
    @SuppressLint("MissingPermission")
    suspend fun captureRoomSample(durationMs: Long = 2000L): FloatArray = withContext(Dispatchers.IO) {
        require(!_state.value.isRecording) { "Hentikan rekaman sebelum mengukur noise ruangan." }
        val (audioRecord, _) = createAudioRecord()
            ?: error("Gagal inisialisasi AudioRecord untuk kalibrasi ruangan.")

        val warmupSamples = (SAMPLE_RATE * 300) / 1000
        val targetSamples = ((SAMPLE_RATE * durationMs) / 1000L).toInt().coerceAtLeast(SAMPLE_RATE / 2)
        val out = FloatArray(targetSamples)
        val chunk = ShortArray(2048)
        var discarded = 0
        var filled = 0

        try {
            audioRecord.startRecording()
            while (isActive && discarded < warmupSamples) {
                val toDiscard = minOf(chunk.size, warmupSamples - discarded)
                val read = audioRecord.read(chunk, 0, toDiscard)
                if (read > 0) {
                    discarded += read
                } else if (read < 0) {
                    throw IllegalStateException("AudioRecord.read error code: $read")
                }
            }
            while (isActive && filled < targetSamples) {
                val toRead = minOf(chunk.size, targetSamples - filled)
                val read = audioRecord.read(chunk, 0, toRead)
                if (read > 0) {
                    for (i in 0 until read) {
                        out[filled++] = chunk[i] / 32768.0f
                    }
                } else if (read < 0) {
                    throw IllegalStateException("AudioRecord.read error code: $read")
                }
            }
        } finally {
            runCatching {
                if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop()
                }
            }
            audioRecord.release()
        }

        if (filled == targetSamples) out else out.copyOf(filled)
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): Pair<AudioRecord, String>? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val supportsUnprocessed =
            audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

        val candidates = buildList {
            if (supportsUnprocessed) {
                add(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED (48 kHz)")
            }
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION (48 kHz)")
            add(MediaRecorder.AudioSource.MIC to "MIC (48 kHz)")
        }

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) return null
        val bufferSize = (minBuffer * 4).coerceAtLeast(SAMPLE_RATE / 5 * 2)

        for ((source, label) in candidates) {
            val recorder = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize,
                )
            }.getOrNull()

            if (recorder != null && recorder.state == AudioRecord.STATE_INITIALIZED) {
                return recorder to label
            }
            recorder?.release()
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 48_000

        /** Sedikit di bawah batas audio yang masih bisa dibuka, supaya hasil rekaman tidak pernah melewatinya. */
        private const val MAX_RECORDING_BYTES = (PcmCacheProvider.MAX_DURATION_MS / 1_000 - 1) * SAMPLE_RATE * 2

        internal fun recordingLimitReached(dataBytesWritten: Long): Boolean = dataBytesWritten >= MAX_RECORDING_BYTES
    }
}
