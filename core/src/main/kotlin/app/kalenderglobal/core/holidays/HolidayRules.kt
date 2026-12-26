package app.kalenderglobal.core.holidays

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.floor

/** Holidays that follow fixed rules, so they can be computed for any year. */
interface HolidayRuleSet {
    val id: String
    /** [region] is a pack-defined subdivision code (e.g. German state "BY"); null = national only. */
    fun holidays(year: Int, region: String? = null): List<Holiday>
}

internal fun nthWeekday(year: Int, month: Int, dow: DayOfWeek, n: Int): LocalDate =
    LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(n, dow))

internal fun lastWeekday(year: Int, month: Int, dow: DayOfWeek): LocalDate =
    LocalDate.of(year, month, 1).with(TemporalAdjusters.lastInMonth(dow))

/**
 * Japan national holidays (国民の祝日に関する法律), valid 2022 onward.
 * Includes substitute holidays (振替休日) and citizens' holidays (国民の休日).
 * Equinox days use the National Astronomical Observatory approximation, which
 * holds through 2099; the Cabinet Office confirms them each February.
 */
object JapanHolidayRules : HolidayRuleSet {
    override val id = "jp_national"

    private fun h(d: LocalDate, ja: String, en: String, type: HolidayType = HolidayType.PUBLIC) =
        Holiday(d, mapOf("ja" to ja, "en" to en), type, "JP")

    fun vernalEquinox(year: Int): Int =
        floor(20.8431 + 0.242194 * (year - 1980) - floor((year - 1980) / 4.0)).toInt()

    fun autumnalEquinox(year: Int): Int =
        floor(23.2488 + 0.242194 * (year - 1980) - floor((year - 1980) / 4.0)).toInt()

    override fun holidays(year: Int, region: String?): List<Holiday> {
        val base = listOf(
            h(LocalDate.of(year, 1, 1), "元日", "New Year's Day"),
            h(nthWeekday(year, 1, DayOfWeek.MONDAY, 2), "成人の日", "Coming of Age Day"),
            h(LocalDate.of(year, 2, 11), "建国記念の日", "National Foundation Day"),
            h(LocalDate.of(year, 2, 23), "天皇誕生日", "Emperor's Birthday"),
            h(LocalDate.of(year, 3, vernalEquinox(year)), "春分の日", "Vernal Equinox Day"),
            h(LocalDate.of(year, 4, 29), "昭和の日", "Showa Day"),
            h(LocalDate.of(year, 5, 3), "憲法記念日", "Constitution Memorial Day"),
            h(LocalDate.of(year, 5, 4), "みどりの日", "Greenery Day"),
            h(LocalDate.of(year, 5, 5), "こどもの日", "Children's Day"),
            h(nthWeekday(year, 7, DayOfWeek.MONDAY, 3), "海の日", "Marine Day"),
            h(LocalDate.of(year, 8, 11), "山の日", "Mountain Day"),
            h(nthWeekday(year, 9, DayOfWeek.MONDAY, 3), "敬老の日", "Respect for the Aged Day"),
            h(LocalDate.of(year, 9, autumnalEquinox(year)), "秋分の日", "Autumnal Equinox Day"),
            h(nthWeekday(year, 10, DayOfWeek.MONDAY, 2), "スポーツの日", "Sports Day"),
            h(LocalDate.of(year, 11, 3), "文化の日", "Culture Day"),
            h(LocalDate.of(year, 11, 23), "勤労感謝の日", "Labor Thanksgiving Day"),
        )
        val dates = base.map { it.date }.toMutableSet()
        val extra = mutableListOf<Holiday>()

        // Citizens' holiday: a weekday sandwiched between two national holidays.
        for (d in base.map { it.date }) {
            val mid = d.plusDays(1)
            if (mid !in dates && d.plusDays(2) in dates && mid.dayOfWeek != DayOfWeek.SUNDAY) {
                extra += h(mid, "国民の休日", "Citizens' Holiday", HolidayType.SUBSTITUTE)
            }
        }
        dates += extra.map { it.date }

        // Substitute holiday: a holiday on Sunday moves to the next day that is not a holiday.
        for (hol in base) {
            if (hol.date.dayOfWeek == DayOfWeek.SUNDAY) {
                var d = hol.date.plusDays(1)
                while (d in dates) d = d.plusDays(1)
                extra += h(d, "振替休日", "Substitute Holiday", HolidayType.SUBSTITUTE)
                dates += d
            }
        }
        return (base + extra).sortedBy { it.date }
    }
}

