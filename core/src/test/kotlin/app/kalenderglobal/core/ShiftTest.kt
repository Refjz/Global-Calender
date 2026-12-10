package app.kalenderglobal.core

import app.kalenderglobal.core.shift.ShiftPresets
import app.kalenderglobal.core.shift.ShiftRotation
import app.kalenderglobal.core.shift.WorkHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ShiftTest {
    private val anchor = LocalDate.of(2027, 1, 4) // Monday
    private val factory = ShiftPresets.byId("factory_3shift")!!.build(anchor)

    @Test fun cycleRepeatsForwardAndBackward() {
        assertEquals("P", factory.shiftOn(anchor)!!.code)
        assertEquals("S", factory.shiftOn(anchor.plusDays(2))!!.code)
        assertEquals("M", factory.shiftOn(anchor.plusDays(4))!!.code)
        assertEquals("L", factory.shiftOn(anchor.plusDays(7))!!.code)
        assertEquals("P", factory.shiftOn(anchor.plusDays(8))!!.code)
        assertEquals("L", factory.shiftOn(anchor.minusDays(1))!!.code)
        assertEquals("P", factory.shiftOn(anchor.plusDays(800))!!.code) // 800 = 100 cycles
    }

    @Test fun nightShiftCrossesMidnight() {
        val m = factory.type("M")!!
        assertTrue(m.crossesMidnight)
        val (s, e) = m.interval(anchor)!!
        assertEquals(LocalDateTime.of(2027, 1, 4, 23, 0), s)
        assertEquals(LocalDateTime.of(2027, 1, 5, 7, 0), e)
        assertEquals(480, m.paidMinutes())
        assertEquals(420, WorkHours.nightMinutes(s, e)) // 23:00-06:00
    }

    @Test fun overrideSwapsOneDayOnly() {
        val swapped = factory.withOverride(anchor.plusDays(6), "P")
        assertEquals("P", swapped.shiftOn(anchor.plusDays(6))!!.code)
        assertEquals("L", swapped.shiftOn(anchor.plusDays(7))!!.code)
        // Setting it back to the pattern value removes the override.
        assertTrue(swapped.withOverride(anchor.plusDays(6), "L").overrides.isEmpty())
    }

    @Test fun summaryCountsHoursNightAndHolidays() {
        // One 8-day cycle: 6 shifts x 8h = 48h; nights: 2x7h + late shifts 2x1h (22-23).
        val sum = WorkHours.summarize(factory, anchor, anchor.plusDays(7), holidays = setOf(anchor.plusDays(1)))
        assertEquals(6, sum.shifts)
        assertEquals(48 * 60L, sum.workedMinutes)
        assertEquals(16 * 60L, sum.nightMinutes)
        assertEquals(8 * 60L, sum.holidayMinutes)
        assertEquals(mapOf("P" to 2, "S" to 2, "M" to 2, "L" to 2), sum.countByCode)
    }

    @Test fun weeklyOvertime() {
        // Mon-Sun: P P S S M M L = 6 shifts x 8h = 48h -> 8h over 40h.
        val week = WorkHours.summarize(factory, anchor, anchor.plusDays(6))
        assertEquals(8 * 60L, week.overtimeMinutes)
        val office = ShiftPresets.byId("office_5_2")!!.build(anchor)
        assertEquals(0L, WorkHours.summarize(office, anchor, anchor.plusDays(27)).overtimeMinutes)
        assertEquals(160 * 60L, WorkHours.summarize(office, anchor, anchor.plusDays(27)).workedMinutes)
    }

    @Test fun jsonRoundTrip() {
        val r = factory.withOverride(anchor, "L")
        assertEquals(r, ShiftRotation.fromJson(r.toJson()))
    }

    @Test fun allPresetsBuild() {
        ShiftPresets.all.forEach { p -> p.build(anchor).shiftOn(anchor.plusDays(100)) }
    }
}
