package app.kalenderglobal.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** An event kept only on this phone (works offline, no account). */
@Serializable
data class LocalEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: String,
    val start: String? = null,
    val end: String? = null,
)

enum class EventSource { LOCAL, DEVICE }

/** What the UI shows, whatever the event came from. */
data class UiEvent(
    val key: String,
    val title: String,
    val date: LocalDate,
    val start: LocalTime?,
    val end: LocalTime?,
    val source: EventSource,
    val color: Int? = null,
    val calendarName: String? = null,
)

fun LocalEvent.toUi() = UiEvent(
    key = "local:$id",
    title = title,
    date = LocalDate.parse(date),
    start = start?.let(LocalTime::parse),
    end = end?.let(LocalTime::parse),
    source = EventSource.LOCAL,
)

class EventStore(context: Context) {
    private val file = File(context.filesDir, "events.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(LocalEvent.serializer())
    private val _events = MutableStateFlow(load())
    val events: StateFlow<List<LocalEvent>> = _events.asStateFlow()

    private fun load(): List<LocalEvent> =
        if (file.exists()) runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())
        else emptyList()

    @Synchronized
    private fun persist(list: List<LocalEvent>) {
        val tmp = File(file.parentFile, "events.json.tmp")
        tmp.writeText(json.encodeToString(serializer, list))
        tmp.renameTo(file)
        _events.value = list
    }

    fun add(e: LocalEvent) = persist(_events.value + e)

    fun delete(id: String) = persist(_events.value.filterNot { it.id == id })
}
