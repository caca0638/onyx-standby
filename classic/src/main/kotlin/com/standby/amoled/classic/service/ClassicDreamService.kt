package com.standby.amoled.classic.service

import android.os.Build
import android.service.dreams.DreamService
import android.view.View
import android.view.WindowManager
import com.standby.amoled.classic.core.ClassicPreferences
import com.standby.amoled.classic.core.ClassicSettings
import com.standby.amoled.classic.system.ClassicPhotoStore
import com.standby.amoled.classic.ui.ClassicStandByRootView

/**
 * Android Daydream / Screen Saver service compatible with Android 4.2–7.1 (API 17+).
 * Launches Onyx Classic automatically while charging when selected in Display Settings.
 */
class ClassicDreamService : DreamService() {

    private var rootView: ClassicStandByRootView? = null
    private var photoStore: ClassicPhotoStore? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = true

        window?.let { win ->
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                win.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                    )
            }
        }

        val prefs = ClassicPreferences(this)
        val store = ClassicPhotoStore(this) { frame ->
            rootView?.onPhotoFrameUpdated(frame)
        }.apply { loadExisting() }
        photoStore = store

        val view = ClassicStandByRootView(
            context = this,
            preferences = prefs,
            photoStore = store,
            isDreamMode = true,
            onBrightnessChanged = { level ->
                window?.let { win ->
                    val clamped = level.coerceIn(ClassicSettings.MIN_BRIGHTNESS, 1f)
                    val attrs = win.attributes
                    if (attrs.screenBrightness != clamped) {
                        attrs.screenBrightness = clamped
                        win.attributes = attrs
                    }
                }
            },
            onExitDream = { finish() }
        )
        rootView = view
        setContentView(view)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        rootView?.onHostResume()
    }

    override fun onDreamingStopped() {
        rootView?.onHostPause()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        rootView?.onHostDestroy()
        rootView = null
        photoStore?.release()
        photoStore = null
        super.onDetachedFromWindow()
    }
}
