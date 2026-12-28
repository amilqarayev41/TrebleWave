package com.amil.treblewave.data.lastfm

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class PendingScrobble(
    val artist: String,
    val track: String,
    val album: String? = null,
    val timestampSec: Long,
    val durationSec: Int? = null
)

data class LastFmConfigState(
    val apiKey: String = "",
    val apiSecret: String = "",
    val username: String = "",
    val sessionKey: String = "",
    val scrobbleEnabled: Boolean = true,
    val nowPlayingEnabled: Boolean = true,
    val loveSyncEnabled: Boolean = true,
    val homeRecommendationsEnabled: Boolean = true,
    val scrobbleThresholdPercent: Int = 50,
    val pendingScrobbles: List<PendingScrobble> = emptyList()
) {
    val isConnected: Boolean
        get() = apiKey.isNotBlank() &&
            apiSecret.isNotBlank() &&
            username.isNotBlank() &&
            sessionKey.isNotBlank()

    val isHomeRecommendationsActive: Boolean
        get() = isConnected && homeRecommendationsEnabled
}

/**
 * Persists Last.fm session credentials (`sessionKey` only — never the password),
 * user-supplied API credentials, scrobbling preferences, and an offline scrobble queue.
 */
class LastFmAuthManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<LastFmConfigState> = _state.asStateFlow()

    val isConnected: Boolean
        get() = _state.value.isConnected

    private fun loadState(): LastFmConfigState {
        return LastFmConfigState(
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty().trim(),
            apiSecret = prefs.getString(KEY_API_SECRET, "").orEmpty().trim(),
            username = prefs.getString(KEY_USERNAME, "").orEmpty().trim(),
            sessionKey = prefs.getString(KEY_SESSION_KEY, "").orEmpty().trim(),
            scrobbleEnabled = prefs.getBoolean(KEY_SCROBBLE_ENABLED, true),
            nowPlayingEnabled = prefs.getBoolean(KEY_NOW_PLAYING_ENABLED, true),
            loveSyncEnabled = prefs.getBoolean(KEY_LOVE_SYNC_ENABLED, true),
            homeRecommendationsEnabled = prefs.getBoolean(KEY_HOME_RECOMMENDATIONS_ENABLED, true),
            scrobbleThresholdPercent = prefs.getInt(KEY_THRESHOLD_PERCENT, 50).coerceIn(30, 90),
            pendingScrobbles = loadPendingScrobbles()
        )
    }

    fun saveApiCredentials(apiKey: String, apiSecret: String) {
        val k = apiKey.trim()
        val s = apiSecret.trim()
        prefs.edit()
            .putString(KEY_API_KEY, k)
            .putString(KEY_API_SECRET, s)
            .apply()
        _state.value = _state.value.copy(apiKey = k, apiSecret = s)
    }

    fun saveSession(apiKey: String, apiSecret: String, username: String, sessionKey: String) {
        val k = apiKey.trim()
        val s = apiSecret.trim()
        val u = username.trim()
        val sk = sessionKey.trim()
        prefs.edit()
            .putString(KEY_API_KEY, k)
            .putString(KEY_API_SECRET, s)
            .putString(KEY_USERNAME, u)
            .putString(KEY_SESSION_KEY, sk)
            .apply()
        _state.value = _state.value.copy(
            apiKey = k,
            apiSecret = s,
            username = u,
            sessionKey = sk
        )
    }

    fun disconnect() {
        prefs.edit()
            .remove(KEY_USERNAME)
            .remove(KEY_SESSION_KEY)
            .apply()
        _state.value = _state.value.copy(username = "", sessionKey = "")
    }

    fun setScrobbleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCROBBLE_ENABLED, enabled).apply()
        _state.value = _state.value.copy(scrobbleEnabled = enabled)
    }

    fun setNowPlayingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOW_PLAYING_ENABLED, enabled).apply()
        _state.value = _state.value.copy(nowPlayingEnabled = enabled)
    }

    fun setLoveSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOVE_SYNC_ENABLED, enabled).apply()
        _state.value = _state.value.copy(loveSyncEnabled = enabled)
    }

    fun setHomeRecommendationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HOME_RECOMMENDATIONS_ENABLED, enabled).apply()
        _state.value = _state.value.copy(homeRecommendationsEnabled = enabled)
    }

    fun setScrobbleThresholdPercent(percent: Int) {
        val safe = percent.coerceIn(30, 90)
        prefs.edit().putInt(KEY_THRESHOLD_PERCENT, safe).apply()
        _state.value = _state.value.copy(scrobbleThresholdPercent = safe)
    }

    @Synchronized
    fun enqueuePendingScrobble(item: PendingScrobble) {
        val current = _state.value.pendingScrobbles
        if (current.any { it.timestampSec == item.timestampSec && it.track == item.track && it.artist == item.artist }) {
            return
        }
        val updated = (current + item).takeLast(MAX_PENDING_SCROBBLES)
        persistPendingScrobbles(updated)
        _state.value = _state.value.copy(pendingScrobbles = updated)
    }

    @Synchronized
    fun removePendingScrobbles(sent: List<PendingScrobble>) {
        if (sent.isEmpty()) return
        val sentKeys = sent.mapTo(HashSet()) { "${it.timestampSec}|${it.artist}|${it.track}" }
        val remaining = _state.value.pendingScrobbles.filterNot {
            "${it.timestampSec}|${it.artist}|${it.track}" in sentKeys
        }
        persistPendingScrobbles(remaining)
        _state.value = _state.value.copy(pendingScrobbles = remaining)
    }

    @Synchronized
    fun clearPendingScrobbles() {
        persistPendingScrobbles(emptyList())
        _state.value = _state.value.copy(pendingScrobbles = emptyList())
    }

    private fun loadPendingScrobbles(): List<PendingScrobble> {
        val raw = prefs.getString(KEY_PENDING_SCROBBLES, null) ?: return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray ?: return@runCatching emptyList()
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val artist = obj["artist"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val track = obj["track"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val ts = obj["timestampSec"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                PendingScrobble(
                    artist = artist,
                    track = track,
                    album = obj["album"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                    timestampSec = ts,
                    durationSec = obj["durationSec"]?.jsonPrimitive?.intOrNull
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistPendingScrobbles(list: List<PendingScrobble>) {
        val arr = buildJsonArray {
            for (item in list) {
                addJsonObject {
                    put("artist", item.artist)
                    put("track", item.track)
                    item.album?.let { put("album", it) }
                    put("timestampSec", item.timestampSec)
                    item.durationSec?.let { put("durationSec", it) }
                }
            }
        }
        prefs.edit()
            .putString(KEY_PENDING_SCROBBLES, json.encodeToString(JsonArray.serializer(), arr))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "treblewave_lastfm_auth"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_API_SECRET = "api_secret"
        private const val KEY_USERNAME = "username"
        private const val KEY_SESSION_KEY = "session_key"
        private const val KEY_SCROBBLE_ENABLED = "scrobble_enabled"
        private const val KEY_NOW_PLAYING_ENABLED = "now_playing_enabled"
        private const val KEY_LOVE_SYNC_ENABLED = "love_sync_enabled"
        private const val KEY_HOME_RECOMMENDATIONS_ENABLED = "home_recommendations_enabled"
        private const val KEY_THRESHOLD_PERCENT = "scrobble_threshold_percent"
        private const val KEY_PENDING_SCROBBLES = "pending_scrobbles_json"
        private const val MAX_PENDING_SCROBBLES = 500
    }
}
