package com.standby.amoled.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.standby.amoled.system.SystemSettingsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class MediaPlaybackUiState(
    val hasPermission: Boolean = false,
    val hasActiveSession: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val appName: String = "",
    val isPlaying: Boolean = false,
    val artwork: ImageBitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val lastPositionUpdateElapsedMs: Long = 0L,
    val playbackSpeed: Float = 1f
) {
    fun currentPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (durationMs <= 0L) return 0L
        if (!isPlaying || lastPositionUpdateElapsedMs <= 0L) {
            return positionMs.coerceIn(0L, durationMs)
        }
        val delta = ((nowElapsedMs - lastPositionUpdateElapsedMs) * playbackSpeed).toLong()
        return (positionMs + delta).coerceIn(0L, durationMs)
    }
}

class MediaPlaybackMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artworkScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appNameCache = ConcurrentHashMap<String, String>()
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerComponent =
        ComponentName(appContext, StandByNotificationListenerService::class.java)

    private val _state = MutableStateFlow(MediaPlaybackUiState())
    val state: StateFlow<MediaPlaybackUiState> = _state.asStateFlow()

    private var activeControllers: List<MediaController> = emptyList()
    private var selectedController: MediaController? = null
    private var isListening = false

    private var artworkJob: Job? = null
    private var cachedTrackKey: String? = null
    private var cachedArtworkSignature: Long? = null
    private var cachedArtwork: ImageBitmap? = null

    private val controllerCallbacks = mutableMapOf<MediaController, MediaController.Callback>()

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateControllers(controllers.orEmpty())
        }

    fun start() {
        val hasPerm = SystemSettingsHelper.isNotificationListenerEnabled(appContext)
        if (!hasPerm) {
            stopInternal()
            _state.value = MediaPlaybackUiState(hasPermission = false)
            return
        }

        if (!isListening) {
            runCatching {
                mediaSessionManager.addOnActiveSessionsChangedListener(
                    sessionsChangedListener,
                    listenerComponent,
                    mainHandler
                )
                isListening = true
            }.onFailure {
                _state.value = MediaPlaybackUiState(hasPermission = false)
                return
            }
        }

        runCatching {
            val controllers = mediaSessionManager.getActiveSessions(listenerComponent)
            updateControllers(controllers)
        }.onFailure {
            _state.value = MediaPlaybackUiState(hasPermission = false)
        }
    }

    fun refresh() {
        start()
    }

    fun stop() {
        stopInternal()
    }

    fun release() {
        stopInternal()
        artworkScope.cancel()
        cachedTrackKey = null
        cachedArtworkSignature = null
        cachedArtwork = null
    }

    private fun stopInternal() {
        artworkJob?.cancel()
        artworkJob = null
        if (isListening) {
            runCatching {
                mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            }
            isListening = false
        }
        clearControllerCallbacks()
        activeControllers = emptyList()
        selectedController = null
    }

    private fun clearControllerCallbacks() {
        controllerCallbacks.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        controllerCallbacks.clear()
    }

    private fun updateControllers(controllers: List<MediaController>) {
        clearControllerCallbacks()
        activeControllers = controllers

        controllers.forEach { controller ->
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    recomputeState(metadataChanged = false)
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    recomputeState(metadataChanged = true)
                }

                override fun onSessionDestroyed() {
                    controllerCallbacks.remove(controller)?.let { cb ->
                        runCatching { controller.unregisterCallback(cb) }
                    }
                    activeControllers = activeControllers.filterNot { it === controller }
                    recomputeState(metadataChanged = true)
                }
            }
            runCatching {
                controller.registerCallback(callback, mainHandler)
                controllerCallbacks[controller] = callback
            }
        }

        recomputeState(metadataChanged = true)
    }

    private fun recomputeState(metadataChanged: Boolean = true) {
        val previousController = selectedController
        val chosen = pickBestController(activeControllers)
        selectedController = chosen

        if (chosen == null) {
            artworkJob?.cancel()
            artworkJob = null
            cachedTrackKey = null
            cachedArtworkSignature = null
            cachedArtwork = null
            _state.value = MediaPlaybackUiState(
                hasPermission = true,
                hasActiveSession = false
            )
            return
        }

        val playback = chosen.playbackState
        val playbackStateCode = playback?.state ?: PlaybackState.STATE_NONE
        val isPlaying = playbackStateCode == PlaybackState.STATE_PLAYING ||
            playbackStateCode == PlaybackState.STATE_BUFFERING
        val positionMs = playback?.position?.coerceAtLeast(0L) ?: 0L
        val lastPositionUpdateElapsedMs =
            playback?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime()
        val playbackSpeed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1f

        // Fast path: playback state changed on the same controller -> skip metadata & Bitmap IPC entirely
        if (!metadataChanged && chosen === previousController && _state.value.hasActiveSession) {
            _state.update { current ->
                current.copy(
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    lastPositionUpdateElapsedMs = lastPositionUpdateElapsedMs,
                    playbackSpeed = playbackSpeed
                )
            }
            return
        }

        val metadata = chosen.metadata

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            ?: ""

        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: ""

        val trackKey = "${chosen.packageName.orEmpty()}|$title|$artist"
        val rawArt = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L

        artworkJob?.cancel()
        artworkJob = null
        val rawArtSignature = rawArt?.let { computeFastArtworkSignature(it) }
        if (rawArt == null) {
            cachedTrackKey = null
            cachedArtworkSignature = null
            cachedArtwork = null
        }
        val immediateArtwork = cachedArtwork.takeIf { trackKey == cachedTrackKey }
        val isIdenticalCachedArtwork = rawArt != null &&
            trackKey == cachedTrackKey &&
            rawArtSignature != null &&
            rawArtSignature == cachedArtworkSignature &&
            cachedArtwork != null

        _state.value = MediaPlaybackUiState(
            hasPermission = true,
            hasActiveSession = true,
            title = title,
            artist = artist,
            appName = resolveAppName(chosen.packageName),
            isPlaying = isPlaying,
            artwork = immediateArtwork,
            durationMs = duration,
            positionMs = positionMs,
            lastPositionUpdateElapsedMs = lastPositionUpdateElapsedMs,
            playbackSpeed = playbackSpeed
        )

        if (rawArt != null && !isIdenticalCachedArtwork) {
            artworkJob = artworkScope.launch {
                val processed = withContext(Dispatchers.Default) {
                    runCatching {
                        val scaled = downscaleIfNeeded(rawArt, maxDim = 512)
                        immediateArtwork?.takeIf { scaled.sameAs(it.asAndroidBitmap()) }
                            ?: scaled.asImageBitmap()
                    }.getOrNull()
                } ?: return@launch
                // A canceled job cannot publish after a new metadata update or after stop().
                cachedTrackKey = trackKey
                cachedArtworkSignature = rawArtSignature
                cachedArtwork = processed
                _state.update { it.copy(artwork = processed) }
            }
        }
    }

    private fun pickBestController(controllers: List<MediaController>): MediaController? {
        if (controllers.isEmpty()) return null
        val playing = controllers.firstOrNull {
            val s = it.playbackState?.state
            s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
        }
        if (playing != null) return playing

        val pausedWithMetadata = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PAUSED && it.metadata != null
        }
        if (pausedWithMetadata != null) return pausedWithMetadata

        return controllers.firstOrNull { it.metadata != null } ?: controllers.first()
    }

    private fun resolveAppName(packageName: String?): String {
        if (packageName.isNullOrBlank()) return ""
        return appNameCache.getOrPut(packageName) {
            runCatching {
                val pm = appContext.packageManager
                val appInfo = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(appInfo).toString()
            }.getOrElse {
                fallbackAppName(packageName)
            }
        }
    }

    private fun fallbackAppName(packageName: String): String {
        return when (packageName) {
            "com.spotify.music" -> "Spotify"
            "com.google.android.apps.youtube.music" -> "YouTube Music"
            "com.google.android.youtube" -> "YouTube"
            "com.sec.android.app.music" -> "Samsung Music"
            "com.apple.android.music" -> "Apple Music"
            "deezer.android.app" -> "Deezer"
            "com.soundcloud.android" -> "SoundCloud"
            else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercaseChar() }
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun computeFastArtworkSignature(bitmap: Bitmap): Long {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0 || bitmap.isRecycled) return 0L
        var hash = (w.toLong() shl 32) xor h.toLong()
        val samples = 4
        for (ry in 0 until samples) {
            val py = ((ry + 0.5f) * h / samples).toInt().coerceIn(0, h - 1)
            for (rx in 0 until samples) {
                val px = ((rx + 0.5f) * w / samples).toInt().coerceIn(0, w - 1)
                hash = hash * 31L + bitmap.getPixel(px, py).toLong()
            }
        }
        return hash
    }

    fun togglePlayPause() {
        val controller = selectedController ?: return
        val controls = controller.transportControls
        val state = controller.playbackState?.state
        runCatching {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controls.pause()
            } else {
                controls.play()
            }
        }
    }

    fun skipNext() {
        runCatching { selectedController?.transportControls?.skipToNext() }
    }

    fun skipPrevious() {
        runCatching { selectedController?.transportControls?.skipToPrevious() }
    }
}
