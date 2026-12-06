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
    onUpdateSettings: ((StandBySettings) -> StandBySettings) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenDreamSettings: () -> Unit,
    onPreviewBrightness: (Float?) -> Unit = {},
    onPreviewAccent: (Color?) -> Unit = {},
    onDismiss: () -> Unit
) {
    val accent = previewAccentColor ?: settings.resolvedAccentColor
    val isSamsung = remember { Build.MANUFACTURER.equals("samsung", ignoreCase = true) }
    val deviceLabel = remember {
        val model = Build.MODEL?.trim().orEmpty()
        if (model.isNotBlank()) "$model • AMOLED StandBy" else "AMOLED Masaüstü Hub"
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
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, SurfaceCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 22.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "AMOLED StandBy Ayarları",
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                isDreamMode -> "Ekran Koruyucu Modu Aktif"
                                isAodSession -> "Oto-AOD Karanlık Mod Aktif"
                                else -> deviceLabel
                            },
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Kapat",
                            tint = TextPrimary
                        )
                    }
                }

                HorizontalDivider(color = SurfaceCardBorder)

                // Automatic Gyro + Screen-Off AOD Section
                Text(
                    text = "OTOMATİK YAN-YATIK AOD (SENSÖR)",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )

                SettingToggleRow(
                    title = "Yan Yatırıp Ekranı Kapatınca Otomatik Aç",
                    subtitle = "Telefon 1.2 sn hareketsiz yatay durduğunda karanlık AMOLED AOD modunu başlatır",
                    checked = settings.autoAodEnabled,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(autoAodEnabled = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Sadece Şarjdayken Tetikle",
                    subtitle = if (settings.autoAodChargingOnly) {
                        "Açık — Yalnızca şarjdayken yan yatınca otomatik açılır"
                    } else {
                        "Kapalı — Hem şarjda hem pildeyken yan yatınca otomatik açılır"
                    },
                    checked = settings.autoAodChargingOnly,
                    enabled = settings.autoAodEnabled,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(autoAodChargingOnly = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Düşük Pil Koruması (%15 Altı)",
                    subtitle = "Şarjda değilken pil %15 veya altındaysa Oto-AOD'u otomatik durdurur",
                    checked = settings.lowBatteryGuardEnabled,
                    enabled = settings.autoAodEnabled,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(lowBatteryGuardEnabled = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Cep ve Dikey Konumda Otomatik Kapat",
                    subtitle = "Telefonu dikey tuttuğunda, yüzüstü çevirdiğinde veya cebe koyduğunda AOD kapanır",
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
                                text = "AOD Karanlık Parlaklık",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "%${brightnessPercent(localAodBrightness, AOD_BRIGHTNESS_MIN, AOD_BRIGHTNESS_MAX)}",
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

                // Setup & Permissions Section
                Text(
                    text = "KURULUM VE İZİNLER",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )

                SetupActionCard(
                    icon = Icons.Rounded.Layers,
                    title = "Ekran Kapalıyken Açılma İzni",
                    subtitle = if (hasOverlayAccess) {
                        "Aktif — Ekran kapalıyken yan yatırdığında AMOLED StandBy otomatik açılabilir."
                    } else {
                        "Ekran kapandığında otomatik açılabilmek için 'Diğer uygulamaların üzerinde göster' izni gerekir."
                    },
                    badgeText = if (hasOverlayAccess) "Aktif" else "Gerekli",
                    badgeColor = if (hasOverlayAccess) ChargingGreen else AccentPreset.AMBER.color,
                    buttonText = if (hasOverlayAccess) "Yönet" else "İzni Aç",
                    accent = accent,
                    onClick = onOpenOverlaySettings
                )

                SetupActionCard(
                    icon = Icons.Rounded.BatterySaver,
                    title = if (isSamsung) "Arka Plan Pil İzni (One UI)" else "Arka Plan Pil İzni",
                    subtitle = if (isBatteryUnrestricted) {
                        "Sınırsız — Sistem sensör dinleyiciyi uykuya almayacak."
                    } else if (isSamsung) {
                        "One UI'ın sensör dinleyiciyi kapatmaması için pil kısıtlamasını kaldırın."
                    } else {
                        "Sistemin sensör dinleyiciyi arka planda kapatmaması için pil kısıtlamasını kaldırın."
                    },
                    badgeText = if (isBatteryUnrestricted) "Aktif" else "Önerilir",
                    badgeColor = if (isBatteryUnrestricted) ChargingGreen else AccentPreset.ICE_BLUE.color,
                    buttonText = if (isBatteryUnrestricted) "Yönet" else "İzin Ver",
                    accent = accent,
                    onClick = onOpenBatterySettings
                )

                SetupActionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Müzik Kontrolü (Bildirim Erişimi)",
                    subtitle = if (hasNotificationAccess) {
                        "Aktif — Spotify, YouTube Music ve medya oynatıcıları kontrol edilebilir."
                    } else {
                        "Spotify / YouTube Music şarkı bilgisi için izin gerekli."
                    },
                    badgeText = if (hasNotificationAccess) "Aktif" else "Gerekli",
                    badgeColor = if (hasNotificationAccess) ChargingGreen else AccentPreset.AMBER.color,
                    buttonText = if (hasNotificationAccess) "Yönet" else "İzni Aç",
                    accent = accent,
                    onClick = onOpenNotificationSettings
                )

                SetupActionCard(
                    icon = Icons.Rounded.ScreenLockLandscape,
                    title = "Şarjda Otomatik Açılma (Ekran Koruyucu)",
                    subtitle = "Telefon Ayarları → Ekran → Ekran koruyucu bölümünden AMOLED StandBy seçin.",
                    badgeText = "DreamService",
                    badgeColor = AccentPreset.ICE_BLUE.color,
                    buttonText = "Ayarları Aç",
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
                                text = if (isSamsung) {
                                    "Samsung Modlar ve Rutinler İpucu"
                                } else {
                                    "Tüm Android Cihazlar İçin İpucu"
                                },
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isSamsung) {
                                    "Telefonu yatay koyup şarja taktığında otomatik açılsın istersen: Ayarlar → Modlar ve Rutinler → Rutin Ekle → Eğer: Şarj durumu (Şarj oluyor) + Ekran yönü (Yatay) → Yap: Uygulama aç (AMOLED StandBy)."
                                } else {
                                    "Xiaomi / Redmi / OnePlus / Oppo cihazlarda ekran kapalıyken Oto-AOD'nin kesintisiz çalışması için Uygulama Bilgisi üzerinden 'Otomatik Başlatma' ve 'Pil: Kısıtlama Yok' seçeneklerini açık bırakın."
                                },
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                HorizontalDivider(color = SurfaceCardBorder)

                // Appearance Section
                Text(
                    text = "GÖRÜNÜM VE AMOLED KORUMA",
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
                            text = "Saat Kadranı Galerisi",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = settings.clockStyle.labelTr,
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
                                            isNight = settings.nightMode,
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
                            text = "Renk Stüdyosu (Göz Konforlu)",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val activeColorLabel = if (previewAccentColor != null || settings.customAccentArgb != null) {
                            "Özel • ${AmoledColorSpectrum.formatHex(accent.toArgb())}"
                        } else {
                            settings.accentPreset.labelTr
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
                                                contentDescription = preset.labelTr,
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
                                text = "Ekran Parlaklığı",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "%${brightnessPercent(localBrightness, STANDBY_BRIGHTNESS_MIN, STANDBY_BRIGHTNESS_MAX)}",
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
                    title = "Gece Modu (AMOLED Kırmızı)",
                    subtitle = "Karanlık odada göz yormayan derin kırmızı tema ve düşük parlaklık",
                    checked = settings.nightMode,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(nightMode = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "24 Saat Formatı",
                    subtitle = "Kapalıysa 12 saat (ÖÖ / ÖS) formatında gösterir",
                    checked = settings.use24Hour,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(use24Hour = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Saniyeyi Göster",
                    subtitle = "Saat yanında saniye bilgisini gösterir",
                    checked = settings.showSeconds,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showSeconds = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "AMOLED Yanma Koruması",
                    subtitle = "Her dakika içeriği birkaç piksel yumuşakça kaydırır",
                    checked = settings.burnInProtection,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(burnInProtection = enabled) }
                    }
                )

                HorizontalDivider(color = SurfaceCardBorder)

                // Widgets & Gestures Section
                Text(
                    text = "BİLEŞENLER VE HIZLI JESTLER",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )

                SettingToggleRow(
                    title = "Sıradaki Alarmı Göster",
                    subtitle = "Kurulu bir alarm varsa saatin yanında ince rozet olarak gösterir",
                    checked = settings.showNextAlarm,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showNextAlarm = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Minimal Bildirim Rozetleri",
                    subtitle = "İçerik göstermeden okunmamış uygulamaların monokrom ikon ve sayısını gösterir",
                    checked = settings.showNotificationBadges,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showNotificationBadges = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Odaklanma (Pomodoro) Sayfası",
                    subtitle = "Sağa kaydırınca 4. sayfa olarak AMOLED Pomodoro zamanlayıcısını açar",
                    checked = settings.showPomodoroPage,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showPomodoroPage = enabled) }
                    }
                )

                SettingToggleRow(
                    title = "Hızlı Ekran Jestleri",
                    subtitle = "Yukarı/aşağı kaydırarak anlık parlaklık ayarı ve Oto-AOD'da çift dokunmayla çıkış",
                    checked = settings.gesturesEnabled,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(gesturesEnabled = enabled) }
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))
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
    buttonText: String,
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

@Composable
private fun SilkHueSpectrumBar(
    hueDegrees: Float,
    isCustomActive: Boolean,
    onHueChanged: (Float) -> Unit,
    onHueFinished: (Float) -> Unit
) {
    val spectrumColors = remember {
        List(13) { idx -> AmoledColorSpectrum.colorFromHue(idx * 30f) }
    }
    val spectrumBrush = remember(spectrumColors) {
        Brush.horizontalGradient(spectrumColors)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Özel Renk Spektrumu (Dokun veya Kaydır)",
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
