package app.kalenderglobal.ui.month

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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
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
import app.kalenderglobal.data.toUi
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.formatTime
import app.kalenderglobal.ui.reportWrongDate
import app.kalenderglobal.ui.theme.holidayColor
import app.kalenderglobal.widget.AgendaWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthScreen(
    app: KalenderApp,
    engine: CalendarEngine,
    onOpenSettings: () -> Unit,
    onOpenLongWeekends: () -> Unit,
) {
    val context = LocalContext.current
    val lang = L.lang
    val locale = Locale.getDefault()
    val today = LocalDate.now()

    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selectedText by rememberSaveable { mutableStateOf(today.toString()) }
    val month = YearMonth.parse(monthText)
    val selected = LocalDate.parse(selectedText)
    fun goTo(ym: YearMonth) { monthText = ym.toString() }

    // Grid covers 6 weeks starting on the user's week start.
    val gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(engine.weekStart))
    val gridEnd = gridStart.plusDays(41)

    val localEvents by app.events.events.collectAsState()
    var deviceEvents by remember { mutableStateOf(emptyList<UiEvent>()) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(gridStart, engine.settings.deviceSync, reload) {
        deviceEvents = if (engine.settings.deviceSync) {
            withContext(Dispatchers.IO) { app.deviceCalendar.events(gridStart, gridEnd) }
        } else emptyList()
    }
    val eventsByDate = remember(localEvents, deviceEvents) {
        (localEvents.map { it.toUi() } + deviceEvents)
            .groupBy { it.date }
            .mapValues { (_, v) -> v.sortedWith(compareBy({ it.start != null }, { it.start })) }
    }

    var quickText by rememberSaveable { mutableStateOf("") }
    var draft by remember { mutableStateOf<ParsedEvent?>(null) }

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
                    if (engine.longWeekendsOn) {
                        IconButton(onClick = onOpenLongWeekends) { Icon(Icons.Default.BeachAccess, L.longWeekends) }
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, L.settings) }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    fun submit() {
                        if (quickText.isBlank()) return
                        val parser = NaturalLanguageParser(dayFirst = engine.dayFirst)
                        val now = if (selected == today) LocalDateTime.now() else selected.atTime(8, 0)
                        val p = parser.parse(quickText, now)
                        draft = p.copy(title = p.title.ifBlank { L.newEvent })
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
            if (engine.paydayOn) {
                item {
                    val n = engine.daysUntilPayday(today)
                    AssistChip(onClick = onOpenSettings, label = { Text("💰 " + L.paydayIn(n)) }, modifier = Modifier.padding(horizontal = 16.dp))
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
                    if (e.source == EventSource.LOCAL) {
                        app.events.delete(e.key.removePrefix("local:"))
                        AgendaWidget.refreshAll(context)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    draft?.let { d ->
        DraftDialog(
            draft = d,
            engine = engine,
            calendars = remember(engine.settings.deviceSync) {
                if (engine.settings.deviceSync) app.deviceCalendar.calendars().filter { it.writable } else emptyList()
            },
            onDismiss = { draft = null },
            onSave = { title, calendarId ->
                if (calendarId == null) {
                    app.events.add(
                        LocalEvent(title = title, date = d.date.toString(), start = d.start?.toString(), end = d.end?.toString()),
                    )
                } else {
                    app.deviceCalendar.insert(calendarId, title, d.date, d.start, d.end)
                    app.settings.update { it.copy(targetCalendarId = calendarId) }
                    reload++
                }
                draft = null
                quickText = ""
                selectedText = d.date.toString()
                goTo(YearMonth.from(d.date))
                AgendaWidget.refreshAll(context)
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
        Row {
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
            Row {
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
                        engine.altLabels(d, lang).take(2).forEach { lbl ->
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
private fun EventRow(e: UiEvent, use24h: Boolean, onDelete: () -> Unit) {
    ListItem(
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
            if (e.source == EventSource.LOCAL) {
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, L.delete) }
            }
        },
    )
}

@Composable
private fun DraftDialog(
    draft: ParsedEvent,
    engine: CalendarEngine,
    calendars: List<DeviceCalendarInfo>,
    onDismiss: () -> Unit,
    onSave: (String, Long?) -> Unit,
) {
    var title by remember { mutableStateOf(draft.title) }
    var target by remember {
        mutableStateOf(engine.settings.targetCalendarId?.takeIf { id -> calendars.any { it.id == id } })
    }
    val locale = Locale.getDefault()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.newEvent) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(L.eventTitle) }, singleLine = true)
                Text(
                    "📅 " + draft.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)),
                )
                val start = draft.start
                Text(
                    "🕒 " + if (start == null) L.allDay
                    else formatTime(start, engine.use24h) + (draft.end?.let { " – " + formatTime(it, engine.use24h) } ?: ""),
                )
                engine.holidaysOn(draft.date).filter { it.isDayOff }.forEach {
                    Text("⚠️ " + it.name(L.lang), color = holidayColor(), style = MaterialTheme.typography.bodySmall)
                }
                if (calendars.isNotEmpty()) {
                    Text(L.saveTo, style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { target = null }) {
                        RadioButton(target == null, { target = null })
                        Text(L.onThisPhone)
                    }
                    calendars.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { target = c.id }) {
                            RadioButton(target == c.id, { target = c.id })
                            Box(Modifier.size(10.dp).background(Color(c.color), CircleShape).border(0.dp, Color.Transparent, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text("${c.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title.ifBlank { L.newEvent }, target) }) { Text(L.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.cancel) } },
    )
}
