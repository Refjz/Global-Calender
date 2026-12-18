package app.kalenderglobal.core

import app.kalenderglobal.core.holidays.HolidayType
import app.kalenderglobal.core.holidays.JapanHolidayRules
import app.kalenderglobal.core.holidays.LongWeekendFinder
import app.kalenderglobal.core.holidays.UsHolidayRules
import app.kalenderglobal.core.pack.BundledPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidaysTest {
    @Test fun japan2027MatchesCabinetOfficeList() {
        val expected = listOf(
            "01-01", "01-11", "02-11", "02-23", "03-21", "03-22", "04-29", "05-03", "05-04", "05-05",
            "07-19", "08-11", "09-20", "09-23", "10-11", "11-03", "11-23",
        ).map { LocalDate.parse("2027-$it") }
        assertEquals(expected, JapanHolidayRules.holidays(2027).map { it.date })
    }

    @Test fun japan2026HasSubstituteAndCitizensHoliday() {
        val dates = JapanHolidayRules.holidays(2026).associate { it.date to it.names["en"] }
        assertEquals("Substitute Holiday", dates[LocalDate.of(2026, 5, 6)])
        assertEquals("Citizens' Holiday", dates[LocalDate.of(2026, 9, 22)])
        assertEquals(18, dates.size)
    }

    @Test fun us2027ObservedDates() {
        val off = UsHolidayRules.holidays(2027).filter { it.isDayOff }.map { it.date }.toSet()
        assertTrue(LocalDate.of(2027, 7, 5) in off)   // July 4 is a Sunday
        assertTrue(LocalDate.of(2027, 12, 24) in off) // Christmas is a Saturday
        assertTrue(LocalDate.of(2027, 11, 25) in off) // Thanksgiving
        assertTrue(LocalDate.of(2027, 6, 18) in off)  // Juneteenth on Saturday -> Friday
    }

    @Test fun indonesiaPackCounts() {
        val id = BundledPacks.load("ID")!!
        val all = setOf("public_holidays", "collective_leave")
        val y27 = id.holidaysFor(2027, all)
        assertEquals(18, y27.count { it.type == HolidayType.PUBLIC })
        assertEquals(8, y27.count { it.type == HolidayType.COLLECTIVE_LEAVE })
        val y26 = id.holidaysFor(2026, all)
        assertEquals(17, y26.count { it.type == HolidayType.PUBLIC })
        assertEquals(8, y26.count { it.type == HolidayType.COLLECTIVE_LEAVE })
        // Collective leave hidden when the module is off.
        assertEquals(18, id.holidaysFor(2027, setOf("public_holidays")).size)
    }

    @Test fun religiousOrWetonModulesAreNotDefault() {
        val id = BundledPacks.load("ID")!!
        assertTrue("weton" !in id.defaultModules())
        assertTrue("hijri" !in id.defaultModules())
        assertTrue(BundledPacks.loadAll().size == BundledPacks.countries.size && BundledPacks.loadAll().all { p -> p.modules.filter { it.religious }.none { it.id in p.defaultModules() } })
    }

    @Test fun lebaran2027IsAFiveDayPlusBreak() {
        val id = BundledPacks.load("ID")!!
        val hs = id.holidaysFor(2027, setOf("public_holidays", "collective_leave"))
        val lw = LongWeekendFinder().find(hs, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31))
            .first { it.leaveDays.isEmpty() && LocalDate.of(2027, 3, 10) in it.start..it.end }
        // Sat 6 Mar .. Mon 15 Mar: Nyepi, cuti, Idulfitri x2, cuti x2, weekend.
        assertEquals(LocalDate.of(2027, 3, 6), lw.start)
        assertEquals(LocalDate.of(2027, 3, 15), lw.end)
        assertEquals(10, lw.length)
    }

    @Test fun bridgeDayIsSuggested() {
        // US 2027: Thanksgiving Thu 25 Nov; taking Fri 26 Nov gives Thu-Sun.
        val hs = UsHolidayRules.holidays(2027)
        val res = LongWeekendFinder().find(hs, LocalDate.of(2027, 11, 1), LocalDate.of(2027, 11, 30))
        val bridge = res.first { it.leaveDays == listOf(LocalDate.of(2027, 11, 26)) }
        assertEquals(LocalDate.of(2027, 11, 25), bridge.start)
        assertEquals(LocalDate.of(2027, 11, 28), bridge.end)
    }
}
