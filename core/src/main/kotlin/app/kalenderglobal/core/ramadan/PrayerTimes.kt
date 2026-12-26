package app.kalenderglobal.core.ramadan

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a country sets dawn. [fajrAngle] is the sun's depression for Subuh/Fajr,
 * [ihtiyatMinutes] the safety margin added to Subuh and Maghrib, and
 * [imsakBeforeFajr] how long before Subuh imsak (stop eating) falls.
 */
enum class PrayerMethod(
    val fajrAngle: Double,
    val ihtiyatMinutes: Int,
    val imsakBeforeFajr: Int,
    /** Isya by sun depression; null = a fixed time after Maghrib ([ishaAfterMaghrib]). */
    val ishaAngle: Double?,
    val ishaAfterMaghrib: Int = 0,
) {
    /** Kementerian Agama RI. */
    KEMENAG(20.0, 2, 10, 18.0),
    /** JAKIM Malaysia, MUIS Singapore. */
    JAKIM(20.0, 1, 10, 18.0),
    /** Umm al-Qura: Isha 90 minutes after Maghrib (120 in Ramadan). */
    UMM_AL_QURA(18.5, 0, 10, null, 90),
    /** Muslim World League, used where there is no national method. */
    MWL(18.0, 0, 10, 17.0),
}

enum class Prayer { SUBUH, TERBIT, DZUHUR, ASHAR, MAGHRIB, ISYA }

/** The five daily prayers plus sunrise (terbit), which ends the Subuh window. */
data class DailyPrayers(
    val date: LocalDate,
    val imsak: LocalTime,
    val subuh: LocalTime,
    val terbit: LocalTime,
    val dzuhur: LocalTime,
    val ashar: LocalTime,
    val maghrib: LocalTime,
    val isya: LocalTime,
) {
    val times: Map<Prayer, LocalTime>
        get() = mapOf(
            Prayer.SUBUH to subuh, Prayer.TERBIT to terbit, Prayer.DZUHUR to dzuhur,
            Prayer.ASHAR to ashar, Prayer.MAGHRIB to maghrib, Prayer.ISYA to isya,
        )

    /** The next prayer after [now] on this day (sunrise excluded), or null after Isya. */
    fun next(now: LocalTime): Pair<Prayer, LocalTime>? =
        times.entries.filter { it.key != Prayer.TERBIT && it.value.isAfter(now) }.minByOrNull { it.value }?.toPair()
}

data class FastingTimes(val date: LocalDate, val imsak: LocalTime, val subuh: LocalTime, val maghrib: LocalTime)

/**
 * Sun-position prayer times (the standard algorithm used by praytimes.org and
 * most published schedules), accurate to about a minute away from the poles.
 * Only what Ramadan needs: imsak, Subuh/Fajr and Maghrib.
 */
object PrayerTimes {
    private fun rad(d: Double) = d * Math.PI / 180
    private fun deg(r: Double) = r * 180 / Math.PI
    private fun fix(a: Double, b: Double) = (a - b * floor(a / b)).let { if (it < 0) it + b else it }

    private fun julian(date: LocalDate): Double {
        var y = date.year
        var m = date.monthValue
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + date.dayOfMonth + b - 1524.5
    }

