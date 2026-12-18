package com.amil.treblewave.data.remote

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Resolves looping animated album cover HLS streams for tracks when Animated Cover Art is enabled.
 *
 * Uses a two-tier cache (in-memory LRU + versioned persistent JSON file in `filesDir`).
 * Positive hits persist across launches (storing both square and tall variants when available);
 * negative misses are kept in memory only with a short TTL so catalog updates or retries recover
 * automatically without getting stuck.
 */
class AnimatedCoverFetcher(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private data class CacheEntry(
        val squareUrl: String?,
        val tallUrl: String?,
        val cachedAtMs: Long
    ) {
        val hasArtwork: Boolean
            get() = squareUrl != null || tallUrl != null

        fun selectUrl(preferTall: Boolean): String? {
            return if (preferTall) {
                tallUrl ?: squareUrl
            } else {
                squareUrl ?: tallUrl
            }
        }
    }

    private data class MotionArtwork(
        val squareUrl: String? = null,
        val tallUrl: String? = null
    ) {
        val hasAny: Boolean
            get() = squareUrl != null || tallUrl != null
    }

    private data class AlbumCandidate(
        val albumId: String,
        val pageUrl: String,
        val score: Int,
        val artistId: Long?,
        val normalizedAlbumName: String
    )

    private val cacheFile = File(context.applicationContext.filesDir, "animated_cover_cache.json")
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val memoryCache = LruCache<String, CacheEntry>(200)
    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()
    private val diskWriteLock = Any()

    @Volatile
    private var diskCacheLoaded = false

    suspend fun fetchAnimatedCoverUrl(
        track: Track,
        preferTall: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        if (track.isLocalFile || track.isPodcastEpisode) return@withContext null

        val rawArtist = track.cleanArtist.takeUnless {
            it.isBlank() || it.equals("Unknown Artist", ignoreCase = true)
        }.orEmpty()
        val fullArtist = cleanArtistFull(rawArtist)
        val primaryArtist = extractPrimaryArtist(rawArtist)
        val cleanAlbum = track.cleanAlbum?.takeIf { it.isNotBlank() }?.let(::cleanTitleOrAlbum).orEmpty()
        val cleanTitle = cleanTitleOrAlbum(track.title)
        if (cleanTitle.isBlank() && cleanAlbum.isBlank()) return@withContext null

        ensureDiskCacheLoaded()

        val cacheKey = buildCacheKey(
            artist = primaryArtist.ifBlank { fullArtist },
            album = cleanAlbum,
            title = cleanTitle
        )
        val now = System.currentTimeMillis()
        getValidCachedEntry(cacheKey, now)?.let { return@withContext it.selectUrl(preferTall) }

        val mutex = inFlightLocks.computeIfAbsent(cacheKey) { Mutex() }
        mutex.withLock {
            getValidCachedEntry(cacheKey, System.currentTimeMillis())?.let {
                return@withLock it.selectUrl(preferTall)
            }

            val resolved = runCatching {
                resolveMotionArtwork(
                    primaryArtist = primaryArtist,
                    fullArtist = fullArtist,
                    album = cleanAlbum,
                    title = cleanTitle
                )
            }.getOrNull()

            val entry = CacheEntry(
                squareUrl = resolved?.squareUrl,
                tallUrl = resolved?.tallUrl,
                cachedAtMs = System.currentTimeMillis()
            )
            synchronized(memoryCache) {
                memoryCache.put(cacheKey, entry)
            }
            if (entry.hasArtwork) {
                persistDiskCacheAsync()
            }
            entry.selectUrl(preferTall)
        }
    }

    private fun getValidCachedEntry(key: String, nowMs: Long): CacheEntry? {
        val entry = synchronized(memoryCache) { memoryCache.get(key) } ?: return null
        val ttl = if (entry.hasArtwork) POSITIVE_TTL_MS else NEGATIVE_TTL_MS
        return if (nowMs - entry.cachedAtMs <= ttl) entry else null
    }

    private fun ensureDiskCacheLoaded() {
        if (diskCacheLoaded) return
        synchronized(diskWriteLock) {
            if (diskCacheLoaded) return
            diskCacheLoaded = true
            if (!cacheFile.exists() || cacheFile.length() <= 4L) return
            runCatching {
                val root = json.parseToJsonElement(cacheFile.readText(Charsets.UTF_8)).jsonObject
                val version = root["v"]?.jsonPrimitive?.intOrNull ?: 1
                if (version != CACHE_VERSION) {
                    // Cache schema/resolution improved; drop stale negative & single-variant cache.
                    cacheFile.delete()
                    return
                }
                val entries = root["entries"] as? JsonArray ?: return
                val now = System.currentTimeMillis()
                synchronized(memoryCache) {
                    for (el in entries) {
                        val obj = el as? JsonObject ?: continue
                        val key = obj["k"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                        val square = obj["sq"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                        val tall = obj["tl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                        if (square == null && tall == null) continue
                        val ts = obj["t"]?.jsonPrimitive?.longOrNull ?: continue
                        if (now - ts <= POSITIVE_TTL_MS) {
                            memoryCache.put(key, CacheEntry(squareUrl = square, tallUrl = tall, cachedAtMs = ts))
                        }
                    }
                }
            }
        }
    }

    private fun persistDiskCacheAsync() {
        synchronized(diskWriteLock) {
            runCatching {
                val snapshot = synchronized(memoryCache) { memoryCache.snapshot() }
                val root = buildJsonObject {
                    put("v", CACHE_VERSION)
                    putJsonArray("entries") {
                        for ((k, v) in snapshot) {
                            if (!v.hasArtwork) continue
                            addJsonObject {
                                put("k", k)
                                v.squareUrl?.let { put("sq", it) }
                                v.tallUrl?.let { put("tl", it) }
                                put("t", v.cachedAtMs)
                            }
                        }
                    }
                }
                val encoded = json.encodeToString(JsonObject.serializer(), root)
                val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                tmp.writeText(encoded, Charsets.UTF_8)
                if (!tmp.renameTo(cacheFile)) {
                    cacheFile.writeText(encoded, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    private fun resolveMotionArtwork(
        primaryArtist: String,
        fullArtist: String,
        album: String,
        title: String
    ): MotionArtwork? {
        val artistAliases = buildArtistAliases(primaryArtist, fullArtist)
        val normArtistAliases = artistAliases.map(::normalizeToken).filter { it.isNotBlank() }.distinct()
        val normAlbum = normalizeToken(album)
        val normTitle = normalizeToken(title)

        val userCountry = Locale.getDefault().country.lowercase(Locale.US)
            .takeIf { it.length == 2 && it.all { ch -> ch in 'a'..'z' } }
        val storefronts = buildList {
            if (userCountry != null && userCountry != US_STOREFRONT) {
                add(userCountry)
            }
            add(US_STOREFRONT)
        }

        val visitedUrls = HashSet<String>()
        var totalPageFetches = 0

        for (storefront in storefronts) {
            if (totalPageFetches >= MAX_TOTAL_PAGE_FETCHES) break

            val candidates = collectAlbumCandidates(
                storefront = storefront,
                artistAliases = artistAliases,
                normArtistAliases = normArtistAliases,
                album = album,
                normAlbum = normAlbum,
                title = title,
                normTitle = normTitle
            )
            if (candidates.isEmpty()) continue

            val queue = ArrayDeque<String>()
            val queuedAlbumIds = HashSet<String>()
            for (cand in candidates.take(MAX_EDITION_CANDIDATES)) {
                if (queuedAlbumIds.add(cand.albumId)) {
                    queue.addLast(cand.pageUrl)
                }
            }

            var storefrontFetches = 0
            while (queue.isNotEmpty() &&
                storefrontFetches < MAX_STOREFRONT_PAGE_FETCHES &&
                totalPageFetches < MAX_TOTAL_PAGE_FETCHES
            ) {
                val pageUrl = queue.removeFirst()
                if (!visitedUrls.add(pageUrl)) continue

                storefrontFetches++
                totalPageFetches++

                val html = fetchPageHtml(pageUrl) ?: continue
                val artwork = extractMotionArtworkFromHtml(html)
                if (artwork != null && artwork.hasAny) {
                    return artwork
                }

                // If this regional storefront page had no motion art, immediately check its US edition.
                if (storefront != US_STOREFRONT && totalPageFetches < MAX_TOTAL_PAGE_FETCHES) {
                    val usEquivalent = rewriteStorefront(pageUrl, US_STOREFRONT)
                    if (usEquivalent != null && visitedUrls.add(usEquivalent)) {
                        totalPageFetches++
                        val usHtml = fetchPageHtml(usEquivalent)
                        val usArtwork = usHtml?.let(::extractMotionArtworkFromHtml)
                        if (usArtwork != null && usArtwork.hasAny) {
                            return usArtwork
                        }
                    }
                }

                // Many catalog searches return a "cleaned" edition whose HTML links directly to
                // the explicit / deluxe / anniversary sibling editions under Other Versions.
                val siblingUrls = extractSiblingEditionUrls(
                    html = html,
                    currentUrl = pageUrl,
                    normAlbum = normAlbum
                )
                for (siblingUrl in siblingUrls) {
                    val siblingId = extractAlbumId(siblingUrl) ?: continue
                    if (queuedAlbumIds.add(siblingId) && !visitedUrls.contains(siblingUrl)) {
                        queue.addFirst(siblingUrl)
                    }
                }
            }
        }
        return null
    }

    private fun collectAlbumCandidates(
        storefront: String,
        artistAliases: List<String>,
        normArtistAliases: List<String>,
        album: String,
        normAlbum: String,
        title: String,
        normTitle: String
    ): List<AlbumCandidate> {
        val byAlbumId = LinkedHashMap<String, AlbumCandidate>()
        val matchedArtistIds = LinkedHashSet<Long>()
        val discoveredAlbumNames = LinkedHashSet<String>()

        fun mergeCandidates(items: List<AlbumCandidate>) {
            for (item in items) {
                item.artistId?.let { matchedArtistIds.add(it) }
                if (item.normalizedAlbumName.isNotBlank()) {
                    discoveredAlbumNames.add(item.normalizedAlbumName)
                }
                val existing = byAlbumId[item.albumId]
                if (existing == null || item.score > existing.score) {
                    byAlbumId[item.albumId] = item
                }
            }
        }

        val primarySearchArtists = artistAliases.take(3)
        val allowSpecialKeywords = buildAllowedSpecialKeywords(album, title)

        // 1. Direct album searches (primary artist + album, then alias fallback, then album-only).
        if (album.isNotBlank()) {
            for (artistQuery in primarySearchArtists) {
                mergeCandidates(
                    queryCatalogSearch(
                        term = "$artistQuery $album",
                        entity = "album",
                        storefront = storefront,
                        normArtistAliases = normArtistAliases,
                        normTarget = normAlbum,
                        fieldName = "collectionName",
                        allowSpecialKeywords = allowSpecialKeywords
                    )
                )
                if (byAlbumId.size >= 4) break
            }
            if (byAlbumId.isEmpty() || normArtistAliases.isEmpty()) {
                mergeCandidates(
                    queryCatalogSearch(
                        term = album,
                        entity = "album",
                        storefront = storefront,
                        normArtistAliases = normArtistAliases,
                        normTarget = normAlbum,
                        fieldName = "collectionName",
                        allowSpecialKeywords = allowSpecialKeywords
                    )
                )
            }
        }

        // 2. Track search fallback (handles singles, missing album tags, or mismatched album titles).
        if (title.isNotBlank() && (album.isBlank() || byAlbumId.size < 3)) {
            val songQueries = buildList {
                if (primarySearchArtists.isNotEmpty()) {
                    add("${primarySearchArtists.first()} $title")
                    if (primarySearchArtists.size > 1) {
                        add("${primarySearchArtists[1]} $title")
                    }
                } else {
                    add(title)
                }
            }
            for (songTerm in songQueries) {
                mergeCandidates(
                    queryCatalogSearch(
                        term = songTerm,
                        entity = "song",
                        storefront = storefront,
                        normArtistAliases = normArtistAliases,
                        normTarget = normTitle,
                        fieldName = "trackName",
                        allowSpecialKeywords = allowSpecialKeywords
                    )
                )
                if (byAlbumId.size >= 4) break
            }
        }

        // 3. Expand editions via artist catalog lookup: catalog search frequently surfaces only the
        //    "cleaned" version of explicit albums, whereas artist lookup returns Explicit, Deluxe,
        //    Expanded, and Anniversary editions where animated artwork actually lives.
        val targetAlbums = buildList {
            if (normAlbum.isNotBlank()) add(normAlbum)
            if (isEmpty()) addAll(discoveredAlbumNames.take(2))
        }
        val topArtistId = matchedArtistIds.firstOrNull()
        if (topArtistId != null && targetAlbums.isNotEmpty()) {
            mergeCandidates(
                lookupArtistAlbumEditions(
                    artistId = topArtistId,
                    storefront = storefront,
                    normArtistAliases = normArtistAliases,
                    targetAlbums = targetAlbums,
                    allowSpecialKeywords = allowSpecialKeywords
                )
            )
        }

        return byAlbumId.values.sortedByDescending { it.score }
    }

    private fun queryCatalogSearch(
        term: String,
        entity: String,
        storefront: String,
        normArtistAliases: List<String>,
        normTarget: String,
        fieldName: String,
        allowSpecialKeywords: Set<String>
    ): List<AlbumCandidate> {
        if (term.isBlank()) return emptyList()
        val url = "https://itunes.apple.com/search" +
            "?term=${Uri.encode(term)}" +
            "&media=music" +
            "&entity=$entity" +
            "&country=$storefront" +
            "&explicit=Yes" +
            "&limit=10"
        val body = executeJsonGet(url) ?: return emptyList()

        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val results = root["results"] as? JsonArray ?: return@runCatching emptyList()
            results.mapNotNull { it as? JsonObject }.mapNotNull { obj ->
                scoreSearchResult(
                    obj = obj,
                    entity = entity,
                    normArtistAliases = normArtistAliases,
                    normTarget = normTarget,
                    fieldName = fieldName,
                    allowSpecialKeywords = allowSpecialKeywords
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun lookupArtistAlbumEditions(
        artistId: Long,
        storefront: String,
        normArtistAliases: List<String>,
        targetAlbums: List<String>,
        allowSpecialKeywords: Set<String>
    ): List<AlbumCandidate> {
        val url = "https://itunes.apple.com/lookup" +
            "?id=$artistId" +
            "&entity=album" +
            "&country=$storefront" +
            "&limit=200"
        val body = executeJsonGet(url) ?: return emptyList()

        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val results = root["results"] as? JsonArray ?: return@runCatching emptyList()
            results.mapNotNull { it as? JsonObject }.mapNotNull { obj ->
                if (obj["wrapperType"]?.jsonPrimitive?.contentOrNull != "collection") {
                    return@mapNotNull null
                }
                val bestTarget = targetAlbums.maxByOrNull { target ->
                    val rawColl = obj["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    albumMatchScore(
                        candidateRaw = rawColl,
                        normTarget = target
                    )
                } ?: return@mapNotNull null

                scoreSearchResult(
                    obj = obj,
                    entity = "album",
                    normArtistAliases = normArtistAliases,
                    normTarget = bestTarget,
                    fieldName = "collectionName",
                    allowSpecialKeywords = allowSpecialKeywords
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun scoreSearchResult(
        obj: JsonObject,
        entity: String,
        normArtistAliases: List<String>,
        normTarget: String,
        fieldName: String,
        allowSpecialKeywords: Set<String>
    ): AlbumCandidate? {
        val rawViewUrl = obj["collectionViewUrl"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("https://") }
            ?: return null
        val canonicalUrl = stripQueryAndFragment(rawViewUrl)
        val albumId = extractAlbumId(canonicalUrl) ?: return null

        val rawArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val rawCollection = obj["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val rawField = obj[fieldName]?.jsonPrimitive?.contentOrNull.orEmpty()

        val artistScore = artistMatchScore(rawArtist, normArtistAliases)
        if (normArtistAliases.isNotEmpty() && artistScore <= 0) return null

        val targetScore = if (entity == "album") {
            albumMatchScore(rawCollection, normTarget)
        } else {
            titleMatchScore(rawField, normTarget)
        }
        if (normTarget.isNotBlank() && targetScore <= 0) return null

        var score = artistScore + targetScore

        // Prefer Explicit editions over Cleaned (cleaned releases rarely include motion artwork).
        when (obj["collectionExplicitness"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US)) {
            "explicit" -> score += 32
            "cleaned" -> score -= 12
        }

        // Slight bump for Deluxe / Anniversary / Expanded editions, which frequently add motion art.
        val lowerCollection = rawCollection.lowercase(Locale.US)
        if (EDITION_BONUS_REGEX.containsMatchIn(lowerCollection)) {
            score += 10
        }

        // Penalize karaoke / instrumental / tribute / cover / lofi / remix knockoffs unless requested.
        if (PENALTY_KEYWORDS.any { kw -> kw !in allowSpecialKeywords && lowerCollection.contains(kw) }) {
            score -= 80
        }

        if (score <= 0) return null

        val artistId = obj["artistId"]?.jsonPrimitive?.longOrNull
        return AlbumCandidate(
            albumId = albumId,
            pageUrl = canonicalUrl,
            score = score,
            artistId = artistId,
            normalizedAlbumName = normalizeToken(cleanTitleOrAlbum(rawCollection))
        )
    }

    private fun artistMatchScore(rawCandidateArtist: String, normArtistAliases: List<String>): Int {
        if (normArtistAliases.isEmpty()) return 15
        val candFull = normalizeToken(rawCandidateArtist)
        val candPrimary = normalizeToken(extractPrimaryArtist(rawCandidateArtist))
        val candVariants = listOf(candFull, candPrimary)
            .filter { it.isNotBlank() }
            .flatMap { listOf(it, stripLeadingThe(it)) }
            .distinct()

        for (alias in normArtistAliases) {
            val aliasNoThe = stripLeadingThe(alias)
            for (cand in candVariants) {
                if (cand == alias || cand == aliasNoThe) return 45
            }
        }
        for (alias in normArtistAliases) {
            if (alias.length < 3) continue
            for (cand in candVariants) {
                if (containsWholeTokens(cand, alias) || containsWholeTokens(alias, cand)) {
                    return 25
                }
            }
        }
        return 0
    }

    private fun albumMatchScore(candidateRaw: String, normTarget: String): Int {
        if (normTarget.isBlank()) return 20
        val candClean = normalizeToken(cleanTitleOrAlbum(candidateRaw))
        val candRawNorm = normalizeToken(candidateRaw)
        val targetNoThe = stripLeadingThe(normTarget)
        val candCleanNoThe = stripLeadingThe(candClean)

        if (candClean == normTarget || candRawNorm == normTarget || candCleanNoThe == targetNoThe) {
            return 65
        }
        // Prefix token match handles "The Marshall Mathers LP (25th Anniversary)" without falsely
        // treating "The Marshall Mathers LP2" as an exact match for "The Marshall Mathers LP".
        if (startsWithWholeTokens(candRawNorm, normTarget) ||
            startsWithWholeTokens(stripLeadingThe(candRawNorm), targetNoThe)
        ) {
            return 50
        }
        if (normTarget.length >= 4 &&
            (containsWholeTokens(candClean, normTarget) || containsWholeTokens(normTarget, candClean))
        ) {
            return 25
        }
        return 0
    }

    private fun titleMatchScore(candidateRaw: String, normTarget: String): Int {
        if (normTarget.isBlank()) return 20
        val candClean = normalizeToken(cleanTitleOrAlbum(candidateRaw))
        val candRawNorm = normalizeToken(candidateRaw)
        if (candClean == normTarget || candRawNorm == normTarget) return 55
        if (startsWithWholeTokens(candRawNorm, normTarget) || startsWithWholeTokens(candClean, normTarget)) {
            return 40
        }
        if (normTarget.length >= 4 &&
            (containsWholeTokens(candClean, normTarget) || containsWholeTokens(normTarget, candClean))
        ) {
            return 22
        }
        return 0
    }

    private fun extractMotionArtworkFromHtml(html: String): MotionArtwork? {
        val matches = MOTION_HLS_REGEX.findAll(html).toList()
        if (matches.isEmpty()) return null

        var squareUrl: String? = null
        var tallUrl: String? = null
        val unclassified = LinkedHashSet<String>()

        for (match in matches) {
            val url = match.value.replace("\\u002F", "/").replace("\\/", "/")
            val start = match.range.first
            val windowStart = (start - 900).coerceAtLeast(0)
            var lookbehind = html.substring(windowStart, start)
            // Trim after the previous .m3u8 URL so adjacent JSON blocks never bleed keys across.
            val prevHlsEnd = lookbehind.lastIndexOf(".m3u8")
            if (prevHlsEnd >= 0) {
                lookbehind = lookbehind.substring(prevHlsEnd + 5)
            }

            val lastSquareKeyIdx = SQUARE_KEY_MARKERS.maxOf { marker -> lookbehind.lastIndexOf(marker) }
            val lastTallKeyIdx = TALL_KEY_MARKERS.maxOf { marker -> lookbehind.lastIndexOf(marker) }

            when {
                lastTallKeyIdx > lastSquareKeyIdx && lastTallKeyIdx >= 0 -> {
                    if (tallUrl == null) tallUrl = url
                }
                lastSquareKeyIdx > lastTallKeyIdx && lastSquareKeyIdx >= 0 -> {
                    if (squareUrl == null) squareUrl = url
                }
                else -> {
                    unclassified.add(url)
                }
            }
        }

        // Fallback: inspect HLS manifest RESOLUTION=WxH for any unclassified streams.
        for (candidate in unclassified) {
            if (candidate == squareUrl || candidate == tallUrl) continue
            if (squareUrl != null && tallUrl != null) break
            when (inspectHlsAspect(candidate)) {
                HlsAspect.SQUARE -> if (squareUrl == null) squareUrl = candidate
                HlsAspect.TALL -> if (tallUrl == null) tallUrl = candidate
                HlsAspect.OTHER -> {
                    if (squareUrl == null) {
                        squareUrl = candidate
                    } else if (tallUrl == null) {
                        tallUrl = candidate
                    }
                }
            }
        }

        if (squareUrl == null && tallUrl == null) return null
        return MotionArtwork(squareUrl = squareUrl, tallUrl = tallUrl)
    }

    private fun extractSiblingEditionUrls(
        html: String,
        currentUrl: String,
        normAlbum: String
    ): List<String> {
        val currentId = extractAlbumId(currentUrl)
        val currentSlug = extractAlbumSlug(currentUrl)
        val targetSlugPrefix = normAlbum.replace(' ', '-').takeIf { it.length >= 3 }
        val results = LinkedHashSet<String>()

        for (match in ALBUM_PAGE_URL_REGEX.findAll(html)) {
            val candidateUrl = match.value
            val candId = extractAlbumId(candidateUrl) ?: continue
            if (candId == currentId) continue
            val candSlug = extractAlbumSlug(candidateUrl) ?: continue

            val slugMatches = (currentSlug != null &&
                (candSlug == currentSlug || candSlug.startsWith("$currentSlug-") || currentSlug.startsWith("$candSlug-"))) ||
                (targetSlugPrefix != null &&
                    (candSlug == targetSlugPrefix || candSlug.startsWith("$targetSlugPrefix-")))

            if (slugMatches) {
                results.add(candidateUrl)
                if (results.size >= 4) break
            }
        }
        return results.toList()
    }

    private fun executeJsonGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()?.takeIf { it.trimStart().startsWith("{") }
            }
        }.getOrNull()
    }

    private fun fetchPageHtml(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private enum class HlsAspect { SQUARE, TALL, OTHER }

    private fun inspectHlsAspect(hlsUrl: String): HlsAspect {
        val req = Request.Builder()
            .url(hlsUrl)
            .header("User-Agent", DESKTOP_UA)
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use HlsAspect.OTHER
                val playlist = resp.body?.string().orEmpty()
                val match = HLS_RESOLUTION_REGEX.find(playlist) ?: return@use HlsAspect.OTHER
                val w = match.groupValues[1].toIntOrNull() ?: return@use HlsAspect.OTHER
                val h = match.groupValues[2].toIntOrNull() ?: return@use HlsAspect.OTHER
                when {
                    w > 0 && h > 0 && abs(w - h) <= 32 -> HlsAspect.SQUARE
                    w > 0 && h > w -> HlsAspect.TALL
                    else -> HlsAspect.OTHER
                }
            }
        }.getOrDefault(HlsAspect.OTHER)
    }

    private fun buildCacheKey(artist: String, album: String, title: String): String {
        val canonicalArtist = canonicalizeArtistForKey(artist)
        val primary = if (album.isNotBlank()) "alb:${normalizeToken(album)}" else "trk:${normalizeToken(title)}"
        return "$canonicalArtist|$primary"
    }

    private fun canonicalizeArtistForKey(artist: String): String {
        val norm = normalizeToken(artist)
        if (norm.isBlank()) return ""
        return ARTIST_ALIAS_GROUPS.firstOrNull { group -> norm in group }?.first() ?: norm
    }

    private fun buildArtistAliases(primaryArtist: String, fullArtist: String): List<String> {
        val ordered = LinkedHashSet<String>()
        val seenNorm = HashSet<String>()
        fun addUnique(value: String) {
            val trimmed = value.trim()
            if (trimmed.isBlank()) return
            val norm = normalizeToken(trimmed)
            if (norm.isNotBlank() && seenNorm.add(norm)) {
                ordered.add(trimmed)
            }
        }

        addUnique(primaryArtist)
        val seeds = listOf(primaryArtist, fullArtist)
            .map(::normalizeToken)
            .filter { it.isNotBlank() }
        for (seed in seeds) {
            val group = ARTIST_ALIAS_GROUPS.firstOrNull { seed in it }
            if (group != null) {
                for (alias in group) {
                    addUnique(alias)
                }
            }
        }
        addUnique(fullArtist)
        return ordered.toList()
    }

    private fun cleanArtistFull(raw: String): String {
        return raw
            .replace(PARENS_FEAT_REGEX, "")
            .replace(BRACKETS_FEAT_REGEX, "")
            .replace(TRAILING_FEAT_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun extractPrimaryArtist(raw: String): String {
        val withoutFeat = cleanArtistFull(raw)
        if (withoutFeat.isBlank()) return ""
        val normFull = normalizeToken(withoutFeat)
        // Keep well-known duos/bands whose name legitimately includes "&" or ",".
        if (normFull in PRESERVED_MULTI_ARTIST_NAMES) return withoutFeat
        return withoutFeat
            .split(ARTIST_SPLIT_REGEX, limit = 2)
            .firstOrNull()
            ?.trim()
            .orEmpty()
    }

    private fun cleanTitleOrAlbum(raw: String): String {
        return raw
            .replace(PARENS_EDITION_REGEX, "")
            .replace(BRACKETS_EDITION_REGEX, "")
            .replace(TRAILING_EDITION_DASH_REGEX, "")
            .replace(TRAILING_FEAT_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .trimEnd('-', ':', '–', '—')
            .trim()
    }

    private fun buildAllowedSpecialKeywords(album: String, title: String): Set<String> {
        val combined = "${album.lowercase(Locale.US)} ${title.lowercase(Locale.US)}"
        return PENALTY_KEYWORDS.filter { combined.contains(it) }.toSet()
    }

    private fun normalizeToken(raw: String): String {
        return raw
            .lowercase(Locale.US)
            .replace('$', 's')
            .replace("'", "")
            .replace("’", "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun stripLeadingThe(norm: String): String {
        return if (norm.startsWith("the ") && norm.length > 4) norm.removePrefix("the ") else norm
    }

    private fun startsWithWholeTokens(text: String, prefix: String): Boolean {
        if (prefix.isBlank() || !text.startsWith(prefix)) return false
        return text.length == prefix.length || text[prefix.length] == ' '
    }

    private fun containsWholeTokens(haystack: String, needle: String): Boolean {
        if (needle.isBlank() || haystack.isBlank()) return false
        val paddedHaystack = " $haystack "
        val paddedNeedle = " $needle "
        return paddedHaystack.contains(paddedNeedle)
    }

    private fun stripQueryAndFragment(url: String): String {
        return url.substringBefore('?').substringBefore('#')
    }

    private fun extractAlbumId(url: String): String? {
        return ALBUM_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    private fun extractAlbumSlug(url: String): String? {
        return ALBUM_SLUG_REGEX.find(url)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
    }

    private fun rewriteStorefront(url: String, targetStorefront: String): String? {
        val replaced = STOREFRONT_SEGMENT_REGEX.replaceFirst(url, "https://music.apple.com/$targetStorefront/album/")
        return replaced.takeIf { it != url }
    }

    companion object {
        private const val CACHE_VERSION = 2
        private const val US_STOREFRONT = "us"
        private const val MAX_EDITION_CANDIDATES = 8
        private const val MAX_STOREFRONT_PAGE_FETCHES = 6
        private const val MAX_TOTAL_PAGE_FETCHES = 10

        private const val POSITIVE_TTL_MS = 14L * 24L * 60L * 60L * 1000L // 14 days
        private const val NEGATIVE_TTL_MS = 20L * 60L * 1000L             // 20 minutes (in-memory only)

        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val MOTION_HLS_REGEX = Regex(
            """https://(?:mvod\.itunes\.apple\.com|video-ssl\.itunes\.apple\.com)/[^\s"'<>\\]+?\.m3u8""",
            RegexOption.IGNORE_CASE
        )
        private val HLS_RESOLUTION_REGEX = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
        private val ALBUM_PAGE_URL_REGEX = Regex(
            """https://music\.apple\.com/[a-z]{2}/album/[a-z0-9\-_%]+/\d+""",
            RegexOption.IGNORE_CASE
        )
        private val ALBUM_ID_REGEX = Regex("""/album/[^/?#]+/(\d+)""")
        private val ALBUM_SLUG_REGEX = Regex("""/album/([^/?#]+)/\d+""")
        private val STOREFRONT_SEGMENT_REGEX = Regex("""https://music\.apple\.com/[a-z]{2}/album/""")

        private val SQUARE_KEY_MARKERS = listOf(
            "motionDetailSquare",
            "motionSquareVideo1x1",
            "squareVideoArtwork",
            "motionSquare",
            "\"videoArtwork\""
        )
        private val TALL_KEY_MARKERS = listOf(
            "motionDetailTall",
            "motionTallVideo3x4",
            "tallVideoArtwork",
            "motionTall",
            "motionHeroCard"
        )

        private val EDITION_KEYWORDS =
            "official|audio|video|lyric|lyrics|hd|4k|remaster|remastered|explicit|clean|cleaned|" +
                "deluxe|super\\s+deluxe|anniversary|expanded|edition|version|bonus|special|" +
                "collector|platinum|legacy|tour|standard|complete|reissue|mono|stereo|single|ep|" +
                "feat\\.|ft\\.|featuring"

        private val PARENS_EDITION_REGEX = Regex(
            """\s*\([^)]*($EDITION_KEYWORDS)[^)]*\)""",
            RegexOption.IGNORE_CASE
        )
        private val BRACKETS_EDITION_REGEX = Regex(
            """\s*\[[^\]]*($EDITION_KEYWORDS)[^\]]*\]""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_EDITION_DASH_REGEX = Regex(
            """\s*[-–—]\s*(single|ep|remaster(ed)?(\s+\d{4})?|deluxe(\s+edition)?|expanded(\s+edition)?|explicit|clean|bonus\s+track\s+version|\d+(st|nd|rd|th)\s+anniversary(\s+edition)?)\s*$""",
            RegexOption.IGNORE_CASE
        )
        private val PARENS_FEAT_REGEX = Regex(
            """\s*\([^)]*(feat\.|ft\.|featuring|with)[^)]*\)""",
            RegexOption.IGNORE_CASE
        )
        private val BRACKETS_FEAT_REGEX = Regex(
            """\s*\[[^\]]*(feat\.|ft\.|featuring|with)[^\]]*\]""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_FEAT_REGEX = Regex(
            """\s+(feat\.|ft\.|featuring|prod\.?)\s+.*$""",
            RegexOption.IGNORE_CASE
        )
        private val ARTIST_SPLIT_REGEX = Regex(
            """\s*(?:,|;|&|×|\s+x\s+|\s+with\s+)\s*""",
            RegexOption.IGNORE_CASE
        )
        private val EDITION_BONUS_REGEX = Regex(
            """\b(deluxe|anniversary|expanded|special|collector|platinum)\b""",
            RegexOption.IGNORE_CASE
        )
        private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        private val PENALTY_KEYWORDS = listOf(
            "karaoke",
            "tribute",
            "instrumental",
            "lofi",
            "lo-fi",
            "bardcore",
            "ringtone",
            "8-bit",
            "lullaby",
            "piano version",
            "cover version",
            "made famous by",
            "in the style of"
        )

        private val PRESERVED_MULTI_ARTIST_NAMES = setOf(
            "simon garfunkel",
            "earth wind fire",
            "hall oates",
            "daryl hall john oates",
            "above beyond",
            "crosby stills nash",
            "crosby stills nash young",
            "florence the machine",
            "tom petty the heartbreakers",
            "bob marley the wailers",
            "emerson lake palmer",
            "kool the gang",
            "peter paul mary",
            "sonny cher",
            "ike tina turner",
            "macklemore ryan lewis",
            "rae sremmurd",
            "tyler the creator"
        )

        private val ARTIST_ALIAS_GROUPS = listOf(
            listOf("2pac", "tupac", "tupac shakur", "makaveli"),
            listOf("the notorious b i g", "notorious b i g", "biggie", "biggie smalls"),
            listOf("kanye west", "ye"),
            listOf("snoop dogg", "snoop doggy dogg"),
            listOf("diddy", "puff daddy", "p diddy"),
            listOf("jay z", "jayz"),
            listOf("dr dre", "doctor dre"),
            listOf("the weeknd", "weeknd"),
            listOf("50 cent", "fifty cent"),
            listOf("tyler the creator", "tyler, the creator"),
            listOf("asap rocky", "a sap rocky"),
            listOf("asap ferg", "a sap ferg"),
            listOf("p nk", "pink")
        )
    }
}
