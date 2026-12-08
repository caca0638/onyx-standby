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
import android.provider.DocumentsContract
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
import java.util.Locale
import kotlin.random.Random

@Immutable
data class PhotoWallpaperItem(
    val id: String,
    val filePath: String,
    val thumbnail: ImageBitmap?
)

@Immutable
data class PhotoAlbumInfo(
    val treeUri: String,
    val displayName: String,
    val photoCount: Int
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

    private val _albumInfo = MutableStateFlow<PhotoAlbumInfo?>(null)
    val albumInfo: StateFlow<PhotoAlbumInfo?> = _albumInfo.asStateFlow()

    private val _activeFrame = MutableStateFlow<ActivePhotoFrame?>(null)
    val activeFrame: StateFlow<ActivePhotoFrame?> = _activeFrame.asStateFlow()

    private val thumbnailCache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_THUMBNAIL_CACHE
        }
    }
    private var albumEntries: List<Pair<String, Uri>> = emptyList()
    private var cachedFrame: ActivePhotoFrame? = null

    fun loadExisting() {
        scope.launch {
            ioMutex.withLock {
                val savedTreeUri = prefs.getString(KEY_ALBUM_TREE_URI, null)
                if (!savedTreeUri.isNullOrBlank()) {
                    val albumName = prefs.getString(KEY_ALBUM_NAME, null).orEmpty().ifBlank { "Album" }
                    val scanned = scanAlbumImages(Uri.parse(savedTreeUri))
                    if (scanned.isNotEmpty()) {
                        albumEntries = scanned
                        val preferred = prefs.getString(KEY_ACTIVE_PHOTO_ID, null)
                        val startIndex = scanned.indexOfFirst { it.first == preferred }.coerceAtLeast(0)
                        _albumInfo.value = PhotoAlbumInfo(
                            treeUri = savedTreeUri,
                            displayName = albumName,
                            photoCount = scanned.size
                        )
                        activateAlbumIndexLocked(startIndex, markChanged = false)
                        loadPickedThumbnailsOnlyLocked()
                        return@withLock
                    }
                    // Stored folder revoked or empty -> clear stale album binding cleanly
                    clearAlbumPrefsLocked()
                }
                refreshLocked(preferredId = prefs.getString(KEY_ACTIVE_PHOTO_ID, null), markChanged = false)
            }
        }
    }

    fun importUris(uris: List<Uri>, onImported: (Int) -> Unit = {}) {
        if (uris.isEmpty()) return
        scope.launch {
            val importedIds = mutableListOf<String>()
            ioMutex.withLock {
                clearAlbumPrefsLocked()
                if (!wallpaperDir.exists()) {
                    wallpaperDir.mkdirs()
                }
                val existingCount = listWallpaperFiles().size
                val remainingSlots = (MAX_PHOTOS - existingCount).coerceAtLeast(0)
                val targetUris = uris.take(remainingSlots)
                val baseStamp = System.currentTimeMillis()

                targetUris.forEachIndexed { idx, uri ->
                    val id = "photo_${baseStamp}_${idx.toString().padStart(3, '0')}.jpg"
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
                refreshLocked(preferredId = preferred, markChanged = importedIds.isNotEmpty())
            }
            if (importedIds.isNotEmpty()) {
                launch(Dispatchers.Main) {
                    onImported(importedIds.size)
                }
            }
        }
    }

    fun selectAlbumTree(treeUri: Uri, displayName: String, onLoaded: (Int) -> Unit = {}) {
        scope.launch {
            var count = 0
            ioMutex.withLock {
                val scanned = scanAlbumImages(treeUri)
                count = scanned.size
                if (scanned.isNotEmpty()) {
                    val safeName = displayName.ifBlank { "Album" }
                    val uriStr = treeUri.toString()
                    prefs.edit()
                        .putString(KEY_ALBUM_TREE_URI, uriStr)
                        .putString(KEY_ALBUM_NAME, safeName)
                        .apply()
                    albumEntries = scanned
                    cachedFrame = null
                    _albumInfo.value = PhotoAlbumInfo(
                        treeUri = uriStr,
                        displayName = safeName,
                        photoCount = scanned.size
                    )
                    activateAlbumIndexLocked(0, markChanged = true)
                }
            }
            launch(Dispatchers.Main) {
                onLoaded(count)
            }
        }
    }

    fun clearAlbum() {
        scope.launch {
            ioMutex.withLock {
                clearAlbumPrefsLocked()
                cachedFrame = null
                refreshLocked(preferredId = prefs.getString(KEY_ACTIVE_PHOTO_ID, null), markChanged = false)
            }
        }
    }

    fun selectPhoto(id: String) {
        scope.launch {
            ioMutex.withLock {
                clearAlbumPrefsLocked()
                refreshLocked(preferredId = id, markChanged = true)
            }
        }
    }

    fun advanceNext(shuffle: Boolean = false) {
        scope.launch {
            ioMutex.withLock {
                advanceNextLocked(shuffle = shuffle)
            }
        }
    }

    fun advanceIfDue(intervalMinutes: Int, shuffle: Boolean = false) {
        if (intervalMinutes <= 0) return
        scope.launch {
            ioMutex.withLock {
                val lastChange = prefs.getLong(KEY_LAST_PHOTO_CHANGE_MS, 0L)
                if (computeSlideshowDelayMs(intervalMinutes, lastChange, System.currentTimeMillis()) == 0L) {
                    advanceNextLocked(shuffle = shuffle)
                }
            }
        }
    }

    fun remainingSlideshowDelayMs(
        intervalMinutes: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Long {
        if (intervalMinutes <= 0) return Long.MAX_VALUE
        val lastChange = prefs.getLong(KEY_LAST_PHOTO_CHANGE_MS, 0L)
        if (lastChange <= 0L) {
            prefs.edit().putLong(KEY_LAST_PHOTO_CHANGE_MS, nowEpochMs).apply()
            return intervalMinutes * 60_000L
        }
        return computeSlideshowDelayMs(intervalMinutes, lastChange, nowEpochMs)
    }

    private fun advanceNextLocked(shuffle: Boolean) {
        if (albumEntries.size > 1) {
            val currentId = _activeFrame.value?.id
            val currentIndex = albumEntries.indexOfFirst { it.first == currentId }
            val nextIndex = nextPhotoIndex(currentIndex, albumEntries.size, shuffle)
            activateAlbumIndexLocked(nextIndex, markChanged = true)
            return
        }

        val list = _items.value
        if (list.size <= 1) return
        val currentId = _activeFrame.value?.id
        val currentIndex = list.indexOfFirst { it.id == currentId }
        val nextIndex = nextPhotoIndex(currentIndex, list.size, shuffle)
        refreshLocked(preferredId = list[nextIndex].id, markChanged = true)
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
                if (albumEntries.isEmpty()) {
                    val currentId = _activeFrame.value?.id
                    val nextPreferred = if (currentId == id) null else currentId
                    refreshLocked(preferredId = nextPreferred, markChanged = false)
                } else {
                    loadPickedThumbnailsOnlyLocked()
                }
            }
        }
    }

    fun clearAll() {
        scope.launch {
            ioMutex.withLock {
                clearAlbumPrefsLocked()
                listWallpaperFiles().forEach { it.delete() }
                thumbnailCache.clear()
                cachedFrame = null
                prefs.edit()
                    .remove(KEY_ACTIVE_PHOTO_ID)
                    .remove(KEY_LAST_PHOTO_CHANGE_MS)
                    .apply()
                _items.value = emptyList()
                _activeFrame.value = null
            }
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun clearAlbumPrefsLocked() {
        albumEntries = emptyList()
        _albumInfo.value = null
        prefs.edit()
            .remove(KEY_ALBUM_TREE_URI)
            .remove(KEY_ALBUM_NAME)
            .apply()
    }

    private fun listWallpaperFiles(): List<File> {
        if (!wallpaperDir.exists()) return emptyList()
        return wallpaperDir.listFiles { file ->
            file.isFile && file.name.startsWith("photo_") && file.name.endsWith(".jpg")
        }?.sortedBy { it.name } ?: emptyList()
    }

    private fun loadPickedThumbnailsOnlyLocked() {
        val files = listWallpaperFiles()
        val activeIds = files.mapTo(HashSet()) { it.name }
        thumbnailCache.keys.retainAll(activeIds)
        _items.value = files.map { file ->
            val thumb = thumbnailCache[file.name] ?: decodeSampledBitmap(file, THUMB_SIZE_PX)?.let { bmp ->
                val img = bmp.asImageBitmap()
                thumbnailCache[file.name] = img
                img
            }
            PhotoWallpaperItem(id = file.name, filePath = file.absolutePath, thumbnail = thumb)
        }
    }

    private fun refreshLocked(preferredId: String?, markChanged: Boolean) {
        val files = listWallpaperFiles()
        if (files.isEmpty()) {
            thumbnailCache.clear()
            cachedFrame = null
            _items.value = emptyList()
            _activeFrame.value = null
            return
        }

        loadPickedThumbnailsOnlyLocked()

        val startIndex = files.indexOfFirst { it.name == preferredId }.coerceAtLeast(0)
        val existing = cachedFrame
        val firstCandidate = files[startIndex]
        if (existing != null && existing.id == firstCandidate.name) {
            prefs.edit().apply {
                putString(KEY_ACTIVE_PHOTO_ID, firstCandidate.name)
                if (markChanged || !prefs.contains(KEY_LAST_PHOTO_CHANGE_MS)) {
                    putLong(KEY_LAST_PHOTO_CHANGE_MS, System.currentTimeMillis())
                }
            }.apply()
            _activeFrame.value = existing
            return
        }

        // Skip unreadable/corrupted entries instead of collapsing to black
        val attempts = minOf(files.size, MAX_DECODE_FALLBACK_ATTEMPTS)
        for (offset in 0 until attempts) {
            val candidate = files[(startIndex + offset) % files.size]
            val fullBitmap = decodeSampledBitmap(candidate, MAX_LONG_EDGE_PX) ?: continue
            val harmony = PhotoPaletteExtractor.extractFromBitmap(fullBitmap)
            val frame = ActivePhotoFrame(
                id = candidate.name,
                bitmap = fullBitmap.asImageBitmap(),
                harmony = harmony
            )
            cachedFrame = frame
            prefs.edit().apply {
                putString(KEY_ACTIVE_PHOTO_ID, candidate.name)
                if (markChanged || !prefs.contains(KEY_LAST_PHOTO_CHANGE_MS)) {
                    putLong(KEY_LAST_PHOTO_CHANGE_MS, System.currentTimeMillis())
                }
            }.apply()
            _activeFrame.value = frame
            return
        }
        cachedFrame = null
        _activeFrame.value = null
    }

    private fun activateAlbumIndexLocked(startIndex: Int, markChanged: Boolean) {
        if (albumEntries.isEmpty()) {
            _activeFrame.value = null
            return
        }
        val firstEntry = albumEntries[startIndex]
        val existing = cachedFrame
        if (existing != null && existing.id == firstEntry.first) {
            prefs.edit().apply {
                putString(KEY_ACTIVE_PHOTO_ID, firstEntry.first)
                if (markChanged || !prefs.contains(KEY_LAST_PHOTO_CHANGE_MS)) {
                    putLong(KEY_LAST_PHOTO_CHANGE_MS, System.currentTimeMillis())
                }
            }.apply()
            _activeFrame.value = existing
            return
        }

        val attempts = minOf(albumEntries.size, MAX_DECODE_FALLBACK_ATTEMPTS)
        for (offset in 0 until attempts) {
            val (docId, docUri) = albumEntries[(startIndex + offset) % albumEntries.size]
            val bmp = decodeUriToBitmap(docUri) ?: continue
            val harmony = PhotoPaletteExtractor.extractFromBitmap(bmp)
            val frame = ActivePhotoFrame(
                id = docId,
                bitmap = bmp.asImageBitmap(),
                harmony = harmony
            )
            cachedFrame = frame
            prefs.edit().apply {
                putString(KEY_ACTIVE_PHOTO_ID, docId)
                if (markChanged || !prefs.contains(KEY_LAST_PHOTO_CHANGE_MS)) {
                    putLong(KEY_LAST_PHOTO_CHANGE_MS, System.currentTimeMillis())
                }
            }.apply()
            _activeFrame.value = frame
            return
        }
        cachedFrame = null
        _activeFrame.value = null
    }

    private fun scanAlbumImages(treeUri: Uri): List<Pair<String, Uri>> {
        val resolver = appContext.contentResolver
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val collected = mutableListOf<Triple<String, String, Uri>>()
        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    if (idCol < 0 || mimeCol < 0) continue
                    val docId = cursor.getString(idCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: continue
                    if (!mime.startsWith("image/", ignoreCase = true)) continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else docId
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    collected += Triple(name.lowercase(Locale.US), docId, docUri)
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed to query album tree URI", it)
            return emptyList()
        }
        return collected.sortedBy { it.first }.map { it.second to it.third }
    }

    private fun saveNormalizedWallpaper(uri: Uri, outFile: File): Boolean {
        val bitmap = decodeUriToBitmap(uri) ?: return false
        return compressAndRecycle(bitmap, outFile)
    }

    private fun decodeUriToBitmap(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(uri)?.let { return it }
        }
        return decodeUriWithBitmapFactory(uri)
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

    private fun decodeUriWithBitmapFactory(uri: Uri): Bitmap? {
        val resolver = appContext.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: return null
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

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
        } ?: return null

        return normalizeBitmap(decoded, exifOrientation, MAX_LONG_EDGE_PX)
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
        const val MAX_PHOTOS = 50
        private const val MAX_THUMBNAIL_CACHE = 24
        private const val MAX_DECODE_FALLBACK_ATTEMPTS = 5
        private const val TAG = "PhotoThemeStore"
        private const val MAX_LONG_EDGE_PX = 1440
        private const val THUMB_SIZE_PX = 160
        private const val JPEG_QUALITY = 85
        private const val WALLPAPER_DIR_NAME = "wallpapers"
        private const val PREFS_NAME = "onyx_photo_theme"
        private const val KEY_ACTIVE_PHOTO_ID = "active_photo_id"
        private const val KEY_LAST_PHOTO_CHANGE_MS = "last_photo_change_ms"
        private const val KEY_ALBUM_TREE_URI = "album_tree_uri"
        private const val KEY_ALBUM_NAME = "album_display_name"

        internal fun computeSlideshowDelayMs(
            intervalMinutes: Int,
            lastChangeEpochMs: Long,
            nowEpochMs: Long
        ): Long {
            if (intervalMinutes <= 0) return Long.MAX_VALUE
            val intervalMs = intervalMinutes * 60_000L
            if (lastChangeEpochMs <= 0L || nowEpochMs < lastChangeEpochMs) return intervalMs
            val elapsedMs = nowEpochMs - lastChangeEpochMs
            return (intervalMs - elapsedMs).coerceAtLeast(0L)
        }

        internal fun nextPhotoIndex(
            currentIndex: Int,
            totalCount: Int,
            shuffle: Boolean,
            randomInt: (Int) -> Int = { Random.nextInt(it) }
        ): Int {
            if (totalCount <= 1) return 0
            if (!shuffle) {
                return if (currentIndex in 0 until totalCount) (currentIndex + 1) % totalCount else 0
            }
            if (currentIndex !in 0 until totalCount) {
                return randomInt(totalCount).coerceIn(0, totalCount - 1)
            }
            val raw = randomInt(totalCount - 1).coerceIn(0, totalCount - 2)
            return if (raw >= currentIndex) raw + 1 else raw
        }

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
