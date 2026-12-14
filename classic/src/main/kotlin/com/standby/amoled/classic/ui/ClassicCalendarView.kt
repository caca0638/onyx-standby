package com.standby.amoled.classic.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.standby.amoled.classic.core.ClassicCalendarGrid
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.core.ClassicLanguage
import com.standby.amoled.classic.core.ClassicStringsProvider
import kotlin.math.abs

/**
 * Calm AMOLED Minimal Monthly Calendar card drawn directly on Canvas.
 * Includes optional footer shortcut to enable music/notification access when inactive.
 */
class ClassicCalendarView(
    context: Context,
    private val onEnableMusicClick: () -> Unit
) : View(context) {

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
            invalidate()
        }

    var language: ClassicLanguage = ClassicLanguage.EN
        set(value) {
            field = value
            rebuildGridIfNeeded(force = true)
            invalidate()
        }

    var hasMediaPermission: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var epochMs: Long = System.currentTimeMillis()
    private var cachedGrid: ClassicCalendarGrid? = null
    private var lastGridKey: String = ""

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val cardRect = RectF()
    private var linkRect = RectF()
    private var downX = 0f
    private var downY = 0f

    init {
        rebuildGridIfNeeded(force = true)
    }

    fun updateTime(newEpochMs: Long) {
        epochMs = newEpochMs
        rebuildGridIfNeeded(force = false)
        invalidate()
    }

    private fun rebuildGridIfNeeded(force: Boolean) {
        val sundayFirst = ClassicStringsProvider.forLanguage(language).calendarSundayFirst
        val dayKey = "${epochMs / 86_400_000L}_$sundayFirst"
        if (force || cachedGrid == null || dayKey != lastGridKey) {
            lastGridKey = dayKey
            cachedGrid = ClassicCalendarGrid::class.java.let {
                ClassicClockMath.buildCalendarGrid(epochMs, sundayFirst)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (hasMediaPermission) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                if (linkRect.contains(event.x, event.y)) {
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                val dx = abs(event.x - downX)
                val dy = abs(event.y - downY)
                if (dx < 24f && dy < 24f && linkRect.contains(event.x, event.y)) {
                    onEnableMusicClick()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 20f || h <= 20f) return

        val density = resources.displayMetrics.density
        val strings = ClassicStringsProvider.forLanguage(language)
        val grid = cachedGrid ?: return

        val radius = 22f * density
        cardRect.set(1f * density, 1f * density, w - 1f * density, h - 1f * density)

        bgPaint.style = Paint.Style.FILL
        bgPaint.color = palette.cardBg
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint)

        bgPaint.style = Paint.Style.STROKE
        bgPaint.strokeWidth = 1f * density
        bgPaint.color = palette.cardBorder
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint)

        val padH = (w * 0.085f).coerceIn(14f * density, 24f * density)
        val padV = (h * 0.085f).coerceIn(12f * density, 20f * density)
        val innerW = (w - padH * 2f).coerceAtLeast(40f)
        val colW = innerW / 7f

        // Header: Month Year + tiny CALENDAR tag
        val monthStr = ClassicStringsProvider.formatMonthYear(epochMs, language)
            .uppercase(strings.locale)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.color = palette.primaryText
        textPaint.textSize = (h * 0.072f).coerceIn(12f * density, 16f * density)
        textPaint.textAlign = Paint.Align.LEFT
        val headerY = padV + textPaint.textSize
        canvas.drawText(monthStr, padH, headerY, textPaint)

        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.color = palette.accentColor
        textPaint.textSize = (h * 0.048f).coerceIn(9f * density, 11f * density)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(strings.calendarTitleHint, w - padH, headerY, textPaint)

        val footerH = if (!hasMediaPermission) 24f * density else 6f * density
        val weekdayTop = headerY + 14f * density
        val gridBottom = h - padV - footerH
        val availableGridH = (gridBottom - weekdayTop).coerceAtLeast(60f)

        // Weekday header row
        val weekdays = ClassicStringsProvider.weekdayLabels(language, strings.calendarSundayFirst)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.color = palette.secondaryText
        textPaint.textSize = (availableGridH * 0.082f).coerceIn(10f * density, 12.5f * density)
        textPaint.textAlign = Paint.Align.CENTER
        val wdBaseline = weekdayTop + textPaint.textSize * 0.8f
        for (c in 0 until 7) {
            canvas.drawText(weekdays[c], padH + colW * (c + 0.5f), wdBaseline, textPaint)
        }

        val weeksTop = weekdayTop + 18f * density
        val weeksCount = grid.weeks.size.coerceAtLeast(5)
        val rowH = ((gridBottom - weeksTop) / weeksCount.toFloat()).coerceAtLeast(12f)
        val cellRadius = minOf(colW, rowH) * 0.39f

        textPaint.textSize = (minOf(colW, rowH) * 0.44f).coerceIn(10f * density, 14.5f * density)
        val fm = textPaint.fontMetrics

        for (r in 0 until weeksCount) {
            val row = grid.weeks[r]
            val cy = weeksTop + rowH * (r + 0.5f)
            for (c in 0 until 7) {
                val day = row[c] ?: continue
                val cx = padH + colW * (c + 0.5f)
                val isToday = day == grid.todayDayOfMonth
                if (isToday) {
                    bgPaint.style = Paint.Style.FILL
                    bgPaint.color = palette.accentColor
                    canvas.drawCircle(cx, cy, cellRadius, bgPaint)
                    textPaint.typeface = Typeface.DEFAULT_BOLD
                    textPaint.color = ClassicPalette.PURE_BLACK
                } else {
                    textPaint.typeface = Typeface.DEFAULT
                    textPaint.color = palette.primaryText
                }
                canvas.drawText(day.toString(), cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
            }
        }

        if (!hasMediaPermission) {
            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.color = palette.accentColor
            textPaint.textSize = 11f * density
            textPaint.textAlign = Paint.Align.RIGHT
            val linkY = h - padV * 0.65f
            canvas.drawText(strings.enableMusicLink, w - padH, linkY, textPaint)
            val linkW = textPaint.measureText(strings.enableMusicLink) + 18f * density
            linkRect.set(w - padH - linkW, linkY - 22f * density, w - padH + 8f * density, h)
        } else {
            linkRect.setEmpty()
        }
    }
}
