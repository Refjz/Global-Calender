package app.kalenderglobal.core.nlp

import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

data class ParsedEvent(
    val title: String,
    val date: LocalDate,
    val start: LocalTime?,
    val end: LocalTime?,
    val recurrence: Recurrence? = null,
    /** Minutes before the start (or before 09:00 on all-day events) to notify. */
    val reminderMinutes: Int? = null,
    /** Last day (inclusive) of an all-day event over several days ("cuti 24-26 des"). */
    val endDate: LocalDate? = null,
) {
    val allDay: Boolean get() = start == null
}

/**
 * Turns quick text like "lunch w/ Sarah next fri 1pm" or "rapat besok jam 3"
 * into an event. English and Indonesian for now; other languages plug in by
 * adding word lists.
 *
 * @param dayFirst how to read numeric dates like 3/4 (true = 3 April).
 */
class NaturalLanguageParser(private val dayFirst: Boolean = true) {

    private enum class Period { MORNING, MIDDAY, AFTERNOON, EVENING }

    private class Work(var text: String) {
        fun take(regex: Regex): MatchResult? {
            val m = regex.find(text) ?: return null
            text = text.replaceRange(m.range, " ")
            return m
        }

        /** Like [take], but leaves the text alone when it isn't a real date ("31 feb"), so it stays in the title. */
        fun takeDate(regex: Regex, read: (MatchResult) -> LocalDate?): LocalDate? {
            val m = regex.find(text) ?: return null
            val d = read(m) ?: return null
            text = text.replaceRange(m.range, " ")
            return d
        }
    }

