package app.kalenderglobal.data

import app.kalenderglobal.core.calendars.AltCalendar
import app.kalenderglobal.core.calendars.AltCalendars
import app.kalenderglobal.core.calendars.AltDateLabel
import app.kalenderglobal.core.holidays.Holiday
import app.kalenderglobal.core.holidays.LeavePlanner
import app.kalenderglobal.core.holidays.LongWeekend
import app.kalenderglobal.core.holidays.LongWeekendFinder
import app.kalenderglobal.core.pack.CulturePack
import app.kalenderglobal.core.payday.Payday
import app.kalenderglobal.core.ramadan.Cities
import app.kalenderglobal.core.ramadan.City
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Everything date-related the UI needs, for the user's current settings. */
class CalendarEngine(
    private val packs: Map<String, CulturePack>,
    val settings: AppSettings,
    private val fallback: CulturePack,
) {
    private fun pack(c: String) = packs[c] ?: fallback
    val primary: CulturePack get() = pack(settings.primaryCountry)

    val weekStart: DayOfWeek = when (settings.weekStart) {
        "monday" -> DayOfWeek.MONDAY
        "sunday" -> DayOfWeek.SUNDAY
        "saturday" -> DayOfWeek.SATURDAY
        else -> primary.defaults.weekStartDay
    }
    val weekend: Set<DayOfWeek> = primary.defaults.weekendDays
    /** The weekly day printed in red: Sunday, or Friday where the weekend is Friday and Saturday. */
    val redWeekday: DayOfWeek? = listOf(DayOfWeek.SUNDAY, DayOfWeek.FRIDAY).firstOrNull { it in weekend }
    val use24h: Boolean = primary.defaults.clock != "12h"
    val dayFirst: Boolean = primary.defaults.dateOrder != "mdy"

    private val yearCache = HashMap<Int, Map<LocalDate, List<Holiday>>>()

    fun holidaysOfYear(year: Int): Map<LocalDate, List<Holiday>> = yearCache.getOrPut(year) {
        settings.countries.flatMap { c -> pack(c).holidaysFor(year, settings.modulesFor(c), settings.regionFor(c)) }.groupBy { it.date }
    }

    fun holidaysOn(date: LocalDate): List<Holiday> = holidaysOfYear(date.year)[date].orEmpty()

    fun isRedDay(date: LocalDate): Boolean =
        holidaysOn(date).any { it.isDayOff && it.country == settings.primaryCountry } ||
            date.dayOfWeek == redWeekday

    /** Alternate calendars switched on through modules, across all countries, without duplicates. */
    val altCalendars: List<AltCalendar> = settings.countries.flatMap { c ->
        pack(c).modules.filter { settings.isOn(c, it.id) && it.calendar != null }.mapNotNull { it.calendar }
    }.distinct().mapNotNull { AltCalendars.byId(it, settings.hijriOffset) }

    fun altLabels(date: LocalDate, lang: String): List<AltDateLabel> = altCalendars.mapNotNull { it.label(date, lang) }

    val longWeekendsOn: Boolean = settings.isOn(settings.primaryCountry, "long_weekend_finder")
    val showWeekNumbers: Boolean = settings.countries.any { settings.isOn(it, "week_numbers") }
    val paydayOn: Boolean = settings.isOn(settings.primaryCountry, "payday_countdown")
    val ramadanOn: Boolean = settings.countries.any { settings.isOn(it, "ramadan") }
    val prayerOn: Boolean = settings.countries.any { settings.isOn(it, "prayer_times") }

    /** City for imsak/iftar times: the user's pick, else the main country's capital, else Jakarta. */
    val ramadanCity: City
        get() = Cities.byId(settings.ramadanCity)
            ?: Cities.defaultFor(settings.primaryCountry)
            ?: settings.countries.firstNotNullOfOrNull { Cities.defaultFor(it) }
            ?: Cities.byId("id-jakarta")!!

    fun longWeekends(year: Int): List<LongWeekend> {
        val hs = (holidaysOfYear(year).values.flatten() + holidaysOfYear(year + 1).values.flatten())
            .filter { it.country == settings.primaryCountry }
        return LongWeekendFinder(weekend).find(hs, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
    }

    /** Leave planner for [year], for the main country. */
    fun leavePlanner(year: Int): LeavePlanner =
        LeavePlanner(weekend, (year..year + 1).flatMap { holidaysOfYear(it).values.flatten() }.filter { it.country == settings.primaryCountry })

    fun hasHolidayData(year: Int): Boolean =
        holidaysOfYear(year).values.flatten().any { it.isDayOff && it.country == settings.primaryCountry }

    /** Public holidays (days off) of a country, for the meeting planner. */
    fun dayOffHolidays(country: String, from: LocalDate, to: LocalDate): Set<LocalDate> =
        (from.year..to.year).flatMap { y -> pack(country).holidaysFor(y, setOf("public_holidays", "collective_leave"), settings.regionFor(country)) }
            .filter { it.isDayOff && !it.date.isBefore(from) && !it.date.isAfter(to) }.map { it.date }.toSet()

    /** Days until the next payday; paydays on a weekend or holiday move to the workday before. */
    fun daysUntilPayday(today: LocalDate): Int = ChronoUnit.DAYS.between(
        today,
        Payday.next(today, settings.paydayDay) { d -> d.dayOfWeek in weekend || holidaysOn(d).any { it.isDayOff && it.country == settings.primaryCountry } },
    ).toInt()
}
