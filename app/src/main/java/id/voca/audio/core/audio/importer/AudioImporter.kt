package id.voca.audio.core.audio.importer

import android.net.Uri
import id.voca.audio.R
import id.voca.audio.core.audio.AudioLeases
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
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.cancellation.CancellationException

/** Berkas yang akan diimpor. [sizeBytes] `null` bila penyedianya tidak memberi tahu. */
class ImportSource(val displayName: String?, val sizeBytes: Long?, val open: () -> InputStream)

sealed interface ImportResult {
    data class Success(val projectId: Long) : ImportResult
    data class Failure(val reason: UiText) : ImportResult
    data class ConfirmVideo(
        val displayName: String?,
        val sizeBytes: Long,
        val resume: suspend ((Float) -> Unit) -> ImportResult,
    ) : ImportResult
}

/**
 * Menyalin sumber ke folder rekaman, membuat cache PCM, lalu mencatat project.
 * Jurnal menghubungkan salinan privat dengan baris project bila proses mati di antara keduanya.
 */
class AudioImporter(
    private val files: AudioFileManager,
    private val cache: PcmCacheProvider,
    private val repository: ProjectRepository,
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

    suspend fun import(source: ImportSource, onProgress: (Float) -> Unit): ImportResult =
        importChecked(source, approvedVideoSize = null, onProgress)

    private suspend fun importChecked(
        source: ImportSource,
        approvedVideoSize: Long?,
        onProgress: (Float) -> Unit,
    ): ImportResult = withContext(dispatcher) {
        try {
            requireSpace(source.sizeBytes?.coerceAtLeast(0L) ?: 0L)
            files.withImportFiles(repository::hasAsset) importFiles@{ staged, original ->
                copy(source, staged) { onProgress(it * COPY_SHARE) }
                val pcm = cache.cacheFileFor(original.name)
                AudioLeases.acquire(original).use {
                    val audio = cache.open(staged).use { stream ->
                        if (stream.hasVideo && approvedVideoSize != staged.length()) {
                            val size = staged.length()
                            return@importFiles ImportResult.ConfirmVideo(source.displayName, size) { progress ->
                                importChecked(source, approvedVideoSize = size, progress)
                            }
                        }
                        if (stream.durationMs > PcmCacheProvider.MAX_DURATION_MS) throw SourceTooLongException()
                        val pcmBytes = stream.durationMs.coerceAtLeast(0L) * PcmCacheProvider.SAMPLE_RATE / 1_000L *
                            minOf(stream.channels, 2) * 4L
                        requireSpace(pcmBytes)
                        val frames = cache.write(stream, pcm, checkSpace = ::requireSpace) {
                            onProgress(COPY_SHARE + it * (1f - COPY_SHARE))
                        }
                        if (frames == 0L) return@importFiles failure(R.string.import_empty)
                        DecodedAudio(stream.sampleRate, stream.channels, frames)
                    }
                    currentCoroutineContext().ensureActive()
                    if (!staged.renameTo(original)) throw IOException("salinan impor gagal dipindah")
                    val projectId = repository.create(
                        origin = AssetOrigin.IMPORT,
                        fileName = original.name,
                        sampleRateHz = audio.sampleRate,
                        channelCount = audio.channels,
                        durationMs = audio.frames * 1_000L / PcmCacheProvider.SAMPLE_RATE,
                        title = source.displayName?.substringBeforeLast('.').orEmpty(),
                    )
                    onProgress(1f)
                    ImportResult.Success(projectId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: DecodeException) {
            failure(if (e.reason == DecodeException.Reason.NO_AUDIO) R.string.import_no_audio else R.string.import_unreadable)
        } catch (_: SourceTooLongException) {
            failure(R.string.import_too_long)
        } catch (_: ImportStorageFullException) {
            failure(R.string.import_no_space)
        } catch (_: FileNotFoundException) {
            failure(R.string.import_unreadable)
        } catch (_: SecurityException) {
            failure(R.string.import_unreadable)
        } catch (_: Exception) {
            failure(if (freeBytes() < SPARE_BYTES) R.string.import_no_space else R.string.import_failed)
        }
    }

    private suspend fun copy(source: ImportSource, target: File, onProgress: (Float) -> Unit) {
        source.open().use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    requireSpace(n.toLong())
                    output.write(buffer, 0, n)
                    copied += n
                    val total = source.sizeBytes ?: 0L
                    if (total > 0) onProgress(minOf(1f, copied.toFloat() / total))
                }
                if (copied == 0L) throw IOException("berkas kosong")
                output.fd.sync()
            }
        }
    }

    private fun requireSpace(bytes: Long) {
        val available = freeBytes()
        if (available < SPARE_BYTES || bytes > available - SPARE_BYTES) throw ImportStorageFullException()
    }

    private fun failure(message: Int) = ImportResult.Failure(UiText.of(message))

    private data class DecodedAudio(val sampleRate: Int, val channels: Int, val frames: Long)

    private class ImportStorageFullException : IOException()

    private companion object {
        /** Ruang yang disisakan sesudah impor. */
        const val SPARE_BYTES = 100L shl 20
        const val COPY_SHARE = 0.2f
    }
}
