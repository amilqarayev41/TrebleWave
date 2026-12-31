package com.amil.treblewave.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.amil.treblewave.R
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassBackdropState
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassTier
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalNowPlayingLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassTouchObserver
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.rememberLiquidGlassTouchState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Top-level handler provided by `YtmNavHost` so Album and Artist pages or context menus
 * open the matching 9:16 Instagram Story card preview overlay seamlessly above all chrome.
 */
data class ShareStoryHandler(
    val onShareAlbum: (AlbumSharePayload) -> Unit,
    val onShareArtist: (ArtistSharePayload) -> Unit
)

val LocalShareStoryHandler = staticCompositionLocalOf<ShareStoryHandler?> { null }

/**
 * Reusable 9:16 Instagram Story lyrics share card composable.
 *
 * Uses proportional scaling from the `360×640` logical reference canvas (`3× = 1080×1920` export)
 * so the live preview matches the high-resolution PNG export pixel-for-pixel:
 * - Full-bleed zoomed, heavily blurred, scrimmed & dithered album-art backdrop
 * - Single continuous centered dark frosted-glass card (NO separate inner rounded footer box)
 * - Crisp 1.dp white 16% outline + soft ambient drop shadow
 * - Top-left TrebleWave wave icon + wordmark, adaptive bold white lyrics, 1.dp divider,
 *   and static rounded-square track metadata footer (no marquee).
 */
@Composable
internal fun LyricsShareCard(
    track: Track,
    selectedLines: List<String>,
    artworkBitmap: Bitmap?,
    blurredBackdropBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val safeArtwork = remember(artworkBitmap) { ensureSoftwareBitmap(artworkBitmap) }
    val typography = remember(selectedLines) { computeLyricShareTypography(selectedLines) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(0.dp)),
        contentAlignment = Alignment.Center
    ) {
        val scale = (maxWidth / STORY_REF_WIDTH_DP.dp).coerceAtLeast(0.1f)
        fun refDp(value: Float): Dp = (value * scale).dp
        fun refSp(value: Float): TextUnit = with(density) { (value * scale).dp.toSp() }

        // 1. Smooth zoomed, blurred & dithered 9:16 Story backdrop
        val backdropImage = remember(blurredBackdropBitmap) {
            blurredBackdropBitmap?.takeUnless { it.isRecycled }?.asImageBitmap()
        }
        if (backdropImage != null) {
            Image(
                bitmap = backdropImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF282A38),
                                Color(0xFF161720),
                                Color(0xFF0C0C12)
                            )
                        )
                    )
            )
        }

        // 2. Unified `#80000000` card with `#80FFFFFF` thin stroke centered in Story safe zones
        val cardShape = RoundedCornerShape(refDp(22f))
        val cardWidth = maxWidth * 0.88f
        val noFontPadStyle = remember {
            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        }

        Box(
            modifier = Modifier
                .padding(vertical = refDp(84f))
                .width(cardWidth)
                .shadow(
                    elevation = refDp(22f),
                    shape = cardShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.56f),
                    spotColor = Color.Black.copy(alpha = 0.68f)
                )
                .clip(cardShape)
                .background(SHARE_CARD_FILL_COLOR)
                .border(
                    width = refDp(1f),
                    color = SHARE_CARD_STROKE_COLOR,
                    shape = cardShape
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = refDp(20f), vertical = refDp(22f))
            ) {
                // Header: TrebleWave wave icon + wordmark in `#808080`
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = SHARE_CARD_BRAND_COLOR,
                        modifier = Modifier.size(refDp(18f))
                    )
                    Spacer(modifier = Modifier.width(refDp(8f)))
                    Text(
                        text = "TrebleWave",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(13.5f),
                        letterSpacing = 0.01.em,
                        color = SHARE_CARD_BRAND_COLOR,
                        maxLines = 1,
                        softWrap = false,
                        style = noFontPadStyle
                    )
                }

                Spacer(modifier = Modifier.height(refDp(20f)))

                // Lyrics body: left-aligned, bold pure white, adaptive sizing for 1–5 lines
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(refDp(typography.lineGapDp))
                ) {
                    selectedLines.forEach { line ->
                        Text(
                            text = line,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = refSp(typography.fontSizeSp),
                            lineHeight = refSp(typography.lineHeightSp),
                            letterSpacing = (-0.015).em,
                            color = Color.White,
                            textAlign = TextAlign.Start,
                            style = noFontPadStyle,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(refDp(22f)))

                // Clean 1.dp horizontal divider separating lyrics and track metadata footer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(refDp(1f))
                        .background(SHARE_CARD_DIVIDER_COLOR)
                )

                Spacer(modifier = Modifier.height(refDp(18f)))

                // Track metadata footer (part of the same unified card; clean right side, static text)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val thumbShape = RoundedCornerShape(refDp(10f))
                    val thumbImage = remember(safeArtwork) {
                        safeArtwork?.takeUnless { it.isRecycled }?.asImageBitmap()
                    }
                    Box(
                        modifier = Modifier
                            .size(refDp(46f))
                            .clip(thumbShape)
                            .background(Color(0xFF26262E))
                            .border(
                                width = refDp(0.6f),
                                color = Color.White.copy(alpha = 0.12f),
                                shape = thumbShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbImage != null) {
                            Image(
                                bitmap = thumbImage,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_music_note),
                                contentDescription = null,
                                tint = SHARE_CARD_BRAND_COLOR,
                                modifier = Modifier.size(refDp(22f))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(refDp(12f)))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        // Static Text (NO basicMarquee) so first word never clips or scrolls off-screen
                        Text(
                            text = track.title,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = refSp(15f),
                            lineHeight = refSp(17.4f),
                            letterSpacing = (-0.01).em,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = noFontPadStyle
                        )
                        Spacer(modifier = Modifier.height(refDp(3f)))
                        Text(
                            text = track.cleanArtist,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = refSp(13f),
                            lineHeight = refSp(15f),
                            color = SHARE_CARD_ARTIST_COLOR,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = noFontPadStyle
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable 9:16 Instagram Story song share card composable matching the redesigned [LyricsShareCard]:
 * - Full-bleed smoothly blurred album-art backdrop
 * - Centered `#80000000` rounded card with `1.dp` `#80FFFFFF` thin stroke
 * - Top-left `#808080` TrebleWave wave icon + wordmark
 * - Large rounded-square album artwork
 * - Left-aligned bold white song title + muted gray artist name
 */
@Composable
internal fun SongShareCard(
    track: Track,
    artworkBitmap: Bitmap?,
    blurredBackdropBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val safeArtwork = remember(artworkBitmap) { ensureSoftwareBitmap(artworkBitmap) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(0.dp)),
        contentAlignment = Alignment.Center
    ) {
        val scale = (maxWidth / STORY_REF_WIDTH_DP.dp).coerceAtLeast(0.1f)
        fun refDp(value: Float): Dp = (value * scale).dp
        fun refSp(value: Float): TextUnit = with(density) { (value * scale).dp.toSp() }

        val backdropImage = remember(blurredBackdropBitmap) {
            blurredBackdropBitmap?.takeUnless { it.isRecycled }?.asImageBitmap()
        }
        if (backdropImage != null) {
            Image(
                bitmap = backdropImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF282A38),
                                Color(0xFF161720),
                                Color(0xFF0C0C12)
                            )
                        )
                    )
            )
        }

        val cardShape = RoundedCornerShape(refDp(22f))
        val cardWidth = maxWidth * 0.88f
        val noFontPadStyle = remember {
            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        }

        Box(
            modifier = Modifier
                .padding(vertical = refDp(84f))
                .width(cardWidth)
                .shadow(
                    elevation = refDp(22f),
                    shape = cardShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.56f),
                    spotColor = Color.Black.copy(alpha = 0.68f)
                )
                .clip(cardShape)
                .background(SHARE_CARD_FILL_COLOR)
                .border(
                    width = refDp(1f),
                    color = SHARE_CARD_STROKE_COLOR,
                    shape = cardShape
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = refDp(20f),
                        end = refDp(20f),
                        top = refDp(20f),
                        bottom = refDp(24f)
                    )
            ) {
                // Header: TrebleWave wave icon + wordmark in `#808080`
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = SHARE_CARD_BRAND_COLOR,
                        modifier = Modifier.size(refDp(18f))
                    )
                    Spacer(modifier = Modifier.width(refDp(8f)))
                    Text(
                        text = "TrebleWave",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(13.5f),
                        letterSpacing = 0.01.em,
                        color = SHARE_CARD_BRAND_COLOR,
                        maxLines = 1,
                        softWrap = false,
                        style = noFontPadStyle
                    )
                }

                Spacer(modifier = Modifier.height(refDp(18f)))

                // Large rounded-square album artwork
                val artShape = RoundedCornerShape(refDp(12f))
                val artImage = remember(safeArtwork) {
                    safeArtwork?.takeUnless { it.isRecycled }?.asImageBitmap()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(artShape)
                        .background(Color(0xFF222228)),
                    contentAlignment = Alignment.Center
                ) {
                    if (artImage != null) {
                        Image(
                            bitmap = artImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_music_note),
                            contentDescription = null,
                            tint = SHARE_CARD_BRAND_COLOR,
                            modifier = Modifier.size(refDp(52f))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(refDp(20f)))

                // Left-aligned bold white song title + muted gray artist name (static, no marquee)
                Text(
                    text = track.title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = refSp(22f),
                    lineHeight = refSp(25.5f),
                    letterSpacing = (-0.015).em,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = noFontPadStyle
                )
                Spacer(modifier = Modifier.height(refDp(4f)))
                Text(
                    text = track.cleanArtist,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = refSp(16.5f),
                    lineHeight = refSp(19.5f),
                    color = SHARE_CARD_ARTIST_COLOR,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = noFontPadStyle
                )
            }
        }
    }
}

