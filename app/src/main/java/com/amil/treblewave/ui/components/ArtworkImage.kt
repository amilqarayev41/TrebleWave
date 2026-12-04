package com.amil.treblewave.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amil.treblewave.domain.util.ThumbnailUtils
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.ShimmerBox
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.theme.TrebleWaveColors

val LocalArtworkLoader = staticCompositionLocalOf<ArtworkLoader?> { null }

@Composable
fun ArtworkImage(
    videoId: String?,
    thumbnailUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    targetSizePx: Int = 512,
    placeholderIcon: ImageVector = MaterialSymbolsRounded.MusicNote
) {
    val artworkLoader = LocalArtworkLoader.current
    val reducedMotion = LocalReducedMotion.current
    val identityKey = ThumbnailUtils.stableCacheId(thumbnailUrl, videoId)
        ?: thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: videoId

    // Synchronously check in-memory cache (including 512px preview for 1080px detail headers)
    // during composition so cached images render immediately on frame 0 without flashing a placeholder.
    val memCached = remember(identityKey, targetSizePx, artworkLoader) {
        artworkLoader?.getMemoryCached(videoId, thumbnailUrl, targetSizePx)
    }

    var asyncBitmap by remember(identityKey) {
        mutableStateOf<Bitmap?>(memCached)
    }
    val startedFromCache = remember(identityKey) { memCached != null }

    val effectiveBitmap = asyncBitmap ?: memCached
    val isLoadingRemote = effectiveBitmap == null &&
        (!thumbnailUrl.isNullOrBlank() || !videoId.isNullOrBlank())

    LaunchedEffect(videoId, thumbnailUrl, targetSizePx, artworkLoader) {
        if (artworkLoader == null) return@LaunchedEffect
        if (thumbnailUrl.isNullOrBlank() && videoId.isNullOrBlank()) return@LaunchedEffect

        val hasExact = artworkLoader.hasExactMemoryCached(videoId, thumbnailUrl, targetSizePx)
        if (effectiveBitmap == null || !hasExact) {
            var loaded = artworkLoader.loadBitmapForTrack(
                videoId = videoId,
                remoteUrl = thumbnailUrl,
                size = targetSizePx
            )
            if (loaded == null && effectiveBitmap == null) {
                kotlinx.coroutines.delay(650L)
                loaded = artworkLoader.loadBitmapForTrack(
                    videoId = videoId,
                    remoteUrl = thumbnailUrl,
                    size = targetSizePx
                )
            }
            if (loaded != null) {
                asyncBitmap = loaded
            }
        }
    }

    // 200ms GPU crossfade only for freshly loaded async images; instant 1f for cached bitmaps
    val imageAlpha by animateFloatAsState(
        targetValue = if (effectiveBitmap != null) 1f else 0f,
        animationSpec = if (startedFromCache || reducedMotion) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = TrebleMotion.IMAGE_CROSSFADE_MS)
        },
        label = "artwork_crossfade_alpha"
    )

    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = modifier.clip(shape),
        shape = shape,
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (effectiveBitmap == null || imageAlpha < 0.99f) {
                if (isLoadingRemote) {
                    ShimmerBox(
                        modifier = Modifier.fillMaxSize(),
                        shape = shape
                    )
                }
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = contentDescription,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(24.dp)
                )
            }

            val imageBitmap = remember(effectiveBitmap) { effectiveBitmap?.asImageBitmap() }
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = imageAlpha }
                )
            }
        }
    }
}

