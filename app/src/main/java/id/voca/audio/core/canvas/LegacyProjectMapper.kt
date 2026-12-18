package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType

/** Alat awal untuk halaman bawaan sebuah project, diturunkan dari kolom project (naskah, referensi, target). */
data class DefaultToolDraft(
    val type: ToolType,
    val size: ToolSize,
    val slotIndex: Int,
    val textContent: String = "",
    val timerTargetSec: Int = 0,
    val mediaFileName: String? = null,
    val mediaDisplayName: String? = null,
)

/**
 * Aturan pemetaan yang sama dengan migrasi Room 1 ke 2, dipakai untuk project yang dibuat lewat
 * editor project dan belum punya halaman. Referensi video belum punya alat di v1 sehingga dilewati.
 */
object LegacyProjectMapper {
    fun defaultTools(project: ProjectEntity): List<DefaultToolDraft> = buildList {
        if (project.targetDurationSec > 0) {
            add(DefaultToolDraft(ToolType.TIMER, ToolSize.M, 0, timerTargetSec = project.targetDurationSec))
        }
        if (project.scriptText.isNotBlank()) {
            add(DefaultToolDraft(ToolType.TEXT, ToolSize.L, 1, textContent = project.scriptText))
        }
        val referenceTool = when (project.referenceType) {
            ReferenceType.PDF.name -> ToolType.PDF
            ReferenceType.IMAGE.name -> ToolType.IMAGE
            ReferenceType.AUDIO.name -> ToolType.AUDIO
            else -> null
        }
        if (referenceTool != null && project.referenceFileName != null) {
            add(
                DefaultToolDraft(
                    type = referenceTool,
                    size = ToolSize.L,
                    slotIndex = 2,
                    mediaFileName = project.referenceFileName,
                    mediaDisplayName = project.referenceDisplayName,
                ),
            )
        }
    }
}
