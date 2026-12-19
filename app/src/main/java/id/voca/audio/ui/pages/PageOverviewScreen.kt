package id.voca.audio.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.voca.audio.R
import id.voca.audio.core.canvas.PagePresets
import id.voca.audio.ui.common.descriptionRes
import id.voca.audio.ui.common.nameRes
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.common.labelRes
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar

@Composable
fun PageOverviewScreen(
    projectId: Long,
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onOpenPage: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: PageOverviewViewModel = viewModel(
        key = "pages_$projectId",
        factory = PageOverviewViewModel.factory(projectId, container),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<PageRow?>(null) }
    var deleting by remember { mutableStateOf<PageRow?>(null) }
    // null = tertutup; -1 = tambah halaman baru; selain itu = id halaman kosong yang diberi preset.
    var presetTarget by remember { mutableStateOf<Long?>(null) }

    presetTarget?.let { target ->
        PresetPickerDialog(
            title = stringResource(if (target < 0) R.string.pages_preset_title else R.string.pages_preset_apply),
            hint = if (target < 0) null else stringResource(R.string.pages_preset_apply_hint),
            onDismiss = { presetTarget = null },
            onPick = { code ->
                if (target < 0) viewModel.addPageFromPreset(code) else viewModel.applyPreset(target, code)
                presetTarget = null
            },
        )
    }

    renaming?.let { row ->
        RenamePageDialog(
            initial = row.title,
            onDismiss = { renaming = null },
            onConfirm = {
                viewModel.rename(row.id, it)
                renaming = null
            },
        )
    }
    deleting?.let { row ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.pages_delete_title)) },
            text = { Text(stringResource(R.string.pages_delete_body, row.displayTitle())) },
            confirmButton = {
                VocaButton(onClick = {
                    viewModel.delete(row.id)
                    deleting = null
                }) { Text(stringResource(R.string.pages_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = stringResource(R.string.pages_title),
            onBack = onNavigateBack,
            actions = {
                IconButton(onClick = viewModel::addPage) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.pages_add),
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.project?.let { project ->
                item(key = "project_title") {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.pages, key = { it.id }, contentType = { "page" }) { row ->
                PageCard(
                    row = row,
                    canDelete = state.canDelete,
                    onOpen = onOpenPage?.let { open -> { open(row.id) } },
                    onRename = { renaming = row },
                    onMoveUp = { viewModel.move(row.id, -1) },
                    onMoveDown = { viewModel.move(row.id, 1) },
                    onDuplicate = { viewModel.duplicate(row.id) },
                    onDelete = { deleting = row },
                    onApplyPreset = { presetTarget = row.id },
                )
            }
            item {
                VocaOutlinedButton(onClick = { presetTarget = -1L }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pages_add_from_preset))
                }
            }
            item {
                VocaOutlinedButton(onClick = viewModel::addPage, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(stringResource(R.string.pages_add), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun PageRow.displayTitle(): String =
    title.ifBlank { stringResource(R.string.pages_default_title_fmt, number) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageCard(
    row: PageRow,
    canDelete: Boolean,
    onOpen: (() -> Unit)?,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onApplyPreset: () -> Unit,
) {
    VocaPanel(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = row.displayTitle(), style = MaterialTheme.typography.titleMedium)
            if (row.tools.isEmpty()) {
                Text(
                    text = stringResource(R.string.pages_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VocaOutlinedButton(onClick = onApplyPreset) { Text(stringResource(R.string.pages_preset_apply)) }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    row.tools.forEach { type ->
                        AssistChip(onClick = {}, enabled = false, label = { Text(stringResource(type.labelRes())) })
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onMoveUp, enabled = !row.isFirst, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.pages_move_up)) }
                TextButton(onClick = onMoveDown, enabled = !row.isLast, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.pages_move_down)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpen != null) {
                    VocaButton(onClick = onOpen) { Text(stringResource(R.string.pages_open)) }
                }
                VocaOutlinedButton(onClick = onRename) { Text(stringResource(R.string.pages_rename)) }
                VocaOutlinedButton(onClick = onDuplicate) { Text(stringResource(R.string.pages_duplicate)) }
                VocaOutlinedButton(onClick = onDelete, enabled = canDelete) { Text(stringResource(R.string.pages_delete)) }
            }
        }
    }
}

@Composable
private fun RenamePageDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pages_rename_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                label = { Text(stringResource(R.string.pages_rename_label)) },
                supportingText = { Text(stringResource(R.string.pages_rename_hint)) },
                singleLine = true,
            )
        },
        confirmButton = { VocaButton(onClick = { onConfirm(text) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Pilihan preset untuk halaman baru. Bila [onPickBlank] diberikan, ada pilihan "Page kosong" di paling atas. */
@Composable
internal fun PresetPickerDialog(
    title: String,
    hint: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onPickBlank: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                hint?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                onPickBlank?.let { pickBlank ->
                    VocaPanel(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = pickBlank,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(text = stringResource(R.string.pages_blank_title), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = stringResource(R.string.pages_blank_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                PagePresets.all.forEach { preset ->
                    VocaPanel(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onPick(preset.code) },
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(text = stringResource(preset.nameRes()), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = stringResource(preset.descriptionRes()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
