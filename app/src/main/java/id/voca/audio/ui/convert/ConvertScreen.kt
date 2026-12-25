package id.voca.audio.ui.convert

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.res.pluralStringResource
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
import id.voca.audio.ui.components.rememberContainerDpSize
import id.voca.audio.ui.export.ExportPresetRow
import id.voca.audio.ui.export.ExportSettingsForm
import id.voca.audio.ui.export.ExportTextField
import id.voca.audio.ui.export.ExportViewModel
import kotlinx.coroutines.launch

private val SourceMimeTypes = arrayOf("audio/*", "video/*", "application/ogg")

/** Ubah format banyak berkas sekaligus, tanpa efek. */
@OptIn(ExperimentalLayoutApi::class)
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
                uris.distinct().map {
                    val name = if (it.toString().length <= ConvertViewModel.MAX_URI_LENGTH) context.documentName(it) else null
                    ConvertFile(it.toString(), name ?: it.lastPathSegment.orEmpty())
                },
            )
            val selected = viewModel.state.value.files.map { it.uri }.toSet()
            uris.distinct().filter { it.toString() in selected }.forEach {
                context.keepDocumentAccess(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.setFolder(uri.toString())
            if (viewModel.state.value.folder != null) {
                context.keepDocumentAccess(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
        }
    }
    LaunchedEffect(viewModel) {
        val restored = viewModel.state.value
        val readable = restored.filesNeedingAccess.filter { context.canReadDocument(it.toUri()) }.toSet()
        val writable = restored.folder?.takeIf { restored.folderNeedsAccess && context.canWriteFolder(it.toUri()) }
        if (readable.isNotEmpty() || writable != null) viewModel.checkRestoredAccess(readable, writable)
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

    val sourceListState = rememberLazyListState()
    val formListState = rememberLazyListState()
    val sourceItems: LazyListScope.() -> Unit = {
        item(key = "intro") {
            Text(
                text = stringResource(R.string.convert_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item(key = "sources") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(stringResource(R.string.convert_step_files))
                if (state.files.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.convert_files_count_fmt, state.files.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.files.size > 1) {
                            TextButton(
                                onClick = viewModel::clearFiles,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(stringResource(R.string.convert_clear_all))
                            }
                        }
                    }
                }
                if (state.rejectedFiles > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.share_rejected_count, state.rejectedFiles, state.rejectedFiles),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                VocaOutlinedButton(onClick = { files.launch(SourceMimeTypes) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.convert_add))
                }
                if (state.filesNeedingAccess.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.convert_source_reselect),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        items(state.files, key = { it.uri }) { file ->
            FileRow(
                file.displayName,
                needsAccess = file.uri in state.filesNeedingAccess,
                onRemove = { viewModel.remove(file.uri) },
            )
        }
    }
    val formatItems: LazyListScope.() -> Unit = {
        item(key = "format") {
            Column(
                modifier = Modifier.padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel(stringResource(R.string.convert_step_format))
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
                        hint = R.string.export_name_tokens,
                    )
                }
                SectionLabel(stringResource(R.string.convert_step_folder))
                VocaOutlinedButton(onClick = { folder.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.convert_folder_pick))
                }
                if (state.folderNeedsAccess) {
                    Text(
                        text = stringResource(R.string.convert_folder_reselect),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (state.folder != null) {
                    Text(
                        text = folderName?.let { stringResource(R.string.convert_folder_fmt, it) }
                            ?: stringResource(R.string.convert_folder_chosen),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.convert_title), onBack = onBack)

        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val sideBySide = maxWidth >= 640.dp && (maxHeight < 480.dp || maxWidth >= 800.dp)
            if (sideBySide) {
                Row(
                    modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        state = sourceListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = sourceItems,
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1.25f),
                        state = formListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = formatItems,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 20.dp),
                    state = sourceListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sourceItems()
                    formatItems()
                }
            }
        }

        val imeOpenInShortLandscape = WindowInsets.isImeVisible && rememberContainerDpSize().height < 500.dp
        if (!imeOpenInShortLandscape) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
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
}

@Composable
private fun FileRow(name: String, needsAccess: Boolean, onRemove: () -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (needsAccess) {
                    Text(
                        text = stringResource(R.string.convert_access_lost),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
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
