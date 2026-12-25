package id.voca.audio.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.BuildConfig
import id.voca.audio.R
import id.voca.audio.ui.components.NavRow
import id.voca.audio.ui.components.PenslStickman
import id.voca.audio.ui.components.StickmanPose
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.models.ModelLicensesDialog

private const val PRIVACY_POLICY_URL = "https://kxrumii.github.io/Pensl/PRIVACY_POLICY"

/** Tentang: versi, kebijakan privasi, serta lisensi font, model Noise Reduction, dan encoder MP3. */
@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showFontLicenses by remember { mutableStateOf(false) }
    var showEngineLicenses by remember { mutableStateOf(false) }
    var showModelLicenses by remember { mutableStateOf(false) }
    var showLameLicense by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_about), onBack = onBack)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.about_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.settings_version_fmt, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.settings_privacy_policy),
                        summary = stringResource(R.string.settings_privacy_policy_desc),
                        onClick = { runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) } },
                    )
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.models_license_cta),
                        summary = stringResource(R.string.settings_model_licenses_desc),
                        onClick = { showModelLicenses = true },
                    )
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.settings_font_licenses),
                        summary = stringResource(R.string.settings_font_licenses_desc),
                        onClick = { showFontLicenses = true },
                    )
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.settings_engine_licenses),
                        summary = stringResource(R.string.settings_engine_licenses_desc),
                        onClick = { showEngineLicenses = true },
                    )
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.settings_lame_license),
                        summary = stringResource(R.string.settings_lame_license_desc),
                        onClick = { showLameLicense = true },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                PenslStickman(
                    pose = StickmanPose.SITTING_DRAWING,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 12.dp, bottom = 4.dp)
                        .size(128.dp),
                )
            }
        }
    }

    if (showLameLicense) {
        LameLicenseDialog(onDismiss = { showLameLicense = false })
    }
    if (showModelLicenses) {
        ModelLicensesDialog(onDismiss = { showModelLicenses = false })
    }
    if (showEngineLicenses) {
        val resources = LocalResources.current
        val text = remember(resources) {
            resources.openRawResource(R.raw.engine_licenses).bufferedReader().use { it.readText() }
        }
        AlertDialog(
            onDismissRequest = { showEngineLicenses = false },
            title = { Text(stringResource(R.string.settings_engine_licenses)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(text = text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showEngineLicenses = false }) { Text(stringResource(R.string.settings_close)) }
            },
        )
    }
    if (showFontLicenses) {
        val resources = LocalResources.current
        val text = remember(resources) {
            resources.openRawResource(R.raw.font_licenses).bufferedReader().use { it.readText() }
        }
        AlertDialog(
            onDismissRequest = { showFontLicenses = false },
            title = { Text(stringResource(R.string.settings_font_licenses)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(text = text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showFontLicenses = false }) { Text(stringResource(R.string.settings_close)) }
            },
        )
    }
}
