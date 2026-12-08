package com.standby.amoled.ui.standby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.i18n.StandByStrings
import com.standby.amoled.media.NotificationBadgeItem
import com.standby.amoled.media.NotificationEntryDetail
import com.standby.amoled.ui.theme.NightPaletteHelper
import com.standby.amoled.ui.theme.SurfaceCard
import com.standby.amoled.ui.theme.SurfaceCardBorder
import com.standby.amoled.ui.theme.SurfaceDark

/**
 * Calm, eye-comfort AMOLED quick notification sheet opened when the user taps a notification badge.
 * Uses deep charcoal surfaces, hairline borders, and quiet text actions (zero bright neon glare).
 * Respects lockscreen privacy: hides message text until unlocked when [isKeyguardLocked] is true.
 */
@Composable
fun NotificationQuickSheet(
    item: NotificationBadgeItem,
    palette: StandByPalette,
    isKeyguardLocked: Boolean,
    onOpenEntry: (NotificationEntryDetail?) -> Unit,
    onDismissEntry: (String) -> Unit,
    onClearAllForApp: () -> Unit,
    onRequestUnlock: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val iconFilter = remember(palette.accent) { ColorFilter.tint(palette.accent.copy(alpha = 0.88f)) }
    val surfaceBg = if (palette.isNight) palette.cardBg else SurfaceDark
    val borderCol = if (palette.isNight) palette.cardBorder else SurfaceCardBorder
    val entryBg = if (palette.isNight) {
        palette.nightTint?.let { NightPaletteHelper.entryBgFrom(it) } ?: Color(0xFF101014)
    } else {
        SurfaceCard
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .displayCutoutPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            color = surfaceBg,
            border = BorderStroke(1.dp, borderCol)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: App monochrome icon + App Name + quiet count + close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (item.icon != null) {
                            Image(
                                bitmap = item.icon,
                                contentDescription = null,
                                colorFilter = iconFilter,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = palette.accent.copy(alpha = 0.88f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column {
                            Text(
                                text = item.appName,
                                color = palette.primaryText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.notificationCountText(item.count),
                                color = palette.secondaryText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onOpenEntry(item.entries.firstOrNull()) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = palette.accent.copy(alpha = 0.90f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.size(5.dp))
                            Text(
                                text = strings.openAction,
                                color = palette.accent.copy(alpha = 0.92f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.closeAction,
                                tint = palette.secondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = borderCol)

                if (isKeyguardLocked) {
                    // Privacy shield while phone is locked
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.secondaryText,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = strings.lockedPrivacyMessage,
                            color = palette.secondaryText,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = onRequestUnlock) {
                            Text(
                                text = strings.unlockToView,
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    val nowMs = System.currentTimeMillis()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item.entries.forEach { entry ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = entryBg,
                                border = BorderStroke(0.8.dp, borderCol),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onOpenEntry(entry) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = entry.title.ifBlank { item.appName },
                                                color = palette.primaryText.copy(alpha = 0.94f),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Text(
                                                text = formatRelativeTime(entry.postTimeMs, nowMs, strings),
                                                color = palette.secondaryText.copy(alpha = 0.75f),
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                        if (entry.text.isNotBlank()) {
                                            Text(
                                                text = entry.text,
                                                color = palette.secondaryText,
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { onDismissEntry(entry.key) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.clearAction,
                                            tint = palette.secondaryText.copy(alpha = 0.72f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Quiet bottom action bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onClearAllForApp) {
                            Text(
                                text = strings.clearAllAction,
                                color = palette.secondaryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatRelativeTime(postTimeMs: Long, nowMs: Long, strings: StandByStrings): String {
    val diffSec = ((nowMs - postTimeMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> strings.timeNow
        diffSec < 3600L -> "${diffSec / 60L} ${strings.timeMinSuffix}"
        diffSec < 86_400L -> "${diffSec / 3600L} ${strings.timeHourSuffix}"
        else -> "${diffSec / 86_400L} ${strings.timeDaySuffix}"
    }
}
