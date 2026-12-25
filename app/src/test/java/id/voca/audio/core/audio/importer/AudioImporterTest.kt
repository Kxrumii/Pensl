package id.voca.audio.core.audio.importer

import id.voca.audio.R
import id.voca.audio.core.data.FakeLibraryDao
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
import id.voca.engine.PcmCacheReader
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AudioImporterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var cacheDir: File
    private lateinit var files: AudioFileManager
    private val dao = FakeLibraryDao()
    private var free = 10L shl 30

    /** Isi "berkas" yang diputar decoder tiruan. */
    private var channels = 1
    private var durationMs = 1_000L
    private var hasVideo = false
    private var chunks: List<FloatArray> = listOf(FloatArray(4_800) { 0.25f })
    private var openError: DecodeException? = null
    private var onRead: () -> Unit = {}

    private val decoder = object : PcmDecoder {
        override fun open(source: File): DecodeStream {
            openError?.let { throw it }
            val pending = ArrayDeque(chunks)
            return object : DecodeStream {
                override val sampleRate = 48_000
                override val channels = this@AudioImporterTest.channels
                override val durationMs = this@AudioImporterTest.durationMs
                override val hasVideo = this@AudioImporterTest.hasVideo
                override fun read(): FloatArray? {
                    onRead()
                    return pending.removeFirstOrNull()
                }
                override fun close() = Unit
            }
        }
    }

    @Before
    fun setUp() {
        root = tmp.newFolder("files")
        cacheDir = tmp.newFolder("cache")
        files = AudioFileManager(root, cacheDir)
    }

    private fun TestScope.provider() = PcmCacheProvider(
        cacheDir, files, decoder, { _, _ -> error("48 kHz tidak di-resample") }, StandardTestDispatcher(testScheduler),
    )

    private fun TestScope.importer() = AudioImporter(
        files, provider(), ProjectRepository(dao, files), freeBytes = { free },
        dispatcher = StandardTestDispatcher(testScheduler),
    )

    private fun source(name: String? = "lagu.mp3", size: Long? = 4L, onOpen: () -> Unit = {}) =
        ImportSource(name, size) { onOpen(); byteArrayOf(1, 2, 3, 4).inputStream() }

    private fun storedFiles() = (files.recordingsDir.walkTopDown() + cacheDir.walkTopDown())
        .filter { it.isFile }.map { it.name }.toList()

    private fun cachedSamples(): Pair<Int, List<Pair<Float, Float>>> {
        val cache = cacheDir.walkTopDown().single { it.isFile && it.name.endsWith(".fxpc") }
        return PcmCacheReader(cache).use { r ->
            val left = FloatArray(r.frames.toInt())
            val right = FloatArray(r.frames.toInt())
            r.read(left, right, left.size)
            r.channels to left.indices.map { left[it] to right[it] }
        }
    }

    private fun failure(id: Int, result: ImportResult) =
        assertEquals(id, ((result as ImportResult.Failure).reason as UiText.Resource).id)

    @Test
    fun imported_file_becomes_a_project_with_its_original_and_cache() = runTest {
        val result = importer().import(source()) {}

        val item = dao.get((result as ImportResult.Success).projectId)!!
        assertEquals("lagu", item.project.title)
        assertEquals("IMPORT", item.asset.origin)
        assertEquals(100L, item.asset.durationMs)
        assertTrue(item.asset.fileName.startsWith("import_"))
        assertTrue(files.resolveRecordingFile(item.asset.fileName).exists())
        assertEquals(2, storedFiles().size)
    }

    @Test
    fun mono_stays_mono() = runTest {
        importer().import(source()) {}

        val (stored, samples) = cachedSamples()
        assertEquals(1, stored)
        assertEquals(4_800, samples.size)
        assertEquals(0.25f, samples[100].first, 0f)
    }

    @Test
    fun six_channels_are_downmixed_to_stereo() = runTest {
        channels = 6
        // FL, FR, C, LFE, BL, BR
        val frame = floatArrayOf(0.8f, 0.4f, 0.2f, 1f, 0.6f, 0.1f)
        chunks = listOf(FloatArray(60) { frame[it % 6] })

        importer().import(source()) {}

        val (stored, samples) = cachedSamples()
        val norm = 1f + 2f * 0.70710677f
        assertEquals(2, stored)
        assertEquals(10, samples.size)
        assertEquals((0.8f + 0.70710677f * (0.2f + 0.6f)) / norm, samples[5].first, 1e-6f)
        assertEquals((0.4f + 0.70710677f * (0.2f + 0.1f)) / norm, samples[5].second, 1e-6f)
    }

    @Test
    fun decode_error_leaves_no_file_and_no_row() = runTest {
        openError = DecodeException(DecodeException.Reason.UNREADABLE)

        failure(R.string.import_unreadable, importer().import(source()) {})

        assertEquals(emptyList<String>(), storedFiles())
        assertTrue(dao.assets.isEmpty())
    }

    @Test
    fun video_without_audio_track_is_rejected() = runTest {
        openError = DecodeException(DecodeException.Reason.NO_AUDIO)

        failure(R.string.import_no_audio, importer().import(source("klip.mp4")) {})

        assertEquals(emptyList<String>(), storedFiles())
    }

    @Test
    fun empty_source_is_rejected() = runTest {
        chunks = emptyList()

        failure(R.string.import_empty, importer().import(source()) {})

        assertEquals(emptyList<String>(), storedFiles())
        assertTrue(dao.assets.isEmpty())
    }

    @Test
    fun longer_than_three_hours_is_rejected() = runTest {
        durationMs = 3 * 3_600_000L + 1

        failure(R.string.import_too_long, importer().import(source()) {})

        assertEquals(emptyList<String>(), storedFiles())
    }

    @Test
    fun not_enough_space_is_rejected_before_copy() = runTest {
        free = 150L shl 20
        var opened = false

        failure(R.string.import_no_space, importer().import(source(size = 60L shl 20) { opened = true }) {})

        assertFalse(opened)
        assertEquals(emptyList<String>(), storedFiles())
    }

    @Test
    fun cache_larger_than_free_space_is_rejected_before_decoding() = runTest {
        free = 150L shl 20
        channels = 2
        durationMs = 600_000L // sekitar 220 MB cache stereo

        failure(R.string.import_no_space, importer().import(source()) {})

        assertEquals(emptyList<String>(), storedFiles())
    }

    @Test
    fun unknown_source_size_is_checked_during_copy() = runTest {
        val source = source(size = null) { free = 100L shl 20 }

        failure(R.string.import_no_space, importer().import(source) {})

        assertTrue(storedFiles().isEmpty())
        assertTrue(dao.assets.isEmpty())
    }

    @Test
    fun unknown_duration_is_checked_during_pcm_writes() = runTest {
        durationMs = 0
        onRead = { free = 100L shl 20 }

        failure(R.string.import_no_space, importer().import(source()) {})

        assertTrue(storedFiles().isEmpty())
        assertTrue(dao.assets.isEmpty())
    }

    @Test
    fun video_requires_confirmation_before_registering_the_original() = runTest {
        hasVideo = true
        val confirmation = importer().import(source("klip.mp4", size = null)) {} as ImportResult.ConfirmVideo

        assertEquals("klip.mp4", confirmation.displayName)
        assertEquals(4L, confirmation.sizeBytes)
        assertTrue(storedFiles().isEmpty())
        assertTrue(dao.assets.isEmpty())

        val completed = confirmation.resume {}
        assertTrue(completed is ImportResult.Success)
        assertTrue(dao.assets.isNotEmpty())
    }

    @Test
    fun cancel_removes_partial_files() = runTest {
        lateinit var job: Job
        chunks = List(5) { FloatArray(4_800) }
        onRead = { job.cancel() }

        job = launch { importer().import(source()) {} }
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(emptyList<String>(), storedFiles())
        assertTrue(dao.assets.isEmpty())
    }

    @Test
    fun cancellation_after_registration_keeps_the_committed_original() = runTest {
        lateinit var job: Job
        dao.afterInsertProject = {
            job.cancel()
            currentCoroutineContext().ensureActive()
        }
        job = launch { importer().import(source()) {} }
        job.join()

        assertTrue(job.isCancelled)
        val project = dao.get(dao.projects.keys.single())!!
        assertTrue(files.resolveRecordingFile(project.asset.fileName).isFile)
        assertEquals(2, storedFiles().size)
    }

    @Test
    fun cache_is_rebuilt_when_missing() = runTest {
        val result = importer().import(source()) {} as ImportResult.Success
        val asset = dao.get(result.projectId)!!.asset
        val first = provider().ensure(asset) {}
        first.delete()

        val rebuilt = provider().ensure(asset) {}

        assertEquals(first, rebuilt)
        assertEquals(4_800, cachedSamples().second.size)
    }
}
