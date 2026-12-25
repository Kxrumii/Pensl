package id.voca.audio.core.audio.importer

import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.engine.PcmCacheWriter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PcmCacheProviderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var decodes = 0

    private fun provider(
        cacheDir: File = tmp.newFolder("cache"),
        maxCacheBytes: Long = PcmCacheProvider.DEFAULT_MAX_CACHE_BYTES,
    ) = PcmCacheProvider(
        cacheDir,
        AudioFileManager(tmp.newFolder("files")),
        object : PcmDecoder {
            override fun open(source: File): DecodeStream {
                decodes++
                error("tidak dipakai")
            }
        },
        maxCacheBytes = maxCacheBytes,
    )

    @Test
    fun a_recording_over_the_limit_is_refused_without_decoding() = runTest {
        val asset = AudioAssetEntity(
            origin = "RECORDING",
            fileName = "panjang_raw.wav",
            sampleRateHz = 48_000,
            channelCount = 1,
            durationMs = PcmCacheProvider.MAX_DURATION_MS + 60_000,
            createdAt = 0,
        )

        val failure = runCatching { provider().ensure(asset) {} }.exceptionOrNull()

        assertTrue(failure.toString(), failure is SourceTooLongException)
        assertTrue(decodes == 0)
    }

    @Test
    fun pruning_drops_the_oldest_caches_but_keeps_the_newest() {
        val provider = provider()
        val (old, middle, new) = listOf("a", "b", "c").mapIndexed { index, name ->
            provider.cacheFileFor(name).also {
                it.parentFile!!.mkdirs()
                it.writeBytes(ByteArray(1_000))
                it.setLastModified(1_000_000L * (index + 1))
            }
        }

        provider.prune(maxBytes = 2_000)

        assertFalse(old.exists())
        assertTrue(middle.exists())
        assertTrue(new.exists())

        provider.prune(maxBytes = 10)

        assertFalse(middle.exists())
        assertTrue(new.exists())
    }

    @Test
    fun ensure_marks_cache_hit_recent_without_modifying_mtime() = runTest {
        val provider = provider()
        val fileA = provider.cacheFileFor("a").also {
            it.parentFile!!.mkdirs()
            PcmCacheWriter(it, channels = 1).use { writer ->
                writer.write(FloatArray(256), null, 256)
                writer.finish()
            }
            it.setLastModified(1_000_000L)
        }
        val fileB = provider.cacheFileFor("b").also {
            it.writeBytes(ByteArray(2_000))
            it.setLastModified(2_000_000L)
        }
        val asset = AudioAssetEntity(
            origin = "RECORDING",
            fileName = "a",
            sampleRateHz = 48_000,
            channelCount = 1,
            durationMs = 10,
            createdAt = 0,
        )

        provider.ensure(asset) {}

        assertEquals(0, decodes)
        assertEquals(1_000_000L, fileA.lastModified())

        provider.prune(maxBytes = fileA.length())

        assertTrue(fileA.exists())
        assertFalse(fileB.exists())
    }

    @Test
    fun write_prunes_older_caches_over_budget() = runTest {
        val provider = provider(maxCacheBytes = 1_000L)
        val old = provider.cacheFileFor("old").also {
            it.parentFile!!.mkdirs()
            it.writeBytes(ByteArray(2_000))
            it.setLastModified(1_000_000L)
        }
        val newCache = provider.cacheFileFor("new")
        val stream = object : DecodeStream {
            override val sampleRate: Int = 48_000
            override val channels: Int = 1
            override val durationMs: Long = 10
            private var sent = false

            override fun read(): FloatArray? {
                if (sent) return null
                sent = true
                return FloatArray(400)
            }

            override fun close() = Unit
        }

        provider.write(stream, newCache) {}

        assertTrue(newCache.exists())
        assertFalse(old.exists())
    }
}
