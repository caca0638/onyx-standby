package com.standby.amoled.system

import android.app.Notification
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.standby.amoled.MainActivity
import com.standby.amoled.R
import com.standby.amoled.data.StandByPreferences
import com.standby.amoled.i18n.AppStringsProvider

/**
 * Lightweight background listener that stays idle until ACTION_SCREEN_OFF fires.
 * When the screen turns off, it briefly checks the gravity/accelerometer and proximity sensors:
 * if the phone is laid sideways (and not in a pocket or face down), it wakes the display
 * into Onyx StandBy's dimmed Always-On-Display mode.
 */
class StandByAutoTriggerService : Service() {

    private lateinit var preferences: StandByPreferences
    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private var receiverRegistered = false

    private var watchActive = false
    private var allowPortraitRotationGrace = false
    private var sensorWakeLock: PowerManager.WakeLock? = null
    private var aodWakeLock: PowerManager.WakeLock? = null
    private var isProximityNear = false
    private var hasProximitySensor = false
    private var proximityReceived = false
    private var proximityMaxRange = 5f
    private var ambientLux: Float? = null
    private val stabilityGate = AutoAodStabilityGate(REQUIRED_STILL_LANDSCAPE_MS)
    private var prevAx: Float? = null
    private var prevAy: Float? = null
    private var prevAz: Float? = null
    private var nonLandscapeSinceElapsedMs = 0L
    private var proximityNearSinceElapsedMs = 0L

    // QA-only, local diagnostic history. Never reads notifications or sends data.
    private val isQaBuild get() = packageName == "com.standby.amoled.qa"
    private val notificationChannelId get() = if (isQaBuild) "standby_auto_aod_qa_diagnostics" else CHANNEL_ID
    private val qaHistory = ArrayDeque<String>()
    private var qaAttempt = 0
    private var qaSamples = 0
    private var qaPosture = "none"
    private var qaStill = false
    private var qaSawLandscape = false
    private var qaOrientationRegistered = false
    private var qaProximityRegistered = false
    private var qaStartedMs = 0L

