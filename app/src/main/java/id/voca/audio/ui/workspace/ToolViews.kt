package id.voca.audio.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.voca.audio.R
import id.voca.audio.ui.components.LevelMeter
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.core.audio.CaptureState
import id.voca.audio.core.canvas.TimerState
import id.voca.audio.core.canvas.ToolRegistry
import id.voca.audio.core.canvas.formatElapsedMs
import id.voca.audio.core.canvas.formatTimerMs
import id.voca.audio.core.data.local.PageToolEntity
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.ui.common.labelRes
import id.voca.audio.ui.practice.ReferenceViewer

/** Target sentuh minimal untuk tombol di dalam alat (pedoman aksesibilitas Android: 48 dp). */
private val MIN_TOUCH_TARGET = 48.dp

fun PageToolEntity.toolType(): ToolType? = ToolType.entries.firstOrNull { it.name == type }

/** Kartu pembungkus alat di grid: header dengan menu hanya muncul saat mengedit. */
@Composable
fun ToolCard(
    tool: PageToolEntity,
    editing: Boolean,
    layoutLocked: Boolean,
    hasSettings: Boolean,
    onSize: (ToolSize) -> Unit,
    onMove: (Int) -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val type = tool.toolType() ?: return
    VocaPanel(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (editing) {
                var menuOpen by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(type.labelRes()),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_more_vert),
                                contentDescription = stringResource(R.string.tool_more_desc),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (!layoutLocked) {
                                val current = ToolRegistry.sanitizeSize(type, tool.size)
                                ToolRegistry.spec(type).allowedSizes.forEach { size ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.tool_menu_size_fmt, stringResource(size.labelRes())) +
                                                    if (size == current) "  ✓" else "",
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onSize(size)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tool_menu_move_earlier)) },
                                    onClick = {
                                        menuOpen = false
                                        onMove(-1)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tool_menu_move_later)) },
                                    onClick = {
                                        menuOpen = false
                                        onMove(1)
                                    },
                                )
                            }
                            if (hasSettings) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tool_menu_settings)) },
                                    onClick = {
                                        menuOpen = false
                                        onSettings()
                                    },
                                )
                            }
                            if (!layoutLocked) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tool_menu_delete)) },
                                    onClick = {
                                        menuOpen = false
                                        onDelete()
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (editing) 0.dp else 12.dp),
                content = content,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerToolContent(
    tool: PageToolEntity,
    state: TimerState?,
    nowMs: Long,
    compact: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
) {
    val linked = tool.linkedTimerToolId != null
    if (state == null) {
        Text(text = "–", style = MaterialTheme.typography.headlineMedium)
        return
    }
    val finished = state.isFinished(nowMs)
    val display = if (state.mode == TimerMode.COUNTDOWN) formatTimerMs(state.displayMs(nowMs)) else formatElapsedMs(state.displayMs(nowMs))
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (linked) {
            Text(
                text = stringResource(R.string.timer_linked_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = display,
            style = VocaTokens.extras.numeric.copy(fontSize = if (compact) 28.sp else 44.sp),
            color = if (finished) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (finished) {
            Text(
                text = stringResource(R.string.timer_finished),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Padding horizontal dikecilkan supaya Start dan Reset muat sebaris di sel S (sekitar 176 dp).
            val padding = PaddingValues(horizontal = 12.dp)
            VocaButton(
                onClick = onToggle,
                enabled = !finished,
                contentPadding = padding,
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET),
            ) {
                Text(stringResource(if (state.isRunning) R.string.timer_pause else R.string.timer_start))
            }
            VocaOutlinedButton(onClick = onReset, contentPadding = padding, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)) {
                Text(stringResource(R.string.timer_reset))
            }
        }
    }
}

/**
 * Isi alat Teks. Teks selalu mendapat seluruh ruang sel; tombol A-/A+ hanya tampil di ukuran M ke atas
 * karena di sel S ruangnya habis oleh kontrol (ukuran huruf tetap bisa diubah dari pengaturan alat).
 * Mengedit teks lewat menu ⋮ di mode Edit, atau lewat tombol di kartu kosong.
 */
@Composable
fun TextToolContent(
    tool: PageToolEntity,
    size: ToolSize,
    onSmaller: () -> Unit,
    onLarger: () -> Unit,
    onEdit: () -> Unit,
) {
    val blank = tool.textContent.isBlank()
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!blank && size != ToolSize.S) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSmaller, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET).widthIn(min = MIN_TOUCH_TARGET)) { Text("A−") }
                TextButton(onClick = onLarger, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET).widthIn(min = MIN_TOUCH_TARGET)) { Text("A+") }
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            if (blank) {
                EmptyToolPrompt(
                    message = stringResource(R.string.text_empty),
                    action = stringResource(R.string.text_write),
                    onAction = onEdit,
                    showMessage = size != ToolSize.S,
                )
            } else {
                Text(
                    text = tool.textContent,
                    fontSize = tool.fontSizeSp.sp,
                    lineHeight = (tool.fontSizeSp * 1.4f).sp,
                )
            }
        }
    }
}

