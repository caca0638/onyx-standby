package com.standby.amoled.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

enum class ChargeSource(val labelTr: String) {
    NONE("Pilde"),
    AC("Hızlı / Priz"),
    USB("USB Şarj"),
    WIRELESS("Kablosuz Şarj")
}

@Immutable
data class BatteryState(
    val levelPercent: Int = 0,
    val isCharging: Boolean = false,
    val isFull: Boolean = false,
    val chargeSource: ChargeSource = ChargeSource.NONE,
    val isPlugged: Boolean = false,
    val isChargePaused: Boolean = false,
    val temperatureTenthsC: Int? = null,
    val chargeTimeRemainingMs: Long? = null
)

internal fun formatRemainingDuration(durationMs: Long, hourUnit: String, minUnit: String): String {
    if (durationMs < 60_000L) return "<1$minUnit"
    val totalMinutes = 1L + (durationMs - 1L) / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours == 0L -> "$minutes$minUnit"
        minutes == 0L -> "$hours$hourUnit"
        else -> "$hours$hourUnit $minutes$minUnit"
    }
}

object BatteryMonitor {
    fun resolveThermalWarningVisible(temperatureTenthsC: Int?, wasVisible: Boolean): Boolean = when {
        temperatureTenthsC == null || temperatureTenthsC <= 400 -> false
        temperatureTenthsC >= 420 -> true
        else -> wasVisible
    }

    fun formatTempC(temperatureTenthsC: Int): String =
        "${(temperatureTenthsC / 10.0).roundToInt()}°C"

    fun formatChargeDuration(durationMs: Long, hourUnit: String, minUnit: String): String =
        formatRemainingDuration(durationMs, hourUnit, minUnit)

    fun isCurrentlyCharging(context: Context): Boolean {
        val intent = context.applicationContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        ) ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            (status == BatteryManager.BATTERY_STATUS_FULL && plugged != 0) ||
            plugged != 0
    }

    fun getCurrentBatteryLevelPercent(context: Context): Int {
        val intent = context.applicationContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        ) ?: return 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        return if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
    }

    fun observe(context: Context): Flow<BatteryState> = callbackFlow {
        val appContext = context.applicationContext

        fun parse(intent: Intent?): BatteryState {
            if (intent == null) return BatteryState()
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val percent = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0

            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
            val isFull = status == BatteryManager.BATTERY_STATUS_FULL

            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val source = when {
                plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> ChargeSource.WIRELESS
                plugged and BatteryManager.BATTERY_PLUGGED_AC != 0 -> ChargeSource.AC
                plugged and BatteryManager.BATTERY_PLUGGED_USB != 0 -> ChargeSource.USB
                else -> ChargeSource.NONE
            }

            return BatteryState(
                levelPercent = percent,
                isCharging = isCharging || (isFull && source != ChargeSource.NONE),
                isFull = isFull,
                chargeSource = source,
                isPlugged = plugged != 0,
                isChargePaused = plugged != 0 && !isCharging && !isFull,
                temperatureTenthsC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                    .takeIf { it > 0 }
            )
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(parse(intent))
            }
        }

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val initialIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(receiver, filter)
        }
        trySend(parse(initialIntent))

        awaitClose {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }.distinctUntilChanged().map { state ->
        // Query once per distinct battery update, off the receiver's main thread.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && state.isCharging && !state.isFull) {
            val remaining = runCatching {
                context.applicationContext.getSystemService(BatteryManager::class.java)
                    ?.computeChargeTimeRemaining()
            }.getOrNull()?.takeIf { it > 0L }
            state.copy(chargeTimeRemainingMs = remaining)
        } else {
            state
        }
    }.flowOn(Dispatchers.IO)
}
