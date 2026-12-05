package com.amil.treblewave.data.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device local audio files via Android [MediaStore.Audio.Media] for the
 * `Library -> Local files` filter tab.
 *
 * Excludes short clips (< 30 seconds), system tones (ringtones/alarms/notifications),
 * and messaging voice-note / recording folders by default.
 */
object LocalAudioScanner {

    private val ALBUM_ART_URI = Uri.parse("content://media/external/audio/albumart")
    private const val MIN_DURATION_MS = 30_000L

    private val EXCLUDED_PATH_SEGMENTS = listOf(
        "whatsapp voice notes",
        "whatsapp audio",
        "voice notes",
        "voicenotes",
        "recordings",
        "call recordings",
        "call_recordings",
        "soundrecorder",
        "sound_recorder",
        "notifications",
        "alarms",
        "ringtones",
        "telegram/telegram audio",
        "signal/media"
    )

    @Suppress("DEPRECATION")
    suspend fun scanDeviceAudioTracks(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val seenPaths = HashSet<String>()
        val seenUris = HashSet<String>()
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_ALARM,
            MediaStore.Audio.Media.IS_NOTIFICATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 " +
            "AND ${MediaStore.Audio.Media.DURATION} >= $MIN_DURATION_MS " +
            "AND (${MediaStore.Audio.Media.IS_RINGTONE} = 0 OR ${MediaStore.Audio.Media.IS_RINGTONE} IS NULL) " +
            "AND (${MediaStore.Audio.Media.IS_ALARM} = 0 OR ${MediaStore.Audio.Media.IS_ALARM} IS NULL) " +
            "AND (${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 OR ${MediaStore.Audio.Media.IS_NOTIFICATION} IS NULL)"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projectionList.toTypedArray(),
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
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val durationMs = cursor.getLong(durationCol)
                    if (durationMs < MIN_DURATION_MS) continue

                    val relPath = if (relativePathCol >= 0) cursor.getString(relativePathCol).orEmpty() else ""
                    val fullPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val combinedPathLower = "$relPath/$fullPath".lowercase().replace('\\', '/')
                    if (isExcludedFolder(combinedPathLower)) continue

                    val canonicalPath = fullPath.trim()
                        .takeIf { it.isNotEmpty() }
                        ?.let { raw ->
                            runCatching { java.io.File(raw).canonicalPath }.getOrDefault(raw)
                        }
                        ?.lowercase()
                    if (canonicalPath != null && !seenPaths.add(canonicalPath)) continue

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
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    if (!seenUris.add(contentUri)) continue
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(ALBUM_ART_URI, albumId).toString()
                    } else {
                        null
                    }

                    tracks.add(
                        Track(
                            videoId = "${Track.LOCAL_TRACK_PREFIX}$id",
                            title = title,
                            artist = artist,
                            album = album,
                            durationSeconds = (durationMs / 1000L).toInt().takeIf { it > 0 },
                            thumbnailUrl = artUri,
                            downloadState = DownloadState.NOT_DOWNLOADED,
                            preserveOriginalVideo = true,
                            localContentUri = contentUri
                        )
                    )
                }
            }
        }
        tracks
    }

    private fun isExcludedFolder(normalizedPathLower: String): Boolean {
        if (normalizedPathLower.isBlank()) return false
        return EXCLUDED_PATH_SEGMENTS.any { segment ->
            normalizedPathLower.contains("/$segment/") ||
                normalizedPathLower.startsWith("$segment/")
        }
    }
}
