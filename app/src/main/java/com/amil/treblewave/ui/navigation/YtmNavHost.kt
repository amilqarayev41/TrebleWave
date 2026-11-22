package com.amil.treblewave.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.ui.components.LocalArtworkLoader
import com.amil.treblewave.ui.components.MiniPlayerBar
import com.amil.treblewave.ui.components.NowPlayingSheet
import com.amil.treblewave.ui.screens.auth.AuthScreen
import com.amil.treblewave.ui.screens.home.HomeScreen
import com.amil.treblewave.ui.screens.home.HomeViewModel
import com.amil.treblewave.ui.screens.library.LibraryScreen
import com.amil.treblewave.ui.screens.library.LibraryViewModel
import com.amil.treblewave.ui.screens.search.SearchScreen
import com.amil.treblewave.ui.screens.search.SearchViewModel
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlinx.coroutines.launch

@Composable
fun YtmNavHost(
    appContainer: AppContainer,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.HOME.route

    val playerState by appContainer.playerConnection.uiState.collectAsStateWithLifecycle()
    val downloadProgressMap by appContainer.downloadRepository.downloadProgress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showNowPlayingSheet by remember { mutableStateOf(false) }

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.provideFactory(
            musicRepository = appContainer.musicRepository,
            downloadRepository = appContainer.downloadRepository,
            authManager = appContainer.authManager,
            playerConnection = appContainer.playerConnection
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
            containerColor = TrebleWaveColors.Black,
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

                    NavigationBar(
                        containerColor = TrebleWaveColors.Gray20,
                        tonalElevation = 0.dp
                    ) {
                        Screen.entries.forEach { screen ->
                            val isSelected = currentRoute == screen.route
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { navigateToTab(screen) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) {
                                            screen.selectedIcon
                                        } else {
                                            screen.unselectedIcon
                                        },
                                        contentDescription = screen.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = screen.label,
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp, // 24px design token
                                        fontWeight = FontWeight.Normal
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TrebleWaveColors.White,
                                    selectedTextColor = TrebleWaveColors.White,
                                    unselectedIconColor = TrebleWaveColors.Gray80,
                                    unselectedTextColor = TrebleWaveColors.Gray80,
                                    indicatorColor = Color.Transparent
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Screen.HOME.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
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
                    AuthScreen(
                        authManager = appContainer.authManager,
                        musicRepository = appContainer.musicRepository
                    )
                }
            }
        }
    }
}
