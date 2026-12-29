package com.amil.treblewave.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amil.treblewave.data.update.AppUpdateUiState
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.ApplyLiquidGlassWindowBlur
import com.amil.treblewave.ui.theme.LiquidGlassDialogOverlayEntry
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassDialogOverlay
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.liquidGlassSheen
import java.io.File
import java.util.Locale

/**
 * Material 3 in-app update card shown automatically on startup (or via Settings) when a newer
 * public release is available on GitHub Releases, displaying the changelog and downloading &
 * installing the new APK directly inside the app.
 */
@Composable
fun UpdateAvailableDialog(
    state: AppUpdateUiState.UpdateAvailable,
    onDownloadClick: () -> Unit,
    onInstallClick: (File) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = LocalAppStrings.current
    val release = state.release
    val formattedChangelog = remember(release.changelog) {
        formatReleaseChangelog(release.changelog)
    }

    val dismissAction: () -> Unit = {
        if (!state.isDownloading) {
            onDismiss()
        }
    }

    val dialogBody: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 22.dp)
        ) {
                // Header: Icon badge + Title + Version pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Download,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.updateAvailableTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = cs.secondaryContainer
                            ) {
                                Text(
                                    text = "v${state.currentVersion} → v${release.versionName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            if (release.apkSizeBytes > 0L) {
                                Text(
                                    text = formatFileSizeMb(release.apkSizeBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Changelog section ("What's new")
                Text(
                    text = strings.updateWhatsNewTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (liquidGlass) {
                        if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                    } else {
                        cs.surfaceContainerLow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp, max = 250.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (formattedChangelog.isEmpty()) {
                            Text(
                                text = release.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        } else {
                            formattedChangelog.forEach { line ->
                                if (line.isHeading) {
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                } else {
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Download Progress Bar
                if (state.isDownloading) {
                    Spacer(modifier = Modifier.height(14.dp))
                    val pct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.labelDownloading} $pct%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        if (state.totalBytes > 0L) {
                            Text(
                                text = "${formatFileSizeMb(state.downloadedBytes)} / ${formatFileSizeMb(state.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (state.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { state.downloadProgress.coerceIn(0f, 1f) },
                            color = cs.primary,
                            trackColor = cs.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            color = cs.primary,
                            trackColor = cs.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                // Install Unknown Apps Permission Guidance
                if (state.needsInstallPermission) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.updateInstallPermissionHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Error Banner
                state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action Row: Later/Cancel  <--->  Download / Install
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = {
                            if (state.isDownloading) {
                                onCancelDownload()
                            } else {
                                onDismiss()
                            }
                        },
                        height = 40.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = if (state.isDownloading) strings.actionCancel else strings.updateActionLater,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    val readyApk = state.downloadedApkFile
                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        enabled = !state.isDownloading,
                        primary = true,
                        onClick = {
                            if (readyApk != null && readyApk.exists()) {
                                onInstallClick(readyApk)
                            } else {
                                onDownloadClick()
                            }
                        },
                        height = 40.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
                    ) {
                        if (state.isDownloading) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.labelDownloading,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else if (readyApk != null && readyApk.exists()) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.updateActionInstall,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.updateActionDownload,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
    }

    val host = LocalLiquidGlassDialogOverlay.current
    if (host != null) {
        val token = remember { Any() }
        SideEffect {
            host.show(
                LiquidGlassDialogOverlayEntry(
                    token = token,
                    minWidth = 280.dp,
                    maxWidth = 440.dp,
                    cornerRadius = 28.dp,
                    dismissOnClickOutside = !state.isDownloading,
                    dismissOnBackPress = !state.isDownloading,
                    onDismissRequest = dismissAction,
                    content = { dialogBody() }
                )
            )
        }
        DisposableEffect(host) {
            onDispose {
                host.dismiss(token)
            }
        }
        return
    }

    Dialog(
        onDismissRequest = dismissAction,
        properties = DialogProperties(
            dismissOnBackPress = !state.isDownloading,
            dismissOnClickOutside = !state.isDownloading,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ApplyLiquidGlassWindowBlur(
            enabled = liquidGlass,
            isDark = isDark,
            blurRadiusPx = 64,
            dimAmount = if (liquidGlass) (if (isDark) 0.56f else 0.40f) else 0.60f
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (liquidGlass) (if (isDark) 0.34f else 0.20f) else 0.60f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissAction
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (liquidGlass) LiquidGlassStyle.dialogFill(cs, isDark) else cs.surfaceContainerHigh,
                tonalElevation = if (liquidGlass) 0.dp else 6.dp,
                shadowElevation = 16.dp,
                border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = isDark) else null,
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 440.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = isDark, strength = 0.85f) else Modifier)
                ) {
                    dialogBody()
                }
            }
        }
    }
}

private data class ChangelogLine(
    val text: String,
    val isHeading: Boolean
)

private fun formatReleaseChangelog(rawBody: String): List<ChangelogLine> {
    if (rawBody.isBlank()) return emptyList()
    val result = mutableListOf<ChangelogLine>()
    for (raw in rawBody.lines()) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed == "---" || trimmed == "***") continue

        val isHeading = trimmed.startsWith("#")
        val cleaned = trimmed
            .trimStart('#')
            .trim()
            .let { line ->
                when {
                    line.startsWith("- ") -> "• ${line.removePrefix("- ").trim()}"
                    line.startsWith("* ") -> "• ${line.removePrefix("* ").trim()}"
                    else -> line
                }
            }
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")

        if (cleaned.isNotEmpty()) {
            result.add(ChangelogLine(text = cleaned, isHeading = isHeading))
        }
    }
    return result
}

private fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
