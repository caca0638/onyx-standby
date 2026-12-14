package com.standby.amoled.classic.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PomodoroPhase {
    FOCUS,
    BREAK
}

enum class PomodoroSoundStyle(val id: String) {
    ZEN_BELL("zen"),
    SOFT_CHIME("chime"),
    SYSTEM("system");

    companion object {
        fun fromId(id: String?): PomodoroSoundStyle =
            entries.firstOrNull { it.id == id } ?: ZEN_BELL
    }
}

data class PomodoroPreset(
    val id: String,
    val label: String,
    val focusMinutes: Int,
    val breakMinutes: Int
) {
    val isCustom: Boolean get() = id == CUSTOM_ID
    val hasBreak: Boolean get() = breakMinutes > 0
    val focusDurationMs: Long get() = focusMinutes * 60_000L
    val breakDurationMs: Long get() = breakMinutes * 60_000L

    companion object {
        const val CUSTOM_ID = "custom"
        const val MIN_FOCUS_MINUTES = 1
        const val MAX_FOCUS_MINUTES = 720
        const val MIN_BREAK_MINUTES = 0
        const val MAX_BREAK_MINUTES = 240

        val CLASSIC = PomodoroPreset("classic", "25 / 5", 25, 5)
        val DEEP = PomodoroPreset("deep", "50 / 10", 50, 10)
        val SPRINT = PomodoroPreset("sprint", "15 / 5", 15, 5)
        val ALL = listOf(CLASSIC, DEEP, SPRINT)

        fun custom(focusMinutes: Int, breakMinutes: Int): PomodoroPreset {
            val safeFocus = focusMinutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES)
            val safeBreak = breakMinutes.coerceIn(MIN_BREAK_MINUTES, MAX_BREAK_MINUTES)
            return PomodoroPreset(
                id = CUSTOM_ID,
                label = formatPresetLabel(safeFocus, safeBreak, "h", "m"),
                focusMinutes = safeFocus,
                breakMinutes = safeBreak
            )
        }

        fun resolve(presetId: String?, customFocusMinutes: Int, customBreakMinutes: Int): PomodoroPreset {
            return if (presetId == CUSTOM_ID) {
                custom(customFocusMinutes, customBreakMinutes)
            } else {
                ALL.firstOrNull { it.id == presetId } ?: CLASSIC
            }
        }

        fun formatDurationCompact(totalMinutes: Int, hourUnit: String, minUnit: String): String {
            val safe = totalMinutes.coerceAtLeast(0)
            val hours = safe / 60
            val minutes = safe % 60
            return when {
                hours > 0 && minutes > 0 -> "$hours$hourUnit $minutes$minUnit"
                hours > 0 -> "$hours$hourUnit"
                else -> "$minutes$minUnit"
            }
        }

        fun formatPresetLabel(
            focusMinutes: Int,
            breakMinutes: Int,
            hourUnit: String,
            minUnit: String
        ): String {
            val safeFocus = focusMinutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES)
            val safeBreak = breakMinutes.coerceIn(MIN_BREAK_MINUTES, MAX_BREAK_MINUTES)
            if (safeBreak <= 0) {
                return formatDurationCompact(safeFocus, hourUnit, minUnit)
            }
            if (safeFocus < 60 && safeBreak < 60) {
                return "$safeFocus / $safeBreak"
            }
            return "${formatDurationCompact(safeFocus, hourUnit, minUnit)} / " +
                formatDurationCompact(safeBreak, hourUnit, minUnit)
        }
    }
}

