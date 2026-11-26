package com.amil.treblewave.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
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
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.amil.treblewave.MainActivity
import com.amil.treblewave.R
import com.amil.treblewave.YtmApplication

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()

        val appContainer = (application as YtmApplication).container
        val downloadUtil = appContainer.downloadUtil
        val streamResolver = appContainer.streamResolver
        val artworkLoader = appContainer.artworkLoader

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(PLAYBACK_CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_music_note)
            }
        setMediaNotificationProvider(notificationProvider)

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

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                player.currentMediaItem?.mediaId?.let { videoId ->
                    streamResolver.invalidate(videoId)
                }
            }
        })

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(artworkLoader)
            .setCallback(object : MediaSession.Callback {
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

    override fun onDestroy() {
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
    }
}