/**
 * Full-screen preview overlay showing the live 9:16 [SongShareCard] with one-tap
 * Instagram Stories, Android Share Sheet, Save to Gallery, and Share Link actions.
 */
@Composable
internal fun SongSharePreviewOverlay(
    track: Track,
    onDismiss: () -> Unit,
    onShareLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkLoader = LocalArtworkLoader.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val scope = rememberCoroutineScope()

    val isInstagramAvailable = remember(context) {
        LyricsShareExporter.isInstagramInstalled(context)
    }

    var artworkBitmap by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(
            ensureSoftwareBitmap(
                artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 1080)
                    ?: artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 512)
            )
        )
    }
    var previewBackdropBitmap by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader) {
        val loaded = artworkLoader?.loadBitmapForTrack(track.videoId, track.thumbnailUrl, 1080)
        val safe = ensureSoftwareBitmap(loaded) ?: artworkBitmap
        artworkBitmap = safe
        val builtBackdrop = withContext(Dispatchers.Default) {
            buildBlurredStoryBackdropBitmap(safe, outWidth = 540, outHeight = 960)
        }
        val oldBackdrop = previewBackdropBitmap
        previewBackdropBitmap = builtBackdrop
        if (oldBackdrop != null && oldBackdrop !== builtBackdrop && !oldBackdrop.isRecycled) {
            oldBackdrop.recycle()
        }
    }

    DisposableEffect(track.videoId) {
        onDispose {
            val bmp = previewBackdropBitmap
            previewBackdropBitmap = null
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    var activeAction by remember { mutableStateOf<ShareExportAction?>(null) }
    var savedSuccess by remember(track.videoId) { mutableStateOf(false) }

    fun performExport(action: ShareExportAction) {
        if (activeAction != null) return
        activeAction = action
        scope.launch {
            try {
                val highResArtwork = ensureSoftwareBitmap(
                    artworkBitmap ?: artworkLoader?.loadBitmapForTrack(track.videoId, track.thumbnailUrl, 1080)
                )
                if (action == ShareExportAction.INSTAGRAM) {
                    val (bgBitmap, cardSticker) = withContext(Dispatchers.Default) {
                        val bg = buildBlurredStoryBackdropBitmap(
                            highResArtwork,
                            STORY_EXPORT_WIDTH,
                            STORY_EXPORT_HEIGHT
                        )
                        val card = renderSongShareCardStickerBitmap(
                            context = context,
                            track = track,
                            artworkBitmap = highResArtwork
                        )
                        bg to card
                    }
                    try {
                        val bgUri = LyricsShareExporter.exportToCacheUri(context, bgBitmap, "treblewave_song_bg")
                        val stickerUri = LyricsShareExporter.exportToCacheUri(context, cardSticker, "treblewave_song_card")
                        if (bgUri != null && stickerUri != null) {
                            val launched = LyricsShareExporter.shareLayeredToInstagramStories(
                                context = context,
                                backgroundUri = bgUri,
                                stickerUri = stickerUri,
                                fallbackFullStoryUri = {
                                    val combined = withContext(Dispatchers.Default) {
                                        renderSongShareStoryBitmap(context, track, highResArtwork, bgBitmap)
                                    }
                                    try {
                                        LyricsShareExporter.exportToCacheUri(context, combined, "treblewave_song_full")
                                    } finally {
                                        if (!combined.isRecycled) combined.recycle()
                                    }
                                },
                                title = "${track.title} — ${track.cleanArtist}",
                                chooserTitle = "Share song"
                            )
                            if (!launched) {
                                Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "Failed to prepare Story image", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        if (!bgBitmap.isRecycled) bgBitmap.recycle()
                        if (!cardSticker.isRecycled) cardSticker.recycle()
                    }
                    return@launch
                }

                val storyBitmap = withContext(Dispatchers.Default) {
                    renderSongShareStoryBitmap(
                        context = context,
                        track = track,
                        artworkBitmap = highResArtwork
                    )
                }
                try {
                    when (action) {
                        ShareExportAction.INSTAGRAM -> Unit

                        ShareExportAction.SYSTEM_SHARE -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap, "treblewave_song")
                            if (uri != null) {
                                val launched = LyricsShareExporter.shareViaSystemSheet(
                                    context = context,
                                    uri = uri,
                                    track = track,
                                    chooserTitle = "Share song"
                                )
                                if (!launched) {
                                    Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Failed to prepare share image", Toast.LENGTH_SHORT).show()
                            }
                        }

                        ShareExportAction.SAVE_GALLERY -> {
                            val ok = LyricsShareExporter.saveToGallery(context, storyBitmap, track)
                            if (ok) {
                                savedSuccess = true
                                Toast.makeText(context, "Saved to Pictures/TrebleWave", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Couldn't save image — try Share instead", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } finally {
                    if (!storyBitmap.isRecycled) {
                        storyBitmap.recycle()
                    }
                }
            } finally {
                activeAction = null
            }
        }
    }

    val shieldInteraction = remember { MutableInteractionSource() }
    val shareBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .clickable(
                interactionSource = shieldInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        SharePreviewAmbientBackdrop(
            blurredBackdropBitmap = previewBackdropBitmap,
            backdropState = shareBackdrop,
            liquidGlass = liquidGlass
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ShareOverlayCircleIconButton(
                    icon = MaterialSymbolsRounded.Close,
                    contentDescription = "Close",
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = onDismiss
                )

                val shareSongStrings = LocalAppStrings.current
                Text(
                    text = shareSongStrings.shareSongTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )

                if (onShareLink != null && !track.isLocalFile) {
                    ShareOverlayCircleIconButton(
                        icon = MaterialSymbolsRounded.Link,
                        contentDescription = "Share link",
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = onShareLink
                    )
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewFrameShape = RoundedCornerShape(20.dp)
                SongShareCard(
                    track = track,
                    artworkBitmap = artworkBitmap,
                    blurredBackdropBitmap = previewBackdropBitmap,
                    modifier = Modifier
                        .shadow(
                            elevation = 24.dp,
                            shape = previewFrameShape,
                            ambientColor = Color.Black.copy(alpha = 0.65f),
                            spotColor = Color.Black.copy(alpha = 0.80f)
                        )
                        .clip(previewFrameShape)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.14f),
                            shape = previewFrameShape
                        )
                )
            }

            val shareActStrings = LocalAppStrings.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isInstagramAvailable) {
                    SharePrimaryPillButton(
                        label = shareActStrings.shareStoriesAction,
                        isBusy = activeAction == ShareExportAction.INSTAGRAM,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.INSTAGRAM) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.InstagramLogo,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.35f)
                    )

                    ShareGlassPillButton(
                        label = shareActStrings.menuShare,
                        icon = MaterialSymbolsRounded.Share,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        modifier = Modifier.weight(1f)
                    )

                    ShareGlassPillButton(
                        label = if (savedSuccess) shareActStrings.actionSaved else shareActStrings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(0.95f)
                    )
                } else {
                    SharePrimaryPillButton(
                        label = shareActStrings.menuShare,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Share,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.25f)
                    )

                    ShareGlassPillButton(
                        label = if (savedSuccess) shareActStrings.actionSaved else shareActStrings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Compact Liquid Glass bottom selection bar shown on the Lyrics screen during Selection Mode.
 * Shows Cancel, live selected counter (with gentle 5-line limit feedback), and primary Share/Next button.
 */
@Composable
internal fun LyricsSelectionActionBar(
    selectedCount: Int,
    limitHitNonce: Int,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    var showLimitWarning by remember { mutableStateOf(false) }

    LaunchedEffect(limitHitNonce) {
        if (limitHitNonce > 0) {
            showLimitWarning = true
            delay(1_400L)
            showLimitWarning = false
        }
    }

    val counterColor by animateColorAsState(
        targetValue = when {
            showLimitWarning -> Color(0xFFFFD180)
            selectedCount > 0 -> Color.White
            else -> Color.White.copy(alpha = 0.65f)
        },
        animationSpec = tween(180),
        label = "lyrics_sel_counter_color"
    )
    val counterScale by animateFloatAsState(
        targetValue = if (showLimitWarning) 1.07f else 1.0f,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "lyrics_sel_counter_scale"
    )

    val barShape = RoundedCornerShape(28.dp)
    val canProceed = selectedCount in 1..MAX_LYRICS_SHARE_LINES
    val nowPlayingBackdrop = LocalNowPlayingLiquidGlassBackdrop.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .shadow(
                elevation = 16.dp,
                shape = barShape,
                clip = false,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = barShape,
                        fillColor = Color(0xFF141822).copy(alpha = 0.84f),
                        isDark = true,
                        borderWidth = 0.9.dp,
                        backdrop = nowPlayingBackdrop,
                        tier = LiquidGlassTier.ELEVATED_READABLE,
                        cornerRadius = 28.dp,
                        tintColor = Color(0xFF121620)
                    )
                } else {
                    Modifier
                        .clip(barShape)
                        .background(Color(0xFF1A1A1A).copy(alpha = 0.90f), barShape)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)), barShape)
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val selStrings = LocalAppStrings.current
            // Cancel action
            Surface(
                onClick = onCancel,
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                contentColor = Color.White.copy(alpha = 0.92f)
            ) {
                Text(
                    text = selStrings.actionCancel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            // Live counter / 5-line limit indicator
            Text(
                text = "$selectedCount / $MAX_LYRICS_SHARE_LINES ${selStrings.lyricsSelectedSuffix}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = counterColor,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    scaleX = counterScale
                    scaleY = counterScale
                }
            )

            // Primary Next CTA with forward arrow (reserving share icon for preview Share action)
            LiquidGlassActionPillButton(
                onClick = { if (canProceed) onContinue() },
                enabled = canProceed,
                primary = canProceed,
                forceDarkGlass = true,
                backdrop = nowPlayingBackdrop,
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                contentColor = when {
                    !canProceed -> Color.White.copy(alpha = 0.42f)
                    liquidGlass -> Color.White
                    else -> Color(0xFF101014)
                }
            ) {
                Text(
                    text = selStrings.actionNext,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = MaterialSymbolsRounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private enum class ShareExportAction {
    INSTAGRAM,
    SYSTEM_SHARE,
    SAVE_GALLERY
}

/**
 * Full-screen preview overlay showing the live 9:16 [LyricsShareCard] with one-tap
 * Instagram Stories, Android Share Sheet, and Save to Gallery actions.
 */
@Composable
internal fun LyricsSharePreviewOverlay(
    track: Track,
    selectedLines: List<String>,
    onBackToSelection: () -> Unit,
    onDismissAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkLoader = LocalArtworkLoader.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val scope = rememberCoroutineScope()

    val isInstagramAvailable = remember(context) {
        LyricsShareExporter.isInstagramInstalled(context)
    }

    // Seed artwork synchronously from memory cache so preview opens without blank-cover flicker
    var artworkBitmap by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(
            ensureSoftwareBitmap(
                artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 1080)
                    ?: artworkLoader?.getMemoryCached(track.videoId, track.thumbnailUrl, 512)
            )
        )
    }
    var previewBackdropBitmap by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(track.videoId, track.thumbnailUrl, artworkLoader) {
        val loaded = artworkLoader?.loadBitmapForTrack(track.videoId, track.thumbnailUrl, 1080)
        val safe = ensureSoftwareBitmap(loaded) ?: artworkBitmap
        artworkBitmap = safe
        val builtBackdrop = withContext(Dispatchers.Default) {
            buildBlurredStoryBackdropBitmap(safe, outWidth = 540, outHeight = 960)
        }
        val oldBackdrop = previewBackdropBitmap
        previewBackdropBitmap = builtBackdrop
        if (oldBackdrop != null && oldBackdrop !== builtBackdrop && !oldBackdrop.isRecycled) {
            oldBackdrop.recycle()
        }
    }

    DisposableEffect(track.videoId) {
        onDispose {
            val bmp = previewBackdropBitmap
            previewBackdropBitmap = null
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    var activeAction by remember { mutableStateOf<ShareExportAction?>(null) }
    var savedSuccess by remember(track.videoId, selectedLines) { mutableStateOf(false) }

    fun performExport(action: ShareExportAction) {
        if (activeAction != null) return
        activeAction = action
        scope.launch {
            try {
                // Guarantee high-res non-hardware artwork is loaded before exporting 1080×1920 PNG
                val highResArtwork = ensureSoftwareBitmap(
                    artworkBitmap ?: artworkLoader?.loadBitmapForTrack(track.videoId, track.thumbnailUrl, 1080)
                )
                val storyBitmap = withContext(Dispatchers.Default) {
                    renderLyricsShareStoryBitmap(
                        context = context,
                        track = track,
                        selectedLines = selectedLines,
                        artworkBitmap = highResArtwork
                    )
                }
                try {
                    when (action) {
                        ShareExportAction.INSTAGRAM -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap)
                            if (uri != null) {
                                val launched = LyricsShareExporter.shareToInstagramStories(context, uri, track)
                                if (!launched) {
                                    Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Failed to prepare Story image", Toast.LENGTH_SHORT).show()
                            }
                        }

                        ShareExportAction.SYSTEM_SHARE -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap)
                            if (uri != null) {
                                val launched = LyricsShareExporter.shareViaSystemSheet(context, uri, track)
                                if (!launched) {
                                    Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Failed to prepare share image", Toast.LENGTH_SHORT).show()
                            }
                        }

                        ShareExportAction.SAVE_GALLERY -> {
                            val ok = LyricsShareExporter.saveToGallery(context, storyBitmap, track)
                            if (ok) {
                                savedSuccess = true
                                Toast.makeText(context, "Saved to Pictures/TrebleWave", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Couldn't save image — try Share instead", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } finally {
                    if (!storyBitmap.isRecycled) {
                        storyBitmap.recycle()
                    }
                }
            } finally {
                activeAction = null
            }
        }
    }

    val shieldInteraction = remember { MutableInteractionSource() }
    val shareBackdrop = rememberLiquidGlassBackdropState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .clickable(
                interactionSource = shieldInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        SharePreviewAmbientBackdrop(
            blurredBackdropBitmap = previewBackdropBitmap,
            backdropState = shareBackdrop,
            liquidGlass = liquidGlass
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: Back (tweak selected lines) • Title • Close (exit share flow)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ShareOverlayCircleIconButton(
                    icon = MaterialSymbolsRounded.ArrowBack,
                    contentDescription = "Edit selected lines",
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = onBackToSelection
                )

                val shareLyricsStrings = LocalAppStrings.current
                Text(
                    text = shareLyricsStrings.shareLyricsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )

                ShareOverlayCircleIconButton(
                    icon = MaterialSymbolsRounded.Close,
                    contentDescription = "Close",
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = onDismissAll
                )
            }

            // Center live 9:16 preview frame
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewFrameShape = RoundedCornerShape(20.dp)
                LyricsShareCard(
                    track = track,
                    selectedLines = selectedLines,
                    artworkBitmap = artworkBitmap,
                    blurredBackdropBitmap = previewBackdropBitmap,
                    modifier = Modifier
                        .shadow(
                            elevation = 24.dp,
                            shape = previewFrameShape,
                            ambientColor = Color.Black.copy(alpha = 0.65f),
                            spotColor = Color.Black.copy(alpha = 0.80f)
                        )
                        .clip(previewFrameShape)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.14f),
                            shape = previewFrameShape
                        )
                )
            }

            // Bottom action row: Instagram Stories (when installed), Share, and Save
            val shareActStrings = LocalAppStrings.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isInstagramAvailable) {
                    SharePrimaryPillButton(
                        label = shareActStrings.shareStoriesAction,
                        isBusy = activeAction == ShareExportAction.INSTAGRAM,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.INSTAGRAM) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.InstagramLogo,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.35f)
                    )

                    ShareGlassPillButton(
                        label = shareActStrings.menuShare,
                        icon = MaterialSymbolsRounded.Share,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        modifier = Modifier.weight(1f)
                    )

                    ShareGlassPillButton(
                        label = if (savedSuccess) shareActStrings.actionSaved else shareActStrings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(0.95f)
                    )
                } else {
                    SharePrimaryPillButton(
                        label = shareActStrings.menuShare,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Share,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.25f)
                    )

                    ShareGlassPillButton(
                        label = if (savedSuccess) shareActStrings.actionSaved else shareActStrings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SharePreviewAmbientBackdrop(
    blurredBackdropBitmap: Bitmap?,
    backdropState: LiquidGlassBackdropState,
    liquidGlass: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .captureLiquidGlassBackdrop(backdropState, enabled = liquidGlass, snapshotKey = blurredBackdropBitmap)
            .background(Color(0xFF0A0A0A))
    ) {
        if (blurredBackdropBitmap != null && !blurredBackdropBitmap.isRecycled) {
            val bmpImage = remember(blurredBackdropBitmap) { blurredBackdropBitmap.asImageBitmap() }
            Image(
                bitmap = bmpImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.38f }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.48f),
                        0.5f to Color.Black.copy(alpha = 0.28f),
                        1.0f to Color.Black.copy(alpha = 0.56f)
                    )
                )
        )
    }
}

@Composable
private fun ShareOverlayCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    liquidGlass: Boolean,
    backdrop: LiquidGlassBackdropState? = null,
    onClick: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val touchState = rememberLiquidGlassTouchState()
    val pressScale by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "share_circle_scale"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .liquidGlassTouchObserver(touchState, enabled = liquidGlass)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = CircleShape,
                        fillColor = Color(0xFF181C26).copy(alpha = 0.62f),
                        isDark = true,
                        borderWidth = 0.9.dp,
                        backdrop = backdrop,
                        tier = LiquidGlassTier.CLEAR_FLOATING,
                        cornerRadius = 20.dp,
                        tintColor = Color(0xFF141822)
                    )
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF1C1C20), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SharePrimaryPillButton(
    label: String,
    isBusy: Boolean,
    enabled: Boolean,
    liquidGlass: Boolean = LocalLiquidGlassEnabled.current,
    backdrop: LiquidGlassBackdropState? = null,
    onClick: () -> Unit,
    leadingIcon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val touchState = rememberLiquidGlassTouchState()
    val pressScaleX by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "share_primary_scale_x"
    )
    val pressScaleY by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.945f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "share_primary_scale_y"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(50)
    val contentColor = if (liquidGlass) Color.White else Color(0xFF101014)
    Row(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = pressScaleX
                scaleY = pressScaleY
            }
            .liquidGlassTouchObserver(touchState, enabled = enabled && liquidGlass)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = pillShape,
                        fillColor = LiquidGlassStyle.primaryButtonFill(isDark = true),
                        isDark = true,
                        borderWidth = 1.1.dp,
                        strength = 1.18f,
                        backdrop = backdrop,
                        tier = LiquidGlassTier.PRIMARY_LUMINOUS,
                        cornerRadius = 25.dp,
                        tintColor = Color.White
                    )
                } else {
                    Modifier
                        .clip(pillShape)
                        .background(Color.White, pillShape)
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            leadingIcon()
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ShareGlassPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isBusy: Boolean,
    enabled: Boolean,
    liquidGlass: Boolean,
    backdrop: LiquidGlassBackdropState? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val touchState = rememberLiquidGlassTouchState()
    val pressScaleX by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "share_pill_scale_x"
    )
    val pressScaleY by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.945f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "share_pill_scale_y"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = pressScaleX
                scaleY = pressScaleY
            }
            .liquidGlassTouchObserver(touchState, enabled = enabled && liquidGlass)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassPill(
                        shape = pillShape,
                        fillColor = Color(0xFF181C26).copy(alpha = 0.62f),
                        isDark = true,
                        borderWidth = 0.9.dp,
                        backdrop = backdrop,
                        tier = LiquidGlassTier.CLEAR_FLOATING,
                        cornerRadius = 25.dp,
                        tintColor = Color(0xFF141822)
                    )
                } else {
                    Modifier
                        .clip(pillShape)
                        .background(Color(0xFF1C1C20), pillShape)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), pillShape)
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(PaddingValues(horizontal = 12.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Reusable 9:16 Instagram Story share card for Albums, matching [SongShareCard] pixel-for-pixel
 * with square rounded album art, single-line ellipsized title, artist, and subtle year/tracks metadata.
 */
@Composable
internal fun AlbumShareCard(
    payload: AlbumSharePayload,
    artworkBitmap: Bitmap?,
    blurredBackdropBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val safeArtwork = remember(artworkBitmap) { ensureSoftwareBitmap(artworkBitmap) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(0.dp)),
        contentAlignment = Alignment.Center
    ) {
        val scale = (maxWidth / STORY_REF_WIDTH_DP.dp).coerceAtLeast(0.1f)
        fun refDp(value: Float): Dp = (value * scale).dp
        fun refSp(value: Float): TextUnit = with(density) { (value * scale).dp.toSp() }

        val backdropImage = remember(blurredBackdropBitmap) {
            blurredBackdropBitmap?.takeUnless { it.isRecycled }?.asImageBitmap()
        }
        if (backdropImage != null) {
            Image(
                bitmap = backdropImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF282A38), Color(0xFF161720), Color(0xFF0C0C12))
                        )
                    )
            )
        }

        val cardShape = RoundedCornerShape(refDp(22f))
        val cardWidth = maxWidth * 0.88f
        val noFontPadStyle = remember {
            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        }

        Box(
            modifier = Modifier
                .padding(vertical = refDp(84f))
                .width(cardWidth)
                .shadow(
                    elevation = refDp(22f),
                    shape = cardShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.56f),
                    spotColor = Color.Black.copy(alpha = 0.68f)
                )
                .clip(cardShape)
                .background(SHARE_CARD_FILL_COLOR)
                .border(
                    width = refDp(1f),
                    color = SHARE_CARD_STROKE_COLOR,
                    shape = cardShape
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = refDp(20f),
                        end = refDp(20f),
                        top = refDp(20f),
                        bottom = refDp(24f)
                    )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = SHARE_CARD_BRAND_COLOR,
                        modifier = Modifier.size(refDp(18f))
                    )
                    Spacer(modifier = Modifier.width(refDp(8f)))
                    Text(
                        text = "TrebleWave",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(13.5f),
                        letterSpacing = 0.01.em,
                        color = SHARE_CARD_BRAND_COLOR,
                        maxLines = 1,
                        softWrap = false,
                        style = noFontPadStyle
                    )
                }

                Spacer(modifier = Modifier.height(refDp(18f)))

                val artShape = RoundedCornerShape(refDp(12f))
                val artImage = remember(safeArtwork) {
                    safeArtwork?.takeUnless { it.isRecycled }?.asImageBitmap()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(artShape)
                        .background(Color(0xFF222228)),
                    contentAlignment = Alignment.Center
                ) {
                    if (artImage != null) {
                        Image(
                            bitmap = artImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_music_note),
                            contentDescription = null,
                            tint = SHARE_CARD_BRAND_COLOR,
                            modifier = Modifier.size(refDp(52f))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(refDp(20f)))

                Text(
                    text = payload.title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = refSp(22f),
                    lineHeight = refSp(25.5f),
                    letterSpacing = (-0.015).em,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = noFontPadStyle
                )
                if (payload.artistName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(refDp(4f)))
                    Text(
                        text = payload.artistName,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = refSp(16.5f),
                        lineHeight = refSp(19.5f),
                        color = SHARE_CARD_ARTIST_COLOR,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = noFontPadStyle
                    )
                }
                if (!payload.metadataLine.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(refDp(6f)))
                    Text(
                        text = payload.metadataLine,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(12.5f),
                        lineHeight = refSp(14.5f),
                        color = SHARE_CARD_BRAND_COLOR,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = noFontPadStyle
                    )
                }
            }
        }
    }
}

