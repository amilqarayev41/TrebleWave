package com.amil.treblewave.data.addons

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.util.Locale
import java.util.UUID

/**
 * Wire models compatible with BitChord's HTTP Add-on protocol (`/manifest.json`, `/search`, `/stream/{id}`).
 *
 * An add-on is a standard HTTP JSON service (e.g., Tidal/Qobuz gateways, unified lossless add-ons,
 * or self-hosted Navidrome/Jellyfin/Plex bridges). No remote code is ever downloaded or executed.
 */
@Serializable
data class AddonManifest(
    @SerialName("id") val id: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("version") val version: String = "",
    @SerialName("description") val description: String = "",
    @SerialName("icon") val icon: String? = null,
    @SerialName("resources") val resources: List<String> = emptyList(),
    @SerialName("settings") val settings: List<AddonSetting> = emptyList(),
    @SerialName("allowDownloads") val allowDownloads: JsonElement? = null,
    @SerialName("checkValidLossless") val checkValidLossless: JsonElement? = null
) {
    val downloadsAllowed: Boolean get() = allowDownloads.asFlag() ?: true
    val requiresLosslessOutput: Boolean get() = checkValidLossless.asFlag() ?: false

    val qualityOptions: List<AddonQualityOption>
        get() = settings.firstOrNull { it.key == AddonClient.QUALITY_KEY }
            ?.options.orEmpty()
            .mapNotNull { option ->
                val value = option.stringValue ?: return@mapNotNull null
                AddonQualityOption(value = value, label = option.labelText ?: value)
            }
            .distinctBy { it.value }
            .takeIf { it.size > 1 }
            .orEmpty()

    fun declares(resource: String): Boolean =
        resources.any { it.equals(resource, ignoreCase = true) }

    val isPlayable: Boolean get() = resources.isEmpty() || declares("search")

    val displayName: String get() = name.ifBlank { id }
}

@Serializable
data class AddonSetting(
    @SerialName("key") val key: String = "",
    @SerialName("default") val default: JsonElement? = null,
    @SerialName("options") val options: List<AddonSettingOption> = emptyList()
) {
    val defaultValue: String? get() = default?.asQueryValue()
}

@Serializable
data class AddonSettingOption(
    @SerialName("value") val value: JsonElement? = null,
    @SerialName("label") val label: JsonElement? = null
) {
    val stringValue: String? get() = value?.asQueryValue()
    val labelText: String? get() = label?.asQueryValue()
}

@Serializable
data class AddonQualityOption(
    val value: String,
    val label: String
)

@Serializable
data class AddonSearchResponse(
    @SerialName("tracks") val tracks: List<AddonTrack> = emptyList()
)

@Serializable
data class AddonTrack(
    @SerialName("id") val id: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("artist") val artist: String = "",
    @SerialName("album") val album: String = "",
    @SerialName("duration") val duration: Double? = null,
    @SerialName("artworkURL") val artworkURL: String? = null,
    @SerialName("albumArtworkURL") val albumArtworkURL: String? = null,
    @SerialName("format") val format: String = "",
    @SerialName("audioQuality") val audioQuality: String = "",
    @SerialName("provider") val provider: String = "",
    @SerialName("isrc") val isrc: String? = null,
    @SerialName("audioMode") val audioMode: String? = null,
    @SerialName("audioModes") val audioModes: List<String> = emptyList(),
    @SerialName("atmos") val atmos: Boolean? = null,
    @SerialName("streamURL") val streamURL: String? = null
) {
    val durationSec: Int? get() = duration?.takeIf { it > 0 }?.toInt()
    val artwork: String? get() = artworkURL?.ifBlank { null } ?: albumArtworkURL?.ifBlank { null }

    val isDolbyAtmos: Boolean
        get() = atmos == true || ATMOS_HINT.containsMatchIn(
            "$audioQuality ${audioMode.orEmpty()} ${audioModes.joinToString(" ")} $format"
        )

    val isHiRes: Boolean get() = HI_RES_HINT.containsMatchIn("$audioQuality $format")
    val isLossless: Boolean
        get() = isHiRes || LOSSLESS_HINT.containsMatchIn("$audioQuality $format")
}

