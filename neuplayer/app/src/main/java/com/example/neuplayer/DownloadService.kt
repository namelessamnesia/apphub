package com.example.neuplayer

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Держит процесс живым, пока идёт скачивание, и показывает ход в уведомлении. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Скачивание", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID, note())
        if (intent?.action == CANCEL) PlayerController.kept?.cancelLinkDownload()
        if (lock == null) lock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "neu:download").apply { acquire(60 * 60 * 1000L) }
        watch?.cancel()
        watch = scope.launch {
            while (PlayerController.kept?.dlBusy == true) {
                nm.notify(ID, note())
                delay(700)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun note(): Notification {
        val c = PlayerController.kept
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, DownloadService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Скачивание")
            .setContentText(c?.dlStatus.orEmpty())
            .setProgress(100, ((c?.dlProgress ?: 0f) * 100).toInt(), false)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Отменить", stop).build())
            .build()
    }

    /** Android 15 ограничивает такие службы по времени. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        PlayerController.kept?.cancelLinkDownload()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        lock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "download"
        private const val ID = 77
        private const val CANCEL = "com.example.neuplayer.CANCEL_DOWNLOAD"
        fun start(ctx: Context) {
            try { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) } catch (_: Exception) { }
        }
    }
}
