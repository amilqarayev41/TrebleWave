package com.amil.treblewave.ui.screens.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.amil.treblewave.R
import com.amil.treblewave.data.repository.ListeningStatsRepository
import com.amil.treblewave.data.repository.ListeningStatsSummary
import com.amil.treblewave.data.repository.RankedStatItem
import com.amil.treblewave.ui.components.LocalArtworkLoader
import com.amil.treblewave.ui.components.LyricsShareExporter
import com.amil.treblewave.ui.components.SHARE_CARD_ARTIST_COLOR
import com.amil.treblewave.ui.components.SHARE_CARD_BRAND_COLOR
import com.amil.treblewave.ui.components.SHARE_CARD_DIVIDER_COLOR
import com.amil.treblewave.ui.components.SHARE_CARD_FILL_COLOR
import com.amil.treblewave.ui.components.SHARE_CARD_STROKE_COLOR
import com.amil.treblewave.ui.components.STORY_EXPORT_HEIGHT
import com.amil.treblewave.ui.components.STORY_EXPORT_WIDTH
import com.amil.treblewave.ui.components.STORY_REF_WIDTH_DP
import com.amil.treblewave.ui.components.buildBlurredStoryBackdropBitmap
import com.amil.treblewave.ui.components.ensureSoftwareBitmap
import com.amil.treblewave.ui.i18n.AppStrings
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassBackdropState
import com.amil.treblewave.ui.theme.LiquidGlassTier
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassTouchObserver
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.rememberLiquidGlassTouchState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

enum class StatsShareCardType(
    val pillLabel: String,
    val cardTitle: String
) {
    SUMMARY("Summary", "Listening Summary"),
    TOP_SONGS("Top Songs", "Top 5 Songs"),
    TOP_ALBUMS("Top Albums", "Top 5 Albums"),
    TOP_ARTISTS("Top Artists", "Top 5 Artists"),
    TOP_GENRES("Top Genres", "Top 5 Genres")
}

private enum class StatsShareAction {
    INSTAGRAM,
    SYSTEM_SHARE,
    SAVE_GALLERY
}

private fun StatsShareCardType.localizedPillLabel(strings: AppStrings): String = when (this) {
    StatsShareCardType.SUMMARY -> strings.statsSummaryTab
    StatsShareCardType.TOP_SONGS -> strings.statsTopSongsTab
    StatsShareCardType.TOP_ALBUMS -> strings.statsTopAlbumsTab
    StatsShareCardType.TOP_ARTISTS -> strings.statsTopArtistsTab
    StatsShareCardType.TOP_GENRES -> strings.statsTopGenresTab
}

private fun StatsShareCardType.localizedCardTitle(strings: AppStrings): String = when (this) {
    StatsShareCardType.SUMMARY -> strings.statsListeningSummary
    StatsShareCardType.TOP_SONGS -> strings.statsTop5Songs
    StatsShareCardType.TOP_ALBUMS -> strings.statsTop5Albums
    StatsShareCardType.TOP_ARTISTS -> strings.statsTop5Artists
    StatsShareCardType.TOP_GENRES -> strings.statsTop5Genres
}

private fun heroUrlForCardType(summary: ListeningStatsSummary, cardType: StatsShareCardType): String? {
    return when (cardType) {
        StatsShareCardType.SUMMARY -> summary.heroArtworkUrl
        StatsShareCardType.TOP_SONGS -> summary.topSongs.firstOrNull()?.thumbnailUrl ?: summary.heroArtworkUrl
        StatsShareCardType.TOP_ALBUMS -> summary.topAlbums.firstOrNull()?.thumbnailUrl ?: summary.heroArtworkUrl
        StatsShareCardType.TOP_ARTISTS -> summary.topArtists.firstOrNull()?.thumbnailUrl ?: summary.heroArtworkUrl
        StatsShareCardType.TOP_GENRES -> summary.heroArtworkUrl
    }
}

private fun itemsForCardType(summary: ListeningStatsSummary, cardType: StatsShareCardType): List<RankedStatItem> {
    return when (cardType) {
        StatsShareCardType.SUMMARY -> emptyList()
        StatsShareCardType.TOP_SONGS -> summary.topSongs.take(5)
        StatsShareCardType.TOP_ALBUMS -> summary.topAlbums.take(5)
        StatsShareCardType.TOP_ARTISTS -> summary.topArtists.take(5)
        StatsShareCardType.TOP_GENRES -> summary.topGenres.take(5)
    }
}

/**
 * Full-screen 9:16 Listening Stats share card preview matching TrebleWave's frosted dark Story
 * design (`#80000000` fill, `#80FFFFFF` stroke, `#808080` TrebleWave wave branding, blurred cover backdrop).
 */
