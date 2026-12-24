package id.voca.audio.ui.convert

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Nama tampilan dokumen atau folder pilihan pengguna, `null` bila penyedianya tidak memberi. */
internal suspend fun Context.documentName(uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val document = if (DocumentsContract.isTreeUri(uri)) {
            DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
        } else {
            uri
        }
        contentResolver.query(document, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()
}

/** Beberapa penyedia hanya memberi izin sementara. Pilihan saat ini masih bisa dipakai. */
internal fun Context.keepDocumentAccess(uri: Uri, flags: Int) {
    try {
        contentResolver.takePersistableUriPermission(uri, flags)
    } catch (_: SecurityException) {
        // Penyedia tidak memberikan izin yang bisa disimpan.
    }
}

internal suspend fun Context.canReadDocument(uri: Uri): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)
}

internal suspend fun Context.canWriteFolder(tree: Uri): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val permission = checkUriPermission(tree, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if (permission != PackageManager.PERMISSION_GRANTED) return@runCatching false
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_FLAGS)
        contentResolver.query(folder, columns, null, null, null)?.use {
            it.moveToFirst() && (it.getInt(0) and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0)
        } ?: false
    }.getOrDefault(false)
}
