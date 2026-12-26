package app.kalenderglobal.rating

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.kalenderglobal.core.rating.RatingPolicy
import app.kalenderglobal.core.rating.RatingState
import com.google.android.play.core.review.ReviewManagerFactory
import java.time.LocalDate

/**
 * Google Play's own review card, asked for at a good moment (something was just saved) and
 * only from regular users; see [RatingPolicy]. Play's rules: no question of our own first,
 * and no button that opens the card, so Settings links to the store page instead.
 */
object RatingPrompt {
    private fun prefs(c: Context) = c.getSharedPreferences("rating", Context.MODE_PRIVATE)

    private fun read(c: Context): RatingState = prefs(c).run {
        fun date(k: String) = getString(k, null)?.let(LocalDate::parse)
        RatingState(date("first"), date("last"), getInt("days", 0), getInt("asks", 0), date("asked"))
    }

    private fun write(c: Context, s: RatingState) = prefs(c).edit()
        .putString("first", s.firstOpened?.toString()).putString("last", s.lastOpened?.toString())
        .putInt("days", s.days).putInt("asks", s.asks).putString("asked", s.lastAsked?.toString()).apply()

    fun appOpened(c: Context) = write(c, RatingPolicy.opened(read(c), LocalDate.now()))

    fun maybeAsk(activity: Activity) {
        val today = LocalDate.now()
        if (!RatingPolicy.shouldAsk(read(activity), today)) return
        val manager = ReviewManagerFactory.create(activity)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            // Offline or not installed from Play: try again another day.
            if (!task.isSuccessful || activity.isFinishing || activity.isDestroyed) return@addOnCompleteListener
            write(activity, RatingPolicy.asked(read(activity), today))
            manager.launchReviewFlow(activity, task.result)
        }
    }

    fun openStorePage(activity: Activity) {
        val id = activity.packageName
        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))) }
            .onFailure {
                runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))) }
            }
    }
}
