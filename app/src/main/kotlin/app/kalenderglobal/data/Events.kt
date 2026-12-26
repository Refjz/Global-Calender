package app.kalenderglobal.data

import android.content.Context
import app.kalenderglobal.core.event.DaySpan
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
import java.time.temporal.ChronoUnit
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
    /** Last day (inclusive) when the event lasts several days. */
    val endDate: String? = null,
) {
    val startDate: LocalDate get() = LocalDate.parse(date)

    /** Extra days after the first one, 0 for a one-day event. */
    val extraDays: Long
        get() = endDate?.let { ChronoUnit.DAYS.between(startDate, LocalDate.parse(it)).coerceAtLeast(0) } ?: 0

    /** Dates this event starts on within [from]..[to], recurring or not. */
    fun occurrences(from: LocalDate, to: LocalDate, hijriOffset: Int = 0): List<LocalDate> {
        val r = recurrence
        val dates = if (r == null) listOf(startDate).filter { !it.isBefore(from) && !it.isAfter(to) }
        else r.occurrences(startDate, from, to, hijriOffset)
        return if (exceptions.isEmpty()) dates else dates.filter { it.toString() !in exceptions }
    }

    /** Next date on or after [from] (within 3 years), or null when the event is over. */
    fun nextOn(from: LocalDate, hijriOffset: Int = 0): LocalDate? =
        occurrences(from, from.plusYears(3), hijriOffset).firstOrNull()
}

enum class EventSource { LOCAL, DEVICE, BIRTHDAY }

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
    /** First day of this occurrence; differs from [date] on later days of a multi-day event. */
    val occurrence: LocalDate = date,
)

/** One entry per day of the occurrence that starts on [on]. */
fun LocalEvent.toUi(on: LocalDate = startDate): List<UiEvent> =
    DaySpan.slices(on, on.plusDays(extraDays), start?.let(LocalTime::parse), end?.let(LocalTime::parse)).map { s ->
        UiEvent(
            key = "local:$id:$on:${s.date}",
            title = title,
            date = s.date,
            start = s.start,
            end = s.end,
            source = EventSource.LOCAL,
            recurring = recurrence != null,
            reminderMinutes = reminderMinutes,
            occurrence = on,
        )
    }

/** Local id from a UiEvent key ("local:<id>:<occurrence>:<date>"). */
fun UiEvent.localId(): String? = if (source == EventSource.LOCAL) key.split(':')[1] else null

fun List<LocalEvent>.expand(from: LocalDate, to: LocalDate, hijriOffset: Int): List<UiEvent> =
    flatMap { e ->
        // Occurrences that began before the window can still reach into it.
        e.occurrences(from.minusDays(e.extraDays), to, hijriOffset).flatMap { e.toUi(it) }
            .filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
    }

class EventStore(context: Context) {
    private val file = File(context.filesDir, "events.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(LocalEvent.serializer())
    /** A copy of an event file that couldn't be read, kept so nothing is lost for good. */
    private val damagedFile = File(context.filesDir, "events.damaged.json")

    /** True after the event file couldn't be read, until a backup is restored. */
    val damaged: Boolean get() = damagedFile.exists()
    private val _events = MutableStateFlow(load())
    val events: StateFlow<List<LocalEvent>> = _events.asStateFlow()

    private fun load(): List<LocalEvent> =
        if (file.exists()) runCatching { json.decodeFromString(serializer, file.readText()) }.getOrElse {
            runCatching { file.copyTo(damagedFile, overwrite = true) }
            emptyList()
        }
        else emptyList()

    @Synchronized
    private fun persist(list: List<LocalEvent>) {
        val tmp = File(file.parentFile, "events.json.tmp")
        tmp.writeText(json.encodeToString(serializer, list))
        tmp.renameTo(file)
        _events.value = list
    }

    fun clearDamaged() {
        damagedFile.delete()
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
