package com.amil.treblewave.data.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device local audio files via Android [MediaStore.Audio.Media] for the
 * `Library -> Local files` filter tab.
 */
object LocalAudioScanner {

    private val ALBUM_ART_URI = Uri.parse("content://media/external/audio/albumart")

    suspend fun scanDeviceAudioTracks(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 5000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.trim().takeUnless { it.isNullOrBlank() } ?: continue
                    val rawArtist = cursor.getString(artistCol)?.trim()
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "Unknown Artist"
                    } else {
                        rawArtist
                    }
                    val rawAlbum = cursor.getString(albumCol)?.trim()
                    val album = rawAlbum?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(ALBUM_ART_URI, albumId).toString()
                    } else {
                        null
                    }

                    tracks.add(
                        Track(
                            videoId = "local_$id",
                            title = title,
                            artist = artist,
                            album = album,
                            durationSeconds = (durationMs / 1000L).toInt().takeIf { it > 0 },
                            thumbnailUrl = artUri,
                            downloadState = DownloadState.DOWNLOADED,
                            preserveOriginalVideo = true,
                            localContentUri = contentUri
                        )
                    )
                }
            }
        }
        tracks
    }
}
