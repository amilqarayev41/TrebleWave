package com.amil.treblewave.domain.util

object ThumbnailUtils {

    private val GOOGLE_WH_SIZE_REGEX = Regex("""=w\d+-h\d+""")
    private val GOOGLE_S_SIZE_REGEX = Regex("""=s\d+""")
    private val YTIMG_LOW_RES_REGEX = Regex("""/(default|mqdefault)\.jpg$""")
    private val YTIMG_VIDEO_ID_REGEX = Regex("""ytimg\.com/vi(?:_webp)?/([A-Za-z0-9_-]{6,})""")

    /**
     * Produces a stable, session-independent identity string for persistent disk & memory caching.
     * Strips rotating YouTube CDN signature query parameters (`?sqp=...&rs=...`) and varying
     * Google image size/crop suffixes (`=w226-h226-l90-rj`, `=s544-c-k-...`) so covers for
     * tracks, albums, playlists, and artists hit the local cache across every app launch.
     */
    fun stableCacheId(url: String?, videoId: String? = null): String? {
        val normalized = normalizeUrl(url)
        if (normalized != null) {
            if (normalized.startsWith("content://") || normalized.startsWith("file://")) {
                return normalized
            }
            YTIMG_VIDEO_ID_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let { ytId ->
                return "ytimg:$ytId"
            }
            if (normalized.contains("googleusercontent.com") || normalized.contains("ggpht.com")) {
                val noQuery = normalized.substringBefore("?")
                val lastSlash = noQuery.lastIndexOf('/')
                val stablePath = if (lastSlash >= 0) {
                    val prefix = noQuery.substring(0, lastSlash + 1)
                    val tail = noQuery.substring(lastSlash + 1).substringBefore("=")
                    prefix + tail
                } else {
                    noQuery.substringBefore("=")
                }
                return "gimg:$stablePath"
            }
            val noQuery = normalized.substringBefore("?")
            if (noQuery.isNotBlank()) return "url:$noQuery"
        }
        return videoId?.takeIf { it.isNotBlank() }?.let { "vid:$it" }
    }

    /**
     * Normalizes a thumbnail URL (adding `https:` to protocol-relative `//` URLs) without changing its size parameters.
     */
    fun normalizeUrl(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (raw.startsWith("//")) "https:$raw" else raw
    }

    /**
     * Upscales YouTube Music (`lh3.googleusercontent.com` / `yt3.ggpht.com` / `yt3.googleusercontent.com`)
     * and unsigned YouTube (`i.ytimg.com`) thumbnail URLs to high resolution (default 1080x1080) while
     * preserving existing modifier flags (`-c-k-c0x00ffffff-no-rj`, `-p-l90-rj`, etc.) and signed query params.
     */
    fun toHighResUrl(url: String?, size: Int = 1080): String? {
        val normalized = normalizeUrl(url) ?: return null

        if (normalized.startsWith("content://") || normalized.startsWith("file://")) {
            return normalized
        }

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

        if (normalized.contains("ytimg.com/vi/") && !normalized.contains("?")) {
            return normalized.replace(YTIMG_LOW_RES_REGEX, if (size >= 720) "/maxresdefault.jpg" else "/hqdefault.jpg")
        }

        return normalized
    }

    /**
     * Builds an ordered list of candidate thumbnail URLs to attempt:
     * 1. Upscaled URL at [requestedSize] (1080px for Google CDN, maxresdefault/sddefault for ytimg)
     * 2. Standard high-res fallback (544px Google URL or sddefault/hqdefault ytimg)
     * 3. Original unmodified normalized URL (guaranteed valid if upscaling is rejected)
     * 4. Direct `i.ytimg.com/vi/<videoId>/...` fallback when [videoId] is available
     */
    fun buildCandidateUrls(
        rawUrl: String?,
        videoId: String? = null,
        requestedSize: Int = 512
    ): List<String> {
        val normalized = normalizeUrl(rawUrl)
        if (normalized != null && (normalized.startsWith("content://") || normalized.startsWith("file://"))) {
            return listOf(normalized)
        }
        val candidates = mutableListOf<String>()

        if (normalized != null) {
            toHighResUrl(normalized, size = requestedSize)?.let { candidates.add(it) }
            if (normalized.contains("googleusercontent.com") || normalized.contains("ggpht.com")) {
                if (requestedSize >= 720) {
                    toHighResUrl(normalized, size = 1200)?.let { candidates.add(0, it) }
                }
                toHighResUrl(normalized, size = 544)?.let { candidates.add(it) }
            }
            if (normalized.contains("ytimg.com/vi/")) {
                val basePath = normalized.substringBefore("?").substringBeforeLast("/")
                if (requestedSize >= 512) {
                    candidates.add("$basePath/maxresdefault.jpg")
                    candidates.add("$basePath/sddefault.jpg")
                }
                candidates.add("$basePath/hqdefault.jpg")
            }
            candidates.add(normalized)
        }

        if (!videoId.isNullOrBlank() && !videoId.startsWith("local_")) {
            if (requestedSize >= 512) {
                candidates.add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                candidates.add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
            }
            candidates.add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
            candidates.add("https://i.ytimg.com/vi/$videoId/mqdefault.jpg")
        }

        return candidates.distinct()
    }
}
