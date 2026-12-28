package com.amil.treblewave.data.lastfm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.TreeMap

enum class LastFmPeriod(val apiValue: String, val label: String) {
    DAYS_7("7day", "7 Days"),
    MONTH_1("1month", "1 Month"),
    MONTH_3("3month", "3 Months"),
    MONTH_6("6month", "6 Months"),
    MONTH_12("12month", "12 Months"),
    OVERALL("overall", "Overall")
}

data class LastFmSession(
    val username: String,
    val sessionKey: String
)

data class LastFmUserInfo(
    val username: String,
    val realName: String?,
    val playCount: Long,
    val artistCount: Long,
    val albumCount: Long,
    val trackCount: Long,
    val avatarUrl: String?,
    val registeredEpochSec: Long?,
    val profileUrl: String?
)

data class LastFmRecentTrack(
    val title: String,
    val artist: String,
    val album: String?,
    val imageUrl: String?,
    val isNowPlaying: Boolean,
    val playedAtEpochSec: Long?
)

data class LastFmRankedArtist(
    val rank: Int,
    val name: String,
    val playCount: Long,
    val imageUrl: String?
)

data class LastFmRankedTrack(
    val rank: Int,
    val title: String,
    val artist: String,
    val playCount: Long,
    val imageUrl: String?
)

data class LastFmRankedAlbum(
    val rank: Int,
    val title: String,
    val artist: String,
    val playCount: Long,
    val imageUrl: String?
)

data class LastFmSimilarArtist(
    val name: String,
    val matchScore: Float,
    val imageUrl: String?
)

data class LastFmSimilarTrack(
    val title: String,
    val artist: String,
    val matchScore: Float,
    val imageUrl: String?
)

/**
 * Full HTTPS Last.fm Web Services 2.0 client supporting MD5-signed write operations
 * (`auth.getMobileSession`, `track.updateNowPlaying`, `track.scrobble`, `track.love`/`unlove`)
 * and listening analytics + discovery endpoints (`user.getInfo`, `getRecentTracks`, `getTop*`,
 * `artist.getSimilar`, `track.getSimilar`).
 */
class LastFmClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun authenticateMobileSession(
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String
    ): Result<LastFmSession> = withContext(Dispatchers.IO) {
        runCatching {
            val params = linkedMapOf(
                "method" to "auth.getMobileSession",
                "username" to username.trim(),
                "password" to password,
                "api_key" to apiKey.trim()
            )
            val root = executeSignedPost(params, apiSecret.trim())
            val session = root["session"]?.jsonObject
                ?: throw IllegalStateException("Last.fm did not return a session object")
            val name = session["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: username.trim()
            val key = session["key"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Last.fm session key was empty")
            LastFmSession(username = name, sessionKey = key)
        }
    }

    suspend fun updateNowPlaying(
        config: LastFmConfigState,
        artist: String,
        track: String,
        album: String?,
        durationSec: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isConnected) { "Last.fm not connected" }
            val params = linkedMapOf(
                "method" to "track.updateNowPlaying",
                "artist" to artist,
                "track" to track,
                "api_key" to config.apiKey,
                "sk" to config.sessionKey
            )
            if (!album.isNullOrBlank()) params["album"] = album
            if (durationSec != null && durationSec > 0) params["duration"] = durationSec.toString()
            executeSignedPost(params, config.apiSecret)
            Unit
        }
    }

    suspend fun scrobbleBatch(
        config: LastFmConfigState,
        items: List<PendingScrobble>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isConnected) { "Last.fm not connected" }
            if (items.isEmpty()) return@runCatching
            val chunk = items.take(50)
            val params = linkedMapOf(
                "method" to "track.scrobble",
                "api_key" to config.apiKey,
                "sk" to config.sessionKey
            )
            chunk.forEachIndexed { idx, item ->
                params["artist[$idx]"] = item.artist
                params["track[$idx]"] = item.track
                params["timestamp[$idx]"] = item.timestampSec.toString()
                if (!item.album.isNullOrBlank()) params["album[$idx]"] = item.album
                val dur = item.durationSec
                if (dur != null && dur > 0) params["duration[$idx]"] = dur.toString()
            }
            executeSignedPost(params, config.apiSecret)
            Unit
        }
    }

    suspend fun setTrackLoved(
        config: LastFmConfigState,
        artist: String,
        track: String,
        loved: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isConnected) { "Last.fm not connected" }
            val params = linkedMapOf(
                "method" to if (loved) "track.love" else "track.unlove",
                "artist" to artist,
                "track" to track,
                "api_key" to config.apiKey,
                "sk" to config.sessionKey
            )
            executeSignedPost(params, config.apiSecret)
            Unit
        }
    }

    suspend fun fetchUserInfo(config: LastFmConfigState): Result<LastFmUserInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank() && config.username.isNotBlank()) { "Last.fm not connected" }
            val root = executeGet(
                mapOf(
                    "method" to "user.getInfo",
                    "user" to config.username,
                    "api_key" to config.apiKey
                )
            )
            val user = root["user"]?.jsonObject ?: throw IllegalStateException("Missing user info")
            LastFmUserInfo(
                username = user["name"]?.jsonPrimitive?.contentOrNull ?: config.username,
                realName = user["realname"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                playCount = user["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                artistCount = user["artist_count"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                albumCount = user["album_count"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                trackCount = user["track_count"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                avatarUrl = extractBestImage(user["image"]),
                registeredEpochSec = user["registered"]?.jsonObject?.get("unixtime")
                    ?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                profileUrl = user["url"]?.jsonPrimitive?.contentOrNull
            )
        }
    }

    suspend fun fetchRecentTracks(
        config: LastFmConfigState,
        limit: Int = 30
    ): Result<List<LastFmRecentTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank() && config.username.isNotBlank()) { "Last.fm not connected" }
            val root = executeGet(
                mapOf(
                    "method" to "user.getRecentTracks",
                    "user" to config.username,
                    "limit" to limit.coerceIn(1, 50).toString(),
                    "api_key" to config.apiKey
                )
            )
            val tracks = asJsonObjectList(root["recenttracks"]?.jsonObject?.get("track"))
            tracks.mapNotNull { obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val artist = obj["artist"]?.let { el ->
                    (el as? JsonObject)?.get("#text")?.jsonPrimitive?.contentOrNull
                        ?: (el as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                        ?: el.jsonPrimitive.contentOrNull
                }.orEmpty().ifBlank { "Unknown Artist" }
                val album = (obj["album"] as? JsonObject)?.get("#text")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val nowPlaying = (obj["@attr"] as? JsonObject)?.get("nowplaying")
                    ?.jsonPrimitive?.contentOrNull.equals("true", ignoreCase = true)
                val ts = (obj["date"] as? JsonObject)?.get("uts")
                    ?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                LastFmRecentTrack(
                    title = title,
                    artist = artist,
                    album = album,
                    imageUrl = extractBestImage(obj["image"]),
                    isNowPlaying = nowPlaying,
                    playedAtEpochSec = ts
                )
            }
        }
    }

    suspend fun fetchTopArtists(
        config: LastFmConfigState,
        period: LastFmPeriod,
        limit: Int = 25
    ): Result<List<LastFmRankedArtist>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank() && config.username.isNotBlank()) { "Last.fm not connected" }
            val root = executeGet(
                mapOf(
                    "method" to "user.getTopArtists",
                    "user" to config.username,
                    "period" to period.apiValue,
                    "limit" to limit.coerceIn(1, 50).toString(),
                    "api_key" to config.apiKey
                )
            )
            val artists = asJsonObjectList(root["topartists"]?.jsonObject?.get("artist"))
            artists.mapIndexedNotNull { idx, obj ->
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val plays = obj["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val rank = (obj["@attr"] as? JsonObject)?.get("rank")?.jsonPrimitive?.intOrNull ?: (idx + 1)
                LastFmRankedArtist(
                    rank = rank,
                    name = name,
                    playCount = plays,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchTopTracks(
        config: LastFmConfigState,
        period: LastFmPeriod,
        limit: Int = 25
    ): Result<List<LastFmRankedTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank() && config.username.isNotBlank()) { "Last.fm not connected" }
            val root = executeGet(
                mapOf(
                    "method" to "user.getTopTracks",
                    "user" to config.username,
                    "period" to period.apiValue,
                    "limit" to limit.coerceIn(1, 50).toString(),
                    "api_key" to config.apiKey
                )
            )
            val tracks = asJsonObjectList(root["toptracks"]?.jsonObject?.get("track"))
            tracks.mapIndexedNotNull { idx, obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "Unknown Artist"
                val plays = obj["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val rank = (obj["@attr"] as? JsonObject)?.get("rank")?.jsonPrimitive?.intOrNull ?: (idx + 1)
                LastFmRankedTrack(
                    rank = rank,
                    title = title,
                    artist = artist,
                    playCount = plays,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchTopAlbums(
        config: LastFmConfigState,
        period: LastFmPeriod,
        limit: Int = 25
    ): Result<List<LastFmRankedAlbum>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank() && config.username.isNotBlank()) { "Last.fm not connected" }
            val root = executeGet(
                mapOf(
                    "method" to "user.getTopAlbums",
                    "user" to config.username,
                    "period" to period.apiValue,
                    "limit" to limit.coerceIn(1, 50).toString(),
                    "api_key" to config.apiKey
                )
            )
            val albums = asJsonObjectList(root["topalbums"]?.jsonObject?.get("album"))
            albums.mapIndexedNotNull { idx, obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "Unknown Artist"
                val plays = obj["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val rank = (obj["@attr"] as? JsonObject)?.get("rank")?.jsonPrimitive?.intOrNull ?: (idx + 1)
                LastFmRankedAlbum(
                    rank = rank,
                    title = title,
                    artist = artist,
                    playCount = plays,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchSimilarArtists(
        config: LastFmConfigState,
        artistName: String,
        limit: Int = 16
    ): Result<List<LastFmSimilarArtist>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "artist.getSimilar",
                    "artist" to artistName.trim(),
                    "autocorrect" to "1",
                    "limit" to limit.coerceIn(1, 30).toString(),
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["similarartists"]?.jsonObject?.get("artist"))
            list.mapNotNull { obj ->
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val match = obj["match"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.coerceIn(0f, 1f) ?: 0f
                LastFmSimilarArtist(
                    name = name,
                    matchScore = match,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchSimilarTracks(
        config: LastFmConfigState,
        artistName: String,
        trackTitle: String,
        limit: Int = 16
    ): Result<List<LastFmSimilarTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "track.getSimilar",
                    "artist" to artistName.trim(),
                    "track" to trackTitle.trim(),
                    "autocorrect" to "1",
                    "limit" to limit.coerceIn(1, 30).toString(),
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["similartracks"]?.jsonObject?.get("track"))
            list.mapNotNull { obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "Unknown Artist"
                val match = obj["match"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.coerceIn(0f, 1f) ?: 0f
                LastFmSimilarTrack(
                    title = title,
                    artist = artist,
                    matchScore = match,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchArtistTopAlbums(
        config: LastFmConfigState,
        artistName: String,
        limit: Int = 8
    ): Result<List<LastFmRankedAlbum>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "artist.getTopAlbums",
                    "artist" to artistName.trim(),
                    "autocorrect" to "1",
                    "limit" to limit.coerceIn(1, 30).toString(),
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["topalbums"]?.jsonObject?.get("album"))
            list.mapIndexedNotNull { idx, obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("(null)", ignoreCase = true) }
                    ?: return@mapIndexedNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: artistName.trim()
                val plays = obj["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                LastFmRankedAlbum(
                    rank = idx + 1,
                    title = title,
                    artist = artist,
                    playCount = plays,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchArtistTopTracks(
        config: LastFmConfigState,
        artistName: String,
        limit: Int = 8
    ): Result<List<LastFmRankedTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "artist.getTopTracks",
                    "artist" to artistName.trim(),
                    "autocorrect" to "1",
                    "limit" to limit.coerceIn(1, 30).toString(),
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["toptracks"]?.jsonObject?.get("track"))
            list.mapIndexedNotNull { idx, obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: artistName.trim()
                val plays = obj["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                LastFmRankedTrack(
                    rank = idx + 1,
                    title = title,
                    artist = artist,
                    playCount = plays,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchArtistTopTags(
        config: LastFmConfigState,
        artistName: String,
        limit: Int = 5
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "artist.getTopTags",
                    "artist" to artistName.trim(),
                    "autocorrect" to "1",
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["toptags"]?.jsonObject?.get("tag"))
            list.mapNotNull { obj ->
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.length in 2..32 && !it.equals("seen live", ignoreCase = true) }
                    ?: return@mapNotNull null
                val count = obj["count"]?.jsonPrimitive?.intOrNull ?: 0
                if (count >= 15) name else null
            }.take(limit.coerceIn(1, 10))
        }
    }

    suspend fun fetchTagTopTracks(
        config: LastFmConfigState,
        tag: String,
        limit: Int = 16
    ): Result<List<LastFmRankedTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "tag.getTopTracks",
                    "tag" to tag.trim(),
                    "limit" to limit.coerceIn(1, 30).toString(),
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["tracks"]?.jsonObject?.get("track"))
            list.mapIndexedNotNull { idx, obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                LastFmRankedTrack(
                    rank = idx + 1,
                    title = title,
                    artist = artist,
                    playCount = 0L,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    suspend fun fetchChartTopTracks(
        config: LastFmConfigState,
        limit: Int = 16
    ): Result<List<LastFmRankedTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "Missing Last.fm API key" }
            val root = executeGet(
                mapOf(
                    "method" to "chart.getTopTracks",
                    "limit" to limit.coerceIn(1, 30).toString(),
                    "api_key" to config.apiKey
                )
            )
            val list = asJsonObjectList(root["tracks"]?.jsonObject?.get("track"))
            list.mapIndexedNotNull { idx, obj ->
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val artist = (obj["artist"] as? JsonObject)?.get("name")
                    ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapIndexedNotNull null
                val plays = obj["playcount"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                LastFmRankedTrack(
                    rank = idx + 1,
                    title = title,
                    artist = artist,
                    playCount = plays,
                    imageUrl = extractBestImage(obj["image"])
                )
            }
        }
    }

    private fun executeGet(params: Map<String, String>): JsonObject {
        val urlBuilder = API_BASE_URL.toHttpUrl().newBuilder()
        for ((k, v) in params) {
            urlBuilder.addQueryParameter(k, v)
        }
        urlBuilder.addQueryParameter("format", "json")

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        return okHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            if (obj != null && obj.containsKey("error")) {
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Last.fm API error"
                throw IllegalStateException(msg)
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("Last.fm HTTP ${response.code}")
            }
            obj ?: throw IllegalStateException("Invalid JSON response from Last.fm")
        }
    }

    private fun executeSignedPost(params: Map<String, String>, apiSecret: String): JsonObject {
        val sig = computeApiSignature(params, apiSecret)
        val formBuilder = FormBody.Builder()
        for ((k, v) in params) {
            formBuilder.add(k, v)
        }
        formBuilder.add("api_sig", sig)
        formBuilder.add("format", "json")

        val request = Request.Builder()
            .url(API_BASE_URL)
            .header("User-Agent", USER_AGENT)
            .post(formBuilder.build())
            .build()

        return okHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            if (obj != null && obj.containsKey("error")) {
                val code = obj["error"]?.jsonPrimitive?.intOrNull
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Last.fm error"
                throw IllegalStateException(if (code != null) "Last.fm ($code): $msg" else msg)
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("Last.fm HTTP ${response.code}")
            }
            obj ?: throw IllegalStateException("Invalid JSON response from Last.fm")
        }
    }

    private fun computeApiSignature(params: Map<String, String>, apiSecret: String): String {
        val sorted = TreeMap<String, String>(params)
        sorted.remove("format")
        sorted.remove("callback")
        val sb = StringBuilder()
        for ((k, v) in sorted) {
            sb.append(k).append(v)
        }
        sb.append(apiSecret)
        val digest = MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun asJsonObjectList(element: JsonElement?): List<JsonObject> {
        return when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(element)
            else -> emptyList()
        }
    }

    private fun extractBestImage(element: JsonElement?): String? {
        val images = asJsonObjectList(element)
        if (images.isEmpty()) return null
        val preferredOrder = listOf("extralarge", "large", "medium", "small")
        for (size in preferredOrder) {
            val url = images.firstOrNull {
                it["size"]?.jsonPrimitive?.contentOrNull.equals(size, ignoreCase = true)
            }?.get("#text")?.jsonPrimitive?.contentOrNull?.trim()
            if (!url.isNullOrBlank() && !isLastFmPlaceholderImage(url)) {
                return url
            }
        }
        return images.lastOrNull()
            ?.get("#text")?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotBlank() && !isLastFmPlaceholderImage(it) }
    }

    private fun isLastFmPlaceholderImage(url: String): Boolean {
        // Last.fm's generic star placeholder hash (used when Last.fm hides artist photos)
        return url.contains("2a96cbd8b46e442fc41c2b86b821562f")
    }

    companion object {
        private const val API_BASE_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val USER_AGENT = "TrebleWave/1.2.0 (Android)"
        const val API_CREATE_URL = "https://www.last.fm/api/account/create"
    }
}
