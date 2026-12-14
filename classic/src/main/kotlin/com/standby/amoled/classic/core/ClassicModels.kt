package com.standby.amoled.classic.core

import android.content.Context
import android.content.SharedPreferences

enum class ClassicLanguage(val code: String, val badge: String) {
    EN("en", "EN"),
    TR("tr", "TR"),
    ES("es", "ES");

    companion object {
        fun fromCode(code: String?): ClassicLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class ClassicClockStyle(val id: String) {
    BOLD_DIGITAL("bold"),
    ANALOG("analog"),
    RETRO_FLIP("flip"),
    ULTRA_MINIMAL("minimal"),
    DOT_MATRIX("dot_matrix"),
    HOLLOW_OUTLINE("hollow"),
    ORBITAL("orbital"),
    SEVEN_SEGMENT("vfd");

    fun next(): ClassicClockStyle {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): ClassicClockStyle =
            entries.firstOrNull { it.id == id } ?: BOLD_DIGITAL
    }
}

enum class ClassicAccent(val id: String, val colorInt: Int) {
    SILK_WHITE("white", 0xFFF4F5F8.toInt()),
    WARM_SAND("sand", 0xFFE6C89E.toInt()),
    CHAMPAGNE("champagne", 0xFFF0D4A8.toInt()),
    AMBER("amber", 0xFFF5B041.toInt()),
    TERRACOTTA("terracotta", 0xFFE07A5F.toInt()),
    CRIMSON("crimson", 0xFFE63946.toInt()),
    ROSE("rose", 0xFFE88AA8.toInt()),
    LAVENDER("lavender", 0xFFB8A3F8.toInt()),
    SKY("sky", 0xFF7CAEEB.toInt()),
    ICE_BLUE("ice", 0xFF7EC8FF.toInt()),
    SEAFOAM("seafoam", 0xFF66E2B7.toInt()),
    EMERALD("emerald", 0xFF32D74B.toInt());

    companion object {
        fun fromId(id: String?): ClassicAccent =
            entries.firstOrNull { it.id == id } ?: AMBER
    }
}

enum class ClassicBackgroundMode(val id: String) {
    SOLID("solid"),
    PHOTO("photo");

    companion object {
        fun fromId(id: String?): ClassicBackgroundMode =
            entries.firstOrNull { it.id == id } ?: SOLID
    }
}

enum class ClassicBackgroundPreset(val id: String, val colorInt: Int) {
    PURE_BLACK("pure_black", 0xFF000000.toInt()),
    MIDNIGHT_NAVY("midnight_navy", 0xFF060A14.toInt()),
    DEEP_FOREST("deep_forest", 0xFF050E09.toInt()),
    ESPRESSO("espresso", 0xFF100A07.toInt()),
    OBSIDIAN_PLUM("obsidian_plum", 0xFF0D0712.toInt()),
    WARM_CHARCOAL("warm_charcoal", 0xFF0E0E11.toInt()),
    DEEP_SLATE("deep_slate", 0xFF070D12.toInt()),
    VELVET_WINE("velvet_wine", 0xFF13060A.toInt());

    companion object {
        fun fromId(id: String?): ClassicBackgroundPreset =
            entries.firstOrNull { it.id == id } ?: PURE_BLACK
    }
}

enum class ClassicNightTint(val id: String, val primaryColorInt: Int?) {
    EMBER_RED("red", 0xFFD93829.toInt()),
    DIM_AMBER("amber", 0xFFC98A2E.toInt()),
    WARM_GOLD("gold", 0xFFB8943A.toInt()),
    MOON_BLUE("blue", 0xFF4B74B8.toInt()),
    SOFT_SAGE("sage", 0xFF529E73.toInt()),
    OWN_COLORS("own", null);

