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
        val burst = args.getString("burst")?.toInt() ?: 2
        require(burst in 2..4)
        val stopActivity = args.getString("stopActivity") == "true"
        val power = app.getSystemService(android.os.PowerManager::class.java)
        fun temperature() = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1)
        val container = app.container
        val repository = container.projectRepository
        val sample = sampleMelody("Playback test") { app.resources.openRawResource(R.raw.sketsa_terakhir) }
        val id = (runBlocking { container.audioImporter.import(sample) {} } as ImportResult.Success).projectId
        val failures = mutableListOf<String>()
        try {
            val file = runBlocking { container.pcmCacheProvider.ensure(checkNotNull(repository.get(id)).asset) {} }
            val frames = PcmCacheReader(file).use { it.frames }
            val requested = args.getString("presets")?.split(",") ?: EffectPresets.all.map { it.id }
            require(!stopActivity || requested.size == 1) { "Uji transisi Activity memakai satu preset" }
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
                    engine.play(burst)
                    Thread.sleep(1000)
                    val early = engine.stats()
                    val cpuStart = android.os.Process.getElapsedCpuTime()
                    val wallStart = android.os.SystemClock.elapsedRealtime()
                    Log.i(TAG, "$name burst=$burst interactive=${power.isInteractive} tempTenths=${temperature()} baseline=$early")
                    val stopped = if (stopActivity) foreground.stopActivity() else null
                    stopped.use {
                        var end = early
                        var ok = true
                        var left = durationSeconds - 1
                        while (left > 0) {
                            val step = minOf(left, 15)
                            Thread.sleep(step * 1000L)
                            left -= step
                            val stats = engine.stats()
                            playbackFault(end, stats)?.let { fault ->
                                Log.e(TAG, "$name elapsed=${durationSeconds - left}s fault=$fault previous=$end current=$stats")
                                ok = false
                            }
                            val interval = intervalMicros(end, stats)
                            if (overBudget(end, stats)) {
                                Log.w(TAG, "$name left=$left intervalUs=$interval exceeds 70%")
                            }
                            Log.i(TAG, "$name left=$left callbacks=${stats.callbacks} xruns=${stats.xruns} " +
                                "avgUs=${stats.avgMicros} intervalUs=$interval buffer=${stats.bufferFrames} " +
                                "maxUs=${stats.maxMicros} latencyMs=${stats.latencyMs} interactive=${power.isInteractive}")
                            end = stats
                        }
                        // D-084 memakai rata-rata sepanjang pengukuran setelah pemanasan.
                        // Gangguan stream di interval mana pun tetap menggagalkan preset.
                        val share = intervalMicros(early, end) / (end.framesPerBurst * 1_000_000.0 / end.sampleRate)
                        if (overBudget(early, end) || !share.isFinite()) ok = false
                        val cpu = (android.os.Process.getElapsedCpuTime() - cpuStart) * 100.0 /
                            (android.os.SystemClock.elapsedRealtime() - wallStart)
                        Log.i(TAG, "$name burst=$burst cpuPct=$cpu tempTenths=${temperature()} " +
                            "buffer=${early.bufferFrames}/${end.bufferFrames} latencyMs=${end.latencyMs}")
                        Log.i(TAG, "$name seconds=$durationSeconds ok=$ok share=$share xruns=${early.xruns}/${end.xruns} " +
                            "underruns=${early.underrunFrames}/${end.underrunFrames}")
                        if (!ok) failures += name
                    }
                }
            }
        } finally {
            runBlocking { repository.delete(id) }
        }
        assertTrue("Preset dengan gangguan: $failures", failures.isEmpty())
    }

    private companion object { const val TAG = "VocaPresetTest" }
}
