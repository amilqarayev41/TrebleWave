package com.amil.treblewave.data.remote

import com.amil.treblewave.domain.model.AlbumPage
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.ArtistPage
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.SearchResults
import com.amil.treblewave.domain.model.StreamInfo
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.domain.util.ThumbnailUtils
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object InnerTubeParser {

    private val DURATION_REGEX = Regex("""^\d+[:.]\d{2}([:.]\d{2})?$""")
    private val YEAR_REGEX = Regex("""^(19|20)\d{2}$""")
    private val COUNT_SUFFIX_REGEX = Regex(
        """^\d+([.,]\d+)?[KMBkmb]?\s*(views|plays|listeners|subscribers|songs|tracks|episodes)$""",
        RegexOption.IGNORE_CASE
    )
    private val EXPIRE_PARAM_REGEX = Regex("""[?&]expire=(\d+)""")
    private val TRACK_COUNT_REGEX = Regex("""(\d+)\s+(track|song)""", RegexOption.IGNORE_CASE)
    private val IGNORED_METADATA_LABELS = setOf(
        "•", "·", "|", "-", "song", "songs", "video", "videos", "album", "albums",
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

    fun extractContinuationToken(root: JsonObject): String? {
        var token: String? = null
        fun visit(node: JsonElement?) {
            if (token != null) return
            when (node) {
                is JsonObject -> {
                    val candidate = node["nextContinuationData"]
                        ?.jsonObject?.get("continuation")
                        ?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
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
        return token
    }

    /**
     * Parses the authenticated user's account display name/handle from `/account/account_menu`.
     */
    fun parseAccountName(root: JsonObject): String? {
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

        val handleOrEmail = header["channelHandle"]?.jsonObject
            ?.get("runs")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.contentOrNull
            ?: header["email"]?.jsonObject
                ?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull

        return when {
            !name.isNullOrBlank() && !handleOrEmail.isNullOrBlank() -> "$name ($handleOrEmail)"
            !name.isNullOrBlank() -> name
            !handleOrEmail.isNullOrBlank() -> handleOrEmail
            else -> null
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
     * Extracts a list of playable [Track] items from a YouTube Music `/youtubei/v1/search` response.
     */
    fun parseSearchTracks(root: JsonObject): List<Track> {
        return parseSearchResults(root).songs
    }

    /**
     * Parses a YouTube Music `/youtubei/v1/search` response into structured [SearchResults]
     * containing [ArtistItem]s, Album [Playlist]s, and playable [Track]s.
     */
    fun parseSearchResults(root: JsonObject): SearchResults {
        val artists = mutableListOf<ArtistItem>()
        val albums = mutableListOf<Playlist>()
        val songs = mutableListOf<Track>()

        val seenArtistIds = mutableSetOf<String>()
        val seenAlbumIds = mutableSetOf<String>()
        val seenSongIds = mutableSetOf<String>()

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["musicCardShelfRenderer"]?.jsonObject?.let { card ->
                        parseCardShelfResult(
                            card = card,
                            onArtist = { artist ->
                                if (seenArtistIds.add(artist.artistId)) artists.add(artist)
                            },
                            onAlbum = { album ->
                                if (seenAlbumIds.add(album.playlistId)) albums.add(album)
                            },
                            onTrack = { track ->
                                if (seenSongIds.add(track.videoId)) songs.add(track)
                            }
                        )
                    }

                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        val topBrowseEndpoint = renderer["navigationEndpoint"]
                            ?.jsonObject?.get("browseEndpoint")?.jsonObject
                        val browseId = topBrowseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(topBrowseEndpoint)

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseResponsiveArtistItem(renderer)?.let { artist ->
                                    if (seenArtistIds.add(artist.artistId)) {
                                        artists.add(artist)
                                    }
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(renderer, isAlbum = true)?.let { album ->
                                    if (seenAlbumIds.add(album.playlistId)) {
                                        albums.add(album)
                                    }
                                }
                            }
                            else -> {
                                parseResponsiveListItem(renderer)?.let { track ->
                                    if (seenSongIds.add(track.videoId)) {
                                        songs.add(track)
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

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseTwoRowArtistItem(renderer)?.let { artist ->
                                    if (seenArtistIds.add(artist.artistId)) {
                                        artists.add(artist)
                                    }
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(renderer, isAlbum = true)?.let { album ->
                                    if (seenAlbumIds.add(album.playlistId)) {
                                        albums.add(album)
                                    }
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
        return SearchResults(
            songs = songs,
            artists = artists,
            albums = albums
        )
    }

    private fun parseCardShelfResult(
        card: JsonObject,
        onArtist: (ArtistItem) -> Unit,
        onAlbum: (Playlist) -> Unit,
        onTrack: (Track) -> Unit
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

        if (isArtistBrowse(browseId, pageType) && !browseId.isNullOrBlank()) {
            onArtist(
                ArtistItem(
                    artistId = browseId,
                    name = title,
                    subtitle = joinRunsText(subtitleRuns),
                    thumbnailUrl = thumbUrl
                )
            )
            return
        }

        if (isAlbumBrowse(browseId, pageType) && !browseId.isNullOrBlank()) {
            onAlbum(
                Playlist(
                    playlistId = browseId,
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumbUrl,
                    isAlbum = true,
                    isExplicit = isExplicit
                )
            )
            return
        }

        val videoId = firstTitleEndpoint
            ?.get("watchEndpoint")?.jsonObject
            ?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: card["onTap"]?.jsonObject
                ?.get("watchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.contentOrNull

        if (!videoId.isNullOrBlank()) {
            var artist: String? = null
            var album: String? = null
            var durationSeconds: Int? = null
            val fallbackTokens = mutableListOf<String>()

            if (subtitleRuns != null) {
                for (run in subtitleRuns) {
                    val runObj = run.jsonObject
                    val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                    if (isIgnoredMetadataToken(text)) continue
                    if (DURATION_REGEX.matches(text)) {
                        durationSeconds = parseDurationSeconds(text)
                        continue
                    }
                    val runBrowse = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                    val runBrowseId = runBrowse?.get("browseId")?.jsonPrimitive?.contentOrNull
                    val runPageType = extractPageType(runBrowse)
                    when {
                        isArtistBrowse(runBrowseId, runPageType) -> {
                            if (artist == null) artist = text else if (!artist.contains(text)) artist += ", $text"
                        }
                        isAlbumBrowse(runBrowseId, runPageType) -> {
                            if (album == null) album = text
                        }
                        !YEAR_REGEX.matches(text) && !COUNT_SUFFIX_REGEX.matches(text) -> {
                            fallbackTokens.add(text)
                        }
                    }
                }
            }

            onTrack(
                Track(
                    videoId = videoId,
                    title = title,
                    artist = artist ?: fallbackTokens.firstOrNull() ?: "Unknown Artist",
                    album = album ?: fallbackTokens.getOrNull(1),
                    durationSeconds = durationSeconds,
                    thumbnailUrl = thumbUrl,
                    isExplicit = isExplicit,
                    musicVideoType = extractMusicVideoType(card)
                )
            )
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
        val isPlaylist = (fallbackAlbum != null && !fallbackAlbum.isAlbum) ||
            isPlaylistBrowse(albumId, null)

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
            ?: if (isPlaylist) "Playlist" else "Album"

        val straplineRuns = headerObj?.get("straplineTextOne")?.jsonObject?.get("runs")?.jsonArray
        val subtitleRuns = headerObj?.get("subtitle")?.jsonObject?.get("runs")?.jsonArray
        val secondSubtitleRuns = headerObj?.get("secondSubtitle")?.jsonObject?.get("runs")?.jsonArray

        var artistName: String? = null
        var artistId: String? = null

        if (straplineRuns != null) {
            artistName = extractCleanSubtitleFromRuns(straplineRuns, isAlbum = !isPlaylist)
                ?: joinRunsText(straplineRuns)
            for (run in straplineRuns) {
                val browseEndpoint = run.jsonObject["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject
                val id = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                if (!id.isNullOrBlank()) {
                    artistId = id
                    break
                }
            }
        }

        if (artistName.isNullOrBlank() && subtitleRuns != null) {
            for (run in subtitleRuns) {
                val runObj = run.jsonObject
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                if (isIgnoredMetadataToken(text)) continue
                val browseEndpoint = runObj["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")?.jsonObject
                val bId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pType = extractPageType(browseEndpoint)
                if (isArtistBrowse(bId, pType)) {
                    artistName = text
                    artistId = bId
                    break
                }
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
            ?.takeIf { it.isNotBlank() && !isIgnoredMetadataToken(it) }
            ?: fallbackAlbum?.cleanArtistSubtitle
                ?.takeIf { it.isNotBlank() && !isIgnoredMetadataToken(it) }
            ?: if (isPlaylist) "YouTube Music" else "Unknown Artist"

        val orderedTracks = parseBrowseTracks(
            root = root,
            fallbackArtist = if (isPlaylist) null else resolvedArtist,
            fallbackAlbum = if (isPlaylist) null else title,
            fallbackThumbnailUrl = headerThumb
        )

        val isAlbumExplicit = if (isPlaylist) {
            false
        } else {
            hasExplicitBadge(headerObj) ||
                (fallbackAlbum?.isExplicit == true) ||
                orderedTracks.any { it.isExplicit }
        }

        return AlbumPage(
            albumId = albumId,
            title = title,
            artistName = resolvedArtist,
            artistId = artistId,
            yearOrSubtitle = yearOrSubtitle,
            secondSubtitle = secondSubtitle,
            description = description,
            thumbnailUrl = headerThumb,
            isExplicit = isAlbumExplicit,
            isPlaylist = isPlaylist,
            tracks = orderedTracks
        )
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

        val subRenderer = headerObj?.get("subscriptionButton")?.jsonObject
            ?.get("subscribeButtonRenderer")?.jsonObject
        val rawSubscriberText = (
            subRenderer?.get("subscriberCountText")?.jsonObject?.get("runs")?.jsonArray
                ?: subRenderer?.get("longSubscriberCountText")?.jsonObject?.get("runs")?.jsonArray
                ?: subRenderer?.get("shortSubscriberCountText")?.jsonObject?.get("runs")?.jsonArray
            )?.let(::joinRunsText)
            ?: fallbackArtist?.subtitle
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
                    }

                    node["musicCarouselShelfRenderer"]?.jsonObject?.let { carousel ->
                        val sectionTitle = carousel["header"]?.jsonObject
                            ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                            ?.get("title")?.jsonObject
                            ?.get("runs")?.jsonArray
                            ?.let(::joinRunsText)
                            .orEmpty()

                        val isSinglesSection = sectionTitle.contains("Single", ignoreCase = true) ||
                            sectionTitle.contains("EP", ignoreCase = true)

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
                                    val parsed = parseTwoRowPlaylistItem(twoRow, isAlbum = true)
                                    if (parsed != null && seenAlbumIds.add(parsed.playlistId)) {
                                        val isSingleOrEp = isSinglesSection ||
                                            rawSub.contains("Single", ignoreCase = true) ||
                                            rawSub.contains("EP", ignoreCase = true)
                                        if (isSingleOrEp) {
                                            singlesAndEps.add(parsed)
                                        } else {
                                            albums.add(parsed)
                                        }
                                    }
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
            subscriberCountText = subscriberCountText,
            bannerUrl = bannerUrl,
            topSongs = topSongs,
            albums = albums,
            singlesAndEps = singlesAndEps
        )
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
        fallbackThumbnailUrl: String? = null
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
            fallbackThumbnailUrl = headerThumb
        )) {
            if (seenIds.add(item.videoId)) tracks.add(item)
        }
        for (item in extractAllResponsiveTrackItems(
            element = root["continuationContents"],
            fallbackArtist = headerArtist,
            fallbackAlbum = headerAlbum,
            fallbackThumbnailUrl = headerThumb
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
        isAlbum: Boolean
    ): String? {
        if (runs == null || runs.isEmpty()) return null
        var linkedArtists: String? = null
        val cleanTokens = mutableListOf<String>()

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

        return if (isAlbum) {
            linkedArtists
                ?: cleanTokens.firstOrNull { !YEAR_REGEX.matches(it) && !COUNT_SUFFIX_REGEX.matches(it) }
                ?: cleanTokens.firstOrNull()
        } else {
            cleanTokens.distinct().joinToString(" • ").takeIf { it.isNotEmpty() }
        }
    }

    private fun parseResponsiveArtistItem(renderer: JsonObject): ArtistItem? {
        val browseEndpoint = extractBrowseEndpoint(renderer) ?: return null
        val browseId = browseEndpoint["browseId"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: return null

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

        return ArtistItem(
            artistId = browseId,
            name = name,
            subtitle = subtitle,
            thumbnailUrl = extractBestThumbnailUrl(renderer)
        )
    }

    private fun parseTwoRowArtistItem(renderer: JsonObject): ArtistItem? {
        val browseId = extractBrowseEndpoint(renderer)
            ?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val name = renderer["title"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitle = renderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)

        return ArtistItem(
            artistId = browseId,
            name = name,
            subtitle = subtitle,
            thumbnailUrl = extractBestThumbnailUrl(renderer)
        )
    }

    private fun parseTwoRowPlaylistItem(renderer: JsonObject, isAlbum: Boolean): Playlist? {
        val browseEndpoint = extractBrowseEndpoint(renderer)
        val browseId = browseEndpoint
            ?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it !in IGNORED_PLAYLIST_BROWSE_IDS }
            ?: return null

        val pageType = extractPageType(browseEndpoint)
        val actualIsAlbum = isAlbumBrowse(browseId, pageType) ||
            (isAlbum && !isPlaylistBrowse(browseId, pageType))

        val title = renderer["title"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.let(::joinRunsText)
            ?: return null

        val subtitleRuns = renderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
        val rawSubtitle = joinRunsText(subtitleRuns)
        val cleanSubtitle = extractCleanSubtitleFromRuns(subtitleRuns, isAlbum = actualIsAlbum)
            ?: rawSubtitle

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

    private fun parseResponsivePlaylistItem(renderer: JsonObject, isAlbum: Boolean): Playlist? {
        val browseEndpoint = extractBrowseEndpoint(renderer)
        val browseId = browseEndpoint
            ?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it !in IGNORED_PLAYLIST_BROWSE_IDS }
            ?: return null

        val pageType = extractPageType(browseEndpoint)
        if (!isAlbumBrowse(browseId, pageType) && !isPlaylistBrowse(browseId, pageType) && extractVideoId(renderer) != null) {
            return null
        }

        val actualIsAlbum = isAlbumBrowse(browseId, pageType) ||
            (isAlbum && !isPlaylistBrowse(browseId, pageType))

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
        val cleanSubtitle = extractCleanSubtitleFromRuns(subtitleRuns, isAlbum = actualIsAlbum)
            ?: rawSubtitle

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

    data class BrowseEntities(
        val tracks: List<Track> = emptyList(),
        val artists: List<ArtistItem> = emptyList(),
        val albums: List<Playlist> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val referencedAlbums: List<Playlist> = emptyList(),
        val nextContinuationToken: String? = null
    )

    /**
     * Parses a mixed `/youtubei/v1/browse` response (such as `FEmusic_home` or `FEmusic_history`,
     * including continuation responses) into tracks, artists, albums, playlists, and continuation token.
     */
    fun parseBrowseMixedEntities(root: JsonObject): BrowseEntities {
        val tracks = mutableListOf<Track>()
        val artists = mutableListOf<ArtistItem>()
        val albums = mutableListOf<Playlist>()
        val playlists = mutableListOf<Playlist>()
        val referencedAlbums = mutableListOf<Playlist>()
        var continuationToken: String? = null

        val seenTrackIds = mutableSetOf<String>()
        val seenArtistIds = mutableSetOf<String>()
        val seenAlbumIds = mutableSetOf<String>()
        val seenPlaylistIds = mutableSetOf<String>()
        val seenReferencedAlbumIds = mutableSetOf<String>()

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
                            subtitle = parsedTrack.artist,
                            thumbnailUrl = parsedTrack.highResThumbnailUrl,
                            isAlbum = true,
                            isExplicit = parsedTrack.isExplicit
                        )
                    )
                }
            }
        }

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    if (continuationToken == null) {
                        continuationToken = node["nextContinuationData"]
                            ?.jsonObject?.get("continuation")
                            ?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() }
                    }

                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        val topBrowseEndpoint = renderer["navigationEndpoint"]
                            ?.jsonObject?.get("browseEndpoint")?.jsonObject
                        val browseId = topBrowseEndpoint
                            ?.get("browseId")?.jsonPrimitive?.contentOrNull
                        val pageType = extractPageType(topBrowseEndpoint)

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseResponsiveArtistItem(renderer)?.let { artist ->
                                    if (seenArtistIds.add(artist.artistId)) artists.add(artist)
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(renderer, isAlbum = true)?.let { album ->
                                    if (seenAlbumIds.add(album.playlistId)) albums.add(album)
                                }
                            }
                            isPlaylistBrowse(browseId, pageType) -> {
                                parseResponsivePlaylistItem(renderer, isAlbum = false)?.let { pl ->
                                    if (seenPlaylistIds.add(pl.playlistId)) playlists.add(pl)
                                }
                            }
                            else -> {
                                parseResponsiveListItem(renderer)?.let { track ->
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

                        when {
                            isArtistBrowse(browseId, pageType) -> {
                                parseTwoRowArtistItem(renderer)?.let { artist ->
                                    if (seenArtistIds.add(artist.artistId)) artists.add(artist)
                                }
                            }
                            isAlbumBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(renderer, isAlbum = true)?.let { album ->
                                    if (seenAlbumIds.add(album.playlistId)) albums.add(album)
                                }
                            }
                            isPlaylistBrowse(browseId, pageType) -> {
                                parseTwoRowPlaylistItem(renderer, isAlbum = false)?.let { pl ->
                                    if (seenPlaylistIds.add(pl.playlistId)) playlists.add(pl)
                                }
                            }
                            else -> {
                                parseTwoRowTrackItem(renderer)?.let { track ->
                                    if (seenTrackIds.add(track.videoId)) tracks.add(track)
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

        return BrowseEntities(
            tracks = tracks,
            artists = artists,
            albums = albums,
            playlists = playlists,
            referencedAlbums = referencedAlbums,
            nextContinuationToken = continuationToken
        )
    }

    private fun parseTwoRowTrackItem(renderer: JsonObject): Track? {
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
        val fallbackTokens = mutableListOf<String>()

        if (subtitleRuns != null) {
            for (run in subtitleRuns) {
                val runObj = run.jsonObject
                val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                if (isIgnoredMetadataToken(text) || DURATION_REGEX.matches(text)) continue
                val browseEndpoint = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
                val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
                val pageType = extractPageType(browseEndpoint)
                if (isArtistBrowse(browseId, pageType)) {
                    if (artist == null) artist = text else if (!artist.contains(text)) artist += ", $text"
                } else if (!YEAR_REGEX.matches(text) && !COUNT_SUFFIX_REGEX.matches(text)) {
                    fallbackTokens.add(text)
                }
            }
        }

        return Track(
            videoId = videoId,
            title = title,
            artist = artist ?: fallbackTokens.firstOrNull() ?: "Unknown Artist",
            thumbnailUrl = extractBestThumbnailUrl(renderer),
            isExplicit = hasExplicitBadge(renderer),
            musicVideoType = extractMusicVideoType(renderer)
        )
    }

    private fun extractPageType(browseEndpoint: JsonObject?): String? {
        return browseEndpoint
            ?.get("browseEndpointContextSupportedConfigs")
            ?.jsonObject?.get("browseEndpointContextMusicConfig")
            ?.jsonObject?.get("pageType")
            ?.jsonPrimitive?.contentOrNull
    }

    private fun isArtistBrowse(browseId: String?, pageType: String?): Boolean {
        if (browseId.isNullOrBlank()) return false
        return pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
            pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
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

    private fun extractAllResponsiveTrackItems(
        element: JsonElement?,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackThumbnailUrl: String? = null
    ): List<Track> {
        val tracks = mutableListOf<Track>()
        val seenIds = mutableSetOf<String>()

        fun visit(node: JsonElement?) {
            when (node) {
                is JsonObject -> {
                    node["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        parseResponsiveListItem(
                            renderer = renderer,
                            fallbackArtist = fallbackArtist,
                            fallbackAlbum = fallbackAlbum,
                            fallbackThumbnailUrl = fallbackThumbnailUrl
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
        fallbackThumbnailUrl: String? = null
    ): Track? {
        val topBrowseEndpoint = renderer["navigationEndpoint"]
            ?.jsonObject?.get("browseEndpoint")?.jsonObject
        val topBrowseId = topBrowseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
        val topPageType = extractPageType(topBrowseEndpoint)
        if (isArtistBrowse(topBrowseId, topPageType) ||
            isAlbumBrowse(topBrowseId, topPageType) ||
            isPlaylistBrowse(topBrowseId, topPageType)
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

        val subtitleRuns = flexColumns.sortedRunsFrom(startIndex = 1)

        val fixedRuns = renderer["fixedColumns"]?.jsonArray
            ?.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFixedColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?: JsonArray(emptyList())

        var artist: String? = null
        var album: String? = null
        var durationSeconds: Int? = null
        var hasExplicitRun = false
        val fallbackTokens = mutableListOf<String>()

        for (run in subtitleRuns + fixedRuns) {
            val runObj = run.jsonObject
            val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            if (text.equals("Explicit", ignoreCase = true) || text == "🅴") {
                hasExplicitRun = true
                continue
            }
            if (isIgnoredMetadataToken(text)) continue

            if (DURATION_REGEX.matches(text)) {
                durationSeconds = parseDurationSeconds(text)
                continue
            }

            val browseEndpoint = runObj["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
            val browseId = browseEndpoint?.get("browseId")?.jsonPrimitive?.contentOrNull
            val pageType = extractPageType(browseEndpoint)

            when {
                isArtistBrowse(browseId, pageType) -> {
                    if (artist == null) artist = text else if (!artist.contains(text)) artist += ", $text"
                }
                isAlbumBrowse(browseId, pageType) -> {
                    if (album == null) album = text
                }
                else -> {
                    if (!YEAR_REGEX.matches(text) && !COUNT_SUFFIX_REGEX.matches(text)) {
                        fallbackTokens.add(text)
                    }
                }
            }
        }

        if (artist.isNullOrBlank()) {
            artist = fallbackTokens.firstOrNull() ?: fallbackArtist ?: "Unknown Artist"
        }
        if (album.isNullOrBlank()) {
            album = if (fallbackTokens.size >= 2) fallbackTokens[1] else fallbackAlbum
        }

        val thumbnailUrl = extractBestThumbnailUrl(renderer) ?: fallbackThumbnailUrl
        val isExplicit = hasExplicitRun || hasExplicitBadge(renderer)
        val musicVideoType = extractMusicVideoType(renderer)

        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = album,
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

        return null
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
     * Parses a `/youtubei/v1/player` JSON response and selects the best adaptive audio-only stream.
     */
    fun parsePlayerStreamInfo(
        videoId: String,
        root: JsonObject,
        userAgent: String
    ): Result<StreamInfo> {
        val playabilityObj = root["playabilityStatus"]?.jsonObject
        val status = playabilityObj?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") {
            val reason = playabilityObj?.get("reason")?.jsonPrimitive?.contentOrNull
                ?: status
                ?: "Unknown playability status"
            return Result.failure(IllegalStateException("Playability $status: $reason"))
        }

        val streamingData = root["streamingData"]?.jsonObject
            ?: return Result.failure(IllegalStateException("Missing streamingData for $videoId"))

        val adaptiveFormats = streamingData["adaptiveFormats"]?.jsonArray ?: JsonArray(emptyList())
        val formats = streamingData["formats"]?.jsonArray ?: JsonArray(emptyList())

        val durationSeconds = root["videoDetails"]
            ?.jsonObject?.get("lengthSeconds")
            ?.jsonPrimitive?.contentOrNull
            ?.toIntOrNull()

        val bestAudioFormat = adaptiveFormats
            .mapNotNull { it as? JsonObject }
            .filter { format ->
                val mime = format["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = format["url"]?.jsonPrimitive?.contentOrNull
                mime.startsWith("audio/") && !url.isNullOrBlank()
            }
            .maxWithOrNull(
                compareBy<JsonObject> { format ->
                    val mime = format["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    when {
                        mime.contains("opus", ignoreCase = true) -> 2
                        mime.contains("mp4a", ignoreCase = true) -> 2
                        else -> 1
                    }
                }.thenBy { format ->
                    format["bitrate"]?.jsonPrimitive?.intOrNull
                        ?: format["averageBitrate"]?.jsonPrimitive?.intOrNull
                        ?: 0
                }
            )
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
}
