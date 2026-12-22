package com.standby.amoled.ui.standby

import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.standby.amoled.data.ActivePhotoFrame
import com.standby.amoled.data.BackgroundMode
import com.standby.amoled.data.ClockStyle
import com.standby.amoled.data.PhotoAlbumInfo
import com.standby.amoled.data.PhotoThemeStore
import com.standby.amoled.data.StandByPreferences
import com.standby.amoled.i18n.AppStringsProvider
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.media.MediaPlaybackMonitor
import com.standby.amoled.media.NotificationBadgeItem
import com.standby.amoled.media.NotificationBadgeStore
import com.standby.amoled.media.NotificationBadgesUiState
import com.standby.amoled.system.AlarmMonitor
import com.standby.amoled.system.AppUpdateManager
import com.standby.amoled.system.AppUpdateUiState
import com.standby.amoled.system.BatteryMonitor
import com.standby.amoled.system.BatteryState
import com.standby.amoled.system.ClockTicker
import com.standby.amoled.system.NextAlarmState
import com.standby.amoled.system.OrientationClassifier
import com.standby.amoled.system.PomodoroAlertPlayer
import com.standby.amoled.system.PomodoroPhase
import com.standby.amoled.system.PomodoroPreset
import com.standby.amoled.system.PomodoroState
import com.standby.amoled.system.StandByAutoTriggerService
import com.standby.amoled.system.StandByRuntimeState
import com.standby.amoled.system.StandByTileService
import com.standby.amoled.system.SystemSettingsHelper
import com.standby.amoled.system.WindowDisplayHelper
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.NightPaletteHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun effectiveClockSeconds(showSeconds: Boolean, effectiveNightMode: Boolean, isAodDimmed: Boolean): Boolean =
    ClockTicker.shouldTickEverySecond(showSeconds && !effectiveNightMode, isAodDimmed)

internal fun shouldTickSecondsOnPage(settledPage: Int, effectiveShowSeconds: Boolean): Boolean =
    settledPage in 0..1 && effectiveShowSeconds

