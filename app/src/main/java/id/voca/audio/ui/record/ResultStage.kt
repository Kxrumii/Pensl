package id.voca.audio.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.AbSource
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.StudioProcessingCoordinator
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton

/**
 * Langkah Hasil: ringkasan singkat cara pemrosesannya, pemutar dengan pilihan Asli atau Hasil,
 * lalu simpan sebagai M4A atau WAV. Angka teknis pemrosesan tidak ditampilkan.
 */
@Composable
internal fun ResultStage(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    canExport: Boolean,
    onSaveM4a: () -> Unit,
    onSaveWav: () -> Unit,
    onEnhanceAgain: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.abPlayer.selectSource(AbSource.STUDIO) }
    val session = uiState.activeSession
    val mode = modeOf(
        hasResult = true,
        modelId = session?.appliedDenoiserModelId,
        dspPreset = session?.appliedDspPreset,
        noDspMarker = StudioProcessingCoordinator.DSP_NONE,
    )
    val modelName = session?.appliedDenoiserModelId?.let { modelId ->
        runCatching { DenoiserModel.valueOf(modelId).displayName }.getOrNull()
    } ?: ""
    val summary = when (mode) {
        EnhanceMode.AUTO -> stringResource(R.string.result_summary_auto_fmt, modelName)
        EnhanceMode.POLISH_ONLY -> stringResource(R.string.result_summary_polish)
        EnhanceMode.NR_ONLY -> stringResource(R.string.result_summary_nr_fmt, modelName)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(text = summary, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

        SourceToggle(viewModel)
        RecordPlayer(player = viewModel.abPlayer, waveformPeaksCsv = session?.waveformPeaksCsv)

        VocaButton(onClick = onSaveM4a, enabled = canExport, modifier = Modifier.fillMaxWidth()) {
            Icon(painter = painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.record_save_m4a),
                modifier = Modifier.padding(start = 6.dp),
                textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VocaOutlinedButton(onClick = onSaveWav, enabled = canExport, modifier = Modifier.weight(1f)) {
                Icon(painter = painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(R.string.record_save_wav),
                    modifier = Modifier.padding(start = 6.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        TextButton(onClick = onEnhanceAgain, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.result_enhance_again))
        }
    }
}

/** Pilihan Asli atau Hasil. Hanya komponen ini yang membaca sumber aktif pemutar. */
@Composable
private fun SourceToggle(viewModel: RecordStudioSessionViewModel) {
    val state by viewModel.abPlayer.state.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = state.activeSource == AbSource.ORIGINAL,
            enabled = state.isLoaded,
            onClick = { viewModel.abPlayer.selectSource(AbSource.ORIGINAL) },
            label = { Text(stringResource(R.string.result_compare_original)) },
        )
        FilterChip(
            selected = state.activeSource == AbSource.STUDIO,
            enabled = state.isLoaded,
            onClick = { viewModel.abPlayer.selectSource(AbSource.STUDIO) },
            label = { Text(stringResource(R.string.result_compare_enhanced)) },
        )
    }
}
