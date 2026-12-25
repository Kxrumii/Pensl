package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.audio.model.AiModelCatalog
import id.voca.audio.core.text.UiText
import id.voca.dsp.SampleReader
import id.voca.dsp.SampleSink
import id.voca.dsp.SampleSource
import id.voca.engine.NoiseReductionRequest
import id.voca.engine.PcmCacheReader
import id.voca.engine.PcmCacheWriter
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Hasil satu pemanggilan [SpeechDenoiseEngine.denoise]. Sampel hasil sudah ditulis ke sink yang diberikan. */
sealed interface SpeechDenoiseResult {
    data object Success : SpeechDenoiseResult

    data class Failure(val reason: UiText) : SpeechDenoiseResult
}

/**
 * Denoiser ucapan mono 48 kHz. [source] dan [sink] adalah aliran mono; hasilnya harus sepanjang masukan. Dipanggil dari
 * thread latar (bukan thread utama). [checkCancelled] melempar `CancellationException` bila pekerjaan dibatalkan.
 */
interface SpeechDenoiseEngine {
    fun denoise(
        source: SampleSource,
        sink: SampleSink,
        request: NoiseReductionRequest,
        totalSamples: Long,
        onProgress: (Float) -> Unit,
        checkCancelled: () -> Unit,
    ): SpeechDenoiseResult
}

sealed interface NoiseReductionOutcome {
    /** [cacheFile] = cache PCM stereo (dual-mono) 48 kHz yang dibaca graf sebagai sumber; [cacheHit] = tidak dirender ulang. */
    data class Success(val cacheFile: File, val frames: Long, val cacheHit: Boolean) : NoiseReductionOutcome

    data class Failure(val reason: UiText) : NoiseReductionOutcome
}

/** Pemetaan permintaan graf ke opsi denoiser v1. Urutan `modelIndex` = urutan [DenoiserModel]. */
object NoiseReductionModels {
    fun optionsFor(request: NoiseReductionRequest): DenoiseOptions? {
        val model = DenoiserModel.entries.getOrNull(request.modelIndex) ?: return null
        return DenoiseOptions(model = model, attenuationLimitDb = request.attenuationLimitDb, wetMix = request.wetMix)
    }

    /** Batas atenuasi hanya dipakai backend DPDFNet; backend lain mengabaikannya (sama dengan kunci cache v1). */
    /** Identitas berkas model, dipakai di kunci cache supaya model yang diganti tidak memakai hasil lama. */
    fun identityOf(modelIndex: Int): String {
        val model = DenoiserModel.entries.getOrNull(modelIndex) ?: return modelIndex.toString()
        return AiModelCatalog.specFor(model).sha256
    }

    fun effectiveAttenuationLimitDb(request: NoiseReductionRequest): Float =
        if (DenoiserModel.entries.getOrNull(request.modelIndex)?.backend == DenoiserBackend.SHERPA_DPDFNET) {
            request.attenuationLimitDb
        } else {
            0f
        }
}

/**
 * Merender Noise Reduction sebagai node offline: sumber (cache PCM) diubah ke mono `mid = (L + R) / 2`, diproses
 * [engine], lalu hasilnya ditulis dual-mono (L = R) ke cache PCM di [cacheDir] yang dipakai graf sebagai sumber.
 * Memori O(blok): sumber dibaca dan hasil ditulis per blok. Cache dipakai ulang bila sumber dan parameter tidak berubah.
 */
