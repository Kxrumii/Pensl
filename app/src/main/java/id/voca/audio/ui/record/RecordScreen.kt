package id.voca.audio.ui.record

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.MicPermissionContent
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.common.rememberMicPermission
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.theme.LocalMotionEnabled
import id.voca.audio.ui.theme.SketchDivider
import id.voca.audio.ui.theme.VocaMotion
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.ui.theme.drawSketchCircle

/**
 * Layar rekam satu halaman bergaya Kertas & Pensil / Papan Tulis & Kapur:
 * timer besar tenang di atas, gelombang suara sketsa bergulir di tengah, dan dock 3 slot tetap
 * di bawah (Buang · Rekam/Jeda/Lanjut · Simpan) agar kontrol tidak pernah melompat saat status berubah.
 */
@Composable
fun RecordScreen(
    viewModel: RecordViewModel,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mic = rememberMicPermission()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.savedProjectId) { state.savedProjectId?.let(onSaved) }
    KeepScreenOn(enabled = state.recording && !state.paused)
    BackHandler(enabled = state.recording) { confirmDiscard = true }

    val isSaving = state.saving || state.savedProjectId != null
    val statusText = stringResource(
        when {
            isSaving -> R.string.record_saving
            state.recording && state.paused -> R.string.record_status_paused
            state.recording -> R.string.record_status_recording
            else -> R.string.record_status_ready
        },
    )

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = stringResource(R.string.record_title),
            onBack = { if (state.recording) confirmDiscard = true else onBack() },
        )

        if (!mic.granted && !state.recording && !isSaving) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                MicPermissionContent(mic)
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
            ) {
                val sideBySide = maxWidth >= 560.dp && maxHeight < 500.dp
                val statusAndSignal: @Composable (Modifier) -> Unit = { m ->
                    Column(
                        modifier = m,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val motionEnabled = LocalMotionEnabled.current
                            val targetDotColor = when {
                                isSaving -> MaterialTheme.colorScheme.secondary
                                state.recording && !state.paused -> VocaTokens.extras.record
                                state.recording && state.paused -> MaterialTheme.colorScheme.outline
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                            val dotColor by animateColorAsState(
                                targetValue = targetDotColor,
                                animationSpec = if (motionEnabled) VocaMotion.standard(VocaMotion.Fast) else snap(),
                                label = "recordDotColor",
                            )
                            val dotAlpha = if (state.recording && !state.paused && motionEnabled) {
                                val pulse = rememberInfiniteTransition(label = "recordDotPulse")
                                pulse.animateFloat(
                                    initialValue = 1f,
                                    targetValue = 0.4f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(durationMillis = 900),
                                        repeatMode = RepeatMode.Reverse,
                                    ),
                                    label = "recordDotAlpha",
                                ).value
                            } else {
                                1f
                            }
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .alpha(dotAlpha)
                                    .background(dotColor, CircleShape),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        NumericText(
                            text = durationText(state.elapsedMs),
                            style = MaterialTheme.typography.displayLarge,
                        )
                        Spacer(Modifier.height(4.dp))
                        LiveSketchWaveform(
                            samples = state.waveformHistory,
                            active = state.recording && !state.paused,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (sideBySide) 96.dp else 156.dp),
                        )
                        if (!state.recording && !isSaving) {
                            Text(
                                text = stringResource(R.string.record_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                        listOfNotNull(state.error, state.warning).forEach { message ->
                            Text(
                                text = message.asString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .padding(horizontal = 24.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }

                val dock: @Composable () -> Unit = {
                    RecordDock(
                        recording = state.recording,
                        paused = state.paused,
                        saving = isSaving,
                        onStart = {
                            mic.ensureNotifications()
                            viewModel.start()
                        },
                        onTogglePause = viewModel::togglePause,
                        onDiscard = { confirmDiscard = true },
                        onStop = viewModel::stop,
                    )
                }

                if (sideBySide) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        statusAndSignal(Modifier.weight(1.3f))
                        Box(modifier = Modifier.weight(0.9f), contentAlignment = Alignment.Center) {
                            dock()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(0.8f))
                        statusAndSignal(Modifier.fillMaxWidth())
                        Spacer(Modifier.weight(1.2f))
                        dock()
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    if (confirmDiscard && state.recording) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.record_discard_title)) },
            text = { Text(stringResource(R.string.record_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.cancel()
                    onBack()
                }) { Text(stringResource(R.string.record_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.record_keep)) }
            },
        )
    }
}

@Composable
private fun LiveSketchWaveform(
    samples: List<Float>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val dark = VocaTokens.extras.dark
    val ink = MaterialTheme.colorScheme.onBackground
    val accent = if (active) VocaTokens.extras.record else MaterialTheme.colorScheme.secondary
    val baselineColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier) {
        SketchDivider(color = baselineColor.copy(alpha = 0.65f), seed = 101)
        Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerY = size.height / 2f
                val headX = size.width * 0.56f
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()), 0f)
                drawLine(
                    color = baselineColor.copy(alpha = 0.65f),
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dash,
                )

                val step = 5.dp.toPx()
                val barW = 2.6.dp.toPx()
                val maxHalf = size.height * 0.42f
                for (i in samples.lastIndex downTo 0) {
                    val distanceFromHead = (samples.lastIndex - i) * step
                    val x = headX - distanceFromHead
                    if (x < -barW) break
                    val amp = samples[i].coerceIn(0f, 1f)
                    val h = (amp * maxHalf * 2f).coerceAtLeast(3.dp.toPx())
                    val isNearHead = distanceFromHead < step * 4
                    val color = if (isNearHead) accent else ink.copy(alpha = if (dark) 0.72f else 0.62f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x - barW / 2f, centerY - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f),
                    )
                }

                // Garis jarum rekam di posisi tulis.
                drawLine(
                    color = accent.copy(alpha = if (active) 0.9f else 0.45f),
                    start = Offset(headX, 6.dp.toPx()),
                    end = Offset(headX, size.height - 6.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        SketchDivider(color = baselineColor.copy(alpha = 0.65f), seed = 102)
    }
}

