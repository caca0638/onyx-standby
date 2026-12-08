package com.standby.amoled.ui.standby

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.system.PomodoroPhase
import com.standby.amoled.system.PomodoroPreset
import com.standby.amoled.system.PomodoroState
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.ClockFonts
import kotlinx.coroutines.delay
import java.time.LocalDateTime

private val PomodoroTabularStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * AMOLED Focus / Pomodoro timer page.
 * Strictly zero idle ticks when paused or offscreen; switches to minute-aligned ticks in AOD dimmed mode.
 */
@Composable
fun PomodoroPage(
    state: PomodoroState,
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    palette: StandByPalette,
    metrics: StandByLayoutMetrics,
    isLandscape: Boolean,
    isAodDimmed: Boolean,
    isPageActive: Boolean,
    isClockVisible: Boolean = isPageActive,
    onStateChange: (PomodoroState) -> Unit
) {
    val strings = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(state.isRunning, state.endElapsedMs, isPageActive, isAodDimmed) {
        nowElapsed = SystemClock.elapsedRealtime()
        if (!state.isRunning || !isPageActive) return@LaunchedEffect
        while (state.isRunning) {
            val remaining = state.remainingMs(nowElapsed)
            if (remaining <= 0L) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onStateChange(state.advancePhase(completedNaturally = true))
                break
            }
            val delayMs = PomodoroState.nextTickDelayMs(remaining, isAodDimmed)
            delay(delayMs)
            nowElapsed = SystemClock.elapsedRealtime()
        }
    }

    val remainingMs = state.remainingMs(nowElapsed)
    val progress = state.progressFraction(nowElapsed)
    val countdownText = PomodoroState.formatCountdown(remainingMs, isAodDimmed = isAodDimmed && state.isRunning)
    val ringColor = if (state.phase == PomodoroPhase.BREAK) palette.chargingColor else palette.accent

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = metrics.horizontalPaddingDp.dp,
                    vertical = metrics.verticalPaddingDp.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.sectionSpacingDp.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1.0f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                PomodoroRing(
                    ringSize = metrics.pomodoroRingSizeDp.dp,
                    progress = progress,
                    ringColor = ringColor,
                    countdownText = countdownText,
                    phase = state.phase,
                    isRunning = state.isRunning,
                    isAodDimmed = isAodDimmed,
                    palette = palette
                )
            }

            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.completedFocusSessions > 0) {
                            strings.focusRoundsFormat.format(state.completedFocusSessions)
                        } else {
                            strings.focusTitle
                        },
                        color = ringColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    DigitalClockBlock(
                        clockState = clockState,
                        settings = settings,
                        palette = palette,
                        digitSize = metrics.spotlightClockSp.sp,
                        showDate = false,
                        showSeconds = false,
                        centered = false,
                        isActive = isClockVisible
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                PomodoroPresetRow(
                    selected = state.preset,
                    palette = palette,
                    ringColor = ringColor,
                    isAodDimmed = isAodDimmed,
                    onSelect = { preset -> onStateChange(state.selectPreset(preset)) }
                )

                Spacer(modifier = Modifier.height(22.dp))

                PomodoroControlRow(
                    isRunning = state.isRunning,
                    ringColor = ringColor,
                    palette = palette,
                    playButtonSize = metrics.spotlightPlayButtonDp.dp,
                    onTogglePlayPause = {
                        val now = SystemClock.elapsedRealtime()
                        nowElapsed = now
                        onStateChange(if (state.isRunning) state.pause(now) else state.start(now))
                    },
                    onReset = {
                        nowElapsed = SystemClock.elapsedRealtime()
                        onStateChange(state.reset())
                    },
                    onSkipPhase = {
                        nowElapsed = SystemClock.elapsedRealtime()
                        onStateChange(state.advancePhase(completedNaturally = false))
                    }
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = metrics.horizontalPaddingDp.dp,
                    vertical = metrics.verticalPaddingDp.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                text = if (state.completedFocusSessions > 0) {
                    strings.focusRoundsFormat.format(state.completedFocusSessions)
                } else {
                    strings.focusTitle
                },
                color = ringColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            PomodoroRing(
                ringSize = metrics.pomodoroRingSizeDp.dp,
                progress = progress,
                ringColor = ringColor,
                countdownText = countdownText,
                phase = state.phase,
                isRunning = state.isRunning,
                isAodDimmed = isAodDimmed,
                palette = palette
            )

            PomodoroPresetRow(
                selected = state.preset,
                palette = palette,
                ringColor = ringColor,
                isAodDimmed = isAodDimmed,
                onSelect = { preset -> onStateChange(state.selectPreset(preset)) }
            )

            PomodoroControlRow(
                isRunning = state.isRunning,
                ringColor = ringColor,
                palette = palette,
                playButtonSize = metrics.spotlightPlayButtonDp.dp,
                onTogglePlayPause = {
                    val now = SystemClock.elapsedRealtime()
                    nowElapsed = now
                    onStateChange(if (state.isRunning) state.pause(now) else state.start(now))
                },
                onReset = {
                    nowElapsed = SystemClock.elapsedRealtime()
                    onStateChange(state.reset())
                },
                onSkipPhase = {
                    nowElapsed = SystemClock.elapsedRealtime()
                    onStateChange(state.advancePhase(completedNaturally = false))
                }
            )
        }
    }
}

