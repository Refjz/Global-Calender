package app.kalenderglobal.ui.month

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.holidays.HolidayType
import app.kalenderglobal.core.nlp.NaturalLanguageParser
import app.kalenderglobal.core.nlp.ParsedEvent
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.DeviceCalendarInfo
import app.kalenderglobal.data.EventSource
import app.kalenderglobal.data.L
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.data.UiEvent
import app.kalenderglobal.data.expand
import app.kalenderglobal.data.localId
import app.kalenderglobal.ads.Ads
import app.kalenderglobal.shared.expandShared
import app.kalenderglobal.shared.sharedRef
import app.kalenderglobal.ui.event.EditorResult
import app.kalenderglobal.ui.event.EventDraft
import app.kalenderglobal.ui.event.EventEditor
import app.kalenderglobal.ui.shift.ShiftBadge
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.formatTime
import app.kalenderglobal.ui.reportWrongDate
import app.kalenderglobal.ui.theme.holidayColor
import app.kalenderglobal.widget.Widgets
import app.kalenderglobal.data.BirthdayStore
import app.kalenderglobal.ui.prayer.prayerSummary
import app.kalenderglobal.ui.ramadan.ramadanSummary
import androidx.compose.material.icons.filled.NightsStay
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MonthScreen(
    app: KalenderApp,
    engine: CalendarEngine,
    onOpenSettings: () -> Unit,
    onOpenLongWeekends: () -> Unit,
    onOpenShift: () -> Unit,
    onOpenAgenda: () -> Unit,
    onOpenMeeting: () -> Unit,
    onOpenRamadan: () -> Unit,
    onOpenYear: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenShared: () -> Unit,
    jumpTo: LocalDate? = null,
    onJumped: () -> Unit = {},
) {
    val context = LocalContext.current
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val lang = L.lang
    val locale = Locale.getDefault()
    val today = LocalDate.now()

    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selectedText by rememberSaveable { mutableStateOf(today.toString()) }
    LaunchedEffect(jumpTo) {
        if (jumpTo != null) {
            selectedText = jumpTo.toString()
            monthText = YearMonth.from(jumpTo).toString()
            onJumped()
        }
    }
    val month = YearMonth.parse(monthText)
    val selected = LocalDate.parse(selectedText)
    fun goTo(ym: YearMonth) {
        if (ym.toString() != monthText) (context as? android.app.Activity)?.let { Ads.onMonthChanged(it) }
        monthText = ym.toString()
    }

    // Grid covers 6 weeks starting on the user's week start.
    val gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(engine.weekStart))
    val gridEnd = gridStart.plusDays(41)

    val localEvents by app.events.events.collectAsState()
    val sharedEvents by app.shared.events.collectAsState()
    var deviceEvents by remember { mutableStateOf(emptyList<UiEvent>()) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(gridStart, engine.settings.deviceSync, reload) {
        deviceEvents = if (engine.settings.deviceSync) {
            withContext(Dispatchers.IO) { app.deviceCalendar.events(gridStart, gridEnd) }
        } else emptyList()
    }
    val birthdayList by app.birthdays.list.collectAsState()
    val eventsByDate = remember(localEvents, sharedEvents, deviceEvents, birthdayList, gridStart, engine.settings.hijriOffset, engine.settings.birthdays) {
        val birthdays = if (engine.settings.birthdays) app.birthdays.events(gridStart, gridEnd) else emptyList()
        (localEvents.expand(gridStart, gridEnd, engine.settings.hijriOffset) +
            sharedEvents.expandShared(gridStart, gridEnd, engine.settings.hijriOffset) + deviceEvents + birthdays)
            .groupBy { it.date }
            .mapValues { (_, v) -> v.sortedWith(compareBy({ it.start != null }, { it.start })) }
    }

    var quickText by rememberSaveable { mutableStateOf("") }
    var draft by remember { mutableStateOf<EventDraft?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                                .replaceFirstChar { it.uppercase() } + " " + month.year,
                            fontWeight = FontWeight.Bold,
                        )
                        if (engine.altCalendars.any { it.id != "javanese" }) {
                            Text(
                                engine.altCalendars.filter { it.id != "javanese" }
                                    .mapNotNull { it.label(month.atDay(1), lang)?.long }
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { goTo(month.minusMonths(1)) }) { Icon(Icons.Default.ChevronLeft, null) }
                    IconButton(onClick = { goTo(month.plusMonths(1)) }) { Icon(Icons.Default.ChevronRight, null) }
                    IconButton(onClick = { goTo(YearMonth.from(today)); selectedText = today.toString() }) {
                        Icon(Icons.Default.Today, L.today)
                    }
                    IconButton(onClick = onOpenAgenda) { Icon(Icons.AutoMirrored.Filled.ViewList, L.t("Agenda", "Agenda")) }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, L.t("Lainnya", "More")) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (app.shared.available) {
                                DropdownMenuItem(
                                    text = { Text(L.t("Kalender bareng", "Shared calendars")) },
                                    leadingIcon = { Icon(Icons.Default.Group, null) },
                                    onClick = { menu = false; onOpenShared() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(L.t("Jadwal shift", "Shift schedule")) },
                                leadingIcon = { Icon(Icons.Default.Work, null) },
                                onClick = { menu = false; onOpenShift() },
                            )
                            if (engine.longWeekendsOn) {
                                DropdownMenuItem(
                                    text = { Text(L.longWeekends) },
                                    leadingIcon = { Icon(Icons.Default.BeachAccess, null) },
                                    onClick = { menu = false; onOpenLongWeekends() },
                                )
                            }
                            if (engine.ramadanOn) {
                                DropdownMenuItem(
                                    text = { Text(L.t("Jadwal Ramadan", "Ramadan times")) },
                                    leadingIcon = { Icon(Icons.Default.NightsStay, null) },
                                    onClick = { menu = false; onOpenRamadan() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(L.t("Kalender setahun & cetak", "Year calendar & print")) },
                                leadingIcon = { Icon(Icons.Default.CalendarMonth, null) },
                                onClick = { menu = false; onOpenYear() },
                            )
                            if (engine.prayerOn) {
                                DropdownMenuItem(
                                    text = { Text(L.t("Jadwal sholat", "Prayer times")) },
                                    leadingIcon = { Icon(Icons.Default.Mosque, null) },
                                    onClick = { menu = false; onOpenPrayer() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(L.t("Cari jam meeting", "Meeting time finder")) },
                                leadingIcon = { Icon(Icons.Default.Public, null) },
                                onClick = { menu = false; onOpenMeeting() },
                            )
                            DropdownMenuItem(
                                text = { Text(L.settings) },
                                leadingIcon = { Icon(Icons.Default.Settings, null) },
                                onClick = { menu = false; onOpenSettings() },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
              Column(Modifier.navigationBarsPadding().imePadding()) {
                Ads.Banner()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    fun submit() {
                        if (quickText.isBlank()) {
                            draft = EventDraft("", selected, LocalTime.of(9, 0), LocalTime.of(10, 0))
                            return
                        }
                        val parser = NaturalLanguageParser(dayFirst = engine.dayFirst)
                        val now = if (selected == today) LocalDateTime.now() else selected.atTime(8, 0)
                        val p = parser.parse(quickText, now)
                        draft = EventDraft(p.title.ifBlank { L.newEvent }, p.date, p.start, p.end, p.recurrence, p.reminderMinutes)
                    }
                    OutlinedTextField(
                        value = quickText,
                        onValueChange = { quickText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(L.quickAddHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        shape = RoundedCornerShape(24.dp),
                    )
                    IconButton(onClick = { submit() }) { Icon(Icons.AutoMirrored.Filled.Send, L.save) }
                }
              }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                MonthGrid(
                    engine = engine,
                    month = month,
                    gridStart = gridStart,
                    today = today,
                    selected = selected,
                    eventsByDate = eventsByDate,
                    onSelect = { d ->
                        selectedText = d.toString()
                        if (YearMonth.from(d) != month) goTo(YearMonth.from(d))
                    },
                    onSwipe = { dir -> goTo(month.plusMonths(dir.toLong())) },
                )
            }
            val countdowns = (localEvents + sharedEvents.map { it.event }).filter { it.countdown }
                .mapNotNull { e -> e.nextOn(today, engine.settings.hijriOffset)?.let { e to it } }
                .sortedBy { it.second }
                .take(3)
            val ramadanLine = if (engine.ramadanOn) ramadanSummary(engine, today) else null
            val prayerLine = prayerSummary(engine)
            if (engine.paydayOn || countdowns.isNotEmpty() || ramadanLine != null || prayerLine != null) {
                item {
                    FlowRow(
                        Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (engine.paydayOn) {
                            val n = engine.daysUntilPayday(today)
                            AssistChip(onClick = onOpenSettings, label = { Text("💰 " + L.paydayIn(n)) })
                        }
                        ramadanLine?.let { AssistChip(onClick = onOpenRamadan, label = { Text(it) }) }
                        prayerLine?.let { AssistChip(onClick = onOpenPrayer, label = { Text(it) }) }
                        countdowns.forEach { (e, d) ->
                            val n = java.time.temporal.ChronoUnit.DAYS.between(today, d)
                            AssistChip(
                                onClick = { selectedText = d.toString(); goTo(YearMonth.from(d)) },
                                label = {
                                    Text(
                                        "⏳ " + e.title + " · " + when (n) {
                                            0L -> L.t("hari ini!", "today!")
                                            1L -> L.t("besok", "tomorrow")
                                            else -> L.t("$n hari lagi", "in $n days")
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        selected.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    engine.altLabels(selected, lang).forEach {
                        Text(it.long, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            engine.settings.shift?.let { rot ->
                item {
                    val cur = rot.shiftOn(selected)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(
                            "🧑‍🏭 " + (cur?.let { if (it.isOff) it.name else "${it.name} ${it.start}–${it.end}" } ?: "–") +
                                if (rot.isOverridden(selected)) L.t(" (diubah)", " (changed)") else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rot.types.forEach { t ->
                                FilterChip(
                                    selected = cur?.code == t.code,
                                    onClick = { app.settings.update { it.copy(shift = rot.withOverride(selected, t.code)) } },
                                    label = { Text(t.name) },
                                    leadingIcon = { ShiftBadge(t, small = true) },
                                )
                            }
                            if (rot.isOverridden(selected)) {
                                TextButton(onClick = { app.settings.update { it.copy(shift = rot.withOverride(selected, null)) } }) {
                                    Text(L.t("Ikuti pola", "Follow pattern"))
                                }
                            }
                        }
                    }
                }
            }
            items(engine.holidaysOn(selected), key = { "h:${it.country}:${it.date}:${it.names}" }) { h ->
                val red = holidayColor()
                ListItem(
                    headlineContent = { Text(h.name(lang), color = if (h.isDayOff) red else Color.Unspecified) },
                    supportingContent = {
                        Text(
                            flag(h.country) + " " + when (h.type) {
                                HolidayType.PUBLIC -> L.t("Libur nasional", "Public holiday")
                                HolidayType.COLLECTIVE_LEAVE -> L.t("Cuti bersama", "Collective leave")
                                HolidayType.SUBSTITUTE -> L.t("Libur pengganti", "Substitute holiday")
                                HolidayType.OBSERVANCE -> L.t("Peringatan (bukan libur)", "Observance (not a day off)")
                            },
                        )
                    },
                    trailingContent = {
                        TextButton(onClick = {
                            reportWrongDate(context, h, app.packs.pack(h.country).version)
                        }) { Text(L.t("Salah?", "Wrong?")) }
                    },
                )
            }
            val dayEvents = eventsByDate[selected].orEmpty()
            if (dayEvents.isEmpty() && engine.holidaysOn(selected).isEmpty()) {
                item {
                    Text(
                        L.noEvents,
                        Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(dayEvents, key = { it.key }) { e ->
                EventRow(e, engine.use24h) {
                    val id = e.localId()
                    if (id != null) {
                        app.events.get(id)?.let { le ->
                            draft = EventDraft(
                                le.title, le.startDate,
                                le.start?.let(LocalTime::parse), le.end?.let(LocalTime::parse),
                                le.recurrence, le.reminderMinutes, localId = le.id, occurrence = e.date,
                                countdown = le.countdown,
                            )
                        }
                    } else if (e.source == EventSource.SHARED) {
                        val (spaceId, eventId, date) = e.sharedRef() ?: return@EventRow
                        val se = app.shared.find(spaceId, eventId) ?: return@EventRow
                        // A calendar that no longer syncs can't be edited; its screen explains why.
                        if (se.space.gone) onOpenShared() else {
                            val le = se.event
                            draft = EventDraft(
                                le.title, le.startDate,
                                le.start?.let(LocalTime::parse), le.end?.let(LocalTime::parse),
                                le.recurrence, le.reminderMinutes, localId = le.id, occurrence = date,
                                countdown = le.countdown, spaceId = spaceId, zone = le.zone,
                            )
                        }
                    } else if (e.source == EventSource.BIRTHDAY) {
                        // Contact birthday: open the contact.
                        BirthdayStore.contactId(e)?.let { cid ->
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, cid)),
                                )
                            }
                        }
                    } else {
                        // Device / Google Calendar event: open it in the calendar app.
                        e.key.split(':').getOrNull(1)?.toLongOrNull()?.let { evId ->
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, evId)),
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    draft?.let { d ->
        EventEditor(
            initial = d,
            engine = engine,
            calendars = remember(engine.settings.deviceSync) {
                if (engine.settings.deviceSync) app.deviceCalendar.calendars().filter { it.writable } else emptyList()
            },
            spaces = app.shared.spaces.collectAsState().value.filter { app.shared.available && !it.gone },
            onDismiss = { draft = null },
            onResult = { result ->
                when (result) {
                    is EditorResult.Save -> {
                        val x = result.draft
                        if (result.calendarId == null) {
                            val spaceId = result.spaceId
                            val local = x.localId?.takeIf { d.spaceId == null }?.let { app.events.get(it) }
                            val existing = if (d.spaceId != null) app.shared.find(d.spaceId, x.localId.orEmpty())?.event else local
                            val ev = LocalEvent(
                                id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                                title = x.title,
                                date = x.date.toString(),
                                start = x.start?.toString(),
                                end = x.end?.toString(),
                                recurrence = x.recurrence,
                                reminderMinutes = x.reminderMinutes,
                                exceptions = existing?.exceptions.orEmpty(),
                                countdown = x.countdown,
                                // Members may live in other time zones; an existing shared event keeps its own.
                                zone = if (spaceId == null || x.start == null) null else x.zone ?: ZoneId.systemDefault().id,
                            )
                            when {
                                spaceId != null -> {
                                    app.shared.save(spaceId, ev)
                                    if (local != null) app.events.delete(local.id) // moved into the shared calendar
                                    app.syncShared()
                                }
                                local != null -> app.events.update(ev)
                                else -> app.events.add(ev)
                            }
                            if (x.reminderMinutes != null && Build.VERSION.SDK_INT >= 33) {
                                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            app.deviceCalendar.insert(result.calendarId, x.title, x.date, x.start, x.end, x.recurrence, x.reminderMinutes)
                            app.settings.update { it.copy(targetCalendarId = result.calendarId) }
                            reload++
                        }
                        quickText = ""
                        selectedText = x.date.toString()
                        monthText = YearMonth.from(x.date).toString() // no ad right after saving
                    }
                    EditorResult.DeleteAll -> d.localId?.let { id ->
                        if (d.spaceId != null) { app.shared.delete(d.spaceId, id); app.syncShared() } else app.events.delete(id)
                    }
                    is EditorResult.DeleteOne -> d.localId?.let { id ->
                        if (d.spaceId != null) { app.shared.skipOccurrence(d.spaceId, id, result.date); app.syncShared() }
                        else app.events.skipOccurrence(id, result.date)
                    }
                }
                draft = null
                Widgets.refreshAll(context)
            },
        )
    }
}

@Composable
private fun MonthGrid(
    engine: CalendarEngine,
    month: YearMonth,
    gridStart: LocalDate,
    today: LocalDate,
    selected: LocalDate,
    eventsByDate: Map<LocalDate, List<UiEvent>>,
    onSelect: (LocalDate) -> Unit,
    onSwipe: (Int) -> Unit,
) {
    val locale = Locale.getDefault()
    val lang = L.lang
    val red = holidayColor()
    var drag by remember { mutableStateOf(0f) }
    Column(
        Modifier
            .padding(horizontal = 8.dp)
            .pointerInput(month) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (drag > 120) onSwipe(-1) else if (drag < -120) onSwipe(1)
                    },
                ) { _, amount -> drag += amount }
            },
    ) {
        val weekCol = 22.dp
        Row {
            if (engine.showWeekNumbers) Spacer(Modifier.width(weekCol))
            (0 until 7).forEach { i ->
                val dow: DayOfWeek = engine.weekStart.plus(i.toLong())
                Text(
                    dow.getDisplayName(TextStyle.SHORT, locale),
                    Modifier.weight(1f).padding(vertical = 6.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (dow == DayOfWeek.SUNDAY) red else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        (0 until 6).forEach { week ->
            Row(verticalAlignment = Alignment.Top) {
                if (engine.showWeekNumbers) {
                    val wk = gridStart.plusDays(week * 7L + 3).get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
                    Text(
                        "$wk",
                        Modifier.width(weekCol).padding(top = 10.dp),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                (0 until 7).forEach { col ->
                    val d = gridStart.plusDays((week * 7 + col).toLong())
                    val inMonth = YearMonth.from(d) == month
                    val holidays = engine.holidaysOn(d)
                    val isRed = engine.isRedDay(d)
                    val otherCountryHoliday = holidays.any { it.isDayOff && it.country != engine.settings.primaryCountry }
                    val alpha = if (inMonth) 1f else 0.38f
                    Column(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.78f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (d == selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            )
                            .clickable { onSelect(d) }
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .then(
                                    if (d == today) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                    else Modifier,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                d.dayOfMonth.toString(),
                                color = when {
                                    d == today -> MaterialTheme.colorScheme.onPrimary
                                    isRed -> red.copy(alpha = alpha)
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
                                },
                                fontWeight = if (holidays.any { it.isDayOff }) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 15.sp,
                            )
                        }
                        val shift = engine.settings.shift?.takeIf { engine.settings.showShiftInCalendar }?.shiftOn(d)
                        if (shift != null) {
                            Box(Modifier.padding(top = 1.dp)) { ShiftBadge(shift, small = true) }
                        }
                        engine.altLabels(d, lang).take(if (shift != null) 1 else 2).forEach { lbl ->
                            Text(
                                lbl.short,
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
                            if (holidays.any { it.type == HolidayType.COLLECTIVE_LEAVE }) Dot(red.copy(alpha = 0.5f))
                            if (otherCountryHoliday) Dot(MaterialTheme.colorScheme.tertiary)
                            eventsByDate[d].orEmpty().take(3).forEach { e ->
                                Dot(e.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Dot(c: Color) {
    Box(Modifier.size(5.dp).background(c, CircleShape))
}

@Composable
private fun EventRow(e: UiEvent, use24h: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Box(
                Modifier
                    .width(4.dp)
                    .height(36.dp)
                    .background(e.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
            )
        },
        headlineContent = { Text(e.title) },
        supportingContent = {
            val time = if (e.start == null) L.allDay
            else formatTime(e.start, use24h) + (e.end?.let { " – " + formatTime(it, use24h) } ?: "")
            Text(time + (e.calendarName?.let { " · $it" } ?: " · " + L.t("HP ini", "this phone")))
        },
        trailingContent = {
            Row {
                if (e.reminderMinutes != null) Text("🔔")
                if (e.recurring) Icon(Icons.Default.Repeat, L.t("Berulang", "Repeats"))
            }
        },
    )
}
