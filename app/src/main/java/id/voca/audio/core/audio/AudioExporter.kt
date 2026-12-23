package id.voca.audio.core.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import id.voca.audio.core.audio.export.ExportTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/**
 * Penulisan hasil ekspor ke dokumen atau folder pilihan pengguna lewat Storage Access Framework.
 */
class AudioExporter(private val context: Context) : ExportTarget {

    override suspend fun write(file: File, uri: String, onOpened: () -> Unit) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(Uri.parse(uri), "wt")
            ?: throw IOException("Tidak bisa membuka dokumen tujuan")
        onOpened()
        output.use { out ->
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
        }
    }

    override fun create(treeUri: String, fileName: String, mimeType: String): String {
        val tree = Uri.parse(treeUri)
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return DocumentsContract.createDocument(context.contentResolver, folder, mimeType, fileName)?.toString()
            ?: throw IOException("Tidak bisa membuat berkas di folder tujuan")
    }

    /** Ukuran yang tidak diketahui dianggap tidak kosong, supaya berkas lama tidak terhapus. */
    override fun isEmpty(uri: String): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { it.statSize == 0L } ?: false
    }.getOrDefault(false)

    override fun delete(uri: String) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(uri)) }
    }
}