    /** Declination (deg) and equation of time (hours). */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = fix(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15, 24.0)
        val decl = deg(asin(sin(rad(e)) * sin(rad(l))))
        val eqt = q / 15 - ra
        return decl to eqt
    }

    /**
     * Hours (local mean solar) when the sun is [angle] degrees below the horizon,
     * before noon if [morning]. Null when it never gets that low (high latitudes).
     */
    private fun angleTime(jd: Double, lat: Double, angle: Double, guessHours: Double, morning: Boolean): Double? {
        var t = guessHours
        repeat(2) {
            val (decl, eqt) = sun(jd + t / 24)
            val noon = fix(12 - eqt, 24.0)
            val cosH = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
            if (cosH < -1 || cosH > 1) return null
            val h = deg(acos(cosH)) / 15
            t = noon + if (morning) -h else h
        }
        return t
    }

    fun forDay(date: LocalDate, lat: Double, lng: Double, zone: ZoneId, method: PrayerMethod, elevationM: Double = 0.0): FastingTimes? {
        val offsetHours = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jd = julian(date) - lng / (15 * 24)
        val fajr = angleTime(jd, lat, method.fajrAngle, 5.0, morning = true) ?: return null
        val sunsetAngle = 0.833 + 0.0347 * sqrt(elevationM.coerceAtLeast(0.0))
        val sunset = angleTime(jd, lat, sunsetAngle, 18.0, morning = false) ?: return null
        fun clock(h: Double, plusMinutes: Int): LocalTime {
            val local = h + offsetHours - lng / 15
            // Published schedules round up so the time is never early.
            val minutes = kotlin.math.ceil(fix(local, 24.0) * 60 - 1e-9).toLong() + plusMinutes
            return LocalTime.MIDNIGHT.plusMinutes(minutes)
        }
        val subuh = clock(fajr, method.ihtiyatMinutes)
        return FastingTimes(
            date = date,
            imsak = subuh.minusMinutes(method.imsakBeforeFajr.toLong()),
            subuh = subuh,
            maghrib = clock(sunset, method.ihtiyatMinutes),
        )
    }

    /**
     * All prayer times for a day. Asr uses the shadow factor 1 (Syafi'i, used in
     * Indonesia, Malaysia and Saudi Arabia). Ihtiyat is added to every prayer and
     * taken off sunrise, as the Kemenag tables do.
     */
    fun dailyFor(date: LocalDate, lat: Double, lng: Double, zone: ZoneId, method: PrayerMethod, ramadan: Boolean = false): DailyPrayers? {
        val offsetHours = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jd = julian(date) - lng / (15 * 24)
        val fajr = angleTime(jd, lat, method.fajrAngle, 5.0, morning = true) ?: return null
        val sunrise = angleTime(jd, lat, 0.833, 6.0, morning = true) ?: return null
        val sunset = angleTime(jd, lat, 0.833, 18.0, morning = false) ?: return null
        val noon = fix(12 - sun(jd + 0.5).second, 24.0)
        val declNoon = sun(jd + noon / 24).first
        // Asr: shadow = object length + noon shadow.
        val asrAlt = deg(kotlin.math.atan(1.0 / (1.0 + kotlin.math.tan(rad(kotlin.math.abs(lat - declNoon))))))
        val asr = angleTime(jd, lat, -asrAlt, 15.0, morning = false) ?: return null
        fun clock(h: Double, plusMinutes: Int): LocalTime {
            val local = h + offsetHours - lng / 15
            val minutes = kotlin.math.ceil(fix(local, 24.0) * 60 - 1e-9).toLong() + plusMinutes
            return LocalTime.MIDNIGHT.plusMinutes(minutes)
        }
        val ih = method.ihtiyatMinutes
        val subuh = clock(fajr, ih)
        val maghrib = clock(sunset, ih)
        val isya = method.ishaAngle?.let { a -> angleTime(jd, lat, a, 19.5, morning = false)?.let { clock(it, ih) } }
            ?: maghrib.plusMinutes((method.ishaAfterMaghrib + if (ramadan && method.ishaAngle == null) 30 else 0).toLong())
        return DailyPrayers(
            date = date,
            imsak = subuh.minusMinutes(method.imsakBeforeFajr.toLong()),
            subuh = subuh,
            terbit = clock(sunrise, -ih),
            // Dzuhur: just after the sun crosses the meridian.
            dzuhur = clock(noon, ih.coerceAtLeast(1)),
            ashar = clock(asr, ih),
            maghrib = maghrib,
            isya = isya,
        )
    }

    fun dailyForCity(date: LocalDate, city: City, ramadan: Boolean = false): DailyPrayers? =
        dailyFor(date, city.lat, city.lng, ZoneId.of(city.zone), city.method, ramadan)

    fun forCity(date: LocalDate, city: City): FastingTimes? =
        forDay(date, city.lat, city.lng, ZoneId.of(city.zone), city.method)
}
