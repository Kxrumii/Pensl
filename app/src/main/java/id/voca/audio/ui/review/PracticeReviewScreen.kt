package id.voca.audio.ui.review

import androidx.compose.ui.text.intl.Locale as ComposeLocale
import id.voca.audio.ui.common.displayLabel
import id.voca.audio.core.text.asString
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import id.voca.audio.R
import id.voca.audio.core.canvas.SessionSummary
import id.voca.audio.core.canvas.TargetStatus
import id.voca.audio.core.data.local.MarkerSource
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.local.ValidatedMarkerType
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.theme.VocaMarkerColors
import id.voca.audio.ui.theme.VocaTokens
import id.voca.dsp.PracticeAudioAnalyzer
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeReviewScreen(
    sessionId: Long,
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onOpenInStudio: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: PracticeReviewViewModel = viewModel(
        key = "practice_review_$sessionId",
        factory = PracticeReviewViewModel.factory(sessionId, container),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val markers by viewModel.markersFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeSession = uiState.session
    val audioFile = uiState.audioFile

    val player = remember(audioFile?.absolutePath) {
        audioFile?.let { file ->
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build()
            ExoPlayer.Builder(context)
                .setAudioAttributes(audioAttributes, true)
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                    prepare()
                }
        }
    }

    var isPlaying by remember(player) { mutableStateOf(false) }
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var playerDurationMs by remember(player) { mutableLongStateOf(0L) }

    LaunchedEffect(player, uiState.playbackSpeed) {
        player?.setPlaybackSpeed(uiState.playbackSpeed)
    }

    DisposableEffect(player) {
        if (player == null) {
            onDispose {}
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    val dur = player.duration
                    if (dur > 0L) playerDurationMs = dur
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
                player.release()
            }
        }
    }

    LaunchedEffect(player, isPlaying) {
        if (player != null) {
            while (true) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (dur > 0L) playerDurationMs = dur
                delay(if (isPlaying) 150L else 500L)
            }
        }
    }

    val totalDurationMs = when {
        playerDurationMs > 0L -> playerDurationMs
        activeSession != null -> activeSession.recordedAudioDurationMs
        else -> 0L
    }
    val waveformPeaks = remember(activeSession?.waveformPeaksCsv) {
        PracticeAudioAnalyzer.csvToPeaks(activeSession?.waveformPeaksCsv)
    }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = activeSession?.title ?: stringResource(R.string.review_title),
            onBack = onNavigateBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            uiState.statusNotice?.let { msg ->
                item {
                    VocaPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        Text(
                            text = msg.asString(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            if (activeSession != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionLabel(text = stringResource(R.string.review_waveform_title))

                        if (audioFile == null || player == null) {
                            Text(
                                text = stringResource(R.string.review_audio_missing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            WaveformWithMarkersCanvas(
                                peaks = waveformPeaks,
                                markers = markers,
                                positionMs = positionMs,
                                durationMs = totalDurationMs,
                            )

                            val seekDesc = stringResource(R.string.pb_seek_desc)
                            Slider(
                                value = positionMs.toFloat(),
                                enabled = totalDurationMs > 0L,
                                onValueChange = { target ->
                                    val clamped = target.toLong().coerceIn(0L, totalDurationMs.coerceAtLeast(1L))
                                    positionMs = clamped
                                    player.seekTo(clamped)
                                },
                                valueRange = 0f..(totalDurationMs.coerceAtLeast(1L)).toFloat(),
                                modifier = Modifier.semantics { contentDescription = seekDesc },
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                NumericText(
                                    text = formatDurationMs(positionMs),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                NumericText(
                                    text = formatDurationMs(totalDurationMs),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                VocaOutlinedButton(
                                    onClick = {
                                        val target = (player.currentPosition - 5_000L).coerceAtLeast(0L)
                                        player.seekTo(target)
                                        positionMs = target
                                    },
                                ) {
                                    Text(text = stringResource(R.string.review_seek_back_5s))
                                }
                                VocaButton(
                                    onClick = {
                                        if (player.isPlaying) {
                                            player.pause()
                                        } else {
                                            if (player.playbackState == Player.STATE_ENDED) {
                                                player.seekTo(0L)
                                            }
                                            player.play()
                                        }
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(if (isPlaying) R.string.studio_ab_pause else R.string.review_play),
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                                VocaOutlinedButton(
                                    onClick = {
                                        val maxMs = totalDurationMs.coerceAtLeast(0L)
                                        val target = (player.currentPosition + 5_000L).coerceAtMost(maxMs)
                                        player.seekTo(target)
                                        positionMs = target
                                    },
                                ) {
                                    Text(text = stringResource(R.string.review_seek_forward_5s))
                                }
                            }

                            Text(
                                text = stringResource(R.string.review_speed_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val numberLocale = ComposeLocale.current.platformLocale
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PracticeReviewViewModel.PLAYBACK_SPEEDS.forEach { speed ->
                                    val speedLabel = if ((speed * 100f).toInt() % 10 == 0) {
                                        String.format(numberLocale, "%.1fx", speed)
                                    } else {
                                        String.format(numberLocale, "%.2fx", speed)
                                    }
                                    FilterChip(
                                        selected = uiState.playbackSpeed == speed,
                                        onClick = { viewModel.setPlaybackSpeed(speed) },
                                        label = { Text(speedLabel) },
                                    )
                                }
                            }
                        }

                        VocaOutlinedButton(
                            onClick = {
                                player?.pause()
                                onOpenInStudio(activeSession.id)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.review_open_studio),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                item {
                    val longPauseCount = markers.count { it.type == ValidatedMarkerType.LONG_PAUSE.name }
                    val targetSec = activeSession.targetDurationSecSnapshot
                    val actualSec = activeSession.recordedAudioDurationMs / 1_000L

                    // Rangkuman datar (label kiri, angka kanan) supaya tidak jadi kartu seragam.
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionLabel(
                            text = stringResource(R.string.review_metrics_title),
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        MetricRow(
                            label = stringResource(R.string.pb_metric_duration),
                            value = formatDurationMs(actualSec * 1_000L),
                        )
                        MetricRow(
                            label = stringResource(R.string.pb_metric_target),
                            value = targetSec?.let { formatDurationMs(it * 1_000L) } ?: "-",
                        )
                        val (targetStatus, targetDelta) = SessionSummary.statusFor(
                            activeSession.recordedAudioDurationMs,
                            targetSec,
                        )
                        targetDelta?.let { delta ->
                            val amount = formatDurationMs(kotlin.math.abs(delta))
                            Text(
                                text = when (targetStatus) {
                                    TargetStatus.OVER -> stringResource(R.string.review_delta_over_fmt, amount)
                                    TargetStatus.UNDER -> stringResource(R.string.review_delta_under_fmt, amount)
                                    else -> stringResource(R.string.review_delta_on_target)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        activeSession.activeSpeakingDurationMs?.let { speakingMs ->
                            val ratioPct = ((activeSession.pauseRatio ?: 0f) * 100f).toInt()
                            MetricRow(
                                label = stringResource(R.string.pb_metric_speaking),
                                value = formatDurationMs(speakingMs),
                            )
                            MetricRow(
                                label = stringResource(R.string.pb_metric_pause_ratio),
                                value = "$ratioPct%",
                            )
                        }
                        MetricRow(
                            label = stringResource(R.string.pb_metric_long_pauses),
                            value = longPauseCount.toString(),
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionLabel(text = stringResource(R.string.pb_marker_count_fmt, markers.size))
                        OutlinedTextField(
                            value = uiState.noteInput,
                            onValueChange = viewModel::updateNoteInput,
                            label = {
                                Text(
                                    text = stringResource(
                                        R.string.review_add_note_label,
                                        formatDurationMs(positionMs),
                                    ),
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        VocaButton(
                            enabled = uiState.noteInput.isNotBlank(),
                            onClick = { viewModel.addTimestampNote(positionMs) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = stringResource(R.string.review_add_note_cta), textAlign = TextAlign.Center)
                        }

                        if (markers.isEmpty()) {
                            Text(
                                text = stringResource(R.string.review_markers_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                val sectionNumberById = markers
                    .filter { it.type == ValidatedMarkerType.SECTION_MARKER.name }
                    .sortedBy { it.timestampMs }
                    .mapIndexed { index, m -> m.id to index + 1 }
                    .toMap()
                items(markers, key = { it.id }, contentType = { "marker" }) { marker ->
                    MarkerItemRow(
                        marker = marker,
                        sectionNumber = sectionNumberById[marker.id],
                        onSeek = {
                            player?.seekTo(marker.timestampMs)
                            positionMs = marker.timestampMs
                        },
                        onDelete = { viewModel.deleteMarker(marker.id) },
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionLabel(text = stringResource(R.string.review_self_rating_label))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            (1..5).forEach { rating ->
                                FilterChip(
                                    selected = uiState.selfRatingInput == rating,
                                    onClick = { viewModel.selectRating(rating) },
                                    label = { Text("$rating ★") },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = uiState.generalNotesInput,
                            onValueChange = viewModel::updateGeneralNotes,
                            label = { Text(stringResource(R.string.review_general_notes_label)) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        VocaButton(
                            onClick = { viewModel.saveEvaluation() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = stringResource(R.string.review_save_notes_cta), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumericText(text = value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun markerColor(type: String): Color = when (type) {
    ValidatedMarkerType.LONG_PAUSE.name -> VocaMarkerColors.longPause(VocaTokens.extras.dark)
    ValidatedMarkerType.USER_NOTE.name -> VocaMarkerColors.userNote(VocaTokens.extras.dark)
    else -> MaterialTheme.colorScheme.secondary
}

@Composable
private fun WaveformWithMarkersCanvas(
    peaks: List<Float>,
    markers: List<TimelineMarkerEntity>,
    positionMs: Long,
    durationMs: Long,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val inactiveBarColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val sectionColor = MaterialTheme.colorScheme.secondary
    val darkTheme = VocaTokens.extras.dark
    val playheadColor = MaterialTheme.colorScheme.onSurface
    val description = stringResource(R.string.pb_waveform_desc_fmt, markers.size)

    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val progressRatio = (positionMs.toFloat() / safeDuration).coerceIn(0f, 1f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .semantics { contentDescription = description },
    ) {
        val midY = size.height / 2f
        val maxHalfHeight = (size.height * 0.42f).coerceAtLeast(4f)

        if (peaks.isNotEmpty()) {
            val stepX = size.width / peaks.size.toFloat()
            val strokeW = (stepX * 0.65f).coerceAtLeast(2f)
            peaks.forEachIndexed { idx, amp ->
                val x = (idx + 0.5f) * stepX
                val barHalf = (amp.coerceIn(0.05f, 1f) * maxHalfHeight)
                val played = (idx.toFloat() / peaks.size.toFloat()) <= progressRatio
                drawLine(
                    color = if (played) barColor else inactiveBarColor,
                    start = Offset(x, midY - barHalf),
                    end = Offset(x, midY + barHalf),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }
        }

        markers.forEach { marker ->
            val mx = ((marker.timestampMs.toFloat() / safeDuration).coerceIn(0f, 1f)) * size.width
            val color = when (marker.type) {
                ValidatedMarkerType.LONG_PAUSE.name -> VocaMarkerColors.longPause(darkTheme)
                ValidatedMarkerType.USER_NOTE.name -> VocaMarkerColors.userNote(darkTheme)
                else -> sectionColor
            }
            drawLine(
                color = color,
                start = Offset(mx, 0f),
                end = Offset(mx, size.height),
                strokeWidth = 3f,
            )
        }

        val playheadX = progressRatio * size.width
        drawLine(
            color = playheadColor,
            start = Offset(playheadX, 0f),
            end = Offset(playheadX, size.height),
            strokeWidth = 4f,
        )
    }
}

@Composable
private fun MarkerItemRow(
    marker: TimelineMarkerEntity,
    sectionNumber: Int?,
    onSeek: () -> Unit,
    onDelete: () -> Unit,
) {
    VocaPanel(
        modifier = Modifier.fillMaxWidth(),
        onClick = onSeek,
        contentPadding = PaddingValues(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(markerColor(marker.type), CircleShape),
            )
            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericText(
                        text = formatDurationMs(marker.timestampMs),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = marker.displayLabel(sectionNumber),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val typeLabel = when (marker.type) {
                    ValidatedMarkerType.USER_NOTE.name -> stringResource(R.string.marker_type_user_note)
                    ValidatedMarkerType.SECTION_MARKER.name -> stringResource(R.string.marker_type_section)
                    ValidatedMarkerType.LONG_PAUSE.name -> stringResource(R.string.marker_type_long_pause)
                    else -> marker.type
                }
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (marker.source == MarkerSource.USER.name) {
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.models_action_delete),
                    )
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
}
