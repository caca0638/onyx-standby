package com.standby.amoled.media

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Icon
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

/**
 * Provides MediaSessionManager access and privacy-safe minimal notification badges
 * (small monochrome icons + per-app counts only; never reads or stores notification text).
 */
class StandByNotificationListenerService : NotificationListenerService() {

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var refreshJob: Job? = null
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
        NotificationBadgeStore.clear()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        workerScope.cancel()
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
        val latestIconByPackage = HashMap<String, Pair<String, Icon?>>()

        val candidates = ArrayList<NotificationBadgeCandidate>(active.size)
        for (sbn in active) {
            val notification = sbn.notification ?: continue
            val flags = notification.flags
            val candidate = NotificationBadgeCandidate(
                packageName = sbn.packageName ?: continue,
                postTime = sbn.postTime,
                isOngoing = sbn.isOngoing || (flags and Notification.FLAG_ONGOING_EVENT) != 0,
                isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                isForegroundService = (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
                category = notification.category
            )
            candidates.add(candidate)

            val existing = latestIconByPackage[candidate.packageName]
            if (existing == null || sbn.postTime >= (existing.first.substringBefore('|').toLongOrNull() ?: 0L)) {
                val icon = notification.smallIcon
                val iconKeyPart = if (icon != null && icon.type == Icon.TYPE_RESOURCE) {
                    runCatching { icon.resId }.getOrDefault(0)
                } else {
                    icon?.hashCode() ?: 0
                }
                val resKey = "${sbn.postTime}|${candidate.packageName}:$iconKeyPart"
                latestIconByPackage[candidate.packageName] = resKey to icon
            }
        }

        val aggregated = NotificationBadgeAggregator.aggregate(
            candidates = candidates,
            ownPackageName = packageName,
            maxApps = MAX_VISIBLE_APPS
        )

        val uiItems = aggregated.items.map { summary ->
            val iconEntry = latestIconByPackage[summary.packageName]
            val cacheKey = iconEntry?.first?.substringAfter('|') ?: summary.packageName
            val bitmap = resolveSmallIcon(cacheKey, iconEntry?.second)
            NotificationBadgeItem(
                packageName = summary.packageName,
                count = summary.count,
                icon = bitmap
            )
        }

        NotificationBadgeStore.update(
            NotificationBadgesUiState(
                items = uiItems,
                overflowCount = aggregated.overflowCount
            )
        )
    }

    private fun resolveSmallIcon(cacheKey: String, icon: Icon?): ImageBitmap? {
        synchronized(iconCache) {
            iconCache[cacheKey]?.let { return it }
        }
        if (icon == null) return null

        val rendered = runCatching {
            val drawable = icon.loadDrawable(this)?.mutate() ?: return null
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

    companion object {
        private const val ICON_SIZE_PX = 48
        private const val MAX_ICON_CACHE_SIZE = 32
        private const val MAX_VISIBLE_APPS = 5

        @Volatile
        private var activeInstance: StandByNotificationListenerService? = null

        fun requestBadgeRefresh() {
            activeInstance?.scheduleRefresh(immediate = true)
        }
    }
}
