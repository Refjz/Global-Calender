package app.kalenderglobal.core

import app.kalenderglobal.core.event.DaySpan
import app.kalenderglobal.core.ics.Ics
import app.kalenderglobal.core.ics.IcsEvent
import app.kalenderglobal.core.nlp.NaturalLanguageParser
import app.kalenderglobal.core.payday.Payday
import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private fun d(s: String) = LocalDate.parse(s)
private fun isWeekend(x: LocalDate) = x.dayOfWeek == DayOfWeek.SATURDAY || x.dayOfWeek == DayOfWeek.SUNDAY

class PaydayTest {
    @Test fun paydayPulledIntoThePreviousMonthIsNeverInThePast() {
        // 1 Aug 2027 is a Sunday, so August's pay comes on Fri 30 July. On 31 July the next one is 1 September.
        assertEquals(d("2027-07-30"), Payday.next(d("2027-07-29"), 1, ::isWeekend))
        assertEquals(d("2027-07-30"), Payday.next(d("2027-07-30"), 1, ::isWeekend))
        assertEquals(d("2027-09-01"), Payday.next(d("2027-07-31"), 1, ::isWeekend))
    }

    @Test fun neverNegativeForAnyDayAndPayday() {
        for (day in 1..31) {
            var t = d("2027-01-01")
            while (t.year == 2027) {
                assertFalse("$t payday $day", Payday.next(t, day, ::isWeekend).isBefore(t))
                t = t.plusDays(1)
            }
        }
    }
}

class DateRangeParserTest {
    private val now = d("2026-12-08").atTime(8, 0)
    private fun p(s: String, at: java.time.LocalDateTime = now) = NaturalLanguageParser(dayFirst = true).parse(s, at)

    @Test fun dayRangeInOneMonth() {
        for (s in listOf("cuti 24-26 des", "cuti 24 - 26 desember 2026", "cuti tgl 24 sampai 26 des", "cuti dec 24-26", "cuti 24 des - 26 des")) {
            val e = p(s)
            assertEquals(s, "Cuti", e.title)
            assertEquals(s, d("2026-12-24"), e.date)
            assertEquals(s, d("2026-12-26"), e.endDate)
            assertNull(s, e.start)
        }
    }

    @Test fun rangeAcrossNewYear() {
        val e = p("mudik 28 des - 3 jan")
        assertEquals("Mudik", e.title)
        assertEquals(d("2026-12-28"), e.date)
        assertEquals(d("2027-01-03"), e.endDate)
    }

    @Test fun rangeInProgressIsNotPushedToNextYear() {
        val e = p("cuti 24-26 des", d("2026-12-25").atTime(8, 0))
        assertEquals(d("2026-12-24"), e.date)
        assertEquals(d("2026-12-26"), e.endDate)
    }

    @Test fun rangeWithATimeRepeatsDaily() {
        val e = p("workshop 24-26 des jam 9-12")
        assertEquals("Workshop", e.title)
        assertEquals(LocalTime.of(9, 0), e.start)
        assertEquals(LocalTime.of(12, 0), e.end)
        assertNull(e.endDate)
        assertEquals(Recurrence(Freq.DAILY, until = "2026-12-26"), e.recurrence)
    }

    @Test fun rangeWithoutMonth() {
        val e = p("cuti tgl 24-26")
        assertEquals(d("2026-12-24"), e.date)
        assertEquals(d("2026-12-26"), e.endDate)
        assertEquals("Cuti", e.title)
    }

    @Test fun timeRangesStillWork() {
        val e = p("rapat besok jam 3-5")
        assertEquals(LocalTime.of(15, 0), e.start)
        assertNull(e.endDate)
        val f = p("rapat jam 9-11 24 des")
        assertEquals(LocalTime.of(9, 0), f.start)
        assertEquals(d("2026-12-24"), f.date)
        assertNull(f.endDate)
    }

    @Test fun the31stSkipsMonthsWithoutIt() {
        val nov = d("2026-11-05").atTime(8, 0)
        assertEquals(d("2026-12-31"), p("bayar pajak tgl 31", nov).date)
        assertEquals(d("2027-03-30"), p("servis tanggal 30", d("2027-02-02").atTime(8, 0)).date)
        // A monthly series must start on a real 31st, or it would repeat on the 30th forever.
        assertEquals(d("2026-12-31"), p("bayar kos tiap tanggal 31", nov).date)
    }

