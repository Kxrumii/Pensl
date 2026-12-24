package id.voca.audio.ui.export

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.export.BitDepth
import id.voca.audio.core.audio.export.ChannelMode
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportOptions
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.LoudnessTarget
import id.voca.audio.ui.components.SectionLabel

/**
 * Format dan kualitas, dengan pengaturan lain di bagian "Lanjutan". [advanced] ditaruh di bawahnya (metadata dan
 * pola nama, yang berbeda antara project dan converter).
 */
@Composable
fun ExportSettingsForm(
    settings: ExportSettings,
    codecs: List<ExportCodec>,
    onChange: (ExportSettings) -> Unit,
    modifier: Modifier = Modifier,
    showSourceChannel: Boolean = true,
    advanced: @Composable ColumnScope.() -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val codec = settings.codec

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.export_section_format))
        Choices(codecs, codec, { it.name }) { onChange(settings.copy(codec = it)) }

        val bitrates = ExportOptions.bitrates(codec)
        if (codec == ExportCodec.MP3) {
            SectionLabel(stringResource(R.string.export_mp3_mode))
            Choices(
                listOf<Int?>(null) + ExportOptions.vbrQualities,
                settings.vbrQuality,
                { q ->
                    if (q == null) stringResource(R.string.export_mp3_cbr) else stringResource(R.string.export_mp3_vbr_fmt, q)
                },
            ) { onChange(settings.copy(vbrQuality = it)) }
        }
        if (bitrates.isNotEmpty() && (codec != ExportCodec.MP3 || settings.vbrQuality == null)) {
            SectionLabel(stringResource(R.string.export_bitrate))
            Choices(bitrates, settings.bitrateKbps, { it.toString() }) { onChange(settings.copy(bitrateKbps = it)) }
        }

        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.export_advanced_hide else R.string.export_advanced))
        }
        if (!expanded) return@Column

        val depths = ExportOptions.bitDepths(codec)
        if (depths.size > 1) {
            SectionLabel(stringResource(R.string.export_bit_depth))
            Choices(depths, settings.bitDepth, { depth ->
                stringResource(
                    when (depth) {
                        BitDepth.PCM16 -> R.string.export_bits_16
                        BitDepth.PCM24 -> R.string.export_bits_24
                        BitDepth.FLOAT32 -> R.string.export_bits_float
                    },
                )
            }) { onChange(settings.copy(bitDepth = it)) }
        }

        SectionLabel(stringResource(R.string.export_sample_rate))
        Choices(listOf(0) + ExportOptions.sampleRates(codec), settings.sampleRateHz, { rate ->
            if (rate == 0) {
                stringResource(R.string.export_rate_source)
            } else {
                stringResource(R.string.export_rate_fmt, (rate / 1_000.0).toString().removeSuffix(".0"))
            }
        }) { onChange(settings.copy(sampleRateHz = it)) }

        SectionLabel(stringResource(R.string.export_channels))
        if (showSourceChannel) {
            Choices(ChannelMode.entries, settings.channels, { mode ->
                stringResource(
                    when (mode) {
                        ChannelMode.SOURCE -> R.string.export_channels_keep
                        ChannelMode.STEREO -> R.string.export_stereo
                        ChannelMode.MONO -> R.string.export_mono
                    },
                )
            }) { onChange(settings.copy(channels = it)) }
        } else {
            val effective = if (settings.channels == ChannelMode.MONO) ChannelMode.MONO else ChannelMode.STEREO
            Choices(listOf(ChannelMode.STEREO, ChannelMode.MONO), effective, { mode ->
                stringResource(if (mode == ChannelMode.MONO) R.string.export_mono else R.string.export_stereo)
            }) { onChange(settings.copy(channels = it)) }
        }

        SectionLabel(stringResource(R.string.export_loudness))
        Choices(LoudnessTarget.entries, settings.loudness, { target ->
            stringResource(
                when (target) {
                    LoudnessTarget.NONE -> R.string.export_loudness_off
                    LoudnessTarget.PODCAST -> R.string.export_loudness_podcast
                    LoudnessTarget.STREAMING -> R.string.export_loudness_streaming
                    LoudnessTarget.BROADCAST -> R.string.export_loudness_broadcast
                },
            )
        }) { target ->
            // Tanpa target, limiter yang tadinya ikut menyala dimatikan lagi.
            val ceiling = if (target == LoudnessTarget.NONE) null else settings.ceilingDbtp
            onChange(settings.copy(loudness = target, ceilingDbtp = ceiling))
        }

        SectionLabel(stringResource(R.string.export_true_peak))
        // Dengan target loudness, limiter selalu ada.
        val ceilings = if (settings.loudness == LoudnessTarget.NONE) listOf(null, -1.0, -2.0) else listOf(-1.0, -2.0)
        Choices(ceilings, settings.ceilingDbtp, { ceiling ->
            if (ceiling == null) {
                stringResource(R.string.export_true_peak_off)
            } else {
                stringResource(R.string.export_dbtp_fmt, ceiling.toInt())
            }
        }) { onChange(settings.copy(ceilingDbtp = it)) }

        advanced()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}
