package id.voca.audio.ui.project

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.audio.export.FileNamePattern
import id.voca.audio.core.audio.export.JobSource
import id.voca.audio.core.audio.export.JobTarget
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.rememberMicPermission
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.export.CreateExportDocument
import id.voca.audio.ui.export.ExportFormState
import id.voca.audio.ui.export.ExportSettingsForm
import id.voca.audio.ui.export.ExportViewModel
import id.voca.audio.ui.export.NewDocument
import java.time.LocalDate

/** Tombol ekspor, lembar pilihannya, dan keadaan ekspor yang sedang atau baru saja berjalan untuk project ini. */
@Composable
fun ExportSection(
    projectId: Long,
    projectTitle: String,
    presetName: String,
    form: ExportViewModel,
    export: ExportState,
    enabled: Boolean,
    onExport: (ExportJob) -> Unit,
    onCancel: () -> Unit,
    onSeen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val state by form.state.collectAsStateWithLifecycle()
    // Hanya dipakai untuk menawarkan izin notifikasi, supaya progres ekspor terlihat.
    val permissions = rememberMicPermission()
    val title = state.title ?: projectTitle
    val fileName = FileNamePattern.apply(state.namePattern, title, presetName, LocalDate.now()) +
        "." + state.settings.codec.extension
    val picker = rememberLauncherForActivityResult(CreateExportDocument()) { uri ->
        if (uri != null) {
            onExport(
                ExportJob(
                    JobSource.Project(projectId),
                    state.settings,
                    JobTarget.Document(uri.toString()),
                    AudioMetadata(title, state.artist, state.album),
                ),
            )
        }
    }
    val running = export as? ExportState.Running
    val done = (export as? ExportState.Done)?.results?.singleOrNull { it.projectId == projectId }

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
            done != null -> Result(
                done.failure?.asString() ?: stringResource(R.string.export_done),
                error = done.failure != null,
                onSeen,
            )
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
            enabled = enabled && running == null && state.ready,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Text(stringResource(R.string.export_action))
        }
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
                picker.launch(NewDocument(fileName, state.settings.codec.mimeType))
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.export_title), style = MaterialTheme.typography.titleLarge)

            SectionLabel(stringResource(R.string.export_section_preset))
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.presets.forEach { preset ->
                    FilterChip(
                        selected = preset.settings == state.settings,
                        onClick = { form.applyPreset(preset) },
                        label = { Text(preset.builtin?.let { stringResource(it.nameRes) } ?: preset.name) },
                    )
                }
            }
            state.presets.firstOrNull { it.builtin == null && it.settings == state.settings }?.let { preset ->
                TextButton(onClick = { form.deletePreset(preset.name) }) {
                    Text(stringResource(R.string.export_delete_preset_fmt, preset.name))
                }
            }

            ExportSettingsForm(settings = state.settings, codecs = state.codecs, onChange = form::change) {
                SectionLabel(stringResource(R.string.export_section_metadata))
                Field(title, form::setTitle, R.string.export_meta_title)
                Field(state.artist, form::setArtist, R.string.export_meta_artist)
                Field(state.album, form::setAlbum, R.string.export_meta_album)
                Field(state.namePattern, form::setPattern, R.string.export_name_pattern, R.string.export_name_tokens)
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

    if (naming) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(R.string.export_save_preset)) },
            text = { Field(name, { name = it }, R.string.export_preset_name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        form.savePreset(name)
                        naming = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text(stringResource(R.string.export_save_preset)) }
            },
            dismissButton = {
                TextButton(onClick = { naming = false }) { Text(stringResource(R.string.library_cancel)) }
            },
        )
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: Int, hint: Int? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(stringResource(it)) } },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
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
