package com.amil.treblewave.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.i18n.AppStrings
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.AnimatedEqualizerBars
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.data.remote.AnimatedCoverFetcher
import com.amil.treblewave.data.remote.AnimatedCoverResult
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.motion.sharedArtworkElement
import com.amil.treblewave.ui.theme.BoundsHolder
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassAnchoredDropdownMenu
import com.amil.treblewave.ui.theme.LiquidGlassCircleButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassTouchObserver
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.rememberLiquidGlassTouchState
import com.amil.treblewave.ui.theme.rememberVideoBackdropRefreshTick
import com.amil.treblewave.ui.theme.standardTopCornerCircle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private val TRACK_OR_SONG_COUNT_REGEX = Regex("""\b\d+\s+(track|song)s?\b""", RegexOption.IGNORE_CASE)

enum class PlaylistTrackSortOrder(val label: String) {
    DEFAULT("Default"),
    TITLE("Title"),
    ARTIST("Artist"),
    RECENTLY_ADDED("Recently Added")
}

private fun PlaylistTrackSortOrder.localizedLabel(strings: AppStrings): String = when (this) {
    PlaylistTrackSortOrder.DEFAULT -> strings.sortDefaultOrder
    PlaylistTrackSortOrder.RECENTLY_ADDED -> strings.sortRecentlyAdded
    PlaylistTrackSortOrder.TITLE -> strings.sortTitleAsc
    PlaylistTrackSortOrder.ARTIST -> strings.sortArtistAsc
}

private fun formatPlaylistDuration(totalSeconds: Long): String? {
    if (totalSeconds <= 0L) return null
    if (totalSeconds < 60L) return "${totalSeconds}s"
    val totalMinutes = ((totalSeconds + 30L) / 60L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}

val LocalEdgeToEdgePlaylistCover = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalShowPlaylistSuggestions = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalPlaylistSuggestionsFetcher =
    androidx.compose.runtime.staticCompositionLocalOf<(suspend (tracks: List<Track>, excludeIds: Set<String>, seedOffset: Int) -> List<Track>)? > { null }
val LocalAnimatedCoverArtEnabled = androidx.compose.runtime.staticCompositionLocalOf { false }
val LocalAnimatedCoverFetcher = androidx.compose.runtime.staticCompositionLocalOf<AnimatedCoverFetcher?> { null }
val LocalArtistLogosEnabled = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalLoopingArtistVideoEnabled = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalArtistMediaFetcher = androidx.compose.runtime.staticCompositionLocalOf<com.amil.treblewave.data.remote.ArtistMediaFetcher?> { null }

class FloatingChromeScrimController {
    var color: Color? by mutableStateOf(null)
}

val LocalFloatingChromeScrimController =
    androidx.compose.runtime.staticCompositionLocalOf<FloatingChromeScrimController?> { null }

/**
 * Extracts a rich, dark-adapted background color from a playlist or album cover so the cover art
 * dissolves seamlessly into the page background while strictly preserving high contrast for text,
 * metadata, icons, and small track thumbnails.
 */
internal fun extractCollectionBackdropColor(
    bitmap: Bitmap?,
    editorialBgHex: String? = null
): Color {
    val defaultBackdrop = Color(0xFF141418)

    fun clampForDarkReadability(rgbInt: Int): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(rgbInt, hsv)
        val hue = hsv[0]
        val sat = hsv[1]
        val value = hsv[2]
        if (sat < 0.10f) {
            // Monochrome/grayscale cover -> sleek neutral deep charcoal
            hsv[1] = (sat * 0.6f).coerceIn(0f, 0.06f)
            hsv[2] = (value * 0.24f).coerceIn(0.10f, 0.17f)
            return Color(android.graphics.Color.HSVToColor(hsv))
        }
        hsv[0] = hue
        hsv[1] = (sat * 1.12f).coerceIn(0.16f, 0.66f)
        hsv[2] = (value * 0.56f).coerceIn(0.20f, 0.36f)
        var argb = android.graphics.Color.HSVToColor(hsv)
        // Guard perceptual luminance <= 0.21 so white & 72%-white text stay crisp on bright yellow/cyan hues
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
        if (lum > 0.21f) {
            hsv[2] = (hsv[2] * (0.20f / lum)).coerceAtLeast(0.14f)
            argb = android.graphics.Color.HSVToColor(hsv)
        }
        return Color(argb)
    }

    editorialBgHex?.trim()?.takeIf { it.isNotEmpty() }?.let { hex ->
        val normalizedHex = if (hex.startsWith("#")) hex else "#$hex"
        runCatching { android.graphics.Color.parseColor(normalizedHex) }.getOrNull()?.let { parsed ->
            return clampForDarkReadability(parsed)
        }
    }

    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
        return defaultBackdrop
    }

    return runCatching {
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 12).coerceAtLeast(1)
        val stepY = (h / 12).coerceAtLeast(1)
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var weightSum = 0.0
        var fallbackR = 0.0
        var fallbackG = 0.0
        var fallbackB = 0.0
        var fallbackCount = 0

        var x = stepX / 2
        while (x < w) {
            var y = stepY / 2
            while (y < h) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                fallbackR += r
                fallbackG += g
                fallbackB += b
                fallbackCount++

                val maxCh = max(r, max(g, b))
                val minCh = min(r, min(g, b))
                val chroma = maxCh - minCh
                if (maxCh in 24..244) {
                    // Weight lower portion of the cover slightly higher so the cover bottom melts seamlessly
                    val bottomBias = if (y > (h * 55) / 100) 1.55 else 1.0
                    val chromaWeight = when {
                        chroma > 60 -> 4.0
                        chroma > 28 -> 2.4
                        else -> 0.8
                    }
                    val weight = bottomBias * chromaWeight
                    rSum += r * weight
                    gSum += g * weight
                    bSum += b * weight
                    weightSum += weight
                }
                y += stepY
            }
            x += stepX
        }

        val avgR: Int
        val avgG: Int
        val avgB: Int
        if (weightSum > 0.0) {
            avgR = (rSum / weightSum).toInt().coerceIn(0, 255)
            avgG = (gSum / weightSum).toInt().coerceIn(0, 255)
            avgB = (bSum / weightSum).toInt().coerceIn(0, 255)
        } else if (fallbackCount > 0) {
            avgR = (fallbackR / fallbackCount).toInt().coerceIn(0, 255)
            avgG = (fallbackG / fallbackCount).toInt().coerceIn(0, 255)
            avgB = (fallbackB / fallbackCount).toInt().coerceIn(0, 255)
        } else {
            return@runCatching defaultBackdrop
        }

        val avgRgb = (0xFF shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
        clampForDarkReadability(avgRgb)
    }.getOrDefault(defaultBackdrop)
}

