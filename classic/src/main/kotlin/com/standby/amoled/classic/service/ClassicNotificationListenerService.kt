package com.standby.amoled.classic.service

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

data class ClassicNotificationEntry(
    val packageName: String,
    val key: String?,
    val tag: String?,
    val id: Int,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?
)

data class ClassicNotificationGroup(
    val packageName: String,
    val appName: String,
    val count: Int,
    val entries: List<ClassicNotificationEntry>
)

data class ClassicBadgeSummary(
    val totalCount: Int = 0,
    val groups: List<ClassicNotificationGroup> = emptyList()
)

object ClassicBadgeRegistry {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(ClassicBadgeSummary) -> Unit>()

    @Volatile
    var latest: ClassicBadgeSummary = ClassicBadgeSummary()
        private set

    @Volatile
    internal var activeService: ClassicNotificationListenerService? = null

    fun addListener(listener: (ClassicBadgeSummary) -> Unit) {
        listeners.addIfAbsent(listener)
        listener(latest)
    }

    fun removeListener(listener: (ClassicBadgeSummary) -> Unit) {
        listeners.remove(listener)
    }

    fun openNotification(context: Context, entry: ClassicNotificationEntry?, packageName: String) {
        val pendingIntent = entry?.contentIntent
        if (pendingIntent != null) {
            val sent = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
                    } else {
                        @Suppress("DEPRECATION")
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    }
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(mode)
                    pendingIntent.send(context, 0, null, null, null, null, options.toBundle())
                } else {
                    pendingIntent.send()
                }
            }.isSuccess
            if (sent) return
        }
        runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launch != null) {
                launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
            }
        }
    }

    fun dismissEntry(entry: ClassicNotificationEntry) {
        activeService?.cancelEntryCompat(entry)
    }

    fun dismissPackage(packageName: String) {
        val group = latest.groups.firstOrNull { it.packageName == packageName } ?: return
        val svc = activeService ?: return
        for (entry in group.entries) {
            svc.cancelEntryCompat(entry)
        }
    }

    internal fun publish(summary: ClassicBadgeSummary) {
        latest = summary
        mainHandler.post {
            for (listener in listeners) {
                listener(summary)
            }
        }
    }
}

/**
 * Notification listener compatible down to Android 4.3 (API 18).
 * Captures grouped interactive notifications and serves as MediaSessionManager anchor on API 21+.
 */
class ClassicNotificationListenerService : NotificationListenerService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val appNameCache = HashMap<String, String>()

    override fun onCreate() {
        super.onCreate()
        ClassicBadgeRegistry.activeService = this
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            mainHandler.postDelayed({ refreshActive() }, 500L)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ClassicBadgeRegistry.activeService = this
        refreshActive()
    }

    override fun onListenerDisconnected() {
        if (ClassicBadgeRegistry.activeService === this) {
            ClassicBadgeRegistry.activeService = null
            ClassicBadgeRegistry.publish(ClassicBadgeSummary())
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (ClassicBadgeRegistry.activeService === this) {
            ClassicBadgeRegistry.activeService = null
            ClassicBadgeRegistry.publish(ClassicBadgeSummary())
        }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (ClassicBadgeRegistry.activeService == null) {
            ClassicBadgeRegistry.activeService = this
        }
        refreshActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (ClassicBadgeRegistry.activeService == null) {
            ClassicBadgeRegistry.activeService = this
        }
        refreshActive()
    }

    internal fun cancelEntryCompat(entry: ClassicNotificationEntry) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && !entry.key.isNullOrBlank()) {
                cancelNotification(entry.key)
            } else {
                @Suppress("DEPRECATION")
                cancelNotification(entry.packageName, entry.tag, entry.id)
            }
        }
    }

    private fun refreshActive() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        val ownPkg = packageName
        val grouped = LinkedHashMap<String, MutableList<ClassicNotificationEntry>>()
        var total = 0

        for (sbn in list) {
            val pkg = sbn.packageName ?: continue
            if (pkg == ownPkg || pkg == "android" || pkg == "com.android.systemui") continue
            val notif = sbn.notification ?: continue
            if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) continue
            if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue

            val extras = notif.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            val entryKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
                runCatching { sbn.key }.getOrNull()
            } else {
                null
            }
            val bucket = grouped.getOrPut(pkg) { ArrayList() }
            bucket.add(
                ClassicNotificationEntry(
                    packageName = pkg,
                    key = entryKey,
                    tag = sbn.tag,
                    id = sbn.id,
                    title = title,
                    text = text,
                    postTime = sbn.postTime,
                    contentIntent = notif.contentIntent
                )
            )
            total++
        }

        val groups = grouped.entries.take(5).map { (pkg, entries) ->
            ClassicNotificationGroup(
                packageName = pkg,
                appName = resolveAppLabel(pkg),
                count = entries.size,
                entries = entries.sortedByDescending { it.postTime }.take(6)
            )
        }
        ClassicBadgeRegistry.publish(ClassicBadgeSummary(totalCount = total, groups = groups))
    }

    private fun resolveAppLabel(pkg: String): String {
        appNameCache[pkg]?.let { return it }
        val label = runCatching {
            val ai = packageManager.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
        appNameCache[pkg] = label
        return label
    }
}
