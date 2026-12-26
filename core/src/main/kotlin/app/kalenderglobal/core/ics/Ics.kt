package app.kalenderglobal.core.ics

import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** One event as it travels in and out of an iCalendar (.ics) file. */
data class IcsEvent(
    val uid: String,
    val title: String,
    val date: LocalDate,
    /** null = all-day. */
    val start: LocalTime? = null,
    val end: LocalTime? = null,
    val recurrence: Recurrence? = null,
    val exceptions: List<LocalDate> = emptyList(),
    val reminderMinutes: Int? = null,
    /** Set on an edited single occurrence of a series (RECURRENCE-ID): the date it replaces. */
    val recurrenceId: LocalDate? = null,
    /** Last day (inclusive) of an event over several days; null for one-day and overnight events. */
    val endDate: LocalDate? = null,
    /** The file had a repeat rule this app can't express, so only the first date was read. */
    val ruleDropped: Boolean = false,
)

/**
 * Minimal RFC 5545 reader/writer for moving events between phones and to other
 * calendar apps. Times are written as floating local time (no time zone), which
 * every major calendar imports as "same wall-clock time".
 */
object Ics {
    private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private const val HIJRI_PROP = "X-KALENDERGLOBAL-HIJRI-YEARLY"

    fun write(events: List<IcsEvent>, now: Instant = Instant.now()): String {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Kalender Global//EN",
            "CALSCALE:GREGORIAN",
        )
        val stamp = DATE_TIME.format(LocalDateTime.ofInstant(now, ZoneOffset.UTC)) + "Z"
        for (e in events) {
            lines += "BEGIN:VEVENT"
            lines += "UID:${e.uid}"
            lines += "DTSTAMP:$stamp"
            lines += "SUMMARY:${escape(e.title)}"
            if (e.start == null) {
                lines += "DTSTART;VALUE=DATE:${DATE.format(e.date)}"
                lines += "DTEND;VALUE=DATE:${DATE.format((e.endDate ?: e.date).plusDays(1))}"
            } else {
                lines += "DTSTART:${DATE_TIME.format(e.date.atTime(e.start))}"
                val end = e.end ?: e.start.plusHours(1)
                val endDate = e.endDate ?: if (end.isBefore(e.start)) e.date.plusDays(1) else e.date
                lines += "DTEND:${DATE_TIME.format(endDate.atTime(end))}"
            }
            val r = e.recurrence
            if (r != null) {
                if (r.freq == Freq.YEARLY_HIJRI) {
                    // No iCalendar equivalent; other apps see a single event, we read it back as Hijri yearly.
                    lines += "$HIJRI_PROP:${r.interval}"
                } else {
                    r.toRRule()?.let { lines += "RRULE:$it" }
                }
            }
            e.exceptions.forEach { x ->
                lines += if (e.start == null) "EXDATE;VALUE=DATE:${DATE.format(x)}" else "EXDATE:${DATE_TIME.format(x.atTime(e.start))}"
            }
            e.reminderMinutes?.let { m ->
                lines += "BEGIN:VALARM"
                lines += "ACTION:DISPLAY"
                lines += "DESCRIPTION:${escape(e.title)}"
                lines += "TRIGGER:-PT${m}M"
                lines += "END:VALARM"
            }
            lines += "END:VEVENT"
        }
        lines += "END:VCALENDAR"
        return lines.joinToString("\r\n") { fold(it) } + "\r\n"
    }

    /** Reads every VEVENT it understands; anything else is skipped. Times in UTC or another zone become [zone] local time. */
    fun read(text: String, zone: ZoneId = ZoneId.systemDefault()): List<IcsEvent> {
        val lines = unfold(text)
        val out = mutableListOf<IcsEvent>()
        var props: MutableList<Prop>? = null
        var inAlarm = false
        var alarmMinutes: Int? = null
        for (line in lines) {
            val p = parseLine(line) ?: continue
            when {
                p.name == "BEGIN" && p.value.equals("VEVENT", true) -> { props = mutableListOf(); alarmMinutes = null }
                p.name == "BEGIN" && p.value.equals("VALARM", true) -> inAlarm = true
                p.name == "END" && p.value.equals("VALARM", true) -> inAlarm = false
                p.name == "END" && p.value.equals("VEVENT", true) -> {
                    props?.let { ps -> toEvent(ps, alarmMinutes, zone)?.let(out::add) }
                    props = null
                }
                inAlarm && p.name == "TRIGGER" -> alarmMinutes = alarmMinutes ?: parseTrigger(p.value)
                props != null && !inAlarm -> props.add(p)
            }
        }
        return resolveOverrides(out)
    }

    /**
     * Google Calendar exports an edited occurrence of a repeating event as a second
     * VEVENT with the same UID plus RECURRENCE-ID. Give each override its own UID and
     * drop the replaced date from the series, so ids stay unique and nothing shows twice.
     */
    private fun resolveOverrides(events: List<IcsEvent>): List<IcsEvent> {
        val overrides = events.filter { it.recurrenceId != null }
        val replaced = overrides.groupBy({ it.uid }, { it.recurrenceId!! })
        val masters = events.filter { it.recurrenceId == null }.map { m ->
            val extra = replaced[m.uid].orEmpty()
            if (extra.isEmpty() || m.recurrence == null) m else m.copy(exceptions = (m.exceptions + extra).distinct())
        }
        val singles = overrides.map { it.copy(uid = "${it.uid}#${it.recurrenceId}", recurrence = null) }
        // Any UID still repeated (broken files) keeps only its last copy.
        return (masters + singles).associateBy { it.uid }.values.toList()
    }

    private data class Prop(val name: String, val params: Map<String, String>, val value: String)

    private fun parseLine(line: String): Prop? {
        // Split at the first ':' that isn't inside a quoted parameter value.
        var quoted = false
        var colon = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') quoted = !quoted
            if (c == ':' && !quoted) { colon = i; break }
        }
        if (colon <= 0) return null
        val head = line.substring(0, colon).split(';')
        val params = head.drop(1).mapNotNull { kv ->
            val i = kv.indexOf('=')
            if (i <= 0) null else kv.substring(0, i).uppercase() to kv.substring(i + 1).trim('"')
        }.toMap()
        return Prop(head[0].uppercase(), params, line.substring(colon + 1))
    }

    private data class When(val date: LocalDate, val time: LocalTime?)

    private fun parseWhen(p: Prop, zone: ZoneId): When? = runCatching {
        val v = p.value.trim()
        if (p.params["VALUE"] == "DATE" || v.length == 8) return@runCatching When(LocalDate.parse(v.take(8), DATE), null)
        val utc = v.endsWith("Z")
        val local = LocalDateTime.parse(v.removeSuffix("Z").take(15), DATE_TIME)
        val inZone = when {
            utc -> local.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime()
            p.params["TZID"] != null -> runCatching { local.atZone(ZoneId.of(p.params["TZID"])).withZoneSameInstant(zone).toLocalDateTime() }
                .getOrDefault(local)
            else -> local
        }
        When(inZone.toLocalDate(), inZone.toLocalTime().withSecond(0).withNano(0))
    }.getOrNull()

    private fun toEvent(ps: List<Prop>, alarm: Int?, zone: ZoneId): IcsEvent? {
        fun first(name: String) = ps.firstOrNull { it.name == name }
        val start = first("DTSTART")?.let { parseWhen(it, zone) } ?: return null
        val end = first("DTEND")?.let { parseWhen(it, zone) }
            ?: first("DURATION")?.let { durationMinutes(it.value) }?.let { m ->
                if (start.time == null) When(start.date.plusDays((m / 1440).toLong()), null)
                else start.date.atTime(start.time).plusMinutes(m.toLong()).let { When(it.toLocalDate(), it.toLocalTime()) }
            }
        // The all-day DTEND is the day after the last one. A timed event that ends before the
        // same time on the next day (a night shift) counts as one day.
        val endDate = when {
            end == null -> null
            start.time == null -> end.date.minusDays(1).takeIf { it.isAfter(start.date) }
            end.time == null -> null
            end.date == start.date.plusDays(1) && !end.time.isAfter(start.time) -> null
            else -> end.date.takeIf { it.isAfter(start.date) }
        }
        val title = first("SUMMARY")?.value?.let(::unescape).orEmpty().ifBlank { "(no title)" }
        val uid = first("UID")?.value ?: (title + start).hashCode().toString()
        val hijri = first(HIJRI_PROP)?.value?.toIntOrNull()
        val recurrence = when {
            hijri != null -> Recurrence(Freq.YEARLY_HIJRI, interval = hijri.coerceAtLeast(1))
            else -> first("RRULE")?.value?.let(::parseRRule)?.let { simplify(it, start.date) }
        }
        val exdates = ps.filter { it.name == "EXDATE" }.flatMap { p ->
            p.value.split(',').mapNotNull { v -> parseWhen(p.copy(value = v), zone)?.date }
        }
        return IcsEvent(
            uid = uid,
            title = title,
            date = start.date,
            start = start.time,
            end = if (start.time == null) null else end?.time,
            recurrence = recurrence,
            exceptions = exdates,
            reminderMinutes = alarm,
            recurrenceId = first("RECURRENCE-ID")?.let { parseWhen(it, zone) }?.date,
            endDate = endDate,
            ruleDropped = recurrence == null && first("RRULE") != null,
        )
    }

    /** "Every month on the 15th" for an event that starts on the 15th is just "every month". */
    private fun simplify(r: Recurrence, start: LocalDate): Recurrence =
        if (r.monthDays == listOf(start.dayOfMonth)) r.copy(monthDays = emptyList()) else r

    private val DAY_CODES = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val KNOWN_PARTS = setOf("FREQ", "INTERVAL", "UNTIL", "COUNT", "WKST", "BYDAY", "BYSETPOS", "BYMONTHDAY", "BYMONTH")

    /**
     * The RRULEs [Recurrence] can express; null for anything else (imported as a single
     * event), because a series on the wrong dates is worse than none.
     */
    fun parseRRule(rule: String): Recurrence? = runCatching {
        val parts = rule.split(';').mapNotNull { kv ->
            val i = kv.indexOf('=')
            if (i <= 0) null else kv.substring(0, i).trim().uppercase() to kv.substring(i + 1).trim().uppercase()
        }.toMap()
        if (parts.keys.any { it !in KNOWN_PARTS }) return@runCatching null
        val freq = when (parts["FREQ"]) {
            "DAILY" -> Freq.DAILY; "WEEKLY" -> Freq.WEEKLY; "MONTHLY" -> Freq.MONTHLY; "YEARLY" -> Freq.YEARLY
            else -> return@runCatching null
        }
        fun ints(name: String) = parts[name]?.split(',')?.map { it.toInt() }.orEmpty()
        // "2MO" -> 2 to Monday, "MO" -> null to Monday
        val byDay = parts["BYDAY"]?.split(',')?.map { v ->
            v.dropLast(2).takeIf { it.isNotEmpty() }?.toInt() to DAY_CODES.indexOf(v.takeLast(2)).also { require(it >= 0) } + 1
        }.orEmpty()
        val days = byDay.map { it.second }.distinct().sorted()
        val setPos = ints("BYSETPOS")
        val monthDays = ints("BYMONTHDAY")
        val months = ints("BYMONTH")
        val interval = parts["INTERVAL"]?.toInt()?.coerceAtLeast(1) ?: 1
        val base = Recurrence(
            freq = freq,
            interval = interval,
            until = parts["UNTIL"]?.take(8)?.let { LocalDate.parse(it, DATE).toString() },
            count = parts["COUNT"]?.toInt(),
        )
        // Which of the listed weekdays: from "2MO", or from BYSETPOS over plain ones.
        val nth: List<Int>? = when {
            byDay.isEmpty() -> emptyList()
            byDay.all { it.first != null } && days.size == 1 && setPos.isEmpty() -> byDay.map { it.first!! }
            byDay.all { it.first == null } && setPos.isNotEmpty() -> setPos
            else -> null
        }
        when (freq) {
            Freq.DAILY -> base.takeIf { byDay.isEmpty() && setPos.isEmpty() && monthDays.isEmpty() && months.isEmpty() }
            Freq.WEEKLY -> base.copy(byDays = days).takeIf {
                byDay.all { it.first == null } && setPos.isEmpty() && monthDays.isEmpty() && months.isEmpty() &&
                    // Weeks here start on Monday; that only matters for "every 2 weeks on Sunday and another day".
                    (interval == 1 || days.size < 2 || 7 !in days || parts["WKST"] in setOf(null, "MO"))
            }
            Freq.MONTHLY -> when {
                months.isNotEmpty() || nth == null -> null
                nth.isNotEmpty() -> base.copy(byDays = days, nth = nth).takeIf { monthDays.isEmpty() }
                else -> base.copy(monthDays = monthDays).takeIf { setPos.isEmpty() }
            }
            else -> when {
                nth == null || months.size > 1 -> null
                nth.isNotEmpty() -> if (months.isEmpty() || monthDays.isNotEmpty()) null else base.copy(byDays = days, nth = nth, month = months[0])
                // A plain yearly date: BYMONTH and BYMONTHDAY only repeat what the start already says.
                else -> base.takeIf { setPos.isEmpty() && monthDays.size <= 1 && monthDays.none { it < 0 } }
            }
        }
    }.getOrNull()

    /** "-PT15M", "-PT1H", "-P1D", "-P1DT2H"; reminders after the start are ignored. */
    fun parseTrigger(v: String): Int? {
        val total = durationMinutes(v.trim().removePrefix("-")) ?: return null
        return if (!v.trim().startsWith("-") && total != 0) null else total
    }

    /** Minutes in an RFC 5545 duration like "P3D" or "PT1H30M". */
    private fun durationMinutes(v: String): Int? {
        val m = Regex("""^\+?P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""").matchEntire(v.trim()) ?: return null
        val (w, d, h, min) = m.destructured
        return (w.toIntOrNull() ?: 0) * 7 * 1440 + (d.toIntOrNull() ?: 0) * 1440 + (h.toIntOrNull() ?: 0) * 60 + (min.toIntOrNull() ?: 0)
    }

    private fun escape(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    private fun unescape(s: String) = buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) { 'n', 'N' -> append('\n'); else -> append(n) }
                i += 2
            } else { append(c); i++ }
        }
    }

    private fun unfold(text: String): List<String> {
        val out = mutableListOf<String>()
        text.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEach { l ->
            if ((l.startsWith(" ") || l.startsWith("\t")) && out.isNotEmpty()) out[out.size - 1] = out.last() + l.substring(1)
            else if (l.isNotEmpty()) out += l
        }
        return out
    }

    /** Lines longer than 75 octets are folded (RFC 5545 §3.1), never splitting a UTF-8 character. */
    private fun fold(line: String): String {
        if (line.toByteArray().size <= 75) return line
        val sb = StringBuilder()
        var bytes = 0
        var limit = 75
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val chars = Character.charCount(cp)
            val size = String(Character.toChars(cp)).toByteArray().size
            if (bytes + size > limit) {
                sb.append("\r\n ")
                bytes = 0
                limit = 74
            }
            sb.appendCodePoint(cp)
            bytes += size
            i += chars
        }
        return sb.toString()
    }
}
