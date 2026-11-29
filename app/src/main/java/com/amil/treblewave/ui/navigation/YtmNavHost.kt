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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.LocalArtworkLoader
import com.amil.treblewave.ui.components.LocalTrackActionHandler
import com.amil.treblewave.ui.components.MiniPlayerBar
import com.amil.treblewave.ui.components.NowPlayingSheet
import com.amil.treblewave.ui.components.TrackActionHandler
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

    val playerState by appContainer.playerConnection.uiState.collectAsStateWithLifecycle()
    val downloadProgressMap by appContainer.downloadRepository.downloadProgress.collectAsStateWithLifecycle()
    val userSettings by appContainer.appPreferences.settings.collectAsStateWithLifecycle()
    var floatingBottomInsetPx by remember { mutableIntStateOf(0) }
    val floatingBottomInsetDp = with(density) { floatingBottomInsetPx.toDp() }
    val scope = rememberCoroutineScope()

    var showNowPlayingSheet by remember { mutableStateOf(false) }
    var dismissedNowPlayingByDrag by remember { mutableStateOf(false) }
    var trackForPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistForTrack by remember { mutableStateOf<Track?>(null) }

    LaunchedEffect(showNowPlayingSheet) {
        if (showNowPlayingSheet) {
            dismissedNowPlayingByDrag = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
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
            artworkLoader = appContainer.artworkLoader
        )
    )

    val allPlaylists by libraryViewModel.allPlaylists.collectAsStateWithLifecycle()
    val savedPlaylists = remember(allPlaylists) {
        allPlaylists.filter { !it.isAlbum }
    }

    val latestRoute by androidx.compose.runtime.rememberUpdatedState(currentRoute)

    fun navigateToTab(screen: Screen) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (latestRoute != screen.route) {
            navController.navigate(screen.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    fun openArtistDestination(artist: ArtistItem) {
        showNowPlayingSheet = false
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
        showNowPlayingSheet = false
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

    fun navigateToArtistForTrack(track: Track) {
        showNowPlayingSheet = false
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
        showNowPlayingSheet = false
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

    val tabSlideOffsetPx = with(density) { 24.dp.toPx() }.roundToInt()

    SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalArtworkLoader provides appContainer.artworkLoader,
            LocalTrackActionHandler provides trackActionHandler,
            LocalFloatingBottomInset provides floatingBottomInsetDp,
            LocalReducedMotion provides reducedMotion,
            LocalIsPlaying provides playerState.isPlaying,
            LocalSharedTransitionScope provides this
        ) {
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

            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = TrebleWaveColors.Black
                ) { innerPadding ->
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
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding())
                    ) {
                        composable(Screen.HOME.route) {
                            HomeScreen(viewModel = homeViewModel)
                        }
                        composable(Screen.SEARCH.route) {
                            SearchScreen(viewModel = searchViewModel)
                        }
                        composable(Screen.LIBRARY.route) {
                            LibraryScreen(
                                viewModel = libraryViewModel,
                                onNavigateToAccount = { navigateToTab(Screen.PROFILE) }
                            )
                        }
                        composable(Screen.PROFILE.route) {
                            ProfileSettingsScreen(appContainer = appContainer)
                        }
                    }
                }

                // Floating Mini-Player + Floating Bottom Navigation Pill overlay (no black background slab)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (!showNowPlayingSheet) {
                                floatingBottomInsetPx = size.height
                            }
                        }
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val showMiniPlayer = !showNowPlayingSheet &&
                        (playerState.currentTrack != null || playerState.errorMessage != null)
                    AnimatedVisibility(
                        visible = showMiniPlayer,
                        enter = fadeIn(
                            animationSpec = tween(
                                durationMillis = when {
                                    reducedMotion -> 0
                                    dismissedNowPlayingByDrag -> 110
                                    else -> 190
                                }
                            )
                        ),
                        exit = fadeOut(animationSpec = tween(if (reducedMotion) 0 else 140))
                    ) {
                        MiniPlayerBar(
                            playerState = playerState,
                            onOpenNowPlaying = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                dismissedNowPlayingByDrag = false
                                showNowPlayingSheet = true
                            },
                            onTogglePlayPause = appContainer.playerConnection::togglePlayPause,
                            onSkipPrevious = appContainer.playerConnection::skipToPrevious,
                            onSkipNext = appContainer.playerConnection::skipToNext,
                            onStopAndDismiss = {
                                dismissedNowPlayingByDrag = false
                                showNowPlayingSheet = false
                                appContainer.playerConnection.stopAndClear()
                            },
                            onDismissError = appContainer.playerConnection::clearError,
                            animatedVisibilityScope = if (dismissedNowPlayingByDrag) null else this
                        )
                    }

                    FloatingPillNavigationBar(
                        currentRoute = currentRoute,
                        onNavigateToTab = ::navigateToTab
                    )
                }

                AnimatedVisibility(
                    visible = showNowPlayingSheet && playerState.currentTrack != null,
                    enter = fadeIn(animationSpec = tween(durationMillis = if (reducedMotion) 0 else 210)),
                    exit = fadeOut(
                        animationSpec = tween(
                            durationMillis = if (reducedMotion || dismissedNowPlayingByDrag) 0 else 190
                        )
                    ),
                    modifier = Modifier.zIndex(50f)
                ) {
                    val activeVideoId = playerState.currentTrack?.videoId
                    NowPlayingSheet(
                        playerState = playerState,
                        downloadProgress = activeVideoId?.let { downloadProgressMap[it] },
                        downloadProgressMap = downloadProgressMap,
                        onDismiss = {
                            dismissedNowPlayingByDrag = false
                            showNowPlayingSheet = false
                        },
                        onDismissByDrag = {
                            dismissedNowPlayingByDrag = true
                            showNowPlayingSheet = false
                        },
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
                        onFetchLyrics = appContainer.musicRepository::fetchTrackLyrics,
                        onFetchRelated = appContainer.musicRepository::fetchRelatedContent,
                        onPlayTrackFromRelated = { track, queue ->
                            appContainer.playerConnection.playTrack(track, queue)
                        },
                        onOpenArtistFromRelated = { artist ->
                            openArtistDestination(artist)
                        },
                        onOpenAlbumOrPlaylistFromRelated = { playlist ->
                            openAlbumOrPlaylistDestination(playlist)
                        },
                        onGoToArtist = ::navigateToArtistForTrack,
                        onGoToAlbum = ::navigateToAlbumForTrack,
                        onToggleLike = { track ->
                            scope.launch { appContainer.musicRepository.toggleLike(track) }
                        },
                        onToggleDownload = { track ->
                            appContainer.downloadRepository.toggleDownload(track)
                        },
                        dynamicColorsEnabled = userSettings.dynamicNowPlayingColors,
                        animatedVisibilityScope = this
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingPillNavigationBar(
    currentRoute: String,
    onNavigateToTab: (Screen) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val selectedIndex = Screen.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = RoundedCornerShape(50),
        color = TrebleWaveColors.Gray20
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val tabCount = Screen.entries.size.coerceAtLeast(1)
            val tabWidthDp = maxWidth / tabCount
            val tabWidthPx = with(density) { tabWidthDp.toPx() }
            val indicatorTranslationX by animateFloatAsState(
                targetValue = selectedIndex * tabWidthPx,
                animationSpec = TrebleMotion.spatialDefault(reducedMotion),
                label = "nav_pill_glide_x"
            )

            // Smooth GPU-gliding active pill indicator
            Box(
                modifier = Modifier
                    .width(tabWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = indicatorTranslationX
                    }
                    .clip(RoundedCornerShape(50))
                    .background(TrebleWaveColors.Gray80)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Screen.entries.forEach { screen ->
                    val isSelected = currentRoute == screen.route
                    val interactionSource = remember { MutableInteractionSource() }
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) TrebleWaveColors.White else TrebleWaveColors.Gray80,
                        animationSpec = TrebleMotion.effectFast(reducedMotion),
                        label = "nav_pill_content_${screen.route}"
                    )

                    // Gentle spring scale pulse when a tab becomes selected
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
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                                label = "nav_icon_crossfade_${screen.route}"
                            ) { active ->
                                Icon(
                                    imageVector = if (active) {
                                        screen.selectedIcon
                                    } else {
                                        screen.unselectedIcon
                                    },
                                    contentDescription = screen.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = screen.label,
                                fontFamily = InterFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141414),
        contentColor = TrebleWaveColors.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.PlaylistAdd,
                    contentDescription = null,
                    tint = TrebleWaveColors.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add to playlist",
                        fontFamily = InterFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrebleWaveColors.White
                    )
                    Text(
                        text = "${track.title} • ${track.artist}",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = TrebleWaveColors.Gray80,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onCreateNewPlaylist,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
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
                color = Color(0xFF242424),
                thickness = 1.dp,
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
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No playlists yet",
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TrebleWaveColors.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap '+ New' above to create a playlist or sync your YouTube Music library.",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = TrebleWaveColors.Gray80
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
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrebleWaveColors.Gray20),
                                contentAlignment = Alignment.Center
                            ) {
                                ArtworkImage(
                                    videoId = playlist.playlistId,
                                    thumbnailUrl = playlist.thumbnailUrl,
                                    contentDescription = playlist.title,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = playlist.title,
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TrebleWaveColors.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = playlist.cleanArtistSubtitle,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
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
}

