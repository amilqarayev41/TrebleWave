package com.amil.treblewave.data.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device local audio files via Android [MediaStore.Audio.Media] for the
 * `Library -> Local files` filter tab.
 *
 * Supports:
 * - Toggling whether tracks shorter than 30 seconds are shown ([includeShortTracks]).
 * - Restricting scanning to one or more user-selected folders ([includedDirectories]).
 *   When [includedDirectories] is empty, scans all device audio excluding system tones
 *   (ringtones/alarms/notifications) and messaging voice-note / recording folders.
 */
object LocalAudioScanner {

    private val ALBUM_ART_URI = Uri.parse("content://media/external/audio/albumart")
    private const val MIN_DURATION_MS = 30_000L
    const val PRIMARY_ROOT_MARKER = "primary:"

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

    /**
     * Converts an Android Storage Access Framework (`OpenDocumentTree`) [treeUri] into a normalized
     * directory selector string suitable for matching against [MediaStore.Audio.Media] paths.
     *
     * Examples:
     * - `content://.../tree/primary%3AMusic%2FFLAC` -> `"Music/FLAC"`
     * - `content://.../tree/primary%3A` -> `"primary:"` (all of internal storage)
     * - `content://.../tree/1234-5678%3AMusic` -> `"1234-5678:Music"` (SD card folder)
     */
    fun parseTreeUriToDirectoryPath(treeUri: Uri): String? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: treeUri.lastPathSegment
            ?: return null
        val decoded = Uri.decode(docId).replace('\\', '/').trim()
        if (decoded.isEmpty()) return null

