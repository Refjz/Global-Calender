package app.kalenderglobal.data

import android.content.Context
import app.kalenderglobal.BuildConfig
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.core.pack.CulturePack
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
 * downloaded from [BuildConfig.PACK_BASE_URL] (when set) are cached in
 * files/packs and win when their version is higher.
 */
class PackRepository(private val context: Context) {
    private val dir = File(context.filesDir, "packs").apply { mkdirs() }
    private val _packs = MutableStateFlow(loadAll())
    val packs: StateFlow<Map<String, CulturePack>> = _packs.asStateFlow()

    val supportedCountries: List<String> get() = BundledPacks.countries

    private fun cached(country: String): CulturePack? {
        val f = File(dir, "${country.lowercase()}.json")
        return if (f.exists()) runCatching { CulturePack.parse(f.readText()) }.getOrNull() else null
    }

    private fun loadAll(): Map<String, CulturePack> =
        (BundledPacks.countries + BundledPacks.GENERIC).mapNotNull { c ->
            val bundled = BundledPacks.load(c)
            val cached = cached(c)
            listOfNotNull(bundled, cached).maxByOrNull { it.version }
        }.associateBy { it.country }

    fun pack(country: String): CulturePack = _packs.value[country] ?: _packs.value.getValue(BundledPacks.GENERIC)

    /** Checks the server for newer packs. Safe to call often; does nothing without a URL. */
    suspend fun refresh(countries: Collection<String>) = withContext(Dispatchers.IO) {
        val base = BuildConfig.PACK_BASE_URL
        if (base.isBlank()) return@withContext
        var changed = false
        for (c in countries) {
            runCatching {
                val conn = URL("$base/${c.lowercase()}.json").openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                if (conn.responseCode == 200) {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val remote = CulturePack.parse(text)
                    if (remote.country == c && remote.version > pack(c).version) {
                        File(dir, "${c.lowercase()}.json").writeText(text)
                        changed = true
                    }
                }
                conn.disconnect()
            }
        }
        if (changed) _packs.value = loadAll()
    }
}
