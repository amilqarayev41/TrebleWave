package com.amil.treblewave.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onDismissError: () -> Unit,
    onStopAndDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentTrack = playerState.currentTrack
    if (currentTrack == null && playerState.errorMessage == null) return

    var dragX by remember(currentTrack?.videoId) { mutableFloatStateOf(0f) }
    var dragY by remember(currentTrack?.videoId) { mutableFloatStateOf(0f) }

    val durationMs = playerState.durationMs.takeIf { it > 0L }
        ?: ((currentTrack?.durationSeconds ?: 0) * 1000L)
    val progressFraction = if (durationMs > 0L) {
        (playerState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .offset {
                IntOffset(
                    x = (dragX * 0.25f).roundToInt(),
                    y = dragY.coerceAtLeast(0f).times(0.35f).roundToInt()
                )
            }
            .pointerInput(currentTrack?.videoId) {
                detectDragGestures(
                    onDragStart = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragEnd = {
                        val absX = abs(dragX)
                        val absY = abs(dragY)
                        when {
                            dragY > 85f && absY > absX -> {
                                onStopAndDismiss()
                            }
                            dragY < -85f && absY > absX && currentTrack != null -> {
                                onOpenNowPlaying()
                            }
                            dragX < -95f && absX > absY -> {
                                onSkipNext()
                            }
                            dragX > 95f && absX > absY -> {
                                onSkipPrevious()
                            }
                        }
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    }
                )
            }
            .clickable(enabled = currentTrack != null) { onOpenNowPlaying() },
        color = TrebleWaveColors.Gray20
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Thin live playback progress bar along the top edge
            if (currentTrack != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(TrebleWaveColors.Gray40)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(TrebleWaveColors.White)
                    )
                }
            }

            if (playerState.errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = playerState.errorMessage,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (currentTrack != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = currentTrack.videoId,
                        thumbnailUrl = currentTrack.thumbnailUrl,
                        contentDescription = currentTrack.title,
                        cornerRadius = 10.dp,
                        targetSizePx = 512,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    ) {
                        Text(
                            text = currentTrack.title,
                            fontFamily = InterFontFamily,
                            fontSize = 16.sp, // 32px design token
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentTrack.isExplicit) {
                                ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                            }
                            Text(
                                text = currentTrack.artist,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp, // 28px design token
                                fontWeight = FontWeight.Normal,
                                color = TrebleWaveColors.Gray80,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = onTogglePlayPause) {
                        if (playerState.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = TrebleWaveColors.White
                            )
                        } else {
                            Icon(
                                imageVector = if (playerState.isPlaying) {
                                    Icons.Default.Pause
                                } else {
                                    Icons.Default.PlayArrow
                                },
                                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                tint = TrebleWaveColors.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        enabled = playerState.hasNext
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next track",
                            tint = if (playerState.hasNext) {
                                TrebleWaveColors.White
                            } else {
                                TrebleWaveColors.Gray80
                            },
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}
