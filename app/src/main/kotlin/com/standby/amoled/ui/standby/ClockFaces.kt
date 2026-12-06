package com.standby.amoled.ui.standby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
private val ClockFaceCompactDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", ClockFaceTurkishLocale)

/**
 * Unified flagship clock renderer supporting all 8 AMOLED styles.
 * Reads [clockState] only when [isActive] is true so offscreen pager pages perform zero redraws.
 */
@Composable
fun StandByClockBlock(
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    palette: StandByPalette,
    digitSize: TextUnit,
    analogSize: Dp,
    canvasWidth: Dp,
    canvasHeight: Dp,
    isAodDimmed: Boolean,
    isActive: Boolean = true,
    showDate: Boolean = true,
    showSeconds: Boolean = settings.showSeconds,
    centered: Boolean = false,
    modifier: Modifier = Modifier
) {
    var cachedTime by remember { mutableStateOf(clockState.value) }
    val now = if (isActive) {
        clockState.value.also { cachedTime = it }
    } else {
        cachedTime
    }

    ClockFaceContent(
        now = now,
        clockStyle = settings.clockStyle,
        use24Hour = settings.use24Hour,
        palette = palette,
        digitSize = digitSize,
        analogSize = analogSize,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        isAodDimmed = isAodDimmed,
        showDate = showDate,
        showSeconds = showSeconds,
        centered = centered,
        modifier = modifier
    )
}

@Composable
private fun ClockFaceContent(
    now: LocalDateTime,
    clockStyle: ClockStyle,
    use24Hour: Boolean,
    palette: StandByPalette,
    digitSize: TextUnit,
    analogSize: Dp,
    canvasWidth: Dp,
    canvasHeight: Dp,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    isMiniPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (clockStyle) {
        ClockStyle.BOLD_DIGITAL -> StandByBoldDigitalBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            digitSize = digitSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )

        ClockStyle.ANALOG -> SwissAnalogClockBlock(
            now = now,
            palette = palette,
            dialSize = analogSize,
            isAodDimmed = isAodDimmed,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            isMiniPreview = isMiniPreview,
            modifier = modifier
        )

        ClockStyle.RETRO_FLIP -> MechanicalFlipClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            digitSize = digitSize,
            isAodDimmed = isAodDimmed,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            isMiniPreview = isMiniPreview,
            modifier = modifier
        )

        ClockStyle.ULTRA_MINIMAL -> GalleryMinimalClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            digitSize = digitSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )

        ClockStyle.DOT_MATRIX -> DotMatrixClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            isAodDimmed = isAodDimmed,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )

        ClockStyle.HOLLOW_OUTLINE -> HollowOutlineClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            digitSize = digitSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            isMiniPreview = isMiniPreview,
            modifier = modifier
        )

        ClockStyle.ORBITAL -> OrbitalClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            dialSize = analogSize,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            isMiniPreview = isMiniPreview,
            modifier = modifier
        )

        ClockStyle.SEVEN_SEGMENT -> SevenSegmentVfdClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            isAodDimmed = isAodDimmed,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            modifier = modifier
        )
    }
}

private fun formatHourMinute(now: LocalDateTime, use24Hour: Boolean): Triple<String, String, String?> {
    val hour = if (use24Hour) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val amPm = if (!use24Hour) (if (now.hour < 12) "ÖÖ" else "ÖS") else null
    return Triple(
        hour.toString().padStart(2, '0'),
        now.minute.toString().padStart(2, '0'),
        amPm
    )
}

