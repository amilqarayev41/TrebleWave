package com.amil.treblewave.ui.screens.search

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.TrackListItem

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

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Search artists, albums, songs...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = viewModel::clearQuery) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        viewModel.performSearch()
                    }
                )
            )

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = {
                    keyboardController?.hide()
                    viewModel.performSearch()
                },
                enabled = uiState.query.isNotBlank() && !uiState.isLoading
            ) {
                Text("Go")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
        ) {
            items(
                items = SearchFilter.entries,
                key = { it.name }
            ) { filter ->
                FilterChip(
                    selected = uiState.selectedFilter == filter,
                    onClick = { viewModel.onFilterSelected(filter) },
                    label = { Text(filter.label) }
                )
            }
        }

        HorizontalDivider()

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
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
                            "Search YouTube Music for artists, albums, or songs."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                val results = uiState.searchResults
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (results.artists.isNotEmpty()) {
                        item(key = "section_header_artists") {
                            SearchSectionHeader(title = "Artists")
                        }
                        items(
                            items = results.artists,
                            key = { "artist_${it.artistId}" }
                        ) { artist ->
                            ArtistSearchResultRow(
                                artist = artist,
                                onClick = { viewModel.openArtist(artist) }
                            )
                        }
                    }

                    if (results.albums.isNotEmpty()) {
                        item(key = "section_header_albums") {
                            SearchSectionHeader(title = "Albums")
                        }
                        items(
                            items = results.albums,
                            key = { "album_${it.playlistId}" }
                        ) { album ->
                            AlbumSearchResultRow(
                                album = album,
                                onClick = { viewModel.openAlbum(album) }
                            )
                        }
                    }

                    if (results.songs.isNotEmpty()) {
                        item(key = "section_header_songs") {
                            SearchSectionHeader(title = "Songs")
                        }
                        items(
                            items = results.songs,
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
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun ArtistSearchResultRow(
    artist: ArtistItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                videoId = null,
                thumbnailUrl = artist.highResThumbnailUrl,
                contentDescription = artist.name,
                cornerRadius = 28.dp,
                targetSizePx = 1080,
                placeholderIcon = Icons.Default.Person,
                modifier = Modifier.size(56.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = artist.subtitle?.takeIf { it.isNotBlank() } ?: "Artist",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open artist page",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider()
    }
}

@Composable
private fun AlbumSearchResultRow(
    album: Playlist,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                videoId = null,
                thumbnailUrl = album.highResThumbnailUrl,
                contentDescription = album.title,
                cornerRadius = 10.dp,
                targetSizePx = 1080,
                placeholderIcon = Icons.Default.Album,
                modifier = Modifier.size(56.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = album.subtitle?.takeIf { it.isNotBlank() } ?: "Album",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open album page",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider()
    }
}
