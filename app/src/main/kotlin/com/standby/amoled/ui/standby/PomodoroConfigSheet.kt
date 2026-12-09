package com.standby.amoled.ui.standby

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.system.PomodoroPreset
import com.standby.amoled.system.PomodoroSoundStyle
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.NightPaletteHelper
import com.standby.amoled.ui.theme.SurfaceCard
import com.standby.amoled.ui.theme.SurfaceCardBorder
import com.standby.amoled.ui.theme.SurfaceDark
import com.standby.amoled.ui.theme.TextPrimary
import com.standby.amoled.ui.theme.TextSecondary

private val ConfigTabularStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * Calm AMOLED modal sheet for configuring hour+minute Pomodoro durations,
 * completion chime style, vibration, and auto-continue behavior.
 */
@Composable
fun PomodoroConfigSheet(
    settings: StandBySettings,
    palette: StandByPalette,
    onTestSound: (PomodoroSoundStyle) -> Unit,
    onApply: (
        focusMinutes: Int,
        breakMinutes: Int,
        soundEnabled: Boolean,
        soundStyle: PomodoroSoundStyle,
        vibrationEnabled: Boolean,
        autoContinue: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val activePreset = settings.resolvedPomodoroPreset
    val initialFocusTotal = if (activePreset.isCustom) {
        activePreset.focusMinutes
    } else {
        settings.pomodoroCustomFocusMinutes
    }.coerceIn(PomodoroPreset.MIN_FOCUS_MINUTES, PomodoroPreset.MAX_FOCUS_MINUTES)
    val initialBreakTotal = if (activePreset.isCustom) {
        activePreset.breakMinutes
    } else {
        settings.pomodoroCustomBreakMinutes
    }.coerceIn(PomodoroPreset.MIN_BREAK_MINUTES, PomodoroPreset.MAX_BREAK_MINUTES)

    var focusTotalMinutes by remember(settings) { mutableIntStateOf(initialFocusTotal) }
    var breakTotalMinutes by remember(settings) { mutableIntStateOf(initialBreakTotal) }
    var soundEnabled by remember(settings) { mutableStateOf(settings.pomodoroSoundEnabled) }
    var soundStyle by remember(settings) { mutableStateOf(settings.pomodoroSoundStyle) }
    var vibrationEnabled by remember(settings) { mutableStateOf(settings.pomodoroVibrationEnabled) }
    var autoContinue by remember(settings) { mutableStateOf(settings.pomodoroAutoContinue) }

    val surfaceBg = if (palette.isNight) palette.cardBg else SurfaceDark
    val cardBg = if (palette.isNight) {
        palette.nightTint?.let { NightPaletteHelper.entryBgFrom(it) } ?: Color(0xFF101014)
    } else {
        SurfaceCard
    }
    val borderCol = if (palette.isNight) palette.cardBorder else SurfaceCardBorder
    val accent = palette.accent

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .displayCutoutPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            color = surfaceBg,
            border = BorderStroke(1.dp, borderCol)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = strings.pomodoro.configTitle,
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.closeAction,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = borderCol)

                // Focus Duration (0..12h, min 1m, max 720m)
                DurationStepperSection(
                    title = strings.pomodoro.focusDurationLabel,
                    summaryText = PomodoroPreset.formatDurationCompact(
                        totalMinutes = focusTotalMinutes,
                        hourUnit = strings.timeHourSuffix,
                        minUnit = strings.timeMinSuffix
                    ),
                    hours = focusTotalMinutes / 60,
                    minutes = focusTotalMinutes % 60,
                    maxHours = 12,
                    hoursLabel = strings.pomodoro.hoursLabel,
                    minutesLabel = strings.pomodoro.minutesLabel,
                    hourUnit = strings.timeHourSuffix,
                    minUnit = strings.timeMinSuffix,
                    cardBg = cardBg,
                    borderCol = borderCol,
                    accent = accent,
                    onAdjustMinutes = { delta ->
                        focusTotalMinutes = (focusTotalMinutes + delta).coerceIn(
                            PomodoroPreset.MIN_FOCUS_MINUTES,
                            PomodoroPreset.MAX_FOCUS_MINUTES
                        )
                    }
                )

                // Break Duration (0..4h, min 0m = no break, max 240m)
                DurationStepperSection(
                    title = strings.pomodoro.breakDurationLabel,
                    summaryText = if (breakTotalMinutes <= 0) {
                        strings.pomodoro.noBreakLabel
                    } else {
                        PomodoroPreset.formatDurationCompact(
                            totalMinutes = breakTotalMinutes,
                            hourUnit = strings.timeHourSuffix,
                            minUnit = strings.timeMinSuffix
                        )
                    },
                    hours = breakTotalMinutes / 60,
                    minutes = breakTotalMinutes % 60,
                    maxHours = 4,
                    hoursLabel = strings.pomodoro.hoursLabel,
                    minutesLabel = strings.pomodoro.minutesLabel,
                    hourUnit = strings.timeHourSuffix,
                    minUnit = strings.timeMinSuffix,
                    cardBg = cardBg,
                    borderCol = borderCol,
                    accent = accent,
                    onAdjustMinutes = { delta ->
                        breakTotalMinutes = (breakTotalMinutes + delta).coerceIn(
                            PomodoroPreset.MIN_BREAK_MINUTES,
                            PomodoroPreset.MAX_BREAK_MINUTES
                        )
                    }
                )

                HorizontalDivider(color = borderCol)

                // Completion Sound toggle + Style chips + Test button
                ConfigSwitchRow(
                    title = strings.pomodoro.soundTitle,
                    subtitle = strings.pomodoro.soundSubtitle,
                    checked = soundEnabled,
                    accent = accent,
                    onCheckedChange = { soundEnabled = it }
                )

                AnimatedVisibility(visible = soundEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PomodoroSoundStyle.entries.forEach { style ->
                                val selected = soundStyle == style
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            soundStyle = style
                                            onTestSound(style)
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) accent.copy(alpha = 0.16f) else cardBg,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else borderCol
                                    )
                                ) {
                                    Text(
                                        text = strings.pomodoro.soundStyleLabel(style),
                                        color = if (selected) accent else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onTestSound(soundStyle) },
                                shape = RoundedCornerShape(12.dp),
                                color = accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.pomodoro.testSoundBtn,
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Vibration toggle
                ConfigSwitchRow(
                    title = strings.pomodoro.vibrationTitle,
                    subtitle = strings.pomodoro.vibrationSubtitle,
                    checked = vibrationEnabled,
                    accent = accent,
                    onCheckedChange = { vibrationEnabled = it }
                )

                // Auto-start next phase toggle (only relevant when a break duration exists)
                AnimatedVisibility(visible = breakTotalMinutes > 0) {
                    ConfigSwitchRow(
                        title = strings.pomodoro.autoContinueTitle,
                        subtitle = strings.pomodoro.autoContinueSubtitle,
                        checked = autoContinue,
                        accent = accent,
                        onCheckedChange = { autoContinue = it }
                    )
                }

                HorizontalDivider(color = borderCol)

                // Footer: Close & Apply
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = strings.closeAction,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onApply(
                                    focusTotalMinutes,
                                    breakTotalMinutes,
                                    soundEnabled,
                                    soundStyle,
                                    vibrationEnabled,
                                    autoContinue
                                )
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = accent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = AmoledBlack,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.pomodoro.applyBtn,
                                color = AmoledBlack,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationStepperSection(
    title: String,
    summaryText: String,
    hours: Int,
    minutes: Int,
    maxHours: Int,
    hoursLabel: String,
    minutesLabel: String,
    hourUnit: String,
    minUnit: String,
    cardBg: Color,
    borderCol: Color,
    accent: Color,
    onAdjustMinutes: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = summaryText,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = ConfigTabularStyle
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Hours stepper card
            Surface(
                modifier = Modifier.weight(0.85f),
                shape = RoundedCornerShape(14.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderCol)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = hoursLabel,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepperPillButton(label = "-1", enabled = hours > 0, borderCol = borderCol) {
                            onAdjustMinutes(-60)
                        }
                        Text(
                            text = "$hours$hourUnit",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = ConfigTabularStyle
                        )
                        StepperPillButton(label = "+1", enabled = hours < maxHours, borderCol = borderCol) {
                            onAdjustMinutes(60)
                        }
                    }
                }
            }

            // Minutes stepper card (-5, -1, mm, +1, +5)
            Surface(
                modifier = Modifier.weight(1.45f),
                shape = RoundedCornerShape(14.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderCol)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = minutesLabel,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StepperPillButton(label = "-5", enabled = true, borderCol = borderCol) {
                                onAdjustMinutes(-5)
                            }
                            StepperPillButton(label = "-1", enabled = true, borderCol = borderCol) {
                                onAdjustMinutes(-1)
                            }
                        }
                        Text(
                            text = "${minutes.toString().padStart(2, '0')}$minUnit",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = ConfigTabularStyle
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StepperPillButton(label = "+1", enabled = true, borderCol = borderCol) {
                                onAdjustMinutes(1)
                            }
                            StepperPillButton(label = "+5", enabled = true, borderCol = borderCol) {
                                onAdjustMinutes(5)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperPillButton(
    label: String,
    enabled: Boolean,
    borderCol: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) Color.White.copy(alpha = 0.06f) else Color.Transparent,
        border = BorderStroke(1.dp, if (enabled) borderCol else borderCol.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.4f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = ConfigTabularStyle,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ConfigSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AmoledBlack,
                checkedTrackColor = accent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceCard
            )
        )
    }
}
