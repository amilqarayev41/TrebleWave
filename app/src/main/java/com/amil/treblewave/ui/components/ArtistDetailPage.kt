package com.amil.treblewave.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import kotlinx.coroutines.CancellationException

@Composable
fun ArtistDetailPage(
    artistPage: ArtistPage?,
    isLoading: Boolean,
    errorMessage: String?,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onPlayTopSongs: (List<Track>) -> Unit,
    onAlbumClick: (Playlist) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    isSubscribed: Boolean = false,
    onToggleSubscribe: (() -> Unit)? = null,
    onShuffleTopSongs: ((List<Track>) -> Unit)? = null,
    onStartArtistRadio: ((Track) -> Unit)? = null,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }

    PredictiveBackHandler { backEvents ->
        try {
            backEvents.collect { event ->
                predictiveBackProgress = if (reducedMotion) 0f else event.progress.coerceIn(0f, 1f)
            }
            predictiveBackProgress = 0f
            onBack()
        } catch (e: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    var isBioExpanded by remember(artistPage?.artistId) { mutableStateOf(false) }
    var isBioTruncated by remember(artistPage?.artistId, artistPage?.description) {
        mutableStateOf(false)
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
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = MaterialSymbolsRounded.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.onSurface
                )
            }
            Text(
                text = artistPage?.name ?: "Artist",
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onToggleSubscribe != null && artistPage != null) {
                FilledTonalButton(
                    onClick = onToggleSubscribe,
                    colors = if (isSubscribed) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = cs.secondaryContainer,
                            contentColor = cs.onSecondaryContainer
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = cs.primaryContainer,
                            contentColor = cs.onPrimaryContainer
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .height(36.dp)
                ) {
                    Icon(
                        imageVector = if (isSubscribed) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isSubscribed) com.amil.treblewave.ui.i18n.LocalAppStrings.current.actionSubscribed else com.amil.treblewave.ui.i18n.LocalAppStrings.current.actionSubscribe,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

        val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
        when {
            isLoading && artistPage == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = cs.primary)
                }
            }

            errorMessage != null && artistPage == null -> {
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
                                Text(strings.actionRetry)
                            }
                        }
                    }
                }
            }

            artistPage != null -> {
                val topSongs = artistPage.topSongs
                val albums = artistPage.albums
                val singlesAndEps = artistPage.singlesAndEps
                val bannerUrl = artistPage.bannerUrl
                    ?: topSongs.firstOrNull()?.thumbnailUrl
                val formattedSubscribers = remember(artistPage.subscriberCountText) {
                    InnerTubeParser.formatSubscriberCount(artistPage.subscriberCountText)
                }

                val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = floatingBottomInset + 24.dp)
                ) {
                    item(key = "artist_banner_header", contentType = "header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                shadowElevation = 8.dp,
                                color = cs.surfaceContainerHigh
                            ) {
                                ArtworkImage(
                                    videoId = null,
                                    thumbnailUrl = bannerUrl,
                                    contentDescription = artistPage.name,
                                    cornerRadius = 22.dp,
                                    targetSizePx = 1080,
                                    placeholderIcon = MaterialSymbolsRounded.Person,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(214.dp)
                                        .sharedArtworkElement(
                                            key = sharedArtworkKey,
                                            animatedVisibilityScope = animatedVisibilityScope
                                        )
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = artistPage.name,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            formattedSubscribers?.let { subs ->
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subs,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Artist Action Row: Play | Shuffle | Radio
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (topSongs.isNotEmpty()) {
                                    val playInteraction = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = { onPlayTopSongs(topSongs) },
                                        interactionSource = playInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .pressScale(playInteraction),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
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
                                            if (onShuffleTopSongs != null) {
                                                onShuffleTopSongs(topSongs)
                                            } else {
                                                onPlayTopSongs(topSongs.shuffled())
                                            }
                                        },
                                        interactionSource = shuffleInteraction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .pressScale(shuffleInteraction),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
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

                                    val radioInteraction = remember { MutableInteractionSource() }
                                    FilledTonalButton(
                                        onClick = {
                                            val seed = topSongs.firstOrNull() ?: return@FilledTonalButton
                                            if (onStartArtistRadio != null) {
                                                onStartArtistRadio(seed)
                                            } else {
                                                onPlayTopSongs(topSongs)
                                            }
                                        },
                                        interactionSource = radioInteraction,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = cs.surfaceContainerHigh,
                                            contentColor = cs.onSurface
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .pressScale(radioInteraction),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Radio,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Radio",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            artistPage.description?.takeIf { it.isNotBlank() }?.let { bio ->
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    maxLines = if (isBioExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { layoutResult ->
                                        if (!isBioExpanded && layoutResult.hasVisualOverflow) {
                                            isBioTruncated = true
                                        }
                                    },
                                    modifier = Modifier.clickable {
                                        if (isBioTruncated || isBioExpanded) {
                                            isBioExpanded = !isBioExpanded
                                        }
                                    }
                                )
                                if (isBioTruncated || isBioExpanded || bio.length > 140) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isBioExpanded) strings.actionShowLess else strings.actionShowMore,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = cs.primary,
                                        modifier = Modifier
                                            .clickable { isBioExpanded = !isBioExpanded }
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                    }

                    if (isLoading && topSongs.isEmpty() && albums.isEmpty() && singlesAndEps.isEmpty()) {
                        item(key = "artist_loading_body") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        }
                    }

                    if (topSongs.isNotEmpty()) {
                        item(key = "top_songs_header", contentType = "section_title") {
                            Text(
                                text = strings.artistTopSongs,
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 18.dp,
                                    bottom = 8.dp
                                )
                            )
                        }

                        itemsIndexed(
                            items = topSongs,
                            key = { _, track -> "artist_song_${track.videoId}" },
                            contentType = { _, _ -> "track_row" }
                        ) { index, track ->
                            TrackListItem(
                                track = track,
                                trackNumber = index + 1,
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                onTrackClick = { clicked -> onTrackClick(clicked, topSongs) },
                                onToggleLike = onToggleLike,
                                onToggleDownload = onToggleDownload,
                                downloadProgress = downloadProgressMap[track.videoId]
                            )
                        }
                    }

                    if (albums.isNotEmpty()) {
                        item(key = "discography_albums_section", contentType = "carousel") {
                            DiscographyCarouselSection(
                                title = strings.tabAlbums,
                                items = albums,
                                onAlbumClick = onAlbumClick
                            )
                        }
                    }

                    if (singlesAndEps.isNotEmpty()) {
                        item(key = "discography_singles_section", contentType = "carousel") {
                            DiscographyCarouselSection(
                                title = strings.artistSingles,
                                items = singlesAndEps,
                                onAlbumClick = onAlbumClick
                            )
                        }
                    }

                    item(key = "artist_bottom_spacer") {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscographyCarouselSection(
    title: String,
    items: List<Playlist>,
    onAlbumClick: (Playlist) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        val itemMenuHandler = LocalItemContextMenuHandler.current
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = items,
                key = { it.playlistId }
            ) { album ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = cs.surfaceContainerLow,
                    modifier = Modifier
                        .width(156.dp)
                        .pressableLongClickable(
                            onLongClick = itemMenuHandler?.let { h -> { h.onOpenCollectionMenu(album, null) } },
                            onClick = { onAlbumClick(album) }
                        )
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        ArtworkImage(
                            videoId = null,
                            thumbnailUrl = album.highResThumbnailUrl,
                            contentDescription = album.title,
                            cornerRadius = 12.dp,
                            targetSizePx = 320,
                            placeholderIcon = MaterialSymbolsRounded.Album,
                            modifier = Modifier.size(140.dp)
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
                                ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                            }
                            album.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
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
}

