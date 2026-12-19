package id.voca.audio.ui.practice

import id.voca.audio.core.text.asString
import id.voca.audio.core.text.UiText
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import id.voca.audio.R
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.ui.components.NumericText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Penampil referensi yang mengisi seluruh ruang yang diberikan alat di canvas. Tidak membungkus dirinya
 * dengan panel sendiri: kartu alat sudah menjadi bingkainya, dan panel kedua hanya memakan ruang di sel kecil.
 */
@Composable
fun ReferenceViewer(
    referenceType: ReferenceType,
    file: File,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (referenceType) {
            ReferenceType.PDF -> PdfReferenceViewer(file = file)
            ReferenceType.IMAGE -> ImageReferenceViewer(file = file)
            ReferenceType.AUDIO -> AudioReferenceViewer(file = file)
            ReferenceType.VIDEO -> Text(
                text = stringResource(R.string.ref_video_unsupported),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReferenceType.NONE -> Unit
        }
    }
}

@Composable
private fun PdfReferenceViewer(file: File) {
    var pageIndex by remember(file.absolutePath) { mutableIntStateOf(0) }
    var pageCount by remember(file.absolutePath) { mutableIntStateOf(0) }
    var pageBitmap by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var errorMessage by remember(file.absolutePath) { mutableStateOf<UiText?>(null) }

    val renderMutex = remember(file.absolutePath) { Mutex() }

    LaunchedEffect(file.absolutePath, pageIndex) {
        withContext(Dispatchers.IO) {
            renderMutex.withLock {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val count = renderer.pageCount
                            pageCount = count
                            if (count <= 0) {
                                errorMessage = UiText.of(R.string.reference_pdf_empty)
                                return@use
                            }
                            val clampedIdx = pageIndex.coerceIn(0, count - 1)
                            if (clampedIdx != pageIndex) {
                                pageIndex = clampedIdx
                            }
                            renderer.openPage(clampedIdx).use { page ->
                                val targetWidth = 1080
                                val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1).toFloat()
                                val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)
                                val bmp = createBitmap(targetWidth, targetHeight)
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                pageBitmap = bmp
                                errorMessage = null
                            }
                        }
                    }
                }.onFailure { err ->
                    errorMessage = UiText.of(R.string.reference_pdf_render_failed_fmt, err.message.orEmpty())
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        errorMessage?.let { msg ->
            Text(
                text = msg.asString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        // Halaman mengisi sisa tinggi sel dan navigasi selalu menempel di bawah, jadi tidak terdorong
        // keluar oleh halaman yang tinggi (A4 portrait lebih tinggi dari sel L).
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            pageBitmap?.let { bmp ->
                val pageDesc = stringResource(R.string.pa_ref_pdf_page_desc)
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = pageDesc,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (pageCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = pageIndex > 0,
                    onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.ref_pdf_prev),
                        modifier = Modifier.graphicsLayer { scaleX = -1f },
                    )
                }
                NumericText(
                    text = stringResource(R.string.ref_pdf_page_short_fmt, pageIndex + 1, pageCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    enabled = pageIndex < pageCount - 1,
                    onClick = { pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1) },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.ref_pdf_next),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageReferenceViewer(file: File) {
    var bitmap by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var errorMessage by remember(file.absolutePath) { mutableStateOf<UiText?>(null) }

    LaunchedEffect(file.absolutePath) {
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                var sampleSize = 1
                while (maxDim / sampleSize > 1600) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                    ?: error("Unrecognized image format")
            }.onSuccess { decoded ->
                bitmap = decoded
                errorMessage = null
            }.onFailure { err ->
                errorMessage = UiText.of(R.string.reference_image_failed_fmt, err.message.orEmpty())
            }
        }
    }

    errorMessage?.let { msg ->
        Text(
            text = msg.asString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    bitmap?.let { bmp ->
        val imageDesc = stringResource(R.string.pa_ref_image_desc)
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = imageDesc,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun AudioReferenceViewer(file: File) {
    val context = LocalContext.current
    val player = remember(file.absolutePath) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
            }
    }

    var isPlaying by remember(player) { mutableStateOf(false) }
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var durationMs by remember(player) { mutableLongStateOf(0L) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = player.duration
                if (dur > 0L) durationMs = dur
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isPlaying) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration
            if (dur > 0L) durationMs = dur
            delay(if (isPlaying) 200L else 500L)
        }
    }

    // Tata letak ringkas supaya muat di sel S (sekitar 176 x 128 dp): putar/jeda, penggeser, lalu waktu.
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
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
                    painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(if (isPlaying) R.string.reference_audio_pause else R.string.reference_audio_play),
                )
            }
            Slider(
                value = positionMs.toFloat(),
                enabled = durationMs > 0L,
                onValueChange = { target ->
                    val clamped = target.toLong().coerceIn(0L, durationMs.coerceAtLeast(1L))
                    positionMs = clamped
                    player.seekTo(clamped)
                },
                valueRange = 0f..(durationMs.coerceAtLeast(1L)).toFloat(),
                modifier = Modifier.weight(1f),
            )
        }
        NumericText(
            text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
}
