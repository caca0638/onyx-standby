package com.standby.amoled.ui.standby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.CalendarToday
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.ClockStyle
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.AppStringsProvider
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.i18n.StandByStrings
import com.standby.amoled.media.NotificationBadgeItem
import com.standby.amoled.media.NotificationBadgesUiState
import com.standby.amoled.system.AlarmMonitor
import com.standby.amoled.system.BatteryState
import com.standby.amoled.system.NextAlarmState
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.ClockFonts
import com.standby.amoled.ui.theme.NightPaletteHelper
import com.standby.amoled.ui.theme.NightRedPrimary
import com.standby.amoled.ui.theme.NightRedSecondary
import com.standby.amoled.ui.theme.NightRedSurface
import com.standby.amoled.ui.theme.TextPrimary
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")
private val PhotoDepthShadow = Shadow(
    color = Color.Black.copy(alpha = 0.58f),
    offset = Offset(0f, 6f),
    blurRadius = 22f
)
private val PhotoSubtleShadow = Shadow(
    color = Color.Black.copy(alpha = 0.52f),
    offset = Offset(0f, 2f),
    blurRadius = 10f
)
private val TightDisplayPlatformStyle = PlatformTextStyle(includeFontPadding = false)
private val TightLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both
)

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
        ClockStyle.BOLD_DIGITAL -> StandBySculpturalDigitalBlock(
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

        ClockStyle.ANALOG -> WatchmakerAnalogClockBlock(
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

        ClockStyle.RETRO_FLIP -> SolariFlipClockBlock(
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

        ClockStyle.ULTRA_MINIMAL -> GalleryThinClockBlock(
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
            isMiniPreview = isMiniPreview,
            modifier = modifier
        )

        ClockStyle.HOLLOW_OUTLINE -> CleanHollowOutlineClockBlock(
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

        ClockStyle.SEVEN_SEGMENT -> PrecisionSevenSegmentClockBlock(
            now = now,
            use24Hour = use24Hour,
            palette = palette,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            isAodDimmed = isAodDimmed,
            showDate = showDate,
            showSeconds = showSeconds,
            centered = centered,
            isMiniPreview = isMiniPreview,
            modifier = modifier
        )
    }
}

private fun formatHourMinute(
    now: LocalDateTime,
    use24Hour: Boolean,
    strings: StandByStrings
): Triple<String, String, String?> {
    val hour = if (use24Hour) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val amPm = if (!use24Hour) (if (now.hour < 12) strings.amLabel else strings.pmLabel) else null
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
    val strings = LocalStrings.current
    val dateTextUpper = remember(now.toLocalDate(), strings.language) {
        val formatter = AppStringsProvider.fullDateFormatter(strings.language)
        now.format(formatter).uppercase(strings.language.locale)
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
            style = if (palette.hasPhotoBackground) TextStyle(shadow = PhotoSubtleShadow) else TextStyle.Default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 1. StandBy Dev — iPhone StandBy-inspired sculptural geometric display (Poppins Black)
 * with tight kerning and subtle static vertical depth gradient (zero GPU animation).
 */
@Composable
private fun StandBySculpturalDigitalBlock(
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
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val secStr = now.second.toString().padStart(2, '0')
    val scaledSize = digitSize * 0.96f

    val hourBrush = remember(palette.primaryText, palette.secondaryText, palette.isNight) {
        Brush.verticalGradient(
            colors = listOf(
                palette.primaryText,
                lerp(palette.primaryText, palette.secondaryText, if (palette.isNight) 0.16f else 0.24f)
            )
        )
    }
    val minuteBrush = remember(palette.primaryText, palette.accent, palette.isNight) {
        Brush.verticalGradient(
            colors = if (palette.isNight) {
                listOf(palette.primaryText, lerp(palette.primaryText, palette.secondaryText, 0.28f))
            } else {
                listOf(
                    lerp(palette.primaryText, palette.accent, 0.28f),
                    lerp(palette.primaryText, palette.accent, 0.68f)
                )
            }
        )
    }

    val hourStyle = remember(hourBrush, scaledSize, palette.hasPhotoBackground, isMiniPreview) {
        TextStyle(
            brush = hourBrush,
            fontSize = scaledSize,
            lineHeight = scaledSize * 0.92f,
            fontFamily = ClockFonts.DisplayHeavy,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.03).em,
            fontFeatureSettings = "tnum",
            shadow = if (palette.hasPhotoBackground && !isMiniPreview) PhotoDepthShadow else null,
            platformStyle = TightDisplayPlatformStyle,
            lineHeightStyle = TightLineHeightStyle
        )
    }
    val minuteStyle = remember(minuteBrush, scaledSize, palette.hasPhotoBackground, isMiniPreview) {
        TextStyle(
            brush = minuteBrush,
            fontSize = scaledSize,
            lineHeight = scaledSize * 0.92f,
            fontFamily = ClockFonts.DisplayHeavy,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.03).em,
            fontFeatureSettings = "tnum",
            shadow = if (palette.hasPhotoBackground && !isMiniPreview) PhotoDepthShadow else null,
            platformStyle = TightDisplayPlatformStyle,
            lineHeightStyle = TightLineHeightStyle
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Text(
                text = hourStr,
                style = hourStyle,
                maxLines = 1,
                softWrap = false
            )
            OpticalDotColon(
                digitSize = scaledSize,
                color = palette.accent,
                dotRatio = 0.068f,
                widthRatio = 0.22f
            )
            Text(
                text = minStr,
                style = minuteStyle,
                maxLines = 1,
                softWrap = false
            )
            if (!isMiniPreview) {
                SecondsAndAmPmColumn(
                    showSeconds = showSeconds,
                    secStr = secStr,
                    amPm = amPm,
                    palette = palette,
                    modifier = Modifier.align(Alignment.Bottom)
                )
            }
        }
    }
}

/**
 * 2. İsviçre Analog — Frameless Apple StandBy / Watchmaker AMOLED dial:
 * - No cheap outer wireframe ring; sits cleanly on pure #000000 black
 * - Full 1..12 bold geometric numerals (or 12/3/6/9 on compact split view) + 60 precision ticks
 * - Two-layer lume-filled rounded watchmaker hands (zero overlapping counterweight tails)
 * - Classic 3 o'clock mechanical date badge on full dials
 */
@Composable
private fun WatchmakerAnalogClockBlock(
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
    val showAllTwelve = !isMiniPreview && dialSize >= 180.dp
    val showCardinals = !isMiniPreview && dialSize >= 135.dp
    val showDateAt3 = !isMiniPreview && showDate && dialSize >= 195.dp
    val dayNumberText = remember(now.toLocalDate()) { now.dayOfMonth.toString() }

    val cardinalNumStyle = remember(palette.primaryText, dialSize) {
        TextStyle(
            color = palette.primaryText,
            fontSize = (dialSize.value * 0.092f).coerceIn(12f, 25f).sp,
            fontFamily = ClockFonts.DisplayHeavy,
            fontWeight = FontWeight.Black,
            fontFeatureSettings = "tnum",
            platformStyle = TightDisplayPlatformStyle
        )
    }
    val minorNumStyle = remember(palette.primaryText, dialSize) {
        TextStyle(
            color = palette.primaryText.copy(alpha = 0.62f),
            fontSize = (dialSize.value * 0.076f).coerceIn(10f, 20f).sp,
            fontFamily = ClockFonts.DisplayHeavy,
            fontWeight = FontWeight.Black,
            fontFeatureSettings = "tnum",
            platformStyle = TightDisplayPlatformStyle
        )
    }
    val dateBadgeStyle = remember(palette.accent, dialSize) {
        TextStyle(
            color = palette.accent,
            fontSize = (dialSize.value * 0.068f).coerceIn(10f, 16f).sp,
            fontFamily = ClockFonts.DisplayHeavy,
            fontWeight = FontWeight.Black,
            fontFeatureSettings = "tnum",
            platformStyle = TightDisplayPlatformStyle
        )
    }

    val measuredNumerals = remember(cardinalNumStyle, minorNumStyle, showAllTwelve, showCardinals) {
        if (!showCardinals) {
            emptyList()
        } else {
            (0 until 12).map { idx ->
                val label = if (idx == 0) "12" else idx.toString()
                val isCardinal = idx % 3 == 0
                if (isCardinal || showAllTwelve) {
                    textMeasurer.measure(label, if (isCardinal) cardinalNumStyle else minorNumStyle)
                } else {
                    null
                }
            }
        }
    }
    val measuredDay = remember(dayNumberText, dateBadgeStyle) {
        textMeasurer.measure(dayNumberText, dateBadgeStyle)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(dialSize)) {
            val radius = size.minDimension * 0.49f
            val center = Offset(size.width / 2f, size.height / 2f)
            val cosLut = ClockFaceGeometry.ANALOG_TICK_COS
            val sinLut = ClockFaceGeometry.ANALOG_TICK_SIN

            // Precision 60-minute perimeter track (no cheap wireframe ring)
            val step = if (isMiniPreview) 5 else 1
            var i = 0
            while (i < 60) {
                val c = cosLut[i]
                val s = sinLut[i]
                val isCardinal = i % 15 == 0
                val isHour = i % 5 == 0
                val inner = when {
                    isMiniPreview && isCardinal -> radius * 0.78f
                    isMiniPreview -> radius * 0.85f
                    isCardinal -> radius * 0.905f
                    isHour -> radius * 0.920f
                    else -> radius * 0.948f
                }
                val outer = radius * 0.985f
                val stroke = when {
                    isCardinal -> (radius * 0.028f).coerceAtLeast(1.8f)
                    isHour -> (radius * 0.018f).coerceAtLeast(1.3f)
                    else -> (radius * 0.009f).coerceAtLeast(0.8f)
                }
                val color = when {
                    isCardinal -> palette.accent
                    isHour -> palette.primaryText.copy(alpha = 0.78f)
                    else -> palette.secondaryText.copy(alpha = if (isAodDimmed) 0.24f else 0.40f)
                }
                drawLine(
                    color = color,
                    start = Offset(center.x + inner * c, center.y + inner * s),
                    end = Offset(center.x + outer * c, center.y + outer * s),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                i += step
            }

            // Full 1..12 bold geometric numerals (with Rolex-style 3 o'clock date badge on full dials)
            if (measuredNumerals.isNotEmpty()) {
                val numRadius = radius * 0.755f
                for (hIdx in 0 until 12) {
                    val c = ClockFaceGeometry.ANALOG_HOUR_COS[hIdx]
                    val s = ClockFaceGeometry.ANALOG_HOUR_SIN[hIdx]
                    if (hIdx == 3 && showDateAt3) {
                        val badgeCenter = Offset(center.x + numRadius * c, center.y + numRadius * s)
                        val padX = 7.dp.toPx()
                        val padY = 4.dp.toPx()
                        val boxW = (measuredDay.size.width + padX * 2f).coerceAtLeast(24.dp.toPx())
                        val boxH = measuredDay.size.height + padY * 2f
                        val topLeft = Offset(badgeCenter.x - boxW / 2f, badgeCenter.y - boxH / 2f)
                        drawRoundRect(
                            color = if (isAodDimmed) AmoledBlack else palette.cardBg,
                            topLeft = topLeft,
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        drawRoundRect(
                            color = palette.accent.copy(alpha = if (isAodDimmed) 0.40f else 0.55f),
                            topLeft = topLeft,
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            style = Stroke(width = 1.1.dp.toPx())
                        )
                        drawText(
                            measuredDay,
                            topLeft = Offset(
                                badgeCenter.x - measuredDay.size.width / 2f,
                                badgeCenter.y - measuredDay.size.height / 2f
                            )
                        )
                        continue
                    }

                    val layout = measuredNumerals[hIdx] ?: continue
                    drawText(
                        layout,
                        topLeft = Offset(
                            center.x + numRadius * c - layout.size.width / 2f,
                            center.y + numRadius * s - layout.size.height / 2f
                        )
                    )
                }
            }

            // Two-layer Apple Watch / StandBy Lume Hour Hand (zero messy tail overlap)
            val hourRad = (((now.hour % 12) + now.minute / 60.0) * 30.0 - 90.0) * (PI / 180.0)
            drawWatchmakerLumeHand(
                center = center,
                angleRad = hourRad,
                stemLength = radius * 0.16f,
                tipLength = radius * 0.48f,
                bodyWidth = (radius * 0.082f).coerceAtLeast(3.6f),
                stemWidth = (radius * 0.026f).coerceAtLeast(1.5f),
                outerColor = palette.primaryText,
                lumeColor = if (isAodDimmed) AmoledBlack else lerp(palette.primaryText, palette.accent, 0.20f),
                isMiniPreview = isMiniPreview
            )

            // Two-layer Apple Watch / StandBy Lume Minute Hand
            val minuteRad = ((now.minute + (if (showSeconds) now.second / 60.0 else 0.0)) * 6.0 - 90.0) * (PI / 180.0)
            drawWatchmakerLumeHand(
                center = center,
                angleRad = minuteRad,
                stemLength = radius * 0.16f,
                tipLength = radius * 0.72f,
                bodyWidth = (radius * 0.064f).coerceAtLeast(2.8f),
                stemWidth = (radius * 0.022f).coerceAtLeast(1.3f),
                outerColor = palette.accent,
                lumeColor = if (isAodDimmed) AmoledBlack else palette.primaryText,
                isMiniPreview = isMiniPreview
            )

            // Optional thin sweep second hand (only when seconds visibly active)
            if (showSeconds && !isMiniPreview) {
                val secRad = (now.second * 6.0 - 90.0) * (PI / 180.0)
                val sc = cos(secRad).toFloat()
                val ss = sin(secRad).toFloat()
                drawLine(
                    color = palette.accent,
                    start = Offset(center.x - radius * 0.12f * sc, center.y - radius * 0.12f * ss),
                    end = Offset(center.x + radius * 0.84f * sc, center.y + radius * 0.84f * ss),
                    strokeWidth = (radius * 0.012f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
            }

            // Crisp layered center pivot jewel
            drawCircle(color = palette.primaryText, radius = (radius * 0.056f).coerceAtLeast(3.0f), center = center)
            drawCircle(color = palette.accent, radius = (radius * 0.032f).coerceAtLeast(1.8f), center = center)
            drawCircle(color = AmoledBlack, radius = (radius * 0.015f).coerceAtLeast(1.0f), center = center)
        }

        if (showDate && !showDateAt3 && !isMiniPreview) {
            Spacer(modifier = Modifier.height(10.dp))
            ClockDateHeader(now = now, palette = palette, centered = centered)
        }
    }
}

private fun DrawScope.drawWatchmakerLumeHand(
    center: Offset,
    angleRad: Double,
    stemLength: Float,
    tipLength: Float,
    bodyWidth: Float,
    stemWidth: Float,
    outerColor: Color,
    lumeColor: Color,
    isMiniPreview: Boolean
) {
    val c = cos(angleRad).toFloat()
    val s = sin(angleRad).toFloat()
    val stemEnd = Offset(center.x + stemLength * c, center.y + stemLength * s)
    val tipEnd = Offset(center.x + tipLength * c, center.y + tipLength * s)

    // Sleek narrow neck from hub to capsule body
    drawLine(
        color = outerColor,
        start = center,
        end = stemEnd,
        strokeWidth = stemWidth,
        cap = StrokeCap.Round
    )
    // Rounded watchmaker outer capsule
    drawLine(
        color = outerColor,
        start = stemEnd,
        end = tipEnd,
        strokeWidth = bodyWidth,
        cap = StrokeCap.Round
    )
    // Inner luminous pill inset (gives signature Apple Watch / StandBy two-layer look)
    if (!isMiniPreview) {
        val lumeStart = Offset(
            center.x + (stemLength + bodyWidth * 0.35f) * c,
            center.y + (stemLength + bodyWidth * 0.35f) * s
        )
        val lumeEnd = Offset(
            center.x + (tipLength - bodyWidth * 0.32f) * c,
            center.y + (tipLength - bodyWidth * 0.32f) * s
        )
        drawLine(
            color = lumeColor,
            start = lumeStart,
            end = lumeEnd,
            strokeWidth = bodyWidth * 0.44f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * 3. Mekanik Flip — Authentic Solari Udine / Twemco tall split-flap display using BebasNeue.
 * Tightly proportioned tall tiles, dark recessed edge hinges, and crisp pure-black split shadow gap.
 */
@Composable
private fun SolariFlipClockBlock(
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
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val secStr = now.second.toString().padStart(2, '0')
    val tileDigitSize = digitSize * (if (isMiniPreview) 1.02f else 0.94f)
    val topTileColor = if (isAodDimmed) AmoledBlack else palette.cardBg
    val bottomTileColor = if (isAodDimmed) AmoledBlack else lerp(palette.cardBg, AmoledBlack, 0.36f)
    val tileBorderColor = if (isAodDimmed) palette.cardBorder else Color(0xFF282832)
    val hingeColor = if (isAodDimmed) palette.cardBorder else Color(0xFF343440)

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
            horizontalArrangement = Arrangement.spacedBy(if (isMiniPreview) 5.dp else 12.dp)
        ) {
            SolariFlipTile(
                value = hourStr,
                digitSize = tileDigitSize,
                textColor = palette.primaryText,
                topColor = topTileColor,
                bottomColor = bottomTileColor,
                borderColor = tileBorderColor,
                hingeColor = hingeColor,
                badge = if (isMiniPreview) null else amPm,
                badgeColor = palette.accent,
                isMiniPreview = isMiniPreview
            )

            SolariFlipTile(
                value = minStr,
                digitSize = tileDigitSize,
                textColor = if (palette.isNight) palette.primaryText else lerp(palette.primaryText, palette.accent, 0.16f),
                topColor = topTileColor,
                bottomColor = bottomTileColor,
                borderColor = tileBorderColor,
                hingeColor = hingeColor,
                badge = if (!isMiniPreview && showSeconds) secStr else null,
                badgeColor = palette.accent,
                isMiniPreview = isMiniPreview
            )
        }
    }
}

@Composable
private fun SolariFlipTile(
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
    // BebasNeue is condensed tall -> authentic narrow Solari split-flap tile proportions
    val minTileWidth = if (isMiniPreview) {
        (renderedDigitDp * 1.05f).coerceAtLeast(30.dp)
    } else {
        (renderedDigitDp * 1.06f).coerceAtLeast(88.dp)
    }
    val corner = if (isMiniPreview) 8.dp else 20.dp

    val flipTextStyle = remember(digitSize, textColor) {
        TextStyle(
            color = textColor,
            fontSize = digitSize,
            lineHeight = digitSize * 0.94f,
            fontFamily = ClockFonts.DisplayPoster,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.03.em,
            fontFeatureSettings = "tnum",
            platformStyle = TightDisplayPlatformStyle,
            lineHeightStyle = TightLineHeightStyle
        )
    }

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
                    if (bottomColor != topColor) {
                        drawRect(
                            color = bottomColor,
                            topLeft = Offset(0f, midY),
                            size = Size(size.width, size.height - midY)
                        )
                    }
                    drawContent()
                    // Clean pure-black mechanical split shadow gap (no colored line cutting through digits)
                    val seamHeight = (if (isMiniPreview) 1.8.dp else 3.4.dp).toPx()
                    drawLine(
                        color = AmoledBlack,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = seamHeight
                    )
                    // Subtle recessed dark hinge pins flush with outer edges
                    val hingeW = (if (isMiniPreview) 1.8.dp else 3.6.dp).toPx()
                    val hingeH = (if (isMiniPreview) 7.dp else 16.dp).toPx()
                    drawRect(
                        color = hingeColor,
                        topLeft = Offset(0f, midY - hingeH / 2f),
                        size = Size(hingeW, hingeH)
                    )
                    drawRect(
                        color = hingeColor,
                        topLeft = Offset(size.width - hingeW, midY - hingeH / 2f),
                        size = Size(hingeW, hingeH)
                    )
                }
                .padding(
                    horizontal = if (isMiniPreview) 7.dp else 20.dp,
                    vertical = if (isMiniPreview) 5.dp else 14.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                style = flipTextStyle,
                maxLines = 1,
                softWrap = false
            )

            if (badge != null) {
                Text(
                    text = badge,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    style = TabularStyle,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }
}

/**
 * 4. Galeri İnce — Geometric ultra-thin display (Poppins ExtraLight) with circular letterforms.
 */
@Composable
private fun GalleryThinClockBlock(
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
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val secStr = now.second.toString().padStart(2, '0')
    val scaledSize = digitSize * 0.98f

    val thinStyle = remember(scaledSize, palette.primaryText, palette.hasPhotoBackground, isMiniPreview) {
        TextStyle(
            color = palette.primaryText,
            fontSize = scaledSize,
            lineHeight = scaledSize * 0.94f,
            fontFamily = ClockFonts.DisplayThin,
            fontWeight = FontWeight.ExtraLight,
            letterSpacing = (-0.02).em,
            fontFeatureSettings = "tnum",
            shadow = if (palette.hasPhotoBackground && !isMiniPreview) PhotoDepthShadow else null,
            platformStyle = TightDisplayPlatformStyle,
            lineHeightStyle = TightLineHeightStyle
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate && !isMiniPreview) {
            ClockDateHeader(now = now, palette = palette, centered = centered, minimal = true)
            Spacer(modifier = Modifier.height(6.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Text(
                text = hourStr,
                style = thinStyle,
                maxLines = 1,
                softWrap = false
            )
            OpticalDotColon(
                digitSize = scaledSize,
                color = palette.accent.copy(alpha = 0.85f),
                dotRatio = 0.032f,
                widthRatio = 0.22f
            )
            Text(
                text = minStr,
                style = thinStyle.copy(color = palette.primaryText.copy(alpha = 0.90f)),
                maxLines = 1,
                softWrap = false
            )
            if (!isMiniPreview) {
                SecondsAndAmPmColumn(
                    showSeconds = showSeconds,
                    secStr = secStr,
                    amPm = amPm,
                    palette = palette,
                    thin = true,
                    modifier = Modifier.align(Alignment.Bottom)
                )
            }
        }
    }
}

/**
 * 5. Dot-Matrix — Nothing OS proportional LED dot matrix (3-col '1', balanced '9', tight pitch).
 * Dormant matrix dots shut off (#000000) in AOD dimmed mode.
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
    isMiniPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val secStr = now.second.toString().padStart(2, '0')
    val h1 = hourStr[0] - '0'
    val h2 = hourStr[1] - '0'
    val m1 = minStr[0] - '0'
    val m2 = minStr[1] - '0'
    val minuteDotColor = remember(palette.primaryText, palette.accent, palette.isNight) {
        if (palette.isNight) palette.primaryText else lerp(palette.primaryText, palette.accent, 0.26f)
    }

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
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Canvas(
                modifier = Modifier.size(width = canvasWidth, height = canvasHeight)
            ) {
                val totalCols = ClockFaceGeometry.dotMatrixTotalCols(h1, h2, m1, m2)
                val rows = ClockFaceGeometry.DOT_MATRIX_ROWS.toFloat()
                val cell = minOf(size.width / totalCols, size.height / rows)
                val gridW = cell * totalCols
                val gridH = cell * rows
                val originX = if (centered) (size.width - gridW) / 2f else 0f
                val originY = (size.height - gridH) / 2f
                val dotRadius = cell * 0.405f
                val inactiveColor = palette.secondaryText.copy(alpha = 0.06f)

                fun drawDigit(digit: Int, startCol: Float, activeColor: Color): Float {
                    val cols = ClockFaceGeometry.dotMatrixColsForDigit(digit)
                    for (r in 0 until ClockFaceGeometry.DOT_MATRIX_ROWS) {
                        val cy = originY + (r + 0.5f) * cell
                        for (c in 0 until cols) {
                            val active = ClockFaceGeometry.isDotActive(digit, r, c)
                            if (!active && (isAodDimmed || isMiniPreview)) continue
                            val cx = originX + (startCol + c + 0.5f) * cell
                            drawCircle(
                                color = if (active) activeColor else inactiveColor,
                                radius = if (active) dotRadius else dotRadius * 0.68f,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                    return startCol + cols
                }

                var colCursor = drawDigit(h1, 0f, palette.primaryText) + 1.2f
                colCursor = drawDigit(h2, colCursor, palette.primaryText)

                // Crisp LED colon centered in 2.4-col gap
                val colonX = originX + (colCursor + 1.2f) * cell
                drawCircle(
                    color = palette.accent,
                    radius = dotRadius * 1.02f,
                    center = Offset(colonX, originY + 2.35f * cell)
                )
                drawCircle(
                    color = palette.accent,
                    radius = dotRadius * 1.02f,
                    center = Offset(colonX, originY + 4.65f * cell)
                )

                colCursor += 2.4f
                colCursor = drawDigit(m1, colCursor, minuteDotColor) + 1.2f
                drawDigit(m2, colCursor, minuteDotColor)
            }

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
 * 6. Neon Kontur — Pure-#000000 hollow vector outline clock using static BebasNeue TTF.
 * Because BebasNeue is a static single-contour font (not variable), Stroke renders with
 * ZERO internal self-intersection artifacts inside '9', '6', '8', '4', or '0'.
 */
@Composable
private fun CleanHollowOutlineClockBlock(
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
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val secStr = now.second.toString().padStart(2, '0')
    // BebasNeue is tall condensed -> scale up cleanly for dramatic architectural presence
    val posterSize = digitSize * (if (isMiniPreview) 1.22f else 1.26f)
    val density = LocalDensity.current
    val strokeWidthPx = remember(posterSize, density, isMiniPreview) {
        with(density) {
            val digitDp = posterSize.toDp().value
            val dpStroke = if (isMiniPreview) {
                (digitDp * 0.036f).coerceIn(1.0f, 1.5f)
            } else {
                (digitDp * 0.018f).coerceIn(2.0f, 3.8f)
            }
            dpStroke.dp.toPx()
        }
    }
    val outlineStyle = remember(strokeWidthPx, posterSize) {
        TextStyle(
            fontSize = posterSize,
            lineHeight = posterSize * 0.90f,
            fontFamily = ClockFonts.DisplayPoster,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.03.em,
            fontFeatureSettings = "tnum",
            platformStyle = TightDisplayPlatformStyle,
            lineHeightStyle = TightLineHeightStyle,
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Text(
                text = hourStr,
                color = palette.primaryText,
                style = outlineStyle,
                maxLines = 1,
                softWrap = false
            )
            HollowRingColon(
                digitSize = posterSize * 0.84f,
                color = palette.accent,
                strokeWidthPx = strokeWidthPx * 0.92f
            )
            Text(
                text = minStr,
                color = palette.accent,
                style = outlineStyle,
                maxLines = 1,
                softWrap = false
            )
            if (!isMiniPreview) {
                SecondsAndAmPmColumn(
                    showSeconds = showSeconds,
                    secStr = secStr,
                    amPm = amPm,
                    palette = palette,
                    modifier = Modifier.align(Alignment.Bottom)
                )
            }
        }
    }
}

/**
 * 7. Yörünge — Large astronomical orbital dial with 12 constellation ticks,
 * concentric hour/minute arcs + planet nodes, and Poppins-Black centered readout with optical colon.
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
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val angles = ClockFaceGeometry.orbitalAngles(
        hour24 = now.hour,
        minute = now.minute,
        second = now.second,
        use24Hour = use24Hour,
        showSeconds = showSeconds && !isMiniPreview
    )
    val compactDate = remember(now.toLocalDate(), strings.language) {
        val formatter = AppStringsProvider.compactDateFormatter(strings.language)
        now.format(formatter).uppercase(strings.language.locale)
    }
    val readoutSize = (dialSize.value * (if (isMiniPreview) 0.19f else 0.175f)).coerceIn(10f, 54f).sp
    val readoutStyle = remember(readoutSize, palette.primaryText) {
        TextStyle(
            color = palette.primaryText,
            fontSize = readoutSize,
            lineHeight = readoutSize * 0.94f,
            fontFamily = ClockFonts.DisplayHeavy,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.02).em,
            fontFeatureSettings = "tnum",
            platformStyle = TightDisplayPlatformStyle,
            lineHeightStyle = TightLineHeightStyle
        )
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
                val innerR = size.minDimension * 0.365f
                val outerStroke = (size.minDimension * 0.020f).coerceAtLeast(1.8f)
                val innerStroke = (size.minDimension * 0.015f).coerceAtLeast(1.4f)

                // 12 subtle orbital constellation ticks outside outer track
                if (!isMiniPreview) {
                    val tickR = size.minDimension * 0.488f
                    for (idx in 0 until 12) {
                        val c = ClockFaceGeometry.ANALOG_HOUR_COS[idx]
                        val s = ClockFaceGeometry.ANALOG_HOUR_SIN[idx]
                        drawCircle(
                            color = if (idx % 3 == 0) palette.accent.copy(alpha = 0.55f) else palette.cardBorder,
                            radius = if (idx % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                            center = Offset(center.x + tickR * c, center.y + tickR * s)
                        )
                    }
                }

                // Outer minute orbit track & progress arc
                drawCircle(
                    color = palette.cardBorder.copy(alpha = 0.65f),
                    radius = outerR,
                    center = center,
                    style = Stroke(width = outerStroke * 0.55f)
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
                    color = palette.cardBorder.copy(alpha = 0.5f),
                    radius = innerR,
                    center = center,
                    style = Stroke(width = innerStroke * 0.55f)
                )
                drawArc(
                    color = palette.primaryText.copy(alpha = 0.82f),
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
                        color = palette.primaryText,
                        radius = (outerStroke * 0.65f).coerceAtLeast(1.8f),
                        center = Offset(
                            center.x + (secR * cos(secRad)).toFloat(),
                            center.y + (secR * sin(secRad)).toFloat()
                        )
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = hourStr, style = readoutStyle, maxLines = 1, softWrap = false)
                    OpticalDotColon(
                        digitSize = readoutSize,
                        color = palette.accent,
                        dotRatio = 0.068f,
                        widthRatio = 0.22f
                    )
                    Text(text = minStr, style = readoutStyle, maxLines = 1, softWrap = false)
                }
                if (!isMiniPreview) {
                    if (amPm != null) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = amPm,
                            color = palette.accent,
                            fontSize = (dialSize.value * 0.052f).coerceIn(10f, 13f).sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (showDate) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = compactDate,
                            color = palette.accent,
                            fontSize = (dialSize.value * 0.050f).coerceIn(10f, 13f).sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.6.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 8. Retro VFD — Mathematically exact 45-degree mitred hexagonal 7-segment display
 * with affine forward slant preserving perfectly parallel bevel gaps at every corner.
 */
@Composable
private fun PrecisionSevenSegmentClockBlock(
    now: LocalDateTime,
    use24Hour: Boolean,
    palette: StandByPalette,
    canvasWidth: Dp,
    canvasHeight: Dp,
    isAodDimmed: Boolean,
    showDate: Boolean,
    showSeconds: Boolean,
    centered: Boolean,
    isMiniPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val (hourStr, minStr, amPm) = formatHourMinute(now, use24Hour, strings)
    val secStr = now.second.toString().padStart(2, '0')
    val h1 = hourStr[0] - '0'
    val h2 = hourStr[1] - '0'
    val m1 = minStr[0] - '0'
    val m2 = minStr[1] - '0'
    val segmentPath = remember { Path() }
    val minuteColor = remember(palette.primaryText, palette.accent, palette.isNight) {
        if (palette.isNight) palette.primaryText else lerp(palette.primaryText, palette.accent, 0.26f)
    }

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
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Canvas(
                modifier = Modifier.size(width = canvasWidth, height = canvasHeight)
            ) {
                val slantRatio = 0.11f // Clean ~6.3-degree forward italic slant
                val aspectHOverW = 1.68f
                val totalUnits = 4f + 0.24f * 2f + 0.54f + slantRatio * aspectHOverW
                val digitW = minOf(size.width / totalUnits, size.height / aspectHOverW)
                val digitH = digitW * aspectHOverW
                val slantOffset = digitH * slantRatio
                val totalDrawnW = digitW * (4f + 0.48f + 0.54f) + slantOffset
                val originX = if (centered) (size.width - totalDrawnW) / 2f else 0f
                val originY = (size.height - digitH) / 2f
                val thickness = digitW * 0.175f
                val halfT = thickness / 2f
                // Exact 45-degree mitre gap: horizontal and vertical bevel edges are strictly parallel
                val gap = thickness * 0.20f
                val ghostColor = palette.secondaryText.copy(alpha = 0.055f)

                // Pure affine horizontal shear preserves parallelism of all 45-degree mitred bevels
                fun sx(x: Float, y: Float): Float {
                    return x + ((originY + digitH - y) / digitH) * slantOffset
                }

                fun drawHorizontalSeg(leftCornerX: Float, rightCornerX: Float, centerY: Float, color: Color) {
                    val xStart = leftCornerX + gap
                    val xEnd = rightCornerX - gap
                    segmentPath.reset()
                    segmentPath.moveTo(sx(xStart, centerY), centerY)
                    segmentPath.lineTo(sx(xStart + halfT, centerY - halfT), centerY - halfT)
                    segmentPath.lineTo(sx(xEnd - halfT, centerY - halfT), centerY - halfT)
                    segmentPath.lineTo(sx(xEnd, centerY), centerY)
                    segmentPath.lineTo(sx(xEnd - halfT, centerY + halfT), centerY + halfT)
                    segmentPath.lineTo(sx(xStart + halfT, centerY + halfT), centerY + halfT)
                    segmentPath.close()
                    drawPath(segmentPath, color = color)
                }

                fun drawVerticalSeg(centerX: Float, topCornerY: Float, bottomCornerY: Float, color: Color) {
                    val yStart = topCornerY + gap
                    val yEnd = bottomCornerY - gap
                    segmentPath.reset()
                    segmentPath.moveTo(sx(centerX, yStart), yStart)
                    segmentPath.lineTo(sx(centerX + halfT, yStart + halfT), yStart + halfT)
                    segmentPath.lineTo(sx(centerX + halfT, yEnd - halfT), yEnd - halfT)
                    segmentPath.lineTo(sx(centerX, yEnd), yEnd)
                    segmentPath.lineTo(sx(centerX - halfT, yEnd - halfT), yEnd - halfT)
                    segmentPath.lineTo(sx(centerX - halfT, yStart + halfT), yStart + halfT)
                    segmentPath.close()
                    drawPath(segmentPath, color = color)
                }

                fun drawSevenSegDigit(digit: Int, x0: Float, activeColor: Color) {
                    val mask = ClockFaceGeometry.sevenSegmentMaskForDigit(digit)
                    val xLeft = x0 + halfT
                    val xRight = x0 + digitW - halfT
                    val yTop = originY + halfT
                    val yMid = originY + digitH / 2f
                    val yBot = originY + digitH - halfT

                    fun segColor(bit: Int): Color? {
                        return if ((mask and bit) != 0) {
                            activeColor
                        } else if (isAodDimmed || isMiniPreview) {
                            null
                        } else {
                            ghostColor
                        }
                    }

                    segColor(ClockFaceGeometry.SEG_A)?.let { drawHorizontalSeg(xLeft, xRight, yTop, it) }
                    segColor(ClockFaceGeometry.SEG_G)?.let { drawHorizontalSeg(xLeft, xRight, yMid, it) }
                    segColor(ClockFaceGeometry.SEG_D)?.let { drawHorizontalSeg(xLeft, xRight, yBot, it) }
                    segColor(ClockFaceGeometry.SEG_F)?.let { drawVerticalSeg(xLeft, yTop, yMid, it) }
                    segColor(ClockFaceGeometry.SEG_B)?.let { drawVerticalSeg(xRight, yTop, yMid, it) }
                    segColor(ClockFaceGeometry.SEG_E)?.let { drawVerticalSeg(xLeft, yMid, yBot, it) }
                    segColor(ClockFaceGeometry.SEG_C)?.let { drawVerticalSeg(xRight, yMid, yBot, it) }
                }

                val xH1 = originX
                val xH2 = xH1 + digitW * 1.24f
                val colonCenterX = xH2 + digitW * 1.27f
                val xM1 = xH2 + digitW * 1.54f
                val xM2 = xM1 + digitW * 1.24f

                drawSevenSegDigit(h1, xH1, palette.primaryText)
                drawSevenSegDigit(h2, xH2, palette.primaryText)

                // Slanted geometric VFD colon dots
                val colonDotR = thickness * 0.52f
                val yC1 = originY + digitH * 0.34f
                val yC2 = originY + digitH * 0.66f
                drawCircle(color = palette.accent, radius = colonDotR, center = Offset(sx(colonCenterX, yC1), yC1))
                drawCircle(color = palette.accent, radius = colonDotR, center = Offset(sx(colonCenterX, yC2), yC2))

                drawSevenSegDigit(m1, xM1, minuteColor)
                drawSevenSegDigit(m2, xM2, minuteColor)
            }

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

@Composable
private fun OpticalDotColon(
    digitSize: TextUnit,
    color: Color,
    dotRatio: Float,
    widthRatio: Float = 0.24f,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val boxWidth = (renderedDigitDp * widthRatio).coerceAtLeast(6.dp)
    val boxHeight = renderedDigitDp * 0.90f

    Canvas(modifier = modifier.size(width = boxWidth, height = boxHeight)) {
        val dotRadius = (size.height * dotRatio).coerceAtLeast(1.3f)
        val centerX = size.width * 0.5f
        val opticalCenterY = size.height * 0.50f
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
    val boxWidth = (renderedDigitDp * 0.25f).coerceAtLeast(8.dp)
    val boxHeight = renderedDigitDp * 0.90f

    Canvas(modifier = modifier.size(width = boxWidth, height = boxHeight)) {
        val ringRadius = (size.height * 0.062f).coerceAtLeast(2.0f)
        val ringStroke = Stroke(width = strokeWidthPx.coerceAtLeast(1.3f))
        val centerX = size.width * 0.5f
        val opticalCenterY = size.height * 0.50f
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
    thin: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!showSeconds && amPm == null) return
    Column(
        modifier = modifier.padding(start = 8.dp, bottom = 10.dp),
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
                style = TabularStyle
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
    clockColor: Color = TextPrimary,
    nightTint: Color? = NightRedPrimary,
    isNight: Boolean,
    use24Hour: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPalette = remember(accent, clockColor, isNight, nightTint) {
        if (isNight && nightTint != null) {
            val sec = NightPaletteHelper.secondaryFrom(nightTint)
            StandByPalette(
                primaryText = nightTint,
                secondaryText = sec,
                accent = nightTint,
                cardBg = NightPaletteHelper.surfaceFrom(nightTint),
                cardBorder = sec.copy(alpha = 0.35f),
                chargingColor = nightTint,
                isNight = true,
                nightTint = nightTint
            )
        } else if (isNight) {
            StandByPalette(
                primaryText = NightPaletteHelper.dimOwnColor(clockColor),
                secondaryText = Color(0xFF6B707A),
                accent = NightPaletteHelper.dimOwnColor(accent),
                cardBg = Color(0xFF0A0A0D),
                cardBorder = Color(0xFF1E1E26),
                chargingColor = NightPaletteHelper.dimOwnColor(Color(0xFF30D158)),
                isNight = true,
                nightTint = null
            )
        } else {
            StandByPalette(
                primaryText = clockColor,
                secondaryText = Color(0xFF8E8E93),
                accent = accent,
                cardBg = Color(0xFF141419),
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
                    digitSize = 25.sp,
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

            val strings = LocalStrings.current
            Text(
                text = strings.clockStyleLabel(style),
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
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val triggerMs = alarm.triggerTimeMs ?: return
    var cachedTime by remember { mutableStateOf(clockState.value) }
    val now = if (isActive) {
        clockState.value.also { cachedTime = it }
    } else {
        cachedTime
    }
    val currentMinuteKey = now.minute + now.hour * 60 + now.dayOfYear * 1440
    val formatted = remember(triggerMs, alarm.isCalendarReminder, use24Hour, currentMinuteKey, strings.language) {
        val nowMs = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val base = AlarmMonitor.formatAlarmLabel(
            triggerTimeMs = triggerMs,
            nowMs = nowMs,
            use24Hour = use24Hour,
            locale = strings.language.locale
        )
        val countdown = AlarmMonitor.formatAlarmCountdown(
            triggerTimeMs = triggerMs,
            nowMs = nowMs,
            isCalendarReminder = alarm.isCalendarReminder,
            hourUnit = strings.timeHourSuffix,
            minUnit = strings.timeMinSuffix
        )
        if (countdown != null) "$base · $countdown" else base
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
            NextAlarmIcon(
                alarm = alarm,
                tint = palette.accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = formatted,
                color = palette.primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Whisper-minimal frameless status strip for GiantClockPage so the clock commands the entire screen
 * (true iPhone StandBy aesthetic — zero heavy borders competing with the clock).
 */
@Composable
fun WhisperMinimalStatusStrip(
    clockState: State<LocalDateTime>,
    battery: BatteryState,
    alarm: NextAlarmState,
    use24Hour: Boolean,
    palette: StandByPalette,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var cachedTime by remember { mutableStateOf(clockState.value) }
    val now = if (isActive) {
        clockState.value.also { cachedTime = it }
    } else {
        cachedTime
    }
    val dateUpper = remember(now.toLocalDate(), strings.language) {
        val formatter = AppStringsProvider.fullDateFormatter(strings.language)
        now.format(formatter).uppercase(strings.language.locale)
    }
    val triggerMs = alarm.triggerTimeMs
    val currentMinuteKey = now.minute + now.hour * 60 + now.dayOfYear * 1440
    val alarmText = remember(triggerMs, alarm.isCalendarReminder, use24Hour, currentMinuteKey, strings.language) {
        triggerMs?.let {
            val nowMs = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val base = AlarmMonitor.formatAlarmLabel(it, nowMs, use24Hour, locale = strings.language.locale)
            val countdown = AlarmMonitor.formatAlarmCountdown(
                triggerTimeMs = it,
                nowMs = nowMs,
                isCalendarReminder = alarm.isCalendarReminder,
                hourUnit = strings.timeHourSuffix,
                minUnit = strings.timeMinSuffix
            )
            if (countdown != null) "$base · $countdown" else base
        }
    }
    val batteryColor = when {
        palette.isNight -> palette.secondaryText
        battery.isChargePaused -> Color(0xFFFFB340)
        battery.isCharging -> palette.chargingColor.copy(alpha = 0.88f)
        battery.levelPercent <= 20 -> Color(0xFFFF453A)
        else -> palette.secondaryText
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dateUpper,
            color = palette.secondaryText.copy(alpha = 0.86f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.8.sp,
            style = if (palette.hasPhotoBackground) TextStyle(shadow = PhotoSubtleShadow) else TextStyle.Default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        Text(
            text = "•",
            color = palette.secondaryText.copy(alpha = 0.42f),
            fontSize = 11.sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (battery.isCharging) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(batteryColor)
                )
            }
            Text(
                text = strings.formatPercent(battery.levelPercent),
                color = batteryColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TabularStyle
            )
        }

        if (alarmText != null) {
            Text(
                text = "•",
                color = palette.secondaryText.copy(alpha = 0.42f),
                fontSize = 11.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NextAlarmIcon(
                    alarm = alarm,
                    tint = palette.accent.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = alarmText,
                    color = palette.secondaryText.copy(alpha = 0.90f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularStyle
                )
            }
        }
    }
}

@Composable
private fun NextAlarmIcon(alarm: NextAlarmState, tint: Color, modifier: Modifier) {
    val strings = LocalStrings.current
    val isCalendar = alarm.isCalendarReminder
    Icon(
        imageVector = if (isCalendar) Icons.Rounded.CalendarToday else Icons.Rounded.Alarm,
        contentDescription = if (isCalendar) strings.calendarReminderDesc else strings.nextAlarmDesc,
        tint = tint,
        modifier = modifier
    )
}

/**
 * Calm, borderless eye-comfort AMOLED notification icons with generous invisible touch targets.
 * Tapping an icon opens the calm NotificationQuickSheet without adding visual clutter to the clock.
 */
@Composable
fun NotificationBadgesRow(
    badges: NotificationBadgesUiState,
    palette: StandByPalette,
    onBadgeClick: ((NotificationBadgeItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (badges.items.isEmpty()) return

    val mutedAccent = remember(palette.accent) { palette.accent.copy(alpha = 0.80f) }
    val iconTintFilter = remember(mutedAccent) { ColorFilter.tint(mutedAccent) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        badges.items.forEach { item ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (onBadgeClick != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onBadgeClick(item) }
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (item.icon != null) {
                    Image(
                        bitmap = item.icon,
                        contentDescription = item.appName,
                        colorFilter = iconTintFilter,
                        modifier = Modifier.size(19.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = item.appName,
                        tint = mutedAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (item.count > 1) {
                    Text(
                        text = item.count.toString(),
                        color = palette.secondaryText.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularStyle
                    )
                }
            }
        }

        if (badges.overflowCount > 0) {
            Text(
                text = "+${badges.overflowCount}",
                color = palette.secondaryText.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                style = TabularStyle,
                modifier = Modifier.padding(start = 2.dp)
            )
        }
    }
}
