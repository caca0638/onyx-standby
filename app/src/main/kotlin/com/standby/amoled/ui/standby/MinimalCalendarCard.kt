package com.standby.amoled.ui.standby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.i18n.AppStringsProvider
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.ui.theme.AmoledBlack
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields

@Immutable
data class CalendarMonthGrid(
    val yearMonth: YearMonth,
    val weekdayOrder: List<DayOfWeek>,
    val weeks: List<List<Int?>>
)

/**
 * Pure JVM-testable monthly calendar grid builder.
 * Respects locale-specific first day of week and never allocates during idle frames.
 */
object CalendarGridBuilder {
    fun build(date: LocalDate, firstDayOfWeek: DayOfWeek): CalendarMonthGrid {
        val ym = YearMonth.from(date)
        val weekdayOrder = List(7) { offset -> firstDayOfWeek.plus(offset.toLong()) }
        val firstOfMonth = ym.atDay(1)
        val leadingBlanks = (firstOfMonth.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
        val totalDays = ym.lengthOfMonth()

        val cells = ArrayList<Int?>(leadingBlanks + totalDays + 6)
        repeat(leadingBlanks) { cells.add(null) }
        for (day in 1..totalDays) cells.add(day)
        while (cells.size % 7 != 0) cells.add(null)

        return CalendarMonthGrid(
            yearMonth = ym,
            weekdayOrder = weekdayOrder,
            weeks = cells.chunked(7)
        )
    }
}

/**
 * Calm pure-AMOLED monthly calendar displayed on the right side of the Split page
 * whenever no media session is active. Scales safely across compact (5.4") to large (6.9"+)
 * Android displays and large accessibility font scales without clipping 6-row months.
 */
@Composable
fun MinimalCalendarCard(
    clockState: State<LocalDateTime>,
    palette: StandByPalette,
    isAodDimmed: Boolean,
    hasMediaPermission: Boolean,
    onRequestPermission: () -> Unit,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var cachedDate by remember { mutableStateOf(clockState.value.toLocalDate()) }
    val today = if (isActive) {
        clockState.value.toLocalDate().also { cachedDate = it }
    } else {
        cachedDate
    }
    val locale = strings.language.locale

    val grid = remember(today.year, today.monthValue, strings.language) {
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        CalendarGridBuilder.build(today, firstDay)
    }
    val monthHeader = remember(today.year, today.monthValue, strings.language) {
        today.format(AppStringsProvider.monthYearFormatter(strings.language)).uppercase(locale)
    }
    val weekdayLabels = remember(grid.weekdayOrder, strings.language) {
        grid.weekdayOrder.map { dow ->
            dow.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
                .ifBlank { dow.getDisplayName(TextStyle.NARROW, locale) }
                .uppercase(locale)
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = if (isAodDimmed) AmoledBlack else palette.cardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isAodDimmed) palette.cardBorder.copy(alpha = 0.55f) else palette.cardBorder
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val showPermissionHint = !hasMediaPermission && !isAodDimmed
            val rowCount = grid.weeks.size.coerceAtLeast(5)

            // Reserve space for header + weekday row + optional 1-line link, divide remainder across weeks
            val reservedHeightDp = if (showPermissionHint) 68f else 50f
            val availableGridHeightDp = (maxHeight.value - reservedHeightDp).coerceAtLeast(96f)
            val cellSizeDp = minOf(
                availableGridHeightDp / rowCount,
                (maxWidth.value / 7f)
            ).coerceIn(18f, 34f)

            val headerSp = (12.5f / fontScale.coerceAtMost(1.25f)).coerceIn(10f, 13f)
            val weekdaySp = (10.5f / fontScale.coerceAtMost(1.25f)).coerceIn(8.5f, 11f)
            val daySp = ((cellSizeDp * 0.48f) / fontScale.coerceAtMost(1.25f)).coerceIn(9.5f, 13.5f)
            val badgeSizeDp = (cellSizeDp * 0.88f).coerceIn(18f, 28f)

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Month + Year Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = monthHeader,
                        color = palette.accent,
                        fontSize = headerSp.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = if (isAodDimmed) 0.45f else 0.85f))
                    )
                }

                // Weekday Initials Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    weekdayLabels.forEach { label ->
                        Text(
                            text = label,
                            color = palette.secondaryText.copy(alpha = 0.72f),
                            fontSize = weekdaySp.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Calendar Weeks Grid (5 or 6 rows, never clipped)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    grid.weeks.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            week.forEach { day ->
                                val isToday = day == today.dayOfMonth
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .size(cellSizeDp.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (day != null) {
                                        val todayBg = when {
                                            !isToday -> Color.Transparent
                                            isAodDimmed -> palette.accent.copy(alpha = 0.22f)
                                            else -> palette.accent
                                        }
                                        val dayColor = when {
                                            isToday && isAodDimmed -> palette.accent
                                            isToday -> AmoledBlack
                                            else -> palette.primaryText.copy(
                                                alpha = if (isAodDimmed) 0.65f else 0.86f
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(badgeSizeDp.dp)
                                                .clip(CircleShape)
                                                .background(todayBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = day.toString(),
                                                color = dayColor,
                                                fontSize = daySp.sp,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Whisper-minimal music permission hint when notification access is not granted yet
                if (showPermissionHint) {
                    Text(
                        text = strings.calendarEnableMusicLink,
                        color = palette.secondaryText.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onRequestPermission)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