@Composable
private fun ClockDateHeader(
    now: LocalDateTime,
    palette: StandByPalette,
    centered: Boolean,
    minimal: Boolean = false
) {
    val dateTextUpper = remember(now.toLocalDate()) {
        now.format(ClockFaceDateFormatter).uppercase(ClockFaceTurkishLocale)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
    ) {
        if (minimal) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = dateTextUpper,
            color = if (minimal) palette.secondaryText else palette.accent,
            fontSize = if (minimal) 12.sp else 13.sp,
            fontWeight = if (minimal) FontWeight.Medium else FontWeight.SemiBold,
            letterSpacing = if (minimal) 2.2.sp else 1.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 1. StandBy Dev — Flagship dual-tone bold digital clock with optical colon.
 */
@Composable
private fun StandByBoldDigitalBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    digitSize: TextUnit,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val secStr = now.second.toString().padStart(2, '0')
    val minuteColor = remember(palette.primaryText, palette.accent, palette.isNight) {
        if (palette.isNight) palette.primaryText else lerp(palette.primaryText, palette.accent, 0.22f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            ClockDateHeader(now = now, palette = palette, centered = centered)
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
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )
            OpticalDotColon(
                digitSize = digitSize,
                color = palette.accent,
                dotRatio = 0.072f,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Text(
                text = minStr,
                color = minuteColor,
                fontSize = digitSize,
                lineHeight = digitSize * 0.95f,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )
            SecondsAndAmPmColumn(
                showSeconds = showSeconds,
                secStr = secStr,
                amPm = amPm,
                palette = palette
            )
        }
    }
}

/**
 * 2. İsviçre Analog — Braun / Swiss watchmaker AMOLED dial with 60 ticks,
 * cardinal numerals, tapered sword hands, counterweight tail, and 6 o'clock date window.
 */
@Composable
private fun SwissAnalogClockBlock(
    now: LocalDateTime,
    palette: StandByPalette,
    dialSize: Dp,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    isMiniPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val handPath = remember { Path() }
    val showNumerals = !isMiniPreview && dialSize >= 135.dp
    val showDateWindow = !isMiniPreview && showDate && dialSize >= 160.dp
    val compactDateText = remember(now.toLocalDate()) {
        now.format(ClockFaceCompactDateFormatter).uppercase(ClockFaceTurkishLocale)
    }

    val numeralStyle = remember(palette.primaryText, dialSize) {
        TextStyle(
            color = palette.primaryText.copy(alpha = 0.88f),
            fontSize = (dialSize.value * 0.088f).coerceIn(11f, 20f).sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            fontFeatureSettings = "tnum"
        )
    }
    val dateWindowStyle = remember(palette.primaryText, dialSize) {
        TextStyle(
            color = palette.primaryText.copy(alpha = 0.92f),
            fontSize = (dialSize.value * 0.054f).coerceIn(9f, 12.5f).sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            fontFeatureSettings = "tnum"
        )
    }

    val measured12 = remember(numeralStyle) { textMeasurer.measure("12", numeralStyle) }
    val measured3 = remember(numeralStyle) { textMeasurer.measure("3", numeralStyle) }
    val measured6 = remember(numeralStyle) { textMeasurer.measure("6", numeralStyle) }
    val measured9 = remember(numeralStyle) { textMeasurer.measure("9", numeralStyle) }
    val measuredDateWindow = remember(compactDateText, dateWindowStyle) {
        textMeasurer.measure(compactDateText, dateWindowStyle)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(dialSize)) {
            val radius = size.minDimension * 0.485f
            val center = Offset(size.width / 2f, size.height / 2f)
            val cosLut = ClockFaceGeometry.ANALOG_TICK_COS
            val sinLut = ClockFaceGeometry.ANALOG_TICK_SIN

            // Outer precision bezel
            drawCircle(
                color = palette.cardBorder,
                radius = radius,
                center = center,
                style = Stroke(width = (radius * 0.015f).coerceAtLeast(1.dp.toPx()))
            )

            // 60 minute ticks + 12 bold hour indices
            val step = if (isMiniPreview) 5 else 1
            var i = 0
            while (i < 60) {
                val c = cosLut[i]
                val s = sinLut[i]
                val isCardinal = i % 15 == 0
                val isHour = i % 5 == 0
                val inner = when {
                    isCardinal -> radius * 0.82f
                    isHour -> radius * 0.855f
                    else -> radius * 0.91f
                }
                val outer = radius * 0.955f
                val stroke = when {
                    isCardinal -> (radius * 0.032f).coerceAtLeast(1.8f)
                    isHour -> (radius * 0.020f).coerceAtLeast(1.3f)
                    else -> (radius * 0.009f).coerceAtLeast(0.8f)
                }
                val tickColor = when {
                    isCardinal -> palette.accent
                    isHour -> palette.primaryText.copy(alpha = 0.72f)
                    else -> palette.secondaryText.copy(alpha = if (isAodDimmed) 0.22f else 0.35f)
                }
                drawLine(
                    color = tickColor,
                    start = Offset(center.x + inner * c, center.y + inner * s),
                    end = Offset(center.x + outer * c, center.y + outer * s),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                i += step
            }

            // Crisp 12 / 3 / 6 / 9 cardinal numerals
            if (showNumerals) {
                val numR = radius * 0.67f
                drawText(
                    measured12,
                    topLeft = Offset(
                        center.x - measured12.size.width / 2f,
                        center.y - numR - measured12.size.height / 2f
                    )
                )
                drawText(
                    measured3,
                    topLeft = Offset(
                        center.x + numR - measured3.size.width / 2f,
                        center.y - measured3.size.height / 2f
                    )
                )
                if (!showDateWindow) {
                    drawText(
                        measured6,
                        topLeft = Offset(
                            center.x - measured6.size.width / 2f,
                            center.y + numR - measured6.size.height / 2f
                        )
                    )
                }
                drawText(
                    measured9,
                    topLeft = Offset(
                        center.x - numR - measured9.size.width / 2f,
                        center.y - measured9.size.height / 2f
                    )
                )
            }

            // Embedded mechanical 6 o'clock date window
            if (showDateWindow) {
                val padX = 7.dp.toPx()
                val padY = 3.dp.toPx()
                val boxW = measuredDateWindow.size.width + padX * 2f
                val boxH = measuredDateWindow.size.height + padY * 2f
                val boxTopLeft = Offset(
                    center.x - boxW / 2f,
                    center.y + radius * 0.44f - boxH / 2f
                )
                drawRoundRect(
                    color = if (isAodDimmed) AmoledBlack else palette.cardBg,
                    topLeft = boxTopLeft,
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                drawRoundRect(
                    color = palette.cardBorder,
                    topLeft = boxTopLeft,
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawText(
                    measuredDateWindow,
                    topLeft = Offset(boxTopLeft.x + padX, boxTopLeft.y + padY)
                )
            }

            // Tapered sword hour hand (reusing Path)
            val hourRad = (((now.hour % 12) + now.minute / 60.0) * 30.0 - 90.0) * (PI / 180.0)
            drawTaperedHand(
                path = handPath,
                center = center,
                angleRad = hourRad,
                length = radius * 0.50f,
                tail = radius * 0.11f,
                baseHalfWidth = (radius * 0.042f).coerceAtLeast(2.2f),
                tipHalfWidth = (radius * 0.016f).coerceAtLeast(1.0f),
                color = palette.primaryText
            )

            // Tapered sword minute hand
            val minuteRad = ((now.minute + (if (showSeconds) now.second / 60.0 else 0.0)) * 6.0 - 90.0) * (PI / 180.0)
            drawTaperedHand(
                path = handPath,
                center = center,
                angleRad = minuteRad,
                length = radius * 0.74f,
                tail = radius * 0.14f,
                baseHalfWidth = (radius * 0.032f).coerceAtLeast(1.8f),
                tipHalfWidth = (radius * 0.011f).coerceAtLeast(0.8f),
                color = palette.accent
            )

            // Optional thin sweep-style second hand (only when seconds visibly active)
            if (showSeconds && !isMiniPreview) {
                val secRad = (now.second * 6.0 - 90.0) * (PI / 180.0)
                val sc = cos(secRad).toFloat()
                val ss = sin(secRad).toFloat()
                drawLine(
                    color = palette.primaryText.copy(alpha = 0.85f),
                    start = Offset(center.x - radius * 0.18f * sc, center.y - radius * 0.18f * ss),
                    end = Offset(center.x + radius * 0.82f * sc, center.y + radius * 0.82f * ss),
                    strokeWidth = (radius * 0.013f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = palette.accent,
                    radius = (radius * 0.025f).coerceAtLeast(2.2f),
                    center = Offset(center.x - radius * 0.14f * sc, center.y - radius * 0.14f * ss)
                )
            }

            // Layered watchmaker center hub
            drawCircle(color = palette.accent, radius = (radius * 0.052f).coerceAtLeast(3f), center = center)
            drawCircle(color = palette.primaryText, radius = (radius * 0.028f).coerceAtLeast(1.8f), center = center)
            drawCircle(color = AmoledBlack, radius = (radius * 0.013f).coerceAtLeast(1f), center = center)
        }

        if (showDate && !showDateWindow && !isMiniPreview) {
            Spacer(modifier = Modifier.height(10.dp))
            ClockDateHeader(now = now, palette = palette, centered = centered)
        }
    }
}

private fun DrawScope.drawTaperedHand(
    path: Path,
    center: Offset,
    angleRad: Double,
    length: Float,
    tail: Float,
    baseHalfWidth: Float,
    tipHalfWidth: Float,
    color: Color
) {
    val c = cos(angleRad).toFloat()
    val s = sin(angleRad).toFloat()
    val px = -s
    val py = c

    val tailX = center.x - tail * c
    val tailY = center.y - tail * s
    val tipX = center.x + length * c
    val tipY = center.y + length * s

    path.reset()
    path.moveTo(tailX + px * (baseHalfWidth * 0.72f), tailY + py * (baseHalfWidth * 0.72f))
    path.lineTo(center.x + px * baseHalfWidth, center.y + py * baseHalfWidth)
    path.lineTo(tipX + px * tipHalfWidth, tipY + py * tipHalfWidth)
    path.lineTo(tipX + c * (tipHalfWidth * 1.4f), tipY + s * (tipHalfWidth * 1.4f))
    path.lineTo(tipX - px * tipHalfWidth, tipY - py * tipHalfWidth)
    path.lineTo(center.x - px * baseHalfWidth, center.y - py * baseHalfWidth)
    path.lineTo(tailX - px * (baseHalfWidth * 0.72f), tailY - py * (baseHalfWidth * 0.72f))
    path.close()
    drawPath(path = path, color = color)
}

/**
 * 3. Mekanik Flip — Solari / Twemco inspired split-flap tiles with hinge notches,
 * subtle top/bottom shading (collapsing to #000000 in AOD), and crisp mechanical center seam.
 */
@Composable
private fun MechanicalFlipClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    digitSize: TextUnit,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    isMiniPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val secStr = now.second.toString().padStart(2, '0')
    val tileDigitSize = digitSize * 0.72f
    val topTileColor = if (isAodDimmed) AmoledBlack else palette.cardBg
    val bottomTileColor = if (isAodDimmed) AmoledBlack else lerp(palette.cardBg, AmoledBlack, 0.32f)
    val tileBorderColor = if (isAodDimmed) palette.cardBorder else palette.accent.copy(alpha = 0.28f)

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate && !isMiniPreview) {
            ClockDateHeader(now = now, palette = palette, centered = centered)
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isMiniPreview) 5.dp else 10.dp)
        ) {
            MechanicalFlipTile(
                value = hourStr,
                digitSize = tileDigitSize,
                textColor = palette.primaryText,
                topColor = topTileColor,
                bottomColor = bottomTileColor,
                borderColor = tileBorderColor,
                hingeColor = palette.accent.copy(alpha = if (isAodDimmed) 0.35f else 0.55f),
                badge = if (isMiniPreview) null else amPm,
                badgeColor = palette.accent,
                isMiniPreview = isMiniPreview
            )

            MechanicalFlipTile(
                value = minStr,
                digitSize = tileDigitSize,
                textColor = palette.primaryText,
                topColor = topTileColor,
                bottomColor = bottomTileColor,
                borderColor = tileBorderColor,
                hingeColor = palette.accent.copy(alpha = if (isAodDimmed) 0.35f else 0.55f),
                badge = if (!isMiniPreview && showSeconds) secStr else null,
                badgeColor = palette.secondaryText,
                isMiniPreview = isMiniPreview
            )
        }
    }
}

