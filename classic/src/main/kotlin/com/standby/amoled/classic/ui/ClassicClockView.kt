package com.standby.amoled.classic.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.core.ClassicClockStyle
import com.standby.amoled.classic.core.ClassicLanguage
import com.standby.amoled.classic.core.ClassicStringsProvider
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-friendly pure Canvas clock view rendering all 8 Onyx StandBy faces
 * down to Android 4.4 (API 19) with minimal allocations inside [onDraw].
 */
class ClassicClockView(
    context: Context,
    private val fonts: ClassicFonts
) : View(context) {

    var style: ClassicClockStyle = ClassicClockStyle.BOLD_DIGITAL
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var palette: ClassicPalette = ClassicPalette(
        screenBg = ClassicPalette.PURE_BLACK,
        cardBg = ClassicPalette.SURFACE_CARD,
        cardBorder = ClassicPalette.SURFACE_BORDER,
        primaryText = ClassicPalette.TEXT_PRIMARY,
        secondaryText = ClassicPalette.TEXT_SECONDARY,
        clockColor = ClassicPalette.TEXT_PRIMARY,
        accentColor = 0xFFF5B041.toInt(),
        chargingColor = ClassicPalette.CHARGING_GREEN,
        nightTintColor = null,
        isNight = false
    )
        set(value) {
            field = value
            cachedShaderColor = Int.MIN_VALUE
            invalidate()
        }

    var use24Hour: Boolean = true
    var showSeconds: Boolean = false
    var showDate: Boolean = true
    var centered: Boolean = true
    var isCompact: Boolean = false
    var language: ClassicLanguage = ClassicLanguage.EN

    private var epochMs: Long = System.currentTimeMillis()
    private val cal = Calendar.getInstance()

    private val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rectF = RectF()
    private val segPath = Path()

    private var cachedShader: LinearGradient? = null
    private var cachedShaderColor: Int = Int.MIN_VALUE
    private var cachedShaderTop: Float = 0f
    private var cachedShaderBottom: Float = 0f

    fun updateTime(newEpochMs: Long) {
        epochMs = newEpochMs
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 8f || h <= 8f) return

        cal.timeInMillis = epochMs
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)

        val strings = ClassicStringsProvider.forLanguage(language)
        val displayHour = if (use24Hour) {
            hour24
        } else {
            when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
        }
        val amPm = if (!use24Hour) {
            if (hour24 >= 12) strings.pmLabel else strings.amLabel
        } else {
            ""
        }

        val timeText = buildString {
            append(if (use24Hour) ClassicClockMath.formatTwoDigits(displayHour) else displayHour.toString())
            append(':')
            append(ClassicClockMath.formatTwoDigits(minute))
            if (showSeconds) {
                append(':')
                append(ClassicClockMath.formatTwoDigits(second))
            }
        }

        when (style) {
            ClassicClockStyle.BOLD_DIGITAL -> drawDigitalText(
                canvas = canvas,
                w = w,
                h = h,
                timeText = timeText,
                amPm = amPm,
                typeface = fonts.displayHeavy,
                sizeRatio = if (isCompact) 0.58f else 0.66f,
                dateStr = if (showDate) ClassicStringsProvider.formatFullDate(epochMs, language) else null,
                useVerticalDepthGradient = !palette.isNight,
                hollowStroke = false
            )

            ClassicClockStyle.RETRO_FLIP -> drawFlipClock(
                canvas = canvas,
                w = w,
                h = h,
                hourText = if (use24Hour) ClassicClockMath.formatTwoDigits(displayHour) else displayHour.toString().padStart(2, ' '),
                minText = ClassicClockMath.formatTwoDigits(minute),
                secText = if (showSeconds) ClassicClockMath.formatTwoDigits(second) else null,
                amPm = amPm,
                dateStr = if (showDate) ClassicStringsProvider.formatFullDate(epochMs, language) else null
            )

            ClassicClockStyle.ULTRA_MINIMAL -> drawDigitalText(
                canvas = canvas,
                w = w,
                h = h,
                timeText = timeText,
                amPm = amPm,
                typeface = fonts.displayThin,
                sizeRatio = if (isCompact) 0.55f else 0.64f,
                dateStr = if (showDate) ClassicStringsProvider.formatFullDate(epochMs, language) else null,
                useVerticalDepthGradient = false,
                hollowStroke = false
            )

            ClassicClockStyle.HOLLOW_OUTLINE -> drawDigitalText(
                canvas = canvas,
                w = w,
                h = h,
                timeText = timeText,
                amPm = amPm,
                typeface = fonts.displayHeavy,
                sizeRatio = if (isCompact) 0.58f else 0.66f,
                dateStr = if (showDate) ClassicStringsProvider.formatFullDate(epochMs, language) else null,
                useVerticalDepthGradient = false,
                hollowStroke = true
            )

            ClassicClockStyle.ANALOG -> drawAnalogClock(
                canvas = canvas,
                w = w,
                h = h,
                hour24 = hour24,
                minute = minute,
                second = second,
                dayOfMonth = dayOfMonth
            )

            ClassicClockStyle.ORBITAL -> drawOrbitalClock(
                canvas = canvas,
                w = w,
                h = h,
                hour24 = hour24,
                minute = minute,
                second = second,
                timeText = "${if (use24Hour) ClassicClockMath.formatTwoDigits(displayHour) else displayHour}:${ClassicClockMath.formatTwoDigits(minute)}",
                amPm = amPm,
                dateStr = if (showDate) ClassicStringsProvider.formatCompactDate(epochMs, language) else null
            )

            ClassicClockStyle.DOT_MATRIX -> drawDotMatrixClock(
                canvas = canvas,
                w = w,
                h = h,
                hTens = displayHour / 10,
                hOnes = displayHour % 10,
                mTens = minute / 10,
                mOnes = minute % 10,
                amPm = amPm,
                dateStr = if (showDate) ClassicStringsProvider.formatFullDate(epochMs, language) else null
            )

            ClassicClockStyle.SEVEN_SEGMENT -> drawSevenSegmentClock(
                canvas = canvas,
                w = w,
                h = h,
                hTens = displayHour / 10,
                hOnes = displayHour % 10,
                mTens = minute / 10,
                mOnes = minute % 10,
                amPm = amPm,
                dateStr = if (showDate) ClassicStringsProvider.formatFullDate(epochMs, language) else null
            )
        }
    }

    private fun drawDigitalText(
        canvas: Canvas,
        w: Float,
        h: Float,
        timeText: String,
        amPm: String,
        typeface: Typeface,
        sizeRatio: Float,
        dateStr: String?,
        useVerticalDepthGradient: Boolean,
        hollowStroke: Boolean
    ) {
        val density = resources.displayMetrics.density
        mainPaint.typeface = typeface
        mainPaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT

        var textPx = (minOf(h * sizeRatio, w * 0.48f)).coerceIn(36f * density, 196f * density)
        mainPaint.textSize = textPx
        val maxWidth = w * (if (amPm.isNotEmpty()) 0.84f else 0.94f)
        val measured = mainPaint.measureText(timeText).coerceAtLeast(1f)
        if (measured > maxWidth) {
            textPx *= (maxWidth / measured)
            mainPaint.textSize = textPx
        }

        val fm = mainPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val centerY = if (dateStr != null) h * 0.43f else h * 0.50f
        val baseline = centerY - (fm.ascent + fm.descent) / 2f
        val anchorX = if (centered) w / 2f else w * 0.02f

        if (hollowStroke) {
            mainPaint.shader = null
            mainPaint.style = Paint.Style.STROKE
            mainPaint.strokeJoin = Paint.Join.ROUND
            mainPaint.strokeWidth = (textPx * 0.032f).coerceIn(1.8f * density, 4.5f * density)
            mainPaint.color = palette.clockColor
            canvas.drawText(timeText, anchorX, baseline, mainPaint)
            mainPaint.style = Paint.Style.FILL
        } else {
            mainPaint.style = Paint.Style.FILL
            mainPaint.color = palette.clockColor
            if (useVerticalDepthGradient) {
                val top = baseline + fm.ascent
                val bot = baseline + fm.descent
                if (cachedShader == null ||
                    cachedShaderColor != palette.clockColor ||
                    cachedShaderTop != top ||
                    cachedShaderBottom != bot
                ) {
                    cachedShaderColor = palette.clockColor
                    cachedShaderTop = top
                    cachedShaderBottom = bot
                    val botColor = ClassicPalette.scaleColor(palette.clockColor, 0.74f)
                    cachedShader = LinearGradient(0f, top, 0f, bot, palette.clockColor, botColor, Shader.TileMode.CLAMP)
                }
                mainPaint.shader = cachedShader
            } else {
                mainPaint.shader = null
            }
            canvas.drawText(timeText, anchorX, baseline, mainPaint)
            mainPaint.shader = null
        }

        if (amPm.isNotEmpty()) {
            subPaint.typeface = Typeface.DEFAULT_BOLD
            subPaint.color = palette.accentColor
            subPaint.textSize = (textPx * 0.16f).coerceIn(11f * density, 22f * density)
            subPaint.textAlign = Paint.Align.LEFT
            val timeRight = if (centered) anchorX + mainPaint.measureText(timeText) / 2f else anchorX + mainPaint.measureText(timeText)
            canvas.drawText(amPm, timeRight + 6f * density, baseline - textH * 0.48f, subPaint)
        }

        if (dateStr != null) {
            subPaint.typeface = Typeface.DEFAULT
            subPaint.color = palette.secondaryText
            subPaint.textSize = (textPx * 0.16f).coerceIn(12.5f * density, 20f * density)
            subPaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
            val dateGap = maxOf(22f * density, textPx * 0.24f)
            canvas.drawText(dateStr.uppercase(ClassicStringsProvider.localeFor(language)), anchorX, baseline + dateGap, subPaint)
        }
    }

    private fun drawOrbitalClock(
        canvas: Canvas,
        w: Float,
        h: Float,
        hour24: Int,
        minute: Int,
        second: Int,
        timeText: String,
        amPm: String,
        dateStr: String?
    ) {
        val density = resources.displayMetrics.density
        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) * 0.44f
        val angles = ClassicClockMath.orbitalAngles(hour24, minute, second, use24Hour, showSeconds)

        // Outer minute orbit track + arc + planet node
        val outerStroke = (radius * 0.055f).coerceIn(4f * density, 9f * density)
        val outerR = radius * 0.90f
        rectF.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        shapePaint.style = Paint.Style.STROKE
        shapePaint.strokeCap = Paint.Cap.ROUND
        shapePaint.strokeWidth = outerStroke
        shapePaint.color = ClassicPalette.withAlpha(palette.cardBorder, 0.72f)
        canvas.drawCircle(cx, cy, outerR, shapePaint)

        shapePaint.color = palette.accentColor
        canvas.drawArc(rectF, -90f, angles.minuteSweepDeg.coerceAtLeast(3f), false, shapePaint)

        // Inner hour orbit track + arc
        val innerR = radius * 0.70f
        val innerStroke = (radius * 0.048f).coerceIn(3.5f * density, 7.5f * density)
        rectF.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        shapePaint.strokeWidth = innerStroke
        shapePaint.color = ClassicPalette.withAlpha(palette.cardBorder, 0.65f)
        canvas.drawCircle(cx, cy, innerR, shapePaint)

        shapePaint.color = palette.clockColor
        canvas.drawArc(rectF, -90f, angles.hourSweepDeg.coerceAtLeast(3f), false, shapePaint)

        // Constellation ticks at 12, 3, 6, 9
        shapePaint.style = Paint.Style.FILL
        for (q in 0 until 12) {
            val idx = q * 5
            val tx = cx + ClassicClockMath.ANALOG_TICK_COS[idx] * (radius * 0.99f)
            val ty = cy + ClassicClockMath.ANALOG_TICK_SIN[idx] * (radius * 0.99f)
            shapePaint.color = if (q % 3 == 0) palette.primaryText else ClassicPalette.withAlpha(palette.secondaryText, 0.45f)
            canvas.drawCircle(tx, ty, (if (q % 3 == 0) 2.4f else 1.4f) * density, shapePaint)
        }

        // Planet nodes at arc tips
        val minRad = Math.toRadians((angles.minuteSweepDeg - 90f).toDouble())
        val hrRad = Math.toRadians((angles.hourSweepDeg - 90f).toDouble())
        shapePaint.color = palette.accentColor
        canvas.drawCircle(
            cx + (cos(minRad) * outerR).toFloat(),
            cy + (sin(minRad) * outerR).toFloat(),
            outerStroke * 0.85f,
            shapePaint
        )
        shapePaint.color = palette.clockColor
        canvas.drawCircle(
            cx + (cos(hrRad) * innerR).toFloat(),
            cy + (sin(hrRad) * innerR).toFloat(),
            innerStroke * 0.85f,
            shapePaint
        )

        if (angles.secondAngleDeg != null) {
            val secRad = Math.toRadians((angles.secondAngleDeg - 90f).toDouble())
            shapePaint.color = ClassicPalette.withAlpha(palette.accentColor, 0.85f)
            canvas.drawCircle(
                cx + (cos(secRad) * (radius * 0.53f)).toFloat(),
                cy + (sin(secRad) * (radius * 0.53f)).toFloat(),
                2.8f * density,
                shapePaint
            )
        }

        // Center digital readout
        mainPaint.shader = null
        mainPaint.style = Paint.Style.FILL
        mainPaint.typeface = fonts.displayHeavy
        mainPaint.color = palette.clockColor
        mainPaint.textAlign = Paint.Align.CENTER
        mainPaint.textSize = (radius * 0.34f).coerceIn(22f * density, 44f * density)
        val fm = mainPaint.fontMetrics
        val textCenterY = if (dateStr != null) cy - radius * 0.05f else cy
        val baseline = textCenterY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(timeText, cx, baseline, mainPaint)

        if (dateStr != null) {
            subPaint.typeface = Typeface.DEFAULT_BOLD
            subPaint.color = palette.secondaryText
            subPaint.textAlign = Paint.Align.CENTER
            subPaint.textSize = (radius * 0.13f).coerceIn(10f * density, 14f * density)
            val label = if (amPm.isNotEmpty()) "$dateStr • $amPm" else dateStr
            canvas.drawText(label.uppercase(ClassicStringsProvider.localeFor(language)), cx, baseline + 18f * density, subPaint)
        }
    }

    private fun drawFlipClock(
        canvas: Canvas,
        w: Float,
        h: Float,
        hourText: String,
        minText: String,
        secText: String?,
        amPm: String,
        dateStr: String?
    ) {
        val density = resources.displayMetrics.density
        val cardCount = if (secText != null) 3 else 2
        val gap = 10f * density
        val maxGroupW = w * 0.94f
        val maxCardH = h * (if (dateStr != null) 0.68f else 0.80f)
        val cardW = minOf((maxGroupW - gap * (cardCount - 1)) / cardCount, maxCardH * 0.96f)
        val cardH = minOf(maxCardH, cardW * 1.12f)
        val totalW = cardW * cardCount + gap * (cardCount - 1)
        val startX = if (centered) (w - totalW) / 2f else w * 0.02f
        val startY = (if (dateStr != null) h * 0.44f else h * 0.50f) - cardH / 2f
        val radius = (cardW * 0.14f).coerceIn(10f * density, 22f * density)

        val labels = if (secText != null) listOf(hourText, minText, secText) else listOf(hourText, minText)
        mainPaint.shader = null
        mainPaint.style = Paint.Style.FILL
        mainPaint.typeface = fonts.displayPoster
        mainPaint.textAlign = Paint.Align.CENTER
        mainPaint.textSize = cardH * 0.74f
        val fm = mainPaint.fontMetrics

        labels.forEachIndexed { idx, txt ->
            val left = startX + idx * (cardW + gap)
            rectF.set(left, startY, left + cardW, startY + cardH)
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = palette.cardBg
            canvas.drawRoundRect(rectF, radius, radius, shapePaint)

            shapePaint.style = Paint.Style.STROKE
            shapePaint.strokeWidth = 1.2f * density
            shapePaint.color = palette.cardBorder
            canvas.drawRoundRect(rectF, radius, radius, shapePaint)

            mainPaint.color = if (idx == 2) palette.accentColor else palette.clockColor
            val baseline = startY + cardH / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(txt, left + cardW / 2f, baseline, mainPaint)

            shapePaint.style = Paint.Style.STROKE
            shapePaint.strokeWidth = 2.2f * density
            shapePaint.color = ClassicPalette.PURE_BLACK
            canvas.drawLine(left + 2f * density, startY + cardH / 2f, left + cardW - 2f * density, startY + cardH / 2f, shapePaint)
        }

        if (amPm.isNotEmpty()) {
            subPaint.typeface = Typeface.DEFAULT_BOLD
            subPaint.color = palette.accentColor
            subPaint.textSize = 12f * density
            subPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(amPm, startX + 8f * density, startY + 18f * density, subPaint)
        }

        if (dateStr != null) {
            subPaint.typeface = Typeface.DEFAULT
            subPaint.color = palette.secondaryText
            subPaint.textSize = (cardH * 0.14f).coerceIn(12f * density, 18f * density)
            subPaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
            val anchorX = if (centered) w / 2f else startX
            canvas.drawText(dateStr, anchorX, startY + cardH + 22f * density, subPaint)
        }
    }

    private fun drawAnalogClock(
        canvas: Canvas,
        w: Float,
        h: Float,
        hour24: Int,
        minute: Int,
        second: Int,
        dayOfMonth: Int
    ) {
        val density = resources.displayMetrics.density
        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) * 0.44f

        shapePaint.style = Paint.Style.STROKE
        shapePaint.strokeWidth = 1.5f * density
        shapePaint.color = palette.cardBorder
        canvas.drawCircle(cx, cy, radius, shapePaint)

        for (i in 0 until 60) {
            val isHour = i % 5 == 0
            val innerR = radius * (if (isHour) 0.84f else 0.90f)
            val outerR = radius * 0.95f
            val cosV = ClassicClockMath.ANALOG_TICK_COS[i]
            val sinV = ClassicClockMath.ANALOG_TICK_SIN[i]
            shapePaint.strokeWidth = (if (isHour) 2.2f else 1f) * density
            shapePaint.color = if (isHour) palette.primaryText else ClassicPalette.withAlpha(palette.secondaryText, 0.5f)
            canvas.drawLine(cx + cosV * innerR, cy + sinV * innerR, cx + cosV * outerR, cy + sinV * outerR, shapePaint)
        }

        subPaint.typeface = Typeface.DEFAULT_BOLD
        subPaint.color = ClassicPalette.withAlpha(palette.primaryText, 0.86f)
        subPaint.textSize = (radius * 0.15f).coerceIn(11f * density, 22f * density)
        subPaint.textAlign = Paint.Align.CENTER
        val numFm = subPaint.fontMetrics
        val numR = radius * 0.69f
        for (hr in 1..12) {
            val idx = (hr % 12) * 5
            val nx = cx + ClassicClockMath.ANALOG_TICK_COS[idx] * numR
            val ny = cy + ClassicClockMath.ANALOG_TICK_SIN[idx] * numR - (numFm.ascent + numFm.descent) / 2f
            canvas.drawText(hr.toString(), nx, ny, subPaint)
        }

        if (showDate) {
            val boxW = radius * 0.24f
            val boxH = radius * 0.18f
            val bx = cx + radius * 0.34f - boxW / 2f
            val by = cy - boxH / 2f
            rectF.set(bx, by, bx + boxW, by + boxH)
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = palette.cardBg
            canvas.drawRoundRect(rectF, 4f * density, 4f * density, shapePaint)
            shapePaint.style = Paint.Style.STROKE
            shapePaint.strokeWidth = 1f * density
            shapePaint.color = palette.accentColor
            canvas.drawRoundRect(rectF, 4f * density, 4f * density, shapePaint)

            subPaint.color = palette.accentColor
            subPaint.textSize = boxH * 0.68f
            val dfm = subPaint.fontMetrics
            canvas.drawText(dayOfMonth.toString(), bx + boxW / 2f, cy - (dfm.ascent + dfm.descent) / 2f, subPaint)
        }

        val hourAngleRad = Math.toRadians(((hour24 % 12) + minute / 60.0) * 30.0 - 90.0)
        val minAngleRad = Math.toRadians((minute + (if (showSeconds) second / 60.0 else 0.0)) * 6.0 - 90.0)

        shapePaint.style = Paint.Style.STROKE
        shapePaint.strokeCap = Paint.Cap.ROUND
        shapePaint.color = palette.clockColor
        shapePaint.strokeWidth = (radius * 0.055f).coerceAtLeast(3.5f * density)
        canvas.drawLine(cx, cy, cx + (cos(hourAngleRad) * radius * 0.50).toFloat(), cy + (sin(hourAngleRad) * radius * 0.50).toFloat(), shapePaint)

        shapePaint.strokeWidth = (radius * 0.038f).coerceAtLeast(2.5f * density)
        canvas.drawLine(cx, cy, cx + (cos(minAngleRad) * radius * 0.76).toFloat(), cy + (sin(minAngleRad) * radius * 0.76).toFloat(), shapePaint)

        if (showSeconds) {
            val secAngleRad = Math.toRadians(second * 6.0 - 90.0)
            shapePaint.color = palette.accentColor
            shapePaint.strokeWidth = 1.8f * density
            canvas.drawLine(
                cx - (cos(secAngleRad) * radius * 0.14).toFloat(),
                cy - (sin(secAngleRad) * radius * 0.14).toFloat(),
                cx + (cos(secAngleRad) * radius * 0.84).toFloat(),
                cy + (sin(secAngleRad) * radius * 0.84).toFloat(),
                shapePaint
            )
        }

        shapePaint.style = Paint.Style.FILL
        shapePaint.color = palette.accentColor
        canvas.drawCircle(cx, cy, (radius * 0.045f).coerceAtLeast(4f * density), shapePaint)
    }

    private fun drawDotMatrixClock(
        canvas: Canvas,
        w: Float,
        h: Float,
        hTens: Int,
        hOnes: Int,
        mTens: Int,
        mOnes: Int,
        amPm: String,
        dateStr: String?
    ) {
        val density = resources.displayMetrics.density
        val digits = intArrayOf(hTens, hOnes, mTens, mOnes)
        val c0 = ClassicClockMath.dotMatrixColsForDigit(digits[0])
        val c1 = ClassicClockMath.dotMatrixColsForDigit(digits[1])
        val c2 = ClassicClockMath.dotMatrixColsForDigit(digits[2])
        val c3 = ClassicClockMath.dotMatrixColsForDigit(digits[3])
        val totalCols = c0 + c1 + c2 + c3 + 7f
        val maxDrawW = w * 0.94f
        val maxDrawH = h * (if (dateStr != null) 0.62f else 0.76f)
        val pitch = minOf(maxDrawW / totalCols, maxDrawH / 7f)
        val dotRadius = pitch * 0.37f
        val totalW = totalCols * pitch
        val totalH = 7f * pitch
        val originX = if (centered) (w - totalW) / 2f else w * 0.02f
        val originY = (if (dateStr != null) h * 0.44f else h * 0.50f) - totalH / 2f

        shapePaint.style = Paint.Style.FILL
        shapePaint.color = palette.clockColor
        var cursorX = originX

        for (idx in 0..3) {
            val d = digits[idx]
            val cols = ClassicClockMath.dotMatrixColsForDigit(d)
            val rows = ClassicClockMath.dotMatrixGridForDigit(d)
            for (r in 0 until 7) {
                val bits = rows[r]
                for (c in 0 until cols) {
                    if ((bits and (1 shl (cols - 1 - c))) != 0) {
                        canvas.drawCircle(cursorX + (c + 0.5f) * pitch, originY + (r + 0.5f) * pitch, dotRadius, shapePaint)
                    }
                }
            }
            cursorX += cols * pitch
            if (idx == 0 || idx == 2) {
                cursorX += 1.2f * pitch
            } else if (idx == 1) {
                cursorX += 1.3f * pitch
                shapePaint.color = palette.accentColor
                canvas.drawCircle(cursorX + 0.5f * pitch, originY + 2.5f * pitch, dotRadius, shapePaint)
                canvas.drawCircle(cursorX + 0.5f * pitch, originY + 4.5f * pitch, dotRadius, shapePaint)
                shapePaint.color = palette.clockColor
                cursorX += 2.3f * pitch
            }
        }

        if (amPm.isNotEmpty()) {
            subPaint.typeface = Typeface.DEFAULT_BOLD
            subPaint.color = palette.accentColor
            subPaint.textSize = 12f * density
            subPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(amPm, originX + totalW + 6f * density, originY + 14f * density, subPaint)
        }

        if (dateStr != null) {
            subPaint.typeface = Typeface.DEFAULT
            subPaint.color = palette.secondaryText
            subPaint.textSize = (totalH * 0.16f).coerceIn(12f * density, 18f * density)
            subPaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
            val anchorX = if (centered) w / 2f else originX
            canvas.drawText(dateStr, anchorX, originY + totalH + 24f * density, subPaint)
        }
    }

    private fun drawSevenSegmentClock(
        canvas: Canvas,
        w: Float,
        h: Float,
        hTens: Int,
        hOnes: Int,
        mTens: Int,
        mOnes: Int,
        amPm: String,
        dateStr: String?
    ) {
        val density = resources.displayMetrics.density
        val maxW = w * 0.94f
        val maxH = h * (if (dateStr != null) 0.62f else 0.76f)
        val digitAspect = 0.56f
        val segH = minOf(maxH, maxW / (4f * digitAspect + 0.95f))
        val segW = segH * digitAspect
        val gap = segW * 0.20f
        val colonW = segW * 0.34f
        val totalW = segW * 4f + gap * 2f + colonW
        val startX = if (centered) (w - totalW) / 2f else w * 0.02f
        val startY = (if (dateStr != null) h * 0.44f else h * 0.50f) - segH / 2f
        val t = (segW * 0.15f).coerceAtLeast(3f * density)

        val digits = intArrayOf(hTens, hOnes, mTens, mOnes)
        val offsetsX = floatArrayOf(
            startX,
            startX + segW + gap,
            startX + segW * 2f + gap + colonW,
            startX + segW * 3f + gap * 2f + colonW
        )
        val offColor = ClassicPalette.withAlpha(palette.cardBorder, 0.38f)

        for (i in 0..3) {
            drawSevenSegDigit(canvas, offsetsX[i], startY, segW, segH, t, ClassicClockMath.sevenSegmentMaskForDigit(digits[i]), offColor)
        }

        val colonCx = startX + segW * 2f + gap + colonW / 2f
        shapePaint.style = Paint.Style.FILL
        shapePaint.color = palette.accentColor
        canvas.drawCircle(colonCx, startY + segH * 0.34f, t * 0.55f, shapePaint)
        canvas.drawCircle(colonCx, startY + segH * 0.66f, t * 0.55f, shapePaint)

        if (amPm.isNotEmpty()) {
            subPaint.typeface = Typeface.DEFAULT_BOLD
            subPaint.color = palette.accentColor
            subPaint.textSize = 12f * density
            subPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(amPm, startX + totalW + 4f * density, startY + 14f * density, subPaint)
        }

        if (dateStr != null) {
            subPaint.typeface = Typeface.DEFAULT
            subPaint.color = palette.secondaryText
            subPaint.textSize = (segH * 0.15f).coerceIn(12f * density, 18f * density)
            subPaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
            val anchorX = if (centered) w / 2f else startX
            canvas.drawText(dateStr, anchorX, startY + segH + 24f * density, subPaint)
        }
    }

    private fun drawSevenSegDigit(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        t: Float,
        mask: Int,
        offColor: Int
    ) {
        val midY = y + h / 2f
        val halfT = t / 2f
        val pad = t * 0.25f

        fun drawHoriz(cx1: Float, cx2: Float, cy: Float, on: Boolean) {
            segPath.reset()
            segPath.moveTo(cx1 + pad, cy)
            segPath.lineTo(cx1 + pad + halfT, cy - halfT)
            segPath.lineTo(cx2 - pad - halfT, cy - halfT)
            segPath.lineTo(cx2 - pad, cy)
            segPath.lineTo(cx2 - pad - halfT, cy + halfT)
            segPath.lineTo(cx1 + pad + halfT, cy + halfT)
            segPath.close()
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = if (on) palette.clockColor else offColor
            canvas.drawPath(segPath, shapePaint)
        }

        fun drawVert(vx: Float, vy1: Float, vy2: Float, on: Boolean) {
            segPath.reset()
            segPath.moveTo(vx, vy1 + pad)
            segPath.lineTo(vx + halfT, vy1 + pad + halfT)
            segPath.lineTo(vx + halfT, vy2 - pad - halfT)
            segPath.lineTo(vx, vy2 - pad)
            segPath.lineTo(vx - halfT, vy2 - pad - halfT)
            segPath.lineTo(vx - halfT, vy1 + pad + halfT)
            segPath.close()
            shapePaint.style = Paint.Style.FILL
            shapePaint.color = if (on) palette.clockColor else offColor
            canvas.drawPath(segPath, shapePaint)
        }

        val leftX = x + halfT
        val rightX = x + w - halfT
        val topY = y + halfT
        val botY = y + h - halfT

        drawHoriz(leftX, rightX, topY, (mask and ClassicClockMath.SEG_A) != 0)
        drawVert(rightX, topY, midY, (mask and ClassicClockMath.SEG_B) != 0)
        drawVert(rightX, midY, botY, (mask and ClassicClockMath.SEG_C) != 0)
        drawHoriz(leftX, rightX, botY, (mask and ClassicClockMath.SEG_D) != 0)
        drawVert(leftX, midY, botY, (mask and ClassicClockMath.SEG_E) != 0)
        drawVert(leftX, topY, midY, (mask and ClassicClockMath.SEG_F) != 0)
        drawHoriz(leftX, rightX, midY, (mask and ClassicClockMath.SEG_G) != 0)
    }
}
