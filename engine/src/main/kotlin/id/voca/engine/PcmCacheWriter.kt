package id.voca.engine

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicLong

/**
 * Penulis cache PCM streaming (format di [PcmCache]). Data ditulis ke berkas sementara `<file>.<id>.tmp`; jumlah
 * frame di header baru diisi saat [finish] lalu berkas dipindah atomik ke [file], jadi pembaca tidak pernah melihat
 * berkas setengah jadi dan dua penulis ke path yang sama tidak saling merusak (yang selesai terakhir menang, utuh).
 * [abort] atau [close] tanpa [finish] menghapus berkas sementara. Tidak aman dipakai dari beberapa thread sekaligus.
 */
class PcmCacheWriter(private val file: File, private val channels: Int) : AutoCloseable {
    private val tmp = File(file.path + "." + counter.incrementAndGet() + "." + System.nanoTime().toString(16) + ".tmp")
    private var raf: RandomAccessFile? = null
    private var out: FileChannel? = null
    private val staging = ByteBuffer.allocate(STAGING_BYTES).order(ByteOrder.LITTLE_ENDIAN)
    private var frames = 0L
    private var state = State.OPEN

    private enum class State { OPEN, FINISHED, ABORTED }

    init {
        require(channels == 1 || channels == 2) { "channels harus 1 atau 2, bukan $channels" }
        try {
            val r = RandomAccessFile(tmp, "rw")
            raf = r
            out = r.channel
            val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            header.put(MAGIC).putInt(VERSION).putInt(channels).putInt(SAMPLE_RATE).putLong(0L).putLong(0L)
            header.flip()
            writeFully(header)
        } catch (e: Throwable) {
            abort()
            throw e
        }
    }

    /**
     * Menulis [count] frame dari awal [left] (dan [right] untuk stereo). [right] boleh `null` hanya untuk mono (diabaikan
     * bila diberikan).
     */
    fun write(left: FloatArray, right: FloatArray?, count: Int) {
        check(state == State.OPEN) { "Penulis sudah ${state.name.lowercase()}" }
        require(count >= 0 && count <= left.size) { "count $count di luar ukuran kiri ${left.size}" }
        if (channels == 2) {
            require(right != null) { "Cache stereo butuh kanal kanan" }
            require(count <= right.size) { "count $count di luar ukuran kanan ${right.size}" }
        }
        try {
            for (i in 0 until count) {
                if (staging.remaining() < channels * 4) flushStaging()
                staging.putFloat(left[i])
                if (channels == 2) staging.putFloat(right!![i])
            }
            frames += count
        } catch (e: Throwable) {
            abort()
            throw e
        }
    }

    /** Mengisi jumlah frame di header lalu memindahkan hasil ke tujuan. Panggilan kedua tidak berbuat apa-apa. */
    fun finish() {
        if (state == State.FINISHED) return
        check(state == State.OPEN) { "Penulis sudah dibatalkan" }
        try {
            flushStaging()
            val patch = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(frames)
            patch.flip()
            val ch = checkNotNull(out)
            var pos = FRAMES_OFFSET.toLong()
            while (patch.hasRemaining()) pos += ch.write(patch, pos)
            ch.force(false)
            closeFiles()
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            state = State.FINISHED
        } catch (e: Throwable) {
            abort()
            throw if (e is IOException) e else IOException("Tidak bisa menyimpan ${file.path}", e)
        }
    }

    /** Menghapus berkas sementara. Aman dipanggil berulang dan sesudah [finish] (tidak berbuat apa-apa). */
    fun abort() {
        if (state == State.FINISHED) return
        state = State.ABORTED
        closeFiles()
        tmp.delete()
    }

    override fun close() {
        if (state == State.OPEN) abort()
    }

    private fun flushStaging() {
        staging.flip()
        writeFully(staging)
        staging.clear()
    }

    private fun writeFully(buf: ByteBuffer) {
        val ch = checkNotNull(out)
        while (buf.hasRemaining()) ch.write(buf)
    }

    private fun closeFiles() {
        try {
            raf?.close()
        } catch (_: IOException) {
        }
        raf = null
        out = null
    }

    private companion object {
        val MAGIC = "FXPC".toByteArray(Charsets.US_ASCII)
        const val HEADER_BYTES = 32
        const val FRAMES_OFFSET = 16
        const val VERSION = 1
        const val SAMPLE_RATE = 48_000
        const val STAGING_BYTES = 1 shl 16
        val counter = AtomicLong()
    }
}
