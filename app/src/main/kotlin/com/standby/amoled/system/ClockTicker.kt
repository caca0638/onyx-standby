package com.standby.amoled.system

/**
 * Pure scheduling rules for the StandBy/AOD digital clock loop.
 * Avoids per-second wakeups and recompositions whenever seconds are not visibly displayed.
 */
object ClockTicker {

    const val NIGHT_SCHEDULE_START_HOUR = 22
    const val NIGHT_SCHEDULE_END_HOUR = 7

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
        val h = Math.floorMod(hourOfDay, 24)
        return h >= NIGHT_SCHEDULE_START_HOUR || h < NIGHT_SCHEDULE_END_HOUR
    }

    /**
     * Resolves active Night Mode. When auto-schedule is enabled, the user can still
     * tap the HUD toggle to override for the current window (resets at 22:00 / 07:00).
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
