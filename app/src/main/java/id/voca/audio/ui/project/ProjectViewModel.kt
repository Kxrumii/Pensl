package id.voca.audio.ui.project

import id.voca.audio.core.project.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.NoiseReductionModels
import id.voca.audio.core.audio.NoiseReductionOutcome
import id.voca.audio.core.audio.NoiseReductionPort
import id.voca.audio.core.audio.WaveformData
import id.voca.audio.core.audio.importer.SourceTooLongException
import id.voca.audio.core.audio.playback.PlaybackController
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.engine.NoiseReductionRequest
import id.voca.audio.core.data.ProjectItem
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.preset.EffectPreset
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.text.UiText
import id.voca.engine.AutoLevelResult
import id.voca.engine.GraphSpec
import id.voca.engine.NodeType
import id.voca.engine.StudioPresetId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

sealed interface ProjectBusy {
    /** Menyiapkan cache PCM saat dibuka. */
    data class Preparing(val progress: Float) : ProjectBusy

    /** Mengukur level untuk preset studio. */
    data object Analyzing : ProjectBusy

    data class Cleaning(val progress: Float) : ProjectBusy
}

data class ProjectState(
    val document: ProjectDocument? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val preview: Boolean = false,
    val cleanupChanged: Boolean = false,
    val unsaved: Boolean = false,
    val unresolved: Boolean = false,
    val stereo: Boolean = false,
    val raw: Boolean = false,
    val title: String = "",
    val missing: Boolean = false,
    /** Sumber sudah dimuat ke mesin; sebelum ini tidak ada yang bisa diputar atau diubah. */
    val ready: Boolean = false,
    val presetId: String = EffectPresets.all.first().id,
    val nrEnabled: Boolean = false,
    val busy: ProjectBusy? = null,
    val waveform: List<Float> = emptyList(),
    val waveformData: WaveformData? = null,
    val waveformUpdating: Boolean = false,
    val error: UiText? = null,
    val modelMissing: Boolean = false,
    val unsupportedDocument: Boolean = false,
    val legacyPendarDocument: Boolean = false,
)

/**
 * Layar satu project. Perubahan preset dan Noise Reduction dikerjakan satu per satu; permintaan yang datang selagi
 * masih memproses diabaikan. Database baru diubah sesudah perubahannya terdengar.
 */
