package app.kalenderglobal.core.rating

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the app remembers to decide when to ask for a Play Store rating. */
data class RatingState(
    val firstOpened: LocalDate? = null,
    val lastOpened: LocalDate? = null,
    /** Number of different days the app was opened on. */
    val days: Int = 0,
    val asks: Int = 0,
    val lastAsked: LocalDate? = null,
)

/**
 * Asks only people who really use the app: opened on 5 different days, at least a week after
 * the first, then at most every 90 days and 3 times in all. Google decides on top of this
 * whether its review card is actually shown.
 */
object RatingPolicy {
    private const val MIN_DAYS_USED = 5
    private const val MIN_AGE_DAYS = 7L
    private const val GAP_DAYS = 90L
    private const val MAX_ASKS = 3

    fun opened(s: RatingState, today: LocalDate): RatingState =
        if (s.lastOpened == today) s
        else s.copy(firstOpened = s.firstOpened ?: today, lastOpened = today, days = s.days + 1)

    fun asked(s: RatingState, today: LocalDate): RatingState = s.copy(asks = s.asks + 1, lastAsked = today)

    fun shouldAsk(s: RatingState, today: LocalDate): Boolean {
        val first = s.firstOpened ?: return false
        return s.days >= MIN_DAYS_USED &&
            ChronoUnit.DAYS.between(first, today) >= MIN_AGE_DAYS &&
            s.asks < MAX_ASKS &&
            (s.lastAsked == null || ChronoUnit.DAYS.between(s.lastAsked, today) >= GAP_DAYS)
    }
}
