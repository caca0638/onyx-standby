package com.standby.amoled.classic.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ClassicCalendarGrid(
    val year: Int,
    val monthZeroBased: Int,
    val todayDayOfMonth: Int,
    val weeks: List<List<Int?>>
)

data class OrbitalAngles(
    val hourSweepDeg: Float,
    val minuteSweepDeg: Float,
    val secondAngleDeg: Float?
)

object ClassicClockMath {
    const val MINUTES_PER_DAY = 24 * 60
    const val DEFAULT_NIGHT_START_MINUTES = 22 * 60
    const val DEFAULT_NIGHT_END_MINUTES = 7 * 60
    const val SEG_A = 1 shl 0
    const val SEG_B = 1 shl 1
    const val SEG_C = 1 shl 2
    const val SEG_D = 1 shl 3
    const val SEG_E = 1 shl 4
    const val SEG_F = 1 shl 5
    const val SEG_G = 1 shl 6

    private val SEVEN_SEGMENT_MASKS = intArrayOf(
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_E or SEG_F,
        SEG_B or SEG_C,
        SEG_A or SEG_B or SEG_D or SEG_E or SEG_G,
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_G,
        SEG_B or SEG_C or SEG_F or SEG_G,
        SEG_A or SEG_C or SEG_D or SEG_F or SEG_G,
        SEG_A or SEG_C or SEG_D or SEG_E or SEG_F or SEG_G,
        SEG_A or SEG_B or SEG_C,
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_E or SEG_F or SEG_G,
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_F or SEG_G
    )

