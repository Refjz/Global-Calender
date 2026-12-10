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
 * How an event repeats. [byDays] (ISO 1=Mon..7=Sun) only applies to WEEKLY.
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
) {
    init {
        require(interval >= 1)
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
        Freq.MONTHLY -> generateSequence(0L) { it + interval }.map { m ->
            val month = start.withDayOfMonth(1).plusMonths(m)
            // "Every 31st" lands on the last day of shorter months.
            month.withDayOfMonth(minOf(start.dayOfMonth, month.lengthOfMonth()))
        }
        Freq.YEARLY -> generateSequence(0L) { it + interval }.map { y ->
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

    /** RFC 5545 rule for device calendars; null where the format has no equivalent (Hijri). */
    fun toRRule(): String? {
        val f = when (freq) {
            Freq.DAILY -> "DAILY"; Freq.WEEKLY -> "WEEKLY"; Freq.MONTHLY -> "MONTHLY"; Freq.YEARLY -> "YEARLY"
            Freq.YEARLY_HIJRI -> return null
        }
        val parts = mutableListOf("FREQ=$f")
        if (interval > 1) parts += "INTERVAL=$interval"
        if (freq == Freq.WEEKLY && byDays.isNotEmpty()) {
            parts += "BYDAY=" + byDays.sorted().joinToString(",") { listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")[it - 1] }
        }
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
        val end = when {
            until != null -> if (id) " sampai $until" else " until $until"
            count != null -> if (id) ", $count kali" else ", $count times"
            else -> ""
        }
        return base + end
    }
}
