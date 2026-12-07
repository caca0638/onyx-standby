package com.standby.amoled.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.standby.amoled.ui.theme.PhotoHarmony
import com.standby.amoled.ui.theme.PhotoPaletteExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream

@Immutable
data class PhotoWallpaperItem(
    val id: String,
    val filePath: String,
    val thumbnail: ImageBitmap?
)

@Immutable
data class ActivePhotoFrame(
    val id: String,
    val bitmap: ImageBitmap,
    val harmony: PhotoHarmony
)

/**
 * Privacy-safe, zero-permission wallpaper gallery stored inside app-private filesDir/wallpapers/.
 * All bitmap decoding, EXIF orientation, downsampling, and adaptive color extraction run off Main Thread.
 */
class PhotoThemeStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val wallpaperDir = File(appContext.filesDir, WALLPAPER_DIR_NAME)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ioMutex = Mutex()

    private val _items = MutableStateFlow<List<PhotoWallpaperItem>>(emptyList())
    val items: StateFlow<List<PhotoWallpaperItem>> = _items.asStateFlow()

    private val _activeFrame = MutableStateFlow<ActivePhotoFrame?>(null)
    val activeFrame: StateFlow<ActivePhotoFrame?> = _activeFrame.asStateFlow()

    private val thumbnailCache = HashMap<String, ImageBitmap>()
    private var cachedFrame: ActivePhotoFrame? = null

    fun loadExisting() {
        scope.launch {
            ioMutex.withLock {
                refreshLocked(preferredId = prefs.getString(KEY_ACTIVE_PHOTO_ID, null))
            }
        }
    }

    fun importUris(uris: List<Uri>, onImported: (Int) -> Unit = {}) {
        if (uris.isEmpty()) return
        scope.launch {
            val importedIds = mutableListOf<String>()
            ioMutex.withLock {
                if (!wallpaperDir.exists()) {
                    wallpaperDir.mkdirs()
                }
                val existingCount = listWallpaperFiles().size
                val remainingSlots = (MAX_PHOTOS - existingCount).coerceAtLeast(0)
                val targetUris = uris.take(remainingSlots)
                val baseStamp = System.currentTimeMillis()

                targetUris.forEachIndexed { idx, uri ->
                    val id = "photo_${baseStamp}_$idx.jpg"
                    val outFile = File(wallpaperDir, id)
                    val saved = runCatching { saveNormalizedWallpaper(uri, outFile) }.getOrDefault(false)
                    if (saved) {
                        importedIds += id
                    } else {
                        outFile.delete()
                    }
                }
                val preferred = importedIds.firstOrNull() ?: prefs.getString(KEY_ACTIVE_PHOTO_ID, null)
                refreshLocked(preferredId = preferred)
            }
            if (importedIds.isNotEmpty()) {
                launch(Dispatchers.Main) {
                    onImported(importedIds.size)
                }
            }
        }
    }

    fun selectPhoto(id: String) {
        scope.launch {
            ioMutex.withLock {
                refreshLocked(preferredId = id)
            }
        }
    }

    fun advanceNext() {
        scope.launch {
            ioMutex.withLock {
                val list = _items.value
                if (list.size <= 1) return@withLock
                val currentId = _activeFrame.value?.id
                val currentIndex = list.indexOfFirst { it.id == currentId }
                val nextIndex = if (currentIndex >= 0) (currentIndex + 1) % list.size else 0
                refreshLocked(preferredId = list[nextIndex].id)
            }
        }
    }

    fun removePhoto(id: String) {
        scope.launch {
            ioMutex.withLock {
                val target = File(wallpaperDir, id)
                if (target.exists() && target.parentFile == wallpaperDir) {
                    target.delete()
                }
                thumbnailCache.remove(id)
                if (cachedFrame?.id == id) {
                    cachedFrame = null
                }
                val currentId = _activeFrame.value?.id
                val nextPreferred = if (currentId == id) null else currentId
                refreshLocked(preferredId = nextPreferred)
            }
        }
    }

    fun clearAll() {
        scope.launch {
            ioMutex.withLock {
                listWallpaperFiles().forEach { it.delete() }
                thumbnailCache.clear()
                cachedFrame = null
                prefs.edit().remove(KEY_ACTIVE_PHOTO_ID).apply()
                _items.value = emptyList()
                _activeFrame.value = null
            }
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun listWallpaperFiles(): List<File> {
        if (!wallpaperDir.exists()) return emptyList()
        return wallpaperDir.listFiles { file ->
            file.isFile && file.name.startsWith("photo_") && file.name.endsWith(".jpg")
        }?.sortedBy { it.name } ?: emptyList()
    }

    private fun refreshLocked(preferredId: String?) {
        val files = listWallpaperFiles()
        if (files.isEmpty()) {
            thumbnailCache.clear()
            cachedFrame = null
            _items.value = emptyList()
            _activeFrame.value = null
            return
        }

        val activeIds = files.mapTo(HashSet()) { it.name }
        thumbnailCache.keys.retainAll(activeIds)

        val gallery = files.map { file ->
            val thumb = thumbnailCache[file.name] ?: decodeSampledBitmap(file, THUMB_SIZE_PX)?.let { bmp ->
                val img = bmp.asImageBitmap()
                thumbnailCache[file.name] = img
                img
            }
            PhotoWallpaperItem(id = file.name, filePath = file.absolutePath, thumbnail = thumb)
        }
        _items.value = gallery

        val chosenFile = files.firstOrNull { it.name == preferredId } ?: files.first()
        prefs.edit().putString(KEY_ACTIVE_PHOTO_ID, chosenFile.name).apply()

        val existing = cachedFrame
        if (existing != null && existing.id == chosenFile.name) {
            _activeFrame.value = existing
            return
        }

        val fullBitmap = decodeSampledBitmap(chosenFile, MAX_LONG_EDGE_PX)
        if (fullBitmap != null) {
            val harmony = PhotoPaletteExtractor.extractFromBitmap(fullBitmap)
            val frame = ActivePhotoFrame(
                id = chosenFile.name,
                bitmap = fullBitmap.asImageBitmap(),
                harmony = harmony
            )
            cachedFrame = frame
            _activeFrame.value = frame
        } else {
            cachedFrame = null
            _activeFrame.value = null
        }
    }

    private fun saveNormalizedWallpaper(uri: Uri, outFile: File): Boolean {
        val resolver = appContext.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return false

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

        val exifRotationDeg = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_LONG_EDGE_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return false

        val normalized = normalizeBitmap(decoded, exifRotationDeg, MAX_LONG_EDGE_PX)
        return try {
            FileOutputStream(outFile).use { fos ->
                normalized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            true
        } finally {
            if (normalized !== decoded) {
                decoded.recycle()
            }
            normalized.recycle()
        }
    }

    private fun normalizeBitmap(source: Bitmap, rotationDeg: Float, maxEdgePx: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longEdge = maxOf(w, h)
        val scale = if (longEdge > maxEdgePx) maxEdgePx.toFloat() / longEdge.toFloat() else 1f
        if (rotationDeg == 0f && scale >= 0.99f) return source

        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDeg != 0f) postRotate(rotationDeg)
        }
        return Bitmap.createBitmap(source, 0, 0, w, h, matrix, true)
    }

    private fun decodeSampledBitmap(file: File, maxEdgePx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxEdgePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
        var sample = 1
        var curW = width
        var curH = height
        while (maxOf(curW, curH) > maxEdgePx * 2) {
            curW /= 2
            curH /= 2
            sample *= 2
        }
        return sample
    }

    companion object {
        const val MAX_PHOTOS = 10
        private const val MAX_LONG_EDGE_PX = 1440
        private const val THUMB_SIZE_PX = 160
        private const val JPEG_QUALITY = 85
        private const val WALLPAPER_DIR_NAME = "wallpapers"
        private const val PREFS_NAME = "onyx_photo_theme"
        private const val KEY_ACTIVE_PHOTO_ID = "active_photo_id"
    }
}
