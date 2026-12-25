package id.voca.audio.core.audio.model

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import android.content.Context
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.data.local.DownloadedModelDao
import id.voca.audio.core.data.local.DownloadedModelEntity
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ManagedModelState(
    val spec: AiModelSpec,
    val status: ModelDownloadStatus,
    val downloadProgress: Float?,
    val actualSizeBytes: Long,
    val lastError: ModelDownloadError?,
)

/** Keadaan koneksi saat akan mengunduh model. */
enum class NetworkState { OFFLINE, METERED, UNMETERED }

/**
 * Mengelola pengunduhan on-demand, pembatalan, verifikasi SHA-256, sinkronisasi disk, dan penghapusan
 * 5 model AI Denoiser di filesDir/models/ agar APK utama tetap ramping.
 */
class AiModelManager(
    private val context: Context,
    private val modelDao: DownloadedModelDao,
    private val audioFileManager: AudioFileManager,
    private val deviceCapabilityChecker: DeviceCapabilityChecker,
    private val scope: CoroutineScope,
) {
    private val activeProgress = MutableStateFlow<Map<DenoiserModel, Float>>(emptyMap())
    private val activeJobs = ConcurrentHashMap<DenoiserModel, Job>()

    fun observeModels(): Flow<List<ManagedModelState>> =
        combine(modelDao.observeAll(), activeProgress) { dbRows, progressMap ->
            val rowById = dbRows.associateBy { it.modelId }
            AiModelCatalog.specs.map { spec ->
                val row = rowById[spec.model.name]
                val progress = progressMap[spec.model]
                val status = when {
                    progress != null -> ModelDownloadStatus.DOWNLOADING
                    row != null -> runCatching { ModelDownloadStatus.valueOf(row.status) }
                        .getOrDefault(ModelDownloadStatus.NOT_DOWNLOADED)
                    else -> ModelDownloadStatus.NOT_DOWNLOADED
                }
                ManagedModelState(
                    spec = spec,
                    status = status,
                    downloadProgress = progress,
                    actualSizeBytes = row?.actualSizeBytes ?: 0L,
                    lastError = ModelDownloadError.decode(row?.lastError),
                )
            }
        }

    fun readDeviceSpec(): DeviceSpec = deviceCapabilityChecker.readDeviceSpec(context)

    /**
     * Keadaan jaringan sebelum mengunduh: [NetworkState.OFFLINE] bila tidak ada koneksi internet,
     * [NetworkState.METERED] bila berbayar (mis. data seluler) atau status tidak bisa dibaca, selain itu
     * [NetworkState.UNMETERED]. Dipakai untuk pesan "tidak ada koneksi" dan peringatan ukuran berkas.
     */
    fun networkState(): NetworkState {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkState.METERED
        return runCatching {
            val network = manager.activeNetwork ?: return@runCatching NetworkState.OFFLINE
            val capabilities = manager.getNetworkCapabilities(network) ?: return@runCatching NetworkState.OFFLINE
            when {
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkState.OFFLINE
                manager.isActiveNetworkMetered -> NetworkState.METERED
                else -> NetworkState.UNMETERED
            }
        }.getOrDefault(NetworkState.METERED)
    }

    fun evaluateWarning(model: DenoiserModel): ModelDeviceWarning? =
        deviceCapabilityChecker.evaluateWarning(
            spec = AiModelCatalog.specFor(model),
            device = readDeviceSpec(),
        )

    fun startDownload(model: DenoiserModel) {
        if (activeJobs[model]?.isActive == true) return
        val job = scope.launch(Dispatchers.IO) {
            downloadModel(model)
        }
        activeJobs[model] = job
        job.invokeOnCompletion {
            activeJobs.remove(model, job)
        }
    }

    fun cancelDownload(model: DenoiserModel) {
        activeJobs.remove(model)?.cancel()
        scope.launch(Dispatchers.IO) {
            val spec = AiModelCatalog.specFor(model)
            val file = audioFileManager.resolveModelFile(spec.model.fileName)
            File(file.parentFile, "${spec.model.fileName}.tmp").delete()
            activeProgress.update { it - model }
            markNotDownloaded(spec)
        }
    }

    suspend fun syncWithDisk() = withContext(Dispatchers.IO) {
        val currentProgress = activeProgress.value
        for (spec in AiModelCatalog.specs) {
            if (spec.model in currentProgress) continue
            val existing = modelDao.getById(spec.model.name)
            val file = audioFileManager.resolveModelFile(spec.model.fileName)
            val isPresent = file.exists() && file.length() > 0L

            if (isPresent && !verifySha256(file, spec.sha256)) {
                markFailed(spec, ModelDownloadError.ChecksumMismatch)
            } else if (isPresent) {
                modelDao.upsert(
                    DownloadedModelEntity(
                        modelId = spec.model.name,
                        fileName = spec.model.fileName,
                        expectedSizeBytes = spec.expectedSizeBytes,
                        actualSizeBytes = file.length(),
                        sha256 = spec.sha256,
                        status = ModelDownloadStatus.READY.name,
                        downloadedAt = existing?.downloadedAt ?: file.lastModified(),
                        lastError = null,
                    ),
                )
            } else {
                val preservedStatus = if (existing?.status == ModelDownloadStatus.FAILED.name) {
                    ModelDownloadStatus.FAILED.name
                } else {
                    ModelDownloadStatus.NOT_DOWNLOADED.name
                }
                modelDao.upsert(
                    DownloadedModelEntity(
                        modelId = spec.model.name,
                        fileName = spec.model.fileName,
                        expectedSizeBytes = spec.expectedSizeBytes,
                        actualSizeBytes = 0L,
                        sha256 = spec.sha256,
                        status = preservedStatus,
                        downloadedAt = null,
                        lastError = existing?.lastError,
                    ),
                )
            }
        }
    }

    suspend fun downloadModel(model: DenoiserModel): Result<File> = withContext(Dispatchers.IO) {
        val spec = AiModelCatalog.specFor(model)
        val targetFile = audioFileManager.resolveModelFile(spec.model.fileName)
        val tmpFile = File(targetFile.parentFile, "${spec.model.fileName}.tmp")

        if (targetFile.exists() && targetFile.length() > 0L && verifySha256(targetFile, spec.sha256)) {
            val now = System.currentTimeMillis()
            modelDao.upsert(
                DownloadedModelEntity(
                    modelId = spec.model.name,
                    fileName = spec.model.fileName,
                    expectedSizeBytes = spec.expectedSizeBytes,
                    actualSizeBytes = targetFile.length(),
                    sha256 = spec.sha256,
                    status = ModelDownloadStatus.READY.name,
                    downloadedAt = now,
                    lastError = null,
                ),
            )
            return@withContext Result.success(targetFile)
        }

        activeProgress.update { it + (model to 0f) }
        modelDao.upsert(
            DownloadedModelEntity(
                modelId = spec.model.name,
                fileName = spec.model.fileName,
                expectedSizeBytes = spec.expectedSizeBytes,
                actualSizeBytes = 0L,
                sha256 = spec.sha256,
                status = ModelDownloadStatus.DOWNLOADING.name,
                downloadedAt = null,
                lastError = null,
            ),
        )

        var connection: HttpURLConnection? = null
        try {
            tmpFile.delete()
            connection = openConnectionFollowingRedirects(spec.downloadUrl)
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: spec.expectedSizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var downloadedBytes = 0L
            var lastReportedPct = -1

            connection.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloadedBytes += read

                        val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        val pct = (progress * 100f).toInt()
                        if (pct != lastReportedPct) {
                            lastReportedPct = pct
                            activeProgress.update { it + (model to progress) }
                        }
                    }
                    output.flush()
                }
            }

            val actualSha = digest.digest().joinToString(separator = "") { "%02x".format(Locale.US, it) }
            if (!actualSha.equals(spec.sha256, ignoreCase = true)) {
                tmpFile.delete()
                markFailed(spec, ModelDownloadError.ChecksumMismatch)
                return@withContext Result.failure(IllegalStateException("SHA-256 mismatch for ${spec.model.fileName}"))
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tmpFile.renameTo(targetFile)) {
                markFailed(spec, ModelDownloadError.SaveFailed)
                return@withContext Result.failure(IllegalStateException("Failed to save model file ${targetFile.name}"))
            }

            modelDao.upsert(
                DownloadedModelEntity(
                    modelId = spec.model.name,
                    fileName = spec.model.fileName,
                    expectedSizeBytes = spec.expectedSizeBytes,
                    actualSizeBytes = targetFile.length(),
                    sha256 = spec.sha256,
                    status = ModelDownloadStatus.READY.name,
                    downloadedAt = System.currentTimeMillis(),
                    lastError = null,
                ),
            )
            Result.success(targetFile)
        } catch (ce: CancellationException) {
            tmpFile.delete()
            markNotDownloaded(spec)
            throw ce
        } catch (t: Throwable) {
            tmpFile.delete()
            markFailed(spec, ModelDownloadError.Technical(t.message ?: t.javaClass.simpleName))
            Result.failure(t)
        } finally {
            connection?.disconnect()
            activeProgress.update { it - model }
        }
    }

    suspend fun deleteModel(model: DenoiserModel): Boolean = withContext(Dispatchers.IO) {
        activeJobs.remove(model)?.cancel()
        val spec = AiModelCatalog.specFor(model)
        val file = audioFileManager.resolveModelFile(spec.model.fileName)
        File(file.parentFile, "${spec.model.fileName}.tmp").delete()
        val deleted = !file.exists() || file.delete()
        activeProgress.update { it - model }
        markNotDownloaded(spec)
        deleted
    }

    private suspend fun markNotDownloaded(spec: AiModelSpec) {
        modelDao.upsert(
            DownloadedModelEntity(
                modelId = spec.model.name,
                fileName = spec.model.fileName,
                expectedSizeBytes = spec.expectedSizeBytes,
                actualSizeBytes = 0L,
                sha256 = spec.sha256,
                status = ModelDownloadStatus.NOT_DOWNLOADED.name,
                downloadedAt = null,
                lastError = null,
            ),
        )
    }

    private suspend fun markFailed(spec: AiModelSpec, error: ModelDownloadError) {
        modelDao.upsert(
            DownloadedModelEntity(
                modelId = spec.model.name,
                fileName = spec.model.fileName,
                expectedSizeBytes = spec.expectedSizeBytes,
                actualSizeBytes = 0L,
                sha256 = spec.sha256,
                status = ModelDownloadStatus.FAILED.name,
                downloadedAt = null,
                lastError = error.encode(),
            ),
        )
    }

    private fun openConnectionFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "VOCA-Android/1.0")
            }
            val code = conn.responseCode
            if (code in setOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    HTTP_TEMPORARY_REDIRECT,
                    HTTP_PERMANENT_REDIRECT,
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                require(!location.isNullOrBlank()) { "Redirect tanpa header Location dari $currentUrl" }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                if (code !in 200..299) {
                    conn.disconnect()
                    error("HTTP $code saat mengunduh model")
                }
                return conn
            }
        }
        error("Terlalu banyak redirect saat mengunduh model")
    }

    companion object {
        private const val MAX_REDIRECTS = 5
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val HTTP_TEMPORARY_REDIRECT = 307
        private const val HTTP_PERMANENT_REDIRECT = 308
    }
}

