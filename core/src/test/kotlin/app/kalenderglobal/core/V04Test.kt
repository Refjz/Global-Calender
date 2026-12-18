package app.kalenderglobal.core

import app.kalenderglobal.core.birthday.Birthday
import app.kalenderglobal.core.ics.Ics
import app.kalenderglobal.core.ics.IcsEvent
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.core.pack.PackVersion
import app.kalenderglobal.core.ramadan.Cities
import app.kalenderglobal.core.ramadan.PrayerTimes
import app.kalenderglobal.core.ramadan.Ramadan
import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class V04Test {
    // ---- .ics ----
    @Test fun icsRoundTrip() {
        val events = listOf(
            IcsEvent("a", "Rapat; tim, besar", LocalDate.of(2027, 1, 5), LocalTime.of(14, 0), LocalTime.of(15, 30), reminderMinutes = 30),
            IcsEvent(
                "b", "Futsal", LocalDate.of(2027, 1, 4), LocalTime.of(20, 0), LocalTime.of(22, 0),
                recurrence = Recurrence(Freq.WEEKLY, byDays = listOf(1)), exceptions = listOf(LocalDate.of(2027, 1, 11)),
            ),
            IcsEvent("c", "Ulang tahun Ibu 🎂", LocalDate.of(2027, 3, 2), recurrence = Recurrence(Freq.YEARLY)),
            IcsEvent("d", "Haul kakek", LocalDate.of(2027, 2, 1), recurrence = Recurrence(Freq.YEARLY_HIJRI)),
            IcsEvent("e", "x".repeat(200), LocalDate.of(2027, 1, 1)),
        )
        val text = Ics.write(events)
        assertTrue(text.lines().all { it.toByteArray().size <= 76 })
        val back = Ics.read(text, ZoneId.of("Asia/Jakarta"))
        assertEquals(events, back)
    }

    @Test fun icsFromGoogleExport() {
        val text = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            DTSTART:20270110T020000Z
            DTEND:20270110T030000Z
            RRULE:FREQ=WEEKLY;BYDAY=SU,MO;UNTIL=20270301T000000Z
            SUMMARY:Kelas
              online
            UID:xyz@google.com
            BEGIN:VALARM
            TRIGGER:-P1D
            END:VALARM
            END:VEVENT
            BEGIN:VEVENT
            DTSTART;TZID=Asia/Tokyo:20270110T090000
            SUMMARY:Tokyo call
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val (a, b) = Ics.read(text, ZoneId.of("Asia/Jakarta"))
        assertEquals("Kelas online", a.title)
        assertEquals(LocalTime.of(9, 0), a.start)
        assertEquals(listOf(1, 7), a.recurrence!!.byDays)
        assertEquals("2027-03-01", a.recurrence!!.until)
        assertEquals(1440, a.reminderMinutes)
        assertEquals(LocalTime.of(7, 0), b.start)
        assertNull(Ics.parseRRule("FREQ=HOURLY"))
    }

    // ---- packs ----
    @Test fun packVersionsCompareNumerically() {
        assertTrue(PackVersion.isNewer("2026.12.10", "2026.12.9"))
        assertTrue(PackVersion.isNewer("2027.1.1", "2026.12.2"))
        assertFalse(PackVersion.isNewer("2026.12.1", "2026.12.1"))
    }

    @Test fun newPacksLoad() {
        for (c in listOf("MY", "PH", "IN")) {
            val p = BundledPacks.load(c)!!
            assertEquals(c, p.country)
            val hs = p.holidaysFor(2027, p.defaultModules())
            assertTrue("$c has 2027 holidays", hs.size >= 14)
            assertTrue(hs.all { it.date.year == 2027 })
        }
        val my = BundledPacks.load("MY")!!.holidaysFor(2027, setOf("public_holidays")).map { it.date }
        assertTrue(LocalDate.of(2027, 8, 31) in my)
        assertTrue(LocalDate.of(2027, 3, 10) in my)
        val ph = BundledPacks.load("PH")!!.holidaysFor(2027, setOf("public_holidays")).map { it.date }
        assertTrue(LocalDate.of(2027, 8, 30) in ph) // last Monday of August
        val ind = BundledPacks.load("IN")!!.holidaysFor(2027, setOf("public_holidays"))
        assertEquals(17, ind.size)
        // Ramadan mode is religious, so never on by default.
        listOf("ID", "SA", "MY").forEach { c ->
            val p = BundledPacks.load(c)!!
            assertTrue(p.module("ramadan")!!.religious)
            assertFalse("ramadan" in p.defaultModules())
        }
    }

    // ---- Ramadan ----
    @Test fun ramadan1448() {
        val r = Ramadan.currentOrNext(LocalDate.of(2027, 1, 1))!!
        assertEquals(1448, r.hijriYear)
        assertEquals(LocalDate.of(2027, 2, 8), r.first) // Umm al-Qura
        assertTrue(r.days.size in 29..30)
        assertEquals(1, r.dayNumber(r.first))
        // Called during Ramadan, returns the same one.
        assertEquals(r.first, Ramadan.currentOrNext(r.first.plusDays(10))!!.first)
        // Shifting by +1 (local sighting a day earlier) moves the start a day earlier.
        assertEquals(r.first.minusDays(1), Ramadan.currentOrNext(LocalDate.of(2027, 1, 1), 1)!!.first)
    }

    private fun near(expected: String, actual: LocalTime, minutes: Long = 4) {
        val diff = Duration.between(LocalTime.parse(expected), actual).abs().toMinutes()
        assertTrue("expected ~$expected, got $actual", diff <= minutes)
    }

    @Test fun fastingTimesMatchPublishedSchedules() {
        // Kemenag Jakarta, mid-February: imsak ~04:28, subuh ~04:38, maghrib ~18:22.
        val jkt = PrayerTimes.forCity(LocalDate.of(2027, 2, 15), Cities.byId("id-jakarta")!!)!!
        near("04:28", jkt.imsak)
        near("04:38", jkt.subuh)
        near("18:22", jkt.maghrib)
        assertEquals(10, Duration.between(jkt.imsak, jkt.subuh).toMinutes())
        // Makkah, Umm al-Qura, mid-February: fajr ~05:35, sunset ~18:19.
        val mk = PrayerTimes.forCity(LocalDate.of(2027, 2, 15), Cities.byId("sa-makkah")!!)!!
        near("05:35", mk.subuh)
        near("18:19", mk.maghrib)
        // Berlin follows daylight saving: maghrib in late March is after 18:30 local.
        val ber = PrayerTimes.forCity(LocalDate.of(2027, 3, 30), Cities.byId("de-berlin")!!)!!
        assertTrue(ber.maghrib.isAfter(LocalTime.of(19, 30)))
        // Eastern Indonesia breaks the fast earlier on the clock than Jakarta? No: WIT is +2h but further east.
        assertNotNull(PrayerTimes.forCity(LocalDate.of(2027, 2, 15), Cities.byId("id-jayapura")!!))
        assertEquals(Cities.ALL.size, Cities.ALL.map { it.id }.toSet().size)
    }

    // ---- birthdays ----
    @Test fun birthdayFormats() {
        assertEquals(Birthday("A", 5, 12, 1990), Birthday.parse("A", "1990-05-12"))
        assertEquals(Birthday("A", 5, 12, null), Birthday.parse("A", "--05-12"))
        assertEquals(Birthday("A", 5, 12, null), Birthday.parse("A", "--0512"))
        assertEquals(Birthday("A", 5, 12, 1990), Birthday.parse("A", "19900512"))
        assertEquals(Birthday("A", 5, 12, 1990), Birthday.parse("A", "12.05.1990"))
        assertEquals(Birthday("A", 5, 12, null), Birthday.parse("A", "1604-05-12"))
        assertNull(Birthday.parse("A", "kemarin"))
        assertNull(Birthday.parse("A", "1990-02-30"))
    }

    @Test fun birthdayNextAndAge() {
        val b = Birthday("Budi", 2, 29, 2000)
        assertEquals(LocalDate.of(2027, 2, 28), b.nextOnOrAfter(LocalDate.of(2027, 1, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), b.nextOnOrAfter(LocalDate.of(2027, 3, 1)))
        assertEquals(27, b.ageOn(LocalDate.of(2027, 2, 28)))
        assertEquals(0L, Birthday("C", 12, 17).daysUntil(LocalDate.of(2026, 12, 17)))
        assertEquals(364L, Birthday("C", 12, 16).daysUntil(LocalDate.of(2026, 12, 17)))
    }
}
