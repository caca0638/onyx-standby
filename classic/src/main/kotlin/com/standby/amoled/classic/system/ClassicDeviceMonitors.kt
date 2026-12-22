package com.standby.amoled.classic.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.service.ClassicNotificationListenerService
import java.util.Calendar
import java.util.concurrent.Executors

data class ClassicBatteryInfo(
    val percent: Int = 100,
    val isCharging: Boolean = false,
    val isFull: Boolean = false
)

internal data class ClassicNextAlarm(
    val label: String,
    val isCalendarReminder: Boolean = false,
    val triggerTimeMs: Long? = null
)

data class ClassicMediaInfo(
    val hasPermission: Boolean = false,
    val isLegacyApi19Mode: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP,
    val hasActiveSession: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val appLabel: String = "",
    val artwork: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val lastUpdateElapsedMs: Long = 0L,
    val playbackSpeed: Float = 1f
) {
    fun currentPositionMs(nowElapsedMs: Long): Long {
        if (durationMs <= 0L) return 0L
        if (!isPlaying) return positionMs.coerceIn(0L, durationMs)
        val delta = (nowElapsedMs - lastUpdateElapsedMs).coerceAtLeast(0L)
        val advanced = positionMs + (delta * playbackSpeed.coerceIn(0.25f, 3f)).toLong()
        return advanced.coerceIn(0L, durationMs)
    }
}

object ClassicDeviceQueries {
    fun hasNotificationAccess(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabled.contains(context.packageName)
    }

    fun openNotificationAccessSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        } else {
            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openDreamSettings(context: Context) {
        val intent = Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    internal fun queryNextAlarm(
        context: Context,
        use24Hour: Boolean,
        amLabel: String,
        pmLabel: String
    ): ClassicNextAlarm? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return Api21AlarmHelper.nextAlarm(context, use24Hour, amLabel, pmLabel)
        }
        @Suppress("DEPRECATION")
        val raw = Settings.System.getString(
            context.contentResolver,
            Settings.System.NEXT_ALARM_FORMATTED
        )?.trim().orEmpty()
        return raw.takeIf { it.isNotEmpty() }?.let { ClassicNextAlarm(label = it) }
    }

    internal fun isCalendarReminderSource(creatorPackage: String?): Boolean = when (creatorPackage) {
        "com.android.providers.calendar",
        "com.android.calendar",
        "com.google.android.calendar",
        "com.samsung.android.calendar" -> true
        else -> false
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.LOLLIPOP)
private object Api21AlarmHelper {
    fun nextAlarm(
        context: Context,
        use24Hour: Boolean,
        amLabel: String,
        pmLabel: String
    ): ClassicNextAlarm? {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val info = runCatching { am.nextAlarmClock }.getOrNull() ?: return null
        val triggerMs = info.triggerTime.takeIf { it > 0L } ?: return null
        val cal = Calendar.getInstance().apply { timeInMillis = triggerMs }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = ClassicClockMath.formatTwoDigits(cal.get(Calendar.MINUTE))
        val label = if (use24Hour) {
            "${ClassicClockMath.formatTwoDigits(hour24)}:$minute"
        } else {
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            val suffix = if (hour24 >= 12) pmLabel else amLabel
            "$hour12:$minute $suffix"
        }
        return ClassicNextAlarm(
            label = label,
            isCalendarReminder = ClassicDeviceQueries.isCalendarReminderSource(info.showIntent?.creatorPackage),
            triggerTimeMs = triggerMs
        )
    }
}

class ClassicAlarmMonitor(
    context: Context,
    private val onChange: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            onChange()
        }
    }

    private val legacyObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            onChange()
        }
    }

    fun start() {
        if (registered) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val filter = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Api33ReceiverHelper.registerNotExported(appContext, receiver, filter)
                } else {
                    @Suppress("DEPRECATION")
                    appContext.registerReceiver(receiver, filter)
                }
                registered = true
            }
        } else {
            @Suppress("DEPRECATION")
            val uri = Settings.System.getUriFor(Settings.System.NEXT_ALARM_FORMATTED)
            if (uri != null) {
                runCatching {
                    appContext.contentResolver.registerContentObserver(uri, false, legacyObserver)
                    registered = true
                }
            }
        }
    }

    fun stop() {
        if (!registered) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            runCatching { appContext.unregisterReceiver(receiver) }
        } else {
            runCatching { appContext.contentResolver.unregisterContentObserver(legacyObserver) }
        }
        registered = false
    }
}

