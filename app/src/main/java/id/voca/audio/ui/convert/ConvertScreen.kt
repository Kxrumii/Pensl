package id.voca.audio.ui.convert

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.ui.common.rememberMicPermission
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.export.ExportPresetRow
import id.voca.audio.ui.export.ExportSettingsForm
import id.voca.audio.ui.export.ExportTextField
import id.voca.audio.ui.export.ExportViewModel
import kotlinx.coroutines.launch

private val SourceMimeTypes = arrayOf("audio/*", "video/*", "application/ogg")

/** Ubah format banyak berkas sekaligus, tanpa efek. */
@Composable
fun ConvertScreen(
    viewModel: ConvertViewModel,
    form: ExportViewModel,
    export: ExportState,
    batchReport: ExportState?,
    onCancel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val format by form.state.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    // Hanya dipakai untuk menawarkan izin notifikasi, supaya progres terlihat.
    val permissions = rememberMicPermission()
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            viewModel.add(
                uris.map { ConvertFile(it.toString(), context.documentName(it) ?: it.lastPathSegment.orEmpty()) },
            )
        }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.setFolder(uri.toString())
    }
    val folderName by produceState<String?>(null, state.folder) {
        value = state.folder?.let { context.documentName(it.toUri()) }
    }
    val running = export as? ExportState.Running
    // Berkas yang sudah tersimpan keluar dari daftar begitu laporannya ada; dialognya ditampilkan di luar layar ini.
    LaunchedEffect(batchReport) {
        when (batchReport) {
            is ExportState.Done -> viewModel.finished(batchReport.results)
            is ExportState.Cancelled -> viewModel.finished(batchReport.results)
            else -> Unit
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.convert_title), onBack = onBack)

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.convert_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(state.files, key = { it.uri }) { file ->
                FileRow(file.displayName, onRemove = { viewModel.remove(file.uri) })
            }
            item(key = "sources") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.limitHit) {
                        Text(
                            text = stringResource(R.string.convert_limit_fmt, ConvertViewModel.MAX_FILES),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    VocaOutlinedButton(onClick = { files.launch(SourceMimeTypes) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.convert_add))
                    }
                    VocaOutlinedButton(onClick = { folder.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.convert_folder_pick))
                    }
                    if (state.folder != null) {
                        Text(
                            text = folderName?.let { stringResource(R.string.convert_folder_fmt, it) }
                                ?: stringResource(R.string.convert_folder_chosen),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "format") {
                Column(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionLabel(stringResource(R.string.export_section_preset))
                    ExportPresetRow(format, form)
                    ExportSettingsForm(settings = format.settings, codecs = format.codecs, onChange = form::change) {
                        SectionLabel(stringResource(R.string.export_section_metadata))
                        ExportTextField(format.artist, form::setArtist, R.string.export_meta_artist)
                        ExportTextField(format.album, form::setAlbum, R.string.export_meta_album)
                        ExportTextField(
                            format.namePattern,
                            form::setPattern,
                            R.string.export_name_pattern,
                            R.string.export_name_tokens,
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (running != null && running.projectId == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(running.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(
                                R.string.convert_running_fmt,
                                running.index + 1,
                                running.count,
                                (running.progress * 100).toInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        LinearProgressIndicator({ running.progress }, Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    TextButton(onClick = onCancel, modifier = Modifier.padding(start = 8.dp)) {
                        Text(stringResource(R.string.library_cancel))
                    }
                }
            } else {
                if (running != null) {
                    Text(
                        text = stringResource(R.string.export_busy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                VocaButton(
                    onClick = {
                        permissions.ensureNotifications()
                        form.remember()
                        viewModel.start(format.settings, format.namePattern, format.artist, format.album)
                    },
                    enabled = state.canStart && format.ready && running == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.convert_action))
                }
            }
        }
    }
}

@Composable
private fun FileRow(name: String, onRemove: () -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRemove) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.convert_remove_desc_fmt, name),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
