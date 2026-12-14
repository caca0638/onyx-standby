package com.standby.amoled.classic.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.standby.amoled.classic.core.ClassicAccent
import com.standby.amoled.classic.core.ClassicBackgroundMode
import com.standby.amoled.classic.core.ClassicBackgroundPreset
import com.standby.amoled.classic.core.ClassicClockMath
import com.standby.amoled.classic.core.ClassicClockStyle
import com.standby.amoled.classic.core.ClassicLanguage
import com.standby.amoled.classic.core.ClassicNightTint
import com.standby.amoled.classic.core.ClassicSettings
import com.standby.amoled.classic.core.ClassicStrings
import com.standby.amoled.classic.core.ClassicStringsProvider
import com.standby.amoled.classic.core.PomodoroPreset
import com.standby.amoled.classic.core.PomodoroSoundStyle
import com.standby.amoled.classic.service.ClassicNotificationEntry
import com.standby.amoled.classic.service.ClassicNotificationGroup
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Custom AMOLED Settings modal with 3-tab Color Studio (Accent / Clock / Backdrop),
 * 360-degree spectrum sliders, Photo Frame controls, Night Mode 2.0 + Auto Schedule,
 * and zero legacy Android Holo widgets.
 */
class ClassicSettingsOverlay(
    context: Context,
    private val onUpdateSettings: ((ClassicSettings) -> ClassicSettings) -> Unit,
    private val onToggleNightMode: (Boolean) -> Unit,
    private val onPreviewBrightness: (Float?) -> Unit,
    private val onPreviewAccent: (Int?) -> Unit,
    private val onPreviewClockColor: (Int?) -> Unit,
    private val onPreviewBackground: (Int?) -> Unit,
    private val onPreviewPhotoScrim: (Float?) -> Unit,
    private val onPreviewNightTint: (Int?) -> Unit,
    private val onPickPhotos: (() -> Unit)?,
    private val onPickAlbum: (() -> Unit)?,
    private val onNextPhoto: () -> Unit,
    private val onClearPhotos: () -> Unit,
    private val onOpenNotificationSettings: () -> Unit,
    private val onOpenDreamSettings: () -> Unit,
    private val onOpenPomodoroConfig: () -> Unit,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private var selectedColorTab = 0 // 0=Accent, 1=Clock, 2=Backdrop
    private var lastHasNotifPerm = false
    private var lastIsNightActive = false
    private var lastPhotoCount = 0
    private var lastAlbumName: String? = null
    private val contentCol = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(contentCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val cardFrame = FrameLayout(context)

    init {
        setBackgroundColor(ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, 0.80f))
        setOnClickListener { onDismiss() }

        val maxW = (560f * density).toInt()
        val pad = (18f * density).toInt()
        cardFrame.setPadding(pad, (14f * density).toInt(), pad, (14f * density).toInt())
        cardFrame.setOnClickListener { /* absorb outside click */ }
        cardFrame.addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val lp = LayoutParams(
            minOf(resources.displayMetrics.widthPixels - (32f * density).toInt(), maxW),
            LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            val vMargin = (14f * density).toInt()
            setMargins(0, vMargin, 0, vMargin)
        }
        addView(cardFrame, lp)
    }

    fun bind(
        settings: ClassicSettings,
        hasNotifPermission: Boolean,
        isNightActive: Boolean,
        photoCount: Int,
        albumName: String?
    ) {
        lastHasNotifPerm = hasNotifPermission
        lastIsNightActive = isNightActive
        lastPhotoCount = photoCount
        lastAlbumName = albumName
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        val palette = ClassicPalette.from(settings, isNightEffective = isNightActive)
        val accent = settings.resolvedAccentColorInt
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)

        cardFrame.background = ClassicUi.roundedBox(
            fillColor = ClassicPalette.SURFACE_DARK,
            strokeColor = palette.cardBorder,
            strokeWidthPx = strokePx,
            radiusPx = 22f * density
        )

        val savedScrollY = scrollView.scrollY
        contentCol.removeAllViews()

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = strings.settingsTitle
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(ClassicUi.makeChipText(
            context = context,
            text = strings.closeBtn,
            textColor = ClassicPalette.TEXT_SECONDARY,
            fillColor = ClassicPalette.SURFACE_CARD,
            borderColor = ClassicPalette.SURFACE_BORDER,
            textSizeSp = 12f,
            padH = (12f * density).toInt(),
            padV = (6f * density).toInt()
        ).apply { setOnClickListener { onDismiss() } })
        contentCol.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10f * density).toInt() })

        // 1. Language EN | TR | ES
        contentCol.addView(sectionLabel(strings.languageLabel, accent))
        val langRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        ClassicLanguage.entries.forEach { lang ->
            val selected = lang == settings.language
            langRow.addView(ClassicUi.makeChipText(
                context = context,
                text = lang.badge,
                textColor = if (selected) accent else ClassicPalette.TEXT_SECONDARY,
                fillColor = if (selected) ClassicPalette.withAlpha(accent, 0.18f) else ClassicPalette.SURFACE_CARD,
                borderColor = if (selected) accent else ClassicPalette.SURFACE_BORDER,
                textSizeSp = 12f,
                padH = (16f * density).toInt(),
                padV = (7f * density).toInt(),
                bold = selected
            ).apply {
                setOnClickListener { onUpdateSettings { it.copy(language = lang) } }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8f * density).toInt() })
        }
        contentCol.addView(langRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (12f * density).toInt() })

        // 2. Clock Faces (8 faces in 4 rows x 2 pills for compact 4.5"-5" screens)
        contentCol.addView(sectionLabel(strings.clockStyleLabel, accent))
        ClassicClockStyle.entries.chunked(2).forEach { rowStyles ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            rowStyles.forEachIndexed { idx, st ->
                val selected = st == settings.clockStyle
                row.addView(ClassicUi.makeChipText(
                    context = context,
                    text = strings.styleName(st),
                    textColor = if (selected) accent else ClassicPalette.TEXT_SECONDARY,
                    fillColor = if (selected) ClassicPalette.withAlpha(accent, 0.18f) else ClassicPalette.SURFACE_CARD,
                    borderColor = if (selected) accent else ClassicPalette.SURFACE_BORDER,
                    textSizeSp = 11f,
                    padH = (6f * density).toInt(),
                    padV = (8f * density).toInt(),
                    bold = selected
                ).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setOnClickListener { onUpdateSettings { it.copy(clockStyle = st) } }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < rowStyles.lastIndex) marginEnd = (6f * density).toInt()
                })
            }
            contentCol.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (6f * density).toInt() })
        }

        // 3. 3-Tab Color Studio (Accent | Clock | Backdrop)
        contentCol.addView(sectionLabel(strings.colorStudioTitle, accent))
        contentCol.addView(buildColorStudioCard(settings, strings, accent, photoCount, albumName))

        // 4. Screen Brightness slider
        val pct = (((settings.brightnessLevel - ClassicSettings.MIN_BRIGHTNESS) /
            (1f - ClassicSettings.MIN_BRIGHTNESS)) * 100f).roundToInt().coerceIn(0, 100)
        val brightHeader = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        brightHeader.addView(TextView(context).apply {
            text = strings.brightnessTitle
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val brightVal = TextView(context).apply {
            text = strings.formatPercent(pct)
            setTextColor(accent)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        brightHeader.addView(brightVal)
        contentCol.addView(brightHeader)

        contentCol.addView(AmoledSliderView(
            context = context,
            initialFraction = ((settings.brightnessLevel - ClassicSettings.MIN_BRIGHTNESS) /
                (1f - ClassicSettings.MIN_BRIGHTNESS)).coerceIn(0f, 1f),
            accentColor = accent,
            onPreview = { frac ->
                val raw = ClassicSettings.MIN_BRIGHTNESS + frac * (1f - ClassicSettings.MIN_BRIGHTNESS)
                brightVal.text = strings.formatPercent((frac * 100f).roundToInt().coerceIn(0, 100))
                onPreviewBrightness(raw)
            },
            onCommit = { frac ->
                onPreviewBrightness(null)
                val raw = ClassicSettings.MIN_BRIGHTNESS + frac * (1f - ClassicSettings.MIN_BRIGHTNESS)
                onUpdateSettings { it.copy(brightnessLevel = raw.coerceIn(ClassicSettings.MIN_BRIGHTNESS, 1f)) }
            }
        ), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (32f * density).toInt()
        ).apply { bottomMargin = (6f * density).toInt() })

        // 5. Night Mode 2.0 + 6 Tints + Custom Night Spectrum + Auto Schedule
        contentCol.addView(ClassicUi.makeToggleRow(
            context = context,
            title = strings.nightModeTitle,
            subtitle = null,
            checked = isNightActive,
            accentColor = accent
        ) { enabled -> onToggleNightMode(enabled) })

        if (isNightActive || settings.autoNightScheduleEnabled) {
            ClassicNightTint.entries.chunked(3).forEach { rowTints ->
                val tintRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                rowTints.forEachIndexed { idx, nt ->
                    val selected = nt == settings.nightTint && settings.customNightTintArgb == null
                    val col = nt.primaryColorInt ?: accent
                    tintRow.addView(ClassicUi.makeChipText(
                        context = context,
                        text = strings.nightTintName(nt),
                        textColor = if (selected) col else ClassicPalette.TEXT_SECONDARY,
                        fillColor = if (selected) ClassicPalette.withAlpha(col, 0.16f) else ClassicPalette.SURFACE_CARD,
                        borderColor = if (selected) col else ClassicPalette.SURFACE_BORDER,
                        textSizeSp = 11f,
                        padH = (8f * density).toInt(),
                        padV = (6f * density).toInt(),
                        bold = selected
                    ).apply {
                        setOnClickListener {
                            onPreviewNightTint(null)
                            onUpdateSettings { it.copy(nightTint = nt, customNightTintArgb = null) }
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < rowTints.lastIndex) marginEnd = (6f * density).toInt()
                    })
                }
                contentCol.addView(tintRow, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (6f * density).toInt() })
            }

            contentCol.addView(sectionLabel(strings.nightSpectrumHint, ClassicPalette.TEXT_SECONDARY))
            val initNightHue = ClassicColorSpectrum.hueFromArgb(
                settings.customNightTintArgb ?: settings.nightTint.primaryColorInt ?: ClassicNightTint.EMBER_RED.primaryColorInt!!
            )
            contentCol.addView(SpectrumBarView(
                context = context,
                mode = SpectrumMode.NIGHT,
                initialHue = initNightHue,
                onHuePreview = { h -> onPreviewNightTint(ClassicColorSpectrum.nightColorFromHue(h)) },
                onHueCommit = { h ->
                    val col = ClassicColorSpectrum.nightColorFromHue(h)
                    onPreviewNightTint(null)
                    onUpdateSettings { it.copy(customNightTintArgb = col) }
                }
            ), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (30f * density).toInt()
            ).apply { bottomMargin = (8f * density).toInt() })
        }

        val startStr = ClassicClockMath.formatMinuteOfDay(settings.nightScheduleStartMinutes, settings.use24Hour, strings.amLabel, strings.pmLabel)
        val endStr = ClassicClockMath.formatMinuteOfDay(settings.nightScheduleEndMinutes, settings.use24Hour, strings.amLabel, strings.pmLabel)
        contentCol.addView(ClassicUi.makeToggleRow(
            context = context,
            title = String.format(Locale.US, strings.autoNightScheduleTitle, startStr, endStr),
            subtitle = null,
            checked = settings.autoNightScheduleEnabled,
            accentColor = accent
        ) { enabled ->
            onUpdateSettings { it.copy(autoNightScheduleEnabled = enabled) }
        })

        if (settings.autoNightScheduleEnabled) {
            val schedRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            schedRow.addView(makeScheduleStepperCard(
                label = strings.nightStartLabel,
                timeStr = startStr,
                accent = accent,
                onDec = { onUpdateSettings { it.copy(nightScheduleStartMinutes = ClassicClockMath.stepMinuteOfDay(it.nightScheduleStartMinutes, -30)) } },
                onInc = { onUpdateSettings { it.copy(nightScheduleStartMinutes = ClassicClockMath.stepMinuteOfDay(it.nightScheduleStartMinutes, 30)) } }
            ), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (8f * density).toInt() })

            schedRow.addView(makeScheduleStepperCard(
                label = strings.nightEndLabel,
                timeStr = endStr,
                accent = accent,
                onDec = { onUpdateSettings { it.copy(nightScheduleEndMinutes = ClassicClockMath.stepMinuteOfDay(it.nightScheduleEndMinutes, -30)) } },
                onInc = { onUpdateSettings { it.copy(nightScheduleEndMinutes = ClassicClockMath.stepMinuteOfDay(it.nightScheduleEndMinutes, 30)) } }
            ), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            contentCol.addView(schedRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (6f * density).toInt() })
        }

        // 6. Standard Toggles
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.use24hTitle, null, settings.use24Hour, accent) { c ->
            onUpdateSettings { it.copy(use24Hour = c) }
        })
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.showSecondsTitle, null, settings.showSeconds, accent) { c ->
            onUpdateSettings { it.copy(showSeconds = c) }
        })
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.burnInTitle, null, settings.burnInProtection, accent) { c ->
            onUpdateSettings { it.copy(burnInProtection = c) }
        })
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.showAlarmTitle, null, settings.showNextAlarm, accent) { c ->
            onUpdateSettings { it.copy(showNextAlarm = c) }
        })
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.showBadgesTitle, null, settings.showNotificationBadges, accent) { c ->
            onUpdateSettings { it.copy(showNotificationBadges = c) }
        })
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.showPomodoroTitle, null, settings.showPomodoroPage, accent) { c ->
            onUpdateSettings { it.copy(showPomodoroPage = c) }
        })
        contentCol.addView(ClassicUi.makeToggleRow(context, strings.gesturesTitle, null, settings.gesturesEnabled, accent) { c ->
            onUpdateSettings { it.copy(gesturesEnabled = c) }
        })

        // 7. Action cards
        if (settings.showPomodoroPage) {
            val activePreset = settings.resolvedPomodoroPreset
            val presetSummary = PomodoroPreset.formatPresetLabel(
                activePreset.focusMinutes,
                activePreset.breakMinutes,
                strings.hourUnit,
                strings.minUnit
            )
            contentCol.addView(makeActionCard(
                title = strings.pomodoroConfigTitle,
                subtitle = "$presetSummary • ${if (settings.pomodoroSoundEnabled) strings.soundStyleName(settings.pomodoroSoundStyle) else "Muted"}",
                buttonText = strings.openBtn,
                accent = accent,
                onClick = onOpenPomodoroConfig
            ))
        }

        contentCol.addView(makeActionCard(
            title = strings.notifAccessTitle,
            subtitle = if (hasNotifPermission) strings.notifAccessOn else strings.notifAccessOff,
            buttonText = if (hasNotifPermission) strings.openBtn else strings.grantPermission,
            accent = accent,
            onClick = onOpenNotificationSettings
        ))

        contentCol.addView(makeActionCard(
            title = strings.dreamSaverTitle,
            subtitle = strings.dreamSaverSub,
            buttonText = strings.openBtn,
            accent = accent,
            onClick = onOpenDreamSettings
        ))
        scrollView.post { scrollView.scrollTo(0, savedScrollY) }
    }

    private fun buildColorStudioCard(
        settings: ClassicSettings,
        strings: ClassicStrings,
        accent: Int,
        photoCount: Int,
        albumName: String?
    ): LinearLayout {
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12f * density).toInt(), (10f * density).toInt(), (12f * density).toInt(), (10f * density).toInt())
            background = ClassicUi.roundedBox(ClassicPalette.SURFACE_CARD, ClassicPalette.SURFACE_BORDER, strokePx, 16f * density)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12f * density).toInt() }
        }

        // Tabs row: Accent | Clock | Backdrop
        val tabRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val tabs = listOf(strings.colorTabAccent, strings.colorTabClock, strings.colorTabBackground)
        tabs.forEachIndexed { idx, label ->
            val active = idx == selectedColorTab
            tabRow.addView(ClassicUi.makeChipText(
                context = context,
                text = label,
                textColor = if (active) accent else ClassicPalette.TEXT_SECONDARY,
                fillColor = if (active) ClassicPalette.withAlpha(accent, 0.20f) else ClassicPalette.PURE_BLACK,
                borderColor = if (active) accent else ClassicPalette.SURFACE_BORDER,
                textSizeSp = 11.5f,
                padH = (8f * density).toInt(),
                padV = (6f * density).toInt(),
                bold = active
            ).apply {
                setOnClickListener {
                    selectedColorTab = idx
                    bind(
                        settings = settings,
                        hasNotifPermission = lastHasNotifPerm,
                        isNightActive = lastIsNightActive,
                        photoCount = lastPhotoCount,
                        albumName = lastAlbumName
                    )
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < tabs.lastIndex) marginEnd = (6f * density).toInt()
            })
        }
        box.addView(tabRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10f * density).toInt() })

        when (selectedColorTab) {
            0 -> {
                // Accent Tab: 12 Silk circles + 360 spectrum
                ClassicAccent.entries.chunked(6).forEach { chunk ->
                    box.addView(buildCircleGridRow(
                        colors = chunk.map { it.colorInt },
                        selectedColor = settings.resolvedAccentColorInt
                    ) { col ->
                        val match = ClassicAccent.entries.first { it.colorInt == col }
                        onPreviewAccent(null)
                        onUpdateSettings { it.copy(accent = match, customAccentArgb = null, photoAutoColor = false) }
                    })
                }
                box.addView(sectionLabel(strings.colorSpectrumHint, ClassicPalette.TEXT_SECONDARY))
                box.addView(SpectrumBarView(
                    context = context,
                    mode = SpectrumMode.SILK,
                    initialHue = ClassicColorSpectrum.hueFromArgb(settings.resolvedAccentColorInt),
                    onHuePreview = { h -> onPreviewAccent(ClassicColorSpectrum.colorFromHue(h)) },
                    onHueCommit = { h ->
                        val c = ClassicColorSpectrum.colorFromHue(h)
                        onPreviewAccent(null)
                        onUpdateSettings { it.copy(customAccentArgb = c, photoAutoColor = false) }
                    }
                ), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (30f * density).toInt()))
            }

            1 -> {
                // Clock Color Tab: Default Silk White pill + 12 circles + 360 spectrum
                val isDefault = settings.clockTextColorArgb == null
                box.addView(ClassicUi.makeChipText(
                    context = context,
                    text = strings.clockColorDefault,
                    textColor = if (isDefault) accent else ClassicPalette.TEXT_SECONDARY,
                    fillColor = if (isDefault) ClassicPalette.withAlpha(accent, 0.18f) else ClassicPalette.PURE_BLACK,
                    borderColor = if (isDefault) accent else ClassicPalette.SURFACE_BORDER,
                    textSizeSp = 11.5f,
                    padH = (12f * density).toInt(),
                    padV = (6f * density).toInt(),
                    bold = isDefault
                ).apply {
                    setOnClickListener {
                        onPreviewClockColor(null)
                        onUpdateSettings { it.copy(clockTextColorArgb = null, photoAutoColor = false) }
                    }
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8f * density).toInt() })

                ClassicAccent.entries.chunked(6).forEach { chunk ->
                    box.addView(buildCircleGridRow(
                        colors = chunk.map { it.colorInt },
                        selectedColor = settings.clockTextColorArgb
                    ) { col ->
                        onPreviewClockColor(null)
                        onUpdateSettings { it.copy(clockTextColorArgb = col, photoAutoColor = false) }
                    })
                }
                box.addView(sectionLabel(strings.colorSpectrumHint, ClassicPalette.TEXT_SECONDARY))
                box.addView(SpectrumBarView(
                    context = context,
                    mode = SpectrumMode.SILK,
                    initialHue = ClassicColorSpectrum.hueFromArgb(settings.resolvedClockTextColorInt),
                    onHuePreview = { h -> onPreviewClockColor(ClassicColorSpectrum.colorFromHue(h)) },
                    onHueCommit = { h ->
                        val c = ClassicColorSpectrum.colorFromHue(h)
                        onPreviewClockColor(null)
                        onUpdateSettings { it.copy(clockTextColorArgb = c, photoAutoColor = false) }
                    }
                ), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (30f * density).toInt()))
            }

            else -> {
                // Backdrop Tab: Solid | Photo mode switch
                val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                ClassicBackgroundMode.entries.forEachIndexed { idx, bm ->
                    val active = settings.backgroundMode == bm
                    val label = if (bm == ClassicBackgroundMode.SOLID) strings.bgModeSolid else strings.bgModePhoto
                    modeRow.addView(ClassicUi.makeChipText(
                        context = context,
                        text = label,
                        textColor = if (active) accent else ClassicPalette.TEXT_SECONDARY,
                        fillColor = if (active) ClassicPalette.withAlpha(accent, 0.18f) else ClassicPalette.PURE_BLACK,
                        borderColor = if (active) accent else ClassicPalette.SURFACE_BORDER,
                        textSizeSp = 11.5f,
                        padH = (10f * density).toInt(),
                        padV = (6f * density).toInt(),
                        bold = active
                    ).apply {
                        setOnClickListener { onUpdateSettings { it.copy(backgroundMode = bm) } }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx == 0) marginEnd = (6f * density).toInt()
                    })
                }
                box.addView(modeRow, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10f * density).toInt() })

                if (settings.backgroundMode == ClassicBackgroundMode.SOLID) {
                    ClassicBackgroundPreset.entries.chunked(4).forEach { chunk ->
                        box.addView(buildCircleGridRow(
                            colors = chunk.map { it.colorInt },
                            selectedColor = settings.resolvedBackgroundColorInt
                        ) { col ->
                            val preset = ClassicBackgroundPreset.entries.first { it.colorInt == col }
                            onPreviewBackground(null)
                            onUpdateSettings { it.copy(backgroundPreset = preset, customBackgroundArgb = null) }
                        })
                    }
                    box.addView(sectionLabel(strings.bgSpectrumHint, ClassicPalette.TEXT_SECONDARY))
                    box.addView(SpectrumBarView(
                        context = context,
                        mode = SpectrumMode.DARK_BACKDROP,
                        initialHue = ClassicColorSpectrum.hueFromArgb(settings.resolvedBackgroundColorInt),
                        onHuePreview = { h -> onPreviewBackground(ClassicColorSpectrum.darkBackgroundFromHue(h)) },
                        onHueCommit = { h ->
                            val c = ClassicColorSpectrum.darkBackgroundFromHue(h)
                            onPreviewBackground(null)
                            onUpdateSettings { it.copy(customBackgroundArgb = c) }
                        }
                    ), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (30f * density).toInt()))
                } else {
                    // Photo Frame Controls
                    val pickRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                    if (onPickPhotos != null) {
                        pickRow.addView(ClassicUi.makeChipText(
                            context = context,
                            text = strings.photoPickBtn,
                            textColor = accent,
                            fillColor = ClassicPalette.withAlpha(accent, 0.16f),
                            borderColor = ClassicPalette.withAlpha(accent, 0.45f),
                            textSizeSp = 11.5f,
                            padH = (10f * density).toInt(),
                            padV = (8f * density).toInt(),
                            bold = true
                        ).apply { setOnClickListener { onPickPhotos.invoke() } }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (onPickAlbum != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                marginEnd = (6f * density).toInt()
                            }
                        })
                    }
                    if (onPickAlbum != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        pickRow.addView(ClassicUi.makeChipText(
                            context = context,
                            text = strings.photoPickAlbumBtn,
                            textColor = accent,
                            fillColor = ClassicPalette.withAlpha(accent, 0.16f),
                            borderColor = ClassicPalette.withAlpha(accent, 0.45f),
                            textSizeSp = 11.5f,
                            padH = (10f * density).toInt(),
                            padV = (8f * density).toInt(),
                            bold = true
                        ).apply { setOnClickListener { onPickAlbum.invoke() } }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    }
                    box.addView(pickRow, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8f * density).toInt() })

                    if (photoCount <= 0) {
                        box.addView(TextView(context).apply {
                            text = strings.photoEmptyHint
                            setTextColor(ClassicPalette.TEXT_SECONDARY)
                            textSize = 11.5f
                        })
                    } else {
                        val infoRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val countStr = String.format(Locale.US, strings.photoCountFormat, photoCount)
                        val labelStr = if (!albumName.isNullOrBlank()) "$albumName ($countStr)" else countStr
                        infoRow.addView(TextView(context).apply {
                            text = labelStr
                            setTextColor(ClassicPalette.TEXT_PRIMARY)
                            textSize = 12f
                            typeface = Typeface.DEFAULT_BOLD
                        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        if (photoCount > 1) {
                            infoRow.addView(ClassicUi.makeChipText(
                                context, strings.photoNextBtn, accent,
                                ClassicPalette.PURE_BLACK, ClassicPalette.SURFACE_BORDER,
                                11f, (10f * density).toInt(), (5f * density).toInt(), true
                            ).apply { setOnClickListener { onNextPhoto() } }, LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginEnd = (6f * density).toInt() })
                        }
                        infoRow.addView(ClassicUi.makeChipText(
                            context, strings.photoClearBtn, ClassicPalette.TEXT_SECONDARY,
                            ClassicPalette.PURE_BLACK, ClassicPalette.SURFACE_BORDER,
                            11f, (10f * density).toInt(), (5f * density).toInt(), false
                        ).apply { setOnClickListener { onClearPhotos() } })
                        box.addView(infoRow, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = (6f * density).toInt() })

                        box.addView(ClassicUi.makeToggleRow(context, strings.photoAutoColorTitle, null, settings.photoAutoColor, accent) { c ->
                            onUpdateSettings { it.copy(photoAutoColor = c) }
                        })

                        // Depth Vignette slider
                        val scrimRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                        scrimRow.addView(TextView(context).apply {
                            text = strings.photoScrimTitle
                            setTextColor(ClassicPalette.TEXT_PRIMARY)
                            textSize = 12.5f
                        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        val scrimPct = (((settings.photoScrimAlpha - 0.35f) / 0.50f) * 100f).roundToInt().coerceIn(0, 100)
                        val scrimValTv = TextView(context).apply {
                            text = strings.formatPercent(scrimPct)
                            setTextColor(accent)
                            textSize = 12f
                            typeface = Typeface.DEFAULT_BOLD
                        }
                        scrimRow.addView(scrimValTv)
                        box.addView(scrimRow)
                        box.addView(AmoledSliderView(
                            context = context,
                            initialFraction = ((settings.photoScrimAlpha - 0.35f) / 0.50f).coerceIn(0f, 1f),
                            accentColor = accent,
                            onPreview = { frac ->
                                scrimValTv.text = strings.formatPercent((frac * 100f).roundToInt().coerceIn(0, 100))
                                onPreviewPhotoScrim(0.35f + frac * 0.50f)
                            },
                            onCommit = { frac ->
                                onPreviewPhotoScrim(null)
                                onUpdateSettings { it.copy(photoScrimAlpha = (0.35f + frac * 0.50f).coerceIn(0.35f, 0.85f)) }
                            }
                        ), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (30f * density).toInt()))

                        if (photoCount > 1) {
                            box.addView(ClassicUi.makeToggleRow(context, strings.photoShuffleTitle, null, settings.photoShuffle, accent) { c ->
                                onUpdateSettings { it.copy(photoShuffle = c) }
                            })
                            box.addView(sectionLabel(strings.photoIntervalTitle, ClassicPalette.TEXT_SECONDARY))
                            val intScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
                            val intRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                            listOf(0, 1, 5, 15, 30).forEach { mins ->
                                val active = settings.photoIntervalMinutes == mins
                                val lbl = if (mins == 0) strings.photoIntervalOff else String.format(Locale.US, strings.photoIntervalMinFormat, mins)
                                intRow.addView(ClassicUi.makeChipText(
                                    context, lbl,
                                    if (active) accent else ClassicPalette.TEXT_SECONDARY,
                                    if (active) ClassicPalette.withAlpha(accent, 0.18f) else ClassicPalette.PURE_BLACK,
                                    if (active) accent else ClassicPalette.SURFACE_BORDER,
                                    11f, (10f * density).toInt(), (5f * density).toInt(), active
                                ).apply {
                                    setOnClickListener { onUpdateSettings { it.copy(photoIntervalMinutes = mins) } }
                                }, LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.WRAP_CONTENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply { marginEnd = (6f * density).toInt() })
                            }
                            intScroll.addView(intRow)
                            box.addView(intScroll)
                        }
                    }
                }
            }
        }
        return box
    }

    private fun buildCircleGridRow(
        colors: List<Int>,
        selectedColor: Int?,
        onPick: (Int) -> Unit
    ): LinearLayout {
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8f * density).toInt() }
        }
        val dotSize = (28f * density).toInt()
        colors.forEach { col ->
            val selected = selectedColor != null && selectedColor == col
            val cell = FrameLayout(context)
            val dot = View(context).apply {
                background = ClassicUi.circleBox(
                    fillColor = col,
                    strokeColor = if (selected) ClassicPalette.TEXT_PRIMARY else ClassicPalette.SURFACE_BORDER,
                    strokeWidthPx = if (selected) (2.5f * density).roundToInt() else strokePx
                )
                setOnClickListener { onPick(col) }
            }
            cell.addView(dot, LayoutParams(dotSize, dotSize, Gravity.CENTER))
            row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        return row
    }

    private fun makeScheduleStepperCard(
        label: String,
        timeStr: String,
        accent: Int,
        onDec: () -> Unit,
        onInc: () -> Unit
    ): LinearLayout {
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10f * density).toInt(), (7f * density).toInt(), (10f * density).toInt(), (7f * density).toInt())
            background = ClassicUi.roundedBox(ClassicPalette.SURFACE_CARD, ClassicPalette.SURFACE_BORDER, strokePx, 12f * density)
        }
        val textCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(context).apply {
            text = label
            setTextColor(ClassicPalette.TEXT_SECONDARY)
            textSize = 10f
        })
        textCol.addView(TextView(context).apply {
            text = timeStr
            setTextColor(accent)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(ClassicUi.makeChipText(
            context, "-", ClassicPalette.TEXT_PRIMARY,
            ClassicPalette.PURE_BLACK, ClassicPalette.SURFACE_BORDER,
            12f, (9f * density).toInt(), (4f * density).toInt(), true
        ).apply { setOnClickListener { onDec() } }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (4f * density).toInt() })
        card.addView(ClassicUi.makeChipText(
            context, "+", ClassicPalette.TEXT_PRIMARY,
            ClassicPalette.PURE_BLACK, ClassicPalette.SURFACE_BORDER,
            12f, (9f * density).toInt(), (4f * density).toInt(), true
        ).apply { setOnClickListener { onInc() } })
        return card
    }

    private fun sectionLabel(text: String, accent: Int): TextView {
        return TextView(context).apply {
            this.text = text.uppercase(Locale.US)
            setTextColor(accent)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, (4f * density).toInt(), 0, (6f * density).toInt())
        }
    }

    private fun makeActionCard(
        title: String,
        subtitle: String,
        buttonText: String,
        accent: Int,
        onClick: () -> Unit
    ): LinearLayout {
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12f * density).toInt(), (10f * density).toInt(), (12f * density).toInt(), (10f * density).toInt())
            background = ClassicUi.roundedBox(ClassicPalette.SURFACE_CARD, ClassicPalette.SURFACE_BORDER, strokePx, 14f * density)
            setOnClickListener { onClick() }
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (10f * density).toInt()
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        })
        textCol.addView(TextView(context).apply {
            text = subtitle
            setTextColor(ClassicPalette.TEXT_SECONDARY)
            textSize = 11f
        })
        card.addView(textCol)
        card.addView(ClassicUi.makeChipText(
            context = context,
            text = buttonText,
            textColor = accent,
            fillColor = ClassicPalette.withAlpha(accent, 0.16f),
            borderColor = ClassicPalette.withAlpha(accent, 0.45f),
            textSizeSp = 11.5f,
            padH = (12f * density).toInt(),
            padV = (6f * density).toInt(),
            bold = true
        ))
        return card.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8f * density).toInt() }
        }
    }

    enum class SpectrumMode { SILK, DARK_BACKDROP, NIGHT }

    private class SpectrumBarView(
        context: Context,
        private val mode: SpectrumMode,
        initialHue: Float,
        private val onHuePreview: (Float) -> Unit,
        private val onHueCommit: (Float) -> Unit
    ) : View(context) {
        private var hue = initialHue.coerceIn(0f, 359.9f)
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var cachedWidth = 0
        private var cachedShader: LinearGradient? = null

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val w = width.coerceAtLeast(1).toFloat()
            val newHue = ((event.x / w) * 359.9f).coerceIn(0f, 359.9f)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    hue = newHue
                    onHuePreview(hue)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    hue = newHue
                    onHuePreview(hue)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    hue = newHue
                    onHueCommit(hue)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val density = resources.displayMetrics.density
            val w = width
            val h = height.toFloat()
            if (w <= 10 || h <= 6f) return

            if (cachedShader == null || cachedWidth != w) {
                cachedWidth = w
                val stops = IntArray(13) { i ->
                    val deg = i * 30f
                    when (mode) {
                        SpectrumMode.SILK -> ClassicColorSpectrum.colorFromHue(deg)
                        SpectrumMode.DARK_BACKDROP -> ClassicColorSpectrum.darkBackgroundFromHue(deg)
                        SpectrumMode.NIGHT -> ClassicColorSpectrum.nightColorFromHue(deg)
                    }
                }
                cachedShader = LinearGradient(0f, 0f, w.toFloat(), 0f, stops, null, Shader.TileMode.CLAMP)
            }

            val barH = 14f * density
            val top = (h - barH) / 2f
            rect.set(4f * density, top, w - 4f * density, top + barH)
            barPaint.shader = cachedShader
            canvas.drawRoundRect(rect, barH / 2f, barH / 2f, barPaint)
            barPaint.shader = null

            val thumbX = (4f * density) + ((w - 8f * density) * (hue / 360f))
            thumbPaint.style = Paint.Style.FILL
            thumbPaint.color = when (mode) {
                SpectrumMode.SILK -> ClassicColorSpectrum.colorFromHue(hue)
                SpectrumMode.DARK_BACKDROP -> ClassicColorSpectrum.darkBackgroundFromHue(hue)
                SpectrumMode.NIGHT -> ClassicColorSpectrum.nightColorFromHue(hue)
            }
            canvas.drawCircle(thumbX, h / 2f, 9f * density, thumbPaint)
            thumbPaint.style = Paint.Style.STROKE
            thumbPaint.strokeWidth = 2f * density
            thumbPaint.color = ClassicPalette.TEXT_PRIMARY
            canvas.drawCircle(thumbX, h / 2f, 9f * density, thumbPaint)
        }
    }

    private class AmoledSliderView(
        context: Context,
        initialFraction: Float,
        private val accentColor: Int,
        private val onPreview: (Float) -> Unit,
        private val onCommit: (Float) -> Unit
    ) : View(context) {
        private var fraction = initialFraction.coerceIn(0f, 1f)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val trackRect = RectF()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val density = resources.displayMetrics.density
            val pad = 12f * density
            val usableW = (width - pad * 2f).coerceAtLeast(1f)
            val f = ((event.x - pad) / usableW).coerceIn(0f, 1f)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    fraction = f
                    onPreview(f)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    fraction = f
                    onPreview(f)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    fraction = f
                    onCommit(f)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val density = resources.displayMetrics.density
            val pad = 12f * density
            val cy = height / 2f
            val trackH = 5f * density
            val usableW = (width - pad * 2f).coerceAtLeast(1f)
            val thumbX = pad + usableW * fraction

            paint.style = Paint.Style.FILL
            paint.color = ClassicPalette.SURFACE_BORDER
            trackRect.set(pad, cy - trackH / 2f, width - pad, cy + trackH / 2f)
            canvas.drawRoundRect(trackRect, trackH / 2f, trackH / 2f, paint)

            paint.color = accentColor
            trackRect.set(pad, cy - trackH / 2f, thumbX, cy + trackH / 2f)
            canvas.drawRoundRect(trackRect, trackH / 2f, trackH / 2f, paint)

            canvas.drawCircle(thumbX, cy, 8f * density, paint)
        }
    }
}

