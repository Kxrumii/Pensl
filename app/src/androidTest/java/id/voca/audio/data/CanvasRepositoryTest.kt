package id.voca.audio.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.voca.audio.core.canvas.PagePresets
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType
import id.voca.audio.core.data.local.VocaDatabase
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CanvasRepositoryTest {
    private lateinit var db: VocaDatabase
    private lateinit var files: AudioFileManager
    private lateinit var canvas: CanvasRepository
    private lateinit var projects: ProjectRepository
    private var projectId = 0L

    @Before
    fun setUp() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaDatabase::class.java).allowMainThreadQueries().build()
        files = AudioFileManager(context)
        canvas = CanvasRepository(db.projectPageDao(), db.pageToolDao(), files)
        projects = ProjectRepository(db.projectDao(), files, db.pageToolDao())
        projectId = db.projectDao().upsert(project("Sidang"))
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun project(title: String, script: String = "", target: Int = 0) = ProjectEntity(
        presetId = null, title = title, scriptText = script, targetDurationSec = target, createdAt = 1, updatedAt = 1,
    )

    private fun refFile(name: String) = files.resolveReferenceFile(name).apply { writeText("isi $name") }

    @Test
    fun ensureDefaultPageBuildsToolsFromProjectOnceOnly() = runBlocking<Unit> {
        val id = db.projectDao().upsert(project("Dengan naskah", script = "Halo", target = 120))
        val p = db.projectDao().getById(id)!!
        val first = canvas.ensureDefaultPage(p)
        val second = canvas.ensureDefaultPage(p)
        assertEquals(first, second)
        assertEquals(1, canvas.getPages(id).size)
        assertEquals(listOf("TIMER", "TEXT"), canvas.getTools(first).map { it.type })
    }

    @Test
    fun addRenameAndMovePages() = runBlocking<Unit> {
        val a = canvas.addPage(projectId)
        val b = canvas.addPage(projectId)
        val c = canvas.addPage(projectId)
        assertEquals(listOf(0, 1, 2), canvas.getPages(projectId).map { it.position })

        assertTrue(canvas.movePage(c, -2))
        assertEquals(listOf(c, a, b), canvas.getPages(projectId).map { it.id })
        assertEquals(listOf(0, 1, 2), canvas.getPages(projectId).map { it.position })
        assertFalse(canvas.movePage(c, -1)) // sudah paling atas

        assertTrue(canvas.renamePage(a, "  Pembuka  "))
        assertEquals("Pembuka", canvas.getPage(a)!!.title)
        assertTrue(canvas.renamePage(a, "   "))
        assertEquals("", canvas.getPage(a)!!.title)
    }

    @Test
    fun lastPageCannotBeDeletedAndDeleteRemovesToolMedia() = runBlocking<Unit> {
        val a = canvas.addPage(projectId)
        val b = canvas.addPage(projectId)
        val tool = canvas.addTool(b, ToolType.PDF)
        val file = refFile("ref_test_pdf.pdf")
        db.pageToolDao().update(db.pageToolDao().getById(tool)!!.copy(mediaFileName = file.name))

        assertTrue(canvas.deletePage(b))
        assertFalse(file.exists())
        assertNull(db.pageToolDao().getById(tool)) // cascade
        assertFalse(canvas.deletePage(a)) // halaman terakhir
        assertEquals(1, canvas.getPages(projectId).size)
    }

    @Test
    fun duplicatePageCopiesToolsMediaAndLinksAfterOriginal() = runBlocking<Unit> {
        val a = canvas.addPage(projectId)
        val b = canvas.addPage(projectId)
        val timer = canvas.addTool(a, ToolType.TIMER)
        val view = canvas.addTool(a, ToolType.TIMER)
        assertTrue(canvas.setLinkedTimer(view, timer))
        val text = canvas.addTool(a, ToolType.TEXT)
        canvas.setText(text, "Naskah", 20)
        val img = canvas.addTool(a, ToolType.IMAGE)
        val src = refFile("ref_test_img.jpg")
        db.pageToolDao().update(db.pageToolDao().getById(img)!!.copy(mediaFileName = src.name, mediaDisplayName = "foto.jpg"))

        val copyId = canvas.duplicatePage(a)!!
        assertEquals(listOf(a, copyId, b), canvas.getPages(projectId).map { it.id })
        assertEquals(listOf(0, 1, 2), canvas.getPages(projectId).map { it.position })

        val copied = canvas.getTools(copyId)
        assertEquals(listOf("TIMER", "TIMER", "TEXT", "IMAGE"), copied.map { it.type })
        assertEquals("Naskah", copied[2].textContent)
        val copiedImage = copied[3]
        assertNotNull(copiedImage.mediaFileName)
        assertTrue(copiedImage.mediaFileName != src.name)
        assertEquals("foto.jpg", copiedImage.mediaDisplayName)
        assertTrue(files.resolveReferenceFile(copiedImage.mediaFileName!!).exists())
        // Tautan Timer mengikuti salinan, bukan halaman asal.
        assertEquals(copied[0].id, copied[1].linkedTimerToolId)

        // Menghapus salinan tidak menyentuh berkas halaman asal.
        assertTrue(canvas.deletePage(copyId))
        assertTrue(src.exists())
        files.deleteReferenceFileSafely(src.name)
    }

    @Test
    fun toolSizeMoveTextAndTimerRules() = runBlocking<Unit> {
        val page = canvas.addPage(projectId)
        val t1 = canvas.addTool(page, ToolType.TIMER)
        val t2 = canvas.addTool(page, ToolType.TEXT)
        val t3 = canvas.addTool(page, ToolType.MONITORING)

        assertTrue(canvas.setToolSize(t2, ToolSize.FULL))
        assertFalse(canvas.setToolSize(t1, ToolSize.FULL)) // Timer tidak boleh FULL

        assertTrue(canvas.moveTool(t3, -2))
        assertEquals(listOf(t3, t1, t2), canvas.getTools(page).map { it.id })
        assertEquals(listOf(0, 1, 2), canvas.getTools(page).map { it.slotIndex })

        assertFalse(canvas.setText(t1, "bukan teks")) // bukan alat Text
        assertTrue(canvas.setText(t2, "Isi", fontSizeSp = 999))
        assertEquals(CanvasRepository.MAX_FONT_SP, db.pageToolDao().getById(t2)!!.fontSizeSp)

        assertFalse(canvas.setTimer(t2, TimerMode.STOPWATCH, 10)) // bukan Timer
        assertTrue(canvas.setTimer(t1, TimerMode.STOPWATCH, -5))
        val timer = db.pageToolDao().getById(t1)!!
        assertEquals(TimerMode.STOPWATCH.name, timer.timerMode)
        assertEquals(0, timer.timerTargetSec)
    }

    @Test
    fun linkedTimerRulesAndCleanupOnDelete() = runBlocking<Unit> {
        val page = canvas.addPage(projectId)
        val other = canvas.addPage(projectId)
        val a = canvas.addTool(page, ToolType.TIMER)
        val b = canvas.addTool(page, ToolType.TIMER)
        val c = canvas.addTool(page, ToolType.TIMER)
        val foreign = canvas.addTool(other, ToolType.TIMER)
        val text = canvas.addTool(page, ToolType.TEXT)

        assertFalse(canvas.setLinkedTimer(a, a)) // ke diri sendiri
        assertFalse(canvas.setLinkedTimer(a, foreign)) // beda halaman
        assertFalse(canvas.setLinkedTimer(a, text)) // bukan Timer
        assertTrue(canvas.setLinkedTimer(b, a))
        assertFalse(canvas.setLinkedTimer(c, b)) // sumber sudah tertaut ke Timer lain
        assertFalse(canvas.setLinkedTimer(a, c)) // a sudah jadi sumber, tidak boleh ikut menaut

        assertTrue(canvas.deleteTool(a))
        assertNull(db.pageToolDao().getById(b)!!.linkedTimerToolId)
        assertTrue(canvas.setLinkedTimer(c, b)) // b tidak lagi tertaut, boleh jadi sumber
        assertTrue(canvas.setLinkedTimer(c, null))
    }

    @Test
    fun deletingProjectDeletesPagesToolsAndMedia() = runBlocking<Unit> {
        val page = canvas.addPage(projectId)
        val tool = canvas.addTool(page, ToolType.AUDIO)
        val file = refFile("ref_test_audio.m4a")
        db.pageToolDao().update(db.pageToolDao().getById(tool)!!.copy(mediaFileName = file.name))

        assertTrue(projects.deleteProjectWithReference(projectId))
        assertFalse(file.exists())
        assertEquals(0, canvas.getPages(projectId).size)
        assertNull(db.pageToolDao().getById(tool))
    }

    @Test
    fun editingProjectKeepsPagesToolsAndRecordingLinks() = runBlocking<Unit> {
        val page = canvas.addPage(projectId)
        val tool = canvas.addTool(page, ToolType.TEXT)
        val sessionId = db.recordingSessionDao().insert(
            RecordingSessionEntity(
                projectId = projectId, mode = "PRACTICE", title = "", rawAudioFileName = "voca_x_raw.wav",
                recordedAudioDurationMs = 5_000, startedAt = 1, endedAt = 2,
            ),
        )

        // Menyimpan ulang project dengan id yang sama (seperti editor project) tidak boleh menghapus anak-anaknya.
        val edited = db.projectDao().getById(projectId)!!.copy(title = "Sidang (edit)", updatedAt = 5)
        assertEquals(projectId, projects.saveProject(edited))

        assertEquals("Sidang (edit)", db.projectDao().getById(projectId)!!.title)
        assertEquals(listOf(page), canvas.getPages(projectId).map { it.id })
        assertNotNull(db.pageToolDao().getById(tool))
        assertEquals(projectId, db.recordingSessionDao().getById(sessionId)!!.projectId)
    }

    @Test
    fun presetCreatesToolsInOrderAndOnlyAppliesToEmptyPages() = runBlocking<Unit> {
        val page = canvas.addPageFromPreset(projectId, PagePresets.VOICE_ACTING)!!
        val tools = canvas.getTools(page)
        assertEquals(listOf("TIMER", "MONITORING", "TEXT", "AUDIO"), tools.map { it.type })
        assertEquals(listOf(0, 1, 2, 3), tools.map { it.slotIndex })
        assertEquals(120, tools[0].timerTargetSec)

        assertNull(canvas.addPageFromPreset(projectId, "TIDAK_ADA"))
        // Halaman yang sudah berisi tidak boleh tertimpa.
        assertFalse(canvas.applyPresetToEmptyPage(page, PagePresets.QUICK))
        assertEquals(4, canvas.getTools(page).size)

        val empty = canvas.addPage(projectId)
        assertTrue(canvas.applyPresetToEmptyPage(empty, PagePresets.QUICK))
        assertEquals(listOf("TIMER", "MONITORING"), canvas.getTools(empty).map { it.type })
        assertEquals("STOPWATCH", canvas.getTools(empty)[0].timerMode)
        assertFalse(canvas.applyPresetToEmptyPage(99_999, PagePresets.QUICK))
    }

    @Test
    fun projectFromPresetHasExactlyOnePresetPage() = runBlocking<Unit> {
        val id = canvas.createProjectFromPreset(projects, "  Latihan sidang ", PagePresets.PRESENTATION)!!
        val project = db.projectDao().getById(id)!!
        assertEquals("Latihan sidang", project.title)
        assertEquals(300, project.targetDurationSec)
        val pages = canvas.getPages(id)
        assertEquals(1, pages.size)
        assertEquals(listOf("TIMER", "PDF", "TEXT", "MONITORING"), canvas.getTools(pages[0].id).map { it.type })
        // ensureDefaultPage tidak menambah halaman kedua.
        canvas.ensureDefaultPage(project)
        assertEquals(1, canvas.getPages(id).size)
        assertNull(canvas.createProjectFromPreset(projects, "x", "TIDAK_ADA"))
    }
}
