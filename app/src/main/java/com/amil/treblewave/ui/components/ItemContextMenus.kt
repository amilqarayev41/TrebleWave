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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
    val onOpenTrackMenu: (Track) -> Unit,
    val onOpenCollectionMenu: (Playlist, List<Track>?) -> Unit,
    val onOpenArtistMenu: (ArtistItem) -> Unit,
    val onOpenLibraryCollectionMenu: ((Playlist, List<Track>?, Boolean) -> Unit)? = null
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
    isPinned: Boolean = false,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onDownloadAll: (() -> Unit)? = null,
    onDeleteDownloadedCollection: (() -> Unit)? = null,
    onToggleSave: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    val isDark = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
    val liquidGlass = com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val isAlbum = collection.isAlbum &&
        !collection.playlistId.startsWith("VL") &&
        !collection.playlistId.startsWith("PL") &&
        !collection.playlistId.startsWith("LOCAL_PL_")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (liquidGlass) {
            com.amil.treblewave.ui.theme.LiquidGlassStyle.sheetFill(cs, isDark)
        } else {
            cs.surfaceContainerLow
        },
        contentColor = cs.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        com.amil.treblewave.ui.theme.ApplyLiquidGlassWindowBlur(
            enabled = liquidGlass,
            isDark = isDark
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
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
            if (onTogglePin != null) {
                ContextMenuActionRow(
                    icon = if (isPinned) MaterialSymbolsRounded.KeepOff else MaterialSymbolsRounded.Keep,
                    label = if (isPinned) "Unpin playlist" else "Pin playlist",
                    tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    onClick = onTogglePin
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
                    icon = MaterialSymbolsRounded.FileDownloadOff,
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
                    label = "Edit playlist",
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
    val cs = MaterialTheme.colorScheme
    val isDark = com.amil.treblewave.ui.theme.LocalIsDarkTheme.current
    val liquidGlass = com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled.current
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (liquidGlass) {
            com.amil.treblewave.ui.theme.LiquidGlassStyle.sheetFill(cs, isDark)
        } else {
            cs.surfaceContainerLow
        },
        contentColor = cs.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        com.amil.treblewave.ui.theme.ApplyLiquidGlassWindowBlur(
            enabled = liquidGlass,
            isDark = isDark
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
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

    OpaqueModalDialog(
        title = "Edit playlist",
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
                        .clip(RoundedCornerShape(16.dp))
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
                            cornerRadius = 16.dp,
                            targetSizePx = 512,
                            placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                FilledTonalButton(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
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
                        text = "Name",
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
                                    text = "Playlist name",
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
                        text = "Description",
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
                                    text = "Add a description",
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
            TextButton(onClick = onDismiss) {
                Text(strings.actionCancel, color = cs.onSurfaceVariant)
            }
            TextButton(
                enabled = titleText.trim().isNotEmpty(),
                onClick = {
                    val trimmedTitle = titleText.trim()
                    if (trimmedTitle.isNotEmpty()) {
                        onSave(trimmedTitle, descriptionText.trim(), pickedCoverUri)
                    }
                }
            ) {
                Text(
                    strings.actionSave,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
