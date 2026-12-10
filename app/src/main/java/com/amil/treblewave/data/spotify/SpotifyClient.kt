package com.amil.treblewave.data.spotify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI

data class SpotifyPlaylistSummary(
    val id: String,
    val name: String,
    val owner: String?,
    val imageUrl: String?,
    val trackCount: Int? = null
)

data class SpotifyTrackItem(
    val id: String = "",
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Int = 0,
    val imageUrl: String? = null
)

data class SpotifyPlaylistDetails(
    val id: String,
    val title: String,
    val description: String = "",
    val imageUrl: String? = null,
    val tracks: List<SpotifyTrackItem>
)

/**
 * Fetches Spotify playlists and tracks via:
 * 1. **Public Playlist Links (no sign-in required)**: Parses Spotify's embed `__NEXT_DATA__` page
 *    and paginates remaining tracks (> 100) using the embed session token against Pathfinder.
 * 2. **Signed-in Spotify Library**: Fetches all user playlists (including Private playlists and
 *    Liked Songs) using Spotify WebPlayer's Pathfinder GraphQL API with Web API v1 fallback.
 */
class SpotifyClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Parses a Spotify playlist link (`https://open.spotify.com/playlist/...`,
     * `https://open.spotify.com/intl-xx/playlist/...`, `spotify:playlist:...`) or resolves
     * a short `spotify.link` / `spoti.fi` redirect URL into a 22-char playlist ID.
     */
    suspend fun resolvePlaylistId(input: String): String? = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return@withContext null

        extractPlaylistIdSync(trimmed)?.let { return@withContext it }

        // Resolve short links (spotify.link / spoti.fi) by following HTTP redirects
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return@withContext null
        val host = uri.host?.lowercase().orEmpty()
        if (host.contains("spotify.link") || host.contains("spoti.fi")) {
            val redirectedUrl = runCatching {
                val req = Request.Builder()
                    .url(trimmed)
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    resp.request.url.toString()
                }
            }.getOrNull()
            if (!redirectedUrl.isNullOrBlank()) {
                return@withContext extractPlaylistIdSync(redirectedUrl)
            }
        }
        null
    }

    fun extractPlaylistIdSync(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (PLAYLIST_ID_REGEX.matches(trimmed)) return trimmed

        if (trimmed.startsWith("spotify:playlist:", ignoreCase = true)) {
            val id = trimmed.substringAfter("spotify:playlist:")
                .substringBefore("?")
                .substringBefore("/")
            return id.takeIf { PLAYLIST_ID_REGEX.matches(it) }
        }

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase().orEmpty()
        if (host != "spotify.com" && !host.endsWith(".spotify.com")) return null

        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val playlistIdx = segments.indexOf("playlist")
        if (playlistIdx == -1 || playlistIdx + 1 >= segments.size) return null
        return segments[playlistIdx + 1].takeIf { PLAYLIST_ID_REGEX.matches(it) }
    }

    /**
     * Fetches a public Spotify playlist by [playlistId] without requiring user login.
     */
    suspend fun fetchPublicPlaylist(playlistId: String): SpotifyPlaylistDetails = withContext(Dispatchers.IO) {
        val url = "https://open.spotify.com/embed/playlist/$playlistId"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()

        val html = okHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful || body.isBlank()) {
                throw IllegalStateException("Could not load Spotify playlist (HTTP ${response.code})")
            }
            body
        }

        val match = NEXT_DATA_REGEX.find(html)
            ?: throw IllegalStateException("Could not parse Spotify playlist. Make sure the playlist is public.")

        val root = json.parseToJsonElement(match.groupValues[1]).jsonObject
        val props = root.obj("props")?.obj("pageProps")
        val entity = props?.obj("state")?.obj("data")?.obj("entity")
            ?: props?.obj("entity")
            ?: throw IllegalStateException("Spotify playlist is unavailable or set to private.")

        val title = entity.str("name")?.ifBlank { null }
            ?: entity.str("title")?.ifBlank { null }
            ?: "Imported Spotify Playlist"

        val cover = entity.obj("visualIdentity")?.arr("image")
            ?.firstOrNull()?.let { runCatching { it.jsonObject.str("url") }.getOrNull() }
            ?: entity.obj("coverArt")?.arr("sources")?.firstOrNull()
                ?.let { runCatching { it.jsonObject.str("url") }.getOrNull() }

        val trackListJson = entity.arr("trackList") ?: entity.arr("tracks") ?: JsonArray(emptyList())
        val tracks = mutableListOf<SpotifyTrackItem>()
        for (element in trackListJson) {
            val obj = runCatching { element.jsonObject }.getOrNull() ?: continue
            val trackTitle = obj.str("title")?.ifBlank { null }
                ?: obj.str("name")?.ifBlank { null }
                ?: continue
            val artist = obj.str("subtitle")?.ifBlank { null }
                ?: obj.arr("artists")?.mapNotNull {
                    runCatching { it.jsonObject.str("name") }.getOrNull()
                }?.joinToString(", ")
                ?: ""
            val durationMs = obj.int("duration") ?: obj.int("duration_ms") ?: 0
            val trackId = obj.str("uri")?.substringAfterLast(":").orEmpty()
            tracks.add(
                SpotifyTrackItem(
                    id = trackId,
                    title = trackTitle.trim(),
                    artist = artist.trim(),
                    durationMs = durationMs
                )
            )
        }

        if (tracks.isEmpty()) {
            throw IllegalStateException("No tracks found in this Spotify playlist.")
        }

        // Embed page caps at 100 tracks; paginate the remainder with the anonymous embed token if present
        if (tracks.size >= EMBED_TRACK_LIMIT) {
            val embedToken = props?.obj("state")?.obj("settings")?.obj("session")?.str("accessToken")
            if (!embedToken.isNullOrBlank()) {
                runCatching {
                    fetchRemainingEmbedTracks(playlistId, embedToken, tracks.size)
                }.getOrNull()?.let { extra ->
                    tracks.addAll(extra)
                }
            }
        }

        SpotifyPlaylistDetails(
            id = playlistId,
            title = title,
            description = "Imported from Spotify",
            imageUrl = cover,
            tracks = tracks
        )
    }

    /**
     * Fetches the connected user's display name (best-effort).
     */
    suspend fun fetchUserDisplayName(bearerToken: String, clientToken: String?): String? = withContext(Dispatchers.IO) {
        val headers = authHeaders(bearerToken, clientToken)
        runCatching {
            val req = Request.Builder()
                .url("https://api.spotify.com/v1/me")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                obj.str("display_name")?.ifBlank { null } ?: obj.str("id")?.ifBlank { null }
            }
        }.getOrNull()
    }

    /**
     * Fetches all playlists in the signed-in user's Spotify library (including Liked Songs and
     * private playlists). Uses Pathfinder v2 first with automatic Web API v1 fallback.
     */
    suspend fun fetchUserPlaylists(
        bearerToken: String,
        clientToken: String?
    ): List<SpotifyPlaylistSummary> = withContext(Dispatchers.IO) {
        val headers = authHeaders(bearerToken, clientToken)
        val likedItem = SpotifyPlaylistSummary(
            id = LIKED_ID,
            name = "Liked Songs",
            owner = "Your Spotify Library",
            imageUrl = LIKED_COVER
        )

        val gqlResult = runCatching {
            val collected = mutableListOf<SpotifyPlaylistSummary>()
            var offset = 0
            while (true) {
                val variables = buildJsonObject {
                    putJsonArray("filters") { add("Playlists") }
                    put("order", null as String?)
                    put("textFilter", "")
                    putJsonArray("features") {
                        add("LIKED_SONGS")
                        add("YOUR_EPISODES_V2")
                        add("PRERELEASES")
                        add("EVENTS")
                    }
                    put("limit", 50)
                    put("offset", offset)
                    put("flatten", true)
                    putJsonArray("expandedFolders") {}
                    put("folderUri", null as String?)
                    put("includeFoldersWhenFlattening", false)
                }
                val root = postPathfinder("libraryV3", HASH_LIBRARY_V3, variables, headers)
                val (items, total, rawCount) = parsePathfinderPlaylistPage(root)
                collected.addAll(items)
                offset += rawCount
                if (rawCount == 0 || offset >= total) break
            }
            collected
        }

        val playlists = gqlResult.getOrElse {
            fetchUserPlaylistsViaWebApi(headers)
        }

        listOf(likedItem) + playlists.distinctBy { it.id }
    }

    /**
     * Fetches every track of a signed-in user's playlist (or [LIKED_ID] for Liked Songs).
     */
    suspend fun fetchUserPlaylistTracks(
        playlistId: String,
        bearerToken: String,
        clientToken: String?
    ): List<SpotifyTrackItem> = withContext(Dispatchers.IO) {
        val headers = authHeaders(bearerToken, clientToken)
        val gqlResult = runCatching {
            val collected = mutableListOf<SpotifyTrackItem>()
            var offset = 0
            while (true) {
                val (items, total, rawCount) = if (playlistId == LIKED_ID) {
                    val vars = buildJsonObject {
                        put("offset", offset)
                        put("limit", 100)
                    }
                    parsePathfinderLikedPage(postPathfinder("fetchLibraryTracks", HASH_LIKED_TRACKS, vars, headers))
                } else {
                    val vars = buildJsonObject {
                        put("uri", "spotify:playlist:$playlistId")
                        put("offset", offset)
                        put("limit", 100)
                        put("enableWatchFeedEntrypoint", false)
                    }
                    parsePathfinderTrackPage(postPathfinder("fetchPlaylist", HASH_FETCH_PLAYLIST, vars, headers))
                }
                collected.addAll(items)
                offset += rawCount
                if (rawCount == 0 || offset >= total) break
            }
            collected
        }

        gqlResult.getOrElse {
            if (playlistId == LIKED_ID) {
                fetchLikedTracksViaWebApi(headers)
            } else {
                fetchPlaylistTracksViaWebApi(playlistId, headers)
            }
        }
    }

    private fun fetchRemainingEmbedTracks(
        playlistId: String,
        token: String,
        startOffset: Int
    ): List<SpotifyTrackItem> {
        val out = mutableListOf<SpotifyTrackItem>()
        var offset = startOffset
        while (true) {
            val variables = """{"uri":"spotify:playlist:$playlistId","offset":$offset,"limit":100,"enableWatchFeedEntrypoint":false}"""
            val extensions = """{"persistedQuery":{"version":1,"sha256Hash":"$HASH_EMBED_PLAYLIST"}}"""
            val url = PATHFINDER_V1.toHttpUrl().newBuilder()
                .addQueryParameter("operationName", "fetchPlaylist")
                .addQueryParameter("variables", variables)
                .addQueryParameter("extensions", extensions)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer $token")
                .header("app-platform", "WebPlayer")
                .header("Accept", "application/json")
                .build()
            val body = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string().orEmpty()
            } ?: break
            val root = json.parseToJsonElement(body).jsonObject
            val (items, total, rawCount) = parsePathfinderTrackPage(root)
            out.addAll(items)
            offset += rawCount
            if (rawCount == 0 || offset >= total) break
        }
        return out
    }

    private fun fetchUserPlaylistsViaWebApi(headers: Map<String, String>): List<SpotifyPlaylistSummary> {
        val out = mutableListOf<SpotifyPlaylistSummary>()
        var nextUrl: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        while (!nextUrl.isNullOrBlank()) {
            val req = Request.Builder()
                .url(nextUrl)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            val root = okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw SpotifySessionExpiredException()
                if (!resp.isSuccessful) throw IllegalStateException("Spotify playlists request failed (HTTP ${resp.code})")
                json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            }
            val items = root.arr("items").orEmpty()
            for (elem in items) {
                val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
                val id = obj.str("id")?.ifBlank { null } ?: continue
                val name = obj.str("name")?.ifBlank { null } ?: continue
                val owner = obj.obj("owner")?.str("display_name")
                val image = obj.arr("images")?.firstOrNull()?.let { runCatching { it.jsonObject.str("url") }.getOrNull() }
                val total = obj.obj("tracks")?.int("total")
                out.add(SpotifyPlaylistSummary(id = id, name = name, owner = owner, imageUrl = image, trackCount = total))
            }
            nextUrl = root.str("next")
        }
        return out
    }

    private fun fetchPlaylistTracksViaWebApi(
        playlistId: String,
        headers: Map<String, String>
    ): List<SpotifyTrackItem> {
        val out = mutableListOf<SpotifyTrackItem>()
        var nextUrl: String? = "https://api.spotify.com/v1/playlists/$playlistId/tracks?limit=100"
        while (!nextUrl.isNullOrBlank()) {
            val req = Request.Builder()
                .url(nextUrl)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            val root = okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw SpotifySessionExpiredException()
                if (!resp.isSuccessful) throw IllegalStateException("Spotify tracks request failed (HTTP ${resp.code})")
                json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            }
            parseWebApiTrackItems(root.arr("items").orEmpty(), out)
            nextUrl = root.str("next")
        }
        return out
    }

    private fun fetchLikedTracksViaWebApi(headers: Map<String, String>): List<SpotifyTrackItem> {
        val out = mutableListOf<SpotifyTrackItem>()
        var nextUrl: String? = "https://api.spotify.com/v1/me/tracks?limit=50"
        while (!nextUrl.isNullOrBlank()) {
            val req = Request.Builder()
                .url(nextUrl)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            val root = okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw SpotifySessionExpiredException()
                if (!resp.isSuccessful) throw IllegalStateException("Spotify liked songs request failed (HTTP ${resp.code})")
                json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            }
            parseWebApiTrackItems(root.arr("items").orEmpty(), out)
            nextUrl = root.str("next")
        }
        return out
    }

    private fun parseWebApiTrackItems(
        items: List<kotlinx.serialization.json.JsonElement>,
        out: MutableList<SpotifyTrackItem>
    ) {
        for (elem in items) {
            val trackObj = runCatching { elem.jsonObject.obj("track") }.getOrNull() ?: continue
            val title = trackObj.str("name")?.ifBlank { null } ?: continue
            val artist = trackObj.arr("artists")?.mapNotNull {
                runCatching { it.jsonObject.str("name") }.getOrNull()
            }?.joinToString(", ").orEmpty()
            val album = trackObj.obj("album")
            val image = album?.arr("images")?.firstOrNull()?.let { runCatching { it.jsonObject.str("url") }.getOrNull() }
            out.add(
                SpotifyTrackItem(
                    id = trackObj.str("id").orEmpty(),
                    title = title,
                    artist = artist,
                    album = album?.str("name"),
                    durationMs = trackObj.int("duration_ms") ?: 0,
                    imageUrl = image
                )
            )
        }
    }

    private fun authHeaders(bearer: String, clientToken: String?): Map<String, String> = buildMap {
        put("Authorization", "Bearer $bearer")
        put("Accept", "application/json")
        put("app-platform", "WebPlayer")
        put("Origin", "https://open.spotify.com")
        put("Referer", "https://open.spotify.com/")
        put("User-Agent", USER_AGENT)
        if (!clientToken.isNullOrBlank()) put("Client-Token", clientToken)
    }

    private fun postPathfinder(
        operation: String,
        hash: String,
        variables: JsonObject,
        headers: Map<String, String>
    ): JsonObject {
        val body = buildJsonObject {
            put("variables", variables)
            put("operationName", operation)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }
        val req = Request.Builder()
            .url(PATHFINDER_V2)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        val text = okHttpClient.newCall(req).execute().use { resp ->
            val payload = resp.body?.string().orEmpty()
            if (resp.code == 401) throw SpotifySessionExpiredException()
            if (!resp.isSuccessful) throw IllegalStateException("Spotify $operation failed (HTTP ${resp.code})")
            payload
        }
        val root = json.parseToJsonElement(text).jsonObject
        val error = root.arr("errors")?.firstOrNull()?.let { runCatching { it.jsonObject.str("message") }.getOrNull() }
        if (!error.isNullOrBlank()) throw IllegalStateException(error)
        return root
    }

    private fun parsePathfinderPlaylistPage(root: JsonObject): Triple<List<SpotifyPlaylistSummary>, Int, Int> {
        val library = root.obj("data")?.obj("me")?.obj("libraryV3")
            ?: throw IllegalStateException("Spotify library response was empty")
        val rawItems = library.arr("items").orEmpty()
        val items = rawItems.mapNotNull { element ->
            val wrapper = runCatching { element.jsonObject.obj("item") }.getOrNull() ?: return@mapNotNull null
            val typeName = wrapper.str("__typename").orEmpty()
            if (!typeName.contains("Playlist", ignoreCase = true)) return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            if (data.str("__typename") != "Playlist") return@mapNotNull null
            val uri = wrapper.str("_uri") ?: return@mapNotNull null
            val name = data.str("name")?.ifBlank { null } ?: return@mapNotNull null
            SpotifyPlaylistSummary(
                id = uri.substringAfterLast(":"),
                name = name,
                owner = data.obj("ownerV2")?.obj("data")?.str("name"),
                imageUrl = largestImageSource(data.obj("images"))
            )
        }
        return Triple(items, library.int("totalCount") ?: rawItems.size, rawItems.size)
    }

    private fun parsePathfinderTrackPage(root: JsonObject): Triple<List<SpotifyTrackItem>, Int, Int> {
        val content = root.obj("data")?.obj("playlistV2")?.obj("content")
            ?: throw IllegalStateException("Spotify playlist response was empty")
        val rawItems = content.arr("items").orEmpty()
        val items = rawItems.mapNotNull { element ->
            val data = runCatching { element.jsonObject.obj("itemV2")?.obj("data") }.getOrNull()
                ?: return@mapNotNull null
            val title = data.str("name")?.ifBlank { null } ?: return@mapNotNull null
            val uri = data.str("uri") ?: data.str("_uri") ?: return@mapNotNull null
            val artist = data.obj("artists")?.arr("items").orEmpty().mapNotNull { artistEl ->
                runCatching { artistEl.jsonObject.obj("profile")?.str("name") }.getOrNull()?.takeIf { it.isNotBlank() }
            }.joinToString(", ")
            val album = data.obj("albumOfTrack")
            SpotifyTrackItem(
                id = uri.substringAfterLast(":"),
                title = title,
                artist = artist,
                album = album?.str("name"),
                durationMs = data.obj("duration")?.int("totalMilliseconds") ?: 0,
                imageUrl = album?.obj("coverArt")?.arr("sources")?.lastOrNull()
                    ?.let { runCatching { it.jsonObject.str("url") }.getOrNull() }
            )
        }
        return Triple(items, content.int("totalCount") ?: rawItems.size, rawItems.size)
    }

    private fun parsePathfinderLikedPage(root: JsonObject): Triple<List<SpotifyTrackItem>, Int, Int> {
        val tracks = root.obj("data")?.obj("me")?.obj("library")?.obj("tracks")
            ?: throw IllegalStateException("Spotify liked songs response was empty")
        val rawItems = tracks.arr("items").orEmpty()
        val items = rawItems.mapNotNull { element ->
            val wrapper = runCatching { element.jsonObject.obj("track") }.getOrNull() ?: return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            val title = data.str("name")?.ifBlank { null } ?: return@mapNotNull null
            val uri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
            val album = data.obj("albumOfTrack")
            val artist = data.obj("artists")?.arr("items").orEmpty().mapNotNull { artistEl ->
                runCatching { artistEl.jsonObject.obj("profile")?.str("name") }.getOrNull()?.takeIf { it.isNotBlank() }
            }.joinToString(", ")
            SpotifyTrackItem(
                id = uri.substringAfterLast(":"),
                title = title,
                artist = artist,
                album = album?.str("name"),
                durationMs = (data.obj("trackDuration") ?: data.obj("duration"))?.int("totalMilliseconds") ?: 0,
                imageUrl = album?.obj("coverArt")?.arr("sources")?.lastOrNull()
                    ?.let { runCatching { it.jsonObject.str("url") }.getOrNull() }
            )
        }
        return Triple(items, tracks.int("totalCount") ?: rawItems.size, rawItems.size)
    }

    private fun largestImageSource(images: JsonObject?): String? {
        return images?.arr("items")?.firstOrNull()
            ?.let { runCatching { it.jsonObject.arr("sources") }.getOrNull() }
            ?.mapNotNull { source ->
                val obj = runCatching { source.jsonObject }.getOrNull() ?: return@mapNotNull null
                val url = obj.str("url") ?: return@mapNotNull null
                url to (obj.int("width") ?: 0)
            }
            ?.maxByOrNull { it.second }
            ?.first
    }

    private fun JsonObject.obj(key: String): JsonObject? =
        this[key]?.takeIf { it !is JsonNull }?.let { runCatching { it.jsonObject }.getOrNull() }

    private fun JsonObject.arr(key: String): JsonArray? =
        this[key]?.takeIf { it !is JsonNull }?.let { runCatching { it.jsonArray }.getOrNull() }

    private fun JsonObject.str(key: String): String? =
        this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull

    companion object {
        const val LIKED_ID = "liked"
        private const val LIKED_COVER = "https://misc.scdn.co/liked-songs/liked-songs-640.png"
        private const val EMBED_TRACK_LIMIT = 100
        private const val PATHFINDER_V1 = "https://api-partner.spotify.com/pathfinder/v1/query"
        private const val PATHFINDER_V2 = "https://api-partner.spotify.com/pathfinder/v2/query"
        private const val HASH_LIBRARY_V3 = "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3"
        private const val HASH_FETCH_PLAYLIST = "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763"
        private const val HASH_LIKED_TRACKS = "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
        private const val HASH_EMBED_PLAYLIST = "19ff1327c29e99c208c86d7a9d8f1929cfdf3d3202a0ff4253c821f1901aa94d"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val PLAYLIST_ID_REGEX = Regex("""^[A-Za-z0-9]{22}$""")
        private val NEXT_DATA_REGEX =
            Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    }
}

class SpotifySessionExpiredException :
    IllegalStateException("Spotify session expired. Please reconnect your Spotify account.")
