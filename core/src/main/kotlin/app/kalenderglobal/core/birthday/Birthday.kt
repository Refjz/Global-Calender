package app.kalenderglobal.core.birthday

import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.ChronoUnit

/** A yearly date from a contact; [year] is null when the contact has no birth year. */
data class Birthday(val name: String, val month: Int, val day: Int, val year: Int? = null) {
    /** This birthday in [y]; 29 February falls on 28 February in other years. */
    fun inYear(y: Int): LocalDate =
        if (month == 2 && day == 29 && !java.time.Year.isLeap(y.toLong())) LocalDate.of(y, 2, 28) else LocalDate.of(y, month, day)

    fun nextOnOrAfter(date: LocalDate): LocalDate = inYear(date.year).let { if (it.isBefore(date)) inYear(date.year + 1) else it }

    /** Age reached on [date]'s birthday, or null without a birth year. */
    fun ageOn(date: LocalDate): Int? = year?.let { date.year - it }?.takeIf { it in 1..130 }

    fun daysUntil(today: LocalDate): Long = ChronoUnit.DAYS.between(today, nextOnOrAfter(today))

    companion object {
        /**
         * Contact apps store birthdays as "1990-05-12", "--05-12" (no year),
         * "19900512", "12.05.1990" or "05/12/1990". Returns null for anything else.
         */
        fun parse(name: String, raw: String): Birthday? {
            val s = raw.trim().substringBefore('T')
            Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").matchEntire(s)?.let { m ->
                val (y, mo, d) = m.destructured
                return make(name, mo.toInt(), d.toInt(), y.toInt())
            }
            Regex("""^--(\d{1,2})-?(\d{1,2})$""").matchEntire(s)?.let { m ->
                val (mo, d) = m.destructured
                return make(name, mo.toInt(), d.toInt(), null)
            }
            Regex("""^(\d{4})(\d{2})(\d{2})$""").matchEntire(s)?.let { m ->
                val (y, mo, d) = m.destructured
                return make(name, mo.toInt(), d.toInt(), y.toInt())
            }
            Regex("""^(\d{1,2})\.(\d{1,2})\.(\d{4})$""").matchEntire(s)?.let { m ->
                val (d, mo, y) = m.destructured
                return make(name, mo.toInt(), d.toInt(), y.toInt())
            }
            Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""").matchEntire(s)?.let { m ->
                val (mo, d, y) = m.destructured
                return make(name, mo.toInt(), d.toInt(), y.toInt())
            }
            return null
        }

        private fun make(name: String, month: Int, day: Int, year: Int?): Birthday? {
            if (month !in 1..12 || day < 1) return null
            if (runCatching { MonthDay.of(month, day) }.isFailure) return null
            // Some apps store "no year" as 1604 or 0000.
            val y = year?.takeIf { it in 1850..2100 }
            return Birthday(name, month, day, y)
        }
    }
}
