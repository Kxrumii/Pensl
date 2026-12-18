package id.voca.audio.core.data.repository

import android.content.Context
import android.net.Uri
import id.voca.audio.core.canvas.LegacyProjectMapper
import id.voca.audio.core.canvas.PageOrdering
import id.voca.audio.core.canvas.PagePreset
import id.voca.audio.core.canvas.PagePresets
import id.voca.audio.core.canvas.ToolContent
import id.voca.audio.core.canvas.ToolRegistry
import id.voca.audio.core.data.local.PageToolDao
import id.voca.audio.core.data.local.PageToolEntity
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ProjectPageDao
import id.voca.audio.core.data.local.ProjectPageEntity
import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.flow.Flow

/**
 * Halaman dan alat di dalam project. Media alat (PDF, Gambar, Audio) selalu berupa salinan di
 * penyimpanan aplikasi milik alat itu sendiri, jadi menghapus alat atau halaman ikut menghapus
 * berkasnya tanpa memengaruhi alat lain.
 */
class CanvasRepository(
    private val pageDao: ProjectPageDao,
    private val toolDao: PageToolDao,
    private val audioFileManager: AudioFileManager,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observePages(projectId: Long): Flow<List<ProjectPageEntity>> = pageDao.observeByProject(projectId)

    fun observeTools(pageId: Long): Flow<List<PageToolEntity>> = toolDao.observeByPage(pageId)

    suspend fun getPages(projectId: Long): List<ProjectPageEntity> = pageDao.getByProject(projectId)

    suspend fun getPage(pageId: Long): ProjectPageEntity? = pageDao.getById(pageId)

    suspend fun getTools(pageId: Long): List<PageToolEntity> = toolDao.getByPage(pageId)

    /**
     * Memastikan project punya minimal satu halaman. Project baru dari editor mendapat halaman bawaan
     * berisi alat yang diturunkan dari kolom project; project yang sudah punya halaman tidak diubah.
     */
    suspend fun ensureDefaultPage(project: ProjectEntity): Long {
        val existing = pageDao.getByProject(project.id)
        if (existing.isNotEmpty()) return existing.first().id
        val now = clock()
        val pageId = pageDao.insert(
            ProjectPageEntity(projectId = project.id, position = 0, title = "", createdAt = now, updatedAt = now),
        )
        for (draft in LegacyProjectMapper.defaultTools(project)) {
            toolDao.insert(
                PageToolEntity(
                    pageId = pageId,
                    type = draft.type.name,
                    slotIndex = draft.slotIndex,
                    size = draft.size.name,
                    textContent = draft.textContent,
                    timerTargetSec = draft.timerTargetSec,
                    mediaFileName = draft.mediaFileName,
                    mediaDisplayName = draft.mediaDisplayName,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
        return pageId
    }

    /** Halaman baru berisi alat dari preset [code] (Apply as New). Null bila preset tidak dikenal. */
    suspend fun addPageFromPreset(projectId: Long, code: String): Long? {
        val preset = PagePresets.byCode(code) ?: return null
        val pageId = addPage(projectId)
        insertPresetTools(pageId, preset)
        return pageId
    }

    /**
     * Menerapkan preset ke halaman yang masih kosong. Halaman yang sudah punya alat ditolak
     * (mengembalikan false) supaya isi pengguna tidak tertimpa; Smart Replace dan Merge ada di v1.1.
     */
    suspend fun applyPresetToEmptyPage(pageId: Long, code: String): Boolean {
        val preset = PagePresets.byCode(code) ?: return false
        if (pageDao.getById(pageId) == null) return false
        if (toolDao.getByPage(pageId).isNotEmpty()) return false
        insertPresetTools(pageId, preset)
        return true
    }

    private suspend fun insertPresetTools(pageId: Long, preset: PagePreset) {
        val now = clock()
        preset.tools.forEachIndexed { index, tool ->
            toolDao.insert(
                PageToolEntity(
                    pageId = pageId,
                    type = tool.type.name,
                    slotIndex = index,
                    size = tool.size.name,
                    timerMode = tool.timerMode.name,
                    timerTargetSec = tool.timerTargetSec,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    /** Project baru dari preset: satu halaman berisi alat preset, tanpa halaman bawaan dari kolom project. */
    suspend fun createProjectFromPreset(
        projects: ProjectRepository,
        title: String,
        code: String,
    ): Long? {
        val preset = PagePresets.byCode(code) ?: return null
        val now = clock()
        val projectId = projects.saveProject(
            ProjectEntity(
                presetId = null,
                title = title.trim(),
                targetDurationSec = preset.defaultTargetSec,
                createdAt = now,
                updatedAt = now,
            ),
        )
        addPageFromPreset(projectId, code)
        return projectId
    }

    suspend fun addPage(projectId: Long): Long {
        val now = clock()
        val position = PageOrdering.nextPosition(pageDao.getByProject(projectId).map { it.position })
        return pageDao.insert(
            ProjectPageEntity(projectId = projectId, position = position, createdAt = now, updatedAt = now),
        )
    }

    /** Judul kosong mengembalikan halaman ke judul bawaan ("Halaman N"). */
    suspend fun renamePage(pageId: Long, title: String): Boolean {
        val page = pageDao.getById(pageId) ?: return false
        pageDao.update(page.copy(title = title.trim().take(MAX_PAGE_TITLE), updatedAt = clock()))
        return true
    }

    /** Memindahkan halaman sebanyak [delta] posisi. Posisi semua halaman project dirapatkan ulang. */
    suspend fun movePage(pageId: Long, delta: Int): Boolean {
        val page = pageDao.getById(pageId) ?: return false
        val pages = pageDao.getByProject(page.projectId)
        val reordered = PageOrdering.move(pages.map { it.id }, pageId, delta)
        if (reordered == pages.map { it.id }) return false
        val byId = pages.associateBy { it.id }
        val now = clock()
        pageDao.updateAll(reordered.mapIndexed { index, id -> byId.getValue(id).copy(position = index, updatedAt = now) })
        return true
    }

    /** Menggandakan halaman beserta alatnya, termasuk salinan berkas media, tepat setelah halaman asal. */
    suspend fun duplicatePage(pageId: Long): Long? {
        val source = pageDao.getById(pageId) ?: return null
        val pages = pageDao.getByProject(source.projectId)
        val now = clock()
        val newPageId = pageDao.insert(
            source.copy(id = 0L, position = pages.size, title = source.title, createdAt = now, updatedAt = now),
        )
        val idMap = mutableMapOf<Long, Long>()
        val copies = mutableListOf<Pair<PageToolEntity, Long>>()
        for (tool in toolDao.getByPage(pageId)) {
            val newMedia = tool.mediaFileName?.let { audioFileManager.duplicateReferenceFile(it)?.name }
            val newToolId = toolDao.insert(
                tool.copy(
                    id = 0L,
                    pageId = newPageId,
                    mediaFileName = newMedia,
                    mediaDisplayName = if (newMedia != null) tool.mediaDisplayName else null,
                    linkedTimerToolId = null,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            idMap[tool.id] = newToolId
            copies += tool to newToolId
        }
        // Tampilan Timer yang tertaut mengikuti Timer salinan di halaman baru.
        for ((original, newId) in copies) {
            val linked = original.linkedTimerToolId?.let(idMap::get) ?: continue
            toolDao.getById(newId)?.let { toolDao.update(it.copy(linkedTimerToolId = linked)) }
        }
        // Pindahkan ke posisi tepat setelah halaman asal.
        val ordered = pageDao.getByProject(source.projectId).map { it.id }.toMutableList()
        ordered.remove(newPageId)
        ordered.add(ordered.indexOf(pageId) + 1, newPageId)
        val byId = pageDao.getByProject(source.projectId).associateBy { it.id }
        pageDao.updateAll(ordered.mapIndexed { index, id -> byId.getValue(id).copy(position = index) })
        return newPageId
    }

    /** Halaman terakhir project tidak bisa dihapus: project selalu punya minimal satu halaman. */
    suspend fun deletePage(pageId: Long): Boolean {
        val page = pageDao.getById(pageId) ?: return false
        val pages = pageDao.getByProject(page.projectId)
        if (pages.size <= 1) return false
        val mediaFiles = toolDao.getByPage(pageId).mapNotNull { it.mediaFileName }
        if (pageDao.deleteById(pageId) <= 0) return false
        mediaFiles.forEach(audioFileManager::deleteReferenceFileSafely)
        val remaining = pageDao.getByProject(page.projectId)
        pageDao.updateAll(remaining.mapIndexed { index, p -> p.copy(position = index) })
        return true
    }

    suspend fun addTool(pageId: Long, type: ToolType): Long {
        val now = clock()
        val spec = ToolRegistry.spec(type)
        val slot = PageOrdering.nextPosition(toolDao.getByPage(pageId).map { it.slotIndex })
        return toolDao.insert(
            PageToolEntity(
                pageId = pageId,
                type = type.name,
                slotIndex = slot,
                size = spec.defaultSize.name,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun setToolSize(toolId: Long, size: ToolSize): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        val type = ToolType.entries.firstOrNull { it.name == tool.type } ?: return false
        if (size !in ToolRegistry.spec(type).allowedSizes) return false
        toolDao.update(tool.copy(size = size.name, updatedAt = clock()))
        return true
    }

    suspend fun moveTool(toolId: Long, delta: Int): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        val tools = toolDao.getByPage(tool.pageId)
        val reordered = PageOrdering.move(tools.map { it.id }, toolId, delta)
        if (reordered == tools.map { it.id }) return false
        val byId = tools.associateBy { it.id }
        val now = clock()
        toolDao.updateAll(reordered.mapIndexed { index, id -> byId.getValue(id).copy(slotIndex = index, updatedAt = now) })
        return true
    }

    suspend fun setText(toolId: Long, text: String, fontSizeSp: Int? = null): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        if (ToolRegistry.spec(tool.type)?.content != ToolContent.TEXT) return false
        toolDao.update(
            tool.copy(
                textContent = text,
                fontSizeSp = (fontSizeSp ?: tool.fontSizeSp).coerceIn(MIN_FONT_SP, MAX_FONT_SP),
                updatedAt = clock(),
            ),
        )
        return true
    }

    suspend fun setTimer(
        toolId: Long,
        mode: TimerMode,
        targetSec: Int,
        startsWithRecording: Boolean? = null,
    ): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        if (ToolRegistry.spec(tool.type)?.content != ToolContent.TIMER) return false
        toolDao.update(
            tool.copy(
                timerMode = mode.name,
                timerTargetSec = targetSec.coerceIn(0, MAX_TIMER_SEC),
                timerStartsWithRecording = startsWithRecording ?: tool.timerStartsWithRecording,
                updatedAt = clock(),
            ),
        )
        return true
    }

    /**
     * Membuat Timer ini menjadi tampilan lain dari Timer [targetToolId] (satu state dan satu alarm).
     * Hanya Timer di halaman yang sama dan yang sendiri belum tertaut; null melepas tautan.
     */
    suspend fun setLinkedTimer(toolId: Long, targetToolId: Long?): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        if (tool.type != ToolType.TIMER.name) return false
        if (targetToolId != null) {
            if (targetToolId == toolId) return false
            val target = toolDao.getById(targetToolId) ?: return false
            if (target.type != ToolType.TIMER.name || target.pageId != tool.pageId || target.linkedTimerToolId != null) return false
            // Timer yang sudah dijadikan sumber oleh Timer lain tidak boleh ikut menaut.
            if (toolDao.getByPage(tool.pageId).any { it.linkedTimerToolId == toolId }) return false
        }
        toolDao.update(tool.copy(linkedTimerToolId = targetToolId, updatedAt = clock()))
        return true
    }

    /** Menyalin berkas dari picker ke penyimpanan aplikasi dan memasangnya di alat; berkas lama dihapus. */
    suspend fun attachMedia(
        context: Context,
        toolId: Long,
        uri: Uri,
        displayName: String,
        extension: String,
    ): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        if (ToolRegistry.spec(tool.type)?.content != ToolContent.MEDIA) return false
        val copied = audioFileManager.importReferenceUri(context, uri, extension)
        val previous = tool.mediaFileName
        toolDao.update(
            tool.copy(
                mediaFileName = copied.name,
                mediaDisplayName = displayName.take(MAX_DISPLAY_NAME),
                updatedAt = clock(),
            ),
        )
        audioFileManager.deleteReferenceFileSafely(previous)
        return true
    }

    suspend fun deleteTool(toolId: Long): Boolean {
        val tool = toolDao.getById(toolId) ?: return false
        toolDao.clearLinksTo(toolId)
        if (toolDao.deleteById(toolId) <= 0) return false
        audioFileManager.deleteReferenceFileSafely(tool.mediaFileName)
        return true
    }

    companion object {
        const val MAX_PAGE_TITLE = 60
        const val MAX_DISPLAY_NAME = 120
        const val MIN_FONT_SP = 14
        const val MAX_FONT_SP = 40
        const val MAX_TIMER_SEC = 24 * 60 * 60
    }
}
