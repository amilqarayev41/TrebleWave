package com.amil.treblewave.data.addons

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class AddonException(message: String) : Exception(message)
class AddonUnavailable(message: String) : Exception(message)
class AddonNotFound : Exception("Track not held by this add-on")

/**
 * HTTP client speaking BitChord's JSON Add-on protocol:
 * - `GET {base}/manifest.json`
 * - `GET {base}/search?q=...&title=...&artist=...&quality=...`
 * - `GET {base}/stream/{trackId}?quality=...`
 */
class AddonClient(
    rawBaseUrl: String,
    baseOkHttpClient: OkHttpClient,
    private val pickedQuality: String? = null,
    private val authToken: String = ""
) {
    val baseUrl: String = normalizeBase(rawBaseUrl)

    private val client: OkHttpClient = baseOkHttpClient.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    private data class CachedEntry<T>(val value: T, val storedAtMs: Long)

    private var cachedManifest: CachedEntry<AddonManifest>? = null
    private val searchCache = ConcurrentHashMap<String, CachedEntry<List<AddonTrack>>>()
    private val streamCache = ConcurrentHashMap<String, CachedEntry<AddonStream>>()

    @Volatile
    private var quietUntilMs: Long = 0L

    suspend fun manifest(forceRefresh: Boolean = false): Result<AddonManifest> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedManifest?.takeIf { now - it.storedAtMs < MANIFEST_TTL_MS }?.let {
                return Result.success(it.value)
            }
        }
        return fetch<AddonManifest>(manifestUrl(baseUrl)).mapCatching { manifest ->
            if (manifest.id.isBlank() && manifest.name.isBlank()) {
                throw AddonException("URL answered, but not with a valid add-on manifest")
            }
            if (!manifest.isPlayable) {
                val declared = manifest.resources.joinToString(", ")
                throw AddonException("Add-on declares [$declared], but 'search' is required")
            }
            cachedManifest = CachedEntry(manifest, System.currentTimeMillis())
            manifest
        }.recoverCatching { err ->
            if (err is AddonNotFound) throw AddonException("No manifest.json found at that URL")
            throw err
        }
    }

    suspend fun probeSearch(): Result<Int> {
        return fetch<AddonSearchResponse>(endpoint(listOf("search"), mapOf("q" to PROBE_QUERY)))
            .map { it.tracks.size }
    }

    suspend fun search(
        query: String,
        tier: String = TIER_LOSSLESS,
        title: String = "",
        artist: String = ""
    ): Result<List<AddonTrack>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())

        val params = settingsFor(tier).toMutableMap()
        if (title.isNotBlank()) params["title"] = title.trim()
        if (artist.isNotBlank()) params["artist"] = artist.trim()
        params["q"] = trimmed

        val cacheKey = params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        val now = System.currentTimeMillis()
        searchCache[cacheKey]?.takeIf { now - it.storedAtMs < SEARCH_TTL_MS }?.let {
            return Result.success(it.value)
        }

        return fetch<AddonSearchResponse>(endpoint(listOf("search"), params))
            .map { response ->
                response.tracks.also { tracks ->
                    if (searchCache.size > MAX_CACHE_ENTRIES) searchCache.clear()
                    searchCache[cacheKey] = CachedEntry(tracks, System.currentTimeMillis())
                }
            }
    }

    suspend fun stream(
        trackId: String,
        tier: String = TIER_LOSSLESS
    ): Result<AddonStream> {
        val params = settingsFor(tier)
        val cacheKey = "$trackId|${params[QUALITY_KEY].orEmpty()}"
        val now = System.currentTimeMillis()
        streamCache[cacheKey]?.takeIf { now - it.storedAtMs < STREAM_TTL_MS }?.let {
            return Result.success(it.value)
        }

        return fetch<AddonStream>(endpoint(listOf("stream", trackId), params))
            .map { answer ->
                if (answer.url.isNotBlank()) {
                    if (streamCache.size > MAX_CACHE_ENTRIES) streamCache.clear()
                    streamCache[cacheKey] = CachedEntry(answer, System.currentTimeMillis())
                }
                answer
            }
    }

    fun clearCaches() {
        cachedManifest = null
        searchCache.clear()
        streamCache.clear()
        quietUntilMs = 0L
    }

    private suspend fun settingsFor(tier: String): Map<String, String> {
        val manifest = manifest().getOrNull()
        val declared = manifest?.settings.orEmpty()
        val params = LinkedHashMap<String, String>()
        for (setting in declared) {
            val key = setting.key.takeIf { it.isNotBlank() } ?: continue
            setting.defaultValue?.let { params[key] = it }
        }
        if (tier.isNotBlank()) {
            val options = declared.firstOrNull { it.key == QUALITY_KEY }
                ?.options.orEmpty()
                .mapNotNull { it.stringValue }
            val chosen = when {
                tier != TIER_LOSSLESS -> matchTier(tier, options)
                manifest == null -> pickedQuality
                else -> pickedQuality?.takeIf { it in options } ?: options.firstOrNull()
            }
            params[QUALITY_KEY] = chosen ?: tier
        }
        return params
    }

    private fun matchTier(tier: String, options: List<String>): String? {
        if (options.isEmpty()) return null
        options.firstOrNull { it.equals(tier, ignoreCase = true) }?.let { return it }
        val wanted = if (tier.equals(TIER_LOW, ignoreCase = true)) LOW_WORDS else HIGH_WORDS
        return options.firstOrNull { option ->
            val lower = option.lowercase(Locale.ROOT)
            wanted.any { it in lower }
        } ?: options.first()
    }

    private fun endpoint(segments: List<String>, params: Map<String, String>): String {
        val base = baseUrl.toHttpUrlOrNull()
            ?: throw AddonException("Invalid add-on URL")
        val builder = base.newBuilder()
        segments.forEach(builder::addPathSegment)
        params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        return builder.build().toString()
    }

    private suspend inline fun <reified T> fetch(url: String): Result<T> =
        runCatching { json.decodeFromString<T>(executeGet(url)) }
            .onFailure { if (it is CancellationException) throw it }

    private suspend fun executeGet(url: String): String = withContext(Dispatchers.IO) {
        var attempt = 0
        while (true) {
            val waitQuiet = quietUntilMs - System.currentTimeMillis()
            if (waitQuiet > 0L) delay(waitQuiet.coerceAtMost(BACKOFF_CAP_MS))

            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
            val trimmedToken = authToken.trim()
            if (trimmedToken.isNotEmpty()) {
                val headerVal = if (trimmedToken.contains(' ')) trimmedToken else "Bearer $trimmedToken"
                reqBuilder.header("Authorization", headerVal)
            }

            val backoffMs = client.newCall(reqBuilder.build()).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val bodyStr = response.body?.string().orEmpty()
                        if (bodyStr.isBlank()) throw AddonException("Empty response from add-on")
                        return@withContext bodyStr
                    }
                    response.code == 404 -> throw AddonNotFound()
                    response.code == 401 || response.code == 403 ->
                        throw AddonException("Add-on rejected request (HTTP ${response.code})")
                    response.code >= 500 -> throw AddonUnavailable("HTTP ${response.code}")
                    response.code != 429 -> throw AddonException("HTTP ${response.code}")
                    attempt >= MAX_RETRIES -> throw AddonUnavailable("Add-on is rate limiting requests")
                    else -> retryAfterMs(response.header("Retry-After"), attempt)
                }
            }
            quietUntilMs = System.currentTimeMillis() + backoffMs
            attempt++
        }
        @Suppress("UNREACHABLE_CODE")
        throw AddonException("Unreachable")
    }

    private fun retryAfterMs(header: String?, attempt: Int): Long {
        val stated = header?.trim()?.toDoubleOrNull()?.times(1000.0)?.toLong()
        return (stated ?: (BACKOFF_BASE_MS shl attempt)).coerceIn(BACKOFF_BASE_MS, BACKOFF_CAP_MS)
    }

    companion object {
        const val TIER_LOSSLESS = "LOSSLESS"
        const val TIER_HIGH = "HIGH"
        const val TIER_LOW = "LOW"
        internal const val QUALITY_KEY = "quality"

        private const val MANIFEST_SUFFIX = "/manifest.json"
        private const val PROBE_QUERY = "music"
        private const val USER_AGENT = "TrebleWave/1.2.0"
        private const val MANIFEST_TTL_MS = 10 * 60 * 1000L
        private const val SEARCH_TTL_MS = 10 * 60 * 1000L
        private const val STREAM_TTL_MS = 5 * 60 * 1000L
        private const val MAX_CACHE_ENTRIES = 128
        private const val MAX_RETRIES = 2
        private const val BACKOFF_BASE_MS = 500L
        private const val BACKOFF_CAP_MS = 6_000L

        private val HIGH_WORDS = listOf("high", "320", "normal", "standard")
        private val LOW_WORDS = listOf("low", "96", "128", "min")

        /**
         * Normalizes any pasted URL (`https://host/`, `https://host/manifest.json`,
         * `https://host/{token}/manifest.json`) to its add-on base URL while preserving path tokens.
         */
        fun normalizeBase(raw: String): String {
            var trimmed = raw.trim()
            if (trimmed.isNotEmpty() && !trimmed.contains("://")) {
                trimmed = "https://$trimmed"
            }
            trimmed = trimmed.trimEnd('/')
            val lastSegment = trimmed.substringAfterLast('/', "")
            return if (lastSegment.endsWith(".json", ignoreCase = true) && trimmed.contains("://")) {
                trimmed.dropLast(lastSegment.length).trimEnd('/')
            } else {
                trimmed
            }
        }

        fun manifestUrl(base: String): String = "$base$MANIFEST_SUFFIX"

        fun hostLabel(url: String): String {
            return url.toHttpUrlOrNull()?.host.orEmpty()
        }

        /** Redacts path tokens for safe display in the UI (`https://host/...`). */
        fun redactedUrl(url: String): String {
            val parsed = url.toHttpUrlOrNull() ?: return url
            val hasPath = parsed.encodedPath.length > 1
            val portPart = if (parsed.port != if (parsed.isHttps) 443 else 80) ":${parsed.port}" else ""
            return if (hasPath) "${parsed.scheme}://${parsed.host}$portPart/•••" else "${parsed.scheme}://${parsed.host}$portPart"
        }
    }
}
