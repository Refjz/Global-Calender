package app.kalenderglobal.core.ramadan

import java.time.ZoneId
import java.time.ZonedDateTime

enum class FastingAlarm {
    /** Some minutes before imsak: time to get up and eat. */
    SAHUR,
    /** Maghrib: the fast ends. */
    BUKA,
}

/** When the next sahur or buka notification rings, for the days of Ramadan only. */
object FastingAlarms {
    data class Next(val kind: FastingAlarm, val at: ZonedDateTime, val times: FastingTimes)

    /** The first alarm strictly after [now], in the city's own time zone; null when nothing is switched on. */
    fun next(now: ZonedDateTime, city: City, kinds: Set<FastingAlarm>, sahurMinutes: Int, hijriOffset: Int = 0): Next? {
        if (kinds.isEmpty()) return null
        val zone = ZoneId.of(city.zone)
        val today = now.withZoneSameInstant(zone).toLocalDate()
        val period = Ramadan.currentOrNext(today, hijriOffset) ?: return null
        return inPeriod(period, now, zone, city, kinds, sahurMinutes)
            // The last buka has passed: on to next year.
            ?: Ramadan.currentOrNext(period.last.plusDays(1), hijriOffset)?.let { inPeriod(it, now, zone, city, kinds, sahurMinutes) }
    }

    private fun inPeriod(p: RamadanPeriod, now: ZonedDateTime, zone: ZoneId, city: City, kinds: Set<FastingAlarm>, sahurMinutes: Int): Next? =
        p.days.asSequence()
            .filter { !it.isBefore(now.withZoneSameInstant(zone).toLocalDate()) }
            .mapNotNull { PrayerTimes.forCity(it, city) }
            .flatMap { t ->
                sequenceOf(
                    Next(FastingAlarm.SAHUR, t.date.atTime(t.imsak).atZone(zone).minusMinutes(sahurMinutes.toLong()), t),
                    Next(FastingAlarm.BUKA, t.date.atTime(t.maghrib).atZone(zone), t),
                )
            }
            .firstOrNull { it.kind in kinds && it.at.isAfter(now) }
}
