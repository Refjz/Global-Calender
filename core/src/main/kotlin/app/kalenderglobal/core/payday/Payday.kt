package app.kalenderglobal.core.payday

import java.time.LocalDate

object Payday {
    /**
     * The next payday on or after [today]. [day] is the day of the month (clamped in short
     * months); when it falls on a day off, pay comes on the workday before, which can be in
     * the previous month (payday 1 on a Sunday is paid on the 30th).
     */
    fun next(today: LocalDate, day: Int, isDayOff: (LocalDate) -> Boolean): LocalDate =
        generateSequence(today.withDayOfMonth(1)) { it.plusMonths(1) }
            .map { month ->
                var d = month.withDayOfMonth(day.coerceIn(1, month.lengthOfMonth()))
                while (isDayOff(d)) d = d.minusDays(1)
                d
            }
            .first { !it.isBefore(today) }
}
