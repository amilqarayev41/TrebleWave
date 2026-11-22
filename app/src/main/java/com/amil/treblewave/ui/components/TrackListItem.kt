package com.amil.treblewave.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track

@Composable
fun TrackListItem(
    track: Track,
    isCurrentTrack: Boolean,
    onTrackClick: (Track) -> Unit,
    onToggleLike: ((Track) -> Unit)? = null,
    onToggleDownload: ((Track) -> Unit)? = null,
    downloadProgress: TrackDownloadProgress? = null,
    trackNumber: Int? = null,
    showThumbnail: Boolean = true,
    modifier: Modifier = Modifier
) {
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onTrackClick(track) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumber != null) {
                Text(
                    text = trackNumber.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrentTrack) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.width(28.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            if (showThumbnail) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.highResThumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 8.dp,
                    targetSizePx = 1080,
                    modifier = Modifier.size(48.dp)
                )

                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCurrentTrack) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Currently playing",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrentTrack) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val subtitle = buildList {
                    add(track.artist)
                    track.album?.takeIf { it.isNotBlank() }?.let { add(it) }
                    track.formattedDuration?.let { add(it) }
                    when (effectiveDownloadState) {
                        DownloadState.DOWNLOADING -> {
                            val pct = downloadProgress?.percentDownloaded?.toInt() ?: 0
                            if (pct > 0) add("Downloading $pct%") else add("Downloading...")
                        }
                        DownloadState.DOWNLOADED -> add("Offline")
                        DownloadState.FAILED -> add("Download failed")
                        DownloadState.NOT_DOWNLOADED -> Unit
                    }
                }.joinToString(" • ")

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (effectiveDownloadState == DownloadState.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onToggleLike != null) {
                IconButton(onClick = { onToggleLike(track) }) {
                    Icon(
                        imageVector = if (track.isLiked) {
                            Icons.Default.Favorite
                        } else {
                            Icons.Default.FavoriteBorder
                        },
                        contentDescription = if (track.isLiked) "Unlike track" else "Like track",
                        tint = if (track.isLiked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            if (onToggleDownload != null) {
                IconButton(onClick = { onToggleDownload(track) }) {
                    when (effectiveDownloadState) {
                        DownloadState.NOT_DOWNLOADED -> {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Download for offline listening",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        DownloadState.DOWNLOADING -> {
                            val pct = downloadProgress?.percentDownloaded ?: 0f
                            if (pct > 0f && pct < 100f) {
                                CircularProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        DownloadState.DOWNLOADED -> {
                            Icon(
                                imageVector = Icons.Default.DownloadDone,
                                contentDescription = "Downloaded (tap to remove)",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        DownloadState.FAILED -> {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Download failed (tap to retry)",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider()
    }
}
