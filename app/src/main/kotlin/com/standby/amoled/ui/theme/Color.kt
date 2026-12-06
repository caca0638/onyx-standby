package com.standby.amoled.ui.theme

import androidx.compose.ui.graphics.Color

val AmoledBlack = Color(0xFF000000)
val SurfaceDark = Color(0xFF0E1014)
val SurfaceCard = Color(0xFF13161C)
val SurfaceCardBorder = Color(0xFF232833)
val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFF8E96A4)
val NightRedPrimary = Color(0xFFFF3B30)
val NightRedSecondary = Color(0xFFB3261E)
val NightRedSurface = Color(0xFF140505)
val ChargingGreen = Color(0xFF30D158)

enum class AccentPreset(
    val id: String,
    val labelTr: String,
    val color: Color,
    val softGlow: Color
) {
    PURE_WHITE("white", "Saf Beyaz", Color(0xFFFFFFFF), Color(0x28FFFFFF)),
    AMBER("amber", "Amber", Color(0xFFFF9F0A), Color(0x33FF9F0A)),
    ICE_BLUE("ice", "Buz Mavi", Color(0xFF64D2FF), Color(0x3064D2FF)),
    EMERALD("emerald", "Zümrüt", Color(0xFF30D158), Color(0x3030D158)),
    LAVENDER("lavender", "Lavanta", Color(0xFFBF5AF2), Color(0x30BF5AF2)),
    CRIMSON("crimson", "Kızıl", Color(0xFFFF453A), Color(0x30FF453A));

    companion object {
        fun fromId(id: String?): AccentPreset =
            entries.firstOrNull { it.id == id } ?: AMBER
    }
}
