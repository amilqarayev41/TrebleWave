package com.amil.treblewave.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.R
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()

    when (val activeDetail = uiState.activeDetail) {
        is SearchDetailDestination.Artist -> {
            val isSubscribed = subscribedArtists.any { it.artistId == activeDetail.artistItem.artistId }
            val currentArtistItem = activeDetail.page?.let { page ->
                activeDetail.artistItem.copy(
                    name = page.name,
                    subtitle = page.subscriberCountText ?: activeDetail.artistItem.subtitle,
                    thumbnailUrl = page.bannerUrl ?: activeDetail.artistItem.thumbnailUrl
                )
            } ?: activeDetail.artistItem
            ArtistDetailPage(
                artistPage = activeDetail.page,
                isLoading = activeDetail.isLoading,
                errorMessage = activeDetail.errorMessage,
                currentPlayingVideoId = playerState.currentTrack?.videoId,
                downloadProgressMap = downloadProgressMap,
                onBack = viewModel::navigateBackFromDetail,
                onRetry = viewModel::retryActiveArtist,
                onTrackClick = { track, queue -> viewModel.onTrackSelected(track, queue) },
                onPlayTopSongs = viewModel::playAllTracks,
                onShuffleTopSongs = viewModel::shuffleAllTracks,
                onStartArtistRadio = viewModel::startRadio,
                isSubscribed = isSubscribed,
                onToggleSubscribe = { viewModel.toggleSubscribeArtist(currentArtistItem) },
                onAlbumClick = viewModel::openAlbumOrPlaylist,
                onToggleLike = viewModel::onToggleLike,
                onToggleDownload = viewModel::onToggleDownload,
                modifier = modifier
            )
            return
        }

        is SearchDetailDestination.Album -> {
            val albumId = activeDetail.albumItem.playlistId
            val isSaved = savedPlaylists.any {
                it.playlistId == albumId || it.playlistId == "VL$albumId" || "VL${it.playlistId}" == albumId
            }
            val currentAlbumItem = activeDetail.page?.let { page ->
                activeDetail.albumItem.copy(
                    title = page.title,
                    subtitle = page.artistName,
                    thumbnailUrl = page.thumbnailUrl ?: activeDetail.albumItem.thumbnailUrl,
                    isAlbum = !page.isPlaylist,
                    isExplicit = page.isExplicit
                )
            } ?: activeDetail.albumItem
            AlbumDetailPage(
                albumPage = activeDetail.page,
                isLoading = activeDetail.isLoading,
                errorMessage = activeDetail.errorMessage,
                currentPlayingVideoId = playerState.currentTrack?.videoId,
                downloadProgressMap = downloadProgressMap,
                onBack = viewModel::navigateBackFromDetail,
                onRetry = viewModel::retryActiveAlbum,
                onTrackClick = { track, queue -> viewModel.onTrackSelected(track, queue) },
                onPlayAll = viewModel::playAllTracks,
                onShuffleAll = viewModel::shuffleAllTracks,
                onDownloadAll = viewModel::onDownloadAll,
                onToggleLike = viewModel::onToggleLike,
                onToggleDownload = viewModel::onToggleDownload,
                onArtistClick = viewModel::openArtist,
                isSaved = isSaved,
                onToggleSaveAlbum = { viewModel.toggleSaveAlbum(currentAlbumItem) },
                modifier = modifier
            )
            return
        }

        null -> Unit
    }

    when {
        uiState.isLoading && uiState.feed.isEmpty -> {
            Column(modifier = modifier.fillMaxSize()) {
                TrebleWaveBrandHeader()
                HomeMoodChipsRow(
                    moodChips = uiState.feed.moodChips,
                    selectedMood = uiState.selectedMood,
                    onMoodSelected = viewModel::onMoodSelected
                )
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TrebleWaveColors.White)
                }
            }
        }

        uiState.errorMessage != null && uiState.feed.isEmpty -> {
            Column(modifier = modifier.fillMaxSize()) {
                TrebleWaveBrandHeader()
                HomeMoodChipsRow(
                    moodChips = uiState.feed.moodChips,
                    selectedMood = uiState.selectedMood,
                    onMoodSelected = viewModel::onMoodSelected
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = uiState.errorMessage ?: "Unable to load Home feed",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = { viewModel.loadHomeFeed() }) {
                        Text("Retry")
                    }
                }
            }
        }

        else -> {
            val feed = uiState.feed
            val recentColumns = remember(feed.recents) {
                feed.recents.chunked(4)
            }
            val pullRefreshState = rememberPullToRefreshState()

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::refreshHomeFeed,
                state = pullRefreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullRefreshState,
                        isRefreshing = uiState.isRefreshing,
                        containerColor = TrebleWaveColors.Gray20,
                        color = TrebleWaveColors.White,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                modifier = modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 112.dp)
                ) {
                    item(key = "home_brand_header") {
                        TrebleWaveBrandHeader()
                    }

                    item(key = "home_mood_chips") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HomeMoodChipsRow(
                                moodChips = feed.moodChips,
                                selectedMood = uiState.selectedMood,
                                onMoodSelected = viewModel::onMoodSelected
                            )
                            if (uiState.isMoodLoading) {
                                LinearProgressIndicator(
                                    color = TrebleWaveColors.White,
                                    trackColor = TrebleWaveColors.Gray20,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp)
                                        .height(2.dp)
                                        .clip(RoundedCornerShape(1.dp))
                                )
                            } else {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }

                    // 1. Recents (4-row horizontal paging columns with right-edge peek)
                    if (recentColumns.isNotEmpty()) {
                        item(key = "section_recents") {
                            HomeSectionTitle(title = "Recents")
                            LazyRow(
                                contentPadding = PaddingValues(end = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = recentColumns,
                                    key = { col -> "recent_col_${col.firstOrNull()?.videoId}" }
                                ) { columnTracks ->
                                    Column(
                                        modifier = Modifier.width(324.dp)
                                    ) {
                                        columnTracks.forEach { track ->
                                            TrackListItem(
                                                track = track,
                                                isCurrentTrack = playerState.currentTrack?.videoId == track.videoId,
                                                onTrackClick = { clicked ->
                                                    viewModel.onTrackSelected(clicked, feed.recents)
                                                },
                                                onToggleLike = viewModel::onToggleLike,
                                                onToggleDownload = viewModel::onToggleDownload,
                                                downloadProgress = downloadProgressMap[track.videoId]
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Top picks for you (Square song cards) — title updates only once activeFeedMood arrives
                    if (feed.topPicks.isNotEmpty()) {
                        item(key = "section_top_picks") {
                            val title = uiState.activeFeedMood?.let { "${it.title} picks for you" }
                                ?: "Top picks for you"
                            HomeSectionTitle(title = title)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(
                                    items = feed.topPicks,
                                    key = { "top_pick_${it.videoId}" }
                                ) { track ->
                                    TopPickSongCard(
                                        track = track,
                                        onClick = { viewModel.onTrackSelected(track, feed.topPicks) }
                                    )
                                }
                            }
                        }
                    }

                    // 3. Your favourite artists (Circular artist avatars)
                    if (feed.favouriteArtists.isNotEmpty()) {
                        item(key = "section_favourite_artists") {
                            HomeSectionTitle(title = "Your favourite artists")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(
                                    items = feed.favouriteArtists,
                                    key = { "fav_artist_${it.artistId}" }
                                ) { artist ->
                                    FavouriteArtistCircleItem(
                                        artist = artist,
                                        onClick = { viewModel.openArtist(artist) }
                                    )
                                }
                            }
                        }
                    }

                    // 4. Albums you might like (Square album cards)
                    if (feed.recommendedAlbums.isNotEmpty()) {
                        item(key = "section_recommended_albums") {
                            HomeSectionTitle(title = "Albums you might like")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(
                                    items = feed.recommendedAlbums,
                                    key = { "rec_album_${it.playlistId}" }
                                ) { album ->
                                    HomeAlbumCard(
                                        album = album,
                                        onClick = { viewModel.openAlbumOrPlaylist(album) }
                                    )
                                }
                            }
                        }
                    }

                    // 5. Playlists from YouTube Music (Square playlist cards) — title updates only once activeFeedMood arrives
                    if (feed.featuredPlaylists.isNotEmpty()) {
                        item(key = "section_featured_playlists") {
                            val title = uiState.activeFeedMood?.let { "${it.title} playlists" }
                                ?: "Playlists from YouTube Music"
                            HomeSectionTitle(title = title)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(
                                    items = feed.featuredPlaylists,
                                    key = { "feat_playlist_${it.playlistId}" }
                                ) { playlist ->
                                    HomePlaylistCard(
                                        playlist = playlist,
                                        onClick = { viewModel.openAlbumOrPlaylist(playlist) }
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
private fun HomeMoodChipsRow(
    moodChips: List<HomeMoodChip>,
    selectedMood: HomeMoodChip?,
    onMoodSelected: (HomeMoodChip?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "mood_chip_all") {
            val isAllSelected = selectedMood == null
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isAllSelected) TrebleWaveColors.Gray40 else TrebleWaveColors.Gray20
                    )
                    .clickable { onMoodSelected(null) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "All",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Normal,
                    color = TrebleWaveColors.White
                )
            }
        }

        items(
            items = moodChips,
            key = { "mood_chip_${it.title}" }
        ) { chip ->
            val isSelected = selectedMood?.title.equals(chip.title, ignoreCase = true)
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isSelected) TrebleWaveColors.Gray40 else TrebleWaveColors.Gray20
                    )
                    .clickable { onMoodSelected(chip) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = chip.title,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = TrebleWaveColors.White
                )
            }
        }
    }
}

@Composable
private fun TrebleWaveBrandHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_music_note),
            contentDescription = "TrebleWave Logo",
            tint = TrebleWaveColors.White,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "TrebleWave",
            fontFamily = InterFontFamily,
            fontSize = 32.sp, // 64px design token
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White
        )
    }
}

