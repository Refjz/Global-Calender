package app.kalenderglobal.ui.meeting

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.detect.CountryDetector
import app.kalenderglobal.core.meeting.MeetingPlanner
import app.kalenderglobal.core.meeting.Participant
import app.kalenderglobal.core.meeting.Slot
import app.kalenderglobal.core.meeting.Zones
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.formatTime
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val COUNTRY_ZONE = mapOf(
    "ID" to "Asia/Jakarta", "JP" to "Asia/Tokyo", "US" to "America/New_York", "DE" to "Europe/Berlin", "SA" to "Asia/Riyadh",
)

private fun cityOf(zoneId: String): String =
    Zones.common.firstOrNull { it.second == zoneId }?.first ?: zoneId.substringAfterLast('/').replace('_', ' ')

/** Meeting time finder across time zones (working hours, weekends and holidays per person). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MeetingScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val s by app.settings.state.collectAsState()
    val here = ZoneId.systemDefault()
    val zones = s.meetingZones.ifEmpty {
        (listOf(here.id) + s.countries.mapNotNull { COUNTRY_ZONE[it] }).distinct().let { if (it.size < 2) it + "Europe/London" else it }
    }
    fun saveZones(z: List<String>) = app.settings.update { it.copy(meetingZones = z.distinct()) }

    var dayText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val day = LocalDate.parse(dayText)
    var lengthMin by rememberSaveable { mutableIntStateOf(30) }
    var adding by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }

    val people = remember(zones, engine, day) {
        zones.map { z ->
            val country = CountryDetector.countryForTimeZone(z)?.takeIf { it in app.packs.supportedCountries }
            Participant(
                label = cityOf(z),
                zone = ZoneId.of(z),
                weekend = Zones.weekendFor(z),
                holidays = country?.let { engine.dayOffHolidays(it, day.minusDays(1), day.plusDays(1)) }.orEmpty(),
            )
        }
    }
    val slots = remember(people, day, lengthMin) { MeetingPlanner.slots(day, here, people, Duration.ofMinutes(lengthMin.toLong())) }
    val best = remember(people, day, lengthMin) { MeetingPlanner.best(day, here, people, Duration.ofMinutes(lengthMin.toLong())) }

    fun describe(slot: Slot): String = people.joinToString("\n") { p ->
        val t = slot.start.withZoneSameInstant(p.zone)
        "${p.label}: " + t.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)) + " " + formatTime(t.toLocalTime(), engine.use24h)
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Cari jam meeting", "Meeting time finder")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { dayText = day.minusDays(1).toString() }) { Icon(Icons.Default.ChevronLeft, null) }
                Text(
                    day.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", locale)),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { dayText = day.plusDays(1).toString() }) { Icon(Icons.Default.ChevronRight, null) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30, 60, 90).forEach { m ->
                    FilterChip(selected = lengthMin == m, onClick = { lengthMin = m }, label = { Text(L.t("$m menit", "$m min")) })
                }
            }

            // Timeline: one row per person, 24 cells for the organiser's day.
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    people.forEachIndexed { i, p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.width(92.dp)) {
                                Text(p.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val nowThere = java.time.ZonedDateTime.now(p.zone)
                                Text(formatTime(nowThere.toLocalTime(), engine.use24h), style = MaterialTheme.typography.bodySmall)
                            }
                            Row(Modifier.weight(1f)) {
                                (0 until 24).forEach { h ->
                                    val t = day.atStartOfDay(here).plusHours(h.toLong())
                                    val working = p.isWorking(t)
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(18.dp)
                                            .padding(horizontal = 0.5.dp)
                                            .background(
                                                if (working) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(2.dp),
                                            ),
                                    )
                                }
                            }
                            if (zones.size > 2 || i > 0) {
                                IconButton(onClick = { saveZones(zones - zones[i]) }) { Icon(Icons.Default.Close, L.remove) }
                            }
                        }
                    }
                    Row {
                        Box(Modifier.width(92.dp))
                        listOf(0, 6, 12, 18).forEach { h ->
                            Text("$h", Modifier.weight(1f), fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    Text(
                        L.t("Jam di baris atas mengikuti zona waktumu (${cityOf(here.id)}).", "Hours follow your time zone (${cityOf(here.id)})."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            OutlinedButton(onClick = { adding = true }) {
                Icon(Icons.Default.Add, null)
                Text(L.t(" Tambah kota", " Add city"))
            }

            Text(L.t("Waktu terbaik", "Best times"), style = MaterialTheme.typography.titleMedium)
            if (best.none { it.everyone }) {
                val next = MeetingPlanner.nextDayForEveryone(day.plusDays(1), here, people, Duration.ofMinutes(lengthMin.toLong()))
                Text(
                    L.t("Tidak ada jam yang pas untuk semua di hari ini.", "No time suits everyone on this day.") +
                        (next?.let { " " + L.t("Coba ", "Try ") + it.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)) + "." } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                next?.let { n -> TextButton(onClick = { dayText = n.toString() }) { Text(L.t("Lihat hari itu", "Go to that day")) } }
            }
            best.forEach { slot ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (slot.everyone) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            formatTime(slot.start.toLocalTime(), engine.use24h) + " – " + formatTime(slot.end.toLocalTime(), engine.use24h) +
                                "  ·  ${slot.available}/${slot.total} " + L.t("orang", "people"),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(describe(slot), style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = {
                                val local = slot.start.withZoneSameInstant(here)
                                app.events.add(
                                    LocalEvent(
                                        title = L.t("Meeting", "Meeting") + " (" + people.joinToString(", ") { it.label } + ")",
                                        date = local.toLocalDate().toString(),
                                        start = local.toLocalTime().toString(),
                                        end = slot.end.withZoneSameInstant(here).toLocalTime().toString(),
                                        reminderMinutes = 10,
                                    ),
                                )
                                saved = local.toLocalDate().toString()
                            }) { Text(L.t("Simpan", "Save")) }
                            TextButton(onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, L.t("Usul jam meeting:\n", "Proposed meeting time:\n") + describe(slot))
                                }
                                context.startActivity(Intent.createChooser(send, L.share))
                            }) { Text(L.share) }
                        }
                    }
                }
            }
            saved?.let { Text("✅ " + L.t("Tersimpan di kalender ($it)", "Saved to your calendar ($it)")) }
            Text(
                L.t(
                    "Jam kerja dianggap 09:00–17:00, dengan akhir pekan dan tanggal merah tiap negara.",
                    "Assumes 09:00–17:00 working hours, with each country's weekend and public holidays.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (adding) {
        var q by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(L.t("Tambah kota", "Add city")) },
            text = {
                Column {
                    OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Tokyo, London…") })
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(Zones.common.filter { it.first.contains(q, ignoreCase = true) && it.second !in zones }) { (city, zone) ->
                            val c = CountryDetector.countryForTimeZone(zone)
                            Text(
                                (c?.let { flag(it) + " " } ?: "") + city,
                                Modifier.fillMaxWidth().clickable { saveZones(zones + zone); adding = false }.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { adding = false }) { Text(L.cancel) } },
        )
    }
}
