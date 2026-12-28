package com.amil.treblewave.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.security.MessageDigest

class AuthManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _authState = MutableStateFlow(loadPersistedState())
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _savedAccounts = MutableStateFlow(loadSavedAccounts())
    val savedAccounts: StateFlow<List<SavedAccount>> = _savedAccounts.asStateFlow()

    init {
        // Seed savedAccounts immediately with any already-signed-in account from prior installs
        val initial = _authState.value
        if (initial is AuthState.SignedIn) {
            upsertSavedAccountFromSignedIn(initial)
        }
    }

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

    private fun loadSavedAccounts(): List<SavedAccount> {
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS_JSON, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val cookie = obj.optString("cookie").trim()
                    val sapisid = obj.optString("sapisid").trim()
                    if (id.isEmpty() || cookie.isEmpty() || sapisid.isEmpty()) continue
                    add(
                        SavedAccount(
                            id = id,
                            accountName = obj.optString("accountName").trim().ifEmpty { "YouTube Music Account" },
                            accountHandle = obj.optString("accountHandle").trim().ifEmpty { null },
                            avatarUrl = obj.optString("avatarUrl").trim().ifEmpty { null },
                            cookie = cookie,
                            sapisid = sapisid,
                            visitorData = obj.optString("visitorData").trim().ifEmpty { null },
                            delegatedSessionId = obj.optString("delegatedSessionId").trim().ifEmpty { null },
                            sessionIndex = obj.optString("sessionIndex").trim().ifEmpty { "0" },
                            lastUsedAtEpochMs = obj.optLong("lastUsedAtEpochMs", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.lastUsedAtEpochMs }
        }.getOrDefault(emptyList())
    }

    private fun persistSavedAccounts(accounts: List<SavedAccount>) {
        val arr = JSONArray()
        for (acc in accounts) {
            arr.put(
                JSONObject().apply {
                    put("id", acc.id)
                    put("accountName", acc.accountName)
                    acc.accountHandle?.let { put("accountHandle", it) }
                    acc.avatarUrl?.let { put("avatarUrl", it) }
                    put("cookie", acc.cookie)
                    put("sapisid", acc.sapisid)
                    acc.visitorData?.let { put("visitorData", it) }
                    acc.delegatedSessionId?.let { put("delegatedSessionId", it) }
                    put("sessionIndex", acc.sessionIndex)
                    put("lastUsedAtEpochMs", acc.lastUsedAtEpochMs)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_ACCOUNTS_JSON, arr.toString()).apply()
        _savedAccounts.value = accounts
    }

    private fun matchesSignedIn(saved: SavedAccount, state: AuthState.SignedIn): Boolean {
        if (saved.sapisid == state.sapisid) return true
        if (!state.accountHandle.isNullOrBlank() &&
            !saved.accountHandle.isNullOrBlank() &&
            saved.accountHandle.equals(state.accountHandle, ignoreCase = true)
        ) {
            return true
        }
        if (!state.delegatedSessionId.isNullOrBlank() &&
            saved.delegatedSessionId == state.delegatedSessionId
        ) {
            return true
        }
        return false
    }

    fun isAccountActive(account: SavedAccount, authState: AuthState = _authState.value): Boolean {
        val signedIn = authState as? AuthState.SignedIn ?: return false
        return matchesSignedIn(account, signedIn)
    }

    fun resolveAccountKey(state: AuthState.SignedIn): String {
        val existing = _savedAccounts.value.firstOrNull { matchesSignedIn(it, state) }
        return existing?.id
            ?: state.accountHandle?.lowercase()?.takeIf { it.isNotBlank() }
            ?: "acc_${sha1Hex(state.sapisid).take(16)}"
    }

    private fun upsertSavedAccountFromSignedIn(state: AuthState.SignedIn) {
        val currentList = _savedAccounts.value
        val existing = currentList.firstOrNull { matchesSignedIn(it, state) }
        val stableId = existing?.id
            ?: state.accountHandle?.lowercase()?.takeIf { it.isNotBlank() }
            ?: "acc_${sha1Hex(state.sapisid).take(16)}"

        val resolvedName = if (state.accountName == "YouTube Music Account" && existing != null &&
            existing.accountName != "YouTube Music Account"
        ) {
            existing.accountName
        } else {
            state.accountName
        }

        val updatedEntry = SavedAccount(
            id = stableId,
            accountName = resolvedName,
            accountHandle = state.accountHandle ?: existing?.accountHandle,
            avatarUrl = state.avatarUrl ?: existing?.avatarUrl,
            cookie = state.cookie,
            sapisid = state.sapisid,
            visitorData = state.visitorData ?: existing?.visitorData,
            delegatedSessionId = state.delegatedSessionId ?: existing?.delegatedSessionId,
            sessionIndex = state.sessionIndex.ifBlank { existing?.sessionIndex ?: "0" },
            lastUsedAtEpochMs = System.currentTimeMillis()
        )

        val remaining = currentList.filterNot {
            it.id == stableId || matchesSignedIn(it, state)
        }
        persistSavedAccounts(listOf(updatedEntry) + remaining)
    }

    fun switchToSavedAccount(accountId: String): SavedAccount? {
        val target = _savedAccounts.value.firstOrNull { it.id == accountId } ?: return null
        val updatedTarget = target.copy(lastUsedAtEpochMs = System.currentTimeMillis())

        prefs.edit()
            .putString(KEY_COOKIE, updatedTarget.cookie)
            .putString(KEY_SAPISID, updatedTarget.sapisid)
            .putString(KEY_ACCOUNT_NAME, updatedTarget.accountName)
            .putString(KEY_SESSION_INDEX, updatedTarget.sessionIndex.ifBlank { "0" })
            .apply {
                if (!updatedTarget.accountHandle.isNullOrBlank()) {
                    putString(KEY_ACCOUNT_HANDLE, updatedTarget.accountHandle)
                } else {
                    remove(KEY_ACCOUNT_HANDLE)
                }
                if (!updatedTarget.avatarUrl.isNullOrBlank()) {
                    putString(KEY_AVATAR_URL, updatedTarget.avatarUrl)
                } else {
                    remove(KEY_AVATAR_URL)
                }
                if (!updatedTarget.visitorData.isNullOrBlank()) {
                    putString(KEY_VISITOR_DATA, updatedTarget.visitorData)
                } else {
                    remove(KEY_VISITOR_DATA)
                }
                if (!updatedTarget.delegatedSessionId.isNullOrBlank()) {
                    putString(KEY_DELEGATED_SESSION_ID, updatedTarget.delegatedSessionId)
                } else {
                    remove(KEY_DELEGATED_SESSION_ID)
                }
            }
            .apply()

        val reordered = listOf(updatedTarget) + _savedAccounts.value.filterNot { it.id == updatedTarget.id }
        persistSavedAccounts(reordered)

        _authState.value = AuthState.SignedIn(
            accountName = updatedTarget.accountName,
            cookie = updatedTarget.cookie,
            sapisid = updatedTarget.sapisid,
            visitorData = updatedTarget.visitorData,
            delegatedSessionId = updatedTarget.delegatedSessionId,
            sessionIndex = updatedTarget.sessionIndex.ifBlank { "0" },
            accountHandle = updatedTarget.accountHandle,
            avatarUrl = updatedTarget.avatarUrl
        )
        return updatedTarget
    }

    fun removeSavedAccount(accountId: String): Boolean {
        val target = _savedAccounts.value.firstOrNull { it.id == accountId } ?: return false
        val wasActive = isAccountActive(target)
        val remaining = _savedAccounts.value.filterNot { it.id == accountId }
        persistSavedAccounts(remaining)
        if (wasActive) {
            signOut()
        }
        return wasActive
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
            .remove(KEY_ACCOUNT_HANDLE)
            .remove(KEY_AVATAR_URL)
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

        val signedIn = AuthState.SignedIn(
            accountName = accountName,
            cookie = mergedCookie,
            sapisid = sapisid,
            visitorData = cleanVisitor,
            delegatedSessionId = null,
            sessionIndex = "0"
        )
        _authState.value = signedIn
        upsertSavedAccountFromSignedIn(signedIn)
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
            val updated = current.copy(
                visitorData = cleanVisitor ?: current.visitorData,
                delegatedSessionId = cleanDelegated ?: current.delegatedSessionId,
                sessionIndex = cleanIndex ?: current.sessionIndex
            )
            _authState.value = updated
            upsertSavedAccountFromSignedIn(updated)
        }
    }

    fun updateAccountName(accountName: String) {
        if (accountName.isBlank()) return
        prefs.edit().putString(KEY_ACCOUNT_NAME, accountName).apply()
        val current = _authState.value
        if (current is AuthState.SignedIn) {
            val updated = current.copy(accountName = accountName)
            _authState.value = updated
            upsertSavedAccountFromSignedIn(updated)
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
            val updated = current.copy(
                accountName = cleanName,
                accountHandle = cleanHandle ?: current.accountHandle,
                avatarUrl = cleanAvatar ?: current.avatarUrl
            )
            _authState.value = updated
            upsertSavedAccountFromSignedIn(updated)
        }
    }

    fun updateVisitorData(visitorData: String) {
        if (visitorData.isBlank()) return
        val decoded = decodeVisitorData(visitorData)
        prefs.edit().putString(KEY_VISITOR_DATA, decoded).apply()
        val current = _authState.value
        if (current is AuthState.SignedIn) {
            val updated = current.copy(visitorData = decoded)
            _authState.value = updated
            upsertSavedAccountFromSignedIn(updated)
        }
    }

    fun signOut() {
        // Ensure active account stays saved in savedAccounts before signing out to Guest mode
        (_authState.value as? AuthState.SignedIn)?.let { current ->
            if (_savedAccounts.value.any { matchesSignedIn(it, current) }) {
                upsertSavedAccountFromSignedIn(current)
            }
        }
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
        private const val KEY_SAVED_ACCOUNTS_JSON = "saved_accounts_json"
        const val YTM_ORIGIN = "https://music.youtube.com"
    }
}
