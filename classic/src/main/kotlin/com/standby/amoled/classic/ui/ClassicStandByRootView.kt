package com.standby.amoled.classic.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.standby.amoled.classic.core.ClassicBackgroundMode
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.core.ClassicClockStyle
import com.standby.amoled.classic.core.ClassicLanguage
import com.standby.amoled.classic.core.ClassicPreferences
import com.standby.amoled.classic.core.ClassicSettings
import com.standby.amoled.classic.core.ClassicStringsProvider
import com.standby.amoled.classic.core.PomodoroPhase
import com.standby.amoled.classic.core.PomodoroPreset
import com.standby.amoled.classic.core.PomodoroState
import com.standby.amoled.classic.service.ClassicBadgeRegistry
import com.standby.amoled.classic.service.ClassicBadgeSummary
import com.standby.amoled.classic.system.ClassicAlarmMonitor
import com.standby.amoled.classic.system.ClassicBatteryInfo
import com.standby.amoled.classic.system.ClassicBatteryMonitor
import com.standby.amoled.classic.system.ClassicDeviceQueries
import com.standby.amoled.classic.system.ClassicMediaBridge
import com.standby.amoled.classic.system.ClassicMediaInfo
import com.standby.amoled.classic.system.ClassicNextAlarm
import com.standby.amoled.classic.system.ClassicPhotoFrame
import com.standby.amoled.classic.system.ClassicPhotoStore
import com.standby.amoled.classic.system.ClassicPomodoroAudio
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Main root View for both [ClassicMainActivity] and [ClassicDreamService].
 * Features 4 AMOLED pages, 8 clock faces, 3-tab Color Studio, RAM-safe photo frame backdrop,
 * smooth Night Mode & brightness transitions, clickable notification quick sheet,
 * minute-aligned clock ticks, and global Pomodoro audio/vibration alerts.
 */
