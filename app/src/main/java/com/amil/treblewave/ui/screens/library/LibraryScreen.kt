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
import androidx.compose.material.icons.filled.DownloadDone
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.ExplicitBadge
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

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
                    ?: selectedPlaylist.cleanArtistSubtitle,
                yearOrSubtitle = selectedPlaylist.subtitle,
                thumbnailUrl = selectedPlaylist.highResThumbnailUrl
                    ?: uiState.playlistTracks.firstOrNull()?.highResThumbnailUrl,
                isExplicit = selectedPlaylist.isExplicit || uiState.playlistTracks.any { it.isExplicit },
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (val state = authState) {
                        is AuthState.SignedIn -> "Library • ${state.accountName}"
                        AuthState.SignedOut -> "Library (Local / Guest Mode)"
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                uiState.syncMessage?.let { msg ->
                    Text(
                        text = msg,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        color = TrebleWaveColors.Gray80,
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
                            strokeWidth = 2.dp,
                            color = TrebleWaveColors.White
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

        ScrollableTabRow(
            selectedTabIndex = uiState.selectedTab.ordinal,
            edgePadding = 16.dp,
            containerColor = TrebleWaveColors.Black,
            contentColor = TrebleWaveColors.White,
            divider = { HorizontalDivider(color = TrebleWaveColors.Gray20) }
        ) {
            LibraryTab.entries.forEach { tab ->
                val count = when (tab) {
                    LibraryTab.LIKED_SONGS -> likedTracks.size
                    LibraryTab.DOWNLOADS -> downloadedTracks.size
                    LibraryTab.PLAYLISTS -> playlists.size
                    LibraryTab.ALBUMS -> albums.size
                }
                val isSelected = uiState.selectedTab == tab
                Tab(
                    selected = isSelected,
                    onClick = { viewModel.selectTab(tab) },
                    text = {
                        Text(
                            text = "${tab.title} ($count)",
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) TrebleWaveColors.White else TrebleWaveColors.Gray80,
                            maxLines = 1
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
                DownloadedSongsList(
                    tracks = downloadedTracks,
                    currentPlayingVideoId = playerState.currentTrack?.videoId,
                    downloadProgressMap = downloadProgressMap,
                    onTrackClick = { track -> viewModel.playTrack(track, downloadedTracks) },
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
                text = "No liked songs yet. Tap the ⋮ menu on any song to add it to Liked Songs or sign in to sync your YouTube Music library.",
                style = MaterialTheme.typography.bodyMedium,
                color = TrebleWaveColors.Gray80,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "liked_play_all_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tracks.size} liked songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = TrebleWaveColors.Gray80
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
            HorizontalDivider(color = TrebleWaveColors.Gray20)
        }

        items(
            items = tracks,
            key = { "liked_${it.videoId}" }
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
private fun DownloadedSongsList(
    tracks: List<Track>,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onTrackClick: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit
) {
    if (tracks.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.DownloadDone,
                contentDescription = null,
                tint = TrebleWaveColors.Gray80,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "No offline downloads yet",
                fontFamily = InterFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TrebleWaveColors.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Tap the ⋮ menu on any song or 'Download All' on an album or playlist to save tracks for offline playback.",
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                color = TrebleWaveColors.Gray80,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "downloads_play_all_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tracks.size} downloaded songs • Available offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = TrebleWaveColors.Gray80
                )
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
            HorizontalDivider(color = TrebleWaveColors.Gray20)
        }

        items(
            items = tracks,
            key = { "download_${it.videoId}" }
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
                color = TrebleWaveColors.Gray80,
                textAlign = TextAlign.Center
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
                        cornerRadius = 10.dp,
                        targetSizePx = 512,
                        placeholderIcon = if (playlist.isAlbum) {
                            Icons.Default.Album
                        } else {
                            Icons.Default.QueueMusic
                        },
                        modifier = Modifier.size(52.dp)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.title,
                            fontFamily = InterFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (playlist.isExplicit) {
                                ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                            }
                            Text(
                                text = playlist.cleanArtistSubtitle,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                color = TrebleWaveColors.Gray80,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open",
                        tint = TrebleWaveColors.Gray80
                    )
                }
                HorizontalDivider(color = TrebleWaveColors.Gray20)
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
                targetSizePx = 512,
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
                        color = TrebleWaveColors.Gray80,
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

        HorizontalDivider(color = TrebleWaveColors.Gray20)

        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TrebleWaveColors.White)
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
                        color = TrebleWaveColors.Gray80
                    )
                }
            }

            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        items = tracks,
                        key = { "pl_track_${it.videoId}" }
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