    companion object {
        fun fromId(id: String?): ClassicNightTint =
            entries.firstOrNull { it.id == id } ?: EMBER_RED
    }
}

data class ClassicSettings(
    val language: ClassicLanguage = ClassicLanguage.EN,
    val onboardingCompleted: Boolean = false,
    val clockStyle: ClassicClockStyle = ClassicClockStyle.BOLD_DIGITAL,
    val accent: ClassicAccent = ClassicAccent.AMBER,
    val customAccentArgb: Int? = null,
    val clockTextColorArgb: Int? = null,
    val backgroundMode: ClassicBackgroundMode = ClassicBackgroundMode.SOLID,
    val backgroundPreset: ClassicBackgroundPreset = ClassicBackgroundPreset.PURE_BLACK,
    val customBackgroundArgb: Int? = null,
    val photoAutoColor: Boolean = true,
    val photoScrimAlpha: Float = 0.58f,
    val photoIntervalMinutes: Int = 15,
    val photoShuffle: Boolean = false,
    val nightMode: Boolean = false,
    val nightTint: ClassicNightTint = ClassicNightTint.EMBER_RED,
    val customNightTintArgb: Int? = null,
    val autoNightScheduleEnabled: Boolean = false,
    val nightScheduleStartMinutes: Int = ClassicClockMath.DEFAULT_NIGHT_START_MINUTES,
    val nightScheduleEndMinutes: Int = ClassicClockMath.DEFAULT_NIGHT_END_MINUTES,
    val use24Hour: Boolean = true,
    val showSeconds: Boolean = false,
    val burnInProtection: Boolean = true,
    val brightnessLevel: Float = 0.72f, // 0.015f..1.0f
    val defaultPage: Int = 1, // 0: Split, 1: Giant Clock, 2: Music, 3: Pomodoro
    val showNextAlarm: Boolean = true,
    val showNotificationBadges: Boolean = true,
    val showPomodoroPage: Boolean = true,
    val gesturesEnabled: Boolean = true,
    val pomodoroPresetId: String = PomodoroPreset.CLASSIC.id,
    val pomodoroCustomFocusMinutes: Int = 45,
    val pomodoroCustomBreakMinutes: Int = 10,
    val pomodoroSoundEnabled: Boolean = true,
    val pomodoroSoundStyle: PomodoroSoundStyle = PomodoroSoundStyle.ZEN_BELL,
    val pomodoroVibrationEnabled: Boolean = true,
    val pomodoroAutoContinue: Boolean = false
) {
    val resolvedAccentColorInt: Int
        get() = customAccentArgb ?: accent.colorInt

    val resolvedClockTextColorInt: Int
        get() = clockTextColorArgb ?: DEFAULT_CLOCK_TEXT_ARGB

    val resolvedBackgroundColorInt: Int
        get() = customBackgroundArgb ?: backgroundPreset.colorInt

    val resolvedNightTintColorInt: Int?
        get() = customNightTintArgb ?: nightTint.primaryColorInt

    val resolvedPomodoroPreset: PomodoroPreset
        get() = PomodoroPreset.resolve(
            presetId = pomodoroPresetId,
            customFocusMinutes = pomodoroCustomFocusMinutes,
            customBreakMinutes = pomodoroCustomBreakMinutes
        )

    val effectiveBrightness: Float
        get() {
            val raw = brightnessLevel.coerceIn(MIN_BRIGHTNESS, 1.0f)
            return if (nightMode) minOf(raw, NIGHT_BRIGHTNESS_CEILING) else raw
        }

    companion object {
        const val MIN_BRIGHTNESS = 0.015f
        const val NIGHT_BRIGHTNESS_CEILING = 0.09f
        const val DEFAULT_CLOCK_TEXT_ARGB = 0xFFF4F5F8.toInt()
        val ALLOWED_PHOTO_INTERVALS = setOf(0, 1, 5, 15, 30)
    }
}

class ClassicPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    var current: ClassicSettings = load()
        private set

