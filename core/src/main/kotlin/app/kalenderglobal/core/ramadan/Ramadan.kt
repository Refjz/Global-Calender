package app.kalenderglobal.core.ramadan

import app.kalenderglobal.core.calendars.HijriCalendar
import java.time.LocalDate

/** The days of a Ramadan, as the Hijri calendar (with the user's offset) places them. */
data class RamadanPeriod(val hijriYear: Int, val days: List<LocalDate>) {
    val first: LocalDate get() = days.first()
    val last: LocalDate get() = days.last()
    fun dayNumber(date: LocalDate): Int? = days.indexOf(date).takeIf { it >= 0 }?.plus(1)
    operator fun contains(date: LocalDate) = !date.isBefore(first) && !date.isAfter(last)
}

object Ramadan {
    /** The Ramadan that contains [from], or the next one. Null outside the Umm al-Qura table. */
    fun currentOrNext(from: LocalDate, hijriOffset: Int = 0): RamadanPeriod? {
        val cal = HijriCalendar(hijriOffset)
        var d = from
        val today = cal.convert(from) ?: return null
        if (today.month == 9) {
            while (cal.convert(d.minusDays(1))?.month == 9) d = d.minusDays(1)
        } else {
            var n = 0
            while (cal.convert(d)?.month != 9) {
                d = d.plusDays(1)
                if (++n > 400) return null
            }
        }
        val year = cal.convert(d)!!.year
        val days = generateSequence(d) { it.plusDays(1) }.takeWhile { cal.convert(it)?.month == 9 }.toList()
        return RamadanPeriod(year, days)
    }
}
