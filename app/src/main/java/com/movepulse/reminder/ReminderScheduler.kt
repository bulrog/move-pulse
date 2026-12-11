package com.movepulse.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.movepulse.AppLanguage
import com.movepulse.MainActivity
import com.movepulse.R
import com.movepulse.data.AppDatabase
import com.movepulse.data.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {
    private const val CHANNEL_ID = "reminder"

    /** Schedules the next daily reminder at [hour]:[minute] (inexact alarm: no special permission needed). */
    fun schedule(context: Context, hour: Int, minute: Int) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(LocalTime.of(hour, minute))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, receiverIntent(context))
    }

    /** Reads the saved time and schedules the next reminder. */
    fun scheduleFromSettings(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val s = AppDatabase.get(app).settingsDao().get() ?: AppSettings()
            schedule(app, s.reminderHour, s.reminderMinute)
        }
    }

    fun showNotification(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val text = AppLanguage.wrap(context)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, text.getString(R.string.notif_channel_reminder), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(text.getString(R.string.app_name))
            .setContentText(text.getString(R.string.notif_reminder))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Silently skipped if POST_NOTIFICATIONS was not granted.
        if (nm.areNotificationsEnabled()) nm.notify(2, n)
    }

    private fun receiverIntent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.showNotification(context)
        ReminderScheduler.scheduleFromSettings(context) // next day
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.scheduleFromSettings(context)
    }
}
