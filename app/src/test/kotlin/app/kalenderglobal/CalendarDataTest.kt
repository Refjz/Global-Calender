package app.kalenderglobal

import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import app.kalenderglobal.data.AppSettings
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.data.expand
import app.kalenderglobal.data.localId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

private fun d(s: String) = LocalDate.parse(s)

fun engineFor(country: String, change: (AppSettings) -> AppSettings = { it }): CalendarEngine {
    val packs = BundledPacks.loadAll().associateBy { it.country }
    val modules = packs.getValue(country).defaultModules().map { "$country:$it" }.toSet()
    return CalendarEngine(packs, change(AppSettings(onboarded = true, primaryCountry = country, modules = modules)), BundledPacks.load("XX")!!)
}

class CalendarDataTest {
    @Test fun fridayIsRedInSaudiArabiaAndSundayIsNot() {
        val sa = engineFor("SA")
        assertEquals(DayOfWeek.FRIDAY, sa.redWeekday)
        assertTrue(sa.isRedDay(d("2027-01-08")))
        assertFalse(sa.isRedDay(d("2027-01-10")))
        for (c in BundledPacks.countries - "SA") assertEquals(c, DayOfWeek.SUNDAY, engineFor(c).redWeekday)
    }

    @Test fun paydayChipIsNeverNegative() {
        val e = engineFor("ID") { it.copy(paydayDay = 1) }
        assertEquals(32, e.daysUntilPayday(d("2027-07-31")))
    }

    @Test fun multiDayEventShowsOnEveryDayAlsoWhenItStartedEarlier() {
        val e = LocalEvent(id = "x", title = "Mudik", date = "2027-03-08", endDate = "2027-03-12")
        val shown = listOf(e).expand(d("2027-03-10"), d("2027-03-31"), 0)
        assertEquals(listOf("2027-03-10", "2027-03-11", "2027-03-12").map(::d), shown.map { it.date })
        assertTrue(shown.all { it.occurrence == d("2027-03-08") && it.localId() == "x" })
    }

    @Test fun overlappingRepeatsKeepUniqueKeys() {
        val e = LocalEvent(id = "x", title = "Piket", date = "2027-03-01", endDate = "2027-03-10", recurrence = Recurrence(Freq.WEEKLY))
        val shown = listOf(e).expand(d("2027-03-01"), d("2027-03-31"), 0)
        assertEquals(shown.size, shown.map { it.key }.toSet().size)
    }
}
