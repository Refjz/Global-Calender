package app.kalenderglobal.ui.longweekend

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import app.kalenderglobal.core.holidays.LongWeekend
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.flag
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Long weekend 2027" picture sized for Instagram/WhatsApp (1080×1350, 4:5),
 * with the app's name as a watermark so every share advertises the app.
 */
object ShareImage {
    private const val W = 1080
    private const val H = 1350

    fun longWeekends(context: Context, year: Int, country: String, list: List<LongWeekend>, lang: String): Uri? = runCatching {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), 0xFF3D5AFE.toInt(), 0xFF00897B.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)

        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val title = Paint(white).apply { textSize = 84f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val sub = Paint(white).apply { textSize = 40f; alpha = 220 }
        c.drawText("🏖️ Long weekend $year", 72f, 170f, title)
        c.drawText(flag(country) + " " + L.t("Libur panjang & hari kejepit", "Long breaks & bridge days"), 72f, 235f, sub)

        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
        val big = Paint(white).apply { textSize = 46f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val small = Paint(white).apply { textSize = 32f; alpha = 230 }
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
        val rows = list.take(8)
        var y = 300f
        val rowH = 118f
        rows.forEach { lw ->
            c.drawRoundRect(RectF(56f, y, W - 56f, y + rowH - 14f), 28f, 28f, card)
            c.drawText("${lw.length} ${L.days}", 88f, y + 58f, big)
            c.drawText("${lw.start.format(fmt)} – ${lw.end.format(fmt)}", 360f, y + 50f, small)
            val detail = if (lw.leaveDays.isEmpty()) "✅ " + L.freeLong
            else "📝 " + L.takeLeave + " " + lw.leaveDays.joinToString { it.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())) }
            c.drawText(ellipsize(detail, small, W - 360f - 80f), 360f, y + 90f, small)
            y += rowH
        }
        if (list.size > rows.size) c.drawText("+${list.size - rows.size} " + L.t("lagi di app", "more in the app"), 88f, y + 40f, small)

        val mark = Paint(white).apply { textSize = 36f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText("📅 Kalender Global", 72f, H - 72f, mark)

        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "long-weekend-$year.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }.getOrNull()

    private fun ellipsize(text: String, paint: Paint, max: Float): String {
        if (paint.measureText(text) <= max) return text
        var t = text
        while (t.isNotEmpty() && paint.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }
}
