package com.amil.treblewave.domain.model

import com.amil.treblewave.domain.util.ThumbnailUtils

data class Playlist(
    val playlistId: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val trackCount: Int? = null,
    val isAlbum: Boolean = false,
    val isExplicit: Boolean = false
) {
    val highResThumbnailUrl: String?
        get() = ThumbnailUtils.toHighResUrl(thumbnailUrl, size = 1080)

    /**
     * Returns the artist name or clean subtitle without leading media-type labels
     * ("Song", "Single", "Album", "EP", "Video", "Playlist", "Explicit", "E"),
     * bullet separators ("•"), or track durations.
     */
    val cleanArtistSubtitle: String
        get() {
            val raw = subtitle?.trim().orEmpty()
            if (raw.isEmpty()) return if (isAlbum) "Album" else "Playlist"

            val rawParts = raw
                .split("•", "·")
                .map { token ->
                    token.trim()
                        .removePrefix("Explicit ")
                        .removePrefix("E ")
                        .removePrefix("🅴 ")
                        .trim()
                }
                .filter { it.isNotEmpty() }

            val nonTypeParts = rawParts.filter { token ->
                !token.equals("Album", ignoreCase = true) &&
                    !token.equals("Single", ignoreCase = true) &&
                    !token.equals("EP", ignoreCase = true) &&
                    !token.equals("Song", ignoreCase = true) &&
                    !token.equals("Video", ignoreCase = true) &&
                    !token.equals("Playlist", ignoreCase = true) &&
                    !token.equals("Podcast", ignoreCase = true) &&
                    !token.equals("Episode", ignoreCase = true) &&
                    !token.equals("Artist", ignoreCase = true) &&
                    !token.equals("Explicit", ignoreCase = true) &&
                    !token.equals("E", ignoreCase = true) &&
                    !token.equals("🅴", ignoreCase = true) &&
                    !DURATION_TOKEN_REGEX.matches(token)
            }

            val artistPart = nonTypeParts.firstOrNull { token ->
                !YEAR_TOKEN_REGEX.matches(token) &&
                    !COUNT_TOKEN_REGEX.matches(token)
            }

            return artistPart
                ?: nonTypeParts.firstOrNull { !YEAR_TOKEN_REGEX.matches(it) }
                ?: nonTypeParts.firstOrNull()
                ?: if (isAlbum) "Album" else "Playlist"
        }

    companion object {
        private val DURATION_TOKEN_REGEX = Regex("""^\d+[:.]\d{2}([:.]\d{2})?$""")
        private val YEAR_TOKEN_REGEX = Regex("""^(19|20)\d{2}$""")
        private val COUNT_TOKEN_REGEX = Regex(
            """^\d+([.,]\d+)?[KMBkmb]?\s*(views|plays|listeners|subscribers|songs|tracks|episodes)$""",
            RegexOption.IGNORE_CASE
        )
    }
}
