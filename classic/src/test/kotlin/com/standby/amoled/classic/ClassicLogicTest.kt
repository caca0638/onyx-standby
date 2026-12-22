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
import com.standby.amoled.classic.system.ClassicDeviceQueries
import com.standby.amoled.classic.system.ClassicMediaInfo
import com.standby.amoled.classic.system.ClassicPhotoStore
import com.standby.amoled.classic.ui.ClassicColorSpectrum
import com.standby.amoled.classic.ui.ClassicPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class ClassicLogicTest {

    @Test
    fun calendarReminderSourcesAreDistinctFromClockAlarmsAndLegacyLabels() {
        assertTrue(ClassicDeviceQueries.isCalendarReminderSource("com.android.providers.calendar"))
        assertTrue(ClassicDeviceQueries.isCalendarReminderSource("com.google.android.calendar"))
        assertFalse(ClassicDeviceQueries.isCalendarReminderSource("com.sec.android.app.clockpackage"))
        assertFalse(ClassicDeviceQueries.isCalendarReminderSource(null))
    }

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

    @Test
    fun burnInBoundsPomodoroLifecycleAndPhotoHarmonyEdgeCasesHold() {
        // Burn-in shift radius strictly bounded (<= 8dp X, <= 5dp Y)
        assertEquals(12, ClassicClockMath.BURN_IN_X.size)
        assertEquals(12, ClassicClockMath.BURN_IN_Y.size)
        assertTrue(ClassicClockMath.BURN_IN_X.all { abs(it) <= 8f })
        assertTrue(ClassicClockMath.BURN_IN_Y.all { abs(it) <= 5f })

        // 12-hour AM/PM midnight and noon formatting
        assertEquals("12:00 AM", ClassicClockMath.formatMinuteOfDay(0, use24Hour = false))
        assertEquals("12:30 PM", ClassicClockMath.formatMinuteOfDay(12 * 60 + 30, use24Hour = false))
        assertEquals("11:59 PM", ClassicClockMath.formatMinuteOfDay(23 * 60 + 59, use24Hour = false))

        // Pomodoro pause, resume, reset, skip, and focus-only behavior
        val focusOnly = PomodoroPreset.custom(focusMinutes = 20, breakMinutes = 0)
        val started = PomodoroState(preset = focusOnly, pausedRemainingMs = focusOnly.focusDurationMs).start(1_000L)
        assertEquals(20 * 60_000L, started.remainingMs(1_000L))
        val paused = started.pause(61_000L)
        assertFalse(paused.isRunning)
        assertEquals(19 * 60_000L, paused.remainingMs(500_000L))
        val resumed = paused.start(500_000L)
        assertEquals(19 * 60_000L, resumed.remainingMs(500_000L))
        val finished = resumed.advancePhase(completedNaturally = true, autoStartNext = true, nowElapsedMs = 2_000_000L)
        assertEquals(PomodoroPhase.FOCUS, finished.phase)
        assertFalse(finished.isRunning)
        assertEquals(1, finished.completedFocusSessions)
        assertEquals(20 * 60_000L, finished.reset().remainingMs(2_000_000L))

        // Synthesized chime styles generate non-empty waveforms for both phases; SYSTEM delegates to RingtoneManager
        for (style in listOf(PomodoroSoundStyle.ZEN_BELL, PomodoroSoundStyle.SOFT_CHIME)) {
            for (phase in PomodoroPhase.entries) {
                val pcm = PomodoroState.generateChimeSamples(style, phase)
                assertTrue("Empty chime for $style / $phase", pcm.isNotEmpty() && pcm.any { it != 0.toShort() })
            }
        }
        assertTrue(PomodoroState.generateChimeSamples(PomodoroSoundStyle.SYSTEM, PomodoroPhase.FOCUS).isEmpty())

        // Photo harmony extraction: monochrome gray falls back cleanly, vivid pixel wins
        val grayPixels = IntArray(16) { 0xFF303030.toInt() }
        assertEquals(0xFFF5B041.toInt(), ClassicPhotoStore.extractSilkHarmonyAccent(grayPixels))
        val cyanPixels = IntArray(16) { 0xFF00B4D8.toInt() }
        val cyanHarmony = ClassicPhotoStore.extractSilkHarmonyAccent(cyanPixels)
        val cyanHue = ClassicColorSpectrum.hueFromArgb(cyanHarmony)
        assertTrue("Expected cyan hue near 190, got $cyanHue", cyanHue in 175f..210f)

        // Slideshow index bounds for 0, 1, 2 photos
        assertEquals(0, ClassicPhotoStore.nextPhotoIndex(0, 0, shuffle = true))
        assertEquals(0, ClassicPhotoStore.nextPhotoIndex(0, 1, shuffle = true))
        assertEquals(1, ClassicPhotoStore.nextPhotoIndex(0, 2, shuffle = true))
        assertEquals(0, ClassicPhotoStore.nextPhotoIndex(1, 2, shuffle = true))

        // Media progress edge cases: paused and clamped
        val pausedMedia = ClassicMediaInfo(
            hasPermission = true,
            isLegacyApi19Mode = false,
            hasActiveSession = true,
            isPlaying = false,
            durationMs = 60_000L,
            positionMs = 15_000L,
            lastUpdateElapsedMs = 1_000L
        )
        assertEquals(15_000L, pausedMedia.currentPositionMs(50_000L))
        assertEquals(0L, ClassicMediaInfo(durationMs = 0L, isPlaying = true).currentPositionMs(50_000L))
    }

    @Test
    fun jpegExifOrientationReaderHandlesLittleBigEndianAndFallbacks() {
        fun buildMinimalJpegExif(littleEndian: Boolean, orientation: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            // SOI
            out.write(0xFF); out.write(0xD8)
            // APP1 marker + length (2 + 6("Exif\0\0") + 8(TIFF hdr) + 2(entryCount) + 12(entry) + 4(nextIfd) = 34)
            out.write(0xFF); out.write(0xE1)
            out.write(0x00); out.write(34)
            out.write(byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0))
            if (littleEndian) {
                out.write(byteArrayOf('I'.code.toByte(), 'I'.code.toByte()))
                out.write(byteArrayOf(0x2A, 0x00))
                out.write(byteArrayOf(0x08, 0x00, 0x00, 0x00)) // IFD0 offset = 8
                out.write(byteArrayOf(0x01, 0x00)) // 1 entry
                out.write(byteArrayOf(0x12, 0x01)) // Tag 0x0112 Orientation
                out.write(byteArrayOf(0x03, 0x00)) // SHORT
                out.write(byteArrayOf(0x01, 0x00, 0x00, 0x00)) // count = 1
                out.write(byteArrayOf((orientation and 0xFF).toByte(), ((orientation ushr 8) and 0xFF).toByte(), 0x00, 0x00))
                out.write(byteArrayOf(0x00, 0x00, 0x00, 0x00))
            } else {
                out.write(byteArrayOf('M'.code.toByte(), 'M'.code.toByte()))
                out.write(byteArrayOf(0x00, 0x2A))
                out.write(byteArrayOf(0x00, 0x00, 0x00, 0x08)) // IFD0 offset = 8
                out.write(byteArrayOf(0x00, 0x01)) // 1 entry
                out.write(byteArrayOf(0x01, 0x12)) // Tag 0x0112 Orientation
                out.write(byteArrayOf(0x00, 0x03)) // SHORT
                out.write(byteArrayOf(0x00, 0x00, 0x00, 0x01)) // count = 1
                out.write(byteArrayOf(((orientation ushr 8) and 0xFF).toByte(), (orientation and 0xFF).toByte(), 0x00, 0x00))
                out.write(byteArrayOf(0x00, 0x00, 0x00, 0x00))
            }
            // EOI
            out.write(0xFF); out.write(0xD9)
            return out.toByteArray()
        }

        for (ori in listOf(1, 3, 6, 8)) {
            assertEquals(
                ori,
                ClassicPhotoStore.readJpegExifOrientation(java.io.ByteArrayInputStream(buildMinimalJpegExif(true, ori)))
            )
            assertEquals(
                ori,
                ClassicPhotoStore.readJpegExifOrientation(java.io.ByteArrayInputStream(buildMinimalJpegExif(false, ori)))
            )
        }
        // Non-JPEG (PNG header) cleanly defaults to NORMAL (1)
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        assertEquals(
            ClassicPhotoStore.EXIF_ORIENTATION_NORMAL,
            ClassicPhotoStore.readJpegExifOrientation(java.io.ByteArrayInputStream(pngHeader))
        )
    }

    @Test
    fun nightSecondsAlarmCountdownAndPomodoroEndTimeWorkAccurately() {
        // Night Mode auto-hides seconds without mutating stored preference
        assertTrue(ClassicClockMath.effectiveClockSeconds(showSeconds = true, effectiveNightMode = false))
        assertFalse(ClassicClockMath.effectiveClockSeconds(showSeconds = true, effectiveNightMode = true))
        assertFalse(ClassicClockMath.effectiveClockSeconds(showSeconds = false, effectiveNightMode = false))

        // Alarm countdown: 18h cap, calendar excluded, past excluded, ceiling-rounded minutes
        val now = 1_750_000_000_000L
        assertNull(ClassicClockMath.formatAlarmCountdown(now - 1_000L, now, false, "sa", "dk"))
        assertNull(ClassicClockMath.formatAlarmCountdown(now, now, false, "sa", "dk"))
        assertNull(ClassicClockMath.formatAlarmCountdown(now + 45 * 60_000L, now, true, "sa", "dk"))
        assertNull(ClassicClockMath.formatAlarmCountdown(now + 18 * 3_600_000L + 1_000L, now, false, "sa", "dk"))
        assertEquals("<1 dk", ClassicClockMath.formatAlarmCountdown(now + 40_000L, now, false, "sa", "dk"))
        assertEquals("45 dk", ClassicClockMath.formatAlarmCountdown(now + 45 * 60_000L, now, false, "sa", "dk"))
        assertEquals("8 sa 21 dk", ClassicClockMath.formatAlarmCountdown(now + (8 * 60 + 20) * 60_000L + 15_000L, now, false, "sa", "dk"))
        assertEquals("2 h", ClassicClockMath.formatAlarmCountdown(now + 2 * 3_600_000L, now, false, "h", "m"))
        assertEquals("18 h", ClassicClockMath.formatAlarmCountdown(now + 18 * 3_600_000L, now, false, "h", "m"))

        // Pomodoro end time in 24h and 12h UTC
        val utc = TimeZone.getTimeZone("UTC")
        val baseCal = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 22, 16, 20, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(
            "16:45",
            ClassicClockMath.formatEndTime(25 * 60_000L, baseCal.timeInMillis, use24Hour = true, timeZone = utc)
        )
        assertEquals(
            "4:45 PM",
            ClassicClockMath.formatEndTime(25 * 60_000L, baseCal.timeInMillis, use24Hour = false, timeZone = utc)
        )

        // All languages expose Pomodoro end-time format string
        for (lang in ClassicLanguage.entries) {
            val s = ClassicStringsProvider.forLanguage(lang)
            assertTrue(s.pomodoroEndsAtFormat.contains("%s"))
        }

        // Night mode keeps pure black background and softens secondary text below primary
        val nightRed = ClassicPalette.from(ClassicSettings(nightMode = true, nightTint = ClassicNightTint.EMBER_RED))
        assertEquals(ClassicPalette.PURE_BLACK, nightRed.screenBg)
        assertTrue(((nightRed.secondaryText ushr 16) and 0xFF) < ((nightRed.primaryText ushr 16) and 0xFF))
    }
}
