package app.kalenderglobal.reminders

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
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.MainActivity
import app.kalenderglobal.R
import app.kalenderglobal.data.L
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Reminders for events kept on this phone. One inexact alarm is set for the
 * soonest reminder; when it fires, everything due since the last run is
 * shown and the next alarm is set. Inexact alarms need no special permission
 * and a minute or two of slack is fine for a calendar.
 * (Events saved to Google Calendar get Google's own reminders instead.)
 */
object ReminderScheduler {
    private const val CHANNEL = "reminders"
    private const val PREFS = "reminders"
    private val ALL_DAY_TIME: LocalTime = LocalTime.of(9, 0)

    data class Due(val event: LocalEvent, val occurrence: LocalDate, val at: LocalDateTime)

    fun dueTimes(events: List<LocalEvent>, from: LocalDateTime, to: LocalDateTime, hijriOffset: Int): List<Due> =
        events.filter { it.reminderMinutes != null }.flatMap { e ->
            e.occurrences(from.toLocalDate().minusDays(1), to.toLocalDate().plusDays(e.reminderMinutes!! / 1440L + 2), hijriOffset).map { d ->
                val start = e.start?.let(LocalTime::parse) ?: ALL_DAY_TIME
                Due(e, d, d.atTime(start).minusMinutes(e.reminderMinutes!!.toLong()))
            }
        }.filter { it.at.isAfter(from) && !it.at.isAfter(to) }.sortedBy { it.at }

    fun reschedule(context: Context) {
        val app = context.applicationContext as KalenderApp
        val now = LocalDateTime.now()
        val next = dueTimes(app.reminderEvents(), now, now.plusDays(60), app.settings.state.value.hijriOffset).firstOrNull()
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(context)
        am.cancel(pi)
        if (next != null) {
            val ms = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Shows every reminder due since the last run, then schedules the next one. */
    fun fire(context: Context) {
        val app = context.applicationContext as KalenderApp
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = LocalDateTime.now()
        val last = prefs.getString("lastRun", null)?.let(LocalDateTime::parse) ?: now.minusMinutes(15)
        // Don't flood the user with old reminders after the phone was off for days.
        val from = maxOf(last, now.minusHours(6))
        dueTimes(app.reminderEvents(), from, now.plusMinutes(1), app.settings.state.value.hijriOffset)
            .forEach { notify(context, it) }
        prefs.edit().putString("lastRun", now.plusMinutes(1).toString()).apply()
        reschedule(context)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL, L.t("Pengingat acara", "Event reminders"), NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    private fun notify(context: Context, due: Due) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val e = due.event
        val text = e.start?.let { s ->
            val mins = e.reminderMinutes ?: 0
            val whenText = if (mins == 0) L.t("sekarang", "now") else L.t("dalam $mins menit", "in $mins min")
            "${s.take(5)} · $whenText"
        } ?: if ((e.reminderMinutes ?: 0) >= 24 * 60) L.t("Besok", "Tomorrow") else L.allDay
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(e.title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify((e.id + due.occurrence).hashCode(), n)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The alarm can start the app from cold, before contact birthdays are loaded.
        // Load them first, otherwise birthday reminders would be skipped as "already past".
        val pending = goAsync()
        val app = context.applicationContext as KalenderApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ensureBirthdaysLoaded(app)
                ReminderScheduler.fire(context)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Waits for contact birthdays when the feature is on and the list is still empty. */
internal suspend fun ensureBirthdaysLoaded(app: KalenderApp) {
    val s = app.settings.state.value
    if (s.birthdays && s.birthdayReminder && app.birthdays.list.value.isEmpty()) {
        runCatching { withTimeout(8_000) { app.birthdays.reload(true) } }
    }
}

/** Alarms are cleared on reboot and when the clock or time zone changes. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as KalenderApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ensureBirthdaysLoaded(app)
                ReminderScheduler.reschedule(context)
                PrayerAlarms.reschedule(context)
                // Date, time zone or reboot: redraw widgets and set the next midnight refresh.
                Widgets.refreshAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}
