package com.standby.amoled.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import java.util.Locale
import kotlin.math.abs

val AmoledBlack = Color(0xFF000000)
val SurfaceDark = Color(0xFF0A0B0E)
val SurfaceCard = Color(0xFF0B0D11)
val SurfaceCardBorder = Color(0xFF1C2029)
val TextPrimary = Color(0xFFF2F4F8)
val TextSecondary = Color(0xFF8A92A0)
val NightRedPrimary = Color(0xFFC43A34)
val NightRedSecondary = Color(0xFF6E201D)
val NightRedSurface = Color(0xFF070202)
val ChargingGreen = Color(0xFF3CC46B)

/**
 * 12 curated eye-comfort AMOLED silk tones inspired by Apple StandBy.
 * Calibrated for calm low-glare readability in dark rooms (never harsh neon).
 */
enum class AccentPreset(
    val id: String,
    val labelTr: String,
    val color: Color,
    val softGlow: Color
) {
    PURE_WHITE("white", "İpek Beyaz", Color(0xFFF2F4F8), Color(0x22F2F4F8)),
    WARM_SAND("sand", "Sıcak Kum", Color(0xFFE8D5B7), Color(0x28E8D5B7)),
    CHAMPAGNE("champagne", "Şampanya", Color(0xFFF0C97A), Color(0x28F0C97A)),
    AMBER("amber", "Yumuşak Amber", Color(0xFFF0A548), Color(0x2AF0A548)),
    TERRACOTTA("terracotta", "Terrakota", Color(0xFFE6845C), Color(0x2AE6845C)),
    CRIMSON("crimson", "Yumuşak Mercan", Color(0xFFE86A66), Color(0x2AE86A66)),
    ROSE_DUST("rose", "Gül Tozu", Color(0xFFE88AA8), Color(0x2AE88AA8)),
    LAVENDER("lavender", "Sisli Lavanta", Color(0xFFB892E8), Color(0x2AB892E8)),
    SKY_MIST("sky", "Gökyüzü", Color(0xFF7CAEEB), Color(0x2A7CAEEB)),
    ICE_BLUE("ice", "Buz Sis", Color(0xFF76C9E8), Color(0x2A76C9E8)),
    SEAFOAM("seafoam", "Deniz Köpüğü", Color(0xFF66C9B8), Color(0x2A66C9B8)),
    EMERALD("emerald", "Adaçayı", Color(0xFF68C98A), Color(0x2A68C98A));

    companion object {
        fun fromId(id: String?): AccentPreset =
            entries.firstOrNull { it.id == id } ?: AMBER
    }
}

/**
 * 8 AMOLED-safe deep dark background tones (Pure Black default + calibrated subtle hues).
 * Always collapse to #000000 in AOD Dimmed Mode and Night Mode.
 */
@Immutable
enum class BackgroundPreset(
    val id: String,
    val color: Color
) {
    PURE_BLACK("black", Color(0xFF000000)),
    MIDNIGHT_NAVY("navy", Color(0xFF070B14)),
    DEEP_FOREST("forest", Color(0xFF060F0B)),
    ESPRESSO("espresso", Color(0xFF110B07)),
    OBSIDIAN_PLUM("plum", Color(0xFF0E0814)),
    WARM_CHARCOAL("charcoal", Color(0xFF101012)),
    DEEP_SLATE("slate", Color(0xFF0B1014)),
    VELVET_WINE("wine", Color(0xFF14070A));

    companion object {
        fun fromId(id: String?): BackgroundPreset =
            entries.firstOrNull { it.id == id } ?: PURE_BLACK
    }
}

/**
 * Customizable eye-comfort Night Mode color tones (including Keep My Colors).
 */
@Immutable
enum class NightTintPreset(
    val id: String,
    val primary: Color?
) {
    EMBER_RED("red", Color(0xFFC43A34)),
    DIM_AMBER("amber", Color(0xFFC98A2E)),
    WARM_GOLD("gold", Color(0xFFC7A854)),
    MOON_BLUE("blue", Color(0xFF5A82B5)),
    SOFT_SAGE("sage", Color(0xFF549970)),
    OWN_COLORS("own", null);

    companion object {
        fun fromId(id: String?): NightTintPreset =
            entries.firstOrNull { it.id == id } ?: EMBER_RED
    }
}

