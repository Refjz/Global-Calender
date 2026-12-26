package app.kalenderglobal.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.ads.Ads
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.onboarding.ModuleCard
import app.kalenderglobal.billing.Premium
import app.kalenderglobal.data.AutoBackup
import app.kalenderglobal.data.Backup
import app.kalenderglobal.rating.RatingPrompt
import app.kalenderglobal.data.PackRepository
import android.widget.Toast
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(app: KalenderApp, engine: CalendarEngine, onRunSetup: () -> Unit, onBack: () -> Unit) {
    val s by app.settings.state.collectAsState()
    val lang = L.lang
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    // Backup & restore through the system file picker (Drive, Downloads, USB…): no extra permission needed.
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(Backup.exportJson(app).toByteArray()) } }.isSuccess
            }
            toast(if (ok) L.t("Backup tersimpan. Simpan file ini di Drive atau kirim ke HP baru.", "Backup saved. Keep it in Drive or send it to your new phone.") else L.t("Gagal menyimpan backup.", "Couldn't save the backup."))
        }
    }
    val autoBackup by app.autoBackup.state.collectAsState()
    val pickAutoBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { app.autoBackup.enable(uri) }
            toast(
                when {
                    !ok -> L.t("Lokasi ini tidak bisa dipakai. Coba pilih Google Drive.", "This location can't be used. Try Google Drive.")
                    app.autoBackup.state.value.onDrive -> L.t("Backup otomatis ke Google Drive aktif.", "Automatic backup to Google Drive is on.")
                    else -> L.t("Backup otomatis aktif, tapi filenya bukan di Google Drive.", "Automatic backup is on, but the file isn't in Google Drive.")
                },
            )
        }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()
            }?.let { text -> runCatching { Backup.importJson(app, text) }.getOrNull() }
            toast(if (n != null) L.t("Dipulihkan: $n acara + pengaturan.", "Restored $n events and your settings.") else L.t("File ini bukan backup Kalender Global.", "This isn't a Kalender Global backup."))
        }
    }
    val exportIcs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(Backup.exportIcs(app).toByteArray()) } }.isSuccess
            }
            toast(if (ok) L.t("File .ics tersimpan. Bisa dibuka di Google Calendar, Outlook, atau iPhone.", "Saved. Open the .ics in Google Calendar, Outlook or on an iPhone.") else L.t("Gagal menyimpan.", "Couldn't save."))
        }
    }
    val importIcs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()
            }?.let { text -> runCatching { Backup.importIcs(app, text) }.getOrNull() }
            toast(if (r != null && r.added > 0) L.t("${r.added} acara ditambahkan.", "${r.added} events added.") +
                (if (r.simplified > 0) L.t(" ${r.simplified} acara punya pola ulangan yang belum didukung, jadi hanya tanggal pertamanya yang masuk.", " ${r.simplified} repeat in a way that isn't supported yet, so only their first date was added.") else "")
            else L.t("Tidak ada acara yang bisa dibaca di file ini.", "No events found in this file."))
        }
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) app.settings.update { it.copy(birthdays = true) }
    }
    val lastChecked by app.packs.lastChecked.collectAsState()
    var checking by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) {
            app.settings.update { it.copy(deviceSync = true, targetCalendarId = app.deviceCalendar.calendars().firstOrNull { c -> c.writable }?.id) }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(L.settings) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.back) } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val activity = LocalContext.current as? android.app.Activity
            Card(Modifier.padding(bottom = 4.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (Premium.active) {
                        Text(L.t("⭐ Premium aktif", "⭐ Premium"), style = MaterialTheme.typography.titleMedium)
                        Text(L.t("Bebas iklan, tema warna, dan widget kalender bulan. Makasih udah dukung Kalender Global!", "No ads, colour themes and the month widget. Thanks for supporting Kalender Global!"), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(L.t("⭐ Premium: hapus iklan", "⭐ Premium: remove ads"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            L.t("Bayar sekali: bebas iklan selamanya, 7 warna tema + mode hitam AMOLED, dan widget kalender bulan. Berlaku di semua HP dengan akun Google yang sama.", "Pay once: no ads forever, 7 colour themes + pure black mode, and the month calendar widget. Works on every phone with the same Google account."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                if (activity == null || !Premium.buy(activity)) {
                                    toast(L.t("Pembelian belum tersedia. Coba lagi nanti.", "Purchase isn't available right now. Try again later."))
                                }
                            }) { Text(Premium.price?.let { L.t("Beli · $it", "Buy · $it") } ?: L.t("Beli", "Buy")) }
                            TextButton(onClick = {
                                Premium.refresh()
                                toast(L.t("Mengecek pembelian…", "Checking purchases…"))
                            }) { Text(L.t("Pulihkan pembelian", "Restore purchase")) }
                        }
                    }
                }
            }

            Text(L.t("Tema", "Theme"), style = MaterialTheme.typography.titleMedium)
            ThemePicker(
                accent = s.themeAccent,
                mode = s.themeMode,
                premium = Premium.active,
                onPick = { a, m -> app.settings.update { it.copy(themeAccent = a, themeMode = m) } },
                onLocked = { toast(L.t("Tema warna khusus Premium. Beli di kartu Premium di atas.", "Colour themes are a Premium feature. Buy it in the Premium card above.")) },
            )

            Text(L.countries, style = MaterialTheme.typography.titleMedium)
            s.countries.forEach { c ->
                ModuleCard(
                    pack = app.packs.pack(c),
                    lang = lang,
                    isOn = { s.isOn(c, it) },
                    onToggle = { id, on -> app.settings.update { it.toggle(c, id, on) } },
                )
                if (c != s.primaryCountry) {
                    TextButton(onClick = {
                        app.settings.update { st -> st.copy(extraCountries = st.extraCountries - c, modules = st.modules.filterNot { it.startsWith("$c:") }.toSet()) }
                    }) { Text(L.remove + " " + flag(c)) }
                }
            }
            Text(L.addCountry, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                app.packs.supportedCountries.filter { it !in s.countries }.forEach { c ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            app.settings.update { st ->
                                st.copy(
                                    extraCountries = st.extraCountries + c,
                                    modules = st.modules + app.packs.pack(c).defaultModules().map { "$c:$it" },
                                )
                            }
                        },
                        label = { Text("${flag(c)} ${app.packs.pack(c).displayName(lang)}") },
                    )
                }
                if (s.primaryCountry == "XX" || app.packs.supportedCountries.size > 1) {
                    Text(
                        L.t("Negara utama: ", "Main country: ") + flag(s.primaryCountry) + " " + app.packs.pack(s.primaryCountry).displayName(lang),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            TextButton(onClick = onRunSetup) {
                Text(L.t("Ulangi pengaturan awal", "Run setup again"))
            }
            HorizontalDivider()

            Text(L.weekStartsOn, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    null to L.t("Ikuti negara", "Follow country"),
                    "monday" to L.t("Senin", "Monday"),
                    "sunday" to L.t("Minggu", "Sunday"),
                    "saturday" to L.t("Sabtu", "Saturday"),
                ).forEach { (v, label) ->
                    FilterChip(selected = s.weekStart == v, onClick = { app.settings.update { it.copy(weekStart = v) } }, label = { Text(label) })
                }
            }

            if (engine.altCalendars.any { it.id == "hijri" }) {
                Stepper(
                    title = L.hijriOffset,
                    value = s.hijriOffset,
                    format = { if (it > 0) "+$it" else "$it" },
                    onChange = { v -> app.settings.update { it.copy(hijriOffset = v.coerceIn(-2, 2)) } },
                )
                Text(
                    L.t(
                        "Dasar perhitungan Umm al-Qura. Di Indonesia awal bulan sering beda 1 hari karena rukyat.",
                        "Based on Umm al-Qura. Local moon sighting can differ by a day.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (engine.paydayOn) {
                Stepper(
                    title = L.payday,
                    value = s.paydayDay,
                    format = { L.t("tanggal $it", "day $it") },
                    onChange = { v -> app.settings.update { it.copy(paydayDay = v.coerceIn(1, 31)) } },
                )
            }
            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L.syncOn, style = MaterialTheme.typography.titleMedium)
                    Text(L.t("Termasuk Google Calendar, tanpa login di app ini.", "Includes Google Calendar, no sign-in in this app."), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = s.deviceSync, onCheckedChange = { on ->
                    if (on && !app.deviceCalendar.hasPermission()) {
                        permission.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                    } else {
                        app.settings.update { it.copy(deviceSync = on) }
                    }
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L.t("Ulang tahun dari kontak", "Birthdays from contacts"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        L.t("Dibaca langsung dari kontak HP, tidak disalin ke mana pun.", "Read from your phone's contacts; never copied anywhere."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = s.birthdays, onCheckedChange = { on ->
                    if (on && !app.birthdays.hasPermission()) contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                    else app.settings.update { it.copy(birthdays = on) }
                })
            }
            if (s.birthdays) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.t("Ingatkan sehari sebelumnya", "Remind me the day before"), Modifier.weight(1f))
                    Switch(checked = s.birthdayReminder, onCheckedChange = { on -> app.settings.update { it.copy(birthdayReminder = on) } })
                }
            }
            HorizontalDivider()

            Text(L.t("Backup & pindah HP", "Backup & moving phones"), style = MaterialTheme.typography.titleMedium)
            Text(
                L.t(
                    "Backup berisi semua acara di HP ini plus pengaturan (negara, shift, gajian). Pulihkan di HP baru.",
                    "The backup holds every event on this phone plus your settings (countries, shifts, payday). Restore it on your new phone.",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            val stamp = LocalDate.now().toString()
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    fun pick() = pickAutoBackup.launch("kalender-global-auto-backup.json")
                    Text(L.t("Backup otomatis ke Google Drive", "Automatic backup to Google Drive"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            !autoBackup.enabled -> L.t(
                                "Pilih Google Drive sebagai lokasi file sekali saja. Setelah itu tiap perubahan tersimpan sendiri. App ini hanya bisa membuka file itu, bukan isi Drive lainnya.",
                                "Pick Google Drive as the file's location once. After that every change is saved by itself. This app can only open that one file, nothing else in your Drive.",
                            )
                            autoBackup.broken -> L.t("⚠️ Backup berhenti: filenya tidak bisa ditulis lagi. Pilih lokasinya sekali lagi.", "⚠️ Backups stopped: the file can't be written any more. Pick its location again.")
                            else -> L.t("Terakhir tersimpan: ", "Last saved: ") + Instant.ofEpochMilli(autoBackup.lastOk).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)) +
                                if (autoBackup.onDrive) "" else L.t(". File ini bukan di Google Drive, jadi bisa ikut hilang kalau HP rusak.", ". This file isn't in Google Drive, so it could be lost with the phone.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!autoBackup.enabled) Button(onClick = { pick() }) { Text(L.t("Aktifkan", "Turn on")) }
                        else {
                            if (autoBackup.broken || !autoBackup.onDrive) Button(onClick = { pick() }) { Text(L.t("Pilih lokasi", "Pick location")) }
                            if (!autoBackup.broken) OutlinedButton(onClick = {
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { app.autoBackup.run() }
                                    toast(if (r == AutoBackup.Result.SAVED) L.t("Backup tersimpan.", "Backup saved.") else L.t("Gagal backup. Coba lagi nanti.", "Backup failed. Try again later."))
                                }
                            }) { Text(L.t("Backup sekarang", "Back up now")) }
                            TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { app.autoBackup.disable() } } }) { Text(L.t("Matikan", "Turn off")) }
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportJson.launch("kalender-global-backup-$stamp.json") }) { Text(L.t("Buat backup", "Back up")) }
                OutlinedButton(onClick = { importJson.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) {
                    Text(L.t("Pulihkan", "Restore"))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportIcs.launch("kalender-global-$stamp.ics") }) { Text(L.t("Ekspor .ics", "Export .ics")) }
                OutlinedButton(onClick = { importIcs.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/octet-stream", "text/plain")) }) {
                    Text(L.t("Impor .ics", "Import .ics"))
                }
            }
            HorizontalDivider()

            Text(L.dataSources, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (lastChecked == 0L) L.t("Belum pernah cek update.", "Never checked for updates.")
                    else L.t("Terakhir dicek: ", "Last checked: ") + Instant.ofEpochMilli(lastChecked).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(enabled = !checking, onClick = {
                    checking = true
                    scope.launch {
                        val r = app.packs.refresh(s.countries, force = true)
                        checking = false
                        toast(
                            when (r) {
                                PackRepository.RefreshResult.UPDATED -> L.t("Data libur diperbarui ✓", "Holiday data updated ✓")
                                PackRepository.RefreshResult.UP_TO_DATE -> L.t("Data libur sudah terbaru.", "Holiday data is up to date.")
                                else -> L.t("Gagal cek. Pastikan ada internet.", "Couldn't check. Are you online?")
                            },
                        )
                    }
                }) { Text(if (checking) L.t("Mengecek…", "Checking…") else L.t("Cek update", "Check now")) }
            }
            s.countries.map(app.packs::pack).forEach { p ->
                Text("${flag(p.country)} ${p.displayName(lang)} · v${p.version}", style = MaterialTheme.typography.labelLarge)
                if (p.verifiedYears.isNotEmpty()) Text(L.verified + ": " + p.verifiedYears.joinToString(), style = MaterialTheme.typography.bodySmall)
                p.sources.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                (p.note[lang] ?: p.note["en"])?.let { Text("ℹ️ $it", style = MaterialTheme.typography.bodySmall) }
            }
            if (activity != null) {
                TextButton(onClick = { RatingPrompt.openStorePage(activity) }) {
                    Text(L.t("⭐ Beri rating di Play Store", "⭐ Rate on Google Play"))
                }
            }
            if (activity != null && Ads.privacyOptionsRequired(activity)) {
                TextButton(onClick = { Ads.showPrivacyOptions(activity) }) {
                    Text(L.t("Pilihan privasi iklan", "Ad privacy choices"))
                }
            }
            Text(
                L.t(
                    "Privasi: tanpa GPS, tanpa akun, data acara tersimpan di HP ini (dan di file backup kalau kamu mengaktifkannya). Iklan dari Google AdMob.",
                    "Privacy: no GPS, no account, event data stays on this phone (and in your backup file if you turn that on). Ads by Google AdMob.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Stepper(title: String, value: Int, format: (Int) -> String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange(value - 1) }) { Icon(Icons.Default.Remove, "-") }
        Text(format(value))
        IconButton(onClick = { onChange(value + 1) }) { Icon(Icons.Default.Add, "+") }
    }
}


