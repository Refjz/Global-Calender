package app.kalenderglobal.ui.event

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kalenderglobal.core.recurrence.Freq
import app.kalenderglobal.core.recurrence.Recurrence
import app.kalenderglobal.core.shared.Space
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.DeviceCalendarInfo
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.formatTime
import app.kalenderglobal.ui.theme.holidayColor
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Editable event fields, shared by quick add, new events and edits. */
data class EventDraft(
    val title: String,
    val date: LocalDate,
    val start: LocalTime?,
    val end: LocalTime?,
    val recurrence: Recurrence? = null,
    val reminderMinutes: Int? = null,
    /** Set when editing an existing local event. */
    val localId: String? = null,
    /** The occurrence that was tapped, for "delete only this date". */
    val occurrence: LocalDate? = null,
    /** Show a countdown chip on the main screen. */
    val countdown: Boolean = false,
    /** Shared calendar the event is in; [localId] is then its id there. */
    val spaceId: String? = null,
    /** Time zone of a shared event's times; null = this phone's. */
    val zone: String? = null,
)

sealed interface EditorResult {
    /** Goes to a device calendar, a shared calendar, or (both null) stays on this phone. */
    data class Save(val draft: EventDraft, val calendarId: Long?, val spaceId: String? = null) : EditorResult
    data object DeleteAll : EditorResult
    data class DeleteOne(val date: LocalDate) : EditorResult
}

private val REMINDER_CHOICES = listOf<Int?>(null, 0, 10, 30, 60, 24 * 60)