@Composable
fun ListeningStatsSharePreviewOverlay(
    summary: ListeningStatsSummary,
    initialCardType: StatsShareCardType = StatsShareCardType.SUMMARY,
    onDismiss: () -> Unit,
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

    var selectedCardType by remember(initialCardType) { mutableStateOf(initialCardType) }
    val heroArtUrl = remember(summary, selectedCardType) {
        heroUrlForCardType(summary, selectedCardType)
    }

    var previewBackdropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var itemBitmaps by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var activeAction by remember { mutableStateOf<StatsShareAction?>(null) }
    var savedSuccess by remember(selectedCardType) { mutableStateOf(false) }

    // Load artwork bitmaps for the selected card's items + generate smooth blurred Story backdrop
    LaunchedEffect(summary, selectedCardType, artworkLoader) {
        val urlsNeeded = buildSet {
            heroArtUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            when (selectedCardType) {
                StatsShareCardType.SUMMARY -> {
                    summary.topSongs.firstOrNull()?.thumbnailUrl?.let { add(it) }
                    summary.topAlbums.firstOrNull()?.thumbnailUrl?.let { add(it) }
                    summary.topArtists.firstOrNull()?.thumbnailUrl?.let { add(it) }
                }
                StatsShareCardType.TOP_SONGS -> summary.topSongs.take(5).mapNotNull { it.thumbnailUrl }.forEach { add(it) }
                StatsShareCardType.TOP_ALBUMS -> summary.topAlbums.take(5).mapNotNull { it.thumbnailUrl }.forEach { add(it) }
                StatsShareCardType.TOP_ARTISTS -> summary.topArtists.take(5).mapNotNull { it.thumbnailUrl }.forEach { add(it) }
                StatsShareCardType.TOP_GENRES -> Unit
            }
        }

        val loadedMap = linkedMapOf<String, Bitmap>()
        if (artworkLoader != null) {
            for (url in urlsNeeded) {
                val bmp = ensureSoftwareBitmap(
                    artworkLoader.getMemoryCached(null, url, 512)
                        ?: artworkLoader.loadBitmapForTrack(null, url, 512)
                )
                if (bmp != null) {
                    loadedMap[url] = bmp
                }
            }
        }
        itemBitmaps = loadedMap

        val backdropSource = heroArtUrl?.let { loadedMap[it] } ?: loadedMap.values.firstOrNull()
        val builtBackdrop = withContext(Dispatchers.Default) {
            buildBlurredStoryBackdropBitmap(backdropSource, outWidth = 540, outHeight = 960)
        }
        val oldBackdrop = previewBackdropBitmap
        previewBackdropBitmap = builtBackdrop
        if (oldBackdrop != null && oldBackdrop !== builtBackdrop && !oldBackdrop.isRecycled) {
            oldBackdrop.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val bmp = previewBackdropBitmap
            previewBackdropBitmap = null
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    fun performExport(action: StatsShareAction) {
        if (activeAction != null) return
        activeAction = action
        scope.launch {
            try {
                val backdropSource = heroArtUrl?.let { url ->
                    itemBitmaps[url] ?: ensureSoftwareBitmap(artworkLoader?.loadBitmapForTrack(null, url, 1080))
                } ?: itemBitmaps.values.firstOrNull()

                val storyBitmap = withContext(Dispatchers.Default) {
                    renderListeningStatsStoryBitmap(
                        context = context,
                        summary = summary,
                        cardType = selectedCardType,
                        backdropSourceBitmap = backdropSource,
                        itemBitmaps = itemBitmaps,
                        strings = strings
                    )
                }
                try {
                    val shareTitle = "TrebleWave — ${selectedCardType.localizedCardTitle(strings)}"
                    when (action) {
                        StatsShareAction.INSTAGRAM -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap)
                            if (uri != null) {
                                val ok = LyricsShareExporter.shareImageToInstagramStories(
                                    context = context,
                                    uri = uri,
                                    title = shareTitle,
                                    chooserTitle = strings.shareStatsTitle
                                )
                                if (!ok) Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to prepare Story image", Toast.LENGTH_SHORT).show()
                            }
                        }

                        StatsShareAction.SYSTEM_SHARE -> {
                            val uri = LyricsShareExporter.exportToCacheUri(context, storyBitmap)
                            if (uri != null) {
                                val ok = LyricsShareExporter.shareImageViaSystemSheet(
                                    context = context,
                                    uri = uri,
                                    title = shareTitle,
                                    chooserTitle = strings.shareStatsTitle
                                )
                                if (!ok) Toast.makeText(context, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to prepare share image", Toast.LENGTH_SHORT).show()
                            }
                        }

                        StatsShareAction.SAVE_GALLERY -> {
                            val ok = LyricsShareExporter.saveImageToGallery(
                                context = context,
                                storyBitmap = storyBitmap,
                                titleSlug = "Stats_${selectedCardType.pillLabel}"
                            )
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
    val reducedMotion = LocalReducedMotion.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .clickable(interactionSource = shieldInteraction, indication = null, onClick = {})
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(
                    shareBackdrop,
                    enabled = liquidGlass,
                    snapshotKey = previewBackdropBitmap,
                    captureHaze = true,
                    captureKyant = false
                )
                .background(Color(0xFF0A0A0A))
        ) {
            if (previewBackdropBitmap != null && !previewBackdropBitmap!!.isRecycled) {
                val bmpImg = remember(previewBackdropBitmap) { previewBackdropBitmap!!.asImageBitmap() }
                Image(
                    bitmap = bmpImg,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.36f }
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val backTouch = rememberLiquidGlassTouchState()
                val backScale by animateFloatAsState(
                    targetValue = if (!reducedMotion && backTouch.isPressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "stats_share_back_scale"
                )
                val backInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer {
                            scaleX = backScale
                            scaleY = backScale
                        }
                        .liquidGlassTouchObserver(backTouch, enabled = liquidGlass)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = Color(0xFF181C26).copy(alpha = 0.62f),
                                    isDark = true,
                                    borderWidth = 0.9.dp,
                                    backdrop = shareBackdrop,
                                    tier = LiquidGlassTier.CLEAR_FLOATING,
                                    cornerRadius = 20.dp,
                                    tintColor = Color(0xFF141822)
                                )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f), CircleShape)
                                    .border(0.85.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            }
                        )
                        .clickable(
                            interactionSource = backInteraction,
                            indication = null,
                            onClick = onDismiss
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = strings.shareStatsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.size(40.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Full-width Card Type Selector Pills with smooth horizontal edge fade-out dissolve
            val chipsListState = rememberLazyListState()
            LazyRow(
                state = chipsListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fadeWidth = 28.dp.toPx().coerceAtMost(size.width * 0.14f)
                        val fadeFrac = (fadeWidth / size.width.coerceAtLeast(1f)).coerceIn(0.02f, 0.16f)
                        val fadeLeft = chipsListState.canScrollBackward
                        val fadeRight = chipsListState.canScrollForward
                        if (fadeLeft || fadeRight) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to if (fadeLeft) Color.Transparent else Color.Black,
                                    fadeFrac to Color.Black,
                                    (1f - fadeFrac) to Color.Black,
                                    1.0f to if (fadeRight) Color.Transparent else Color.Black
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(StatsShareCardType.entries, key = { it.name }) { type ->
                    val isSelected = selectedCardType == type
                    Box(
                        modifier = Modifier
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = CircleShape,
                                        fillColor = if (isSelected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f),
                                        isDark = true,
                                        borderWidth = if (isSelected) 1.05.dp else 0.85.dp,
                                        strength = if (isSelected) 1.18f else 0.96f,
                                        backdrop = shareBackdrop,
                                        tier = if (isSelected) LiquidGlassTier.PRIMARY_LUMINOUS else LiquidGlassTier.CLEAR_FLOATING,
                                        cornerRadius = 18.dp,
                                        tintColor = if (isSelected) Color.White else Color(0xFF141822)
                                    )
                                } else {
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.10f), CircleShape)
                                        .border(
                                            BorderStroke(0.85.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.18f)),
                                            CircleShape
                                        )
                                }
                            )
                            .clickable { selectedCardType = type }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = type.localizedPillLabel(strings),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (!liquidGlass && isSelected) Color(0xFF101010) else Color.White.copy(alpha = if (isSelected) 1f else 0.88f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Centered 9:16 Live Story Card Preview
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                ListeningStatsShareCard(
                    summary = summary,
                    cardType = selectedCardType,
                    previewBackdropBitmap = previewBackdropBitmap,
                    itemBitmaps = itemBitmaps,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(22.dp)
                        )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Export Actions (Stories / Share / Save)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isInstagramAvailable) {
                    StatsShareActionPill(
                        label = strings.shareStoriesAction,
                        icon = MaterialSymbolsRounded.InstagramLogo,
                        isPrimary = true,
                        isLoading = activeAction == StatsShareAction.INSTAGRAM,
                        enabled = activeAction == null,
                        liquidGlass = liquidGlass,
                        backdrop = shareBackdrop,
                        onClick = { performExport(StatsShareAction.INSTAGRAM) },
                        modifier = Modifier.weight(1.15f)
                    )
                }

                StatsShareActionPill(
                    label = strings.menuShare,
                    icon = MaterialSymbolsRounded.Share,
                    isPrimary = !isInstagramAvailable,
                    isLoading = activeAction == StatsShareAction.SYSTEM_SHARE,
                    enabled = activeAction == null,
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = { performExport(StatsShareAction.SYSTEM_SHARE) },
                    modifier = Modifier.weight(1f)
                )

                StatsShareActionPill(
                    label = if (savedSuccess) strings.actionSaved else strings.actionSave,
                    icon = if (savedSuccess) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.Download,
                    isPrimary = false,
                    isLoading = activeAction == StatsShareAction.SAVE_GALLERY,
                    enabled = activeAction == null,
                    liquidGlass = liquidGlass,
                    backdrop = shareBackdrop,
                    onClick = { performExport(StatsShareAction.SAVE_GALLERY) },
                    modifier = Modifier.weight(0.95f)
                )
            }
        }
    }
}

@Composable
private fun StatsShareActionPill(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    isLoading: Boolean,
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
        label = "stats_pill_scale_x"
    )
    val pressScaleY by animateFloatAsState(
        targetValue = if (!reducedMotion && touchState.isPressed && enabled) 0.945f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "stats_pill_scale_y"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (isPrimary) Color.White else Color.White.copy(alpha = 0.12f)
    val contentColor = if (isPrimary && !liquidGlass) Color(0xFF101010) else Color.White
    Row(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = pressScaleX
                scaleY = pressScaleY
            }
            .liquidGlassTouchObserver(touchState, enabled = enabled && liquidGlass)
            .then(
                when {
                    liquidGlass && isPrimary -> Modifier.liquidGlassPill(
                        shape = CircleShape,
                        fillColor = Color.White.copy(alpha = 0.24f),
                        isDark = true,
                        borderWidth = 1.1.dp,
                        strength = 1.18f,
                        backdrop = backdrop,
                        tier = LiquidGlassTier.PRIMARY_LUMINOUS,
                        cornerRadius = 24.dp,
                        tintColor = Color.White
                    )
                    liquidGlass -> Modifier.liquidGlassPill(
                        shape = CircleShape,
                        fillColor = Color(0xFF181C26).copy(alpha = 0.62f),
                        isDark = true,
                        borderWidth = 0.9.dp,
                        backdrop = backdrop,
                        tier = LiquidGlassTier.CLEAR_FLOATING,
                        cornerRadius = 24.dp,
                        tintColor = Color(0xFF141822)
                    )
                    isPrimary -> Modifier
                        .clip(CircleShape)
                        .background(bgColor, CircleShape)
                    else -> Modifier
                        .clip(CircleShape)
                        .background(bgColor, CircleShape)
                        .border(BorderStroke(0.9.dp, Color.White.copy(alpha = 0.22f)), CircleShape)
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = contentColor
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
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

@Composable
fun ListeningStatsShareCard(
    summary: ListeningStatsSummary,
    cardType: StatsShareCardType,
    previewBackdropBitmap: Bitmap?,
    itemBitmaps: Map<String, Bitmap>,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val strings = LocalAppStrings.current

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .background(Color(0xFF121216)),
        contentAlignment = Alignment.Center
    ) {
        val scale = (maxWidth.value / STORY_REF_WIDTH_DP).coerceAtLeast(0.25f)
        fun refDp(v: Float): Dp = (v * scale).dp
        fun refSp(v: Float) = with(density) { (v * scale).dp.toSp() }

        val noFontPadStyle = remember {
            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        }

        // 1. Blurred Story Backdrop
        val backdropImage = remember(previewBackdropBitmap) {
            previewBackdropBitmap?.takeUnless { it.isRecycled }?.asImageBitmap()
        }
        if (backdropImage != null) {
            Image(
                bitmap = backdropImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Centered frosted dark card (`#80000000` fill + `1dp` `#80FFFFFF` border)
        val cardShape = RoundedCornerShape(refDp(22f))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .shadow(
                    elevation = refDp(20f),
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.65f),
                    spotColor = Color.Black.copy(alpha = 0.75f)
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
                        start = refDp(18f),
                        end = refDp(18f),
                        top = refDp(18f),
                        bottom = refDp(20f)
                    )
            ) {
                // Header: TrebleWave wave icon + wordmark in `#808080`
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = SHARE_CARD_BRAND_COLOR,
                        modifier = Modifier.size(refDp(17f))
                    )
                    Spacer(modifier = Modifier.width(refDp(7f)))
                    Text(
                        text = "TrebleWave",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = refSp(13f),
                        letterSpacing = 0.01.em,
                        color = SHARE_CARD_BRAND_COLOR,
                        maxLines = 1,
                        softWrap = false,
                        style = noFontPadStyle
                    )
                }

                Spacer(modifier = Modifier.height(refDp(14f)))

                // Card Title & Total Duration subtitle
                val songsUnit = if (summary.uniqueSongsCount == 1) strings.labelSongSingular else strings.labelSongsUnit
                Text(
                    text = cardType.localizedCardTitle(strings),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = refSp(20f),
                    lineHeight = refSp(23f),
                    letterSpacing = (-0.015).em,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = noFontPadStyle
                )
                Spacer(modifier = Modifier.height(refDp(3f)))
                Text(
                    text = "${ListeningStatsRepository.formatDuration(summary.totalListenedMs)} ${strings.statsListenedLabel} • ${summary.uniqueSongsCount} $songsUnit",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = refSp(12f),
                    color = SHARE_CARD_ARTIST_COLOR,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = noFontPadStyle
                )

                Spacer(modifier = Modifier.height(refDp(13f)))
                HorizontalDivider(thickness = refDp(0.8f), color = SHARE_CARD_DIVIDER_COLOR)
                Spacer(modifier = Modifier.height(refDp(13f)))

                if (cardType == StatsShareCardType.SUMMARY) {
                    // Big Total Time Highlight
                    Text(
                        text = ListeningStatsRepository.formatDuration(summary.totalListenedMs),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = refSp(34f),
                        lineHeight = refSp(38f),
                        letterSpacing = (-0.02).em,
                        color = Color.White,
                        maxLines = 1,
                        style = noFontPadStyle
                    )
                    Text(
                        text = strings.statsTotalListeningTime,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = refSp(11.5f),
                        color = SHARE_CARD_ARTIST_COLOR,
                        maxLines = 1,
                        style = noFontPadStyle
                    )

                    Spacer(modifier = Modifier.height(refDp(15f)))

                    val highlights = listOfNotNull(
                        summary.topSongs.firstOrNull()?.let { Triple(strings.statsTopSongBadge, it, false) },
                        summary.topAlbums.firstOrNull()?.let { Triple(strings.statsTopAlbumBadge, it, false) },
                        summary.topArtists.firstOrNull()?.let { Triple(strings.statsTopArtistBadge, it, true) },
                        summary.topGenres.firstOrNull()?.let { Triple(strings.statsTopGenreBadge, it, false) }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(refDp(11f))) {
                        highlights.forEach { (label, item, isCircle) ->
                            val bmp = item.thumbnailUrl?.let { itemBitmaps[it] }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (label != strings.statsTopGenreBadge) {
                                    StatsShareThumb(
                                        bitmap = bmp,
                                        size = refDp(36f),
                                        isCircle = isCircle,
                                        cornerRadius = refDp(7f)
                                    )
                                    Spacer(modifier = Modifier.width(refDp(10f)))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = refSp(9f),
                                        letterSpacing = 0.08.em,
                                        color = SHARE_CARD_BRAND_COLOR,
                                        maxLines = 1,
                                        style = noFontPadStyle
                                    )
                                    Spacer(modifier = Modifier.height(refDp(1.5f)))
                                    Text(
                                        text = item.title,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = refSp(13.5f),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = noFontPadStyle
                                    )
                                    if (!item.subtitle.isNullOrBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Normal,
                                            fontSize = refSp(11f),
                                            color = SHARE_CARD_ARTIST_COLOR,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = noFontPadStyle
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(refDp(8f)))
                                Text(
                                    text = ListeningStatsRepository.formatDuration(item.listenedMs),
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = refSp(11.5f),
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = noFontPadStyle
                                )
                            }
                        }
                    }
                } else {
                    val items = itemsForCardType(summary, cardType)
                    val isArtistList = cardType == StatsShareCardType.TOP_ARTISTS
                    val isGenreList = cardType == StatsShareCardType.TOP_GENRES
                    val maxItemMs = items.firstOrNull()?.listenedMs?.coerceAtLeast(1L) ?: 1L

                    if (items.isEmpty()) {
                        Text(
                            text = strings.statsKeepListeningUnlock,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = refSp(13f),
                            color = SHARE_CARD_ARTIST_COLOR,
                            modifier = Modifier.padding(vertical = refDp(24f)),
                            style = noFontPadStyle
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(refDp(12f))) {
                            items.forEachIndexed { idx, item ->
                                val bmp = item.thumbnailUrl?.let { itemBitmaps[it] }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = refSp(14f),
                                        color = if (idx == 0) Color.White else SHARE_CARD_ARTIST_COLOR,
                                        modifier = Modifier.width(refDp(18f)),
                                        style = noFontPadStyle
                                    )
                                    if (!isGenreList) {
                                        StatsShareThumb(
                                            bitmap = bmp,
                                            size = refDp(38f),
                                            isCircle = isArtistList,
                                            cornerRadius = refDp(7f)
                                        )
                                        Spacer(modifier = Modifier.width(refDp(10f)))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = refSp(13.5f),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = noFontPadStyle
                                        )
                                        if (!item.subtitle.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(refDp(1.5f)))
                                            Text(
                                                text = item.subtitle,
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.Normal,
                                                fontSize = refSp(11f),
                                                color = SHARE_CARD_ARTIST_COLOR,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = noFontPadStyle
                                            )
                                        } else if (isGenreList) {
                                            Spacer(modifier = Modifier.height(refDp(4f)))
                                            val frac = (item.listenedMs.toFloat() / maxItemMs.toFloat()).coerceIn(0.08f, 1f)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.92f)
                                                    .height(refDp(4.5f))
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.16f))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(frac)
                                                        .fillMaxHeight()
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.85f))
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(refDp(8f)))
                                    Text(
                                        text = ListeningStatsRepository.formatDuration(item.listenedMs),
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = refSp(11.5f),
                                        color = Color.White.copy(alpha = 0.86f),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = noFontPadStyle
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsShareThumb(
    bitmap: Bitmap?,
    size: Dp,
    isCircle: Boolean,
    cornerRadius: Dp
) {
    val shape = if (isCircle) CircleShape else RoundedCornerShape(cornerRadius)
    val safeImg = remember(bitmap) { bitmap?.takeUnless { it.isRecycled }?.asImageBitmap() }
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF222228)),
        contentAlignment = Alignment.Center
    ) {
        if (safeImg != null) {
            Image(
                bitmap = safeImg,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                painter = painterResource(id = R.drawable.ic_music_note),
                contentDescription = null,
                tint = SHARE_CARD_BRAND_COLOR,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

/**
 * Renders the exact 1080×1920 high-resolution PNG matching [ListeningStatsShareCard] for
 * Instagram Stories, Android Share Sheet, and Gallery export.
 */
internal fun renderListeningStatsStoryBitmap(
    context: Context,
    summary: ListeningStatsSummary,
    cardType: StatsShareCardType,
    backdropSourceBitmap: Bitmap?,
    itemBitmaps: Map<String, Bitmap>,
    strings: AppStrings = AppStrings()
): Bitmap {
    val w = STORY_EXPORT_WIDTH
    val h = STORY_EXPORT_HEIGHT
    val unit = w / STORY_REF_WIDTH_DP // 3.0 px per reference dp
    fun px(refDp: Float): Float = refDp * unit

    val outBitmap = buildBlurredStoryBackdropBitmap(backdropSourceBitmap, w, h)
    val canvas = Canvas(outBitmap)

    val interBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_bold) }
        .getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interSemiBold = runCatching { ResourcesCompat.getFont(context, R.font.inter_semibold) }
        .getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val interMedium = runCatching { ResourcesCompat.getFont(context, R.font.inter_medium) }
        .getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    val interRegular = runCatching { ResourcesCompat.getFont(context, R.font.inter_regular) }
        .getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    val cardWidth = w * 0.86f
    val padH = px(18f)
    val padTop = px(18f)
    val padBottom = px(20f)
    val innerWidth = (cardWidth - padH * 2f).roundToInt().coerceAtLeast(100)

    fun singleLineLayout(text: String, paint: TextPaint, maxW: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, maxW.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_BRAND_COLOR.toArgb()
        textSize = px(13f)
        typeface = interSemiBold
    }
    val cardTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = px(20f)
        typeface = interBold
        letterSpacing = -0.015f
    }
    val cardSubtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
        textSize = px(12f)
        typeface = interRegular
    }
    val heroBigPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = px(34f)
        typeface = interBold
        letterSpacing = -0.02f
    }
    val labelSmallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_BRAND_COLOR.toArgb()
        textSize = px(9f)
        typeface = interSemiBold
        letterSpacing = 0.08f
    }
    val rowTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = px(13.5f)
        typeface = interBold
    }
    val rowSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
        textSize = px(11f)
        typeface = interRegular
    }
    val durationPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(220, 255, 255, 255)
        textSize = px(11.5f)
        typeface = interSemiBold
    }
    val rankPaintTop = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = px(14f)
        typeface = interBold
    }
    val rankPaintRest = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_ARTIST_COLOR.toArgb()
        textSize = px(14f)
        typeface = interBold
    }

    val headerH = px(20f)
    val songsUnit = if (summary.uniqueSongsCount == 1) strings.labelSongSingular else strings.labelSongsUnit
    val titleLayout = singleLineLayout(cardType.localizedCardTitle(strings), cardTitlePaint, innerWidth)
    val subtitleText = "${ListeningStatsRepository.formatDuration(summary.totalListenedMs)} ${strings.statsListenedLabel} • ${summary.uniqueSongsCount} $songsUnit"
    val subtitleLayout = singleLineLayout(subtitleText, cardSubtitlePaint, innerWidth)

    // Pre-calculate body height for exact vertical centering
    val summaryHighlights = if (cardType == StatsShareCardType.SUMMARY) {
        listOfNotNull(
            summary.topSongs.firstOrNull()?.let { Triple(strings.statsTopSongBadge, it, false) },
            summary.topAlbums.firstOrNull()?.let { Triple(strings.statsTopAlbumBadge, it, false) },
            summary.topArtists.firstOrNull()?.let { Triple(strings.statsTopArtistBadge, it, true) },
            summary.topGenres.firstOrNull()?.let { Triple(strings.statsTopGenreBadge, it, false) }
        )
    } else emptyList()
    val rankedItems = itemsForCardType(summary, cardType)

    val bodyHeight = if (cardType == StatsShareCardType.SUMMARY) {
        val heroH = px(40f) + px(14f) + px(15f)
        val rowH = px(40f)
        val rowsGap = px(11f)
        heroH + if (summaryHighlights.isEmpty()) px(24f) else {
            summaryHighlights.size * rowH + (summaryHighlights.size - 1) * rowsGap
        }
    } else {
        if (rankedItems.isEmpty()) {
            px(48f)
        } else {
            val rowH = if (cardType == StatsShareCardType.TOP_GENRES) px(32f) else px(40f)
            val rowsGap = px(12f)
            rankedItems.size * rowH + (rankedItems.size - 1) * rowsGap
        }
    }

    val cardHeight = padTop +
        headerH + px(14f) +
        titleLayout.height + px(3f) +
        subtitleLayout.height +
        px(13f) + px(1f) + px(13f) +
        bodyHeight +
        padBottom

    val cardLeft = (w - cardWidth) * 0.5f
    val cardTop = ((h - cardHeight) * 0.5f).coerceIn(h * 0.11f, h * 0.30f)
    val cardRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)
    val cardCorner = px(22f)

    // Ambient card shadow
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(145, 0, 0, 0)
        maskFilter = BlurMaskFilter(px(22f), BlurMaskFilter.Blur.NORMAL)
    }
    val shadowRect = RectF(cardRect).apply { offset(0f, px(9f)) }
    canvas.drawRoundRect(shadowRect, cardCorner, cardCorner, shadowPaint)

    // Card Fill (`#80000000`) & Stroke (`#80FFFFFF`)
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_FILL_COLOR.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(cardRect, cardCorner, cardCorner, fillPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_STROKE_COLOR.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = px(1f)
    }
    val borderInset = px(0.5f)
    canvas.drawRoundRect(
        RectF(cardRect.left + borderInset, cardRect.top + borderInset, cardRect.right - borderInset, cardRect.bottom - borderInset),
        cardCorner,
        cardCorner,
        borderPaint
    )

    val contentLeft = cardRect.left + padH
    val contentRight = cardRect.right - padH
    var cursorY = cardRect.top + padTop

    // Header: TrebleWave wave icon + wordmark
    val waveSize = px(17f)
    val waveDrawable = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
    if (waveDrawable != null) {
        DrawableCompat.setTint(waveDrawable, SHARE_CARD_BRAND_COLOR.toArgb())
        val topY = (cursorY + (headerH - waveSize) * 0.5f).roundToInt()
        waveDrawable.setBounds(
            contentLeft.roundToInt(),
            topY,
            (contentLeft + waveSize).roundToInt(),
            (topY + waveSize).roundToInt()
        )
        waveDrawable.draw(canvas)
    }
    val brandFm = brandPaint.fontMetrics
    val brandBaseline = cursorY + (headerH - (brandFm.descent - brandFm.ascent)) * 0.5f - brandFm.ascent
    canvas.drawText("TrebleWave", contentLeft + waveSize + px(7f), brandBaseline, brandPaint)
    cursorY += headerH + px(14f)

    // Title & Subtitle
    canvas.save()
    canvas.translate(contentLeft, cursorY)
    titleLayout.draw(canvas)
    canvas.translate(0f, titleLayout.height + px(3f))
    subtitleLayout.draw(canvas)
    canvas.restore()
    cursorY += titleLayout.height + px(3f) + subtitleLayout.height + px(13f)

    // Divider
    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SHARE_CARD_DIVIDER_COLOR.toArgb()
        strokeWidth = px(0.8f)
    }
    canvas.drawLine(contentLeft, cursorY, contentRight, cursorY, dividerPaint)
    cursorY += px(14f)

    fun drawThumb(bmp: Bitmap?, left: Float, top: Float, size: Float, isCircle: Boolean, corner: Float) {
        val rect = RectF(left, top, left + size, top + size)
        val safeBmp = ensureSoftwareBitmap(bmp)
        if (safeBmp != null && safeBmp.width > 0 && safeBmp.height > 0) {
            val shader = BitmapShader(safeBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val m = Matrix()
            val sc = max(size / safeBmp.width.toFloat(), size / safeBmp.height.toFloat())
            val dx = left + (size - safeBmp.width * sc) * 0.5f
            val dy = top + (size - safeBmp.height * sc) * 0.5f
            m.setScale(sc, sc)
            m.postTranslate(dx, dy)
            shader.setLocalMatrix(m)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
            if (isCircle) {
                canvas.drawOval(rect, p)
            } else {
                canvas.drawRoundRect(rect, corner, corner, p)
            }
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(255, 34, 34, 40) }
            if (isCircle) canvas.drawOval(rect, bg) else canvas.drawRoundRect(rect, corner, corner, bg)
            val note = ContextCompat.getDrawable(context, R.drawable.ic_music_note)?.mutate()
            if (note != null) {
                DrawableCompat.setTint(note, SHARE_CARD_BRAND_COLOR.toArgb())
                val pad = (size * 0.28f).roundToInt()
                note.setBounds(
                    rect.left.roundToInt() + pad,
                    rect.top.roundToInt() + pad,
                    rect.right.roundToInt() - pad,
                    rect.bottom.roundToInt() - pad
                )
                note.draw(canvas)
            }
        }
    }

    if (cardType == StatsShareCardType.SUMMARY) {
        val heroDuration = ListeningStatsRepository.formatDuration(summary.totalListenedMs)
        val heroLayout = singleLineLayout(heroDuration, heroBigPaint, innerWidth)
        val capPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SHARE_CARD_ARTIST_COLOR.toArgb()
            textSize = px(11.5f)
            typeface = interMedium
        }
        val capLayout = singleLineLayout(strings.statsTotalListeningTime, capPaint, innerWidth)
        canvas.save()
        canvas.translate(contentLeft, cursorY)
        heroLayout.draw(canvas)
        canvas.translate(0f, heroLayout.height + px(2f))
        capLayout.draw(canvas)
        canvas.restore()
        cursorY += px(40f) + px(14f) + px(15f)

        val thumbSize = px(36f)
        val rowH = px(40f)
        val rowGap = px(11f)
        summaryHighlights.forEach { (label, item, isCircle) ->
            val durStr = ListeningStatsRepository.formatDuration(item.listenedMs)
            val durW = durationPaint.measureText(durStr)
            var textLeft = contentLeft
            if (label != strings.statsTopGenreBadge) {
                drawThumb(
                    bmp = item.thumbnailUrl?.let { itemBitmaps[it] },
                    left = contentLeft,
                    top = cursorY + (rowH - thumbSize) * 0.5f,
                    size = thumbSize,
                    isCircle = isCircle,
                    corner = px(7f)
                )
                textLeft += thumbSize + px(10f)
            }
            val availW = (contentRight - durW - px(10f) - textLeft).roundToInt().coerceAtLeast(60)
            val lblLayout = singleLineLayout(label, labelSmallPaint, availW)
            val tLayout = singleLineLayout(item.title, rowTitlePaint, availW)
            val sLayout = item.subtitle?.takeIf { it.isNotBlank() }?.let {
                singleLineLayout(it, rowSubPaint, availW)
            }
            val textBlockH = lblLayout.height + px(2f) + tLayout.height + (sLayout?.height ?: 0)
            val textTop = cursorY + (rowH - textBlockH) * 0.5f
            canvas.save()
            canvas.translate(textLeft, textTop)
            lblLayout.draw(canvas)
            canvas.translate(0f, lblLayout.height + px(2f))
            tLayout.draw(canvas)
            if (sLayout != null) {
                canvas.translate(0f, tLayout.height.toFloat())
                sLayout.draw(canvas)
            }
            canvas.restore()

            val dFm = durationPaint.fontMetrics
            val dBaseline = cursorY + (rowH - (dFm.descent - dFm.ascent)) * 0.5f - dFm.ascent
            canvas.drawText(durStr, contentRight - durW, dBaseline, durationPaint)
            cursorY += rowH + rowGap
        }
    } else {
        val isArtistList = cardType == StatsShareCardType.TOP_ARTISTS
        val isGenreList = cardType == StatsShareCardType.TOP_GENRES
        val maxMs = rankedItems.firstOrNull()?.listenedMs?.coerceAtLeast(1L) ?: 1L
        val rowH = if (isGenreList) px(32f) else px(40f)
        val rowGap = px(12f)
        val rankW = px(18f)
        val thumbSize = px(38f)

        rankedItems.forEachIndexed { idx, item ->
            val durStr = ListeningStatsRepository.formatDuration(item.listenedMs)
            val durW = durationPaint.measureText(durStr)
            val rPaint = if (idx == 0) rankPaintTop else rankPaintRest
            val rFm = rPaint.fontMetrics
            val rBaseline = cursorY + (rowH - (rFm.descent - rFm.ascent)) * 0.5f - rFm.ascent
            canvas.drawText("${idx + 1}", contentLeft, rBaseline, rPaint)

            var textLeft = contentLeft + rankW
            if (!isGenreList) {
                drawThumb(
                    bmp = item.thumbnailUrl?.let { itemBitmaps[it] },
                    left = textLeft,
                    top = cursorY + (rowH - thumbSize) * 0.5f,
                    size = thumbSize,
                    isCircle = isArtistList,
                    corner = px(7f)
                )
                textLeft += thumbSize + px(10f)
            }

            val availW = (contentRight - durW - px(10f) - textLeft).roundToInt().coerceAtLeast(60)
            val tLayout = singleLineLayout(item.title, rowTitlePaint, availW)
            val sLayout = item.subtitle?.takeIf { it.isNotBlank() }?.let {
                singleLineLayout(it, rowSubPaint, availW)
            }

            if (isGenreList) {
                val barH = px(4.5f)
                val blockH = tLayout.height + px(5f) + barH
                val topY = cursorY + (rowH - blockH) * 0.5f
                canvas.save()
                canvas.translate(textLeft, topY)
                tLayout.draw(canvas)
                canvas.restore()

                val barTop = topY + tLayout.height + px(5f)
                val barTotalW = availW * 0.92f
                val barBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(42, 255, 255, 255) }
                canvas.drawRoundRect(RectF(textLeft, barTop, textLeft + barTotalW, barTop + barH), barH / 2f, barH / 2f, barBg)
                val frac = (item.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0.08f, 1f)
                val barFg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(218, 255, 255, 255) }
                canvas.drawRoundRect(RectF(textLeft, barTop, textLeft + barTotalW * frac, barTop + barH), barH / 2f, barH / 2f, barFg)
            } else {
                val blockH = tLayout.height + (sLayout?.let { px(2f) + it.height } ?: 0f)
                val topY = cursorY + (rowH - blockH) * 0.5f
                canvas.save()
                canvas.translate(textLeft, topY)
                tLayout.draw(canvas)
                if (sLayout != null) {
                    canvas.translate(0f, tLayout.height + px(2f))
                    sLayout.draw(canvas)
                }
                canvas.restore()
            }

            val dFm = durationPaint.fontMetrics
            val dBaseline = cursorY + (rowH - (dFm.descent - dFm.ascent)) * 0.5f - dFm.ascent
            canvas.drawText(durStr, contentRight - durW, dBaseline, durationPaint)
            cursorY += rowH + rowGap
        }
    }

    return outBitmap
}
