package app.kalenderglobal.ui.leave

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.holidays.LongWeekend
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.data.LocalEvent
import app.kalenderglobal.rating.RatingPrompt
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val MAX_LEAVE = 30

private fun range(b: LongWeekend): String {
    val f = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
    return "${b.start.format(f)} – ${b.end.format(f)}"
}

/** Leave days as short ranges: "8–11 Mar, 15 Mar". */
private fun leaveText(days: List<LocalDate>): String {
    val f = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    val groups = mutableListOf<MutableList<LocalDate>>()
    days.forEach { d -> if (groups.lastOrNull()?.last()?.plusDays(1) == d) groups.last() += d else groups += mutableListOf(d) }
    return groups.joinToString(", ") { g ->
        when {
            g.size == 1 -> g[0].format(f)
            g.first().month == g.last().month -> "${g.first().dayOfMonth}–${g.last().format(f)}"
            else -> "${g.first().format(f)} – ${g.last().format(f)}"
        }
    }
}

/** "I have N days of leave": which dates give the longest time off. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LeavePlannerScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit) {
    val context = LocalContext.current
    val lang = L.lang
    val today = LocalDate.now()
    val leave = engine.settings.leaveLeft
    // From November on most people are planning next year.
    var year by rememberSaveable { mutableIntStateOf(if (today.monthValue >= 11) today.year + 1 else today.year) }
    var single by rememberSaveable { mutableStateOf(false) }
    val from = maxOf(today.plusDays(1), LocalDate.of(year, 1, 1))
    val to = LocalDate.of(year, 12, 31)
    val hasData = remember(engine, year) { engine.hasHolidayData(year) }
    val breaks = remember(engine, year, single, leave) {
        val planner = engine.leavePlanner(year)
        if (single) planner.longest(leave, from, to) else planner.spread(leave, from, to)
    }
    val saved by app.events.events.collectAsState()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Perencana cuti", "Leave planner")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
            actions = {
                if (breaks.isNotEmpty()) IconButton(onClick = {
                    val text = buildString {
                        appendLine(L.t("🏖️ Rencana cuti $year", "🏖️ Leave plan $year"))
                        breaks.forEach { b ->
                            appendLine("• ${range(b)}: " + L.t("libur ${b.length} hari, cuti ${leaveText(b.leaveDays)}", "${b.length} days off, take ${leaveText(b.leaveDays)}"))
                        }
                        append(L.t("Dibuat dengan Kalender Global", "Made with Kalender Global"))
                    }
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), L.share))
                }) { Icon(Icons.Default.Share, L.share) }
            },
        )
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(L.t("Sisa cuti", "Leave days left"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        fun set(n: Int) = app.settings.update { it.copy(leaveLeft = n.coerceIn(1, MAX_LEAVE)) }
                        IconButton(onClick = { set(leave - 1) }, enabled = leave > 1) { Icon(Icons.Default.Remove, L.t("Kurangi", "Less")) }
                        Text("$leave ${L.days}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { set(leave + 1) }, enabled = leave < MAX_LEAVE) { Icon(Icons.Default.Add, L.t("Tambah", "More")) }
                    }
                    if (engine.settings.primaryCountry == "ID") {
                        Text(
                            L.t(
                                "Di banyak kantor, cuti bersama memotong jatah cuti tahunan. Isi sisa setelah dipotong.",
                                "Many Indonesian employers take collective leave out of your annual leave. Enter what's left after that.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(today.year, today.year + 1).forEach { y ->
                            FilterChip(selected = y == year, onClick = { year = y }, label = { Text("$y") })
                        }
                        FilterChip(selected = !single, onClick = { single = false }, label = { Text(L.t("Beberapa kali libur", "Several breaks")) })
                        FilterChip(selected = single, onClick = { single = true }, label = { Text(L.t("Satu libur panjang", "One long break")) })
                    }
                    if (!hasData) {
                        Text(L.t("Belum ada data libur untuk tahun ini.", "No holiday data for this year yet."))
                    } else if (breaks.isEmpty()) {
                        Text(L.t("Belum ada tanggal yang pas. Coba tambah sisa cuti atau pilih tahun lain.", "No good dates found. Try more leave days or another year."))
                    } else if (single) {
                        Text(L.t("Pilihan terpanjang dengan $leave hari cuti:", "Longest options with $leave leave days:"), style = MaterialTheme.typography.titleSmall)
                    } else {
                        val used = breaks.sumOf { it.leaveDays.size }
                        Text(
                            L.t(
                                "Ambil $used hari cuti → ${breaks.sumOf { it.length }} hari libur dalam ${breaks.size} kali" + if (used < leave) " (sisa ${leave - used})" else "",
                                "Take $used leave days → ${breaks.sumOf { it.length }} days off in ${breaks.size} breaks" + if (used < leave) " (${leave - used} left)" else "",
                            ),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
            if (hasData) items(breaks, key = { "${it.start}-${it.end}" }) { b ->
                val title = L.t("🏖️ Libur (cuti ${b.leaveDays.size} hari)", "🏖️ Time off (${b.leaveDays.size} days' leave)")
                val isSaved = saved.any { it.date == b.start.toString() && it.endDate == b.end.toString() && it.title.startsWith("🏖️") }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${b.length} ${L.days}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(range(b), style = MaterialTheme.typography.titleSmall)
                        val names = b.holidays.map { it.name(lang) }.distinct()
                        if (names.isNotEmpty()) Text(names.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        Text(
                            "📝 " + L.t("Cuti ${b.leaveDays.size} hari: ", "Take ${b.leaveDays.size}: ") + leaveText(b.leaveDays),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        TextButton(enabled = !isSaved, onClick = {
                            app.events.add(LocalEvent(title = title, date = b.start.toString(), endDate = b.end.toString()))
                            Toast.makeText(context, L.t("Tersimpan di kalender.", "Saved to your calendar."), Toast.LENGTH_SHORT).show()
                            (context as? Activity)?.let(RatingPrompt::maybeAsk)
                        }) { Text(if (isSaved) L.t("✅ Tersimpan", "✅ Saved") else L.t("Simpan ke kalender", "Save to calendar")) }
                    }
                }
            }
            item {
                Text(
                    L.t("Dihitung dari akhir pekan dan tanggal merah negara utamamu.", "Based on your main country's weekends and public holidays."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