@Composable
fun StandByScreen(
    preferences: StandByPreferences,
    mediaMonitor: MediaPlaybackMonitor,
    photoStore: PhotoThemeStore? = null,
    updateManager: AppUpdateManager? = null,
    isDreamMode: Boolean = false,
    isAodSession: Boolean = false,
    aodSessionToken: Int = 0,
    onExitDream: (() -> Unit)? = null,
    onExitSession: (() -> Unit)? = null,
    onPickPhotos: (() -> Unit)? = null,
    onPickAlbum: (() -> Unit)? = null,
    onSettingsOpenChanged: (Boolean) -> Unit = {},
    onAutoAodEnabledChanged: (Boolean) -> Unit = {},
    onAutoCloseOnPortraitChanged: (Boolean) -> Unit = {},
    onBrightnessChanged: (Float) -> Unit = {},
    onRequestUnlock: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenWidthDp > configuration.screenHeightDp

    val settings by preferences.settings.collectAsStateWithLifecycle()
    val strings = remember(settings.language) { AppStringsProvider.forLanguage(settings.language) }
    val mediaState by mediaMonitor.state.collectAsStateWithLifecycle()
    val updateState by (updateManager?.state ?: remember { MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle) })
        .collectAsStateWithLifecycle()
    val photoItems by (photoStore?.items ?: remember { MutableStateFlow(emptyList()) })
        .collectAsStateWithLifecycle()
    val albumInfo by (photoStore?.albumInfo ?: remember { MutableStateFlow<PhotoAlbumInfo?>(null) })
        .collectAsStateWithLifecycle()
    val activePhotoFrame by (photoStore?.activeFrame ?: remember { MutableStateFlow<ActivePhotoFrame?>(null) })
        .collectAsStateWithLifecycle()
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
    var previewAccentOverride by remember { mutableStateOf<Color?>(null) }
    var previewClockColorOverride by remember { mutableStateOf<Color?>(null) }
    var previewBackgroundOverride by remember { mutableStateOf<Color?>(null) }
    var previewPhotoScrimOverride by remember { mutableStateOf<Float?>(null) }
    var previewNightTintOverride by remember { mutableStateOf<Color?>(null) }
    var appliedWindowBrightness by remember { mutableStateOf<Float?>(null) }
    var brightnessHudPercent by remember { mutableStateOf<Int?>(null) }
    var brightnessHudTrigger by remember { mutableIntStateOf(0) }
    var styleToastLabel by remember { mutableStateOf<String?>(null) }
    var styleToastTrigger by remember { mutableIntStateOf(0) }
    var pomodoroBannerText by remember { mutableStateOf<String?>(null) }
    var pomodoroBannerTrigger by remember { mutableIntStateOf(0) }
    var selectedBadgePkg by remember { mutableStateOf<String?>(null) }
    var keyguardLockedForSheet by remember { mutableStateOf(false) }
    var showPomodoroConfig by remember { mutableStateOf(false) }
    var pomodoroState by remember {
        val initialPreset = settings.resolvedPomodoroPreset
        mutableStateOf(
            PomodoroState(
                preset = initialPreset,
                pausedRemainingMs = initialPreset.focusDurationMs
            )
        )
    }
    val pomodoroAlertPlayer = remember(context) { PomodoroAlertPlayer(context.applicationContext) }
    DisposableEffect(pomodoroAlertPlayer) {
        onDispose { pomodoroAlertPlayer.release() }
    }
    var isScheduledNightNow by remember {
        val nowInit = LocalDateTime.now()
        mutableStateOf(
            ClockTicker.isWithinNightSchedule(
                currentMinuteOfDay = nowInit.hour * 60 + nowInit.minute,
                startMinuteOfDay = settings.nightScheduleStartMinutes,
                endMinuteOfDay = settings.nightScheduleEndMinutes
            )
        )
    }
    var nightModeOverride by remember { mutableStateOf<Boolean?>(null) }
    var quickTileAdded by remember { mutableStateOf(false) }

    LaunchedEffect(
        isScheduledNightNow,
        settings.autoNightScheduleEnabled,
        settings.nightMode
    ) {
        nightModeOverride = null
    }

    LaunchedEffect(settings.nightScheduleStartMinutes, settings.nightScheduleEndMinutes) {
        val nowTime = LocalDateTime.now()
        isScheduledNightNow = ClockTicker.isWithinNightSchedule(
            currentMinuteOfDay = nowTime.hour * 60 + nowTime.minute,
            startMinuteOfDay = settings.nightScheduleStartMinutes,
            endMinuteOfDay = settings.nightScheduleEndMinutes
        )
    }

    val effectiveNightMode = ClockTicker.resolveEffectiveNightMode(
        manualNightMode = settings.nightMode,
        autoScheduleEnabled = settings.autoNightScheduleEnabled,
        isScheduledNightNow = isScheduledNightNow,
        manualOverride = nightModeOverride
    )

    val selectedBadgeItem = remember(badgeState.items, selectedBadgePkg) {
        selectedBadgePkg?.let { pkg -> badgeState.items.firstOrNull { it.packageName == pkg } }
    }
    val showOnboarding = !settings.onboardingCompleted && !isAodSession && !isDreamMode
    val showUpdatePrompt = !isAodSession && !isDreamMode && !showOnboarding && when (val s = updateState) {
        is AppUpdateUiState.Available -> s.showDialog
        is AppUpdateUiState.Downloading -> true
        is AppUpdateUiState.Verifying -> true
        is AppUpdateUiState.NeedsInstallPermission -> true
        is AppUpdateUiState.ReadyToInstall -> true
        is AppUpdateUiState.Error -> s.showDialog
        else -> false
    }
    val hasActiveOverlay = showSettings || showPomodoroConfig || selectedBadgeItem != null || showOnboarding || showUpdatePrompt

    LaunchedEffect(updateManager, isAodSession, isDreamMode, settings.onboardingCompleted) {
        if (updateManager != null && !isAodSession && !isDreamMode && settings.onboardingCompleted) {
            updateManager.checkForUpdates(
                skippedVersion = settings.skippedUpdateVersion,
                manual = false
            )
        }
    }

    LaunchedEffect(selectedBadgeItem) {
        if (selectedBadgeItem == null && selectedBadgePkg != null) {
            selectedBadgePkg = null
        }
    }

    LaunchedEffect(settings.showNotificationBadges) {
        NotificationBadgeStore.setEnabled(settings.showNotificationBadges)
    }

    LaunchedEffect(isAodSession, aodSessionToken) {
        if (isAodSession) {
            isAodAwake = false
            showHud = false
            showSettings = false
            showPomodoroConfig = false
            selectedBadgePkg = null
            previewBrightnessOverride = null
            previewAccentOverride = null
            previewClockColorOverride = null
            previewBackgroundOverride = null
            previewPhotoScrimOverride = null
            previewNightTintOverride = null
            appliedWindowBrightness = null
            brightnessHudPercent = null
            styleToastLabel = null
        }
    }

    LaunchedEffect(hasActiveOverlay) {
        if (!showSettings) {
            previewBrightnessOverride = null
            previewAccentOverride = null
            previewClockColorOverride = null
            previewBackgroundOverride = null
            previewPhotoScrimOverride = null
            previewNightTintOverride = null
        }
        onSettingsOpenChanged(hasActiveOverlay)
    }

    val canHandleBack = showSettings || showPomodoroConfig || selectedBadgeItem != null || showUpdatePrompt
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = canHandleBack) {
            when {
                showUpdatePrompt -> {
                    if (updateState is AppUpdateUiState.Downloading ||
                        updateState is AppUpdateUiState.Verifying
                    ) {
                        updateManager?.cancelDownload()
                    } else {
                        updateManager?.dismissPromptForSession()
                    }
                }
                showPomodoroConfig -> {
                    showPomodoroConfig = false
                }
                showSettings -> {
                    previewBrightnessOverride = null
                    previewAccentOverride = null
                    previewClockColorOverride = null
                    previewBackgroundOverride = null
                    previewPhotoScrimOverride = null
                    previewNightTintOverride = null
                    showSettings = false
                    showHud = false
                }
                selectedBadgeItem != null -> {
                    selectedBadgePkg = null
                }
            }
        }
    }

    // Enforce low-battery guard live if battery drops to <= 15% while unplugged in Auto-AOD
    LaunchedEffect(
        isAodSession,
        settings.lowBatteryGuardEnabled,
        batteryState.levelPercent,
        batteryState.isCharging,
        hasActiveOverlay
    ) {
        if (isAodSession &&
            settings.lowBatteryGuardEnabled &&
            !batteryState.isCharging &&
            batteryState.levelPercent in 1..OrientationClassifier.DEFAULT_LOW_BATTERY_THRESHOLD &&
            !hasActiveOverlay
        ) {
            onExitSession?.invoke()
        }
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

    LaunchedEffect(pomodoroBannerTrigger) {
        if (pomodoroBannerText != null) {
            delay(4500L)
            pomodoroBannerText = null
        }
    }

    // Keep idle Pomodoro countdown synchronized if preset/custom durations changed externally
    LaunchedEffect(settings.resolvedPomodoroPreset) {
        if (!pomodoroState.isRunning && pomodoroState.preset != settings.resolvedPomodoroPreset) {
            pomodoroState = pomodoroState.selectPreset(settings.resolvedPomodoroPreset)
        }
    }

    val isAodDimmed = isAodSession && !isAodAwake && !hasActiveOverlay
    val isPhotoBackgroundActive = settings.backgroundMode == BackgroundMode.PHOTO && activePhotoFrame != null
    val effectiveShowSeconds = effectiveClockSeconds(settings.showSeconds, effectiveNightMode, isAodDimmed)
    val basePalette = rememberStandByPalette(
        settings = settings,
        isAodDimmed = isAodDimmed,
        accentOverride = previewAccentOverride,
        clockColorOverride = previewClockColorOverride,
        backgroundColorOverride = previewBackgroundOverride,
        nightTintOverride = previewNightTintOverride,
        photoHarmony = activePhotoFrame?.harmony,
        isPhotoActive = isPhotoBackgroundActive,
        isNightActive = effectiveNightMode
    )
    val palette = remember(basePalette) {
        if (basePalette.isNight) {
            basePalette.copy(secondaryText = NightPaletteHelper.softenSecondaryText(basePalette.secondaryText))
        } else basePalette
    }

    val photoLayerAlphaState = animateFloatAsState(
        targetValue = if (isPhotoBackgroundActive && !isAodDimmed) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isAodDimmed) 2600 else 650,
            easing = FastOutSlowInEasing
        ),
        label = "photoLayerAlpha"
    )

    val aodContentAlphaState = animateFloatAsState(
        targetValue = if (isAodDimmed) 0.78f else 1f,
        animationSpec = tween(
            durationMillis = if (isAodDimmed) 2200 else 500,
            easing = FastOutSlowInEasing
        ),
        label = "aodContentAlpha"
    )

    // Keep brightness synchronized with settings, Night Mode 2.0 (9% ceiling), AOD Dim Mode, and live slider/gesture preview
    LaunchedEffect(
        settings.brightnessLevel,
        settings.aodBrightnessLevel,
        effectiveNightMode,
        isAodDimmed,
        isAodSession,
        aodSessionToken,
        previewBrightnessOverride
    ) {
        val nightCap = if (isAodDimmed) 0.05f else 0.09f
        val rawTarget = previewBrightnessOverride ?: when {
            isAodDimmed -> settings.aodBrightnessLevel
            else -> settings.brightnessLevel
        }
        val target = if (effectiveNightMode) minOf(rawTarget, nightCap) else rawTarget
        val start = appliedWindowBrightness
        if (previewBrightnessOverride != null || start == null || abs(target - start) < 0.005f) {
            appliedWindowBrightness = target
            onBrightnessChanged(target)
            return@LaunchedEffect
        }

        val (durationMs, steps) = when {
            isAodDimmed && target < start -> 2400L to 36
            !isAodDimmed && target > start -> 480L to 12
            else -> 420L to 10
        }
        val stepDelayMs = (durationMs / steps).coerceAtLeast(16L)
        for (step in 1..steps) {
            val value = WindowDisplayHelper.interpolateBrightness(
                start = start,
                end = target,
                fraction = step.toFloat() / steps.toFloat()
            )
            appliedWindowBrightness = value
            onBrightnessChanged(value)
            delay(stepDelayMs)
        }
        appliedWindowBrightness = target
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
                    val latestSettings = preferences.settings.value
                    mediaMonitor.refresh()
                    NotificationBadgeStore.setUiVisible(true)
                    val nowTime = LocalDateTime.now()
                    clockState.value = nowTime
                    val scheduled = ClockTicker.isWithinNightSchedule(
                        currentMinuteOfDay = nowTime.hour * 60 + nowTime.minute,
                        startMinuteOfDay = latestSettings.nightScheduleStartMinutes,
                        endMinuteOfDay = latestSettings.nightScheduleEndMinutes
                    )
                    if (scheduled != isScheduledNightNow) {
                        isScheduledNightNow = scheduled
                    }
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

    val pageCount = if (settings.showPomodoroPage) 4 else 3
    val pagerState = rememberPagerState(
        initialPage = settings.defaultPage.coerceIn(0, pageCount - 1),
        pageCount = { pageCount }
    )
    // Keep clock formatting stable during a swipe. Only the settled page drives the timer.
    val tickEverySecond = shouldTickSecondsOnPage(pagerState.settledPage, effectiveShowSeconds)

    // Smart clock loop: pauses completely when backgrounded; ticks per-minute unless seconds visibly shown
    LaunchedEffect(
        tickEverySecond,
        isLifecycleResumed,
        settings.nightScheduleStartMinutes,
        settings.nightScheduleEndMinutes
    ) {
        if (!isLifecycleResumed) return@LaunchedEffect
        while (true) {
            val nowTime = LocalDateTime.now()
            clockState.value = nowTime
            val scheduled = ClockTicker.isWithinNightSchedule(
                currentMinuteOfDay = nowTime.hour * 60 + nowTime.minute,
                startMinuteOfDay = settings.nightScheduleStartMinutes,
                endMinuteOfDay = settings.nightScheduleEndMinutes
            )
            if (scheduled != isScheduledNightNow) {
                isScheduledNightNow = scheduled
            }
            val delayMs = ClockTicker.nextTickDelayMs(
                epochMs = System.currentTimeMillis(),
                tickEverySecond = tickEverySecond
            )
            delay(delayMs)
        }
    }

    // Wall-clock persistent photo slideshow loop (0 idle GPU frames in AOD; catches up immediately on wake)
    val totalPhotoCount = albumInfo?.photoCount ?: photoItems.size
    val slideshowEnabled = settings.backgroundMode == BackgroundMode.PHOTO
    LaunchedEffect(
        photoStore,
        isLifecycleResumed,
        slideshowEnabled,
        isAodDimmed,
        settings.photoIntervalMinutes,
        settings.photoShuffle,
        totalPhotoCount
    ) {
        if (!isLifecycleResumed ||
            !slideshowEnabled ||
            isAodDimmed ||
            settings.photoIntervalMinutes <= 0 ||
            totalPhotoCount <= 1 ||
            photoStore == null
        ) {
            return@LaunchedEffect
        }
        while (isActive) {
            delay(photoStore.remainingSlideshowDelayMs(settings.photoIntervalMinutes))
            photoStore.advanceIfDue(settings.photoIntervalMinutes, shuffle = settings.photoShuffle)
        }
    }

    // Keep the single completion delay active when the host goes into the background.
    LaunchedEffect(pomodoroState.isRunning, pomodoroState.endElapsedMs) {
        if (!pomodoroState.isRunning) return@LaunchedEffect
        val remaining = pomodoroState.remainingMs(SystemClock.elapsedRealtime())
        if (remaining > 0L) {
            delay(remaining)
        }
        val now = SystemClock.elapsedRealtime()
        if (pomodoroState.isRunning && pomodoroState.remainingMs(now) <= 0L) {
            val completedPhase = pomodoroState.phase
            val hadBreak = pomodoroState.preset.hasBreak
            val currentSettings = preferences.settings.value
            val currentStrings = AppStringsProvider.forLanguage(currentSettings.language)
            pomodoroAlertPlayer.playPhaseComplete(
                completedPhase = completedPhase,
                soundEnabled = currentSettings.pomodoroSoundEnabled,
                soundStyle = currentSettings.pomodoroSoundStyle,
                vibrationEnabled = currentSettings.pomodoroVibrationEnabled
            )
            pomodoroState = pomodoroState.advancePhase(
                completedNaturally = true,
                autoStartNext = currentSettings.pomodoroAutoContinue,
                nowElapsedMs = now
            )
            pomodoroBannerText = when {
                completedPhase == PomodoroPhase.FOCUS && !hadBreak -> currentStrings.pomodoro.focusSingleDoneBanner
                completedPhase == PomodoroPhase.FOCUS -> currentStrings.pomodoro.focusDoneBanner
                else -> currentStrings.pomodoro.breakDoneBanner
            }
            pomodoroBannerTrigger++
            if (isAodSession && isLifecycleResumed) {
                isAodAwake = true
                hudTrigger++
            }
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

    LaunchedEffect(showHud, hudTrigger, hasActiveOverlay, isAodSession, isAodAwake) {
        if ((showHud || isAodAwake) && !hasActiveOverlay) {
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
    val onBadgeClick: (NotificationBadgeItem) -> Unit = remember(context) {
        { badge ->
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardLockedForSheet = km?.isKeyguardLocked == true
            isAodAwake = true
            showHud = false
            selectedBadgePkg = badge.packageName
        }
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
    val latestShowSettings by rememberUpdatedState(hasActiveOverlay)
    val latestSettings by rememberUpdatedState(settings)
    val latestExitAction by rememberUpdatedState(
        if (isDreamMode) onExitDream else if (isAodSession) onExitSession else null
    )
    val doubleTapExitEnabled = settings.gesturesEnabled && (isAodSession || isDreamMode)

    CompositionLocalProvider(LocalStrings provides strings) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg)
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
                val deadzonePx = 16.dp.toPx()
                var adjustingAod = false
                var dragBrightness = 0.5f
                var accumulatedDragPx = 0f
                var dragActivated = false
                detectVerticalDragGestures(
                    onDragStart = {
                        if (latestShowSettings) return@detectVerticalDragGestures
                        accumulatedDragPx = 0f
                        dragActivated = false
                        adjustingAod = latestIsAodDimmed
                        dragBrightness = if (adjustingAod) {
                            latestSettings.aodBrightnessLevel
                        } else {
                            latestSettings.brightnessLevel
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (latestShowSettings) return@detectVerticalDragGestures
                        if (!dragActivated) {
                            accumulatedDragPx += dragAmount
                            if (abs(accumulatedDragPx) < deadzonePx) {
                                return@detectVerticalDragGestures
                            }
                            dragActivated = true
                        }
                        val minB = if (adjustingAod) 0.015f else 0.05f
                        val maxB = if (adjustingAod) 0.35f else 1.0f
                        val sensitivityPx = (size.height.toFloat() * 0.72f).coerceAtLeast(240f)
                        val delta = (-dragAmount / sensitivityPx) * (maxB - minB)
                        dragBrightness = (dragBrightness + delta).coerceIn(minB, maxB)
                        previewBrightnessOverride = dragBrightness
                        brightnessHudPercent = (((dragBrightness - minB) / (maxB - minB)) * 100f)
                            .roundToInt()
                            .coerceIn(0, 100)
                        brightnessHudTrigger++
                    },
                    onDragEnd = {
                        if (latestShowSettings || !dragActivated) {
                            previewBrightnessOverride = null
                            return@detectVerticalDragGestures
                        }
                        val finalValue = dragBrightness
                        previewBrightnessOverride = null
                        if (adjustingAod) {
                            preferences.update { it.copy(aodBrightnessLevel = finalValue) }
                        } else {
                            preferences.update { it.copy(brightnessLevel = finalValue) }
                        }
                    },
                    onDragCancel = {
                        dragActivated = false
                        accumulatedDragPx = 0f
                        previewBrightnessOverride = null
                        brightnessHudPercent = null
                    }
                )
            }
    ) {
        // 4-Layer Apple StandBy Optical Depth Photo Backdrop (collapses to pure #000000 in dimmed AOD)
        if (isPhotoBackgroundActive && photoLayerAlphaState.value > 0.005f) {
            val nightPhotoFilter = remember(effectiveNightMode, palette.nightTint) {
                if (effectiveNightMode) {
                    ColorFilter.colorMatrix(
                        NightPaletteHelper.buildMediaColorMatrix(palette.nightTint, alphaScale = 0.90f)
                    )
                } else {
                    null
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = photoLayerAlphaState.value }
            ) {
                Crossfade(
                    targetState = activePhotoFrame,
                    animationSpec = tween(durationMillis = 600),
                    label = "photoCrossfade"
                ) { frame ->
                    if (frame != null) {
                        val baseScrim = (previewPhotoScrimOverride ?: settings.photoScrimAlpha) +
                            frame.harmony.recommendedScrimBoost
                        val effectiveScrim = if (effectiveNightMode) {
                            maxOf(baseScrim, 0.78f).coerceAtMost(0.92f)
                        } else {
                            baseScrim.coerceIn(0.35f, 0.88f)
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            Image(
                                bitmap = frame.bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                colorFilter = nightPhotoFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val parallaxOffset = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                            .coerceIn(0f, (pageCount - 1).toFloat())
                                        scaleX = 1.08f
                                        scaleY = 1.08f
                                        translationX = (-shiftXState.value.toPx() * 0.35f) - (parallaxOffset * 22.dp.toPx())
                                        translationY = -shiftYState.value.toPx() * 0.35f
                                    }
                            )

                            // Multi-zone atmospheric depth vignette: lets center breath while floating typography cleanly
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val radialBrush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = effectiveScrim * 0.54f),
                                        Color.Black.copy(alpha = (effectiveScrim + 0.22f).coerceAtMost(0.94f))
                                    ),
                                    center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.5f),
                                    radius = size.maxDimension * 0.65f
                                )
                                val verticalBrush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = (effectiveScrim * 0.76f).coerceAtMost(0.90f)),
                                        Color.Black.copy(alpha = effectiveScrim * 0.20f),
                                        Color.Black.copy(alpha = (effectiveScrim * 0.82f).coerceAtMost(0.92f))
                                    )
                                )
                                drawRect(brush = radialBrush)
                                drawRect(brush = verticalBrush)
                            }
                        }
                    }
                }
            }
        }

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
                        showSeconds = effectiveShowSeconds,
                        onBadgeClick = onBadgeClick,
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
                        hideBottomStrip = showHud && !hasActiveOverlay,
                        showSeconds = effectiveShowSeconds,
                        onBadgeClick = onBadgeClick,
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
                        isClockVisible = isClockVisible,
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
                        isClockVisible = isClockVisible,
                        onStateChange = { pomodoroState = it },
                        onSelectPreset = { preset ->
                            pomodoroState = pomodoroState.selectPreset(preset)
                            preferences.update { it.copy(pomodoroPresetId = preset.id) }
                        },
                        onToggleSound = {
                            preferences.update { it.copy(pomodoroSoundEnabled = !it.pomodoroSoundEnabled) }
                        },
                        onOpenConfig = {
                            if (isAodSession) isAodAwake = true
                            showHud = false
                            showPomodoroConfig = true
                        }
                    )
                }
            }
        }

        // Transient feedback pill: TopCenter on Split page (empty gap between clock & music), TopStart elsewhere
        val topStartPillText = when {
            brightnessHudPercent != null -> "${strings.brightnessLabel} ${strings.formatPercent(brightnessHudPercent ?: 0)}"
            pomodoroBannerText != null -> pomodoroBannerText
            styleToastLabel != null -> styleToastLabel
            else -> null
        }
        val isSplitPageActive = pagerState.currentPage == 0
        AnimatedVisibility(
            visible = topStartPillText != null && !hasActiveOverlay,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(if (isSplitPageActive) Alignment.TopCenter else Alignment.TopStart)
                .displayCutoutPadding()
                .padding(top = 18.dp, start = if (isSplitPageActive) 0.dp else 22.dp)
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
                        imageVector = when {
                            brightnessHudPercent != null -> Icons.Rounded.BrightnessMedium
                            pomodoroBannerText != null -> Icons.Rounded.NotificationsActive
                            else -> Icons.Rounded.Schedule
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
            visible = showHud && !hasActiveOverlay,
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
                    IconButton(onClick = {
                        preferences.update { it.copy(clockStyle = it.clockStyle.next()) }
                        styleToastLabel = strings.clockStyleLabel(preferences.settings.value.clockStyle)
                        styleToastTrigger++
                        hudTrigger++
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "${strings.clockStylePrefix}: ${strings.clockStyleLabel(settings.clockStyle)}",
                            tint = palette.primaryText
                        )
                    }

                    IconButton(
                        onClick = {
                            if (settings.autoNightScheduleEnabled) {
                                nightModeOverride = !effectiveNightMode
                            } else {
                                preferences.update { it.copy(nightMode = !it.nightMode) }
                            }
                            hudTrigger++
                        }
                    ) {
                        Icon(
                            imageVector = if (effectiveNightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = strings.nightModeDesc,
                            tint = if (effectiveNightMode) palette.accent else palette.primaryText
                        )
                    }

                    IconButton(
                        onClick = {
                            showSettings = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = strings.settingsDesc,
                            tint = palette.primaryText
                        )
                    }

                    val exitAction = if (isDreamMode) onExitDream else if (isAodSession) onExitSession else null
                    if (exitAction != null) {
                        IconButton(onClick = exitAction) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = if (isDreamMode) strings.exitDreamDesc else strings.exitAodDesc,
                                tint = palette.secondaryText
                            )
                        }
                    }
                }
            }
        }

        // Bottom page indicator dots (visible on tap; isolated so pagerState.currentPage never recomposes root)
        AnimatedVisibility(
            visible = showHud && !hasActiveOverlay,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .displayCutoutPadding()
                .padding(bottom = 16.dp)
        ) {
            PageIndicatorPill(pagerState = pagerState, pageCount = pageCount, palette = palette)
        }

        // Calm AMOLED Quick Notification Sheet (opens on tapping any notification icon)
        AnimatedVisibility(
            visible = selectedBadgeItem != null && !showSettings,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180))
        ) {
            selectedBadgeItem?.let { item ->
                NotificationQuickSheet(
                    item = item,
                    palette = palette,
                    isKeyguardLocked = keyguardLockedForSheet,
                    onOpenEntry = { entry ->
                        val openAction = {
                            selectedBadgePkg = null
                            NotificationBadgeStore.openNotification(
                                context = context,
                                key = entry?.key,
                                packageName = item.packageName
                            )
                        }
                        if (keyguardLockedForSheet && onRequestUnlock != null) {
                            onRequestUnlock {
                                keyguardLockedForSheet = false
                                openAction()
                            }
                        } else {
                            openAction()
                        }
                    },
                    onDismissEntry = { key ->
                        NotificationBadgeStore.dismissNotification(key)
                    },
                    onClearAllForApp = {
                        NotificationBadgeStore.dismissPackage(item.packageName)
                        selectedBadgePkg = null
                    },
                    onRequestUnlock = {
                        onRequestUnlock?.invoke {
                            keyguardLockedForSheet = false
                        }
                    },
                    onDismiss = {
                        selectedBadgePkg = null
                    }
                )
            }
        }

        // Settings & Setup Sheet
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200))
        ) {
            StandBySettingsOverlay(
                settings = settings,
                previewAccentColor = previewAccentOverride,
                previewClockColor = previewClockColorOverride,
                previewBackgroundColor = previewBackgroundOverride,
                previewNightTintColor = previewNightTintOverride,
                photoItems = photoItems,
                albumInfo = albumInfo,
                activePhotoId = activePhotoFrame?.id,
                hasNotificationAccess = mediaState.hasPermission,
                hasOverlayAccess = hasOverlayAccess,
                isBatteryUnrestricted = isBatteryUnrestricted,
                isDreamMode = isDreamMode,
                isAodSession = isAodSession,
                isNightActive = effectiveNightMode,
                canAddQuickSettingsTile = SystemSettingsHelper.canRequestAddQuickSettingsTile(),
                quickTileAdded = quickTileAdded,
                updateState = updateState,
                currentAppVersion = updateManager?.currentVersion.orEmpty(),
                onCheckUpdates = if (updateManager != null) {
                    {
                        updateManager.checkForUpdates(
                            skippedVersion = settings.skippedUpdateVersion,
                            manual = true
                        )
                    }
                } else {
                    null
                },
                onOpenAvailableUpdate = if (updateManager != null) {
                    { release ->
                        showSettings = false
                        updateManager.downloadAndInstall(release)
                    }
                } else {
                    null
                },
                onUpdateSettings = { transform ->
                    val before = preferences.settings.value
                    preferences.update(transform)
                    val updated = preferences.settings.value
                    if (before.autoAodEnabled != updated.autoAodEnabled) {
                        onAutoAodEnabledChanged(updated.autoAodEnabled)
                    }
                    if (before.autoCloseOnPortrait != updated.autoCloseOnPortrait) {
                        onAutoCloseOnPortraitChanged(updated.autoCloseOnPortrait)
                    }
                    if (before.language != updated.language) {
                        StandByTileService.requestTileSync(context)
                        StandByAutoTriggerService.refreshLanguage(context)
                    }
                },
                onToggleNightMode = { enabled ->
                    if (settings.autoNightScheduleEnabled) {
                        if (!enabled && settings.nightMode) {
                            preferences.update { it.copy(nightMode = false) }
                        }
                        nightModeOverride = enabled
                    } else {
                        preferences.update { it.copy(nightMode = enabled) }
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
                onAddQuickSettingsTile = {
                    SystemSettingsHelper.requestAddQuickSettingsTile(context) { added ->
                        if (added) quickTileAdded = true
                    }
                },
                onPickPhotos = onPickPhotos,
                onPickAlbum = onPickAlbum,
                onNextPhoto = { photoStore?.advanceNext(shuffle = settings.photoShuffle) },
                onSelectPhoto = { id -> photoStore?.selectPhoto(id) },
                onRemovePhoto = { id -> photoStore?.removePhoto(id) },
                onClearAlbum = { photoStore?.clearAlbum() },
                onClearPhotos = {
                    photoStore?.clearAll()
                    preferences.update { it.copy(backgroundMode = BackgroundMode.SOLID) }
                },
                onPreviewBrightness = { level ->
                    previewBrightnessOverride = level
                },
                onPreviewAccent = { color ->
                    previewAccentOverride = color
                },
                onPreviewClockColor = { color ->
                    previewClockColorOverride = color
                },
                onPreviewBackground = { color ->
                    previewBackgroundOverride = color
                },
                onPreviewPhotoScrim = { scrim ->
                    previewPhotoScrimOverride = scrim
                },
                onPreviewNightTint = { tint ->
                    previewNightTintOverride = tint
                },
                onOpenPomodoroConfig = {
                    showSettings = false
                    showPomodoroConfig = true
                },
                onDismiss = {
                    previewBrightnessOverride = null
                    previewAccentOverride = null
                    previewClockColorOverride = null
                    previewBackgroundOverride = null
                    previewPhotoScrimOverride = null
                    previewNightTintOverride = null
                    showSettings = false
                    showHud = false
                }
            )
        }

        // Pomodoro Duration & Completion Sound Sheet
        AnimatedVisibility(
            visible = showPomodoroConfig && !showSettings,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180))
        ) {
            PomodoroConfigSheet(
                settings = settings,
                palette = palette,
                onTestSound = { style ->
                    pomodoroAlertPlayer.playPreview(style)
                },
                onApply = { focusMinutes, breakMinutes, soundEnabled, soundStyle, vibrationEnabled, autoContinue ->
                    val customPreset = PomodoroPreset.custom(focusMinutes, breakMinutes)
                    preferences.update {
                        it.copy(
                            pomodoroPresetId = PomodoroPreset.CUSTOM_ID,
                            pomodoroCustomFocusMinutes = customPreset.focusMinutes,
                            pomodoroCustomBreakMinutes = customPreset.breakMinutes,
                            pomodoroSoundEnabled = soundEnabled,
                            pomodoroSoundStyle = soundStyle,
                            pomodoroVibrationEnabled = vibrationEnabled,
                            pomodoroAutoContinue = autoContinue
                        )
                    }
                    pomodoroState = pomodoroState.selectPreset(customPreset)
                    showPomodoroConfig = false
                },
                onDismiss = { showPomodoroConfig = false }
            )
        }

        // First-launch onboarding welcome & optional setup card
        AnimatedVisibility(
            visible = showOnboarding,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(200))
        ) {
            OnboardingOverlay(
                selectedLanguage = settings.language,
                accent = palette.accent,
                hasOverlayAccess = hasOverlayAccess,
                hasNotificationAccess = mediaState.hasPermission,
                isBatteryUnrestricted = isBatteryUnrestricted,
                onLanguageSelected = { lang ->
                    preferences.update { it.copy(language = lang) }
                    StandByTileService.requestTileSync(context)
                    StandByAutoTriggerService.refreshLanguage(context)
                },
                onOpenOverlaySettings = {
                    SystemSettingsHelper.openOverlayPermissionSettings(context)
                },
                onOpenNotificationSettings = {
                    SystemSettingsHelper.openNotificationListenerSettings(context)
                },
                onOpenBatterySettings = {
                    SystemSettingsHelper.openBatteryOptimizationSettings(context)
                },
                onComplete = {
                    preferences.update { it.copy(onboardingCompleted = true) }
                }
            )
        }

        // In-app GitHub self-updater modal (shown over normal hub when an update is ready or downloading)
        AnimatedVisibility(
            visible = showUpdatePrompt,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(200))
        ) {
            UpdatePromptOverlay(
                state = updateState,
                currentVersion = updateManager?.currentVersion.orEmpty(),
                accent = palette.accent,
                onUpdateNow = { release ->
                    showSettings = false
                    updateManager?.downloadAndInstall(release)
                },
                onDismiss = { updateManager?.dismissPromptForSession() },
                onSkipUntilNextVersion = { version ->
                    preferences.update { it.copy(skippedUpdateVersion = version) }
                    updateManager?.dismissPromptForSession()
                },
                onGrantInstallPermission = { updateManager?.openInstallPermissionSettings() },
                onReopenInstaller = { updateManager?.reopenInstaller() },
                onCancel = { updateManager?.cancelDownload() }
            )
        }
    }
    }
}

