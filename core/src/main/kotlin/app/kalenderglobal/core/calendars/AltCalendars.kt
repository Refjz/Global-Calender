package app.kalenderglobal.core.calendars

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

/** A date shown next to the Gregorian one, e.g. "12 Rajab 1448" or "Jumat Legi". */
data class AltDateLabel(val calendarId: String, val short: String, val long: String)

interface AltCalendar {
    val id: String
    fun label(date: LocalDate, lang: String): AltDateLabel?
}

/**
 * Hijri calendar based on Umm al-Qura (java.time.chrono.HijrahDate).
 * Indonesia, Malaysia and others set dates by local sighting (rukyat), so the
 * user can shift the result by [offsetDays] (-2..+2).
 */
class HijriCalendar(private val offsetDays: Int = 0) : AltCalendar {
    override val id = "hijri"

    data class HijriDate(val year: Int, val month: Int, val day: Int)

    fun convert(date: LocalDate): HijriDate? = try {
        val h = HijrahDate.from(date.plusDays(offsetDays.toLong()))
        HijriDate(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH))
    } catch (e: Exception) {
        null // outside the Umm al-Qura table range
    }

    override fun label(date: LocalDate, lang: String): AltDateLabel? {
        val h = convert(date) ?: return null
        val names = if (lang == "id") MONTHS_ID else MONTHS_EN
        val name = names[h.month - 1]
        val suffix = if (lang == "id") "H" else "AH"
        return AltDateLabel(id, "${h.day}", "${h.day} $name ${h.year} $suffix")
    }

    companion object {
        val MONTHS_ID = listOf(
            "Muharram", "Safar", "Rabiulawal", "Rabiulakhir", "Jumadilawal", "Jumadilakhir",
            "Rajab", "Syakban", "Ramadan", "Syawal", "Zulkaidah", "Zulhijah",
        )
        val MONTHS_EN = listOf(
            "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
            "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah",
        )
    }
}

/** Javanese five-day market week (pasaran) combined with the seven-day week = weton. */
object JavaneseCalendar : AltCalendar {
    override val id = "javanese"

    val PASARAN = listOf("Legi", "Pahing", "Pon", "Wage", "Kliwon")
    private val PASARAN_NEPTU = mapOf("Legi" to 5, "Pahing" to 9, "Pon" to 7, "Wage" to 4, "Kliwon" to 8)
    private val DAY_NAMES = mapOf(
        DayOfWeek.MONDAY to "Senin", DayOfWeek.TUESDAY to "Selasa", DayOfWeek.WEDNESDAY to "Rabu",
        DayOfWeek.THURSDAY to "Kamis", DayOfWeek.FRIDAY to "Jumat", DayOfWeek.SATURDAY to "Sabtu",
        DayOfWeek.SUNDAY to "Minggu",
    )
    private val DAY_NEPTU = mapOf(
        DayOfWeek.SUNDAY to 5, DayOfWeek.MONDAY to 4, DayOfWeek.TUESDAY to 3, DayOfWeek.WEDNESDAY to 7,
        DayOfWeek.THURSDAY to 8, DayOfWeek.FRIDAY to 6, DayOfWeek.SATURDAY to 9,
    )

    /** 17 August 1945 (Proclamation of Independence) fell on Jumat Legi. */
    private val ANCHOR: LocalDate = LocalDate.of(1945, 8, 17)

    fun pasaran(date: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(ANCHOR, date)
        return PASARAN[Math.floorMod(diff, 5L).toInt()]
    }

    data class Weton(val day: String, val pasaran: String, val neptu: Int) {
        override fun toString() = "$day $pasaran"
    }

    fun weton(date: LocalDate): Weton {
        val p = pasaran(date)
        return Weton(DAY_NAMES.getValue(date.dayOfWeek), p, DAY_NEPTU.getValue(date.dayOfWeek) + PASARAN_NEPTU.getValue(p))
    }

    override fun label(date: LocalDate, lang: String): AltDateLabel {
        val w = weton(date)
        return AltDateLabel(id, w.pasaran, "${w.day} ${w.pasaran} (neptu ${w.neptu})")
    }
}

/** Japanese era year (gengō), e.g. 令和9年 for 2027. */
object JapaneseEraCalendar : AltCalendar {
    override val id = "japanese_era"

    private data class Era(val start: LocalDate, val ja: String, val en: String)

    private val ERAS = listOf(
        Era(LocalDate.of(2019, 5, 1), "令和", "Reiwa"),
        Era(LocalDate.of(1989, 1, 8), "平成", "Heisei"),
        Era(LocalDate.of(1926, 12, 25), "昭和", "Showa"),
    )

    fun eraYear(date: LocalDate): Pair<String, Int>? {
        val era = ERAS.firstOrNull { !date.isBefore(it.start) } ?: return null
        return era.ja to (date.year - era.start.year + 1)
    }

    override fun label(date: LocalDate, lang: String): AltDateLabel? {
        val era = ERAS.firstOrNull { !date.isBefore(it.start) } ?: return null
        val y = date.year - era.start.year + 1
        val yText = if (y == 1) "元" else y.toString()
        val long = if (lang == "ja") "${era.ja}${yText}年" else "${era.en} $y (${era.ja}${yText}年)"
        return AltDateLabel(id, "${era.ja}${yText}", long)
    }
}

/** Thai solar calendar year = Gregorian + 543. */
object BuddhistEraCalendar : AltCalendar {
    override val id = "buddhist"
    override fun label(date: LocalDate, lang: String) =
        AltDateLabel(id, "${date.year + 543}", "BE ${date.year + 543}")
}

object AltCalendars {
    fun byId(id: String, hijriOffset: Int = 0): AltCalendar? = when (id) {
        "hijri" -> HijriCalendar(hijriOffset)
        "javanese" -> JavaneseCalendar
        "japanese_era" -> JapaneseEraCalendar
        "buddhist" -> BuddhistEraCalendar
        "chinese_lunar" -> ChineseLunarCalendar
        "vietnamese_lunar" -> VietnameseLunarCalendar
        "rokuyo" -> RokuyoCalendar
        else -> null
    }
}
