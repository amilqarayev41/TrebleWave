package com.amil.treblewave.ui.screens.profile

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.auth.SavedAccount
import com.amil.treblewave.data.local.LocalAudioScanner
import com.amil.treblewave.data.local.ProfileAvatarStore
import com.amil.treblewave.data.preferences.AppAppearanceMode
import com.amil.treblewave.data.preferences.AppLanguage
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.AudioQuality
import com.amil.treblewave.data.preferences.AvatarSource
import com.amil.treblewave.data.preferences.HomeSection
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.preferences.NowPlayingBackgroundStyle
import com.amil.treblewave.data.preferences.PlayNextOrder
import com.amil.treblewave.data.preferences.UserSettings
import com.amil.treblewave.data.repository.StorageBreakdown
import com.amil.treblewave.data.spotify.SpotifyAuthState
import com.amil.treblewave.data.update.AppUpdateUiState
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.media.EqMode
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.screens.auth.WebViewLoginView
import com.amil.treblewave.ui.screens.library.LibraryTab
import com.amil.treblewave.ui.theme.LiquidGlassActionPillButton
import com.amil.treblewave.ui.theme.LiquidGlassAnchoredDropdownMenu
import com.amil.treblewave.ui.theme.LiquidGlassBottomSheet
import com.amil.treblewave.ui.theme.LiquidGlassStyle
import com.amil.treblewave.ui.theme.LiquidGlassSwitch
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.LocalLiquidGlassEnabled
import com.amil.treblewave.ui.theme.LocalProgressiveBlurTopBarEnabled
import com.amil.treblewave.ui.theme.ProgressiveBlurTopBarOverlay
import com.amil.treblewave.ui.theme.captureLiquidGlassBackdrop
import com.amil.treblewave.ui.theme.liquidGlassPill
import com.amil.treblewave.ui.theme.liquidGlassSheen
import com.amil.treblewave.ui.theme.rememberLiquidGlassBackdropState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsGroup {
    APPEARANCE_LANGUAGE,
    HOME_SECTIONS,
    LIBRARY_FILTERS,
    LYRICS_SOURCES,
    AUDIO_PLAYBACK,
    DOWNLOADS_STORAGE,
    LOCAL_FILES,
    SYSTEM_UPDATES
}

private enum class SettingsPickerDialog {
    APPEARANCE_MODE,
    WIFI_QUALITY,
    MOBILE_QUALITY,
    DOWNLOAD_QUALITY,
    PLAY_NEXT_ORDER,
    NOW_PLAYING_BG_STYLE,
    APP_LANGUAGE
}

