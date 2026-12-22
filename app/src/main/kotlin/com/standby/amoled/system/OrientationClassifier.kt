package com.standby.amoled.system

import kotlin.math.abs
import kotlin.math.sqrt

enum class ProximityState { UNKNOWN, NEAR, FAR }

enum class PhonePosture {
    LANDSCAPE,
    PORTRAIT,
    FLAT_UP,
    FACE_DOWN,
    INTERMEDIATE
}

/**
 * Pure orientation, stillness, pocket-detection, and eligibility rules for automatic
 * AMOLED AOD StandBy activation.
 */
object OrientationClassifier {

    const val DEFAULT_LOW_BATTERY_THRESHOLD = 15
    private const val EARTH_GRAVITY = 9.81f
    private const val MAX_GRAVITY_DEVIATION = 1.15f
    private const val MAX_SAMPLE_DELTA = 0.85f
    private const val POCKET_DARK_LUX_THRESHOLD = 2.0f

    /**
     * Classifies device posture from gravity/accelerometer values (m/s^2).
     *
     * Android sensor axes (portrait natural orientation):
     * - X: right (+) / left (-)
     * - Y: up (+) / down (-)
     * - Z: out of screen (+) / into back (-)
     */
    fun classify(ax: Float, ay: Float, az: Float): PhonePosture {
        val absX = abs(ax)
        val absY = abs(ay)
        val absZ = abs(az)

        // Screen facing straight down (table/pillow)
        if (az <= -7.5f && absX < 4.5f && absY < 4.5f) {
            return PhonePosture.FACE_DOWN
        }

        // Clearly sideways / landscape (desk stands ~31°+ while rejecting casual diagonal pocket tilts)
        if (absX >= 5.0f && absX > absY * 1.55f && az > -5.5f) {
            return PhonePosture.LANDSCAPE
        }

        // Clearly upright / portrait
        if (absY >= 5.8f && absY > absX * 1.45f) {
            return PhonePosture.PORTRAIT
        }

        // Lying flat face up on a table
        if (az >= 7.8f && absX < 4.2f && absY < 4.2f) {
            return PhonePosture.FLAT_UP
        }

        return PhonePosture.INTERMEDIATE
    }

    /**
     * Returns true when the accelerometer reading matches calm 1g gravity with minimal
     * sample-to-sample jitter, distinguishing a resting phone on a desk/stand from one
     * being swung into a pocket or carried in hand.
     */
    fun isStationarySample(
        ax: Float,
        ay: Float,
        az: Float,
        prevAx: Float?,
        prevAy: Float?,
        prevAz: Float?
    ): Boolean {
        val magnitude = sqrt(ax * ax + ay * ay + az * az)
        if (abs(magnitude - EARTH_GRAVITY) > MAX_GRAVITY_DEVIATION) {
            return false
        }
        if (prevAx == null || prevAy == null || prevAz == null) {
            return true
        }
        val delta = abs(ax - prevAx) + abs(ay - prevAy) + abs(az - prevAz)
        return delta <= MAX_SAMPLE_DELTA
    }

    /**
     * Multi-signal pocket detector:
     * - Proximity covered is always treated as pocket/covered.
     * - Very low ambient light combined with motion indicates a pocket (whereas a stationary
     *   phone on a dark nightstand stays allowed).
     */
    fun isLikelyInPocket(
        isProximityNear: Boolean,
        ambientLux: Float?,
        isStationary: Boolean
    ): Boolean {
        if (isProximityNear) return true
        return ambientLux != null && ambientLux <= POCKET_DARK_LUX_THRESHOLD && !isStationary
    }

    fun shouldTriggerStandBy(
        posture: PhonePosture,
        isProximityNear: Boolean,
        ambientLux: Float? = null,
        isStationary: Boolean = true
    ): Boolean {
        if (isLikelyInPocket(isProximityNear, ambientLux, isStationary)) return false
        return isStationary && posture == PhonePosture.LANDSCAPE
    }

    fun shouldAutoCloseStandBy(
        posture: PhonePosture,
        isProximityNear: Boolean,
        ambientLux: Float? = null,
        isStationary: Boolean = true
    ): Boolean {
        return isLikelyInPocket(isProximityNear, ambientLux, isStationary) ||
            posture == PhonePosture.PORTRAIT ||
            posture == PhonePosture.FACE_DOWN
    }

    private const val PROXIMITY_HOLD_MS = 350L
    private const val PROXIMITY_TIMEOUT_MS = 1500L

    fun classifyProximity(distance: Float, maxRange: Float): ProximityState = when {
        !distance.isFinite() || distance < 0f || !maxRange.isFinite() || maxRange <= 0f ->
            ProximityState.UNKNOWN
        distance < minOf(maxRange, 3f) -> ProximityState.NEAR
        else -> ProximityState.FAR
    }

    fun isProximityReadyForStandBy(
        hasProximitySensor: Boolean,
        state: ProximityState
    ): Boolean = proximityExitDelayMs(hasProximitySensor, state) == null

    // No deadline means proximity allows the normal posture checks to decide.
    fun proximityExitDelayMs(hasProximitySensor: Boolean, state: ProximityState): Long? = when (state) {
        ProximityState.NEAR -> PROXIMITY_HOLD_MS
        ProximityState.FAR -> null
        ProximityState.UNKNOWN -> if (hasProximitySensor) PROXIMITY_TIMEOUT_MS else null
    }

    fun isDefinitiveNonLandscape(
        posture: PhonePosture,
        isProximityNear: Boolean,
        isStationary: Boolean = true
    ): Boolean {
        return isProximityNear || (isStationary &&
            (posture == PhonePosture.PORTRAIT ||
                posture == PhonePosture.FACE_DOWN ||
                posture == PhonePosture.FLAT_UP))
    }

    fun shouldEarlyExitSensorWatch(
        posture: PhonePosture,
        isProximityNear: Boolean,
        nonLandscapeHeldMs: Long,
        proximityHoldMs: Long = PROXIMITY_HOLD_MS,
        postureHoldMs: Long = 1350L,
        isStationary: Boolean = true
    ): Boolean {
        if (!isDefinitiveNonLandscape(posture, isProximityNear, isStationary)) return false
        val requiredHoldMs = if (isProximityNear) proximityHoldMs else postureHoldMs
        return nonLandscapeHeldMs >= requiredHoldMs
    }

    fun isEligibleForScreenOffTrigger(
        autoAodEnabled: Boolean,
        chargingOnly: Boolean,
        isCharging: Boolean,
        wasStandByForeground: Boolean,
        elapsedSinceDismissMs: Long,
        dismissCooldownMs: Long = 2500L,
        lowBatteryGuardEnabled: Boolean = true,
        batteryLevelPercent: Int = 100,
        lowBatteryThreshold: Int = DEFAULT_LOW_BATTERY_THRESHOLD
    ): Boolean {
        if (!autoAodEnabled) return false
        if (chargingOnly && !isCharging) return false
        if (lowBatteryGuardEnabled && !isCharging && batteryLevelPercent in 1..lowBatteryThreshold) {
            return false
        }
        // If user pressed power button while StandBy was already on screen, keep screen OFF
        if (wasStandByForeground) return false
        if (elapsedSinceDismissMs in 0 until dismissCooldownMs) return false
        return true
    }
}
