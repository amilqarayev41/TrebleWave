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
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Resolves looping animated album cover HLS streams for tracks when Animated Cover Art is enabled.
 *
 * Uses a two-tier cache (in-memory LRU + versioned persistent JSON file in `filesDir`).
 * Positive hits persist across launches (storing both square and tall variants when available);
 * negative misses are kept in memory only with a short TTL so retries recover automatically.
 *
 * Edition & identity rules:
 * - Strict base-album identity: separate albums (e.g., "Savage Mode" vs "SAVAGE MODE II",
 *   "The Marshall Mathers LP" vs "The Marshall Mathers LP2", or a studio album vs "Curtain Call 2"
 *   / "Greatest Hits") NEVER share animated artwork.
 * - Same-album version fallback with original-first priority: an album and its editions
 *   (Original/Explicit/Cleaned/Remastered/Deluxe/Expanded/Anniversary) are treated as versions of
 *   the same album. The exact requested edition (Original when un-tagged) is ALWAYS scanned first;
 *   other versions of that same album are checked only if the preferred edition has no motion art.
 */
/**
 * Resolved animated album cover stream with orientation and optional editorial backdrop color
 * (parsed from the catalog's `previewFrame.bgColor`) so full-bleed tall motion art can melt
 * seamlessly into the Now Playing controls backdrop.
 */
data class AnimatedCoverResult(
    val url: String,
    val isTall: Boolean,
    val backgroundHex: String? = null
)