        val colonIdx = decoded.indexOf(':')
        if (colonIdx < 0) {
            return decoded.trim('/').takeIf { it.isNotEmpty() }
        }
        val volume = decoded.substring(0, colonIdx).trim()
        val relPath = decoded.substring(colonIdx + 1).trim().trim('/')
        return when {
            volume.equals("primary", ignoreCase = true) || volume.equals("home", ignoreCase = true) -> {
                if (relPath.isEmpty()) PRIMARY_ROOT_MARKER else relPath
            }
            relPath.isEmpty() -> "$volume:"
            else -> "$volume:$relPath"
        }
    }

    /** Formats a stored directory path string for display in Settings. */
    fun formatDirectoryDisplayName(dirPath: String): String {
        val trimmed = dirPath.trim()
        if (trimmed == PRIMARY_ROOT_MARKER) return "Internal storage (All)"
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx > 0) {
            val vol = trimmed.substring(0, colonIdx)
            val rel = trimmed.substring(colonIdx + 1).trim('/')
            return if (rel.isEmpty()) "Storage ($vol)" else "SD ($vol) / $rel"
        }
        return "Internal storage / $trimmed"
    }

    @Suppress("DEPRECATION")
    suspend fun scanDeviceAudioTracks(
        context: Context,
        includeShortTracks: Boolean = false,
        includedDirectories: List<String> = emptyList()
    ): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val seenPaths = HashSet<String>()
        val seenUris = HashSet<String>()

        val normalizedDirs = includedDirectories
            .map { it.trim().replace('\\', '/') }
            .filter { it.isNotEmpty() }
            .distinct()
        val hasCustomDirectories = normalizedDirs.isNotEmpty()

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
            projectionList.add(MediaStore.Audio.Media.VOLUME_NAME)
        }

        val selectionParts = mutableListOf<String>()
        if (!hasCustomDirectories) {
            selectionParts.add("${MediaStore.Audio.Media.IS_MUSIC} != 0")
        }
        if (!includeShortTracks) {
            selectionParts.add("${MediaStore.Audio.Media.DURATION} >= $MIN_DURATION_MS")
        } else {
            selectionParts.add("${MediaStore.Audio.Media.DURATION} > 0")
        }
        selectionParts.add("(${MediaStore.Audio.Media.IS_RINGTONE} = 0 OR ${MediaStore.Audio.Media.IS_RINGTONE} IS NULL)")
        selectionParts.add("(${MediaStore.Audio.Media.IS_ALARM} = 0 OR ${MediaStore.Audio.Media.IS_ALARM} IS NULL)")
        selectionParts.add("(${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 OR ${MediaStore.Audio.Media.IS_NOTIFICATION} IS NULL)")
        val selection = selectionParts.joinToString(" AND ")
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
                val volumeNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.VOLUME_NAME)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val durationMs = cursor.getLong(durationCol)
                    if (!includeShortTracks && durationMs < MIN_DURATION_MS) continue
                    if (durationMs <= 0L) continue

                    val relPath = if (relativePathCol >= 0) cursor.getString(relativePathCol).orEmpty() else ""
                    val fullPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val volumeName = if (volumeNameCol >= 0) cursor.getString(volumeNameCol).orEmpty() else ""

                    if (hasCustomDirectories) {
                        if (!matchesAnyDirectory(relPath, fullPath, volumeName, normalizedDirs)) continue
                    } else {
                        val combinedPathLower = "$relPath/$fullPath".lowercase().replace('\\', '/')
                        if (isExcludedFolder(combinedPathLower)) continue
                    }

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

    private fun matchesAnyDirectory(
        relativePath: String,
        fullPath: String,
        volumeName: String,
        selectedDirectories: List<String>
    ): Boolean {
        val normRel = relativePath.replace('\\', '/').trim('/').lowercase()
        val normFull = fullPath.replace('\\', '/').lowercase()
        val normVol = volumeName.trim().lowercase()

        // Extract folder relative to /storage/emulated/0/ or /storage/<vol>/
        val fullParentDir = normFull.substringBeforeLast('/', "")
        val extractedRelFromFull = when {
            fullParentDir.startsWith("/storage/emulated/0/") ->
                fullParentDir.removePrefix("/storage/emulated/0/").trim('/')
            fullParentDir == "/storage/emulated/0" -> ""
            fullParentDir.startsWith("/sdcard/") ->
                fullParentDir.removePrefix("/sdcard/").trim('/')
            else -> {
                // e.g. /storage/1234-5678/Music/FLAC -> Music/FLAC
                val match = Regex("^/storage/[^/]+/(.*)$").find(fullParentDir)
                match?.groupValues?.getOrNull(1)?.trim('/') ?: normRel
            }
        }
        val effectiveRel = normRel.ifEmpty { extractedRelFromFull }
        val isPrimaryVolume = normVol.isEmpty() ||
            normVol == "external_primary" ||
            normFull.startsWith("/storage/emulated/") ||
            normFull.startsWith("/sdcard/")

        for (rawDir in selectedDirectories) {
            val dir = rawDir.lowercase()
            if (dir == PRIMARY_ROOT_MARKER) {
                if (isPrimaryVolume) return true
                continue
            }
            val colonIdx = dir.indexOf(':')
            if (colonIdx > 0) {
                val targetVol = dir.substring(0, colonIdx)
                val targetRel = dir.substring(colonIdx + 1).trim('/')
                val volMatches = normVol == targetVol || normFull.startsWith("/storage/$targetVol/")
                if (!volMatches) continue
                if (targetRel.isEmpty()) return true
                if (isSameOrSubdirectory(effectiveRel, targetRel)) return true
            } else {
                val targetRel = dir.trim('/')
                if (targetRel.isEmpty()) {
                    if (isPrimaryVolume) return true
                    continue
                }
                if (isPrimaryVolume && isSameOrSubdirectory(effectiveRel, targetRel)) return true
                if (isSameOrSubdirectory(extractedRelFromFull, targetRel)) return true
            }
        }
        return false
    }

    private fun isSameOrSubdirectory(candidateRel: String, targetRel: String): Boolean {
        if (candidateRel.isEmpty() || targetRel.isEmpty()) return false
        return candidateRel == targetRel || candidateRel.startsWith("$targetRel/")
    }

    private fun isExcludedFolder(normalizedPathLower: String): Boolean {
        if (normalizedPathLower.isBlank()) return false
        return EXCLUDED_PATH_SEGMENTS.any { segment ->
            normalizedPathLower.contains("/$segment/") ||
                normalizedPathLower.startsWith("$segment/")
        }
    }
}
