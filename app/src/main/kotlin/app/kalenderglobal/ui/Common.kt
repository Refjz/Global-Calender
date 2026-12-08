package app.kalenderglobal.ui

import android.content.Context
import android.content.Intent
import app.kalenderglobal.core.detect.SignalSource
import app.kalenderglobal.core.holidays.Holiday
import app.kalenderglobal.data.L
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun flag(country: String): String =
    if (country.length != 2 || country == "XX") "🌐"
    else country.uppercase().map { Character.toChars(0x1F1E6 + (it - 'A')).concatToString() }.joinToString("")

fun signalName(s: SignalSource): String = when (s) {
    SignalSource.SIM -> L.t("kartu SIM", "SIM card")
    SignalSource.NETWORK -> L.t("jaringan seluler", "mobile network")
    SignalSource.LOCALE -> L.t("setelan region HP", "phone region setting")
    SignalSource.TIME_ZONE -> L.t("zona waktu", "time zone")
    SignalSource.NONE -> L.t("tidak ada sinyal", "no signal")
}

fun formatTime(t: LocalTime, use24h: Boolean): String =
    t.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a", Locale.getDefault()))

/** Opens the share sheet with a prefilled report; a backend endpoint can replace this later. */
fun reportWrongDate(context: Context, holiday: Holiday, packVersion: String) {
    val text = buildString {
        appendLine(L.t("Laporan tanggal salah", "Wrong date report"))
        appendLine("Country: ${holiday.country} · pack ${packVersion}")
        appendLine("Date: ${holiday.date}")
        appendLine("Holiday: ${holiday.name("en")} / ${holiday.names.values.joinToString(" / ")}")
        appendLine(L.t("Tanggal yang benar / sumber:", "Correct date / source:"))
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Kalender Global: ${holiday.country} ${holiday.date}")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, L.reportWrongDate))
}