@OptIn(ExperimentalMaterial3Api::class)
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
    onDeleteDownloadedCollection: ((List<Track>) -> Unit)? = null,
    onShuffleAll: ((List<Track>) -> Unit)? = null,
    onArtistClick: ((ArtistItem) -> Unit)? = null,
    onAlbumClick: ((Playlist) -> Unit)? = null,
    isSaved: Boolean = false,
    onToggleSaveAlbum: (() -> Unit)? = null,
    onRenamePlaylist: ((String) -> Unit)? = null,
    onEditPlaylist: ((newTitle: String, newDescription: String, customCoverUri: Uri?) -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((Track) -> Unit)? = null,
    ownerDisplayName: String? = null,
    hideSuggestions: Boolean = false,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onSearchSongsToAdd: (suspend (String) -> List<Track>)? = null,
    suggestedSongsToAdd: List<Track> = emptyList(),
    edgeToEdgeCover: Boolean = LocalEdgeToEdgePlaylistCover.current,
    sharedArtworkKey: String? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    initialScrollIndex: Int = 0,
    initialScrollOffset: Int = 0,
    onScrollPositionChanged: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun dismissSearchKeyboardAndFocus() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded) {
        dismissSearchKeyboardAndFocus()
        onBack()
    }

    val albumIdRaw = albumPage?.albumId.orEmpty()
    val isPlaylist = albumPage?.isPlaylist == true ||
        albumIdRaw.startsWith("VL") ||
        albumIdRaw.startsWith("PL") ||
        albumIdRaw.startsWith("MPSP") ||
        albumIdRaw.startsWith("RDCLAK5uy_") ||
        albumIdRaw.startsWith("RDTMAK5uy_") ||
        albumIdRaw.startsWith("RDEM") ||
        albumIdRaw.startsWith("LOCAL_PL_")
    val appPrefs = remember(context) {
        (context.applicationContext as? com.amil.treblewave.YtmApplication)?.container?.appPreferences
    }
    var inPlaylistSearchQuery by remember(albumPage?.albumId) { mutableStateOf("") }
    var isInlineSearchOpen by remember(albumPage?.albumId) { mutableStateOf(false) }
    var sortOrder by remember(albumPage?.albumId, isPlaylist, appPrefs) {
        val savedName = if (isPlaylist && albumIdRaw.isNotBlank()) {
            appPrefs?.getPlaylistTrackSortOrderName(albumIdRaw)
        } else {
            null
        }
        val initial = PlaylistTrackSortOrder.entries.firstOrNull { it.name == savedName }
            ?: PlaylistTrackSortOrder.DEFAULT
        mutableStateOf(initial)
    }
    var isSortAscending by remember(albumPage?.albumId, isPlaylist, appPrefs) {
        val defaultAsc = sortOrder != PlaylistTrackSortOrder.RECENTLY_ADDED
        val initial = if (isPlaylist && albumIdRaw.isNotBlank()) {
            appPrefs?.isPlaylistTrackSortAscending(albumIdRaw, defaultAsc) ?: defaultAsc
        } else {
            defaultAsc
        }
        mutableStateOf(initial)
    }
    fun persistPlaylistSort(order: PlaylistTrackSortOrder, ascending: Boolean) {
        if (isPlaylist && albumIdRaw.isNotBlank()) {
            appPrefs?.setPlaylistTrackSort(albumIdRaw, order.name, ascending)
        }
    }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteDownloadsConfirmDialog by remember { mutableStateOf(false) }
    var showAddSongSheet by remember { mutableStateOf(false) }
    val canEditPlaylist = isPlaylist && (onEditPlaylist != null || onRenamePlaylist != null)

    if (showAddSongSheet && onAddTrackToPlaylist != null) {
        AddSongToPlaylistBottomSheet(
            existingTrackIds = remember(albumPage?.tracks) {
                albumPage?.tracks?.mapTo(hashSetOf()) { it.videoId }.orEmpty()
            },
            suggestedSongs = suggestedSongsToAdd,
            onSearchSongs = onSearchSongsToAdd,
            onAddTrack = onAddTrackToPlaylist,
            onDismiss = { showAddSongSheet = false }
        )
    }

    if (showRenameDialog && canEditPlaylist) {
        EditPlaylistDetailsDialog(
            playlistId = albumPage?.albumId.orEmpty(),
            initialTitle = albumPage?.title.orEmpty(),
            initialDescription = albumPage?.description,
            initialCoverUrl = albumPage?.thumbnailUrl,
            onDismiss = { showRenameDialog = false },
            onSave = { newTitle, newDesc, customCoverUri ->
                if (onEditPlaylist != null) {
                    onEditPlaylist(newTitle, newDesc, customCoverUri)
                } else {
                    onRenamePlaylist?.invoke(newTitle)
                }
                showRenameDialog = false
            }
        )
    }

    if (showDeleteConfirmDialog && onDeletePlaylist != null) {
        OpaqueModalDialog(
            title = "${strings.actionDelete}?",
            onDismissRequest = { showDeleteConfirmDialog = false },
            content = {
                Text(
                    text = "\"${albumPage?.title.orEmpty()}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                LiquidGlassActionPillButton(
                    onClick = { showDeleteConfirmDialog = false },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(strings.actionCancel, style = MaterialTheme.typography.labelLarge)
                }
                LiquidGlassActionPillButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeletePlaylist()
                    },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    contentColor = cs.error
                ) {
                    Text(strings.actionDelete, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showDeleteDownloadsConfirmDialog && onDeleteDownloadedCollection != null) {
        val collectionTracks = albumPage?.tracks.orEmpty()
        OpaqueModalDialog(
            title = if (isPlaylist) strings.menuDeleteDownloadedPlaylist else strings.menuDeleteDownloadedAlbum,
            onDismissRequest = { showDeleteDownloadsConfirmDialog = false },
            content = {
                Text(
                    text = if (isPlaylist) {
                        "\"${albumPage?.title.orEmpty()}\" (${collectionTracks.size} ${strings.labelTracksUnit})"
                    } else {
                        "\"${albumPage?.title.orEmpty()}\" (${collectionTracks.size} ${strings.labelSongsUnit})"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                LiquidGlassActionPillButton(
                    onClick = { showDeleteDownloadsConfirmDialog = false },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(strings.actionCancel, style = MaterialTheme.typography.labelLarge)
                }
                LiquidGlassActionPillButton(
                    onClick = {
                        showDeleteDownloadsConfirmDialog = false
                        onDeleteDownloadedCollection(collectionTracks)
                    },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    contentColor = cs.error
                ) {
                    Text(strings.actionDelete, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    val shareStoryHandler = LocalShareStoryHandler.current

    fun shareCurrentCollection() {
        val page = albumPage ?: return
        if (!isPlaylist && shareStoryHandler != null) {
            val metaParts = buildList {
                page.yearOrSubtitle?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                if (page.tracks.isNotEmpty()) {
                    val unit = if (page.tracks.size == 1) strings.labelSongSingular else strings.labelSongsUnit
                    add("${page.tracks.size} $unit")
                }
            }
            shareStoryHandler.onShareAlbum(
                AlbumSharePayload(
                    albumId = page.albumId,
                    title = page.title,
                    artistName = page.artistName,
                    metadataLine = metaParts.joinToString(" • ").ifBlank { null },
                    thumbnailUrl = page.highResThumbnailUrl ?: page.tracks.firstOrNull()?.thumbnailUrl
                )
            )
            return
        }
        val rawId = page.albumId.removePrefix("VL")
        val shareText = when {
            !isPlaylist && rawId.isNotBlank() -> {
                val artistSuffix = page.artistName.takeIf { it.isNotBlank() }?.let { " – $it" }.orEmpty()
                "${page.title}$artistSuffix\nhttps://music.youtube.com/browse/$rawId"
            }
            rawId.isNotBlank() && !rawId.startsWith("LOCAL_PL_") -> {
                "${page.title}\nhttps://music.youtube.com/playlist?list=$rawId"
            }
            else -> {
                "${page.title} • ${page.tracks.size} ${strings.labelTracksUnit}"
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, page.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, strings.menuShare))
        }
    }

    val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current

    val isDarkTheme = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled.current
    val pageBackdrop = rememberLiquidGlassBackdropState()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollIndex,
        initialFirstVisibleItemScrollOffset = initialScrollOffset
    )
    LaunchedEffect(listState, onScrollPositionChanged) {
        if (onScrollPositionChanged != null) {
            androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                if (!scrolling) {
                    onScrollPositionChanged(
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset
                    )
                }
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(listState, onScrollPositionChanged) {
        onDispose {
            onScrollPositionChanged?.invoke(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
    }
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 270.dp.toPx() }
    val isBarCollapsed by remember(listState, collapseThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }
    val collapsedBarAlpha by animateFloatAsState(
        targetValue = if (isBarCollapsed) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 200),
        label = "collection_top_bar_alpha"
    )
    var showOverflowMenu by remember { mutableStateOf(false) }

    val tracks = albumPage?.tracks.orEmpty()
    val totalTracksCount = tracks.size
    var downloadedTracksCount = 0
    var downloadingTracksCount = 0
    var progressSum = 0f
    for (t in tracks) {
        val prog = downloadProgressMap[t.videoId]
        val state = prog?.state ?: t.downloadState
        when (state) {
            DownloadState.DOWNLOADED -> {
                downloadedTracksCount++
                progressSum += 100f
            }
            DownloadState.DOWNLOADING -> {
                downloadingTracksCount++
                progressSum += (prog?.percentDownloaded ?: 0f).coerceIn(0f, 100f)
            }
            else -> Unit
        }
    }
    val isAllDownloaded = totalTracksCount > 0 && downloadedTracksCount == totalTracksCount
    val isPartiallyDownloaded = totalTracksCount > 0 && downloadedTracksCount in 1 until totalTracksCount
    val isBatchDownloading = downloadingTracksCount > 0
    val aggregateDownloadPercent = if (totalTracksCount > 0) {
        (progressSum / totalTracksCount.toFloat()).coerceIn(0f, 100f)
    } else {
        0f
    }

    val artworkLoader = LocalArtworkLoader.current
    val animatedCoverArtEnabled = LocalAnimatedCoverArtEnabled.current
    val animatedCoverFetcher = LocalAnimatedCoverFetcher.current
    val showPlaylistSuggestionsSetting = LocalShowPlaylistSuggestions.current
    val playlistSuggestionsFetcher = LocalPlaylistSuggestionsFetcher.current
    val isLocalFilesOnlyPlaylist = remember(albumPage?.albumId) {
        albumPage?.albumId?.startsWith(com.amil.treblewave.data.repository.MusicRepository.LOCAL_FILES_PLAYLIST_PREFIX) == true
    }
    val canShowSuggestions = isPlaylist &&
        !hideSuggestions &&
        onAddTrackToPlaylist != null &&
        showPlaylistSuggestionsSetting &&
        !isLocalFilesOnlyPlaylist &&
        playlistSuggestionsFetcher != null
    var suggestedTracks by remember(albumPage?.albumId) { mutableStateOf<List<Track>>(emptyList()) }
    var isLoadingSuggestions by remember(albumPage?.albumId) { mutableStateOf(false) }
    var isToppingUpSuggestions by remember(albumPage?.albumId) { mutableStateOf(false) }
    var suggestionsRefreshNonce by remember(albumPage?.albumId) { mutableIntStateOf(0) }
    var suggestionsTopUpNonce by remember(albumPage?.albumId) { mutableIntStateOf(0) }
    var suggestionsAddedIds by remember(albumPage?.albumId) { mutableStateOf<Set<String>>(emptySet()) }
    val currentPlaylistTrackIds = remember(tracks) { tracks.map { it.videoId }.toSet() }
    LaunchedEffect(albumPage?.albumId, canShowSuggestions, suggestionsRefreshNonce, tracks.isEmpty()) {
        val fetcher = playlistSuggestionsFetcher
        if (fetcher == null || !canShowSuggestions || albumPage == null) {
            suggestedTracks = emptyList()
            isLoadingSuggestions = false
            return@LaunchedEffect
        }
        isLoadingSuggestions = true
        val excludeIds = currentPlaylistTrackIds + suggestionsAddedIds
        val fetched = runCatching {
            fetcher(tracks, excludeIds, suggestionsRefreshNonce)
        }.getOrDefault(emptyList())
        suggestedTracks = fetched.filter { it.videoId !in currentPlaylistTrackIds && it.videoId !in suggestionsAddedIds }
        suggestionsTopUpNonce = 0
        isLoadingSuggestions = false
    }
    val visibleSuggestedTracks = remember(suggestedTracks, currentPlaylistTrackIds, suggestionsAddedIds) {
        suggestedTracks.filter { it.videoId !in currentPlaylistTrackIds && it.videoId !in suggestionsAddedIds }
    }
    val displayedSuggestedTracks = remember(visibleSuggestedTracks) {
        visibleSuggestedTracks.take(5)
    }
    // Automatically top up the suggestions buffer when user adds songs so 5 suggestions stay visible
    LaunchedEffect(visibleSuggestedTracks.size, canShowSuggestions, isLoadingSuggestions) {
        val fetcher = playlistSuggestionsFetcher
        if (fetcher == null || !canShowSuggestions || albumPage == null || isLoadingSuggestions || isToppingUpSuggestions) {
            return@LaunchedEffect
        }
        if (suggestedTracks.isNotEmpty() && visibleSuggestedTracks.size < 6 && suggestionsTopUpNonce < 6) {
            isToppingUpSuggestions = true
            val nextOffset = suggestionsRefreshNonce + suggestionsTopUpNonce + 1
            val existingIds = currentPlaylistTrackIds + suggestionsAddedIds + suggestedTracks.map { it.videoId }
            val more = runCatching {
                fetcher(tracks, existingIds, nextOffset)
            }.getOrDefault(emptyList())
                .filter { it.videoId !in existingIds }
            suggestionsTopUpNonce++
            if (more.isNotEmpty()) {
                suggestedTracks = (suggestedTracks + more).distinctBy { it.videoId }
            }
            isToppingUpSuggestions = false
        }
    }

    val resolvedCoverUrl = albumPage?.thumbnailUrl ?: tracks.firstOrNull()?.thumbnailUrl
    val playlistCoverId = remember(albumPage?.albumId) {
        albumPage?.albumId?.takeIf { it.isNotBlank() }
            ?.let { com.amil.treblewave.media.ArtworkLoader.playlistCoverKey(it) }
    }
    val hasDedicatedCover = !albumPage?.thumbnailUrl.isNullOrBlank() ||
        (playlistCoverId != null && artworkLoader?.hasLocalArtwork(playlistCoverId) == true)
    val coverVideoIdKey = if (hasDedicatedCover && playlistCoverId != null) {
        playlistCoverId
    } else {
        tracks.firstOrNull()?.videoId
    }

    // Resolve looping animated album artwork on Album pages when the Animated Cover Art toggle is enabled
    var animatedCoverResult by remember(albumPage?.albumId, isPlaylist, animatedCoverArtEnabled) {
        mutableStateOf<AnimatedCoverResult?>(null)
    }
    LaunchedEffect(
        albumPage?.albumId,
        albumPage?.title,
        albumPage?.artistName,
        tracks.firstOrNull()?.videoId,
        isPlaylist,
        animatedCoverArtEnabled,
        animatedCoverFetcher
    ) {
        if (isPlaylist || !animatedCoverArtEnabled || animatedCoverFetcher == null || albumPage == null) {
            animatedCoverResult = null
            return@LaunchedEffect
        }
        val firstTrack = tracks.firstOrNull()
        val cleanArtist = albumPage.artistName
            .trim()
            .takeIf { it.isNotEmpty() && !TRACK_OR_SONG_COUNT_REGEX.matches(it) }
            ?: firstTrack?.cleanArtist.orEmpty()
        val lookupTrack = Track(
            videoId = firstTrack?.videoId ?: albumPage.albumId,
            title = firstTrack?.title ?: albumPage.title,
            artist = cleanArtist.ifBlank { albumPage.artistName },
            album = albumPage.title,
            artistId = albumPage.artistId ?: firstTrack?.artistId,
            albumId = albumPage.albumId,
            thumbnailUrl = resolvedCoverUrl
        )
        animatedCoverResult = animatedCoverFetcher.fetchAnimatedCover(
            track = lookupTrack,
            preferTall = false
        )
    }

    // Adaptive artwork-matched backdrop color so album & playlist covers blend seamlessly into the page
    var rawBackdropColor by remember(albumPage?.albumId, coverVideoIdKey, resolvedCoverUrl) {
        mutableStateOf(
            extractCollectionBackdropColor(
                bitmap = artworkLoader?.getMemoryCached(coverVideoIdKey, resolvedCoverUrl, 256),
                editorialBgHex = animatedCoverResult?.backgroundHex
            )
        )
    }
    LaunchedEffect(albumPage?.albumId, coverVideoIdKey, resolvedCoverUrl, animatedCoverResult?.backgroundHex, artworkLoader) {
        val editorialHex = animatedCoverResult?.backgroundHex
        if (!editorialHex.isNullOrBlank()) {
            rawBackdropColor = extractCollectionBackdropColor(bitmap = null, editorialBgHex = editorialHex)
            return@LaunchedEffect
        }
        val cached = artworkLoader?.getMemoryCached(coverVideoIdKey, resolvedCoverUrl, 256)
        val bitmap = cached ?: artworkLoader?.loadBitmapForTrack(coverVideoIdKey, resolvedCoverUrl, 256)
        if (bitmap != null) {
            rawBackdropColor = withContext(Dispatchers.Default) {
                extractCollectionBackdropColor(bitmap = bitmap, editorialBgHex = null)
            }
        }
    }
    val animatedBackdropColor by animateColorAsState(
        targetValue = rawBackdropColor,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 420),
        label = "collection_backdrop_color"
    )
    val pageTopColor = animatedBackdropColor
    val pageMidColor = lerp(animatedBackdropColor, Color(0xFF0A0A0C), 0.34f)
    val pageBottomColor = lerp(animatedBackdropColor, Color(0xFF060608), 0.56f)
    // Keep the top 52% solid pageTopColor so the hero cover's 100% bottom fade merges with zero seam
    val pageBackdropBrush = remember(pageTopColor, pageMidColor, pageBottomColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to pageTopColor,
                0.52f to pageTopColor,
                0.78f to pageMidColor,
                1.0f to pageBottomColor
            )
        )
    }
    val bottomScrimController = LocalFloatingChromeScrimController.current
    LaunchedEffect(bottomScrimController, pageBottomColor) {
        bottomScrimController?.color = pageBottomColor
    }
    DisposableEffect(bottomScrimController) {
        onDispose {
            bottomScrimController?.color = null
        }
    }
    val readablePageColorScheme = remember(cs, pageTopColor) {
        val readablePrimary = if (cs.primary.luminance() < 0.14f) Color.White else cs.primary
        cs.copy(
            primary = readablePrimary,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.72f),
            outlineVariant = Color.White.copy(alpha = 0.16f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackdropBrush)
    ) {
        when {
            isLoading && (albumPage == null || albumPage.tracks.isEmpty()) -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = cs.primary)
                }
            }

            errorMessage != null && (albumPage == null || albumPage.tracks.isEmpty()) -> {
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
                            LiquidGlassActionPillButton(
                                onClick = onRetry,
                                primary = true,
                                height = 40.dp,
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = strings.actionRetry,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            albumPage != null -> {
                val coverUrl = resolvedCoverUrl

                val displayedTracks = remember(tracks, inPlaylistSearchQuery, sortOrder, isSortAscending) {
                    val trimmedQuery = inPlaylistSearchQuery.trim()
                    val filtered = if (trimmedQuery.isEmpty()) {
                        tracks
                    } else {
                        tracks.filter { track ->
                            track.title.contains(trimmedQuery, ignoreCase = true) ||
                                track.artist.contains(trimmedQuery, ignoreCase = true) ||
                                (track.album?.contains(trimmedQuery, ignoreCase = true) == true)
                        }
                    }
                    when (sortOrder) {
                        PlaylistTrackSortOrder.DEFAULT -> if (isSortAscending) filtered else filtered.asReversed()
                        PlaylistTrackSortOrder.TITLE -> if (isSortAscending) {
                            filtered.sortedBy { it.title.lowercase() }
                        } else {
                            filtered.sortedByDescending { it.title.lowercase() }
                        }
                        PlaylistTrackSortOrder.ARTIST -> if (isSortAscending) {
                            filtered.sortedWith(
                                compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
                            )
                        } else {
                            filtered.sortedWith(
                                compareByDescending<Track> { it.artist.lowercase() }.thenByDescending { it.title.lowercase() }
                            )
                        }
                        PlaylistTrackSortOrder.RECENTLY_ADDED -> if (isSortAscending) filtered else filtered.asReversed()
                    }
                }

                val totalDurationSeconds = remember(tracks) {
                    tracks.sumOf { (it.durationSeconds ?: 0).toLong().coerceAtLeast(0L) }
                }
                val formattedDuration = remember(totalDurationSeconds) {
                    formatPlaylistDuration(totalDurationSeconds)
                }
                val artistId = albumPage.artistId
                val cleanArtistHeader = albumPage.artistName
                    .trim()
                    .takeIf { it.isNotEmpty() && !TRACK_OR_SONG_COUNT_REGEX.matches(it) }
                val creatorName = cleanArtistHeader
                    ?: ownerDisplayName?.trim()?.takeIf { it.isNotEmpty() }

                val metadataLine = if (isPlaylist) {
                    val trackCountLabel = if (tracks.isNotEmpty()) {
                        "${tracks.size} ${strings.labelTracksUnit}"
                    } else {
                        albumPage.yearOrSubtitle
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() && !it.equals(creatorName, ignoreCase = true) }
                    }
                    listOfNotNull(
                        creatorName,
                        trackCountLabel,
                        formattedDuration
                    ).distinct().joinToString(" • ")
                } else {
                    val primarySub = albumPage.yearOrSubtitle
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() && !it.equals(cleanArtistHeader, ignoreCase = true) }
                    val primaryHasCount = primarySub != null &&
                        TRACK_OR_SONG_COUNT_REGEX.containsMatchIn(primarySub)
                    val trackCountLabel = if (!primaryHasCount && tracks.isNotEmpty()) {
                        "${tracks.size} ${strings.labelSongsUnit}"
                    } else {
                        null
                    }
                    listOfNotNull(
                        primarySub,
                        trackCountLabel,
                        formattedDuration
                    ).distinct().joinToString(" • ")
                }

                val activeQueue = displayedTracks.ifEmpty { tracks }
                val inlineSearchFocusRequester = remember { FocusRequester() }
                var showSortMenu by remember { mutableStateOf(false) }
                val showUtilityRow = isPlaylist || tracks.size > 5

                LaunchedEffect(isInlineSearchOpen) {
                    if (isInlineSearchOpen) {
                        val searchBarClearancePx = with(density) { 156.dp.toPx() }.toInt()
                        suspend fun bringSearchBarIntoView() {
                            val heroInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
                            if (heroInfo != null) {
                                val targetOffset = (heroInfo.size - searchBarClearancePx).coerceAtLeast(0)
                                if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < targetOffset) {
                                    listState.animateScrollToItem(index = 0, scrollOffset = targetOffset)
                                }
                            } else if (listState.firstVisibleItemIndex > 0) {
                                listState.animateScrollToItem(index = 0, scrollOffset = 0)
                                delay(32L)
                                val refreshedHero = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
                                if (refreshedHero != null) {
                                    val targetOffset = (refreshedHero.size - searchBarClearancePx).coerceAtLeast(0)
                                    listState.animateScrollToItem(index = 0, scrollOffset = targetOffset)
                                }
                            }
                        }
                        bringSearchBarIntoView()
                        delay(40L)
                        runCatching { inlineSearchFocusRequester.requestFocus() }
                        keyboardController?.show()
                        delay(200L)
                        bringSearchBarIntoView()
                    }
                }

                val trackActionHandler = LocalTrackActionHandler.current
                val actionAmbientBackdrop = rememberLiquidGlassBackdropState()
                MaterialTheme(colorScheme = readablePageColorScheme) {
                Box(modifier = Modifier.fillMaxSize()) {
                if (liquidGlass) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .captureLiquidGlassBackdrop(actionAmbientBackdrop, enabled = true, snapshotKey = pageTopColor)
                            .background(pageBackdropBrush)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        lerp(pageTopColor, Color.White, 0.22f).copy(alpha = 0.28f),
                                        Color.Transparent
                                    ),
                                    radius = 900f
                                )
                            )
                    )
                }
                val isAlbumVideoPlaying = !isPlaylist && animatedCoverArtEnabled && animatedCoverResult != null && !isNowPlayingExpanded
                val albumVideoRefreshTick = rememberVideoBackdropRefreshTick(
                    isVideoActivelyPlaying = isAlbumVideoPlaying && liquidGlass,
                    fps = 30
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .captureLiquidGlassBackdrop(
                            state = pageBackdrop,
                            enabled = liquidGlass || progressiveBlurTopBar,
                            drawLiveContent = isAlbumVideoPlaying,
                            refreshTick = albumVideoRefreshTick
                        )
                        .background(pageBackdropBrush),
                    contentPadding = PaddingValues(bottom = floatingBottomInset + 24.dp)
                ) {
                    // 1. Hero cover art (full-screen or classic rounded square) + title + metadata + actions
                    item(key = "collection_hero_header", contentType = "collection_hero") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (edgeToEdgeCover) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clipToBounds()
                                        .background(pageTopColor)
                                ) {
                                    ArtworkImage(
                                        videoId = coverVideoIdKey,
                                        thumbnailUrl = coverUrl,
                                        contentDescription = albumPage.title,
                                        cornerRadius = 0.dp,
                                        targetSizePx = 1080,
                                        placeholderIcon = if (isPlaylist) {
                                            MaterialSymbolsRounded.QueueMusic
                                        } else {
                                            MaterialSymbolsRounded.Album
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .sharedArtworkElement(
                                                key = sharedArtworkKey,
                                                animatedVisibilityScope = animatedVisibilityScope
                                            )
                                    )

                                    if (!isPlaylist && animatedCoverArtEnabled && animatedCoverResult != null) {
                                        AnimatedCoverVideo(
                                            hlsUrl = animatedCoverResult!!.url,
                                            isPlaying = !isNowPlayingExpanded,
                                            trackKey = "album_${albumPage.albumId}",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    // Soft top status-bar scrim keeping clock, Wi-Fi, signal, battery & top buttons crisp over bright covers
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(136.dp)
                                            .align(Alignment.TopCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to Color.Black.copy(alpha = 0.68f),
                                                        0.34f to Color.Black.copy(alpha = 0.44f),
                                                        0.68f to Color.Black.copy(alpha = 0.16f),
                                                        1.0f to Color.Transparent
                                                    )
                                                )
                                            )
                                    )

                                    // Seamless multi-stop ease-out bottom dissolve to 100% pageTopColor (zero horizontal seam)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to Color.Transparent,
                                                        0.44f to Color.Transparent,
                                                        0.58f to pageTopColor.copy(alpha = 0.14f),
                                                        0.70f to pageTopColor.copy(alpha = 0.36f),
                                                        0.80f to pageTopColor.copy(alpha = 0.62f),
                                                        0.89f to pageTopColor.copy(alpha = 0.84f),
                                                        0.95f to pageTopColor.copy(alpha = 0.96f),
                                                        1.0f to pageTopColor
                                                    )
                                                )
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(top = 60.dp, start = 16.dp, end = 16.dp, bottom = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        shadowElevation = 10.dp,
                                        color = pageTopColor,
                                        modifier = Modifier.size(216.dp)
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            ArtworkImage(
                                                videoId = coverVideoIdKey,
                                                thumbnailUrl = coverUrl,
                                                contentDescription = albumPage.title,
                                                cornerRadius = 8.dp,
                                                targetSizePx = 1080,
                                                placeholderIcon = if (isPlaylist) {
                                                    MaterialSymbolsRounded.QueueMusic
                                                } else {
                                                    MaterialSymbolsRounded.Album
                                                },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .sharedArtworkElement(
                                                        key = sharedArtworkKey,
                                                        animatedVisibilityScope = animatedVisibilityScope
                                                    )
                                            )
                                            if (!isPlaylist && animatedCoverArtEnabled && animatedCoverResult != null) {
                                                AnimatedCoverVideo(
                                                    hlsUrl = animatedCoverResult!!.url,
                                                    isPlaying = !isNowPlayingExpanded,
                                                    trackKey = "album_${albumPage.albumId}",
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(8.dp))
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Horizontally centered Album/Playlist title, artist, and metadata cleanly below the cover
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = albumPage.title,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 27.sp,
                                        lineHeight = 32.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Clickable centered artist subtitle line on Album screens (supports individual taps per artist)
                                if (!isPlaylist && cleanArtistHeader != null) {
                                    val artistNavHandler = LocalArtistNavigationHandler.current
                                    val structuredArtists = albumPage.artists
                                    val artistSegments = remember(cleanArtistHeader) {
                                        Track.parseArtistSegments(cleanArtistHeader)
                                    }
                                    val distinctArtistNames = remember(cleanArtistHeader, structuredArtists) {
                                        val split = Track.splitArtistNames(cleanArtistHeader)
                                        if (split.size > 1) split
                                        else if (structuredArtists.size > 1) structuredArtists.map { it.name }
                                        else split.ifEmpty { listOf(cleanArtistHeader) }
                                    }
                                    val openTappedAlbumArtist: (String) -> Unit = { tappedName ->
                                        dismissSearchKeyboardAndFocus()
                                        val normalizedTap = tappedName.trim()
                                        val exactKnown = structuredArtists.firstOrNull {
                                            it.name.equals(normalizedTap, ignoreCase = true)
                                        } ?: structuredArtists.firstOrNull {
                                            it.name.contains(normalizedTap, ignoreCase = true) ||
                                                normalizedTap.contains(it.name, ignoreCase = true)
                                        }
                                        val isOnlyOrFirstArtist = distinctArtistNames.size <= 1 ||
                                            distinctArtistNames.firstOrNull()?.equals(normalizedTap, ignoreCase = true) == true
                                        when {
                                            exactKnown != null && exactKnown.artistId.isNotBlank() && onArtistClick != null -> {
                                                onArtistClick(exactKnown)
                                            }
                                            isOnlyOrFirstArtist && !artistId.isNullOrBlank() && onArtistClick != null -> {
                                                onArtistClick(
                                                    ArtistItem(
                                                        artistId = artistId,
                                                        name = normalizedTap
                                                    )
                                                )
                                            }
                                            artistNavHandler != null -> {
                                                artistNavHandler.onNavigateToArtistByName(
                                                    normalizedTap,
                                                    exactKnown?.artistId ?: if (isOnlyOrFirstArtist) artistId else null
                                                )
                                            }
                                            !artistId.isNullOrBlank() && onArtistClick != null -> {
                                                onArtistClick(
                                                    ArtistItem(
                                                        artistId = artistId,
                                                        name = normalizedTap
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    val canTapArtists = (onArtistClick != null && (!artistId.isNullOrBlank() || structuredArtists.isNotEmpty())) ||
                                        artistNavHandler != null

                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (distinctArtistNames.size > 1 && canTapArtists) {
                                        @OptIn(ExperimentalLayoutApi::class)
                                        FlowRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            if (artistSegments.count { it.isArtist } > 1) {
                                                artistSegments.forEach { segment ->
                                                    if (segment.isArtist) {
                                                        Text(
                                                            text = segment.text,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Color.White.copy(alpha = 0.90f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .clickable { openTappedAlbumArtist(segment.text) }
                                                                .padding(horizontal = 2.dp, vertical = 2.dp)
                                                        )
                                                    } else {
                                                        Text(
                                                            text = segment.text,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Color.White.copy(alpha = 0.78f),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            } else {
                                                structuredArtists.forEachIndexed { idx, artist ->
                                                    Text(
                                                        text = artist.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White.copy(alpha = 0.90f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable { openTappedAlbumArtist(artist.name) }
                                                            .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    )
                                                    if (idx < structuredArtists.lastIndex) {
                                                        Text(
                                                            text = if (idx == structuredArtists.lastIndex - 1) " & " else ", ",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Color.White.copy(alpha = 0.78f),
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = cleanArtistHeader,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White.copy(alpha = 0.90f),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .then(
                                                    if (canTapArtists) {
                                                        Modifier.clickable { openTappedAlbumArtist(cleanArtistHeader) }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                if (metadataLine.isNotEmpty() || (!isPlaylist && albumPage.isExplicit)) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!isPlaylist && albumPage.isExplicit) {
                                            ExplicitBadge(modifier = Modifier.padding(end = 6.dp))
                                        }
                                        if (metadataLine.isNotEmpty()) {
                                            Text(
                                                text = metadataLine,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White.copy(alpha = 0.72f),
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Action Row:
                            // - Albums:    (Shuffle)  [ Play ]  (Save)     — Download lives in 3-dot menu
                            // - Playlists: (Shuffle)  [ Play ]  (Download) — Edit, Add song, Share, Delete live in 3-dot menu
                            if (tracks.isNotEmpty() || (!isPlaylist && onToggleSaveAlbum != null)) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                                ) {
                                    if (tracks.isNotEmpty()) {
                                        LiquidGlassCircleButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                if (onShuffleAll != null) {
                                                    onShuffleAll(activeQueue)
                                                } else {
                                                    onPlayAll(activeQueue.shuffled())
                                                }
                                            },
                                            size = 48.dp,
                                            forceDarkGlass = true,
                                            backdrop = actionAmbientBackdrop,
                                            contentColor = Color.White
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Shuffle,
                                                contentDescription = strings.actionShuffle,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }

                                        val playInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                onPlayAll(activeQueue)
                                            },
                                            interactionSource = playInteraction,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = Color(0xFF0E0E10)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 30.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .widthIn(min = 148.dp)
                                                .pressScale(playInteraction)
                                        ) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.actionPlay,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    if (isPlaylist) {
                                        // Circled Liquid Glass Download button on Playlist screens (Edit & rest live in 3-dot menu)
                                        if (tracks.isNotEmpty()) {
                                            LiquidGlassCircleButton(
                                                onClick = {
                                                    dismissSearchKeyboardAndFocus()
                                                    if (isAllDownloaded && onDeleteDownloadedCollection != null) {
                                                        showDeleteDownloadsConfirmDialog = true
                                                    } else {
                                                        onDownloadAll(tracks)
                                                    }
                                                },
                                                size = 48.dp,
                                                selected = isAllDownloaded || isPartiallyDownloaded,
                                                forceDarkGlass = true,
                                                backdrop = actionAmbientBackdrop,
                                                contentColor = Color.White
                                            ) {
                                                when {
                                                    isBatchDownloading -> {
                                                        CircularProgressIndicator(
                                                            progress = { (aggregateDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                                                            modifier = Modifier.size(20.dp),
                                                            strokeWidth = 2.dp,
                                                            color = Color.White,
                                                            trackColor = Color.White.copy(alpha = 0.25f)
                                                        )
                                                    }
                                                    isAllDownloaded -> {
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.DownloadDone,
                                                            contentDescription = strings.labelOffline,
                                                            modifier = Modifier.size(21.dp)
                                                        )
                                                    }
                                                    isPartiallyDownloaded -> {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            CircularProgressIndicator(
                                                                progress = {
                                                                    (downloadedTracksCount.toFloat() / totalTracksCount.toFloat())
                                                                        .coerceIn(0.08f, 0.95f)
                                                                },
                                                                modifier = Modifier.size(28.dp),
                                                                strokeWidth = 2.dp,
                                                                color = Color.White,
                                                                trackColor = Color.White.copy(alpha = 0.25f)
                                                            )
                                                            Icon(
                                                                imageVector = MaterialSymbolsRounded.Download,
                                                                contentDescription = strings.menuDownloadPlaylist,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                    else -> {
                                                        Icon(
                                                            imageVector = MaterialSymbolsRounded.Download,
                                                            contentDescription = strings.menuDownloadPlaylist,
                                                            modifier = Modifier.size(21.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else if (onToggleSaveAlbum != null) {
                                        // Circled Liquid Glass Save-to-Library button on Album screens
                                        LiquidGlassCircleButton(
                                            onClick = {
                                                dismissSearchKeyboardAndFocus()
                                                onToggleSaveAlbum()
                                            },
                                            size = 48.dp,
                                            selected = isSaved,
                                            forceDarkGlass = true,
                                            backdrop = actionAmbientBackdrop,
                                            contentColor = Color.White
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) {
                                                    MaterialSymbolsRounded.BookmarkFilled
                                                } else {
                                                    MaterialSymbolsRounded.Bookmark
                                                },
                                                contentDescription = if (isSaved) strings.actionSaved else strings.actionSave,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Compact Sort + Inline Search Utility Row
                            if (showUtilityRow) {
                                Spacer(modifier = Modifier.height(14.dp))
                                AnimatedContent(
                                    targetState = isInlineSearchOpen,
                                    transitionSpec = {
                                        fadeIn(tween(if (reducedMotion) 0 else 160))
                                            .togetherWith(fadeOut(tween(if (reducedMotion) 0 else 120)))
                                    },
                                    label = "collection_sort_search_row"
                                ) { searchOpen ->
                                    if (searchOpen) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.11f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                                .height(44.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = MaterialSymbolsRounded.Search,
                                                    contentDescription = strings.navSearch,
                                                    tint = readablePageColorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Box(modifier = Modifier.weight(1f)) {
                                                    if (inPlaylistSearchQuery.isEmpty()) {
                                                        Text(
                                                            text = strings.findInPlaylistPlaceholder,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = readablePageColorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    BasicTextField(
                                                        value = inPlaylistSearchQuery,
                                                        onValueChange = { inPlaylistSearchQuery = it },
                                                        singleLine = true,
                                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                            color = readablePageColorScheme.onSurface
                                                        ),
                                                        cursorBrush = SolidColor(readablePageColorScheme.primary),
                                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                        keyboardActions = KeyboardActions(
                                                            onSearch = { dismissSearchKeyboardAndFocus() }
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .focusRequester(inlineSearchFocusRequester)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        inPlaylistSearchQuery = ""
                                                        isInlineSearchOpen = false
                                                        dismissSearchKeyboardAndFocus()
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Close,
                                                        contentDescription = strings.actionClose,
                                                        tint = readablePageColorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val sortAnchorHolder = remember { BoundsHolder() }
                                            Box(
                                                modifier = Modifier.onGloballyPositioned { sortAnchorHolder.value = it.boundsInWindow() }
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { showSortMenu = true }
                                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Sort,
                                                        contentDescription = sortOrder.localizedLabel(strings),
                                                        tint = readablePageColorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = sortOrder.localizedLabel(strings),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = readablePageColorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                LiquidGlassAnchoredDropdownMenu(
                                                    expanded = showSortMenu,
                                                    onDismissRequest = { showSortMenu = false },
                                                    anchorBoundsInWindow = sortAnchorHolder.value,
                                                    minWidth = 220.dp,
                                                    maxWidth = 264.dp,
                                                    maxHeight = 340.dp
                                                ) {
                                                    val sortMenuItemColor = if (isDarkTheme) Color.White else Color.Black
                                                    val sortOptions = listOf(
                                                        PlaylistTrackSortOrder.DEFAULT,
                                                        PlaylistTrackSortOrder.RECENTLY_ADDED,
                                                        PlaylistTrackSortOrder.TITLE,
                                                        PlaylistTrackSortOrder.ARTIST
                                                    )
                                                    sortOptions.forEach { option ->
                                                        val selected = sortOrder == option
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    text = option.localizedLabel(strings),
                                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                                    color = sortMenuItemColor
                                                                )
                                                            },
                                                            trailingIcon = if (selected) {
                                                                {
                                                                    Icon(
                                                                        imageVector = MaterialSymbolsRounded.Check,
                                                                        contentDescription = null,
                                                                        tint = sortMenuItemColor,
                                                                        modifier = Modifier.size(18.dp)
                                                                    )
                                                                }
                                                            } else null,
                                                            onClick = {
                                                                if (selected) {
                                                                    isSortAscending = !isSortAscending
                                                                } else {
                                                                    sortOrder = option
                                                                    isSortAscending = option != PlaylistTrackSortOrder.RECENTLY_ADDED
                                                                }
                                                                persistPlaylistSort(sortOrder, isSortAscending)
                                                                showSortMenu = false
                                                            }
                                                        )
                                                    }

                                                    HorizontalDivider(
                                                        color = sortMenuItemColor.copy(alpha = 0.14f),
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                                    )

                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        val ascBg = if (isSortAscending) {
                                                            sortMenuItemColor.copy(alpha = 0.16f)
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                        val descBg = if (!isSortAscending) {
                                                            sortMenuItemColor.copy(alpha = 0.16f)
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                        Row(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(ascBg)
                                                                .clickable {
                                                                    isSortAscending = true
                                                                    persistPlaylistSort(sortOrder, true)
                                                                    showSortMenu = false
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                                            horizontalArrangement = Arrangement.Center,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(
                                                                imageVector = MaterialSymbolsRounded.ArrowUp,
                                                                contentDescription = "Sort ascending",
                                                                tint = sortMenuItemColor.copy(alpha = if (isSortAscending) 1f else 0.65f),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = "Asc",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = if (isSortAscending) FontWeight.SemiBold else FontWeight.Normal,
                                                                color = sortMenuItemColor.copy(alpha = if (isSortAscending) 1f else 0.72f),
                                                                maxLines = 1
                                                            )
                                                        }
                                                        Row(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(descBg)
                                                                .clickable {
                                                                    isSortAscending = false
                                                                    persistPlaylistSort(sortOrder, false)
                                                                    showSortMenu = false
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                                            horizontalArrangement = Arrangement.Center,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(
                                                                imageVector = MaterialSymbolsRounded.ArrowDown,
                                                                contentDescription = "Sort descending",
                                                                tint = sortMenuItemColor.copy(alpha = if (!isSortAscending) 1f else 0.65f),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = "Desc",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = if (!isSortAscending) FontWeight.SemiBold else FontWeight.Normal,
                                                                color = sortMenuItemColor.copy(alpha = if (!isSortAscending) 1f else 0.72f),
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.weight(1f))

                                            if (tracks.isNotEmpty()) {
                                                IconButton(
                                                    onClick = { isInlineSearchOpen = true }
                                                ) {
                                                    Icon(
                                                        imageVector = MaterialSymbolsRounded.Search,
                                                        contentDescription = strings.findInPlaylistPlaceholder,
                                                        tint = readablePageColorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }

                    // 2. Working [+] Add a song row (editable user playlists only)
                    if (isPlaylist && onAddTrackToPlaylist != null && !isInlineSearchOpen && inPlaylistSearchQuery.isBlank()) {
                        item(key = "playlist_add_song_row", contentType = "add_song_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        dismissSearchKeyboardAndFocus()
                                        showAddSongSheet = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .then(
                                            if (liquidGlass) {
                                                Modifier.liquidGlassPill(
                                                    shape = RoundedCornerShape(6.dp),
                                                    fillColor = Color.White.copy(alpha = 0.14f),
                                                    isDark = true,
                                                    borderWidth = 0.9.dp,
                                                    backdrop = actionAmbientBackdrop,
                                                    cornerRadius = 6.dp,
                                                    tintColor = Color(0xFF141822)
                                                )
                                            } else {
                                                Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)), RoundedCornerShape(6.dp))
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Add,
                                        contentDescription = strings.actionAddSong,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = strings.actionAddSong,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = readablePageColorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 3. Divider-free track list with smooth swipe actions:
                    //    - Swipe Right -> Play next
                    //    - Swipe Left -> Remove from user-owned playlist (with smooth exit & gap fill),
                    //                    or Add to playlist on albums & other people's playlists
                    if (displayedTracks.isEmpty()) {
                        item(key = "empty_collection_tracks") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (inPlaylistSearchQuery.isNotBlank()) {
                                        strings.searchNoResults
                                    } else {
                                        "0 ${if (isPlaylist) strings.labelTracksUnit else strings.labelSongsUnit}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = readablePageColorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val keyedTracks = run {
                            val counts = mutableMapOf<String, Int>()
                            displayedTracks.map { track ->
                                val occ = (counts[track.videoId] ?: 0) + 1
                                counts[track.videoId] = occ
                                "collection_track_${track.videoId}_$occ" to track
                            }
                        }
                        val canSwipeRemove = isPlaylist && onRemoveTrackFromPlaylist != null
                        itemsIndexed(
                            items = keyedTracks,
                            key = { _, entry -> entry.first },
                            contentType = { _, _ -> "track_row" }
                        ) { index, entry ->
                            val track = entry.second
                            SwipeableTrackRow(
                                itemKey = entry.first,
                                onSwipeRight = trackActionHandler?.let { handler ->
                                    { handler.onPlayNext(track) }
                                },
                                onSwipeLeft = if (canSwipeRemove) {
                                    { onRemoveTrackFromPlaylist?.invoke(track) }
                                } else {
                                    trackActionHandler?.let { handler ->
                                        { handler.onAddToPlaylist(track) }
                                    }
                                },
                                swipeLeftIsRemove = canSwipeRemove,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(if (reducedMotion) 0 else 170),
                                    placementSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = 0.86f,
                                        stiffness = 380f
                                    ),
                                    fadeOutSpec = tween(if (reducedMotion) 0 else 160)
                                )
                            ) {
                                TrackListItem(
                                    track = track,
                                    trackNumber = if (isPlaylist) null else index + 1,
                                    showThumbnail = isPlaylist,
                                    isCurrentTrack = currentPlayingVideoId == track.videoId,
                                    showDivider = false,
                                    onTrackClick = { clicked ->
                                        dismissSearchKeyboardAndFocus()
                                        onTrackClick(clicked, displayedTracks)
                                    },
                                    onToggleLike = onToggleLike,
                                    onToggleDownload = onToggleDownload,
                                    onRemoveFromPlaylist = if (isPlaylist) onRemoveTrackFromPlaylist else null,
                                    downloadProgress = downloadProgressMap[track.videoId]
                                )
                            }
                        }
                    }

                    // 4. Album "Other versions" shelf (Deluxe, Clean, Explicit editions)
                    if (!isPlaylist && albumPage.otherVersions.isNotEmpty() && onAlbumClick != null) {
                        item(key = "album_other_versions_shelf") {
                            OtherVersionsCarouselSection(
                                versions = albumPage.otherVersions,
                                onAlbumClick = { edition ->
                                    dismissSearchKeyboardAndFocus()
                                    onAlbumClick(edition)
                                }
                            )
                        }
                    }

                    // 4b. Editable Playlist "Suggestions" shelf (5 similar songs at a time, instant auto-refill)
                    if (canShowSuggestions && !isInlineSearchOpen && inPlaylistSearchQuery.isBlank() &&
                        (isLoadingSuggestions || displayedSuggestedTracks.isNotEmpty())
                    ) {
                        item(key = "playlist_suggestions_header", contentType = "suggestions_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.playlistSuggestionsSectionTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = readablePageColorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        if (!isLoadingSuggestions) {
                                            suggestionsRefreshNonce++
                                        }
                                    },
                                    enabled = !isLoadingSuggestions,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    if (isLoadingSuggestions) {
                                        CircularProgressIndicator(
                                            color = readablePageColorScheme.onSurfaceVariant,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Refresh,
                                            contentDescription = strings.actionRetry,
                                            tint = readablePageColorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (isLoadingSuggestions && displayedSuggestedTracks.isEmpty()) {
                            item(key = "playlist_suggestions_loading", contentType = "suggestions_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = readablePageColorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        } else {
                            items(
                                items = displayedSuggestedTracks,
                                key = { "playlist_suggestion_${it.videoId}" },
                                contentType = { "playlist_suggestion_row" }
                            ) { suggestion ->
                                val isPlayingSuggestion = currentPlayingVideoId == suggestion.videoId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = tween(if (reducedMotion) 0 else 170),
                                            placementSpec = androidx.compose.animation.core.spring(
                                                dampingRatio = 0.86f,
                                                stiffness = 380f
                                            ),
                                            fadeOutSpec = tween(if (reducedMotion) 0 else 150)
                                        )
                                        .clickable {
                                            dismissSearchKeyboardAndFocus()
                                            onTrackClick(suggestion, displayedSuggestedTracks)
                                        }
                                        .padding(start = 16.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ArtworkImage(
                                            videoId = suggestion.videoId,
                                            thumbnailUrl = suggestion.thumbnailUrl,
                                            contentDescription = suggestion.title,
                                            cornerRadius = 4.dp,
                                            targetSizePx = 256,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        if (isPlayingSuggestion) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .background(Color.Black.copy(alpha = 0.48f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AnimatedEqualizerBars(
                                                    color = Color.White,
                                                    barWidth = 3.dp,
                                                    maxHeight = 16.dp
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = suggestion.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isPlayingSuggestion) {
                                                readablePageColorScheme.primary
                                            } else {
                                                readablePageColorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = suggestion.cleanArtist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = readablePageColorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                            .clickable {
                                                suggestionsAddedIds = suggestionsAddedIds + suggestion.videoId
                                                onAddTrackToPlaylist?.invoke(suggestion)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = MaterialSymbolsRounded.Add,
                                            contentDescription = strings.actionAddSong,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Relocated About section at the bottom of the Album / Playlist page
                    val aboutDescription = albumPage.description?.trim()?.takeIf { it.isNotEmpty() }
                    if (aboutDescription != null) {
                        item(key = "collection_about_section", contentType = "about") {
                            CollectionAboutSection(
                                keyId = albumPage.albumId,
                                description = aboutDescription,
                                showMoreLabel = strings.actionShowMore,
                                showLessLabel = strings.actionShowLess
                            )
                        }
                    }
                }
                }
                }
            }
        }

        // Floating circular Back & Overflow controls transitioning smoothly into a strong progressive blur sticky top bar
        val blurRampPx = with(density) { 140.dp.toPx() }.coerceAtLeast(1f)
        val liveTopBarBlurStrength by remember(listState, blurRampPx) {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) {
                    1f
                } else {
                    (listState.firstVisibleItemScrollOffset / blurRampPx).coerceIn(0f, 1f)
                }
            }
        }
        val effectiveBarBlurStrength = if (progressiveBlurTopBar) {
            maxOf(collapsedBarAlpha, liveTopBarBlurStrength)
        } else {
            collapsedBarAlpha
        }
        val buttonIconTint = Color.White
        com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay(
            backdrop = pageBackdrop,
            enabled = progressiveBlurTopBar,
            isDark = true,
            solidBackgroundColor = pageTopColor,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
            blurStrength = effectiveBarBlurStrength,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val backTouch = rememberLiquidGlassTouchState()
                val backScale by animateFloatAsState(
                    targetValue = if (!reducedMotion && backTouch.isPressed) 0.90f else 1f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    ),
                    label = "album_back_scale"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = backScale
                            scaleY = backScale
                        }
                        .liquidGlassTouchObserver(backTouch, enabled = liquidGlass)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark = true),
                                    isDark = true,
                                    backdrop = pageBackdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = Color(0xFF141822)
                                )
                            } else {
                                Modifier.standardTopCornerCircle(overDarkMedia = true)
                            }
                        )
                        .clickable {
                            dismissSearchKeyboardAndFocus()
                            onBack()
                        }
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = buttonIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Only top-left Back & top-right 3-dot buttons stay pinned while scrolling (title scrolls away)
                Spacer(modifier = Modifier.weight(1f))

                val moreTouch = rememberLiquidGlassTouchState()
                val moreScale by animateFloatAsState(
                    targetValue = if (!reducedMotion && moreTouch.isPressed) 0.90f else 1f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    ),
                    label = "album_more_scale"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = moreScale
                            scaleY = moreScale
                        }
                        .liquidGlassTouchObserver(moreTouch, enabled = liquidGlass)
                        .then(
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark = true),
                                    isDark = true,
                                    backdrop = pageBackdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = Color(0xFF141822)
                                )
                            } else {
                                Modifier.standardTopCornerCircle(overDarkMedia = true)
                            }
                        )
                        .clickable { showOverflowMenu = true }
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.MoreVert,
                        contentDescription = strings.actionMore,
                        tint = buttonIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Localized in-window Liquid Glass 3-dot overflow menu (monochrome White in dark, Black in light)
        val overflowItemColor = if (isDarkTheme) Color.White else Color.Black
        val trackActionHandler = LocalTrackActionHandler.current
        com.amil.treblewave.ui.theme.LiquidGlassInWindowOverflowMenu(
            expanded = showOverflowMenu,
            onDismissRequest = { showOverflowMenu = false },
            backdrop = pageBackdrop
        ) {
            if (tracks.isNotEmpty() && trackActionHandler != null) {
                val collectionLabel = albumPage?.title.orEmpty()
                    .ifBlank { if (isPlaylist) strings.labelPlaylist else strings.labelAlbum }
                DropdownMenuItem(
                    text = { Text(strings.menuPlayNext, color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.PlaylistPlay,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        trackActionHandler.onPlayNextTracks(tracks, collectionLabel)
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.menuAddToQueue, color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.QueueMusic,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        trackActionHandler.onAddTracksToQueue(tracks, collectionLabel)
                    }
                )
            }
            if (isPlaylist && onAddTrackToPlaylist != null) {
                DropdownMenuItem(
                    text = { Text(strings.actionAddSong, color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Add,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        showAddSongSheet = true
                    }
                )
            }
            if (!isPlaylist && onToggleSaveAlbum != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isSaved) strings.menuRemoveFromLibrary else strings.menuSaveToLibrary,
                            color = overflowItemColor
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isSaved) MaterialSymbolsRounded.BookmarkFilled else MaterialSymbolsRounded.Bookmark,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        onToggleSaveAlbum()
                    }
                )
            }
            val overflowArtistNavHandler = LocalArtistNavigationHandler.current
            val overflowArtistHeader = albumPage?.artistName?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            val overflowDistinctArtists = remember(overflowArtistHeader, albumPage?.artists) {
                val structured = albumPage?.artists.orEmpty()
                val split = overflowArtistHeader?.let { Track.splitArtistNames(it) }.orEmpty()
                when {
                    split.size > 1 -> split
                    structured.size > 1 -> structured.map { it.name }
                    split.isNotEmpty() -> split
                    structured.isNotEmpty() -> structured.map { it.name }
                    else -> emptyList()
                }
            }
            if (!isPlaylist &&
                (overflowDistinctArtists.isNotEmpty() || !albumPage?.artistId.isNullOrBlank()) &&
                (onArtistClick != null || overflowArtistNavHandler != null)
            ) {
                DropdownMenuItem(
                    text = { Text(strings.menuGoToArtist, color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Person,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        val knownArtists = albumPage?.artists.orEmpty()
                        if (overflowDistinctArtists.size > 1 && overflowArtistNavHandler != null) {
                            overflowArtistNavHandler.onOpenArtistPicker(
                                overflowDistinctArtists,
                                knownArtists
                            )
                        } else {
                            val aId = knownArtists.firstOrNull()?.artistId ?: albumPage?.artistId
                            val aName = overflowDistinctArtists.firstOrNull()
                                ?: overflowArtistHeader
                                ?: strings.labelArtist
                            if (!aId.isNullOrBlank() && onArtistClick != null) {
                                onArtistClick(ArtistItem(artistId = aId, name = aName))
                            } else {
                                overflowArtistNavHandler?.onNavigateToArtistByName(aName, aId)
                            }
                        }
                    }
                )
            }
            if (canEditPlaylist) {
                DropdownMenuItem(
                    text = { Text("Edit playlist", color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Edit,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        showRenameDialog = true
                    }
                )
            }
            if (tracks.isNotEmpty()) {
                if (!isAllDownloaded && !isBatchDownloading) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isPlaylist) strings.menuDownloadPlaylist else strings.menuDownloadAlbum,
                                color = overflowItemColor
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Download,
                                contentDescription = null,
                                tint = overflowItemColor,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onDownloadAll(tracks)
                        }
                    )
                } else if (isBatchDownloading) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${strings.labelDownloading.removeSuffix("...")} (${aggregateDownloadPercent.toInt()}%)",
                                color = overflowItemColor
                            )
                        },
                        leadingIcon = {
                            CircularProgressIndicator(
                                progress = { (aggregateDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = overflowItemColor,
                                trackColor = overflowItemColor.copy(alpha = 0.25f)
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            if (onDeleteDownloadedCollection != null) {
                                showDeleteDownloadsConfirmDialog = true
                            }
                        }
                    )
                }
                if ((isAllDownloaded || isPartiallyDownloaded) && onDeleteDownloadedCollection != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isPlaylist) strings.menuDeleteDownloadedPlaylist else strings.menuDeleteDownloadedAlbum,
                                color = overflowItemColor
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isAllDownloaded) {
                                    MaterialSymbolsRounded.FileDownloadOff
                                } else {
                                    MaterialSymbolsRounded.DownloadDone
                                },
                                contentDescription = null,
                                tint = overflowItemColor,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            showDeleteDownloadsConfirmDialog = true
                        }
                    )
                }
            }
            if (albumPage != null) {
                DropdownMenuItem(
                    text = { Text(strings.menuShare, color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Share,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        shareCurrentCollection()
                    }
                )
            }
            if (isPlaylist && onDeletePlaylist != null) {
                DropdownMenuItem(
                    text = { Text(strings.actionDelete, color = overflowItemColor) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Delete,
                            contentDescription = null,
                            tint = overflowItemColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showOverflowMenu = false
                        showDeleteConfirmDialog = true
                    }
                )
            }
        }
    }
}

@Composable
private fun AddSongToPlaylistBottomSheet(
    existingTrackIds: Set<String>,
    suggestedSongs: List<Track>,
    onSearchSongs: (suspend (String) -> List<Track>)?,
    onAddTrack: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var locallyAddedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val allAddedIds = remember(existingTrackIds, locallyAddedIds) { existingTrackIds + locallyAddedIds }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        if (onSearchSongs == null) {
            searchResults = suggestedSongs.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.artist.contains(trimmed, ignoreCase = true)
            }
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(350L)
        searchResults = runCatching { onSearchSongs(trimmed) }.getOrDefault(emptyList())
        isSearching = false
    }

    com.amil.treblewave.ui.theme.LiquidGlassDropdownMenuCard(
        onDismissRequest = onDismiss,
        minWidth = 288.dp,
        maxWidth = 368.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.actionAddSong,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Close,
                        contentDescription = strings.actionClose,
                        tint = cs.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = CircleShape,
                color = cs.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Search,
                        contentDescription = strings.navSearch,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = strings.searchSongsToAddPlaceholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                            cursorBrush = SolidColor(cs.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Close,
                                contentDescription = strings.actionClear,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val displayedList = remember(query, suggestedSongs, searchResults) {
                (if (query.trim().isEmpty()) suggestedSongs else searchResults).distinctBy { it.videoId }
            }

            when {
                isSearching -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = cs.primary,
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp
                        )
                    }
                }

                displayedList.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (query.trim().isNotEmpty()) {
                                strings.searchNoResults
                            } else {
                                strings.searchSongsToAddPlaceholder
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = displayedList,
                            key = { "add_song_${it.videoId}" }
                        ) { track ->
                            val isAdded = track.videoId in allAddedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isAdded) {
                                        locallyAddedIds = locallyAddedIds + track.videoId
                                        onAddTrack(track)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(
                                    videoId = track.videoId,
                                    thumbnailUrl = track.thumbnailUrl,
                                    contentDescription = track.title,
                                    cornerRadius = 5.dp,
                                    targetSizePx = 192,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isAdded) {
                                    Surface(
                                        shape = CircleShape,
                                        color = cs.secondaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Check,
                                                contentDescription = strings.labelAdded,
                                                tint = cs.onSecondaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = cs.surfaceContainerHighest,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = MaterialSymbolsRounded.Add,
                                                contentDescription = strings.actionAddSong,
                                                tint = cs.onSurface,
                                                modifier = Modifier.size(18.dp)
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
private fun CollectionAboutSection(
    keyId: String,
    description: String,
    showMoreLabel: String,
    showLessLabel: String
) {
    var isExpanded by remember(keyId, description) { mutableStateOf(false) }
    var isTruncated by remember(keyId, description) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 24.dp)
    ) {
        Text(
            text = "About",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = if (isExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layoutResult ->
                        if (!isExpanded && layoutResult.hasVisualOverflow) {
                            isTruncated = true
                        }
                    },
                    modifier = Modifier.clickable {
                        if (isTruncated || isExpanded || description.length > 160) {
                            isExpanded = !isExpanded
                        }
                    }
                )
                if (isTruncated || isExpanded || description.length > 160) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isExpanded) showLessLabel else showMoreLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier
                            .clickable { isExpanded = !isExpanded }
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OtherVersionsCarouselSection(
    versions: List<Playlist>,
    onAlbumClick: (Playlist) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = com.amil.treblewave.ui.i18n.LocalAppStrings.current.albumOtherVersions,
            style = MaterialTheme.typography.titleLarge,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = versions,
                key = { "other_ver_${it.playlistId}" }
            ) { edition ->
                Column(
                    modifier = Modifier
                        .width(140.dp)
                        .clickable { onAlbumClick(edition) }
                ) {
                    ArtworkImage(
                        videoId = null,
                        thumbnailUrl = edition.highResThumbnailUrl,
                        contentDescription = edition.title,
                        cornerRadius = 7.dp,
                        targetSizePx = 512,
                        placeholderIcon = MaterialSymbolsRounded.Album,
                        modifier = Modifier.size(140.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = edition.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val sub = edition.subtitle?.takeIf { it.isNotBlank() } ?: edition.cleanArtistSubtitle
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

