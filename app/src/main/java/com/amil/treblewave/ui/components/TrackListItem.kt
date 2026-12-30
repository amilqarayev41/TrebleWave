package com.amil.treblewave.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.AnimatedEqualizerBars
import com.amil.treblewave.ui.theme.LiquidGlassAnchoredDropdownMenu
import com.amil.treblewave.ui.theme.LiquidGlassDropdownMenuCard
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import kotlinx.coroutines.launch
import kotlin.math.abs

data class TrackActionHandler(
    val onPlayNext: (Track) -> Unit,
    val onAddToQueue: (Track) -> Unit,
    val onPlayNextTracks: (List<Track>, String) -> Unit = { _, _ -> },
    val onAddTracksToQueue: (List<Track>, String) -> Unit = { _, _ -> },
    val onAddToPlaylist: (Track) -> Unit,
    val onGoToArtist: (Track) -> Unit,
    val onGoToAlbum: (Track) -> Unit,
    val onStartRadio: (Track) -> Unit,
    val onShareTrack: (Track) -> Unit,
    val onShowSongInfo: (Track) -> Unit = {}
)

val LocalTrackActionHandler = staticCompositionLocalOf<TrackActionHandler?> { null }

/**
 * Material Design 3 2-line track list item with `52.dp` artwork, active playing visualizer overlay,
 * haptic long-press, and anchored Liquid Glass `DropdownMenu` options menu.
 */
@OptIn(ExperimentalFoundationApi::class)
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
    titleFontWeight: FontWeight? = null,
    endPadding: Dp = 4.dp,
    modifier: Modifier = Modifier
) {
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState
    val actionHandler = LocalTrackActionHandler.current
    val haptic = LocalHapticFeedback.current
    var showMenuDropdown by remember { mutableStateOf(false) }
    var showPeekMenu by remember { mutableStateOf(false) }
    val rowBoundsHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }

    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowBoundsHolder.value = it.boundsInWindow() }
            .combinedClickable(
                onClick = { onTrackClick(track) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showPeekMenu = true
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = endPadding,
                    top = if (showThumbnail) 8.dp else 10.dp,
                    bottom = if (showThumbnail) 8.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumber != null) {
                Box(
                    modifier = Modifier.width(28.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (!showThumbnail && isCurrentTrack) {
                        AnimatedEqualizerBars(
                            color = cs.primary,
                            barWidth = 2.8.dp,
                            maxHeight = 15.dp
                        )
                    } else {
                        Text(
                            text = trackNumber.toString(),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isCurrentTrack) cs.primary else cs.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(if (showThumbnail) 6.dp else 10.dp))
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
                val baseTitleStyle = if (titleFontWeight != null) {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = titleFontWeight)
                } else {
                    MaterialTheme.typography.titleMedium
                }
                if (isCurrentTrack) {
                    Text(
                        text = track.title,
                        style = baseTitleStyle,
                        color = cs.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {}
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1200,
                                repeatDelayMillis = 2000,
                                spacing = MarqueeSpacing(36.dp),
                                velocity = 36.dp
                            )
                    )
                } else {
                    Text(
                        text = track.title,
                        style = baseTitleStyle,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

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
                            DownloadState.FAILED -> {
                                val reason = downloadProgress?.failureReason?.takeIf { it.isNotBlank() }
                                if (reason != null) {
                                    add("${strings.labelDownloadFailed} ($reason)")
                                } else {
                                    add(strings.labelDownloadFailed)
                                }
                            }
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
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier
                                .padding(start = 2.dp, end = 4.dp)
                                .size(18.dp)
                        )
                    }

                    else -> Unit
                }
            }

            val menuAnchorHolder = remember { com.amil.treblewave.ui.theme.BoundsHolder() }
            Box(
                modifier = Modifier.onGloballyPositioned { menuAnchorHolder.value = it.boundsInWindow() }
            ) {
                IconButton(
                    onClick = { showMenuDropdown = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.MoreVert,
                        contentDescription = "Track options",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                LiquidGlassAnchoredDropdownMenu(
                    expanded = showMenuDropdown,
                    onDismissRequest = { showMenuDropdown = false },
                    anchorBoundsInWindow = menuAnchorHolder.value,
                    minWidth = 236.dp,
                    maxWidth = 284.dp,
                    maxHeight = 450.dp
                ) {
                    TrackOptionsDropdownItems(
                        track = track,
                        effectiveDownloadState = effectiveDownloadState,
                        downloadProgress = downloadProgress,
                        onPlayClick = {
                            showMenuDropdown = false
                            onTrackClick(track)
                        },
                        onPlayNext = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onPlayNext(track)
                            }
                        },
                        onAddToQueue = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onAddToQueue(track)
                            }
                        },
                        onAddToPlaylist = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onAddToPlaylist(track)
                            }
                        },
                        onRemoveFromPlaylist = onRemoveFromPlaylist?.let { callback ->
                            {
                                showMenuDropdown = false
                                callback(track)
                            }
                        },
                        onToggleLike = onToggleLike?.let { callback ->
                            {
                                showMenuDropdown = false
                                callback(track)
                            }
                        },
                        onToggleDownload = onToggleDownload?.let { callback ->
                            {
                                showMenuDropdown = false
                                callback(track)
                            }
                        },
                        onGoToArtist = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onGoToArtist(track)
                            }
                        },
                        onGoToAlbum = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onGoToAlbum(track)
                            }
                        },
                        onStartRadio = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onStartRadio(track)
                            }
                        },
                        onShareTrack = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onShareTrack(track)
                            }
                        },
                        onShowSongInfo = actionHandler?.let { handler ->
                            {
                                showMenuDropdown = false
                                handler.onShowSongInfo(track)
                            }
                        }
                    )
                }
            }
        }

        if (showDivider && !isCurrentTrack) {
            HorizontalDivider(
                color = cs.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(start = if (showThumbnail) 82.dp else 16.dp, end = 16.dp)
            )
        }
    }

    if (showPeekMenu) {
        TrackOptionsBottomSheet(
            track = track,
            effectiveDownloadState = effectiveDownloadState,
            downloadProgress = downloadProgress,
            anchorBoundsInWindow = rowBoundsHolder.value,
            isPeekMenu = true,
            onDismiss = { showPeekMenu = false },
            onPlayClick = {
                showPeekMenu = false
                onTrackClick(track)
            },
            onPlayNext = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onPlayNext(track)
                }
            },
            onAddToQueue = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onAddToQueue(track)
                }
            },
            onAddToPlaylist = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onAddToPlaylist(track)
                }
            },
            onRemoveFromPlaylist = onRemoveFromPlaylist?.let { callback ->
                {
                    showPeekMenu = false
                    callback(track)
                }
            },
            onToggleLike = onToggleLike?.let { callback ->
                {
                    showPeekMenu = false
                    callback(track)
                }
            },
            onToggleDownload = onToggleDownload?.let { callback ->
                {
                    showPeekMenu = false
                    callback(track)
                }
            },
            onGoToArtist = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onGoToArtist(track)
                }
            },
            onGoToAlbum = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onGoToAlbum(track)
                }
            },
            onStartRadio = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onStartRadio(track)
                }
            },
            onShareTrack = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onShareTrack(track)
                }
            },
            onShowSongInfo = actionHandler?.let { handler ->
                {
                    showPeekMenu = false
                    handler.onShowSongInfo(track)
                }
            }
        )
    }
}

