package app.kalenderglobal.ui.shift

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import app.kalenderglobal.core.shift.OvertimePay
import app.kalenderglobal.core.shift.ShiftDay
import app.kalenderglobal.core.shift.ShiftReport
import app.kalenderglobal.core.shift.ShiftRotation
import app.kalenderglobal.data.L
import java.io.File
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Monthly shift report as CSV (spreadsheet) or an A4 PDF, shared through the system sheet. */
object ShiftExport {
    fun money(v: Long): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(v)
    private fun hm(m: Long) = "%d:%02d".format(m / 60, m % 60)

    private fun file(context: Context, name: String): File =
        File(File(context.cacheDir, "share").apply { mkdirs() }, name)

    private fun uri(context: Context, f: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)

    fun share(context: Context, uri: Uri?, mime: String, subject: String) {
        if (uri == null) {
            Toast.makeText(context, L.t("Gagal membuat file", "Couldn't create the file"), Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, L.share))
    }

    fun csv(context: Context, month: YearMonth, days: List<ShiftDay>): Uri? = runCatching {
        val f = file(context, "shift-$month.csv")
        // BOM so Excel opens UTF-8 names correctly.
        f.writeText("\uFEFF" + ShiftReport.csv(days, L.lang))
        uri(context, f)
    }.getOrNull()

    fun pdf(context: Context, month: YearMonth, rotation: ShiftRotation, days: List<ShiftDay>, pay: OvertimePay?): Uri? = runCatching {
        val doc = PdfDocument()
        val w = 595
        val h = 842
        val m = 36f
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }
        val muted = Paint(body).apply { color = 0xFF74777F.toInt() }
        val red = Paint(body).apply { color = 0xFFD32F2F.toInt() }
        val locale = Locale.getDefault()
        val monthName = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.uppercase() } + " ${month.year}"
        val cols = listOf(0f, 70f, 105f, 210f, 270f, 320f, 370f, 430f, 500f)
        val headers = listOf(
            L.t("Tanggal", "Date"), L.t("Kode", "Code"), "Shift", L.t("Jam", "Time"), L.t("Kerja", "Hours"),
            L.t("Malam", "Night"), L.t("Lembur", "Overtime"), L.t("Upah lembur", "OT pay"),
        )
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun newPage() {
            page?.let(doc::finishPage)
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++pageNo).create())
            val c = page!!.canvas
            y = m + 18f
            if (pageNo == 1) {
                c.drawText(L.t("Rekap shift", "Shift report") + " · $monthName", m, y, title)
                y += 16f
                c.drawText(rotation.name, m, y, muted)
                y += 20f
            }
            headers.forEachIndexed { i, t -> c.drawText(t, m + cols[i], y, head) }
            y += 14f
        }
        newPage()
        val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", locale)
        days.forEach { r ->
            if (y > h - m - 90) newPage()
            val c = page!!.canvas
            val p = if (r.holiday) red else body
            c.drawText(r.date.format(dayFmt), m + cols[0], y, p)
            c.drawText(r.type?.code.orEmpty(), m + cols[1], y, p)
            c.drawText(r.type?.name.orEmpty().take(18), m + cols[2], y, p)
            val t = r.type
            c.drawText(if (t != null && !t.isOff) "${t.start}–${t.end}" else "", m + cols[3], y, p)
            c.drawText(if (r.workedMinutes > 0) hm(r.workedMinutes) else "", m + cols[4], y, p)
            c.drawText(if (r.nightMinutes > 0) hm(r.nightMinutes) else "", m + cols[5], y, p)
            c.drawText(if (r.overtimeMinutes > 0) hm(r.overtimeMinutes) else "", m + cols[6], y, p)
            c.drawText(r.overtimePay?.takeIf { it > 0 }?.let(::money).orEmpty(), m + cols[7], y, p)
            y += 13f
        }
        val c = page!!.canvas
        y += 10f
        val worked = days.sumOf { it.workedMinutes }
        c.drawText(
            L.t("Total: ${days.count { it.workedMinutes > 0 }} shift · ${hm(worked)} jam kerja · ${hm(days.sumOf { it.overtimeMinutes })} lembur · ${hm(days.sumOf { it.nightMinutes })} jam malam",
                "Total: ${days.count { it.workedMinutes > 0 }} shifts · ${hm(worked)} worked · ${hm(days.sumOf { it.overtimeMinutes })} overtime · ${hm(days.sumOf { it.nightMinutes })} night"),
            m, y, head,
        )
        if (pay != null) {
            y += 14f
            c.drawText(L.t("Perkiraan upah lembur: ", "Estimated overtime pay: ") + money(pay.total) + L.t(" (upah per jam ", " (hourly wage ") + money(pay.hourlyWage.toLong()) + ")", m, y, head)
            y += 12f
            c.drawText(L.t("Dihitung dengan PP 35/2021: upah/173, lembur 1,5× jam pertama lalu 2×, tanggal merah 2×/3×/4×. Perkiraan, bisa beda dengan aturan perusahaan.",
                "Using Indonesia's PP 35/2021: wage/173, overtime 1.5× first hour then 2×, holidays 2×/3×/4×. Estimate only."), m, y, muted)
        }
        page!!.canvas.drawText("📅 Kalender Global", w - m, h - m / 2, Paint(muted).apply { textAlign = Paint.Align.RIGHT })
        doc.finishPage(page)
        val f = file(context, "shift-$month.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        uri(context, f)
    }.getOrNull()
}
