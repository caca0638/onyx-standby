package com.standby.amoled.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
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
                    val saved = runCatching { saveNormalizedWallpaper(uri, outFile) }
                        .onFailure { Log.w(TAG, "Failed to import photo URI", it) }
                        .getOrDefault(false)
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(uri)?.let { decoded ->
                return compressAndRecycle(decoded, outFile)
            }
        }
        return decodeWithBitmapFactory(uri, outFile)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(uri: Uri): Bitmap? {
        return runCatching {
            val source = ImageDecoder.createSource(appContext.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                val (targetW, targetH) = computeTargetSize(
                    info.size.width,
                    info.size.height,
                    MAX_LONG_EDGE_PX
                )
                if (targetW > 0 && targetH > 0) {
                    decoder.setTargetSize(targetW, targetH)
                }
            }
        }.onFailure {
            Log.w(TAG, "ImageDecoder failed; falling back to BitmapFactory", it)
        }.getOrNull()
    }

    private fun decodeWithBitmapFactory(uri: Uri, outFile: File): Boolean {
        val resolver = appContext.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: return false
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

        val exifOrientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_LONG_EDGE_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return false

        val normalized = normalizeBitmap(decoded, exifOrientation, MAX_LONG_EDGE_PX)
        return compressAndRecycle(normalized, outFile)
    }

    private fun compressAndRecycle(bitmap: Bitmap, outFile: File): Boolean {
        return try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun normalizeBitmap(source: Bitmap, exifOrientation: Int, maxEdgePx: Int): Bitmap {
        val w = source.width
        val h = source.height
        val (targetW, _) = computeTargetSize(w, h, maxEdgePx)
        val scale = if (w > 0 && targetW > 0 && maxOf(w, h) > maxEdgePx) {
            targetW.toFloat() / w.toFloat()
        } else {
            1f
        }
        val hasTransform = scale < 0.99f || exifOrientation != ExifInterface.ORIENTATION_NORMAL
        if (!hasTransform) return source

        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            when (exifOrientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    postScale(-1f, 1f)
                }
            }
        }
        if (matrix.isIdentity) return source
        val transformed = Bitmap.createBitmap(source, 0, 0, w, h, matrix, true)
        if (transformed !== source) {
            source.recycle()
        }
        return transformed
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

    companion object {
        const val MAX_PHOTOS = 10
        private const val TAG = "PhotoThemeStore"
        private const val MAX_LONG_EDGE_PX = 1440
        private const val THUMB_SIZE_PX = 160
        private const val JPEG_QUALITY = 85
        private const val WALLPAPER_DIR_NAME = "wallpapers"
        private const val PREFS_NAME = "onyx_photo_theme"
        private const val KEY_ACTIVE_PHOTO_ID = "active_photo_id"

        internal fun computeTargetSize(width: Int, height: Int, maxEdgePx: Int): Pair<Int, Int> {
            if (width <= 0 || height <= 0 || maxEdgePx <= 0) return 0 to 0
            val longEdge = maxOf(width, height)
            if (longEdge <= maxEdgePx) return width to height
            val scale = maxEdgePx.toFloat() / longEdge.toFloat()
            val targetW = (width * scale).toInt().coerceAtLeast(1)
            val targetH = (height * scale).toInt().coerceAtLeast(1)
            return targetW to targetH
        }

        internal fun calculateInSampleSize(width: Int, height: Int, maxEdgePx: Int): Int {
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
    }
}
