package com.standby.amoled.classic.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.standby.amoled.classic.core.ClassicNightTint
import com.standby.amoled.classic.core.ClassicSettings
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin HSV spectrum math (JVM-testable without Android framework mocks).
 */
object ClassicColorSpectrum {
    fun colorFromHue(hueDegrees: Float): Int = hsvToArgb(hueDegrees, sat = 0.68f, value = 0.95f)

    fun darkBackgroundFromHue(hueDegrees: Float): Int = hsvToArgb(hueDegrees, sat = 0.45f, value = 0.09f)

    fun nightColorFromHue(hueDegrees: Float): Int = hsvToArgb(hueDegrees, sat = 0.72f, value = 0.78f)

    fun hsvToArgb(hueDegrees: Float, sat: Float, value: Float): Int {
        val h = ((hueDegrees % 360f) + 360f) % 360f
        val s = sat.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (rf, gf, bf) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun hueFromArgb(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxVal = max(r, max(g, b))
        val minVal = min(r, min(g, b))
        val delta = maxVal - minVal
        if (delta < 0.0001f) return 0f
        var h = when (maxVal) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        if (h < 0f) h += 360f
        return h.coerceIn(0f, 359.9f)
    }
}

data class ClassicPalette(
    val screenBg: Int,
    val cardBg: Int,
    val cardBorder: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val clockColor: Int,
    val accentColor: Int,
    val chargingColor: Int,
    val nightTintColor: Int?,
    val isNight: Boolean
) {
    companion object {
        const val PURE_BLACK = 0xFF000000.toInt()
        const val SURFACE_DARK = 0xFF08080A.toInt()
        const val SURFACE_CARD = 0xFF0D0D10.toInt()
        const val SURFACE_BORDER = 0xFF222228.toInt()
        const val TEXT_PRIMARY = 0xFFF4F5F8.toInt()
        const val TEXT_SECONDARY = 0xFF8C92A4.toInt()
        const val CHARGING_GREEN = 0xFF32D74B.toInt()

        fun from(
            settings: ClassicSettings,
            isNightEffective: Boolean = settings.nightMode,
            accentOverride: Int? = null,
            clockColorOverride: Int? = null,
            bgOverride: Int? = null,
            nightTintOverride: Int? = null,
            photoAccentOverride: Int? = null
        ): ClassicPalette {
            val baseAccent = accentOverride ?: photoAccentOverride ?: settings.resolvedAccentColorInt
            val baseClock = clockColorOverride ?: settings.resolvedClockTextColorInt
            val baseBg = bgOverride ?: settings.resolvedBackgroundColorInt
            if (!isNightEffective) {
                val cardFill = if (baseBg == PURE_BLACK) SURFACE_CARD else blendColors(baseBg, TEXT_PRIMARY, 0.055f)
                val borderCol = if (baseBg == PURE_BLACK) SURFACE_BORDER else blendColors(baseBg, TEXT_PRIMARY, 0.14f)
                return ClassicPalette(
                    screenBg = baseBg,
                    cardBg = cardFill,
                    cardBorder = borderCol,
                    primaryText = TEXT_PRIMARY,
                    secondaryText = TEXT_SECONDARY,
                    clockColor = baseClock,
                    accentColor = baseAccent,
                    chargingColor = CHARGING_GREEN,
                    nightTintColor = null,
                    isNight = false
                )
            }

            val resolvedNightTint = nightTintOverride ?: settings.resolvedNightTintColorInt
            if (resolvedNightTint == null) {
                return ClassicPalette(
                    screenBg = PURE_BLACK,
                    cardBg = 0xFF030305.toInt(),
                    cardBorder = scaleColor(SURFACE_BORDER, 0.56f),
                    primaryText = scaleColor(TEXT_PRIMARY, 0.72f),
                    secondaryText = scaleColor(TEXT_SECONDARY, 0.54f),
                    clockColor = scaleColor(baseClock, 0.76f),
                    accentColor = scaleColor(baseAccent, 0.78f),
                    chargingColor = scaleColor(CHARGING_GREEN, 0.72f),
                    nightTintColor = null,
                    isNight = true
                )
            }

            val dim = scaleColor(resolvedNightTint, 0.50f)
            val border = scaleColor(resolvedNightTint, 0.22f)
            val bgTint = blendColors(PURE_BLACK, resolvedNightTint, 0.035f)
            return ClassicPalette(
                screenBg = PURE_BLACK,
                cardBg = bgTint,
                cardBorder = border,
                primaryText = resolvedNightTint,
                secondaryText = dim,
                clockColor = resolvedNightTint,
                accentColor = resolvedNightTint,
                chargingColor = if (settings.nightTint == ClassicNightTint.EMBER_RED) dim else resolvedNightTint,
                nightTintColor = resolvedNightTint,
                isNight = true
            )
        }

        fun lerp(from: ClassicPalette, to: ClassicPalette, fraction: Float): ClassicPalette {
            val t = fraction.coerceIn(0f, 1f)
            return ClassicPalette(
                screenBg = blendColors(from.screenBg, to.screenBg, t),
                cardBg = blendColors(from.cardBg, to.cardBg, t),
                cardBorder = blendColors(from.cardBorder, to.cardBorder, t),
                primaryText = blendColors(from.primaryText, to.primaryText, t),
                secondaryText = blendColors(from.secondaryText, to.secondaryText, t),
                clockColor = blendColors(from.clockColor, to.clockColor, t),
                accentColor = blendColors(from.accentColor, to.accentColor, t),
                chargingColor = blendColors(from.chargingColor, to.chargingColor, t),
                nightTintColor = if (t < 0.5f) from.nightTintColor else to.nightTintColor,
                isNight = to.isNight
            )
        }

        fun buildNightMediaColorMatrix(nightTintColor: Int?, alphaScale: Float = 0.90f): FloatArray {
            if (nightTintColor == null) {
                return floatArrayOf(
                    0.76f, 0f, 0f, 0f, 0f,
                    0f, 0.76f, 0f, 0f, 0f,
                    0f, 0f, 0.76f, 0f, 0f,
                    0f, 0f, 0f, alphaScale, 0f
                )
            }
            val r = (((nightTintColor ushr 16) and 0xFF) / 255f).coerceAtLeast(0.08f)
            val g = (((nightTintColor ushr 8) and 0xFF) / 255f).coerceAtLeast(0.08f)
            val b = ((nightTintColor and 0xFF) / 255f).coerceAtLeast(0.08f)
            return floatArrayOf(
                r * 0.35f, r * 0.50f, r * 0.15f, 0f, 0f,
                g * 0.35f, g * 0.50f, g * 0.15f, 0f, 0f,
                b * 0.35f, b * 0.50f, b * 0.15f, 0f, 0f,
                0f, 0f, 0f, alphaScale, 0f
            )
        }

        fun scaleColor(color: Int, factor: Float): Int {
            val f = factor.coerceIn(0f, 1f)
            val a = (color ushr 24) and 0xFF
            val r = (((color ushr 16) and 0xFF) * f).roundToInt().coerceIn(0, 255)
            val g = (((color ushr 8) and 0xFF) * f).roundToInt().coerceIn(0, 255)
            val b = ((color and 0xFF) * f).roundToInt().coerceIn(0, 255)
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        fun withAlpha(color: Int, alphaFraction: Float): Int {
            val a = (255f * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
            return (a shl 24) or (color and 0x00FFFFFF)
        }

        fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
            val t = ratio.coerceIn(0f, 1f)
            val inv = 1f - t
            val a = ((((c1 ushr 24) and 0xFF) * inv) + (((c2 ushr 24) and 0xFF) * t)).roundToInt().coerceIn(0, 255)
            val r = ((((c1 ushr 16) and 0xFF) * inv) + (((c2 ushr 16) and 0xFF) * t)).roundToInt().coerceIn(0, 255)
            val g = ((((c1 ushr 8) and 0xFF) * inv) + (((c2 ushr 8) and 0xFF) * t)).roundToInt().coerceIn(0, 255)
            val b = (((c1 and 0xFF) * inv) + ((c2 and 0xFF) * t)).roundToInt().coerceIn(0, 255)
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
            (a.coerceIn(0, 255) shl 24) or
                (r.coerceIn(0, 255) shl 16) or
                (g.coerceIn(0, 255) shl 8) or
                b.coerceIn(0, 255)

        fun red(color: Int): Int = Color.red(color)
    }
}

class ClassicFonts(context: Context) {
    val displayHeavy: Typeface = loadOrFallback(context, "fonts/font_display_heavy.ttf", Typeface.DEFAULT_BOLD)
    val displayPoster: Typeface = loadOrFallback(context, "fonts/font_display_poster.ttf", Typeface.DEFAULT_BOLD)
    val displayThin: Typeface = loadOrFallback(context, "fonts/font_display_thin.ttf", Typeface.SANS_SERIF)

    private fun loadOrFallback(context: Context, path: String, fallback: Typeface): Typeface {
        return runCatching {
            Typeface.createFromAsset(context.applicationContext.assets, path)
        }.getOrDefault(fallback)
    }
}

object ClassicUi {
    fun roundedBox(
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0,
        radiusPx: Float = 0f
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokeWidthPx > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    fun circleBox(
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            if (strokeWidthPx > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    fun makeChipText(
        context: Context,
        text: String,
        textColor: Int,
        fillColor: Int,
        borderColor: Int,
        textSizeSp: Float = 12f,
        padH: Int,
        padV: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(textColor)
            textSize = textSizeSp
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
            setPadding(padH, padV, padH, padV)
            background = roundedBox(
                fillColor = fillColor,
                strokeColor = borderColor,
                strokeWidthPx = (1f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1),
                radiusPx = 999f * context.resources.displayMetrics.density
            )
        }
    }

    /** Custom AMOLED capsule switch (zero Android 4 Holo Switch dependency). */
    fun makeToggleRow(
        context: Context,
        title: String,
        subtitle: String?,
        checked: Boolean,
        accentColor: Int,
        titleColor: Int = ClassicPalette.TEXT_PRIMARY,
        subtitleColor: Int = ClassicPalette.TEXT_SECONDARY,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val density = context.resources.displayMetrics.density
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (7f * density).roundToInt(), 0, (7f * density).roundToInt())
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (12f * density).roundToInt()
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            setTextColor(titleColor)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        })
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(subtitleColor)
                textSize = 11f
            })
        }
        row.addView(textCol)

        val trackW = (46f * density).roundToInt()
        val trackH = (26f * density).roundToInt()
        val thumbSize = (20f * density).roundToInt()
        val thumbMargin = (3f * density).roundToInt()

        val track = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(trackW, trackH)
            background = roundedBox(
                fillColor = if (checked) accentColor else ClassicPalette.SURFACE_CARD,
                strokeColor = if (checked) accentColor else ClassicPalette.SURFACE_BORDER,
                strokeWidthPx = density.roundToInt().coerceAtLeast(1),
                radiusPx = trackH / 2f
            )
        }
        val thumb = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(thumbSize, thumbSize).apply {
                gravity = (if (checked) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
                setMargins(thumbMargin, 0, thumbMargin, 0)
            }
            background = circleBox(
                fillColor = if (checked) ClassicPalette.PURE_BLACK else ClassicPalette.TEXT_SECONDARY
            )
        }
        track.addView(thumb)
        row.addView(track)
        row.setOnClickListener { onToggle(!checked) }
        return row
    }
}
