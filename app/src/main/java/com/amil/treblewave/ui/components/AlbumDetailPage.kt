package com.amil.treblewave.ui.components

import android.content.Intent
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.i18n.AppStrings
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val TRACK_OR_SONG_COUNT_REGEX = Regex("""\b\d+\s+(track|song)s?\b""", RegexOption.IGNORE_CASE)

enum class PlaylistTrackSortOrder(val label: String) {
    DEFAULT("Default"),
    TITLE("Title"),
    ARTIST("Artist"),
    RECENTLY_ADDED("Recently Added")
}

private fun PlaylistTrackSortOrder.localizedLabel(strings: AppStrings): String = when (this) {
    PlaylistTrackSortOrder.DEFAULT -> strings.sortDefaultOrder
    PlaylistTrackSortOrder.RECENTLY_ADDED -> strings.sortRecentlyAdded
    PlaylistTrackSortOrder.TITLE -> strings.sortTitleAsc
    PlaylistTrackSortOrder.ARTIST -> strings.sortArtistAsc
}

private fun formatPlaylistDuration(totalSeconds: Long, strings: AppStrings): String? {
    if (totalSeconds <= 0L) return null
    val totalMinutes = ((totalSeconds + 30L) / 60L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    val hourWord = if (hours == 1L) strings.durationHourSingular else strings.durationHoursUnit
    val minuteWord = if (minutes == 1L) strings.durationMinuteSingular else strings.durationMinutesUnit
    return when {
        hours > 0L && minutes > 0L -> "$hours $hourWord, $minutes $minuteWord"
        hours > 0L -> "$hours $hourWord"
        else -> "$minutes $minuteWord"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailPage(
    albumPage: AlbumPage?,
    isLoading: Boolean,
    errorMessage: String?,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onDeleteDownloadedCollection: ((List<Track>) -> Unit)? = null,
    onShuffleAll: ((List<Track>) -> Unit)? = null,
    onArtistClick: ((ArtistItem) -> Unit)? = null,
    onAlbumClick: ((Playlist) -> Unit)? = null,
    isSaved: Boolean = false,
    onToggleSaveAlbum: (() -> Unit)? = null,
    onRenamePlaylist: ((String) -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((Track) -> Unit)? = null,
    ownerDisplayName: String? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onSearchSongsToAdd: (suspend (String) -> List<Track>)? = null,
    suggestedSongsToAdd: List<Track> = emptyList(),
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }

    fun dismissSearchKeyboardAndFocus() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    PredictiveBackHandler { backEvents ->
        try {
            backEvents.collect { event ->
                predictiveBackProgress = if (reducedMotion) 0f else event.progress.coerceIn(0f, 1f)
            }
            predictiveBackProgress = 0f
            dismissSearchKeyboardAndFocus()
            onBack()
        } catch (e: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    val albumIdRaw = albumPage?.albumId.orEmpty()
    val isPlaylist = albumPage?.isPlaylist == true ||
        albumIdRaw.startsWith("VL") ||
        albumIdRaw.startsWith("PL") ||
        albumIdRaw.startsWith("RDCLAK5uy_") ||
        albumIdRaw.startsWith("RDTMAK5uy_") ||
        albumIdRaw.startsWith("RDEM") ||
        albumIdRaw.startsWith("LOCAL_PL_")
    var inPlaylistSearchQuery by remember(albumPage?.albumId) { mutableStateOf("") }
    var isInlineSearchOpen by remember(albumPage?.albumId) { mutableStateOf(false) }
    var sortOrder by remember(albumPage?.albumId) { mutableStateOf(PlaylistTrackSortOrder.DEFAULT) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteDownloadsConfirmDialog by remember { mutableStateOf(false) }
    var showAddSongSheet by remember { mutableStateOf(false) }
    var renameText by remember(albumPage?.title) { mutableStateOf(albumPage?.title.orEmpty()) }

    if (showAddSongSheet && onAddTrackToPlaylist != null) {
        AddSongToPlaylistBottomSheet(
            existingTrackIds = remember(albumPage?.tracks) {
                albumPage?.tracks?.mapTo(hashSetOf()) { it.videoId }.orEmpty()
            },
            suggestedSongs = suggestedSongsToAdd,
            onSearchSongs = onSearchSongsToAdd,
            onAddTrack = onAddTrackToPlaylist,
            onDismiss = { showAddSongSheet = false }
        )
    }

    if (showRenameDialog && onRenamePlaylist != null) {
        OpaqueModalDialog(
            title = strings.actionRename,
            onDismissRequest = { showRenameDialog = false },
            content = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(strings.labelPlaylist) },
                    colors = opaqueDialogTextFieldColors(),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            actions = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(strings.actionCancel, color = cs.onSurfaceVariant)
                }
                TextButton(
                    enabled = renameText.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) {
                            onRenamePlaylist(trimmed)
                            showRenameDialog = false
                        }
                    }
                ) {
                    Text(strings.actionSave, color = cs.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showDeleteConfirmDialog && onDeletePlaylist != null) {
        OpaqueModalDialog(
            title = "${strings.actionDelete}?",
            onDismissRequest = { showDeleteConfirmDialog = false },
            content = {
                Text(
                    text = "\"${albumPage?.title.orEmpty()}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(strings.actionCancel, color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeletePlaylist()
                    }
                ) {
                    Text(strings.actionDelete, color = cs.error, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showDeleteDownloadsConfirmDialog && onDeleteDownloadedCollection != null) {
        val collectionTracks = albumPage?.tracks.orEmpty()
        OpaqueModalDialog(
            title = if (isPlaylist) strings.menuDeleteDownloadedPlaylist else strings.menuDeleteDownloadedAlbum,
            onDismissRequest = { showDeleteDownloadsConfirmDialog = false },
            content = {
                Text(
                    text = if (isPlaylist) {
                        "\"${albumPage?.title.orEmpty()}\" (${collectionTracks.size} ${strings.labelTracksUnit})"
                    } else {
                        "\"${albumPage?.title.orEmpty()}\" (${collectionTracks.size} ${strings.labelSongsUnit})"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                TextButton(onClick = { showDeleteDownloadsConfirmDialog = false }) {
                    Text(strings.actionCancel, color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = {
                        showDeleteDownloadsConfirmDialog = false
                        onDeleteDownloadedCollection(collectionTracks)
                    }
                ) {
                    Text(strings.actionDelete, color = cs.error, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    fun shareCurrentPlaylist() {
        val page = albumPage ?: return
        val rawId = page.albumId.removePrefix("VL")
        val shareText = if (rawId.isNotBlank() && !rawId.startsWith("LOCAL_PL_")) {
            "${page.title}\nhttps://music.youtube.com/playlist?list=$rawId"
        } else {
            "${page.title} • ${page.tracks.size} ${strings.labelTracksUnit}"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, page.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, strings.menuShare))
        }
    }

    val backScale = 1f - (predictiveBackProgress * 0.05f)
    val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current

    if (isPlaylist) {
        val listState = rememberLazyListState()
        val density = LocalDensity.current
        val collapseThresholdPx = with(density) { 270.dp.toPx() }
        val isBarCollapsed by remember(listState, collapseThresholdPx) {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 ||
                    listState.firstVisibleItemScrollOffset > collapseThresholdPx
            }
        }
        val collapsedBarAlpha by animateFloatAsState(
            targetValue = if (isBarCollapsed) 1f else 0f,
            animationSpec = tween(if (reducedMotion) 0 else 200),
            label = "playlist_top_bar_alpha"
        )
        var showOverflowMenu by remember { mutableStateOf(false) }

        val tracks = albumPage?.tracks.orEmpty()
        val totalTracksCount = tracks.size
        var downloadedTracksCount = 0
        var downloadingTracksCount = 0
        var progressSum = 0f
        for (t in tracks) {
            val prog = downloadProgressMap[t.videoId]
            val state = prog?.state ?: t.downloadState
            when (state) {
                DownloadState.DOWNLOADED -> {
                    downloadedTracksCount++
                    progressSum += 100f
                }
                DownloadState.DOWNLOADING -> {
                    downloadingTracksCount++
                    progressSum += (prog?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                }
                else -> Unit
            }
        }
        val isAllDownloaded = totalTracksCount > 0 && downloadedTracksCount == totalTracksCount
        val isPartiallyDownloaded = totalTracksCount > 0 && downloadedTracksCount in 1 until totalTracksCount
        val isBatchDownloading = downloadingTracksCount > 0
        val aggregateDownloadPercent = if (totalTracksCount > 0) {
            (progressSum / totalTracksCount.toFloat()).coerceIn(0f, 100f)
        } else {
            0f
        }

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(cs.background)
                .graphicsLayer {
                    scaleX = backScale
                    scaleY = backScale
                    translationX = predictiveBackProgress * 36f
                }
        ) {
            when {
                isLoading && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = cs.primary)
                    }
                }

                errorMessage != null && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = cs.errorContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = errorMessage,
                                    color = cs.onErrorContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                                FilledTonalButton(onClick = onRetry) {
                                    Text(strings.actionRetry)
                                }
                            }
                        }
                    }
                }

                albumPage != null -> {
                    val coverUrl = albumPage.thumbnailUrl
                        ?: tracks.firstOrNull()?.thumbnailUrl

                    val displayedTracks = remember(tracks, inPlaylistSearchQuery, sortOrder) {
                        val trimmedQuery = inPlaylistSearchQuery.trim()
                        val filtered = if (trimmedQuery.isEmpty()) {
                            tracks
                        } else {
                            tracks.filter { track ->
                                track.title.contains(trimmedQuery, ignoreCase = true) ||
                                    track.artist.contains(trimmedQuery, ignoreCase = true) ||
                                    (track.album?.contains(trimmedQuery, ignoreCase = true) == true)
                            }
                        }
                        when (sortOrder) {
                            PlaylistTrackSortOrder.DEFAULT -> filtered
                            PlaylistTrackSortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
                            PlaylistTrackSortOrder.ARTIST -> filtered.sortedWith(
                                compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
                            )
                            PlaylistTrackSortOrder.RECENTLY_ADDED -> filtered.asReversed()
                        }
                    }

                    val totalDurationSeconds = remember(tracks) {
                        tracks.sumOf { (it.durationSeconds ?: 0).toLong().coerceAtLeast(0L) }
                    }
                    val formattedDuration = remember(totalDurationSeconds, strings) {
                        formatPlaylistDuration(totalDurationSeconds, strings)
                    }
                    val creatorName = albumPage.artistName
                        .trim()
                        .takeIf { it.isNotEmpty() && !TRACK_OR_SONG_COUNT_REGEX.matches(it) }
                        ?: ownerDisplayName?.trim()?.takeIf { it.isNotEmpty() }
                    val trackCountLabel = if (tracks.isNotEmpty()) {
                        "${tracks.size} ${strings.labelTracksUnit}"
                    } else {
                        albumPage.yearOrSubtitle
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() && !it.equals(creatorName, ignoreCase = true) }
                    }
                    val metadataLine = listOfNotNull(
                        creatorName,
                        trackCountLabel,
                        formattedDuration
                    ).distinct().joinToString(" • ")

                    val activeQueue = displayedTracks.ifEmpty { tracks }
                    val inlineSearchFocusRequester = remember { FocusRequester() }
                    var showSortMenu by remember { mutableStateOf(false) }

                    LaunchedEffect(isInlineSearchOpen) {
                        if (isInlineSearchOpen) {
                            delay(50L)
                            runCatching { inlineSearchFocusRequester.requestFocus() }
                            keyboardController?.show()
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = floatingBottomInset + 24.dp)
                    ) {
                        // 1. Edge-to-edge full-bleed hero cover art + title + metadata + actions
                        item(key = "playlist_hero_header", contentType = "playlist_hero") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(388.dp)
                                        .background(cs.surfaceContainerHigh)
                                ) {
                                    ArtworkImage(
                                        videoId = tracks.firstOrNull()?.videoId,
                                        thumbnailUrl = coverUrl,
                                        contentDescription = albumPage.title,
                                        cornerRadius = 0.dp,
                                        targetSizePx = 1080,
                                        placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .sharedArtworkElement(
                                                key = sharedArtworkKey,
                                                animatedVisibilityScope = animatedVisibilityScope
                                            )
                                    )

                                    // Top subtle scrim for status bar & floating circular buttons
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(112.dp)
                                            .align(Alignment.TopCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to Color.Black.copy(alpha = 0.34f),
                                                        1.0f to Color.Transparent
                                                    )
                                                )
                                            )
                                    )

                                    // Bottom smooth gradient dissolving seamlessly into cs.background
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to Color.Transparent,
                                                        0.46f to Color.Transparent,
                                                        0.72f to cs.background.copy(alpha = 0.68f),
                                                        0.89f to cs.background.copy(alpha = 0.96f),
                                                        1.0f to cs.background
                                                    )
                                                )
                                            )
                                    )

                                    Text(
                                        text = albumPage.title,
                                        style = MaterialTheme.typography.displaySmall.copy(
                                            fontSize = 32.sp,
                                            lineHeight = 36.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = cs.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                                    )
                                }

                                if (metadataLine.isNotEmpty()) {
                                    Text(
                                        text = metadataLine,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 2.dp)
                                    )
                                }

                                // Action Row: [Play] [Shuffle]  <--->  (Download)
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (tracks.isNotEmpty()) {
                                        val playInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                onPlayAll(activeQueue)
                                            },
                                            interactionSource = playInteraction,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = cs.onBackground,
                                                contentColor = cs.background
                                            ),
                                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(46.dp)
                                                .pressScale(playInteraction)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.actionPlay,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        val shuffleInteraction = remember { MutableInteractionSource() }
                                        FilledTonalButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                if (onShuffleAll != null) {
                                                    onShuffleAll(activeQueue)
                                                } else {
                                                    onPlayAll(activeQueue.shuffled())
                                                }
                                            },
                                            interactionSource = shuffleInteraction,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = cs.surfaceContainerHigh,
                                                contentColor = cs.onSurface
                                            ),
                                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(46.dp)
                                                .pressScale(shuffleInteraction)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Shuffle,
                                                contentDescription = null,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.actionShuffle,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        Spacer(modifier = Modifier.weight(1f))

                                        val downloadInteraction = remember { MutableInteractionSource() }
                                        FilledTonalIconButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                if (isAllDownloaded && onDeleteDownloadedCollection != null) {
                                                    showDeleteDownloadsConfirmDialog = true
                                                } else {
                                                    onDownloadAll(tracks)
                                                }
                                            },
                                            interactionSource = downloadInteraction,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = if (isAllDownloaded || isPartiallyDownloaded) {
                                                    cs.secondaryContainer
                                                } else {
                                                    cs.surfaceContainerHigh
                                                },
                                                contentColor = if (isAllDownloaded || isPartiallyDownloaded) {
                                                    cs.onSecondaryContainer
                                                } else {
                                                    cs.onSurface
                                                }
                                            ),
                                            modifier = Modifier
                                                .size(46.dp)
                                                .pressScale(downloadInteraction, pressedScale = 0.92f)
                                        ) {
                                            when {
                                                isBatchDownloading -> {
                                                    CircularProgressIndicator(
                                                        progress = { (aggregateDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                                                        modifier = Modifier.size(20.dp),
                                                        strokeWidth = 2.dp,
                                                        color = cs.primary,
                                                        trackColor = cs.surfaceContainerHighest
                                                    )
                                                }
                                                isAllDownloaded -> {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.DownloadDone,
                                                        contentDescription = strings.labelOffline,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                                isPartiallyDownloaded -> {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        CircularProgressIndicator(
                                                            progress = {
                                                                (downloadedTracksCount.toFloat() / totalTracksCount.toFloat())
                                                                    .coerceIn(0.08f, 0.95f)
                                                            },
                                                            modifier = Modifier.size(28.dp),
                                                            strokeWidth = 2.dp,
                                                            color = cs.primary,
                                                            trackColor = cs.surfaceContainerHighest
                                                        )
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.Download,
                                                            contentDescription = strings.menuDownloadPlaylist,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Download,
                                                        contentDescription = strings.menuDownloadPlaylist,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Compact Sort + Inline Search Utility Row
                                Spacer(modifier = Modifier.height(14.dp))
                                AnimatedContent(
                                    targetState = isInlineSearchOpen,
                                    transitionSpec = {
                                        fadeIn(tween(if (reducedMotion) 0 else 160))
                                            .togetherWith(fadeOut(tween(if (reducedMotion) 0 else 120)))
                                    },
                                    label = "playlist_sort_search_row"
                                ) { searchOpen ->
                                    if (searchOpen) {
                                        Surface(
                                            shape = CircleShape,
                                            color = cs.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                                .height(44.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = MaterialSymbolsRounded.Search,
                                                    contentDescription = strings.navSearch,
                                                    tint = cs.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Box(modifier = Modifier.weight(1f)) {
                                                    if (inPlaylistSearchQuery.isEmpty()) {
                                                        Text(
                                                            text = strings.findInPlaylistPlaceholder,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = cs.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    BasicTextField(
                                                        value = inPlaylistSearchQuery,
                                                        onValueChange = { inPlaylistSearchQuery = it },
                                                        singleLine = true,
                                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                            color = cs.onSurface
                                                        ),
                                                        cursorBrush = SolidColor(cs.primary),
                                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                        keyboardActions = KeyboardActions(
                                                            onSearch = { dismissSearchKeyboardAndFocus() }
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .focusRequester(inlineSearchFocusRequester)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        inPlaylistSearchQuery = ""
                                                        isInlineSearchOpen = false
                                                        dismissSearchKeyboardAndFocus()
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Close,
                                                        contentDescription = strings.actionClose,
                                                        tint = cs.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { showSortMenu = true }
                                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Sort,
                                                        contentDescription = sortOrder.localizedLabel(strings),
                                                        tint = cs.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = sortOrder.localizedLabel(strings),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = cs.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showSortMenu,
                                                    onDismissRequest = { showSortMenu = false },
                                                    containerColor = cs.surfaceContainerHigh
                                                ) {
                                                    val sortOptions = listOf(
                                                        PlaylistTrackSortOrder.DEFAULT,
                                                        PlaylistTrackSortOrder.RECENTLY_ADDED,
                                                        PlaylistTrackSortOrder.TITLE,
                                                        PlaylistTrackSortOrder.ARTIST
                                                    )
                                                    sortOptions.forEach { option ->
                                                        val selected = sortOrder == option
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    text = option.localizedLabel(strings),
                                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                                    color = if (selected) cs.primary else cs.onSurface
                                                                )
                                                            },
                                                            trailingIcon = if (selected) {
                                                                {
                                                                    Icon(
                                                                        imageVector = MaterialSymbolsRounded.Check,
                                                                        contentDescription = null,
                                                                        tint = cs.primary,
                                                                        modifier = Modifier.size(18.dp)
                                                                    )
                                                                }
                                                            } else null,
                                                            onClick = {
                                                                sortOrder = option
                                                                showSortMenu = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.weight(1f))

                                            if (tracks.isNotEmpty()) {
                                                IconButton(
                                                    onClick = { isInlineSearchOpen = true }
                                                ) {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Search,
                                                        contentDescription = strings.findInPlaylistPlaceholder,
                                                        tint = cs.onSurfaceVariant,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Working [+] Add a song row (aligned pixel-for-pixel with TrackListItem)
                        if (onAddTrackToPlaylist != null && !isInlineSearchOpen && inPlaylistSearchQuery.isBlank()) {
                            item(key = "playlist_add_song_row", contentType = "add_song_row") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dismissSearchKeyboardAndFocus()
                                            showAddSongSheet = true
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = cs.surfaceContainerHigh,
                                        modifier = Modifier.size(52.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Add,
                                                contentDescription = strings.actionAddSong,
                                                tint = cs.onSurface,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = strings.actionAddSong,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 3. Divider-free playlist tracks
                        if (displayedTracks.isEmpty()) {
                            item(key = "empty_playlist_tracks") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (inPlaylistSearchQuery.isNotBlank()) {
                                            strings.searchNoResults
                                        } else {
                                            "0 ${strings.labelTracksUnit}"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            val keyedTracks = run {
                                val counts = mutableMapOf<String, Int>()
                                displayedTracks.map { track ->
                                    val occ = (counts[track.videoId] ?: 0) + 1
                                    counts[track.videoId] = occ
                                    "playlist_track_${track.videoId}_$occ" to track
                                }
                            }
                            itemsIndexed(
                                items = keyedTracks,
                                key = { _, entry -> entry.first },
                                contentType = { _, _ -> "track_row" }
                            ) { _, entry ->
                                val track = entry.second
                                TrackListItem(
                                    track = track,
                                    trackNumber = null,
                                    isCurrentTrack = currentPlayingVideoId == track.videoId,
                                    showDivider = false,
                                    onTrackClick = { clicked ->
                                        dismissSearchKeyboardAndFocus()
                                        onTrackClick(clicked, displayedTracks)
                                    },
                                    onToggleLike = onToggleLike,
                                    onToggleDownload = onToggleDownload,
                                    onRemoveFromPlaylist = onRemoveTrackFromPlaylist,
                                    downloadProgress = downloadProgressMap[track.videoId],
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(if (reducedMotion) 0 else 170),
                                        placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                                        fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Floating circular Back & Overflow controls transitioning smoothly into a collapsible sticky top bar
            val buttonBgAlpha = 0.45f * (1f - collapsedBarAlpha)
            val buttonIconTint = lerp(Color.White, cs.onSurface, collapsedBarAlpha)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(cs.background.copy(alpha = 0.94f * collapsedBarAlpha))
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = buttonBgAlpha))
                        .clickable {
                            dismissSearchKeyboardAndFocus()
                            onBack()
                        }
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = buttonIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = albumPage?.title ?: strings.labelPlaylist,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .graphicsLayer { alpha = collapsedBarAlpha }
                )

                Box {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = buttonBgAlpha))
                            .clickable { showOverflowMenu = true }
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.MoreVert,
                            contentDescription = strings.actionMore,
                            tint = buttonIconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = cs.surfaceContainerHigh
                    ) {
                        if (onAddTrackToPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(strings.actionAddSong, color = cs.onSurface) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Add,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showAddSongSheet = true
                                }
                            )
                        }
                        if (onRenamePlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(strings.actionRename, color = cs.onSurface) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Edit,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    renameText = albumPage?.title.orEmpty()
                                    showRenameDialog = true
                                }
                            )
                        }
                        if (tracks.isNotEmpty()) {
                            if ((downloadedTracksCount > 0 || isBatchDownloading) && onDeleteDownloadedCollection != null) {
                                DropdownMenuItem(
                                    text = { Text(strings.menuDeleteDownloadedPlaylist, color = cs.error) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Delete,
                                            contentDescription = null,
                                            tint = cs.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteDownloadsConfirmDialog = true
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(strings.menuDownloadPlaylist, color = cs.onSurface) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Download,
                                            contentDescription = null,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onDownloadAll(tracks)
                                    }
                                )
                            }
                        }
                        if (albumPage != null) {
                            DropdownMenuItem(
                                text = { Text(strings.menuShare, color = cs.onSurface) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Share,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    shareCurrentPlaylist()
                                }
                            )
                        }
                        if (onDeletePlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(strings.actionDelete, color = cs.error) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Delete,
                                        contentDescription = null,
                                        tint = cs.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteConfirmDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }
        return
    }

    // Standard Album Detail Page (!isPlaylist)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
            .graphicsLayer {
                scaleX = backScale
                scaleY = backScale
                translationX = predictiveBackProgress * 36f
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    dismissSearchKeyboardAndFocus()
                    onBack()
                }
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.onSurface
                )
            }
            Text(
                text = albumPage?.title ?: strings.labelAlbum,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

        when {
            isLoading && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = cs.primary)
                }
            }

            errorMessage != null && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = cs.errorContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = errorMessage,
                                color = cs.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            FilledTonalButton(onClick = onRetry) {
                                Text(strings.actionRetry)
                            }
                        }
                    }
                }
            }

            albumPage != null -> {
                val tracks = albumPage.tracks
                val coverUrl = albumPage.thumbnailUrl
                    ?: tracks.firstOrNull()?.thumbnailUrl

                val totalTracksCount = tracks.size
                var downloadedTracksCount = 0
                var downloadingTracksCount = 0
                var progressSum = 0f
                for (t in tracks) {
                    val prog = downloadProgressMap[t.videoId]
                    val state = prog?.state ?: t.downloadState
                    when (state) {
                        DownloadState.DOWNLOADED -> {
                            downloadedTracksCount++
                            progressSum += 100f
                        }
                        DownloadState.DOWNLOADING -> {
                            downloadingTracksCount++
                            progressSum += (prog?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
                        }
                        else -> Unit
                    }
                }
                val isAllDownloaded = totalTracksCount > 0 && downloadedTracksCount == totalTracksCount
                val isPartiallyDownloaded = totalTracksCount > 0 && downloadedTracksCount in 1 until totalTracksCount
                val isBatchDownloading = downloadingTracksCount > 0
                val aggregateDownloadPercent = if (totalTracksCount > 0) {
                    (progressSum / totalTracksCount.toFloat()).coerceIn(0f, 100f)
                } else {
                    0f
                }

                val displayedTracks = remember(tracks, inPlaylistSearchQuery, sortOrder) {
                    val trimmedQuery = inPlaylistSearchQuery.trim()
                    val filtered = if (trimmedQuery.isEmpty()) {
                        tracks
                    } else {
                        tracks.filter { track ->
                            track.title.contains(trimmedQuery, ignoreCase = true) ||
                                track.artist.contains(trimmedQuery, ignoreCase = true) ||
                                (track.album?.contains(trimmedQuery, ignoreCase = true) == true)
                        }
                    }
                    when (sortOrder) {
                        PlaylistTrackSortOrder.DEFAULT -> filtered
                        PlaylistTrackSortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
                        PlaylistTrackSortOrder.ARTIST -> filtered.sortedWith(
                            compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
                        )
                        PlaylistTrackSortOrder.RECENTLY_ADDED -> filtered.asReversed()
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = floatingBottomInset + 24.dp)
                ) {
                    item(key = "album_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                shadowElevation = 10.dp,
                                color = cs.surfaceContainerHigh
                            ) {
                                ArtworkImage(
                                    videoId = tracks.firstOrNull()?.videoId,
                                    thumbnailUrl = coverUrl,
                                    contentDescription = albumPage.title,
                                    cornerRadius = 20.dp,
                                    targetSizePx = 1080,
                                    placeholderIcon = MaterialSymbolsRounded.Album,
                                    modifier = Modifier
                                        .size(212.dp)
                                        .sharedArtworkElement(
                                            key = sharedArtworkKey,
                                            animatedVisibilityScope = animatedVisibilityScope
                                        )
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = albumPage.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            val artistId = albumPage.artistId
                            val cleanArtistHeader = albumPage.artistName
                                .trim()
                                .takeIf { it.isNotEmpty() && !TRACK_OR_SONG_COUNT_REGEX.matches(it) }
                            if (cleanArtistHeader != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = cleanArtistHeader,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (!artistId.isNullOrBlank() && onArtistClick != null) {
                                        cs.primary
                                    } else {
                                        cs.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = if (!artistId.isNullOrBlank() && onArtistClick != null) {
                                        Modifier.clickable {
                                            onArtistClick(
                                                ArtistItem(
                                                    artistId = artistId,
                                                    name = cleanArtistHeader
                                                )
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                            }

                            val primarySub = albumPage.yearOrSubtitle
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(cleanArtistHeader, ignoreCase = true) }
                            val secondaryCandidate = albumPage.secondSubtitle
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() && !it.equals(primarySub, ignoreCase = true) }
                            val primaryHasCount = primarySub != null &&
                                TRACK_OR_SONG_COUNT_REGEX.containsMatchIn(primarySub)
                            val secondaryHasCount = secondaryCandidate != null &&
                                TRACK_OR_SONG_COUNT_REGEX.containsMatchIn(secondaryCandidate)
                            val secondarySub = when {
                                primaryHasCount && secondaryHasCount -> null
                                secondaryCandidate != null -> secondaryCandidate
                                !primaryHasCount && tracks.isNotEmpty() -> "${tracks.size} ${strings.labelSongsUnit}"
                                else -> null
                            }

                            val metaLine = listOfNotNull(primarySub, secondarySub)
                                .distinct()
                                .joinToString(" • ")

                            if (metaLine.isNotEmpty() || albumPage.isExplicit) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (albumPage.isExplicit) {
                                        ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                    }
                                    if (metaLine.isNotEmpty()) {
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            if (tracks.isNotEmpty() || onToggleSaveAlbum != null) {
                                Spacer(modifier = Modifier.height(18.dp))

                                val activeQueue = displayedTracks.ifEmpty { tracks }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (tracks.isNotEmpty()) {
                                        val playInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                onPlayAll(activeQueue)
                                            },
                                            interactionSource = playInteraction,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .pressScale(playInteraction),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = strings.actionPlay,
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        val shuffleInteraction = remember { MutableInteractionSource() }
                                        FilledTonalButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                if (onShuffleAll != null) {
                                                    onShuffleAll(activeQueue)
                                                } else {
                                                    onPlayAll(activeQueue.shuffled())
                                                }
                                            },
                                            interactionSource = shuffleInteraction,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .pressScale(shuffleInteraction),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Shuffle,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = strings.actionShuffle,
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    if (onToggleSaveAlbum != null) {
                                        val saveInteraction = remember { MutableInteractionSource() }
                                        FilledTonalIconButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                onToggleSaveAlbum()
                                            },
                                            interactionSource = saveInteraction,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = if (isSaved) cs.secondaryContainer else cs.surfaceContainerHigh,
                                                contentColor = if (isSaved) cs.onSecondaryContainer else cs.onSurface
                                            ),
                                            modifier = Modifier
                                                .size(44.dp)
                                                .pressScale(saveInteraction, pressedScale = 0.92f)
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) {
                                                    MaterialSymbolsRounded.BookmarkFilled
                                                } else {
                                                    MaterialSymbolsRounded.Bookmark
                                                },
                                                contentDescription = if (isSaved) strings.actionSaved else strings.actionSave,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    if (tracks.isNotEmpty()) {
                                        val downloadInteraction = remember { MutableInteractionSource() }
                                        FilledTonalIconButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                if (isAllDownloaded && onDeleteDownloadedCollection != null) {
                                                    showDeleteDownloadsConfirmDialog = true
                                                } else {
                                                    onDownloadAll(tracks)
                                                }
                                            },
                                            interactionSource = downloadInteraction,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = if (isAllDownloaded || isPartiallyDownloaded) {
                                                    cs.secondaryContainer
                                                } else {
                                                    cs.surfaceContainerHigh
                                                },
                                                contentColor = if (isAllDownloaded || isPartiallyDownloaded) {
                                                    cs.onSecondaryContainer
                                                } else {
                                                    cs.onSurface
                                                }
                                            ),
                                            modifier = Modifier
                                                .size(44.dp)
                                                .pressScale(downloadInteraction, pressedScale = 0.92f)
                                        ) {
                                            when {
                                                isBatchDownloading -> {
                                                    CircularProgressIndicator(
                                                        progress = { (aggregateDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp,
                                                        color = cs.primary,
                                                        trackColor = cs.surfaceContainerHighest
                                                    )
                                                }
                                                isAllDownloaded -> {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.DownloadDone,
                                                        contentDescription = strings.labelOffline,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                isPartiallyDownloaded -> {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        CircularProgressIndicator(
                                                            progress = {
                                                                (downloadedTracksCount.toFloat() / totalTracksCount.toFloat())
                                                                    .coerceIn(0.08f, 0.95f)
                                                            },
                                                            modifier = Modifier.size(26.dp),
                                                            strokeWidth = 2.dp,
                                                            color = cs.primary,
                                                            trackColor = cs.surfaceContainerHighest
                                                        )
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.Download,
                                                            contentDescription = strings.menuDownloadAlbum,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Download,
                                                        contentDescription = strings.menuDownloadAlbum,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if ((downloadedTracksCount > 0 || isBatchDownloading) && onDeleteDownloadedCollection != null) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = {
                                            dismissSearchKeyboardAndFocus()
                                            showDeleteDownloadsConfirmDialog = true
                                        },
                                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.5f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = cs.error
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.menuDeleteDownloadedAlbum,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                    }

                    if (tracks.size > 5) {
                        item(key = "album_search_and_sort_bar") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = cs.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Search,
                                            contentDescription = strings.navSearch,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Box(modifier = Modifier.weight(1f)) {
                                            if (inPlaylistSearchQuery.isEmpty()) {
                                                Text(
                                                    text = strings.searchPlaceholder,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            BasicTextField(
                                                value = inPlaylistSearchQuery,
                                                onValueChange = { inPlaylistSearchQuery = it },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                    color = cs.onSurface
                                                ),
                                                cursorBrush = SolidColor(cs.primary),
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                keyboardActions = KeyboardActions(
                                                    onSearch = { dismissSearchKeyboardAndFocus() }
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        if (inPlaylistSearchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    inPlaylistSearchQuery = ""
                                                    dismissSearchKeyboardAndFocus()
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = MaterialSymbolsRounded.Close,
                                                    contentDescription = strings.actionClear,
                                                    tint = cs.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Sort,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    PlaylistTrackSortOrder.entries.forEach { option ->
                                        val selected = sortOrder == option
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                sortOrder = option
                                            },
                                            label = {
                                                Text(
                                                    text = option.localizedLabel(strings),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            leadingIcon = if (selected) {
                                                {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Check,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(FilterChipDefaults.IconSize)
                                                    )
                                                }
                                            } else null,
                                            shape = MaterialTheme.shapes.small,
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = cs.surfaceContainerLow,
                                                labelColor = cs.onSurfaceVariant,
                                                selectedContainerColor = cs.secondaryContainer,
                                                selectedLabelColor = cs.onSecondaryContainer,
                                                selectedLeadingIconColor = cs.onSecondaryContainer
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = cs.outlineVariant.copy(alpha = 0.5f),
                                                selectedBorderColor = Color.Transparent
                                            )
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                        }
                    }

                    if (displayedTracks.isEmpty()) {
                        item(key = "empty_album_tracks") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.searchNoResults,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val keyedTracks = run {
                            val counts = mutableMapOf<String, Int>()
                            displayedTracks.map { track ->
                                val occ = (counts[track.videoId] ?: 0) + 1
                                counts[track.videoId] = occ
                                "album_track_${track.videoId}_$occ" to track
                            }
                        }
                        itemsIndexed(
                            items = keyedTracks,
                            key = { _, entry -> entry.first },
                            contentType = { _, _ -> "track_row" }
                        ) { index, entry ->
                            val track = entry.second
                            TrackListItem(
                                track = track,
                                trackNumber = index + 1,
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                onTrackClick = { clicked ->
                                    dismissSearchKeyboardAndFocus()
                                    onTrackClick(clicked, displayedTracks)
                                },
                                onToggleLike = onToggleLike,
                                onToggleDownload = onToggleDownload,
                                onRemoveFromPlaylist = null,
                                downloadProgress = downloadProgressMap[track.videoId],
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(if (reducedMotion) 0 else 170),
                                    placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                                    fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                                )
                            )
                        }
                    }

                    if (albumPage.otherVersions.isNotEmpty() && onAlbumClick != null) {
                        item(key = "album_other_versions_shelf") {
                            OtherVersionsCarouselSection(
                                versions = albumPage.otherVersions,
                                onAlbumClick = { edition ->
                                    dismissSearchKeyboardAndFocus()
                                    onAlbumClick(edition)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSongToPlaylistBottomSheet(
    existingTrackIds: Set<String>,
    suggestedSongs: List<Track>,
    onSearchSongs: (suspend (String) -> List<Track>)?,
    onAddTrack: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var locallyAddedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val allAddedIds = remember(existingTrackIds, locallyAddedIds) { existingTrackIds + locallyAddedIds }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        if (onSearchSongs == null) {
            searchResults = suggestedSongs.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.artist.contains(trimmed, ignoreCase = true)
            }
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(350L)
        searchResults = runCatching { onSearchSongs(trimmed) }.getOrDefault(emptyList())
        isSearching = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.outlineVariant) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 620.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.actionAddSong,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Close,
                        contentDescription = strings.actionClose,
                        tint = cs.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = CircleShape,
                color = cs.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Search,
                        contentDescription = strings.navSearch,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = strings.searchSongsToAddPlaceholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                            cursorBrush = SolidColor(cs.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Close,
                                contentDescription = strings.actionClear,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val displayedList = remember(query, suggestedSongs, searchResults) {
                (if (query.trim().isEmpty()) suggestedSongs else searchResults).distinctBy { it.videoId }
            }

            when {
                isSearching -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = cs.primary,
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp
                        )
                    }
                }

                displayedList.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (query.trim().isNotEmpty()) {
                                strings.searchNoResults
                            } else {
                                strings.searchSongsToAddPlaceholder
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = displayedList,
                            key = { "add_song_${it.videoId}" }
                        ) { track ->
                            val isAdded = track.videoId in allAddedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isAdded) {
                                        locallyAddedIds = locallyAddedIds + track.videoId
                                        onAddTrack(track)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(
                                    videoId = track.videoId,
                                    thumbnailUrl = track.thumbnailUrl,
                                    contentDescription = track.title,
                                    cornerRadius = 10.dp,
                                    targetSizePx = 192,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isAdded) {
                                    Surface(
                                        shape = CircleShape,
                                        color = cs.secondaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Check,
                                                contentDescription = strings.labelAdded,
                                                tint = cs.onSecondaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = cs.surfaceContainerHighest,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Add,
                                                contentDescription = strings.actionAddSong,
                                                tint = cs.onSurface,
                                                modifier = Modifier.size(18.dp)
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
    }
}

@Composable
private fun OtherVersionsCarouselSection(
    versions: List<Playlist>,
    onAlbumClick: (Playlist) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = com.amil.treblewave.ui.i18n.LocalAppStrings.current.albumOtherVersions,
            style = MaterialTheme.typography.titleLarge,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = versions,
                key = { "other_ver_${it.playlistId}" }
            ) { edition ->
                Surface(
                    onClick = { onAlbumClick(edition) },
                    shape = MaterialTheme.shapes.large,
                    color = cs.surfaceContainerLow,
                    modifier = Modifier.width(152.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp)
                    ) {
                        ArtworkImage(
                            videoId = null,
                            thumbnailUrl = edition.highResThumbnailUrl,
                            contentDescription = edition.title,
                            cornerRadius = 12.dp,
                            targetSizePx = 512,
                            placeholderIcon = MaterialSymbolsRounded.Album,
                            modifier = Modifier.size(136.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = edition.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (edition.isExplicit) {
                                ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                            }
                            val sub = edition.subtitle?.takeIf { it.isNotBlank() } ?: edition.cleanArtistSubtitle
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

