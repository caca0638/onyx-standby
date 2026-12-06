package com.standby.amoled.ui.standby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.ClockStyle
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.media.NotificationBadgesUiState
import com.standby.amoled.system.AlarmMonitor
import com.standby.amoled.system.NextAlarmState
import com.standby.amoled.ui.theme.AmoledBlack
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val ClockFaceTabularStyle = TextStyle(fontFeatureSettings = "tnum")
private val ClockFaceTurkishLocale: Locale = Locale.forLanguageTag("tr-TR")
private val ClockFaceDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM EEEE", ClockFaceTurkishLocale)

/**
 * Unified clock renderer supporting all 4 AMOLED clock styles while isolating
 * clockState reads to this leaf composable (zero parent recomposition on ticks).
 */
@Composable
fun StandByClockBlock(
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    palette: StandByPalette,
    digitSize: TextUnit,
    analogSize: Dp,
    isAodDimmed: Boolean,
    showDate: Boolean = true,
    showSeconds: Boolean = settings.showSeconds,
    centered: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (settings.clockStyle) {
        ClockStyle.BOLD_DIGITAL -> DigitalClockBlock(
            clockState = clockState,
            settings = settings,
            palette = palette,
            digitSize = digitSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )

        ClockStyle.ANALOG -> AnalogClockBlock(
            clockState = clockState,
            palette = palette,
            dialSize = analogSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )

        ClockStyle.RETRO_FLIP -> RetroFlipClockBlock(
            clockState = clockState,
            settings = settings,
            palette = palette,
            digitSize = digitSize,
            isAodDimmed = isAodDimmed,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )

        ClockStyle.ULTRA_MINIMAL -> UltraMinimalClockBlock(
            clockState = clockState,
            settings = settings,
            palette = palette,
            digitSize = digitSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )
    }
}

