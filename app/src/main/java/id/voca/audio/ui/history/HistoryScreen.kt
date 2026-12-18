package id.voca.audio.ui.history

import id.voca.audio.ui.common.displayTitle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class HistoryFilter {
    ALL,
    PRACTICE,
    RECORD,
}

@Composable
fun HistoryScreen(
    sessionRepository: RecordingSessionRepository,
    audioFileManager: AudioFileManager,
    onOpenSession: (RecordingSessionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFilter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<RecordingSessionEntity?>(null) }
    val scope = rememberCoroutineScope()
    val sessions by sessionRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())

    val storageBytes by produceState(initialValue = 0L, key1 = sessions.size) {
        value = withContext(Dispatchers.IO) {
            audioFileManager.computeRecordingsStorageBytes()
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.history_delete_title)) },
            text = { Text(text = stringResource(R.string.history_delete_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            sessionRepository.deleteSessionWithFiles(target.id)
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.history_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(R.string.models_dialog_cancel))
                }
            },
        )
    }

    val filtered = when (selectedFilter) {
        HistoryFilter.ALL -> sessions
        HistoryFilter.PRACTICE -> sessions.filter { it.mode == SessionMode.PRACTICE.name }
        HistoryFilter.RECORD -> sessions.filter { it.mode == SessionMode.STUDIO_RECORD.name }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.history_storage_fmt, formatBytes(storageBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedFilter == HistoryFilter.ALL,
                    onClick = { selectedFilter = HistoryFilter.ALL },
                    label = { Text(stringResource(R.string.history_filter_all)) },
                )
                FilterChip(
                    selected = selectedFilter == HistoryFilter.PRACTICE,
                    onClick = { selectedFilter = HistoryFilter.PRACTICE },
                    label = { Text(stringResource(R.string.history_filter_practice)) },
                )
                FilterChip(
                    selected = selectedFilter == HistoryFilter.RECORD,
                    onClick = { selectedFilter = HistoryFilter.RECORD },
                    label = { Text(stringResource(R.string.history_filter_record)) },
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { session ->
                SessionHistoryCard(
                    session = session,
                    onClick = { onOpenSession(session) },
                    onDeleteClick = { pendingDelete = session },
                )
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: RecordingSessionEntity,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = session.displayTitle(),
                    style = MaterialTheme.typography.titleMedium,
                )
                val modeLabel = stringResource(
                    if (session.mode == SessionMode.PRACTICE.name) R.string.history_mode_practice else R.string.history_mode_record,
                )
                val durationSec = session.recordedAudioDurationMs / 1000L
                Text(
                    text = stringResource(R.string.history_meta_fmt, modeLabel, formatDurationSec(durationSec), session.sampleRateHz),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (session.appliedDenoiserModelId != null) {
                    Text(
                        text = stringResource(R.string.history_denoiser_fmt, session.appliedDenoiserModelId.orEmpty()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            IconButton(onClick = onDeleteClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.models_action_delete),
                )
            }
        }
    }
}

private fun formatDurationSec(totalSec: Long): String {
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}
