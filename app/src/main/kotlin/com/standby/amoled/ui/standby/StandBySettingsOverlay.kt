package com.standby.amoled.ui.standby

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ScreenLockLandscape
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.data.BackgroundMode
import com.standby.amoled.data.ClockStyle
import com.standby.amoled.data.PhotoAlbumInfo
import com.standby.amoled.data.PhotoThemeStore
import com.standby.amoled.data.PhotoWallpaperItem
import com.standby.amoled.data.StandBySettings
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.system.AppUpdateUiState
import com.standby.amoled.system.ClockTicker
import com.standby.amoled.system.PomodoroPreset
import com.standby.amoled.system.UpdateErrorKind
import com.standby.amoled.system.UpdateReleaseInfo
import com.standby.amoled.ui.theme.AccentPreset
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.AmoledColorSpectrum
import com.standby.amoled.ui.theme.BackgroundPreset
import com.standby.amoled.ui.theme.ChargingGreen
import com.standby.amoled.ui.theme.NightPaletteHelper
import com.standby.amoled.ui.theme.NightRedPrimary
import com.standby.amoled.ui.theme.NightTintPreset
import com.standby.amoled.ui.theme.SurfaceCard
import com.standby.amoled.ui.theme.SurfaceCardBorder
import com.standby.amoled.ui.theme.SurfaceDark
import com.standby.amoled.ui.theme.TextPrimary
import com.standby.amoled.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

private const val AOD_BRIGHTNESS_MIN = 0.015f
private const val AOD_BRIGHTNESS_MAX = 0.35f
private const val STANDBY_BRIGHTNESS_MIN = 0.05f
private const val STANDBY_BRIGHTNESS_MAX = 1f
private const val PHOTO_SCRIM_MIN = 0.35f
private const val PHOTO_SCRIM_MAX = 0.85f
private val PHOTO_INTERVAL_OPTIONS = listOf(0, 1, 5, 15, 30)

/** Label always matches the slider fill position, so the value never contradicts the track. */
private fun brightnessPercent(value: Float, min: Float, max: Float): Int =
    (((value - min) / (max - min)) * 100f).roundToInt().coerceIn(0, 100)


