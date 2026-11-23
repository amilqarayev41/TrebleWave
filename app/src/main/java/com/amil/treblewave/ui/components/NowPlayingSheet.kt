package com.amil.treblewave.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlinx.coroutines.delay
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    playerState: PlayerUiState,
    downloadProgress: TrackDownloadProgress?,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    val track = playerState.currentTrack ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val effectiveDownloadState = downloadProgress?.state ?: track.downloadState

    var isDraggingSlider by remember(track.videoId) { mutableStateOf(false) }
    var sliderPositionMs by remember(track.videoId) { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(track.videoId) { mutableStateOf<Long?>(null) }

    val durationMs = playerState.durationMs.takeIf { it > 0L }
        ?: ((track.durationSeconds ?: 0) * 1000L)

    // Clear pendingSeekTargetMs once ExoPlayer's reported position catches up or after a short settle window
    LaunchedEffect(playerState.positionMs, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (abs(playerState.positionMs - target) <= 1500L) {
            pendingSeekTargetMs = null
        } else {
            delay(850L)
            if (pendingSeekTargetMs == target) {
                pendingSeekTargetMs = null
            }
        }
    }

    val displayPositionMs = when {
        isDraggingSlider -> sliderPositionMs.toLong()
        pendingSeekTargetMs != null -> pendingSeekTargetMs!!
        else -> playerState.positionMs
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TrebleWaveColors.Gray20,
        contentColor = TrebleWaveColors.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.highResThumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 16.dp,
                targetSizePx = 1080,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TrebleWaveColors.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            val artistAndAlbum = buildList {
                add(track.artist)
                track.album?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" • ")

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (track.isExplicit) {
                    ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                }
                Text(
                    text = artistAndAlbum,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TrebleWaveColors.Gray80,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (durationMs > 0L) {
                val sliderColors = SliderDefaults.colors(
                    thumbColor = TrebleWaveColors.White,
                    activeTrackColor = TrebleWaveColors.White,
                    inactiveTrackColor = TrebleWaveColors.Gray40
                )

                Slider(
                    value = displayPositionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = { newVal ->
                        isDraggingSlider = true
                        sliderPositionMs = newVal
                    },
                    onValueChangeFinished = {
                        val targetMs = sliderPositionMs.toLong().coerceIn(0L, durationMs)
                        pendingSeekTargetMs = targetMs
                        isDraggingSlider = false
                        onSeekTo(targetMs)
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = sliderColors,
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(TrebleWaveColors.White, CircleShape)
                        )
                    },
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            colors = sliderColors,
                            thumbTrackGapSize = 0.dp,
                            drawStopIndicator = null,
                            modifier = Modifier.height(4.dp)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMillis(displayPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = TrebleWaveColors.Gray80
                    )
                    Text(
                        text = formatMillis(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = TrebleWaveColors.Gray80
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onToggleLike(track) }) {
                    Icon(
                        imageVector = if (track.isLiked) {
                            Icons.Default.Favorite
                        } else {
                            Icons.Default.FavoriteBorder
                        },
                        contentDescription = if (track.isLiked) "Unlike" else "Like",
                        tint = if (track.isLiked) {
                            TrebleWaveColors.White
                        } else {
                            TrebleWaveColors.Gray80
                        }
                    )
                }

                IconButton(
                    onClick = onSkipPrevious,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        modifier = Modifier.size(32.dp)
                    )
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(64.dp)
                ) {
                    if (playerState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (playerState.isPlaying) {
                                Icons.Default.Pause
                            } else {
                                Icons.Default.PlayArrow
                            },
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onSkipNext,
                    enabled = playerState.hasNext,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(32.dp)
                    )
                }

                IconButton(onClick = { onToggleDownload(track) }) {
                    when (effectiveDownloadState) {
                        DownloadState.NOT_DOWNLOADED -> {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Download offline",
                                tint = TrebleWaveColors.Gray80
                            )
                        }
                        DownloadState.DOWNLOADING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        DownloadState.DOWNLOADED -> {
                            Icon(
                                imageVector = Icons.Default.DownloadDone,
                                contentDescription = "Downloaded offline",
                                tint = TrebleWaveColors.White
                            )
                        }
                        DownloadState.FAILED -> {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Retry download",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatMillis(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
