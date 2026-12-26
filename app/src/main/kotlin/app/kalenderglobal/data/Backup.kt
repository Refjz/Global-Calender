package app.kalenderglobal.data

import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.ics.Ics
import app.kalenderglobal.core.ics.IcsEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/** Everything needed to move to a new phone: local events plus all settings (shift pattern included). */
@Serializable
data class BackupFile(
    val app: String = "kalender-global",
    val format: Int = 1,
    val createdAt: String,
    val events: List<LocalEvent>,
    /** Raw settings preferences: key -> {"t": type, "v": value}. */
    val settings: Map<String, JsonElement> = emptyMap(),
)

object Backup {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    /** Settings that only make sense on the phone they were made on. */
    private val DEVICE_ONLY = setOf("deviceSync", "targetCalendar")

    fun exportJson(app: KalenderApp, createdAt: String = LocalDateTime.now().withNano(0).toString()): String {
        val prefs = app.settings.prefs.all.filterKeys { it !in DEVICE_ONLY }.mapNotNull { (k, v) ->
            val e: JsonElement? = when (v) {
                is Boolean -> JsonObject(mapOf("t" to JsonPrimitive("b"), "v" to JsonPrimitive(v)))
                is Int -> JsonObject(mapOf("t" to JsonPrimitive("i"), "v" to JsonPrimitive(v)))
                is Long -> JsonObject(mapOf("t" to JsonPrimitive("l"), "v" to JsonPrimitive(v)))
                is Float -> JsonObject(mapOf("t" to JsonPrimitive("f"), "v" to JsonPrimitive(v)))
                is String -> JsonObject(mapOf("t" to JsonPrimitive("s"), "v" to JsonPrimitive(v)))
                is Set<*> -> JsonObject(mapOf("t" to JsonPrimitive("set"), "v" to JsonArray(v.map { it.toString() }.sorted().map(::JsonPrimitive))))
                else -> null
            }
            e?.let { k to it }
        }.toMap().toSortedMap()
        val file = BackupFile(createdAt = createdAt, events = app.events.events.value, settings = prefs)
        return json.encodeToString(BackupFile.serializer(), file)
    }

    /** Restores settings and merges events (same id = replaced). Returns the number of events restored. */
    fun importJson(app: KalenderApp, text: String): Int {
        val file = json.decodeFromString(BackupFile.serializer(), text)
        require(file.app == "kalender-global") { "Not a Kalender Global backup" }
        val edit = app.settings.prefs.edit()
        file.settings.filterKeys { it !in DEVICE_ONLY }.forEach { (k, e) ->
            val o = e as? JsonObject ?: return@forEach
            val v = o["v"] ?: return@forEach
            when (o["t"]?.jsonPrimitive?.contentOrNull) {
                "b" -> v.jsonPrimitive.booleanOrNull?.let { edit.putBoolean(k, it) }
                "i" -> v.jsonPrimitive.intOrNull?.let { edit.putInt(k, it) }
                "l" -> v.jsonPrimitive.longOrNull?.let { edit.putLong(k, it) }
                "f" -> v.jsonPrimitive.contentOrNull?.toFloatOrNull()?.let { edit.putFloat(k, it) }
                "s" -> edit.putString(k, v.jsonPrimitive.contentOrNull)
                "set" -> (v as? JsonArray)?.let { arr -> edit.putStringSet(k, arr.mapNotNull { it.jsonPrimitive.contentOrNull }.toSet()) }
            }
        }
        edit.commit()
        app.settings.reload()
        app.events.upsertAll(file.events)
        app.events.clearDamaged()
        return file.events.size
    }

    fun exportIcs(app: KalenderApp): String = Ics.write(
        app.events.events.value.map { e ->
            IcsEvent(
                uid = e.id,
                title = e.title,
                date = e.startDate,
                start = e.start?.let(LocalTime::parse),
                end = e.end?.let(LocalTime::parse),
                recurrence = e.recurrence,
                exceptions = e.exceptions.map(LocalDate::parse),
                reminderMinutes = e.reminderMinutes,
                endDate = e.endDate?.let(LocalDate::parse),
            )
        },
    )

    /** [simplified] events had a repeat rule the app can't follow; only their first date was added. */
    data class IcsResult(val added: Int, val simplified: Int)

    /** Imports events from any calendar app's .ics; re-importing the same file updates instead of duplicating. */
    fun importIcs(app: KalenderApp, text: String): IcsResult {
        val read = Ics.read(text)
        val events = read.map { e ->
            LocalEvent(
                id = runCatching { UUID.fromString(e.uid).toString() }.getOrElse { UUID.nameUUIDFromBytes(e.uid.toByteArray()).toString() },
                title = e.title,
                date = e.date.toString(),
                start = e.start?.toString(),
                end = e.end?.toString(),
                recurrence = e.recurrence,
                reminderMinutes = e.reminderMinutes,
                exceptions = e.exceptions.map { it.toString() },
                endDate = e.endDate?.toString(),
            )
        }
        app.events.upsertAll(events)
        return IcsResult(events.size, read.count { it.ruleDropped })
    }
}
