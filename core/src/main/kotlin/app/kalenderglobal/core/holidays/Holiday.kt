package app.kalenderglobal.core.holidays

import java.time.LocalDate

enum class HolidayType { PUBLIC, COLLECTIVE_LEAVE, SUBSTITUTE, OBSERVANCE }

data class Holiday(
    val date: LocalDate,
    val names: Map<String, String>,
    val type: HolidayType,
    val country: String,
) {
    fun name(lang: String): String = names[lang] ?: names["en"] ?: names.values.first()

    /** Shown in red / counts as a day off. Observances (e.g. US Tax Day) do not. */
    val isDayOff: Boolean get() = type != HolidayType.OBSERVANCE
}
