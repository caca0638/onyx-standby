package com.standby.amoled.system

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.util.Log

/**
 * Process-local state shared between MainActivity and StandByAutoTriggerService
 * so pressing the power button while StandBy is visible cleanly turns the screen off
 * instead of immediately re-triggering AOD.
 */
object StandByRuntimeState {
    // Activity lifecycle and screen broadcasts are both handled on the main thread.
    internal val screenOffGuard = AodScreenOffGuard()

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

    internal fun log(context: Context, message: String) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d("OnyxAutoAod", message)
        }
    }
}

internal class AodScreenOffGuard {
    private enum class State { READY, WAITING_FOR_SCREEN_OFF, WAITING_FOR_SCREEN_ON }

    private var state = State.READY

    fun onAodDismissed() {
        state = State.WAITING_FOR_SCREEN_OFF
    }

    fun shouldSuppressScreenOff(): Boolean {
        if (state == State.READY) return false
        state = State.WAITING_FOR_SCREEN_ON
        return true
    }

    fun onScreenOn() {
        // SCREEN_ON for the AOD launch can arrive after the activity has dismissed itself.
        if (state == State.WAITING_FOR_SCREEN_ON) state = State.READY
    }

    fun onUserPresent() {
        state = State.READY
    }
}
