package app.kalenderglobal

import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import app.kalenderglobal.core.shared.Space
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.reminders.ReminderScheduler
import app.kalenderglobal.shared.SharedEvent
import app.kalenderglobal.shared.SharedStore
import app.kalenderglobal.shared.expandShared
import app.kalenderglobal.shared.sharedRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.TimeZone

class SharedEventTest {
    private val phoneZone = TimeZone.getDefault()
    private val space = Space("KG1", "Rumah", 0, me = "me")

    @Before fun tokyo() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
    @After fun restore() = TimeZone.setDefault(phoneZone)

    private val lateCall = LocalEvent(
        id = "call", title = "Video call", date = "2027-01-01", start = "22:30", end = "23:30",
        recurrence = Recurrence(Freq.WEEKLY), exceptions = listOf("2027-01-08"), reminderMinutes = 30, zone = "Asia/Jakarta",
    )

    @Test
    fun otherZoneShowsInPhoneTimeAndKeepsItsOwnDates() {
        // 22:30 in Jakarta is 00:30 the next day in Tokyo.
        val ui = listOf(SharedEvent(space, lateCall, "me")).expandShared(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 16), 0)
        assertEquals(listOf(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 16)), ui.map { it.date })
        assertEquals(LocalTime.of(0, 30), ui[0].start)
        assertEquals(LocalTime.of(1, 30), ui[0].end)
        // "Delete this date only" must use the event's own date.
        assertEquals(LocalDate.of(2027, 1, 1), ui[0].sharedRef()!!.third)
    }

    @Test
    fun reminderRingsInPhoneTime() {
        val due = ReminderScheduler.dueTimes(listOf(lateCall), LocalDateTime.of(2027, 1, 1, 12, 0), LocalDateTime.of(2027, 1, 3, 0, 0), 0)
        assertEquals(listOf(LocalDateTime.of(2027, 1, 2, 0, 0)), due.map { it.at })
    }

    @Test
    fun allDayAndPrivateEventsNeverShift() {
        val day = LocalDate.of(2027, 1, 1)
        val allDay = lateCall.copy(start = null, end = null, recurrence = null)
        assertEquals(listOf(day), allDay.times(day, day).map { it.on })
        val own = lateCall.copy(zone = null, recurrence = null)
        assertEquals(LocalTime.of(22, 30), own.times(day, day).single().start)
    }

    @Test
    fun brokenEventsFromOtherPhonesAreSkipped() {
        assertTrue(SharedStore.isSane(lateCall))
        listOf(
            lateCall.copy(date = "besok"),
            lateCall.copy(date = "0001-01-01"),
            lateCall.copy(start = "25:00"),
            lateCall.copy(zone = "Mars/Olympus"),
            lateCall.copy(recurrence = Recurrence(Freq.WEEKLY, byDays = listOf(9))),
            lateCall.copy(recurrence = Recurrence(Freq.DAILY, interval = Int.MAX_VALUE)),
            lateCall.copy(reminderMinutes = -5),
        ).forEach { assertFalse(it.toString(), SharedStore.isSane(it)) }
    }
}
