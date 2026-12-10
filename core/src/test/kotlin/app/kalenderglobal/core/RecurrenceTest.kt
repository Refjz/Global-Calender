package app.kalenderglobal.core

import app.kalenderglobal.core.calendars.HijriCalendar
import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun weeklyOnSeveralDays() {
        val r = Recurrence(Freq.WEEKLY, byDays = listOf(1, 3))
        assertEquals(
            listOf("2027-01-04", "2027-01-06", "2027-01-11", "2027-01-13").map(::d),
            r.occurrences(d("2027-01-04"), d("2027-01-01"), d("2027-01-14")),
        )
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE", r.toRRule())
    }

    @Test fun everyTwoWeeksSkipsAlternateWeeks() {
        val r = Recurrence(Freq.WEEKLY, interval = 2)
        assertEquals(listOf(d("2027-01-05"), d("2027-01-19")), r.occurrences(d("2027-01-05"), d("2027-01-01"), d("2027-01-31")))
    }

    @Test fun monthlyOn31ClampsToMonthEnd() {
        val r = Recurrence(Freq.MONTHLY)
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30").map(::d),
            r.occurrences(d("2027-01-31"), d("2027-01-01"), d("2027-04-30")),
        )
    }

    @Test fun countAndUntil() {
        assertEquals(3, Recurrence(Freq.DAILY, count = 3).occurrences(d("2027-01-01"), d("2027-01-01"), d("2027-12-31")).size)
        assertEquals(10, Recurrence(Freq.DAILY, until = "2027-01-10").occurrences(d("2027-01-01"), d("2027-01-01"), d("2027-12-31")).size)
        assertNull(Recurrence(Freq.DAILY, until = "2027-01-10").next(d("2027-01-01"), d("2027-02-01")))
    }

    @Test fun yearlyLeapDay() {
        val r = Recurrence(Freq.YEARLY)
        assertEquals(d("2027-02-28"), r.next(d("2024-02-29"), d("2027-01-01")))
    }

    @Test fun hijriYearlyKeepsHijriDate() {
        val start = d("2026-03-20") // 1 Shawwal 1447 (Umm al-Qura)
        val next = Recurrence(Freq.YEARLY_HIJRI).next(start, d("2026-04-01"))!!
        assertEquals(HijriCalendar.HijriDate(1448, 10, 1), HijriCalendar().convert(next))
        assertNull(Recurrence(Freq.YEARLY_HIJRI).toRRule())
        assertEquals("Setiap tahun (kalender Hijriah)", Recurrence(Freq.YEARLY_HIJRI).describe("id"))
    }
}
