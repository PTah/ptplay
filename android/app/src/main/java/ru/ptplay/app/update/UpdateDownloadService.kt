package ru.ptplay.app.update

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import ru.ptplay.app.AppLog
import ru.ptplay.app.MainActivity
import ru.ptplay.app.R
import java.io.File
import kotlin.concurrent.thread

class UpdateDownloadService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val version = intent?.getStringExtra(EXTRA_VERSION).orEmpty()
        val url = intent?.getStringExtra(EXTRA_URL).orEmpty()
        val sha = intent?.getStringExtra(EXTRA_SHA)
        if (version.isBlank() || url.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val notification = notification("Загрузка обновления $version", 0, indeterminate = true)
        if (Build.VERSION.SDK_INT >= 29) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        acquireWakeLock()
        if (worker?.isAlive == true) return START_REDELIVER_INTENT
        UpdateDownloadHub.start(version)
        worker = thread(name = "ptplay-update") {
            val info = UpdateInfo(version = version, url = url, sha256 = sha, mandatory = false, note = null)
            val result = runCatching {
                UpdateClient().download(info, cacheDir) { read, total ->
                    UpdateDownloadHub.progress(read, total)
                    val percent = if (total > 0) ((read * 100) / total).toInt().coerceIn(0, 100) else 0
                    notify(notification("Загрузка обновления $version: $percent%", percent, indeterminate = total <= 0))
                }
            }
            result.fold(
                onSuccess = { apk ->
                    AppLog.i("update downloaded ${apk.absolutePath}")
                    UpdateDownloadHub.success(apk.absolutePath, version)
                    notify(notification("Обновление $version скачано. Нажмите, чтобы установить.", 100, indeterminate = false))
                },
                onFailure = { err ->
                    AppLog.e("update download failed", err)
                    val message = err.message ?: "Не удалось скачать обновление"
                    UpdateDownloadHub.fail(message)
                    notify(notification(message, 0, indeterminate = false))
                },
            )
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
        return START_REDELIVER_INTENT
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ptplay:update").apply {
            setReferenceCounted(false)
            acquire(30 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Обновления", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }

    private fun notification(text: String, percent: Int, indeterminate: Boolean): Notification {
        val launch = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("ptplay")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(UpdateDownloadHub.state.value.busy)
            .setContentIntent(launch)
            .setProgress(100, percent, indeterminate)
            .build()
    }

    private fun notify(notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "ptplay-update"
        private const val NOTIFICATION_ID = 42
        const val EXTRA_VERSION = "version"
        const val EXTRA_URL = "url"
        const val EXTRA_SHA = "sha"

        fun start(context: Context, info: UpdateInfo) {
            val intent = Intent(context, UpdateDownloadService::class.java)
                .putExtra(EXTRA_VERSION, info.version)
                .putExtra(EXTRA_URL, info.url)
                .putExtra(EXTRA_SHA, info.sha256)
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun apkFile(cacheDir: File): File = File(cacheDir, "ptplay-update.apk")
    }
}
