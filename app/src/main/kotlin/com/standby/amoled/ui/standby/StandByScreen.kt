package com.standby.amoled.ui.standby

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.standby.amoled.data.StandByPreferences
import com.standby.amoled.media.MediaPlaybackMonitor
import com.standby.amoled.media.NotificationBadgeStore
import com.standby.amoled.media.NotificationBadgesUiState
import com.standby.amoled.system.AlarmMonitor
import com.standby.amoled.system.BatteryMonitor
import com.standby.amoled.system.BatteryState
import com.standby.amoled.system.ClockTicker
import com.standby.amoled.system.NextAlarmState
import com.standby.amoled.system.PomodoroState
import com.standby.amoled.system.SystemSettingsHelper
import com.standby.amoled.ui.theme.AmoledBlack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin

private val PAGE_LABELS = listOf("Saat + Müzik", "Dev Saat", "Müzik Sahnesi", "Odak")

@Composable
fun StandByScreen(
    preferences: StandByPreferences,
    mediaMonitor: MediaPlaybackMonitor,
    isDreamMode: Boolean = false,
    isAodSession: Boolean = false,
    aodSessionToken: Int = 0,
    onExitDream: (() -> Unit)? = null,
    onExitSession: (() -> Unit)? = null,
    onSettingsOpenChanged: (Boolean) -> Unit = {},
    onAutoAodEnabledChanged: (Boolean) -> Unit = {},
    onAutoCloseOnPortraitChanged: (Boolean) -> Unit = {},
    onBrightnessChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenWidthDp > configuration.screenHeightDp

    val settings by preferences.settings.collectAsStateWithLifecycle()
    val mediaState by mediaMonitor.state.collectAsStateWithLifecycle()
    val batteryFlow = remember(context) { BatteryMonitor.observe(context) }
    val batteryState by batteryFlow.collectAsStateWithLifecycle(initialValue = BatteryState())
    val alarmFlow = remember(context) { AlarmMonitor.observe(context) }
    val nextAlarmState by alarmFlow.collectAsStateWithLifecycle(initialValue = NextAlarmState())
    val badgeState by NotificationBadgeStore.state.collectAsStateWithLifecycle()

    // Track system permissions reactively on resume
    var hasOverlayAccess by remember { mutableStateOf(SystemSettingsHelper.canDrawOverlays(context)) }
    var isBatteryUnrestricted by remember {
        mutableStateOf(SystemSettingsHelper.isIgnoringBatteryOptimizations(context))
    }

    // Auto-hiding HUD controls, AOD awake state, Pomodoro state, and gesture brightness pill
    var showHud by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var hudTrigger by remember { mutableIntStateOf(0) }
    var isAodAwake by remember { mutableStateOf(false) }
    var previewBrightnessOverride by remember { mutableStateOf<Float?>(null) }
    var brightnessHudPercent by remember { mutableStateOf<Int?>(null) }
    var brightnessHudTrigger by remember { mutableIntStateOf(0) }
    var styleToastLabel by remember { mutableStateOf<String?>(null) }
    var styleToastTrigger by remember { mutableIntStateOf(0) }
    var pomodoroState by remember { mutableStateOf(PomodoroState()) }

    LaunchedEffect(settings.showNotificationBadges) {
        NotificationBadgeStore.setEnabled(settings.showNotificationBadges)
    }

    LaunchedEffect(isAodSession, aodSessionToken) {
        if (isAodSession) {
            isAodAwake = false
            showHud = false
            showSettings = false
            previewBrightnessOverride = null
            brightnessHudPercent = null
            styleToastLabel = null
        }
    }

    LaunchedEffect(showSettings) {
        if (!showSettings) {
            previewBrightnessOverride = null
        }
        onSettingsOpenChanged(showSettings)
    }

    LaunchedEffect(brightnessHudTrigger) {
        if (brightnessHudPercent != null) {
            delay(1200L)
            brightnessHudPercent = null
        }
    }

    LaunchedEffect(styleToastTrigger) {
        if (styleToastLabel != null) {
            delay(1500L)
            styleToastLabel = null
        }
    }

    val isAodDimmed = isAodSession && !isAodAwake && !showSettings
    val showSecondsEffectively = ClockTicker.shouldTickEverySecond(
        showSeconds = settings.showSeconds,
        isAodDimmed = isAodDimmed
    )
    val palette = rememberStandByPalette(settings, isAodDimmed = isAodDimmed)

    val aodContentAlphaState = animateFloatAsState(
        targetValue = if (isAodDimmed) 0.78f else 1f,
        animationSpec = tween(durationMillis = 550),
        label = "aodContentAlpha"
    )

    // Keep brightness synchronized with settings, Night Mode, AOD Dim Mode, and live slider/gesture preview
    LaunchedEffect(
        settings.brightnessLevel,
        settings.aodBrightnessLevel,
        settings.nightMode,
        isAodDimmed,
        previewBrightnessOverride
    ) {
        val target = previewBrightnessOverride ?: when {
            isAodDimmed && settings.nightMode -> minOf(settings.aodBrightnessLevel, 0.05f)
            isAodDimmed -> settings.aodBrightnessLevel
            settings.nightMode -> minOf(settings.brightnessLevel, 0.14f)
            else -> settings.brightnessLevel
        }
        onBrightnessChanged(target)
    }

    // Isolated clock state: never read directly in StandByScreen so ticks only recompose clock leaf nodes
    val clockState = remember { mutableStateOf(LocalDateTime.now()) }
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    // Single lifecycle owner for media monitoring, notification badges, permission refresh, and background loop pausing
    DisposableEffect(lifecycleOwner, mediaMonitor, preferences) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumed = true
                    preferences.reload()
                    mediaMonitor.refresh()
                    NotificationBadgeStore.setUiVisible(true)
                    clockState.value = LocalDateTime.now()
                    hasOverlayAccess = SystemSettingsHelper.canDrawOverlays(context)
                    isBatteryUnrestricted = SystemSettingsHelper.isIgnoringBatteryOptimizations(context)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleResumed = false
                    NotificationBadgeStore.setUiVisible(false)
                    mediaMonitor.stop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            NotificationBadgeStore.setUiVisible(false)
            mediaMonitor.stop()
        }
    }

    // Smart clock loop: pauses completely when backgrounded; ticks per-minute unless seconds visibly shown
    LaunchedEffect(showSecondsEffectively, isLifecycleResumed) {
        if (!isLifecycleResumed) return@LaunchedEffect
        while (true) {
            clockState.value = LocalDateTime.now()
            val delayMs = ClockTicker.nextTickDelayMs(
                epochMs = System.currentTimeMillis(),
                tickEverySecond = showSecondsEffectively
            )
            delay(delayMs)
        }
    }

    // Subtle OLED burn-in protection pixel shift every 60 seconds (paused when backgrounded)
    var shiftStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings.burnInProtection, isLifecycleResumed) {
        if (!settings.burnInProtection) {
            shiftStep = 0
            return@LaunchedEffect
        }
        if (!isLifecycleResumed) return@LaunchedEffect
        while (true) {
            delay(60_000L)
            shiftStep = (shiftStep + 1) % 12
        }
    }

    val angleRad = (shiftStep * 30.0) * (Math.PI / 180.0)
    val shiftXState = animateDpAsState(
        targetValue = if (settings.burnInProtection) (cos(angleRad) * 8.0).dp else 0.dp,
        animationSpec = tween(durationMillis = 1600),
        label = "burnInX"
    )
    val shiftYState = animateDpAsState(
        targetValue = if (settings.burnInProtection) (sin(angleRad) * 5.0).dp else 0.dp,
        animationSpec = tween(durationMillis = 1600),
        label = "burnInY"
    )

    // Dynamic page count (3 standard pages + optional 4th Pomodoro page)
    val pageCount = if (settings.showPomodoroPage) 4 else 3
    val pagerState = rememberPagerState(
        initialPage = settings.defaultPage.coerceIn(0, pageCount - 1),
        pageCount = { pageCount }
    )
    LaunchedEffect(pageCount) {
        if (pagerState.currentPage >= pageCount) {
            pagerState.scrollToPage(pageCount - 1)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != preferences.settings.value.defaultPage) {
                    preferences.update { it.copy(defaultPage = settled) }
                }
            }
    }

    LaunchedEffect(showHud, hudTrigger, showSettings, isAodSession, isAodAwake) {
        if ((showHud || isAodAwake) && !showSettings) {
            delay(if (isAodSession) 5500L else 4500L)
            showHud = false
            if (isAodSession) {
                isAodAwake = false
            }
        }
    }

    val onPlayPause = remember(mediaMonitor) { { mediaMonitor.togglePlayPause() } }
    val onNext = remember(mediaMonitor) { { mediaMonitor.skipNext() } }
    val onPrevious = remember(mediaMonitor) { { mediaMonitor.skipPrevious() } }
    val onRequestNotificationPermission = remember(context) {
        { SystemSettingsHelper.openNotificationListenerSettings(context) }
    }

    val fontScale = LocalDensity.current.fontScale
    val visibleBadges = if (settings.showNotificationBadges && mediaState.hasPermission) {
        badgeState
    } else {
        NotificationBadgesUiState()
    }
    val visibleAlarm = if (settings.showNextAlarm) nextAlarmState else NextAlarmState()

    // Keep gesture callbacks fresh without restarting pointerInput mid-gesture
    val latestIsAodDimmed by rememberUpdatedState(isAodDimmed)
    val latestShowSettings by rememberUpdatedState(showSettings)
    val latestSettings by rememberUpdatedState(settings)
    val latestExitAction by rememberUpdatedState(
        if (isDreamMode) onExitDream else if (isAodSession) onExitSession else null
    )
    val doubleTapExitEnabled = settings.gesturesEnabled && (isAodSession || isDreamMode)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .pointerInput(doubleTapExitEnabled) {
                detectTapGestures(
                    onTap = {
                        if (latestShowSettings) return@detectTapGestures
                        if (latestIsAodDimmed) {
                            isAodAwake = true
                            showHud = true
                            hudTrigger++
                        } else {
                            showHud = !showHud
                            hudTrigger++
                        }
                    },
                    onDoubleTap = if (doubleTapExitEnabled) {
                        {
                            if (!latestShowSettings) {
                                latestExitAction?.invoke()
                            }
                        }
                    } else {
                        null
                    }
                )
            }
            .pointerInput(settings.gesturesEnabled) {
                if (!settings.gesturesEnabled) return@pointerInput
                var adjustingAod = false
                var dragBrightness = 0.5f
                detectVerticalDragGestures(
                    onDragStart = {
                        if (latestShowSettings) return@detectVerticalDragGestures
                        adjustingAod = latestIsAodDimmed
                        dragBrightness = if (adjustingAod) {
                            latestSettings.aodBrightnessLevel
                        } else {
                            latestSettings.brightnessLevel
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (latestShowSettings) return@detectVerticalDragGestures
                        val minB = if (adjustingAod) 0.015f else 0.05f
                        val maxB = if (adjustingAod) 0.35f else 1.0f
                        val sensitivityPx = (size.height.toFloat() * 0.72f).coerceAtLeast(240f)
                        val delta = (-dragAmount / sensitivityPx) * (maxB - minB)
                        dragBrightness = (dragBrightness + delta).coerceIn(minB, maxB)
                        previewBrightnessOverride = dragBrightness
                        brightnessHudPercent = (dragBrightness * 100f).toInt().coerceIn(1, 100)
                        brightnessHudTrigger++
                    },
                    onDragEnd = {
                        if (latestShowSettings) return@detectVerticalDragGestures
                        val finalValue = dragBrightness
                        previewBrightnessOverride = null
                        if (adjustingAod) {
                            preferences.update { it.copy(aodBrightnessLevel = finalValue) }
                        } else {
                            preferences.update { it.copy(brightnessLevel = finalValue) }
                        }
                    },
                    onDragCancel = {
                        previewBrightnessOverride = null
                        brightnessHudPercent = null
                    }
                )
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
            val metrics = remember(maxWidth, maxHeight, isLandscape, fontScale) {
                StandByLayoutMetrics.compute(
                    widthDp = maxWidth.value,
                    heightDp = maxHeight.value,
                    isLandscape = isLandscape,
                    fontScale = fontScale
                )
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = (pageCount - 1).coerceAtLeast(1),
                key = { it },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = aodContentAlphaState.value
                        translationX = shiftXState.value.toPx()
                        translationY = shiftYState.value.toPx()
                    }
            ) { page ->
                val isPageActive = isLifecycleResumed && pagerState.settledPage == page
                val isClockVisible = isLifecycleResumed &&
                    (pagerState.settledPage == page || pagerState.isScrollInProgress)
                when (page) {
                    0 -> SplitStandByPage(
                        clockState = clockState,
                        settings = settings,
                        battery = batteryState,
                        alarm = visibleAlarm,
                        badges = visibleBadges,
                        media = mediaState,
                        palette = palette,
                        metrics = metrics,
                        isLandscape = isLandscape,
                        isAodDimmed = isAodDimmed,
                        isPageActive = isPageActive,
                        isClockVisible = isClockVisible,
                        showSeconds = showSecondsEffectively,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onRequestPermission = onRequestNotificationPermission
                    )

                    1 -> GiantClockPage(
                        clockState = clockState,
                        settings = settings,
                        battery = batteryState,
                        alarm = visibleAlarm,
                        badges = visibleBadges,
                        media = mediaState,
                        palette = palette,
                        metrics = metrics,
                        isAodDimmed = isAodDimmed,
                        isClockVisible = isClockVisible,
                        hideBottomStrip = showHud && !showSettings,
                        showSeconds = showSecondsEffectively,
                        onPlayPause = onPlayPause
                    )

                    2 -> MusicSpotlightPage(
                        clockState = clockState,
                        settings = settings,
                        battery = batteryState,
                        media = mediaState,
                        palette = palette,
                        metrics = metrics,
                        isLandscape = isLandscape,
                        isAodDimmed = isAodDimmed,
                        isPageActive = isPageActive,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onRequestPermission = onRequestNotificationPermission
                    )

                    else -> PomodoroPage(
                        state = pomodoroState,
                        clockState = clockState,
                        settings = settings,
                        palette = palette,
                        metrics = metrics,
                        isLandscape = isLandscape,
                        isAodDimmed = isAodDimmed,
                        isPageActive = isPageActive,
                        onStateChange = { pomodoroState = it }
                    )
                }
            }
        }

        // Transient top-start feedback pill (brightness gesture or quick clock-style switch)
        val topStartPillText = when {
            brightnessHudPercent != null -> "Parlaklık %${brightnessHudPercent ?: 0}"
            styleToastLabel != null -> styleToastLabel
            else -> null
        }
        AnimatedVisibility(
            visible = topStartPillText != null && !showSettings,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .displayCutoutPadding()
                .padding(top = 18.dp, start = 22.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.cardBg.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (brightnessHudPercent != null) {
                            Icons.Rounded.BrightnessMedium
                        } else {
                            Icons.Rounded.Schedule
                        },
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = topStartPillText.orEmpty(),
                        color = palette.primaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Floating HUD (appears on tap, fades away cleanly)
        AnimatedVisibility(
            visible = showHud && !showSettings,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .displayCutoutPadding()
                .padding(top = 18.dp, end = 22.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.cardBg.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, palette.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Quick one-tap clock style cycler
                    IconButton(
                        onClick = {
                            val nextStyle = settings.clockStyle.next()
                            preferences.update { it.copy(clockStyle = nextStyle) }
                            styleToastLabel = nextStyle.labelTr
                            styleToastTrigger++
                            hudTrigger++
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Saat stili: ${settings.clockStyle.labelTr}",
                            tint = palette.primaryText
                        )
                    }

                    IconButton(
                        onClick = {
                            preferences.update { it.copy(nightMode = !it.nightMode) }
                            hudTrigger++
                        }
                    ) {
                        Icon(
                            imageVector = if (settings.nightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Gece Modu",
                            tint = palette.accent
                        )
                    }

                    IconButton(
                        onClick = {
                            showSettings = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ayarlar",
                            tint = palette.primaryText
                        )
                    }

                    val exitAction = if (isDreamMode) onExitDream else if (isAodSession) onExitSession else null
                    if (exitAction != null) {
                        IconButton(onClick = exitAction) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = if (isDreamMode) "Ekran koruyucudan çık" else "AOD modunu kapat",
                                tint = palette.secondaryText
                            )
                        }
                    }
                }
            }
        }

        // Bottom page indicator dots (visible on tap; isolated so pagerState.currentPage never recomposes root)
        AnimatedVisibility(
            visible = showHud && !showSettings,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .displayCutoutPadding()
                .padding(bottom = 16.dp)
        ) {
            PageIndicatorPill(pagerState = pagerState, pageCount = pageCount, palette = palette)
        }

        // Settings & Setup Sheet
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200))
        ) {
            StandBySettingsOverlay(
                settings = settings,
                hasNotificationAccess = mediaState.hasPermission,
                hasOverlayAccess = hasOverlayAccess,
                isBatteryUnrestricted = isBatteryUnrestricted,
                isDreamMode = isDreamMode,
                isAodSession = isAodSession,
                onUpdateSettings = { transform ->
                    val beforeAutoAod = settings.autoAodEnabled
                    val beforeAutoClose = settings.autoCloseOnPortrait
                    preferences.update(transform)
                    val updated = preferences.settings.value
                    if (beforeAutoAod != updated.autoAodEnabled) {
                        onAutoAodEnabledChanged(updated.autoAodEnabled)
                    }
                    if (beforeAutoClose != updated.autoCloseOnPortrait) {
                        onAutoCloseOnPortraitChanged(updated.autoCloseOnPortrait)
                    }
                },
                onOpenNotificationSettings = {
                    SystemSettingsHelper.openNotificationListenerSettings(context)
                },
                onOpenOverlaySettings = {
                    SystemSettingsHelper.openOverlayPermissionSettings(context)
                },
                onOpenBatterySettings = {
                    SystemSettingsHelper.openBatteryOptimizationSettings(context)
                },
                onOpenDreamSettings = {
                    SystemSettingsHelper.openDreamSettings(context)
                },
                onPreviewBrightness = { level ->
                    previewBrightnessOverride = level
                },
                onDismiss = {
                    previewBrightnessOverride = null
                    showSettings = false
                    showHud = false
                }
            )
        }
    }
}

