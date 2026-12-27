package com.amil.treblewave.ui.screens.stats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.R
import com.amil.treblewave.data.repository.ListeningStatsRepository
import com.amil.treblewave.data.repository.ListeningStatsSummary
import com.amil.treblewave.data.repository.RankedStatItem
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState

@Composable
fun ListeningStatsScreen(
    listeningStatsRepository: ListeningStatsRepository,
    onBack: () -> Unit,
    onShareStats: (ListeningStatsSummary, StatsShareCardType) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
    val floatingBottomInset = LocalFloatingBottomInset.current
    val density = LocalDensity.current

    val summary by remember(listeningStatsRepository) {
        listeningStatsRepository.observeSummary()
    }.collectAsStateWithLifecycle(initialValue = ListeningStatsSummary())

    BackHandler(enabled = !isNowPlayingExpanded, onBack = onBack)

    val listState = rememberLazyListState()
    val backdrop = rememberLiquidGlassBackdropState()
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTopPadding + 62.dp
    val blurRampPx = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val scrollBlurStrength by remember(listState, blurRampPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurRampPx).coerceIn(0f, 1f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(backdrop, enabled = liquidGlass || progressiveBlurTopBar),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topBarClearance + 8.dp,
                bottom = floatingBottomInset + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "stats_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_music_note),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Listening Stats",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "All-time listening activity on this device",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            if (summary.isEmpty) {
                item(key = "stats_empty") {
                    StatsSurfaceCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 34.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_music_note),
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "Your stats start here",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Stream songs on TrebleWave to build your All-Time top songs, albums, artists, and genres — all stored privately on your device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // Hero Total Listening Time Card
                item(key = "stats_hero") {
                    StatsSurfaceCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "TOTAL LISTENING TIME",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = cs.primary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = ListeningStatsRepository.formatDuration(summary.totalListenedMs),
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.onSurface,
                                        maxLines = 1
                                    )
                                }
                                if (!summary.heroArtworkUrl.isNullOrBlank()) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = summary.heroArtworkUrl,
                                        contentDescription = null,
                                        cornerRadius = 14.dp,
                                        targetSizePx = 256,
                                        modifier = Modifier.size(64.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatSummaryPill(
                                    label = "${summary.uniqueSongsCount} songs",
                                    modifier = Modifier.weight(1f)
                                )
                                StatSummaryPill(
                                    label = "${summary.totalPlaysCount} plays",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            LiquidGlassActionPillButton(
                                onClick = { onShareStats(summary, StatsShareCardType.SUMMARY) },
                                selected = true,
                                height = 42.dp,
                                contentColor = cs.primary,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Share Listening Summary",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Top 5 Songs
                item(key = "stats_top_songs") {
                    RankedStatsSection(
                        title = "Top 5 Songs",
                        items = summary.topSongs,
                        isCircleArtwork = false,
                        isGenreList = false,
                        emptyHint = "Play songs to see your top tracks",
                        onShareClick = { onShareStats(summary, StatsShareCardType.TOP_SONGS) }
                    )
                }

                // Top 5 Albums
                item(key = "stats_top_albums") {
                    RankedStatsSection(
                        title = "Top 5 Albums",
                        items = summary.topAlbums,
                        isCircleArtwork = false,
                        isGenreList = false,
                        emptyHint = "Album stats appear as you listen to album tracks",
                        onShareClick = { onShareStats(summary, StatsShareCardType.TOP_ALBUMS) }
                    )
                }

                // Top 5 Artists
                item(key = "stats_top_artists") {
                    RankedStatsSection(
                        title = "Top 5 Artists",
                        items = summary.topArtists,
                        isCircleArtwork = true,
                        isGenreList = false,
                        emptyHint = "Play music to see your top artists",
                        onShareClick = { onShareStats(summary, StatsShareCardType.TOP_ARTISTS) }
                    )
                }

                // Top 5 Genres
                item(key = "stats_top_genres") {
                    RankedStatsSection(
                        title = "Top 5 Genres",
                        items = summary.topGenres,
                        isCircleArtwork = false,
                        isGenreList = true,
                        emptyHint = "Genres resolve automatically in the background while online",
                        onShareClick = { onShareStats(summary, StatsShareCardType.TOP_GENRES) }
                    )
                }
            }
        }

        // Pure Progressive Blur Top Bar with ONLY floating top-left Back & top-right Share buttons
        ProgressiveBlurTopBarOverlay(
            backdrop = backdrop,
            enabled = progressiveBlurTopBar,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
            blurStrength = if (progressiveBlurTopBar) scrollBlurStrength else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark),
                                    isDark = isDark,
                                    backdrop = backdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark)
                                )
                            } else {
                                Modifier.clip(CircleShape)
                            }
                        )
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = if (isDark) Color.White else Color(0xFF111111),
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (!summary.isEmpty) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                if (liquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = CircleShape,
                                        fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark),
                                        isDark = isDark,
                                        backdrop = backdrop,
                                        cornerRadius = 21.dp,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark)
                                    )
                                } else {
                                    Modifier.clip(CircleShape)
                                }
                            )
                            .clickable { onShareStats(summary, StatsShareCardType.SUMMARY) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Share,
                            contentDescription = "Share stats",
                            tint = if (isDark) Color.White else Color(0xFF111111),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatSummaryPill(
    label: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceContainerHigh.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RankedStatsSection(
    title: String,
    items: List<RankedStatItem>,
    isCircleArtwork: Boolean,
    isGenreList: Boolean,
    emptyHint: String,
    onShareClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val maxMs = items.firstOrNull()?.listenedMs?.coerceAtLeast(1L) ?: 1L

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.primary
            )
            if (items.isNotEmpty()) {
                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Share,
                        contentDescription = "Share $title",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        StatsSurfaceCard {
            if (items.isEmpty()) {
                Text(
                    text = emptyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    items.forEachIndexed { idx, item ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = cs.outlineVariant.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 0) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.width(24.dp)
                            )

                            if (!isGenreList) {
                                ArtworkImage(
                                    videoId = null,
                                    thumbnailUrl = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    cornerRadius = if (isCircleArtwork) 23.dp else 9.dp,
                                    targetSizePx = 192,
                                    placeholderIcon = if (isCircleArtwork) {
                                        MaterialSymbolsRounded.Person
                                    } else {
                                        MaterialSymbolsRounded.MusicNote
                                    },
                                    modifier = Modifier
                                        .size(46.dp)
                                        .then(if (isCircleArtwork) Modifier.clip(CircleShape) else Modifier)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!item.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (isGenreList) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val fraction = (item.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0.08f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.92f)
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(cs.surfaceContainerHighest)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(if (idx == 0) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.65f))
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(cs.secondaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = ListeningStatsRepository.formatDuration(item.listenedMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSecondaryContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsSurfaceCard(
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = when {
            !isDark -> cs.surfaceContainerLowest
            liquidGlass -> LiquidGlassStyle.cardFill(cs, true)
            else -> cs.surfaceContainerLow
        },
        border = when {
            !isDark -> BorderStroke(0.75.dp, Color.Black.copy(alpha = 0.08f))
            liquidGlass -> LiquidGlassStyle.rimBorder(isDark = true, width = 1.dp, strength = 0.85f)
            else -> BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = isDark, strength = 0.55f) else Modifier)
        ) {
            content()
        }
    }
}
