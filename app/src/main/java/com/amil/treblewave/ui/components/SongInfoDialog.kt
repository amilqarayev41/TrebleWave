package com.amil.treblewave.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.domain.model.SongInfo
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.theme.LocalIsDarkTheme

/**
 * Optical Liquid Glass modal dialog showing full track metadata & credits:
 * Album name, Release date, Streaming count, Like count, Artist name(s),
 * Composition & lyrics, Production & engineering, and Information source.
 */
@Composable
internal fun SongInfoDialog(
    track: Track,
    onFetchSongInfo: suspend (Track) -> Result<SongInfo>,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current

    var songInfo by remember(track.videoId) { mutableStateOf<SongInfo?>(null) }
    var isLoading by remember(track.videoId) { mutableStateOf(true) }
    var loadFailed by remember(track.videoId) { mutableStateOf(false) }

    LaunchedEffect(track.videoId) {
        isLoading = true
        loadFailed = false
        val result = onFetchSongInfo(track)
        result.onSuccess { info ->
            songInfo = info
        }.onFailure {
            loadFailed = true
            songInfo = SongInfo(
                videoId = track.videoId,
                title = track.title,
                albumName = track.cleanAlbum,
                artists = listOf(track.cleanArtist),
                informationSource = if (track.isLocalFile) "Local device file" else "YouTube Music"
            )
        }
        isLoading = false
    }

    val tileBg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
    val tileBorder = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)

    OpaqueModalDialog(
        title = strings.songInfoTitle,
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Compact track header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = track.videoId,
                        thumbnailUrl = track.thumbnailUrl,
                        contentDescription = track.title,
                        cornerRadius = 10.dp,
                        targetSizePx = 256,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = track.cleanArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = cs.primary,
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = strings.songInfoLoading,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    val info = songInfo
                    if (info != null) {
                        // 2×2 Metrics & Release Summary Grid
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SongInfoStatTile(
                                    label = strings.labelAlbum,
                                    value = info.albumName ?: "—",
                                    muted = info.albumName == null,
                                    backgroundColor = tileBg,
                                    borderColor = tileBorder,
                                    modifier = Modifier.weight(1f)
                                )
                                SongInfoStatTile(
                                    label = strings.songInfoReleaseDate,
                                    value = info.releaseDate ?: "—",
                                    muted = info.releaseDate == null,
                                    backgroundColor = tileBg,
                                    borderColor = tileBorder,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SongInfoStatTile(
                                    label = strings.songInfoStreams,
                                    value = info.streamingCount ?: "—",
                                    muted = info.streamingCount == null,
                                    backgroundColor = tileBg,
                                    borderColor = tileBorder,
                                    modifier = Modifier.weight(1f)
                                )
                                SongInfoStatTile(
                                    label = strings.songInfoLikes,
                                    value = info.likeCount ?: "—",
                                    muted = info.likeCount == null,
                                    backgroundColor = tileBg,
                                    borderColor = tileBorder,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                        // Artist name(s)
                        SongInfoCreditSection(
                            heading = if (info.artists.size > 1) strings.songInfoArtists else strings.labelArtist,
                            items = info.artists.ifEmpty { listOf(track.cleanArtist) },
                            emptyFallback = "—"
                        )

                        // Composition & lyrics
                        SongInfoCreditSection(
                            heading = strings.songInfoComposition,
                            items = info.compositionAndLyrics,
                            emptyFallback = "—"
                        )

                        // Production & engineering
                        SongInfoCreditSection(
                            heading = strings.songInfoProduction,
                            items = info.productionAndEngineering,
                            emptyFallback = "—"
                        )

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                        // Information source
                        SongInfoCreditSection(
                            heading = strings.songInfoSource,
                            items = listOfNotNull(info.informationSource?.takeIf { it.isNotBlank() }),
                            emptyFallback = "YouTube Music"
                        )

                        if (loadFailed) {
                            Text(
                                text = strings.songInfoPartialNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }
        },
        actions = {
            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                onClick = onDismiss,
                height = 38.dp,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) {
                Text(
                    text = strings.actionClose,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@Composable
private fun SongInfoStatTile(
    label: String,
    value: String,
    muted: Boolean,
    backgroundColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .background(backgroundColor, tileShape)
            .border(1.dp, borderColor, tileShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (muted) FontWeight.Normal else FontWeight.SemiBold,
            color = if (muted) cs.onSurfaceVariant.copy(alpha = 0.65f) else cs.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SongInfoCreditSection(
    heading: String,
    items: List<String>,
    emptyFallback: String
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = heading,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurfaceVariant
        )
        if (items.isEmpty()) {
            Text(
                text = emptyFallback,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant.copy(alpha = 0.65f)
            )
        } else {
            items.forEach { entry ->
                Text(
                    text = entry,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
            }
        }
    }
}
