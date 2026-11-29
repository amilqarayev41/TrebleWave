package com.amil.treblewave.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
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
    onVerticalDragDelta: (Float) -> Unit = {},
    onVerticalDragEnd: (Float) -> Unit = {},
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier
) {
    val currentTrack = playerState.currentTrack
    if (currentTrack == null && playerState.errorMessage == null) return

    val reducedMotion = LocalReducedMotion.current
    var rawTextDragX by remember(currentTrack?.videoId) { mutableFloatStateOf(0f) }
    var dragAxis by remember(currentTrack?.videoId) { mutableStateOf(MiniPlayerDragAxis.NONE) }

    val animatedTextOffsetX by animateFloatAsState(
        targetValue = (rawTextDragX * 0.45f).coerceIn(-160f, 160f),
        animationSpec = TrebleMotion.spatialFast(reducedMotion),
        label = "mini_player_text_swipe_x"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (playerState.errorMessage != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = TrebleWaveColors.Gray20
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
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
                            imageVector = MaterialSymbolsRounded.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (currentTrack != null) {
            val pillInteractionSource = remember { MutableInteractionSource() }
            val playInteractionSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .pressScale(
                        interactionSource = pillInteractionSource,
                        pressedScale = 0.98f
                    )
                    .clip(pillShape)
                    // Axis-locked drag:
                    // - Horizontal swipe slides title & artist to skip Next / Previous
                    // - Vertical swipe drives the Now Playing sheet 1:1 continuously under the finger
                    // - Tap opens Now Playing smoothly
                    .pointerInput(currentTrack.videoId) {
                        val velocityTracker = VelocityTracker()
                        detectDragGestures(
                            onDragStart = {
                                dragAxis = MiniPlayerDragAxis.NONE
                                rawTextDragX = 0f
                                velocityTracker.resetTracking()
                            },
                            onDragCancel = {
                                if (dragAxis == MiniPlayerDragAxis.VERTICAL) {
                                    onVerticalDragEnd(0f)
                                }
                                dragAxis = MiniPlayerDragAxis.NONE
                                rawTextDragX = 0f
                                velocityTracker.resetTracking()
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
                                        val velocityY = velocityTracker.calculateVelocity().y
                                        onVerticalDragEnd(velocityY)
                                    }
                                    MiniPlayerDragAxis.NONE -> Unit
                                }
                                dragAxis = MiniPlayerDragAxis.NONE
                                rawTextDragX = 0f
                                velocityTracker.resetTracking()
                            },
                            onDrag = { change, dragAmount ->
                                if (dragAxis == MiniPlayerDragAxis.NONE) {
                                    if (abs(dragAmount.x) > 4f || abs(dragAmount.y) > 4f) {
                                        dragAxis = if (abs(dragAmount.x) > abs(dragAmount.y) * 1.15f) {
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
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        onVerticalDragDelta(dragAmount.y)
                                    }
                                    MiniPlayerDragAxis.NONE -> Unit
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = pillInteractionSource,
                        indication = null,
                        onClick = onOpenNowPlaying
                    ),
                shape = pillShape,
                color = TrebleWaveColors.Gray20
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = currentTrack.videoId,
                        thumbnailUrl = currentTrack.thumbnailUrl,
                        contentDescription = currentTrack.title,
                        cornerRadius = 9.dp,
                        targetSizePx = 256,
                        modifier = Modifier.size(38.dp)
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
                                },
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = currentTrack.title,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (currentTrack.isExplicit) {
                                    ExplicitBadge(modifier = Modifier.padding(end = 4.dp))
                                }
                                Text(
                                    text = currentTrack.cleanArtist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = TrebleWaveColors.Gray80,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Single Play/Pause button with tactile pressScale and smooth icon crossfade
                    IconButton(
                        onClick = onTogglePlayPause,
                        interactionSource = playInteractionSource,
                        modifier = Modifier
                            .size(44.dp)
                            .pressScale(
                                interactionSource = playInteractionSource,
                                pressedScale = 0.90f
                            )
                    ) {
                        if (playerState.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = TrebleWaveColors.White
                            )
                        } else {
                            AnimatedContent(
                                targetState = playerState.isPlaying,
                                transitionSpec = {
                                    val dur = if (reducedMotion) 0 else 140
                                    (fadeIn(tween(dur)) + scaleIn(initialScale = 0.82f, animationSpec = tween(dur)))
                                        .togetherWith(
                                            fadeOut(tween(dur)) + scaleOut(targetScale = 0.82f, animationSpec = tween(dur))
                                        )
                                },
                                label = "mini_play_pause_morph"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) {
                                        MaterialSymbolsRounded.Pause
                                    } else {
                                        MaterialSymbolsRounded.PlayArrow
                                    },
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = TrebleWaveColors.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