/** United States federal holidays (5 U.S.C. 6103) with observed dates, plus a few observances. */
object UsHolidayRules : HolidayRuleSet {
    override val id = "us_federal"

    private fun h(d: LocalDate, en: String, type: HolidayType = HolidayType.PUBLIC) =
        Holiday(d, mapOf("en" to en), type, "US")

    private fun observed(d: LocalDate): LocalDate = when (d.dayOfWeek) {
        DayOfWeek.SATURDAY -> d.minusDays(1)
        DayOfWeek.SUNDAY -> d.plusDays(1)
        else -> d
    }

    private fun fixed(year: Int, month: Int, day: Int, en: String): List<Holiday> {
        val actual = LocalDate.of(year, month, day)
        val obs = observed(actual)
        return if (obs == actual) listOf(h(actual, en))
        else listOf(h(actual, en), h(obs, "$en (observed)", HolidayType.SUBSTITUTE))
    }

    override fun holidays(year: Int, region: String?): List<Holiday> {
        val list = mutableListOf<Holiday>()
        list += fixed(year, 1, 1, "New Year's Day")
        list += h(nthWeekday(year, 1, DayOfWeek.MONDAY, 3), "Martin Luther King Jr. Day")
        list += h(nthWeekday(year, 2, DayOfWeek.MONDAY, 3), "Washington's Birthday (Presidents' Day)")
        list += h(lastWeekday(year, 5, DayOfWeek.MONDAY), "Memorial Day")
        list += fixed(year, 6, 19, "Juneteenth")
        list += fixed(year, 7, 4, "Independence Day")
        list += h(nthWeekday(year, 9, DayOfWeek.MONDAY, 1), "Labor Day")
        list += h(nthWeekday(year, 10, DayOfWeek.MONDAY, 2), "Columbus Day")
        list += fixed(year, 11, 11, "Veterans Day")
        list += h(nthWeekday(year, 11, DayOfWeek.THURSDAY, 4), "Thanksgiving Day")
        list += fixed(year, 12, 25, "Christmas Day")
        // Observances: not days off, but what US users expect to see.
        var tax = LocalDate.of(year, 4, 15)
        while (tax.dayOfWeek == DayOfWeek.SATURDAY || tax.dayOfWeek == DayOfWeek.SUNDAY) tax = tax.plusDays(1)
        list += h(tax, "Tax Day", HolidayType.OBSERVANCE)
        list += h(LocalDate.of(year, 2, 14), "Valentine's Day", HolidayType.OBSERVANCE)
        list += h(nthWeekday(year, 5, DayOfWeek.SUNDAY, 2), "Mother's Day", HolidayType.OBSERVANCE)
        list += h(nthWeekday(year, 6, DayOfWeek.SUNDAY, 3), "Father's Day", HolidayType.OBSERVANCE)
        list += h(LocalDate.of(year, 10, 31), "Halloween", HolidayType.OBSERVANCE)
        // When 1 January falls on a Saturday it is observed on 31 December of the year before
        // (e.g. 31 Dec 2027 for 2028). Keep every entry in the year it actually falls in.
        list += fixed(year + 1, 1, 1, "New Year's Day").filter { it.date.year == year }
        return list.filter { it.date.year == year }.sortedBy { it.date }
    }
}

object HolidayRuleSets {
    val all: Map<String, HolidayRuleSet> =
        listOf(JapanHolidayRules, UsHolidayRules, GermanyHolidayRules, SaudiHolidayRules).associateBy { it.id }
}
