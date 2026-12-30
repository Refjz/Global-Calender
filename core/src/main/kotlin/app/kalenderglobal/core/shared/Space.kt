package app.kalenderglobal.core.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** What an item holds once decrypted. Exactly one of the fields is set. */
@Serializable
data class SharedItem(
    /** The event itself, in the app's own event format. */
    val event: JsonObject? = null,
    /** Who last saved the event (member id). */
    val by: String? = null,
    /** Someone who joined: item id = member id. */
    val member: String? = null,
    /** The calendar's name, stored under [Space.NAME_ITEM]. */
    val name: String? = null,
)

/** One shared calendar on this phone: what the server last said plus edits still to be sent. */
@Serializable
data class Space(
    /** Invite code; also the encryption key. */
    val code: String,
    val name: String,
    val color: Int,
    /** This person's member id in the calendar. */
    val me: String,
    /** Present only on the phone that made the calendar. */
    val ownerToken: String? = null,
    /** Server revision everything up to here has been received. */
    val rev: Long = 0,
    val items: Map<String, SharedItem> = emptyMap(),
    /** Edits not sent yet, newest state per item; null = delete. */
    val outbox: Map<String, SharedItem?> = emptyMap(),
    /** The server no longer has this calendar (deleted, or the invite code was replaced). */
    val gone: Boolean = false,
    /** The server refused new events because the calendar reached its size limit. */
    val full: Boolean = false,
) {
    /** Items as the user should see them: server state with unsent edits on top. */
    val current: Map<String, SharedItem>
        get() {
            val out = LinkedHashMap(items)
            outbox.forEach { (id, item) -> if (item == null) out.remove(id) else out[id] = item }
            return out
        }

    val members: Map<String, String>
        get() = current.mapNotNull { (id, i) -> i.member?.let { id to it } }.toMap()

    val keys: SpaceKeys get() = SpaceKeys(requireNotNull(InviteCode.find(code)) { "Bad invite code" })

    fun edit(itemId: String, item: SharedItem?) = copy(outbox = outbox + (itemId to item))

    companion object {
        const val NAME_ITEM = "00000000-0000-0000-0000-000000000000"
    }
}
