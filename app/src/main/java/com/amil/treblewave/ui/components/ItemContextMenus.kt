package com.amil.treblewave.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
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
    val onOpenTrackMenu: (Track, androidx.compose.ui.geometry.Rect?, Boolean) -> Unit,
    val onOpenCollectionMenu: (Playlist, List<Track>?, androidx.compose.ui.geometry.Rect?, Boolean) -> Unit,
    val onOpenArtistMenu: (ArtistItem, androidx.compose.ui.geometry.Rect?) -> Unit,
    val onOpenLibraryCollectionMenu: ((Playlist, List<Track>?, Boolean, androidx.compose.ui.geometry.Rect?, Boolean) -> Unit)? = null
) {
    fun openTrack(
        track: Track,
        anchorBounds: androidx.compose.ui.geometry.Rect? = null,
        fromLongPress: Boolean = true
    ) = onOpenTrackMenu(track, anchorBounds, fromLongPress)

    fun openCollection(
        collection: Playlist,
        knownTracks: List<Track>? = null,
        anchorBounds: androidx.compose.ui.geometry.Rect? = null,
        fromLongPress: Boolean = true
    ) = onOpenCollectionMenu(collection, knownTracks, anchorBounds, fromLongPress)

    fun openArtist(artist: ArtistItem, anchorBounds: androidx.compose.ui.geometry.Rect? = null) =
        onOpenArtistMenu(artist, anchorBounds)

    fun openLibraryCollection(
        collection: Playlist,
        knownTracks: List<Track>? = null,
        inDownloads: Boolean = false,
        anchorBounds: androidx.compose.ui.geometry.Rect? = null,
        fromLongPress: Boolean = true
    ) {
        val lib = onOpenLibraryCollectionMenu
        if (lib != null) {
            lib(collection, knownTracks, inDownloads, anchorBounds, fromLongPress)
        } else {
            onOpenCollectionMenu(collection, knownTracks, anchorBounds, fromLongPress)
        }
    }
}

val LocalItemContextMenuHandler = staticCompositionLocalOf<ItemContextMenuHandler?> { null }

/**
 * Top-level artist navigation & multi-artist picker handler provided by `YtmNavHost` so
 * Album headers and 3-dot menus can open individual artists by name/ID or launch the shared
 * multi-artist picker dialog from any tab without prop drilling.
 */
data class ArtistNavigationHandler(
    val onNavigateToArtistByName: (artistName: String, knownArtistId: String?) -> Unit,
    val onOpenArtistPicker: (artistNames: List<String>, knownArtists: List<ArtistItem>) -> Unit
)

val LocalArtistNavigationHandler = staticCompositionLocalOf<ArtistNavigationHandler?> { null }

