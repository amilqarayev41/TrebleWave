package com.amil.treblewave.data.lastfm

import com.amil.treblewave.data.remote.InnerTubeClient
import com.amil.treblewave.data.remote.InnerTubeParser
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

data class LastFmHomeRecommendations(
    val favouriteArtists: List<ArtistItem> = emptyList(),
    val topPicks: List<Track> = emptyList(),
    val recommendedAlbums: List<Playlist> = emptyList(),
    val newReleases: List<Playlist> = emptyList(),
    val forgottenFavorites: List<Track> = emptyList(),
    val trendingsForYou: List<Track> = emptyList()
)

/**
 * Generates personalized Home recommendations driven by the user's Last.fm listening graph
 * (top artists, top tracks, similar artists, similar tracks, artist top albums, and genre tag
 * charts) and resolves every candidate to playable YouTube Music tracks, albums, and artists.
 *
 * Uses bounded concurrency and session-level resolution caches so Home loads rapidly without
 * tripping InnerTube rate limits, and falls back gracefully when a new Last.fm account has
 * minimal scrobble history.
 */
class LastFmHomeRecommender(
    private val lastFmClient: LastFmClient,
    private val innerTubeClient: InnerTubeClient
) {
    private val lookupSemaphore = Semaphore(permits = 6)

    private val artistCache = ConcurrentHashMap<String, ArtistItem>()
    private val trackCache = ConcurrentHashMap<String, Track>()
    private val albumCache = ConcurrentHashMap<String, Playlist>()
    private val artistReleasesCache = ConcurrentHashMap<String, List<Playlist>>()

    suspend fun buildHomeRecommendations(
        config: LastFmConfigState,
        refreshCycle: Int = 0
    ): LastFmHomeRecommendations? = withContext(Dispatchers.IO) {
        if (!config.isHomeRecommendationsActive) return@withContext null

        withTimeoutOrNull(18_000L) {
            coroutineScope {
                // Stage 1: Fetch the user's Last.fm taste profile concurrently
                val topArtists3MDef = async {
                    lastFmClient.fetchTopArtists(config, LastFmPeriod.MONTH_3, limit = 16).getOrDefault(emptyList())
                }
                val topArtistsAllDef = async {
                    lastFmClient.fetchTopArtists(config, LastFmPeriod.OVERALL, limit = 20).getOrDefault(emptyList())
                }
                val topTracks1MDef = async {
                    lastFmClient.fetchTopTracks(config, LastFmPeriod.MONTH_1, limit = 14).getOrDefault(emptyList())
                }
                val topTracksAllDef = async {
                    lastFmClient.fetchTopTracks(config, LastFmPeriod.OVERALL, limit = 30).getOrDefault(emptyList())
                }
                val recentTracksDef = async {
                    lastFmClient.fetchRecentTracks(config, limit = 40).getOrDefault(emptyList())
                }
                val topAlbumsAllDef = async {
                    lastFmClient.fetchTopAlbums(config, LastFmPeriod.OVERALL, limit = 20).getOrDefault(emptyList())
                }

                val topArtists3M = topArtists3MDef.await()
                val topArtistsAll = topArtistsAllDef.await()
                val topTracks1M = topTracks1MDef.await()
                val topTracksAll = topTracksAllDef.await()
                val recentTracks = recentTracksDef.await()
                val topAlbumsAll = topAlbumsAllDef.await()

                val combinedTopArtists = (topArtists3M + topArtistsAll)
                    .distinctBy { normalizeKey(it.name) }
                if (combinedTopArtists.isEmpty() && topTracksAll.isEmpty() && recentTracks.isEmpty()) {
                    return@coroutineScope null
                }

                val knownTopArtistKeys = combinedTopArtists.mapTo(HashSet()) { normalizeKey(it.name) }
                val knownAlbumKeys = topAlbumsAll.mapTo(HashSet()) {
                    "${normalizeKey(it.artist)}|${normalizeKey(it.title)}"
                }
                val recentTrackKeys = buildSet {
                    recentTracks.forEach { add("${normalizeKey(it.artist)}|${normalizeKey(it.title)}") }
                    topTracks1M.take(10).forEach { add("${normalizeKey(it.artist)}|${normalizeKey(it.title)}") }
                }

                // Rotate seeds cleanly on pull-to-refresh so users discover fresh Last.fm picks
                val artistSeeds = rotateList(combinedTopArtists, refreshCycle).take(5)
                val trackSeeds = rotateList(
                    (topTracks1M + topTracksAll).distinctBy { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" },
                    refreshCycle
                ).take(4)

                // Stage 2: Expand Last.fm similarity graph & genre tags in parallel
                val similarArtistsDefs = artistSeeds.map { seed ->
                    async {
                        lastFmClient.fetchSimilarArtists(config, seed.name, limit = 8).getOrDefault(emptyList())
                    }
                }
                val similarTracksDefs = trackSeeds.map { seed ->
                    async {
                        lastFmClient.fetchSimilarTracks(config, seed.artist, seed.title, limit = 8)
                            .getOrDefault(emptyList())
                    }
                }
                val artistTagDefs = artistSeeds.take(3).map { seed ->
                    async {
                        lastFmClient.fetchArtistTopTags(config, seed.name, limit = 3).getOrDefault(emptyList())
                    }
                }
                val chartTracksDef = async {
                    lastFmClient.fetchChartTopTracks(config, limit = 12).getOrDefault(emptyList())
                }

                val rawSimilarArtists = similarArtistsDefs.awaitAll()
                    .flatten()
                    .filter { normalizeKey(it.name) !in knownTopArtistKeys }
                    .groupBy { normalizeKey(it.name) }
                    .map { (_, group) ->
                        val best = group.maxByOrNull { it.matchScore } ?: group.first()
                        best to (group.sumOf { it.matchScore.toDouble() } + group.size * 0.25)
                    }
                    .sortedByDescending { it.second }
                    .map { it.first }

                val similarTracks = similarTracksDefs.awaitAll()
                    .flatten()
                    .distinctBy { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" }

                val topTags = artistTagDefs.awaitAll()
                    .flatten()
                    .groupingBy { it.lowercase() }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .map { it.key }
                    .take(2)

                // Stage 3: Fetch similar-artist top albums, top tracks & top-tag trending tracks
                val albumSeedArtists = rotateList(rawSimilarArtists, refreshCycle).take(5)
                val simArtistAlbumsDefs = albumSeedArtists.map { sim ->
                    async {
                        lastFmClient.fetchArtistTopAlbums(config, sim.name, limit = 4).getOrDefault(emptyList())
                    }
                }
                val simArtistTracksDefs = albumSeedArtists.take(4).map { sim ->
                    async {
                        lastFmClient.fetchArtistTopTracks(config, sim.name, limit = 4).getOrDefault(emptyList())
                    }
                }
                val tagTopTracksDefs = topTags.map { tag ->
                    async {
                        lastFmClient.fetchTagTopTracks(config, tag, limit = 10).getOrDefault(emptyList())
                    }
                }

                val candidateAlbums = simArtistAlbumsDefs.awaitAll()
                    .flatten()
                    .filter { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" !in knownAlbumKeys }
                    .distinctBy { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" }
                    .take(12)

                val simArtistTopTracks = simArtistTracksDefs.awaitAll()
                    .flatten()
                    .distinctBy { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" }

                val tagTopTracks = tagTopTracksDefs.awaitAll()
                    .flatten()
                    .distinctBy { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" }
                val chartTracks = chartTracksDef.await()

                // Candidate lists for each Home section
                val favArtistNames = combinedTopArtists.take(12).map { it.name }
                val topPickSeeds = buildList<Pair<String, String>> {
                    rotateList(similarTracks, refreshCycle).take(10).forEach { add(it.artist to it.title) }
                    rotateList(simArtistTopTracks, refreshCycle).take(6).forEach { add(it.artist to it.title) }
                }.distinctBy { "${normalizeKey(it.first)}|${normalizeKey(it.second)}" }.take(12)

                val forgottenSeeds = topTracksAll
                    .filter { "${normalizeKey(it.artist)}|${normalizeKey(it.title)}" !in recentTrackKeys }
                    .let { filtered ->
                        if (filtered.size >= 4) filtered else topTracksAll.drop(6)
                    }
                    .let { rotateList(it, refreshCycle) }
                    .take(10)
                    .map { it.artist to it.title }

                val trendingSeeds = buildList<Pair<String, String>> {
                    rotateList(tagTopTracks, refreshCycle).take(8).forEach { add(it.artist to it.title) }
                    rotateList(simArtistTopTracks, refreshCycle + 1).take(4).forEach { add(it.artist to it.title) }
                    rotateList(chartTracks, refreshCycle).take(4).forEach { add(it.artist to it.title) }
                }.distinctBy { "${normalizeKey(it.first)}|${normalizeKey(it.second)}" }.take(10)

                val releaseSeedArtistNames = (
                    combinedTopArtists.take(5).map { it.name } +
                        rawSimilarArtists.take(4).map { it.name }
                    ).distinctBy { normalizeKey(it) }.take(8)

                // Stage 4: Resolve Last.fm candidates to playable YouTube Music entities in parallel
                val favArtistsDef = async {
                    favArtistNames.map { name ->
                        async { resolveArtist(name) }
                    }.awaitAll().filterNotNull().distinctBy { it.artistId }.take(12)
                }

                val releaseExtraArtistsDef = async {
                    releaseSeedArtistNames
                        .filter { normalizeKey(it) !in favArtistNames.mapTo(HashSet(), ::normalizeKey) }
                        .map { name -> async { resolveArtist(name) } }
                        .awaitAll()
                        .filterNotNull()
                }

                val topPicksDef = async {
                    topPickSeeds.map { (artist, title) ->
                        async { resolveTrack(artist, title) }
                    }.awaitAll().filterNotNull().distinctBy { it.videoId }.take(12)
                }

                val recAlbumsDef = async {
                    candidateAlbums.map { alb ->
                        async { resolveAlbum(alb.artist, alb.title) }
                    }.awaitAll().filterNotNull().distinctBy { it.playlistId }.take(12)
                }

                val forgottenDef = async {
                    forgottenSeeds.map { (artist, title) ->
                        async { resolveTrack(artist, title) }
                    }.awaitAll().filterNotNull().distinctBy { it.videoId }.take(10)
                }

                val trendingsDef = async {
                    trendingSeeds.map { (artist, title) ->
                        async { resolveTrack(artist, title) }
                    }.awaitAll().filterNotNull().distinctBy { it.videoId }.take(10)
                }

                val favArtists = favArtistsDef.await()
                val releaseExtraArtists = releaseExtraArtistsDef.await()

                // Stage 5: Build "New releases" from the newest albums/singles of top + similar Last.fm artists
                val releaseArtistPool = (favArtists.take(5) + releaseExtraArtists)
                    .distinctBy { it.artistId }
                    .take(7)

                val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                val newReleases = releaseArtistPool.map { artist ->
                    async { fetchNewestReleasesForArtist(artist) }
                }.awaitAll()
                    .flatten()
                    .distinctBy { it.playlistId }
                    .sortedWith(
                        compareByDescending<Playlist> { extractReleaseYear(it.subtitle) ?: 0 }
                            .thenByDescending { pl ->
                                val y = extractReleaseYear(pl.subtitle) ?: 0
                                if (y >= currentYear - 1) 1 else 0
                            }
                    )
                    .take(14)

                LastFmHomeRecommendations(
                    favouriteArtists = favArtists,
                    topPicks = topPicksDef.await(),
                    recommendedAlbums = recAlbumsDef.await(),
                    newReleases = newReleases,
                    forgottenFavorites = forgottenDef.await(),
                    trendingsForYou = trendingsDef.await()
                )
            }
        }
    }

    private suspend fun resolveArtist(artistName: String): ArtistItem? {
        val key = normalizeKey(artistName)
        if (key.isEmpty()) return null
        artistCache[key]?.let { return it }
        return lookupSemaphore.withPermit {
            artistCache[key]?.let { return@withPermit it }
            runCatching {
                val root = innerTubeClient.search(
                    query = artistName,
                    params = InnerTubeClient.ARTISTS_SEARCH_PARAMS,
                    includeAuth = false
                )
                val artists = InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ARTISTS).artists
                val hit = artists.firstOrNull { normalizeKey(it.name) == key }
                    ?: artists.firstOrNull { normalizeKey(it.name).contains(key) || key.contains(normalizeKey(it.name)) }
                    ?: artists.firstOrNull()
                hit?.also { artistCache[key] = it }
            }.getOrNull()
        }
    }

    private suspend fun resolveTrack(artistName: String, trackTitle: String): Track? {
        val key = "${normalizeKey(artistName)}|${normalizeKey(trackTitle)}"
        if (key == "|") return null
        trackCache[key]?.let { return it }
        return lookupSemaphore.withPermit {
            trackCache[key]?.let { return@withPermit it }
            runCatching {
                val root = innerTubeClient.search(
                    query = "$trackTitle $artistName",
                    params = InnerTubeClient.SONGS_SEARCH_PARAMS,
                    includeAuth = false
                )
                val songs = InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.SONGS).songs
                val titleNorm = normalizeKey(trackTitle)
                val artistNorm = normalizeKey(artistName)
                val hit = songs.firstOrNull {
                    normalizeKey(it.title) == titleNorm && normalizeKey(it.cleanArtist).contains(artistNorm)
                } ?: songs.firstOrNull {
                    normalizeKey(it.title).contains(titleNorm) || titleNorm.contains(normalizeKey(it.title))
                } ?: songs.firstOrNull()
                hit?.also { trackCache[key] = it }
            }.getOrNull()
        }
    }

    private suspend fun resolveAlbum(artistName: String, albumTitle: String): Playlist? {
        val key = "${normalizeKey(artistName)}|${normalizeKey(albumTitle)}"
        if (key == "|") return null
        albumCache[key]?.let { return it }
        return lookupSemaphore.withPermit {
            albumCache[key]?.let { return@withPermit it }
            runCatching {
                val root = innerTubeClient.search(
                    query = "$albumTitle $artistName",
                    params = InnerTubeClient.ALBUMS_SEARCH_PARAMS,
                    includeAuth = false
                )
                val albums = InnerTubeParser.parseSearchResults(root, filterHint = SearchFilter.ALBUMS).albums
                val titleNorm = normalizeKey(albumTitle)
                val artistNorm = normalizeKey(artistName)
                val hit = albums.firstOrNull {
                    normalizeKey(it.title) == titleNorm &&
                        normalizeKey(it.subtitle.orEmpty()).contains(artistNorm)
                } ?: albums.firstOrNull {
                    normalizeKey(it.title).contains(titleNorm) || titleNorm.contains(normalizeKey(it.title))
                } ?: albums.firstOrNull()
                hit?.copy(isAlbum = true)?.also { albumCache[key] = it }
            }.getOrNull()
        }
    }

    private suspend fun fetchNewestReleasesForArtist(artist: ArtistItem): List<Playlist> {
        val id = artist.artistId.removePrefix("MPLA")
        if (id.isBlank()) return emptyList()
        artistReleasesCache[id]?.let { return it }
        return lookupSemaphore.withPermit {
            artistReleasesCache[id]?.let { return@withPermit it }
            runCatching {
                val root = innerTubeClient.browse(id, includeAuth = false)
                val page = InnerTubeParser.parseArtistPage(artistId = id, root = root, fallbackArtist = artist)
                val releases = (page.albums + page.singlesAndEps)
                    .distinctBy { it.playlistId }
                    .map { pl ->
                        val sub = pl.subtitle?.trim().orEmpty()
                        val enrichedSub = if (sub.contains(artist.name, ignoreCase = true)) {
                            sub
                        } else if (sub.isNotBlank()) {
                            "${artist.name} • $sub"
                        } else {
                            artist.name
                        }
                        pl.copy(isAlbum = true, subtitle = enrichedSub)
                    }
                    .sortedByDescending { extractReleaseYear(it.subtitle) ?: 0 }
                    .take(4)
                artistReleasesCache[id] = releases
                releases
            }.getOrDefault(emptyList())
        }
    }

    private fun extractReleaseYear(subtitle: String?): Int? {
        if (subtitle.isNullOrBlank()) return null
        val match = YEAR_REGEX.findAll(subtitle).lastOrNull() ?: return null
        return match.value.toIntOrNull()
    }

    private fun <T> rotateList(items: List<T>, cycle: Int): List<T> {
        if (items.size <= 1 || cycle <= 0) return items
        val shift = (cycle * 2) % items.size
        if (shift == 0) return items
        return items.drop(shift) + items.take(shift)
    }

    private fun normalizeKey(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""\s*\([^)]*\)\s*"""), " ")
            .replace(Regex("""\s*\[[^]]*\]\s*"""), " ")
            .replace(Regex("""[^a-z0-9\p{L}]"""), "")
            .trim()
    }

    companion object {
        private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
    }
}