    @Test fun impossibleDatesStayVisibleInTheTitle() {
        assertTrue(p("bayar tgl 45").title.contains("45"))
        assertTrue(p("bayar 31 feb").title.contains("31 feb"))
        assertEquals(d("2028-02-29"), p("ulang tahun 29 feb").date)
    }
}

class IcsRulesTest {
    private val jkt = ZoneId.of("Asia/Jakarta")
    private fun event(vararg lines: String) =
        Ics.read((listOf("BEGIN:VCALENDAR", "BEGIN:VEVENT", "UID:x", "SUMMARY:Rapat") + lines + listOf("END:VEVENT", "END:VCALENDAR")).joinToString("\r\n"), jkt).single()

    private fun days(rule: String, start: String, to: String): List<LocalDate> {
        val r = Ics.parseRRule(rule)!!
        return r.occurrences(d(start), d(start), d(to))
    }

    @Test fun secondMondayOfEachMonth() {
        val want = listOf("2027-01-11", "2027-02-08", "2027-03-08").map(::d)
        assertEquals(want, days("FREQ=MONTHLY;BYDAY=2MO", "2027-01-11", "2027-03-31"))
        assertEquals(want, days("FREQ=MONTHLY;BYDAY=MO;BYSETPOS=2", "2027-01-11", "2027-03-31"))
    }

    @Test fun lastFridayAndLastWorkday() {
        assertEquals(listOf("2027-01-29", "2027-02-26", "2027-03-26").map(::d), days("FREQ=MONTHLY;BYDAY=-1FR", "2027-01-29", "2027-03-31"))
        assertEquals(
            listOf("2027-01-29", "2027-02-26", "2027-03-31").map(::d),
            days("FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1", "2027-01-29", "2027-03-31"),
        )
    }

    @Test fun fifthMondaySkipsMonthsWithoutOne() {
        assertEquals(listOf("2027-03-29", "2027-05-31").map(::d), days("FREQ=MONTHLY;BYDAY=5MO", "2027-03-29", "2027-06-30"))
    }

    @Test fun severalWeeksAndSeveralDates() {
        assertEquals(listOf("2027-01-04", "2027-01-18", "2027-02-01", "2027-02-15").map(::d), days("FREQ=MONTHLY;BYDAY=1MO,3MO", "2027-01-04", "2027-02-28"))
        assertEquals(listOf("2027-01-15", "2027-01-31", "2027-02-15", "2027-02-28").map(::d), days("FREQ=MONTHLY;BYMONTHDAY=15,-1", "2027-01-15", "2027-02-28"))
    }

    @Test fun yearlyOnAWeekday() {
        assertEquals(listOf("2027-11-25", "2028-11-23").map(::d), days("FREQ=YEARLY;BYMONTH=11;BYDAY=4TH", "2027-11-25", "2028-12-31"))
    }

    @Test fun plainRulesAreUnchanged() {
        assertEquals(Recurrence(Freq.MONTHLY), Ics.parseRRule("FREQ=MONTHLY"))
        assertEquals(Recurrence(Freq.WEEKLY, byDays = listOf(1, 3)), Ics.parseRRule("FREQ=WEEKLY;WKST=SU;BYDAY=MO,WE"))
        // Google writes the date out even though it's the start's own.
        assertEquals(Recurrence(Freq.MONTHLY), event("DTSTART:20270115T090000", "RRULE:FREQ=MONTHLY;BYMONTHDAY=15").recurrence)
        assertEquals(Recurrence(Freq.YEARLY), event("DTSTART:20270115T090000", "RRULE:FREQ=YEARLY;BYMONTH=1;BYMONTHDAY=15").recurrence)
    }

    @Test fun rulesWeCantExpressBecomeOneEventAndSaySo() {
        for (r in listOf("FREQ=HOURLY", "FREQ=MONTHLY;BYDAY=1MO,3WE", "FREQ=YEARLY;BYWEEKNO=20", "FREQ=DAILY;BYMONTH=1", "FREQ=MONTHLY;BYDAY=MO")) {
            val e = event("DTSTART:20270115T090000", "RRULE:$r")
            assertNull(r, e.recurrence)
            assertTrue(r, e.ruleDropped)
        }
        assertFalse(event("DTSTART:20270115T090000").ruleDropped)
    }

