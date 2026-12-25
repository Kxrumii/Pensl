package id.voca.audio.core.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import id.voca.audio.MainActivity
import id.voca.audio.R

/**
 * Foreground Service mikrofon agar perekaman 48 kHz tetap stabil saat layar terkunci atau app di background.
 */
class MicrophoneRecordingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_PAUSED -> {
                val isPaused = intent.getBooleanExtra(EXTRA_PAUSED, false)
                if (!promoteToForeground(isPaused = isPaused)) return START_NOT_STICKY
            }
            else -> {
                if (!promoteToForeground(isPaused = false)) return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Mengembalikan false bila sistem menolak foreground service (mis. izin mikrofon belum diberikan
     * atau start dari latar belakang tidak diizinkan). Kegagalan dilaporkan lewat [startFailures]
     * agar tidak membuat proses crash dan pengguna bisa diberi tahu.
     */
    private fun promoteToForeground(isPaused: Boolean): Boolean {
        return try {
            ensureNotificationChannel()
            val notification = buildNotification(isPaused = isPaused)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: Exception) {
            _startFailures.tryEmit(e)
            stopSelf()
            false
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        // Dipanggil ulang tiap start: createNotificationChannel memperbarui nama dan deskripsi
        // channel yang sudah ada, jadi teksnya ikut bahasa sistem saat ini.
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = getString(if (isPaused) R.string.notif_title_paused else R.string.notif_title_recording)
        val text = getString(if (isPaused) R.string.notif_text_paused else R.string.notif_text_recording)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "voca_recording_channel"
        private const val NOTIFICATION_ID = 4801

        private const val ACTION_START = "id.voca.audio.action.START_RECORDING_FGS"
        private const val ACTION_UPDATE_PAUSED = "id.voca.audio.action.UPDATE_PAUSED_FGS"
        private const val ACTION_STOP = "id.voca.audio.action.STOP_RECORDING_FGS"
        private const val EXTRA_PAUSED = "extra_paused"

        private val _startFailures = MutableSharedFlow<Throwable>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

        /** Kegagalan service saat naik ke foreground (terjadi setelah [start] berhasil dikirim). */
        val startFailures: SharedFlow<Throwable> = _startFailures.asSharedFlow()

        fun start(context: Context): Result<Unit> = runCatching {
            val intent = Intent(context, MicrophoneRecordingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun updatePaused(context: Context, paused: Boolean) {
            val intent = Intent(context, MicrophoneRecordingService::class.java).apply {
                action = ACTION_UPDATE_PAUSED
                putExtra(EXTRA_PAUSED, paused)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Berhenti lewat perintah, bukan `stopService`: perintahnya antre sesudah perintah mulai, jadi service yang
         * belum sempat naik ke foreground tidak dimatikan lebih dulu (itu membuat aplikasi crash).
         */
        fun stop(context: Context) {
            val intent = Intent(context, MicrophoneRecordingService::class.java).apply { action = ACTION_STOP }
            runCatching { context.startService(intent) }
                .onFailure { runCatching { context.stopService(intent) } }
        }
    }
}
