package com.amil.treblewave.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.amil.treblewave.ui.motion.TrebleMotion

val LocalArtworkLoader = staticCompositionLocalOf<ArtworkLoader?> { null }

@Composable
fun ArtworkImage(
    videoId: String?,
    thumbnailUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 4.dp,
    targetSizePx: Int = 512,
    placeholderIcon: ImageVector = MaterialSymbolsRounded.MusicNote
) {
    val artworkLoader = LocalArtworkLoader.current
    val reducedMotion = LocalReducedMotion.current
    val identityKey = remember(thumbnailUrl, videoId) {
        if (!videoId.isNullOrBlank() && videoId.startsWith(ArtworkLoader.PLAYLIST_COVER_PREFIX)) {
            "pl:$videoId:${ThumbnailUtils.stableCacheId(thumbnailUrl, null) ?: "local"}"
        } else {
            ThumbnailUtils.stableCacheId(thumbnailUrl, videoId)
                ?: thumbnailUrl?.takeIf { it.isNotBlank() }
                ?: videoId
        }
    }

    // Synchronously check in-memory cache during composition so cached images render immediately
    // on frame 0 with zero animation or placeholder overhead.
    val memCached = remember(identityKey, targetSizePx, artworkLoader) {
        artworkLoader?.getMemoryCached(videoId, thumbnailUrl, targetSizePx)
    }
    val memCachedSufficient = remember(memCached, targetSizePx, identityKey, artworkLoader) {
        memCached != null && (
            minOf(memCached.width, memCached.height) >= (targetSizePx * 3) / 4 ||
                (targetSizePx <= 512 && maxOf(memCached.width, memCached.height) >= 400) ||
                artworkLoader?.isKnownMaxRes(videoId, thumbnailUrl) == true
            )
    }

    var asyncBitmap by remember(identityKey) {
        mutableStateOf<Bitmap?>(memCached)
    }
    val startedFromCache = remember(identityKey) { memCached != null }

    val effectiveBitmap = asyncBitmap ?: memCached

    LaunchedEffect(identityKey, targetSizePx, artworkLoader, memCachedSufficient) {
        if (artworkLoader == null || memCachedSufficient) return@LaunchedEffect
        if (thumbnailUrl.isNullOrBlank() && videoId.isNullOrBlank()) return@LaunchedEffect

        // Fast disk-cache check (~1-3ms) before any network wait so cached covers appear instantly
        if (effectiveBitmap == null) {
            val diskCached = artworkLoader.loadFromDiskOnly(
                videoId = videoId,
                remoteUrl = thumbnailUrl,
                size = targetSizePx
            )
            if (diskCached != null) {
                asyncBitmap = diskCached
                if (targetSizePx <= 512 ||
                    maxOf(diskCached.width, diskCached.height) >= 520 ||
                    artworkLoader.isKnownMaxRes(videoId, thumbnailUrl)
                ) {
                    return@LaunchedEffect
                }
            }
        }

        val hasExact = artworkLoader.hasExactMemoryCached(videoId, thumbnailUrl, targetSizePx)
        if (asyncBitmap == null || !hasExact) {
            var loaded = artworkLoader.loadBitmapForTrack(
                videoId = videoId,
                remoteUrl = thumbnailUrl,
                size = targetSizePx
            )
            if (loaded == null && asyncBitmap == null) {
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

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val cs = MaterialTheme.colorScheme
    val imageBitmap = remember(effectiveBitmap) { effectiveBitmap?.asImageBitmap() }

    Box(
        modifier = modifier
            .clip(shape)
            .background(cs.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap == null) {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = contentDescription,
                tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
        } else if (startedFromCache || reducedMotion) {
            // Fast path: zero animateFloatAsState allocation for cached bitmaps during fast scroll
            Image(
                bitmap = imageBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val imageAlpha by animateFloatAsState(
                targetValue = 1f,
                animationSpec = tween(durationMillis = TrebleMotion.IMAGE_CROSSFADE_MS),
                label = "artwork_crossfade_alpha"
            )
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

