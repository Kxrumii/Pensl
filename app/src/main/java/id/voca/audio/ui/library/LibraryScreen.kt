package id.voca.audio.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.rememberModalBottomSheetState
import id.voca.audio.core.data.local.ProjectGroupEntity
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.data.ProjectItem
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.dateTimeText
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.CompactInputDialog
import id.voca.audio.ui.components.PenslStickman
import id.voca.audio.ui.components.RecordButton
import id.voca.audio.ui.components.StickmanPose
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.export.CreateExportDocument
import id.voca.audio.ui.theme.LocalMotionEnabled
import id.voca.audio.ui.theme.SketchDivider
import id.voca.audio.ui.theme.VocaMotion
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
    val selectionMode = state.selectedIds.isNotEmpty()
    val groupNames = remember(state.groups) { state.groups.associate { it.id to it.name } }
    BackHandler(enabled = selectionMode) { viewModel.clearSelection() }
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
        val motionEnabled = LocalMotionEnabled.current
        AnimatedContent(
            targetState = selectionMode,
            transitionSpec = {
                if (motionEnabled) {
                    (fadeIn(VocaMotion.enter(VocaMotion.Fast)) + slideInVertically(VocaMotion.enter(VocaMotion.Fast)) { it / 6 }) togetherWith
                        (fadeOut(VocaMotion.exit(VocaMotion.Fast)) + slideOutVertically(VocaMotion.exit(VocaMotion.Fast)) { -it / 6 })
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
            },
            label = "libraryHeaderSwitch",
        ) { inSelection ->
            if (inSelection) {
                val allVisibleSelected = state.visible.isNotEmpty() && state.visible.all { it.id in state.selectedIds }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = viewModel::clearSelection) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.library_selection_clear),
                        )
                    }
                    Text(
                        text = stringResource(R.string.library_selected_count_fmt, state.selectedIds.size),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::selectAllVisible) {
                        Text(
                            stringResource(
                                if (allVisibleSelected) R.string.library_deselect_all else R.string.library_select_all,
                            ),
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = { viewModel.startMoveToGroup(state.selectedIds) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_folder_open),
                            contentDescription = stringResource(R.string.library_move_to_group),
                        )
                    }
                    IconButton(onClick = viewModel::askBatchDelete) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = stringResource(R.string.library_batch_delete_desc),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else {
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
    val searchField: @Composable (compact: Boolean) -> Unit = { compact ->
        if (state.total > 0) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(top = if (compact) 2.dp else 8.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                label = if (compact) null else { { Text(stringResource(R.string.library_search)) } },
                placeholder = if (compact) { { Text(stringResource(R.string.library_search)) } } else null,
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
    val groupStrip: @Composable () -> Unit = {
        if (state.groups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 6.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = state.groupFilter == GroupFilter.All,
                    onClick = { viewModel.selectGroupFilter(GroupFilter.All) },
                    label = { Text(stringResource(R.string.library_group_all)) },
                )
                FilterChip(
                    selected = state.groupFilter == GroupFilter.Ungrouped,
                    onClick = { viewModel.selectGroupFilter(GroupFilter.Ungrouped) },
                    label = { Text(stringResource(R.string.library_group_ungrouped)) },
                )
                state.groups.forEach { group ->
                    var groupMenu by remember(group.id) { mutableStateOf(false) }
                    val selected = state.groupFilter == GroupFilter.Group(group.id)
                    Box {
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected) groupMenu = true
                                else viewModel.selectGroupFilter(GroupFilter.Group(group.id))
                            },
                            label = { Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                        DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_group_rename)) },
                                onClick = { groupMenu = false; viewModel.startRenameGroup(group) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_group_delete)) },
                                onClick = { groupMenu = false; viewModel.askDeleteGroup(group) },
                            )
                        }
                    }
                }
                IconButton(
                    onClick = viewModel::startCreateGroup,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.library_group_new),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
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
                        pose = StickmanPose.RESTING,
                        modifier = Modifier.size(144.dp),
                    )
                    Text(stringResource(R.string.library_empty), style = MaterialTheme.typography.titleLarge)
                    SketchDivider(modifier = Modifier.widthIn(max = 120.dp), color = MaterialTheme.colorScheme.outline, seed = 55)
                    Text(stringResource(R.string.editor_demo_hint), style = MaterialTheme.typography.bodyMedium)
                    VocaOutlinedButton(onClick = onSample, enabled = state.importProgress == null) {
                        Text(stringResource(R.string.editor_demo))
                    }
                }
                state.visible.isEmpty() -> EmptyText(
                    stringResource(
                        if (state.query.isBlank() && state.groupFilter != GroupFilter.All) {
                            R.string.library_group_empty
                        } else {
                            R.string.library_no_match
                        },
                    ),
                )
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(state.visible, key = { it.id }) { item ->
                        val isSelected = item.id in state.selectedIds
                        ProjectRow(
                            item = item,
                            title = viewModel.titleOf(item),
                            groupLabel = if (state.groupFilter == GroupFilter.All) item.groupId?.let { groupNames[it] } else null,
                            selectionMode = selectionMode,
                            selected = isSelected,
                            onOpen = { onOpenProject(item.id) },
                            onToggleSelect = { viewModel.toggleSelection(item.id) },
                            onRename = { viewModel.startRename(item) },
                            onDuplicate = { viewModel.duplicate(item.id) },
                            onMoveToGroup = { viewModel.startMoveToGroup(setOf(item.id)) },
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
    val actions: @Composable (stacked: Boolean) -> Unit = { stacked ->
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

        if (stacked) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VocaOutlinedButton(
                    onClick = { picker.launch(ImportMimeTypes) },
                    enabled = progress == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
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
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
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
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val sideBySide = maxWidth >= 640.dp && (maxHeight < 480.dp || maxWidth >= 800.dp)
        val compactHeight = maxHeight < 480.dp
        if (sideBySide) {
            Row(
                modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 24.dp, vertical = if (compactHeight) 6.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    modifier = Modifier.weight(0.85f, fill = false).widthIn(max = 300.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                ) {
                    header()
                    actions(true)
                    converterCard()
                }
                Column(modifier = Modifier.weight(1.5f)) {
                    searchField(compactHeight)
                    groupStrip()
                    projectList()
                }
            }
        } else {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                header()
                converterCard()
                searchField(false)
                groupStrip()
                Box(Modifier.weight(1f).fillMaxWidth()) { projectList() }
                actions(false)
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
    if (state.pendingBatchDelete) {
        AlertDialog(
            onDismissRequest = viewModel::dismissBatchDelete,
            title = { Text(stringResource(R.string.library_batch_delete_title_fmt, state.selectedIds.size)) },
            text = { Text(stringResource(R.string.library_batch_delete_body)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmBatchDelete) { Text(stringResource(R.string.library_delete)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissBatchDelete) { Text(stringResource(R.string.library_cancel)) }
            },
        )
    }
    state.movingProjectIds?.let { ids ->
        MoveToGroupSheet(
            groups = state.groups,
            itemCount = ids.size,
            selection = state.movingGroupSelection ?: MoveGroupSelection.Mixed,
            onSelectGroup = { targetGroupId ->
                val current = state.movingGroupSelection
                if (current is MoveGroupSelection.Uniform && current.groupId == targetGroupId) {
                    viewModel.dismissMoveToGroup()
                } else {
                    viewModel.confirmMoveToGroup(targetGroupId)
                }
            },
            onCreateGroup = { viewModel.startCreateGroupForMove(ids) },
            onDismiss = viewModel::dismissMoveToGroup,
        )
    }
    if (state.creatingGroup) {
        var groupName by rememberSaveable { mutableStateOf("") }
        CompactInputDialog(
            title = stringResource(R.string.library_group_new),
            value = groupName,
            onValueChange = { if (it.length <= 40) groupName = it },
            label = stringResource(R.string.library_group_name_label),
            confirmLabel = stringResource(R.string.library_save),
            dismissLabel = stringResource(R.string.library_cancel),
            confirmEnabled = groupName.isNotBlank(),
            onConfirm = { viewModel.confirmCreateGroup(groupName) },
            onDismiss = viewModel::dismissCreateGroup,
        )
    }
    state.renamingGroup?.let { group ->
        var groupName by rememberSaveable(group.id) { mutableStateOf(group.name) }
        CompactInputDialog(
            title = stringResource(R.string.library_group_rename),
            value = groupName,
            onValueChange = { if (it.length <= 40) groupName = it },
            label = stringResource(R.string.library_group_name_label),
            confirmLabel = stringResource(R.string.library_save),
            dismissLabel = stringResource(R.string.library_cancel),
            confirmEnabled = groupName.isNotBlank(),
            onConfirm = { viewModel.confirmRenameGroup(groupName) },
            onDismiss = viewModel::dismissRenameGroup,
        )
    }
    state.pendingDeleteGroup?.let { group ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteGroup,
            title = { Text(stringResource(R.string.library_group_delete_title_fmt, group.name)) },
            text = { Text(stringResource(R.string.library_group_delete_body)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteGroup) { Text(stringResource(R.string.library_delete)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteGroup) { Text(stringResource(R.string.library_cancel)) }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectRow(
    item: ProjectItem,
    title: String,
    groupLabel: String?,
    selectionMode: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveToGroup: () -> Unit,
    onDelete: () -> Unit,
    onSaveOriginal: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val motionEnabled = LocalMotionEnabled.current
    val rowBg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            androidx.compose.ui.graphics.Color.Transparent
        },
        animationSpec = if (motionEnabled) VocaMotion.standard(VocaMotion.Fast) else snap(),
        label = "projectRowBg",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .heightIn(min = 72.dp)
            .combinedClickable(
                onClick = { if (selectionMode) onToggleSelect() else onOpen() },
                onLongClick = onToggleSelect,
            )
            .padding(vertical = 8.dp, horizontal = if (selectionMode) 4.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            Box(
                modifier = Modifier.padding(end = 12.dp).size(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                }
            }
        }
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
                if (!groupLabel.isNullOrBlank()) add(groupLabel)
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
        if (!selectionMode) {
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
                        text = { Text(stringResource(R.string.library_move_to_group)) },
                        onClick = { menu = false; onMoveToGroup() },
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveToGroupSheet(
    groups: List<ProjectGroupEntity>,
    itemCount: Int,
    selection: MoveGroupSelection,
    onSelectGroup: (Long?) -> Unit,
    onCreateGroup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val uniformGroupId = (selection as? MoveGroupSelection.Uniform)?.groupId
    val showCheck = selection is MoveGroupSelection.Uniform
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (itemCount > 1) {
                    stringResource(R.string.library_move_many_to_group_fmt, itemCount)
                } else {
                    stringResource(R.string.library_move_to_group)
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = if (selection is MoveGroupSelection.Mixed) 4.dp else 8.dp),
            )
            if (selection is MoveGroupSelection.Mixed) {
                Text(
                    text = stringResource(R.string.library_move_mixed_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectGroup(null) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.library_group_ungrouped), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (showCheck && uniformGroupId == null) {
                    Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            groups.forEach { group ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectGroup(group.id) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(group.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (showCheck && uniformGroupId == group.id) {
                        Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCreateGroup)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.library_group_new), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    CompactInputDialog(
        title = stringResource(R.string.library_rename_title),
        value = text,
        onValueChange = { text = it },
        label = stringResource(R.string.library_rename_label),
        confirmLabel = stringResource(R.string.library_save),
        dismissLabel = stringResource(R.string.library_cancel),
        confirmEnabled = text.isNotBlank(),
        onConfirm = { onConfirm(text) },
        onDismiss = onDismiss,
    )
}
