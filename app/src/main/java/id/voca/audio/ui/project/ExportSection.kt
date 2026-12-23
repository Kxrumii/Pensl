package id.voca.audio.ui.project

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.export.ExportFormat
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.rememberMicPermission
import id.voca.audio.ui.components.VocaButton

/** Tombol ekspor, pilihan format, dan keadaan ekspor yang sedang atau baru saja berjalan untuk project ini. */
@Composable
fun ExportSection(
    projectId: Long,
    fileName: String,
    export: ExportState,
    enabled: Boolean,
    onExport: (ExportFormat, Uri) -> Unit,
    onCancel: () -> Unit,
    onSeen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    // Hanya dipakai untuk menawarkan izin notifikasi, supaya progres ekspor terlihat.
    val permissions = rememberMicPermission()
    val wav = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.WAV16.mimeType)) {
        if (it != null) onExport(ExportFormat.WAV16, it)
    }
    val m4a = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.M4A.mimeType)) {
        if (it != null) onExport(ExportFormat.M4A, it)
    }
    val running = export as? ExportState.Running
    val safeName = fileName.replace(Regex("""[\\/:*?"<>|]"""), "_").take(80).ifBlank { "audio" }

    Column(modifier = modifier.fillMaxWidth()) {
        when {
            running != null && running.projectId == projectId -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.export_running_fmt, (running.progress * 100).toInt()))
                    LinearProgressIndicator({ running.progress }, Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                TextButton(onClick = onCancel, modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
            export is ExportState.Done && export.projectId == projectId ->
                Result(stringResource(R.string.export_done), error = false, onSeen)
            export is ExportState.Failed && export.projectId == projectId ->
                Result(export.reason.asString(), error = true, onSeen)
            export is ExportState.Cancelled && export.byTimeout ->
                Result(stringResource(R.string.export_cancelled_timeout), error = true, onSeen)
        }
        if (running != null && running.projectId != projectId) {
            Text(
                text = stringResource(R.string.export_busy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        VocaButton(
            onClick = {
                permissions.ensureNotifications()
                choosing = true
            },
            enabled = enabled && running == null,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Text(stringResource(R.string.export_action))
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.export_title)) },
            text = {
                Column {
                    TextButton(onClick = { choosing = false; wav.launch("$safeName.wav") }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.export_format_wav))
                    }
                    TextButton(onClick = { choosing = false; m4a.launch("$safeName.m4a") }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.export_format_m4a))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.library_cancel)) }
            },
        )
    }
}

@Composable
private fun Result(message: String, error: Boolean, onSeen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSeen) { Text(stringResource(R.string.library_dismiss)) }
    }
}
