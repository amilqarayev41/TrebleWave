package com.amil.treblewave.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.pressScale

/**
 * Global handler for long-press / 3-dot context menus across Home, Search, Library, and Detail screens.
 */
data class ItemContextMenuHandler(
    val onOpenTrackMenu: (Track) -> Unit,
    val onOpenCollectionMenu: (Playlist, List<Track>?) -> Unit,
    val onOpenArtistMenu: (ArtistItem) -> Unit
)

val LocalItemContextMenuHandler = staticCompositionLocalOf<ItemContextMenuHandler?> { null }

/**
 * Combines subtle tactile press-scale spring animation with tap + long-press haptic context menu.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressableLongClickable(
    pressedScale: Float = 0.96f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    this
        .pressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale
        )
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick?.let { handler ->
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    handler()
                }
            }
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionOptionsBottomSheet(
    collection: Playlist,
    isSaved: Boolean,
    hasDownloadedTracks: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onDownloadAll: (() -> Unit)? = null,
    onDeleteDownloadedCollection: (() -> Unit)? = null,
    onToggleSave: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val isAlbum = collection.isAlbum &&
        !collection.playlistId.startsWith("VL") &&
        !collection.playlistId.startsWith("PL") &&
        !collection.playlistId.startsWith("LOCAL_PL_")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = com.amil.treblewave.media.ArtworkLoader.playlistCoverKey(collection.playlistId),
                    thumbnailUrl = collection.thumbnailUrl,
                    contentDescription = collection.title,
                    cornerRadius = 12.dp,
                    targetSizePx = 256,
                    placeholderIcon = if (isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = collection.cleanArtistSubtitle
                            ?: if (isAlbum) strings.labelAlbum else strings.labelPlaylist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            ContextMenuActionRow(
                icon = if (isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                label = if (isAlbum) strings.menuOpenAlbum else strings.menuOpenPlaylist,
                onClick = onOpen
            )
            if (onPlay != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.PlayArrow,
                    label = strings.actionPlay,
                    onClick = onPlay
                )
            }
            if (onShuffle != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.Shuffle,
                    label = strings.actionShuffle,
                    onClick = onShuffle
                )
            }
            if (onDownloadAll != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.Download,
                    label = if (isAlbum) strings.menuDownloadAlbum else strings.menuDownloadPlaylist,
                    onClick = onDownloadAll
                )
            }
            if (hasDownloadedTracks && onDeleteDownloadedCollection != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.Delete,
                    label = if (isAlbum) strings.menuDeleteDownloadedAlbum else strings.menuDeleteDownloadedPlaylist,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDeleteDownloadedCollection
                )
            }
            if (onToggleSave != null) {
                ContextMenuActionRow(
                    icon = if (isSaved) MaterialSymbolsRounded.BookmarkFilled else MaterialSymbolsRounded.Bookmark,
                    label = if (isSaved) strings.menuRemoveFromLibrary else strings.menuSaveToLibrary,
                    onClick = onToggleSave
                )
            }
            if (onRename != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.Edit,
                    label = strings.actionRename,
                    onClick = onRename
                )
            }
            if (onShare != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.Share,
                    label = strings.menuShare,
                    onClick = onShare
                )
            }
            if (onDeletePlaylist != null) {
                ContextMenuActionRow(
                    icon = MaterialSymbolsRounded.Delete,
                    label = strings.actionDelete,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDeletePlaylist
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistOptionsBottomSheet(
    artist: ArtistItem,
    isSubscribed: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onShare: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = null,
                    thumbnailUrl = artist.thumbnailUrl,
                    contentDescription = artist.name,
                    cornerRadius = 28.dp,
                    targetSizePx = 256,
                    placeholderIcon = MaterialSymbolsRounded.Person,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist.subtitle?.takeIf { it.isNotBlank() } ?: strings.labelArtist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Person,
                label = strings.menuGoToArtist,
                onClick = onOpen
            )
            ContextMenuActionRow(
                icon = if (isSubscribed) MaterialSymbolsRounded.Check else MaterialSymbolsRounded.PersonAdd,
                label = if (isSubscribed) strings.actionUnsubscribe else strings.actionSubscribe,
                onClick = onToggleSubscribe
            )
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Share,
                label = strings.menuShare,
                onClick = onShare
            )
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
