package id.voca.audio.core.audio.importer

import id.voca.audio.core.audio.AudioLeases
import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.engine.PcmCacheReader
import id.voca.engine.PcmCacheWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class SourceTooLongException : IOException("audio lebih panjang dari batas")

/**
 * Cache PCM 48 kHz (format mesin native) untuk tiap berkas asli, di `cacheDir/pcm`. Sistem boleh menghapusnya,
 * lalu dibuat lagi dari berkas asli. Sumber lebih dari dua kanal di-downmix ke stereo.
 */
class PcmCacheProvider(
    private val cacheDir: File,
    private val files: AudioFileManager,
    private val decoder: PcmDecoder,
    private val newConverter: (inRate: Int, channels: Int) -> RateConverter = ::nativeRateConverter,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
) {
    private val decoding = Mutex()
    private val lastUsed = ConcurrentHashMap<String, Long>()

    fun cacheFileFor(fileName: String): File = File(File(cacheDir, "pcm"), "$fileName.fxpc")

    fun open(source: File): DecodeStream = decoder.open(source)

    /** Membuang cache paling lama sampai total di bawah [maxBytes]; yang terbaru selalu disisakan. */
    fun prune(maxBytes: Long = maxCacheBytes) {
        val caches = File(cacheDir, "pcm").listFiles()?.filter { it.isFile && it.extension == "fxpc" } ?: return
        var total = 0L
        caches.sortedByDescending { maxOf(it.lastModified(), lastUsed[it.name] ?: 0L) }
            .forEachIndexed { index, file ->
                total += file.length()
                if (index > 0 && total > maxBytes) {
                    AudioLeases.deleteIfIdle(file)
                    if (!file.exists()) lastUsed.remove(file.name)
                }
            }
    }

    /** Cache audio [asset], dibuat dulu bila belum ada atau rusak. */
    suspend fun ensure(asset: AudioAssetEntity, onProgress: (Float) -> Unit): File = withContext(dispatcher) {
        // Ditolak sebelum didekode: mendekode berjam-jam hanya untuk gagal di akhir tidak ada gunanya.
        if (asset.durationMs > MAX_DURATION_MS) throw SourceTooLongException()
        val source = files.resolveRecordingFile(asset.fileName)
        val cache = cacheFileFor(asset.fileName)
        AudioLeases.acquire(source).use {
            decoding.withLock {
                if (runCatching { PcmCacheReader(cache).close() }.isFailure) {
                    open(source).use { stream ->
                        if (write(stream, cache, onProgress = onProgress) == 0L) throw IOException("audio kosong")
                    }
                }
                // Waktu pakai disimpan di memori supaya lastModified berkas .fxpc tidak berubah
                // (dipakai sebagai bagian kunci cache Noise Reduction).
                lastUsed[cache.name] = System.currentTimeMillis()
            }
            onProgress(1f)
            cache
        }
    }

    /**
     * Menulis isi [stream] ke [cache] dan mengembalikan jumlah frame 48 kHz. Berkas setengah jadi tidak pernah
     * tersisa, juga saat dibatalkan.
     *
     * @throws SourceTooLongException bila hasilnya melebihi [MAX_DURATION_MS]
     */
    suspend fun write(
        stream: DecodeStream,
        cache: File,
        checkSpace: (Long) -> Unit = {},
        onProgress: (Float) -> Unit,
    ): Long = AudioLeases.acquire(cache).use {
        val inChannels = stream.channels
        val outChannels = minOf(inChannels, 2)
        cache.parentFile?.mkdirs()
        fun checkBytes(bytes: Long) {
            checkSpace(bytes)
            if (bytes > cacheDir.usableSpace) throw IOException("ruang cache PCM tidak cukup")
        }
        checkBytes(32L)
        val converter = if (stream.sampleRate == SAMPLE_RATE) null else newConverter(stream.sampleRate, outChannels)
        converter.use {
            PcmCacheWriter(cache, outChannels).use { writer ->
                var written = 0L
                var read = 0L
                val expected = stream.durationMs * stream.sampleRate / 1_000L

                fun emit(block: FloatArray) {
                    val frames = block.size / outChannels
                    written += frames
                    if (written > MAX_DURATION_MS * SAMPLE_RATE / 1_000L) throw SourceTooLongException()
                    checkBytes(frames * outChannels * 4L)
                    val left = FloatArray(frames) { block[it * outChannels] }
                    val right = if (outChannels == 2) FloatArray(frames) { block[it * 2 + 1] } else null
                    writer.write(left, right, frames)
                }

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val chunk = stream.read() ?: break
                    val frames = chunk.size / inChannels
                    read += frames
                    val mixed = downmix(chunk, inChannels)
                    emit(converter?.process(mixed, frames) ?: mixed)
                    if (expected > 0) onProgress(minOf(1f, read.toFloat() / expected))
                }
                currentCoroutineContext().ensureActive()
                converter?.let { emit(it.finish()) }
                if (written > 0L) writer.finish()
                written
            }
        }.also { written ->
            if (written > 0L) {
                lastUsed[cache.name] = maxOf(cache.lastModified(), System.currentTimeMillis())
                prune(maxCacheBytes)
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 48_000

        /** Batas default cache PCM (300 MiB). */
        const val DEFAULT_MAX_CACHE_BYTES: Long = 300L shl 20

        /** Batas render `AutoLevel`. */
        const val MAX_DURATION_MS = 3L * 3_600_000L

        private const val MINUS_3_DB = 0.70710677f

        /**
         * Lebih dari dua kanal menjadi stereo dengan urutan kanal Android (FL, FR, FC, LFE, BL, BR, SL, SR):
         * center dan surround masuk 3 dB lebih pelan, LFE dibuang, lalu diskalakan supaya tidak clipping.
         */
        internal fun downmix(chunk: FloatArray, channels: Int): FloatArray {
            if (channels <= 2) return chunk
            val center = if (channels == 4) -1 else 2
            val surroundStart = when (channels) {
                3 -> channels
                4 -> 2
                5 -> 3
                else -> 4
            }
            val pairs = (channels - surroundStart) / 2
            val norm = 1f + MINUS_3_DB * ((if (center >= 0) 1 else 0) + pairs)
            val frames = chunk.size / channels
            val out = FloatArray(frames * 2)
            for (i in 0 until frames) {
                val at = i * channels
                var left = chunk[at]
                var right = chunk[at + 1]
                if (center >= 0) {
                    left += MINUS_3_DB * chunk[at + center]
                    right += MINUS_3_DB * chunk[at + center]
                }
                for (p in 0 until pairs) {
                    left += MINUS_3_DB * chunk[at + surroundStart + 2 * p]
                    right += MINUS_3_DB * chunk[at + surroundStart + 2 * p + 1]
                }
                out[i * 2] = left / norm
                out[i * 2 + 1] = right / norm
            }
            return out
        }
    }
}
