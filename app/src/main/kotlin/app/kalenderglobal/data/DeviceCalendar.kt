package app.kalenderglobal.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import app.kalenderglobal.core.recurrence.Recurrence
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.TimeZone

data class DeviceCalendarInfo(val id: Long, val name: String, val account: String, val color: Int, val writable: Boolean)

/**
 * Two-way sync with Google Calendar through Android's calendar provider: the
 * Google account's sync adapter moves changes to and from the cloud, so the
 * app needs no Google sign-in or API key of its own.
 */
class DeviceCalendar(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun calendars(): List<DeviceCalendarInfo> {
        if (!hasPermission()) return emptyList()
        val proj = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE,
        )
        val out = mutableListOf<DeviceCalendarInfo>()
        context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(5) == 0) continue
                out += DeviceCalendarInfo(
                    id = c.getLong(0),
                    name = c.getString(1) ?: "?",
                    account = c.getString(2) ?: "",
                    color = c.getInt(3),
                    writable = c.getInt(4) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                )
            }
        }
        return out
    }

    /** Event instances (recurring ones expanded) between [from] and [to] inclusive. */
    fun events(from: LocalDate, to: LocalDate): List<UiEvent> {
        if (!hasPermission()) return emptyList()
        val zone = ZoneId.systemDefault()
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.VISIBLE,
        )
        val out = mutableListOf<UiEvent>()
        runCatching {
            context.contentResolver.query(uri, proj, null, null, CalendarContract.Instances.BEGIN)?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(7) == 0) continue
                    val id = c.getLong(0)
                    val title = c.getString(1).orEmpty().ifBlank { "(—)" }
                    val b = c.getLong(2)
                    val e = c.getLong(3)
                    val allDay = c.getInt(4) == 1
                    val color = c.getInt(5)
                    val cal = c.getString(6)
                    if (allDay) {
                        // All-day events are stored at UTC midnight.
                        val s = Instant.ofEpochMilli(b).atZone(ZoneOffset.UTC).toLocalDate()
                        val last = Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1)
                        var d = s
                        var n = 0
                        while (!d.isAfter(last) && n < 62) {
                            out += UiEvent("dev:$id:$b:$d", title, d, null, null, EventSource.DEVICE, color, cal)
                            d = d.plusDays(1); n++
                        }
                    } else {
                        val s = LocalDateTime.ofInstant(Instant.ofEpochMilli(b), zone)
                        val f = LocalDateTime.ofInstant(Instant.ofEpochMilli(e), zone)
                        var d = s.toLocalDate()
                        var n = 0
                        while (!d.isAfter(f.toLocalDate()) && n < 62) {
                            if (d == f.toLocalDate() && f.toLocalTime() == LocalTime.MIDNIGHT && d != s.toLocalDate()) break
                            val st = if (d == s.toLocalDate()) s.toLocalTime() else LocalTime.MIDNIGHT
                            val en = if (d == f.toLocalDate()) f.toLocalTime() else LocalTime.MAX
                            out += UiEvent("dev:$id:$b:$d", title, d, st, en, EventSource.DEVICE, color, cal)
                            d = d.plusDays(1); n++
                        }
                    }
                }
            }
        }
        return out.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
    }

    fun insert(
        calendarId: Long,
        title: String,
        date: LocalDate,
        start: LocalTime?,
        end: LocalTime?,
        recurrence: Recurrence? = null,
        reminderMinutes: Int? = null,
        /** Last day (inclusive) of an event over several days. */
        endDate: LocalDate? = null,
    ): Long? {
        val extraDays = endDate?.let { ChronoUnit.DAYS.between(date, it) }?.coerceAtLeast(0) ?: 0L
        if (!hasPermission()) return null
        val rrule = recurrence?.toRRule()
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            val durationMs: Long
            if (start == null) {
                val ms = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                durationMs = (extraDays + 1) * 24L * 3600 * 1000
                put(CalendarContract.Events.DTSTART, ms)
                put(CalendarContract.Events.ALL_DAY, 1)
                put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                if (rrule == null) put(CalendarContract.Events.DTEND, ms + durationMs)
            } else {
                val zone = ZoneId.systemDefault()
                val s = date.atTime(start).atZone(zone)
                var e = date.plusDays(extraDays).atTime(end ?: start.plusHours(1)).atZone(zone)
                if (!e.isAfter(s)) e = e.plusDays(1)
                durationMs = e.toInstant().toEpochMilli() - s.toInstant().toEpochMilli()
                put(CalendarContract.Events.DTSTART, s.toInstant().toEpochMilli())
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                if (rrule == null) put(CalendarContract.Events.DTEND, e.toInstant().toEpochMilli())
            }
            if (rrule != null) {
                // Repeating events use RRULE + DURATION instead of DTEND.
                put(CalendarContract.Events.RRULE, rrule)
                put(CalendarContract.Events.DURATION, if (start == null) "P${extraDays + 1}D" else "PT${durationMs / 60000}M")
            }
            if (reminderMinutes != null) put(CalendarContract.Events.HAS_ALARM, 1)
        }
        val id = runCatching {
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)?.lastPathSegment?.toLong()
        }.getOrNull() ?: return null
        if (reminderMinutes != null) {
            runCatching {
                context.contentResolver.insert(
                    CalendarContract.Reminders.CONTENT_URI,
                    ContentValues().apply {
                        put(CalendarContract.Reminders.EVENT_ID, id)
                        put(CalendarContract.Reminders.MINUTES, reminderMinutes)
                        put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                    },
                )
            }
        }
        return id
    }

    fun delete(eventId: Long): Boolean = runCatching {
        context.contentResolver.delete(
            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), null, null,
        ) > 0
    }.getOrDefault(false)
}