@Composable
private fun MechanicalFlipTile(
    value: String,
    digitSize: TextUnit,
    textColor: Color,
    topColor: Color,
    bottomColor: Color,
    borderColor: Color,
    hingeColor: Color,
    badge: String?,
    badgeColor: Color,
    isMiniPreview: Boolean
) {
    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val minTileWidth = if (isMiniPreview) {
        (renderedDigitDp * 1.45f).coerceAtLeast(32.dp)
    } else {
        (renderedDigitDp * 1.48f).coerceAtLeast(86.dp)
    }
    val corner = if (isMiniPreview) 8.dp else 18.dp

    Surface(
        shape = RoundedCornerShape(corner),
        color = topColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = minTileWidth)
                .drawWithContent {
                    val midY = size.height / 2f
                    // Subtle darker lower flap half (pure #000000 in AOD)
                    if (bottomColor != topColor) {
                        drawRect(
                            color = bottomColor,
                            topLeft = Offset(0f, midY),
                            size = Size(size.width, size.height - midY)
                        )
                    }
                    drawContent()
                    // Mechanical center split seam
                    val seamHeight = (if (isMiniPreview) 1.5.dp else 2.8.dp).toPx()
                    drawLine(
                        color = AmoledBlack,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = seamHeight
                    )
                    // Subtle lower flap top highlight
                    drawLine(
                        color = borderColor.copy(alpha = 0.45f),
                        start = Offset(0f, midY + seamHeight * 0.55f),
                        end = Offset(size.width, midY + seamHeight * 0.55f),
                        strokeWidth = 0.8.dp.toPx()
                    )
                    // Miniature left & right mechanical hinge notches
                    val hingeW = (if (isMiniPreview) 2.2.dp else 4.5.dp).toPx()
                    val hingeH = (if (isMiniPreview) 6.dp else 12.dp).toPx()
                    val r = hingeW * 0.45f
                    drawRoundRect(
                        color = hingeColor,
                        topLeft = Offset(0f, midY - hingeH / 2f),
                        size = Size(hingeW, hingeH),
                        cornerRadius = CornerRadius(r, r)
                    )
                    drawRoundRect(
                        color = hingeColor,
                        topLeft = Offset(size.width - hingeW, midY - hingeH / 2f),
                        size = Size(hingeW, hingeH),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
                .padding(
                    horizontal = if (isMiniPreview) 6.dp else 16.dp,
                    vertical = if (isMiniPreview) 4.dp else 10.dp
                ),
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

/**
 * 4. Galeri İnce — Ultra-thin editorial gallery typography with vertical accent bar.
 */
@Composable
private fun GalleryMinimalClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    digitSize: TextUnit,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val secStr = now.second.toString().padStart(2, '0')

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            ClockDateHeader(now = now, palette = palette, centered = centered, minimal = true)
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
                fontWeight = FontWeight.Thin,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )
            OpticalDotColon(
                digitSize = digitSize,
                color = palette.accent.copy(alpha = 0.85f),
                dotRatio = 0.036f,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Text(
                text = minStr,
                color = palette.primaryText.copy(alpha = 0.92f),
                fontSize = digitSize,
                lineHeight = digitSize * 0.95f,
                fontWeight = FontWeight.Thin,
                fontFamily = FontFamily.SansSerif,
                style = ClockFaceTabularStyle,
                maxLines = 1,
                softWrap = false
            )
            SecondsAndAmPmColumn(
                showSeconds = showSeconds,
                secStr = secStr,
                amPm = amPm,
                palette = palette,
                thin = true
            )
        }
    }
}

