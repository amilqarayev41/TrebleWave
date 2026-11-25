package com.amil.treblewave.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors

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
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var isBioExpanded by remember(artistPage?.artistId) { mutableStateOf(false) }
    var isBioTruncated by remember(artistPage?.artistId, artistPage?.description) {
        mutableStateOf(false)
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
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = artistPage?.name ?: "Artist",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onToggleSubscribe != null && artistPage != null) {
                OutlinedButton(
                    onClick = onToggleSubscribe,
                    colors = if (isSubscribed) {
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = TrebleWaveColors.Gray20,
                            contentColor = TrebleWaveColors.White
                        )
                    } else {
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = TrebleWaveColors.White
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Icon(
                        imageVector = if (isSubscribed) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isSubscribed) "Subscribed" else "Subscribe",
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        HorizontalDivider(color = TrebleWaveColors.Gray20)

        when {
            isLoading && artistPage == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TrebleWaveColors.White)
                }
            }

            errorMessage != null && artistPage == null -> {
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

            artistPage != null -> {
                val topSongs = artistPage.topSongs
                val albums = artistPage.albums
                val singlesAndEps = artistPage.singlesAndEps
                val bannerUrl = artistPage.bannerUrl
                    ?: topSongs.firstOrNull()?.thumbnailUrl
                val formattedSubscribers = remember(artistPage.subscriberCountText) {
                    InnerTubeParser.formatSubscriberCount(artistPage.subscriberCountText)
                }

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item(key = "artist_banner_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            ArtworkImage(
                                videoId = null,
                                thumbnailUrl = bannerUrl,
                                contentDescription = artistPage.name,
                                cornerRadius = 18.dp,
                                targetSizePx = 1080,
                                placeholderIcon = Icons.Rounded.Person,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = artistPage.name,
                                fontFamily = InterFontFamily,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            formattedSubscribers?.let { subs ->
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subs,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.sp,
                                    color = TrebleWaveColors.Gray80
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Artist Action Row: Play | Shuffle | Radio | Subscribe (if not in top bar or quick access)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (topSongs.isNotEmpty()) {
                                    Button(
                                        onClick = { onPlayTopSongs(topSongs) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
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
                                            if (onShuffleTopSongs != null) {
                                                onShuffleTopSongs(topSongs)
                                            } else {
                                                onPlayTopSongs(topSongs.shuffled())
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shuffle,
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

                                    OutlinedButton(
                                        onClick = {
                                            val seed = topSongs.firstOrNull() ?: return@OutlinedButton
                                            if (onStartArtistRadio != null) {
                                                onStartArtistRadio(seed)
                                            } else {
                                                onPlayTopSongs(topSongs)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Radio,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Radio",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            artistPage.description?.takeIf { it.isNotBlank() }?.let { bio ->
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = bio,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.sp,
                                    color = TrebleWaveColors.Gray80,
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
                                        text = if (isBioExpanded) "Show less" else "Read more",
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrebleWaveColors.White,
                                        modifier = Modifier
                                            .clickable { isBioExpanded = !isBioExpanded }
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = TrebleWaveColors.Gray20)
                    }

                    if (isLoading && topSongs.isEmpty() && albums.isEmpty() && singlesAndEps.isEmpty()) {
                        item(key = "artist_loading_body") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = TrebleWaveColors.White)
                            }
                        }
                    }

                    if (topSongs.isNotEmpty()) {
                        item(key = "top_songs_header") {
                            Text(
                                text = "Top Songs",
                                fontFamily = InterFontFamily,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 16.dp,
                                    bottom = 6.dp
                                )
                            )
                        }

                        itemsIndexed(
                            items = topSongs,
                            key = { _, track -> "artist_song_${track.videoId}" }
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
                        item(key = "discography_albums_section") {
                            DiscographyCarouselSection(
                                title = "Albums",
                                items = albums,
                                onAlbumClick = onAlbumClick
                            )
                        }
                    }

                    if (singlesAndEps.isNotEmpty()) {
                        item(key = "discography_singles_section") {
                            DiscographyCarouselSection(
                                title = "Singles & EPs",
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
    ) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = items,
                key = { it.playlistId }
            ) { album ->
                Column(
                    modifier = Modifier
                        .width(148.dp)
                        .clickable { onAlbumClick(album) }
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = album.highResThumbnailUrl,
                        contentDescription = album.title,
                        cornerRadius = 12.dp,
                        targetSizePx = 512,
                        placeholderIcon = Icons.Rounded.Album,
                        modifier = Modifier.size(148.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = album.title,
                        fontFamily = InterFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (album.isExplicit) {
                            ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                        }
                        album.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                            Text(
                                text = sub,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                color = TrebleWaveColors.Gray80,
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
