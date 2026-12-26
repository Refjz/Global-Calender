package app.kalenderglobal.core.shift

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToLong

/** One line of the shift report: a day and what was worked on it. */
data class ShiftDay(
    val date: LocalDate,
    val type: ShiftType?,
    val workedMinutes: Long,
    val nightMinutes: Long,
    val holiday: Boolean,
    /** Minutes of this day above the weekly threshold (holiday work not included). */
    val overtimeMinutes: Long,
    /** Overtime pay for this day, or null when no wage is set. */
    val overtimePay: Long?,
)

data class OvertimePay(
    /** 1/173 of the monthly wage. */
    val hourlyWage: Double,
    val weekdayOvertimeMinutes: Long,
    val holidayMinutes: Long,
    val total: Long,
)

/**
 * Daily breakdown for export (CSV/PDF) and an overtime pay estimate following
 * Indonesia's PP 35/2021 (art. 31–32): hourly wage = monthly wage / 173;
 * overtime on a working day is 1.5× for the first hour and 2× after that;
 * work on a public holiday is 2× for the first 8 hours, 3× for the 9th and 4×
 * from the 10th (5-day-week scheme). It is an estimate: company rules and
 * collective agreements can differ.
 */
object ShiftReport {
    const val DIVISOR = 173.0

    fun weekdayOvertimePay(hourly: Double, minutes: Long): Double {
        val first = minOf(minutes, 60L)
        val rest = (minutes - 60).coerceAtLeast(0)
        return hourly * (1.5 * first + 2.0 * rest) / 60.0
    }

    fun holidayPay(hourly: Double, minutes: Long): Double {
        val a = minOf(minutes, 480L)
        val b = minOf((minutes - 480).coerceAtLeast(0), 60L)
        val c = (minutes - 540).coerceAtLeast(0)
        return hourly * (2.0 * a + 3.0 * b + 4.0 * c) / 60.0
    }

    fun days(
        rotation: ShiftRotation,
        from: LocalDate,
        to: LocalDate,
        holidays: Set<LocalDate>,
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
    ): List<ShiftDay> {
        val threshold = rotation.weeklyOvertimeThresholdHours * 60L
        val hourly = rotation.monthlyWage?.let { it / DIVISOR }
        // Overtime minutes per date: walk each week in order, holidays excluded from the count.
        val overtime = HashMap<LocalDate, Long>()
        var week = from.with(TemporalAdjusters.previousOrSame(weekStart))
        while (!week.isAfter(to)) {
            var running = 0L
            for (i in 0L until 7L) {
                val d = week.plusDays(i)
                if (d in holidays) continue
                val m = rotation.shiftOn(d)?.paidMinutes() ?: 0L
                val before = (running - threshold).coerceAtLeast(0)
                running += m
                val after = (running - threshold).coerceAtLeast(0)
                if (after > before) overtime[d] = after - before
            }
            week = week.plusWeeks(1)
        }
        val out = mutableListOf<ShiftDay>()
        var d = from
        while (!d.isAfter(to)) {
            val t = rotation.shiftOn(d)
            val worked = t?.paidMinutes() ?: 0L
            val night = t?.interval(d)?.let { (s, e) -> WorkHours.nightMinutes(s, e).coerceAtMost(worked) } ?: 0L
            val hol = d in holidays && worked > 0
            val ot = overtime[d] ?: 0L
            val pay = hourly?.let { h ->
                when {
                    hol -> holidayPay(h, worked)
                    ot > 0 -> weekdayOvertimePay(h, ot)
                    else -> 0.0
                }.roundToLong()
            }
            out += ShiftDay(d, t, worked, night, hol, ot, pay)
            d = d.plusDays(1)
        }
        return out
    }

    fun pay(rotation: ShiftRotation, days: List<ShiftDay>): OvertimePay? {
        val wage = rotation.monthlyWage ?: return null
        return OvertimePay(
            hourlyWage = wage / DIVISOR,
            weekdayOvertimeMinutes = days.filter { !it.holiday }.sumOf { it.overtimeMinutes },
            holidayMinutes = days.filter { it.holiday }.sumOf { it.workedMinutes },
            total = days.sumOf { it.overtimePay ?: 0L },
        )
    }

    private fun hm(m: Long) = "%d:%02d".format(m / 60, m % 60)

    private fun cell(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** Spreadsheet-friendly CSV (opens in Excel/Google Sheets). Header names follow [lang]. */
    fun csv(days: List<ShiftDay>, lang: String): String {
        val id = lang == "id"
        val header = if (id) listOf("Tanggal", "Hari", "Kode", "Shift", "Mulai", "Selesai", "Jam kerja", "Jam malam", "Tanggal merah", "Lembur", "Upah lembur")
        else listOf("Date", "Day", "Code", "Shift", "Start", "End", "Hours", "Night hours", "Public holiday", "Overtime", "Overtime pay")
        val dayNames = if (id) listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min") else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val lines = mutableListOf(header.joinToString(","))
        days.forEach { r ->
            lines += listOf(
                r.date.toString(),
                dayNames[r.date.dayOfWeek.value - 1],
                r.type?.code.orEmpty(),
                r.type?.name.orEmpty(),
                r.type?.start.orEmpty(),
                r.type?.end.orEmpty(),
                hm(r.workedMinutes),
                hm(r.nightMinutes),
                if (r.holiday) (if (id) "ya" else "yes") else "",
                if (r.overtimeMinutes > 0) hm(r.overtimeMinutes) else "",
                r.overtimePay?.takeIf { it > 0 }?.toString().orEmpty(),
            ).joinToString(",", transform = ::cell)
        }
        val worked = days.sumOf { it.workedMinutes }
        val ot = days.sumOf { it.overtimeMinutes }
        val pay = days.mapNotNull { it.overtimePay }.takeIf { it.isNotEmpty() }?.sum()
        lines += listOf(if (id) "Total" else "Total", "", "", "${days.count { it.workedMinutes > 0 }} shift", "", "", hm(worked), hm(days.sumOf { it.nightMinutes }), "", hm(ot), pay?.toString().orEmpty())
            .joinToString(",", transform = ::cell)
        return lines.joinToString("\r\n") + "\r\n"
    }
}
