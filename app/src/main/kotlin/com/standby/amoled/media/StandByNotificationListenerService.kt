package com.standby.amoled.media

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Provides MediaSessionManager access and interactive AMOLED notification badges.
 * Zero background decoding while StandBy UI is not visible or badges are disabled.
 */
class StandByNotificationListenerService : NotificationListenerService() {

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var refreshJob: Job? = null
    private val appNameCache = ConcurrentHashMap<String, String>()
    private val pendingIntents = ConcurrentHashMap<String, PendingIntent>()
    private val iconCache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_ICON_CACHE_SIZE
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        if (NotificationBadgeStore.isUiVisible && NotificationBadgeStore.isEnabled) {
            scheduleRefresh(immediate = true)
        }
    }

    override fun onListenerDisconnected() {
        if (activeInstance === this) {
            activeInstance = null
        }
        pendingIntents.clear()
        NotificationBadgeStore.clear()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        workerScope.cancel()
        pendingIntents.clear()
        synchronized(iconCache) { iconCache.clear() }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Zero background work while StandBy UI is not visible or badges are disabled
        if (!NotificationBadgeStore.isUiVisible || !NotificationBadgeStore.isEnabled) return
        scheduleRefresh(immediate = false)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (!NotificationBadgeStore.isUiVisible || !NotificationBadgeStore.isEnabled) return
        scheduleRefresh(immediate = false)
    }

    private fun scheduleRefresh(immediate: Boolean) {
        refreshJob?.cancel()
        refreshJob = workerScope.launch {
            if (!immediate) delay(180L)
            refreshBadgesInternal()
        }
    }

    private fun refreshBadgesInternal() {
        val active = runCatching { activeNotifications }.getOrNull() ?: emptyArray()
        val latestIconByPackage = HashMap<String, Triple<Long, String, Icon?>>()
        val nextIntents = HashMap<String, PendingIntent>()

        val candidates = ArrayList<NotificationBadgeCandidate>(active.size)
        for (sbn in active) {
            val notification = sbn.notification ?: continue
            val pkg = sbn.packageName ?: continue
            val flags = notification.flags
            val extras = notification.extras

            val rawTitle = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val rawText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

            val contentIntent = notification.contentIntent
            if (contentIntent != null) {
                nextIntents[sbn.key] = contentIntent
            }

            val candidate = NotificationBadgeCandidate(
                key = sbn.key,
                packageName = pkg,
                postTime = sbn.postTime,
                isOngoing = sbn.isOngoing || (flags and Notification.FLAG_ONGOING_EVENT) != 0,
                isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                isForegroundService = (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
                category = notification.category,
                title = rawTitle.take(80),
                text = rawText.replace('\n', ' ').take(160),
                hasContentIntent = contentIntent != null
            )
            candidates.add(candidate)

            val existing = latestIconByPackage[pkg]
            if (existing == null || sbn.postTime >= existing.first) {
                val icon = notification.smallIcon
                val iconKeyPart = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    icon != null &&
                    icon.type == Icon.TYPE_RESOURCE
                ) {
                    runCatching { icon.resId }.getOrDefault(0)
                } else {
                    icon?.hashCode() ?: 0
                }
                latestIconByPackage[pkg] = Triple(sbn.postTime, "$pkg:$iconKeyPart", icon)
            }
        }

        pendingIntents.clear()
        pendingIntents.putAll(nextIntents)

        val aggregated = NotificationBadgeAggregator.aggregate(
            candidates = candidates,
            ownPackageName = packageName,
            maxApps = MAX_VISIBLE_APPS,
            maxEntriesPerApp = MAX_ENTRIES_PER_APP
        )

        val uiItems = aggregated.items.map { summary ->
            val iconEntry = latestIconByPackage[summary.packageName]
            val cacheKey = iconEntry?.second ?: summary.packageName
            val bitmap = resolveSmallIcon(summary.packageName, cacheKey, iconEntry?.third)
            NotificationBadgeItem(
                packageName = summary.packageName,
                appName = resolveAppName(summary.packageName),
                count = summary.count,
                icon = bitmap,
                entries = summary.entries
            )
        }

        NotificationBadgeStore.update(
            NotificationBadgesUiState(
                items = uiItems,
                overflowCount = aggregated.overflowCount
            )
        )
    }

    private fun resolveAppName(pkg: String): String {
        return appNameCache.getOrPut(pkg) {
            runCatching {
                val info = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(info).toString()
            }.getOrElse {
                pkg.substringAfterLast('.').replaceFirstChar { it.uppercaseChar() }
            }
        }
    }

    private fun resolveSmallIcon(pkg: String, cacheKey: String, icon: Icon?): ImageBitmap? {
        synchronized(iconCache) {
            iconCache[cacheKey]?.let { return it }
        }
        if (icon == null) return null

        val rendered = runCatching {
            // Load via target package context first so third-party apps (Instagram, WhatsApp, etc.) resolve reliably on Android 11+
            val targetCtx = runCatching {
                createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
            }.getOrDefault(this)

            val drawable = (runCatching { icon.loadDrawable(targetCtx) }.getOrNull()
                ?: runCatching { icon.loadDrawable(this) }.getOrNull())
                ?.mutate() ?: return null

            drawable.setTint(Color.WHITE)
            val bitmap = Bitmap.createBitmap(ICON_SIZE_PX, ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, ICON_SIZE_PX, ICON_SIZE_PX)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull() ?: return null

        synchronized(iconCache) {
            iconCache[cacheKey] = rendered
        }
        return rendered
    }

    private fun openInternal(context: Context, key: String?, pkg: String): Boolean {
        val pi = key?.let { pendingIntents[it] }
        if (pi != null) {
            val sent = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val mode = if (Build.VERSION.SDK_INT >= 36) {
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                    } else {
                        @Suppress("DEPRECATION")
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    }
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(mode)
                    pi.send(context, 0, null, null, null, null, options.toBundle())
                } else {
                    pi.send()
                }
            }.isSuccess
            if (sent) return true
        }

        // Fallback: open target app launcher intent
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching { context.startActivity(launchIntent) }.isSuccess
    }

    private fun dismissKeyInternal(key: String) {
        runCatching { cancelNotification(key) }
        pendingIntents.remove(key)
        scheduleRefresh(immediate = false)
    }

    private fun dismissPackageInternal(pkg: String) {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        for (sbn in active) {
            val notification = sbn.notification ?: continue
            val isOngoing = sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
            if (sbn.packageName == pkg && !isOngoing) {
                runCatching { cancelNotification(sbn.key) }
                pendingIntents.remove(sbn.key)
            }
        }
        scheduleRefresh(immediate = false)
    }

    companion object {
        private const val ICON_SIZE_PX = 48
        private const val MAX_ICON_CACHE_SIZE = 32
        private const val MAX_VISIBLE_APPS = 5
        private const val MAX_ENTRIES_PER_APP = 5

        @Volatile
        private var activeInstance: StandByNotificationListenerService? = null

        fun requestBadgeRefresh() {
            activeInstance?.scheduleRefresh(immediate = true)
        }

        fun openNotification(context: Context, key: String?, packageName: String): Boolean {
            return activeInstance?.openInternal(context, key, packageName) ?: run {
                val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } ?: return false
                runCatching { context.startActivity(intent) }.isSuccess
            }
        }

        fun dismissNotification(key: String) {
            activeInstance?.dismissKeyInternal(key)
        }

        fun dismissPackage(packageName: String) {
            activeInstance?.dismissPackageInternal(packageName)
        }
    }
}
