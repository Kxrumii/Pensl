package id.voca.audio.ui.project

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.VerticalDivider
import id.voca.audio.ui.components.CompactInputDialog
import id.voca.audio.ui.components.rememberContainerDpSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.export.AudioMetadata
import id.voca.audio.core.audio.export.BitDepth
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.audio.export.FileNamePattern
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.rememberMicPermission
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.export.CreateExportDocument
import id.voca.audio.ui.export.ExportFormState
import id.voca.audio.ui.export.ExportPresetRow
import id.voca.audio.ui.export.ExportSettingsForm
import id.voca.audio.ui.export.ExportTextField
import id.voca.audio.ui.export.ExportViewModel
import id.voca.audio.ui.export.NewDocument
import id.voca.audio.ui.export.PendingExport
import java.time.LocalDate

/** Tombol ekspor, lembar pilihannya, dan keadaan ekspor yang sedang atau baru saja berjalan untuk project ini. */
@Composable
fun ExportProgressBanner(
    projectId: Long,
    export: ExportState,
    onCancel: () -> Unit,
    onSeen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = export as? ExportState.Running
    val done = (export as? ExportState.Done)?.results?.singleOrNull { it.projectId == projectId }
    Column(modifier = modifier.fillMaxWidth()) {
        when {
            running != null && running.projectId == projectId -> Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.export_running_fmt, (running.progress * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator({ running.progress }, Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                TextButton(onClick = onCancel, modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
            done != null -> Result(
                done.failure?.asString() ?: stringResource(R.string.export_done),
                error = done.failure != null,
                onSeen,
            )
            export is ExportState.Cancelled && export.byTimeout && !export.external ->
                Result(stringResource(R.string.export_cancelled_timeout), error = true, onSeen)
        }
        if (running != null && running.projectId != projectId) {
            Text(
                text = stringResource(R.string.export_busy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun rememberExportController(
    projectId: Long,
    projectTitle: String,
    snapshot: String?,
    presetName: String,
    form: ExportViewModel,
    onExport: (ExportJob) -> Unit,
): () -> Unit {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val state by form.state.collectAsStateWithLifecycle()
    val permissions = rememberMicPermission()
    val title = state.title ?: projectTitle
    val fileName = FileNamePattern.apply(state.namePattern, title, presetName, LocalDate.now()) +
        "." + state.settings.codec.extension
    var pending by rememberSaveable(stateSaver = PendingExport.Saver) { mutableStateOf<PendingExport?>(null) }
    val picker = rememberLauncherForActivityResult(CreateExportDocument()) { uri ->
        val chosen = pending
        pending = null
        if (uri != null && chosen != null) onExport(chosen.job(projectId, uri.toString()))
    }

    if (choosing) {
        ExportSheet(
            state = state,
            form = form,
            title = title,
            fileName = fileName,
            onDismiss = { choosing = false },
            onConfirm = {
                choosing = false
                form.remember()
                pending = PendingExport(state.settings, AudioMetadata(title, state.artist, state.album), snapshot)
                picker.launch(NewDocument(fileName, state.settings.codec.mimeType))
            },
        )
    }

    return {
        permissions.ensureNotifications()
        choosing = true
    }
}

@Composable
fun ExportSection(
    projectId: Long,
    projectTitle: String,
    snapshot: String?,
    presetName: String,
    form: ExportViewModel,
    export: ExportState,
    enabled: Boolean,
    onExport: (ExportJob) -> Unit,
    onCancel: () -> Unit,
    onSeen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openExport = rememberExportController(projectId, projectTitle, snapshot, presetName, form, onExport)
    val state by form.state.collectAsStateWithLifecycle()
    val running = export as? ExportState.Running
    Column(modifier = modifier.fillMaxWidth()) {
        ExportProgressBanner(projectId, export, onCancel, onSeen)
        VocaButton(
            onClick = openExport,
            enabled = enabled && running == null && state.ready,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
        ) {
            Text(stringResource(R.string.export_action))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(
    state: ExportFormState,
    form: ExportViewModel,
    title: String,
    fileName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    val containerSize = rememberContainerDpSize()
    val compactLandscape = containerSize.width >= 560.dp && containerSize.height < 500.dp
    val settings = state.settings
    val rate = settings.sampleRateHz.takeIf { it > 0 } ?: 48_000
    val channels = stringResource(if (settings.mono) R.string.export_mono else R.string.export_stereo)
    val quality = when (settings.codec) {
        ExportCodec.FLAC -> stringResource(R.string.export_bits_16)
        ExportCodec.WAV -> stringResource(
            when (settings.bitDepth) {
                BitDepth.FLOAT32 -> R.string.export_bits_float
                BitDepth.PCM24 -> R.string.export_bits_24
                BitDepth.PCM16 -> R.string.export_bits_16
            },
        )
        else -> settings.vbrQuality?.let { "VBR V$it" } ?: "${settings.bitrateKbps} kbps"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = if (compactLandscape) null else { { BottomSheetDefaults.DragHandle() } },
    ) {
        if (compactLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .heightIn(max = (containerSize.height - 24.dp).coerceAtLeast(160.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.44f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.export_title), style = MaterialTheme.typography.titleMedium)
                    Text("${settings.codec.name} · $rate Hz · $channels · $quality", style = MaterialTheme.typography.titleSmall)
                    SectionLabel(stringResource(R.string.export_section_preset))
                    ExportPresetRow(state, form)
                    Text(
                        text = stringResource(R.string.export_name_preview_fmt, fileName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    VocaButton(onClick = onConfirm, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.export_action))
                    }
                    VocaOutlinedButton(onClick = { naming = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.export_save_preset))
                    }
                }
                VerticalDivider()
                Column(
                    modifier = Modifier
                        .weight(0.56f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.editor_export_result), style = MaterialTheme.typography.bodySmall)
                    if (settings.codec == ExportCodec.FLAC || settings.codec == ExportCodec.WAV && settings.bitDepth == BitDepth.PCM16) {
                        Text(stringResource(R.string.editor_dither), style = MaterialTheme.typography.bodySmall)
                    }
                    ExportSettingsForm(
                        settings = state.settings,
                        codecs = state.codecs,
                        onChange = form::change,
                        showSourceChannel = false,
                    ) {
                        SectionLabel(stringResource(R.string.export_section_metadata))
                        ExportTextField(title, form::setTitle, R.string.export_meta_title)
                        ExportTextField(state.artist, form::setArtist, R.string.export_meta_artist)
                        ExportTextField(state.album, form::setAlbum, R.string.export_meta_album)
                        ExportTextField(state.namePattern, form::setPattern, R.string.export_name_pattern, hint = R.string.export_name_tokens)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.export_title), style = MaterialTheme.typography.titleLarge)
                Text("${settings.codec.name} · $rate Hz · $channels · $quality", style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.editor_export_result), style = MaterialTheme.typography.bodySmall)
                if (settings.codec == ExportCodec.FLAC || settings.codec == ExportCodec.WAV && settings.bitDepth == BitDepth.PCM16) {
                    Text(stringResource(R.string.editor_dither), style = MaterialTheme.typography.bodySmall)
                }
                SectionLabel(stringResource(R.string.export_section_preset))
                ExportPresetRow(state, form)

                ExportSettingsForm(
                    settings = state.settings,
                    codecs = state.codecs,
                    onChange = form::change,
                    showSourceChannel = false,
                ) {
                    SectionLabel(stringResource(R.string.export_section_metadata))
                    ExportTextField(title, form::setTitle, R.string.export_meta_title)
                    ExportTextField(state.artist, form::setArtist, R.string.export_meta_artist)
                    ExportTextField(state.album, form::setAlbum, R.string.export_meta_album)
                    ExportTextField(state.namePattern, form::setPattern, R.string.export_name_pattern, hint = R.string.export_name_tokens)
                }

                Text(
                    text = stringResource(R.string.export_name_preview_fmt, fileName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VocaButton(onClick = onConfirm, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.export_action))
                }
                VocaOutlinedButton(onClick = { naming = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.export_save_preset))
                }
            }
        }
    }

    if (naming) {
        var name by rememberSaveable { mutableStateOf("") }
        CompactInputDialog(
            title = stringResource(R.string.export_save_preset),
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.export_preset_name),
            confirmLabel = stringResource(R.string.export_save_preset),
            dismissLabel = stringResource(R.string.library_cancel),
            confirmEnabled = name.isNotBlank(),
            onConfirm = {
                form.savePreset(name)
                naming = false
            },
            onDismiss = { naming = false },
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
