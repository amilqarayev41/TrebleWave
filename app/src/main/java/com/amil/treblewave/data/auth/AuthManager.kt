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

    val currentDelegatedSessionId: String?
        get() = (_authState.value as? AuthState.SignedIn)?.delegatedSessionId
            ?: prefs.getString(KEY_DELEGATED_SESSION_ID, null)?.takeIf { it.isNotBlank() }

    private fun loadPersistedState(): AuthState {
        var cookie = prefs.getString(KEY_COOKIE, null)
        var sapisid = prefs.getString(KEY_SAPISID, null)
        val accountName = prefs.getString(KEY_ACCOUNT_NAME, null) ?: "YouTube Music Account"
        val accountHandle = prefs.getString(KEY_ACCOUNT_HANDLE, null)?.takeIf { it.isNotBlank() }
        val avatarUrl = prefs.getString(KEY_AVATAR_URL, null)?.takeIf { it.isNotBlank() }
        val visitorData = prefs.getString(KEY_VISITOR_DATA, null)?.let(::decodeVisitorData)
        val delegatedSessionId = prefs.getString(KEY_DELEGATED_SESSION_ID, null)?.takeIf { it.isNotBlank() }
        val sessionIndex = prefs.getString(KEY_SESSION_INDEX, "0") ?: "0"

        if (cookie.isNullOrBlank() || sapisid.isNullOrBlank()) {
            val webViewCookie = readMergedWebViewCookies()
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
                visitorData = visitorData,
                delegatedSessionId = delegatedSessionId,
                sessionIndex = sessionIndex,
                accountHandle = accountHandle,
                avatarUrl = avatarUrl
            )
        } else {
            AuthState.SignedOut
        }
    }

    fun readMergedWebViewCookies(): String? {
        return runCatching {
            val cm = CookieManager.getInstance()
            val origins = listOf(
                YTM_ORIGIN,
                "https://www.youtube.com",
                "https://youtube.com",
                "https://accounts.google.com"
            )
            val cookieMap = linkedMapOf<String, String>()
            for (origin in origins) {
                val raw = cm.getCookie(origin).orEmpty()
                for (part in raw.split(";")) {
                    val trimmed = part.trim()
                    if (trimmed.contains("=")) {
                        val key = trimmed.substringBefore("=").trim()
                        val value = trimmed.substringAfter("=").trim()
                        if (key.isNotEmpty() && value.isNotEmpty()) {
                            cookieMap[key] = value
                        }
                    }
                }
            }
            if (cookieMap.isEmpty()) null
            else cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }.getOrNull()
    }

    fun saveCredentials(
        cookie: String,
        accountName: String = "YouTube Music Account",
        visitorData: String? = null
    ): Boolean {
        val mergedCookie = run {
            val webViewMerged = readMergedWebViewCookies()
            if (!webViewMerged.isNullOrBlank() &&
                (webViewMerged.contains("SAPISID=") || webViewMerged.contains("__Secure-3PAPISID="))
            ) {
                mergeCookieStrings(cookie, webViewMerged)
            } else {
                cookie
            }
        }

        val sapisid = extractCookieValue(mergedCookie, "SAPISID")
            ?: extractCookieValue(mergedCookie, "__Secure-3PAPISID")
            ?: extractCookieValue(mergedCookie, "__Secure-1PAPISID")
            ?: return false

        val cleanVisitor = visitorData?.let(::decodeVisitorData)

        prefs.edit()
            .putString(KEY_COOKIE, mergedCookie)
            .putString(KEY_SAPISID, sapisid)
            .putString(KEY_ACCOUNT_NAME, accountName)
            .remove(KEY_DELEGATED_SESSION_ID)
            .putString(KEY_SESSION_INDEX, "0")
            .apply {
                if (!cleanVisitor.isNullOrBlank()) {
                    putString(KEY_VISITOR_DATA, cleanVisitor)
                } else {
                    remove(KEY_VISITOR_DATA)
                }
            }
            .apply()

        _authState.value = AuthState.SignedIn(
            accountName = accountName,
            cookie = mergedCookie,
            sapisid = sapisid,
            visitorData = cleanVisitor,
            delegatedSessionId = null,
            sessionIndex = "0"
        )
        return true
    }

    fun updateSessionMetadata(
        delegatedSessionId: String? = null,
        sessionIndex: String? = null,
        visitorData: String? = null
    ) {
        val cleanVisitor = visitorData?.takeIf { it.isNotBlank() }?.let(::decodeVisitorData)
        val cleanDelegated = delegatedSessionId?.takeIf { it.isNotBlank() }
        val cleanIndex = sessionIndex?.takeIf { it.isNotBlank() }

        prefs.edit().apply {
            if (cleanVisitor != null) putString(KEY_VISITOR_DATA, cleanVisitor)
            if (cleanDelegated != null) putString(KEY_DELEGATED_SESSION_ID, cleanDelegated)
            if (cleanIndex != null) putString(KEY_SESSION_INDEX, cleanIndex)
        }.apply()

        val current = _authState.value
        if (current is AuthState.SignedIn) {
            _authState.value = current.copy(
                visitorData = cleanVisitor ?: current.visitorData,
                delegatedSessionId = cleanDelegated ?: current.delegatedSessionId,
                sessionIndex = cleanIndex ?: current.sessionIndex
            )
        }
    }

    fun updateAccountName(accountName: String) {
        if (accountName.isBlank()) return
        prefs.edit().putString(KEY_ACCOUNT_NAME, accountName).apply()
        val current = _authState.value
        if (current is AuthState.SignedIn) {
            _authState.value = current.copy(accountName = accountName)
        }
    }

    fun updateAccountProfile(
        accountName: String,
        accountHandle: String? = null,
        avatarUrl: String? = null
    ) {
        val cleanName = accountName.trim().ifEmpty { "YouTube Music Account" }
        val cleanHandle = accountHandle?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAvatar = avatarUrl?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit().apply {
            putString(KEY_ACCOUNT_NAME, cleanName)
            if (cleanHandle != null) putString(KEY_ACCOUNT_HANDLE, cleanHandle) else remove(KEY_ACCOUNT_HANDLE)
            if (cleanAvatar != null) putString(KEY_AVATAR_URL, cleanAvatar) else remove(KEY_AVATAR_URL)
        }.apply()
        val current = _authState.value
        if (current is AuthState.SignedIn) {
            _authState.value = current.copy(
                accountName = cleanName,
                accountHandle = cleanHandle ?: current.accountHandle,
                avatarUrl = cleanAvatar ?: current.avatarUrl
            )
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
            .remove(KEY_ACCOUNT_HANDLE)
            .remove(KEY_AVATAR_URL)
            .remove(KEY_VISITOR_DATA)
            .remove(KEY_DELEGATED_SESSION_ID)
            .remove(KEY_SESSION_INDEX)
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
            put("X-Goog-AuthUser", state.sessionIndex.ifBlank { "0" })
            state.delegatedSessionId?.takeIf { it.isNotBlank() }?.let { pageId ->
                put("X-Goog-PageId", pageId)
            }
            state.visitorData?.takeIf { it.isNotBlank() }?.let {
                put("X-Goog-Visitor-Id", it)
            }
        }
    }

    private fun mergeCookieStrings(primary: String, secondary: String): String {
        val map = linkedMapOf<String, String>()
        for (source in listOf(secondary, primary)) {
            for (part in source.split(";")) {
                val trimmed = part.trim()
                if (trimmed.contains("=")) {
                    val k = trimmed.substringBefore("=").trim()
                    val v = trimmed.substringAfter("=").trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) {
                        map[k] = v
                    }
                }
            }
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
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
        private const val KEY_ACCOUNT_HANDLE = "account_handle"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_VISITOR_DATA = "visitor_data"
        private const val KEY_DELEGATED_SESSION_ID = "delegated_session_id"
        private const val KEY_SESSION_INDEX = "session_index"
        const val YTM_ORIGIN = "https://music.youtube.com"
    }
}
