package app.kalenderglobal.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.data.UiEvent
import app.kalenderglobal.data.expand
import app.kalenderglobal.shared.expandShared
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.formatTime
import app.kalenderglobal.ui.theme.holidayColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface Row {
    val date: LocalDate
    data class Header(override val date: LocalDate) : Row
    data class Holiday(override val date: LocalDate, val title: String, val country: String, val dayOff: Boolean) : Row
    data class Event(override val date: LocalDate, val e: UiEvent) : Row
}

/** Upcoming days as a list, with search across events and holidays. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit, onOpenDate: (LocalDate) -> Unit) {
    val lang = L.lang
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()
    val from = if (searching) today.minusYears(1) else today
    val to = if (searching) today.plusYears(1) else today.plusDays(90)

    val local by app.events.events.collectAsState()
    val shared by app.shared.events.collectAsState()
    var device by remember { mutableStateOf(emptyList<UiEvent>()) }
    LaunchedEffect(searching, engine.settings.deviceSync) {
        device = if (engine.settings.deviceSync) withContext(Dispatchers.IO) { app.deviceCalendar.events(from, to) } else emptyList()
    }

    val birthdayList by app.birthdays.list.collectAsState()
    val rows = remember(local, shared, device, birthdayList, query, engine) {
        val q = query.trim().lowercase()
        val birthdays = if (engine.settings.birthdays) app.birthdays.events(from, to) else emptyList()
        val events = (local.expand(from, to, engine.settings.hijriOffset) + shared.expandShared(from, to, engine.settings.hijriOffset) + device + birthdays)
            .filter { q.isEmpty() || it.title.lowercase().contains(q) }
            .groupBy { it.date }
        val holidays = (from.year..to.year).flatMap { engine.holidaysOfYear(it).values.flatten() }
            .filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            .filter { q.isEmpty() || it.name(lang).lowercase().contains(q) }
            .groupBy { it.date }
        (events.keys + holidays.keys).sorted().flatMap { d ->
            listOf<Row>(Row.Header(d)) +
                holidays[d].orEmpty().map { Row.Holiday(d, it.name(lang), it.country, it.isDayOff) } +
                events[d].orEmpty().sortedWith(compareBy({ it.start != null }, { it.start })).map { Row.Event(d, it) }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Agenda", "Agenda")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(L.t("Cari acara atau hari libur", "Search events or holidays")) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
            )
            if (rows.isEmpty()) {
                Text(
                    if (searching) L.t("Tidak ketemu.", "Nothing found.") else L.t("90 hari ke depan masih kosong.", "Nothing in the next 90 days."),
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn {
                items(rows, key = { r ->
                    when (r) {
                        is Row.Header -> "h:${r.date}"
                        is Row.Holiday -> "hol:${r.date}:${r.country}:${r.title}"
                        is Row.Event -> "e:${r.e.key}"
                    }
                }) { r ->
                    when (r) {
                        is Row.Header -> Text(
                            (if (r.date == today) L.today + " · " else "") +
                                r.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)),
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDate(r.date) }
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (engine.isRedDay(r.date)) holidayColor() else MaterialTheme.colorScheme.primary,
                        )
                        is Row.Holiday -> ListItem(
                            headlineContent = { Text(r.title, color = if (r.dayOff) holidayColor() else Color.Unspecified) },
                            supportingContent = { Text(flag(r.country)) },
                            modifier = Modifier.clickable { onOpenDate(r.date) },
                        )
                        is Row.Event -> ListItem(
                            leadingContent = {
                                Box(
                                    Modifier.width(4.dp).height(32.dp)
                                        .background(r.e.color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
                                )
                            },
                            headlineContent = { Text(r.e.title) },
                            supportingContent = {
                                Text(r.e.start?.let { s -> formatTime(s, engine.use24h) + (r.e.end?.let { " – " + formatTime(it, engine.use24h) } ?: "") } ?: L.allDay)
                            },
                            modifier = Modifier.clickable { onOpenDate(r.date) },
                        )
                    }
                }
            }
        }
    }
}
