package com.amil.treblewave.data.addons

import android.content.Context
import android.content.SharedPreferences
import com.amil.treblewave.data.preferences.AudioQuality
import com.amil.treblewave.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages user-installed BitChord-compatible HTTP add-ons (Tidal, Qobuz, self-hosted, etc.)
 * and resolves external streams in priority order with YouTube Music as seamless fallback.
 */
class AddonManager(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val _addons = MutableStateFlow(loadStoredAddons())
    val addons: StateFlow<List<AddonConfig>> = _addons.asStateFlow()

    private val clients = ConcurrentHashMap<String, AddonClient>()

    init {
        rebuildClients(_addons.value)
    }

    fun hasActiveAddons(isDownload: Boolean = false): Boolean {
        return _addons.value.any { cfg ->
            cfg.enabled && cfg.baseUrl.isNotBlank() && (!isDownload || cfg.allowDownloads)
        }
    }

    /**
     * Probes [rawUrl] for a BitChord-compatible `/manifest.json` (or falls back to `/search` probe)
     * and returns a populated [AddonConfig] ready to be saved.
     */
    suspend fun probeAndIdentify(
        rawUrl: String,
        customName: String = "",
        authToken: String = "",
        existing: AddonConfig? = null
    ): Result<AddonConfig> = withContext(Dispatchers.IO) {
        val normalized = AddonClient.normalizeBase(rawUrl)
        if (normalized.toHttpUrlOrNull() == null) {
            return@withContext Result.failure(AddonException("Enter a valid http:// or https:// add-on URL"))
        }

        val probeClient = AddonClient(
            rawBaseUrl = normalized,
            baseOkHttpClient = okHttpClient,
            pickedQuality = existing?.pickedQuality,
            authToken = authToken
        )

        val manifestRes = probeClient.manifest(forceRefresh = true)
        manifestRes.fold(
            onSuccess = { manifest ->
                val resolvedName = customName.trim().ifBlank { manifest.displayName }
                val baseConfig = existing ?: AddonConfig()
                Result.success(
                    baseConfig.copy(
                        manifestId = manifest.id,
                        name = resolvedName,
                        baseUrl = normalized,
                        description = manifest.description,
                        version = manifest.version,
                        allowDownloads = manifest.downloadsAllowed,
                        qualityOptions = manifest.qualityOptions,
                        pickedQuality = existing?.pickedQuality?.takeIf { picked ->
                            manifest.qualityOptions.any { it.value == picked }
                        },
                        authToken = authToken.trim()
                    )
                )
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                // Fallback: some add-ons omit manifest.json and expose /search directly
                val searchProbe = probeClient.probeSearch()
                if (searchProbe.isSuccess) {
                    val baseConfig = existing ?: AddonConfig()
                    Result.success(
                        baseConfig.copy(
                            manifestId = "",
                            name = customName.trim().ifBlank { AddonClient.hostLabel(normalized) },
                            baseUrl = normalized,
                            description = "Custom HTTP Add-on (search endpoint active)",
                            version = "",
                            allowDownloads = true,
                            qualityOptions = emptyList(),
                            pickedQuality = null,
                            authToken = authToken.trim()
                        )
                    )
                } else {
                    Result.failure(err)
                }
            }
        )
    }

    suspend fun checkHealth(config: AddonConfig): AddonHealth = withContext(Dispatchers.IO) {
        if (config.baseUrl.isBlank()) return@withContext AddonHealth.Rejected("Add-on URL is empty")
        val client = getOrCreateClient(config)
        client.manifest(forceRefresh = true).fold(
            onSuccess = { manifest ->
                // Sync latest manifest metadata if anything updated server-side
                syncManifestPolicy(config.id, manifest)
                val detail = listOfNotNull(
                    manifest.version.takeIf { it.isNotBlank() }?.let { "v$it" },
                    manifest.qualityOptions.size.takeIf { it > 1 }?.let { "$it quality tiers" }
                ).joinToString(" · ").ifBlank { "Online" }
                AddonHealth.Ok(detail)
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                if (client.probeSearch().isSuccess) {
                    AddonHealth.Ok("Search endpoint online")
                } else if (err is AddonException) {
                    AddonHealth.Rejected(err.message ?: "Rejected")
                } else {
                    AddonHealth.Unreachable(err.message ?: "Could not reach add-on")
                }
            }
        )
    }

    fun duplicateOf(rawUrl: String, exceptId: String? = null): AddonConfig? {
        val normalized = AddonClient.normalizeBase(rawUrl).lowercase()
        return _addons.value.firstOrNull {
            it.id != exceptId && AddonClient.normalizeBase(it.baseUrl).lowercase() == normalized
        }
    }

    fun addAddon(config: AddonConfig) {
        val cleaned = config.copy(baseUrl = AddonClient.normalizeBase(config.baseUrl))
        publish(_addons.value + cleaned)
    }

    fun updateAddon(config: AddonConfig) {
        val cleaned = config.copy(baseUrl = AddonClient.normalizeBase(config.baseUrl))
        clients.remove(cleaned.id)?.clearCaches()
        publish(_addons.value.map { if (it.id == cleaned.id) cleaned else it })
    }

    fun removeAddon(id: String) {
        clients.remove(id)?.clearCaches()
        publish(_addons.value.filterNot { it.id == id })
    }

    fun setAddonEnabled(id: String, enabled: Boolean) {
        publish(_addons.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun setPickedQuality(id: String, qualityValue: String?) {
        clients.remove(id)?.clearCaches()
        publish(_addons.value.map { if (it.id == id) it.copy(pickedQuality = qualityValue) else it })
    }

    fun moveAddon(fromIndex: Int, toIndex: Int) {
        val list = _addons.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        publish(list)
    }

    /**
     * Attempts to resolve [track] from enabled add-ons in priority order.
     * Returns `null` if no add-on matches or serves a playable non-encrypted stream,
     * allowing [StreamResolver] to fall back cleanly to YouTube Music.
     */
    suspend fun resolveStreamForTrack(
        track: Track,
        preferredQuality: AudioQuality,
        isDownload: Boolean
    ): ResolvedAddonStream? = withContext(Dispatchers.IO) {
        if (track.isLocalFile || track.title.isBlank()) return@withContext null

        val activeConfigs = _addons.value.filter { cfg ->
            cfg.enabled && cfg.baseUrl.isNotBlank() && (!isDownload || cfg.allowDownloads)
        }
        if (activeConfigs.isEmpty()) return@withContext null

        val tier = when (preferredQuality) {
            AudioQuality.HIGH -> AddonClient.TIER_LOSSLESS
            AudioQuality.MEDIUM -> AddonClient.TIER_HIGH
            AudioQuality.LOW -> AddonClient.TIER_LOW
        }

        val cleanArtist = track.cleanArtist.takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        val query = listOf(track.title.trim(), cleanArtist.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        val target = TrackMatcher.Target(
            title = track.title,
            artist = cleanArtist,
            durationSec = track.durationSeconds,
            album = track.cleanAlbum
        )

        for (config in activeConfigs) {
            val client = getOrCreateClient(config)
            val rows = runCatching {
                client.search(
                    query = query,
                    tier = tier,
                    title = track.title,
                    artist = cleanArtist
                ).getOrNull()
            }.getOrNull().orEmpty()
            if (rows.isEmpty()) continue

            val candidates = rows
                .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                .map { row ->
                    val bonus = when {
                        row.isHiRes -> 18
                        row.isLossless -> 12
                        else -> 0
                    }
                    TrackMatcher.Candidate(
                        item = row,
                        title = row.title,
                        artist = row.artist,
                        durationSec = row.durationSec,
                        album = row.album.ifBlank { null },
                        bonusScore = bonus
                    )
                }

            val matched = TrackMatcher.best(
                candidates = candidates,
                target = target,
                strictLength = target.durationSec != null,
                maxDurationDriftSec = 10,
                requireSharedArtist = cleanArtist.isNotBlank()
            ) ?: continue

            val streamAnswer = runCatching {
                client.stream(trackId = matched.id, tier = tier).getOrNull()
            }.getOrNull()

            val effectiveStream = when {
                streamAnswer != null && streamAnswer.url.isNotBlank() -> streamAnswer
                !matched.streamURL.isNullOrBlank() -> AddonStream(
                    url = matched.streamURL,
                    format = matched.format,
                    audioQuality = matched.audioQuality,
                    provider = matched.provider
                )
                else -> null
            } ?: continue

            if (effectiveStream.isEncrypted) continue
            val finalUrl = effectiveStream.url.trim()
            if (finalUrl.toHttpUrlOrNull() == null) continue

            // Downloads require progressive direct files rather than multi-segment DASH/HLS manifests
            if (isDownload && effectiveStream.transport != null) continue

            val expiresAtMs = effectiveStream.expiresAt
                ?.let { ts -> if (ts < 10_000_000_000L) ts * 1000L else ts }
                ?: (System.currentTimeMillis() + 30L * 60L * 1000L)

            val bitrateBps = (effectiveStream.kbps ?: if (matched.isLossless) 1411 else 320) * 1000
            val providerFallback = matched.provider.ifBlank { config.displayName }

            return@withContext ResolvedAddonStream(
                url = finalUrl,
                addonId = config.id,
                addonName = config.displayName,
                sourceLabel = effectiveStream.summaryBadge(providerFallback),
                mimeType = effectiveStream.resolvedMimeType(),
                transport = effectiveStream.transport,
                bitrateBps = bitrateBps,
                durationSeconds = matched.durationSec ?: track.durationSeconds,
                headers = effectiveStream.headers,
                expiresAtEpochMs = expiresAtMs
            )
        }

        null
    }

    private fun syncManifestPolicy(configId: String, manifest: AddonManifest) {
        val current = _addons.value.firstOrNull { it.id == configId } ?: return
        val updated = current.copy(
            manifestId = manifest.id.ifBlank { current.manifestId },
            name = current.name.ifBlank { manifest.displayName },
            description = manifest.description.ifBlank { current.description },
            version = manifest.version.ifBlank { current.version },
            allowDownloads = manifest.downloadsAllowed,
            qualityOptions = manifest.qualityOptions
        )
        if (updated != current) {
            publish(_addons.value.map { if (it.id == configId) updated else it })
        }
    }

    private fun getOrCreateClient(config: AddonConfig): AddonClient {
        return clients.getOrPut(config.id) {
            AddonClient(
                rawBaseUrl = config.baseUrl,
                baseOkHttpClient = okHttpClient,
                pickedQuality = config.pickedQuality,
                authToken = config.authToken
            )
        }
    }

    private fun rebuildClients(configs: List<AddonConfig>) {
        val validIds = configs.map { it.id }.toSet()
        clients.keys.toList().filterNot { it in validIds }.forEach { removed ->
            clients.remove(removed)?.clearCaches()
        }
    }

    private fun loadStoredAddons(): List<AddonConfig> {
        val raw = prefs.getString(KEY_ADDONS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(AddonConfig.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private fun publish(next: List<AddonConfig>) {
        _addons.value = next
        rebuildClients(next)
        val encoded = json.encodeToString(ListSerializer(AddonConfig.serializer()), next)
        prefs.edit().putString(KEY_ADDONS, encoded).apply()
    }

    companion object {
        private const val PREFS_NAME = "treblewave_addons"
        private const val KEY_ADDONS = "configured_addons_json"
    }
}
