package com.standby.amoled.ui.standby

import androidx.compose.runtime.Immutable

/**
 * Responsive layout dimensions computed from available screen dp and system fontScale.
 * Ensures consistent, overflow-free rendering across all standard (non-foldable) Android phones,
 * from compact 5.8" displays (~640x360dp landscape) to 6.9" Ultra displays (~960x440dp landscape).
 */
@Immutable
data class StandByLayoutMetrics(
    val horizontalPaddingDp: Float,
    val verticalPaddingDp: Float,
    val sectionSpacingDp: Float,
    val splitClockNormalSp: Float,
    val splitClockCompactSp: Float,
    val giantClockNormalSp: Float,
    val giantClockCompactSp: Float,
    val spotlightClockSp: Float,
    val splitAnalogSizeDp: Float,
    val giantAnalogSizeDp: Float,
    val pomodoroRingSizeDp: Float,
    val splitArtworkDp: Float,
    val spotlightArtworkDp: Float,
    val splitPlayButtonDp: Float,
    val spotlightPlayButtonDp: Float,
    val musicCardPaddingHorizontalDp: Float,
    val musicCardPaddingVerticalDp: Float
) {
    companion object {
        fun compute(
            widthDp: Float,
            heightDp: Float,
            isLandscape: Boolean,
            fontScale: Float = 1f
        ): StandByLayoutMetrics {
            val safeW = widthDp.coerceAtLeast(320f)
            val safeH = heightDp.coerceAtLeast(300f)
            val effectiveFontScale = fontScale.coerceAtLeast(1f)

            if (isLandscape) {
                val hPad = (safeW * 0.036f).coerceIn(18f, 36f)
                val vPad = (safeH * 0.055f).coerceIn(14f, 26f)
                val gap = (safeW * 0.030f).coerceIn(16f, 32f)

                val contentWidth = (safeW - hPad * 2f).coerceAtLeast(280f)
                val leftColWidth = ((contentWidth - gap) * 0.52f).coerceAtLeast(180f)

                val splitNormalTargetDp = minOf(safeH * 0.29f, leftColWidth * 0.305f).coerceIn(66f, 124f)
                val splitCompactTargetDp = (splitNormalTargetDp * 0.82f).coerceIn(54f, 102f)

                val giantNormalTargetDp = minOf(safeH * 0.43f, contentWidth * 0.235f).coerceIn(88f, 184f)
                val giantCompactTargetDp = (giantNormalTargetDp * 0.83f).coerceIn(72f, 152f)

                val spotlightClockTargetDp = (safeH * 0.082f).coerceIn(24f, 36f)
                val splitAnalog = minOf(safeH * 0.50f, leftColWidth * 0.62f).coerceIn(144f, 212f)
                val giantAnalog = minOf(safeH * 0.62f, contentWidth * 0.38f).coerceIn(180f, 264f)
                val pomodoroRing = minOf(safeH * 0.66f, contentWidth * 0.36f).coerceIn(184f, 264f)
                val splitArt = (safeH * 0.19f).coerceIn(56f, 82f)
                val spotlightArt = minOf(safeH * 0.56f, contentWidth * 0.28f).coerceIn(144f, 236f)

                val splitPlay = (safeH * 0.142f).coerceIn(48f, 60f)
                val spotlightPlay = (safeH * 0.152f).coerceIn(52f, 64f)

                return StandByLayoutMetrics(
                    horizontalPaddingDp = hPad,
                    verticalPaddingDp = vPad,
                    sectionSpacingDp = gap,
                    splitClockNormalSp = splitNormalTargetDp / effectiveFontScale,
                    splitClockCompactSp = splitCompactTargetDp / effectiveFontScale,
                    giantClockNormalSp = giantNormalTargetDp / effectiveFontScale,
                    giantClockCompactSp = giantCompactTargetDp / effectiveFontScale,
                    spotlightClockSp = spotlightClockTargetDp / effectiveFontScale,
                    splitAnalogSizeDp = splitAnalog,
                    giantAnalogSizeDp = giantAnalog,
                    pomodoroRingSizeDp = pomodoroRing,
                    splitArtworkDp = splitArt,
                    spotlightArtworkDp = spotlightArt,
                    splitPlayButtonDp = splitPlay,
                    spotlightPlayButtonDp = spotlightPlay,
                    musicCardPaddingHorizontalDp = (safeW * 0.025f).coerceIn(16f, 24f),
                    musicCardPaddingVerticalDp = (safeH * 0.048f).coerceIn(14f, 22f)
                )
            } else {
                val hPad = (safeW * 0.06f).coerceIn(18f, 28f)
                val vPad = (safeH * 0.04f).coerceIn(20f, 36f)
                val splitNormalTargetDp = (safeW * 0.23f).coerceIn(66f, 96f)
                val splitCompactTargetDp = (splitNormalTargetDp * 0.84f).coerceIn(56f, 82f)
                val giantNormalTargetDp = (safeW * 0.27f).coerceIn(80f, 118f)
                val giantCompactTargetDp = (giantNormalTargetDp * 0.84f).coerceIn(66f, 98f)
                val spotlightClockTargetDp = (safeW * 0.08f).coerceIn(24f, 34f)
                val splitAnalog = minOf(safeW * 0.46f, safeH * 0.26f).coerceIn(150f, 210f)
                val giantAnalog = minOf(safeW * 0.64f, safeH * 0.36f).coerceIn(190f, 270f)
                val pomodoroRing = minOf(safeW * 0.62f, safeH * 0.34f).coerceIn(190f, 260f)
                val spotlightArt = minOf(safeW * 0.52f, safeH * 0.28f).coerceIn(150f, 216f)

                return StandByLayoutMetrics(
                    horizontalPaddingDp = hPad,
                    verticalPaddingDp = vPad,
                    sectionSpacingDp = 16f,
                    splitClockNormalSp = splitNormalTargetDp / effectiveFontScale,
                    splitClockCompactSp = splitCompactTargetDp / effectiveFontScale,
                    giantClockNormalSp = giantNormalTargetDp / effectiveFontScale,
                    giantClockCompactSp = giantCompactTargetDp / effectiveFontScale,
                    spotlightClockSp = spotlightClockTargetDp / effectiveFontScale,
                    splitAnalogSizeDp = splitAnalog,
                    giantAnalogSizeDp = giantAnalog,
                    pomodoroRingSizeDp = pomodoroRing,
                    splitArtworkDp = (safeW * 0.18f).coerceIn(60f, 78f),
                    spotlightArtworkDp = spotlightArt,
                    splitPlayButtonDp = 54f,
                    spotlightPlayButtonDp = 60f,
                    musicCardPaddingHorizontalDp = 20f,
                    musicCardPaddingVerticalDp = 18f
                )
            }
        }
    }
}
