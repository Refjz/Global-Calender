package app.kalenderglobal.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(app: KalenderApp, engine: CalendarEngine, onBack: () -> Unit) {
    val s by app.settings.state.collectAsState()
    val lang = L.lang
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
            TextButton(onClick = { app.settings.update { it.copy(onboarded = false) } }) {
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
            HorizontalDivider()

            Text(L.dataSources, style = MaterialTheme.typography.titleMedium)
            s.countries.map(app.packs::pack).forEach { p ->
                Text("${flag(p.country)} ${p.displayName(lang)} · v${p.version}", style = MaterialTheme.typography.labelLarge)
                if (p.verifiedYears.isNotEmpty()) Text(L.verified + ": " + p.verifiedYears.joinToString(), style = MaterialTheme.typography.bodySmall)
                p.sources.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                (p.note[lang] ?: p.note["en"])?.let { Text("ℹ️ $it", style = MaterialTheme.typography.bodySmall) }
            }
            val activity = LocalContext.current as? android.app.Activity
            if (activity != null && Ads.privacyOptionsRequired(activity)) {
                TextButton(onClick = { Ads.showPrivacyOptions(activity) }) {
                    Text(L.t("Pilihan privasi iklan", "Ad privacy choices"))
                }
            }
            Text(
                L.t(
                    "Privasi: tanpa GPS, tanpa akun, semua data acara tersimpan di HP ini. Iklan dari Google AdMob.",
                    "Privacy: no GPS, no account, all event data stays on this phone. Ads by Google AdMob.",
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
