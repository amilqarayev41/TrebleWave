package com.amil.treblewave.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.repository.ListeningHistoryEntry
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.i18n.AppStrings
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.iosElasticOverscroll
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.standardTopCornerCircle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class HistoryDateGroup(
    val dayKey: String,
    val title: String,
    val tracks: List<Track>
)

private const val HISTORY_COLLAPSED_ITEM_COUNT = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    entries: List<ListeningHistoryEntry>,
    isLoading: Boolean,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    historyListState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val reducedMotion = LocalReducedMotion.current
    val floatingBottomInset = LocalFloatingBottomInset.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    val isDarkHist = LocalIsDarkTheme.current
    val liquidGlassHist = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val historyBackdrop = rememberLiquidGlassBackdropState()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTop + 62.dp

    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val expandedDayKeys = remember { mutableStateMapOf<String, Boolean>() }

    fun closeSearch() {
        isSearchOpen = false
        searchQuery = ""
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded) {
        if (isSearchOpen) {
            closeSearch()
        } else {
            onBack()
        }
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            delay(50L)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val filteredEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                entry.track.title.contains(q, ignoreCase = true) ||
                    entry.track.artist.contains(q, ignoreCase = true) ||
                    (entry.track.album?.contains(q, ignoreCase = true) == true)
            }
        }
    }

    val groupedHistory = remember(filteredEntries, strings) {
        groupHistoryEntriesByDate(filteredEntries, strings)
    }
    val allQueueTracks = remember(filteredEntries) {
        filteredEntries.map { it.track }.distinctBy { it.videoId }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        val pullRefreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isLoading && groupedHistory.isNotEmpty(),
            onRefresh = onRefresh,
            state = pullRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = isLoading && groupedHistory.isNotEmpty(),
                    containerColor = cs.surfaceContainerHigh,
                    color = cs.primary,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarClearance)
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(
                    historyBackdrop,
                    enabled = liquidGlassHist || progressiveBlurTopBar
                )
        ) {
            when {
                isLoading && groupedHistory.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topBarClearance),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = cs.primary)
                    }
                }

                groupedHistory.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topBarClearance, start = 28.dp, end = 28.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.History,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) strings.searchNoResults else strings.historyEmpty,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = historyListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .iosElasticOverscroll(passThroughTopPull = true),
                        contentPadding = PaddingValues(
                            top = topBarClearance,
                            bottom = floatingBottomInset + 24.dp
                        )
                    ) {
                        item(key = "history_scrollable_page_title", contentType = "page_title") {
                            Text(
                                text = strings.historyTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                        groupedHistory.forEach { group ->
                            val isSearching = searchQuery.isNotBlank()
                            val isExpanded = isSearching || (expandedDayKeys[group.dayKey] == true)
                            val visibleTracks = if (isExpanded) {
                                group.tracks
                            } else {
                                group.tracks.take(HISTORY_COLLAPSED_ITEM_COUNT)
                            }
                            val canExpand = !isSearching && group.tracks.size > HISTORY_COLLAPSED_ITEM_COUNT

                            item(key = "history_header_${group.dayKey}", contentType = "history_header") {
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = cs.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                                )
                            }

                            items(
                                items = visibleTracks.mapIndexed { idx, track -> idx to track },
                                key = { (idx, track) -> "history_${group.dayKey}_${idx}_${track.videoId}" },
                                contentType = { "history_track" }
                            ) { (_, track) ->
                                TrackListItem(
                                    track = track,
                                    isCurrentTrack = track.videoId == currentPlayingVideoId,
                                    downloadProgress = downloadProgressMap[track.videoId],
                                    showDivider = false,
                                    onTrackClick = { clicked -> onTrackClick(clicked, allQueueTracks) },
                                    onToggleLike = onToggleLike,
                                    onToggleDownload = onToggleDownload
                                )
                            }

                            if (canExpand) {
                                item(key = "history_toggle_${group.dayKey}", contentType = "history_toggle") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp, bottom = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    expandedDayKeys[group.dayKey] = !isExpanded
                                                }
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isExpanded) {
                                                    MaterialSymbolsRounded.KeyboardArrowUp
                                                } else {
                                                    MaterialSymbolsRounded.KeyboardArrowDown
                                                },
                                                contentDescription = null,
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isExpanded) strings.actionShowLess else strings.historyShowAll,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = cs.onSurfaceVariant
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

        val historyDensity = androidx.compose.ui.platform.LocalDensity.current
        val historyBlurRampPx = with(historyDensity) { 28.dp.toPx() }.coerceAtLeast(1f)
        val historyScrollBlur by remember(historyListState, historyBlurRampPx) {
            androidx.compose.runtime.derivedStateOf {
                if (historyListState.firstVisibleItemIndex > 0) 1f
                else (historyListState.firstVisibleItemScrollOffset / historyBlurRampPx).coerceIn(0f, 1f)
            }
        }

        // Pure Progressive Blur Top App Bar overlay (ONLY Back + Search corner controls follow scroll)
        ProgressiveBlurTopBarOverlay(
            backdrop = historyBackdrop,
            enabled = progressiveBlurTopBar,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
            blurStrength = if (progressiveBlurTopBar) historyScrollBlur else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            AnimatedContent(
                targetState = isSearchOpen,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    } else {
                        fadeIn(tween(180)).togetherWith(fadeOut(tween(140)))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                label = "history_header_search_morph"
            ) { searching ->
                if (searching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .then(
                                    if (liquidGlassHist) {
                                        Modifier.liquidGlassPill(
                                            shape = CircleShape,
                                            fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkHist),
                                            isDark = isDarkHist,
                                            backdrop = historyBackdrop,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkHist)
                                        )
                                    } else {
                                        Modifier.standardTopCornerCircle()
                                    }
                                )
                                .clickable(onClick = ::closeSearch),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.ArrowBack,
                                contentDescription = "Close search",
                                tint = if (isDarkHist) Color.White else Color(0xFF111111),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .then(
                                    if (liquidGlassHist) {
                                        Modifier.liquidGlassPill(
                                            shape = RoundedCornerShape(50),
                                            fillColor = LiquidGlassStyle.floatingBarFill(cs, isDarkHist),
                                            isDark = isDarkHist,
                                            backdrop = historyBackdrop,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkHist)
                                        )
                                    } else {
                                        Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(cs.surfaceContainerHigh)
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Search,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = strings.searchHistoryPlaceholder,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                                        cursorBrush = SolidColor(cs.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Close,
                                            contentDescription = strings.actionClear,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .then(
                                    if (liquidGlassHist) {
                                        Modifier.liquidGlassPill(
                                            shape = CircleShape,
                                            fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkHist),
                                            isDark = isDarkHist,
                                            backdrop = historyBackdrop,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkHist)
                                        )
                                    } else {
                                        Modifier.standardTopCornerCircle()
                                    }
                                )
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.ArrowBack,
                                contentDescription = "Back",
                                tint = if (isDarkHist) Color.White else Color(0xFF111111),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        // Title scrolls away with content; only Back & Search corner buttons stay pinned
                        Spacer(modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .then(
                                    if (liquidGlassHist) {
                                        Modifier.liquidGlassPill(
                                            shape = CircleShape,
                                            fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkHist),
                                            isDark = isDarkHist,
                                            backdrop = historyBackdrop,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkHist)
                                        )
                                    } else {
                                        Modifier.standardTopCornerCircle()
                                    }
                                )
                                .clickable { isSearchOpen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Search,
                                contentDescription = strings.searchHistoryPlaceholder,
                                tint = cs.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun groupHistoryEntriesByDate(
    entries: List<ListeningHistoryEntry>,
    strings: AppStrings
): List<HistoryDateGroup> {
    if (entries.isEmpty()) return emptyList()
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val dateFormatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    val dayKeyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val grouped = linkedMapOf<String, Pair<String, MutableList<Track>>>()
    val entryCal = Calendar.getInstance()

    for (entry in entries) {
        entryCal.timeInMillis = entry.playedAtEpochMs
        val dayKey = dayKeyFormatter.format(Date(entry.playedAtEpochMs))
        val label = when {
            isSameDay(entryCal, todayCal) -> strings.historyToday
            isSameDay(entryCal, yesterdayCal) -> strings.historyYesterday
            else -> dateFormatter.format(Date(entry.playedAtEpochMs))
        }
        val bucket = grouped.getOrPut(dayKey) { label to mutableListOf() }
        // Deduplicate same song within the same day bucket while preserving most-recent play order
        if (bucket.second.none { it.videoId == entry.track.videoId }) {
            bucket.second.add(entry.track)
        }
    }

    return grouped.entries.map { (key, value) ->
        HistoryDateGroup(
            dayKey = key,
            title = value.first,
            tracks = value.second
        )
    }
}

private fun isSameDay(a: Calendar, b: Calendar): Boolean {
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
