package com.amil.treblewave.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.EqMode
import com.amil.treblewave.media.FilterType
import com.amil.treblewave.media.ParametricBand
import com.amil.treblewave.media.TenBandEqualizerAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String
) {
    SYSTEM("system", "System Default", "Auto-detect device language"),
    ENGLISH("en", "English", "English"),
    TURKISH("tr", "Türkçe", "Turkish"),
    AZERBAIJANI("az", "Azərbaycan dili", "Azerbaijani"),
    GERMAN("de", "Deutsch", "German"),
    SPANISH("es", "Español", "Spanish"),
    FRENCH("fr", "Français", "French"),
    JAPANESE("ja", "日本語", "Japanese"),
    CHINESE("zh", "中文", "Chinese"),
    HINDI("hi", "हिन्दी", "Indian (Hindi)"),
    PORTUGUESE("pt", "Português", "Portuguese"),
    BENGALI("bn", "বাংলা", "Bengali"),
    INDONESIAN("id", "Bahasa Indonesia", "Indonesian"),
    RUSSIAN("ru", "Русский", "Russian"),
    VIETNAMESE("vi", "Tiếng Việt", "Vietnamese"),
    KOREAN("ko", "한국어", "Korean");

    companion object {
        fun fromCodeOrDefault(raw: String?): AppLanguage {
            if (raw.isNullOrBlank()) return SYSTEM
            return entries.firstOrNull {
                it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: SYSTEM
        }

        fun resolveEffective(selected: AppLanguage): AppLanguage {
            if (selected != SYSTEM) return selected
            val sysLang = Locale.getDefault().language.lowercase(Locale.ROOT)
            return when (sysLang) {
                "tr" -> TURKISH
                "az" -> AZERBAIJANI
                "de" -> GERMAN
                "es" -> SPANISH
                "fr" -> FRENCH
                "ja" -> JAPANESE
                "zh" -> CHINESE
                "pt" -> PORTUGUESE
                "bn" -> BENGALI
                "id", "in" -> INDONESIAN
                "ru" -> RUSSIAN
                "vi" -> VIETNAMESE
                "ko" -> KOREAN
                "hi", "mr", "ta", "te", "gu", "kn", "ml", "pa", "ur" -> HINDI
                else -> ENGLISH
            }
        }
    }
}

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

enum class AppAppearanceMode(
    val label: String,
    val subtitle: String
) {
    SYSTEM("System", "Follow device light or dark mode"),
    DARK("Dark", "Always use dark Material 3 surfaces"),
    LIGHT("Light", "Always use light Material 3 surfaces");

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: AppAppearanceMode): AppAppearanceMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class ThemeMode(
    val label: String,
    val subtitle: String
) {
    DYNAMIC_YOU("Material You", "Dynamic colors from your wallpaper"),
    PURE_BLACK("Pure Black OLED", "True #000000 OLED surfaces in dark mode"),
    DARK_GREY("Neutral Monochrome", "Classic Material 3 neutral tonal surfaces"),
    MIDNIGHT_BLUE("Midnight Ocean", "Deep oceanic blue Material 3 palette"),
    DEEP_EMERALD("Emerald Forest", "Botanical emerald Material 3 palette"),
    ROYAL_AMETHYST("Royal Amethyst", "Expressive violet Material 3 palette"),
    CRIMSON_VELVET("Crimson Velvet", "Rich rose & burgundy Material 3 palette"),
    AMBER_ESPRESSO("Amber Espresso", "Warm terracotta & amber Material 3 palette"),
    NORD_FROST("Nord Frost", "Arctic slate & glacier cyan Material 3 palette");

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: ThemeMode): ThemeMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

/**
 * Built-in 10-band equalizer presets matching ISO octave bands:
 * 31 Hz, 62 Hz, 125 Hz, 250 Hz, 500 Hz, 1 kHz, 2 kHz, 4 kHz, 8 kHz, 16 kHz.
 */
enum class TenBandEqPreset(
    val presetName: String,
    val gainsDb: List<Float>
) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(6.0f, 5.0f, 4.0f, 2.0f, 0.5f, 0f, 0f, 0.5f, 1.0f, 1.5f)),
    ROCK("Rock", listOf(4.5f, 3.5f, 2.0f, 0.5f, -1.0f, -0.5f, 1.5f, 3.0f, 4.0f, 4.5f)),
    POP("Pop", listOf(-1.0f, 1.5f, 3.0f, 3.5f, 2.0f, 0f, -1.0f, -0.5f, 1.5f, 2.5f)),
    HIP_HOP("Hip-Hop", listOf(5.5f, 4.5f, 2.5f, 1.5f, -1.0f, -1.0f, 1.0f, 0.5f, 2.0f, 3.0f)),
    ELECTRONIC("Electronic", listOf(5.0f, 4.0f, 1.5f, 0f, -1.5f, 1.5f, 1.0f, 2.0f, 4.0f, 4.5f)),
    JAZZ("Jazz", listOf(3.0f, 2.0f, 1.0f, 2.0f, -1.5f, -1.5f, 0f, 1.5f, 2.5f, 3.5f)),
    CLASSICAL("Classical", listOf(4.0f, 3.0f, 2.0f, 1.5f, -1.0f, -1.0f, 0f, 2.0f, 3.0f, 3.5f)),
    VOCAL("Vocal", listOf(-2.0f, -1.5f, -0.5f, 1.5f, 3.5f, 4.0f, 3.0f, 1.5f, 0f, -1.0f)),
    ACOUSTIC("Acoustic", listOf(2.5f, 2.0f, 1.5f, 0.5f, 1.5f, 1.5f, 2.5f, 3.0f, 2.5f, 1.5f));

    companion object {
        const val CUSTOM_PRESET_NAME = "Custom"

        fun findByName(name: String?): TenBandEqPreset? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.presetName.equals(name, ignoreCase = true) }
        }
    }
}

/**
 * Built-in manual parametric equalizer presets (5 evenly spaced bands across 20 Hz – 20 kHz).
 */
enum class ParametricEqPreset(
    val presetName: String,
    val bands: List<ParametricBand>
) {
    FLAT(
        "Flat",
        listOf(
            ParametricBand(id = 1, enabled = true, type = FilterType.LOW_SHELF, frequencyHz = 60f, gainDb = 0f, q = 0.71f),
            ParametricBand(id = 2, enabled = true, type = FilterType.PEAKING, frequencyHz = 250f, gainDb = 0f, q = 1.0f),
            ParametricBand(id = 3, enabled = true, type = FilterType.PEAKING, frequencyHz = 1000f, gainDb = 0f, q = 1.0f),
            ParametricBand(id = 4, enabled = true, type = FilterType.PEAKING, frequencyHz = 4000f, gainDb = 0f, q = 1.0f),
            ParametricBand(id = 5, enabled = true, type = FilterType.HIGH_SHELF, frequencyHz = 12000f, gainDb = 0f, q = 0.71f)
        )
    ),
    WARM(
        "Warm",
        listOf(
            ParametricBand(id = 1, enabled = true, type = FilterType.LOW_SHELF, frequencyHz = 90f, gainDb = 3.0f, q = 0.71f),
            ParametricBand(id = 2, enabled = true, type = FilterType.PEAKING, frequencyHz = 260f, gainDb = 1.5f, q = 1.1f),
            ParametricBand(id = 3, enabled = true, type = FilterType.PEAKING, frequencyHz = 1000f, gainDb = 0f, q = 1.0f),
            ParametricBand(id = 4, enabled = true, type = FilterType.PEAKING, frequencyHz = 3500f, gainDb = -1.0f, q = 1.2f),
            ParametricBand(id = 5, enabled = true, type = FilterType.HIGH_SHELF, frequencyHz = 10000f, gainDb = -2.0f, q = 0.71f)
        )
    ),
    BASS_SHELF(
        "Bass Shelf",
        listOf(
            ParametricBand(id = 1, enabled = true, type = FilterType.LOW_SHELF, frequencyHz = 85f, gainDb = 5.0f, q = 0.71f),
            ParametricBand(id = 2, enabled = true, type = FilterType.PEAKING, frequencyHz = 250f, gainDb = -1.5f, q = 1.2f),
            ParametricBand(id = 3, enabled = true, type = FilterType.PEAKING, frequencyHz = 1000f, gainDb = 0f, q = 1.0f),
            ParametricBand(id = 4, enabled = true, type = FilterType.PEAKING, frequencyHz = 3500f, gainDb = 1.0f, q = 1.2f),
            ParametricBand(id = 5, enabled = true, type = FilterType.HIGH_SHELF, frequencyHz = 12000f, gainDb = 1.0f, q = 0.71f)
        )
    ),
    VOCAL_CLARITY(
        "Vocal Clarity",
        listOf(
            ParametricBand(id = 1, enabled = true, type = FilterType.HIGH_PASS, frequencyHz = 35f, gainDb = 0f, q = 0.71f),
            ParametricBand(id = 2, enabled = true, type = FilterType.PEAKING, frequencyHz = 240f, gainDb = -2.0f, q = 1.2f),
            ParametricBand(id = 3, enabled = true, type = FilterType.PEAKING, frequencyHz = 1800f, gainDb = 3.5f, q = 1.3f),
            ParametricBand(id = 4, enabled = true, type = FilterType.PEAKING, frequencyHz = 4200f, gainDb = 2.5f, q = 1.5f),
            ParametricBand(id = 5, enabled = true, type = FilterType.HIGH_SHELF, frequencyHz = 11000f, gainDb = 1.0f, q = 0.71f)
        )
    ),
    TREBLE_AIR(
        "Treble Air",
        listOf(
            ParametricBand(id = 1, enabled = true, type = FilterType.LOW_SHELF, frequencyHz = 75f, gainDb = 1.5f, q = 0.71f),
            ParametricBand(id = 2, enabled = true, type = FilterType.PEAKING, frequencyHz = 300f, gainDb = -0.5f, q = 1.0f),
            ParametricBand(id = 3, enabled = true, type = FilterType.PEAKING, frequencyHz = 1200f, gainDb = 0f, q = 1.0f),
            ParametricBand(id = 4, enabled = true, type = FilterType.PEAKING, frequencyHz = 4500f, gainDb = 2.0f, q = 1.2f),
            ParametricBand(id = 5, enabled = true, type = FilterType.HIGH_SHELF, frequencyHz = 10000f, gainDb = 4.0f, q = 0.71f)
        )
    );

    companion object {
        const val CUSTOM_PRESET_NAME = "Custom"

        fun findByName(name: String?): ParametricEqPreset? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.presetName.equals(name, ignoreCase = true) }
        }
    }
}

