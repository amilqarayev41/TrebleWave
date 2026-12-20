package com.amil.treblewave.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.liquidGlassSheen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val cardSurfaceColor = remember(safeArtwork) { computeShareCardSurfaceColor(safeArtwork) }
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

        // 2. Unified dark frosted-glass card centered strictly within Instagram Story safe zones
        val cardShape = RoundedCornerShape(refDp(24f))
        val cardWidth = maxWidth * 0.85f
        val noFontPadStyle = remember {
            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        }

        Box(
            modifier = Modifier
                .padding(vertical = refDp(92f))
                .width(cardWidth)
                .shadow(
                    elevation = refDp(22f),
                    shape = cardShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.56f),
                    spotColor = Color.Black.copy(alpha = 0.68f)
                )
                .clip(cardShape)
                .background(cardSurfaceColor)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.06f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.04f)
                        )
                    )
                )
                .border(
                    width = refDp(1f),
                    color = Color.White.copy(alpha = 0.16f),
                    shape = cardShape
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = refDp(22f), vertical = refDp(20f))
            ) {
                // Header: TrebleWave wave icon + wordmark
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(refDp(16f))
                    )
                    Spacer(modifier = Modifier.width(refDp(6f)))
                    Text(
                        text = "TrebleWave",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(12.5f),
                        letterSpacing = 0.015.em,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        softWrap = false,
                        style = noFontPadStyle
                    )
                }

                Spacer(modifier = Modifier.height(refDp(16f)))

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

                Spacer(modifier = Modifier.height(refDp(18f)))

                // Clean 1.dp horizontal divider separating lyrics and track metadata footer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(refDp(1f))
                        .background(Color.White.copy(alpha = 0.12f))
                )

                Spacer(modifier = Modifier.height(refDp(16f)))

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
                            .size(refDp(44f))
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
                                tint = Color.White.copy(alpha = 0.65f),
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
                            fontSize = refSp(14.5f),
                            lineHeight = refSp(16.8f),
                            letterSpacing = (-0.01).em,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = noFontPadStyle
                        )
                        Spacer(modifier = Modifier.height(refDp(2.5f)))
                        Text(
                            text = track.cleanArtist,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = refSp(12.5f),
                            lineHeight = refSp(14.5f),
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 2,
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
 * Compact Liquid Glass bottom selection bar shown on the Lyrics screen during Selection Mode.
 * Shows Cancel, live selected counter (with gentle 5-line limit feedback), and primary Share/Next button.
 */
@Composable
internal fun LyricsSelectionActionBar(
    selectedCount: Int,
    limitHitNonce: Int,
    isDarkBackdrop: Boolean,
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

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        shape = barShape,
        color = if (liquidGlass) {
            LiquidGlassStyle.playerGlassControlFill(isDarkBackdrop = isDarkBackdrop, selected = false)
                .copy(alpha = 0.84f)
        } else {
            Color(0xFF18181E).copy(alpha = 0.92f)
        },
        contentColor = Color.White,
        border = if (liquidGlass) {
            LiquidGlassStyle.rimBorder(isDark = true)
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
        },
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = true) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Cancel action
            Surface(
                onClick = onCancel,
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                contentColor = Color.White.copy(alpha = 0.88f)
            ) {
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            // Live counter / 5-line limit indicator
            Text(
                text = if (showLimitWarning) {
                    "Max $MAX_LYRICS_SHARE_LINES lines"
                } else {
                    "$selectedCount / $MAX_LYRICS_SHARE_LINES selected"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = counterColor,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    scaleX = counterScale
                    scaleY = counterScale
                }
            )

            // Primary Next / Share CTA
            Surface(
                onClick = { if (canProceed) onContinue() },
                enabled = canProceed,
                shape = RoundedCornerShape(50),
                color = if (canProceed) Color.White else Color.White.copy(alpha = 0.22f),
                contentColor = if (canProceed) Color(0xFF101014) else Color.White.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Next",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0E).copy(alpha = 0.96f))
            .clickable(
                interactionSource = shieldInteraction,
                indication = null,
                onClick = {}
            )
    ) {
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
                    onClick = onBackToSelection
                )

                Text(
                    text = "Share lyrics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )

                ShareOverlayCircleIconButton(
                    icon = MaterialSymbolsRounded.Close,
                    contentDescription = "Close",
                    liquidGlass = liquidGlass,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isInstagramAvailable) {
                    SharePrimaryPillButton(
                        label = "Stories",
                        isBusy = activeAction == ShareExportAction.INSTAGRAM,
                        enabled = activeAction == null,
                        onClick = { performExport(ShareExportAction.INSTAGRAM) },
                        leadingIcon = {
                            InstagramGlyphIcon(
                                tint = Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.35f)
                    )

                    ShareGlassPillButton(
                        label = "Share",
                        icon = MaterialSymbolsRounded.Share,
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        modifier = Modifier.weight(1f)
                    )

                    ShareGlassPillButton(
                        label = if (savedSuccess) "Saved" else "Save",
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(0.95f)
                    )
                } else {
                    SharePrimaryPillButton(
                        label = "Share",
                        isBusy = activeAction == ShareExportAction.SYSTEM_SHARE,
                        enabled = activeAction == null,
                        onClick = { performExport(ShareExportAction.SYSTEM_SHARE) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Share,
                                contentDescription = null,
                                tint = Color(0xFF101014),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.weight(1.25f)
                    )

                    ShareGlassPillButton(
                        label = if (savedSuccess) "Saved" else "Save",
                        icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                        isBusy = activeAction == ShareExportAction.SAVE_GALLERY,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        onClick = { performExport(ShareExportAction.SAVE_GALLERY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareOverlayCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    liquidGlass: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (liquidGlass) {
            LiquidGlassStyle.playerGlassControlFill(isDarkBackdrop = true, selected = false)
        } else {
            Color.White.copy(alpha = 0.12f)
        },
        contentColor = Color.White,
        border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = true) else null,
        modifier = Modifier.size(40.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = true) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SharePrimaryPillButton(
    label: String,
    isBusy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    leadingIcon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = Color.White,
        contentColor = Color(0xFF101014),
        modifier = modifier.height(50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    color = Color(0xFF101014),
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
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (liquidGlass) {
            LiquidGlassStyle.playerGlassControlFill(isDarkBackdrop = true, selected = false)
        } else {
            Color.White.copy(alpha = 0.14f)
        },
        contentColor = Color.White,
        border = if (liquidGlass) LiquidGlassStyle.rimBorder(isDark = true) else null,
        modifier = modifier.height(50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = true) else Modifier)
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
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean minimal Instagram camera-outline vector glyph drawn cleanly at any DPI.
 */
@Composable
private fun InstagramGlyphIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = size.minDimension * 0.11f
        val inset = strokePx * 0.6f
        val side = size.minDimension - inset * 2f
        val corner = side * 0.28f
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset),
            size = Size(side, side),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokePx)
        )
        drawCircle(
            color = tint,
            radius = side * 0.23f,
            center = center,
            style = Stroke(width = strokePx)
        )
        drawCircle(
            color = tint,
            radius = side * 0.065f,
            center = Offset(inset + side * 0.76f, inset + side * 0.24f)
        )
    }
}
