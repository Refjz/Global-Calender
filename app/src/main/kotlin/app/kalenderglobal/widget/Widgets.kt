package app.kalenderglobal.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.ZoneId

object Widgets {
    fun refreshAll(context: Context) {
        AgendaWidget.refreshAll(context)
        LongWeekendWidget.refreshAll(context)
        MonthWidget.refreshAll(context)
        scheduleMidnight(context)
    }

    /**
     * Widgets only get an hourly update from the system, so "today" and countdowns
     * could stay a day behind until up to an hour past midnight. One inexact alarm
     * just after midnight redraws them on the new day.
     */
    fun scheduleMidnight(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 7, Intent(context, MidnightReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val zone = ZoneId.systemDefault()
        val at = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusSeconds(30).toInstant().toEpochMilli()
        am.cancel(pi)
        am.setAndAllowWhileIdle(AlarmManager.RTC, at, pi)
    }
}

class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Widgets.refreshAll(context)
    }
}