@android.annotation.TargetApi(Build.VERSION_CODES.TIRAMISU)
private object Api33ReceiverHelper {
    fun registerNotExported(context: Context, receiver: BroadcastReceiver, filter: IntentFilter) {
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }
}

class ClassicBatteryMonitor(
    context: Context,
    private val onChange: (ClassicBatteryInfo) -> Unit
) {
    private val appContext = context.applicationContext
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent != null) {
                onChange(parse(intent))
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching { appContext.registerReceiver(receiver, filter) }.getOrNull()
        registered = true
        if (sticky != null) {
            onChange(parse(sticky))
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { appContext.unregisterReceiver(receiver) }
        registered = false
    }

    private fun parse(intent: Intent): ClassicBatteryInfo {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING
        val full = status == BatteryManager.BATTERY_STATUS_FULL || (charging && pct >= 100)
        return ClassicBatteryInfo(percent = pct, isCharging = charging, isFull = full)
    }
}

/**
 * Dual-mode media bridge:
 * - Android 5.0–7.1 (API 21+): MediaSessionManager with track metadata, play state, & 256px album art
 * - Android 4.4 (API 19–20): AudioManager hardware media-key dispatch (Play/Pause, Next, Previous)
 */
class ClassicMediaBridge(
    context: Context,
    private val onUpdate: (ClassicMediaInfo) -> Unit
) {
    private interface MediaSessionBackend {
        fun stop()
        fun release()
        fun refresh()
        fun togglePlayPause(): Boolean
        fun skipNext(): Boolean
        fun skipPrevious(): Boolean
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val listenerComponent = ComponentName(appContext, ClassicNotificationListenerService::class.java)
    private val appNameCache = HashMap<String, String>()

    @Volatile
    private var started = false

    private val api21Backend: MediaSessionBackend? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        Api21MediaSessionBackend(
            appContext = appContext,
            mainHandler = mainHandler,
            worker = worker,
            listenerComponent = listenerComponent,
            appNameCache = appNameCache,
            isStarted = { started },
            onUpdate = onUpdate
        )
    } else {
        null
    }

    fun start() {
        started = true
        refresh()
    }

    fun stop() {
        started = false
        api21Backend?.stop()
    }

    fun release() {
        stop()
        api21Backend?.release()
        worker.shutdownNow()
    }

    fun refresh() {
        if (!started) return
        if (api21Backend == null) {
            val hasPerm = ClassicDeviceQueries.hasNotificationAccess(appContext)
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val playing = runCatching { am?.isMusicActive == true }.getOrDefault(false)
            onUpdate(
                ClassicMediaInfo(
                    hasPermission = hasPerm,
                    isLegacyApi19Mode = true,
                    hasActiveSession = playing,
                    isPlaying = playing
                )
            )
            return
        }
        if (!ClassicDeviceQueries.hasNotificationAccess(appContext)) {
            api21Backend.stop()
            onUpdate(ClassicMediaInfo(hasPermission = false, isLegacyApi19Mode = false))
            return
        }
        api21Backend.refresh()
    }

    fun togglePlayPause() {
        if (api21Backend?.togglePlayPause() == true) return
        sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun skipNext() {
        if (api21Backend?.skipNext() == true) return
        sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun skipPrevious() {
        if (api21Backend?.skipPrevious() == true) return
        sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    private fun sendMediaKey(keyCode: Int) {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
        val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
        runCatching {
            am.dispatchMediaKeyEvent(down)
            am.dispatchMediaKeyEvent(up)
        }
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private class Api21MediaSessionBackend(
        private val appContext: Context,
        private val mainHandler: Handler,
        private val worker: java.util.concurrent.ExecutorService,
        private val listenerComponent: ComponentName,
        private val appNameCache: HashMap<String, String>,
        private val isStarted: () -> Boolean,
        private val onUpdate: (ClassicMediaInfo) -> Unit
    ) : MediaSessionBackend {

        private var activeController: MediaController? = null
        private var lastArtworkKey: String? = null
        private var cachedArtwork: Bitmap? = null

        private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateFromControllers(controllers.orEmpty())
        }

        private val controllerCallback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (isStarted()) refresh()
            }

            override fun onMetadataChanged(metadata: MediaMetadata?) {
                if (isStarted()) refresh()
            }
        }

        override fun stop() {
            detachController()
            val mgr = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            if (mgr != null) {
                runCatching { mgr.removeOnActiveSessionsChangedListener(sessionsListener) }
            }
        }

        override fun release() {
            cachedArtwork = null
        }

        override fun refresh() {
            val mgr = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            if (mgr != null) {
                runCatching {
                    mgr.removeOnActiveSessionsChangedListener(sessionsListener)
                    mgr.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                    val sessions = mgr.getActiveSessions(listenerComponent)
                    updateFromControllers(sessions)
                }.onFailure {
                    onUpdate(ClassicMediaInfo(hasPermission = false, isLegacyApi19Mode = false))
                }
            }
        }

        override fun togglePlayPause(): Boolean {
            val c = activeController ?: return false
            val isPlaying = c.playbackState?.state == PlaybackState.STATE_PLAYING
            if (isPlaying) c.transportControls.pause() else c.transportControls.play()
            return true
        }

        override fun skipNext(): Boolean {
            val c = activeController ?: return false
            c.transportControls.skipToNext()
            return true
        }

        override fun skipPrevious(): Boolean {
            val c = activeController ?: return false
            c.transportControls.skipToPrevious()
            return true
        }

        private fun updateFromControllers(controllers: List<MediaController>) {
            val preferred = controllers.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: controllers.firstOrNull()

            if (preferred == null) {
                detachController()
                lastArtworkKey = null
                cachedArtwork = null
                onUpdate(ClassicMediaInfo(hasPermission = true, isLegacyApi19Mode = false, hasActiveSession = false))
                return
            }

            if (activeController?.sessionToken != preferred.sessionToken) {
                detachController()
                activeController = preferred
                runCatching { preferred.registerCallback(controllerCallback, mainHandler) }
            }

            val playback = preferred.playbackState
            val stateCode = playback?.state ?: PlaybackState.STATE_NONE
            val isPlaying = stateCode == PlaybackState.STATE_PLAYING || stateCode == PlaybackState.STATE_BUFFERING
            val meta = preferred.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?.trim()?.takeIf { it.isNotEmpty() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?.trim()?.takeIf { it.isNotEmpty() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.trim().orEmpty()
            val appLabel = resolveAppName(preferred.packageName)
            val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
            val posMs = playback?.position?.coerceAtLeast(0L) ?: 0L
            val speed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1f
            val posUpdatedMs = playback?.lastPositionUpdateTime?.takeIf { it > 0L }
                ?: android.os.SystemClock.elapsedRealtime()
            val artworkKey = "$title|$artist|${preferred.packageName}"

            val rawBitmap = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)

            if (rawBitmap != null && artworkKey != lastArtworkKey) {
                lastArtworkKey = artworkKey
                worker.execute {
                    val scaled = scaleDownBitmap(rawBitmap, 256)
                    mainHandler.post {
                        if (isStarted() && artworkKey == lastArtworkKey) {
                            cachedArtwork = scaled
                            onUpdate(
                                ClassicMediaInfo(
                                    hasPermission = true,
                                    isLegacyApi19Mode = false,
                                    hasActiveSession = true,
                                    isPlaying = isPlaying,
                                    title = title,
                                    artist = artist,
                                    appLabel = appLabel,
                                    artwork = scaled,
                                    durationMs = durationMs,
                                    positionMs = posMs,
                                    lastUpdateElapsedMs = posUpdatedMs,
                                    playbackSpeed = speed
                                )
                            )
                        }
                    }
                }
            } else if (rawBitmap == null) {
                lastArtworkKey = artworkKey
                cachedArtwork = null
            }

            onUpdate(
                ClassicMediaInfo(
                    hasPermission = true,
                    isLegacyApi19Mode = false,
                    hasActiveSession = true,
                    isPlaying = isPlaying,
                    title = title,
                    artist = artist,
                    appLabel = appLabel,
                    artwork = cachedArtwork,
                    durationMs = durationMs,
                    positionMs = posMs,
                    lastUpdateElapsedMs = posUpdatedMs,
                    playbackSpeed = speed
                )
            )
        }

        private fun detachController() {
            runCatching { activeController?.unregisterCallback(controllerCallback) }
            activeController = null
        }

        private fun resolveAppName(pkg: String): String {
            appNameCache[pkg]?.let { return it }
            val pm = appContext.packageManager
            val label = runCatching {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(pkg.substringAfterLast('.'))
            appNameCache[pkg] = label
            return label
        }

        private fun scaleDownBitmap(src: Bitmap, maxPx: Int): Bitmap {
            val w = src.width
            val h = src.height
            if (w <= maxPx && h <= maxPx) return src
            val ratio = minOf(maxPx.toFloat() / w.toFloat(), maxPx.toFloat() / h.toFloat())
            val targetW = (w * ratio).toInt().coerceAtLeast(1)
            val targetH = (h * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(src, targetW, targetH, true)
        }
    }
}
