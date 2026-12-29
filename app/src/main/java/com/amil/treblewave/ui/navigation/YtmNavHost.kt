package com.amil.treblewave.ui.navigation

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import com.amil.treblewave.data.repository.ListeningStatsSummary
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
import com.amil.treblewave.ui.components.FloatingChromeScrimController
import com.amil.treblewave.ui.components.ItemContextMenuHandler
import com.amil.treblewave.ui.components.LocalAnimatedCoverArtEnabled
import com.amil.treblewave.ui.components.AlbumSharePayload
import com.amil.treblewave.ui.components.AlbumSharePreviewOverlay
import com.amil.treblewave.ui.components.ArtistSharePayload
import com.amil.treblewave.ui.components.ArtistSharePreviewOverlay
import com.amil.treblewave.ui.components.LocalAnimatedCoverFetcher
import com.amil.treblewave.ui.components.LocalArtistDiscographyFetcher
import com.amil.treblewave.ui.components.LocalArtistLogosEnabled
import com.amil.treblewave.ui.components.LocalArtistMediaFetcher
import com.amil.treblewave.ui.components.LocalArtworkLoader
import com.amil.treblewave.ui.components.LocalEdgeToEdgePlaylistCover
import com.amil.treblewave.ui.components.LocalFloatingChromeScrimController
import com.amil.treblewave.ui.components.LocalItemContextMenuHandler
import com.amil.treblewave.ui.components.LocalLoopingArtistVideoEnabled
import com.amil.treblewave.ui.components.LocalShareStoryHandler
import com.amil.treblewave.ui.components.LocalTrackActionHandler
import com.amil.treblewave.ui.components.ShareStoryHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBars
import com.amil.treblewave.ui.components.ExpandablePlayerContainer
import com.amil.treblewave.ui.components.FLOATING_NAV_BAR_HEIGHT
import com.amil.treblewave.ui.components.FLOATING_NAV_BOTTOM_PADDING
import com.amil.treblewave.ui.components.MINI_PLAYER_HEIGHT
import com.amil.treblewave.ui.components.MINI_PLAYER_HORIZONTAL_PADDING
import com.amil.treblewave.ui.components.MINI_PLAYER_NAV_GAP
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.components.PlayerContainerActions
import com.amil.treblewave.ui.components.PlayerContainerConfig
import com.amil.treblewave.ui.components.PlayerSheetAnchor
import com.amil.treblewave.ui.components.SongInfoDialog
import com.amil.treblewave.ui.components.SongSharePreviewOverlay
import com.amil.treblewave.ui.components.TrackActionHandler
import com.amil.treblewave.ui.components.TrackOptionsBottomSheet
import com.amil.treblewave.ui.components.UpdateAvailableDialog
import com.amil.treblewave.ui.components.opaqueDialogTextFieldColors
import com.amil.treblewave.ui.components.rememberExpandablePlayerState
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
import com.amil.treblewave.ui.screens.stats.ListeningStatsSharePreviewOverlay
import com.amil.treblewave.ui.screens.stats.StatsShareCardType
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.amil.treblewave.ui.theme.ApplyLiquidGlassWindowBlur
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.LiquidGlassDialogHostOverlay
import com.amil.treblewave.ui.theme.LiquidGlassDialogOverlayState
import com.amil.treblewave.ui.theme.LiquidGlassMenuHostOverlay
import com.amil.treblewave.ui.theme.LiquidGlassMenuOverlayState
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassTier
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassDialogOverlay
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalLiquidGlassMenuOverlay
import com.amil.treblewave.ui.theme.LocalModalBackdropBlurController
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ModalBlurController
import com.amil.treblewave.ui.theme.ProgressiveBlurBottomChromeBackdrop
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassBackdropSurface
import com.amil.treblewave.ui.theme.liquidGlassLensDroplet
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import androidx.compose.foundation.border
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Total height occupied by the floating bottom navigation pill (and mini-player pill when active),
 * including system navigation bar insets, so scrollable screens can glide behind the floating pills
 * while still allowing their bottom-most items to scroll cleanly above them.
 */