enum class NowPlayingBackgroundStyle(
    val label: String,
    val subtitle: String
) {
    DEFAULT("Default", "Full-screen blurred album artwork"),
    SIMPLE("Simple", "Ambient color gradient or solid background");

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: NowPlayingBackgroundStyle): NowPlayingBackgroundStyle {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class LyricsProvider(
    val label: String,
    val subtitle: String
) {
    AUTO("Auto", "Automatic best match with fallback"),
    LYRICS_PLUS("LyricsPlus", "Syllable-synced & background vocal catalog"),
    BETTER_LYRICS("BetterLyrics", "Word-synced TTML & multi-source lyrics"),
    BINI_LYRICS("BiniLyrics", "Syllable-synced TTML lyrics index"),
    LRC_RED("lrc.red", "ISRC-indexed syllable-synced TTML catalog"),
    YOUTUBE_MUSIC("YouTube Music", "Official synced & plain lyrics"),
    LRCLIB("LRCLIB", "Open synced LRC & plain lyrics"),
    SIMPMUSIC("SimpMusic", "Synced YouTube Music LRC catalog"),
    NETEASE("NetEase", "Synced LRC & international catalog"),
    KUGOU("KuGou", "Synced LRC catalog"),
    MUSIXMATCH("Musixmatch", "Synced & plain lyrics catalog"),
    GENIUS("Genius", "Community lyrics database"),
    LYRICFIND("LyricFind", "Licensed lyrics catalog");

    companion object {
        val DEFAULT_SOURCE_ORDER: List<LyricsProvider> = listOf(
            LYRICS_PLUS,
            BETTER_LYRICS,
            BINI_LYRICS,
            LRC_RED,
            LRCLIB,
            SIMPMUSIC,
            NETEASE,
            MUSIXMATCH,
            YOUTUBE_MUSIC,
            KUGOU,
            GENIUS,
            LYRICFIND
        )

        fun fromNameOrDefault(raw: String?, fallback: LyricsProvider): LyricsProvider {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class HomeSection {
    MOOD_CHIPS,
    RECENTS,
    NEW_RELEASES,
    TOP_PICKS,
    FAVOURITE_ARTISTS,
    RECOMMENDED_ALBUMS,
    FROM_YOUR_LIBRARY,
    FROM_THE_COMMUNITY,
    FORGOTTEN_FAVORITES,
    FEATURED_PLAYLISTS,
    MIXES_FOR_YOU,
    PODCASTS;

    companion object {
        val DEFAULT_ORDER: List<HomeSection> = entries.toList()

        fun fromNameOrNull(raw: String?): HomeSection? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

enum class AvatarSource {
    USE_GOOGLE,
    USE_CUSTOM;

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: AvatarSource = USE_GOOGLE): AvatarSource {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

enum class PlayNextOrder(
    val label: String,
    val subtitle: String
) {
    IN_ORDER(
        label = "In Order (FIFO)",
        subtitle = "Queued songs play in the order you add them"
    ),
    MOST_RECENT_FIRST(
        label = "Most Recent First (LIFO)",
        subtitle = "Most recently added song plays next"
    );

    companion object {
        fun fromNameOrDefault(raw: String?, fallback: PlayNextOrder = IN_ORDER): PlayNextOrder {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
        }
    }
}

data class UserSettings(
    val wifiQuality: AudioQuality = AudioQuality.HIGH,
    val mobileQuality: AudioQuality = AudioQuality.MEDIUM,
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
    val downloadOverWifiOnly: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val crossfadeSeconds: Int = 0, // 0 = Off, 1..15 seconds
    val monoAudio: Boolean = false,
    val volumeNormalization: Boolean = false,
    val skipSilence: Boolean = false,
    val autoResumeBluetooth: Boolean = false,
    val stopPlaybackOnTaskRemoved: Boolean = false,
    val playNextOrder: PlayNextOrder = PlayNextOrder.IN_ORDER,
    val totalCacheLimitMb: Int = 1024, // 256, 512, 1024, 2048, 3072, 4096, 5120, 10240, -1 (Unlimited)
    val audioCacheLimitMb: Int = 870,
    val imageCacheLimitMb: Int = 154,
    val appearanceMode: AppAppearanceMode = AppAppearanceMode.DARK,
    val amoledBlackEnabled: Boolean = true,
    val accentColorArgb: Int = AppPreferences.DEFAULT_ACCENT_COLOR_ARGB,
    val themeMode: ThemeMode = ThemeMode.PURE_BLACK,
    val nowPlayingBackgroundStyle: NowPlayingBackgroundStyle = NowPlayingBackgroundStyle.DEFAULT,
    val lyricsProvider: LyricsProvider = LyricsProvider.AUTO,
    val lyricsProviderOrder: List<LyricsProvider> = LyricsProvider.DEFAULT_SOURCE_ORDER,
    val hiddenLyricsProviders: Set<LyricsProvider> = emptySet(),
    val showLyricsPreview: Boolean = true,
    val libraryFilterOrder: List<String> = DEFAULT_LIBRARY_FILTER_ORDER,
    val hiddenLibraryFilters: Set<String> = emptySet(),
    val homeSectionOrder: List<HomeSection> = HomeSection.DEFAULT_ORDER,
    val hiddenHomeSections: Set<HomeSection> = emptySet(),
    val dynamicNowPlayingColors: Boolean = true,
    val highResArtwork: Boolean = true,
    val edgeToEdgeNowPlayingArt: Boolean = true,
    val edgeToEdgePlaylistCover: Boolean = true,
    val liquidGlassEnabled: Boolean = true,
    val progressiveBlurTopBarEnabled: Boolean = true,
    val animatedCoverArtEnabled: Boolean = true,
    val tallCoverArtEnabled: Boolean = false,
    val artistLogosEnabled: Boolean = true,
    val loopingArtistVideoEnabled: Boolean = true,
    val sleepTimerSmoothFade: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val eqEnabled: Boolean = false,
    val eqMode: EqMode = EqMode.GRAPHIC,
    val eqAutoPreamp: Boolean = true,
    val eqPresetName: String = TenBandEqPreset.FLAT.presetName,
    val eqBandGainsDb: List<Float> = TenBandEqPreset.FLAT.gainsDb,
    val eqPreampDb: Float = 0f,
    val parametricPresetName: String = ParametricEqPreset.FLAT.presetName,
    val parametricBands: List<ParametricBand> = ParametricEqPreset.FLAT.bands,
    val hideShortLocalAudio: Boolean = false,
    val localAudioDirectories: List<String> = emptyList()
) {
    val audioCacheLimitBytes: Long
        get() = if (totalCacheLimitMb <= 0) Long.MAX_VALUE else ((totalCacheLimitMb * 85L) / 100L).coerceAtLeast(128L) * 1024L * 1024L

    val imageCacheLimitBytes: Long
        get() = if (totalCacheLimitMb <= 0) Long.MAX_VALUE else ((totalCacheLimitMb * 15L) / 100L).coerceAtLeast(64L) * 1024L * 1024L

    val totalCacheLimitLabel: String
        get() = formatCacheLimitMb(totalCacheLimitMb)

    val audioCacheLimitLabel: String
        get() = formatCacheLimitMb(totalCacheLimitMb)

    val imageCacheLimitLabel: String
        get() = formatCacheLimitMb(totalCacheLimitMb)

    val enabledLyricsProvidersInOrder: List<LyricsProvider>
        get() {
            val ordered = normalizeLyricsOrder(lyricsProviderOrder)
            val visible = ordered.filter { it !in hiddenLyricsProviders }
            return visible.ifEmpty { listOf(ordered.first()) }
        }

    val visibleHomeSectionsInOrder: List<HomeSection>
        get() {
            val ordered = normalizeHomeSectionOrder(homeSectionOrder)
            val visible = ordered.filter { it !in hiddenHomeSections }
            return visible.ifEmpty { listOf(ordered.first()) }
        }

    companion object {
        const val MAX_CROSSFADE_SECONDS = 15

        val DEFAULT_LIBRARY_FILTER_ORDER: List<String> = listOf(
            "DOWNLOADS",
            "PLAYLISTS",
            "SONGS",
            "ALBUMS",
            "ARTISTS",
            "LOCAL_FILES"
        )

        fun normalizeLibraryFilterOrder(raw: List<String>): List<String> {
            val allowed = DEFAULT_LIBRARY_FILTER_ORDER.toSet()
            val seen = LinkedHashSet<String>()
            for (item in raw) {
                val clean = item.trim().uppercase()
                if (clean in allowed) seen.add(clean)
            }
            for (def in DEFAULT_LIBRARY_FILTER_ORDER) {
                seen.add(def)
            }
            return seen.toList()
        }

        fun normalizeHomeSectionOrder(raw: List<HomeSection>): List<HomeSection> {
            val seen = LinkedHashSet<HomeSection>()
            for (s in raw) seen.add(s)
            for (s in HomeSection.DEFAULT_ORDER) seen.add(s)
            return seen.toList()
        }

        fun normalizeLyricsOrder(raw: List<LyricsProvider>): List<LyricsProvider> {
            val defaults = LyricsProvider.DEFAULT_SOURCE_ORDER
            val seen = LinkedHashSet<LyricsProvider>()
            for (p in raw) {
                if (p != LyricsProvider.AUTO) seen.add(p)
            }
            for (p in defaults) {
                seen.add(p)
            }
            return seen.toList()
        }
        val CACHE_SIZE_OPTIONS_MB = listOf(256, 512, 1024, 2048, 3072, 4096, 5120, 10240, -1)
        val AUDIO_CACHE_OPTIONS_MB = CACHE_SIZE_OPTIONS_MB
        val IMAGE_CACHE_OPTIONS_MB = listOf(100, 250, 500)

        fun formatCacheLimitMb(limitMb: Int): String = when {
            limitMb <= 0 -> "Unlimited"
            limitMb >= 1024 && limitMb % 1024 == 0 -> "${limitMb / 1024} GB"
            else -> "$limitMb MB"
        }

        fun nearestCacheOptionMb(rawMb: Int): Int {
            if (rawMb <= 0) return -1
            return CACHE_SIZE_OPTIONS_MB.filter { it > 0 }.minByOrNull { kotlin.math.abs(it - rawMb) } ?: 1024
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

data class PersistedPlaybackSession(
    val track: Track,
    val positionMs: Long,
    val durationMs: Long,
    val queue: List<Track> = emptyList(),
    val currentQueueIndex: Int = 0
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

    private val _downloadedCollectionIds = MutableStateFlow(loadDownloadedCollectionIds())
    val downloadedCollectionIds: StateFlow<Set<String>> = _downloadedCollectionIds.asStateFlow()

    private val _pinnedPlaylistIds = MutableStateFlow(loadOrderedStringList(KEY_PINNED_PLAYLIST_IDS))
    val pinnedPlaylistIds: StateFlow<List<String>> = _pinnedPlaylistIds.asStateFlow()

    private val _pinnedDownloadPlaylistIds = MutableStateFlow(loadOrderedStringList(KEY_PINNED_DOWNLOAD_PLAYLIST_IDS))
    val pinnedDownloadPlaylistIds: StateFlow<List<String>> = _pinnedDownloadPlaylistIds.asStateFlow()

    private val _rememberedShuffleEnabled = MutableStateFlow(prefs.getBoolean(KEY_REMEMBERED_SHUFFLE, false))
    val rememberedShuffleEnabled: StateFlow<Boolean> = _rememberedShuffleEnabled.asStateFlow()

    fun setRememberedShuffleEnabled(enabled: Boolean) {
        if (_rememberedShuffleEnabled.value == enabled) return
        _rememberedShuffleEnabled.value = enabled
        prefs.edit().putBoolean(KEY_REMEMBERED_SHUFFLE, enabled).apply()
    }

    private val _rememberedAutoplayEnabled = MutableStateFlow(prefs.getBoolean(KEY_REMEMBERED_AUTOPLAY, true))
    val rememberedAutoplayEnabled: StateFlow<Boolean> = _rememberedAutoplayEnabled.asStateFlow()

    fun setRememberedAutoplayEnabled(enabled: Boolean) {
        if (_rememberedAutoplayEnabled.value == enabled) return
        _rememberedAutoplayEnabled.value = enabled
        prefs.edit().putBoolean(KEY_REMEMBERED_AUTOPLAY, enabled).apply()
    }

    private val _rememberedRepeatMode = MutableStateFlow(prefs.getInt(KEY_REMEMBERED_REPEAT_MODE, 0))
    val rememberedRepeatMode: StateFlow<Int> = _rememberedRepeatMode.asStateFlow()

    fun setRememberedRepeatMode(mode: Int) {
        if (_rememberedRepeatMode.value == mode) return
        _rememberedRepeatMode.value = mode
        prefs.edit().putInt(KEY_REMEMBERED_REPEAT_MODE, mode).apply()
    }

    fun isLibraryTabGridView(tabKey: String, defaultGrid: Boolean = true): Boolean {
        return prefs.getBoolean("$KEY_LIBRARY_GRID_VIEW_PREFIX$tabKey", defaultGrid)
    }

    fun setLibraryTabGridView(tabKey: String, isGrid: Boolean) {
        prefs.edit().putBoolean("$KEY_LIBRARY_GRID_VIEW_PREFIX$tabKey", isGrid).apply()
    }

    fun getLibraryTabSortOrderName(tabKey: String): String? {
        return prefs.getString("$KEY_LIBRARY_SORT_ORDER_PREFIX$tabKey", null)
    }

    fun isLibraryTabSortAscending(tabKey: String, defaultAscending: Boolean): Boolean {
        return prefs.getBoolean("$KEY_LIBRARY_SORT_ASC_PREFIX$tabKey", defaultAscending)
    }

    fun setLibraryTabSort(tabKey: String, sortOrderName: String, isAscending: Boolean) {
        prefs.edit()
            .putString("$KEY_LIBRARY_SORT_ORDER_PREFIX$tabKey", sortOrderName)
            .putBoolean("$KEY_LIBRARY_SORT_ASC_PREFIX$tabKey", isAscending)
            .apply()
    }

    fun getPlaylistTrackSortOrderName(playlistId: String): String? {
        return prefs.getString("$KEY_PLAYLIST_SORT_ORDER_PREFIX$playlistId", null)
    }

    fun isPlaylistTrackSortAscending(playlistId: String, defaultAscending: Boolean): Boolean {
        return prefs.getBoolean("$KEY_PLAYLIST_SORT_ASC_PREFIX$playlistId", defaultAscending)
    }

    fun setPlaylistTrackSort(playlistId: String, sortOrderName: String, isAscending: Boolean) {
        prefs.edit()
            .putString("$KEY_PLAYLIST_SORT_ORDER_PREFIX$playlistId", sortOrderName)
            .putBoolean("$KEY_PLAYLIST_SORT_ASC_PREFIX$playlistId", isAscending)
            .apply()
    }

    // --- Per-Account Custom Profile Avatar Source ---
    private val _avatarVersion = MutableStateFlow(0)
    val avatarVersion: StateFlow<Int> = _avatarVersion.asStateFlow()

    fun getAccountAvatarSource(accountKey: String): AvatarSource {
        val clean = sanitizeAccountKey(accountKey)
        if (clean.isEmpty()) return AvatarSource.USE_GOOGLE
        return AvatarSource.fromNameOrDefault(
            prefs.getString("$KEY_AVATAR_SOURCE_PREFIX$clean", null),
            AvatarSource.USE_GOOGLE
        )
    }

    fun setAccountAvatarSource(accountKey: String, source: AvatarSource) {
        val clean = sanitizeAccountKey(accountKey)
        if (clean.isEmpty()) return
        prefs.edit().putString("$KEY_AVATAR_SOURCE_PREFIX$clean", source.name).apply()
        _avatarVersion.value += 1
    }

    fun notifyAvatarChanged() {
        _avatarVersion.value += 1
    }

    private fun sanitizeAccountKey(raw: String): String {
        return raw.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]+"), "_")
            .take(80)
    }

    // --- Per-Track Synced Lyrics Offset (-5000ms .. +5000ms) ---
    private val _trackLyricsOffsets = MutableStateFlow(loadAllTrackLyricsOffsets())
    val trackLyricsOffsets: StateFlow<Map<String, Long>> = _trackLyricsOffsets.asStateFlow()

    private fun loadAllTrackLyricsOffsets(): Map<String, Long> {
        val out = linkedMapOf<String, Long>()
        for ((k, v) in prefs.all) {
            if (k.startsWith(KEY_TRACK_LYRICS_OFFSET_PREFIX)) {
                val id = k.removePrefix(KEY_TRACK_LYRICS_OFFSET_PREFIX)
                val ms = (v as? Long) ?: (v as? Int)?.toLong() ?: continue
                if (id.isNotBlank() && ms != 0L) {
                    out[id] = ms.coerceIn(-MAX_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
                }
            }
        }
        return out
    }

    fun getTrackLyricsOffsetMs(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        return _trackLyricsOffsets.value[videoId] ?: 0L
    }

    fun setTrackLyricsOffsetMs(videoId: String, offsetMs: Long) {
        val id = videoId.trim()
        if (id.isEmpty()) return
        val clamped = offsetMs.coerceIn(-MAX_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (clamped == 0L) {
            prefs.edit().remove("$KEY_TRACK_LYRICS_OFFSET_PREFIX$id").apply()
            _trackLyricsOffsets.value = _trackLyricsOffsets.value - id
        } else {
            prefs.edit().putLong("$KEY_TRACK_LYRICS_OFFSET_PREFIX$id", clamped).apply()
            _trackLyricsOffsets.value = _trackLyricsOffsets.value + (id to clamped)
        }
    }

    private fun encodeTrackToJsonObject(track: Track): JsonObject = buildJsonObject {
        put("videoId", track.videoId)
        put("title", track.title)
        put("artist", track.artist)
        track.album?.let { put("album", it) }
        track.artistId?.let { put("artistId", it) }
        track.albumId?.let { put("albumId", it) }
        track.durationSeconds?.let { put("durationSeconds", it) }
        track.thumbnailUrl?.let { put("thumbnailUrl", it) }
        put("isExplicit", track.isExplicit)
        track.musicVideoType?.let { put("musicVideoType", it) }
        put("isLiked", track.isLiked)
        put("preserveOriginalVideo", track.preserveOriginalVideo)
        track.localContentUri?.let { put("localContentUri", it) }
    }

    private fun decodeTrackFromJsonObject(obj: JsonObject): Track? {
        val videoId = obj["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val artist = obj["artist"]?.jsonPrimitive?.contentOrNull ?: "Unknown Artist"
        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = obj["album"]?.jsonPrimitive?.contentOrNull,
            artistId = obj["artistId"]?.jsonPrimitive?.contentOrNull,
            albumId = obj["albumId"]?.jsonPrimitive?.contentOrNull,
            durationSeconds = obj["durationSeconds"]?.jsonPrimitive?.intOrNull,
            thumbnailUrl = obj["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
            isExplicit = obj["isExplicit"]?.jsonPrimitive?.booleanOrNull ?: false,
            musicVideoType = obj["musicVideoType"]?.jsonPrimitive?.contentOrNull,
            isLiked = obj["isLiked"]?.jsonPrimitive?.booleanOrNull ?: false,
            preserveOriginalVideo = obj["preserveOriginalVideo"]?.jsonPrimitive?.booleanOrNull ?: false,
            localContentUri = obj["localContentUri"]?.jsonPrimitive?.contentOrNull
        )
    }

    fun saveLastPlaybackSession(
        track: Track,
        positionMs: Long,
        durationMs: Long,
        queue: List<Track> = emptyList(),
        currentQueueIndex: Int = 0
    ) {
        val effectiveQueue = if (queue.isNotEmpty()) queue else listOf(track)
        val safeIdx = currentQueueIndex.coerceIn(0, effectiveQueue.lastIndex)
        // Window huge queues to at most 250 items centered around the active track for fast startup
        val windowStart = if (effectiveQueue.size > MAX_PERSISTED_QUEUE_SIZE) {
            (safeIdx - 50).coerceIn(0, effectiveQueue.size - MAX_PERSISTED_QUEUE_SIZE)
        } else {
            0
        }
        val windowEnd = (windowStart + MAX_PERSISTED_QUEUE_SIZE).coerceAtMost(effectiveQueue.size)
        val windowedQueue = effectiveQueue.subList(windowStart, windowEnd)
        val windowedIndex = (safeIdx - windowStart).coerceIn(0, windowedQueue.lastIndex)

        val obj = buildJsonObject {
            put("videoId", track.videoId)
            put("title", track.title)
            put("artist", track.artist)
            track.album?.let { put("album", it) }
            track.artistId?.let { put("artistId", it) }
            track.albumId?.let { put("albumId", it) }
            track.durationSeconds?.let { put("durationSeconds", it) }
            track.thumbnailUrl?.let { put("thumbnailUrl", it) }
            put("isExplicit", track.isExplicit)
            track.musicVideoType?.let { put("musicVideoType", it) }
            put("isLiked", track.isLiked)
            put("preserveOriginalVideo", track.preserveOriginalVideo)
            track.localContentUri?.let { put("localContentUri", it) }
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("durationMs", durationMs.coerceAtLeast(0L))
            put("currentQueueIndex", windowedIndex)
            putJsonArray("queue") {
                for (qTrack in windowedQueue) {
                    add(encodeTrackToJsonObject(qTrack))
                }
            }
        }
        prefs.edit()
            .putString(KEY_LAST_PLAYBACK_SESSION, json.encodeToString(JsonObject.serializer(), obj))
            .apply()
    }

    fun loadLastPlaybackSession(): PersistedPlaybackSession? {
        val raw = prefs.getString(KEY_LAST_PLAYBACK_SESSION, null) ?: return null
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val fallbackTrack = decodeTrackFromJsonObject(obj) ?: return@runCatching null
            val restoredQueue = (obj["queue"] as? JsonArray)
                ?.mapNotNull { elem -> (elem as? JsonObject)?.let(::decodeTrackFromJsonObject) }
                ?.takeIf { it.isNotEmpty() }
                ?: listOf(fallbackTrack)
            val rawIdx = obj["currentQueueIndex"]?.jsonPrimitive?.intOrNull
                ?: restoredQueue.indexOfFirst { it.videoId == fallbackTrack.videoId }.coerceAtLeast(0)
            val safeIdx = rawIdx.coerceIn(0, restoredQueue.lastIndex)
            val activeTrack = restoredQueue[safeIdx]
            val posMs = (obj["positionMs"]?.jsonPrimitive?.longOrNull ?: 0L).coerceAtLeast(0L)
            val durMs = (obj["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L).coerceAtLeast(0L)
            PersistedPlaybackSession(
                track = activeTrack,
                positionMs = if (durMs > 0L) posMs.coerceAtMost(durMs) else posMs,
                durationMs = durMs,
                queue = restoredQueue,
                currentQueueIndex = safeIdx
            )
        }.getOrNull()
    }

    fun clearLastPlaybackSession() {
        prefs.edit().remove(KEY_LAST_PLAYBACK_SESSION).apply()
    }

    private fun loadOrderedStringList(key: String): List<String> {
        val raw = prefs.getString(key, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_PINNED_PLAYLISTS)
    }

    fun isPlaylistPinned(playlistId: String, inDownloads: Boolean): Boolean {
        val canonical = playlistId.removePrefix("VL").trim()
        val list = if (inDownloads) _pinnedDownloadPlaylistIds.value else _pinnedPlaylistIds.value
        return list.any { it == canonical }
    }

    /**
     * Pins or unpins [playlistId] in either Playlists or Downloads (up to [MAX_PINNED_PLAYLISTS] = 5 each).
     * Returns `true` if now pinned, `false` if unpinned, or `null` if the 5-pin limit is already reached.
     */
    fun togglePinPlaylist(playlistId: String, inDownloads: Boolean): Boolean? {
        val canonical = playlistId.removePrefix("VL").trim()
        if (canonical.isEmpty()) return false
        val flow = if (inDownloads) _pinnedDownloadPlaylistIds else _pinnedPlaylistIds
        val prefKey = if (inDownloads) KEY_PINNED_DOWNLOAD_PLAYLIST_IDS else KEY_PINNED_PLAYLIST_IDS
        val current = flow.value
        return if (canonical in current) {
            val updated = current.filterNot { it == canonical }
            flow.value = updated
            prefs.edit().putString(prefKey, updated.joinToString(",")).apply()
            false
        } else {
            if (current.size >= MAX_PINNED_PLAYLISTS) return null
            val updated = current + canonical
            flow.value = updated
            prefs.edit().putString(prefKey, updated.joinToString(",")).apply()
            true
        }
    }

    private fun loadDownloadedCollectionIds(): Set<String> {
        val raw = prefs.getStringSet(KEY_DOWNLOADED_COLLECTION_IDS, emptySet()).orEmpty()
        return raw.map { it.removePrefix("VL").trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun markCollectionDownloaded(playlistId: String) {
        val canonical = playlistId.removePrefix("VL").trim()
        if (canonical.isEmpty()) return
        val updated = _downloadedCollectionIds.value + canonical
        _downloadedCollectionIds.value = updated
        prefs.edit().putStringSet(KEY_DOWNLOADED_COLLECTION_IDS, updated).apply()
    }

    fun unmarkCollectionDownloaded(playlistId: String) {
        val canonical = playlistId.removePrefix("VL").trim()
        if (canonical.isEmpty()) return
        val updated = _downloadedCollectionIds.value - canonical
        _downloadedCollectionIds.value = updated
        prefs.edit().putStringSet(KEY_DOWNLOADED_COLLECTION_IDS, updated).apply()
    }

    private fun parseEqBands(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return TenBandEqPreset.FLAT.gainsDb
        val parsed = raw.split(",").mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
        return if (parsed.size == 10) parsed else TenBandEqPreset.FLAT.gainsDb
    }

    private fun parseLyricsProviderList(raw: String?): List<LyricsProvider> {
        if (raw.isNullOrBlank()) return LyricsProvider.DEFAULT_SOURCE_ORDER
        val parsed = raw.split(",")
            .mapNotNull { token ->
                val trimmed = token.trim()
                LyricsProvider.entries.firstOrNull {
                    it != LyricsProvider.AUTO && it.name.equals(trimmed, ignoreCase = true)
                }
            }
        return UserSettings.normalizeLyricsOrder(parsed)
    }

    private fun parseHiddenLyricsProviders(raw: String?): Set<LyricsProvider> {
        if (raw.isNullOrBlank()) return emptySet()
        val parsed = raw.split(",")
            .mapNotNull { token ->
                val trimmed = token.trim()
                LyricsProvider.entries.firstOrNull {
                    it != LyricsProvider.AUTO && it.name.equals(trimmed, ignoreCase = true)
                }
            }
            .toSet()
        // Never allow every single source to be hidden
        return if (parsed.size >= LyricsProvider.DEFAULT_SOURCE_ORDER.size) emptySet() else parsed
    }

    private fun parseHiddenLibraryFilters(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun parseLibraryFilterOrder(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return UserSettings.DEFAULT_LIBRARY_FILTER_ORDER
        val parsed = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return UserSettings.normalizeLibraryFilterOrder(parsed)
    }

    private fun parseHomeSectionOrder(raw: String?): List<HomeSection> {
        if (raw.isNullOrBlank()) return HomeSection.DEFAULT_ORDER
        val parsed = raw.split(",").mapNotNull { HomeSection.fromNameOrNull(it) }
        return UserSettings.normalizeHomeSectionOrder(parsed)
    }

    private fun parseHiddenHomeSections(raw: String?): Set<HomeSection> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",").mapNotNull { HomeSection.fromNameOrNull(it) }.toSet()
    }

    private fun serializeEqBands(bands: List<Float>): String {
        return List(10) { idx ->
            String.format(Locale.US, "%.1f", (bands.getOrNull(idx) ?: 0f).coerceIn(-12f, 12f))
        }.joinToString(",")
    }

    private fun parseParametricBandsJsonArray(arr: JsonArray?): List<ParametricBand>? {
        if (arr == null || arr.isEmpty()) return null
        val parsed = mutableListOf<ParametricBand>()
        val usedIds = HashSet<Int>()
        var nextFallbackId = 1
        for (elem in arr) {
            val obj = elem as? JsonObject ?: continue
            var id = obj["id"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: nextFallbackId
            while (id in usedIds) id++
            usedIds.add(id)
            nextFallbackId = maxOf(nextFallbackId, id + 1)

            val enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
            val type = FilterType.fromNameOrDefault(obj["type"]?.jsonPrimitive?.contentOrNull)
            val freq = obj["frequencyHz"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 1000f
            val gain = obj["gainDb"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 0f
            val q = obj["q"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 1.0f
            parsed.add(
                ParametricBand(
                    id = id,
                    enabled = enabled,
                    type = type,
                    frequencyHz = freq,
                    gainDb = gain,
                    q = q
                ).sanitized()
            )
            if (parsed.size >= TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_BANDS) break
        }
        return parsed.takeIf { it.isNotEmpty() }
    }

    private fun parseParametricBands(raw: String?): List<ParametricBand> {
        if (raw.isNullOrBlank()) return ParametricEqPreset.FLAT.bands
        return runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray
            parseParametricBandsJsonArray(arr) ?: ParametricEqPreset.FLAT.bands
        }.getOrElse { ParametricEqPreset.FLAT.bands }
    }

    private fun serializeParametricBands(bands: List<ParametricBand>): String {
        val safeBands = bands
            .take(TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_BANDS)
            .ifEmpty { ParametricEqPreset.FLAT.bands }
        val arr = buildJsonArray {
            for (band in safeBands) {
                val b = band.sanitized()
                addJsonObject {
                    put("id", b.id)
                    put("enabled", b.enabled)
                    put("type", b.type.name)
                    put("frequencyHz", b.frequencyHz.toDouble())
                    put("gainDb", b.gainDb.toDouble())
                    put("q", b.q.toDouble())
                }
            }
        }
        return json.encodeToString(JsonArray.serializer(), arr)
    }

    private fun loadSettings(): UserSettings {
        val legacyAudio = prefs.getInt(KEY_AUDIO_CACHE_LIMIT_MB, 512)
        val legacyImage = prefs.getInt(KEY_IMAGE_CACHE_LIMIT_MB, 250)
        val totalCache = if (prefs.contains(KEY_TOTAL_CACHE_LIMIT_MB)) {
            prefs.getInt(KEY_TOTAL_CACHE_LIMIT_MB, 1024)
        } else if (legacyAudio <= 0) {
            -1
        } else {
            UserSettings.nearestCacheOptionMb(legacyAudio + legacyImage)
        }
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
            downloadOverWifiOnly = prefs.getBoolean(KEY_DOWNLOAD_OVER_WIFI_ONLY, true),
            gaplessPlayback = prefs.getBoolean(KEY_GAPLESS_PLAYBACK, true),
            crossfadeSeconds = prefs.getInt(KEY_CROSSFADE_SECONDS, 0)
                .coerceIn(0, UserSettings.MAX_CROSSFADE_SECONDS),
            monoAudio = prefs.getBoolean(KEY_MONO_AUDIO, false),
            volumeNormalization = prefs.getBoolean(KEY_VOLUME_NORMALIZATION, false),
            skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false),
            autoResumeBluetooth = prefs.getBoolean(KEY_AUTO_RESUME_BT, false),
            stopPlaybackOnTaskRemoved = prefs.getBoolean(KEY_STOP_PLAYBACK_ON_TASK_REMOVED, false),
            playNextOrder = PlayNextOrder.fromNameOrDefault(
                prefs.getString(KEY_PLAY_NEXT_ORDER, null),
                PlayNextOrder.IN_ORDER
            ),
            totalCacheLimitMb = totalCache,
            audioCacheLimitMb = if (totalCache <= 0) -1 else ((totalCache * 85) / 100).coerceAtLeast(128),
            imageCacheLimitMb = if (totalCache <= 0) -1 else ((totalCache * 15) / 100).coerceAtLeast(64),
            appearanceMode = AppAppearanceMode.fromNameOrDefault(
                prefs.getString(KEY_APPEARANCE_MODE, null),
                AppAppearanceMode.DARK
            ),
            amoledBlackEnabled = prefs.getBoolean(KEY_AMOLED_BLACK_ENABLED, true),
            accentColorArgb = prefs.getInt(KEY_ACCENT_COLOR_ARGB, DEFAULT_ACCENT_COLOR_ARGB),
            themeMode = ThemeMode.PURE_BLACK,
            nowPlayingBackgroundStyle = NowPlayingBackgroundStyle.fromNameOrDefault(
                prefs.getString(KEY_NOW_PLAYING_BG_STYLE, null),
                NowPlayingBackgroundStyle.DEFAULT
            ),
            lyricsProvider = LyricsProvider.fromNameOrDefault(
                prefs.getString(KEY_LYRICS_PROVIDER, null),
                LyricsProvider.AUTO
            ),
            lyricsProviderOrder = parseLyricsProviderList(prefs.getString(KEY_LYRICS_PROVIDER_ORDER, null)),
            hiddenLyricsProviders = parseHiddenLyricsProviders(prefs.getString(KEY_HIDDEN_LYRICS_PROVIDERS, null)),
            showLyricsPreview = prefs.getBoolean(KEY_SHOW_LYRICS_PREVIEW, true),
            libraryFilterOrder = parseLibraryFilterOrder(prefs.getString(KEY_LIBRARY_FILTER_ORDER, null)),
            hiddenLibraryFilters = parseHiddenLibraryFilters(prefs.getString(KEY_HIDDEN_LIBRARY_FILTERS, null)),
            homeSectionOrder = parseHomeSectionOrder(prefs.getString(KEY_HOME_SECTION_ORDER, null)),
            hiddenHomeSections = parseHiddenHomeSections(prefs.getString(KEY_HIDDEN_HOME_SECTIONS, null)),
            dynamicNowPlayingColors = true,
            highResArtwork = true,
            edgeToEdgeNowPlayingArt = prefs.getBoolean(KEY_EDGE_TO_EDGE_NOW_PLAYING_ART, true),
            edgeToEdgePlaylistCover = prefs.getBoolean(KEY_EDGE_TO_EDGE_PLAYLIST_COVER, true),
            liquidGlassEnabled = prefs.getBoolean(KEY_LIQUID_GLASS_ENABLED, true),
            progressiveBlurTopBarEnabled = prefs.getBoolean(KEY_PROGRESSIVE_BLUR_TOP_BAR_ENABLED, true),
            animatedCoverArtEnabled = prefs.getBoolean(KEY_ANIMATED_COVER_ART_ENABLED, true),
            tallCoverArtEnabled = prefs.getBoolean(KEY_TALL_COVER_ART_ENABLED, false),
            artistLogosEnabled = prefs.getBoolean(KEY_ARTIST_LOGOS_ENABLED, true),
            loopingArtistVideoEnabled = prefs.getBoolean(KEY_LOOPING_ARTIST_VIDEO_ENABLED, true),
            sleepTimerSmoothFade = prefs.getBoolean(KEY_SLEEP_TIMER_SMOOTH_FADE, true),
            appLanguage = AppLanguage.fromCodeOrDefault(prefs.getString(KEY_APP_LANGUAGE, null)),
            eqEnabled = prefs.getBoolean(KEY_EQ_ENABLED, false),
            eqMode = EqMode.fromNameOrDefault(prefs.getString(KEY_EQ_MODE, null), EqMode.GRAPHIC),
            eqAutoPreamp = prefs.getBoolean(KEY_EQ_AUTO_PREAMP, true),
            eqPresetName = prefs.getString(KEY_EQ_PRESET_NAME, TenBandEqPreset.FLAT.presetName)
                ?: TenBandEqPreset.FLAT.presetName,
            eqBandGainsDb = parseEqBands(prefs.getString(KEY_EQ_BANDS_DB, null)),
            eqPreampDb = prefs.getFloat(KEY_EQ_PREAMP_DB, 0f).coerceIn(-24f, 24f),
            parametricPresetName = prefs.getString(
                KEY_PARAMETRIC_PRESET_NAME,
                ParametricEqPreset.FLAT.presetName
            ) ?: ParametricEqPreset.FLAT.presetName,
            parametricBands = parseParametricBands(prefs.getString(KEY_PARAMETRIC_BANDS_JSON, null)),
            hideShortLocalAudio = prefs.getBoolean(KEY_HIDE_SHORT_LOCAL_AUDIO, false),
            localAudioDirectories = loadLocalAudioDirectories()
        )
    }

    private fun loadLocalAudioDirectories(): List<String> {
        val raw = prefs.getString(KEY_LOCAL_AUDIO_DIRECTORIES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun persistSettings(updated: UserSettings) {
        val normalizedLyricsOrder = UserSettings.normalizeLyricsOrder(updated.lyricsProviderOrder)
        val safeHiddenLyrics = updated.hiddenLyricsProviders
            .filterTo(LinkedHashSet()) { it != LyricsProvider.AUTO }
            .let { if (it.size >= normalizedLyricsOrder.size) emptySet() else it }
        val safeActiveProvider = if (updated.lyricsProvider != LyricsProvider.AUTO && updated.lyricsProvider in safeHiddenLyrics) {
            LyricsProvider.AUTO
        } else {
            updated.lyricsProvider
        }
        val normalizedLibraryOrder = UserSettings.normalizeLibraryFilterOrder(updated.libraryFilterOrder)
        val normalizedHomeOrder = UserSettings.normalizeHomeSectionOrder(updated.homeSectionOrder)
        val safeHiddenHome = updated.hiddenHomeSections
            .let { if (it.size >= normalizedHomeOrder.size) emptySet() else it }
        val enforced = updated.copy(
            themeMode = ThemeMode.PURE_BLACK,
            dynamicNowPlayingColors = true,
            highResArtwork = true,
            crossfadeSeconds = updated.crossfadeSeconds.coerceIn(0, UserSettings.MAX_CROSSFADE_SECONDS),
            lyricsProvider = safeActiveProvider,
            lyricsProviderOrder = normalizedLyricsOrder,
            hiddenLyricsProviders = safeHiddenLyrics,
            libraryFilterOrder = normalizedLibraryOrder,
            homeSectionOrder = normalizedHomeOrder,
            hiddenHomeSections = safeHiddenHome,
            eqPreampDb = updated.eqPreampDb.coerceIn(-24f, 24f),
            parametricBands = updated.parametricBands
                .take(TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_BANDS)
                .map { it.sanitized() }
                .ifEmpty { ParametricEqPreset.FLAT.bands },
            localAudioDirectories = updated.localAudioDirectories
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        )
        prefs.edit()
            .putString(KEY_WIFI_QUALITY, enforced.wifiQuality.name)
            .putString(KEY_MOBILE_QUALITY, enforced.mobileQuality.name)
            .putString(KEY_DOWNLOAD_QUALITY, enforced.downloadQuality.name)
            .putBoolean(KEY_DOWNLOAD_OVER_WIFI_ONLY, enforced.downloadOverWifiOnly)
            .putBoolean(KEY_GAPLESS_PLAYBACK, enforced.gaplessPlayback)
            .putInt(KEY_CROSSFADE_SECONDS, enforced.crossfadeSeconds)
            .putBoolean(KEY_MONO_AUDIO, enforced.monoAudio)
            .putBoolean(KEY_VOLUME_NORMALIZATION, enforced.volumeNormalization)
            .putBoolean(KEY_SKIP_SILENCE, enforced.skipSilence)
            .putBoolean(KEY_AUTO_RESUME_BT, enforced.autoResumeBluetooth)
            .putBoolean(KEY_STOP_PLAYBACK_ON_TASK_REMOVED, enforced.stopPlaybackOnTaskRemoved)
            .putString(KEY_PLAY_NEXT_ORDER, enforced.playNextOrder.name)
            .putInt(KEY_TOTAL_CACHE_LIMIT_MB, enforced.totalCacheLimitMb)
            .putInt(KEY_AUDIO_CACHE_LIMIT_MB, enforced.audioCacheLimitMb)
            .putInt(KEY_IMAGE_CACHE_LIMIT_MB, enforced.imageCacheLimitMb)
            .putString(KEY_APPEARANCE_MODE, enforced.appearanceMode.name)
            .putBoolean(KEY_AMOLED_BLACK_ENABLED, enforced.amoledBlackEnabled)
            .putInt(KEY_ACCENT_COLOR_ARGB, enforced.accentColorArgb)
            .putString(KEY_THEME_MODE, enforced.themeMode.name)
            .putString(KEY_NOW_PLAYING_BG_STYLE, enforced.nowPlayingBackgroundStyle.name)
            .putString(KEY_LYRICS_PROVIDER, enforced.lyricsProvider.name)
            .putString(KEY_LYRICS_PROVIDER_ORDER, enforced.lyricsProviderOrder.joinToString(",") { it.name })
            .putString(KEY_HIDDEN_LYRICS_PROVIDERS, enforced.hiddenLyricsProviders.joinToString(",") { it.name })
            .putBoolean(KEY_SHOW_LYRICS_PREVIEW, enforced.showLyricsPreview)
            .putString(KEY_LIBRARY_FILTER_ORDER, enforced.libraryFilterOrder.joinToString(","))
            .putString(KEY_HIDDEN_LIBRARY_FILTERS, enforced.hiddenLibraryFilters.joinToString(","))
            .putString(KEY_HOME_SECTION_ORDER, enforced.homeSectionOrder.joinToString(",") { it.name })
            .putString(KEY_HIDDEN_HOME_SECTIONS, enforced.hiddenHomeSections.joinToString(",") { it.name })
            .putBoolean(KEY_DYNAMIC_NOW_PLAYING_COLORS, true)
            .putBoolean(KEY_HIGH_RES_ARTWORK, true)
            .putBoolean(KEY_EDGE_TO_EDGE_NOW_PLAYING_ART, enforced.edgeToEdgeNowPlayingArt)
            .putBoolean(KEY_EDGE_TO_EDGE_PLAYLIST_COVER, enforced.edgeToEdgePlaylistCover)
            .putBoolean(KEY_LIQUID_GLASS_ENABLED, enforced.liquidGlassEnabled)
            .putBoolean(KEY_PROGRESSIVE_BLUR_TOP_BAR_ENABLED, enforced.progressiveBlurTopBarEnabled)
            .putBoolean(KEY_ANIMATED_COVER_ART_ENABLED, enforced.animatedCoverArtEnabled)
            .putBoolean(KEY_TALL_COVER_ART_ENABLED, enforced.tallCoverArtEnabled)
            .putBoolean(KEY_ARTIST_LOGOS_ENABLED, enforced.artistLogosEnabled)
            .putBoolean(KEY_LOOPING_ARTIST_VIDEO_ENABLED, enforced.loopingArtistVideoEnabled)
            .putBoolean(KEY_SLEEP_TIMER_SMOOTH_FADE, enforced.sleepTimerSmoothFade)
            .putString(KEY_APP_LANGUAGE, enforced.appLanguage.code)
            .putBoolean(KEY_EQ_ENABLED, enforced.eqEnabled)
            .putString(KEY_EQ_MODE, enforced.eqMode.name)
            .putBoolean(KEY_EQ_AUTO_PREAMP, enforced.eqAutoPreamp)
            .putString(KEY_EQ_PRESET_NAME, enforced.eqPresetName)
            .putString(KEY_EQ_BANDS_DB, serializeEqBands(enforced.eqBandGainsDb))
            .putFloat(KEY_EQ_PREAMP_DB, enforced.eqPreampDb)
            .putString(KEY_PARAMETRIC_PRESET_NAME, enforced.parametricPresetName)
            .putString(KEY_PARAMETRIC_BANDS_JSON, serializeParametricBands(enforced.parametricBands))
            .putBoolean(KEY_HIDE_SHORT_LOCAL_AUDIO, enforced.hideShortLocalAudio)
            .putString(KEY_LOCAL_AUDIO_DIRECTORIES, enforced.localAudioDirectories.joinToString("\n"))
            .apply()
        _settings.value = enforced
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        persistSettings(transform(_settings.value))
    }

    fun setWifiQuality(quality: AudioQuality) = updateSettings { it.copy(wifiQuality = quality) }
    fun setMobileQuality(quality: AudioQuality) = updateSettings { it.copy(mobileQuality = quality) }
    fun setDownloadQuality(quality: AudioQuality) = updateSettings { it.copy(downloadQuality = quality) }
    fun setDownloadOverWifiOnly(enabled: Boolean) = updateSettings { it.copy(downloadOverWifiOnly = enabled) }
    fun setGaplessPlayback(enabled: Boolean) = updateSettings { it.copy(gaplessPlayback = enabled) }
    fun setCrossfadeSeconds(seconds: Int) = updateSettings {
        it.copy(crossfadeSeconds = seconds.coerceIn(0, UserSettings.MAX_CROSSFADE_SECONDS))
    }
    fun setMonoAudio(enabled: Boolean) = updateSettings { it.copy(monoAudio = enabled) }
    fun setVolumeNormalization(enabled: Boolean) = updateSettings { it.copy(volumeNormalization = enabled) }
    fun setSkipSilence(enabled: Boolean) = updateSettings { it.copy(skipSilence = enabled) }
    fun setAutoResumeBluetooth(enabled: Boolean) = updateSettings { it.copy(autoResumeBluetooth = enabled) }
    fun setStopPlaybackOnTaskRemoved(enabled: Boolean) =
        updateSettings { it.copy(stopPlaybackOnTaskRemoved = enabled) }
    fun setPlayNextOrder(order: PlayNextOrder) =
        updateSettings { it.copy(playNextOrder = order) }
    fun setTotalCacheLimitMb(limitMb: Int) = updateSettings {
        val normalized = if (limitMb <= 0) -1 else UserSettings.nearestCacheOptionMb(limitMb)
        it.copy(
            totalCacheLimitMb = normalized,
            audioCacheLimitMb = if (normalized <= 0) -1 else ((normalized * 85) / 100).coerceAtLeast(128),
            imageCacheLimitMb = if (normalized <= 0) -1 else ((normalized * 15) / 100).coerceAtLeast(64)
        )
    }
    fun setAudioCacheLimitMb(limitMb: Int) = setTotalCacheLimitMb(limitMb)
    fun setImageCacheLimitMb(limitMb: Int) = setTotalCacheLimitMb(limitMb)
    fun setAppearanceMode(mode: AppAppearanceMode) =
        updateSettings { it.copy(appearanceMode = mode) }
    fun setAmoledBlackEnabled(enabled: Boolean) =
        updateSettings { it.copy(amoledBlackEnabled = enabled) }
    fun setAccentColorArgb(argb: Int) =
        updateSettings { it.copy(accentColorArgb = argb) }
    fun setThemeMode(@Suppress("UNUSED_PARAMETER") mode: ThemeMode) =
        updateSettings { it.copy(themeMode = ThemeMode.PURE_BLACK) }
    fun setNowPlayingBackgroundStyle(style: NowPlayingBackgroundStyle) =
        updateSettings { it.copy(nowPlayingBackgroundStyle = style) }
    fun setLyricsProvider(provider: LyricsProvider) =
        updateSettings { it.copy(lyricsProvider = provider) }

    fun setShowLyricsPreview(show: Boolean) =
        updateSettings { it.copy(showLyricsPreview = show) }

    fun setLyricsProviderVisible(provider: LyricsProvider, visible: Boolean) {
        if (provider == LyricsProvider.AUTO) return
        updateSettings { current ->
            val updatedHidden = if (visible) {
                current.hiddenLyricsProviders - provider
            } else {
                val candidate = current.hiddenLyricsProviders + provider
                // Keep at least 1 lyrics source enabled
                if (candidate.size >= LyricsProvider.DEFAULT_SOURCE_ORDER.size) {
                    current.hiddenLyricsProviders
                } else {
                    candidate
                }
            }
            current.copy(hiddenLyricsProviders = updatedHidden)
        }
    }

    fun moveLyricsProvider(fromIndex: Int, toIndex: Int) {
        updateSettings { current ->
            val list = UserSettings.normalizeLyricsOrder(current.lyricsProviderOrder).toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@updateSettings current
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            current.copy(lyricsProviderOrder = list)
        }
    }

    fun resetLyricsSourcesConfig() {
        updateSettings {
            it.copy(
                lyricsProviderOrder = LyricsProvider.DEFAULT_SOURCE_ORDER,
                hiddenLyricsProviders = emptySet()
            )
        }
    }

    fun setLibraryFilterVisible(filterKey: String, visible: Boolean, totalAvailableFilters: Int) {
        val clean = filterKey.trim()
        if (clean.isEmpty()) return
        updateSettings { current ->
            val updated = if (visible) {
                current.hiddenLibraryFilters - clean
            } else {
                val candidate = current.hiddenLibraryFilters + clean
                // Ensure at least 1 Library filter remains visible
                if (candidate.size >= totalAvailableFilters.coerceAtLeast(1)) {
                    current.hiddenLibraryFilters
                } else {
                    candidate
                }
            }
            current.copy(hiddenLibraryFilters = updated)
        }
    }

    fun moveLibraryFilter(fromIndex: Int, toIndex: Int) {
        updateSettings { current ->
            val list = UserSettings.normalizeLibraryFilterOrder(current.libraryFilterOrder).toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@updateSettings current
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            current.copy(libraryFilterOrder = list)
        }
    }

    fun resetLibraryFiltersConfig() {
        updateSettings {
            it.copy(
                libraryFilterOrder = UserSettings.DEFAULT_LIBRARY_FILTER_ORDER,
                hiddenLibraryFilters = emptySet()
            )
        }
    }

    fun setHomeSectionVisible(section: HomeSection, visible: Boolean) {
        updateSettings { current ->
            val allCount = HomeSection.DEFAULT_ORDER.size
            val updated = if (visible) {
                current.hiddenHomeSections - section
            } else {
                val candidate = current.hiddenHomeSections + section
                if (candidate.size >= allCount) current.hiddenHomeSections else candidate
            }
            current.copy(hiddenHomeSections = updated)
        }
    }

    fun moveHomeSection(fromIndex: Int, toIndex: Int) {
        updateSettings { current ->
            val list = UserSettings.normalizeHomeSectionOrder(current.homeSectionOrder).toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@updateSettings current
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            current.copy(homeSectionOrder = list)
        }
    }

    fun resetHomeSectionsConfig() {
        updateSettings {
            it.copy(
                homeSectionOrder = HomeSection.DEFAULT_ORDER,
                hiddenHomeSections = emptySet()
            )
        }
    }
    fun setDynamicNowPlayingColors(@Suppress("UNUSED_PARAMETER") enabled: Boolean) =
        updateSettings { it.copy(dynamicNowPlayingColors = true) }
    fun setHighResArtwork(@Suppress("UNUSED_PARAMETER") enabled: Boolean) =
        updateSettings { it.copy(highResArtwork = true) }
    fun setEdgeToEdgeNowPlayingArt(enabled: Boolean) =
        updateSettings { it.copy(edgeToEdgeNowPlayingArt = enabled) }
    fun setEdgeToEdgePlaylistCover(enabled: Boolean) =
        updateSettings { it.copy(edgeToEdgePlaylistCover = enabled) }
    fun setLiquidGlassEnabled(enabled: Boolean) =
        updateSettings { it.copy(liquidGlassEnabled = enabled) }
    fun setProgressiveBlurTopBarEnabled(enabled: Boolean) =
        updateSettings { it.copy(progressiveBlurTopBarEnabled = enabled) }
    fun setAnimatedCoverArtEnabled(enabled: Boolean) =
        updateSettings { it.copy(animatedCoverArtEnabled = enabled) }
    fun setTallCoverArtEnabled(enabled: Boolean) =
        updateSettings { it.copy(tallCoverArtEnabled = enabled) }
    fun setArtistLogosEnabled(enabled: Boolean) =
        updateSettings { it.copy(artistLogosEnabled = enabled) }
    fun setLoopingArtistVideoEnabled(enabled: Boolean) =
        updateSettings { it.copy(loopingArtistVideoEnabled = enabled) }
    fun setSleepTimerSmoothFade(enabled: Boolean) =
        updateSettings { it.copy(sleepTimerSmoothFade = enabled) }
    fun setAppLanguage(language: AppLanguage) = updateSettings { it.copy(appLanguage = language) }

    fun setHideShortLocalAudio(enabled: Boolean) =
        updateSettings { it.copy(hideShortLocalAudio = enabled) }

    fun addLocalAudioDirectory(dirPath: String) {
        val cleaned = dirPath.trim().replace('\\', '/')
        if (cleaned.isEmpty()) return
        updateSettings { current ->
            if (current.localAudioDirectories.any { it.equals(cleaned, ignoreCase = true) }) {
                current
            } else {
                current.copy(localAudioDirectories = current.localAudioDirectories + cleaned)
            }
        }
    }

    fun removeLocalAudioDirectory(dirPath: String) {
        updateSettings { current ->
            current.copy(
                localAudioDirectories = current.localAudioDirectories.filterNot {
                    it.equals(dirPath, ignoreCase = true)
                }
            )
        }
    }

    fun clearLocalAudioDirectories() {
        updateSettings { it.copy(localAudioDirectories = emptyList()) }
    }

    fun setEqEnabled(enabled: Boolean) = updateSettings { it.copy(eqEnabled = enabled) }

    fun setEqMode(mode: EqMode) = updateSettings { it.copy(eqMode = mode) }

    fun setEqAutoPreamp(enabled: Boolean) = updateSettings { it.copy(eqAutoPreamp = enabled) }

    fun applyEqPreset(preset: TenBandEqPreset) = updateSettings {
        it.copy(
            eqEnabled = true,
            eqPresetName = preset.presetName,
            eqBandGainsDb = preset.gainsDb.toList()
        )
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) = updateSettings { current ->
        if (bandIndex !in 0 until 10) return@updateSettings current
        val mutable = current.eqBandGainsDb.toMutableList()
        while (mutable.size < 10) mutable.add(0f)
        mutable[bandIndex] = gainDb.coerceIn(-12f, 12f)
        current.copy(
            eqEnabled = true,
            eqPresetName = TenBandEqPreset.CUSTOM_PRESET_NAME,
            eqBandGainsDb = mutable
        )
    }

    fun applyParametricPreset(preset: ParametricEqPreset) = updateSettings {
        it.copy(
            eqEnabled = true,
            eqMode = EqMode.PARAMETRIC,
            parametricPresetName = preset.presetName,
            parametricBands = preset.bands.map { b -> b.sanitized() }
        )
    }

    fun updateParametricBand(updatedBand: ParametricBand) = updateSettings { current ->
        val safe = updatedBand.sanitized()
        val updatedList = current.parametricBands.map { existing ->
            if (existing.id == safe.id) safe else existing
        }
        current.copy(
            eqEnabled = true,
            parametricPresetName = ParametricEqPreset.CUSTOM_PRESET_NAME,
            parametricBands = updatedList
        )
    }

    fun addParametricBand(): Int? {
        val current = _settings.value
        if (current.parametricBands.size >= TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_BANDS) {
            return null
        }
        val nextId = (current.parametricBands.maxOfOrNull { it.id } ?: 0) + 1
        // Place the new band cleanly in the largest logarithmic frequency gap between 40 Hz and 16 kHz
        val sortedLogFreqs = (
            listOf(kotlin.math.ln(35.0), kotlin.math.ln(16000.0)) +
                current.parametricBands.map { kotlin.math.ln(it.frequencyHz.toDouble().coerceIn(20.0, 20000.0)) }
            ).sorted()
        var bestMidLog = kotlin.math.ln(1000.0)
        var bestGap = -1.0
        for (i in 0 until sortedLogFreqs.lastIndex) {
            val gap = sortedLogFreqs[i + 1] - sortedLogFreqs[i]
            if (gap > bestGap) {
                bestGap = gap
                bestMidLog = (sortedLogFreqs[i] + sortedLogFreqs[i + 1]) * 0.5
            }
        }
        val newFreq = kotlin.math.exp(bestMidLog).toFloat().coerceIn(
            TenBandEqualizerAudioProcessor.MIN_PARAMETRIC_FREQ_HZ,
            TenBandEqualizerAudioProcessor.MAX_PARAMETRIC_FREQ_HZ
        )
        val newBand = ParametricBand(
            id = nextId,
            enabled = true,
            type = FilterType.PEAKING,
            frequencyHz = newFreq,
            gainDb = 0f,
            q = 1.0f
        ).sanitized()
        updateSettings { state ->
            state.copy(
                eqEnabled = true,
                parametricPresetName = ParametricEqPreset.CUSTOM_PRESET_NAME,
                parametricBands = state.parametricBands + newBand
            )
        }
        return nextId
    }

    fun removeParametricBand(bandId: Int) = updateSettings { current ->
        if (current.parametricBands.size <= 1) return@updateSettings current
        val remaining = current.parametricBands.filterNot { it.id == bandId }
        if (remaining.isEmpty()) return@updateSettings current
        current.copy(
            parametricPresetName = ParametricEqPreset.CUSTOM_PRESET_NAME,
            parametricBands = remaining
        )
    }

    fun resetParametricToFlat() = updateSettings {
        it.copy(
            parametricPresetName = ParametricEqPreset.FLAT.presetName,
            parametricBands = ParametricEqPreset.FLAT.bands,
            eqPreampDb = 0f
        )
    }

    fun setEqPreampDb(preampDb: Float) = updateSettings {
        it.copy(eqPreampDb = preampDb.coerceIn(-24f, 24f))
    }

    fun resetEqualizerToFlat() = updateSettings {
        if (it.eqMode == EqMode.PARAMETRIC) {
            it.copy(
                parametricPresetName = ParametricEqPreset.FLAT.presetName,
                parametricBands = ParametricEqPreset.FLAT.bands,
                eqPreampDb = 0f
            )
        } else {
            it.copy(
                eqPresetName = TenBandEqPreset.FLAT.presetName,
                eqBandGainsDb = TenBandEqPreset.FLAT.gainsDb,
                eqPreampDb = 0f
            )
        }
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
            put("schemaVersion", 7)
            put("exportedAtEpochMs", System.currentTimeMillis())
            putJsonObject("settings") {
                put("wifiQuality", s.wifiQuality.name)
                put("mobileQuality", s.mobileQuality.name)
                put("downloadQuality", s.downloadQuality.name)
                put("downloadOverWifiOnly", s.downloadOverWifiOnly)
                put("gaplessPlayback", s.gaplessPlayback)
                put("crossfadeSeconds", s.crossfadeSeconds)
                put("monoAudio", s.monoAudio)
                put("volumeNormalization", s.volumeNormalization)
                put("skipSilence", s.skipSilence)
                put("autoResumeBluetooth", s.autoResumeBluetooth)
                put("stopPlaybackOnTaskRemoved", s.stopPlaybackOnTaskRemoved)
                put("playNextOrder", s.playNextOrder.name)
                put("totalCacheLimitMb", s.totalCacheLimitMb)
                put("audioCacheLimitMb", s.audioCacheLimitMb)
                put("imageCacheLimitMb", s.imageCacheLimitMb)
                put("appearanceMode", s.appearanceMode.name)
                put("amoledBlackEnabled", s.amoledBlackEnabled)
                put("accentColorArgb", s.accentColorArgb)
                put("themeMode", s.themeMode.name)
                put("nowPlayingBackgroundStyle", s.nowPlayingBackgroundStyle.name)
                put("lyricsProvider", s.lyricsProvider.name)
                put("showLyricsPreview", s.showLyricsPreview)
                putJsonArray("lyricsProviderOrder") {
                    s.lyricsProviderOrder.forEach { add(JsonPrimitive(it.name)) }
                }
                putJsonArray("hiddenLyricsProviders") {
                    s.hiddenLyricsProviders.forEach { add(JsonPrimitive(it.name)) }
                }
                putJsonArray("libraryFilterOrder") {
                    s.libraryFilterOrder.forEach { add(JsonPrimitive(it)) }
                }
                putJsonArray("hiddenLibraryFilters") {
                    s.hiddenLibraryFilters.forEach { add(JsonPrimitive(it)) }
                }
                putJsonArray("homeSectionOrder") {
                    s.homeSectionOrder.forEach { add(JsonPrimitive(it.name)) }
                }
                putJsonArray("hiddenHomeSections") {
                    s.hiddenHomeSections.forEach { add(JsonPrimitive(it.name)) }
                }
                put("dynamicNowPlayingColors", s.dynamicNowPlayingColors)
                put("highResArtwork", s.highResArtwork)
                put("edgeToEdgeNowPlayingArt", s.edgeToEdgeNowPlayingArt)
                put("edgeToEdgePlaylistCover", s.edgeToEdgePlaylistCover)
                put("liquidGlassEnabled", s.liquidGlassEnabled)
                put("progressiveBlurTopBarEnabled", s.progressiveBlurTopBarEnabled)
                put("animatedCoverArtEnabled", s.animatedCoverArtEnabled)
                put("tallCoverArtEnabled", s.tallCoverArtEnabled)
                put("artistLogosEnabled", s.artistLogosEnabled)
                put("loopingArtistVideoEnabled", s.loopingArtistVideoEnabled)
                put("sleepTimerSmoothFade", s.sleepTimerSmoothFade)
                put("appLanguage", s.appLanguage.code)
                put("eqEnabled", s.eqEnabled)
                put("eqMode", s.eqMode.name)
                put("eqAutoPreamp", s.eqAutoPreamp)
                put("eqPresetName", s.eqPresetName)
                put("eqPreampDb", s.eqPreampDb.toDouble())
                put("parametricPresetName", s.parametricPresetName)
                put("hideShortLocalAudio", s.hideShortLocalAudio)
                putJsonArray("localAudioDirectories") {
                    s.localAudioDirectories.forEach { add(JsonPrimitive(it)) }
                }
                putJsonArray("eqBandGainsDb") {
                    s.eqBandGainsDb.forEach { add(JsonPrimitive(it.toDouble())) }
                }
                putJsonArray("parametricBands") {
                    for (band in s.parametricBands) {
                        val b = band.sanitized()
                        addJsonObject {
                            put("id", b.id)
                            put("enabled", b.enabled)
                            put("type", b.type.name)
                            put("frequencyHz", b.frequencyHz.toDouble())
                            put("gainDb", b.gainDb.toDouble())
                            put("q", b.q.toDouble())
                        }
                    }
                }
            }
            putJsonArray("localPlaylists") {
                for (playlist in localPlaylists) {
                    addJsonObject {
                        put("playlistId", playlist.playlistId)
                        put("title", playlist.title)
                        putJsonArray("trackVideoIds") {
                            for (vid in playlist.trackVideoIds) {
                                add(JsonPrimitive(vid))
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
        val importedBands = (settingsObj["eqBandGainsDb"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.floatOrNull?.coerceIn(-12f, 12f) }
            ?.takeIf { it.size == 10 }
            ?: current.eqBandGainsDb
        val importedParametricBands = parseParametricBandsJsonArray(
            settingsObj["parametricBands"] as? JsonArray
        ) ?: current.parametricBands
        val importedLyricsOrder = (settingsObj["lyricsProviderOrder"] as? JsonArray)
            ?.mapNotNull { elem ->
                val name = elem.jsonPrimitive.contentOrNull ?: return@mapNotNull null
                LyricsProvider.entries.firstOrNull {
                    it != LyricsProvider.AUTO && it.name.equals(name, ignoreCase = true)
                }
            }
            ?.takeIf { it.isNotEmpty() }
            ?.let { UserSettings.normalizeLyricsOrder(it) }
            ?: current.lyricsProviderOrder
        val importedHiddenLyrics = (settingsObj["hiddenLyricsProviders"] as? JsonArray)
            ?.mapNotNull { elem ->
                val name = elem.jsonPrimitive.contentOrNull ?: return@mapNotNull null
                LyricsProvider.entries.firstOrNull {
                    it != LyricsProvider.AUTO && it.name.equals(name, ignoreCase = true)
                }
            }
            ?.toSet()
            ?: current.hiddenLyricsProviders
        val importedLibraryFilterOrder = (settingsObj["libraryFilterOrder"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.takeIf { it.isNotEmpty() }
            ?.let { UserSettings.normalizeLibraryFilterOrder(it) }
            ?: current.libraryFilterOrder
        val importedHiddenLibFilters = (settingsObj["hiddenLibraryFilters"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.toSet()
            ?: current.hiddenLibraryFilters
        val importedHomeSectionOrder = (settingsObj["homeSectionOrder"] as? JsonArray)
            ?.mapNotNull { HomeSection.fromNameOrNull(it.jsonPrimitive.contentOrNull) }
            ?.takeIf { it.isNotEmpty() }
            ?.let { UserSettings.normalizeHomeSectionOrder(it) }
            ?: current.homeSectionOrder
        val importedHiddenHomeSections = (settingsObj["hiddenHomeSections"] as? JsonArray)
            ?.mapNotNull { HomeSection.fromNameOrNull(it.jsonPrimitive.contentOrNull) }
            ?.toSet()
            ?: current.hiddenHomeSections
        val importedLocalDirs = (settingsObj["localAudioDirectories"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { d -> d.isNotEmpty() } }
            ?.distinct()
            ?: current.localAudioDirectories
        val importedTotalCache = settingsObj["totalCacheLimitMb"]?.jsonPrimitive?.intOrNull
            ?: settingsObj["audioCacheLimitMb"]?.jsonPrimitive?.intOrNull?.let { UserSettings.nearestCacheOptionMb(it) }
            ?: current.totalCacheLimitMb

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
            downloadOverWifiOnly = settingsObj["downloadOverWifiOnly"]?.jsonPrimitive?.booleanOrNull
                ?: current.downloadOverWifiOnly,
            gaplessPlayback = settingsObj["gaplessPlayback"]?.jsonPrimitive?.booleanOrNull
                ?: current.gaplessPlayback,
            crossfadeSeconds = (settingsObj["crossfadeSeconds"]?.jsonPrimitive?.intOrNull
                ?: current.crossfadeSeconds).coerceIn(0, UserSettings.MAX_CROSSFADE_SECONDS),
            monoAudio = settingsObj["monoAudio"]?.jsonPrimitive?.booleanOrNull
                ?: current.monoAudio,
            volumeNormalization = settingsObj["volumeNormalization"]?.jsonPrimitive?.booleanOrNull
                ?: current.volumeNormalization,
            skipSilence = settingsObj["skipSilence"]?.jsonPrimitive?.booleanOrNull
                ?: current.skipSilence,
            autoResumeBluetooth = settingsObj["autoResumeBluetooth"]?.jsonPrimitive?.booleanOrNull
                ?: current.autoResumeBluetooth,
            stopPlaybackOnTaskRemoved = settingsObj["stopPlaybackOnTaskRemoved"]?.jsonPrimitive?.booleanOrNull
                ?: current.stopPlaybackOnTaskRemoved,
            totalCacheLimitMb = importedTotalCache,
            audioCacheLimitMb = if (importedTotalCache <= 0) -1 else ((importedTotalCache * 85) / 100).coerceAtLeast(128),
            imageCacheLimitMb = if (importedTotalCache <= 0) -1 else ((importedTotalCache * 15) / 100).coerceAtLeast(64),
            appearanceMode = AppAppearanceMode.fromNameOrDefault(
                settingsObj["appearanceMode"]?.jsonPrimitive?.contentOrNull,
                current.appearanceMode
            ),
            amoledBlackEnabled = settingsObj["amoledBlackEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.amoledBlackEnabled,
            accentColorArgb = settingsObj["accentColorArgb"]?.jsonPrimitive?.intOrNull
                ?: current.accentColorArgb,
            themeMode = ThemeMode.PURE_BLACK,
            nowPlayingBackgroundStyle = NowPlayingBackgroundStyle.fromNameOrDefault(
                settingsObj["nowPlayingBackgroundStyle"]?.jsonPrimitive?.contentOrNull,
                current.nowPlayingBackgroundStyle
            ),
            lyricsProvider = LyricsProvider.fromNameOrDefault(
                settingsObj["lyricsProvider"]?.jsonPrimitive?.contentOrNull,
                current.lyricsProvider
            ),
            lyricsProviderOrder = importedLyricsOrder,
            hiddenLyricsProviders = importedHiddenLyrics,
            showLyricsPreview = settingsObj["showLyricsPreview"]?.jsonPrimitive?.booleanOrNull
                ?: current.showLyricsPreview,
            libraryFilterOrder = importedLibraryFilterOrder,
            hiddenLibraryFilters = importedHiddenLibFilters,
            homeSectionOrder = importedHomeSectionOrder,
            hiddenHomeSections = importedHiddenHomeSections,
            playNextOrder = PlayNextOrder.fromNameOrDefault(
                settingsObj["playNextOrder"]?.jsonPrimitive?.contentOrNull,
                current.playNextOrder
            ),
            dynamicNowPlayingColors = true,
            highResArtwork = true,
            edgeToEdgeNowPlayingArt = settingsObj["edgeToEdgeNowPlayingArt"]?.jsonPrimitive?.booleanOrNull
                ?: current.edgeToEdgeNowPlayingArt,
            edgeToEdgePlaylistCover = settingsObj["edgeToEdgePlaylistCover"]?.jsonPrimitive?.booleanOrNull
                ?: current.edgeToEdgePlaylistCover,
            liquidGlassEnabled = settingsObj["liquidGlassEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.liquidGlassEnabled,
            progressiveBlurTopBarEnabled = settingsObj["progressiveBlurTopBarEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.progressiveBlurTopBarEnabled,
            animatedCoverArtEnabled = settingsObj["animatedCoverArtEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.animatedCoverArtEnabled,
            tallCoverArtEnabled = settingsObj["tallCoverArtEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.tallCoverArtEnabled,
            artistLogosEnabled = settingsObj["artistLogosEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.artistLogosEnabled,
            loopingArtistVideoEnabled = settingsObj["loopingArtistVideoEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.loopingArtistVideoEnabled,
            sleepTimerSmoothFade = settingsObj["sleepTimerSmoothFade"]?.jsonPrimitive?.booleanOrNull
                ?: current.sleepTimerSmoothFade,
            appLanguage = AppLanguage.fromCodeOrDefault(
                settingsObj["appLanguage"]?.jsonPrimitive?.contentOrNull ?: current.appLanguage.code
            ),
            eqEnabled = settingsObj["eqEnabled"]?.jsonPrimitive?.booleanOrNull
                ?: current.eqEnabled,
            eqMode = EqMode.fromNameOrDefault(
                settingsObj["eqMode"]?.jsonPrimitive?.contentOrNull,
                current.eqMode
            ),
            eqAutoPreamp = settingsObj["eqAutoPreamp"]?.jsonPrimitive?.booleanOrNull
                ?: current.eqAutoPreamp,
            eqPresetName = settingsObj["eqPresetName"]?.jsonPrimitive?.contentOrNull
                ?: current.eqPresetName,
            eqBandGainsDb = importedBands,
            eqPreampDb = (settingsObj["eqPreampDb"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: current.eqPreampDb)
                .coerceIn(-24f, 24f),
            parametricPresetName = settingsObj["parametricPresetName"]?.jsonPrimitive?.contentOrNull
                ?: current.parametricPresetName,
            parametricBands = importedParametricBands,
            hideShortLocalAudio = settingsObj["hideShortLocalAudio"]?.jsonPrimitive?.booleanOrNull
                ?: current.hideShortLocalAudio,
            localAudioDirectories = importedLocalDirs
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
        const val MAX_PINNED_PLAYLISTS = 5
        private const val PREFS_NAME = "treblewave_user_settings"
        private const val KEY_WIFI_QUALITY = "wifi_quality"
        private const val KEY_MOBILE_QUALITY = "mobile_quality"
        private const val KEY_DOWNLOAD_QUALITY = "download_quality"
        private const val KEY_DOWNLOAD_OVER_WIFI_ONLY = "download_over_wifi_only"
        private const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
        private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
        private const val KEY_MONO_AUDIO = "mono_audio"
        private const val KEY_VOLUME_NORMALIZATION = "volume_normalization"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_AUTO_RESUME_BT = "auto_resume_bluetooth"
        private const val KEY_STOP_PLAYBACK_ON_TASK_REMOVED = "stop_playback_on_task_removed"
        private const val KEY_PLAY_NEXT_ORDER = "play_next_order"
        private const val KEY_TOTAL_CACHE_LIMIT_MB = "total_cache_limit_mb"
        private const val KEY_AUDIO_CACHE_LIMIT_MB = "audio_cache_limit_mb"
        private const val KEY_IMAGE_CACHE_LIMIT_MB = "image_cache_limit_mb"
        private const val KEY_APPEARANCE_MODE = "appearance_mode"
        private const val KEY_AMOLED_BLACK_ENABLED = "amoled_black_enabled"
        private const val KEY_ACCENT_COLOR_ARGB = "accent_color_argb"
        private const val KEY_THEME_MODE = "theme_mode"

        /** Official Apple Music signature rose-crimson pink accent (#FA2D48). */
        const val DEFAULT_ACCENT_COLOR_ARGB: Int = 0xFFFA2D48.toInt()

        /** Sentinel value for adaptive Monochrome accent (White in Dark mode, Black in Light mode). */
        const val MONOCHROME_ACCENT_ARGB: Int = 0
        private const val KEY_NOW_PLAYING_BG_STYLE = "now_playing_bg_style"
        private const val KEY_LYRICS_PROVIDER = "lyrics_provider"
        private const val KEY_LYRICS_PROVIDER_ORDER = "lyrics_provider_order"
        private const val KEY_HIDDEN_LYRICS_PROVIDERS = "hidden_lyrics_providers"
        private const val KEY_SHOW_LYRICS_PREVIEW = "show_lyrics_preview"
        private const val KEY_LIBRARY_FILTER_ORDER = "library_filter_order"
        private const val KEY_HIDDEN_LIBRARY_FILTERS = "hidden_library_filters"
        private const val KEY_HOME_SECTION_ORDER = "home_section_order"
        private const val KEY_HIDDEN_HOME_SECTIONS = "hidden_home_sections"
        private const val KEY_DYNAMIC_NOW_PLAYING_COLORS = "dynamic_now_playing_colors"
        private const val KEY_HIGH_RES_ARTWORK = "high_res_artwork"
        private const val KEY_EDGE_TO_EDGE_NOW_PLAYING_ART = "edge_to_edge_now_playing_art"
        private const val KEY_EDGE_TO_EDGE_PLAYLIST_COVER = "edge_to_edge_playlist_cover"
        private const val KEY_LIQUID_GLASS_ENABLED = "liquid_glass_enabled"
        private const val KEY_PROGRESSIVE_BLUR_TOP_BAR_ENABLED = "progressive_blur_top_bar_enabled"
        private const val KEY_ANIMATED_COVER_ART_ENABLED = "animated_cover_art_enabled"
        private const val KEY_TALL_COVER_ART_ENABLED = "tall_cover_art_enabled"
        private const val KEY_ARTIST_LOGOS_ENABLED = "artist_logos_enabled"
        private const val KEY_LOOPING_ARTIST_VIDEO_ENABLED = "looping_artist_video_enabled"
        private const val KEY_SLEEP_TIMER_SMOOTH_FADE = "sleep_timer_smooth_fade"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_MODE = "eq_mode"
        private const val KEY_EQ_AUTO_PREAMP = "eq_auto_preamp"
        private const val KEY_EQ_PRESET_NAME = "eq_preset_name"
        private const val KEY_EQ_BANDS_DB = "eq_bands_db"
        private const val KEY_EQ_PREAMP_DB = "eq_preamp_db"
        private const val KEY_PARAMETRIC_PRESET_NAME = "parametric_preset_name"
        private const val KEY_PARAMETRIC_BANDS_JSON = "parametric_bands_json"
        private const val KEY_HIDE_SHORT_LOCAL_AUDIO = "hide_short_local_audio"
        private const val KEY_LOCAL_AUDIO_DIRECTORIES = "local_audio_directories"
        private const val KEY_SYNC_LOGS = "sync_diagnostics_logs"
        private const val KEY_DOWNLOADED_COLLECTION_IDS = "explicitly_downloaded_collection_ids"
        private const val KEY_PINNED_PLAYLIST_IDS = "pinned_playlist_ids"
        private const val KEY_PINNED_DOWNLOAD_PLAYLIST_IDS = "pinned_download_playlist_ids"
        private const val KEY_REMEMBERED_SHUFFLE = "remembered_shuffle_enabled"
        private const val KEY_REMEMBERED_AUTOPLAY = "remembered_autoplay_enabled"
        private const val KEY_REMEMBERED_REPEAT_MODE = "remembered_repeat_mode"
        private const val KEY_LIBRARY_GRID_VIEW_PREFIX = "library_grid_view_"
        private const val KEY_LIBRARY_SORT_ORDER_PREFIX = "library_sort_order_"
        private const val KEY_LIBRARY_SORT_ASC_PREFIX = "library_sort_asc_"
        private const val KEY_PLAYLIST_SORT_ORDER_PREFIX = "playlist_sort_order_"
        private const val KEY_PLAYLIST_SORT_ASC_PREFIX = "playlist_sort_asc_"
        private const val KEY_AVATAR_SOURCE_PREFIX = "account_avatar_source_"
        private const val KEY_TRACK_LYRICS_OFFSET_PREFIX = "track_lyrics_offset_"
        private const val KEY_LAST_PLAYBACK_SESSION = "last_playback_session_json"
        const val MAX_LYRICS_OFFSET_MS = 5_000L
        private const val MAX_PERSISTED_QUEUE_SIZE = 250
        private const val MAX_SYNC_LOGS = 25
    }
}
