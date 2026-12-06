package com.standby.amoled.media

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class NotificationEntryDetail(
    val key: String,
    val title: String,
    val text: String,
    val postTimeMs: Long,
    val hasContentIntent: Boolean
)

@Immutable
data class NotificationBadgeItem(
    val packageName: String,
    val appName: String,
    val count: Int,
    val icon: ImageBitmap? = null,
    val entries: List<NotificationEntryDetail> = emptyList()
)

@Immutable
data class NotificationBadgesUiState(
    val items: List<NotificationBadgeItem> = emptyList(),
    val overflowCount: Int = 0
)

/**
 * Pure notification metadata descriptor for filtering & grouping.
 */
data class NotificationBadgeCandidate(
    val packageName: String,
    val postTime: Long,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean,
    val isForegroundService: Boolean,
    val category: String?,
    val key: String = "",
    val title: String = "",
    val text: String = "",
    val hasContentIntent: Boolean = false
)

data class AggregatedBadgeSummary(
    val packageName: String,
    val count: Int,
    val latestPostTime: Long,
    val entries: List<NotificationEntryDetail>
)

data class AggregatedBadgesResult(
    val items: List<AggregatedBadgeSummary>,
    val overflowCount: Int
)

/**
 * Pure filtering & aggregation rules for minimal AMOLED notification badges.
 */
object NotificationBadgeAggregator {

    private val EXCLUDED_CATEGORIES = setOf(
        "transport",
        "service",
        "sys",
        "progress",
        "status",
        "navigation"
    )

    fun aggregate(
        candidates: List<NotificationBadgeCandidate>,
        ownPackageName: String,
        maxApps: Int = 5,
        maxEntriesPerApp: Int = 5
    ): AggregatedBadgesResult {
        val grouped = LinkedHashMap<String, MutableList<NotificationBadgeCandidate>>()
        for (item in candidates) {
            if (item.packageName.isBlank() || item.packageName == ownPackageName) continue
            if (item.isOngoing || item.isGroupSummary || item.isForegroundService) continue
            val cat = item.category?.lowercase()
            if (cat != null && cat in EXCLUDED_CATEGORIES) continue
            grouped.getOrPut(item.packageName) { mutableListOf() }.add(item)
        }

        val sorted = grouped.entries
            .map { (pkg, list) ->
                val sortedList = list.sortedByDescending { it.postTime }
                AggregatedBadgeSummary(
                    packageName = pkg,
                    count = list.size,
                    latestPostTime = sortedList.first().postTime,
                    entries = sortedList.take(maxEntriesPerApp).map { c ->
                        NotificationEntryDetail(
                            key = c.key,
                            title = c.title,
                            text = c.text,
                            postTimeMs = c.postTime,
                            hasContentIntent = c.hasContentIntent
                        )
                    }
                )
            }
            .sortedByDescending { it.latestPostTime }

        val limit = maxApps.coerceAtLeast(1)
        val visible = sorted.take(limit)
        val overflow = (sorted.size - visible.size).coerceAtLeast(0)
        return AggregatedBadgesResult(items = visible, overflowCount = overflow)
    }
}

/**
 * Process-local reactive store bridged between StandByNotificationListenerService and Compose UI.
 */
object NotificationBadgeStore {

    private val _state = MutableStateFlow(NotificationBadgesUiState())
    val state: StateFlow<NotificationBadgesUiState> = _state.asStateFlow()

    @Volatile
    var isUiVisible: Boolean = false
        private set

    @Volatile
    var isEnabled: Boolean = true
        private set

    fun setUiVisible(visible: Boolean) {
        isUiVisible = visible
        if (visible && isEnabled) {
            StandByNotificationListenerService.requestBadgeRefresh()
        }
    }

    fun setEnabled(enabled: Boolean) {
        if (isEnabled == enabled) return
        isEnabled = enabled
        if (!enabled) {
            clear()
        } else if (isUiVisible) {
            StandByNotificationListenerService.requestBadgeRefresh()
        }
    }

    fun openNotification(context: Context, key: String?, packageName: String): Boolean {
        return StandByNotificationListenerService.openNotification(context, key, packageName)
    }

    fun dismissNotification(key: String) {
        StandByNotificationListenerService.dismissNotification(key)
    }

    fun dismissPackage(packageName: String) {
        StandByNotificationListenerService.dismissPackage(packageName)
    }

    internal fun update(newState: NotificationBadgesUiState) {
        if (_state.value != newState) {
            _state.value = newState
        }
    }

    internal fun clear() {
        update(NotificationBadgesUiState())
    }
}
