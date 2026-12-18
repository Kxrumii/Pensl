package id.voca.audio.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.voca.audio.R
import id.voca.audio.core.canvas.TargetStatus
import id.voca.audio.core.canvas.formatElapsedMs
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

/**
 * Review satu sesi latihan: ringkasan durasi terhadap target dan daftar take. Pemutaran, kecepatan,
 * catatan, dan marker ada di review tiap take ([PracticeReviewScreen]); layar ini jadi pintu masuknya.
 */
@Composable
fun SessionReviewScreen(
    sessionId: Long,
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onOpenTake: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SessionReviewViewModel = viewModel(
        key = "session_review_$sessionId",
        factory = SessionReviewViewModel.factory(sessionId, container),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.session_review_title), onBack = onNavigateBack)

        if (state.loaded && state.session == null) {
            Text(
                text = stringResource(R.string.session_review_missing),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.session?.let { session ->
                item {
                    val started = remember(session.startedAt) {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(session.startedAt))
                    }
                    val summary = state.summary
                    // Ringkasan dibuat datar (tanpa kartu): tanggal sebagai judul, lalu baris label-nilai.
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.projectTitle?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        NumericText(
                            text = started,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        SummaryRow(stringResource(R.string.pb_metric_takes), summary.takeCount.toString())
                        if (summary.takeCount > 0) {
                            SummaryRow(
                                stringResource(R.string.pb_metric_longest),
                                formatElapsedMs(summary.longestTakeMs),
                            )
                            summary.averageRating?.let {
                                SummaryRow(
                                    stringResource(R.string.pb_metric_rating),
                                    stringResource(R.string.pb_rating_value_fmt, it),
                                )
                            }
                        }
                        summary.targetSec?.let { target ->
                            SummaryRow(
                                stringResource(R.string.pb_metric_target),
                                formatElapsedMs(target * 1_000L),
                            )
                        }
                        summary.deltaMs?.let { delta ->
                            val amount = formatElapsedMs(abs(delta))
                            val text = when (summary.status) {
                                TargetStatus.OVER -> stringResource(R.string.session_review_over_fmt, amount)
                                TargetStatus.UNDER -> stringResource(R.string.session_review_under_fmt, amount)
                                else -> stringResource(R.string.session_review_on_target)
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }

            if (state.loaded && state.takes.isEmpty() && state.session != null) {
                item {
                    Text(
                        text = stringResource(R.string.session_review_no_takes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(state.takes, key = { it.id }, contentType = { "take" }) { take ->
                TakeCard(take = take, onOpen = { onOpenTake(take.id) })
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumericText(text = value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun TakeCard(take: RecordingSessionEntity, onOpen: () -> Unit) {
    VocaPanel(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.session_review_take_fmt, take.takeIndex ?: 1),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            NumericText(
                text = formatElapsedMs(take.recordedAudioDurationMs),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        take.selfRating?.let {
            Text(
                text = stringResource(R.string.session_review_take_rating_fmt, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        VocaOutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(
                text = stringResource(R.string.session_review_open_take),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