/**
 * Custom AMOLED modal sheet for configuring hour + minute Pomodoro durations & sound alerts.
 */
class ClassicPomodoroConfigSheet(
    context: Context,
    private val onTestSound: (PomodoroSoundStyle) -> Unit,
    private val onApply: (
        focusMinutes: Int,
        breakMinutes: Int,
        soundEnabled: Boolean,
        soundStyle: PomodoroSoundStyle,
        vibrationEnabled: Boolean,
        autoContinue: Boolean
    ) -> Unit,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val contentCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(contentCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val cardFrame = FrameLayout(context)

    private var baseSettings = ClassicSettings()
    private var focusMinutes = 45
    private var breakMinutes = 10
    private var soundEnabled = true
    private var soundStyle = PomodoroSoundStyle.ZEN_BELL
    private var vibrationEnabled = true
    private var autoContinue = false

    init {
        setBackgroundColor(ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, 0.80f))
        setOnClickListener { onDismiss() }

        val maxW = (520f * density).toInt()
        val pad = (18f * density).toInt()
        cardFrame.setPadding(pad, (14f * density).toInt(), pad, (14f * density).toInt())
        cardFrame.setOnClickListener { /* absorb */ }
        cardFrame.addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val lp = LayoutParams(
            minOf(resources.displayMetrics.widthPixels - (32f * density).toInt(), maxW),
            LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            val vMargin = (16f * density).toInt()
            setMargins(0, vMargin, 0, vMargin)
        }
        addView(cardFrame, lp)
    }

    fun openWith(settings: ClassicSettings) {
        baseSettings = settings
        val active = settings.resolvedPomodoroPreset
        focusMinutes = (if (active.isCustom) active.focusMinutes else settings.pomodoroCustomFocusMinutes)
            .coerceIn(PomodoroPreset.MIN_FOCUS_MINUTES, PomodoroPreset.MAX_FOCUS_MINUTES)
        breakMinutes = (if (active.isCustom) active.breakMinutes else settings.pomodoroCustomBreakMinutes)
            .coerceIn(PomodoroPreset.MIN_BREAK_MINUTES, PomodoroPreset.MAX_BREAK_MINUTES)
        soundEnabled = settings.pomodoroSoundEnabled
        soundStyle = settings.pomodoroSoundStyle
        vibrationEnabled = settings.pomodoroVibrationEnabled
        autoContinue = settings.pomodoroAutoContinue
        scrollView.scrollTo(0, 0)
        render()
    }

    private fun render() {
        val strings = ClassicStringsProvider.forLanguage(baseSettings.language)
        val palette = ClassicPalette.from(baseSettings)
        val accent = palette.accentColor
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)

        cardFrame.background = ClassicUi.roundedBox(
            fillColor = ClassicPalette.SURFACE_DARK,
            strokeColor = palette.cardBorder,
            strokeWidthPx = strokePx,
            radiusPx = 22f * density
        )

        val savedScrollY = scrollView.scrollY
        contentCol.removeAllViews()

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = strings.pomodoroConfigTitle
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 16.5f
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(ClassicUi.makeChipText(
            context, strings.closeBtn, ClassicPalette.TEXT_SECONDARY,
            ClassicPalette.SURFACE_CARD, ClassicPalette.SURFACE_BORDER,
            11.5f, (11f * density).toInt(), (5f * density).toInt()
        ).apply { setOnClickListener { onDismiss() } })
        contentCol.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10f * density).toInt() })

        contentCol.addView(buildDurationBlock(
            title = strings.focusDurationLabel,
            summary = PomodoroPreset.formatDurationCompact(focusMinutes, strings.hourUnit, strings.minUnit),
            totalMinutes = focusMinutes,
            maxHours = 12,
            hoursLabel = strings.hoursLabel,
            minutesLabel = strings.minutesLabel,
            hourUnit = strings.hourUnit,
            minUnit = strings.minUnit,
            accent = accent
        ) { delta ->
            focusMinutes = (focusMinutes + delta).coerceIn(PomodoroPreset.MIN_FOCUS_MINUTES, PomodoroPreset.MAX_FOCUS_MINUTES)
            render()
        })

        contentCol.addView(buildDurationBlock(
            title = strings.breakDurationLabel,
            summary = if (breakMinutes <= 0) strings.noBreakLabel else PomodoroPreset.formatDurationCompact(breakMinutes, strings.hourUnit, strings.minUnit),
            totalMinutes = breakMinutes,
            maxHours = 4,
            hoursLabel = strings.hoursLabel,
            minutesLabel = strings.minutesLabel,
            hourUnit = strings.hourUnit,
            minUnit = strings.minUnit,
            accent = accent
        ) { delta ->
            breakMinutes = (breakMinutes + delta).coerceIn(PomodoroPreset.MIN_BREAK_MINUTES, PomodoroPreset.MAX_BREAK_MINUTES)
            render()
        })

        contentCol.addView(ClassicUi.makeToggleRow(
            context, strings.soundTitle, strings.soundSubtitle, soundEnabled, accent
        ) {
            soundEnabled = it
            render()
        })

        if (soundEnabled) {
            val styleRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            PomodoroSoundStyle.entries.forEach { st ->
                val selected = st == soundStyle
                styleRow.addView(ClassicUi.makeChipText(
                    context, strings.soundStyleName(st),
                    if (selected) accent else ClassicPalette.TEXT_SECONDARY,
                    if (selected) ClassicPalette.withAlpha(accent, 0.16f) else ClassicPalette.SURFACE_CARD,
                    if (selected) accent else ClassicPalette.SURFACE_BORDER,
                    11f, (8f * density).toInt(), (7f * density).toInt(), selected
                ).apply {
                    maxLines = 1
                    setOnClickListener {
                        soundStyle = st
                        onTestSound(st)
                        render()
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (6f * density).toInt()
                })
            }
            styleRow.addView(ClassicUi.makeChipText(
                context, strings.testBtn, accent,
                ClassicPalette.withAlpha(accent, 0.16f), ClassicPalette.withAlpha(accent, 0.45f),
                11f, (12f * density).toInt(), (7f * density).toInt(), true
            ).apply { setOnClickListener { onTestSound(soundStyle) } })
            contentCol.addView(styleRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8f * density).toInt() })
        }

        contentCol.addView(ClassicUi.makeToggleRow(context, strings.vibrationTitle, null, vibrationEnabled, accent) {
            vibrationEnabled = it
            render()
        })
        if (breakMinutes > 0) {
            contentCol.addView(ClassicUi.makeToggleRow(context, strings.autoContinueTitle, null, autoContinue, accent) {
                autoContinue = it
                render()
            })
        }

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, (10f * density).toInt(), 0, 0)
        }
        footer.addView(ClassicUi.makeChipText(
            context, strings.applyBtn, ClassicPalette.PURE_BLACK,
            accent, accent, 13f, (20f * density).toInt(), (9f * density).toInt(), true
        ).apply {
            setOnClickListener {
                onApply(focusMinutes, breakMinutes, soundEnabled, soundStyle, vibrationEnabled, autoContinue)
            }
        })
        contentCol.addView(footer)
        scrollView.post { scrollView.scrollTo(0, savedScrollY) }
    }

    private fun buildDurationBlock(
        title: String,
        summary: String,
        totalMinutes: Int,
        maxHours: Int,
        hoursLabel: String,
        minutesLabel: String,
        hourUnit: String,
        minUnit: String,
        accent: Int,
        onAdjust: (Int) -> Unit
    ): LinearLayout {
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        val hrs = totalMinutes / 60
        val mins = totalMinutes % 60

        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10f * density).toInt() }
        }

        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(TextView(context).apply {
            text = title
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(TextView(context).apply {
            text = summary
            setTextColor(accent)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
        })
        wrapper.addView(top, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (6f * density).toInt() })

        val cards = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        val hCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((8f * density).toInt(), (7f * density).toInt(), (8f * density).toInt(), (7f * density).toInt())
            background = ClassicUi.roundedBox(ClassicPalette.SURFACE_CARD, ClassicPalette.SURFACE_BORDER, strokePx, 12f * density)
        }
        hCard.addView(TextView(context).apply {
            text = hoursLabel
            setTextColor(ClassicPalette.TEXT_SECONDARY)
            textSize = 10f
        })
        val hControls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, (4f * density).toInt(), 0, 0)
        }
        hControls.addView(pillBtn("-1", hrs > 0) { onAdjust(-60) })
        hControls.addView(TextView(context).apply {
            text = "$hrs$hourUnit"
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding((8f * density).toInt(), 0, (8f * density).toInt(), 0)
        })
        hControls.addView(pillBtn("+1", hrs < maxHours) { onAdjust(60) })
        hCard.addView(hControls)

        val mCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((8f * density).toInt(), (7f * density).toInt(), (8f * density).toInt(), (7f * density).toInt())
            background = ClassicUi.roundedBox(ClassicPalette.SURFACE_CARD, ClassicPalette.SURFACE_BORDER, strokePx, 12f * density)
        }
        mCard.addView(TextView(context).apply {
            text = minutesLabel
            setTextColor(ClassicPalette.TEXT_SECONDARY)
            textSize = 10f
        })
        val mControls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, (4f * density).toInt(), 0, 0)
        }
        val stepGap = (4f * density).toInt()
        mControls.addView(pillBtn("-5", true) { onAdjust(-5) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = stepGap })
        mControls.addView(pillBtn("-1", true) { onAdjust(-1) })
        mControls.addView(TextView(context).apply {
            text = "${mins.toString().padStart(2, '0')}$minUnit"
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding((7f * density).toInt(), 0, (7f * density).toInt(), 0)
        })
        mControls.addView(pillBtn("+1", true) { onAdjust(1) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = stepGap })
        mControls.addView(pillBtn("+5", true) { onAdjust(5) })
        mCard.addView(mControls)

        cards.addView(hCard, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply {
            marginEnd = (8f * density).toInt()
        })
        cards.addView(mCard, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.45f))
        wrapper.addView(cards)
        return wrapper
    }

    private fun pillBtn(label: String, enabled: Boolean, onClick: () -> Unit): TextView {
        return ClassicUi.makeChipText(
            context = context,
            text = label,
            textColor = if (enabled) ClassicPalette.TEXT_PRIMARY else ClassicPalette.withAlpha(ClassicPalette.TEXT_SECONDARY, 0.4f),
            fillColor = if (enabled) ClassicPalette.withAlpha(ClassicPalette.TEXT_PRIMARY, 0.08f) else ClassicPalette.PURE_BLACK,
            borderColor = if (enabled) ClassicPalette.SURFACE_BORDER else ClassicPalette.withAlpha(ClassicPalette.SURFACE_BORDER, 0.3f),
            textSizeSp = 11f,
            padH = (7f * density).toInt(),
            padV = (4f * density).toInt(),
            bold = true
        ).apply {
            isEnabled = enabled
            setOnClickListener { if (enabled) onClick() }
        }
    }
}

