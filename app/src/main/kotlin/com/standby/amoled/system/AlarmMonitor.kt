package com.standby.amoled.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class NextAlarmState(
    val triggerTimeMs: Long? = null,
    val isCalendarReminder: Boolean = false
)

/**
 * Zero-permission, event-driven observer for Android's next scheduled alarm clock.
 */
object AlarmMonitor {

    private val defaultLocale: Locale = Locale.US

    fun readNextAlarm(context: Context): NextAlarmState {
        val manager = context.applicationContext.getSystemService(AlarmManager::class.java)
            ?: return NextAlarmState()
        val alarm = runCatching { manager.nextAlarmClock }.getOrNull()
            ?: return NextAlarmState()
        return NextAlarmState(
            triggerTimeMs = alarm.triggerTime,
            isCalendarReminder = isCalendarReminderSource(alarm.showIntent?.creatorPackage)
        )
    }

    internal fun isCalendarReminderSource(creatorPackage: String?): Boolean = when (creatorPackage) {
        "com.android.providers.calendar",
        "com.android.calendar",
        "com.google.android.calendar",
        "com.samsung.android.calendar" -> true
        else -> false
    }

    fun observe(context: Context): Flow<NextAlarmState> = callbackFlow {
        val appContext = context.applicationContext

        fun emitCurrent() {
            trySend(readNextAlarm(appContext))
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) {
                    emitCurrent()
                }
            }
        }

        val filter = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(receiver, filter)
        }
        emitCurrent()

        awaitClose {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }.distinctUntilChanged()

    fun formatAlarmCountdown(
        triggerTimeMs: Long,
        nowMs: Long,
        isCalendarReminder: Boolean,
        hourUnit: String,
        minUnit: String
    ): String? {
        if (isCalendarReminder || triggerTimeMs <= nowMs) return null
        val remainingMs = triggerTimeMs - nowMs
        if (remainingMs !in 1L..(18L * 60L * 60_000L)) return null
        return formatRemainingDuration(remainingMs, hourUnit, minUnit)
    }

    fun formatAlarmLabel(
        triggerTimeMs: Long,
        nowMs: Long,
        use24Hour: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = defaultLocale
    ): String {
        val deltaMs = triggerTimeMs - nowMs
        val alarmDateTime = Instant.ofEpochMilli(triggerTimeMs).atZone(zoneId)
        val pattern = when {
            deltaMs <= 24L * 60L * 60L * 1000L -> if (use24Hour) "HH:mm" else "hh:mm a"
            deltaMs <= 7L * 24L * 60L * 60L * 1000L -> if (use24Hour) "EEE HH:mm" else "EEE hh:mm a"
            else -> if (use24Hour) "d MMM HH:mm" else "d MMM hh:mm a"
        }
        val raw = alarmDateTime.format(DateTimeFormatter.ofPattern(pattern, locale))
        return raw.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    }
}
