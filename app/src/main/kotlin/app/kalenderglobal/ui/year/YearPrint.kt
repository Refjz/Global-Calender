package app.kalenderglobal.ui.year

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import app.kalenderglobal.core.holidays.Holiday
import app.kalenderglobal.core.holidays.HolidayType
import app.kalenderglobal.data.CalendarEngine
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.flag
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Year and month calendars drawn on a plain Canvas, so the same drawing is used for
 * the shareable pictures (1080×1350, Instagram/WhatsApp) and the printable A4 PDF.
 * Every page carries the app's name as a watermark.
 */
object YearPrint {
    private const val INK = 0xFF1B1B1F.toInt()
    private const val MUTED = 0xFF74777F.toInt()
    private const val RED = 0xFFD32F2F.toInt()
    private const val LEAVE = 0xFFEF6C00.toInt()
    private const val ACCENT = 0xFF3D5AFE.toInt()

    private fun locale(): Locale = if (L.lang == "id") Locale("id") else Locale.getDefault()

    private fun paint(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = align
            if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

    private fun dayColor(engine: CalendarEngine, d: LocalDate): Int {
        val hs = engine.holidaysOn(d).filter { it.isDayOff && it.country == engine.settings.primaryCountry }
        return when {
            hs.any { it.type != HolidayType.COLLECTIVE_LEAVE } -> RED
            hs.isNotEmpty() -> LEAVE
            engine.isRedDay(d) -> RED
            else -> INK
        }
    }

    private fun weekdays(engine: CalendarEngine): List<DayOfWeek> =
        (0 until 7).map { engine.weekStart.plus(it.toLong()) }

    /** One month grid inside the given box. */
    fun drawMonth(
        c: Canvas, ym: YearMonth, engine: CalendarEngine, x: Float, y: Float, w: Float, h: Float,
        showTitle: Boolean = true, ink: Int = INK, muted: Int = MUTED, today: LocalDate? = null, titleSuffix: String = "",
    ) {
        val loc = locale()
        val titleH = if (showTitle) h * 0.16f else 0f
        if (showTitle) {
            val name = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, loc).replaceFirstChar { it.uppercase() }
            c.drawText(name + titleSuffix, x, y + titleH * 0.75f, paint(ACCENT, titleH * 0.7f, bold = true))
        }
        val cellW = w / 7f
        val rows = 7 // header + up to 6 weeks
        val cellH = (h - titleH) / rows
        val days = weekdays(engine)
        val headP = paint(muted, cellH * 0.42f, bold = true, align = Paint.Align.CENTER)
        days.forEachIndexed { i, d ->
            val label = d.getDisplayName(TextStyle.NARROW_STANDALONE, loc)
            headP.color = if (d in engine.weekend && d == DayOfWeek.SUNDAY) RED else muted
            c.drawText(label, x + cellW * i + cellW / 2, y + titleH + cellH * 0.7f, headP)
        }
        val first = ym.atDay(1)
        val offset = days.indexOf(first.dayOfWeek)
        val numP = paint(ink, cellH * 0.5f, align = Paint.Align.CENTER)
        val todayP = paint(ACCENT, 0f)
        for (day in 1..ym.lengthOfMonth()) {
            val d = ym.atDay(day)
            val idx = offset + day - 1
            val col = idx % 7
            val row = idx / 7 + 1
            val cx = x + cellW * col + cellW / 2
            val cy = y + titleH + cellH * row + cellH * 0.52f
            val base = dayColor(engine, d)
            numP.color = if (base == INK) ink else base
            numP.typeface = if (base != INK) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            if (d == today) {
                c.drawCircle(cx, cy, minOf(cellW, cellH) * 0.46f, todayP)
                numP.color = 0xFFFFFFFF.toInt()
                numP.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            c.drawText("$day", x + cellW * col + cellW / 2, y + titleH + cellH * row + cellH * 0.7f, numP)
        }
    }

    private fun holidaysIn(engine: CalendarEngine, ym: YearMonth): List<Holiday> =
        engine.holidaysOfYear(ym.year).values.flatten()
            .filter { YearMonth.from(it.date) == ym && it.isDayOff }
            .distinctBy { it.date to it.name(L.lang) }
            .sortedBy { it.date }

    private fun drawWatermark(c: Canvas, w: Float, h: Float, size: Float) {
        c.drawText("📅 Kalender Global", w - size, h - size, paint(MUTED, size, bold = true, align = Paint.Align.RIGHT))
    }

    /** 12 mini months on one page. */
    fun drawYear(c: Canvas, year: Int, engine: CalendarEngine, w: Float, h: Float) {
        c.drawColor(0xFFFFFFFF.toInt())
        val m = w * 0.05f
        val head = h * 0.09f
        c.drawText("$year", m, m + head * 0.6f, paint(ACCENT, head * 0.75f, bold = true))
        c.drawText(
            flag(engine.primary.country) + " " + L.t("Tanggal merah & cuti bersama", "Public holidays"),
            m, m + head * 0.95f, paint(MUTED, head * 0.22f),
        )
        val top = m + head + m * 0.4f
        val gridH = h - top - m * 1.6f
        val cols = 3
        val rows = 4
        val gap = w * 0.03f
        val cw = (w - 2 * m - gap * (cols - 1)) / cols
        val ch = (gridH - gap * (rows - 1)) / rows
        for (i in 0 until 12) {
            val col = i % cols
            val row = i / cols
            drawMonth(c, YearMonth.of(year, i + 1), engine, m + col * (cw + gap), top + row * (ch + gap), cw, ch)
        }
        drawWatermark(c, w, h, w * 0.025f)
    }

    /** Big month grid with its holidays listed underneath. */
    fun drawMonthPage(c: Canvas, ym: YearMonth, engine: CalendarEngine, w: Float, h: Float) {
        c.drawColor(0xFFFFFFFF.toInt())
        val m = w * 0.06f
        val loc = locale()
        val name = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, loc).replaceFirstChar { it.uppercase() }
        c.drawText("$name ${ym.year}", m, m + w * 0.07f, paint(ACCENT, w * 0.075f, bold = true))
        val gridTop = m + w * 0.11f
        val gridH = h * 0.5f
        drawMonth(c, ym, engine, m, gridTop, w - 2 * m, gridH, showTitle = false)
        var y = gridTop + gridH + w * 0.06f
        val line = w * 0.034f
        val dateP = paint(RED, line, bold = true)
        val textP = paint(INK, line)
        val list = holidaysIn(engine, ym)
        if (list.isEmpty()) c.drawText(L.t("Tidak ada tanggal merah bulan ini.", "No public holidays this month."), m, y, paint(MUTED, line))
        list.take(9).forEach { hday ->
            dateP.color = if (hday.type == HolidayType.COLLECTIVE_LEAVE) LEAVE else RED
            c.drawText("${hday.date.dayOfMonth}", m, y, dateP)
            val label = hday.name(L.lang) + if (hday.type == HolidayType.COLLECTIVE_LEAVE) L.t(" (cuti bersama)", " (collective leave)") else ""
            c.drawText(ellipsize(label, textP, w - 2 * m - line * 2.4f), m + line * 2.4f, y, textP)
            y += line * 1.55f
        }
        drawWatermark(c, w, h, w * 0.03f)
    }

