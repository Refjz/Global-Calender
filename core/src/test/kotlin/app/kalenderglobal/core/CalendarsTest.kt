package app.kalenderglobal.core

import app.kalenderglobal.core.calendars.BuddhistEraCalendar
import app.kalenderglobal.core.calendars.HijriCalendar
import app.kalenderglobal.core.calendars.JapaneseEraCalendar
import app.kalenderglobal.core.calendars.JavaneseCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalendarsTest {
    @Test fun wetonAnchorIsJumatLegi() {
        assertEquals("Jumat Legi", JavaneseCalendar.weton(LocalDate.of(1945, 8, 17)).toString())
    }

    @Test fun pasaranCyclesEveryFiveDays() {
        val d = LocalDate.of(2027, 1, 1)
        assertEquals(JavaneseCalendar.pasaran(d), JavaneseCalendar.pasaran(d.plusDays(35)))
        assertEquals(5, (0L until 5).map { JavaneseCalendar.pasaran(d.plusDays(it)) }.toSet().size)
    }

    @Test fun neptuOfJumatLegiIs11() {
        assertEquals(11, JavaneseCalendar.weton(LocalDate.of(1945, 8, 17)).neptu)
    }

    @Test fun reiwaYears() {
        assertEquals("令和" to 9, JapaneseEraCalendar.eraYear(LocalDate.of(2027, 1, 1)))
        assertEquals("令和" to 1, JapaneseEraCalendar.eraYear(LocalDate.of(2019, 5, 1)))
        assertEquals("平成" to 31, JapaneseEraCalendar.eraYear(LocalDate.of(2019, 4, 30)))
        assertEquals("令和元", JapaneseEraCalendar.label(LocalDate.of(2019, 6, 1), "ja")!!.short)
    }

    @Test fun buddhistYear() {
        assertEquals("2570", BuddhistEraCalendar.label(LocalDate.of(2027, 1, 1), "th").short)
    }

    @Test fun hijriEidAlFitr1447() {
        // Umm al-Qura: 1 Shawwal 1447 = 20 March 2026.
        assertEquals(HijriCalendar.HijriDate(1447, 10, 1), HijriCalendar().convert(LocalDate.of(2026, 3, 20)))
        // Indonesia celebrated a day later; an offset of -1 lines it up.
        assertEquals(HijriCalendar.HijriDate(1447, 10, 1), HijriCalendar(-1).convert(LocalDate.of(2026, 3, 21)))
    }
}
