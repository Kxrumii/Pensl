package id.voca.audio.ui.export

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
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
    val selectedPreset = state.presets.firstOrNull { it.settings == state.settings }
    selectedPreset?.builtin?.let { builtin ->
        Text(
            text = stringResource(builtin.descRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (selectedPreset != null && selectedPreset.builtin == null) {
        TextButton(onClick = { form.deletePreset(selectedPreset.name) }) {
            Text(stringResource(R.string.export_delete_preset_fmt, selectedPreset.name))
        }
    }
}

@Composable
fun ExportTextField(
    value: String,
    onChange: (String) -> Unit,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    @StringRes hint: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(stringResource(it)) } },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        modifier = modifier.fillMaxWidth(),
    )
}