@Composable
private fun PageIndicatorPill(
    pagerState: PagerState,
    pageCount: Int,
    palette: StandByPalette
) {
    val currentPage = pagerState.currentPage.coerceIn(0, pageCount - 1)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.cardBg.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, palette.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(pageCount) { idx ->
                val active = currentPage == idx
                Box(
                    modifier = Modifier
                        .size(if (active) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) palette.accent else palette.secondaryText.copy(alpha = 0.4f)
                        )
                )
            }
            Text(
                text = PAGE_LABELS[currentPage],
                color = palette.secondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun SplitStandByPage(
    clockState: State<LocalDateTime>,
    settings: com.standby.amoled.data.StandBySettings,
    battery: BatteryState,
    alarm: NextAlarmState,
    badges: NotificationBadgesUiState,
    media: com.standby.amoled.media.MediaPlaybackUiState,
    palette: StandByPalette,
    metrics: StandByLayoutMetrics,
    isLandscape: Boolean,
    isAodDimmed: Boolean,
    isPageActive: Boolean,
    isClockVisible: Boolean,
    showSeconds: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val clockSize = if (showSeconds || !settings.use24Hour) {
        metrics.splitClockCompactSp.sp
    } else {
        metrics.splitClockNormalSp.sp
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
            // Left Widget: AMOLED Clock + Date + Battery/Alarm Pills + Minimal Notification Badges
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                StandByClockBlock(
                    clockState = clockState,
                    settings = settings,
                    palette = palette,
                    digitSize = clockSize,
                    analogSize = metrics.splitAnalogSizeDp.dp,
                    canvasWidth = metrics.splitCanvasClockWidthDp.dp,
                    canvasHeight = metrics.splitCanvasClockHeightDp.dp,
                    isAodDimmed = isAodDimmed,
                    isActive = isClockVisible,
                    showDate = true,
                    showSeconds = showSeconds,
                    centered = false
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BatteryPill(battery = battery, palette = palette, compact = alarm.triggerTimeMs != null)
                    AlarmPill(
                        alarm = alarm,
                        use24Hour = settings.use24Hour,
                        clockState = clockState,
                        palette = palette
                    )
                }
                if (badges.items.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NotificationBadgesRow(badges = badges, palette = palette)
                }
            }

            // Right Widget: Live Music Card
            MusicControlCard(
                media = media,
                palette = palette,
                isAodDimmed = isAodDimmed,
                isActive = isPageActive,
                artworkSize = metrics.splitArtworkDp.dp,
                playButtonSize = metrics.splitPlayButtonDp.dp,
                horizontalPadding = metrics.musicCardPaddingHorizontalDp.dp,
                verticalPadding = metrics.musicCardPaddingVerticalDp.dp,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onRequestPermission = onRequestPermission,
                modifier = Modifier
                    .weight(0.96f)
                    .fillMaxHeight(0.88f)
            )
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                StandByClockBlock(
                    clockState = clockState,
                    settings = settings,
                    palette = palette,
                    digitSize = clockSize,
                    analogSize = metrics.splitAnalogSizeDp.dp,
                    canvasWidth = metrics.splitCanvasClockWidthDp.dp,
                    canvasHeight = metrics.splitCanvasClockHeightDp.dp,
                    isAodDimmed = isAodDimmed,
                    isActive = isClockVisible,
                    showDate = true,
                    showSeconds = showSeconds,
                    centered = true
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BatteryPill(battery = battery, palette = palette, compact = alarm.triggerTimeMs != null)
                    AlarmPill(
                        alarm = alarm,
                        use24Hour = settings.use24Hour,
                        clockState = clockState,
                        palette = palette
                    )
                }
                if (badges.items.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    NotificationBadgesRow(badges = badges, palette = palette)
                }
            }

            MusicControlCard(
                media = media,
                palette = palette,
                isAodDimmed = isAodDimmed,
                isActive = isPageActive,
                artworkSize = metrics.splitArtworkDp.dp,
                playButtonSize = metrics.splitPlayButtonDp.dp,
                horizontalPadding = metrics.musicCardPaddingHorizontalDp.dp,
                verticalPadding = metrics.musicCardPaddingVerticalDp.dp,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onRequestPermission = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
            )
        }
    }
}

