package app.kalenderglobal.core.shift

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One kind of shift, e.g. "P" = Pagi 07:00–15:00. A shift without times is a day off. */
@Serializable
data class ShiftType(
    val code: String,
    val name: String,
    val start: String? = null,
    val end: String? = null,
    /** Unpaid break inside the shift, subtracted from worked time. */
    val breakMinutes: Int = 0,
    /** ARGB colour for badges. */
    val color: Long = 0xFF607D8B,
) {
    val isOff: Boolean get() = start == null || end == null
    val startTime: LocalTime? get() = start?.let(LocalTime::parse)
    val endTime: LocalTime? get() = end?.let(LocalTime::parse)

    /** Shift ends the next day (e.g. 23:00–07:00). */
    val crossesMidnight: Boolean get() = !isOff && !endTime!!.isAfter(startTime!!)

    /** Worked interval for a shift that starts on [date]. */
    fun interval(date: LocalDate): Pair<LocalDateTime, LocalDateTime>? {
        if (isOff) return null
        val s = date.atTime(startTime!!)
        val e = (if (crossesMidnight) date.plusDays(1) else date).atTime(endTime!!)
        return s to e
    }

    fun paidMinutes(): Long {
        val (s, e) = interval(LocalDate.of(2000, 1, 3)) ?: return 0
        return (ChronoUnit.MINUTES.between(s, e) - breakMinutes).coerceAtLeast(0)
    }
}

/**
 * A repeating shift pattern: the user enters it once and every future day is
 * filled in. [cycle] holds shift codes; day 0 of the cycle is [anchor].
 * [overrides] records swaps and leave for single dates.
 */
@Serializable
data class ShiftRotation(
    val name: String,
    val anchor: String,
    val cycle: List<String>,
    val types: List<ShiftType>,
    val overrides: Map<String, String> = emptyMap(),
    /** Weekly hours before overtime starts (Indonesia: 40, UU Cipta Kerja). */
    val weeklyOvertimeThresholdHours: Int = 40,
    /** Monthly wage for the overtime pay estimate (any currency); null = not set. */
    val monthlyWage: Long? = null,
) {
    init {
        require(cycle.isNotEmpty()) { "cycle must not be empty" }
        require(cycle.all { c -> types.any { it.code == c } }) { "cycle uses an unknown shift code" }
    }

    val anchorDate: LocalDate get() = LocalDate.parse(anchor)

    fun type(code: String): ShiftType? = types.firstOrNull { it.code == code }

    /** Position in the cycle for [date] (0-based), ignoring overrides. */
    fun cycleIndex(date: LocalDate): Int =
        Math.floorMod(ChronoUnit.DAYS.between(anchorDate, date), cycle.size.toLong()).toInt()

    fun shiftOn(date: LocalDate): ShiftType? {
        val code = overrides[date.toString()] ?: cycle[cycleIndex(date)]
        return type(code)
    }

    fun isOverridden(date: LocalDate) = date.toString() in overrides

    fun withOverride(date: LocalDate, code: String?): ShiftRotation = copy(
        overrides = if (code == null || code == cycle[cycleIndex(date)]) overrides - date.toString()
        else overrides + (date.toString() to code),
    )

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun fromJson(text: String): ShiftRotation = json.decodeFromString(serializer(), text)
    }
}

data class WorkSummary(
    val shifts: Int,
    val workedMinutes: Long,
    val overtimeMinutes: Long,
    /** Minutes between 22:00 and 06:00 (night shift allowance). */
    val nightMinutes: Long,
    /** Minutes worked on shifts that start on a public holiday. */
    val holidayMinutes: Long,
    val countByCode: Map<String, Int>,
) {
    val workedHours: Double get() = workedMinutes / 60.0
    val overtimeHours: Double get() = overtimeMinutes / 60.0
}

object WorkHours {
    private val NIGHT_START = LocalTime.of(22, 0)
    private val NIGHT_END = LocalTime.of(6, 0)

    /** Night minutes inside [s, e): sum of overlaps with each 22:00–06:00 window. */
    fun nightMinutes(s: LocalDateTime, e: LocalDateTime): Long {
        var total = 0L
        var day = s.toLocalDate().minusDays(1)
        while (!day.isAfter(e.toLocalDate())) {
            val ns = day.atTime(NIGHT_START)
            val ne = day.plusDays(1).atTime(NIGHT_END)
            val a = if (s.isAfter(ns)) s else ns
            val b = if (e.isBefore(ne)) e else ne
            if (b.isAfter(a)) total += ChronoUnit.MINUTES.between(a, b)
            day = day.plusDays(1)
        }
        return total
    }