@Composable
private fun PageIndicatorPill(
    pagerState: PagerState,
    pageCount: Int,
    palette: StandByPalette
) {
    val strings = LocalStrings.current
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
                text = strings.pageLabels[currentPage],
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
    onBadgeClick: (NotificationBadgeItem) -> Unit,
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
    val isCircularClock = settings.clockStyle == ClockStyle.ANALOG ||
        settings.clockStyle == ClockStyle.ORBITAL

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
            // Left Widget: AMOLED Clock (circular faces centered cleanly) + Battery/Alarm + Clickable Badges
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = if (isCircularClock) Alignment.CenterHorizontally else Alignment.Start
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
                    centered = isCircularClock
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BatteryPill(
                        battery = battery,
                        palette = palette,
                        compact = alarm.triggerTimeMs != null,
                        isAodDimmed = isAodDimmed
                    )
                    AlarmPill(
                        alarm = alarm,
                        use24Hour = settings.use24Hour,
                        clockState = clockState,
                        palette = palette,
                        isActive = isClockVisible
                    )
                }
                if (badges.items.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    NotificationBadgesRow(
                        badges = badges,
                        palette = palette,
                        onBadgeClick = onBadgeClick
                    )
                }
            }

            // Right Widget: Live Music Card while playing, calm Minimal Monthly Calendar when idle
            if (media.hasActiveSession) {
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
                        .fillMaxHeight(0.78f)
                )
            } else {
                MinimalCalendarCard(
                    clockState = clockState,
                    palette = palette,
                    isAodDimmed = isAodDimmed,
                    hasMediaPermission = media.hasPermission,
                    onRequestPermission = onRequestPermission,
                    isActive = isClockVisible,
                    modifier = Modifier
                        .weight(0.96f)
                        .fillMaxHeight(0.78f)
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
                    BatteryPill(
                        battery = battery,
                        palette = palette,
                        compact = alarm.triggerTimeMs != null,
                        isAodDimmed = isAodDimmed
                    )
                    AlarmPill(
                        alarm = alarm,
                        use24Hour = settings.use24Hour,
                        clockState = clockState,
                        palette = palette,
                        isActive = isClockVisible
                    )
                }
                if (badges.items.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    NotificationBadgesRow(
                        badges = badges,
                        palette = palette,
                        onBadgeClick = onBadgeClick
                    )
                }
            }

            if (media.hasActiveSession) {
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
            } else {
                MinimalCalendarCard(
                    clockState = clockState,
                    palette = palette,
                    isAodDimmed = isAodDimmed,
                    hasMediaPermission = media.hasPermission,
                    onRequestPermission = onRequestPermission,
                    isActive = isClockVisible,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                )
            }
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
    onBadgeClick: (NotificationBadgeItem) -> Unit,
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
                vertical = (metrics.verticalPaddingDp * 0.72f).dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Whisper-minimal frameless top strip: Date • Battery • Next Alarm (zero heavy chrome competing with clock)
        WhisperMinimalStatusStrip(
            clockState = clockState,
            battery = battery,
            alarm = alarm,
            use24Hour = settings.use24Hour,
            palette = palette,
            isActive = isClockVisible
        )

        // Giant Center Clock (commands the screen like iPhone StandBy; date already in top strip)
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
            showDate = settings.clockStyle == com.standby.amoled.data.ClockStyle.ANALOG ||
                settings.clockStyle == com.standby.amoled.data.ClockStyle.ORBITAL,
            showSeconds = showSeconds,
            centered = true
        )

        // Bottom strip: smoothly fades while bottom PageIndicatorPill is shown so they never overlap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .graphicsLayer { alpha = bottomStripAlphaState.value },
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (media.hasActiveSession) {
                CompactNowPlayingPill(
                    media = media,
                    palette = palette,
                    onPlayPause = onPlayPause,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (badges.items.isNotEmpty()) {
                NotificationBadgesRow(
                    badges = badges,
                    palette = palette,
                    onBadgeClick = onBadgeClick
                )
            }
        }
    }
}
