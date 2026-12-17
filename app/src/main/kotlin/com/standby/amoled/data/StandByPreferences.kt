package com.standby.amoled.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import com.standby.amoled.i18n.AppLanguage
import com.standby.amoled.system.ClockTicker
import com.standby.amoled.system.PomodoroPreset
import com.standby.amoled.system.PomodoroSoundStyle
import com.standby.amoled.ui.theme.AccentPreset
import com.standby.amoled.ui.theme.BackgroundPreset
import com.standby.amoled.ui.theme.NightTintPreset
import com.standby.amoled.ui.theme.TextPrimary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
enum class ClockStyle(val id: String, val labelTr: String) {
    BOLD_DIGITAL("bold", "StandBy Dev"),
    ANALOG("analog", "İsviçre Analog"),
    RETRO_FLIP("flip", "Mekanik Flip"),
    ULTRA_MINIMAL("minimal", "Galeri İnce"),
    DOT_MATRIX("dot_matrix", "Dot-Matrix"),
    HOLLOW_OUTLINE("hollow", "Neon Kontur"),
    ORBITAL("orbital", "Yörünge"),
    SEVEN_SEGMENT("vfd", "Retro VFD");

    fun next(): ClockStyle {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): ClockStyle {
            return entries.firstOrNull { it.id == id } ?: BOLD_DIGITAL
        }
    }
}

@Immutable
enum class BackgroundMode(val id: String) {
    SOLID("solid"),
    PHOTO("photo");

    companion object {
        fun fromId(id: String?): BackgroundMode =
            entries.firstOrNull { it.id == id } ?: SOLID
    }
}

@Immutable
data class StandBySettings(
    val language: AppLanguage = AppLanguage.EN,
    val onboardingCompleted: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.AMBER,
    val customAccentArgb: Int? = null,
    val clockTextColorArgb: Int? = null,
    val backgroundMode: BackgroundMode = BackgroundMode.SOLID,
    val backgroundPreset: BackgroundPreset = BackgroundPreset.PURE_BLACK,
    val customBackgroundArgb: Int? = null,
    val photoAutoColor: Boolean = true,
    val photoScrimAlpha: Float = 0.58f, // 0.35f..0.85f optical vignette intensity
    val photoIntervalMinutes: Int = 15, // 0 (fixed), 1, 5, 15, 30
    val photoShuffle: Boolean = false,
    val clockStyle: ClockStyle = ClockStyle.BOLD_DIGITAL,
    val nightMode: Boolean = false,
    val nightTintPreset: NightTintPreset = NightTintPreset.EMBER_RED,
    val customNightTintArgb: Int? = null,
    val autoNightScheduleEnabled: Boolean = false,
    val nightScheduleStartMinutes: Int = ClockTicker.DEFAULT_NIGHT_START_MINUTES,
    val nightScheduleEndMinutes: Int = ClockTicker.DEFAULT_NIGHT_END_MINUTES,
    val use24Hour: Boolean = true,
    val showSeconds: Boolean = false,
    val burnInProtection: Boolean = true,
    val brightnessLevel: Float = 0.7f, // 0.05f..1.0f normal StandBy brightness
    val defaultPage: Int = 1, // Giant Clock default for clean first impression
    val autoAodEnabled: Boolean = true,
    val autoAodChargingOnly: Boolean = false,
    val lowBatteryGuardEnabled: Boolean = true,
    val aodBrightnessLevel: Float = 0.06f, // 0.015f..0.35f dimmed AOD brightness
    val autoCloseOnPortrait: Boolean = true,
    val showNextAlarm: Boolean = true,
    val showNotificationBadges: Boolean = true,
    val showPomodoroPage: Boolean = true,
    val pomodoroPresetId: String = PomodoroPreset.CLASSIC.id,
    val pomodoroCustomFocusMinutes: Int = 45,
    val pomodoroCustomBreakMinutes: Int = 10,
    val pomodoroSoundEnabled: Boolean = true,
    val pomodoroSoundStyle: PomodoroSoundStyle = PomodoroSoundStyle.ZEN_BELL,
    val pomodoroVibrationEnabled: Boolean = true,
    val pomodoroAutoContinue: Boolean = false,
    val gesturesEnabled: Boolean = true,
    val skippedUpdateVersion: String = ""
) {
    val resolvedAccentColor: Color
        get() = customAccentArgb?.let { Color(it) } ?: accentPreset.color

    val resolvedClockTextColor: Color
        get() = clockTextColorArgb?.let { Color(it) } ?: TextPrimary

    val resolvedBackgroundColor: Color
        get() = customBackgroundArgb?.let { Color(it) } ?: backgroundPreset.color

    /** Resolved Night Mode tint color, or null when NightTintPreset.OWN_COLORS is active. */
    val resolvedNightTintColor: Color?
        get() = customNightTintArgb?.let { Color(it) } ?: nightTintPreset.primary

    val resolvedPomodoroPreset: PomodoroPreset
        get() = PomodoroPreset.resolve(
            presetId = pomodoroPresetId,
            customFocusMinutes = pomodoroCustomFocusMinutes,
            customBreakMinutes = pomodoroCustomBreakMinutes
        )
}

