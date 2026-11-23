package com.amil.treblewave.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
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
    onShuffleAll: ((List<Track>) -> Unit)? = null,
    onArtistClick: ((ArtistItem) -> Unit)? = null,
    isSaved: Boolean = false,
    onToggleSaveAlbum: (() -> Unit)? = null,
    onRenamePlaylist: ((String) -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isPlaylist = albumPage?.isPlaylist == true
    var inPlaylistSearchQuery by remember(albumPage?.albumId) { mutableStateOf("") }
    var sortOrder by remember(albumPage?.albumId) { mutableStateOf(PlaylistTrackSortOrder.DEFAULT) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var renameText by remember(albumPage?.title) { mutableStateOf(albumPage?.title.orEmpty()) }

    if (showRenameDialog && onRenamePlaylist != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = TrebleWaveColors.Gray20,
            titleContentColor = TrebleWaveColors.White,
            textContentColor = TrebleWaveColors.White,
            title = {
                Text(
                    text = "Rename playlist",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TrebleWaveColors.White,
                        unfocusedTextColor = TrebleWaveColors.White,
                        focusedBorderColor = TrebleWaveColors.White,
                        unfocusedBorderColor = TrebleWaveColors.Gray40,
                        focusedLabelColor = TrebleWaveColors.White,
                        unfocusedLabelColor = TrebleWaveColors.Gray80
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) {
                            onRenamePlaylist(trimmed)
                            showRenameDialog = false
                        }
                    }
                ) {
                    Text("Save", color = TrebleWaveColors.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = TrebleWaveColors.Gray80)
                }
            }
        )
    }

    if (showDeleteConfirmDialog && onDeletePlaylist != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = TrebleWaveColors.Gray20,
            titleContentColor = TrebleWaveColors.White,
            textContentColor = TrebleWaveColors.Gray80,
            title = {
                Text(
                    text = "Delete playlist?",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${albumPage?.title.orEmpty()}\"?",
                    fontFamily = InterFontFamily
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeletePlaylist()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel", color = TrebleWaveColors.Gray80)
                }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = albumPage?.title ?: if (isPlaylist) "Playlist" else "Album",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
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
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Rename playlist",
                        tint = TrebleWaveColors.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (isPlaylist && onDeletePlaylist != null) {
                IconButton(onClick = { showDeleteConfirmDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete playlist",
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = TrebleWaveColors.Gray20)

        when {
            isLoading && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TrebleWaveColors.White)
                }
            }

            errorMessage != null && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onRetry) {
                        Text("Retry")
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

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item(key = "album_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ArtworkImage(
                                videoId = tracks.firstOrNull()?.videoId,
                                thumbnailUrl = coverUrl,
                                contentDescription = albumPage.title,
                                cornerRadius = 16.dp,
                                targetSizePx = 1080,
                                placeholderIcon = if (isPlaylist) {
                                    Icons.Default.QueueMusic
                                } else {
                                    Icons.Default.Album
                                },
                                modifier = Modifier.size(204.dp)
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = albumPage.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            val artistId = albumPage.artistId
                            Text(
                                text = albumPage.artistName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (!artistId.isNullOrBlank() && onArtistClick != null) {
                                    TrebleWaveColors.White
                                } else {
                                    TrebleWaveColors.Gray80
                                },
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = if (!artistId.isNullOrBlank() && onArtistClick != null) {
                                    Modifier.clickable {
                                        onArtistClick(
                                            ArtistItem(
                                                artistId = artistId,
                                                name = albumPage.artistName
                                            )
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )

                            val primarySub = albumPage.yearOrSubtitle
                                ?.takeIf { it.isNotBlank() && !it.equals(albumPage.artistName, ignoreCase = true) }
                            val primaryHasCount = primarySub != null &&
                                TRACK_OR_SONG_COUNT_REGEX.containsMatchIn(primarySub)
                            val secondarySub = when {
                                primaryHasCount -> null
                                !albumPage.secondSubtitle.isNullOrBlank() -> albumPage.secondSubtitle
                                tracks.isNotEmpty() -> "${tracks.size} songs"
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
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TrebleWaveColors.Gray80,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            if (tracks.isNotEmpty() || (!isPlaylist && onToggleSaveAlbum != null)) {
                                Spacer(modifier = Modifier.height(16.dp))

                                val activeQueue = displayedTracks.ifEmpty { tracks }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (tracks.isNotEmpty()) {
                                        Button(
                                            onClick = { onPlayAll(activeQueue) },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Play",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                if (onShuffleAll != null) {
                                                    onShuffleAll(activeQueue)
                                                } else {
                                                    onPlayAll(activeQueue.shuffled())
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Shuffle",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    // Save to Library / Saved toggle button on Album pages
                                    if (!isPlaylist && onToggleSaveAlbum != null) {
                                        OutlinedButton(
                                            onClick = onToggleSaveAlbum,
                                            colors = if (isSaved) {
                                                ButtonDefaults.outlinedButtonColors(
                                                    containerColor = TrebleWaveColors.Gray20,
                                                    contentColor = TrebleWaveColors.White
                                                )
                                            } else {
                                                ButtonDefaults.outlinedButtonColors(
                                                    contentColor = TrebleWaveColors.White
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) {
                                                    Icons.Default.Bookmark
                                                } else {
                                                    Icons.Default.BookmarkBorder
                                                },
                                                contentDescription = if (isSaved) "Saved to Library" else "Save to Library",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isSaved) "Saved" else "Save",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    // Compact non-truncating batch Download button with aggregate progress ring/percentage
                                    if (tracks.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = { onDownloadAll(tracks) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            when {
                                                isBatchDownloading -> {
                                                    CircularProgressIndicator(
                                                        progress = { (aggregateDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = TrebleWaveColors.White,
                                                        trackColor = TrebleWaveColors.Gray40
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "${aggregateDownloadPercent.toInt()}%",
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }

                                                isAllDownloaded -> {
                                                    Icon(
                                                        imageVector = Icons.Default.DownloadDone,
                                                        contentDescription = "All songs downloaded",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    if (isPlaylist || onToggleSaveAlbum == null) {
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "Offline",
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }

                                                else -> {
                                                    Icon(
                                                        imageVector = Icons.Default.Download,
                                                        contentDescription = "Download all",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    if (isPlaylist || onToggleSaveAlbum == null) {
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = if (downloadedTracksCount > 0) {
                                                                "$downloadedTracksCount/${tracks.size}"
                                                            } else {
                                                                "Save"
                                                            },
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

                        HorizontalDivider(color = TrebleWaveColors.Gray20)
                    }

                    // In-playlist / in-album Search & Sort Bar when there are tracks to filter/sort
                    if (tracks.size > 1) {
                        item(key = "playlist_search_and_sort_bar") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                OutlinedTextField(
                                    value = inPlaylistSearchQuery,
                                    onValueChange = { inPlaylistSearchQuery = it },
                                    singleLine = true,
                                    placeholder = {
                                        Text(
                                            text = "Find in ${if (isPlaylist) "playlist" else "album"}...",
                                            fontFamily = InterFontFamily,
                                            fontSize = 14.sp,
                                            color = TrebleWaveColors.Gray80
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = "Search tracks",
                                            tint = TrebleWaveColors.Gray80,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (inPlaylistSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { inPlaylistSearchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Default.Clear,
                                                    contentDescription = "Clear search",
                                                    tint = TrebleWaveColors.Gray80,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = TrebleWaveColors.Gray20,
                                        unfocusedContainerColor = TrebleWaveColors.Gray20,
                                        focusedTextColor = TrebleWaveColors.White,
                                        unfocusedTextColor = TrebleWaveColors.White,
                                        focusedBorderColor = TrebleWaveColors.Gray40,
                                        unfocusedBorderColor = Color.Transparent
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "Sort order",
                                        tint = TrebleWaveColors.Gray80,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    PlaylistTrackSortOrder.entries.forEach { option ->
                                        val selected = sortOrder == option
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    if (selected) TrebleWaveColors.White else TrebleWaveColors.Gray20
                                                )
                                                .clickable { sortOrder = option }
                                                .padding(horizontal = 12.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = option.label,
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) TrebleWaveColors.Black else TrebleWaveColors.White,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = TrebleWaveColors.Gray20)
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
                                    color = TrebleWaveColors.Gray80
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = displayedTracks,
                            key = { index, track -> "album_track_${track.videoId}_$index" }
                        ) { index, track ->
                            TrackListItem(
                                track = track,
                                trackNumber = index + 1,
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                onTrackClick = { clicked -> onTrackClick(clicked, displayedTracks) },
                                onToggleLike = onToggleLike,
                                onToggleDownload = onToggleDownload,
                                onRemoveFromPlaylist = if (isPlaylist) onRemoveTrackFromPlaylist else null,
                                downloadProgress = downloadProgressMap[track.videoId]
                            )
                        }
                    }
                }
            }
        }
    }
}
