package app.kalenderglobal.core.event

import java.time.LocalDate
import java.time.LocalTime

/** Cuts an event that lasts several days into one piece per calendar day. */
object DaySpan {
    data class Slice(val date: LocalDate, val start: LocalTime?, val end: LocalTime?)

    private val DAY_END: LocalTime = LocalTime.of(23, 59)

    /** [endDate] is the last day (inclusive), or null for a one-day or overnight event. */
    fun slices(date: LocalDate, endDate: LocalDate?, start: LocalTime?, end: LocalTime?): List<Slice> {
        if (endDate == null || !endDate.isAfter(date)) return listOf(Slice(date, start, end))
        // An event that ends at 00:00 is over before its last day begins.
        val last = if (start != null && end == LocalTime.MIDNIGHT) endDate.minusDays(1) else endDate
        return generateSequence(date) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.map { d ->
            if (start == null) Slice(d, null, null)
            else Slice(d, if (d == date) start else LocalTime.MIDNIGHT, if (d == endDate) end else DAY_END)
        }.toList()
    }
}
