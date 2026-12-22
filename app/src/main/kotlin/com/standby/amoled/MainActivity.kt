package com.standby.amoled

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.standby.amoled.data.BackgroundMode
import com.standby.amoled.data.PhotoThemeStore
import com.standby.amoled.data.StandByPreferences
import com.standby.amoled.i18n.AppStringsProvider
import com.standby.amoled.media.MediaPlaybackMonitor
import com.standby.amoled.system.AppUpdateManager
import com.standby.amoled.system.ClockTicker
import com.standby.amoled.system.OrientationClassifier
import com.standby.amoled.system.StandByAutoTriggerService
import com.standby.amoled.system.StandByRuntimeState
import com.standby.amoled.system.WindowDisplayHelper
import com.standby.amoled.ui.standby.StandByScreen
import com.standby.amoled.ui.theme.AMOLEDStandByTheme
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {

    private lateinit var preferences: StandByPreferences
    private lateinit var mediaMonitor: MediaPlaybackMonitor
    private lateinit var photoStore: PhotoThemeStore
    private lateinit var updateManager: AppUpdateManager
    private lateinit var sensorManager: SensorManager

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(resolvePickerMaxItems())
    ) { uris ->
        handlePickedPhotoUris(uris)
    }

    private val documentPhotoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        handlePickedPhotoUris(uris)
    }

    private val albumTreePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null && ::photoStore.isInitialized) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val folderName = runCatching {
                DocumentsContract.getTreeDocumentId(treeUri)
                    .substringAfterLast(':')
                    .substringAfterLast('/')
            }.getOrDefault("").ifBlank { "Album" }
            photoStore.selectAlbumTree(treeUri, folderName) { count ->
                if (count > 0) {
                    preferences.update { it.copy(backgroundMode = BackgroundMode.PHOTO) }
                }
            }
        }
    }

    private fun resolvePickerMaxItems(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { MediaStore.getPickImagesMaxLimit() }
                .getOrDefault(PhotoThemeStore.MAX_PHOTOS)
                .coerceIn(2, PhotoThemeStore.MAX_PHOTOS)
        } else {
            PhotoThemeStore.MAX_PHOTOS
        }
    }

    private fun handlePickedPhotoUris(uris: List<Uri>) {
        if (uris.isNotEmpty() && ::photoStore.isInitialized) {
            photoStore.importUrisWithResult(uris) { result ->
                if (result.importedCount > 0) {
                    preferences.update { it.copy(backgroundMode = BackgroundMode.PHOTO) }
                }
                val strings = AppStringsProvider.forLanguage(preferences.settings.value.language)
                val feedback = when {
                    result.importedCount == 0 && result.skippedForLimitCount > 0 ->
                        String.format(
                            java.util.Locale.US,
                            strings.photoImport.limitReachedFormat,
                            PhotoThemeStore.MAX_PHOTOS
                        )
                    result.importedCount == 0 && result.failedCount > 0 ->
                        strings.photoImport.importFailedMsg
                    result.importedCount > 0 && result.skippedForLimitCount > 0 ->
                        String.format(
                            java.util.Locale.US,
                            strings.photoImport.partialImportFormat,
                            result.importedCount,
                            result.skippedForLimitCount,
                            PhotoThemeStore.MAX_PHOTOS
                        )
                    else -> null
                }
                if (feedback != null) {
                    Toast.makeText(this, feedback, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private var isAodSession by mutableStateOf(false)
    private var aodSessionToken by mutableIntStateOf(0)
    private var isSettingsOpen = false
    private var isActivityResumed = false

    private var screenOffReceiverRegistered = false
    private var postureMonitorRegistered = false
    private var sessionResumedElapsedMs = 0L
    private var autoCloseConditionSinceMs = 0L
    private var isProximityNear = false
    private var proximityMaxRange = 5f
    private var ambientLux: Float? = null
    private var prevAx: Float? = null
    private var prevAy: Float? = null
    private var prevAz: Float? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private val proximityDismissRunnable = Runnable {
        if (isAodSession && !isSettingsOpen && isProximityNear && preferences.settings.value.autoCloseOnPortrait) {
            StandByRuntimeState.log(this, "Closing AOD, proximity remained near")
            dismissAodSession()
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && isAodSession) {
                dismissAodSession(screenAlreadyOff = true)
            }
        }
    }

    private val postureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!postureMonitorRegistered || !isAodSession || isSettingsOpen) {
                autoCloseConditionSinceMs = 0L
                mainHandler.removeCallbacks(proximityDismissRunnable)
                return
            }
            if (!preferences.settings.value.autoCloseOnPortrait) {
                autoCloseConditionSinceMs = 0L
                mainHandler.removeCallbacks(proximityDismissRunnable)
                return
            }

            val now = SystemClock.elapsedRealtime()
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> {
                    val distance = event.values.firstOrNull() ?: return
                    if (!distance.isFinite() || distance < 0f) return
                    val near = distance < minOf(proximityMaxRange, 3f)
                    if (near == isProximityNear) return
                    isProximityNear = near
                    mainHandler.removeCallbacks(proximityDismissRunnable)
                    if (isProximityNear) {
                        // Preserve a reading delivered during startup even if the sensor never reports it again.
                        val graceRemainingMs = (sessionResumedElapsedMs + AUTO_CLOSE_GRACE_MS - now).coerceAtLeast(0L)
                        mainHandler.postDelayed(proximityDismissRunnable, graceRemainingMs + AUTO_CLOSE_HOLD_MS)
                    }
                }

                Sensor.TYPE_LIGHT -> {
                    ambientLux = event.values.firstOrNull()
                }

                Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GRAVITY -> {
                    if (now - sessionResumedElapsedMs < AUTO_CLOSE_GRACE_MS) return
                    if (event.values.size < 3) return
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val isStationary = OrientationClassifier.isStationarySample(
                        ax = ax,
                        ay = ay,
                        az = az,
                        prevAx = prevAx,
                        prevAy = prevAy,
                        prevAz = prevAz
                    )
                    prevAx = ax
                    prevAy = ay
                    prevAz = az

                    val posture = OrientationClassifier.classify(ax = ax, ay = ay, az = az)
                    if (OrientationClassifier.shouldAutoCloseStandBy(
                            posture = posture,
                            isProximityNear = false, // Proximity has its own hold timer.
                            ambientLux = ambientLux,
                            isStationary = isStationary
                        )
                    ) {
                        if (autoCloseConditionSinceMs == 0L) {
                            autoCloseConditionSinceMs = now
                        } else if (now - autoCloseConditionSinceMs >= AUTO_CLOSE_HOLD_MS) {
                            StandByRuntimeState.log(this@MainActivity, "Closing AOD, posture=$posture")
                            dismissAodSession()
                        }
                    } else {
                        autoCloseConditionSinceMs = 0L
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowDisplayHelper.applyLowRefreshRate(window)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        hideSystemBars()

        preferences = StandByPreferences.getInstance(this)
        mediaMonitor = MediaPlaybackMonitor(this)
        photoStore = PhotoThemeStore(this).apply { loadExisting() }
        updateManager = AppUpdateManager(this).apply { cleanupOldCachedApks() }
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager

        applyLaunchIntent(intent)
        StandByAutoTriggerService.syncServiceState(this, preferences.settings.value.autoAodEnabled)
        registerScreenOffReceiver()

        setContent {
            AMOLEDStandByTheme {
                StandByScreen(
                    preferences = preferences,
                    mediaMonitor = mediaMonitor,
                    photoStore = photoStore,
                    updateManager = updateManager,
                    isDreamMode = false,
                    isAodSession = isAodSession,
                    aodSessionToken = aodSessionToken,
                    onExitSession = { dismissAodSession() },
                    onPickPhotos = {
                        requestUnlockAndRun {
                            val launchedModern = runCatching {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }.isSuccess
                            if (!launchedModern) {
                                runCatching { documentPhotoPickerLauncher.launch(arrayOf("image/*")) }
                            }
                        }
                    },
                    onPickAlbum = {
                        requestUnlockAndRun {
                            runCatching { albumTreePickerLauncher.launch(null) }
                        }
                    },
                    onSettingsOpenChanged = { open ->
                        isSettingsOpen = open
                        if (open) autoCloseConditionSinceMs = 0L
                        syncPostureMonitor()
                    },
                    onAutoAodEnabledChanged = { enabled ->
                        StandByAutoTriggerService.syncServiceState(this, enabled)
                    },
                    onAutoCloseOnPortraitChanged = {
                        syncPostureMonitor()
                    },
                    onBrightnessChanged = { level ->
                        applyWindowBrightness(level)
                    },
                    onRequestUnlock = { onUnlocked ->
                        requestUnlockAndRun(onUnlocked)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLaunchIntent(intent)
        syncPostureMonitor()
    }

    override fun onResume() {
        super.onResume()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        isActivityResumed = true
        sessionResumedElapsedMs = SystemClock.elapsedRealtime()
        autoCloseConditionSinceMs = 0L
        StandByRuntimeState.markForeground(isAodSession)
        if (::updateManager.isInitialized) {
            updateManager.resumePendingInstallIfPermitted()
        }
        syncPostureMonitor()
    }

    override fun onPause() {
        isActivityResumed = false
        stopPostureMonitor()
        StandByRuntimeState.markPaused()
        super.onPause()
    }

    override fun onDestroy() {
        stopPostureMonitor()
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        if (::mediaMonitor.isInitialized) {
            mediaMonitor.release()
        }
        if (::photoStore.isInitialized) {
            photoStore.release()
        }
        if (::updateManager.isInitialized) {
            updateManager.release()
        }
        super.onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        WindowDisplayHelper.applyLowRefreshRate(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            WindowDisplayHelper.applyLowRefreshRate(window)
        }
    }

    private fun applyLaunchIntent(intent: Intent?) {
        val launchedAsAod = intent?.getBooleanExtra(EXTRA_AOD_MODE, false) == true
        isAodSession = launchedAsAod
        if (launchedAsAod) {
            aodSessionToken++
            val s = preferences.settings.value
            val now = LocalDateTime.now()
            val isScheduledNight = s.autoNightScheduleEnabled && ClockTicker.isWithinNightSchedule(
                currentMinuteOfDay = now.hour * 60 + now.minute,
                startMinuteOfDay = s.nightScheduleStartMinutes,
                endMinuteOfDay = s.nightScheduleEndMinutes
            )
            val isNightNow = s.nightMode || isScheduledNight
            val initialBrightness = if (isNightNow) {
                minOf(s.aodBrightnessLevel, 0.05f)
            } else {
                s.aodBrightnessLevel
            }
            applyWindowBrightness(initialBrightness)
        }
    }

    private fun dismissAodSession(screenAlreadyOff: Boolean = false) {
        if (isFinishing) return
        if (!screenAlreadyOff && preferences.settings.value.autoAodEnabled) {
            StandByRuntimeState.screenOffGuard.onAodDismissed()
        }
        StandByRuntimeState.markDismissed()
        stopPostureMonitor()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        finishAndRemoveTask()
    }

    private fun registerScreenOffReceiver() {
        if (screenOffReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenOffReceiver, filter)
        }
        screenOffReceiverRegistered = true
    }

    private fun syncPostureMonitor() {
        val shouldMonitor = isActivityResumed &&
            isAodSession &&
            !isSettingsOpen &&
            preferences.settings.value.autoCloseOnPortrait
        if (shouldMonitor) {
            startPostureMonitor()
        } else {
            stopPostureMonitor()
        }
    }

    private fun startPostureMonitor() {
        if (postureMonitorRegistered) return
        val orientationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: return
        val proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        isProximityNear = false
        proximityMaxRange = proximitySensor?.maximumRange ?: 5f
        ambientLux = null
        prevAx = null
        prevAy = null
        prevAz = null

        sensorManager.registerListener(
            postureListener,
            orientationSensor,
            POSTURE_SAMPLING_PERIOD_US,
            POSTURE_BATCH_LATENCY_US
        )
        if (proximitySensor != null) {
            sensorManager.registerListener(
                postureListener,
                proximitySensor,
                POSTURE_SAMPLING_PERIOD_US,
                POSTURE_BATCH_LATENCY_US
            )
        }
        if (lightSensor != null) {
            sensorManager.registerListener(
                postureListener,
                lightSensor,
                POSTURE_SAMPLING_PERIOD_US,
                POSTURE_BATCH_LATENCY_US
            )
        }
        postureMonitorRegistered = true
    }

    private fun stopPostureMonitor() {
        mainHandler.removeCallbacks(proximityDismissRunnable)
        autoCloseConditionSinceMs = 0L
        if (!postureMonitorRegistered) return
        runCatching { sensorManager.unregisterListener(postureListener) }
        postureMonitorRegistered = false
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun applyWindowBrightness(level: Float) {
        WindowDisplayHelper.applyBrightness(window, level)
    }

    private fun requestUnlockAndRun(onUnlocked: () -> Unit) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardLocked) {
            onUnlocked()
            return
        }
        runCatching {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        mainHandler.post { onUnlocked() }
                    }
                }
            )
        }
    }

    companion object {
        const val EXTRA_AOD_MODE = "com.standby.amoled.EXTRA_AOD_MODE"
        private const val AUTO_CLOSE_GRACE_MS = 1600L
        private const val AUTO_CLOSE_HOLD_MS = 1200L
        private const val POSTURE_SAMPLING_PERIOD_US = 500_000
        private const val POSTURE_BATCH_LATENCY_US = 500_000

        fun createAodIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_AOD_MODE, true)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
        }
    }
}
