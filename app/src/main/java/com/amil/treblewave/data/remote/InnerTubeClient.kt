package com.amil.treblewave.data.remote

import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.auth.AuthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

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
        val deviceModel: String? = null,
        val loginSupported: Boolean = false,
        val embedUrl: String? = null,
        val useYtmBaseUrl: Boolean = false
    ) {
        VISIONOS_1_02(
            clientName = "VISIONOS",
            clientVersion = "1.02",
            clientIdHeader = "101",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            osName = "visionOS",
            osVersion = "26.5.23O471",
            deviceMake = "Apple",
            deviceModel = "RealityDevice17,1",
            loginSupported = false
        ),
        VISIONOS_1_03(
            clientName = "VISIONOS",
            clientVersion = "1.03",
            clientIdHeader = "101",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            osName = "visionOS",
            osVersion = "26.5.23O471",
            deviceMake = "Apple",
            deviceModel = "RealityDevice17,1",
            loginSupported = false
        ),
        VISIONOS_1_01(
            clientName = "VISIONOS",
            clientVersion = "1.01",
            clientIdHeader = "101",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            osName = "visionOS",
            osVersion = "26.5.23O471",
            deviceMake = "Apple",
            deviceModel = "RealityDevice17,1",
            loginSupported = false
        ),
        ANDROID_VR(
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            clientIdHeader = "28",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            androidSdkVersion = 32,
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            loginSupported = false
        ),
        ANDROID_20_10(
            clientName = "ANDROID",
            clientVersion = "20.10.38",
            clientIdHeader = "3",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            androidSdkVersion = 34,
            osName = "Android",
            osVersion = "14",
            loginSupported = false
        ),
        IOS_20_10(
            clientName = "IOS",
            clientVersion = "20.10.4",
            clientIdHeader = "5",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            loginSupported = false
        ),
        TVHTML5_SIMPLY_EMBEDDED(
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientVersion = "2.0",
            clientIdHeader = "85",
            userAgent = "Mozilla/5.0 (PlayStation; PlayStation 4/12.02) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15",
            loginSupported = true,
            embedUrl = "https://www.youtube.com"
        ),
        WEB_CREATOR(
            clientName = "WEB_CREATOR",
            clientVersion = "1.20260707.01.00",
            clientIdHeader = "62",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            loginSupported = true
        ),
        WEB_REMIX_AUTH(
            clientName = "WEB_REMIX",
            clientVersion = "1.20260707.12.00",
            clientIdHeader = "67",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
            loginSupported = true,
            useYtmBaseUrl = true
        ),
        ANDROID_MUSIC_AUTH(
            clientName = "ANDROID_MUSIC",
            clientVersion = "7.29.52",
            clientIdHeader = "21",
            userAgent = "com.google.android.apps.youtube.music/7.29.52 (Linux; U; Android 14) gzip",
            androidSdkVersion = 34,
            osName = "Android",
            osVersion = "14",
            loginSupported = true,
            useYtmBaseUrl = true
        )
    }

    @Volatile
    private var guestPlayerVisitorData: String? = null

    @Volatile
    private var lastVisitorRefreshEpochMs: Long = 0L

    private val visitorRefreshMutex = Mutex()
    private val sessionSyncMutex = Mutex()

    /**
     * Executes an OkHttp [Call] asynchronously and cancels it immediately if the calling coroutine
     * is cancelled (e.g. when typing a new search query, switching filters, or hitting a timeout),
     * preventing orphaned requests from saturating the per-host connection pool.
     */
    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            runCatching { cancel() }
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    /**
     * Ensures a valid decoded `visitorData` token is available for unauthenticated `/player` and
     * InnerTube calls, serialized through [visitorRefreshMutex] with a brief cooldown so parallel
     * calls never stampede `sw.js_data` and trigger HTTP 429 rate-limits.
     */
    suspend fun ensureVisitorData(forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            guestPlayerVisitorData?.takeIf { it.isNotBlank() }?.let { return@withContext it }
            authManager.currentVisitorData?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        }
        visitorRefreshMutex.withLock {
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                guestPlayerVisitorData?.takeIf { it.isNotBlank() }?.let { return@withLock it }
                authManager.currentVisitorData?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            } else if (!guestPlayerVisitorData.isNullOrBlank() && (now - lastVisitorRefreshEpochMs) < 5_000L) {
                // Another concurrent request already rotated visitorData seconds ago — reuse it cleanly
                return@withLock guestPlayerVisitorData
            }

            val endpoints = listOf(
                "https://www.youtube.com/sw.js_data",
                "https://music.youtube.com/sw.js_data"
            )
            for (endpoint in endpoints) {
                val resolved = runCatching {
                    val request = Request.Builder()
                        .url(endpoint)
                        .get()
                        .header("User-Agent", WEB_REMIX_USER_AGENT)
                        .build()
                    okHttpClient.newCall(request).awaitResponse().use { response ->
                        val body = response.body?.string().orEmpty()
                        val rawMatch = VISITOR_DATA_REGEX.find(body)?.value ?: return@use null
                        if (rawMatch.contains("%")) {
                            URLDecoder.decode(rawMatch, "UTF-8")
                        } else {
                            rawMatch
                        }
                    }
                }.getOrNull()
                if (!resolved.isNullOrBlank()) {
                    guestPlayerVisitorData = resolved
                    lastVisitorRefreshEpochMs = System.currentTimeMillis()
                    if (!authManager.isSignedIn) {
                        authManager.updateVisitorData(resolved)
                    }
                    return@withLock resolved
                }
            }
            if (forceRefresh) {
                guestPlayerVisitorData = null
                lastVisitorRefreshEpochMs = System.currentTimeMillis()
            }
            authManager.currentVisitorData
        }
    }

    @Volatile
    private var lastSessionSyncSapisid: String? = null

    @Volatile
    private var lastSessionSyncEpochMs: Long = 0L

    /**
     * Synchronizes the authenticated user's `VISITOR_DATA`, `DELEGATED_SESSION_ID` (`X-Goog-PageId` /
     * `onBehalfOfUser`), and `SESSION_INDEX` (`X-Goog-AuthUser`) from `https://music.youtube.com/`
     * so Liked Songs (`LM` / `FEmusic_liked_videos`), Saved Albums, and personalized Home feeds
     * target the active YouTube Music profile/channel.
     *
     * Skips redundant full-HTML downloads when session metadata was already synced recently or
     * persisted across launches unless [forceRefresh] is `true`.
     */
    suspend fun syncAuthenticatedSessionConfig(forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        val state = authManager.authState.value as? AuthState.SignedIn ?: return@withContext
        val now = System.currentTimeMillis()
        val hasPersistedConfig = !state.visitorData.isNullOrBlank()
        val recentlySynced = lastSessionSyncSapisid == state.sapisid &&
            (now - lastSessionSyncEpochMs) < 30L * 60L * 1000L
        if (!forceRefresh && (recentlySynced || (hasPersistedConfig && lastSessionSyncEpochMs == 0L))) {
            if (lastSessionSyncEpochMs == 0L) {
                lastSessionSyncSapisid = state.sapisid
                lastSessionSyncEpochMs = now
            }
            return@withContext
        }
        sessionSyncMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            val lockedRecentlySynced = lastSessionSyncSapisid == state.sapisid &&
                (lockedNow - lastSessionSyncEpochMs) < 30L * 60L * 1000L
            if (!forceRefresh && (lockedRecentlySynced || (hasPersistedConfig && lastSessionSyncEpochMs == 0L))) {
                if (lastSessionSyncEpochMs == 0L) {
                    lastSessionSyncSapisid = state.sapisid
                    lastSessionSyncEpochMs = lockedNow
                }
                return@withLock
            }
            runCatching {
                val request = Request.Builder()
                    .url("https://music.youtube.com/")
                    .get()
                    .header("User-Agent", WEB_REMIX_USER_AGENT)
                    .header("Cookie", state.cookie)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                okHttpClient.newCall(request).awaitResponse().use { response ->
                    val html = response.body?.string().orEmpty()
                    if (html.isNotEmpty()) {
                        val delegatedId = DELEGATED_SESSION_ID_REGEX.find(html)?.groupValues?.getOrNull(1)
                        val sessionIndex = SESSION_INDEX_REGEX.find(html)?.groupValues?.getOrNull(1)
                        val visitorData = YTCFG_VISITOR_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)
                        authManager.updateSessionMetadata(
                            delegatedSessionId = delegatedId,
                            sessionIndex = sessionIndex,
                            visitorData = visitorData
                        )
                        lastSessionSyncSapisid = state.sapisid
                        lastSessionSyncEpochMs = System.currentTimeMillis()
                    }
                }
            }
        }
    }

    /**
     * Searches YouTube Music using the WEB_REMIX InnerTube endpoint.
     * Defaults to [includeAuth] = `false` so public catalog searches return official `MUSIC_VIDEO_TYPE_ATV`
     * audio tracks cleanly without non-Premium account video overrides.
     */
    suspend fun search(
        query: String,
        params: String? = null,
        includeAuth: Boolean = false
    ): JsonObject = withContext(Dispatchers.IO) {
        executeWebRemixRequest(
            url = "$YTM_BASE_URL/search?prettyPrint=false",
            includeAuth = includeAuth
        ) { visitorData ->
            buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = includeAuth, visitorDataOverride = visitorData))
                put("query", query)
                if (!params.isNullOrBlank()) {
                    put("params", params)
                }
            }
        }
    }

    /**
     * Fetches the next continuation page of a `/search` query (`ctoken` / `continuation`)
     * so filtered Search tabs (Songs, Albums, Artists, Playlists, Videos, Podcasts) load 60+ items.
     */
    suspend fun searchContinuation(
        continuation: String,
        includeAuth: Boolean = false
    ): JsonObject = withContext(Dispatchers.IO) {
        executeWebRemixRequest(
            url = "$YTM_BASE_URL/search?prettyPrint=false",
            includeAuth = includeAuth
        ) { visitorData ->
            buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = includeAuth, visitorDataOverride = visitorData))
                put("continuation", continuation)
            }
        }
    }

    /**
     * Fetches live search autocomplete suggestions from `/youtubei/v1/music/get_search_suggestions`.
     */
    suspend fun getSearchSuggestions(
        input: String,
        includeAuth: Boolean = false
    ): JsonObject = withContext(Dispatchers.IO) {
        executeWebRemixRequest(
            url = "$YTM_BASE_URL/music/get_search_suggestions?prettyPrint=false",
            includeAuth = includeAuth
        ) { visitorData ->
            buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = includeAuth, visitorDataOverride = visitorData))
                put("input", input)
            }
        }
    }

    /**
     * Calls the YouTube Music `/browse` endpoint.
     * Keep [includeAuth] = `true` for personalized/private endpoints (`Home`, `Library`, user `Playlists`),
     * and pass `false` for public catalog endpoints (`Album` `MPREb_...`, `Artist` `UC...`) so official
     * audio metadata is not overridden by non-Premium account preferences.
     */
    suspend fun browse(
        browseId: String,
        params: String? = null,
        includeAuth: Boolean = true
    ): JsonObject = withContext(Dispatchers.IO) {
        executeWebRemixRequest(
            url = "$YTM_BASE_URL/browse?prettyPrint=false",
            includeAuth = includeAuth
        ) { visitorData ->
            buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = includeAuth, visitorDataOverride = visitorData))
                put("browseId", browseId)
                if (!params.isNullOrBlank()) {
                    put("params", params)
                }
            }
        }
    }

    /**
     * Calls the YouTube Music `/next` endpoint with `isAudioOnly = true` to inspect
     * `playlistPanelVideoWrapperRenderer.counterpart` for a linked `MUSIC_VIDEO_TYPE_ATV` counterpart videoId.
     */
    suspend fun next(
        videoId: String,
        playlistId: String? = null,
        includeAuth: Boolean = false
    ): JsonObject = withContext(Dispatchers.IO) {
        executeWebRemixRequest(
            url = "$YTM_BASE_URL/next?prettyPrint=false",
            includeAuth = includeAuth
        ) { visitorData ->
            buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = includeAuth, visitorDataOverride = visitorData))
                put("videoId", videoId)
                if (!playlistId.isNullOrBlank()) {
                    put("playlistId", playlistId)
                }
                put("isAudioOnly", true)
                put("enablePersistentPlaylistPanel", true)
            }
        }
    }

    /**
     * Fetches the next continuation page from `/browse` (used to load all personalized shelves on `FEmusic_home`
     * or additional tracks in playlists / Liked Songs).
     */
    suspend fun browseContinuation(
        continuation: String,
        includeAuth: Boolean = true
    ): JsonObject = withContext(Dispatchers.IO) {
        executeWebRemixRequest(
            url = "$YTM_BASE_URL/browse?prettyPrint=false",
            includeAuth = includeAuth
        ) { visitorData ->
            buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = includeAuth, visitorDataOverride = visitorData))
                put("continuation", continuation)
            }
        }
    }

    /**
     * Fetches the authenticated user's account profile info (`/account/account_menu`).
     */
    suspend fun accountMenu(): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebRemixContext(includeAuth = true))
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
     * Calls YouTube Music's mobile `ANDROID_MUSIC` `/next` endpoint to retrieve lyrics browse IDs
     * capable of returning official time-synced lyrics (`timedLyricsModel`).
     */
    suspend fun nextAndroidMusic(
        videoId: String
    ): JsonObject = withContext(Dispatchers.IO) {
        val visitorData = ensureVisitorData()
        val payload = buildJsonObject {
            put("context", buildAndroidMusicContext(visitorData))
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
        }
        postJson(
            url = "$YTM_BASE_URL/next?prettyPrint=false",
            body = payload,
            userAgent = ANDROID_MUSIC_USER_AGENT,
            clientNameId = "21",
            clientVersion = ANDROID_MUSIC_VERSION,
            includeAuth = false,
            visitorDataOverride = visitorData
        )
    }

    /**
     * Calls YouTube Music's mobile `ANDROID_MUSIC` `/browse` endpoint (used for `MPLYt_...`
     * timed lyrics so YouTube Music lyrics are synced line-by-line just like the official app).
     */
    suspend fun browseAndroidMusic(
        browseId: String
    ): JsonObject = withContext(Dispatchers.IO) {
        val visitorData = ensureVisitorData()
        val payload = buildJsonObject {
            put("context", buildAndroidMusicContext(visitorData))
            put("browseId", browseId)
        }
        postJson(
            url = "$YTM_BASE_URL/browse?prettyPrint=false",
            body = payload,
            userAgent = ANDROID_MUSIC_USER_AGENT,
            clientNameId = "21",
            clientVersion = ANDROID_MUSIC_VERSION,
            includeAuth = false,
            visitorDataOverride = visitorData
        )
    }

    private fun buildAndroidMusicContext(visitorData: String?): JsonObject {
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", "ANDROID_MUSIC")
                put("clientVersion", ANDROID_MUSIC_VERSION)
                put("androidSdkVersion", 34)
                put("osName", "Android")
                put("osVersion", "14")
                put("hl", "en")
                put("gl", "US")
                visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
            }
        }
    }

    private fun buildYoutubeWebContext(includeAuth: Boolean = true): JsonObject {
        val visitorData = if (includeAuth) authManager.currentVisitorData else guestPlayerVisitorData
        val delegatedSessionId = if (includeAuth) authManager.currentDelegatedSessionId else null
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", "WEB")
                put("clientVersion", YT_WEB_VERSION)
                put("hl", "en")
                put("gl", "US")
                visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
            }
            if (!delegatedSessionId.isNullOrBlank()) {
                putJsonObject("user") {
                    put("onBehalfOfUser", delegatedSessionId)
                }
            }
        }
    }

    /**
     * Likes or removes like on a track in the user's YouTube Music account, with automatic
     * authenticated session config sync, optional server `removeLikeParams`, response error
     * verification, and multi-endpoint fallback (`YTM like/removelike` -> `YT WEB like/removelike`
     * -> `YTM like/indifferent`) when un-liking.
     */
    suspend fun setTrackLikeRemote(
        videoId: String,
        isLiked: Boolean,
        removeLikeParams: String? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()

        suspend fun executeYtm(
            endpoint: String,
            params: String? = null,
            asRemoveLikeParamsKey: Boolean = false
        ): JsonObject {
            val visitor = authManager.currentVisitorData
            val url = "$YTM_BASE_URL/$endpoint?prettyPrint=false"
            val payload = buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = true, visitorDataOverride = visitor))
                putJsonObject("target") {
                    put("videoId", cleanId)
                }
                params?.takeIf { it.isNotBlank() }?.let {
                    put(if (asRemoveLikeParamsKey) "removeLikeParams" else "params", it)
                }
            }
            val resp = postJson(
                url = url,
                body = payload,
                userAgent = WEB_REMIX_USER_AGENT,
                clientNameId = "67",
                clientVersion = WEB_REMIX_VERSION,
                includeAuth = true,
                visitorDataOverride = visitor
            )
            if (resp["error"] != null) {
                throw IOException("InnerTube $endpoint rejected: ${resp["error"]}")
            }
            return resp
        }

        suspend fun executeYtWeb(
            endpoint: String,
            params: String? = null
        ): JsonObject {
            val visitor = authManager.currentVisitorData
            val url = "$YT_BASE_URL/$endpoint?prettyPrint=false"
            val payload = buildJsonObject {
                put("context", buildYoutubeWebContext(includeAuth = true))
                putJsonObject("target") {
                    put("videoId", cleanId)
                }
                params?.takeIf { it.isNotBlank() }?.let { put("params", it) }
            }
            val resp = postJson(
                url = url,
                body = payload,
                userAgent = WEB_REMIX_USER_AGENT,
                clientNameId = "1",
                clientVersion = YT_WEB_VERSION,
                includeAuth = true,
                visitorDataOverride = visitor
            )
            if (resp["error"] != null) {
                throw IOException("YouTube WEB $endpoint rejected: ${resp["error"]}")
            }
            return resp
        }

        fun hasServerConfirmation(resp: JsonObject): Boolean {
            val actions = resp["actions"] as? JsonArray
            return actions != null && actions.isNotEmpty()
        }

        if (isLiked) {
            try {
                return@withContext executeYtm("like/like", null)
            } catch (_: IOException) {
                syncAuthenticatedSessionConfig(forceRefresh = true)
                return@withContext executeYtm("like/like", null)
            }
        }

        // Removing like:
        // 1. Fire clean YTM like/removelike immediately (exact WEB_REMIX payload used by music.youtube.com)
        // 2. If server returned no confirmation actions or failed, refresh session config and retry
        // 3. Also submit server removeLikeParams (when provided) and YT WEB like/removelike fallback
        var lastError: Throwable? = null
        var confirmedResp: JsonObject? = null
        var anyResp: JsonObject? = null

        val ytmClean = runCatching { executeYtm("like/removelike", null) }
        if (ytmClean.isSuccess) {
            val resp = ytmClean.getOrThrow()
            anyResp = resp
            if (hasServerConfirmation(resp)) confirmedResp = resp
        } else {
            lastError = ytmClean.exceptionOrNull()
        }

        if (confirmedResp == null) {
            runCatching { syncAuthenticatedSessionConfig(forceRefresh = true) }
            val ytmRetry = runCatching { executeYtm("like/removelike", null) }
            if (ytmRetry.isSuccess) {
                val resp = ytmRetry.getOrThrow()
                if (anyResp == null) anyResp = resp
                if (hasServerConfirmation(resp)) confirmedResp = resp
            } else {
                lastError = ytmRetry.exceptionOrNull()
            }
        }

        if (!removeLikeParams.isNullOrBlank()) {
            val ytmWithParams = runCatching { executeYtm("like/removelike", removeLikeParams, asRemoveLikeParamsKey = false) }
            if (ytmWithParams.isSuccess) {
                val resp = ytmWithParams.getOrThrow()
                if (anyResp == null) anyResp = resp
                if (hasServerConfirmation(resp)) confirmedResp = resp
            }
            if (confirmedResp == null) {
                val ytmWithKey = runCatching { executeYtm("like/removelike", removeLikeParams, asRemoveLikeParamsKey = true) }
                if (ytmWithKey.isSuccess) {
                    val resp = ytmWithKey.getOrThrow()
                    if (anyResp == null) anyResp = resp
                    if (hasServerConfirmation(resp)) confirmedResp = resp
                }
            }
        }

        if (confirmedResp == null) {
            val ytWebClean = runCatching { executeYtWeb("like/removelike", removeLikeParams) }
            if (ytWebClean.isSuccess) {
                val resp = ytWebClean.getOrThrow()
                if (anyResp == null) anyResp = resp
                if (hasServerConfirmation(resp)) confirmedResp = resp
            } else {
                lastError = ytWebClean.exceptionOrNull()
            }
        }

        if (confirmedResp != null) return@withContext confirmedResp
        if (anyResp != null) return@withContext anyResp

        val indifferentAttempt = runCatching { executeYtm("like/indifferent", null) }
        if (indifferentAttempt.isSuccess) return@withContext indifferentAttempt.getOrThrow()
        lastError = indifferentAttempt.exceptionOrNull()

        throw (lastError ?: IOException("Failed to remove like on YouTube Music for $cleanId"))
    }

    /**
     * Saves or removes a playlist/album from the user's YouTube Music library.
     */
    suspend fun setPlaylistOrAlbumLikeRemote(
        playlistId: String,
        isSaved: Boolean,
        params: String? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL").trim()
        val endpoint = if (isSaved) "like/like" else "like/removelike"

        suspend fun runYtm(p: String?): JsonObject {
            val payload = buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = true))
                putJsonObject("target") {
                    put("playlistId", cleanId)
                }
                p?.takeIf { it.isNotBlank() }?.let { put("params", it) }
            }
            val resp = postJson(
                url = "$YTM_BASE_URL/$endpoint?prettyPrint=false",
                body = payload,
                userAgent = WEB_REMIX_USER_AGENT,
                clientNameId = "67",
                clientVersion = WEB_REMIX_VERSION,
                includeAuth = true
            )
            if (resp["error"] != null) {
                throw IOException("InnerTube album $endpoint rejected: ${resp["error"]}")
            }
            return resp
        }

        val first = runCatching { runYtm(params) }
        if (first.isSuccess) return@withContext first.getOrThrow()

        syncAuthenticatedSessionConfig(forceRefresh = true)
        val retry = runCatching { runYtm(params) }
        if (retry.isSuccess) return@withContext retry.getOrThrow()

        if (!params.isNullOrBlank()) {
            val noParams = runCatching { runYtm(null) }
            if (noParams.isSuccess) return@withContext noParams.getOrThrow()
        }

        // Standard YouTube WEB fallback for playlist/album un-save
        val webPayload = buildJsonObject {
            put("context", buildYoutubeWebContext(includeAuth = true))
            putJsonObject("target") {
                put("playlistId", cleanId)
            }
            params?.takeIf { it.isNotBlank() }?.let { put("params", it) }
        }
        postJson(
            url = "$YT_BASE_URL/$endpoint?prettyPrint=false",
            body = webPayload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "1",
            clientVersion = YT_WEB_VERSION,
            includeAuth = true
        )
    }

    /**
     * Submits authenticated InnerTube `/feedback` tokens (e.g., `addToLibraryFeedbackToken` /
     * `removeFromLibraryFeedbackToken` for saving or removing albums in YouTube Music Library).
     */
    suspend fun sendFeedback(
        feedbackTokens: List<String>
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanTokens = feedbackTokens.map { it.trim() }.filter { it.isNotEmpty() }
        val payload = buildJsonObject {
            put("context", buildWebRemixContext(includeAuth = true))
            putJsonArray("feedbackTokens") {
                cleanTokens.forEach { add(it) }
            }
        }
        postJson(
            url = "$YTM_BASE_URL/feedback?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Subscribes or unsubscribes to an artist channel (`UC...`) in the user's YouTube Music account,
     * supporting exact server-provided `channelIds` and `params` plus standard YouTube WEB fallback.
     */
    suspend fun setArtistSubscriptionRemote(
        artistChannelId: String,
        subscribe: Boolean,
        params: String? = null,
        channelIdsOverride: List<String>? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanChannelId = artistChannelId.removePrefix("MPLA").trim()
        val effectiveIds = channelIdsOverride
            ?.map { it.removePrefix("MPLA").trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(cleanChannelId)
        val endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe"

        suspend fun runYtm(p: String?): JsonObject {
            val payload = buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = true))
                putJsonArray("channelIds") {
                    effectiveIds.forEach { add(it) }
                }
                p?.takeIf { it.isNotBlank() }?.let { put("params", it) }
            }
            val resp = postJson(
                url = "$YTM_BASE_URL/$endpoint?prettyPrint=false",
                body = payload,
                userAgent = WEB_REMIX_USER_AGENT,
                clientNameId = "67",
                clientVersion = WEB_REMIX_VERSION,
                includeAuth = true
            )
            if (resp["error"] != null) {
                throw IOException("InnerTube $endpoint rejected: ${resp["error"]}")
            }
            return resp
        }

        val first = runCatching { runYtm(params) }
        if (first.isSuccess) return@withContext first.getOrThrow()

        syncAuthenticatedSessionConfig(forceRefresh = true)
        val retry = runCatching { runYtm(params) }
        if (retry.isSuccess) return@withContext retry.getOrThrow()

        if (!params.isNullOrBlank()) {
            val noParams = runCatching { runYtm(null) }
            if (noParams.isSuccess) return@withContext noParams.getOrThrow()
        }

        // Standard YouTube WEB fallback (handles accounts where channel unsubscribe goes through www.youtube.com)
        val webPayload = buildJsonObject {
            put("context", buildYoutubeWebContext(includeAuth = true))
            putJsonArray("channelIds") {
                effectiveIds.forEach { add(it) }
            }
            params?.takeIf { it.isNotBlank() }?.let { put("params", it) }
        }
        postJson(
            url = "$YT_BASE_URL/$endpoint?prettyPrint=false",
            body = webPayload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "1",
            clientVersion = YT_WEB_VERSION,
            includeAuth = true
        )
    }

    /**
     * Creates a new playlist in the user's YouTube Music account and returns the created `playlistId` if successful.
     */
    suspend fun createPlaylistRemote(
        title: String,
        description: String = "",
        privacyStatus: String = "PRIVATE",
        videoIds: List<String> = emptyList()
    ): String? = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebRemixContext(includeAuth = true))
            put("title", title)
            put("description", description)
            put("privacyStatus", privacyStatus)
            if (videoIds.isNotEmpty()) {
                putJsonArray("videoIds") {
                    videoIds.forEach { add(it) }
                }
            }
        }
        val response = postJson(
            url = "$YTM_BASE_URL/playlist/create?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
        response["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    /**
     * Renames an existing user playlist and optionally updates its description on YouTube Music
     * (`ACTION_SET_PLAYLIST_NAME` + `ACTION_SET_PLAYLIST_DESCRIPTION`).
     */
    suspend fun renamePlaylistRemote(
        playlistId: String,
        newTitle: String,
        newDescription: String? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL")
        val payload = buildJsonObject {
            put("context", buildWebRemixContext(includeAuth = true))
            put("playlistId", cleanId)
            putJsonArray("actions") {
                addJsonObject {
                    put("action", "ACTION_SET_PLAYLIST_NAME")
                    put("playlistName", newTitle)
                }
                if (newDescription != null) {
                    addJsonObject {
                        put("action", "ACTION_SET_PLAYLIST_DESCRIPTION")
                        put("playlistDescription", newDescription)
                    }
                }
            }
        }
        postJson(
            url = "$YTM_BASE_URL/browse/edit_playlist?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Deletes an existing user playlist on YouTube Music (`/playlist/delete`).
     */
    suspend fun deletePlaylistRemote(
        playlistId: String
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL")
        val payload = buildJsonObject {
            put("context", buildWebRemixContext(includeAuth = true))
            put("playlistId", cleanId)
        }
        postJson(
            url = "$YTM_BASE_URL/playlist/delete?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Appends a track to a user playlist on YouTube Music (`ACTION_ADD_VIDEO`).
     */
    suspend fun addTrackToPlaylistRemote(
        playlistId: String,
        videoId: String
    ): JsonObject = addTracksToPlaylistRemote(playlistId, listOf(videoId))

    /**
     * Appends one or more tracks to a user playlist on YouTube Music in chunks of 50 (`ACTION_ADD_VIDEO`).
     */
    suspend fun addTracksToPlaylistRemote(
        playlistId: String,
        videoIds: List<String>
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL")
        val validIds = videoIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        var lastResponse = JsonObject(emptyMap())
        for (chunk in validIds.chunked(50)) {
            val payload = buildJsonObject {
                put("context", buildWebRemixContext(includeAuth = true))
                put("playlistId", cleanId)
                putJsonArray("actions") {
                    for (vid in chunk) {
                        addJsonObject {
                            put("action", "ACTION_ADD_VIDEO")
                            put("addedVideoId", vid)
                            put("dedupeOption", "DEDUPE_OPTION_SKIP")
                        }
                    }
                }
            }
            lastResponse = postJson(
                url = "$YTM_BASE_URL/browse/edit_playlist?prettyPrint=false",
                body = payload,
                userAgent = WEB_REMIX_USER_AGENT,
                clientNameId = "67",
                clientVersion = WEB_REMIX_VERSION,
                includeAuth = true
            )
        }
        lastResponse
    }

    /**
     * Removes a track from a user playlist on YouTube Music (`ACTION_REMOVE_VIDEO_BY_VIDEO_ID`
     * or `ACTION_REMOVE_VIDEO` when [setVideoId] is provided, e.g. for `LM`).
     */
    suspend fun removeTrackFromPlaylistRemote(
        playlistId: String,
        videoId: String,
        setVideoId: String? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL")
        val payload = buildJsonObject {
            put("context", buildWebRemixContext(includeAuth = true))
            put("playlistId", cleanId)
            putJsonArray("actions") {
                if (!setVideoId.isNullOrBlank()) {
                    addJsonObject {
                        put("action", "ACTION_REMOVE_VIDEO")
                        put("removedVideoId", videoId)
                        put("setVideoId", setVideoId)
                    }
                } else {
                    addJsonObject {
                        put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                        put("removedVideoId", videoId)
                    }
                }
            }
        }
        postJson(
            url = "$YTM_BASE_URL/browse/edit_playlist?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "67",
            clientVersion = WEB_REMIX_VERSION,
            includeAuth = true
        )
    }

    /**
     * Reports playback of [videoId] to YouTube Music's official `playbackTracking`
     * (`videostatsPlaybackUrl` + `videostatsWatchtimeUrl`) so played songs appear in
     * YouTube Music's synced Listening History (just like the official app & BitChord).
     */
    suspend fun reportPlaybackHistory(
        videoId: String,
        durationSeconds: Int? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!authManager.isSignedIn || videoId.isBlank()) return@withContext false
        runCatching {
            syncAuthenticatedSessionConfig()
            val playerResponse = player(
                videoId = videoId,
                profile = PlayerClientProfile.WEB_REMIX_AUTH,
                includeAuthOverride = true
            )
            val (playbackBaseUrl, watchtimeBaseUrl) = InnerTubeParser.extractPlaybackTrackingUrls(playerResponse)
            val targetPlaybackUrl = playbackBaseUrl?.takeIf { it.isNotBlank() } ?: return@runCatching false

            val cpnChars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
            val cpn = buildString(16) {
                val rnd = java.security.SecureRandom()
                repeat(16) { append(cpnChars[rnd.nextInt(cpnChars.length)]) }
            }
            val authHeaders = authManager.buildAuthHeaders(origin = AuthManager.YTM_ORIGIN)

            fun pingTrackingUrl(rawBase: String, extraQuery: String): Boolean {
                val normalized = rawBase
                    .replace("https://s.youtube.com/api/stats/", "https://music.youtube.com/api/stats/")
                    .let { if (it.startsWith("//")) "https:$it" else it }
                val sep = if (normalized.contains("?")) "&" else "?"
                val fullUrl = "$normalized${sep}ver=2&c=WEB_REMIX&cver=$WEB_REMIX_VERSION&cpn=$cpn&$extraQuery"
                val reqBuilder = Request.Builder()
                    .url(fullUrl)
                    .get()
                    .header("User-Agent", WEB_REMIX_USER_AGENT)
                    .header("Accept-Language", "en-US,en;q=0.9")
                authHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    return resp.isSuccessful || resp.code == 204
                }
            }

            val lenParam = durationSeconds?.takeIf { it > 0 }?.let { "&len=$it" }.orEmpty()
            val playbackOk = pingTrackingUrl(targetPlaybackUrl, "el=detailpage&final=0$lenParam")
            if (!watchtimeBaseUrl.isNullOrBlank()) {
                pingTrackingUrl(
                    watchtimeBaseUrl,
                    "el=detailpage&st=0&et=12&cmt=12&rt=12&state=playing&final=0$lenParam"
                )
            }
            playbackOk
        }.getOrDefault(false)
    }

    val isSignedIn: Boolean
        get() = authManager.isSignedIn

    /**
     * Calls the InnerTube `/player` endpoint for a given videoId and client profile to extract adaptive audio streams.
     * Always passes `contentCheckOk = true`, `racyCheckOk = true`, and `user.lockedSafetyMode = false`
     * to automatically confirm inappropriate/sensitive content warnings without prompting the user.
     */
    suspend fun player(
        videoId: String,
        profile: PlayerClientProfile,
        includeAuthOverride: Boolean? = null
    ): JsonObject = withContext(Dispatchers.IO) {
        val useAuth = (includeAuthOverride ?: profile.loginSupported) && authManager.isSignedIn
        val visitorData = if (useAuth) {
            authManager.currentVisitorData ?: ensureVisitorData()
        } else {
            ensureVisitorData()
        }
        val delegatedSessionId = if (useAuth) authManager.currentDelegatedSessionId else null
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
                putJsonObject("user") {
                    put("lockedSafetyMode", false)
                    if (!delegatedSessionId.isNullOrBlank()) {
                        put("onBehalfOfUser", delegatedSessionId)
                    }
                }
                profile.embedUrl?.let { embed ->
                    putJsonObject("thirdParty") {
                        put("embedUrl", embed)
                    }
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        val baseUrl = if (profile.useYtmBaseUrl) YTM_BASE_URL else YT_BASE_URL
        postJson(
            url = "$baseUrl/player?prettyPrint=false",
            body = payload,
            userAgent = profile.userAgent,
            clientNameId = profile.clientIdHeader,
            clientVersion = profile.clientVersion,
            includeAuth = useAuth,
            visitorDataOverride = visitorData
        )
    }

    /**
     * Queries standard YouTube InnerTube `/search` (`www.youtube.com/youtubei/v1/search`)
     * used strictly when an official `- Topic` Art Track fails `/player` with a
     * `"Music Premium"` geo-restriction so an exact-duration playable stream can be verified.
     */
    suspend fun youtubeWebSearch(query: String): JsonObject = withContext(Dispatchers.IO) {
        val visitorData = ensureVisitorData()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", YT_WEB_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                    visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
                }
            }
            put("query", query)
        }
        postJson(
            url = "$YT_BASE_URL/search?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "1",
            clientVersion = YT_WEB_VERSION,
            includeAuth = false,
            visitorDataOverride = visitorData
        )
    }

    /**
     * Queries standard YouTube InnerTube `/next` (`www.youtube.com/youtubei/v1/next`)
     * to retrieve exact view/stream count, like count, release date, and DDEX credits
     * for the "Song info" popup.
     */
    suspend fun youtubeWebNext(videoId: String): JsonObject = withContext(Dispatchers.IO) {
        val visitorData = ensureVisitorData()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", YT_WEB_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                    visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
                }
            }
            put("videoId", videoId)
        }
        postJson(
            url = "$YT_BASE_URL/next?prettyPrint=false",
            body = payload,
            userAgent = WEB_REMIX_USER_AGENT,
            clientNameId = "1",
            clientVersion = YT_WEB_VERSION,
            includeAuth = false,
            visitorDataOverride = visitorData
        )
    }

    /**
     * Queries LRCLIB (`https://lrclib.net/api/search`) for time-coded synced LRC lyrics
     * and returns `(syncedLyricsLrc, plainLyrics)` for the best matching entry.
     */
    suspend fun fetchLrcLibLyrics(
        trackTitle: String,
        artistName: String,
        durationSeconds: Int? = null
    ): Pair<String?, String?>? = withContext(Dispatchers.IO) {
        val cleanTitle = trackTitle
            .replace(Regex("""\s*[\(\[][^\)\]]*(?:official|video|audio|lyric|hd|4k)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .trim()
        val primaryArtist = artistName
            .split(",", "&", "feat.", "ft.", "•")
            .firstOrNull()
            ?.trim()
            .orEmpty()
        if (cleanTitle.isEmpty()) return@withContext null

        val encodedTitle = URLEncoder.encode(cleanTitle, "UTF-8")
        val encodedArtist = URLEncoder.encode(primaryArtist, "UTF-8")
        val url = if (primaryArtist.isNotEmpty() && !primaryArtist.equals("Unknown Artist", ignoreCase = true)) {
            "https://lrclib.net/api/search?track_name=$encodedTitle&artist_name=$encodedArtist"
        } else {
            "https://lrclib.net/api/search?q=$encodedTitle"
        }

        runCatching {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "TrebleWave/0.2 (https://github.com/amilqarayev41/sono-music)")
                .header("Accept", "application/json")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                if (contentType.isNotBlank() && !contentType.contains("json")) return@use null
                val rawBody = response.body?.string() ?: return@use null
                if (!rawBody.trimStart().startsWith("[")) return@use null
                val array = json.parseToJsonElement(rawBody) as? JsonArray ?: return@use null
                if (array.isEmpty()) return@use null

                val enhancedLrcRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
                val candidates = array.mapNotNull { it as? JsonObject }
                val best = candidates.maxByOrNull { obj ->
                    val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                    val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
                    val candDur = obj["duration"]?.jsonPrimitive?.doubleOrNull?.toInt()
                    var score = 0
                    if (!synced.isNullOrBlank()) {
                        score += 100
                        if (enhancedLrcRegex.containsMatchIn(synced)) {
                            // Prefer authentic syllable-synced Enhanced LRC over line-synced on LRCLIB
                            score += 65
                        }
                    } else if (!plain.isNullOrBlank()) {
                        score += 30
                    }
                    if (durationSeconds != null && candDur != null && durationSeconds > 0) {
                        val diff = abs(durationSeconds - candDur)
                        when {
                            diff <= 3 -> score += 50
                            diff <= 10 -> score += 25
                            diff > 25 -> score -= 45
                        }
                    }
                    score
                } ?: return@use null

                val synced = best["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val plain = best["plainLyrics"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                if (synced == null && plain == null) null else (synced to plain)
            }
        }.getOrNull()
    }

    /**
     * Executes a WEB_REMIX InnerTube POST with matching `X-Goog-Visitor-Id` header
     * and JSON `context.client.visitorData`. If YouTube returns HTTP 403/429 (e.g., stale visitor
     * token or anti-bot HTML), rotates `visitorData` (serialized via mutex) with a short backoff
     * and retries cleanly—also trying a clean visitor-less fallback for unauthenticated requests
     * if a cached visitor token was specifically flagged.
     */
    private suspend fun executeWebRemixRequest(
        url: String,
        includeAuth: Boolean,
        buildBody: (visitorData: String?) -> JsonObject
    ): JsonObject {
        val initialVisitor = if (includeAuth) {
            authManager.currentVisitorData ?: ensureVisitorData()
        } else {
            ensureVisitorData()
        }
        return try {
            postJson(
                url = url,
                body = buildBody(initialVisitor),
                userAgent = WEB_REMIX_USER_AGENT,
                clientNameId = "67",
                clientVersion = WEB_REMIX_VERSION,
                includeAuth = includeAuth,
                visitorDataOverride = initialVisitor,
                omitVisitorHeaderWhenOverrideNull = false
            )
        } catch (err: InnerTubeHttpException) {
            if (err.statusCode == 403 || err.statusCode == 429 || err.isHtmlErrorPage) {
                delay(if (err.statusCode == 429) 600L else 220L)
                val rotatedVisitor = ensureVisitorData(forceRefresh = true)
                if (includeAuth) {
                    syncAuthenticatedSessionConfig(forceRefresh = true)
                }
                val effectiveVisitor = if (includeAuth) {
                    authManager.currentVisitorData ?: rotatedVisitor
                } else {
                    // If force-refresh returned the exact same flagged token, drop visitorData on retry
                    if (rotatedVisitor != null && rotatedVisitor == initialVisitor) null else rotatedVisitor
                }
                try {
                    postJson(
                        url = url,
                        body = buildBody(effectiveVisitor),
                        userAgent = WEB_REMIX_USER_AGENT,
                        clientNameId = "67",
                        clientVersion = WEB_REMIX_VERSION,
                        includeAuth = includeAuth,
                        visitorDataOverride = effectiveVisitor,
                        omitVisitorHeaderWhenOverrideNull = !includeAuth && effectiveVisitor == null
                    )
                } catch (retryErr: InnerTubeHttpException) {
                    // Final clean fallback for guest requests if a rotated visitorData was still rejected
                    if (!includeAuth && effectiveVisitor != null &&
                        (retryErr.statusCode == 403 || retryErr.statusCode == 429 || retryErr.isHtmlErrorPage)
                    ) {
                        delay(350L)
                        postJson(
                            url = url,
                            body = buildBody(null),
                            userAgent = WEB_REMIX_USER_AGENT,
                            clientNameId = "67",
                            clientVersion = WEB_REMIX_VERSION,
                            includeAuth = false,
                            visitorDataOverride = null,
                            omitVisitorHeaderWhenOverrideNull = true
                        )
                    } else {
                        throw retryErr
                    }
                }
            } else {
                throw err
            }
        }
    }

    private fun buildWebRemixContext(
        includeAuth: Boolean = true,
        visitorDataOverride: String? = null
    ): JsonObject {
        val visitorData = visitorDataOverride?.takeIf { it.isNotBlank() } ?: if (includeAuth) {
            authManager.currentVisitorData
        } else {
            guestPlayerVisitorData ?: authManager.currentVisitorData
        }
        val delegatedSessionId = if (includeAuth) authManager.currentDelegatedSessionId else null
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", "en")
                put("gl", "US")
                visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
            }
            if (!delegatedSessionId.isNullOrBlank()) {
                putJsonObject("user") {
                    put("onBehalfOfUser", delegatedSessionId)
                }
            }
        }
    }

    class InnerTubeHttpException(
        val statusCode: Int,
        val isHtmlErrorPage: Boolean,
        message: String
    ) : IOException(message)

    private fun sanitizeHttpError(code: Int, rawBody: String): Pair<Boolean, String> {
        val trimmed = rawBody.trimStart()
        val isHtml = trimmed.startsWith("<", ignoreCase = true) ||
            trimmed.contains("<html", ignoreCase = true) ||
            trimmed.contains("<!doctype", ignoreCase = true) ||
            trimmed.contains("<title>", ignoreCase = true)
        val cleanMessage = when {
            code == 403 || code == 429 ->
                "YouTube Music temporarily rate-limited this request. Tap Retry."
            code == 401 ->
                "Session expired. Please sign in again from Profile."
            code in 500..599 ->
                "YouTube Music is temporarily unavailable (HTTP $code). Tap Retry."
            isHtml ->
                "Connection interrupted by YouTube Music (HTTP $code). Tap Retry."
            else ->
                "Request failed (HTTP $code). Please try again."
        }
        return isHtml to cleanMessage
    }

    private suspend fun postJson(
        url: String,
        body: JsonObject,
        userAgent: String,
        clientNameId: String,
        clientVersion: String,
        includeAuth: Boolean,
        visitorDataOverride: String? = null,
        omitVisitorHeaderWhenOverrideNull: Boolean = false
    ): JsonObject {
        val requestBody = json.encodeToString(JsonObject.serializer(), body)
            .toRequestBody(JSON_MEDIA_TYPE)

        val requestOrigin = if (url.startsWith("https://www.youtube.com")) {
            "https://www.youtube.com"
        } else {
            AuthManager.YTM_ORIGIN
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/json")
            .header("X-Goog-Api-Format-Version", "1")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("X-YouTube-Client-Name", clientNameId)
            .header("X-YouTube-Client-Version", clientVersion)
            .header("Origin", requestOrigin)
            .header("X-Origin", requestOrigin)
            .header("Referer", "$requestOrigin/")

        if (includeAuth) {
            authManager.buildAuthHeaders(origin = requestOrigin).forEach { (key, value) ->
                requestBuilder.header(key, value)
            }
            visitorDataOverride?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("X-Goog-Visitor-Id", it)
            }
        } else if (!omitVisitorHeaderWhenOverrideNull || !visitorDataOverride.isNullOrBlank()) {
            val visitor = visitorDataOverride ?: guestPlayerVisitorData ?: authManager.currentVisitorData
            visitor?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("X-Goog-Visitor-Id", it)
            }
        }

        okHttpClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
            val rawBody = response.body?.string()
                ?: throw IOException("Empty response from YouTube Music. Tap Retry.")
            if (!response.isSuccessful) {
                val (isHtml, cleanMsg) = sanitizeHttpError(response.code, rawBody)
                throw InnerTubeHttpException(
                    statusCode = response.code,
                    isHtmlErrorPage = isHtml,
                    message = cleanMsg
                )
            }
            val trimmed = rawBody.trimStart()
            if (trimmed.startsWith("<")) {
                throw InnerTubeHttpException(
                    statusCode = response.code,
                    isHtmlErrorPage = true,
                    message = "YouTube Music returned an unexpected page. Tap Retry."
                )
            }
            val parsed = runCatching { json.parseToJsonElement(rawBody) as? JsonObject }.getOrNull()
                ?: throw IOException("Unexpected response from YouTube Music. Tap Retry.")

            // Opportunistically capture visitorData from responseContext if present
            InnerTubeParser.extractVisitorData(parsed)?.let { visitor ->
                if (includeAuth) {
                    authManager.updateVisitorData(visitor)
                } else {
                    guestPlayerVisitorData = visitor
                }
            }
            return parsed
        }
    }

    companion object {
        private const val YTM_BASE_URL = "https://music.youtube.com/youtubei/v1"
        private const val YT_BASE_URL = "https://www.youtube.com/youtubei/v1"
        private const val WEB_REMIX_VERSION = "1.20260707.12.00"
        private const val YT_WEB_VERSION = "2.20260707.01.00"
        private const val ANDROID_MUSIC_VERSION = "7.29.52"
        private const val WEB_REMIX_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        private const val ANDROID_MUSIC_USER_AGENT =
            "com.google.android.apps.youtube.music/7.29.52 (Linux; U; Android 14) gzip"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val VISITOR_DATA_REGEX = Regex("""Cgt[a-zA-Z0-9_%-]+""")
        private val DELEGATED_SESSION_ID_REGEX = Regex(""""DELEGATED_SESSION_ID"\s*:\s*"([^"]+)"""")
        private val SESSION_INDEX_REGEX = Regex(""""SESSION_INDEX"\s*:\s*"([0-9]+)"""")
        private val YTCFG_VISITOR_DATA_REGEX = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""")

        // InnerTube protobuf filter params for YouTube Music search
        const val SONGS_SEARCH_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
        const val VIDEOS_SEARCH_PARAMS = "EgWKAQIQAWoKEAkQBRAKEAMQBA=="
        const val ALBUMS_SEARCH_PARAMS = "EgWKAQIYAWoKEAkQBRAKEAMQBA=="
        const val ARTISTS_SEARCH_PARAMS = "EgWKAQIgAWoKEAkQBRAKEAMQBA=="
        const val PLAYLISTS_SEARCH_PARAMS = "EgWKAQIoAWoKEAkQBRAKEAMQBA=="
        const val COMMUNITY_PLAYLISTS_SEARCH_PARAMS = "EgeKAQQoAEABagwQDhAKEAMQBBAJEAU="
        const val FEATURED_PLAYLISTS_SEARCH_PARAMS = "EgeKAQQoADgBagwQDhAKEAMQBBAJEAU="
        const val PODCASTS_SEARCH_PARAMS = "EgWKAQJQAWoMEA4QChADEAQQCRAF"
        const val PODCAST_EPISODES_SEARCH_PARAMS = "EgWKAQJIAWoMEA4QChADEAQQCRAF"

        // Standard YouTube Music Home, Explore & Library browse IDs
        const val BROWSE_HOME = "FEmusic_home"
        const val BROWSE_EXPLORE = "FEmusic_explore"
        const val BROWSE_PODCASTS = "FEmusic_podcasts"
        const val BROWSE_NEW_RELEASES_ALBUMS = "FEmusic_new_releases_albums"
        const val BROWSE_CHARTS = "FEmusic_charts"
        const val BROWSE_HISTORY = "FEmusic_history"
        const val BROWSE_LIKED_SONGS = "FEmusic_liked_videos"
        const val BROWSE_LIKED_SONGS_FALLBACK = "VLLM"
        const val BROWSE_LIKED_SONGS_LM = "LM"
        const val BROWSE_LIKED_PLAYLISTS = "FEmusic_liked_playlists"
        const val BROWSE_LIKED_ALBUMS = "FEmusic_liked_albums"
        const val BROWSE_LIBRARY_CORPUS_ALBUMS = "FEmusic_library_corpus_track_albums"
        const val BROWSE_LIBRARY_LANDING = "FEmusic_library_landing"
        const val BROWSE_LIKED_ARTISTS = "FEmusic_library_corpus_track_artists"
        const val BROWSE_SUBSCRIBED_ARTISTS = "FEmusic_library_corpus_artists"
        const val BROWSE_LIKED_ARTISTS_SUBSCRIPTIONS = "FEmusic_liked_artists"
    }
}
