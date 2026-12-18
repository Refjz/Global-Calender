package app.kalenderglobal.data

import android.content.Context
import app.kalenderglobal.BuildConfig
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.core.pack.CulturePack
import app.kalenderglobal.core.pack.PackVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Culture Packs: bundled copies work offline from first launch; newer copies
 * downloaded from [BuildConfig.PACK_BASE_URL] are cached in files/packs and
 * win when their version is higher. This is how corrected holiday dates (a
 * moved Idulfitri, a new SKB) reach users without an app update.
 */
class PackRepository(private val context: Context) {
    enum class RefreshResult { UPDATED, UP_TO_DATE, FAILED, SKIPPED }

    private val dir = File(context.filesDir, "packs").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("packs", Context.MODE_PRIVATE)
    private val _packs = MutableStateFlow(loadAll())
    val packs: StateFlow<Map<String, CulturePack>> = _packs.asStateFlow()

    private val _lastChecked = MutableStateFlow(prefs.getLong("lastChecked", 0L))
    /** When the server was last reached (epoch ms), 0 = never. */
    val lastChecked: StateFlow<Long> = _lastChecked.asStateFlow()

    val supportedCountries: List<String> get() = BundledPacks.countries

    /** A downloaded pack is used only if this app version can read it. */
    private fun usable(p: CulturePack) = p.minAppVersion <= BuildConfig.VERSION_CODE

    private fun cached(country: String): CulturePack? {
        val f = File(dir, "${country.lowercase()}.json")
        return if (f.exists()) runCatching { CulturePack.parse(f.readText()) }.getOrNull()?.takeIf(::usable) else null
    }

    private fun loadAll(): Map<String, CulturePack> =
        (BundledPacks.countries + BundledPacks.GENERIC).mapNotNull { c ->
            listOfNotNull(BundledPacks.load(c), cached(c)).maxWithOrNull(Comparator { a, b -> PackVersion.compare(a.version, b.version) })
        }.associateBy { it.country }

    fun pack(country: String): CulturePack = _packs.value[country] ?: _packs.value.getValue(BundledPacks.GENERIC)

    /**
     * Checks the server for newer packs of [countries]. Without [force] it runs
     * at most every 12 hours, so it's safe to call on every start.
     */
    suspend fun refresh(countries: Collection<String>, force: Boolean = false): RefreshResult = withContext(Dispatchers.IO) {
        val base = BuildConfig.PACK_BASE_URL
        if (base.isBlank()) return@withContext RefreshResult.SKIPPED
        val now = System.currentTimeMillis()
        if (!force && now - _lastChecked.value < 12 * 3600 * 1000L) return@withContext RefreshResult.SKIPPED
        var changed = false
        var reached = false
        for (c in countries.filter { it in BundledPacks.countries || it == BundledPacks.GENERIC }) {
            runCatching {
                val conn = URL("$base/${c.lowercase()}.json").openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.useCaches = false
                try {
                    if (conn.responseCode == 200) {
                        reached = true
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val remote = CulturePack.parse(text)
                        if (remote.country == c && usable(remote) && PackVersion.isNewer(remote.version, pack(c).version)) {
                            val tmp = File(dir, "${c.lowercase()}.json.tmp")
                            tmp.writeText(text)
                            tmp.renameTo(File(dir, "${c.lowercase()}.json"))
                            changed = true
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
        if (reached) {
            prefs.edit().putLong("lastChecked", now).apply()
            _lastChecked.value = now
        }
        if (changed) _packs.value = loadAll()
        when {
            changed -> RefreshResult.UPDATED
            reached -> RefreshResult.UP_TO_DATE
            else -> RefreshResult.FAILED
        }
    }
}
