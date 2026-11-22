package com.amil.treblewave.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.TrackListItem

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onNavigateToAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()

    val selectedPlaylist = uiState.selectedPlaylist
    if (selectedPlaylist != null) {
        if (selectedPlaylist.isAlbum) {
            val albumPage = AlbumPage(
                albumId = selectedPlaylist.playlistId,
                title = selectedPlaylist.title,
                artistName = uiState.playlistTracks.firstOrNull()?.artist
                    ?: selectedPlaylist.subtitle.orEmpty(),
                yearOrSubtitle = selectedPlaylist.subtitle,
                thumbnailUrl = selectedPlaylist.highResThumbnailUrl
                    ?: uiState.playlistTracks.firstOrNull()?.highResThumbnailUrl,
                tracks = uiState.playlistTracks
            )
            AlbumDetailPage(
                albumPage = albumPage,
                isLoading = uiState.isLoadingPlaylistTracks,
                errorMessage = uiState.playlistErrorMessage,
                currentPlayingVideoId = playerState.currentTrack?.videoId,
                downloadProgressMap = downloadProgressMap,
                onBack = viewModel::closePlaylistDetail,
                onRetry = { viewModel.openPlaylist(selectedPlaylist) },
                onTrackClick = { track, queue -> viewModel.playTrack(track, queue) },
                onPlayAll = { tracks ->
                    tracks.firstOrNull()?.let { first ->
                        viewModel.playTrack(first, tracks)
                    }
                },
                onDownloadAll = viewModel::downloadAll,
                onToggleLike = viewModel::toggleLike,
                onToggleDownload = viewModel::toggleDownload,
                modifier = modifier
            )
            return
        }

        PlaylistDetailContent(
            playlist = selectedPlaylist,
            tracks = uiState.playlistTracks,
            isLoading = uiState.isLoadingPlaylistTracks,
            errorMessage = uiState.playlistErrorMessage,
            currentPlayingVideoId = playerState.currentTrack?.videoId,
            downloadProgressMap = downloadProgressMap,
            onBack = viewModel::closePlaylistDetail,
            onRetry = { viewModel.openPlaylist(selectedPlaylist) },
            onTrackClick = { track -> viewModel.playTrack(track, uiState.playlistTracks) },
            onPlayAll = {
                uiState.playlistTracks.firstOrNull()?.let { first ->
                    viewModel.playTrack(first, uiState.playlistTracks)
                }
            },
            onDownloadAll = { viewModel.downloadAll(uiState.playlistTracks) },
            onToggleLike = viewModel::toggleLike,
            onToggleDownload = viewModel::toggleDownload,
            modifier = modifier
        )
        return
    }

    val playlists = allPlaylists.filter { !it.isAlbum }
    val albums = allPlaylists.filter { it.isAlbum }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (val state = authState) {
                        is AuthState.SignedIn -> "Library • ${state.accountName}"
                        AuthState.SignedOut -> "Library (Local / Guest Mode)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                uiState.syncMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (authState is AuthState.SignedIn) {
                OutlinedButton(
                    onClick = viewModel::syncLibrary,
                    enabled = !uiState.isSyncing
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Sync Library",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Sync")
                }
            } else {
                OutlinedButton(onClick = onNavigateToAccount) {
                    Text("Sign In")
                }
            }
        }

        TabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
            LibraryTab.entries.forEach { tab ->
                val count = when (tab) {
                    LibraryTab.LIKED_SONGS -> likedTracks.size
                    LibraryTab.DOWNLOADS -> downloadedTracks.size
                    LibraryTab.PLAYLISTS -> playlists.size
                    LibraryTab.ALBUMS -> albums.size
                }
                Tab(
                    selected = uiState.selectedTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    text = {
                        Text(
                            text = "${tab.title} ($count)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        when (uiState.selectedTab) {
            LibraryTab.LIKED_SONGS -> {
                LikedSongsList(
                    tracks = likedTracks,
                    currentPlayingVideoId = playerState.currentTrack?.videoId,
                    downloadProgressMap = downloadProgressMap,
                    onTrackClick = { track -> viewModel.playTrack(track, likedTracks) },
                    onDownloadAll = { viewModel.downloadAll(likedTracks) },
                    onToggleLike = viewModel::toggleLike,
                    onToggleDownload = viewModel::toggleDownload
                )
            }

            LibraryTab.DOWNLOADS -> {
                LikedSongsList(
                    tracks = downloadedTracks,
                    currentPlayingVideoId = playerState.currentTrack?.videoId,
                    downloadProgressMap = downloadProgressMap,
                    onTrackClick = { track -> viewModel.playTrack(track, downloadedTracks) },
                    onDownloadAll = { viewModel.downloadAll(downloadedTracks) },
                    onToggleLike = viewModel::toggleLike,
                    onToggleDownload = viewModel::toggleDownload
                )
            }

            LibraryTab.PLAYLISTS -> {
                PlaylistsList(
                    items = playlists,
                    emptyMessage = if (authState is AuthState.SignedIn) {
                        "No saved playlists found. Tap Sync to fetch from YouTube Music."
                    } else {
                        "Sign in on the Profile tab to sync your saved YouTube Music playlists."
                    },
                    onPlaylistClick = viewModel::openPlaylist
                )
            }

            LibraryTab.ALBUMS -> {
                PlaylistsList(
                    items = albums,
                    emptyMessage = if (authState is AuthState.SignedIn) {
                        "No saved albums found. Tap Sync to fetch from YouTube Music."
                    } else {
                        "Sign in on the Profile tab to sync your saved YouTube Music albums."
                    },
                    onPlaylistClick = viewModel::openPlaylist
                )
            }
        }
    }
}

@Composable
private fun LikedSongsList(
    tracks: List<Track>,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onTrackClick: (Track) -> Unit,
    onDownloadAll: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No liked songs yet. Tap the heart icon on any song or sign in to sync your YouTube Music Liked Songs.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "play_all_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tracks.size} songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDownloadAll) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Download All")
                    }
                    Button(onClick = { onTrackClick(tracks.first()) }) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play All")
                    }
                }
            }
            HorizontalDivider()
        }

        items(
            items = tracks,
            key = { it.videoId }
        ) { track ->
            TrackListItem(
                track = track,
                isCurrentTrack = currentPlayingVideoId == track.videoId,
                onTrackClick = onTrackClick,
                onToggleLike = onToggleLike,
                onToggleDownload = onToggleDownload,
                downloadProgress = downloadProgressMap[track.videoId]
            )
        }
    }
}

