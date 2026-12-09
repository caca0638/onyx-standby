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
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.platform.LocalDensity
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
 * Phase completion alerts & advancement are orchestrated globally in [StandByScreen] so they also work off-page.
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
    onStateChange: (PomodoroState) -> Unit,
    onSelectPreset: (PomodoroPreset) -> Unit = { preset -> onStateChange(state.selectPreset(preset)) },
    onToggleSound: () -> Unit = {},
    onOpenConfig: () -> Unit = {}
) {
    val strings = LocalStrings.current
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(state.isRunning, state.endElapsedMs, isPageActive, isAodDimmed) {
        nowElapsed = SystemClock.elapsedRealtime()
        if (!state.isRunning || !isPageActive) return@LaunchedEffect
        while (state.isRunning) {
            val remaining = state.remainingMs(nowElapsed)
            if (remaining <= 0L) {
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

    val customPreset = remember(
        settings.pomodoroCustomFocusMinutes,
        settings.pomodoroCustomBreakMinutes,
        strings.timeHourSuffix,
        strings.timeMinSuffix
    ) {
        PomodoroPreset.custom(
            focusMinutes = settings.pomodoroCustomFocusMinutes,
            breakMinutes = settings.pomodoroCustomBreakMinutes
        ).copy(
            label = PomodoroPreset.formatPresetLabel(
                focusMinutes = settings.pomodoroCustomFocusMinutes,
                breakMinutes = settings.pomodoroCustomBreakMinutes,
                hourUnit = strings.timeHourSuffix,
                minUnit = strings.timeMinSuffix
            )
        )
    }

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

                Spacer(modifier = Modifier.height(16.dp))

                PomodoroPresetRow(
                    selected = state.preset,
                    customPreset = customPreset,
                    soundEnabled = settings.pomodoroSoundEnabled,
                    palette = palette,
                    ringColor = ringColor,
                    isAodDimmed = isAodDimmed,
                    centered = false,
                    onSelect = onSelectPreset,
                    onToggleSound = onToggleSound,
                    onOpenConfig = onOpenConfig
                )

                Spacer(modifier = Modifier.height(18.dp))

                PomodoroControlRow(
                    isRunning = state.isRunning,
                    hasBreak = state.preset.hasBreak,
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
                customPreset = customPreset,
                soundEnabled = settings.pomodoroSoundEnabled,
                palette = palette,
                ringColor = ringColor,
                isAodDimmed = isAodDimmed,
                centered = true,
                onSelect = onSelectPreset,
                onToggleSound = onToggleSound,
                onOpenConfig = onOpenConfig
            )

            PomodoroControlRow(
                isRunning = state.isRunning,
                hasBreak = state.preset.hasBreak,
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
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val countdownFontSp = if (countdownText.length > 5) {
        ((ringSize.value * 0.148f).coerceIn(24f, 36f) / fontScale).sp
    } else {
        ((ringSize.value * 0.21f).coerceIn(34f, 46f) / fontScale).sp
    }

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
                fontSize = countdownFontSp,
                fontWeight = FontWeight.Black,
                fontFamily = ClockFonts.DisplayHeavy,
                style = PomodoroTabularStyle,
                maxLines = 1,
                softWrap = false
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
    customPreset: PomodoroPreset,
    soundEnabled: Boolean,
    palette: StandByPalette,
    ringColor: androidx.compose.ui.graphics.Color,
    isAodDimmed: Boolean,
    centered: Boolean,
    onSelect: (PomodoroPreset) -> Unit,
    onToggleSound: () -> Unit,
    onOpenConfig: () -> Unit
) {
    val strings = LocalStrings.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(
            space = 8.dp,
            alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    style = PomodoroTabularStyle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Custom preset chip (tapping selects custom; tapping while active opens duration & sound config)
        val isCustomSelected = selected.isCustom
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = when {
                isAodDimmed -> AmoledBlack
                isCustomSelected -> ringColor.copy(alpha = 0.18f)
                else -> palette.cardBg
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isCustomSelected) ringColor else palette.cardBorder
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable {
                    if (isCustomSelected) {
                        onOpenConfig()
                    } else {
                        onSelect(customPreset)
                    }
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = strings.pomodoro.configureDesc,
                    tint = if (isCustomSelected) ringColor else palette.secondaryText,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = customPreset.label,
                    color = if (isCustomSelected) ringColor else palette.secondaryText,
                    fontSize = 12.sp,
                    fontWeight = if (isCustomSelected) FontWeight.Bold else FontWeight.Medium,
                    style = PomodoroTabularStyle,
                    maxLines = 1
                )
            }
        }

        // Sound quick mute/unmute icon pill
        Surface(
            shape = CircleShape,
            color = if (isAodDimmed) AmoledBlack else palette.cardBg,
            border = BorderStroke(
                width = 1.dp,
                color = if (soundEnabled) ringColor.copy(alpha = 0.45f) else palette.cardBorder
            ),
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleSound)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (soundEnabled) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (soundEnabled) strings.pomodoro.soundOnDesc else strings.pomodoro.soundOffDesc,
                    tint = if (soundEnabled) ringColor else palette.secondaryText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Direct Configure button
        Surface(
            shape = CircleShape,
            color = if (isAodDimmed) AmoledBlack else palette.cardBg,
            border = BorderStroke(width = 1.dp, color = palette.cardBorder),
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenConfig)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = strings.pomodoro.configureDesc,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PomodoroControlRow(
    isRunning: Boolean,
    hasBreak: Boolean,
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

        if (hasBreak) {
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
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}
