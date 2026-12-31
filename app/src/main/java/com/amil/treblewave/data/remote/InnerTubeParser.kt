package com.amil.treblewave.data.remote

import com.amil.treblewave.data.preferences.AudioQuality
import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchFilter
import com.amil.treblewave.domain.model.SearchResults
import com.amil.treblewave.domain.model.SearchTopResult
import com.amil.treblewave.domain.model.StreamInfo
import com.amil.treblewave.domain.model.SyncedLyricLine
import com.amil.treblewave.domain.model.SyncedLyricWord
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.util.ThumbnailUtils
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

object InnerTubeParser {

    private val DURATION_REGEX = Regex("""^\d+[:.]\d{2}([:.]\d{2})?$""")
    private val YEAR_REGEX = Regex("""^(19|20)\d{2}$""")
    private val COUNT_SUFFIX_REGEX = Regex(
        """^\d+([.,]\d+)?[KMBkmb]?\s*(views|plays|listeners|subscribers|songs|tracks|episodes)$""",
        RegexOption.IGNORE_CASE
    )
    private val AUDIENCE_VALUE_REGEX = Regex(
        """(\d+(?:[.,]\d+)?)\s*([KMBkmb])?\s*(subscribers|monthly\s+audience|listeners)""",
        RegexOption.IGNORE_CASE
    )
    private val EXPIRE_PARAM_REGEX = Regex("""[?&]expire=(\d+)""")
    private val TRACK_COUNT_REGEX = Regex("""(\d+)\s+(track|song)""", RegexOption.IGNORE_CASE)
    private val IGNORED_METADATA_LABELS = setOf(
        "•", "·", "|", "-", "–", "—", "&", ",", "+", "/", ":", ";", "and",
        "song", "songs", "video", "videos", "album", "albums",
        "ep", "single", "singles", "explicit", "e", "🅴", "podcast", "episode",
        "playlist", "playlists", "artist", "profile", "audiobook"
    )
    private val IGNORED_PLAYLIST_BROWSE_IDS = setOf(
        "FEmusic_liked_playlists",
        "FEmusic_liked_albums",
        "FEmusic_library_landing",
        "FEmusic_liked_videos",
        "FEmusic_new_releases_albums",
        "FEmusic_library_corpus_track_albums",
        "FEmusic_library_corpus_track_artists",
        "FEmusic_library_corpus_artists",
        "FEmusic_liked_artists",
        "VLLM",
        "LM",
        "VLSE",
        "SE"
    )

    private fun isIgnoredMetadataToken(rawText: String): Boolean {
        val cleaned = rawText
            .replace("•", "")
            .replace("·", "")
            .trim()
        if (cleaned.isEmpty()) return true
        return cleaned.lowercase() in IGNORED_METADATA_LABELS
    }

    fun extractVisitorData(root: JsonObject): String? {
        return root["responseContext"]
            ?.jsonObject
            ?.get("visitorData")
            ?.jsonPrimitive
            ?.contentOrNull
    }

    private fun extractContinuationTokenFromObject(node: JsonObject): String? {
        node["nextContinuationData"]
            ?.jsonObject?.get("continuation")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        node["continuationItemRenderer"]
            ?.jsonObject?.get("continuationEndpoint")
            ?.jsonObject?.get("continuationCommand")
            ?.jsonObject?.get("token")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        node["continuationCommand"]
            ?.jsonObject?.get("token")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        return null
    }

