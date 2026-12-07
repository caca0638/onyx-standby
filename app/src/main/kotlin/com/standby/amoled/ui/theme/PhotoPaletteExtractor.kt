package com.standby.amoled.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class PhotoHarmony(
    val clockColor: Color,
    val accentColor: Color,
    val recommendedScrimBoost: Float
)

/**
 * Zero-dependency, pure JVM-testable adaptive palette extractor for photo wallpapers.
 * Computes an eye-comfort harmonic clock tint, matching silk accent color, and brightness-aware
 * vignette boost so typography floats crisply with Apple StandBy optical cohesion.
 */
object PhotoPaletteExtractor {

    private const val SAMPLE_EDGE_PX = 32
    private val WARM_IVORY = Color(0xFFFFF4E3)
    private val COOL_ICE = Color(0xFFEEF5FF)
    private val NEUTRAL_SILK = Color(0xFFF2F4F8)
    private val NEUTRAL_WARM_SAND = Color(0xFFE8D5B7)

    fun extractFromBitmap(bitmap: Bitmap): PhotoHarmony {
        val sample = if (bitmap.width > SAMPLE_EDGE_PX || bitmap.height > SAMPLE_EDGE_PX) {
            Bitmap.createScaledBitmap(bitmap, SAMPLE_EDGE_PX, SAMPLE_EDGE_PX, true)
        } else {
            bitmap
        }
        val pixels = IntArray(sample.width * sample.height)
        sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
        if (sample !== bitmap) {
            sample.recycle()
        }
        return extractFromPixels(pixels)
    }

    fun extractFromPixels(argbPixels: IntArray): PhotoHarmony {
        if (argbPixels.isEmpty()) {
            return PhotoHarmony(
                clockColor = NEUTRAL_SILK,
                accentColor = NEUTRAL_WARM_SAND,
                recommendedScrimBoost = 0f
            )
        }

        var lumaSum = 0.0
        var hueCosSum = 0.0
        var hueSinSum = 0.0
        var weightSum = 0.0

        for (argb in argbPixels) {
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f

            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            lumaSum += luma

            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val delta = max - min
            if (max < 0.08f || delta < 0.04f) continue

            val sat = delta / max
            if (sat < 0.14f) continue

            val rawHue = when (max) {
                r -> 60f * (((g - b) / delta) % 6f)
                g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }
            val hueDeg = ((rawHue % 360f) + 360f) % 360f
            val hueRad = Math.toRadians(hueDeg.toDouble())
            val weight = (sat * (0.35f + 0.65f * max)).toDouble()

            hueCosSum += cos(hueRad) * weight
            hueSinSum += sin(hueRad) * weight
            weightSum += weight
        }

        val avgLuma = (lumaSum / argbPixels.size).toFloat().coerceIn(0f, 1f)
        val scrimBoost = when {
            avgLuma <= 0.35f -> 0f
            avgLuma >= 0.72f -> 0.16f
            else -> ((avgLuma - 0.35f) / (0.72f - 0.35f)) * 0.16f
        }

        if (weightSum < 0.5) {
            return PhotoHarmony(
                clockColor = NEUTRAL_SILK,
                accentColor = NEUTRAL_WARM_SAND,
                recommendedScrimBoost = scrimBoost
            )
        }

        val avgHueDeg = ((Math.toDegrees(atan2(hueSinSum, hueCosSum)) % 360.0) + 360.0) % 360.0
        val hue = avgHueDeg.toFloat()
        val accent = AmoledColorSpectrum.colorFromHue(hue)
        val isWarmScene = hue <= 75f || hue >= 305f
        val baseWhite = if (isWarmScene) WARM_IVORY else COOL_ICE
        // Subtle 15% blend keeps numerals luminous (>= 0.90) while harmonizing with the scene
        val harmonicClock = lerp(baseWhite, accent, 0.15f)

        return PhotoHarmony(
            clockColor = harmonicClock,
            accentColor = accent,
            recommendedScrimBoost = scrimBoost
        )
    }
}