/** Kartu kosong: satu kalimat singkat dan satu tombol aksi, tersedia di mode Latihan dan Edit. */
@Composable
private fun EmptyToolPrompt(message: String, action: String, onAction: () -> Unit, showMessage: Boolean, isError: Boolean = false) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showMessage) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        VocaOutlinedButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)) {
            Text(text = action, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun MediaToolContent(
    tool: PageToolEntity,
    type: ToolType,
    size: ToolSize,
    files: AudioFileManager,
    onPick: () -> Unit,
) {
    val fileName = tool.mediaFileName
    val file = remember(fileName) { fileName?.let { runCatching { files.resolveReferenceFile(it) }.getOrNull() } }
    when {
        fileName == null -> EmptyToolPrompt(
            message = stringResource(R.string.media_empty),
            action = stringResource(R.string.media_pick),
            onAction = onPick,
            showMessage = size != ToolSize.S,
        )
        file == null || !file.exists() -> EmptyToolPrompt(
            message = stringResource(R.string.media_missing),
            action = stringResource(R.string.media_pick),
            onAction = onPick,
            showMessage = size != ToolSize.S,
            isError = true,
        )
        else -> {
            val refType = when (type) {
                ToolType.PDF -> ReferenceType.PDF
                ToolType.IMAGE -> ReferenceType.IMAGE
                else -> ReferenceType.AUDIO
            }
            ReferenceViewer(referenceType = refType, file = file)
        }
    }
}

@Composable
fun MonitoringToolContent(capture: CaptureState) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LevelMeter(
            level = if (capture.isRecording && !capture.isPaused) capture.levelNormalized.coerceIn(0f, 1f) else 0f,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(
                when {
                    capture.isRecording && capture.isPaused -> R.string.monitoring_paused
                    capture.isRecording -> R.string.monitoring_recording
                    else -> R.string.monitoring_idle
                },
            ),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
fun TextEditDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.text_edit_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 6,
                maxLines = 12,
            )
        },
        confirmButton = { VocaButton(onClick = { onSave(text) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TimerSettingsDialog(
    tool: PageToolEntity,
    sources: List<Pair<Int, PageToolEntity>>,
    canBeLinked: Boolean,
    onDismiss: () -> Unit,
    onSave: (TimerMode, Int, Boolean) -> Unit,
    onLink: (Long?) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(tool.timerMode) }
    var startsWithRecording by rememberSaveable { mutableStateOf(tool.timerStartsWithRecording) }
    var minutes by rememberSaveable { mutableStateOf((tool.timerTargetSec / 60).toString()) }
    var seconds by rememberSaveable { mutableStateOf((tool.timerTargetSec % 60).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.timer_settings_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == TimerMode.COUNTDOWN.name,
                        onClick = { mode = TimerMode.COUNTDOWN.name },
                        label = { Text(stringResource(R.string.timer_mode_countdown)) },
                    )
                    FilterChip(
                        selected = mode == TimerMode.STOPWATCH.name,
                        onClick = { mode = TimerMode.STOPWATCH.name },
                        label = { Text(stringResource(R.string.timer_mode_stopwatch)) },
                    )
                }
                if (mode == TimerMode.COUNTDOWN.name) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minutes,
                            onValueChange = { minutes = it.filter(Char::isDigit).take(4) },
                            label = { Text(stringResource(R.string.timer_minutes)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = seconds,
                            onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                            label = { Text(stringResource(R.string.timer_seconds)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                // Timer tertaut membaca state sumbernya, jadi opsi ini hanya berlaku untuk Timer sumber.
                if (tool.linkedTimerToolId == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.timer_starts_with_recording),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = startsWithRecording, onCheckedChange = { startsWithRecording = it })
                    }
                }
                if (canBeLinked) {
                    Text(stringResource(R.string.timer_link_section), style = MaterialTheme.typography.titleSmall)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = tool.linkedTimerToolId == null,
                            onClick = { onLink(null) },
                            label = { Text(stringResource(R.string.timer_link_none)) },
                        )
                        sources.forEach { (number, source) ->
                            FilterChip(
                                selected = tool.linkedTimerToolId == source.id,
                                onClick = { onLink(source.id) },
                                label = { Text(stringResource(R.string.timer_link_to_fmt, number)) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            VocaButton(onClick = {
                val total = (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0).coerceIn(0, 59)
                onSave(TimerMode.valueOf(mode), total, startsWithRecording)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
