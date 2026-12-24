package id.voca.audio.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedCard
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.data.ProjectItem
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.dateTimeText
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.PenslStickman
import id.voca.audio.ui.components.RecordButton
import id.voca.audio.ui.components.StickmanPose
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.export.CreateExportDocument
import id.voca.audio.ui.theme.SketchDivider
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.ui.theme.sketchBorder

private val ImportMimeTypes = arrayOf("audio/*", "video/*", "application/ogg")

/** Layar awal: daftar project, rekam, dan impor. */
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onImport: (Uri) -> Unit,
    onSample: () -> Unit,
    onOpenProject: (Long) -> Unit,
    onRecord: () -> Unit,
    onOpenConverter: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenImported: (Long) -> Unit = onOpenProject,
    onOpenSample: (Long) -> Unit = onOpenProject,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri)
    }
    // Project yang salinan aslinya sedang dipilihkan tujuannya.
    var savingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val saver = rememberLauncherForActivityResult(CreateExportDocument()) { uri ->
        val id = savingId
        savingId = null
        if (uri != null && id != null) viewModel.saveOriginal(id, uri.toString())
    }
    LaunchedEffect(state.openProjectId, state.openIsSample) {
        state.openProjectId?.let { id ->
            val fromSample = state.openIsSample
            viewModel.projectOpened()
            if (fromSample) onOpenSample(id) else onOpenImported(id)
        }
    }
    KeepScreenOn(enabled = state.importProgress != null || state.savingOriginals > 0)
    // LazyColumn menahan posisi pada item teratas yang lama, jadi project baru tersembunyi di atasnya.
    val listState = rememberLazyListState()
    LaunchedEffect(state.revealNewest) {
        if (state.revealNewest) {
            listState.scrollToItem(0)
            viewModel.newestRevealed()
        }
    }

    val header: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.settings_open_desc),
                )
            }
        }
    }
    val converterCard: @Composable () -> Unit = {
        VocaPanel(
            onClick = onOpenConverter,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            seed = 19,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_convert),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_converter_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.home_converter_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val searchField: @Composable () -> Unit = {
        if (state.total > 0) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.library_search)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(
                                painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.library_search_clear),
                            )
                        }
                    }
                },
            )
        }
    }
    val projectList: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.loading -> Unit
                state.total == 0 -> Column(
                    Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PenslStickman(
                        pose = StickmanPose.GROOVING,
                        modifier = Modifier.size(144.dp),
                    )
                    Text(stringResource(R.string.library_empty), style = MaterialTheme.typography.titleLarge)
                    SketchDivider(modifier = Modifier.widthIn(max = 120.dp), color = MaterialTheme.colorScheme.outline, seed = 55)
                    Text(stringResource(R.string.editor_demo_hint), style = MaterialTheme.typography.bodyMedium)
                    VocaOutlinedButton(onClick = onSample, enabled = state.importProgress == null) {
                        Text(stringResource(R.string.editor_demo))
                    }
                }
                state.visible.isEmpty() -> EmptyText(stringResource(R.string.library_no_match))
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(state.visible, key = { it.id }) { item ->
                        ProjectRow(
                            item = item,
                            title = viewModel.titleOf(item),
                            onOpen = { onOpenProject(item.id) },
                            onRename = { viewModel.startRename(item) },
                            onDuplicate = { viewModel.duplicate(item.id) },
                            onDelete = { viewModel.askDelete(item) },
                            onSaveOriginal = {
                                savingId = item.id
                                saver.launch(viewModel.originalDocument(item))
                            },
                        )
                        SketchDivider(color = MaterialTheme.colorScheme.outlineVariant, seed = item.id.toInt())
                    }
                }
            }
        }
    }
    val actions: @Composable () -> Unit = {
        if (state.savingOriginals > 0) {
            Text(
                text = stringResource(R.string.library_saving_original),
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }

        (state.message ?: state.notice)?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.asString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.message != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = viewModel::dismissMessage) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.library_dismiss),
                    )
                }
            }
        }

        val progress = state.importProgress
        if (progress != null) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_importing_fmt, (progress * 100).toInt()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                TextButton(onClick = viewModel::cancelImport, modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VocaOutlinedButton(
                onClick = { picker.launch(ImportMimeTypes) },
                enabled = progress == null,
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) {
                Icon(painterResource(R.drawable.ic_folder_open), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.library_import))
            }
            RecordButton(
                recording = false,
                onClick = onRecord,
                label = stringResource(R.string.library_record),
                enabled = progress == null,
                modifier = Modifier.weight(1f),
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val sideBySide = maxWidth >= 640.dp && (maxHeight < 480.dp || maxWidth >= 800.dp)
        if (sideBySide) {
            Row(
                modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    modifier = Modifier.weight(0.85f, fill = false).widthIn(max = 300.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                ) {
                    header()
                    actions()
                    converterCard()
                }
                Column(modifier = Modifier.weight(1.5f)) {
                    searchField()
                    projectList()
                }
            }
        } else {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                header()
                converterCard()
                searchField()
                Box(Modifier.weight(1f).fillMaxWidth()) { projectList() }
                actions()
            }
        }
    }

    LibraryVideoImportDialog(state.videoImport, viewModel::confirmVideoImport, viewModel::dismissVideoImport)

    state.renaming?.let { item ->
        RenameDialog(
            initial = viewModel.titleOf(item),
            onConfirm = viewModel::confirmRename,
            onDismiss = viewModel::dismissRename,
        )
    }
    state.pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text(stringResource(R.string.library_delete_title)) },
            text = { Text(stringResource(R.string.library_delete_body_fmt, viewModel.titleOf(item))) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) { Text(stringResource(R.string.library_delete)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) { Text(stringResource(R.string.library_cancel)) }
            },
        )
    }
}

@Composable
private fun EmptyText(text: String) {
    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProjectRow(
    item: ProjectItem,
    title: String,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onSaveOriginal: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val parsed = remember(item.document) {
                item.document?.substringBefore("--draft--\n")?.let { runCatching { ProjectDocument.decode(it) }.getOrNull() }
            }
            val tags = buildList {
                if (item.nrEnabled) add(stringResource(R.string.library_badge_nr))
                if (parsed?.edited == true) {
                    add(stringResource(R.string.library_badge_custom_fmt, parsed.effectCount()))
                } else if (item.presetId != "asli") {
                    add(stringResource(EffectPresets.byId(item.presetId).nameRes))
                }
            }
            val meta = (listOf(durationText(item.asset.durationMs), dateTimeText(item.asset.createdAt)) + tags)
                .joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    painterResource(R.drawable.ic_more_vert),
                    contentDescription = stringResource(R.string.library_more_fmt, title),
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_rename)) },
                    onClick = { menu = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_duplicate)) },
                    onClick = { menu = false; onDuplicate() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_save_original)) },
                    onClick = { menu = false; onSaveOriginal() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_delete)) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_rename_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.library_rename_label)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.library_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
    )
}
