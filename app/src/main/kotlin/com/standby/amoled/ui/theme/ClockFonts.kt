package com.standby.amoled.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.standby.amoled.R

/**
 * Bundled static (non-variable) SIL OFL display fonts for flagship iPhone StandBy-grade typography.
 * Using static TTFs guarantees clean single-outline vector contours with zero Stroke self-intersections.
 */
object ClockFonts {
    val DisplayHeavy: FontFamily = FontFamily(
        Font(R.font.font_display_heavy, weight = FontWeight.Black)
    )

    val DisplayPoster: FontFamily = FontFamily(
        Font(R.font.font_display_poster, weight = FontWeight.Normal)
    )

    val DisplayThin: FontFamily = FontFamily(
        Font(R.font.font_display_thin, weight = FontWeight.ExtraLight)
    )
}
