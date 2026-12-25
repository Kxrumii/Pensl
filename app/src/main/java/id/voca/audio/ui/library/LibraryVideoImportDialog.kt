package id.voca.audio.ui.library

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import id.voca.audio.R
import id.voca.audio.ui.models.formatBytes

@Composable
internal fun LibraryVideoImportDialog(prompt: VideoImportPrompt?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    if (prompt == null) return
    val name = prompt.displayName ?: stringResource(R.string.import_video_unnamed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_video_title)) },
        text = { Text(stringResource(R.string.import_video_body, name, formatBytes(prompt.sizeBytes))) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.import_video_keep)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) }
        },
    )
}
