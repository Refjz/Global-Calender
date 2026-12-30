package app.kalenderglobal.data

import android.content.Context
import app.kalenderglobal.core.shared.ZonedOccurrence
import app.kalenderglobal.core.recurrence.Recurrence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** An event kept only on this phone (works offline, no account). */
@Serializable
data class LocalEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: String,
    val start: String? = null,
    val end: String? = null,
    val recurrence: Recurrence? = null,
    /** Minutes before start (all-day: before 09:00) to notify; null = no reminder. */
    val reminderMinutes: Int? = null,
    /** Dates removed from a repeating series ("delete this one only"). */
    val exceptions: List<String> = emptyList(),
    /** Pinned as a countdown ("12 days to the wedding") on the main screen. */
    val countdown: Boolean = false,
    /** Time zone [start] and [end] are in (shared events); null = whatever zone the phone is in. */
    val zone: String? = null,
) {
    val startDate: LocalDate get() = LocalDate.parse(date)

    /** Dates this event happens on within [from]..[to], recurring or not. */
    fun occurrences(from: LocalDate, to: LocalDate, hijriOffset: Int = 0): List<LocalDate> {
        val r = recurrence
        val dates = if (r == null) listOf(startDate).filter { !it.isBefore(from) && !it.isAfter(to) }
        else r.occurrences(startDate, from, to, hijriOffset)
        return if (exceptions.isEmpty()) dates else dates.filter { it.toString() !in exceptions }
    }

    /** One occurrence on this phone's clock. [date] is the event's own date, which [exceptions] refer to. */
    data class Occurrence(val date: LocalDate, val on: LocalDate, val start: LocalTime?, val end: LocalTime?)

    /** Like [occurrences], with times moved from the event's [zone] to this phone's. */
    fun times(from: LocalDate, to: LocalDate, hijriOffset: Int = 0): List<Occurrence> {
        val s = start?.let(LocalTime::parse)
        val e = end?.let(LocalTime::parse)
        val here = ZoneId.systemDefault()
        val there = ZonedOccurrence.zoneOrDefault(zone)
        if (s == null || there == here) return occurrences(from, to, hijriOffset).map { Occurrence(it, it, s, e) }
        // The other side of the world can be a day ahead or behind.
        return occurrences(from.minusDays(1), to.plusDays(1), hijriOffset).map { d ->
            val at = ZonedOccurrence.convert(d, s, there, here)
            Occurrence(d, at.toLocalDate(), at.toLocalTime(), e?.let { ZonedOccurrence.convert(d, it, there, here).toLocalTime() })
        }.filter { !it.on.isBefore(from) && !it.on.isAfter(to) }
    }

    /** Next date on or after [from] (within 3 years), or null when the event is over. */
    fun nextOn(from: LocalDate, hijriOffset: Int = 0): LocalDate? =
        times(from, from.plusYears(3), hijriOffset).firstOrNull()?.on
}

enum class EventSource { LOCAL, DEVICE, BIRTHDAY, SHARED }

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
    val recurring: Boolean = false,
    val reminderMinutes: Int? = null,
)

fun LocalEvent.toUi(on: LocalDate = startDate) = UiEvent(
    key = "local:$id:$on",
    title = title,
    date = on,
    start = start?.let(LocalTime::parse),
    end = end?.let(LocalTime::parse),
    source = EventSource.LOCAL,
    recurring = recurrence != null,
    reminderMinutes = reminderMinutes,
)

/** Local id from a UiEvent key ("local:<id>:<date>"). */
fun UiEvent.localId(): String? = if (source == EventSource.LOCAL) key.split(':')[1] else null

fun List<LocalEvent>.expand(from: LocalDate, to: LocalDate, hijriOffset: Int): List<UiEvent> =
    flatMap { e -> e.occurrences(from, to, hijriOffset).map { e.toUi(it) } }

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

    /** Adds or replaces events by id (backup restore, .ics import). */
    fun upsertAll(list: List<LocalEvent>) {
        val byId = list.associateBy { it.id }
        persist(_events.value.filterNot { it.id in byId } + byId.values)
    }

    fun get(id: String): LocalEvent? = _events.value.firstOrNull { it.id == id }

    fun update(e: LocalEvent) = persist(_events.value.map { if (it.id == e.id) e else it })

    fun delete(id: String) = persist(_events.value.filterNot { it.id == id })

    /** Removes one date from a repeating series. */
    fun skipOccurrence(id: String, date: LocalDate) =
        persist(_events.value.map { if (it.id == id) it.copy(exceptions = it.exceptions + date.toString()) else it })
}