    fun update(transform: (ClassicSettings) -> ClassicSettings): ClassicSettings {
        val prev = current
        val next = transform(prev)
        if (next == prev) return prev
        current = next
        prefs.edit()
            .putString(KEY_LANG, next.language.code)
            .putBoolean(KEY_ONBOARDING, next.onboardingCompleted)
            .putString(KEY_STYLE, next.clockStyle.id)
            .putString(KEY_ACCENT, next.accent.id)
            .putInt(KEY_CUSTOM_ACCENT, next.customAccentArgb ?: 0)
            .putInt(KEY_CLOCK_COLOR, next.clockTextColorArgb ?: 0)
            .putString(KEY_BG_MODE, next.backgroundMode.id)
            .putString(KEY_BG_PRESET, next.backgroundPreset.id)
            .putInt(KEY_CUSTOM_BG, next.customBackgroundArgb ?: 0)
            .putBoolean(KEY_PHOTO_AUTO_COLOR, next.photoAutoColor)
            .putFloat(KEY_PHOTO_SCRIM, next.photoScrimAlpha)
            .putInt(KEY_PHOTO_INTERVAL, next.photoIntervalMinutes)
            .putBoolean(KEY_PHOTO_SHUFFLE, next.photoShuffle)
            .putBoolean(KEY_NIGHT, next.nightMode)
            .putString(KEY_NIGHT_TINT, next.nightTint.id)
            .putInt(KEY_CUSTOM_NIGHT_TINT, next.customNightTintArgb ?: 0)
            .putBoolean(KEY_AUTO_NIGHT, next.autoNightScheduleEnabled)
            .putInt(KEY_NIGHT_START, next.nightScheduleStartMinutes)
            .putInt(KEY_NIGHT_END, next.nightScheduleEndMinutes)
            .putBoolean(KEY_24H, next.use24Hour)
            .putBoolean(KEY_SECONDS, next.showSeconds)
            .putBoolean(KEY_BURN_IN, next.burnInProtection)
            .putFloat(KEY_BRIGHTNESS, next.brightnessLevel)
            .putInt(KEY_PAGE, next.defaultPage)
            .putBoolean(KEY_ALARM, next.showNextAlarm)
            .putBoolean(KEY_BADGES, next.showNotificationBadges)
            .putBoolean(KEY_SHOW_POMO, next.showPomodoroPage)
            .putBoolean(KEY_GESTURES, next.gesturesEnabled)
            .putString(KEY_POMO_PRESET, next.pomodoroPresetId)
            .putInt(KEY_POMO_FOCUS, next.pomodoroCustomFocusMinutes)
            .putInt(KEY_POMO_BREAK, next.pomodoroCustomBreakMinutes)
            .putBoolean(KEY_POMO_SOUND, next.pomodoroSoundEnabled)
            .putString(KEY_POMO_STYLE, next.pomodoroSoundStyle.id)
            .putBoolean(KEY_POMO_VIBRATE, next.pomodoroVibrationEnabled)
            .putBoolean(KEY_POMO_AUTO, next.pomodoroAutoContinue)
            .apply()
        return next
    }

