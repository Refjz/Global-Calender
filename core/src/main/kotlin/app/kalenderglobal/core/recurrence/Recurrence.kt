package app.kalenderglobal.core.recurrence

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY, YEARLY_HIJRI }

/**
 * How an event repeats. [byDays] (ISO 1=Mon..7=Sun) applies to WEEKLY, and together with
 * [nth] to MONTHLY and YEARLY: "second Monday" is byDays=[1], nth=[2]; "last workday" is
 * byDays=[1..5], nth=[-1].
 * YEARLY_HIJRI repeats on the same Hijri month and day (lunar birthdays,
 * anniversaries, haul), which drifts ~11 days earlier each Gregorian year.
 */
@Serializable
data class Recurrence(
    val freq: Freq,
    val interval: Int = 1,
    val byDays: List<Int> = emptyList(),
    val until: String? = null,
    val count: Int? = null,
    /** MONTHLY/YEARLY: which of the month's [byDays] days, counted from the start (1..) or the end (-1..). */
    val nth: List<Int> = emptyList(),
    /** MONTHLY: fixed dates other than the start's own; negative counts from the month's end (-1 = last day). */
    val monthDays: List<Int> = emptyList(),
    /** YEARLY with [nth]: the month (1..12). */
    val month: Int? = null,
) {
    init {
        require(interval >= 1)
        require(nth.isEmpty() || (byDays.isNotEmpty() && 0 !in nth))
        require(freq != Freq.YEARLY || nth.isEmpty() || month in 1..12)
    }

    private val untilDate: LocalDate? get() = until?.let(LocalDate::parse)

    /** Occurrence dates of an event first held on [start], within [from]..[to]. */
    fun occurrences(start: LocalDate, from: LocalDate, to: LocalDate, hijriOffset: Int = 0): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        val last = listOfNotNull(to, untilDate).min()
        var n = 0
        val limit = count ?: Int.MAX_VALUE
        for (d in generate(start, hijriOffset)) {
            if (d.isAfter(last) || n >= limit) break
            n++
            if (!d.isBefore(from)) out += d
        }
        return out
    }

    fun occursOn(start: LocalDate, date: LocalDate, hijriOffset: Int = 0) =
        occurrences(start, date, date, hijriOffset).isNotEmpty()

    /** Next occurrence on or after [from], or null if the series has ended. */
    fun next(start: LocalDate, from: LocalDate, hijriOffset: Int = 0): LocalDate? =
        occurrences(start, from, from.plusYears(3), hijriOffset).firstOrNull()

    private fun generate(start: LocalDate, hijriOffset: Int): Sequence<LocalDate> = when (freq) {
        Freq.DAILY -> generateSequence(start) { it.plusDays(interval.toLong()) }
        Freq.WEEKLY -> {
            val days = byDays.ifEmpty { listOf(start.dayOfWeek.value) }.map(DayOfWeek::of).sortedBy { it.value }
            val week0 = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            generateSequence(0L) { it + interval }
                .flatMap { w -> days.asSequence().map { week0.plusWeeks(w).with(TemporalAdjusters.nextOrSame(it)) } }
                .filter { !it.isBefore(start) }
        }
        Freq.MONTHLY -> if (nth.isNotEmpty() || monthDays.isNotEmpty()) {
            generateSequence(start.withDayOfMonth(1)) { it.plusMonths(interval.toLong()) }
                .takeWhile { it.year < LAST_YEAR }
                .flatMap { if (nth.isNotEmpty()) nthDays(it) else fixedDays(it) }
                .filter { !it.isBefore(start) }
        } else generateSequence(0L) { it + interval }.map { m ->
            val month = start.withDayOfMonth(1).plusMonths(m)
            // "Every 31st" lands on the last day of shorter months.
            month.withDayOfMonth(minOf(start.dayOfMonth, month.lengthOfMonth()))
        }
        Freq.YEARLY -> if (nth.isNotEmpty()) {
            generateSequence(LocalDate.of(start.year, month!!, 1)) { it.plusYears(interval.toLong()) }
                .takeWhile { it.year < LAST_YEAR }
                .flatMap(::nthDays)
                .filter { !it.isBefore(start) }
        } else generateSequence(0L) { it + interval }.map { y ->
            val year = start.withDayOfMonth(1).plusYears(y)
            year.withDayOfMonth(minOf(start.dayOfMonth, year.lengthOfMonth())) // 29 Feb -> 28 Feb
        }
        Freq.YEARLY_HIJRI -> {
            val h0 = HijrahDate.from(start.plusDays(hijriOffset.toLong()))
            val hy = h0.get(ChronoField.YEAR)
            val hm = h0.get(ChronoField.MONTH_OF_YEAR)
            val hd = h0.get(ChronoField.DAY_OF_MONTH)
            generateSequence(0) { it + interval }.map { k ->
                runCatching {
                    val first = HijrahDate.of(hy + k, hm, 1)
                    val len = first.lengthOfMonth()
                    LocalDate.from(first.plus((minOf(hd, len) - 1).toLong(), ChronoUnit.DAYS))
                        .minusDays(hijriOffset.toLong())
                }.getOrNull()
            }.takeWhile { it != null && it.year < 2077 }.filterNotNull() // Umm al-Qura table ends ~2077
        }
    }

    private fun nthDays(monthStart: LocalDate): List<LocalDate> {
        val days = (0 until monthStart.lengthOfMonth()).map { monthStart.plusDays(it.toLong()) }.filter { it.dayOfWeek.value in byDays }
        return nth.mapNotNull { days.getOrNull(if (it > 0) it - 1 else days.size + it) }.distinct().sorted()
    }

    private fun fixedDays(monthStart: LocalDate): List<LocalDate> {
        val len = monthStart.lengthOfMonth()
        return monthDays.map { if (it > 0) it else len + 1 + it }.filter { it in 1..len }.distinct().sorted()
            .map(monthStart::withDayOfMonth)
    }

    /** RFC 5545 rule for device calendars; null where the format has no equivalent (Hijri). */
    fun toRRule(): String? {
        val f = when (freq) {
            Freq.DAILY -> "DAILY"; Freq.WEEKLY -> "WEEKLY"; Freq.MONTHLY -> "MONTHLY"; Freq.YEARLY -> "YEARLY"
            Freq.YEARLY_HIJRI -> return null
        }
        val parts = mutableListOf("FREQ=$f")
        if (interval > 1) parts += "INTERVAL=$interval"
        if (freq == Freq.WEEKLY && byDays.isNotEmpty()) {
            parts += "BYDAY=" + byDays.sorted().joinToString(",") { RRULE_DAYS[it - 1] }
        }
        if (nth.isNotEmpty()) {
            month?.let { parts += "BYMONTH=$it" }
            if (byDays.size == 1) parts += "BYDAY=" + nth.joinToString(",") { "$it${RRULE_DAYS[byDays[0] - 1]}" }
            else {
                parts += "BYDAY=" + byDays.sorted().joinToString(",") { RRULE_DAYS[it - 1] }
                parts += "BYSETPOS=" + nth.joinToString(",")
            }
        }
        if (monthDays.isNotEmpty()) parts += "BYMONTHDAY=" + monthDays.joinToString(",")
        until?.let { parts += "UNTIL=" + it.replace("-", "") + "T235959Z" }
        count?.let { parts += "COUNT=$it" }
        return parts.joinToString(";")
    }

    fun describe(lang: String): String {
        val id = lang == "id"
        val dayNamesId = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        val dayNamesEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val base = when (freq) {
            Freq.DAILY -> if (id) (if (interval == 1) "Setiap hari" else "Setiap $interval hari") else (if (interval == 1) "Every day" else "Every $interval days")
            Freq.WEEKLY -> {
                val names = byDays.sorted().map { (if (id) dayNamesId else dayNamesEn)[it - 1] }
                val every = if (id) (if (interval == 1) "Setiap minggu" else "Setiap $interval minggu") else (if (interval == 1) "Every week" else "Every $interval weeks")
                when {
                    byDays.sorted() == listOf(1, 2, 3, 4, 5) && interval == 1 -> if (id) "Setiap hari kerja" else "Every weekday"
                    names.isEmpty() -> every
                    interval == 1 -> (if (id) "Setiap " else "Every ") + names.joinToString(", ")
                    else -> "$every: ${names.joinToString(", ")}"
                }
            }
            Freq.MONTHLY -> if (id) (if (interval == 1) "Setiap bulan" else "Setiap $interval bulan") else (if (interval == 1) "Every month" else "Every $interval months")
            Freq.YEARLY -> if (id) "Setiap tahun" else "Every year"
            Freq.YEARLY_HIJRI -> if (id) "Setiap tahun (kalender Hijriah)" else "Every year (Hijri calendar)"
        }
        val detail = when {
            nth.isNotEmpty() -> {
                val names = if (byDays.sorted() == listOf(1, 2, 3, 4, 5)) (if (id) "hari kerja" else "workday")
                else byDays.sorted().joinToString("/") { (if (id) dayNamesId else dayNamesEn)[it - 1] }
                val which = nth.joinToString(if (id) " dan " else " and ") { n ->
                    when {
                        n == -1 -> if (id) "terakhir" else "last"
                        n < 0 -> if (id) "ke-${-n} dari akhir" else "${ordinal(-n)} to last"
                        else -> if (id) "ke-$n" else ordinal(n)
                    }
                }
                val inMonth = month?.let {
                    val name = java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag(if (id) "id" else "en"))
                    if (id) " di $name" else " of $name"
                }.orEmpty()
                (if (id) ", $names $which" else " on the $which $names") + inMonth
            }
            monthDays.isNotEmpty() -> {
                val list = monthDays.joinToString(if (id) " dan " else " and ") { n ->
                    when {
                        n == -1 -> if (id) "hari terakhir" else "the last day"
                        n < 0 -> if (id) "$n dari akhir" else "$n from the end"
                        else -> if (id) "tanggal $n" else "the ${ordinal(n)}"
                    }
                }
                if (id) ", $list" else " on $list"
            }
            else -> ""
        }
        val end = when {
            until != null -> if (id) " sampai $until" else " until $until"
            count != null -> if (id) ", $count kali" else ", $count times"
            else -> ""
        }
        return base + detail + end
    }

    private fun ordinal(n: Int) = "$n" + when {
        n % 100 in 11..13 -> "th"
        n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"
        else -> "th"
    }

    private companion object {
        /** Rules like "31 February" never match; stop looking here. */
        const val LAST_YEAR = 2200
        val RRULE_DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    }
}
