package com.standby.amoled.system

import java.util.Locale

/**
 * Pure scheduling rules for the StandBy/AOD digital clock loop.
 * Avoids per-second wakeups and recompositions whenever seconds are not visibly displayed.
 */
object ClockTicker {

    const val MINUTES_PER_DAY = 24 * 60
    const val NIGHT_SCHEDULE_START_HOUR = 22
    const val NIGHT_SCHEDULE_END_HOUR = 7
    const val DEFAULT_NIGHT_START_MINUTES = NIGHT_SCHEDULE_START_HOUR * 60
    const val DEFAULT_NIGHT_END_MINUTES = NIGHT_SCHEDULE_END_HOUR * 60

    fun shouldTickEverySecond(showSeconds: Boolean, isAodDimmed: Boolean): Boolean {
        return showSeconds && !isAodDimmed
    }

    fun nextTickDelayMs(epochMs: Long, tickEverySecond: Boolean): Long {
        val periodMs = if (tickEverySecond) 1_000L else 60_000L
        val mod = Math.floorMod(epochMs, periodMs)
        val remaining = periodMs - mod
        return remaining.coerceAtLeast(50L)
    }

    /** Zero-sensor schedule window: 22:00..06:59 local time. */
    fun isWithinNightSchedule(hourOfDay: Int): Boolean {
        return isWithinNightSchedule(
            currentMinuteOfDay = Math.floorMod(hourOfDay, 24) * 60,
            startMinuteOfDay = DEFAULT_NIGHT_START_MINUTES,
            endMinuteOfDay = DEFAULT_NIGHT_END_MINUTES
        )
    }

    /**
     * Supports both overnight schedules (e.g. 22:00..07:00) and same-day schedules (e.g. 01:00..06:30).
     */
    fun isWithinNightSchedule(
        currentMinuteOfDay: Int,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int
    ): Boolean {
        val current = Math.floorMod(currentMinuteOfDay, MINUTES_PER_DAY)
        val start = Math.floorMod(startMinuteOfDay, MINUTES_PER_DAY)
        val end = Math.floorMod(endMinuteOfDay, MINUTES_PER_DAY)
        if (start == end) return false
        return if (start > end) {
            current >= start || current < end
        } else {
            current in start until end
        }
    }

    fun stepMinuteOfDay(minuteOfDay: Int, deltaMinutes: Int = 30): Int {
        return Math.floorMod(minuteOfDay + deltaMinutes, MINUTES_PER_DAY)
    }

    fun formatMinuteOfDay(
        minuteOfDay: Int,
        use24Hour: Boolean,
        amLabel: String = "AM",
        pmLabel: String = "PM"
    ): String {
        val normalized = Math.floorMod(minuteOfDay, MINUTES_PER_DAY)
        val hour24 = normalized / 60
        val minute = normalized % 60
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", hour24, minute)
        } else {
            val hour12 = when (val mod = hour24 % 12) {
                0 -> 12
                else -> mod
            }
            val suffix = if (hour24 < 12) amLabel else pmLabel
            String.format(Locale.US, "%d:%02d %s", hour12, minute, suffix)
        }
    }

    /**
     * Resolves active Night Mode. When auto-schedule is enabled, the user can still
     * tap the HUD toggle to override for the current window (resets on schedule transitions).
     */
    fun resolveEffectiveNightMode(
        manualNightMode: Boolean,
        autoScheduleEnabled: Boolean,
        isScheduledNightNow: Boolean,
        manualOverride: Boolean?
    ): Boolean {
        if (!autoScheduleEnabled) return manualNightMode
        return manualOverride ?: (manualNightMode || isScheduledNightNow)
    }
}