    private val DOT_MATRIX_DIGITS_5X7 = arrayOf(
        intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110), // 0
        intArrayOf(0b010, 0b110, 0b010, 0b010, 0b010, 0b010, 0b111),             // 1 (3 cols)
        intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111), // 2
        intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b00001, 0b10001, 0b01110), // 3
        intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010), // 4
        intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110), // 5
        intArrayOf(0b01110, 0b10000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110), // 6
        intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000), // 7
        intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110), // 8
        intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00001, 0b01110)  // 9
    )

    val ANALOG_TICK_COS = FloatArray(60) { i ->
        cos(Math.toRadians(i * 6.0 - 90.0)).toFloat()
    }
    val ANALOG_TICK_SIN = FloatArray(60) { i ->
        sin(Math.toRadians(i * 6.0 - 90.0)).toFloat()
    }
    val BURN_IN_X = FloatArray(12) { step ->
        (cos(step * 30.0 * PI / 180.0) * 8.0).toFloat()
    }
    val BURN_IN_Y = FloatArray(12) { step ->
        (sin(step * 30.0 * PI / 180.0) * 5.0).toFloat()
    }

    fun nextTickDelayMs(epochMs: Long, tickEverySecond: Boolean): Long {
        val stepMs = if (tickEverySecond) 1_000L else 60_000L
        val remainder = epochMs % stepMs
        val rawDelay = stepMs - remainder
        return rawDelay.coerceIn(50L, stepMs)
    }

    fun formatTwoDigits(value: Int): String {
        val v = value.coerceIn(0, 99)
        return if (v < 10) "0$v" else "$v"
    }

    fun sevenSegmentMaskForDigit(digit: Int): Int =
        SEVEN_SEGMENT_MASKS[digit.coerceIn(0, 9)]

    fun dotMatrixColsForDigit(digit: Int): Int =
        if (digit == 1) 3 else 5

    fun dotMatrixGridForDigit(digit: Int): IntArray =
        DOT_MATRIX_DIGITS_5X7[digit.coerceIn(0, 9)]

    fun buildCalendarGrid(epochMs: Long, sundayFirst: Boolean): ClassicCalendarGrid {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        cal.set(Calendar.DAY_OF_MONTH, 1)
        val firstDayOfWeekConst = cal.get(Calendar.DAY_OF_WEEK) // Sunday = 1 .. Saturday = 7
        val leadingBlanks = if (sundayFirst) {
            firstDayOfWeekConst - Calendar.SUNDAY
        } else {
            (firstDayOfWeekConst - Calendar.MONDAY + 7) % 7
        }

        val cells = ArrayList<Int?>(42)
        repeat(leadingBlanks) { cells.add(null) }
        for (d in 1..daysInMonth) {
            cells.add(d)
        }
        while (cells.size % 7 != 0) {
            cells.add(null)
        }
        while (cells.size < 42) {
            cells.add(null)
        }
        return ClassicCalendarGrid(
            year = year,
            monthZeroBased = month,
            todayDayOfMonth = today,
            weeks = cells.chunked(7)
        )
    }

    fun isWithinNightSchedule(
        currentMinuteOfDay: Int,
        startMinuteOfDay: Int = DEFAULT_NIGHT_START_MINUTES,
        endMinuteOfDay: Int = DEFAULT_NIGHT_END_MINUTES
    ): Boolean {
        val current = ((currentMinuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val start = ((startMinuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val end = ((endMinuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        return if (start == end) {
            false
        } else if (start < end) {
            current in start until end
        } else {
            current >= start || current < end
        }
    }

    fun resolveEffectiveNightMode(
        manualNightMode: Boolean,
        autoScheduleEnabled: Boolean,
        isScheduledNightNow: Boolean,
        manualOverride: Boolean?
    ): Boolean {
        if (manualOverride != null) return manualOverride
        return if (autoScheduleEnabled) {
            manualNightMode || isScheduledNightNow
        } else {
            manualNightMode
        }
    }

    fun effectiveClockSeconds(showSeconds: Boolean, effectiveNightMode: Boolean): Boolean =
        showSeconds && !effectiveNightMode

    fun formatAlarmCountdown(
        triggerTimeMs: Long,
        nowMs: Long,
        isCalendarReminder: Boolean,
        hourUnit: String,
        minUnit: String
    ): String? {
        if (isCalendarReminder || triggerTimeMs <= nowMs) return null
        val remainingMs = triggerTimeMs - nowMs
        if (remainingMs > 18L * 60L * 60_000L) return null
        if (remainingMs < 60_000L) return "<1 $minUnit"
        val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt()
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "$hours $hourUnit $mins $minUnit"
            hours > 0 -> "$hours $hourUnit"
            else -> "$mins $minUnit"
        }
    }

    fun formatEndTime(
        remainingMs: Long,
        nowEpochMs: Long,
        use24Hour: Boolean,
        amLabel: String = "AM",
        pmLabel: String = "PM",
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val endEpochMs = nowEpochMs + remainingMs.coerceAtLeast(0L)
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = endEpochMs }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return formatMinuteOfDay(minuteOfDay, use24Hour = use24Hour, amLabel = amLabel, pmLabel = pmLabel)
    }

    fun stepMinuteOfDay(minuteOfDay: Int, deltaMinutes: Int): Int {
        val raw = (minuteOfDay + deltaMinutes) % MINUTES_PER_DAY
        return if (raw < 0) raw + MINUTES_PER_DAY else raw
    }

    fun formatMinuteOfDay(
        minuteOfDay: Int,
        use24Hour: Boolean,
        amLabel: String = "AM",
        pmLabel: String = "PM"
    ): String {
        val normalized = ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val hour24 = normalized / 60
        val min = normalized % 60
        return if (use24Hour) {
            "${formatTwoDigits(hour24)}:${formatTwoDigits(min)}"
        } else {
            val h12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            val suffix = if (hour24 >= 12) pmLabel else amLabel
            "$h12:${formatTwoDigits(min)} $suffix"
        }
    }

    fun orbitalAngles(
        hour24: Int,
        minute: Int,
        second: Int,
        use24Hour: Boolean,
        showSeconds: Boolean
    ): OrbitalAngles {
        val minuteFrac = minute.coerceIn(0, 59) / 60f
        val hourFrac = if (use24Hour) {
            ((hour24 % 24) + minuteFrac) / 24f
        } else {
            ((hour24 % 12) + minuteFrac) / 12f
        }
        val secAngle = if (showSeconds) second.coerceIn(0, 59) * 6f else null
        return OrbitalAngles(
            hourSweepDeg = (hourFrac * 360f).coerceIn(0f, 360f),
            minuteSweepDeg = (minuteFrac * 360f).coerceIn(0f, 360f),
            secondAngleDeg = secAngle
        )
    }
}
