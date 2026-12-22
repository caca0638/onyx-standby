package com.standby.amoled.classic.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.core.ClassicSettings
import com.standby.amoled.classic.core.ClassicStringsProvider
import com.standby.amoled.classic.core.PomodoroPhase
import com.standby.amoled.classic.core.PomodoroPreset
import com.standby.amoled.classic.core.PomodoroState

/**
 * Pure AMOLED Focus / Pomodoro page drawn with custom Canvas ring & crisp vector control buttons.
 * Zero idle ticks when paused or offscreen.
 */
class ClassicPomodoroView(
    context: Context,
    private val fonts: ClassicFonts,
    private val onStateChange: (PomodoroState) -> Unit,
    private val onSelectPreset: (PomodoroPreset) -> Unit,
    private val onToggleSound: () -> Unit,
    private val onOpenConfig: () -> Unit
) : FrameLayout(context) {

    private var currentState = PomodoroState()
    private var currentSettings = ClassicSettings()
    private var currentPalette = ClassicPalette.from(currentSettings)
    private var isPageActive = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!currentState.isRunning || !isPageActive) return
            val now = SystemClock.elapsedRealtime()
            val remaining = currentState.remainingMs(now)
            ringView.updateProgress(currentState, now)
            if (remaining <= 0L) return
            val mod = remaining % 1_000L
            val delayMs = (if (mod == 0L) 1_000L else mod).coerceIn(50L, remaining)
            mainHandler.postDelayed(this, delayMs)
        }
    }

    private val ringView = PomodoroRingCanvasView(context, fonts)
    private val headerTitle = TextView(context).apply {
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            letterSpacing = 0.08f
        }
    }
    private val presetContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private val controlsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }
    private val rootContainer = LinearLayout(context)
    private val rightColumn = LinearLayout(context)

    private val resetBtn = VectorControlView(context, VectorIconType.RESET)
    private val playPauseBtn = VectorControlView(context, VectorIconType.PLAY)
    private val skipBtn = VectorControlView(context, VectorIconType.SKIP)

    init {
        resetBtn.setOnClickListener {
            onStateChange(currentState.reset())
        }
        playPauseBtn.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            val next = if (currentState.isRunning) currentState.pause(now) else currentState.start(now)
            onStateChange(next)
        }
        skipBtn.setOnClickListener {
            onStateChange(currentState.advancePhase(completedNaturally = false))
        }
        rebuildLayoutForOrientation()
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        rebuildLayoutForOrientation()
        render()
    }

    fun bind(
        state: PomodoroState,
        settings: ClassicSettings,
        palette: ClassicPalette,
        pageActive: Boolean
    ) {
        currentState = state
        currentSettings = settings
        currentPalette = palette
        isPageActive = pageActive
        render()
        syncVisualTicker()
    }

    private fun syncVisualTicker() {
        mainHandler.removeCallbacks(tickRunnable)
        val now = SystemClock.elapsedRealtime()
        ringView.updateProgress(currentState, now)
        if (currentState.isRunning && isPageActive && currentState.remainingMs(now) > 0L) {
            val rem = currentState.remainingMs(now)
            val mod = rem % 1_000L
            val delayMs = (if (mod == 0L) 1_000L else mod).coerceIn(50L, rem)
            mainHandler.postDelayed(tickRunnable, delayMs)
        }
    }

    private fun rebuildLayoutForOrientation() {
        (ringView.parent as? ViewGroup)?.removeView(ringView)
        removeAllViews()
        rootContainer.removeAllViews()
        rightColumn.removeAllViews()
        controlsRow.removeAllViews()

        val density = resources.displayMetrics.density
        val wDp = resources.displayMetrics.widthPixels / density
        val hDp = resources.displayMetrics.heightPixels / density
        val isLandscape = wDp >= hDp
        val padH = (20f * density).toInt()
        val padV = (16f * density).toInt()
        rootContainer.setPadding(padH, padV, padH, padV)

        val playSize = if (isLandscape) (56f * density).toInt() else (60f * density).toInt()
        val sideSize = (44f * density).toInt()
        val gap = (18f * density).toInt()

        controlsRow.addView(resetBtn, LinearLayout.LayoutParams(sideSize, sideSize))
        controlsRow.addView(playPauseBtn, LinearLayout.LayoutParams(playSize, playSize).apply {
            setMargins(gap, 0, gap, 0)
        })
        controlsRow.addView(skipBtn, LinearLayout.LayoutParams(sideSize, sideSize))

        val ringDimen = if (isLandscape) {
            (minOf(hDp * 0.66f, wDp * 0.36f).coerceIn(160f, 248f) * density).toInt()
        } else {
            (minOf(wDp * 0.62f, hDp * 0.34f).coerceIn(170f, 240f) * density).toInt()
        }

        if (isLandscape) {
            rootContainer.orientation = LinearLayout.HORIZONTAL
            rootContainer.gravity = Gravity.CENTER_VERTICAL

            val ringHolder = FrameLayout(context)
            ringHolder.addView(ringView, LayoutParams(ringDimen, ringDimen, Gravity.CENTER))
            rootContainer.addView(
                ringHolder,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            )

            rightColumn.orientation = LinearLayout.VERTICAL
            rightColumn.gravity = Gravity.CENTER_VERTICAL
            rightColumn.addView(headerTitle, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14f * density).toInt() })
            rightColumn.addView(presetContainer, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (18f * density).toInt() })
            rightColumn.addView(controlsRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))

            rootContainer.addView(
                rightColumn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.05f)
            )
        } else {
            rootContainer.orientation = LinearLayout.VERTICAL
            rootContainer.gravity = Gravity.CENTER

            rootContainer.addView(headerTitle, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14f * density).toInt() })
            rootContainer.addView(ringView, LinearLayout.LayoutParams(ringDimen, ringDimen).apply {
                bottomMargin = (16f * density).toInt()
            })
            rootContainer.addView(presetContainer, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (18f * density).toInt() })
            rootContainer.addView(controlsRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }

        addView(rootContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun render() {
        val density = resources.displayMetrics.density
        val strings = ClassicStringsProvider.forLanguage(currentSettings.language)
        val ringColor = if (currentState.phase == PomodoroPhase.BREAK) {
            currentPalette.chargingColor
        } else {
            currentPalette.accentColor
        }

        headerTitle.setTextColor(ringColor)
        headerTitle.text = if (currentState.completedFocusSessions > 0) {
            strings.focusRoundsFormat.format(currentState.completedFocusSessions)
        } else {
            strings.focusTitle
        }

        ringView.bind(currentState, currentSettings, currentPalette, ringColor)

        // Preset pills + Custom + Sound toggle + Tune button across two neat rows
        presetContainer.removeAllViews()
        val isLandscape = resources.displayMetrics.widthPixels >= resources.displayMetrics.heightPixels
        val rowGravity = if (isLandscape) Gravity.START else Gravity.CENTER_HORIZONTAL

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = rowGravity
        }
        val padH = (11f * density).toInt()
        val padV = (6f * density).toInt()
        val chipMargin = (6f * density).toInt()

        PomodoroPreset.ALL.forEach { preset ->
            val selected = currentState.preset.id == preset.id
            val chip = ClassicUi.makeChipText(
                context = context,
                text = preset.label,
                textColor = if (selected) ringColor else currentPalette.secondaryText,
                fillColor = if (selected) ClassicPalette.withAlpha(ringColor, 0.18f) else currentPalette.cardBg,
                borderColor = if (selected) ringColor else currentPalette.cardBorder,
                textSizeSp = 12f,
                padH = padH,
                padV = padV,
                bold = selected
            ).apply {
                setOnClickListener { onSelectPreset(preset) }
            }
            topRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = chipMargin })
        }
        presetContainer.addView(topRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8f * density).toInt() })

        val bottomRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = rowGravity or Gravity.CENTER_VERTICAL
        }

        val customLabel = PomodoroPreset.formatPresetLabel(
            focusMinutes = currentSettings.pomodoroCustomFocusMinutes,
            breakMinutes = currentSettings.pomodoroCustomBreakMinutes,
            hourUnit = strings.hourUnit,
            minUnit = strings.minUnit
        )
        val customPreset = PomodoroPreset.custom(
            currentSettings.pomodoroCustomFocusMinutes,
            currentSettings.pomodoroCustomBreakMinutes
        ).copy(label = customLabel)
        val isCustomSelected = currentState.preset.isCustom
        val customChip = ClassicUi.makeChipText(
            context = context,
            text = "⚙ $customLabel",
            textColor = if (isCustomSelected) ringColor else currentPalette.secondaryText,
            fillColor = if (isCustomSelected) ClassicPalette.withAlpha(ringColor, 0.18f) else currentPalette.cardBg,
            borderColor = if (isCustomSelected) ringColor else currentPalette.cardBorder,
            textSizeSp = 12f,
            padH = padH,
            padV = padV,
            bold = isCustomSelected
        ).apply {
            setOnClickListener {
                if (isCustomSelected) onOpenConfig() else onSelectPreset(customPreset)
            }
        }
        bottomRow.addView(customChip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = chipMargin })

        val soundChip = ClassicUi.makeChipText(
            context = context,
            text = if (currentSettings.pomodoroSoundEnabled) {
                strings.soundStyleName(currentSettings.pomodoroSoundStyle)
            } else {
                "Muted"
            },
            textColor = if (currentSettings.pomodoroSoundEnabled) ringColor else currentPalette.secondaryText,
            fillColor = currentPalette.cardBg,
            borderColor = if (currentSettings.pomodoroSoundEnabled) ClassicPalette.withAlpha(ringColor, 0.45f) else currentPalette.cardBorder,
            textSizeSp = 11f,
            padH = (10f * density).toInt(),
            padV = padV,
            bold = currentSettings.pomodoroSoundEnabled
        ).apply {
            setOnClickListener { onToggleSound() }
        }
        bottomRow.addView(soundChip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = chipMargin })

        val setupChip = ClassicUi.makeChipText(
            context = context,
            text = strings.openBtn,
            textColor = currentPalette.primaryText,
            fillColor = currentPalette.cardBg,
            borderColor = currentPalette.cardBorder,
            textSizeSp = 11f,
            padH = (10f * density).toInt(),
            padV = padV,
            bold = false
        ).apply {
            setOnClickListener { onOpenConfig() }
        }
        bottomRow.addView(setupChip)
        presetContainer.addView(bottomRow)

        resetBtn.bind(VectorIconType.RESET, currentPalette.secondaryText, currentPalette.cardBg, currentPalette.cardBorder)
        playPauseBtn.bind(
            type = if (currentState.isRunning) VectorIconType.PAUSE else VectorIconType.PLAY,
            iconColor = ClassicPalette.PURE_BLACK,
            bgColor = ringColor,
            borderColor = ringColor
        )
        skipBtn.visibility = if (currentState.preset.hasBreak) View.VISIBLE else View.INVISIBLE
        skipBtn.bind(VectorIconType.SKIP, currentPalette.secondaryText, currentPalette.cardBg, currentPalette.cardBorder)
    }

    private class PomodoroRingCanvasView(
        context: Context,
        private val fonts: ClassicFonts
    ) : View(context) {
        private var state = PomodoroState()
        private var settings = ClassicSettings()
        private var palette = ClassicPalette.from(settings)
        private var ringColor = palette.accentColor
        private var nowElapsedMs = SystemClock.elapsedRealtime()

        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        private val arcRect = RectF()

        fun bind(s: PomodoroState, cfg: ClassicSettings, pal: ClassicPalette, rColor: Int) {
            state = s
            settings = cfg
            palette = pal
            ringColor = rColor
            invalidate()
        }

        fun updateProgress(s: PomodoroState, nowMs: Long) {
            state = s
            nowElapsedMs = nowMs
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = minOf(width, height).toFloat()
            if (size <= 20f) return
            val density = resources.displayMetrics.density
            val stroke = (7f * density).coerceIn(5f * density, 10f * density)
            val cx = width / 2f
            val cy = height / 2f
            val half = size / 2f - stroke
            arcRect.set(cx - half, cy - half, cx + half, cy + half)

            arcPaint.strokeWidth = stroke
            arcPaint.color = palette.cardBorder
            canvas.drawArc(arcRect, 0f, 360f, false, arcPaint)

            val progress = state.progressFraction(nowElapsedMs)
            val sweep = (1f - progress).coerceIn(0f, 1f) * 360f
            arcPaint.color = ringColor
            canvas.drawArc(arcRect, -90f, sweep, false, arcPaint)

            val strings = ClassicStringsProvider.forLanguage(settings.language)
            val remaining = state.remainingMs(nowElapsedMs)
            val countdown = PomodoroState.formatCountdown(remaining)

            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.color = ringColor
            textPaint.textSize = (size * 0.06f).coerceIn(10f * density, 13f * density)
            canvas.drawText(
                if (state.phase == PomodoroPhase.BREAK) strings.breakPhase else strings.focusPhase,
                cx,
                cy - size * 0.19f,
                textPaint
            )

            textPaint.typeface = fonts.displayHeavy
            textPaint.color = palette.primaryText
            textPaint.textSize = if (countdown.length > 5) size * 0.165f else size * 0.23f
            val fm = textPaint.fontMetrics
            canvas.drawText(countdown, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)

            textPaint.typeface = Typeface.DEFAULT
            textPaint.color = palette.secondaryText
            textPaint.textSize = (size * 0.06f).coerceIn(10f * density, 13f * density)
            val statusLabel = if (state.isRunning && remaining > 0L) {
                val endClock = ClassicClockMath.formatEndTime(
                    remainingMs = remaining,
                    nowEpochMs = System.currentTimeMillis(),
                    use24Hour = settings.use24Hour,
                    amLabel = strings.amLabel,
                    pmLabel = strings.pmLabel
                )
                strings.pomodoroEndsAtFormat.format(endClock)
            } else {
                strings.focusReady
            }
            canvas.drawText(
                statusLabel,
                cx,
                cy + size * 0.22f,
                textPaint
            )
        }
    }

    enum class VectorIconType { PLAY, PAUSE, RESET, SKIP, PREV, NEXT }

    class VectorControlView(
        context: Context,
        private var iconType: VectorIconType
    ) : View(context) {
        private var tint = ClassicPalette.TEXT_PRIMARY
        private var fill = ClassicPalette.SURFACE_CARD
        private var stroke = ClassicPalette.SURFACE_BORDER

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val arcRect = RectF()

        fun bind(type: VectorIconType, iconColor: Int, bgColor: Int, borderColor: Int) {
            iconType = type
            tint = iconColor
            fill = bgColor
            stroke = borderColor
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f - 1.5f
            if (r <= 4f) return
            val density = resources.displayMetrics.density

            paint.style = Paint.Style.FILL
            paint.color = fill
            canvas.drawCircle(cx, cy, r, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f * density
            paint.color = stroke
            canvas.drawCircle(cx, cy, r, paint)

            val iconR = r * 0.44f
            paint.color = tint
            when (iconType) {
                VectorIconType.PLAY -> {
                    paint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx - iconR * 0.35f, cy - iconR * 0.65f)
                    path.lineTo(cx + iconR * 0.72f, cy)
                    path.lineTo(cx - iconR * 0.35f, cy + iconR * 0.65f)
                    path.close()
                    canvas.drawPath(path, paint)
                }

                VectorIconType.PAUSE -> {
                    paint.style = Paint.Style.FILL
                    val barW = iconR * 0.28f
                    val gap = iconR * 0.24f
                    val h = iconR * 0.62f
                    canvas.drawRect(cx - gap - barW, cy - h, cx - gap, cy + h, paint)
                    canvas.drawRect(cx + gap, cy - h, cx + gap + barW, cy + h, paint)
                }

                VectorIconType.RESET -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2.2f * density
                    paint.strokeCap = Paint.Cap.ROUND
                    arcRect.set(cx - iconR * 0.68f, cy - iconR * 0.68f, cx + iconR * 0.68f, cy + iconR * 0.68f)
                    canvas.drawArc(arcRect, -45f, 275f, false, paint)
                    paint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx + iconR * 0.35f, cy - iconR * 0.85f)
                    path.lineTo(cx + iconR * 0.85f, cy - iconR * 0.45f)
                    path.lineTo(cx + iconR * 0.22f, cy - iconR * 0.25f)
                    path.close()
                    canvas.drawPath(path, paint)
                }

                VectorIconType.SKIP, VectorIconType.NEXT -> {
                    paint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx - iconR * 0.62f, cy - iconR * 0.52f)
                    path.lineTo(cx + iconR * 0.26f, cy)
                    path.lineTo(cx - iconR * 0.62f, cy + iconR * 0.52f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawRect(cx + iconR * 0.34f, cy - iconR * 0.52f, cx + iconR * 0.58f, cy + iconR * 0.52f, paint)
                }

                VectorIconType.PREV -> {
                    paint.style = Paint.Style.FILL
                    path.reset()
                    path.moveTo(cx + iconR * 0.62f, cy - iconR * 0.52f)
                    path.lineTo(cx - iconR * 0.26f, cy)
                    path.lineTo(cx + iconR * 0.62f, cy + iconR * 0.52f)
                    path.close()
                    canvas.drawPath(path, paint)
                    canvas.drawRect(cx - iconR * 0.58f, cy - iconR * 0.52f, cx - iconR * 0.34f, cy + iconR * 0.52f, paint)
                }
            }
        }
    }
}
