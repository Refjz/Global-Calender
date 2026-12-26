package app.kalenderglobal.ui.ramadan

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.kalenderglobal.core.ramadan.Cities
import app.kalenderglobal.core.ramadan.City
import app.kalenderglobal.core.ramadan.FastingTimes
import app.kalenderglobal.core.ramadan.PrayerTimes
import app.kalenderglobal.core.ramadan.Ramadan
import app.kalenderglobal.core.ramadan.RamadanPeriod
import app.kalenderglobal.data.AppSettings
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.formatTime
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Today's line for the main screen: "Ramadan day 12 · Imsak 04:28 · Iftar 18:22", or a countdown before it starts. */
fun ramadanSummary(engine: CalendarEngine, today: LocalDate = LocalDate.now()): String? {
    val r = Ramadan.currentOrNext(today, engine.settings.hijriOffset) ?: return null
    val city = engine.ramadanCity
    return if (today in r) {
        val t = PrayerTimes.forCity(today, city) ?: return null
        L.t("🌙 Ramadan hari ke-${r.dayNumber(today)}", "🌙 Ramadan day ${r.dayNumber(today)}") +
            " · Imsak " + formatTime(t.imsak, engine.use24h) +
            " · " + L.t("Buka ", "Iftar ") + formatTime(t.maghrib, engine.use24h)
    } else {
        val days = ChronoUnit.DAYS.between(today, r.first)
        if (days > 60) null else L.t("🌙 Ramadan $days hari lagi", "🌙 Ramadan in $days days")
    }
}

