package com.amil.treblewave.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlin.math.abs

private enum class MiniPlayerDragAxis {
    NONE,
    HORIZONTAL,
    VERTICAL
}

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

    var dragAxis by remember(currentTrack?.videoId) { mutableStateOf(MiniPlayerDragAxis.NONE) }
    var rawTextDragX by remember(currentTrack?.videoId) { mutableFloatStateOf(0f) }
    var rawVerticalDragY by remember(currentTrack?.videoId) { mutableFloatStateOf(0f) }

    val animatedTextOffsetX by animateFloatAsState(
        targetValue = (rawTextDragX * 0.45f).coerceIn(-160f, 160f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "mini_player_text_swipe_x"
    )

    val animatedSwipeUpLiftY by animateFloatAsState(
        targetValue = (rawVerticalDragY * 0.25f).coerceIn(-28f, 0f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "mini_player_swipe_up_y"
    )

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
            .graphicsLayer {
                translationY = animatedSwipeUpLiftY
            }
            .pointerInput(currentTrack?.videoId) {
                detectDragGestures(
                    onDragStart = {
                        dragAxis = MiniPlayerDragAxis.NONE
                        rawTextDragX = 0f
                        rawVerticalDragY = 0f
                    },
                    onDragCancel = {
                        dragAxis = MiniPlayerDragAxis.NONE
                        rawTextDragX = 0f
                        rawVerticalDragY = 0f
                    },
                    onDragEnd = {
                        when (dragAxis) {
                            MiniPlayerDragAxis.HORIZONTAL -> {
                                when {
                                    rawTextDragX < -85f -> onSkipNext()
                                    rawTextDragX > 85f -> onSkipPrevious()
                                }
                            }
                            MiniPlayerDragAxis.VERTICAL -> {
                                if (rawVerticalDragY < -55f && currentTrack != null) {
                                    onOpenNowPlaying()
                                }
                            }
                            MiniPlayerDragAxis.NONE -> Unit
                        }
                        dragAxis = MiniPlayerDragAxis.NONE
                        rawTextDragX = 0f
                        rawVerticalDragY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        if (dragAxis == MiniPlayerDragAxis.NONE) {
                            if (abs(dragAmount.x) > 4f || abs(dragAmount.y) > 4f) {
                                dragAxis = if (abs(dragAmount.x) >= abs(dragAmount.y)) {
                                    MiniPlayerDragAxis.HORIZONTAL
                                } else {
                                    MiniPlayerDragAxis.VERTICAL
                                }
                            }
                        }
                        when (dragAxis) {
                            MiniPlayerDragAxis.HORIZONTAL -> {
                                change.consume()
                                rawTextDragX += dragAmount.x
                            }
                            MiniPlayerDragAxis.VERTICAL -> {
                                if (dragAmount.y < 0f || rawVerticalDragY < 0f) {
                                    change.consume()
                                    rawVerticalDragY = (rawVerticalDragY + dragAmount.y).coerceAtMost(0f)
                                }
                            }
                            MiniPlayerDragAxis.NONE -> Unit
                        }
                    }
                )
            }
            .clickable(enabled = currentTrack != null) { onOpenNowPlaying() },
        color = TrebleWaveColors.Gray20
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Thin live playback progress bar along the top edge (stays completely still)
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
                            imageVector = Icons.Rounded.Close,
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
                        .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Album artwork remains completely stationary during horizontal swipes
                    ArtworkImage(
                        videoId = currentTrack.videoId,
                        thumbnailUrl = currentTrack.thumbnailUrl,
                        contentDescription = currentTrack.title,
                        cornerRadius = 10.dp,
                        targetSizePx = 512,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    // ONLY song title + artist name slide horizontally inside clipped bounds
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds()
                            .padding(end = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = animatedTextOffsetX
                                    alpha = (1f - (abs(animatedTextOffsetX) / 220f)).coerceIn(0.35f, 1f)
                                }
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
                                    text = currentTrack.cleanArtist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.sp, // 28px design token
                                    fontWeight = FontWeight.Normal,
                                    color = TrebleWaveColors.Gray80,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Single Play/Pause button (horizontal swipe skips Previous/Next)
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
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                tint = TrebleWaveColors.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
