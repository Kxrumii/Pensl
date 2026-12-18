package id.voca.audio.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.common.labelRes

@OptIn(ExperimentalMaterial3Api::class)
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
                Button(onClick = {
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
        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                Column {
                    Text(stringResource(R.string.pages_title))
                    state.project?.let {
                        Text(
                            text = it.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.studio_back_desc),
                    )
                }
            },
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
            items(state.pages, key = { it.id }) { row ->
                PageCard(
                    row = row,
                    canDelete = state.canDelete,
                    onOpen = onOpenPage?.let { open -> { open(row.id) } },
                    onRename = { renaming = row },
                    onMoveUp = { viewModel.move(row.id, -1) },
                    onMoveDown = { viewModel.move(row.id, 1) },
                    onDuplicate = { viewModel.duplicate(row.id) },
                    onDelete = { deleting = row },
                )
            }
            item {
                OutlinedButton(onClick = viewModel::addPage, modifier = Modifier.fillMaxWidth()) {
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
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = row.displayTitle(), style = MaterialTheme.typography.titleMedium)
            if (row.tools.isEmpty()) {
                Text(
                    text = stringResource(R.string.pages_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                TextButton(onClick = onMoveUp, enabled = !row.isFirst) { Text(stringResource(R.string.pages_move_up)) }
                TextButton(onClick = onMoveDown, enabled = !row.isLast) { Text(stringResource(R.string.pages_move_down)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onOpen != null) {
                    Button(onClick = onOpen) { Text(stringResource(R.string.pages_open)) }
                }
                OutlinedButton(onClick = onRename) { Text(stringResource(R.string.pages_rename)) }
                OutlinedButton(onClick = onDuplicate) { Text(stringResource(R.string.pages_duplicate)) }
                OutlinedButton(onClick = onDelete, enabled = canDelete) { Text(stringResource(R.string.pages_delete)) }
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
        confirmButton = { Button(onClick = { onConfirm(text) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
