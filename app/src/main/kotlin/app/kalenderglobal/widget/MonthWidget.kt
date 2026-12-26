package app.kalenderglobal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.MainActivity
import app.kalenderglobal.R
import app.kalenderglobal.billing.Premium
import app.kalenderglobal.data.L
import app.kalenderglobal.ui.year.YearPrint
import java.time.LocalDate
import java.time.YearMonth

/**
 * Premium widget: this month's grid with red days and today circled, drawn as one
 * picture so it looks the same on every launcher. Without Premium it shows how to unlock it.
 */
class MonthWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MonthWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, build(context)) }
        }

        private fun build(context: Context): RemoteViews {
            val app = context.applicationContext as KalenderApp
            val views = RemoteViews(context.packageName, R.layout.widget_month)
            val open = PendingIntent.getActivity(
                context, 3, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.month_root, open)
            if (!Premium.active) {
                views.setViewVisibility(R.id.month_image, View.GONE)
                views.setViewVisibility(R.id.month_lock, View.VISIBLE)
                views.setTextViewText(
                    R.id.month_lock,
                    L.t("⭐ Widget bulan khusus Premium.\nKetuk, lalu buka Pengaturan → Premium.", "⭐ The month widget is a Premium feature.\nTap, then open Settings → Premium."),
                )
                return views
            }
            val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val today = LocalDate.now()
            val w = 720
            val h = 600
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            YearPrint.drawMonth(
                Canvas(bmp), YearMonth.from(today), app.engine(), 12f, 4f, w - 24f, h - 8f,
                ink = if (night) 0xFFE4E1E6.toInt() else 0xFF1B1B1F.toInt(),
                muted = if (night) 0xFFC7C6CA.toInt() else 0xFF74777F.toInt(),
                today = today,
                titleSuffix = " ${today.year}",
            )
            views.setViewVisibility(R.id.month_lock, View.GONE)
            views.setViewVisibility(R.id.month_image, View.VISIBLE)
            views.setImageViewBitmap(R.id.month_image, bmp)
            return views
        }
    }
}
