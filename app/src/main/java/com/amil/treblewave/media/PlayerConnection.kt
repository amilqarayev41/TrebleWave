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
import com.google.common.util.concurrent.ListenableFuture
import com.amil.treblewave.domain.model.Track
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
    private val onTrackPlayed: (suspend (Track) -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val trackLookup = mutableMapOf<String, Track>()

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
        val mediaItems = activeQueue.map { it.toMediaItem() }

        val mediaController = controller
        if (mediaController == null) {
            connect()
            return
        }

        _uiState.update {
            it.copy(
                currentTrack = track,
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
        if (mediaController.isPlaying) {
            mediaController.pause()
        } else {
            _uiState.update { it.copy(errorMessage = null) }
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
            _uiState.update { it.copy(errorMessage = null) }
            mediaController.seekToNextMediaItem()
            if (mediaController.playbackState == Player.STATE_IDLE) {
                mediaController.prepare()
            }
            mediaController.play()
        }
    }

    fun skipToPrevious() {
        val mediaController = controller ?: return
        _uiState.update { it.copy(errorMessage = null) }
        if (mediaController.currentPosition > 3_000L || !mediaController.hasPreviousMediaItem()) {
            mediaController.seekTo(0L)
        } else {
            mediaController.seekToPreviousMediaItem()
        }
        if (mediaController.playbackState == Player.STATE_IDLE) {
            mediaController.prepare()
        }
        mediaController.play()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun syncPlayerState(player: Player) {
        val currentItem = player.currentMediaItem
        val currentTrack = currentItem?.let { item ->
            trackLookup[item.mediaId] ?: item.toFallbackTrack()
        }
        val isPlaying = player.isPlaying
        val isBuffering = player.playbackState == Player.STATE_BUFFERING
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0L)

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

        if (isPlaying) {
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
                    _uiState.update {
                        it.copy(
                            positionMs = mediaController.currentPosition.coerceAtLeast(0L),
                            durationMs = duration
                        )
                    }
                }
                delay(500L)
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
