package com.amil.treblewave.ui.screens.profile

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.local.LocalAudioScanner
import com.amil.treblewave.data.preferences.AppAppearanceMode
import com.amil.treblewave.data.preferences.AppLanguage
import com.amil.treblewave.data.preferences.AudioQuality
import com.amil.treblewave.data.preferences.NowPlayingBackgroundStyle
import com.amil.treblewave.data.preferences.PlayNextOrder
import com.amil.treblewave.data.preferences.ThemeMode
import com.amil.treblewave.data.preferences.UserSettings
import com.amil.treblewave.data.repository.StorageBreakdown
import com.amil.treblewave.data.spotify.SpotifyAuthState
import com.amil.treblewave.data.update.AppUpdateUiState
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.screens.auth.WebViewLoginView
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassSwitch
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.TrebleWaveColors
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsGroup {
    APPEARANCE_LANGUAGE,
    AUDIO_PLAYBACK,
    DOWNLOADS_STORAGE,
    LOCAL_FILES,
    SYSTEM_UPDATES
}

private enum class SettingsPickerDialog {
    WIFI_QUALITY,
    MOBILE_QUALITY,
    DOWNLOAD_QUALITY,
    PLAY_NEXT_ORDER,
    THEME_MODE,
    NOW_PLAYING_BG_STYLE,
    APP_LANGUAGE
}

private enum class ClearCacheConfirmTarget {
    AUDIO_CACHE,
    IMAGE_CACHE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    appContainer: AppContainer,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val floatingBottomInset = LocalFloatingBottomInset.current
    val strings = LocalAppStrings.current
    val scrollState = rememberScrollState()

    val authManager = appContainer.authManager
    val musicRepository = appContainer.musicRepository
    val downloadRepository = appContainer.downloadRepository
    val appPreferences = appContainer.appPreferences
    val streamResolver = appContainer.streamResolver
    val spotifyAuthManager = appContainer.spotifyAuthManager
    val spotifyClient = appContainer.spotifyClient
    val spotifyTransferManager = appContainer.spotifyTransferManager

    val authState by authManager.authState.collectAsStateWithLifecycle()
    val settings by appPreferences.settings.collectAsStateWithLifecycle()
    val storageBreakdown by downloadRepository.storageBreakdown.collectAsStateWithLifecycle()
    val spotifyAuthState by spotifyAuthManager.authState.collectAsStateWithLifecycle()

