package com.standby.amoled.system

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Window
import kotlin.math.abs

/**
 * Window display tuning for Onyx StandBy / AOD:
 * caps refresh rate to the lowest supported mode (<= 60 Hz when available)
 * and avoids redundant WindowManager attribute updates.
 */
object WindowDisplayHelper {

    const val MIN_WINDOW_BRIGHTNESS = 0.015f
    const val MAX_WINDOW_BRIGHTNESS = 1.0f
    private const val TARGET_SMOOTH_REFRESH_HZ = 60f
    private const val MIN_SMOOTH_REFRESH_HZ = 58f

    /**
     * Picks the lowest smooth refresh rate (>= 58Hz, ideally 60Hz) among same-resolution modes.
     * Avoids locking LTPO / cinema-mode phones to 24Hz or 30Hz, which makes touch swipes stutter.
     */
    internal fun selectPreferredRefreshRate(sameResolutionRates: List<Float>): Float? {
        if (sameResolutionRates.isEmpty()) return null
        val smoothRates = sameResolutionRates.filter { it >= MIN_SMOOTH_REFRESH_HZ }
        if (smoothRates.isNotEmpty()) {
            return smoothRates.minOrNull()
        }
        return sameResolutionRates.maxOrNull()
    }

    fun applyLowRefreshRate(window: Window) {
        val display = resolveDisplay(window)
        val params = window.attributes
        var changed = false

        val modes = display?.supportedModes
        val activeMode = display?.mode
        if (modes != null && activeMode != null) {
            val sameResolutionModes = modes.filter {
                it.physicalWidth == activeMode.physicalWidth &&
                    it.physicalHeight == activeMode.physicalHeight
            }
            val chosenRate = selectPreferredRefreshRate(sameResolutionModes.map { it.refreshRate })
            val chosenMode = chosenRate?.let { target ->
                sameResolutionModes.minByOrNull { abs(it.refreshRate - target) }
            }

            if (chosenMode != null) {
                if (params.preferredDisplayModeId != chosenMode.modeId) {
                    params.preferredDisplayModeId = chosenMode.modeId
                    changed = true
                }
                // Match chosenMode.refreshRate exactly so 90Hz-only panels don't conflict with modeId
                val targetHz = chosenMode.refreshRate
                if (abs(params.preferredRefreshRate - targetHz) > 0.5f) {
                    params.preferredRefreshRate = targetHz
                    changed = true
                }
            }
        }

        if (!changed && abs(params.preferredRefreshRate - TARGET_SMOOTH_REFRESH_HZ) > 0.5f && params.preferredRefreshRate == 0f) {
            params.preferredRefreshRate = TARGET_SMOOTH_REFRESH_HZ
            changed = true
        }

        if (changed) {
            window.attributes = params
        }
    }

    /**
     * Smooth OLED-friendly brightness ramp curve.
     * Dimming uses a gentle ease-out curve (1 - (1 - t)^2.2) so high-to-low drops feel gradual to human eyes;
     * waking uses a smooth cubic ease-out so the screen wakes promptly without flashing.
     */
    internal fun interpolateBrightness(start: Float, end: Float, fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        if (t <= 0f) return start.coerceIn(MIN_WINDOW_BRIGHTNESS, MAX_WINDOW_BRIGHTNESS)
        if (t >= 1f) return end.coerceIn(MIN_WINDOW_BRIGHTNESS, MAX_WINDOW_BRIGHTNESS)
        val eased = if (end < start) {
            val inv = 1.0 - t.toDouble()
            (1.0 - Math.pow(inv, 2.2)).toFloat()
        } else {
            val inv = 1f - t
            1f - inv * inv * inv
        }
        return (start + (end - start) * eased).coerceIn(MIN_WINDOW_BRIGHTNESS, MAX_WINDOW_BRIGHTNESS)
    }

    fun applyBrightness(window: Window, level: Float) {
        val clamped = level.coerceIn(MIN_WINDOW_BRIGHTNESS, MAX_WINDOW_BRIGHTNESS)
        val params = window.attributes
        if (abs(params.screenBrightness - clamped) > 0.001f) {
            params.screenBrightness = clamped
            window.attributes = params
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveDisplay(window: Window): Display? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val fromContext = runCatching { window.context.display }.getOrNull()
            if (fromContext != null) return fromContext
        }
        val fromWindowManager = runCatching { window.windowManager?.defaultDisplay }.getOrNull()
        if (fromWindowManager != null) return fromWindowManager
        return runCatching {
            val dm = window.context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            dm?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
    }
}
