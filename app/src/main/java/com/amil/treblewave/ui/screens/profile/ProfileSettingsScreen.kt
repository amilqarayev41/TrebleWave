package com.amil.treblewave.ui.screens.profile

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.preferences.AppLanguage
import com.amil.treblewave.data.preferences.AudioQuality
import com.amil.treblewave.data.preferences.LyricsProvider
import com.amil.treblewave.data.preferences.NowPlayingBackgroundStyle
import com.amil.treblewave.data.preferences.ThemeMode
import com.amil.treblewave.data.preferences.UserSettings
import com.amil.treblewave.data.repository.StorageBreakdown
import com.amil.treblewave.di.AppContainer
import com.amil.treblewave.ui.components.ArtworkImage
import com.amil.treblewave.ui.components.OpaqueModalDialog
import com.amil.treblewave.ui.components.opaqueDialogTextFieldColors
import com.amil.treblewave.ui.i18n.LocalAppStrings
import com.amil.treblewave.ui.icons.MaterialSymbolsRounded
import com.amil.treblewave.ui.motion.LocalReducedMotion
import com.amil.treblewave.ui.motion.pressScale
import com.amil.treblewave.ui.navigation.LocalFloatingBottomInset
import com.amil.treblewave.ui.screens.auth.WebViewLoginView
import com.amil.treblewave.ui.theme.InterFontFamily
import com.amil.treblewave.ui.theme.TrebleWaveColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class SettingsPickerDialog {
    WIFI_QUALITY,
    MOBILE_QUALITY,
    DOWNLOAD_QUALITY,
    AUDIO_CACHE_LIMIT,
    IMAGE_CACHE_LIMIT,
    THEME_MODE,
    NOW_PLAYING_BG_STYLE,
    LYRICS_PROVIDER,
    APP_LANGUAGE
}

private enum class ClearCacheConfirmTarget {
    AUDIO_CACHE,
    IMAGE_CACHE
}

