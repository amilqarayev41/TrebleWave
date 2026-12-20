package com.amil.treblewave.data.remote

import com.amil.treblewave.domain.model.SongInfo
import com.amil.treblewave.domain.model.Track
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class ParsedMptcCredits(
    val performedBy: List<String> = emptyList(),
    val writtenBy: List<String> = emptyList(),
    val producedBy: List<String> = emptyList(),
    val metadataSource: String? = null,
    val releaseYear: String? = null
) {
    val hasAnyCredits: Boolean
        get() = performedBy.isNotEmpty() ||
            writtenBy.isNotEmpty() ||
            producedBy.isNotEmpty() ||
            !metadataSource.isNullOrBlank()
}

internal data class ParsedYoutubeWebInfo(
    val streamingCount: String? = null,
    val likeCount: String? = null,
    val uploadDate: String? = null,
    val ddexReleaseDate: String? = null,
    val ddexAlbumName: String? = null,
    val ddexArtists: List<String> = emptyList(),
    val ddexComposition: List<Pair<String, MutableList<String>>> = emptyList(),
    val ddexProduction: List<Pair<String, MutableList<String>>> = emptyList(),
    val ddexProvider: String? = null
)

internal object SongInfoParser {

    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val EXACT_LIKE_REGEX = Regex("""(\d[\d,]*)\s+(?:other\s+people|likes?)""", RegexOption.IGNORE_CASE)
    private val VIEW_COUNT_SUFFIX_REGEX = Regex("""\s*(?:views?|plays?)\s*$""", RegexOption.IGNORE_CASE)
    private val ISO_DATE_REGEX = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
    private val DISPLAY_DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    private val COMPOSITION_ROLE_KEYWORDS = listOf(
        "composer", "lyricist", "author", "writer", "songwriter",
        "words", "librettist", "adapter", "music publisher", "publisher"
    )

    private val PRODUCTION_ROLE_KEYWORDS = listOf(
        "producer", "engineer", "mixer", "mixing", "mastering",
        "programmer", "programming", "studio", "arranger", "recording",
        "sound", "assistant", "editor", "production", "beatmaker",
        "recordist", "technical", "keyboards programmer", "synthesizer programmer"
    )

    fun parseMptcCredits(root: JsonObject?): ParsedMptcCredits {
        if (root == null) return ParsedMptcCredits()
        val dialog = findFirstObject(root, "dismissableDialogRenderer") ?: return ParsedMptcCredits()

        val performedBy = mutableListOf<String>()
        val writtenBy = mutableListOf<String>()
        val producedBy = mutableListOf<String>()
        var metadataSource: String? = null

        val sections = (dialog["sections"] as? JsonArray).orEmpty()
        for (secEl in sections) {
            val sec = secEl.asJsonObjectOrNull()
                ?.get("dismissableDialogContentSectionRenderer")
                ?.asJsonObjectOrNull()
                ?: continue
            val heading = extractRunsText(sec["title"]).trim().lowercase()
            val lines = extractRunsText(sec["subtitle"])
                .replace("\r\n", "\n")
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("None", ignoreCase = true) }
            if (lines.isEmpty()) continue

            when {
                heading.contains("performed") || heading.contains("artist") -> performedBy.addAll(lines)
                heading.contains("written") || heading.contains("compos") || heading.contains("lyric") -> writtenBy.addAll(lines)
                heading.contains("produc") || heading.contains("engineer") -> producedBy.addAll(lines)
                heading.contains("provided by") || heading.contains("source") || heading.contains("metadata") -> {
                    if (metadataSource.isNullOrBlank()) {
                        metadataSource = lines.joinToString(", ")
                    }
                }
            }
        }

        val secondTitle = dialog["metadata"]
            ?.asJsonObjectOrNull()
            ?.get("musicMultiRowListItemRenderer")
            ?.asJsonObjectOrNull()
            ?.get("secondTitle")
            ?.let(::extractRunsText)
            .orEmpty()
        val releaseYear = YEAR_REGEX.find(secondTitle)?.groupValues?.getOrNull(1)

