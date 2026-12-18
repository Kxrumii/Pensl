package id.voca.audio.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.canvas.formatElapsedMs
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.history.HistoryEntries
import id.voca.audio.core.history.HistoryEntry
import id.voca.audio.core.history.HistoryMode
import id.voca.audio.ui.common.displayTitle
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.theme.VocaTokens
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Riwayat global: sesi latihan (dengan take-nya), Quick Record, Record Studio, dan rekaman hasil
 * pemulihan, dikelompokkan per tanggal. Bisa difilter menurut mode dan project, dan dicari lewat judul.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    sessionRepository: RecordingSessionRepository,
    practiceSessionRepository: PracticeSessionRepository,
    projectRepository: ProjectRepository,
    audioFileManager: AudioFileManager,
    onOpenRecording: (RecordingSessionEntity) -> Unit,
    onOpenPracticeSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by rememberSaveable { mutableStateOf(HistoryMode.ALL) }
    var projectFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<HistoryEntry?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val recordings by sessionRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val practiceSessions by practiceSessionRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val projects by projectRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val projectTitles = remember(projects) { projects.associate { it.id to it.title } }

    val titleOf: (RecordingSessionEntity) -> String = { it.displayTitle(context) }
    val everything = remember(recordings, practiceSessions, projectTitles) {
        HistoryEntries.build(recordings, practiceSessions, projectTitles, titleOf = titleOf)
    }
    val filtered = remember(recordings, practiceSessions, projectTitles, mode, projectFilter, query) {
        HistoryEntries.build(recordings, practiceSessions, projectTitles, mode, projectFilter, query, titleOf)
    }
    val groups = remember(filtered) { HistoryEntries.groupByDay(filtered) }
    val summary = remember(filtered) { HistoryEntries.summarize(filtered) }
    // Hanya project yang punya riwayat yang jadi pilihan filter.
    val projectChoices = remember(everything) {
        everything.mapNotNull { e -> e.projectId?.let { id -> e.projectTitle?.let { id to it } } }.distinct()
    }

    val storageBytes by produceState(initialValue = 0L, key1 = recordings.size) {
        value = withContext(Dispatchers.IO) { audioFileManager.computeRecordingsStorageBytes() }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.history_delete_title)) },
            text = {
                Text(
                    text = stringResource(
                        if (target is HistoryEntry.Practice) R.string.history_delete_practice_body else R.string.history_delete_body,
                    ),
                )
            },
            confirmButton = {
                VocaButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            when (target) {
                                is HistoryEntry.Practice -> practiceSessionRepository.deleteSessionWithTakes(target.session.id)
                                is HistoryEntry.Recording -> sessionRepository.deleteSessionWithFiles(target.recording.id)
                            }
                        }
                    },
                ) { Text(text = stringResource(R.string.history_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(text = stringResource(R.string.models_dialog_cancel)) }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = stringResource(R.string.history_title), style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = pluralStringResource(R.plurals.history_summary_fmt, summary.entryCount, summary.entryCount, formatElapsedMs(summary.totalDurationMs)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.history_storage_fmt, formatBytes(storageBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.history_search_label)) },
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = mode == HistoryMode.ALL,
                    onClick = { mode = HistoryMode.ALL },
                    label = { Text(stringResource(R.string.history_filter_all)) },
                )
                FilterChip(
                    selected = mode == HistoryMode.PRACTICE,
                    onClick = { mode = HistoryMode.PRACTICE },
                    label = { Text(stringResource(R.string.history_filter_practice)) },
                )
                FilterChip(
                    selected = mode == HistoryMode.RECORD,
                    onClick = { mode = HistoryMode.RECORD },
                    label = { Text(stringResource(R.string.history_filter_record)) },
                )
            }
        }

        if (projectChoices.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = projectFilter == null,
                        onClick = { projectFilter = null },
                        label = { Text(stringResource(R.string.history_project_all)) },
                    )
                    projectChoices.forEach { (id, title) ->
                        FilterChip(
                            selected = projectFilter == id,
                            onClick = { projectFilter = if (projectFilter == id) null else id },
                            label = { Text(title) },
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                VocaPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(if (everything.isEmpty()) R.string.history_empty else R.string.history_no_results),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(if (everything.isEmpty()) R.string.pa_history_empty_hint else R.string.pa_history_no_results_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            groups.forEach { (date, entries) ->
                item(key = "header_$date") {
                    SectionLabel(text = formatDay(date), modifier = Modifier.padding(top = 8.dp))
                }
                items(entries, key = { entryKey(it) }) { entry ->
                    when (entry) {
                        is HistoryEntry.Practice -> PracticeCard(
                            entry = entry,
                            onClick = { onOpenPracticeSession(entry.session.id) },
                            onDelete = { pendingDelete = entry },
                        )
                        is HistoryEntry.Recording -> RecordingCard(
                            entry = entry,
                            onClick = { onOpenRecording(entry.recording) },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
            }
        }
    }
}

private fun entryKey(entry: HistoryEntry): String = when (entry) {
    is HistoryEntry.Practice -> "practice_${entry.session.id}"
    is HistoryEntry.Recording -> "recording_${entry.recording.id}"
}

@Composable
private fun PracticeCard(entry: HistoryEntry.Practice, onClick: () -> Unit, onDelete: () -> Unit) {
    EntryCard(
        title = entry.projectTitle ?: stringResource(R.string.history_practice_untitled),
        onClick = onClick,
        onDelete = onDelete,
    ) {
        val modeLabel = stringResource(R.string.history_mode_practice)
        Text(
            text = if (entry.takes.isEmpty()) {
                stringResource(R.string.history_practice_no_takes_fmt, modeLabel)
            } else {
                pluralStringResource(R.plurals.history_practice_meta_fmt, entry.takes.size, modeLabel, entry.takes.size, formatElapsedMs(entry.durationMs))
            },
            style = MaterialTheme.typography.bodySmall.merge(VocaTokens.extras.numeric),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecordingCard(entry: HistoryEntry.Recording, onClick: () -> Unit, onDelete: () -> Unit) {
    val session = entry.recording
    EntryCard(title = session.displayTitle(), onClick = onClick, onDelete = onDelete) {
        val modeLabel = stringResource(if (entry.isPracticeMode) R.string.history_mode_practice else R.string.history_mode_record)
        Text(
            text = stringResource(R.string.history_meta_fmt, modeLabel, formatElapsedMs(session.recordedAudioDurationMs), session.sampleRateHz),
            style = MaterialTheme.typography.bodySmall.merge(VocaTokens.extras.numeric),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        entry.projectTitle?.let {
            Text(text = it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        session.appliedDenoiserModelId?.let {
            Text(
                text = stringResource(R.string.history_denoiser_fmt, it),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun EntryCard(
    title: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    VocaPanel(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                content()
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.models_action_delete),
                )
            }
        }
    }
}

private fun formatDay(date: LocalDate): String =
    DateFormat.getDateInstance(DateFormat.LONG)
        .format(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()))

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}
