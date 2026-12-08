package com.standby.amoled.ui.standby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.standby.amoled.i18n.LocalStrings
import com.standby.amoled.system.AppUpdateUiState
import com.standby.amoled.system.UpdateErrorKind
import com.standby.amoled.system.UpdateReleaseInfo
import com.standby.amoled.ui.theme.AmoledBlack
import com.standby.amoled.ui.theme.SurfaceCard
import com.standby.amoled.ui.theme.SurfaceCardBorder
import com.standby.amoled.ui.theme.SurfaceDark
import com.standby.amoled.ui.theme.TextPrimary
import com.standby.amoled.ui.theme.TextSecondary

/**
 * Calm AMOLED self-update modal surfaced when a newer verified GitHub release exists.
 */
@Composable
fun UpdatePromptOverlay(
    state: AppUpdateUiState,
    currentVersion: String,
    accent: Color,
    onUpdateNow: (UpdateReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
    onSkipUntilNextVersion: (String) -> Unit,
    onGrantInstallPermission: () -> Unit,
    onReopenInstaller: () -> Unit = {},
    onCancel: () -> Unit
) {
    val strings = LocalStrings.current
    val release = when (state) {
        is AppUpdateUiState.Available -> state.release
        is AppUpdateUiState.Downloading -> state.release
        is AppUpdateUiState.Verifying -> state.release
        is AppUpdateUiState.NeedsInstallPermission -> state.release
        is AppUpdateUiState.ReadyToInstall -> state.release
        is AppUpdateUiState.Error -> state.release
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .displayCutoutPadding()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .widthIn(max = 460.dp)
                .heightIn(max = 360.dp),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (state is AppUpdateUiState.NeedsInstallPermission) {
                                strings.updatePermissionTitle
                            } else {
                                strings.updateDialogTitle
                            },
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (release != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AmoledBlack,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "v$currentVersion → v${release.versionName}",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                when (state) {
                    is AppUpdateUiState.Available -> {
                        if (state.release.releaseNotes.isNotBlank()) {
                            Text(
                                text = state.release.releaseNotes,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }

                        FilledTonalButton(
                            onClick = { onUpdateNow(state.release) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accent.copy(alpha = 0.22f),
                                contentColor = accent
                            )
                        ) {
                            Text(
                                text = strings.updateNowBtn,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = strings.updateDismissBtn,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = { onSkipUntilNextVersion(state.release.versionName) }) {
                                Text(
                                    text = strings.updateSkipVersionBtn,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.updateDownloadingLabel,
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                            Text(
                                text = strings.formatPercent(state.progressPercent),
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                            color = accent,
                            trackColor = SurfaceDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onCancel) {
                                Text(
                                    text = strings.updateCancelBtn,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.Verifying -> {
                        Text(
                            text = strings.updateVerifyingLabel,
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                        LinearProgressIndicator(
                            color = accent,
                            trackColor = SurfaceDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        Text(
                            text = strings.updateInstallingLabel,
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                        LinearProgressIndicator(
                            progress = { 1f },
                            color = accent,
                            trackColor = SurfaceDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        FilledTonalButton(
                            onClick = onReopenInstaller,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accent.copy(alpha = 0.22f),
                                contentColor = accent
                            )
                        ) {
                            Text(
                                text = strings.updateReopenInstallerBtn,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = strings.updateCloseBtn,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.NeedsInstallPermission -> {
                        Text(
                            text = strings.updatePermissionBody,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        FilledTonalButton(
                            onClick = onGrantInstallPermission,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accent.copy(alpha = 0.22f),
                                contentColor = accent
                            )
                        ) {
                            Text(
                                text = strings.updatePermissionBtn,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = strings.updateCloseBtn,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        val errorText = when (state.messageKey) {
                            UpdateErrorKind.NETWORK -> strings.updateErrorNetwork
                            UpdateErrorKind.VERIFICATION_FAILED -> strings.updateErrorVerify
                            UpdateErrorKind.INSTALL_FAILED -> strings.updateErrorInstall
                        }
                        Text(
                            text = errorText,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = strings.updateCloseBtn,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            if (state.release != null) {
                                FilledTonalButton(
                                    onClick = { onUpdateNow(state.release) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accent.copy(alpha = 0.22f),
                                        contentColor = accent
                                    )
                                ) {
                                    Text(
                                        text = strings.updateRetryBtn,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
}