        return ParsedMptcCredits(
            performedBy = performedBy.distinctBy { it.lowercase() },
            writtenBy = writtenBy.distinctBy { it.lowercase() },
            producedBy = producedBy.distinctBy { it.lowercase() },
            metadataSource = metadataSource,
            releaseYear = releaseYear
        )
    }

    fun parseYoutubeWebNext(root: JsonObject?): ParsedYoutubeWebInfo {
        if (root == null) return ParsedYoutubeWebInfo()

        val primaryInfo = findFirstObject(root, "videoPrimaryInfoRenderer")
        val secondaryInfo = findFirstObject(root, "videoSecondaryInfoRenderer")

        // 1. Streaming / view count
        var streamingCount: String? = null
        val viewCountRenderer = primaryInfo?.get("viewCount")
            ?.asJsonObjectOrNull()
            ?.get("videoViewCountRenderer")
            ?.asJsonObjectOrNull()
        val rawViewText = extractSimpleOrRunsText(viewCountRenderer?.get("viewCount"))
            .ifBlank { extractSimpleOrRunsText(viewCountRenderer?.get("shortViewCount")) }
            .ifBlank { extractSimpleOrRunsText(primaryInfo?.get("viewCount")) }
        if (rawViewText.isNotBlank()) {
            val cleaned = rawViewText.replace(VIEW_COUNT_SUFFIX_REGEX, "").trim()
            if (cleaned.any { it.isDigit() }) {
                streamingCount = cleaned
            }
        }

        // 2. Upload / publish date fallback
        val uploadDate = extractSimpleOrRunsText(primaryInfo?.get("dateText"))
            .removePrefix("Premiered ")
            .removePrefix("Streamed live on ")
            .trim()
            .takeIf { it.isNotBlank() }

        // 3. Like count (exact count from accessibilityText or abbreviated title)
        val likeCount = extractLikeCount(primaryInfo)

        // 4. Description block (DDEX Art Track metadata & structured credits)
        val rawDescription = secondaryInfo?.get("attributedDescription")
            ?.asJsonObjectOrNull()
            ?.get("content")
            ?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: extractRunsText(secondaryInfo?.get("description")).takeIf { it.isNotBlank() }

        val ddex = parseDdexDescription(rawDescription)

        return ParsedYoutubeWebInfo(
            streamingCount = streamingCount,
            likeCount = likeCount,
            uploadDate = uploadDate,
            ddexReleaseDate = ddex.releaseDate,
            ddexAlbumName = ddex.albumName,
            ddexArtists = ddex.artists,
            ddexComposition = ddex.composition,
            ddexProduction = ddex.production,
            ddexProvider = ddex.provider
        )
    }

    fun buildSongInfo(
        track: Track,
        primaryMptc: ParsedMptcCredits,
        fallbackMptc: ParsedMptcCredits?,
        primaryWeb: ParsedYoutubeWebInfo,
        fallbackWeb: ParsedYoutubeWebInfo?,
        ytmNextAlbumTitle: String?
    ): SongInfo {
        val mptc = if (primaryMptc.hasAnyCredits || fallbackMptc == null) primaryMptc else fallbackMptc
        val ddexWeb = if (
            primaryWeb.ddexComposition.isNotEmpty() ||
            primaryWeb.ddexProduction.isNotEmpty() ||
            !primaryWeb.ddexProvider.isNullOrBlank() ||
            !primaryWeb.ddexReleaseDate.isNullOrBlank() ||
            fallbackWeb == null
        ) {
            primaryWeb
        } else {
            fallbackWeb
        }

        // Album name
        val albumName = listOfNotNull(
            ytmNextAlbumTitle?.trim()?.takeIf { it.isNotEmpty() },
            track.cleanAlbum?.trim()?.takeIf { it.isNotEmpty() },
            ddexWeb.ddexAlbumName?.trim()?.takeIf { it.isNotEmpty() },
            primaryWeb.ddexAlbumName?.trim()?.takeIf { it.isNotEmpty() }
        ).firstOrNull()

        // Release date (DDEX "Released on" -> upload date -> MPTC release year)
        val releaseDate = listOfNotNull(
            ddexWeb.ddexReleaseDate,
            primaryWeb.ddexReleaseDate,
            fallbackWeb?.ddexReleaseDate,
            primaryWeb.uploadDate,
            fallbackWeb?.uploadDate,
            mptc.releaseYear,
            primaryMptc.releaseYear
        ).firstOrNull { it.isNotBlank() }

        // Streaming & like counts (prefer primary track's counts, fallback to ATV counterpart)
        val streamingCount = primaryWeb.streamingCount ?: fallbackWeb?.streamingCount
        val likeCount = primaryWeb.likeCount ?: fallbackWeb?.likeCount

        // Artist name(s)
        val artistList = linkedMapOf<String, String>()
        mptc.performedBy.forEach { name ->
            val key = name.trim().lowercase()
            if (key.isNotEmpty()) artistList.putIfAbsent(key, name.trim())
        }
        ddexWeb.ddexArtists.forEach { name ->
            val key = name.trim().lowercase()
            if (key.isNotEmpty()) artistList.putIfAbsent(key, name.trim())
        }
        if (artistList.isEmpty()) {
            Track.parseArtistSegments(track.cleanArtist)
                .filter { it.isArtist }
                .map { it.text.trim() }
                .filter { it.isNotEmpty() }
                .forEach { name -> artistList.putIfAbsent(name.lowercase(), name) }
        }

        // Composition & lyrics: merge DDEX role-tagged credits + MPTC Written by without duplicates
        val compositionMap = linkedMapOf<String, Pair<String, MutableList<String>>>()
        ddexWeb.ddexComposition.forEach { (person, roles) ->
            val key = normalizePersonKey(person)
            val existing = compositionMap[key]
            if (existing == null) {
                compositionMap[key] = person to roles.toMutableList()
            } else {
                roles.forEach { role ->
                    if (existing.second.none { it.equals(role, ignoreCase = true) }) {
                        existing.second.add(role)
                    }
                }
            }
        }
        mptc.writtenBy.forEach { person ->
            val key = normalizePersonKey(person)
            if (!compositionMap.containsKey(key) && person.isNotBlank()) {
                compositionMap[key] = person.trim() to mutableListOf()
            }
        }
        val compositionAndLyrics = compositionMap.values.map { (name, roles) ->
            if (roles.isNotEmpty()) "$name (${roles.joinToString(", ")})" else name
        }

        // Production & engineering: merge DDEX producer/engineer/mixer/mastering + MPTC Produced by
        val productionMap = linkedMapOf<String, Pair<String, MutableList<String>>>()
        ddexWeb.ddexProduction.forEach { (person, roles) ->
            val key = normalizePersonKey(person)
            val existing = productionMap[key]
            if (existing == null) {
                productionMap[key] = person to roles.toMutableList()
            } else {
                roles.forEach { role ->
                    if (existing.second.none { it.equals(role, ignoreCase = true) }) {
                        existing.second.add(role)
                    }
                }
            }
        }
        mptc.producedBy.forEach { person ->
            val key = normalizePersonKey(person)
            val existing = productionMap[key]
            if (existing == null && person.isNotBlank()) {
                productionMap[key] = person.trim() to mutableListOf("Producer")
            } else if (existing != null && existing.second.none { it.contains("producer", ignoreCase = true) }) {
                existing.second.add(0, "Producer")
            }
        }
        val productionAndEngineering = productionMap.values.map { (name, roles) ->
            if (roles.isNotEmpty()) "$name (${roles.joinToString(", ")})" else name
        }

        // Information source
        val sourceParts = mutableListOf<String>()
        val mptcSource = mptc.metadataSource?.trim()?.takeIf { it.isNotEmpty() }
        val ddexProvider = ddexWeb.ddexProvider?.trim()?.takeIf { it.isNotEmpty() }
        if (mptcSource != null) sourceParts.add(mptcSource)
        if (ddexProvider != null && sourceParts.none {
                it.equals(ddexProvider, ignoreCase = true) ||
                    it.contains(ddexProvider, ignoreCase = true) ||
                    ddexProvider.contains(it, ignoreCase = true)
            }
        ) {
            sourceParts.add(ddexProvider)
        } else if (ddexProvider != null && mptcSource != null && ddexProvider.length > mptcSource.length &&
            ddexProvider.contains(mptcSource, ignoreCase = true)
        ) {
            sourceParts[0] = ddexProvider
        }
        val informationSource = if (sourceParts.isNotEmpty()) {
            "${sourceParts.joinToString(" • ")} (via YouTube Music)"
        } else {
            "YouTube Music"
        }

        return SongInfo(
            videoId = track.videoId,
            title = track.title,
            albumName = albumName,
            releaseDate = releaseDate,
            streamingCount = streamingCount,
            likeCount = likeCount,
            artists = artistList.values.toList(),
            compositionAndLyrics = compositionAndLyrics,
            productionAndEngineering = productionAndEngineering,
            informationSource = informationSource
        )
    }

    private data class ParsedDdex(
        val provider: String? = null,
        val artists: List<String> = emptyList(),
        val albumName: String? = null,
        val releaseDate: String? = null,
        val composition: List<Pair<String, MutableList<String>>> = emptyList(),
        val production: List<Pair<String, MutableList<String>>> = emptyList()
    )

    private fun parseDdexDescription(raw: String?): ParsedDdex {
        if (raw.isNullOrBlank()) return ParsedDdex()
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val isAutoGeneratedArtTrack = normalized.contains("Provided to YouTube by", ignoreCase = true) ||
            normalized.contains("Auto-generated by YouTube", ignoreCase = true)

        var provider: String? = null
        val artists = mutableListOf<String>()
        var albumName: String? = null
        var releaseDate: String? = null

        val compMap = linkedMapOf<String, Pair<String, MutableList<String>>>()
        val prodMap = linkedMapOf<String, Pair<String, MutableList<String>>>()

        val paragraphs = normalized
            .split(Regex("""\n\s*\n"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var titleArtistParagraphIdx = -1
        paragraphs.forEachIndexed { pIdx, para ->
            val firstLine = para.lineSequence().firstOrNull()?.trim().orEmpty()
            if (firstLine.startsWith("Provided to YouTube by ", ignoreCase = true)) {
                provider = firstLine.substring("Provided to YouTube by ".length).trim().trimEnd('.')
            } else if (isAutoGeneratedArtTrack && titleArtistParagraphIdx < 0 && firstLine.contains(" · ")) {
                titleArtistParagraphIdx = pIdx
                val parts = firstLine.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size >= 2) {
                    artists.addAll(parts.drop(1))
                }
            } else if (isAutoGeneratedArtTrack &&
                titleArtistParagraphIdx >= 0 &&
                pIdx == titleArtistParagraphIdx + 1 &&
                albumName == null &&
                !firstLine.startsWith("℗") &&
                !firstLine.startsWith("©") &&
                !firstLine.startsWith("Released on:", ignoreCase = true) &&
                !firstLine.startsWith("Auto-generated", ignoreCase = true) &&
                !firstLine.contains(": ")
            ) {
                albumName = firstLine
            }
        }

        // Parse individual lines for Released on & DDEX role credits
        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("Released on:", ignoreCase = true)) {
                val datePart = line.substringAfter(':').trim()
                val isoMatch = ISO_DATE_REGEX.find(datePart)?.groupValues?.getOrNull(1)
                releaseDate = if (isoMatch != null) {
                    runCatching {
                        LocalDate.parse(isoMatch).format(DISPLAY_DATE_FORMATTER)
                    }.getOrDefault(isoMatch)
                } else {
                    datePart.takeIf { it.isNotEmpty() }
                }
                continue
            }

            if (line.startsWith("http://", ignoreCase = true) ||
                line.startsWith("https://", ignoreCase = true) ||
                line.startsWith("Provided to YouTube", ignoreCase = true) ||
                line.startsWith("Auto-generated", ignoreCase = true) ||
                line.startsWith("℗") ||
                line.startsWith("©")
            ) {
                continue
            }

            val colonIdx = line.indexOf(':')
            if (colonIdx !in 2..90) continue
            val rolesChunk = line.substring(0, colonIdx).trim()
            val personName = line.substring(colonIdx + 1).trim()
            if (personName.isEmpty() || personName.startsWith("//") || personName.length > 100) continue
            if (rolesChunk.contains("http", ignoreCase = true)) continue

            val individualRoles = rolesChunk
                .split(',', '&', '/')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val compRoles = mutableListOf<String>()
            val prodRoles = mutableListOf<String>()
            for (role in individualRoles) {
                val lower = role.lowercase()
                if (COMPOSITION_ROLE_KEYWORDS.any { lower.contains(it) }) {
                    // Normalize "Composer Lyricist" -> "Composer, Lyricist"
                    if (lower.contains("composer") && lower.contains("lyricist")) {
                        if (compRoles.none { it.equals("Composer", ignoreCase = true) }) compRoles.add("Composer")
                        if (compRoles.none { it.equals("Lyricist", ignoreCase = true) }) compRoles.add("Lyricist")
                    } else if (compRoles.none { it.equals(role, ignoreCase = true) }) {
                        compRoles.add(role)
                    }
                }
                if (PRODUCTION_ROLE_KEYWORDS.any { lower.contains(it) }) {
                    if (prodRoles.none { it.equals(role, ignoreCase = true) }) {
                        prodRoles.add(role)
                    }
                }
            }

            if (compRoles.isNotEmpty()) {
                addPersonRoles(compMap, personName, compRoles)
            }
            if (prodRoles.isNotEmpty()) {
                addPersonRoles(prodMap, personName, prodRoles)
            }
        }

        return ParsedDdex(
            provider = provider,
            artists = artists.distinctBy { it.lowercase() },
            albumName = albumName,
            releaseDate = releaseDate,
            composition = compMap.values.toList(),
            production = prodMap.values.toList()
        )
    }

    private fun addPersonRoles(
        target: LinkedHashMap<String, Pair<String, MutableList<String>>>,
        personName: String,
        roles: List<String>
    ) {
        val key = normalizePersonKey(personName)
        if (key.isEmpty()) return
        val existing = target[key]
        if (existing == null) {
            target[key] = personName to roles.toMutableList()
        } else {
            roles.forEach { role ->
                if (existing.second.none { it.equals(role, ignoreCase = true) }) {
                    existing.second.add(role)
                }
            }
        }
    }

    private fun normalizePersonKey(name: String): String {
        return name.trim().lowercase().replace(Regex("""\s+"""), " ")
    }

    private fun extractLikeCount(primaryInfo: JsonObject?): String? {
        if (primaryInfo == null) return null
        val segmented = findFirstObject(primaryInfo, "segmentedLikeDislikeButtonViewModel")
        if (segmented != null) {
            val likeVm = findFirstObject(segmented, "likeButtonViewModel") ?: segmented
            val defaultBtn = findFirstObject(likeVm, "defaultButtonViewModel")
                ?.get("buttonViewModel")
                ?.asJsonObjectOrNull()
                ?: findFirstObject(likeVm, "buttonViewModel")

            val accText = defaultBtn?.get("accessibilityText")?.jsonPrimitive?.contentOrNull.orEmpty()
            val exactFromAcc = EXACT_LIKE_REGEX.find(accText)?.groupValues?.getOrNull(1)
            if (!exactFromAcc.isNullOrBlank()) return exactFromAcc

            val shortTitle = defaultBtn?.get("title")?.jsonPrimitive?.contentOrNull?.trim()
            if (!shortTitle.isNullOrBlank() && shortTitle.any { it.isDigit() }) {
                return shortTitle
            }
        }

        // Fallback to legacy toggleButtonRenderer
        val toggleBtn = findFirstObject(primaryInfo, "toggleButtonRenderer")
        if (toggleBtn != null) {
            val accLabel = toggleBtn["defaultText"]
                ?.asJsonObjectOrNull()
                ?.get("accessibility")
                ?.asJsonObjectOrNull()
                ?.get("accessibilityData")
                ?.asJsonObjectOrNull()
                ?.get("label")
                ?.jsonPrimitive?.contentOrNull.orEmpty()
            val exact = EXACT_LIKE_REGEX.find(accLabel)?.groupValues?.getOrNull(1)
            if (!exact.isNullOrBlank()) return exact

            val simple = extractSimpleOrRunsText(toggleBtn["defaultText"])
            if (simple.any { it.isDigit() }) return simple
        }
        return null
    }

    private fun extractRunsText(element: JsonElement?): String {
        val obj = element.asJsonObjectOrNull() ?: return ""
        val runs = obj["runs"] as? JsonArray ?: return ""
        return buildString {
            for (run in runs) {
                val t = run.asJsonObjectOrNull()?.get("text")?.jsonPrimitive?.contentOrNull
                if (t != null) append(t)
            }
        }
    }

    private fun extractSimpleOrRunsText(element: JsonElement?): String {
        val obj = element.asJsonObjectOrNull() ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        return extractRunsText(obj)
    }

    private fun findFirstObject(element: JsonElement?, targetKey: String): JsonObject? {
        when (element) {
            is JsonObject -> {
                element[targetKey]?.asJsonObjectOrNull()?.let { return it }
                for ((_, value) in element) {
                    val found = findFirstObject(value, targetKey)
                    if (found != null) return found
                }
            }
            is JsonArray -> {
                for (item in element) {
                    val found = findFirstObject(item, targetKey)
                    if (found != null) return found
                }
            }
            is JsonPrimitive, null -> Unit
        }
        return null
    }

    private fun JsonElement?.asJsonObjectOrNull(): JsonObject? = this as? JsonObject
}
