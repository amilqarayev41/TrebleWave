package com.amil.treblewave.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded

enum class Screen(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(
        route = "home",
        label = "Home",
        selectedIcon = MaterialSymbolsRounded.HomeFilled,
        unselectedIcon = MaterialSymbolsRounded.HomeFilled
    ),
    SEARCH(
        route = "search",
        label = "Search",
        selectedIcon = MaterialSymbolsRounded.SearchBold,
        unselectedIcon = MaterialSymbolsRounded.SearchBold
    ),
    LIBRARY(
        route = "library",
        label = "Library",
        selectedIcon = MaterialSymbolsRounded.BookmarkFilled,
        unselectedIcon = MaterialSymbolsRounded.BookmarkFilled
    ),
    PROFILE(
        route = "profile",
        label = "Profile",
        selectedIcon = MaterialSymbolsRounded.AccountCircleFilled,
        unselectedIcon = MaterialSymbolsRounded.AccountCircleFilled
    )
}
