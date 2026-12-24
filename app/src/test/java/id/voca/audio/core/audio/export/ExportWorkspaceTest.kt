package id.voca.audio.core.audio.export

import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExportWorkspaceTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun delayed_startup_never_removes_a_live_job_or_an_unrelated_directory() {
        val current = ExportWorkspace(tmp.root)
        fun job(parent: File) = File(parent, UUID.randomUUID().toString()).apply { mkdirs() }
        val active = File(job(current.directory), "render.wav").apply { writeText("active") }
        val other = File(tmp.newFolder("other"), "keep").apply { writeText("other") }
        val old = ExportWorkspace(tmp.root)
        val partial = File(job(old.directory), "hasil.m4a").apply { writeText("partial") }
        val legacy = File(job(tmp.root), "render.wav").apply { writeText("legacy") }
        assertTrue(current.recover())
        assertFalse(partial.exists())
        assertFalse(legacy.exists())
        assertEquals("active", active.readText())
        assertEquals("other", other.readText())
        assertFalse(current.recover())
    }

    @Test
    fun empty_session_after_completed_jobs_does_not_trigger_a_warning() {
        ExportWorkspace(tmp.root).directory.mkdirs()
        assertFalse(ExportWorkspace(tmp.root).recover())
    }
}
