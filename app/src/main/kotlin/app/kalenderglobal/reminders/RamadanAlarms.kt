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
import app.kalenderglobal.core.ramadan.FastingAlarm
import app.kalenderglobal.core.ramadan.FastingAlarms
import app.kalenderglobal.core.ramadan.PrayerTimes
import app.kalenderglobal.core.ramadan.Ramadan
import app.kalenderglobal.data.AppSettings
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.formatTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Sahur and buka notifications during Ramadan, for the chosen city. Both are off until the
 * user switches them on in the Ramadan screen. Like [PrayerAlarms], one alarm is set at a time.
 */
object RamadanAlarms {
    /** Sahur and buka get their own channels, so their sound can be set apart in system settings. */
    private const val CHANNEL_SAHUR = "sahur"
    private const val CHANNEL_BUKA = "buka"

    private fun kinds(s: AppSettings): Set<FastingAlarm> =
        if (s.countries.none { s.isOn(it, "ramadan") }) emptySet()
        else setOfNotNull(FastingAlarm.SAHUR.takeIf { s.sahurNotify }, FastingAlarm.BUKA.takeIf { s.bukaNotify })

    /** True when the buka notification covers [date], so the Maghrib prayer one can stay quiet. */
    fun bukaRingsOn(s: AppSettings, date: LocalDate): Boolean =
        FastingAlarm.BUKA in kinds(s) && Ramadan.currentOrNext(date, s.hijriOffset)?.contains(date) == true

    private fun intent(context: Context, next: FastingAlarms.Next?): PendingIntent = PendingIntent.getBroadcast(
        context, 13,
        Intent(context, RamadanReceiver::class.java).apply {
            next?.let { putExtra("kind", it.kind.name); putExtra("date", it.times.date.toString()) }
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun reschedule(context: Context) {
        val app = context.applicationContext as KalenderApp
        val s = app.settings.state.value
        context.getSystemService(AlarmManager::class.java)?.cancel(intent(context, null))
        val kinds = kinds(s)
        if (kinds.isEmpty()) return
        val next = FastingAlarms.next(ZonedDateTime.now(), app.engine().ramadanCity, kinds, s.sahurMinutes, s.hijriOffset) ?: return
        Alarms.set(context, next.at, intent(context, next))
    }

    private fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_SAHUR, L.t("Sahur", "Sahur (suhoor)"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_BUKA, L.t("Buka puasa", "Iftar"), NotificationManager.IMPORTANCE_HIGH))
    }

    fun notify(context: Context, kind: FastingAlarm, date: LocalDate) {
        val app = context.applicationContext as KalenderApp
        val s = app.settings.state.value
        if (kind !in kinds(s)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(context)
        val engine = app.engine()
        val city = engine.ramadanCity
        val times = PrayerTimes.forCity(date, city) ?: return
        val imsak = formatTime(times.imsak, engine.use24h)
        val maghrib = formatTime(times.maghrib, engine.use24h)
        val zone = ZoneId.of(city.zone)
        val (title, text) = when (kind) {
            FastingAlarm.SAHUR -> {
                // The alarm can ring late (phone off, battery saver): count from now, and skip it after imsak.
                val left = java.time.Duration.between(ZonedDateTime.now(), date.atTime(times.imsak).atZone(zone)).plusSeconds(30).toMinutes()
                if (left <= 0) return
                L.t("🌙 Waktunya sahur", "🌙 Time for sahur") to
                    L.t("Imsak $imsak, $left menit lagi · ${city.name}", "Imsak $imsak, in $left min · ${city.name}")
            }
            FastingAlarm.BUKA -> L.t("🌇 Waktunya buka puasa", "🌇 Time for iftar") to
                L.t("Maghrib $maghrib · ${city.name}. Selamat berbuka!", "Maghrib $maghrib · ${city.name}. Enjoy your iftar!")
        }
        val open = PendingIntent.getActivity(
            context, 14, Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_RAMADAN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, if (kind == FastingAlarm.SAHUR) CHANNEL_SAHUR else CHANNEL_BUKA)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(9100 + kind.ordinal, n) }
    }
}

class RamadanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra("kind")?.let { runCatching { FastingAlarm.valueOf(it) }.getOrNull() }
        val date = intent.getStringExtra("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (kind != null && date != null) RamadanAlarms.notify(context, kind, date)
        RamadanAlarms.reschedule(context)
    }
}
