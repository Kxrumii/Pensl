package id.voca.audio.ui.record

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.MicPermissionContent
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.common.rememberMicPermission
import id.voca.audio.ui.components.LevelMeter
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.RecordHeroButton
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaTopBar

@Composable
fun RecordScreen(
    viewModel: RecordViewModel,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mic = rememberMicPermission()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.savedProjectId) { state.savedProjectId?.let(onSaved) }
    KeepScreenOn(enabled = state.recording && !state.paused)
    // Keluar saat merekam harus disengaja: perekam tetap jalan di latar kalau layar ditutup begitu saja.
    BackHandler(enabled = state.recording) { confirmDiscard = true }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = stringResource(R.string.record_title),
            onBack = { if (state.recording) confirmDiscard = true else onBack() },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (!mic.granted && !state.recording) {
                MicPermissionContent(mic)
            } else {
                NumericText(text = durationText(state.elapsedMs), style = MaterialTheme.typography.displayMedium)
                LevelMeter(level = state.level)
                when {
                    state.saving -> Text(stringResource(R.string.record_saving))
                    !state.recording -> {
                        Spacer(Modifier)
                        RecordHeroButton(
                            label = stringResource(R.string.record_start),
                            onClick = {
                                mic.ensureNotifications()
                                viewModel.start()
                            },
                        )
                        Text(
                            text = stringResource(R.string.record_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    else -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        VocaOutlinedButton(onClick = viewModel::togglePause, modifier = Modifier.weight(1f)) {
                            Text(stringResource(if (state.paused) R.string.record_resume else R.string.record_pause))
                        }
                        VocaButton(onClick = viewModel::stop, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.record_stop))
                        }
                    }
                }
            }
            listOfNotNull(state.error, state.warning).forEach { message ->
                Text(
                    text = message.asString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }

    if (confirmDiscard && state.recording) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.record_discard_title)) },
            text = { Text(stringResource(R.string.record_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.cancel()
                    onBack()
                }) { Text(stringResource(R.string.record_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.record_keep)) }
            },
        )
    }
}
