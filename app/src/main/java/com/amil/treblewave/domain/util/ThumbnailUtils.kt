package com.amil.treblewave.domain.util

object ThumbnailUtils {

    private val GOOGLE_USER_CONTENT_SIZE_REGEX =
        Regex("""=(w\d+-h\d+|s\d+)([^-"\s]*(-[a-zA-Z0-9]+)*)$""")

    private val YTIMG_THUMB_REGEX =
        Regex("""/(default|mqdefault|sddefault)\.jpg(\?.*)?$""")

    /**
     * Upscales YouTube Music (`lh3.googleusercontent.com` / `yt3.ggpht.com`) and YouTube
     * (`i.ytimg.com`) thumbnail URLs to high resolution (default 1080x1080).
     */
    fun toHighResUrl(url: String?, size: Int = 1080): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        val normalized = if (raw.startsWith("//")) "https:$raw" else raw

        if (normalized.contains("googleusercontent.com") || normalized.contains("ggpht.com")) {
            return if (GOOGLE_USER_CONTENT_SIZE_REGEX.containsMatchIn(normalized)) {
                normalized.replace(
                    GOOGLE_USER_CONTENT_SIZE_REGEX,
                    "=w$size-h$size-l90-rj"
                )
            } else if (!normalized.substringAfterLast("/").contains("=")) {
                "$normalized=w$size-h$size-l90-rj"
            } else {
                normalized
            }
        }

        if (normalized.contains("ytimg.com/vi/")) {
            val withoutQuery = normalized.substringBefore("?")
            return withoutQuery.replace(YTIMG_THUMB_REGEX, "/hqdefault.jpg")
        }

        return normalized
    }
}
