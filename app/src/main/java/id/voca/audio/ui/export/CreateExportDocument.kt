package id.voca.audio.ui.export

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

data class NewDocument(val fileName: String, val mimeType: String)

/** Seperti `CreateDocument` bawaan, tetapi jenis berkasnya ditentukan saat dibuka, bukan saat didaftarkan. */
class CreateExportDocument : ActivityResultContract<NewDocument, Uri?>() {
    override fun createIntent(context: Context, input: NewDocument): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mimeType)
            .putExtra(Intent.EXTRA_TITLE, input.fileName)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}
