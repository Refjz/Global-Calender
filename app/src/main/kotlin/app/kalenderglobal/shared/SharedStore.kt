package app.kalenderglobal.shared

import android.content.Context
import app.kalenderglobal.BuildConfig
import app.kalenderglobal.core.shared.CalendarGoneException
import app.kalenderglobal.core.shared.InviteCode
import app.kalenderglobal.core.shared.SharedApi
import app.kalenderglobal.core.shared.SharedItem
import app.kalenderglobal.core.shared.Space
import app.kalenderglobal.core.shared.SpaceKeys
import app.kalenderglobal.core.shared.SpaceSync
import app.kalenderglobal.core.shared.SupabaseSharedApi
import app.kalenderglobal.data.EventSource
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.data.UiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** A shared event together with the calendar it belongs to. */
data class SharedEvent(val space: Space, val event: LocalEvent, val by: String?) {
    /** Name of whoever last saved it; null when that was this phone's user or someone who left. */
    val author: String? get() = by?.takeIf { it != space.me }?.let { space.members[it] }
}

/** Events other people added to [space] since the last sync. */
data class SharedNews(val space: Space, val events: List<SharedEvent>)

/**
 * Calendars shared with family or a partner. Everything is kept on the phone and
 * works offline; [sync] exchanges encrypted changes with the server.
 * A space is identified by its member id ([Space.me]), never by the invite code.
 */