val LocalFloatingBottomInset = compositionLocalOf { 0.dp }

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalSharedTransitionApi::class,
    ExperimentalFoundationApi::class
)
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
    val navBarInsetBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val floatingBottomInsetDp = if (hasActiveMiniPlayer) {
        FLOATING_NAV_BAR_HEIGHT + FLOATING_NAV_BOTTOM_PADDING + MINI_PLAYER_NAV_GAP + MINI_PLAYER_HEIGHT + 12.dp + navBarInsetBottomDp
    } else {
        FLOATING_NAV_BAR_HEIGHT + FLOATING_NAV_BOTTOM_PADDING + 12.dp + navBarInsetBottomDp
    }
    val scope = rememberCoroutineScope()

    // Unified 1:1 AnchoredDraggableState driving Collapsed (0f) <-> Expanded (1f) morph
    val playerAnchoredState = rememberExpandablePlayerState(reducedMotion = reducedMotion)

    // Monotonic re-tap triggers for double-tapping bottom navigation tabs
    var homeRetapTrigger by remember { mutableIntStateOf(0) }
    var searchRetapTrigger by remember { mutableIntStateOf(0) }
    var libraryRetapTrigger by remember { mutableIntStateOf(0) }
    var profileRetapTrigger by remember { mutableIntStateOf(0) }

    var trackForPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistForTrack by remember { mutableStateOf<Track?>(null) }
    var autoSelectedNewPlaylistIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Global long-press & 3-dot context menu targets
    var contextMenuTrack by remember { mutableStateOf<Track?>(null) }
    var contextMenuCollection by remember { mutableStateOf<Pair<Playlist, List<Track>?>?>(null) }
    var contextMenuCollectionPinContext by remember { mutableStateOf<Boolean?>(null) } // null = not from Library, false = Playlists, true = Downloads
    var contextMenuArtist by remember { mutableStateOf<ArtistItem?>(null) }
    var contextMenuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    var contextMenuIsPeek by remember { mutableStateOf(false) }
    var renameCollectionTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteCollectionTarget by remember { mutableStateOf<Playlist?>(null) }
    var artistPickerTarget by remember { mutableStateOf<Pair<Track, List<String>>?>(null) }
    var songInfoTargetTrack by remember { mutableStateOf<Track?>(null) }
    var shareSongTargetTrack by remember { mutableStateOf<Track?>(null) }
    var shareAlbumTarget by remember { mutableStateOf<AlbumSharePayload?>(null) }
    var shareArtistTarget by remember { mutableStateOf<ArtistSharePayload?>(null) }
    var shareStatsTarget by remember { mutableStateOf<Pair<ListeningStatsSummary, StatsShareCardType>?>(null) }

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
        if (!hasCurrentTrack && playerAnchoredState.currentValue != PlayerSheetAnchor.Collapsed) {
            playerAnchoredState.snapTo(PlayerSheetAnchor.Collapsed)
        }
    }

    fun expandNowPlaying() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        scope.launch {
            playerAnchoredState.animateTo(PlayerSheetAnchor.Expanded)
        }
    }

    fun collapseNowPlaying() {
        scope.launch {
            playerAnchoredState.animateTo(PlayerSheetAnchor.Collapsed)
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
    // Ordered cross-tab visit history so pressing Back follows the user's real navigation path
    // (e.g., Library -> Search -> Artist => Back: Artist -> Search -> Library -> Home).
    val tabBackStack = remember { mutableStateListOf(Screen.HOME) }

    fun switchTabRoute(screen: Screen) {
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

    fun popTabBackStack() {
        if (tabBackStack.size <= 1) return
        tabBackStack.removeAt(tabBackStack.lastIndex)
        val previous = tabBackStack.last()
        switchTabRoute(previous)
    }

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
        tabBackStack.remove(screen)
        tabBackStack.add(screen)
        switchTabRoute(screen)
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
                        thumbnailUrl = null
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

            is IncomingAppAction.PlayFromSearch -> {
                val queryText = action.query.trim()
                if (queryText.isEmpty()) {
                    val current = appContainer.playerConnection.uiState.value.currentTrack
                    if (current != null) {
                        if (!appContainer.playerConnection.uiState.value.isPlaying) {
                            appContainer.playerConnection.togglePlayPause()
                        }
                        expandNowPlaying()
                    } else {
                        navigateToTab(Screen.SEARCH)
                    }
                } else {
                    val focus = action.focus.orEmpty()
                    val isArtistFocus = focus == android.provider.MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE
                    val isAlbumFocus = focus == android.provider.MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE
                    var startedPlayback = false

                    if (isArtistFocus && !action.artist.isNullOrBlank()) {
                        val artistMatch = appContainer.musicRepository.searchAll(
                            query = action.artist,
                            filter = SearchFilter.ARTISTS
                        ).getOrNull()?.artists?.firstOrNull()
                        if (artistMatch != null) {
                            val songs = appContainer.musicRepository.fetchArtistPage(
                                artistId = artistMatch.artistId,
                                fallbackArtist = artistMatch
                            ).getOrNull()?.topSongs.orEmpty()
                            if (songs.isNotEmpty()) {
                                appContainer.playerConnection.playTrack(songs.first(), songs)
                                expandNowPlaying()
                                startedPlayback = true
                            }
                        }
                    } else if (isAlbumFocus && !action.album.isNullOrBlank()) {
                        val albumQuery = listOfNotNull(action.artist, action.album).joinToString(" ")
                        val albumMatch = appContainer.musicRepository.searchAll(
                            query = albumQuery,
                            filter = SearchFilter.ALBUMS
                        ).getOrNull()?.albums?.firstOrNull()
                        if (albumMatch != null) {
                            val tracks = appContainer.musicRepository.fetchAlbumPage(
                                albumId = albumMatch.playlistId,
                                fallbackAlbum = albumMatch
                            ).getOrNull()?.tracks.orEmpty()
                            if (tracks.isNotEmpty()) {
                                appContainer.playerConnection.playTrack(tracks.first(), tracks)
                                expandNowPlaying()
                                startedPlayback = true
                            }
                        }
                    }

                    if (!startedPlayback) {
                        val songCandidates = appContainer.musicRepository.searchAll(
                            query = queryText,
                            filter = SearchFilter.SONGS
                        ).getOrNull()?.songs.orEmpty().ifEmpty {
                            val allRes = appContainer.musicRepository.searchAll(
                                query = queryText,
                                filter = SearchFilter.ALL
                            ).getOrNull()
                            allRes?.songs.orEmpty().ifEmpty { allRes?.videos.orEmpty() }
                        }
                        val targetTitle = action.title?.trim()?.lowercase()
                        val targetArtist = action.artist?.trim()?.lowercase()
                        val bestTrack = songCandidates.firstOrNull { candidate ->
                            val titleMatch = targetTitle.isNullOrEmpty() ||
                                candidate.title.lowercase().contains(targetTitle)
                            val artistMatch = targetArtist.isNullOrEmpty() ||
                                candidate.cleanArtist.lowercase().contains(targetArtist)
                            titleMatch && artistMatch
                        } ?: songCandidates.firstOrNull()

                        if (bestTrack != null) {
                            appContainer.playerConnection.playTrack(bestTrack, listOf(bestTrack))
                            expandNowPlaying()
                        } else {
                            navigateToTab(Screen.SEARCH)
                            searchViewModel.onSuggestionSelected(queryText)
                        }
                    }
                }
            }
        }
    }

    // Single latest-toast controller: cancels any running auto-dismiss job, tracks a monotonic
    // generation so stale jobs can never clear or replay older swiped tracks, and auto-dismisses
    // immediately whenever Now Playing opens.
    val toastController = remember(scope) { TransientToastController(scope) }

    val trackActionHandler = remember(toastController) {
        TrackActionHandler(
            onPlayNext = { track ->
                appContainer.playerConnection.playNext(track)
                toastController.show("Playing next: ${track.title}")
            },
            onAddToQueue = { track ->
                appContainer.playerConnection.addToQueue(track)
                toastController.show("Added to queue: ${track.title}")
            },
            onAddToPlaylist = { track ->
                trackForPlaylistPicker = track
            },
            onGoToArtist = ::navigateToArtistForTrack,
            onGoToAlbum = ::navigateToAlbumForTrack,
            onStartRadio = { track ->
                appContainer.playerConnection.startRadio(track)
                toastController.show("Starting radio for ${track.title}")
            },
            onShareTrack = { track ->
                shareSongTargetTrack = track
            },
            onShowSongInfo = { track ->
                songInfoTargetTrack = track
            }
        )
    }

    val itemContextMenuHandler = remember {
        ItemContextMenuHandler(
            onOpenTrackMenu = { track, anchor, fromLongPress ->
                contextMenuAnchorBounds = anchor
                contextMenuIsPeek = fromLongPress
                contextMenuTrack = track
            },
            onOpenCollectionMenu = { collection, knownTracks, anchor, fromLongPress ->
                contextMenuAnchorBounds = anchor
                contextMenuIsPeek = fromLongPress
                contextMenuCollectionPinContext = null
                contextMenuCollection = collection to knownTracks
            },
            onOpenArtistMenu = { artist, anchor ->
                contextMenuAnchorBounds = anchor
                contextMenuIsPeek = false
                contextMenuArtist = artist
            },
            onOpenLibraryCollectionMenu = { collection, knownTracks, inDownloads, anchor, fromLongPress ->
                contextMenuAnchorBounds = anchor
                contextMenuIsPeek = fromLongPress
                contextMenuCollectionPinContext = inDownloads
                contextMenuCollection = collection to knownTracks
            }
        )
    }

    val shareStoryHandler = remember {
        ShareStoryHandler(
            onShareAlbum = { payload -> shareAlbumTarget = payload },
            onShareArtist = { payload -> shareArtistTarget = payload }
        )
    }

    val tabSlideOffsetPx = with(density) { 24.dp.toPx() }.roundToInt()
    val liquidGlassBackdrop = rememberLiquidGlassBackdropState()
    val overlayMenuBackdrop = rememberLiquidGlassBackdropState()
    val modalBlurController = remember { ModalBlurController() }
    val menuOverlayState = remember { LiquidGlassMenuOverlayState() }
    val dialogOverlayState = remember { LiquidGlassDialogOverlayState() }
    val artistPickerCache = remember { mutableStateMapOf<String, ArtistItem>() }
    val floatingChromeScrimController = remember { FloatingChromeScrimController() }

    SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalArtworkLoader provides appContainer.artworkLoader,
            LocalEdgeToEdgePlaylistCover provides userSettings.edgeToEdgePlaylistCover,
            LocalAnimatedCoverArtEnabled provides userSettings.animatedCoverArtEnabled,
            LocalAnimatedCoverFetcher provides appContainer.animatedCoverFetcher,
            LocalArtistLogosEnabled provides userSettings.artistLogosEnabled,
            LocalLoopingArtistVideoEnabled provides userSettings.loopingArtistVideoEnabled,
            LocalArtistMediaFetcher provides appContainer.artistMediaFetcher,
            LocalFloatingChromeScrimController provides floatingChromeScrimController,
            LocalArtistDiscographyFetcher provides { browseId, params, artistName ->
                appContainer.musicRepository.fetchArtistDiscography(
                    browseId = browseId,
                    params = params,
                    fallbackArtist = artistName
                ).getOrDefault(emptyList())
            },
            LocalTrackActionHandler provides trackActionHandler,
            LocalItemContextMenuHandler provides itemContextMenuHandler,
            LocalShareStoryHandler provides shareStoryHandler,
            LocalFloatingBottomInset provides floatingBottomInsetDp,
            LocalReducedMotion provides reducedMotion,
            LocalIsPlaying provides isPlaying,
            LocalSharedTransitionScope provides this,
            LocalAppStrings provides appStrings,
            LocalLiquidGlassEnabled provides userSettings.liquidGlassEnabled,
            LocalProgressiveBlurTopBarEnabled provides userSettings.progressiveBlurTopBarEnabled,
            LocalLiquidGlassBackdrop provides liquidGlassBackdrop,
            LocalModalBackdropBlurController provides modalBlurController,
            LocalLiquidGlassMenuOverlay provides menuOverlayState,
            LocalLiquidGlassDialogOverlay provides dialogOverlayState
        ) {
            // Multi-artist picker dialog when "Go to artist" is tapped on a multi-artist track
            artistPickerTarget?.let { (track, artists) ->
                val cs = MaterialTheme.colorScheme
                // Concurrently resolve each artist's real profile photo & artistId (cached per session)
                LaunchedEffect(track.videoId, artists) {
                    coroutineScope {
                        artists.mapIndexed { idx, rawName ->
                            val trimmed = rawName.trim()
                            val cacheKey = trimmed.lowercase()
                            async {
                                if (trimmed.isBlank() || artistPickerCache.containsKey(cacheKey)) return@async
                                val searchHit = runCatching {
                                    appContainer.musicRepository.searchAll(
                                        query = trimmed,
                                        filter = SearchFilter.ARTISTS
                                    ).getOrNull()?.artists?.let { list ->
                                        list.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
                                            ?: list.firstOrNull { it.name.contains(trimmed, ignoreCase = true) }
                                            ?: list.firstOrNull()
                                    }
                                }.getOrNull()
                                if (searchHit != null) {
                                    artistPickerCache[cacheKey] = searchHit
                                } else if (idx == 0) {
                                    val fallback = runCatching {
                                        appContainer.musicRepository.resolveArtistForTrack(track).getOrNull()
                                    }.getOrNull()
                                    if (fallback != null) {
                                        artistPickerCache[cacheKey] = fallback
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                }
                OpaqueModalDialog(
                    title = "Choose artist",
                    onDismissRequest = { artistPickerTarget = null },
                    content = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            artists.forEach { artistName ->
                                val resolvedArtist = artistPickerCache[artistName.trim().lowercase()]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            artistPickerTarget = null
                                            if (resolvedArtist != null && resolvedArtist.artistId.isNotBlank()) {
                                                collapseNowPlaying()
                                                openArtistDestination(resolvedArtist)
                                            } else {
                                                navigateToSpecificArtist(track, artistName)
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtworkImage(
                                        videoId = null,
                                        thumbnailUrl = resolvedArtist?.highResThumbnailUrl ?: resolvedArtist?.thumbnailUrl,
                                        contentDescription = artistName,
                                        cornerRadius = 20.dp,
                                        targetSizePx = 192,
                                        placeholderIcon = MaterialSymbolsRounded.Person,
                                        modifier = Modifier.size(40.dp)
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

            // Optical Liquid Glass "Song info" modal (album, release date, streams, likes, credits, source)
            songInfoTargetTrack?.let { infoTrack ->
                SongInfoDialog(
                    track = infoTrack,
                    onFetchSongInfo = { appContainer.musicRepository.fetchSongInfo(it) },
                    onDismiss = { songInfoTargetTrack = null }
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
                    },
                    onShowSongInfo = {
                        contextMenuTrack = null
                        trackActionHandler.onShowSongInfo(liveTrack)
                    },
                    anchorBoundsInWindow = contextMenuAnchorBounds,
                    isPeekMenu = contextMenuIsPeek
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
                    isPeekMenu = contextMenuIsPeek,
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
                                appContainer.musicRepository.recordPlaylistListened(collection.playlistId)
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
                                appContainer.musicRepository.recordPlaylistListened(collection.playlistId)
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
                        if (collection.isAlbum) {
                            val parts = collection.subtitle
                                ?.split("•")
                                ?.map { it.trim() }
                                ?.filter { it.isNotEmpty() }
                                .orEmpty()
                            val inferredArtist = parts.firstOrNull {
                                !it.equals("Album", ignoreCase = true) &&
                                    !it.equals("Single", ignoreCase = true) &&
                                    !it.equals("EP", ignoreCase = true) &&
                                    !it.matches(Regex("\\d{4}"))
                            }.orEmpty()
                            val meta = parts.filter { it != inferredArtist }.joinToString(" • ").ifBlank { null }
                            shareAlbumTarget = AlbumSharePayload(
                                albumId = collection.playlistId,
                                title = collection.title,
                                artistName = inferredArtist,
                                metadataLine = meta,
                                thumbnailUrl = collection.highResThumbnailUrl ?: knownTracks?.firstOrNull()?.thumbnailUrl
                            )
                        } else {
                            val cleanId = collection.playlistId.removePrefix("VL")
                            val shareUrl = "https://music.youtube.com/playlist?list=$cleanId"
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, collection.title)
                                putExtra(Intent.EXTRA_TEXT, "${collection.title}\n$shareUrl")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share"))
                        }
                    },
                    onDeletePlaylist = if (isEditableUserPlaylist) {
                        {
                            contextMenuCollection = null
                            contextMenuCollectionPinContext = null
                            deleteCollectionTarget = collection
                        }
                    } else null,
                    anchorBoundsInWindow = contextMenuAnchorBounds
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
                        shareArtistTarget = ArtistSharePayload(
                            artistId = artist.artistId,
                            name = artist.name,
                            subtitle = artist.cleanAudienceSubtitle.takeUnless { it.equals("Artist", ignoreCase = true) },
                            imageUrl = artist.highResThumbnailUrl
                        )
                    },
                    anchorBoundsInWindow = contextMenuAnchorBounds
                )
            }

            val pendingTrackForCreatePlaylist = showCreatePlaylistForTrack
            if (pendingTrackForCreatePlaylist != null) {
                CreatePlaylistDialog(
                    isLocalFilesPlaylist = pendingTrackForCreatePlaylist.isLocalFile,
                    onDismiss = { showCreatePlaylistForTrack = null },
                    onCreate = { title, description ->
                        showCreatePlaylistForTrack = null
                        scope.launch {
                            val createResult = appContainer.musicRepository.createPlaylist(
                                title = title,
                                description = description,
                                localFilesOnly = pendingTrackForCreatePlaylist.isLocalFile
                            )
                            createResult.fold(
                                onSuccess = { createdPlaylist ->
                                    // Reopen the multi-playlist bottom sheet with the newly created
                                    // playlist pre-selected so the user can add to additional playlists or tap Check.
                                    autoSelectedNewPlaylistIds = autoSelectedNewPlaylistIds + createdPlaylist.playlistId
                                    trackForPlaylistPicker = pendingTrackForCreatePlaylist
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
                val localFilesPrefix = com.amil.treblewave.data.repository.MusicRepository.LOCAL_FILES_PLAYLIST_PREFIX
                val pickerPlaylists = remember(savedPlaylists, pendingTrackForPlaylist.isLocalFile) {
                    if (pendingTrackForPlaylist.isLocalFile) {
                        savedPlaylists.filter { it.playlistId.startsWith(localFilesPrefix) }
                    } else {
                        savedPlaylists.filterNot { it.playlistId.startsWith(localFilesPrefix) }
                    }
                }
                val crossRefs by remember(pendingTrackForPlaylist.videoId) {
                    appContainer.musicRepository.observeAllPlaylistTrackCrossRefs()
                }.collectAsStateWithLifecycle(initialValue = emptyList())
                val initialContainingIds = remember(crossRefs, pendingTrackForPlaylist.videoId) {
                    crossRefs
                        .asSequence()
                        .filter { it.videoId == pendingTrackForPlaylist.videoId }
                        .map { it.playlistId }
                        .toSet()
                }
                AddToPlaylistBottomSheet(
                    track = pendingTrackForPlaylist,
                    playlists = pickerPlaylists,
                    initialContainingPlaylistIds = initialContainingIds,
                    extraPreselectedPlaylistIds = autoSelectedNewPlaylistIds,
                    onDismiss = {
                        trackForPlaylistPicker = null
                        autoSelectedNewPlaylistIds = emptySet()
                    },
                    onCreateNewPlaylist = {
                        trackForPlaylistPicker = null
                        showCreatePlaylistForTrack = pendingTrackForPlaylist
                    },
                    onConfirmSelection = { finalSelectedIds ->
                        val playlistsById = pickerPlaylists.associateBy { it.playlistId }
                        val toAdd = (finalSelectedIds - initialContainingIds).mapNotNull { playlistsById[it] }
                        val toRemoveIds = (initialContainingIds - finalSelectedIds).filter { it in playlistsById }
                        trackForPlaylistPicker = null
                        autoSelectedNewPlaylistIds = emptySet()
                        if (toAdd.isEmpty() && toRemoveIds.isEmpty()) return@AddToPlaylistBottomSheet
                        scope.launch {
                            var addedCount = 0
                            var removedCount = 0
                            var lastError: String? = null
                            for (pl in toAdd) {
                                runCatching {
                                    appContainer.musicRepository.addTrackToLocalPlaylist(
                                        playlist = pl,
                                        track = pendingTrackForPlaylist
                                    )
                                }.onSuccess {
                                    addedCount++
                                }.onFailure { err ->
                                    lastError = err.localizedMessage
                                }
                            }
                            for (plId in toRemoveIds) {
                                val res = appContainer.musicRepository.removeTrackFromPlaylist(
                                    playlistId = plId,
                                    track = pendingTrackForPlaylist
                                )
                                if (res.isSuccess) {
                                    removedCount++
                                } else {
                                    lastError = res.exceptionOrNull()?.localizedMessage
                                }
                            }
                            val feedback = when {
                                addedCount == 1 && removedCount == 0 ->
                                    "Added \"${pendingTrackForPlaylist.title}\" to ${toAdd.first().title}"
                                addedCount > 1 && removedCount == 0 ->
                                    "Added \"${pendingTrackForPlaylist.title}\" to $addedCount playlists"
                                addedCount > 0 || removedCount > 0 ->
                                    appStrings.playlistsUpdatedToast
                                else -> lastError ?: "Failed to update playlists"
                            }
                            Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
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

            val discreteBlurProgress by animateFloatAsState(
                targetValue = if (userSettings.liquidGlassEnabled && modalBlurController.hasDiscreteModal) 1f else 0f,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                label = "discrete_modal_blur_progress"
            )
            val modalBlurDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && discreteBlurProgress > 0.005f) {
                16.dp * discreteBlurProgress
            } else {
                0.dp
            }

            val isAnyOverlayActive = menuOverlayState.isOverlayVisible || dialogOverlayState.isOverlayVisible
            // Invalidate the frozen overlay backdrop snapshot once each time a new menu/sheet/dialog opens
            // so frame 1 grabs a razor-sharp current snapshot and all open/close springs stay locked at 120fps.
            LaunchedEffect(
                isAnyOverlayActive,
                menuOverlayState.activeEntry?.token,
                dialogOverlayState.activeEntry?.token
            ) {
                if (isAnyOverlayActive) {
                    overlayMenuBackdrop.invalidate()
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureLiquidGlassBackdrop(
                            state = overlayMenuBackdrop,
                            enabled = userSettings.liquidGlassEnabled && isAnyOverlayActive,
                            freeze = true
                        )
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modalBlurDp > 0.1.dp) {
                                Modifier.blur(radius = modalBlurDp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                            } else {
                                Modifier
                            }
                        )
                ) {
                val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val navBarInsetBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
                val miniPlayerHeightPx = with(density) { MINI_PLAYER_HEIGHT.toPx() }
                val collapsedBottomOffsetPx = with(density) {
                    (FLOATING_NAV_BAR_HEIGHT + FLOATING_NAV_BOTTOM_PADDING + MINI_PLAYER_NAV_GAP).toPx()
                } + navBarInsetBottomPx
                val travelPx = (screenHeightPx - collapsedBottomOffsetPx - miniPlayerHeightPx).coerceAtLeast(240f)
                val bottomNavSlidePx = with(density) {
                    (FLOATING_NAV_BAR_HEIGHT + FLOATING_NAV_BOTTOM_PADDING + 24.dp).toPx()
                } + navBarInsetBottomPx

                val expansionProgress by remember(playerAnchoredState, travelPx) {
                    derivedStateOf {
                        val offset = playerAnchoredState.offset
                        if (offset.isNaN() || travelPx <= 0f) {
                            if (playerAnchoredState.currentValue == PlayerSheetAnchor.Expanded) 1f else 0f
                        } else {
                            (1f - (offset / travelPx)).coerceIn(0f, 1f)
                        }
                    }
                }
                val isNowPlayingExpanded by remember(playerAnchoredState) {
                    derivedStateOf {
                        expansionProgress > 0.02f || playerAnchoredState.targetValue == PlayerSheetAnchor.Expanded
                    }
                }

                // Auto-dismiss any active Play Next / queue toast immediately when Now Playing opens
                LaunchedEffect(isNowPlayingExpanded) {
                    if (isNowPlayingExpanded) {
                        toastController.dismiss()
                    }
                }

                CompositionLocalProvider(
                    LocalIsNowPlayingExpanded provides isNowPlayingExpanded
                ) {
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .captureLiquidGlassBackdrop(
                                state = liquidGlassBackdrop,
                                enabled = userSettings.liquidGlassEnabled && expansionProgress < 0.96f
                            ),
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
                                BackHandler(enabled = currentRoute == Screen.HOME.route && tabBackStack.size > 1 && !isNowPlayingExpanded) {
                                    popTabBackStack()
                                }
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    visibleHomeSections = userSettings.visibleHomeSectionsInOrder,
                                    listeningStatsRepository = appContainer.listeningStatsRepository,
                                    onShareListeningStats = { summary, cardType ->
                                        shareStatsTarget = summary to cardType
                                    },
                                    retapTrigger = homeRetapTrigger
                                )
                            }
                            composable(Screen.SEARCH.route) {
                                BackHandler(enabled = currentRoute == Screen.SEARCH.route && tabBackStack.size > 1 && !isNowPlayingExpanded) {
                                    popTabBackStack()
                                }
                                SearchScreen(
                                    viewModel = searchViewModel,
                                    retapTrigger = searchRetapTrigger
                                )
                            }
                            composable(Screen.LIBRARY.route) {
                                BackHandler(enabled = currentRoute == Screen.LIBRARY.route && tabBackStack.size > 1 && !isNowPlayingExpanded) {
                                    popTabBackStack()
                                }
                                LibraryScreen(
                                    viewModel = libraryViewModel,
                                    onNavigateToAccount = { navigateToTab(Screen.PROFILE) },
                                    retapTrigger = libraryRetapTrigger
                                )
                            }
                            composable(Screen.PROFILE.route) {
                                BackHandler(enabled = currentRoute == Screen.PROFILE.route && tabBackStack.size > 1 && !isNowPlayingExpanded) {
                                    popTabBackStack()
                                }
                                ProfileSettingsScreen(
                                    appContainer = appContainer,
                                    retapTrigger = profileRetapTrigger
                                )
                            }
                        }
                    }
                }

                // Smooth proportional backdrop dim scrim (zIndex 42) so underlying screen & header dim cleanly
                // without snapping out on the final frame.
                if (hasActiveMiniPlayer && expansionProgress > 0.005f) {
                    val dimAlpha = FastOutSlowInEasing.transform((expansionProgress / 0.85f).coerceIn(0f, 1f)) * 0.90f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(42f)
                            .background(Color.Black.copy(alpha = dimAlpha))
                    )
                }

                // Apple Music–style airy progressive blur & soft vertical fade behind the floating
                // Mini-Player and Bottom Navigation Bar (zIndex 43): gently diffuses scrolling rows
                // while keeping vibrant album covers visible and refracting cleanly through both glass pills.
                val defaultScrimBg = MaterialTheme.colorScheme.background
                val animatedBottomScrimColor by animateColorAsState(
                    targetValue = floatingChromeScrimController.color ?: defaultScrimBg,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 320),
                    label = "floating_bottom_chrome_scrim_color"
                )
                // Keep status bar icons crisp white on dark screens / expanded Now Playing / dark cover pages,
                // and crisp dark on Light Mode primary screens (Home, Search, Library, Profile).
                val rootView = androidx.compose.ui.platform.LocalView.current
                val isDarkThemeNav = LocalIsDarkTheme.current
                val forceLightStatusBarIcons = isDarkThemeNav ||
                    isNowPlayingExpanded ||
                    floatingChromeScrimController.color != null
                androidx.compose.runtime.SideEffect {
                    val activityWindow = (rootView.context as? android.app.Activity)?.window
                    if (activityWindow != null) {
                        val ctrl = androidx.core.view.WindowCompat.getInsetsController(activityWindow, rootView)
                        ctrl.isAppearanceLightStatusBars = !forceLightStatusBarIcons
                        ctrl.isAppearanceLightNavigationBars = !isDarkThemeNav && !isNowPlayingExpanded
                    }
                }
                val bottomChromeScrimHeightDp = floatingBottomInsetDp + 34.dp
                ProgressiveBlurBottomChromeBackdrop(
                    backdrop = liquidGlassBackdrop,
                    scrimColor = animatedBottomScrimColor,
                    enabled = userSettings.liquidGlassEnabled,
                    blurRadius = 11.dp,
                    maxScrimAlpha = if (userSettings.liquidGlassEnabled) 0.60f else 0.96f,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(43f)
                        .fillMaxWidth()
                        .height(bottomChromeScrimHeightDp)
                        .graphicsLayer {
                            val navHideFrac = FastOutSlowInEasing.transform((expansionProgress / 0.42f).coerceIn(0f, 1f))
                            alpha = (1f - navHideFrac).coerceIn(0f, 1f)
                        }
                )

                // Coordinated Floating Pill Bottom Navigation Bar (zIndex 44): slides & fades out smoothly
                // right from expansionProgress > 0f so light upward drags stay clean over the nav area.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(44f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(
                            start = MINI_PLAYER_HORIZONTAL_PADDING,
                            end = MINI_PLAYER_HORIZONTAL_PADDING,
                            bottom = FLOATING_NAV_BOTTOM_PADDING
                        )
                        .graphicsLayer {
                            val navHideFrac = FastOutSlowInEasing.transform((expansionProgress / 0.42f).coerceIn(0f, 1f))
                            translationY = navHideFrac * bottomNavSlidePx
                            alpha = (1f - navHideFrac).coerceIn(0f, 1f)
                        }
                ) {
                    FloatingPillNavigationBar(
                        currentRoute = currentRoute,
                        onNavigateToTab = { screen ->
                            if (expansionProgress <= 0.08f) {
                                navigateToTab(screen)
                            }
                        }
                    )
                }

                // True optical Liquid Glass Play Next / Queue Toast Pill anchored cleanly ABOVE the mini-player
                val toastBottomOffsetDp = with(density) {
                    val basePx = if (hasActiveMiniPlayer) {
                        collapsedBottomOffsetPx + miniPlayerHeightPx + 10.dp.toPx()
                    } else {
                        collapsedBottomOffsetPx + 8.dp.toPx()
                    }
                    basePx.toDp()
                }
                val isDarkToast = LocalIsDarkTheme.current
                val toastCs = MaterialTheme.colorScheme
                val toastLiquidGlass = userSettings.liquidGlassEnabled
                val toastShape = RoundedCornerShape(50)
                AnimatedVisibility(
                    visible = toastController.visible && !isNowPlayingExpanded,
                    enter = fadeIn(tween(durationMillis = if (reducedMotion) 0 else 130)) +
                        slideInVertically(
                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150, easing = FastOutSlowInEasing),
                            initialOffsetY = { (it * 0.35f).toInt() }
                        ),
                    exit = fadeOut(tween(durationMillis = if (reducedMotion) 0 else 110)) +
                        slideOutVertically(
                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 120),
                            targetOffsetY = { (it * 0.25f).toInt() }
                        ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(48f)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = toastBottomOffsetDp)
                ) {
                    Box(
                        modifier = Modifier
                            .shadow(
                                elevation = if (isDarkToast) 14.dp else 8.dp,
                                shape = toastShape,
                                clip = false,
                                ambientColor = if (isDarkToast) Color.Black else Color.Black.copy(alpha = 0.10f),
                                spotColor = if (isDarkToast) Color.Black else Color.Black.copy(alpha = 0.14f)
                            )
                            .then(
                                if (toastLiquidGlass) {
                                    Modifier.liquidGlassPill(
                                        shape = toastShape,
                                        fillColor = LiquidGlassStyle.floatingBarFill(toastCs, isDarkToast),
                                        isDark = isDarkToast,
                                        backdrop = liquidGlassBackdrop,
                                        tier = LiquidGlassTier.CLEAR_FLOATING,
                                        cornerRadius = 24.dp,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(toastCs, isDarkToast)
                                    )
                                } else {
                                    Modifier
                                        .clip(toastShape)
                                        .background(if (isDarkToast) Color(0xFF181820) else Color(0xFFFFFFFF))
                                        .border(
                                            width = 1.dp,
                                            color = if (isDarkToast) {
                                                Color.White.copy(alpha = 0.18f)
                                            } else {
                                                Color.Black.copy(alpha = 0.12f)
                                            },
                                            shape = toastShape
                                        )
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.QueueMusic,
                                contentDescription = null,
                                tint = toastCs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = toastController.message,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = if (isDarkToast) Color.White else Color(0xFF111116),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Single Unified 1:1 Morphing Player Surface (Mini-Player <-> Full-Screen Now Playing)
                if (hasActiveMiniPlayer) {
                    UnifiedPlayerOverlaySlot(
                        appContainer = appContainer,
                        anchoredState = playerAnchoredState,
                        screenWidthPx = screenWidthPx,
                        screenHeightPx = screenHeightPx,
                        likedTrackIds = likedTrackIds,
                        downloadProgressMap = downloadProgressMap,
                        userSettings = userSettings,
                        onOpenArtist = ::openArtistDestination,
                        onOpenAlbumOrPlaylist = ::openAlbumOrPlaylistDestination,
                        onGoToArtist = ::navigateToArtistForTrack,
                        onGoToArtistByName = ::navigateToSpecificArtist,
                        onGoToAlbum = ::navigateToAlbumForTrack,
                        onShowToast = toastController::show
                    )
                }
                }

                // In-window optical Liquid Glass menu host so every dropdown menu refracts live pixels
                LiquidGlassMenuHostOverlay(
                    state = menuOverlayState,
                    backdrop = overlayMenuBackdrop,
                    modifier = Modifier.fillMaxSize()
                )

                // In-window edge-to-edge optical Liquid Glass dialog host (dims across status bar + refracts live pixels)
                LiquidGlassDialogHostOverlay(
                    state = dialogOverlayState,
                    backdrop = overlayMenuBackdrop,
                    modifier = Modifier.fillMaxSize()
                )

                // Full-screen 9:16 "Share song" Instagram Story card preview & exporter
                val activeShareSong = shareSongTargetTrack
                if (activeShareSong != null) {
                    BackHandler {
                        shareSongTargetTrack = null
                    }
                    SongSharePreviewOverlay(
                        track = activeShareSong,
                        onDismiss = { shareSongTargetTrack = null },
                        onShareLink = if (!activeShareSong.isLocalFile) {
                            {
                                val shareText = "${activeShareSong.title} – ${activeShareSong.artist}\nhttps://music.youtube.com/watch?v=${activeShareSong.videoId}"
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${activeShareSong.title} – ${activeShareSong.artist}")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share song"))
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Full-screen 9:16 "Share album" Instagram Story card preview & exporter
                val activeShareAlbum = shareAlbumTarget
                if (activeShareAlbum != null) {
                    BackHandler {
                        shareAlbumTarget = null
                    }
                    val cleanAlbumId = activeShareAlbum.albumId.removePrefix("VL")
                    AlbumSharePreviewOverlay(
                        payload = activeShareAlbum,
                        onDismiss = { shareAlbumTarget = null },
                        onShareLink = if (cleanAlbumId.isNotBlank() && !cleanAlbumId.startsWith("LOCAL_")) {
                            {
                                val shareUrl = if (cleanAlbumId.startsWith("MPREb_")) {
                                    "https://music.youtube.com/browse/$cleanAlbumId"
                                } else {
                                    "https://music.youtube.com/playlist?list=$cleanAlbumId"
                                }
                                val artistSuffix = activeShareAlbum.artistName.takeIf { it.isNotBlank() }?.let { " – $it" }.orEmpty()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${activeShareAlbum.title}$artistSuffix")
                                    putExtra(Intent.EXTRA_TEXT, "${activeShareAlbum.title}$artistSuffix\n$shareUrl")
                                }
                                context.startActivity(Intent.createChooser(sendIntent, appStrings.shareAlbumTitle))
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(124f)
                    )
                }

                // Full-screen 9:16 "Share artist" Instagram Story card preview & exporter
                val activeShareArtist = shareArtistTarget
                if (activeShareArtist != null) {
                    BackHandler {
                        shareArtistTarget = null
                    }
                    val cleanArtistId = activeShareArtist.artistId.removePrefix("MPLA")
                    ArtistSharePreviewOverlay(
                        payload = activeShareArtist,
                        onDismiss = { shareArtistTarget = null },
                        onShareLink = if (cleanArtistId.isNotBlank()) {
                            {
                                val shareUrl = "https://music.youtube.com/channel/$cleanArtistId"
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, activeShareArtist.name)
                                    putExtra(Intent.EXTRA_TEXT, "${activeShareArtist.name}\n$shareUrl")
                                }
                                context.startActivity(Intent.createChooser(sendIntent, appStrings.shareArtistTitle))
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(124f)
                    )
                }

                // Full-screen 9:16 "Share stats" Instagram Story card preview & exporter
                val activeShareStats = shareStatsTarget
                if (activeShareStats != null) {
                    BackHandler {
                        shareStatsTarget = null
                    }
                    ListeningStatsSharePreviewOverlay(
                        summary = activeShareStats.first,
                        initialCardType = activeShareStats.second,
                        onDismiss = { shareStatsTarget = null },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(125f)
                    )
                }
            }
        }
    }
}

private class TransientToastController(private val scope: CoroutineScope) {
    var visible by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set

    private var generation = 0L
    private var dismissJob: Job? = null

    fun show(text: String) {
        dismissJob?.cancel()
        val myGen = ++generation
        message = text
        visible = true
        dismissJob = scope.launch {
            delay(2_200L)
            if (generation == myGen) {
                visible = false
                dismissJob = null
            }
        }
    }

    fun dismiss() {
        dismissJob?.cancel()
        dismissJob = null
        generation++
        visible = false
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.UnifiedPlayerOverlaySlot(
    appContainer: AppContainer,
    anchoredState: AnchoredDraggableState<PlayerSheetAnchor>,
    screenWidthPx: Float,
    screenHeightPx: Float,
    likedTrackIds: Set<String>,
    downloadProgressMap: Map<String, com.amil.treblewave.data.repository.TrackDownloadProgress>,
    userSettings: com.amil.treblewave.data.preferences.UserSettings,
    onOpenArtist: (ArtistItem) -> Unit,
    onOpenAlbumOrPlaylist: (Playlist) -> Unit,
    onGoToArtist: (Track) -> Unit,
    onGoToArtistByName: (Track, String) -> Unit,
    onGoToAlbum: (Track) -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    // Strip 350ms positionMs ticks at the container boundary so scrolling Home/Search/Library
    // never recomposes the collapsed mini-player; ExpandablePlayerContainer collects positionMsFlow
    // ONLY while expanded!
    val stablePlayerState by remember(appContainer.playerConnection) {
        appContainer.playerConnection.uiState
            .map { it.copy(positionMs = 0L) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = appContainer.playerConnection.uiState.value.copy(positionMs = 0L))
    val positionMsFlow = remember(appContainer.playerConnection) {
        appContainer.playerConnection.uiState
            .map { it.positionMs }
            .distinctUntilChanged()
    }
    val preferredAudioDeviceId by appContainer.playerConnection.preferredAudioDeviceId.collectAsStateWithLifecycle()
    val trackLyricsOffsets by appContainer.appPreferences.trackLyricsOffsets.collectAsStateWithLifecycle()
    val currentLyricsOffsetMs = stablePlayerState.currentTrack?.videoId?.let { trackLyricsOffsets[it] } ?: 0L

    val config = remember(userSettings, preferredAudioDeviceId) {
        PlayerContainerConfig(
            backgroundStyle = userSettings.nowPlayingBackgroundStyle,
            lyricsProvider = userSettings.lyricsProvider,
            availableLyricsProviders = userSettings.enabledLyricsProvidersInOrder,
            showLyricsPreview = userSettings.showLyricsPreview,
            dynamicColorsEnabled = userSettings.dynamicNowPlayingColors,
            edgeToEdgeArtwork = userSettings.edgeToEdgeNowPlayingArt,
            animatedCoverArtEnabled = userSettings.animatedCoverArtEnabled,
            tallCoverArtEnabled = userSettings.tallCoverArtEnabled,
            preferredAudioDeviceId = preferredAudioDeviceId
        )
    }

    val actions = remember(
        appContainer,
        onOpenArtist,
        onOpenAlbumOrPlaylist,
        onGoToArtist,
        onGoToArtistByName,
        onGoToAlbum,
        onShowToast
    ) {
        PlayerContainerActions(
            onTogglePlayPause = appContainer.playerConnection::togglePlayPause,
            onSkipPrevious = appContainer.playerConnection::skipToPrevious,
            onSwipePrevious = appContainer.playerConnection::skipToPreviousDirect,
            onSkipNext = appContainer.playerConnection::skipToNext,
            onSeekTo = appContainer.playerConnection::seekTo,
            onDismissError = appContainer.playerConnection::clearError,
            onToggleShuffle = appContainer.playerConnection::toggleShuffle,
            onCycleRepeatMode = appContainer.playerConnection::cycleRepeatMode,
            onToggleAutoplay = appContainer.playerConnection::toggleAutoplay,
            onSelectQueueIndex = appContainer.playerConnection::skipToQueueIndex,
            onMoveQueueItem = appContainer.playerConnection::moveQueueItem,
            onRemoveQueueItem = appContainer.playerConnection::removeQueueItem,
            onClearQueue = appContainer.playerConnection::clearQueue,
            onStartRadio = { track ->
                appContainer.playerConnection.startRadio(track)
                onShowToast("Starting radio for ${track.title}")
            },
            onSetSleepTimerMinutes = appContainer.playerConnection::setSleepTimerMinutes,
            onSetSleepTimerDurationMs = appContainer.playerConnection::setSleepTimerDurationMs,
            onSetSleepTimerEndOfTrack = appContainer.playerConnection::setSleepTimerEndOfTrack,
            onSetSleepTimerSmoothFade = appContainer.playerConnection::setSleepTimerSmoothFade,
            onCancelSleepTimer = appContainer.playerConnection::cancelSleepTimer,
            onStepAbLoop = appContainer.playerConnection::stepAbLoop,
            onClearAbLoop = appContainer.playerConnection::clearAbLoop,
            onLyricsOffsetChange = appContainer.appPreferences::setTrackLyricsOffsetMs,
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
            onFetchAnimatedCover = { track, preferTall ->
                appContainer.animatedCoverFetcher.fetchAnimatedCover(track, preferTall = preferTall)
            },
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
            onSelectAudioOutputDevice = appContainer.playerConnection::setPreferredAudioDevice
        )
    }

    ExpandablePlayerContainer(
        playerState = stablePlayerState,
        anchoredState = anchoredState,
        screenWidthPx = screenWidthPx,
        screenHeightPx = screenHeightPx,
        likedTrackIds = likedTrackIds,
        downloadProgressMap = downloadProgressMap,
        config = config,
        actions = actions,
        positionMsFlow = positionMsFlow,
        lyricsOffsetMs = currentLyricsOffsetMs
    )
}

@Composable
private fun FloatingPillNavigationBar(
    currentRoute: String,
    onNavigateToTab: (Screen) -> Unit
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    if (liquidGlass) {
        LiquidGlassFloatingNavBar(
            currentRoute = currentRoute,
            onNavigateToTab = onNavigateToTab
        )
        return
    }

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

    val barShape = RoundedCornerShape(34.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = barShape,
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

            // Standard M3 secondaryContainer pill indicator
            val lensShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .width(tabWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = indicatorTranslationX
                    }
                    .clip(lensShape)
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

/**
 * True optical Liquid Glass floating navigation pill:
 * - Samples the live scrolling viewport beneath it through the AGSL convex SDF refraction shader
 * - Renders an interactive magnifying & prismatically dispersing Liquid Glass lens droplet
 *   that glides smoothly on tap or scrubs 1:1 with horizontal finger drags across tabs
 */
@Composable
private fun LiquidGlassFloatingNavBar(
    currentRoute: String,
    onNavigateToTab: (Screen) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val navSceneLayer = rememberGraphicsLayer()

    val selectedIndex = Screen.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val tabCount = Screen.entries.size.coerceAtLeast(1)

    fun localizedTabLabel(screen: Screen): String = when (screen) {
        Screen.HOME -> strings.navHome
        Screen.SEARCH -> strings.navSearch
        Screen.LIBRARY -> strings.navLibrary
        Screen.PROFILE -> strings.navProfile
    }

    val barShape = RoundedCornerShape(34.dp)
    val lensShape = RoundedCornerShape(50)
    val innerPadDp = 5.dp
    val innerPadPx = with(density) { innerPadDp.toPx() }
    val useHardwareLens = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    var isDraggingLens by remember { mutableStateOf(false) }
    var isPressingBar by remember { mutableStateOf(false) }
    var dragLensOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragVelocityStretch by remember { mutableFloatStateOf(0f) }
    var barTouchPosition by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
    ) {
        val barWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val innerWidthDp = (maxWidth - innerPadDp * 2).coerceAtLeast(1.dp)
        val tabWidthDp = innerWidthDp / tabCount
        val tabWidthPx = with(density) { tabWidthDp.toPx() }.coerceAtLeast(1f)
        val maxLensX = ((tabCount - 1) * tabWidthPx).coerceAtLeast(0f)

        val targetRestX = selectedIndex * tabWidthPx
        val animatedRestX by animateFloatAsState(
            targetValue = if (isDraggingLens) dragLensOffsetPx else targetRestX,
            animationSpec = if (isDraggingLens || reducedMotion) {
                tween(durationMillis = 0)
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            },
            label = "lg_nav_lens_x"
        )

        val currentLensX = (if (isDraggingLens) dragLensOffsetPx else animatedRestX).coerceIn(0f, maxLensX)
        val hoveredIndex = ((currentLensX + tabWidthPx * 0.5f) / tabWidthPx)
            .toInt()
            .coerceIn(0, tabCount - 1)
        val activeDisplayIndex = if (isDraggingLens) hoveredIndex else selectedIndex

        val isMovingOrActive = isDraggingLens || isPressingBar || abs(animatedRestX - targetRestX) > 2.5f
        val lensBoost by animateFloatAsState(
            targetValue = if (isDraggingLens) 1f else if (isMovingOrActive) 0.78f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "lg_nav_lens_boost"
        )
        val barTouchGlow by animateFloatAsState(
            targetValue = if (isPressingBar || isDraggingLens) 1f else 0f,
            animationSpec = if (reducedMotion) {
                tween(0)
            } else if (isPressingBar || isDraggingLens) {
                tween(durationMillis = 90)
            } else {
                tween(durationMillis = 280, easing = FastOutSlowInEasing)
            },
            label = "lg_nav_touch_glow"
        )
        val smoothedVelocityStretch by animateFloatAsState(
            targetValue = if (isDraggingLens) dragVelocityStretch else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "lg_nav_vel_stretch"
        )
        val lensScaleX by animateFloatAsState(
            targetValue = if (reducedMotion) {
                1f
            } else if (isDraggingLens) {
                1.08f + smoothedVelocityStretch * 0.08f
            } else if (isMovingOrActive) {
                1.05f
            } else {
                1f
            },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "lg_nav_lens_scale_x"
        )
        val lensScaleY by animateFloatAsState(
            targetValue = if (reducedMotion) {
                1f
            } else if (isDraggingLens) {
                (1.16f - smoothedVelocityStretch * 0.04f).coerceAtLeast(1.08f)
            } else if (isMovingOrActive) {
                1.09f
            } else {
                1f
            },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "lg_nav_lens_scale_y"
        )

        val latestOnNavigate by androidx.compose.runtime.rememberUpdatedState(onNavigateToTab)

        // Gesture layer: supports crisp taps, live specular touch bloom, AND 1:1 horizontal liquid-lens scrubbing
        val barGestureModifier = Modifier.pointerInput(tabCount, tabWidthPx, barWidthPx) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                barTouchPosition = down.position
                isPressingBar = true
                dragVelocityStretch = 0f
                var dragging = false
                var lastX = startX

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) {
                            val finalIdx = ((lastX - innerPadPx) / tabWidthPx)
                                .toInt()
                                .coerceIn(0, tabCount - 1)
                            isPressingBar = false
                            isDraggingLens = false
                            dragVelocityStretch = 0f
                            latestOnNavigate(Screen.entries[finalIdx])
                            break
                        }
                        val nextX = change.position.x
                        val stepDx = abs(nextX - lastX)
                        lastX = nextX
                        barTouchPosition = change.position
                        if (!dragging && abs(lastX - startX) > touchSlop) {
                            dragging = true
                            isDraggingLens = true
                        }
                        if (dragging) {
                            change.consume()
                            dragVelocityStretch = (stepDx / 26f).coerceIn(0f, 1f)
                            dragLensOffsetPx = (lastX - innerPadPx - tabWidthPx * 0.5f).coerceIn(0f, maxLensX)
                        }
                    }
                } finally {
                    isPressingBar = false
                    isDraggingLens = false
                    dragVelocityStretch = 0f
                }
            }
        }

        // Layer 1 + Layer 2: Apple Music Clear-Adaptive Liquid Glass Pill Bar + Tab Icons
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = if (isDark) 14.dp else 8.dp,
                    shape = barShape,
                    clip = false,
                    ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.07f),
                    spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.12f)
                )
                .clip(barShape)
                .then(barGestureModifier)
                .drawWithContent {
                    if (useHardwareLens && size.width >= 2f && size.height >= 2f) {
                        navSceneLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(navSceneLayer)
                    } else {
                        drawContent()
                    }
                }
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdrop != null) {
                        Modifier.liquidGlassBackdropSurface(
                            backdrop = backdrop,
                            isDark = isDark,
                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark),
                            cornerRadius = 34.dp,
                            enabled = true,
                            strength = 1f,
                            blurRadius = if (isDark) 3.2.dp else 3.6.dp,
                            bezelWidth = 18.dp,
                            refractionAmount = 19.dp,
                            dispersionAmount = 2.8.dp,
                            tintAlpha = if (isDark) 0.24f else 0.44f,
                            adaptiveDarken = if (isDark) 0.36f else 0f,
                            vibrancy = if (isDark) 1.24f else 1.15f,
                            touchPosition = barTouchPosition,
                            touchIntensity = barTouchGlow * 0.85f
                        )
                    } else {
                        Modifier
                            .background(LiquidGlassStyle.floatingBarFill(cs, isDark))
                            .liquidGlassSheen(
                                isDark = isDark,
                                touchPosition = barTouchPosition,
                                touchIntensity = barTouchGlow * 0.85f
                            )
                    }
                )
                .border(
                    border = LiquidGlassStyle.rimBorder(
                        isDark = isDark,
                        width = 0.9.dp,
                        strength = 1.05f + barTouchGlow * 0.20f
                    ),
                    shape = barShape
                )
                .padding(innerPadDp)
        ) {
            // Subtle fallback pill behind icons on API < 33 where AGSL lens droplet is unavailable
            if (!useHardwareLens) {
                Box(
                    modifier = Modifier
                        .width(tabWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer { translationX = currentLensX }
                        .clip(lensShape)
                        .background(LiquidGlassStyle.activeNavLensBrush(cs, isDark))
                        .border(
                            border = LiquidGlassStyle.rimBorder(isDark = isDark, width = 0.85.dp),
                            shape = lensShape
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Screen.entries.forEachIndexed { index, screen ->
                    val isActive = index == activeDisplayIndex
                    val tabLabel = localizedTabLabel(screen)
                    val inactiveColor = if (isDark) {
                        Color.White.copy(alpha = 0.52f)
                    } else {
                        Color(0xFF2B2C32).copy(alpha = 0.52f)
                    }
                    val activeColor = if (isDark) Color.White else cs.primary
                    val contentColor by animateColorAsState(
                        targetValue = if (isActive) activeColor else inactiveColor,
                        animationSpec = TrebleMotion.effectFast(reducedMotion),
                        label = "lg_nav_color_${screen.route}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Crossfade(
                                targetState = isActive,
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else TrebleMotion.DURATION_SHORT_3),
                                label = "lg_nav_icon_${screen.route}"
                            ) { active ->
                                Icon(
                                    imageVector = if (active) screen.selectedIcon else screen.unselectedIcon,
                                    contentDescription = tabLabel,
                                    tint = contentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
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

        // Layer 3: Interactive Optical Liquid Glass Magnifying Lens Droplet (API 33+)
        // Floats over the bar so swelling during drag/glide creates a genuine physical lens silhouette!
        if (useHardwareLens) {
            val lensLeftPx = innerPadPx + currentLensX
            val lensTopPx = innerPadPx
            val lensHeightDp = 68.dp - innerPadDp * 2

            Box(
                modifier = Modifier
                    .offset { IntOffset(lensLeftPx.roundToInt(), lensTopPx.roundToInt()) }
                    .width(tabWidthDp)
                    .height(lensHeightDp)
                    .graphicsLayer {
                        scaleX = lensScaleX
                        scaleY = lensScaleY
                    }
                    .shadow(
                        elevation = if (isDark) {
                            if (isDraggingLens) 10.dp else 4.dp
                        } else {
                            if (isDraggingLens) 6.dp else 2.dp
                        },
                        shape = lensShape,
                        clip = false,
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.06f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.10f)
                    )
                    .clip(lensShape)
                    .liquidGlassLensDroplet(
                        sourceLayer = navSceneLayer,
                        offsetInSourceX = lensLeftPx,
                        offsetInSourceY = lensTopPx,
                        isDark = isDark,
                        interactionBoost = lensBoost,
                        bezelWidth = 9.dp,
                        refractionAmount = 11.dp,
                        dispersionAmount = 2.0.dp,
                        magnification = 1.065f
                    )
                    .border(
                        border = LiquidGlassStyle.rimBorder(
                            isDark = isDark,
                            width = 0.9.dp,
                            strength = 0.95f + lensBoost * 0.25f
                        ),
                        shape = lensShape
                    )
            )
        }
    }
}

@Composable
private fun AddToPlaylistBottomSheet(
    track: Track,
    playlists: List<Playlist>,
    initialContainingPlaylistIds: Set<String>,
    extraPreselectedPlaylistIds: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onConfirmSelection: (Set<String>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    var selectedIds by remember(track.videoId) {
        mutableStateOf(initialContainingPlaylistIds + extraPreselectedPlaylistIds)
    }
    var hasUserEdited by remember(track.videoId) { mutableStateOf(false) }

    // Sync initial membership once Room emits initial cross-refs (before the user toggles checkboxes)
    LaunchedEffect(initialContainingPlaylistIds, extraPreselectedPlaylistIds) {
        if (!hasUserEdited) {
            selectedIds = initialContainingPlaylistIds + extraPreselectedPlaylistIds
        } else if (extraPreselectedPlaylistIds.isNotEmpty()) {
            selectedIds = selectedIds + extraPreselectedPlaylistIds
        }
    }

    val hasChanges = selectedIds != initialContainingPlaylistIds

    com.amil.treblewave.ui.theme.LiquidGlassBottomSheet(
        onDismissRequest = onDismiss,
        dimBackdrop = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    videoId = track.videoId,
                    thumbnailUrl = track.thumbnailUrl,
                    contentDescription = track.title,
                    cornerRadius = 9.dp,
                    targetSizePx = 128,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.menuAddToPlaylist,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.title} • ${track.cleanArtist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                    onClick = onCreateNewPlaylist,
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    contentColor = cs.onSurface
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.actionNewPlaylistShort,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasChanges) cs.primary else cs.surfaceContainerHighest.copy(alpha = 0.72f),
                            CircleShape
                        )
                        .clickable {
                            onConfirmSelection(selectedIds)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Check,
                        contentDescription = strings.actionDone,
                        tint = if (hasChanges) cs.onPrimary else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(
                color = cs.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(vertical = 6.dp)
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
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No playlists yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap '+ ${strings.actionNewPlaylistShort}' above to create a playlist or sync your YouTube Music library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(playlists, key = { it.playlistId }) { playlist ->
                        val isSelected = playlist.playlistId in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    hasUserEdited = true
                                    selectedIds = if (isSelected) {
                                        selectedIds - playlist.playlistId
                                    } else {
                                        selectedIds + playlist.playlistId
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                videoId = com.amil.treblewave.media.ArtworkLoader.playlistCoverKey(playlist.playlistId),
                                thumbnailUrl = playlist.thumbnailUrl,
                                contentDescription = playlist.title,
                                cornerRadius = 10.dp,
                                targetSizePx = 192,
                                placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                                modifier = Modifier.size(46.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = playlist.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = playlist.cleanArtistSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.background(cs.primary, CircleShape)
                                        } else {
                                            Modifier.border(
                                                width = 1.6.dp,
                                                color = cs.onSurfaceVariant.copy(alpha = 0.55f),
                                                shape = CircleShape
                                            )
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Check,
                                        contentDescription = null,
                                        tint = cs.onPrimary,
                                        modifier = Modifier.size(15.dp)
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

