package id.voca.audio.export

import androidx.compose.runtime.saveable.SaverScope
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.R
import id.voca.audio.VocaApplication
import id.voca.audio.core.audio.export.*
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.audio.importer.sampleMelody
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.export.PendingExport
import id.voca.engine.AutoLevel
import id.voca.engine.OfflineExport
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class FrozenExportTest {
    @Test fun restoredPickerRendersOriginalRevision() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as VocaApplication
        assumeTrue(app.packageName.endsWith(".v2test"))
        val container = app.container
        val repository = container.projectRepository
        val sample = sampleMelody("Snapshot test") { app.resources.openRawResource(R.raw.sketsa_terakhir) }
        val planner = ExportPlanner(repository, container.pcmCacheProvider::ensure, container.noiseReduction) { file, preset ->
            AutoLevel.compute(file, preset)
        }
        val pipeline = ExportPipeline(
            plan = planner::plan,
            render = { graph, source, out, progress -> OfflineExport.render(graph, source, out, progress) },
            open = { error("Expected project") },
            encoder = AudioEncoder(),
            master = { _, _, _, _, _, _ -> error("Unexpected mastering") },
            freeBytes = { app.cacheDir.usableSpace },
        )
        runBlocking {
            val id = (container.audioImporter.import(sample) {} as ImportResult.Success).projectId
            val dir = File(app.cacheDir, "snapshot-$id")
            try {
                check(dir.mkdir())
                suspend fun save(preset: String): String {
                    val graph = EffectPresets.graph(EffectPresets.all.single { it.id == preset }, null)
                    val doc = ProjectDocument(preset, graph).encode()
                    val revision = checkNotNull(repository.get(id)).revision
                    check(repository.saveDocument(id, revision, preset, false, null, doc))
                    return doc
                }

                suspend fun decode(pending: PendingExport): FloatArray {
                    val wav = pipeline.produce(pending.job(id, "content://test/output"), dir) {}
                    return WavPcmSource(wav).use { pcm ->
                        assertEquals(48000, pcm.sampleRate)
                        assertEquals(2, pcm.channels)
                        val samples = FloatArray((pcm.totalFrames * pcm.channels).toInt())
                        val buffer = FloatArray(8192)
                        var offset = 0
                        while (true) {
                            val count = pcm.read(buffer) * pcm.channels
                            if (count == 0) break
                            buffer.copyInto(samples, offset, 0, count)
                            offset += count
                        }
                        assertEquals(samples.size, offset)
                        assertTrue(samples.any { it > 0.001f })
                        samples
                    }
                }

                val chosen = PendingExport(ExportSettings(ExportCodec.WAV, BitDepth.FLOAT32), AudioMetadata("A"), save("pendar"))
                val latest = chosen.copy(snapshot = null)
                val original = decode(latest)
                val saved = with(PendingExport.Saver) { checkNotNull(SaverScope { true }.save(chosen)) }
                save("asli")
                val changed = decode(latest)
                assertTrue(original.size > changed.size)
                val restored = checkNotNull(PendingExport.Saver.restore(saved))
                assertArrayEquals(original, decode(restored), 0.000001f)
            } finally {
                dir.deleteRecursively()
                repository.delete(id)
            }
        }
    }
}