/**
 * Combines subtle tactile press-scale spring animation with tap + long-press haptic context menu.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressableLongClickable(
    @Suppress("UNUSED_PARAMETER") pressedScale: Float = 0.96f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this.combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick
    )
}

@Composable
fun CollectionOptionsBottomSheet(
    collection: Playlist,
    isSaved: Boolean,
    hasDownloadedTracks: Boolean,
    isPinned: Boolean = false,
    anchorBoundsInWindow: androidx.compose.ui.geometry.Rect? = null,
    isPeekMenu: Boolean = false,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onDownloadAll: (() -> Unit)? = null,
    onDeleteDownloadedCollection: (() -> Unit)? = null,
    onToggleSave: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val isDark = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
    val dropdownItemColor = if (isDark) Color.White else Color.Black
    val isAlbum = collection.isAlbum &&
        !collection.playlistId.startsWith("VL") &&
        !collection.playlistId.startsWith("PL") &&
        !collection.playlistId.startsWith("LOCAL_PL_")

    val subtitleLine = buildList {
        add(if (isAlbum) strings.labelAlbum else strings.labelPlaylist)
        collection.cleanArtistSubtitle
            ?.takeIf {
                it.isNotBlank() &&
                    !it.equals(strings.labelAlbum, ignoreCase = true) &&
                    !it.equals(strings.labelPlaylist, ignoreCase = true)
            }
            ?.let { add(it) }
        val count = collection.trackCount
        if (count != null && count > 0) {
            add("$count ${if (isAlbum) strings.labelSongsUnit else strings.labelTracksUnit}")
        }
    }.distinct().joinToString(" • ")

    val actionItems: @Composable ColumnScope.() -> Unit = {
        if (onPlay != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.PlayArrow,
                label = strings.actionPlay,
                tint = dropdownItemColor,
                onClick = onPlay
            )
        }
        if (onShuffle != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Shuffle,
                label = strings.actionShuffle,
                tint = dropdownItemColor,
                onClick = onShuffle
            )
        }
        if (onPlayNext != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.PlaylistPlay,
                label = strings.menuPlayNext,
                tint = dropdownItemColor,
                onClick = onPlayNext
            )
        }
        if (onAddToQueue != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.QueueMusic,
                label = strings.menuAddToQueue,
                tint = dropdownItemColor,
                onClick = onAddToQueue
            )
        }
        if (onDownloadAll != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Download,
                label = if (isAlbum) strings.menuDownloadAlbum else strings.menuDownloadPlaylist,
                tint = dropdownItemColor,
                onClick = onDownloadAll
            )
        }
        ContextMenuActionRow(
            icon = if (isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
            label = if (isAlbum) strings.menuOpenAlbum else strings.menuOpenPlaylist,
            tint = dropdownItemColor,
            onClick = onOpen
        )
        if (onShare != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Share,
                label = strings.menuShare,
                tint = dropdownItemColor,
                onClick = onShare
            )
        }
        if (onTogglePin != null) {
            ContextMenuActionRow(
                icon = if (isPinned) MaterialSymbolsRounded.KeepOff else MaterialSymbolsRounded.Keep,
                label = if (isPinned) "Unpin playlist" else "Pin playlist",
                tint = dropdownItemColor,
                onClick = onTogglePin
            )
        }
        if (hasDownloadedTracks && onDeleteDownloadedCollection != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.FileDownloadOff,
                label = if (isAlbum) strings.menuDeleteDownloadedAlbum else strings.menuDeleteDownloadedPlaylist,
                tint = dropdownItemColor,
                onClick = onDeleteDownloadedCollection
            )
        }
        if (onToggleSave != null) {
            ContextMenuActionRow(
                icon = if (isSaved) MaterialSymbolsRounded.BookmarkFilled else MaterialSymbolsRounded.Bookmark,
                label = if (isSaved) strings.menuRemoveFromLibrary else strings.menuSaveToLibrary,
                tint = dropdownItemColor,
                onClick = onToggleSave
            )
        }
        if (onRename != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Edit,
                label = strings.actionEditPlaylist,
                tint = dropdownItemColor,
                onClick = onRename
            )
        }
        if (onDeletePlaylist != null) {
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Delete,
                label = strings.actionDelete,
                tint = dropdownItemColor,
                onClick = onDeletePlaylist
            )
        }
    }

    if (isPeekMenu) {
        com.amil.treblewave.ui.theme.LiquidGlassPeekContextMenu(
            onDismissRequest = onDismiss,
            anchorBoundsInWindow = anchorBoundsInWindow,
            minWidth = 252.dp,
            maxWidth = 304.dp,
            peekHeader = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpen)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        videoId = com.amil.treblewave.media.ArtworkLoader.playlistCoverKey(collection.playlistId),
                        thumbnailUrl = collection.thumbnailUrl,
                        contentDescription = collection.title,
                        cornerRadius = 6.dp,
                        targetSizePx = 256,
                        placeholderIcon = if (isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                        modifier = Modifier.size(58.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = collection.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = dropdownItemColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            content = actionItems
        )
        return
    }

    com.amil.treblewave.ui.theme.LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismiss,
        anchorBoundsInWindow = anchorBoundsInWindow,
        minWidth = 248.dp,
        maxWidth = 304.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = com.amil.treblewave.media.ArtworkLoader.playlistCoverKey(collection.playlistId),
                    thumbnailUrl = collection.thumbnailUrl,
                    contentDescription = collection.title,
                    cornerRadius = 5.dp,
                    targetSizePx = 192,
                    placeholderIcon = if (isAlbum) MaterialSymbolsRounded.Album else MaterialSymbolsRounded.QueueMusic,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = dropdownItemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = collection.cleanArtistSubtitle
                            ?: if (isAlbum) strings.labelAlbum else strings.labelPlaylist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 4.dp)
            )

            actionItems()
        }
    }
}

@Composable
fun ArtistOptionsBottomSheet(
    artist: ArtistItem,
    isSubscribed: Boolean,
    anchorBoundsInWindow: androidx.compose.ui.geometry.Rect? = null,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onShare: () -> Unit
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val isDark = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
    val dropdownItemColor = if (isDark) Color.White else Color.Black
    com.amil.treblewave.ui.theme.LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismiss,
        anchorBoundsInWindow = anchorBoundsInWindow,
        minWidth = 248.dp,
        maxWidth = 304.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = null,
                    thumbnailUrl = artist.thumbnailUrl,
                    contentDescription = artist.name,
                    cornerRadius = 22.dp,
                    targetSizePx = 192,
                    placeholderIcon = MaterialSymbolsRounded.Person,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = dropdownItemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist.subtitle?.takeIf { it.isNotBlank() } ?: strings.labelArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 4.dp)
            )

            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Person,
                label = strings.menuGoToArtist,
                tint = dropdownItemColor,
                onClick = onOpen
            )
            ContextMenuActionRow(
                icon = if (isSubscribed) MaterialSymbolsRounded.PersonAddFilled else MaterialSymbolsRounded.PersonAdd,
                label = if (isSubscribed) strings.actionUnsubscribe else strings.actionSubscribe,
                tint = dropdownItemColor,
                onClick = onToggleSubscribe
            )
            ContextMenuActionRow(
                icon = MaterialSymbolsRounded.Share,
                label = strings.menuShare,
                tint = dropdownItemColor,
                onClick = onShare
            )
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = if (com.amil.treblewave.ui.theme.LocalIsDarkTheme.current) Color.White else Color.Black,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        },
        onClick = onClick
    )
}

/**
 * Shared dialog allowing users to edit a playlist's name, description, and custom cover image.
 */
