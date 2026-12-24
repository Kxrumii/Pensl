package id.voca.audio.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.settings.AppearanceRepository
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.ResolvedStyle
import id.voca.audio.ui.theme.ThemeMode
import id.voca.audio.ui.theme.ThemeStyle
import id.voca.audio.ui.theme.VocaPalettes
import id.voca.audio.ui.theme.VocaTokens
import kotlinx.coroutines.launch

/**
 * Pengaturan Tampilan: mode terang/gelap dan gaya tema (Auto, Studio, Paper).
 * Perubahan langsung berlaku dan tersimpan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    repository: AppearanceRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance by repository.appearance.collectAsState(initial = Appearance())
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_appearance), onBack = onBack)
        Column(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.settings_mode),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val modes = listOf(
                    ThemeMode.SYSTEM to R.string.settings_mode_system,
                    ThemeMode.LIGHT to R.string.settings_mode_light,
                    ThemeMode.DARK to R.string.settings_mode_dark,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = appearance.mode == mode,
                            onClick = { scope.launch { repository.setMode(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                            // Warna sudah membedakan pilihan aktif; ikon centang hanya membuat label sempit terpotong.
                            icon = {},
                        ) {
                            Text(text = stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ThemeOption(
                    title = stringResource(R.string.settings_theme_auto),
                    description = stringResource(R.string.settings_theme_auto_desc),
                    selected = appearance.style == ThemeStyle.AUTO,
                    swatches = autoSwatches(),
                    onSelect = { scope.launch { repository.setStyle(ThemeStyle.AUTO) } },
                )
                ThemeOption(
                    title = stringResource(R.string.settings_theme_studio),
                    description = stringResource(R.string.settings_theme_studio_desc),
                    selected = appearance.style == ThemeStyle.STUDIO,
                    swatches = styleSwatches(ResolvedStyle.STUDIO),
                    onSelect = { scope.launch { repository.setStyle(ThemeStyle.STUDIO) } },
                )
                ThemeOption(
                    title = stringResource(R.string.settings_theme_paper),
                    description = stringResource(R.string.settings_theme_paper_desc),
                    selected = appearance.style == ThemeStyle.PAPER,
                    swatches = styleSwatches(ResolvedStyle.PAPER),
                    onSelect = { scope.launch { repository.setStyle(ThemeStyle.PAPER) } },
                )
            }
        }
    }
}

@Composable
private fun ThemeOption(
    title: String,
    description: String,
    selected: Boolean,
    swatches: List<Color>,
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
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            swatches.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(color, CircleShape)
                        .border(1.dp, scheme.outline, CircleShape),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = description, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

/** Tiga titik warna contoh sebuah gaya pada mode (terang/gelap) yang sedang dipakai. */
@Composable
private fun styleSwatches(style: ResolvedStyle): List<Color> {
    val palette = VocaPalettes.of(style, VocaTokens.extras.dark)
    return listOf(palette.background, palette.primary, palette.secondary)
}

/** Auto: titik Paper (terang) lalu Studio (gelap), karena memilih salah satu bergantung mode. */
@Composable
private fun autoSwatches(): List<Color> =
    listOf(VocaPalettes.PaperLight.background, VocaPalettes.StudioDark.background, VocaPalettes.StudioDark.primary)

