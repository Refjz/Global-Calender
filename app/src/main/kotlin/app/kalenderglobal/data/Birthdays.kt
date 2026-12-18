package app.kalenderglobal.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import app.kalenderglobal.core.birthday.Birthday
import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class ContactBirthday(val contactId: Long, val birthday: Birthday)

/**
 * Birthdays read from the phone's contacts (only when the user switches the
 * feature on and grants the permission). Nothing is copied or uploaded: the
 * list is read again each time the app starts.
 */
class BirthdayStore(private val context: Context) {
    private val _list = MutableStateFlow(emptyList<ContactBirthday>())
    val list: StateFlow<List<ContactBirthday>> = _list.asStateFlow()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun reload(enabled: Boolean) {
        _list.value = if (!enabled || !hasPermission()) emptyList() else withContext(Dispatchers.IO) { query() }
    }

    private fun query(): List<ContactBirthday> = runCatching {
        val out = mutableListOf<ContactBirthday>()
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Event.START_DATE,
            ),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(
                ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString(),
            ),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: continue
                val raw = c.getString(2) ?: continue
                Birthday.parse(name, raw)?.let { out += ContactBirthday(id, it) }
            }
        }
        out.distinctBy { it.contactId }.sortedBy { it.birthday.name }
    }.getOrDefault(emptyList())

    /** Birthdays as calendar entries between [from] and [to]. */
    fun events(from: LocalDate, to: LocalDate): List<UiEvent> = _list.value.flatMap { cb ->
        (from.year..to.year).map { cb.birthday.inYear(it) }
            .filter { !it.isBefore(from) && !it.isAfter(to) }
            .map { d -> toUi(cb, d) }
    }

    /** Yearly series for the reminder scheduler: notify at 09:00 the day before. */
    fun reminderEvents(): List<LocalEvent> = _list.value.map { cb ->
        LocalEvent(
            id = "bday-${cb.contactId}",
            title = title(cb.birthday, null),
            // 2000 is a leap year, so 29 February birthdays keep their day (28 Feb in other years).
            date = LocalDate.of(2000, cb.birthday.month, cb.birthday.day).toString(),
            recurrence = Recurrence(Freq.YEARLY),
            reminderMinutes = 24 * 60,
        )
    }

    companion object {
        fun title(b: Birthday, on: LocalDate?): String {
            val age = on?.let(b::ageOn)
            return "🎂 " + b.name + (age?.let { L.t(" ($it th)", " (turns $it)") } ?: "")
        }

        fun toUi(cb: ContactBirthday, d: LocalDate) = UiEvent(
            key = "bday:c${cb.contactId}:$d",
            title = title(cb.birthday, d),
            date = d,
            start = null,
            end = null,
            source = EventSource.BIRTHDAY,
        )

        /** Contact id from a birthday UiEvent key ("bday:c<id>:<date>"). */
        fun contactId(e: UiEvent): Long? =
            if (e.source == EventSource.BIRTHDAY) e.key.split(':').getOrNull(1)?.removePrefix("c")?.toLongOrNull() else null
    }
}
