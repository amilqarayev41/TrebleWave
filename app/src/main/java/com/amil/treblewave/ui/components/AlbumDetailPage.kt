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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.theme.TrebleWaveColors

private val TRACK_OR_SONG_COUNT_REGEX = Regex("""\b\d+\s+(track|song)s?\b""", RegexOption.IGNORE_CASE)

@Composable
fun AlbumDetailPage(
    albumPage: AlbumPage?,
    isLoading: Boolean,
    errorMessage: String?,
    currentPlayingVideoId: String?,
    downloadProgressMap: Map<String, TrackDownloadProgress>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onShuffleAll: ((List<Track>) -> Unit)? = null,
    onArtistClick: ((ArtistItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isPlaylist = albumPage?.isPlaylist == true

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = albumPage?.title ?: if (isPlaylist) "Playlist" else "Album",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = TrebleWaveColors.Gray20)

        when {
            isLoading && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TrebleWaveColors.White)
                }
            }

            errorMessage != null && (albumPage == null || albumPage.tracks.isEmpty()) -> {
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

            albumPage != null -> {
                val tracks = albumPage.tracks
                val coverUrl = albumPage.thumbnailUrl
                    ?: tracks.firstOrNull()?.thumbnailUrl

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item(key = "album_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ArtworkImage(
                                videoId = tracks.firstOrNull()?.videoId,
                                thumbnailUrl = coverUrl,
                                contentDescription = albumPage.title,
                                cornerRadius = 16.dp,
                                targetSizePx = 1080,
                                placeholderIcon = if (isPlaylist) {
                                    Icons.Default.QueueMusic
                                } else {
                                    Icons.Default.Album
                                },
                                modifier = Modifier.size(216.dp)
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = albumPage.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            val artistId = albumPage.artistId
                            Text(
                                text = albumPage.artistName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (!artistId.isNullOrBlank() && onArtistClick != null) {
                                    TrebleWaveColors.White
                                } else {
                                    TrebleWaveColors.Gray80
                                },
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = if (!artistId.isNullOrBlank() && onArtistClick != null) {
                                    Modifier.clickable {
                                        onArtistClick(
                                            ArtistItem(
                                                artistId = artistId,
                                                name = albumPage.artistName
                                            )
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )

                            val primarySub = albumPage.yearOrSubtitle
                                ?.takeIf { it.isNotBlank() && !it.equals(albumPage.artistName, ignoreCase = true) }
                            val primaryHasCount = primarySub != null &&
                                TRACK_OR_SONG_COUNT_REGEX.containsMatchIn(primarySub)
                            val secondarySub = when {
                                primaryHasCount -> null
                                !albumPage.secondSubtitle.isNullOrBlank() -> albumPage.secondSubtitle
                                tracks.isNotEmpty() -> "${tracks.size} songs"
                                else -> null
                            }

                            val metaLine = listOfNotNull(primarySub, secondarySub)
                                .distinct()
                                .joinToString(" • ")

                            if (metaLine.isNotEmpty() || (!isPlaylist && albumPage.isExplicit)) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (!isPlaylist && albumPage.isExplicit) {
                                        ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                    }
                                    if (metaLine.isNotEmpty()) {
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TrebleWaveColors.Gray80,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            if (tracks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { onPlayAll(tracks) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Play",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            if (onShuffleAll != null) {
                                                onShuffleAll(tracks)
                                            } else {
                                                onPlayAll(tracks.shuffled())
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shuffle,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Shuffle",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = { onDownloadAll(tracks) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Download",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = TrebleWaveColors.Gray20)
                    }

                    if (tracks.isEmpty()) {
                        item(key = "empty_album_tracks") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No playable tracks found in this ${if (isPlaylist) "playlist" else "album"}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TrebleWaveColors.Gray80
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = tracks,
                            key = { _, track -> "album_track_${track.videoId}" }
                        ) { index, track ->
                            TrackListItem(
                                track = track,
                                trackNumber = index + 1,
                                isCurrentTrack = currentPlayingVideoId == track.videoId,
                                onTrackClick = { clicked -> onTrackClick(clicked, tracks) },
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
}