@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(accent: String?, mode: String, premium: Boolean, onPick: (String?, String) -> Unit, onLocked: () -> Unit) {
    val lock = if (premium) "" else " 🔒"
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.FilterChip(
            selected = accent == null,
            onClick = { onPick(null, mode) },
            label = { Text(L.t("Ikuti wallpaper", "Match wallpaper")) },
        )
        app.kalenderglobal.ui.theme.Accents.all.forEach { a ->
            androidx.compose.material3.FilterChip(
                selected = premium && accent == a.id,
                onClick = { if (premium) onPick(a.id, mode) else onLocked() },
                leadingIcon = {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(14.dp).androidx_background(androidx.compose.ui.graphics.Color(a.light)),
                    )
                },
                label = { Text(L.t(a.nameId, a.nameEn) + lock) },
            )
        }
    }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("system" to L.t("Otomatis", "System"), "light" to L.t("Terang", "Light"), "dark" to L.t("Gelap", "Dark"), "black" to L.t("Hitam AMOLED", "Pure black")).forEach { (id, label) ->
            androidx.compose.material3.FilterChip(
                selected = (if (premium) mode else "system") == id,
                onClick = { if (premium || id == "system") onPick(accent, id) else onLocked() },
                label = { Text(label + if (id != "system") lock else "") },
            )
        }
    }
}

private fun Modifier.androidx_background(c: androidx.compose.ui.graphics.Color) =
    this.then(Modifier.background(c, androidx.compose.foundation.shape.CircleShape))
