package com.amil.treblewave.data.spotify

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SpotifyAuthState {
    data object Disconnected : SpotifyAuthState
    data class Connected(
        val displayName: String,
        val hasFreshToken: Boolean
    ) : SpotifyAuthState
}

/**
 * Persists Spotify Web Player session credentials (`sp_dc` cookie + intercepted WebPlayer
 * Bearer token and Client-Token) independently of YouTube Music's cookies.
 */
class SpotifyAuthManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _authState = MutableStateFlow(loadState())
    val authState: StateFlow<SpotifyAuthState> = _authState.asStateFlow()

    val isConnected: Boolean
        get() = !prefs.getString(KEY_SP_DC, null).isNullOrBlank() ||
            !prefs.getString(KEY_BEARER_TOKEN, null).isNullOrBlank()

    fun getSpDc(): String? = prefs.getString(KEY_SP_DC, null)?.takeIf { it.isNotBlank() }

    fun getBearerToken(): String? {
        val token = prefs.getString(KEY_BEARER_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        val capturedAt = prefs.getLong(KEY_TOKEN_CAPTURED_AT, 0L)
        if (capturedAt > 0L && (System.currentTimeMillis() - capturedAt) > TOKEN_MAX_AGE_MS) {
            return null
        }
        return token
    }

    fun getClientToken(): String? = prefs.getString(KEY_CLIENT_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveSession(
        spDc: String?,
        bearerToken: String?,
        clientToken: String? = null,
        displayName: String? = null
    ) {
        val editor = prefs.edit()
        if (!spDc.isNullOrBlank()) editor.putString(KEY_SP_DC, spDc.trim())
        if (!bearerToken.isNullOrBlank()) {
            editor.putString(KEY_BEARER_TOKEN, bearerToken.trim())
            editor.putLong(KEY_TOKEN_CAPTURED_AT, System.currentTimeMillis())
        }
        if (!clientToken.isNullOrBlank()) editor.putString(KEY_CLIENT_TOKEN, clientToken.trim())
        if (!displayName.isNullOrBlank()) editor.putString(KEY_DISPLAY_NAME, displayName.trim())
        editor.apply()
        _authState.value = loadState()
    }

    fun updateDisplayName(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        prefs.edit().putString(KEY_DISPLAY_NAME, cleaned).apply()
        _authState.value = loadState()
    }

    fun invalidateAccessToken() {
        prefs.edit()
            .remove(KEY_BEARER_TOKEN)
            .remove(KEY_TOKEN_CAPTURED_AT)
            .apply()
        _authState.value = loadState()
    }

    /**
     * Disconnects Spotify and expires ONLY Spotify cookies in the shared Android WebView jar
     * so the user's YouTube Music Google sign-in remains completely untouched.
     */
    fun disconnect() {
        prefs.edit().clear().apply()
        clearSpotifyWebCookies()
        _authState.value = SpotifyAuthState.Disconnected
    }

    private fun loadState(): SpotifyAuthState {
        val hasSession = !prefs.getString(KEY_SP_DC, null).isNullOrBlank() ||
            !prefs.getString(KEY_BEARER_TOKEN, null).isNullOrBlank()
        if (!hasSession) return SpotifyAuthState.Disconnected
        val name = prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() }
            ?: "Spotify Account"
        return SpotifyAuthState.Connected(
            displayName = name,
            hasFreshToken = getBearerToken() != null
        )
    }

    companion object {
        private const val PREFS_NAME = "treblewave_spotify_auth"
        private const val KEY_SP_DC = "sp_dc"
        private const val KEY_BEARER_TOKEN = "bearer_token"
        private const val KEY_CLIENT_TOKEN = "client_token"
        private const val KEY_TOKEN_CAPTURED_AT = "token_captured_at"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val TOKEN_MAX_AGE_MS = 50L * 60L * 1000L // 50 minutes

        private val SPOTIFY_COOKIE_URLS = listOf(
            "https://open.spotify.com",
            "https://accounts.spotify.com",
            "https://www.spotify.com",
            "https://spotify.com"
        )

        fun clearSpotifyWebCookies() {
            runCatching {
                val cookies = CookieManager.getInstance()
                for (url in SPOTIFY_COOKIE_URLS) {
                    val names = cookies.getCookie(url)
                        ?.split(";")
                        ?.map { it.substringBefore("=").trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    for (name in names) {
                        val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
                        cookies.setCookie(url, expired)
                        cookies.setCookie(url, "$expired; Domain=.spotify.com")
                    }
                }
                cookies.flush()
            }
            runCatching {
                val storage = WebStorage.getInstance()
                SPOTIFY_COOKIE_URLS.forEach { storage.deleteOrigin(it) }
            }
        }
    }
}