    private fun qaRecord(message: String) {
        if (!isQaBuild) return
        val entry = "#$qaAttempt $message"
        if (qaHistory.size >= 6) qaHistory.removeFirst()
        qaHistory.addLast(entry)
        runCatching {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun qaWatchSummary(): String =
        "${SystemClock.elapsedRealtime() - qaStartedMs}ms samples=$qaSamples posture=$qaPosture still=$qaStill landscape=$qaSawLandscape proximity=${if (!hasProximitySensor) "absent" else if (!proximityReceived) "pending" else if (isProximityNear) "near" else "far"} registered=$qaOrientationRegistered/$qaProximityRegistered"

    private val stopWatchRunnable = Runnable {
        StandByRuntimeState.log(this, "Sensor check timed out")
        if (isQaBuild) qaRecord("TIMEOUT ${qaWatchSummary()}")
        stopSensorWatch()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                Intent.ACTION_SCREEN_ON -> {
                    StandByRuntimeState.screenOffGuard.onScreenOn()
                    if (isQaBuild && watchActive) qaRecord("SCREEN_ON interrupted ${qaWatchSummary()}")
                    stopSensorWatch()
                    releaseAodWakeLock()
                }
                Intent.ACTION_USER_PRESENT -> {
                    if (getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true) {
                        StandByRuntimeState.screenOffGuard.onUserPresent()
                    }
                }
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!watchActive) return
            val now = SystemClock.elapsedRealtime()
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> {
                    val distance = event.values.firstOrNull() ?: return
                    if (!distance.isFinite() || distance < 0f) return
                    val near = distance < minOf(proximityMaxRange, 3f)
                    if (!proximityReceived || near != isProximityNear) {
                        StandByRuntimeState.log(this@StandByAutoTriggerService, "Proximity near=$near")
                    }
                    proximityReceived = true
                    if (near && !isProximityNear) proximityNearSinceElapsedMs = now
                    isProximityNear = near
                    if (isProximityNear) {
                        stabilityGate.reset()
                    }
                }

                Sensor.TYPE_LIGHT -> {
                    ambientLux = event.values.firstOrNull()
                }

                Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GRAVITY -> {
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
                    if (isQaBuild) {
                        qaSamples++
                        qaPosture = posture.name
                        qaStill = isStationary
                        if (posture == PhonePosture.LANDSCAPE) qaSawLandscape = true
                    }

                    val proximityReady = OrientationClassifier.isProximityReadyForStandBy(
                        hasProximitySensor = hasProximitySensor,
                        proximityReceived = proximityReceived
                    )

                    val stableLandscape = OrientationClassifier.shouldTriggerStandBy(
                        posture = posture,
                        isProximityNear = isProximityNear,
                        ambientLux = ambientLux,
                        isStationary = isStationary
                    )
                    val readyToWake = stabilityGate.update(now, stableLandscape && proximityReady)
                    if (stableLandscape) {
                        nonLandscapeSinceElapsedMs = 0L
                        if (readyToWake) {
                            StandByRuntimeState.log(
                                this@StandByAutoTriggerService,
                                "Landscape confirmed, proximity received=$proximityReceived"
                            )
                            if (isQaBuild) qaRecord("LANDSCAPE confirmed ${qaWatchSummary()}")
                            stopSensorWatch()
                            launchStandByAod()
                        }
                    } else {
                        if (!OrientationClassifier.isDefinitiveNonLandscape(posture, false, isStationary)) {
                            nonLandscapeSinceElapsedMs = 0L
                        } else if (nonLandscapeSinceElapsedMs == 0L) {
                            nonLandscapeSinceElapsedMs = now
                        }
                        val heldSince = if (isProximityNear) proximityNearSinceElapsedMs else nonLandscapeSinceElapsedMs
                        if (heldSince != 0L && OrientationClassifier.shouldEarlyExitSensorWatch(
                                posture = posture,
                                isProximityNear = isProximityNear,
                                nonLandscapeHeldMs = now - heldSince,
                                isStationary = isStationary,
                                allowPortraitRotationGrace = allowPortraitRotationGrace
                            )
                        ) {
                            StandByRuntimeState.log(
                                this@StandByAutoTriggerService,
                                "Sensor check ended early, posture=$posture, proximity near=$isProximityNear"
                            )
                            if (isQaBuild) qaRecord("EARLY_EXIT ${qaWatchSummary()}")
                            stopSensorWatch()
                        }
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        preferences = StandByPreferences.getInstance(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager

        ensureNotificationChannel()
        if (!startForegroundInternal()) {
            isServiceRunning = false
            stopSelf()
            return
        }
        registerScreenReceiver()
        isServiceRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        preferences.reload()
        if (!preferences.settings.value.autoAodEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isServiceRunning) {
            if (!startForegroundInternal()) {
                isServiceRunning = false
                stopSelf()
                return START_NOT_STICKY
            }
            isServiceRunning = true
        } else if (intent?.action == ACTION_REFRESH_LANGUAGE) {
            ensureNotificationChannel()
            runCatching {
                val manager = getSystemService(NotificationManager::class.java)
                manager?.notify(NOTIFICATION_ID, buildNotification())
            }
        }
        registerScreenReceiver()
        return START_STICKY
    }

    override fun onDestroy() {
        isServiceRunning = false
        stopSensorWatch()
        releaseAodWakeLock()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundInternal(): Boolean {
        val notification = buildNotification()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.isSuccess
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun onScreenOff() {
        if (isQaBuild) qaAttempt++
        // A new screen-off decision supersedes any unfinished sensor check.
        stopSensorWatch()
        if (StandByRuntimeState.screenOffGuard.shouldSuppressScreenOff()) {
            StandByRuntimeState.log(this, "Screen off after AOD dismissal, skipping automatic wake")
            qaRecord("GUARD suppressed after AOD dismissal")
            return
        }
        preferences.reload()
        if (!isAutoAodEligible()) {
            StandByRuntimeState.log(this, "Screen off ineligible for Auto-AOD")
            if (isQaBuild) qaRecord("INELIGIBLE enabled=${preferences.settings.value.autoAodEnabled} chargingOnly=${preferences.settings.value.autoAodChargingOnly} charging=${BatteryMonitor.isCurrentlyCharging(this)} foreground=${StandByRuntimeState.wasRecentlyInForeground()} dismissAgo=${StandByRuntimeState.elapsedSinceDismiss()}ms battery=${BatteryMonitor.getCurrentBatteryLevelPercent(this)}%")
            return
        }

        // On Android 10+, launching an activity from background needs overlay permission
        if (!SystemSettingsHelper.canDrawOverlays(this)) {
            StandByRuntimeState.log(this, "Screen off ignored, overlay permission missing")
            qaRecord("OVERLAY permission missing")
            return
        }

        StandByRuntimeState.log(this, "Screen off, starting sensor check")
        startSensorWatch()
    }

    private fun isAutoAodEligible(): Boolean {
        val settings = preferences.settings.value
        return OrientationClassifier.isEligibleForScreenOffTrigger(
            autoAodEnabled = settings.autoAodEnabled,
            chargingOnly = settings.autoAodChargingOnly,
            isCharging = BatteryMonitor.isCurrentlyCharging(this),
            wasStandByForeground = StandByRuntimeState.wasRecentlyInForeground(),
            elapsedSinceDismissMs = StandByRuntimeState.elapsedSinceDismiss(),
            lowBatteryGuardEnabled = settings.lowBatteryGuardEnabled,
            batteryLevelPercent = BatteryMonitor.getCurrentBatteryLevelPercent(this)
        )
    }

    private fun startSensorWatch() {
        stopSensorWatch()

        // Prefer TYPE_ACCELEROMETER so we measure both orientation and real-time motion/stillness
        val orientationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: run { qaRecord("NO orientation sensor"); return }

        val proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        isProximityNear = false
        hasProximitySensor = proximitySensor != null
        proximityReceived = false
        proximityMaxRange = proximitySensor?.maximumRange ?: 5f
        ambientLux = null
        stabilityGate.reset()
        prevAx = null
        prevAy = null
        prevAz = null
        nonLandscapeSinceElapsedMs = 0L
        proximityNearSinceElapsedMs = 0L
        allowPortraitRotationGrace = BatteryMonitor.isCurrentlyCharging(this)
        watchActive = true
        if (isQaBuild) {
            qaSamples = 0
            qaPosture = "none"
            qaStill = false
            qaSawLandscape = false
            qaStartedMs = SystemClock.elapsedRealtime()
        }

        // Brief partial wake lock so the CPU stays awake just long enough to sample orientation
        sensorWakeLock = runCatching {
            powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AMOLEDStandBy:SensorCheck"
            ).apply {
                setReferenceCounted(false)
                acquire(SENSOR_WATCH_TIMEOUT_MS + 1000L)
            }
        }.getOrNull()

        val orientationRegistered = sensorManager.registerListener(
            sensorListener,
            orientationSensor,
            SENSOR_WATCH_SAMPLING_US
        )
        val proximityRegistered = if (proximitySensor != null) {
            sensorManager.registerListener(
                sensorListener,
                proximitySensor,
                SENSOR_WATCH_SAMPLING_US
            )
        } else false
        if (isQaBuild) {
            qaOrientationRegistered = orientationRegistered
            qaProximityRegistered = proximityRegistered
            qaRecord("WATCH chargingGrace=$allowPortraitRotationGrace orientation=$orientationRegistered proximity=${if (proximitySensor == null) "absent" else proximityRegistered.toString()}")
        }
        if (lightSensor != null) {
            sensorManager.registerListener(
                sensorListener,
                lightSensor,
                SENSOR_WATCH_SAMPLING_US
            )
        }

        mainHandler.postDelayed(stopWatchRunnable, SENSOR_WATCH_TIMEOUT_MS)
    }

    private fun stopSensorWatch() {
        stabilityGate.reset()
        mainHandler.removeCallbacks(stopWatchRunnable)
        if (watchActive) {
            runCatching { sensorManager.unregisterListener(sensorListener) }
            watchActive = false
        }
        sensorWakeLock?.let { wl ->
            runCatching {
                if (wl.isHeld) wl.release()
            }
        }
        sensorWakeLock = null
    }

    private fun releaseAodWakeLock() {
        aodWakeLock?.let { wl ->
            runCatching {
                if (wl.isHeld) wl.release()
            }
        }
        aodWakeLock = null
    }

    private fun launchStandByAod() {
        // Double-check screen is still off before waking into AOD
        if (powerManager.isInteractive) {
            StandByRuntimeState.log(this, "Auto-AOD wake canceled, screen already interactive")
            qaRecord("WAKE canceled: screen interactive")
            return
        }

        if (!isAutoAodEligible()) {
            StandByRuntimeState.log(this, "Auto-AOD wake canceled, eligibility changed during sensor check")
            qaRecord("WAKE canceled: eligibility changed")
            return
        }

        // Wake the screen dimly right as MainActivity starts so One UI transitions cleanly
        releaseAodWakeLock()
        aodWakeLock = runCatching {
            @Suppress("DEPRECATION")
            powerManager.newWakeLock(
                PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "AMOLEDStandBy:AodWake"
            ).apply {
                setReferenceCounted(false)
                acquire(2500L)
            }
        }.getOrNull()

        val launchIntent = MainActivity.createAodIntent(this)
        runCatching { startActivity(launchIntent) }.onSuccess {
            qaRecord("WAKE activity requested")
        }.onFailure {
            StandByRuntimeState.log(this, "Auto-AOD activity launch failed: ${it.javaClass.simpleName}")
            qaRecord("WAKE failed: ${it.javaClass.simpleName}")
            releaseAodWakeLock()
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val strings = AppStringsProvider.forLanguage(preferences.settings.value.language)
        val channel = NotificationChannel(
            notificationChannelId,
            if (isQaBuild) "Onyx QA diagnostics" else strings.serviceChannelName,
            if (isQaBuild) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = strings.serviceChannelDesc
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val strings = AppStringsProvider.forLanguage(preferences.settings.value.language)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, notificationChannelId)
            .setSmallIcon(R.drawable.ic_stat_standby)
            .setContentTitle(if (isQaBuild) "Onyx StandBy QA diagnostics" else strings.serviceNotifTitle)
            .setContentText(if (isQaBuild) qaHistory.lastOrNull() ?: "QA: waiting for screen off" else strings.serviceNotifBody)
            .apply {
                if (isQaBuild) setStyle(NotificationCompat.BigTextStyle().bigText(qaHistory.joinToString("\n").ifEmpty { "QA: waiting for screen off" }))
            }
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(if (isQaBuild) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val ACTION_REFRESH_LANGUAGE = "com.standby.amoled.action.REFRESH_LANGUAGE"
        private const val CHANNEL_ID = "standby_auto_aod_channel"
        private const val NOTIFICATION_ID = 1042
        private const val SENSOR_WATCH_TIMEOUT_MS = 6500L
        private const val SENSOR_WATCH_SAMPLING_US = 100_000
        private const val REQUIRED_STILL_LANDSCAPE_MS = 1200L

        @Volatile
        private var isServiceRunning = false

        fun syncServiceState(context: Context, enabled: Boolean) {
            if (enabled) {
                start(context)
            } else {
                stop(context)
            }
            StandByTileService.requestTileSync(context)
        }

        fun start(context: Context) {
            if (isServiceRunning) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, StandByAutoTriggerService::class.java)
            runCatching {
                ContextCompat.startForegroundService(appContext, intent)
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, StandByAutoTriggerService::class.java)
            runCatching {
                appContext.stopService(intent)
            }
        }

        fun refreshLanguage(context: Context) {
            if (!isServiceRunning) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, StandByAutoTriggerService::class.java).apply {
                action = ACTION_REFRESH_LANGUAGE
            }
            runCatching {
                appContext.startService(intent)
            }
        }
    }
}
