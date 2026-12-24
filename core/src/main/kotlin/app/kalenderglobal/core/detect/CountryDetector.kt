package app.kalenderglobal.core.detect

/** Signals read from the device. No GPS: these are enough and raise no privacy flags. */
data class DeviceSignals(
    val simCountry: String? = null,
    val networkCountry: String? = null,
    val localeCountry: String? = null,
    val timeZoneId: String? = null,
)

enum class SignalSource { SIM, NETWORK, LOCALE, TIME_ZONE, NONE }

data class CountryGuess(
    /** Best supported country, or null when nothing matched a supported pack. */
    val country: String?,
    val source: SignalSource,
    /** Every distinct country seen in the signals, strongest first (may include unsupported ones). */
    val seen: List<String>,
)

object CountryDetector {

    private val TIME_ZONES = mapOf(
        "Asia/Jakarta" to "ID", "Asia/Pontianak" to "ID", "Asia/Makassar" to "ID", "Asia/Jayapura" to "ID",
        "Asia/Tokyo" to "JP",
        "Asia/Kuala_Lumpur" to "MY", "Asia/Kuching" to "MY", "Asia/Manila" to "PH", "Asia/Calcutta" to "IN",
        "Asia/Seoul" to "KR", "Asia/Shanghai" to "CN", "Asia/Kolkata" to "IN", "Asia/Riyadh" to "SA",
        "Asia/Jerusalem" to "IL", "Asia/Tehran" to "IR", "Asia/Bangkok" to "TH", "Africa/Addis_Ababa" to "ET",
        "Asia/Singapore" to "SG", "Asia/Ho_Chi_Minh" to "VN", "Asia/Saigon" to "VN",
        "Europe/Berlin" to "DE", "Europe/Busingen" to "DE",
    )

    fun countryForTimeZone(tz: String): String? = TIME_ZONES[tz] ?: when {
        tz.startsWith("America/") && tz.substringAfter("/") in US_ZONES -> "US"
        tz.startsWith("US/") -> "US"
        tz == "Pacific/Honolulu" -> "US"
        else -> null
    }

    private val US_ZONES = setOf(
        "New_York", "Chicago", "Denver", "Los_Angeles", "Phoenix", "Anchorage", "Detroit", "Boise", "Juneau",
        "Adak", "Nome", "Sitka", "Yakutat", "Menominee", "Metlakatla",
        "Indiana/Indianapolis", "Indiana/Knox", "Indiana/Marengo", "Indiana/Petersburg", "Indiana/Tell_City",
        "Indiana/Vevay", "Indiana/Vincennes", "Indiana/Winamac", "Kentucky/Louisville", "Kentucky/Monticello",
        "North_Dakota/Center", "North_Dakota/New_Salem", "North_Dakota/Beulah",
    )

    fun detect(signals: DeviceSignals, supported: Collection<String>): CountryGuess {
        val ordered = listOf(
            SignalSource.SIM to signals.simCountry,
            SignalSource.NETWORK to signals.networkCountry,
            SignalSource.LOCALE to signals.localeCountry,
            SignalSource.TIME_ZONE to signals.timeZoneId?.let(::countryForTimeZone),
        ).mapNotNull { (src, c) -> c?.trim()?.uppercase()?.takeIf { it.length == 2 }?.let { src to it } }

        val seen = ordered.map { it.second }.distinct()
        val supportedUpper = supported.map { it.uppercase() }.toSet()
        val best = ordered.firstOrNull { it.second in supportedUpper }
        return CountryGuess(best?.second, best?.first ?: SignalSource.NONE, seen)
    }
}
