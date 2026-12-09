package com.amil.treblewave.ui.navigation

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.amil.treblewave.IncomingAppAction
import com.amil.treblewave.IncomingIntentParser
import com.amil.treblewave.PendingAppIntentEvent
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.update.AppUpdateUiState
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.Track
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import com.amil.treblewave.ui.components.ArtistOptionsBottomSheet
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.CollectionOptionsBottomSheet
import com.amil.treblewave.ui.components.EditPlaylistDetailsDialog
import com.amil.treblewave.ui.components.ItemContextMenuHandler
import com.amil.treblewave.ui.components.LocalArtistDiscographyFetcher
import com.amil.treblewave.ui.components.LocalArtworkLoader
import com.amil.treblewave.ui.components.LocalEdgeToEdgePlaylistCover
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.LocalTrackActionHandler
import com.amil.treblewave.ui.components.MiniPlayerBar
import com.amil.treblewave.ui.components.NowPlayingSheet
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.components.TrackActionHandler
import com.amil.treblewave.ui.components.TrackOptionsBottomSheet
import com.amil.treblewave.ui.components.UpdateAvailableDialog
import com.amil.treblewave.ui.components.opaqueDialogTextFieldColors
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.i18n.stringsForLanguage
import com.amil.treblewave.ui.motion.LocalIsPlaying
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.LocalSharedTransitionScope
import com.amil.treblewave.ui.motion.TrebleMotion
import com.amil.treblewave.ui.motion.isSystemReducedMotionEnabled
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.screens.home.HomeScreen
import com.amil.treblewave.ui.screens.home.HomeViewModel
import com.amil.treblewave.ui.screens.library.CreatePlaylistDialog
import com.amil.treblewave.ui.screens.library.LibraryScreen
import com.amil.treblewave.ui.screens.library.LibraryViewModel
import com.amil.treblewave.ui.screens.profile.ProfileSettingsScreen
import com.amil.treblewave.ui.screens.search.SearchScreen
import com.amil.treblewave.ui.screens.search.SearchViewModel
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Total height occupied by the floating bottom navigation pill (and mini-player pill when active),
 * including system navigation bar insets, so scrollable screens can glide behind the floating pills
 * while still allowing their bottom-most items to scroll cleanly above them.
 */
