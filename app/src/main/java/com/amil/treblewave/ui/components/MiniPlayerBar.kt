package com.amil.treblewave.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.media.PlayerUiState
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import kotlin.math.abs

private enum class MiniPlayerDragAxis {
    NONE,
    HORIZONTAL,
    VERTICAL
}

/**
 * Material Design 3 Expressive Floating Mini-Player Pill:
 * - `surfaceContainerHigh` elevated pill (`extraLarge` 28.dp corners) with subtle `outlineVariant` stroke
 * - Slim M3 `LinearProgressIndicator` along the bottom edge
 * - M3 `FilledTonalIconButton` (`primaryContainer` / `onPrimaryContainer`) for Play/Pause
 * - Full gesture fidelity: horizontal swipe to skip track, 1:1 manual vertical swipe to expand, tap to open.
 */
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (playerState.errorMessage != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = playerState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (currentTrack != null) {
            val pillInteractionSource = remember { MutableInteractionSource() }
            val playInteractionSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(30.dp)
            val progressFraction = if (playerState.durationMs > 0L) {
                (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .pressScale(
                        interactionSource = pillInteractionSource,
                        pressedScale = 0.98f
                    )
                    .clip(pillShape)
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
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(
                            videoId = currentTrack.videoId,
                            thumbnailUrl = currentTrack.thumbnailUrl,
                            contentDescription = currentTrack.title,
                            cornerRadius = 22.dp,
                            targetSizePx = 256,
                            modifier = Modifier.size(44.dp)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clipToBounds()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { translationX = animatedTextOffsetX },
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = currentTrack.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (currentTrack.isExplicit) {
                                        ExplicitBadge(modifier = Modifier.padding(end = 4.dp))
                                    }
                                    Text(
                                        text = currentTrack.cleanArtist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Material 3 FilledTonalIconButton for Play / Pause
                        FilledTonalIconButton(
                            onClick = onTogglePlayPause,
                            interactionSource = playInteractionSource,
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .pressScale(
                                    interactionSource = playInteractionSource,
                                    pressedScale = 0.90f
                                )
                        ) {
                            if (playerState.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            } else {
                                AnimatedContent(
                                    targetState = playerState.isPlaying,
                                    transitionSpec = {
                                        val dur = if (reducedMotion) 0 else TrebleMotion.DURATION_SHORT_3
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
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Subtle M3 playback progress indicator tucked cleanly inside the pill bottom edge
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
            }
        }
    }
}
