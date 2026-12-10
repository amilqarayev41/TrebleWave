package com.amil.treblewave.data.addons

import java.text.Normalizer
import kotlin.math.abs

/**
 * Shared cross-source track matcher used by both the BitChord-compatible Add-on resolver
 * (matching YouTube Music tracks onto Tidal/Qobuz/self-hosted catalogues) and the Spotify
 * playlist transfer engine (matching Spotify tracks onto YouTube Music).
 */
object TrackMatcher {

    data class Target(
        val title: String,
        val artist: String,
        val durationSec: Int? = null,
        val album: String? = null
    )

    data class Candidate<T>(
        val item: T,
        val title: String,
        val artist: String,
        val durationSec: Int? = null,
        val album: String? = null,
        val bonusScore: Int = 0
    )

    private val DIACRITICS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val PAREN_BRACKET_REGEX = Regex("""\s*[\(\[][^\)\]]*[\)\]]""")
    private val FEAT_SUFFIX_REGEX = Regex("""(?i)\s+(?:feat\.?|ft\.?|featuring)\s+.*$""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(?:,|&|/|;|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|×|•|\bwith\b|\bx\b)\s*""")

    private val VERSION_VARIANT_KEYWORDS = listOf(
        "karaoke",
        "instrumental",
        "tribute",
        "originally performed",
        "parody",
        "slowed",
        "sped up",
        "nightcore",
        "8d",
        "remix",
        "live",
        "acoustic",
        "unplugged",
        "cover",
        "ringtone",
        "acapella",
        "a cappella",
        "mashup",
        "lofi",
        "lo-fi",
        "extended",
        "demo",
        "radio edit",
        "clean"
    )

    /**
     * Picks the best matching candidate for [target], or `null` when no candidate clears the
     * minimum confidence threshold (preventing wrong-song substitution).
     */
    fun <T> best(
        candidates: List<Candidate<T>>,
        target: Target,
        strictLength: Boolean = true,
        maxDurationDriftSec: Int = 10,
        requireSharedArtist: Boolean = target.artist.isNotBlank()
    ): T? {
        if (candidates.isEmpty() || target.title.isBlank()) return null

        val targetFullTitle = normalize(target.title)
        val targetCoreTitle = normalize(stripTitleDecorations(target.title))
        if (targetCoreTitle.isEmpty()) return null

        val targetTitleRawLower = target.title.lowercase()
        val targetArtists = splitArtists(target.artist)
        val targetAlbum = target.album?.let { normalize(stripTitleDecorations(it)) }.orEmpty()

        var bestItem: T? = null
        var bestScore = Int.MIN_VALUE

        for (candidate in candidates) {
            if (candidate.title.isBlank()) continue

            // Reject mismatched versions (e.g. karaoke, live, remix, sped up, instrumental)
            val candTitleRawLower = candidate.title.lowercase()
            val hasUnwantedVariant = VERSION_VARIANT_KEYWORDS.any { kw ->
                candTitleRawLower.contains(kw) && !targetTitleRawLower.contains(kw)
            }
            if (hasUnwantedVariant) continue

            // Duration gate
            val targetDur = target.durationSec?.takeIf { it > 0 }
            val candDur = candidate.durationSec?.takeIf { it > 0 }
            val durDiff = if (targetDur != null && candDur != null) abs(targetDur - candDur) else null
            if (strictLength && durDiff != null && durDiff > maxDurationDriftSec) continue
            // Reject 30-second previews when target is a full track
            if (targetDur != null && targetDur >= 60 && candDur != null && candDur in 25..35) continue

            val candFullTitle = normalize(candidate.title)
            val candCoreTitle = normalize(stripTitleDecorations(candidate.title))
            if (candCoreTitle.isEmpty()) continue

            val titleScore = scoreTitles(targetFullTitle, targetCoreTitle, candFullTitle, candCoreTitle)
            if (titleScore <= 0) continue

            val candArtists = splitArtists(candidate.artist)
            val artistScore = scoreArtists(targetArtists, candArtists, candFullTitle)
            if (requireSharedArtist && targetArtists.isNotEmpty() && artistScore <= 0) continue

            var total = titleScore + artistScore + candidate.bonusScore

            if (durDiff != null) {
                total += when {
                    durDiff <= 2 -> 30
                    durDiff <= 5 -> 20
                    durDiff <= 10 -> 10
                    else -> -15
                }
            }

            if (targetAlbum.isNotEmpty() && !candidate.album.isNullOrBlank()) {
                val candAlbum = normalize(stripTitleDecorations(candidate.album))
                if (candAlbum == targetAlbum || (candAlbum.length >= 4 && (candAlbum.contains(targetAlbum) || targetAlbum.contains(candAlbum)))) {
                    total += 15
                }
            }

            if (total > bestScore) {
                bestScore = total
                bestItem = candidate.item
            }
        }

        return if (bestScore >= MIN_CONFIDENCE_SCORE) bestItem else null
    }

