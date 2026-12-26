package app.kalenderglobal.ui.event

import app.kalenderglobal.KalenderApp
import app.kalenderglobal.data.LocalEvent
import java.util.UUID

enum class SaveOutcome {
    ON_PHONE,
    IN_CALENDAR,
    /** The phone's calendar (Google Calendar) refused the event, so it was kept on this phone instead. */
    FELL_BACK_TO_PHONE,
}

/** Saves an edited event to the chosen calendar, or on this phone when [calendarId] is null. Never loses the event. */
fun saveDraft(app: KalenderApp, x: EventDraft, calendarId: Long?): SaveOutcome {
    if (calendarId != null &&
        app.deviceCalendar.insert(calendarId, x.title, x.date, x.start, x.end, x.recurrence, x.reminderMinutes, x.endDate) != null
    ) {
        app.settings.update { it.copy(targetCalendarId = calendarId) }
        return SaveOutcome.IN_CALENDAR
    }
    val existing = x.localId?.let(app.events::get)
    val ev = LocalEvent(
        id = existing?.id ?: UUID.randomUUID().toString(),
        title = x.title,
        date = x.date.toString(),
        start = x.start?.toString(),
        end = x.end?.toString(),
        recurrence = x.recurrence,
        reminderMinutes = x.reminderMinutes,
        exceptions = existing?.exceptions.orEmpty(),
        countdown = x.countdown,
        endDate = x.endDate?.toString(),
    )
    if (existing != null) app.events.update(ev) else app.events.add(ev)
    return if (calendarId == null) SaveOutcome.ON_PHONE else SaveOutcome.FELL_BACK_TO_PHONE
}