class SharedStore(
    context: Context,
    private val api: SharedApi? = BuildConfig.SHARED_URL.takeIf { it.isNotBlank() }
        ?.let { SupabaseSharedApi(it, BuildConfig.SHARED_KEY) },
) {
    /** False until the server address is filled in (gradle.properties); the feature is then hidden. */
    val available: Boolean get() = api != null

    private val file = File(context.filesDir, "shared.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Space.serializer())
    private val _spaces = MutableStateFlow(load())
    val spaces: StateFlow<List<Space>> = _spaces.asStateFlow()
    private val _events = MutableStateFlow(readEvents(_spaces.value))
    val events: StateFlow<List<SharedEvent>> = _events.asStateFlow()
    private val syncLock = Mutex()

    private fun load(): List<Space> =
        if (file.exists()) runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())
        else emptyList()

    @Synchronized
    private fun change(block: (List<Space>) -> List<Space>) {
        val list = block(_spaces.value)
        if (list == _spaces.value) return
        val tmp = File(file.parentFile, "shared.json.tmp")
        tmp.writeText(json.encodeToString(serializer, list))
        tmp.renameTo(file)
        _spaces.value = list
        _events.value = readEvents(list)
    }

    private fun changeSpace(id: String, block: (Space) -> Space) = change { list -> list.map { if (it.me == id) block(it) else it } }

    fun space(id: String): Space? = _spaces.value.firstOrNull { it.me == id }

    fun find(spaceId: String, eventId: String): SharedEvent? =
        _events.value.firstOrNull { it.space.me == spaceId && it.event.id == eventId }

    // --- Events ---

    fun save(spaceId: String, event: LocalEvent) = changeSpace(spaceId) { it.edit(event.id, SharedItem(event = encode(event), by = it.me)) }

    fun delete(spaceId: String, eventId: String) = changeSpace(spaceId) { it.edit(eventId, null) }

    fun skipOccurrence(spaceId: String, eventId: String, date: LocalDate) {
        val e = find(spaceId, eventId)?.event ?: return
        save(spaceId, e.copy(exceptions = e.exceptions + date.toString()))
    }

    private fun encode(e: LocalEvent): JsonObject = json.encodeToJsonElement(LocalEvent.serializer(), e).jsonObject

    private fun readEvent(space: Space, id: String, item: SharedItem): SharedEvent? {
        val e = item.event ?: return null
        return runCatching { json.decodeFromJsonElement(LocalEvent.serializer(), e) }.getOrNull()
            ?.copy(id = id)?.takeIf(::isSane)?.let { SharedEvent(space, it, item.by) }
    }

    private fun readEvents(list: List<Space>): List<SharedEvent> =
        list.flatMap { s -> s.current.mapNotNull { (id, item) -> readEvent(s, id, item) } }

    // --- Calendars ---

    suspend fun create(name: String, myName: String) = withContext(Dispatchers.IO) {
        val space = createOnServer(name, myName, nextColor())
        change { it + space }
    }

    private fun createOnServer(name: String, myName: String, color: Int): Space {
        val api = requireNotNull(api)
        val token = SpaceKeys.newOwnerToken()
        val space = Space(InviteCode.format(InviteCode.newSecret()), name, color, UUID.randomUUID().toString(), token)
        api.create(space.keys, token)
        return space.edit(Space.NAME_ITEM, SharedItem(name = name)).edit(space.me, SharedItem(member = myName))
    }

    enum class JoinResult { JOINED, BAD_CODE, ALREADY_IN, NOT_FOUND }

    /** [text] may be the whole invitation message. */
    suspend fun join(text: String, myName: String): JoinResult = withContext(Dispatchers.IO) {
        val code = InviteCode.find(text)?.let(InviteCode::format) ?: return@withContext JoinResult.BAD_CODE
        if (_spaces.value.any { it.code == code && !it.gone }) return@withContext JoinResult.ALREADY_IN
        var space = Space(code, "", nextColor(), UUID.randomUUID().toString())
        try {
            SpaceSync(requireNotNull(api)).sync({ space }) { f -> space = f(space) }
        } catch (e: CalendarGoneException) {
            return@withContext JoinResult.NOT_FOUND
        }
        space = space.edit(space.me, SharedItem(member = myName))
        change { list -> list + space }
        JoinResult.JOINED
    }

    /** Leaves the calendar; the others keep it. Works offline too, then the name just stays in their list. */
    suspend fun leave(id: String) = withContext(Dispatchers.IO) {
        syncLock.withLock {
            val space = space(id) ?: return@withLock
            if (!space.gone) {
                var last = space.edit(space.me, null)
                runCatching { SpaceSync(requireNotNull(api)).sync({ last }) { f -> last = f(last) } }
            }
            change { list -> list.filterNot { it.me == id } }
        }
    }

    /** Deletes the calendar for every member. Only for the phone that made it. */
    suspend fun deleteForEveryone(id: String) = withContext(Dispatchers.IO) {
        syncLock.withLock {
            val space = space(id) ?: return@withLock
            deleteOnServer(space)
            change { list -> list.filterNot { it.me == id } }
        }
    }

    private fun deleteOnServer(space: Space) {
        try {
            requireNotNull(api).delete(space.keys, requireNotNull(space.ownerToken))
        } catch (_: CalendarGoneException) {
            // Already gone: a repeated request whose first reply was lost.
        }
    }

    /**
     * New invite code, so people who should no longer have access lose it: the
     * events move to a fresh calendar with a new key and the old one is deleted.
     * Everyone who stays has to join again with the new code.
     */
    suspend fun replaceCode(id: String) = withContext(Dispatchers.IO) {
        syncLock.withLock {
            val api = requireNotNull(api)
            var old = space(id) ?: return@withLock
            // Pick up everyone's latest changes first.
            SpaceSync(api).sync({ old }) { f -> old = f(old); changeSpace(id, f) }
            old = space(id) ?: return@withLock
            var fresh = createOnServer(old.name, old.members[old.me].orEmpty(), old.color)
            old.current.filterValues { it.event != null }.forEach { (eventId, item) ->
                fresh = fresh.edit(eventId, if (item.by == old.me) item.copy(by = fresh.me) else item)
            }
            try {
                SpaceSync(api).sync({ fresh }) { f -> fresh = f(fresh) }
                deleteOnServer(old)
            } catch (e: IOException) {
                runCatching { deleteOnServer(fresh) }
                throw e
            }
            change { list -> list.map { if (it.me == id) fresh else it } }
        }
    }

    fun setColor(id: String, color: Int) = changeSpace(id) { it.copy(color = color) }

    /** Forgets a calendar that no longer exists on the server, returning its events. */
    fun forget(id: String): List<LocalEvent> {
        val events = _events.value.filter { it.space.me == id }.map { it.event }
        change { list -> list.filterNot { it.me == id } }
        return events
    }

    private fun nextColor(): Int = COLORS.firstOrNull { c -> _spaces.value.none { it.color == c } } ?: COLORS.first()

    // --- Sync ---

    data class SyncResult(val news: List<SharedNews>, val failed: Boolean)

    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) {
        val api = api ?: return@withContext SyncResult(emptyList(), false)
        syncLock.withLock {
            var failed = false
            val news = _spaces.value.filterNot { it.gone }.mapNotNull { s ->
                try {
                    val added = SpaceSync(api).sync({ space(s.me) ?: s }) { f -> changeSpace(s.me, f) }
                    val now = space(s.me) ?: return@mapNotNull null
                    added.mapNotNull { readEvent(now, "-", it) }.takeIf { it.isNotEmpty() }?.let { SharedNews(now, it) }
                } catch (_: CalendarGoneException) {
                    null // marked as gone; the screen explains it
                } catch (_: IOException) {
                    failed = true
                    null
                }
            }
            SyncResult(news, failed)
        }
    }

    // --- Backup ---

    /** Unsent edits are left out: replaying them from an old backup would undo newer changes. */
    fun forBackup(): List<Space> = _spaces.value.filterNot { it.gone }.map { it.copy(outbox = emptyMap()) }

    fun restore(list: List<Space>) {
        val valid = list.filter { InviteCode.find(it.code) != null }
        change { now -> now + valid.filter { v -> now.none { it.code == v.code || it.me == v.me } } }
    }

    companion object {
        val COLORS = listOf(0xFFD81B60, 0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFF00897B).map { it.toInt() }

        /** Events come from other people's phones; anything the calendar code would choke on is skipped. */
        internal fun isSane(e: LocalEvent): Boolean = runCatching {
            e.start?.let(LocalTime::parse)
            e.end?.let(LocalTime::parse)
            e.zone?.let(ZoneId::of)
            e.recurrence?.byDays?.forEach { require(it in 1..7) }
            require((e.recurrence?.interval ?: 1) <= 1000)
            e.recurrence?.until?.let(LocalDate::parse)
            require((e.reminderMinutes ?: 0) in 0..40_320)
            e.startDate.year in 1900..2200
        }.getOrDefault(false)
    }
}

fun List<SharedEvent>.expandShared(from: LocalDate, to: LocalDate, hijriOffset: Int): List<UiEvent> = flatMap { s ->
    s.event.times(from, to, hijriOffset).map { t ->
        UiEvent(
            key = "shared:${s.space.me}:${s.event.id}:${t.date}",
            title = s.event.title,
            date = t.on,
            start = t.start,
            end = t.end,
            source = EventSource.SHARED,
            color = s.space.color,
            calendarName = listOfNotNull(s.space.name, s.author).joinToString(" · "),
            recurring = s.event.recurrence != null,
            reminderMinutes = s.event.reminderMinutes,
        )
    }
}

/** Space id, event id and the occurrence's own date from a shared [UiEvent] key. */
fun UiEvent.sharedRef(): Triple<String, String, LocalDate>? =
    if (source != EventSource.SHARED) null else key.split(':').let { Triple(it[1], it[2], LocalDate.parse(it[3])) }
