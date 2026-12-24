package app.kalenderglobal.ui.shift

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.shift.ShiftPresets
import app.kalenderglobal.core.shift.ShiftReport
import app.kalenderglobal.core.shift.ShiftRotation
import app.kalenderglobal.core.shift.ShiftType
import app.kalenderglobal.core.shift.WorkHours
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ShiftBadge(type: ShiftType, small: Boolean = false) {
    Box(
        Modifier
            .background(Color(type.color).copy(alpha = if (type.isOff) 0.35f else 1f), RoundedCornerShape(4.dp))
            .padding(horizontal = if (small) 3.dp else 6.dp, vertical = if (small) 0.dp else 2.dp),
    ) {
        Text(type.code, color = Color.White, fontSize = if (small) 9.sp else 13.sp, fontWeight = FontWeight.Bold, lineHeight = if (small) 10.sp else 16.sp)
    }
}

private fun hours(min: Long): String {
    val h = min / 60
    val m = min % 60
    return if (m == 0L) "$h" + L.t(" jam", " h") else "$h:${"%02d".format(m)}" + L.t(" jam", " h")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShiftScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit) {
    val s by app.settings.state.collectAsState()
    val context = LocalContext.current
    val rotation = s.shift
    val lang = L.lang
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    var pickAnchorFor by remember { mutableStateOf<String?>(null) } // preset id, or "restart"
    var editType by remember { mutableStateOf<ShiftType?>(null) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthText)

    fun save(r: ShiftRotation?) = app.settings.update { it.copy(shift = r) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.t("Jadwal shift", "Shift schedule")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (rotation == null) {
                Text(
                    L.t("Pilih pola shift kamu", "Pick your shift pattern"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    L.t(
                        "Isi sekali, kalender terisi berbulan-bulan. Jam kerja, lembur, dan jam malam dihitung otomatis.",
                        "Set it once and months of shifts fill in. Hours, overtime and night hours are counted for you.",
                    ),
                )
                ShiftPresets.all.forEach { p ->
                    val preview = p.build(today)
                    Card(Modifier.fillMaxWidth().clickable { pickAnchorFor = p.id }) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(p.displayName(lang), style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                preview.cycle.forEach { c -> preview.type(c)?.let { ShiftBadge(it) } }
                            }
                            Text(
                                preview.types.filter { !it.isOff }.joinToString(" · ") { "${it.code} ${it.start}–${it.end}" },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            } else {
                val todayShift = rotation.shiftOn(today)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(L.today, style = MaterialTheme.typography.labelLarge)
                            Text(
                                todayShift?.let { if (it.isOff) it.name else "${it.name} ${it.start}–${it.end}" } ?: "–",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            val nextWork = (1L..30L).map { today.plusDays(it) }.firstOrNull { rotation.shiftOn(it)?.isOff == false }
                            nextWork?.let { d ->
                                val t = rotation.shiftOn(d)!!
                                Text(
                                    L.t("Berikutnya: ", "Next: ") + d.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)) + " · ${t.name} ${t.start}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        todayShift?.let { ShiftBadge(it) }
                    }
                }

                // Monthly hours
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthText = month.minusMonths(1).toString() }) { Icon(Icons.Default.ChevronLeft, null) }
                    Text(
                        month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.uppercase() } + " " + month.year,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = { monthText = month.plusMonths(1).toString() }) { Icon(Icons.Default.ChevronRight, null) }
                }
                val holidays = remember(engine, month) {
                    engine.holidaysOfYear(month.year).filterValues { hs -> hs.any { it.isDayOff && it.country == s.primaryCountry } }.keys
                }
                val sum = remember(rotation, month, holidays) {
                    WorkHours.summarize(rotation, month.atDay(1), month.atEndOfMonth(), holidays, engine.weekStart)
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatRow(L.t("Jumlah shift", "Shifts"), "${sum.shifts}")
                        StatRow(L.t("Jam kerja", "Hours worked"), hours(sum.workedMinutes))
                        StatRow(L.t("Lembur (> ${rotation.weeklyOvertimeThresholdHours} jam/minggu)", "Overtime (> ${rotation.weeklyOvertimeThresholdHours} h/week)"), hours(sum.overtimeMinutes))
                        StatRow(L.t("Jam malam (22–06)", "Night hours (22–06)"), hours(sum.nightMinutes))
                        StatRow(L.t("Kerja di tanggal merah", "Worked on public holidays"), hours(sum.holidayMinutes))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rotation.types.forEach { t ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ShiftBadge(t, small = true)
                                    Text(" ${sum.countByCode[t.code] ?: 0}×", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // Overtime pay estimate (PP 35/2021) and export.
                val report = remember(rotation, month, holidays) {
                    ShiftReport.days(rotation, month.atDay(1), month.atEndOfMonth(), holidays, engine.weekStart)
                }
                val pay = remember(rotation, report) { ShiftReport.pay(rotation, report) }
                var wageText by remember(rotation.monthlyWage) { mutableStateOf(rotation.monthlyWage?.toString().orEmpty()) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(L.t("Hitung upah lembur", "Overtime pay"), style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = wageText,
                            onValueChange = { v ->
                                wageText = v.filter(Char::isDigit).take(12)
                                save(rotation.copy(monthlyWage = wageText.toLongOrNull()?.takeIf { it > 0 }))
                            },
                            label = { Text(L.t("Gaji per bulan", "Monthly wage")) },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (pay != null) {
                            StatRow(L.t("Upah per jam (gaji/173)", "Hourly wage (wage/173)"), ShiftExport.money(pay.hourlyWage.toLong()))
                            StatRow(L.t("Lembur hari kerja", "Weekday overtime"), hours(pay.weekdayOvertimeMinutes))
                            StatRow(L.t("Kerja di tanggal merah", "Holiday work"), hours(pay.holidayMinutes))
                            StatRow(L.t("Perkiraan upah lembur", "Estimated overtime pay"), ShiftExport.money(pay.total))
                        }
                        Text(
                            L.t(
                                "Aturan PP 35/2021: lembur 1,5× jam pertama, 2× jam berikutnya; tanggal merah 2× (8 jam pertama), 3×, lalu 4×. Perkiraan saja, aturan perusahaan bisa beda.",
                                "Indonesia's PP 35/2021: 1.5× the first overtime hour, then 2×; public holidays 2× (first 8 h), 3×, then 4×. Estimate only.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                ShiftExport.share(context, ShiftExport.pdf(context, month, rotation, report, pay), "application/pdf", "Shift $month")
                            }) { Text(L.t("Ekspor PDF", "Export PDF")) }
                            OutlinedButton(onClick = {
                                ShiftExport.share(context, ShiftExport.csv(context, month, report), "text/csv", "Shift $month")
                            }) { Text(L.t("Ekspor CSV / Excel", "Export CSV / Excel")) }
                        }
                    }
                }

                HorizontalDivider()
                Text(L.t("Pola (ketuk untuk ganti)", "Pattern (tap to change)"), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rotation.cycle.forEachIndexed { i, code ->
                        val t = rotation.type(code)!!
                        Box(Modifier.clickable {
                            val idx = rotation.types.indexOfFirst { it.code == code }
                            val nextCode = rotation.types[(idx + 1) % rotation.types.size].code
                            save(rotation.copy(cycle = rotation.cycle.toMutableList().also { it[i] = nextCode }))
                        }) { ShiftBadge(t) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { save(rotation.copy(cycle = rotation.cycle + rotation.types.last().code)) }) {
                        Text(L.t("+ hari", "+ day"))
                    }
                    OutlinedButton(
                        enabled = rotation.cycle.size > 1,
                        onClick = { save(rotation.copy(cycle = rotation.cycle.dropLast(1))) },
                    ) { Text(L.t("− hari", "− day")) }
                }
                Text(
                    L.t("Panjang siklus: ${rotation.cycle.size} hari", "Cycle length: ${rotation.cycle.size} days"),
                    style = MaterialTheme.typography.bodySmall,
                )

                Text(L.t("Jenis shift (ketuk untuk ubah jam)", "Shift types (tap to edit times)"), style = MaterialTheme.typography.titleMedium)
                rotation.types.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clickable { editType = t }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ShiftBadge(t)
                        Text(t.name, Modifier.weight(1f))
                        Text(
                            if (t.isOff) L.t("libur", "off") else "${t.start}–${t.end}" + if (t.breakMinutes > 0) " (−${t.breakMinutes}m)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.t("Batas lembur per minggu", "Weekly overtime threshold"), Modifier.weight(1f))
                    IconButton(onClick = { save(rotation.copy(weeklyOvertimeThresholdHours = (rotation.weeklyOvertimeThresholdHours - 1).coerceAtLeast(1))) }) {
                        Icon(Icons.Default.Remove, "-")
                    }
                    Text("${rotation.weeklyOvertimeThresholdHours}")
                    IconButton(onClick = { save(rotation.copy(weeklyOvertimeThresholdHours = rotation.weeklyOvertimeThresholdHours + 1)) }) {
                        Icon(Icons.Default.Add, "+")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.t("Tampilkan di kalender", "Show in calendar"), Modifier.weight(1f))
                    Switch(checked = s.showShiftInCalendar, onCheckedChange = { on -> app.settings.update { it.copy(showShiftInCalendar = on) } })
                }
                Text(
                    L.t(
                        "Tukar shift atau cuti di satu tanggal: buka tanggalnya di kalender, lalu pilih shift-nya.",
                        "Swapping one day or taking leave: open that date in the calendar and pick the shift.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { pickAnchorFor = "restart" }, modifier = Modifier.fillMaxWidth()) {
                    Text(L.t("Atur ulang hari pertama pola", "Reset the pattern's first day"))
                }
                TextButton(onClick = { save(null) }) { Text(L.t("Hapus jadwal shift", "Remove shift schedule")) }
            }
        }
    }

    pickAnchorFor?.let { which ->
        val state = rememberDatePickerState(initialSelectedDateMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickAnchorFor = null },
            confirmButton = {
                TextButton(onClick = {
                    val d = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: today
                    if (which == "restart") rotation?.let { save(it.copy(anchor = d.toString(), overrides = emptyMap())) }
                    else ShiftPresets.byId(which)?.let { save(it.build(d)) }
                    pickAnchorFor = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickAnchorFor = null }) { Text(L.cancel) } },
        ) {
            Column {
                Text(
                    L.t("Tanggal shift pertama di pola (hari ke-1)", "Date of the pattern's first shift (day 1)"),
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                DatePicker(state)
            }
        }
    }

    editType?.let { t ->
        var name by remember(t) { mutableStateOf(t.name) }
        var start by remember(t) { mutableStateOf(t.start ?: "") }
        var end by remember(t) { mutableStateOf(t.end ?: "") }
        var brk by remember(t) { mutableStateOf(t.breakMinutes.toString()) }
        fun valid(x: String) = x.isBlank() || runCatching { LocalTime.parse(x.padStart(5, '0')) }.isSuccess
        AlertDialog(
            onDismissRequest = { editType = null },
            title = { Text(t.code) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(L.t("Nama", "Name")) }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(start, { start = it }, label = { Text(L.t("Mulai", "Start")) }, placeholder = { Text("07:00") }, singleLine = true, isError = !valid(start), modifier = Modifier.weight(1f))
                        OutlinedTextField(end, { end = it }, label = { Text(L.t("Selesai", "End")) }, placeholder = { Text("15:00") }, singleLine = true, isError = !valid(end), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(brk, { brk = it.filter(Char::isDigit) }, label = { Text(L.t("Istirahat (menit, tidak dibayar)", "Unpaid break (min)")) }, singleLine = true)
                    Text(L.t("Kosongkan jam untuk hari libur.", "Leave times empty for a day off."), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = valid(start) && valid(end) && (start.isBlank() == end.isBlank()), onClick = {
                    val r = s.shift ?: return@TextButton
                    val nt = t.copy(
                        name = name.ifBlank { t.name },
                        start = start.takeIf { it.isNotBlank() }?.padStart(5, '0'),
                        end = end.takeIf { it.isNotBlank() }?.padStart(5, '0'),
                        breakMinutes = brk.toIntOrNull() ?: 0,
                    )
                    save(r.copy(types = r.types.map { if (it.code == t.code) nt else it }))
                    editType = null
                }) { Text(L.save) }
            },
            dismissButton = { TextButton(onClick = { editType = null }) { Text(L.cancel) } },
        )
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
