package id.voca.audio.ui.export

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R

/** Preset ekspor, dengan tombol hapus untuk preset buatan sendiri yang sedang dipakai. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportPresetRow(state: ExportFormState, form: ExportViewModel) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.presets.forEach { preset ->
            FilterChip(
                selected = preset.settings == state.settings,
                onClick = { form.applyPreset(preset) },
                label = { Text(preset.builtin?.let { stringResource(it.nameRes) } ?: preset.name) },
            )
        }
    }
    state.presets.firstOrNull { it.builtin == null && it.settings == state.settings }?.let { preset ->
        TextButton(onClick = { form.deletePreset(preset.name) }) {
            Text(stringResource(R.string.export_delete_preset_fmt, preset.name))
        }
    }
}

@Composable
fun ExportTextField(value: String, onChange: (String) -> Unit, @StringRes label: Int, @StringRes hint: Int? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(stringResource(it)) } },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
