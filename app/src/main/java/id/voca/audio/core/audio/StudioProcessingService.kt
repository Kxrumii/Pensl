package id.voca.audio.core.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import id.voca.audio.AppVisibility
import id.voca.audio.MainActivity
import id.voca.audio.R
import id.voca.audio.VocaApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service yang menjaga pemrosesan Studio tetap hidup saat VOCA dipindah ke latar belakang
 * atau layar mati. Pekerjaannya sendiri dijalankan [StudioProcessingCoordinator]; service ini hanya
 * mengangkat proses ke foreground, menampilkan progres, dan menyediakan tombol Batal.
 *
 * Tipe service: `mediaProcessing | dataSync` di Android 15+, dan `dataSync` saja di bawahnya.
 * `mediaProcessing` sendirian ditolak sistem di emulator Android 17 (InvalidForegroundServiceTypeException,
 * "type none"), sedangkan gabungan dengan `dataSync` diterima, jadi keduanya selalu dikirim bersama.
 * Keduanya dibatasi sistem sekitar 6 jam per 24 jam; lewat dari itu [onTimeout] menghentikan proses.
 */
class StudioProcessingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifyAtMs = 0L
    // Kunci notifikasi memakai per mil (0..1000) supaya bar progres bergerak tiap beberapa detik, bukan tiap 1%.
    // Di HiOS, pembekuan aplikasi dilepas selama notifikasi progres terlihat bergerak.
    private var lastNotifiedKey: Pair<ProcessingStage, Int?>? = null
    private var lastLoggedKey: Pair<ProcessingStage, Int?>? = null

    private val coordinator: StudioProcessingCoordinator
        get() = (application as VocaApplication).container.studioProcessing

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            Log.i(TAG, "Batal diminta dari notifikasi")
            coordinator.cancel()
            return START_NOT_STICKY
        }
        if (!promoteToForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        acquireWakeLock()
        Log.i(TAG, "Service naik ke foreground (sdk=${Build.VERSION.SDK_INT}, tipe=0x${foregroundType().toString(16)})")
        if (observeJob == null) observeJob = scope.launch { observe() }
        return START_NOT_STICKY
    }

    private suspend fun observe() {
        coordinator.state.collect { state ->
            logState(state)
            when (state) {
                is StudioProcessingState.Running -> updateProgress(state)
                is StudioProcessingState.Done -> finish(terminalNotification(R.string.proc_notif_done_title, R.string.proc_notif_done_text))
                is StudioProcessingState.Failed -> finish(terminalNotification(R.string.proc_notif_failed_title, R.string.proc_notif_failed_text))
                is StudioProcessingState.Cancelled -> finish(
                    if (state.byTimeout) {
                        terminalNotification(R.string.proc_notif_timeout_title, R.string.proc_notif_timeout_text)
                    } else {
                        null
                    },
                )
                StudioProcessingState.Idle -> finish(null)
            }
        }
    }

    /** Mencatat perubahan tahap dan tiap kelipatan 10% saja, supaya logcat tetap ringkas. */
    private fun logState(state: StudioProcessingState) {
        when (state) {
            is StudioProcessingState.Running -> {
                val stage = state.progress.stage
                val decile = state.progress.percent?.div(10)
                val key = stage to decile
                if (key != lastLoggedKey) {
                    lastLoggedKey = key
                    Log.i(TAG, "Berjalan: tahap=$stage persen=${state.progress.percent ?: "?"} app_terlihat=${AppVisibility.isVisible}")
                }
            }
            is StudioProcessingState.Done -> Log.i(TAG, "Selesai")
            is StudioProcessingState.Failed -> Log.w(TAG, "Gagal: ${state.error}")
            is StudioProcessingState.Cancelled -> Log.i(TAG, "Dibatalkan (timeout=${state.byTimeout})")
            StudioProcessingState.Idle -> Log.i(TAG, "Idle")
        }
    }

    // Tanpa izin notifikasi (Android 13+), notify() tidak menampilkan apa pun. Proses tetap jalan.
    @SuppressLint("MissingPermission")
    private fun updateProgress(state: StudioProcessingState.Running) {
        val key = state.progress.stage to state.progress.permille
        val now = SystemClock.elapsedRealtime()
        val stageChanged = lastNotifiedKey?.first != key.first
        if (key == lastNotifiedKey || (!stageChanged && now - lastNotifyAtMs < MIN_NOTIFY_INTERVAL_MS)) return
        lastNotifiedKey = key
        lastNotifyAtMs = now
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildProgressNotification(state.progress))
        }
    }

    /** Menutup foreground; [terminal] hanya ditampilkan bila aplikasi sedang tidak terlihat. */
    @SuppressLint("MissingPermission")
    private fun finish(terminal: Notification?) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        releaseWakeLock()
        if (terminal != null && !AppVisibility.isVisible) {
            runCatching { NotificationManagerCompat.from(this).notify(RESULT_NOTIFICATION_ID, terminal) }
        }
        stopSelf()
    }

    private fun promoteToForeground(): Boolean {
        return try {
            ensureChannel()
            val current = coordinator.state.value
            val progress = (current as? StudioProcessingState.Running)?.progress
                ?: ProcessingProgress(ProcessingStage.ANALYZING, 0f)
            val notification = buildProgressNotification(progress)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                // ServiceCompat.startForeground memotong tipe ke bit yang dikenalnya dan menjatuhkan
                // mediaProcessing (0x2000) di API 35+, jadi tipe lengkap diberikan langsung ke framework.
                startForeground(NOTIFICATION_ID, notification, foregroundType())
            } else {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType())
            }
            true
        } catch (e: Exception) {
            // Pemrosesan tetap berjalan di scope aplikasi, hanya tanpa perlindungan foreground.
            Log.e(TAG, "Gagal naik ke foreground", e)
            false
        }
    }

    private fun foregroundType(): Int = foregroundTypeFor(Build.VERSION.SDK_INT)

    /** Android 15+: dipanggil saat batas waktu `mediaProcessing` habis. Service wajib berhenti segera. */
    override fun onTimeout(startId: Int, fgsType: Int) = handleTimeout()

    /** Android 14: batas waktu `dataSync`. */
    override fun onTimeout(startId: Int) = handleTimeout()

    private fun handleTimeout() {
        Log.w(TAG, "onTimeout dari sistem, proses dihentikan")
        coordinator.cancelByTimeout()
        finish(terminalNotification(R.string.proc_notif_timeout_title, R.string.proc_notif_timeout_text))
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.proc_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.proc_channel_desc) }
        manager.createNotificationChannel(channel)
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildProgressNotification(progress: ProcessingProgress): Notification {
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, StudioProcessingService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stage = getString(progress.stage.labelRes())
        val percent = progress.percent
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_processing)
            .setContentTitle(getString(R.string.proc_notif_title))
            .setContentText(if (percent != null) getString(R.string.proc_notif_text_fmt, stage, percent) else stage)
            .setProgress(PROGRESS_MAX, progress.permille ?: 0, progress.permille == null)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent())
            .addAction(0, getString(R.string.proc_notif_cancel), cancelIntent)
            .build()
    }

    private fun terminalNotification(titleRes: Int, textRes: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_processing)
            .setContentTitle(getString(titleRes))
            .setContentText(getString(textRes))
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voca:studio-processing").apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        Log.i(TAG, "Service berhenti")
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VocaStudio"
        private const val CHANNEL_ID = "voca_processing_channel"
        private const val NOTIFICATION_ID = 4802
        private const val RESULT_NOTIFICATION_ID = 4803
        private const val ACTION_CANCEL = "id.voca.audio.action.CANCEL_STUDIO_PROCESSING"
        private const val MIN_NOTIFY_INTERVAL_MS = 700L
        private const val PROGRESS_MAX = 1000
        private const val WAKE_LOCK_TIMEOUT_MS = 3L * 60L * 60L * 1000L

        fun start(context: Context): Result<Unit> = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, StudioProcessingService::class.java))
        }
    }
}

/**
 * Tipe foreground service menurut versi Android: `mediaProcessing or dataSync` di API 35+, `dataSync` di API 29 sampai 34,
 * dan tanpa tipe di bawahnya (tipe belum dikenal sebelum API 29).
 */
internal fun foregroundTypeFor(sdkInt: Int): Int = when {
    sdkInt >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    sdkInt >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    else -> 0
}
