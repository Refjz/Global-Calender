package app.kalenderglobal.core.pack

import app.kalenderglobal.core.holidays.Holiday
import app.kalenderglobal.core.holidays.HolidayRuleSets
import app.kalenderglobal.core.holidays.HolidayType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * A Culture Pack: per-country defaults, optional cultural modules and holiday
 * data. Packs are plain JSON so new countries or corrected holidays can ship
 * from a server without an app update.
 */
@Serializable
data class CulturePack(
    val country: String,
    val version: String,
    val name: Map<String, String>,
    val defaults: Defaults,
    val modules: List<Module>,
    /** Built-in rule set that computes holidays for any year (e.g. "jp_national"). */
    val holidayRules: String? = null,
    /** Holidays that can't be computed (lunar/Islamic dates, government decisions). */
    val holidays: List<HolidayEntry> = emptyList(),
    /** Years for which [holidays] is complete and checked against an official source. */
    val verifiedYears: List<Int> = emptyList(),
    val sources: List<String> = emptyList(),
    /** Subdivisions with their own holidays (German states, US states later). */
    val regions: List<Region> = emptyList(),
    /** Shown when holiday data is computed/estimated rather than officially confirmed. */
    val note: Map<String, String> = emptyMap(),
    /** Oldest app versionCode that understands this pack; older apps ignore a downloaded copy. */
    val minAppVersion: Int = 0,
) {
    fun displayName(lang: String) = name[lang] ?: name["en"] ?: country

    fun module(id: String) = modules.firstOrNull { it.id == id }

    /** Holidays for [year], filtered by which modules the user enabled. */
    fun holidaysFor(year: Int, enabledModules: Set<String>, region: String? = null): List<Holiday> {
        val computed = holidayRules?.let { HolidayRuleSets.all[it]?.holidays(year, region) }.orEmpty()
        val listed = holidays.filter { it.date.startsWith("$year-") }.map { it.toHoliday(country) }
        return (computed + listed)
            .filter { h ->
                when (h.type) {
                    HolidayType.PUBLIC, HolidayType.SUBSTITUTE -> "public_holidays" in enabledModules
                    HolidayType.COLLECTIVE_LEAVE -> "collective_leave" in enabledModules
                    HolidayType.OBSERVANCE -> "observances" in enabledModules
                }
            }
            .sortedBy { it.date }
    }

    fun defaultModules(): Set<String> = modules.filter { it.default && !it.religious }.map { it.id }.toSet()

    companion object {
        val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): CulturePack = json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class Region(val code: String, val name: Map<String, String>) {
    fun displayName(lang: String) = name[lang] ?: name["en"] ?: code
}

@Serializable
data class Defaults(
    val weekStart: String = "monday",
    val clock: String = "24h",
    val weekend: List<String> = listOf("sat", "sun"),
    /** Numeric date order for quick-add parsing, "dmy" or "mdy". */
    val dateOrder: String = "dmy",
) {
    val weekStartDay: DayOfWeek get() = dayOf(weekStart)
    val weekendDays: Set<DayOfWeek> get() = weekend.map(::dayOf).toSet()

    private fun dayOf(s: String): DayOfWeek = when (s.lowercase().take(3)) {
        "mon" -> DayOfWeek.MONDAY; "tue" -> DayOfWeek.TUESDAY; "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY; "fri" -> DayOfWeek.FRIDAY; "sat" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }
}

@Serializable
data class Module(
    val id: String,
    val default: Boolean = false,
    /** Religious modules are never switched on automatically. */
    val religious: Boolean = false,
    /** Alternate calendar this module shows, if any (see AltCalendars). */
    val calendar: String? = null,
    val name: Map<String, String> = emptyMap(),
    val description: Map<String, String> = emptyMap(),
) {
    fun displayName(lang: String) = name[lang] ?: name["en"] ?: id
    fun displayDescription(lang: String) = description[lang] ?: description["en"]
}

@Serializable
data class HolidayEntry(
    val date: String,
    val name: Map<String, String>,
    val type: String = "public",
) {
    fun toHoliday(country: String) = Holiday(
        date = LocalDate.parse(date),
        names = name,
        type = when (type) {
            "collective_leave" -> HolidayType.COLLECTIVE_LEAVE
            "observance" -> HolidayType.OBSERVANCE
            "substitute" -> HolidayType.SUBSTITUTE
            else -> HolidayType.PUBLIC
        },
        country = country,
    )
}

/** Packs bundled with the app (also used offline until a newer one is downloaded). */
object BundledPacks {
    val countries = listOf("ID", "JP", "US", "DE", "SA", "MY", "PH", "IN", "SG", "VN", "TH")
    const val GENERIC = "XX"

    fun load(country: String): CulturePack? {
        val stream = BundledPacks::class.java.getResourceAsStream("/packs/${country.lowercase()}.json") ?: return null
        return stream.bufferedReader().use { CulturePack.parse(it.readText()) }
    }

    fun loadAll(): List<CulturePack> = countries.mapNotNull(::load)
}