    private fun load(): ClassicSettings {
        val rawCustomAccent = prefs.getInt(KEY_CUSTOM_ACCENT, 0)
        val rawClockColor = prefs.getInt(KEY_CLOCK_COLOR, 0)
        val rawCustomBg = prefs.getInt(KEY_CUSTOM_BG, 0)
        val rawCustomNight = prefs.getInt(KEY_CUSTOM_NIGHT_TINT, 0)
        val rawInterval = prefs.getInt(KEY_PHOTO_INTERVAL, 15)
        val sanitizedInterval = if (rawInterval in ClassicSettings.ALLOWED_PHOTO_INTERVALS) rawInterval else 15

        val rawFocus = prefs.getInt(KEY_POMO_FOCUS, 45)
            .coerceIn(PomodoroPreset.MIN_FOCUS_MINUTES, PomodoroPreset.MAX_FOCUS_MINUTES)
        val rawBreak = prefs.getInt(KEY_POMO_BREAK, 10)
            .coerceIn(PomodoroPreset.MIN_BREAK_MINUTES, PomodoroPreset.MAX_BREAK_MINUTES)
        val rawPreset = prefs.getString(KEY_POMO_PRESET, PomodoroPreset.CLASSIC.id)
        return ClassicSettings(
            language = ClassicLanguage.fromCode(prefs.getString(KEY_LANG, ClassicLanguage.EN.code)),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING, false),
            clockStyle = ClassicClockStyle.fromId(prefs.getString(KEY_STYLE, ClassicClockStyle.BOLD_DIGITAL.id)),
            accent = ClassicAccent.fromId(prefs.getString(KEY_ACCENT, ClassicAccent.AMBER.id)),
            customAccentArgb = if (rawCustomAccent != 0) rawCustomAccent else null,
            clockTextColorArgb = if (rawClockColor != 0) rawClockColor else null,
            backgroundMode = ClassicBackgroundMode.fromId(prefs.getString(KEY_BG_MODE, ClassicBackgroundMode.SOLID.id)),
            backgroundPreset = ClassicBackgroundPreset.fromId(prefs.getString(KEY_BG_PRESET, ClassicBackgroundPreset.PURE_BLACK.id)),
            customBackgroundArgb = if (rawCustomBg != 0) rawCustomBg else null,
            photoAutoColor = prefs.getBoolean(KEY_PHOTO_AUTO_COLOR, true),
            photoScrimAlpha = prefs.getFloat(KEY_PHOTO_SCRIM, 0.58f).coerceIn(0.35f, 0.85f),
            photoIntervalMinutes = sanitizedInterval,
            photoShuffle = prefs.getBoolean(KEY_PHOTO_SHUFFLE, false),
            nightMode = prefs.getBoolean(KEY_NIGHT, false),
            nightTint = ClassicNightTint.fromId(prefs.getString(KEY_NIGHT_TINT, ClassicNightTint.EMBER_RED.id)),
            customNightTintArgb = if (rawCustomNight != 0) rawCustomNight else null,
            autoNightScheduleEnabled = prefs.getBoolean(KEY_AUTO_NIGHT, false),
            nightScheduleStartMinutes = prefs.getInt(KEY_NIGHT_START, ClassicClockMath.DEFAULT_NIGHT_START_MINUTES)
                .coerceIn(0, ClassicClockMath.MINUTES_PER_DAY - 1),
            nightScheduleEndMinutes = prefs.getInt(KEY_NIGHT_END, ClassicClockMath.DEFAULT_NIGHT_END_MINUTES)
                .coerceIn(0, ClassicClockMath.MINUTES_PER_DAY - 1),
            use24Hour = prefs.getBoolean(KEY_24H, true),
            showSeconds = prefs.getBoolean(KEY_SECONDS, false),
            burnInProtection = prefs.getBoolean(KEY_BURN_IN, true),
            brightnessLevel = prefs.getFloat(KEY_BRIGHTNESS, 0.72f)
                .coerceIn(ClassicSettings.MIN_BRIGHTNESS, 1.0f),
            defaultPage = prefs.getInt(KEY_PAGE, 1).coerceIn(0, 3),
            showNextAlarm = prefs.getBoolean(KEY_ALARM, true),
            showNotificationBadges = prefs.getBoolean(KEY_BADGES, true),
            showPomodoroPage = prefs.getBoolean(KEY_SHOW_POMO, true),
            gesturesEnabled = prefs.getBoolean(KEY_GESTURES, true),
            pomodoroPresetId = PomodoroPreset.resolve(rawPreset, rawFocus, rawBreak).id,
            pomodoroCustomFocusMinutes = rawFocus,
            pomodoroCustomBreakMinutes = rawBreak,
            pomodoroSoundEnabled = prefs.getBoolean(KEY_POMO_SOUND, true),
            pomodoroSoundStyle = PomodoroSoundStyle.fromId(
                prefs.getString(KEY_POMO_STYLE, PomodoroSoundStyle.ZEN_BELL.id)
            ),
            pomodoroVibrationEnabled = prefs.getBoolean(KEY_POMO_VIBRATE, true),
            pomodoroAutoContinue = prefs.getBoolean(KEY_POMO_AUTO, false)
        )
    }

    companion object {
        private const val PREFS_NAME = "onyx_classic_prefs"
        private const val KEY_LANG = "language"
        private const val KEY_ONBOARDING = "onboarding_completed"
        private const val KEY_STYLE = "clock_style"
        private const val KEY_ACCENT = "accent"
        private const val KEY_CUSTOM_ACCENT = "custom_accent_argb"
        private const val KEY_CLOCK_COLOR = "clock_text_color_argb"
        private const val KEY_BG_MODE = "bg_mode"
        private const val KEY_BG_PRESET = "bg_preset"
        private const val KEY_CUSTOM_BG = "custom_bg_argb"
        private const val KEY_PHOTO_AUTO_COLOR = "photo_auto_color"
        private const val KEY_PHOTO_SCRIM = "photo_scrim_alpha"
        private const val KEY_PHOTO_INTERVAL = "photo_interval_minutes"
        private const val KEY_PHOTO_SHUFFLE = "photo_shuffle"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_NIGHT_TINT = "night_tint"
        private const val KEY_CUSTOM_NIGHT_TINT = "custom_night_tint_argb"
        private const val KEY_AUTO_NIGHT = "auto_night_schedule"
        private const val KEY_NIGHT_START = "night_start_minutes"
        private const val KEY_NIGHT_END = "night_end_minutes"
        private const val KEY_24H = "use_24h"
        private const val KEY_SECONDS = "show_seconds"
        private const val KEY_BURN_IN = "burn_in"
        private const val KEY_BRIGHTNESS = "brightness"
        private const val KEY_PAGE = "default_page"
        private const val KEY_ALARM = "show_alarm"
        private const val KEY_BADGES = "show_badges"
        private const val KEY_SHOW_POMO = "show_pomodoro_page"
        private const val KEY_GESTURES = "gestures_enabled"
        private const val KEY_POMO_PRESET = "pomo_preset"
        private const val KEY_POMO_FOCUS = "pomo_focus"
        private const val KEY_POMO_BREAK = "pomo_break"
        private const val KEY_POMO_SOUND = "pomo_sound"
        private const val KEY_POMO_STYLE = "pomo_style"
        private const val KEY_POMO_VIBRATE = "pomo_vibrate"
        private const val KEY_POMO_AUTO = "pomo_auto"
    }
}
