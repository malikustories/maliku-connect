package com.minicoy.connect.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.minicoy.connect.MainActivity
import com.minicoy.connect.R
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Prayer reminders without any server: one alarm for the next chosen prayer; when it fires it
 * shows the notification and sets the alarm for the one after. Re-armed after a reboot or a
 * change of clock or time zone, and whenever the settings change.
 */
object PrayerReminders {
    private const val CHANNEL = "prayer"
    private const val REQUEST = 4401

    fun reschedule(context: Context) {
        val store = PrayerSettingsStore(context)
        val s = store.settings.value
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = pendingIntent(context, null, null)
        alarms.cancel(pending)
        if (s.reminders.isEmpty()) return

        // Find the next reminder moment that's still ahead.
        val now = LocalDateTime.now(PrayerCalculator.ZONE)
        var target: Pair<Prayer, LocalDateTime>? = null
        for (day in 0..2) {
            val date = now.toLocalDate().plusDays(day.toLong())
            val times = store.times(date)
            for (p in Prayer.entries) {
                if (p !in s.reminders) continue
                val at = date.atTime(times[p]!!).minusMinutes(s.minutesBefore.toLong())
                if (at.isAfter(now)) { target = p to at; break }
            }
            if (target != null) break
        }
        val (prayer, at) = target ?: return
        val millis = at.atZone(PrayerCalculator.ZONE).toInstant().toEpochMilli()
        val intent = pendingIntent(context, prayer, at)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        } else {
            // Without exact-alarm permission Android may deliver it a few minutes late.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        }
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun exactAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pendingIntent(context: Context, prayer: Prayer?, at: LocalDateTime?): PendingIntent {
        val i = Intent(context, PrayerAlarmReceiver::class.java).setAction("com.minicoy.connect.PRAYER")
        if (prayer != null) i.putExtra("prayer", prayer.name)
        if (at != null) i.putExtra("at", at.toString())
        return PendingIntent.getBroadcast(context, REQUEST, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    internal fun show(context: Context, prayer: Prayer, minutesBefore: Int) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Prayer times", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders for the prayers you choose"
            })
        }
        if (!canNotify(context)) return
        val time = PrayerSettingsStore(context).times(LocalDateTime.now(PrayerCalculator.ZONE).toLocalDate())[prayer]
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (prayer == Prayer.Sunrise) "Sunrise" else if (minutesBefore > 0) "${prayer.label} in $minutesBefore minutes" else "Time for ${prayer.label}"
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Minicoy · ${time?.format(DateTimeFormatter.ofPattern("h:mm a")) ?: ""}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try { NotificationManagerCompat.from(context).notify(5000 + prayer.ordinal, n) } catch (_: SecurityException) { }
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = intent.getStringExtra("prayer")?.let { runCatching { Prayer.valueOf(it) }.getOrNull() }
        if (prayer != null) PrayerReminders.show(context, prayer, PrayerSettingsStore(context).settings.value.minutesBefore)
        PrayerReminders.reschedule(context)
    }
}

/** Alarms are wiped by a reboot, and a clock or time-zone change moves the times. */
class PrayerRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = PrayerReminders.reschedule(context)
}
