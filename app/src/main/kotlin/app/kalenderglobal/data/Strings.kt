package app.kalenderglobal.data

import java.util.Locale

/**
 * UI text for the MVP in Indonesian and English. Japanese and others fall back
 * to English for now; move to string resources once copy settles.
 */
object L {
    val lang: String
        get() = when (Locale.getDefault().language) {
            "in", "id" -> "id"
            "ja" -> "ja"
            else -> "en"
        }

    private val id get() = lang == "id"

    fun t(idText: String, en: String) = if (id) idText else en

    val today get() = t("Hari ini", "Today")
    val settings get() = t("Pengaturan", "Settings")
    val longWeekends get() = t("Long weekend", "Long weekends")
    val quickAddHint get() = t("Contoh: rapat besok jam 3", "e.g. lunch w/ Sarah next fri 1pm")
    val save get() = t("Simpan", "Save")
    val cancel get() = t("Batal", "Cancel")
    val delete get() = t("Hapus", "Delete")
    val next get() = t("Lanjut", "Next")
    val back get() = t("Kembali", "Back")
    val done get() = t("Selesai", "Done")
    val skip get() = t("Lewati", "Skip")
    val noEvents get() = t("Tidak ada acara", "No events")
    val allDay get() = t("Seharian", "All day")
    val reportWrongDate get() = t("Laporkan tanggal salah", "Report wrong date")
    val religiousNote get() = t(
        "Fitur keagamaan tidak pernah aktif otomatis. Pilih sendiri kalau mau.",
        "Religious features are never switched on for you. Pick them yourself.",
    )
    val addCountry get() = t("Tambah negara lain", "Add another country")
    val addCountryNote get() = t(
        "Untuk expat, diaspora, pasangan beda negara, atau tim remote.",
        "For expats, diaspora, cross-border couples or remote teams.",
    )
    val syncTitle get() = t("Sambungkan Google Calendar?", "Connect Google Calendar?")
    val syncBody get() = t(
        "Acara dari kalender di HP (termasuk Google Calendar) tampil di sini, dan acara baru bisa disimpan ke sana. Opsional: app tetap jalan penuh tanpa akun.",
        "Events from the calendars on your phone (including Google Calendar) show up here, and new events can be saved there. Optional: the app works fully without an account.",
    )
    val connect get() = t("Sambungkan", "Connect")
    val syncOn get() = t("Sinkron kalender HP", "Sync phone calendars")
    val saveTo get() = t("Simpan ke", "Save to")
    val onThisPhone get() = t("Di HP ini saja (offline)", "This phone only (offline)")
    val hijriOffset get() = t("Penyesuaian tanggal Hijriah", "Hijri date adjustment")
    val payday get() = t("Tanggal gajian", "Payday")
    val weekStartsOn get() = t("Minggu dimulai hari", "Week starts on")
    val countries get() = t("Negara & Culture Pack", "Countries & Culture Packs")
    val dataSources get() = t("Sumber data libur", "Holiday data sources")
    val verified get() = t("Sudah dicek untuk tahun", "Checked for years")
    val remove get() = t("Hapus", "Remove")
    val freeLong get() = t("Tanpa cuti", "No leave needed")
    val takeLeave get() = t("Ambil cuti", "Take leave")
    val days get() = t("hari", "days")
    val share get() = t("Bagikan", "Share")
    val eventTitle get() = t("Judul", "Title")
    val newEvent get() = t("Acara baru", "New event")

    fun paydayIn(n: Int) = when (n) {
        0 -> t("Hari ini gajian! 🎉", "Payday today! 🎉")
        else -> t("Gajian $n hari lagi", "Payday in $n days")
    }

    fun detectedFrom(source: String) = t("Ditebak dari $source", "Guessed from $source")

    fun youAreIn(country: String) = t("Kamu di $country?", "Are you in $country?")
}
