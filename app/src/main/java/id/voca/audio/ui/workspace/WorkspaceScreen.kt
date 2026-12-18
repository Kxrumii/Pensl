package id.voca.audio.ui.workspace

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.voca.audio.R
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.RecordButton
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.core.canvas.CanvasGridLayout
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import id.voca.audio.core.canvas.GridPlacement
import id.voca.audio.core.canvas.ToolContent
import id.voca.audio.core.canvas.ToolRegistry
import id.voca.audio.core.canvas.formatElapsedMs
import id.voca.audio.core.data.local.PageToolEntity
import id.voca.audio.core.data.local.ToolType
import id.voca.audio.core.text.asString
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.labelRes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(
    projectId: Long,
    pageId: Long?,
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onOpenTake: (Long) -> Unit,
    onOpenSessionReview: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorkspaceViewModel = viewModel(
        key = "workspace_${projectId}_${pageId ?: 0L}",
        factory = WorkspaceViewModel.factory(projectId, pageId, container),
    ),
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val capture by viewModel.recordingController.state.collectAsStateWithLifecycle()
    val timers by viewModel.timers.collectAsStateWithLifecycle()
    val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()

    var showBackConfirm by remember { mutableStateOf(false) }
    var addMenuOpen by remember { mutableStateOf(false) }
    var editingText by remember { mutableStateOf<PageToolEntity?>(null) }
    var timerSettings by remember { mutableStateOf<PageToolEntity?>(null) }
    var pickingFor by remember { mutableStateOf<PageToolEntity?>(null) }
    var deleting by remember { mutableStateOf<PageToolEntity?>(null) }

    KeepScreenOn(enabled = state.practiceMode || capture.isRecording || timers.values.any { it.isRunning })

    LaunchedEffect(viewModel) {
        viewModel.timerAlarms.collect { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }

    var hasRecordPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val recordPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasRecordPermission = granted
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val tool = pickingFor
        pickingFor = null
        if (uri != null && tool != null) viewModel.attachMedia(context, tool, uri)
    }

    BackHandler(enabled = capture.isRecording) { showBackConfirm = true }

    if (showBackConfirm) {
        AlertDialog(
            onDismissRequest = { showBackConfirm = false },
            title = { Text(stringResource(R.string.session_back_confirm_title)) },
            text = { Text(stringResource(R.string.session_back_confirm_body)) },
            confirmButton = {
                VocaButton(onClick = {
                    showBackConfirm = false
                    viewModel.cancelRecording(onNavigateBack)
                }) { Text(stringResource(R.string.studio_back_confirm_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { showBackConfirm = false }) { Text(stringResource(R.string.studio_back_confirm_keep)) }
            },
        )
    }
    editingText?.let { tool ->
        TextEditDialog(
            initial = tool.textContent,
            onDismiss = { editingText = null },
            onSave = {
                viewModel.setText(tool.id, it)
                editingText = null
            },
        )
    }
    timerSettings?.let { tool ->
        val timerTools = state.tools.filter { it.type == ToolType.TIMER.name }
        val numbered = timerTools.mapIndexed { index, t -> (index + 1) to t }
        val sources = numbered.filter { (_, t) -> t.id != tool.id && t.linkedTimerToolId == null }
        val isSourceForOthers = state.tools.any { it.linkedTimerToolId == tool.id }
        TimerSettingsDialog(
            tool = tool,
            sources = sources,
            canBeLinked = !isSourceForOthers && sources.isNotEmpty(),
            onDismiss = { timerSettings = null },
            onSave = { mode, sec, startsWithRecording ->
                viewModel.setTimer(tool.id, mode, sec, startsWithRecording)
                timerSettings = null
            },
            onLink = {
                viewModel.setLinkedTimer(tool.id, it)
                timerSettings = null
            },
        )
    }
    deleting?.let { tool ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.tool_menu_delete)) },
            text = { Text(stringResource(R.string.workspace_delete_tool_body)) },
            confirmButton = {
                VocaButton(onClick = {
                    viewModel.deleteTool(tool.id)
                    deleting = null
                }) { Text(stringResource(R.string.pages_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        val selectedIndex = state.pages.indexOfFirst { it.id == state.selectedPageId }
        val pageSubtitle = if (selectedIndex >= 0) {
            state.pages[selectedIndex].title.ifBlank { stringResource(R.string.pages_default_title_fmt, selectedIndex + 1) }
        } else {
            null
        }
        VocaTopBar(
            title = state.project?.title.orEmpty(),
            subtitle = pageSubtitle,
            onBack = { if (capture.isRecording) showBackConfirm = true else onNavigateBack() },
            actions = {
                TextButton(
                    onClick = { viewModel.setPracticeMode(!state.practiceMode) },
                    modifier = Modifier.widthIn(max = 140.dp),
                ) {
                    Text(
                        text = stringResource(if (state.practiceMode) R.string.workspace_edit_mode else R.string.workspace_edit_done),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            },
        )

        if (state.pages.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.pages, key = { it.id }, contentType = { "page" }) { page ->
                    val index = state.pages.indexOf(page)
                    FilterChip(
                        selected = page.id == state.selectedPageId,
                        onClick = { viewModel.selectPage(page.id) },
                        label = { Text(page.title.ifBlank { stringResource(R.string.pages_default_title_fmt, index + 1) }) },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.practiceMode) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    androidx.compose.foundation.layout.Box {
                        VocaOutlinedButton(onClick = { addMenuOpen = true }, enabled = !state.layoutLocked) {
                            Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.workspace_add_tool), modifier = Modifier.padding(start = 6.dp))
                        }
                        DropdownMenu(expanded = addMenuOpen, onDismissRequest = { addMenuOpen = false }) {
                            ToolRegistry.all.forEach { spec ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(spec.type.labelRes())) },
                                    onClick = {
                                        addMenuOpen = false
                                        viewModel.addTool(spec.type)
                                    },
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.workspace_layout_lock), style = MaterialTheme.typography.labelLarge)
                        Switch(
                            checked = state.layoutLocked,
                            onCheckedChange = viewModel::setLayoutLocked,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }

            state.statusNotice?.let { notice ->
                VocaPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 8.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = notice.asString(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                        )
                        TextButton(onClick = viewModel::dismissNotice) { Text(stringResource(R.string.models_license_close)) }
                    }
                }
            }
            val tools = state.tools.filter { it.toolType() != null }
            if (tools.isEmpty()) {
                Text(
                    text = stringResource(R.string.workspace_empty_page),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.practiceMode) {
                    VocaOutlinedButton(onClick = { viewModel.setPracticeMode(false) }) {
                        Text(stringResource(R.string.workspace_edit_mode))
                    }
                }
            } else {
                CanvasGrid(
                    tools = tools,
                    canReorder = !state.practiceMode && !state.layoutLocked,
                    onReorder = viewModel::moveTool,
                ) { tool, toolModifier ->
                    val type = tool.toolType() ?: return@CanvasGrid
                    val spec = ToolRegistry.spec(type)
                    val size = ToolRegistry.sanitizeSize(type, tool.size)
                    ToolCard(
                        tool = tool,
                        editing = !state.practiceMode,
                        layoutLocked = state.layoutLocked,
                        hasSettings = spec.content == ToolContent.TIMER || spec.content == ToolContent.TEXT || spec.content == ToolContent.MEDIA,
                        onSize = { viewModel.setToolSize(tool.id, it) },
                        onMove = { viewModel.moveTool(tool.id, it) },
                        onSettings = {
                            when (spec.content) {
                                ToolContent.TIMER -> timerSettings = tool
                                ToolContent.TEXT -> editingText = tool
                                ToolContent.MEDIA -> {
                                    pickingFor = tool
                                    mediaPicker.launch(spec.mediaMimeTypes.toTypedArray())
                                }
                                ToolContent.NONE -> Unit
                            }
                        },
                        onDelete = { deleting = tool },
                        modifier = toolModifier,
                    ) {
                        when (type) {
                            ToolType.TIMER -> {
                                val source = viewModel.timerSourceOf(tool)
                                TimerToolContent(
                                    tool = tool,
                                    state = timers[source],
                                    nowMs = nowMs,
                                    compact = size == id.voca.audio.core.data.local.ToolSize.S ||
                                        (size == id.voca.audio.core.data.local.ToolSize.M && !state.practiceMode),
                                    onToggle = { viewModel.toggleTimer(source) },
                                    onReset = { viewModel.resetTimer(source) },
                                )
                            }
                            ToolType.TEXT -> TextToolContent(
                                tool = tool,
                                onSmaller = { viewModel.changeFontSize(tool, -2) },
                                onLarger = { viewModel.changeFontSize(tool, 2) },
                                onEdit = { editingText = tool },
                                editing = !state.practiceMode,
                            )
                            ToolType.PDF, ToolType.IMAGE, ToolType.AUDIO -> MediaToolContent(
                                tool = tool,
                                type = type,
                                files = container.audioFileManager,
                                editing = !state.practiceMode,
                                onPick = {
                                    pickingFor = tool
                                    mediaPicker.launch(spec.mediaMimeTypes.toTypedArray())
                                },
                            )
                            ToolType.MONITORING -> MonitoringToolContent(capture)
                        }
                    }
                }
            }

            if (state.takes.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionLabel(text = stringResource(R.string.takes_title), modifier = Modifier.weight(1f))
                    state.sessionId?.let { id ->
                        TextButton(onClick = { onOpenSessionReview(id) }) {
                            Text(stringResource(R.string.session_review_open))
                        }
                    }
                }
                state.takes.forEach { take ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        NumericText(
                            text = stringResource(R.string.take_row_fmt, take.takeIndex, formatElapsedMs(take.durationMs)),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onOpenTake(take.recordingId) }) { Text(stringResource(R.string.take_open)) }
                    }
                }
            }
        }

        RecordingBar(
            hasPermission = hasRecordPermission,
            capture = capture,
            nextTakeNumber = state.nextTakeNumber,
            saving = state.isSavingTake,
            canRecord = state.project != null,
            onRequestPermission = { recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            onStart = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                viewModel.startRecording()
            },
            onPauseResume = viewModel::togglePauseResume,
            onMark = viewModel::markSection,
            onStop = { viewModel.stopRecording() },
        )
    }
}