object NightPaletteHelper {
    // Apply after palette selection so custom colors and night tints get the same treatment.
    fun softenSecondaryText(color: Color): Color = color.copy(alpha = color.alpha * 0.94f)

    fun secondaryFrom(primary: Color): Color = Color(
        red = primary.red * 0.56f,
        green = primary.green * 0.56f,
        blue = primary.blue * 0.56f,
        alpha = 1f
    )

    fun surfaceFrom(primary: Color): Color = Color(
        red = primary.red * 0.045f,
        green = primary.green * 0.045f,
        blue = primary.blue * 0.045f,
        alpha = 1f
    )

    fun entryBgFrom(primary: Color): Color = Color(
        red = primary.red * 0.09f,
        green = primary.green * 0.09f,
        blue = primary.blue * 0.09f,
        alpha = 1f
    )

    fun dimOwnColor(color: Color): Color = Color(
        red = color.red * 0.76f,
        green = color.green * 0.76f,
        blue = color.blue * 0.76f,
        alpha = color.alpha
    )

    fun buildMediaColorMatrix(nightTint: Color?, alphaScale: Float = 0.88f): ColorMatrix {
        if (nightTint == null) {
            return ColorMatrix(
                floatArrayOf(
                    0.55f, 0f, 0f, 0f, 0f,
                    0f, 0.55f, 0f, 0f, 0f,
                    0f, 0f, 0.55f, 0f, 0f,
                    0f, 0f, 0f, alphaScale, 0f
                )
            )
        }
        val r = nightTint.red * 0.62f
        val g = nightTint.green * 0.62f
        val b = nightTint.blue * 0.62f
        return ColorMatrix(
            floatArrayOf(
                0.30f * r, 0.59f * r, 0.11f * r, 0f, 3f * nightTint.red,
                0.30f * g, 0.59f * g, 0.11f * g, 0f, 3f * nightTint.green,
                0.30f * b, 0.59f * b, 0.11f * b, 0f, 3f * nightTint.blue,
                0f, 0f, 0f, alphaScale, 0f
            )
        )
    }
}

/**
 * Pure JVM-safe HSV -> Eye-comfort AMOLED silk Color conversion.
 * Keeps saturation (0.60) and value (0.93) gentle so custom hues never glare in dark bedrooms.
 */
object AmoledColorSpectrum {
    private const val SILK_SATURATION = 0.60f
    private const val SILK_VALUE = 0.93f
    private const val DARK_BG_SATURATION = 0.55f
    private const val DARK_BG_VALUE = 0.11f
    private const val NIGHT_TINT_SATURATION = 0.65f
    private const val NIGHT_TINT_VALUE = 0.78f

    fun colorFromHue(hueDegrees: Float): Color =
        hsvToColor(hueDegrees, SILK_SATURATION, SILK_VALUE)

    /** AMOLED-safe dark background spectrum capped at V = 0.11 so bedrooms remain restful. */
    fun darkBackgroundFromHue(hueDegrees: Float): Color =
        hsvToColor(hueDegrees, DARK_BG_SATURATION, DARK_BG_VALUE)

    /** Dimmed Night Mode tint spectrum capped at V = 0.78 so bedrooms stay eye-comfortable. */
    fun nightColorFromHue(hueDegrees: Float): Color =
        hsvToColor(hueDegrees, NIGHT_TINT_SATURATION, NIGHT_TINT_VALUE)

    private fun hsvToColor(hueDegrees: Float, saturation: Float, value: Float): Color {
        val h = ((hueDegrees % 360f) + 360f) % 360f
        val c = value * saturation
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = value - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    fun hueFromArgb(argb: Int): Float {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        if (delta < 0.0001f) return 0f
        val raw = when (max) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return ((raw % 360f) + 360f) % 360f
    }

    fun formatHex(argb: Int): String {
        val rgb = argb and 0xFFFFFF
        return String.format(Locale.US, "#%06X", rgb)
    }
}
