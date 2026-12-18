package app.kalenderglobal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.MainActivity
import app.kalenderglobal.R
import app.kalenderglobal.core.holidays.LongWeekend
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Home screen widget: countdown to the next long weekend, plus a bridge-day tip when one is close. */
class LongWeekendWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LongWeekendWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, build(context)) }
        }

        /** The long weekends from [today] on (including one in progress), soonest first. */
        fun upcoming(engine: CalendarEngine, today: LocalDate): List<LongWeekend> =
            (engine.longWeekends(today.year) + engine.longWeekends(today.year + 1))
                .filter { !it.end.isBefore(today) }
                .distinctBy { Triple(it.start, it.end, it.leaveDays) }
                .sortedWith(compareBy({ it.start }, { it.leaveDays.size }))

        private fun range(lw: LongWeekend, locale: Locale): String {
            val f = DateTimeFormatter.ofPattern("d MMM", locale)
            val day = DateTimeFormatter.ofPattern("d", locale)
            val start = if (lw.start.month == lw.end.month) lw.start.format(day) else lw.start.format(f)
            return "$start–${lw.end.format(f)}"
        }

        private fun build(context: Context): RemoteViews {
            val app = context.applicationContext as KalenderApp
            val engine = app.engine()
            val lang = L.lang
            val locale = Locale.getDefault()
            val today = LocalDate.now()
            val views = RemoteViews(context.packageName, R.layout.widget_long_weekend)

            val all = upcoming(engine, today)
            val free = all.firstOrNull { it.leaveDays.isEmpty() }
            val bridge = all.firstOrNull { it.leaveDays.isNotEmpty() && (free == null || !it.start.isAfter(free.start)) }

            if (free != null) {
                val days = ChronoUnit.DAYS.between(today, free.start)
                views.setTextViewText(R.id.lw_label, L.t("Long weekend berikutnya", "Next long weekend"))
                views.setTextViewText(
                    R.id.lw_count,
                    when {
                        days <= 0 -> L.t("Sekarang! 🎉", "Now! 🎉")
                        days == 1L -> L.t("Besok!", "Tomorrow!")
                        else -> L.t("$days hari lagi", "in $days days")
                    },
                )
                views.setTextViewText(
                    R.id.lw_name,
                    free.holidays.first().name(lang) + " · " + range(free, locale) + " (" + free.length + " " + L.days + ")",
                )
            } else {
                // Long weekend finder is off or nothing is found: show the next holiday instead.
                val next = (0L..400L).asSequence().map { today.plusDays(it) }
                    .flatMap { d -> engine.holidaysOn(d).filter { it.isDayOff }.asSequence() }
                    .firstOrNull()
                views.setTextViewText(R.id.lw_label, L.t("Libur berikutnya", "Next holiday"))
                views.setTextViewText(
                    R.id.lw_count,
                    next?.let { h ->
                        val d = ChronoUnit.DAYS.between(today, h.date)
                        if (d == 0L) L.t("Hari ini 🎉", "Today 🎉") else L.t("$d hari lagi", "in $d days")
                    } ?: "–",
                )
                views.setTextViewText(R.id.lw_name, next?.let { it.name(lang) + " · " + it.date.format(DateTimeFormatter.ofPattern("d MMM", locale)) } ?: "")
            }

            if (bridge != null) {
                val leave = bridge.leaveDays.joinToString(", ") { it.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)) }
                views.setTextViewText(
                    R.id.lw_tip,
                    L.t(
                        "💡 Cuti ${bridge.leaveDays.size} hari ($leave) → libur ${bridge.length} hari, ${range(bridge, locale)}",
                        "💡 Take ${bridge.leaveDays.size} day off ($leave) → ${bridge.length} days off, ${range(bridge, locale)}",
                    ),
                )
                views.setViewVisibility(R.id.lw_tip, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.lw_tip, View.GONE)
            }

            val intent = PendingIntent.getActivity(
                context, 2,
                Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_LONG_WEEKENDS),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.lw_root, intent)
            return views
        }
    }
}
