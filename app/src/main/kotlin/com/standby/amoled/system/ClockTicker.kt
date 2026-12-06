package com.standby.amoled.system

/**
 * Pure scheduling rules for the StandBy/AOD digital clock loop.
 * Avoids per-second wakeups and recompositions whenever seconds are not visibly displayed.
 */
object ClockTicker {

    fun shouldTickEverySecond(showSeconds: Boolean, isAodDimmed: Boolean): Boolean {
        return showSeconds && !isAodDimmed
    }

    fun nextTickDelayMs(epochMs: Long, tickEverySecond: Boolean): Long {
        val periodMs = if (tickEverySecond) 1_000L else 60_000L
        val mod = Math.floorMod(epochMs, periodMs)
        val remaining = periodMs - mod
        return remaining.coerceAtLeast(50L)
    }
}
