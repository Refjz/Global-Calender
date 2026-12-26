package app.kalenderglobal.data

import android.content.Context
import app.kalenderglobal.core.shift.ShiftRotation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val onboarded: Boolean = false,
    val primaryCountry: String = "XX",
    val extraCountries: List<String> = emptyList(),
    /** Enabled modules as "COUNTRY:module", e.g. "ID:weton". */
    val modules: Set<String> = emptySet(),
    val hijriOffset: Int = 0,
    val paydayDay: Int = 25,
    /** null = follow the primary Culture Pack. */
    val weekStart: String? = null,
    val deviceSync: Boolean = false,
    /** Device calendar new events go to; null = keep them on this phone only. */
    val targetCalendarId: Long? = null,
    /** The user's shift pattern, or null when they don't work shifts. */
    val shift: ShiftRotation? = null,
    /** Show the shift code in calendar cells. */
    val showShiftInCalendar: Boolean = true,
    /** Time zones saved in the meeting planner. */
    val meetingZones: List<String> = emptyList(),
    /** Show birthdays from the phone's contacts. */
    val birthdays: Boolean = false,
    /** Notify the day before a contact's birthday. */
    val birthdayReminder: Boolean = true,
    /** City for Ramadan imsak/iftar times (see core Cities); null = default for the main country. */
    val ramadanCity: String? = null,
    /** Notify at each prayer time (only when the prayer_times module is on). */
    val prayerNotify: Boolean = true,
    /** Ramadan: wake up [sahurMinutes] before imsak, and notify at buka (Maghrib). Off until switched on. */
    val sahurNotify: Boolean = false,
    val sahurMinutes: Int = 45,
    val bukaNotify: Boolean = false,
    /** Leave days left, for the leave planner. */
    val leaveLeft: Int = 12,
    /** Premium theme: accent colour id (see ui.theme.Accents), null = Material You / default. */
    val themeAccent: String? = null,
    /** "system", "light", "dark" or "black" (AMOLED, premium). */
    val themeMode: String = "system",
) {
    val countries: List<String> get() = (listOf(primaryCountry) + extraCountries).distinct()

    fun modulesFor(country: String): Set<String> =
        modules.filter { it.startsWith("$country:") }.map { it.substringAfter(':') }.filterNot { it.startsWith("@") }.toSet()

    /** Region (e.g. German state) chosen for a country, stored as "DE:@BY". */
    fun regionFor(country: String): String? =
        modules.firstOrNull { it.startsWith("$country:@") }?.substringAfter('@')

    fun isOn(country: String, module: String) = "$country:$module" in modules

    fun toggle(country: String, module: String, on: Boolean) =
        copy(modules = if (on) modules + "$country:$module" else modules - "$country:$module")
}

/** Small settings store on SharedPreferences; everything stays on the device. */
class SettingsStore(context: Context) {
    internal val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private fun read() = AppSettings(
        onboarded = prefs.getBoolean("onboarded", false),
        primaryCountry = prefs.getString("primary", "XX") ?: "XX",
        extraCountries = prefs.getString("extras", "").orEmpty().split(',').filter { it.isNotBlank() },
        modules = prefs.getStringSet("modules", emptySet()).orEmpty().toSet(),
        hijriOffset = prefs.getInt("hijriOffset", 0),
        paydayDay = prefs.getInt("paydayDay", 25),
        weekStart = prefs.getString("weekStart", null),
        deviceSync = prefs.getBoolean("deviceSync", false),
        targetCalendarId = prefs.getLong("targetCalendar", -1L).takeIf { it >= 0 },
        shift = prefs.getString("shift", null)?.let { runCatching { ShiftRotation.fromJson(it) }.getOrNull() },
        showShiftInCalendar = prefs.getBoolean("showShift", true),
        meetingZones = prefs.getString("meetingZones", "").orEmpty().split(',').filter { it.isNotBlank() },
        birthdays = prefs.getBoolean("birthdays", false),
        birthdayReminder = prefs.getBoolean("birthdayReminder", true),
        ramadanCity = prefs.getString("ramadanCity", null),
        prayerNotify = prefs.getBoolean("prayerNotify", true),
        sahurNotify = prefs.getBoolean("sahurNotify", false),
        sahurMinutes = prefs.getInt("sahurMinutes", 45),
        bukaNotify = prefs.getBoolean("bukaNotify", false),
        leaveLeft = prefs.getInt("leaveLeft", 12),
        themeAccent = prefs.getString("themeAccent", null),
        themeMode = prefs.getString("themeMode", "system") ?: "system",
    )

    /** Re-reads everything after a backup was restored into the preferences. */
    fun reload() {
        _state.value = read()
    }

    fun update(block: (AppSettings) -> AppSettings) {
        val s = block(_state.value)
        prefs.edit()
            .putBoolean("onboarded", s.onboarded)
            .putString("primary", s.primaryCountry)
            .putString("extras", s.extraCountries.joinToString(","))
            .putStringSet("modules", s.modules)
            .putInt("hijriOffset", s.hijriOffset)
            .putInt("paydayDay", s.paydayDay)
            .putString("weekStart", s.weekStart)
            .putBoolean("deviceSync", s.deviceSync)
            .putLong("targetCalendar", s.targetCalendarId ?: -1L)
            .putString("shift", s.shift?.toJson())
            .putBoolean("showShift", s.showShiftInCalendar)
            .putString("meetingZones", s.meetingZones.joinToString(","))
            .putBoolean("birthdays", s.birthdays)
            .putBoolean("birthdayReminder", s.birthdayReminder)
            .putString("ramadanCity", s.ramadanCity)
            .putBoolean("prayerNotify", s.prayerNotify)
            .putBoolean("sahurNotify", s.sahurNotify)
            .putInt("sahurMinutes", s.sahurMinutes)
            .putBoolean("bukaNotify", s.bukaNotify)
            .putInt("leaveLeft", s.leaveLeft)
            .putString("themeAccent", s.themeAccent)
            .putString("themeMode", s.themeMode)
            .apply()
        _state.value = s
    }
}
