package app.kalenderglobal.core

import app.kalenderglobal.core.calendars.HijriCalendar
import app.kalenderglobal.core.holidays.GermanyHolidayRules
import app.kalenderglobal.core.holidays.SaudiHolidayRules
import app.kalenderglobal.core.holidays.easterSunday
import app.kalenderglobal.core.meeting.MeetingPlanner
import app.kalenderglobal.core.meeting.Participant
import app.kalenderglobal.core.meeting.Zones
import app.kalenderglobal.core.pack.BundledPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class MorePacksTest {
    @Test fun easterDates() {
        assertEquals(LocalDate.of(2026, 4, 5), easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), easterSunday(2027))
        assertEquals(LocalDate.of(2024, 3, 31), easterSunday(2024))
        assertEquals(LocalDate.of(2000, 4, 23), easterSunday(2000))
    }

    @Test fun germanyNationalAndStates() {
        assertEquals(9, GermanyHolidayRules.holidays(2027).size)
        val by = GermanyHolidayRules.holidays(2027, "BY").map { it.date }.toSet()
        assertTrue(LocalDate.of(2027, 5, 27) in by) // Fronleichnam
        assertTrue(LocalDate.of(2027, 1, 6) in by)
        assertFalse(LocalDate.of(2027, 10, 31) in by)
        val sn = GermanyHolidayRules.holidays(2027, "SN").map { it.date }.toSet()
        assertTrue(LocalDate.of(2027, 11, 17) in sn) // Buß- und Bettag
        assertTrue(LocalDate.of(2027, 10, 31) in sn)
        assertTrue(LocalDate.of(2026, 11, 18) in GermanyHolidayRules.holidays(2026, "SN").map { it.date })
        assertTrue(LocalDate.of(2027, 3, 8) in GermanyHolidayRules.holidays(2027, "BE").map { it.date })
        assertEquals(16, BundledPacks.load("DE")!!.regions.size)
    }

    @Test fun saudiHolidaysFollowUmmAlQura() {
        val hs = SaudiHolidayRules.holidays(2027)
        assertTrue(hs.any { it.date == LocalDate.of(2027, 2, 22) })
        assertTrue(hs.any { it.date == LocalDate.of(2027, 9, 23) })
        val arafah = hs.first { it.names["en"]!!.startsWith("Day of Arafah") }
        assertEquals(HijriCalendar.HijriDate(1448, 12, 9), HijriCalendar().convert(arafah.date))
        assertEquals(4, hs.count { it.names["en"]!!.startsWith("Eid al-Fitr") })
        val sa = BundledPacks.load("SA")!!
        assertEquals(setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), sa.defaults.weekendDays)
        assertTrue("hijri" in sa.defaultModules())
    }

    @Test fun meetingOverlapJakartaBerlin() {
        val day = LocalDate.of(2027, 1, 13) // Wednesday, Berlin on CET (UTC+1)
        val jkt = ZoneId.of("Asia/Jakarta")
        val people = listOf(Participant("Jakarta", jkt), Participant("Berlin", ZoneId.of("Europe/Berlin")))
        val all = MeetingPlanner.slots(day, jkt, people).filter { it.everyone }
        // Berlin 09:00-11:00 = Jakarta 15:00-17:00
        assertEquals(4, all.size)
        assertEquals(LocalTime.of(15, 0), all.first().start.toLocalTime())
        assertEquals(LocalTime.of(15, 0), MeetingPlanner.best(day, jkt, people).first().start.toLocalTime())
    }

    @Test fun meetingRespectsFridayWeekendAndHolidays() {
        val riyadh = ZoneId.of("Asia/Riyadh")
        val fri = LocalDate.of(2027, 1, 15)
        val people = listOf(
            Participant("Riyadh", riyadh, weekend = Zones.weekendFor("Asia/Riyadh")),
            Participant("Jakarta", ZoneId.of("Asia/Jakarta")),
        )
        assertTrue(MeetingPlanner.slots(fri, riyadh, people).none { it.everyone })
        // Fri: Riyadh off, Sat: both off, Sun: Jakarta off -> Monday.
        assertEquals(LocalDate.of(2027, 1, 18), MeetingPlanner.nextDayForEveryone(fri, riyadh, people))
        val withHoliday = listOf(people[0], people[1].copy(holidays = setOf(LocalDate.of(2027, 1, 18))))
        assertEquals(LocalDate.of(2027, 1, 19), MeetingPlanner.nextDayForEveryone(fri, riyadh, withHoliday))
    }
}