@Serializable
data class AddonStream(
    @SerialName("url") val url: String = "",
    @SerialName("format") val format: String = "",
    @SerialName("quality") val quality: String = "",
    @SerialName("streamQuality") val streamQuality: String = "",
    @SerialName("audioQuality") val audioQuality: String = "",
    @SerialName("provider") val provider: String = "",
    @SerialName("codec") val codec: String? = null,
    @SerialName("fileCodec") val fileCodec: String? = null,
    @SerialName("container") val container: String? = null,
    @SerialName("containerFormat") val containerFormat: String? = null,
    @SerialName("manifest") val manifest: String? = null,
    @SerialName("mediaType") val mediaType: String? = null,
    @SerialName("mimeType") val mimeType: String? = null,
    @SerialName("encrypted") val encrypted: JsonElement? = null,
    @SerialName("sampleRate") val sampleRate: Double? = null,
    @SerialName("bitDepth") val bitDepth: Double? = null,
    @SerialName("bitrate") val bitrate: Double? = null,
    @SerialName("expiresAt") val expiresAt: Long? = null,
    @SerialName("audioMode") val audioMode: String? = null,
    @SerialName("audioModes") val audioModes: List<String> = emptyList(),
    @SerialName("headers") val headers: Map<String, String> = emptyMap(),
    @SerialName("error") val error: String? = null
) {
    val statedCodec: String?
        get() = (codec?.ifBlank { null } ?: fileCodec?.ifBlank { null })?.lowercase(Locale.ROOT)

    val statedContainer: String?
        get() = (container?.ifBlank { null } ?: containerFormat?.ifBlank { null })?.lowercase(Locale.ROOT)

    val qualityText: String get() = "$quality $streamQuality $audioQuality $format"

    val isEncrypted: Boolean
        get() {
            val element = encrypted as? JsonPrimitive ?: return false
            element.booleanOrNull?.let { return it }
            return element.content.isNotBlank() &&
                !element.content.equals("false", ignoreCase = true) &&
                !element.content.equals("none", ignoreCase = true)
        }

    val transport: String?
        get() {
            val stated = manifest?.ifBlank { null }
                ?: mediaType?.ifBlank { null }
                ?: format.ifBlank { null }
                ?: return null
            return when (stated.lowercase(Locale.ROOT)) {
                "hls", "m3u8", "application/x-mpegurl", "application/vnd.apple.mpegurl" -> TRANSPORT_HLS
                "dash", "mpd", "application/dash+xml" -> TRANSPORT_DASH
                else -> {
                    val lowerUrl = url.substringBefore('?').lowercase(Locale.ROOT)
                    when {
                        lowerUrl.endsWith(".mpd") -> TRANSPORT_DASH
                        lowerUrl.endsWith(".m3u8") -> TRANSPORT_HLS
                        else -> null
                    }
                }
            }
        }

    val sampleRateHz: Int?
        get() = sampleRate?.takeIf { it > 0 }?.let {
            if (it < 1000) (it * 1000).toInt() else it.toInt()
        } ?: KHZ_LABEL.find(qualityText)?.groupValues?.get(1)?.toDoubleOrNull()
            ?.takeIf { it > 0 }?.let { (it * 1000).toInt() }

    val bits: Int?
        get() = bitDepth?.takeIf { it > 0 }?.toInt()
            ?: BIT_DEPTH_LABEL.find(qualityText)?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it in 8..32 }

    val kbps: Int?
        get() = bitrate?.takeIf { it > 0 }?.let {
            if (it > 3_000) (it / 1000).toInt() else it.toInt()
        } ?: KBPS_LABEL.find(qualityText)?.groupValues?.get(1)?.toIntOrNull()

    val isDolbyAtmos: Boolean
        get() = ATMOS_HINT.containsMatchIn(
            "$qualityText ${audioMode.orEmpty()} ${audioModes.joinToString(" ")} ${statedCodec.orEmpty()}"
        )

    fun resolvedMimeType(): String {
        return when (transport) {
            TRANSPORT_DASH -> "application/dash+xml"
            TRANSPORT_HLS -> "application/x-mpegURL"
            else -> {
                mimeType?.takeIf { it.isNotBlank() }?.let { return it }
                when (statedCodec ?: statedContainer ?: format.lowercase(Locale.ROOT)) {
                    "flac" -> "audio/flac"
                    "mp3" -> "audio/mpeg"
                    "aac", "m4a", "mp4", "alac" -> "audio/mp4"
                    "opus", "ogg", "vorbis" -> "audio/ogg"
                    "wav" -> "audio/wav"
                    else -> "audio/mp4"
                }
            }
        }
    }

    fun summaryBadge(fallbackProvider: String): String {
        val prov = provider.ifBlank { fallbackProvider }
        val codecLabel = when {
            isDolbyAtmos -> "Dolby Atmos"
            statedCodec == "flac" || LOSSLESS_HINT.containsMatchIn(qualityText) -> {
                val b = bits
                val sr = sampleRateHz
                when {
                    b != null && sr != null -> "FLAC ${b}-bit/${formatKhz(sr)}"
                    b != null -> "FLAC ${b}-bit"
                    else -> "FLAC"
                }
            }
            kbps != null -> "${(statedCodec ?: "Audio").uppercase(Locale.ROOT)} ${kbps}kbps"
            else -> quality.ifBlank { format.uppercase(Locale.ROOT) }.ifBlank { "Stream" }
        }
        return if (prov.isNotBlank()) "$prov · $codecLabel" else codecLabel
    }

    private fun formatKhz(hz: Int): String {
        val khz = hz / 1000.0
        return if (hz % 1000 == 0) "${hz / 1000}kHz" else String.format(Locale.US, "%.1fkHz", khz)
    }

    companion object {
        const val TRANSPORT_HLS = "hls"
        const val TRANSPORT_DASH = "dash"

        private val KBPS_LABEL = Regex("""(\d{2,4})\s*kbps""", RegexOption.IGNORE_CASE)
        private val KHZ_LABEL = Regex("""([\d.]+)\s*kHz""", RegexOption.IGNORE_CASE)
        private val BIT_DEPTH_LABEL = Regex("""(\d{1,2})\s*-?\s*bit""", RegexOption.IGNORE_CASE)
    }
}

