package com.amil.treblewave.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressableClickable
import com.amil.treblewave.ui.motion.sharedArtworkElement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.components.pressableLongClickable
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.screens.search.SearchDetailDestination
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentPlayingVideoId by viewModel.currentPlayingVideoId.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val subscribedArtists by viewModel.subscribedArtists.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.savedPlaylists.collectAsStateWithLifecycle()

    val reducedMotion = LocalReducedMotion.current
    val strings = LocalAppStrings.current
    val homeListState = rememberLazyListState()

    LaunchedEffect(retapTrigger) {
        if (retapTrigger > 0) {
            homeListState.animateScrollToItem(0)
        }
    }

    AnimatedContent(
        targetState = uiState.activeDetail,
        contentKey = { detail ->
            when (detail) {
                is SearchDetailDestination.Artist -> "artist_${detail.artistItem.artistId}"
                is SearchDetailDestination.Album -> "album_${detail.albumItem.playlistId}"
                null -> "home_feed"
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
        label = "home_detail_transition"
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
                    onAlbumClick = viewModel::openAlbumOrPlaylist,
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
                    onAlbumClick = viewModel::openAlbumOrPlaylist,
                    isSaved = isSaved,
                    onToggleSaveAlbum = { viewModel.toggleSaveAlbum(currentAlbumItem, activeDetail.page) },
                    sharedArtworkKey = "artwork_$albumId",
                    animatedVisibilityScope = animatedVisibilityScope,
                    modifier = Modifier.fillMaxSize()
                )
            }

            null -> {
                when {
                    uiState.isLoading && uiState.feed.isEmpty -> {
                        HomeLoadingSkeletonFeed(
                            moodChips = uiState.feed.moodChips,
                            selectedMood = uiState.selectedMood,
                            onMoodSelected = viewModel::onMoodSelected,
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        )
                    }

                    uiState.errorMessage != null && uiState.feed.isEmpty -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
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
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = uiState.errorMessage ?: "Unable to load Home feed",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                FilledTonalButton(onClick = { viewModel.loadHomeFeed() }) {
                                    Text(strings.actionRetry)
                                }
                            }
                        }
                    }

                    else -> {
                        val feed = uiState.feed
                        val recentColumns = remember(feed.recents) {
                            feed.recents.chunked(4)
                        }
                        // Ensure every playlist/album ID gets a shared element key on its first shelf only
                        val sharedOwnerByPlaylistId = remember(feed) {
                            val map = mutableMapOf<String, String>()
                            feed.newReleases.forEach { map.putIfAbsent(it.playlistId, "new_rel") }
                            feed.recommendedAlbums.forEach { map.putIfAbsent(it.playlistId, "rec_album") }
                            feed.fromYourLibrary.forEach { map.putIfAbsent(it.playlistId, "from_lib") }
                            feed.fromTheCommunity.forEach { map.putIfAbsent(it.playlistId, "community") }
                            feed.featuredPlaylists.forEach { map.putIfAbsent(it.playlistId, "feat") }
                            feed.mixesForYou.forEach { map.putIfAbsent(it.playlistId, "mix") }
                            map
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
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .statusBarsPadding()
                                )
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            LazyColumn(
                                state = homeListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = LocalFloatingBottomInset.current + 20.dp)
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
                                                color = MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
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

                                // 1. Recents
                                if (recentColumns.isNotEmpty()) {
                                    item(key = "section_recents") {
                                        HomeSectionTitle(title = strings.sectionRecents)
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
                                                            isCurrentTrack = currentPlayingVideoId == track.videoId,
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

                                // 2. New releases
                                if (feed.newReleases.isNotEmpty()) {
                                    item(key = "section_new_releases") {
                                        HomeSectionTitle(title = strings.sectionNewReleases)
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = feed.newReleases,
                                                key = { "new_rel_${it.playlistId}" }
                                            ) { release ->
                                                HomeAlbumCard(
                                                    album = release,
                                                    sharedArtworkKey = if (sharedOwnerByPlaylistId[release.playlistId] == "new_rel") {
                                                        "artwork_${release.playlistId}"
                                                    } else null,
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                    onClick = { viewModel.openAlbumOrPlaylist(release) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 3. Top picks for you
                                if (feed.topPicks.isNotEmpty()) {
                                    item(key = "section_top_picks") {
                                        val title = uiState.activeFeedMood?.let { "${it.title} • ${strings.sectionTopPicks}" }
                                            ?: strings.sectionTopPicks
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

                                // 4. Your favourite artists
                                if (feed.favouriteArtists.isNotEmpty()) {
                                    item(key = "section_favourite_artists") {
                                        HomeSectionTitle(title = strings.sectionFavouriteArtists)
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
                                                    sharedArtworkKey = "artwork_${artist.artistId}",
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                    onClick = { viewModel.openArtist(artist) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 5. Albums you might like
                                if (feed.recommendedAlbums.isNotEmpty()) {
                                    item(key = "section_recommended_albums") {
                                        HomeSectionTitle(title = strings.sectionRecommendedAlbums)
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
                                                    sharedArtworkKey = if (sharedOwnerByPlaylistId[album.playlistId] == "rec_album") {
                                                        "artwork_${album.playlistId}"
                                                    } else null,
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                    onClick = { viewModel.openAlbumOrPlaylist(album) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 6. Trendings for you
                                if (feed.trendingsForYou.isNotEmpty()) {
                                    item(key = "section_trendings_for_you") {
                                        HomeSectionTitle(title = strings.sectionTrendingsForYou)
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = feed.trendingsForYou,
                                                key = { "trending_${it.videoId}" }
                                            ) { track ->
                                                TopPickSongCard(
                                                    track = track,
                                                    onClick = { viewModel.onTrackSelected(track, feed.trendingsForYou) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 7. From your library
                                if (feed.fromYourLibrary.isNotEmpty()) {
                                    item(key = "section_from_your_library") {
                                        HomeSectionTitle(title = strings.sectionFromYourLibrary)
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = feed.fromYourLibrary,
                                                key = { "from_lib_${it.playlistId}" }
                                            ) { item ->
                                                val key = if (sharedOwnerByPlaylistId[item.playlistId] == "from_lib") {
                                                    "artwork_${item.playlistId}"
                                                } else null
                                                if (item.isAlbum) {
                                                    HomeAlbumCard(
                                                        album = item,
                                                        sharedArtworkKey = key,
                                                        animatedVisibilityScope = animatedVisibilityScope,
                                                        onClick = { viewModel.openAlbumOrPlaylist(item) }
                                                    )
                                                } else {
                                                    HomePlaylistCard(
                                                        playlist = item,
                                                        sharedArtworkKey = key,
                                                        animatedVisibilityScope = animatedVisibilityScope,
                                                        onClick = { viewModel.openAlbumOrPlaylist(item) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 8. From the community
                                if (feed.fromTheCommunity.isNotEmpty()) {
                                    item(key = "section_from_the_community") {
                                        HomeSectionTitle(title = strings.sectionFromTheCommunity)
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = feed.fromTheCommunity,
                                                key = { "community_${it.playlistId}" }
                                            ) { playlist ->
                                                HomePlaylistCard(
                                                    playlist = playlist,
                                                    sharedArtworkKey = if (sharedOwnerByPlaylistId[playlist.playlistId] == "community") {
                                                        "artwork_${playlist.playlistId}"
                                                    } else null,
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                    onClick = { viewModel.openAlbumOrPlaylist(playlist) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 9. Forgotten favorites
                                if (feed.forgottenFavorites.isNotEmpty()) {
                                    item(key = "section_forgotten_favorites") {
                                        HomeSectionTitle(title = strings.sectionForgottenFavorites)
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = feed.forgottenFavorites,
                                                key = { "forgotten_${it.videoId}" }
                                            ) { track ->
                                                TopPickSongCard(
                                                    track = track,
                                                    onClick = { viewModel.onTrackSelected(track, feed.forgottenFavorites) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 10. Featured playlists
                                if (feed.featuredPlaylists.isNotEmpty()) {
                                    item(key = "section_featured_playlists") {
                                        HomeSectionTitle(title = strings.sectionFeaturedPlaylists)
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
                                                    sharedArtworkKey = if (sharedOwnerByPlaylistId[playlist.playlistId] == "feat") {
                                                        "artwork_${playlist.playlistId}"
                                                    } else null,
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                    onClick = { viewModel.openAlbumOrPlaylist(playlist) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 11. Mixes for you
                                if (feed.mixesForYou.isNotEmpty()) {
                                    item(key = "section_mixes_for_you") {
                                        HomeSectionTitle(title = strings.sectionMixesForYou)
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = feed.mixesForYou,
                                                key = { "mix_${it.playlistId}" }
                                            ) { mix ->
                                                HomePlaylistCard(
                                                    playlist = mix,
                                                    sharedArtworkKey = if (sharedOwnerByPlaylistId[mix.playlistId] == "mix") {
                                                        "artwork_${mix.playlistId}"
                                                    } else null,
                                                    animatedVisibilityScope = animatedVisibilityScope,
                                                    onClick = { viewModel.openAlbumOrPlaylist(mix) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Show pulsing gray loading placeholders for remote sections while
                                // initial YouTube Music feed is still loading (e.g. when local Recents loaded first)
                                if (uiState.isLoading && !uiState.hasLoadedRemoteFeed) {
                                    item(key = "remote_sections_loading_skeleton") {
                                        HomeRemoteSectionsSkeletonBlock()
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
private fun HomeRemoteSectionsSkeletonBlock() {
    val cs = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition(label = "home_inline_skeleton_pulse")
    val placeholderColor by infiniteTransition.animateColor(
        initialValue = cs.surfaceContainerHigh,
        targetValue = cs.surfaceContainerHighest,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home_inline_skeleton_color"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonSectionTitleBar(widthDp = 175, color = placeholderColor)
        SkeletonSquareCardRow(color = placeholderColor)

        SkeletonSectionTitleBar(widthDp = 200, color = placeholderColor)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            userScrollEnabled = false
        ) {
            items(5) {
                Column(
                    modifier = Modifier.width(104.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(placeholderColor)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(13.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(placeholderColor)
                    )
                }
            }
        }

        SkeletonSectionTitleBar(widthDp = 210, color = placeholderColor)
        SkeletonSquareCardRow(color = placeholderColor)

        SkeletonSectionTitleBar(widthDp = 185, color = placeholderColor)
        SkeletonSquareCardRow(color = placeholderColor)
    }
}

@Composable
private fun HomeLoadingSkeletonFeed(
    moodChips: List<HomeMoodChip>,
    selectedMood: HomeMoodChip?,
    onMoodSelected: (HomeMoodChip?) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition(label = "home_skeleton_pulse")
    val placeholderColor by infiniteTransition.animateColor(
        initialValue = cs.surfaceContainerHigh,
        targetValue = cs.surfaceContainerHighest,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home_skeleton_color"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalFloatingBottomInset.current + 20.dp),
        userScrollEnabled = false
    ) {
        item(key = "skel_header") {
            TrebleWaveBrandHeader()
            HomeMoodChipsRow(
                moodChips = moodChips,
                selectedMood = selectedMood,
                onMoodSelected = onMoodSelected
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        item(key = "skel_recents") {
            SkeletonSectionTitleBar(widthDp = 110, color = placeholderColor)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(placeholderColor)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(170.dp)
                                    .height(14.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(placeholderColor)
                            )
                            Box(
                                modifier = Modifier
                                    .width(115.dp)
                                    .height(11.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(placeholderColor)
                            )
                        }
                    }
                }
            }
        }

        item(key = "skel_top_picks") {
            SkeletonSectionTitleBar(widthDp = 175, color = placeholderColor)
            SkeletonSquareCardRow(color = placeholderColor)
        }

        item(key = "skel_artists") {
            SkeletonSectionTitleBar(widthDp = 200, color = placeholderColor)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                userScrollEnabled = false
            ) {
                items(5) {
                    Column(
                        modifier = Modifier.width(104.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .background(placeholderColor)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(13.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(placeholderColor)
                        )
                    }
                }
            }
        }

        item(key = "skel_albums") {
            SkeletonSectionTitleBar(widthDp = 210, color = placeholderColor)
            SkeletonSquareCardRow(color = placeholderColor)
        }

        item(key = "skel_playlists") {
            SkeletonSectionTitleBar(widthDp = 185, color = placeholderColor)
            SkeletonSquareCardRow(color = placeholderColor)
        }
    }
}

@Composable
private fun SkeletonSectionTitleBar(widthDp: Int, color: Color) {
    Box(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 14.dp)
            .width(widthDp.dp)
            .height(22.dp)
            .clip(MaterialTheme.shapes.small)
            .background(color)
    )
}

@Composable
private fun SkeletonSquareCardRow(color: Color) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        items(5) {
            Column(modifier = Modifier.width(136.dp)) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(color)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .height(14.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(color)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(11.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(color)
                )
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
    val cs = MaterialTheme.colorScheme
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "mood_chip_all") {
            val isAllSelected = selectedMood == null
            FilterChip(
                selected = isAllSelected,
                onClick = { onMoodSelected(null) },
                label = {
                    Text(
                        text = "All",
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                leadingIcon = if (isAllSelected) {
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
                    selected = isAllSelected,
                    borderColor = cs.outlineVariant,
                    selectedBorderColor = Color.Transparent
                )
            )
        }

        items(
            items = moodChips,
            key = { "mood_chip_${it.title}" }
        ) { chip ->
            val isSelected = selectedMood?.title.equals(chip.title, ignoreCase = true)
            FilterChip(
                selected = isSelected,
                onClick = { onMoodSelected(chip) },
                label = {
                    Text(
                        text = chip.title,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                leadingIcon = if (isSelected) {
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
                    selected = isSelected,
                    borderColor = cs.outlineVariant,
                    selectedBorderColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun TrebleWaveBrandHeader() {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(14.dp),
            color = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_music_note),
                    contentDescription = "TrebleWave Logo",
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "TrebleWave",
            style = MaterialTheme.typography.headlineMedium,
            color = cs.onSurface
        )
    }
}

@Composable
private fun HomeSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp)
    )
}

@Composable
private fun TopPickSongCard(
    track: Track,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .width(136.dp)
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenTrackMenu(track) } },
                onClick = onClick
            ),
        shape = MaterialTheme.shapes.large,
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            ArtworkImage(
                videoId = track.videoId,
                thumbnailUrl = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 12.dp,
                targetSizePx = 256,
                modifier = Modifier.size(120.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) {
                    com.amil.treblewave.ui.components.ExplicitBadge(
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FavouriteArtistCircleItem(
    artist: ArtistItem,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(104.dp)
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenArtistMenu(artist) } },
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtworkImage(
            videoId = null,
            thumbnailUrl = artist.thumbnailUrl,
            contentDescription = artist.name,
            cornerRadius = 52.dp,
            targetSizePx = 256,
            placeholderIcon = MaterialSymbolsRounded.Person,
            modifier = Modifier
                .size(104.dp)
                .sharedArtworkElement(
                    key = sharedArtworkKey,
                    animatedVisibilityScope = animatedVisibilityScope
                )
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall,
            color = cs.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeAlbumCard(
    album: Playlist,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .width(136.dp)
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(album, null) } },
                onClick = onClick
            ),
        shape = MaterialTheme.shapes.large,
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            ArtworkImage(
                videoId = null,
                thumbnailUrl = album.thumbnailUrl,
                contentDescription = album.title,
                cornerRadius = 12.dp,
                targetSizePx = 256,
                placeholderIcon = MaterialSymbolsRounded.Album,
                modifier = Modifier
                    .size(120.dp)
                    .sharedArtworkElement(
                        key = sharedArtworkKey,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (album.isExplicit) {
                    com.amil.treblewave.ui.components.ExplicitBadge(
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Text(
                    text = album.cleanArtistSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HomePlaylistCard(
    playlist: Playlist,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val itemMenuHandler = LocalItemContextMenuHandler.current
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .width(136.dp)
            .pressableLongClickable(
                pressedScale = 0.96f,
                onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(playlist, null) } },
                onClick = onClick
            ),
        shape = MaterialTheme.shapes.large,
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            ArtworkImage(
                videoId = null,
                thumbnailUrl = playlist.thumbnailUrl,
                contentDescription = playlist.title,
                cornerRadius = 12.dp,
                targetSizePx = 256,
                placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                modifier = Modifier
                    .size(120.dp)
                    .sharedArtworkElement(
                        key = sharedArtworkKey,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