@Composable
private fun PomodoroRing(
    ringSize: Dp,
    progress: Float,
    ringColor: androidx.compose.ui.graphics.Color,
    countdownText: String,
    phase: PomodoroPhase,
    isRunning: Boolean,
    isAodDimmed: Boolean,
    palette: StandByPalette
) {
    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = palette.cardBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = strokeStyle
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = (1f - progress).coerceIn(0f, 1f) * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = strokeStyle
            )
        }

        val strings = LocalStrings.current
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = strings.pomodoroPhaseLabel(phase),
                color = ringColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = countdownText,
                color = palette.primaryText,
                fontSize = 46.sp,
                fontWeight = FontWeight.Black,
                fontFamily = ClockFonts.DisplayHeavy,
                style = PomodoroTabularStyle,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    isRunning && isAodDimmed -> strings.focusMinuteMode
                    isRunning -> strings.focusRunning
                    else -> strings.focusReady
                },
                color = palette.secondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun PomodoroPresetRow(
    selected: PomodoroPreset,
    palette: StandByPalette,
    ringColor: androidx.compose.ui.graphics.Color,
    isAodDimmed: Boolean,
    onSelect: (PomodoroPreset) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PomodoroPreset.ALL.forEach { preset ->
            val isSelected = preset.id == selected.id
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = when {
                    isAodDimmed -> AmoledBlack
                    isSelected -> ringColor.copy(alpha = 0.18f)
                    else -> palette.cardBg
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) ringColor else palette.cardBorder
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelect(preset) }
            ) {
                Text(
                    text = preset.label,
                    color = if (isSelected) ringColor else palette.secondaryText,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    style = PomodoroTabularStyle,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun PomodoroControlRow(
    isRunning: Boolean,
    ringColor: androidx.compose.ui.graphics.Color,
    palette: StandByPalette,
    playButtonSize: Dp,
    onTogglePlayPause: () -> Unit,
    onReset: () -> Unit,
    onSkipPhase: () -> Unit
) {
    val strings = LocalStrings.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onReset,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = strings.resetDesc,
                tint = palette.secondaryText,
                modifier = Modifier.size(28.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(playButtonSize)
                .clip(CircleShape)
                .background(ringColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTogglePlayPause
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isRunning) strings.pauseDesc else strings.playDesc,
                tint = AmoledBlack,
                modifier = Modifier.size(playButtonSize * 0.56f)
            )
        }

        IconButton(
            onClick = onSkipPhase,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = strings.skipPhaseDesc,
                tint = palette.secondaryText,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
