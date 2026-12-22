package com.fourhand.app.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fourhand.app.MainActivity
import com.fourhand.app.R
import com.fourhand.app.data.ProgressStore
import com.fourhand.app.data.Snapshot
import com.fourhand.app.activeDays
import com.fourhand.app.streakOf
import com.fourhand.app.todayEpoch
import java.io.File
import java.util.Calendar

/** Ежедневное напоминание: AlarmManager без точного времени, пересоздаётся после перезагрузки. */
object Reminder {
    const val ACTION = "com.fourhand.app.REMIND"
    private const val CHANNEL = "reminders"

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1,
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(ctx: Context, hour: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 60_000) add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pending(ctx))
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx))
    }

    fun apply(ctx: Context, on: Boolean, hour: Int) {
        if (on) schedule(ctx, hour) else cancel(ctx)
    }

    /** force = true — пробное уведомление из настроек (показывается всегда). */
    fun show(ctx: Context, snap: Snapshot, force: Boolean) {
        val today = todayEpoch()
        val done = today in activeDays(snap)
        if (!force && done) return

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Напоминания", NotificationManager.IMPORTANCE_DEFAULT))
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return

        val streak = streakOf(snap, today)
        val text = if (streak > 0) "Не прерывайте серию: $streak дн. Достаточно 10 минут." else "10 минут письма на бумаге — и день засчитан."
        val open = PendingIntent.getActivity(
            ctx, 2, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Пора потренировать почерк")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(1001, n)
        } catch (e: SecurityException) {
            // разрешение на уведомления отозвано
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val snap = ProgressStore(File(ctx.filesDir, "progress.json")).load()
        val p = snap.profile
        if (!p.reminderOn) return
        when (intent.action) {
            Reminder.ACTION -> {
                Reminder.show(ctx, snap, false)
                Reminder.schedule(ctx, p.reminderHour) // следующий день
            }
            Intent.ACTION_BOOT_COMPLETED -> Reminder.schedule(ctx, p.reminderHour)
        }
    }
}