/**
 * Full-screen preview overlay showing the live 9:16 [AlbumShareCard] with Instagram Stories,
 * System Share Sheet, Save to Gallery, and Share Link actions.
 */
@Composable
internal fun AlbumSharePreviewOverlay(
    payload: AlbumSharePayload,
    onDismiss: () -> Unit,
    onShareLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkLoader = LocalArtworkLoader.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val isInstagramAvailable = remember(context) {
        LyricsShareExporter.isInstagramInstalled(context)
    }

    var artworkBitmap by remember(payload.albumId, payload.thumbnailUrl) {
        mutableStateOf(
            ensureSoftwareBitmap(
                artworkLoader?.getMemoryCached(null, payload.thumbnailUrl, 1080)
                    ?: artworkLoader?.getMemoryCached(null, payload.thumbnailUrl, 512)
            )
        )
    }
    var previewBackdropBitmap by remember(payload.albumId, payload.thumbnailUrl) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(payload.albumId, payload.thumbnailUrl, artworkLoader) {
        val loaded = if (!payload.thumbnailUrl.isNullOrBlank()) {
            artworkLoader?.loadBitmapForTrack(null, payload.thumbnailUrl, 1080)
        } else null
        val safe = ensureSoftwareBitmap(loaded) ?: artworkBitmap
        artworkBitmap = safe
        val builtBackdrop = withContext(Dispatchers.Default) {
            buildBlurredStoryBackdropBitmap(safe, outWidth = 540, outHeight = 960)
        }
        val oldBackdrop = previewBackdropBitmap
        previewBackdropBitmap = builtBackdrop
        if (oldBackdrop != null && oldBackdrop !== builtBackdrop && !oldBackdrop.isRecycled) {
            oldBackdrop.recycle()
        }
    }

    DisposableEffect(payload.albumId) {
        onDispose {
            val bmp = previewBackdropBitmap
            previewBackdropBitmap = null
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    var activeAction by remember { mutableStateOf<ShareExportAction?>(null) }
    var savedSuccess by remember(payload.albumId) { mutableStateOf(false) }

    fun performExport(action: ShareExportAction) {
        if (activeAction != null) return
        activeAction = action
        scope.launch {
            try {
                val highResArtwork = ensureSoftwareBitmap(
                    artworkBitmap ?: payload.thumbnailUrl?.let { artworkLoader?.loadBitmapForTrack(null, it, 1080) }
                )
                val shareTitle = listOfNotNull(
                    payload.title.takeIf { it.isNotBlank() },
                    payload.artistName.takeIf { it.isNotBlank() }
                ).joinToString(" — ")
                if (action == ShareExportAction.INSTAGRAM) {
                    val (bgBitmap, cardSticker) = withContext(Dispatchers.Default) {
                        val bg = buildBlurredStoryBackdropBitmap(
                            highResArtwork,
                            STORY_EXPORT_WIDTH,
                            STORY_EXPORT_HEIGHT
                        )
                        val card = renderAlbumShareCardStickerBitmap(
                            context = context,
                            payload = payload,
                            artworkBitmap = highResArtwork
                        )
                        bg to card
                    }
                    try {
                        val bgUri = LyricsShareExporter.exportToCacheUri(context, bgBitmap, "treblewave_album_bg")
                        val stickerUri = LyricsShareExporter.exportToCacheUri(context, cardSticker, "treblewave_album_card")
                        if (bgUri != null && stickerUri != null) {
                            val launched = LyricsShareExporter.shareLayeredToInstagramStories(
                                context = context,
                                backgroundUri = bgUri,
                                stickerUri = stickerUri,
                                fallbackFullStoryUri = {
                                    val combined = withContext(Dispatchers.Default) {
                                        renderAlbumShareStoryBitmap(context, payload, highResArtwork, bgBitmap)
                                    }
                                    try {
                                        LyricsShareExporter.exportToCacheUri(context, combined, "treblewave_album_full")
                                    } finally {
                                        if (!combined.isRecycled) combined.recycle()
                                    }
                                },
                                title = shareTitle,
                                chooserTitle = strings.shareAlbumTitle
                            )
                            if (!launched) Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to prepare Story image", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        if (!bgBitmap.isRecycled) bgBitmap.recycle()
                        if (!cardSticker.isRecycled) cardSticker.recycle()
                    }
                    return@launch
                }

                val storyBitmap = withContext(Dispatchers.Default) {
                    renderAlbumShareStoryBitmap(
                        context = context,
                        payload = payload,
                        artworkBitmap = highResArtwork
                    )
                }
                try {
                    when (action) {
                        ShareExportAction.INSTAGRAM -> Unit
                        ShareExportAction.SYSTEM_SHARE -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap, "treblewave_album")
                            if (uri != null) {
                                val launched = LyricsShareExporter.shareImageViaSystemSheet(
                                    context = context,
                                    uri = uri,
                                    title = shareTitle,
                                    chooserTitle = strings.shareAlbumTitle
                                )
                                if (!launched) Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to prepare share image", Toast.LENGTH_SHORT).show()
                            }
                        }
                        ShareExportAction.SAVE_GALLERY -> {
                            val ok = LyricsShareExporter.saveImageToGallery(context, storyBitmap, payload.title)
                            if (ok) {
                                savedSuccess = true
                                Toast.makeText(context, "Saved to Pictures/TrebleWave", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Couldn't save image — try Share instead", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } finally {
                    if (!storyBitmap.isRecycled) storyBitmap.recycle()
                }
            } finally {
                activeAction = null
            }
        }
    }

    val shieldInteraction = remember { MutableInteractionSource() }
    val shareBackdrop = rememberLiquidGlassBackdropState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .clickable(interactionSource = shieldInteraction, indication = null, onClick = {})
    ) {
        SharePreviewAmbientBackdrop(
            blurredBackdropBitmap = previewBackdropBitmap,
            backdropState = shareBackdrop,
            liquidGlass = liquidGlass
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ShareOverlayCircleIconButton(
                    icon = MaterialSymbolsRounded.Close,
                    contentDescription = "Close",
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = onDismiss
                )
                Text(
                    text = strings.shareAlbumTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                if (onShareLink != null) {
                    ShareOverlayCircleIconButton(
                        icon = MaterialSymbolsRounded.Link,
                        contentDescription = "Share link",
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = onShareLink
                    )
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewFrameShape = RoundedCornerShape(20.dp)
                AlbumShareCard(
                    payload = payload,
                    artworkBitmap = artworkBitmap,
                    blurredBackdropBitmap = previewBackdropBitmap,
                    modifier = Modifier
                        .shadow(
                            elevation = 24.dp,
                            shape = previewFrameShape,
                            ambientColor = Color.Black.copy(alpha = 0.65f),
                            spotColor = Color.Black.copy(alpha = 0.80f)
                        )
                        .clip(previewFrameShape)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), previewFrameShape)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isInstagramAvailable) {
                    SharePrimaryPillButton(
                        label = strings.shareStoriesAction,
                        isBusy = activeAction == ShareExportAction.INSTAGRAM,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.INSTAGRAM) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.InstagramLogo,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.35f)
                    )
                    ShareGlassPillButton(
                        label = strings.menuShare,
                        icon = MaterialSymbolsRounded.Share,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        modifier = Modifier.weight(1f)
                    )
                    ShareGlassPillButton(
                        label = if (savedSuccess) strings.actionSaved else strings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(0.95f)
                    )
                } else {
                    SharePrimaryPillButton(
                        label = strings.menuShare,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Share,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.25f)
                    )
                    ShareGlassPillButton(
                        label = if (savedSuccess) strings.actionSaved else strings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Reusable 9:16 Instagram Story share card for Artists featuring a centered circular artist portrait,
 * official transparent Artist Logo PNG (when available) or bold centered Artist Name, and subtle subtitle.
 */
@Composable
internal fun ArtistShareCard(
    payload: ArtistSharePayload,
    portraitBitmap: Bitmap?,
    logoBitmap: Bitmap?,
    blurredBackdropBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val safePortrait = remember(portraitBitmap) { ensureSoftwareBitmap(portraitBitmap) }
    val safeLogo = remember(logoBitmap) { ensureSoftwareBitmap(logoBitmap) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(0.dp)),
        contentAlignment = Alignment.Center
    ) {
        val scale = (maxWidth / STORY_REF_WIDTH_DP.dp).coerceAtLeast(0.1f)
        fun refDp(value: Float): Dp = (value * scale).dp
        fun refSp(value: Float): TextUnit = with(density) { (value * scale).dp.toSp() }

        val backdropImage = remember(blurredBackdropBitmap) {
            blurredBackdropBitmap?.takeUnless { it.isRecycled }?.asImageBitmap()
        }
        if (backdropImage != null) {
            Image(
                bitmap = backdropImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF282A38), Color(0xFF161720), Color(0xFF0C0C12))
                        )
                    )
            )
        }

        val cardShape = RoundedCornerShape(refDp(22f))
        val cardWidth = maxWidth * 0.88f
        val noFontPadStyle = remember {
            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        }

        Box(
            modifier = Modifier
                .padding(vertical = refDp(84f))
                .width(cardWidth)
                .shadow(
                    elevation = refDp(22f),
                    shape = cardShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.56f),
                    spotColor = Color.Black.copy(alpha = 0.68f)
                )
                .clip(cardShape)
                .background(SHARE_CARD_FILL_COLOR)
                .border(
                    width = refDp(1f),
                    color = SHARE_CARD_STROKE_COLOR,
                    shape = cardShape
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = refDp(20f),
                        end = refDp(20f),
                        top = refDp(20f),
                        bottom = refDp(26f)
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = SHARE_CARD_BRAND_COLOR,
                        modifier = Modifier.size(refDp(18f))
                    )
                    Spacer(modifier = Modifier.width(refDp(8f)))
                    Text(
                        text = "TrebleWave",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(13.5f),
                        letterSpacing = 0.01.em,
                        color = SHARE_CARD_BRAND_COLOR,
                        maxLines = 1,
                        softWrap = false,
                        style = noFontPadStyle
                    )
                }

                Spacer(modifier = Modifier.height(refDp(22f)))

                val portraitImage = remember(safePortrait) {
                    safePortrait?.takeUnless { it.isRecycled }?.asImageBitmap()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .background(Color(0xFF222228))
                        .border(refDp(1f), Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (portraitImage != null) {
                        Image(
                            bitmap = portraitImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_music_note),
                            contentDescription = null,
                            tint = SHARE_CARD_BRAND_COLOR,
                            modifier = Modifier.size(refDp(48f))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(refDp(22f)))

                val logoImage = remember(safeLogo) {
                    safeLogo?.takeUnless { it.isRecycled }?.asImageBitmap()
                }
                if (logoImage != null) {
                    Image(
                        bitmap = logoImage,
                        contentDescription = payload.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .heightIn(max = refDp(54f))
                    )
                } else {
                    Text(
                        text = payload.name,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = refSp(24f),
                        lineHeight = refSp(27.5f),
                        letterSpacing = (-0.015).em,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = noFontPadStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!payload.subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(refDp(8f)))
                    Text(
                        text = payload.subtitle,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = refSp(14.5f),
                        lineHeight = refSp(17.5f),
                        color = SHARE_CARD_ARTIST_COLOR,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = noFontPadStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/**
 * Full-screen preview overlay showing the live 9:16 [ArtistShareCard] with Instagram Stories,
 * System Share Sheet, Save to Gallery, and Share Link actions. Automatically fetches official
 * transparent Artist Logos & high-res portraits via [LocalArtistMediaFetcher] when not already passed.
 */
@Composable
internal fun ArtistSharePreviewOverlay(
    payload: ArtistSharePayload,
    onDismiss: () -> Unit,
    onShareLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val artworkLoader = LocalArtworkLoader.current
    val artistMediaFetcher = LocalArtistMediaFetcher.current
    val artistLogosEnabled = LocalArtistLogosEnabled.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val isInstagramAvailable = remember(context) {
        LyricsShareExporter.isInstagramInstalled(context)
    }

    var portraitBitmap by remember(payload.artistId, payload.imageUrl) {
        mutableStateOf(
            ensureSoftwareBitmap(
                payload.imageUrl?.let {
                    artworkLoader?.getMemoryCached(null, it, 1080)
                        ?: artworkLoader?.getMemoryCached(null, it, 512)
                }
            )
        )
    }
    var logoBitmap by remember(payload.artistId, payload.logoUrl) {
        mutableStateOf<Bitmap?>(null)
    }
    var previewBackdropBitmap by remember(payload.artistId, payload.imageUrl) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(payload.artistId, payload.name, payload.imageUrl, payload.logoUrl, artworkLoader, artistMediaFetcher, artistLogosEnabled) {
        val fetchedMedia = if (artistMediaFetcher != null && (payload.logoUrl.isNullOrBlank() || payload.imageUrl.isNullOrBlank())) {
            artistMediaFetcher.getCached(payload.name) ?: artistMediaFetcher.fetchArtistMedia(payload.name)
        } else null

        val effectivePortraitUrl = payload.imageUrl?.takeIf { it.isNotBlank() }
            ?: fetchedMedia?.portraitUrl?.takeIf { it.isNotBlank() }
        val effectiveLogoUrl = if (artistLogosEnabled) {
            payload.logoUrl?.takeIf { it.isNotBlank() }
                ?: fetchedMedia?.logoUrl?.takeIf { it.isNotBlank() }
        } else null

        val loadedPortrait = if (!effectivePortraitUrl.isNullOrBlank()) {
            artworkLoader?.loadBitmapForTrack(null, effectivePortraitUrl, 1080)
        } else null
        val safePortrait = ensureSoftwareBitmap(loadedPortrait) ?: portraitBitmap
        portraitBitmap = safePortrait

        val builtBackdrop = withContext(Dispatchers.Default) {
            buildBlurredStoryBackdropBitmap(safePortrait, outWidth = 540, outHeight = 960)
        }
        val oldBackdrop = previewBackdropBitmap
        previewBackdropBitmap = builtBackdrop
        if (oldBackdrop != null && oldBackdrop !== builtBackdrop && !oldBackdrop.isRecycled) {
            oldBackdrop.recycle()
        }

        if (!effectiveLogoUrl.isNullOrBlank()) {
            val loadedLogo = artworkLoader?.loadTransparentPng(effectiveLogoUrl, maxSizePx = 1200)
            logoBitmap = ensureSoftwareBitmap(loadedLogo)
        }
    }

    DisposableEffect(payload.artistId) {
        onDispose {
            val bmp = previewBackdropBitmap
            previewBackdropBitmap = null
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    var activeAction by remember { mutableStateOf<ShareExportAction?>(null) }
    var savedSuccess by remember(payload.artistId) { mutableStateOf(false) }

    fun performExport(action: ShareExportAction) {
        if (activeAction != null) return
        activeAction = action
        scope.launch {
            try {
                if (action == ShareExportAction.INSTAGRAM) {
                    val (bgBitmap, cardSticker) = withContext(Dispatchers.Default) {
                        val bg = buildBlurredStoryBackdropBitmap(
                            portraitBitmap,
                            STORY_EXPORT_WIDTH,
                            STORY_EXPORT_HEIGHT
                        )
                        val card = renderArtistShareCardStickerBitmap(
                            context = context,
                            payload = payload,
                            portraitBitmap = portraitBitmap,
                            logoBitmap = logoBitmap
                        )
                        bg to card
                    }
                    try {
                        val bgUri = LyricsShareExporter.exportToCacheUri(context, bgBitmap, "treblewave_artist_bg")
                        val stickerUri = LyricsShareExporter.exportToCacheUri(context, cardSticker, "treblewave_artist_card")
                        if (bgUri != null && stickerUri != null) {
                            val launched = LyricsShareExporter.shareLayeredToInstagramStories(
                                context = context,
                                backgroundUri = bgUri,
                                stickerUri = stickerUri,
                                fallbackFullStoryUri = {
                                    val combined = withContext(Dispatchers.Default) {
                                        renderArtistShareStoryBitmap(context, payload, portraitBitmap, logoBitmap, bgBitmap)
                                    }
                                    try {
                                        LyricsShareExporter.exportToCacheUri(context, combined, "treblewave_artist_full")
                                    } finally {
                                        if (!combined.isRecycled) combined.recycle()
                                    }
                                },
                                title = payload.name,
                                chooserTitle = strings.shareArtistTitle
                            )
                            if (!launched) Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to prepare Story image", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        if (!bgBitmap.isRecycled) bgBitmap.recycle()
                        if (!cardSticker.isRecycled) cardSticker.recycle()
                    }
                    return@launch
                }

                val storyBitmap = withContext(Dispatchers.Default) {
                    renderArtistShareStoryBitmap(
                        context = context,
                        payload = payload,
                        portraitBitmap = portraitBitmap,
                        logoBitmap = logoBitmap
                    )
                }
                try {
                    when (action) {
                        ShareExportAction.INSTAGRAM -> Unit
                        ShareExportAction.SYSTEM_SHARE -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap, "treblewave_artist")
                            if (uri != null) {
                                val launched = LyricsShareExporter.shareImageViaSystemSheet(
                                    context = context,
                                    uri = uri,
                                    title = payload.name,
                                    chooserTitle = strings.shareArtistTitle
                                )
                                if (!launched) Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to prepare share image", Toast.LENGTH_SHORT).show()
                            }
                        }
                        ShareExportAction.SAVE_GALLERY -> {
                            val ok = LyricsShareExporter.saveImageToGallery(context, storyBitmap, payload.name)
                            if (ok) {
                                savedSuccess = true
                                Toast.makeText(context, "Saved to Pictures/TrebleWave", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Couldn't save image — try Share instead", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } finally {
                    if (!storyBitmap.isRecycled) storyBitmap.recycle()
                }
            } finally {
                activeAction = null
            }
        }
    }

    val shieldInteraction = remember { MutableInteractionSource() }
    val shareBackdrop = rememberLiquidGlassBackdropState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .clickable(interactionSource = shieldInteraction, indication = null, onClick = {})
    ) {
        SharePreviewAmbientBackdrop(
            blurredBackdropBitmap = previewBackdropBitmap,
            backdropState = shareBackdrop,
            liquidGlass = liquidGlass
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ShareOverlayCircleIconButton(
                    icon = MaterialSymbolsRounded.Close,
                    contentDescription = "Close",
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = onDismiss
                )
                Text(
                    text = strings.shareArtistTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                if (onShareLink != null) {
                    ShareOverlayCircleIconButton(
                        icon = MaterialSymbolsRounded.Link,
                        contentDescription = "Share link",
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = onShareLink
                    )
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewFrameShape = RoundedCornerShape(20.dp)
                ArtistShareCard(
                    payload = payload,
                    portraitBitmap = portraitBitmap,
                    logoBitmap = logoBitmap,
                    blurredBackdropBitmap = previewBackdropBitmap,
                    modifier = Modifier
                        .shadow(
                            elevation = 24.dp,
                            shape = previewFrameShape,
                            ambientColor = Color.Black.copy(alpha = 0.65f),
                            spotColor = Color.Black.copy(alpha = 0.80f)
                        )
                        .clip(previewFrameShape)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), previewFrameShape)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isInstagramAvailable) {
                    SharePrimaryPillButton(
                        label = strings.shareStoriesAction,
                        isBusy = activeAction == ShareExportAction.INSTAGRAM,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.INSTAGRAM) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.InstagramLogo,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.35f)
                    )
                    ShareGlassPillButton(
                        label = strings.menuShare,
                        icon = MaterialSymbolsRounded.Share,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        modifier = Modifier.weight(1f)
                    )
                    ShareGlassPillButton(
                        label = if (savedSuccess) strings.actionSaved else strings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(0.95f)
                    )
                } else {
                    SharePrimaryPillButton(
                        label = strings.menuShare,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Share,
                                contentDescription = null,
                                tint = if (liquidGlass) Color.White else Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.25f)
                    )
                    ShareGlassPillButton(
                        label = if (savedSuccess) strings.actionSaved else strings.actionSave,
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
