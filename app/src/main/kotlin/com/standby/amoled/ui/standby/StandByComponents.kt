package com.standby.amoled.ui.standby

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.AppStringsProvider
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.media.MediaPlaybackUiState
import com.standby.amoled.system.BatteryMonitor
import com.standby.amoled.system.BatteryState
import com.standby.amoled.system.ChargeSource
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.ChargingGreen
import com.standby.amoled.ui.theme.ClockFonts
import com.standby.amoled.ui.theme.NightPaletteHelper
import com.standby.amoled.ui.theme.NightRedPrimary
import com.standby.amoled.ui.theme.NightRedSecondary
import com.standby.amoled.ui.theme.NightRedSurface
import com.standby.amoled.ui.theme.PhotoHarmony
import com.standby.amoled.ui.theme.SurfaceCard
import com.standby.amoled.ui.theme.SurfaceCardBorder
import com.standby.amoled.ui.theme.TextPrimary
import com.standby.amoled.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.util.Locale

@Immutable
data class StandByPalette(
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val chargingColor: Color,
    val isNight: Boolean,
    val nightTint: Color? = null,
    val screenBg: Color = AmoledBlack,
    val hasPhotoBackground: Boolean = false
)

private val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")
private val PhotoCompactShadow = Shadow(
    color = Color.Black.copy(alpha = 0.55f),
    offset = Offset(0f, 3f),
    blurRadius = 14f
)
private val PaletteWakeAnimSpec = tween<Color>(durationMillis = 550, easing = FastOutSlowInEasing)
private val PaletteDimAnimSpec = tween<Color>(durationMillis = 2200, easing = FastOutSlowInEasing)

