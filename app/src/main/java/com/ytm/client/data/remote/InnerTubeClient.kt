package com.ytm.client.data.remote

import com.ytm.client.data.auth.AuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class InnerTubeClient(
    private val okHttpClient: OkHttpClient,
    private val authManager: AuthManager
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    enum class PlayerClientProfile(
        val clientName: String,
        val clientVersion: String,
        val clientIdHeader: String,
        val userAgent: String,
        val androidSdkVersion: Int? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null
    ) {
        ANDROID_VR(
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            clientIdHeader = "28",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 14; en_US; Quest 3; Build/UP1A.231005.007.A1; Cronet/132.0.6808.3)",
            androidSdkVersion = 34,
            osName = "Android",
            osVersion = "14",
            deviceMake = "Oculus",
            deviceModel = "Quest 3"
        ),
        IOS(
            clientName = "IOS",
            clientVersion = "19.45.4",
            clientIdHeader = "5",
            userAgent = "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.1.0.22B83",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2"
        ),
        ANDROID_TESTSUITE(
            clientName = "ANDROID_TESTSUITE",
            clientVersion = "1.9",
            clientIdHeader = "30",
            userAgent = "com.google.android.youtube/1.9 (Linux; U; Android 14; en_US)",
            androidSdkVersion = 34,
            osName = "Android",
            osVersion = "14"
        )
    }

    /**
     * Searches YouTube Music using the WEB_REMIX InnerTube endpoint.
     * Defaults to the Songs filter param so search results return playable audio tracks.
     */
    suspend fun search(
        query: String,
        params: String? = SONGS_SEARCH_PARAMS
    ): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebRemixContext())
            put("query", query)
            if (!params.isNullOrBlank()) {
                put("params", params)
            }
        }
        postJson(
            url = "$YTM_BASE_URL/search?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Calls the YouTube Music `/browse` endpoint (used for Library, Liked Songs, Playlists, Albums).
     */
    suspend fun browse(
        browseId: String,
        params: String? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebRemixContext())
            put("browseId", browseId)
            if (!params.isNullOrBlank()) {
                put("params", params)
            }
        }
        postJson(
            url = "$YTM_BASE_URL/browse?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Fetches the authenticated user's account profile info (`/account/account_menu`).
     */
    suspend fun accountMenu(): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebRemixContext())
        }
        postJson(
            url = "$YTM_BASE_URL/account/account_menu?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Likes or removes like on a track in the user's YouTube Music account.
     */
    suspend fun setTrackLikeRemote(
        videoId: String,
        isLiked: Boolean
    ): JsonObject = withContext(Dispatchers.IO) {
        val endpoint = if (isLiked) "like/like" else "like/removelike"
        val payload = buildJsonObject {
            put("context", buildWebRemixContext())
            putJsonObject("target") {
                put("videoId", videoId)
            }
        }
        postJson(
            url = "$YTM_BASE_URL/$endpoint?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Calls the InnerTube `/player` endpoint for a given videoId and client profile to extract adaptive audio streams.
     */
    suspend fun player(
        videoId: String,
        profile: PlayerClientProfile,
        includeAuth: Boolean = false
    ): JsonObject = withContext(Dispatchers.IO) {
        val visitorData = authManager.currentVisitorData
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
                    profile.osName?.let { put("osName", it) }
                    profile.osVersion?.let { put("osVersion", it) }
                    profile.deviceMake?.let { put("deviceMake", it) }
                    profile.deviceModel?.let { put("deviceModel", it) }
                    visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        postJson(
            url = "$YT_BASE_URL/player?prettyPrint=false",
            body = payload,
            userAgent = profile.userAgent,
            clientNameId = profile.clientIdHeader,
            clientVersion = profile.clientVersion,
            includeAuth = includeAuth
        )
    }

    private fun buildWebRemixContext(): JsonObject {
        val visitorData = authManager.currentVisitorData
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", "en")
                put("gl", "US")
                visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
            }
        }
    }

    private fun postJson(
        url: String,
        body: JsonObject,
        userAgent: String,
        clientNameId: String,
        clientVersion: String,
        includeAuth: Boolean
    ): JsonObject {
        val requestBody = json.encodeToString(JsonObject.serializer(), body)
            .toRequestBody(JSON_MEDIA_TYPE)

        val requestBuilder = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-YouTube-Client-Name", clientNameId)
            .header("X-YouTube-Client-Version", clientVersion)
            .header("Origin", AuthManager.YTM_ORIGIN)

        if (includeAuth) {
            authManager.buildAuthHeaders().forEach { (key, value) ->
                requestBuilder.header(key, value)
            }
        } else {
            authManager.currentVisitorData?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("X-Goog-Visitor-Id", it)
            }
        }

        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string()
                ?: throw IOException("Empty response from InnerTube ($url)")
            if (!response.isSuccessful) {
                throw IOException("InnerTube HTTP ${response.code}: ${rawBody.take(250)}")
            }
            val parsed = json.parseToJsonElement(rawBody) as? JsonObject
                ?: throw IOException("Unexpected JSON root from InnerTube")

            // Opportunistically capture visitorData from responseContext if present
            InnerTubeParser.extractVisitorData(parsed)?.let { visitor ->
                authManager.updateVisitorData(visitor)
            }
            return parsed
        }
    }

    companion object {
        private const val YTM_BASE_URL = "https://music.youtube.com/youtubei/v1"
        private const val YT_BASE_URL = "https://www.youtube.com/youtubei/v1"
        private const val WEB_REMIX_VERSION = "1.20241113.01.00"
        private const val WEB_REMIX_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        // InnerTube protobuf filter param for "Songs" in YouTube Music search
        const val SONGS_SEARCH_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"

        // Standard YouTube Music Library browse IDs
        const val BROWSE_LIKED_SONGS = "FEmusic_liked_videos"
        const val BROWSE_LIKED_PLAYLISTS = "FEmusic_liked_playlists"
        const val BROWSE_LIKED_ALBUMS = "FEmusic_liked_albums"
    }
}