    /**
     * Summarises shifts starting in [from]..[to]. Overtime is counted per week
     * (weeks start on [weekStart]) above the rotation's weekly threshold, using
     * whole weeks so a month boundary does not hide overtime.
     */
    fun summarize(
        rotation: ShiftRotation,
        from: LocalDate,
        to: LocalDate,
        holidays: Set<LocalDate> = emptySet(),
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
    ): WorkSummary {
        var shifts = 0
        var worked = 0L
        var night = 0L
        var holiday = 0L
        val counts = mutableMapOf<String, Int>()
        var d = from
        while (!d.isAfter(to)) {
            val t = rotation.shiftOn(d)
            if (t != null) {
                counts[t.code] = (counts[t.code] ?: 0) + 1
                t.interval(d)?.let { (s, e) ->
                    shifts++
                    val paid = t.paidMinutes()
                    worked += paid
                    night += nightMinutes(s, e).coerceAtMost(paid)
                    if (d in holidays) holiday += paid
                }
            }
            d = d.plusDays(1)
        }

        // Overtime: for each week touching the range, minutes above the threshold,
        // attributed to the range in proportion to the days inside it.
        val threshold = rotation.weeklyOvertimeThresholdHours * 60L
        var overtime = 0L
        var week = from.with(TemporalAdjusters.previousOrSame(weekStart))
        while (!week.isAfter(to)) {
            var weekMinutes = 0L
            var inRangeMinutes = 0L
            for (i in 0L until 7L) {
                val day = week.plusDays(i)
                val m = rotation.shiftOn(day)?.paidMinutes() ?: 0L
                weekMinutes += m
                if (!day.isBefore(from) && !day.isAfter(to)) inRangeMinutes += m
            }
            val extra = (weekMinutes - threshold).coerceAtLeast(0)
            if (extra > 0 && weekMinutes > 0) overtime += extra * inRangeMinutes / weekMinutes
            week = week.plusWeeks(1)
        }
        return WorkSummary(shifts, worked, overtime, night, holiday, counts)
    }
}

/** Ready-made patterns; the user only picks the first day. */
object ShiftPresets {
    private const val BLUE = 0xFF1E88E5
    private const val ORANGE = 0xFFFB8C00
    private const val PURPLE = 0xFF5E35B1
    private const val GREEN = 0xFF43A047
    private const val GREY = 0xFF9E9E9E

    private val OFF_ID = ShiftType("L", "Libur", color = GREY)
    private val OFF_EN = ShiftType("O", "Off", color = GREY)

    data class Preset(val id: String, val name: Map<String, String>, val build: (anchor: LocalDate) -> ShiftRotation) {
        fun displayName(lang: String) = name[lang] ?: name.getValue("en")
    }

    val all: List<Preset> = listOf(
        Preset("factory_3shift", mapOf("id" to "Pabrik 3 shift (PPSSMMLL)", "en" to "3-shift factory (2 early, 2 late, 2 night, 2 off)")) { a ->
            ShiftRotation(
                name = "Pabrik 3 shift",
                anchor = a.toString(),
                cycle = listOf("P", "P", "S", "S", "M", "M", "L", "L"),
                types = listOf(
                    ShiftType("P", "Pagi", "07:00", "15:00", color = BLUE),
                    ShiftType("S", "Siang", "15:00", "23:00", color = ORANGE),
                    ShiftType("M", "Malam", "23:00", "07:00", color = PURPLE),
                    OFF_ID,
                ),
            )
        },
        Preset("nurse_psml", mapOf("id" to "Perawat (Pagi-Siang-Malam-Libur)", "en" to "Nurse (early-late-night-off)")) { a ->
            ShiftRotation(
                name = "Perawat",
                anchor = a.toString(),
                cycle = listOf("P", "S", "M", "L"),
                types = listOf(
                    ShiftType("P", "Pagi", "07:00", "14:00", color = BLUE),
                    ShiftType("S", "Siang", "14:00", "21:00", color = ORANGE),
                    ShiftType("M", "Malam", "21:00", "07:00", color = PURPLE),
                    OFF_ID,
                ),
            )
        },
        Preset("four_on_four_off", mapOf("id" to "12 jam: 4 masuk 4 libur", "en" to "12h: 4 on, 4 off")) { a ->
            ShiftRotation(
                name = "4 on 4 off",
                anchor = a.toString(),
                cycle = listOf("D", "D", "N", "N", "O", "O", "O", "O"),
                types = listOf(
                    ShiftType("D", "Day", "07:00", "19:00", breakMinutes = 60, color = BLUE),
                    ShiftType("N", "Night", "19:00", "07:00", breakMinutes = 60, color = PURPLE),
                    OFF_EN,
                ),
                weeklyOvertimeThresholdHours = 40,
            )
        },
        Preset("panama_223", mapOf("id" to "Panama 2-2-3 (12 jam)", "en" to "Panama 2-2-3 (12h)")) { a ->
            ShiftRotation(
                name = "2-2-3",
                anchor = a.toString(),
                cycle = listOf("D", "D", "O", "O", "D", "D", "D", "O", "O", "D", "D", "O", "O", "O"),
                types = listOf(ShiftType("D", "Day", "07:00", "19:00", breakMinutes = 60, color = BLUE), OFF_EN),
            )
        },
        Preset("security_2_2_2", mapOf("id" to "Satpam (2 pagi, 2 malam, 2 libur)", "en" to "Security (2 day, 2 night, 2 off)")) { a ->
            ShiftRotation(
                name = "Satpam",
                anchor = a.toString(),
                cycle = listOf("P", "P", "M", "M", "L", "L"),
                types = listOf(
                    ShiftType("P", "Pagi", "07:00", "19:00", color = GREEN),
                    ShiftType("M", "Malam", "19:00", "07:00", color = PURPLE),
                    OFF_ID,
                ),
            )
        },
        Preset("office_5_2", mapOf("id" to "Kantor (Senin–Jumat)", "en" to "Office (Mon–Fri)")) { a ->
            val monday = a.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            ShiftRotation(
                name = "Kantor",
                anchor = monday.toString(),
                cycle = listOf("K", "K", "K", "K", "K", "L", "L"),
                types = listOf(ShiftType("K", "Kerja", "08:00", "17:00", breakMinutes = 60, color = BLUE), OFF_ID),
            )
        },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
