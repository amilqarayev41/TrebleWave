package com.amil.treblewave.domain.util

object ThumbnailUtils {

    private val GOOGLE_WH_SIZE_REGEX = Regex("""=w\d+-h\d+""")
    private val GOOGLE_S_SIZE_REGEX = Regex("""=s\d+""")
    private val YTIMG_LOW_RES_REGEX = Regex("""/(default|mqdefault)\.jpg(\?.*)?$""")

    /**
     * Normalizes a thumbnail URL (adding `https:` to protocol-relative `//` URLs) without changing its size parameters.
     */
    fun normalizeUrl(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (raw.startsWith("//")) "https:$raw" else raw
    }

    /**
     * Upscales YouTube Music (`lh3.googleusercontent.com` / `yt3.ggpht.com`) and YouTube
     * (`i.ytimg.com`) thumbnail URLs to high resolution (default 1080x1080) while preserving
     * existing modifier flags (`-c-k-c0x00ffffff-no-rj`, `-p-l90-rj`, etc.) so image servers
     * never reject the URL with HTTP 400/404.
     */
    fun toHighResUrl(url: String?, size: Int = 1080): String? {
        val normalized = normalizeUrl(url) ?: return null

        if (normalized.contains("googleusercontent.com") || normalized.contains("ggpht.com")) {
            return when {
                GOOGLE_WH_SIZE_REGEX.containsMatchIn(normalized) -> {
                    normalized.replace(GOOGLE_WH_SIZE_REGEX, "=w$size-h$size")
                }
                GOOGLE_S_SIZE_REGEX.containsMatchIn(normalized) -> {
                    normalized.replace(GOOGLE_S_SIZE_REGEX, "=s$size")
                }
                normalized.contains("lh3.googleusercontent.com") &&
                    !normalized.substringAfterLast("/").contains("=") -> {
                    "$normalized=w$size-h$size-l90-rj"
                }
                else -> normalized
            }
        }

        if (normalized.contains("ytimg.com/vi/")) {
            val withoutQuery = normalized.substringBefore("?")
            return withoutQuery.replace(YTIMG_LOW_RES_REGEX, "/hqdefault.jpg")
        }

        return normalized
    }
}