@Composable
fun EditPlaylistDetailsDialog(
    playlistId: String,
    initialTitle: String,
    initialDescription: String?,
    initialCoverUrl: String?,
    onDismiss: () -> Unit,
    onSave: (newTitle: String, newDescription: String, customCoverUri: Uri?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val context = LocalContext.current

    var titleText by remember(playlistId, initialTitle) { mutableStateOf(initialTitle) }
    var descriptionText by remember(playlistId, initialDescription) {
        mutableStateOf(initialDescription.orEmpty())
    }
    var pickedCoverUri by remember(playlistId) { mutableStateOf<Uri?>(null) }
    var pickedCoverBitmap by remember(playlistId) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(pickedCoverUri) {
        val uri = pickedCoverUri
        if (uri == null) {
            pickedCoverBitmap = null
        } else {
            pickedCoverBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedCoverUri = uri
        }
    }

    val editStrings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    OpaqueModalDialog(
        title = editStrings.actionEditPlaylist,
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(cs.surfaceContainerHigh)
                        .clickable { imagePickerLauncher.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    val previewBmp = pickedCoverBitmap
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp,
                            contentDescription = "Selected playlist cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        ArtworkImage(
                            videoId = com.amil.treblewave.media.ArtworkLoader.playlistCoverKey(playlistId),
                            thumbnailUrl = initialCoverUrl,
                            contentDescription = initialTitle,
                            cornerRadius = 8.dp,
                            targetSizePx = 512,
                            placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    height = 36.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    contentColor = cs.onSurface
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (pickedCoverUri != null) "Cover selected" else "Change cover",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                val isDarkDialog = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
                val liquidGlassDialog = com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled.current
                val fieldBg = if (liquidGlassDialog) {
                    if (isDarkDialog) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                } else {
                    cs.surfaceContainerLowest
                }
                val fieldBorderColor = if (liquidGlassDialog) {
                    if (isDarkDialog) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f)
                } else {
                    cs.outlineVariant
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = editStrings.labelName,
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = fieldBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, fieldBorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            if (titleText.isEmpty()) {
                                Text(
                                    text = editStrings.labelPlaylistNamePlaceholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = cs.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = titleText,
                                onValueChange = { titleText = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(cs.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = editStrings.labelDescription,
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = fieldBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, fieldBorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            if (descriptionText.isEmpty()) {
                                Text(
                                    text = editStrings.labelAddDescriptionPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = descriptionText,
                                onValueChange = { descriptionText = it },
                                minLines = 2,
                                maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(cs.primary),
                                modifier = Modifier.fillMaxWidth()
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
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) {
                Text(strings.actionCancel, style = MaterialTheme.typography.labelLarge)
            }
            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                enabled = titleText.trim().isNotEmpty(),
                primary = true,
                onClick = {
                    val trimmedTitle = titleText.trim()
                    if (trimmedTitle.isNotEmpty()) {
                        onSave(trimmedTitle, descriptionText.trim(), pickedCoverUri)
                    }
                },
                height = 38.dp,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) {
                Text(
                    strings.actionSave,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