@Composable
fun StandBySettingsOverlay(
    settings: StandBySettings,
    previewAccentColor: Color? = null,
    previewClockColor: Color? = null,
    previewBackgroundColor: Color? = null,
    previewNightTintColor: Color? = null,
    photoItems: List<PhotoWallpaperItem> = emptyList(),
    albumInfo: PhotoAlbumInfo? = null,
    activePhotoId: String? = null,
    hasNotificationAccess: Boolean,
    hasOverlayAccess: Boolean,
    isBatteryUnrestricted: Boolean,
    isDreamMode: Boolean,
    isAodSession: Boolean = false,
    isNightActive: Boolean = settings.nightMode,
    canAddQuickSettingsTile: Boolean = false,
    quickTileAdded: Boolean = false,
    updateState: AppUpdateUiState = AppUpdateUiState.Idle,
    currentAppVersion: String = "",
    onCheckUpdates: (() -> Unit)? = null,
    onOpenAvailableUpdate: ((UpdateReleaseInfo) -> Unit)? = null,
    onUpdateSettings: ((StandBySettings) -> StandBySettings) -> Unit,
    onToggleNightMode: (Boolean) -> Unit = { enabled ->
        onUpdateSettings { it.copy(nightMode = enabled) }
    },
    onOpenNotificationSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenDreamSettings: () -> Unit,
    onAddQuickSettingsTile: () -> Unit = {},
    onPickPhotos: (() -> Unit)? = null,
    onPickAlbum: (() -> Unit)? = null,
    onNextPhoto: () -> Unit = {},
    onSelectPhoto: (String) -> Unit = {},
    onRemovePhoto: (String) -> Unit = {},
    onClearAlbum: () -> Unit = {},
    onClearPhotos: () -> Unit = {},
    onPreviewBrightness: (Float?) -> Unit = {},
    onPreviewAccent: (Color?) -> Unit = {},
    onPreviewClockColor: (Color?) -> Unit = {},
    onPreviewBackground: (Color?) -> Unit = {},
    onPreviewPhotoScrim: (Float?) -> Unit = {},
    onPreviewNightTint: (Color?) -> Unit = {},
    onOpenPomodoroConfig: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val accent = previewAccentColor ?: settings.resolvedAccentColor
    val effectiveClockColor = previewClockColor ?: settings.resolvedClockTextColor
    val effectiveBgColor = previewBackgroundColor ?: settings.resolvedBackgroundColor
    val effectiveNightTint = previewNightTintColor ?: settings.resolvedNightTintColor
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
    var localPhotoScrim by remember(settings.photoScrimAlpha) {
        mutableFloatStateOf(settings.photoScrimAlpha)
    }
    var localCustomHue by remember(settings.customAccentArgb, settings.accentPreset) {
        mutableFloatStateOf(
            AmoledColorSpectrum.hueFromArgb(settings.resolvedAccentColor.toArgb())
        )
    }
    var localClockHue by remember(settings.clockTextColorArgb) {
        mutableFloatStateOf(
            AmoledColorSpectrum.hueFromArgb(settings.resolvedClockTextColor.toArgb())
        )
    }
    var localBackgroundHue by remember(settings.customBackgroundArgb, settings.backgroundPreset) {
        mutableFloatStateOf(
            AmoledColorSpectrum.hueFromArgb(settings.resolvedBackgroundColor.toArgb())
        )
    }
    var localNightHue by remember(settings.customNightTintArgb, settings.nightTintPreset) {
        mutableFloatStateOf(
            AmoledColorSpectrum.hueFromArgb(
                (settings.resolvedNightTintColor ?: NightRedPrimary).toArgb()
            )
        )
    }
    var selectedColorTab by remember { mutableIntStateOf(0) } // 0 = Accent, 1 = Clock, 2 = Backdrop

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
                                                clockColor = effectiveClockColor,
                                                nightTint = effectiveNightTint,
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

                    // Eye-Comfort AMOLED Color Studio 2.0: minimal 3-tab selector (Accent · Clock · Backdrop)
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
                            val activeSummaryLabel = when (selectedColorTab) {
                                0 -> if (previewAccentColor != null || settings.customAccentArgb != null) {
                                    "${strings.colorCustomPrefix} • ${AmoledColorSpectrum.formatHex(accent.toArgb())}"
                                } else {
                                    strings.accentLabel(settings.accentPreset)
                                }
                                1 -> if (previewClockColor != null || settings.clockTextColorArgb != null) {
                                    AmoledColorSpectrum.formatHex(effectiveClockColor.toArgb())
                                } else {
                                    strings.colorWhite
                                }
                                else -> if (settings.backgroundMode == BackgroundMode.PHOTO) {
                                    strings.bgModePhoto
                                } else if (previewBackgroundColor != null || settings.customBackgroundArgb != null) {
                                    "${strings.colorCustomPrefix} • ${AmoledColorSpectrum.formatHex(effectiveBgColor.toArgb())}"
                                } else {
                                    strings.backgroundLabel(settings.backgroundPreset)
                                }
                            }
                            Text(
                                text = activeSummaryLabel,
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Compact 3-tab segmented switcher matching the app's calm capsule aesthetic
                        MinimalSegmentedTabs(
                            labels = listOf(
                                strings.colorTabAccent,
                                strings.colorTabClock,
                                strings.colorTabBackground
                            ),
                            selectedIndex = selectedColorTab,
                            accent = accent,
                            onSelect = { selectedColorTab = it }
                        )

                        if (isNightActive && effectiveNightTint != null) {
                            Text(
                                text = strings.colorNightOverrideHint,
                                color = effectiveNightTint.copy(alpha = 0.88f),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }

                        when (selectedColorTab) {
                            0 -> {
                                // Tab 0: Accent Color (12 silk tones + 360° custom spectrum)
                                SilkPresetCircleGrid(
                                    selectedColorArgb = if (settings.customAccentArgb == null && previewAccentColor == null) {
                                        settings.accentPreset.color.toArgb()
                                    } else {
                                        null
                                    },
                                    onSelectPreset = { preset ->
                                        onPreviewAccent(null)
                                        onUpdateSettings {
                                            it.copy(
                                                accentPreset = preset,
                                                customAccentArgb = null,
                                                photoAutoColor = false
                                            )
                                        }
                                    }
                                )
                                SilkHueSpectrumBar(
                                    hueDegrees = localCustomHue,
                                    hintText = strings.colorSpectrumHint,
                                    isCustomActive = settings.customAccentArgb != null || previewAccentColor != null,
                                    onHueChanged = { newHue ->
                                        localCustomHue = newHue
                                        onPreviewAccent(AmoledColorSpectrum.colorFromHue(newHue))
                                    },
                                    onHueFinished = { finalHue ->
                                        val finalColor = AmoledColorSpectrum.colorFromHue(finalHue)
                                        onPreviewAccent(null)
                                        onUpdateSettings {
                                            it.copy(
                                                customAccentArgb = finalColor.toArgb(),
                                                photoAutoColor = false
                                            )
                                        }
                                    }
                                )
                            }

                            1 -> {
                                // Tab 1: Clock Numeral Color (default Silk White chip + 12 silk tones + 360° bar)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.clockColorDefaultLabel,
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                    val isDefaultWhite = settings.clockTextColorArgb == null && previewClockColor == null
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isDefaultWhite) accent.copy(alpha = 0.2f) else SurfaceCard,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isDefaultWhite) accent else SurfaceCardBorder
                                        ),
                                        modifier = Modifier.clickable {
                                            onPreviewClockColor(null)
                                            onUpdateSettings {
                                                it.copy(
                                                    clockTextColorArgb = null,
                                                    photoAutoColor = false
                                                )
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = strings.colorWhite,
                                            color = if (isDefaultWhite) accent else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                SilkPresetCircleGrid(
                                    selectedColorArgb = if (previewClockColor == null) settings.clockTextColorArgb else null,
                                    onSelectPreset = { preset ->
                                        onPreviewClockColor(null)
                                        onUpdateSettings {
                                            it.copy(
                                                clockTextColorArgb = preset.color.toArgb(),
                                                photoAutoColor = false
                                            )
                                        }
                                    }
                                )

                                SilkHueSpectrumBar(
                                    hueDegrees = localClockHue,
                                    hintText = strings.colorSpectrumHint,
                                    isCustomActive = settings.clockTextColorArgb != null || previewClockColor != null,
                                    onHueChanged = { newHue ->
                                        localClockHue = newHue
                                        onPreviewClockColor(AmoledColorSpectrum.colorFromHue(newHue))
                                    },
                                    onHueFinished = { finalHue ->
                                        val finalColor = AmoledColorSpectrum.colorFromHue(finalHue)
                                        onPreviewClockColor(null)
                                        onUpdateSettings {
                                            it.copy(
                                                clockTextColorArgb = finalColor.toArgb(),
                                                photoAutoColor = false
                                            )
                                        }
                                    }
                                )
                            }

                            else -> {
                                // Tab 2: Backdrop Mode (Solid Tone | Photo Frame)
                                MinimalSegmentedTabs(
                                    labels = listOf(strings.bgModeSolid, strings.bgModePhoto),
                                    selectedIndex = if (settings.backgroundMode == BackgroundMode.PHOTO) 1 else 0,
                                    accent = accent,
                                    onSelect = { idx ->
                                        val mode = if (idx == 1) BackgroundMode.PHOTO else BackgroundMode.SOLID
                                        onPreviewBackground(null)
                                        onUpdateSettings { it.copy(backgroundMode = mode) }
                                    }
                                )

                                if (settings.backgroundMode == BackgroundMode.SOLID) {
                                    // 8 AMOLED-safe dark background presets (Pure Black first)
                                    val bgRows = remember { BackgroundPreset.entries.chunked(4) }
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        bgRows.forEach { rowBgs ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                rowBgs.forEach { preset ->
                                                    val selected = settings.customBackgroundArgb == null &&
                                                        previewBackgroundColor == null &&
                                                        settings.backgroundPreset == preset
                                                    Surface(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clickable {
                                                                onPreviewBackground(null)
                                                                onUpdateSettings {
                                                                    it.copy(
                                                                        backgroundPreset = preset,
                                                                        customBackgroundArgb = null
                                                                    )
                                                                }
                                                            },
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = preset.color,
                                                        border = BorderStroke(
                                                            width = if (selected) 1.8.dp else 1.dp,
                                                            color = if (selected) accent else SurfaceCardBorder
                                                        )
                                                    ) {
                                                        Box(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = strings.backgroundLabel(preset),
                                                                color = if (selected) accent else TextSecondary,
                                                                fontSize = 10.sp,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    SilkHueSpectrumBar(
                                        hueDegrees = localBackgroundHue,
                                        hintText = strings.bgSpectrumHint,
                                        isCustomActive = settings.customBackgroundArgb != null || previewBackgroundColor != null,
                                        isDarkSpectrum = true,
                                        onHueChanged = { newHue ->
                                            localBackgroundHue = newHue
                                            onPreviewBackground(AmoledColorSpectrum.darkBackgroundFromHue(newHue))
                                        },
                                        onHueFinished = { finalHue ->
                                            val finalColor = AmoledColorSpectrum.darkBackgroundFromHue(finalHue)
                                            onPreviewBackground(null)
                                            onUpdateSettings { it.copy(customBackgroundArgb = finalColor.toArgb()) }
                                        }
                                    )
                                } else {
                                    // Photo Frame Gallery, Unlimited SAF Album & Depth Controls
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (onPickPhotos != null && (photoItems.size < PhotoThemeStore.MAX_PHOTOS || albumInfo != null)) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = accent.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(46.dp)
                                                    .clickable(onClick = onPickPhotos)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                                        contentDescription = null,
                                                        tint = accent,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                    Text(
                                                        text = strings.photoAddBtn,
                                                        color = accent,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (onPickAlbum != null) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = accent.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(46.dp)
                                                    .clickable(onClick = onPickAlbum)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.FolderOpen,
                                                        contentDescription = null,
                                                        tint = accent,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                    Text(
                                                        text = strings.photoPickAlbumBtn,
                                                        color = accent,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (albumInfo != null) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = SurfaceCard,
                                            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.FolderOpen,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = albumInfo.displayName,
                                                        color = TextPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = String.format(
                                                            Locale.US,
                                                            strings.photoAlbumCountFormat,
                                                            albumInfo.photoCount
                                                        ),
                                                        color = TextSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                                if (albumInfo.photoCount > 1) {
                                                    IconButton(
                                                        onClick = onNextPhoto,
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SkipNext,
                                                            contentDescription = strings.photoAlbumNextBtn,
                                                            tint = accent,
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = onClearAlbum,
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = strings.closeAction,
                                                        tint = TextSecondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else if (photoItems.isNotEmpty()) {
                                        LazyRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            items(
                                                items = photoItems,
                                                key = { it.id }
                                            ) { item ->
                                                val isSelected = item.id == activePhotoId
                                                Box(
                                                    modifier = Modifier
                                                        .size(width = 74.dp, height = 52.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .border(
                                                            width = if (isSelected) 2.dp else 1.dp,
                                                            color = if (isSelected) accent else SurfaceCardBorder,
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                        .clickable { onSelectPhoto(item.id) }
                                                ) {
                                                    if (item.thumbnail != null) {
                                                        Image(
                                                            bitmap = item.thumbnail,
                                                            contentDescription = null,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(3.dp)
                                                            .size(18.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.72f))
                                                            .clickable { onRemovePhoto(item.id) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = strings.closeAction,
                                                            tint = TextPrimary,
                                                            modifier = Modifier.size(11.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val totalPhotosCount = albumInfo?.photoCount ?: photoItems.size
                                    if (totalPhotosCount == 0) {
                                        Text(
                                            text = strings.photoEmptyHint,
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        )
                                    } else {
                                        if (albumInfo == null) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = onClearPhotos) {
                                                    Text(
                                                        text = strings.photoClearBtn,
                                                        color = TextSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                        }

                                        SettingToggleRow(
                                            title = strings.photoAutoColorTitle,
                                            subtitle = strings.photoAutoColorSubtitle,
                                            checked = settings.photoAutoColor,
                                            accent = accent,
                                            onCheckedChange = { enabled ->
                                                onUpdateSettings { it.copy(photoAutoColor = enabled) }
                                            }
                                        )

                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = strings.photoDepthScrimLabel,
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = strings.formatPercent(brightnessPercent(localPhotoScrim, PHOTO_SCRIM_MIN, PHOTO_SCRIM_MAX)),
                                                    color = accent,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Slider(
                                                value = localPhotoScrim,
                                                onValueChange = { value ->
                                                    val clamped = value.coerceIn(PHOTO_SCRIM_MIN, PHOTO_SCRIM_MAX)
                                                    localPhotoScrim = clamped
                                                    onPreviewPhotoScrim(clamped)
                                                },
                                                onValueChangeFinished = {
                                                    onPreviewPhotoScrim(null)
                                                    onUpdateSettings { it.copy(photoScrimAlpha = localPhotoScrim) }
                                                },
                                                valueRange = PHOTO_SCRIM_MIN..PHOTO_SCRIM_MAX,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = accent,
                                                    activeTrackColor = accent,
                                                    inactiveTrackColor = SurfaceCardBorder
                                                )
                                            )
                                        }

                                        if (totalPhotosCount > 1) {
                                            SettingToggleRow(
                                                title = strings.photoShuffleTitle,
                                                subtitle = strings.photoShuffleSubtitle,
                                                checked = settings.photoShuffle,
                                                accent = accent,
                                                onCheckedChange = { enabled ->
                                                    onUpdateSettings { it.copy(photoShuffle = enabled) }
                                                }
                                            )
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = strings.photoIntervalLabel,
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState())
                                            ) {
                                                MinimalSegmentedTabs(
                                                    labels = PHOTO_INTERVAL_OPTIONS.map { mins ->
                                                        if (mins == 0) {
                                                            strings.photoIntervalOff
                                                        } else {
                                                            String.format(
                                                                Locale.US,
                                                                strings.photoIntervalMinFormat,
                                                                mins
                                                            )
                                                        }
                                                    },
                                                    selectedIndex = PHOTO_INTERVAL_OPTIONS.indexOf(settings.photoIntervalMinutes)
                                                        .coerceAtLeast(0),
                                                    accent = accent,
                                                    onSelect = { idx ->
                                                        val mins = PHOTO_INTERVAL_OPTIONS.getOrElse(idx) { 15 }
                                                        onUpdateSettings { it.copy(photoIntervalMinutes = mins) }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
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
                                text = strings.formatPercent(brightnessPercent(localBrightness, STANDBY_BRIGHTNESS_MIN, STANDBY_BRIGHTNESS_MAX)),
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
                        checked = isNightActive,
                        accent = accent,
                        onCheckedChange = onToggleNightMode
                    )

                    AnimatedVisibility(
                        visible = isNightActive || settings.nightMode || settings.autoNightScheduleEnabled
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.nightTintLabel,
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val activeNightLabel = when {
                                    previewNightTintColor != null || settings.customNightTintArgb != null -> {
                                        val tintHex = AmoledColorSpectrum.formatHex(
                                            (effectiveNightTint ?: NightRedPrimary).toArgb()
                                        )
                                        "${strings.colorCustomPrefix} • $tintHex"
                                    }
                                    else -> strings.nightTintLabel(settings.nightTintPreset)
                                }
                                Text(
                                    text = activeNightLabel,
                                    color = effectiveNightTint ?: accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            val nightRows = remember { NightTintPreset.entries.chunked(3) }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                nightRows.forEach { rowPresets ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPresets.forEach { preset ->
                                            val selected = settings.customNightTintArgb == null &&
                                                previewNightTintColor == null &&
                                                settings.nightTintPreset == preset
                                            val chipHighlight = preset.primary ?: accent
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        onPreviewNightTint(null)
                                                        onUpdateSettings {
                                                            it.copy(
                                                                nightTintPreset = preset,
                                                                customNightTintArgb = null
                                                            )
                                                        }
                                                    },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) chipHighlight.copy(alpha = 0.14f) else SurfaceCard,
                                                border = BorderStroke(
                                                    width = if (selected) 1.6.dp else 1.dp,
                                                    color = if (selected) chipHighlight else SurfaceCardBorder
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(preset.primary ?: accent)
                                                            .then(
                                                                if (preset == NightTintPreset.OWN_COLORS) {
                                                                    Modifier.border(1.5.dp, TextPrimary, CircleShape)
                                                                } else {
                                                                    Modifier
                                                                }
                                                            )
                                                    )
                                                    Text(
                                                        text = strings.nightTintLabel(preset),
                                                        color = if (selected) chipHighlight else TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            SilkHueSpectrumBar(
                                hueDegrees = localNightHue,
                                hintText = strings.nightTintSpectrumHint,
                                isCustomActive = settings.customNightTintArgb != null || previewNightTintColor != null,
                                isNightSpectrum = true,
                                onHueChanged = { newHue ->
                                    localNightHue = newHue
                                    onPreviewNightTint(AmoledColorSpectrum.nightColorFromHue(newHue))
                                },
                                onHueFinished = { finalHue ->
                                    val finalColor = AmoledColorSpectrum.nightColorFromHue(finalHue)
                                    onPreviewNightTint(null)
                                    onUpdateSettings { it.copy(customNightTintArgb = finalColor.toArgb()) }
                                }
                            )
                        }
                    }

                    val scheduleStartText = ClockTicker.formatMinuteOfDay(
                        minuteOfDay = settings.nightScheduleStartMinutes,
                        use24Hour = settings.use24Hour,
                        amLabel = strings.amLabel,
                        pmLabel = strings.pmLabel
                    )
                    val scheduleEndText = ClockTicker.formatMinuteOfDay(
                        minuteOfDay = settings.nightScheduleEndMinutes,
                        use24Hour = settings.use24Hour,
                        amLabel = strings.amLabel,
                        pmLabel = strings.pmLabel
                    )
                    SettingToggleRow(
                        title = strings.autoNightScheduleTitle.format(scheduleStartText, scheduleEndText),
                        subtitle = strings.autoNightScheduleSubtitle,
                        checked = settings.autoNightScheduleEnabled,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoNightScheduleEnabled = enabled) }
                        }
                    )

                    AnimatedVisibility(visible = settings.autoNightScheduleEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ScheduleTimeStepperCard(
                                label = strings.nightScheduleStartLabel,
                                timeText = scheduleStartText,
                                accent = accent,
                                onDecrement = {
                                    onUpdateSettings {
                                        it.copy(
                                            nightScheduleStartMinutes = ClockTicker.stepMinuteOfDay(
                                                it.nightScheduleStartMinutes,
                                                -30
                                            )
                                        )
                                    }
                                },
                                onIncrement = {
                                    onUpdateSettings {
                                        it.copy(
                                            nightScheduleStartMinutes = ClockTicker.stepMinuteOfDay(
                                                it.nightScheduleStartMinutes,
                                                30
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ScheduleTimeStepperCard(
                                label = strings.nightScheduleEndLabel,
                                timeText = scheduleEndText,
                                accent = accent,
                                onDecrement = {
                                    onUpdateSettings {
                                        it.copy(
                                            nightScheduleEndMinutes = ClockTicker.stepMinuteOfDay(
                                                it.nightScheduleEndMinutes,
                                                -30
                                            )
                                        )
                                    }
                                },
                                onIncrement = {
                                    onUpdateSettings {
                                        it.copy(
                                            nightScheduleEndMinutes = ClockTicker.stepMinuteOfDay(
                                                it.nightScheduleEndMinutes,
                                                30
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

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
                                text = strings.formatPercent(brightnessPercent(localAodBrightness, AOD_BRIGHTNESS_MIN, AOD_BRIGHTNESS_MAX)),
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

                    AnimatedVisibility(visible = settings.showPomodoroPage) {
                        val activePreset = settings.resolvedPomodoroPreset
                        val presetText = PomodoroPreset.formatPresetLabel(
                            focusMinutes = activePreset.focusMinutes,
                            breakMinutes = activePreset.breakMinutes,
                            hourUnit = strings.timeHourSuffix,
                            minUnit = strings.timeMinSuffix
                        )
                        val soundStatus = if (settings.pomodoroSoundEnabled) {
                            "${strings.pomodoro.soundOnDesc} (${strings.pomodoro.soundStyleLabel(settings.pomodoroSoundStyle)})"
                        } else {
                            strings.pomodoro.soundOffDesc
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenPomodoroConfig),
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, SurfaceCardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(19.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.pomodoro.configureDesc,
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "$presetText • $soundStatus",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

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

                    if (onCheckUpdates != null) {
                        val availableRelease = (updateState as? AppUpdateUiState.Available)?.release
                        val versionDisplay = currentAppVersion.ifBlank { "–" }
                        val updateSubtitle = when (updateState) {
                            is AppUpdateUiState.Checking -> strings.updateCheckingLabel
                            is AppUpdateUiState.UpToDate -> strings.updateUpToDateLabel
                            is AppUpdateUiState.Error -> when (updateState.messageKey) {
                                UpdateErrorKind.NETWORK -> strings.updateErrorNetwork
                                UpdateErrorKind.VERIFICATION_FAILED -> strings.updateErrorVerify
                                UpdateErrorKind.INSTALL_FAILED -> strings.updateErrorInstall
                            }
                            is AppUpdateUiState.Available -> "${strings.updateDialogTitle} (v${updateState.release.versionName})"
                            else -> String.format(strings.updateCardSubtitleFormat, versionDisplay)
                        }
                        val updateBadgeText = when (updateState) {
                            is AppUpdateUiState.Available -> String.format(
                                strings.updateAvailableBadge,
                                updateState.release.versionName
                            )
                            is AppUpdateUiState.UpToDate -> strings.updateUpToDateLabel
                            is AppUpdateUiState.Checking -> strings.updateCheckingLabel
                            else -> if (currentAppVersion.isNotBlank()) "v$currentAppVersion" else "–"
                        }
                        val updateBadgeColor = when (updateState) {
                            is AppUpdateUiState.Available -> AccentPreset.AMBER.color
                            is AppUpdateUiState.UpToDate -> ChargingGreen
                            else -> AccentPreset.ICE_BLUE.color
                        }
                        SetupActionCard(
                            icon = Icons.Rounded.SystemUpdate,
                            title = strings.updateCardTitle,
                            subtitle = updateSubtitle,
                            badgeText = updateBadgeText,
                            badgeColor = updateBadgeColor,
                            buttonText = if (availableRelease != null) strings.updateNowBtn else strings.updateCheckBtn,
                            accent = accent,
                            onClick = {
                                if (availableRelease != null && onOpenAvailableUpdate != null) {
                                    onOpenAvailableUpdate(availableRelease)
                                } else if (updateState !is AppUpdateUiState.Checking) {
                                    onCheckUpdates()
                                }
                            }
                        )
                    }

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
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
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
                            maxLines = 1,
                            softWrap = false,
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
private fun MinimalSegmentedTabs(
    labels: List<String>,
    selectedIndex: Int,
    accent: Color,
    onSelect: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, SurfaceCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEachIndexed { idx, label ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) accent else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SilkPresetCircleGrid(
    selectedColorArgb: Int?,
    onSelectPreset: (AccentPreset) -> Unit
) {
    val strings = LocalStrings.current
    val presetRows = remember { AccentPreset.entries.chunked(6) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        presetRows.forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowPresets.forEach { preset ->
                    val selected = selectedColorArgb != null && preset.color.toArgb() == selectedColorArgb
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
                            .clickable { onSelectPreset(preset) },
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
}

@Composable
private fun ScheduleTimeStepperCard(
    label: String,
    timeText: String,
    accent: Color,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = label,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = timeText,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SilkHueSpectrumBar(
    hueDegrees: Float,
    hintText: String,
    isCustomActive: Boolean,
    isDarkSpectrum: Boolean = false,
    isNightSpectrum: Boolean = false,
    onHueChanged: (Float) -> Unit,
    onHueFinished: (Float) -> Unit
) {
    val latestOnHueChanged by rememberUpdatedState(onHueChanged)
    val latestOnHueFinished by rememberUpdatedState(onHueFinished)
    val latestHueDegrees by rememberUpdatedState(hueDegrees)
    val spectrumColors = remember(isDarkSpectrum, isNightSpectrum) {
        List(13) { idx ->
            val h = idx * 30f
            when {
                isDarkSpectrum -> AmoledColorSpectrum.darkBackgroundFromHue(h)
                isNightSpectrum -> AmoledColorSpectrum.nightColorFromHue(h)
                else -> AmoledColorSpectrum.colorFromHue(h)
            }
        }
    }
    val spectrumBrush = remember(spectrumColors) {
        Brush.horizontalGradient(spectrumColors)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = hintText,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(isDarkSpectrum, isNightSpectrum) {
                    detectTapGestures { offset ->
                        val hue = ((offset.x / size.width.coerceAtLeast(1)) * 360f).coerceIn(0f, 359.9f)
                        latestOnHueChanged(hue)
                        latestOnHueFinished(hue)
                    }
                }
                .pointerInput(isDarkSpectrum, isNightSpectrum) {
                    var lastHue = latestHueDegrees
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            lastHue = ((offset.x / size.width.coerceAtLeast(1)) * 360f).coerceIn(0f, 359.9f)
                            latestOnHueChanged(lastHue)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            lastHue = ((change.position.x / size.width.coerceAtLeast(1)) * 360f).coerceIn(0f, 359.9f)
                            latestOnHueChanged(lastHue)
                        },
                        onDragEnd = { latestOnHueFinished(lastHue) },
                        onDragCancel = { latestOnHueFinished(lastHue) }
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
                val thumbColor = when {
                    isDarkSpectrum -> AmoledColorSpectrum.darkBackgroundFromHue(hueDegrees)
                    isNightSpectrum -> AmoledColorSpectrum.nightColorFromHue(hueDegrees)
                    else -> AmoledColorSpectrum.colorFromHue(hueDegrees)
                }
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
