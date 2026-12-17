package com.standby.amoled.system

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

@Immutable
data class UpdateReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkFileName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256SumsUrl: String?
)

enum class UpdateErrorKind {
    NETWORK,
    VERIFICATION_FAILED,
    INSTALL_FAILED
}

@Immutable
sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val currentVersion: String) : AppUpdateUiState
    data class Available(
        val currentVersion: String,
        val release: UpdateReleaseInfo,
        val showDialog: Boolean
    ) : AppUpdateUiState

    data class Downloading(
        val release: UpdateReleaseInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState

    data class Verifying(val release: UpdateReleaseInfo) : AppUpdateUiState
    data class NeedsInstallPermission(
        val release: UpdateReleaseInfo,
        val apkFilePath: String
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val release: UpdateReleaseInfo,
        val apkFilePath: String
    ) : AppUpdateUiState

    data class Error(
        val release: UpdateReleaseInfo?,
        val messageKey: UpdateErrorKind,
        val showDialog: Boolean
    ) : AppUpdateUiState
}

/**
 * Lightweight, zero-dependency GitHub Releases self-updater with HTTPS domain allowlisting,
 * 6-hour passive check cooldown, SHA-256 verification against SHA256SUMS.txt, and native
 * FileProvider APK installation.
 */
class AppUpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    val currentVersion: String = resolveCurrentVersion(appContext)

    private val _state = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun cleanupOldCachedApks() {
        scope.launch {
            val updatesDir = File(appContext.cacheDir, UPDATES_DIR_NAME)
            if (!updatesDir.isDirectory) return@launch
            val nowMs = System.currentTimeMillis()
            updatesDir.listFiles()?.forEach { file ->
                if (file.isFile && shouldDeleteCachedApk(file.name, file.lastModified(), nowMs, currentVersion)) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    fun checkForUpdates(skippedVersion: String, manual: Boolean) {
        val current = _state.value
        if (current is AppUpdateUiState.Downloading || current is AppUpdateUiState.Verifying) {
            return
        }
        if (!manual) {
            val lastCheckMs = prefs.getLong(KEY_LAST_CHECK_EPOCH_MS, 0L)
            val nowMs = System.currentTimeMillis()
            if (lastCheckMs > 0L && nowMs - lastCheckMs in 0 until AUTO_CHECK_COOLDOWN_MS) {
                return
            }
        } else {
            _state.value = AppUpdateUiState.Checking
        }

        checkJob?.cancel()
        checkJob = scope.launch {
            val fetched = runCatching {
                val json = fetchTextFromGitHub(LATEST_RELEASE_API_URL)
                parseReleaseJson(json)
            }
            withContext(Dispatchers.Main.immediate) {
                if (fetched.isFailure) {
                    if (manual) {
                        _state.value = AppUpdateUiState.Error(
                            release = null,
                            messageKey = UpdateErrorKind.NETWORK,
                            showDialog = false
                        )
                    }
                    return@withContext
                }
                prefs.edit().putLong(KEY_LAST_CHECK_EPOCH_MS, System.currentTimeMillis()).apply()
                val release = fetched.getOrNull()
                if (release != null && isNewerVersion(release.versionName, currentVersion)) {
                    _state.value = AppUpdateUiState.Available(
                        currentVersion = currentVersion,
                        release = release,
                        showDialog = manual || shouldAutoPrompt(release.versionName, currentVersion, skippedVersion)
                    )
                } else if (manual) {
                    _state.value = AppUpdateUiState.UpToDate(currentVersion)
                }
            }
        }
    }

    fun dismissPromptForSession() {
        when (val current = _state.value) {
            is AppUpdateUiState.Available -> {
                _state.value = current.copy(showDialog = false)
            }
            is AppUpdateUiState.Error -> {
                _state.value = AppUpdateUiState.Idle
            }
            is AppUpdateUiState.NeedsInstallPermission,
            is AppUpdateUiState.ReadyToInstall -> {
                _state.value = AppUpdateUiState.Idle
            }
            else -> Unit
        }
    }

    fun downloadAndInstall(release: UpdateReleaseInfo) {
        if (downloadJob?.isActive == true) return
        checkJob?.cancel()
        val sumsUrl = release.sha256SumsUrl
        if (sumsUrl == null) {
            _state.value = AppUpdateUiState.Error(release, UpdateErrorKind.VERIFICATION_FAILED, showDialog = true)
            return
        }
        _state.value = AppUpdateUiState.Downloading(
            release = release,
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes.coerceAtLeast(0L)
        )
        downloadJob = scope.launch {
            try {
                downloadMutex.withLock {
                    val safeFileName = File(release.apkFileName).name
                    val sumsText = fetchTextFromGitHub(sumsUrl, acceptHeader = "text/plain, */*")
                    val expectedSha256 = parseExpectedSha256(sumsText, safeFileName)
                    if (expectedSha256 == null) {
                        publishDownloadState(AppUpdateUiState.Error(release, UpdateErrorKind.VERIFICATION_FAILED, true))
                        return@withLock
                    }
                    val verifiedApk = downloadVerifiedApk(release, safeFileName, expectedSha256)
                    if (verifiedApk == null) {
                        publishDownloadState(AppUpdateUiState.Error(release, UpdateErrorKind.VERIFICATION_FAILED, true))
                        return@withLock
                    }
                    withContext(Dispatchers.Main.immediate) { triggerInstall(release, verifiedApk) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                publishDownloadState(AppUpdateUiState.Error(release, UpdateErrorKind.NETWORK, showDialog = true))
            }
        }
    }

    private suspend fun publishDownloadState(state: AppUpdateUiState) {
        withContext(Dispatchers.Main.immediate) { _state.value = state }
    }

    private suspend fun downloadVerifiedApk(
        release: UpdateReleaseInfo,
        fileName: String,
        expectedSha256: String
    ): File? {
        val updatesDir = File(appContext.cacheDir, UPDATES_DIR_NAME)
        updatesDir.mkdirs()
        val partFile = File.createTempFile("onyx-", ".part", updatesDir)
        try {
            val conn = openTrustedConnection(release.apkDownloadUrl, acceptHeader = "application/octet-stream")
            val actualSha256 = try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes.coerceAtLeast(0L)
                var lastPercent = -1
                var lastEmitMs = 0L
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(partFile).use { output ->
                        copyAndHashApk(input, output) { downloaded ->
                            val nowMs = SystemClock.elapsedRealtime()
                            val percent = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (percent - lastPercent >= 5 || nowMs - lastEmitMs >= 150L) {
                                lastPercent = percent
                                lastEmitMs = nowMs
                                publishDownloadState(AppUpdateUiState.Downloading(release, percent, downloaded, totalBytes))
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            publishDownloadState(AppUpdateUiState.Verifying(release))
            if (actualSha256 != expectedSha256) return null
            currentCoroutineContext().ensureActive()
            val finalFile = File(updatesDir, fileName)
            Files.move(partFile.toPath(), finalFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            return finalFile
        } finally {
            partFile.delete()
        }
    }

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runOnMainThread {
            runCatching { appContext.startActivity(intent) }
        }
    }

    fun reopenInstaller() {
        val current = _state.value as? AppUpdateUiState.ReadyToInstall ?: return
        val file = File(current.apkFilePath)
        if (file.isFile) {
            triggerInstall(current.release, file)
        } else {
            _state.value = AppUpdateUiState.Available(
                currentVersion = currentVersion,
                release = current.release,
                showDialog = true
            )
        }
    }

    fun resumePendingInstallIfPermitted() {
        val current = _state.value
        if (current !is AppUpdateUiState.NeedsInstallPermission) return
        if (!appContext.packageManager.canRequestPackageInstalls()) return
        val file = File(current.apkFilePath)
        if (file.isFile) {
            triggerInstall(current.release, file)
        } else {
            _state.value = AppUpdateUiState.Available(
                currentVersion = currentVersion,
                release = current.release,
                showDialog = true
            )
        }
    }

    fun cancelDownload() {
        val currentRelease = when (val s = _state.value) {
            is AppUpdateUiState.Downloading -> s.release
            is AppUpdateUiState.Verifying -> s.release
            else -> null
        }
        downloadJob?.cancel()
        downloadJob = null
        _state.value = if (currentRelease != null) {
            AppUpdateUiState.Available(
                currentVersion = currentVersion,
                release = currentRelease,
                showDialog = false
            )
        } else {
            AppUpdateUiState.Idle
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun triggerInstall(release: UpdateReleaseInfo, apkFile: File) {
        if (!apkFile.isFile) {
            _state.value = AppUpdateUiState.Error(
                release = release,
                messageKey = UpdateErrorKind.INSTALL_FAILED,
                showDialog = true
            )
            return
        }
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            _state.value = AppUpdateUiState.NeedsInstallPermission(
                release = release,
                apkFilePath = apkFile.absolutePath
            )
            return
        }

        runOnMainThread {
            val launched = runCatching {
                val contentUri = FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, APK_MIME_TYPE)
                    clipData = ClipData.newRawUri(null, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(installIntent)
            }.isSuccess

            _state.value = if (launched) {
                AppUpdateUiState.ReadyToInstall(release = release, apkFilePath = apkFile.absolutePath)
            } else {
                AppUpdateUiState.Error(
                    release = release,
                    messageKey = UpdateErrorKind.INSTALL_FAILED,
                    showDialog = true
                )
            }
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun fetchTextFromGitHub(
        url: String,
        acceptHeader: String = "application/vnd.github+json"
    ): String {
        val conn = openTrustedConnection(url, acceptHeader = acceptHeader)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openTrustedConnection(url: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = url
        repeat(MAX_REDIRECTS) {
            if (!isTrustedGitHubUrl(currentUrl)) {
                throw SecurityException("Untrusted URL: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", acceptHeader)
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect without Location")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    companion object {
        private const val LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/caca0638/onyx-standby/releases/latest"
        private const val PREFS_NAME = "onyx_update_prefs"
        private const val KEY_LAST_CHECK_EPOCH_MS = "last_check_epoch_ms"
        private const val AUTO_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L
        internal const val CACHED_APK_RETENTION_MS = 24L * 60L * 60L * 1000L
        private const val UPDATES_DIR_NAME = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val USER_AGENT = "OnyxStandBy-Android-Updater"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_REDIRECTS = 5

        private val downloadMutex = Mutex()
        private val SHA256_LINE = Regex("([0-9a-fA-F]{64})[ \\t]+\\*?(.+)")

        private fun resolveCurrentVersion(context: Context): String {
            return runCatching {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
                pkgInfo.versionName.orEmpty().ifBlank { "0.0.0" }
            }.getOrDefault("0.0.0")
        }

        internal fun shouldDeleteCachedApk(
            fileName: String,
            lastModifiedMs: Long,
            nowMs: Long,
            currentVersion: String
        ): Boolean {
            val isApk = fileName.endsWith(".apk", ignoreCase = true)
            val isPart = fileName.endsWith(".part", ignoreCase = true)
            if (!isApk && !isPart) return false
            val ageMs = nowMs - lastModifiedMs
            if (ageMs >= CACHED_APK_RETENTION_MS) return true
            if (isApk && currentVersion.isNotBlank()) {
                val normVersion = normalizeVersion(currentVersion)
                if (normVersion.isNotEmpty() && fileName.contains("v$normVersion", ignoreCase = true)) {
                    return true
                }
            }
            return false
        }

        internal fun normalizeVersion(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val noPrefix = if (trimmed.startsWith("v", ignoreCase = true)) {
                trimmed.substring(1)
            } else {
                trimmed
            }
            return noPrefix.substringBefore('-').substringBefore('+').trim()
        }

        internal fun compareVersions(a: String, b: String): Int {
            val partsA = normalizeVersion(a).split('.').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
            val partsB = normalizeVersion(b).split('.').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
            val len = maxOf(partsA.size, partsB.size)
            for (i in 0 until len) {
                val segA = partsA.getOrElse(i) { 0 }
                val segB = partsB.getOrElse(i) { 0 }
                if (segA != segB) return segA.compareTo(segB)
            }
            return 0
        }

        internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val normRemote = normalizeVersion(remoteTag)
            val normCurrent = normalizeVersion(currentVersion)
            if (normRemote.isEmpty() || normCurrent.isEmpty()) return false
            return compareVersions(normRemote, normCurrent) > 0
        }

        internal fun shouldAutoPrompt(
            remoteVersion: String,
            currentVersion: String,
            skippedVersion: String
        ): Boolean {
            if (!isNewerVersion(remoteVersion, currentVersion)) return false
            val normSkipped = normalizeVersion(skippedVersion)
            if (normSkipped.isNotEmpty() && compareVersions(remoteVersion, normSkipped) == 0) {
                return false
            }
            return true
        }

        internal fun isTrustedGitHubUrl(url: String): Boolean {
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            return host == "github.com" ||
                host == "api.github.com" ||
                host == "objects.githubusercontent.com" ||
                host == "release-assets.githubusercontent.com" ||
                host.endsWith(".github.com") ||
                host.endsWith(".githubusercontent.com")
        }

        internal fun parseReleaseJson(json: String): UpdateReleaseInfo? {
            val root = runCatching { MinimalJsonParser(json).parseObject() }.getOrNull() ?: return null
            if (root["draft"] == true || root["prerelease"] == true) return null

            val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
            val versionName = normalizeVersion(tagName)
            if (versionName.isEmpty()) return null

            @Suppress("UNCHECKED_CAST")
            val assets = (root["assets"] as? List<Any?>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

            val apkAssets = assets.filter { asset ->
                val name = (asset["name"] as? String).orEmpty()
                val url = (asset["browser_download_url"] as? String).orEmpty()
                name.endsWith(".apk", ignoreCase = true) && isTrustedGitHubUrl(url)
            }
            val chosenApk = apkAssets.firstOrNull { asset ->
                (asset["name"] as? String).orEmpty().startsWith("OnyxStandBy-", ignoreCase = true)
            } ?: apkAssets.firstOrNull() ?: return null

            val apkName = (chosenApk["name"] as? String)?.trim().orEmpty()
            val apkUrl = (chosenApk["browser_download_url"] as? String)?.trim().orEmpty()
            val apkSize = (chosenApk["size"] as? Number)?.toLong() ?: 0L
            if (apkName.isEmpty() || apkUrl.isEmpty()) return null

            val sumsAsset = assets.firstOrNull { asset ->
                val name = (asset["name"] as? String).orEmpty()
                val url = (asset["browser_download_url"] as? String).orEmpty()
                name.equals("SHA256SUMS.txt", ignoreCase = true) && isTrustedGitHubUrl(url)
            }
            val sumsUrl = (sumsAsset?.get("browser_download_url") as? String)?.trim()

            val rawBody = (root["body"] as? String).orEmpty()
            return UpdateReleaseInfo(
                tagName = tagName,
                versionName = versionName,
                releaseNotes = formatReleaseNotesSummary(rawBody),
                apkFileName = apkName,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize,
                sha256SumsUrl = sumsUrl
            )
        }

        internal fun formatReleaseNotesSummary(rawBody: String): String {
            if (rawBody.isBlank()) return ""
            val cleanedLines = mutableListOf<String>()
            var inCodeBlock = false
            for (rawLine in rawBody.lineSequence()) {
                val trimmed = rawLine.trim()
                if (trimmed.startsWith("```")) {
                    inCodeBlock = !inCodeBlock
                    continue
                }
                if (inCodeBlock || trimmed.isEmpty() || trimmed == "---") continue
                if (trimmed.startsWith("Check the APK against", ignoreCase = true) ||
                    trimmed.startsWith("Verify Download Integrity", ignoreCase = true)
                ) {
                    continue
                }
                val noHeading = trimmed.trimStart('#').trim()
                val noBold = noHeading.replace("**", "").replace("`", "")
                val normalized = if (noBold.startsWith("- ")) "• ${noBold.drop(2)}" else noBold
                if (normalized.isNotBlank()) {
                    cleanedLines += normalized
                }
                if (cleanedLines.size >= 5) break
            }
            return cleanedLines.joinToString("\n")
        }

        internal fun parseExpectedSha256(sumsText: String, apkFileName: String): String? {
            if (apkFileName.isBlank()) return null
            for (rawLine in sumsText.lineSequence()) {
                val match = SHA256_LINE.matchEntire(rawLine.trim()) ?: continue
                if (match.groupValues[2].removePrefix("./") == apkFileName) {
                    return match.groupValues[1].lowercase(Locale.ROOT)
                }
            }
            return null
        }

        internal suspend fun copyAndHashApk(
            input: InputStream,
            output: OutputStream,
            onProgress: suspend (Long) -> Unit
        ): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                currentCoroutineContext().ensureActive()
                if (read < 0) break
                output.write(buffer, 0, read)
                digest.update(buffer, 0, read)
                downloaded += read
                onProgress(downloaded)
            }
            return digest.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
        }
    }
}

/**
 * Compact recursive-descent JSON parser so update payload parsing is 100% pure-Kotlin and
 * unit-testable on the host JVM without Android's org.json stub.
 */
private class MinimalJsonParser(private val input: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        return readObject()
    }

    private fun readValue(): Any? {
        skipWhitespace()
        if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (val ch = input[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            '-', in '0'..'9' -> readNumber()
            else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
        }
    }

    private fun readObject(): Map<String, Any?> {
        expect('{')
        val map = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            pos++
            return map
        }
        while (pos < input.length) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            expect(':')
            map[key] = readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
        throw IllegalArgumentException("Unterminated JSON object")
    }

    private fun readArray(): List<Any?> {
        expect('[')
        val list = ArrayList<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            pos++
            return list
        }
        while (pos < input.length) {
            list.add(readValue())
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
        throw IllegalArgumentException("Unterminated JSON array")
    }

    private fun readString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            if (ch == '"') return sb.toString()
            if (ch == '\\') {
                if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                when (val esc = input[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                        val code = input.substring(pos, pos + 4).toInt(16)
                        sb.append(code.toChar())
                        pos += 4
                    }
                    else -> throw IllegalArgumentException("Unknown escape \\$esc")
                }
            } else {
                sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun readNumber(): Number {
        val start = pos
        while (pos < input.length && input[pos] in "0123456789+-.eE") {
            pos++
        }
        val token = input.substring(start, pos)
        return if (token.contains('.') || token.contains('e', ignoreCase = true)) {
            token.toDouble()
        } else {
            token.toLong()
        }
    }

    private fun readLiteral(literal: String, value: Any?): Any? {
        if (!input.startsWith(literal, pos)) {
            throw IllegalArgumentException("Expected $literal at $pos")
        }
        pos += literal.length
        return value
    }

    private fun expect(ch: Char) {
        if (pos >= input.length || input[pos] != ch) {
            throw IllegalArgumentException("Expected '$ch' at $pos")
        }
        pos++
    }

    private fun peek(): Char? = if (pos < input.length) input[pos] else null

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) {
            pos++
        }
    }
}
