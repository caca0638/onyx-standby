package com.standby.amoled.classic

import com.standby.amoled.classic.core.ClassicAccent
import com.standby.amoled.classic.core.ClassicBackgroundMode
import com.standby.amoled.classic.core.ClassicBackgroundPreset
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.core.ClassicClockStyle
import com.standby.amoled.classic.core.ClassicLanguage
import com.standby.amoled.classic.core.ClassicNightTint
import com.standby.amoled.classic.core.ClassicSettings
import com.standby.amoled.classic.core.ClassicStringsProvider
import com.standby.amoled.classic.core.PomodoroPhase
import com.standby.amoled.classic.core.PomodoroPreset
import com.standby.amoled.classic.core.PomodoroSoundStyle
import com.standby.amoled.classic.core.PomodoroState
import com.standby.amoled.classic.system.ClassicMediaInfo
import com.standby.amoled.classic.system.ClassicPhotoStore
import com.standby.amoled.classic.ui.ClassicColorSpectrum
import com.standby.amoled.classic.ui.ClassicPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.math.abs

class ClassicLogicTest {

    @Test
    fun clockTickerGeometryAndOrbitalAnglesAreExact() {
        assertEquals(45_000L, ClassicClockMath.nextTickDelayMs(epochMs = 75_000L, tickEverySecond = false))
        assertEquals(60_000L, ClassicClockMath.nextTickDelayMs(epochMs = 120_000L, tickEverySecond = false))
        assertEquals(50L, ClassicClockMath.nextTickDelayMs(epochMs = 119_990L, tickEverySecond = false))
        assertEquals(750L, ClassicClockMath.nextTickDelayMs(epochMs = 10_250L, tickEverySecond = true))

        assertEquals(60, ClassicClockMath.ANALOG_TICK_COS.size)
        assertEquals(0f, ClassicClockMath.ANALOG_TICK_COS[0], 0.001f)
        assertEquals(-1f, ClassicClockMath.ANALOG_TICK_SIN[0], 0.001f)

        assertEquals(0b1111111, ClassicClockMath.sevenSegmentMaskForDigit(8))
        assertEquals(ClassicClockMath.SEG_B or ClassicClockMath.SEG_C, ClassicClockMath.sevenSegmentMaskForDigit(1))
        assertEquals(3, ClassicClockMath.dotMatrixColsForDigit(1))
        assertEquals(5, ClassicClockMath.dotMatrixColsForDigit(8))

        val orbital = ClassicClockMath.orbitalAngles(hour24 = 6, minute = 30, second = 15, use24Hour = false, showSeconds = true)
        assertEquals(180f, orbital.minuteSweepDeg, 0.5f)
        assertEquals(195f, orbital.hourSweepDeg, 0.5f)
        assertEquals(90f, orbital.secondAngleDeg!!, 0.5f)
    }

