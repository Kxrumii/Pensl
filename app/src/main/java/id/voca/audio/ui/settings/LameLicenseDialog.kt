package id.voca.audio.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R

internal const val LAME_VERSION = "3.100"

/** Sumber LAME yang dipakai, beserta konfigurasi dan aturan build-nya. Ikut diperbarui saat repo dipindah. */
private const val LAME_SOURCE_URL = "https://github.com/Kxrumii/VOCA/tree/v2/audio-editor/engine/src/main/cpp/third_party"

/** Pemberitahuan dan teks lisensi LGPL untuk encoder MP3. */
@Composable
fun LameLicenseDialog(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val uriHandler = LocalUriHandler.current
    val paragraphs = remember(resources) {
        resources.openRawResource(R.raw.lame_license).bufferedReader().use { it.readText() }
            .split(Regex("""\n\s*\n"""))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_lame_license)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(
                        text = stringResource(R.string.settings_lame_notice_fmt, LAME_VERSION, LAME_SOURCE_URL),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                item {
                    TextButton(onClick = { runCatching { uriHandler.openUri(LAME_SOURCE_URL) } }) {
                        Text(stringResource(R.string.settings_lame_source))
                    }
                }
                items(paragraphs) { paragraph ->
                    Text(text = paragraph, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) } },
    )
}
