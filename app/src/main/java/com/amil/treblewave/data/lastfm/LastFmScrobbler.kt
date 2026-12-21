package com.amil.treblewave.data.lastfm

import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Observes live playback from [PlayerConnection] to send Last.fm `track.updateNowPlaying`
 * notifications, accurately accumulate active play time (immune to seeks/pauses), submit
 * `track.scrobble` once the Last.fm threshold is reached, persist offline scrobbles when network
 * is unavailable, and sync loved tracks (`track.love` / `track.unlove`).
 */
class LastFmScrobbler(
    private val authManager: LastFmAuthManager,
    private val client: LastFmClient,
    private val playerConnection: PlayerConnection
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var started = false

    private var trackedVideoId: String? = null
    private var trackedQueueItemId: Long? = null
    private var trackedArtist: String = ""
    private var trackedTitle: String = ""
    private var trackedAlbum: String? = null
    private var trackedStartedAtSec: Long = 0L
    private var accumulatedPlayMs: Long = 0L
    private var lastTickWallMs: Long = 0L
    private var hasSentNowPlaying: Boolean = false
    private var hasScrobbledCurrent: Boolean = false

    fun start() {
        if (started) return
        started = true

        scope.launch {
            // Flush any previously queued offline scrobbles on launch
            if (authManager.isConnected && authManager.state.value.pendingScrobbles.isNotEmpty()) {
                flushPendingScrobbles()
            }

            playerConnection.uiState.collectLatest { state ->
                val track = state.currentTrack
                if (track == null || track.isPodcastEpisode) {
                    resetActiveTrack()
                    return@collectLatest
                }

                val currentQueueItemId = state.queueItemIds.getOrNull(state.currentQueueIndex)
                val isNewListen = track.videoId != trackedVideoId ||
                    (currentQueueItemId != null && currentQueueItemId != trackedQueueItemId)

                val nowWallMs = System.currentTimeMillis()
                if (isNewListen) {
                    trackedVideoId = track.videoId
                    trackedQueueItemId = currentQueueItemId
                    trackedArtist = cleanArtistForScrobble(track.cleanArtist)
                    trackedTitle = track.title.trim()
                    trackedAlbum = track.cleanAlbum?.takeIf { it.isNotBlank() }
                    trackedStartedAtSec = nowWallMs / 1000L
                    accumulatedPlayMs = 0L
                    lastTickWallMs = nowWallMs
                    hasSentNowPlaying = false
                    hasScrobbledCurrent = false
                }

                val config = authManager.state.value
                if (!config.isConnected) {
                    lastTickWallMs = nowWallMs
                    return@collectLatest
                }

                // 1. Send "Now Playing" once playback actually begins on this track
                if (state.isPlaying && !hasSentNowPlaying && config.nowPlayingEnabled &&
                    trackedArtist.isNotBlank() && trackedTitle.isNotBlank()
                ) {
                    hasSentNowPlaying = true
                    val durSec = resolveDurationSec(state.durationMs, track.durationSeconds)
                    val artistSnap = trackedArtist
                    val titleSnap = trackedTitle
                    val albumSnap = trackedAlbum
                    scope.launch {
                        client.updateNowPlaying(
                            config = config,
                            artist = artistSnap,
                            track = titleSnap,
                            album = albumSnap,
                            durationSec = durSec
                        )
                    }
                }

                // 2. Accumulate real active playback time (clamped per tick so seeks don't fake time)
                if (state.isPlaying && !state.isBuffering) {
                    val elapsed = (nowWallMs - lastTickWallMs).coerceIn(0L, 2_500L)
                    accumulatedPlayMs += elapsed
                }
                lastTickWallMs = nowWallMs

                // 3. Submit scrobble once official Last.fm threshold is reached
                if (!hasScrobbledCurrent &&
                    config.scrobbleEnabled &&
                    trackedArtist.isNotBlank() &&
                    trackedTitle.isNotBlank()
                ) {
                    val durMs = state.durationMs.takeIf { it > 0L }
                        ?: ((track.durationSeconds ?: 0) * 1000L)
                    val meetsMinTrackLength = durMs == 0L || durMs >= MIN_SCROBBLE_DURATION_MS
                    if (meetsMinTrackLength) {
                        val thresholdMs = if (durMs > 0L) {
                            ((durMs * config.scrobbleThresholdPercent) / 100L)
                                .coerceIn(MIN_PLAY_TIME_MS, MAX_THRESHOLD_MS)
                        } else {
                            MIN_PLAY_TIME_MS
                        }
                        if (accumulatedPlayMs >= thresholdMs) {
                            hasScrobbledCurrent = true
                            val pending = PendingScrobble(
                                artist = trackedArtist,
                                track = trackedTitle,
                                album = trackedAlbum,
                                timestampSec = trackedStartedAtSec.takeIf { it > 0L }
                                    ?: (System.currentTimeMillis() / 1000L),
                                durationSec = resolveDurationSec(state.durationMs, track.durationSeconds)
                            )
                            submitOrQueueScrobble(pending)
                        }
                    }
                }
            }
        }
    }

    fun onTrackLoveChanged(track: Track, loved: Boolean) {
        val config = authManager.state.value
        if (!config.isConnected || !config.loveSyncEnabled || track.isPodcastEpisode) return
        val artist = cleanArtistForScrobble(track.cleanArtist)
        val title = track.title.trim()
        if (artist.isBlank() || title.isBlank()) return
        scope.launch {
            client.setTrackLoved(config = config, artist = artist, track = title, loved = loved)
        }
    }

    suspend fun flushPendingScrobbles(): Result<Int> {
        val config = authManager.state.value
        if (!config.isConnected) return Result.failure(IllegalStateException("Not connected to Last.fm"))
        val pending = config.pendingScrobbles
        if (pending.isEmpty()) return Result.success(0)

        var totalFlushed = 0
        for (chunk in pending.chunked(50)) {
            val res = client.scrobbleBatch(config, chunk)
            if (res.isSuccess) {
                authManager.removePendingScrobbles(chunk)
                totalFlushed += chunk.size
            } else {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Scrobble flush failed"))
            }
        }
        return Result.success(totalFlushed)
    }

    private fun submitOrQueueScrobble(item: PendingScrobble) {
        scope.launch {
            val config = authManager.state.value
            if (!config.isConnected) return@launch
            val batch = (config.pendingScrobbles + item).takeLast(50)
            val result = client.scrobbleBatch(config, batch)
            if (result.isSuccess) {
                if (config.pendingScrobbles.isNotEmpty()) {
                    authManager.removePendingScrobbles(config.pendingScrobbles)
                }
            } else {
                authManager.enqueuePendingScrobble(item)
            }
        }
    }

    private fun resetActiveTrack() {
        trackedVideoId = null
        trackedQueueItemId = null
        trackedArtist = ""
        trackedTitle = ""
        trackedAlbum = null
        trackedStartedAtSec = 0L
        accumulatedPlayMs = 0L
        lastTickWallMs = 0L
        hasSentNowPlaying = false
        hasScrobbledCurrent = false
    }

    private fun resolveDurationSec(durationMs: Long, fallbackSec: Int?): Int? {
        return when {
            durationMs > 0L -> (durationMs / 1000L).toInt().takeIf { it > 0 }
            fallbackSec != null && fallbackSec > 0 -> fallbackSec
            else -> null
        }
    }

    private fun cleanArtistForScrobble(rawArtist: String): String {
        val primary = rawArtist
            .substringBefore(" • ")
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .trim()
        return if (primary.equals("Unknown Artist", ignoreCase = true)) "" else primary
    }

    companion object {
        private const val MIN_SCROBBLE_DURATION_MS = 30_000L
        private const val MIN_PLAY_TIME_MS = 30_000L
        private const val MAX_THRESHOLD_MS = 240_000L // 4 minutes max per official Last.fm rules
    }
}
