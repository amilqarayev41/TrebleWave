package com.amil.treblewave.ui.screens.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.components.pressableLongClickable
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressableClickable
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

private const val INITIAL_SECTION_LIMIT = 5

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val currentPlayingVideoId by viewModel.currentPlayingVideoId.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current

    // Double-tapping the Search bottom nav button automatically focuses the search bar & shows keyboard
    LaunchedEffect(retapTrigger) {
        if (retapTrigger > 0) {
            kotlinx.coroutines.delay(60L)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    AnimatedContent(
        targetState = uiState.activeDetail,
        contentKey = { detail ->
            when (detail) {
                is SearchDetailDestination.Artist -> "search_artist_${detail.artistItem.artistId}"
                is SearchDetailDestination.Album -> "search_album_${detail.albumItem.playlistId}"
                null -> "search_main"
            }
        },
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
            } else if (targetState != null) {
                (fadeIn(tween(TrebleMotion.DETAIL_FADE_MS)) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = TrebleMotion.spatialDefault(false)
                )).togetherWith(
                    fadeOut(tween(TrebleMotion.DETAIL_FADE_MS - 40)) + scaleOut(
                        targetScale = 0.98f,
                        animationSpec = TrebleMotion.spatialFast(false)
                    )
                )
            } else {
                (fadeIn(tween(TrebleMotion.DETAIL_FADE_MS)) + scaleIn(
                    initialScale = 0.98f,
                    animationSpec = TrebleMotion.spatialDefault(false)
                )).togetherWith(
                    fadeOut(tween(TrebleMotion.DETAIL_FADE_MS - 30)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = TrebleMotion.spatialFast(false)
                    )
                )
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "search_detail_transition"
    ) { activeDetail ->
        val animatedVisibilityScope = this
        when (activeDetail) {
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
                    currentPlayingVideoId = currentPlayingVideoId,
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
                    sharedArtworkKey = "artwork_${activeDetail.artistItem.artistId}",
                    animatedVisibilityScope = animatedVisibilityScope,
                    modifier = Modifier.fillMaxSize()
                )
            }

            is SearchDetailDestination.Album -> {
                val albumId = activeDetail.albumItem.playlistId
                val isSaved = savedPlaylists.any {
                    it.playlistId == albumId || it.playlistId == "VL$albumId" || "VL${it.playlistId}" == albumId
                }
                val currentAlbumItem = activeDetail.page?.let { page ->
                    activeDetail.albumItem.copy(
                        title = page.title,
                        subtitle = page.yearOrSubtitle?.takeIf { it.isNotBlank() } ?: page.artistName,
                        thumbnailUrl = page.thumbnailUrl ?: activeDetail.albumItem.thumbnailUrl,
                        trackCount = page.tracks.size.takeIf { it > 0 } ?: activeDetail.albumItem.trackCount,
                        isAlbum = !page.isPlaylist,
                        isExplicit = page.isExplicit
                    )
                } ?: activeDetail.albumItem
                AlbumDetailPage(
                    albumPage = activeDetail.page,
                    isLoading = activeDetail.isLoading,
                    errorMessage = activeDetail.errorMessage,
                    currentPlayingVideoId = currentPlayingVideoId,
                    downloadProgressMap = downloadProgressMap,
                    onBack = viewModel::navigateBackFromDetail,
                    onRetry = viewModel::retryActiveAlbum,
                    onTrackClick = { track, queue -> viewModel.onTrackSelected(track, queue) },
                    onPlayAll = viewModel::playAllTracks,
                    onShuffleAll = viewModel::shuffleAllTracks,
                    onDownloadAll = viewModel::onDownloadAll,
                    onDeleteDownloadedCollection = viewModel::onDeleteDownloadedCollection,
                    onToggleLike = viewModel::onToggleLike,
                    onToggleDownload = viewModel::onToggleDownload,
                    onArtistClick = viewModel::openArtist,
                    onAlbumClick = viewModel::openAlbum,
                    isSaved = isSaved,
                    onToggleSaveAlbum = { viewModel.toggleSaveAlbum(currentAlbumItem, activeDetail.page) },
                    sharedArtworkKey = "artwork_$albumId",
                    animatedVisibilityScope = animatedVisibilityScope,
                    modifier = Modifier.fillMaxSize()
                )
            }

            null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TrebleWaveColors.Black)
                        .statusBarsPadding()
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
                    imageVector = MaterialSymbolsRounded.Search,
                    contentDescription = "Search",
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(20.dp)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.query.isEmpty()) {
                        Text(
                            text = strings.searchPlaceholder,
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                    )
                }

                if (uiState.query.isNotEmpty()) {
                    IconButton(
                        onClick = viewModel::clearQuery,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Close,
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
                val filterLabel = when (filter) {
                    SearchFilter.ALL -> strings.filterAll
                    SearchFilter.SONGS -> strings.filterSongs
                    SearchFilter.ARTISTS -> strings.filterArtists
                    SearchFilter.ALBUMS -> strings.filterAlbums
                    SearchFilter.PLAYLISTS -> strings.filterPlaylists
                    SearchFilter.VIDEOS -> strings.filterVideos
                }
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) TrebleWaveColors.Accent else Color.Transparent
                        )
                        .clickable {
                            keyboardController?.hide()
                            viewModel.onFilterSelected(filter)
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = filterLabel,
                        fontFamily = InterFontFamily,
                        color = if (isSelected) TrebleWaveColors.OnAccent else TrebleWaveColors.White,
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
                            text = strings.searchEmptyPrompt,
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
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = { viewModel.retrySearch() }) {
                        Text(strings.actionRetry)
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
                            strings.searchEmptyPrompt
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
                    contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
                ) {
                    // Section 0: Top Result (musicCardShelfRenderer) in All tab
                    val topResult = results.topResult
                    val topArtistId = (topResult as? SearchTopResult.ArtistResult)?.artist?.artistId
                    val topAlbumId = (topResult as? SearchTopResult.AlbumResult)?.album?.playlistId
                    val topPlaylistId = (topResult as? SearchTopResult.PlaylistResult)?.playlist?.playlistId
                    val albumIdsShown = results.albums.map { it.playlistId }.toSet()

                    if (isAllMode && topResult != null) {
                        item(key = "section_header_top_result") {
                            SearchSectionHeader(title = strings.searchTopResult)
                        }
                        item(key = "top_result_card") {
                            when (topResult) {
                                is SearchTopResult.TrackResult -> {
                                    TrackListItem(
                                        track = topResult.track,
                                        isCurrentTrack = currentPlayingVideoId == topResult.track.videoId,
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
                                        sharedArtworkKey = "artwork_${topResult.artist.artistId}",
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        onClick = {
                                            keyboardController?.hide()
                                            viewModel.openArtist(topResult.artist)
                                        }
                                    )
                                }
                                is SearchTopResult.AlbumResult -> {
                                    AlbumSearchResultRow(
                                        album = topResult.album,
                                        sharedArtworkKey = "artwork_${topResult.album.playlistId}",
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        onClick = {
                                            keyboardController?.hide()
                                            viewModel.openAlbum(topResult.album)
                                        }
                                    )
                                }
                                is SearchTopResult.PlaylistResult -> {
                                    PlaylistSearchResultRow(
                                        playlist = topResult.playlist,
                                        sharedArtworkKey = "artwork_${topResult.playlist.playlistId}",
                                        animatedVisibilityScope = animatedVisibilityScope,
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
                            SearchSectionHeader(title = strings.filterSongs)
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
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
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
                            SearchSectionHeader(title = strings.filterArtists)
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
                                sharedArtworkKey = if (!isAllMode || artist.artistId != topArtistId) {
                                    "artwork_${artist.artistId}"
                                } else null,
                                animatedVisibilityScope = animatedVisibilityScope,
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
                            SearchSectionHeader(title = strings.filterAlbums)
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
                                sharedArtworkKey = if (!isAllMode || (album.playlistId != topAlbumId && album.playlistId != topPlaylistId)) {
                                    "artwork_${album.playlistId}"
                                } else null,
                                animatedVisibilityScope = animatedVisibilityScope,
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
                            SearchSectionHeader(title = strings.filterPlaylists)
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
                                sharedArtworkKey = if (!isAllMode || (playlist.playlistId != topPlaylistId && playlist.playlistId != topAlbumId && playlist.playlistId !in albumIdsShown)) {
                                    "artwork_${playlist.playlistId}"
                                } else null,
                                animatedVisibilityScope = animatedVisibilityScope,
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
                            SearchSectionHeader(title = strings.filterVideos)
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
                                isCurrentTrack = currentPlayingVideoId == video.videoId,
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
                    imageVector = MaterialSymbolsRounded.Search,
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
                        imageVector = MaterialSymbolsRounded.NorthWest,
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
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current + 24.dp)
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
                    text = strings.searchRecentSearches,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White
                )
                Text(
                    text = strings.searchClearAll,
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
                    imageVector = MaterialSymbolsRounded.History,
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
                        imageVector = MaterialSymbolsRounded.NorthWest,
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
                        imageVector = MaterialSymbolsRounded.Close,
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
                    MaterialSymbolsRounded.KeyboardArrowUp
                } else {
                    MaterialSymbolsRounded.KeyboardArrowDown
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
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenArtistMenu(artist) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = artist.thumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 24.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.Person,
            modifier = Modifier
                .size(48.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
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
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(album, null) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = album.thumbnailUrl,
            contentDescription = album.title,
            cornerRadius = 10.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.Album,
            modifier = Modifier
                .size(48.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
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
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(playlist, null) } },
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            cornerRadius = 10.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.QueueMusic,
            modifier = Modifier
                .size(48.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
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
    val itemMenuHandler = LocalItemContextMenuHandler.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableLongClickable(
                pressedScale = 0.98f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenTrackMenu(track) } },
                onClick = onClick
            )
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
                targetSizePx = 256,
                placeholderIcon = MaterialSymbolsRounded.OndemandVideo,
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
                        imageVector = MaterialSymbolsRounded.GraphicEq,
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
