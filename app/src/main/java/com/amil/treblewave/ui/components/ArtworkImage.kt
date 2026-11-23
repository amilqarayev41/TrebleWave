package com.amil.treblewave.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amil.treblewave.media.ArtworkLoader

val LocalArtworkLoader = staticCompositionLocalOf<ArtworkLoader?> { null }

@Composable
fun ArtworkImage(
    videoId: String?,
    thumbnailUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    targetSizePx: Int = 512,
    placeholderIcon: ImageVector = Icons.Default.MusicNote
) {
    val artworkLoader = LocalArtworkLoader.current

    // Synchronously check in-memory cache during composition so cached images never flash a placeholder
    val memCached = remember(videoId, thumbnailUrl, targetSizePx, artworkLoader) {
        artworkLoader?.getMemoryCached(videoId, thumbnailUrl, targetSizePx)
    }

    var asyncBitmap by remember(videoId, thumbnailUrl, targetSizePx) {
        mutableStateOf<Bitmap?>(memCached)
    }

    val effectiveBitmap = memCached ?: asyncBitmap

    LaunchedEffect(videoId, thumbnailUrl, targetSizePx, artworkLoader) {
        if (effectiveBitmap == null && artworkLoader != null) {
            val loaded = artworkLoader.loadBitmapForTrack(
                videoId = videoId,
                remoteUrl = thumbnailUrl,
                size = targetSizePx
            )
            if (loaded != null) {
                asyncBitmap = loaded
            }
        }
    }

    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = modifier.clip(shape),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (effectiveBitmap != null) {
            Image(
                bitmap = effectiveBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
