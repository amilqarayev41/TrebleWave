package com.amil.treblewave.ui.screens.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.ui.components.TrackListItem
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.iosElasticOverscroll
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    modifier: Modifier = Modifier
) {
    val tracks by viewModel.offlineTracks.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val currentPlayingVideoId by remember(viewModel) {
        viewModel.playerState.map { it.currentTrack?.videoId }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.playerState.value.currentTrack?.videoId)

    val downloadedCount = tracks.count {
        (downloadProgressMap[it.videoId]?.state ?: it.downloadState) == DownloadState.DOWNLOADED
    }
    val downloadingCount = tracks.count {
        (downloadProgressMap[it.videoId]?.state ?: it.downloadState) == DownloadState.DOWNLOADING
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Offline Downloads ($downloadedCount ready)",
                    style = MaterialTheme.typography.titleMedium
                )
                val cacheMb = cacheSizeBytes.toDouble() / (1024.0 * 1024.0)
                val statusSubtitle = buildList {
                    add("%.1f MB cached".format(cacheMb))
                    if (downloadingCount > 0) {
                        add("$downloadingCount downloading")
                    }
                }.joinToString(" • ")

                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            if (tracks.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = viewModel::clearAllDownloads,
                        height = 40.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Delete,
                            contentDescription = "Clear all downloads",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = viewModel::playAllOffline,
                        enabled = downloadedCount > 0,
                        primary = true,
                        height = 40.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Play All",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No offline tracks downloaded yet. Tap the download icon on any track in Search or Library to save it for offline playback.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .iosElasticOverscroll()
            ) {
                items(
                    items = tracks,
                    key = { it.videoId },
                    contentType = { "download_track" }
                ) { track ->
                    TrackListItem(
                        track = track,
                        isCurrentTrack = currentPlayingVideoId == track.videoId,
                        onTrackClick = viewModel::playTrack,
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload,
                        downloadProgress = downloadProgressMap[track.videoId]
                    )
                }
            }
        }
    }
}
