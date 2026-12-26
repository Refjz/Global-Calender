package app.kalenderglobal.core.holidays

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Turns a number of leave days into the longest time off, using weekends and holidays.
 * Results are [LongWeekend]s whose leaveDays are the workdays to take off.
 */
class LeavePlanner(private val weekend: Set<DayOfWeek>, holidays: List<Holiday>) {
    private val offHolidays = holidays.filter { it.isDayOff }.groupBy { it.date }

    private fun isOff(d: LocalDate) = d.dayOfWeek in weekend || d in offHolidays

    private fun stretch(start: LocalDate, end: LocalDate): LongWeekend {
        val days = days(start, end)
        return LongWeekend(start, end, days.flatMap { offHolidays[it].orEmpty() }, days.filterNot(::isOff))
    }

    private fun days(from: LocalDate, to: LocalDate): List<LocalDate> =
        if (to.isBefore(from)) emptyList() else (0..ChronoUnit.DAYS.between(from, to)).map { from.plusDays(it) }

    /**
     * One long break: the longest stretches in [from]..[to] that cost at most [budget] leave
     * days, longest first and never overlapping.
     */
    fun longest(budget: Int, from: LocalDate, to: LocalDate, limit: Int = 5): List<LongWeekend> {
        if (budget <= 0) return emptyList()
        val all = days(from, to)
        val windows = mutableListOf<LongWeekend>()
        var end = -1 // index of the last day of the window that starts at [i]
        var leave = 0
        for (i in all.indices) {
            while (end + 1 < all.size && (isOff(all[end + 1]) || leave < budget)) {
                end++
                if (!isOff(all[end])) leave++
            }
            windows += stretch(all[i], all[end])
            if (!isOff(all[i])) leave--
        }
        val picked = mutableListOf<LongWeekend>()
        windows.filter { it.leaveDays.isNotEmpty() }
            .sortedWith(compareBy({ -it.length }, { it.leaveDays.size }, { it.start }))
            .forEach { w ->
                if (picked.size < limit && picked.none { it.start <= w.end && w.start <= it.end }) picked += w
            }
        return picked
    }

    /**
     * Several breaks: spends at most [budget] leave days on bridges between days off so the
     * breaks add up to the most days. Every break is 4+ days and includes a holiday.
     */
    fun spread(budget: Int, from: LocalDate, to: LocalDate): List<LongWeekend> {
        if (budget <= 0) return emptyList()
        val runs = runs(from, to)
        // plan[i][b]: the best plan using runs i.. with b leave days left.
        val plan = Array(runs.size + 1) { Array(budget + 1) { Plan.EMPTY } }
        for (i in runs.indices.reversed()) {
            val options = (i + 1 until runs.size).asSequence()
                .map { j -> j to stretch(runs[i].first, runs[j].second) }
                .takeWhile { (_, w) -> w.leaveDays.size <= budget }
                .filter { (_, w) -> w.length >= 4 && w.holidays.isNotEmpty() }
                .toList()
            for (b in 0..budget) {
                var best = plan[i + 1][b]
                for ((j, w) in options) {
                    if (w.leaveDays.size > b) continue
                    val candidate = plan[j + 1][b - w.leaveDays.size].with(w)
                    if (candidate.score > best.score) best = candidate
                }
                plan[i][b] = best
            }
        }
        return plan[0][budget].breaks
    }

    private class Plan(val breaks: List<LongWeekend>, val score: Long) {
        /** Most days off first; then fewer leave days, then fewer separate breaks. */
        fun with(w: LongWeekend) = Plan(listOf(w) + breaks, score + w.length * 10_000L - w.leaveDays.size * 100L - 1)

        companion object {
            val EMPTY = Plan(emptyList(), 0)
        }
    }

    /** Maximal stretches of days off within [from]..[to]. */
    private fun runs(from: LocalDate, to: LocalDate): List<Pair<LocalDate, LocalDate>> {
        val out = mutableListOf<Pair<LocalDate, LocalDate>>()
        for (d in days(from, to)) {
            if (!isOff(d)) continue
            val last = out.lastOrNull()
            if (last != null && last.second.plusDays(1) == d) out[out.size - 1] = last.first to d else out += d to d
        }
        return out
    }
}