    private fun ellipsize(text: String, p: Paint, max: Float): String {
        if (p.measureText(text) <= max) return text
        var t = text
        while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }

    private fun shareUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".files", file)

    private fun png(context: Context, name: String, draw: (Canvas) -> Unit): Uri? = runCatching {
        val bmp = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp))
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        shareUri(context, file)
    }.getOrNull()

    fun yearImage(context: Context, year: Int, engine: CalendarEngine): Uri? =
        png(context, "kalender-$year.png") { drawYear(it, year, engine, 1080f, 1350f) }

    fun monthImage(context: Context, ym: YearMonth, engine: CalendarEngine): Uri? =
        png(context, "kalender-$ym.png") { drawMonthPage(it, ym, engine, 1080f, 1350f) }

    /** A4 PDF: the year on page 1, then one page per month. Ready to print or send. */
    fun pdf(context: Context, year: Int, engine: CalendarEngine): Uri? = runCatching {
        val doc = PdfDocument()
        val w = 595
        val h = 842
        fun page(n: Int, draw: (Canvas) -> Unit) {
            val p = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create())
            draw(p.canvas)
            doc.finishPage(p)
        }
        page(1) { drawYear(it, year, engine, w.toFloat(), h.toFloat()) }
        for (mo in 1..12) page(mo + 1) { drawMonthPage(it, YearMonth.of(year, mo), engine, w.toFloat(), h.toFloat()) }
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "kalender-$year.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        shareUri(context, file)
    }.getOrNull()
}
