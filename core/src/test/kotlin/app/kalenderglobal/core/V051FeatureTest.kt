package app.kalenderglobal.core

import app.kalenderglobal.core.holidays.LeavePlanner
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.core.ramadan.Cities
import app.kalenderglobal.core.ramadan.FastingAlarm
import app.kalenderglobal.core.ramadan.FastingAlarms
import app.kalenderglobal.core.ramadan.PrayerTimes
import app.kalenderglobal.core.ramadan.Ramadan
import app.kalenderglobal.core.rating.RatingPolicy
import app.kalenderglobal.core.rating.RatingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private fun d(s: String) = LocalDate.parse(s)

class FastingAlarmsTest {
    private val jakarta = Cities.byId("id-jakarta")!!
    private val jkt = ZoneId.of("Asia/Jakarta")
    private val period = Ramadan.currentOrNext(d("2027-02-01"))!!
    private val both = setOf(FastingAlarm.SAHUR, FastingAlarm.BUKA)

    @Test fun beforeRamadanTheFirstAlarmIsTheFirstSahur() {
        val n = FastingAlarms.next(d("2027-01-01").atTime(12, 0).atZone(jkt), jakarta, both, sahurMinutes = 45)!!
        val imsak = PrayerTimes.forCity(period.first, jakarta)!!.imsak
        assertEquals(FastingAlarm.SAHUR, n.kind)
        assertEquals(period.first.atTime(imsak).minusMinutes(45), n.at.toLocalDateTime())
    }

    @Test fun afterSahurComesBukaThenNextDaysSahur() {
        val day = period.first.plusDays(3)
        val buka = FastingAlarms.next(day.atTime(12, 0).atZone(jkt), jakarta, both, 45)!!
        assertEquals(FastingAlarm.BUKA, buka.kind)
        assertEquals(PrayerTimes.forCity(day, jakarta)!!.maghrib, buka.at.toLocalTime())
        val after = FastingAlarms.next(buka.at, jakarta, both, 45)!!
        assertEquals(FastingAlarm.SAHUR, after.kind)
        assertEquals(day.plusDays(1), after.at.toLocalDate())
    }

    @Test fun onlyTheKindsAskedFor() {
        val n = FastingAlarms.next(period.first.atTime(0, 5).atZone(jkt), jakarta, setOf(FastingAlarm.BUKA), 45)!!
        assertEquals(FastingAlarm.BUKA, n.kind)
        assertNull(FastingAlarms.next(period.first.atTime(0, 5).atZone(jkt), jakarta, emptySet(), 45))
    }

    @Test fun lastBukaIsFollowedByNextYear() {
        val lastBuka = FastingAlarms.next(period.last.atTime(12, 0).atZone(jkt), jakarta, both, 45)!!
        assertEquals(period.last, lastBuka.at.toLocalDate())
        val next = FastingAlarms.next(lastBuka.at, jakarta, both, 45)!!
        assertEquals(Ramadan.currentOrNext(period.last.plusDays(1))!!.first, next.at.toLocalDate())
    }

    @Test fun hijriOffsetMovesTheStart() {
        val n = FastingAlarms.next(d("2027-01-01").atTime(12, 0).atZone(jkt), jakarta, both, 45, hijriOffset = -1)!!
        assertEquals(period.first.plusDays(1), n.at.toLocalDate())
    }

    @Test fun phoneInAnotherZoneStillRingsAtTheCitysTime() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val a = FastingAlarms.next(period.first.atTime(12, 0).atZone(jkt), jakarta, both, 45)!!
        val b = FastingAlarms.next(period.first.atTime(12, 0).atZone(jkt).withZoneSameInstant(tokyo), jakarta, both, 45)!!
        assertEquals(a.at.toInstant(), b.at.toInstant())
    }
}

class LeavePlannerTest {
    private val pack = BundledPacks.load("ID")!!
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private val holidays = (2026..2028).flatMap { pack.holidaysFor(it, pack.defaultModules()) }
    private val planner = LeavePlanner(weekend, holidays)
    private val from = d("2027-01-01")
    private val to = d("2027-12-31")

