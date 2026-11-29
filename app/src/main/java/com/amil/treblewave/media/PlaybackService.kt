package com.amil.treblewave.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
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
import com.amil.treblewave.data.preferences.EqPreset
import com.amil.treblewave.data.preferences.UserSettings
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
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var playerConnection: PlayerConnection
    private lateinit var appPreferences: AppPreferences
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var fallbackEqualizer: Equalizer? = null
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var gapPauseJob: Job? = null
    private var audioManager: AudioManager? = null
    private var bluetoothDeviceCallback: AudioDeviceCallback? = null

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()

        val appContainer = (application as YtmApplication).container
        val downloadUtil = appContainer.downloadUtil
        val streamResolver = appContainer.streamResolver
        val artworkLoader = appContainer.artworkLoader
        appPreferences = appContainer.appPreferences
        playerConnection = appContainer.playerConnection

        setMediaNotificationProvider(TrebleWaveMediaNotificationProvider(this))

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

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(combinedDataSourceFactory))
            .build()

        // Apply initial audio preferences immediately
        val initialSettings = appPreferences.settings.value
        player.skipSilenceEnabled = initialSettings.skipSilence
        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId != 0) {
            onAudioSessionReady(player.audioSessionId, initialSettings)
        }

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                player.currentMediaItem?.mediaId?.let { videoId ->
                    streamResolver.invalidate(videoId)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    onAudioSessionReady(audioSessionId, appPreferences.settings.value)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    !appPreferences.settings.value.gaplessPlayback &&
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
                updateNotificationCustomButtons()
            }
        })

        // Observe live audio engine settings changes
        serviceScope.launch {
            appPreferences.settings.collect { settings ->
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

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val initialButtons = buildNotificationCustomButtons(
            shuffleEnabled = playerConnection.uiState.value.shuffleEnabled,
            repeatMode = player.repeatMode
        )

        mediaSession = MediaSession.Builder(this, player)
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
                        .add(COMMAND_TOGGLE_SHUFFLE)
                        .add(COMMAND_CYCLE_REPEAT)
                        .build()
                    val currentButtons = buildNotificationCustomButtons(
                        shuffleEnabled = playerConnection.uiState.value.shuffleEnabled,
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
            })
            .build()

        // Keep notification Shuffle & Repeat icons synced when toggled in-app or from notification
        serviceScope.launch {
            playerConnection.uiState
                .map { it.shuffleEnabled to it.repeatMode }
                .distinctUntilChanged()
                .collect { (shuffleEnabled, repeatMode) ->
                    mediaSession?.setMediaButtonPreferences(
                        buildNotificationCustomButtons(
                            shuffleEnabled = shuffleEnabled,
                            repeatMode = repeatMode
                        )
                    )
                }
        }
    }

    private fun updateNotificationCustomButtons() {
        val state = playerConnection.uiState.value
        val effectiveRepeatMode = if (::player.isInitialized) player.repeatMode else state.repeatMode
        mediaSession?.setMediaButtonPreferences(
            buildNotificationCustomButtons(
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = effectiveRepeatMode
            )
        )
    }

    private fun buildNotificationCustomButtons(
        shuffleEnabled: Boolean,
        repeatMode: Int
    ): List<CommandButton> {
        val shuffleButton = CommandButton.Builder(
            if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setSessionCommand(COMMAND_TOGGLE_SHUFFLE)
            .setDisplayName(if (shuffleEnabled) "Shuffle on" else "Shuffle off")
            .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build()

        val (repeatIcon, repeatLabel) = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to "Repeat one"
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to "Repeat all"
            else -> CommandButton.ICON_REPEAT_OFF to "Repeat off"
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setSessionCommand(COMMAND_CYCLE_REPEAT)
            .setDisplayName(repeatLabel)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build()

        // Custom action order: [0] Shuffle (left of Previous), [1] Repeat (right of Next)
        return listOf(shuffleButton, repeatButton)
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
            val shuffleButton = mediaButtonPreferences.firstOrNull {
                it.sessionCommand?.customAction == ACTION_TOGGLE_SHUFFLE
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
            // Shuffle | Skip to Previous | Play/Pause | Skip to Next | Repeat
            return ImmutableList.builder<CommandButton>().apply {
                if (shuffleButton != null) add(shuffleButton)
                addAll(transportButtons)
                if (repeatButton != null) add(repeatButton)
            }.build()
        }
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
            videoId.startsWith(com.amil.treblewave.domain.model.Track.LOCAL_TRACK_PREFIX)

        if (isLocalMedia) {
            val resolvedLocalUri = when {
                existingUri != null && (existingScheme == "content" || existingScheme == "file") -> existingUri
                videoId.startsWith(com.amil.treblewave.domain.model.Track.LOCAL_TRACK_PREFIX) -> {
                    val mediaStoreId = videoId
                        .removePrefix(com.amil.treblewave.domain.model.Track.LOCAL_TRACK_PREFIX)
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

        val updatedMetadata = item.mediaMetadata.buildUpon()
            .setArtworkUri(effectiveArtworkUri)
            .build()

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
            .setMediaMetadata(updatedMetadata)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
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

        // Fallback In-App Equalizer presets (only engaged when preset != Flat/Off)
        val eqPreset = EqPreset.fromIndex(settings.eqPresetIndex)
        if (eqPreset != EqPreset.OFF) {
            runCatching {
                val eq = fallbackEqualizer ?: Equalizer(0, sessionId).also {
                    fallbackEqualizer = it
                }
                val numBands = eq.numberOfBands.toInt()
                val levelRange = eq.bandLevelRange
                val minLevel = levelRange.getOrNull(0) ?: (-1500).toShort()
                val maxLevel = levelRange.getOrNull(1) ?: 1500.toShort()
                for (band in 0 until numBands) {
                    val presetIdx = if (numBands <= 1) 0 else {
                        ((band.toFloat() / (numBands - 1)) * (eqPreset.bandOffsetsMb.size - 1))
                            .toInt()
                            .coerceIn(0, eqPreset.bandOffsetsMb.lastIndex)
                    }
                    val targetMb = eqPreset.bandOffsetsMb[presetIdx]
                        .coerceIn(minLevel, maxLevel)
                    eq.setBandLevel(band.toShort(), targetMb)
                }
                eq.enabled = true
            }
        } else {
            runCatching { fallbackEqualizer?.enabled = false }
        }
    }

    private fun releaseAudioEffects() {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
        runCatching {
            fallbackEqualizer?.enabled = false
            fallbackEqualizer?.release()
        }
        fallbackEqualizer = null
        attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun registerBluetoothAutoResumeCallback() {
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager = am
            val callback = object : AudioDeviceCallback() {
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

    companion object {
        const val PLAYBACK_CHANNEL_ID = "ytm_playback_channel"
        const val ACTION_TOGGLE_SHUFFLE = "com.amil.treblewave.action.TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.amil.treblewave.action.CYCLE_REPEAT"

        private val COMMAND_TOGGLE_SHUFFLE = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        private val COMMAND_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
    }
}

