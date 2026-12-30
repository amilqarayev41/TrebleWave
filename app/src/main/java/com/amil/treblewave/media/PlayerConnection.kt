package com.amil.treblewave.media

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.PlayNextOrder
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.domain.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val queueItemIds: List<Long> = emptyList(),
    val currentQueueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val autoplayEnabled: Boolean = true,
    val isFetchingRadio: Boolean = false,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val sleepTimerSmoothFade: Boolean = true,
    val loopStartMs: Long? = null,
    val loopEndMs: Long? = null,
    val errorMessage: String? = null
)

class PlayerConnection(
    context: Context,
    private val artworkLoader: ArtworkLoader,
    private val streamResolver: StreamResolver? = null,
    private val appPreferences: AppPreferences? = null,
    private val onTrackPlayed: (suspend (Track) -> Unit)? = null,
    private val onFetchRadioTracks: (suspend (Track, Set<String>) -> List<Track>)? = null
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var activeCommandJob: Job? = null
    private var radioAppendJob: Job? = null

    fun updateAbLoopState(startMs: Long?, endMs: Long?) {
        _uiState.update {
            if (it.loopStartMs == startMs && it.loopEndMs == endMs) it
            else it.copy(loopStartMs = startMs, loopEndMs = endMs)
        }
    }

    fun updateSleepTimerState(
        remainingMs: Long?,
        endOfTrack: Boolean,
        smoothFade: Boolean = _uiState.value.sleepTimerSmoothFade
    ) {
        _uiState.update {
            if (it.sleepTimerRemainingMs == remainingMs &&
                it.sleepTimerEndOfTrack == endOfTrack &&
                it.sleepTimerSmoothFade == smoothFade
            ) {
                it
            } else {
                it.copy(
                    sleepTimerRemainingMs = remainingMs,
                    sleepTimerEndOfTrack = endOfTrack,
                    sleepTimerSmoothFade = smoothFade
                )
            }
        }
    }

    private val playbackGeneration = AtomicLong(0L)
    private val queueMutationGeneration = AtomicLong(0L)
    private val nextQueueItemId = AtomicLong(1L)

    @Volatile
    private var isMutatingQueue: Boolean = false

    private val trackLookup = mutableMapOf<String, Track>()
    private val trackToPlaybackId = mutableMapOf<String, String>()
    private val activeQueue = mutableListOf<Track>()
    private val activeQueueIds = mutableListOf<Long>()
    private val originalUnshuffledQueue = mutableListOf<Track>()
    private val originalUnshuffledQueueIds = mutableListOf<Long>()
    private val autoplayQueueItemIds = mutableSetOf<Long>()
    private var currentQueueIndex: Int = -1
    private var playNextInsertCount: Int = 0

    @Volatile
    private var isResolvingTrack: Boolean = false

    @Volatile
    private var expectedMediaId: String? = null

    @Volatile
    private var isInitialTrackStart: Boolean = false

    @Volatile
    private var lastSeekAtMs: Long = 0L

    @Volatile
    private var lastSeekTargetMs: Long = 0L

    @Volatile
    private var knownLikedIds: Set<String> = emptySet()

    @Volatile
    private var isRestoredDormantSession: Boolean = false

    @Volatile
    private var pendingRestorePositionMs: Long = 0L

    @Volatile
    private var lastSessionSaveElapsedMs: Long = 0L

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            shuffleEnabled = appPreferences?.rememberedShuffleEnabled?.value == true,
            repeatMode = appPreferences?.rememberedRepeatMode?.value ?: Player.REPEAT_MODE_OFF,
            autoplayEnabled = appPreferences?.rememberedAutoplayEnabled?.value ?: true
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /**
     * Distinct active track videoId flow that ONLY emits when the playing track changes,
     * avoiding 350ms position-tick recompositions on Home, Search, and Library screens.
     */
    val currentPlayingVideoId: StateFlow<String?> = _uiState
        .map { it.currentTrack?.videoId }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    private val _preferredAudioDeviceId = MutableStateFlow<Int?>(null)
    val preferredAudioDeviceId: StateFlow<Int?> = _preferredAudioDeviceId.asStateFlow()

    fun updateAudioSessionId(sessionId: Int) {
        if (sessionId > 0) {
            _audioSessionId.value = sessionId
        }
    }

    fun onPreferredAudioDeviceUpdated(deviceId: Int?) {
        _preferredAudioDeviceId.value = deviceId
    }

    /**
     * Routes live ExoPlayer audio output directly to the chosen [android.media.AudioDeviceInfo.getId]
     * (e.g. switching between Phone speaker and Bluetooth earbuds), or `null` for system default.
     */
    fun setPreferredAudioDevice(deviceId: Int?) {
        _preferredAudioDeviceId.value = deviceId
        val mediaController = controller ?: return
        val args = Bundle().apply {
            putInt(PlaybackService.EXTRA_AUDIO_DEVICE_ID, deviceId ?: -1)
        }
        runCatching {
            mediaController.sendCustomCommand(
                SessionCommand(PlaybackService.ACTION_SET_PREFERRED_AUDIO_DEVICE, Bundle.EMPTY),
                args
            )
        }
    }

    /**
     * Immediately updates the liked state of [videoId] across lookup cache, queue, and active track
     * so Now Playing's heart icon flips instantaneously without waiting for playback transitions.
     */
    fun updateTrackLikedState(videoId: String, isLiked: Boolean) {
        knownLikedIds = if (isLiked) knownLikedIds + videoId else knownLikedIds - videoId
        trackLookup[videoId]?.let { trackLookup[videoId] = it.copy(isLiked = isLiked) }
        for (i in activeQueue.indices) {
            if (activeQueue[i].videoId == videoId) {
                activeQueue[i] = activeQueue[i].copy(isLiked = isLiked)
            }
        }
        for (i in originalUnshuffledQueue.indices) {
            if (originalUnshuffledQueue[i].videoId == videoId) {
                originalUnshuffledQueue[i] = originalUnshuffledQueue[i].copy(isLiked = isLiked)
            }
        }
        _uiState.update { prev ->
            val updatedCurrent = prev.currentTrack?.let { cur ->
                if (cur.videoId == videoId) cur.copy(isLiked = isLiked) else cur
            }
            val updatedQueue = prev.queue.map { t ->
                if (t.videoId == videoId) t.copy(isLiked = isLiked) else t
            }
            prev.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    /**
     * Reconciles all in-memory tracks in [PlayerConnection] with the authoritative Room liked set.
     */
    fun syncLikedTrackIds(likedIds: Set<String>) {
        knownLikedIds = likedIds
        trackLookup.keys.toList().forEach { key ->
            trackLookup[key]?.let { t ->
                val shouldBeLiked = t.videoId in likedIds
                if (t.isLiked != shouldBeLiked) {
                    trackLookup[key] = t.copy(isLiked = shouldBeLiked)
                }
            }
        }
        for (i in activeQueue.indices) {
            val t = activeQueue[i]
            val shouldBeLiked = t.videoId in likedIds
            if (t.isLiked != shouldBeLiked) activeQueue[i] = t.copy(isLiked = shouldBeLiked)
        }
        for (i in originalUnshuffledQueue.indices) {
            val t = originalUnshuffledQueue[i]
            val shouldBeLiked = t.videoId in likedIds
            if (t.isLiked != shouldBeLiked) originalUnshuffledQueue[i] = t.copy(isLiked = shouldBeLiked)
        }
        _uiState.update { prev ->
            val cur = prev.currentTrack
            val updatedCurrent = cur?.let {
                val shouldBeLiked = it.videoId in likedIds
                if (it.isLiked != shouldBeLiked) it.copy(isLiked = shouldBeLiked) else it
            }
            val queueChanged = prev.queue.any { it.isLiked != (it.videoId in likedIds) }
            if (updatedCurrent === cur && !queueChanged) {
                prev
            } else {
                prev.copy(
                    currentTrack = updatedCurrent,
                    queue = if (queueChanged) prev.queue.map { it.copy(isLiked = it.videoId in likedIds) } else prev.queue
                )
            }
        }
    }

    @Volatile
    private var isStreamRecovering: Boolean = false

    fun setStreamRecovering(recovering: Boolean) {
        isStreamRecovering = recovering
        if (recovering) {
            _uiState.update {
                it.copy(
                    errorMessage = null,
                    isBuffering = true
                )
            }
        }
    }

    fun reportUnrecoverableError(detail: String) {
        isStreamRecovering = false
        isResolvingTrack = false
        isInitialTrackStart = false
        _uiState.update {
            it.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = detail
            )
        }
    }

    private fun isRecoverableRemoteStreamError(error: PlaybackException): Boolean {
        val current = _uiState.value.currentTrack
        if (current?.isLocalFile == true) return false
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_REMOTE_ERROR,
            PlaybackException.ERROR_CODE_UNSPECIFIED -> true
            else -> error.errorCode in 2000..3999
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncPlayerState(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = controller ?: return
            syncPlayerState(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            if (isStreamRecovering || isRecoverableRemoteStreamError(error)) {
                // PlaybackService handles up to 2 automatic retries silently; keep UI cleanly buffering
                _uiState.update { it.copy(errorMessage = null, isBuffering = true) }
                return
            }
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
        restoreLastPlaybackSessionIfAvailable()
        connect()
    }

    private fun restoreLastPlaybackSessionIfAvailable() {
        val saved = appPreferences?.loadLastPlaybackSession() ?: return
        val restoredQueue = saved.queue.ifEmpty { listOf(saved.track) }
        val restoredIndex = saved.currentQueueIndex.coerceIn(0, restoredQueue.lastIndex)
        val restoredTrack = restoredQueue[restoredIndex]
        val restoredDurationMs = saved.durationMs.takeIf { it > 0L }
            ?: ((restoredTrack.durationSeconds ?: 0) * 1000L)
        val restoredPosMs = if (restoredDurationMs > 0L) {
            saved.positionMs.coerceIn(0L, restoredDurationMs)
        } else {
            saved.positionMs.coerceAtLeast(0L)
        }
        val restoredIds = restoredQueue.map { nextQueueItemId.getAndIncrement() }
        activeQueue.clear()
        activeQueue.addAll(restoredQueue)
        activeQueueIds.clear()
        activeQueueIds.addAll(restoredIds)
        autoplayQueueItemIds.clear()
        originalUnshuffledQueue.clear()
        originalUnshuffledQueue.addAll(restoredQueue)
        originalUnshuffledQueueIds.clear()
        originalUnshuffledQueueIds.addAll(restoredIds)
        currentQueueIndex = restoredIndex
        restoredQueue.forEach { registerTrackInLookup(it) }
        streamResolver?.registerTracks(restoredQueue)
        isRestoredDormantSession = true
        pendingRestorePositionMs = restoredPosMs

        _uiState.update { prev ->
            prev.copy(
                currentTrack = restoredTrack,
                queue = restoredQueue,
                queueItemIds = restoredIds,
                currentQueueIndex = restoredIndex,
                isPlaying = false,
                isBuffering = false,
                positionMs = restoredPosMs,
                durationMs = restoredDurationMs,
                hasNext = restoredIndex < restoredQueue.lastIndex ||
                    prev.autoplayEnabled ||
                    prev.repeatMode == Player.REPEAT_MODE_ALL,
                hasPrevious = restoredIndex > 0
            )
        }
    }

    private fun persistCurrentPlaybackSession(
        track: Track? = _uiState.value.currentTrack,
        positionMs: Long = _uiState.value.positionMs,
        durationMs: Long = _uiState.value.durationMs,
        force: Boolean = false
    ) {
        val t = track ?: return
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && (now - lastSessionSaveElapsedMs) < 3_000L) return
        lastSessionSaveElapsedMs = now
        val safeDuration = durationMs.takeIf { it > 0L } ?: ((t.durationSeconds ?: 0) * 1000L)
        val safePosition = if (safeDuration > 0L) {
            positionMs.coerceIn(0L, safeDuration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        appPreferences?.saveLastPlaybackSession(
            track = t,
            positionMs = safePosition,
            durationMs = safeDuration,
            queue = activeQueue.toList(),
            currentQueueIndex = currentQueueIndex.coerceAtLeast(0)
        )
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
                        if (mediaController.mediaItemCount == 0 && mediaController.currentMediaItem == null) {
                            mediaController.repeatMode = _uiState.value.repeatMode
                        }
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

    fun playTrack(
        track: Track,
        queue: List<Track> = listOf(track),
        preserveShuffle: Boolean = true
    ) {
        queueMutationGeneration.incrementAndGet()
        radioAppendJob?.cancel()
        radioAppendJob = null
        val rawQueue = if (queue.isEmpty()) listOf(track) else queue
        val rawPairs = rawQueue.map { it to nextQueueItemId.getAndIncrement() }
        originalUnshuffledQueue.clear()
        originalUnshuffledQueueIds.clear()
        rawPairs.forEach { (item, id) ->
            originalUnshuffledQueue.add(item)
            originalUnshuffledQueueIds.add(id)
        }

        if (!preserveShuffle) {
            appPreferences?.setRememberedShuffleEnabled(false)
        }
        val keepShuffle = preserveShuffle && _uiState.value.shuffleEnabled
        val effectivePairs = if (keepShuffle && rawPairs.size > 1) {
            val anchorIdx = rawPairs.indexOfFirst { it.first.videoId == track.videoId }
            val anchor = if (anchorIdx >= 0) rawPairs[anchorIdx] else (track to nextQueueItemId.getAndIncrement())
            val others = rawPairs.filterIndexed { idx, _ -> idx != anchorIdx }.shuffled()
            listOf(anchor) + others
        } else {
            rawPairs
        }

        activeQueue.clear()
        activeQueueIds.clear()
        autoplayQueueItemIds.clear()
        effectivePairs.forEach { (item, id) ->
            activeQueue.add(item)
            activeQueueIds.add(id)
        }
        val startIndex = activeQueue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
        currentQueueIndex = startIndex
        playNextInsertCount = 0

        startPlaybackAtQueueIndex(
            targetIndex = startIndex,
            resetShuffleIfNotPreserved = !preserveShuffle
        )
    }

    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        queueMutationGeneration.incrementAndGet()
        radioAppendJob?.cancel()
        radioAppendJob = null
        val pairs = tracks.map { it to nextQueueItemId.getAndIncrement() }
        originalUnshuffledQueue.clear()
        originalUnshuffledQueueIds.clear()
        pairs.forEach { (item, id) ->
            originalUnshuffledQueue.add(item)
            originalUnshuffledQueueIds.add(id)
        }
        val shuffled = pairs.shuffled()
        activeQueue.clear()
        activeQueueIds.clear()
        autoplayQueueItemIds.clear()
        shuffled.forEach { (item, id) ->
            activeQueue.add(item)
            activeQueueIds.add(id)
        }
        currentQueueIndex = 0
        playNextInsertCount = 0
        appPreferences?.setRememberedShuffleEnabled(true)
        _uiState.update { it.copy(shuffleEnabled = true) }
        startPlaybackAtQueueIndex(targetIndex = 0, resetShuffleIfNotPreserved = false)
    }

    private fun isCurrentlyPlayingOrIntended(): Boolean {
        val mediaController = controller
        return if (isResolvingTrack) {
            _uiState.value.isPlaying
        } else {
            mediaController?.playWhenReady == true || _uiState.value.isPlaying
        }
    }

    private fun startPlaybackAtQueueIndex(
        targetIndex: Int,
        resetShuffleIfNotPreserved: Boolean = false,
        autoPlay: Boolean = true,
        initialPositionMs: Long = 0L
    ) {
        if (targetIndex !in activeQueue.indices) return
        isRestoredDormantSession = false
        pendingRestorePositionMs = 0L
        val likedSnapshot = knownLikedIds
        if (likedSnapshot.isNotEmpty()) {
            for (i in activeQueue.indices) {
                val t = activeQueue[i]
                val isLiked = t.videoId in likedSnapshot
                if (t.isLiked != isLiked) {
                    activeQueue[i] = t.copy(isLiked = isLiked)
                }
            }
        }
        val targetTrack = activeQueue[targetIndex]
        currentQueueIndex = targetIndex

        activeQueue.forEach { registerTrackInLookup(it) }
        streamResolver?.registerTracks(activeQueue)

        val mediaController = controller
        if (mediaController == null) {
            connect()
            return
        }

        // Increment generation and cancel any previous in-flight resolution job so an older fetch
        // can never overwrite a newer Next/Previous skip or track selection.
        val gen = playbackGeneration.incrementAndGet()
        activeCommandJob?.cancel()
        lastSeekAtMs = 0L
        isResolvingTrack = true
        isInitialTrackStart = autoPlay
        expectedMediaId = targetTrack.videoId

        // Pause any previous ExoPlayer stream immediately so old audio never bleeds through
        runCatching { mediaController.pause() }

        val targetDurationMs = (targetTrack.durationSeconds ?: 0) * 1000L
        val safeStartPosMs = if (targetDurationMs > 0L) {
            initialPositionMs.coerceIn(0L, targetDurationMs)
        } else {
            initialPositionMs.coerceAtLeast(0L)
        }

        _uiState.update {
            it.copy(
                currentTrack = targetTrack,
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = targetIndex,
                isPlaying = autoPlay,
                positionMs = safeStartPosMs,
                durationMs = targetDurationMs,
                isBuffering = autoPlay,
                hasNext = targetIndex < activeQueue.lastIndex || it.autoplayEnabled,
                hasPrevious = targetIndex > 0,
                shuffleEnabled = if (resetShuffleIfNotPreserved) false else it.shuffleEnabled,
                errorMessage = null
            )
        }
        persistCurrentPlaybackSession(
            track = targetTrack,
            positionMs = safeStartPosMs,
            durationMs = targetDurationMs,
            force = true
        )

        if (autoPlay && onTrackPlayed != null && !targetTrack.isLocalFile) {
            scope.launch(Dispatchers.IO) {
                runCatching { onTrackPlayed.invoke(targetTrack) }
            }
        }

        // Pre-warm the next track's official ATV ID + audio stream in background
        activeQueue.getOrNull(targetIndex + 1)?.let { nextTrack ->
            if (!nextTrack.isLocalFile) {
                streamResolver?.prefetchTrackAsync(nextTrack)
            }
        }

        activeCommandJob = scope.launch {
            val resolvedStartVideoId = if (
                streamResolver != null &&
                !targetTrack.isLocalFile &&
                !targetTrack.preserveOriginalVideo &&
                streamResolver.shouldAttemptAtvReplacement(targetTrack)
            ) {
                streamResolver.resolveOfficialAudioVideoId(targetTrack)
            } else {
                targetTrack.videoId
            }

            // Abort if a newer skip or track selection occurred while resolving ATV ID
            if (!isActive || playbackGeneration.get() != gen) return@launch

            registerTrackInLookup(targetTrack, resolvedStartVideoId)
            expectedMediaId = resolvedStartVideoId
            if (!targetTrack.isLocalFile) {
                if (targetTrack.preserveOriginalVideo) {
                    streamResolver?.prefetchTrackAsync(targetTrack)
                } else {
                    streamResolver?.prefetchAsync(resolvedStartVideoId)
                }
            }

            val mediaItems = activeQueue.mapIndexed { idx, item ->
                val playbackId = when {
                    item.isLocalFile || item.preserveOriginalVideo -> item.videoId
                    idx == targetIndex -> resolvedStartVideoId
                    else -> {
                        streamResolver?.getCachedAtvVideoId(item.videoId)
                            ?: trackToPlaybackId[item.videoId]
                            ?: item.videoId
                    }
                }
                registerTrackInLookup(item, playbackId)
                item.toMediaItem(playbackVideoId = playbackId)
            }

            if (!isActive || playbackGeneration.get() != gen) return@launch

            isResolvingTrack = false
            mediaController.setMediaItems(mediaItems, targetIndex, safeStartPosMs)
            mediaController.prepare()
            if (autoPlay) {
                mediaController.play()
            } else {
                mediaController.pause()
                _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
            }

            // If we are at the end of the queue and autoplay is enabled, pre-append radio tracks
            if (_uiState.value.autoplayEnabled && targetIndex >= activeQueue.lastIndex) {
                triggerAutoplayRadioAppend(targetTrack)
            }
        }
    }

    fun togglePlayPause() {
        val mediaController = controller ?: return
        // If resuming from a cold-launch restored mini-player session (ExoPlayer has 0 items loaded yet),
        // seamlessly prepare & resume from the remembered playback position!
        if ((isRestoredDormantSession || mediaController.mediaItemCount == 0) &&
            !isResolvingTrack &&
            activeQueue.isNotEmpty()
        ) {
            val resumeIndex = currentQueueIndex.coerceIn(0, activeQueue.lastIndex)
            val resumePos = pendingRestorePositionMs.takeIf { it > 0L } ?: _uiState.value.positionMs
            startPlaybackAtQueueIndex(
                targetIndex = resumeIndex,
                autoPlay = true,
                initialPositionMs = resumePos
            )
            return
        }

        val shouldPause = (isResolvingTrack && _uiState.value.isPlaying) ||
            (mediaController.playWhenReady &&
                mediaController.playbackState != Player.STATE_IDLE &&
                mediaController.playbackState != Player.STATE_ENDED)

        if (shouldPause) {
            playbackGeneration.incrementAndGet()
            activeCommandJob?.cancel()
            isResolvingTrack = false
            isInitialTrackStart = false
            val livePos = mediaController.currentPosition.coerceAtLeast(0L)
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = livePos
                )
            }
            mediaController.pause()
            persistCurrentPlaybackSession(positionMs = livePos, force = true)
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

    private fun downgradeRepeatOneToAll(mediaController: MediaController? = controller) {
        if (_uiState.value.repeatMode == Player.REPEAT_MODE_ONE || mediaController?.repeatMode == Player.REPEAT_MODE_ONE) {
            mediaController?.repeatMode = Player.REPEAT_MODE_ALL
            appPreferences?.setRememberedRepeatMode(Player.REPEAT_MODE_ALL)
            _uiState.update { it.copy(repeatMode = Player.REPEAT_MODE_ALL) }
        }
    }

    fun skipToNext() {
        if (activeQueue.isEmpty()) return
        val keepPlaying = isCurrentlyPlayingOrIntended()
        downgradeRepeatOneToAll()
        val nextIndex = currentQueueIndex + 1
        if (nextIndex in activeQueue.indices) {
            playNextInsertCount = (playNextInsertCount - 1).coerceAtLeast(0)
            startPlaybackAtQueueIndex(targetIndex = nextIndex, autoPlay = keepPlaying)
        } else if (_uiState.value.repeatMode == Player.REPEAT_MODE_ALL && activeQueue.isNotEmpty()) {
            playNextInsertCount = 0
            startPlaybackAtQueueIndex(targetIndex = 0, autoPlay = keepPlaying)
        } else if (_uiState.value.autoplayEnabled) {
            playNextInsertCount = 0
            val seed = activeQueue.lastOrNull() ?: _uiState.value.currentTrack ?: return
            startRadio(seedTrack = seed, jumpToFirstNewRadioTrack = true, autoPlayOnJump = keepPlaying)
        }
    }

    /**
     * Button skip-to-previous behavior:
     * - Transitions REPEAT_MODE_ONE -> REPEAT_MODE_ALL whenever triggered.
     * - If played > 5 seconds (or at start of queue), restarts the current song from 0:00.
     * - If played <= 5 seconds and a previous track exists, goes to the previous track.
     * Always preserves paused state when playback is currently paused.
     */
    fun skipToPrevious() {
        val mediaController = controller ?: return
        val keepPlaying = isCurrentlyPlayingOrIntended()
        downgradeRepeatOneToAll(mediaController)
        val livePos = when {
            isResolvingTrack -> 0L
            isRestoredDormantSession -> _uiState.value.positionMs
            else -> mediaController.currentPosition
        }
        if (livePos > 5_000L || currentQueueIndex <= 0) {
            restartCurrentTrackPreservingPlayState(mediaController, keepPlaying)
        } else {
            playNextInsertCount = 0
            val prevIndex = (currentQueueIndex - 1).coerceAtLeast(0)
            startPlaybackAtQueueIndex(targetIndex = prevIndex, autoPlay = keepPlaying)
        }
    }

    /**
     * Direct horizontal-swipe skip-to-previous behavior (Now Playing & Mini-Player):
     * Always transitions REPEAT_MODE_ONE -> REPEAT_MODE_ALL and goes directly to the previous track
     * regardless of current playback position, preserving paused state if currently paused.
     */
    fun skipToPreviousDirect() {
        val mediaController = controller ?: return
        val keepPlaying = isCurrentlyPlayingOrIntended()
        downgradeRepeatOneToAll(mediaController)
        if (currentQueueIndex > 0) {
            playNextInsertCount = 0
            val prevIndex = (currentQueueIndex - 1).coerceAtLeast(0)
            startPlaybackAtQueueIndex(targetIndex = prevIndex, autoPlay = keepPlaying)
        } else if (_uiState.value.repeatMode == Player.REPEAT_MODE_ALL && activeQueue.size > 1) {
            playNextInsertCount = 0
            startPlaybackAtQueueIndex(targetIndex = activeQueue.lastIndex, autoPlay = keepPlaying)
        } else {
            restartCurrentTrackPreservingPlayState(mediaController, keepPlaying)
        }
    }

    private fun restartCurrentTrackPreservingPlayState(
        mediaController: MediaController,
        keepPlaying: Boolean
    ) {
        lastSeekTargetMs = 0L
        lastSeekAtMs = android.os.SystemClock.elapsedRealtime()
        val needsBuffer = keepPlaying && !isResolvingTrack && mediaController.playbackState != Player.STATE_READY
        _uiState.update {
            it.copy(
                errorMessage = null,
                positionMs = 0L,
                isPlaying = keepPlaying,
                isBuffering = (isResolvingTrack && keepPlaying) || needsBuffer
            )
        }
        if (!isResolvingTrack) {
            mediaController.seekTo(0L)
            if (keepPlaying) {
                if (mediaController.playbackState == Player.STATE_IDLE ||
                    mediaController.playbackState == Player.STATE_ENDED
                ) {
                    mediaController.prepare()
                }
                mediaController.play()
            } else {
                mediaController.pause()
            }
        }
    }

    fun skipToQueueIndex(index: Int) {
        if (index !in activeQueue.indices) return
        if (index == currentQueueIndex && !isResolvingTrack) {
            togglePlayPause()
            return
        }
        playNextInsertCount = 0
        startPlaybackAtQueueIndex(targetIndex = index)
    }

    fun seekTo(positionMs: Long) {
        val dur = _uiState.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        // Ignore duplicate rapid seek emissions to the exact same target within 60ms
        if (lastSeekAtMs > 0L && (nowElapsed - lastSeekAtMs) < 60L && abs(clamped - lastSeekTargetMs) <= 25L) {
            return
        }
        lastSeekTargetMs = clamped
        lastSeekAtMs = nowElapsed
        if (isRestoredDormantSession) {
            pendingRestorePositionMs = clamped
        }
        _uiState.update { it.copy(positionMs = clamped) }
        if (!isRestoredDormantSession) {
            controller?.seekTo(clamped)
        }
        persistCurrentPlaybackSession(positionMs = clamped, force = true)
    }

    fun toggleShuffle() {
        val mediaController = controller
        val currentTrack = _uiState.value.currentTrack ?: activeQueue.getOrNull(currentQueueIndex)
        val enableShuffle = !_uiState.value.shuffleEnabled
        appPreferences?.setRememberedShuffleEnabled(enableShuffle)

        if (activeQueue.size <= 1 || currentTrack == null) {
            _uiState.update { it.copy(shuffleEnabled = enableShuffle) }
            return
        }

        val currentInstanceId = activeQueueIds.getOrNull(currentQueueIndex)
            ?: nextQueueItemId.getAndIncrement()

        if (enableShuffle) {
            playNextInsertCount = 0
            if (originalUnshuffledQueue.isEmpty()) {
                originalUnshuffledQueue.addAll(activeQueue)
                originalUnshuffledQueueIds.clear()
                originalUnshuffledQueueIds.addAll(activeQueueIds)
            }
            val remainingPairs = activeQueue.indices
                .filter { it != currentQueueIndex }
                .map { idx -> activeQueue[idx] to (activeQueueIds.getOrNull(idx) ?: nextQueueItemId.getAndIncrement()) }
                .shuffled()
            activeQueue.clear()
            activeQueueIds.clear()
            activeQueue.add(currentTrack)
            activeQueueIds.add(currentInstanceId)
            remainingPairs.forEach { (item, id) ->
                activeQueue.add(item)
                activeQueueIds.add(id)
            }
            currentQueueIndex = 0
        } else {
            playNextInsertCount = 0
            val restoredPairs = if (originalUnshuffledQueue.isNotEmpty()) {
                val origPairs = originalUnshuffledQueue.mapIndexed { idx, item ->
                    item to (originalUnshuffledQueueIds.getOrNull(idx) ?: nextQueueItemId.getAndIncrement())
                }
                val origIdSet = origPairs.map { it.second }.toSet()
                val extraPairs = activeQueue.mapIndexedNotNull { idx, item ->
                    val id = activeQueueIds.getOrNull(idx) ?: nextQueueItemId.getAndIncrement()
                    if (id !in origIdSet) item to id else null
                }
                origPairs + extraPairs
            } else {
                activeQueue.mapIndexed { idx, item ->
                    item to (activeQueueIds.getOrNull(idx) ?: nextQueueItemId.getAndIncrement())
                }
            }
            activeQueue.clear()
            activeQueueIds.clear()
            restoredPairs.forEach { (item, id) ->
                activeQueue.add(item)
                activeQueueIds.add(id)
            }
            val byId = activeQueueIds.indexOf(currentInstanceId)
            currentQueueIndex = if (byId >= 0) {
                byId
            } else {
                activeQueue.indexOfFirst { it.videoId == currentTrack.videoId }.coerceAtLeast(0)
            }
        }

        // Sync MediaController queue around the currently playing item without interrupting audio
        if (mediaController != null && !isResolvingTrack && mediaController.mediaItemCount > 0) {
            val liveIndex = mediaController.currentMediaItemIndex.coerceAtLeast(0)
            if (liveIndex < mediaController.mediaItemCount) {
                if (liveIndex > 0) {
                    mediaController.removeMediaItems(0, liveIndex)
                }
                if (mediaController.mediaItemCount > 1) {
                    mediaController.removeMediaItems(1, mediaController.mediaItemCount)
                }
                val beforeItems = activeQueue.subList(0, currentQueueIndex).map { item ->
                    val pid = trackToPlaybackId[item.videoId]
                        ?: streamResolver?.getCachedAtvVideoId(item.videoId)
                        ?: item.videoId
                    registerTrackInLookup(item, pid)
                    item.toMediaItem(pid)
                }
                val afterItems = activeQueue.subList(currentQueueIndex + 1, activeQueue.size).map { item ->
                    val pid = trackToPlaybackId[item.videoId]
                        ?: streamResolver?.getCachedAtvVideoId(item.videoId)
                        ?: item.videoId
                    registerTrackInLookup(item, pid)
                    item.toMediaItem(pid)
                }
                if (beforeItems.isNotEmpty()) {
                    mediaController.addMediaItems(0, beforeItems)
                }
                if (afterItems.isNotEmpty()) {
                    mediaController.addMediaItems(mediaController.mediaItemCount, afterItems)
                }
            }
        }

        _uiState.update {
            it.copy(
                shuffleEnabled = enableShuffle,
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = currentQueueIndex < activeQueue.lastIndex || it.autoplayEnabled,
                hasPrevious = currentQueueIndex > 0
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    fun cycleRepeatMode() {
        val nextMode = when (_uiState.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        appPreferences?.setRememberedRepeatMode(nextMode)
        controller?.repeatMode = nextMode
        _uiState.update { it.copy(repeatMode = nextMode) }
    }

    fun toggleAutoplay() {
        val nextAutoplay = !_uiState.value.autoplayEnabled
        appPreferences?.setRememberedAutoplayEnabled(nextAutoplay)
        _uiState.update {
            it.copy(
                autoplayEnabled = nextAutoplay,
                hasNext = currentQueueIndex < activeQueue.lastIndex || nextAutoplay
            )
        }
        if (nextAutoplay && currentQueueIndex >= activeQueue.lastIndex) {
            _uiState.value.currentTrack?.let(::triggerAutoplayRadioAppend)
        }
    }

    fun playNext(track: Track) {
        registerTrackInLookup(track)
        streamResolver?.registerTrack(track)
        streamResolver?.prefetchTrackAsync(track)

        if (activeQueue.isEmpty() || currentQueueIndex < 0) {
            playNextInsertCount = 0
            playTrack(track, listOf(track))
            return
        }

        val maxAfterCurrent = (activeQueue.size - 1 - currentQueueIndex).coerceAtLeast(0)
        playNextInsertCount = playNextInsertCount.coerceIn(0, maxAfterCurrent)

        val playNextOrder = appPreferences?.settings?.value?.playNextOrder ?: PlayNextOrder.IN_ORDER
        val insertIndex = when (playNextOrder) {
            PlayNextOrder.IN_ORDER -> {
                val target = (currentQueueIndex + 1 + playNextInsertCount).coerceIn(0, activeQueue.size)
                playNextInsertCount++
                target
            }
            PlayNextOrder.MOST_RECENT_FIRST -> {
                playNextInsertCount = 0
                (currentQueueIndex + 1).coerceIn(0, activeQueue.size)
            }
        }

        // Always insert a fresh independent duplicate at insertIndex with its own unique queueItemId,
        // keeping any existing occurrence untouched and independent for swipe/remove/reorder.
        val dupId = nextQueueItemId.getAndIncrement()
        activeQueue.add(insertIndex, track)
        activeQueueIds.add(insertIndex.coerceIn(0, activeQueueIds.size), dupId)
        val origInsertIndex = insertIndex.coerceIn(0, originalUnshuffledQueue.size)
        originalUnshuffledQueue.add(origInsertIndex, track)
        originalUnshuffledQueueIds.add(origInsertIndex.coerceIn(0, originalUnshuffledQueueIds.size), dupId)

        val pid = streamResolver?.getCachedAtvVideoId(track.videoId) ?: track.videoId
        registerTrackInLookup(track, pid)
        if (!isRestoredDormantSession && (controller?.mediaItemCount ?: 0) > 0) {
            isMutatingQueue = true
            try {
                val safeControllerIdx = insertIndex.coerceIn(0, controller?.mediaItemCount ?: 0)
                controller?.addMediaItem(safeControllerIdx, track.toMediaItem(pid))
            } finally {
                isMutatingQueue = false
            }
        }

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = true
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    fun addToQueue(track: Track) {
        registerTrackInLookup(track)
        streamResolver?.registerTrack(track)

        if (activeQueue.isEmpty() || currentQueueIndex < 0) {
            playTrack(track, listOf(track))
            return
        }

        // Always append a fresh independent entry at the end of the manual/current queue,
        // right before any auto-appended Autoplay radio tracks (or at the very end if none).
        val firstAutoplayIdx = ((currentQueueIndex + 1) until activeQueue.size)
            .firstOrNull { idx -> activeQueueIds.getOrNull(idx) in autoplayQueueItemIds }
            ?: activeQueue.size
        val minInsertIndex = (currentQueueIndex + 1 + playNextInsertCount)
            .coerceIn(0, activeQueue.size)
        val insertIndex = firstAutoplayIdx.coerceIn(minInsertIndex, activeQueue.size)

        val addedId = nextQueueItemId.getAndIncrement()
        activeQueue.add(insertIndex, track)
        activeQueueIds.add(insertIndex.coerceIn(0, activeQueueIds.size), addedId)

        val origFirstAutoplayIdx = originalUnshuffledQueueIds
            .indexOfFirst { it in autoplayQueueItemIds }
            .takeIf { it >= 0 }
            ?: originalUnshuffledQueue.size
        val origInsertIndex = origFirstAutoplayIdx.coerceIn(0, originalUnshuffledQueue.size)
        originalUnshuffledQueue.add(origInsertIndex, track)
        originalUnshuffledQueueIds.add(origInsertIndex.coerceIn(0, originalUnshuffledQueueIds.size), addedId)

        val pid = streamResolver?.getCachedAtvVideoId(track.videoId) ?: track.videoId
        registerTrackInLookup(track, pid)
        if (!isRestoredDormantSession && (controller?.mediaItemCount ?: 0) > 0) {
            isMutatingQueue = true
            try {
                val safeControllerIdx = insertIndex.coerceIn(0, controller?.mediaItemCount ?: 0)
                controller?.addMediaItem(safeControllerIdx, track.toMediaItem(pid))
            } finally {
                isMutatingQueue = false
            }
        }

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = true
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    fun playNextTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (tracks.size == 1) {
            playNext(tracks.first())
            return
        }
        tracks.forEach { t ->
            registerTrackInLookup(t)
            streamResolver?.registerTrack(t)
        }
        streamResolver?.prefetchTrackAsync(tracks.first())

        if (activeQueue.isEmpty() || currentQueueIndex < 0) {
            playNextInsertCount = 0
            playTrack(tracks.first(), tracks)
            return
        }

        val maxAfterCurrent = (activeQueue.size - 1 - currentQueueIndex).coerceAtLeast(0)
        playNextInsertCount = playNextInsertCount.coerceIn(0, maxAfterCurrent)

        val playNextOrder = appPreferences?.settings?.value?.playNextOrder ?: PlayNextOrder.IN_ORDER
        val insertIndex = when (playNextOrder) {
            PlayNextOrder.IN_ORDER -> {
                val target = (currentQueueIndex + 1 + playNextInsertCount).coerceIn(0, activeQueue.size)
                playNextInsertCount += tracks.size
                target
            }
            PlayNextOrder.MOST_RECENT_FIRST -> {
                playNextInsertCount = tracks.size
                (currentQueueIndex + 1).coerceIn(0, activeQueue.size)
            }
        }

        val newIds = List(tracks.size) { nextQueueItemId.getAndIncrement() }
        activeQueue.addAll(insertIndex, tracks)
        activeQueueIds.addAll(insertIndex.coerceIn(0, activeQueueIds.size), newIds)
        val origInsertIndex = insertIndex.coerceIn(0, originalUnshuffledQueue.size)
        originalUnshuffledQueue.addAll(origInsertIndex, tracks)
        originalUnshuffledQueueIds.addAll(origInsertIndex.coerceIn(0, originalUnshuffledQueueIds.size), newIds)

        val mediaItems = tracks.map { t ->
            val pid = streamResolver?.getCachedAtvVideoId(t.videoId) ?: t.videoId
            registerTrackInLookup(t, pid)
            t.toMediaItem(pid)
        }
        if (!isRestoredDormantSession && (controller?.mediaItemCount ?: 0) > 0) {
            isMutatingQueue = true
            try {
                val safeControllerIdx = insertIndex.coerceIn(0, controller?.mediaItemCount ?: 0)
                controller?.addMediaItems(safeControllerIdx, mediaItems)
            } finally {
                isMutatingQueue = false
            }
        }

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = true
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    fun addTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (tracks.size == 1) {
            addToQueue(tracks.first())
            return
        }
        tracks.forEach { t ->
            registerTrackInLookup(t)
            streamResolver?.registerTrack(t)
        }

        if (activeQueue.isEmpty() || currentQueueIndex < 0) {
            playTrack(tracks.first(), tracks)
            return
        }

        val firstAutoplayIdx = ((currentQueueIndex + 1) until activeQueue.size)
            .firstOrNull { idx -> activeQueueIds.getOrNull(idx) in autoplayQueueItemIds }
            ?: activeQueue.size
        val minInsertIndex = (currentQueueIndex + 1 + playNextInsertCount)
            .coerceIn(0, activeQueue.size)
        val insertIndex = firstAutoplayIdx.coerceIn(minInsertIndex, activeQueue.size)

        val newIds = List(tracks.size) { nextQueueItemId.getAndIncrement() }
        activeQueue.addAll(insertIndex, tracks)
        activeQueueIds.addAll(insertIndex.coerceIn(0, activeQueueIds.size), newIds)

        val origFirstAutoplayIdx = originalUnshuffledQueueIds
            .indexOfFirst { it in autoplayQueueItemIds }
            .takeIf { it >= 0 }
            ?: originalUnshuffledQueue.size
        val origInsertIndex = origFirstAutoplayIdx.coerceIn(0, originalUnshuffledQueue.size)
        originalUnshuffledQueue.addAll(origInsertIndex, tracks)
        originalUnshuffledQueueIds.addAll(origInsertIndex.coerceIn(0, originalUnshuffledQueueIds.size), newIds)

        val mediaItems = tracks.map { t ->
            val pid = streamResolver?.getCachedAtvVideoId(t.videoId) ?: t.videoId
            registerTrackInLookup(t, pid)
            t.toMediaItem(pid)
        }
        if (!isRestoredDormantSession && (controller?.mediaItemCount ?: 0) > 0) {
            isMutatingQueue = true
            try {
                val safeControllerIdx = insertIndex.coerceIn(0, controller?.mediaItemCount ?: 0)
                controller?.addMediaItems(safeControllerIdx, mediaItems)
            } finally {
                isMutatingQueue = false
            }
        }

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = true
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in activeQueue.indices || toIndex !in activeQueue.indices) return
        if (fromIndex == toIndex) return

        val oldCurrent = currentQueueIndex
        val oldBlockStart = oldCurrent + 1
        val oldBlockEnd = oldCurrent + playNextInsertCount
        val wasInPriorityBlock = playNextInsertCount > 0 && fromIndex in oldBlockStart..oldBlockEnd

        val item = activeQueue.removeAt(fromIndex)
        activeQueue.add(toIndex, item)
        if (fromIndex in activeQueueIds.indices) {
            val movedId = activeQueueIds.removeAt(fromIndex)
            activeQueueIds.add(toIndex.coerceIn(0, activeQueueIds.size), movedId)
            autoplayQueueItemIds.remove(movedId)
        }
        if (!_uiState.value.shuffleEnabled &&
            fromIndex in originalUnshuffledQueue.indices &&
            toIndex in originalUnshuffledQueue.indices
        ) {
            val orig = originalUnshuffledQueue.removeAt(fromIndex)
            originalUnshuffledQueue.add(toIndex, orig)
            if (fromIndex in originalUnshuffledQueueIds.indices) {
                val origId = originalUnshuffledQueueIds.removeAt(fromIndex)
                originalUnshuffledQueueIds.add(toIndex.coerceIn(0, originalUnshuffledQueueIds.size), origId)
            }
        }

        currentQueueIndex = when (currentQueueIndex) {
            fromIndex -> toIndex
            in (fromIndex + 1)..toIndex -> currentQueueIndex - 1
            in toIndex until fromIndex -> currentQueueIndex + 1
            else -> currentQueueIndex
        }

        if (fromIndex == oldCurrent) {
            playNextInsertCount = 0
        } else if (playNextInsertCount > 0) {
            val newBlockStart = currentQueueIndex + 1
            if (wasInPriorityBlock) {
                val blockSizeAfterRemove = (playNextInsertCount - 1).coerceAtLeast(0)
                val newBlockEndInclusive = currentQueueIndex + blockSizeAfterRemove + 1
                if (toIndex !in newBlockStart..newBlockEndInclusive) {
                    playNextInsertCount = blockSizeAfterRemove
                }
            } else if (toIndex in newBlockStart..(currentQueueIndex + playNextInsertCount)) {
                playNextInsertCount++
            }
            val maxAfterCurrent = (activeQueue.size - 1 - currentQueueIndex).coerceAtLeast(0)
            playNextInsertCount = playNextInsertCount.coerceIn(0, maxAfterCurrent)
        }

        if (!isRestoredDormantSession) {
            val count = controller?.mediaItemCount ?: 0
            if (fromIndex in 0 until count && toIndex in 0 until count) {
                isMutatingQueue = true
                try {
                    controller?.moveMediaItem(fromIndex, toIndex)
                } finally {
                    isMutatingQueue = false
                }
            }
        }

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = currentQueueIndex < activeQueue.lastIndex || it.autoplayEnabled,
                hasPrevious = currentQueueIndex > 0
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    fun removeQueueItem(index: Int) {
        if (index !in activeQueue.indices) return
        if (activeQueue.size <= 1) {
            stopAndClear()
            return
        }

        val removingCurrent = index == currentQueueIndex
        val removingFromPriorityBlock = playNextInsertCount > 0 &&
            index in (currentQueueIndex + 1)..(currentQueueIndex + playNextInsertCount)
        val removed = activeQueue.removeAt(index)
        val removedId = if (index in activeQueueIds.indices) activeQueueIds.removeAt(index) else null
        if (removedId != null) {
            autoplayQueueItemIds.remove(removedId)
        }
        val origIdIdx = if (removedId != null) originalUnshuffledQueueIds.indexOf(removedId) else -1
        if (origIdIdx in originalUnshuffledQueue.indices) {
            originalUnshuffledQueue.removeAt(origIdIdx)
            originalUnshuffledQueueIds.removeAt(origIdIdx)
        } else if (!_uiState.value.shuffleEnabled &&
            index in originalUnshuffledQueue.indices &&
            originalUnshuffledQueue[index].videoId == removed.videoId
        ) {
            originalUnshuffledQueue.removeAt(index)
            if (index in originalUnshuffledQueueIds.indices) {
                originalUnshuffledQueueIds.removeAt(index)
            }
        } else {
            val origIdx = originalUnshuffledQueue.indexOfFirst { it.videoId == removed.videoId }
            if (origIdx >= 0) {
                originalUnshuffledQueue.removeAt(origIdx)
                if (origIdx in originalUnshuffledQueueIds.indices) {
                    originalUnshuffledQueueIds.removeAt(origIdx)
                }
            }
        }

        if (removingFromPriorityBlock || removingCurrent) {
            playNextInsertCount = (playNextInsertCount - 1).coerceAtLeast(0)
        }

        if (index < currentQueueIndex) {
            currentQueueIndex = (currentQueueIndex - 1).coerceAtLeast(0)
        } else if (removingCurrent) {
            currentQueueIndex = currentQueueIndex.coerceAtMost(activeQueue.lastIndex)
        }
        val maxAfterCurrent = (activeQueue.size - 1 - currentQueueIndex).coerceAtLeast(0)
        playNextInsertCount = playNextInsertCount.coerceIn(0, maxAfterCurrent)

        if (removingCurrent) {
            startPlaybackAtQueueIndex(targetIndex = currentQueueIndex)
        } else {
            if (!isRestoredDormantSession && index in 0 until (controller?.mediaItemCount ?: 0)) {
                isMutatingQueue = true
                try {
                    controller?.removeMediaItem(index)
                } finally {
                    isMutatingQueue = false
                }
            }
            _uiState.update {
                it.copy(
                    queue = activeQueue.toList(),
                    queueItemIds = activeQueueIds.toList(),
                    currentQueueIndex = currentQueueIndex,
                    hasNext = currentQueueIndex < activeQueue.lastIndex || it.autoplayEnabled,
                    hasPrevious = currentQueueIndex > 0
                )
            }
            persistCurrentPlaybackSession(force = true)
        }
    }

    fun clearQueue() {
        val currentTrack = activeQueue.getOrNull(currentQueueIndex) ?: _uiState.value.currentTrack
        if (currentTrack == null) {
            stopAndClear()
            return
        }
        val gen = queueMutationGeneration.incrementAndGet()
        radioAppendJob?.cancel()
        radioAppendJob = null

        val keepId = activeQueueIds.getOrNull(currentQueueIndex) ?: nextQueueItemId.getAndIncrement()
        activeQueue.clear()
        activeQueue.add(currentTrack)
        activeQueueIds.clear()
        activeQueueIds.add(keepId)
        autoplayQueueItemIds.clear()
        originalUnshuffledQueue.clear()
        originalUnshuffledQueue.add(currentTrack)
        originalUnshuffledQueueIds.clear()
        originalUnshuffledQueueIds.add(keepId)
        currentQueueIndex = 0
        playNextInsertCount = 0

        val mediaController = controller
        if (mediaController != null && !isResolvingTrack && mediaController.mediaItemCount > 1) {
            isMutatingQueue = true
            try {
                val liveIndex = mediaController.currentMediaItemIndex.coerceAtLeast(0)
                if (liveIndex > 0) {
                    mediaController.removeMediaItems(0, liveIndex)
                }
                if (mediaController.mediaItemCount > 1) {
                    mediaController.removeMediaItems(1, mediaController.mediaItemCount)
                }
            } finally {
                isMutatingQueue = false
            }
        }

        val shouldRefillAutoplay = _uiState.value.autoplayEnabled &&
            !currentTrack.isLocalFile &&
            onFetchRadioTracks != null

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = 0,
                hasNext = it.autoplayEnabled,
                hasPrevious = false,
                isFetchingRadio = shouldRefillAutoplay
            )
        }
        persistCurrentPlaybackSession(force = true)

        if (shouldRefillAutoplay) {
            triggerAutoplayRadioAppend(currentTrack, expectedGeneration = gen)
        }
    }

    fun stopAndClear() {
        playbackGeneration.incrementAndGet()
        queueMutationGeneration.incrementAndGet()
        activeCommandJob?.cancel()
        radioAppendJob?.cancel()
        radioAppendJob = null
        cancelSleepTimer()
        clearAbLoop()
        stopProgressTicker()
        isResolvingTrack = false
        isInitialTrackStart = false
        expectedMediaId = null
        activeQueue.clear()
        activeQueueIds.clear()
        autoplayQueueItemIds.clear()
        originalUnshuffledQueue.clear()
        originalUnshuffledQueueIds.clear()
        currentQueueIndex = -1
        playNextInsertCount = 0
        appPreferences?.clearLastPlaybackSession()

        runCatching {
            controller?.pause()
            controller?.stop()
            controller?.clearMediaItems()
        }

        _uiState.update {
            PlayerUiState(
                autoplayEnabled = it.autoplayEnabled,
                repeatMode = it.repeatMode
            )
        }
    }

    fun startRadio(
        seedTrack: Track,
        jumpToFirstNewRadioTrack: Boolean = false,
        autoPlayOnJump: Boolean = true
    ) {
        if (seedTrack.isLocalFile) {
            if (!jumpToFirstNewRadioTrack) {
                playTrack(seedTrack, listOf(seedTrack))
            }
            return
        }
        if (!jumpToFirstNewRadioTrack) {
            playTrack(seedTrack, listOf(seedTrack))
        }
        val fetchRadio = onFetchRadioTracks ?: return
        val expectedGen = queueMutationGeneration.get()
        radioAppendJob?.cancel()
        radioAppendJob = scope.launch {
            _uiState.update { it.copy(isFetchingRadio = true) }
            val existingIds = activeQueue.map { it.videoId }.toSet() + seedTrack.videoId
            val radioTracks = runCatching {
                fetchRadio(seedTrack, existingIds)
            }.getOrDefault(emptyList())

            if (queueMutationGeneration.get() != expectedGen) return@launch
            if (radioTracks.isEmpty()) {
                _uiState.update { it.copy(isFetchingRadio = false) }
                return@launch
            }

            val firstNewIndex = activeQueue.size
            appendTracksToQueueInternal(radioTracks, clearFetchingRadio = true)
            if (jumpToFirstNewRadioTrack && firstNewIndex in activeQueue.indices) {
                startPlaybackAtQueueIndex(targetIndex = firstNewIndex, autoPlay = autoPlayOnJump)
            }
        }
    }

    private fun triggerAutoplayRadioAppend(
        seedTrack: Track,
        expectedGeneration: Long = queueMutationGeneration.get()
    ) {
        if (seedTrack.isLocalFile) return
        val fetchRadio = onFetchRadioTracks ?: return
        if (radioAppendJob?.isActive == true) return
        radioAppendJob = scope.launch {
            _uiState.update { it.copy(isFetchingRadio = true) }
            val existingIds = activeQueue.map { it.videoId }.toSet() + seedTrack.videoId
            val radioTracks = runCatching {
                fetchRadio(seedTrack, existingIds)
            }.getOrDefault(emptyList())

            if (queueMutationGeneration.get() != expectedGeneration) return@launch
            if (radioTracks.isNotEmpty()) {
                appendTracksToQueueInternal(radioTracks, clearFetchingRadio = true, isAutoplay = true)
            } else {
                _uiState.update { it.copy(isFetchingRadio = false) }
            }
        }
    }

    private fun appendTracksToQueueInternal(
        newTracks: List<Track>,
        clearFetchingRadio: Boolean = false,
        isAutoplay: Boolean = false
    ) {
        val existingIds = activeQueue.map { it.videoId }.toSet()
        val uniqueNew = newTracks.filter { it.videoId !in existingIds }
        if (uniqueNew.isEmpty()) {
            if (clearFetchingRadio) {
                _uiState.update { it.copy(isFetchingRadio = false) }
            }
            return
        }

        streamResolver?.registerTracks(uniqueNew)
        val newIds = uniqueNew.map { nextQueueItemId.getAndIncrement() }
        if (isAutoplay) {
            autoplayQueueItemIds.addAll(newIds)
        }
        activeQueue.addAll(uniqueNew)
        activeQueueIds.addAll(newIds)
        originalUnshuffledQueue.addAll(uniqueNew)
        originalUnshuffledQueueIds.addAll(newIds)

        val mediaItems = uniqueNew.map { track ->
            val pid = streamResolver?.getCachedAtvVideoId(track.videoId) ?: track.videoId
            registerTrackInLookup(track, pid)
            track.toMediaItem(pid)
        }
        isMutatingQueue = true
        try {
            controller?.addMediaItems(mediaItems)
        } finally {
            isMutatingQueue = false
        }
        uniqueNew.firstOrNull()?.let { firstRadio ->
            streamResolver?.prefetchTrackAsync(firstRadio)
        }

        _uiState.update {
            it.copy(
                queue = activeQueue.toList(),
                queueItemIds = activeQueueIds.toList(),
                currentQueueIndex = currentQueueIndex,
                hasNext = currentQueueIndex < activeQueue.lastIndex || it.autoplayEnabled,
                hasPrevious = currentQueueIndex > 0,
                isFetchingRadio = if (clearFetchingRadio) false else it.isFetchingRadio
            )
        }
        persistCurrentPlaybackSession(force = true)
    }

    // --- Background-Safe Sleep Timer Controls (executed in PlaybackService) ---

    fun setSleepTimerMinutes(minutes: Int) {
        setSleepTimerDurationMs(minutes.coerceAtLeast(1) * 60_000L)
    }

    fun setSleepTimerDurationMs(durationMs: Long) {
        val safeMs = durationMs.coerceAtLeast(1_000L)
        val smoothFade = appPreferences?.settings?.value?.sleepTimerSmoothFade
            ?: _uiState.value.sleepTimerSmoothFade
        _uiState.update {
            it.copy(
                sleepTimerRemainingMs = safeMs,
                sleepTimerEndOfTrack = false,
                sleepTimerSmoothFade = smoothFade
            )
        }
        val c = controller ?: return
        val args = android.os.Bundle().apply {
            putLong(PlaybackService.EXTRA_SLEEP_DURATION_MS, safeMs)
            putBoolean(PlaybackService.EXTRA_SLEEP_SMOOTH_FADE, smoothFade)
        }
        runCatching {
            c.sendCustomCommand(
                androidx.media3.session.SessionCommand(PlaybackService.ACTION_SLEEP_TIMER_SET_MS, android.os.Bundle.EMPTY),
                args
            )
        }
    }

    fun setSleepTimerEndOfTrack() {
        val smoothFade = appPreferences?.settings?.value?.sleepTimerSmoothFade
            ?: _uiState.value.sleepTimerSmoothFade
        _uiState.update {
            it.copy(
                sleepTimerRemainingMs = null,
                sleepTimerEndOfTrack = true,
                sleepTimerSmoothFade = smoothFade
            )
        }
        val c = controller ?: return
        val args = android.os.Bundle().apply {
            putBoolean(PlaybackService.EXTRA_SLEEP_SMOOTH_FADE, smoothFade)
        }
        runCatching {
            c.sendCustomCommand(
                androidx.media3.session.SessionCommand(PlaybackService.ACTION_SLEEP_TIMER_END_OF_TRACK, android.os.Bundle.EMPTY),
                args
            )
        }
    }

    fun setSleepTimerSmoothFade(enabled: Boolean) {
        appPreferences?.setSleepTimerSmoothFade(enabled)
        _uiState.update { it.copy(sleepTimerSmoothFade = enabled) }
        val c = controller ?: return
        val args = android.os.Bundle().apply {
            putBoolean(PlaybackService.EXTRA_SLEEP_SMOOTH_FADE, enabled)
        }
        runCatching {
            c.sendCustomCommand(
                androidx.media3.session.SessionCommand(PlaybackService.ACTION_SLEEP_TIMER_SET_FADE, android.os.Bundle.EMPTY),
                args
            )
        }
    }

    fun cancelSleepTimer() {
        _uiState.update {
            it.copy(
                sleepTimerRemainingMs = null,
                sleepTimerEndOfTrack = false
            )
        }
        val c = controller ?: return
        runCatching {
            c.sendCustomCommand(
                androidx.media3.session.SessionCommand(PlaybackService.ACTION_SLEEP_TIMER_CANCEL, android.os.Bundle.EMPTY),
                android.os.Bundle.EMPTY
            )
        }
    }

    // --- Background-Safe A–B Loop (Section Repeat) Controls ---

    fun stepAbLoop() {
        val c = controller ?: return
        runCatching {
            c.sendCustomCommand(
                androidx.media3.session.SessionCommand(PlaybackService.ACTION_AB_LOOP_STEP, android.os.Bundle.EMPTY),
                android.os.Bundle.EMPTY
            )
        }
    }

    fun clearAbLoop() {
        _uiState.update {
            if (it.loopStartMs == null && it.loopEndMs == null) it
            else it.copy(loopStartMs = null, loopEndMs = null)
        }
        val c = controller ?: return
        runCatching {
            c.sendCustomCommand(
                androidx.media3.session.SessionCommand(PlaybackService.ACTION_AB_LOOP_CLEAR, android.os.Bundle.EMPTY),
                android.os.Bundle.EMPTY
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun registerTrackInLookup(track: Track, playbackId: String = track.videoId) {
        trackLookup[track.videoId] = track
        trackLookup[playbackId] = track
        trackToPlaybackId[track.videoId] = playbackId
    }

    private fun resolveEffectivePosition(reportedPositionMs: Long, isBufferingNow: Boolean = false): Long {
        val clamped = reportedPositionMs.coerceAtLeast(0L)
        val seekAt = lastSeekAtMs
        if (seekAt <= 0L) return clamped
        val elapsedSinceSeek = android.os.SystemClock.elapsedRealtime() - seekAt
        val diff = abs(clamped - lastSeekTargetMs)
        // Once ExoPlayer arrives near the seek target and is not mid-rebuffer, release seek lock immediately
        if (!isBufferingNow && diff <= 450L) {
            lastSeekAtMs = 0L
            return clamped
        }
        return if (elapsedSinceSeek in 0L..900L) {
            lastSeekTargetMs
        } else {
            lastSeekAtMs = 0L
            clamped
        }
    }

    private fun syncPlayerState(player: Player) {
        if (isResolvingTrack || isMutatingQueue) return

        // Preserve restored dormant mini-player track & position on cold start until user resumes or plays something new
        if (isRestoredDormantSession && player.mediaItemCount == 0 && player.currentMediaItem == null) {
            return
        }
        if (player.mediaItemCount > 0 || player.currentMediaItem != null) {
            isRestoredDormantSession = false
        }

        val currentItem = player.currentMediaItem
        val resolvedTrack = currentItem?.let { item ->
            trackLookup[item.mediaId] ?: item.toFallbackTrack()
        }

        // Sync currentQueueIndex when ExoPlayer advances automatically to the next track.
        // Prefer player.currentMediaItemIndex so duplicate queue entries (from Play Next) resolve
        // to the exact active slot instead of snapping back to the first matching videoId.
        if (resolvedTrack != null && activeQueue.isNotEmpty()) {
            val playerIdx = player.currentMediaItemIndex
            val idxInQueue = if (playerIdx in activeQueue.indices &&
                (activeQueue[playerIdx].videoId == resolvedTrack.videoId ||
                    trackToPlaybackId[activeQueue[playerIdx].videoId] == currentItem?.mediaId)
            ) {
                playerIdx
            } else {
                activeQueue.indexOfFirst { it.videoId == resolvedTrack.videoId }
            }
            if (idxInQueue >= 0 && idxInQueue != currentQueueIndex) {
                playNextInsertCount = if (idxInQueue == currentQueueIndex + 1) {
                    (playNextInsertCount - 1).coerceAtLeast(0)
                } else {
                    0
                }
                currentQueueIndex = idxInQueue
                if (onTrackPlayed != null && !resolvedTrack.isLocalFile) {
                    scope.launch(Dispatchers.IO) {
                        runCatching { onTrackPlayed.invoke(resolvedTrack) }
                    }
                }
            }
        }

        val playWhenReady = player.playWhenReady
        val playbackState = player.playbackState
        val activelyPlaying = player.isPlaying

        // Trigger autoplay radio append when reaching the end of the queue (YouTube tracks only)
        if (_uiState.value.autoplayEnabled &&
            activeQueue.isNotEmpty() &&
            currentQueueIndex >= activeQueue.lastIndex
        ) {
            val seed = resolvedTrack ?: activeQueue.lastOrNull()
            if (seed != null && !seed.isLocalFile) {
                if (playbackState == Player.STATE_ENDED &&
                    player.repeatMode == Player.REPEAT_MODE_OFF &&
                    radioAppendJob?.isActive != true
                ) {
                    startRadio(seedTrack = seed, jumpToFirstNewRadioTrack = true)
                } else {
                    triggerAutoplayRadioAppend(seed)
                }
            }
        }

        // Keep initial loading spinner active until ExoPlayer reaches STATE_READY with active audio
        if (activelyPlaying || !playWhenReady || playbackState == Player.STATE_ENDED) {
            isInitialTrackStart = false
        }

        // Base Play vs. Pause icon strictly on playWhenReady so seeking/restarting never flashes Play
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
        val position = resolveEffectivePosition(
            reportedPositionMs = player.currentPosition,
            isBufferingNow = playbackState == Player.STATE_BUFFERING
        )

        // Opportunistically pre-resolve the next track in queue when current track starts playing
        if (activelyPlaying) {
            activeQueue.getOrNull(currentQueueIndex + 1)?.let { nextTrack ->
                if (!nextTrack.isLocalFile) {
                    streamResolver?.prefetchTrackAsync(nextTrack)
                }
            }
        }

        _uiState.update { prev ->
            prev.copy(
                currentTrack = resolvedTrack ?: prev.currentTrack,
                queue = if (activeQueue.isNotEmpty()) activeQueue.toList() else prev.queue,
                queueItemIds = if (activeQueue.isNotEmpty()) activeQueueIds.toList() else prev.queueItemIds,
                currentQueueIndex = currentQueueIndex,
                isPlaying = uiIsPlaying,
                isBuffering = uiIsBuffering,
                positionMs = position,
                durationMs = if (duration > 0L) duration else prev.durationMs,
                hasNext = currentQueueIndex < activeQueue.lastIndex ||
                    player.hasNextMediaItem() ||
                    prev.autoplayEnabled ||
                    prev.repeatMode == Player.REPEAT_MODE_ALL,
                hasPrevious = currentQueueIndex > 0 || player.hasPreviousMediaItem(),
                repeatMode = player.repeatMode
            )
        }
        if (resolvedTrack != null) {
            persistCurrentPlaybackSession(
                track = resolvedTrack,
                positionMs = position,
                durationMs = if (duration > 0L) duration else _uiState.value.durationMs,
                force = !activelyPlaying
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
                if (mediaController != null && mediaController.isPlaying && !isResolvingTrack) {
                    val duration = mediaController.duration.takeIf { it > 0 } ?: 0L
                    val position = resolveEffectivePosition(
                        reportedPositionMs = mediaController.currentPosition,
                        isBufferingNow = mediaController.playbackState == Player.STATE_BUFFERING
                    )
                    _uiState.update {
                        it.copy(
                            positionMs = position,
                            durationMs = if (duration > 0L) duration else it.durationMs
                        )
                    }
                    persistCurrentPlaybackSession(
                        positionMs = position,
                        durationMs = if (duration > 0L) duration else _uiState.value.durationMs,
                        force = false
                    )
                }
                delay(120L)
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
            .setDisplayTitle(title)
            .setArtist(cleanArtist)
            .setAlbumTitle(cleanAlbum)

        durationSeconds?.takeIf { it > 0 }?.let { secs ->
            metadataBuilder.setDurationMs(secs * 1000L)
        }

        artworkLoader.getEffectiveArtworkUri(videoId, thumbnailUrl)?.let { uri ->
            metadataBuilder.setArtworkUri(uri)
        }

        if (!localContentUri.isNullOrBlank()) {
            return MediaItem.Builder()
                .setMediaId(videoId)
                .setUri(android.net.Uri.parse(localContentUri))
                .setMediaMetadata(metadataBuilder.build())
                .build()
        }

        val uri = if (preserveOriginalVideo) {
            DownloadUtil.buildVideoUri(playbackVideoId)
        } else {
            DownloadUtil.buildTrackUri(playbackVideoId)
        }
        val cacheKey = if (preserveOriginalVideo) {
            "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$playbackVideoId"
        } else {
            playbackVideoId
        }

        return MediaItem.Builder()
            .setMediaId(playbackVideoId)
            .setUri(uri)
            .setCustomCacheKey(cacheKey)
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
