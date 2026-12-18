package app.kalenderglobal.core.ramadan

/** A place to compute fasting times for, picked by the user (the app uses no GPS). */
data class City(
    val id: String,
    val name: String,
    val country: String,
    val lat: Double,
    val lng: Double,
    val zone: String,
    val method: PrayerMethod,
)

object Cities {
    private fun id(name: String, lat: Double, lng: Double, zone: String) =
        City("id-" + name.lowercase().replace(' ', '-'), name, "ID", lat, lng, zone, PrayerMethod.KEMENAG)

    private const val WIB = "Asia/Jakarta"
    private const val WITA = "Asia/Makassar"
    private const val WIT = "Asia/Jayapura"

    /** Indonesian provincial capitals and other large cities. */
    val INDONESIA = listOf(
        id("Banda Aceh", 5.5483, 95.3238, WIB),
        id("Medan", 3.5952, 98.6722, WIB),
        id("Padang", -0.9471, 100.4172, WIB),
        id("Pekanbaru", 0.5071, 101.4478, WIB),
        id("Batam", 1.0456, 104.0305, WIB),
        id("Tanjung Pinang", 0.9186, 104.4554, WIB),
        id("Jambi", -1.6101, 103.6131, WIB),
        id("Palembang", -2.9761, 104.7754, WIB),
        id("Pangkal Pinang", -2.1291, 106.1090, WIB),
        id("Bengkulu", -3.7928, 102.2608, WIB),
        id("Bandar Lampung", -5.3971, 105.2668, WIB),
        id("Serang", -6.1200, 106.1503, WIB),
        id("Tangerang", -6.1783, 106.6319, WIB),
        id("Jakarta", -6.2088, 106.8456, WIB),
        id("Depok", -6.4025, 106.7942, WIB),
        id("Bogor", -6.5971, 106.8060, WIB),
        id("Bekasi", -6.2383, 106.9756, WIB),
        id("Bandung", -6.9175, 107.6191, WIB),
        id("Cirebon", -6.7320, 108.5523, WIB),
        id("Tasikmalaya", -7.3274, 108.2207, WIB),
        id("Semarang", -6.9667, 110.4167, WIB),
        id("Solo", -7.5755, 110.8243, WIB),
        id("Yogyakarta", -7.7956, 110.3695, WIB),
        id("Surabaya", -7.2575, 112.7521, WIB),
        id("Malang", -7.9666, 112.6326, WIB),
        id("Jember", -8.1724, 113.7008, WIB),
        id("Pontianak", -0.0263, 109.3425, WIB),
        id("Palangka Raya", -2.2161, 113.9135, WIB),
        id("Denpasar", -8.6705, 115.2126, WITA),
        id("Mataram", -8.5833, 116.1167, WITA),
        id("Kupang", -10.1772, 123.6070, WITA),
        id("Banjarmasin", -3.3186, 114.5944, WITA),
        id("Balikpapan", -1.2379, 116.8529, WITA),
        id("Samarinda", -0.5022, 117.1536, WITA),
        id("Tanjung Selor", 2.8375, 117.3653, WITA),
        id("Makassar", -5.1477, 119.4327, WITA),
        id("Mamuju", -2.6748, 118.8886, WITA),
        id("Palu", -0.8917, 119.8707, WITA),
        id("Kendari", -3.9985, 122.5130, WITA),
        id("Gorontalo", 0.5435, 123.0568, WITA),
        id("Manado", 1.4748, 124.8421, WITA),
        id("Ambon", -3.6954, 128.1814, WIT),
        id("Ternate", 0.7906, 127.3842, WIT),
        id("Sofifi", 0.7370, 127.5566, WIT),
        id("Sorong", -0.8762, 131.2558, WIT),
        id("Manokwari", -0.8615, 134.0620, WIT),
        id("Nabire", -3.3600, 135.5000, WIT),
        id("Jayapura", -2.5337, 140.7181, WIT),
        id("Merauke", -8.4932, 140.4018, WIT),
    )

