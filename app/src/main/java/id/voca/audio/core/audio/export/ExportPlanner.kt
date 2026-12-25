package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.core.project.UnsupportedDocumentException
import id.voca.audio.core.project.storedCleanup
import id.voca.audio.core.audio.NoiseReductionOutcome
import id.voca.audio.core.audio.NoiseReductionPort
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.text.UiText
import id.voca.engine.AutoLevelResult
import id.voca.engine.GraphSpec
import id.voca.engine.StudioPresetId
import java.io.File

data class RenderPlan(val source: File, val graph: GraphSpec, val durationMs: Long)

class ExportException(val reason: UiText) : Exception()

/** Menyusun sumber dan graf yang akan dirender dari yang tersimpan di project, sama dengan yang terdengar. */
class ExportPlanner(
    private val repository: ProjectRepository,
    private val preparePcm: suspend (AudioAssetEntity, (Float) -> Unit) -> File,
    private val noiseReduction: NoiseReductionPort,
    private val autoLevel: suspend (File, StudioPresetId) -> AutoLevelResult,
) {
    suspend fun plan(projectId: Long, onProgress: (Float) -> Unit): RenderPlan =
        plan(JobSource.Project(projectId), onProgress)

    suspend fun plan(project: JobSource.Project, onProgress: (Float) -> Unit): RenderPlan {
        val item = repository.get(project.id) ?: throw ExportException(UiText.of(R.string.export_failed))
        val frozen = project.snapshot ?: item.document
        val doc = frozen?.let {
            try {
                ProjectDocument.decode(it)
            } catch (_: UnsupportedDocumentException) {
                throw ExportException(UiText.of(R.string.export_unsupported_document))
            }
        }
        if (doc?.complete == false) throw ExportException(UiText.of(R.string.export_failed))
        var source = preparePcm(item.asset) { onProgress(it * DECODE_SHARE) }
        val wantsNr = if (doc == null) item.nrEnabled else doc.activeCleanup != null
        if (wantsNr) {
            val request = (if (doc == null) item.storedCleanup() else doc.activeCleanup)?.request()
                ?.takeIf { noiseReduction.available(it) }
                ?: throw ExportException(UiText.of(R.string.export_model_missing))
            when (val outcome = noiseReduction.render(source, request) { onProgress(DECODE_SHARE + it * NR_SHARE) }) {
                is NoiseReductionOutcome.Success -> source = outcome.cacheFile
                is NoiseReductionOutcome.Failure -> throw ExportException(outcome.reason)
            }
        }
        if (doc != null) return RenderPlan(source, doc.graph, item.asset.durationMs)
        val preset = EffectPresets.byId(item.presetId)
        val auto = preset.studio?.let { autoLevel(source, it) }
        onProgress(1f)
        return RenderPlan(source, EffectPresets.graph(preset, auto), item.asset.durationMs)
    }

    private companion object {
        const val DECODE_SHARE = 0.2f
        const val NR_SHARE = 0.7f
    }
}
