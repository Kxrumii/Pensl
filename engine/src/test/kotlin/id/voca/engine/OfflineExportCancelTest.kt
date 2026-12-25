package id.voca.engine

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Perilaku pembatalan OfflineExport dengan backend palsu (render native tidak bisa jalan di JVM). Backend palsu
 * memblokir di run() seperti renderRun native dan kembali dengan kode 1 begitu cancel() dipanggil.
 */
class OfflineExportCancelTest {
    private lateinit var dir: File
    private val release = java.util.concurrent.atomic.AtomicBoolean(false)

    @Before
    fun setUp() {
        dir = java.nio.file.Files.createTempDirectory("export-cancel").toFile()
    }

    @After
    fun tearDown() {
        release.set(true)
        dir.deleteRecursively()
    }

    private val graph = GraphSpec(
        listOf(
            NodeSpec(0, NodeType.SOURCE, false, NodeType.SOURCE.defaults()),
            NodeSpec(1, NodeType.GAIN, false, NodeType.GAIN.defaults()),
            NodeSpec(2, NodeType.OUTPUT, false, NodeType.OUTPUT.defaults()),
        ),
        listOf(EdgeSpec(0, 1), EdgeSpec(1, 2)),
    )

    private class FakeBackend(private val onRun: (FakeBackend) -> Int) : RenderBackend {
        val entered = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val cancelCalledAtNanos = AtomicLong(0)
        val destroyed = CountDownLatch(1)

        override fun create(ints: IntArray, floats: FloatArray, source: String, output: String, startFrame: Long, endFrame: Long) = 1L

        override fun run(job: Long): Int = onRun(this)

        override fun progress(job: Long) = 0f

        override fun frames(job: Long) = 1000L

        override fun message(job: Long) = ""

        override fun cancel(job: Long) {
            cancelCalledAtNanos.compareAndSet(0, System.nanoTime())
            cancelled.countDown()
        }

        override fun destroy(job: Long) = destroyed.countDown()
    }

    @Test
    fun cancelReachesNativeEvenWhenDefaultDispatcherIsSaturated() {
        // Review akhir, temuan 3: watcher pembatalan butuh thread Default yang bebas. Saat semua thread sibuk
        // (mis. beberapa ekspor paralel di HP berinti sedikit), render dulu jalan terus sampai thread bebas lagi.
        val backend = FakeBackend { b ->
            b.entered.countDown()
            b.cancelled.await(30, TimeUnit.SECONDS)
            1
        }
        val blockerScope = CoroutineScope(Dispatchers.Default)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        runBlocking {
            val job = launch(Dispatchers.Default) {
                OfflineExport.renderWith(backend, graph, File(dir, "src.fxpc"), File(dir, "out.wav"))
            }
            assertTrue("render tidak mulai", backend.entered.await(5, TimeUnit.SECONDS))
            repeat(cores * 2) {
                blockerScope.launch {
                    val end = System.nanoTime() + 3_000_000_000L  // semua thread Default penuh selama 3 detik
                    while (!release.get() && System.nanoTime() < end) Thread.sleep(5)
                }
            }
            Thread.sleep(100)
            val t0 = System.nanoTime()
            job.cancel()
            val reached = backend.cancelled.await(1, TimeUnit.SECONDS)
            val ms = (System.nanoTime() - t0) / 1_000_000
            release.set(true)
            job.join()
            assertTrue("cancel() native baru tiba setelah $ms ms (thread Default penuh)", reached)
        }
    }

    @Test
    fun cancelledJustAfterSuccessLeavesNoOutputFile() {
        // Render selesai penuh, lalu coroutine dibatalkan sebelum withContext kembali: berkas yang sudah di-rename
        // tidak boleh tertinggal, karena pemanggil menerima CancellationException.
        val out = File(dir, "out.wav")
        var outer: Job? = null
        val backend = FakeBackend { b ->
            b.entered.countDown()
            out.writeText("wav")
            outer!!.cancel()  // batal tepat sebelum run() kembali dengan sukses
            0
        }
        var thrown: Throwable? = null
        runBlocking {
            outer = launch(Dispatchers.Default) {
                try {
                    OfflineExport.renderWith(backend, graph, File(dir, "src.fxpc"), out)
                } catch (e: CancellationException) {
                    thrown = e
                    throw e
                }
            }
            outer!!.join()
        }
        assertTrue("seharusnya CancellationException", thrown is CancellationException)
        assertFalse("berkas hasil tertinggal setelah dibatalkan", out.exists())
        assertEquals("handle native harus dibebaskan", 0L, backend.destroyed.count)
    }

    @Test
    fun overwritingExistingFileIsNotDeletedWhenCancelledBeforeAnyWrite() {
        // Dibatalkan sebelum render menulis apa pun: berkas lama milik pengguna di path itu tidak boleh dihapus.
        val out = File(dir, "out.wav").apply { writeText("lama") }
        val backend = FakeBackend { b ->
            b.entered.countDown()
            b.cancelled.await(30, TimeUnit.SECONDS)
            1
        }
        runBlocking {
            val job = launch(Dispatchers.Default) {
                OfflineExport.renderWith(backend, graph, File(dir, "src.fxpc"), out)
            }
            assertTrue(backend.entered.await(5, TimeUnit.SECONDS))
            job.cancel()
            job.join()
        }
        assertTrue("berkas lama terhapus", out.exists())
        assertEquals("lama", out.readText())
    }
}
