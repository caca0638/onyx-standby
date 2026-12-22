package com.standby.amoled.system

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
enum class PomodoroPhase(val labelTr: String) {
    FOCUS("ODAKLANMA"),
    BREAK("MOLA")
}

@Immutable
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

        fun resolve(
            presetId: String?,
            customFocusMinutes: Int,
            customBreakMinutes: Int
        ): PomodoroPreset {
            return if (presetId == CUSTOM_ID) {
                custom(customFocusMinutes, customBreakMinutes)
            } else {
                ALL.firstOrNull { it.id == presetId } ?: CLASSIC
            }
        }

        fun formatDurationCompact(
            totalMinutes: Int,
            hourUnit: String,
            minUnit: String
        ): String {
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
            val focusText = formatDurationCompact(safeFocus, hourUnit, minUnit)
            val breakText = formatDurationCompact(safeBreak, hourUnit, minUnit)
            return "$focusText / $breakText"
        }
    }
}

/**
 * Pure, monotonic elapsedRealtime-anchored Pomodoro countdown engine.
 * Guarantees zero drift and supports minute-aligned ticks in dimmed AOD mode.
 */
@Immutable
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

    fun reset(): PomodoroState {
        return copy(
            isRunning = false,
            pausedRemainingMs = totalDurationMs,
            endElapsedMs = 0L
        )
    }

    fun selectPreset(newPreset: PomodoroPreset): PomodoroState {
        return PomodoroState(
            preset = newPreset,
            phase = PomodoroPhase.FOCUS,
            isRunning = false,
            pausedRemainingMs = newPreset.focusDurationMs,
            endElapsedMs = 0L,
            completedFocusSessions = completedFocusSessions
        )
    }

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
        fun formatEndTime(
            remainingMs: Long,
            nowEpochMs: Long,
            use24Hour: Boolean,
            zoneId: ZoneId = ZoneId.systemDefault(),
            locale: Locale = Locale.US
        ): String {
            val end = Instant.ofEpochMilli(nowEpochMs).plusMillis(remainingMs.coerceAtLeast(0L))
            val pattern = if (use24Hour) "HH:mm" else "hh:mm a"
            return end.atZone(zoneId).format(DateTimeFormatter.ofPattern(pattern, locale))
        }

        fun nextTickDelayMs(remainingMs: Long, isAodDimmed: Boolean): Long {
            if (remainingMs <= 0L) return 0L
            if (!isAodDimmed) {
                val remainder = remainingMs % 1_000L
                val delay = if (remainder == 0L) 1_000L else remainder
                return delay.coerceAtLeast(50L).coerceAtMost(remainingMs)
            }
            // In dimmed AOD mode, wake only on minute boundaries (or at exact end) to save power
            val remainder = remainingMs % 60_000L
            val delay = if (remainder == 0L) 60_000L else remainder
            return delay.coerceAtLeast(250L).coerceAtMost(remainingMs)
        }

        fun formatCountdown(remainingMs: Long, isAodDimmed: Boolean): String {
            val safeMs = remainingMs.coerceAtLeast(0L)
            if (isAodDimmed && safeMs > 60_000L) {
                val ceilMinutes = ((safeMs + 59_999L) / 60_000L).toInt()
                return if (ceilMinutes >= 60) {
                    val hours = ceilMinutes / 60
                    val minutes = ceilMinutes % 60
                    "$hours:${minutes.toString().padStart(2, '0')}:00"
                } else {
                    "${ceilMinutes.toString().padStart(2, '0')}:00"
                }
            }
            val totalSeconds = ((safeMs + 999L) / 1_000L).toInt()
            if (totalSeconds >= 3_600) {
                val hours = totalSeconds / 3_600
                val minutes = (totalSeconds % 3_600) / 60
                val seconds = totalSeconds % 60
                return "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
            }
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        }
    }
}