@Composable
private fun AnalogClockBlock(
    clockState: State<LocalDateTime>,
    palette: StandByPalette,
    dialSize: Dp,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val now = clockState.value
    val dateTextUpper = remember(now.toLocalDate()) {
        now.format(ClockFaceDateFormatter).uppercase(ClockFaceTurkishLocale)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(dialSize)) {
            val radius = size.minDimension * 0.48f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer AMOLED hairline bezel
            drawCircle(
                color = palette.cardBorder,
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // 12 hour markers (accent at 12/3/6/9)
            for (i in 0 until 12) {
                val angleRad = (i * 30.0 - 90.0) * (PI / 180.0)
                val isCardinal = i % 3 == 0
                val innerRatio = if (isCardinal) 0.81f else 0.87f
                val outerRatio = 0.94f
                val start = Offset(
                    x = center.x + (radius * innerRatio * cos(angleRad)).toFloat(),
                    y = center.y + (radius * innerRatio * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (radius * outerRatio * cos(angleRad)).toFloat(),
                    y = center.y + (radius * outerRatio * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = if (isCardinal) palette.accent else palette.secondaryText.copy(alpha = 0.55f),
                    start = start,
                    end = end,
                    strokeWidth = (if (isCardinal) 3.dp else 1.6.dp).toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Hour hand
            val hourAngleDeg = ((now.hour % 12) + now.minute / 60.0) * 30.0 - 90.0
            val hourRad = hourAngleDeg * (PI / 180.0)
            drawLine(
                color = palette.primaryText,
                start = center,
                end = Offset(
                    x = center.x + (radius * 0.50f * cos(hourRad)).toFloat(),
                    y = center.y + (radius * 0.50f * sin(hourRad)).toFloat()
                ),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Minute hand
            val minuteAngleDeg = (now.minute + (if (showSeconds) now.second / 60.0 else 0.0)) * 6.0 - 90.0
            val minuteRad = minuteAngleDeg * (PI / 180.0)
            drawLine(
                color = palette.accent,
                start = center,
                end = Offset(
                    x = center.x + (radius * 0.72f * cos(minuteRad)).toFloat(),
                    y = center.y + (radius * 0.72f * sin(minuteRad)).toFloat()
                ),
                strokeWidth = 3.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Optional second hand (only drawn when seconds are visibly active, keeping AOD 0 idle FPS)
            if (showSeconds) {
                val secondRad = (now.second * 6.0 - 90.0) * (PI / 180.0)
                drawLine(
                    color = palette.secondaryText,
                    start = Offset(
                        x = center.x - (radius * 0.14f * cos(secondRad)).toFloat(),
                        y = center.y - (radius * 0.14f * sin(secondRad)).toFloat()
                    ),
                    end = Offset(
                        x = center.x + (radius * 0.78f * cos(secondRad)).toFloat(),
                        y = center.y + (radius * 0.78f * sin(secondRad)).toFloat()
                    ),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Center pivot
            drawCircle(color = palette.accent, radius = 4.5.dp.toPx(), center = center)
            drawCircle(color = AmoledBlack, radius = 2.dp.toPx(), center = center)
        }

        if (showDate) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = dateTextUpper,
                color = palette.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RetroFlipClockBlock(
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    palette: StandByPalette,
    digitSize: TextUnit,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val now = clockState.value
    val hour = if (settings.use24Hour) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val hourStr = hour.toString().padStart(2, '0')
    val minStr = now.minute.toString().padStart(2, '0')
    val secStr = now.second.toString().padStart(2, '0')
    val amPm = if (!settings.use24Hour) (if (now.hour < 12) "ÖÖ" else "ÖS") else null
    val dateTextUpper = remember(now.toLocalDate()) {
        now.format(ClockFaceDateFormatter).uppercase(ClockFaceTurkishLocale)
    }

    val tileDigitSize = digitSize * 0.72f
    val tileSurfaceColor = if (isAodDimmed) AmoledBlack else palette.cardBg
    val tileBorderColor = if (isAodDimmed) palette.cardBorder else palette.accent.copy(alpha = 0.28f)

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            Text(
                text = dateTextUpper,
                color = palette.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlipDigitTile(
                value = hourStr,
                digitSize = tileDigitSize,
                textColor = palette.primaryText,
                tileColor = tileSurfaceColor,
                borderColor = tileBorderColor,
                badge = amPm,
                badgeColor = palette.accent
            )

            FlipDigitTile(
                value = minStr,
                digitSize = tileDigitSize,
                textColor = palette.primaryText,
                tileColor = tileSurfaceColor,
                borderColor = tileBorderColor,
                badge = if (showSeconds) secStr else null,
                badgeColor = palette.secondaryText
            )
        }
    }
}

@Composable
private fun FlipDigitTile(
    value: String,
    digitSize: TextUnit,
    textColor: Color,
    tileColor: Color,
    borderColor: Color,
    badge: String?,
    badgeColor: Color
) {
    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val minTileWidth = (renderedDigitDp * 1.48f).coerceAtLeast(88.dp)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = tileColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = minTileWidth)
                .drawWithContent {
                    drawContent()
                    val y = size.height / 2f
                    drawLine(
                        color = AmoledBlack,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2.8.dp.toPx()
                    )
                }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                color = textColor,
                fontSize = digitSize,
                lineHeight = digitSize * 0.96f,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )

            if (badge != null) {
                Text(
                    text = badge,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    style = ClockFaceTabularStyle,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }
}

@Composable
private fun UltraMinimalClockBlock(
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    palette: StandByPalette,
    digitSize: TextUnit,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val now = clockState.value
    val hour = if (settings.use24Hour) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val hourStr = hour.toString().padStart(2, '0')
    val minStr = now.minute.toString().padStart(2, '0')
    val secStr = now.second.toString().padStart(2, '0')
    val amPm = if (!settings.use24Hour) (if (now.hour < 12) "ÖÖ" else "ÖS") else null
    val dateTextUpper = remember(now.toLocalDate()) {
        now.format(ClockFaceDateFormatter).uppercase(ClockFaceTurkishLocale)
    }

    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val colonW = (renderedDigitDp * 0.22f).coerceAtLeast(8.dp)
    val colonH = renderedDigitDp * 0.95f

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            Text(
                text = dateTextUpper,
                color = palette.secondaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 2.0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Text(
                text = hourStr,
                color = palette.primaryText,
                fontSize = digitSize,
                lineHeight = digitSize * 0.95f,
                fontWeight = FontWeight.ExtraLight,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )
            Canvas(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .size(width = colonW, height = colonH)
            ) {
                val dotRadius = (size.height * 0.042f).coerceAtLeast(1.4f)
                val centerX = size.width * 0.5f
                val opticalCenterY = size.height * 0.475f
                val halfGap = size.height * 0.165f
                drawCircle(color = palette.accent.copy(alpha = 0.85f), radius = dotRadius, center = Offset(centerX, opticalCenterY - halfGap))
                drawCircle(color = palette.accent.copy(alpha = 0.85f), radius = dotRadius, center = Offset(centerX, opticalCenterY + halfGap))
            }
            Text(
                text = minStr,
                color = palette.primaryText,
                fontSize = digitSize,
                lineHeight = digitSize * 0.95f,
                fontWeight = FontWeight.ExtraLight,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )

            if (showSeconds || amPm != null) {
                Column(
                    modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (amPm != null) {
                        Text(
                            text = amPm,
                            color = palette.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                    if (showSeconds) {
                        Text(
                            text = secStr,
                            color = palette.secondaryText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraLight,
                            style = ClockFaceTabularStyle
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact pill displaying the next scheduled Android alarm clock (zero permissions).
 */
@Composable
fun AlarmPill(
    alarm: NextAlarmState,
    use24Hour: Boolean,
    clockState: State<LocalDateTime>,
    palette: StandByPalette,
    modifier: Modifier = Modifier
) {
    val triggerMs = alarm.triggerTimeMs ?: return
    val currentMinuteKey = clockState.value.minute + clockState.value.hour * 60 + clockState.value.dayOfYear * 1440
    val formatted = remember(triggerMs, use24Hour, currentMinuteKey) {
        val nowMs = clockState.value.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        AlarmMonitor.formatAlarmLabel(
            triggerTimeMs = triggerMs,
            nowMs = nowMs,
            use24Hour = use24Hour
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.cardBg.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, palette.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Alarm,
                contentDescription = "Sıradaki alarm",
                tint = palette.accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = formatted,
                color = palette.primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = ClockFaceTabularStyle,
                maxLines = 1
            )
        }
    }
}

/**
 * Privacy-safe AMOLED notification icons (monochrome small icons + count only, never text).
 */
@Composable
fun NotificationBadgesRow(
    badges: NotificationBadgesUiState,
    palette: StandByPalette,
    modifier: Modifier = Modifier
) {
    if (badges.items.isEmpty()) return

    val iconTintFilter = remember(palette.accent) { ColorFilter.tint(palette.accent) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        badges.items.forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (item.icon != null) {
                    Image(
                        bitmap = item.icon,
                        contentDescription = null,
                        colorFilter = iconTintFilter,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (item.count > 1) {
                    Text(
                        text = item.count.toString(),
                        color = palette.secondaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = ClockFaceTabularStyle
                    )
                }
            }
        }

        if (badges.overflowCount > 0) {
            Text(
                text = "+${badges.overflowCount}",
                color = palette.secondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = ClockFaceTabularStyle
            )
        }
    }
}