    @Test
    fun calendarGridAndNightScheduleWorkAccurately() {
        val cal = Calendar.getInstance().apply { set(2028, Calendar.FEBRUARY, 15, 12, 0, 0) }
        val leapMonday = ClassicClockMath.buildCalendarGrid(cal.timeInMillis, sundayFirst = false)
        assertEquals(15, leapMonday.todayDayOfMonth)
        assertEquals(29, leapMonday.weeks.flatten().filterNotNull().size)

        val calDec = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 7, 12, 0, 0) }
        val sunDec = ClassicClockMath.buildCalendarGrid(calDec.timeInMillis, sundayFirst = true)
        assertEquals(null, sunDec.weeks[0][0])
        assertEquals(null, sunDec.weeks[0][1])
        assertEquals(1, sunDec.weeks[0][2])
        assertEquals(31, sunDec.weeks.flatten().filterNotNull().max())

        // Cross-midnight night schedule 22:00 -> 07:00
        assertFalse(ClassicClockMath.isWithinNightSchedule(21 * 60 + 30))
        assertTrue(ClassicClockMath.isWithinNightSchedule(22 * 60))
        assertTrue(ClassicClockMath.isWithinNightSchedule(2 * 60 + 15))
        assertFalse(ClassicClockMath.isWithinNightSchedule(7 * 60))
        assertEquals(0, ClassicClockMath.stepMinuteOfDay(23 * 60 + 30, 30))
        assertEquals(23 * 60 + 30, ClassicClockMath.stepMinuteOfDay(0, -30))
        assertEquals("22:30", ClassicClockMath.formatMinuteOfDay(22 * 60 + 30, use24Hour = true))

        assertTrue(ClassicClockMath.resolveEffectiveNightMode(false, true, true, null))
        assertFalse(ClassicClockMath.resolveEffectiveNightMode(false, true, true, false))
    }

    @Test
    fun colorSpectrumPaletteLerpAndPhotoSlideshowWorkAccurately() {
        for (hue in listOf(0f, 45f, 120f, 200f, 275f, 330f)) {
            val silk = ClassicColorSpectrum.colorFromHue(hue)
            val recovered = ClassicColorSpectrum.hueFromArgb(silk)
            val diff = abs(recovered - hue)
            assertTrue("Expected hue $hue near $recovered", diff < 3f || abs(diff - 360f) < 3f)

            val darkBg = ClassicColorSpectrum.darkBackgroundFromHue(hue)
            assertTrue(((darkBg ushr 16) and 0xFF) <= 30)
            assertTrue(((darkBg ushr 8) and 0xFF) <= 30)
            assertTrue((darkBg and 0xFF) <= 30)

            val nightCol = ClassicColorSpectrum.nightColorFromHue(hue)
            assertTrue(((nightCol ushr 16) and 0xFF) <= 210)
        }

        val dayPal = ClassicPalette.from(ClassicSettings(nightMode = false))
        val nightPal = ClassicPalette.from(ClassicSettings(nightMode = true, nightTint = ClassicNightTint.EMBER_RED))
        assertEquals(dayPal.clockColor, ClassicPalette.lerp(dayPal, nightPal, 0f).clockColor)
        assertEquals(nightPal.clockColor, ClassicPalette.lerp(dayPal, nightPal, 1f).clockColor)
        val mid = ClassicPalette.lerp(dayPal, nightPal, 0.5f)
        assertTrue(mid.clockColor != dayPal.clockColor && mid.clockColor != nightPal.clockColor)

        val now = 1_750_000_000_000L
        assertEquals(Long.MAX_VALUE, ClassicPhotoStore.computeSlideshowDelayMs(0, now, now + 600_000L))
        assertEquals(60_000L, ClassicPhotoStore.computeSlideshowDelayMs(1, now, now))
        assertEquals(0L, ClassicPhotoStore.computeSlideshowDelayMs(5, now, now + 420_000L))
        for (c in 0 until 5) {
            for (r in 0 until 4) {
                val next = ClassicPhotoStore.nextPhotoIndex(c, 5, shuffle = true) { r }
                assertTrue(next != c && next in 0 until 5)
            }
        }
    }

    @Test
    fun pomodoroMediaProgressAndAllLanguageStringsWork() {
        val clamped = PomodoroPreset.custom(focusMinutes = 999, breakMinutes = -2)
        assertEquals(PomodoroPreset.MAX_FOCUS_MINUTES, clamped.focusMinutes)
        assertEquals(PomodoroPreset.MIN_BREAK_MINUTES, clamped.breakMinutes)
        assertFalse(clamped.hasBreak)
        assertEquals("1:30:05", PomodoroState.formatCountdown(5_405_000L))

        val autoBreak = PomodoroState(preset = PomodoroPreset.custom(45, 10))
            .start(1_000L)
            .advancePhase(completedNaturally = true, autoStartNext = true, nowElapsedMs = 45 * 60_000L + 1_000L)
        assertEquals(PomodoroPhase.BREAK, autoBreak.phase)
        assertTrue(autoBreak.isRunning)

        val zenFocus = PomodoroState.generateChimeSamples(PomodoroSoundStyle.ZEN_BELL, PomodoroPhase.FOCUS)
        assertTrue(zenFocus.isNotEmpty() && zenFocus.any { it != 0.toShort() })

        val media = ClassicMediaInfo(
            hasPermission = true,
            isLegacyApi19Mode = false,
            hasActiveSession = true,
            isPlaying = true,
            durationMs = 120_000L,
            positionMs = 30_000L,
            lastUpdateElapsedMs = 10_000L
        )
        assertEquals(45_000L, media.currentPositionMs(25_000L))

        assertEquals(8, ClassicClockStyle.entries.size)
        assertEquals(12, ClassicAccent.entries.size)
        assertEquals(8, ClassicBackgroundPreset.entries.size)
        assertEquals(6, ClassicNightTint.entries.size)
        assertEquals(ClassicBackgroundMode.SOLID, ClassicSettings().backgroundMode)

        for (lang in ClassicLanguage.entries) {
            val s = ClassicStringsProvider.forLanguage(lang)
            assertEquals(4, s.pageLabels.size)
            assertTrue(s.colorStudioTitle.isNotBlank())
            assertTrue(s.colorTabAccent.isNotBlank())
            assertTrue(s.colorTabClock.isNotBlank())
            assertTrue(s.colorTabBackground.isNotBlank())
            assertTrue(s.photoPickBtn.isNotBlank())
            assertTrue(s.onboardingTitle.isNotBlank())
            assertTrue(s.notifClearAllBtn.isNotBlank())
            for (style in ClassicClockStyle.entries) assertTrue(s.styleName(style).isNotBlank())
            for (nt in ClassicNightTint.entries) assertTrue(s.nightTintName(nt).isNotBlank())
        }
    }
}
