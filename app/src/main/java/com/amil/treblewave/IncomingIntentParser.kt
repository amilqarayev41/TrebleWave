package com.amil.treblewave

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface IncomingAppAction {
    data object OpenNowPlaying : IncomingAppAction
    data class PlayLocalAudioUri(val uri: Uri) : IncomingAppAction
    data class PlayYouTubeTrack(val videoId: String, val playlistId: String? = null) : IncomingAppAction
    data class OpenCollection(val collectionId: String, val isAlbum: Boolean) : IncomingAppAction
    data class OpenArtist(val artistId: String) : IncomingAppAction
    data class PlayFromSearch(
        val query: String,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val focus: String? = null
    ) : IncomingAppAction
}

object IncomingIntentParser {

    private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val VIDEO_ID_REGEX = Regex("""^[a-zA-Z0-9_-]{11}$""")

    fun parse(intent: Intent?): IncomingAppAction? {
        if (intent == null) return null

        if (intent.getBooleanExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, false)) {
            return IncomingAppAction.OpenNowPlaying
        }

        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data ?: return null
                val scheme = dataUri.scheme?.lowercase().orEmpty()
                if (scheme == "content" || scheme == "file") {
                    return IncomingAppAction.PlayLocalAudioUri(dataUri)
                }
                if (scheme == "http" || scheme == "https") {
                    return parseYouTubeUri(dataUri)
                }
            }

            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                    val matchedUrl = URL_REGEX.find(sharedText)?.value ?: return null
                    val parsedUri = runCatching { Uri.parse(matchedUrl) }.getOrNull() ?: return null
                    return parseYouTubeUri(parsedUri)
                }
            }

            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH,
            "android.media.action.MEDIA_PLAY_FROM_SEARCH" -> {
                val rawQuery = intent.getStringExtra(SearchManager.QUERY)?.trim().orEmpty()
                val title = intent.getStringExtra(MediaStore.EXTRA_MEDIA_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
                val artist = intent.getStringExtra(MediaStore.EXTRA_MEDIA_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
                val album = intent.getStringExtra(MediaStore.EXTRA_MEDIA_ALBUM)?.trim()?.takeIf { it.isNotEmpty() }
                val focus = intent.getStringExtra(MediaStore.EXTRA_MEDIA_FOCUS)?.trim()?.takeIf { it.isNotEmpty() }
                val effectiveQuery = rawQuery.ifEmpty {
                    listOfNotNull(artist, title ?: album).joinToString(" ").trim()
                }
                return IncomingAppAction.PlayFromSearch(
                    query = effectiveQuery,
                    title = title,
                    artist = artist,
                    album = album,
                    focus = focus
                )
            }
        }
        return null
    }

    fun parseYouTubeUri(uri: Uri): IncomingAppAction? {
        val host = uri.host?.lowercase().orEmpty()
        val isSupportedHost = host == "music.youtube.com" ||
            host == "youtube.com" ||
            host == "www.youtube.com" ||
            host == "m.youtube.com" ||
            host == "youtu.be"
        if (!isSupportedHost) return null

        val segments = uri.pathSegments.orEmpty()
        val firstSegment = segments.firstOrNull()?.lowercase().orEmpty()
        val secondSegment = segments.getOrNull(1).orEmpty()

        // 1. Short link: https://youtu.be/<videoId>
        if (host == "youtu.be") {
            val candidateId = segments.firstOrNull()?.trim().orEmpty()
            if (VIDEO_ID_REGEX.matches(candidateId)) {
                val listId = uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }
                return IncomingAppAction.PlayYouTubeTrack(candidateId, listId)
            }
            return null
        }

        // 2. Watch / Shorts link: /watch?v=<videoId> or /shorts/<videoId>
        if (firstSegment == "watch") {
            val videoId = uri.getQueryParameter("v")?.trim().orEmpty()
            if (videoId.isNotEmpty()) {
                val listId = uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }
                return IncomingAppAction.PlayYouTubeTrack(videoId, listId)
            }
            val listId = uri.getQueryParameter("list")?.trim().orEmpty()
            if (listId.isNotEmpty()) {
                val isAlbum = listId.startsWith("OLAK5uy_") || listId.startsWith("MPREb_")
                return IncomingAppAction.OpenCollection(listId, isAlbum = isAlbum)
            }
            return null
        }

        if (firstSegment == "shorts" && VIDEO_ID_REGEX.matches(secondSegment)) {
            return IncomingAppAction.PlayYouTubeTrack(secondSegment)
        }

        // 3. Playlist / Album link: /playlist?list=...
        if (firstSegment == "playlist") {
            val listId = uri.getQueryParameter("list")?.trim().orEmpty()
            if (listId.isNotEmpty()) {
                val isAlbum = listId.startsWith("OLAK5uy_") || listId.startsWith("MPREb_")
                return IncomingAppAction.OpenCollection(listId, isAlbum = isAlbum)
            }
            return null
        }

        // 4. Channel / Artist link: /channel/UC...
        if (firstSegment == "channel" && secondSegment.startsWith("UC")) {
            return IncomingAppAction.OpenArtist(secondSegment)
        }

        // 5. Browse link: /browse/MPREb_..., /browse/VL..., /browse/UC...
        if (firstSegment == "browse" && secondSegment.isNotBlank()) {
            return when {
                secondSegment.startsWith("UC") -> IncomingAppAction.OpenArtist(secondSegment)
                secondSegment.startsWith("MPLAUC") -> IncomingAppAction.OpenArtist(secondSegment.removePrefix("MPLA"))
                secondSegment.startsWith("MPREb_") || secondSegment.startsWith("OLAK5uy_") ->
                    IncomingAppAction.OpenCollection(secondSegment, isAlbum = true)
                else -> IncomingAppAction.OpenCollection(secondSegment, isAlbum = false)
            }
        }

        return null
    }

    /**
     * Reads metadata & optional embedded artwork from a local `content://` or `file://` audio URI
     * using [MediaMetadataRetriever] and [ContentResolver], returning a directly playable [Track]
     * that bypasses InnerTube/ATV resolution completely.
     */
    suspend fun buildLocalTrackFromUri(
        context: Context,
        uri: Uri
    ): Track = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationSeconds: Int? = null
        var artFileUri: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotEmpty() }
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.trim()?.takeIf { it.isNotEmpty() }
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
            durationSeconds = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let { (it / 1000L).toInt() }
                ?.takeIf { it > 0 }

            val embeddedPic = runCatching { retriever.embeddedPicture }.getOrNull()
            if (embeddedPic != null && embeddedPic.isNotEmpty()) {
                val cacheDir = File(appContext.cacheDir, "local_open_art").apply { mkdirs() }
                val artFile = File(cacheDir, "art_${uri.toString().hashCode().toUInt()}.jpg")
                runCatching {
                    artFile.writeBytes(embeddedPic)
                    artFileUri = Uri.fromFile(artFile).toString()
                }
            }
        } catch (_: Throwable) {
            // Fall back cleanly to ContentResolver display name
        } finally {
            runCatching { retriever.release() }
        }

        if (title.isNullOrBlank()) {
            title = queryDisplayName(appContext, uri)
                ?.substringBeforeLast('.')
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: uri.lastPathSegment?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Local Audio"
        }

        val stableId = "${Track.LOCAL_TRACK_PREFIX}ext_${uri.toString().hashCode().toUInt()}"
        Track(
            videoId = stableId,
            title = title,
            artist = artist ?: "Local File",
            album = album,
            durationSeconds = durationSeconds,
            thumbnailUrl = artFileUri,
            downloadState = DownloadState.NOT_DOWNLOADED,
            preserveOriginalVideo = true,
            localContentUri = uri.toString()
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            if (uri.scheme == "content") {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
            } else {
                uri.lastPathSegment
            }
        }.getOrNull()
    }
}
