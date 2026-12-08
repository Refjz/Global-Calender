package app.kalenderglobal.core.holidays

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class LongWeekend(
    val start: LocalDate,
    val end: LocalDate,
    val holidays: List<Holiday>,
    /** Workdays you need to take as leave to get this stretch (empty = free). */
    val leaveDays: List<LocalDate> = emptyList(),
) {
    val length: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
}

/**
 * Finds stretches of 3+ consecutive days off that include a holiday, and
 * "bridge" opportunities where taking 1 day of leave joins two stretches.
 */
class LongWeekendFinder(
    private val weekend: Set<DayOfWeek> = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
) {
    fun find(holidays: List<Holiday>, from: LocalDate, to: LocalDate, maxLeave: Int = 1): List<LongWeekend> {
        val offHolidays = holidays.filter { it.isDayOff }.groupBy { it.date }
        fun isOff(d: LocalDate) = d.dayOfWeek in weekend || d in offHolidays

        // Collect maximal runs of off days.
        val runs = mutableListOf<Pair<LocalDate, LocalDate>>()
        var d = from
        while (!d.isAfter(to)) {
            if (isOff(d)) {
                var s = d
                while (isOff(s.minusDays(1))) s = s.minusDays(1)
                var e = d
                while (isOff(e.plusDays(1))) e = e.plusDays(1)
                runs += s to e
                d = e.plusDays(1)
            } else d = d.plusDays(1)
        }

        fun holidaysIn(s: LocalDate, e: LocalDate) =
            offHolidays.filterKeys { !it.isBefore(s) && !it.isAfter(e) }.values.flatten().sortedBy { it.date }

        val result = mutableListOf<LongWeekend>()
        for ((s, e) in runs) {
            val hs = holidaysIn(s, e)
            if (hs.isNotEmpty() && ChronoUnit.DAYS.between(s, e) + 1 >= 3) result += LongWeekend(s, e, hs)
        }
        // Bridges: gap of <= maxLeave workdays between two runs, at least one containing a holiday.
        for (i in 0 until runs.size - 1) {
            val (s1, e1) = runs[i]
            val (s2, e2) = runs[i + 1]
            val gap = ChronoUnit.DAYS.between(e1, s2) - 1
            if (gap in 1..maxLeave.toLong()) {
                val hs = holidaysIn(s1, e2)
                if (hs.isNotEmpty()) {
                    val leave = (1..gap).map { e1.plusDays(it) }
                    result += LongWeekend(s1, e2, hs, leave)
                }
            }
        }
        return result.sortedWith(compareBy({ it.start }, { it.leaveDays.size }))
    }
}