/**
 * Penyebab unduhan model gagal. Di database disimpan sebagai kode (bukan kalimat) supaya bahasanya
 * mengikuti bahasa sistem saat ditampilkan.
 */
sealed interface ModelDownloadError {
    data object ChecksumMismatch : ModelDownloadError

    data object SaveFailed : ModelDownloadError

    /** Pesan teknis dari sistem atau jaringan; ditampilkan apa adanya setelah label. */
    data class Technical(val detail: String) : ModelDownloadError

    fun encode(): String = when (this) {
        ChecksumMismatch -> CODE_CHECKSUM
        SaveFailed -> CODE_SAVE
        is Technical -> TECH_PREFIX + detail
    }

    fun toUiText(): UiText = when (this) {
        ChecksumMismatch -> UiText.of(R.string.models_error_checksum)
        SaveFailed -> UiText.of(R.string.models_error_save)
        is Technical -> UiText.of(R.string.models_error_download)
    }

    companion object {
        private const val CODE_CHECKSUM = "checksum"
        private const val CODE_SAVE = "save"
        private const val TECH_PREFIX = "tech:"

        /** Nilai lama yang berupa kalimat dibaca sebagai pesan teknis. */
        fun decode(raw: String?): ModelDownloadError? = when {
            raw.isNullOrBlank() -> null
            raw == CODE_CHECKSUM -> ChecksumMismatch
            raw == CODE_SAVE -> SaveFailed
            raw.startsWith(TECH_PREFIX) -> Technical(raw.removePrefix(TECH_PREFIX))
            else -> Technical(raw)
        }
    }
}

internal fun computeSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString(separator = "") { "%02x".format(Locale.US, it) }
}

internal fun verifySha256(file: File, expectedSha256: String): Boolean =
    try {
        file.isFile && file.length() > 0L && computeSha256(file).equals(expectedSha256, ignoreCase = true)
    } catch (_: java.io.IOException) {
        false
    }
