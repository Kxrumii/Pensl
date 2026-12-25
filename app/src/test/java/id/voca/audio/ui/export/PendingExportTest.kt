package id.voca.audio.ui.export

import androidx.compose.runtime.saveable.SaverScope
import id.voca.audio.core.audio.export.AudioMetadata
import id.voca.audio.core.audio.export.ChannelMode
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.JobSource
import id.voca.audio.core.audio.export.JobTarget
import id.voca.audio.core.audio.export.LoudnessTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingExportTest {
    private val pending = PendingExport(
        ExportSettings(ExportCodec.MP3, vbrQuality = 2, channels = ChannelMode.MONO, loudness = LoudnessTarget.PODCAST, ceilingDbtp = -1.0),
        AudioMetadata("Lagu\tsatu", "Ani", ""),
    )

    private fun save(value: PendingExport?) = with(PendingExport.Saver) { SaverScope { true }.save(value) }

    @Test
    fun the_choice_survives_the_process_being_killed_behind_the_file_picker() {
        val restored = PendingExport.Saver.restore(save(pending)!!)

        assertEquals(pending, restored)
        val job = restored!!.job(7, "content://tujuan")
        assertEquals(JobSource.Project(7), job.source)
        assertEquals(JobTarget.Document("content://tujuan"), job.target)
        assertEquals(pending.settings, job.settings)
        assertEquals(pending.metadata, job.metadata)
    }

    @Test
    fun nothing_pending_saves_nothing() {
        assertNull(save(null))
    }
}