@Composable
private fun PlaylistsList(
    items: List<Playlist>,
    emptyMessage: String,
    onPlaylistClick: (Playlist) -> Unit
) {
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(
            items = items,
            key = { it.playlistId }
        ) { playlist ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlaylistClick(playlist) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = playlist.highResThumbnailUrl,
                        contentDescription = playlist.title,
                        cornerRadius = 8.dp,
                        targetSizePx = 1080,
                        placeholderIcon = if (playlist.isAlbum) {
                            Icons.Default.Album
                        } else {
                            Icons.Default.QueueMusic
                        },
                        modifier = Modifier.size(52.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.title,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        playlist.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    playlist: Playlist,
    tracks: List<Track>,
    isLoading: Boolean,
    errorMessage: String?,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onPlayAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val headerThumb = playlist.highResThumbnailUrl
        ?: tracks.firstOrNull()?.highResThumbnailUrl

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Library"
                )
            }

            ArtworkImage(
                videoId = tracks.firstOrNull()?.videoId,
                thumbnailUrl = headerThumb,
                contentDescription = playlist.title,
                cornerRadius = 8.dp,
                targetSizePx = 1080,
                placeholderIcon = if (playlist.isAlbum) {
                    Icons.Default.Album
                } else {
                    Icons.Default.QueueMusic
                },
                modifier = Modifier.size(48.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                playlist.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (tracks.isNotEmpty()) {
                IconButton(onClick = onDownloadAll) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download all tracks"
                    )
                }
                Button(
                    onClick = onPlayAll,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Play All")
                }
            }
        }

        HorizontalDivider()

        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            errorMessage != null -> {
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
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onRetry) {
                        Text("Retry")
                    }
                }
            }

            tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No playable tracks found in this ${if (playlist.isAlbum) "album" else "playlist"}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        items = tracks,
                        key = { it.videoId }
                    ) { track ->
                        TrackListItem(
                            track = track,
                            isCurrentTrack = currentPlayingVideoId == track.videoId,
                            onTrackClick = onTrackClick,
                            onToggleLike = onToggleLike,
                            onToggleDownload = onToggleDownload,
                            downloadProgress = downloadProgressMap[track.videoId]
                        )
                    }
                }
            }
        }
    }
}