class StandByPreferences private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<StandBySettings> = _settings.asStateFlow()

    private fun load(): StandBySettings {
        val rawCustomArgb = prefs.getInt(KEY_CUSTOM_ACCENT_ARGB, 0)
        val rawClockColorArgb = prefs.getInt(KEY_CLOCK_TEXT_COLOR_ARGB, 0)
        val rawCustomBgArgb = prefs.getInt(KEY_CUSTOM_BG_ARGB, 0)
        val rawCustomNightArgb = prefs.getInt(KEY_CUSTOM_NIGHT_TINT_ARGB, 0)
        val rawInterval = prefs.getInt(KEY_PHOTO_INTERVAL_MINUTES, 15)
        val sanitizedInterval = if (rawInterval in ALLOWED_PHOTO_INTERVALS) rawInterval else 15
        return StandBySettings(
            language = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.EN.code)),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false),
            accentPreset = AccentPreset.fromId(prefs.getString(KEY_ACCENT, AccentPreset.AMBER.id)),
            customAccentArgb = if (rawCustomArgb != 0) rawCustomArgb else null,
            clockTextColorArgb = if (rawClockColorArgb != 0) rawClockColorArgb else null,
            backgroundMode = BackgroundMode.fromId(prefs.getString(KEY_BG_MODE, BackgroundMode.SOLID.id)),
            backgroundPreset = BackgroundPreset.fromId(prefs.getString(KEY_BG_PRESET, BackgroundPreset.PURE_BLACK.id)),
            customBackgroundArgb = if (rawCustomBgArgb != 0) rawCustomBgArgb else null,
            photoAutoColor = prefs.getBoolean(KEY_PHOTO_AUTO_COLOR, true),
            photoScrimAlpha = prefs.getFloat(KEY_PHOTO_SCRIM_ALPHA, 0.58f).coerceIn(0.35f, 0.85f),
            photoIntervalMinutes = sanitizedInterval,
            photoShuffle = prefs.getBoolean(KEY_PHOTO_SHUFFLE, false),
            clockStyle = ClockStyle.fromId(prefs.getString(KEY_CLOCK_STYLE, ClockStyle.BOLD_DIGITAL.id)),
            nightMode = prefs.getBoolean(KEY_NIGHT_MODE, false),
            nightTintPreset = NightTintPreset.fromId(
                prefs.getString(KEY_NIGHT_TINT_PRESET, NightTintPreset.EMBER_RED.id)
            ),
            customNightTintArgb = if (rawCustomNightArgb != 0) rawCustomNightArgb else null,
            autoNightScheduleEnabled = prefs.getBoolean(KEY_AUTO_NIGHT_SCHEDULE, false),
            nightScheduleStartMinutes = prefs.getInt(KEY_NIGHT_START_MINUTES, ClockTicker.DEFAULT_NIGHT_START_MINUTES)
                .coerceIn(0, ClockTicker.MINUTES_PER_DAY - 1),
            nightScheduleEndMinutes = prefs.getInt(KEY_NIGHT_END_MINUTES, ClockTicker.DEFAULT_NIGHT_END_MINUTES)
                .coerceIn(0, ClockTicker.MINUTES_PER_DAY - 1),
            use24Hour = prefs.getBoolean(KEY_USE_24H, true),
            showSeconds = prefs.getBoolean(KEY_SHOW_SECONDS, false),
            burnInProtection = prefs.getBoolean(KEY_BURN_IN, true),
            brightnessLevel = prefs.getFloat(KEY_BRIGHTNESS, 0.7f).coerceIn(0.05f, 1.0f),
            defaultPage = prefs.getInt(KEY_DEFAULT_PAGE, 1).coerceIn(0, 3),
            autoAodEnabled = prefs.getBoolean(KEY_AUTO_AOD_ENABLED, true),
            autoAodChargingOnly = prefs.getBoolean(KEY_AUTO_AOD_CHARGING_ONLY, false),
            lowBatteryGuardEnabled = prefs.getBoolean(KEY_LOW_BATTERY_GUARD, true),
            aodBrightnessLevel = prefs.getFloat(KEY_AOD_BRIGHTNESS, 0.06f).coerceIn(0.015f, 0.35f),
            autoCloseOnPortrait = prefs.getBoolean(KEY_AUTO_CLOSE_PORTRAIT, true),
            showNextAlarm = prefs.getBoolean(KEY_SHOW_NEXT_ALARM, true),
            showNotificationBadges = prefs.getBoolean(KEY_SHOW_NOTIFICATION_BADGES, true),
            showPomodoroPage = prefs.getBoolean(KEY_SHOW_POMODORO_PAGE, true),
            pomodoroPresetId = PomodoroPreset.resolve(
                presetId = prefs.getString(KEY_POMODORO_PRESET_ID, PomodoroPreset.CLASSIC.id),
                customFocusMinutes = 45,
                customBreakMinutes = 10
            ).id,
            pomodoroCustomFocusMinutes = prefs.getInt(KEY_POMODORO_CUSTOM_FOCUS_MIN, 45)
                .coerceIn(PomodoroPreset.MIN_FOCUS_MINUTES, PomodoroPreset.MAX_FOCUS_MINUTES),
            pomodoroCustomBreakMinutes = prefs.getInt(KEY_POMODORO_CUSTOM_BREAK_MIN, 10)
                .coerceIn(PomodoroPreset.MIN_BREAK_MINUTES, PomodoroPreset.MAX_BREAK_MINUTES),
            pomodoroSoundEnabled = prefs.getBoolean(KEY_POMODORO_SOUND_ENABLED, true),
            pomodoroSoundStyle = PomodoroSoundStyle.fromId(
                prefs.getString(KEY_POMODORO_SOUND_STYLE, PomodoroSoundStyle.ZEN_BELL.id)
            ),
            pomodoroVibrationEnabled = prefs.getBoolean(KEY_POMODORO_VIBRATION_ENABLED, true),
            pomodoroAutoContinue = prefs.getBoolean(KEY_POMODORO_AUTO_CONTINUE, false),
            gesturesEnabled = prefs.getBoolean(KEY_GESTURES_ENABLED, true),
            skippedUpdateVersion = prefs.getString(KEY_SKIPPED_UPDATE_VERSION, "").orEmpty()
        )
    }

    @Synchronized
    fun update(transform: (StandBySettings) -> StandBySettings) {
        val current = _settings.value
        val updated = transform(current)
        if (updated == current) return
        prefs.edit {
            putString(KEY_LANGUAGE, updated.language.code)
            putBoolean(KEY_ONBOARDING_COMPLETED, updated.onboardingCompleted)
            putString(KEY_ACCENT, updated.accentPreset.id)
            putInt(KEY_CUSTOM_ACCENT_ARGB, updated.customAccentArgb ?: 0)
            putInt(KEY_CLOCK_TEXT_COLOR_ARGB, updated.clockTextColorArgb ?: 0)
            putString(KEY_BG_MODE, updated.backgroundMode.id)
            putString(KEY_BG_PRESET, updated.backgroundPreset.id)
            putInt(KEY_CUSTOM_BG_ARGB, updated.customBackgroundArgb ?: 0)
            putBoolean(KEY_PHOTO_AUTO_COLOR, updated.photoAutoColor)
            putFloat(KEY_PHOTO_SCRIM_ALPHA, updated.photoScrimAlpha)
            putInt(KEY_PHOTO_INTERVAL_MINUTES, updated.photoIntervalMinutes)
            putBoolean(KEY_PHOTO_SHUFFLE, updated.photoShuffle)
            putString(KEY_CLOCK_STYLE, updated.clockStyle.id)
            putBoolean(KEY_NIGHT_MODE, updated.nightMode)
            putString(KEY_NIGHT_TINT_PRESET, updated.nightTintPreset.id)
            putInt(KEY_CUSTOM_NIGHT_TINT_ARGB, updated.customNightTintArgb ?: 0)
            putBoolean(KEY_AUTO_NIGHT_SCHEDULE, updated.autoNightScheduleEnabled)
            putInt(KEY_NIGHT_START_MINUTES, updated.nightScheduleStartMinutes)
            putInt(KEY_NIGHT_END_MINUTES, updated.nightScheduleEndMinutes)
            putBoolean(KEY_USE_24H, updated.use24Hour)
            putBoolean(KEY_SHOW_SECONDS, updated.showSeconds)
            putBoolean(KEY_BURN_IN, updated.burnInProtection)
            putFloat(KEY_BRIGHTNESS, updated.brightnessLevel)
            putInt(KEY_DEFAULT_PAGE, updated.defaultPage)
            putBoolean(KEY_AUTO_AOD_ENABLED, updated.autoAodEnabled)
            putBoolean(KEY_AUTO_AOD_CHARGING_ONLY, updated.autoAodChargingOnly)
            putBoolean(KEY_LOW_BATTERY_GUARD, updated.lowBatteryGuardEnabled)
            putFloat(KEY_AOD_BRIGHTNESS, updated.aodBrightnessLevel)
            putBoolean(KEY_AUTO_CLOSE_PORTRAIT, updated.autoCloseOnPortrait)
            putBoolean(KEY_SHOW_NEXT_ALARM, updated.showNextAlarm)
            putBoolean(KEY_SHOW_NOTIFICATION_BADGES, updated.showNotificationBadges)
            putBoolean(KEY_SHOW_POMODORO_PAGE, updated.showPomodoroPage)
            putString(KEY_POMODORO_PRESET_ID, updated.pomodoroPresetId)
            putInt(KEY_POMODORO_CUSTOM_FOCUS_MIN, updated.pomodoroCustomFocusMinutes)
            putInt(KEY_POMODORO_CUSTOM_BREAK_MIN, updated.pomodoroCustomBreakMinutes)
            putBoolean(KEY_POMODORO_SOUND_ENABLED, updated.pomodoroSoundEnabled)
            putString(KEY_POMODORO_SOUND_STYLE, updated.pomodoroSoundStyle.id)
            putBoolean(KEY_POMODORO_VIBRATION_ENABLED, updated.pomodoroVibrationEnabled)
            putBoolean(KEY_POMODORO_AUTO_CONTINUE, updated.pomodoroAutoContinue)
            putBoolean(KEY_GESTURES_ENABLED, updated.gesturesEnabled)
            putString(KEY_SKIPPED_UPDATE_VERSION, updated.skippedUpdateVersion)
        }
        _settings.value = updated
    }

    @Synchronized
    fun reload() {
        _settings.value = load()
    }

    companion object {
        private var instance: StandByPreferences? = null

        @Synchronized
        fun getInstance(context: Context): StandByPreferences {
            return instance ?: StandByPreferences(context.applicationContext).also { instance = it }
        }

        private const val PREFS_NAME = "amoled_standby_prefs"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_ACCENT = "accent"
        private const val KEY_CUSTOM_ACCENT_ARGB = "custom_accent_argb"
        private const val KEY_CLOCK_TEXT_COLOR_ARGB = "clock_text_color_argb"
        private const val KEY_BG_MODE = "background_mode"
        private const val KEY_BG_PRESET = "background_preset"
        private const val KEY_CUSTOM_BG_ARGB = "custom_background_argb"
        private const val KEY_PHOTO_AUTO_COLOR = "photo_auto_color"
        private const val KEY_PHOTO_SCRIM_ALPHA = "photo_scrim_alpha"
        private const val KEY_PHOTO_INTERVAL_MINUTES = "photo_interval_minutes"
        private const val KEY_PHOTO_SHUFFLE = "photo_shuffle"
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_NIGHT_MODE = "night_mode"
        private const val KEY_NIGHT_TINT_PRESET = "night_tint_preset"
        private const val KEY_CUSTOM_NIGHT_TINT_ARGB = "custom_night_tint_argb"
        private const val KEY_AUTO_NIGHT_SCHEDULE = "auto_night_schedule"
        private const val KEY_NIGHT_START_MINUTES = "night_schedule_start_minutes"
        private const val KEY_NIGHT_END_MINUTES = "night_schedule_end_minutes"
        private const val KEY_USE_24H = "use_24h"
        private const val KEY_SHOW_SECONDS = "show_seconds"
        private const val KEY_BURN_IN = "burn_in"
        private const val KEY_BRIGHTNESS = "brightness"
        private const val KEY_DEFAULT_PAGE = "default_page"
        private const val KEY_AUTO_AOD_ENABLED = "auto_aod_enabled"
        private const val KEY_AUTO_AOD_CHARGING_ONLY = "auto_aod_charging_only"
        private const val KEY_LOW_BATTERY_GUARD = "low_battery_guard"
        private const val KEY_AOD_BRIGHTNESS = "aod_brightness"
        private const val KEY_AUTO_CLOSE_PORTRAIT = "auto_close_portrait"
        private const val KEY_SHOW_NEXT_ALARM = "show_next_alarm"
        private const val KEY_SHOW_NOTIFICATION_BADGES = "show_notification_badges"
        private const val KEY_SHOW_POMODORO_PAGE = "show_pomodoro_page"
        private const val KEY_POMODORO_PRESET_ID = "pomodoro_preset_id"
        private const val KEY_POMODORO_CUSTOM_FOCUS_MIN = "pomodoro_custom_focus_minutes"
        private const val KEY_POMODORO_CUSTOM_BREAK_MIN = "pomodoro_custom_break_minutes"
        private const val KEY_POMODORO_SOUND_ENABLED = "pomodoro_sound_enabled"
        private const val KEY_POMODORO_SOUND_STYLE = "pomodoro_sound_style"
        private const val KEY_POMODORO_VIBRATION_ENABLED = "pomodoro_vibration_enabled"
        private const val KEY_POMODORO_AUTO_CONTINUE = "pomodoro_auto_continue"
        private const val KEY_GESTURES_ENABLED = "gestures_enabled"
        private const val KEY_SKIPPED_UPDATE_VERSION = "skipped_update_version"
        private val ALLOWED_PHOTO_INTERVALS = setOf(0, 1, 5, 15, 30)
    }
}
