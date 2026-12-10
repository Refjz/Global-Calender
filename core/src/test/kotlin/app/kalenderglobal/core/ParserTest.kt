package app.kalenderglobal.core

import app.kalenderglobal.core.nlp.NaturalLanguageParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ParserTest {
    // Tuesday 8 Dec 2026, 10:00
    private val now = LocalDateTime.of(2026, 12, 8, 10, 0)
    private val id = NaturalLanguageParser(dayFirst = true)
    private val us = NaturalLanguageParser(dayFirst = false)

    @Test fun englishNextFriday() {
        val e = us.parse("lunch w/ Sarah next fri 1pm", now)
        assertEquals("Lunch w/ Sarah", e.title)
        assertEquals(LocalDate.of(2026, 12, 11), e.date)
        assertEquals(LocalTime.of(13, 0), e.start)
        assertEquals(LocalTime.of(14, 0), e.end)
    }

    @Test fun indonesianTomorrowAt3MeansAfternoon() {
        val e = id.parse("rapat besok jam 3", now)
        assertEquals("Rapat", e.title)
        assertEquals(LocalDate.of(2026, 12, 9), e.date)
        assertEquals(LocalTime.of(15, 0), e.start)
    }

    @Test fun indonesianMorning() {
        val e = id.parse("senam jam 6 pagi sabtu", now)
        assertEquals("Senam", e.title)
        assertEquals(LocalTime.of(6, 0), e.start)
        assertEquals(LocalDate.of(2026, 12, 12), e.date)
    }

    @Test fun indonesianDateAndDotTime() {
        val e = id.parse("Kondangan Rina 26 desember pukul 11.30", now)
        assertEquals("Kondangan Rina", e.title)
        assertEquals(LocalDate.of(2026, 12, 26), e.date)
        assertEquals(LocalTime.of(11, 30), e.start)
    }

    @Test fun pastDateRollsToNextYear() {
        assertEquals(LocalDate.of(2027, 1, 5), id.parse("dentist 5 jan", now).date)
        assertEquals(LocalDate.of(2027, 3, 4), us.parse("dentist 3/4", now).date)
        assertEquals(LocalDate.of(2027, 4, 3), id.parse("dokter gigi 3/4", now).date)
    }

    @Test fun allDayWhenNoTime() {
        val e = id.parse("Ulang tahun Ibu lusa", now)
        assertEquals("Ulang tahun Ibu", e.title)
        assertEquals(LocalDate.of(2026, 12, 10), e.date)
        assertNull(e.start)
    }

    @Test fun timeRangeAndDuration() {
        val r = us.parse("workshop tomorrow 2-4pm", now)
        assertEquals(LocalTime.of(14, 0), r.start)
        assertEquals(LocalTime.of(16, 0), r.end)
        val d = us.parse("call with team tomorrow at 9am for 30 min", now)
        assertEquals("Call with team", d.title)
        assertEquals(LocalTime.of(9, 30), d.end)
        val r2 = id.parse("rapat jam 13.00-15.00 kamis", now)
        assertEquals(LocalTime.of(13, 0), r2.start)
        assertEquals(LocalTime.of(15, 0), r2.end)
        assertEquals(LocalDate.of(2026, 12, 10), r2.date)
    }

    @Test fun nextWeekWithWeekday() {
        val e = id.parse("review senin minggu depan jam 10", now)
        assertEquals("Review", e.title)
        assertEquals(LocalDate.of(2026, 12, 14), e.date)
        assertEquals(LocalTime.of(10, 0), e.start)
    }

    @Test fun hariMingguIsSunday() {
        val e = id.parse("gereja hari minggu jam 8 pagi", now)
        assertEquals(LocalDate.of(2026, 12, 13), e.date)
        assertEquals("Gereja", e.title)
    }

    @Test fun tonight() {
        val e = us.parse("dinner tonight", now)
        assertEquals(LocalDate.of(2026, 12, 8), e.date)
        assertEquals(LocalTime.of(19, 0), e.start)
        assertEquals("Dinner", e.title)
    }

    @Test fun passedBareTimeMeansTomorrow() {
        val e = us.parse("standup 9:15", now)
        assertEquals(LocalDate.of(2026, 12, 9), e.date)
        assertEquals(LocalTime.of(9, 15), e.start)
    }
}

class ParserRecurrenceTest {
    private val now = LocalDateTime.of(2026, 12, 8, 10, 0) // Tuesday
    private val id = NaturalLanguageParser(dayFirst = true)
    private val en = NaturalLanguageParser(dayFirst = false)

    @Test fun tiapSenin() {
        val e = id.parse("futsal tiap senin jam 8 malam", now)
        assertEquals("Futsal", e.title)
        assertEquals(app.kalenderglobal.core.recurrence.Freq.WEEKLY, e.recurrence!!.freq)
        assertEquals(listOf(1), e.recurrence!!.byDays)
        assertEquals(LocalDate.of(2026, 12, 14), e.date)
        assertEquals(LocalTime.of(20, 0), e.start)
    }

    @Test fun everyTueAndThu() {
        val e = en.parse("gym every tue and thu 6am", now)
        assertEquals("Gym", e.title)
        assertEquals(listOf(2, 4), e.recurrence!!.byDays)
        assertEquals(LocalDate.of(2026, 12, 8), e.date)
    }

    @Test fun hariKerjaAndTanggal() {
        val e = id.parse("standup tiap hari kerja jam 9", now)
        assertEquals(listOf(1, 2, 3, 4, 5), e.recurrence!!.byDays)
        assertEquals(LocalTime.of(9, 0), e.start)
        val g = id.parse("bayar kos tiap tanggal 5", now)
        assertEquals("Bayar kos", g.title)
        assertEquals(app.kalenderglobal.core.recurrence.Freq.MONTHLY, g.recurrence!!.freq)
        assertEquals(LocalDate.of(2027, 1, 5), g.date)
    }

    @Test fun tiapMingguMeansWeekly() {
        val e = id.parse("arisan tiap minggu sabtu jam 4 sore", now)
        assertEquals("Arisan", e.title)
        assertEquals(app.kalenderglobal.core.recurrence.Freq.WEEKLY, e.recurrence!!.freq)
        assertEquals(LocalDate.of(2026, 12, 12), e.date)
        assertEquals(LocalTime.of(16, 0), e.start)
    }

    @Test fun everyTwoWeeksAndReminder() {
        val e = en.parse("1:1 with Dana every 2 weeks fri 3pm remind me 15 min before", now)
        assertEquals("1:1 with Dana", e.title)
        assertEquals(2, e.recurrence!!.interval)
        assertEquals(15, e.reminderMinutes)
        val r = id.parse("rapat besok jam 10 ingatkan 1 jam sebelumnya", now)
        assertEquals("Rapat", r.title)
        assertEquals(60, r.reminderMinutes)
        assertNull(r.recurrence)
    }

    @Test fun yearlyBirthday() {
        val e = id.parse("ultah Ibu 20 januari tiap tahun", now)
        assertEquals("Ultah Ibu", e.title)
        assertEquals(app.kalenderglobal.core.recurrence.Freq.YEARLY, e.recurrence!!.freq)
        assertEquals(LocalDate.of(2027, 1, 20), e.date)
    }
}