/** Dock 3 slot tetap sehingga tombol tidak pernah menghilang atau melompat antar status rekam. */
@Composable
private fun RecordDock(
    recording: Boolean,
    paused: Boolean,
    saving: Boolean,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onDiscard: () -> Unit,
    onStop: () -> Unit,
) {
    val dark = VocaTokens.extras.dark
    val ink = MaterialTheme.colorScheme.onBackground
    val recordColor = VocaTokens.extras.record
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = MaterialTheme.colorScheme.onPrimary

    if (saving) {
        Box(modifier = Modifier.height(84.dp), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.record_saving),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val startLabel = stringResource(R.string.record_start)
    val pauseLabel = stringResource(R.string.record_pause)
    val resumeLabel = stringResource(R.string.record_resume)
    val discardLabel = stringResource(R.string.record_discard_desc)
    val stopLabel = stringResource(R.string.record_stop)

    Row(
        modifier = Modifier.height(84.dp).widthIn(max = 320.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        // Slot kiri: Buang
        if (recording) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDiscard)
                    .semantics { contentDescription = discardLabel },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                    drawSketchCircle(center, size.minDimension / 2f - 2.dp.toPx(), ink.copy(alpha = 0.7f), dark, 1.5.dp.toPx(), seed = 11)
                }
                Icon(painterResource(R.drawable.ic_close), contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            }
        } else {
            Spacer(Modifier.size(56.dp))
        }

        // Slot tengah: Rekam -> Jeda / Lanjut (selalu di jangkar yang sama)
        val centerDesc = when {
            !recording -> startLabel
            paused -> resumeLabel
            else -> pauseLabel
        }
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = if (recording) onTogglePause else onStart)
                .semantics { contentDescription = centerDesc },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                val r = size.minDimension / 2f - 2.dp.toPx()
                if (!recording) {
                    drawCircle(recordColor, r - 6.dp.toPx(), center)
                    drawSketchCircle(center, r, ink.copy(alpha = 0.85f), dark, 1.8.dp.toPx(), seed = 21)
                } else {
                    drawCircle(
                        if (paused) recordColor.copy(alpha = 0.14f) else ink.copy(alpha = 0.08f),
                        r - 2.dp.toPx(),
                        center,
                    )
                    drawSketchCircle(center, r, if (paused) recordColor else ink, dark, 1.9.dp.toPx(), seed = 22)
                }
            }
            if (!recording) {
                Box(Modifier.size(16.dp).background(MaterialTheme.colorScheme.background.copy(alpha = 0.9f), CircleShape))
            } else {
                Icon(
                    painter = painterResource(if (paused) R.drawable.ic_mic else R.drawable.ic_pause),
                    contentDescription = null,
                    tint = if (paused) recordColor else ink,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        // Slot kanan: Selesai & simpan
        if (recording) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(primaryBg, CircleShape)
                    .clickable(role = Role.Button, onClick = onStop)
                    .semantics { contentDescription = stopLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = primaryFg, modifier = Modifier.size(26.dp))
            }
        } else {
            Spacer(Modifier.size(56.dp))
        }
    }
}
