package com.amil.treblewave.ui.screens.search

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

private const val INITIAL_SECTION_LIMIT = 5

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current

    when (val activeDetail = uiState.activeDetail) {
        is SearchDetailDestination.Artist -> {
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
                onAlbumClick = viewModel::openAlbum,
                onToggleLike = viewModel::onToggleLike,
                onToggleDownload = viewModel::onToggleDownload,
                modifier = modifier
            )
            return
        }

        is SearchDetailDestination.Album -> {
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
                onDownloadAll = viewModel::onDownloadAll,
                onToggleLike = viewModel::onToggleLike,
                onToggleDownload = viewModel::onToggleDownload,
                onArtistClick = viewModel::openArtist,
                modifier = modifier
            )
            return
        }

        null -> Unit
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TrebleWaveColors.Black)
    ) {
        // 1. Top Pill Search Bar (#202020 surface, #808080 search icon, #FFFFFF input text at 32px/16sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
                .height(46.dp)
                .clip(RoundedCornerShape(50))
                .background(TrebleWaveColors.Gray20)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(20.dp)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.query.isEmpty()) {
                        Text(
                            text = "Search songs, artists, albums...",
                            fontFamily = InterFontFamily,
                            color = TrebleWaveColors.Gray80,
                            fontSize = 16.sp, // 32px design token
                            fontWeight = FontWeight.Normal
                        )
                    }
                    BasicTextField(
                        value = uiState.query,
                        onValueChange = viewModel::onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = InterFontFamily,
                            color = TrebleWaveColors.White,
                            fontSize = 16.sp, // 32px design token
                            fontWeight = FontWeight.Normal
                        ),
                        cursorBrush = SolidColor(TrebleWaveColors.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                viewModel.performSearch()
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (uiState.query.isNotEmpty()) {
                    IconButton(
                        onClick = viewModel::clearQuery,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear search",
                            tint = TrebleWaveColors.Gray80,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Segmented Pill Filter Bar (#202020 outer pill, #404040 active segment pill, 28px/14sp Inter)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(50))
                .background(TrebleWaveColors.Gray20)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchFilter.entries.forEach { filter ->
                val isSelected = uiState.selectedFilter == filter
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) TrebleWaveColors.Gray40 else Color.Transparent
                        )
                        .clickable { viewModel.onFilterSelected(filter) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = filter.label,
                        fontFamily = InterFontFamily,
                        color = TrebleWaveColors.White,
                        fontSize = 14.sp, // 28px design token
                        fontWeight = FontWeight.Normal
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TrebleWaveColors.White)
                }
            }

            uiState.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = uiState.errorMessage ?: "Error loading search results",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = viewModel::performSearch) {
                        Text("Retry")
                    }
                }
            }

            uiState.searchResults.isEmpty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (uiState.hasSearched) {
                            "No results found for \"${uiState.query}\"."
                        } else {
                            "Search for songs, artists, or albums above."
                        },
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = TrebleWaveColors.Gray80
                    )
                }
            }

            else -> {
                val results = uiState.searchResults
                val isAllMode = uiState.selectedFilter == SearchFilter.ALL

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    // Section 1: Songs
                    if (results.songs.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.SONGS)
                    ) {
                        item(key = "section_header_songs") {
                            SearchSectionHeader(title = "Songs")
                        }
                        val displayedSongs = if (isAllMode && !uiState.expandedSongs) {
                            results.songs.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.songs
                        }
                        items(
                            items = displayedSongs,
                            key = { "song_${it.videoId}" }
                        ) { track ->
                            TrackListItem(
                                track = track,
                                isCurrentTrack = playerState.currentTrack?.videoId == track.videoId,
                                onTrackClick = { clicked ->
                                    viewModel.onTrackSelected(clicked, results.songs)
                                },
                                onToggleLike = viewModel::onToggleLike,
                                onToggleDownload = viewModel::onToggleDownload,
                                downloadProgress = downloadProgressMap[track.videoId]
                            )
                        }
                        if (isAllMode && results.songs.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_songs_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedSongs,
                                    onClick = viewModel::toggleExpandSongs
                                )
                            }
                        }
                    }

                    // Section 2: Artists
                    if (results.artists.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.ARTISTS)
                    ) {
                        item(key = "section_header_artists") {
                            SearchSectionHeader(title = "Artists")
                        }
                        val displayedArtists = if (isAllMode && !uiState.expandedArtists) {
                            results.artists.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.artists
                        }
                        items(
                            items = displayedArtists,
                            key = { "artist_${it.artistId}" }
                        ) { artist ->
                            ArtistSearchResultRow(
                                artist = artist,
                                onClick = { viewModel.openArtist(artist) }
                            )
                        }
                        if (isAllMode && results.artists.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_artists_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedArtists,
                                    onClick = viewModel::toggleExpandArtists
                                )
                            }
                        }
                    }

                    // Section 3: Albums
                    if (results.albums.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.ALBUMS)
                    ) {
                        item(key = "section_header_albums") {
                            SearchSectionHeader(title = "Albums")
                        }
                        val displayedAlbums = if (isAllMode && !uiState.expandedAlbums) {
                            results.albums.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.albums
                        }
                        items(
                            items = displayedAlbums,
                            key = { "album_${it.playlistId}" }
                        ) { album ->
                            AlbumSearchResultRow(
                                album = album,
                                onClick = { viewModel.openAlbum(album) }
                            )
                        }
                        if (isAllMode && results.albums.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_albums_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedAlbums,
                                    onClick = viewModel::toggleExpandAlbums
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
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        fontFamily = InterFontFamily,
        fontSize = 24.sp, // 48px design token
        fontWeight = FontWeight.Bold,
        color = TrebleWaveColors.White,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun SectionMoreButton(
    expanded: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (expanded) {
                    Icons.Default.KeyboardArrowUp
                } else {
                    Icons.Default.KeyboardArrowDown
                },
                contentDescription = null,
                tint = TrebleWaveColors.Gray80,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (expanded) "Less" else "More",
                fontFamily = InterFontFamily,
                fontSize = 12.sp, // 24px design token
                fontWeight = FontWeight.Normal,
                color = TrebleWaveColors.Gray80
            )
        }
    }
}

@Composable
private fun ArtistSearchResultRow(
    artist: ArtistItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = artist.highResThumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 24.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Default.Person,
            modifier = Modifier.size(48.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                fontFamily = InterFontFamily,
                fontSize = 16.sp, // 32px design token
                fontWeight = FontWeight.Bold,
                color = TrebleWaveColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = artist.cleanAudienceSubtitle,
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
private fun AlbumSearchResultRow(
    album: Playlist,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = album.highResThumbnailUrl,
            contentDescription = album.title,
            cornerRadius = 10.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Default.Album,
            modifier = Modifier.size(48.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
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
}
