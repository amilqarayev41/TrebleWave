package com.amil.treblewave.data.local

import android.content.Context
import com.amil.treblewave.domain.model.ArtistItem
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.HomeFeed
import com.amil.treblewave.domain.model.HomeMoodChip
import com.amil.treblewave.domain.model.Playlist
import com.amil.treblewave.domain.model.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

/**
 * Lightweight persistent JSON cache for the 11-section [HomeFeed] so the Home screen renders
 * instantaneously on cold launch (alongside cached covers) while refreshing in the background.
 */
object HomeFeedCache {

    private const val CACHE_FILE_NAME = "treblewave_home_feed_cache_v2.json"

    private val json = Json { ignoreUnknownKeys = true }

    fun load(context: Context, accountKey: String): HomeFeed? {
        return runCatching {
            val file = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
            if (!file.exists() || file.length() == 0L) return null
            val root = json.parseToJsonElement(file.readText()).jsonObject
            val storedAccount = root["accountKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (storedAccount != accountKey) return null

            val feed = HomeFeed(
                recents = root["recents"]?.jsonArray?.mapNotNull(::decodeTrack).orEmpty(),
                newReleases = root["newReleases"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                topPicks = root["topPicks"]?.jsonArray?.mapNotNull(::decodeTrack).orEmpty(),
                favouriteArtists = root["favouriteArtists"]?.jsonArray?.mapNotNull(::decodeArtist).orEmpty(),
                recommendedAlbums = root["recommendedAlbums"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                trendingsForYou = root["trendingsForYou"]?.jsonArray?.mapNotNull(::decodeTrack).orEmpty(),
                fromYourLibrary = root["fromYourLibrary"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                fromTheCommunity = root["fromTheCommunity"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                forgottenFavorites = root["forgottenFavorites"]?.jsonArray?.mapNotNull(::decodeTrack).orEmpty(),
                featuredPlaylists = root["featuredPlaylists"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                mixesForYou = root["mixesForYou"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                podcasts = root["podcasts"]?.jsonArray?.mapNotNull(::decodePlaylist).orEmpty(),
                moodChips = root["moodChips"]?.jsonArray?.mapNotNull(::decodeMoodChip)
                    ?.takeIf { it.isNotEmpty() }
                    ?: HomeMoodChip.DEFAULT_MOOD_CHIPS
            )
            feed.takeUnless { it.isEmpty }
        }.getOrNull()
    }

    fun save(context: Context, accountKey: String, feed: HomeFeed) {
        if (feed.isEmpty) return
        runCatching {
            val root = buildJsonObject {
                put("accountKey", accountKey)
                put("savedAt", System.currentTimeMillis())
                put("recents", encodeTracks(feed.recents))
                put("newReleases", encodePlaylists(feed.newReleases))
                put("topPicks", encodeTracks(feed.topPicks))
                put("favouriteArtists", encodeArtists(feed.favouriteArtists))
                put("recommendedAlbums", encodePlaylists(feed.recommendedAlbums))
                put("trendingsForYou", encodeTracks(feed.trendingsForYou))
                put("fromYourLibrary", encodePlaylists(feed.fromYourLibrary))
                put("fromTheCommunity", encodePlaylists(feed.fromTheCommunity))
                put("forgottenFavorites", encodeTracks(feed.forgottenFavorites))
                put("featuredPlaylists", encodePlaylists(feed.featuredPlaylists))
                put("mixesForYou", encodePlaylists(feed.mixesForYou))
                put("podcasts", encodePlaylists(feed.podcasts))
                put("moodChips", encodeMoodChips(feed.moodChips))
            }
            val dir = context.applicationContext.filesDir
            val target = File(dir, CACHE_FILE_NAME)
            val tmp = File(dir, "$CACHE_FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(JsonObject.serializer(), root))
            tmp.renameTo(target)
        }
    }

    fun clear(context: Context) {
        runCatching {
            val file = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
            if (file.exists()) file.delete()
        }
    }

    private fun encodeTracks(tracks: List<Track>): JsonArray = buildJsonArray {
        for (t in tracks) {
            add(
                buildJsonObject {
                    put("videoId", t.videoId)
                    put("title", t.title)
                    put("artist", t.artist)
                    t.album?.let { put("album", it) }
                    t.artistId?.let { put("artistId", it) }
                    t.albumId?.let { put("albumId", it) }
                    t.durationSeconds?.let { put("durationSeconds", it) }
                    t.thumbnailUrl?.let { put("thumbnailUrl", it) }
                    put("isExplicit", t.isExplicit)
                    t.musicVideoType?.let { put("musicVideoType", it) }
                    put("isLiked", t.isLiked)
                    put("downloadState", t.downloadState.name)
                }
            )
        }
    }

    private fun decodeTrack(element: kotlinx.serialization.json.JsonElement): Track? {
        val obj = element as? JsonObject ?: return null
        val videoId = obj["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val artist = obj["artist"]?.jsonPrimitive?.contentOrNull ?: "Unknown Artist"
        val dlState = obj["downloadState"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { DownloadState.valueOf(it) }.getOrNull() }
            ?: DownloadState.NOT_DOWNLOADED
        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = obj["album"]?.jsonPrimitive?.contentOrNull,
            artistId = obj["artistId"]?.jsonPrimitive?.contentOrNull,
            albumId = obj["albumId"]?.jsonPrimitive?.contentOrNull,
            durationSeconds = obj["durationSeconds"]?.jsonPrimitive?.intOrNull,
            thumbnailUrl = obj["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
            isExplicit = obj["isExplicit"]?.jsonPrimitive?.booleanOrNull ?: false,
            musicVideoType = obj["musicVideoType"]?.jsonPrimitive?.contentOrNull,
            isLiked = obj["isLiked"]?.jsonPrimitive?.booleanOrNull ?: false,
            downloadState = dlState
        )
    }

    private fun encodePlaylists(playlists: List<Playlist>): JsonArray = buildJsonArray {
        for (p in playlists) {
            add(
                buildJsonObject {
                    put("playlistId", p.playlistId)
                    put("title", p.title)
                    p.subtitle?.let { put("subtitle", it) }
                    p.thumbnailUrl?.let { put("thumbnailUrl", it) }
                    p.trackCount?.let { put("trackCount", it) }
                    put("isAlbum", p.isAlbum)
                    put("isExplicit", p.isExplicit)
                }
            )
        }
    }

    private fun decodePlaylist(element: kotlinx.serialization.json.JsonElement): Playlist? {
        val obj = element as? JsonObject ?: return null
        val id = obj["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        return Playlist(
            playlistId = id,
            title = title,
            subtitle = obj["subtitle"]?.jsonPrimitive?.contentOrNull,
            thumbnailUrl = obj["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
            trackCount = obj["trackCount"]?.jsonPrimitive?.intOrNull,
            isAlbum = obj["isAlbum"]?.jsonPrimitive?.booleanOrNull ?: false,
            isExplicit = obj["isExplicit"]?.jsonPrimitive?.booleanOrNull ?: false
        )
    }

    private fun encodeArtists(artists: List<ArtistItem>): JsonArray = buildJsonArray {
        for (a in artists) {
            add(
                buildJsonObject {
                    put("artistId", a.artistId)
                    put("name", a.name)
                    a.subtitle?.let { put("subtitle", it) }
                    a.thumbnailUrl?.let { put("thumbnailUrl", it) }
                }
            )
        }
    }

    private fun decodeArtist(element: kotlinx.serialization.json.JsonElement): ArtistItem? {
        val obj = element as? JsonObject ?: return null
        val id = obj["artistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        return ArtistItem(
            artistId = id,
            name = name,
            subtitle = obj["subtitle"]?.jsonPrimitive?.contentOrNull,
            thumbnailUrl = obj["thumbnailUrl"]?.jsonPrimitive?.contentOrNull
        )
    }

    private fun encodeMoodChips(chips: List<HomeMoodChip>): JsonArray = buildJsonArray {
        for (c in chips) {
            add(
                buildJsonObject {
                    put("title", c.title)
                    put("browseId", c.browseId)
                    put("params", c.params)
                }
            )
        }
    }

    private fun decodeMoodChip(element: kotlinx.serialization.json.JsonElement): HomeMoodChip? {
        val obj = element as? JsonObject ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val params = obj["params"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val browseId = obj["browseId"]?.jsonPrimitive?.contentOrNull ?: "FEmusic_home"
        return HomeMoodChip(title = title, browseId = browseId, params = params)
    }
}
