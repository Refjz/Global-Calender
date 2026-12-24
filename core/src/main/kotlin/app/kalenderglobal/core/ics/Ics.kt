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
                lines += "DTEND;VALUE=DATE:${DATE.format(e.date.plusDays(1))}"
            } else {
                lines += "DTSTART:${DATE_TIME.format(e.date.atTime(e.start))}"
                val end = e.end ?: e.start.plusHours(1)
                val endDate = if (end.isBefore(e.start)) e.date.plusDays(1) else e.date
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
        val title = first("SUMMARY")?.value?.let(::unescape).orEmpty().ifBlank { "(no title)" }
        val uid = first("UID")?.value ?: (title + start).hashCode().toString()
        val hijri = first(HIJRI_PROP)?.value?.toIntOrNull()
        val recurrence = when {
            hijri != null -> Recurrence(Freq.YEARLY_HIJRI, interval = hijri.coerceAtLeast(1))
            else -> first("RRULE")?.value?.let(::parseRRule)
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
        )
    }

    /** The subset of RRULE that [Recurrence] can express; null for anything else (imported as a single event). */
    fun parseRRule(rule: String): Recurrence? = runCatching {
        val parts = rule.split(';').mapNotNull { kv ->
            val i = kv.indexOf('=')
            if (i <= 0) null else kv.substring(0, i).uppercase() to kv.substring(i + 1)
        }.toMap()
        val freq = when (parts["FREQ"]?.uppercase()) {
            "DAILY" -> Freq.DAILY; "WEEKLY" -> Freq.WEEKLY; "MONTHLY" -> Freq.MONTHLY; "YEARLY" -> Freq.YEARLY
            else -> return@runCatching null
        }
        val days = parts["BYDAY"]?.split(',')?.mapNotNull { d ->
            listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU").indexOf(d.takeLast(2).uppercase()).takeIf { it >= 0 }?.plus(1)
        }.orEmpty()
        Recurrence(
            freq = freq,
            interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            byDays = if (freq == Freq.WEEKLY) days.distinct().sorted() else emptyList(),
            until = parts["UNTIL"]?.take(8)?.let { LocalDate.parse(it, DATE).toString() },
            count = parts["COUNT"]?.toIntOrNull(),
        )
    }.getOrNull()

    /** "-PT15M", "-PT1H", "-P1D", "-P1DT2H"; reminders after the start are ignored. */
    fun parseTrigger(v: String): Int? {
        val m = Regex("""^(-)?P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""").matchEntire(v.trim()) ?: return null
        val (neg, w, d, h, min) = m.destructured
        val total = (w.toIntOrNull() ?: 0) * 7 * 1440 + (d.toIntOrNull() ?: 0) * 1440 + (h.toIntOrNull() ?: 0) * 60 + (min.toIntOrNull() ?: 0)
        return if (neg.isEmpty() && total != 0) null else total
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
