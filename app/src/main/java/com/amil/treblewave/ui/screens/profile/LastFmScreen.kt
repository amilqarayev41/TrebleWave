package com.amil.treblewave.ui.screens.profile

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.lastfm.LastFmAuthManager
import com.amil.treblewave.data.lastfm.LastFmClient
import com.amil.treblewave.data.lastfm.LastFmPeriod
import com.amil.treblewave.data.lastfm.LastFmRankedAlbum
import com.amil.treblewave.data.lastfm.LastFmRankedArtist
import com.amil.treblewave.data.lastfm.LastFmRankedTrack
import com.amil.treblewave.data.lastfm.LastFmRecentTrack
import com.amil.treblewave.data.lastfm.LastFmScrobbler
import com.amil.treblewave.data.lastfm.LastFmSimilarArtist
import com.amil.treblewave.data.lastfm.LastFmSimilarTrack
import com.amil.treblewave.data.lastfm.LastFmUserInfo
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.media.PlayerConnection
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassSwitch
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.horizontalEdgeFade
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class LastFmMainTab(val label: String) {
    STATS("Stats"),
    DISCOVER("Discover"),
    SETTINGS("Scrobbling")
}

private enum class LastFmStatsSection(val label: String) {
    RECENT("Recent"),
    TOP_ARTISTS("Top Artists"),
    TOP_TRACKS("Top Tracks"),
    TOP_ALBUMS("Top Albums")
}