    fun parse(input: String, now: LocalDateTime): ParsedEvent {
        val w = Work(" $input ")
        val today = now.toLocalDate()

        var periodHint: Period? = null
        var start: LocalTime? = null
        var end: LocalTime? = null

        // --- Date range: "24-26 des", "28 des - 3 jan", "tgl 24-26". Before times, so "24-26" isn't read as hours.
        val dateRange = takeDateRange(w, today)

        // --- Time range: "3-5pm", "jam 13.00-15.00", "from 9 to 11am"
        RANGE.findAll(w.text).firstOrNull { m ->
            m.groups["pre"] != null || m.groups["ap1"] != null || m.groups["ap2"] != null || m.groups["m1"] != null
        }?.let { m ->
            w.text = w.text.replaceRange(m.range, " ")
            val ap2 = m.groups["ap2"]?.value
            val ap1 = m.groups["ap1"]?.value ?: ap2
            val period = takePeriodAfter(w, m.range.first)
            val h1 = m.groups["h1"]!!.value.toInt()
            val h2 = m.groups["h2"]!!.value.toInt()
            var s = toTime(h1, m.groups["m1"]?.value?.toInt() ?: 0, ap1, period)
            var e = toTime(h2, m.groups["m2"]?.value?.toInt() ?: 0, ap2, period)
            if (s != null && e != null && e.isBefore(s) && ap2 == null && h2 < 12) e = e.plusHours(12)
            // "10-2pm": the pm belongs to the end only; the start is the morning before it.
            if (s != null && e != null && e.isBefore(s) && m.groups["ap1"] == null && ap2 != null && h1 < 12) {
                val flipped = toTime(h1, m.groups["m1"]?.value?.toInt() ?: 0, if (ap2.lowercase() == "pm") "am" else "pm", null)
                if (flipped != null && flipped.isBefore(e)) s = flipped
            }
            start = s; end = e
        }

        // --- Single time with am/pm: "1pm", "at 10:30 am"
        if (start == null) w.take(TIME_AMPM)?.let { m ->
            start = toTime(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt(), m.groupValues[3], null)
        }
        // --- Prefixed time: "jam 3", "pukul 13.30", "at 9"
        if (start == null) TIME_PREFIX.find(w.text)?.let { m ->
            w.text = w.text.replaceRange(m.range, " ")
            val period = takePeriodAfter(w, m.range.first)
            start = toTime(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt(), null, period)
        }
        // --- 24h clock: "13:00"
        if (start == null) w.take(TIME_COLON)?.let { m ->
            start = toTime(m.groupValues[1].toInt(), m.groupValues[2].toInt(), null, null, twentyFour = true)
        }
        if (start == null) w.take(NOON)?.let { m ->
            start = if (m.value.trim().lowercase() == "midnight") LocalTime.MIDNIGHT else LocalTime.NOON
        }

        // --- Duration: "for 2h", "selama 30 menit"
        w.take(DURATION)?.let { m ->
            val n = m.groupValues[1].replace(',', '.').toDouble()
            val unit = m.groupValues[2].lowercase()
            val minutes = if (unit.startsWith("m")) n.toLong() else (n * 60).toLong()
            start?.let { end = it.plusMinutes(minutes) }
        }

        // --- Reminder: "ingatkan 30 menit sebelumnya", "remind me 1h before"
        var reminder: Int? = null
        w.take(REMIND)?.let { m ->
            val n = m.groupValues[1].toInt()
            val u = m.groupValues[2].lowercase()
            reminder = when {
                u.startsWith("j") || u.startsWith("h") && !u.startsWith("ha") -> n * 60
                u.startsWith("ha") || u.startsWith("d") -> n * 24 * 60
                else -> n
            }
        }

        // --- Recurrence (before weekdays/dates: "tiap senin" also names a weekday)
        var date: LocalDate? = null
        var rec: Recurrence? = null
        if (w.take(EVERY_WEEKDAYS) != null) rec = Recurrence(Freq.WEEKLY, byDays = listOf(1, 2, 3, 4, 5))
        if (rec == null) w.take(EVERY_DAY_OF_MONTH)?.let { m ->
            val d = m.groupValues[1].toInt()
            rec = Recurrence(Freq.MONTHLY)
            // Start on a month that has this day, so "tiap tanggal 31" keeps the 31st.
            date = nextDayOfMonth(today, d)
        }
        if (rec == null && w.take(EVERY_WEEK_ID) != null) rec = Recurrence(Freq.WEEKLY)
        if (rec == null) w.take(EVERY_NAMED_DAYS)?.let { m ->
            val days = DAY_NAME.findAll(m.value).map { weekdayOf(it.value).value }.distinct().toList()
            rec = Recurrence(Freq.WEEKLY, byDays = days)
        }
        if (rec == null) w.take(EVERY_N)?.let { m ->
            val n = m.groupValues[1].toInt().coerceAtLeast(1)
            val u = m.groupValues[2].lowercase()
            rec = when {
                u.startsWith("d") || u == "hari" -> Recurrence(Freq.DAILY, n)
                u.startsWith("w") || u == "minggu" || u == "pekan" -> Recurrence(Freq.WEEKLY, n)
                u.startsWith("m") || u == "bulan" -> Recurrence(Freq.MONTHLY, n)
                else -> Recurrence(Freq.YEARLY, n)
            }
        }
        if (rec == null && w.take(EVERY_DAY) != null) rec = Recurrence(Freq.DAILY)
        if (rec == null && w.take(EVERY_HIJRI_YEAR) != null) rec = Recurrence(Freq.YEARLY_HIJRI)
        if (rec == null && w.take(EVERY_MONTH) != null) rec = Recurrence(Freq.MONTHLY)
        if (rec == null && w.take(EVERY_YEAR) != null) rec = Recurrence(Freq.YEARLY)
        rec?.byDays?.takeIf { it.isNotEmpty() }?.let { days ->
            // First occurrence: the soonest listed weekday from today.
            date = days.map { today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(it))) }.min()
        }

        // --- Dates
        if (date == null && dateRange != null) date = dateRange.first
        w.take(DAY_AFTER_TOMORROW)?.let { date = today.plusDays(2) }
        if (date == null) w.take(TONIGHT)?.let { date = today; periodHint = Period.EVENING }
        if (date == null) w.take(TODAY)?.let { date = today }
        if (date == null) w.take(TOMORROW)?.let { date = today.plusDays(1) }
        if (date == null) w.take(IN_N)?.let { m ->
            val n = m.groupValues[1].toLong()
            date = if (m.groupValues[2].lowercase().startsWith("w")) today.plusWeeks(n) else today.plusDays(n)
        }
        if (date == null) w.take(N_LAGI)?.let { m ->
            val n = m.groupValues[1].toLong()
            date = if (m.groupValues[2].lowercase() == "hari") today.plusDays(n) else today.plusWeeks(n)
        }
        if (date == null) date = w.takeDate(DAY_MONTH) { m ->
            absolute(today, m.groupValues[1].toInt(), monthOf(m.groupValues[2]), m.groupValues[3])
        }
        if (date == null) date = w.takeDate(MONTH_DAY) { m ->
            absolute(today, m.groupValues[2].toInt(), monthOf(m.groupValues[1]), m.groupValues[3])
        }
        if (date == null) date = w.takeDate(NUMERIC_DATE) { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val (d, mo) = if (dayFirst) a to b else b to a
            absolute(today, d, mo, m.groupValues[3])
        }
        if (date == null) date = w.takeDate(DAY_OF_MONTH) { m -> nextDayOfMonth(today, (m.groups[1] ?: m.groups[2])!!.value.toInt()) }
        if (date == null) {
            // "next week" / "minggu depan" may combine with a weekday.
            val nextWeek = w.take(NEXT_WEEK) != null
            val wd = w.take(WEEKDAY_EN)?.let { m -> Triple(weekdayOf(m.groupValues[2]), m.groupValues[1].lowercase(), m) }
                ?: w.take(WEEKDAY_ID)?.let { m -> Triple(weekdayOf(m.groupValues[1]), m.groupValues[2].lowercase(), m) }
            if (wd != null) {
                val (dow, modifier, _) = wd
                date = when {
                    nextWeek -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1)
                        .with(TemporalAdjusters.nextOrSame(dow))
                    modifier == "next" || modifier == "depan" -> today.with(TemporalAdjusters.next(dow))
                    else -> today.with(TemporalAdjusters.nextOrSame(dow))
                }
            } else if (nextWeek) {
                date = today.plusWeeks(1)
            }
        }

        if (start == null && periodHint == Period.EVENING) start = LocalTime.of(19, 0)
        if (start != null && date == null) {
            // A bare time that already passed today means tomorrow.
            date = if (start!!.isBefore(now.toLocalTime())) today.plusDays(1) else today
        }
        if (start != null && end == null) end = start!!.plusHours(1)

        var endDate = dateRange?.second?.takeIf { date == dateRange.first && rec == null }
        if (endDate != null && start != null) {
            // "workshop 24-26 des jam 9-12" is three mornings, not one 51-hour event.
            rec = Recurrence(Freq.DAILY, until = endDate.toString())
            endDate = null
        }
        return ParsedEvent(cleanTitle(w.text), date ?: today, start, end, rec, reminder, endDate)
    }

    /** First and last day of a written date range; the text is only used up when both dates exist. */
    private fun takeDateRange(w: Work, today: LocalDate): Pair<LocalDate, LocalDate>? {
        fun range(regex: Regex, read: (MatchResult) -> Pair<LocalDate, LocalDate>?): Pair<LocalDate, LocalDate>? {
            val m = regex.find(w.text) ?: return null
            val r = read(m)?.takeIf { (a, b) -> b.isAfter(a) } ?: return null
            w.text = w.text.replaceRange(m.range, " ")
            return r
        }
        fun sameMonth(d1: String, d2: String, month: String, year: String): Pair<LocalDate, LocalDate>? {
            // The end decides the year, so a range that already began isn't moved to next year.
            val end = absolute(today, d2.toInt(), monthOf(month), year) ?: return null
            if (d1.toInt() !in 1..end.dayOfMonth) return null
            return end.withDayOfMonth(d1.toInt()) to end
        }
        fun twoMonths(d1: String, m1: String, d2: String, m2: String, year: String): Pair<LocalDate, LocalDate>? {
            val end = absolute(today, d2.toInt(), monthOf(m2), year) ?: return null
            val start = runCatching { LocalDate.of(end.year, monthOf(m1), d1.toInt()) }.getOrNull() ?: return null
            return (if (start.isAfter(end)) start.minusYears(1) else start) to end
        }
        return range(RANGE_TWO_MONTHS) { m -> m.groupValues.let { twoMonths(it[1], it[2], it[3], it[4], it[5]) } }
            ?: range(RANGE_DAY_MONTH) { m -> m.groupValues.let { sameMonth(it[1], it[2], it[3], it[4]) } }
            ?: range(RANGE_MONTH_DAY) { m -> m.groupValues.let { sameMonth(it[2], it[3], it[1], it[4]) } }
            ?: range(RANGE_DAYS) { m ->
                nextDayOfMonth(today, m.groupValues[2].toInt())
                    ?.takeIf { m.groupValues[1].toInt() in 1..it.dayOfMonth }
                    ?.let { it.withDayOfMonth(m.groupValues[1].toInt()) to it }
            }
    }

    /** The next [day]th from [today] on, skipping months that don't have it; null for a day no month has. */
    private fun nextDayOfMonth(today: LocalDate, day: Int): LocalDate? {
        if (day !in 1..31) return null
        return generateSequence(today.withDayOfMonth(1)) { it.plusMonths(1) }
            .filter { day <= it.lengthOfMonth() }.map { it.withDayOfMonth(day) }
            .first { !it.isBefore(today) }
    }

    private fun takePeriodAfter(w: Work, from: Int): Period? {
        val m = PERIOD.find(w.text, from)?.takeIf { it.range.first <= from + 1 } ?: return null
        w.text = w.text.replaceRange(m.range, " ")
        return when (m.groupValues[1].lowercase()) {
            "pagi", "morning", "in the morning" -> Period.MORNING
            "siang" -> Period.MIDDAY
            "sore", "afternoon", "in the afternoon" -> Period.AFTERNOON
            else -> Period.EVENING
        }
    }

    private fun toTime(h: Int, m: Int, ampm: String?, period: Period?, twentyFour: Boolean = false): LocalTime? {
        if (h > 24 || m > 59) return null
        val ap = ampm?.lowercase()?.replace(".", "")
        val hour = when {
            ap == "am" -> if (h == 12) 0 else h
            ap == "pm" -> if (h == 12) 12 else h + 12
            h >= 13 || twentyFour -> h % 24
            period == Period.MORNING -> if (h == 12) 0 else h
            period == Period.MIDDAY -> if (h in 1..4) h + 12 else h
            period == Period.AFTERNOON -> if (h < 12) h + 12 else h
            period == Period.EVENING -> when (h) { 12 -> 0; in 1..4 -> h + 12; else -> if (h < 12) h + 12 else h }
            h in 1..6 -> h + 12 // "rapat jam 3" almost always means 15:00
            else -> h
        }
        return if (hour in 0..23) LocalTime.of(hour, m) else null
    }

    private fun absolute(today: LocalDate, d: Int, mo: Int, yearText: String): LocalDate? = runCatching {
        if (yearText.isNotEmpty()) {
            val y = yearText.toInt().let { if (it < 100) 2000 + it else it }
            LocalDate.of(y, mo, d)
        } else {
            // The next time this date exists (29 Feb can be years away).
            (0..8).firstNotNullOfOrNull { k ->
                runCatching { LocalDate.of(today.year + k, mo, d) }.getOrNull()?.takeIf { !it.isBefore(today) }
            }
        }
    }.getOrNull()

    private fun cleanTitle(raw: String): String {
        var t = raw.replace(Regex("\\s+"), " ").trim()
        repeat(3) {
            t = t.replace(EDGE_CONNECTOR_END, "").replace(EDGE_CONNECTOR_START, "").trim()
            t = t.trim(',', '.', '-', ';', ':', ' ')
        }
        return t.replaceFirstChar { it.uppercase() }
    }

    companion object {
        private const val B = "(?<![\\p{L}\\d])"   // word start
        private const val E = "(?![\\p{L}\\d])"    // word end
        private val IC = setOf(RegexOption.IGNORE_CASE)

        private const val AMPM = "(am|pm|a\\.m\\.|p\\.m\\.)"
        private val RANGE = Regex(
            "$B(?<pre>from |jam |pukul |pkl\\.? |at )?(?<h1>\\d{1,2})(?:[:.](?<m1>\\d{2}))?\\s*(?<ap1>am|pm)?\\s*(?:-|–|to|sampai|s/d|hingga)\\s*(?<h2>\\d{1,2})(?:[:.](?<m2>\\d{2}))?\\s*(?<ap2>am|pm)?$E",
            IC,
        )
        private val TIME_AMPM = Regex("$B(?:at |@ ?|jam |pukul )?(\\d{1,2})(?:[:.](\\d{2}))?\\s*$AMPM(?![\\p{L}])", IC)
        private val TIME_PREFIX = Regex("$B(?:jam|pukul|pkl\\.?|at|@)\\s*(\\d{1,2})(?:[:.](\\d{2}))?$E", IC)
        private val TIME_COLON = Regex("$B(\\d{1,2}):(\\d{2})$E", IC)
        private val NOON = Regex("$B(?:at )?(noon|midnight)$E", IC)
        private val PERIOD = Regex("\\s*(in the morning|in the afternoon|pagi|siang|sore|malam|morning|afternoon|evening|night)$E", IC)
        private val DURATION = Regex("$B(?:for|selama)\\s+(\\d+(?:[.,]\\d+)?)\\s*(h|hr|hrs|hours?|jam|m|min|mins|minutes?|menit)$E", IC)

        private val DAY_AFTER_TOMORROW = Regex("$B(day after tomorrow|lusa)$E", IC)
        private val TONIGHT = Regex("$B(tonight|nanti malam|malam ini)$E", IC)
        private val TODAY = Regex("$B(today|hari ini)$E", IC)
        private val TOMORROW = Regex("$B(tomorrow|tmrw|tmr|besok)$E", IC)
        private val IN_N = Regex("${B}in\\s+(\\d+)\\s+(days?|weeks?)$E", IC)
        private val N_LAGI = Regex("$B(\\d+)\\s+(hari|minggu|pekan)\\s+lagi$E", IC)
        private val NEXT_WEEK = Regex("$B(next week|(?<!hari )minggu depan|pekan depan)$E", IC)

        private const val MONTHS =
            "januari|january|jan|februari|february|feb|maret|march|mar|april|apr|mei|may|juni|june|jun|juli|july|jul|agustus|august|agu|agt|aug|september|sept|sep|oktober|october|okt|oct|november|nov|desember|december|des|dec"
        private val DAY_MONTH = Regex("$B(\\d{1,2})\\s+($MONTHS)\\.?(?:\\s+(\\d{4}))?$E", IC)
        private val MONTH_DAY = Regex("$B($MONTHS)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?$E", IC)
        private val NUMERIC_DATE = Regex("$B(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?$E", IC)
        private const val TO = "\\s*(?:-|–|to|sampai|s/d|hingga)\\s*"
        private const val TGL = "(?:(?:tgl|tanggal|tg|from|dari)\\.?\\s*)?"
        /** Not "jam 3-5 mei": those are hours. */
        private const val NOT_TIME = "(?<!(?:jam|pukul|pkl|pkl\\.|at)\\s{0,3})"
        private val RANGE_TWO_MONTHS = Regex("$B$TGL(\\d{1,2})\\s+($MONTHS)\\.?$TO(\\d{1,2})\\s+($MONTHS)\\.?(?:\\s+(\\d{4}))?$E", IC)
        private val RANGE_DAY_MONTH = Regex("$NOT_TIME$B$TGL(\\d{1,2})$TO(\\d{1,2})\\s+($MONTHS)\\.?(?:\\s+(\\d{4}))?$E", IC)
        private val RANGE_MONTH_DAY = Regex("$B($MONTHS)\\.?\\s+(\\d{1,2})$TO(\\d{1,2})(?:,?\\s+(\\d{4}))?(?!\\s*(?:am|pm|[:.]\\d))$E", IC)
        private val RANGE_DAYS = Regex("$B(?:tgl|tanggal|tg)\\.?\\s*(\\d{1,2})$TO(\\d{1,2})$E", IC)
        private val DAY_OF_MONTH = Regex("$B(?:(?:tgl|tanggal|tg)\\.?\\s*(\\d{1,2})|the\\s+(\\d{1,2})(?:st|nd|rd|th))$E", IC)

        private val WEEKDAY_EN = Regex(
            "$B(?:(next|this|on)\\s+)?(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun)$E",
            IC,
        )
        private val WEEKDAY_ID = Regex("$B(?:hari\\s+)?(senin|selasa|rabu|kamis|jum'?at|sabtu|minggu|ahad)(?:\\s+(depan|ini))?$E", IC)

        private const val DAY_NAMES_RE =
            "monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun|senin|selasa|rabu|kamis|jum'?at|sabtu|minggu|ahad"
        private val DAY_NAME = Regex("$B($DAY_NAMES_RE)$E", IC)
        private val REMIND = Regex(
            "$B(?:ingatkan|ingetin|reminder|remind me|pengingat)\\s+(\\d+)\\s*(menit|min|mins|minutes?|m|jam|hours?|hrs?|h|hari|days?|d)(?:\\s+(?:sebelumnya|sebelum|before|earlier))?$E",
            IC,
        )
        private val EVERY_WEEKDAYS = Regex(
            "$B(?:every weekday|weekdays|(?:tiap|setiap) hari kerja|senin\\s*(?:-|–|sampai|s/d)\\s*jum'?at|mon(?:day)?\\s*(?:-|–|to)\\s*fri(?:day)?)$E",
            IC,
        )
        private val EVERY_DAY_OF_MONTH = Regex("$B(?:tiap|setiap)\\s+(?:tgl|tanggal)\\.?\\s*(\\d{1,2})$E", IC)
        private val EVERY_WEEK_ID = Regex("$B(?:(?:tiap|setiap)\\s+(?:minggu|pekan)(?!\\s+(?:depan|ini|lagi))|every week|weekly|mingguan)$E", IC)
        private val EVERY_NAMED_DAYS = Regex(
            "$B(?:every|tiap|setiap)\\s+(?:hari\\s+)?(?:$DAY_NAMES_RE)(?:\\s*(?:,|and|dan|&)\\s*(?:hari\\s+)?(?:$DAY_NAMES_RE))*$E",
            IC,
        )
        private val EVERY_N = Regex(
            "$B(?:every|tiap|setiap)\\s+(\\d+)\\s+(days?|hari|weeks?|minggu|pekan|months?|bulan|years?|tahun)$E",
            IC,
        )
        private val EVERY_DAY = Regex("$B(?:every day|everyday|daily|(?:tiap|setiap) hari|harian)$E", IC)
        private val EVERY_HIJRI_YEAR = Regex("$B(?:(?:tiap|setiap) tahun hijriah|every hijri year|yearly hijri)$E", IC)
        private val EVERY_MONTH = Regex("$B(?:every month|monthly|(?:tiap|setiap) bulan|bulanan)$E", IC)
        private val EVERY_YEAR = Regex("$B(?:every year|yearly|annually|(?:tiap|setiap) tahun|tahunan)$E", IC)

        private val EDGE_CONNECTOR_END = Regex("(?i)\\s+(at|on|pada|jam|pukul|tanggal|tgl|hari|by|tiap|this)$")
        private val EDGE_CONNECTOR_START = Regex("(?i)^(at|on|pada|jam|pukul|tanggal|tgl)\\s+")

        fun monthOf(s: String): Int = when (s.lowercase().take(3)) {
            "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "mei", "may" -> 5; "jun" -> 6; "jul" -> 7
            "agu", "agt", "aug" -> 8; "sep" -> 9; "okt", "oct" -> 10; "nov" -> 11; else -> 12
        }

        fun weekdayOf(s: String): DayOfWeek = when (s.lowercase().replace("'", "").take(3)) {
            "mon", "sen" -> DayOfWeek.MONDAY
            "tue", "sel" -> DayOfWeek.TUESDAY
            "wed", "rab" -> DayOfWeek.WEDNESDAY
            "thu", "kam" -> DayOfWeek.THURSDAY
            "fri", "jum" -> DayOfWeek.FRIDAY
            "sat", "sab" -> DayOfWeek.SATURDAY
            else -> DayOfWeek.SUNDAY
        }
    }
}
