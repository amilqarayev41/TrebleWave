package com.amil.treblewave.ui.screens.auth

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.ui.motion.iosElasticOverscroll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    authManager: AuthManager,
    musicRepository: MusicRepository,
    modifier: Modifier = Modifier
) {
    val authState by authManager.authState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showWebViewLogin by remember { mutableStateOf(false) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    var showManualCookieInput by remember { mutableStateOf(false) }
    var cookieInput by remember { mutableStateOf("") }
    var isSyncing by remember { mutableStateOf(false) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }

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
                    "Signed in as $accountName. Synced ${summary.likedSongsCount} liked songs, " +
                        "${summary.playlistsCount} playlists, ${summary.albumsCount} albums."
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    "Signed in as $accountName (library sync error: ${err.localizedMessage})"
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

    val floatingBottomInset = com.amil.treblewave.ui.navigation.LocalFloatingBottomInset.current
    val authStrings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    if (showSignOutConfirmDialog) {
        com.amil.treblewave.ui.components.OpaqueModalDialog(
            title = authStrings.signOutConfirmTitle,
            onDismissRequest = { showSignOutConfirmDialog = false },
            content = {
                Text(
                    text = authStrings.signOutConfirmMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            actions = {
                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                    onClick = { showSignOutConfirmDialog = false },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(authStrings.actionCancel, style = MaterialTheme.typography.labelLarge)
                }
                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                    onClick = {
                        showSignOutConfirmDialog = false
                        authManager.signOut()
                        statusFeedback = "Signed out."
                    },
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    contentColor = MaterialTheme.colorScheme.error
                ) {
                    Text(authStrings.actionSignOut, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .iosElasticOverscroll()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = floatingBottomInset + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Google Account & YouTube Music",
            style = MaterialTheme.typography.titleMedium
        )

        when (val state = authState) {
            is AuthState.SignedIn -> {
                Text(
                    text = "Status: Signed In",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Account: ${state.accountName}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Authenticated SAPISIDHASH headers are active for YouTube Music library, playlists, and search requests.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = {
                            isSyncing = true
                            statusFeedback = "Refreshing account & library..."
                            scope.launch {
                                musicRepository.fetchAccountProfile()
                                val res = musicRepository.syncLibrary()
                                isSyncing = false
                                statusFeedback = res.fold(
                                    onSuccess = { summary ->
                                        "Synced ${summary.likedSongsCount} liked songs, " +
                                            "${summary.playlistsCount} playlists, ${summary.albumsCount} albums."
                                    },
                                    onFailure = { err ->
                                        if (err is CancellationException) throw err
                                        "Sync failed: ${err.localizedMessage}"
                                    }
                                )
                            }
                        },
                        enabled = !isSyncing,
                        primary = true,
                        height = 42.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Sync Library Now", style = MaterialTheme.typography.labelLarge)
                    }

                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = { showSignOutConfirmDialog = true },
                        enabled = !isSyncing,
                        height = 42.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                    ) {
                        Text(authStrings.actionSignOut, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            AuthState.SignedOut -> {
                Text(
                    text = "Status: Not Signed In (Guest Mode)",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "Sign in with your Google Account to sync your YouTube Music Liked Songs, saved Playlists, and Albums.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                    onClick = {
                        statusFeedback = null
                        showWebViewLogin = true
                    },
                    primary = true,
                    height = 44.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign in with Google (WebView)", style = MaterialTheme.typography.labelLarge)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                TextButton(
                    onClick = { showManualCookieInput = !showManualCookieInput }
                ) {
                    Text(
                        if (showManualCookieInput) {
                            "Hide Manual Cookie Input"
                        } else {
                            "Advanced: Paste Cookie Header Manually"
                        }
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
                        maxLines = 4
                    )

                    com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                        onClick = { onLoginCookieCaptured(cookieInput.trim()) },
                        enabled = cookieInput.isNotBlank() && !isSyncing,
                        height = 42.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                    ) {
                        Text("Save Session Cookie", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        statusFeedback?.let { msg ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WebViewLoginView(
    onCookieCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
    switchAccount: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = com.amil.treblewave.ui.i18n.LocalAppStrings.current
    val initialUrl = if (switchAccount) GOOGLE_YTM_SWITCH_ACCOUNT_URL else GOOGLE_YTM_LOGIN_URL
    var hasCaptured by remember(initialUrl) { mutableStateOf(false) }

    // Pause root Scaffold offscreen GraphicsLayer backdrop capture & hide floating glass chrome
    // while Chromium WebView is mounted so Android HWUI never flickers the WebView surface.
    val setFullScreenWebViewActive = com.amil.treblewave.ui.theme.LocalFullScreenWebViewActiveSetter.current
    DisposableEffect(setFullScreenWebViewActive) {
        setFullScreenWebViewActive?.invoke(true)
        onDispose {
            setFullScreenWebViewActive?.invoke(false)
        }
    }

    val isNowPlayingExpanded = com.amil.treblewave.ui.theme.LocalIsNowPlayingExpanded.current
    BackHandler(enabled = !isNowPlayingExpanded, onBack = onDismiss)

    val cs = MaterialTheme.colorScheme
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                onClick = onDismiss,
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) {
                Text(
                    text = strings.actionCancel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = if (switchAccount) strings.switchAccountTitle else strings.signInYtmTitle,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )

            com.amil.treblewave.ui.theme.LiquidGlassActionPillButton(
                onClick = {
                    val cookie = CookieManager.getInstance()
                        .getCookie(AuthManager.YTM_ORIGIN)
                        .orEmpty()
                    CookieManager.getInstance().flush()
                    onCookieCaptured(cookie)
                },
                primary = true,
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) {
                Text(
                    text = strings.actionDone,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.WHITE)

                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        // Strip "; wv" from WebView user-agent so Google OAuth allows login
                        userAgentString = WebSettings.getDefaultUserAgent(context)
                            .replace("; wv", "")
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean = false

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            val loadedUrl = url ?: return

                            if (!hasCaptured && loadedUrl.startsWith(AuthManager.YTM_ORIGIN)) {
                                val cookie = cookieManager.getCookie(AuthManager.YTM_ORIGIN).orEmpty()
                                if (cookie.contains("SAPISID=") || cookie.contains("__Secure-3PAPISID=")) {
                                    hasCaptured = true
                                    cookieManager.flush()
                                    onCookieCaptured(cookie)
                                }
                            }
                        }
                    }

                    if (switchAccount) {
                        // Clear existing WebView session cookies first so Google presents a clean
                        // account picker / sign-in flow instead of auto-returning to the previous account.
                        cookieManager.removeAllCookies {
                            cookieManager.flush()
                            loadUrl(GOOGLE_YTM_SWITCH_ACCOUNT_URL)
                        }
                    } else {
                        loadUrl(GOOGLE_YTM_LOGIN_URL)
                    }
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

private const val GOOGLE_YTM_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private const val GOOGLE_YTM_SWITCH_ACCOUNT_URL =
    "https://accounts.google.com/AccountChooser?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