@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    effectiveDownloadState: DownloadState,
    downloadProgress: TrackDownloadProgress?,
    anchorBoundsInWindow: Rect? = null,
    isPeekMenu: Boolean = false,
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
    autoplayEnabled: Boolean = false,
    onToggleAutoplay: (() -> Unit)? = null,
    onSleepTimerClick: (() -> Unit)? = null,
    sleepTimerBadge: String? = null,
    abLoopLabel: String? = null,
    onAbLoopClick: (() -> Unit)? = null,
    onShareTrack: (() -> Unit)? = null,
    onShowSongInfo: (() -> Unit)? = null
) {
    if (isPeekMenu) {
        val isDark = LocalIsDarkTheme.current
        val primaryTextColor = if (isDark) Color.White else Color.Black
        val secondaryTextColor = if (isDark) Color.White.copy(alpha = 0.70f) else Color.Black.copy(alpha = 0.65f)
        val subtitleLine = buildList {
            add(track.cleanArtist)
            track.album?.takeIf { it.isNotBlank() && !it.equals(track.title, ignoreCase = true) }?.let { add(it) }
        }.joinToString(" • ")

        com.amil.treblewave.ui.theme.LiquidGlassPeekContextMenu(
            onDismissRequest = onDismiss,
            anchorBoundsInWindow = anchorBoundsInWindow,
            minWidth = 252.dp,
            maxWidth = 304.dp,
            peekHeader = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onPlayClick != null) {
                                Modifier.clickable(onClick = onPlayClick)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = track.videoId,
                        thumbnailUrl = track.thumbnailUrl,
                        contentDescription = track.title,
                        cornerRadius = 12.dp,
                        targetSizePx = 256,
                        modifier = Modifier.size(58.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (track.isExplicit) {
                                ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                            }
                            Text(
                                text = subtitleLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        ) {
            TrackOptionsDropdownItems(
                track = track,
                effectiveDownloadState = effectiveDownloadState,
                downloadProgress = downloadProgress,
                onPlayClick = onPlayClick,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onRemoveFromPlaylist = onRemoveFromPlaylist,
                onToggleLike = onToggleLike,
                onToggleDownload = onToggleDownload,
                onGoToArtist = onGoToArtist,
                onGoToAlbum = onGoToAlbum,
                onStartRadio = onStartRadio,
                autoplayEnabled = autoplayEnabled,
                onToggleAutoplay = onToggleAutoplay,
                onSleepTimerClick = onSleepTimerClick,
                sleepTimerBadge = sleepTimerBadge,
                abLoopLabel = abLoopLabel,
                onAbLoopClick = onAbLoopClick,
                onShareTrack = onShareTrack,
                onShowSongInfo = onShowSongInfo
            )
        }
        return
    }

    LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismiss,
        anchorBoundsInWindow = anchorBoundsInWindow,
        alignment = Alignment.Center,
        minWidth = 248.dp,
        maxWidth = 304.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            TrackOptionsDropdownItems(
                track = track,
                effectiveDownloadState = effectiveDownloadState,
                downloadProgress = downloadProgress,
                onPlayClick = onPlayClick,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onRemoveFromPlaylist = onRemoveFromPlaylist,
                onToggleLike = onToggleLike,
                onToggleDownload = onToggleDownload,
                onGoToArtist = onGoToArtist,
                onGoToAlbum = onGoToAlbum,
                onStartRadio = onStartRadio,
                autoplayEnabled = autoplayEnabled,
                onToggleAutoplay = onToggleAutoplay,
                onSleepTimerClick = onSleepTimerClick,
                sleepTimerBadge = sleepTimerBadge,
                abLoopLabel = abLoopLabel,
                onAbLoopClick = onAbLoopClick,
                onShareTrack = onShareTrack,
                onShowSongInfo = onShowSongInfo
            )
        }
    }
}