    val OTHERS = listOf(
        City("my-kuala-lumpur", "Kuala Lumpur", "MY", 3.1390, 101.6869, "Asia/Kuala_Lumpur", PrayerMethod.JAKIM),
        City("my-johor-bahru", "Johor Bahru", "MY", 1.4927, 103.7414, "Asia/Kuala_Lumpur", PrayerMethod.JAKIM),
        City("my-kota-kinabalu", "Kota Kinabalu", "MY", 5.9804, 116.0735, "Asia/Kuching", PrayerMethod.JAKIM),
        City("my-kuching", "Kuching", "MY", 1.5535, 110.3593, "Asia/Kuching", PrayerMethod.JAKIM),
        City("sg-singapore", "Singapore", "SG", 1.3521, 103.8198, "Asia/Singapore", PrayerMethod.JAKIM),
        City("sa-riyadh", "Riyadh", "SA", 24.7136, 46.6753, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
        City("sa-makkah", "Makkah", "SA", 21.3891, 39.8579, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
        City("sa-madinah", "Madinah", "SA", 24.5247, 39.5692, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
        City("sa-jeddah", "Jeddah", "SA", 21.4858, 39.1925, "Asia/Riyadh", PrayerMethod.UMM_AL_QURA),
        City("ae-dubai", "Dubai", "AE", 25.2048, 55.2708, "Asia/Dubai", PrayerMethod.UMM_AL_QURA),
        City("ph-manila", "Manila", "PH", 14.5995, 120.9842, "Asia/Manila", PrayerMethod.MWL),
        City("in-delhi", "New Delhi", "IN", 28.6139, 77.2090, "Asia/Kolkata", PrayerMethod.MWL),
        City("in-mumbai", "Mumbai", "IN", 19.0760, 72.8777, "Asia/Kolkata", PrayerMethod.MWL),
        City("hk-hong-kong", "Hong Kong", "HK", 22.3193, 114.1694, "Asia/Hong_Kong", PrayerMethod.MWL),
        City("tw-taipei", "Taipei", "TW", 25.0330, 121.5654, "Asia/Taipei", PrayerMethod.MWL),
        City("kr-seoul", "Seoul", "KR", 37.5665, 126.9780, "Asia/Seoul", PrayerMethod.MWL),
        City("jp-tokyo", "Tokyo", "JP", 35.6762, 139.6503, "Asia/Tokyo", PrayerMethod.MWL),
        City("jp-osaka", "Osaka", "JP", 34.6937, 135.5023, "Asia/Tokyo", PrayerMethod.MWL),
        City("au-sydney", "Sydney", "AU", -33.8688, 151.2093, "Australia/Sydney", PrayerMethod.MWL),
        City("au-perth", "Perth", "AU", -31.9505, 115.8605, "Australia/Perth", PrayerMethod.MWL),
        City("tr-istanbul", "Istanbul", "TR", 41.0082, 28.9784, "Europe/Istanbul", PrayerMethod.MWL),
        City("eg-cairo", "Cairo", "EG", 30.0444, 31.2357, "Africa/Cairo", PrayerMethod.MWL),
        City("nl-amsterdam", "Amsterdam", "NL", 52.3676, 4.9041, "Europe/Amsterdam", PrayerMethod.MWL),
        City("de-berlin", "Berlin", "DE", 52.5200, 13.4050, "Europe/Berlin", PrayerMethod.MWL),
        City("de-frankfurt", "Frankfurt", "DE", 50.1109, 8.6821, "Europe/Berlin", PrayerMethod.MWL),
        City("gb-london", "London", "GB", 51.5074, -0.1278, "Europe/London", PrayerMethod.MWL),
        City("us-new-york", "New York", "US", 40.7128, -74.0060, "America/New_York", PrayerMethod.MWL),
        City("us-los-angeles", "Los Angeles", "US", 34.0522, -118.2437, "America/Los_Angeles", PrayerMethod.MWL),
    )

    val ALL = INDONESIA + OTHERS

    fun byId(id: String?): City? = ALL.firstOrNull { it.id == id }

    /** A sensible first pick for a country (capital / largest city). */
    fun defaultFor(country: String): City? = when (country) {
        "ID" -> byId("id-jakarta")
        else -> OTHERS.firstOrNull { it.country == country }
    }
}
