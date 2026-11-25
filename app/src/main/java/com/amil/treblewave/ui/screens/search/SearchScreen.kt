package com.amil.treblewave.ui.screens.search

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalFocusManager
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
import com.amil.treblewave.domain.model.SearchTopResult
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.AlbumDetailPage
import com.amil.treblewave.ui.components.ArtistDetailPage
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.ExplicitBadge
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
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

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
                onAlbumClick = viewModel::openAlbum,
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
                    imageVector = Icons.Rounded.Search,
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
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                                viewModel.performSearch(recordInHistory = true, hideSuggestions = true)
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
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Clear search",
                            tint = TrebleWaveColors.Gray80,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Scrollable Segmented Pill Filter Bar (All, Songs, Artists, Albums, Playlists, Videos)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(50))
                .background(TrebleWaveColors.Gray20)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SearchFilter.entries.forEach { filter ->
                val isSelected = uiState.selectedFilter == filter
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) TrebleWaveColors.Gray40 else Color.Transparent
                        )
                        .clickable {
                            keyboardController?.hide()
                            viewModel.onFilterSelected(filter)
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = filter.label,
                        fontFamily = InterFontFamily,
                        color = TrebleWaveColors.White,
                        fontSize = 14.sp, // 28px design token
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 3. Live Autocomplete Search Suggestions while typing
        if (uiState.showSuggestions && uiState.suggestions.isNotEmpty() && uiState.query.isNotBlank()) {
            LiveSuggestionsPanel(
                suggestions = uiState.suggestions.take(6),
                onSuggestionClick = { suggestion ->
                    keyboardController?.hide()
                    viewModel.onSuggestionSelected(suggestion)
                },
                onFillClick = viewModel::onFillSuggestion
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            uiState.query.isBlank() -> {
                if (recentSearches.isNotEmpty()) {
                    RecentSearchesList(
                        recentSearches = recentSearches,
                        onRecentClick = { recent ->
                            keyboardController?.hide()
                            viewModel.onRecentSearchSelected(recent)
                        },
                        onFillClick = viewModel::onFillSuggestion,
                        onDeleteClick = viewModel::onRemoveRecentSearch,
                        onClearAllClick = viewModel::onClearAllRecentSearches
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Search for songs, artists, albums, playlists, or videos above.",
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            color = TrebleWaveColors.Gray80
                        )
                    }
                }
            }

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
                    OutlinedButton(onClick = { viewModel.performSearch() }) {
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
                            "Search for songs, artists, albums, playlists, or videos above."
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
                    // Section 0: Top Result (musicCardShelfRenderer) in All tab
                    val topResult = results.topResult
                    if (isAllMode && topResult != null) {
                        item(key = "section_header_top_result") {
                            SearchSectionHeader(title = "Top result")
                        }
                        item(key = "top_result_card") {
                            when (topResult) {
                                is SearchTopResult.TrackResult -> {
                                    TrackListItem(
                                        track = topResult.track,
                                        isCurrentTrack = playerState.currentTrack?.videoId == topResult.track.videoId,
                                        onTrackClick = { clicked ->
                                            keyboardController?.hide()
                                            val queue = (listOf(clicked) + results.songs).distinctBy { it.videoId }
                                            viewModel.onTrackSelected(clicked, queue)
                                        },
                                        onToggleLike = viewModel::onToggleLike,
                                        onToggleDownload = viewModel::onToggleDownload,
                                        downloadProgress = downloadProgressMap[topResult.track.videoId]
                                    )
                                }
                                is SearchTopResult.ArtistResult -> {
                                    ArtistSearchResultRow(
                                        artist = topResult.artist,
                                        onClick = {
                                            keyboardController?.hide()
                                            viewModel.openArtist(topResult.artist)
                                        }
                                    )
                                }
                                is SearchTopResult.AlbumResult -> {
                                    AlbumSearchResultRow(
                                        album = topResult.album,
                                        onClick = {
                                            keyboardController?.hide()
                                            viewModel.openAlbum(topResult.album)
                                        }
                                    )
                                }
                                is SearchTopResult.PlaylistResult -> {
                                    PlaylistSearchResultRow(
                                        playlist = topResult.playlist,
                                        onClick = {
                                            keyboardController?.hide()
                                            viewModel.openAlbum(topResult.playlist)
                                        }
                                    )
                                }
                            }
                        }
                    }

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
                                    keyboardController?.hide()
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
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openArtist(artist)
                                }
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
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openAlbum(album)
                                }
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

                    // Section 4: Playlists
                    if (results.playlists.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.PLAYLISTS)
                    ) {
                        item(key = "section_header_playlists") {
                            SearchSectionHeader(title = "Playlists")
                        }
                        val displayedPlaylists = if (isAllMode && !uiState.expandedPlaylists) {
                            results.playlists.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.playlists
                        }
                        items(
                            items = displayedPlaylists,
                            key = { "playlist_${it.playlistId}" }
                        ) { playlist ->
                            PlaylistSearchResultRow(
                                playlist = playlist,
                                onClick = {
                                    keyboardController?.hide()
                                    viewModel.openAlbum(playlist)
                                }
                            )
                        }
                        if (isAllMode && results.playlists.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_playlists_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedPlaylists,
                                    onClick = viewModel::toggleExpandPlaylists
                                )
                            }
                        }
                    }

                    // Section 5: Videos (16:9 widescreen thumbnail framing)
                    if (results.videos.isNotEmpty() &&
                        (isAllMode || uiState.selectedFilter == SearchFilter.VIDEOS)
                    ) {
                        item(key = "section_header_videos") {
                            SearchSectionHeader(title = "Videos")
                        }
                        val displayedVideos = if (isAllMode && !uiState.expandedVideos) {
                            results.videos.take(INITIAL_SECTION_LIMIT)
                        } else {
                            results.videos
                        }
                        items(
                            items = displayedVideos,
                            key = { "video_${it.videoId}" }
                        ) { video ->
                            VideoSearchResultRow(
                                track = video,
                                isCurrentTrack = playerState.currentTrack?.videoId == video.videoId,
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    val explicitVideo = video.copy(preserveOriginalVideo = true)
                                    val explicitVideoQueue = results.videos.map { it.copy(preserveOriginalVideo = true) }
                                    viewModel.onTrackSelected(explicitVideo, explicitVideoQueue)
                                }
                            )
                        }
                        if (isAllMode && results.videos.size > INITIAL_SECTION_LIMIT) {
                            item(key = "more_videos_button") {
                                SectionMoreButton(
                                    expanded = uiState.expandedVideos,
                                    onClick = viewModel::toggleExpandVideos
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
private fun LiveSuggestionsPanel(
    suggestions: List<String>,
    onSuggestionClick: (String) -> Unit,
    onFillClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(TrebleWaveColors.Gray20)
            .padding(vertical = 4.dp)
    ) {
        suggestions.forEachIndexed { index, suggestion ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSuggestionClick(suggestion) }
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = suggestion,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onFillClick(suggestion) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NorthWest,
                        contentDescription = "Fill query",
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (index < suggestions.lastIndex) {
                HorizontalDivider(
                    color = TrebleWaveColors.Gray40.copy(alpha = 0.45f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun RecentSearchesList(
    recentSearches: List<String>,
    onRecentClick: (String) -> Unit,
    onFillClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
    onClearAllClick: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "recent_searches_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent searches",
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White
                )
                Text(
                    text = "Clear all",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = TrebleWaveColors.Gray80,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClearAllClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        items(
            items = recentSearches,
            key = { "recent_search_$it" }
        ) { query ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRecentClick(query) }
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = query,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onFillClick(query) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NorthWest,
                        contentDescription = "Edit search query",
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = { onDeleteClick(query) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove from recent searches",
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier.size(18.dp)
                    )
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
                    Icons.Rounded.KeyboardArrowUp
                } else {
                    Icons.Rounded.KeyboardArrowDown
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
            thumbnailUrl = artist.thumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 24.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Rounded.Person,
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
            thumbnailUrl = album.thumbnailUrl,
            contentDescription = album.title,
            cornerRadius = 10.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.Rounded.Album,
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
                    ExplicitBadge(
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

@Composable
private fun PlaylistSearchResultRow(
    playlist: Playlist,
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
            thumbnailUrl = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            cornerRadius = 10.dp,
            targetSizePx = 512,
            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            modifier = Modifier.size(48.dp)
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
            Text(
                text = playlist.subtitle?.takeIf { it.isNotBlank() } ?: playlist.cleanArtistSubtitle,
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = TrebleWaveColors.Gray80,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoSearchResultRow(
    track: Track,
    isCurrentTrack: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Dedicated 16:9 widescreen video thumbnail frame with duration badge overlay
        Box(
            modifier = Modifier
                .width(88.dp)
                .height(50.dp)
        ) {
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 8.dp,
                targetSizePx = 512,
                placeholderIcon = Icons.Rounded.OndemandVideo,
                modifier = Modifier.fillMaxSize()
            )
            track.formattedDuration?.let { duration ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(TrebleWaveColors.Black.copy(alpha = 0.82f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = duration,
                        fontFamily = InterFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrentTrack) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Currently playing",
                        tint = TrebleWaveColors.White,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp)
                    )
                }
                Text(
                    text = track.title,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) {
                    ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                }
                val subtitle = listOfNotNull(
                    track.artist,
                    track.album?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = subtitle,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = TrebleWaveColors.Gray80,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
