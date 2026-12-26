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
import app.kalenderglobal.core.ramadan.Prayer
import app.kalenderglobal.core.ramadan.PrayerTimes
import app.kalenderglobal.core.ramadan.Ramadan
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.formatTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

fun prayerName(p: Prayer): String = when (p) {
    Prayer.SUBUH -> L.t("Subuh", "Fajr")
    Prayer.TERBIT -> L.t("Terbit", "Sunrise")
    Prayer.DZUHUR -> L.t("Dzuhur", "Dhuhr")
    Prayer.ASHAR -> L.t("Ashar", "Asr")
    Prayer.MAGHRIB -> "Maghrib"
    Prayer.ISYA -> L.t("Isya", "Isha")
}

/**
 * One alarm for the next prayer time of the chosen city (opt-in module "prayer_times").
 * When it rings a notification is shown and the following prayer is scheduled.
 */
object PrayerAlarms {
    private const val CHANNEL = "prayer"

    private fun engine(app: KalenderApp): CalendarEngine = app.engine()

    fun enabled(app: KalenderApp): Boolean {
        val s = app.settings.state.value
        return s.prayerNotify && s.countries.any { s.isOn(it, "prayer_times") }
    }

    /** The next prayer (sunrise excluded) after [now], looking into tomorrow if needed. */
    fun next(engine: CalendarEngine, now: LocalDateTime): Pair<Prayer, LocalDateTime>? {
        val city = engine.ramadanCity
        val zone = ZoneId.of(city.zone)
        for (k in 0..1) {
            val day = now.toLocalDate().plusDays(k.toLong())
            val inRamadan = Ramadan.currentOrNext(day, engine.settings.hijriOffset)?.contains(day) == true
            val p = PrayerTimes.dailyForCity(day, city, inRamadan) ?: continue
            val after = if (k == 0) now.toLocalTime() else java.time.LocalTime.MIN
            p.next(after)?.let { (prayer, t) ->
                // City times are in the city's zone; convert to the phone's zone for the alarm.
                val at = day.atTime(t).atZone(zone).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
                return prayer to at
            }
        }
        return null
    }

    private fun intent(context: Context, prayer: Prayer?): PendingIntent = PendingIntent.getBroadcast(
        context, 11, Intent(context, PrayerReceiver::class.java).apply { prayer?.let { putExtra("prayer", it.name) } },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun reschedule(context: Context) {
        val app = context.applicationContext as KalenderApp
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(intent(context, null))
        if (!enabled(app)) return
        val (prayer, at) = next(engine(app), LocalDateTime.now()) ?: return
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Exact when the phone allows it; otherwise a minute or two late is acceptable.
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, intent(context, prayer)) }
                .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, intent(context, prayer)) }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, intent(context, prayer))
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, L.t("Waktu sholat", "Prayer times"), NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    fun notify(context: Context, prayer: Prayer) {
        val app = context.applicationContext as KalenderApp
        if (!enabled(app)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val engine = engine(app)
        val city = engine.ramadanCity
        val time = PrayerTimes.dailyForCity(LocalDate.now(ZoneId.of(city.zone)), city)?.times?.get(prayer)
        val open = PendingIntent.getActivity(
            context, 12, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_PRAYER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(L.t("Waktunya sholat ", "Time for ") + prayerName(prayer))
            .setContentText(listOfNotNull(time?.let { formatTime(it, engine.use24h) }, city.name).joinToString(" · "))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(9000 + prayer.ordinal, n) }
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("prayer")?.let { runCatching { Prayer.valueOf(it) }.getOrNull() }?.let {
            PrayerAlarms.notify(context, it)
        }
        PrayerAlarms.reschedule(context)
    }
}
