package com.amil.treblewave.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.amil.treblewave.R
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.ui.components.LocalArtworkLoader
import com.amil.treblewave.ui.components.MiniPlayerBar
import com.amil.treblewave.ui.components.NowPlayingSheet
import com.amil.treblewave.ui.screens.auth.AuthScreen
import com.amil.treblewave.ui.screens.downloads.DownloadsScreen
import com.amil.treblewave.ui.screens.downloads.DownloadsViewModel
import com.amil.treblewave.ui.screens.library.LibraryScreen
import com.amil.treblewave.ui.screens.library.LibraryViewModel
import com.amil.treblewave.ui.screens.search.SearchScreen
import com.amil.treblewave.ui.screens.search.SearchViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YtmNavHost(
    appContainer: AppContainer,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.SEARCH.route

    val playerState by appContainer.playerConnection.uiState.collectAsStateWithLifecycle()
    val downloadProgressMap by appContainer.downloadRepository.downloadProgress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showNowPlayingSheet by remember { mutableStateOf(false) }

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
            playerConnection = appContainer.playerConnection
        )
    )

    val downloadsViewModel: DownloadsViewModel = viewModel(
        factory = DownloadsViewModel.provideFactory(
            downloadRepository = appContainer.downloadRepository,
            musicRepository = appContainer.musicRepository,
            playerConnection = appContainer.playerConnection
        )
    )

    fun navigateToTab(screen: Screen) {
        if (currentRoute != screen.route) {
            navController.navigate(screen.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    CompositionLocalProvider(LocalArtworkLoader provides appContainer.artworkLoader) {
        if (showNowPlayingSheet && playerState.currentTrack != null) {
            val activeVideoId = playerState.currentTrack?.videoId
            NowPlayingSheet(
                playerState = playerState,
                downloadProgress = activeVideoId?.let { downloadProgressMap[it] },
                onDismiss = { showNowPlayingSheet = false },
                onTogglePlayPause = appContainer.playerConnection::togglePlayPause,
                onSkipPrevious = appContainer.playerConnection::skipToPrevious,
                onSkipNext = appContainer.playerConnection::skipToNext,
                onSeekTo = appContainer.playerConnection::seekTo,
                onToggleLike = { track ->
                    scope.launch { appContainer.musicRepository.toggleLike(track) }
                },
                onToggleDownload = { track ->
                    appContainer.downloadRepository.toggleDownload(track)
                }
            )
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_music_note),
                                contentDescription = "TrebleWave Logo",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("TrebleWave")
                        }
                    }
                )
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MiniPlayerBar(
                        playerState = playerState,
                        onOpenNowPlaying = { showNowPlayingSheet = true },
                        onTogglePlayPause = appContainer.playerConnection::togglePlayPause,
                        onSkipPrevious = appContainer.playerConnection::skipToPrevious,
                        onSkipNext = appContainer.playerConnection::skipToNext,
                        onDismissError = appContainer.playerConnection::clearError
                    )

                    NavigationBar {
                        Screen.entries.forEach { screen ->
                            NavigationBarItem(
                                selected = currentRoute == screen.route,
                                onClick = { navigateToTab(screen) },
                                icon = {
                                    Icon(
                                        imageVector = screen.icon,
                                        contentDescription = screen.label
                                    )
                                },
                                label = { Text(screen.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Screen.SEARCH.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable(Screen.SEARCH.route) {
                    SearchScreen(viewModel = searchViewModel)
                }
                composable(Screen.LIBRARY.route) {
                    LibraryScreen(
                        viewModel = libraryViewModel,
                        onNavigateToAccount = { navigateToTab(Screen.ACCOUNT) }
                    )
                }
                composable(Screen.DOWNLOADS.route) {
                    DownloadsScreen(viewModel = downloadsViewModel)
                }
                composable(Screen.ACCOUNT.route) {
                    AuthScreen(
                        authManager = appContainer.authManager,
                        musicRepository = appContainer.musicRepository
                    )
                }
            }
        }
    }
}
