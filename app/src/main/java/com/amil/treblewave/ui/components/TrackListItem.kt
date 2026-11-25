package com.amil.treblewave.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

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

@OptIn(ExperimentalMaterial3Api::class)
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
    modifier: Modifier = Modifier
) {
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState
    val actionHandler = LocalTrackActionHandler.current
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onTrackClick(track) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumber != null) {
                Text(
                    text = trackNumber.toString(),
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrentTrack) {
                        TrebleWaveColors.White
                    } else {
                        TrebleWaveColors.Gray80
                    },
                    modifier = Modifier.width(26.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            if (showThumbnail) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 10.dp,
                    targetSizePx = 512,
                    modifier = Modifier.size(48.dp)
                )

                Spacer(modifier = Modifier.width(14.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCurrentTrack) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Currently playing",
                            tint = TrebleWaveColors.White,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = track.title,
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val subtitle = buildList {
                    add(track.cleanArtist)
                    when (effectiveDownloadState) {
                        DownloadState.DOWNLOADING -> {
                            val pct = downloadProgress?.percentDownloaded?.toInt() ?: 0
                            if (pct > 0) add("Downloading $pct%") else add("Downloading...")
                        }
                        DownloadState.DOWNLOADED -> add("Offline")
                        DownloadState.FAILED -> add("Download failed")
                        DownloadState.NOT_DOWNLOADED -> {
                            if (isCachedOffline) add("Cached")
                        }
                    }
                }.joinToString(" • ")

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit) {
                        ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                    }
                    Text(
                        text = subtitle,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = if (effectiveDownloadState == DownloadState.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            TrebleWaveColors.Gray80
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when (effectiveDownloadState) {
                DownloadState.DOWNLOADING -> {
                    val pct = (downloadProgress?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (pct > 1f) {
                                CircularProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = TrebleWaveColors.White,
                                    trackColor = TrebleWaveColors.Gray40
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = TrebleWaveColors.White
                                )
                            }
                        }
                        if (pct >= 1f) {
                            Text(
                                text = "${pct.toInt()}%",
                                fontFamily = InterFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White
                            )
                        }
                    }
                }

                DownloadState.DOWNLOADED -> {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded offline",
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(16.dp)
                    )
                }

                else -> Unit
            }

            IconButton(
                onClick = { showMenuSheet = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(color = TrebleWaveColors.Gray20)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TrebleWaveColors.Gray20,
        contentColor = TrebleWaveColors.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 10.dp,
                    targetSizePx = 512,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White,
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
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            color = TrebleWaveColors.Gray80,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = TrebleWaveColors.Gray40)
            Spacer(modifier = Modifier.height(4.dp))

            if (onPlayClick != null) {
                SheetOptionRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play song",
                    onClick = onPlayClick
                )
            }

            if (onPlayNext != null) {
                SheetOptionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = "Play next",
                    onClick = onPlayNext
                )
            }

            if (onAddToQueue != null) {
                SheetOptionRow(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Add to queue",
                    onClick = onAddToQueue
                )
            }

            if (onStartRadio != null) {
                SheetOptionRow(
                    icon = Icons.Rounded.Radio,
                    label = "Start radio",
                    onClick = onStartRadio
                )
            }

            if (onToggleLike != null) {
                SheetOptionRow(
                    icon = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (track.isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                    onClick = onToggleLike
                )
            }

            if (onAddToPlaylist != null) {
                SheetOptionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Add to playlist",
                    onClick = onAddToPlaylist
                )
            }

            if (onRemoveFromPlaylist != null) {
                SheetOptionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Remove from playlist",
                    onClick = onRemoveFromPlaylist
                )
            }

            if (onToggleDownload != null) {
                val downloadLabel = when (effectiveDownloadState) {
                    DownloadState.NOT_DOWNLOADED -> "Download for offline listening"
                    DownloadState.DOWNLOADING -> {
                        val pct = downloadProgress?.percentDownloaded?.toInt() ?: 0
                        "Downloading ($pct%) — Tap to cancel"
                    }
                    DownloadState.DOWNLOADED -> "Remove offline download"
                    DownloadState.FAILED -> "Retry offline download"
                }
                val downloadIcon = when (effectiveDownloadState) {
                    DownloadState.DOWNLOADED -> Icons.Rounded.DownloadDone
                    else -> Icons.Rounded.Download
                }
                SheetOptionRow(
                    icon = downloadIcon,
                    label = downloadLabel,
                    onClick = onToggleDownload
                )
            }

            if (onSleepTimerClick != null) {
                val timerText = if (!sleepTimerBadge.isNullOrBlank()) {
                    "Sleep timer • $sleepTimerBadge"
                } else {
                    "Sleep timer"
                }
                SheetOptionRow(
                    icon = Icons.Rounded.Bedtime,
                    label = timerText,
                    onClick = onSleepTimerClick
                )
            }

            if (onGoToArtist != null && !track.artist.equals("Unknown Artist", ignoreCase = true)) {
                SheetOptionRow(
                    icon = Icons.Rounded.Person,
                    label = "Go to artist",
                    onClick = onGoToArtist
                )
            }

            if (onGoToAlbum != null) {
                SheetOptionRow(
                    icon = Icons.Rounded.Album,
                    label = "Go to album",
                    onClick = onGoToAlbum
                )
            }

            if (onShareTrack != null) {
                SheetOptionRow(
                    icon = Icons.Rounded.Share,
                    label = "Share",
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
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TrebleWaveColors.White,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = TrebleWaveColors.White
        )
    }
}
