# Keep all AndroidManifest entry points (services, receivers, tile, dream)
-keep class com.standby.amoled.dream.StandByDreamService { *; }
-keep class com.standby.amoled.media.StandByNotificationListenerService { *; }
-keep class com.standby.amoled.system.StandByAutoTriggerService { *; }
-keep class com.standby.amoled.system.StandByTileService { *; }
-keep class com.standby.amoled.system.BootCompletedReceiver { *; }