@Composable
private fun HomeSectionTitle(title: String) {
    Text(
        text = title,
        fontFamily = InterFontFamily,
        fontSize = 24.sp, // 48px design token
        fontWeight = FontWeight.Bold,
        color = TrebleWaveColors.White,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp)
    )
}

@Composable
private fun TopPickSongCard(
    track: Track,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(108.dp)
            .clickable(onClick = onClick)
    ) {
        ArtworkImage(
            videoId = track.videoId,
            thumbnailUrl = track.thumbnailUrl,
            contentDescription = track.title,
            cornerRadius = 16.dp,
            targetSizePx = 512,
            modifier = Modifier.size(108.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            fontFamily = InterFontFamily,
            fontSize = 16.sp, // 32px design token
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (track.isExplicit) {
                com.amil.treblewave.ui.components.ExplicitBadge(
                    modifier = Modifier.padding(end = 5.dp)
                )
            }
            Text(
                text = track.artist,
                fontFamily = InterFontFamily,
                fontSize = 14.sp, // 28px design token
                fontWeight = FontWeight.Normal,
                color = TrebleWaveColors.Gray80,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FavouriteArtistCircleItem(
    artist: ArtistItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(100.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = artist.thumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 50.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Default.Person,
            modifier = Modifier.size(100.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            fontFamily = InterFontFamily,
            fontSize = 16.sp, // 32px design token
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeAlbumCard(
    album: Playlist,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(108.dp)
            .clickable(onClick = onClick)
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = album.thumbnailUrl,
            contentDescription = album.title,
            cornerRadius = 16.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Default.Album,
            modifier = Modifier.size(108.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.title,
            fontFamily = InterFontFamily,
            fontSize = 16.sp, // 32px design token
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (album.isExplicit) {
                com.amil.treblewave.ui.components.ExplicitBadge(
                    modifier = Modifier.padding(end = 5.dp)
                )
            }
            Text(
                text = album.cleanArtistSubtitle,
                fontFamily = InterFontFamily,
                fontSize = 14.sp, // 28px design token
                fontWeight = FontWeight.Normal,
                color = TrebleWaveColors.Gray80,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomePlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(108.dp)
            .clickable(onClick = onClick)
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            cornerRadius = 16.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Default.QueueMusic,
            modifier = Modifier.size(108.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playlist.title,
            fontFamily = InterFontFamily,
            fontSize = 16.sp, // 32px design token
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White,
            maxLines = 2,
            lineHeight = 20.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}