@Composable
private fun GiantClockPage(
    clockState: State<LocalDateTime>,
    settings: com.standby.amoled.data.StandBySettings,
    battery: BatteryState,
    alarm: NextAlarmState,
    badges: NotificationBadgesUiState,
    media: com.standby.amoled.media.MediaPlaybackUiState,
    palette: StandByPalette,
    metrics: StandByLayoutMetrics,
    isAodDimmed: Boolean,
    isClockVisible: Boolean,
    hideBottomStrip: Boolean,
    showSeconds: Boolean,
    onPlayPause: () -> Unit
) {
    val clockSize = if (showSeconds || !settings.use24Hour) {
        metrics.giantClockCompactSp.sp
    } else {
        metrics.giantClockNormalSp.sp
    }
    val bottomStripAlphaState = animateFloatAsState(
        targetValue = if (hideBottomStrip) 0f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "giantBottomAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = metrics.horizontalPaddingDp.dp,
                vertical = metrics.verticalPaddingDp.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top status strip: Battery + Next Alarm
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BatteryPill(battery = battery, palette = palette, compact = alarm.triggerTimeMs != null)
            AlarmPill(
                alarm = alarm,
                use24Hour = settings.use24Hour,
                clockState = clockState,
                palette = palette
            )
        }

        // Giant Center Clock (respects selected ClockStyle)
        StandByClockBlock(
            clockState = clockState,
            settings = settings,
            palette = palette,
            digitSize = clockSize,
            analogSize = metrics.giantAnalogSizeDp.dp,
            canvasWidth = metrics.giantCanvasClockWidthDp.dp,
            canvasHeight = metrics.giantCanvasClockHeightDp.dp,
            isAodDimmed = isAodDimmed,
            isActive = isClockVisible,
            showDate = true,
            showSeconds = showSeconds,
            centered = true
        )

        // Bottom strip: smoothly fades while bottom PageIndicatorPill is shown so they never overlap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .graphicsLayer { alpha = bottomStripAlphaState.value },
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (media.hasActiveSession) {
                CompactNowPlayingPill(
                    media = media,
                    palette = palette,
                    onPlayPause = onPlayPause
                )
            }
            if (badges.items.isNotEmpty()) {
                NotificationBadgesRow(badges = badges, palette = palette)
            }
        }
    }
}
