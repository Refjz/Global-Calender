package app.kalenderglobal.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import java.time.ZonedDateTime

/** One place to set a wake-up alarm: on the minute when the phone allows it, else a little late. */
object Alarms {
    fun set(context: Context, at: ZonedDateTime, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val ms = at.toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            val ok = runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }.isSuccess
            if (ok) return
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }
}