class AnimatedCoverFetcher(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private enum class EditionKind {
        STANDARD,
        DELUXE,
        EXPANDED,
        ANNIVERSARY,
        OTHER_EDITION
    }

    private data class CacheEntry(
        val squareUrl: String?,
        val tallUrl: String?,
        val squareBgHex: String? = null,
        val tallBgHex: String? = null,
        val cachedAtMs: Long
    ) {
        val hasArtwork: Boolean
            get() = squareUrl != null || tallUrl != null

        fun selectResult(preferTall: Boolean): AnimatedCoverResult? {
            return if (preferTall) {
                when {
                    tallUrl != null -> AnimatedCoverResult(
                        url = tallUrl,
                        isTall = true,
                        backgroundHex = tallBgHex ?: squareBgHex
                    )
                    squareUrl != null -> AnimatedCoverResult(
                        url = squareUrl,
                        isTall = false,
                        backgroundHex = squareBgHex ?: tallBgHex
                    )
                    else -> null
                }
            } else {
                when {
                    squareUrl != null -> AnimatedCoverResult(
                        url = squareUrl,
                        isTall = false,
                        backgroundHex = squareBgHex ?: tallBgHex
                    )
                    tallUrl != null -> AnimatedCoverResult(
                        url = tallUrl,
                        isTall = true,
                        backgroundHex = tallBgHex ?: squareBgHex
                    )
                    else -> null
                }
            }
        }
    }

    private data class MotionArtwork(
        val squareUrl: String? = null,
        val tallUrl: String? = null,
        val squareBgHex: String? = null,
        val tallBgHex: String? = null
    ) {
        val hasAny: Boolean
            get() = squareUrl != null || tallUrl != null
    }

    private data class AlbumCandidate(
        val albumId: String,
        val pageUrl: String,
        val score: Int,
        val artistId: Long?,
        val normalizedAlbumName: String,
        val editionKind: EditionKind
    )

    private data class SearchOutcome(
        val candidates: List<AlbumCandidate>,
        val matchedArtistIds: Set<Long>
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
    ): String? = fetchAnimatedCover(track, preferTall = preferTall)?.url

    suspend fun fetchAnimatedCover(
        track: Track,
        preferTall: Boolean = false
    ): AnimatedCoverResult? = withContext(Dispatchers.IO) {
        if (track.isLocalFile || track.isPodcastEpisode) return@withContext null

        val rawArtist = track.cleanArtist.takeUnless {
            it.isBlank() || it.equals("Unknown Artist", ignoreCase = true)
        }.orEmpty()
        val fullArtist = cleanArtistFull(rawArtist)
        val primaryArtist = extractPrimaryArtist(rawArtist)
        val rawAlbum = track.cleanAlbum?.takeIf { it.isNotBlank() }.orEmpty()
        val cleanAlbum = rawAlbum.takeIf { it.isNotBlank() }?.let(::cleanTitleOrAlbum).orEmpty()
        val requestedEdition = extractEditionKind(rawAlbum)
        val cleanTitle = cleanTitleOrAlbum(track.title)
        if (cleanTitle.isBlank() && cleanAlbum.isBlank()) return@withContext null

        ensureDiskCacheLoaded()

        val albumBrowseKey = track.albumId
            ?.takeIf { it.startsWith("MPREb_") || it.startsWith("OLAK5uy_") }
            ?.let { "albId:$it" }

        val cacheKey = buildCacheKey(
            artist = primaryArtist.ifBlank { fullArtist },
            album = cleanAlbum,
            edition = requestedEdition,
            title = cleanTitle
        )
        val now = System.currentTimeMillis()
        albumBrowseKey?.let { key ->
            getValidCachedEntry(key, now)?.takeIf { it.hasArtwork }?.let {
                return@withContext it.selectResult(preferTall)
            }
        }
        getValidCachedEntry(cacheKey, now)?.let { return@withContext it.selectResult(preferTall) }

        val mutex = inFlightLocks.computeIfAbsent(albumBrowseKey ?: cacheKey) { Mutex() }
        mutex.withLock {
            val lockedNow = System.currentTimeMillis()
            albumBrowseKey?.let { key ->
                getValidCachedEntry(key, lockedNow)?.takeIf { it.hasArtwork }?.let {
                    return@withLock it.selectResult(preferTall)
                }
            }
            getValidCachedEntry(cacheKey, lockedNow)?.let {
                return@withLock it.selectResult(preferTall)
            }

            val resolved = runCatching {
                resolveMotionArtwork(
                    primaryArtist = primaryArtist,
                    fullArtist = fullArtist,
                    rawArtist = rawArtist,
                    rawAlbum = rawAlbum,
                    album = cleanAlbum,
                    requestedEdition = requestedEdition,
                    title = cleanTitle
                )
            }.getOrNull()

            val entry = CacheEntry(
                squareUrl = resolved?.squareUrl,
                tallUrl = resolved?.tallUrl,
                squareBgHex = resolved?.squareBgHex,
                tallBgHex = resolved?.tallBgHex,
                cachedAtMs = System.currentTimeMillis()
            )
            synchronized(memoryCache) {
                memoryCache.put(cacheKey, entry)
                if (entry.hasArtwork && albumBrowseKey != null) {
                    memoryCache.put(albumBrowseKey, entry)
                }
            }
            if (entry.hasArtwork) {
                persistDiskCacheAsync()
            }
            entry.selectResult(preferTall)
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
                    // Cache schema/matching rules upgraded; drop stale cache so albums re-resolve cleanly.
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
                        val squareBg = obj["sbg"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length == 6 }
                        val tallBg = obj["tbg"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length == 6 }
                        val ts = obj["t"]?.jsonPrimitive?.longOrNull ?: continue
                        if (now - ts <= POSITIVE_TTL_MS) {
                            memoryCache.put(
                                key,
                                CacheEntry(
                                    squareUrl = square,
                                    tallUrl = tall,
                                    squareBgHex = squareBg,
                                    tallBgHex = tallBg,
                                    cachedAtMs = ts
                                )
                            )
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
                                v.squareBgHex?.let { put("sbg", it) }
                                v.tallBgHex?.let { put("tbg", it) }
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
        rawArtist: String,
        rawAlbum: String,
        album: String,
        requestedEdition: EditionKind,
        title: String
    ): MotionArtwork? {
        val artistAliases = buildArtistAliases(primaryArtist, fullArtist, rawArtist)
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

        fun scanCandidatesForStorefront(
            storefront: String,
            candidates: List<AlbumCandidate>,
            lockedNormAlbum: String,
            edition: EditionKind
        ): MotionArtwork? {
            if (candidates.isEmpty()) return null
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

                // Follow sibling versions of the SAME album (e.g. cleaned -> explicit / deluxe / expanded).
                val siblingLinks = extractSiblingEditionUrls(
                    html = html,
                    currentUrl = pageUrl,
                    lockedNormAlbum = lockedNormAlbum
                )
                for ((siblingUrl, isExactBaseSlug) in siblingLinks) {
                    val siblingId = extractAlbumId(siblingUrl) ?: continue
                    if (queuedAlbumIds.add(siblingId) && !visitedUrls.contains(siblingUrl)) {
                        if (isExactBaseSlug && edition == EditionKind.STANDARD) {
                            queue.addFirst(siblingUrl)
                        } else {
                            queue.addLast(siblingUrl)
                        }
                    }
                }
            }
            return null
        }

        // Pre-release singles (e.g. "Broski" from "Not Now I'm Busy") often arrive from YouTube Music
        // with `album == title` (or `... - Single`) where the single release has no animated artwork
        // but the parent studio album does.
        val isLikelyPreReleaseSingle = normAlbum.isNotBlank() &&
            normTitle.isNotBlank() &&
            (normAlbum == normTitle || isSingleAlbumTag(rawAlbum))

        for (storefront in storefronts) {
            if (totalPageFetches >= MAX_TOTAL_PAGE_FETCHES) break

            val candidates = collectAlbumCandidates(
                storefront = storefront,
                artistAliases = artistAliases,
                normArtistAliases = normArtistAliases,
                rawAlbum = rawAlbum,
                album = album,
                normAlbum = normAlbum,
                requestedEdition = requestedEdition,
                title = title,
                normTitle = normTitle,
                requireFullStudioAlbum = false
            )
            if (candidates.isNotEmpty()) {
                val lockedNormAlbum = normAlbum.ifBlank { candidates.first().normalizedAlbumName }
                scanCandidatesForStorefront(
                    storefront = storefront,
                    candidates = candidates,
                    lockedNormAlbum = lockedNormAlbum,
                    edition = requestedEdition
                )?.let { return it }
            }

            // If this track had a self-titled / single album tag (e.g. "Broski") and the single
            // had no animated artwork, promote to the track's parent studio album (e.g. "Not Now I'm Busy")
            // verified strictly by track title + artist + non-compilation full studio album (>= 4 tracks).
            if (isLikelyPreReleaseSingle && totalPageFetches < MAX_TOTAL_PAGE_FETCHES) {
                val parentCandidates = collectAlbumCandidates(
                    storefront = storefront,
                    artistAliases = artistAliases,
                    normArtistAliases = normArtistAliases,
                    rawAlbum = "",
                    album = "",
                    normAlbum = "",
                    requestedEdition = EditionKind.STANDARD,
                    title = title,
                    normTitle = normTitle,
                    requireFullStudioAlbum = true
                )
                if (parentCandidates.isNotEmpty()) {
                    val parentNormAlbum = parentCandidates.first().normalizedAlbumName
                    if (parentNormAlbum.isNotBlank() && parentNormAlbum != normAlbum) {
                        scanCandidatesForStorefront(
                            storefront = storefront,
                            candidates = parentCandidates,
                            lockedNormAlbum = parentNormAlbum,
                            edition = EditionKind.STANDARD
                        )?.let { return it }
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
        rawAlbum: String,
        album: String,
        normAlbum: String,
        requestedEdition: EditionKind,
        title: String,
        normTitle: String,
        requireFullStudioAlbum: Boolean
    ): List<AlbumCandidate> {
        val byAlbumId = LinkedHashMap<String, AlbumCandidate>()
        val matchedArtistIds = LinkedHashSet<Long>()

        fun mergeOutcome(outcome: SearchOutcome) {
            matchedArtistIds.addAll(outcome.matchedArtistIds)
            for (item in outcome.candidates) {
                val existing = byAlbumId[item.albumId]
                if (existing == null || item.score > existing.score) {
                    byAlbumId[item.albumId] = item
                }
            }
        }

        val primarySearchArtists = artistAliases.take(3)
        val allowSpecialKeywords = buildAllowedSpecialKeywords(rawAlbum, title)

        // 1. Direct album searches (primary artist + album, then alias fallback, then album-only).
        if (album.isNotBlank()) {
            for (artistQuery in primarySearchArtists) {
                mergeOutcome(
                    queryCatalogSearch(
                        term = "$artistQuery $album",
                        entity = "album",
                        storefront = storefront,
                        normArtistAliases = normArtistAliases,
                        normAlbumFilter = normAlbum,
                        normTrackTarget = "",
                        requestedEdition = requestedEdition,
                        allowSpecialKeywords = allowSpecialKeywords,
                        requireFullStudioAlbum = requireFullStudioAlbum
                    )
                )
                if (byAlbumId.size >= 4) break
            }
            if (byAlbumId.isEmpty() || normArtistAliases.isEmpty()) {
                mergeOutcome(
                    queryCatalogSearch(
                        term = album,
                        entity = "album",
                        storefront = storefront,
                        normArtistAliases = normArtistAliases,
                        normAlbumFilter = normAlbum,
                        normTrackTarget = "",
                        requestedEdition = requestedEdition,
                        allowSpecialKeywords = allowSpecialKeywords,
                        requireFullStudioAlbum = requireFullStudioAlbum
                    )
                )
            }
        }

        // 2. Track search:
        //    - When album metadata is absent (or promoting a pre-release single): discover the
        //      track's true full studio album first (preferring full studio albums over - Single).
        //    - When album metadata IS present: ONLY runs if we still haven't found an album match
        //      or artistId, and STILL enforces strict normAlbumFilter so unrelated albums (like
        //      Greatest Hits / Curtain Call 2 / sequels) can NEVER leak into candidates.
        if (title.isNotBlank() && (normAlbum.isBlank() || (byAlbumId.isEmpty() && matchedArtistIds.isEmpty()))) {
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
                mergeOutcome(
                    queryCatalogSearch(
                        term = songTerm,
                        entity = "song",
                        storefront = storefront,
                        normArtistAliases = normArtistAliases,
                        normAlbumFilter = normAlbum,
                        normTrackTarget = normTitle,
                        requestedEdition = requestedEdition,
                        allowSpecialKeywords = allowSpecialKeywords,
                        requireFullStudioAlbum = requireFullStudioAlbum
                    )
                )
                if (byAlbumId.isNotEmpty()) break
            }
        }

        // If album metadata was absent, lock onto the SINGLE best-matching album discovered by
        // song search so we never walk across unrelated albums/compilations.
        val lockedAlbum: String = if (normAlbum.isNotBlank()) {
            normAlbum
        } else {
            val best = byAlbumId.values.maxByOrNull { it.score }
            val chosenAlbum = best?.normalizedAlbumName.orEmpty()
            if (chosenAlbum.isNotBlank()) {
                val chosenNoThe = stripLeadingThe(chosenAlbum)
                byAlbumId.entries.removeAll { (_, cand) ->
                    cand.normalizedAlbumName != chosenAlbum &&
                        stripLeadingThe(cand.normalizedAlbumName) != chosenNoThe
                }
            }
            chosenAlbum
        }

        // 3. Expand ALL versions of THAT exact album via artist catalog lookup (up to top 2
        //    matched artistIds so collab tracks still find the album artist's discography):
        if (matchedArtistIds.isNotEmpty() && lockedAlbum.isNotBlank()) {
            for (artistId in matchedArtistIds.take(2)) {
                val expanded = lookupArtistAlbumEditions(
                    artistId = artistId,
                    storefront = storefront,
                    normArtistAliases = normArtistAliases,
                    lockedNormAlbum = lockedAlbum,
                    requestedEdition = requestedEdition,
                    allowSpecialKeywords = allowSpecialKeywords
                )
                for (item in expanded) {
                    val existing = byAlbumId[item.albumId]
                    if (existing == null || item.score > existing.score) {
                        byAlbumId[item.albumId] = item
                    }
                }
            }
        }

        return byAlbumId.values.sortedByDescending { it.score }
    }

    private fun queryCatalogSearch(
        term: String,
        entity: String,
        storefront: String,
        normArtistAliases: List<String>,
        normAlbumFilter: String,
        normTrackTarget: String,
        requestedEdition: EditionKind,
        allowSpecialKeywords: Set<String>,
        requireFullStudioAlbum: Boolean
    ): SearchOutcome {
        if (term.isBlank()) return SearchOutcome(emptyList(), emptySet())
        val limit = if (entity == "song") 15 else 10
        val url = "https://itunes.apple.com/search" +
            "?term=${Uri.encode(term)}" +
            "&media=music" +
            "&entity=$entity" +
            "&country=$storefront" +
            "&explicit=Yes" +
            "&limit=$limit"
        val body = executeJsonGet(url) ?: return SearchOutcome(emptyList(), emptySet())

        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val results = root["results"] as? JsonArray
                ?: return@runCatching SearchOutcome(emptyList(), emptySet())
            val candidates = ArrayList<AlbumCandidate>()
            val artistIds = LinkedHashSet<Long>()

            for (el in results) {
                val obj = el as? JsonObject ?: continue
                val rawArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artistScore = artistMatchScore(rawArtist, normArtistAliases)
                if (normArtistAliases.isNotEmpty() && artistScore <= 0) continue

                // Harvest matched artistId even when this particular search result is a different
                // album (e.g. searching "21 Savage Savage Mode" surfaces "SAVAGE MODE II" first
                // with 21 Savage's artistId, which lets lookupArtistAlbumEditions find "Savage Mode").
                obj["artistId"]?.jsonPrimitive?.longOrNull?.let { artistIds.add(it) }

                scoreSearchResult(
                    obj = obj,
                    entity = entity,
                    artistScore = artistScore,
                    normAlbumFilter = normAlbumFilter,
                    normTrackTarget = normTrackTarget,
                    requestedEdition = requestedEdition,
                    allowSpecialKeywords = allowSpecialKeywords,
                    requireFullStudioAlbum = requireFullStudioAlbum
                )?.let { candidates.add(it) }
            }
            SearchOutcome(candidates, artistIds)
        }.getOrDefault(SearchOutcome(emptyList(), emptySet()))
    }

    private fun lookupArtistAlbumEditions(
        artistId: Long,
        storefront: String,
        normArtistAliases: List<String>,
        lockedNormAlbum: String,
        requestedEdition: EditionKind,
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
                val rawArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artistScore = artistMatchScore(rawArtist, normArtistAliases)
                if (normArtistAliases.isNotEmpty() && artistScore <= 0) return@mapNotNull null

                scoreSearchResult(
                    obj = obj,
                    entity = "album",
                    artistScore = artistScore,
                    normAlbumFilter = lockedNormAlbum,
                    normTrackTarget = "",
                    requestedEdition = requestedEdition,
                    allowSpecialKeywords = allowSpecialKeywords,
                    requireFullStudioAlbum = false
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun scoreSearchResult(
        obj: JsonObject,
        entity: String,
        artistScore: Int,
        normAlbumFilter: String,
        normTrackTarget: String,
        requestedEdition: EditionKind,
        allowSpecialKeywords: Set<String>,
        requireFullStudioAlbum: Boolean
    ): AlbumCandidate? {
        val rawViewUrl = obj["collectionViewUrl"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("https://") }
            ?: return null
        val canonicalUrl = stripQueryAndFragment(rawViewUrl)
        val albumId = extractAlbumId(canonicalUrl) ?: return null

        val rawCollection = obj["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val rawTrack = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val lowerCollection = rawCollection.lowercase(Locale.US)
        val trackCount = obj["trackCount"]?.jsonPrimitive?.intOrNull ?: 0
        val isSingleOrEp = isSingleAlbumTag(rawCollection) || trackCount in 1..3

        // Reject knockoffs (karaoke/tribute/instrumental/lofi) and, when no explicit album was
        // requested, reject compilations/greatest-hits/soundtracks so studio tracks don't resolve
        // to compilation artwork.
        if (KNOCKOFF_KEYWORDS.any { kw -> kw !in allowSpecialKeywords && lowerCollection.contains(kw) }) {
            return null
        }
        if (normAlbumFilter.isBlank() &&
            COMPILATION_KEYWORDS.any { kw -> kw !in allowSpecialKeywords && lowerCollection.contains(kw) }
        ) {
            return null
        }
        if (requireFullStudioAlbum && isSingleOrEp) {
            return null
        }

        // Strict base-album identity check whenever we know the album name.
        val targetScore = if (normAlbumFilter.isNotBlank()) {
            val albumScore = strictAlbumMatchScore(rawCollection, normAlbumFilter)
            if (albumScore <= 0) return null
            albumScore
        } else if (entity == "song") {
            val trackScore = titleMatchScore(rawTrack, normTrackTarget)
            if (normTrackTarget.isNotBlank() && trackScore <= 0) return null
            trackScore
        } else {
            return null
        }

        val candidateEdition = extractEditionKind(rawCollection)
        var score = artistScore + targetScore

        // When discovering a song's album without an explicit album tag, strongly prefer its
        // full parent studio album (e.g. "Not Now I'm Busy", 17 tracks) over pre-release "- Single"
        // releases (e.g. "Broski - Single", 1 track) so every track from an album resolves the
        // same album artwork consistently.
        if (normAlbumFilter.isBlank() && entity == "song") {
            score += when {
                !isSingleOrEp && trackCount >= 4 -> 60
                !isSingleOrEp -> 35
                else -> -20
            }
        }

        // Always try the exact requested edition FIRST (Original/Standard first when un-tagged,
        // or Deluxe/Expanded/Anniversary first when explicitly requested). Other versions of the
        // SAME album remain in the queue as fallback only if the preferred edition has no motion art.
        score += when {
            candidateEdition == requestedEdition -> 55
            candidateEdition == EditionKind.STANDARD -> 25
            else -> 0
        }

        // Prefer Explicit over Cleaned within the same edition tier (cleaned releases rarely carry motion art).
        when (obj["collectionExplicitness"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US)) {
            "explicit" -> score += 32
            "cleaned" -> score -= 12
        }

        if (score <= 0) return null

        val artistId = obj["artistId"]?.jsonPrimitive?.longOrNull
        return AlbumCandidate(
            albumId = albumId,
            pageUrl = canonicalUrl,
            score = score,
            artistId = artistId,
            normalizedAlbumName = normalizeToken(cleanTitleOrAlbum(rawCollection)),
            editionKind = candidateEdition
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

    /**
     * Strict base-album equality after stripping ONLY recognized edition qualifiers
     * (e.g., "(Explicit)", "(Remastered)", "(Deluxe)", "(Expanded Edition)", "(25th Anniversary)").
     *
     * Guarantees separate albums NEVER match each other:
     * - "Savage Mode" != "SAVAGE MODE II"
     * - "The Marshall Mathers LP" != "The Marshall Mathers LP2"
     * - "Curtain Call: The Hits" != "Curtain Call 2"
     * - "Music To Be Murdered By" != "Music To Be Murdered By - Side B"
     * While versions of the SAME album DO match:
     * - "The Eminem Show" == "The Eminem Show (Expanded Edition)"
     * - "All Eyez On Me" == "All Eyez On Me (Remastered)"
     */
    private fun strictAlbumMatchScore(candidateRaw: String, normTarget: String): Int {
        if (normTarget.isBlank()) return 0
        val candClean = normalizeToken(cleanTitleOrAlbum(candidateRaw))
        val candRawNorm = normalizeToken(candidateRaw)
        val targetNoThe = stripLeadingThe(normTarget)
        val candCleanNoThe = stripLeadingThe(candClean)

        return when {
            candRawNorm == normTarget -> 70
            candClean == normTarget || candCleanNoThe == targetNoThe -> 65
            else -> 0
        }
    }

    private fun titleMatchScore(candidateRaw: String, normTarget: String): Int {
        if (normTarget.isBlank()) return 20
        val candClean = normalizeToken(cleanTitleOrAlbum(candidateRaw))
        val candRawNorm = normalizeToken(candidateRaw)
        if (candClean == normTarget || candRawNorm == normTarget) return 55
        if (startsWithWholeTokens(candRawNorm, normTarget) || startsWithWholeTokens(candClean, normTarget)) {
            return 40
        }
        return 0
    }

    private fun extractMotionArtworkFromHtml(html: String): MotionArtwork? {
        val matches = MOTION_HLS_REGEX.findAll(html).toList()
        if (matches.isEmpty()) return null

        var squareUrl: String? = null
        var tallUrl: String? = null
        var squareBgHex: String? = null
        var tallBgHex: String? = null
        val unclassified = LinkedHashSet<String>()

        for (match in matches) {
            val url = match.value.replace("\\u002F", "/").replace("\\/", "/")
            val start = match.range.first
            val windowStart = (start - 900).coerceAtLeast(0)
            var lookbehind = html.substring(windowStart, start)
            val prevHlsEnd = lookbehind.lastIndexOf(".m3u8")
            if (prevHlsEnd >= 0) {
                lookbehind = lookbehind.substring(prevHlsEnd + 5)
            }

            val lastSquareKeyIdx = SQUARE_KEY_MARKERS.maxOf { marker -> lookbehind.lastIndexOf(marker) }
            val lastTallKeyIdx = TALL_KEY_MARKERS.maxOf { marker -> lookbehind.lastIndexOf(marker) }
            val bgHex = BG_COLOR_HEX_REGEX.findAll(lookbehind).lastOrNull()?.groupValues?.getOrNull(1)

            when {
                lastTallKeyIdx > lastSquareKeyIdx && lastTallKeyIdx >= 0 -> {
                    if (tallUrl == null) {
                        tallUrl = url
                        if (bgHex != null) tallBgHex = bgHex
                    }
                }
                lastSquareKeyIdx > lastTallKeyIdx && lastSquareKeyIdx >= 0 -> {
                    if (squareUrl == null) {
                        squareUrl = url
                        if (bgHex != null) squareBgHex = bgHex
                    }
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
        return MotionArtwork(
            squareUrl = squareUrl,
            tallUrl = tallUrl,
            squareBgHex = squareBgHex,
            tallBgHex = tallBgHex
        )
    }

    /**
     * Extracts sibling album URLs from `Other Versions` on an album page, STRICTLY limited to
     * versions of the exact same album (same base slug, allowing only recognized edition suffixes
     * like `-expanded-edition`, `-deluxe`, `-25th-anniversary`, `-remastered`, `-explicit`).
     *
     * Never jumps to sequels (`savage-mode` -> `savage-mode-ii`, `curtain-call` -> `curtain-call-2`,
     * `music-to-be-murdered-by` -> `music-to-be-murdered-by-side-b`).
     *
     * Returns pairs of `(url, isExactBaseSlug)`.
     */
    private fun extractSiblingEditionUrls(
        html: String,
        currentUrl: String,
        lockedNormAlbum: String
    ): List<Pair<String, Boolean>> {
        val currentId = extractAlbumId(currentUrl)
        val baseSlug = lockedNormAlbum.replace(' ', '-').takeIf { it.length >= 2 }
            ?: extractAlbumSlug(currentUrl)?.let(::stripEditionSuffixFromSlug)
            ?: return emptyList()
        val baseSlugNoThe = baseSlug.removePrefix("the-")

        val results = LinkedHashMap<String, Boolean>()
        for (match in ALBUM_PAGE_URL_REGEX.findAll(html)) {
            val candidateUrl = match.value
            val candId = extractAlbumId(candidateUrl) ?: continue
            if (candId == currentId) continue
            val candSlug = extractAlbumSlug(candidateUrl) ?: continue

            val isExactBase = candSlug == baseSlug || candSlug == baseSlugNoThe
            val isSameAlbumEdition = isExactBase ||
                isEditionVariantSlug(candSlug, baseSlug) ||
                (baseSlugNoThe != baseSlug && isEditionVariantSlug(candSlug, baseSlugNoThe))

            if (isSameAlbumEdition) {
                results.putIfAbsent(candidateUrl, isExactBase)
                if (results.size >= 5) break
            }
        }
        return results.entries.map { it.key to it.value }
    }

    private fun isEditionVariantSlug(candidateSlug: String, baseSlug: String): Boolean {
        if (!candidateSlug.startsWith("$baseSlug-")) return false
        val suffix = candidateSlug.removePrefix("$baseSlug-")
        return isPureEditionSlugSuffix(suffix)
    }

    private fun stripEditionSuffixFromSlug(slug: String): String {
        val parts = slug.split('-')
        if (parts.size <= 1) return slug
        var end = parts.size
        while (end > 1 &&
            (parts[end - 1] in SLUG_EDITION_TOKENS || ORDINAL_YEAR_SLUG_REGEX.matches(parts[end - 1]))
        ) {
            end--
        }
        return parts.subList(0, end).joinToString("-")
    }

    private fun isPureEditionSlugSuffix(suffix: String): Boolean {
        if (suffix.isBlank()) return false
        val parts = suffix.split('-').filter { it.isNotBlank() }
        if (parts.isEmpty()) return false
        return parts.all { part ->
            part in SLUG_EDITION_TOKENS || ORDINAL_YEAR_SLUG_REGEX.matches(part)
        }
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

    private fun buildCacheKey(
        artist: String,
        album: String,
        edition: EditionKind,
        title: String
    ): String {
        val canonicalArtist = canonicalizeArtistForKey(artist)
        val primary = if (album.isNotBlank()) {
            "alb:${normalizeToken(album)}:${edition.name}"
        } else {
            "trk:${normalizeToken(title)}"
        }
        return "$canonicalArtist|$primary"
    }

    private fun canonicalizeArtistForKey(artist: String): String {
        val norm = normalizeToken(artist)
        if (norm.isBlank()) return ""
        return ARTIST_ALIAS_GROUPS.firstOrNull { group -> norm in group }?.first() ?: norm
    }

    private fun buildArtistAliases(
        primaryArtist: String,
        fullArtist: String,
        rawArtist: String
    ): List<String> {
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
        // Also include secondary credited artists (e.g. "YoungBoy Never Broke Again & Joyner Lucas")
        // so collab tracks on an album still match the primary album artist's catalog.
        val splitArtists = cleanArtistFull(rawArtist)
            .split(ARTIST_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        for (artistPart in splitArtists) {
            addUnique(artistPart)
        }
        addUnique(fullArtist)
        return ordered.toList()
    }

    private fun isSingleAlbumTag(rawAlbum: String): Boolean {
        if (rawAlbum.isBlank()) return false
        return SINGLE_OR_EP_SUFFIX_REGEX.containsMatchIn(rawAlbum.trim())
    }

    private fun extractEditionKind(rawAlbum: String): EditionKind {
        if (rawAlbum.isBlank()) return EditionKind.STANDARD
        val lower = rawAlbum.lowercase(Locale.US)
        return when {
            EXPANDED_TAG_REGEX.containsMatchIn(lower) -> EditionKind.EXPANDED
            ANNIVERSARY_TAG_REGEX.containsMatchIn(lower) -> EditionKind.ANNIVERSARY
            DELUXE_TAG_REGEX.containsMatchIn(lower) -> EditionKind.DELUXE
            OTHER_EDITION_TAG_REGEX.containsMatchIn(lower) -> EditionKind.OTHER_EDITION
            else -> EditionKind.STANDARD
        }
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

    private fun buildAllowedSpecialKeywords(rawAlbum: String, title: String): Set<String> {
        val combined = "${rawAlbum.lowercase(Locale.US)} ${title.lowercase(Locale.US)}"
        return (KNOCKOFF_KEYWORDS + COMPILATION_KEYWORDS).filter { combined.contains(it) }.toSet()
    }

    private fun normalizeToken(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "")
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
        return " $haystack ".contains(" $needle ")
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
        private const val CACHE_VERSION = 5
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
        private val BG_COLOR_HEX_REGEX = Regex(""""bgColor"\s*:\s*"([0-9a-fA-F]{6})"""")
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

        private val EXPANDED_TAG_REGEX = Regex("""\bexpanded\b""", RegexOption.IGNORE_CASE)
        private val ANNIVERSARY_TAG_REGEX = Regex("""\banniversary\b""", RegexOption.IGNORE_CASE)
        private val DELUXE_TAG_REGEX = Regex("""\b(super\s+)?deluxe\b""", RegexOption.IGNORE_CASE)
        private val OTHER_EDITION_TAG_REGEX = Regex(
            """\b(special|collector'?s?|platinum|legacy|tour|complete|bonus\s+track)\s*(edition|version)?\b""",
            RegexOption.IGNORE_CASE
        )
        private val SINGLE_OR_EP_SUFFIX_REGEX = Regex(
            """(?:\s*[-–—]\s*(?:single|ep)|\((?:single|ep)\)|\[(?:single|ep)\])\s*$""",
            RegexOption.IGNORE_CASE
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
            """\s*[-–—]\s*(single|ep|remaster(ed)?(\s+\d{4})?|deluxe(\s+(edition|version))?|super\s+deluxe(\s+(edition|version))?|expanded(\s+(edition|version))?|explicit|clean|bonus\s+track\s+version|\d+(st|nd|rd|th)\s+anniversary(\s+(edition|version))?|special\s+(edition|version)|complete\s+(edition|version))\s*$""",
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
        private val DIACRITICS_REGEX = Regex("""\p{Mn}+""")
        private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        private val SLUG_EDITION_TOKENS = setOf(
            "deluxe", "super", "expanded", "anniversary", "edition", "version",
            "remaster", "remastered", "explicit", "clean", "cleaned", "bonus",
            "track", "tracks", "special", "collector", "collectors", "platinum",
            "legacy", "tour", "standard", "complete", "reissue", "mono", "stereo"
        )
        private val ORDINAL_YEAR_SLUG_REGEX = Regex("""^(?:\d+(?:st|nd|rd|th)|\d{4})$""")

        private val KNOCKOFF_KEYWORDS = listOf(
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
            "in the style of",
            "the remakes"
        )

        private val COMPILATION_KEYWORDS = listOf(
            "greatest hits",
            "best of",
            "the very best",
            "curtain call",
            "anthology",
            "essentials",
            "essential collection",
            "the hits",
            "top hits",
            "now that's what i call",
            "motion picture",
            "soundtrack"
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