/**
 * User-configured HTTP Add-on persisted in SharedPreferences.
 * Order in the list defines resolution priority (top = tried first; YouTube Music is fallback).
 */
@Serializable
data class AddonConfig(
    val id: String = UUID.randomUUID().toString(),
    val manifestId: String = "",
    val name: String = "",
    val baseUrl: String = "",
    val description: String = "",
    val version: String = "",
    val enabled: Boolean = true,
    val allowDownloads: Boolean = true,
    val qualityOptions: List<AddonQualityOption> = emptyList(),
    val pickedQuality: String? = null,
    val authToken: String = ""
) {
    val displayName: String
        get() = name.ifBlank {
            AddonClient.hostLabel(baseUrl).ifBlank { "Custom Add-on" }
        }

    val activeQuality: AddonQualityOption?
        get() = qualityOptions.firstOrNull { it.value == pickedQuality } ?: qualityOptions.firstOrNull()
}

sealed interface AddonHealth {
    data object Checking : AddonHealth
    data class Ok(val detail: String?) : AddonHealth
    data class Unreachable(val reason: String) : AddonHealth
    data class Rejected(val reason: String) : AddonHealth
}

data class ResolvedAddonStream(
    val url: String,
    val addonId: String,
    val addonName: String,
    val sourceLabel: String,
    val mimeType: String,
    val transport: String?,
    val bitrateBps: Int,
    val durationSeconds: Int?,
    val headers: Map<String, String>,
    val expiresAtEpochMs: Long
)

private val HI_RES_HINT = Regex("""hi[-_ ]?res|24[-_ ]?bit""", RegexOption.IGNORE_CASE)
private val LOSSLESS_HINT = Regex("""lossless|flac|alac|wav|aiff|hi[-_ ]?res|24[-_ ]?bit|16[-_ ]?bit""", RegexOption.IGNORE_CASE)
private val ATMOS_HINT = Regex("""atmos|dolby|eac3[_-]?joc|ec-?3|ac-?4""", RegexOption.IGNORE_CASE)

internal fun JsonElement?.asFlag(): Boolean? {
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    primitive.booleanOrNull?.let { return it }
    return when (primitive.content.trim().lowercase(Locale.ROOT)) {
        "1", "true", "yes", "on" -> true
        "0", "false", "no", "off" -> false
        else -> primitive.content.toDoubleOrNull()?.let { it != 0.0 }
    }
}

private fun JsonElement.asQueryValue(): String? {
    if (this is JsonNull) return null
    val primitive = this as? JsonPrimitive ?: return null
    return primitive.content.ifBlank { null }
}
