package id.voca.audio.ui.record

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import id.voca.audio.ui.common.displayTitle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.core.audio.model.AiModelCatalog
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.repository.RecordingSessionRepository
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordStudioHomeScreen(
    modelManager: AiModelManager,
    sessionRepository: RecordingSessionRepository,
    onStartNewStudioSession: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onOpenModelManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val models by modelManager.observeModels().collectAsStateWithLifecycle(initialValue = emptyList())
    val studioSessions by sessionRepository
        .observeByMode(SessionMode.STUDIO_RECORD)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val readyCount = models.count { it.status == ModelDownloadStatus.READY }
    val totalCount = AiModelCatalog.specs.size

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.record_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.record_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            VocaPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.record_solo_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.record_solo_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.record_models_ready_fmt, readyCount, totalCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VocaButton(onClick = onStartNewStudioSession) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mic),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.studio_start_new),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        VocaOutlinedButton(onClick = onOpenModelManager) {
                            Text(text = stringResource(R.string.record_open_models_cta))
                        }
                    }
                }
            }
        }

        item {
            SectionLabel(
                text = stringResource(R.string.studio_recent_sessions),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (studioSessions.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.studio_empty_sessions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(studioSessions, key = { it.id }) { session ->
                StudioSessionSummaryCard(
                    session = session,
                    onClick = { onOpenSession(session.id) },
                )
            }
        }
    }
}

@Composable
private fun StudioSessionSummaryCard(
    session: RecordingSessionEntity,
    onClick: () -> Unit,
) {
    VocaPanel(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = session.displayTitle(),
                style = MaterialTheme.typography.titleMedium,
            )
            val totalSec = session.recordedAudioDurationMs / 1_000L
            val durationFormatted = String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L)
            val statusSuffix = stringResource(
                if (session.studioAudioFileName != null) R.string.studio_ready else R.string.studio_raw_48,
            )
            NumericText(
                text = "$durationFormatted · $statusSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