class ClassicStandByRootView(
    context: Context,
    private val preferences: ClassicPreferences,
    private val photoStore: ClassicPhotoStore?,
    private val isDreamMode: Boolean,
    private val onBrightnessChanged: (Float) -> Unit,
    private val onPickPhotos: (() -> Unit)? = null,
    private val onPickAlbum: (() -> Unit)? = null,
    private val onExitDream: (() -> Unit)? = null
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val fonts = ClassicFonts(context)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var settings = preferences.current
    private var isScheduledNightNow = computeScheduledNightNow(settings)
    private var nightModeOverride: Boolean? = null
    private var effectiveNightMode = resolveNightEffective()

    private var previewAccentOverride: Int? = null
    private var previewClockColorOverride: Int? = null
    private var previewBackgroundOverride: Int? = null
    private var previewPhotoScrimOverride: Float? = null
    private var previewNightTintOverride: Int? = null
    private var previewBrightness: Float? = null

    private var activePhotoFrame: ClassicPhotoFrame? = photoStore?.currentFrame
    private var palette = computeTargetPalette()
    private var appliedBrightness: Float? = null

    private var batteryInfo = ClassicBatteryInfo()
    private var mediaInfo = ClassicMediaInfo()
    private var badgeSummary = ClassicBadgeSummary()
    private var nextAlarm: ClassicNextAlarm? = null
    private var lastAlarmQueryMinuteKey: Long = -1L
    private var pomodoroState = PomodoroState(
        preset = settings.resolvedPomodoroPreset,
        pausedRemainingMs = settings.resolvedPomodoroPreset.focusDurationMs
    )
    private var shiftStep = 0
    private var showHud = false
    private var showSettings = false
    private var showPomodoroConfig = false
    private var selectedBadgePkg: String? = null
    private var isResumed = false

    private var themeAnimator: ValueAnimator? = null
    private var photoFadeAnimator: ValueAnimator? = null

    private val pomodoroAudio = ClassicPomodoroAudio(context)
    private val alarmMonitor = ClassicAlarmMonitor(context) {
        if (isResumed) {
            refreshNextAlarm(force = true)
            refreshStatusWidgets()
        }
    }
    private val batteryMonitor = ClassicBatteryMonitor(context) { info ->
        batteryInfo = info
        refreshStatusWidgets()
    }
    private val mediaBridge = ClassicMediaBridge(context) { info ->
        mediaInfo = info
        refreshMusicWidgets()
    }
    private val badgeListener: (ClassicBadgeSummary) -> Unit = { summary ->
        badgeSummary = summary
        refreshStatusWidgets()
        refreshNotificationSheetIfVisible()
    }

    // Photo backdrop layer behind pager
    private val photoBackdropContainer = FrameLayout(context).apply { visibility = View.GONE }
    private val photoImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
    }
    private val photoVignetteView = PhotoVignetteView(context)

    // Core UI containers
    private val pager = ClassicPagerView(context)
    private val splitPage = FrameLayout(context)
    private val giantPage = FrameLayout(context)
    private val musicPage = FrameLayout(context)
    private val pomodoroView: ClassicPomodoroView

    // Shared clock & widget views
    private val splitClock = ClassicClockView(context, fonts).apply { isCompact = true }
    private val giantClock = ClassicClockView(context, fonts).apply { isCompact = false }
    private val splitBatteryPill = TextView(context)
    private val splitAlarmPill = TextView(context)
    private val splitBadgesRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val giantTopStrip = TextView(context)
    private val giantBottomBadgesRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }
    private val splitCalendar: ClassicCalendarView
    private val splitMusicCard = LinearLayout(context)

    // Split music subviews
    private val splitMusicArt = ImageView(context)
    private val splitMusicTitle = TextView(context)
    private val splitMusicArtist = TextView(context)
    private val splitMusicProgress = MediaProgressBarView(context)
    private val splitMusicPrev = ClassicPomodoroView.VectorControlView(context, ClassicPomodoroView.VectorIconType.PREV)
    private val splitMusicPlay = ClassicPomodoroView.VectorControlView(context, ClassicPomodoroView.VectorIconType.PLAY)
    private val splitMusicNext = ClassicPomodoroView.VectorControlView(context, ClassicPomodoroView.VectorIconType.NEXT)

    // Spotlight music subviews
    private val spotArtView = ImageView(context)
    private val spotTitleView = TextView(context)
    private val spotArtistView = TextView(context)
    private val spotSubHintView = TextView(context)
    private val spotProgressBar = MediaProgressBarView(context)
    private val spotActionBtn = TextView(context)
    private val spotControlsRow = LinearLayout(context)
    private val spotPrevBtn = ClassicPomodoroView.VectorControlView(context, ClassicPomodoroView.VectorIconType.PREV)
    private val spotPlayBtn = ClassicPomodoroView.VectorControlView(context, ClassicPomodoroView.VectorIconType.PLAY)
    private val spotNextBtn = ClassicPomodoroView.VectorControlView(context, ClassicPomodoroView.VectorIconType.NEXT)

    // HUD & Overlays
    private val topToastPill = TextView(context)
    private val topHudBar = LinearLayout(context)
    private val hudStyleBtn = TextView(context)
    private val hudNightBtn = TextView(context)
    private val hudSettingsBtn = TextView(context)
    private val hudCloseBtn = TextView(context)
    private val bottomPagePill = LinearLayout(context)
    private val settingsOverlay: ClassicSettingsOverlay
    private val pomodoroConfigSheet: ClassicPomodoroConfigSheet
    private val notificationSheet: ClassicNotificationSheet
    private val onboardingOverlay: ClassicOnboardingOverlay

    // Runnables
    private val clockTickRunnable = object : Runnable {
        override fun run() {
            if (!isResumed) return
            val nowMs = System.currentTimeMillis()
            updateClockFacesTime(nowMs)

            val scheduledNow = computeScheduledNightNow(settings)
            if (scheduledNow != isScheduledNightNow) {
                isScheduledNightNow = scheduledNow
                nightModeOverride = null
                refreshEffectiveNightAndAnimate(animate = true)
            }

            val minuteKey = nowMs / 60_000L
            if (minuteKey != lastAlarmQueryMinuteKey) {
                lastAlarmQueryMinuteKey = minuteKey
                refreshNextAlarm(force = false)
                refreshStatusWidgets()
            }
            val delayMs = ClassicClockMath.nextTickDelayMs(
                nowMs,
                tickEverySecond = shouldTickEverySecond()
            )
            mainHandler.postDelayed(this, delayMs)
        }
    }

    private val burnInRunnable = object : Runnable {
        override fun run() {
            if (!isResumed || !settings.burnInProtection) return
            shiftStep = (shiftStep + 1) % 12
            pager.translationX = ClassicClockMath.BURN_IN_X[shiftStep] * density
            pager.translationY = ClassicClockMath.BURN_IN_Y[shiftStep] * density
            mainHandler.postDelayed(this, 60_000L)
        }
    }

    private val slideshowRunnable = object : Runnable {
        override fun run() {
            if (!isResumed) return
            photoStore?.advanceNext(shuffle = settings.photoShuffle)
        }
    }

    private val mediaProgressRunnable = object : Runnable {
        override fun run() {
            if (!isResumed || !mediaInfo.isPlaying || mediaInfo.durationMs <= 0L) return
            val activePage = pager.currentPage
            if (activePage != 0 && activePage != 2) return
            val pos = mediaInfo.currentPositionMs(SystemClock.elapsedRealtime())
            splitMusicProgress.updateProgress(pos, mediaInfo.durationMs)
            spotProgressBar.updateProgress(pos, mediaInfo.durationMs)
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    private val hudAutoHideRunnable = Runnable {
        showHud = false
        syncHudVisibility()
    }

    private val toastHideRunnable = Runnable {
        topToastPill.visibility = View.GONE
    }

    private val pomodoroCompleteRunnable = Runnable {
        val now = SystemClock.elapsedRealtime()
        if (!pomodoroState.isRunning || pomodoroState.remainingMs(now) > 0L) return@Runnable
        val completedPhase = pomodoroState.phase
        val hadBreak = pomodoroState.preset.hasBreak
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        pomodoroAudio.playPhaseComplete(
            completedPhase = completedPhase,
            soundEnabled = settings.pomodoroSoundEnabled,
            soundStyle = settings.pomodoroSoundStyle,
            vibrationEnabled = settings.pomodoroVibrationEnabled
        )
        pomodoroState = pomodoroState.advancePhase(
            completedNaturally = true,
            autoStartNext = settings.pomodoroAutoContinue,
            nowElapsedMs = now
        )
        val banner = when {
            completedPhase == PomodoroPhase.FOCUS && !hadBreak -> strings.focusSingleDoneBanner
            completedPhase == PomodoroPhase.FOCUS -> strings.focusDoneBanner
            else -> strings.breakDoneBanner
        }
        showBannerToast(banner, durationMs = 4_500L)
        bindPomodoroPage()
        schedulePomodoroCompletion()
    }

    private var dragStarted = false
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragBrightness = settings.brightnessLevel
    private val tapDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (hasActiveOverlay()) return false
            showHud = !showHud
            syncHudVisibility()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (settings.gesturesEnabled && isDreamMode && !hasActiveOverlay()) {
                onExitDream?.invoke()
                return true
            }
            return false
        }
    })

    init {
        setBackgroundColor(palette.screenBg)

        photoBackdropContainer.addView(photoImageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        photoBackdropContainer.addView(photoVignetteView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(photoBackdropContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        splitCalendar = ClassicCalendarView(context) {
            ClassicDeviceQueries.openNotificationAccessSettings(context)
        }
        pomodoroView = ClassicPomodoroView(
            context = context,
            fonts = fonts,
            onStateChange = { next ->
                pomodoroState = next
                bindPomodoroPage()
                schedulePomodoroCompletion()
            },
            onSelectPreset = { preset ->
                pomodoroState = pomodoroState.selectPreset(preset)
                updateSettings { it.copy(pomodoroPresetId = preset.id) }
                schedulePomodoroCompletion()
            },
            onToggleSound = {
                updateSettings { it.copy(pomodoroSoundEnabled = !it.pomodoroSoundEnabled) }
            },
            onOpenConfig = {
                showHud = false
                syncHudVisibility()
                openPomodoroConfig()
            }
        )

        settingsOverlay = ClassicSettingsOverlay(
            context = context,
            onUpdateSettings = { transform -> updateSettings(transform) },
            onToggleNightMode = { enabled -> toggleNightMode(enabled) },
            onPreviewBrightness = { raw ->
                previewBrightness = raw
                applyEffectiveBrightness(animate = false)
            },
            onPreviewAccent = { c ->
                previewAccentOverride = c
                applyPaletteImmediately()
            },
            onPreviewClockColor = { c ->
                previewClockColorOverride = c
                applyPaletteImmediately()
            },
            onPreviewBackground = { c ->
                previewBackgroundOverride = c
                applyPaletteImmediately()
            },
            onPreviewPhotoScrim = { s ->
                previewPhotoScrimOverride = s
                refreshPhotoBackdrop(animateFade = false)
            },
            onPreviewNightTint = { nt ->
                previewNightTintOverride = nt
                applyPaletteImmediately()
            },
            onPickPhotos = onPickPhotos,
            onPickAlbum = onPickAlbum,
            onNextPhoto = { photoStore?.advanceNext(settings.photoShuffle) },
            onClearPhotos = {
                photoStore?.clearAll()
                updateSettings { it.copy(backgroundMode = ClassicBackgroundMode.SOLID) }
            },
            onOpenNotificationSettings = { ClassicDeviceQueries.openNotificationAccessSettings(context) },
            onOpenDreamSettings = { ClassicDeviceQueries.openDreamSettings(context) },
            onOpenPomodoroConfig = {
                showSettings = false
                settingsOverlay.visibility = View.GONE
                openPomodoroConfig()
            },
            onDismiss = { closeSettingsOverlay() }
        ).apply { visibility = View.GONE }

        pomodoroConfigSheet = ClassicPomodoroConfigSheet(
            context = context,
            onTestSound = { style -> pomodoroAudio.playPreview(style) },
            onApply = { focusMin, breakMin, soundOn, style, vibOn, autoNext ->
                val custom = PomodoroPreset.custom(focusMin, breakMin)
                updateSettings {
                    it.copy(
                        pomodoroPresetId = PomodoroPreset.CUSTOM_ID,
                        pomodoroCustomFocusMinutes = custom.focusMinutes,
                        pomodoroCustomBreakMinutes = custom.breakMinutes,
                        pomodoroSoundEnabled = soundOn,
                        pomodoroSoundStyle = style,
                        pomodoroVibrationEnabled = vibOn,
                        pomodoroAutoContinue = autoNext
                    )
                }
                pomodoroState = pomodoroState.selectPreset(custom)
                bindPomodoroPage()
                schedulePomodoroCompletion()
                showPomodoroConfig = false
                pomodoroConfigSheet.visibility = View.GONE
            },
            onDismiss = {
                showPomodoroConfig = false
                pomodoroConfigSheet.visibility = View.GONE
            }
        ).apply { visibility = View.GONE }

        notificationSheet = ClassicNotificationSheet(
            context = context,
            onOpenEntry = { entry, pkg ->
                selectedBadgePkg = null
                notificationSheet.visibility = View.GONE
                ClassicBadgeRegistry.openNotification(context, entry, pkg)
            },
            onDismissEntry = { entry -> ClassicBadgeRegistry.dismissEntry(entry) },
            onClearAllForApp = { pkg ->
                ClassicBadgeRegistry.dismissPackage(pkg)
                selectedBadgePkg = null
                notificationSheet.visibility = View.GONE
            },
            onDismiss = {
                selectedBadgePkg = null
                notificationSheet.visibility = View.GONE
            }
        ).apply { visibility = View.GONE }

        onboardingOverlay = ClassicOnboardingOverlay(
            context = context,
            onSelectLanguage = { lang -> updateSettings { it.copy(language = lang) } },
            onOpenNotificationSettings = { ClassicDeviceQueries.openNotificationAccessSettings(context) },
            onOpenDreamSettings = { ClassicDeviceQueries.openDreamSettings(context) },
            onComplete = {
                updateSettings { it.copy(onboardingCompleted = true) }
            }
        ).apply { visibility = View.GONE }

        setupMusicControls()
        buildAllPages()
        syncPagerPages()
        buildHudViews()

        pager.onPageSelected = { page ->
            if (settings.defaultPage != page) {
                preferences.update { it.copy(defaultPage = page) }
                settings = preferences.current
            }
            refreshBottomPageDots()
            bindPomodoroPage()
            syncMediaProgressTicker()
            if (isResumed && settings.showSeconds) {
                mainHandler.removeCallbacks(clockTickRunnable)
                clockTickRunnable.run()
            }
            if (showHud) scheduleHudAutoHide()
        }
        pager.setCurrentPage(settings.defaultPage.coerceIn(0, pager.childCount - 1), smooth = false)

        addView(pager, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(topToastPill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            setMargins((18f * density).toInt(), (14f * density).toInt(), (18f * density).toInt(), 0)
        })
        addView(topHudBar, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            setMargins((18f * density).toInt(), (14f * density).toInt(), (18f * density).toInt(), 0)
        })
        addView(bottomPagePill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (14f * density).toInt()
        })
        addView(notificationSheet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(settingsOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(pomodoroConfigSheet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(onboardingOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        applyAllThemeAndState(animateTheme = false)
    }

    fun onPhotoFrameUpdated(frame: ClassicPhotoFrame?) {
        activePhotoFrame = frame
        refreshPhotoBackdrop(animateFade = true)
        if (settings.photoAutoColor && settings.backgroundMode == ClassicBackgroundMode.PHOTO) {
            refreshEffectiveNightAndAnimate(animate = true)
        }
        if (showSettings) {
            settingsOverlay.bind(
                settings = settings,
                hasNotifPermission = mediaInfo.hasPermission,
                isNightActive = effectiveNightMode,
                photoCount = photoStore?.photoCount ?: 0,
                albumName = photoStore?.activeAlbumName
            )
        }
        scheduleSlideshow()
    }

    fun onHostResume() {
        isResumed = true
        batteryMonitor.start()
        alarmMonitor.start()
        mediaBridge.start()
        ClassicBadgeRegistry.addListener(badgeListener)
        photoStore?.refreshAlbumIfStale()
        photoStore?.advanceIfDue(settings.photoIntervalMinutes, settings.photoShuffle)
        refreshNextAlarm(force = true)
        isScheduledNightNow = computeScheduledNightNow(settings)
        effectiveNightMode = resolveNightEffective()
        palette = computeTargetPalette()
        applyAllThemeAndState(animateTheme = false)
        restartTimers()
        syncOnboardingVisibility()
    }

    fun onHostPause() {
        isResumed = false
        themeAnimator?.cancel()
        photoFadeAnimator?.cancel()
        mainHandler.removeCallbacks(clockTickRunnable)
        mainHandler.removeCallbacks(burnInRunnable)
        mainHandler.removeCallbacks(hudAutoHideRunnable)
        mainHandler.removeCallbacks(slideshowRunnable)
        mainHandler.removeCallbacks(mediaProgressRunnable)
        batteryMonitor.stop()
        alarmMonitor.stop()
        mediaBridge.stop()
        ClassicBadgeRegistry.removeListener(badgeListener)
    }

    fun onHostDestroy() {
        onHostPause()
        mainHandler.removeCallbacks(pomodoroCompleteRunnable)
        mainHandler.removeCallbacks(toastHideRunnable)
        mediaBridge.release()
        pomodoroAudio.release()
    }

    fun handleBackPressed(): Boolean {
        if (showPomodoroConfig) {
            showPomodoroConfig = false
            pomodoroConfigSheet.visibility = View.GONE
            return true
        }
        if (showSettings) {
            closeSettingsOverlay()
            return true
        }
        if (selectedBadgePkg != null) {
            selectedBadgePkg = null
            notificationSheet.visibility = View.GONE
            return true
        }
        return false
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        buildAllPages()
        applyAllThemeAndState(animateTheme = false)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (hasActiveOverlay()) return false
        tapDetector.onTouchEvent(ev)
        if (!settings.gesturesEnabled) return super.onInterceptTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragStartX = ev.x
                dragStartY = ev.y
                dragStarted = false
                dragBrightness = settings.brightnessLevel
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - dragStartX)
                val dy = abs(ev.y - dragStartY)
                if (dy > 22f * density && dy > dx * 1.4f) {
                    dragStarted = true
                    return true
                }
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (hasActiveOverlay()) return super.onTouchEvent(event)
        tapDetector.onTouchEvent(event)
        if (!settings.gesturesEnabled) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dy = dragStartY - event.y
                if (!dragStarted && abs(dy) > 22f * density) {
                    dragStarted = true
                    dragStartY = event.y
                    dragBrightness = settings.brightnessLevel
                }
                if (dragStarted) {
                    val delta = (dy / (height.coerceAtLeast(300) * 0.70f)) * (1f - ClassicSettings.MIN_BRIGHTNESS)
                    val nextB = (dragBrightness + delta).coerceIn(ClassicSettings.MIN_BRIGHTNESS, 1f)
                    previewBrightness = nextB
                    applyEffectiveBrightness(animate = false)
                    val pct = (((nextB - ClassicSettings.MIN_BRIGHTNESS) /
                        (1f - ClassicSettings.MIN_BRIGHTNESS)) * 100f).roundToInt().coerceIn(0, 100)
                    val strings = ClassicStringsProvider.forLanguage(settings.language)
                    showBannerToast("${strings.brightnessLabel} ${strings.formatPercent(pct)}", durationMs = 1_200L)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragStarted) {
                    val committed = previewBrightness
                    previewBrightness = null
                    dragStarted = false
                    if (committed != null) {
                        updateSettings { it.copy(brightnessLevel = committed) }
                    }
                    return true
                }
            }
        }
        return true
    }

    private fun hasActiveOverlay(): Boolean =
        showSettings || showPomodoroConfig || selectedBadgePkg != null ||
            (onboardingOverlay.visibility == View.VISIBLE)

    private fun openPomodoroConfig() {
        showPomodoroConfig = true
        pomodoroConfigSheet.openWith(settings)
        pomodoroConfigSheet.visibility = View.VISIBLE
    }

    private fun closeSettingsOverlay() {
        previewBrightness = null
        previewAccentOverride = null
        previewClockColorOverride = null
        previewBackgroundOverride = null
        previewPhotoScrimOverride = null
        previewNightTintOverride = null
        showSettings = false
        settingsOverlay.visibility = View.GONE
        refreshEffectiveNightAndAnimate(animate = false)
    }

    private fun toggleNightMode(enabled: Boolean) {
        if (settings.autoNightScheduleEnabled) {
            if (!enabled && settings.nightMode) {
                preferences.update { it.copy(nightMode = false) }
                settings = preferences.current
            }
            nightModeOverride = enabled
            refreshEffectiveNightAndAnimate(animate = true)
        } else {
            updateSettings { it.copy(nightMode = enabled) }
        }
    }

    private fun updateSettings(transform: (ClassicSettings) -> ClassicSettings) {
        val prev = settings
        settings = preferences.update(transform)
        if (prev.autoNightScheduleEnabled != settings.autoNightScheduleEnabled ||
            prev.nightScheduleStartMinutes != settings.nightScheduleStartMinutes ||
            prev.nightScheduleEndMinutes != settings.nightScheduleEndMinutes ||
            prev.nightMode != settings.nightMode
        ) {
            isScheduledNightNow = computeScheduledNightNow(settings)
            nightModeOverride = null
        }
        if (prev.showPomodoroPage != settings.showPomodoroPage) {
            syncPagerPages()
        }
        if (!pomodoroState.isRunning && settings.resolvedPomodoroPreset != pomodoroState.preset) {
            pomodoroState = pomodoroState.selectPreset(settings.resolvedPomodoroPreset)
        }

        val nightChanged = (effectiveNightMode != resolveNightEffective()) || (prev.nightMode != settings.nightMode)
        if (prev.use24Hour != settings.use24Hour ||
            prev.language != settings.language ||
            prev.showNextAlarm != settings.showNextAlarm
        ) {
            refreshNextAlarm(force = true)
        }
        refreshEffectiveNightAndAnimate(animate = nightChanged)

        if (prev.showSeconds != settings.showSeconds || prev.burnInProtection != settings.burnInProtection) {
            restartTimers()
        }
        if (prev.photoIntervalMinutes != settings.photoIntervalMinutes ||
            prev.photoShuffle != settings.photoShuffle ||
            prev.backgroundMode != settings.backgroundMode
        ) {
            scheduleSlideshow()
        }
        syncOnboardingVisibility()
    }

    private fun resolveNightEffective(): Boolean {
        return ClassicClockMath.resolveEffectiveNightMode(
            manualNightMode = settings.nightMode,
            autoScheduleEnabled = settings.autoNightScheduleEnabled,
            isScheduledNightNow = isScheduledNightNow,
            manualOverride = nightModeOverride
        )
    }

    private fun computeTargetPalette(): ClassicPalette {
        val photoAccent = if (settings.backgroundMode == ClassicBackgroundMode.PHOTO &&
            settings.photoAutoColor &&
            activePhotoFrame != null
        ) {
            activePhotoFrame?.harmonyAccentColor
        } else {
            null
        }
        return ClassicPalette.from(
            settings = settings,
            isNightEffective = effectiveNightMode,
            accentOverride = previewAccentOverride,
            clockColorOverride = previewClockColorOverride,
            bgOverride = previewBackgroundOverride,
            nightTintOverride = previewNightTintOverride,
            photoAccentOverride = photoAccent
        )
    }

    private fun applyPaletteImmediately() {
        themeAnimator?.cancel()
        effectiveNightMode = resolveNightEffective()
        palette = computeTargetPalette()
        applyAllThemeAndState(animateTheme = false)
    }

    /**
     * Smoothly interpolates all AMOLED colors and window brightness over 550ms using ValueAnimator,
     * then stops completely so idle GPU frames drop back to 0.
     */
    private fun refreshEffectiveNightAndAnimate(animate: Boolean) {
        val prevNight = effectiveNightMode
        effectiveNightMode = resolveNightEffective()
        val targetPalette = computeTargetPalette()
        val targetBrightness = computeTargetBrightness()

        if (!animate || !isResumed) {
            themeAnimator?.cancel()
            palette = targetPalette
            applyAllThemeAndState(animateTheme = false)
            if (prevNight != effectiveNightMode && isResumed && settings.showSeconds) {
                mainHandler.removeCallbacks(clockTickRunnable)
                clockTickRunnable.run()
            }
            return
        }

        val startPalette = palette
        val startBrightness = appliedBrightness ?: targetBrightness
        themeAnimator?.cancel()
        themeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 550L
            interpolator = AccelerateDecelerateInterpolator()
            var cancelled = false
            addUpdateListener { anim ->
                val frac = anim.animatedValue as Float
                palette = ClassicPalette.lerp(startPalette, targetPalette, frac)
                val b = startBrightness + (targetBrightness - startBrightness) * frac
                appliedBrightness = b
                onBrightnessChanged(b)
                applyThemeColorsFast()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) {
                        palette = targetPalette
                        appliedBrightness = targetBrightness
                        onBrightnessChanged(targetBrightness)
                        applyThemeColorsOnly()
                    }
                }
            })
            start()
        }
        applyAllThemeAndState(animateTheme = true)
        if (prevNight != effectiveNightMode && isResumed && settings.showSeconds) {
            mainHandler.removeCallbacks(clockTickRunnable)
            clockTickRunnable.run()
        }
    }

    private fun computeTargetBrightness(): Float {
        val raw = (previewBrightness ?: settings.brightnessLevel).coerceIn(ClassicSettings.MIN_BRIGHTNESS, 1f)
        return if (effectiveNightMode) minOf(raw, ClassicSettings.NIGHT_BRIGHTNESS_CEILING) else raw
    }

    private fun applyEffectiveBrightness(animate: Boolean) {
        val target = computeTargetBrightness()
        if (!animate) {
            appliedBrightness = target
            onBrightnessChanged(target)
        }
    }

    private fun effectiveShowSeconds(): Boolean =
        ClassicClockMath.effectiveClockSeconds(settings.showSeconds, effectiveNightMode)

    private fun shouldTickEverySecond(): Boolean {
        val page = pager.currentPage
        return effectiveShowSeconds() && (page == 0 || page == 1)
    }

    private fun refreshNextAlarm(force: Boolean) {
        if (force) {
            lastAlarmQueryMinuteKey = System.currentTimeMillis() / 60_000L
        }
        if (!settings.showNextAlarm) {
            nextAlarm = null
            return
        }
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        nextAlarm = ClassicDeviceQueries.queryNextAlarm(
            context = context,
            use24Hour = settings.use24Hour,
            amLabel = strings.amLabel,
            pmLabel = strings.pmLabel
        )
    }

    private fun restartTimers() {
        mainHandler.removeCallbacks(clockTickRunnable)
        mainHandler.removeCallbacks(burnInRunnable)
        if (!isResumed) return
        clockTickRunnable.run()
        if (settings.burnInProtection) {
            mainHandler.postDelayed(burnInRunnable, 60_000L)
        } else {
            shiftStep = 0
            pager.translationX = 0f
            pager.translationY = 0f
        }
        schedulePomodoroCompletion()
        scheduleSlideshow()
        syncMediaProgressTicker()
    }

    private fun schedulePomodoroCompletion() {
        mainHandler.removeCallbacks(pomodoroCompleteRunnable)
        if (!pomodoroState.isRunning) return
        val remaining = pomodoroState.remainingMs(SystemClock.elapsedRealtime())
        mainHandler.postDelayed(pomodoroCompleteRunnable, remaining.coerceAtLeast(1L))
    }

    private fun scheduleSlideshow() {
        mainHandler.removeCallbacks(slideshowRunnable)
        if (!isResumed ||
            settings.backgroundMode != ClassicBackgroundMode.PHOTO ||
            activePhotoFrame == null ||
            settings.photoIntervalMinutes <= 0 ||
            (photoStore?.photoCount ?: 0) <= 1 ||
            photoStore == null
        ) {
            return
        }
        val delayMs = photoStore.remainingSlideshowDelayMs(settings.photoIntervalMinutes)
        mainHandler.postDelayed(slideshowRunnable, delayMs.coerceAtLeast(100L))
    }

    private fun syncMediaProgressTicker() {
        mainHandler.removeCallbacks(mediaProgressRunnable)
        val activePage = pager.currentPage
        if (isResumed && mediaInfo.isPlaying && mediaInfo.durationMs > 0L && (activePage == 0 || activePage == 2)) {
            mediaProgressRunnable.run()
        }
    }

    private fun syncPagerPages() {
        val prevPage = pager.currentPage
        pager.removeAllViews()
        pager.addView(splitPage)
        pager.addView(giantPage)
        pager.addView(musicPage)
        if (settings.showPomodoroPage) {
            pager.addView(pomodoroView)
        }
        pager.setCurrentPage(prevPage.coerceIn(0, pager.childCount - 1), smooth = false)
    }

    private fun syncOnboardingVisibility() {
        val shouldShow = !settings.onboardingCompleted && !isDreamMode
        onboardingOverlay.visibility = if (shouldShow) View.VISIBLE else View.GONE
        if (shouldShow) {
            onboardingOverlay.bind(settings, mediaInfo.hasPermission)
        }
    }

    private fun setupMusicControls() {
        val toggle = OnClickListener { mediaBridge.togglePlayPause() }
        val prev = OnClickListener { mediaBridge.skipPrevious() }
        val next = OnClickListener { mediaBridge.skipNext() }
        splitMusicPlay.setOnClickListener(toggle)
        splitMusicPrev.setOnClickListener(prev)
        splitMusicNext.setOnClickListener(next)
        spotPlayBtn.setOnClickListener(toggle)
        spotPrevBtn.setOnClickListener(prev)
        spotNextBtn.setOnClickListener(next)
    }

    private fun buildAllPages() {
        val wDp = resources.displayMetrics.widthPixels / density
        val hDp = resources.displayMetrics.heightPixels / density
        val isLandscape = wDp >= hDp
        val padH = (20f * density).toInt()
        val padV = (16f * density).toInt()

        // Removing a page wrapper leaves its children attached to that wrapper.
        detachFromParents(
            splitClock, splitBatteryPill, splitAlarmPill, splitBadgesRow, splitCalendar,
            splitMusicCard, splitMusicArt, splitMusicTitle, splitMusicArtist,
            splitMusicPrev, splitMusicPlay, splitMusicNext,
            giantTopStrip, giantClock, giantBottomBadgesRow,
            spotArtView, spotTitleView, spotArtistView, spotProgressBar, spotSubHintView,
            spotActionBtn, spotControlsRow
        )


        // Page 0: Split Clock + Right Smart Card (Calendar or Music)
        splitPage.removeAllViews()
        val splitRoot = LinearLayout(context).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(padH, padV, padH, padV)
        }

        val leftCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isLandscape) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
            if (isLandscape) {
                setPadding((4f * density).toInt(), 0, 0, 0)
            }
        }
        splitClock.centered = !isLandscape ||
            (settings.clockStyle == ClassicClockStyle.ANALOG || settings.clockStyle == ClassicClockStyle.ORBITAL)
        val splitClockH = if (isLandscape) {
            (minOf(hDp * 0.56f, 224f) * density).toInt()
        } else {
            (minOf(hDp * 0.30f, 168f) * density).toInt()
        }
        leftCol.addView(splitClock, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            splitClockH
        ))

        val pillsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isLandscape) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
        }
        pillsRow.addView(splitBatteryPill, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (8f * density).toInt() })
        pillsRow.addView(splitAlarmPill)
        leftCol.addView(pillsRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (8f * density).toInt() })

        splitBadgesRow.gravity = if (isLandscape) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
        leftCol.addView(splitBadgesRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (8f * density).toInt() })

        // Right Smart Slot (Calendar <-> Split Music)
        val rightFrame = FrameLayout(context)
        rightFrame.addView(splitCalendar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        splitMusicCard.removeAllViews()
        splitMusicCard.orientation = LinearLayout.VERTICAL
        splitMusicCard.gravity = Gravity.CENTER_VERTICAL
        val mPad = (16f * density).toInt()
        splitMusicCard.setPadding(mPad, mPad, mPad, mPad)

        val topMeta = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val artSize = (56f * density).toInt()
        splitMusicArt.scaleType = ImageView.ScaleType.CENTER_CROP
        topMeta.addView(splitMusicArt, LinearLayout.LayoutParams(artSize, artSize).apply {
            marginEnd = (12f * density).toInt()
        })
        val titleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        splitMusicTitle.apply {
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        splitMusicArtist.apply {
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(splitMusicTitle)
        titleCol.addView(splitMusicArtist)
        topMeta.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        splitMusicCard.addView(topMeta, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (12f * density).toInt() })

        splitMusicCard.addView(splitMusicProgress, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (8f * density).toInt()
        ).apply { bottomMargin = (12f * density).toInt() })

        val splitCtrlRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val smBtn = (40f * density).toInt()
        val lgBtn = (50f * density).toInt()
        splitCtrlRow.addView(splitMusicPrev, LinearLayout.LayoutParams(smBtn, smBtn))
        splitCtrlRow.addView(splitMusicPlay, LinearLayout.LayoutParams(lgBtn, lgBtn).apply {
            setMargins((16f * density).toInt(), 0, (16f * density).toInt(), 0)
        })
        splitCtrlRow.addView(splitMusicNext, LinearLayout.LayoutParams(smBtn, smBtn))
        splitMusicCard.addView(splitCtrlRow)
        rightFrame.addView(splitMusicCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        if (isLandscape) {
            splitRoot.addView(leftCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.08f).apply {
                marginEnd = (20f * density).toInt()
            })
            splitRoot.addView(rightFrame, LinearLayout.LayoutParams(0, (minOf(hDp * 0.78f, 286f) * density).toInt(), 0.92f))
        } else {
            splitRoot.addView(leftCol, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (14f * density).toInt()
            })
            splitRoot.addView(rightFrame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (230f * density).toInt()))
        }
        splitPage.addView(splitRoot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Page 1: Giant Clock
        giantPage.removeAllViews()
        val giantCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padH, (14f * density).toInt(), padH, (14f * density).toInt())
        }
        giantTopStrip.apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        giantCol.addView(giantTopStrip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        giantClock.centered = true
        giantCol.addView(giantClock, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
        giantCol.addView(giantBottomBadgesRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        giantPage.addView(giantCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Page 2: Music Spotlight
        musicPage.removeAllViews()
        val musicRoot = LinearLayout(context).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(padH, padV, padH, padV)
        }
        val bigArtSize = ((if (isLandscape) minOf(hDp * 0.56f, 200f) else minOf(wDp * 0.50f, 190f)) * density).toInt()
        spotArtView.scaleType = ImageView.ScaleType.CENTER_CROP
        musicRoot.addView(spotArtView, LinearLayout.LayoutParams(bigArtSize, bigArtSize).apply {
            if (isLandscape) marginEnd = (22f * density).toInt() else bottomMargin = (16f * density).toInt()
        })

        val spotInfoCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isLandscape) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
        }
        spotTitleView.apply {
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = if (isLandscape) Gravity.START else Gravity.CENTER
        }
        spotArtistView.apply {
            textSize = 13.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = if (isLandscape) Gravity.START else Gravity.CENTER
            setPadding(0, (4f * density).toInt(), 0, (10f * density).toInt())
        }
        spotSubHintView.apply {
            textSize = 12f
            gravity = if (isLandscape) Gravity.START else Gravity.CENTER
            setPadding(0, 0, 0, (12f * density).toInt())
        }
        spotActionBtn.setOnClickListener {
            ClassicDeviceQueries.openNotificationAccessSettings(context)
        }

        spotControlsRow.removeAllViews()
        spotControlsRow.orientation = LinearLayout.HORIZONTAL
        spotControlsRow.gravity = Gravity.CENTER_VERTICAL
        val sBtn = (46f * density).toInt()
        val pBtn = (58f * density).toInt()
        spotControlsRow.addView(spotPrevBtn, LinearLayout.LayoutParams(sBtn, sBtn))
        spotControlsRow.addView(spotPlayBtn, LinearLayout.LayoutParams(pBtn, pBtn).apply {
            setMargins((18f * density).toInt(), 0, (18f * density).toInt(), 0)
        })
        spotControlsRow.addView(spotNextBtn, LinearLayout.LayoutParams(sBtn, sBtn))

        spotInfoCol.addView(spotTitleView)
        spotInfoCol.addView(spotArtistView)
        spotInfoCol.addView(spotProgressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (8f * density).toInt()
        ).apply { bottomMargin = (14f * density).toInt() })
        spotInfoCol.addView(spotSubHintView)
        spotInfoCol.addView(spotActionBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (12f * density).toInt() })
        spotInfoCol.addView(spotControlsRow)

        musicRoot.addView(spotInfoCol, LinearLayout.LayoutParams(
            if (isLandscape) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            if (isLandscape) 1f else 0f
        ))
        musicPage.addView(musicRoot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun detachFromParents(vararg views: View) {
        for (view in views) {
            (view.parent as? ViewGroup)?.removeView(view)
        }
    }

    private fun buildHudViews() {
        val padH = (12f * density).toInt()
        val padV = (7f * density).toInt()
        topToastPill.apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(padH, padV, padH, padV)
            visibility = View.GONE
        }

        topHudBar.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((6f * density).toInt(), (4f * density).toInt(), (6f * density).toInt(), (4f * density).toInt())
            visibility = View.GONE
        }

        val btnPadH = (10f * density).toInt()
        val btnPadV = (6f * density).toInt()
        hudStyleBtn.setOnClickListener {
            val next = settings.clockStyle.next()
            updateSettings { it.copy(clockStyle = next) }
            val strings = ClassicStringsProvider.forLanguage(settings.language)
            showBannerToast(strings.styleName(next), durationMs = 1_500L)
            scheduleHudAutoHide()
        }
        hudNightBtn.setOnClickListener {
            toggleNightMode(!effectiveNightMode)
            scheduleHudAutoHide()
        }
        hudSettingsBtn.setOnClickListener {
            showHud = false
            syncHudVisibility()
            showSettings = true
            settingsOverlay.bind(
                settings = settings,
                hasNotifPermission = mediaInfo.hasPermission,
                isNightActive = effectiveNightMode,
                photoCount = photoStore?.photoCount ?: 0,
                albumName = photoStore?.activeAlbumName
            )
            settingsOverlay.visibility = View.VISIBLE
        }
        hudCloseBtn.setOnClickListener { onExitDream?.invoke() }

        listOf(hudStyleBtn, hudNightBtn, hudSettingsBtn, hudCloseBtn).forEach { btn ->
            btn.textSize = 12f
            btn.typeface = Typeface.DEFAULT_BOLD
            btn.setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
            topHudBar.addView(btn)
        }
        hudCloseBtn.visibility = if (isDreamMode && onExitDream != null) View.VISIBLE else View.GONE

        bottomPagePill.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, (6f * density).toInt(), padH, (6f * density).toInt())
            visibility = View.GONE
        }
    }

    private fun applyThemeColorsFast() {
        setBackgroundColor(palette.screenBg)
        splitClock.palette = palette
        giantClock.palette = palette
        splitCalendar.palette = palette
        giantTopStrip.setTextColor(palette.secondaryText)
        val batColor = if (batteryInfo.isCharging || batteryInfo.isFull) palette.chargingColor else palette.primaryText
        splitBatteryPill.setTextColor(batColor)
        if (photoBackdropContainer.visibility == View.VISIBLE) {
            refreshPhotoBackdrop(animateFade = false)
        }
    }

    private fun applyThemeColorsOnly() {
        setBackgroundColor(palette.screenBg)
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)

        splitClock.palette = palette
        giantClock.palette = palette
        splitCalendar.palette = palette

        topToastPill.setTextColor(palette.primaryText)
        topToastPill.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, 999f * density)
        topHudBar.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, 999f * density)
        hudStyleBtn.setTextColor(palette.primaryText)
        hudNightBtn.setTextColor(if (effectiveNightMode) palette.accentColor else palette.primaryText)
        hudSettingsBtn.setTextColor(palette.primaryText)
        hudCloseBtn.setTextColor(palette.secondaryText)
        bottomPagePill.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, 999f * density)

        refreshBottomPageDots()
        refreshStatusWidgets()
        refreshMusicWidgets()
        bindPomodoroPage()
        refreshPhotoBackdrop(animateFade = false)
    }

    private fun applyAllThemeAndState(animateTheme: Boolean) {
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        val showSecEffective = effectiveShowSeconds()
        splitClock.style = settings.clockStyle
        splitClock.use24Hour = settings.use24Hour
        splitClock.showSeconds = showSecEffective
        splitClock.showDate = true
        splitClock.centered = (settings.clockStyle == ClassicClockStyle.ANALOG || settings.clockStyle == ClassicClockStyle.ORBITAL) ||
            resources.displayMetrics.widthPixels < resources.displayMetrics.heightPixels
        splitClock.language = settings.language

        giantClock.style = settings.clockStyle
        giantClock.use24Hour = settings.use24Hour
        giantClock.showSeconds = showSecEffective
        giantClock.showDate = (settings.clockStyle == ClassicClockStyle.ANALOG || settings.clockStyle == ClassicClockStyle.ORBITAL)
        giantClock.centered = true
        giantClock.language = settings.language

        splitCalendar.language = settings.language
        splitCalendar.hasMediaPermission = mediaInfo.hasPermission

        hudStyleBtn.text = strings.styleName(settings.clockStyle)
        hudNightBtn.text = when (settings.language) {
            ClassicLanguage.TR -> if (effectiveNightMode) "Gündüz" else "Gece"
            ClassicLanguage.ES -> if (effectiveNightMode) "Día" else "Noche"
            ClassicLanguage.EN -> if (effectiveNightMode) "Day" else "Night"
        }
        hudSettingsBtn.text = when (settings.language) {
            ClassicLanguage.TR -> "Ayarlar"
            ClassicLanguage.ES -> "Ajustes"
            ClassicLanguage.EN -> "Settings"
        }
        hudCloseBtn.text = strings.closeBtn

        updateClockFacesTime(System.currentTimeMillis())
        applyThemeColorsOnly()
        applyEffectiveBrightness(animate = animateTheme)

        if (showSettings) {
            settingsOverlay.bind(
                settings = settings,
                hasNotifPermission = mediaInfo.hasPermission,
                isNightActive = effectiveNightMode,
                photoCount = photoStore?.photoCount ?: 0,
                albumName = photoStore?.activeAlbumName
            )
        }
        if (onboardingOverlay.visibility == View.VISIBLE) {
            onboardingOverlay.bind(settings, mediaInfo.hasPermission)
        }
    }

    private fun refreshPhotoBackdrop(animateFade: Boolean) {
        val frame = activePhotoFrame
        if (settings.backgroundMode != ClassicBackgroundMode.PHOTO || frame == null) {
            photoFadeAnimator?.cancel()
            photoBackdropContainer.visibility = View.GONE
            return
        }
        val wasHidden = photoBackdropContainer.visibility != View.VISIBLE
        photoBackdropContainer.visibility = View.VISIBLE
        photoImageView.setImageBitmap(frame.bitmap)
        if (effectiveNightMode) {
            photoImageView.colorFilter = ColorMatrixColorFilter(
                ColorMatrix(ClassicPalette.buildNightMediaColorMatrix(palette.nightTintColor, alphaScale = 0.90f))
            )
        } else {
            photoImageView.colorFilter = null
        }
        val rawScrim = (previewPhotoScrimOverride ?: settings.photoScrimAlpha).coerceIn(0.35f, 0.85f)
        val effectiveScrim = if (effectiveNightMode) maxOf(rawScrim, 0.78f).coerceAtMost(0.92f) else rawScrim
        photoVignetteView.scrimAlpha = effectiveScrim

        if (animateFade && wasHidden) {
            photoFadeAnimator?.cancel()
            photoBackdropContainer.alpha = 0f
            photoFadeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 600L
                addUpdateListener { a -> photoBackdropContainer.alpha = a.animatedValue as Float }
                start()
            }
        } else if (wasHidden) {
            photoBackdropContainer.alpha = 1f
        }
    }

    private fun updateClockFacesTime(epochMs: Long) {
        splitClock.updateTime(epochMs)
        giantClock.updateTime(epochMs)
        splitCalendar.updateTime(epochMs)
    }

    private fun refreshStatusWidgets() {
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        val batColor = if (batteryInfo.isCharging || batteryInfo.isFull) palette.chargingColor else palette.primaryText
        val batLabel = buildString {
            if (batteryInfo.isCharging) append("⚡ ")
            append(strings.formatPercent(batteryInfo.percent))
            if (batteryInfo.isFull) append(" ").append(strings.batteryFullText)
        }
        splitBatteryPill.text = batLabel
        splitBatteryPill.setTextColor(batColor)
        splitBatteryPill.textSize = 11.5f
        splitBatteryPill.typeface = Typeface.DEFAULT_BOLD
        splitBatteryPill.setPadding((10f * density).toInt(), (4f * density).toInt(), (10f * density).toInt(), (4f * density).toInt())
        splitBatteryPill.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, 999f * density)

        val nowMs = System.currentTimeMillis()
        val alarmText = nextAlarm?.takeIf { settings.showNextAlarm }?.let { alarm ->
            val triggerMs = alarm.triggerTimeMs
            if (triggerMs != null && triggerMs <= nowMs) {
                null
            } else {
                val icon = if (alarm.isCalendarReminder) "📅" else "⏰"
                val countdown = triggerMs?.let {
                    ClassicClockMath.formatAlarmCountdown(
                        triggerTimeMs = it,
                        nowMs = nowMs,
                        isCalendarReminder = alarm.isCalendarReminder,
                        hourUnit = strings.hourUnit,
                        minUnit = strings.minUnit
                    )
                }
                if (countdown != null) "$icon ${alarm.label} · $countdown" else "$icon ${alarm.label}"
            }
        }
        if (alarmText != null) {
            splitAlarmPill.visibility = View.VISIBLE
            splitAlarmPill.text = alarmText
            splitAlarmPill.setTextColor(palette.secondaryText)
            splitAlarmPill.textSize = 11.5f
            splitAlarmPill.setPadding((10f * density).toInt(), (4f * density).toInt(), (10f * density).toInt(), (4f * density).toInt())
            splitAlarmPill.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, 999f * density)
        } else {
            splitAlarmPill.visibility = View.GONE
        }

        // Clickable Notification Badge Chips (Split & Giant Clock)
        val showBadges = settings.showNotificationBadges && mediaInfo.hasPermission && badgeSummary.groups.isNotEmpty()
        splitBadgesRow.removeAllViews()
        giantBottomBadgesRow.removeAllViews()
        if (showBadges) {
            splitBadgesRow.visibility = View.VISIBLE
            giantBottomBadgesRow.visibility = View.VISIBLE
            badgeSummary.groups.take(4).forEach { group ->
                val chipLabel = if (group.count > 1) "${group.appName} (${group.count})" else group.appName
                val clickListener = OnClickListener { openNotificationSheet(group.packageName) }
                splitBadgesRow.addView(ClassicUi.makeChipText(
                    context, chipLabel, palette.accentColor, palette.cardBg, palette.cardBorder,
                    11f, (9f * density).toInt(), (4f * density).toInt(), true
                ).apply { setOnClickListener(clickListener) }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (6f * density).toInt() })

                giantBottomBadgesRow.addView(ClassicUi.makeChipText(
                    context, chipLabel, palette.accentColor, palette.cardBg, palette.cardBorder,
                    11f, (10f * density).toInt(), (5f * density).toInt(), true
                ).apply { setOnClickListener(clickListener) }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (6f * density).toInt() })
            }
        } else {
            splitBadgesRow.visibility = View.GONE
            giantBottomBadgesRow.visibility = View.GONE
        }

        val dateCompact = ClassicStringsProvider.formatCompactDate(System.currentTimeMillis(), settings.language)
        val parts = ArrayList<String>(4)
        parts.add(dateCompact)
        parts.add(batLabel)
        if (alarmText != null) parts.add(alarmText)
        giantTopStrip.text = parts.joinToString("   •   ")
        giantTopStrip.setTextColor(palette.secondaryText)
    }

    private fun openNotificationSheet(pkg: String) {
        val group = badgeSummary.groups.firstOrNull { it.packageName == pkg } ?: return
        selectedBadgePkg = pkg
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val locked = km?.isKeyguardLocked == true
        notificationSheet.bind(group, ClassicStringsProvider.forLanguage(settings.language), palette, locked)
        notificationSheet.visibility = View.VISIBLE
    }

    private fun refreshNotificationSheetIfVisible() {
        val pkg = selectedBadgePkg ?: return
        val group = badgeSummary.groups.firstOrNull { it.packageName == pkg }
        if (group == null) {
            selectedBadgePkg = null
            notificationSheet.visibility = View.GONE
            return
        }
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        notificationSheet.bind(group, ClassicStringsProvider.forLanguage(settings.language), palette, km?.isKeyguardLocked == true)
    }

    private fun refreshMusicWidgets() {
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)

        splitCalendar.hasMediaPermission = mediaInfo.hasPermission
        val showSplitMusic = mediaInfo.hasActiveSession && !mediaInfo.isLegacyApi19Mode
        splitCalendar.visibility = if (showSplitMusic) View.GONE else View.VISIBLE
        splitMusicCard.visibility = if (showSplitMusic) View.VISIBLE else View.GONE
        splitMusicCard.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, 22f * density)

        val playIcon = if (mediaInfo.isPlaying) {
            ClassicPomodoroView.VectorIconType.PAUSE
        } else {
            ClassicPomodoroView.VectorIconType.PLAY
        }

        val hasProgress = mediaInfo.hasActiveSession && mediaInfo.durationMs > 0L
        val curPos = mediaInfo.currentPositionMs(SystemClock.elapsedRealtime())

        if (showSplitMusic) {
            bindArtwork(splitMusicArt, mediaInfo.artwork, radiusPx = 12f * density)
            splitMusicTitle.text = mediaInfo.title.ifBlank { strings.unknownTrack }
            splitMusicTitle.setTextColor(palette.primaryText)
            splitMusicArtist.text = mediaInfo.artist.ifBlank { mediaInfo.appLabel }
            splitMusicArtist.setTextColor(palette.secondaryText)
            splitMusicProgress.visibility = if (hasProgress) View.VISIBLE else View.GONE
            splitMusicProgress.accentColor = palette.accentColor
            splitMusicProgress.trackColor = palette.cardBorder
            splitMusicProgress.updateProgress(curPos, mediaInfo.durationMs)
            splitMusicPrev.bind(ClassicPomodoroView.VectorIconType.PREV, palette.primaryText, palette.cardBg, palette.cardBorder)
            splitMusicPlay.bind(playIcon, ClassicPalette.PURE_BLACK, palette.accentColor, palette.accentColor)
            splitMusicNext.bind(ClassicPomodoroView.VectorIconType.NEXT, palette.primaryText, palette.cardBg, palette.cardBorder)
        }

        // Spotlight Music Page
        val showArtBox = mediaInfo.artwork != null || mediaInfo.hasActiveSession
        spotArtView.visibility = if (showArtBox) View.VISIBLE else View.GONE
        val isLand = resources.displayMetrics.widthPixels >= resources.displayMetrics.heightPixels
        val infoParent = spotTitleView.parent as? LinearLayout
        val centerSpotlightText = !isLand || !showArtBox
        infoParent?.gravity = if (centerSpotlightText) Gravity.CENTER else (Gravity.START or Gravity.CENTER_VERTICAL)
        spotTitleView.gravity = if (centerSpotlightText) Gravity.CENTER else Gravity.START
        spotArtistView.gravity = if (centerSpotlightText) Gravity.CENTER else Gravity.START
        spotSubHintView.gravity = if (centerSpotlightText) Gravity.CENTER else Gravity.START
        if (showArtBox) {
            bindArtwork(spotArtView, mediaInfo.artwork, radiusPx = 22f * density)
        }

        spotProgressBar.visibility = if (hasProgress) View.VISIBLE else View.GONE
        spotProgressBar.accentColor = palette.accentColor
        spotProgressBar.trackColor = palette.cardBorder
        spotProgressBar.updateProgress(curPos, mediaInfo.durationMs)

        spotPrevBtn.bind(ClassicPomodoroView.VectorIconType.PREV, palette.primaryText, palette.cardBg, palette.cardBorder)
        spotPlayBtn.bind(playIcon, ClassicPalette.PURE_BLACK, palette.accentColor, palette.accentColor)
        spotNextBtn.bind(ClassicPomodoroView.VectorIconType.NEXT, palette.primaryText, palette.cardBg, palette.cardBorder)

        when {
            mediaInfo.isLegacyApi19Mode -> {
                spotTitleView.text = if (mediaInfo.isPlaying) strings.musicTitle else strings.musicWaitingTitle
                spotTitleView.setTextColor(palette.primaryText)
                spotArtistView.text = strings.musicLegacyHint
                spotArtistView.setTextColor(palette.accentColor)
                spotSubHintView.visibility = View.VISIBLE
                spotSubHintView.text = strings.musicWaitingBody
                spotSubHintView.setTextColor(palette.secondaryText)
                spotActionBtn.visibility = View.GONE
                spotControlsRow.visibility = View.VISIBLE
            }

            !mediaInfo.hasPermission -> {
                spotTitleView.text = strings.musicPermissionTitle
                spotTitleView.setTextColor(palette.primaryText)
                spotArtistView.text = ""
                spotSubHintView.visibility = View.VISIBLE
                spotSubHintView.text = strings.musicPermissionBody
                spotSubHintView.setTextColor(palette.secondaryText)
                spotActionBtn.visibility = View.VISIBLE
                spotActionBtn.text = strings.grantPermission
                spotActionBtn.setTextColor(ClassicPalette.PURE_BLACK)
                spotActionBtn.textSize = 12.5f
                spotActionBtn.typeface = Typeface.DEFAULT_BOLD
                spotActionBtn.setPadding((16f * density).toInt(), (8f * density).toInt(), (16f * density).toInt(), (8f * density).toInt())
                spotActionBtn.background = ClassicUi.roundedBox(palette.accentColor, palette.accentColor, 0, 999f * density)
                spotControlsRow.visibility = View.GONE
            }

            !mediaInfo.hasActiveSession -> {
                spotTitleView.text = strings.musicWaitingTitle
                spotTitleView.setTextColor(palette.primaryText)
                spotArtistView.text = ""
                spotSubHintView.visibility = View.VISIBLE
                spotSubHintView.text = strings.musicWaitingBody
                spotSubHintView.setTextColor(palette.secondaryText)
                spotActionBtn.visibility = View.GONE
                spotControlsRow.visibility = View.VISIBLE
            }

            else -> {
                spotTitleView.text = mediaInfo.title.ifBlank { strings.unknownTrack }
                spotTitleView.setTextColor(palette.primaryText)
                spotArtistView.text = mediaInfo.artist.ifBlank { mediaInfo.appLabel }
                spotArtistView.setTextColor(palette.secondaryText)
                spotSubHintView.visibility = View.GONE
                spotActionBtn.visibility = View.GONE
                spotControlsRow.visibility = View.VISIBLE
            }
        }
        syncMediaProgressTicker()
    }

    private fun bindArtwork(view: ImageView, bmp: Bitmap?, radiusPx: Float) {
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        if (bmp != null) {
            view.setImageBitmap(bmp)
            view.colorFilter = if (effectiveNightMode) {
                ColorMatrixColorFilter(
                    ColorMatrix(ClassicPalette.buildNightMediaColorMatrix(palette.nightTintColor, alphaScale = 0.85f))
                )
            } else {
                null
            }
            view.background = ClassicUi.roundedBox(ClassicPalette.PURE_BLACK, palette.cardBorder, strokePx, radiusPx)
        } else {
            view.setImageDrawable(null)
            view.colorFilter = null
            view.background = ClassicUi.roundedBox(palette.cardBg, palette.cardBorder, strokePx, radiusPx)
        }
    }

    private fun bindPomodoroPage() {
        if (!settings.showPomodoroPage) return
        pomodoroView.bind(
            state = pomodoroState,
            settings = settings,
            palette = palette,
            pageActive = isResumed && pager.currentPage == 3
        )
    }

    private fun refreshBottomPageDots() {
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        val count = pager.childCount.coerceIn(1, 4)
        bottomPagePill.removeAllViews()
        val cur = pager.currentPage.coerceIn(0, count - 1)
        for (i in 0 until count) {
            val active = i == cur
            val sz = (if (active) 7.5f else 5.5f) * density
            val dot = View(context).apply {
                background = ClassicUi.circleBox(
                    fillColor = if (active) palette.accentColor else ClassicPalette.withAlpha(palette.secondaryText, 0.45f)
                )
            }
            bottomPagePill.addView(dot, LinearLayout.LayoutParams(sz.roundToInt(), sz.roundToInt()).apply {
                marginEnd = (6f * density).toInt()
            })
        }
        bottomPagePill.addView(TextView(context).apply {
            text = strings.pageLabels[cur]
            setTextColor(palette.secondaryText)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setPadding((2f * density).toInt(), 0, 0, 0)
        })
    }

    private fun syncHudVisibility() {
        val visible = showHud && !hasActiveOverlay()
        topHudBar.visibility = if (visible) View.VISIBLE else View.GONE
        bottomPagePill.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) scheduleHudAutoHide() else mainHandler.removeCallbacks(hudAutoHideRunnable)
    }

    private fun scheduleHudAutoHide() {
        mainHandler.removeCallbacks(hudAutoHideRunnable)
        mainHandler.postDelayed(hudAutoHideRunnable, 4_500L)
    }

    private fun showBannerToast(message: String, durationMs: Long) {
        topToastPill.text = message
        topToastPill.visibility = View.VISIBLE
        mainHandler.removeCallbacks(toastHideRunnable)
        mainHandler.postDelayed(toastHideRunnable, durationMs)
    }

    private fun computeScheduledNightNow(cfg: ClassicSettings): Boolean {
        val cal = Calendar.getInstance()
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return ClassicClockMath.isWithinNightSchedule(
            currentMinuteOfDay = minuteOfDay,
            startMinuteOfDay = cfg.nightScheduleStartMinutes,
            endMinuteOfDay = cfg.nightScheduleEndMinutes
        )
    }

    private class PhotoVignetteView(context: Context) : View(context) {
        var scrimAlpha: Float = 0.58f
            set(value) {
                field = value
                cachedKey = -1f
                invalidate()
            }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var radialShader: RadialGradient? = null
        private var verticalShader: LinearGradient? = null
        private var cachedW = 0
        private var cachedH = 0
        private var cachedKey = -1f

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            if (cachedW != width || cachedH != height || cachedKey != scrimAlpha) {
                cachedW = width
                cachedH = height
                cachedKey = scrimAlpha
                val s = scrimAlpha
                val c0 = ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, s * 0.54f)
                val c1 = ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, (s + 0.22f).coerceAtMost(0.94f))
                radialShader = RadialGradient(
                    width * 0.5f,
                    height * 0.5f,
                    maxOf(width, height) * 0.65f,
                    c0,
                    c1,
                    Shader.TileMode.CLAMP
                )
                verticalShader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    intArrayOf(
                        ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, (s * 0.76f).coerceAtMost(0.90f)),
                        ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, s * 0.20f),
                        ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, (s * 0.82f).coerceAtMost(0.92f))
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            paint.shader = radialShader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = verticalShader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }
    }

    private class MediaProgressBarView(context: Context) : View(context) {
        var accentColor: Int = 0xFFF5B041.toInt()
        var trackColor: Int = 0xFF222228.toInt()
        private var fraction: Float = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        fun updateProgress(posMs: Long, durationMs: Long) {
            fraction = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 4f || h <= 2f) return
            val barH = minOf(h, 4f * resources.displayMetrics.density)
            val cy = h / 2f
            val r = barH / 2f

            paint.style = Paint.Style.FILL
            paint.color = trackColor
            rect.set(0f, cy - r, w, cy + r)
            canvas.drawRoundRect(rect, r, r, paint)

            if (fraction > 0.002f) {
                paint.color = accentColor
                rect.set(0f, cy - r, (w * fraction).coerceAtLeast(barH), cy + r)
                canvas.drawRoundRect(rect, r, r, paint)
            }
        }
    }
}