class ProjectViewModel(
    private val projectId: Long,
    private val repository: ProjectRepository,
    newPlayback: (CoroutineScope) -> PlaybackController,
    private val preparePcm: suspend (AudioAssetEntity, (Float) -> Unit) -> File,
    private val autoLevel: suspend (File, StudioPresetId) -> AutoLevelResult,
    private val noiseReduction: NoiseReductionPort,
    private val levels: suspend (File) -> List<Float>,
    private val titleOf: (ProjectItem) -> String,
    private val session: androidx.lifecycle.SavedStateHandle? = null,
    private val initialMode: String? = null,
    private val initialPreset: String? = null,
    private val onModeChanged: (Boolean) -> Unit = {},
    private val processedLevels: suspend (File, GraphSpec) -> WaveformData? = { _, _ -> null },
    private val waveformDebounceMs: Long = 400L,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProjectState())
    val state: StateFlow<ProjectState> = mutableState.asStateFlow()

    private val controller = newPlayback(viewModelScope)
    val playback: StateFlow<PlaybackState> = controller.state

    private var lease: AutoCloseable? = null
    private lateinit var original: File
    private lateinit var source: File
    private val measured = mutableMapOf<Pair<String, StudioPresetId>, AutoLevelResult>()
    private var work: Job? = null
    private var waveformJob: Job? = null
    private var waveformToken = 0L
    private var rawWaveform: WaveformData? = null
    private var cleanWaveform: WaveformData? = null
    private var processedWaveform: WaveformData? = null

    private var revision = 0L
    private var lastValid: ProjectDocument? = null
    private var audition: ProjectDocument? = null
    private data class Entry(val document: ProjectDocument, val audible: ProjectDocument)
    private var displayed: Entry? = null
    private val past = ArrayDeque<Entry>()
    private val future = ArrayDeque<Entry>()
    private val saveLock = kotlinx.coroutines.sync.Mutex()
    val presets = repository.observePresets()

    init {
        launchWork { open() }
    }

    private fun show(doc: ProjectDocument) {
        displayed = Entry(doc, checkNotNull(lastValid))
        mutableState.update { it.copy(
            document = doc, presetId = doc.preset, nrEnabled = doc.activeCleanup != null,
            canUndo = past.isNotEmpty(), canRedo = future.isNotEmpty(), preview = audition != null,
            cleanupChanged = audition != null && audition?.cleanup != doc.cleanup,
        ) }
    }

    private fun save(doc: ProjectDocument) {
        val audible = if (doc.complete) doc else checkNotNull(lastValid)
        val encoded = if (doc.complete) doc.encode() else audible.encode() + SEPARATOR + doc.encode()
        viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                saveLock.lock()
                try {
                    val ok = repository.saveDocument(
                        projectId,
                        revision,
                        audible.preset,
                        audible.activeCleanup != null,
                        audible.cleanup?.model,
                        encoded,
                    )
                    if (ok) revision++
                    mutableState.update { it.copy(unsaved = !ok) }
                } catch (_: Exception) {
                    mutableState.update { it.copy(unsaved = true) }
                } finally {
                    saveLock.unlock()
                }
            }
        }
    }

    fun retrySave() {
        if (audition == null && !state.value.unresolved) state.value.document?.let(::save)
    }

    private fun record(previous: ProjectDocument, next: ProjectDocument) {
        past.addLast(if (previous.complete) Entry(previous, previous) else checkNotNull(displayed))
        if (past.size > 60) past.removeFirst()
        future.clear()
        show(next)
        save(next)
    }

    private suspend fun install(doc: ProjectDocument, target: File) {
        if (!doc.complete) return
        val switched = source != target
        if (switched) load(target, doc.graph)
        installGraph(doc, switched)
    }

    private fun installGraph(doc: ProjectDocument, switched: Boolean = false) {
        if (doc.complete) {
            val previousGraph = lastValid?.graph
            if (playback.value.original) {
                controller.setOriginal(false)
                mutableState.update { it.copy(raw = false) }
            }
            if (!switched && previousGraph != doc.graph) controller.setGraph(doc.graph)
            lastValid = doc
            if (::source.isInitialized && (switched || previousGraph != doc.graph || processedWaveform == null)) {
                scheduleProcessedWaveform(source, doc.graph)
            }
        }
    }

    fun edit(change: (ProjectDocument) -> ProjectDocument) {
        if (!canChange() || audition != null || state.value.unresolved) return
        val previous = state.value.document ?: return
        try {
            val next = change(previous)
            if (previous == next) return
            if (state.value.raw && next.activeCleanup != null) {
                launchWork {
                    val target = sourceFor(next.activeCleanup) ?: return@launchWork
                    install(next, target)
                    record(previous, next)
                    drawWaveform(target)
                }
            } else {
                installGraph(next)
                record(previous, next)
            }
        } catch (_: Exception) {
            mutableState.update { it.copy(error = UiText.of(R.string.editor_invalid)) }
        }
    }

    fun live(id: Int, index: Int, value: Float) {
        if (canChange() && state.value.document?.complete == true && audition == null)
            controller.setParam(id, index, value)
    }

    fun finishGesture(id: Int, index: Int, value: Float) {
        val doc = state.value.document ?: return
        if (!canChange() || audition != null) return
        if (state.value.unresolved || doc.graph.nodes.none { it.id == id && index in it.params.indices }) return
        val next = doc.parameter(id, index, value)
        if (next.complete && !playback.value.original && controller.setParam(id, index, value)) {
            lastValid = next
            if (next != doc) {
                record(doc, next)
                if (::source.isInitialized) scheduleProcessedWaveform(source, next.graph)
            }
        } else edit { next }
    }

    fun setListMode(list: Boolean) {
        val doc = state.value.document ?: return
        val next = doc.copy(listMode = list)
        show(next)
        if (audition == null && !state.value.unresolved) save(next)
    }

    fun setSimpleMode(simple: Boolean) {
        val doc = state.value.document ?: return
        if (doc.simpleMode == simple) return
        val next = doc.copy(simpleMode = simple)
        show(next)
        onModeChanged(simple)
        if (audition == null && !state.value.unresolved) save(next)
    }

    fun setLooping(enabled: Boolean) {
        if (state.value.ready) controller.setLooping(enabled)
    }

    private fun history(from: ArrayDeque<Entry>, to: ArrayDeque<Entry>) {
        if (!canChange() || audition != null || from.isEmpty()) return
        val previous = state.value.document ?: return
        val entry = from.last()
        val next = entry.document.copy(listMode = previous.listMode, simpleMode = previous.simpleMode)
        launchWork {
            val target = sourceFor(entry.audible.activeCleanup) ?: return@launchWork
            val changed = target != source
            install(entry.audible.copy(listMode = previous.listMode, simpleMode = previous.simpleMode), target)
            from.removeLast()
            to.addLast(checkNotNull(displayed))
            show(next)
            save(next)
            if (changed) drawWaveform(target)
        }
    }

    fun undo() = history(past, future)
    fun redo() = history(future, past)
    fun recover() = edit { lastValid!! }

    fun selectPreset(id: String) {
        if (!canChange() || state.value.unresolved) return
        val preset = EffectPresets.byId(id)
        val previous = state.value.document ?: return
        launchWork {
            mutableState.update { it.copy(error = null) }
            val cleanup = if (id == "asli") null else (audition ?: previous).cleanup
            val target = sourceFor(cleanup?.takeUnless { it.bypass }) ?: return@launchWork
            choose(ProjectDocument(id, graphFor(preset, target), cleanup = cleanup, listMode = previous.listMode, simpleMode = previous.simpleMode), target)
        }
    }

    private suspend fun choose(next: ProjectDocument, target: File) {
        val previous = state.value.document ?: return
        val changed = source != target
        install(next, target)
        if (previous.edited || audition != null || previous.cleanup != next.cleanup) {
            if (audition == null) audition = previous
            show(next)
        } else record(previous, next)
        if (changed) drawWaveform(target)
    }

    fun applyPreview() {
        val previous = audition ?: return
        if (!canChange()) return
        audition = null
        record(previous, state.value.document!!)
    }

    fun cancelPreview() {
        val previous = audition ?: return
        if (!canChange()) return
        launchWork {
            val target = sourceFor(previous.activeCleanup) ?: return@launchWork
            install(previous, target)
            audition = null
            show(previous)
            drawWaveform(target)
        }
    }

    fun storePreset(name: String) {
        val doc = state.value.document ?: return
        if (!canChange() || !doc.complete || name.isBlank()) return
        val studio = EffectPresets.byId(doc.preset)
        val recipe = if (studio.studio != null) doc.withLevels(EffectPresets.graph(studio, null)) else doc
        launchWork { repository.savePreset(name.trim(), recipe.copy(listMode = false).encode()) }
    }

    fun organizePreset(source: String, target: String, copy: Boolean) {
        if (canChange()) launchWork { check(repository.organizePreset(source, target, copy)) }
    }

    fun deletePreset(name: String) { if (canChange()) launchWork { repository.deletePreset(name) } }

    fun userPreset(text: String) {
        if (!canChange() || state.value.unresolved) return
        launchWork {
            val doc = try {
                ProjectDocument.decode(text)
            } catch (_: UnsupportedDocumentException) {
                mutableState.update { it.copy(error = UiText.of(R.string.editor_unsupported_preset)) }
                return@launchWork
            }
            val target = sourceFor(doc.activeCleanup) ?: return@launchWork
            val studio = EffectPresets.byId(doc.preset)
            val resolved = if (studio.studio != null) doc.withLevels(graphFor(studio, target)) else doc
            val current = state.value.document!!
            choose(resolved.copy(listMode = current.listMode, simpleMode = current.simpleMode), target)
        }
    }

    fun adoptLatestPendar() {
        if (!state.value.unsupportedDocument || !canChange() || !::original.isInitialized) return
        launchWork {
            val preset = EffectPresets.byId("pendar")
            val doc = ProjectDocument(preset.id, graphFor(preset, original), simpleMode = false)
            install(doc, original)
            lastValid = doc
            mutableState.update { it.copy(unsupportedDocument = false, legacyPendarDocument = false, unresolved = false, error = null) }
            show(doc)
            save(doc)
            drawWaveform(original)
            scheduleProcessedWaveform(original, doc.graph)
        }
    }

    fun resetUnsupportedToOriginal() {
        if (!state.value.unsupportedDocument || !canChange() || !::original.isInitialized) return
        launchWork {
            val preset = EffectPresets.byId("asli")
            val doc = ProjectDocument(preset.id, graphFor(preset, original), simpleMode = true)
            install(doc, original)
            lastValid = doc
            mutableState.update { it.copy(unsupportedDocument = false, legacyPendarDocument = false, unresolved = false, error = null) }
            show(doc)
            save(doc)
            drawWaveform(original)
            scheduleProcessedWaveform(original, doc.graph)
        }
    }

    fun recheckUnresolvedModel() {
        if (!state.value.unresolved || !canChange()) return
        val cleanup = lastValid?.activeCleanup ?: return
        val request = cleanup.request() ?: return
        launchWork {
            if (noiseReduction.available(request)) {
                val active = lastValid ?: return@launchWork
                val target = sourceFor(cleanup) ?: return@launchWork
                install(active, target)
                mutableState.update { it.copy(unresolved = false, nrEnabled = true) }
                drawWaveform(target)
            }
        }
    }

    fun retryModel() {
        if (!canChange() || !state.value.unresolved) return
        val active = lastValid ?: return
        val cleanup = active.activeCleanup ?: return missingModel()
        launchWork {
            val target = sourceFor(cleanup) ?: return@launchWork
            install(active, target)
            mutableState.update { it.copy(unresolved = false, nrEnabled = true) }
            drawWaveform(target)
        }
    }

    fun updateCleanup(attenuation: Float? = null, wet: Float? = null, bypass: Boolean? = null, modelIndex: Int? = null) {
        if (!canChange() || audition != null) return
        val previous = state.value.document ?: return
        val old = previous.cleanup ?: return
        val nextModelIndex = modelIndex?.coerceIn(0, DenoiserModel.entries.lastIndex)
            ?: DenoiserModel.entries.indexOfFirst { it.name == old.model }.coerceAtLeast(0)
        val nextModel = DenoiserModel.entries[nextModelIndex]
        val updated = Cleanup(
            model = nextModel.name,
            hash = NoiseReductionModels.identityOf(nextModelIndex),
            attenuation = (attenuation ?: old.attenuation).coerceIn(0f, 60f),
            wet = (wet ?: old.wet).coerceIn(0f, 1f),
            bypass = bypass ?: old.bypass,
        )
        if (updated == old) return
        launchWork {
            mutableState.update { it.copy(error = null) }
            val target = sourceFor(updated.takeUnless { it.bypass }) ?: return@launchWork
            val preset = EffectPresets.byId(previous.preset)
            val resolved = if (preset.studio != null) previous.withLevels(graphFor(preset, target)) else previous
            val next = resolved.copy(cleanup = updated)
            if (next.complete) {
                install(next, target)
            } else {
                val audible = checkNotNull(lastValid).copy(cleanup = updated)
                install(audible, target)
            }
            record(previous, next)
            mutableState.update { it.copy(unresolved = false) }
            drawWaveform(target)
        }
    }

    fun setNoiseReduction(on: Boolean) {
        if (!canChange() || audition != null || (on == state.value.nrEnabled && !state.value.unresolved && (on || state.value.document?.cleanup == null))) return
        val previous = state.value.document ?: return
        launchWork {
            mutableState.update { it.copy(error = null) }
            val cleanup = if (on) {
                val request = noiseReduction.request() ?: return@launchWork missingModel()
                Cleanup.from(request)
            } else null
            val target = sourceFor(cleanup) ?: return@launchWork
            val preset = EffectPresets.byId(previous.preset)
            val resolved = if (preset.studio != null) previous.withLevels(graphFor(preset, target)) else previous
            val next = resolved.copy(cleanup = cleanup)
            if (next.complete) {
                install(next, target)
            } else {
                val audible = checkNotNull(lastValid).copy(cleanup = cleanup)
                install(audible, target)
            }
            if (state.value.unresolved) {
                show(next)
                save(next)
            } else if (state.value.stereo && on) {
                audition = previous
                show(next)
            } else record(previous, next)
            mutableState.update { it.copy(unresolved = false) }
            drawWaveform(target)
        }
    }

    fun cancelWork() {
        work?.cancel()
    }

    fun togglePlay() {
        if (!mutableState.value.ready) return
        if (playback.value.playing) {
            controller.pause()
        } else if (!controller.play()) {
            mutableState.update { it.copy(error = UiText.of(R.string.project_play_failed)) }
        }
    }

    fun checkpoint() {
        if (state.value.ready) session?.set(POSITION, playback.value.positionMs)
    }

    fun pause() = controller.pause()

    /** Layar tidak lagi terlihat. */
    fun onStop() = controller.onStop()

    fun seek(fraction: Float) {
        if (mutableState.value.ready) controller.seek(fraction)
    }

    fun setOriginal(on: Boolean) = compare(on, false)

    fun compare(bypass: Boolean, cleanOnly: Boolean) {
        if (!canChange()) return
        launchWork {
            val raw = bypass && !cleanOnly
            val doc = lastValid ?: return@launchWork
            val target = if (raw) original else sourceFor(doc.activeCleanup) ?: return@launchWork
            if (target != source) load(target, doc.graph)
            controller.setOriginal(bypass)
            mutableState.update { it.copy(raw = raw) }
            refreshDisplayedWaveform()
        }
    }

    fun dismissError() = mutableState.update { it.copy(error = null) }

    fun dismissModelMissing() = mutableState.update { it.copy(modelMissing = false) }

    override fun onCleared() {
        controller.close()
        lease?.close()
    }

    private fun canChange() = mutableState.value.ready && work?.isActive != true

    private fun launchWork(block: suspend () -> Unit) {
        work = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: SourceTooLongException) {
                mutableState.update { it.copy(error = UiText.of(R.string.project_too_long)) }
            } catch (_: Exception) {
                val message = if (mutableState.value.ready) R.string.project_failed else R.string.project_open_failed
                mutableState.update { it.copy(error = UiText.of(message)) }
            } finally {
                mutableState.update { it.copy(busy = null) }
            }
        }
    }

    private suspend fun open() {
        val item = repository.get(projectId) ?: run {
            mutableState.update { it.copy(missing = true) }
            return
        }
        val preset = EffectPresets.byId(item.presetId)
        mutableState.update {
            it.copy(title = titleOf(item), presetId = preset.id, busy = ProjectBusy.Preparing(0f))
        }
        lease = repository.holdSource(item.asset)
        original = preparePcm(item.asset) { progress ->
            mutableState.update {
                if (it.busy is ProjectBusy.Preparing) it.copy(busy = ProjectBusy.Preparing(progress)) else it
            }
        }
        revision = item.revision
        val parts = item.document?.split(SEPARATOR)
        val newPreset = if (parts == null && initialPreset != null) EffectPresets.byId(initialPreset) else preset
        val startSimple = when (initialMode) {
            "simple" -> true
            "canvas" -> false
            else -> false
        }
        val active = if (parts != null) {
            when (val decoded = ProjectDocument.tryDecode(parts.first())) {
                is DocumentDecode.Ok -> decoded.document
                is DocumentDecode.Unsupported -> {
                    load(original, EffectPresets.graph(EffectPresets.byId("asli"), null))
                    mutableState.update {
                        it.copy(
                            ready = true,
                            document = null,
                            stereo = item.asset.channelCount > 1,
                            unsupportedDocument = true,
                            legacyPendarDocument = decoded.legacyPendar,
                            nrEnabled = false,
                            unresolved = false,
                        )
                    }
                    drawWaveform(original)
                    return
                }
                DocumentDecode.Corrupt -> throw IllegalArgumentException("Corrupt project document")
            }
        } else {
            ProjectDocument(newPreset.id, graphFor(newPreset, original), cleanup = item.storedCleanup(), simpleMode = startSimple)
        }
        require(active.complete)
        val draft = parts?.getOrNull(1)?.let {
            when (val decoded = ProjectDocument.tryDecode(it)) {
                is DocumentDecode.Ok -> decoded.document
                else -> null
            }
        }
        val wantsNr = if (parts == null) item.nrEnabled else active.activeCleanup != null
        lastValid = active
        load(original, active.graph)
        val saved = session?.get<Long>(POSITION) ?: 0L
        val duration = playback.value.durationMs
        if (saved in 1L until duration) controller.seek(saved.toFloat() / duration)
        show(draft ?: active)
        if (parts == null && (initialMode != null || initialPreset != null)) save(active)
        mutableState.update { it.copy(ready = true, stereo = item.asset.channelCount > 1, nrEnabled = false,
            unresolved = wantsNr) }
        drawWaveform(original)
        if (wantsNr) {
            val cleanup = active.activeCleanup ?: return missingModel()
            val cleaned = sourceFor(cleanup) ?: return
            val applied = if (parts == null) active.copy(graph = graphFor(newPreset, cleaned)) else active
            load(cleaned, applied.graph)
            lastValid = applied
            show(draft ?: applied)
            mutableState.update { it.copy(unresolved = false) }
            drawWaveform(cleaned)
        }
        scheduleProcessedWaveform(source, (lastValid ?: active).graph, immediate = true)
    }

    private fun missingModel() {
        mutableState.update { it.copy(modelMissing = true) }
    }

    private companion object {
        const val SEPARATOR = "--draft--\n"
        const val POSITION = "playbackMs"
    }

    /** Memuat [file] sebagai sumber tanpa memindahkan posisi putar. */
    private suspend fun load(file: File, graph: GraphSpec) {
        val before = controller.load(file, graph)
        val fraction = if (before.durationMs > 0) before.positionMs.toFloat() / before.durationMs else 0f
        source = file
        if (fraction > 0f) controller.seek(fraction)
        if (before.playing) controller.play()
    }

    private suspend fun drawWaveform(file: File) {
        val waveform = levels(file)
        val duration = playback.value.durationMs
        val data = WaveformData(waveform, duration, duration, processed = false)
        if (::original.isInitialized && file == original) rawWaveform = data else cleanWaveform = data
        refreshDisplayedWaveform()
    }

    private fun refreshDisplayedWaveform() {
        val chosen = when {
            playback.value.original && state.value.raw -> rawWaveform
            playback.value.original -> cleanWaveform ?: rawWaveform
            else -> processedWaveform ?: cleanWaveform ?: rawWaveform
        } ?: return
        mutableState.update { it.copy(waveform = chosen.levels, waveformData = chosen) }
    }

    private fun scheduleProcessedWaveform(file: File, graph: GraphSpec, immediate: Boolean = false) {
        waveformJob?.cancel()
        val token = ++waveformToken
        val hasEffects = graph.nodes.any { it.type != NodeType.SOURCE && it.type != NodeType.OUTPUT && !it.bypass }
        if (hasEffects) {
            mutableState.update { it.copy(waveformUpdating = true) }
        } else {
            mutableState.update { it.copy(waveformUpdating = false) }
        }
        waveformJob = viewModelScope.launch {
            if (!immediate && waveformDebounceMs > 0L) kotlinx.coroutines.delay(waveformDebounceMs)
            try {
                val result = processedLevels(file, graph)
                if (token == waveformToken && ::source.isInitialized && source == file && lastValid?.graph == graph) {
                    processedWaveform = result
                    refreshDisplayedWaveform()
                }
            } finally {
                if (token == waveformToken) {
                    mutableState.update { it.copy(waveformUpdating = false) }
                }
            }
        }
    }

    private suspend fun graphFor(preset: EffectPreset, file: File): GraphSpec {
        val studio = preset.studio ?: return EffectPresets.graph(preset, null)
        val key = file.path to studio
        val result = measured[key] ?: run {
            mutableState.update { it.copy(busy = ProjectBusy.Analyzing) }
            try {
                autoLevel(file, studio).also { measured[key] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(error = UiText.of(R.string.project_analyze_failed)) }
                null
            }
        }
        return EffectPresets.graph(preset, result)
    }

    private suspend fun sourceFor(cleanup: Cleanup?): File? {
        if (cleanup == null) return original
        if (source != original && lastValid?.activeCleanup == cleanup && source.exists()) return source
        val request = cleanup.request()?.takeIf { noiseReduction.available(it) } ?: run {
            missingModel()
            return null
        }
        mutableState.update { it.copy(busy = ProjectBusy.Cleaning(0f)) }
        val outcome = noiseReduction.render(original, request) { progress ->
            mutableState.update {
                if (it.busy is ProjectBusy.Cleaning) it.copy(busy = ProjectBusy.Cleaning(progress)) else it
            }
        }
        return when (outcome) {
            is NoiseReductionOutcome.Success -> outcome.cacheFile
            is NoiseReductionOutcome.Failure -> {
                mutableState.update { it.copy(error = outcome.reason) }
                null
            }
        }
    }
}