/**
 * 5. Dot-Matrix — Nothing OS / Teenage Engineering 5x7 rounded LED matrix clock.
 * Dormant matrix dots drop to pure #000000 in AOD dimmed mode for maximum OLED efficiency.
 */
@Composable
private fun DotMatrixClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    canvasWidth: Dp,
    canvasHeight: Dp,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val secStr = now.second.toString().padStart(2, '0')
    val h1 = hourStr[0] - '0'
    val h2 = hourStr[1] - '0'
    val m1 = minStr[0] - '0'
    val m2 = minStr[1] - '0'
    val minuteDotColor = remember(palette.primaryText, palette.accent, palette.isNight) {
        if (palette.isNight) palette.primaryText else lerp(palette.primaryText, palette.accent, 0.25f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            ClockDateHeader(now = now, palette = palette, centered = centered)
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Canvas(
                modifier = Modifier.size(width = canvasWidth, height = canvasHeight)
            ) {
                // Layout units: 5 + 1.4 + 5 + 2.6 + 5 + 1.4 + 5 = 25.4 cols x 7 rows
                val totalCols = 25.4f
                val rows = ClockFaceGeometry.DOT_MATRIX_ROWS.toFloat()
                val cell = minOf(size.width / totalCols, size.height / rows)
                val gridW = cell * totalCols
                val gridH = cell * rows
                val originX = if (centered) (size.width - gridW) / 2f else 0f
                val originY = (size.height - gridH) / 2f
                val dotRadius = cell * 0.37f
                val inactiveColor = palette.secondaryText.copy(alpha = 0.085f)

                fun drawDigit(digit: Int, startCol: Float, activeColor: Color) {
                    for (r in 0 until ClockFaceGeometry.DOT_MATRIX_ROWS) {
                        val cy = originY + (r + 0.5f) * cell
                        for (c in 0 until ClockFaceGeometry.DOT_MATRIX_COLS) {
                            val active = ClockFaceGeometry.isDotActive(digit, r, c)
                            if (!active && isAodDimmed) continue
                            val cx = originX + (startCol + c + 0.5f) * cell
                            drawCircle(
                                color = if (active) activeColor else inactiveColor,
                                radius = if (active) dotRadius else dotRadius * 0.72f,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }

                drawDigit(h1, 0f, palette.primaryText)
                drawDigit(h2, 6.4f, palette.primaryText)

                // Center LED colon dots at rows 2 and 4
                val colonX = originX + 12.7f * cell
                drawCircle(
                    color = palette.accent,
                    radius = dotRadius * 1.05f,
                    center = Offset(colonX, originY + 2.35f * cell)
                )
                drawCircle(
                    color = palette.accent,
                    radius = dotRadius * 1.05f,
                    center = Offset(colonX, originY + 4.65f * cell)
                )

                drawDigit(m1, 14.0f, minuteDotColor)
                drawDigit(m2, 20.4f, minuteDotColor)
            }

            SecondsAndAmPmColumn(
                showSeconds = showSeconds,
                secStr = secStr,
                amPm = amPm,
                palette = palette
            )
        }
    }
}

/**
 * 6. Neon Kontur — Hollow pure-#000000 interior outline typography using Compose Stroke DrawStyle.
 * Cuts lit AMOLED pixels by ~75% for ultra-low burn-in and futuristic look.
 */
@Composable
private fun HollowOutlineClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    digitSize: TextUnit,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    isMiniPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val secStr = now.second.toString().padStart(2, '0')
    val density = LocalDensity.current
    val strokeWidthPx = remember(digitSize, density, isMiniPreview) {
        with(density) {
            val digitDp = digitSize.toDp().value
            val dpStroke = if (isMiniPreview) {
                (digitDp * 0.048f).coerceIn(1.1f, 1.8f)
            } else {
                (digitDp * 0.030f).coerceIn(2.2f, 4.4f)
            }
            dpStroke.dp.toPx()
        }
    }
    val outlineStyle = remember(strokeWidthPx) {
        TextStyle(
            fontFeatureSettings = "tnum",
            drawStyle = Stroke(
                width = strokeWidthPx,
                join = StrokeJoin.Round,
                cap = StrokeCap.Round
            )
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate && !isMiniPreview) {
            ClockDateHeader(now = now, palette = palette, centered = centered)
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
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif,
                style = outlineStyle,
                maxLines = 1,
                softWrap = false
            )
            HollowRingColon(
                digitSize = digitSize,
                color = palette.accent,
                strokeWidthPx = strokeWidthPx * 0.9f,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Text(
                text = minStr,
                color = palette.accent,
                fontSize = digitSize,
                lineHeight = digitSize * 0.95f,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif,
                style = outlineStyle,
                maxLines = 1,
                softWrap = false
            )
            if (!isMiniPreview) {
                SecondsAndAmPmColumn(
                    showSeconds = showSeconds,
                    secStr = secStr,
                    amPm = amPm,
                    palette = palette
                )
            }
        }
    }
}

/**
 * 7. Yörünge — Geometric astronomical orbital dial with concentric hour & minute progress rings
 * and luminous orbital nodes around a crisp centered readout.
 */
@Composable
private fun OrbitalClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    dialSize: Dp,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    isMiniPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val angles = ClockFaceGeometry.orbitalAngles(
        hour24 = now.hour,
        minute = now.minute,
        second = now.second,
        use24Hour = use24Hour,
        showSeconds = showSeconds && !isMiniPreview
    )
    val compactDate = remember(now.toLocalDate()) {
        now.format(ClockFaceCompactDateFormatter).uppercase(ClockFaceTurkishLocale)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(dialSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(dialSize)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.minDimension * 0.455f
                val innerR = size.minDimension * 0.355f
                val outerStroke = (size.minDimension * 0.022f).coerceAtLeast(1.8f)
                val innerStroke = (size.minDimension * 0.017f).coerceAtLeast(1.4f)

                // Outer minute orbit track & progress arc
                drawCircle(
                    color = palette.cardBorder,
                    radius = outerR,
                    center = center,
                    style = Stroke(width = outerStroke * 0.65f)
                )
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = angles.minuteSweepDeg,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                )

                // Minute planet node at arc tip
                val minRad = (-90.0 + angles.minuteSweepDeg) * (PI / 180.0)
                val minNode = Offset(
                    center.x + (outerR * cos(minRad)).toFloat(),
                    center.y + (outerR * sin(minRad)).toFloat()
                )
                drawCircle(color = AmoledBlack, radius = outerStroke * 2.1f, center = minNode)
                drawCircle(color = palette.accent, radius = outerStroke * 1.45f, center = minNode)

                // Inner hour orbit track & progress arc
                drawCircle(
                    color = palette.cardBorder.copy(alpha = 0.7f),
                    radius = innerR,
                    center = center,
                    style = Stroke(width = innerStroke * 0.65f)
                )
                drawArc(
                    color = palette.primaryText.copy(alpha = 0.80f),
                    startAngle = -90f,
                    sweepAngle = angles.hourSweepDeg,
                    useCenter = false,
                    topLeft = Offset(center.x - innerR, center.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                )

                // Hour moon node at arc tip
                val hourRad = (-90.0 + angles.hourSweepDeg) * (PI / 180.0)
                val hourNode = Offset(
                    center.x + (innerR * cos(hourRad)).toFloat(),
                    center.y + (innerR * sin(hourRad)).toFloat()
                )
                drawCircle(color = AmoledBlack, radius = innerStroke * 1.9f, center = hourNode)
                drawCircle(color = palette.primaryText, radius = innerStroke * 1.3f, center = hourNode)

                // Optional outermost micro-star for seconds
                val secDeg = angles.secondAngleDeg
                if (secDeg != null) {
                    val secR = size.minDimension * 0.488f
                    val secRad = secDeg * (PI / 180.0)
                    drawCircle(
                        color = palette.secondaryText,
                        radius = (outerStroke * 0.65f).coerceAtLeast(1.8f),
                        center = Offset(
                            center.x + (secR * cos(secRad)).toFloat(),
                            center.y + (secR * sin(secRad)).toFloat()
                        )
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$hourStr:$minStr",
                    color = palette.primaryText,
                    fontSize = (dialSize.value * (if (isMiniPreview) 0.21f else 0.195f)).coerceIn(11f, 52f).sp,
                    fontWeight = FontWeight.Bold,
                    style = ClockFaceTabularStyle,
                    maxLines = 1
                )
                if (!isMiniPreview) {
                    if (amPm != null) {
                        Text(
                            text = amPm,
                            color = palette.accent,
                            fontSize = (dialSize.value * 0.056f).coerceIn(10f, 13f).sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (showDate) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = compactDate,
                            color = palette.accent,
                            fontSize = (dialSize.value * 0.056f).coerceIn(10f, 13f).sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.4.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 8. Retro VFD — 7-degree slanted chamfered hexagonal 7-segment classic desk clock.
 * Ghost segments shut completely off (#000000) in AOD dimmed mode.
 */
@Composable
private fun SevenSegmentVfdClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    canvasWidth: Dp,
    canvasHeight: Dp,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier
) {
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour)
    val secStr = now.second.toString().padStart(2, '0')
    val h1 = hourStr[0] - '0'
    val h2 = hourStr[1] - '0'
    val m1 = minStr[0] - '0'
    val m2 = minStr[1] - '0'
    val segmentPath = remember { Path() }
    val minuteColor = remember(palette.primaryText, palette.accent, palette.isNight) {
        if (palette.isNight) palette.primaryText else lerp(palette.primaryText, palette.accent, 0.25f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            ClockDateHeader(now = now, palette = palette, centered = centered)
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Canvas(
                modifier = Modifier.size(width = canvasWidth, height = canvasHeight)
            ) {
                // 4 digits of width W + 2 inter-digit gaps (0.26W) + 1 colon gap (0.58W) + slant margin
                val slantRatio = 0.12f // ~7 degrees forward italic lean
                val aspectHOverW = 1.78f
                val totalUnits = 4f + 0.26f * 2f + 0.58f + slantRatio * aspectHOverW
                val digitW = minOf(size.width / totalUnits, size.height / aspectHOverW)
                val digitH = digitW * aspectHOverW
                val slantOffset = digitH * slantRatio
                val totalDrawnW = digitW * (4f + 0.52f + 0.58f) + slantOffset
                val originX = if (centered) (size.width - totalDrawnW) / 2f else 0f
                val originY = (size.height - digitH) / 2f
                val thickness = digitW * 0.165f
                val gap = thickness * 0.26f
                val ghostColor = palette.secondaryText.copy(alpha = 0.07f)

                fun slantX(x: Float, y: Float): Float {
                    // Top leans right relative to bottom
                    val progressFromBottom = 1f - ((y - originY) / digitH)
                    return x + slantOffset * progressFromBottom
                }

                fun drawHorizontalSegment(
                    left: Float,
                    right: Float,
                    centerY: Float,
                    color: Color
                ) {
                    val halfT = thickness / 2f
                    val bevel = halfT * 0.92f
                    segmentPath.reset()
                    segmentPath.moveTo(slantX(left, centerY), centerY)
                    segmentPath.lineTo(slantX(left + bevel, centerY - halfT), centerY - halfT)
                    segmentPath.lineTo(slantX(right - bevel, centerY - halfT), centerY - halfT)
                    segmentPath.lineTo(slantX(right, centerY), centerY)
                    segmentPath.lineTo(slantX(right - bevel, centerY + halfT), centerY + halfT)
                    segmentPath.lineTo(slantX(left + bevel, centerY + halfT), centerY + halfT)
                    segmentPath.close()
                    drawPath(segmentPath, color = color)
                }

                fun drawVerticalSegment(
                    centerX: Float,
                    top: Float,
                    bottom: Float,
                    color: Color
                ) {
                    val halfT = thickness / 2f
                    val bevel = halfT * 0.92f
                    segmentPath.reset()
                    segmentPath.moveTo(slantX(centerX, top), top)
                    segmentPath.lineTo(slantX(centerX + halfT, top + bevel), top + bevel)
                    segmentPath.lineTo(slantX(centerX + halfT, bottom - bevel), bottom - bevel)
                    segmentPath.lineTo(slantX(centerX, bottom), bottom)
                    segmentPath.lineTo(slantX(centerX - halfT, bottom - bevel), bottom - bevel)
                    segmentPath.lineTo(slantX(centerX - halfT, top + bevel), top + bevel)
                    segmentPath.close()
                    drawPath(segmentPath, color = color)
                }

                fun drawSevenSegDigit(digit: Int, x0: Float, activeColor: Color) {
                    val mask = ClockFaceGeometry.sevenSegmentMaskForDigit(digit)
                    val halfT = thickness / 2f
                    val xLeft = x0 + halfT
                    val xRight = x0 + digitW - halfT
                    val yTop = originY + halfT
                    val yMid = originY + digitH / 2f
                    val yBot = originY + digitH - halfT

                    fun segColor(bit: Int): Color? {
                        return if ((mask and bit) != 0) activeColor else if (isAodDimmed) null else ghostColor
                    }

                    segColor(ClockFaceGeometry.SEG_A)?.let {
                        drawHorizontalSegment(xLeft + gap, xRight - gap, yTop, it)
                    }
                    segColor(ClockFaceGeometry.SEG_G)?.let {
                        drawHorizontalSegment(xLeft + gap, xRight - gap, yMid, it)
                    }
                    segColor(ClockFaceGeometry.SEG_D)?.let {
                        drawHorizontalSegment(xLeft + gap, xRight - gap, yBot, it)
                    }
                    segColor(ClockFaceGeometry.SEG_F)?.let {
                        drawVerticalSegment(xLeft, yTop + gap, yMid - gap, it)
                    }
                    segColor(ClockFaceGeometry.SEG_B)?.let {
                        drawVerticalSegment(xRight, yTop + gap, yMid - gap, it)
                    }
                    segColor(ClockFaceGeometry.SEG_E)?.let {
                        drawVerticalSegment(xLeft, yMid + gap, yBot - gap, it)
                    }
                    segColor(ClockFaceGeometry.SEG_C)?.let {
                        drawVerticalSegment(xRight, yMid + gap, yBot - gap, it)
                    }
                }

                val xH1 = originX
                val xH2 = xH1 + digitW * 1.26f
                val colonCenterX = xH2 + digitW * 1.29f
                val xM1 = xH2 + digitW * 1.58f
                val xM2 = xM1 + digitW * 1.26f

                drawSevenSegDigit(h1, xH1, palette.primaryText)
                drawSevenSegDigit(h2, xH2, palette.primaryText)

                // Slanted geometric VFD colon dots
                val colonDotR = thickness * 0.56f
                val yC1 = originY + digitH * 0.34f
                val yC2 = originY + digitH * 0.66f
                drawCircle(color = palette.accent, radius = colonDotR, center = Offset(slantX(colonCenterX, yC1), yC1))
                drawCircle(color = palette.accent, radius = colonDotR, center = Offset(slantX(colonCenterX, yC2), yC2))

                drawSevenSegDigit(m1, xM1, minuteColor)
                drawSevenSegDigit(m2, xM2, minuteColor)
            }

            SecondsAndAmPmColumn(
                showSeconds = showSeconds,
                secStr = secStr,
                amPm = amPm,
                palette = palette
            )
        }
    }
}

@Composable
private fun OpticalDotColon(
    digitSize: TextUnit,
    color: Color,
    dotRatio: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val boxWidth = (renderedDigitDp * 0.24f).coerceAtLeast(8.dp)
    val boxHeight = renderedDigitDp * 0.95f

    Canvas(modifier = modifier.size(width = boxWidth, height = boxHeight)) {
        val dotRadius = (size.height * dotRatio).coerceAtLeast(1.4f)
        val centerX = size.width * 0.5f
        val opticalCenterY = size.height * 0.475f
        val halfGap = size.height * 0.165f
        drawCircle(color = color, radius = dotRadius, center = Offset(centerX, opticalCenterY - halfGap))
        drawCircle(color = color, radius = dotRadius, center = Offset(centerX, opticalCenterY + halfGap))
    }
}

@Composable
private fun HollowRingColon(
    digitSize: TextUnit,
    color: Color,
    strokeWidthPx: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val boxWidth = (renderedDigitDp * 0.26f).coerceAtLeast(8.dp)
    val boxHeight = renderedDigitDp * 0.95f

    Canvas(modifier = modifier.size(width = boxWidth, height = boxHeight)) {
        val ringRadius = (size.height * 0.068f).coerceAtLeast(2.2f)
        val ringStroke = Stroke(width = strokeWidthPx.coerceAtLeast(1.5f))
        val centerX = size.width * 0.5f
        val opticalCenterY = size.height * 0.475f
        val halfGap = size.height * 0.165f
        drawCircle(color = color, radius = ringRadius, center = Offset(centerX, opticalCenterY - halfGap), style = ringStroke)
        drawCircle(color = color, radius = ringRadius, center = Offset(centerX, opticalCenterY + halfGap), style = ringStroke)
    }
}

@Composable
private fun SecondsAndAmPmColumn(
    showSeconds: Boolean,
    secStr: String,
    amPm: String?,
    palette: StandByPalette,
    thin: Boolean = false
) {
    if (!showSeconds && amPm == null) return
    Column(
        modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (amPm != null) {
            Text(
                text = amPm,
                color = palette.accent,
                fontSize = if (thin) 14.sp else 16.sp,
                fontWeight = if (thin) FontWeight.Normal else FontWeight.Bold
            )
        }
        if (showSeconds) {
            Text(
                text = secStr,
                color = palette.secondaryText,
                fontSize = if (thin) 20.sp else 22.sp,
                fontWeight = if (thin) FontWeight.ExtraLight else FontWeight.SemiBold,
                style = ClockFaceTabularStyle
            )
        }
    }
}

private val PreviewSampleTime: LocalDateTime = LocalDateTime.of(2026, 12, 6, 10, 9, 0)

/**
 * Static zero-tick AMOLED miniature gallery card used in Settings to preview all 8 clock styles.
 */
@Composable
fun ClockStylePreviewCard(
    style: ClockStyle,
    selected: Boolean,
    accent: Color,
    isNight: Boolean,
    use24Hour: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPalette = remember(accent, isNight) {
        if (isNight) {
            StandByPalette(
                primaryText = Color(0xFFFF3B30),
                secondaryText = Color(0xFFA8201A),
                accent = Color(0xFFFF3B30),
                cardBg = Color(0xFF140505),
                cardBorder = Color(0xFF5A1612),
                chargingColor = Color(0xFFFF3B30),
                isNight = true
            )
        } else {
            StandByPalette(
                primaryText = Color(0xFFF5F5F7),
                secondaryText = Color(0xFF8E8E93),
                accent = accent,
                cardBg = Color(0xFF121216),
                cardBorder = Color(0xFF282830),
                chargingColor = Color(0xFF30D158),
                isNight = false
            )
        }
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = AmoledBlack,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) accent else Color(0xFF24242C)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                contentAlignment = Alignment.Center
            ) {
                ClockFaceContent(
                    now = PreviewSampleTime,
                    clockStyle = style,
                    use24Hour = use24Hour,
                    palette = previewPalette,
                    digitSize = 26.sp,
                    analogSize = 54.dp,
                    canvasWidth = 104.dp,
                    canvasHeight = 36.dp,
                    isAodDimmed = false,
                    showDate = false,
                    showSeconds = false,
                    centered = true,
                    isMiniPreview = true
                )

                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = AmoledBlack,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Text(
                text = style.labelTr,
                color = if (selected) accent else Color(0xFFA0A0A8),
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
