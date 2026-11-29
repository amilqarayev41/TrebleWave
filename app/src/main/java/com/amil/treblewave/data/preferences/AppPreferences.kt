package com.amil.treblewave.data.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AudioQuality(
    val label: String,
    val subtitle: String,
    val targetBitrateBps: Int
) {
    HIGH("High", "Opus 251 / best available (~160 kbps)", 256_000),
    MEDIUM("Medium", "Balanced (~128 kbps)", 128_000),
    LOW("Low", "Data saver (~48–64 kbps)", 64_000);

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: AudioQuality): AudioQuality {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class ThemeMode(
    val label: String,
    val subtitle: String
) {
    PURE_BLACK("Pure Black OLED", "True #000000 OLED background"),
    DARK_GREY("Dark Grey", "Soft #121212 dark surfaces");

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: ThemeMode): ThemeMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class EqPreset(
    val label: String,
    val subtitle: String,
    val bandOffsetsMb: List<Short>
) {
    OFF("Flat / Off", "Unprocessed studio response", listOf(0, 0, 0, 0, 0)),
    BASS_BOOST("Bass Boost", "Deep punchy low-end", listOf(450, 280, 0, 60, 120)),
    VOCAL("Vocal Clarity", "Forward mids & crisp lyrics", listOf(-120, 60, 320, 240, 80)),
    TREBLE_BOOST("Treble Sparkle", "Bright highs & detail", listOf(0, 40, 120, 280, 420)),
    DYNAMIC("Dynamic", "V-shaped lively presence", listOf(350, 150, -80, 180, 320));

    companion object {
        fun fromIndex(index: Int): EqPreset {
            return entries.getOrElse(index) { OFF }
        }
    }
}

data class UserSettings(
    val wifiQuality: AudioQuality = AudioQuality.HIGH,
    val mobileQuality: AudioQuality = AudioQuality.MEDIUM,
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
    val gaplessPlayback: Boolean = true,
    val volumeNormalization: Boolean = false,
    val skipSilence: Boolean = false,
    val autoResumeBluetooth: Boolean = false,
    val audioCacheLimitMb: Int = 512, // 256, 512, 1024, 2048, -1 (Unlimited)
    val imageCacheLimitMb: Int = 250, // 100, 250, 500
    val themeMode: ThemeMode = ThemeMode.PURE_BLACK,
    val dynamicNowPlayingColors: Boolean = true,
    val highResArtwork: Boolean = true,
    val eqPresetIndex: Int = 0
) {
    val audioCacheLimitBytes: Long
        get() = if (audioCacheLimitMb <= 0) Long.MAX_VALUE else audioCacheLimitMb.toLong() * 1024L * 1024L

    val imageCacheLimitBytes: Long
        get() = imageCacheLimitMb.coerceAtLeast(50).toLong() * 1024L * 1024L

    val audioCacheLimitLabel: String
        get() = formatCacheLimitMb(audioCacheLimitMb)

    val imageCacheLimitLabel: String
        get() = formatCacheLimitMb(imageCacheLimitMb)

    companion object {
        val AUDIO_CACHE_OPTIONS_MB = listOf(256, 512, 1024, 2048, -1)
        val IMAGE_CACHE_OPTIONS_MB = listOf(100, 250, 500)

        fun formatCacheLimitMb(limitMb: Int): String = when {
            limitMb <= 0 -> "Unlimited"
            limitMb >= 1024 && limitMb % 1024 == 0 -> "${limitMb / 1024} GB"
            else -> "$limitMb MB"
        }
    }
}

data class ExportedLocalPlaylist(
    val playlistId: String,
    val title: String,
    val trackVideoIds: List<String>
)

data class ImportedBackupData(
    val settings: UserSettings,
    val localPlaylists: List<ExportedLocalPlaylist>
)

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        isLenient = true
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _syncLogs = MutableStateFlow(loadSyncLogs())
    val syncLogs: StateFlow<List<String>> = _syncLogs.asStateFlow()

    private fun loadSettings(): UserSettings {
        return UserSettings(
            wifiQuality = AudioQuality.fromNameOrDefault(
                prefs.getString(KEY_WIFI_QUALITY, null),
                AudioQuality.HIGH
            ),
            mobileQuality = AudioQuality.fromNameOrDefault(
                prefs.getString(KEY_MOBILE_QUALITY, null),
                AudioQuality.MEDIUM
            ),
            downloadQuality = AudioQuality.fromNameOrDefault(
                prefs.getString(KEY_DOWNLOAD_QUALITY, null),
                AudioQuality.HIGH
            ),
            gaplessPlayback = prefs.getBoolean(KEY_GAPLESS_PLAYBACK, true),
            volumeNormalization = prefs.getBoolean(KEY_VOLUME_NORMALIZATION, false),
            skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false),
            autoResumeBluetooth = prefs.getBoolean(KEY_AUTO_RESUME_BT, false),
            audioCacheLimitMb = prefs.getInt(KEY_AUDIO_CACHE_LIMIT_MB, 512),
            imageCacheLimitMb = prefs.getInt(KEY_IMAGE_CACHE_LIMIT_MB, 250),
            themeMode = ThemeMode.fromNameOrDefault(
                prefs.getString(KEY_THEME_MODE, null),
                ThemeMode.PURE_BLACK
            ),
            dynamicNowPlayingColors = prefs.getBoolean(KEY_DYNAMIC_NOW_PLAYING_COLORS, true),
            highResArtwork = prefs.getBoolean(KEY_HIGH_RES_ARTWORK, true),
            eqPresetIndex = prefs.getInt(KEY_EQ_PRESET_INDEX, 0).coerceIn(0, EqPreset.entries.lastIndex)
        )
    }

    private fun persistSettings(updated: UserSettings) {
        prefs.edit()
            .putString(KEY_WIFI_QUALITY, updated.wifiQuality.name)
            .putString(KEY_MOBILE_QUALITY, updated.mobileQuality.name)
            .putString(KEY_DOWNLOAD_QUALITY, updated.downloadQuality.name)
            .putBoolean(KEY_GAPLESS_PLAYBACK, updated.gaplessPlayback)
            .putBoolean(KEY_VOLUME_NORMALIZATION, updated.volumeNormalization)
            .putBoolean(KEY_SKIP_SILENCE, updated.skipSilence)
            .putBoolean(KEY_AUTO_RESUME_BT, updated.autoResumeBluetooth)
            .putInt(KEY_AUDIO_CACHE_LIMIT_MB, updated.audioCacheLimitMb)
            .putInt(KEY_IMAGE_CACHE_LIMIT_MB, updated.imageCacheLimitMb)
            .putString(KEY_THEME_MODE, updated.themeMode.name)
            .putBoolean(KEY_DYNAMIC_NOW_PLAYING_COLORS, updated.dynamicNowPlayingColors)
            .putBoolean(KEY_HIGH_RES_ARTWORK, updated.highResArtwork)
            .putInt(KEY_EQ_PRESET_INDEX, updated.eqPresetIndex)
            .apply()
        _settings.value = updated
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        persistSettings(transform(_settings.value))
    }

    fun setWifiQuality(quality: AudioQuality) = updateSettings { it.copy(wifiQuality = quality) }
    fun setMobileQuality(quality: AudioQuality) = updateSettings { it.copy(mobileQuality = quality) }
    fun setDownloadQuality(quality: AudioQuality) = updateSettings { it.copy(downloadQuality = quality) }
    fun setGaplessPlayback(enabled: Boolean) = updateSettings { it.copy(gaplessPlayback = enabled) }
    fun setVolumeNormalization(enabled: Boolean) = updateSettings { it.copy(volumeNormalization = enabled) }
    fun setSkipSilence(enabled: Boolean) = updateSettings { it.copy(skipSilence = enabled) }
    fun setAutoResumeBluetooth(enabled: Boolean) = updateSettings { it.copy(autoResumeBluetooth = enabled) }
    fun setAudioCacheLimitMb(limitMb: Int) = updateSettings { it.copy(audioCacheLimitMb = limitMb) }
    fun setImageCacheLimitMb(limitMb: Int) = updateSettings { it.copy(imageCacheLimitMb = limitMb) }
    fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun setDynamicNowPlayingColors(enabled: Boolean) = updateSettings { it.copy(dynamicNowPlayingColors = enabled) }
    fun setHighResArtwork(enabled: Boolean) = updateSettings { it.copy(highResArtwork = enabled) }
    fun setEqPresetIndex(index: Int) = updateSettings {
        it.copy(eqPresetIndex = index.coerceIn(0, EqPreset.entries.lastIndex))
    }

    private fun loadSyncLogs(): List<String> {
        val raw = prefs.getString(KEY_SYNC_LOGS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_SYNC_LOGS)
    }

    fun addSyncLog(message: String) {
        val cleaned = message.trim()
        if (cleaned.isEmpty()) return
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = "[$timestamp] $cleaned"
        val updated = (listOf(entry) + _syncLogs.value).take(MAX_SYNC_LOGS)
        _syncLogs.value = updated
        prefs.edit().putString(KEY_SYNC_LOGS, updated.joinToString("\n")).apply()
    }

    fun clearSyncLogs() {
        _syncLogs.value = emptyList()
        prefs.edit().remove(KEY_SYNC_LOGS).apply()
    }

    fun exportBackupJson(localPlaylists: List<ExportedLocalPlaylist> = emptyList()): String {
        val s = _settings.value
        val root = buildJsonObject {
            put("app", "TrebleWave")
            put("schemaVersion", 1)
            put("exportedAtEpochMs", System.currentTimeMillis())
            putJsonObject("settings") {
                put("wifiQuality", s.wifiQuality.name)
                put("mobileQuality", s.mobileQuality.name)
                put("downloadQuality", s.downloadQuality.name)
                put("gaplessPlayback", s.gaplessPlayback)
                put("volumeNormalization", s.volumeNormalization)
                put("skipSilence", s.skipSilence)
                put("autoResumeBluetooth", s.autoResumeBluetooth)
                put("audioCacheLimitMb", s.audioCacheLimitMb)
                put("imageCacheLimitMb", s.imageCacheLimitMb)
                put("themeMode", s.themeMode.name)
                put("dynamicNowPlayingColors", s.dynamicNowPlayingColors)
                put("highResArtwork", s.highResArtwork)
                put("eqPresetIndex", s.eqPresetIndex)
            }
            putJsonArray("localPlaylists") {
                for (playlist in localPlaylists) {
                    addJsonObject {
                        put("playlistId", playlist.playlistId)
                        put("title", playlist.title)
                        putJsonArray("trackVideoIds") {
                            for (vid in playlist.trackVideoIds) {
                                add(kotlinx.serialization.json.JsonPrimitive(vid))
                            }
                        }
                    }
                }
            }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun importBackupJson(rawJson: String): Result<ImportedBackupData> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val settingsObj = root["settings"]?.jsonObject
            ?: throw IllegalArgumentException("Invalid TrebleWave backup: missing 'settings' object")

        val current = _settings.value
        val restored = UserSettings(
            wifiQuality = AudioQuality.fromNameOrDefault(
                settingsObj["wifiQuality"]?.jsonPrimitive?.contentOrNull,
                current.wifiQuality
            ),
            mobileQuality = AudioQuality.fromNameOrDefault(
                settingsObj["mobileQuality"]?.jsonPrimitive?.contentOrNull,
                current.mobileQuality
            ),
            downloadQuality = AudioQuality.fromNameOrDefault(
                settingsObj["downloadQuality"]?.jsonPrimitive?.contentOrNull,
                current.downloadQuality
            ),
            gaplessPlayback = settingsObj["gaplessPlayback"]?.jsonPrimitive?.booleanOrNull
                ?: current.gaplessPlayback,
            volumeNormalization = settingsObj["volumeNormalization"]?.jsonPrimitive?.booleanOrNull
                ?: current.volumeNormalization,
            skipSilence = settingsObj["skipSilence"]?.jsonPrimitive?.booleanOrNull
                ?: current.skipSilence,
            autoResumeBluetooth = settingsObj["autoResumeBluetooth"]?.jsonPrimitive?.booleanOrNull
                ?: current.autoResumeBluetooth,
            audioCacheLimitMb = settingsObj["audioCacheLimitMb"]?.jsonPrimitive?.intOrNull
                ?: current.audioCacheLimitMb,
            imageCacheLimitMb = settingsObj["imageCacheLimitMb"]?.jsonPrimitive?.intOrNull
                ?: current.imageCacheLimitMb,
            themeMode = ThemeMode.fromNameOrDefault(
                settingsObj["themeMode"]?.jsonPrimitive?.contentOrNull,
                current.themeMode
            ),
            dynamicNowPlayingColors = settingsObj["dynamicNowPlayingColors"]?.jsonPrimitive?.booleanOrNull
                ?: current.dynamicNowPlayingColors,
            highResArtwork = settingsObj["highResArtwork"]?.jsonPrimitive?.booleanOrNull
                ?: current.highResArtwork,
            eqPresetIndex = (settingsObj["eqPresetIndex"]?.jsonPrimitive?.intOrNull
                ?: current.eqPresetIndex).coerceIn(0, EqPreset.entries.lastIndex)
        )

        val playlists = mutableListOf<ExportedLocalPlaylist>()
        val playlistsArr = root["localPlaylists"] as? JsonArray
        if (playlistsArr != null) {
            for (elem in playlistsArr) {
                val obj = elem as? JsonObject ?: continue
                val id = obj["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val vids = (obj["trackVideoIds"] as? JsonArray)?.mapNotNull {
                    it.jsonPrimitive.contentOrNull?.takeIf { v -> v.isNotBlank() }
                }.orEmpty()
                playlists.add(ExportedLocalPlaylist(playlistId = id, title = title, trackVideoIds = vids))
            }
        }

        persistSettings(restored)
        addSyncLog("Restored backup (${playlists.size} local playlists)")
        ImportedBackupData(settings = restored, localPlaylists = playlists)
    }

    companion object {
        private const val PREFS_NAME = "treblewave_user_settings"
        private const val KEY_WIFI_QUALITY = "wifi_quality"
        private const val KEY_MOBILE_QUALITY = "mobile_quality"
        private const val KEY_DOWNLOAD_QUALITY = "download_quality"
        private const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
        private const val KEY_VOLUME_NORMALIZATION = "volume_normalization"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_AUTO_RESUME_BT = "auto_resume_bluetooth"
        private const val KEY_AUDIO_CACHE_LIMIT_MB = "audio_cache_limit_mb"
        private const val KEY_IMAGE_CACHE_LIMIT_MB = "image_cache_limit_mb"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_NOW_PLAYING_COLORS = "dynamic_now_playing_colors"
        private const val KEY_HIGH_RES_ARTWORK = "high_res_artwork"
        private const val KEY_EQ_PRESET_INDEX = "eq_preset_index"
        private const val KEY_SYNC_LOGS = "sync_diagnostics_logs"
        private const val MAX_SYNC_LOGS = 25
    }
}
