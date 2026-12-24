package id.voca.audio.ui.share

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import id.voca.audio.R

/** Menanyakan berkas dari menu Bagikan mau diapakan. Kembali atau ketuk di luar berarti batal. */
@Composable
fun ShareDialog(count: Int, onEffects: () -> Unit, onConvert: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_title)) },
        text = { Text(stringResource(R.string.share_body_fmt, count) + "\n" + stringResource(R.string.editor_share_note)) },
        confirmButton = { TextButton(onClick = onEffects) { Text(stringResource(R.string.share_effects)) } },
        dismissButton = { TextButton(onClick = onConvert) { Text(stringResource(R.string.share_convert)) } },
    )
}
