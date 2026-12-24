package app.kalenderglobal.core

import app.kalenderglobal.core.holidays.UsHolidayRules
import app.kalenderglobal.core.ics.Ics
import app.kalenderglobal.core.nlp.NaturalLanguageParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class BugfixTest {
    @Test fun icsOverrideGetsOwnUidAndExcludesDate() {
        val text = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:abc@google.com
            DTSTART:20270104T200000
            DTEND:20270104T220000
            RRULE:FREQ=WEEKLY;BYDAY=MO
            SUMMARY:Futsal
            END:VEVENT
            BEGIN:VEVENT
            UID:abc@google.com
            RECURRENCE-ID:20270111T200000
            DTSTART:20270112T190000
            DTEND:20270112T210000
            SUMMARY:Futsal (pindah Selasa)
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val events = Ics.read(text, ZoneId.of("Asia/Jakarta"))
        assertEquals(2, events.size)
        assertEquals(events.size, events.map { it.uid }.toSet().size)
        val master = events.single { it.recurrence != null }
        assertEquals(listOf(LocalDate.of(2027, 1, 11)), master.exceptions)
        val moved = events.single { it.recurrence == null }
        assertEquals(LocalDate.of(2027, 1, 12), moved.date)
    }

    @Test fun usNewYearObservedOnDec31() {
        val d = LocalDate.of(2027, 12, 31)
        assertTrue(UsHolidayRules.holidays(2027).any { it.date == d && it.isDayOff })
        assertFalse(UsHolidayRules.holidays(2028).any { it.date.year != 2028 })
    }

    @Test fun tenToTwoPm() {
        val e = NaturalLanguageParser(dayFirst = false).parse("meeting 10-2pm", LocalDateTime.of(2026, 12, 8, 8, 0))
        assertEquals(LocalTime.of(10, 0), e.start)
        assertEquals(LocalTime.of(14, 0), e.end)
    }

    @Test fun threeToFivePmStillAfternoon() {
        val e = NaturalLanguageParser(dayFirst = false).parse("call 3-5pm", LocalDateTime.of(2026, 12, 8, 8, 0))
        assertEquals(LocalTime.of(15, 0), e.start)
        assertEquals(LocalTime.of(17, 0), e.end)
    }
}

class PrayerTest {
    @Test fun jakartaDailyPrayersAreInPlausibleOrder() {
        val city = app.kalenderglobal.core.ramadan.Cities.byId("id-jakarta")!!
        val p = app.kalenderglobal.core.ramadan.PrayerTimes.dailyForCity(LocalDate.of(2027, 1, 15), city)!!
        println(p)
        // Kemenag Jakarta mid-January: Subuh ~04:30, Terbit ~05:47, Dzuhur ~12:05, Ashar ~15:28, Maghrib ~18:20, Isya ~19:34.
        fun near(t: LocalTime, h: Int, m: Int, tol: Long = 6) =
            assertTrue("$t vs $h:$m", kotlin.math.abs(java.time.Duration.between(LocalTime.of(h, m), t).toMinutes()) <= tol)
        near(p.subuh, 4, 30); near(p.terbit, 5, 47); near(p.dzuhur, 12, 5); near(p.ashar, 15, 28); near(p.maghrib, 18, 20); near(p.isya, 19, 34)
        assertEquals(app.kalenderglobal.core.ramadan.Prayer.DZUHUR, p.next(LocalTime.of(9, 0))!!.first)
    }

    @Test fun riyadhIshaIsNinetyMinutesAfterMaghrib() {
        val city = app.kalenderglobal.core.ramadan.Cities.ALL.first { it.country == "SA" }
        val p = app.kalenderglobal.core.ramadan.PrayerTimes.dailyForCity(LocalDate.of(2027, 1, 15), city)!!
        assertEquals(p.maghrib.plusMinutes(90), p.isya)
    }
}

class ShiftReportTest {
    private val office = app.kalenderglobal.core.shift.ShiftPresets.byId("office_5_2")!!.build(LocalDate.of(2027, 1, 4))

    @Test fun pp35Rates() {
        val hourly = 173_000 / 173.0 // 1000 per hour
        assertEquals(1500.0, app.kalenderglobal.core.shift.ShiftReport.weekdayOvertimePay(hourly, 60), 0.01)
        assertEquals(3500.0, app.kalenderglobal.core.shift.ShiftReport.weekdayOvertimePay(hourly, 120), 0.01)
        assertEquals(16000.0 + 3000.0 + 4000.0, app.kalenderglobal.core.shift.ShiftReport.holidayPay(hourly, 600), 0.01)
    }

    @Test fun twelveHourShiftsMakeOvertimeLateInTheWeek() {
        val r = app.kalenderglobal.core.shift.ShiftPresets.byId("four_on_four_off")!!.build(LocalDate.of(2027, 1, 4)).copy(monthlyWage = 173_000)
        // Mon–Thu 4 × 11 h = 44 h → 4 h overtime on Thursday.
        val days = app.kalenderglobal.core.shift.ShiftReport.days(r, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 10), emptySet())
        assertEquals(240L, days.single { it.date == LocalDate.of(2027, 1, 7) }.overtimeMinutes)
        assertEquals(1500L + 3 * 2000L, days.single { it.date == LocalDate.of(2027, 1, 7) }.overtimePay)
        val csv = app.kalenderglobal.core.shift.ShiftReport.csv(days, "id")
        assertTrue(csv.startsWith("Tanggal,Hari"))
        assertEquals(9, csv.trim().lines().size)
    }

    @Test fun noWageNoPay() {
        val days = app.kalenderglobal.core.shift.ShiftReport.days(office, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 10), emptySet())
        assertTrue(days.all { it.overtimePay == null })
        assertEquals(null, app.kalenderglobal.core.shift.ShiftReport.pay(office, days))
    }
}