@Composable
private fun TrackOptionsDropdownItems(
    track: Track,
    effectiveDownloadState: DownloadState,
    downloadProgress: TrackDownloadProgress?,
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
    autoplayEnabled: Boolean = false,
    onToggleAutoplay: (() -> Unit)? = null,
    onSleepTimerClick: (() -> Unit)? = null,
    sleepTimerBadge: String? = null,
    abLoopLabel: String? = null,
    onAbLoopClick: (() -> Unit)? = null,
    onShareTrack: (() -> Unit)? = null,
    onShowSongInfo: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val dropdownItemColor = if (isDark) Color.White else Color.Black
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = track.videoId,
            thumbnailUrl = track.thumbnailUrl,
            contentDescription = track.title,
            cornerRadius = 10.dp,
            targetSizePx = 192,
            modifier = Modifier.size(42.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = dropdownItemColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) {
                    ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                }
                Text(
                    text = listOfNotNull(
                        track.cleanArtist,
                        track.cleanAlbum,
                        track.formattedDuration
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    HorizontalDivider(
        color = cs.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(vertical = 4.dp)
    )

    if (onPlayClick != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.PlayArrow,
            label = strings.actionPlay,
            tint = dropdownItemColor,
            onClick = onPlayClick
        )
    }

    if (onPlayNext != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.PlaylistPlay,
            label = strings.menuPlayNext,
            tint = dropdownItemColor,
            onClick = onPlayNext
        )
    }

    if (onAddToQueue != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.QueueMusic,
            label = strings.menuAddToQueue,
            tint = dropdownItemColor,
            onClick = onAddToQueue
        )
    }

    if (onStartRadio != null && !track.isLocalFile) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Radio,
            label = strings.menuStartRadio,
            tint = dropdownItemColor,
            onClick = onStartRadio
        )
    }

    if (onToggleLike != null && !track.isLocalFile) {
        TrackDropdownRow(
            icon = if (track.isLiked) MaterialSymbolsRounded.FavoriteFilled else MaterialSymbolsRounded.Favorite,
            label = if (track.isLiked) strings.menuRemoveFromLiked else strings.menuAddToLiked,
            tint = dropdownItemColor,
            onClick = onToggleLike
        )
    }

    if (onAddToPlaylist != null && !track.isLocalFile) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.PlaylistAdd,
            label = strings.menuAddToPlaylist,
            tint = dropdownItemColor,
            onClick = onAddToPlaylist
        )
    }

    if (onRemoveFromPlaylist != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Delete,
            label = strings.menuRemoveFromPlaylist,
            tint = dropdownItemColor,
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
        TrackDropdownRow(
            icon = downloadIcon,
            label = downloadLabel,
            tint = dropdownItemColor,
            onClick = onToggleDownload
        )
    }

    if (onToggleAutoplay != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Podcasts,
            label = if (autoplayEnabled) strings.autoplayOn else strings.autoplayOff,
            tint = dropdownItemColor,
            onClick = onToggleAutoplay
        )
    }

    if (onSleepTimerClick != null) {
        val timerText = if (!sleepTimerBadge.isNullOrBlank()) {
            "${strings.menuSleepTimer} • $sleepTimerBadge"
        } else {
            strings.menuSleepTimer
        }
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Moon,
            label = timerText,
            tint = dropdownItemColor,
            onClick = onSleepTimerClick
        )
    }

    if (onAbLoopClick != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.AbLoop,
            label = abLoopLabel ?: strings.abLoopTitle,
            tint = dropdownItemColor,
            onClick = onAbLoopClick
        )
    }

    if (onGoToArtist != null && !track.isLocalFile && !track.artist.equals("Unknown Artist", ignoreCase = true)) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Person,
            label = strings.menuGoToArtist,
            tint = dropdownItemColor,
            onClick = onGoToArtist
        )
    }

    if (onGoToAlbum != null && !track.isLocalFile) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Album,
            label = strings.menuGoToAlbum,
            tint = dropdownItemColor,
            onClick = onGoToAlbum
        )
    }

    if (onShowSongInfo != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Info,
            label = strings.songInfoTitle,
            tint = dropdownItemColor,
            onClick = onShowSongInfo
        )
    }

    if (onShareTrack != null) {
        TrackDropdownRow(
            icon = MaterialSymbolsRounded.Share,
            label = strings.menuShare,
            tint = dropdownItemColor,
            onClick = onShareTrack
        )
    }
}

