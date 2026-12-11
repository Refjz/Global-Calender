package app.kalenderglobal.core.meeting

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One participant/location: a time zone with its working hours and weekend. */
data class Participant(
    val label: String,
    val zone: ZoneId,
    val workStart: LocalTime = LocalTime.of(9, 0),
    val workEnd: LocalTime = LocalTime.of(17, 0),
    val weekend: Set<DayOfWeek> = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
    /** Public holidays for this person (from their Culture Pack), in their local dates. */
    val holidays: Set<LocalDate> = emptySet(),
) {
    fun isWorking(t: ZonedDateTime): Boolean {
        val local = t.withZoneSameInstant(zone)
        if (local.dayOfWeek in weekend || local.toLocalDate() in holidays) return false
        val lt = local.toLocalTime()
        return if (workEnd.isAfter(workStart)) !lt.isBefore(workStart) && lt.isBefore(workEnd)
        else !lt.isBefore(workStart) || lt.isBefore(workEnd) // night workers
    }
}

data class Slot(
    val start: ZonedDateTime,
    val end: ZonedDateTime,
    /** How many participants are inside working hours for the whole slot. */
    val available: Int,
    val total: Int,
) {
    val everyone: Boolean get() = available == total
}

/**
 * Finds meeting times across time zones: walks the chosen day in the
 * organiser's zone in [step] increments and scores each slot by how many
 * people are within their working hours, respecting their weekends and
 * public holidays (e.g. Friday–Saturday weekends in Saudi Arabia).
 */
object MeetingPlanner {
    fun slots(
        day: LocalDate,
        organiserZone: ZoneId,
        people: List<Participant>,
        length: Duration = Duration.ofMinutes(30),
        step: Duration = Duration.ofMinutes(30),
    ): List<Slot> {
        val out = mutableListOf<Slot>()
        var t = day.atStartOfDay(organiserZone)
        val endOfDay = day.plusDays(1).atStartOfDay(organiserZone)
        while (t.isBefore(endOfDay)) {
            val e = t.plus(length)
            // A person counts if both the start and the last minute are in working time.
            val n = people.count { it.isWorking(t) && it.isWorking(e.minusMinutes(1)) }
            out += Slot(t, e, n, people.size)
            t = t.plus(step)
        }
        return out
    }

    /** Best slots: everyone available first, then the most people; earliest first within a tie. */
    fun best(
        day: LocalDate,
        organiserZone: ZoneId,
        people: List<Participant>,
        length: Duration = Duration.ofMinutes(30),
        limit: Int = 5,
    ): List<Slot> = slots(day, organiserZone, people, length)
        .filter { it.available > 0 }
        .sortedWith(compareByDescending<Slot> { it.available }.thenBy { it.start })
        .take(limit)

    /** Next day (from [from], up to 14 days ahead) with a slot that suits everyone. */
    fun nextDayForEveryone(from: LocalDate, organiserZone: ZoneId, people: List<Participant>, length: Duration = Duration.ofMinutes(30)): LocalDate? =
        (0L until 14L).map { from.plusDays(it) }.firstOrNull { d -> slots(d, organiserZone, people, length).any { it.everyone } }
}

/** Common zones for the picker, with a city label. */
object Zones {
    val common: List<Pair<String, String>> = listOf(
        "Jakarta" to "Asia/Jakarta", "Makassar" to "Asia/Makassar", "Jayapura" to "Asia/Jayapura",
        "Singapore" to "Asia/Singapore", "Kuala Lumpur" to "Asia/Kuala_Lumpur", "Bangkok" to "Asia/Bangkok",
        "Manila" to "Asia/Manila", "Ho Chi Minh" to "Asia/Ho_Chi_Minh", "Tokyo" to "Asia/Tokyo", "Seoul" to "Asia/Seoul",
        "Shanghai" to "Asia/Shanghai", "Hong Kong" to "Asia/Hong_Kong", "Taipei" to "Asia/Taipei",
        "Kolkata" to "Asia/Kolkata", "Dubai" to "Asia/Dubai", "Riyadh" to "Asia/Riyadh", "Tehran" to "Asia/Tehran",
        "Jerusalem" to "Asia/Jerusalem", "Istanbul" to "Europe/Istanbul", "Moscow" to "Europe/Moscow",
        "Berlin" to "Europe/Berlin", "Amsterdam" to "Europe/Amsterdam", "Paris" to "Europe/Paris", "London" to "Europe/London",
        "Lisbon" to "Europe/Lisbon", "Cairo" to "Africa/Cairo", "Lagos" to "Africa/Lagos", "Nairobi" to "Africa/Nairobi",
        "Addis Ababa" to "Africa/Addis_Ababa", "Johannesburg" to "Africa/Johannesburg",
        "New York" to "America/New_York", "Chicago" to "America/Chicago", "Denver" to "America/Denver",
        "Los Angeles" to "America/Los_Angeles", "Toronto" to "America/Toronto", "Mexico City" to "America/Mexico_City",
        "São Paulo" to "America/Sao_Paulo", "Buenos Aires" to "America/Argentina/Buenos_Aires",
        "Sydney" to "Australia/Sydney", "Perth" to "Australia/Perth", "Auckland" to "Pacific/Auckland",
        "Honolulu" to "Pacific/Honolulu",
    )

    /** Weekend by zone for places that don't rest on Sat–Sun. */
    fun weekendFor(zoneId: String): Set<DayOfWeek> = when (zoneId) {
        "Asia/Riyadh", "Asia/Kuwait", "Asia/Qatar", "Asia/Bahrain", "Asia/Jerusalem", "Africa/Cairo" ->
            setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
        "Asia/Tehran" -> setOf(DayOfWeek.FRIDAY)
        else -> setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    }
}
