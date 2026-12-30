package app.kalenderglobal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.MainActivity
import app.kalenderglobal.R
import app.kalenderglobal.data.L
import app.kalenderglobal.data.UiEvent
import app.kalenderglobal.data.expand
import app.kalenderglobal.shared.expandShared
import app.kalenderglobal.ui.formatTime
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Home screen widget: today's date in every enabled calendar, next holiday and upcoming events. */
class AgendaWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AgendaWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, build(context)) }
        }

        private fun build(context: Context): RemoteViews {
            val app = context.applicationContext as KalenderApp
            val engine = app.engine()
            val lang = L.lang
            val locale = Locale.getDefault()
            val today = LocalDate.now()
            val views = RemoteViews(context.packageName, R.layout.widget_agenda)

            views.setTextViewText(R.id.widget_day, today.dayOfMonth.toString())
            views.setTextViewText(
                R.id.widget_weekday,
                today.dayOfWeek.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.uppercase() } + ", " +
                    today.month.getDisplayName(TextStyle.FULL, locale) + " " + today.year,
            )
            val shift = engine.settings.shift?.shiftOn(today)
            val shiftText = shift?.let { "🧑‍🏭 " + if (it.isOff) it.name else "${it.name} ${it.start}–${it.end}" }
            views.setTextViewText(
                R.id.widget_alt,
                (listOfNotNull(shiftText) + engine.altLabels(today, lang).map { it.long }).joinToString(" · "),
            )

            val todayHolidays = engine.holidaysOn(today).filter { it.isDayOff }
            val next = if (todayHolidays.isNotEmpty()) todayHolidays.first() else
                (0L..400L).asSequence().map { today.plusDays(it) }
                    .flatMap { d -> engine.holidaysOn(d).filter { it.isDayOff }.asSequence() }
                    .firstOrNull()
            views.setTextViewText(
                R.id.widget_holiday,
                when {
                    next == null -> ""
                    next.date == today -> "🔴 " + next.name(lang)
                    else -> "🔴 " + next.name(lang) + " · " + next.date.format(DateTimeFormatter.ofPattern("d MMM", locale))
                },
            )

            val end = today.plusDays(7)
            val events: List<UiEvent> = (
                app.events.events.value.expand(today, end, engine.settings.hijriOffset) +
                    app.shared.events.value.expandShared(today, end, engine.settings.hijriOffset) +
                    (if (engine.settings.deviceSync) app.deviceCalendar.events(today, end) else emptyList()) +
                    (if (engine.settings.birthdays) app.birthdays.events(today, end) else emptyList())
                )
                .filter { !it.date.isBefore(today) && !it.date.isAfter(end) }
                .sortedWith(compareBy({ it.date }, { it.start }))
                .take(4)
            views.setTextViewText(
                R.id.widget_events,
                if (events.isEmpty()) L.noEvents else events.joinToString("\n") { e ->
                    val day = if (e.date == today) "" else e.date.format(DateTimeFormatter.ofPattern("EEE d", locale)) + " "
                    val time = e.start?.let { formatTime(it, engine.use24h) + " " } ?: ""
                    "$day$time${e.title}"
                },
            )

            val intent = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, intent)
            return views
        }
    }
}