    private fun off(x: LocalDate) = x.dayOfWeek in weekend || holidays.any { it.date == x && it.isDayOff }

    /** Slow but obviously right: every window, counted day by day. */
    private fun bruteLongest(budget: Int): Int {
        var best = 0
        var s = from
        while (!s.isAfter(to)) {
            var leave = 0
            var e = s
            while (!e.isAfter(to)) {
                if (!off(e)) leave++
                if (leave > budget) break
                best = maxOf(best, (ChronoUnit.DAYS.between(s, e) + 1).toInt())
                e = e.plusDays(1)
            }
            s = s.plusDays(1)
        }
        return best
    }

    @Test fun longestBreakMatchesBruteForce() {
        for (n in 1..14) assertEquals("budget $n", bruteLongest(n), planner.longest(n, from, to).first().length)
    }

    @Test fun suggestionsNeverOverspendAndNameTheRightDays() {
        for (n in 1..12) {
            for (b in planner.longest(n, from, to) + planner.spread(n, from, to)) {
                assertTrue(b.leaveDays.size in 1..n)
                val workdays = generateSequence(b.start) { it.plusDays(1) }.takeWhile { !it.isAfter(b.end) }.filterNot(::off).toList()
                assertEquals(workdays, b.leaveDays)
            }
        }
    }

    @Test fun longestListHasNoOverlaps() {
        val l = planner.longest(5, from, to)
        assertTrue(l.size > 1)
        for (a in l) for (b in l) if (a !== b) assertTrue(a.end < b.start || b.end < a.start)
        assertEquals(l.map { it.length }.sortedDescending(), l.map { it.length })
    }

    @Test fun spreadStaysInBudgetWithoutOverlapAndInOrder() {
        for (n in 1..12) {
            val plan = planner.spread(n, from, to)
            assertTrue(plan.sumOf { it.leaveDays.size } <= n)
            plan.zipWithNext { a, b -> assertTrue(a.end < b.start) }
            assertTrue(plan.all { it.length >= 4 && it.holidays.isNotEmpty() })
        }
    }

    @Test fun moreLeaveNeverGivesLess() {
        val totals = (1..12).map { n -> planner.spread(n, from, to).sumOf { it.length } }
        assertEquals(totals.sorted(), totals)
    }

    @Test fun zeroLeaveOrNoRangeGivesNothing() {
        assertTrue(planner.longest(0, from, to).isEmpty())
        assertTrue(planner.spread(0, from, to).isEmpty())
        assertTrue(planner.longest(3, to, from).isEmpty())
    }
}

class RatingPolicyTest {
    private val day0 = d("2027-01-01")
    private fun used(vararg days: Int) = days.fold(RatingState()) { s, n -> RatingPolicy.opened(s, day0.plusDays(n.toLong())) }

    @Test fun notInTheFirstWeekOrAfterOneVisit() {
        assertFalse(RatingPolicy.shouldAsk(used(0), day0))
        assertFalse(RatingPolicy.shouldAsk(used(0, 1, 2, 3, 4, 5), day0.plusDays(5)))
        assertFalse(RatingPolicy.shouldAsk(used(0, 30), day0.plusDays(30)))
    }

    @Test fun asksOnceUsedOnFiveDaysOverAWeek() {
        assertTrue(RatingPolicy.shouldAsk(used(0, 2, 4, 6, 8), day0.plusDays(8)))
    }

    @Test fun openingTwiceOnADayCountsOnce() {
        assertEquals(1, used(0, 0, 0).days)
    }

    @Test fun waitsThreeMonthsAndStopsAfterThreeAsks() {
        var s = used(0, 2, 4, 6, 8)
        var today = day0.plusDays(8)
        s = RatingPolicy.asked(s, today)
        assertFalse(RatingPolicy.shouldAsk(s, today.plusDays(89)))
        repeat(2) {
            today = today.plusDays(90)
            assertTrue(RatingPolicy.shouldAsk(s, today))
            s = RatingPolicy.asked(s, today)
        }
        assertFalse(RatingPolicy.shouldAsk(s, today.plusDays(900)))
    }
}
