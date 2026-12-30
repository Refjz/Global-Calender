package app.kalenderglobal.shared

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.kalenderglobal.KalenderApp
import app.kalenderglobal.MainActivity
import app.kalenderglobal.R
import app.kalenderglobal.data.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Background sync of shared calendars: about once an hour while there is a
 * network, plus one extra run as soon as the phone is back online after a
 * failed sync. While the app is open MainActivity syncs every minute instead.
 */
class SharedSyncJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext as KalenderApp
        work = CoroutineScope(Dispatchers.Default).launch {
            val result = app.shared.sync()
            if (!app.visible) result.news.forEach { SharedNotifications.show(app, it) }
            // Only the one-off run retries (with backoff); the hourly one simply comes round again.
            jobFinished(params, result.failed && params.jobId == ONCE)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return params.jobId == ONCE
    }

    companion object {
        private const val HOURLY = 41
        private const val ONCE = 42

        private fun job(context: Context, id: Int) =
            JobInfo.Builder(id, ComponentName(context, SharedSyncJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)

        /** Runs hourly only while there is something to sync. */
        fun schedule(context: Context, on: Boolean) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            if (!on) {
                js.cancel(HOURLY)
                js.cancel(ONCE)
            } else if (js.getPendingJob(HOURLY) == null) {
                js.schedule(job(context, HOURLY).setPeriodic(60 * 60 * 1000L).setPersisted(true).build())
            }
        }

        fun runWhenOnline(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(ONCE) == null) js.schedule(job(context, ONCE).setPersisted(true).build())
        }
    }
}

object SharedNotifications {
    private const val CHANNEL = "shared"

    fun show(context: Context, news: SharedNews) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, L.t("Acara baru di kalender bareng", "New events in shared calendars"), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val text = text(news)
        val open = PendingIntent.getActivity(
            context, 5, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(news.space.name)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(news.space.me.hashCode(), n) }
    }

    internal fun text(news: SharedNews): String {
        val single = news.events.singleOrNull()
            ?: return L.t("${news.events.size} acara baru: ", "${news.events.size} new events: ") +
                news.events.take(5).joinToString(", ") { it.event.title }
        val today = LocalDate.now()
        val on = single.event.times(today, today.plusYears(1), 0).firstOrNull()?.on ?: single.event.startDate
        val what = single.event.title + " · " + on.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
        return single.author?.let { L.t("$it menambah: ", "$it added: ") + what } ?: what
    }
}