/**
 * Calm AMOLED Quick Notification Sheet opened when tapping any notification badge chip.
 */
class ClassicNotificationSheet(
    context: Context,
    private val onOpenEntry: (ClassicNotificationEntry?, String) -> Unit,
    private val onDismissEntry: (ClassicNotificationEntry) -> Unit,
    private val onClearAllForApp: (String) -> Unit,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val contentCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(contentCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val cardFrame = FrameLayout(context)

    init {
        setBackgroundColor(ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, 0.78f))
        setOnClickListener { onDismiss() }

        val maxW = (500f * density).toInt()
        val pad = (18f * density).toInt()
        cardFrame.setPadding(pad, (14f * density).toInt(), pad, (14f * density).toInt())
        cardFrame.setOnClickListener { /* absorb */ }
        cardFrame.addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val lp = LayoutParams(
            minOf(resources.displayMetrics.widthPixels - (32f * density).toInt(), maxW),
            LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        addView(cardFrame, lp)
    }

    fun bind(
        group: ClassicNotificationGroup,
        strings: ClassicStrings,
        palette: ClassicPalette,
        isKeyguardLocked: Boolean
    ) {
        val accent = palette.accentColor
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)
        cardFrame.background = ClassicUi.roundedBox(
            fillColor = if (palette.isNight) palette.cardBg else ClassicPalette.SURFACE_DARK,
            strokeColor = palette.cardBorder,
            strokeWidthPx = strokePx,
            radiusPx = 22f * density
        )

        contentCol.removeAllViews()

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(context).apply {
            text = group.appName
            setTextColor(palette.primaryText)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(context).apply {
            text = String.format(Locale.US, strings.notificationsSummaryFormat, group.count)
            setTextColor(accent)
            textSize = 11.5f
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(ClassicUi.makeChipText(
            context, strings.closeBtn, palette.secondaryText,
            ClassicPalette.SURFACE_CARD, palette.cardBorder,
            11.5f, (11f * density).toInt(), (5f * density).toInt()
        ).apply { setOnClickListener { onDismiss() } })
        contentCol.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10f * density).toInt() })

        if (isKeyguardLocked) {
            contentCol.addView(TextView(context).apply {
                text = strings.notifLockedHint
                setTextColor(palette.secondaryText)
                textSize = 12.5f
                setPadding(0, (8f * density).toInt(), 0, (12f * density).toInt())
            })
        } else {
            group.entries.forEach { entry ->
                val itemCard = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((12f * density).toInt(), (9f * density).toInt(), (10f * density).toInt(), (9f * density).toInt())
                    background = ClassicUi.roundedBox(ClassicPalette.SURFACE_CARD, palette.cardBorder, strokePx, 14f * density)
                    setOnClickListener { onOpenEntry(entry, group.packageName) }
                }
                val txtCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                txtCol.addView(TextView(context).apply {
                    text = entry.title.ifBlank { group.appName }
                    setTextColor(palette.primaryText)
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                if (entry.text.isNotBlank()) {
                    txtCol.addView(TextView(context).apply {
                        text = entry.text
                        setTextColor(palette.secondaryText)
                        textSize = 11.5f
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    })
                }
                itemCard.addView(txtCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8f * density).toInt()
                })
                itemCard.addView(ClassicUi.makeChipText(
                    context, strings.notifClearBtn, palette.secondaryText,
                    ClassicPalette.PURE_BLACK, palette.cardBorder,
                    10.5f, (8f * density).toInt(), (4f * density).toInt()
                ).apply { setOnClickListener { onDismissEntry(entry) } })
                contentCol.addView(itemCard, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8f * density).toInt() })
            }
        }

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, (4f * density).toInt(), 0, 0)
        }
        footer.addView(ClassicUi.makeChipText(
            context, strings.notifClearAllBtn, palette.secondaryText,
            ClassicPalette.SURFACE_CARD, palette.cardBorder,
            11.5f, (12f * density).toInt(), (7f * density).toInt()
        ).apply { setOnClickListener { onClearAllForApp(group.packageName) } }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (8f * density).toInt() })
        footer.addView(ClassicUi.makeChipText(
            context, strings.notifOpenBtn, ClassicPalette.PURE_BLACK,
            accent, accent, 11.5f, (14f * density).toInt(), (7f * density).toInt(), true
        ).apply { setOnClickListener { onOpenEntry(group.entries.firstOrNull(), group.packageName) } })
        contentCol.addView(footer)
    }
}