@Composable
fun LastFmScreen(
    authManager: LastFmAuthManager,
    client: LastFmClient,
    scrobbler: LastFmScrobbler,
    musicRepository: MusicRepository,
    playerConnection: PlayerConnection,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNowPlayingExpanded = LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded, onBack = onBack)

    val cs = MaterialTheme.colorScheme
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val backdrop = rememberLiquidGlassBackdropState()
    val floatingBottomInset = LocalFloatingBottomInset.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTop + 62.dp

    val config by authManager.state.collectAsStateWithLifecycle()
    val playerState by playerConnection.uiState.collectAsStateWithLifecycle()

    // Login form state
    var apiKeyInput by rememberSaveable { mutableStateOf(config.apiKey) }
    var apiSecretInput by rememberSaveable { mutableStateOf(config.apiSecret) }
    var usernameInput by rememberSaveable { mutableStateOf(config.username) }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Connected hub state
    var activeTab by rememberSaveable { mutableStateOf(LastFmMainTab.STATS) }
    var statsSection by rememberSaveable { mutableStateOf(LastFmStatsSection.RECENT) }
    var selectedPeriod by rememberSaveable { mutableStateOf(LastFmPeriod.MONTH_1) }
    var userInfo by remember { mutableStateOf<LastFmUserInfo?>(null) }
    var recentTracks by remember { mutableStateOf<List<LastFmRecentTrack>>(emptyList()) }
    var topArtists by remember { mutableStateOf<List<LastFmRankedArtist>>(emptyList()) }
    var topTracks by remember { mutableStateOf<List<LastFmRankedTrack>>(emptyList()) }
    var topAlbums by remember { mutableStateOf<List<LastFmRankedAlbum>>(emptyList()) }
    var isLoadingStats by remember { mutableStateOf(false) }
    var statsError by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableStateOf(0) }

    // Discovery state
    var selectedSeedArtist by rememberSaveable { mutableStateOf<String?>(null) }
    var similarArtists by remember { mutableStateOf<List<LastFmSimilarArtist>>(emptyList()) }
    var similarTracks by remember { mutableStateOf<List<LastFmSimilarTrack>>(emptyList()) }
    var discoverySeedLabel by remember { mutableStateOf<String?>(null) }
    var isLoadingDiscovery by remember { mutableStateOf(false) }
    var isFlushingQueue by remember { mutableStateOf(false) }
    var isResolvingPlay by remember { mutableStateOf(false) }

    fun playQueryInTrebleWave(query: String, label: String) {
        if (isResolvingPlay) return
        isResolvingPlay = true
        scope.launch {
            val res = musicRepository.searchTracks(query)
            isResolvingPlay = false
            res.fold(
                onSuccess = { tracks ->
                    if (tracks.isNotEmpty()) {
                        playerConnection.playTrack(tracks.first(), tracks.take(25))
                        Toast.makeText(context, "Playing $label", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "No matching stream found for $label", Toast.LENGTH_SHORT).show()
                    }
                },
                onFailure = {
                    Toast.makeText(context, "Could not load $label", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    // Load stats whenever connected, period changes, or user refreshes
    LaunchedEffect(config.isConnected, selectedPeriod, refreshNonce) {
        if (!config.isConnected) return@LaunchedEffect
        isLoadingStats = true
        statsError = null
        val infoDeferred = async { client.fetchUserInfo(config) }
        val recentDeferred = async { client.fetchRecentTracks(config, limit = 30) }
        val artistsDeferred = async { client.fetchTopArtists(config, selectedPeriod, limit = 25) }
        val tracksDeferred = async { client.fetchTopTracks(config, selectedPeriod, limit = 25) }
        val albumsDeferred = async { client.fetchTopAlbums(config, selectedPeriod, limit = 25) }

        val infoRes = infoDeferred.await()
        val recentRes = recentDeferred.await()
        val artistsRes = artistsDeferred.await()
        val tracksRes = tracksDeferred.await()
        val albumsRes = albumsDeferred.await()

        infoRes.getOrNull()?.let { userInfo = it }
        recentRes.getOrNull()?.let { recentTracks = it }
        artistsRes.getOrNull()?.let { topArtists = it }
        tracksRes.getOrNull()?.let { topTracks = it }
        albumsRes.getOrNull()?.let { topAlbums = it }

        if (infoRes.isFailure && recentRes.isFailure && artistsRes.isFailure) {
            statsError = infoRes.exceptionOrNull()?.localizedMessage ?: "Failed to load Last.fm stats"
        }
        isLoadingStats = false
    }

    // Load Discovery recommendations whenever Discover tab opens or seed changes
    val currentPlayingTrack = playerState.currentTrack
    val resolvedSeedArtist = selectedSeedArtist
        ?: currentPlayingTrack?.cleanArtist?.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", true) }
        ?: topArtists.firstOrNull()?.name
        ?: recentTracks.firstOrNull()?.artist
    val resolvedSeedTrack = if (selectedSeedArtist == null && currentPlayingTrack != null) {
        currentPlayingTrack.cleanArtist to currentPlayingTrack.title
    } else if (selectedSeedArtist == null) {
        recentTracks.firstOrNull()?.let { it.artist to it.title }
            ?: topTracks.firstOrNull()?.let { it.artist to it.title }
    } else {
        topTracks.firstOrNull { it.artist.equals(selectedSeedArtist, ignoreCase = true) }
            ?.let { it.artist to it.title }
            ?: recentTracks.firstOrNull { it.artist.equals(selectedSeedArtist, ignoreCase = true) }
                ?.let { it.artist to it.title }
    }

    LaunchedEffect(config.isConnected, activeTab, resolvedSeedArtist, resolvedSeedTrack, refreshNonce) {
        if (!config.isConnected || activeTab != LastFmMainTab.DISCOVER) return@LaunchedEffect
        val artistSeed = resolvedSeedArtist ?: return@LaunchedEffect
        isLoadingDiscovery = true
        discoverySeedLabel = artistSeed
        val simArtistsDef = async { client.fetchSimilarArtists(config, artistSeed, limit = 16) }
        val simTracksDef = async {
            val pair = resolvedSeedTrack
            if (pair != null) {
                client.fetchSimilarTracks(config, pair.first, pair.second, limit = 16)
            } else {
                Result.success(emptyList())
            }
        }
        similarArtists = simArtistsDef.await().getOrDefault(emptyList())
        similarTracks = simTracksDef.await().getOrDefault(emptyList())
        isLoadingDiscovery = false
    }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val blurRampPx = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val scrollBlurStrength = (scrollState.value.toFloat() / blurRampPx).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .captureLiquidGlassBackdrop(backdrop, enabled = liquidGlass || progressiveBlurTopBar)
                .verticalScroll(scrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarClearance + 8.dp,
                    bottom = floatingBottomInset + 28.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scrollable Page Title (scrolls away cleanly; ONLY top-left Back button stays pinned)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Last.fm",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Text(
                        text = if (config.isConnected) {
                            "Scrobbling, listening stats & music discovery"
                        } else {
                            "Connect your Last.fm account for scrobbling & stats"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (config.isConnected) {
                    LiquidGlassActionPillButton(
                        onClick = { refreshNonce++ },
                        height = 36.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        contentColor = cs.primary
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Refresh,
                            contentDescription = "Refresh",
                            tint = cs.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Refresh",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary
                        )
                    }
                }
            }

            if (!config.isConnected) {
                // --- Connect Last.fm Setup Card ---
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Connect Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Enter your Last.fm API credentials and account login. Your password is used once over HTTPS to obtain a session key and is never saved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )

                        Surface(
                            shape = CircleShape,
                            color = cs.surfaceContainerHigh,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.38f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(LastFmClient.API_CREATE_URL))
                                        )
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Link,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Create Free Last.fm API Key",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.primary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it; authError = null },
                            label = { Text("API Key") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiSecretInput,
                            onValueChange = { apiSecretInput = it; authError = null },
                            label = { Text("Shared Secret") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = { usernameInput = it; authError = null },
                            label = { Text("Last.fm Username") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it; authError = null },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                TextButton(onClick = { showPassword = !showPassword }) {
                                    Text(
                                        text = if (showPassword) "Hide" else "Show",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (authError != null) {
                            Text(
                                text = authError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.error
                            )
                        }

                        val canSubmit = !isSigningIn &&
                            apiKeyInput.isNotBlank() &&
                            apiSecretInput.isNotBlank() &&
                            usernameInput.isNotBlank() &&
                            passwordInput.isNotBlank()

                        Surface(
                            shape = CircleShape,
                            color = if (canSubmit) cs.primaryContainer else cs.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (canSubmit) cs.primary.copy(alpha = 0.28f) else cs.outlineVariant.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .clickable(enabled = canSubmit) {
                                    isSigningIn = true
                                    authError = null
                                    scope.launch {
                                        val res = client.authenticateMobileSession(
                                            apiKey = apiKeyInput,
                                            apiSecret = apiSecretInput,
                                            username = usernameInput,
                                            password = passwordInput
                                        )
                                        isSigningIn = false
                                        res.fold(
                                            onSuccess = { session ->
                                                authManager.saveSession(
                                                    apiKey = apiKeyInput,
                                                    apiSecret = apiSecretInput,
                                                    username = session.username,
                                                    sessionKey = session.sessionKey
                                                )
                                                passwordInput = ""
                                                Toast.makeText(
                                                    context,
                                                    "Connected to Last.fm as ${session.username}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onFailure = { err ->
                                                authError = err.localizedMessage ?: "Sign-in failed"
                                            }
                                        )
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 13.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = cs.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = if (isSigningIn) "Connecting..." else "Connect Last.fm",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (canSubmit) cs.onPrimaryContainer else cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                // --- Connected Last.fm Hub ---
                // 1. Profile Overview Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!userInfo?.avatarUrl.isNullOrBlank()) {
                                ArtworkImage(
                                    videoId = null,
                                    thumbnailUrl = userInfo?.avatarUrl,
                                    contentDescription = config.username,
                                    cornerRadius = 26.dp,
                                    targetSizePx = 200,
                                    placeholderIcon = MaterialSymbolsRounded.AccountCircleFilled,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(cs.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                                        contentDescription = null,
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = userInfo?.username ?: config.username,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val regLabel = userInfo?.registeredEpochSec?.let { sec ->
                                    val year = SimpleDateFormat("yyyy", Locale.US).format(Date(sec * 1000L))
                                    "Scrobbling since $year"
                                } ?: if (config.scrobbleEnabled) "Scrobbling active" else "Scrobbling paused"
                                Text(
                                    text = regLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = {
                                    authManager.disconnect()
                                    userInfo = null
                                    recentTracks = emptyList()
                                    topArtists = emptyList()
                                    topTracks = emptyList()
                                    topAlbums = emptyList()
                                    similarArtists = emptyList()
                                    similarTracks = emptyList()
                                }
                            ) {
                                Text("Disconnect", color = cs.error)
                            }
                        }

                        // Compact Metric Counters
                        val fmt = remember { NumberFormat.getIntegerInstance() }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LastFmStatPill(
                                label = "Scrobbles",
                                value = userInfo?.playCount?.let { fmt.format(it) } ?: "—",
                                modifier = Modifier.weight(1f)
                            )
                            LastFmStatPill(
                                label = "Artists",
                                value = userInfo?.artistCount?.takeIf { it > 0 }?.let { fmt.format(it) }
                                    ?: topArtists.size.takeIf { it > 0 }?.toString()
                                    ?: "—",
                                modifier = Modifier.weight(1f)
                            )
                            LastFmStatPill(
                                label = "Queued",
                                value = config.pendingScrobbles.size.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 2. Segmented Tab Switcher (Stats | Discover | Scrobbling)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.34f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LastFmMainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (selected) cs.primaryContainer else Color.Transparent)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                1.dp,
                                                cs.primary.copy(alpha = 0.25f),
                                                CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { activeTab = tab }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                when (activeTab) {
                    LastFmMainTab.STATS -> {
                        // Section Chips (Recent | Top Artists | Top Tracks | Top Albums)
                        val sectionScroll = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalEdgeFade(sectionScroll)
                                .horizontalScroll(sectionScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LastFmStatsSection.entries.forEach { sec ->
                                LastFmFilterPill(
                                    label = sec.label,
                                    selected = statsSection == sec,
                                    onClick = { statsSection = sec }
                                )
                            }
                        }

                        // Period Selector (for Top Artists / Tracks / Albums)
                        if (statsSection != LastFmStatsSection.RECENT) {
                            val periodScroll = rememberScrollState()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalEdgeFade(periodScroll)
                                    .horizontalScroll(periodScroll),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LastFmPeriod.entries.forEach { period ->
                                    LastFmFilterPill(
                                        label = period.label,
                                        selected = selectedPeriod == period,
                                        onClick = { selectedPeriod = period }
                                    )
                                }
                            }
                        }

                        if (isLoadingStats && recentTracks.isEmpty() && topArtists.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        } else if (statsError != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = cs.errorContainer
                            ) {
                                Text(
                                    text = statsError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainerLow,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    when (statsSection) {
                                        LastFmStatsSection.RECENT -> {
                                            if (recentTracks.isEmpty()) {
                                                LastFmEmptyBlock("No recent scrobbles found yet.")
                                            } else {
                                                recentTracks.forEachIndexed { idx, item ->
                                                    if (idx > 0) {
                                                        HorizontalDivider(
                                                            color = cs.outlineVariant.copy(alpha = 0.22f),
                                                            modifier = Modifier.padding(horizontal = 16.dp)
                                                        )
                                                    }
                                                    LastFmMediaRow(
                                                        leadingBadge = if (item.isNowPlaying) "NOW" else null,
                                                        title = item.title,
                                                        subtitle = item.artist,
                                                        trailingLabel = if (item.isNowPlaying) {
                                                            "Playing"
                                                        } else {
                                                            item.playedAtEpochSec?.let(::formatRelativeTime).orEmpty()
                                                        },
                                                        imageUrl = item.imageUrl,
                                                        ratio = null,
                                                        onClick = {
                                                            playQueryInTrebleWave(
                                                                "${item.title} ${item.artist}",
                                                                item.title
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        LastFmStatsSection.TOP_ARTISTS -> {
                                            val maxPlays = topArtists.maxOfOrNull { it.playCount }?.coerceAtLeast(1L) ?: 1L
                                            if (topArtists.isEmpty()) {
                                                LastFmEmptyBlock("No top artists for ${selectedPeriod.label}.")
                                            } else {
                                                topArtists.forEachIndexed { idx, artist ->
                                                    if (idx > 0) {
                                                        HorizontalDivider(
                                                            color = cs.outlineVariant.copy(alpha = 0.22f),
                                                            modifier = Modifier.padding(horizontal = 16.dp)
                                                        )
                                                    }
                                                    LastFmMediaRow(
                                                        leadingBadge = "#${artist.rank}",
                                                        title = artist.name,
                                                        subtitle = "${artist.playCount} plays",
                                                        trailingLabel = null,
                                                        imageUrl = artist.imageUrl,
                                                        ratio = artist.playCount.toFloat() / maxPlays.toFloat(),
                                                        onClick = {
                                                            playQueryInTrebleWave(artist.name, artist.name)
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        LastFmStatsSection.TOP_TRACKS -> {
                                            val maxPlays = topTracks.maxOfOrNull { it.playCount }?.coerceAtLeast(1L) ?: 1L
                                            if (topTracks.isEmpty()) {
                                                LastFmEmptyBlock("No top tracks for ${selectedPeriod.label}.")
                                            } else {
                                                topTracks.forEachIndexed { idx, track ->
                                                    if (idx > 0) {
                                                        HorizontalDivider(
                                                            color = cs.outlineVariant.copy(alpha = 0.22f),
                                                            modifier = Modifier.padding(horizontal = 16.dp)
                                                        )
                                                    }
                                                    LastFmMediaRow(
                                                        leadingBadge = "#${track.rank}",
                                                        title = track.title,
                                                        subtitle = track.artist,
                                                        trailingLabel = "${track.playCount} plays",
                                                        imageUrl = track.imageUrl,
                                                        ratio = track.playCount.toFloat() / maxPlays.toFloat(),
                                                        onClick = {
                                                            playQueryInTrebleWave(
                                                                "${track.title} ${track.artist}",
                                                                track.title
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        LastFmStatsSection.TOP_ALBUMS -> {
                                            val maxPlays = topAlbums.maxOfOrNull { it.playCount }?.coerceAtLeast(1L) ?: 1L
                                            if (topAlbums.isEmpty()) {
                                                LastFmEmptyBlock("No top albums for ${selectedPeriod.label}.")
                                            } else {
                                                topAlbums.forEachIndexed { idx, album ->
                                                    if (idx > 0) {
                                                        HorizontalDivider(
                                                            color = cs.outlineVariant.copy(alpha = 0.22f),
                                                            modifier = Modifier.padding(horizontal = 16.dp)
                                                        )
                                                    }
                                                    LastFmMediaRow(
                                                        leadingBadge = "#${album.rank}",
                                                        title = album.title,
                                                        subtitle = album.artist,
                                                        trailingLabel = "${album.playCount} plays",
                                                        imageUrl = album.imageUrl,
                                                        ratio = album.playCount.toFloat() / maxPlays.toFloat(),
                                                        onClick = {
                                                            playQueryInTrebleWave(
                                                                "${album.title} ${album.artist}",
                                                                album.title
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    LastFmMainTab.DISCOVER -> {
                        // Seed selector pills from Top Artists + Auto (Now Playing / Recent)
                        val seedArtists = remember(topArtists) { topArtists.take(8).map { it.name } }
                        val seedScroll = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalEdgeFade(seedScroll)
                                .horizontalScroll(seedScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LastFmFilterPill(
                                label = "Auto Seed",
                                selected = selectedSeedArtist == null,
                                onClick = { selectedSeedArtist = null }
                            )
                            seedArtists.forEach { artistName ->
                                LastFmFilterPill(
                                    label = artistName,
                                    selected = selectedSeedArtist == artistName,
                                    onClick = { selectedSeedArtist = artistName }
                                )
                            }
                        }

                        if (isLoadingDiscovery) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        } else {
                            // Similar Tracks Discovery Card
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainerLow,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Similar Tracks${resolvedSeedTrack?.let { " • ${it.second}" }.orEmpty()}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                    )
                                    if (similarTracks.isEmpty()) {
                                        LastFmEmptyBlock("Play or scrobble a track to discover similar songs.")
                                    } else {
                                        similarTracks.forEachIndexed { idx, rec ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    color = cs.outlineVariant.copy(alpha = 0.22f),
                                                    modifier = Modifier.padding(horizontal = 16.dp)
                                                )
                                            }
                                            val pct = (rec.matchScore * 100f).roundToInt().coerceIn(1, 100)
                                            LastFmMediaRow(
                                                leadingBadge = null,
                                                title = rec.title,
                                                subtitle = rec.artist,
                                                trailingLabel = "$pct% match",
                                                imageUrl = rec.imageUrl,
                                                ratio = rec.matchScore,
                                                onClick = {
                                                    playQueryInTrebleWave(
                                                        "${rec.title} ${rec.artist}",
                                                        rec.title
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Similar Artists Discovery Card
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainerLow,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Similar Artists${discoverySeedLabel?.let { " • $it" }.orEmpty()}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                    )
                                    if (similarArtists.isEmpty()) {
                                        LastFmEmptyBlock("No similar artist recommendations available yet.")
                                    } else {
                                        similarArtists.forEachIndexed { idx, rec ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    color = cs.outlineVariant.copy(alpha = 0.22f),
                                                    modifier = Modifier.padding(horizontal = 16.dp)
                                                )
                                            }
                                            val pct = (rec.matchScore * 100f).roundToInt().coerceIn(1, 100)
                                            LastFmMediaRow(
                                                leadingBadge = null,
                                                title = rec.name,
                                                subtitle = "Tap to play top songs",
                                                trailingLabel = "$pct% match",
                                                imageUrl = rec.imageUrl,
                                                ratio = rec.matchScore,
                                                onClick = {
                                                    playQueryInTrebleWave(rec.name, rec.name)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    LastFmMainTab.SETTINGS -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = cs.surfaceContainerLow,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LastFmToggleRow(
                                    title = strings.lastFmHomeRecsTitle,
                                    subtitle = strings.lastFmHomeRecsSubtitle,
                                    checked = config.homeRecommendationsEnabled,
                                    onCheckedChange = authManager::setHomeRecommendationsEnabled
                                )
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.24f))
                                LastFmToggleRow(
                                    title = "Enable Scrobbling",
                                    subtitle = "Log listened songs automatically to your Last.fm profile",
                                    checked = config.scrobbleEnabled,
                                    onCheckedChange = authManager::setScrobbleEnabled
                                )
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.24f))
                                LastFmToggleRow(
                                    title = "Send \"Now Playing\"",
                                    subtitle = "Show what you're currently listening to live on Last.fm",
                                    checked = config.nowPlayingEnabled,
                                    onCheckedChange = authManager::setNowPlayingEnabled
                                )
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.24f))
                                LastFmToggleRow(
                                    title = "Sync Loved Tracks",
                                    subtitle = "Automatically love or unlove songs on Last.fm when you tap the heart",
                                    checked = config.loveSyncEnabled,
                                    onCheckedChange = authManager::setLoveSyncEnabled
                                )
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.24f))

                                // Scrobble Threshold Slider (30% .. 90%)
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Scrobble Threshold",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = cs.onSurface
                                            )
                                            Text(
                                                text = "Submit scrobble after ${config.scrobbleThresholdPercent}% played (or 4 min)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = cs.primaryContainer
                                        ) {
                                            Text(
                                                text = "${config.scrobbleThresholdPercent}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Slider(
                                        value = config.scrobbleThresholdPercent.toFloat(),
                                        onValueChange = { raw ->
                                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(30, 90)
                                            authManager.setScrobbleThresholdPercent(snapped)
                                        },
                                        valueRange = 30f..90f,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.24f))

                                // Offline Scrobble Queue Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Offline Scrobble Queue",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = cs.onSurface
                                        )
                                        Text(
                                            text = if (config.pendingScrobbles.isEmpty()) {
                                                "All listens are synced"
                                            } else {
                                                "${config.pendingScrobbles.size} pending scrobble(s) waiting to sync"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    if (config.pendingScrobbles.isNotEmpty()) {
                                        LiquidGlassActionPillButton(
                                            onClick = {
                                                if (isFlushingQueue) return@LiquidGlassActionPillButton
                                                isFlushingQueue = true
                                                scope.launch {
                                                    val res = scrobbler.flushPendingScrobbles()
                                                    isFlushingQueue = false
                                                    res.fold(
                                                        onSuccess = { count ->
                                                            Toast.makeText(
                                                                context,
                                                                "Synced $count scrobble(s) to Last.fm",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                            refreshNonce++
                                                        },
                                                        onFailure = { err ->
                                                            Toast.makeText(
                                                                context,
                                                                err.localizedMessage ?: "Sync failed",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    )
                                                }
                                            },
                                            height = 36.dp,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                            contentColor = cs.primary
                                        ) {
                                            Text(
                                                text = if (isFlushingQueue) "Syncing..." else "Sync Now",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = cs.primary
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

        // Pure Progressive Blur Top App Bar (ONLY top-left Back button stays pinned)
        ProgressiveBlurTopBarOverlay(
            backdrop = backdrop,
            enabled = progressiveBlurTopBar,
            solidFallbackColor = Color.Transparent,
            extraFadeHeight = 28.dp,
            blurRadius = 28.dp,
            blurStrength = if (progressiveBlurTopBar) scrollBlurStrength else 1f,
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
                            if (liquidGlass) {
                                Modifier.liquidGlassPill(
                                    shape = CircleShape,
                                    fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDark),
                                    isDark = isDark,
                                    backdrop = backdrop,
                                    cornerRadius = 21.dp,
                                    tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDark)
                                )
                            } else {
                                Modifier.clip(CircleShape)
                            }
                        )
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.ArrowBack,
                        contentDescription = "Back",
                        tint = if (isDark) Color.White else Color(0xFF111111),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LastFmStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainerHigh.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LastFmFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false
            )
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = cs.surfaceContainerLow,
            labelColor = cs.onSurfaceVariant,
            selectedContainerColor = cs.primaryContainer,
            selectedLabelColor = cs.onPrimaryContainer
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = cs.outlineVariant.copy(alpha = 0.50f),
            selectedBorderColor = Color.Transparent
        )
    )
}

@Composable
private fun LastFmMediaRow(
    leadingBadge: String?,
    title: String,
    subtitle: String,
    trailingLabel: String?,
    imageUrl: String?,
    ratio: Float?,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!imageUrl.isNullOrBlank()) {
                ArtworkImage(
                    videoId = null,
                    thumbnailUrl = imageUrl,
                    contentDescription = title,
                    cornerRadius = 10.dp,
                    targetSizePx = 160,
                    placeholderIcon = MaterialSymbolsRounded.MusicNote,
                    modifier = Modifier.size(42.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cs.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    if (!leadingBadge.isNullOrBlank()) {
                        Text(
                            text = leadingBadge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                    } else {
                        Icon(
                            imageVector = MaterialSymbolsRounded.MusicNote,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!trailingLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (leadingBadge == "NOW") cs.primary else cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        if (ratio != null && ratio > 0f) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHighest.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio.coerceIn(0.04f, 1f))
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.78f))
                )
            }
        }
    }
}

@Composable
private fun LastFmToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
        LiquidGlassSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LastFmEmptyBlock(message: String) {
    val cs = MaterialTheme.colorScheme
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 18.dp)
    )
}

private fun formatRelativeTime(epochSec: Long): String {
    val diffSec = ((System.currentTimeMillis() / 1000L) - epochSec).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        diffSec < 604_800L -> "${diffSec / 86_400L}d ago"
        else -> SimpleDateFormat("MMM d", Locale.US).format(Date(epochSec * 1000L))
    }
}
