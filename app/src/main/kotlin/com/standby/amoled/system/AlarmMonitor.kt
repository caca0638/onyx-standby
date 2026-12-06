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
    val triggerTimeMs: Long? = null
)

/**
 * Zero-permission, event-driven observer for Android's next scheduled alarm clock.
 */
object AlarmMonitor {

    private val turkishLocale: Locale = Locale.forLanguageTag("tr-TR")
    private val time24Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", turkishLocale)
    private val time12Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a", turkishLocale)
    private val day24Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE HH:mm", turkishLocale)
    private val day12Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE hh:mm a", turkishLocale)
    private val date24Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM HH:mm", turkishLocale)
    private val date12Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM hh:mm a", turkishLocale)

    fun readNextAlarm(context: Context): NextAlarmState {
        val manager = context.applicationContext.getSystemService(AlarmManager::class.java)
            ?: return NextAlarmState(null)
        val trigger = runCatching { manager.nextAlarmClock?.triggerTime }.getOrNull()
        return NextAlarmState(triggerTimeMs = trigger)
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

    /**
     * Pure formatting helper for displaying the next alarm badge cleanly.
     */
    fun formatAlarmLabel(
        triggerTimeMs: Long,
        nowMs: Long,
        use24Hour: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val deltaMs = triggerTimeMs - nowMs
        val alarmDateTime = Instant.ofEpochMilli(triggerTimeMs).atZone(zoneId)
        val raw = when {
            deltaMs <= 24L * 60L * 60L * 1000L -> {
                alarmDateTime.format(if (use24Hour) time24Formatter else time12Formatter)
            }
            deltaMs <= 7L * 24L * 60L * 60L * 1000L -> {
                alarmDateTime.format(if (use24Hour) day24Formatter else day12Formatter)
            }
            else -> {
                alarmDateTime.format(if (use24Hour) date24Formatter else date12Formatter)
            }
        }
        return raw.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(turkishLocale) else ch.toString()
        }
    }
}
