package com.amil.treblewave.ui.screens.profile

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.spotify.SpotifyAuthManager
import com.amil.treblewave.data.spotify.SpotifyAuthState
import com.amil.treblewave.data.spotify.SpotifyClient
import com.amil.treblewave.data.spotify.SpotifyPlaylistSummary
import com.amil.treblewave.data.spotify.SpotifySessionExpiredException
import com.amil.treblewave.data.spotify.SpotifyTransferManager
import com.amil.treblewave.data.spotify.SpotifyTransferState
import androidx.compose.foundation.shape.CircleShape
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import com.amil.treblewave.ui.theme.standardTopCornerCircle
import kotlinx.coroutines.launch

@Composable
fun SpotifyTransferScreen(
    spotifyAuthManager: SpotifyAuthManager,
    spotifyClient: SpotifyClient,
    spotifyTransferManager: SpotifyTransferManager,
    isYtmSignedIn: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val floatingBottomInset = LocalFloatingBottomInset.current
    val transferLiquidGlass = LocalLiquidGlassEnabled.current
    val transferDark = LocalIsDarkTheme.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val transferBackdrop = rememberLiquidGlassBackdropState()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTop + 74.dp

    val spotifyAuthState by spotifyAuthManager.authState.collectAsStateWithLifecycle()
    val transferState by spotifyTransferManager.state.collectAsStateWithLifecycle()

    var playlistUrlInput by remember { mutableStateOf("") }
    var showSpotifyLoginWebView by remember { mutableStateOf(false) }
    var isRefreshingTokenSilently by remember { mutableStateOf(false) }
    var userPlaylists by remember { mutableStateOf<List<SpotifyPlaylistSummary>>(emptyList()) }
    var isLoadingPlaylists by remember { mutableStateOf(false) }
    var libraryError by remember { mutableStateOf<String?>(null) }
    var showUnmatchedList by remember { mutableStateOf(false) }

    fun loadSpotifyLibrary() {
        val bearer = spotifyAuthManager.getBearerToken()
        if (bearer.isNullOrBlank()) {
            if (spotifyAuthManager.getSpDc() != null) {
                isRefreshingTokenSilently = true
                libraryError = null
            } else {
                libraryError = "Connect your Spotify account to load your playlists."
            }
            return
        }
        scope.launch {
            isLoadingPlaylists = true
            libraryError = null
            runCatching {
                val clientToken = spotifyAuthManager.getClientToken()
                launch {
                    spotifyClient.fetchUserDisplayName(bearer, clientToken)?.let { name ->
                        spotifyAuthManager.updateDisplayName(name)
                    }
                }
                spotifyClient.fetchUserPlaylists(bearer, clientToken)
            }.fold(
                onSuccess = { loaded ->
                    userPlaylists = loaded
                    isLoadingPlaylists = false
                },
                onFailure = { err ->
                    isLoadingPlaylists = false
                    if (err is SpotifySessionExpiredException) {
                        spotifyAuthManager.invalidateAccessToken()
                        if (spotifyAuthManager.getSpDc() != null) {
                            isRefreshingTokenSilently = true
                        } else {
                            libraryError = err.message
                        }
                    } else {
                        libraryError = err.message ?: "Failed to load Spotify library"
                    }
                }
            )
        }
    }

    LaunchedEffect(spotifyAuthState) {
        if (spotifyAuthState is SpotifyAuthState.Connected) {
            loadSpotifyLibrary()
        } else {
            userPlaylists = emptyList()
            libraryError = null
            isRefreshingTokenSilently = false
        }
    }

    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded) {
        if (showSpotifyLoginWebView) {
            showSpotifyLoginWebView = false
        } else {
            onBack()
        }
    }

    if (showSpotifyLoginWebView) {
        SpotifyLoginOverlay(
            onSessionCaptured = { spDc, bearer, clientToken ->
                spotifyAuthManager.saveSession(
                    spDc = spDc,
                    bearerToken = bearer,
                    clientToken = clientToken
                )
                showSpotifyLoginWebView = false
                isRefreshingTokenSilently = false
                Toast.makeText(context, "Connected to Spotify", Toast.LENGTH_SHORT).show()
                loadSpotifyLibrary()
            },
            onCancel = { showSpotifyLoginWebView = false },
            modifier = modifier
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        // Silent 1dp WebView to refresh the hourly WebPlayer Bearer token using saved sp_dc cookie
        if (isRefreshingTokenSilently) {
            SpotifySilentTokenRefresher(
                onTokenCaptured = { spDc, bearer, clientToken ->
                    spotifyAuthManager.saveSession(
                        spDc = spDc,
                        bearerToken = bearer,
                        clientToken = clientToken
                    )
                    isRefreshingTokenSilently = false
                    loadSpotifyLibrary()
                },
                onNeedManualLogin = {
                    isRefreshingTokenSilently = false
                    libraryError = "Spotify session expired. Tap Reconnect to sign in again."
                }
            )
        }

        val transferScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(
                    transferBackdrop,
                    enabled = transferLiquidGlass || progressiveBlurTopBar,
                    captureHaze = transferLiquidGlass,
                    captureKyant = progressiveBlurTopBar
                )
                .verticalScroll(transferScrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarClearance + 8.dp,
                    bottom = floatingBottomInset + 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scrollable Page Title & Subtitle (scrolls away naturally; only Back button follows scroll)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Spotify Transfer",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isYtmSignedIn) {
                        "Transferred playlists sync to your YouTube Music account"
                    } else {
                        "Transferred playlists save to your TrebleWave Library"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }

            // Active transfer progress / summary banner
            if (transferState !is SpotifyTransferState.Idle) {
                TransferStatusCard(
                    state = transferState,
                    showUnmatched = showUnmatchedList,
                    onToggleUnmatched = { showUnmatchedList = !showUnmatchedList },
                    onCancel = { spotifyTransferManager.cancelActiveTransfer() },
                    onDismiss = {
                        showUnmatchedList = false
                        spotifyTransferManager.resetState()
                    }
                )
            }

            // Section 1: Instant Public Playlist Link Import
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.Link,
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Import by Playlist Link",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Text(
                                text = "No Spotify sign-in needed for public playlists",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = playlistUrlInput,
                        onValueChange = { playlistUrlInput = it },
                        placeholder = { Text("https://open.spotify.com/playlist/...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val isTransferBusy = transferState is SpotifyTransferState.FetchingPlaylist ||
                        transferState is SpotifyTransferState.MatchingTracks ||
                        transferState is SpotifyTransferState.SavingPlaylist

                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        enabled = playlistUrlInput.isNotBlank() && !isTransferBusy,
                        primary = true,
                        onClick = {
                            spotifyTransferManager.transferFromPublicUrl(playlistUrlInput)
                        },
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Playlist", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Section 2: Connected Spotify Library (Private Playlists + Liked Songs)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.SpotifyLogo,
                                contentDescription = null,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your Spotify Library",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Text(
                                text = when (val st = spotifyAuthState) {
                                    SpotifyAuthState.Disconnected -> "Sign in to transfer private playlists & Liked Songs"
                                    is SpotifyAuthState.Connected -> "Connected as ${st.displayName}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (spotifyAuthState is SpotifyAuthState.Connected) {
                            IconButton(
                                onClick = { loadSpotifyLibrary() },
                                enabled = !isLoadingPlaylists && !isRefreshingTokenSilently
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Refresh,
                                    contentDescription = "Refresh",
                                    tint = cs.onSurfaceVariant
                                )
                            }
                        }
                    }

                    when (spotifyAuthState) {
                        SpotifyAuthState.Disconnected -> {
                            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                onClick = { showSpotifyLoginWebView = true },
                                height = 44.dp,
                                contentColor = cs.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Connect Spotify Account", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        is SpotifyAuthState.Connected -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                    onClick = { showSpotifyLoginWebView = true },
                                    height = 40.dp,
                                    contentColor = cs.onSurface,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reconnect", style = MaterialTheme.typography.labelLarge)
                                }
                                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                    onClick = {
                                        spotifyAuthManager.disconnect()
                                        Toast.makeText(context, "Disconnected Spotify", Toast.LENGTH_SHORT).show()
                                    },
                                    height = 40.dp,
                                    contentColor = cs.onSurface,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Disconnect", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            if (isRefreshingTokenSilently || isLoadingPlaylists) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (isRefreshingTokenSilently) {
                                            "Refreshing Spotify session..."
                                        } else {
                                            "Loading your Spotify playlists..."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            } else if (!libraryError.isNullOrBlank()) {
                                Text(
                                    text = libraryError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.error
                                )
                            } else if (userPlaylists.isNotEmpty()) {
                                val isTransferBusy = transferState is SpotifyTransferState.FetchingPlaylist ||
                                    transferState is SpotifyTransferState.MatchingTracks ||
                                    transferState is SpotifyTransferState.SavingPlaylist

                                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                    enabled = !isTransferBusy,
                                    primary = true,
                                    onClick = { spotifyTransferManager.transferAllUserPlaylists(userPlaylists) },
                                    height = 44.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Transfer all (${userPlaylists.size})", style = MaterialTheme.typography.labelLarge)
                                }

                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    userPlaylists.forEach { playlist ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            ArtworkImage(
                                                videoId = null,
                                                thumbnailUrl = playlist.imageUrl,
                                                contentDescription = playlist.name,
                                                cornerRadius = 10.dp,
                                                targetSizePx = 160,
                                                placeholderIcon = MaterialSymbolsRounded.QueueMusic,
                                                modifier = Modifier.size(48.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = playlist.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = cs.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val meta = listOfNotNull(
                                                    playlist.owner?.takeIf { it.isNotBlank() },
                                                    playlist.trackCount?.let { "$it tracks" }
                                                ).joinToString(" · ")
                                                if (meta.isNotBlank()) {
                                                    Text(
                                                        text = meta,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = cs.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                                                enabled = !isTransferBusy,
                                                onClick = { spotifyTransferManager.transferUserPlaylist(playlist) },
                                                height = 36.dp,
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                                            ) {
                                                Text("Transfer", style = MaterialTheme.typography.labelMedium)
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

        // Progressive Blur Top App Bar overlay (ramps from 0 at scroll 0 so top cards stay sharp)
        val transferDensity = androidx.compose.ui.platform.LocalDensity.current
        val transferBlurRampPx = with(transferDensity) { 28.dp.toPx() }.coerceAtLeast(1f)
        val transferScrollBlur = (transferScrollState.value.toFloat() / transferBlurRampPx).coerceIn(0f, 1f)
        ProgressiveBlurTopBarOverlay(
            backdrop = transferBackdrop,
            enabled = progressiveBlurTopBar,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
            blurStrength = if (progressiveBlurTopBar) transferScrollBlur else 1f,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .then(
                            if (transferLiquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, transferDark),
                                    isDark = transferDark,
                                    backdrop = transferBackdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = LiquidGlassStyle.floatingOpticalTint(cs, transferDark)
                                )
                            } else {
                                Modifier.standardTopCornerCircle()
                            }
                        )
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = if (transferDark) Color.White else Color(0xFF111111),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferStatusCard(
    state: SpotifyTransferState,
    showUnmatched: Boolean,
    onToggleUnmatched: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = when (state) {
            is SpotifyTransferState.Failed -> cs.errorContainer.copy(alpha = 0.7f)
            is SpotifyTransferState.Completed,
            is SpotifyTransferState.BatchCompleted -> cs.primaryContainer.copy(alpha = 0.65f)
            else -> cs.secondaryContainer.copy(alpha = 0.65f)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (state) {
                is SpotifyTransferState.FetchingPlaylist -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSecondaryContainer
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                            onClick = onCancel,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                is SpotifyTransferState.MatchingTracks -> {
                    val batchPrefix = if (state.batchIndex != null && state.batchTotal != null) {
                        "Playlist ${state.batchIndex}/${state.batchTotal} • "
                    } else {
                        ""
                    }
                    Text(
                        text = "${batchPrefix}Transferring \"${state.playlistTitle}\"",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSecondaryContainer
                    )
                    val progress = if (state.total > 0) state.completed.toFloat() / state.total.toFloat() else 0f
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Matching ${state.completed} / ${state.total} (${state.matchedCount} matched)",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSecondaryContainer
                        )
                        com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                            onClick = onCancel,
                            height = 34.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                is SpotifyTransferState.SavingPlaylist -> {
                    val batchPrefix = if (state.batchIndex != null && state.batchTotal != null) {
                        "Playlist ${state.batchIndex}/${state.batchTotal} • "
                    } else {
                        ""
                    }
                    Text(
                        text = "${batchPrefix}Saving \"${state.playlistTitle}\" (${state.matchedCount} tracks)...",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSecondaryContainer
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is SpotifyTransferState.Completed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.CheckCircle,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Transferred \"${state.playlist.title}\"",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer
                            )
                            Text(
                                text = "${state.matchedCount} of ${state.totalTracks} tracks matched and added to Library",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onPrimaryContainer
                            )
                        }
                    }
                    if (state.unmatchedTracks.isNotEmpty()) {
                        TextButton(onClick = onToggleUnmatched) {
                            Text(
                                text = if (showUnmatched) {
                                    "Hide ${state.unmatchedTracks.size} unmatched tracks"
                                } else {
                                    "View ${state.unmatchedTracks.size} unmatched tracks"
                                }
                            )
                        }
                        if (showUnmatched) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.unmatchedTracks.take(25).forEach { missed ->
                                    Text(
                                        text = "• ${missed.title} — ${missed.artist}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                            onClick = onDismiss,
                            primary = true,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                        ) {
                            Text("Done", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                is SpotifyTransferState.BatchCompleted -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.CheckCircle,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Transferred ${state.playlistsTransferred} of ${state.totalPlaylists} playlists",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer
                            )
                            Text(
                                text = "${state.matchedCount} of ${state.totalTracks} total tracks matched and added to Library",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onPrimaryContainer
                            )
                        }
                    }
                    if (state.unmatchedTracks.isNotEmpty()) {
                        TextButton(onClick = onToggleUnmatched) {
                            Text(
                                text = if (showUnmatched) {
                                    "Hide ${state.unmatchedTracks.size} unmatched tracks"
                                } else {
                                    "View ${state.unmatchedTracks.size} unmatched tracks"
                                }
                            )
                        }
                        if (showUnmatched) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.unmatchedTracks.take(25).forEach { missed ->
                                    Text(
                                        text = "• ${missed.title} — ${missed.artist}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                            onClick = onDismiss,
                            primary = true,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                        ) {
                            Text("Done", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                is SpotifyTransferState.Failed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Error,
                            contentDescription = null,
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                            onClick = onDismiss,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                        ) {
                            Text("Dismiss", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                SpotifyTransferState.Idle -> Unit
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpotifyLoginOverlay(
    onSessionCaptured: (spDc: String?, bearer: String, clientToken: String?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    var statusText by remember { mutableStateOf("Sign in to Spotify to view your playlists") }

    // Pause root Scaffold offscreen GraphicsLayer backdrop capture & hide floating glass chrome
    // while Chromium WebView is mounted so Android HWUI never flickers the Spotify login surface.
    val setFullScreenWebViewActive = com.amil.treblewave.ui.theme.LocalFullScreenWebViewActiveSetter.current
    DisposableEffect(setFullScreenWebViewActive) {
        setFullScreenWebViewActive?.invoke(true)
        onDispose {
            setFullScreenWebViewActive?.invoke(false)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Close,
                    contentDescription = "Close",
                    tint = cs.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Connect Spotify",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString
                        .replace("; wv", "")
                        .replace("Version/4.0 ", "")
                    setBackgroundColor(0xFF121212.toInt())
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    var delivered = false
                    var latestClientToken: String? = null

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean = !isAllowedSpotifyLoginHost(request.url)

                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            if (!delivered) {
                                val host = request.url?.host?.lowercase().orEmpty()
                                if (host.endsWith("spotify.com")) {
                                    val headers = request.requestHeaders.orEmpty()
                                    val ct = headers.entries.firstOrNull {
                                        it.key.equals("client-token", ignoreCase = true)
                                    }?.value?.takeIf { it.isNotBlank() }
                                    if (ct != null) latestClientToken = ct

                                    val auth = headers.entries.firstOrNull {
                                        it.key.equals("authorization", ignoreCase = true)
                                    }?.value
                                    val bearer = auth?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
                                        ?.substringAfter(" ")
                                        ?.trim()
                                        ?.takeIf { it.length > 20 }

                                    val spDc = extractSpDcCookie()
                                    if (bearer != null && !spDc.isNullOrBlank()) {
                                        delivered = true
                                        post {
                                            visibility = View.GONE
                                            onSessionCaptured(spDc, bearer, latestClientToken)
                                        }
                                    }
                                }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            if (url?.startsWith("https://open.spotify.com") == true) {
                                statusText = "Finalizing Spotify connection..."
                            }
                        }
                    }

                    loadUrl("https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F")
                }
            },
            onRelease = { webView ->
                runCatching {
                    webView.stopLoading()
                    webView.destroy()
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpotifySilentTokenRefresher(
    onTokenCaptured: (spDc: String?, bearer: String, clientToken: String?) -> Unit,
    onNeedManualLogin: () -> Unit
) {
    AndroidView(
        modifier = Modifier
            .size(1.dp)
            .alpha(0f),
        factory = { ctx ->
            WebView(ctx).apply {
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = settings.userAgentString
                    .replace("; wv", "")
                    .replace("Version/4.0 ", "")
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                var delivered = false
                var latestClientToken: String? = null

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        if (!delivered) {
                            val host = request.url?.host?.lowercase().orEmpty()
                            if (host.endsWith("spotify.com")) {
                                val headers = request.requestHeaders.orEmpty()
                                val ct = headers.entries.firstOrNull {
                                    it.key.equals("client-token", ignoreCase = true)
                                }?.value?.takeIf { it.isNotBlank() }
                                if (ct != null) latestClientToken = ct

                                val auth = headers.entries.firstOrNull {
                                    it.key.equals("authorization", ignoreCase = true)
                                }?.value
                                val bearer = auth?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
                                    ?.substringAfter(" ")
                                    ?.trim()
                                    ?.takeIf { it.length > 20 }
                                val spDc = extractSpDcCookie()
                                if (bearer != null && !spDc.isNullOrBlank()) {
                                    delivered = true
                                    post { onTokenCaptured(spDc, bearer, latestClientToken) }
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        if (!delivered && url?.contains("accounts.spotify.com/login") == true) {
                            delivered = true
                            post { onNeedManualLogin() }
                        }
                    }
                }
                loadUrl("https://open.spotify.com/")
            }
        },
        onRelease = { it.destroy() }
    )
}

private fun extractSpDcCookie(): String? {
    val raw = CookieManager.getInstance().getCookie("https://open.spotify.com") ?: return null
    return raw.split(";")
        .map { it.trim() }
        .firstOrNull { it.startsWith("sp_dc=") }
        ?.substringAfter("=")
        ?.takeIf { it.isNotBlank() }
}

private val ALLOWED_LOGIN_HOSTS = listOf(
    "spotify.com",
    "scdn.co",
    "google.com",
    "gstatic.com",
    "facebook.com",
    "apple.com"
)

private fun isAllowedSpotifyLoginHost(uri: Uri?): Boolean {
    if (uri?.scheme != "https") return false
    val host = uri.host?.lowercase() ?: return false
    return ALLOWED_LOGIN_HOSTS.any { host == it || host.endsWith(".$it") }
}
