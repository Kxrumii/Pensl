package id.voca.audio.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.settings.DefaultNoiseReductionModel
import id.voca.audio.core.settings.NoiseReductionPreferences
import id.voca.audio.ui.components.NavRow
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.theme.VocaTokens
import kotlinx.coroutines.launch

/**
 * Pengaturan Noise Reduction: memilih model bawaan untuk "Bersihkan otomatis" dan pintasan ke
 * layar kelola model (unduh/hapus). Model yang belum diunduh tetap boleh dipilih; unduhannya
 * ditawarkan saat dibutuhkan di layar Perbaiki suara.
 */
@Composable
fun NoiseReductionSettingsScreen(
    preferences: NoiseReductionPreferences,
    modelManager: AiModelManager,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected by preferences.defaultModel.collectAsState(initial = DefaultNoiseReductionModel)
    val models by modelManager.observeModels().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val readyModels = models.filter { it.status == ModelDownloadStatus.READY }.map { it.spec.model }.toSet()

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_nr_section), onBack = onBack)
        Column(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NavRow(
                title = stringResource(R.string.settings_nr_manage),
                summary = stringResource(R.string.settings_nr_models_desc),
                onClick = onOpenModels,
            )
            SettingsDivider()
            Text(
                text = stringResource(R.string.settings_nr_default_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.settings_nr_default_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DenoiserModel.entries.forEach { model ->
                ModelChoice(
                    model = model,
                    selected = model == selected,
                    ready = model in readyModels,
                    onSelect = { scope.launch { preferences.setDefaultModel(model) } },
                )
            }
        }
    }
}

@Composable
private fun ModelChoice(
    model: DenoiserModel,
    selected: Boolean,
    ready: Boolean,
    onSelect: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = VocaTokens.extras.panelShape
    val borderColor = if (selected) scheme.primary else scheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = model.displayName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(model.subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    if (ready) R.string.models_status_ready else R.string.models_status_not_downloaded,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = if (ready) scheme.primary else scheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check_circle),
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
