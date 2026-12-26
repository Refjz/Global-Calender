package app.kalenderglobal.core.shared

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Sends unsent edits, then fetches what others changed. Network calls work on
 * a snapshot; their results are folded into the live [Space] with the pure
 * functions below, so an edit made while a sync is running is never lost.
 */
class SpaceSync(private val api: SharedApi) {
    /**
     * [update] must atomically replace the stored space with the function's result.
     * Returns the events other members added since the last sync.
     */
    fun sync(space: () -> Space, update: ((Space) -> Space) -> Unit): List<SharedItem> {
        val keys = space().keys
        val added = mutableListOf<SharedItem>()
        try {
            // Deletions go first and on their own: they make room when the calendar is full.
            val (deletions, saves) = space().outbox.entries.map { it.key to it.value }.partition { it.second == null }
            try {
                (deletions.chunked(PUSH_BATCH) + saves.chunked(PUSH_BATCH)).forEach { batch ->
                    api.push(keys, batch.map { (id, item) -> SealedItem(id, item?.let { keys.seal(id, JSON.encodeToString(it)) }) })
                    update { it.pushed(batch.toMap()) }
                }
                if (space().full) update { it.copy(full = false) }
            } catch (e: SharedApiException) {
                if (e.status != 413) throw e
                // The edits stay in the outbox; other people's changes should still arrive.
                update { it.copy(full = true) }
            }
            // The very first pull is the whole calendar, not news.
            val first = space().rev == 0L
            do {
                val page = api.pull(keys, space().rev)
                val opened = page.items.map { s ->
                    s.id to s.body?.let { b -> keys.open(s.id, b)?.let { runCatching { JSON.decodeFromString<SharedItem>(it) }.getOrNull() } ?: UNREADABLE }
                }
                val before = space()
                if (!first) {
                    opened.forEach { (id, item) ->
                        if (item?.event != null && item.by != before.me && id !in before.items) added += item
                    }
                }
                update { it.pulled(opened, page.rev) }
            } while (page.more)
        } catch (e: CalendarGoneException) {
            update { it.copy(gone = true) }
            throw e
        }
        return added
    }

    companion object {
        private const val PUSH_BATCH = 50
        internal val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        /** From a newer app version or damaged: keep what we had instead of dropping the event. */
        private val UNREADABLE = SharedItem()

        /** Drops sent edits from the outbox, unless they were changed again meanwhile. */
        internal fun Space.pushed(sent: Map<String, SharedItem?>): Space {
            val done = sent.filter { (id, item) -> id in outbox && outbox[id] == item }
            val newItems = LinkedHashMap(items)
            done.forEach { (id, item) -> if (item == null) newItems.remove(id) else newItems[id] = item }
            return copy(items = newItems, outbox = outbox - done.keys)
        }

        internal fun Space.pulled(changes: List<Pair<String, SharedItem?>>, rev: Long): Space {
            val newItems = LinkedHashMap(items)
            changes.forEach { (id, item) ->
                when {
                    item == null -> newItems.remove(id)
                    item !== UNREADABLE -> newItems[id] = item
                }
            }
            return copy(items = newItems, rev = maxOf(this.rev, rev), name = newItems[Space.NAME_ITEM]?.name ?: name)
        }
    }
}