@Composable
private fun TrackDropdownRow(
    icon: ImageVector,
    label: String,
    tint: Color = if (LocalIsDarkTheme.current) Color.White else Color.Black,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        },
        onClick = onClick
    )
}

/**
 * Smooth axis-locked horizontal swipe wrapper for track rows inside Playlists and Albums:
 * - Swiping right triggers [onSwipeRight] (e.g. Play next) and springs back cleanly
 * - Swiping left triggers [onSwipeLeft] (Remove from user-owned playlist with smooth off-screen exit
 *   when [swipeLeftIsRemove] is true, or Add to playlist with spring-back when false)
 */
@Composable
fun SwipeableTrackRow(
    itemKey: Any,
    onSwipeRight: (() -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    swipeLeftIsRemove: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reducedMotion = com.amil.treblewave.ui.motion.LocalReducedMotion.current

    val offsetX = remember(itemKey) { Animatable(0f) }
    val rowAlpha = remember(itemKey) { Animatable(1f) }
    var rowWidthPx by remember { mutableFloatStateOf(with(density) { 360.dp.toPx() }) }
    var isDismissing by remember(itemKey) { mutableStateOf(false) }

    val triggerThresholdPx = with(density) { 82.dp.toPx() }
    val maxSwipePx = with(density) { 136.dp.toPx() }
    val revealDeadzonePx = with(density) { 6.dp.toPx() }
    val snapBackSpec = remember(reducedMotion) {
        if (reducedMotion) {
            tween<Float>(durationMillis = 0)
        } else {
            tween<Float>(durationMillis = 190, easing = FastOutSlowInEasing)
        }
    }
    val latestOnSwipeRight by rememberUpdatedState(onSwipeRight)
    val latestOnSwipeLeft by rememberUpdatedState(onSwipeLeft)
    val latestLeftIsRemove by rememberUpdatedState(swipeLeftIsRemove)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { sz ->
                if (sz.width > 0) rowWidthPx = sz.width.toFloat()
            }
            .graphicsLayer { alpha = rowAlpha.value }
            .pointerInput(itemKey, onSwipeRight != null, onSwipeLeft != null) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (isDismissing) return@awaitEachGesture
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    var ignored = false
                    var crossedThreshold = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            if (!change.pressed) {
                                if (lockedHorizontal) {
                                    val finalOffset = offsetX.value
                                    when {
                                        finalOffset >= triggerThresholdPx && latestOnSwipeRight != null -> {
                                            latestOnSwipeRight?.invoke()
                                            scope.launch {
                                                offsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = snapBackSpec
                                                )
                                            }
                                        }
                                        finalOffset <= -triggerThresholdPx && latestOnSwipeLeft != null -> {
                                            if (latestLeftIsRemove) {
                                                isDismissing = true
                                                scope.launch {
                                                    val dur = if (reducedMotion) 0 else 190
                                                    launch {
                                                        rowAlpha.animateTo(0f, tween(dur))
                                                    }
                                                    offsetX.animateTo(
                                                        targetValue = -rowWidthPx,
                                                        animationSpec = tween(
                                                            durationMillis = dur,
                                                            easing = FastOutSlowInEasing
                                                        )
                                                    )
                                                    latestOnSwipeLeft?.invoke()
                                                }
                                            } else {
                                                latestOnSwipeLeft?.invoke()
                                                scope.launch {
                                                    offsetX.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = snapBackSpec
                                                    )
                                                }
                                            }
                                        }
                                        else -> {
                                            scope.launch {
                                                offsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = snapBackSpec
                                                )
                                            }
                                        }
                                    }
                                }
                                break
                            }

                            val delta = change.positionChange()
                            if (delta == Offset.Zero) continue

                            if (!lockedHorizontal && !ignored) {
                                if (change.isConsumed) {
                                    ignored = true
                                    continue
                                }
                                totalDx += delta.x
                                totalDy += delta.y
                                val absDx = abs(totalDx)
                                val absDy = abs(totalDy)
                                if (absDx > touchSlop || absDy > touchSlop) {
                                    val canRight = totalDx > 0f && latestOnSwipeRight != null
                                    val canLeft = totalDx < 0f && latestOnSwipeLeft != null
                                    if (absDx > absDy * 1.25f && (canRight || canLeft)) {
                                        lockedHorizontal = true
                                        change.consume()
                                    } else {
                                        ignored = true
                                    }
                                }
                            } else if (lockedHorizontal) {
                                change.consume()
                                val current = offsetX.value
                                val minX = if (latestOnSwipeLeft != null) -maxSwipePx else 0f
                                val maxX = if (latestOnSwipeRight != null) maxSwipePx else 0f
                                val proposed = current + delta.x
                                val resistance = if (abs(proposed) > triggerThresholdPx) 0.38f else 1f
                                val next = (current + delta.x * resistance).coerceIn(minX, maxX)
                                val nowCrossed = abs(next) >= triggerThresholdPx
                                if (nowCrossed && !crossedThreshold) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                crossedThreshold = nowCrossed
                                scope.launch { offsetX.snapTo(next) }
                            }
                        }
                    } finally {
                        if (lockedHorizontal && !isDismissing && offsetX.value != 0f) {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = snapBackSpec
                                )
                            }
                        }
                    }
                }
            }
    ) {
        val currentOffset = offsetX.value
        val showRightPlayNext = currentOffset > revealDeadzonePx && onSwipeRight != null
        val showLeftAction = currentOffset < -revealDeadzonePx && onSwipeLeft != null
        if (showRightPlayNext || showLeftAction) {
            val isRight = showRightPlayNext
            val effectiveAbs = (abs(currentOffset) - revealDeadzonePx).coerceAtLeast(0f)
            val progress = (effectiveAbs / (triggerThresholdPx - revealDeadzonePx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val actionBg = when {
                isRight -> cs.primaryContainer.copy(alpha = (0.35f + 0.65f * progress).coerceIn(0f, 1f))
                swipeLeftIsRemove -> cs.errorContainer.copy(alpha = (0.40f + 0.60f * progress).coerceIn(0f, 1f))
                else -> cs.secondaryContainer.copy(alpha = (0.35f + 0.65f * progress).coerceIn(0f, 1f))
            }
            val actionTint = when {
                isRight -> cs.onPrimaryContainer
                swipeLeftIsRemove -> cs.onErrorContainer
                else -> cs.onSecondaryContainer
            }
            val actionIcon = when {
                isRight -> MaterialSymbolsRounded.PlaylistPlay
                swipeLeftIsRemove -> MaterialSymbolsRounded.Delete
                else -> MaterialSymbolsRounded.PlaylistAdd
            }
            val actionLabel = when {
                isRight -> strings.menuPlayNext
                swipeLeftIsRemove -> strings.actionDelete
                else -> strings.menuAddToPlaylist
            }
            val iconScale = 0.76f + 0.28f * progress

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(actionBg)
                    .padding(horizontal = 18.dp),
                contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                        alpha = (progress * 1.25f).coerceIn(0f, 1f)
                    }
                ) {
                    if (isRight) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionLabel,
                            tint = actionTint,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = actionTint,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = actionTint,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionLabel,
                            tint = actionTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = currentOffset
                }
        ) {
            content()
        }
    }
}
