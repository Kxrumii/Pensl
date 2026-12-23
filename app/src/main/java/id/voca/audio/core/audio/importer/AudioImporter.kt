package id.voca.audio.core.audio.importer

import android.net.Uri
import id.voca.audio.R
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** Berkas yang akan diimpor. [sizeBytes] `null` bila penyedianya tidak memberi tahu. */
class ImportSource(val displayName: String?, val sizeBytes: Long?, val open: () -> InputStream)

sealed interface ImportResult {
    data class Success(val projectId: Long) : ImportResult
    data class Failure(val reason: UiText) : ImportResult
}

/**
 * Menyalin audio atau video dari luar ke folder rekaman, membuat cache PCM-nya, lalu mencatatnya sebagai
 * project. Kegagalan dan pembatalan tidak meninggalkan berkas maupun baris database.
 *
 * Berkas asli disimpan sebagai `import_<id>.media`: pemulihan rekaman hanya melihat `.wav`, jadi tidak pernah
 * menyentuhnya. Salinannya dibuat di [tempDir] dan baru dipindah sesudah terbukti bisa dibaca.
 */
class AudioImporter(
    private val files: AudioFileManager,
    private val cache: PcmCacheProvider,
    private val repository: ProjectRepository,
    private val tempDir: File,
    private val freeBytes: () -> Long,
    private val resolve: (Uri) -> ImportSource = { throw FileNotFoundException(it.toString()) },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun import(uri: Uri, onProgress: (Float) -> Unit): ImportResult {
        val source = try {
            withContext(dispatcher) { resolve(uri) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return failure(R.string.import_unreadable)
        }
        return import(source, onProgress)
    }

    suspend fun import(source: ImportSource, onProgress: (Float) -> Unit): ImportResult = withContext(dispatcher) {
        if (source.sizeBytes != null && freeBytes() < source.sizeBytes + SPARE_BYTES) {
            return@withContext failure(R.string.import_no_space)
        }
        val id = UUID.randomUUID().toString()
        val temp = File(tempDir, "import-$id.part")
        val fileName = "import_$id.media"
        val original = files.resolveRecordingFile(fileName)
        val pcm = cache.cacheFileFor(fileName)
        var saved = false
        try {
            copy(source, temp) { onProgress(it * COPY_SHARE) }
            cache.open(temp).use { stream ->
                if (stream.durationMs > PcmCacheProvider.MAX_DURATION_MS) return@withContext failure(R.string.import_too_long)
                val pcmBytes = stream.durationMs * PcmCacheProvider.SAMPLE_RATE / 1_000L * minOf(stream.channels, 2) * 4L
                if (freeBytes() < pcmBytes + SPARE_BYTES) return@withContext failure(R.string.import_no_space)

                val frames = cache.write(stream, pcm) { onProgress(COPY_SHARE + it * (1f - COPY_SHARE)) }
                if (frames == 0L) return@withContext failure(R.string.import_empty)

                if (!temp.renameTo(original)) temp.copyTo(original)
                val projectId = repository.create(
                    origin = AssetOrigin.IMPORT,
                    fileName = fileName,
                    sampleRateHz = stream.sampleRate,
                    channelCount = stream.channels,
                    durationMs = frames * 1_000L / PcmCacheProvider.SAMPLE_RATE,
                    title = source.displayName?.substringBeforeLast('.').orEmpty(),
                )
                saved = true
                onProgress(1f)
                ImportResult.Success(projectId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: DecodeException) {
            failure(if (e.reason == DecodeException.Reason.NO_AUDIO) R.string.import_no_audio else R.string.import_unreadable)
        } catch (_: SourceTooLongException) {
            failure(R.string.import_too_long)
        } catch (_: Exception) {
            failure(if (freeBytes() < SPARE_BYTES) R.string.import_no_space else R.string.import_failed)
        } finally {
            temp.delete()
            if (!saved) {
                original.delete()
                pcm.delete()
            }
        }
    }

    private suspend fun copy(source: ImportSource, target: File, onProgress: (Float) -> Unit) {
        source.open().use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    copied += n
                    val total = source.sizeBytes ?: 0L
                    if (total > 0) onProgress(minOf(1f, copied.toFloat() / total))
                }
                if (copied == 0L) throw IOException("berkas kosong")
            }
        }
    }

    private fun failure(message: Int) = ImportResult.Failure(UiText.of(message))

    private companion object {
        /** Ruang yang disisakan sesudah impor. */
        const val SPARE_BYTES = 100L shl 20
        const val COPY_SHARE = 0.2f
    }
}