@Composable
fun ProfileSettingsScreen(
    appContainer: AppContainer,
    retapTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val floatingBottomInset = LocalFloatingBottomInset.current
    val strings = LocalAppStrings.current
    val scrollState = rememberScrollState()

    val authManager = appContainer.authManager
    val musicRepository = appContainer.musicRepository
    val downloadRepository = appContainer.downloadRepository
    val appPreferences = appContainer.appPreferences
    val streamResolver = appContainer.streamResolver
    val playerConnection = appContainer.playerConnection

    val authState by authManager.authState.collectAsStateWithLifecycle()
    val settings by appPreferences.settings.collectAsStateWithLifecycle()
    val storageBreakdown by downloadRepository.storageBreakdown.collectAsStateWithLifecycle()
    val syncLogs by appPreferences.syncLogs.collectAsStateWithLifecycle()
    val audioSessionId by playerConnection.audioSessionId.collectAsStateWithLifecycle()

    var showWebViewLogin by remember { mutableStateOf(false) }
    var showEqualizerScreen by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }

    var activePickerDialog by remember { mutableStateOf<SettingsPickerDialog?>(null) }
    var clearCacheTarget by remember { mutableStateOf<ClearCacheConfirmTarget?>(null) }
    var showAdvancedSection by remember { mutableStateOf(false) }
    var showManualCookieInput by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }

    LaunchedEffect(retapTrigger) {
        if (retapTrigger > 0) {
            showEqualizerScreen = false
            showWebViewLogin = false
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

    // Backup Export Launcher (JSON)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val localPlaylists = musicRepository.exportLocalPlaylistsForBackup()
                    val jsonString = appPreferences.exportBackupJson(localPlaylists)
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(jsonString.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: throw IllegalStateException("Unable to open destination file")
                }
            }
            result.fold(
                onSuccess = {
                    appPreferences.addSyncLog("Exported TrebleWave backup JSON")
                    Toast.makeText(context, "Backup exported successfully", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    Toast.makeText(
                        context,
                        "Export failed: ${err.localizedMessage ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    // Backup Restore Launcher (JSON)
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val rawJson = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                        it.readText()
                    } ?: throw IllegalStateException("Unable to read backup file")
                    val imported = appPreferences.importBackupJson(rawJson).getOrThrow()
                    if (imported.localPlaylists.isNotEmpty()) {
                        musicRepository.restoreLocalPlaylistsFromBackup(imported.localPlaylists)
                    }
                    imported
                }
            }
            result.fold(
                onSuccess = { imported ->
                    streamResolver.clearStreamUrlCache()
                    downloadRepository.applyAudioCacheLimit(imported.settings.audioCacheLimitBytes)
                    downloadRepository.applyImageCacheLimit(imported.settings.imageCacheLimitBytes)
                    Toast.makeText(
                        context,
                        "Backup restored (${imported.localPlaylists.size} local playlists)",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onFailure = { err ->
                    Toast.makeText(
                        context,
                        "Restore failed: ${err.localizedMessage ?: "Invalid backup JSON"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    fun onLoginCookieCaptured(cookie: String) {
        val saved = authManager.saveCredentials(cookie)
        if (!saved) {
            statusFeedback = "Cookie missing SAPISID / __Secure-3PAPISID."
            return
        }
        showWebViewLogin = false
        cookieInput = ""
        isSyncing = true
        statusFeedback = "Signed in. Fetching account & syncing library..."

        scope.launch {
            val accountName = musicRepository.fetchAccountProfile()
                .getOrDefault("YouTube Music Account")
            val syncResult = musicRepository.syncLibrary()
            isSyncing = false
            statusFeedback = syncResult.fold(
                onSuccess = { summary ->
                    "Signed in as $accountName • ${summary.likedSongsCount} liked, " +
                        "${summary.playlistsCount} playlists, ${summary.albumsCount} albums, " +
                        "${summary.artistsCount} artists"
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    "Signed in as $accountName (sync error: ${err.localizedMessage})"
                }
            )
        }
    }

    if (showWebViewLogin) {
        WebViewLoginView(
            onCookieCaptured = ::onLoginCookieCaptured,
            onDismiss = { showWebViewLogin = false },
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

    fun localizedQualityLabel(quality: AudioQuality): String = when (quality) {
        AudioQuality.HIGH -> strings.qualityHigh
        AudioQuality.MEDIUM -> strings.qualityMedium
        AudioQuality.LOW -> strings.qualityLow
    }

    fun localizedThemeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.PURE_BLACK -> strings.themePureBlack
        ThemeMode.DARK_GREY -> strings.themeDarkGrey
    }

    fun localizedThemeSubtitle(mode: ThemeMode): String = when (mode) {
        ThemeMode.PURE_BLACK -> strings.themePureBlackSub
        ThemeMode.DARK_GREY -> strings.themeDarkGreySub
    }

    fun localizedBgStyleLabel(style: NowPlayingBackgroundStyle): String = when (style) {
        NowPlayingBackgroundStyle.DEFAULT -> strings.nowPlayingBgDefault
        NowPlayingBackgroundStyle.SIMPLE -> strings.nowPlayingBgSimple
    }

    fun localizedBgStyleSubtitle(style: NowPlayingBackgroundStyle): String = when (style) {
        NowPlayingBackgroundStyle.DEFAULT -> strings.nowPlayingBgDefaultSub
        NowPlayingBackgroundStyle.SIMPLE -> strings.nowPlayingBgSimpleSub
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

        SettingsPickerDialog.AUDIO_CACHE_LIMIT -> {
            OptionPickerModal(
                title = strings.audioCacheLimitTitle,
                options = UserSettings.AUDIO_CACHE_OPTIONS_MB.map { mb ->
                    val label = UserSettings.formatCacheLimitMb(mb)
                    val sub = if (mb <= 0) "Never auto-evict streamed tracks" else "Auto-evicts oldest streams above $label"
                    Triple(mb, label, sub)
                },
                selected = settings.audioCacheLimitMb,
                closeLabel = strings.actionClose,
                onSelect = { mb ->
                    appPreferences.setAudioCacheLimitMb(mb)
                    val newLimitBytes = if (mb <= 0) Long.MAX_VALUE else mb.toLong() * 1024L * 1024L
                    downloadRepository.applyAudioCacheLimit(newLimitBytes)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.IMAGE_CACHE_LIMIT -> {
            OptionPickerModal(
                title = strings.imageCacheLimitTitle,
                options = UserSettings.IMAGE_CACHE_OPTIONS_MB.map { mb ->
                    val label = UserSettings.formatCacheLimitMb(mb)
                    Triple(mb, label, strings.imageCacheLimitSubtitle)
                },
                selected = settings.imageCacheLimitMb,
                closeLabel = strings.actionClose,
                onSelect = { mb ->
                    appPreferences.setImageCacheLimitMb(mb)
                    downloadRepository.applyImageCacheLimit(mb.toLong() * 1024L * 1024L)
                    activePickerDialog = null
                },
                onDismiss = { activePickerDialog = null }
            )
        }

        SettingsPickerDialog.THEME_MODE -> {
            OptionPickerModal(
                title = strings.themeModeTitle,
                options = ThemeMode.entries.map {
                    Triple(it, localizedThemeLabel(it), localizedThemeSubtitle(it))
                },
                selected = settings.themeMode,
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

        SettingsPickerDialog.LYRICS_PROVIDER -> {
            OptionPickerModal(
                title = strings.lyricsProviderTitle,
                options = LyricsProvider.entries.map {
                    Triple(it, it.label, it.subtitle)
                },
                selected = settings.lyricsProvider,
                closeLabel = strings.actionClose,
                onSelect = { provider ->
                    appPreferences.setLyricsProvider(provider)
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
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = TrebleWaveColors.Gray80,
                    lineHeight = 20.sp
                )
            },
            actions = {
                TextButton(onClick = { clearCacheTarget = null }) {
                    Text(strings.actionCancel, color = TrebleWaveColors.Gray80)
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
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }

    // --- Main Scrollable Profile & Settings UI ---
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TrebleWaveColors.Black)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = floatingBottomInset + 28.dp
            ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = strings.profileSettingsTitle,
            fontFamily = InterFontFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.White
        )

        // 1. Account Summary Header
        AccountSummaryCard(
            authState = authState,
            isSyncing = isSyncing,
            statusFeedback = statusFeedback,
            onSignInClick = {
                statusFeedback = null
                showWebViewLogin = true
            },
            onSyncLibraryClick = {
                if (isSyncing) return@AccountSummaryCard
                isSyncing = true
                statusFeedback = strings.actionSyncing
                scope.launch {
                    runCatching { musicRepository.fetchAccountProfile() }
                    val res = musicRepository.syncLibrary()
                    isSyncing = false
                    statusFeedback = res.fold(
                        onSuccess = { summary ->
                            "Synced ${summary.likedSongsCount} liked • ${summary.playlistsCount} playlists • " +
                                "${summary.albumsCount} albums • ${summary.artistsCount} artists"
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            "Sync error: ${err.localizedMessage ?: "Failed"}"
                        }
                    )
                }
            },
            onSignOutClick = {
                authManager.signOut()
                appPreferences.addSyncLog("Signed out of Google account")
                statusFeedback = "Signed out."
            }
        )

        // 2. Audio & Playback Section
        SettingsSectionCard(title = strings.sectionAudioPlayback) {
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
            val eqSubtitle = if (settings.eqEnabled) {
                val preampSign = if (settings.eqPreampDb >= 0f) "+" else ""
                "${settings.eqPresetName} • ${strings.equalizerPreampLabel} $preampSign${String.format(Locale.US, "%.1f", settings.eqPreampDb)} dB"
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
            SettingsRowDivider()
            SettingsChoiceRow(
                icon = MaterialSymbolsRounded.Lyrics,
                title = strings.lyricsProviderTitle,
                subtitle = settings.lyricsProvider.subtitle,
                valueLabel = settings.lyricsProvider.label,
                onClick = { activePickerDialog = SettingsPickerDialog.LYRICS_PROVIDER }
            )
        }

        // 3. Downloads & Storage Section
        SettingsSectionCard(title = strings.sectionDownloadsStorage) {
            SettingsChoiceRow(
                icon = MaterialSymbolsRounded.Download,
                title = strings.downloadQualityTitle,
                subtitle = settings.downloadQuality.subtitle,
                valueLabel = localizedQualityLabel(settings.downloadQuality),
                onClick = { activePickerDialog = SettingsPickerDialog.DOWNLOAD_QUALITY }
            )
            SettingsRowDivider()
            SettingsChoiceRow(
                icon = MaterialSymbolsRounded.Storage,
                title = strings.audioCacheLimitTitle,
                subtitle = strings.audioCacheLimitSubtitle,
                valueLabel = settings.audioCacheLimitLabel,
                onClick = { activePickerDialog = SettingsPickerDialog.AUDIO_CACHE_LIMIT }
            )
            SettingsRowDivider()
            SettingsChoiceRow(
                icon = MaterialSymbolsRounded.Album,
                title = strings.imageCacheLimitTitle,
                subtitle = strings.imageCacheLimitSubtitle,
                valueLabel = settings.imageCacheLimitLabel,
                onClick = { activePickerDialog = SettingsPickerDialog.IMAGE_CACHE_LIMIT }
            )
            SettingsRowDivider()

            // Live Storage Usage Breakdown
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

        // 4. Appearance & Language Section
        SettingsSectionCard(title = strings.sectionAppearance) {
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
            SettingsRowDivider()
            SettingsChoiceRow(
                icon = MaterialSymbolsRounded.Bedtime,
                title = strings.themeModeTitle,
                subtitle = localizedThemeSubtitle(settings.themeMode),
                valueLabel = localizedThemeLabel(settings.themeMode),
                onClick = { activePickerDialog = SettingsPickerDialog.THEME_MODE }
            )
            SettingsRowDivider()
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
                title = strings.dynamicColorsTitle,
                subtitle = strings.dynamicColorsSubtitle,
                checked = settings.dynamicNowPlayingColors,
                onCheckedChange = appPreferences::setDynamicNowPlayingColors
            )
            SettingsRowDivider()
            SettingsToggleRow(
                icon = MaterialSymbolsRounded.OndemandVideo,
                title = strings.highResArtworkTitle,
                subtitle = if (settings.highResArtwork) {
                    strings.highResArtworkOnSub
                } else {
                    strings.highResArtworkOffSub
                },
                checked = settings.highResArtwork,
                onCheckedChange = appPreferences::setHighResArtwork
            )
        }

        // 5. Advanced / Developer Section (Collapsible, collapsed by default)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = TrebleWaveColors.Gray20
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvancedSection = !showAdvancedSection }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.sectionAdvancedDev,
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White
                        )
                        Text(
                            text = strings.advancedDevSubtitle,
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = TrebleWaveColors.Gray80
                        )
                    }
                    Icon(
                        imageVector = if (showAdvancedSection) {
                            MaterialSymbolsRounded.KeyboardArrowUp
                        } else {
                            MaterialSymbolsRounded.KeyboardArrowDown
                        },
                        contentDescription = if (showAdvancedSection) "Collapse" else "Expand",
                        tint = TrebleWaveColors.Gray80,
                        modifier = Modifier.size(22.dp)
                    )
                }

                AnimatedVisibility(
                    visible = showAdvancedSection,
                    enter = fadeIn(tween(if (reducedMotion) 0 else 180)) + expandVertically(),
                    exit = fadeOut(tween(if (reducedMotion) 0 else 140)) + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(color = TrebleWaveColors.Gray40.copy(alpha = 0.55f))

                        // SAPISIDHASH Auth Status Diagnostics
                        val signedIn = authState as? AuthState.SignedIn
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(TrebleWaveColors.Black)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "SAPISIDHASH Auth Status",
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White
                            )
                            Text(
                                text = if (signedIn != null) {
                                    "Status: Active (SAPISID ••••${signedIn.sapisid.takeLast(6)})"
                                } else {
                                    "Status: Guest Mode (No SAPISID cookie)"
                                },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = if (signedIn != null) Color(0xFF7CE38B) else TrebleWaveColors.Gray80
                            )
                            if (signedIn != null) {
                                Text(
                                    text = "AuthUser: ${signedIn.sessionIndex} | Delegated: ${if (!signedIn.delegatedSessionId.isNullOrBlank()) "Yes" else "None"}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = TrebleWaveColors.Gray80
                                )
                                Text(
                                    text = "VisitorId: ${signedIn.visitorData?.take(18)?.plus("…") ?: "Pending"}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = TrebleWaveColors.Gray80
                                )
                            }
                            Text(
                                text = "Audio Session ID: ${if (audioSessionId > 0) audioSessionId else "Idle"}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = TrebleWaveColors.Gray80
                            )
                        }

                        // Backup / Export & Restore JSON
                        Text(
                            text = strings.backupRestoreTitle,
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrebleWaveColors.White
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    exportBackupLauncher.launch("treblewave-backup.json")
                                },
                                border = BorderStroke(1.dp, TrebleWaveColors.Gray40),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.exportJsonButton,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                border = BorderStroke(1.dp, TrebleWaveColors.Gray40),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.restoreJsonButton,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Recent Sync Diagnostics / Logs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.recentSyncLogsTitle,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White
                            )
                            if (syncLogs.isNotEmpty()) {
                                Text(
                                    text = strings.actionClear,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    color = TrebleWaveColors.Gray80,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { appPreferences.clearSyncLogs() }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(TrebleWaveColors.Black)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (syncLogs.isEmpty()) {
                                Text(
                                    text = strings.noSyncLogsYet,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = TrebleWaveColors.Gray80
                                )
                            } else {
                                syncLogs.take(10).forEach { entry ->
                                    Text(
                                        text = entry,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = TrebleWaveColors.Gray80,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Manual Cookie Paste (existing debug capability)
                        TextButton(
                            onClick = { showManualCookieInput = !showManualCookieInput },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (showManualCookieInput) {
                                    strings.manualCookieHide
                                } else {
                                    strings.manualCookieShow
                                },
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                color = TrebleWaveColors.White
                            )
                        }

                        if (showManualCookieInput) {
                            OutlinedTextField(
                                value = cookieInput,
                                onValueChange = {
                                    cookieInput = it
                                    statusFeedback = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Paste music.youtube.com Cookie header") },
                                colors = opaqueDialogTextFieldColors(),
                                maxLines = 4
                            )
                            OutlinedButton(
                                onClick = { onLoginCookieCaptured(cookieInput.trim()) },
                                enabled = cookieInput.isNotBlank() && !isSyncing,
                                border = BorderStroke(1.dp, TrebleWaveColors.Gray40)
                            ) {
                                Text(strings.saveSessionCookie)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSummaryCard(
    authState: AuthState,
    isSyncing: Boolean,
    statusFeedback: String?,
    onSignInClick: () -> Unit,
    onSyncLibraryClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = TrebleWaveColors.Gray20
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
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
                                    .background(TrebleWaveColors.Gray40),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.AccountCircleFilled,
                                    contentDescription = authState.accountName,
                                    tint = TrebleWaveColors.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = authState.accountName,
                                fontFamily = InterFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val handleLine = authState.accountHandle?.takeIf { it.isNotBlank() }
                                ?: strings.connectedToYtm
                            Text(
                                text = handleLine,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                color = TrebleWaveColors.Gray80,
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
                        val syncInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = onSyncLibraryClick,
                            enabled = !isSyncing,
                            interactionSource = syncInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TrebleWaveColors.White,
                                contentColor = TrebleWaveColors.PureBlack
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .pressScale(syncInteraction),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = TrebleWaveColors.PureBlack
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.actionSyncing, fontSize = 14.sp, maxLines = 1, softWrap = false)
                            } else {
                                Icon(
                                    imageVector = MaterialSymbolsRounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.actionSyncLibrary, fontSize = 14.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        val signOutInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = onSignOutClick,
                            enabled = !isSyncing,
                            interactionSource = signOutInteraction,
                            border = BorderStroke(1.dp, TrebleWaveColors.Gray40),
                            modifier = Modifier
                                .height(42.dp)
                                .pressScale(signOutInteraction),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = strings.actionSignOut,
                                fontSize = 14.sp,
                                color = TrebleWaveColors.White,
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
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(TrebleWaveColors.Gray40),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialSymbolsRounded.AccountCircle,
                                contentDescription = strings.guestMode,
                                tint = TrebleWaveColors.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.guestMode,
                                fontFamily = InterFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrebleWaveColors.White
                            )
                            Text(
                                text = strings.guestModeSubtitle,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = TrebleWaveColors.Gray80
                            )
                        }
                    }

                    val signInInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onSignInClick,
                        interactionSource = signInInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrebleWaveColors.White,
                            contentColor = TrebleWaveColors.PureBlack
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressScale(signInInteraction)
                    ) {
                        Text(
                            text = strings.actionSignInWithGoogle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!statusFeedback.isNullOrBlank()) {
                Text(
                    text = statusFeedback,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = TrebleWaveColors.Gray80,
                    lineHeight = 16.sp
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = TrebleWaveColors.Gray80,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = TrebleWaveColors.Gray20
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = TrebleWaveColors.Gray40.copy(alpha = 0.45f),
        modifier = Modifier.padding(start = 52.dp, end = 16.dp)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TrebleWaveColors.White,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = TrebleWaveColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = TrebleWaveColors.Gray80,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (!valueLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(TrebleWaveColors.Gray40)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = valueLabel,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            Icon(
                imageVector = MaterialSymbolsRounded.KeyboardArrowRight,
                contentDescription = null,
                tint = TrebleWaveColors.Gray80,
                modifier = Modifier.size(20.dp)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TrebleWaveColors.White,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = TrebleWaveColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = TrebleWaveColors.Gray80,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TrebleWaveColors.PureBlack,
                checkedTrackColor = TrebleWaveColors.White,
                uncheckedThumbColor = TrebleWaveColors.Gray80,
                uncheckedTrackColor = TrebleWaveColors.Black,
                uncheckedBorderColor = TrebleWaveColors.Gray40
            )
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
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TrebleWaveColors.White
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onRefreshClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = formatStorageBytes(breakdown.totalBytes),
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrebleWaveColors.White
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = MaterialSymbolsRounded.Refresh,
                    contentDescription = "Refresh storage",
                    tint = TrebleWaveColors.Gray80,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Visual segmented storage bar
        val total = breakdown.totalBytes.coerceAtLeast(1L).toFloat()
        val offlineWeight = (breakdown.offlineDownloadsBytes / total).coerceIn(0f, 1f)
        val audioWeight = (breakdown.audioCacheBytes / total).coerceIn(0f, 1f)
        val imageWeight = (breakdown.imageCacheBytes / total).coerceIn(0f, 1f)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(TrebleWaveColors.Black)
        ) {
            if (offlineWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(offlineWeight)
                        .height(8.dp)
                        .background(TrebleWaveColors.White)
                )
            }
            if (audioWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(audioWeight)
                        .height(8.dp)
                        .background(Color(0xFF9E9E9E))
                )
            }
            if (imageWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(imageWeight)
                        .height(8.dp)
                        .background(TrebleWaveColors.Gray40)
                )
            }
        }

        StorageStatRow(
            dotColor = TrebleWaveColors.White,
            label = strings.storageOfflineProtected,
            value = formatStorageBytes(breakdown.offlineDownloadsBytes)
        )
        StorageStatRow(
            dotColor = Color(0xFF9E9E9E),
            label = strings.storageAudioCache,
            value = formatStorageBytes(breakdown.audioCacheBytes)
        )
        StorageStatRow(
            dotColor = TrebleWaveColors.Gray40,
            label = strings.storageImageCache,
            value = formatStorageBytes(breakdown.imageCacheBytes)
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val clearAudioInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = onClearAudioCacheClick,
                interactionSource = clearAudioInteraction,
                border = BorderStroke(1.dp, TrebleWaveColors.Gray40),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .pressScale(clearAudioInteraction),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.Delete,
                    contentDescription = null,
                    tint = TrebleWaveColors.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.clearAudioCacheButton,
                    fontSize = 13.sp,
                    color = TrebleWaveColors.White,
                    maxLines = 1,
                    softWrap = false
                )
            }

            val clearImageInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = onClearImageCacheClick,
                interactionSource = clearImageInteraction,
                border = BorderStroke(1.dp, TrebleWaveColors.Gray40),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .pressScale(clearImageInteraction),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(
                    imageVector = MaterialSymbolsRounded.ClearAll,
                    contentDescription = null,
                    tint = TrebleWaveColors.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.clearImageCacheButton,
                    fontSize = 13.sp,
                    color = TrebleWaveColors.White,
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
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            color = TrebleWaveColors.Gray80,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = TrebleWaveColors.White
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) TrebleWaveColors.Gray40 else Color.Transparent
                            )
                            .clickable { onSelect(value) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = TrebleWaveColors.White
                            )
                            Text(
                                text = subtitle,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = TrebleWaveColors.Gray80
                            )
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = MaterialSymbolsRounded.Check,
                                contentDescription = "Selected",
                                tint = TrebleWaveColors.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        actions = {
            TextButton(onClick = onDismiss) {
                Text(closeLabel, color = TrebleWaveColors.Gray80)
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
