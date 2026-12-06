package com.standby.amoled.system

import android.os.SystemClock

/**
 * Process-local state shared between MainActivity and StandByAutoTriggerService
 * so pressing the power button while StandBy is visible cleanly turns the screen off
 * instead of immediately re-triggering AOD.
 */
object StandByRuntimeState {

    @Volatile
    var isActivityForeground: Boolean = false
        private set

    @Volatile
    var isAodSessionActive: Boolean = false
        private set

    @Volatile
    var lastDismissedElapsedMs: Long = -10_000L
        private set

    @Volatile
    var lastPausedElapsedMs: Long = -10_000L
        private set

    fun markForeground(isAodSession: Boolean) {
        isActivityForeground = true
        isAodSessionActive = isAodSession
    }

    fun markPaused() {
        isActivityForeground = false
        lastPausedElapsedMs = SystemClock.elapsedRealtime()
    }

    fun markDismissed() {
        isActivityForeground = false
        isAodSessionActive = false
        lastDismissedElapsedMs = SystemClock.elapsedRealtime()
    }

    fun wasRecentlyInForeground(windowMs: Long = 1200L): Boolean {
        if (isActivityForeground) return true
        val elapsed = SystemClock.elapsedRealtime() - lastPausedElapsedMs
        return elapsed in 0..windowMs
    }

    fun elapsedSinceDismiss(): Long {
        return SystemClock.elapsedRealtime() - lastDismissedElapsedMs
    }
}
