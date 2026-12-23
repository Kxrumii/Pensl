package id.voca.audio.core.audio.importer

import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.test.runTest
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

    private fun provider(cacheDir: File = tmp.newFolder("cache")) = PcmCacheProvider(
        cacheDir,
        AudioFileManager(tmp.newFolder("files")),
        object : PcmDecoder {
            override fun open(source: File): DecodeStream {
                decodes++
                error("tidak dipakai")
            }
        },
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
}
