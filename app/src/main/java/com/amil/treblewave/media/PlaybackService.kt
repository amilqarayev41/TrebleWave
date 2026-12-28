package com.amil.treblewave.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.amil.treblewave.MainActivity
import com.amil.treblewave.R
import com.amil.treblewave.YtmApplication
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.preferences.UserSettings
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.widget.TrebleWaveWidgetProvider
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.cos
import kotlin.math.sin

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var playerConnection: PlayerConnection
    private lateinit var appPreferences: AppPreferences
    private lateinit var musicRepository: MusicRepository
    private lateinit var streamResolver: StreamResolver
    private lateinit var downloadUtil: DownloadUtil
    private lateinit var artworkLoader: ArtworkLoader
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val tenBandEqualizerProcessor = TenBandEqualizerAudioProcessor()
    private val crossfadeEqualizerProcessor = TenBandEqualizerAudioProcessor()
    private var crossfadePlayer: ExoPlayer? = null
    private var crossfadeMonitorJob: Job? = null
    private var crossfadePreparedIndex: Int = C.INDEX_UNSET
    private var crossfadePreparedMediaId: String? = null
    private var isCrossfadeBlending: Boolean = false
    private var suppressCrossfadeAbortForHandoff: Boolean = false
    private var cachedAudioAttributes: AudioAttributes? = null
    private var cachedMediaSourceFactory: DefaultMediaSourceFactory? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var gapPauseJob: Job? = null
    private var streamRecoveryJob: Job? = null
    private var abLoopMonitorJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var loopStartMs: Long? = null
    private var loopEndMs: Long? = null
    private var sleepTimerEndOfTrack: Boolean = false
    private var sleepTimerSmoothFade: Boolean = true
    private var isSleepTimerFading: Boolean = false
    private var audioManager: AudioManager? = null
    private var bluetoothDeviceCallback: AudioDeviceCallback? = null

    private var recoveryVideoId: String? = null
    private var recoveryAttemptCount: Int = 0

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()

        val appContainer = (application as YtmApplication).container
        downloadUtil = appContainer.downloadUtil
        streamResolver = appContainer.streamResolver
        artworkLoader = appContainer.artworkLoader
        musicRepository = appContainer.musicRepository
        appPreferences = appContainer.appPreferences
        playerConnection = appContainer.playerConnection

        setMediaNotificationProvider(TrebleWaveMediaNotificationProvider(this))

        val initialSettings = appPreferences.settings.value
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 600,
                /* bufferForPlaybackAfterRebufferMs = */ 1_200
            )
            .build()

        val combinedDataSourceFactory = DefaultDataSource.Factory(
            this,
            downloadUtil.mediaDataSourceFactory
        )
        val mediaSourceFactory = DefaultMediaSourceFactory(combinedDataSourceFactory)
        cachedAudioAttributes = audioAttributes
        cachedMediaSourceFactory = mediaSourceFactory

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(tenBandEqualizerProcessor))
                    .build()
            }
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()

        // Ensure exact seek landing without keyframe rounding jumps on lyric tap-to-seek
        player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)

        // Apply initial audio preferences immediately (both primary & crossfade DSP processors)
        sleepTimerSmoothFade = initialSettings.sleepTimerSmoothFade
        playerConnection.updateSleepTimerState(
            remainingMs = null,
            endOfTrack = false,
            smoothFade = sleepTimerSmoothFade
        )
        applyAudioProcessorSettings(initialSettings)
        player.skipSilenceEnabled = initialSettings.skipSilence

        // Forward real-time zero-permission bass intensity to Now Playing ambient glow (0f when paused/disabled)
        serviceScope.launch {
            tenBandEqualizerProcessor.beatIntensity.collect { energy ->
                val active = ::player.isInitialized &&
                    player.isPlaying &&
                    appPreferences.settings.value.beatReactiveGlowEnabled
                playerConnection.updateBeatIntensity(if (active) energy else 0f)
            }
        }
        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId != 0) {
            onAudioSessionReady(player.audioSessionId, initialSettings)
        }

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                cancelActiveCrossfade()
                handlePlayerErrorWithRecovery(error)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val activeId = player.currentMediaItem?.mediaId
                    if (activeId != null && activeId == recoveryVideoId) {
                        recoveryAttemptCount = 0
                        streamResolver.resetClientProfileOffset(activeId)
                    }
                    playerConnection.setStreamRecovering(false)
                } else if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    cancelActiveCrossfade()
                    if (playbackState == Player.STATE_ENDED) {
                        val lStart = loopStartMs
                        val lEnd = loopEndMs
                        if (lStart != null && lEnd != null) {
                            player.seekTo(lStart)
                            player.playWhenReady = true
                        } else if (sleepTimerEndOfTrack) {
                            finishSleepTimerAndPause(seekToStart = false)
                        }
                    }
                }
                pushWidgetUpdate()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    recoveryAttemptCount = 0
                    playerConnection.setStreamRecovering(false)
                    // Guarantee volume is never stuck muted when resuming after a sleep fade
                    if (!isSleepTimerFading && !isCrossfadeBlending && player.volume != 1f) {
                        player.volume = 1f
                    }
                    ensureCrossfadeMonitorRunning()
                    ensureAbLoopMonitorRunning()
                } else {
                    tenBandEqualizerProcessor.resetBeatEnergy()
                    playerConnection.updateBeatIntensity(0f)
                    if (!suppressCrossfadeAbortForHandoff) {
                        cancelActiveCrossfade()
                    }
                }
                pushWidgetUpdate()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (!suppressCrossfadeAbortForHandoff &&
                    (reason == Player.DISCONTINUITY_REASON_SEEK ||
                        reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ||
                        reason == Player.DISCONTINUITY_REASON_SKIP ||
                        reason == Player.DISCONTINUITY_REASON_REMOVE)
                ) {
                    cancelActiveCrossfade()
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    onAudioSessionReady(audioSessionId, appPreferences.settings.value)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                streamRecoveryJob?.cancel()
                clearAbLoopInternal()
                if (sleepTimerEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    finishSleepTimerAndPause(seekToStart = true)
                    return
                }
                if (!suppressCrossfadeAbortForHandoff) {
                    cancelActiveCrossfade()
                }
                if (!isSleepTimerFading && !isCrossfadeBlending && player.volume != 1f) {
                    player.volume = 1f
                }
                recoveryVideoId = mediaItem?.mediaId
                recoveryAttemptCount = 0
                playerConnection.setStreamRecovering(false)
                pushWidgetUpdate()

                val currentSettings = appPreferences.settings.value
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    !currentSettings.gaplessPlayback &&
                    currentSettings.crossfadeSeconds == 0 &&
                    player.playWhenReady
                ) {
                    // Non-gapless mode: insert a clean 250ms silent breath between tracks
                    gapPauseJob?.cancel()
                    gapPauseJob = serviceScope.launch {
                        player.pause()
                        delay(250L)
                        if (player.mediaItemCount > 0) {
                            player.play()
                        }
                    }
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                if (repeatMode == Player.REPEAT_MODE_ONE) {
                    cancelActiveCrossfade()
                }
                updateNotificationCustomButtons()
            }
        })

        // Observe live audio engine settings changes (Graphic/Parametric EQ, Mono Audio, Crossfade, Beat Glow)
        serviceScope.launch {
            appPreferences.settings.collect { settings ->
                sleepTimerSmoothFade = settings.sleepTimerSmoothFade
                if (!settings.sleepTimerSmoothFade && isSleepFadeActive && ::player.isInitialized) {
                    isSleepFadeActive = false
                    player.volume = 1f
                }
                playerConnection.updateSleepTimerState(
                    remainingMs = sleepTimerEndElapsedMs?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) },
                    endOfTrack = sleepTimerEndOfTrack,
                    smoothFade = sleepTimerSmoothFade
                )
                applyAudioProcessorSettings(settings)
                if (!settings.beatReactiveGlowEnabled) {
                    tenBandEqualizerProcessor.resetBeatEnergy()
                    playerConnection.updateBeatIntensity(0f)
                }
                if (settings.crossfadeSeconds <= 0) {
                    cancelActiveCrossfade()
                    crossfadeMonitorJob?.cancel()
                    crossfadeMonitorJob = null
                } else if (::player.isInitialized && player.isPlaying) {
                    ensureCrossfadeMonitorRunning()
                }
                if (::player.isInitialized) {
                    player.skipSilenceEnabled = settings.skipSilence
                    val sessionId = player.audioSessionId
                    if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
                        onAudioSessionReady(sessionId, settings)
                    }
                }
            }
        }

        registerBluetoothAutoResumeCallback()

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val initialState = playerConnection.uiState.value
        val initialButtons = buildNotificationCustomButtons(
            isLiked = initialState.currentTrack?.isLiked == true,
            shuffleEnabled = initialState.shuffleEnabled,
            repeatMode = player.repeatMode
        )

        val sessionPlayer = object : ForwardingPlayer(player) {
            private fun downgradeRepeatOneIfNeeded() {
                if (wrappedPlayer.repeatMode == Player.REPEAT_MODE_ONE) {
                    wrappedPlayer.repeatMode = Player.REPEAT_MODE_ALL
                }
            }

            override fun getAvailableCommands(): Player.Commands {
                val base = super.getAvailableCommands()
                return if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    base.buildUpon()
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .build()
                } else {
                    base
                }
            }

            override fun isCommandAvailable(command: Int): Boolean {
                if (playerConnection.uiState.value.queue.isNotEmpty() && (
                        command == Player.COMMAND_SEEK_TO_NEXT ||
                            command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                            command == Player.COMMAND_SEEK_TO_PREVIOUS ||
                            command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                        )
                ) {
                    return true
                }
                return super.isCommandAvailable(command)
            }

            override fun seekToNext() {
                downgradeRepeatOneIfNeeded()
                if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    playerConnection.skipToNext()
                } else {
                    super.seekToNext()
                }
            }

            override fun seekToNextMediaItem() {
                downgradeRepeatOneIfNeeded()
                if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    playerConnection.skipToNext()
                } else {
                    super.seekToNextMediaItem()
                }
            }

            override fun seekToPrevious() {
                downgradeRepeatOneIfNeeded()
                if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    playerConnection.skipToPrevious()
                } else {
                    super.seekToPrevious()
                }
            }

            override fun seekToPreviousMediaItem() {
                downgradeRepeatOneIfNeeded()
                if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    playerConnection.skipToPrevious()
                } else {
                    super.seekToPreviousMediaItem()
                }
            }
        }

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(artworkLoader)
            .setMediaButtonPreferences(initialButtons)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                        .buildUpon()
                        .add(COMMAND_TOGGLE_LIKE)
                        .add(COMMAND_TOGGLE_SHUFFLE)
                        .add(COMMAND_CYCLE_REPEAT)
                        .add(COMMAND_SET_PREFERRED_AUDIO_DEVICE)
                        .add(COMMAND_AB_LOOP_STEP)
                        .add(COMMAND_AB_LOOP_CLEAR)
                        .add(COMMAND_SLEEP_TIMER_SET_MS)
                        .add(COMMAND_SLEEP_TIMER_END_OF_TRACK)
                        .add(COMMAND_SLEEP_TIMER_SET_FADE)
                        .add(COMMAND_SLEEP_TIMER_CANCEL)
                        .build()
                    val state = playerConnection.uiState.value
                    val currentButtons = buildNotificationCustomButtons(
                        isLiked = state.currentTrack?.isLiked == true,
                        shuffleEnabled = state.shuffleEnabled,
                        repeatMode = player.repeatMode
                    )
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .setMediaButtonPreferences(currentButtons)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        ACTION_TOGGLE_LIKE -> {
                            val currentTrack = playerConnection.uiState.value.currentTrack
                            if (currentTrack != null && !currentTrack.isLocalFile) {
                                serviceScope.launch {
                                    val newLiked = musicRepository.toggleLike(currentTrack)
                                    playerConnection.updateTrackLikedState(currentTrack.videoId, newLiked)
                                    updateNotificationCustomButtons()
                                }
                            }
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_TOGGLE_SHUFFLE -> {
                            playerConnection.toggleShuffle()
                            updateNotificationCustomButtons()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_CYCLE_REPEAT -> {
                            playerConnection.cycleRepeatMode()
                            updateNotificationCustomButtons()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_SET_PREFERRED_AUDIO_DEVICE -> {
                            val deviceId = args.getInt(EXTRA_AUDIO_DEVICE_ID, -1)
                            applyPreferredAudioDevice(deviceId)
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_AB_LOOP_STEP -> {
                            handleAbLoopStep()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_AB_LOOP_CLEAR -> {
                            clearAbLoopInternal()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_SLEEP_TIMER_SET_MS -> {
                            val durMs = args.getLong(EXTRA_SLEEP_DURATION_MS, 0L)
                            val fade = args.getBoolean(EXTRA_SLEEP_SMOOTH_FADE, appPreferences.settings.value.sleepTimerSmoothFade)
                            if (durMs > 0L) {
                                startTimedSleepTimer(durMs, fade)
                            }
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_SLEEP_TIMER_END_OF_TRACK -> {
                            val fade = args.getBoolean(EXTRA_SLEEP_SMOOTH_FADE, appPreferences.settings.value.sleepTimerSmoothFade)
                            startEndOfTrackSleepTimer(fade)
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_SLEEP_TIMER_SET_FADE -> {
                            val fade = args.getBoolean(EXTRA_SLEEP_SMOOTH_FADE, true)
                            sleepTimerSmoothFade = fade
                            if (!fade && isSleepTimerFading) {
                                isSleepTimerFading = false
                                if (::player.isInitialized && !isCrossfadeBlending) {
                                    player.volume = 1f
                                }
                            }
                            playerConnection.updateSleepTimerState(
                                remainingMs = playerConnection.uiState.value.sleepTimerRemainingMs,
                                endOfTrack = sleepTimerEndOfTrack,
                                smoothFade = sleepTimerSmoothFade
                            )
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }

                        ACTION_SLEEP_TIMER_CANCEL -> {
                            cancelSleepTimerInternal()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                    }
                    return super.onCustomCommand(session, controller, customCommand, args)
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> {
                    val resolvedItems = mediaItems.map { item ->
                        resolveMediaItemWithArtwork(item, artworkLoader)
                    }.toMutableList()
                    return Futures.immediateFuture(resolvedItems)
                }

                override fun onSetMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                    startIndex: Int,
                    startPositionMs: Long
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val resolvedItems = mediaItems.map { item ->
                        resolveMediaItemWithArtwork(item, artworkLoader)
                    }
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(
                            resolvedItems,
                            startIndex,
                            startPositionMs
                        )
                    )
                }

                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    return serviceScope.future {
                        val recentTracks = musicRepository.getRecentTracksForResumption(limit = 15)
                        if (recentTracks.isEmpty()) {
                            return@future MediaSession.MediaItemsWithStartPosition(
                                emptyList(),
                                C.INDEX_UNSET,
                                C.TIME_UNSET
                            )
                        }
                        streamResolver.registerTracks(recentTracks)
                        val items = recentTracks.map { track ->
                            buildMediaItemFromTrack(track)
                        }
                        MediaSession.MediaItemsWithStartPosition(items, 0, C.TIME_UNSET)
                    }
                }
            })
            .build()

        // Keep notification Like, Shuffle & Repeat icons and Home Screen Widget synced live
        serviceScope.launch {
            playerConnection.uiState
                .map { state ->
                    WidgetAndNotifSnapshot(
                        videoId = state.currentTrack?.videoId,
                        title = state.currentTrack?.title,
                        artist = state.currentTrack?.cleanArtist,
                        thumbnailUrl = state.currentTrack?.thumbnailUrl,
                        isPlaying = state.isPlaying,
                        isLiked = state.currentTrack?.isLiked == true,
                        shuffleEnabled = state.shuffleEnabled,
                        repeatMode = state.repeatMode
                    )
                }
                .distinctUntilChanged()
                .collect { snap ->
                    mediaSession?.setMediaButtonPreferences(
                        buildNotificationCustomButtons(
                            isLiked = snap.isLiked,
                            shuffleEnabled = snap.shuffleEnabled,
                            repeatMode = snap.repeatMode
                        )
                    )
                    TrebleWaveWidgetProvider.updateAllWidgets(
                        context = this@PlaybackService,
                        title = snap.title,
                        artist = snap.artist,
                        videoId = snap.videoId,
                        thumbnailUrl = snap.thumbnailUrl,
                        isPlaying = snap.isPlaying
                    )
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                serviceScope.launch {
                    if (::player.isInitialized && player.mediaItemCount > 0) {
                        if (player.playWhenReady &&
                            player.playbackState != Player.STATE_IDLE &&
                            player.playbackState != Player.STATE_ENDED
                        ) {
                            player.pause()
                        } else {
                            if (player.playbackState == Player.STATE_IDLE ||
                                player.playbackState == Player.STATE_ENDED
                            ) {
                                player.prepare()
                            }
                            player.play()
                        }
                    } else {
                        val recentTracks = musicRepository.getRecentTracksForResumption(limit = 15)
                        if (recentTracks.isNotEmpty()) {
                            playerConnection.playTrack(recentTracks.first(), recentTracks)
                        }
                    }
                    pushWidgetUpdate()
                }
            }

            ACTION_WIDGET_NEXT -> {
                if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    playerConnection.skipToNext()
                } else if (::player.isInitialized && player.hasNextMediaItem()) {
                    if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                        player.repeatMode = Player.REPEAT_MODE_ALL
                    }
                    player.seekToNextMediaItem()
                    player.play()
                }
            }

            ACTION_WIDGET_PREVIOUS -> {
                if (playerConnection.uiState.value.queue.isNotEmpty()) {
                    playerConnection.skipToPrevious()
                } else if (::player.isInitialized) {
                    if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                        player.repeatMode = Player.REPEAT_MODE_ALL
                    }
                    if (player.currentPosition > 3_000L || !player.hasPreviousMediaItem()) {
                        player.seekTo(0L)
                    } else {
                        player.seekToPreviousMediaItem()
                    }
                    player.play()
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Automatic Stream Recovery for random `"Source error"` / HTTP 403 / IO / expired URL /
     * corrupted SimpleCache span errors: retries up to 2 times with exponential backoff,
     * rotating InnerTube client profiles, evicting stale URL & stream cache spans, and
     * seeking back to the exact saved position without surfacing an error unless all retries fail.
     */
    private fun handlePlayerErrorWithRecovery(error: PlaybackException) {
        val currentItem = player.currentMediaItem
        val videoId = currentItem?.mediaId
        val uriScheme = currentItem?.localConfiguration?.uri?.scheme?.lowercase()
        val isLocalFile = uriScheme == "content" ||
            uriScheme == "file" ||
            videoId?.startsWith(Track.LOCAL_TRACK_PREFIX) == true

        if (videoId.isNullOrBlank() || isLocalFile || !isRecoverableError(error)) {
            playerConnection.setStreamRecovering(false)
            val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: error.localizedMessage
                ?: "Playback error (${error.errorCodeName})"
            playerConnection.reportUnrecoverableError(detail)
            return
        }

        if (recoveryVideoId != videoId) {
            recoveryVideoId = videoId
            recoveryAttemptCount = 0
        }

        if (recoveryAttemptCount >= MAX_STREAM_RECOVERY_ATTEMPTS) {
            playerConnection.setStreamRecovering(false)
            streamResolver.invalidate(videoId)
            val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: error.localizedMessage
                ?: "Source error (${error.errorCodeName})"
            playerConnection.reportUnrecoverableError(detail)
            return
        }

        recoveryAttemptCount++
        val attemptNumber = recoveryAttemptCount
        val savedIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        val savedPositionMs = player.currentPosition.coerceAtLeast(0L)
        val savedPlayWhenReady = player.playWhenReady
        val isExplicitVideo = currentItem.localConfiguration?.uri?.host == DownloadUtil.YTM_VIDEO_HOST ||
            currentItem.localConfiguration?.customCacheKey?.startsWith(StreamResolver.RAW_VIDEO_CACHE_PREFIX) == true

        playerConnection.setStreamRecovering(true)
        streamRecoveryJob?.cancel()
        streamRecoveryJob = serviceScope.launch {
            // Short exponential backoff before retrying (350ms -> 850ms -> 1500ms -> 2200ms)
            val delayMs = when (attemptNumber) {
                1 -> 350L
                2 -> 850L
                3 -> 1_500L
                else -> 2_200L
            }
            delay(delayMs)

            // Evict expired/403 stream URL, refresh visitorData, switch Opus -> M4A fallback on 403,
            // rotate InnerTube client profile, and drop any broken stream cache span.
            val errorText = "${error.localizedMessage.orEmpty()} ${error.cause?.localizedMessage.orEmpty()}"
            val isLikelyHttp403 = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                errorText.contains("403", ignoreCase = true) ||
                errorText.contains("429", ignoreCase = true)
            val freshResult = withContext(Dispatchers.IO) {
                if (isLikelyHttp403 || attemptNumber >= 2) {
                    streamResolver.refreshVisitorData()
                    streamResolver.markPreferM4aFallback(videoId)
                }
                streamResolver.rotateClientProfileForVideo(videoId)
                downloadUtil.evictFromStreamCache(videoId)
                streamResolver.resolveAudioStream(
                    videoId = videoId,
                    allowAtvReplacement = !isExplicitVideo,
                    isDownload = false
                )
            }

            if (!::player.isInitialized || player.mediaItemCount == 0) {
                playerConnection.setStreamRecovering(false)
                return@launch
            }

            if (freshResult.isSuccess) {
                val safeIndex = savedIndex.coerceIn(0, player.mediaItemCount - 1)
                player.seekTo(safeIndex, savedPositionMs)
                player.prepare()
                if (savedPlayWhenReady) {
                    player.play()
                }
            } else if (attemptNumber >= MAX_STREAM_RECOVERY_ATTEMPTS) {
                playerConnection.setStreamRecovering(false)
                val detail = freshResult.exceptionOrNull()?.localizedMessage
                    ?: error.cause?.localizedMessage
                    ?: error.localizedMessage
                    ?: "Source error"
                playerConnection.reportUnrecoverableError(detail)
            } else {
                // Retry once more by letting player prepare trigger next recovery cycle
                val safeIndex = savedIndex.coerceIn(0, player.mediaItemCount - 1)
                player.seekTo(safeIndex, savedPositionMs)
                player.prepare()
                if (savedPlayWhenReady) {
                    player.play()
                }
            }
        }
    }

    private fun isRecoverableError(error: PlaybackException): Boolean {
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

    private fun pushWidgetUpdate() {
        val state = playerConnection.uiState.value
        val track = state.currentTrack
        val currentMeta = if (::player.isInitialized) player.currentMediaItem?.mediaMetadata else null
        val playing = if (::player.isInitialized) {
            player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED
        } else {
            state.isPlaying
        }
        TrebleWaveWidgetProvider.updateAllWidgets(
            context = this,
            title = track?.title ?: currentMeta?.title?.toString(),
            artist = track?.cleanArtist ?: currentMeta?.artist?.toString(),
            videoId = track?.videoId ?: if (::player.isInitialized) player.currentMediaItem?.mediaId else null,
            thumbnailUrl = track?.thumbnailUrl ?: currentMeta?.artworkUri?.toString(),
            isPlaying = playing
        )
    }

    private fun updateNotificationCustomButtons() {
        val state = playerConnection.uiState.value
        val effectiveRepeatMode = if (::player.isInitialized) player.repeatMode else state.repeatMode
        mediaSession?.setMediaButtonPreferences(
            buildNotificationCustomButtons(
                isLiked = state.currentTrack?.isLiked == true,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = effectiveRepeatMode
            )
        )
    }

    private fun buildNotificationCustomButtons(
        isLiked: Boolean,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ): List<CommandButton> {
        val likeButton = CommandButton.Builder(
            if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setCustomIconResId(
                if (isLiked) R.drawable.ic_notif_favorite_filled else R.drawable.ic_notif_favorite
            )
            .setSessionCommand(COMMAND_TOGGLE_LIKE)
            .setDisplayName(if (isLiked) "Remove from Liked Songs" else "Add to Liked Songs")
            .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build()

        val (repeatIcon, repeatResId, repeatLabel) = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> Triple(
                CommandButton.ICON_REPEAT_ONE,
                R.drawable.ic_notif_repeat_one,
                "Repeat one"
            )
            Player.REPEAT_MODE_ALL -> Triple(
                CommandButton.ICON_REPEAT_ALL,
                R.drawable.ic_notif_repeat,
                "Repeat all"
            )
            else -> Triple(
                CommandButton.ICON_REPEAT_OFF,
                R.drawable.ic_notif_repeat_off,
                "Repeat off"
            )
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setCustomIconResId(repeatResId)
            .setSessionCommand(COMMAND_CYCLE_REPEAT)
            .setDisplayName(repeatLabel)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build()

        val shuffleButton = CommandButton.Builder(
            if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setCustomIconResId(
                if (shuffleEnabled) R.drawable.ic_notif_shuffle else R.drawable.ic_notif_shuffle_off
            )
            .setSessionCommand(COMMAND_TOGGLE_SHUFFLE)
            .setDisplayName(if (shuffleEnabled) "Shuffle on" else "Shuffle off")
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        // Custom action order: [0] Like/Heart (left of Previous), [1] Repeat (right of Next), [2] Shuffle (overflow)
        return listOf(likeButton, repeatButton, shuffleButton)
    }

    private class TrebleWaveMediaNotificationProvider(
        context: Context
    ) : DefaultMediaNotificationProvider(
        context,
        NotificationIdProvider { DEFAULT_NOTIFICATION_ID },
        PLAYBACK_CHANNEL_ID,
        R.string.playback_channel_name
    ) {
        init {
            setSmallIcon(R.drawable.ic_music_note)
        }

        override fun getMediaButtons(
            session: MediaSession,
            playerCommands: Player.Commands,
            mediaButtonPreferences: ImmutableList<CommandButton>,
            showPauseButton: Boolean
        ): ImmutableList<CommandButton> {
            val likeButton = mediaButtonPreferences.firstOrNull {
                it.sessionCommand?.customAction == ACTION_TOGGLE_LIKE
            }
            val repeatButton = mediaButtonPreferences.firstOrNull {
                it.sessionCommand?.customAction == ACTION_CYCLE_REPEAT
            }
            val transportButtons = super.getMediaButtons(
                session,
                playerCommands,
                ImmutableList.of(),
                showPauseButton
            )
            // Exact 5-button notification order:
            // Heart (Like) | Skip to Previous | Play/Pause | Skip to Next | Repeat
            return ImmutableList.builder<CommandButton>().apply {
                if (likeButton != null) add(likeButton)
                addAll(transportButtons)
                if (repeatButton != null) add(repeatButton)
            }.build()
        }
    }

    private fun buildMediaItemFromTrack(track: Track): MediaItem {
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(track.cleanArtist)
            .setAlbumTitle(track.cleanAlbum)

        track.durationSeconds?.takeIf { it > 0 }?.let { secs ->
            metaBuilder.setDurationMs(secs * 1000L)
        }
        artworkLoader.getEffectiveArtworkUri(track.videoId, track.thumbnailUrl)?.let { uri ->
            metaBuilder.setArtworkUri(uri)
        }
        val rawItem = if (!track.localContentUri.isNullOrBlank()) {
            MediaItem.Builder()
                .setMediaId(track.videoId)
                .setUri(android.net.Uri.parse(track.localContentUri))
                .setMediaMetadata(metaBuilder.build())
                .build()
        } else {
            val uri = if (track.preserveOriginalVideo) {
                DownloadUtil.buildVideoUri(track.videoId)
            } else {
                DownloadUtil.buildTrackUri(track.videoId)
            }
            val cacheKey = if (track.preserveOriginalVideo) {
                "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}${track.videoId}"
            } else {
                track.videoId
            }
            MediaItem.Builder()
                .setMediaId(track.videoId)
                .setUri(uri)
                .setCustomCacheKey(cacheKey)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }
        return resolveMediaItemWithArtwork(rawItem, artworkLoader)
    }

    private fun resolveMediaItemWithArtwork(
        item: MediaItem,
        artworkLoader: ArtworkLoader
    ): MediaItem {
        val videoId = item.mediaId
        val existingUri = item.localConfiguration?.uri
        val existingScheme = existingUri?.scheme?.lowercase()
        val isLocalMedia = existingScheme == "content" ||
            existingScheme == "file" ||
            videoId.startsWith(Track.LOCAL_TRACK_PREFIX)

        if (isLocalMedia) {
            val resolvedLocalUri = when {
                existingUri != null && (existingScheme == "content" || existingScheme == "file") -> existingUri
                videoId.startsWith(Track.LOCAL_TRACK_PREFIX) -> {
                    val mediaStoreId = videoId
                        .removePrefix(Track.LOCAL_TRACK_PREFIX)
                        .toLongOrNull()
                    if (mediaStoreId != null) {
                        android.content.ContentUris.withAppendedId(
                            android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            mediaStoreId
                        )
                    } else {
                        existingUri
                    }
                }
                else -> existingUri
            }
            val builder = item.buildUpon()
            if (resolvedLocalUri != null) {
                builder.setUri(resolvedLocalUri)
            }
            return builder.build()
        }

        val remoteThumb = item.mediaMetadata.artworkUri?.toString()
        val effectiveArtworkUri = artworkLoader.getEffectiveArtworkUri(videoId, remoteThumb)

        val metaBuilder = item.mediaMetadata.buildUpon()
            .setArtworkUri(effectiveArtworkUri)

        // Attach cached HD JPEG artworkData bytes synchronously when available for instant KWGT/lock-screen rendering;
        // if only a small list thumbnail (<640px) is cached, let Media3 BitmapLoader fetch full 1080x1080 HD artwork.
        val cachedBmp = artworkLoader.getMemoryCached(videoId, remoteThumb, 1080)
            ?.takeIf { maxOf(it.width, it.height) >= 640 }
        if (cachedBmp != null && item.mediaMetadata.artworkData == null) {
            runCatching {
                val out = ByteArrayOutputStream()
                cachedBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                val bytes = out.toByteArray()
                if (bytes.isNotEmpty()) {
                    metaBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
        }

        val effectiveUri = if (existingScheme == DownloadUtil.YTM_URI_SCHEME && existingUri != null) {
            existingUri
        } else {
            DownloadUtil.buildTrackUri(videoId)
        }
        val effectiveCacheKey = item.localConfiguration?.customCacheKey
            ?.takeIf { it.isNotBlank() }
            ?: videoId

        return item.buildUpon()
            .setUri(effectiveUri)
            .setCustomCacheKey(effectiveCacheKey)
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (appPreferences.settings.value.stopPlaybackOnTaskRemoved) {
            runCatching {
                currentPlayer?.playWhenReady = false
                currentPlayer?.pause()
                currentPlayer?.stop()
                currentPlayer?.clearMediaItems()
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        if (currentPlayer == null ||
            !currentPlayer.playWhenReady ||
            currentPlayer.mediaItemCount == 0 ||
            currentPlayer.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    private fun onAudioSessionReady(sessionId: Int, settings: UserSettings) {
        playerConnection.updateAudioSessionId(sessionId)

        if (attachedAudioSessionId != sessionId) {
            releaseAudioEffects()
            attachedAudioSessionId = sessionId
        }

        // Volume Normalization via LoudnessEnhancer
        if (settings.volumeNormalization) {
            runCatching {
                val enhancer = loudnessEnhancer ?: LoudnessEnhancer(sessionId).also {
                    loudnessEnhancer = it
                }
                enhancer.setTargetGain(350) // +3.5 dB normalized loudness lift
                enhancer.enabled = true
            }
        } else {
            runCatching { loudnessEnhancer?.enabled = false }
        }
    }

    private fun releaseAudioEffects() {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
        attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun applyPreferredAudioDevice(deviceId: Int) {
        if (!::player.isInitialized) return
        val am = audioManager ?: (getSystemService(Context.AUDIO_SERVICE) as? AudioManager).also {
            audioManager = it
        }
        val targetDevice: AudioDeviceInfo? = if (deviceId >= 0 && am != null) {
            runCatching {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.isSink && it.id == deviceId }
            }.getOrNull()
        } else {
            null
        }
        runCatching {
            player.setPreferredAudioDevice(targetDevice)
            crossfadePlayer?.setPreferredAudioDevice(targetDevice)
        }
        playerConnection.onPreferredAudioDeviceUpdated(targetDevice?.id)
    }

    private fun applyAudioProcessorSettings(settings: UserSettings) {
        tenBandEqualizerProcessor.updateSettings(
            enabled = settings.eqEnabled,
            bandGainsDb = settings.eqBandGainsDb,
            preampDb = settings.eqPreampDb,
            mode = settings.eqMode,
            parametricBands = settings.parametricBands,
            autoPreamp = settings.eqAutoPreamp,
            monoAudio = settings.monoAudio,
            beatAnalysisEnabled = settings.beatReactiveGlowEnabled
        )
        crossfadeEqualizerProcessor.updateSettings(
            enabled = settings.eqEnabled,
            bandGainsDb = settings.eqBandGainsDb,
            preampDb = settings.eqPreampDb,
            mode = settings.eqMode,
            parametricBands = settings.parametricBands,
            autoPreamp = settings.eqAutoPreamp,
            monoAudio = settings.monoAudio,
            beatAnalysisEnabled = false
        )
    }

    // --- Background-Safe A–B Loop (Section Repeat) ---

    private fun handleAbLoopStep() {
        if (!::player.isInitialized || player.mediaItemCount == 0) return
        val curPos = player.currentPosition.coerceAtLeast(0L)
        val rawDur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: playerConnection.uiState.value.durationMs.takeIf { it > 0L }
            ?: 0L

        val startA = loopStartMs
        val endB = loopEndMs
        when {
            // Step 1: Set A
            startA == null -> {
                loopStartMs = curPos
                loopEndMs = null
                playerConnection.updateAbLoopState(loopStartMs, null)
            }
            // Step 2: Set B (enforce minimum 1.5s span)
            endB == null -> {
                val (finalA, finalB) = when {
                    curPos >= startA + MIN_AB_LOOP_SPAN_MS -> startA to curPos
                    curPos <= startA - MIN_AB_LOOP_SPAN_MS -> curPos to startA
                    else -> {
                        val clampedB = if (rawDur > 0L) {
                            (startA + MIN_AB_LOOP_SPAN_MS).coerceAtMost(rawDur)
                        } else {
                            startA + MIN_AB_LOOP_SPAN_MS
                        }
                        if (clampedB - startA >= MIN_AB_LOOP_SPAN_MS) {
                            startA to clampedB
                        } else {
                            val shiftedA = (clampedB - MIN_AB_LOOP_SPAN_MS).coerceAtLeast(0L)
                            shiftedA to clampedB
                        }
                    }
                }
                if (finalB - finalA < MIN_AB_LOOP_SPAN_MS) {
                    clearAbLoopInternal()
                    return
                }
                loopStartMs = finalA
                loopEndMs = finalB
                playerConnection.updateAbLoopState(finalA, finalB)
                cancelActiveCrossfade()
                if (player.currentPosition >= finalB || player.currentPosition < finalA) {
                    player.seekTo(finalA)
                }
                ensureAbLoopMonitorRunning()
            }
            // Step 3: Clear A–B
            else -> {
                clearAbLoopInternal()
            }
        }
    }

    private fun clearAbLoopInternal() {
        abLoopMonitorJob?.cancel()
        abLoopMonitorJob = null
        if (loopStartMs != null || loopEndMs != null) {
            loopStartMs = null
            loopEndMs = null
            playerConnection.updateAbLoopState(null, null)
        }
    }

    private fun ensureAbLoopMonitorRunning() {
        if (loopStartMs == null || loopEndMs == null) return
        if (abLoopMonitorJob?.isActive == true) return
        abLoopMonitorJob = serviceScope.launch {
            while (isActive) {
                val a = loopStartMs
                val b = loopEndMs
                if (a == null || b == null || !::player.isInitialized || player.mediaItemCount == 0) {
                    break
                }
                if (player.isPlaying) {
                    val pos = player.currentPosition
                    if (pos >= b - 45L) {
                        player.seekTo(a)
                    }
                }
                delay(55L)
            }
        }
    }

    // --- Background-Safe Smart Sleep Timer & Smooth Volume Fade ---

    private fun startTimedSleepTimer(durationMs: Long, smoothFade: Boolean) {
        sleepTimerJob?.cancel()
        sleepTimerEndOfTrack = false
        sleepTimerSmoothFade = smoothFade
        isSleepTimerFading = false
        if (::player.isInitialized && !isCrossfadeBlending && player.volume != 1f) {
            player.volume = 1f
        }
        val targetEpochMs = System.currentTimeMillis() + durationMs
        val effectiveFadeWindowMs = minOf(SLEEP_FADE_DURATION_MS, durationMs).coerceAtLeast(1_000L)
        playerConnection.updateSleepTimerState(
            remainingMs = durationMs,
            endOfTrack = false,
            smoothFade = smoothFade
        )
        sleepTimerJob = serviceScope.launch {
            while (isActive) {
                val remaining = (targetEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                playerConnection.updateSleepTimerState(
                    remainingMs = remaining,
                    endOfTrack = false,
                    smoothFade = sleepTimerSmoothFade
                )
                if (remaining <= 0L) {
                    finishSleepTimerAndPause(seekToStart = false)
                    break
                }
                if (sleepTimerSmoothFade && remaining <= effectiveFadeWindowMs && ::player.isInitialized && player.isPlaying) {
                    if (isCrossfadeBlending) cancelActiveCrossfade()
                    isSleepTimerFading = true
                    val frac = (remaining.toFloat() / effectiveFadeWindowMs.toFloat()).coerceIn(0f, 1f)
                    // Smooth quadratic perceptual fade down to near silence before pausing
                    player.volume = (frac * frac).coerceIn(0.01f, 1f)
                    delay(100L)
                } else {
                    if (isSleepTimerFading) {
                        isSleepTimerFading = false
                        if (::player.isInitialized && !isCrossfadeBlending) player.volume = 1f
                    }
                    delay(500L)
                }
            }
        }
    }

    private fun startEndOfTrackSleepTimer(smoothFade: Boolean) {
        sleepTimerJob?.cancel()
        sleepTimerEndOfTrack = true
        sleepTimerSmoothFade = smoothFade
        isSleepTimerFading = false
        cancelActiveCrossfade()
        if (::player.isInitialized && player.volume != 1f) {
            player.volume = 1f
        }
        playerConnection.updateSleepTimerState(
            remainingMs = null,
            endOfTrack = true,
            smoothFade = smoothFade
        )
        sleepTimerJob = serviceScope.launch {
            while (isActive && sleepTimerEndOfTrack) {
                if (::player.isInitialized && player.isPlaying) {
                    val dur = player.duration
                    if (dur > 2_000L && dur != C.TIME_UNSET) {
                        val remaining = (dur - player.currentPosition).coerceAtLeast(0L)
                        val fadeWindow = minOf(SLEEP_FADE_DURATION_MS, (dur * 45L) / 100L).coerceAtLeast(1_500L)
                        if (remaining <= 220L) {
                            finishSleepTimerAndPause(seekToStart = false)
                            break
                        }
                        if (sleepTimerSmoothFade && remaining <= fadeWindow) {
                            isSleepTimerFading = true
                            val frac = (remaining.toFloat() / fadeWindow.toFloat()).coerceIn(0f, 1f)
                            player.volume = (frac * frac).coerceIn(0.01f, 1f)
                            delay(100L)
                            continue
                        } else if (isSleepTimerFading) {
                            isSleepTimerFading = false
                            player.volume = 1f
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun finishSleepTimerAndPause(seekToStart: Boolean) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerEndOfTrack = false
        isSleepTimerFading = false
        if (::player.isInitialized) {
            player.pause()
            if (seekToStart) {
                player.seekTo(0L)
            }
            // Immediately restore full volume right after pausing so future tracks never play silently
            player.volume = 1f
        }
        playerConnection.updateSleepTimerState(
            remainingMs = null,
            endOfTrack = false,
            smoothFade = sleepTimerSmoothFade
        )
    }

    private fun cancelSleepTimerInternal() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerEndOfTrack = false
        isSleepTimerFading = false
        if (::player.isInitialized && !isCrossfadeBlending && player.volume != 1f) {
            player.volume = 1f
        }
        playerConnection.updateSleepTimerState(
            remainingMs = null,
            endOfTrack = false,
            smoothFade = sleepTimerSmoothFade
        )
    }

    private fun getOrCreateCrossfadePlayer(): ExoPlayer? {
        crossfadePlayer?.let { return it }
        val attrs = cachedAudioAttributes ?: return null
        val factory = cachedMediaSourceFactory ?: return null
        val xfRenderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(crossfadeEqualizerProcessor))
                    .build()
            }
        }
        return runCatching {
            ExoPlayer.Builder(this, xfRenderersFactory)
                .setAudioAttributes(attrs, /* handleAudioFocus = */ false)
                .setMediaSourceFactory(factory)
                .build()
                .apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_OFF
                    skipSilenceEnabled = appPreferences.settings.value.skipSilence
                }
        }.getOrNull()?.also { created ->
            crossfadePlayer = created
            val preferredId = playerConnection.preferredAudioDeviceId.value
            if (preferredId != null) {
                applyPreferredAudioDevice(preferredId)
            }
        }
    }

    private fun cancelActiveCrossfade() {
        isCrossfadeBlending = false
        crossfadePreparedIndex = C.INDEX_UNSET
        crossfadePreparedMediaId = null
        if (::player.isInitialized && !isSleepTimerFading && player.volume != 1f) {
            player.volume = 1f
        }
        crossfadePlayer?.let { xf ->
            runCatching {
                xf.volume = 0f
                xf.playWhenReady = false
                xf.stop()
                xf.clearMediaItems()
            }
        }
    }

    private fun ensureCrossfadeMonitorRunning() {
        if (appPreferences.settings.value.crossfadeSeconds <= 0) return
        if (crossfadeMonitorJob?.isActive == true) return
        crossfadeMonitorJob = serviceScope.launch {
            while (isActive) {
                val crossfadeSec = appPreferences.settings.value.crossfadeSeconds
                if (crossfadeSec <= 0) {
                    cancelActiveCrossfade()
                    break
                }
                if (!::player.isInitialized ||
                    !player.isPlaying ||
                    player.playbackState != Player.STATE_READY ||
                    player.repeatMode == Player.REPEAT_MODE_ONE ||
                    sleepTimerEndOfTrack ||
                    isSleepTimerFading ||
                    (loopStartMs != null && loopEndMs != null)
                ) {
                    if (isCrossfadeBlending) cancelActiveCrossfade()
                    delay(250L)
                    continue
                }

                val durationMs = player.duration
                if (durationMs <= 0L || durationMs == C.TIME_UNSET) {
                    delay(250L)
                    continue
                }

                val nextIndex = when {
                    player.hasNextMediaItem() -> player.nextMediaItemIndex
                    player.repeatMode == Player.REPEAT_MODE_ALL && player.mediaItemCount > 1 -> 0
                    else -> C.INDEX_UNSET
                }
                if (nextIndex == C.INDEX_UNSET || nextIndex !in 0 until player.mediaItemCount) {
                    if (isCrossfadeBlending || crossfadePreparedIndex != C.INDEX_UNSET) {
                        cancelActiveCrossfade()
                    }
                    delay(250L)
                    continue
                }

                // Cap crossfade window to at most 45% of the current track so short tracks never jump early
                val effectiveCrossfadeMs = (crossfadeSec * 1000L)
                    .coerceAtMost((durationMs * 45L) / 100L)
                    .coerceAtLeast(500L)
                val positionMs = player.currentPosition.coerceAtLeast(0L)
                val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
                val prebufferLeadMs = 2200L

                if (remainingMs > effectiveCrossfadeMs + prebufferLeadMs) {
                    if (isCrossfadeBlending) cancelActiveCrossfade()
                    val sleepMs = (remainingMs - effectiveCrossfadeMs - prebufferLeadMs)
                        .coerceIn(120L, 400L)
                    delay(sleepMs)
                    continue
                }

                val nextItem = player.getMediaItemAt(nextIndex)
                val xf = getOrCreateCrossfadePlayer()
                if (xf == null) {
                    delay(250L)
                    continue
                }

                // Phase 1: Pre-buffer the next track silently before the crossfade window begins
                if (crossfadePreparedIndex != nextIndex || crossfadePreparedMediaId != nextItem.mediaId) {
                    xf.volume = 0f
                    xf.playWhenReady = false
                    xf.setMediaItem(nextItem)
                    xf.prepare()
                    crossfadePreparedIndex = nextIndex
                    crossfadePreparedMediaId = nextItem.mediaId
                    isCrossfadeBlending = false
                }

                // Phase 2: Inside the crossfade window — equal-power overlap fade
                if (remainingMs <= effectiveCrossfadeMs) {
                    if (!isCrossfadeBlending) {
                        isCrossfadeBlending = true
                        xf.volume = 0f
                        xf.seekTo(0L)
                        xf.playWhenReady = true
                    }
                    val progress = (1f - (remainingMs.toFloat() / effectiveCrossfadeMs.toFloat()))
                        .coerceIn(0f, 1f)
                    val angle = progress * Math.PI * 0.5
                    val outVol = cos(angle).toFloat().coerceIn(0f, 1f)
                    val inVol = sin(angle).toFloat().coerceIn(0f, 1f)
                    player.volume = outVol
                    xf.volume = inVol

                    // Phase 3: Seamless handoff onto primary player right before outgoing track ends
                    if (remainingMs <= 160L || progress >= 0.985f) {
                        val handoffPosMs = xf.currentPosition.coerceAtLeast(0L)
                        suppressCrossfadeAbortForHandoff = true
                        try {
                            xf.volume = 0f
                            xf.playWhenReady = false
                            xf.stop()
                            xf.clearMediaItems()
                            player.volume = 1f
                            player.seekTo(nextIndex, handoffPosMs)
                            player.playWhenReady = true
                        } finally {
                            isCrossfadeBlending = false
                            crossfadePreparedIndex = C.INDEX_UNSET
                            crossfadePreparedMediaId = null
                            suppressCrossfadeAbortForHandoff = false
                        }
                        delay(250L)
                        continue
                    }
                    delay(33L)
                } else {
                    delay(80L)
                }
            }
        }
    }

    private fun registerBluetoothAutoResumeCallback() {
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager = am
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    if (removedDevices.isNullOrEmpty()) return
                    val currentPreferredId = playerConnection.preferredAudioDeviceId.value
                    if (currentPreferredId != null && removedDevices.any { it.id == currentPreferredId }) {
                        serviceScope.launch {
                            applyPreferredAudioDevice(-1)
                        }
                    }
                }

                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    if (addedDevices.isNullOrEmpty()) return
                    if (!appPreferences.settings.value.autoResumeBluetooth) return
                    val hasBluetoothOutput = addedDevices.any { device ->
                        device.isSink && (
                            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                                    device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                                    ))
                            )
                    }
                    if (!hasBluetoothOutput) return
                    serviceScope.launch {
                        if (::player.isInitialized &&
                            player.mediaItemCount > 0 &&
                            !player.playWhenReady
                        ) {
                            if (player.playbackState == Player.STATE_IDLE ||
                                player.playbackState == Player.STATE_ENDED
                            ) {
                                player.prepare()
                            }
                            player.play()
                        }
                    }
                }
            }
            bluetoothDeviceCallback = callback
            am.registerAudioDeviceCallback(callback, null)
        }
    }

    override fun onDestroy() {
        gapPauseJob?.cancel()
        streamRecoveryJob?.cancel()
        abLoopMonitorJob?.cancel()
        sleepTimerJob?.cancel()
        crossfadeMonitorJob?.cancel()
        cancelActiveCrossfade()
        tenBandEqualizerProcessor.resetBeatEnergy()
        playerConnection.updateBeatIntensity(0f)
        runCatching { crossfadePlayer?.release() }
        crossfadePlayer = null
        bluetoothDeviceCallback?.let { cb ->
            runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
        }
        bluetoothDeviceCallback = null
        releaseAudioEffects()
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun ensurePlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(PLAYBACK_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    PLAYBACK_CHANNEL_ID,
                    getString(R.string.playback_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
                manager.createNotificationChannel(channel)
            }
        }
    }

    private data class WidgetAndNotifSnapshot(
        val videoId: String?,
        val title: String?,
        val artist: String?,
        val thumbnailUrl: String?,
        val isPlaying: Boolean,
        val isLiked: Boolean,
        val shuffleEnabled: Boolean,
        val repeatMode: Int
    )

    companion object {
        const val PLAYBACK_CHANNEL_ID = "ytm_playback_channel"
        const val ACTION_TOGGLE_LIKE = "com.amil.treblewave.action.TOGGLE_LIKE"
        const val ACTION_TOGGLE_SHUFFLE = "com.amil.treblewave.action.TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.amil.treblewave.action.CYCLE_REPEAT"
        const val ACTION_SET_PREFERRED_AUDIO_DEVICE = "com.amil.treblewave.action.SET_PREFERRED_AUDIO_DEVICE"
        const val EXTRA_AUDIO_DEVICE_ID = "extra_audio_device_id"

        const val ACTION_AB_LOOP_STEP = "com.amil.treblewave.action.AB_LOOP_STEP"
        const val ACTION_AB_LOOP_CLEAR = "com.amil.treblewave.action.AB_LOOP_CLEAR"

        const val ACTION_SLEEP_TIMER_SET_MS = "com.amil.treblewave.action.SLEEP_TIMER_SET_MS"
        const val ACTION_SLEEP_TIMER_END_OF_TRACK = "com.amil.treblewave.action.SLEEP_TIMER_END_OF_TRACK"
        const val ACTION_SLEEP_TIMER_SET_FADE = "com.amil.treblewave.action.SLEEP_TIMER_SET_FADE"
        const val ACTION_SLEEP_TIMER_CANCEL = "com.amil.treblewave.action.SLEEP_TIMER_CANCEL"
        const val EXTRA_SLEEP_DURATION_MS = "extra_sleep_duration_ms"
        const val EXTRA_SLEEP_SMOOTH_FADE = "extra_sleep_smooth_fade"

        const val ACTION_WIDGET_PLAY_PAUSE = "com.amil.treblewave.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.amil.treblewave.action.WIDGET_NEXT"
        const val ACTION_WIDGET_PREVIOUS = "com.amil.treblewave.action.WIDGET_PREVIOUS"

        private const val MAX_STREAM_RECOVERY_ATTEMPTS = 4
        private const val MIN_AB_LOOP_SPAN_MS = 1_500L
        private const val SLEEP_FADE_DURATION_MS = 25_000L

        private val COMMAND_TOGGLE_LIKE = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
        private val COMMAND_TOGGLE_SHUFFLE = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        private val COMMAND_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
        private val COMMAND_SET_PREFERRED_AUDIO_DEVICE = SessionCommand(ACTION_SET_PREFERRED_AUDIO_DEVICE, Bundle.EMPTY)
        private val COMMAND_AB_LOOP_STEP = SessionCommand(ACTION_AB_LOOP_STEP, Bundle.EMPTY)
        private val COMMAND_AB_LOOP_CLEAR = SessionCommand(ACTION_AB_LOOP_CLEAR, Bundle.EMPTY)
        private val COMMAND_SLEEP_TIMER_SET_MS = SessionCommand(ACTION_SLEEP_TIMER_SET_MS, Bundle.EMPTY)
        private val COMMAND_SLEEP_TIMER_END_OF_TRACK = SessionCommand(ACTION_SLEEP_TIMER_END_OF_TRACK, Bundle.EMPTY)
        private val COMMAND_SLEEP_TIMER_SET_FADE = SessionCommand(ACTION_SLEEP_TIMER_SET_FADE, Bundle.EMPTY)
        private val COMMAND_SLEEP_TIMER_CANCEL = SessionCommand(ACTION_SLEEP_TIMER_CANCEL, Bundle.EMPTY)
    }
}
