package id.voca.audio.core.audio.export

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.DocumentsContract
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
 * Menjaga ekspor tetap hidup saat aplikasi di belakang atau layar mati. Pekerjaannya dijalankan
 * [ExportCoordinator]; service ini hanya mengangkat proses ke foreground, menampilkan progres, dan menyediakan
 * tombol Batal.
 *
 * Tipe service: `mediaProcessing | dataSync` di Android 15+, `dataSync` di bawahnya. `mediaProcessing` sendirian
 * ditolak sistem di emulator Android 17, jadi keduanya selalu dikirim bersama (#104).
 */
class ExportService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId = 0
    private var lastNotifyAtMs = 0L
    private var lastPercent = -1
    private var lastIndex = -1

    private val coordinator: ExportCoordinator
        get() = (application as VocaApplication).container.exportCoordinator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == ACTION_CANCEL) {
            coordinator.cancel()
            if (observeJob == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!promoteToForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        acquireWakeLock()
        if (observeJob == null) {
            observeJob = scope.launch { coordinator.state.collect(::show) }
        } else {
            show(coordinator.state.value)
        }
        return START_NOT_STICKY
    }

    private fun show(state: ExportState) {
        when (state) {
            is ExportState.Running -> updateProgress(state)
            is ExportState.Done -> finish(summary(state.results))
            is ExportState.Cancelled -> finish(
                if (state.byTimeout) {
                    terminal(R.string.export_notif_timeout_title, R.string.export_notif_timeout_text)
                } else {
                    null
                },
            )
            ExportState.Idle -> finish(null)
        }
    }

    // Tanpa izin notifikasi (Android 13+), notify() tidak menampilkan apa pun. Ekspor tetap jalan.
    @SuppressLint("MissingPermission")
    private fun updateProgress(state: ExportState.Running) {
        val percent = (state.progress * 100).toInt()
        val now = SystemClock.elapsedRealtime()
        // Berkas berikutnya selalu ditampilkan, walau persennya sama atau terlalu cepat.
        if (state.index == lastIndex && (percent == lastPercent || now - lastNotifyAtMs < MIN_NOTIFY_INTERVAL_MS)) return
        lastIndex = state.index
        lastPercent = percent
        lastNotifyAtMs = now
        runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, progressNotification(state)) }
    }

    private fun summary(results: List<JobResult>): Notification {
        val failed = results.count { it.failure != null }
        return when {
            results.size > 1 -> terminal(
                if (failed == results.size) R.string.export_notif_failed_title else R.string.export_notif_done_title,
                getString(R.string.export_notif_batch_done_fmt, results.size - failed, results.size),
            )
            failed == 1 -> terminal(R.string.export_notif_failed_title, R.string.export_notif_failed_text)
            else -> terminal(R.string.export_notif_done_title, R.string.export_notif_done_text)
        }
    }

    /** Menutup foreground; [notification] hanya ditampilkan bila aplikasi sedang tidak terlihat. */
    @SuppressLint("MissingPermission")
    private fun finish(notification: Notification?) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        releaseWakeLock()
        lastPercent = -1
        lastIndex = -1
        if (notification != null && !AppVisibility.isVisible) {
            runCatching { NotificationManagerCompat.from(this).notify(RESULT_NOTIFICATION_ID, notification) }
        }
        stopSelf(lastStartId)
    }

    private fun promoteToForeground(): Boolean = try {
        ensureChannel()
        val notification = progressNotification(coordinator.state.value as? ExportState.Running)
        val type = foregroundTypeFor(Build.VERSION.SDK_INT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // ServiceCompat memotong tipe ke bit yang dikenalnya dan menjatuhkan mediaProcessing di API 35+,
            // jadi tipe lengkap diberikan langsung ke framework.
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        }
        true
    } catch (e: Exception) {
        // Ekspor tetap berjalan di scope aplikasi, hanya tanpa perlindungan foreground.
        Log.e(TAG, "Gagal naik ke foreground", e)
        false
    }

    /** Android 15+: batas waktu `mediaProcessing` habis. Service wajib berhenti segera. */
    override fun onTimeout(startId: Int, fgsType: Int) = handleTimeout()

    /** Android 14: batas waktu `dataSync`. */
    override fun onTimeout(startId: Int) = handleTimeout()

    private fun handleTimeout() {
        coordinator.cancelByTimeout()
        finish(terminal(R.string.export_notif_timeout_title, R.string.export_notif_timeout_text))
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.export_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.export_channel_desc) }
        manager.createNotificationChannel(channel)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun progressNotification(state: ExportState.Running?): Notification {
        val percent = ((state?.progress ?: 0f) * 100).toInt()
        val text = if (state != null && state.count > 1) {
            getString(R.string.export_notif_batch_fmt, state.index + 1, state.count, percent)
        } else {
            getString(R.string.export_notif_text_fmt, percent)
        }
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, ExportService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_export)
            .setContentTitle(getString(R.string.export_notif_title))
            .setContentText(text)
            .setProgress(100, percent, false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent())
            .addAction(0, getString(R.string.library_cancel), cancel)
            .build()
    }

    private fun terminal(title: Int, text: Int): Notification = terminal(title, getString(text))

    private fun terminal(title: Int, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_export)
            .setContentTitle(getString(title))
            .setContentText(text)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voca:export").apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VocaExport"
        private const val CHANNEL_ID = "voca_processing_channel"
        private const val NOTIFICATION_ID = 4802
        private const val RESULT_NOTIFICATION_ID = 4803
        private const val ACTION_CANCEL = "id.voca.audio.action.CANCEL_EXPORT"
        private const val MIN_NOTIFY_INTERVAL_MS = 700L
        private const val WAKE_LOCK_TIMEOUT_MS = 3L * 60L * 60L * 1000L

        /**
         * [readUris] dan [writeUris] ikut dikirim supaya izin aksesnya bertahan selama service hidup, walau layar
         * yang menerimanya sudah ditutup. Bila izin tidak bisa diteruskan, service tetap dimulai tanpanya.
         */
        fun start(context: Context, readUris: List<String>, writeUris: List<String>): Result<Unit> {
            val started = runCatching {
                ContextCompat.startForegroundService(context, intent(context, readUris.map(Uri::parse), grantFlags(write = false, folder = false)))
            }.recoverCatching {
                ContextCompat.startForegroundService(context, Intent(context, ExportService::class.java))
            }.map { }
            // Izin tulis dikirim terpisah: flag berlaku untuk seluruh ClipData, sedangkan sumber hanya boleh dibaca.
            // Folder butuh izin awalan supaya berkas di dalamnya ikut terbuka; dokumen tunggal tidak bisa memberikannya.
            val (folders, documents) = writeUris.map(Uri::parse).partition { DocumentsContract.isTreeUri(it) }
            for ((uris, folder) in listOf(folders to true, documents to false)) {
                if (uris.isEmpty()) continue
                runCatching { context.startService(intent(context, uris, grantFlags(write = true, folder = folder))) }
            }
            return started
        }

        private fun intent(context: Context, uris: List<Uri>, flags: Int): Intent {
            val intent = Intent(context, ExportService::class.java)
            val content = uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
            if (content.isNotEmpty()) {
                val clip = ClipData.newRawUri("", content.first())
                content.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                intent.clipData = clip
                intent.addFlags(flags)
            }
            return intent
        }
    }
}

/** Flag izin URI yang diteruskan ke service. */
internal fun grantFlags(write: Boolean, folder: Boolean): Int {
    var flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
    if (write) flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    if (folder) flags = flags or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
    return flags
}

/**
 * Tipe foreground service menurut versi Android: `mediaProcessing or dataSync` di API 35+, `dataSync` di API 29
 * sampai 34, dan tanpa tipe di bawahnya (tipe belum dikenal sebelum API 29).
 */
@SuppressLint("InlinedApi") // tiap konstanta hanya dipakai di versi yang mengenalnya
internal fun foregroundTypeFor(sdkInt: Int): Int = when {
    sdkInt >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    sdkInt >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    else -> 0
}