    @Test fun newRulesSurviveExportAndDeviceCalendars() {
        for (rule in listOf(
            "FREQ=MONTHLY;BYDAY=2MO", "FREQ=MONTHLY;BYDAY=-1FR", "FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1",
            "FREQ=MONTHLY;BYDAY=1MO,3MO", "FREQ=MONTHLY;BYMONTHDAY=15,-1", "FREQ=YEARLY;BYMONTH=11;BYDAY=4TH",
        )) {
            val r = Ics.parseRRule(rule)!!
            assertEquals(rule, r.toRRule())
        }
    }

    @Test fun describesOrdinals() {
        assertEquals("Setiap bulan, Senin ke-2", Ics.parseRRule("FREQ=MONTHLY;BYDAY=2MO")!!.describe("id"))
        assertEquals("Every month on the last Fri", Ics.parseRRule("FREQ=MONTHLY;BYDAY=-1FR")!!.describe("en"))
    }

    @Test fun multiDayAllDayKeepsItsLength() {
        val e = event("DTSTART;VALUE=DATE:20270308", "DTEND;VALUE=DATE:20270313")
        assertEquals(d("2027-03-08"), e.date)
        assertEquals(d("2027-03-12"), e.endDate)
        assertNull(event("DTSTART;VALUE=DATE:20270308", "DTEND;VALUE=DATE:20270309").endDate)
        assertEquals(d("2027-03-10"), event("DTSTART;VALUE=DATE:20270308", "DURATION:P3D").endDate)
    }

    @Test fun multiDayTimedKeepsItsEndButOvernightStaysShort() {
        val e = event("DTSTART:20270305T180000", "DTEND:20270307T120000")
        assertEquals(d("2027-03-07"), e.endDate)
        assertEquals(LocalTime.of(12, 0), e.end)
        val night = event("DTSTART:20270305T220000", "DTEND:20270306T060000")
        assertNull(night.endDate)
        assertEquals(LocalTime.of(6, 0), night.end)
        assertEquals(LocalTime.of(10, 30), event("DTSTART:20270305T090000", "DURATION:PT1H30M").end)
    }

    @Test fun multiDayRoundTrip() {
        val src = listOf(
            IcsEvent("a", "Mudik", d("2027-03-08"), endDate = d("2027-03-14")),
            IcsEvent("b", "Kemah", d("2027-03-05"), LocalTime.of(18, 0), LocalTime.of(12, 0), endDate = d("2027-03-07")),
        )
        assertEquals(src, Ics.read(Ics.write(src), jkt))
    }
}

class DaySpanTest {
    @Test fun allDaySpansEveryDay() {
        val s = DaySpan.slices(d("2027-03-08"), d("2027-03-10"), null, null)
        assertEquals(listOf("2027-03-08", "2027-03-09", "2027-03-10").map(::d), s.map { it.date })
        assertTrue(s.all { it.start == null && it.end == null })
    }

    @Test fun timedSpanOnlyHasRealTimesAtItsEnds() {
        val s = DaySpan.slices(d("2027-03-05"), d("2027-03-07"), LocalTime.of(18, 0), LocalTime.of(12, 0))
        assertEquals(LocalTime.of(18, 0), s[0].start)
        assertEquals(LocalTime.MIDNIGHT, s[1].start)
        assertEquals(LocalTime.of(23, 59), s[1].end)
        assertEquals(LocalTime.of(12, 0), s[2].end)
    }

    @Test fun endingAtMidnightDoesNotTouchTheNextDay() {
        assertEquals(2, DaySpan.slices(d("2027-03-05"), d("2027-03-07"), LocalTime.of(18, 0), LocalTime.MIDNIGHT).size)
    }

    @Test fun singleDayIsOneSlice() {
        val s = DaySpan.slices(d("2027-03-05"), null, LocalTime.of(22, 0), LocalTime.of(6, 0)).single()
        assertEquals(LocalTime.of(22, 0), s.start)
        assertEquals(LocalTime.of(6, 0), s.end)
    }
}
