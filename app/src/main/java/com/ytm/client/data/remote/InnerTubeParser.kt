package com.ytm.client.data.remote

import com.ytm.client.domain.model.Playlist
import com.ytm.client.domain.model.StreamInfo
import com.ytm.client.domain.model.Track
import com.ytm.client.domain.util.ThumbnailUtils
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

    private val DURATION_REGEX = Regex("""^\d+:\d{2}(:\d{2})?$""")
    private val EXPIRE_PARAM_REGEX = Regex("""[?&]expire=(\d+)""")
    private val TRACK_COUNT_REGEX = Regex("""(\d+)\s+(track|song)""", RegexOption.IGNORE_CASE)
    private val IGNORED_METADATA_LABELS = setOf(
        "•", "Song", "Video", "Album", "EP", "Single", "Explicit", "Podcast", "Playlist"
    )
    private val IGNORED_PLAYLIST_BROWSE_IDS = setOf(
        "FEmusic_liked_playlists",
        "FEmusic_liked_albums",
        "FEmusic_library_landing",
        "VLSE"
    )

    fun extractVisitorData(root: JsonObject): String? {
        return root["responseContext"]
            ?.jsonObject
            ?.get("visitorData")
            ?.jsonPrimitive
            ?.contentOrNull
    }

    /**
     * Parses the authenticated user's account display name/handle from `/account/account_menu`.
     */
    fun parseAccountName(root: JsonObject): String? {
        val header = root["actions"]?.jsonArray
            ?.firstOrNull()
            ?.jsonObject?.get("openPopupAction")
            ?.jsonObject?.get("popup")
            ?.jsonObject?.get("multiPageMenuRenderer")
            ?.jsonObject?.get("header")
            ?.jsonObject?.get("activeAccountHeaderRenderer")
            ?.jsonObject
            ?: return null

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
     * Extracts a list of playable [Track] items from a YouTube Music `/youtubei/v1/search` response.
     */
    fun parseSearchTracks(root: JsonObject): List<Track> {
        return extractAllResponsiveTrackItems(root["contents"])
    }

    /**
     * Extracts a list of playable [Track] items from a `/youtubei/v1/browse` response
     * (Liked Songs `FEmusic_liked_videos`, Playlist `VL...`, or Album `MPREb_...`).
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
        return extractAllResponsiveTrackItems(
            element = root["contents"],
            fallbackArtist = headerArtist,
            fallbackAlbum = headerAlbum,
            fallbackThumbnailUrl = headerThumb
        )
    }

    /**
     * Extracts a list of [Playlist] (or saved Album) items from `/youtubei/v1/browse`
     * (`FEmusic_liked_playlists` or `FEmusic_liked_albums`).
     */
    fun parseBrowsePlaylists(root: JsonObject, isAlbum: Boolean): List<Playlist> {
        val playlists = mutableListOf<Playlist>()
        val seenIds = mutableSetOf<String>()

        fun visit(element: JsonElement?) {
            when (element) {
                is JsonObject -> {
                    element["musicTwoRowItemRenderer"]?.jsonObject?.let { renderer ->
                        parseTwoRowPlaylistItem(renderer, isAlbum)?.let { item ->
                            if (seenIds.add(item.playlistId)) {
                                playlists.add(item)
                            }
                        }
                    }
                    element["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        parseResponsivePlaylistItem(renderer, isAlbum)?.let { item ->
                            if (seenIds.add(item.playlistId)) {
                                playlists.add(item)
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
        return playlists
    }

    private fun parseTwoRowPlaylistItem(renderer: JsonObject, isAlbum: Boolean): Playlist? {
        val browseId = renderer["navigationEndpoint"]
            ?.jsonObject?.get("browseEndpoint")
            ?.jsonObject?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it !in IGNORED_PLAYLIST_BROWSE_IDS }
            ?: return null

        val title = renderer["title"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val subtitle = renderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val trackCount = subtitle?.let { sub ->
            TRACK_COUNT_REGEX.find(sub)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        val thumbnails = renderer["thumbnailRenderer"]
            ?.jsonObject?.get("musicThumbnailRenderer")
            ?.jsonObject?.get("thumbnail")
            ?.jsonObject?.get("thumbnails")
            ?.jsonArray
        val rawThumbUrl = selectLargestThumbnailUrl(thumbnails)
        val thumbnailUrl = ThumbnailUtils.toHighResUrl(rawThumbUrl, size = 1080)

        return Playlist(
            playlistId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            trackCount = trackCount,
            isAlbum = isAlbum || browseId.startsWith("MPREb_")
        )
    }

    private fun parseResponsivePlaylistItem(renderer: JsonObject, isAlbum: Boolean): Playlist? {
        if (extractVideoId(renderer) != null) return null

        val browseId = renderer["navigationEndpoint"]
            ?.jsonObject?.get("browseEndpoint")
            ?.jsonObject?.get("browseId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it !in IGNORED_PLAYLIST_BROWSE_IDS }
            ?: return null

        val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null
        val title = flexColumns.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val subtitle = flexColumns.getOrNull(1)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()

        val trackCount = subtitle?.let { sub ->
            TRACK_COUNT_REGEX.find(sub)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        return Playlist(
            playlistId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = extractBestThumbnailUrl(renderer),
            trackCount = trackCount,
            isAlbum = isAlbum || browseId.startsWith("MPREb_")
        )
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
                            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                            ?.joinToString("")
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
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
                        foundArtist = runs
                            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull?.trim() }
                            ?.firstOrNull { it.isNotEmpty() && it !in IGNORED_METADATA_LABELS && !it.all(Char::isDigit) }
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
                        val thumbs = header["thumbnail"]
                            ?.jsonObject?.get("musicThumbnailRenderer")
                            ?.jsonObject?.get("thumbnail")
                            ?.jsonObject?.get("thumbnails")
                            ?.jsonArray
                        foundThumb = ThumbnailUtils.toHighResUrl(selectLargestThumbnailUrl(thumbs), 1080)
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
        val videoId = extractVideoId(renderer) ?: return null

        val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null
        val titleRuns = flexColumns.getOrNull(0)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray
        val title = titleRuns
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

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
        val fallbackTokens = mutableListOf<String>()

        for (run in subtitleRuns + fixedRuns) {
            val runObj = run.jsonObject
            val text = runObj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            if (text.isEmpty() || text in IGNORED_METADATA_LABELS) continue

            if (DURATION_REGEX.matches(text)) {
                durationSeconds = parseDurationSeconds(text)
                continue
            }

            val pageType = runObj["navigationEndpoint"]
                ?.jsonObject?.get("browseEndpoint")
                ?.jsonObject?.get("browseEndpointContextSupportedConfigs")
                ?.jsonObject?.get("browseEndpointContextMusicConfig")
                ?.jsonObject?.get("pageType")
                ?.jsonPrimitive?.contentOrNull

            when (pageType) {
                "MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL" -> {
                    if (artist == null) artist = text else if (!artist.contains(text)) artist += ", $text"
                }
                "MUSIC_PAGE_TYPE_ALBUM" -> {
                    if (album == null) album = text
                }
                else -> {
                    if (!text.endsWith("plays", ignoreCase = true) &&
                        !text.endsWith("views", ignoreCase = true)
                    ) {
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

        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds,
            thumbnailUrl = thumbnailUrl
        )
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
        return firstFlexRuns?.firstOrNull()
            ?.jsonObject?.get("navigationEndpoint")
            ?.jsonObject?.get("watchEndpoint")
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractBestThumbnailUrl(renderer: JsonObject): String? {
        val thumbnails = renderer["thumbnail"]
            ?.jsonObject?.get("musicThumbnailRenderer")
            ?.jsonObject?.get("thumbnail")
            ?.jsonObject?.get("thumbnails")
            ?.jsonArray
            ?: return null

        val largestUrl = selectLargestThumbnailUrl(thumbnails) ?: return null
        return ThumbnailUtils.toHighResUrl(largestUrl, size = 1080)
    }

    private fun selectLargestThumbnailUrl(thumbnails: JsonArray?): String? {
        if (thumbnails == null || thumbnails.isEmpty()) return null
        val bestNode = thumbnails
            .mapNotNull { it as? JsonObject }
            .maxByOrNull { node ->
                val width = node["width"]?.jsonPrimitive?.intOrNull ?: 0
                val height = node["height"]?.jsonPrimitive?.intOrNull ?: 0
                width * height
            }
            ?: thumbnails.lastOrNull()?.jsonObject
        return bestNode?.get("url")?.jsonPrimitive?.contentOrNull
    }

    fun parseDurationSeconds(text: String): Int? {
        val parts = text.split(":").map { it.toIntOrNull() ?: return null }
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