class NoiseReductionRenderer(
    private val engine: SpeechDenoiseEngine,
    private val cacheDir: File,
    private val freeBytes: () -> Long = { cacheDir.usableSpace },
    private val maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
    private val modelIdentity: (Int) -> String = NoiseReductionModels::identityOf,
) {
    /**
     * Membuang sisa berkas sementara dan cache paling lama dipakai sampai total di bawah [maxBytes];
     * yang terbaru selalu disisakan. Berkas yang sedang dipakai tetap tersedia sampai pekerjaannya selesai.
     */
    fun pruneCache(maxBytes: Long = maxCacheBytes) {
        val mine = cacheDir.listFiles()?.filter { it.isFile && it.name.startsWith("nr-") } ?: return
        val (leftovers, caches) = mine.partition { it.name.endsWith(".tmp") }
        leftovers.forEach { AudioLeases.deleteIfIdle(it) }
        var total = 0L
        caches.sortedByDescending { it.lastModified() }.forEachIndexed { index, file ->
            total += file.length()
            if (index > 0 && total > maxBytes) AudioLeases.deleteIfIdle(file)
        }
    }

    /**
     * Nama cache dari hash jalur, `lastModified`, dan panjang berkas sumber plus parameter permintaan. Batas atenuasi
     * hanya ikut bila model-nya DPDFNet. Tidak membuat berkas apa pun.
     */
    fun cacheFileFor(source: File, request: NoiseReductionRequest): File {
        val key = listOf(
            source.absolutePath,
            source.lastModified(),
            source.length(),
            request.modelIndex,
            modelIdentity(request.modelIndex),
            NoiseReductionModels.effectiveAttenuationLimitDb(request).toBits(),
            request.wetMix.toBits(),
        ).joinToString("|")
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = hash.take(16).joinToString("") { "%02x".format(it) }
        return File(cacheDir, "nr-${source.name}-$hex.fxpc")
    }

    private val rendering = Mutex()

    /**
     * Satu render dalam satu waktu: model besar tidak boleh berjalan dobel, dan permintaan kedua untuk audio yang
     * sama cukup memakai cache hasil yang pertama.
     *
     * @throws CancellationException bila dibatalkan; tidak ada cache atau berkas sementara yang tersisa
     */
    suspend fun render(source: File, request: NoiseReductionRequest, onProgress: (Float) -> Unit): NoiseReductionOutcome =
        AudioLeases.acquire(source).use {
            rendering.withLock {
                val cache = cacheFileFor(source, request)
                AudioLeases.acquire(cache).use { renderLocked(source, cache, request, onProgress) }
            }
        }

    private suspend fun renderLocked(
        source: File,
        cache: File,
        request: NoiseReductionRequest,
        onProgress: (Float) -> Unit,
    ): NoiseReductionOutcome =
        withContext(Dispatchers.IO) {
            val job = coroutineContext[Job]
            val progress = MonotonicProgress(onProgress)

            val frames = try {
                PcmCacheReader(source).use { it.frames }
            } catch (e: IOException) {
                return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_io_failed_fmt, e.message.orEmpty()))
            }
            if (frames == 0L) return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_source_empty))

            if (isUsableCache(cache, source, frames)) {
                cache.setLastModified(System.currentTimeMillis())  // dipakai lagi, jadi terakhir dibuang
                progress.report(1f)
                return@withContext NoiseReductionOutcome.Success(cache, frames, cacheHit = true)
            }
            if (!cacheDir.isDirectory && !cacheDir.mkdirs() && !cacheDir.isDirectory) {
                return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_io_failed_fmt, cacheDir.path))
            }
            val neededBytes = 32L + frames * 4L
            if (freeBytes() < neededBytes) {
                return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_no_space))
            }

            val writer = try {
                PcmCacheWriter(cache, channels = 1)
            } catch (e: IOException) {
                return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_io_failed_fmt, e.message.orEmpty()))
            }
            writer.use {
                val sink = MonoSink(writer)
                val result = try {
                    engine.denoise(
                        source = MidSource(source),
                        sink = sink,
                        request = request,
                        totalSamples = frames,
                        onProgress = progress::report,
                        checkCancelled = { job?.ensureActive() },
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_io_failed_fmt, e.message.orEmpty()))
                } catch (e: OutOfMemoryError) {
                    return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.studio_out_of_memory))
                } catch (e: Exception) {
                    return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_failed_fmt, e.message ?: e.javaClass.simpleName))
                }
                when (result) {
                    is SpeechDenoiseResult.Failure -> return@withContext NoiseReductionOutcome.Failure(result.reason)
                    SpeechDenoiseResult.Success -> Unit
                }
                if (sink.written != frames) return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_length_mismatch))
                job?.ensureActive()
                try {
                    writer.finish()
                } catch (e: IOException) {
                    return@withContext NoiseReductionOutcome.Failure(UiText.of(R.string.nr_io_failed_fmt, e.message.orEmpty()))
                }
            }
            pruneCache()
            progress.report(1f)
            NoiseReductionOutcome.Success(cache, frames, cacheHit = false)
        }

    /** Cache yang ada dipakai bila tidak lebih tua dari sumber, header sah, dan jumlah frame sama dengan sumber. */
    private fun isUsableCache(cache: File, source: File, frames: Long): Boolean {
        if (!cache.isFile || cache.lastModified() < source.lastModified()) return false
        return try {
            PcmCacheReader(cache).use { it.frames == frames && it.channels == 1 }
        } catch (_: IOException) {
            false
        }
    }

    /** Hanya meneruskan nilai yang naik, dijepit ke 0..1; NaN diabaikan. */
    private class MonotonicProgress(private val sink: (Float) -> Unit) {
        private var last = 0f

        fun report(value: Float) {
            if (value.isNaN()) return
            val v = value.coerceIn(0f, 1f)
            if (v > last) {
                last = v
                sink(v)
            }
        }
    }

    /** Sumber mono 48 kHz = `(L + R) / 2` dari cache PCM; mono asli diteruskan apa adanya. Dibaca per blok. */
    private class MidSource(private val file: File) : SampleSource {
        override val sampleRate: Int = SAMPLE_RATE

        override fun open(): SampleReader {
            val reader = PcmCacheReader(file)
            return object : SampleReader {
                private var l = FloatArray(0)
                private var r = FloatArray(0)

                override fun read(buffer: FloatArray): Int {
                    if (l.size < buffer.size) {
                        l = FloatArray(buffer.size)
                        r = FloatArray(buffer.size)
                    }
                    val n = reader.read(l, r, buffer.size)
                    if (n < 0) return -1
                    if (reader.channels == 1) {
                        System.arraycopy(l, 0, buffer, 0, n)
                    } else {
                        for (i in 0 until n) buffer[i] = (l[i] + r[i]) * 0.5f
                    }
                    return n
                }

                override fun close() = reader.close()
            }
        }
    }

    /** Menulis hasil mono sebagai stereo L = R dan menghitung jumlah sampel yang diterima. */
    private class MonoSink(private val writer: PcmCacheWriter) : SampleSink {
        var written = 0L
            private set

        override fun write(samples: FloatArray) {
            // NaN atau tak hingga dari model dinolkan sebelum tersimpan.
            for (i in samples.indices) if (!samples[i].isFinite()) samples[i] = 0f
            writer.write(samples, null, samples.size)
            written += samples.size
        }
    }

    companion object {
        private const val SAMPLE_RATE = 48_000

        /** Batas default cache Noise Reduction (200 MiB). */
        const val DEFAULT_MAX_CACHE_BYTES: Long = 200L shl 20
    }
}
