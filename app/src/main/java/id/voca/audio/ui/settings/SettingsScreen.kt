package id.voca.audio.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.ui.components.NavRow
import id.voca.audio.ui.components.VocaTopBar

/**
 * Pengaturan sebagai hub: empat baris yang masing-masing membuka satu sub-layar, sehingga
 * layar akar tetap ringkas dan tidak perlu di-scroll.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenNoiseReduction: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            NavRow(
                title = stringResource(R.string.settings_appearance),
                summary = stringResource(R.string.settings_appearance_summary),
                onClick = onOpenAppearance,
            )
            SettingsDivider()
            NavRow(
                title = stringResource(R.string.settings_nr_section),
                summary = stringResource(R.string.settings_nr_summary),
                onClick = onOpenNoiseReduction,
            )
            SettingsDivider()
            NavRow(
                title = stringResource(R.string.settings_storage),
                summary = stringResource(R.string.settings_storage_summary),
                onClick = onOpenStorage,
            )
            SettingsDivider()
            NavRow(
                title = stringResource(R.string.settings_about),
                summary = stringResource(R.string.settings_about_summary),
                onClick = onOpenAbout,
            )
        }
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
