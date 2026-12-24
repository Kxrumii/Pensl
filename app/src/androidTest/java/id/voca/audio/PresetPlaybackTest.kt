package id.voca.audio

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.audio.importer.sampleMelody
import id.voca.audio.core.preset.EffectPresets
import id.voca.engine.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Jalankan dengan -e presetSeconds 600 pada paket uji di HP fisik untuk mengukur tiap preset. */
class PresetPlaybackTest {
    @get:org.junit.Rule val foreground = id.voca.audio.ForegroundTestRule()
    @Test
    fun measureBundledPresets() {
        val args = InstrumentationRegistry.getArguments()
    val seconds = args.getString("presetSeconds")?.toIntOrNull()
    assumeTrue("presetSeconds tidak diberikan; jalankan di HP fisik dengan -e presetSeconds 600", seconds != null)
    val durationSeconds = requireNotNull(seconds)
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as VocaApplication
        assumeTrue(app.packageName.endsWith(".v2test"))
        require(durationSeconds in 5..600)
        val container = app.container
        val repository = container.projectRepository
        val sample = sampleMelody("Playback test") { app.resources.openRawResource(R.raw.after_rain) }
        val id = (runBlocking { container.audioImporter.import(sample) {} } as ImportResult.Success).projectId
        val failures = mutableListOf<String>()
        try {
            val file = runBlocking { container.pcmCacheProvider.ensure(checkNotNull(repository.get(id)).asset) {} }
            val frames = PcmCacheReader(file).use { it.frames }
            val requested = args.getString("presets")?.split(",") ?: EffectPresets.all.map { it.id }
            for (name in requested) {
                val preset = EffectPresets.all.single { it.id == name }
                val level = preset.studio?.let { runBlocking { AutoLevel.compute(file, it) } }
                val graph = EffectPresets.graph(preset, level)
                val out = graph.nodes.single { it.type == NodeType.OUTPUT }.id
                // Redam setelah seluruh efek, tanpa mengubah volume sistem.
                val last = graph.nodes.maxOf { it.id } + 1
                val quiet = GraphSpec(
                    graph.nodes + NodeSpec(last, NodeType.GAIN, params = floatArrayOf(-60f)),
                    graph.edges.map { if (it.to == out) it.copy(to = last) else it } + EdgeSpec(last, out),
                )
                AudioEngine().use { engine ->
                    engine.loadSource(file)
                    check(engine.setLoop(0, frames))
                    check(engine.setGraph(quiet).isEmpty())
                    engine.play()
                    Thread.sleep(1000)
                    val early = engine.stats()
                    var left = durationSeconds - 1
                    while (left > 0) {
                        val step = minOf(left, 60)
                        Thread.sleep(step * 1000L)
                        left -= step
                        val stats = engine.stats()
                        Log.i(TAG, "$name left=$left callbacks=${stats.callbacks} xruns=${stats.xruns} avgUs=${stats.avgMicros}")
                    }
                    val end = engine.stats()
                    val share = end.avgMicros / (end.framesPerBurst * 1_000_000.0 / end.sampleRate)
                    val ok = end.callbacks > early.callbacks && end.xruns == early.xruns &&
                        end.underrunFrames == early.underrunFrames && share < .70
                    Log.i(TAG, "$name seconds=$durationSeconds ok=$ok share=$share xruns=${early.xruns}/${end.xruns} " +
                        "underruns=${early.underrunFrames}/${end.underrunFrames}")
                    if (!ok) failures += name
                }
            }
        } finally {
            runBlocking { repository.delete(id) }
        }
        assertTrue("Preset dengan gangguan: $failures", failures.isEmpty())
    }

    private companion object { const val TAG = "VocaPresetTest" }
}
