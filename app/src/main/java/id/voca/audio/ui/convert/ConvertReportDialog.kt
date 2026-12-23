package id.voca.audio.ui.convert

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.text.asString

/** Laporan akhir antrean converter. Ditampilkan dari layar mana pun sampai ditutup. */
@Composable
fun ConvertReportDialog(report: ConvertReport, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(
                stringResource(
                    if (report.cancelled) R.string.convert_cancelled_title else R.string.convert_done_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (report.byTimeout) Text(stringResource(R.string.export_cancelled_timeout))
                Text(stringResource(R.string.convert_saved_fmt, report.saved))
                if (report.failed.isNotEmpty()) {
                    Text(
                        stringResource(R.string.convert_failed_fmt, report.failed.size),
                        color = MaterialTheme.colorScheme.error,
                    )
                    report.failed.forEach { result ->
                        Text(
                            stringResource(
                                R.string.convert_failure_fmt,
                                result.name,
                                result.failure?.asString().orEmpty(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.convert_close)) } },
    )
}
