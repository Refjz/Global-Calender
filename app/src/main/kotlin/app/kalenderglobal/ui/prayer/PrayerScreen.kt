package app.kalenderglobal.ui.prayer

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.ramadan.DailyPrayers
import app.kalenderglobal.core.ramadan.Prayer
import app.kalenderglobal.core.ramadan.PrayerTimes
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.reminders.PrayerAlarms
import app.kalenderglobal.reminders.prayerName
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.formatTime
import app.kalenderglobal.ui.ramadan.CityPicker
import app.kalenderglobal.ui.ramadan.methodName
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Chip for the main screen: "🕌 Ashar 15:12 · 1 j 20 m lagi". */
fun prayerSummary(engine: CalendarEngine, now: LocalDateTime = LocalDateTime.now()): String? {
    if (!engine.prayerOn) return null
    val (p, at) = PrayerAlarms.next(engine, now) ?: return null
    val mins = Duration.between(now, at).toMinutes()
    val left = if (mins >= 60) L.t("${mins / 60} j ${mins % 60} m lagi", "in ${mins / 60}h ${mins % 60}m") else L.t("$mins menit lagi", "in $mins min")
    return "🕌 ${prayerName(p)} ${formatTime(at.toLocalTime(), engine.use24h)} · $left"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit) {
    val context = LocalContext.current
    val city = engine.ramadanCity
    val today = LocalDate.now(ZoneId.of(city.zone))
    val week: List<DailyPrayers> = remember(city) { (0L..6L).mapNotNull { PrayerTimes.dailyForCity(today.plusDays(it), city) } }
    val now = LocalDateTime.now(ZoneId.of(city.zone)).toLocalTime()
    var pickCity by remember { mutableStateOf(false) }
    val notifyOn = engine.settings.prayerNotify
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun t(x: java.time.LocalTime) = formatTime(x, engine.use24h)
    val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Jadwal sholat", "Prayer times")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
            actions = {
                IconButton(onClick = {
                    val d = week.firstOrNull() ?: return@IconButton
                    val text = buildString {
                        appendLine(L.t("Jadwal sholat", "Prayer times") + " · ${city.name} · ${d.date.format(dateFmt)}")
                        appendLine("Imsak ${t(d.imsak)}")
                        d.times.forEach { (p, x) -> appendLine("${prayerName(p)} ${t(x)}") }
                        append(L.t("Dari app Kalender Global", "From the Kalender Global app"))
                    }
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), L.share))
                }) { Icon(Icons.Default.Share, L.share) }
            },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AssistChip(onClick = { pickCity = true }, label = { Text("📍 ${flag(city.country)} ${city.name} · " + L.t("ganti kota", "change city")) })
            week.firstOrNull()?.let { d ->
                val next = d.next(now)?.first
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        d.times.forEach { (p, x) ->
                            val hl = p == next
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(if (hl) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(prayerName(p), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = if (hl) FontWeight.Bold else FontWeight.Normal)
                                Text(t(x), style = MaterialTheme.typography.titleLarge, fontWeight = if (hl) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L.t("Notifikasi waktu sholat", "Prayer time notifications"), style = MaterialTheme.typography.titleSmall)
                    Text(L.t("Pemberitahuan tepat di tiap waktu sholat", "A notification at each prayer time"), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = notifyOn, onCheckedChange = { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    app.settings.update { it.copy(prayerNotify = on) }
                    PrayerAlarms.reschedule(context)
                })
            }
            Text(L.t("7 hari ke depan", "Next 7 days"), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth()) {
                listOf(L.t("Tgl", "Date"), L.t("Subuh", "Fajr"), L.t("Dzuhur", "Dhuhr"), L.t("Ashar", "Asr"), "Maghrib", L.t("Isya", "Isha")).forEachIndexed { i, h ->
                    Text(h, Modifier.weight(if (i == 0) 1.5f else 1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
            }
            week.forEach { d ->
                Row(Modifier.fillMaxWidth()) {
                    Text(d.date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())), Modifier.weight(1.5f), style = MaterialTheme.typography.bodySmall)
                    listOf(d.subuh, d.dzuhur, d.ashar, d.maghrib, d.isya).forEach {
                        Text(t(it), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text(
                L.t(
                    "Dihitung dari posisi matahari (${methodName(city)}, Ashar mazhab Syafi'i). Bisa beda 1–2 menit dengan jadwal masjid setempat.",
                    "Calculated from the sun's position (${methodName(city)}, Shafi'i Asr). May differ by 1–2 minutes from your local mosque.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (pickCity) {
        CityPicker(
            current = city,
            onPick = { c -> app.settings.update { it.copy(ramadanCity = c.id) }; pickCity = false },
            onDismiss = { pickCity = false },
        )
    }
}
