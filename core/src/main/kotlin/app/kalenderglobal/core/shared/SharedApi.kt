package app.kalenderglobal.core.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** An encrypted item as the server stores it; [body] null = deleted. */
@Serializable
data class SealedItem(val id: String, val body: String? = null, val rev: Long = 0)

@Serializable
data class PullPage(val items: List<SealedItem>, val rev: Long, val more: Boolean = false)

/** Server said no. Plain network trouble is an ordinary [IOException]. */
open class SharedApiException(val status: Int, message: String) : IOException(message)

/** The calendar was deleted, or its invite code was replaced. */
class CalendarGoneException : SharedApiException(404, "no such calendar")

interface SharedApi {
    fun create(keys: SpaceKeys, ownerToken: String)
    fun pull(keys: SpaceKeys, since: Long): PullPage
    fun push(keys: SpaceKeys, items: List<SealedItem>)
    fun delete(keys: SpaceKeys, ownerToken: String)
}

/** Talks to the kg_* functions in supabase/migrations through Supabase's REST endpoint. */
class SupabaseSharedApi(private val baseUrl: String, private val apiKey: String) : SharedApi {
    private val json = Json { ignoreUnknownKeys = true }

    override fun create(keys: SpaceKeys, ownerToken: String) {
        call("kg_create", "p_id" to JsonPrimitive(keys.id), "p_access" to JsonPrimitive(keys.access), "p_owner" to JsonPrimitive(ownerToken))
    }

    override fun pull(keys: SpaceKeys, since: Long): PullPage = json.decodeFromString(
        PullPage.serializer(),
        call("kg_pull", "p_id" to JsonPrimitive(keys.id), "p_access" to JsonPrimitive(keys.access), "p_since" to JsonPrimitive(since)),
    )

    override fun push(keys: SpaceKeys, items: List<SealedItem>) {
        val array = buildJsonArray {
            items.forEach { i ->
                add(buildJsonObject { put("id", i.id); put("body", i.body?.let(::JsonPrimitive) ?: JsonNull) })
            }
        }
        call("kg_push", "p_id" to JsonPrimitive(keys.id), "p_access" to JsonPrimitive(keys.access), "p_items" to array)
    }

    override fun delete(keys: SpaceKeys, ownerToken: String) {
        call("kg_delete", "p_id" to JsonPrimitive(keys.id), "p_owner" to JsonPrimitive(ownerToken))
    }

    private fun call(function: String, vararg args: Pair<String, JsonElement>): String {
        val conn = URL("${baseUrl.trimEnd('/')}/rest/v1/rpc/$function").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("apikey", apiKey)
            conn.outputStream.use { out ->
                out.write(buildJsonObject { args.forEach { (k, v) -> put(k, v) } }.toString().toByteArray())
            }
            val status = conn.responseCode
            if (status in 200..299) return conn.inputStream.bufferedReader().use { it.readText() }
            val error = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            // A 404 can also mean the function isn't installed or a wrong URL; only our own message means "gone".
            if (status == 404 && "no such calendar" in error) throw CalendarGoneException()
            throw SharedApiException(status, error.take(300))
        } finally {
            conn.disconnect()
        }
    }
}