val LocalFloatingBottomInset = compositionLocalOf { 0.dp }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun YtmNavHost(
    appContainer: AppContainer,
    pendingIntentEvent: PendingAppIntentEvent? = null,
    onConsumeIntentEvent: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val reducedMotion = remember(context) { isSystemReducedMotionEnabled(context) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.HOME.route

    val isPlaying by remember(appContainer.playerConnection) {
        appContainer.playerConnection.uiState.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val hasActiveMiniPlayer by remember(appContainer.playerConnection) {
        appContainer.playerConnection.uiState
            .map { it.currentTrack != null || it.errorMessage != null }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val hasCurrentTrack by remember(appContainer.playerConnection) {
        appContainer.playerConnection.uiState
            .map { it.currentTrack != null }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val downloadProgressMap by appContainer.downloadRepository.downloadProgress.collectAsStateWithLifecycle()
    val userSettings by appContainer.appPreferences.settings.collectAsStateWithLifecycle()
    val likedTracks by appContainer.musicRepository.observeLikedTracks()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val likedTrackIds = remember(likedTracks) {
        likedTracks.mapTo(HashSet()) { it.videoId }
    }
    val subscribedArtists by appContainer.musicRepository.observeSubscribedArtists()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val appStrings = remember(userSettings.appLanguage) {
        stringsForLanguage(userSettings.appLanguage)
    }
    var floatingBottomInsetPx by remember { mutableIntStateOf(0) }
    val floatingBottomInsetDp = with(density) { floatingBottomInsetPx.toDp() }
    val scope = rememberCoroutineScope()

    // Continuous 1:1 expand progress (0f = collapsed mini-player, 1f = full-screen Now Playing)
    val playerExpandProgress = remember { Animatable(0f) }
    var wasExpandedBeforeDrag by remember { mutableStateOf(false) }
    var isDraggingPlayer by remember { mutableStateOf(false) }

    // Monotonic re-tap triggers for double-tapping bottom navigation tabs
    var homeRetapTrigger by remember { mutableIntStateOf(0) }
    var searchRetapTrigger by remember { mutableIntStateOf(0) }
    var libraryRetapTrigger by remember { mutableIntStateOf(0) }
    var profileRetapTrigger by remember { mutableIntStateOf(0) }

    var trackForPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistForTrack by remember { mutableStateOf<Track?>(null) }

    // Global long-press & 3-dot context menu targets
    var contextMenuTrack by remember { mutableStateOf<Track?>(null) }
    var contextMenuCollection by remember { mutableStateOf<Pair<Playlist, List<Track>?>?>(null) }
    var contextMenuCollectionPinContext by remember { mutableStateOf<Boolean?>(null) } // null = not from Library, false = Playlists, true = Downloads
    var contextMenuArtist by remember { mutableStateOf<ArtistItem?>(null) }
    var renameCollectionTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteCollectionTarget by remember { mutableStateOf<Playlist?>(null) }
    var artistPickerTarget by remember { mutableStateOf<Pair<Track, List<String>>?>(null) }

    // Keep PlayerConnection's active track & queue liked flags 100% synced with Room DB
    LaunchedEffect(likedTrackIds) {
        appContainer.playerConnection.syncLikedTrackIds(likedTrackIds)
    }

    // Automatically check GitHub Releases for newer public versions on app startup
    val appUpdateState by appContainer.appUpdateManager.state.collectAsStateWithLifecycle()
    val showUpdateCard by appContainer.appUpdateManager.showUpdateCard.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        appContainer.appUpdateManager.checkForUpdates(manual = false)
    }

    LaunchedEffect(hasCurrentTrack) {
        if (!hasCurrentTrack && playerExpandProgress.value > 0f) {
            playerExpandProgress.snapTo(0f)
        }
    }

    fun expandNowPlaying() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        scope.launch {
            playerExpandProgress.animateTo(
                targetValue = 1f,
                animationSpec = TrebleMotion.spatialDefault(reducedMotion)
            )
        }
    }

    fun collapseNowPlaying() {
        scope.launch {
            playerExpandProgress.animateTo(
                targetValue = 0f,
                animationSpec = TrebleMotion.spatialDefault(reducedMotion)
            )
        }
    }

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.provideFactory(
            musicRepository = appContainer.musicRepository,
            downloadRepository = appContainer.downloadRepository,
            authManager = appContainer.authManager,
            playerConnection = appContainer.playerConnection,
            artworkLoader = appContainer.artworkLoader
        )
    )

    val searchViewModel: SearchViewModel = viewModel(
        factory = SearchViewModel.provideFactory(
            musicRepository = appContainer.musicRepository,
            downloadRepository = appContainer.downloadRepository,
            playerConnection = appContainer.playerConnection
        )
    )

    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.provideFactory(
            musicRepository = appContainer.musicRepository,
            downloadRepository = appContainer.downloadRepository,
            authManager = appContainer.authManager,
            playerConnection = appContainer.playerConnection,
            artworkLoader = appContainer.artworkLoader,
            appPreferences = appContainer.appPreferences
        )
    )

    val allPlaylists by libraryViewModel.allPlaylists.collectAsStateWithLifecycle()
    val savedPlaylists = remember(allPlaylists) {
        allPlaylists.filter { !it.isAlbum }
    }

    val latestRoute by androidx.compose.runtime.rememberUpdatedState(currentRoute)

    fun navigateToTab(screen: Screen) {
        if (latestRoute == screen.route) {
            // Re-tapping active tab: Home/Library/Profile scroll to top; Search opens keyboard
            when (screen) {
                Screen.HOME -> {
                    homeViewModel.clearDetailStack()
                    homeRetapTrigger++
                }
                Screen.SEARCH -> {
                    searchViewModel.clearDetailStack()
                    searchRetapTrigger++
                }
                Screen.LIBRARY -> {
                    libraryViewModel.clearDetailStack()
                    libraryRetapTrigger++
                }
                Screen.PROFILE -> {
                    profileRetapTrigger++
                }
            }
            return
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        navController.navigate(screen.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openArtistDestination(artist: ArtistItem) {
        collapseNowPlaying()
        when (latestRoute) {
            Screen.HOME.route -> homeViewModel.openArtist(artist)
            Screen.LIBRARY.route -> libraryViewModel.openArtist(artist)
            Screen.SEARCH.route -> searchViewModel.openArtist(artist)
            else -> {
                navigateToTab(Screen.SEARCH)
                searchViewModel.openArtist(artist)
            }
        }
    }

    fun openAlbumOrPlaylistDestination(playlist: Playlist) {
        collapseNowPlaying()
        when (latestRoute) {
            Screen.HOME.route -> homeViewModel.openAlbumOrPlaylist(playlist)
            Screen.LIBRARY.route -> libraryViewModel.openPlaylist(playlist)
            Screen.SEARCH.route -> searchViewModel.openAlbum(playlist)
            else -> {
                navigateToTab(Screen.SEARCH)
                searchViewModel.openAlbum(playlist)
            }
        }
    }

    fun navigateToSpecificArtist(track: Track, artistName: String) {
        collapseNowPlaying()
        val trimmed = artistName.trim()
        val parsedArtists = Track.splitArtistNames(track.cleanArtist)
        val isPrimaryArtist = parsedArtists.firstOrNull()?.equals(trimmed, ignoreCase = true) == true
        scope.launch {
            if (isPrimaryArtist && !track.artistId.isNullOrBlank()) {
                openArtistDestination(
                    ArtistItem(
                        artistId = track.artistId,
                        name = trimmed,
                        subtitle = null,
                        thumbnailUrl = track.highResThumbnailUrl
                    )
                )
                return@launch
            }
            val searchResult = appContainer.musicRepository.searchAll(
                query = trimmed,
                filter = SearchFilter.ARTISTS
            )
            val matchedArtist = searchResult.getOrNull()?.artists?.let { list ->
                list.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
                    ?: list.firstOrNull { it.name.contains(trimmed, ignoreCase = true) }
                    ?: list.firstOrNull()
            }
            if (matchedArtist != null) {
                openArtistDestination(matchedArtist)
                return@launch
            }
            if (isPrimaryArtist) {
                appContainer.musicRepository.resolveArtistForTrack(track).fold(
                    onSuccess = { openArtistDestination(it) },
                    onFailure = { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        Toast.makeText(
                            context,
                            err.localizedMessage ?: "Could not find artist $trimmed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            } else {
                Toast.makeText(
                    context,
                    "Could not find artist $trimmed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun navigateToArtistForTrack(track: Track) {
        val artists = Track.splitArtistNames(track.cleanArtist)
        if (artists.size > 1) {
            artistPickerTarget = track to artists
            return
        }
        collapseNowPlaying()
        scope.launch {
            val result = appContainer.musicRepository.resolveArtistForTrack(track)
            result.fold(
                onSuccess = { artist ->
                    openArtistDestination(artist)
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: "Could not find artist for ${track.title}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    fun navigateToAlbumForTrack(track: Track) {
        collapseNowPlaying()
        val directAlbumId = track.albumId?.takeIf { it.startsWith("MPREb_") }
        if (directAlbumId != null) {
            openAlbumOrPlaylistDestination(
                Playlist(
                    playlistId = directAlbumId,
                    title = track.cleanAlbum ?: track.title,
                    subtitle = track.cleanArtist,
                    thumbnailUrl = track.thumbnailUrl,
                    isAlbum = true,
                    isExplicit = track.isExplicit
                )
            )
            return
        }
        scope.launch {
            val result = appContainer.musicRepository.resolveAlbumForTrack(track)
            result.fold(
                onSuccess = { album ->
                    openAlbumOrPlaylistDestination(album)
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: "Could not find album for ${track.title}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    // Handle Phase 6 incoming intents: Widget Now Playing launch, Local Audio "Open With",
    // and YouTube Music / YouTube "Open With" & "Share To" links
    LaunchedEffect(pendingIntentEvent?.id) {
        val event = pendingIntentEvent ?: return@LaunchedEffect
        onConsumeIntentEvent(event.id)
        when (val action = event.action) {
            IncomingAppAction.OpenNowPlaying -> {
                if (appContainer.playerConnection.uiState.value.currentTrack != null) {
                    expandNowPlaying()
                }
            }

            is IncomingAppAction.PlayLocalAudioUri -> {
                val localTrack = IncomingIntentParser.buildLocalTrackFromUri(context, action.uri)
                appContainer.playerConnection.playTrack(localTrack, listOf(localTrack))
                expandNowPlaying()
            }

            is IncomingAppAction.PlayYouTubeTrack -> {
                Toast.makeText(context, "Opening track...", Toast.LENGTH_SHORT).show()
                appContainer.musicRepository.fetchTrackByVideoId(action.videoId).fold(
                    onSuccess = { resolvedTrack ->
                        appContainer.playerConnection.playTrack(resolvedTrack, listOf(resolvedTrack))
                        expandNowPlaying()
                    },
                    onFailure = { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        Toast.makeText(
                            context,
                            err.localizedMessage ?: "Could not open YouTube Music link",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            is IncomingAppAction.OpenCollection -> {
                openAlbumOrPlaylistDestination(
                    Playlist(
                        playlistId = action.collectionId,
                        title = if (action.isAlbum) "Album" else "Playlist",
                        subtitle = null,
                        thumbnailUrl = null,
                        isAlbum = action.isAlbum
                    )
                )
            }

            is IncomingAppAction.OpenArtist -> {
                openArtistDestination(
                    ArtistItem(
                        artistId = action.artistId,
                        name = "Artist",
                        subtitle = null,
                        thumbnailUrl = null
                    )
                )
            }
        }
    }

    val trackActionHandler = remember {
        TrackActionHandler(
            onPlayNext = { track ->
                appContainer.playerConnection.playNext(track)
                Toast.makeText(
                    context,
                    "Playing next: ${track.title}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onAddToQueue = { track ->
                appContainer.playerConnection.addToQueue(track)
                Toast.makeText(
                    context,
                    "Added to queue: ${track.title}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onAddToPlaylist = { track ->
                trackForPlaylistPicker = track
            },
            onGoToArtist = ::navigateToArtistForTrack,
            onGoToAlbum = ::navigateToAlbumForTrack,
            onStartRadio = { track ->
                appContainer.playerConnection.startRadio(track)
                Toast.makeText(
                    context,
                    "Starting radio for ${track.title}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onShareTrack = { track ->
                val shareText = "${track.title} – ${track.artist}\nhttps://music.youtube.com/watch?v=${track.videoId}"
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${track.title} – ${track.artist}")
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share song"))
            }
        )
    }

    val itemContextMenuHandler = remember {
        ItemContextMenuHandler(
            onOpenTrackMenu = { track -> contextMenuTrack = track },
            onOpenCollectionMenu = { collection, knownTracks ->
                contextMenuCollectionPinContext = null
                contextMenuCollection = collection to knownTracks
            },
            onOpenArtistMenu = { artist -> contextMenuArtist = artist },
            onOpenLibraryCollectionMenu = { collection, knownTracks, inDownloads ->
                contextMenuCollectionPinContext = inDownloads
                contextMenuCollection = collection to knownTracks
            }
        )
    }

    val tabSlideOffsetPx = with(density) { 24.dp.toPx() }.roundToInt()

    SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalArtworkLoader provides appContainer.artworkLoader,
            LocalEdgeToEdgePlaylistCover provides userSettings.edgeToEdgePlaylistCover,
            LocalArtistDiscographyFetcher provides { browseId, params, artistName ->
                appContainer.musicRepository.fetchArtistDiscography(
                    browseId = browseId,
                    params = params,
                    fallbackArtist = artistName
                ).getOrDefault(emptyList())
            },
            LocalTrackActionHandler provides trackActionHandler,
            LocalItemContextMenuHandler provides itemContextMenuHandler,
            LocalFloatingBottomInset provides floatingBottomInsetDp,
            LocalReducedMotion provides reducedMotion,
            LocalIsPlaying provides isPlaying,
            LocalSharedTransitionScope provides this,
            LocalAppStrings provides appStrings
        ) {
            // Multi-artist picker dialog when "Go to artist" is tapped on a multi-artist track
            artistPickerTarget?.let { (track, artists) ->
                val cs = MaterialTheme.colorScheme
                OpaqueModalDialog(
                    title = "Choose artist",
                    onDismissRequest = { artistPickerTarget = null },
                    content = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            artists.forEach { artistName ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            artistPickerTarget = null
                                            navigateToSpecificArtist(track, artistName)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Person,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = artistName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        TextButton(onClick = { artistPickerTarget = null }) {
                            Text(appStrings.actionCancel, color = cs.onSurfaceVariant)
                        }
                    }
                )
            }

            // Global long-press context menu for Track cards / videos
            contextMenuTrack?.let { rawTrack ->
                val liveTrack = rawTrack.copy(isLiked = rawTrack.videoId in likedTrackIds)
                val progress = downloadProgressMap[liveTrack.videoId]
                val effectiveState = progress?.state ?: liveTrack.downloadState
                TrackOptionsBottomSheet(
                    track = liveTrack,
                    effectiveDownloadState = effectiveState,
                    downloadProgress = progress,
                    onDismiss = { contextMenuTrack = null },
                    onPlayClick = {
                        contextMenuTrack = null
                        appContainer.playerConnection.playTrack(liveTrack, listOf(liveTrack))
                    },
                    onPlayNext = {
                        contextMenuTrack = null
                        trackActionHandler.onPlayNext(liveTrack)
                    },
                    onAddToQueue = {
                        contextMenuTrack = null
                        trackActionHandler.onAddToQueue(liveTrack)
                    },
                    onAddToPlaylist = {
                        contextMenuTrack = null
                        trackActionHandler.onAddToPlaylist(liveTrack)
                    },
                    onToggleLike = {
                        contextMenuTrack = null
                        scope.launch {
                            val newLiked = appContainer.musicRepository.toggleLike(liveTrack)
                            appContainer.playerConnection.updateTrackLikedState(liveTrack.videoId, newLiked)
                        }
                    },
                    onToggleDownload = {
                        contextMenuTrack = null
                        appContainer.downloadRepository.toggleDownload(liveTrack)
                    },
                    onGoToArtist = {
                        contextMenuTrack = null
                        trackActionHandler.onGoToArtist(liveTrack)
                    },
                    onGoToAlbum = {
                        contextMenuTrack = null
                        trackActionHandler.onGoToAlbum(liveTrack)
                    },
                    onStartRadio = {
                        contextMenuTrack = null
                        trackActionHandler.onStartRadio(liveTrack)
                    },
                    onShareTrack = {
                        contextMenuTrack = null
                        trackActionHandler.onShareTrack(liveTrack)
                    }
                )
            }

            // Global unified 3-dot & long-press context menu for Albums & Playlists
            contextMenuCollection?.let { (collection, knownTracks) ->
                val pinContextInDownloads = contextMenuCollectionPinContext
                val isSaved = allPlaylists.any {
                    it.playlistId == collection.playlistId ||
                        it.playlistId == "VL${collection.playlistId}" ||
                        "VL${it.playlistId}" == collection.playlistId
                }
                val isEditableUserPlaylist = !collection.isAlbum &&
                    collection.playlistId.removePrefix("VL") != "LM" &&
                    !collection.playlistId.startsWith("RD") &&
                    !collection.playlistId.startsWith("VLRD") &&
                    isSaved
                val hasDownloaded = knownTracks?.any { t ->
                    val s = downloadProgressMap[t.videoId]?.state ?: t.downloadState
                    s == DownloadState.DOWNLOADED || s == DownloadState.DOWNLOADING
                } == true
                val isCurrentlyPinned = pinContextInDownloads?.let { inDl ->
                    appContainer.appPreferences.isPlaylistPinned(collection.playlistId, inDl)
                } == true
                CollectionOptionsBottomSheet(
                    collection = collection,
                    isSaved = isSaved,
                    hasDownloadedTracks = hasDownloaded,
                    isPinned = isCurrentlyPinned,
                    onDismiss = {
                        contextMenuCollection = null
                        contextMenuCollectionPinContext = null
                    },
                    onOpen = {
                        contextMenuCollection = null
                        contextMenuCollectionPinContext = null
                        openAlbumOrPlaylistDestination(collection)
                    },
                    onPlay = {
                        contextMenuCollection = null
                        contextMenuCollectionPinContext = null
                        scope.launch {
                            val tracks = knownTracks?.takeIf { it.isNotEmpty() }
                                ?: appContainer.musicRepository.fetchAlbumPage(collection.playlistId, collection)
                                    .getOrNull()?.tracks.orEmpty()
                            tracks.firstOrNull()?.let { first ->
                                appContainer.playerConnection.playTrack(first, tracks, preserveShuffle = false)
                            }
                        }
                    },
                    onShuffle = {
                        contextMenuCollection = null
                        contextMenuCollectionPinContext = null
                        scope.launch {
                            val tracks = knownTracks?.takeIf { it.isNotEmpty() }
                                ?: appContainer.musicRepository.fetchAlbumPage(collection.playlistId, collection)
                                    .getOrNull()?.tracks.orEmpty()
                            if (tracks.isNotEmpty()) {
                                appContainer.playerConnection.playShuffled(tracks)
                            }
                        }
                    },
                    onTogglePin = if (pinContextInDownloads != null && !collection.isAlbum) {
                        {
                            contextMenuCollection = null
                            contextMenuCollectionPinContext = null
                            val pinResult = appContainer.appPreferences.togglePinPlaylist(
                                playlistId = collection.playlistId,
                                inDownloads = pinContextInDownloads
                            )
                            val msg = when (pinResult) {
                                true -> "Pinned \"${collection.title}\""
                                false -> "Unpinned \"${collection.title}\""
                                null -> "You can pin up to 5 playlists"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    } else null,
                    onDownloadAll = {
                        contextMenuCollection = null
                        contextMenuCollectionPinContext = null
                        scope.launch {
                            val tracks = knownTracks?.takeIf { it.isNotEmpty() }
                                ?: appContainer.musicRepository.fetchAlbumPage(collection.playlistId, collection)
                                    .getOrNull()?.tracks.orEmpty()
                            if (tracks.isNotEmpty()) {
                                appContainer.musicRepository.ensureCollectionCachedForOffline(collection, tracks)
                                appContainer.downloadRepository.downloadTracks(tracks)
                                Toast.makeText(context, "Downloading ${collection.title}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDeleteDownloadedCollection = if (hasDownloaded && !knownTracks.isNullOrEmpty()) {
                        {
                            contextMenuCollection = null
                            contextMenuCollectionPinContext = null
                            appContainer.musicRepository.unmarkCollectionDownloaded(collection.playlistId)
                            appContainer.downloadRepository.deleteDownloadsForTracks(knownTracks)
                            Toast.makeText(context, "Deleted downloaded songs", Toast.LENGTH_SHORT).show()
                        }
                    } else null,
                    onToggleSave = if (collection.isAlbum) {
                        {
                            contextMenuCollection = null
                            contextMenuCollectionPinContext = null
                            scope.launch {
                                appContainer.musicRepository.toggleSaveAlbum(collection)
                            }
                        }
                    } else null,
                    onRename = if (isEditableUserPlaylist) {
                        {
                            contextMenuCollection = null
                            contextMenuCollectionPinContext = null
                            renameCollectionTarget = collection
                        }
                    } else null,
                    onShare = {
                        contextMenuCollection = null
                        contextMenuCollectionPinContext = null
                        val cleanId = collection.playlistId.removePrefix("VL")
                        val shareUrl = if (collection.isAlbum && cleanId.startsWith("MPREb_")) {
                            "https://music.youtube.com/browse/$cleanId"
                        } else {
                            "https://music.youtube.com/playlist?list=$cleanId"
                        }
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, collection.title)
                            putExtra(Intent.EXTRA_TEXT, "${collection.title}\n$shareUrl")
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share"))
                    },
                    onDeletePlaylist = if (isEditableUserPlaylist) {
                        {
                            contextMenuCollection = null
                            contextMenuCollectionPinContext = null
                            deleteCollectionTarget = collection
                        }
                    } else null
                )
            }

            renameCollectionTarget?.let { target ->
                EditPlaylistDetailsDialog(
                    playlistId = target.playlistId,
                    initialTitle = target.title,
                    initialDescription = target.subtitle,
                    initialCoverUrl = target.thumbnailUrl,
                    onDismiss = { renameCollectionTarget = null },
                    onSave = { newTitle, newDesc, customCoverUri ->
                        renameCollectionTarget = null
                        scope.launch {
                            appContainer.musicRepository.editPlaylistDetails(
                                playlist = target,
                                newTitle = newTitle,
                                newDescription = newDesc,
                                customCoverUri = customCoverUri
                            )
                        }
                    }
                )
            }

            deleteCollectionTarget?.let { target ->
                OpaqueModalDialog(
                    title = "${appStrings.actionDelete}?",
                    onDismissRequest = { deleteCollectionTarget = null },
                    content = {
                        Text(
                            text = "\"${target.title}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    actions = {
                        TextButton(onClick = { deleteCollectionTarget = null }) {
                            Text(appStrings.actionCancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(
                            onClick = {
                                deleteCollectionTarget = null
                                scope.launch {
                                    appContainer.musicRepository.deletePlaylist(target)
                                }
                            }
                        ) {
                            Text(
                                appStrings.actionDelete,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                )
            }

            // Global long-press context menu for Artists
            contextMenuArtist?.let { artist ->
                val isSubscribed = subscribedArtists.any {
                    it.artistId.removePrefix("MPLA") == artist.artistId.removePrefix("MPLA")
                }
                ArtistOptionsBottomSheet(
                    artist = artist,
                    isSubscribed = isSubscribed,
                    onDismiss = { contextMenuArtist = null },
                    onOpen = {
                        contextMenuArtist = null
                        openArtistDestination(artist)
                    },
                    onToggleSubscribe = {
                        contextMenuArtist = null
                        scope.launch {
                            appContainer.musicRepository.toggleArtistSubscription(artist)
                        }
                    },
                    onShare = {
                        contextMenuArtist = null
                        val cleanId = artist.artistId.removePrefix("MPLA")
                        val shareUrl = "https://music.youtube.com/channel/$cleanId"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, artist.name)
                            putExtra(Intent.EXTRA_TEXT, "${artist.name}\n$shareUrl")
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share artist"))
                    }
                )
            }

            val pendingTrackForCreatePlaylist = showCreatePlaylistForTrack
            if (pendingTrackForCreatePlaylist != null) {
                CreatePlaylistDialog(
                    onDismiss = { showCreatePlaylistForTrack = null },
                    onCreate = { title, description ->
                        showCreatePlaylistForTrack = null
                        scope.launch {
                            val createResult = appContainer.musicRepository.createPlaylist(title, description)
                            createResult.fold(
                                onSuccess = { createdPlaylist ->
                                    appContainer.musicRepository.addTrackToLocalPlaylist(
                                        playlist = createdPlaylist,
                                        track = pendingTrackForCreatePlaylist
                                    )
                                    Toast.makeText(
                                        context,
                                        "Created \"${createdPlaylist.title}\" and added \"${pendingTrackForCreatePlaylist.title}\"",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(
                                        context,
                                        err.localizedMessage ?: "Failed to create playlist",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    }
                )
            }

            val pendingTrackForPlaylist = trackForPlaylistPicker
            if (pendingTrackForPlaylist != null) {
                AddToPlaylistBottomSheet(
                    track = pendingTrackForPlaylist,
                    playlists = savedPlaylists,
                    onDismiss = { trackForPlaylistPicker = null },
                    onCreateNewPlaylist = {
                        trackForPlaylistPicker = null
                        showCreatePlaylistForTrack = pendingTrackForPlaylist
                    },
                    onSelectPlaylist = { playlist ->
                        trackForPlaylistPicker = null
                        scope.launch {
                            val result = runCatching {
                                appContainer.musicRepository.addTrackToLocalPlaylist(
                                    playlist = playlist,
                                    track = pendingTrackForPlaylist
                                )
                            }
                            result.fold(
                                onSuccess = {
                                    Toast.makeText(
                                        context,
                                        "Added \"${pendingTrackForPlaylist.title}\" to ${playlist.title}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onFailure = { err: Throwable ->
                                    Toast.makeText(
                                        context,
                                        err.localizedMessage ?: "Failed to add song to playlist",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    }
                )
            }

            val availableUpdate = appUpdateState as? AppUpdateUiState.UpdateAvailable
            if (showUpdateCard && availableUpdate != null) {
                UpdateAvailableDialog(
                    state = availableUpdate,
                    onDownloadClick = {
                        scope.launch {
                            appContainer.appUpdateManager.downloadAndInstallUpdate(availableUpdate.release)
                        }
                    },
                    onInstallClick = { apkFile ->
                        appContainer.appUpdateManager.triggerApkInstall(apkFile)
                    },
                    onCancelDownload = {
                        appContainer.appUpdateManager.cancelDownload()
                    },
                    onDismiss = {
                        appContainer.appUpdateManager.dismissUpdateCard()
                    }
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val travelPx = (screenHeightPx - floatingBottomInsetPx.coerceAtLeast(120)).coerceAtLeast(320f)
                val bottomNavSlidePx = with(density) { 120.dp.toPx() }
                val isSheetVisible by remember {
                    derivedStateOf { playerExpandProgress.value > 0.002f }
                }

                fun onPlayerVerticalDragDelta(deltaY: Float) {
                    if (!isDraggingPlayer) {
                        isDraggingPlayer = true
                        wasExpandedBeforeDrag = playerExpandProgress.value > 0.5f
                    }
                    scope.launch {
                        val next = (playerExpandProgress.value - (deltaY / travelPx)).coerceIn(0f, 1f)
                        if (next > 0.06f && !wasExpandedBeforeDrag) {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                        }
                        playerExpandProgress.snapTo(next)
                    }
                }

                fun onPlayerVerticalDragEnd(velocityY: Float) {
                    val startedExpanded = wasExpandedBeforeDrag
                    isDraggingPlayer = false
                    scope.launch {
                        val current = playerExpandProgress.value
                        val shouldExpand = if (startedExpanded) {
                            // Dragging down from expanded: stay expanded unless pulled past 35% or flung down
                            !(velocityY > 850f && current < 0.96f) && current > 0.65f
                        } else {
                            // Dragging up from mini-player: expand only if pulled past 36% or flung up cleanly
                            (velocityY < -850f && current > 0.04f) || current >= 0.36f
                        }
                        playerExpandProgress.animateTo(
                            targetValue = if (shouldExpand) 1f else 0f,
                            animationSpec = TrebleMotion.spatialDefault(reducedMotion)
                        )
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { _ ->
                    NavHost(
                        navController = navController,
                        startDestination = Screen.HOME.route,
                        enterTransition = {
                            if (reducedMotion) {
                                fadeIn(animationSpec = tween(durationMillis = 0))
                            } else {
                                val fromIdx = Screen.entries.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = Screen.entries.indexOfFirst { it.route == targetState.destination.route }
                                val dir = if (toIdx >= fromIdx) 1 else -1
                                slideInHorizontally(
                                    initialOffsetX = { dir * tabSlideOffsetPx },
                                    animationSpec = TrebleMotion.spatialFast(false)
                                ) + fadeIn(animationSpec = tween(durationMillis = TrebleMotion.TAB_FADE_MS))
                            }
                        },
                        exitTransition = {
                            if (reducedMotion) {
                                fadeOut(animationSpec = tween(durationMillis = 0))
                            } else {
                                val fromIdx = Screen.entries.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = Screen.entries.indexOfFirst { it.route == targetState.destination.route }
                                val dir = if (toIdx >= fromIdx) 1 else -1
                                slideOutHorizontally(
                                    targetOffsetX = { -dir * tabSlideOffsetPx },
                                    animationSpec = TrebleMotion.spatialFast(false)
                                ) + fadeOut(animationSpec = tween(durationMillis = TrebleMotion.TAB_FADE_MS - 30))
                            }
                        },
                        popEnterTransition = {
                            if (reducedMotion) {
                                fadeIn(animationSpec = tween(durationMillis = 0))
                            } else {
                                val fromIdx = Screen.entries.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = Screen.entries.indexOfFirst { it.route == targetState.destination.route }
                                val dir = if (toIdx >= fromIdx) 1 else -1
                                slideInHorizontally(
                                    initialOffsetX = { dir * tabSlideOffsetPx },
                                    animationSpec = TrebleMotion.spatialFast(false)
                                ) + fadeIn(animationSpec = tween(durationMillis = TrebleMotion.TAB_FADE_MS))
                            }
                        },
                        popExitTransition = {
                            if (reducedMotion) {
                                fadeOut(animationSpec = tween(durationMillis = 0))
                            } else {
                                val fromIdx = Screen.entries.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = Screen.entries.indexOfFirst { it.route == targetState.destination.route }
                                val dir = if (toIdx >= fromIdx) 1 else -1
                                slideOutHorizontally(
                                    targetOffsetX = { -dir * tabSlideOffsetPx },
                                    animationSpec = TrebleMotion.spatialFast(false)
                                ) + fadeOut(animationSpec = tween(durationMillis = TrebleMotion.TAB_FADE_MS - 30))
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(Screen.HOME.route) {
                            HomeScreen(
                                viewModel = homeViewModel,
                                retapTrigger = homeRetapTrigger
                            )
                        }
                        composable(Screen.SEARCH.route) {
                            SearchScreen(
                                viewModel = searchViewModel,
                                retapTrigger = searchRetapTrigger
                            )
                        }
                        composable(Screen.LIBRARY.route) {
                            LibraryScreen(
                                viewModel = libraryViewModel,
                                onNavigateToAccount = { navigateToTab(Screen.PROFILE) },
                                retapTrigger = libraryRetapTrigger
                            )
                        }
                        composable(Screen.PROFILE.route) {
                            ProfileSettingsScreen(
                                appContainer = appContainer,
                                retapTrigger = profileRetapTrigger
                            )
                        }
                    }
                }

                // Floating Mini-Player + Floating Bottom Navigation Pill overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (playerExpandProgress.value < 0.05f) {
                                floatingBottomInsetPx = size.height
                            }
                        }
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasActiveMiniPlayer) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val p = playerExpandProgress.value.coerceIn(0f, 1f)
                                    alpha = (1f - p / 0.24f).coerceIn(0f, 1f)
                                    translationY = -p * travelPx * 0.14f
                                }
                        ) {
                            MiniPlayerOverlaySlot(
                                appContainer = appContainer,
                                onOpenNowPlaying = ::expandNowPlaying,
                                onCollapseNowPlaying = ::collapseNowPlaying,
                                onVerticalDragDelta = ::onPlayerVerticalDragDelta,
                                onVerticalDragEnd = ::onPlayerVerticalDragEnd
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = playerExpandProgress.value.coerceIn(0f, 1f)
                                translationY = (p / 0.36f).coerceIn(0f, 1f) * bottomNavSlidePx
                                alpha = (1f - p / 0.28f).coerceIn(0f, 1f)
                            }
                    ) {
                        FloatingPillNavigationBar(
                            currentRoute = currentRoute,
                            onNavigateToTab = ::navigateToTab
                        )
                    }
                }

                // Full-Screen Now Playing Sheet driven 1:1 continuously by playerExpandProgress (0f..1f)
                if (hasCurrentTrack && isSheetVisible) {
                    NowPlayingOverlaySlot(
                        appContainer = appContainer,
                        likedTrackIds = likedTrackIds,
                        downloadProgressMap = downloadProgressMap,
                        userSettings = userSettings,
                        travelPx = travelPx,
                        expandProgressProvider = { playerExpandProgress.value.coerceIn(0f, 1f) },
                        onDismiss = ::collapseNowPlaying,
                        onOpenArtist = ::openArtistDestination,
                        onOpenAlbumOrPlaylist = ::openAlbumOrPlaylistDestination,
                        onGoToArtist = ::navigateToArtistForTrack,
                        onGoToArtistByName = ::navigateToSpecificArtist,
                        onGoToAlbum = ::navigateToAlbumForTrack,
                        onVerticalDragDelta = ::onPlayerVerticalDragDelta,
                        onVerticalDragEnd = ::onPlayerVerticalDragEnd
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerOverlaySlot(
    appContainer: AppContainer,
    onOpenNowPlaying: () -> Unit,
    onCollapseNowPlaying: () -> Unit,
    onVerticalDragDelta: (Float) -> Unit,
    onVerticalDragEnd: (Float) -> Unit
) {
    val playerState by appContainer.playerConnection.uiState.collectAsStateWithLifecycle()
    MiniPlayerBar(
        playerState = playerState,
        onOpenNowPlaying = onOpenNowPlaying,
        onTogglePlayPause = appContainer.playerConnection::togglePlayPause,
        onSkipPrevious = appContainer.playerConnection::skipToPrevious,
        onSkipNext = appContainer.playerConnection::skipToNext,
        onStopAndDismiss = {
            onCollapseNowPlaying()
            appContainer.playerConnection.stopAndClear()
        },
        onDismissError = appContainer.playerConnection::clearError,
        onVerticalDragDelta = onVerticalDragDelta,
        onVerticalDragEnd = onVerticalDragEnd
    )
}

@Composable
private fun NowPlayingOverlaySlot(
    appContainer: AppContainer,
    likedTrackIds: Set<String>,
    downloadProgressMap: Map<String, com.amil.treblewave.data.repository.TrackDownloadProgress>,
    userSettings: com.amil.treblewave.data.preferences.UserSettings,
    travelPx: Float,
    expandProgressProvider: () -> Float,
    onDismiss: () -> Unit,
    onOpenArtist: (ArtistItem) -> Unit,
    onOpenAlbumOrPlaylist: (Playlist) -> Unit,
    onGoToArtist: (Track) -> Unit,
    onGoToArtistByName: (Track, String) -> Unit,
    onGoToAlbum: (Track) -> Unit,
    onVerticalDragDelta: (Float) -> Unit,
    onVerticalDragEnd: (Float) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playerState by appContainer.playerConnection.uiState.collectAsStateWithLifecycle()
    val preferredAudioDeviceId by appContainer.playerConnection.preferredAudioDeviceId.collectAsStateWithLifecycle()
    val currentTrack = playerState.currentTrack ?: return
    val activeVideoId = currentTrack.videoId
    val isCurrentTrackLiked = activeVideoId in likedTrackIds

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
            .graphicsLayer {
                val p = expandProgressProvider()
                translationY = (1f - p) * travelPx
                alpha = (p / 0.12f).coerceIn(0f, 1f)
            }
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
    ) {
        NowPlayingSheet(
            playerState = playerState,
            downloadProgress = downloadProgressMap[activeVideoId],
            downloadProgressMap = downloadProgressMap,
            onDismiss = onDismiss,
            onTogglePlayPause = appContainer.playerConnection::togglePlayPause,
            onSkipPrevious = appContainer.playerConnection::skipToPrevious,
            onSkipNext = appContainer.playerConnection::skipToNext,
            onSeekTo = appContainer.playerConnection::seekTo,
            onToggleShuffle = appContainer.playerConnection::toggleShuffle,
            onCycleRepeatMode = appContainer.playerConnection::cycleRepeatMode,
            onToggleAutoplay = appContainer.playerConnection::toggleAutoplay,
            onSelectQueueIndex = appContainer.playerConnection::skipToQueueIndex,
            onMoveQueueItem = appContainer.playerConnection::moveQueueItem,
            onRemoveQueueItem = appContainer.playerConnection::removeQueueItem,
            onClearQueue = appContainer.playerConnection::clearQueue,
            onStartRadio = { track ->
                appContainer.playerConnection.startRadio(track)
                Toast.makeText(
                    context,
                    "Starting radio for ${track.title}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSetSleepTimerMinutes = appContainer.playerConnection::setSleepTimerMinutes,
            onSetSleepTimerEndOfTrack = appContainer.playerConnection::setSleepTimerEndOfTrack,
            onCancelSleepTimer = appContainer.playerConnection::cancelSleepTimer,
            onFetchLyrics = { track, provider, allowFallback ->
                appContainer.musicRepository.fetchTrackLyrics(
                    track = track,
                    providerOverride = provider,
                    allowFallback = allowFallback
                )
            },
            onSelectLyricsProvider = { provider ->
                appContainer.appPreferences.setLyricsProvider(provider)
            },
            onFetchRelated = appContainer.musicRepository::fetchRelatedContent,
            onPlayTrackFromRelated = { track, queue ->
                appContainer.playerConnection.playTrack(track, queue)
            },
            onOpenArtistFromRelated = onOpenArtist,
            onOpenAlbumOrPlaylistFromRelated = onOpenAlbumOrPlaylist,
            onGoToArtist = onGoToArtist,
            onGoToArtistByName = onGoToArtistByName,
            onGoToAlbum = onGoToAlbum,
            onToggleLike = { track ->
                scope.launch {
                    val newLiked = appContainer.musicRepository.toggleLike(track)
                    appContainer.playerConnection.updateTrackLikedState(track.videoId, newLiked)
                }
            },
            onToggleDownload = { track ->
                appContainer.downloadRepository.toggleDownload(track)
            },
            isCurrentTrackLiked = isCurrentTrackLiked,
            backgroundStyle = userSettings.nowPlayingBackgroundStyle,
            lyricsProvider = userSettings.lyricsProvider,
            dynamicColorsEnabled = userSettings.dynamicNowPlayingColors,
            edgeToEdgeArtwork = userSettings.edgeToEdgeNowPlayingArt,
            preferredAudioDeviceId = preferredAudioDeviceId,
            onSelectAudioOutputDevice = appContainer.playerConnection::setPreferredAudioDevice,
            onVerticalDragDelta = onVerticalDragDelta,
            onVerticalDragEnd = onVerticalDragEnd
        )
    }
}

@Composable
private fun FloatingPillNavigationBar(
    currentRoute: String,
    onNavigateToTab: (Screen) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    val selectedIndex = Screen.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    fun localizedTabLabel(screen: Screen): String = when (screen) {
        Screen.HOME -> strings.navHome
        Screen.SEARCH -> strings.navSearch
        Screen.LIBRARY -> strings.navLibrary
        Screen.PROFILE -> strings.navProfile
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = RoundedCornerShape(34.dp),
        color = cs.surfaceContainerHigh,
        contentColor = cs.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(
            width = 0.75.dp,
            color = cs.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
        ) {
            val tabCount = Screen.entries.size.coerceAtLeast(1)
            val tabWidthDp = maxWidth / tabCount
            val tabWidthPx = with(density) { tabWidthDp.toPx() }
            val indicatorTranslationX by animateFloatAsState(
                targetValue = selectedIndex * tabWidthPx,
                animationSpec = TrebleMotion.spatialDefault(reducedMotion),
                label = "nav_pill_glide_x"
            )

            // Material 3 Expressive GPU-gliding active pill indicator (`secondaryContainer`)
            Box(
                modifier = Modifier
                    .width(tabWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = indicatorTranslationX
                    }
                    .clip(RoundedCornerShape(50))
                    .background(cs.secondaryContainer)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Screen.entries.forEach { screen ->
                    val isSelected = currentRoute == screen.route
                    val tabLabel = localizedTabLabel(screen)
                    val interactionSource = remember { MutableInteractionSource() }
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                        animationSpec = TrebleMotion.effectFast(reducedMotion),
                        label = "nav_pill_content_${screen.route}"
                    )

                    // Gentle M3 Expressive spring scale pulse when a tab becomes selected
                    val selectionPulse = remember { Animatable(1f) }
                    LaunchedEffect(isSelected) {
                        if (isSelected && !reducedMotion) {
                            selectionPulse.snapTo(0.92f)
                            selectionPulse.animateTo(
                                targetValue = 1f,
                                animationSpec = TrebleMotion.spatialExpressive(false)
                            )
                        } else {
                            selectionPulse.snapTo(1f)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressScale(
                                interactionSource = interactionSource,
                                pressedScale = 0.94f
                            )
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) { onNavigateToTab(screen) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.graphicsLayer {
                                val s = selectionPulse.value
                                scaleX = s
                                scaleY = s
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Crossfade(
                                targetState = isSelected,
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else TrebleMotion.DURATION_SHORT_3),
                                label = "nav_icon_crossfade_${screen.route}"
                            ) { active ->
                                Icon(
                                    imageVector = if (active) {
                                        screen.selectedIcon
                                    } else {
                                        screen.unselectedIcon
                                    },
                                    contentDescription = tabLabel,
                                    tint = contentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddToPlaylistBottomSheet(
    track: Track,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onSelectPlaylist: (Playlist) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.PlaylistAdd,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add to playlist",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface
                    )
                    Text(
                        text = "${track.title} • ${track.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onCreateNewPlaylist,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            HorizontalDivider(
                color = cs.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            if (playlists.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.QueueMusic,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No playlists yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap '+ New' above to create a playlist or sync your YouTube Music library.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(playlists, key = { it.playlistId }) { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlaylist(playlist) }
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                videoId = playlist.playlistId,
                                thumbnailUrl = playlist.thumbnailUrl,
                                contentDescription = playlist.title,
                                cornerRadius = 12.dp,
                                targetSizePx = 256,
                                placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                                modifier = Modifier.size(52.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = playlist.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = playlist.cleanArtistSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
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

