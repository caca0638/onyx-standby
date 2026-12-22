package com.standby.amoled.classic.system

import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import com.standby.amoled.classic.ui.ClassicColorSpectrum
import java.io.InputStream
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.random.Random

data class ClassicPhotoFrame(
    val uriString: String,
    val bitmap: Bitmap,
    val harmonyAccentColor: Int,
    val totalCount: Int,
    val albumName: String?
)

/**
 * Low-RAM photo & album frame store compatible down to Android 4.4 (API 19) with zero storage permissions.
 * Decodes only the active frame in RGB_565 at <= 720px on a background worker thread.
 */
class ClassicPhotoStore(
    context: Context,
    private val onFrameChanged: (ClassicPhotoFrame?) -> Unit
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    @Volatile
    private var activeFrame: ClassicPhotoFrame? = null
    @Volatile
    private var totalPhotoCount: Int = 0
    @Volatile
    private var albumName: String? = prefs.getString(KEY_ALBUM_NAME, null)
    @Volatile
    private var cachedAlbumChildren: List<String> = emptyList()
    @Volatile
    private var lastAlbumScanElapsedMs: Long = 0L
    @Volatile
    private var released = false

    val currentFrame: ClassicPhotoFrame? get() = activeFrame
    val photoCount: Int get() = totalPhotoCount
    val activeAlbumName: String? get() = albumName

    fun loadExisting() {
        worker.execute {
            if (released) return@execute
            val uris = resolveUriList()
            totalPhotoCount = uris.size
            if (uris.isEmpty()) {
                publishFrame(null)
                return@execute
            }
            val idx = prefs.getInt(KEY_CURRENT_INDEX, 0).coerceIn(0, uris.lastIndex)
            decodeAndPublish(uris, idx)
        }
    }

    fun setPickedPhotos(uris: List<Uri>, onDone: (Int) -> Unit = {}) {
        val limited = uris.take(MAX_PHOTOS).map { it.toString() }.distinct()
        worker.execute {
            if (released) return@execute
            prefs.edit()
                .remove(KEY_ALBUM_TREE_URI)
                .remove(KEY_ALBUM_NAME)
                .putString(KEY_PHOTO_URIS, limited.joinToString("\n"))
                .putInt(KEY_CURRENT_INDEX, 0)
                .putLong(KEY_LAST_CHANGE_MS, System.currentTimeMillis())
                .apply()
            albumName = null
            cachedAlbumChildren = emptyList()
            totalPhotoCount = limited.size
            if (limited.isNotEmpty()) {
                decodeAndPublish(limited, 0)
            } else {
                publishFrame(null)
            }
            mainHandler.post { onDone(limited.size) }
        }
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    fun setAlbumTree(treeUri: Uri, folderName: String, onDone: (Int) -> Unit = {}) {
        worker.execute {
            if (released) return@execute
            val children = scanAlbumTreeUris(treeUri)
            if (children.isEmpty()) {
                mainHandler.post { onDone(0) }
                return@execute
            }
            prefs.edit()
                .putString(KEY_ALBUM_TREE_URI, treeUri.toString())
                .putString(KEY_ALBUM_NAME, folderName)
                .remove(KEY_PHOTO_URIS)
                .putInt(KEY_CURRENT_INDEX, 0)
                .putLong(KEY_LAST_CHANGE_MS, System.currentTimeMillis())
                .apply()
            albumName = folderName
            cachedAlbumChildren = children
            lastAlbumScanElapsedMs = SystemClock.elapsedRealtime()
            totalPhotoCount = children.size
            decodeAndPublish(children, 0)
            mainHandler.post { onDone(children.size) }
        }
    }

    fun refreshAlbumIfStale(force: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return
        val treeStr = prefs.getString(KEY_ALBUM_TREE_URI, null)
        if (treeStr.isNullOrBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (!force && cachedAlbumChildren.isNotEmpty() && (now - lastAlbumScanElapsedMs) < ALBUM_CACHE_TTL_MS) {
            return
        }
        worker.execute {
            if (released) return@execute
            val scanned = scanAlbumTreeUris(Uri.parse(treeStr))
            lastAlbumScanElapsedMs = SystemClock.elapsedRealtime()
            val prevCount = totalPhotoCount
            cachedAlbumChildren = scanned
            totalPhotoCount = scanned.size
            if (scanned.isEmpty()) {
                if (activeFrame != null) publishFrame(null)
                return@execute
            }
            val currentUri = activeFrame?.uriString
            if (currentUri == null || !scanned.contains(currentUri)) {
                val idx = prefs.getInt(KEY_CURRENT_INDEX, 0).coerceIn(0, scanned.lastIndex)
                decodeAndPublish(scanned, idx)
            } else if (prevCount != scanned.size) {
                activeFrame?.let { frame ->
                    publishFrame(frame.copy(totalCount = scanned.size))
                }
            }
        }
    }

    fun advanceNext(shuffle: Boolean) {
        worker.execute {
            if (released) return@execute
            val uris = resolveUriList()
            totalPhotoCount = uris.size
            if (uris.size <= 1) return@execute
            val cur = prefs.getInt(KEY_CURRENT_INDEX, 0).coerceIn(0, uris.lastIndex)
            val next = nextPhotoIndex(cur, uris.size, shuffle)
            prefs.edit()
                .putInt(KEY_CURRENT_INDEX, next)
                .putLong(KEY_LAST_CHANGE_MS, System.currentTimeMillis())
                .apply()
            decodeAndPublish(uris, next)
        }
    }

    fun advanceIfDue(intervalMinutes: Int, shuffle: Boolean) {
        if (intervalMinutes <= 0) return
        val delayMs = remainingSlideshowDelayMs(intervalMinutes)
        if (delayMs <= 0L) {
            advanceNext(shuffle)
        }
    }

    fun remainingSlideshowDelayMs(intervalMinutes: Int): Long {
        val lastChange = prefs.getLong(KEY_LAST_CHANGE_MS, 0L)
        return computeSlideshowDelayMs(intervalMinutes, lastChange, System.currentTimeMillis())
    }

    fun clearAll() {
        worker.execute {
            prefs.edit()
                .remove(KEY_PHOTO_URIS)
                .remove(KEY_ALBUM_TREE_URI)
                .remove(KEY_ALBUM_NAME)
                .putInt(KEY_CURRENT_INDEX, 0)
                .apply()
            albumName = null
            cachedAlbumChildren = emptyList()
            lastAlbumScanElapsedMs = 0L
            totalPhotoCount = 0
            publishFrame(null)
        }
    }

    fun release() {
        released = true
        worker.shutdownNow()
        activeFrame = null
    }

    private fun resolveUriList(): List<String> {
        val treeStr = prefs.getString(KEY_ALBUM_TREE_URI, null)
        if (!treeStr.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            if (cachedAlbumChildren.isEmpty()) {
                cachedAlbumChildren = scanAlbumTreeUris(Uri.parse(treeStr))
                lastAlbumScanElapsedMs = SystemClock.elapsedRealtime()
            }
            if (cachedAlbumChildren.isNotEmpty()) return cachedAlbumChildren
        }
        val raw = prefs.getString(KEY_PHOTO_URIS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private fun scanAlbumTreeUris(treeUri: Uri): List<String> {
        val out = ArrayList<String>()
        runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext() && out.size < MAX_ALBUM_SCAN) {
                    val mime = cursor.getString(mimeIdx).orEmpty()
                    if (mime.startsWith("image/", ignoreCase = true)) {
                        val childId = cursor.getString(idIdx)
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        out.add(docUri.toString())
                    }
                }
            }
        }
        return out.sorted()
    }

    private fun decodeAndPublish(uris: List<String>, startIndex: Int) {
        val maxAttempts = minOf(5, uris.size)
        for (attempt in 0 until maxAttempts) {
            if (released) return
            val idx = (startIndex + attempt) % uris.size
            val uriStr = uris[idx]
            val bmp = decodeLowRamBitmap(Uri.parse(uriStr), MAX_DIM_PX) ?: continue
            val harmony = extractHarmonyFromBitmap(bmp)
            if (idx != startIndex) {
                prefs.edit().putInt(KEY_CURRENT_INDEX, idx).apply()
            }
            publishFrame(
                ClassicPhotoFrame(
                    uriString = uriStr,
                    bitmap = bmp,
                    harmonyAccentColor = harmony,
                    totalCount = uris.size,
                    albumName = albumName
                )
            )
            return
        }
        publishFrame(null)
    }

    private fun decodeLowRamBitmap(uri: Uri, maxDimPx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val exifOrientation = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    readJpegExifOrientation(stream)
                } ?: EXIF_ORIENTATION_NORMAL
            }.getOrDefault(EXIF_ORIENTATION_NORMAL)

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDimPx * 2 ||
                (bounds.outHeight / sampleSize) > maxDimPx * 2
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null
            normalizeBitmap(raw, exifOrientation, maxDimPx)
        }.getOrNull()
    }

    private fun normalizeBitmap(src: Bitmap, exifOrientation: Int, maxDimPx: Int): Bitmap {
        val w = src.width
        val h = src.height
        val needsScale = w > maxDimPx || h > maxDimPx
        val needsTransform = exifOrientation != EXIF_ORIENTATION_NORMAL
        if (!needsScale && !needsTransform) return src

        val matrix = Matrix()
        if (needsScale) {
            val ratio = minOf(maxDimPx.toFloat() / w.toFloat(), maxDimPx.toFloat() / h.toFloat())
            matrix.postScale(ratio, ratio)
        }
        when (exifOrientation) {
            EXIF_ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            EXIF_ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            EXIF_ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            EXIF_ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            EXIF_ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            EXIF_ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            EXIF_ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        if (matrix.isIdentity) return src
        val transformed = Bitmap.createBitmap(src, 0, 0, w, h, matrix, true)
        if (transformed != src) {
            src.recycle()
        }
        return transformed
    }

    private fun extractHarmonyFromBitmap(bmp: Bitmap): Int {
        val cols = 10
        val rows = 10
        val samples = IntArray(cols * rows)
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        var idx = 0
        for (y in 0 until rows) {
            val py = ((y + 0.5f) * h / rows).toInt().coerceIn(0, h - 1)
            for (x in 0 until cols) {
                val px = ((x + 0.5f) * w / cols).toInt().coerceIn(0, w - 1)
                samples[idx++] = bmp.getPixel(px, py)
            }
        }
        return extractSilkHarmonyAccent(samples)
    }

    private fun publishFrame(frame: ClassicPhotoFrame?) {
        activeFrame = frame
        mainHandler.post {
            if (!released) {
                onFrameChanged(frame)
            }
        }
    }

    companion object {
        const val MAX_PHOTOS = 20
        const val EXIF_ORIENTATION_NORMAL = 1
        const val EXIF_ORIENTATION_FLIP_HORIZONTAL = 2
        const val EXIF_ORIENTATION_ROTATE_180 = 3
        const val EXIF_ORIENTATION_FLIP_VERTICAL = 4
        const val EXIF_ORIENTATION_TRANSPOSE = 5
        const val EXIF_ORIENTATION_ROTATE_90 = 6
        const val EXIF_ORIENTATION_TRANSVERSE = 7
        const val EXIF_ORIENTATION_ROTATE_270 = 8
        private const val MAX_ALBUM_SCAN = 250
        private const val ALBUM_CACHE_TTL_MS = 60_000L
        private const val MAX_EXIF_HEADER_BYTES = 65_536
        private const val MAX_DIM_PX = 720
        private const val PREFS_NAME = "onyx_classic_photos"
        private const val KEY_PHOTO_URIS = "photo_uris"
        private const val KEY_ALBUM_TREE_URI = "album_tree_uri"
        private const val KEY_ALBUM_NAME = "album_name"
        private const val KEY_CURRENT_INDEX = "current_index"
        private const val KEY_LAST_CHANGE_MS = "last_change_ms"

        /**
         * API 19-safe pure-Kotlin JPEG EXIF APP1 Orientation reader (avoids API 24 ExifInterface(InputStream)).
         * Reads at most 64 KB from the JPEG header and returns an EXIF orientation value in 1..8.
         */
        internal fun readJpegExifOrientation(input: InputStream): Int {
            val buf = ByteArray(MAX_EXIF_HEADER_BYTES)
            var total = 0
            while (total < buf.size) {
                val n = input.read(buf, total, buf.size - total)
                if (n <= 0) break
                total += n
            }
            if (total < 12) return EXIF_ORIENTATION_NORMAL
            // JPEG SOI marker 0xFF 0xD8
            if ((buf[0].toInt() and 0xFF) != 0xFF || (buf[1].toInt() and 0xFF) != 0xD8) {
                return EXIF_ORIENTATION_NORMAL
            }
            var pos = 2
            while (pos + 4 <= total) {
                if ((buf[pos].toInt() and 0xFF) != 0xFF) break
                while (pos < total && (buf[pos].toInt() and 0xFF) == 0xFF) pos++
                if (pos >= total) break
                val marker = buf[pos++].toInt() and 0xFF
                if (marker == 0xD9 || marker == 0xDA) break // EOI or SOS
                if (pos + 2 > total) break
                val segLen = ((buf[pos].toInt() and 0xFF) shl 8) or (buf[pos + 1].toInt() and 0xFF)
                if (segLen < 2 || pos + segLen > total) break
                if (marker == 0xE1 && segLen >= 16) {
                    val hdr = pos + 2
                    if (buf[hdr] == 'E'.code.toByte() &&
                        buf[hdr + 1] == 'x'.code.toByte() &&
                        buf[hdr + 2] == 'i'.code.toByte() &&
                        buf[hdr + 3] == 'f'.code.toByte() &&
                        buf[hdr + 4] == 0.toByte() &&
                        buf[hdr + 5] == 0.toByte()
                    ) {
                        return parseTiffOrientation(buf, tiffStart = hdr + 6, limit = pos + segLen)
                    }
                }
                pos += segLen
            }
            return EXIF_ORIENTATION_NORMAL
        }

        private fun parseTiffOrientation(buf: ByteArray, tiffStart: Int, limit: Int): Int {
            if (tiffStart + 8 > limit) return EXIF_ORIENTATION_NORMAL
            val littleEndian = when {
                buf[tiffStart] == 'I'.code.toByte() && buf[tiffStart + 1] == 'I'.code.toByte() -> true
                buf[tiffStart] == 'M'.code.toByte() && buf[tiffStart + 1] == 'M'.code.toByte() -> false
                else -> return EXIF_ORIENTATION_NORMAL
            }
            fun u16(o: Int): Int = if (littleEndian) {
                (buf[o].toInt() and 0xFF) or ((buf[o + 1].toInt() and 0xFF) shl 8)
            } else {
                ((buf[o].toInt() and 0xFF) shl 8) or (buf[o + 1].toInt() and 0xFF)
            }
            fun u32(o: Int): Int = if (littleEndian) {
                (buf[o].toInt() and 0xFF) or
                    ((buf[o + 1].toInt() and 0xFF) shl 8) or
                    ((buf[o + 2].toInt() and 0xFF) shl 16) or
                    ((buf[o + 3].toInt() and 0xFF) shl 24)
            } else {
                ((buf[o].toInt() and 0xFF) shl 24) or
                    ((buf[o + 1].toInt() and 0xFF) shl 16) or
                    ((buf[o + 2].toInt() and 0xFF) shl 8) or
                    (buf[o + 3].toInt() and 0xFF)
            }
            if (u16(tiffStart + 2) != 0x002A) return EXIF_ORIENTATION_NORMAL
            val ifdOffset = u32(tiffStart + 4)
            if (ifdOffset < 8) return EXIF_ORIENTATION_NORMAL
            val ifdStart = tiffStart + ifdOffset
            if (ifdStart + 2 > limit) return EXIF_ORIENTATION_NORMAL
            val entryCount = u16(ifdStart)
            for (i in 0 until entryCount) {
                val entry = ifdStart + 2 + i * 12
                if (entry + 12 > limit) break
                val tag = u16(entry)
                if (tag == 0x0112) { // Orientation
                    val value = u16(entry + 8)
                    return if (value in 1..8) value else EXIF_ORIENTATION_NORMAL
                }
            }
            return EXIF_ORIENTATION_NORMAL
        }

        fun computeSlideshowDelayMs(
            intervalMinutes: Int,
            lastChangeMs: Long,
            nowMs: Long
        ): Long {
            if (intervalMinutes <= 0) return Long.MAX_VALUE
            val intervalMs = intervalMinutes * 60_000L
            if (lastChangeMs <= 0L || lastChangeMs > nowMs) return intervalMs
            val elapsed = nowMs - lastChangeMs
            return (intervalMs - elapsed).coerceAtLeast(0L)
        }

        fun nextPhotoIndex(
            currentIndex: Int,
            totalCount: Int,
            shuffle: Boolean,
            randomInt: (Int) -> Int = { bound -> Random.nextInt(bound) }
        ): Int {
            if (totalCount <= 1) return 0
            val safeCur = currentIndex.coerceIn(0, totalCount - 1)
            if (!shuffle) return (safeCur + 1) % totalCount
            val pick = randomInt(totalCount - 1).coerceIn(0, totalCount - 2)
            return if (pick >= safeCur) pick + 1 else pick
        }

        fun extractSilkHarmonyAccent(argbSamples: IntArray): Int {
            var bestColor = 0xFFF5B041.toInt()
            var bestScore = -1f
            for (c in argbSamples) {
                val r = ((c ushr 16) and 0xFF) / 255f
                val g = ((c ushr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val maxC = maxOf(r, maxOf(g, b))
                val minC = minOf(r, minOf(g, b))
                val delta = maxC - minC
                val sat = if (maxC > 0.001f) delta / maxC else 0f
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val score = sat * 2.2f + (1f - abs(luma - 0.55f))
                if (sat > 0.14f && luma in 0.14f..0.88f && score > bestScore) {
                    bestScore = score
                    bestColor = ClassicColorSpectrum.colorFromHue(ClassicColorSpectrum.hueFromArgb(c))
                }
            }
            return bestColor
        }
    }
}
