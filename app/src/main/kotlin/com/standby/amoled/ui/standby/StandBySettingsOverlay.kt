package com.standby.amoled.ui.standby

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.ScreenLockLandscape
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.ClockStyle
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.ui.theme.AccentPreset
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.AmoledColorSpectrum
import com.standby.amoled.ui.theme.ChargingGreen
import com.standby.amoled.ui.theme.SurfaceCard
import com.standby.amoled.ui.theme.SurfaceCardBorder
import com.standby.amoled.ui.theme.SurfaceDark
import com.standby.amoled.ui.theme.TextPrimary
import com.standby.amoled.ui.theme.TextSecondary
import kotlin.math.roundToInt

private const val AOD_BRIGHTNESS_MIN = 0.015f
private const val AOD_BRIGHTNESS_MAX = 0.35f
private const val STANDBY_BRIGHTNESS_MIN = 0.05f
private const val STANDBY_BRIGHTNESS_MAX = 1f

/** Label always matches the slider fill position, so the value never contradicts the track. */
private fun brightnessPercent(value: Float, min: Float, max: Float): Int =
    (((value - min) / (max - min)) * 100f).roundToInt().coerceIn(0, 100)


@Composable
fun StandBySettingsOverlay(
    settings: StandBySettings,
    previewAccentColor: Color? = null,
    hasNotificationAccess: Boolean,
    hasOverlayAccess: Boolean,
    isBatteryUnrestricted: Boolean,
    isDreamMode: Boolean,
    isAodSession: Boolean = false,
    isNightActive: Boolean = settings.nightMode,
    canAddQuickSettingsTile: Boolean = false,
    quickTileAdded: Boolean = false,
    onUpdateSettings: ((StandBySettings) -> StandBySettings) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenDreamSettings: () -> Unit,
    onAddQuickSettingsTile: () -> Unit = {},
    onPreviewBrightness: (Float?) -> Unit = {},
    onPreviewAccent: (Color?) -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val accent = previewAccentColor ?: settings.resolvedAccentColor
    val isSamsung = remember { Build.MANUFACTURER.equals("samsung", ignoreCase = true) }
    val deviceModel = remember { Build.MODEL?.trim().orEmpty() }
    val deviceLabel = if (deviceModel.isNotBlank()) {
        "$deviceModel • Onyx StandBy"
    } else {
        strings.settingsSubtitleDefault
    }
    var localAodBrightness by remember(settings.aodBrightnessLevel) {
        mutableFloatStateOf(settings.aodBrightnessLevel)
    }
    var localBrightness by remember(settings.brightnessLevel) {
        mutableFloatStateOf(settings.brightnessLevel)
    }
    var localCustomHue by remember(settings.customAccentArgb, settings.accentPreset) {
        mutableFloatStateOf(
            AmoledColorSpectrum.hueFromArgb(settings.resolvedAccentColor.toArgb())
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .displayCutoutPadding()
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, SurfaceCardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Sticky Header (always reachable across landscape, portrait, and compact phones)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingsTitle,
                            color = TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                isDreamMode -> strings.settingsSubtitleDream
                                isAodSession -> strings.settingsSubtitleAod
                                else -> deviceLabel
                            },
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.closeAction,
                            tint = TextPrimary
                        )
                    }
                }

                HorizontalDivider(color = SurfaceCardBorder)

                // Scrollable Body: Language -> Appearance -> Auto-AOD -> Widgets -> Setup & Permissions
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Minimal inline Language Switcher (EN · TR · ES)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.languageLabel,
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        MinimalLanguageSwitcher(
                            selected = settings.language,
                            accent = accent,
                            onSelect = { lang ->
                                onUpdateSettings { it.copy(language = lang) }
                            }
                        )
                    }

                    HorizontalDivider(color = SurfaceCardBorder)

                    // 2. Appearance & AMOLED Care Section
                    Text(
                        text = strings.sectionAppearance,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )

                    // Live AMOLED Clock Styles Preview Gallery (4x2 landscape / 2x4 portrait, zero-tick static previews)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.galleryTitle,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.clockStyleLabel(settings.clockStyle),
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val columns = if (maxWidth >= 440.dp) 4 else 2
                            val rows = remember(columns) { ClockStyle.entries.chunked(columns) }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { style ->
                                            ClockStylePreviewCard(
                                                style = style,
                                                selected = settings.clockStyle == style,
                                                accent = accent,
                                                isNight = isNightActive,
                                                use24Hour = settings.use24Hour,
                                                onClick = {
                                                    onUpdateSettings { it.copy(clockStyle = style) }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(columns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Eye-Comfort AMOLED Color Studio: 12 curated silk presets + 360° custom spectrum bar
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.colorStudioTitle,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val activeColorLabel = if (previewAccentColor != null || settings.customAccentArgb != null) {
                                "${strings.colorCustomPrefix} • ${AmoledColorSpectrum.formatHex(accent.toArgb())}"
                            } else {
                                strings.accentLabel(settings.accentPreset)
                            }
                            Text(
                                text = activeColorLabel,
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        val presetRows = remember { AccentPreset.entries.chunked(6) }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            presetRows.forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    rowPresets.forEach { preset ->
                                        val selected = settings.customAccentArgb == null &&
                                            previewAccentColor == null &&
                                            settings.accentPreset == preset
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(preset.color)
                                                .border(
                                                    width = if (selected) 2.5.dp else 1.dp,
                                                    color = if (selected) TextPrimary else SurfaceCardBorder,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    onPreviewAccent(null)
                                                    onUpdateSettings {
                                                        it.copy(accentPreset = preset, customAccentArgb = null)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = strings.accentLabel(preset),
                                                    tint = AmoledBlack,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 360-degree silk eye-comfort custom spectrum picker (zero disk writes during drag)
                        SilkHueSpectrumBar(
                            hueDegrees = localCustomHue,
                            isCustomActive = settings.customAccentArgb != null || previewAccentColor != null,
                            onHueChanged = { newHue ->
                                localCustomHue = newHue
                                onPreviewAccent(AmoledColorSpectrum.colorFromHue(newHue))
                            },
                            onHueFinished = { finalHue ->
                                val finalColor = AmoledColorSpectrum.colorFromHue(finalHue)
                                onPreviewAccent(null)
                                onUpdateSettings { it.copy(customAccentArgb = finalColor.toArgb()) }
                            }
                        )
                    }

                    // Brightness slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LightMode,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.screenBrightnessTitle,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = "${brightnessPercent(localBrightness, STANDBY_BRIGHTNESS_MIN, STANDBY_BRIGHTNESS_MAX)}%",
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = localBrightness,
                            onValueChange = { value ->
                                val clamped = value.coerceIn(STANDBY_BRIGHTNESS_MIN, STANDBY_BRIGHTNESS_MAX)
                                localBrightness = clamped
                                onPreviewBrightness(clamped)
                            },
                            onValueChangeFinished = {
                                onPreviewBrightness(null)
                                onUpdateSettings { it.copy(brightnessLevel = localBrightness) }
                            },
                            valueRange = STANDBY_BRIGHTNESS_MIN..STANDBY_BRIGHTNESS_MAX,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = SurfaceCardBorder
                            )
                        )
                    }

                    SettingToggleRow(
                        title = strings.nightModeTitle,
                        subtitle = strings.nightModeSubtitle,
                        checked = settings.nightMode,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(nightMode = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.autoNightScheduleTitle,
                        subtitle = strings.autoNightScheduleSubtitle,
                        checked = settings.autoNightScheduleEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoNightScheduleEnabled = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.format24hTitle,
                        subtitle = strings.format24hSubtitle,
                        checked = settings.use24Hour,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(use24Hour = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.showSecondsTitle,
                        subtitle = strings.showSecondsSubtitle,
                        checked = settings.showSeconds,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(showSeconds = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.burnInTitle,
                        subtitle = strings.burnInSubtitle,
                        checked = settings.burnInProtection,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(burnInProtection = enabled) }
                        }
                    )

                    HorizontalDivider(color = SurfaceCardBorder)

                    // 3. Automatic Gyro + Screen-Off AOD Section
                    Text(
                        text = strings.sectionAutoAod,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )

                    SettingToggleRow(
                        title = strings.autoAodTitle,
                        subtitle = strings.autoAodSubtitle,
                        checked = settings.autoAodEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoAodEnabled = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.chargingOnlyTitle,
                        subtitle = if (settings.autoAodChargingOnly) {
                            strings.chargingOnlyOn
                        } else {
                            strings.chargingOnlyOff
                        },
                        checked = settings.autoAodChargingOnly,
                        enabled = settings.autoAodEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoAodChargingOnly = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.lowBatteryTitle,
                        subtitle = strings.lowBatterySubtitle,
                        checked = settings.lowBatteryGuardEnabled,
                        enabled = settings.autoAodEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(lowBatteryGuardEnabled = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.autoCloseTitle,
                        subtitle = strings.autoCloseSubtitle,
                        checked = settings.autoCloseOnPortrait,
                        enabled = settings.autoAodEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoCloseOnPortrait = enabled) }
                        }
                    )

                    // AOD Dimmed Brightness slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BrightnessLow,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.aodBrightnessTitle,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = "${brightnessPercent(localAodBrightness, AOD_BRIGHTNESS_MIN, AOD_BRIGHTNESS_MAX)}%",
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = localAodBrightness,
                            onValueChange = { value ->
                                val clamped = value.coerceIn(AOD_BRIGHTNESS_MIN, AOD_BRIGHTNESS_MAX)
                                localAodBrightness = clamped
                                onPreviewBrightness(clamped)
                            },
                            onValueChangeFinished = {
                                onPreviewBrightness(null)
                                onUpdateSettings { it.copy(aodBrightnessLevel = localAodBrightness) }
                            },
                            valueRange = AOD_BRIGHTNESS_MIN..AOD_BRIGHTNESS_MAX,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = SurfaceCardBorder
                            )
                        )
                    }

                    HorizontalDivider(color = SurfaceCardBorder)

                    // 4. Widgets & Quick Gestures Section
                    Text(
                        text = strings.sectionWidgets,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )

                    SettingToggleRow(
                        title = strings.nextAlarmTitle,
                        subtitle = strings.nextAlarmSubtitle,
                        checked = settings.showNextAlarm,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(showNextAlarm = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.badgesTitle,
                        subtitle = strings.badgesSubtitle,
                        checked = settings.showNotificationBadges,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(showNotificationBadges = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.pomodoroTitle,
                        subtitle = strings.pomodoroSubtitle,
                        checked = settings.showPomodoroPage,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(showPomodoroPage = enabled) }
                        }
                    )

                    SettingToggleRow(
                        title = strings.gesturesTitle,
                        subtitle = strings.gesturesSubtitle,
                        checked = settings.gesturesEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(gesturesEnabled = enabled) }
                        }
                    )

                    HorizontalDivider(color = SurfaceCardBorder)

                    // 5. Setup & Permissions Section
                    Text(
                        text = strings.sectionSetup,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )

                    SetupActionCard(
                        icon = Icons.Rounded.Widgets,
                        title = strings.qsTileCardTitle,
                        subtitle = if (canAddQuickSettingsTile) {
                            strings.qsTileCardSubtitleApi33
                        } else {
                            strings.qsTileCardSubtitleLegacy
                        },
                        badgeText = when {
                            quickTileAdded -> strings.qsTileAddedBadge
                            canAddQuickSettingsTile -> strings.qsTileGuideBadge
                            else -> strings.qsTileGuideBadge
                        },
                        badgeColor = if (quickTileAdded) ChargingGreen else AccentPreset.ICE_BLUE.color,
                        buttonText = if (canAddQuickSettingsTile) {
                            if (quickTileAdded) strings.qsTileAddedBadge else strings.qsTileAddBtn
                        } else {
                            null
                        },
                        accent = accent,
                        onClick = onAddQuickSettingsTile
                    )

                    SetupActionCard(
                        icon = Icons.Rounded.Layers,
                        title = strings.overlayTitle,
                        subtitle = if (hasOverlayAccess) strings.overlayOn else strings.overlayOff,
                        badgeText = if (hasOverlayAccess) strings.badgeActive else strings.badgeRequired,
                        badgeColor = if (hasOverlayAccess) ChargingGreen else AccentPreset.AMBER.color,
                        buttonText = if (hasOverlayAccess) strings.btnManage else strings.btnAllow,
                        accent = accent,
                        onClick = onOpenOverlaySettings
                    )

                    SetupActionCard(
                        icon = Icons.Rounded.BatterySaver,
                        title = if (isSamsung) strings.batteryPermSamsungTitle else strings.batteryPermTitle,
                        subtitle = when {
                            isBatteryUnrestricted -> strings.batteryPermOn
                            isSamsung -> strings.batteryPermSamsungOff
                            else -> strings.batteryPermOff
                        },
                        badgeText = if (isBatteryUnrestricted) strings.badgeActive else strings.badgeRecommended,
                        badgeColor = if (isBatteryUnrestricted) ChargingGreen else AccentPreset.ICE_BLUE.color,
                        buttonText = if (isBatteryUnrestricted) strings.btnManage else strings.btnAllow,
                        accent = accent,
                        onClick = onOpenBatterySettings
                    )

                    SetupActionCard(
                        icon = Icons.Rounded.NotificationsActive,
                        title = strings.notifPermTitle,
                        subtitle = if (hasNotificationAccess) strings.notifPermOn else strings.notifPermOff,
                        badgeText = if (hasNotificationAccess) strings.badgeActive else strings.badgeRequired,
                        badgeColor = if (hasNotificationAccess) ChargingGreen else AccentPreset.AMBER.color,
                        buttonText = if (hasNotificationAccess) strings.btnManage else strings.btnAllow,
                        accent = accent,
                        onClick = onOpenNotificationSettings
                    )

                    SetupActionCard(
                        icon = Icons.Rounded.ScreenLockLandscape,
                        title = strings.dreamTitle,
                        subtitle = strings.dreamSubtitle,
                        badgeText = "DreamService",
                        badgeColor = AccentPreset.ICE_BLUE.color,
                        buttonText = strings.btnOpenSettings,
                        accent = accent,
                        onClick = onOpenDreamSettings
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, SurfaceCardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhonelinkSetup,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = if (isSamsung) strings.tipSamsungTitle else strings.tipGenericTitle,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isSamsung) strings.tipSamsungBody else strings.tipGenericBody,
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun SetupActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    buttonText: String?,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
            if (buttonText != null) {
                FilledTonalButton(
                    onClick = onClick,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accent.copy(alpha = 0.2f),
                        contentColor = accent
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = buttonText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SilkHueSpectrumBar(
    hueDegrees: Float,
    isCustomActive: Boolean,
    onHueChanged: (Float) -> Unit,
    onHueFinished: (Float) -> Unit
) {
    val strings = LocalStrings.current
    val spectrumColors = remember {
        List(13) { idx -> AmoledColorSpectrum.colorFromHue(idx * 30f) }
    }
    val spectrumBrush = remember(spectrumColors) {
        Brush.horizontalGradient(spectrumColors)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = strings.colorSpectrumHint,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val hue = ((offset.x / size.width.coerceAtLeast(1)) * 360f).coerceIn(0f, 359.9f)
                        onHueChanged(hue)
                        onHueFinished(hue)
                    }
                }
                .pointerInput(Unit) {
                    var lastHue = hueDegrees
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            lastHue = ((offset.x / size.width.coerceAtLeast(1)) * 360f).coerceIn(0f, 359.9f)
                            onHueChanged(lastHue)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            lastHue = ((change.position.x / size.width.coerceAtLeast(1)) * 360f).coerceIn(0f, 359.9f)
                            onHueChanged(lastHue)
                        },
                        onDragEnd = { onHueFinished(lastHue) },
                        onDragCancel = { onHueFinished(lastHue) }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val r = size.height / 2f
                drawRoundRect(
                    brush = spectrumBrush,
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    color = SurfaceCardBorder,
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 1.dp.toPx())
                )
                val thumbX = ((hueDegrees / 360f).coerceIn(0f, 1f) * (size.width - r * 2f)) + r
                val thumbColor = AmoledColorSpectrum.colorFromHue(hueDegrees)
                drawCircle(
                    color = AmoledBlack,
                    radius = r * (if (isCustomActive) 1.05f else 0.86f),
                    center = Offset(thumbX, r)
                )
                drawCircle(
                    color = thumbColor,
                    radius = r * (if (isCustomActive) 0.82f else 0.64f),
                    center = Offset(thumbX, r)
                )
                if (isCustomActive) {
                    drawCircle(
                        color = TextPrimary,
                        radius = r * 1.05f,
                        center = Offset(thumbX, r),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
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
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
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