/**
 * Grid halaman: posisi dihitung oleh [CanvasGridLayout] dan seluruhnya digulir oleh induk. Tinggi baris
 * mengikuti skala font sistem (1x sampai 2x) supaya isi alat tidak terpotong. Bila [canReorder], tahan
 * lama sebuah alat lalu geser ke sel tujuan untuk memindahkannya. Menu ⋮ dan aksi aksesibilitas tetap
 * tersedia sebagai cadangan.
 */
@Composable
private fun CanvasGrid(
    tools: List<PageToolEntity>,
    canReorder: Boolean,
    onReorder: (toolId: Long, delta: Int) -> Unit,
    toolContent: @Composable (PageToolEntity, Modifier) -> Unit,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val columns = if (landscape) CanvasGridLayout.COLUMNS_LANDSCAPE else CanvasGridLayout.COLUMNS_PORTRAIT
    val density = LocalDensity.current
    val rowHeight = 152.dp * density.fontScale.coerceIn(1f, 2f)
    val gap = 8.dp
    val sizes = tools.map { ToolRegistry.sanitizeSize(it.toolType() ?: ToolType.TEXT, it.size) }
    val layout = remember(sizes, columns) { CanvasGridLayout.place(sizes, columns) }
    val totalHeight = rowHeight * layout.rowCount + gap * (layout.rowCount - 1).coerceAtLeast(0)
    val haptic = LocalHapticFeedback.current
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(totalHeight)) {
        val cellWidth = (maxWidth - gap * (columns - 1)) / columns
        val cellW = with(density) { cellWidth.toPx() }
        val cellH = with(density) { rowHeight.toPx() }
        val gapPx = with(density) { gap.toPx() }

        /** Indeks tujuan: alat yang pusatnya paling dekat dengan titik lepas, atau tetap bila tidak berpindah jauh. */
        fun targetIndexFor(p: GridPlacement): Int {
            val width = cellW * p.columnSpan + gapPx * (p.columnSpan - 1)
            val height = cellH * p.rowSpan + gapPx * (p.rowSpan - 1)
            val cx = (cellW + gapPx) * p.column + width / 2f + dragOffset.x
            val cy = (cellH + gapPx) * p.row + height / 2f + dragOffset.y
            return layout.placements.minBy { q ->
                val qw = cellW * q.columnSpan + gapPx * (q.columnSpan - 1)
                val qh = cellH * q.rowSpan + gapPx * (q.rowSpan - 1)
                val qx = (cellW + gapPx) * q.column + qw / 2f
                val qy = (cellH + gapPx) * q.row + qh / 2f
                (qx - cx) * (qx - cx) + (qy - cy) * (qy - cy)
            }.index
        }

        layout.placements.forEach { p ->
            val tool = tools[p.index]
            androidx.compose.runtime.key(tool.id) {
                val dragging = draggingId == tool.id
                val moveEarlier = stringResource(R.string.tool_menu_move_earlier)
                val moveLater = stringResource(R.string.tool_menu_move_later)
                toolContent(
                    tool,
                    Modifier
                        .offset(x = (cellWidth + gap) * p.column, y = (rowHeight + gap) * p.row)
                        .width(cellWidth * p.columnSpan + gap * (p.columnSpan - 1))
                        .height(rowHeight * p.rowSpan + gap * (p.rowSpan - 1))
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.03f
                                scaleY = 1.03f
                                alpha = 0.92f
                            }
                        }
                        .semantics {
                            if (canReorder) {
                                customActions = listOf(
                                    CustomAccessibilityAction(moveEarlier) { onReorder(tool.id, -1); true },
                                    CustomAccessibilityAction(moveLater) { onReorder(tool.id, 1); true },
                                )
                            }
                        }
                        .pointerInput(tool.id, canReorder, layout, columns) {
                            if (!canReorder) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    draggingId = tool.id
                                    dragOffset = Offset.Zero
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount
                                },
                                onDragEnd = {
                                    val delta = targetIndexFor(p) - p.index
                                    draggingId = null
                                    dragOffset = Offset.Zero
                                    if (delta != 0) onReorder(tool.id, delta)
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffset = Offset.Zero
                                },
                            )
                        },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordingBar(
    hasPermission: Boolean,
    capture: id.voca.audio.core.audio.CaptureState,
    nextTakeNumber: Int,
    saving: Boolean,
    canRecord: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onMark: () -> Unit,
    onStop: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!hasPermission) {
                Text(stringResource(R.string.studio_permission_rationale), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VocaButton(onClick = onRequestPermission) { Text(stringResource(R.string.studio_permission_grant)) }
                    VocaOutlinedButton(onClick = onOpenSettings) { Text(stringResource(R.string.studio_permission_settings)) }
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!capture.isRecording) {
                        RecordButton(
                            recording = false,
                            onClick = onStart,
                            label = stringResource(R.string.studio_action_record),
                            enabled = canRecord && !saving,
                        )
                        Text(
                            text = stringResource(if (saving) R.string.record_saving else R.string.record_take_fmt, nextTakeNumber),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    } else {
                        NumericText(
                            text = "${stringResource(R.string.record_take_fmt, nextTakeNumber)} · ${formatElapsedMs(capture.elapsedMs)}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        VocaOutlinedButton(onClick = onPauseResume) {
                            Text(stringResource(if (capture.isPaused) R.string.studio_action_resume else R.string.studio_action_pause))
                        }
                        VocaOutlinedButton(onClick = onMark) { Text(stringResource(R.string.session_mark_section)) }
                        RecordButton(
                            recording = true,
                            onClick = onStop,
                            label = stringResource(R.string.record_stop),
                        )
                    }
                }
            }
        }
    }
}