@Composable
fun rememberStandByPalette(
    settings: StandBySettings,
    isAodDimmed: Boolean = false,
    accentOverride: Color? = null,
    clockColorOverride: Color? = null,
    backgroundColorOverride: Color? = null,
    nightTintOverride: Color? = null,
    photoHarmony: PhotoHarmony? = null,
    isPhotoActive: Boolean = false,
    isNightActive: Boolean = settings.nightMode
): StandByPalette {
    val isNight = isNightActive
    val effectivePhotoActive = isPhotoActive && !isAodDimmed
    val useAdaptivePhotoColor = isPhotoActive && settings.photoAutoColor && photoHarmony != null
    val activeNightTint = if (isNight) (nightTintOverride ?: settings.resolvedNightTintColor) else null
    val colorAnimSpec = if (isAodDimmed) PaletteDimAnimSpec else PaletteWakeAnimSpec

    val ownPrimary = when {
        clockColorOverride != null -> clockColorOverride
        useAdaptivePhotoColor -> photoHarmony.clockColor
        else -> settings.resolvedClockTextColor
    }
    val ownAccent = when {
        accentOverride != null -> accentOverride
        useAdaptivePhotoColor -> photoHarmony.accentColor
        else -> settings.resolvedAccentColor
    }

    val basePrimary = when {
        isNight && activeNightTint != null -> activeNightTint
        isNight -> NightPaletteHelper.dimOwnColor(ownPrimary)
        else -> ownPrimary
    }
    val baseSecondary = when {
        isNight && activeNightTint != null -> NightPaletteHelper.secondaryFrom(activeNightTint)
        isNight -> NightPaletteHelper.dimOwnColor(if (effectivePhotoActive) Color(0xFFD0D5DF) else TextSecondary)
        effectivePhotoActive -> Color(0xFFD0D5DF)
        else -> TextSecondary
    }
    val baseAccent = when {
        isNight && activeNightTint != null -> activeNightTint
        isNight -> NightPaletteHelper.dimOwnColor(ownAccent)
        else -> ownAccent
    }
    val baseCardBg = when {
        isAodDimmed -> AmoledBlack
        isNight && activeNightTint != null -> if (effectivePhotoActive) {
            NightPaletteHelper.surfaceFrom(activeNightTint).copy(alpha = 0.72f)
        } else {
            NightPaletteHelper.surfaceFrom(activeNightTint)
        }
        isNight -> if (effectivePhotoActive) Color(0xB0070709) else Color(0xFF070709)
        effectivePhotoActive -> Color(0xA608090C) // Frosted obsidian glass over photo depth
        else -> SurfaceCard
    }
    val baseCardBorder = when {
        isNight && activeNightTint != null -> NightPaletteHelper.secondaryFrom(activeNightTint).copy(
            alpha = when {
                isAodDimmed -> 0.18f
                effectivePhotoActive -> 0.34f
                else -> 0.35f
            }
        )
        isAodDimmed -> Color(0xFF1A1A20)
        isNight -> if (effectivePhotoActive) Color.White.copy(alpha = 0.12f) else SurfaceCardBorder.copy(alpha = 0.7f)
        effectivePhotoActive -> Color.White.copy(alpha = 0.14f)
        else -> SurfaceCardBorder
    }
    val baseCharging = when {
        isNight && activeNightTint != null -> activeNightTint
        isNight -> NightPaletteHelper.dimOwnColor(ChargingGreen)
        else -> ChargingGreen
    }
    val baseScreenBg = if (isAodDimmed || isNight) {
        AmoledBlack
    } else {
        backgroundColorOverride ?: settings.resolvedBackgroundColor
    }

    val primary by animateColorAsState(
        targetValue = if (isAodDimmed) basePrimary.copy(alpha = 0.78f) else basePrimary,
        animationSpec = colorAnimSpec,
        label = "primary"
    )
    val secondary by animateColorAsState(
        targetValue = if (isAodDimmed) baseSecondary.copy(alpha = 0.65f) else baseSecondary,
        animationSpec = colorAnimSpec,
        label = "secondary"
    )
    val accent by animateColorAsState(
        targetValue = if (isAodDimmed) baseAccent.copy(alpha = 0.84f) else baseAccent,
        animationSpec = colorAnimSpec,
        label = "accent"
    )
    val cardBg by animateColorAsState(
        targetValue = baseCardBg,
        animationSpec = colorAnimSpec,
        label = "cardBg"
    )
    val cardBorder by animateColorAsState(
        targetValue = baseCardBorder,
        animationSpec = colorAnimSpec,
        label = "cardBorder"
    )
    val charging by animateColorAsState(
        targetValue = if (isAodDimmed) baseCharging.copy(alpha = 0.80f) else baseCharging,
        animationSpec = colorAnimSpec,
        label = "charging"
    )
    val screenBg by animateColorAsState(
        targetValue = baseScreenBg,
        animationSpec = colorAnimSpec,
        label = "screenBg"
    )

    return StandByPalette(
        primaryText = primary,
        secondaryText = secondary,
        accent = accent,
        cardBg = cardBg,
        cardBorder = cardBorder,
        chargingColor = charging,
        isNight = isNight,
        nightTint = activeNightTint,
        screenBg = screenBg,
        hasPhotoBackground = effectivePhotoActive
    )
}

