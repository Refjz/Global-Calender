package app.kalenderglobal.widget

import android.content.Context

object Widgets {
    fun refreshAll(context: Context) {
        AgendaWidget.refreshAll(context)
        LongWeekendWidget.refreshAll(context)
    }
}
