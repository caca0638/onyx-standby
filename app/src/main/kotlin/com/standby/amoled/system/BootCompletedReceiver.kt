package com.standby.amoled.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.standby.amoled.data.StandByPreferences

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val prefs = StandByPreferences.getInstance(context)
            if (prefs.settings.value.autoAodEnabled) {
                StandByAutoTriggerService.start(context)
            }
            StandByTileService.requestTileSync(context)
        }
    }
}