/** Imsakiyah: imsak, Subuh and Maghrib for every day of this (or the next) Ramadan, for a chosen city. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RamadanScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    val city = engine.ramadanCity
    val period: RamadanPeriod? = remember(engine.settings.hijriOffset) { Ramadan.currentOrNext(today, engine.settings.hijriOffset) }
    val rows: List<FastingTimes> = remember(period, city) { period?.days.orEmpty().mapNotNull { PrayerTimes.forCity(it, city) } }
    var pickCity by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM", locale)
    fun t(x: java.time.LocalTime) = formatTime(x, engine.use24h)

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Jadwal Ramadan", "Ramadan times") + (period?.let { " ${it.hijriYear} H" } ?: "")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
            actions = {
                if (period != null) IconButton(onClick = {
                    val text = buildString {
                        appendLine(L.t("Jadwal imsakiyah", "Ramadan timetable") + " ${period.hijriYear} H · ${city.name}")
                        appendLine(L.t("Tgl · Imsak · Subuh · Maghrib", "Date · Imsak · Fajr · Maghrib"))
                        rows.forEachIndexed { i, r ->
                            appendLine("${i + 1}. ${r.date.format(dateFmt)} · ${t(r.imsak)} · ${t(r.subuh)} · ${t(r.maghrib)}")
                        }
                        append(L.t("Dari app Kalender Global", "From the Kalender Global app"))
                    }
                    context.startActivity(
                        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), L.share),
                    )
                }) { Icon(Icons.Default.Share, L.share) }
            },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Column(Modifier.padding(16.dp)) {
                    AssistChip(onClick = { pickCity = true }, label = { Text("📍 ${flag(city.country)} ${city.name} · " + L.t("ganti kota", "change city")) })
                    if (period == null) {
                        Text(L.t("Tanggal Ramadan tidak tersedia.", "Ramadan dates aren't available."))
                    } else {
                        val days = ChronoUnit.DAYS.between(today, period.first)
                        Text(
                            if (today in period) L.t("Hari ke-${period.dayNumber(today)} dari ${period.days.size}", "Day ${period.dayNumber(today)} of ${period.days.size}")
                            else L.t("Mulai ${period.first.format(dateFmt)} ($days hari lagi)", "Starts ${period.first.format(dateFmt)} (in $days days)"),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        rows.firstOrNull { it.date == today }?.let { r ->
                            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                Row(Modifier.padding(16.dp)) {
                                    Big(L.t("Imsak", "Imsak"), t(r.imsak), Modifier.weight(1f))
                                    Big(L.t("Subuh", "Fajr"), t(r.subuh), Modifier.weight(1f))
                                    Big(L.t("Buka", "Iftar"), t(r.maghrib), Modifier.weight(1f))
                                }
                            }
                        }
                        Text(
                            L.t(
                                "Dihitung dari posisi matahari (${methodName(city)}). Awal Ramadan mengikuti kalender Hijriah + penyesuaian di Pengaturan; tunggu pengumuman resmi. Bisa beda 1–2 menit dengan jadwal masjid setempat.",
                                "Calculated from the sun's position (${methodName(city)}). The start follows the Hijri calendar plus your adjustment in Settings; wait for the official announcement. May differ by 1–2 minutes from your local mosque.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                HorizontalDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val s = engine.settings
                    fun change(on: Boolean, block: (AppSettings) -> AppSettings) {
                        if (on && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        app.settings.update(block) // the app reschedules its alarms on every settings change
                    }
                    SwitchLine(
                        L.t("Notifikasi sahur", "Sahur notification"),
                        L.t("${s.sahurMinutes} menit sebelum imsak, selama Ramadan", "${s.sahurMinutes} min before imsak, during Ramadan"),
                        s.sahurNotify,
                    ) { on -> change(on) { it.copy(sahurNotify = on) } }
                    if (s.sahurNotify) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 45, 60, 90).forEach { m ->
                                FilterChip(
                                    selected = s.sahurMinutes == m,
                                    onClick = { app.settings.update { it.copy(sahurMinutes = m) } },
                                    label = { Text(L.t("$m menit", "$m min")) },
                                )
                            }
                        }
                    }
                    SwitchLine(
                        L.t("Notifikasi buka puasa", "Iftar notification"),
                        L.t("Tepat saat Maghrib di ${city.name}", "At Maghrib in ${city.name}"),
                        s.bukaNotify,
                    ) { on -> change(on) { it.copy(bukaNotify = on) } }
                }
                HorizontalDivider()
                RowLine(L.t("Hari", "Day"), L.t("Tanggal", "Date"), "Imsak", L.t("Subuh", "Fajr"), "Maghrib", header = true)
            }
            items(rows, key = { it.date.toString() }) { r ->
                RowLine(
                    "${period?.dayNumber(r.date) ?: ""}",
                    r.date.format(dateFmt),
                    t(r.imsak), t(r.subuh), t(r.maghrib),
                    highlight = r.date == today,
                )
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp)) }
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

internal fun methodName(c: City) = when (c.method) {
    app.kalenderglobal.core.ramadan.PrayerMethod.KEMENAG -> "Kemenag RI"
    app.kalenderglobal.core.ramadan.PrayerMethod.JAKIM -> "JAKIM/MUIS"
    app.kalenderglobal.core.ramadan.PrayerMethod.UMM_AL_QURA -> "Umm al-Qura"
    app.kalenderglobal.core.ramadan.PrayerMethod.MWL -> "Muslim World League"
}

@Composable
private fun SwitchLine(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Big(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RowLine(day: String, date: String, imsak: String, subuh: String, maghrib: String, header: Boolean = false, highlight: Boolean = false) {
    val weight = if (header || highlight) FontWeight.Bold else FontWeight.Normal
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (highlight) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(day, Modifier.width(32.dp), fontWeight = weight)
        Text(date, Modifier.weight(1.4f), fontWeight = weight)
        Text(imsak, Modifier.weight(1f), fontWeight = weight)
        Text(subuh, Modifier.weight(1f), fontWeight = weight)
        Text(maghrib, Modifier.weight(1f), fontWeight = weight)
    }
}

@Composable
internal fun CityPicker(current: City, onPick: (City) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Pilih kota", "Choose a city")) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text(L.t("Cari kota", "Search city")) })
                val list = Cities.ALL.filter { q.isBlank() || it.name.contains(q.trim(), ignoreCase = true) }
                LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                    items(list, key = { it.id }) { c ->
                        Text(
                            "${flag(c.country)} ${c.name}",
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(c) }
                                .background(if (c.id == current.id) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, RoundedCornerShape(8.dp))
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L.cancel) } },
    )
}