    fun extractContinuationToken(root: JsonObject): String? {
        var token: String? = null
        fun visit(node: JsonElement?) {
            if (token != null) return
            when (node) {
                is JsonObject -> {
                    val candidate = extractContinuationTokenFromObject(node)
                    if (candidate != null) {
                        token = candidate
                        return
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(root["contents"])
        visit(root["continuationContents"])
        visit(root["onResponseReceivedActions"])
        return token
    }

    /**
     * Extracts the next track-list continuation token specifically from playlist/shelf track containers
     * (`musicPlaylistShelfRenderer`, `musicShelfRenderer`, `musicPlaylistShelfContinuation`,
     * `musicShelfContinuation`, and `onResponseReceivedActions` -> `appendContinuationItemsAction`)
     * so playlists with >100 songs load all remaining tracks without following unrelated "Suggestions" shelves.
     */
    fun extractPlaylistTrackContinuationToken(root: JsonObject): String? {
        var token: String? = null

        fun searchInsideContainer(node: JsonElement?) {
            if (token != null) return
            when (node) {
                is JsonObject -> {
                    extractContinuationTokenFromObject(node)?.let {
                        token = it
                        return
                    }
                    node.values.forEach(::searchInsideContainer)
                }
                is JsonArray -> node.forEach(::searchInsideContainer)
                else -> Unit
            }
        }

        fun findTrackShelves(node: JsonElement?) {
            if (token != null) return
            when (node) {
                is JsonObject -> {
                    node["musicPlaylistShelfRenderer"]?.let { shelf ->
                        searchInsideContainer(shelf)
                        if (token != null) return
                    }
                    node["musicPlaylistShelfContinuation"]?.let { cont ->
                        searchInsideContainer(cont)
                        if (token != null) return
                    }
                    node["musicShelfContinuation"]?.let { cont ->
                        searchInsideContainer(cont)
                        if (token != null) return
                    }
                    node["appendContinuationItemsAction"]?.let { action ->
                        searchInsideContainer(action)
                        if (token != null) return
                    }
                    node["musicShelfRenderer"]?.let { shelf ->
                        // Only inspect musicShelfRenderer if it actually contains playable tracks
                        // (avoids unrelated suggestion carousels/shelves)
                        val shelfObj = shelf as? JsonObject
                        if (shelfObj != null && shelfObj["contents"] != null) {
                            searchInsideContainer(shelfObj)
                            if (token != null) return
                        }
                    }
                    node.values.forEach(::findTrackShelves)
                }
                is JsonArray -> node.forEach(::findTrackShelves)
                else -> Unit
            }
        }

        findTrackShelves(root["contents"])
        if (token == null) findTrackShelves(root["continuationContents"])
        if (token == null) findTrackShelves(root["onResponseReceivedActions"])
        return token
    }

    /**
     * Parses live search autocomplete queries from `/youtubei/v1/music/get_search_suggestions`.
     */
    fun parseSearchSuggestions(root: JsonObject): List<String> {
        val suggestions = mutableListOf<String>()
        val seenLower = mutableSetOf<String>()

        fun addCandidate(raw: String?) {
            val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return
            if (seenLower.add(cleaned.lowercase())) {
                suggestions.add(cleaned)
            }
        }

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    val suggestionObj = node["searchSuggestionRenderer"]?.jsonObject
                        ?: node["historySuggestionRenderer"]?.jsonObject
                    if (suggestionObj != null) {
                        val endpointQuery = suggestionObj["navigationEndpoint"]
                            ?.jsonObject?.get("searchEndpoint")
                            ?.jsonObject?.get("query")
                            ?.jsonPrimitive?.contentOrNull
                        val runsText = suggestionObj["suggestion"]
                            ?.jsonObject?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                        addCandidate(endpointQuery ?: runsText)
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root["contents"])
        return suggestions.take(10)
    }

    /**
     * Parses mood / activity filter chips from `FEmusic_home` (`chipCloudChipRenderer`),
     * merging them with [HomeMoodChip.DEFAULT_MOOD_CHIPS] so Workout, Relax, Focus, Energize,
     * and Commute are always present.
     */
    fun parseHomeMoodChips(root: JsonObject): List<HomeMoodChip> {
        val discovered = mutableListOf<HomeMoodChip>()
        val seenTitles = mutableSetOf<String>()

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["chipCloudChipRenderer"]?.jsonObject?.let { chip ->
                        val title = chip["text"]?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                        val browseEndpoint = chip["navigationEndpoint"]
                            ?.jsonObject?.get("browseEndpoint")?.jsonObject
                        val browseId = browseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                        val params = browseEndpoint
                            ?.get("params")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                        if (title != null && browseId != null && params != null) {
                            if (seenTitles.add(title.lowercase())) {
                                discovered.add(
                                    HomeMoodChip(
                                        title = title,
                                        browseId = browseId,
                                        params = params
                                    )
                                )
                            }
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        val merged = mutableListOf<HomeMoodChip>()
        val addedTitles = mutableSetOf<String>()
        for (chip in HomeMoodChip.DEFAULT_MOOD_CHIPS + discovered) {
            val matchedDynamic = discovered.firstOrNull { it.title.equals(chip.title, ignoreCase = true) }
            val effective = matchedDynamic ?: chip
            if (addedTitles.add(effective.title.lowercase())) {
                merged.add(effective)
            }
        }
        return merged
    }

    data class AccountProfile(
        val displayName: String,
        val handle: String? = null,
        val avatarUrl: String? = null
    )

    /**
     * Parses the authenticated user's display name, handle/email, and avatar URL from `/account/account_menu`.
     */
    fun parseAccountProfile(root: JsonObject): AccountProfile? {
        var foundHeader: JsonObject? = null
        fun findHeader(node: JsonElement?) {
            if (foundHeader != null) return
            when (node) {
                is JsonObject -> {
                    node["activeAccountHeaderRenderer"]?.jsonObject?.let {
                        foundHeader = it
                        return
                    }
                    node.values.forEach(::findHeader)
                }
                is JsonArray -> node.forEach(::findHeader)
                else -> Unit
            }
        }
        findHeader(root)
        val header = foundHeader ?: return null

        val name = header["accountName"]?.jsonObject
            ?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val handleOrEmail = header["channelHandle"]?.jsonObject
            ?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: header["email"]?.jsonObject
                ?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        val avatarUrl = header["accountPhoto"]?.jsonObject
            ?.get("thumbnails")?.jsonArray
            ?.let(::selectLargestThumbnailUrl)

        val resolvedName = name ?: handleOrEmail ?: return null
        return AccountProfile(
            displayName = resolvedName,
            handle = handleOrEmail?.takeIf { !it.equals(resolvedName, ignoreCase = true) },
            avatarUrl = avatarUrl
        )
    }

    /**
     * Parses the authenticated user's account display name/handle from `/account/account_menu`.
     */
    fun parseAccountName(root: JsonObject): String? {
        val profile = parseAccountProfile(root) ?: return null
        return if (!profile.handle.isNullOrBlank()) {
            "${profile.displayName} (${profile.handle})"
        } else {
            profile.displayName
        }
    }

    /**
     * Detects whether a track, album, or header JSON object carries an Explicit (`E`) badge.
     */
    fun hasExplicitBadge(element: JsonElement?): Boolean {
        if (element == null) return false
        var explicit = false
        fun visitBadge(node: JsonElement?) {
            if (explicit) return
            when (node) {
                is JsonObject -> {
                    node["musicInlineBadgeRenderer"]?.jsonObject?.let { badge ->
                        val iconType = badge["icon"]
                            ?.jsonObject?.get("iconType")
                            ?.jsonPrimitive?.contentOrNull
                        val label = badge["accessibilityData"]
                            ?.jsonObject?.get("accessibilityData")
                            ?.jsonObject?.get("label")
                            ?.jsonPrimitive?.contentOrNull
                        if (iconType == "MUSIC_EXPLICIT_BADGE" ||
                            label.equals("Explicit", ignoreCase = true)
                        ) {
                            explicit = true
                            return
                        }
                    }
                    node.values.forEach(::visitBadge)
                }
                is JsonArray -> node.forEach(::visitBadge)
                else -> Unit
            }
        }

        if (element is JsonObject) {
            visitBadge(element["badges"])
            visitBadge(element["subtitleBadges"])
        } else {
            visitBadge(element)
        }
        return explicit
    }

    /**
     * Formats a raw subscriber count string so it always includes the `subscribers` unit label
     * (e.g., `"67.5M"` -> `"67.5M subscribers"`).
     */
    fun formatSubscriberCount(raw: String?): String? {
        val cleaned = raw?.trim()
            ?.removePrefix("Artist • ")
            ?.removePrefix("Artist •")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("Artist", ignoreCase = true) }
            ?: return null

        val lower = cleaned.lowercase()
        return if (lower.contains("subscriber") ||
            lower.contains("audience") ||
            lower.contains("listener")
        ) {
            cleaned
        } else if (cleaned.first().isDigit()) {
            "$cleaned subscribers"
        } else {
            cleaned
        }
    }

    /**
     * Detects whether a renderer represents a podcast show or podcast episode so it can be
     * excluded from song/video lists.
     */
    private fun isPodcastOrEpisodeRenderer(
        renderer: JsonObject,
        shelfTitle: String? = null
    ): Boolean {
        if (shelfTitle != null) {
            val lowerShelf = shelfTitle.lowercase()
            if (lowerShelf.contains("episode") || lowerShelf.contains("podcast")) {
                return true
            }
        }

        val mvt = extractMusicVideoType(renderer)
        if (mvt == Track.MUSIC_VIDEO_TYPE_PODCAST_EPISODE ||
            mvt == Track.MUSIC_VIDEO_TYPE_NON_MUSIC_AUDIO
        ) {
            return true
        }

        val topBrowse = extractBrowseEndpoint(renderer)
        val topBrowseId = topBrowse?.get("browseId")?.jsonPrimitive?.contentOrNull
        val topPageType = extractPageType(topBrowse)
        if (topPageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" ||
            topPageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" ||
            topBrowseId?.startsWith("MPSP") == true
        ) {
            return true
        }

        val flexColumns = renderer["flexColumns"]?.jsonArray
        val subtitleRuns = flexColumns?.sortedRunsFrom(startIndex = 1)
            ?: renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray?.toList()
            ?: emptyList()

        for (run in subtitleRuns) {
            val runObj = run.jsonObject
            val runBrowse = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
            val runBrowseId = runBrowse?.get("browseId")?.jsonPrimitive?.contentOrNull
            val runPageType = extractPageType(runBrowse)
            if (runPageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" ||
                runPageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" ||
                runBrowseId?.startsWith("MPSP") == true
            ) {
                return true
            }
        }

        val joinedSubtitle = subtitleRuns
            .mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            .joinToString("")
            .trim()
        val firstToken = joinedSubtitle
            .split("•", "·")
            .firstOrNull()
            ?.trim()
            ?.removePrefix("Explicit ")
            ?.removePrefix("E ")
            ?.removePrefix("🅴 ")
            ?.trim()
            .orEmpty()

        return firstToken.equals("Episode", ignoreCase = true) ||
            firstToken.equals("Podcast", ignoreCase = true)
    }

    /**
     * Detects whether a track renderer in Search belongs to the `Videos` category
     * rather than `Songs`.
     */
    private fun isVideoSearchResultRenderer(
        renderer: JsonObject,
        shelfTitle: String?,
        filterHint: SearchFilter?
    ): Boolean {
        if (filterHint == SearchFilter.VIDEOS) return true
        if (filterHint == SearchFilter.SONGS) return false
        if (shelfTitle?.equals("Videos", ignoreCase = true) == true) return true
        if (shelfTitle?.equals("Songs", ignoreCase = true) == true) return false

        val flexColumns = renderer["flexColumns"]?.jsonArray
        val subtitleRuns = flexColumns?.sortedRunsFrom(startIndex = 1)
            ?: renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray?.toList()
            ?: emptyList()
        val joinedSubtitle = subtitleRuns
            .mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            .joinToString("")
            .trim()
        val tokens = joinedSubtitle
            .split("•", "·")
            .map {
                it.trim()
                    .removePrefix("Explicit ")
                    .removePrefix("E ")
                    .removePrefix("🅴 ")
                    .trim()
            }
            .filter { it.isNotEmpty() }

        val firstToken = tokens.firstOrNull().orEmpty()
        if (firstToken.equals("Video", ignoreCase = true)) return true
        if (firstToken.equals("Song", ignoreCase = true)) return false

        val mvt = extractMusicVideoType(renderer)
        val hasViewsCount = tokens.any { it.endsWith("views", ignoreCase = true) }
        return (mvt == Track.MUSIC_VIDEO_TYPE_OMV || mvt == Track.MUSIC_VIDEO_TYPE_UGC) && hasViewsCount
    }

    /**
     * Extracts a list of playable [Track] items from a YouTube Music `/youtubei/v1/search` response.
     */
    fun parseSearchTracks(root: JsonObject): List<Track> {
        return parseSearchResults(root, filterHint = SearchFilter.SONGS).songs
    }

    /**
     * Parses a YouTube Music `/youtubei/v1/search` response into structured [SearchResults]
     * containing official [ArtistItem]s, Album [Playlist]s, community/featured [Playlist]s,
     * playable Song [Track]s (excluding podcasts/episodes), and Video [Track]s.
     */
    fun isPodcastShowBrowse(browseId: String?, pageType: String?): Boolean {
        if (browseId.isNullOrBlank()) return false
        return pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" ||
            browseId.startsWith("MPSPP") ||
            browseId.startsWith("MPSP")
    }

    /**
     * Parses a YouTube Music `musicMultiRowListItemRenderer` (used for Podcast Episodes on
     * podcast show detail pages and podcast search shelves) into a playable [Track] tagged
     * with [Track.MUSIC_VIDEO_TYPE_PODCAST_EPISODE].
     */
    private fun parsePodcastEpisodeMultiRow(
        renderer: JsonObject,
        fallbackPodcastName: String? = null,
        fallbackPodcastId: String? = null,
        fallbackThumbnailUrl: String? = null
    ): Track? {
        val videoId = renderer["onTap"]?.jsonObject
            ?.get("watchEndpoint")?.jsonObject
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: extractVideoId(renderer)
            ?: return null

        val title = renderer["title"]?.jsonObject
            ?.get("runs")?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitleRuns = renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray
        var durationSeconds: Int? = null
        var podcastName: String? = null
        var podcastId: String? = fallbackPodcastId

        if (subtitleRuns != null) {
            for (run in subtitleRuns) {
                val runObj = run.jsonObject
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val browse = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val bId = browse?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pType = extractPageType(browse)
                if (isPodcastShowBrowse(bId, pType)) {
                    if (podcastName == null && text.isNotBlank()) podcastName = text
                    if (podcastId == null && !bId.isNullOrBlank()) podcastId = bId
                }
                if (durationSeconds == null) {
                    durationSeconds = parseFlexibleDurationSeconds(text)
                }
            }
        }
        if (durationSeconds == null) {
            val progressObj = renderer["playbackProgress"]?.jsonObject
                ?.get("musicPlaybackProgressRenderer")?.jsonObject
            val progressRuns = progressObj?.get("durationText")?.jsonObject?.get("runs")?.jsonArray
                ?: progressObj?.get("playbackProgressText")?.jsonObject?.get("runs")?.jsonArray
            val progressText = joinRunsText(progressRuns).orEmpty()
            if (progressText.isNotBlank()) {
                durationSeconds = parseFlexibleDurationSeconds(progressText)
            }
        }

        val resolvedShow = podcastName
            ?: fallbackPodcastName?.takeIf { it.isNotBlank() }
            ?: "Podcast"

        return Track(
            videoId = videoId,
            title = title,
            artist = resolvedShow,
            album = resolvedShow,
            artistId = podcastId,
            albumId = podcastId,
            durationSeconds = durationSeconds,
            thumbnailUrl = extractBestThumbnailUrl(renderer) ?: fallbackThumbnailUrl,
            isExplicit = false,
            musicVideoType = Track.MUSIC_VIDEO_TYPE_PODCAST_EPISODE,
            preserveOriginalVideo = true
        )
    }

    private fun parseFlexibleDurationSeconds(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (DURATION_REGEX.matches(trimmed)) {
            return parseDurationSeconds(trimmed)
        }
        val hrMatch = Regex("""(\d+)\s*(?:hr|hour|h)\b""", RegexOption.IGNORE_CASE).find(trimmed)
        val minMatch = Regex("""(\d+)\s*(?:min|minute|m)\b""", RegexOption.IGNORE_CASE).find(trimmed)
        val secMatch = Regex("""(\d+)\s*(?:sec|second|s)\b""", RegexOption.IGNORE_CASE).find(trimmed)
        if (hrMatch != null || minMatch != null || secMatch != null) {
            val h = hrMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val m = minMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val s = secMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val total = h * 3600 + m * 60 + s
            return total.takeIf { it > 0 }
        }
        return null
    }

    fun parseSearchResults(
        root: JsonObject,
        filterHint: SearchFilter? = null
    ): SearchResults {
        var topResult: SearchTopResult? = null
        val artists = mutableListOf<ArtistItem>()
        val albums = mutableListOf<Playlist>()
        val playlists = mutableListOf<Playlist>()
        val featuredPlaylists = mutableListOf<Playlist>()
        val songs = mutableListOf<Track>()
        val videos = mutableListOf<Track>()
        val podcasts = mutableListOf<Playlist>()
        val podcastEpisodes = mutableListOf<Track>()

        val seenArtistIds = mutableSetOf<String>()
        val albumIndexById = mutableMapOf<String, Int>()
        val seenPlaylistIds = mutableSetOf<String>()
        val seenFeaturedPlaylistIds = mutableSetOf<String>()
        val songIndexById = mutableMapOf<String, Int>()
        val seenVideoIds = mutableSetOf<String>()
        val seenPodcastIds = mutableSetOf<String>()
        val seenEpisodeIds = mutableSetOf<String>()

        fun addOrUpgradeSong(track: Track) {
            val existingIdx = songIndexById[track.videoId]
            if (existingIdx == null) {
                songIndexById[track.videoId] = songs.size
                songs.add(track)
            } else {
                songs[existingIdx] = mergeDuplicateTracks(songs[existingIdx], track)
            }
        }

        fun addOrUpgradeAlbum(album: Playlist) {
            val existingIdx = albumIndexById[album.playlistId]
            if (existingIdx == null) {
                albumIndexById[album.playlistId] = albums.size
                albums.add(album)
            } else {
                albums[existingIdx] = mergeDuplicateAlbums(albums[existingIdx], album)
            }
        }

        fun addPlaylistByCategory(pl: Playlist, shelfTitle: String?) {
            val isFeatured = filterHint == SearchFilter.FEATURED_PLAYLISTS ||
                shelfTitle?.contains("Featured", ignoreCase = true) == true ||
                (filterHint != SearchFilter.COMMUNITY_PLAYLISTS &&
                    (pl.subtitle?.contains("YouTube Music", ignoreCase = true) == true ||
                        pl.playlistId.startsWith("RDCLAK5uy_") ||
                        pl.playlistId.startsWith("VLRDCLAK5uy_")))
            if (isFeatured) {
                if (seenFeaturedPlaylistIds.add(pl.playlistId)) {
                    featuredPlaylists.add(pl)
                }
            } else {
                if (seenPlaylistIds.add(pl.playlistId)) {
                    playlists.add(pl)
                }
            }
        }

        fun visit(node: JsonElement?, currentShelfTitle: String? = null) {
            when (node) {
                is JsonObject -> {
                    val shelfObj = node["musicShelfRenderer"]?.jsonObject
                    val effectiveShelfTitle = shelfObj
                        ?.get("title")?.jsonObject
                        ?.get("runs")?.jsonArray
                        ?.let(::joinRunsText)
                        ?: currentShelfTitle

                    if (effectiveShelfTitle?.equals("Profiles", ignoreCase = true) == true) {
                        return
                    }

                    val cardObj = node["musicCardShelfRenderer"]?.jsonObject
                    if (cardObj != null) {
                        parseCardShelfResult(
                            card = cardObj,
                            filterHint = filterHint,
                            onTopResult = { candidateTop ->
                                if (topResult == null) {
                                    topResult = candidateTop
                                }
                            },
                            onArtist = { artist ->
                                if (seenArtistIds.add(artist.artistId)) artists.add(artist)
                            },
                            onAlbum = ::addOrUpgradeAlbum,
                            onPlaylist = { playlist ->
                                addPlaylistByCategory(playlist, effectiveShelfTitle)
                            },
                            onSong = ::addOrUpgradeSong,
                            onVideo = { video ->
                                if (seenVideoIds.add(video.videoId)) {
                                    videos.add(video.copy(preserveOriginalVideo = true))
                                }
                            }
                        )
                        // Do not recurse into musicCardShelfRenderer.contents a second time without card context
                        for ((key, value) in node.entries) {
                            if (key != "musicCardShelfRenderer") {
                                visit(value, effectiveShelfTitle)
                            }
                        }
                        return
                    }

                    node["musicMultiRowListItemRenderer"]?.jsonObject?.let { multiRow ->
                        parsePodcastEpisodeMultiRow(multiRow)?.let { ep ->
                            if (seenEpisodeIds.add(ep.videoId)) {
                                podcastEpisodes.add(ep)
                            }
                        }
                    }

                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        val topBrowseEndpoint = extractBrowseEndpoint(renderer)
                        val browseId = topBrowseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(topBrowseEndpoint)

                        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") {
                            return@let
                        }

                        if (isPodcastShowBrowse(browseId, pageType)) {
                            parseResponsivePlaylistItem(renderer, isAlbum = false)?.let { show ->
                                if (seenPodcastIds.add(show.playlistId)) {
                                    podcasts.add(show.copy(isAlbum = false))
                                }
                            }
                            return@let
                        }

                        if (isPodcastOrEpisodeRenderer(renderer, effectiveShelfTitle) ||
                            filterHint == SearchFilter.PODCASTS
                        ) {
                            if (browseId != null && (browseId.startsWith("PL") || browseId.startsWith("VL"))) {
                                parseResponsivePlaylistItem(renderer, isAlbum = false)?.let { show ->
                                    if (seenPodcastIds.add(show.playlistId)) {
                                        podcasts.add(show.copy(isAlbum = false))
                                    }
                                }
                            } else {
                                parseResponsiveListItem(
                                    renderer = renderer,
                                    allowPodcastEpisodes = true
                                )?.let { ep ->
                                    val podcastEp = ep.copy(
                                        musicVideoType = Track.MUSIC_VIDEO_TYPE_PODCAST_EPISODE,
                                        preserveOriginalVideo = true
                                    )
                                    if (seenEpisodeIds.add(podcastEp.videoId)) {
                                        podcastEpisodes.add(podcastEp)
                                    }
                                }
                            }
                            return@let
                        }

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseResponsiveArtistItem(renderer)?.let { artist ->
                                    if (seenArtistIds.add(artist.artistId)) {
                                        artists.add(artist)
                                    }
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(renderer, isAlbum = true)?.let(::addOrUpgradeAlbum)
                            }
                            isPlaylistBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(renderer, isAlbum = false)?.let { pl ->
                                    addPlaylistByCategory(pl, effectiveShelfTitle)
                                }
                            }
                            else -> {
                                val isVideo = isVideoSearchResultRenderer(
                                    renderer = renderer,
                                    shelfTitle = effectiveShelfTitle,
                                    filterHint = filterHint
                                )
                                parseResponsiveListItem(
                                    renderer = renderer,
                                    preserveViewsInAlbumForVideo = isVideo
                                )?.let { track ->
                                    if (isVideo) {
                                        if (seenVideoIds.add(track.videoId)) {
                                            videos.add(track.copy(preserveOriginalVideo = true))
                                        }
                                        val isOfficialArtistOrAudio = !track.artistId.isNullOrBlank() ||
                                            track.title.contains("Official Audio", ignoreCase = true)
                                        if (filterHint != SearchFilter.VIDEOS && isOfficialArtistOrAudio) {
                                            addOrUpgradeSong(track.copy(album = null, preserveOriginalVideo = false))
                                        }
                                    } else {
                                        addOrUpgradeSong(track)
                                    }
                                }
                            }
                        }
                    }

                    node["musicTwoRowItemRenderer"]?.jsonObject?.let { renderer ->
                        val browseEndpoint = extractBrowseEndpoint(renderer)
                        val browseId = browseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(browseEndpoint)

                        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") {
                            return@let
                        }

                        if (isPodcastShowBrowse(browseId, pageType) ||
                            isPodcastOrEpisodeRenderer(renderer, effectiveShelfTitle)
                        ) {
                            if (!browseId.isNullOrBlank()) {
                                parseTwoRowPlaylistItem(renderer, isAlbum = false)?.let { show ->
                                    if (seenPodcastIds.add(show.playlistId)) {
                                        podcasts.add(show.copy(isAlbum = false))
                                    }
                                }
                            }
                            return@let
                        }

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseTwoRowArtistItem(renderer)?.let { artist ->
                                    if (seenArtistIds.add(artist.artistId)) {
                                        artists.add(artist)
                                    }
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(renderer, isAlbum = true)?.let(::addOrUpgradeAlbum)
                            }
                            isPlaylistBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(renderer, isAlbum = false)?.let { pl ->
                                    addPlaylistByCategory(pl, effectiveShelfTitle)
                                }
                            }
                        }
                    }

                    node.values.forEach { child -> visit(child, effectiveShelfTitle) }
                }
                is JsonArray -> node.forEach { child -> visit(child, currentShelfTitle) }
                else -> Unit
            }
        }

        visit(root["contents"])
        visit(root["continuationContents"])
        visit(root["onResponseReceivedActions"])
        return SearchResults(
            topResult = topResult,
            songs = songs,
            artists = deduplicateOfficialArtists(artists),
            albums = albums,
            playlists = playlists,
            featuredPlaylists = featuredPlaylists,
            videos = videos,
            podcasts = podcasts,
            podcastEpisodes = podcastEpisodes
        )
    }

    /**
     * Merges two [Track] instances with the same `videoId`, preferring real artist names
     * over `"Unknown Artist"`, populated album names, duration, and `MUSIC_VIDEO_TYPE_ATV`.
     */
    fun mergeDuplicateTracks(primary: Track, secondary: Track): Track {
        val primaryHasRealArtist = primary.artist.isNotBlank() &&
            !primary.artist.equals("Unknown Artist", ignoreCase = true)
        val secondaryHasRealArtist = secondary.artist.isNotBlank() &&
            !secondary.artist.equals("Unknown Artist", ignoreCase = true)

        val resolvedArtist = when {
            primaryHasRealArtist -> primary.artist
            secondaryHasRealArtist -> secondary.artist
            else -> primary.artist
        }
        val resolvedAlbum = primary.album?.takeIf { it.isNotBlank() }
            ?: secondary.album?.takeIf { it.isNotBlank() }
        val resolvedDuration = primary.durationSeconds ?: secondary.durationSeconds
        val resolvedThumb = primary.thumbnailUrl ?: secondary.thumbnailUrl
        val resolvedMvt = when {
            primary.isOfficialAudio -> primary.musicVideoType
            secondary.isOfficialAudio -> secondary.musicVideoType
            else -> primary.musicVideoType ?: secondary.musicVideoType
        }

        return primary.copy(
            artist = resolvedArtist,
            album = resolvedAlbum,
            artistId = primary.artistId ?: secondary.artistId,
            albumId = primary.albumId ?: secondary.albumId,
            durationSeconds = resolvedDuration,
            thumbnailUrl = resolvedThumb,
            isExplicit = primary.isExplicit || secondary.isExplicit,
            musicVideoType = resolvedMvt
        )
    }

    /**
     * Merges two Album [Playlist] instances with the same `playlistId`, preferring the subtitle
     * that contains a real artist name rather than only a release year or `"Album"`.
     */
    fun mergeDuplicateAlbums(primary: Playlist, secondary: Playlist): Playlist {
        val primaryClean = primary.cleanArtistSubtitle
        val secondaryClean = secondary.cleanArtistSubtitle
        val primaryHasArtist = primaryClean.isNotBlank() &&
            !primaryClean.equals("Album", ignoreCase = true) &&
            !YEAR_REGEX.matches(primaryClean)
        val secondaryHasArtist = secondaryClean.isNotBlank() &&
            !secondaryClean.equals("Album", ignoreCase = true) &&
            !YEAR_REGEX.matches(secondaryClean)

        val resolvedSubtitle = when {
            primaryHasArtist -> primary.subtitle
            secondaryHasArtist -> secondary.subtitle
            else -> primary.subtitle ?: secondary.subtitle
        }

        return primary.copy(
            subtitle = resolvedSubtitle,
            thumbnailUrl = primary.thumbnailUrl ?: secondary.thumbnailUrl,
            trackCount = primary.trackCount ?: secondary.trackCount,
            isExplicit = primary.isExplicit || secondary.isExplicit
        )
    }

    /**
     * Filters out low-subscriber duplicate artist stubs when an official high-audience artist
     * with the exact same name exists in the results list.
     */
    fun deduplicateOfficialArtists(artists: List<ArtistItem>): List<ArtistItem> {
        if (artists.size <= 1) return artists
        val maxAudienceByName = mutableMapOf<String, Double>()
        for (artist in artists) {
            val key = artist.name.trim().lowercase()
            val score = parseAudienceCountScore(artist.subtitle)
            val currentMax = maxAudienceByName[key] ?: -1.0
            if (score > currentMax) {
                maxAudienceByName[key] = score
            }
        }

        return artists.filter { artist ->
            val key = artist.name.trim().lowercase()
            val maxScore = maxAudienceByName[key] ?: 0.0
            val score = parseAudienceCountScore(artist.subtitle)
            // Keep if this is the top artist for that name, or if the top artist isn't 100x larger
            maxScore < 50_000.0 || score >= (maxScore / 100.0)
        }
    }

    private fun parseAudienceCountScore(subtitle: String?): Double {
        if (subtitle.isNullOrBlank()) return 0.0
        val match = AUDIENCE_VALUE_REGEX.find(subtitle) ?: return 0.0
        val base = match.groupValues.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull() ?: return 0.0
        val multiplier = when (match.groupValues.getOrNull(2)?.uppercase()) {
            "B" -> 1_000_000_000.0
            "M" -> 1_000_000.0
            "K" -> 1_000.0
            else -> 1.0
        }
        return base * multiplier
    }

    private val VIDEO_NOISE_TAG_REGEX = Regex(
        """\s*[\(\[][^\)\]]*(?:official\s+(?:music\s+)?video|official\s+audio|official\s+lyric|lyric\s+video|music\s+video|visualizer|audio\s+only|hq|hd|4k)[^\)\]]*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val SONG_KEY_NON_ALNUM = Regex("""[^a-z0-9\s]""")

    private fun normalizeSongDedupeKey(track: Track): Pair<String, String>? {
        val cleanedTitle = track.title
            .replace(VIDEO_NOISE_TAG_REGEX, "")
            .lowercase()
            .replace(SONG_KEY_NON_ALNUM, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val primaryArtist = track.cleanArtist
            .split(",", "&", "feat.", "ft.", "•", "×")
            .firstOrNull()
            ?.lowercase()
            ?.replace(SONG_KEY_NON_ALNUM, " ")
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            .orEmpty()
        if (cleanedTitle.isEmpty() || primaryArtist.isEmpty() || primaryArtist == "unknown artist") {
            return null
        }
        return cleanedTitle to primaryArtist
    }

    /**
     * Deduplicates `Songs` search results when YouTube Music returns both an `OMV` (music video)
     * and an `ATV` (official album audio) copy of the exact same song (e.g., `"godzilla eminem"`),
     * prioritizing and keeping the official `MUSIC_VIDEO_TYPE_ATV` entry.
     */
    fun deduplicateSongsPreferringOfficialAudio(tracks: List<Track>): List<Track> {
        if (tracks.size <= 1) return tracks
        val result = mutableListOf<Track>()
        // Maps (normalizedTitle, primaryArtist) -> index in result
        val indexBySongKey = mutableMapOf<Pair<String, String>, Int>()

        for (track in tracks) {
            val key = normalizeSongDedupeKey(track)
            if (key == null) {
                result.add(track)
                continue
            }
            val existingIdx = indexBySongKey[key]
            if (existingIdx == null) {
                indexBySongKey[key] = result.size
                result.add(track)
            } else {
                val existing = result[existingIdx]
                when {
                    // Replace non-ATV (e.g. OMV) with official ATV copy in-place
                    !existing.isOfficialAudio && track.isOfficialAudio -> {
                        result[existingIdx] = mergeDuplicateTracks(track, existing).copy(
                            videoId = track.videoId,
                            musicVideoType = Track.MUSIC_VIDEO_TYPE_ATV,
                            preserveOriginalVideo = false
                        )
                    }
                    // Already have ATV and new entry is non-ATV (OMV/UGC) -> merge missing metadata and drop OMV
                    existing.isOfficialAudio && !track.isOfficialAudio -> {
                        result[existingIdx] = mergeDuplicateTracks(existing, track).copy(
                            videoId = existing.videoId,
                            musicVideoType = Track.MUSIC_VIDEO_TYPE_ATV
                        )
                    }
                    // Both are ATV with distinct explicitness (Explicit vs Clean edition) -> keep both
                    existing.isOfficialAudio && track.isOfficialAudio && existing.isExplicit != track.isExplicit -> {
                        result.add(track)
                    }
                    // Duplicate same-type song -> merge metadata into existing
                    else -> {
                        result[existingIdx] = mergeDuplicateTracks(existing, track)
                    }
                }
            }
        }
        return result
    }

    /**
     * Finds a matching official `MUSIC_VIDEO_TYPE_ATV` track from [officialSongs] corresponding
     * to [candidate] (matched by normalized base title + primary artist), used to upgrade
     * Search `All -> Top result` cards directly to their official album audio counterpart.
     */
    fun findMatchingOfficialAudioTrack(candidate: Track, officialSongs: List<Track>): Track? {
        if (candidate.isOfficialAudio) return candidate
        val targetKey = normalizeSongDedupeKey(candidate) ?: return null
        return officialSongs.firstOrNull { song ->
            song.isOfficialAudio && normalizeSongDedupeKey(song) == targetKey
        }
    }

    private fun parseCardShelfResult(
        card: JsonObject,
        filterHint: SearchFilter?,
        onTopResult: (SearchTopResult) -> Unit,
        onArtist: (ArtistItem) -> Unit,
        onAlbum: (Playlist) -> Unit,
        onPlaylist: (Playlist) -> Unit,
        onSong: (Track) -> Unit,
        onVideo: (Track) -> Unit
    ) {
        val titleRuns = card["title"]?.jsonObject?.get("runs")?.jsonArray ?: return
        val title = joinRunsText(titleRuns) ?: return
        val subtitleRuns = card["subtitle"]?.jsonObject?.get("runs")?.jsonArray
        val subtitle = extractCleanSubtitleFromRuns(subtitleRuns, isAlbum = true)
            ?: joinRunsText(subtitleRuns)
        val thumbUrl = extractBestThumbnailUrl(card)
        val isExplicit = hasExplicitBadge(card)

        val firstTitleEndpoint = titleRuns.firstOrNull()
            ?.jsonObject?.get("navigationEndpoint")?.jsonObject
            ?: card["onTap"]?.jsonObject

        val browseEndpoint = firstTitleEndpoint?.get("browseEndpoint")?.jsonObject
        val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
        val pageType = extractPageType(browseEndpoint)

        var cardFallbackArtist: String? = null

        when {
            pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
                pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" -> {
                return
            }

            isArtistBrowse(browseId, pageType) && !browseId.isNullOrBlank() -> {
                cardFallbackArtist = title
                val rawSub = joinRunsText(subtitleRuns)
                if (rawSub?.startsWith("Profile", ignoreCase = true) != true) {
                    val artistItem = ArtistItem(
                        artistId = browseId.removePrefix("MPLA").trim(),
                        name = title,
                        subtitle = rawSub,
                        thumbnailUrl = thumbUrl
                    )
                    onTopResult(SearchTopResult.ArtistResult(artistItem))
                    onArtist(artistItem)
                }
            }

            isAlbumBrowse(browseId, pageType) && !browseId.isNullOrBlank() -> {
                val parsedAlbum = Playlist(
                    playlistId = browseId,
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumbUrl,
                    isAlbum = true,
                    isExplicit = isExplicit
                )
                cardFallbackArtist = parsedAlbum.cleanArtistSubtitle
                    .takeIf { !it.equals("Album", ignoreCase = true) && !YEAR_REGEX.matches(it) }
                onTopResult(SearchTopResult.AlbumResult(parsedAlbum))
                onAlbum(parsedAlbum)
            }

            isPlaylistBrowse(browseId, pageType) && !browseId.isNullOrBlank() -> {
                val parsedPlaylist = Playlist(
                    playlistId = browseId,
                    title = title,
                    subtitle = extractCleanSubtitleFromRuns(subtitleRuns, isAlbum = false) ?: subtitle,
                    thumbnailUrl = thumbUrl,
                    isAlbum = false,
                    isExplicit = false
                )
                onTopResult(SearchTopResult.PlaylistResult(parsedPlaylist))
                onPlaylist(parsedPlaylist)
            }

            else -> {
                val videoId = firstTitleEndpoint
                    ?.get("watchEndpoint")?.jsonObject
                    ?.get("videoId")?.jsonPrimitive?.contentOrNull
                    ?: card["onTap"]?.jsonObject
                        ?.get("watchEndpoint")?.jsonObject
                        ?.get("videoId")?.jsonPrimitive?.contentOrNull

                if (!videoId.isNullOrBlank() && !isPodcastOrEpisodeRenderer(card)) {
                    var artist: String? = null
                    var artistId: String? = null
                    var album: String? = null
                    var albumId: String? = null
                    var durationSeconds: Int? = null
                    val fallbackTokens = mutableListOf<String>()

                    if (subtitleRuns != null) {
                        for (run in subtitleRuns) {
                            val runObj = run.jsonObject
                            val rawText = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                            val runBrowse = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                            val runBrowseId = runBrowse?.get("browseId")?.jsonPrimitive?.contentOrNull
                            val runPageType = extractPageType(runBrowse)

                            val tokens = rawText.split("•", "·")
                                .map {
                                    it.trim()
                                        .removePrefix("Explicit ")
                                        .removePrefix("E ")
                                        .removePrefix("🅴 ")
                                        .trim()
                                }
                                .filter { it.isNotEmpty() }

                            for (token in tokens) {
                                if (isIgnoredMetadataToken(token)) continue
                                if (DURATION_REGEX.matches(token)) {
                                    durationSeconds = parseDurationSeconds(token)
                                    continue
                                }
                                when {
                                    isArtistBrowse(runBrowseId, runPageType) -> {
                                        if (artist == null) artist = token else if (!artist.contains(token)) artist += ", $token"
                                        if (artistId == null && !runBrowseId.isNullOrBlank()) {
                                            artistId = runBrowseId
                                        }
                                    }
                                    isAlbumBrowse(runBrowseId, runPageType) -> {
                                        if (album == null) album = token
                                        if (albumId == null && !runBrowseId.isNullOrBlank()) {
                                            albumId = runBrowseId
                                        }
                                    }
                                    !YEAR_REGEX.matches(token) && !COUNT_SUFFIX_REGEX.matches(token) -> {
                                        fallbackTokens.add(token)
                                    }
                                }
                            }
                        }
                    }

                    val resolvedArtist = artist ?: fallbackTokens.firstOrNull() ?: "Unknown Artist"
                    cardFallbackArtist = resolvedArtist.takeIf { !it.equals("Unknown Artist", ignoreCase = true) }
                    val isVideoCard = isVideoSearchResultRenderer(card, shelfTitle = null, filterHint = filterHint)
                    val detectedMvt = extractMusicVideoType(card)
                    // Ensure Top Result song cards without an explicit ATV tag route through strict OMV -> ATV resolution
                    val effectiveMvt = when {
                        detectedMvt == Track.MUSIC_VIDEO_TYPE_ATV -> detectedMvt
                        detectedMvt != null -> detectedMvt
                        isVideoCard || albumId.isNullOrBlank() -> Track.MUSIC_VIDEO_TYPE_OMV
                        else -> null
                    }
                    val track = Track(
                        videoId = videoId,
                        title = title,
                        artist = resolvedArtist,
                        album = album ?: fallbackTokens.getOrNull(1),
                        artistId = artistId,
                        albumId = albumId,
                        durationSeconds = durationSeconds,
                        thumbnailUrl = thumbUrl,
                        isExplicit = isExplicit,
                        musicVideoType = effectiveMvt,
                        preserveOriginalVideo = false
                    )
                    onTopResult(
                        SearchTopResult.TrackResult(
                            track = track,
                            typeLabel = if (isVideoCard) "Video" else "Song"
                        )
                    )
                    if (isVideoCard) {
                        onVideo(track.copy(preserveOriginalVideo = true))
                        // When the Top Result card is an official artist track (e.g. Drake - Hotline Bling),
                        // also include it in Songs so it appears at the top of the Songs section.
                        if (!artistId.isNullOrBlank() || filterHint == SearchFilter.SONGS) {
                            onSong(track)
                        }
                    } else {
                        onSong(track)
                    }
                }
            }
        }

        // Parse sub-items inside musicCardShelfRenderer.contents with cardFallbackArtist context
        val cardContents = card["contents"]?.jsonArray ?: return
        for (subElement in cardContents) {
            val subObj = subElement as? JsonObject ?: continue
            val subRenderer = subObj["musicResponsiveListItemRenderer"]?.jsonObject ?: continue
            if (isPodcastOrEpisodeRenderer(subRenderer)) continue

            val subBrowse = extractBrowseEndpoint(subRenderer)
            val subBrowseId = subBrowse?.get("browseId")?.jsonPrimitive?.contentOrNull
            val subPageType = extractPageType(subBrowse)

            when {
                isArtistBrowse(subBrowseId, subPageType) -> {
                    parseResponsiveArtistItem(subRenderer)?.let(onArtist)
                }
                isAlbumBrowse(subBrowseId, subPageType) -> {
                    parseResponsivePlaylistItem(
                        renderer = subRenderer,
                        isAlbum = true,
                        fallbackArtist = cardFallbackArtist
                    )?.let(onAlbum)
                }
                isPlaylistBrowse(subBrowseId, subPageType) -> {
                    parseResponsivePlaylistItem(
                        renderer = subRenderer,
                        isAlbum = false
                    )?.let(onPlaylist)
                }
                else -> {
                    val isVideoSub = isVideoSearchResultRenderer(
                        renderer = subRenderer,
                        shelfTitle = null,
                        filterHint = filterHint
                    )
                    parseResponsiveListItem(
                        renderer = subRenderer,
                        fallbackArtist = cardFallbackArtist,
                        preserveViewsInAlbumForVideo = isVideoSub
                    )?.let { subTrack ->
                        if (isVideoSub) onVideo(subTrack) else onSong(subTrack)
                    }
                }
            }
        }
    }

    /**
     * Parses a `/youtubei/v1/browse` response for an Album (`MPREb_...` or `OLAK5uy_...`)
     * into a complete [AlbumPage] with high-res cover art, metadata, and ordered tracklist.
     */
    fun parseAlbumPage(
        albumId: String,
        root: JsonObject,
        fallbackAlbum: Playlist? = null
    ): AlbumPage {
        val isPodcastShow = isPodcastShowBrowse(albumId, null)
        val isPlaylist = (fallbackAlbum != null && !fallbackAlbum.isAlbum) ||
            isPlaylistBrowse(albumId, null) ||
            isPodcastShow

        var headerObj: JsonObject? = null
        fun findHeader(node: JsonElement?) {
            if (headerObj != null) return
            when (node) {
                is JsonObject -> {
                    val candidate = node["musicResponsiveHeaderRenderer"]?.jsonObject
                        ?: node["musicDetailHeaderRenderer"]?.jsonObject
                    if (candidate != null) {
                        headerObj = candidate
                        return
                    }
                    node.values.forEach(::findHeader)
                }
                is JsonArray -> node.forEach(::findHeader)
                else -> Unit
            }
        }
        findHeader(root)

        val title = headerObj?.get("title")?.jsonObject?.get("runs")?.jsonArray
            ?.let(::joinRunsText)
            ?: fallbackAlbum?.title
            ?: when {
                isPodcastShow -> "Podcast"
                isPlaylist -> "Playlist"
                else -> "Album"
            }

        val straplineRuns = headerObj?.get("straplineTextOne")?.jsonObject?.get("runs")?.jsonArray
        val subtitleRuns = headerObj?.get("subtitle")?.jsonObject?.get("runs")?.jsonArray
        val secondSubtitleRuns = headerObj?.get("secondSubtitle")?.jsonObject?.get("runs")?.jsonArray

        var artistName: String? = null
        var artistId: String? = null
        val parsedArtists = mutableListOf<ArtistItem>()
        val seenArtistIds = HashSet<String>()

        if (straplineRuns != null) {
            artistName = extractCleanSubtitleFromRuns(straplineRuns, isAlbum = !isPlaylist)
                ?: joinRunsText(straplineRuns)
            for (run in straplineRuns) {
                val runObj = run.jsonObject
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val browseEndpoint = runObj["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject
                val id = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                if (!id.isNullOrBlank()) {
                    if (artistId == null) artistId = id
                    if (text.isNotBlank() && !isIgnoredMetadataToken(text) && seenArtistIds.add(id)) {
                        parsedArtists.add(ArtistItem(artistId = id, name = text))
                    }
                }
            }
        }

        if (parsedArtists.isEmpty() && subtitleRuns != null) {
            for (run in subtitleRuns) {
                val runObj = run.jsonObject
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                if (isIgnoredMetadataToken(text)) continue
                val browseEndpoint = runObj["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject
                val bId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pType = extractPageType(browseEndpoint)
                if (!bId.isNullOrBlank() && isArtistBrowse(bId, pType)) {
                    if (artistId == null) artistId = bId
                    if (seenArtistIds.add(bId)) {
                        parsedArtists.add(ArtistItem(artistId = bId, name = text))
                    }
                }
            }
            if (artistName.isNullOrBlank() && parsedArtists.isNotEmpty()) {
                artistName = parsedArtists.joinToString(", ") { it.name }
            }
        }

        val yearOrSubtitle = joinRunsText(subtitleRuns) ?: fallbackAlbum?.subtitle
        val secondSubtitle = joinRunsText(secondSubtitleRuns)

        val description = headerObj?.get("description")?.jsonObject
            ?.get("musicDescriptionShelfRenderer")?.jsonObject
            ?.get("description")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.let(::joinRunsText)
            ?: headerObj?.get("description")?.jsonObject
                ?.get("runs")?.jsonArray
                ?.let(::joinRunsText)

        val headerThumb = headerObj?.let(::extractBestThumbnailUrl)
            ?: extractHeaderThumbnailUrl(root)
            ?: fallbackAlbum?.highResThumbnailUrl

        val resolvedArtist = artistName
            ?.takeIf { it.isNotBlank() && !isIgnoredMetadataToken(it) && !COUNT_SUFFIX_REGEX.matches(it.trim()) }
            ?: fallbackAlbum?.cleanArtistSubtitle
                ?.takeIf { it.isNotBlank() && !isIgnoredMetadataToken(it) && !COUNT_SUFFIX_REGEX.matches(it.trim()) }
            ?: if (isPlaylist) "" else "Unknown Artist"

        val parsedTracks = parseBrowseTracks(
            root = root,
            fallbackArtist = when {
                isPodcastShow -> resolvedArtist.ifBlank { title }
                isPlaylist -> null
                else -> resolvedArtist
            },
            fallbackAlbum = when {
                isPodcastShow -> title
                isPlaylist -> null
                else -> title
            },
            fallbackAlbumId = when {
                isPodcastShow -> albumId
                !isPlaylist && albumId.startsWith("MPREb_") -> albumId
                else -> null
            },
            fallbackThumbnailUrl = headerThumb,
            allowPodcastEpisodes = isPodcastShow
        )

        val orderedTracks = if (isPodcastShow) {
            parsedTracks.map { ep ->
                ep.copy(
                    artist = ep.artist.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                        ?: resolvedArtist.ifBlank { title },
                    album = ep.album ?: title,
                    albumId = ep.albumId ?: albumId,
                    musicVideoType = Track.MUSIC_VIDEO_TYPE_PODCAST_EPISODE,
                    preserveOriginalVideo = true
                )
            }
        } else {
            parsedTracks
        }

        val isAlbumExplicit = if (isPlaylist) {
            false
        } else {
            hasExplicitBadge(headerObj) ||
                (fallbackAlbum?.isExplicit == true) ||
                orderedTracks.any { it.isExplicit }
        }

        // Extract audioPlaylistId (OLAK5uy_...) and add/remove library feedback tokens for server sync
        val (audioPlaylistId, addToken, removeToken) = extractAlbumLibrarySyncMeta(
            headerObj = headerObj,
            root = root
        )

        // Parse YouTube Music's "Other versions" shelf (Deluxe, Refill, Clean, Explicit editions)
        val otherVersions = if (isPlaylist) {
            emptyList()
        } else {
            parseOtherVersionsShelf(
                root = root,
                currentAlbumId = albumId,
                fallbackArtist = resolvedArtist
            )
        }

        return AlbumPage(
            albumId = albumId,
            title = title,
            artistName = resolvedArtist,
            artistId = artistId,
            artists = parsedArtists,
            yearOrSubtitle = yearOrSubtitle,
            secondSubtitle = secondSubtitle,
            description = description,
            thumbnailUrl = headerThumb,
            isExplicit = isAlbumExplicit,
            isPlaylist = isPlaylist,
            audioPlaylistId = audioPlaylistId,
            addToLibraryFeedbackToken = addToken,
            removeFromLibraryFeedbackToken = removeToken,
            tracks = orderedTracks,
            otherVersions = otherVersions
        )
    }

    private fun extractAlbumLibrarySyncMeta(
        headerObj: JsonObject?,
        root: JsonObject
    ): Triple<String?, String?, String?> {
        var audioPlaylistId: String? = null
        var addFeedbackToken: String? = null
        var removeFeedbackToken: String? = null

        fun inspectToggleRenderer(toggle: JsonObject) {
            val defaultIcon = toggle["defaultIcon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
            val toggledIcon = toggle["toggledIcon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
            val isLibraryToggle = defaultIcon in setOf("BOOKMARK_BORDER", "BOOKMARK", "LIBRARY_ADD", "LIBRARY_SAVED", "LIBRARY_REMOVE") ||
                toggledIcon in setOf("BOOKMARK_BORDER", "BOOKMARK", "LIBRARY_ADD", "LIBRARY_SAVED", "LIBRARY_REMOVE")
            if (!isLibraryToggle) return

            val defaultEndpoint = toggle["defaultServiceEndpoint"]?.jsonObject
            val toggledEndpoint = toggle["toggledServiceEndpoint"]?.jsonObject

            val defaultLikeId = defaultEndpoint?.get("likeEndpoint")?.jsonObject
                ?.get("target")?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("OLAK5uy_") }
            val toggledLikeId = toggledEndpoint?.get("likeEndpoint")?.jsonObject
                ?.get("target")?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("OLAK5uy_") }
            if (audioPlaylistId == null) {
                audioPlaylistId = defaultLikeId ?: toggledLikeId
            }

            val defaultFb = defaultEndpoint?.get("feedbackEndpoint")?.jsonObject
                ?.get("feedbackToken")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
            val toggledFb = toggledEndpoint?.get("feedbackEndpoint")?.jsonObject
                ?.get("feedbackToken")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }

            val defaultIsRemove = defaultIcon in setOf("BOOKMARK", "LIBRARY_SAVED", "LIBRARY_REMOVE")
            if (defaultIsRemove) {
                if (removeFeedbackToken == null) removeFeedbackToken = defaultFb
                if (addFeedbackToken == null) addFeedbackToken = toggledFb
            } else {
                if (addFeedbackToken == null) addFeedbackToken = defaultFb
                if (removeFeedbackToken == null) removeFeedbackToken = toggledFb
            }
        }

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["toggleButtonRenderer"]?.jsonObject?.let(::inspectToggleRenderer)
                    node["toggleMenuServiceItemRenderer"]?.jsonObject?.let(::inspectToggleRenderer)

                    if (audioPlaylistId == null) {
                        val watchPl = node["watchPlaylistEndpoint"]?.jsonObject
                            ?.get("playlistId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("OLAK5uy_") }
                        val watchEpPl = node["watchEndpoint"]?.jsonObject
                            ?.get("playlistId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("OLAK5uy_") }
                        val queuePl = node["queueTarget"]?.jsonObject
                            ?.get("playlistId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("OLAK5uy_") }
                        val likePl = node["likeEndpoint"]?.jsonObject
                            ?.get("target")?.jsonObject?.get("playlistId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("OLAK5uy_") }
                        audioPlaylistId = watchPl ?: likePl ?: queuePl ?: watchEpPl
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(headerObj)
        if (audioPlaylistId == null || (addFeedbackToken == null && removeFeedbackToken == null)) {
            visit(root["contents"])
        }
        return Triple(audioPlaylistId, addFeedbackToken, removeFeedbackToken)
    }

    private fun parseOtherVersionsShelf(
        root: JsonObject,
        currentAlbumId: String,
        fallbackArtist: String?
    ): List<Playlist> {
        val versions = mutableListOf<Playlist>()
        val seenIds = mutableSetOf(currentAlbumId)

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["musicCarouselShelfRenderer"]?.jsonObject?.let { carousel ->
                        val (title, _) = extractCarouselHeaderTitleAndStrapline(carousel)
                        if (title?.contains("other version", ignoreCase = true) == true) {
                            val contents = carousel["contents"]?.jsonArray ?: JsonArray(emptyList())
                            for (item in contents) {
                                val twoRow = (item as? JsonObject)
                                    ?.get("musicTwoRowItemRenderer")?.jsonObject
                                    ?: continue
                                val parsed = parseTwoRowPlaylistItem(
                                    renderer = twoRow,
                                    isAlbum = true,
                                    fallbackArtist = fallbackArtist
                                )
                                if (parsed != null && seenIds.add(parsed.playlistId)) {
                                    versions.add(parsed.copy(isAlbum = true))
                                }
                            }
                            return
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root["contents"])
        return versions
    }

    /**
     * Parses a `/youtubei/v1/browse` response for an Artist (`UC...`) into an [ArtistPage]
     * containing the artist banner, bio, subscriber count, top songs, and discography.
     */
    fun parseArtistPage(
        artistId: String,
        root: JsonObject,
        fallbackArtist: ArtistItem? = null
    ): ArtistPage {
        val headerObj = root["header"]?.jsonObject?.let { header ->
            header["musicImmersiveHeaderRenderer"]?.jsonObject
                ?: header["musicVisualHeaderRenderer"]?.jsonObject
                ?: header["musicHeaderRenderer"]?.jsonObject
                ?: header["musicResponsiveHeaderRenderer"]?.jsonObject
        }

        val name = headerObj?.get("title")?.jsonObject?.get("runs")?.jsonArray
            ?.let(::joinRunsText)
            ?: fallbackArtist?.name
            ?: "Artist"

        val description = headerObj?.get("description")?.jsonObject?.get("runs")?.jsonArray
            ?.let(::joinRunsText)

        val monthlyListenersText = headerObj?.get("monthlyListenerCount")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.let(::joinRunsText)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackArtist?.subtitle
                ?.trim()
                ?.takeIf {
                    it.contains("monthly", ignoreCase = true) ||
                        it.contains("listener", ignoreCase = true) ||
                        it.contains("audience", ignoreCase = true)
                }

        val subRenderer = headerObj?.get("subscriptionButton")?.jsonObject
            ?.get("subscribeButtonRenderer")?.jsonObject
        val rawSubscriberText = (
            subRenderer?.get("subscriberCountText")?.jsonObject?.get("runs")?.jsonArray
                ?: subRenderer?.get("longSubscriberCountText")?.jsonObject?.get("runs")?.jsonArray
                ?: subRenderer?.get("shortSubscriberCountText")?.jsonObject?.get("runs")?.jsonArray
            )?.let(::joinRunsText)
            ?: fallbackArtist?.subtitle?.takeIf {
                !it.contains("monthly", ignoreCase = true) &&
                    !it.contains("listener", ignoreCase = true) &&
                    !it.contains("audience", ignoreCase = true)
            }
        val subscriberCountText = formatSubscriberCount(rawSubscriberText)

        val bannerUrl = headerObj?.let(::extractBestThumbnailUrl)
            ?: headerObj?.get("foregroundThumbnail")?.jsonObject
                ?.get("musicThumbnailRenderer")?.jsonObject
                ?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
                ?.let { ThumbnailUtils.toHighResUrl(selectLargestThumbnailUrl(it), 1080) }
            ?: fallbackArtist?.highResThumbnailUrl

        val topSongs = mutableListOf<Track>()
        val seenSongIds = mutableSetOf<String>()

        val albums = mutableListOf<Playlist>()
        val singlesAndEps = mutableListOf<Playlist>()
        val seenAlbumIds = mutableSetOf<String>()
        var albumsBrowseId: String? = null
        var albumsParams: String? = null
        var singlesBrowseId: String? = null
        var singlesParams: String? = null
        var topSongsBrowseId: String? = null
        var topSongsParams: String? = null
        val similarArtists = mutableListOf<ArtistItem>()
        val seenSimilarArtistIds = mutableSetOf<String>()
        val normalizedSelfId = artistId.removePrefix("MPLA")

        fun visitSection(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["musicShelfRenderer"]?.jsonObject?.let { shelf ->
                        val items = extractAllResponsiveTrackItems(
                            element = shelf["contents"],
                            fallbackArtist = name
                        )
                        for (track in items) {
                            if (seenSongIds.add(track.videoId)) {
                                topSongs.add(track)
                            }
                        }
                        if (topSongsBrowseId == null) {
                            val songsEp = shelf["bottomEndpoint"]?.jsonObject
                                ?.get("browseEndpoint")?.jsonObject
                                ?: shelf["title"]?.jsonObject
                                    ?.get("runs")?.jsonArray
                                    ?.firstOrNull()?.jsonObject
                                    ?.get("navigationEndpoint")?.jsonObject
                                    ?.get("browseEndpoint")?.jsonObject
                            val bid = songsEp?.get("browseId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                            if (bid != null) {
                                topSongsBrowseId = bid
                                topSongsParams = songsEp["params"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                            }
                        }
                    }

                    node["musicCarouselShelfRenderer"]?.jsonObject?.let { carousel ->
                        val headerRenderer = carousel["header"]?.jsonObject
                            ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                        val sectionTitle = headerRenderer
                            ?.get("title")?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                            .orEmpty()

                        val moreBrowseEndpoint = headerRenderer
                            ?.get("moreContentButton")?.jsonObject
                            ?.get("buttonRenderer")?.jsonObject
                            ?.get("navigationEndpoint")?.jsonObject
                            ?.get("browseEndpoint")?.jsonObject
                            ?: headerRenderer?.get("title")?.jsonObject
                                ?.get("runs")?.jsonArray
                                ?.firstOrNull()?.jsonObject
                                ?.get("navigationEndpoint")?.jsonObject
                                ?.get("browseEndpoint")?.jsonObject
                            ?: carousel["bottomEndpoint"]?.jsonObject
                                ?.get("browseEndpoint")?.jsonObject
                        val moreBrowseId = moreBrowseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                        val moreParams = moreBrowseEndpoint
                            ?.get("params")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }

                        val isSinglesSection = sectionTitle.contains("Single", ignoreCase = true) ||
                            sectionTitle.contains("EP", ignoreCase = true)
                        val isAlbumsSection = sectionTitle.contains("Album", ignoreCase = true) && !isSinglesSection
                        val isSimilarArtistsSection = sectionTitle.contains("Fans", ignoreCase = true) ||
                            sectionTitle.contains("Similar", ignoreCase = true) ||
                            sectionTitle.contains("Related", ignoreCase = true)

                        var addedAlbumsCount = 0
                        var addedSinglesCount = 0

                        val contents = carousel["contents"]?.jsonArray ?: JsonArray(emptyList())
                        for (item in contents) {
                            val itemObj = item as? JsonObject ?: continue
                            val twoRow = itemObj["musicTwoRowItemRenderer"]?.jsonObject
                            if (twoRow != null) {
                                val browseEndpoint = extractBrowseEndpoint(twoRow)
                                val browseId = browseEndpoint
                                    ?.get("browseId")?.jsonPrimitive?.contentOrNull
                                val pageType = extractPageType(browseEndpoint)

                                if (isAlbumBrowse(browseId, pageType)) {
                                    val rawSub = twoRow["subtitle"]?.jsonObject
                                        ?.get("runs")?.jsonArray
                                        ?.let(::joinRunsText)
                                        .orEmpty()
                                    val parsed = parseTwoRowPlaylistItem(
                                        renderer = twoRow,
                                        isAlbum = true,
                                        fallbackArtist = name
                                    )
                                    if (parsed != null && seenAlbumIds.add(parsed.playlistId)) {
                                        val isSingleOrEp = isSinglesSection ||
                                            rawSub.contains("Single", ignoreCase = true) ||
                                            rawSub.contains("EP", ignoreCase = true)
                                        if (isSingleOrEp) {
                                            singlesAndEps.add(parsed)
                                            addedSinglesCount++
                                        } else {
                                            albums.add(parsed)
                                            addedAlbumsCount++
                                        }
                                    }
                                } else if (isArtistBrowse(browseId, pageType) || isSimilarArtistsSection) {
                                    val parsedArtist = parseTwoRowArtistItem(twoRow)
                                    val canonicalId = parsedArtist?.artistId?.removePrefix("MPLA")
                                    if (parsedArtist != null &&
                                        !canonicalId.isNullOrBlank() &&
                                        canonicalId != normalizedSelfId &&
                                        seenSimilarArtistIds.add(canonicalId)
                                    ) {
                                        similarArtists.add(parsedArtist)
                                    }
                                }
                            }
                        }

                        if (moreBrowseId != null) {
                            if (isSinglesSection || (addedSinglesCount > 0 && addedAlbumsCount == 0)) {
                                if (singlesBrowseId == null) {
                                    singlesBrowseId = moreBrowseId
                                    singlesParams = moreParams
                                }
                            } else if (isAlbumsSection || (addedAlbumsCount > 0 && addedSinglesCount == 0)) {
                                if (albumsBrowseId == null) {
                                    albumsBrowseId = moreBrowseId
                                    albumsParams = moreParams
                                }
                            }
                        }
                    }

                    node.values.forEach(::visitSection)
                }
                is JsonArray -> node.forEach(::visitSection)
                else -> Unit
            }
        }

        visitSection(root["contents"])

        return ArtistPage(
            artistId = artistId,
            name = name,
            description = description,
            monthlyListenersText = monthlyListenersText,
            subscriberCountText = subscriberCountText,
            bannerUrl = bannerUrl,
            topSongs = topSongs,
            albums = albums,
            singlesAndEps = singlesAndEps,
            albumsBrowseId = albumsBrowseId,
            albumsParams = albumsParams,
            singlesBrowseId = singlesBrowseId,
            singlesParams = singlesParams,
            topSongsBrowseId = topSongsBrowseId,
            topSongsParams = topSongsParams,
            similarArtists = similarArtists
        )
    }

    /**
     * Parses a full artist discography browse page (or continuation page) returned when tapping
     * "Show all" on an artist's Albums or Singles & EPs section, returning `(releases, nextContinuationToken)`.
     */
    fun parseArtistDiscographyBrowse(
        root: JsonObject,
        fallbackArtist: String? = null
    ): Pair<List<Playlist>, String?> {
        val releases = mutableListOf<Playlist>()
        val seenIds = mutableSetOf<String>()
        var nextContinuation: String? = null

        fun visit(element: JsonElement?) {
            when (element) {
                is JsonObject -> {
                    element["musicTwoRowItemRenderer"]?.jsonObject?.let { twoRow ->
                        val browseEndpoint = extractBrowseEndpoint(twoRow)
                        val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(browseEndpoint)
                        if (isAlbumBrowse(browseId, pageType)) {
                            parseTwoRowPlaylistItem(
                                renderer = twoRow,
                                isAlbum = true,
                                fallbackArtist = fallbackArtist
                            )?.let { item ->
                                if (seenIds.add(item.playlistId)) {
                                    releases.add(item)
                                }
                            }
                        }
                    }
                    element["musicResponsiveListItemRenderer"]?.jsonObject?.let { row ->
                        val browseEndpoint = extractBrowseEndpoint(row)
                        val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(browseEndpoint)
                        if (isAlbumBrowse(browseId, pageType)) {
                            parseResponsivePlaylistItem(row, isAlbum = true)?.let { item ->
                                if (seenIds.add(item.playlistId)) {
                                    releases.add(item)
                                }
                            }
                        }
                    }
                    if (nextContinuation == null) {
                        nextContinuation = element["nextContinuationData"]?.jsonObject
                            ?.get("continuation")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                            ?: element["continuationItemRenderer"]?.jsonObject
                                ?.get("continuationEndpoint")?.jsonObject
                                ?.get("continuationCommand")?.jsonObject
                                ?.get("token")?.jsonPrimitive?.contentOrNull
                                ?.takeIf { it.isNotBlank() }
                    }
                    element.values.forEach(::visit)
                }
                is JsonArray -> element.forEach(::visit)
                else -> Unit
            }
        }

        visit(root["contents"])
        visit(root["continuationContents"])
        visit(root["onResponseReceivedActions"])
        return releases to nextContinuation
    }

    /**
     * Extracts a list of playable [Track] items from a `/youtubei/v1/browse` response
     * (Liked Songs `FEmusic_liked_videos`, `VLLM`, `LM`, Playlist `VL...`, or Album `MPREb_...`),
     * including continuation responses.
     */
    fun parseBrowseTracks(
        root: JsonObject,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackAlbumId: String? = null,
        fallbackThumbnailUrl: String? = null,
        allowPodcastEpisodes: Boolean = false
    ): List<Track> {
        val headerArtist = fallbackArtist ?: extractHeaderSubtitleArtist(root)
        val headerAlbum = fallbackAlbum ?: extractHeaderTitle(root)
        val headerThumb = fallbackThumbnailUrl ?: extractHeaderThumbnailUrl(root)

        val tracks = mutableListOf<Track>()
        val seenIds = mutableSetOf<String>()

        for (item in extractAllResponsiveTrackItems(
            element = root["contents"],
            fallbackArtist = headerArtist,
            fallbackAlbum = headerAlbum,
            fallbackAlbumId = fallbackAlbumId,
            fallbackThumbnailUrl = headerThumb,
            allowPodcastEpisodes = allowPodcastEpisodes
        )) {
            if (seenIds.add(item.videoId)) tracks.add(item)
        }
        for (item in extractAllResponsiveTrackItems(
            element = root["continuationContents"],
            fallbackArtist = headerArtist,
            fallbackAlbum = headerAlbum,
            fallbackAlbumId = fallbackAlbumId,
            fallbackThumbnailUrl = headerThumb,
            allowPodcastEpisodes = allowPodcastEpisodes
        )) {
            if (seenIds.add(item.videoId)) tracks.add(item)
        }
        for (item in extractAllResponsiveTrackItems(
            element = root["onResponseReceivedActions"],
            fallbackArtist = headerArtist,
            fallbackAlbum = headerAlbum,
            fallbackAlbumId = fallbackAlbumId,
            fallbackThumbnailUrl = headerThumb,
            allowPodcastEpisodes = allowPodcastEpisodes
        )) {
            if (seenIds.add(item.videoId)) tracks.add(item)
        }
        return tracks
    }

    /**
     * Extracts a list of [Playlist] (or saved Album) items from `/youtubei/v1/browse`
     * (`FEmusic_liked_playlists`, `FEmusic_liked_albums`, `FEmusic_library_landing`, etc.).
     */
    fun parseBrowsePlaylists(root: JsonObject, isAlbum: Boolean): List<Playlist> {
        val playlists = mutableListOf<Playlist>()
        val seenIds = mutableSetOf<String>()

        fun shouldInclude(item: Playlist, pageType: String?): Boolean {
            if (item.playlistId in IGNORED_PLAYLIST_BROWSE_IDS) return false
            if (item.playlistId.startsWith("UC") ||
                pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
                pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL"
            ) {
                return false
            }
            return if (isAlbum) {
                isAlbumBrowse(item.playlistId, pageType) &&
                    !isPlaylistBrowse(item.playlistId, pageType)
            } else {
                isPlaylistBrowse(item.playlistId, pageType) &&
                    !isAlbumBrowse(item.playlistId, pageType)
            }
        }

        fun visit(element: JsonElement?) {
            when (element) {
                is JsonObject -> {
                    element["musicTwoRowItemRenderer"]?.jsonObject?.let { renderer ->
                        val pageType = extractPageType(extractBrowseEndpoint(renderer))
                        parseTwoRowPlaylistItem(renderer, isAlbum)?.let { item ->
                            if (shouldInclude(item, pageType) && seenIds.add(item.playlistId)) {
                                playlists.add(item.copy(isAlbum = isAlbum))
                            }
                        }
                    }
                    element["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        val pageType = extractPageType(extractBrowseEndpoint(renderer))
                        parseResponsivePlaylistItem(renderer, isAlbum)?.let { item ->
                            if (shouldInclude(item, pageType) && seenIds.add(item.playlistId)) {
                                playlists.add(item.copy(isAlbum = isAlbum))
                            }
                        }
                    }
                    element.values.forEach(::visit)
                }
                is JsonArray -> element.forEach(::visit)
                else -> Unit
            }
        }

        visit(root["contents"])
        visit(root["continuationContents"])
        return playlists
    }

    private fun extractBrowseEndpoint(renderer: JsonObject): JsonObject? {
        renderer["navigationEndpoint"]
            ?.jsonObject?.get("browseEndpoint")?.jsonObject
            ?.let { return it }

        renderer["title"]
            ?.jsonObject?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("navigationEndpoint")?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.let { return it }

        renderer["flexColumns"]?.jsonArray
            ?.getOrNull(0)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.jsonObject
            ?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("navigationEndpoint")?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.let { return it }

        return null
    }

    private fun extractCleanSubtitleFromRuns(
        runs: JsonArray?,
        isAlbum: Boolean,
        fallbackArtist: String? = null
    ): String? {
        if ((runs == null || runs.isEmpty()) && fallbackArtist.isNullOrBlank()) return null
        var linkedArtists: String? = null
        val cleanTokens = mutableListOf<String>()

        if (runs != null) {
            for (run in runs) {
                val runObj = run.jsonObject
                val rawText = runObj["text"]?.jsonPrimitive?.contentOrNull ?: continue
                val parts = rawText.split("•", "·")
                    .map {
                        it.trim()
                            .removePrefix("Explicit ")
                            .removePrefix("E ")
                            .removePrefix("🅴 ")
                            .trim()
                    }
                    .filter { it.isNotEmpty() }

                val browseEndpoint = runObj["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject
                val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pageType = extractPageType(browseEndpoint)

                for (token in parts) {
                    if (isIgnoredMetadataToken(token)) continue
                    if (DURATION_REGEX.matches(token)) continue

                    if (isArtistBrowse(browseId, pageType)) {
                        if (linkedArtists == null) {
                            linkedArtists = token
                        } else if (!linkedArtists.contains(token)) {
                            linkedArtists += ", $token"
                        }
                    }
                    cleanTokens.add(token)
                }
            }
        }

        return if (isAlbum) {
            val resolvedArtist = linkedArtists
                ?: cleanTokens.firstOrNull { !YEAR_REGEX.matches(it) && !COUNT_SUFFIX_REGEX.matches(it) }
                ?: fallbackArtist?.takeIf { it.isNotBlank() && !isIgnoredMetadataToken(it) }
            val yearToken = cleanTokens.firstOrNull { YEAR_REGEX.matches(it) }
            when {
                !resolvedArtist.isNullOrBlank() && !yearToken.isNullOrBlank() && !resolvedArtist.contains(yearToken) -> {
                    "$resolvedArtist • $yearToken"
                }
                !resolvedArtist.isNullOrBlank() -> resolvedArtist
                else -> cleanTokens.firstOrNull()
            }
        } else {
            cleanTokens.distinct().joinToString(" • ").takeIf { it.isNotEmpty() }
        }
    }

    private fun isUnofficialProfileSubtitle(subtitle: String?): Boolean {
        val trimmed = subtitle?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val firstPart = trimmed.split("•", "·").firstOrNull()?.trim().orEmpty()
        return firstPart.equals("Profile", ignoreCase = true) ||
            firstPart.equals("Channel", ignoreCase = true) ||
            firstPart.startsWith("@")
    }

    private fun resolveCanonicalArtistBrowseId(renderer: JsonObject, rawBrowseId: String): String? {
        val menuItems = renderer["menu"]
            ?.jsonObject?.get("menuRenderer")
            ?.jsonObject?.get("items")?.jsonArray
        if (menuItems != null) {
            for (item in menuItems) {
                val navBrowse = item.jsonObject["menuNavigationItemRenderer"]
                    ?.jsonObject?.get("navigationEndpoint")
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject
                val menuBrowseId = navBrowse?.get("browseId")?.jsonPrimitive?.contentOrNull
                val menuPageType = extractPageType(navBrowse)
                if (!menuBrowseId.isNullOrBlank() &&
                    menuBrowseId.startsWith("UC") &&
                    menuPageType == "MUSIC_PAGE_TYPE_ARTIST"
                ) {
                    return menuBrowseId
                }
            }
        }
        val stripped = rawBrowseId.removePrefix("MPLA").trim()
        return stripped.takeIf { it.startsWith("UC") || !rawBrowseId.startsWith("MPLA") }
    }

    private fun parseResponsiveArtistItem(renderer: JsonObject): ArtistItem? {
        val browseEndpoint = extractBrowseEndpoint(renderer) ?: return null
        val pageType = extractPageType(browseEndpoint)
        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") return null

        val rawBrowseId = browseEndpoint["browseId"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val browseId = resolveCanonicalArtistBrowseId(renderer, rawBrowseId) ?: return null

        val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null
        val name = flexColumns.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitle = flexColumns.getOrNull(1)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)

        if (isUnofficialProfileSubtitle(subtitle)) return null

        return ArtistItem(
            artistId = browseId,
            name = name,
            subtitle = subtitle,
            thumbnailUrl = extractBestThumbnailUrl(renderer)
        )
    }

    private fun parseTwoRowArtistItem(renderer: JsonObject): ArtistItem? {
        val browseEndpoint = extractBrowseEndpoint(renderer) ?: return null
        val pageType = extractPageType(browseEndpoint)
        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") return null

        val rawBrowseId = browseEndpoint["browseId"]
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val browseId = resolveCanonicalArtistBrowseId(renderer, rawBrowseId) ?: return null

        val name = renderer["title"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitle = renderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)

        if (isUnofficialProfileSubtitle(subtitle)) return null

        return ArtistItem(
            artistId = browseId,
            name = name,
            subtitle = subtitle,
            thumbnailUrl = extractBestThumbnailUrl(renderer)
        )
    }

    private fun parseTwoRowPlaylistItem(
        renderer: JsonObject,
        isAlbum: Boolean,
        fallbackArtist: String? = null
    ): Playlist? {
        val browseEndpoint = extractBrowseEndpoint(renderer)
        val browseId = browseEndpoint
            ?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it !in IGNORED_PLAYLIST_BROWSE_IDS }
            ?: return null

        val pageType = extractPageType(browseEndpoint)
        val isPodcast = isPodcastShowBrowse(browseId, pageType)
        val actualIsAlbum = !isPodcast && (
            isAlbumBrowse(browseId, pageType) ||
                (isAlbum && !isPlaylistBrowse(browseId, pageType))
            )

        val title = renderer["title"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitleRuns = renderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
        val rawSubtitle = joinRunsText(subtitleRuns)
        val cleanSubtitle = extractCleanSubtitleFromRuns(
            runs = subtitleRuns,
            isAlbum = actualIsAlbum,
            fallbackArtist = if (actualIsAlbum) fallbackArtist else null
        ) ?: rawSubtitle

        val trackCount = rawSubtitle?.let { sub ->
            TRACK_COUNT_REGEX.find(sub)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        val thumbnailUrl = extractBestThumbnailUrl(renderer)
        val isExplicit = if (actualIsAlbum) hasExplicitBadge(renderer) else false

        return Playlist(
            playlistId = browseId,
            title = title,
            subtitle = cleanSubtitle,
            thumbnailUrl = thumbnailUrl,
            trackCount = trackCount,
            isAlbum = actualIsAlbum,
            isExplicit = isExplicit
        )
    }

    private fun parseResponsivePlaylistItem(
        renderer: JsonObject,
        isAlbum: Boolean,
        fallbackArtist: String? = null
    ): Playlist? {
        val browseEndpoint = extractBrowseEndpoint(renderer)
        val browseId = browseEndpoint
            ?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it !in IGNORED_PLAYLIST_BROWSE_IDS }
            ?: return null

        val pageType = extractPageType(browseEndpoint)
        val isPodcast = isPodcastShowBrowse(browseId, pageType)
        if (!isPodcast && !isAlbumBrowse(browseId, pageType) && !isPlaylistBrowse(browseId, pageType) && extractVideoId(renderer) != null) {
            return null
        }

        val actualIsAlbum = !isPodcast && (
            isAlbumBrowse(browseId, pageType) ||
                (isAlbum && !isPlaylistBrowse(browseId, pageType))
            )

        val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null
        val title = flexColumns.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitleRuns = JsonArray(flexColumns.sortedRunsFrom(startIndex = 1))
        val rawSubtitle = joinRunsText(subtitleRuns)
        val cleanSubtitle = extractCleanSubtitleFromRuns(
            runs = subtitleRuns,
            isAlbum = actualIsAlbum,
            fallbackArtist = if (actualIsAlbum) fallbackArtist else null
        ) ?: rawSubtitle

        val trackCount = rawSubtitle?.let { sub ->
            TRACK_COUNT_REGEX.find(sub)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        return Playlist(
            playlistId = browseId,
            title = title,
            subtitle = cleanSubtitle,
            thumbnailUrl = extractBestThumbnailUrl(renderer),
            trackCount = trackCount,
            isAlbum = actualIsAlbum,
            isExplicit = if (actualIsAlbum) hasExplicitBadge(renderer) else false
        )
    }

    data class ParsedHomeShelf(
        val title: String,
        val strapline: String? = null,
        val tracks: List<Track> = emptyList(),
        val artists: List<ArtistItem> = emptyList(),
        val albums: List<Playlist> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val podcasts: List<Playlist> = emptyList()
    )

    data class BrowseEntities(
        val tracks: List<Track> = emptyList(),
        val artists: List<ArtistItem> = emptyList(),
        val albums: List<Playlist> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val podcasts: List<Playlist> = emptyList(),
        val referencedAlbums: List<Playlist> = emptyList(),
        val moodChips: List<HomeMoodChip> = emptyList(),
        val shelves: List<ParsedHomeShelf> = emptyList(),
        val nextContinuationToken: String? = null
    )

    private fun extractCarouselHeaderTitleAndStrapline(carousel: JsonObject): Pair<String?, String?> {
        val header = carousel["header"]?.jsonObject
            ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
            ?: return null to null
        val title = header["title"]?.jsonObject?.get("runs")?.jsonArray?.let(::joinRunsText)
        val strapline = header["strapline"]?.jsonObject?.get("runs")?.jsonArray?.let(::joinRunsText)
        return title to strapline
    }

    private fun extractCarouselHeaderArtist(carousel: JsonObject): String? {
        val header = carousel["header"]?.jsonObject
            ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
            ?: return null

        val titleRuns = header["title"]?.jsonObject?.get("runs")?.jsonArray.orEmpty()
        val straplineRuns = header["strapline"]?.jsonObject?.get("runs")?.jsonArray.orEmpty()
        for (run in titleRuns + straplineRuns) {
            val runObj = run.jsonObject
            val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            val browseEndpoint = runObj["navigationEndpoint"]
                ?.jsonObject?.get("browseEndpoint")?.jsonObject
            val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
            val pageType = extractPageType(browseEndpoint)
            if (isArtistBrowse(browseId, pageType) && text.isNotEmpty() && !isIgnoredMetadataToken(text)) {
                return text
            }
        }
        return null
    }

    /**
     * Parses a mixed `/youtubei/v1/browse` response (such as `FEmusic_home`, `FEmusic_explore`,
     * or `FEmusic_history`, including continuation responses) into tracks, artists, albums,
     * playlists, podcasts, mood chips, titled shelves, and continuation token.
     */
    fun parseBrowseMixedEntities(root: JsonObject): BrowseEntities {
        val tracks = mutableListOf<Track>()
        val artists = mutableListOf<ArtistItem>()
        val albums = mutableListOf<Playlist>()
        val playlists = mutableListOf<Playlist>()
        val podcasts = mutableListOf<Playlist>()
        val referencedAlbums = mutableListOf<Playlist>()
        val moodChips = parseHomeMoodChips(root)
        val shelves = mutableListOf<ParsedHomeShelf>()
        var continuationToken: String? = null

        val seenTrackIds = mutableSetOf<String>()
        val seenArtistIds = mutableSetOf<String>()
        val seenAlbumIds = mutableSetOf<String>()
        val seenPlaylistIds = mutableSetOf<String>()
        val seenPodcastIds = mutableSetOf<String>()
        val seenReferencedAlbumIds = mutableSetOf<String>()

        class ShelfAccumulator(val title: String, val strapline: String?) {
            val tracks = mutableListOf<Track>()
            val artists = mutableListOf<ArtistItem>()
            val albums = mutableListOf<Playlist>()
            val playlists = mutableListOf<Playlist>()
            val podcasts = mutableListOf<Playlist>()
            private val sTracks = mutableSetOf<String>()
            private val sArtists = mutableSetOf<String>()
            private val sAlbums = mutableSetOf<String>()
            private val sPlaylists = mutableSetOf<String>()
            private val sPodcasts = mutableSetOf<String>()

            fun addTrack(t: Track) { if (sTracks.add(t.videoId)) tracks.add(t) }
            fun addArtist(a: ArtistItem) { if (sArtists.add(a.artistId)) artists.add(a) }
            fun addAlbum(a: Playlist) { if (sAlbums.add(a.playlistId)) albums.add(a) }
            fun addPlaylist(p: Playlist) { if (sPlaylists.add(p.playlistId)) playlists.add(p) }
            fun addPodcast(p: Playlist) { if (sPodcasts.add(p.playlistId)) podcasts.add(p) }

            fun toParsed(): ParsedHomeShelf? {
                if (tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty() && podcasts.isEmpty()) return null
                return ParsedHomeShelf(
                    title = title,
                    strapline = strapline,
                    tracks = tracks,
                    artists = artists,
                    albums = albums,
                    playlists = playlists,
                    podcasts = podcasts
                )
            }
        }

        fun extractInlineReferencesFromTrackRow(renderer: JsonObject, parsedTrack: Track) {
            val flexColumns = renderer["flexColumns"]?.jsonArray ?: return
            val subtitleRuns = flexColumns.sortedRunsFrom(startIndex = 1)
            for (run in subtitleRuns) {
                val runObj = run.jsonObject
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                if (isIgnoredMetadataToken(text) || DURATION_REGEX.matches(text)) continue
                val browseEndpoint = runObj["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject ?: continue
                val bId = browseEndpoint["browseId"]?.jsonPrimitive?.contentOrNull ?: continue
                val pType = extractPageType(browseEndpoint)

                if (isAlbumBrowse(bId, pType) && seenReferencedAlbumIds.add(bId)) {
                    referencedAlbums.add(
                        Playlist(
                            playlistId = bId,
                            title = text,
                            subtitle = parsedTrack.cleanArtist,
                            thumbnailUrl = parsedTrack.highResThumbnailUrl,
                            isAlbum = true,
                            isExplicit = parsedTrack.isExplicit
                        )
                    )
                }
            }
        }

        fun visit(
            node: JsonElement?,
            shelfFallbackArtist: String? = null,
            activeShelf: ShelfAccumulator? = null
        ) {
            when (node) {
                is JsonObject -> {
                    if (continuationToken == null) {
                        continuationToken = extractContinuationTokenFromObject(node)
                    }

                    val carouselObj = node["musicCarouselShelfRenderer"]?.jsonObject
                    if (carouselObj != null) {
                        val (cTitle, cStrap) = extractCarouselHeaderTitleAndStrapline(carouselObj)
                        val carouselArtist = extractCarouselHeaderArtist(carouselObj) ?: shelfFallbackArtist
                        val acc = if (!cTitle.isNullOrBlank()) ShelfAccumulator(cTitle, cStrap) else activeShelf
                        visit(carouselObj["contents"], carouselArtist, acc)
                        if (acc != null && acc !== activeShelf) {
                            acc.toParsed()?.let(shelves::add)
                        }
                        for ((k, v) in node.entries) {
                            if (k != "musicCarouselShelfRenderer") {
                                visit(v, shelfFallbackArtist, activeShelf)
                            }
                        }
                        return
                    }

                    val shelfObj = node["musicShelfRenderer"]?.jsonObject
                    if (shelfObj != null) {
                        val sTitle = shelfObj["title"]?.jsonObject?.get("runs")?.jsonArray?.let(::joinRunsText)
                        val acc = if (!sTitle.isNullOrBlank()) ShelfAccumulator(sTitle, null) else activeShelf
                        visit(shelfObj["contents"], shelfFallbackArtist, acc)
                        if (acc != null && acc !== activeShelf) {
                            acc.toParsed()?.let(shelves::add)
                        }
                        for ((k, v) in node.entries) {
                            if (k != "musicShelfRenderer") {
                                visit(v, shelfFallbackArtist, activeShelf)
                            }
                        }
                        return
                    }

                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        val topBrowseEndpoint = extractBrowseEndpoint(renderer)
                        val browseId = topBrowseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(topBrowseEndpoint)

                        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") return@let

                        if (isPodcastShowBrowse(browseId, pageType)) {
                            parseResponsivePlaylistItem(renderer, isAlbum = false)?.let { show ->
                                activeShelf?.addPodcast(show)
                                if (seenPodcastIds.add(show.playlistId)) podcasts.add(show)
                            }
                            return@let
                        }
                        if (isPodcastOrEpisodeRenderer(renderer)) return@let

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseResponsiveArtistItem(renderer)?.let { artist ->
                                    activeShelf?.addArtist(artist)
                                    if (seenArtistIds.add(artist.artistId)) artists.add(artist)
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(
                                    renderer = renderer,
                                    isAlbum = true,
                                    fallbackArtist = shelfFallbackArtist
                                )?.let { album ->
                                    activeShelf?.addAlbum(album)
                                    if (seenAlbumIds.add(album.playlistId)) albums.add(album)
                                }
                            }
                            isPlaylistBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(renderer, isAlbum = false)?.let { pl ->
                                    activeShelf?.addPlaylist(pl)
                                    if (seenPlaylistIds.add(pl.playlistId)) playlists.add(pl)
                                }
                            }
                            else -> {
                                parseResponsiveListItem(
                                    renderer = renderer,
                                    fallbackArtist = shelfFallbackArtist
                                )?.let { track ->
                                    activeShelf?.addTrack(track)
                                    if (seenTrackIds.add(track.videoId)) {
                                        tracks.add(track)
                                        extractInlineReferencesFromTrackRow(renderer, track)
                                    }
                                }
                            }
                        }
                    }

                    node["musicTwoRowItemRenderer"]?.jsonObject?.let { renderer ->
                        val browseEndpoint = extractBrowseEndpoint(renderer)
                        val browseId = browseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(browseEndpoint)

                        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL") return@let

                        if (isPodcastShowBrowse(browseId, pageType)) {
                            parseTwoRowPlaylistItem(renderer, isAlbum = false)?.let { show ->
                                activeShelf?.addPodcast(show)
                                if (seenPodcastIds.add(show.playlistId)) podcasts.add(show)
                            }
                            return@let
                        }
                        if (isPodcastOrEpisodeRenderer(renderer)) return@let

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseTwoRowArtistItem(renderer)?.let { artist ->
                                    activeShelf?.addArtist(artist)
                                    if (seenArtistIds.add(artist.artistId)) artists.add(artist)
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(
                                    renderer = renderer,
                                    isAlbum = true,
                                    fallbackArtist = shelfFallbackArtist
                                )?.let { album ->
                                    activeShelf?.addAlbum(album)
                                    if (seenAlbumIds.add(album.playlistId)) albums.add(album)
                                }
                            }
                            isPlaylistBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(renderer, isAlbum = false)?.let { pl ->
                                    activeShelf?.addPlaylist(pl)
                                    if (seenPlaylistIds.add(pl.playlistId)) playlists.add(pl)
                                }
                            }
                            else -> {
                                parseTwoRowTrackItem(renderer, fallbackArtist = shelfFallbackArtist)?.let { track ->
                                    activeShelf?.addTrack(track)
                                    if (seenTrackIds.add(track.videoId)) tracks.add(track)
                                }
                            }
                        }
                    }

                    node.values.forEach { child -> visit(child, shelfFallbackArtist, activeShelf) }
                }
                is JsonArray -> node.forEach { child -> visit(child, shelfFallbackArtist, activeShelf) }
                else -> Unit
            }
        }

        visit(root["contents"])
        visit(root["continuationContents"])
        visit(root["onResponseReceivedActions"])

        return BrowseEntities(
            tracks = tracks,
            artists = deduplicateOfficialArtists(artists),
            albums = albums,
            playlists = playlists,
            podcasts = podcasts,
            referencedAlbums = referencedAlbums,
            moodChips = moodChips,
            shelves = shelves,
            nextContinuationToken = continuationToken
        )
    }

    private fun parseTwoRowTrackItem(
        renderer: JsonObject,
        fallbackArtist: String? = null
    ): Track? {
        if (isPodcastOrEpisodeRenderer(renderer)) return null
        val videoId = renderer["navigationEndpoint"]
            ?.jsonObject?.get("watchEndpoint")
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull
            ?: renderer["thumbnailOverlay"]
                ?.jsonObject?.get("musicItemThumbnailOverlayRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("musicPlayButtonRenderer")
                ?.jsonObject?.get("playNavigationEndpoint")
                ?.jsonObject?.get("watchEndpoint")
                ?.jsonObject?.get("videoId")
                ?.jsonPrimitive?.contentOrNull
            ?: return null

        val title = renderer["title"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitleRuns = renderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
        var artist: String? = null
        var artistId: String? = null
        var album: String? = null
        var albumId: String? = null
        val fallbackTokens = mutableListOf<String>()

        if (subtitleRuns != null) {
            for (run in subtitleRuns) {
                val runObj = run.jsonObject
                val rawText = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                val browseEndpoint = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pageType = extractPageType(browseEndpoint)

                val parts = rawText.split("•", "·")
                    .map {
                        it.trim()
                            .removePrefix("Explicit ")
                            .removePrefix("E ")
                            .removePrefix("🅴 ")
                            .trim()
                    }
                    .filter { it.isNotEmpty() }

                for (token in parts) {
                    if (isIgnoredMetadataToken(token) || DURATION_REGEX.matches(token)) continue
                    when {
                        isArtistBrowse(browseId, pageType) -> {
                            if (artist == null) artist = token else if (!artist.contains(token)) artist += ", $token"
                            if (artistId == null && !browseId.isNullOrBlank()) {
                                artistId = browseId.removePrefix("MPLA")
                            }
                        }
                        isAlbumBrowse(browseId, pageType) -> {
                            if (album == null) album = token
                            if (albumId == null && !browseId.isNullOrBlank()) {
                                albumId = browseId
                            }
                        }
                        !YEAR_REGEX.matches(token) && !COUNT_SUFFIX_REGEX.matches(token) -> {
                            fallbackTokens.add(token)
                        }
                    }
                }
            }
        }

        val (menuArtistId, menuAlbumId) = extractMenuBrowseIds(renderer)
        if (artistId == null) artistId = menuArtistId
        if (albumId == null) albumId = menuAlbumId

        val resolvedArtist = Track.sanitizeDisplayMetadata(artist)
            ?: fallbackTokens.firstNotNullOfOrNull { Track.sanitizeDisplayMetadata(it) }
            ?: Track.sanitizeDisplayMetadata(fallbackArtist)
            ?: "Unknown Artist"

        return Track(
            videoId = videoId,
            title = title,
            artist = resolvedArtist,
            album = Track.sanitizeDisplayMetadata(album),
            artistId = artistId,
            albumId = albumId,
            thumbnailUrl = extractBestThumbnailUrl(renderer),
            isExplicit = hasExplicitBadge(renderer),
            musicVideoType = extractMusicVideoType(renderer)
        )
    }

    /**
     * Extracts canonical `(artistChannelId /* UC... */, albumBrowseId /* MPREb_... */)` from a
     * renderer's `menu.menuRenderer.items` (`Go to artist` / `Go to album` navigation endpoints).
     */
    private fun extractMenuBrowseIds(renderer: JsonObject): Pair<String?, String?> {
        val menuItems = renderer["menu"]
            ?.jsonObject?.get("menuRenderer")
            ?.jsonObject?.get("items")?.jsonArray
            ?: return null to null

        var foundArtistId: String? = null
        var foundAlbumId: String? = null

        for (item in menuItems) {
            val navBrowse = (item as? JsonObject)
                ?.get("menuNavigationItemRenderer")?.jsonObject
                ?.get("navigationEndpoint")?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?: continue
            val browseId = navBrowse["browseId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: continue
            val pageType = extractPageType(navBrowse)
            if (foundArtistId == null && isArtistBrowse(browseId, pageType)) {
                foundArtistId = browseId.removePrefix("MPLA")
            } else if (foundAlbumId == null && (browseId.startsWith("MPREb_") || pageType == "MUSIC_PAGE_TYPE_ALBUM")) {
                foundAlbumId = browseId
            }
        }
        return foundArtistId to foundAlbumId
    }

    private fun extractPageType(browseEndpoint: JsonObject?): String? {
        return browseEndpoint
            ?.get("browseEndpointContextSupportedConfigs")
            ?.jsonObject?.get("browseEndpointContextMusicConfig")
            ?.jsonObject?.get("pageType")
            ?.jsonPrimitive?.contentOrNull
    }

    /**
     * Matches official artist and library-artist endpoints (`MUSIC_PAGE_TYPE_ARTIST`,
     * `MUSIC_PAGE_TYPE_LIBRARY_ARTIST`, `MPLAUC...`, or `UC...` without `MUSIC_PAGE_TYPE_USER_CHANNEL`),
     * excluding unofficial user/profile channels.
     */
    private fun isArtistBrowse(browseId: String?, pageType: String?): Boolean {
        if (browseId.isNullOrBlank()) return false
        if (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
            pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
        ) {
            return false
        }
        return pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
            pageType == "MUSIC_PAGE_TYPE_LIBRARY_ARTIST" ||
            browseId.startsWith("MPLAUC") ||
            (pageType == null && browseId.startsWith("UC"))
    }

    private fun isAlbumBrowse(browseId: String?, pageType: String?): Boolean {
        if (browseId.isNullOrBlank()) return false
        return pageType == "MUSIC_PAGE_TYPE_ALBUM" ||
            pageType == "MUSIC_PAGE_TYPE_AUDIOBOOK" ||
            browseId.startsWith("MPREb_") ||
            browseId.startsWith("OLAK5uy_")
    }

    private fun isPlaylistBrowse(browseId: String?, pageType: String?): Boolean {
        if (browseId.isNullOrBlank() || browseId in IGNORED_PLAYLIST_BROWSE_IDS) return false
        return pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
            browseId.startsWith("VL") ||
            browseId.startsWith("RDCLAK5uy_") ||
            browseId.startsWith("PL")
    }

    private fun joinRunsText(runs: JsonArray?): String? {
        if (runs == null || runs.isEmpty()) return null
        return runs
            .mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            .joinToString("")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    fun extractAllResponsiveTrackItems(
        element: JsonElement?,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackAlbumId: String? = null,
        fallbackThumbnailUrl: String? = null,
        allowPodcastEpisodes: Boolean = false
    ): List<Track> {
        val tracks = mutableListOf<Track>()
        val seenIds = mutableSetOf<String>()

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    if (allowPodcastEpisodes) {
                        node["musicMultiRowListItemRenderer"]?.jsonObject?.let { multiRow ->
                            parsePodcastEpisodeMultiRow(
                                renderer = multiRow,
                                fallbackPodcastName = fallbackAlbum ?: fallbackArtist,
                                fallbackPodcastId = fallbackAlbumId,
                                fallbackThumbnailUrl = fallbackThumbnailUrl
                            )?.let { ep ->
                                if (seenIds.add(ep.videoId)) {
                                    tracks.add(ep)
                                }
                            }
                        }
                    }
                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        if (!allowPodcastEpisodes && isPodcastOrEpisodeRenderer(renderer)) return@let
                        parseResponsiveListItem(
                            renderer = renderer,
                            fallbackArtist = fallbackArtist,
                            fallbackAlbum = fallbackAlbum,
                            fallbackAlbumId = fallbackAlbumId,
                            fallbackThumbnailUrl = fallbackThumbnailUrl,
                            allowPodcastEpisodes = allowPodcastEpisodes
                        )?.let { track ->
                            if (seenIds.add(track.videoId)) {
                                tracks.add(track)
                            }
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(element)
        return tracks
    }

    private fun extractHeaderTitle(root: JsonObject): String? {
        var foundTitle: String? = null
        fun visit(node: JsonElement?) {
            if (foundTitle != null) return
            when (node) {
                is JsonObject -> {
                    val header = node["musicResponsiveHeaderRenderer"]?.jsonObject
                        ?: node["musicDetailHeaderRenderer"]?.jsonObject
                    if (header != null) {
                        foundTitle = header["title"]?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                        return
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(root)
        return foundTitle
    }

    private fun extractHeaderSubtitleArtist(root: JsonObject): String? {
        var foundArtist: String? = null
        fun visit(node: JsonElement?) {
            if (foundArtist != null) return
            when (node) {
                is JsonObject -> {
                    val header = node["musicResponsiveHeaderRenderer"]?.jsonObject
                        ?: node["musicDetailHeaderRenderer"]?.jsonObject
                    if (header != null) {
                        val runs = header["straplineTextOne"]?.jsonObject?.get("runs")?.jsonArray
                            ?: header["subtitle"]?.jsonObject?.get("runs")?.jsonArray
                        foundArtist = extractCleanSubtitleFromRuns(runs, isAlbum = true)
                        return
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(root)
        return foundArtist
    }

    private fun extractHeaderThumbnailUrl(root: JsonObject): String? {
        var foundThumb: String? = null
        fun visit(node: JsonElement?) {
            if (foundThumb != null) return
            when (node) {
                is JsonObject -> {
                    val header = node["musicResponsiveHeaderRenderer"]?.jsonObject
                        ?: node["musicDetailHeaderRenderer"]?.jsonObject
                    if (header != null) {
                        foundThumb = extractBestThumbnailUrl(header)
                        return
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(root)
        return foundThumb
    }

    /**
     * Parses a single `musicResponsiveListItemRenderer` node into a [Track].
     */
    fun parseResponsiveListItem(
        renderer: JsonObject,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackAlbumId: String? = null,
        fallbackThumbnailUrl: String? = null,
        preserveViewsInAlbumForVideo: Boolean = false,
        allowPodcastEpisodes: Boolean = false
    ): Track? {
        if (!allowPodcastEpisodes && isPodcastOrEpisodeRenderer(renderer)) return null

        val topBrowseEndpoint = renderer["navigationEndpoint"]
            ?.jsonObject?.get("browseEndpoint")?.jsonObject
        val topBrowseId = topBrowseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
        val topPageType = extractPageType(topBrowseEndpoint)
        if (isArtistBrowse(topBrowseId, topPageType) ||
            isAlbumBrowse(topBrowseId, topPageType) ||
            isPlaylistBrowse(topBrowseId, topPageType) ||
            isPodcastShowBrowse(topBrowseId, topPageType) ||
            topPageType == "MUSIC_PAGE_TYPE_USER_CHANNEL"
        ) {
            return null
        }

        val videoId = extractVideoId(renderer) ?: return null

        val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null
        val titleRuns = flexColumns.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
        val title = joinRunsText(titleRuns) ?: return null

        val columnRunLists = buildList<JsonArray> {
            for (colIndex in 1 until flexColumns.size) {
                val runs = flexColumns.getOrNull(colIndex)
                    ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
                    ?.jsonObject?.get("text")
                    ?.jsonObject?.get("runs")
                    ?.jsonArray
                if (runs != null && runs.isNotEmpty()) {
                    add(runs)
                }
            }
            val fixedRuns = renderer["fixedColumns"]?.jsonArray
                ?.getOrNull(0)
                ?.jsonObject?.get("musicResponsiveListItemFixedColumnRenderer")
                ?.jsonObject?.get("text")
                ?.jsonObject?.get("runs")
                ?.jsonArray
            if (fixedRuns != null && fixedRuns.isNotEmpty()) {
                add(fixedRuns)
            }
        }

        var artist: String? = null
        var hasLinkedArtist = false
        var album: String? = null
        var artistId: String? = null
        var albumId: String? = null
        var durationSeconds: Int? = null
        var viewsLabel: String? = null
        var hasExplicitRun = false
        val fallbackTokens = mutableListOf<String>()

        data class MutableSegment(
            val sb: StringBuilder = StringBuilder(),
            var hasArtistLink: Boolean = false,
            var firstArtistId: String? = null,
            var hasAlbumLink: Boolean = false,
            var firstAlbumId: String? = null
        )

        fun flushSegment(seg: MutableSegment) {
            val rawSeg = seg.sb.toString()
                .trim()
                .removePrefix("Explicit ")
                .removePrefix("E ")
                .removePrefix("🅴 ")
                .trim()
            if (rawSeg.isEmpty()) return
            if (rawSeg.equals("Explicit", ignoreCase = true) || rawSeg == "🅴") {
                hasExplicitRun = true
                return
            }
            if (isIgnoredMetadataToken(rawSeg)) return
            if (DURATION_REGEX.matches(rawSeg)) {
                durationSeconds = parseDurationSeconds(rawSeg)
                return
            }

            val cleanToken = Track.sanitizeDisplayMetadata(rawSeg) ?: return
            if (isIgnoredMetadataToken(cleanToken)) return
            if (DURATION_REGEX.matches(cleanToken)) {
                durationSeconds = parseDurationSeconds(cleanToken)
                return
            }

            when {
                seg.hasArtistLink -> {
                    hasLinkedArtist = true
                    artist = if (artist == null) {
                        cleanToken
                    } else if (!artist!!.contains(cleanToken, ignoreCase = true)) {
                        "$artist, $cleanToken"
                    } else {
                        artist
                    }
                    if (artistId == null && !seg.firstArtistId.isNullOrBlank()) {
                        artistId = seg.firstArtistId?.removePrefix("MPLA")
                    }
                }
                seg.hasAlbumLink -> {
                    if (album == null) album = cleanToken
                    if (albumId == null && !seg.firstAlbumId.isNullOrBlank()) {
                        albumId = seg.firstAlbumId
                    }
                }
                COUNT_SUFFIX_REGEX.matches(cleanToken) -> {
                    if (viewsLabel == null && cleanToken.endsWith("views", ignoreCase = true)) {
                        viewsLabel = cleanToken
                    }
                }
                !YEAR_REGEX.matches(cleanToken) -> {
                    fallbackTokens.add(cleanToken)
                }
            }
        }

        for (runs in columnRunLists) {
            var currentSeg = MutableSegment()
            for (run in runs) {
                val runObj = run.jsonObject
                val rawText = runObj["text"]?.jsonPrimitive?.contentOrNull ?: continue
                if (rawText.trim().equals("Explicit", ignoreCase = true) || rawText.trim() == "🅴") {
                    hasExplicitRun = true
                    continue
                }

                val browseEndpoint = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pageType = extractPageType(browseEndpoint)
                val runIsArtist = isArtistBrowse(browseId, pageType)
                val runIsAlbum = isAlbumBrowse(browseId, pageType)

                val bulletParts = rawText.split("•", "·")
                bulletParts.forEachIndexed { partIdx, part ->
                    if (partIdx > 0) {
                        flushSegment(currentSeg)
                        currentSeg = MutableSegment()
                    }
                    if (part.isNotEmpty()) {
                        currentSeg.sb.append(part)
                        if (runIsArtist) {
                            currentSeg.hasArtistLink = true
                            if (currentSeg.firstArtistId == null && !browseId.isNullOrBlank()) {
                                currentSeg.firstArtistId = browseId
                            }
                        } else if (runIsAlbum) {
                            currentSeg.hasAlbumLink = true
                            if (currentSeg.firstAlbumId == null && !browseId.isNullOrBlank()) {
                                currentSeg.firstAlbumId = browseId
                            }
                        }
                    }
                }
            }
            flushSegment(currentSeg)
        }

        var usedFirstFallbackForArtist = false
        if (artist.isNullOrBlank()) {
            val firstFallback = fallbackTokens.firstOrNull()
            if (!firstFallback.isNullOrBlank()) {
                artist = firstFallback
                usedFirstFallbackForArtist = true
            } else {
                artist = Track.sanitizeDisplayMetadata(fallbackArtist) ?: "Unknown Artist"
            }
        }
        if (album.isNullOrBlank()) {
            val unlinkedAlbumCandidate = if (hasLinkedArtist || !usedFirstFallbackForArtist) {
                fallbackTokens.firstOrNull()
            } else {
                fallbackTokens.getOrNull(1)
            }
            album = when {
                !unlinkedAlbumCandidate.isNullOrBlank() -> unlinkedAlbumCandidate
                preserveViewsInAlbumForVideo && !viewsLabel.isNullOrBlank() -> viewsLabel
                else -> Track.sanitizeDisplayMetadata(fallbackAlbum)
            }
        }

        val (menuArtistId, menuAlbumId) = extractMenuBrowseIds(renderer)
        val resolvedArtistId = artistId ?: menuArtistId
        val resolvedAlbumId = albumId ?: menuAlbumId ?: fallbackAlbumId

        val resolvedArtist = Track.sanitizeDisplayMetadata(artist) ?: "Unknown Artist"
        val resolvedAlbum = Track.sanitizeDisplayMetadata(album)
            ?.takeIf { !it.equals(resolvedArtist, ignoreCase = true) || fallbackAlbum != null }
        val thumbnailUrl = extractBestThumbnailUrl(renderer) ?: fallbackThumbnailUrl
        val isExplicit = hasExplicitRun || hasExplicitBadge(renderer)
        val musicVideoType = extractMusicVideoType(renderer)

        return Track(
            videoId = videoId,
            title = title,
            artist = resolvedArtist,
            album = resolvedAlbum,
            artistId = resolvedArtistId,
            albumId = resolvedAlbumId,
            durationSeconds = durationSeconds,
            thumbnailUrl = thumbnailUrl,
            isExplicit = isExplicit,
            musicVideoType = musicVideoType
        )
    }

    /**
     * Extracts `watchEndpoint.watchEndpointMusicSupportedConfigs.watchEndpointMusicConfig.musicVideoType`
     * (e.g. `MUSIC_VIDEO_TYPE_ATV`, `MUSIC_VIDEO_TYPE_OMV`, `MUSIC_VIDEO_TYPE_UGC`) from a renderer.
     */
    fun extractMusicVideoType(renderer: JsonObject): String? {
        fun fromWatchEndpoint(watchEndpoint: JsonObject?): String? {
            return watchEndpoint
                ?.get("watchEndpointMusicSupportedConfigs")
                ?.jsonObject?.get("watchEndpointMusicConfig")
                ?.jsonObject?.get("musicVideoType")
                ?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        }

        // 1. Direct play button overlay (standard for musicResponsiveListItemRenderer & musicTwoRowItemRenderer)
        fromWatchEndpoint(
            renderer["overlay"]
                ?.jsonObject?.get("musicItemThumbnailOverlayRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("musicPlayButtonRenderer")
                ?.jsonObject?.get("playNavigationEndpoint")
                ?.jsonObject?.get("watchEndpoint")?.jsonObject
        )?.let { return it }

        fromWatchEndpoint(
            renderer["thumbnailOverlay"]
                ?.jsonObject?.get("musicItemThumbnailOverlayRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("musicPlayButtonRenderer")
                ?.jsonObject?.get("playNavigationEndpoint")
                ?.jsonObject?.get("watchEndpoint")?.jsonObject
        )?.let { return it }

        // 2. Direct navigationEndpoint / onTap
        fromWatchEndpoint(
            renderer["navigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject
        )?.let { return it }

        fromWatchEndpoint(
            renderer["onTap"]?.jsonObject?.get("watchEndpoint")?.jsonObject
        )?.let { return it }

        // 3. First flexColumn title run watchEndpoint
        val firstFlexRuns = renderer["flexColumns"]?.jsonArray
            ?.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
        fromWatchEndpoint(
            firstFlexRuns?.firstOrNull()
                ?.jsonObject?.get("navigationEndpoint")
                ?.jsonObject?.get("watchEndpoint")?.jsonObject
        )?.let { return it }

        // 4. Title runs watchEndpoint (musicCardShelfRenderer / musicTwoRowItemRenderer)
        fromWatchEndpoint(
            renderer["title"]
                ?.jsonObject?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("navigationEndpoint")
                ?.jsonObject?.get("watchEndpoint")?.jsonObject
        )?.let { return it }

        // 5. Card action buttons (musicCardShelfRenderer Play button)
        val buttons = renderer["buttons"]?.jsonArray
        if (buttons != null) {
            for (btn in buttons) {
                val btnRenderer = (btn as? JsonObject)?.get("buttonRenderer")?.jsonObject ?: continue
                fromWatchEndpoint(
                    btnRenderer["command"]?.jsonObject?.get("watchEndpoint")?.jsonObject
                        ?: btnRenderer["navigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject
                )?.let { return it }
            }
        }

        return null
    }

    data class NextResponseData(
        val lyricsBrowseId: String? = null,
        val relatedBrowseId: String? = null,
        val radioTracks: List<Track> = emptyList()
    )

    /**
     * Parses a `/youtubei/v1/next` response into `lyricsBrowseId` (`MPLYt_...`),
     * `relatedBrowseId` (`MPTRt_...`), and `radioTracks` (`playlistPanelVideoRenderer` items).
     */
    fun parseNextResponse(
        root: JsonObject,
        excludeVideoId: String? = null
    ): NextResponseData {
        var lyricsBrowseId: String? = null
        var relatedBrowseId: String? = null
        val radioTracks = mutableListOf<Track>()
        val seenVideoIds = mutableSetOf<String>()
        if (!excludeVideoId.isNullOrBlank()) {
            seenVideoIds.add(excludeVideoId)
        }

        fun parsePanelVideoRenderer(panelObj: JsonObject): Track? {
            val videoId = panelObj["videoId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: panelObj["navigationEndpoint"]?.jsonObject
                    ?.get("watchEndpoint")?.jsonObject
                    ?.get("videoId")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                ?: return null

            val title = panelObj["title"]?.jsonObject
                ?.get("runs")?.jsonArray
                ?.let(::joinRunsText)
                ?: return null

            val bylineRuns = panelObj["longBylineText"]?.jsonObject?.get("runs")?.jsonArray
                ?: panelObj["shortBylineText"]?.jsonObject?.get("runs")?.jsonArray
                ?: JsonArray(emptyList())

            var artist: String? = null
            var album: String? = null
            var artistId: String? = null
            var albumId: String? = null
            val fallbackTokens = mutableListOf<String>()

            for (run in bylineRuns) {
                val runObj = run.jsonObject
                val rawText = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                val browseEndpoint = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pageType = extractPageType(browseEndpoint)

                val parts = rawText.split("•", "·")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                for (token in parts) {
                    if (isIgnoredMetadataToken(token) || DURATION_REGEX.matches(token)) continue
                    when {
                        isArtistBrowse(browseId, pageType) -> {
                            if (artist == null) artist = token else if (!artist.contains(token)) artist += ", $token"
                            if (artistId == null && !browseId.isNullOrBlank()) artistId = browseId
                        }
                        isAlbumBrowse(browseId, pageType) -> {
                            if (album == null) album = token
                            if (albumId == null && !browseId.isNullOrBlank()) albumId = browseId
                        }
                        !YEAR_REGEX.matches(token) && !COUNT_SUFFIX_REGEX.matches(token) -> {
                            fallbackTokens.add(token)
                        }
                    }
                }
            }

            val (menuArtistId, menuAlbumId) = extractMenuBrowseIds(panelObj)
            val resolvedArtistId = artistId ?: menuArtistId
            val resolvedAlbumId = albumId ?: menuAlbumId

            val lengthText = panelObj["lengthText"]?.jsonObject
                ?.get("runs")?.jsonArray
                ?.let(::joinRunsText)
            val durationSeconds = lengthText?.let(::parseDurationSeconds)
            val mvt = extractMusicVideoType(panelObj)

            return Track(
                videoId = videoId,
                title = title,
                artist = artist ?: fallbackTokens.firstOrNull() ?: "Unknown Artist",
                album = album ?: fallbackTokens.getOrNull(1),
                artistId = resolvedArtistId,
                albumId = resolvedAlbumId,
                durationSeconds = durationSeconds,
                thumbnailUrl = extractBestThumbnailUrl(panelObj),
                isExplicit = hasExplicitBadge(panelObj),
                musicVideoType = mvt
            )
        }

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["tabRenderer"]?.jsonObject?.let { tab ->
                        val title = tab["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val bId = tab["endpoint"]?.jsonObject
                            ?.get("browseEndpoint")?.jsonObject
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                        if (bId != null) {
                            when {
                                title.contains("Lyric", ignoreCase = true) || bId.startsWith("MPLYt") -> {
                                    lyricsBrowseId = bId
                                }
                                title.contains("Related", ignoreCase = true) || bId.startsWith("MPTRt") -> {
                                    relatedBrowseId = bId
                                }
                            }
                        }
                    }

                    val wrapper = node["playlistPanelVideoWrapperRenderer"]?.jsonObject
                    if (wrapper != null) {
                        val primaryObj = wrapper["primaryRenderer"]?.jsonObject
                            ?.get("playlistPanelVideoRenderer")?.jsonObject
                        val counterpartObjs = wrapper["counterpart"]?.jsonArray.orEmpty().mapNotNull { entry ->
                            entry.jsonObject["counterpartRenderer"]
                                ?.jsonObject?.get("playlistPanelVideoRenderer")?.jsonObject
                        }
                        val allCandidates = (listOfNotNull(primaryObj) + counterpartObjs)
                            .mapNotNull(::parsePanelVideoRenderer)
                        val preferred = allCandidates.firstOrNull { it.isOfficialAudio }
                            ?: allCandidates.firstOrNull()
                        if (preferred != null && seenVideoIds.add(preferred.videoId)) {
                            radioTracks.add(preferred)
                        }
                        return
                    }

                    node["playlistPanelVideoRenderer"]?.jsonObject?.let { panelVideo ->
                        parsePanelVideoRenderer(panelVideo)?.let { track ->
                            if (seenVideoIds.add(track.videoId)) {
                                radioTracks.add(track)
                            }
                        }
                    }

                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        return NextResponseData(
            lyricsBrowseId = lyricsBrowseId,
            relatedBrowseId = relatedBrowseId,
            radioTracks = radioTracks
        )
    }

    /**
     * Extracts the exact `(albumBrowseId /* MPREb_... */, albumTitle)` for [targetVideoId]
     * from a `/youtubei/v1/next` response, inspecting both `longBylineText` and `menu` items
     * on the matching `playlistPanelVideoRenderer` (and its ATV counterpart inside a wrapper).
     */
    fun extractTrackAlbumFromNext(
        root: JsonObject,
        targetVideoId: String
    ): Pair<String, String?>? {
        var resolved: Pair<String, String?>? = null

        fun inspectPanelForAlbum(panelObj: JsonObject): Pair<String, String?>? {
            var albumId: String? = null
            var albumTitle: String? = null

            val bylineRuns = panelObj["longBylineText"]?.jsonObject?.get("runs")?.jsonArray
                ?: panelObj["shortBylineText"]?.jsonObject?.get("runs")?.jsonArray
            if (bylineRuns != null) {
                for (run in bylineRuns) {
                    val runObj = run.jsonObject
                    val browseEndpoint = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                    val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                    val pageType = extractPageType(browseEndpoint)
                    if (!browseId.isNullOrBlank() && (browseId.startsWith("MPREb_") || pageType == "MUSIC_PAGE_TYPE_ALBUM")) {
                        albumId = browseId
                        albumTitle = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        break
                    }
                }
            }
            if (albumId == null) {
                val (_, menuAlbumId) = extractMenuBrowseIds(panelObj)
                if (!menuAlbumId.isNullOrBlank() && menuAlbumId.startsWith("MPREb_")) {
                    albumId = menuAlbumId
                }
            }
            return albumId?.let { it to albumTitle }
        }

        fun panelVideoId(panelObj: JsonObject): String? {
            return panelObj["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: panelObj["navigationEndpoint"]?.jsonObject
                    ?.get("watchEndpoint")?.jsonObject
                    ?.get("videoId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }

        fun visit(node: JsonElement?) {
            if (resolved != null) return
            when (node) {
                is JsonObject -> {
                    val wrapper = node["playlistPanelVideoWrapperRenderer"]?.jsonObject
                    if (wrapper != null) {
                        val primaryObj = wrapper["primaryRenderer"]?.jsonObject
                            ?.get("playlistPanelVideoRenderer")?.jsonObject
                        val counterpartObjs = wrapper["counterpart"]?.jsonArray.orEmpty().mapNotNull { entry ->
                            entry.jsonObject["counterpartRenderer"]
                                ?.jsonObject?.get("playlistPanelVideoRenderer")?.jsonObject
                        }
                        val allPanels = listOfNotNull(primaryObj) + counterpartObjs
                        val matchesTarget = allPanels.any { panelVideoId(it) == targetVideoId }
                        if (matchesTarget) {
                            // Prefer the panel matching targetVideoId directly, then any counterpart (e.g. ATV)
                            val ordered = allPanels.sortedByDescending { panelVideoId(it) == targetVideoId }
                            for (panel in ordered) {
                                inspectPanelForAlbum(panel)?.let {
                                    resolved = it
                                    return
                                }
                            }
                        }
                        return
                    }

                    node["playlistPanelVideoRenderer"]?.jsonObject?.let { panel ->
                        if (panelVideoId(panel) == targetVideoId) {
                            inspectPanelForAlbum(panel)?.let {
                                resolved = it
                                return
                            }
                        }
                    }

                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        return resolved
    }

    /**
     * Parses a `/youtubei/v1/browse` response for a Lyrics endpoint (`MPLYt_...`)
     * into `(plainLyricsText, sourceFooter)`.
     */
    fun parseLyricsBrowse(root: JsonObject): Pair<String, String?>? {
        var lyricsText: String? = null
        var footerText: String? = null

        fun visit(node: JsonElement?) {
            if (lyricsText != null) return
            when (node) {
                is JsonObject -> {
                    node["musicDescriptionShelfRenderer"]?.jsonObject?.let { shelf ->
                        val desc = shelf["description"]?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                        if (desc != null) {
                            lyricsText = desc
                            footerText = shelf["footer"]?.jsonObject
                                ?.get("runs")?.jsonArray
                                ?.let(::joinRunsText)
                                ?.trim()
                            return
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        val resolvedLyrics = lyricsText ?: return null
        return resolvedLyrics to footerText
    }

    /**
     * Parses official time-synced lyrics from YouTube Music `ANDROID_MUSIC` `/browse` (`MPLYt_...`):
     * `timedLyricsModel.lyricsData.timedLyricsData[]` -> `(List<SyncedLyricLine>, sourceMessage)`.
     */
    fun parseSyncedYtmLyricsBrowse(root: JsonObject): Pair<List<SyncedLyricLine>, String?>? {
        var syncedLines: List<SyncedLyricLine>? = null
        var sourceMessage: String? = null

        fun visit(node: JsonElement?) {
            if (syncedLines != null) return
            when (node) {
                is JsonObject -> {
                    val lyricsDataObj = node["timedLyricsModel"]?.jsonObject
                        ?.get("lyricsData")?.jsonObject
                        ?: node["lyricsData"]?.jsonObject
                    val timedArr = lyricsDataObj?.get("timedLyricsData")?.jsonArray
                    if (timedArr != null && timedArr.isNotEmpty()) {
                        val parsed = mutableListOf<SyncedLyricLine>()
                        for (entry in timedArr) {
                            val obj = entry as? JsonObject ?: continue
                            val text = obj["lyricLine"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            val cue = obj["cueRange"]?.jsonObject
                            val startMs = cue?.get("startTimeMilliseconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                ?: obj["startTimeMilliseconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                ?: continue
                            val endMs = (cue?.get("endTimeMilliseconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                                ?: obj["endTimeMilliseconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull())
                                ?.takeIf { it > startMs }
                            parsed.add(
                                SyncedLyricLine(
                                    timeMs = startMs.coerceAtLeast(0L),
                                    text = text,
                                    endTimeMs = endMs
                                )
                            )
                        }
                        if (parsed.isNotEmpty()) {
                            syncedLines = parsed.sortedBy { it.timeMs }
                            sourceMessage = lyricsDataObj["sourceMessage"]?.jsonPrimitive?.contentOrNull
                                ?.trim()?.takeIf { it.isNotBlank() }
                            return
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        val lines = syncedLines ?: return null
        return lines to sourceMessage
    }

    data class TrackUnlikeMeta(
        val candidateVideoIds: Set<String> = emptySet(),
        val removeLikeParams: String? = null,
        val removeFeedbackToken: String? = null
    )

    /**
     * Extracts exact `likeEndpoint` (`status == "INDIFFERENT"`), `removeLikeParams`, counterpart
     * `videoId`, and library-remove feedback tokens strictly for [targetVideoId] (or its direct
     * ATV/OMV counterpart) from an authenticated `/next` response.
     */
    fun extractTrackUnlikeMetaFromNext(root: JsonObject, targetVideoId: String): TrackUnlikeMeta {
        val candidateIds = linkedSetOf(targetVideoId)
        var removeParams: String? = null
        var removeFeedback: String? = null

        extractCounterpartAtvVideoId(root, targetVideoId)?.takeIf { it.isNotBlank() }?.let {
            candidateIds.add(it)
        }

        fun inspectTargetNode(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["likeEndpoint"]?.jsonObject?.let { ep ->
                        val status = ep["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val vid = ep["target"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
                        val matches = vid == null || vid in candidateIds
                        val params = ep["removeLikeParams"]?.jsonPrimitive?.contentOrNull
                            ?: ep["params"]?.jsonPrimitive?.contentOrNull
                        if (matches && status.equals("INDIFFERENT", ignoreCase = true)) {
                            if (!vid.isNullOrBlank()) candidateIds.add(vid)
                            if (removeParams == null && !params.isNullOrBlank()) {
                                removeParams = params
                            }
                        } else if (matches && !params.isNullOrBlank() && removeParams == null && ep["removeLikeParams"] != null) {
                            removeParams = ep["removeLikeParams"]?.jsonPrimitive?.contentOrNull
                        }
                    }
                    node["toggleMenuServiceItemRenderer"]?.jsonObject?.let { toggle ->
                        val defaultIcon = toggle["defaultIcon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val toggledIcon = toggle["toggledIcon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (defaultIcon == "LIBRARY_SAVED" || defaultIcon == "LIBRARY_REMOVE") {
                            val fb = toggle["defaultServiceEndpoint"]?.jsonObject
                                ?.get("feedbackEndpoint")?.jsonObject
                                ?.get("feedbackToken")?.jsonPrimitive?.contentOrNull
                            if (removeFeedback == null && !fb.isNullOrBlank()) removeFeedback = fb
                        } else if (toggledIcon == "LIBRARY_SAVED" || toggledIcon == "LIBRARY_REMOVE") {
                            val fb = toggle["toggledServiceEndpoint"]?.jsonObject
                                ?.get("feedbackEndpoint")?.jsonObject
                                ?.get("feedbackToken")?.jsonPrimitive?.contentOrNull
                            if (removeFeedback == null && !fb.isNullOrBlank()) removeFeedback = fb
                        }
                    }
                    node.values.forEach(::inspectTargetNode)
                }
                is JsonArray -> node.forEach(::inspectTargetNode)
                else -> Unit
            }
        }

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["playlistPanelVideoRenderer"]?.jsonObject?.let { panel ->
                        val vid = panel["videoId"]?.jsonPrimitive?.contentOrNull
                            ?: panel["navigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
                        if (vid != null && vid in candidateIds) {
                            inspectTargetNode(panel)
                        }
                        return
                    }
                    node["playerOverlayRenderer"]?.let { overlay ->
                        inspectTargetNode(overlay)
                        return
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        return TrackUnlikeMeta(
            candidateVideoIds = candidateIds,
            removeLikeParams = removeParams,
            removeFeedbackToken = removeFeedback
        )
    }

    data class LibraryTrackRemoveMeta(
        val feedbackTokens: List<String>,
        val setVideoIds: Map<String, String>,
        val matchedVideoIds: Set<String>
    )

    /**
     * Scans a `FEmusic_liked_videos` or `VLLM` browse response to extract exact `LIBRARY_REMOVE`
     * feedback tokens, `playlistSetVideoId` values, and any alternate ATV/OMV `videoId` matching
     * either [targetVideoIds] or normalized `(matchTitle, matchArtist)`.
     */
    fun extractTrackRemoveMetaFromLibraryBrowse(
        root: JsonObject,
        targetVideoIds: Set<String>,
        matchTitle: String? = null,
        matchArtist: String? = null
    ): LibraryTrackRemoveMeta {
        val feedbackTokens = linkedSetOf<String>()
        val setVideoIds = linkedMapOf<String, String>()
        val matchedVideoIds = linkedSetOf<String>()

        fun normalizeMeta(raw: String?): String = raw
            .orEmpty()
            .lowercase(Locale.ROOT)
            .replace(Regex("""\s*[\(\[][^\)\]]*(?:official|video|audio|lyric|remaster|hd|4k)[^\)\]]*[\)\]]"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

        val normTargetTitle = normalizeMeta(matchTitle)
        val normTargetArtist = normalizeMeta(
            matchArtist?.split(",", "&", "feat.", "ft.", "•")?.firstOrNull()
        )

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        val vid = extractVideoId(renderer)
                        var isMatch = vid != null && vid in targetVideoIds
                        if (!isMatch && vid != null && normTargetTitle.isNotEmpty()) {
                            val parsedRow = parseResponsiveListItem(renderer)
                            if (parsedRow != null) {
                                val rowTitle = normalizeMeta(parsedRow.title)
                                val rowArtist = normalizeMeta(parsedRow.cleanArtist)
                                val titleMatches = rowTitle == normTargetTitle ||
                                    (normTargetTitle.length >= 4 && (rowTitle.contains(normTargetTitle) || normTargetTitle.contains(rowTitle)))
                                val artistMatches = normTargetArtist.isEmpty() ||
                                    rowArtist.contains(normTargetArtist) ||
                                    normTargetArtist.contains(rowArtist)
                                if (titleMatches && artistMatches) {
                                    isMatch = true
                                }
                            }
                        }
                        if (vid != null && isMatch) {
                            matchedVideoIds.add(vid)
                            renderer["playlistItemData"]?.jsonObject
                                ?.get("playlistSetVideoId")?.jsonPrimitive?.contentOrNull
                                ?.takeIf { it.isNotBlank() }
                                ?.let { setVideoIds[vid] = it }
                            val menuItems = renderer["menu"]?.jsonObject
                                ?.get("menuRenderer")?.jsonObject
                                ?.get("items")?.jsonArray
                            menuItems?.forEach { item ->
                                val toggle = (item as? JsonObject)
                                    ?.get("toggleMenuServiceItemRenderer")?.jsonObject
                                    ?: return@forEach
                                val defaultIcon = toggle["defaultIcon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
                                val toggledIcon = toggle["toggledIcon"]?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull.orEmpty()
                                val token = when {
                                    defaultIcon == "LIBRARY_SAVED" || defaultIcon == "LIBRARY_REMOVE" ->
                                        toggle["defaultServiceEndpoint"]?.jsonObject?.get("feedbackEndpoint")?.jsonObject?.get("feedbackToken")?.jsonPrimitive?.contentOrNull
                                    toggledIcon == "LIBRARY_SAVED" || toggledIcon == "LIBRARY_REMOVE" ->
                                        toggle["toggledServiceEndpoint"]?.jsonObject?.get("feedbackEndpoint")?.jsonObject?.get("feedbackToken")?.jsonPrimitive?.contentOrNull
                                    else -> null
                                }
                                if (!token.isNullOrBlank()) {
                                    feedbackTokens.add(token)
                                }
                            }
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root["contents"])
        visit(root["continuationContents"])
        return LibraryTrackRemoveMeta(
            feedbackTokens = feedbackTokens.toList(),
            setVideoIds = setVideoIds,
            matchedVideoIds = matchedVideoIds
        )
    }

    /**
     * Extracts `(videostatsPlaybackUrl, videostatsWatchtimeUrl)` from a `/youtubei/v1/player`
     * response's `playbackTracking` object for syncing played tracks to YouTube Music History.
     */
    fun extractPlaybackTrackingUrls(root: JsonObject): Pair<String?, String?> {
        val tracking = root["playbackTracking"]?.jsonObject ?: return null to null
        val playbackUrl = tracking["videostatsPlaybackUrl"]?.jsonObject
            ?.get("baseUrl")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        val watchtimeUrl = tracking["videostatsWatchtimeUrl"]?.jsonObject
            ?.get("baseUrl")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
        return playbackUrl to watchtimeUrl
    }

    data class ArtistSubscriptionEndpoints(
        val channelIds: List<String> = emptyList(),
        val subscribeParams: String? = null,
        val unsubscribeParams: String? = null
    )

    /**
     * Extracts authoritative `subscribeEndpoint` / `unsubscribeEndpoint` `channelIds` and `params`
     * from an authenticated artist `/browse` response so subscribe & unsubscribe always stick server-side.
     */
    fun extractArtistSubscriptionEndpoints(root: JsonObject): ArtistSubscriptionEndpoints {
        val channelIds = linkedSetOf<String>()
        var subParams: String? = null
        var unsubParams: String? = null

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["subscribeButtonRenderer"]?.jsonObject?.let { btn ->
                        btn["channelId"]?.jsonPrimitive?.contentOrNull
                            ?.removePrefix("MPLA")?.trim()
                            ?.takeIf { it.startsWith("UC") }
                            ?.let { channelIds.add(it) }
                    }
                    node["subscribeEndpoint"]?.jsonObject?.let { ep ->
                        ep["channelIds"]?.jsonArray?.forEach { elem ->
                            elem.jsonPrimitive.contentOrNull
                                ?.removePrefix("MPLA")?.trim()
                                ?.takeIf { it.startsWith("UC") }
                                ?.let { channelIds.add(it) }
                        }
                        if (subParams == null) {
                            subParams = ep["params"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        }
                    }
                    node["unsubscribeEndpoint"]?.jsonObject?.let { ep ->
                        ep["channelIds"]?.jsonArray?.forEach { elem ->
                            elem.jsonPrimitive.contentOrNull
                                ?.removePrefix("MPLA")?.trim()
                                ?.takeIf { it.startsWith("UC") }
                                ?.let { channelIds.add(it) }
                        }
                        if (unsubParams == null) {
                            unsubParams = ep["params"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        return ArtistSubscriptionEndpoints(
            channelIds = channelIds.toList(),
            subscribeParams = subParams,
            unsubscribeParams = unsubParams
        )
    }

    /**
     * Extracts `removeLikeParams` / `params` from an authenticated album `/browse` response's
     * `likeEndpoint` (`status == "INDIFFERENT"`) so album un-saving works reliably.
     */
    fun extractAlbumRemoveLikeParams(root: JsonObject): String? {
        var found: String? = null
        fun visit(node: JsonElement?) {
            if (found != null) return
            when (node) {
                is JsonObject -> {
                    node["likeEndpoint"]?.jsonObject?.let { ep ->
                        val status = ep["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val hasPlaylistTarget = ep["target"]?.jsonObject?.get("playlistId") != null
                        if (hasPlaylistTarget && status.equals("INDIFFERENT", ignoreCase = true)) {
                            found = ep["removeLikeParams"]?.jsonPrimitive?.contentOrNull
                                ?: ep["params"]?.jsonPrimitive?.contentOrNull
                            if (found != null) return
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(root)
        return found
    }

    private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    private val ENHANCED_LRC_WORD_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")
    private val YRC_LINE_REGEX = Regex("""^\[(\d+),(\d+)\](.*)$""")
    private val YRC_TOKEN_REGEX = Regex("""\((\d+),(\d+),\d+\)([^(]*)""")
    private val TTML_P_REGEX = Regex(
        """<p\b([^>]*)>(.*?)</p>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val TTML_SPAN_REGEX = Regex(
        """<span\b([^>]*)>(.*?)</span>(\s*)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val TTML_ATTR_BEGIN_REGEX = Regex("""\bbegin\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val TTML_ATTR_END_REGEX = Regex("""\bend\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val TTML_ATTR_AGENT_REGEX = Regex("""\b(?:ttm:)?agent\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val TTML_XML_TAG_REGEX = Regex("""<[^>]+>""")
    private val VOWEL_CLUSTER_REGEX = Regex("""[aeiouyáéíóúàèìòùäëïöüâêîôûãõøåæœ]+""", RegexOption.IGNORE_CASE)

    private fun parseLrcTimestampMs(minStr: String, secStr: String, fracStr: String): Long? {
        val minutes = minStr.toLongOrNull() ?: return null
        val seconds = secStr.toLongOrNull() ?: return null
        val fractionMs = when (fracStr.length) {
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            3 -> fracStr.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (minutes * 60_000L) + (seconds * 1_000L) + fractionMs
    }

    /**
     * Parses standard LRC (`[mm:ss.xx] Lyric line`), multi-timestamp LRC, and Enhanced LRC
     * (`[mm:ss.xx]<mm:ss.xx>word <mm:ss.xx>word`) into sorted [SyncedLyricLine] items.
     */
    fun parseLrcSyncedLyrics(lrcText: String?): List<SyncedLyricLine> {
        if (lrcText.isNullOrBlank()) return emptyList()
        val lines = mutableListOf<SyncedLyricLine>()
        for (rawLine in lrcText.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val tagMatches = LRC_TAG_REGEX.findAll(trimmed).toList()
            if (tagMatches.isEmpty()) continue

            val rawBody = trimmed.substring(tagMatches.last().range.last + 1).trim()
            val inlineMatches = ENHANCED_LRC_WORD_REGEX.findAll(rawBody).toList()

            for (tagMatch in tagMatches) {
                val timestampMs = parseLrcTimestampMs(
                    tagMatch.groupValues[1],
                    tagMatch.groupValues[2],
                    tagMatch.groupValues[3]
                ) ?: continue

                if (inlineMatches.isNotEmpty() && tagMatches.size == 1) {
                    val rawTokens = mutableListOf<Triple<Long, String, Boolean>>()
                    for (wm in inlineMatches) {
                        val wStart = parseLrcTimestampMs(
                            wm.groupValues[1],
                            wm.groupValues[2],
                            wm.groupValues[3]
                        ) ?: continue
                        val rawChunk = wm.groupValues[4]
                        val cleanChunk = rawChunk.trim()
                        if (cleanChunk.isNotEmpty()) {
                            rawTokens.add(Triple(wStart, cleanChunk, rawChunk.endsWith(" ")))
                        }
                    }
                    if (rawTokens.isNotEmpty()) {
                        val words = rawTokens.mapIndexed { idx, (wStart, wText, spaceAfter) ->
                            val nextStart = rawTokens.getOrNull(idx + 1)?.first
                            val wEnd = if (nextStart != null && nextStart > wStart) {
                                nextStart
                            } else {
                                wStart + (wText.length * 90L).coerceIn(180L, 900L)
                            }
                            SyncedLyricWord(
                                text = wText,
                                startTimeMs = wStart,
                                endTimeMs = wEnd.coerceAtLeast(wStart + 50L),
                                isSpaceAfter = if (idx == rawTokens.lastIndex) false else spaceAfter
                            )
                        }
                        val joinedText = buildString {
                            words.forEachIndexed { idx, w ->
                                append(w.text)
                                if (w.isSpaceAfter && idx < words.lastIndex) append(' ')
                            }
                        }.trim()
                        lines.add(
                            SyncedLyricLine(
                                timeMs = timestampMs,
                                text = joinedText,
                                endTimeMs = words.lastOrNull()?.endTimeMs,
                                words = words,
                                isNativeSyllableSynced = true
                            )
                        )
                        continue
                    }
                }

                val cleanText = rawBody
                    .replace(ENHANCED_LRC_WORD_REGEX) { it.groupValues[4] }
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                lines.add(
                    SyncedLyricLine(
                        timeMs = timestampMs,
                        text = cleanText
                    )
                )
            }
        }
        val sorted = lines.sortedBy { it.timeMs }
        return sorted.filterIndexed { index, item ->
            item.text.isNotEmpty() || (index > 0 && sorted[index - 1].text.isNotEmpty())
        }
    }

    /**
     * Parses NetEase Cloud Music YRC syllable-synced lyrics:
     * `[lineStartMs,lineDurMs](wordStartMs,wordDurMs,0)syllable...`
     */
    fun parseNetEaseYrcLyrics(yrcText: String?): List<SyncedLyricLine> {
        if (yrcText.isNullOrBlank()) return emptyList()
        val lines = mutableListOf<SyncedLyricLine>()
        for (rawLine in yrcText.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("{")) continue
            val lineMatch = YRC_LINE_REGEX.matchEntire(trimmed) ?: continue
            val lineStart = lineMatch.groupValues[1].toLongOrNull() ?: continue
            val lineDur = lineMatch.groupValues[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val body = lineMatch.groupValues[3]
            val tokenMatches = YRC_TOKEN_REGEX.findAll(body).toList()
            if (tokenMatches.isEmpty()) continue

            val words = mutableListOf<SyncedLyricWord>()
            val lineTextBuilder = StringBuilder()
            for (tm in tokenMatches) {
                val wStart = tm.groupValues[1].toLongOrNull() ?: continue
                val wDur = tm.groupValues[2].toLongOrNull()?.coerceAtLeast(40L) ?: 120L
                val rawPiece = tm.groupValues[3]
                if (rawPiece.isEmpty()) continue
                val spaceAfter = rawPiece.endsWith(" ")
                val trimmedPiece = rawPiece.trim()
                if (trimmedPiece.isEmpty()) {
                    if (words.isNotEmpty()) {
                        val last = words.removeAt(words.lastIndex)
                        words.add(last.copy(isSpaceAfter = true))
                    }
                    continue
                }
                if (lineTextBuilder.isNotEmpty() && words.lastOrNull()?.isSpaceAfter == true) {
                    lineTextBuilder.append(' ')
                }
                lineTextBuilder.append(trimmedPiece)
                words.add(
                    SyncedLyricWord(
                        text = trimmedPiece,
                        startTimeMs = wStart,
                        endTimeMs = (wStart + wDur).coerceAtLeast(wStart + 50L),
                        isSpaceAfter = spaceAfter
                    )
                )
            }
            if (words.isEmpty()) continue
            // Ensure last syllable doesn't leave trailing space
            val lastIdx = words.lastIndex
            words[lastIdx] = words[lastIdx].copy(isSpaceAfter = false)
            val lineText = lineTextBuilder.toString().trim()
            if (lineText.isEmpty()) continue
            val lineEnd = (lineStart + lineDur)
                .coerceAtLeast(words.last().endTimeMs)
            lines.add(
                SyncedLyricLine(
                    timeMs = lineStart,
                    text = lineText,
                    endTimeMs = lineEnd,
                    words = words,
                    isNativeSyllableSynced = true
                )
            )
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun parseTtmlClockMs(raw: String?): Long? {
        val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (s.endsWith("ms", ignoreCase = true)) {
            return s.dropLast(2).toDoubleOrNull()?.toLong()
        }
        if (s.endsWith("s", ignoreCase = true)) {
            return (s.dropLast(1).toDoubleOrNull()?.times(1000.0))?.toLong()
        }
        val parts = s.split(':')
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.times(1000.0)?.toLong()
            2 -> {
                val mins = parts[0].toLongOrNull() ?: return null
                val secs = parts[1].toDoubleOrNull() ?: return null
                mins * 60_000L + (secs * 1000.0).toLong()
            }
            3 -> {
                val hrs = parts[0].toLongOrNull() ?: return null
                val mins = parts[1].toLongOrNull() ?: return null
                val secs = parts[2].toDoubleOrNull() ?: return null
                hrs * 3_600_000L + mins * 60_000L + (secs * 1000.0).toLong()
            }
            else -> null
        }
    }

    private fun decodeBasicXmlEntities(input: String): String {
        if (!input.contains('&')) return input
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
    }

    private val TTML_BG_SPAN_OPEN_REGEX = Regex(
        """<span\b[^>]*\b(?:ttm:)?role\s*=\s*["']x-bg["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val TTML_SPAN_TAG_TOKEN_REGEX = Regex(
        """</?span\b[^>]*>""",
        RegexOption.IGNORE_CASE
    )

    private fun extractTtmlBackgroundBlocks(pInner: String): Pair<String, List<String>> {
        if (!pInner.contains("x-bg", ignoreCase = true)) return pInner to emptyList()
        val mainOut = StringBuilder(pInner.length)
        val bgBlocks = mutableListOf<String>()
        var cursor = 0
        while (cursor < pInner.length) {
            val openMatch = TTML_BG_SPAN_OPEN_REGEX.find(pInner, cursor)
            if (openMatch == null) {
                mainOut.append(pInner, cursor, pInner.length)
                break
            }
            mainOut.append(pInner, cursor, openMatch.range.first)
            val contentStart = openMatch.range.last + 1
            var depth = 1
            var scan = contentStart
            var closed = false
            while (scan < pInner.length && depth > 0) {
                val tag = TTML_SPAN_TAG_TOKEN_REGEX.find(pInner, scan) ?: break
                val tagText = tag.value
                if (tagText.startsWith("</", ignoreCase = true)) {
                    depth--
                    if (depth == 0) {
                        bgBlocks.add(pInner.substring(contentStart, tag.range.first))
                        cursor = tag.range.last + 1
                        closed = true
                        break
                    }
                } else if (!tagText.endsWith("/>")) {
                    depth++
                }
                scan = tag.range.last + 1
            }
            if (!closed) {
                bgBlocks.add(pInner.substring(contentStart))
                break
            }
        }
        return mainOut.toString() to bgBlocks
    }

    private fun parseTtmlLeafSpans(xmlFragment: String): MutableList<SyncedLyricWord> {
        val words = mutableListOf<SyncedLyricWord>()
        for (sm in TTML_SPAN_REGEX.findAll(xmlFragment)) {
            val sAttrs = sm.groupValues[1]
            if (sm.groupValues[2].contains("<span", ignoreCase = true)) continue
            val sStart = parseTtmlClockMs(TTML_ATTR_BEGIN_REGEX.find(sAttrs)?.groupValues?.getOrNull(1))
                ?: continue
            val sEnd = parseTtmlClockMs(TTML_ATTR_END_REGEX.find(sAttrs)?.groupValues?.getOrNull(1))
                ?: (sStart + 240L)
            val rawText = decodeBasicXmlEntities(sm.groupValues[2].replace(TTML_XML_TAG_REGEX, ""))
            val trailingWs = sm.groupValues[3]
            val spaceAfter = rawText.endsWith(" ") || trailingWs.isNotEmpty()
            val clean = rawText.trim()
            if (clean.isEmpty()) continue
            words.add(
                SyncedLyricWord(
                    text = clean,
                    startTimeMs = sStart.coerceAtLeast(0L),
                    endTimeMs = sEnd.coerceAtLeast(sStart + 50L),
                    isSpaceAfter = spaceAfter
                )
            )
        }
        return words
    }

    private fun stripOuterParenthesesFromWords(words: MutableList<SyncedLyricWord>) {
        if (words.isEmpty()) return
        val first = words.first().text
        val last = words.last().text
        if (first.startsWith("(") && last.endsWith(")")) {
            if (words.size == 1) {
                val stripped = first.removePrefix("(").removeSuffix(")").trim()
                if (stripped.isNotEmpty()) {
                    words[0] = words[0].copy(text = stripped)
                }
            } else {
                val newFirst = first.removePrefix("(").trimStart()
                if (newFirst.isNotEmpty()) {
                    words[0] = words[0].copy(text = newFirst)
                } else {
                    words.removeAt(0)
                }
                if (words.isNotEmpty()) {
                    val lastIdx = words.lastIndex
                    val newLast = words[lastIdx].text.removeSuffix(")").trimEnd()
                    if (newLast.isNotEmpty()) {
                        words[lastIdx] = words[lastIdx].copy(text = newLast)
                    } else {
                        words.removeAt(lastIdx)
                    }
                }
            }
        }
        if (words.isNotEmpty()) {
            val lastIdx = words.lastIndex
            words[lastIdx] = words[lastIdx].copy(isSpaceAfter = false)
        }
    }

    private fun joinSyncedWords(words: List<SyncedLyricWord>): String {
        if (words.isEmpty()) return ""
        return buildString {
            words.forEachIndexed { idx, w ->
                append(w.text)
                if (w.isSpaceAfter && idx < words.lastIndex) append(' ')
            }
        }.trim()
    }

    /**
     * Parses TTML word/syllable-synced XML payloads including simultaneous `<span ttm:role="x-bg">`
     * background vocals and ad-libs:
     * `<p begin="..." end="..."><span begin="..." end="...">word</span> <span ttm:role="x-bg">...</span></p>`.
     */
    fun parseTtmlSyllableLyrics(ttmlXml: String?): List<SyncedLyricLine> {
        if (ttmlXml.isNullOrBlank() || !ttmlXml.contains("<p", ignoreCase = true)) return emptyList()
        val lines = mutableListOf<SyncedLyricLine>()
        var primaryAgent: String? = null
        for (pMatch in TTML_P_REGEX.findAll(ttmlXml)) {
            val pAttrs = pMatch.groupValues[1]
            val pInner = pMatch.groupValues[2]
            val pStart = parseTtmlClockMs(TTML_ATTR_BEGIN_REGEX.find(pAttrs)?.groupValues?.getOrNull(1))
            val pEnd = parseTtmlClockMs(TTML_ATTR_END_REGEX.find(pAttrs)?.groupValues?.getOrNull(1))
            val rawAgent = TTML_ATTR_AGENT_REGEX.find(pAttrs)?.groupValues?.getOrNull(1)?.trim()
                ?.lowercase(Locale.US)
            if (primaryAgent == null && !rawAgent.isNullOrEmpty() && rawAgent != "v1000") {
                primaryAgent = rawAgent
            }
            val isOppositeVoice = when {
                rawAgent.isNullOrEmpty() -> false
                rawAgent == "v1" || rawAgent == "v1000" -> false
                rawAgent == "v2" || rawAgent == "v3" || rawAgent == "v4" -> true
                primaryAgent != null && rawAgent != primaryAgent -> true
                else -> false
            }

            val (mainInner, bgBlocks) = extractTtmlBackgroundBlocks(pInner)
            val words = parseTtmlLeafSpans(mainInner)

            val bgWords = mutableListOf<SyncedLyricWord>()
            val bgPlainParts = mutableListOf<String>()
            for (bgXml in bgBlocks) {
                val parsedBg = parseTtmlLeafSpans(bgXml)
                if (parsedBg.isNotEmpty()) {
                    if (bgWords.isNotEmpty()) {
                        val lastIdx = bgWords.lastIndex
                        bgWords[lastIdx] = bgWords[lastIdx].copy(isSpaceAfter = true)
                    }
                    bgWords.addAll(parsedBg)
                } else {
                    val plainBg = decodeBasicXmlEntities(bgXml.replace(TTML_XML_TAG_REGEX, " "))
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                        .removeSurrounding("(", ")")
                        .trim()
                    if (plainBg.isNotEmpty()) bgPlainParts.add(plainBg)
                }
            }
            stripOuterParenthesesFromWords(bgWords)
            val bgText = joinSyncedWords(bgWords).ifBlank { bgPlainParts.joinToString(" ").trim() }
                .removePrefix("[bg:").removeSuffix("]").trim()
                .removeSurrounding("(", ")").trim()
                .takeIf { it.isNotBlank() }
            val bgStartMs = bgWords.firstOrNull()?.startTimeMs
            val bgEndMs = bgWords.lastOrNull()?.endTimeMs

            if (words.isNotEmpty()) {
                val lastIdx = words.lastIndex
                words[lastIdx] = words[lastIdx].copy(isSpaceAfter = false)
                val joined = joinSyncedWords(words)
                val lineStart = pStart ?: words.first().startTimeMs
                val maxEnd = maxOf(
                    pEnd ?: 0L,
                    words.last().endTimeMs,
                    bgEndMs ?: 0L
                ).coerceAtLeast(lineStart + 100L)
                if (joined.isNotEmpty()) {
                    lines.add(
                        SyncedLyricLine(
                            timeMs = lineStart.coerceAtLeast(0L),
                            text = joined,
                            endTimeMs = maxEnd,
                            words = words,
                            isNativeSyllableSynced = true,
                            backgroundText = bgText,
                            backgroundWords = bgWords,
                            backgroundStartTimeMs = bgStartMs,
                            backgroundEndTimeMs = bgEndMs,
                            isOppositeVoice = isOppositeVoice
                        )
                    )
                }
            } else if (bgWords.isNotEmpty()) {
                // Standalone background vocal paragraph with no lead vocal
                val lineStart = pStart ?: bgWords.first().startTimeMs
                val lineEnd = (pEnd ?: bgWords.last().endTimeMs).coerceAtLeast(lineStart + 100L)
                val joinedBg = joinSyncedWords(bgWords)
                if (joinedBg.isNotEmpty()) {
                    lines.add(
                        SyncedLyricLine(
                            timeMs = lineStart.coerceAtLeast(0L),
                            text = joinedBg,
                            endTimeMs = lineEnd,
                            words = bgWords,
                            isNativeSyllableSynced = true,
                            isOppositeVoice = isOppositeVoice
                        )
                    )
                }
            } else if (pStart != null) {
                val plainLine = decodeBasicXmlEntities(mainInner.replace(TTML_XML_TAG_REGEX, " "))
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                if (plainLine.isNotEmpty()) {
                    lines.add(
                        SyncedLyricLine(
                            timeMs = pStart.coerceAtLeast(0L),
                            text = plainLine,
                            endTimeMs = pEnd?.takeIf { it > pStart },
                            backgroundText = bgText,
                            backgroundWords = bgWords,
                            backgroundStartTimeMs = bgStartMs,
                            backgroundEndTimeMs = bgEndMs,
                            isOppositeVoice = isOppositeVoice
                        )
                    )
                }
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    /**
     * Parses LyricsPlus v2 JSON (`{"type":"Word"|"Line","lyrics":[{"time":...,"duration":...,"text":...,"syllabus":[...],"element":{...}}]}`)
     * into authentic syllable-synced or line-synced [SyncedLyricLine] items with full support for
     * simultaneous background vocals (`isBackground: true`) and duet vocalist roles.
     */
    fun parseLyricsPlusJson(rawJson: String?): List<SyncedLyricLine> {
        val raw = rawJson?.trim()?.takeIf { it.startsWith("{") } ?: return emptyList()
        val root = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonObject }
            .getOrNull() ?: return emptyList()
        val lyricsArr = root["lyrics"] as? JsonArray ?: return emptyList()
        val isWordType = root["type"]?.jsonPrimitive?.contentOrNull?.equals("Word", ignoreCase = true) == true

        val lines = mutableListOf<SyncedLyricLine>()
        for (entryEl in lyricsArr) {
            val obj = entryEl as? JsonObject ?: continue
            val lineStartMs = obj["time"]?.jsonPrimitive?.longOrNull?.coerceAtLeast(0L) ?: continue
            val lineDurMs = obj["duration"]?.jsonPrimitive?.longOrNull?.coerceAtLeast(0L) ?: 0L
            val rawLineText = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val elementObj = obj["element"] as? JsonObject
            val wholeLineIsBg = elementObj?.get("isBackground")?.jsonPrimitive?.booleanOrNull == true
            val singerTag = (elementObj?.get("singer")?.jsonPrimitive?.contentOrNull
                ?: elementObj?.get("agent")?.jsonPrimitive?.contentOrNull
                ?: obj["singer"]?.jsonPrimitive?.contentOrNull)
                ?.trim()?.lowercase(Locale.US)
            val isOppositeVoice = (elementObj?.get("oppositeTurn")?.jsonPrimitive?.booleanOrNull == true) ||
                (obj["oppositeTurn"]?.jsonPrimitive?.booleanOrNull == true) ||
                singerTag == "v2" || singerTag == "v3" || singerTag == "v4"
            val syllabusArr = obj["syllabus"] as? JsonArray

            val mainWords = mutableListOf<SyncedLyricWord>()
            val bgWords = mutableListOf<SyncedLyricWord>()

            if (syllabusArr != null && syllabusArr.isNotEmpty()) {
                for (sylEl in syllabusArr) {
                    val sylObj = sylEl as? JsonObject ?: continue
                    val sylStart = sylObj["time"]?.jsonPrimitive?.longOrNull?.coerceAtLeast(0L) ?: continue
                    val sylDur = sylObj["duration"]?.jsonPrimitive?.longOrNull?.coerceAtLeast(40L) ?: 150L
                    val rawPiece = sylObj["text"]?.jsonPrimitive?.contentOrNull ?: continue
                    val isBgSyl = wholeLineIsBg ||
                        (sylObj["isBackground"]?.jsonPrimitive?.booleanOrNull == true)
                    val targetList = if (isBgSyl) bgWords else mainWords

                    if (rawPiece.isBlank()) {
                        if (targetList.isNotEmpty()) {
                            val lastIdx = targetList.lastIndex
                            targetList[lastIdx] = targetList[lastIdx].copy(isSpaceAfter = true)
                        }
                        continue
                    }
                    val spaceAfter = rawPiece.endsWith(" ")
                    val trimmedPiece = rawPiece.trim()
                    if (trimmedPiece.isEmpty()) continue
                    targetList.add(
                        SyncedLyricWord(
                            text = trimmedPiece,
                            startTimeMs = sylStart,
                            endTimeMs = (sylStart + sylDur).coerceAtLeast(sylStart + 40L),
                            isSpaceAfter = spaceAfter
                        )
                    )
                }
            }

            if (mainWords.isNotEmpty()) {
                val lastIdx = mainWords.lastIndex
                mainWords[lastIdx] = mainWords[lastIdx].copy(isSpaceAfter = false)
            }
            stripOuterParenthesesFromWords(bgWords)

            // If this whole entry is a background vocal overlapping or immediately following the previous main line,
            // attach it directly to the previous line so both display & animate simultaneously.
            if (mainWords.isEmpty() && bgWords.isNotEmpty() && lines.isNotEmpty()) {
                val prev = lines.last()
                val prevEnd = prev.endTimeMs ?: (prev.timeMs + 3_000L)
                if (!prev.hasBackgroundVocal && lineStartMs <= prevEnd + 450L) {
                    val bgText = joinSyncedWords(bgWords).ifBlank {
                        rawLineText.removeSurrounding("(", ")").trim()
                    }.removePrefix("[bg:").removeSuffix("]").trim().removeSurrounding("(", ")").trim()
                    val bgStart = bgWords.first().startTimeMs
                    val bgEnd = bgWords.last().endTimeMs
                    lines[lines.lastIndex] = prev.copy(
                        endTimeMs = maxOf(prevEnd, bgEnd),
                        backgroundText = bgText.takeIf { it.isNotBlank() },
                        backgroundWords = bgWords,
                        backgroundStartTimeMs = bgStart,
                        backgroundEndTimeMs = bgEnd
                    )
                    continue
                }
            }

            val mainText = when {
                mainWords.isNotEmpty() -> joinSyncedWords(mainWords)
                wholeLineIsBg && bgWords.isNotEmpty() -> joinSyncedWords(bgWords)
                else -> rawLineText
            }
            if (mainText.isBlank()) continue

            val effectiveWords = when {
                mainWords.isNotEmpty() -> mainWords
                wholeLineIsBg && bgWords.isNotEmpty() -> bgWords
                else -> emptyList()
            }
            val effectiveBgWords = if (mainWords.isNotEmpty()) bgWords else emptyList()
            val effectiveBgText = if (effectiveBgWords.isNotEmpty()) {
                joinSyncedWords(effectiveBgWords)
                    .removePrefix("[bg:").removeSuffix("]").trim()
                    .removeSurrounding("(", ")").trim()
                    .takeIf { it.isNotBlank() }
            } else {
                null
            }
            val lineEndMs = maxOf(
                lineStartMs + lineDurMs,
                effectiveWords.lastOrNull()?.endTimeMs ?: 0L,
                effectiveBgWords.lastOrNull()?.endTimeMs ?: 0L
            ).takeIf { it > lineStartMs }

            lines.add(
                SyncedLyricLine(
                    timeMs = lineStartMs,
                    text = mainText,
                    endTimeMs = lineEndMs,
                    words = if (isWordType || effectiveWords.isNotEmpty()) effectiveWords else emptyList(),
                    isNativeSyllableSynced = effectiveWords.isNotEmpty(),
                    backgroundText = effectiveBgText,
                    backgroundWords = effectiveBgWords,
                    backgroundStartTimeMs = effectiveBgWords.firstOrNull()?.startTimeMs,
                    backgroundEndTimeMs = effectiveBgWords.lastOrNull()?.endTimeMs,
                    isOppositeVoice = isOppositeVoice
                )
            )
        }
        return lines.sortedBy { it.timeMs }
    }

    /**
     * Parses Musixmatch `richsync_body` JSON (`[{"ts":12.3,"te":15.8,"l":[{"c":"Hello","o":0.0},...],"x":"Hello world"}]`)
     * into authentic syllable/word-synced [SyncedLyricLine] items.
     */
    fun parseMusixmatchRichSync(richSyncBody: String?): List<SyncedLyricLine> {
        val raw = richSyncBody?.trim()?.takeIf { it.startsWith("[") } ?: return emptyList()
        val arr = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonArray }
            .getOrNull() ?: return emptyList()
        val lines = mutableListOf<SyncedLyricLine>()
        for (item in arr) {
            val obj = item as? JsonObject ?: continue
            val tsSec = obj["ts"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: continue
            val teSec = obj["te"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            val lineStartMs = (tsSec * 1000.0).toLong().coerceAtLeast(0L)
            val lineEndMs = teSec?.let { (it * 1000.0).toLong() }?.takeIf { it > lineStartMs }
            val lineTextFallback = obj["x"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val tokensArr = obj["l"] as? JsonArray ?: continue

            val rawParts = mutableListOf<Pair<Long, String>>()
            for (tokEl in tokensArr) {
                val tokObj = tokEl as? JsonObject ?: continue
                val c = tokObj["c"]?.jsonPrimitive?.contentOrNull ?: continue
                val offsetSec = tokObj["o"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0
                val absMs = lineStartMs + (offsetSec * 1000.0).toLong().coerceAtLeast(0L)
                rawParts.add(absMs to c)
            }
            if (rawParts.isEmpty()) continue

            val words = mutableListOf<SyncedLyricWord>()
            for (i in rawParts.indices) {
                val (startMs, chunk) = rawParts[i]
                val nextStartMs = rawParts.getOrNull(i + 1)?.first
                val endMs = when {
                    nextStartMs != null && nextStartMs > startMs -> nextStartMs
                    lineEndMs != null && lineEndMs > startMs -> lineEndMs
                    else -> startMs + (chunk.trim().length * 80L).coerceIn(160L, 650L)
                }
                if (chunk.isBlank()) {
                    if (words.isNotEmpty()) {
                        val last = words.removeAt(words.lastIndex)
                        words.add(last.copy(isSpaceAfter = true))
                    }
                    continue
                }
                val trailingSpace = chunk.endsWith(" ")
                val cleaned = chunk.trim()
                if (cleaned.isEmpty()) continue
                words.add(
                    SyncedLyricWord(
                        text = cleaned,
                        startTimeMs = startMs,
                        endTimeMs = endMs.coerceAtLeast(startMs + 40L),
                        isSpaceAfter = trailingSpace
                    )
                )
            }
            if (words.isEmpty()) continue
            val lastIdx = words.lastIndex
            words[lastIdx] = words[lastIdx].copy(isSpaceAfter = false)
            val text = lineTextFallback.ifBlank {
                buildString {
                    words.forEachIndexed { idx, w ->
                        append(w.text)
                        if (w.isSpaceAfter && idx < words.lastIndex) append(' ')
                    }
                }.trim()
            }
            if (text.isEmpty()) continue
            lines.add(
                SyncedLyricLine(
                    timeMs = lineStartMs,
                    text = text,
                    endTimeMs = (lineEndMs ?: words.last().endTimeMs).coerceAtLeast(words.last().endTimeMs),
                    words = words,
                    isNativeSyllableSynced = true
                )
            )
        }
        return lines.sortedBy { it.timeMs }
    }

    /**
     * Populates missing `endTimeMs` boundaries on [SyncedLyricLine] items without ever synthesizing
     * fake word/syllable timings. Native syllable-synced lines keep their real provider timings;
     * line-synced lines remain cleanly line-synced (`words = emptyList()`, `isNativeSyllableSynced = false`).
     */
    fun fillLineEndTimes(lines: List<SyncedLyricLine>): List<SyncedLyricLine> {
        if (lines.isEmpty()) return emptyList()
        return lines.mapIndexed { index, line ->
            val nextLine = lines.getOrNull(index + 1)
            val nextLineStart = nextLine?.timeMs
            val isDuetOverlap = nextLine != null && nextLine.isOppositeVoice != line.isOppositeVoice
            if (line.isNativeSyllableSynced && line.words.isNotEmpty()) {
                val rawEnd = maxOf(
                    line.endTimeMs ?: 0L,
                    line.words.last().endTimeMs,
                    line.backgroundEndTimeMs ?: 0L,
                    line.backgroundWords.lastOrNull()?.endTimeMs ?: 0L
                ).coerceAtLeast(line.timeMs + 100L)
                // Resolve overlapping non-duet endTimeMs/startTimeMs boundaries cleanly
                val resolvedEnd = if (!isDuetOverlap && nextLineStart != null && nextLineStart > line.timeMs + 120L && rawEnd > nextLineStart) {
                    nextLineStart
                } else {
                    rawEnd
                }
                return@mapIndexed line.copy(endTimeMs = resolvedEnd)
            }
            val cleanText = line.text.trim()
            val estimatedMs = (cleanText.length * 75L + 700L).coerceIn(900L, 5_500L)
            val rawEnd = when {
                line.endTimeMs != null && line.endTimeMs > line.timeMs + 100L -> line.endTimeMs
                nextLineStart != null && nextLineStart > line.timeMs + 200L -> {
                    val gap = nextLineStart - line.timeMs
                    if (gap <= 6_000L) (nextLineStart - 40L).coerceAtLeast(line.timeMs + 200L)
                    else line.timeMs + minOf(estimatedMs, gap - 600L)
                }
                else -> line.timeMs + estimatedMs
            }
            val resolvedEnd = if (!isDuetOverlap && nextLineStart != null && nextLineStart > line.timeMs + 120L && rawEnd > nextLineStart) {
                nextLineStart
            } else {
                rawEnd
            }
            line.copy(
                endTimeMs = resolvedEnd,
                words = emptyList(),
                isNativeSyllableSynced = false
            )
        }
    }

    /**
     * Walks a `/youtubei/v1/next` (or watch-panel) response looking for `playlistPanelVideoWrapperRenderer`
     * nodes and returns a linked `MUSIC_VIDEO_TYPE_ATV` `videoId` from `counterpart` (or `primaryRenderer`).
     */
    fun extractCounterpartAtvVideoId(
        root: JsonObject,
        targetVideoId: String? = null
    ): String? {
        var foundAtvId: String? = null

        fun inspectPanelRenderer(panelObj: JsonObject?): Pair<String, String?>? {
            val watchEndpoint = panelObj
                ?.get("navigationEndpoint")?.jsonObject
                ?.get("watchEndpoint")?.jsonObject
                ?: return null
            val vid = watchEndpoint["videoId"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: return null
            val mvt = watchEndpoint["watchEndpointMusicSupportedConfigs"]
                ?.jsonObject?.get("watchEndpointMusicConfig")
                ?.jsonObject?.get("musicVideoType")
                ?.jsonPrimitive?.contentOrNull
            return vid to mvt
        }

        fun visit(node: JsonElement?) {
            if (foundAtvId != null) return
            when (node) {
                is JsonObject -> {
                    node["playlistPanelVideoWrapperRenderer"]?.jsonObject?.let { wrapper ->
                        val primary = inspectPanelRenderer(
                            wrapper["primaryRenderer"]?.jsonObject?.get("playlistPanelVideoRenderer")?.jsonObject
                        )
                        val counterparts = wrapper["counterpart"]?.jsonArray.orEmpty().mapNotNull { entry ->
                            inspectPanelRenderer(
                                entry.jsonObject["counterpartRenderer"]
                                    ?.jsonObject?.get("playlistPanelVideoRenderer")?.jsonObject
                            )
                        }
                        val allEntries = listOfNotNull(primary) + counterparts
                        val matchesTarget = targetVideoId.isNullOrBlank() ||
                            allEntries.any { it.first == targetVideoId }
                        if (matchesTarget) {
                            allEntries.firstOrNull { it.second == Track.MUSIC_VIDEO_TYPE_ATV }?.let {
                                foundAtvId = it.first
                                return
                            }
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root)
        return foundAtvId
    }

    private fun JsonArray.sortedRunsFrom(startIndex: Int): List<JsonElement> {
        if (size <= startIndex) return emptyList()
        val combined = mutableListOf<JsonElement>()
        for (i in startIndex until size) {
            val runs = getOrNull(i)
                ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
                ?.jsonObject?.get("text")
                ?.jsonObject?.get("runs")
                ?.jsonArray
            if (runs != null) {
                combined.addAll(runs)
            }
        }
        return combined
    }

    private fun extractVideoId(renderer: JsonObject): String? {
        renderer["playlistItemData"]
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        renderer["navigationEndpoint"]
            ?.jsonObject?.get("watchEndpoint")
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        renderer["overlay"]
            ?.jsonObject?.get("musicItemThumbnailOverlayRenderer")
            ?.jsonObject?.get("content")
            ?.jsonObject?.get("musicPlayButtonRenderer")
            ?.jsonObject?.get("playNavigationEndpoint")
            ?.jsonObject?.get("watchEndpoint")
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        val firstFlexRuns = renderer["flexColumns"]?.jsonArray
            ?.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
        firstFlexRuns?.firstOrNull()
            ?.jsonObject?.get("navigationEndpoint")
            ?.jsonObject?.get("watchEndpoint")
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        val menuItems = renderer["menu"]
            ?.jsonObject?.get("menuRenderer")
            ?.jsonObject?.get("items")?.jsonArray
        if (menuItems != null) {
            for (item in menuItems) {
                val itemObj = item.jsonObject
                val navVideoId = itemObj["menuNavigationItemRenderer"]
                    ?.jsonObject?.get("navigationEndpoint")
                    ?.jsonObject?.get("watchEndpoint")
                    ?.jsonObject?.get("videoId")
                    ?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                if (navVideoId != null) return navVideoId

                val queueVideoId = itemObj["menuServiceItemRenderer"]
                    ?.jsonObject?.get("serviceEndpoint")
                    ?.jsonObject?.get("queueAddEndpoint")
                    ?.jsonObject?.get("queueTarget")
                    ?.jsonObject?.get("videoId")
                    ?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                if (queueVideoId != null) return queueVideoId
            }
        }

        return null
    }

    /**
     * Audits all standard InnerTube thumbnail paths (`thumbnailRenderer`, `thumbnail`,
     * `foregroundThumbnail`, `background`, direct `thumbnails`) across `musicThumbnailRenderer`,
     * `croppedSquareThumbnailRenderer`, etc., and returns the **unmodified largest URL**
     * (normalized to `https:`) so `ArtworkLoader` can both upscale and fall back cleanly
     * to the original untouched YouTube URL if upscaling fails.
     */
    private fun extractBestThumbnailUrl(renderer: JsonObject): String? {
        val candidateNodes = listOfNotNull(
            renderer["thumbnailRenderer"],
            renderer["thumbnail"],
            renderer["foregroundThumbnail"],
            renderer["background"],
            renderer["thumbnails"]
        )
        for (candidate in candidateNodes) {
            if (candidate is JsonArray) {
                selectLargestThumbnailUrl(candidate)?.let { return it }
            } else {
                val arrays = findAllThumbnailsArrays(candidate)
                for (arr in arrays) {
                    selectLargestThumbnailUrl(arr)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findAllThumbnailsArrays(element: JsonElement?): List<JsonArray> {
        val results = mutableListOf<JsonArray>()
        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["thumbnails"]?.jsonArray?.takeIf { it.isNotEmpty() }?.let { results.add(it) }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(element)
        return results
    }

    private fun selectLargestThumbnailUrl(thumbnails: JsonArray?): String? {
        if (thumbnails == null || thumbnails.isEmpty()) return null
        val validNodes = thumbnails
            .mapNotNull { it as? JsonObject }
            .filter { !it["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
        if (validNodes.isEmpty()) return null

        val bestNode = validNodes.maxByOrNull { node ->
            val width = node["width"]?.jsonPrimitive?.intOrNull ?: 0
            val height = node["height"]?.jsonPrimitive?.intOrNull ?: 0
            width * height
        } ?: validNodes.last()

        val rawUrl = bestNode["url"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null
        return if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
    }

    fun parseDurationSeconds(text: String): Int? {
        val parts = text.split(":", ".").map { it.toIntOrNull() ?: return null }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    /**
     * Parses a `/youtubei/v1/player` JSON response and selects the adaptive audio-only stream
     * matching [quality] (`HIGH` = Opus 251 / highest bitrate, `MEDIUM` = ~128 kbps balanced,
     * `LOW` = ~48–64 kbps Data Saver).
     */
    fun parsePlayerStreamInfo(
        videoId: String,
        root: JsonObject,
        userAgent: String,
        quality: AudioQuality = AudioQuality.HIGH,
        preferM4aFallback: Boolean = false
    ): Result<StreamInfo> {
        val playabilityObj = root["playabilityStatus"]?.jsonObject
        val status = playabilityObj?.get("status")?.jsonPrimitive?.contentOrNull
        val streamingData = root["streamingData"]?.jsonObject
        val isAutoConfirmableWarning = (status == "CONTENT_CHECK_REQUIRED" || status == "AGE_CHECK_REQUIRED") &&
            streamingData != null
        if (status != "OK" && !isAutoConfirmableWarning) {
            val reason = playabilityObj?.get("reason")?.jsonPrimitive?.contentOrNull
                ?: status
                ?: "Unknown playability status"
            return Result.failure(IllegalStateException("Playability $status: $reason"))
        }

        if (streamingData == null) {
            return Result.failure(IllegalStateException("Missing streamingData for $videoId"))
        }

        val adaptiveFormats = streamingData["adaptiveFormats"]?.jsonArray ?: JsonArray(emptyList())
        val formats = streamingData["formats"]?.jsonArray ?: JsonArray(emptyList())

        val durationSeconds = root["videoDetails"]
            ?.jsonObject?.get("lengthSeconds")
            ?.jsonPrimitive?.contentOrNull
            ?.toIntOrNull()

        val audioFormats = adaptiveFormats
            .mapNotNull { it as? JsonObject }
            .filter { format ->
                val mime = format["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = format["url"]?.jsonPrimitive?.contentOrNull
                mime.startsWith("audio/") && !url.isNullOrBlank()
            }

        fun formatBitrate(format: JsonObject): Int {
            return format["averageBitrate"]?.jsonPrimitive?.intOrNull
                ?: format["bitrate"]?.jsonPrimitive?.intOrNull
                ?: 0
        }

        fun codecPriority(format: JsonObject): Int {
            val mime = format["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val itag = format["itag"]?.jsonPrimitive?.intOrNull
            if (preferM4aFallback) {
                return when {
                    itag == 140 || itag == 141 -> 4
                    mime.contains("mp4a", ignoreCase = true) -> 3
                    mime.contains("opus", ignoreCase = true) -> 1
                    else -> 0
                }
            }
            return when {
                itag == 251 && quality == AudioQuality.HIGH -> 3
                mime.contains("opus", ignoreCase = true) -> 2
                mime.contains("mp4a", ignoreCase = true) -> 2
                else -> 1
            }
        }

        val selectableFormats = if (preferM4aFallback) {
            audioFormats.filter { format ->
                val mime = format["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val itag = format["itag"]?.jsonPrimitive?.intOrNull
                itag == 140 || itag == 141 || itag == 139 || mime.contains("mp4a", ignoreCase = true)
            }.ifEmpty { audioFormats }
        } else {
            audioFormats
        }

        val bestAudioFormat = when (quality) {
            AudioQuality.HIGH -> {
                selectableFormats.maxWithOrNull(
                    compareBy<JsonObject> { codecPriority(it) }
                        .thenBy { formatBitrate(it) }
                )
            }

            AudioQuality.MEDIUM -> {
                val target = AudioQuality.MEDIUM.targetBitrateBps
                selectableFormats.minWithOrNull(
                    compareBy<JsonObject> {
                        val br = formatBitrate(it)
                        val distance = kotlin.math.abs(br - target)
                        // Slight penalty if bitrate is way above 160 kbps when a ~128k stream exists
                        if (br > 175_000) distance + 40_000 else distance
                    }.thenByDescending { codecPriority(it) }
                )
            }

            AudioQuality.LOW -> {
                selectableFormats.minWithOrNull(
                    compareBy<JsonObject> {
                        val br = formatBitrate(it)
                        if (br <= 0) Int.MAX_VALUE else br
                    }.thenByDescending { codecPriority(it) }
                )
            }
        }
            ?: formats
                .mapNotNull { it as? JsonObject }
                .firstOrNull { !it["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
            ?: return Result.failure(
                IllegalStateException("No direct audio stream URL returned for $videoId")
            )

        val streamUrl = bestAudioFormat["url"]!!.jsonPrimitive.content
        val mimeType = bestAudioFormat["mimeType"]?.jsonPrimitive?.contentOrNull
            ?.substringBefore(";")
            ?.trim()
            ?: "audio/webm"
        val bitrate = bestAudioFormat["bitrate"]?.jsonPrimitive?.intOrNull
            ?: bestAudioFormat["averageBitrate"]?.jsonPrimitive?.intOrNull
            ?: 128_000
        val contentLength = bestAudioFormat["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            ?: bestAudioFormat["contentLength"]?.jsonPrimitive?.longOrNull

        val expireSeconds = EXPIRE_PARAM_REGEX.find(streamUrl)
            ?.groupValues?.getOrNull(1)
            ?.toLongOrNull()
        val expiresAtEpochMs = if (expireSeconds != null) {
            expireSeconds * 1000L
        } else {
            System.currentTimeMillis() + 5 * 3600 * 1000L
        }

        return Result.success(
            StreamInfo(
                videoId = videoId,
                streamUrl = streamUrl,
                mimeType = mimeType,
                bitrate = bitrate,
                contentLength = contentLength,
                durationSeconds = durationSeconds,
                expiresAtEpochMs = expiresAtEpochMs,
                userAgent = userAgent
            )
        )
    }

    data class PlayerVideoDetails(
        val status: String? = null,
        val reason: String? = null,
        val title: String? = null,
        val author: String? = null,
        val lengthSeconds: Int? = null
    )

    fun extractPlayerVideoDetails(root: JsonObject): PlayerVideoDetails {
        val playabilityObj = root["playabilityStatus"]?.jsonObject
        val detailsObj = root["videoDetails"]?.jsonObject
        return PlayerVideoDetails(
            status = playabilityObj?.get("status")?.jsonPrimitive?.contentOrNull,
            reason = playabilityObj?.get("reason")?.jsonPrimitive?.contentOrNull,
            title = detailsObj?.get("title")?.jsonPrimitive?.contentOrNull,
            author = detailsObj?.get("author")?.jsonPrimitive?.contentOrNull,
            lengthSeconds = detailsObj?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        )
    }

    data class YouTubeWebVideoCandidate(
        val videoId: String,
        val title: String,
        val owner: String,
        val durationSeconds: Int?,
        val viewCount: Long
    )

    /**
     * Parses `videoRenderer` entries from a standard YouTube (`www.youtube.com/youtubei/v1/search`)
     * response for strictly verified duration/artist/title stream rescue when an official `- Topic`
     * Art Track is geo-restricted behind Music Premium.
     */
    fun parseYouTubeWebSearchCandidates(root: JsonObject): List<YouTubeWebVideoCandidate> {
        val candidates = mutableListOf<YouTubeWebVideoCandidate>()
        val seenIds = mutableSetOf<String>()
        val digitsRegex = Regex("""[\d,]+""")

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["videoRenderer"]?.jsonObject?.let { vr ->
                        val vid = vr["videoId"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                        val title = vr["title"]?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                        val owner = vr["ownerText"]?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                            ?: vr["longBylineText"]?.jsonObject
                                ?.get("runs")?.jsonArray
                                ?.let(::joinRunsText)
                            ?: ""
                        val durText = vr["lengthText"]?.jsonObject
                            ?.get("simpleText")?.jsonPrimitive?.contentOrNull
                            ?: vr["lengthText"]?.jsonObject
                                ?.get("runs")?.jsonArray
                                ?.let(::joinRunsText)
                        val durationSeconds = durText?.let(::parseDurationSeconds)
                        val viewsText = vr["viewCountText"]?.jsonObject
                            ?.get("simpleText")?.jsonPrimitive?.contentOrNull
                            ?: vr["viewCountText"]?.jsonObject
                                ?.get("runs")?.jsonArray
                                ?.let(::joinRunsText)
                            ?: ""
                        val viewCount = digitsRegex.find(viewsText)
                            ?.value
                            ?.replace(",", "")
                            ?.toLongOrNull()
                            ?: 0L

                        if (vid != null && !title.isNullOrBlank() && seenIds.add(vid)) {
                            candidates.add(
                                YouTubeWebVideoCandidate(
                                    videoId = vid,
                                    title = title,
                                    owner = owner,
                                    durationSeconds = durationSeconds,
                                    viewCount = viewCount
                                )
                            )
                        }
                        return
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }

        visit(root["contents"])
        return candidates
    }
}
