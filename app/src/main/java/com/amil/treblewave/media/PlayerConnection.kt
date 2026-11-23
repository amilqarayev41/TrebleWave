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

    private val trackLookup = mutableMapOf<String, Track>()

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

        val startIndex = activeQueue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)

        // Pre-warm stream resolution immediately for the selected track and the next track in queue
        streamResolver?.prefetchAsync(track.videoId)
        activeQueue.getOrNull(startIndex + 1)?.let { nextTrack ->
            streamResolver?.prefetchAsync(nextTrack.videoId)
        }

        val mediaItems = activeQueue.map { it.toMediaItem() }

        val mediaController = controller
        if (mediaController == null) {
            connect()
            return
        }

        lastSeekAtMs = 0L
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

        mediaController.setMediaItems(mediaItems, startIndex, 0L)
        mediaController.prepare()
        mediaController.play()
    }

    fun togglePlayPause() {
        val mediaController = controller ?: return
        val isActivelyPlayingOrStarting = mediaController.isPlaying ||
            (mediaController.playWhenReady &&
                mediaController.playbackState != Player.STATE_IDLE &&
                mediaController.playbackState != Player.STATE_ENDED)

        if (isActivelyPlayingOrStarting) {
            mediaController.pause()
        } else {
            _uiState.update { it.copy(errorMessage = null, isPlaying = true) }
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
            lastSeekAtMs = 0L
            _uiState.update { it.copy(errorMessage = null, positionMs = 0L, isPlaying = true) }
            mediaController.seekToNextMediaItem()
            if (mediaController.playbackState == Player.STATE_IDLE) {
                mediaController.prepare()
            }
            mediaController.play()
        }
    }

    fun skipToPrevious() {
        val mediaController = controller ?: return
        lastSeekAtMs = 0L
        _uiState.update { it.copy(errorMessage = null, isPlaying = true) }
        if (mediaController.currentPosition > 3_000L || !mediaController.hasPreviousMediaItem()) {
            mediaController.seekTo(0L)
            _uiState.update { it.copy(positionMs = 0L) }
        } else {
            mediaController.seekToPreviousMediaItem()
            _uiState.update { it.copy(positionMs = 0L) }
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
        val currentTrack = currentItem?.let { item ->
            trackLookup[item.mediaId] ?: item.toFallbackTrack()
        }
        val playbackState = player.playbackState
        val isPlaying = player.isPlaying ||
            (player.playWhenReady &&
                (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING))
        val isBuffering = playbackState == Player.STATE_BUFFERING && !player.isPlaying
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        val position = resolveEffectivePosition(player.currentPosition)

        // Opportunistically pre-resolve the next track in queue when current track starts playing
        if (isPlaying && player.hasNextMediaItem()) {
            val nextIndex = player.nextMediaItemIndex
            if (nextIndex >= 0 && nextIndex < player.mediaItemCount) {
                val nextMediaId = player.getMediaItemAt(nextIndex).mediaId
                streamResolver?.prefetchAsync(nextMediaId)
            }
        }

        _uiState.update { prev ->
            prev.copy(
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                positionMs = position,
                durationMs = duration,
                hasNext = player.hasNextMediaItem(),
                hasPrevious = player.hasPreviousMediaItem()
            )
        }

        if (player.isPlaying) {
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

    private fun Track.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)

        artworkLoader.getEffectiveArtworkUri(videoId, highResThumbnailUrl)?.let { uri ->
            metadataBuilder.setArtworkUri(uri)
        }

        return MediaItem.Builder()
            .setMediaId(videoId)
            .setUri(DownloadUtil.buildTrackUri(videoId))
            .setCustomCacheKey(videoId)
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