/**
 * Clean first-launch AMOLED welcome & optional permission card.
 */
class ClassicOnboardingOverlay(
    context: Context,
    private val onSelectLanguage: (ClassicLanguage) -> Unit,
    private val onOpenNotificationSettings: () -> Unit,
    private val onOpenDreamSettings: () -> Unit,
    private val onComplete: () -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val contentCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(contentCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val cardFrame = FrameLayout(context)

    init {
        setBackgroundColor(ClassicPalette.withAlpha(ClassicPalette.PURE_BLACK, 0.88f))
        val maxW = (500f * density).toInt()
        val pad = (20f * density).toInt()
        cardFrame.setPadding(pad, (16f * density).toInt(), pad, (16f * density).toInt())
        cardFrame.addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(cardFrame, LayoutParams(
            minOf(resources.displayMetrics.widthPixels - (32f * density).toInt(), maxW),
            LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
    }

    fun bind(settings: ClassicSettings, hasNotifPermission: Boolean) {
        val strings = ClassicStringsProvider.forLanguage(settings.language)
        val accent = settings.resolvedAccentColorInt
        val strokePx = (1f * density).roundToInt().coerceAtLeast(1)

        cardFrame.background = ClassicUi.roundedBox(
            fillColor = ClassicPalette.SURFACE_DARK,
            strokeColor = ClassicPalette.SURFACE_BORDER,
            strokeWidthPx = strokePx,
            radiusPx = 24f * density
        )

        contentCol.removeAllViews()
        contentCol.addView(TextView(context).apply {
            text = strings.onboardingTitle
            setTextColor(ClassicPalette.TEXT_PRIMARY)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
        })
        contentCol.addView(TextView(context).apply {
            text = strings.onboardingSubtitle
            setTextColor(ClassicPalette.TEXT_SECONDARY)
            textSize = 12.5f
            setPadding(0, (4f * density).toInt(), 0, (12f * density).toInt())
        })

        // Language chips
        val langRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        ClassicLanguage.entries.forEach { lang ->
            val selected = lang == settings.language
            langRow.addView(ClassicUi.makeChipText(
                context, lang.badge,
                if (selected) accent else ClassicPalette.TEXT_SECONDARY,
                if (selected) ClassicPalette.withAlpha(accent, 0.18f) else ClassicPalette.SURFACE_CARD,
                if (selected) accent else ClassicPalette.SURFACE_BORDER,
                12f, (16f * density).toInt(), (7f * density).toInt(), selected
            ).apply {
                setOnClickListener { onSelectLanguage(lang) }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8f * density).toInt() })
        }
        contentCol.addView(langRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (12f * density).toInt() })

        // Optional Notification Access & Dream shortcuts
        val notifBtn = ClassicUi.makeChipText(
            context,
            "${strings.notifAccessTitle}: ${if (hasNotifPermission) "OK" else strings.grantPermission}",
            if (hasNotifPermission) ClassicPalette.CHARGING_GREEN else ClassicPalette.TEXT_PRIMARY,
            ClassicPalette.SURFACE_CARD,
            if (hasNotifPermission) ClassicPalette.CHARGING_GREEN else ClassicPalette.SURFACE_BORDER,
            12f, (12f * density).toInt(), (9f * density).toInt(), false
        ).apply { setOnClickListener { onOpenNotificationSettings() } }
        contentCol.addView(notifBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8f * density).toInt() })

        val dreamBtn = ClassicUi.makeChipText(
            context,
            strings.dreamSaverTitle,
            ClassicPalette.TEXT_PRIMARY,
            ClassicPalette.SURFACE_CARD,
            ClassicPalette.SURFACE_BORDER,
            12f, (12f * density).toInt(), (9f * density).toInt(), false
        ).apply { setOnClickListener { onOpenDreamSettings() } }
        contentCol.addView(dreamBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (14f * density).toInt() })

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        footer.addView(ClassicUi.makeChipText(
            context, strings.onboardingSkipBtn, ClassicPalette.TEXT_SECONDARY,
            ClassicPalette.PURE_BLACK, ClassicPalette.SURFACE_BORDER,
            12f, (14f * density).toInt(), (8f * density).toInt()
        ).apply { setOnClickListener { onComplete() } }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = (8f * density).toInt() })

        footer.addView(ClassicUi.makeChipText(
            context, strings.onboardingStartBtn, ClassicPalette.PURE_BLACK,
            accent, accent, 12.5f, (18f * density).toInt(), (9f * density).toInt(), true
        ).apply { setOnClickListener { onComplete() } })
        contentCol.addView(footer)
    }
}
