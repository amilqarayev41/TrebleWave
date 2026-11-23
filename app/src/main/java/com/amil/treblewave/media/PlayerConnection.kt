package com.amil.treblewave.media

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

data class PlayerUiState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val errorMessage: String? = null
)

class PlayerConnection(
    context: Context,
    private val artworkLoader: ArtworkLoader,
    private val streamResolver: StreamResolver? = null,
    private val onTrackPlayed: (suspend (Track) -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var playTrackJob: Job? = null

    private val trackLookup = mutableMapOf<String, Track>()

    @Volatile
    private var isResolvingTrack: Boolean = false

    @Volatile
    private var isInitialTrackStart: Boolean = false

    @Volatile
    private var lastSeekAtMs: Long = 0L

    @Volatile
    private var lastSeekTargetMs: Long = 0L

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncPlayerState(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            isResolvingTrack = false
            isInitialTrackStart = false
            val detail = error.cause?.localizedMessage
                ?.takeIf { it.isNotBlank() }
                ?: error.localizedMessage
                ?: "Playback error (${error.errorCodeName})"
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = detail
                )
            }
        }
    }

    init {
        connect()
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { mediaController ->
                        controller = mediaController
                        mediaController.addListener(playerListener)
                        syncPlayerState(mediaController)
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(errorMessage = "MediaController error: ${err.message}")
                        }
                    }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track)) {
        val activeQueue = if (queue.isEmpty()) listOf(track) else queue
        activeQueue.forEach { trackLookup[it.videoId] = it }
        streamResolver?.registerTracks(activeQueue)

        val startIndex = activeQueue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)

        val mediaController = controller
        if (mediaController == null) {
            connect()
            return
        }

        playTrackJob?.cancel()
        lastSeekAtMs = 0L
        isResolvingTrack = true
        isInitialTrackStart = true

        _uiState.update {
            it.copy(
                currentTrack = track,
                isPlaying = true,
                positionMs = 0L,
                isBuffering = true,
                errorMessage = null
            )
        }

        if (onTrackPlayed != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { onTrackPlayed.invoke(track) }
            }
        }

        // Pre-warm the next track's official ATV ID + audio stream in background
        activeQueue.getOrNull(startIndex + 1)?.let { nextTrack ->
            streamResolver?.prefetchTrackAsync(nextTrack)
        }

        playTrackJob = scope.launch {
            // Resolve official Album/Topic Audio (MUSIC_VIDEO_TYPE_ATV) before starting ExoPlayer
            // so OMV music videos inside albums/playlists switch seamlessly to official album audio.
            val resolvedStartVideoId = if (streamResolver != null && !track.isOfficialAudio) {
                streamResolver.resolveOfficialAudioVideoId(track)
            } else {
                track.videoId
            }

            if (resolvedStartVideoId != track.videoId) {
                trackLookup[resolvedStartVideoId] = track
            }
            streamResolver?.prefetchAsync(resolvedStartVideoId)

            val mediaItems = activeQueue.mapIndexed { idx, item ->
                val playbackId = if (idx == startIndex) {
                    resolvedStartVideoId
                } else {
                    streamResolver?.getCachedAtvVideoId(item.videoId) ?: item.videoId
                }
                if (playbackId != item.videoId) {
                    trackLookup[playbackId] = item
                }
                item.toMediaItem(playbackVideoId = playbackId)
            }

            isResolvingTrack = false
            mediaController.setMediaItems(mediaItems, startIndex, 0L)
            mediaController.prepare()
            mediaController.play()
        }
    }

    fun togglePlayPause() {
        val mediaController = controller ?: return
        val shouldPause = isResolvingTrack ||
            (mediaController.playWhenReady &&
                mediaController.playbackState != Player.STATE_IDLE &&
                mediaController.playbackState != Player.STATE_ENDED)

        if (shouldPause) {
            playTrackJob?.cancel()
            isResolvingTrack = false
            isInitialTrackStart = false
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false
                )
            }
            mediaController.pause()
        } else {
            val needsBuffer = mediaController.playbackState != Player.STATE_READY
            isInitialTrackStart = needsBuffer
            _uiState.update {
                it.copy(
                    errorMessage = null,
                    isPlaying = true,
                    isBuffering = needsBuffer
                )
            }
            if (mediaController.playbackState == Player.STATE_IDLE ||
                mediaController.playbackState == Player.STATE_ENDED
            ) {
                mediaController.prepare()
            }
            mediaController.play()
        }
    }

    fun skipToNext() {
        val mediaController = controller ?: return
        if (mediaController.hasNextMediaItem()) {
            playTrackJob?.cancel()
            isResolvingTrack = false
            isInitialTrackStart = true
            lastSeekAtMs = 0L
            _uiState.update {
                it.copy(
                    errorMessage = null,
                    positionMs = 0L,
                    isPlaying = true,
                    isBuffering = true
                )
            }
            mediaController.seekToNextMediaItem()
            if (mediaController.playbackState == Player.STATE_IDLE) {
                mediaController.prepare()
            }
            mediaController.play()
        }
    }

    fun skipToPrevious() {
        val mediaController = controller ?: return
        playTrackJob?.cancel()
        isResolvingTrack = false
        lastSeekAtMs = 0L
        if (mediaController.currentPosition > 3_000L || !mediaController.hasPreviousMediaItem()) {
            mediaController.seekTo(0L)
            _uiState.update { it.copy(errorMessage = null, positionMs = 0L, isPlaying = true) }
        } else {
            isInitialTrackStart = true
            mediaController.seekToPreviousMediaItem()
            _uiState.update {
                it.copy(
                    errorMessage = null,
                    positionMs = 0L,
                    isPlaying = true,
                    isBuffering = true
                )
            }
        }
        if (mediaController.playbackState == Player.STATE_IDLE) {
            mediaController.prepare()
        }
        mediaController.play()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        lastSeekTargetMs = clamped
        lastSeekAtMs = System.currentTimeMillis()
        _uiState.update { it.copy(positionMs = clamped) }
        controller?.seekTo(clamped)
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun resolveEffectivePosition(reportedPositionMs: Long): Long {
        val clamped = reportedPositionMs.coerceAtLeast(0L)
        val elapsedSinceSeek = System.currentTimeMillis() - lastSeekAtMs
        return if (elapsedSinceSeek in 0L..750L && abs(clamped - lastSeekTargetMs) > 1500L) {
            lastSeekTargetMs
        } else {
            clamped
        }
    }

    private fun syncPlayerState(player: Player) {
        val currentItem = player.currentMediaItem
        val resolvedTrack = currentItem?.let { item ->
            trackLookup[item.mediaId] ?: item.toFallbackTrack()
        }
        val playWhenReady = player.playWhenReady
        val playbackState = player.playbackState
        val activelyPlaying = player.isPlaying

        // Keep initial loading spinner active until ExoPlayer actually reaches STATE_READY with active audio
        if (activelyPlaying || !playWhenReady || playbackState == Player.STATE_ENDED) {
            isInitialTrackStart = false
        }

        // Base Play vs. Pause icon strictly on playWhenReady so seeking/buffering never flashes Play
        val uiIsPlaying = when {
            isResolvingTrack -> true
            else -> playWhenReady && playbackState != Player.STATE_ENDED
        }

        // Never show a loading spinner when paused (playWhenReady == false)
        val uiIsBuffering = when {
            isResolvingTrack -> true
            !playWhenReady -> false
            isInitialTrackStart -> playbackState != Player.STATE_READY || !activelyPlaying
            else -> playbackState == Player.STATE_BUFFERING
        }

        val duration = player.duration.takeIf { it > 0 } ?: 0L
        val position = resolveEffectivePosition(player.currentPosition)

        // Opportunistically pre-resolve the next track in queue when current track starts playing
        if (activelyPlaying && player.hasNextMediaItem()) {
            val nextIndex = player.nextMediaItemIndex
            if (nextIndex >= 0 && nextIndex < player.mediaItemCount) {
                val nextMediaId = player.getMediaItemAt(nextIndex).mediaId
                val nextTrack = trackLookup[nextMediaId]
                if (nextTrack != null) {
                    streamResolver?.prefetchTrackAsync(nextTrack)
                } else {
                    streamResolver?.prefetchAsync(nextMediaId)
                }
            }
        }

        _uiState.update { prev ->
            prev.copy(
                currentTrack = if (isResolvingTrack) prev.currentTrack else (resolvedTrack ?: prev.currentTrack),
                isPlaying = uiIsPlaying,
                isBuffering = uiIsBuffering,
                positionMs = if (isResolvingTrack) 0L else position,
                durationMs = if (isResolvingTrack) 0L else duration,
                hasNext = player.hasNextMediaItem(),
                hasPrevious = player.hasPreviousMediaItem()
            )
        }

        if (activelyPlaying) {
            startProgressTicker()
        } else {
            stopProgressTicker()
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val mediaController = controller
                if (mediaController != null && mediaController.isPlaying) {
                    val duration = mediaController.duration.takeIf { it > 0 } ?: 0L
                    val position = resolveEffectivePosition(mediaController.currentPosition)
                    _uiState.update {
                        it.copy(
                            positionMs = position,
                            durationMs = duration
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun Track.toMediaItem(playbackVideoId: String = videoId): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)

        artworkLoader.getEffectiveArtworkUri(videoId, thumbnailUrl)?.let { uri ->
            metadataBuilder.setArtworkUri(uri)
        }

        return MediaItem.Builder()
            .setMediaId(playbackVideoId)
            .setUri(DownloadUtil.buildTrackUri(playbackVideoId))
            .setCustomCacheKey(playbackVideoId)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun MediaItem.toFallbackTrack(): Track {
        return Track(
            videoId = mediaId,
            title = mediaMetadata.title?.toString() ?: "Unknown Title",
            artist = mediaMetadata.artist?.toString() ?: "Unknown Artist",
            album = mediaMetadata.albumTitle?.toString(),
            thumbnailUrl = mediaMetadata.artworkUri?.toString()
        )
    }
}
