package app.kalenderglobal.ui.onboarding

import android.Manifest
import android.content.Context
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.core.detect.CountryDetector
import app.kalenderglobal.core.detect.CountryGuess
import app.kalenderglobal.core.detect.DeviceSignals
import app.kalenderglobal.core.pack.BundledPacks
import app.kalenderglobal.core.pack.CulturePack
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.flag
import app.kalenderglobal.ui.signalName
import java.util.Locale
import java.util.TimeZone

fun readSignals(context: Context): DeviceSignals {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    return DeviceSignals(
        simCountry = runCatching { tm?.simCountryIso }.getOrNull()?.takeIf { it.isNotBlank() },
        networkCountry = runCatching { tm?.networkCountryIso }.getOrNull()?.takeIf { it.isNotBlank() },
        localeCountry = Locale.getDefault().country.takeIf { it.isNotBlank() },
        timeZoneId = TimeZone.getDefault().id,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    app: KalenderApp,
    onDone: () -> Unit,
    /** Set when setup is run again from Settings: it starts from the current choices and can be left without changing them. */
    onCancel: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lang = L.lang
    val supported = app.packs.supportedCountries
    val guess: CountryGuess = remember { CountryDetector.detect(readSignals(context), supported) }

    val current = remember { app.settings.state.value }
    val rerun = onCancel != null

    var step by remember { mutableStateOf(0) }
    var primary by remember { mutableStateOf(if (rerun) current.primaryCountry else guess.country ?: BundledPacks.GENERIC) }
    var extras by remember { mutableStateOf(if (rerun) current.extraCountries.toSet() else emptySet()) }
    // Per-country module choices, seeded from each pack's defaults (religious never on).
    fun pack(c: String): CulturePack = app.packs.pack(c)
    var modules by remember { mutableStateOf(if (rerun) current.modules else pack(primary).defaultModules().map { "$primary:$it" }.toSet()) }
    var seeded by remember { mutableStateOf(if (rerun) current.countries.toSet() else setOf(primary)) }
    fun seed(c: String) {
        if (c in seeded) return
        modules = modules + pack(c).defaultModules().map { "$c:$it" }
        seeded = seeded + c
    }

    /** [sync] null = leave the calendar connection as it is. */
    fun finish(sync: Boolean?) {
        val countries = listOf(primary) + extras
        app.settings.update { s ->
            s.copy(
                onboarded = true,
                primaryCountry = primary,
                extraCountries = extras.filter { it != primary },
                modules = modules.filter { it.substringBefore(':') in countries }.toSet(),
                deviceSync = sync ?: s.deviceSync,
                targetCalendarId = when (sync) {
                    null -> s.targetCalendarId
                    true -> s.targetCalendarId ?: app.deviceCalendar.calendars().firstOrNull { it.writable }?.id
                    false -> null
                },
            )
        }
        onDone()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        finish(sync = if (res.values.all { it }) true else if (rerun) null else false)
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Kalender Global", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (onCancel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        L.t("Pilihanmu sekarang sudah terisi. Tidak ada yang berubah sebelum selesai.", "Your current choices are filled in. Nothing changes until you finish."),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = onCancel) { Text(L.cancel) }
                }
            }
            when (step) {
                0 -> {
                    Text(
                        if (rerun) L.t("Negara utamamu?", "Your main country?")
                        else if (guess.country != null) L.youAreIn("${flag(primary)} ${pack(primary).displayName(lang)}")
                        else L.t("Kamu tinggal di mana?", "Where do you live?"),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (guess.country != null && !rerun) {
                        Text(L.detectedFrom(signalName(guess.source)), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        L.t("Tanpa GPS. Bisa diganti kapan saja.", "No GPS used. You can change this any time."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (supported + BundledPacks.GENERIC).forEach { c ->
                            FilterChip(
                                selected = c == primary,
                                onClick = {
                                    // Keep a country that was set up before when another one becomes the main one.
                                    if (rerun && primary != c && primary == current.primaryCountry && primary != BundledPacks.GENERIC) extras = extras + primary
                                    primary = c
                                    extras = extras - c
                                    seed(c)
                                },
                                label = { Text("${flag(c)} ${pack(c).displayName(lang)}") },
                            )
                        }
                    }
                    val unsupported = guess.seen.filter { it !in supported }
                    if (unsupported.isNotEmpty()) {
                        Text(
                            L.t(
                                "Culture Pack untuk ${unsupported.joinToString { flag(it) + " " + it }} belum ada. Kami tambah bertahap.",
                                "No Culture Pack yet for ${unsupported.joinToString { flag(it) + " " + it }}. More are coming.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) { Text(L.next) }
                }

                1 -> {
                    Text(
                        L.t("Aktifkan apa saja?", "What should we turn on?"),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    (listOf(primary) + extras).forEach { c ->
                        ModuleCard(
                            pack = pack(c),
                            lang = lang,
                            isOn = { "$c:$it" in modules },
                            onToggle = { id, on -> modules = if (on) modules + "$c:$id" else modules - "$c:$id" },
                        )
                    }
                    Text(L.religiousNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Text(L.addCountry, style = MaterialTheme.typography.titleMedium)
                    Text(L.addCountryNote, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        supported.filter { it != primary }.forEach { c ->
                            FilterChip(
                                selected = c in extras,
                                onClick = { extras = if (c in extras) extras - c else extras + c; seed(c) },
                                label = { Text("${flag(c)} ${pack(c).displayName(lang)}") },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step = 0 }) { Text(L.back) }
                        Button(onClick = { step = 2 }, modifier = Modifier.weight(1f)) { Text(L.next) }
                    }
                }

                else -> {
                    if (rerun && current.deviceSync) {
                        Text(L.t("Kalender HP sudah tersambung", "Phone calendars are connected"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(L.t("Bisa dimatikan kapan saja di Pengaturan.", "You can switch this off any time in Settings."), style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { finish(sync = null) }, modifier = Modifier.fillMaxWidth()) { Text(L.done) }
                    } else {
                        Text(L.syncTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(L.syncBody, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                permission.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(L.connect) }
                        TextButton(onClick = { finish(sync = false) }, modifier = Modifier.fillMaxWidth()) { Text(L.skip) }
                    }
                    TextButton(onClick = { step = 1 }) { Text(L.back) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModuleCard(pack: CulturePack, lang: String, isOn: (String) -> Boolean, onToggle: (String, Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("${flag(pack.country)} ${pack.displayName(lang)}", style = MaterialTheme.typography.titleMedium)
            if (pack.modules.isEmpty()) {
                Text(L.t("Kalender masehi dasar.", "Basic Gregorian calendar."), style = MaterialTheme.typography.bodySmall)
            }
            if (pack.regions.isNotEmpty()) {
                val current = pack.regions.firstOrNull { isOn("@" + it.code) }?.code
                Text(
                    L.t("Wilayah / negara bagian", "Region / state"),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pack.regions.forEach { r ->
                        FilterChip(
                            selected = r.code == current,
                            onClick = {
                                current?.let { onToggle("@$it", false) }
                                if (r.code != current) onToggle("@" + r.code, true)
                            },
                            label = { Text(r.displayName(lang)) },
                        )
                    }
                }
            }
            (pack.note[lang] ?: pack.note["en"])?.let {
                Text("ℹ️ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            pack.modules.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isOn(m.id), onCheckedChange = { onToggle(m.id, it) })
                    Column(Modifier.weight(1f)) {
                        Text(m.displayName(lang) + if (m.religious) " · " + L.t("keagamaan", "religious") else "")
                        m.displayDescription(lang)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