data class PomodoroState(
    val preset: PomodoroPreset = PomodoroPreset.CLASSIC,
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val isRunning: Boolean = false,
    val pausedRemainingMs: Long = PomodoroPreset.CLASSIC.focusDurationMs,
    val endElapsedMs: Long = 0L,
    val completedFocusSessions: Int = 0
) {
    val totalDurationMs: Long
        get() = when (phase) {
            PomodoroPhase.FOCUS -> preset.focusDurationMs
            PomodoroPhase.BREAK -> preset.breakDurationMs
        }

    fun remainingMs(nowElapsedMs: Long): Long {
        if (!isRunning) return pausedRemainingMs.coerceIn(0L, totalDurationMs)
        return (endElapsedMs - nowElapsedMs).coerceAtLeast(0L)
    }

    fun progressFraction(nowElapsedMs: Long): Float {
        val total = totalDurationMs.coerceAtLeast(1L)
        val remaining = remainingMs(nowElapsedMs)
        return (1f - (remaining.toFloat() / total.toFloat())).coerceIn(0f, 1f)
    }

    fun start(nowElapsedMs: Long): PomodoroState {
        if (isRunning) return this
        val startFrom = if (pausedRemainingMs <= 0L) totalDurationMs else pausedRemainingMs
        return copy(
            isRunning = true,
            pausedRemainingMs = startFrom,
            endElapsedMs = nowElapsedMs + startFrom
        )
    }

    fun pause(nowElapsedMs: Long): PomodoroState {
        if (!isRunning) return this
        return copy(
            isRunning = false,
            pausedRemainingMs = remainingMs(nowElapsedMs),
            endElapsedMs = 0L
        )
    }

    fun reset(): PomodoroState = copy(
        isRunning = false,
        pausedRemainingMs = totalDurationMs,
        endElapsedMs = 0L
    )

    fun selectPreset(newPreset: PomodoroPreset): PomodoroState = PomodoroState(
        preset = newPreset,
        phase = PomodoroPhase.FOCUS,
        isRunning = false,
        pausedRemainingMs = newPreset.focusDurationMs,
        endElapsedMs = 0L,
        completedFocusSessions = completedFocusSessions
    )

    fun advancePhase(
        completedNaturally: Boolean = false,
        autoStartNext: Boolean = false,
        nowElapsedMs: Long = 0L
    ): PomodoroState {
        val sessions = if (completedNaturally && phase == PomodoroPhase.FOCUS) {
            completedFocusSessions + 1
        } else {
            completedFocusSessions
        }
        if (!preset.hasBreak) {
            return copy(
                phase = PomodoroPhase.FOCUS,
                isRunning = false,
                pausedRemainingMs = preset.focusDurationMs,
                endElapsedMs = 0L,
                completedFocusSessions = sessions
            )
        }
        val nextPhase = if (phase == PomodoroPhase.FOCUS) PomodoroPhase.BREAK else PomodoroPhase.FOCUS
        val nextTotal = if (nextPhase == PomodoroPhase.FOCUS) preset.focusDurationMs else preset.breakDurationMs
        val shouldAutoStart = completedNaturally && autoStartNext && nextTotal > 0L
        return copy(
            phase = nextPhase,
            isRunning = shouldAutoStart,
            pausedRemainingMs = nextTotal,
            endElapsedMs = if (shouldAutoStart) nowElapsedMs + nextTotal else 0L,
            completedFocusSessions = sessions
        )
    }

    companion object {
        const val SAMPLE_RATE = 24_000
        private const val MAX_OUTPUT_GAIN = 0.52

        private data class ChimeNote(
            val freqHz: Double,
            val startSec: Double,
            val decayRate: Double,
            val attackSec: Double
        )

        fun formatCountdown(remainingMs: Long): String {
            val safeMs = remainingMs.coerceAtLeast(0L)
            val totalSeconds = ((safeMs + 999L) / 1_000L).toInt()
            if (totalSeconds >= 3_600) {
                val hours = totalSeconds / 3_600
                val minutes = (totalSeconds % 3_600) / 60
                val seconds = totalSeconds % 60
                return "$hours:${ClassicClockMath.formatTwoDigits(minutes)}:${ClassicClockMath.formatTwoDigits(seconds)}"
            }
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return "${ClassicClockMath.formatTwoDigits(minutes)}:${ClassicClockMath.formatTwoDigits(seconds)}"
        }

        fun generateChimeSamples(
            style: PomodoroSoundStyle,
            completedPhase: PomodoroPhase,
            sampleRate: Int = SAMPLE_RATE
        ): ShortArray {
            if (style == PomodoroSoundStyle.SYSTEM || sampleRate <= 0) {
                return ShortArray(0)
            }
            val (notes, totalDurationSec) = when (style) {
                PomodoroSoundStyle.ZEN_BELL -> if (completedPhase == PomodoroPhase.FOCUS) {
                    listOf(
                        ChimeNote(523.25, 0.00, 4.2, 0.012),
                        ChimeNote(659.25, 0.24, 4.2, 0.012),
                        ChimeNote(783.99, 0.48, 4.0, 0.012)
                    ) to 1.55
                } else {
                    listOf(
                        ChimeNote(783.99, 0.00, 5.0, 0.012),
                        ChimeNote(1046.50, 0.22, 4.8, 0.012)
                    ) to 1.20
                }

                PomodoroSoundStyle.SOFT_CHIME -> if (completedPhase == PomodoroPhase.FOCUS) {
                    listOf(
                        ChimeNote(587.33, 0.00, 6.5, 0.008),
                        ChimeNote(880.00, 0.18, 6.2, 0.008)
                    ) to 0.95
                } else {
                    listOf(
                        ChimeNote(659.25, 0.00, 6.5, 0.008),
                        ChimeNote(987.77, 0.16, 6.2, 0.008)
                    ) to 0.90
                }

                PomodoroSoundStyle.SYSTEM -> emptyList<ChimeNote>() to 0.0
            }

            val totalSamples = (totalDurationSec * sampleRate).roundToInt().coerceAtLeast(1)
            val buffer = DoubleArray(totalSamples)
            for (note in notes) {
                val startIdx = (note.startSec * sampleRate).roundToInt().coerceAtLeast(0)
                for (i in startIdx until totalSamples) {
                    val t = (i - startIdx).toDouble() / sampleRate.toDouble()
                    val attack = if (note.attackSec > 0.0 && t < note.attackSec) {
                        t / note.attackSec
                    } else {
                        1.0
                    }
                    val envelope = attack * exp(-note.decayRate * t)
                    if (t > note.attackSec && envelope < 0.0005) break
                    val basePhase = 2.0 * PI * note.freqHz * t
                    val wave = 0.68 * sin(basePhase) +
                        0.22 * sin(2.0 * basePhase) +
                        0.10 * sin(3.0 * basePhase)
                    buffer[i] += wave * envelope
                }
            }

            return ShortArray(totalSamples) { i ->
                val normalized = (buffer[i] * MAX_OUTPUT_GAIN).coerceIn(-0.88, 0.88)
                (normalized * Short.MAX_VALUE).roundToInt().toShort()
            }
        }
    }
}