private data class SearchableSettingEntry(
    val id: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val category: String,
    val keywords: String,
    val toggleChecked: Boolean? = null,
    val onToggle: ((Boolean) -> Unit)? = null,
    val valueLabel: String? = null,
    val onClick: () -> Unit
)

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
    val groupScrollStates = SettingsGroup.entries.associateWith { group ->
        key("settings_group_scroll_${group.name}") { rememberScrollState() }
    }

    val authManager = appContainer.authManager
    val musicRepository = appContainer.musicRepository
    val downloadRepository = appContainer.downloadRepository
    val appPreferences = appContainer.appPreferences
    val streamResolver = appContainer.streamResolver
    val spotifyAuthManager = appContainer.spotifyAuthManager
    val spotifyClient = appContainer.spotifyClient
    val spotifyTransferManager = appContainer.spotifyTransferManager

    val authState by authManager.authState.collectAsStateWithLifecycle()
    val savedAccounts by authManager.savedAccounts.collectAsStateWithLifecycle()
    val settings by appPreferences.settings.collectAsStateWithLifecycle()
    val storageBreakdown by downloadRepository.storageBreakdown.collectAsStateWithLifecycle()
    val spotifyAuthState by spotifyAuthManager.authState.collectAsStateWithLifecycle()

    var showWebViewLogin by remember { mutableStateOf(false) }
    var switchAccountMode by remember { mutableStateOf(false) }
    var showEqualizerScreen by rememberSaveable { mutableStateOf(false) }
    var showSpotifyScreen by rememberSaveable { mutableStateOf(false) }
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

    var activeSettingsGroupName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeSettingsGroup = activeSettingsGroupName?.let { savedName ->
        SettingsGroup.entries.firstOrNull { it.name == savedName }
    }
    var activePickerDialog by remember { mutableStateOf<SettingsPickerDialog?>(null) }
    var clearCacheTarget by remember { mutableStateOf<ClearCacheConfirmTarget?>(null) }
    var showAvatarSheet by remember { mutableStateOf(false) }
    var showAccentColorSheet by remember { mutableStateOf(false) }
    var pendingCameraCaptureFile by remember { mutableStateOf<File?>(null) }
    val avatarVersion by appPreferences.avatarVersion.collectAsStateWithLifecycle()
    val activeAccountKey = remember(authState, savedAccounts) {
        (authState as? AuthState.SignedIn)?.let { authManager.resolveAccountKey(it) }
    }

    val galleryAvatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        val accountKey = activeAccountKey ?: return@rememberLauncherForActivityResult
        if (pickedUri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    ProfileAvatarStore.saveCenterCroppedAvatar(context, accountKey, pickedUri)
                }
                if (saved) {
                    appPreferences.setAccountAvatarSource(accountKey, AvatarSource.USE_CUSTOM)
                    appPreferences.notifyAvatarChanged()
                } else {
                    Toast.makeText(context, "Could not update profile photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val cameraAvatarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val captureFile = pendingCameraCaptureFile
        pendingCameraCaptureFile = null
        val accountKey = activeAccountKey
        if (captured && captureFile != null && accountKey != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    val ok = ProfileAvatarStore.saveCenterCroppedAvatar(
                        context = context,
                        accountKey = accountKey,
                        sourceUri = Uri.fromFile(captureFile)
                    )
                    runCatching { captureFile.delete() }
                    ok
                }
                if (saved) {
                    appPreferences.setAccountAvatarSource(accountKey, AvatarSource.USE_CUSTOM)
                    appPreferences.notifyAvatarChanged()
                } else {
                    Toast.makeText(context, "Could not save captured photo", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (captureFile != null) {
            runCatching { captureFile.delete() }
        }
    }
    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
    val settingsFocusManager = LocalFocusManager.current
    val settingsKeyboardController = LocalSoftwareKeyboardController.current

    // Forward navigation helper: always resets the destination group's scroll to 0 BEFORE
    // switching into it so entering a sub-page fresh starts cleanly at the top, while going Back
    // directly restores the parent group's exact scroll offset with zero exit-fade jump.
    fun openSettingsGroup(target: SettingsGroup) {
        scope.launch {
            groupScrollStates[target]?.scrollTo(0)
            activeSettingsGroupName = target.name
        }
    }

    BackHandler(
        enabled = (activeSettingsGroup != null || settingsSearchQuery.isNotEmpty()) &&
            !showEqualizerScreen &&
            !showSpotifyScreen &&
            !showWebViewLogin &&
            !isNowPlayingExpanded
    ) {
        if (activeSettingsGroup != null) {
            activeSettingsGroupName = when (activeSettingsGroup) {
                SettingsGroup.HOME_SECTIONS,
                SettingsGroup.LIBRARY_FILTERS,
                SettingsGroup.LYRICS_SOURCES -> SettingsGroup.APPEARANCE_LANGUAGE.name
                else -> null
            }
        } else if (settingsSearchQuery.isNotEmpty()) {
            settingsSearchQuery = ""
            settingsFocusManager.clearFocus()
            settingsKeyboardController?.hide()
        }
    }

    var lastHandledRetap by remember { mutableIntStateOf(retapTrigger) }
    LaunchedEffect(retapTrigger) {
        if (retapTrigger > lastHandledRetap) {
            lastHandledRetap = retapTrigger
            activeSettingsGroupName = null
            settingsSearchQuery = ""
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
            musicRepository.clearRemoteSyncedAccountLibrary()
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

    fun onSelectSavedAccount(account: SavedAccount) {
        if (isSyncing) return
        if (authManager.isAccountActive(account, authState)) return
        val switched = authManager.switchToSavedAccount(account.id) ?: return
        streamResolver.clearStreamUrlCache()
        isSyncing = true
        statusFeedback = strings.actionSyncing

        scope.launch {
            musicRepository.clearRemoteSyncedAccountLibrary()
            val accountName = musicRepository.fetchAccountProfile()
                .getOrDefault(switched.accountName)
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

    fun localizedBgStyleLabel(style: NowPlayingBackgroundStyle): String = when (style) {
        NowPlayingBackgroundStyle.DEFAULT -> strings.nowPlayingBgDefault
        NowPlayingBackgroundStyle.SIMPLE -> strings.nowPlayingBgSimple
    }

    fun localizedBgStyleSubtitle(style: NowPlayingBackgroundStyle): String = when (style) {
        NowPlayingBackgroundStyle.DEFAULT -> strings.nowPlayingBgDefaultSub
        NowPlayingBackgroundStyle.SIMPLE -> strings.nowPlayingBgSimpleSub
    }

    if (showAccentColorSheet) {
        AccentColorPickerSheet(
            currentAccentArgb = settings.accentColorArgb,
            onAccentChange = appPreferences::setAccentColorArgb,
            onDismiss = { showAccentColorSheet = false }
        )
    }

    // --- Picker Dialogs ---
    when (activePickerDialog) {
        SettingsPickerDialog.APPEARANCE_MODE -> {
            OptionPickerModal(
                title = strings.appearanceModeTitle,
                options = listOf(
                    Triple(AppAppearanceMode.SYSTEM, strings.appearanceSystem, strings.appearanceSystemSub),
                    Triple(AppAppearanceMode.DARK, strings.appearanceDark, strings.appearanceDarkSub),
                    Triple(AppAppearanceMode.LIGHT, strings.appearanceLight, strings.appearanceLightSub)
                ),
                selected = settings.appearanceMode,
                closeLabel = strings.actionClose,
                onSelect = { mode ->
                    appPreferences.setAppearanceMode(mode)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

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
                title = strings.playNextOrderTitle,
                options = PlayNextOrder.entries.map { order ->
                    when (order) {
                        PlayNextOrder.IN_ORDER -> Triple(order, strings.playNextOrderInOrder, strings.playNextOrderInOrderSub)
                        PlayNextOrder.MOST_RECENT_FIRST -> Triple(order, strings.playNextOrderMostRecent, strings.playNextOrderMostRecentSub)
                    }
                },
                selected = settings.playNextOrder,
                closeLabel = strings.actionClose,
                onSelect = { order ->
                    appPreferences.setPlayNextOrder(order)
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
    if (showAvatarSheet && activeAccountKey != null && authState is AuthState.SignedIn) {
        val currentSignedIn = authState as AuthState.SignedIn
        val currentSource = remember(activeAccountKey, avatarVersion) {
            appPreferences.getAccountAvatarSource(activeAccountKey)
        }
        val hasCustomPhoto = remember(activeAccountKey, avatarVersion) {
            ProfileAvatarStore.hasCustomAvatar(context, activeAccountKey)
        }
        ProfilePhotoPickerBottomSheet(
            accountKey = activeAccountKey,
            googleAvatarUrl = currentSignedIn.avatarUrl,
            accountName = currentSignedIn.accountName,
            avatarVersion = avatarVersion,
            appPreferences = appPreferences,
            hasCustomPhoto = hasCustomPhoto,
            activeSource = currentSource,
            onChooseFromGallery = {
                showAvatarSheet = false
                runCatching {
                    galleryAvatarPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }.onFailure {
                    Toast.makeText(context, "Unable to open photo picker", Toast.LENGTH_SHORT).show()
                }
            },
            onTakePhoto = {
                showAvatarSheet = false
                runCatching {
                    val (file, uri) = ProfileAvatarStore.createTempCameraCaptureFileAndUri(context)
                    pendingCameraCaptureFile = file
                    cameraAvatarLauncher.launch(uri)
                }.onFailure {
                    pendingCameraCaptureFile = null
                    Toast.makeText(context, "No camera app available", Toast.LENGTH_SHORT).show()
                }
            },
            onToggleGoogleVsCustom = {
                val targetSource = if (currentSource == AvatarSource.USE_CUSTOM) {
                    AvatarSource.USE_GOOGLE
                } else {
                    AvatarSource.USE_CUSTOM
                }
                appPreferences.setAccountAvatarSource(activeAccountKey, targetSource)
                appPreferences.notifyAvatarChanged()
                showAvatarSheet = false
            },
            onRemoveCustomPhoto = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        ProfileAvatarStore.deleteCustomAvatar(context, activeAccountKey)
                    }
                    appPreferences.setAccountAvatarSource(activeAccountKey, AvatarSource.USE_GOOGLE)
                    appPreferences.notifyAvatarChanged()
                }
                showAvatarSheet = false
            },
            onDismiss = { showAvatarSheet = false }
        )
    }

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
                LiquidGlassActionPillButton(
                    onClick = { clearCacheTarget = null },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(strings.actionCancel, style = MaterialTheme.typography.labelLarge)
                }
                LiquidGlassActionPillButton(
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
                    },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    contentColor = cs.error
                ) {
                    Text(
                        text = strings.actionClear,
                        style = MaterialTheme.typography.labelLarge,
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
                            top = statusBarTopPadding + 14.dp,
                            bottom = floatingBottomInset + 28.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Scrollable Page Title (scrolls away cleanly; ONLY pure progressive blur sits pinned at top)
                    Text(
                        text = strings.profileSettingsTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Always-visible Liquid Glass Settings Search Bar
                    val searchShape = RoundedCornerShape(24.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .then(
                                if (liquidGlassProfile) {
                                    Modifier.liquidGlassPill(
                                        shape = searchShape,
                                        fillColor = LiquidGlassStyle.floatingBarFill(cs, isDarkProfile),
                                        isDark = isDarkProfile,
                                        borderWidth = 0.9.dp,
                                        cornerRadius = 24.dp,
                                        tintColor = LiquidGlassStyle.floatingOpticalTint(cs, isDarkProfile)
                                    )
                                } else {
                                    Modifier
                                        .clip(searchShape)
                                        .background(cs.surfaceContainerLow, searchShape)
                                        .border(1.dp, cs.outlineVariant.copy(alpha = 0.45f), searchShape)
                                }
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MaterialSymbolsRounded.Search,
                            contentDescription = strings.settingsSearchPlaceholder,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (settingsSearchQuery.isEmpty()) {
                                Text(
                                    text = strings.settingsSearchPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = settingsSearchQuery,
                                onValueChange = { settingsSearchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                                cursorBrush = SolidColor(cs.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        settingsFocusManager.clearFocus()
                                        settingsKeyboardController?.hide()
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (settingsSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    settingsSearchQuery = ""
                                    settingsFocusManager.clearFocus()
                                    settingsKeyboardController?.hide()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Close,
                                    contentDescription = strings.actionClear,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    val trimmedSearch = settingsSearchQuery.trim()
                    if (trimmedSearch.isNotEmpty()) {
                        val effectiveLanguage = AppLanguage.resolveEffective(settings.appLanguage)
                        val appearanceLabel = when (settings.appearanceMode) {
                            AppAppearanceMode.SYSTEM -> strings.appearanceSystem
                            AppAppearanceMode.DARK -> strings.appearanceDark
                            AppAppearanceMode.LIGHT -> strings.appearanceLight
                        }
                        val allSearchableSettings = buildList {
                            add(
                                SearchableSettingEntry(
                                    id = "theme",
                                    icon = MaterialSymbolsRounded.Bedtime,
                                    title = strings.appearanceModeTitle,
                                    subtitle = strings.sectionAppearance,
                                    category = strings.sectionAppearance,
                                    keywords = "theme dark light system appearance mode",
                                    valueLabel = appearanceLabel,
                                    onClick = { activePickerDialog = SettingsPickerDialog.APPEARANCE_MODE }
                                )
                            )
                            if (isDarkProfile) {
                                add(
                                    SearchableSettingEntry(
                                        id = "amoled_black",
                                        icon = MaterialSymbolsRounded.Moon,
                                        title = strings.amoledBlackTitle,
                                        subtitle = strings.amoledBlackSubtitle,
                                        category = strings.sectionAppearance,
                                        keywords = "amoled oled pure black dark theme 000000",
                                        toggleChecked = settings.amoledBlackEnabled,
                                        onToggle = appPreferences::setAmoledBlackEnabled,
                                        onClick = { appPreferences.setAmoledBlackEnabled(!settings.amoledBlackEnabled) }
                                    )
                                )
                            }
                            val accentSummaryLabel = when (settings.accentColorArgb) {
                                AppPreferences.DEFAULT_ACCENT_COLOR_ARGB -> strings.accentColorApplePink
                                AppPreferences.MONOCHROME_ACCENT_ARGB -> strings.accentColorMonochrome
                                else -> String.format(Locale.US, "#%06X", settings.accentColorArgb and 0x00FFFFFF)
                            }
                            add(
                                SearchableSettingEntry(
                                    id = "accent_color",
                                    icon = MaterialSymbolsRounded.Palette,
                                    title = strings.accentColorTitle,
                                    subtitle = strings.accentColorSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "accent color pink wheel palette tint apple music fa2d48 custom theme",
                                    valueLabel = accentSummaryLabel,
                                    onClick = { showAccentColorSheet = true }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "language",
                                    icon = MaterialSymbolsRounded.Language,
                                    title = strings.appLanguageTitle,
                                    subtitle = strings.sectionAppearance,
                                    category = strings.sectionAppearance,
                                    keywords = "language locale translation english turkish portuguese bengali indonesian russian vietnamese korean",
                                    valueLabel = effectiveLanguage.nativeName,
                                    onClick = { activePickerDialog = SettingsPickerDialog.APP_LANGUAGE }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "np_bg",
                                    icon = MaterialSymbolsRounded.Album,
                                    title = strings.nowPlayingBgTitle,
                                    subtitle = localizedBgStyleSubtitle(settings.nowPlayingBackgroundStyle),
                                    category = strings.sectionAppearance,
                                    keywords = "now playing background blur gradient simple style",
                                    valueLabel = localizedBgStyleLabel(settings.nowPlayingBackgroundStyle),
                                    onClick = { activePickerDialog = SettingsPickerDialog.NOW_PLAYING_BG_STYLE }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "edge_np_art",
                                    icon = MaterialSymbolsRounded.Album,
                                    title = strings.edgeToEdgeNowPlayingTitle,
                                    subtitle = strings.edgeToEdgeNowPlayingSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "full screen album art cover edge to edge",
                                    toggleChecked = settings.edgeToEdgeNowPlayingArt,
                                    onToggle = appPreferences::setEdgeToEdgeNowPlayingArt,
                                    onClick = { appPreferences.setEdgeToEdgeNowPlayingArt(!settings.edgeToEdgeNowPlayingArt) }
                                )
                            )
                            if (settings.edgeToEdgeNowPlayingArt) {
                                add(
                                    SearchableSettingEntry(
                                        id = "tall_cover",
                                        icon = MaterialSymbolsRounded.FrameCorners,
                                        title = strings.tallCoverArtTitle,
                                        subtitle = strings.tallCoverArtSubtitle,
                                        category = strings.sectionAppearance,
                                        keywords = "4:3 tall cover art artwork",
                                        toggleChecked = settings.tallCoverArtEnabled,
                                        onToggle = appPreferences::setTallCoverArtEnabled,
                                        onClick = { appPreferences.setTallCoverArtEnabled(!settings.tallCoverArtEnabled) }
                                    )
                                )
                            }
                            add(
                                SearchableSettingEntry(
                                    id = "edge_playlist",
                                    icon = MaterialSymbolsRounded.QueueMusic,
                                    title = strings.edgeToEdgePlaylistTitle,
                                    subtitle = strings.edgeToEdgePlaylistSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "full screen playlist album cover edge to edge",
                                    toggleChecked = settings.edgeToEdgePlaylistCover,
                                    onToggle = appPreferences::setEdgeToEdgePlaylistCover,
                                    onClick = { appPreferences.setEdgeToEdgePlaylistCover(!settings.edgeToEdgePlaylistCover) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "liquid_glass",
                                    icon = MaterialSymbolsRounded.GridView,
                                    title = strings.liquidGlassTitle,
                                    subtitle = strings.liquidGlassSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "liquid glass blur refraction translucent frosted ios",
                                    toggleChecked = settings.liquidGlassEnabled,
                                    onToggle = appPreferences::setLiquidGlassEnabled,
                                    onClick = { appPreferences.setLiquidGlassEnabled(!settings.liquidGlassEnabled) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "progressive_blur",
                                    icon = MaterialSymbolsRounded.GridView,
                                    title = strings.progressiveBlurTopBarTitle,
                                    subtitle = strings.progressiveBlurTopBarSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "progressive blur top bar status bar header",
                                    toggleChecked = settings.progressiveBlurTopBarEnabled,
                                    onToggle = appPreferences::setProgressiveBlurTopBarEnabled,
                                    onClick = { appPreferences.setProgressiveBlurTopBarEnabled(!settings.progressiveBlurTopBarEnabled) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "animated_art",
                                    icon = MaterialSymbolsRounded.OndemandVideo,
                                    title = strings.animatedCoverArtTitle,
                                    subtitle = strings.animatedCoverArtSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "animated album art motion cover video apple music",
                                    toggleChecked = settings.animatedCoverArtEnabled,
                                    onToggle = appPreferences::setAnimatedCoverArtEnabled,
                                    onClick = { appPreferences.setAnimatedCoverArtEnabled(!settings.animatedCoverArtEnabled) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "artist_logos",
                                    icon = MaterialSymbolsRounded.ArtistLogo,
                                    title = strings.artistLogosTitle,
                                    subtitle = strings.artistLogosSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "artist logos wordmark signature header",
                                    toggleChecked = settings.artistLogosEnabled,
                                    onToggle = appPreferences::setArtistLogosEnabled,
                                    onClick = { appPreferences.setArtistLogosEnabled(!settings.artistLogosEnabled) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "looping_artist_vid",
                                    icon = MaterialSymbolsRounded.LoopingVideo,
                                    title = strings.loopingArtistVideoTitle,
                                    subtitle = strings.loopingArtistVideoSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "looping artist video motion banner",
                                    toggleChecked = settings.loopingArtistVideoEnabled,
                                    onToggle = appPreferences::setLoopingArtistVideoEnabled,
                                    onClick = { appPreferences.setLoopingArtistVideoEnabled(!settings.loopingArtistVideoEnabled) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "lyrics_preview",
                                    icon = MaterialSymbolsRounded.Lyrics,
                                    title = strings.lyricsPreview,
                                    subtitle = strings.lyricsPreviewToggleSubtitle,
                                    category = strings.sectionAppearance,
                                    keywords = "lyrics preview hide show now playing",
                                    toggleChecked = settings.showLyricsPreview,
                                    onToggle = appPreferences::setShowLyricsPreview,
                                    onClick = { appPreferences.setShowLyricsPreview(!settings.showLyricsPreview) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "home_sections",
                                    icon = MaterialSymbolsRounded.Home,
                                    title = strings.homeSectionsTitle,
                                    subtitle = strings.sectionAppearance,
                                    category = strings.sectionAppearance,
                                    keywords = "home sections reorder hide recents top picks mood chips",
                                    onClick = { openSettingsGroup(SettingsGroup.HOME_SECTIONS) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "library_filters",
                                    icon = MaterialSymbolsRounded.LibraryMusic,
                                    title = strings.libraryFiltersTitle,
                                    subtitle = strings.sectionAppearance,
                                    category = strings.sectionAppearance,
                                    keywords = "library filters tabs reorder hide downloads playlists songs albums artists",
                                    onClick = { openSettingsGroup(SettingsGroup.LIBRARY_FILTERS) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "lyrics_sources",
                                    icon = MaterialSymbolsRounded.Lyrics,
                                    title = strings.lyricsSourcesTitle,
                                    subtitle = strings.sectionAppearance,
                                    category = strings.sectionAppearance,
                                    keywords = "lyrics sources providers priority order betterlyrics lrclib paxsenix",
                                    onClick = { openSettingsGroup(SettingsGroup.LYRICS_SOURCES) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "wifi_quality",
                                    icon = MaterialSymbolsRounded.Wifi,
                                    title = strings.wifiQualityTitle,
                                    subtitle = settings.wifiQuality.subtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "wifi streaming audio quality bitrate opus high medium low",
                                    valueLabel = localizedQualityLabel(settings.wifiQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.WIFI_QUALITY }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "mobile_quality",
                                    icon = MaterialSymbolsRounded.Sort,
                                    title = strings.mobileQualityTitle,
                                    subtitle = settings.mobileQuality.subtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "mobile data cellular streaming audio quality bitrate",
                                    valueLabel = localizedQualityLabel(settings.mobileQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.MOBILE_QUALITY }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "equalizer",
                                    icon = MaterialSymbolsRounded.Faders,
                                    title = strings.equalizerTitle,
                                    subtitle = strings.sectionAudioPlayback,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "equalizer eq graphic parametric bass treble preamp biquad sound",
                                    onClick = { showEqualizerScreen = true }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "crossfade",
                                    icon = MaterialSymbolsRounded.Faders,
                                    title = strings.crossfadeTitle,
                                    subtitle = strings.sectionAudioPlayback,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "crossfade blend transition seconds audio playback",
                                    valueLabel = if (settings.crossfadeSeconds <= 0) strings.sleepTimerOff else "${settings.crossfadeSeconds}s",
                                    onClick = { openSettingsGroup(SettingsGroup.AUDIO_PLAYBACK) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "sleep_fade",
                                    icon = MaterialSymbolsRounded.Moon,
                                    title = strings.sleepTimerFadeOutTitle,
                                    subtitle = strings.sleepTimerFadeOutSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "sleep timer fade out smooth volume",
                                    toggleChecked = settings.sleepTimerSmoothFade,
                                    onToggle = appPreferences::setSleepTimerSmoothFade,
                                    onClick = { appPreferences.setSleepTimerSmoothFade(!settings.sleepTimerSmoothFade) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "mono_audio",
                                    icon = MaterialSymbolsRounded.Headphones,
                                    title = strings.monoAudioTitle,
                                    subtitle = strings.monoAudioSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "mono audio stereo channels single earbud",
                                    toggleChecked = settings.monoAudio,
                                    onToggle = appPreferences::setMonoAudio,
                                    onClick = { appPreferences.setMonoAudio(!settings.monoAudio) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "play_next_order",
                                    icon = MaterialSymbolsRounded.PlaylistPlay,
                                    title = strings.playNextOrderTitle,
                                    subtitle = strings.sectionAudioPlayback,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "play next queue order stack fifo",
                                    onClick = { activePickerDialog = SettingsPickerDialog.PLAY_NEXT_ORDER }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "gapless",
                                    icon = MaterialSymbolsRounded.QueueMusic,
                                    title = strings.gaplessTitle,
                                    subtitle = strings.gaplessSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "gapless playback seamless transitions",
                                    toggleChecked = settings.gaplessPlayback,
                                    onToggle = appPreferences::setGaplessPlayback,
                                    onClick = { appPreferences.setGaplessPlayback(!settings.gaplessPlayback) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "volume_norm",
                                    icon = MaterialSymbolsRounded.Speaker,
                                    title = strings.volumeNormTitle,
                                    subtitle = strings.volumeNormSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "volume normalization loudness balance",
                                    toggleChecked = settings.volumeNormalization,
                                    onToggle = appPreferences::setVolumeNormalization,
                                    onClick = { appPreferences.setVolumeNormalization(!settings.volumeNormalization) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "skip_silence",
                                    icon = MaterialSymbolsRounded.FastForwardOutline,
                                    title = strings.skipSilenceTitle,
                                    subtitle = strings.skipSilenceSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "skip silence quiet passages",
                                    toggleChecked = settings.skipSilence,
                                    onToggle = appPreferences::setSkipSilence,
                                    onClick = { appPreferences.setSkipSilence(!settings.skipSilence) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "auto_resume_bt",
                                    icon = MaterialSymbolsRounded.Headphones,
                                    title = strings.autoResumeBtTitle,
                                    subtitle = strings.autoResumeBtSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "bluetooth headphones auto resume connect",
                                    toggleChecked = settings.autoResumeBluetooth,
                                    onToggle = appPreferences::setAutoResumeBluetooth,
                                    onClick = { appPreferences.setAutoResumeBluetooth(!settings.autoResumeBluetooth) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "stop_on_close",
                                    icon = MaterialSymbolsRounded.Close,
                                    title = strings.stopPlaybackOnCloseTitle,
                                    subtitle = strings.stopPlaybackOnCloseSubtitle,
                                    category = strings.sectionAudioPlayback,
                                    keywords = "stop playback app closed task removed swipe away",
                                    toggleChecked = settings.stopPlaybackOnTaskRemoved,
                                    onToggle = appPreferences::setStopPlaybackOnTaskRemoved,
                                    onClick = { appPreferences.setStopPlaybackOnTaskRemoved(!settings.stopPlaybackOnTaskRemoved) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "download_quality",
                                    icon = MaterialSymbolsRounded.Download,
                                    title = strings.downloadQualityTitle,
                                    subtitle = settings.downloadQuality.subtitle,
                                    category = strings.sectionDownloadsStorage,
                                    keywords = "download offline audio quality bitrate",
                                    valueLabel = localizedQualityLabel(settings.downloadQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.DOWNLOAD_QUALITY }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "download_wifi_only",
                                    icon = MaterialSymbolsRounded.Wifi,
                                    title = strings.downloadWifiOnlyTitle,
                                    subtitle = strings.downloadWifiOnlySubtitle,
                                    category = strings.sectionDownloadsStorage,
                                    keywords = "download wifi only cellular mobile data",
                                    toggleChecked = settings.downloadOverWifiOnly,
                                    onToggle = appPreferences::setDownloadOverWifiOnly,
                                    onClick = { appPreferences.setDownloadOverWifiOnly(!settings.downloadOverWifiOnly) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "cache_storage",
                                    icon = MaterialSymbolsRounded.Download,
                                    title = strings.storageBreakdownTitle,
                                    subtitle = strings.sectionDownloadsStorage,
                                    category = strings.sectionDownloadsStorage,
                                    keywords = "cache size limit clear storage audio image disk space",
                                    onClick = { openSettingsGroup(SettingsGroup.DOWNLOADS_STORAGE) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "hide_short_local",
                                    icon = MaterialSymbolsRounded.MusicNote,
                                    title = strings.hideShortLocalAudioTitle,
                                    subtitle = strings.hideShortLocalAudioSubtitle,
                                    category = strings.tabLocalFiles,
                                    keywords = "local files hide short audio clips ringtones",
                                    toggleChecked = settings.hideShortLocalAudio,
                                    onToggle = appPreferences::setHideShortLocalAudio,
                                    onClick = { appPreferences.setHideShortLocalAudio(!settings.hideShortLocalAudio) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "local_folders",
                                    icon = MaterialSymbolsRounded.MusicNote,
                                    title = strings.tabLocalFiles,
                                    subtitle = strings.settingsLocalFilesHubSub,
                                    category = strings.tabLocalFiles,
                                    keywords = "local audio folders directories scan mp3 flac",
                                    onClick = { openSettingsGroup(SettingsGroup.LOCAL_FILES) }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "spotify_transfer",
                                    icon = MaterialSymbolsRounded.SpotifyLogo,
                                    title = strings.settingsSpotifyTitle,
                                    subtitle = strings.settingsSpotifyDisconnectedSub,
                                    category = strings.settingsCardTitle,
                                    keywords = "spotify transfer import playlists migration",
                                    onClick = { showSpotifyScreen = true }
                                )
                            )
                            add(
                                SearchableSettingEntry(
                                    id = "updates_backup",
                                    icon = MaterialSymbolsRounded.Download,
                                    title = strings.checkForUpdatesTitle,
                                    subtitle = strings.sectionSystemIntegration,
                                    category = strings.sectionSystemIntegration,
                                    keywords = "update version backup restore export import json default links",
                                    onClick = { openSettingsGroup(SettingsGroup.SYSTEM_UPDATES) }
                                )
                            )
                        }
                        val queryTokens = trimmedSearch.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
                        val filteredSettings = allSearchableSettings.filter { entry ->
                            val haystack = "${entry.title} ${entry.subtitle} ${entry.category} ${entry.keywords}".lowercase(Locale.ROOT)
                            queryTokens.all { tok -> haystack.contains(tok) }
                        }

                        if (filteredSettings.isEmpty()) {
                            SettingsSectionCard(title = strings.settingsCardTitle) {
                                Text(
                                    text = strings.settingsSearchNoResults,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                )
                            }
                        } else {
                            SettingsSectionCard(title = "${strings.settingsCardTitle} (${filteredSettings.size})") {
                                filteredSettings.forEachIndexed { idx, item ->
                                    if (idx > 0) SettingsRowDivider()
                                    if (item.toggleChecked != null && item.onToggle != null) {
                                        SettingsToggleRow(
                                            icon = item.icon,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            checked = item.toggleChecked,
                                            onCheckedChange = item.onToggle
                                        )
                                    } else {
                                        SettingsChoiceRow(
                                            icon = item.icon,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            valueLabel = item.valueLabel,
                                            onClick = item.onClick
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                    // 1. Profile Card at the top
                    AccountSummaryCard(
                        authState = authState,
                        activeAccountKey = activeAccountKey,
                        avatarVersion = avatarVersion,
                        appPreferences = appPreferences,
                        savedAccounts = savedAccounts,
                        isAccountActive = { acc -> authManager.isAccountActive(acc, authState) },
                        isSyncing = isSyncing,
                        statusFeedback = statusFeedback,
                        onAvatarClick = {
                            if (activeAccountKey != null) {
                                showAvatarSheet = true
                            }
                        },
                        onSignInClick = {
                            statusFeedback = null
                            switchAccountMode = false
                            showWebViewLogin = true
                        },
                        onAddAnotherAccountClick = {
                            if (isSyncing) return@AccountSummaryCard
                            statusFeedback = null
                            switchAccountMode = true
                            showWebViewLogin = true
                        },
                        onSelectSavedAccount = ::onSelectSavedAccount,
                        onRemoveSavedAccount = { acc ->
                            val wasActive = authManager.removeSavedAccount(acc.id)
                            if (wasActive) {
                                streamResolver.clearStreamUrlCache()
                                scope.launch { musicRepository.clearRemoteSyncedAccountLibrary() }
                            }
                            Toast.makeText(
                                context,
                                "Removed ${acc.accountName}",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onSignOutClick = {
                            authManager.signOut()
                            streamResolver.clearStreamUrlCache()
                            scope.launch { musicRepository.clearRemoteSyncedAccountLibrary() }
                            appPreferences.addSyncLog("Signed out of Google account")
                            statusFeedback = null
                        }
                    )

                    // 2. Grouped Settings Categories
                    SettingsSectionCard(title = strings.settingsCardTitle) {
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Bedtime,
                            title = strings.sectionAppearance,
                            subtitle = strings.settingsAppearanceHubSub,
                            valueLabel = null,
                            onClick = { openSettingsGroup(SettingsGroup.APPEARANCE_LANGUAGE) }
                        )
                        SettingsRowDivider()
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Faders,
                            title = strings.sectionAudioPlayback,
                            subtitle = strings.settingsAudioHubSub,
                            valueLabel = null,
                            onClick = { openSettingsGroup(SettingsGroup.AUDIO_PLAYBACK) }
                        )
                        SettingsRowDivider()
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.Download,
                            title = strings.sectionDownloadsStorage,
                            subtitle = strings.settingsDownloadsHubSub,
                            valueLabel = null,
                            onClick = { openSettingsGroup(SettingsGroup.DOWNLOADS_STORAGE) }
                        )
                        SettingsRowDivider()
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.MusicNote,
                            title = strings.tabLocalFiles,
                            subtitle = strings.settingsLocalFilesHubSub,
                            valueLabel = null,
                            onClick = { openSettingsGroup(SettingsGroup.LOCAL_FILES) }
                        )
                        SettingsRowDivider()
                        val spotifySubtitle = when (val st = spotifyAuthState) {
                            is SpotifyAuthState.Connected -> "${strings.labelConnectedAs} ${st.displayName} • ${strings.settingsSpotifyConnectedSuffix}"
                            SpotifyAuthState.Disconnected -> strings.settingsSpotifyDisconnectedSub
                        }
                        SettingsChoiceRow(
                            icon = MaterialSymbolsRounded.SpotifyLogo,
                            title = strings.settingsSpotifyTitle,
                            subtitle = spotifySubtitle,
                            valueLabel = if (spotifyAuthState is SpotifyAuthState.Connected) strings.labelConnected else null,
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
                            subtitle = strings.settingsSystemHubSub,
                            valueLabel = updateBadge,
                            onClick = { openSettingsGroup(SettingsGroup.SYSTEM_UPDATES) }
                        )
                    }
                    }
                }

                // Pure Progressive Blur Top Bar ONLY (zero pinned title or black scrim)
                if (progressiveBlurTopBar) {
                    ProgressiveBlurTopBarOverlay(
                        backdrop = profileBackdrop,
                        enabled = true,
                        solidFallbackColor = Color.Transparent,
                        extraFadeHeight = 32.dp,
                        blurRadius = 28.dp,
                        blurStrength = hubBlurStrength,
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(38.dp)
                        )
                    }
                }
            }
        } else {
            // Dedicated Category Sub-Screen with ONLY top-left Back button pinned over pure progressive blur
            val subScrollState = groupScrollStates.getValue(selectedGroup)
            val subBackdrop = rememberLiquidGlassBackdropState()
            val subBlurStrength = (subScrollState.value.toFloat() / blurRampPx).coerceIn(0f, 1f)
            val groupTitle = when (selectedGroup) {
                SettingsGroup.APPEARANCE_LANGUAGE -> strings.sectionAppearance
                SettingsGroup.HOME_SECTIONS -> strings.homeSectionsTitle
                SettingsGroup.LIBRARY_FILTERS -> strings.libraryFiltersTitle
                SettingsGroup.LYRICS_SOURCES -> strings.lyricsSourcesTitle
                SettingsGroup.AUDIO_PLAYBACK -> strings.sectionAudioPlayback
                SettingsGroup.DOWNLOADS_STORAGE -> strings.sectionDownloadsStorage
                SettingsGroup.LOCAL_FILES -> strings.tabLocalFiles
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
                    // Scrollable Sub-Page Title (scrolls away cleanly; ONLY top-left Back button follows scroll)
                    Text(
                        text = groupTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    when (selectedGroup) {
                        SettingsGroup.APPEARANCE_LANGUAGE -> {
                            SettingsSectionCard(title = strings.sectionTheme) {
                                val appearanceLabel = when (settings.appearanceMode) {
                                    AppAppearanceMode.SYSTEM -> strings.appearanceSystem
                                    AppAppearanceMode.DARK -> strings.appearanceDark
                                    AppAppearanceMode.LIGHT -> strings.appearanceLight
                                }
                                val appearanceSub = when (settings.appearanceMode) {
                                    AppAppearanceMode.SYSTEM -> strings.appearanceSystemSub
                                    AppAppearanceMode.DARK -> strings.appearanceDarkSub
                                    AppAppearanceMode.LIGHT -> strings.appearanceLightSub
                                }
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Bedtime,
                                    title = strings.appearanceModeTitle,
                                    subtitle = appearanceSub,
                                    valueLabel = appearanceLabel,
                                    onClick = { activePickerDialog = SettingsPickerDialog.APPEARANCE_MODE }
                                )
                                AnimatedVisibility(
                                    visible = isDarkProfile,
                                    enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SettingsRowDivider()
                                        SettingsToggleRow(
                                            icon = MaterialSymbolsRounded.Moon,
                                            title = strings.amoledBlackTitle,
                                            subtitle = strings.amoledBlackSubtitle,
                                            checked = settings.amoledBlackEnabled,
                                            onCheckedChange = appPreferences::setAmoledBlackEnabled,
                                            isSubToggle = true
                                        )
                                    }
                                }
                                SettingsRowDivider()
                                val currentAccentPreview = com.amil.treblewave.ui.theme.resolveAccentColor(
                                    accentColorArgb = settings.accentColorArgb,
                                    darkTheme = isDarkProfile
                                )
                                val currentAccentLabel = when (settings.accentColorArgb) {
                                    AppPreferences.DEFAULT_ACCENT_COLOR_ARGB -> strings.accentColorApplePink
                                    AppPreferences.MONOCHROME_ACCENT_ARGB -> strings.accentColorMonochrome
                                    else -> String.format(Locale.US, "#%06X", settings.accentColorArgb and 0x00FFFFFF)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showAccentColorSheet = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Palette,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.accentColorTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurface
                                        )
                                        Text(
                                            text = currentAccentLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(currentAccentPreview, CircleShape)
                                            .border(
                                                width = 1.25.dp,
                                                color = cs.outlineVariant.copy(alpha = 0.7f),
                                                shape = CircleShape
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            SettingsSectionCard(title = strings.sectionLanguage) {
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

                            SettingsSectionCard(title = strings.sectionVisualEffectsNowPlaying) {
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
                                AnimatedVisibility(
                                    visible = settings.edgeToEdgeNowPlayingArt,
                                    enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SettingsRowDivider()
                                        SettingsToggleRow(
                                            icon = MaterialSymbolsRounded.FrameCorners,
                                            title = strings.tallCoverArtTitle,
                                            subtitle = strings.tallCoverArtSubtitle,
                                            checked = settings.tallCoverArtEnabled,
                                            onCheckedChange = appPreferences::setTallCoverArtEnabled,
                                            isSubToggle = true
                                        )
                                    }
                                }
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
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.ArtistLogo,
                                    title = strings.artistLogosTitle,
                                    subtitle = strings.artistLogosSubtitle,
                                    checked = settings.artistLogosEnabled,
                                    onCheckedChange = appPreferences::setArtistLogosEnabled
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.LoopingVideo,
                                    title = strings.loopingArtistVideoTitle,
                                    subtitle = strings.loopingArtistVideoSubtitle,
                                    checked = settings.loopingArtistVideoEnabled,
                                    onCheckedChange = appPreferences::setLoopingArtistVideoEnabled
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Lyrics,
                                    title = strings.lyricsPreview,
                                    subtitle = strings.lyricsPreviewToggleSubtitle,
                                    checked = settings.showLyricsPreview,
                                    onCheckedChange = appPreferences::setShowLyricsPreview
                                )
                            }

                            SettingsSectionCard(title = strings.sectionLibraryAndLyrics) {
                                val visibleHomeCount = HomeSection.DEFAULT_ORDER.count { it !in settings.hiddenHomeSections }
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Home,
                                    title = strings.homeSectionsTitle,
                                    subtitle = if (settings.hiddenHomeSections.isEmpty()) {
                                        strings.homeSectionsAllVisible
                                    } else {
                                        "${strings.homeSectionsShowingPrefix} $visibleHomeCount / ${HomeSection.DEFAULT_ORDER.size} ${strings.homeSectionsUnit}"
                                    },
                                    valueLabel = "$visibleHomeCount/${HomeSection.DEFAULT_ORDER.size}",
                                    onClick = { openSettingsGroup(SettingsGroup.HOME_SECTIONS) }
                                )
                                SettingsRowDivider()
                                val visibleFilterCount = LibraryTab.entries.count { it.name !in settings.hiddenLibraryFilters }
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.LibraryMusic,
                                    title = strings.libraryFiltersTitle,
                                    subtitle = if (settings.hiddenLibraryFilters.isEmpty()) {
                                        strings.libraryFiltersAllVisible
                                    } else {
                                        "${strings.libraryFiltersShowingPrefix} $visibleFilterCount / ${LibraryTab.entries.size} ${strings.libraryFiltersFiltersUnit}"
                                    },
                                    valueLabel = "$visibleFilterCount/${LibraryTab.entries.size}",
                                    onClick = { openSettingsGroup(SettingsGroup.LIBRARY_FILTERS) }
                                )
                                SettingsRowDivider()
                                val enabledSources = settings.enabledLyricsProvidersInOrder
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Lyrics,
                                    title = strings.lyricsSourcesTitle,
                                    subtitle = "${strings.lyricsSourcesSubtitlePrefix} (${enabledSources.first().label})",
                                    valueLabel = "${enabledSources.size}/${LyricsProvider.DEFAULT_SOURCE_ORDER.size}",
                                    onClick = { openSettingsGroup(SettingsGroup.LYRICS_SOURCES) }
                                )
                            }
                        }

                        SettingsGroup.HOME_SECTIONS -> {
                            val orderedHomeSections = UserSettings.normalizeHomeSectionOrder(settings.homeSectionOrder)
                            ReorderableToggleManagerCard(
                                items = orderedHomeSections,
                                itemKey = { it.name },
                                itemTitle = { section ->
                                    when (section) {
                                        HomeSection.MOOD_CHIPS -> strings.sectionMoodChips
                                        HomeSection.RECENTS -> strings.sectionRecents
                                        HomeSection.NEW_RELEASES -> strings.sectionNewReleases
                                        HomeSection.TOP_PICKS -> strings.sectionTopPicks
                                        HomeSection.FAVOURITE_ARTISTS -> strings.sectionFavouriteArtists
                                        HomeSection.RECOMMENDED_ALBUMS -> strings.sectionRecommendedAlbums
                                        HomeSection.FROM_YOUR_LIBRARY -> strings.sectionFromYourLibrary
                                        HomeSection.FROM_THE_COMMUNITY -> strings.sectionFromTheCommunity
                                        HomeSection.FORGOTTEN_FAVORITES -> strings.sectionForgottenFavorites
                                        HomeSection.FEATURED_PLAYLISTS -> strings.sectionFeaturedPlaylists
                                        HomeSection.MIXES_FOR_YOU -> strings.sectionMixesForYou
                                        HomeSection.PODCASTS -> strings.sectionPodcasts
                                    }
                                },
                                itemSubtitle = { section, isVisible ->
                                    if (isVisible) strings.sectionShownOnHome else strings.sectionHiddenFromHome
                                },
                                isItemVisible = { it !in settings.hiddenHomeSections },
                                dragHint = strings.homeSectionsDragHint,
                                sectionHeader = strings.homeSectionsOrderHeader,
                                resetButtonLabel = strings.resetHomeSectionsButton,
                                showIndexPrefix = true,
                                onToggleVisible = appPreferences::setHomeSectionVisible,
                                onMove = appPreferences::moveHomeSection,
                                onReset = appPreferences::resetHomeSectionsConfig
                            )
                        }

                        SettingsGroup.LIBRARY_FILTERS -> {
                            val orderedTabs = UserSettings.normalizeLibraryFilterOrder(settings.libraryFilterOrder)
                                .mapNotNull { key -> LibraryTab.entries.firstOrNull { it.name == key } }
                            ReorderableToggleManagerCard(
                                items = orderedTabs,
                                itemKey = { it.name },
                                itemTitle = { tab ->
                                    when (tab) {
                                        LibraryTab.DOWNLOADS -> strings.tabDownloads
                                        LibraryTab.PLAYLISTS -> strings.tabPlaylists
                                        LibraryTab.SONGS -> strings.tabSongs
                                        LibraryTab.ALBUMS -> strings.tabAlbums
                                        LibraryTab.ARTISTS -> strings.tabArtists
                                        LibraryTab.LOCAL_FILES -> strings.tabLocalFiles
                                    }
                                },
                                itemSubtitle = { _, isVisible ->
                                    if (isVisible) strings.filterShownInLibrary else strings.filterHiddenFromLibrary
                                },
                                isItemVisible = { it.name !in settings.hiddenLibraryFilters },
                                dragHint = strings.libraryFiltersDragHint,
                                sectionHeader = strings.visibleLibraryFiltersSection,
                                resetButtonLabel = strings.resetLibraryFiltersButton,
                                showIndexPrefix = false,
                                onToggleVisible = { tab, checked ->
                                    appPreferences.setLibraryFilterVisible(
                                        filterKey = tab.name,
                                        visible = checked,
                                        totalAvailableFilters = LibraryTab.entries.size
                                    )
                                },
                                onMove = appPreferences::moveLibraryFilter,
                                onReset = appPreferences::resetLibraryFiltersConfig
                            )
                        }

                        SettingsGroup.LYRICS_SOURCES -> {
                            val orderedSources = UserSettings.normalizeLyricsOrder(settings.lyricsProviderOrder)
                            ReorderableToggleManagerCard(
                                items = orderedSources,
                                itemKey = { it.name },
                                itemTitle = { it.label },
                                itemSubtitle = { provider, _ -> provider.subtitle },
                                isItemVisible = { it !in settings.hiddenLyricsProviders },
                                dragHint = strings.lyricsSourcesDragHint,
                                sectionHeader = strings.lyricsSourcesPriorityHeader,
                                resetButtonLabel = strings.resetLyricsSourcesButton,
                                showIndexPrefix = true,
                                onToggleVisible = appPreferences::setLyricsProviderVisible,
                                onMove = appPreferences::moveLyricsProvider,
                                onReset = appPreferences::resetLyricsSourcesConfig
                            )
                        }

                        SettingsGroup.AUDIO_PLAYBACK -> {
                            SettingsSectionCard(title = strings.sectionAudioQualityEq) {
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Wifi,
                                    title = strings.wifiQualityTitle,
                                    subtitle = settings.wifiQuality.subtitle,
                                    valueLabel = localizedQualityLabel(settings.wifiQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.WIFI_QUALITY }
                                )
                                SettingsRowDivider()
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Sort,
                                    title = strings.mobileQualityTitle,
                                    subtitle = settings.mobileQuality.subtitle,
                                    valueLabel = localizedQualityLabel(settings.mobileQuality),
                                    onClick = { activePickerDialog = SettingsPickerDialog.MOBILE_QUALITY }
                                )
                                SettingsRowDivider()
                                val activeEqPreset = if (settings.eqMode == EqMode.PARAMETRIC) {
                                    settings.parametricPresetName
                                } else {
                                    settings.eqPresetName
                                }
                                val eqModeDisplay = if (settings.eqMode == EqMode.PARAMETRIC) {
                                    strings.eqModeParametric
                                } else {
                                    strings.eqModeGraphic
                                }
                                val eqSubtitle = if (settings.eqEnabled) {
                                    "$eqModeDisplay • $activeEqPreset"
                                } else {
                                    strings.equalizerSubtitleOff
                                }
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.Faders,
                                    title = strings.equalizerTitle,
                                    subtitle = eqSubtitle,
                                    valueLabel = if (settings.eqEnabled) activeEqPreset else null,
                                    onClick = { showEqualizerScreen = true }
                                )
                            }

                            SettingsSectionCard(title = strings.sectionPlaybackBehavior) {
                                CrossfadeSliderBlock(
                                    seconds = settings.crossfadeSeconds,
                                    onSecondsChange = appPreferences::setCrossfadeSeconds
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Moon,
                                    title = strings.sleepTimerFadeOutTitle,
                                    subtitle = strings.sleepTimerFadeOutSubtitle,
                                    checked = settings.sleepTimerSmoothFade,
                                    onCheckedChange = appPreferences::setSleepTimerSmoothFade
                                )
                                SettingsRowDivider()
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.Headphones,
                                    title = strings.monoAudioTitle,
                                    subtitle = strings.monoAudioSubtitle,
                                    checked = settings.monoAudio,
                                    onCheckedChange = appPreferences::setMonoAudio
                                )
                                SettingsRowDivider()
                                SettingsChoiceRow(
                                    icon = MaterialSymbolsRounded.PlaylistPlay,
                                    title = strings.playNextOrderTitle,
                                    subtitle = if (settings.playNextOrder == PlayNextOrder.IN_ORDER) {
                                        strings.playNextOrderInOrderSub
                                    } else {
                                        strings.playNextOrderMostRecentSub
                                    },
                                    valueLabel = if (settings.playNextOrder == PlayNextOrder.IN_ORDER) {
                                        strings.playNextOrderInOrder
                                    } else {
                                        strings.playNextOrderMostRecentShort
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
                                    icon = MaterialSymbolsRounded.FastForwardOutline,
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
                                    title = strings.stopPlaybackOnCloseTitle,
                                    subtitle = strings.stopPlaybackOnCloseSubtitle,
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
                            SettingsSectionCard(title = strings.sectionLocalAudioLibrary) {
                                SettingsToggleRow(
                                    icon = MaterialSymbolsRounded.MusicNote,
                                    title = strings.hideShortLocalAudioTitle,
                                    subtitle = strings.hideShortLocalAudioSubtitle,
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
                    solidFallbackColor = Color.Transparent,
                    extraFadeHeight = 28.dp,
                    blurRadius = 28.dp,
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
                                .clickable {
                                    activeSettingsGroupName = when (selectedGroup) {
                                        SettingsGroup.HOME_SECTIONS,
                                        SettingsGroup.LIBRARY_FILTERS,
                                        SettingsGroup.LYRICS_SOURCES ->
                                            SettingsGroup.APPEARANCE_LANGUAGE.name
                                        else -> null
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.ArrowBack,
                                contentDescription = "Back",
                                tint = if (isDarkProfile) Color.White else Color(0xFF111111),
                                modifier = Modifier.size(22.dp)
                            )
                        }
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
    activeAccountKey: String?,
    avatarVersion: Int,
    appPreferences: AppPreferences,
    savedAccounts: List<SavedAccount>,
    isAccountActive: (SavedAccount) -> Boolean,
    isSyncing: Boolean,
    statusFeedback: String?,
    onAvatarClick: () -> Unit,
    onSignInClick: () -> Unit,
    onAddAnotherAccountClick: () -> Unit,
    onSelectSavedAccount: (SavedAccount) -> Unit,
    onRemoveSavedAccount: (SavedAccount) -> Unit,
    onSignOutClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    var showSwitchDropdown by remember { mutableStateOf(false) }
    var switchButtonAnchorBounds by remember { mutableStateOf<Rect?>(null) }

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
                        ProfileAvatarView(
                            accountKey = activeAccountKey,
                            googleAvatarUrl = authState.avatarUrl,
                            accountName = authState.accountName,
                            avatarVersion = avatarVersion,
                            appPreferences = appPreferences,
                            size = 56.dp,
                            placeholderIconSize = 34.dp,
                            showEditBadge = true,
                            onClick = onAvatarClick
                        )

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
                            onClick = { showSwitchDropdown = true },
                            enabled = !isSyncing,
                            selected = true,
                            height = 42.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            contentColor = cs.primary,
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { coords ->
                                    switchButtonAnchorBounds = coords.boundsInWindow()
                                }
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = cs.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.actionSyncing,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = strings.actionSwitchAccount,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        LiquidGlassActionPillButton(
                            onClick = onSignOutClick,
                            enabled = !isSyncing,
                            height = 42.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            contentColor = cs.onSurface,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = strings.actionSignOut,
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    LiquidGlassAnchoredDropdownMenu(
                        expanded = showSwitchDropdown,
                        onDismissRequest = { showSwitchDropdown = false },
                        anchorBoundsInWindow = switchButtonAnchorBounds,
                        minWidth = 250.dp,
                        maxWidth = 310.dp,
                        maxHeight = 380.dp,
                        cornerRadius = 20.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = strings.savedAccountsHeader,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )

                            savedAccounts.forEach { acc ->
                                val isActive = isAccountActive(acc)
                                SavedAccountDropdownRow(
                                    account = acc,
                                    avatarVersion = avatarVersion,
                                    appPreferences = appPreferences,
                                    isActive = isActive,
                                    onSelect = {
                                        showSwitchDropdown = false
                                        if (!isActive) onSelectSavedAccount(acc)
                                    },
                                    onRemove = {
                                        onRemoveSavedAccount(acc)
                                        if (savedAccounts.size <= 1) {
                                            showSwitchDropdown = false
                                        }
                                    }
                                )
                            }

                            HorizontalDivider(
                                color = cs.outlineVariant.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSwitchDropdown = false
                                        onAddAnotherAccountClick()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = MaterialSymbolsRounded.Add,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = strings.addAnotherAccount,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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

                    if (savedAccounts.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(cs.surfaceContainerHigh.copy(alpha = 0.55f))
                                .border(
                                    width = 0.75.dp,
                                    color = cs.outlineVariant.copy(alpha = 0.30f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = strings.savedAccountsHeader,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                            savedAccounts.forEachIndexed { idx, acc ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = cs.outlineVariant.copy(alpha = 0.25f),
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                                SavedAccountDropdownRow(
                                    account = acc,
                                    avatarVersion = avatarVersion,
                                    appPreferences = appPreferences,
                                    isActive = false,
                                    onSelect = { onSelectSavedAccount(acc) },
                                    onRemove = { onRemoveSavedAccount(acc) }
                                )
                            }
                        }
                    }

                    LiquidGlassActionPillButton(
                        onClick = onSignInClick,
                        primary = true,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (savedAccounts.isNotEmpty()) strings.addAnotherAccount else strings.actionSignInWithGoogle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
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
private fun ProfileAvatarView(
    accountKey: String?,
    googleAvatarUrl: String?,
    accountName: String,
    avatarVersion: Int,
    appPreferences: AppPreferences,
    size: Dp,
    placeholderIconSize: Dp,
    showEditBadge: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val source = remember(accountKey, avatarVersion) {
        if (accountKey != null) appPreferences.getAccountAvatarSource(accountKey) else AvatarSource.USE_GOOGLE
    }
    val customBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = accountKey,
        key2 = avatarVersion,
        key3 = source
    ) {
        value = if (accountKey != null && source == AvatarSource.USE_CUSTOM) {
            withContext(Dispatchers.IO) {
                ProfileAvatarStore.loadCustomAvatarBitmap(context, accountKey)
            }
        } else {
            null
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        val localBmp = customBitmap
        when {
            localBmp != null -> {
                Image(
                    bitmap = localBmp.asImageBitmap(),
                    contentDescription = accountName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
            !googleAvatarUrl.isNullOrBlank() -> {
                ArtworkImage(
                    videoId = null,
                    thumbnailUrl = googleAvatarUrl,
                    contentDescription = accountName,
                    cornerRadius = size / 2f,
                    targetSizePx = 256,
                    placeholderIcon = MaterialSymbolsRounded.AccountCircleFilled,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(cs.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                        contentDescription = accountName,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(placeholderIconSize)
                    )
                }
            }
        }

        if (showEditBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(0xE6141414))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Camera,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfilePhotoPickerBottomSheet(
    accountKey: String,
    googleAvatarUrl: String?,
    accountName: String,
    avatarVersion: Int,
    appPreferences: AppPreferences,
    hasCustomPhoto: Boolean,
    activeSource: AvatarSource,
    onChooseFromGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onToggleGoogleVsCustom: () -> Unit,
    onRemoveCustomPhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme

    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ProfileAvatarView(
                    accountKey = accountKey,
                    googleAvatarUrl = googleAvatarUrl,
                    accountName = accountName,
                    avatarVersion = avatarVersion,
                    appPreferences = appPreferences,
                    size = 48.dp,
                    placeholderIconSize = 28.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.profilePhotoTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = accountName,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(6.dp))

            ProfilePhotoOptionRow(
                icon = MaterialSymbolsRounded.AddPhotoAlternate,
                label = strings.profilePhotoGallery,
                tint = Color.White,
                onClick = onChooseFromGallery
            )

            ProfilePhotoOptionRow(
                icon = MaterialSymbolsRounded.Camera,
                label = strings.profilePhotoCamera,
                tint = Color.White,
                onClick = onTakePhoto
            )

            if (hasCustomPhoto) {
                ProfilePhotoOptionRow(
                    icon = if (activeSource == AvatarSource.USE_CUSTOM) {
                        MaterialSymbolsRounded.AccountCircleFilled
                    } else {
                        MaterialSymbolsRounded.Person
                    },
                    label = if (activeSource == AvatarSource.USE_CUSTOM) {
                        strings.profilePhotoUseGoogle
                    } else {
                        strings.profilePhotoUseCustom
                    },
                    tint = Color.White,
                    onClick = onToggleGoogleVsCustom
                )

                HorizontalDivider(
                    color = cs.outlineVariant.copy(alpha = 0.30f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                ProfilePhotoOptionRow(
                    icon = MaterialSymbolsRounded.Delete,
                    label = strings.profilePhotoRemoveCustom,
                    tint = cs.error,
                    onClick = onRemoveCustomPhoto
                )
            }
        }
    }
}

@Composable
private fun ProfilePhotoOptionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}

@Composable
private fun SavedAccountDropdownRow(
    account: SavedAccount,
    avatarVersion: Int,
    appPreferences: AppPreferences,
    isActive: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatarView(
            accountKey = account.id,
            googleAvatarUrl = account.avatarUrl,
            accountName = account.accountName,
            avatarVersion = avatarVersion,
            appPreferences = appPreferences,
            size = 34.dp,
            placeholderIconSize = 22.dp
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.accountName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) cs.primary else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = account.accountHandle?.takeIf { it.isNotBlank() }
                ?: if (isActive) strings.activeAccountLabel else strings.tapToSwitchLabel
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isActive) {
            Icon(
                imageVector = MaterialSymbolsRounded.Check,
                contentDescription = "Active",
                tint = cs.primary,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(18.dp)
            )
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = MaterialSymbolsRounded.Close,
                contentDescription = "Remove saved account",
                tint = cs.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp)
            )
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
    val strings = LocalAppStrings.current
    val options = UserSettings.CACHE_SIZE_OPTIONS_MB
    val normalizedMb = UserSettings.nearestCacheOptionMb(currentLimitMb)
    val initialIndex = options.indexOf(normalizedMb).coerceAtLeast(0)
    var sliderPosition by remember(initialIndex) { mutableStateOf(initialIndex.toFloat()) }
    val activeIndex = sliderPosition.roundToInt().coerceIn(0, options.lastIndex)
    val activeMb = options[activeIndex]
    val activeLabel = if (activeMb <= 0) strings.cacheUnlimited else UserSettings.formatCacheLimitMb(activeMb)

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
                    text = strings.cacheSizeLimitTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (activeMb <= 0) {
                        strings.cacheSizeNeverEvictSub
                    } else {
                        strings.cacheSizeCombinedSub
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
                text = strings.cacheUnlimited,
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
    onCheckedChange: (Boolean) -> Unit,
    isSubToggle: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(
                start = if (isSubToggle) 32.dp else 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSubToggle) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(cs.primary.copy(alpha = 0.35f))
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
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
            LiquidGlassActionPillButton(
                onClick = onDismiss,
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) {
                Text(closeLabel, style = MaterialTheme.typography.labelLarge)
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
    val strings = LocalAppStrings.current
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
                    text = strings.localMusicFoldersTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Text(
                    text = if (directories.isEmpty()) {
                        strings.localFoldersScanningAll
                    } else {
                        "${directories.size} ${if (directories.size == 1) strings.localFolderSelectedSingular else strings.localFoldersSelectedUnit}"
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
                    text = if (directories.isEmpty()) strings.actionChooseFolder else strings.actionAddAnotherFolder,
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
                        text = strings.actionScanAll,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun CrossfadeSliderBlock(
    seconds: Int,
    onSecondsChange: (Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val strings = LocalAppStrings.current
    val clamped = seconds.coerceIn(0, UserSettings.MAX_CROSSFADE_SECONDS)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(icon = MaterialSymbolsRounded.Sync)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.crossfadeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Text(
                    text = if (clamped == 0) {
                        strings.crossfadeOffSubtitle
                    } else {
                        "${strings.crossfadeActivePrefix} $clamped ${if (clamped == 1) strings.secondSingular else strings.secondsUnit}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = if (clamped > 0) cs.primaryContainer else cs.surfaceContainerHigh
            ) {
                Text(
                    text = if (clamped == 0) strings.sleepTimerOff else "${clamped}s",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (clamped > 0) cs.onPrimaryContainer else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Slider(
            value = clamped.toFloat(),
            onValueChange = { raw ->
                onSecondsChange(raw.roundToInt().coerceIn(0, UserSettings.MAX_CROSSFADE_SECONDS))
            },
            valueRange = 0f..UserSettings.MAX_CROSSFADE_SECONDS.toFloat(),
            steps = UserSettings.MAX_CROSSFADE_SECONDS - 1,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(strings.sleepTimerOff, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text("5s", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text("10s", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text("15s", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun <T> ReorderableToggleManagerCard(
    items: List<T>,
    itemKey: (T) -> String,
    itemTitle: (T) -> String,
    itemSubtitle: (T, Boolean) -> String,
    isItemVisible: (T) -> Boolean,
    dragHint: String,
    sectionHeader: String,
    resetButtonLabel: String,
    showIndexPrefix: Boolean,
    onToggleVisible: (T, Boolean) -> Unit,
    onMove: (Int, Int) -> Unit,
    onReset: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val defaultRowHeightPx = with(density) { 64.dp.toPx() }

    var draggedItemKey by remember { mutableStateOf<String?>(null) }
    var dragVisualOffsetY by remember { mutableFloatStateOf(0f) }
    var measuredRowHeightPx by remember { mutableFloatStateOf(defaultRowHeightPx) }

    val latestItems by rememberUpdatedState(items)
    val latestItemKey by rememberUpdatedState(itemKey)
    val latestOnMove by rememberUpdatedState(onMove)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = dragHint,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        SettingsSectionCard(title = sectionHeader) {
            items.forEachIndexed { idx, item ->
                val stableKey = itemKey(item)
                key(stableKey) {
                    val isVisible = isItemVisible(item)
                    val isBeingDragged = draggedItemKey == stableKey
                    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isBeingDragged) 2f else 0f)
                            .onSizeChanged { sz ->
                                if (sz.height > 0 && !isBeingDragged) {
                                    measuredRowHeightPx = sz.height.toFloat()
                                }
                            }
                            .graphicsLayer {
                                translationY = if (isBeingDragged) dragVisualOffsetY else 0f
                                scaleX = if (isBeingDragged) 1.02f else 1f
                                scaleY = if (isBeingDragged) 1.02f else 1f
                                shadowElevation = if (isBeingDragged) 16f else 0f
                            }
                    ) {
                        if (idx > 0) {
                            Box(modifier = Modifier.graphicsLayer { alpha = if (isBeingDragged) 0f else 1f }) {
                                SettingsRowDivider()
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(if (isBeingDragged) 16.dp else 0.dp))
                                .background(
                                    if (isBeingDragged) cs.surfaceContainerHigh else Color.Transparent
                                )
                                .then(
                                    if (isBeingDragged) {
                                        Modifier.border(
                                            width = 1.dp,
                                            color = cs.primary.copy(alpha = 0.35f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Queue-style drag handle (`=`) tracking untransformed window Y coordinates
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .onGloballyPositioned { handleCoords = it }
                                    .pointerInput(stableKey) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val startCoords = handleCoords ?: return@awaitEachGesture
                                            var lastWindowY = startCoords.localToWindow(down.position).y
                                            down.consume()
                                            draggedItemKey = stableKey
                                            dragVisualOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                        ?: event.changes.firstOrNull()
                                                        ?: break
                                                    if (!change.pressed) break
                                                    val curCoords = handleCoords ?: break
                                                    val curWindowY = curCoords.localToWindow(change.position).y
                                                    val windowDeltaY = curWindowY - lastWindowY
                                                    lastWindowY = curWindowY
                                                    change.consume()
                                                    if (windowDeltaY == 0f) continue

                                                    dragVisualOffsetY += windowDeltaY
                                                    val rowH = measuredRowHeightPx.coerceAtLeast(1f)
                                                    val threshold = rowH * 0.50f
                                                    var curIdx = latestItems.indexOfFirst { latestItemKey(it) == stableKey }
                                                    val lastIdx = latestItems.lastIndex
                                                    while (curIdx in 0..lastIdx) {
                                                        if (dragVisualOffsetY >= threshold && curIdx < lastIdx) {
                                                            latestOnMove(curIdx, curIdx + 1)
                                                            curIdx++
                                                            dragVisualOffsetY -= rowH
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else if (dragVisualOffsetY <= -threshold && curIdx > 0) {
                                                            latestOnMove(curIdx, curIdx - 1)
                                                            curIdx--
                                                            dragVisualOffsetY += rowH
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else {
                                                            break
                                                        }
                                                    }
                                                }
                                            } finally {
                                                if (draggedItemKey == stableKey) {
                                                    draggedItemKey = null
                                                    dragVisualOffsetY = 0f
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.DragHandle,
                                    contentDescription = "Drag to reorder",
                                    tint = if (isBeingDragged) cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                val rawTitle = itemTitle(item)
                                Text(
                                    text = if (showIndexPrefix) "${idx + 1}. $rawTitle" else rawTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isVisible) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.50f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = itemSubtitle(item, isVisible),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isVisible) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.42f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            LiquidGlassSwitch(
                                checked = isVisible,
                                onCheckedChange = { checked -> onToggleVisible(item, checked) }
                            )
                        }
                    }
                }
            }
        }

        LiquidGlassActionPillButton(
            onClick = onReset,
            height = 42.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            contentColor = cs.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = resetButtonLabel,
                style = MaterialTheme.typography.labelLarge,
                color = cs.primary
            )
        }
    }
}


