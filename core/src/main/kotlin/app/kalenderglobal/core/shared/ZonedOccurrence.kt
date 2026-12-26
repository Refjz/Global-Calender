package app.kalenderglobal.core.shared

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Shared events keep the time zone they were made in, so "15:00 in Jakarta" shows as 17:00 in Tokyo. */
object ZonedOccurrence {
    /** The given wall-clock time in [from], as wall-clock time in [to]. */
    fun convert(date: LocalDate, time: LocalTime, from: ZoneId, to: ZoneId): LocalDateTime =
        date.atTime(time).atZone(from).withZoneSameInstant(to).toLocalDateTime()

    /** The zone named [id], or the phone's own when it is missing or unknown here. */
    fun zoneOrDefault(id: String?): ZoneId =
        id?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
}
