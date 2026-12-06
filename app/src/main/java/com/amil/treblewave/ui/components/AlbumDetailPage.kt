package com.amil.treblewave.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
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
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

private val TRACK_OR_SONG_COUNT_REGEX = Regex("""\b\d+\s+(track|song)s?\b""", RegexOption.IGNORE_CASE)

enum class PlaylistTrackSortOrder(val label: String) {
    DEFAULT("Default"),
    TITLE("Title"),
    ARTIST("Artist"),
    RECENTLY_ADDED("Recently Added")
}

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
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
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
    var sortOrder by remember(albumPage?.albumId) { mutableStateOf(PlaylistTrackSortOrder.DEFAULT) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteDownloadsConfirmDialog by remember { mutableStateOf(false) }
    var renameText by remember(albumPage?.title) { mutableStateOf(albumPage?.title.orEmpty()) }

    if (showRenameDialog && onRenamePlaylist != null) {
        OpaqueModalDialog(
            title = "Rename playlist",
            onDismissRequest = { showRenameDialog = false },
            content = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                    colors = opaqueDialogTextFieldColors(),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            actions = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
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
                    Text("Save", color = cs.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showDeleteConfirmDialog && onDeletePlaylist != null) {
        OpaqueModalDialog(
            title = "Delete playlist?",
            onDismissRequest = { showDeleteConfirmDialog = false },
            content = {
                Text(
                    text = "Are you sure you want to delete \"${albumPage?.title.orEmpty()}\"?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeletePlaylist()
                    }
                ) {
                    Text("Delete", color = cs.error, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showDeleteDownloadsConfirmDialog && onDeleteDownloadedCollection != null) {
        val collectionTracks = albumPage?.tracks.orEmpty()
        OpaqueModalDialog(
            title = if (isPlaylist) "Delete downloaded playlist?" else "Delete downloaded album?",
            onDismissRequest = { showDeleteDownloadsConfirmDialog = false },
            content = {
                Text(
                    text = if (isPlaylist) {
                        "This removes all downloaded songs in \"${albumPage?.title.orEmpty()}\" from device storage. The playlist itself will NOT be deleted."
                    } else {
                        "This removes all downloaded songs in \"${albumPage?.title.orEmpty()}\" from device storage. The album itself will remain in your library."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                TextButton(onClick = { showDeleteDownloadsConfirmDialog = false }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = {
                        showDeleteDownloadsConfirmDialog = false
                        onDeleteDownloadedCollection(collectionTracks)
                    }
                ) {
                    Text("Delete downloads", color = cs.error, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    val backScale = 1f - (predictiveBackProgress * 0.05f)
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
                text = albumPage?.title ?: if (isPlaylist) "Playlist" else "Album",
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isPlaylist && onRenamePlaylist != null) {
                IconButton(
                    onClick = {
                        renameText = albumPage?.title.orEmpty()
                        showRenameDialog = true
                    }
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Edit,
                        contentDescription = "Rename playlist",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (isPlaylist && onDeletePlaylist != null) {
                IconButton(onClick = { showDeleteConfirmDialog = true }) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Delete,
                        contentDescription = "Delete playlist",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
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
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            albumPage != null -> {
                val tracks = albumPage.tracks
                val coverUrl = albumPage.thumbnailUrl
                    ?: tracks.firstOrNull()?.thumbnailUrl

                // Compute aggregate download progress across tracks in this album/playlist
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

                // Apply in-playlist search filter and sort order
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

                val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current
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
                                    placeholderIcon = if (isPlaylist) {
                                        MaterialSymbolsRounded.QueueMusic
                                    } else {
                                        MaterialSymbolsRounded.Album
                                    },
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
                                !primaryHasCount && tracks.isNotEmpty() -> "${tracks.size} ${com.amil.treblewave.ui.i18n.LocalAppStrings.current.labelSongsUnit}"
                                else -> null
                            }

                            val metaLine = listOfNotNull(primarySub, secondarySub)
                                .distinct()
                                .joinToString(" • ")

                            if (metaLine.isNotEmpty() || (!isPlaylist && albumPage.isExplicit)) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (!isPlaylist && albumPage.isExplicit) {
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

                            if (tracks.isNotEmpty() || (!isPlaylist && onToggleSaveAlbum != null)) {
                                Spacer(modifier = Modifier.height(18.dp))

                                val activeQueue = displayedTracks.ifEmpty { tracks }
                                val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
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

                                    // Compact circular M3 FilledTonalIconButton Save-to-Library on Album pages
                                    if (!isPlaylist && onToggleSaveAlbum != null) {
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
                                                contentDescription = if (isSaved) "Saved to Library" else "Save to Library",
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    // Batch Download button
                                    if (tracks.isNotEmpty()) {
                                        val downloadInteraction = remember { MutableInteractionSource() }
                                        if (!isPlaylist && onToggleSaveAlbum != null) {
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
                                                            contentDescription = "Offline",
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
                                                                contentDescription = "$downloadedTracksCount of $totalTracksCount offline",
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                    else -> {
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.Download,
                                                            contentDescription = "Download album",
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = {
                                                    dismissSearchKeyboardAndFocus()
                                                    if (isAllDownloaded && onDeleteDownloadedCollection != null) {
                                                        showDeleteDownloadsConfirmDialog = true
                                                    } else {
                                                        onDownloadAll(tracks)
                                                    }
                                                },
                                                interactionSource = downloadInteraction,
                                                colors = if (isAllDownloaded || isPartiallyDownloaded) {
                                                    ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = cs.secondaryContainer,
                                                        contentColor = cs.onSecondaryContainer
                                                    )
                                                } else {
                                                    ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = cs.surfaceContainerHigh,
                                                        contentColor = cs.onSurface
                                                    )
                                                },
                                                modifier = Modifier
                                                    .height(44.dp)
                                                    .pressScale(downloadInteraction),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                                            ) {
                                                when {
                                                    isBatchDownloading -> {
                                                        CircularProgressIndicator(
                                                            progress = { (aggregateDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp,
                                                            color = cs.primary,
                                                            trackColor = cs.surfaceContainerHighest
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = "${aggregateDownloadPercent.toInt()}%",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }

                                                    isAllDownloaded -> {
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.DownloadDone,
                                                            contentDescription = "Offline",
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(
                                                            text = "Offline",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }

                                                    isPartiallyDownloaded -> {
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.Download,
                                                            contentDescription = "Download remaining tracks",
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(
                                                            text = "$downloadedTracksCount/$totalTracksCount offline",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }

                                                    else -> {
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.Download,
                                                            contentDescription = "Download",
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(
                                                            text = "Download",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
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
                                            text = if (isPlaylist) {
                                                "Delete downloaded playlist"
                                            } else {
                                                "Delete downloaded album"
                                            },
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

                    // In-playlist / in-album Search & Sort Bar (only shown when > 5 tracks to avoid clutter on singles)
                    if (tracks.size > 5) {
                        item(key = "playlist_search_and_sort_bar") {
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
                                            contentDescription = "Search tracks",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Box(modifier = Modifier.weight(1f)) {
                                            if (inPlaylistSearchQuery.isEmpty()) {
                                                Text(
                                                    text = "Find in ${if (isPlaylist) "playlist" else "album"}...",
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
                                                    contentDescription = "Clear search",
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
                                        contentDescription = "Sort order",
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
                                                    text = option.label,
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
                                    text = if (inPlaylistSearchQuery.isNotBlank()) {
                                        "No songs matching \"$inPlaylistSearchQuery\"."
                                    } else {
                                        "No playable tracks found in this ${if (isPlaylist) "playlist" else "album"}."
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
                                "album_track_${track.videoId}_$occ" to track
                            }
                        }
                        itemsIndexed(
                            items = keyedTracks,
                            key = { _, entry -> entry.first }
                        ) { index, entry ->
                            val track = entry.second
                            TrackListItem(
                                track = track,
                                trackNumber = if (isPlaylist) null else index + 1,
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                onTrackClick = { clicked ->
                                    dismissSearchKeyboardAndFocus()
                                    onTrackClick(clicked, displayedTracks)
                                },
                                onToggleLike = onToggleLike,
                                onToggleDownload = onToggleDownload,
                                onRemoveFromPlaylist = if (isPlaylist) onRemoveTrackFromPlaylist else null,
                                downloadProgress = downloadProgressMap[track.videoId],
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(if (reducedMotion) 0 else 170),
                                    placementSpec = TrebleMotion.spatialDefault(reducedMotion),
                                    fadeOutSpec = tween(if (reducedMotion) 0 else 140)
                                )
                            )
                        }
                    }

                    // Album "Other versions" shelf (Deluxe, Refill, Clean, Explicit editions)
                    if (!isPlaylist && albumPage.otherVersions.isNotEmpty() && onAlbumClick != null) {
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

