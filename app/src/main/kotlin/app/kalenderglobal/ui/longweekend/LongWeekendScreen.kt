package app.kalenderglobal.ui.longweekend

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kalenderglobal.core.holidays.LongWeekend
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun range(lw: LongWeekend): String {
    val f = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
    return "${lw.start.format(f)} – ${lw.end.format(f)}"
}

private fun shareText(year: Int, list: List<LongWeekend>, lang: String): String = buildString {
    appendLine("🏖️ Long weekend $year")
    list.forEach { lw ->
        append("• ${range(lw)} (${lw.length} ${L.days})")
        if (lw.leaveDays.isNotEmpty()) append(" · ${L.takeLeave} ${lw.leaveDays.joinToString { it.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())) }}")
        appendLine()
    }
    appendLine()
    append(L.t("Dibuat dengan Kalender Global", "Made with Kalender Global"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LongWeekendScreen(engine: CalendarEngine, onOpenLeave: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val lang = L.lang
    val thisYear = LocalDate.now().year
    var year by rememberSaveable { mutableIntStateOf(thisYear) }
    val all = remember(engine, year) { engine.longWeekends(year) }
    val upcoming = all.filter { year != thisYear || !it.end.isBefore(LocalDate.now()) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("${L.longWeekends} $year") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
            actions = {
                IconButton(onClick = {
                    val text = shareText(year, upcoming, lang)
                    val uri = ShareImage.longWeekends(context, year, engine.primary.country, upcoming, lang)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        if (uri != null) {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } else type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(send, L.share))
                }) { Icon(Icons.Default.Share, L.share) }
            },
        )
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(thisYear, thisYear + 1).forEach { y ->
                        FilterChip(selected = y == year, onClick = { year = y }, label = { Text("$y") })
                    }
                    AssistChip(onClick = onOpenLeave, label = { Text(L.t("🏖️ Rencanakan cuti", "🏖️ Plan my leave")) })
                }
            }
            if (upcoming.isEmpty()) {
                item { Text(L.t("Belum ada data libur untuk tahun ini.", "No holiday data for this year yet.")) }
            }
            items(upcoming, key = { "${it.start}-${it.end}-${it.leaveDays}" }) { lw ->
                val free = lw.leaveDays.isEmpty()
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (free) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${lw.length} ${L.days}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(range(lw), style = MaterialTheme.typography.titleSmall)
                        Text(lw.holidays.map { it.name(lang) }.distinct().joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (free) "✅ " + L.freeLong
                            else "📝 " + L.takeLeave + ": " + lw.leaveDays.joinToString {
                                it.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault()))
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