@Composable
fun BatteryPill(
    battery: BatteryState,
    palette: StandByPalette,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isAodDimmed: Boolean = false
) {
    val strings = LocalStrings.current
    var showDetails by remember { mutableStateOf(false) }
    var thermalWarnVisible by remember { mutableStateOf(false) }

    LaunchedEffect(battery.temperatureTenthsC) {
        thermalWarnVisible = BatteryMonitor.resolveThermalWarningVisible(
            temperatureTenthsC = battery.temperatureTenthsC,
            wasVisible = thermalWarnVisible
        )
    }

    LaunchedEffect(showDetails, isAodDimmed) {
        if (isAodDimmed) {
            showDetails = false
            return@LaunchedEffect
        }
        if (showDetails) {
            delay(5_000L)
            showDetails = false
        }
    }

    val warmAmber = if (palette.isNight) palette.accent else Color(0xFFFFB340)
    val ringColor = when {
        palette.isNight -> palette.accent
        battery.isChargePaused -> warmAmber
        battery.isCharging -> palette.chargingColor
        battery.levelPercent <= 20 -> Color(0xFFFF453A)
        else -> palette.accent
    }

    val statusText = when {
        battery.isChargePaused -> strings.statusPolish.chargePausedLabel
        battery.isFull && battery.chargeSource != ChargeSource.NONE -> strings.batteryFull
        battery.isCharging -> strings.chargeSourceLabel(battery.chargeSource)
        else -> strings.batteryOnBattery
    }

    val tempText = battery.temperatureTenthsC?.let { BatteryMonitor.formatTempC(it) }
    val etaText = if (battery.isCharging && !battery.isFull) {
        battery.chargeTimeRemainingMs?.let { ms ->
            "≈${BatteryMonitor.formatChargeDuration(ms, strings.timeHourSuffix, strings.timeMinSuffix)}"
        }
    } else {
        null
    }

    val iconVector = when {
        battery.isChargePaused -> Icons.Rounded.Pause
        battery.isFull && battery.isPlugged -> Icons.Rounded.Check
        battery.isCharging -> Icons.Rounded.Bolt
        else -> Icons.Rounded.BatteryStd
    }

    val detailTail = remember(
        showDetails,
        compact,
        thermalWarnVisible,
        statusText,
        tempText,
        etaText
    ) {
        when {
            showDetails -> buildList {
                if (tempText != null) add(tempText)
                add(statusText)
                if (etaText != null) add(etaText)
            }.joinToString(" · ")
            !compact && thermalWarnVisible && tempText != null -> "$tempText · $statusText"
            !compact -> statusText
            thermalWarnVisible && tempText != null -> tempText
            else -> null
        }
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = !isAodDimmed) { showDetails = !showDetails },
        shape = RoundedCornerShape(999.dp),
        color = palette.cardBg.copy(alpha = 0.9f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                thermalWarnVisible -> warmAmber.copy(alpha = 0.45f)
                battery.isCharging || battery.isChargePaused -> ringColor.copy(alpha = 0.34f)
                else -> ringColor.copy(alpha = 0.22f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 12.dp else 14.dp,
                vertical = if (compact) 6.dp else 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(if (compact) 22.dp else 26.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 2.6.dp.toPx()
                    val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = ringColor.copy(alpha = 0.2f),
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
                        sweepAngle = (battery.levelPercent.coerceIn(0, 100) / 100f) * 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = strokeStyle
                    )
                }
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier.size(if (compact) 12.dp else 14.dp)
                )
            }

            Text(
                text = strings.formatPercent(battery.levelPercent),
                color = palette.primaryText,
                fontSize = if (compact) 14.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                style = TabularNumStyle
            )

            if (!detailTail.isNullOrBlank()) {
                Text(
                    text = "· $detailTail",
                    color = when {
                        thermalWarnVisible -> warmAmber
                        battery.isCharging || battery.isChargePaused -> ringColor
                        else -> palette.secondaryText
                    },
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                    style = TabularNumStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun DigitalClockBlock(
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    palette: StandByPalette,
    digitSize: TextUnit,
    showDate: Boolean = true,
    showSeconds: Boolean = settings.showSeconds,
    centered: Boolean = false,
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
    val hour = if (settings.use24Hour) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val hourStr = hour.toString().padStart(2, '0')
    val minStr = now.minute.toString().padStart(2, '0')
    val secStr = now.second.toString().padStart(2, '0')
    val amPm = if (!settings.use24Hour) (if (now.hour < 12) strings.amLabel else strings.pmLabel) else null

    val dateTextUpper = remember(now.toLocalDate(), strings.language) {
        val formatter = AppStringsProvider.fullDateFormatter(strings.language)
        now.format(formatter).uppercase(strings.language.locale)
    }

    val smallDigitStyle = if (palette.hasPhotoBackground) {
        TabularNumStyle.copy(shadow = PhotoCompactShadow)
    } else {
        TabularNumStyle
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        if (showDate) {
            Text(
                text = dateTextUpper,
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
                style = if (palette.hasPhotoBackground) TextStyle(shadow = PhotoCompactShadow) else TextStyle.Default,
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
                fontWeight = FontWeight.Black,
                fontFamily = ClockFonts.DisplayHeavy,
                style = smallDigitStyle,
                maxLines = 1,
                softWrap = false
            )
            ClockColon(
                digitSize = digitSize,
                color = palette.accent,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Text(
                text = minStr,
                color = palette.primaryText,
                fontSize = digitSize,
                lineHeight = digitSize * 0.95f,
                fontWeight = FontWeight.Black,
                fontFamily = ClockFonts.DisplayHeavy,
                style = smallDigitStyle,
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
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (showSeconds) {
                        Text(
                            text = secStr,
                            color = palette.secondaryText,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockColon(
    digitSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val renderedDigitDp = with(density) { digitSize.toDp() }
    val boxWidth = (renderedDigitDp * 0.25f).coerceAtLeast(8.dp)
    val boxHeight = renderedDigitDp * 0.95f

    Canvas(
        modifier = modifier.size(width = boxWidth, height = boxHeight)
    ) {
        val dotRadius = (size.height * 0.072f).coerceAtLeast(1.8f)
        val centerX = size.width * 0.5f
        val opticalCenterY = size.height * 0.475f
        val halfGap = size.height * 0.165f
        drawCircle(color = color, radius = dotRadius, center = Offset(centerX, opticalCenterY - halfGap))
        drawCircle(color = color, radius = dotRadius, center = Offset(centerX, opticalCenterY + halfGap))
    }
}

@Composable
private fun CompactDateText(
    clockState: State<LocalDateTime>,
    color: Color,
    isActive: Boolean = true
) {
    val strings = LocalStrings.current
    var cachedDate by remember { mutableStateOf(clockState.value.toLocalDate()) }
    val date = if (isActive) {
        clockState.value.toLocalDate().also { cachedDate = it }
    } else {
        cachedDate
    }
    val compactDate = remember(date, strings.language) {
        val formatter = AppStringsProvider.shortDateFormatter(strings.language)
        date.format(formatter).replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(strings.language.locale) else ch.toString()
        }
    }
    Text(
        text = compactDate,
        color = color,
        fontSize = 13.sp
    )
}

@Composable
fun MusicControlCard(
    media: MediaPlaybackUiState,
    palette: StandByPalette,
    isAodDimmed: Boolean = false,
    isActive: Boolean = true,
    artworkSize: Dp = 76.dp,
    playButtonSize: Dp = 56.dp,
    horizontalPadding: Dp = 22.dp,
    verticalPadding: Dp = 20.dp,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder)
    ) {
        when {
            !media.hasPermission -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = strings.musicPermissionTitle,
                        color = palette.primaryText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.musicPermissionBody,
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    FilledTonalButton(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.accent.copy(alpha = 0.2f),
                            contentColor = palette.accent
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = strings.grantPermission,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            !media.hasActiveSession -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = strings.musicWaitingTitle,
                        color = palette.primaryText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.musicWaitingBody,
                        color = palette.secondaryText,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Header: Artwork + Track Info
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AlbumArtworkBox(
                            imageBitmap = media.artwork,
                            palette = palette,
                            size = artworkSize,
                            cornerRadius = 18.dp
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (media.appName.isNotBlank()) {
                                val appNameUpper = remember(media.appName, strings.language) {
                                    media.appName.uppercase(strings.language.locale)
                                }
                                Text(
                                    text = appNameUpper,
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = media.title.ifBlank { strings.unknownTrack },
                                color = palette.primaryText,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (media.artist.isNotBlank()) {
                                Text(
                                    text = media.artist,
                                    color = palette.secondaryText,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Progress bar
                    MediaProgressBar(
                        media = media,
                        palette = palette,
                        isAodDimmed = isAodDimmed,
                        isActive = isActive,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Playback transport controls
                    MediaTransportRow(
                        isPlaying = media.isPlaying,
                        palette = palette,
                        onPrevious = onPrevious,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        playButtonSize = playButtonSize
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumArtworkBox(
    imageBitmap: ImageBitmap?,
    palette: StandByPalette,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    val nightColorFilter = remember(palette.isNight, palette.nightTint) {
        if (palette.isNight) {
            ColorFilter.colorMatrix(NightPaletteHelper.buildMediaColorMatrix(palette.nightTint, alphaScale = 0.85f))
        } else {
            null
        }
    }

    val placeholderBrush = remember(palette.accent) {
        Brush.linearGradient(
            listOf(
                palette.accent.copy(alpha = 0.22f),
                AmoledBlack
            )
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(placeholderBrush)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap != null) {
            val strings = LocalStrings.current
            Image(
                bitmap = imageBitmap,
                contentDescription = strings.albumArtDesc,
                contentScale = ContentScale.Crop,
                colorFilter = nightColorFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

@Composable
fun MediaProgressBar(
    media: MediaPlaybackUiState,
    palette: StandByPalette,
    isAodDimmed: Boolean = false,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val updateIntervalMs = if (isAodDimmed) 5_000L else 1_000L

    LaunchedEffect(
        isActive,
        media.isPlaying,
        media.positionMs,
        media.lastPositionUpdateElapsedMs,
        media.durationMs,
        updateIntervalMs
    ) {
        nowElapsed = SystemClock.elapsedRealtime()
        if (!isActive || !media.isPlaying || media.durationMs <= 0L) return@LaunchedEffect
        while (media.isPlaying && media.durationMs > 0L) {
            if (media.currentPositionMs(nowElapsed) >= media.durationMs) break
            delay(updateIntervalMs)
            nowElapsed = SystemClock.elapsedRealtime()
        }
    }

    val currentPos = media.currentPositionMs(nowElapsed)
    val fraction = if (media.durationMs > 0L) {
        (currentPos.toFloat() / media.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(palette.secondaryText.copy(alpha = 0.22f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
        }
        if (media.durationMs > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(currentPos),
                    color = palette.secondaryText,
                    fontSize = 11.sp,
                    style = TabularNumStyle
                )
                Text(
                    text = formatDuration(media.durationMs),
                    color = palette.secondaryText,
                    fontSize = 11.sp,
                    style = TabularNumStyle
                )
            }
        }
    }
}

@Composable
fun MediaTransportRow(
    isPlaying: Boolean,
    palette: StandByPalette,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    playButtonSize: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = strings.prevTrackDesc,
                tint = palette.primaryText,
                modifier = Modifier.size(34.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(playButtonSize)
                .clip(CircleShape)
                .background(palette.accent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onPlayPause
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) strings.pauseDesc else strings.playDesc,
                tint = AmoledBlack,
                modifier = Modifier.size(playButtonSize * 0.56f)
            )
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = strings.nextTrackDesc,
                tint = palette.primaryText,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
fun CompactNowPlayingPill(
    media: MediaPlaybackUiState,
    palette: StandByPalette,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!media.hasPermission || !media.hasActiveSession) return
    val strings = LocalStrings.current

    Surface(
        modifier = modifier.clickable(onClick = onPlayPause),
        shape = RoundedCornerShape(999.dp),
        color = palette.cardBg.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, palette.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = buildString {
                    append(media.title.ifBlank { strings.unknownTrack })
                    if (media.artist.isNotBlank()) {
                        append(" • ")
                        append(media.artist)
                    }
                },
                color = palette.primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MusicSpotlightPage(
    clockState: State<LocalDateTime>,
    settings: StandBySettings,
    battery: BatteryState,
    media: MediaPlaybackUiState,
    palette: StandByPalette,
    metrics: StandByLayoutMetrics = StandByLayoutMetrics.compute(850f, 390f, isLandscape = true),
    isLandscape: Boolean,
    isAodDimmed: Boolean = false,
    isPageActive: Boolean = true,
    isClockVisible: Boolean = isPageActive,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val displayTitle = media.title.ifBlank { strings.unknownTrack }
    if (!media.hasPermission || !media.hasActiveSession) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    horizontal = metrics.horizontalPaddingDp.dp,
                    vertical = metrics.verticalPaddingDp.dp
                )
        ) {
            BatteryPill(
                battery = battery,
                palette = palette,
                compact = true,
                isAodDimmed = isAodDimmed,
                modifier = Modifier.align(Alignment.TopEnd)
            )

            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DigitalClockBlock(
                    clockState = clockState,
                    settings = settings,
                    palette = palette,
                    digitSize = (if (isLandscape) 86f else 68f).sp,
                    showDate = true,
                    showSeconds = false,
                    centered = true,
                    isActive = isClockVisible
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = palette.accent.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (!media.hasPermission) {
                            strings.musicPermissionTitle
                        } else {
                            strings.statusPolish.musicIdleWhisper
                        },
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!media.hasPermission) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onRequestPermission)
                    ) {
                        Text(
                            text = strings.grantPermission,
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
        return
    }

    if (isLandscape) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    horizontal = metrics.horizontalPaddingDp.dp,
                    vertical = metrics.verticalPaddingDp.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.sectionSpacingDp.dp)
        ) {
            // Left: Large Album Cover
            AlbumArtworkBox(
                imageBitmap = media.artwork,
                palette = palette,
                size = metrics.spotlightArtworkDp.dp,
                cornerRadius = 28.dp,
                modifier = Modifier.aspectRatio(1f)
            )

            // Right: Compact Clock + Track Info + Controls
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DigitalClockBlock(
                            clockState = clockState,
                            settings = settings,
                            palette = palette,
                            digitSize = metrics.spotlightClockSp.sp,
                            showDate = false,
                            showSeconds = false,
                            isActive = isClockVisible
                        )
                        CompactDateText(
                            clockState = clockState,
                            color = palette.secondaryText,
                            isActive = isClockVisible
                        )
                    }
                    BatteryPill(battery = battery, palette = palette, compact = true, isAodDimmed = isAodDimmed)
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (media.appName.isNotBlank()) {
                        val appNameUpper = remember(media.appName, strings.language) {
                            media.appName.uppercase(strings.language.locale)
                        }
                        Text(
                            text = appNameUpper,
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                    }
                    Text(
                        text = displayTitle,
                        color = palette.primaryText,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 28.sp
                    )
                    if (media.artist.isNotBlank()) {
                        Text(
                            text = media.artist,
                            color = palette.secondaryText,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MediaProgressBar(
                        media = media,
                        palette = palette,
                        isAodDimmed = isAodDimmed,
                        isActive = isPageActive
                    )
                    MediaTransportRow(
                        isPlaying = media.isPlaying,
                        palette = palette,
                        onPrevious = onPrevious,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        playButtonSize = metrics.spotlightPlayButtonDp.dp
                    )
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(metrics.horizontalPaddingDp.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DigitalClockBlock(
                    clockState = clockState,
                    settings = settings,
                    palette = palette,
                    digitSize = metrics.spotlightClockSp.sp,
                    showDate = false,
                    showSeconds = false,
                    isActive = isClockVisible
                )
                BatteryPill(battery = battery, palette = palette, compact = true, isAodDimmed = isAodDimmed)
            }
            AlbumArtworkBox(
                imageBitmap = media.artwork,
                palette = palette,
                size = metrics.spotlightArtworkDp.dp,
                cornerRadius = 28.dp
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = displayTitle,
                    color = palette.primaryText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (media.artist.isNotBlank()) {
                    Text(
                        text = media.artist,
                        color = palette.secondaryText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            MediaProgressBar(
                media = media,
                palette = palette,
                isAodDimmed = isAodDimmed,
                isActive = isPageActive,
                modifier = Modifier.fillMaxWidth()
            )
            MediaTransportRow(
                isPlaying = media.isPlaying,
                palette = palette,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                playButtonSize = metrics.spotlightPlayButtonDp.dp
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
