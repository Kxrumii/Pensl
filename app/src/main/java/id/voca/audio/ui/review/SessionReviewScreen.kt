package id.voca.audio.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.voca.audio.R
import id.voca.audio.core.canvas.TargetStatus
import id.voca.audio.core.canvas.formatElapsedMs
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.di.AppContainer
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

/**
 * Review satu sesi latihan: ringkasan durasi terhadap target dan daftar take. Pemutaran, kecepatan,
 * catatan, dan marker ada di review tiap take ([PracticeReviewScreen]); layar ini jadi pintu masuknya.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                Column {
                    Text(stringResource(R.string.session_review_title))
                    state.projectTitle?.let {
                        Text(
                            text = it,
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
        )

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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.session?.let { session ->
                item {
                    val started = remember(session.startedAt) {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(session.startedAt))
                    }
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = started, style = MaterialTheme.typography.titleMedium)
                            val summary = state.summary
                            Text(
                                text = stringResource(R.string.session_review_takes_fmt, summary.takeCount),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (summary.takeCount > 0) {
                                Text(
                                    text = stringResource(R.string.session_review_longest_fmt, formatElapsedMs(summary.longestTakeMs)),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                summary.averageRating?.let {
                                    Text(
                                        text = stringResource(R.string.session_review_rating_fmt, it),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            summary.targetSec?.let { target ->
                                Text(
                                    text = stringResource(R.string.session_review_target_fmt, formatElapsedMs(target * 1_000L)),
                                    style = MaterialTheme.typography.bodyMedium,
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
                                )
                            }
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

            items(state.takes, key = { it.id }) { take ->
                TakeCard(take = take, onOpen = { onOpenTake(take.id) })
            }
        }
    }
}

@Composable
private fun TakeCard(take: RecordingSessionEntity, onOpen: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.session_review_take_fmt, take.takeIndex ?: 1),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.session_review_take_duration_fmt, formatElapsedMs(take.recordedAudioDurationMs)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                take.selfRating?.let {
                    Text(
                        text = stringResource(R.string.session_review_take_rating_fmt, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Button(onClick = onOpen) { Text(stringResource(R.string.session_review_open_take)) }
        }
    }
}
