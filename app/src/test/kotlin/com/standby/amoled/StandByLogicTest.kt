package com.standby.amoled

import com.standby.amoled.data.BackgroundMode
import com.standby.amoled.data.ClockStyle
import com.standby.amoled.data.PhotoThemeStore
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.AppLanguage
import com.standby.amoled.i18n.AppStringsProvider
import com.standby.amoled.i18n.StringsEn
import com.standby.amoled.i18n.StringsEs
import com.standby.amoled.i18n.StringsTr
import com.standby.amoled.media.MediaPlaybackUiState
import com.standby.amoled.media.NotificationBadgeAggregator
import com.standby.amoled.media.NotificationBadgeCandidate
import com.standby.amoled.system.AlarmMonitor
import com.standby.amoled.system.AodScreenOffGuard
import com.standby.amoled.system.AppUpdateManager
import com.standby.amoled.system.BatteryMonitor
import com.standby.amoled.system.BatteryState
import com.standby.amoled.system.ChargeSource
import com.standby.amoled.system.ClockTicker
import com.standby.amoled.system.OrientationClassifier
import com.standby.amoled.system.ProximityState
import com.standby.amoled.ui.standby.effectiveClockSeconds
import com.standby.amoled.ui.standby.shouldTickSecondsOnPage
import com.standby.amoled.system.PhonePosture
import com.standby.amoled.system.PomodoroAlertPlayer
import com.standby.amoled.system.PomodoroPhase
import com.standby.amoled.system.PomodoroPreset
import com.standby.amoled.system.PomodoroSoundStyle
import com.standby.amoled.system.PomodoroState
import com.standby.amoled.system.WindowDisplayHelper
import com.standby.amoled.ui.standby.CalendarGridBuilder
import com.standby.amoled.ui.standby.ClockFaceGeometry
import com.standby.amoled.ui.standby.StandByLayoutMetrics
import com.standby.amoled.ui.theme.AccentPreset
import com.standby.amoled.ui.theme.AmoledColorSpectrum
import com.standby.amoled.ui.theme.BackgroundPreset
import com.standby.amoled.ui.theme.NightTintPreset
import com.standby.amoled.ui.theme.PhotoPaletteExtractor
import com.standby.amoled.ui.theme.TextPrimary
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class StandByLogicTest {

    @Test
    fun accentPresetAndCustomColorSpectrumAreConsistent() {
        assertEquals(12, AccentPreset.entries.size)
        assertEquals(AccentPreset.AMBER, AccentPreset.fromId("unknown"))
        assertEquals(AccentPreset.ICE_BLUE, AccentPreset.fromId("ice"))
        assertEquals(AccentPreset.WARM_SAND, AccentPreset.fromId("sand"))
        assertEquals(AccentPreset.SEAFOAM, AccentPreset.fromId("seafoam"))

        // Round-trip hue conversion stays accurate across the 360-degree spectrum
        for (hue in listOf(0f, 45f, 120f, 195f, 270f, 330f)) {
            val color = AmoledColorSpectrum.colorFromHue(hue)
            val recovered = AmoledColorSpectrum.hueFromArgb(color.toArgb())
            val diff = kotlin.math.abs(recovered - hue)
            assertTrue("Expected hue $hue near $recovered", diff < 3f || kotlin.math.abs(diff - 360f) < 3f)
        }

        // StandBySettings resolves customAccentArgb over preset when set
        val customArgb = 0xFF7CAEEB.toInt()
        val withCustom = StandBySettings(accentPreset = AccentPreset.AMBER, customAccentArgb = customArgb)
        assertEquals(Color(customArgb), withCustom.resolvedAccentColor)
        assertEquals(AccentPreset.AMBER.color, StandBySettings(accentPreset = AccentPreset.AMBER).resolvedAccentColor)
        assertEquals("#7CAEEB", AmoledColorSpectrum.formatHex(customArgb))
    }

    @Test
    fun mediaPositionAdvancesWhenPlaying() {
        val state = MediaPlaybackUiState(
            hasPermission = true,
            hasActiveSession = true,
            isPlaying = true,
            durationMs = 180_000L,
            positionMs = 30_000L,
            lastPositionUpdateElapsedMs = 10_000L,
            playbackSpeed = 1f
        )

        assertEquals(45_000L, state.currentPositionMs(nowElapsedMs = 25_000L))
        assertEquals(180_000L, state.currentPositionMs(nowElapsedMs = 999_999L))
    }

    @Test
    fun mediaPositionStaysFixedWhenPaused() {
        val state = MediaPlaybackUiState(
            hasPermission = true,
            hasActiveSession = true,
            isPlaying = false,
            durationMs = 180_000L,
            positionMs = 42_000L,
            lastPositionUpdateElapsedMs = 10_000L,
            playbackSpeed = 1f
        )

        assertEquals(42_000L, state.currentPositionMs(nowElapsedMs = 50_000L))
    }

    @Test
    fun orientationClassifierDetectsLandscapePortraitFlatAndFaceDown() {
        // Sideways left and right (including tilted desk stand)
        assertEquals(PhonePosture.LANDSCAPE, OrientationClassifier.classify(ax = 9.5f, ay = 0.5f, az = 1.5f))
        assertEquals(PhonePosture.LANDSCAPE, OrientationClassifier.classify(ax = -6.8f, ay = 1.2f, az = 6.9f))

        // Upright portrait
        assertEquals(PhonePosture.PORTRAIT, OrientationClassifier.classify(ax = 0.4f, ay = 9.6f, az = 1.2f))

        // Flat face up on desk
        assertEquals(PhonePosture.FLAT_UP, OrientationClassifier.classify(ax = 0.2f, ay = 0.3f, az = 9.7f))

        // Face down on table
        assertEquals(PhonePosture.FACE_DOWN, OrientationClassifier.classify(ax = 0.3f, ay = 0.4f, az = -9.6f))
    }

    @Test
    fun triggerAndAutoCloseRespectProximityAndPosture() {
        assertTrue(OrientationClassifier.shouldTriggerStandBy(PhonePosture.LANDSCAPE, isProximityNear = false))
        assertFalse(OrientationClassifier.shouldTriggerStandBy(PhonePosture.LANDSCAPE, isProximityNear = true))
        assertFalse(OrientationClassifier.shouldTriggerStandBy(PhonePosture.PORTRAIT, isProximityNear = false))
        assertFalse(OrientationClassifier.shouldTriggerStandBy(PhonePosture.FLAT_UP, isProximityNear = false))

        assertTrue(OrientationClassifier.shouldAutoCloseStandBy(PhonePosture.PORTRAIT, isProximityNear = false))
        assertTrue(OrientationClassifier.shouldAutoCloseStandBy(PhonePosture.LANDSCAPE, isProximityNear = true))
        assertTrue(OrientationClassifier.shouldAutoCloseStandBy(PhonePosture.FACE_DOWN, isProximityNear = false))
        assertFalse(OrientationClassifier.shouldAutoCloseStandBy(PhonePosture.LANDSCAPE, isProximityNear = false))
    }

    @Test
    fun screenOffEligibilitySupportsBatteryAndPreventsPowerButtonLoop() {
        // Works on battery when chargingOnly is false
        assertTrue(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = false,
                isCharging = false,
                wasStandByForeground = false,
                elapsedSinceDismissMs = 5_000L
            )
        )

        // Blocked on battery when chargingOnly is true
        assertFalse(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = true,
                isCharging = false,
                wasStandByForeground = false,
                elapsedSinceDismissMs = 5_000L
            )
        )

        // Does not re-trigger if StandBy was already on screen when user pressed power button
        assertFalse(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = false,
                isCharging = true,
                wasStandByForeground = true,
                elapsedSinceDismissMs = 5_000L
            )
        )

        // Respects dismiss cooldown
        assertFalse(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = false,
                isCharging = true,
                wasStandByForeground = false,
                elapsedSinceDismissMs = 800L
            )
        )
    }

    @Test
    fun aodDismissalSuppressesScreenOffUntilTheNextWake() {
        val guard = AodScreenOffGuard()
        assertFalse(guard.shouldSuppressScreenOff())

        guard.onAodDismissed()
        guard.onScreenOn() // The wake broadcast from the dismissed AOD arrives late.
        assertTrue(guard.shouldSuppressScreenOff())
        assertTrue(guard.shouldSuppressScreenOff()) // Duplicate screen-off while still asleep.

        guard.onScreenOn()
        assertFalse(guard.shouldSuppressScreenOff())

        guard.onAodDismissed()
        guard.onUserPresent() // A real unlock happened before Android turned the screen off.
        assertFalse(guard.shouldSuppressScreenOff())
    }

    @Test
    fun autoAodRequiresAProximityReadingOnlyWhenTheSensorExists() {
        assertTrue(OrientationClassifier.isProximityReadyForStandBy(false, ProximityState.UNKNOWN))
        assertFalse(OrientationClassifier.isProximityReadyForStandBy(true, ProximityState.UNKNOWN))
        assertFalse(OrientationClassifier.isProximityReadyForStandBy(true, ProximityState.NEAR))
        assertTrue(OrientationClassifier.isProximityReadyForStandBy(true, ProximityState.FAR))
        assertFalse(OrientationClassifier.shouldTriggerStandBy(PhonePosture.LANDSCAPE, isProximityNear = true))
    }

    @Test
    fun proximityDeadlinesOnlyApplyWhileWakeIsBlocked() {
        assertEquals(1500L, OrientationClassifier.proximityExitDelayMs(true, ProximityState.UNKNOWN))
        assertEquals(350L, OrientationClassifier.proximityExitDelayMs(true, ProximityState.NEAR))
        assertTrue(OrientationClassifier.proximityExitDelayMs(true, ProximityState.FAR) == null)
        assertTrue(OrientationClassifier.proximityExitDelayMs(false, ProximityState.UNKNOWN) == null)
    }

    @Test
    fun proximitySamplesRespectShortRangeAndRejectInvalidReadings() {
        assertEquals(ProximityState.NEAR, OrientationClassifier.classifyProximity(0f, 1f))
        assertEquals(ProximityState.FAR, OrientationClassifier.classifyProximity(1f, 1f))
        assertEquals(ProximityState.NEAR, OrientationClassifier.classifyProximity(2.99f, 5f))
        assertEquals(ProximityState.FAR, OrientationClassifier.classifyProximity(3f, 5f))
        for (invalid in listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(ProximityState.UNKNOWN, OrientationClassifier.classifyProximity(invalid, 5f))
            assertEquals(ProximityState.UNKNOWN, OrientationClassifier.classifyProximity(1f, invalid))
        }
        assertEquals(ProximityState.UNKNOWN, OrientationClassifier.classifyProximity(0f, 0f))
    }

    @Test
    fun onlyVisibleClockPagesTickEverySecondWhenAwake() {
        for (page in 0..3) {
            assertEquals(page < 2, shouldTickSecondsOnPage(page, effectiveShowSeconds = true))
            assertFalse(shouldTickSecondsOnPage(page, effectiveShowSeconds = false))
        }
    }

    @Test
    fun nightAndDimmedClocksSuppressSecondsUntilNormalModeReturns() {
        val settings = StandBySettings(showSeconds = true)
        for (night in listOf(false, true)) {
            for (dimmed in listOf(false, true)) {
                val seconds = effectiveClockSeconds(settings.showSeconds, night, dimmed)
                assertEquals(!night && !dimmed, seconds)
                assertEquals(seconds, shouldTickSecondsOnPage(0, seconds))
                assertFalse(effectiveClockSeconds(false, night, dimmed))
            }
        }
        assertTrue(effectiveClockSeconds(settings.showSeconds, effectiveNightMode = false, isAodDimmed = false))
    }

    @Test
    fun clockTickerAlignsToMinutesUnlessSecondsVisiblyActive() {
        assertFalse(ClockTicker.shouldTickEverySecond(showSeconds = false, isAodDimmed = false))
        assertFalse(ClockTicker.shouldTickEverySecond(showSeconds = true, isAodDimmed = true))
        assertTrue(ClockTicker.shouldTickEverySecond(showSeconds = true, isAodDimmed = false))

        // 15 seconds into a minute -> 45,000 ms until next minute
        assertEquals(45_000L, ClockTicker.nextTickDelayMs(epochMs = 75_000L, tickEverySecond = false))
        // Exact minute boundary -> full 60,000 ms
        assertEquals(60_000L, ClockTicker.nextTickDelayMs(epochMs = 120_000L, tickEverySecond = false))
        // Very close to boundary -> clamped to at least 50 ms
        assertEquals(50L, ClockTicker.nextTickDelayMs(epochMs = 119_990L, tickEverySecond = false))

        // Per-second mode: 250 ms into a second -> 750 ms
        assertEquals(750L, ClockTicker.nextTickDelayMs(epochMs = 10_250L, tickEverySecond = true))
        assertEquals(1_000L, ClockTicker.nextTickDelayMs(epochMs = 10_000L, tickEverySecond = true))
    }

    @Test
    fun sensorWatchEarlyExitsForStableNonLandscapeAndPocket() {
        assertTrue(OrientationClassifier.isDefinitiveNonLandscape(PhonePosture.PORTRAIT, isProximityNear = false))
        assertTrue(OrientationClassifier.isDefinitiveNonLandscape(PhonePosture.FACE_DOWN, isProximityNear = false))
        assertTrue(OrientationClassifier.isDefinitiveNonLandscape(PhonePosture.FLAT_UP, isProximityNear = false))
        assertTrue(OrientationClassifier.isDefinitiveNonLandscape(PhonePosture.LANDSCAPE, isProximityNear = true))
        assertFalse(OrientationClassifier.isDefinitiveNonLandscape(PhonePosture.LANDSCAPE, isProximityNear = false))
        assertFalse(OrientationClassifier.isDefinitiveNonLandscape(PhonePosture.INTERMEDIATE, isProximityNear = false))

        // Pocket/proximity exits quickly (~350ms)
        assertFalse(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.INTERMEDIATE,
                isProximityNear = true,
                nonLandscapeHeldMs = 200L
            )
        )
        assertTrue(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.INTERMEDIATE,
                isProximityNear = true,
                nonLandscapeHeldMs = 350L
            )
        )

        // Upright portrait / flat table exits after ~1.35s
        assertFalse(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.PORTRAIT,
                isProximityNear = false,
                nonLandscapeHeldMs = 1000L
            )
        )
        assertTrue(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.PORTRAIT,
                isProximityNear = false,
                nonLandscapeHeldMs = 1350L
            )
        )
        assertTrue(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.FLAT_UP,
                isProximityNear = false,
                nonLandscapeHeldMs = 1400L
            )
        )
        assertFalse(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.PORTRAIT,
                isProximityNear = false,
                nonLandscapeHeldMs = 1400L,
                isStationary = false
            )
        )
        assertTrue(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.PORTRAIT,
                isProximityNear = true,
                nonLandscapeHeldMs = 350L,
                isStationary = false
            )
        )

        // Never early-exits while phone is landscape or being rotated
        assertFalse(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.LANDSCAPE,
                isProximityNear = false,
                nonLandscapeHeldMs = 5000L
            )
        )
        assertFalse(
            OrientationClassifier.shouldEarlyExitSensorWatch(
                posture = PhonePosture.INTERMEDIATE,
                isProximityNear = false,
                nonLandscapeHeldMs = 5000L
            )
        )
    }

    @Test
    fun thermalWarningUsesInclusiveThresholdsAndClearsWithoutData() {
        assertFalse(BatteryMonitor.resolveThermalWarningVisible(null, true))
        assertFalse(BatteryMonitor.resolveThermalWarningVisible(419, false))
        assertTrue(BatteryMonitor.resolveThermalWarningVisible(420, false))
        assertTrue(BatteryMonitor.resolveThermalWarningVisible(430, true))
        assertTrue(BatteryMonitor.resolveThermalWarningVisible(401, true))
        assertFalse(BatteryMonitor.resolveThermalWarningVisible(400, true))
        assertFalse(BatteryMonitor.resolveThermalWarningVisible(399, false))
    }

    @Test
    fun batteryLabelsRoundTemperatureAndCeilMinutes() {
        assertEquals("36°C", BatteryMonitor.formatTempC(364))
        assertEquals("37°C", BatteryMonitor.formatTempC(365))
        assertEquals("<1dk", BatteryMonitor.formatChargeDuration(59_999L, "sa", "dk"))
        assertEquals("1dk", BatteryMonitor.formatChargeDuration(60_000L, "sa", "dk"))
        assertEquals("2dk", BatteryMonitor.formatChargeDuration(60_001L, "sa", "dk"))
        assertEquals("1h", BatteryMonitor.formatChargeDuration(3_599_999L, "h", "m"))
        assertEquals("1h 1m", BatteryMonitor.formatChargeDuration(3_600_001L, "h", "m"))
    }

    @Test
    fun alarmCountdownOnlyShowsUpcomingAlarmsWithinEighteenHours() {
        val now = 1_700_000_000_000L
        val limit = 18L * 3_600_000L
        fun countdown(delta: Long, calendar: Boolean = false) =
            AlarmMonitor.formatAlarmCountdown(now + delta, now, calendar, "sa", "dk")

        assertEquals(null, countdown(-1L))
        assertEquals(null, countdown(0L))
        assertEquals(null, countdown(60_000L, calendar = true))
        assertEquals("<1dk", countdown(59_999L))
        assertEquals("1dk", countdown(60_000L))
        assertEquals("1sa 1dk", countdown(3_600_001L))
        assertEquals("18sa", countdown(limit))
        assertEquals(null, countdown(limit + 1L))
    }

    @Test
    fun pomodoroEndTimeRespectsMidnightClockFormatAndZone() {
        val utc = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 1, 1, 23, 45, 0, 0, utc).toInstant().toEpochMilli()
        val remaining = 30L * 60_000L
        assertEquals("00:15", PomodoroState.formatEndTime(remaining, now, true, utc))
        assertEquals("12:15 AM", PomodoroState.formatEndTime(remaining, now, false, utc, Locale.US))
        assertEquals("03:15", PomodoroState.formatEndTime(remaining, now, true, ZoneId.of("+03:00")))
        assertEquals("11:45 PM", PomodoroState.formatEndTime(0L, now, false, utc))
    }

    @Test
    fun batteryStateOnlyTracksVisibleUiFields() {
        val a = BatteryState(levelPercent = 82, isCharging = true, isFull = false, chargeSource = ChargeSource.AC)
        val b = BatteryState(levelPercent = 82, isCharging = true, isFull = false, chargeSource = ChargeSource.AC)
        val c = a.copy(levelPercent = 83)
        assertEquals(a, b)
        assertFalse(a == c)
    }

    @Test
    fun brightnessMinimumAndMediaEndBoundsAreConsistent() {
        assertEquals(0.015f, WindowDisplayHelper.MIN_WINDOW_BRIGHTNESS, 0.0001f)
        assertTrue(StandBySettings().aodBrightnessLevel >= WindowDisplayHelper.MIN_WINDOW_BRIGHTNESS)

        val zeroDuration = MediaPlaybackUiState(
            hasPermission = true,
            hasActiveSession = true,
            isPlaying = true,
            durationMs = 0L,
            positionMs = 12_000L,
            lastPositionUpdateElapsedMs = 1_000L
        )
        assertEquals(0L, zeroDuration.currentPositionMs(nowElapsedMs = 20_000L))
    }

    @Test
    fun layoutMetricsScaleAcrossCompactStandardAndLargePhones() {
        val compact = StandByLayoutMetrics.compute(widthDp = 640f, heightDp = 360f, isLandscape = true)
        val standard = StandByLayoutMetrics.compute(widthDp = 850f, heightDp = 390f, isLandscape = true)
        val large = StandByLayoutMetrics.compute(widthDp = 960f, heightDp = 440f, isLandscape = true)

        assertTrue(compact.splitClockNormalSp < standard.splitClockNormalSp)
        assertTrue(standard.giantClockNormalSp < large.giantClockNormalSp)
        assertTrue(compact.spotlightArtworkDp < standard.spotlightArtworkDp)
        assertTrue(compact.splitClockCompactSp < compact.splitClockNormalSp)

        // Large system fontScale must compensate so rendered clock size stays bounded
        val scaledFont = StandByLayoutMetrics.compute(
            widthDp = 850f,
            heightDp = 390f,
            isLandscape = true,
            fontScale = 1.4f
        )
        assertEquals(standard.splitClockNormalSp, scaledFont.splitClockNormalSp * 1.4f, 0.05f)
        assertEquals(standard.giantClockNormalSp, scaledFont.giantClockNormalSp * 1.4f, 0.05f)
    }

    @Test
    fun refreshRateSelectorPrefersSmooth60HzOverChoppyLowHzModes() {
        // LTPO / cinema phones exposing 24/30/48/60/120Hz should select 60Hz, not 24Hz
        assertEquals(60f, WindowDisplayHelper.selectPreferredRefreshRate(listOf(24f, 30f, 48f, 60f, 120f))!!, 0.01f)
        // Standard 60/120Hz phone selects 60Hz
        assertEquals(60f, WindowDisplayHelper.selectPreferredRefreshRate(listOf(60f, 120f))!!, 0.01f)
        // 90Hz/120Hz-only panel selects 90Hz
        assertEquals(90f, WindowDisplayHelper.selectPreferredRefreshRate(listOf(90f, 120f))!!, 0.01f)
        // Unusual panel with only sub-58Hz modes falls back to highest available
        assertEquals(48f, WindowDisplayHelper.selectPreferredRefreshRate(listOf(24f, 48f))!!, 0.01f)
    }

    @Test
    fun pocketProtectionStillnessAndLowBatteryGuardWorkAccurately() {
        // Calm 1g reading resting on desk is stationary
        assertTrue(
            OrientationClassifier.isStationarySample(
                ax = 9.75f, ay = 0.2f, az = 0.8f,
                prevAx = 9.72f, prevAy = 0.25f, prevAz = 0.78f
            )
        )
        // Phone swinging into pocket (high delta or >1g acceleration) is NOT stationary
        assertFalse(
            OrientationClassifier.isStationarySample(
                ax = 12.4f, ay = 1.5f, az = 1.2f,
                prevAx = 9.7f, prevAy = 0.2f, prevAz = 0.8f
            )
        )
        assertFalse(
            OrientationClassifier.isStationarySample(
                ax = 8.1f, ay = 1.4f, az = 5.4f,
                prevAx = 9.6f, prevAy = 0.2f, prevAz = 0.9f
            )
        )

        // Dark nightstand (0.5 lux) + stationary + not covered -> NOT a pocket, triggers cleanly
        assertFalse(OrientationClassifier.isLikelyInPocket(isProximityNear = false, ambientLux = 0.5f, isStationary = true))
        assertTrue(
            OrientationClassifier.shouldTriggerStandBy(
                posture = PhonePosture.LANDSCAPE,
                isProximityNear = false,
                ambientLux = 0.5f,
                isStationary = true
            )
        )

        // Dark (0.5 lux) + moving -> pocket! Must NOT trigger and SHOULD auto-close
        assertTrue(OrientationClassifier.isLikelyInPocket(isProximityNear = false, ambientLux = 0.5f, isStationary = false))
        assertFalse(
            OrientationClassifier.shouldTriggerStandBy(
                posture = PhonePosture.LANDSCAPE,
                isProximityNear = false,
                ambientLux = 0.5f,
                isStationary = false
            )
        )
        assertTrue(
            OrientationClassifier.shouldAutoCloseStandBy(
                posture = PhonePosture.LANDSCAPE,
                isProximityNear = false,
                ambientLux = 0.5f,
                isStationary = false
            )
        )

        // Low battery guard blocks <= 15% on battery, allows when charging or guard disabled
        assertFalse(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = false,
                isCharging = false,
                wasStandByForeground = false,
                elapsedSinceDismissMs = 5_000L,
                lowBatteryGuardEnabled = true,
                batteryLevelPercent = 14
            )
        )
        assertTrue(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = false,
                isCharging = true,
                wasStandByForeground = false,
                elapsedSinceDismissMs = 5_000L,
                lowBatteryGuardEnabled = true,
                batteryLevelPercent = 10
            )
        )
        assertTrue(
            OrientationClassifier.isEligibleForScreenOffTrigger(
                autoAodEnabled = true,
                chargingOnly = false,
                isCharging = false,
                wasStandByForeground = false,
                elapsedSinceDismissMs = 5_000L,
                lowBatteryGuardEnabled = false,
                batteryLevelPercent = 10
            )
        )
    }

    @Test
    fun clockStyleCyclesAllEightStylesAndFallsBackSafely() {
        assertEquals(ClockStyle.BOLD_DIGITAL, ClockStyle.fromId("unknown"))
        assertEquals(8, ClockStyle.entries.size)
        assertEquals(ClockStyle.ANALOG, ClockStyle.fromId("analog"))
        assertEquals(ClockStyle.RETRO_FLIP, ClockStyle.fromId("flip"))
        assertEquals(ClockStyle.ULTRA_MINIMAL, ClockStyle.fromId("minimal"))
        assertEquals(ClockStyle.DOT_MATRIX, ClockStyle.fromId("dot_matrix"))
        assertEquals(ClockStyle.HOLLOW_OUTLINE, ClockStyle.fromId("hollow"))
        assertEquals(ClockStyle.ORBITAL, ClockStyle.fromId("orbital"))
        assertEquals(ClockStyle.SEVEN_SEGMENT, ClockStyle.fromId("vfd"))

        var cursor = ClockStyle.BOLD_DIGITAL
        val visited = mutableSetOf<ClockStyle>()
        repeat(ClockStyle.entries.size) {
            visited.add(cursor)
            cursor = cursor.next()
        }
        assertEquals(ClockStyle.entries.size, visited.size)
        assertEquals(ClockStyle.BOLD_DIGITAL, cursor)
    }

    @Test
    fun clockFaceGeometryTablesAndOrbitalAnglesAreExact() {
        // 60-tick & 12-hour LUTs
        assertEquals(60, ClockFaceGeometry.ANALOG_TICK_COS.size)
        assertEquals(12, ClockFaceGeometry.ANALOG_HOUR_COS.size)
        assertEquals(0f, ClockFaceGeometry.ANALOG_TICK_COS[0], 0.001f)
        assertEquals(-1f, ClockFaceGeometry.ANALOG_TICK_SIN[0], 0.001f)
        assertEquals(1f, ClockFaceGeometry.ANALOG_TICK_COS[15], 0.001f)
        assertEquals(0f, ClockFaceGeometry.ANALOG_TICK_SIN[15], 0.001f)
        assertEquals(1f, ClockFaceGeometry.ANALOG_HOUR_COS[3], 0.001f)
        assertEquals(0f, ClockFaceGeometry.ANALOG_HOUR_SIN[3], 0.001f)

        // Proportional Dot-Matrix widths: '1' is 3 columns wide, '0'..'9' (others) are 5 columns wide
        assertEquals(3, ClockFaceGeometry.dotMatrixColsForDigit(1))
        assertEquals(5, ClockFaceGeometry.dotMatrixColsForDigit(9))
        assertTrue(ClockFaceGeometry.dotMatrixTotalCols(1, 9, 0, 7) < ClockFaceGeometry.dotMatrixTotalCols(2, 3, 5, 9))
        for (d in 0..9) {
            val grid = ClockFaceGeometry.dotMatrixGridForDigit(d)
            assertEquals(7, grid.size)
            assertTrue(grid.any { it != 0 })
        }

        // 7-segment masks: 8 turns on all 7 segments, 1 turns on only B and C
        assertEquals(0b1111111, ClockFaceGeometry.sevenSegmentMaskForDigit(8))
        assertEquals(ClockFaceGeometry.SEG_B or ClockFaceGeometry.SEG_C, ClockFaceGeometry.sevenSegmentMaskForDigit(1))

        // Orbital angles at 06:30 in 12h mode -> hour ~54% (195 deg), minute 50% (180 deg)
        val angles = ClockFaceGeometry.orbitalAngles(
            hour24 = 6,
            minute = 30,
            second = 15,
            use24Hour = false,
            showSeconds = false
        )
        assertEquals(180f, angles.minuteSweepDeg, 0.5f)
        assertEquals(195f, angles.hourSweepDeg, 0.5f)
        assertEquals(null, angles.secondAngleDeg)
    }

    @Test
    fun alarmMonitorDistinguishesCalendarRemindersFromClockAlarms() {
        assertTrue(AlarmMonitor.isCalendarReminderSource("com.android.providers.calendar"))
        assertTrue(AlarmMonitor.isCalendarReminderSource("com.samsung.android.calendar"))
        assertFalse(AlarmMonitor.isCalendarReminderSource("com.sec.android.app.clockpackage"))
        assertFalse(AlarmMonitor.isCalendarReminderSource(null))
    }

    @Test
    fun alarmMonitorFormatsNearAndFutureAlarms() {
        val zone = ZoneId.of("Europe/Istanbul")
        val now = ZonedDateTime.of(2026, 12, 6, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val tomorrowMorning = ZonedDateTime.of(2026, 12, 7, 7, 30, 0, 0, zone).toInstant().toEpochMilli()
        val threeDaysLater = ZonedDateTime.of(2026, 12, 9, 8, 15, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("07:30", AlarmMonitor.formatAlarmLabel(tomorrowMorning, now, use24Hour = true, zoneId = zone))
        val multiDay = AlarmMonitor.formatAlarmLabel(threeDaysLater, now, use24Hour = true, zoneId = zone)
        assertTrue(multiDay.endsWith("08:15") && multiDay.length > 5)
    }

    @Test
    fun notificationBadgeAggregatorFiltersNoiseGroupsByPackageAndCapsCount() {
        val ownPkg = "com.standby.amoled"
        val candidates = listOf(
            // Filtered noise
            NotificationBadgeCandidate(ownPkg, 900L, false, false, false, null),
            NotificationBadgeCandidate("com.spotify.music", 850L, true, false, false, "transport"),
            NotificationBadgeCandidate("com.whatsapp", 800L, false, true, false, "msg"), // group summary
            NotificationBadgeCandidate("com.android.systemui", 790L, false, false, true, "sys"),
            // Valid notifications (6 unique apps, WhatsApp has 2)
            NotificationBadgeCandidate("com.whatsapp", 700L, false, false, false, "msg"),
            NotificationBadgeCandidate("com.whatsapp", 650L, false, false, false, "msg"),
            NotificationBadgeCandidate("com.instagram.android", 600L, false, false, false, "social"),
            NotificationBadgeCandidate("org.telegram.messenger", 500L, false, false, false, "msg"),
            NotificationBadgeCandidate("com.google.android.gm", 400L, false, false, false, "email"),
            NotificationBadgeCandidate("com.Slack", 300L, false, false, false, "msg"),
            NotificationBadgeCandidate("com.old.app", 200L, false, false, false, "msg")
        )

        val result = NotificationBadgeAggregator.aggregate(candidates, ownPackageName = ownPkg, maxApps = 5)
        assertEquals(5, result.items.size)
        assertEquals(1, result.overflowCount)
        assertEquals("com.whatsapp", result.items[0].packageName)
        assertEquals(2, result.items[0].count)
        assertEquals("com.instagram.android", result.items[1].packageName)
    }

    @Test
    fun pomodoroEngineCountdownPauseAdvanceAndAodIntervalsWork() {
        val initial = PomodoroState(preset = PomodoroPreset.CLASSIC)
        assertEquals(25 * 60_000L, initial.remainingMs(1_000L))

        val running = initial.start(nowElapsedMs = 10_000L)
        assertTrue(running.isRunning)
        assertEquals(25 * 60_000L - 5_000L, running.remainingMs(15_000L))

        val paused = running.pause(nowElapsedMs = 70_000L)
        assertFalse(paused.isRunning)
        assertEquals(24 * 60_000L, paused.remainingMs(999_999L))

        val completed = paused.advancePhase(completedNaturally = true)
        assertEquals(PomodoroPhase.BREAK, completed.phase)
        assertEquals(1, completed.completedFocusSessions)
        assertEquals(5 * 60_000L, completed.remainingMs(0L))

        // Tick intervals: 1s awake, 60s AOD dimmed
        assertEquals(750L, PomodoroState.nextTickDelayMs(remainingMs = 120_750L, isAodDimmed = false))
        assertEquals(15_000L, PomodoroState.nextTickDelayMs(remainingMs = 135_000L, isAodDimmed = true))
        assertEquals(60_000L, PomodoroState.nextTickDelayMs(remainingMs = 120_000L, isAodDimmed = true))

        // Formatting: exact seconds awake, minute-rounded in AOD dimmed
        assertEquals("24:15", PomodoroState.formatCountdown(24 * 60_000L + 15_000L, isAodDimmed = false))
        assertEquals("25:00", PomodoroState.formatCountdown(24 * 60_000L + 15_000L, isAodDimmed = true))
    }

    @Test
    fun layoutMetricsScaleAnalogCanvasAndPomodoroRingsAcrossPhones() {
        val compact = StandByLayoutMetrics.compute(widthDp = 640f, heightDp = 360f, isLandscape = true)
        val large = StandByLayoutMetrics.compute(widthDp = 960f, heightDp = 440f, isLandscape = true)
        assertTrue(compact.splitAnalogSizeDp < large.splitAnalogSizeDp)
        assertTrue(compact.giantAnalogSizeDp < large.giantAnalogSizeDp)
        assertTrue(compact.splitCanvasClockWidthDp < large.splitCanvasClockWidthDp)
        assertTrue(compact.giantCanvasClockWidthDp < large.giantCanvasClockWidthDp)
        assertTrue(compact.pomodoroRingSizeDp < large.pomodoroRingSizeDp)
    }

    @Test
    fun appLanguageAndStringsCoverAllLanguagesStylesAndLocales() {
        // Default language is English; unknown codes safely fall back to EN
        assertEquals(AppLanguage.EN, StandBySettings().language)
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("de"))
        assertEquals(AppLanguage.TR, AppLanguage.fromCode("tr"))
        assertEquals(AppLanguage.ES, AppLanguage.fromCode("ES"))

        // Every supported language defines non-blank labels for all 8 clock styles, 12 accents, and 4 pages
        for (lang in AppLanguage.entries) {
            val s = AppStringsProvider.forLanguage(lang)
            assertEquals(lang, s.language)
            assertEquals(4, s.pageLabels.size)
            assertTrue(s.pageLabels.all { it.isNotBlank() })
            for (style in ClockStyle.entries) {
                assertTrue(s.clockStyleLabel(style).isNotBlank())
            }
            for (preset in AccentPreset.entries) {
                assertTrue(s.accentLabel(preset).isNotBlank())
            }
            val sampleDate = LocalDate.of(2026, 12, 7)
            assertTrue(sampleDate.format(AppStringsProvider.fullDateFormatter(lang)).isNotBlank())
            assertTrue(sampleDate.format(AppStringsProvider.compactDateFormatter(lang)).isNotBlank())
            assertTrue(sampleDate.format(AppStringsProvider.shortDateFormatter(lang)).isNotBlank())
            assertTrue(sampleDate.format(AppStringsProvider.monthYearFormatter(lang)).isNotBlank())
            assertTrue(s.autoNightScheduleTitle.isNotBlank())
            assertTrue(s.qsTileCardTitle.isNotBlank())
            assertTrue(s.calendarEnableMusicLink.isNotBlank())
            assertTrue(s.colorTabAccent.isNotBlank())
            assertTrue(s.colorTabClock.isNotBlank())
            assertTrue(s.colorTabBackground.isNotBlank())
            assertTrue(s.photoAutoColorTitle.isNotBlank())
            assertTrue(s.nightScheduleStartLabel.isNotBlank())
            assertTrue(s.nightScheduleEndLabel.isNotBlank())
            for (bg in BackgroundPreset.entries) {
                assertTrue(s.backgroundLabel(bg).isNotBlank())
            }
        }

        assertEquals("94%", StringsEn.formatPercent(94))
        assertEquals("94%", StringsEs.formatPercent(94))
        assertEquals("%94", StringsTr.formatPercent(94))

        // Locale-aware alarm formatting across EN, TR, ES
        val zone = ZoneId.of("Europe/Istanbul")
        val now = ZonedDateTime.of(2026, 12, 6, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val threeDaysLater = ZonedDateTime.of(2026, 12, 9, 8, 15, 0, 0, zone).toInstant().toEpochMilli()
        val enAlarm = AlarmMonitor.formatAlarmLabel(threeDaysLater, now, use24Hour = true, zoneId = zone, locale = AppLanguage.EN.locale)
        val trAlarm = AlarmMonitor.formatAlarmLabel(threeDaysLater, now, use24Hour = true, zoneId = zone, locale = AppLanguage.TR.locale)
        val esAlarm = AlarmMonitor.formatAlarmLabel(threeDaysLater, now, use24Hour = true, zoneId = zone, locale = AppLanguage.ES.locale)
        assertTrue(enAlarm.endsWith("08:15") && enAlarm.length > 5)
        assertTrue(trAlarm.endsWith("08:15") && trAlarm.length > 5)
        assertTrue(esAlarm.endsWith("08:15") && esAlarm.length > 5)
    }

    @Test
    fun autoNightScheduleDefaultsAndManualOverrideWorkCleanly() {
        val defaults = StandBySettings()
        assertEquals(1, defaults.defaultPage) // Giant Clock default
        assertFalse(defaults.autoNightScheduleEnabled)

        // Schedule window: 22:00..06:59
        assertFalse(ClockTicker.isWithinNightSchedule(21))
        assertTrue(ClockTicker.isWithinNightSchedule(22))
        assertTrue(ClockTicker.isWithinNightSchedule(23))
        assertTrue(ClockTicker.isWithinNightSchedule(0))
        assertTrue(ClockTicker.isWithinNightSchedule(6))
        assertFalse(ClockTicker.isWithinNightSchedule(7))
        assertFalse(ClockTicker.isWithinNightSchedule(14))

        // Disabled schedule respects manual nightMode only
        assertFalse(ClockTicker.resolveEffectiveNightMode(false, false, true, null))
        assertTrue(ClockTicker.resolveEffectiveNightMode(true, false, false, null))

        // Enabled schedule auto-activates at night, yet honors instant HUD manual override
        assertTrue(ClockTicker.resolveEffectiveNightMode(false, true, true, null))
        assertFalse(ClockTicker.resolveEffectiveNightMode(false, true, true, false))
        assertFalse(ClockTicker.resolveEffectiveNightMode(false, true, false, null))
        assertTrue(ClockTicker.resolveEffectiveNightMode(false, true, false, true))
    }

    @Test
    fun minimalCalendarGridRespectsFirstDayOfWeekAndLeapYears() {
        // Dec 2026 starts on Tuesday (2026-12-01)
        val mondayGrid = CalendarGridBuilder.build(LocalDate.of(2026, 12, 7), DayOfWeek.MONDAY)
        assertEquals(DayOfWeek.MONDAY, mondayGrid.weekdayOrder.first())
        assertEquals(null, mondayGrid.weeks[0][0]) // Mon blank
        assertEquals(1, mondayGrid.weeks[0][1])    // Tue = 1
        assertEquals(31, mondayGrid.weeks.flatten().filterNotNull().max())

        val sundayGrid = CalendarGridBuilder.build(LocalDate.of(2026, 12, 7), DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, sundayGrid.weekdayOrder.first())
        assertEquals(null, sundayGrid.weeks[0][0]) // Sun blank
        assertEquals(null, sundayGrid.weeks[0][1]) // Mon blank
        assertEquals(1, sundayGrid.weeks[0][2])    // Tue = 1

        // Leap year February 2028 has 29 days
        val leapGrid = CalendarGridBuilder.build(LocalDate.of(2028, 2, 15), DayOfWeek.MONDAY)
        assertEquals(29, leapGrid.weeks.flatten().filterNotNull().size)
    }

    @Test
    fun colorStudio2BackgroundPresetsAndCustomNightScheduleWorkAccurately() {
        assertEquals(8, BackgroundPreset.entries.size)
        assertEquals(BackgroundPreset.PURE_BLACK, BackgroundPreset.fromId("unknown"))
        assertEquals(BackgroundPreset.MIDNIGHT_NAVY, BackgroundPreset.fromId("navy"))
        assertEquals(BackgroundMode.SOLID, BackgroundMode.fromId(null))
        assertEquals(BackgroundMode.PHOTO, BackgroundMode.fromId("photo"))

        // Default resolved colors keep Pure Black + Silk White
        val defaults = StandBySettings()
        assertEquals(Color(0xFF000000), defaults.resolvedBackgroundColor)
        assertEquals(TextPrimary, defaults.resolvedClockTextColor)

        // Dark background spectrum stays ultra-dim across all 360 degrees (<= 0.14 per channel)
        for (hue in listOf(0f, 60f, 120f, 180f, 240f, 300f)) {
            val bg = AmoledColorSpectrum.darkBackgroundFromHue(hue)
            assertTrue("Red channel too bright: ${bg.red}", bg.red <= 0.14f)
            assertTrue("Green channel too bright: ${bg.green}", bg.green <= 0.14f)
            assertTrue("Blue channel too bright: ${bg.blue}", bg.blue <= 0.14f)
        }

        // Configurable overnight & same-day Night Schedule windows + 30-min stepping
        assertTrue(ClockTicker.isWithinNightSchedule(23 * 60 + 45, 23 * 60 + 30, 6 * 60 + 30))
        assertTrue(ClockTicker.isWithinNightSchedule(6 * 60 + 15, 23 * 60 + 30, 6 * 60 + 30))
        assertFalse(ClockTicker.isWithinNightSchedule(23 * 60 + 15, 23 * 60 + 30, 6 * 60 + 30))
        assertFalse(ClockTicker.isWithinNightSchedule(6 * 60 + 30, 23 * 60 + 30, 6 * 60 + 30))

        assertTrue(ClockTicker.isWithinNightSchedule(2 * 60, 1 * 60, 5 * 60))
        assertFalse(ClockTicker.isWithinNightSchedule(6 * 60, 1 * 60, 5 * 60))
        assertFalse(ClockTicker.isWithinNightSchedule(12 * 60, 12 * 60, 12 * 60))

        assertEquals(0, ClockTicker.stepMinuteOfDay(23 * 60 + 30, 30))
        assertEquals(23 * 60 + 30, ClockTicker.stepMinuteOfDay(0, -30))
        assertEquals("22:30", ClockTicker.formatMinuteOfDay(22 * 60 + 30, use24Hour = true))
        assertEquals("10:30 PM", ClockTicker.formatMinuteOfDay(22 * 60 + 30, use24Hour = false))
    }

    @Test
    fun photoPaletteExtractorHarmonizesWarmCoolBrightAndGrayscaleScenes() {
        // Warm sunset photo -> luminous warm clock color + warm accent hue (red/orange/amber)
        val warmSunset = IntArray(64) { 0xFFE67E22.toInt() }
        val warmHarmony = PhotoPaletteExtractor.extractFromPixels(warmSunset)
        assertTrue(warmHarmony.clockColor.red >= warmHarmony.clockColor.blue)
        assertTrue(warmHarmony.clockColor.red >= 0.85f)
        assertTrue(warmHarmony.accentColor.red > warmHarmony.accentColor.blue)

        // Cool ocean/night sky -> luminous cool clock color + cool blue accent
        val coolOcean = IntArray(64) { 0xFF1F6FEB.toInt() }
        val coolHarmony = PhotoPaletteExtractor.extractFromPixels(coolOcean)
        assertTrue(coolHarmony.clockColor.blue >= coolHarmony.clockColor.red)
        assertTrue(coolHarmony.accentColor.blue > coolHarmony.accentColor.red)

        // Bright snow photo -> extra scrim protection boost; dark scene -> zero extra boost
        val brightSnow = IntArray(64) { 0xFFF2F5F8.toInt() }
        val brightHarmony = PhotoPaletteExtractor.extractFromPixels(brightSnow)
        assertTrue(brightHarmony.recommendedScrimBoost > 0.12f)

        val darkMoody = IntArray(64) { 0xFF12161E.toInt() }
        val darkHarmony = PhotoPaletteExtractor.extractFromPixels(darkMoody)
        assertEquals(0f, darkHarmony.recommendedScrimBoost, 0.001f)
    }

    @Test
    fun photoThemeStoreTargetSizeAndSamplingStaySafe() {
        // 50MP Samsung landscape -> 1440 x 1080 with power-of-2 sampleSize = 4
        assertEquals(1440 to 1080, PhotoThemeStore.computeTargetSize(8160, 6120, 1440))
        assertEquals(4, PhotoThemeStore.calculateInSampleSize(8160, 6120, 1440))

        // High-res portrait -> 1080 x 1440
        assertEquals(1080 to 1440, PhotoThemeStore.computeTargetSize(3000, 4000, 1440))

        // Already within budget -> unchanged dimensions and sampleSize = 1
        assertEquals(1280 to 720, PhotoThemeStore.computeTargetSize(1280, 720, 1440))
        assertEquals(1, PhotoThemeStore.calculateInSampleSize(1280, 720, 1440))

        // Degenerate bounds -> safe 0 x 0
        assertEquals(0 to 0, PhotoThemeStore.computeTargetSize(0, 100, 1440))
    }

    @Test
    fun windowBrightnessInterpolationIsSmoothAndBounded() {
        // Endpoints match exact start and end (within allowed window brightness range)
        assertEquals(0.70f, WindowDisplayHelper.interpolateBrightness(0.70f, 0.06f, 0f), 0.0001f)
        assertEquals(0.06f, WindowDisplayHelper.interpolateBrightness(0.70f, 0.06f, 1f), 0.0001f)

        // Dimming curve is strictly decreasing and within MIN..MAX
        var prevDim = WindowDisplayHelper.interpolateBrightness(0.70f, 0.06f, 0f)
        for (step in 1..20) {
            val cur = WindowDisplayHelper.interpolateBrightness(0.70f, 0.06f, step / 20f)
            assertTrue("Dim step $step ($cur) should not exceed $prevDim", cur <= prevDim)
            assertTrue(
                "Dim step $step ($cur) out of bounds",
                cur in WindowDisplayHelper.MIN_WINDOW_BRIGHTNESS..WindowDisplayHelper.MAX_WINDOW_BRIGHTNESS
            )
            prevDim = cur
        }

        // Waking curve is strictly increasing and clamped at MIN_WINDOW_BRIGHTNESS when below floor
        var prevWake = WindowDisplayHelper.interpolateBrightness(0.01f, 0.70f, 0f)
        assertEquals(WindowDisplayHelper.MIN_WINDOW_BRIGHTNESS, prevWake, 0.0001f)
        for (step in 1..12) {
            val cur = WindowDisplayHelper.interpolateBrightness(0.01f, 0.70f, step / 12f)
            assertTrue("Wake step $step ($cur) should not be less than $prevWake", cur >= prevWake)
            prevWake = cur
        }
        assertEquals(0.70f, prevWake, 0.0001f)
    }

    @Test
    fun appUpdateManagerParsesValidReleasesAndVerifiesVersionsAndHashes() {
        assertTrue(AppUpdateManager.isNewerVersion("v2.4.0", "2.3.2"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.10.0", "2.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("v2.3.2", "2.3.2"))
        assertFalse(AppUpdateManager.isNewerVersion("v2.3.1", "2.3.2"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.4.1-hotfix", "2.4.0"))

        assertTrue(AppUpdateManager.shouldAutoPrompt("2.4.0", "2.3.2", skippedVersion = ""))
        assertFalse(AppUpdateManager.shouldAutoPrompt("2.4.0", "2.3.2", skippedVersion = "2.4.0"))
        assertTrue(AppUpdateManager.shouldAutoPrompt("2.4.1", "2.3.2", skippedVersion = "2.4.0"))

        assertTrue(AppUpdateManager.isTrustedGitHubUrl("https://github.com/caca0638/onyx-standby/releases/download/v2.4.0/OnyxStandBy-v2.4.0.apk"))
        assertTrue(AppUpdateManager.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/12345"))
        assertFalse(AppUpdateManager.isTrustedGitHubUrl("http://github.com/caca0638/onyx-standby/releases/download/v2.4.0/app.apk"))
        assertFalse(AppUpdateManager.isTrustedGitHubUrl("https://evil.example.com/OnyxStandBy-v2.4.0.apk"))

        val sampleJson = """
            {
              "tag_name": "v2.4.0",
              "draft": false,
              "prerelease": false,
              "body": "## Onyx StandBy v2.4.0\n- In-app **GitHub** self-updater\n- Faster AOD dim",
              "assets": [
                {
                  "name": "OnyxStandBy-v2.4.0.apk",
                  "size": 1440000,
                  "browser_download_url": "https://github.com/caca0638/onyx-standby/releases/download/v2.4.0/OnyxStandBy-v2.4.0.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "size": 89,
                  "browser_download_url": "https://github.com/caca0638/onyx-standby/releases/download/v2.4.0/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateManager.parseReleaseJson(sampleJson)!!
        assertEquals("v2.4.0", parsed.tagName)
        assertEquals("2.4.0", parsed.versionName)
        assertEquals("OnyxStandBy-v2.4.0.apk", parsed.apkFileName)
        assertEquals(1440000L, parsed.apkSizeBytes)
        assertTrue(parsed.releaseNotes.contains("In-app GitHub self-updater"))
        assertEquals(
            "https://github.com/caca0638/onyx-standby/releases/download/v2.4.0/SHA256SUMS.txt",
            parsed.sha256SumsUrl
        )

        val draftJson = """{"tag_name":"v2.5.0","draft":true,"prerelease":false,"assets":[]}"""
        assertEquals(null, AppUpdateManager.parseReleaseJson(draftJson))

        val expectedHash = "a1b2c3d4e5f60708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20"
        val sumsText = "$expectedHash  OnyxStandBy-v2.4.0.apk\n"
        assertEquals(expectedHash, AppUpdateManager.parseExpectedSha256(sumsText, "OnyxStandBy-v2.4.0.apk"))
        assertEquals(null, AppUpdateManager.parseExpectedSha256("not_a_hash  OnyxStandBy-v2.4.0.apk", "OnyxStandBy-v2.4.0.apk"))
        assertEquals(null, AppUpdateManager.parseExpectedSha256("$expectedHash  OnyxStandBy-v2.4.0.apk.old", "OnyxStandBy-v2.4.0.apk"))
        assertEquals(expectedHash, AppUpdateManager.parseExpectedSha256("$expectedHash *./OnyxStandBy-v2.4.0.apk", "OnyxStandBy-v2.4.0.apk"))

        // Cached APK retention policy: keep fresh downloads across OEM kill during permission grant
        val nowMs = 1_750_000_000_000L
        val oneHourAgo = nowMs - (60L * 60L * 1000L)
        val oneMinAgo = nowMs - (60L * 1000L)
        val twentyFiveHoursAgo = nowMs - (25L * 60L * 60L * 1000L)
        assertFalse(AppUpdateManager.shouldDeleteCachedApk("OnyxStandBy-v2.4.2.apk", oneHourAgo, nowMs, "2.4.1"))
        assertTrue(AppUpdateManager.shouldDeleteCachedApk("OnyxStandBy-v2.4.2.apk", twentyFiveHoursAgo, nowMs, "2.4.1"))
        assertFalse(AppUpdateManager.shouldDeleteCachedApk("OnyxStandBy-v2.4.2.apk.part", oneMinAgo, nowMs, "2.4.1"))
        assertTrue(AppUpdateManager.shouldDeleteCachedApk("OnyxStandBy-v2.4.2.apk.part", twentyFiveHoursAgo, nowMs, "2.4.1"))
        assertTrue(AppUpdateManager.shouldDeleteCachedApk("OnyxStandBy-v2.4.1.apk", oneMinAgo, nowMs, "2.4.1"))
        assertFalse(AppUpdateManager.shouldDeleteCachedApk("notes.txt", twentyFiveHoursAgo, nowMs, "2.4.1"))

        // ASCII numeral guarantee under Arabic/Eastern-numeral default locales + new v2.4.1 strings
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("22:30", ClockTicker.formatMinuteOfDay(22 * 60 + 30, use24Hour = true))
            assertEquals("10:30 PM", ClockTicker.formatMinuteOfDay(22 * 60 + 30, use24Hour = false))
        } finally {
            Locale.setDefault(previousLocale)
        }

        for (s in listOf(StringsEn, StringsTr, StringsEs)) {
            assertTrue(s.colorNightOverrideHint.isNotBlank())
            assertTrue(s.updateReopenInstallerBtn.isNotBlank())
            assertTrue(s.nightTintLabel.isNotBlank())
            assertTrue(s.nightTintSpectrumHint.isNotBlank())
            assertTrue(s.photoPickAlbumBtn.isNotBlank())
            assertTrue(s.photoShuffleTitle.isNotBlank())
            assertTrue(s.photoAlbumNextBtn.isNotBlank())
            for (preset in NightTintPreset.entries) {
                assertTrue(s.nightTintLabel(preset).isNotBlank())
            }
        }
    }

    @Test
    fun apkTransferDoesNotWriteOrReportBytesReadAfterCancellation() = runTest {
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        val transfer = launch {
            val transferJob = coroutineContext.job
            val input = object : ByteArrayInputStream(ByteArray(32 * 1024)) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    return super.read(buffer, offset, length).also {
                        if (pos > 16 * 1024) transferJob.cancel()
                    }
                }
            }
            AppUpdateManager.copyAndHashApk(input, output) { progress += it }
        }
        transfer.join()
        assertTrue(transfer.isCancelled)
        assertEquals(16 * 1024, output.size())
        assertEquals(listOf(16L * 1024), progress)
    }

    @Test
    fun persistentSlideshowAndCustomizableNightModeTintsWorkAccurately() {
        val baseNow = 1_750_000_000_000L

        // Fixed slideshow never auto-schedules
        assertEquals(Long.MAX_VALUE, PhotoThemeStore.computeSlideshowDelayMs(0, baseNow, baseNow + 600_000L))

        // 1-minute option & partial elapsed wall-clock preservation (no reset!)
        assertEquals(60_000L, PhotoThemeStore.computeSlideshowDelayMs(1, baseNow, baseNow))
        assertEquals(180_000L, PhotoThemeStore.computeSlideshowDelayMs(5, baseNow, baseNow + 120_000L))
        // When elapsed >= interval (e.g., while Auto-AOD dimmed), advances immediately on wake (0 ms wait)
        assertEquals(0L, PhotoThemeStore.computeSlideshowDelayMs(5, baseNow, baseNow + 420_000L))
        // Clock skew / future lastChangeMs falls back cleanly to full interval
        assertEquals(300_000L, PhotoThemeStore.computeSlideshowDelayMs(5, baseNow + 60_000L, baseNow))

        // Sequential wrapping & guaranteed distinct shuffle index
        assertEquals(1, PhotoThemeStore.nextPhotoIndex(0, 3, shuffle = false))
        assertEquals(0, PhotoThemeStore.nextPhotoIndex(2, 3, shuffle = false))
        for (current in 0 until 5) {
            for (rand in 0 until 4) {
                val picked = PhotoThemeStore.nextPhotoIndex(current, 5, shuffle = true) { rand }
                assertTrue("Shuffle must pick different photo from $current", picked != current && picked in 0 until 5)
            }
        }

        // NightTintPreset parsing, Keep My Colors (null tint), and custom dim spectrum ceiling
        assertEquals(6, NightTintPreset.entries.size)
        assertEquals(NightTintPreset.EMBER_RED, NightTintPreset.fromId("unknown"))
        assertEquals(NightTintPreset.DIM_AMBER, NightTintPreset.fromId("amber"))
        assertEquals(null, StandBySettings(nightTintPreset = NightTintPreset.OWN_COLORS).resolvedNightTintColor)
        assertEquals(
            NightTintPreset.DIM_AMBER.primary,
            StandBySettings(nightTintPreset = NightTintPreset.DIM_AMBER).resolvedNightTintColor
        )
        for (hue in listOf(0f, 45f, 120f, 210f, 300f)) {
            val nightColor = AmoledColorSpectrum.nightColorFromHue(hue)
            assertTrue(nightColor.red <= 0.80f && nightColor.green <= 0.80f && nightColor.blue <= 0.80f)
        }

        val customNightSettings = StandBySettings(
            photoIntervalMinutes = 1,
            photoShuffle = true,
            nightTintPreset = NightTintPreset.DIM_AMBER,
            customNightTintArgb = 0xFFC98A2E.toInt()
        )
        assertEquals(1, customNightSettings.photoIntervalMinutes)
        assertTrue(customNightSettings.photoShuffle)
        assertEquals(Color(0xFFC98A2E), customNightSettings.resolvedNightTintColor)
    }

    @Test
    fun customHourMinutePomodoroAndCompletionChimeSynthWorkAccurately() {
        // Clamping & custom preset creation
        val clampedLow = PomodoroPreset.custom(focusMinutes = 0, breakMinutes = -5)
        assertEquals(PomodoroPreset.MIN_FOCUS_MINUTES, clampedLow.focusMinutes)
        assertEquals(PomodoroPreset.MIN_BREAK_MINUTES, clampedLow.breakMinutes)
        assertTrue(clampedLow.isCustom)
        assertFalse(clampedLow.hasBreak)

        val clampedHigh = PomodoroPreset.custom(focusMinutes = 999, breakMinutes = 500)
        assertEquals(PomodoroPreset.MAX_FOCUS_MINUTES, clampedHigh.focusMinutes)
        assertEquals(PomodoroPreset.MAX_BREAK_MINUTES, clampedHigh.breakMinutes)
        assertTrue(clampedHigh.hasBreak)

        // Compact duration & preset labels
        assertEquals("25 / 5", PomodoroPreset.formatPresetLabel(25, 5, "h", "m"))
        assertEquals("1h 30m / 15m", PomodoroPreset.formatPresetLabel(90, 15, "h", "m"))
        assertEquals("2h", PomodoroPreset.formatPresetLabel(120, 0, "h", "m"))

        // StandBySettings resolves custom preset cleanly
        val customSettings = StandBySettings(
            pomodoroPresetId = PomodoroPreset.CUSTOM_ID,
            pomodoroCustomFocusMinutes = 90,
            pomodoroCustomBreakMinutes = 15
        )
        assertEquals(90, customSettings.resolvedPomodoroPreset.focusMinutes)
        assertEquals(15, customSettings.resolvedPomodoroPreset.breakMinutes)
        assertEquals("classic", StandBySettings().resolvedPomodoroPreset.id)

        // >= 1 hour countdown formatting (awake H:MM:SS and dimmed AOD H:MM:00)
        assertEquals("1:30:05", PomodoroState.formatCountdown(5_405_000L, isAodDimmed = false))
        assertEquals("12:00:00", PomodoroState.formatCountdown(720 * 60_000L, isAodDimmed = false))
        assertEquals("1:30:00", PomodoroState.formatCountdown(5_360_000L, isAodDimmed = true))
        assertEquals("1:00:00", PomodoroState.formatCountdown(3_599_000L + 1_000L, isAodDimmed = true))
        assertEquals("59:00", PomodoroState.formatCountdown(59 * 60_000L, isAodDimmed = true))

        // autoStartNext = true starts break immediately anchored at nowElapsedMs
        val autoPreset = PomodoroPreset.custom(focusMinutes = 45, breakMinutes = 10)
        val runningFocus = PomodoroState(preset = autoPreset).start(nowElapsedMs = 1_000L)
        val autoBreak = runningFocus.advancePhase(
            completedNaturally = true,
            autoStartNext = true,
            nowElapsedMs = 45 * 60_000L + 1_000L
        )
        assertEquals(PomodoroPhase.BREAK, autoBreak.phase)
        assertTrue(autoBreak.isRunning)
        assertEquals(1, autoBreak.completedFocusSessions)
        assertEquals(10 * 60_000L, autoBreak.remainingMs(45 * 60_000L + 1_000L))

        // Single-focus mode (breakMinutes = 0) stays on FOCUS & stops cleanly after session completion
        val singlePreset = PomodoroPreset.custom(focusMinutes = 60, breakMinutes = 0)
        val finishedSingle = PomodoroState(preset = singlePreset)
            .start(nowElapsedMs = 0L)
            .advancePhase(completedNaturally = true, autoStartNext = true, nowElapsedMs = 3_600_000L)
        assertEquals(PomodoroPhase.FOCUS, finishedSingle.phase)
        assertFalse(finishedSingle.isRunning)
        assertEquals(1, finishedSingle.completedFocusSessions)
        assertEquals(60 * 60_000L, finishedSingle.remainingMs(3_600_000L))

        // Synthesized completion PCM chimes are valid, bounded, and distinct per phase
        val zenFocus = PomodoroAlertPlayer.generateChimeSamples(PomodoroSoundStyle.ZEN_BELL, PomodoroPhase.FOCUS)
        val zenBreak = PomodoroAlertPlayer.generateChimeSamples(PomodoroSoundStyle.ZEN_BELL, PomodoroPhase.BREAK)
        val softFocus = PomodoroAlertPlayer.generateChimeSamples(PomodoroSoundStyle.SOFT_CHIME, PomodoroPhase.FOCUS)
        val softBreak = PomodoroAlertPlayer.generateChimeSamples(PomodoroSoundStyle.SOFT_CHIME, PomodoroPhase.BREAK)
        val systemPcm = PomodoroAlertPlayer.generateChimeSamples(PomodoroSoundStyle.SYSTEM, PomodoroPhase.FOCUS)

        assertTrue(zenFocus.isNotEmpty() && zenFocus.any { it != 0.toShort() })
        assertTrue(zenBreak.isNotEmpty() && zenBreak.any { it != 0.toShort() })
        assertTrue(softFocus.isNotEmpty() && softFocus.any { it != 0.toShort() })
        assertTrue(softBreak.isNotEmpty() && softBreak.any { it != 0.toShort() })
        assertEquals(0, systemPcm.size)
        assertFalse(zenFocus.contentEquals(zenBreak))
        assertFalse(softFocus.contentEquals(softBreak))
        assertTrue(zenFocus.all { kotlin.math.abs(it.toInt()) <= 30_000 })
        assertTrue(softFocus.all { kotlin.math.abs(it.toInt()) <= 30_000 })

        // Localized Pomodoro UI & sound strings across EN, TR, ES
        for (s in listOf(StringsEn, StringsTr, StringsEs)) {
            assertTrue(s.pomodoro.customLabel.isNotBlank())
            assertTrue(s.pomodoro.configureDesc.isNotBlank())
            assertTrue(s.pomodoro.configTitle.isNotBlank())
            assertTrue(s.pomodoro.focusDurationLabel.isNotBlank())
            assertTrue(s.pomodoro.breakDurationLabel.isNotBlank())
            assertTrue(s.pomodoro.noBreakLabel.isNotBlank())
            assertTrue(s.pomodoro.soundTitle.isNotBlank())
            assertTrue(s.pomodoro.testSoundBtn.isNotBlank())
            assertTrue(s.pomodoro.vibrationTitle.isNotBlank())
            assertTrue(s.pomodoro.autoContinueTitle.isNotBlank())
            assertTrue(s.pomodoro.applyBtn.isNotBlank())
            assertTrue(s.pomodoro.focusDoneBanner.isNotBlank())
            assertTrue(s.pomodoro.focusSingleDoneBanner.isNotBlank())
            assertTrue(s.pomodoro.breakDoneBanner.isNotBlank())
            for (style in PomodoroSoundStyle.entries) {
                assertTrue(s.pomodoro.soundStyleLabel(style).isNotBlank())
            }
        }
    }
}
