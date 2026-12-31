package com.amil.treblewave.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.LocalIsDarkTheme

/**
 * Custom Phosphor-powered Pull-to-Refresh indicator replacing Material 3's default Material arrow
 * indicator with TrebleWave's Phosphor `arrows-clockwise` ([MaterialSymbolsRounded.Refresh]) icon.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreblePullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    color: Color = MaterialTheme.colorScheme.primary,
    threshold: Dp = PullToRefreshDefaults.PositionalThreshold
) {
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val distance = state.distanceFraction.coerceAtLeast(0f)
    val isVisible = isRefreshing || distance > 0.01f
    if (!isVisible) return

    val thresholdPx = with(density) { threshold.toPx() }
    val indicatorSizePx = with(density) { 40.dp.toPx() }

    val targetScale = when {
        isRefreshing -> 1f
        else -> (distance / 0.65f).coerceIn(0f, 1f)
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "ptr_scale"
    )

    val spinTransition = rememberInfiniteTransition(label = "ptr_spin_transition")
    val spinDegrees by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ptr_spin_angle"
    )

    val pullTranslationY = if (isRefreshing) {
        thresholdPx * 0.68f
    } else {
        (distance.coerceAtMost(1.35f) * thresholdPx) - indicatorSizePx * 0.55f
    }
    val iconRotation = if (isRefreshing) {
        spinDegrees
    } else {
        (distance.coerceAtMost(1.6f) * 260f)
    }
    val indicatorAlpha = if (isRefreshing) 1f else (distance * 2.2f).coerceIn(0f, 1f)
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = pullTranslationY
                scaleX = animatedScale
                scaleY = animatedScale
                alpha = indicatorAlpha
            }
            .size(40.dp)
            .shadow(
                elevation = if (isDark) 8.dp else 5.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.65f else 0.18f)
            )
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .border(0.75.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = MaterialSymbolsRounded.Refresh,
            contentDescription = null,
            tint = color,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    rotationZ = iconRotation
                }
        )
    }
}
