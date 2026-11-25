package com.amil.treblewave.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.vector.ImageVector

enum class Screen(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(
        route = "home",
        label = "Home",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Rounded.Home
    ),
    SEARCH(
        route = "search",
        label = "Search",
        selectedIcon = Icons.Rounded.Search,
        unselectedIcon = Icons.Rounded.Search
    ),
    LIBRARY(
        route = "library",
        label = "Library",
        selectedIcon = Icons.Rounded.LibraryMusic,
        unselectedIcon = Icons.Rounded.LibraryMusic
    ),
    PROFILE(
        route = "profile",
        label = "Profile",
        selectedIcon = Icons.Rounded.AccountCircle,
        unselectedIcon = Icons.Rounded.AccountCircle
    )
}
