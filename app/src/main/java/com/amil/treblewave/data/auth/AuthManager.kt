package com.amil.treblewave.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.security.MessageDigest

class AuthManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _authState = MutableStateFlow(loadPersistedState())
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    val isSignedIn: Boolean
        get() = _authState.value is AuthState.SignedIn

    val currentVisitorData: String?
        get() = ((_authState.value as? AuthState.SignedIn)?.visitorData
            ?: prefs.getString(KEY_VISITOR_DATA, null))
            ?.let(::decodeVisitorData)

    private fun loadPersistedState(): AuthState {
        var cookie = prefs.getString(KEY_COOKIE, null)
        var sapisid = prefs.getString(KEY_SAPISID, null)
        val accountName = prefs.getString(KEY_ACCOUNT_NAME, null) ?: "YouTube Music Account"
        val visitorData = prefs.getString(KEY_VISITOR_DATA, null)?.let(::decodeVisitorData)

        if (cookie.isNullOrBlank() || sapisid.isNullOrBlank()) {
            val webViewCookie = runCatching {
                CookieManager.getInstance().getCookie(YTM_ORIGIN)
            }.getOrNull()
            if (!webViewCookie.isNullOrBlank()) {
                val extracted = extractCookieValue(webViewCookie, "SAPISID")
                    ?: extractCookieValue(webViewCookie, "__Secure-3PAPISID")
                    ?: extractCookieValue(webViewCookie, "__Secure-1PAPISID")
                if (!extracted.isNullOrBlank()) {
                    cookie = webViewCookie
                    sapisid = extracted
                    prefs.edit()
                        .putString(KEY_COOKIE, webViewCookie)
                        .putString(KEY_SAPISID, extracted)
                        .putString(KEY_ACCOUNT_NAME, accountName)
                        .apply()
                }
            }
        }

        return if (!cookie.isNullOrBlank() && !sapisid.isNullOrBlank()) {
            AuthState.SignedIn(
                accountName = accountName,
                cookie = cookie,
                sapisid = sapisid,
                visitorData = visitorData
            )
        } else {
            AuthState.SignedOut
        }
    }

    fun saveCredentials(
        cookie: String,
        accountName: String = "YouTube Music Account",
        visitorData: String? = null
    ): Boolean {
        val sapisid = extractCookieValue(cookie, "SAPISID")
            ?: extractCookieValue(cookie, "__Secure-3PAPISID")
            ?: extractCookieValue(cookie, "__Secure-1PAPISID")
            ?: return false

        val cleanVisitor = visitorData?.let(::decodeVisitorData)

        prefs.edit()
            .putString(KEY_COOKIE, cookie)
            .putString(KEY_SAPISID, sapisid)
            .putString(KEY_ACCOUNT_NAME, accountName)
            .apply {
                if (!cleanVisitor.isNullOrBlank()) {
                    putString(KEY_VISITOR_DATA, cleanVisitor)
                } else {
                    // Clear any old unauthenticated guest visitorData so WEB_REMIX uses the signed-in session
                    remove(KEY_VISITOR_DATA)
                }
            }
            .apply()

        _authState.value = AuthState.SignedIn(
            accountName = accountName,
            cookie = cookie,
            sapisid = sapisid,
            visitorData = cleanVisitor
        )
        return true
    }

    fun updateAccountName(accountName: String) {
        if (accountName.isBlank()) return
        prefs.edit().putString(KEY_ACCOUNT_NAME, accountName).apply()
        val current = _authState.value
        if (current is AuthState.SignedIn) {
            _authState.value = current.copy(accountName = accountName)
        }
    }

    fun updateVisitorData(visitorData: String) {
        if (visitorData.isBlank()) return
        val decoded = decodeVisitorData(visitorData)
        prefs.edit().putString(KEY_VISITOR_DATA, decoded).apply()
        val current = _authState.value
        if (current is AuthState.SignedIn) {
            _authState.value = current.copy(visitorData = decoded)
        }
    }

    fun signOut() {
        prefs.edit()
            .remove(KEY_COOKIE)
            .remove(KEY_SAPISID)
            .remove(KEY_ACCOUNT_NAME)
            .remove(KEY_VISITOR_DATA)
            .apply()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        _authState.value = AuthState.SignedOut
    }

    /**
     * Generates the SAPISIDHASH / SAPISID1PHASH / SAPISID3PHASH Authorization headers
     * required by YouTube Music InnerTube endpoints for personalized account responses.
     */
    fun buildAuthHeaders(origin: String = YTM_ORIGIN): Map<String, String> {
        val state = _authState.value as? AuthState.SignedIn ?: return emptyMap()
        val timestampSec = System.currentTimeMillis() / 1000L

        val sapisid = extractCookieValue(state.cookie, "SAPISID") ?: state.sapisid
        val sapisid1p = extractCookieValue(state.cookie, "__Secure-1PAPISID") ?: sapisid
        val sapisid3p = extractCookieValue(state.cookie, "__Secure-3PAPISID") ?: sapisid

        val hashMain = "${timestampSec}_${sha1Hex("$timestampSec $sapisid $origin")}"
        val hash1p = "${timestampSec}_${sha1Hex("$timestampSec $sapisid1p $origin")}"
        val hash3p = "${timestampSec}_${sha1Hex("$timestampSec $sapisid3p $origin")}"

        return buildMap {
            put("Cookie", state.cookie)
            put(
                "Authorization",
                "SAPISIDHASH $hashMain SAPISID1PHASH $hash1p SAPISID3PHASH $hash3p"
            )
            put("Origin", origin)
            put("X-Origin", origin)
            put("Referer", "$origin/")
            put("X-Goog-AuthUser", "0")
            state.visitorData?.takeIf { it.isNotBlank() }?.let {
                put("X-Goog-Visitor-Id", it)
            }
        }
    }

    private fun decodeVisitorData(raw: String): String {
        return runCatching {
            if (raw.contains("%")) URLDecoder.decode(raw, "UTF-8") else raw
        }.getOrDefault(raw)
    }

    private fun extractCookieValue(cookieHeader: String, key: String): String? {
        return cookieHeader.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter("$key=")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "ytm_auth_prefs"
        private const val KEY_COOKIE = "cookie"
        private const val KEY_SAPISID = "sapisid"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_VISITOR_DATA = "visitor_data"
        const val YTM_ORIGIN = "https://music.youtube.com"
    }
}