    var showWebViewLogin by remember { mutableStateOf(false) }
    var switchAccountMode by remember { mutableStateOf(false) }
    var showEqualizerScreen by remember { mutableStateOf(false) }
    var showSpotifyScreen by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val parsedDir = LocalAudioScanner.parseTreeUriToDirectoryPath(treeUri)
            if (parsedDir != null) {
                appPreferences.addLocalAudioDirectory(parsedDir)
                Toast.makeText(
                    context,
                    "Added folder: ${LocalAudioScanner.formatDirectoryDisplayName(parsedDir)}",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(context, "Could not read selected folder path", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var activeSettingsGroup by remember { mutableStateOf<SettingsGroup?>(null) }
    var activePickerDialog by remember { mutableStateOf<SettingsPickerDialog?>(null) }
    var clearCacheTarget by remember { mutableStateOf<ClearCacheConfirmTarget?>(null) }
    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current

    BackHandler(
        enabled = activeSettingsGroup != null &&
            !showEqualizerScreen &&
            !showSpotifyScreen &&
            !showWebViewLogin &&
            !isNowPlayingExpanded
    ) {
        activeSettingsGroup = null
    }

    LaunchedEffect(retapTrigger) {
        if (retapTrigger > 0) {
            activeSettingsGroup = null
            showEqualizerScreen = false
            showWebViewLogin = false
            showSpotifyScreen = false
            scrollState.animateScrollTo(0)
        }
    }

    // Refresh real storage usage & account avatar/handle whenever Profile tab opens
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            downloadRepository.refreshCacheSize()
        }
        if (authManager.isSignedIn) {
            val signedIn = authManager.authState.value as? AuthState.SignedIn
            if (signedIn?.avatarUrl.isNullOrBlank()) {
                runCatching { musicRepository.fetchAccountProfile() }
            }
        }
    }

    fun onLoginCookieCaptured(cookie: String) {
        val saved = authManager.saveCredentials(cookie)
        if (!saved) {
            statusFeedback = "Cookie missing SAPISID / __Secure-3PAPISID."
            return
        }
        showWebViewLogin = false
        switchAccountMode = false
        streamResolver.clearStreamUrlCache()
        isSyncing = true
        statusFeedback = strings.actionSyncing

        scope.launch {
            val accountName = musicRepository.fetchAccountProfile()
                .getOrDefault("YouTube Music Account")
            val syncResult = musicRepository.syncLibrary()
            isSyncing = false
            statusFeedback = syncResult.fold(
                onSuccess = { summary ->
                    "$accountName • ${summary.likedSongsCount} ${strings.labelLikedUnit}, " +
                        "${summary.playlistsCount} ${strings.tabPlaylists.lowercase()}, " +
                        "${summary.albumsCount} ${strings.tabAlbums.lowercase()}"
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    "$accountName (${err.localizedMessage ?: "Sync error"})"
                }
            )
        }
    }

    if (showWebViewLogin) {
        WebViewLoginView(
            onCookieCaptured = ::onLoginCookieCaptured,
            onDismiss = {
                showWebViewLogin = false
                switchAccountMode = false
            },
            switchAccount = switchAccountMode,
            modifier = modifier
        )
        return
    }

    if (showEqualizerScreen) {
        EqualizerScreen(
            appPreferences = appPreferences,
            onBack = { showEqualizerScreen = false },
            modifier = modifier
        )
        return
    }

    if (showSpotifyScreen) {
        SpotifyTransferScreen(
            spotifyAuthManager = spotifyAuthManager,
            spotifyClient = spotifyClient,
            spotifyTransferManager = spotifyTransferManager,
            isYtmSignedIn = authState is AuthState.SignedIn,
            onBack = { showSpotifyScreen = false },
            modifier = modifier
        )
        return
    }

    val isDarkProfile = LocalIsDarkTheme.current

    fun localizedQualityLabel(quality: AudioQuality): String = when (quality) {
        AudioQuality.HIGH -> strings.qualityHigh
        AudioQuality.MEDIUM -> strings.qualityMedium
        AudioQuality.LOW -> strings.qualityLow
    }

    fun localizedThemeLabel(mode: ThemeMode): String = if (isDarkProfile) {
        when (mode) {
            ThemeMode.DYNAMIC_YOU -> strings.themeMaterialYou
            ThemeMode.PURE_BLACK -> strings.themePureBlack
            ThemeMode.DARK_GREY -> strings.themeDarkGrey
            else -> mode.label
        }
    } else {
        when (mode) {
            ThemeMode.DYNAMIC_YOU -> strings.themeMaterialYou
            ThemeMode.PURE_BLACK -> "Crisp Monochrome"
            ThemeMode.DARK_GREY -> "Neutral Light"
            else -> mode.label
        }
    }

    fun localizedThemeSubtitle(mode: ThemeMode): String = if (isDarkProfile) {
        when (mode) {
            ThemeMode.DYNAMIC_YOU -> strings.themeMaterialYouSub
            ThemeMode.PURE_BLACK -> strings.themePureBlackSub
            ThemeMode.DARK_GREY -> strings.themeDarkGreySub
            else -> mode.subtitle
        }
    } else {
        when (mode) {
            ThemeMode.DYNAMIC_YOU -> strings.themeMaterialYouSub
            ThemeMode.PURE_BLACK -> "Clean light surfaces with crisp high-contrast accents"
            ThemeMode.DARK_GREY -> "Cool #F2F2F7 canvas with crisp white cards"
            ThemeMode.MIDNIGHT_BLUE -> "Light ocean-tinted surfaces with crisp sapphire accents"
            ThemeMode.DEEP_EMERALD -> "Light sage-tinted surfaces with fresh emerald accents"
            ThemeMode.ROYAL_AMETHYST -> "Light lavender-tinted surfaces with royal violet accents"
            ThemeMode.CRIMSON_VELVET -> "Light rose-tinted surfaces with refined crimson accents"
            ThemeMode.AMBER_ESPRESSO -> "Warm cream-tinted surfaces with golden amber accents"
            ThemeMode.NORD_FROST -> "Cool frost-tinted surfaces with Arctic blue accents"
        }
    }

    fun localizedBgStyleLabel(style: NowPlayingBackgroundStyle): String = when (style) {
        NowPlayingBackgroundStyle.DEFAULT -> strings.nowPlayingBgDefault
        NowPlayingBackgroundStyle.SIMPLE -> strings.nowPlayingBgSimple
    }

    fun localizedBgStyleSubtitle(style: NowPlayingBackgroundStyle): String = when (style) {
        NowPlayingBackgroundStyle.DEFAULT -> strings.nowPlayingBgDefaultSub
        NowPlayingBackgroundStyle.SIMPLE -> strings.nowPlayingBgSimpleSub
    }

    fun localizedAppearanceLabel(mode: AppAppearanceMode): String = when (mode) {
        AppAppearanceMode.SYSTEM -> strings.appearanceSystem
        AppAppearanceMode.DARK -> strings.appearanceDark
        AppAppearanceMode.LIGHT -> strings.appearanceLight
    }

    // --- Picker Dialogs ---
    when (activePickerDialog) {
        SettingsPickerDialog.WIFI_QUALITY -> {
            OptionPickerModal(
                title = strings.wifiQualityTitle,
                options = AudioQuality.entries.map { Triple(it, localizedQualityLabel(it), it.subtitle) },
                selected = settings.wifiQuality,
                closeLabel = strings.actionClose,
                onSelect = { quality ->
                    appPreferences.setWifiQuality(quality)
                    streamResolver.clearStreamUrlCache()
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.MOBILE_QUALITY -> {
            OptionPickerModal(
                title = strings.mobileQualityTitle,
                options = AudioQuality.entries.map { Triple(it, localizedQualityLabel(it), it.subtitle) },
                selected = settings.mobileQuality,
                closeLabel = strings.actionClose,
                onSelect = { quality ->
                    appPreferences.setMobileQuality(quality)
                    streamResolver.clearStreamUrlCache()
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.DOWNLOAD_QUALITY -> {
            OptionPickerModal(
                title = strings.downloadQualityTitle,
                options = AudioQuality.entries.map { Triple(it, localizedQualityLabel(it), it.subtitle) },
                selected = settings.downloadQuality,
                closeLabel = strings.actionClose,
                onSelect = { quality ->
                    appPreferences.setDownloadQuality(quality)
                    streamResolver.clearStreamUrlCache()
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.PLAY_NEXT_ORDER -> {
            OptionPickerModal(
                title = "Play Next Order",
                options = PlayNextOrder.entries.map { Triple(it, it.label, it.subtitle) },
                selected = settings.playNextOrder,
                closeLabel = strings.actionClose,
                onSelect = { order ->
                    appPreferences.setPlayNextOrder(order)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.THEME_MODE -> {
            ThemePickerModal(
                title = strings.themeModeTitle,
                selected = settings.themeMode,
                labelProvider = ::localizedThemeLabel,
                subtitleProvider = ::localizedThemeSubtitle,
                closeLabel = strings.actionClose,
                onSelect = { mode ->
                    appPreferences.setThemeMode(mode)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.NOW_PLAYING_BG_STYLE -> {
            OptionPickerModal(
                title = strings.nowPlayingBgTitle,
                options = NowPlayingBackgroundStyle.entries.map {
                    Triple(it, localizedBgStyleLabel(it), localizedBgStyleSubtitle(it))
                },
                selected = settings.nowPlayingBackgroundStyle,
                closeLabel = strings.actionClose,
                onSelect = { style ->
                    appPreferences.setNowPlayingBackgroundStyle(style)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.APP_LANGUAGE -> {
            val detectedLang = AppLanguage.resolveEffective(AppLanguage.SYSTEM)
            OptionPickerModal(
                title = strings.appLanguageTitle,
                options = AppLanguage.entries.map { lang ->
                    if (lang == AppLanguage.SYSTEM) {
                        Triple(
                            lang,
                            strings.systemDefaultLanguage,
                            "Auto (${detectedLang.nativeName})"
                        )
                    } else {
                        Triple(lang, lang.nativeName, lang.englishName)
                    }
                },
                selected = settings.appLanguage,
                closeLabel = strings.actionClose,
                onSelect = { lang ->
                    appPreferences.setAppLanguage(lang)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        null -> Unit
    }

    // --- Clear Cache Confirmation Dialogs ---
    clearCacheTarget?.let { target ->
        val isAudio = target == ClearCacheConfirmTarget.AUDIO_CACHE
        OpaqueModalDialog(
            title = if (isAudio) strings.clearAudioDialogTitle else strings.clearImageDialogTitle,
            onDismissRequest = { clearCacheTarget = null },
            content = {
                Text(
                    text = if (isAudio) {
                        "This will free ${formatStorageBytes(storageBreakdown.audioCacheBytes)} of temporarily cached streams. Your permanent Offline Downloads will NOT be deleted."
                    } else {
                        "This will free ${formatStorageBytes(storageBreakdown.imageCacheBytes)} of cached remote thumbnails. Your permanent Offline Downloads and offline cover art will NOT be deleted."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            },
            actions = {
                TextButton(onClick = { clearCacheTarget = null }) {
                    Text(strings.actionCancel, color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = {
                        clearCacheTarget = null
                        if (isAudio) {
                            downloadRepository.clearAudioCache {
                                scope.launch(Dispatchers.Main) {
                                    Toast.makeText(context, "Audio cache cleared", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } else {
                            downloadRepository.clearImageCache {
                                scope.launch(Dispatchers.Main) {
                                    Toast.makeText(context, "Image cache cleared", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        text = strings.actionClear,
                        color = cs.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    // --- Redesigned Grouped Profile & Settings UI ---
    val liquidGlassProfile = LocalLiquidGlassEnabled.current
    val progressiveBlurTopBar = LocalProgressiveBlurTopBarEnabled.current
    val profileBackdrop = rememberLiquidGlassBackdropState()
    val density = LocalDensity.current
    val blurRampPx = with(density) { 28.dp.toPx() }.coerceAtLeast(1f)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarClearance = statusBarTopPadding + 62.dp
    val updateState by appContainer.appUpdateManager.state.collectAsStateWithLifecycle()
    val installedVersion = appContainer.appUpdateManager.currentVersionName

    AnimatedContent(
        targetState = activeSettingsGroup,
        transitionSpec = {
            fadeIn(tween(180)).togetherWith(fadeOut(tween(130)))
        },
        modifier = modifier
            .fillMaxSize()
            .background(cs.background),
        label = "settings_group_transition"
    ) { selectedGroup ->
        if (selectedGroup == null) {
            // Main Hub: Profile Card at top + Grouped Settings Categories below
            val hubBlurStrength = (scrollState.value.toFloat() / blurRampPx).coerceIn(0f, 1f)
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureLiquidGlassBackdrop(profileBackdrop, enabled = liquidGlassProfile || progressiveBlurTopBar)
                        .verticalScroll(scrollState)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = topBarClearance + 10.dp,
                            bottom = floatingBottomInset + 28.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 1. Profile Card at the top
                    AccountSummaryCard(
                        authState = authState,
                        isSyncing = isSyncing,
                        statusFeedback = statusFeedback,
                        onSignInClick = {
                            statusFeedback = null
                            switchAccountMode = false
                            showWebViewLogin = true
                        },
                        onSwitchAccountClick = {
                            if (isSyncing) return@AccountSummaryCard
                            statusFeedback = null
                            switchAccountMode = true
                            showWebViewLogin = true
                        },
                        onSignOutClick = {
                            authManager.signOut()
                            appPreferences.addSyncLog("Signed out of Google account")
                            statusFeedback = null
                        }
                    )

                    // 2. Grouped Settings Categories
                    SettingsSectionCard(title = "Settings") {
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Bedtime,
                            title = strings.sectionAppearance,
                            subtitle = "App theme, dark/light mode, language, Now Playing, Liquid Glass, top bar blur",
                            valueLabel = null,
                            onClick = { activeSettingsGroup = SettingsGroup.APPEARANCE_LANGUAGE }
                        )
                        SettingsRowDivider()
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.GraphicEq,
                            title = strings.sectionAudioPlayback,
                            subtitle = "Streaming quality, 10-band equalizer, gapless, normalization, Bluetooth",
                            valueLabel = null,
                            onClick = { activeSettingsGroup = SettingsGroup.AUDIO_PLAYBACK }
                        )
                        SettingsRowDivider()
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Download,
                            title = strings.sectionDownloadsStorage,
                            subtitle = "Download quality, Wi-Fi only, cache limit, storage usage",
                            valueLabel = null,
                            onClick = { activeSettingsGroup = SettingsGroup.DOWNLOADS_STORAGE }
                        )
                        SettingsRowDivider()
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.MusicNote,
                            title = "Local Files",
                            subtitle = "Music folders, filter short clips under 30 seconds",
                            valueLabel = null,
                            onClick = { activeSettingsGroup = SettingsGroup.LOCAL_FILES }
                        )
                        SettingsRowDivider()
                        val spotifySubtitle = when (val st = spotifyAuthState) {
                            is SpotifyAuthState.Connected -> "Connected as ${st.displayName} • Transfer playlists & Liked Songs"
                            SpotifyAuthState.Disconnected -> "Transfer playlists from Spotify link or connected account"
                        }
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Sync,
                            title = "Spotify Playlist Transfer",
                            subtitle = spotifySubtitle,
                            valueLabel = if (spotifyAuthState is SpotifyAuthState.Connected) "Connected" else null,
                            onClick = { showSpotifyScreen = true }
                        )
                        SettingsRowDivider()
                        val updateBadge = when (val st = updateState) {
                            is AppUpdateUiState.UpdateAvailable -> "v${st.release.versionName}"
                            else -> "v$installedVersion"
                        }
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Share,
                            title = strings.sectionSystemIntegration,
                            subtitle = "Open supported links, check for updates & version info",
                            valueLabel = updateBadge,
                            onClick = { activeSettingsGroup = SettingsGroup.SYSTEM_UPDATES }
                        )
                    }
                }

                // Scroll-ramped Progressive Blur Top App Bar (0 blur at scroll 0 so Profile Card stays razor-sharp)
                ProgressiveBlurTopBarOverlay(
                    backdrop = profileBackdrop,
                    enabled = progressiveBlurTopBar,
                    solidFallbackColor = cs.background.copy(alpha = 0.96f),
                    scrimTopAlpha = if (isDarkProfile) 0.82f else 0.86f,
                    extraFadeHeight = 20.dp,
                    blurRadius = 26.dp,
                    blurStrength = if (progressiveBlurTopBar) hubBlurStrength else 1f,
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = strings.profileSettingsTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            // Dedicated Category Sub-Screen with circular Liquid Glass Back button & scroll-ramped blur
            val subScrollState = rememberScrollState()
            val subBackdrop = rememberLiquidGlassBackdropState()
            val subBlurStrength = (subScrollState.value.toFloat() / blurRampPx).coerceIn(0f, 1f)
            val groupTitle = when (selectedGroup) {
                SettingsGroup.APPEARANCE_LANGUAGE -> strings.sectionAppearance
                SettingsGroup.AUDIO_PLAYBACK -> strings.sectionAudioPlayback
                SettingsGroup.DOWNLOADS_STORAGE -> strings.sectionDownloadsStorage
                SettingsGroup.LOCAL_FILES -> "Local Files"
                SettingsGroup.SYSTEM_UPDATES -> strings.sectionSystemIntegration
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureLiquidGlassBackdrop(subBackdrop, enabled = liquidGlassProfile || progressiveBlurTopBar)
                        .verticalScroll(subScrollState)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = topBarClearance + 10.dp,
                            bottom = floatingBottomInset + 28.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    when (selectedGroup) {
                        SettingsGroup.APPEARANCE_LANGUAGE -> {
                            SettingsSectionCard(title = "Theme & Language") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        SettingsIconBadge(icon = MaterialSymbolsRounded.Bedtime)
                                        Text(
                                            text = strings.appearanceModeTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = cs.onSurface
                                        )
                                    }

                                    val modes = AppAppearanceMode.entries
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        modes.forEachIndexed { index, mode ->
                                            val isSelected = settings.appearanceMode == mode
                                            SegmentedButton(
                                                selected = isSelected,
                                                onClick = { appPreferences.setAppearanceMode(mode) },
                                                shape = SegmentedButtonDefaults.itemShape(
                                                    index = index,
                                                    count = modes.size
                                                ),
                                                label = {
                                                    Text(
                                                        text = localizedAppearanceLabel(mode),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                                SettingsRowDivider()
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Bedtime,
                                    title = strings.themeModeTitle,
                                    subtitle = localizedThemeSubtitle(settings.themeMode),
                                    valueLabel = localizedThemeLabel(settings.themeMode),
                                    onClick = { activePickerDialog = SettingsPickerDialog.THEME_MODE }
                                )
                                SettingsRowDivider()
                                val effectiveLanguage = AppLanguage.resolveEffective(settings.appLanguage)
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Language,
                                    title = strings.appLanguageTitle,
                                    subtitle = if (settings.appLanguage == AppLanguage.SYSTEM) {
                                        "${strings.systemDefaultLanguage} (${effectiveLanguage.nativeName})"
                                    } else {
                                        settings.appLanguage.englishName
                                    },
                                    valueLabel = effectiveLanguage.nativeName,
                                    onClick = { activePickerDialog = SettingsPickerDialog.APP_LANGUAGE }
                                )
                            }

                            SettingsSectionCard(title = "Visual Effects & Now Playing") {
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Album,
                                    title = strings.nowPlayingBgTitle,
                                    subtitle = localizedBgStyleSubtitle(settings.nowPlayingBackgroundStyle),
                                    valueLabel = localizedBgStyleLabel(settings.nowPlayingBackgroundStyle),
                                    onClick = { activePickerDialog = SettingsPickerDialog.NOW_PLAYING_BG_STYLE }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Album,
                                    title = strings.edgeToEdgeNowPlayingTitle,
                                    subtitle = strings.edgeToEdgeNowPlayingSubtitle,
                                    checked = settings.edgeToEdgeNowPlayingArt,
                                    onCheckedChange = appPreferences::setEdgeToEdgeNowPlayingArt
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.QueueMusic,
                                    title = strings.edgeToEdgePlaylistTitle,
                                    subtitle = strings.edgeToEdgePlaylistSubtitle,
                                    checked = settings.edgeToEdgePlaylistCover,
                                    onCheckedChange = appPreferences::setEdgeToEdgePlaylistCover
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.GridView,
                                    title = strings.liquidGlassTitle,
                                    subtitle = strings.liquidGlassSubtitle,
                                    checked = settings.liquidGlassEnabled,
                                    onCheckedChange = appPreferences::setLiquidGlassEnabled
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.GridView,
                                    title = strings.progressiveBlurTopBarTitle,
                                    subtitle = strings.progressiveBlurTopBarSubtitle,
                                    checked = settings.progressiveBlurTopBarEnabled,
                                    onCheckedChange = appPreferences::setProgressiveBlurTopBarEnabled
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.OndemandVideo,
                                    title = strings.animatedCoverArtTitle,
                                    subtitle = strings.animatedCoverArtSubtitle,
                                    checked = settings.animatedCoverArtEnabled,
                                    onCheckedChange = appPreferences::setAnimatedCoverArtEnabled
                                )
                            }
                        }

                        SettingsGroup.AUDIO_PLAYBACK -> {
                            SettingsSectionCard(title = "Audio Quality & Equalizer") {
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.GraphicEq,
                                    title = strings.wifiQualityTitle,
                                    subtitle = settings.wifiQuality.subtitle,
                                    valueLabel = localizedQualityLabel(settings.wifiQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.WIFI_QUALITY }
                                )
                                SettingsRowDivider()
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Radio,
                                    title = strings.mobileQualityTitle,
                                    subtitle = settings.mobileQuality.subtitle,
                                    valueLabel = localizedQualityLabel(settings.mobileQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.MOBILE_QUALITY }
                                )
                                SettingsRowDivider()
                                val eqSubtitle = if (settings.eqEnabled) {
                                    settings.eqPresetName
                                } else {
                                    strings.equalizerSubtitleOff
                                }
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.GraphicEq,
                                    title = strings.equalizerTitle,
                                    subtitle = eqSubtitle,
                                    valueLabel = if (settings.eqEnabled) settings.eqPresetName else null,
                                    onClick = { showEqualizerScreen = true }
                                )
                            }

                            SettingsSectionCard(title = "Playback Behavior") {
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.PlaylistPlay,
                                    title = "Play Next Order",
                                    subtitle = settings.playNextOrder.subtitle,
                                    valueLabel = if (settings.playNextOrder == PlayNextOrder.IN_ORDER) {
                                        "In Order"
                                    } else {
                                        "Most Recent"
                                    },
                                    onClick = { activePickerDialog = SettingsPickerDialog.PLAY_NEXT_ORDER }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.QueueMusic,
                                    title = strings.gaplessTitle,
                                    subtitle = strings.gaplessSubtitle,
                                    checked = settings.gaplessPlayback,
                                    onCheckedChange = appPreferences::setGaplessPlayback
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Speaker,
                                    title = strings.volumeNormTitle,
                                    subtitle = strings.volumeNormSubtitle,
                                    checked = settings.volumeNormalization,
                                    onCheckedChange = appPreferences::setVolumeNormalization
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.FastForward,
                                    title = strings.skipSilenceTitle,
                                    subtitle = strings.skipSilenceSubtitle,
                                    checked = settings.skipSilence,
                                    onCheckedChange = appPreferences::setSkipSilence
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Headphones,
                                    title = strings.autoResumeBtTitle,
                                    subtitle = strings.autoResumeBtSubtitle,
                                    checked = settings.autoResumeBluetooth,
                                    onCheckedChange = appPreferences::setAutoResumeBluetooth
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Close,
                                    title = "Stop playback on app close",
                                    subtitle = "Stop playing music when TrebleWave is swiped away from recents",
                                    checked = settings.stopPlaybackOnTaskRemoved,
                                    onCheckedChange = appPreferences::setStopPlaybackOnTaskRemoved
                                )
                            }
                        }

                        SettingsGroup.DOWNLOADS_STORAGE -> {
                            SettingsSectionCard(title = strings.sectionDownloadsStorage) {
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Download,
                                    title = strings.downloadQualityTitle,
                                    subtitle = settings.downloadQuality.subtitle,
                                    valueLabel = localizedQualityLabel(settings.downloadQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.DOWNLOAD_QUALITY }
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Wifi,
                                    title = strings.downloadWifiOnlyTitle,
                                    subtitle = strings.downloadWifiOnlySubtitle,
                                    checked = settings.downloadOverWifiOnly,
                                    onCheckedChange = appPreferences::setDownloadOverWifiOnly
                                )
                                SettingsRowDivider()
                                CacheSizeLimitSliderBlock(
                                    currentLimitMb = settings.totalCacheLimitMb,
                                    onSelectLimitMb = { selectedMb ->
                                        appPreferences.setTotalCacheLimitMb(selectedMb)
                                        val updated = appPreferences.settings.value
                                        downloadRepository.applyAudioCacheLimit(updated.audioCacheLimitBytes)
                                        downloadRepository.applyImageCacheLimit(updated.imageCacheLimitBytes)
                                    }
                                )
                                SettingsRowDivider()
                                StorageBreakdownBlock(
                                    breakdown = storageBreakdown,
                                    onRefreshClick = {
                                        scope.launch(Dispatchers.IO) { downloadRepository.refreshCacheSize() }
                                    },
                                    onClearAudioCacheClick = {
                                        clearCacheTarget = ClearCacheConfirmTarget.AUDIO_CACHE
                                    },
                                    onClearImageCacheClick = {
                                        clearCacheTarget = ClearCacheConfirmTarget.IMAGE_CACHE
                                    }
                                )
                            }
                        }

                        SettingsGroup.LOCAL_FILES -> {
                            SettingsSectionCard(title = "Local Audio Library") {
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.MusicNote,
                                    title = "Hide tracks under 30 seconds",
                                    subtitle = "Exclude short audio files and clips shorter than 30 seconds from Local files",
                                    checked = settings.hideShortLocalAudio,
                                    onCheckedChange = appPreferences::setHideShortLocalAudio
                                )
                                SettingsRowDivider()
                                LocalAudioDirectoriesBlock(
                                    directories = settings.localAudioDirectories,
                                    onAddFolderClick = {
                                        runCatching { folderPickerLauncher.launch(null) }
                                            .onFailure {
                                                Toast.makeText(context, "Unable to open folder picker", Toast.LENGTH_SHORT).show()
                                            }
                                    },
                                    onRemoveDirectory = appPreferences::removeLocalAudioDirectory,
                                    onResetAll = appPreferences::clearLocalAudioDirectories
                                )
                            }
                        }

                        SettingsGroup.SYSTEM_UPDATES -> {
                            SettingsSectionCard(title = strings.sectionSystemIntegration) {
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Share,
                                    title = strings.openSupportedLinksTitle,
                                    subtitle = strings.openSupportedLinksSubtitle,
                                    valueLabel = null,
                                    onClick = {
                                        val pkgUri = Uri.fromParts("package", context.packageName, null)
                                        val openByDefaultIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkgUri)
                                        } else {
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                                        }
                                        runCatching {
                                            context.startActivity(openByDefaultIntent)
                                        }.onFailure {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                                                )
                                            }.onFailure {
                                                Toast.makeText(
                                                    context,
                                                    "Open Android Settings → Apps → TrebleWave → Open by default",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    }
                                )
                                SettingsRowDivider()
                                val updateSubtitle = when (val st = updateState) {
                                    is AppUpdateUiState.Checking -> strings.checkForUpdatesChecking
                                    is AppUpdateUiState.UpdateAvailable ->
                                        "${strings.updateAvailableTitle}: v${st.release.versionName}"
                                    is AppUpdateUiState.UpToDate ->
                                        "${strings.checkForUpdatesUpToDate} (v$installedVersion)"
                                    is AppUpdateUiState.CheckFailed -> st.message
                                    AppUpdateUiState.Idle -> "TrebleWave v$installedVersion"
                                }
                                val updateBadge = when (val st = updateState) {
                                    is AppUpdateUiState.UpdateAvailable -> "v${st.release.versionName}"
                                    else -> "v$installedVersion"
                                }
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Download,
                                    title = strings.checkForUpdatesTitle,
                                    subtitle = updateSubtitle,
                                    valueLabel = updateBadge,
                                    onClick = {
                                        if (updateState is AppUpdateUiState.UpdateAvailable) {
                                            appContainer.appUpdateManager.reopenUpdateCard()
                                        } else {
                                            scope.launch {
                                                when (val res = appContainer.appUpdateManager.checkForUpdates(manual = true)) {
                                                    is AppUpdateUiState.UpToDate -> {
                                                        Toast.makeText(
                                                            context,
                                                            "${strings.checkForUpdatesUpToDate} (v${res.currentVersion})",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                    is AppUpdateUiState.CheckFailed -> {
                                                        Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                ProgressiveBlurTopBarOverlay(
                    backdrop = subBackdrop,
                    enabled = progressiveBlurTopBar,
                    solidFallbackColor = cs.background.copy(alpha = 0.96f),
                    scrimTopAlpha = if (isDarkProfile) 0.82f else 0.86f,
                    extraFadeHeight = 20.dp,
                    blurRadius = 26.dp,
                    blurStrength = if (progressiveBlurTopBar) subBlurStrength else 1f,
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
                                    if (liquidGlassProfile) {
                                        Modifier.liquidGlassPill(
                                            shape = CircleShape,
                                            fillColor = LiquidGlassStyle.floatingCornerButtonFill(cs, isDarkProfile),
                                            isDark = isDarkProfile,
                                            backdrop = subBackdrop,
                                            cornerRadius = 21.dp,
                                            tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkProfile)
                                        )
                                    } else {
                                        Modifier.clip(CircleShape)
                                    }
                                )
                                .clickable { activeSettingsGroup = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.ArrowBack,
                                contentDescription = "Back",
                                tint = if (isDarkProfile) Color.White else Color(0xFF111111),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = groupTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(cs.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = cs.onSecondaryContainer,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun AccountSummaryCard(
    authState: AuthState,
    isSyncing: Boolean,
    statusFeedback: String?,
    onSignInClick: () -> Unit,
    onSwitchAccountClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = when {
            !isDark -> cs.surfaceContainerLowest
            liquidGlass -> LiquidGlassStyle.cardFill(cs, true)
            else -> cs.surfaceContainerLow
        },
        border = when {
            !isDark -> BorderStroke(0.75.dp, Color.Black.copy(alpha = 0.08f))
            liquidGlass -> LiquidGlassStyle.rimBorder(isDark = true, width = 1.dp, strength = 0.90f)
            else -> BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.35f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = isDark, strength = 0.65f) else Modifier)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (authState) {
                is AuthState.SignedIn -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!authState.avatarUrl.isNullOrBlank()) {
                            ArtworkImage(
                                videoId = null,
                                thumbnailUrl = authState.avatarUrl,
                                contentDescription = authState.accountName,
                                cornerRadius = 28.dp,
                                targetSizePx = 256,
                                placeholderIcon = MaterialSymbolsRounded.AccountCircleFilled,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(cs.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                                    contentDescription = authState.accountName,
                                    tint = cs.onPrimaryContainer,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = authState.accountName,
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val handleLine = authState.accountHandle?.takeIf { it.isNotBlank() }
                                ?: strings.connectedToYtm
                            Text(
                                text = handleLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassActionPillButton(
                            onClick = onSwitchAccountClick,
                            enabled = !isSyncing,
                            selected = true,
                            height = 42.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            contentColor = cs.primary,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = cs.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.actionSyncing,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            } else {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.actionSwitchAccount,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        LiquidGlassActionPillButton(
                            onClick = onSignOutClick,
                            enabled = !isSyncing,
                            height = 42.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            contentColor = cs.onSurface
                        ) {
                            Text(
                                text = strings.actionSignOut,
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                AuthState.SignedOut -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(cs.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.AccountCircle,
                                contentDescription = strings.guestMode,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.guestMode,
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onSurface
                            )
                            Text(
                                text = strings.guestModeSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    LiquidGlassActionPillButton(
                        onClick = onSignInClick,
                        selected = true,
                        height = 44.dp,
                        contentColor = cs.primary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.actionSignInWithGoogle,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            if (!statusFeedback.isNullOrBlank()) {
                Text(
                    text = statusFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = cs.primary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = when {
                !isDark -> cs.surfaceContainerLowest
                liquidGlass -> LiquidGlassStyle.cardFill(cs, true)
                else -> cs.surfaceContainerLow
            },
            border = when {
                !isDark -> BorderStroke(0.75.dp, Color.Black.copy(alpha = 0.08f))
                liquidGlass -> LiquidGlassStyle.rimBorder(isDark = true, width = 1.dp, strength = 0.85f)
                else -> BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.30f))
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (liquidGlass) Modifier.liquidGlassSheen(isDark = isDark, strength = 0.55f) else Modifier),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(start = 66.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    valueLabel: String?,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(icon = icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (!valueLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 128.dp)
                    .clip(RoundedCornerShape(50))
                    .background(cs.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSecondaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Icon(
                imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CacheSizeLimitSliderBlock(
    currentLimitMb: Int,
    onSelectLimitMb: (Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val options = UserSettings.CACHE_SIZE_OPTIONS_MB
    val normalizedMb = UserSettings.nearestCacheOptionMb(currentLimitMb)
    val initialIndex = options.indexOf(normalizedMb).coerceAtLeast(0)
    var sliderPosition by remember(initialIndex) { mutableStateOf(initialIndex.toFloat()) }
    val activeIndex = sliderPosition.roundToInt().coerceIn(0, options.lastIndex)
    val activeMb = options[activeIndex]
    val activeLabel = UserSettings.formatCacheLimitMb(activeMb)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(icon = MaterialSymbolsRounded.Storage)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cache size limit",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (activeMb <= 0) {
                        "Audio & image cache • Never auto-evict"
                    } else {
                        "Combined audio & image cache"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(cs.secondaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSecondaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Slider(
            value = sliderPosition,
            onValueChange = { newValue ->
                sliderPosition = newValue
                val snapped = newValue.roundToInt().coerceIn(0, options.lastIndex)
                val targetMb = options[snapped]
                if (targetMb != currentLimitMb) {
                    onSelectLimitMb(targetMb)
                }
            },
            valueRange = 0f..options.lastIndex.toFloat(),
            steps = (options.size - 2).coerceAtLeast(0),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "256 MB",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
            Text(
                text = "2 GB",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
            Text(
                text = "5 GB",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
            Text(
                text = "Unlimited",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(icon = icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        LiquidGlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun StorageBreakdownBlock(
    breakdown: StorageBreakdown,
    onRefreshClick: () -> Unit,
    onClearAudioCacheClick: () -> Unit,
    onClearImageCacheClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.storageBreakdownTitle,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onRefreshClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = formatStorageBytes(breakdown.totalBytes),
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = MaterialSymbolsRounded.Refresh,
                    contentDescription = "Refresh storage",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Visual M3 segmented storage bar
        val total = breakdown.totalBytes.coerceAtLeast(1L).toFloat()
        val offlineWeight = (breakdown.offlineDownloadsBytes / total).coerceIn(0f, 1f)
        val audioWeight = (breakdown.audioCacheBytes / total).coerceIn(0f, 1f)
        val imageWeight = (breakdown.imageCacheBytes / total).coerceIn(0f, 1f)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(cs.surfaceContainerHighest)
        ) {
            if (offlineWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(offlineWeight)
                        .height(8.dp)
                        .background(cs.primary)
                )
            }
            if (audioWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(audioWeight)
                        .height(8.dp)
                        .background(cs.secondary)
                )
            }
            if (imageWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(imageWeight)
                        .height(8.dp)
                        .background(cs.tertiary)
                )
            }
        }

        StorageStatRow(
            dotColor = cs.primary,
            label = strings.storageOfflineProtected,
            value = formatStorageBytes(breakdown.offlineDownloadsBytes)
        )
        StorageStatRow(
            dotColor = cs.secondary,
            label = strings.storageAudioCache,
            value = formatStorageBytes(breakdown.audioCacheBytes)
        )
        StorageStatRow(
            dotColor = cs.tertiary,
            label = strings.storageImageCache,
            value = formatStorageBytes(breakdown.imageCacheBytes)
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassActionPillButton(
                onClick = onClearAudioCacheClick,
                height = 40.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                contentColor = cs.onSurface,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.clearAudioCacheButton,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }

            LiquidGlassActionPillButton(
                onClick = onClearImageCacheClick,
                height = 40.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                contentColor = cs.onSurface,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.ClearAll,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.clearImageCacheButton,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun StorageStatRow(
    dotColor: Color,
    label: String,
    value: String
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurface
        )
    }
}

@Composable
private fun ThemePickerModal(
    title: String,
    selected: ThemeMode,
    labelProvider: (ThemeMode) -> String,
    subtitleProvider: (ThemeMode) -> String,
    closeLabel: String = "Close",
    onSelect: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDarkTheme = LocalIsDarkTheme.current
    val context = LocalContext.current
    val dynamicScheme = remember(isDarkTheme, context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (isDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }
    }

    OpaqueModalDialog(
        title = title,
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val isSelected = mode == selected
                    val preview = TrebleWaveColors.previewFor(
                        mode = mode,
                        darkTheme = isDarkTheme,
                        dynamicScheme = dynamicScheme
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .background(
                                if (isSelected) cs.secondaryContainer else cs.surfaceContainer
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) preview.accent else cs.outlineVariant.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.large
                            )
                            .clickable { onSelect(mode) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 3-circle M3 tonal swatch preview (Background, SurfaceContainer, Primary)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((-5).dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(preview.background)
                                    .border(1.dp, cs.outline.copy(alpha = 0.45f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(preview.surface)
                                    .border(1.dp, cs.outline.copy(alpha = 0.45f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(preview.accent)
                                    .border(1.dp, cs.outline.copy(alpha = 0.55f), CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = labelProvider(mode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) cs.onSecondaryContainer else cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleProvider(mode),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) cs.onSecondaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = "Selected",
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text(closeLabel, color = cs.primary)
            }
        }
    )
}

@Composable
private fun <T> OptionPickerModal(
    title: String,
    options: List<Triple<T, String, String>>,
    selected: T,
    closeLabel: String = "Close",
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    OpaqueModalDialog(
        title = title,
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { (value, label, subtitle) ->
                    val isSelected = value == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                if (isSelected) cs.secondaryContainer else Color.Transparent
                            )
                            .clickable { onSelect(value) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) cs.onSecondaryContainer else cs.onSurface
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) cs.onSecondaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = "Selected",
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text(closeLabel, color = cs.primary)
            }
        }
    )
}

private fun formatStorageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L * 1024L ->
            String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        safe >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        safe >= 1024L ->
            String.format(Locale.US, "%.0f KB", safe / 1024.0)
        else -> "$safe B"
    }
}

@Composable
private fun LocalAudioDirectoriesBlock(
    directories: List<String>,
    onAddFolderClick: () -> Unit,
    onRemoveDirectory: (String) -> Unit,
    onResetAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(icon = MaterialSymbolsRounded.FolderOpen)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Local music folders",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Text(
                    text = if (directories.isEmpty()) {
                        "Scanning all music folders on device"
                    } else {
                        "${directories.size} folder${if (directories.size == 1) "" else "s"} selected"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }

        if (directories.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                directories.forEach { dir ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.FolderOpen,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = LocalAudioScanner.formatDirectoryDisplayName(dir),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onRemoveDirectory(dir) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Close,
                                    contentDescription = "Remove folder",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassActionPillButton(
                onClick = onAddFolderClick,
                height = 40.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                contentColor = cs.onSurface,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (directories.isEmpty()) "Choose folder" else "Add another folder",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
            if (directories.isNotEmpty()) {
                LiquidGlassActionPillButton(
                    onClick = onResetAll,
                    height = 40.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    contentColor = cs.onSurface
                ) {
                    Text(
                        text = "Scan all",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}


