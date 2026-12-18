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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.settings.AppearanceRepository
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.ResolvedStyle
import id.voca.audio.ui.theme.ThemeMode
import id.voca.audio.ui.theme.ThemeStyle
import id.voca.audio.ui.theme.VocaPalettes
import id.voca.audio.ui.theme.VocaTokens
import kotlinx.coroutines.launch

/**
 * Pengaturan: tampilan (mode terang/gelap dan gaya tema), pintasan ke model Noise Reduction,
 * dan keterangan aplikasi. Perubahan tampilan langsung berlaku dan tersimpan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: AppearanceRepository,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance by repository.appearance.collectAsState(initial = Appearance())
    val scope = rememberCoroutineScope()
    var showLicenses by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel(text = stringResource(R.string.settings_appearance))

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
                        ) {
                            Text(text = stringResource(label), maxLines = 1)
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

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel(text = stringResource(R.string.settings_nr_section))
                VocaPanel(onClick = onOpenModels, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.models_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.settings_nr_models_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel(text = stringResource(R.string.settings_about))
                val context = LocalContext.current
                val versionName = remember {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull().orEmpty()
                }
                Text(
                    text = stringResource(R.string.settings_version_fmt, versionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VocaPanel(onClick = { showLicenses = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.settings_font_licenses), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.settings_font_licenses_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showLicenses) {
        val context = LocalContext.current
        val text = remember {
            context.resources.openRawResource(R.raw.font_licenses).bufferedReader().use { it.readText() }
        }
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(stringResource(R.string.settings_font_licenses)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(text = text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text(stringResource(R.string.settings_close)) }
            },
        )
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

