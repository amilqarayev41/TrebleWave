package com.amil.treblewave.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.liquidGlassSheen
import com.amil.treblewave.ui.motion.AnimatedEqualizerBars

data class TrackActionHandler(
    val onPlayNext: (Track) -> Unit,
    val onAddToQueue: (Track) -> Unit,
    val onAddToPlaylist: (Track) -> Unit,
    val onGoToArtist: (Track) -> Unit,
    val onGoToAlbum: (Track) -> Unit,
    val onStartRadio: (Track) -> Unit,
    val onShareTrack: (Track) -> Unit
)

val LocalTrackActionHandler = staticCompositionLocalOf<TrackActionHandler?> { null }

/**
 * Material Design 3 2-line track list item with `52.dp` `medium`-shaped artwork,
 * M3 tonal container highlight (`secondaryContainer`) for the active playing track,
 * M3 ripple + haptic long-press, and official M3 `ModalBottomSheet` options menu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TrackListItem(
    track: Track,
    isCurrentTrack: Boolean,
    onTrackClick: (Track) -> Unit,
    onToggleLike: ((Track) -> Unit)? = null,
    onToggleDownload: ((Track) -> Unit)? = null,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null,
    downloadProgress: TrackDownloadProgress? = null,
    isCachedOffline: Boolean = false,
    trackNumber: Int? = null,
    showThumbnail: Boolean = true,
    showDivider: Boolean = false,
    endPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState
    val actionHandler = LocalTrackActionHandler.current
    val haptic = LocalHapticFeedback.current
    var showMenuSheet by remember { mutableStateOf(false) }

    if (showMenuSheet) {
        TrackOptionsBottomSheet(
            track = track,
            effectiveDownloadState = effectiveDownloadState,
            downloadProgress = downloadProgress,
            onDismiss = { showMenuSheet = false },
            onPlayClick = {
                showMenuSheet = false
                onTrackClick(track)
            },
            onPlayNext = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onPlayNext(track)
                }
            },
            onAddToQueue = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onAddToQueue(track)
                }
            },
            onAddToPlaylist = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onAddToPlaylist(track)
                }
            },
            onRemoveFromPlaylist = onRemoveFromPlaylist?.let { callback ->
                {
                    showMenuSheet = false
                    callback(track)
                }
            },
            onToggleLike = onToggleLike?.let { callback ->
                {
                    callback(track)
                    showMenuSheet = false
                }
            },
            onToggleDownload = onToggleDownload?.let { callback ->
                {
                    callback(track)
                    showMenuSheet = false
                }
            },
            onGoToArtist = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onGoToArtist(track)
                }
            },
            onGoToAlbum = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onGoToAlbum(track)
                }
            },
            onStartRadio = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onStartRadio(track)
                }
            },
            onShareTrack = actionHandler?.let { handler ->
                {
                    showMenuSheet = false
                    handler.onShareTrack(track)
                }
            }
        )
    }

    val cs = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { onTrackClick(track) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showMenuSheet = true
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = endPadding, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumber != null) {
                Text(
                    text = trackNumber.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isCurrentTrack) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.width(28.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            if (showThumbnail) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    ArtworkImage(
                        videoId = track.videoId,
                        thumbnailUrl = track.thumbnailUrl,
                        contentDescription = track.title,
                        cornerRadius = 12.dp,
                        targetSizePx = 256,
                        modifier = Modifier.size(52.dp)
                    )
                    if (isCurrentTrack) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .background(Color.Black.copy(alpha = 0.48f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedEqualizerBars(
                                color = Color.White,
                                barWidth = 3.2.dp,
                                maxHeight = 18.dp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrentTrack) cs.primary else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
                val subtitle = buildList {
                    add(track.cleanArtist)
                    if (!track.isLocalFile) {
                        when (effectiveDownloadState) {
                            DownloadState.DOWNLOADING -> {
                                val pct = downloadProgress?.percentDownloaded?.toInt() ?: 0
                                if (pct > 0) add("${strings.labelDownloading.removeSuffix("...")} $pct%") else add(strings.labelDownloading)
                            }
                            DownloadState.DOWNLOADED -> add(strings.labelOffline)
                            DownloadState.FAILED -> add(strings.labelDownloadFailed)
                            DownloadState.NOT_DOWNLOADED -> {
                                if (isCachedOffline) add(strings.labelCached)
                            }
                        }
                    }
                }.joinToString(" • ")

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit) {
                        ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (!track.isLocalFile && effectiveDownloadState == DownloadState.FAILED) {
                            cs.error
                        } else {
                            cs.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!track.isLocalFile) {
                when (effectiveDownloadState) {
                    DownloadState.DOWNLOADING -> {
                        val pct = (downloadProgress?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(start = 2.dp, end = 6.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (pct > 1f) {
                                    CircularProgressIndicator(
                                        progress = { (pct / 100f).coerceIn(0.05f, 1f) },
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = cs.primary,
                                        trackColor = cs.surfaceContainerHighest
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = cs.primary
                                    )
                                }
                            }
                            if (pct >= 1f) {
                                Text(
                                    text = "${pct.toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.primary
                                )
                            }
                        }
                    }

                    DownloadState.DOWNLOADED -> {
                        Icon(
                            imageVector = MaterialSymbolsRounded.DownloadDone,
                            contentDescription = "Downloaded offline",
                            tint = cs.primary,
                            modifier = Modifier
                                .padding(start = 2.dp, end = 6.dp)
                                .size(18.dp)
                        )
                    }

                    else -> Unit
                }
            }

            IconButton(
                onClick = { showMenuSheet = true },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.MoreVert,
                    contentDescription = "Track options",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showDivider && !isCurrentTrack) {
            HorizontalDivider(
                color = cs.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(start = if (showThumbnail) 82.dp else 16.dp, end = 16.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    effectiveDownloadState: DownloadState,
    downloadProgress: TrackDownloadProgress?,
    onDismiss: () -> Unit,
    onPlayClick: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    onToggleDownload: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onSleepTimerClick: (() -> Unit)? = null,
    sleepTimerBadge: String? = null,
    onShareTrack: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val isDark = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
    val liquidGlass = com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 12.dp),
        shape = sheetShape,
        containerColor = if (liquidGlass) {
            com.amil.treblewave.ui.theme.LiquidGlassStyle.sheetFill(cs, isDark)
        } else {
            cs.surfaceContainerLow
        },
        contentColor = cs.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        com.amil.treblewave.ui.theme.ApplyLiquidGlassWindowBlur(
            enabled = liquidGlass,
            isDark = isDark
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (liquidGlass) {
                        Modifier.liquidGlassSheen(isDark = isDark, strength = 0.65f)
                    } else {
                        Modifier
                    }
                )
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 12.dp,
                    targetSizePx = 256,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (track.isExplicit) {
                            ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                        }
                        Text(
                            text = listOfNotNull(
                                track.cleanArtist,
                                track.cleanAlbum,
                                track.formattedDuration
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(
                color = cs.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            if (onPlayClick != null) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.PlayArrow,
                    label = strings.actionPlay,
                    onClick = onPlayClick
                )
            }

            if (onPlayNext != null) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.PlaylistPlay,
                    label = strings.menuPlayNext,
                    onClick = onPlayNext
                )
            }

            if (onAddToQueue != null) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.QueueMusic,
                    label = strings.menuAddToQueue,
                    onClick = onAddToQueue
                )
            }

            if (onStartRadio != null && !track.isLocalFile) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.Radio,
                    label = strings.menuStartRadio,
                    onClick = onStartRadio
                )
            }

            if (onToggleLike != null && !track.isLocalFile) {
                SheetOptionRow(
                    icon = if (track.isLiked) MaterialSymbolsRounded.FavoriteFilled else MaterialSymbolsRounded.Favorite,
                    label = if (track.isLiked) strings.menuRemoveFromLiked else strings.menuAddToLiked,
                    tint = if (track.isLiked) cs.primary else cs.onSurface,
                    onClick = onToggleLike
                )
            }

            if (onAddToPlaylist != null && !track.isLocalFile) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.PlaylistAdd,
                    label = strings.menuAddToPlaylist,
                    onClick = onAddToPlaylist
                )
            }

            if (onRemoveFromPlaylist != null) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.Delete,
                    label = strings.menuRemoveFromPlaylist,
                    tint = cs.error,
                    onClick = onRemoveFromPlaylist
                )
            }

            if (onToggleDownload != null && !track.isLocalFile) {
                val downloadLabel = when (effectiveDownloadState) {
                    DownloadState.NOT_DOWNLOADED -> strings.menuDownload
                    DownloadState.DOWNLOADING -> {
                        val pct = downloadProgress?.percentDownloaded?.toInt() ?: 0
                        "${strings.labelDownloading.removeSuffix("...")} ($pct%)"
                    }
                    DownloadState.DOWNLOADED -> strings.menuRemoveDownload
                    DownloadState.FAILED -> strings.actionRetry
                }
                val downloadIcon = when (effectiveDownloadState) {
                    DownloadState.DOWNLOADED -> MaterialSymbolsRounded.DownloadDone
                    else -> MaterialSymbolsRounded.Download
                }
                SheetOptionRow(
                    icon = downloadIcon,
                    label = downloadLabel,
                    tint = if (effectiveDownloadState == DownloadState.DOWNLOADED) cs.primary else cs.onSurface,
                    onClick = onToggleDownload
                )
            }

            if (onSleepTimerClick != null) {
                val timerText = if (!sleepTimerBadge.isNullOrBlank()) {
                    "${strings.menuSleepTimer} • $sleepTimerBadge"
                } else {
                    strings.menuSleepTimer
                }
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.Bedtime,
                    label = timerText,
                    onClick = onSleepTimerClick
                )
            }

            if (onGoToArtist != null && !track.isLocalFile && !track.artist.equals("Unknown Artist", ignoreCase = true)) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.Person,
                    label = strings.menuGoToArtist,
                    onClick = onGoToArtist
                )
            }

            if (onGoToAlbum != null && !track.isLocalFile) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.Album,
                    label = strings.menuGoToAlbum,
                    onClick = onGoToAlbum
                )
            }

            if (onShareTrack != null && !track.isLocalFile) {
                SheetOptionRow(
                    icon = MaterialSymbolsRounded.Share,
                    label = strings.menuShare,
                    onClick = onShareTrack
                )
            }
        }
    }
}

@Composable
private fun SheetOptionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
