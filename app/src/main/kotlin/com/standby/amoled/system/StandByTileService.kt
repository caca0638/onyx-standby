package com.standby.amoled.system

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.standby.amoled.data.StandByPreferences
import com.standby.amoled.i18n.AppStringsProvider

/**
 * Quick Settings tile allowing one-tap toggle of background Auto-AOD monitoring
 * without opening the app.
 */
class StandByTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val preferences = StandByPreferences.getInstance(this)
        updateTileState(preferences.settings.value.autoAodEnabled)
    }

    override fun onClick() {
        super.onClick()
        val preferences = StandByPreferences.getInstance(this)
        preferences.update { it.copy(autoAodEnabled = !it.autoAodEnabled) }
        val newEnabled = preferences.settings.value.autoAodEnabled
        StandByAutoTriggerService.syncServiceState(this, newEnabled)
        updateTileState(newEnabled)
    }

    private fun updateTileState(enabled: Boolean) {
        val tile = qsTile ?: return
        val strings = AppStringsProvider.forLanguage(StandByPreferences.getInstance(this).settings.value.language)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) strings.tileActive else strings.tileInactive
        }
        tile.updateTile()
    }

    companion object {
        fun requestTileSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, StandByTileService::class.java)
                )
            }
        }
    }
}
