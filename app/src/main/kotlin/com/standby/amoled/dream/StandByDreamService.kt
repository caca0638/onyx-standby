package com.standby.amoled.dream

import android.os.Build
import android.service.dreams.DreamService
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.standby.amoled.data.PhotoThemeStore
import com.standby.amoled.data.StandByPreferences
import com.standby.amoled.media.MediaPlaybackMonitor
import com.standby.amoled.system.StandByAutoTriggerService
import com.standby.amoled.system.StandByRuntimeState
import com.standby.amoled.system.WindowDisplayHelper
import com.standby.amoled.ui.standby.StandByScreen
import com.standby.amoled.ui.theme.AMOLEDStandByTheme

/**
 * Android Screen Saver (DreamService) entry point.
 * Automatically activates while charging when selected under
 * Settings -> Display -> Screen saver -> Onyx StandBy on any Android 8.0+ device.
 */
class StandByDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    private lateinit var preferences: StandByPreferences
    private lateinit var mediaMonitor: MediaPlaybackMonitor
    private lateinit var photoStore: PhotoThemeStore

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        preferences = StandByPreferences.getInstance(this)
        mediaMonitor = MediaPlaybackMonitor(this)
        photoStore = PhotoThemeStore(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = true

        window?.let { win ->
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                win.attributes = win.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                win.attributes = win.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            WindowDisplayHelper.applyLowRefreshRate(win)
            WindowInsetsControllerCompat(win, win.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            win.decorView.setViewTreeLifecycleOwner(this)
            win.decorView.setViewTreeSavedStateRegistryOwner(this)
            win.decorView.setViewTreeViewModelStoreOwner(this)
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(this@StandByDreamService)
            setViewTreeSavedStateRegistryOwner(this@StandByDreamService)
            setViewTreeViewModelStoreOwner(this@StandByDreamService)
            setContent {
                AMOLEDStandByTheme {
                    StandByScreen(
                        preferences = preferences,
                        mediaMonitor = mediaMonitor,
                        photoStore = photoStore,
                        isDreamMode = true,
                        onExitDream = { finish() },
                        onAutoAodEnabledChanged = { enabled ->
                            StandByAutoTriggerService.syncServiceState(this@StandByDreamService, enabled)
                        },
                        onBrightnessChanged = { level ->
                            applyWindowBrightness(level)
                        },
                        onRequestUnlock = { _ ->
                            finish()
                        }
                    )
                }
            }
        }

        setContentView(composeView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        photoStore.loadExisting()
        StandByRuntimeState.markForeground(isAodSession = false)
        window?.let { WindowDisplayHelper.applyLowRefreshRate(it) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        stopDreamSession()
        super.onDreamingStopped()
    }

    private fun stopDreamSession() {
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        StandByRuntimeState.markPaused()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    override fun onDetachedFromWindow() {
        // The composition belongs to the window. The owners and coroutine scopes belong to the service.
        stopDreamSession()
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        stopDreamSession()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        mediaMonitor.release()
        photoStore.release()
        store.clear()
        super.onDestroy()
    }

    private fun applyWindowBrightness(level: Float) {
        val win = window ?: return
        WindowDisplayHelper.applyBrightness(win, level)
    }
}
