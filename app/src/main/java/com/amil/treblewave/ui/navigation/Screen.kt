package com.amil.treblewave.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

enum class Screen(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    SEARCH(
        route = "search",
        label = "Search",
        icon = Icons.Default.Search
    ),
    LIBRARY(
        route = "library",
        label = "Library",
        icon = Icons.Default.LibraryMusic
    ),
    DOWNLOADS(
        route = "downloads",
        label = "Downloads",
        icon = Icons.Default.DownloadDone
    ),
    ACCOUNT(
        route = "account",
        label = "Account",
        icon = Icons.Default.AccountCircle
    )
}