    private fun scoreTitles(
        targetFull: String,
        targetCore: String,
        candFull: String,
        candCore: String
    ): Int {
        if (candFull == targetFull) return 100
        if (candCore == targetCore) return 92

        val targetTokens = targetCore.split(' ').filter { it.isNotEmpty() }.toSet()
        val candTokens = candCore.split(' ').filter { it.isNotEmpty() }.toSet()
        if (targetTokens.isEmpty() || candTokens.isEmpty()) return 0

        val intersection = targetTokens.intersect(candTokens).size
        val union = targetTokens.union(candTokens).size
        val jaccard = intersection.toDouble() / union.toDouble()

        if (jaccard >= 0.80) return 80
        if (jaccard >= 0.65) return 65

        if (targetCore.length >= 4 && (candCore.contains(targetCore) || targetCore.contains(candCore))) {
            val lenRatio = minOf(candCore.length, targetCore.length).toDouble() /
                maxOf(candCore.length, targetCore.length).toDouble()
            if (lenRatio >= 0.55) return 60
        }
        return 0
    }

    private fun scoreArtists(
        targetArtists: List<String>,
        candArtists: List<String>,
        candFullTitle: String
    ): Int {
        if (targetArtists.isEmpty()) return 20
        if (candArtists.isEmpty()) {
            val primary = targetArtists.first()
            return if (primary.length >= 3 && candFullTitle.contains(primary)) 25 else 0
        }

        val primaryTarget = targetArtists.first()
        var best = 0

        for (tArtist in targetArtists) {
            for (cArtist in candArtists) {
                val score = when {
                    tArtist == cArtist -> if (tArtist == primaryTarget) 70 else 50
                    tArtist.length >= 4 && (cArtist.contains(tArtist) || tArtist.contains(cArtist)) ->
                        if (tArtist == primaryTarget) 55 else 40
                    else -> {
                        val tTokens = tArtist.split(' ').filter { it.length >= 2 }.toSet()
                        val cTokens = cArtist.split(' ').filter { it.length >= 2 }.toSet()
                        if (tTokens.isNotEmpty() && cTokens.isNotEmpty()) {
                            val overlap = tTokens.intersect(cTokens).size.toDouble() /
                                maxOf(tTokens.size, cTokens.size).toDouble()
                            if (overlap >= 0.65) 45 else 0
                        } else {
                            0
                        }
                    }
                }
                if (score > best) best = score
            }
        }
        return best
    }

    fun stripTitleDecorations(title: String): String {
        return title
            .replace(PAREN_BRACKET_REGEX, " ")
            .replace(FEAT_SUFFIX_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed
            .replace(DIACRITICS_REGEX, "")
            .lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace("`", "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun splitArtists(artist: String): List<String> {
        if (artist.isBlank() || artist.equals("Unknown Artist", ignoreCase = true)) return emptyList()
        return artist
            .split(ARTIST_SPLIT_REGEX)
            .map { normalize(it).removeSuffix(" topic").trim() }
            .filter { it.isNotBlank() && it != "topic" && it != "release" && it != "various artists" }
            .distinct()
    }

    private const val MIN_CONFIDENCE_SCORE = 95
}
