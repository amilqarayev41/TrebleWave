package com.amil.treblewave.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Lightweight muted looping HLS video surface rendered via `TextureView` so Compose rounded
 * corners, `graphicsLayer` transforms, horizontal swipe peek, and bottom dissolve masks compose
 * seamlessly over the static HD cover fallback without ever requesting or ducking audio focus.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedCoverVideo(
    hlsUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasRenderedFirstFrame by remember(hlsUrl) { mutableStateOf(false) }
    var hasPlaybackError by remember(hlsUrl) { mutableStateOf(false) }
    var isLifecycleStarted by remember { mutableStateOf(true) }
    var videoWidth by remember(hlsUrl) { mutableStateOf(0) }
    var videoHeight by remember(hlsUrl) { mutableStateOf(0) }

    val exoPlayer: ExoPlayer = remember(context) {
        ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(AudioAttributes.DEFAULT, false)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                playWhenReady = true
            }
    }

    val textureViewRef = remember { arrayOfNulls<TextureView>(1) }

    fun applyCenterCropTransform(tv: TextureView?, vw: Int, vh: Int) {
        if (tv == null || vw <= 0 || vh <= 0) return
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        val videoRatio = vw.toFloat() / vh.toFloat()
        val viewRatio = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        }
        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        }
        tv.setTransform(matrix)
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                hasPlaybackError = false
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoWidth = videoSize.width
                videoHeight = videoSize.height
                applyCenterCropTransform(textureViewRef[0], videoSize.width, videoSize.height)
            }

            override fun onPlayerError(error: PlaybackException) {
                hasPlaybackError = true
                hasRenderedFirstFrame = false
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isLifecycleStarted = true
                Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
                else -> Unit
            }
        }
        exoPlayer.addListener(playerListener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(playerListener)
            exoPlayer.clearVideoTextureView(textureViewRef[0])
            exoPlayer.release()
        }
    }

    LaunchedEffect(hlsUrl) {
        hasRenderedFirstFrame = false
        hasPlaybackError = false
        exoPlayer.stop()
        exoPlayer.setMediaItem(MediaItem.fromUri(hlsUrl))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = isPlaying && isLifecycleStarted
    }

    LaunchedEffect(isPlaying, isLifecycleStarted) {
        exoPlayer.playWhenReady = isPlaying && isLifecycleStarted
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (hasRenderedFirstFrame && !hasPlaybackError) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "animated_cover_fade"
    )

    if (!hasPlaybackError) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    textureViewRef[0] = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            applyCenterCropTransform(this@apply, videoWidth, videoHeight)
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            applyCenterCropTransform(this@apply, videoWidth, videoHeight)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { tv ->
                textureViewRef[0] = tv
                applyCenterCropTransform(tv, videoWidth, videoHeight)
            },
            modifier = modifier.graphicsLayer { alpha = videoAlpha }
        )
    }
}
