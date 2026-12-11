package app.kalenderglobal.core.holidays

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.TemporalAdjusters

/** Western (Gregorian) Easter Sunday, anonymous Gregorian algorithm (Meeus/Jones/Butcher). */
fun easterSunday(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val d = b / 4
    val e = b % 4
    val f = (b + 8) / 25
    val g = (b - f + 1) / 3
    val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4
    val k = c % 4
    val l = (32 + 2 * e + 2 * i - h - k) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val month = (h + l - 7 * m + 114) / 31
    val day = ((h + l - 7 * m + 114) % 31) + 1
    return LocalDate.of(year, month, day)
}

/**
 * Germany: nationwide holidays plus those of each Bundesland. States where a
 * holiday applies only in some municipalities (Corpus Christi in parts of
 * Saxony/Thuringia, Assumption in Catholic parts of Bavaria) are left out or
 * marked as partial in the name.
 */
object GermanyHolidayRules : HolidayRuleSet {
    override val id = "de_national"

    val STATES = listOf("BW", "BY", "BE", "BB", "HB", "HH", "HE", "MV", "NI", "NW", "RP", "SL", "SN", "ST", "SH", "TH")

    private fun h(d: LocalDate, de: String, en: String) = Holiday(d, mapOf("de" to de, "en" to en), HolidayType.PUBLIC, "DE")

    override fun holidays(year: Int, region: String?): List<Holiday> {
        val easter = easterSunday(year)
        val r = region?.uppercase()
        val list = mutableListOf(
            h(LocalDate.of(year, 1, 1), "Neujahr", "New Year's Day"),
            h(easter.minusDays(2), "Karfreitag", "Good Friday"),
            h(easter.plusDays(1), "Ostermontag", "Easter Monday"),
            h(LocalDate.of(year, 5, 1), "Tag der Arbeit", "Labour Day"),
            h(easter.plusDays(39), "Christi Himmelfahrt", "Ascension Day"),
            h(easter.plusDays(50), "Pfingstmontag", "Whit Monday"),
            h(LocalDate.of(year, 10, 3), "Tag der Deutschen Einheit", "German Unity Day"),
            h(LocalDate.of(year, 12, 25), "1. Weihnachtstag", "Christmas Day"),
            h(LocalDate.of(year, 12, 26), "2. Weihnachtstag", "St. Stephen's Day"),
        )
        if (r != null) {
            if (r in setOf("BW", "BY", "ST")) list += h(LocalDate.of(year, 1, 6), "Heilige Drei Könige", "Epiphany")
            if (r == "BE" && year >= 2019 || r == "MV" && year >= 2023) list += h(LocalDate.of(year, 3, 8), "Internationaler Frauentag", "International Women's Day")
            if (r == "BB") {
                list += h(easter, "Ostersonntag", "Easter Sunday")
                list += h(easter.plusDays(49), "Pfingstsonntag", "Whit Sunday")
            }
            if (r in setOf("BW", "BY", "HE", "NW", "RP", "SL")) list += h(easter.plusDays(60), "Fronleichnam", "Corpus Christi")
            if (r == "SL") list += h(LocalDate.of(year, 8, 15), "Mariä Himmelfahrt", "Assumption Day")
            if (r == "BY") list += h(LocalDate.of(year, 8, 15), "Mariä Himmelfahrt (kath. Gemeinden)", "Assumption Day (Catholic municipalities)")
            if (r == "TH" && year >= 2019) list += h(LocalDate.of(year, 9, 20), "Weltkindertag", "World Children's Day")
            if (r in setOf("BB", "HB", "HH", "MV", "NI", "SN", "ST", "SH", "TH")) list += h(LocalDate.of(year, 10, 31), "Reformationstag", "Reformation Day")
            if (r in setOf("BW", "BY", "NW", "RP", "SL")) list += h(LocalDate.of(year, 11, 1), "Allerheiligen", "All Saints' Day")
            if (r == "SN") {
                // Wednesday before 23 November.
                val d = LocalDate.of(year, 11, 22).with(TemporalAdjusters.previousOrSame(DayOfWeek.WEDNESDAY))
                list += h(d, "Buß- und Bettag", "Day of Repentance and Prayer")
            }
        }
        return list.sortedBy { it.date }
    }
}

/**
 * Saudi Arabia (labour law, private sector): Eid al-Fitr 4 days from the day
 * after 29 Ramadan, Eid al-Adha 4 days from the Day of Arafah, Founding Day
 * (22 Feb) and National Day (23 Sep), using Umm al-Qura. Eid dates follow the
 * official moon sighting, so these are estimates until announced.
 */
object SaudiHolidayRules : HolidayRuleSet {
    override val id = "sa_official"

    private fun h(d: LocalDate, ar: String, en: String) = Holiday(d, mapOf("ar" to ar, "en" to en), HolidayType.PUBLIC, "SA")

    private fun hijri(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.from(HijrahDate.of(y, m, d)) }.getOrNull()

    override fun holidays(year: Int, region: String?): List<Holiday> {
        val out = mutableListOf<Holiday>()
        if (year >= 2022) out += h(LocalDate.of(year, 2, 22), "يوم التأسيس", "Founding Day")
        out += h(LocalDate.of(year, 9, 23), "اليوم الوطني", "National Day")
        // A Gregorian year overlaps two Hijri years.
        val firstHijri = HijrahDate.from(LocalDate.of(year, 1, 1)).get(java.time.temporal.ChronoField.YEAR)
        for (hy in firstHijri..firstHijri + 1) {
            hijri(hy, 9, 29)?.let { r29 ->
                (1L..4L).forEach { i -> out += h(r29.plusDays(i), "عيد الفطر", "Eid al-Fitr (estimated)") }
            }
            hijri(hy, 12, 9)?.let { arafah ->
                out += h(arafah, "يوم عرفة", "Day of Arafah (estimated)")
                (1L..3L).forEach { i -> out += h(arafah.plusDays(i), "عيد الأضحى", "Eid al-Adha (estimated)") }
            }
        }
        return out.filter { it.date.year == year }.distinctBy { it.date }.sortedBy { it.date }
    }
}
