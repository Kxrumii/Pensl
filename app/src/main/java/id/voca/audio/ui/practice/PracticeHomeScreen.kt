package id.voca.audio.ui.practice

import androidx.compose.ui.platform.LocalContext
import id.voca.audio.ui.common.labelRes
import id.voca.audio.ui.common.displayDescription
import id.voca.audio.ui.common.displayName
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.data.local.PracticePresetEntity
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.core.data.repository.PracticePresetRepository
import id.voca.audio.core.data.repository.ProjectRepository
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeHomeScreen(
    presetRepository: PracticePresetRepository,
    projectRepository: ProjectRepository,
    onCreateProject: () -> Unit,
    onEditProject: (Long) -> Unit,
    onStartPractice: (Long) -> Unit,
    onOpenPages: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val presets by presetRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val projects by projectRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val presetNameById = remember(presets) { presets.associate { it.id to it.displayName(context) } }
    val scope = rememberCoroutineScope()

    var showCreatePresetDialog by remember { mutableStateOf(false) }
    var pendingDeletePreset by remember { mutableStateOf<PracticePresetEntity?>(null) }

    if (showCreatePresetDialog) {
        CreateCustomPresetDialog(
            onDismiss = { showCreatePresetDialog = false },
            onSave = { name, desc, targetSec, timer, text, reference, record ->
                showCreatePresetDialog = false
                scope.launch {
                    presetRepository.saveCustomPreset(
                        name = name,
                        description = desc,
                        enableTimer = timer,
                        enableText = text,
                        enableReference = reference,
                        enableRecordWhilePractice = record,
                        defaultTargetDurationSec = targetSec,
                    )
                }
            },
        )
    }

    pendingDeletePreset?.let { preset ->
        AlertDialog(
            onDismissRequest = { pendingDeletePreset = null },
            title = { Text(text = stringResource(R.string.practice_preset_delete_title)) },
            text = { Text(text = stringResource(R.string.practice_preset_delete_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeletePreset = null
                        scope.launch { presetRepository.deleteCustomPreset(preset.id) }
                    },
                ) {
                    Text(text = stringResource(R.string.history_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePreset = null }) {
                    Text(text = stringResource(R.string.models_dialog_cancel))
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.practice_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.practice_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onCreateProject) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.practice_create_project),
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    OutlinedButton(onClick = { showCreatePresetDialog = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.practice_create_preset),
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.practice_presets_section),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        items(presets, key = { "preset_${it.id}" }) { preset ->
            PresetCard(
                preset = preset,
                onDeleteCustom = { pendingDeletePreset = preset },
            )
        }

        item {
            Text(
                text = stringResource(R.string.practice_projects_section),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (projects.isEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.practice_projects_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(projects, key = { "project_${it.id}" }) { project ->
                ProjectCard(
                    project = project,
                    presetName = project.presetId?.let { presetNameById[it] },
                    onStartPractice = { onStartPractice(project.id) },
                    onEditProject = { onEditProject(project.id) },
                    onOpenPages = { onOpenPages(project.id) },
                )
            }
        }
    }
}

@Composable
private fun CreateCustomPresetDialog(
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        targetSec: Int,
        enableTimer: Boolean,
        enableText: Boolean,
        enableReference: Boolean,
        enableRecord: Boolean,
    ) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var targetSecText by remember { mutableStateOf("180") }
    var enableTimer by remember { mutableStateOf(true) }
    var enableText by remember { mutableStateOf(true) }
    var enableReference by remember { mutableStateOf(true) }
    var enableRecord by remember { mutableStateOf(true) }

    val parsedTarget = targetSecText.toIntOrNull()?.coerceAtLeast(10) ?: 180

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.practice_preset_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.practice_preset_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.practice_preset_desc_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = targetSecText,
                    onValueChange = { targetSecText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.practice_preset_target_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PresetToggleRow(stringResource(R.string.preset_toggle_timer), enableTimer) { enableTimer = it }
                PresetToggleRow(stringResource(R.string.preset_toggle_text), enableText) { enableText = it }
                PresetToggleRow(stringResource(R.string.preset_toggle_reference), enableReference) { enableReference = it }
                PresetToggleRow(stringResource(R.string.preset_toggle_record), enableRecord) { enableRecord = it }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        name,
                        description,
                        parsedTarget,
                        enableTimer,
                        enableText,
                        enableReference,
                        enableRecord,
                    )
                },
            ) {
                Text(text = stringResource(R.string.practice_preset_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.models_dialog_cancel))
            }
        },
    )
}

@Composable
private fun PresetToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetCard(
    preset: PracticePresetEntity,
    onDeleteCustom: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = preset.displayName(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(
                                if (preset.isBuiltIn) {
                                    R.string.practice_preset_builtin
                                } else {
                                    R.string.practice_preset_custom
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (!preset.isBuiltIn) {
                        IconButton(onClick = onDeleteCustom) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.models_action_delete),
                            )
                        }
                    }
                }
            }

            if (preset.displayDescription().isNotBlank()) {
                Text(
                    text = preset.displayDescription(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (preset.enableTimer) {
                    ModuleChip(label = stringResource(R.string.chip_timer_fmt, formatDurationSec(preset.defaultTargetDurationSec)))
                }
                if (preset.enableText) {
                    ModuleChip(label = stringResource(R.string.chip_text))
                }
                if (preset.enableReference) {
                    ModuleChip(label = stringResource(R.string.chip_reference))
                }
                if (preset.enableRecordWhilePractice) {
                    ModuleChip(label = stringResource(R.string.chip_record_48k))
                }
            }
        }
    }
}

@Composable
private fun ModuleChip(label: String) {
    AssistChip(
        onClick = {},
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
            )
        },
    )
}

@Composable
private fun ProjectCard(
    project: ProjectEntity,
    presetName: String?,
    onStartPractice: () -> Unit,
    onEditProject: () -> Unit,
    onOpenPages: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val meta = buildList {
                        presetName?.let { add(it) }
                        add(stringResource(R.string.project_target_fmt, formatDurationSec(project.targetDurationSec)))
                        val refType = runCatching { ReferenceType.valueOf(project.referenceType) }
                            .getOrDefault(ReferenceType.NONE)
                        if (refType != ReferenceType.NONE) {
                            add(stringResource(R.string.project_ref_fmt, stringResource(refType.labelRes())))
                        }
                    }.joinToString(separator = " · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                IconButton(onClick = onEditProject) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.practice_edit_project),
                    )
                }
            }

            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStartPractice) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.practice_start_session),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                OutlinedButton(onClick = onOpenPages) {
                    Text(text = stringResource(R.string.pages_open_cta))
                }
            }
        }
    }
}

private fun formatDurationSec(totalSec: Int): String {
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
