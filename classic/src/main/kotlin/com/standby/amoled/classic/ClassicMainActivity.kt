package com.standby.amoled.classic

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.view.WindowManager
import com.standby.amoled.classic.core.ClassicBackgroundMode
import com.standby.amoled.classic.core.ClassicPreferences
import com.standby.amoled.classic.core.ClassicSettings
import com.standby.amoled.classic.system.ClassicPhotoStore
import com.standby.amoled.classic.ui.ClassicStandByRootView

class ClassicMainActivity : Activity() {

    private lateinit var preferences: ClassicPreferences
    private lateinit var photoStore: ClassicPhotoStore
    private lateinit var rootView: ClassicStandByRootView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        hideSystemBars()

        preferences = ClassicPreferences(this)
        photoStore = ClassicPhotoStore(this) { frame ->
            if (::rootView.isInitialized) {
                rootView.onPhotoFrameUpdated(frame)
            }
        }
        photoStore.loadExisting()

        rootView = ClassicStandByRootView(
            context = this,
            preferences = preferences,
            photoStore = photoStore,
            isDreamMode = false,
            onBrightnessChanged = { level -> applyWindowBrightness(level) },
            onPickPhotos = { launchPhotoPicker() },
            onPickAlbum = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                { launchAlbumPicker() }
            } else {
                null
            }
        )
        setContentView(rootView)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        rootView.onHostResume()
    }

    override fun onPause() {
        rootView.onHostPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::rootView.isInitialized) {
            rootView.onHostDestroy()
        }
        if (::photoStore.isInitialized) {
            photoStore.release()
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (::rootView.isInitialized && rootView.handleBackPressed()) {
            return
        }
        super.onBackPressed()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null || !::photoStore.isInitialized) return
        when (requestCode) {
            REQ_PICK_PHOTOS -> {
                val uris = ArrayList<Uri>()
                val clip = data.clipData
                if (clip != null) {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i).uri?.let { uris.add(it) }
                    }
                } else {
                    data.data?.let { uris.add(it) }
                }
                for (uri in uris) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
                if (uris.isNotEmpty()) {
                    photoStore.setPickedPhotos(uris) { count ->
                        if (count > 0) {
                            preferences.update { it.copy(backgroundMode = ClassicBackgroundMode.PHOTO) }
                        }
                    }
                }
            }

            REQ_PICK_ALBUM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val treeUri = data.data ?: return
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
                photoStore.setAlbumTree(treeUri, folderName) { count ->
                    if (count > 0) {
                        preferences.update { it.copy(backgroundMode = ClassicBackgroundMode.PHOTO) }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun launchPhotoPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        runCatching { startActivityForResult(intent, REQ_PICK_PHOTOS) }
    }

    @Suppress("DEPRECATION")
    @android.annotation.TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private fun launchAlbumPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        runCatching { startActivityForResult(intent, REQ_PICK_ALBUM) }
    }

    private fun applyWindowBrightness(level: Float) {
        val clamped = level.coerceIn(ClassicSettings.MIN_BRIGHTNESS, 1f)
        val attrs = window.attributes
        if (attrs.screenBrightness != clamped) {
            attrs.screenBrightness = clamped
            window.attributes = attrs
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        }
    }

    companion object {
        private const val REQ_PICK_PHOTOS = 4101
        private const val REQ_PICK_ALBUM = 4102
    }
}
