package id.voca.audio.core.audio

import android.util.Log
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.dsp.StudioPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Satu permintaan pemrosesan Studio untuk satu rekaman mentah. */
data class StudioProcessingRequest(
    /** Id sesi di database, atau 0 bila rekaman belum tersimpan sebagai sesi. */
    val sessionId: Long,
    val rawFile: File,
    val preset: StudioPreset,
    val denoise: DenoiseOptions?,
    val autoPostAiExpander: Boolean,
    /** False = mode "Noise Reduction saja" (butuh [denoise]). */
    val applyDsp: Boolean = true,
)

sealed interface StudioProcessingState {
    data object Idle : StudioProcessingState

    data class Running(
        val request: StudioProcessingRequest,
        val progress: ProcessingProgress,
        val startedAtMs: Long,
    ) : StudioProcessingState

    data class Done(val request: StudioProcessingRequest, val report: ProcessingReport) : StudioProcessingState

    data class Failed(val request: StudioProcessingRequest, val error: Throwable) : StudioProcessingState

    data class Cancelled(val request: StudioProcessingRequest, val byTimeout: Boolean) : StudioProcessingState
}

/**
 * Menjalankan pemrosesan Studio di scope aplikasi (bukan di ViewModel) supaya tetap jalan saat layar
 * ditinggalkan atau Activity dibuat ulang. [StudioProcessingService] menjaganya tetap hidup di latar
 * belakang dan menampilkan notifikasi progres. Hasil langsung disimpan ke sesi di database, jadi
 * pekerjaan tidak hilang walau pengguna tidak sempat kembali ke layar Studio.
 */
class StudioProcessingCoordinator(
    private val scope: CoroutineScope,
    /** Menjalankan pemrosesan dan melaporkan kemajuan lewat callback kedua. */
    private val process: suspend (StudioProcessingRequest, (ProcessingProgress) -> Unit) -> ProcessingReport,
    /** Menyimpan hasil ke sesi di database. Dipanggil sebelum state menjadi [StudioProcessingState.Done]. */
    private val persist: suspend (StudioProcessingRequest, ProcessingReport) -> Unit,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val logError: (String, Throwable) -> Unit = { message, error -> Log.e(TAG, message, error) },
) {
    private val _state = MutableStateFlow<StudioProcessingState>(StudioProcessingState.Idle)
    val state: StateFlow<StudioProcessingState> = _state.asStateFlow()

    private var job: Job? = null

    @Volatile
    private var cancelledByTimeout = false

    /** Mengembalikan false bila masih ada pemrosesan yang berjalan. */
    fun start(request: StudioProcessingRequest): Boolean {
        synchronized(this) {
            if (_state.value is StudioProcessingState.Running) return false
            cancelledByTimeout = false
            _state.value = StudioProcessingState.Running(
                request = request,
                progress = ProcessingProgress(ProcessingStage.ANALYZING, 0f),
                startedAtMs = clockMs(),
            )
            job = scope.launch(Dispatchers.Default) { run(request) }.also { launched ->
                // Jaring pengaman: dibatalkan sebelum sempat berjalan, jadi blok catch di run() tidak tercapai.
                launched.invokeOnCompletion { cause ->
                    if (cause != null) {
                        _state.update { current ->
                            if (current is StudioProcessingState.Running && current.request == request) {
                                StudioProcessingState.Cancelled(request, byTimeout = cancelledByTimeout)
                            } else {
                                current
                            }
                        }
                    }
                }
            }
            return true
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Dipanggil sistem saat batas waktu foreground service tercapai. */
    fun cancelByTimeout() {
        cancelledByTimeout = true
        job?.cancel()
    }

    /** Mengembalikan state ke [StudioProcessingState.Idle] setelah hasil akhir ditampilkan. */
    fun acknowledge(request: StudioProcessingRequest) {
        _state.update { current ->
            val terminalFor = when (current) {
                is StudioProcessingState.Done -> current.request
                is StudioProcessingState.Failed -> current.request
                is StudioProcessingState.Cancelled -> current.request
                else -> null
            }
            if (terminalFor == request) StudioProcessingState.Idle else current
        }
    }

    private suspend fun run(request: StudioProcessingRequest) {
        try {
            val report = process(request) { progress ->
                _state.update { current ->
                    if (current is StudioProcessingState.Running && current.request == request) {
                        current.copy(progress = progress)
                    } else {
                        current
                    }
                }
            }
            persist(request, report)
            _state.value = StudioProcessingState.Done(request, report)
        } catch (e: CancellationException) {
            _state.value = StudioProcessingState.Cancelled(request, byTimeout = cancelledByTimeout)
            throw e
        } catch (e: Throwable) {
            logError("Pemrosesan Studio gagal", e)
            _state.value = StudioProcessingState.Failed(request, e)
        }
    }

    companion object {
        private const val TAG = "VocaStudio"

        /** Nilai `appliedDspPreset` untuk sesi yang diproses tanpa DSP. */
        const val DSP_NONE = "NONE"

        /** Mengganti info Studio pada sesi (berkas hasil, model, preset, loudness) setelah pemrosesan selesai. */
        fun sessionPersister(
            sessionRepository: RecordingSessionRepository,
        ): suspend (StudioProcessingRequest, ProcessingReport) -> Unit = { request, report ->
            if (request.sessionId > 0L) {
                withContext(Dispatchers.IO) {
                    val current = sessionRepository.getById(request.sessionId)
                    if (current != null) {
                        sessionRepository.updateSession(
                            current.copy(
                                studioAudioFileName = report.studioFile.name,
                                appliedDenoiserModelId =
                                    if (report.aiDenoiserUsed) request.denoise?.model?.name else null,
                                appliedDspPreset = if (request.applyDsp) request.preset.name else DSP_NONE,
                                outputLufs = report.outputLufs,
                                peakAfterLimitDb = report.peakAfterLimitDb,
                            ),
                        )
                    }
                }
            }
        }
    }
}