private fun reminderLabel(m: Int?): String = when (m) {
    null -> L.t("Tanpa pengingat", "No reminder")
    0 -> L.t("Saat mulai", "At start")
    in 1..59 -> L.t("$m menit sebelum", "$m min before")
    in 60..1439 -> L.t("${m / 60} jam sebelum", "${m / 60} h before")
    else -> L.t("${m / 1440} hari sebelum", "${m / 1440} day before")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventEditor(
    initial: EventDraft,
    engine: CalendarEngine,
    calendars: List<DeviceCalendarInfo>,
    spaces: List<Space>,
    onDismiss: () -> Unit,
    onResult: (EditorResult) -> Unit,
) {
    val locale = Locale.getDefault()
    val lang = L.lang
    var d by remember { mutableStateOf(initial) }
    var target by remember {
        mutableStateOf(
            if (initial.localId != null) null
            else engine.settings.targetCalendarId?.takeIf { id -> calendars.any { it.id == id } },
        )
    }
    var space by remember { mutableStateOf(initial.spaceId) }
    var pickDate by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.localId == null) L.newEvent else L.t("Ubah acara", "Edit event")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(d.title, { d = d.copy(title = it) }, label = { Text(L.eventTitle) }, singleLine = true)

                OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("📅 " + d.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)))
                }
                engine.holidaysOn(d.date).filter { it.isDayOff }.forEach {
                    Text("⚠️ " + it.name(lang), color = holidayColor(), style = MaterialTheme.typography.bodySmall)
                }
                engine.settings.shift?.shiftOn(d.date)?.let { s ->
                    if (!s.isOff) Text(
                        "🧑‍🏭 " + L.t("Kamu shift ", "You're on shift ") + "${s.name} ${s.start}–${s.end}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.allDay, Modifier.weight(1f))
                    Switch(checked = d.start == null, onCheckedChange = { allDay ->
                        d = if (allDay) d.copy(start = null, end = null)
                        else d.copy(start = LocalTime.of(9, 0), end = LocalTime.of(10, 0))
                    })
                }
                val start = d.start
                if (start != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickStart = true }, modifier = Modifier.weight(1f)) {
                            Text(formatTime(start, engine.use24h))
                        }
                        OutlinedButton(onClick = { pickEnd = true }, modifier = Modifier.weight(1f)) {
                            Text(d.end?.let { formatTime(it, engine.use24h) } ?: "–")
                        }
                    }
                }

                if (start != null && initial.zone != null && initial.zone != ZoneId.systemDefault().id) {
                    Text(
                        "🌐 " + L.t("Tanggal dan jam di sini memakai waktu ${initial.zone}", "Date and time here are in ${initial.zone} time"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Text(L.t("Ulangi", "Repeat"), style = MaterialTheme.typography.labelLarge)
                val freq = d.recurrence?.freq
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        null to L.t("Tidak", "Never"),
                        Freq.DAILY to L.t("Harian", "Daily"),
                        Freq.WEEKLY to L.t("Mingguan", "Weekly"),
                        Freq.MONTHLY to L.t("Bulanan", "Monthly"),
                        Freq.YEARLY to L.t("Tahunan", "Yearly"),
                        Freq.YEARLY_HIJRI to L.t("Tahunan Hijriah", "Yearly (Hijri)"),
                    ).forEach { (f, label) ->
                        FilterChip(
                            selected = freq == f,
                            onClick = {
                                d = d.copy(
                                    recurrence = f?.let {
                                        if (it == Freq.WEEKLY) Recurrence(it, byDays = listOf(d.date.dayOfWeek.value)) else Recurrence(it)
                                    },
                                )
                            },
                            label = { Text(label) },
                        )
                    }
                }
                val rec = d.recurrence
                if (rec != null && rec.freq == Freq.WEEKLY) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..7).forEach { dow ->
                            val on = dow in rec.byDays
                            FilterChip(
                                selected = on,
                                onClick = {
                                    val days = if (on) rec.byDays - dow else rec.byDays + dow
                                    if (days.isNotEmpty()) d = d.copy(recurrence = rec.copy(byDays = days.sorted()))
                                },
                                label = {
                                    Text(java.time.DayOfWeek.of(dow).getDisplayName(java.time.format.TextStyle.SHORT, locale))
                                },
                            )
                        }
                    }
                }
                if (rec != null) {
                    Text(rec.describe(lang), style = MaterialTheme.typography.bodySmall)
                    if (rec.freq == Freq.YEARLY_HIJRI && target != null) {
                        Text(
                            L.t(
                                "Ulangan Hijriah hanya tersimpan di HP ini (Google Calendar tidak mendukung).",
                                "Hijri repeats are kept on this phone only (Google Calendar can't store them).",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = holidayColor(),
                        )
                    }
                }

                Text(L.t("Pengingat", "Reminder"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    REMINDER_CHOICES.forEach { m ->
                        FilterChip(selected = d.reminderMinutes == m, onClick = { d = d.copy(reminderMinutes = m) }, label = { Text(reminderLabel(m)) })
                    }
                }

                if (target == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(L.t("Hitung mundur", "Countdown"))
                            Text(
                                L.t("Tampilkan \"⏳ N hari lagi\" di layar utama", "Show \"⏳ N days to go\" on the main screen"),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = d.countdown, onCheckedChange = { d = d.copy(countdown = it) })
                    }
                }

                // A new event can go anywhere; one on this phone can still move to a shared calendar.
                val isNew = initial.localId == null
                if (initial.spaceId != null) {
                    spaces.firstOrNull { it.me == initial.spaceId }?.let {
                        Text(L.t("Kalender bareng: ", "Shared calendar: ") + it.name, style = MaterialTheme.typography.bodySmall)
                    }
                } else if (spaces.isNotEmpty() || (isNew && calendars.isNotEmpty())) {
                    Text(L.saveTo, style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { target = null; space = null }) {
                        RadioButton(target == null && space == null, { target = null; space = null })
                        Text(L.onThisPhone)
                    }
                    spaces.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { target = null; space = s.me }) {
                            RadioButton(space == s.me, { target = null; space = s.me })
                            Box(Modifier.size(10.dp).background(Color(s.color), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(s.name + " · " + L.t("bareng", "shared"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (isNew) calendars.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { target = c.id; space = null }) {
                            RadioButton(target == c.id, { target = c.id; space = null })
                            Box(Modifier.size(10.dp).background(Color(c.color), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (initial.localId != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text(L.delete, color = holidayColor()) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val keepLocal = d.recurrence?.freq == Freq.YEARLY_HIJRI
                onResult(EditorResult.Save(d.copy(title = d.title.ifBlank { L.newEvent }), if (keepLocal) null else target, space))
            }) { Text(L.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.cancel) } },
    )

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = d.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val nd = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        val r = d.recurrence
                        d = d.copy(
                            date = nd,
                            recurrence = if (r != null && r.freq == Freq.WEEKLY && r.byDays == listOf(d.date.dayOfWeek.value)) {
                                r.copy(byDays = listOf(nd.dayOfWeek.value))
                            } else r,
                        )
                    }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(L.cancel) } },
        ) { DatePicker(state) }
    }
    if (pickStart || pickEnd) {
        val current = (if (pickStart) d.start else d.end) ?: LocalTime.of(9, 0)
        val state = rememberTimePickerState(current.hour, current.minute, is24Hour = engine.use24h)
        AlertDialog(
            onDismissRequest = { pickStart = false; pickEnd = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(state.hour, state.minute)
                    d = if (pickStart) {
                        // Keep the same length when the start moves.
                        val len = d.start?.let { s -> d.end?.let { e -> java.time.Duration.between(s, e) } }
                        d.copy(start = t, end = len?.takeIf { !it.isNegative }?.let { t.plus(it) } ?: t.plusHours(1))
                    } else d.copy(end = t)
                    pickStart = false; pickEnd = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickStart = false; pickEnd = false }) { Text(L.cancel) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(L.t("Hapus acara?", "Delete event?")) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onResult(EditorResult.DeleteAll) }) {
                    Text(if (initial.recurrence != null) L.t("Semua jadwal", "All occurrences") else L.delete)
                }
            },
            dismissButton = {
                val occ = initial.occurrence
                if (initial.recurrence != null && occ != null) {
                    TextButton(onClick = { confirmDelete = false; onResult(EditorResult.DeleteOne(occ)) }) {
                        Text(L.t("Hanya tanggal ini", "This date only"))
                    }
                } else {
                    TextButton(onClick = { confirmDelete = false }) { Text(L.cancel) }
                }
            },
        )
    }
}
