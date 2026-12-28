package com.amil.treblewave.ui.components

import android.graphics.Matrix
import android.view.TextureView
import android.view.View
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
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

/**
 * Lightweight muted looping HLS video surface rendered via `TextureView` so Compose rounded
 * corners, `graphicsLayer` transforms, horizontal swipe peek, and bottom dissolve masks compose
 * seamlessly over the static HD cover fallback without ever requesting or ducking audio focus.
 *
 * Keeps `videoAlpha = 0f` until ALL readiness invariants hold:
 * 1. Valid decoded `VideoSize` (`width > 0 && height > 0`)
 * 2. Valid non-zero `TextureView` layout/surface bounds
 * 3. Deterministic center-crop `Matrix` (factoring in `pixelWidthHeightRatio`) applied to the view
 * 4. `onRenderedFirstFrame` fired for the active media item
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedCoverVideo(
    hlsUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    trackKey: String = hlsUrl,
    internalFadeEnabled: Boolean = true,
    onReadyChanged: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Mutable synchronous geometry holder so TextureView/ExoPlayer callbacks always read fresh
    // dimensions without waiting for a Compose recomposition pass.
    val geometry = remember {
        object {
            var videoWidth: Int = 0
            var videoHeight: Int = 0
            var pixelWidthHeightRatio: Float = 1f
            var viewWidth: Int = 0
            var viewHeight: Int = 0
            var appliedTrackMaxW: Int = 0
            var appliedTrackMaxH: Int = 0
            var textureView: TextureView? = null
            var layoutChangeListener: View.OnLayoutChangeListener? = null
        }
    }

    var hasRenderedFirstFrame by remember(trackKey, hlsUrl) { mutableStateOf(false) }
    var hasValidVideoSize by remember(trackKey, hlsUrl) { mutableStateOf(false) }
    var hasValidSurfaceBounds by remember { mutableStateOf(false) }
    var isTransformApplied by remember(trackKey, hlsUrl) { mutableStateOf(false) }
    var hasPlaybackError by remember(trackKey, hlsUrl) { mutableStateOf(false) }
    var isLifecycleStarted by remember { mutableStateOf(true) }

    val trackSelector: DefaultTrackSelector = remember(context) {
        DefaultTrackSelector(context.applicationContext).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .setMaxVideoSize(1440, 1920)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(false)
                .setForceHighestSupportedBitrate(true)
                .build()
        }
    }

    val exoPlayer: ExoPlayer = remember(context, trackSelector) {
        ExoPlayer.Builder(context.applicationContext)
            .setTrackSelector(trackSelector)
            .setAudioAttributes(AudioAttributes.DEFAULT, false)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                // Never let 24/30fps animated cover art force Android to drop a 120Hz/144Hz screen to 60Hz
                videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
                playWhenReady = true
            }
    }

    fun updateTrackSelectorForBounds(viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0) return
        // Quantize to 120px buckets so sheet-expansion layout frames don't re-trigger ABR selection
        val targetMaxW = (((viewW + 119) / 120) * 120).coerceIn(720, 1440)
        val targetMaxH = (((viewH + 119) / 120) * 120).coerceIn(720, 1920)
        if (targetMaxW == geometry.appliedTrackMaxW && targetMaxH == geometry.appliedTrackMaxH) {
            return
        }
        geometry.appliedTrackMaxW = targetMaxW
        geometry.appliedTrackMaxH = targetMaxH
        trackSelector.parameters = trackSelector.buildUponParameters()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .setMaxVideoSize(targetMaxW, targetMaxH)
            .setViewportSize(viewW.coerceAtLeast(360), viewH.coerceAtLeast(360), false)
            .setExceedVideoConstraintsIfNecessary(true)
            .setExceedRendererCapabilitiesIfNecessary(false)
            .setForceHighestSupportedBitrate(true)
            .build()
    }

    fun applyCenterCropTransform(
        tv: TextureView? = geometry.textureView,
        forcedViewW: Int = 0,
        forcedViewH: Int = 0
    ): Boolean {
        val view = tv ?: return false
        val viewW = (if (forcedViewW > 0) forcedViewW else view.width).coerceAtLeast(0)
        val viewH = (if (forcedViewH > 0) forcedViewH else view.height).coerceAtLeast(0)
        if (viewW > 0 && viewH > 0) {
            geometry.viewWidth = viewW
            geometry.viewHeight = viewH
            if (!hasValidSurfaceBounds) {
                hasValidSurfaceBounds = true
            }
            updateTrackSelectorForBounds(viewW, viewH)
        } else {
            return false
        }

        val vw = geometry.videoWidth
        val vh = geometry.videoHeight
        if (vw <= 0 || vh <= 0) return false

        val sar = geometry.pixelWidthHeightRatio
            .takeIf { it > 0f && it.isFinite() }
            ?: 1f
        val videoDisplayRatio = (vw.toFloat() * sar) / vh.toFloat()
        val viewRatio = viewW.toFloat() / viewH.toFloat()
        if (!videoDisplayRatio.isFinite() || videoDisplayRatio <= 0f || !viewRatio.isFinite() || viewRatio <= 0f) {
            return false
        }

        val scaleX: Float
        val scaleY: Float
        if (videoDisplayRatio > viewRatio) {
            scaleX = videoDisplayRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoDisplayRatio
        }

        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewW * 0.5f, viewH * 0.5f)
        }
        view.setTransform(matrix)
        view.invalidate()
        isTransformApplied = true
        return true
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width <= 0 || videoSize.height <= 0) return
                geometry.videoWidth = videoSize.width
                geometry.videoHeight = videoSize.height
                geometry.pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
                    .takeIf { it > 0f && it.isFinite() }
                    ?: 1f
                hasValidVideoSize = true
                applyCenterCropTransform()
            }

            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                if (width > 0 && height > 0) {
                    applyCenterCropTransform(forcedViewW = width, forcedViewH = height)
                }
            }

            override fun onRenderedFirstFrame() {
                // Re-verify decoded size and re-apply center-crop transform synchronously before
                // unlocking fade-in so frame 0 is never revealed with an identity/stretched matrix.
                if (geometry.videoWidth <= 0 || geometry.videoHeight <= 0) {
                    val liveSize = exoPlayer.videoSize
                    if (liveSize.width > 0 && liveSize.height > 0) {
                        geometry.videoWidth = liveSize.width
                        geometry.videoHeight = liveSize.height
                        geometry.pixelWidthHeightRatio = liveSize.pixelWidthHeightRatio
                            .takeIf { it > 0f && it.isFinite() }
                            ?: 1f
                        hasValidVideoSize = true
                    }
                }
                applyCenterCropTransform()
                hasRenderedFirstFrame = true
                hasPlaybackError = false
            }

            override fun onPlayerError(error: PlaybackException) {
                hasPlaybackError = true
                hasRenderedFirstFrame = false
                isTransformApplied = false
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
            geometry.textureView?.let { tv ->
                geometry.layoutChangeListener?.let { listener ->
                    tv.removeOnLayoutChangeListener(listener)
                }
                exoPlayer.clearVideoTextureView(tv)
            }
            geometry.layoutChangeListener = null
            geometry.textureView = null
            exoPlayer.release()
        }
    }

    LaunchedEffect(trackKey, hlsUrl) {
        // Hard-reset all readiness & geometry flags before loading the new animated artwork URL
        // so the static cover stays visible until the new stream's transform & first frame are ready.
        hasRenderedFirstFrame = false
        hasValidVideoSize = false
        isTransformApplied = false
        hasPlaybackError = false
        geometry.videoWidth = 0
        geometry.videoHeight = 0
        geometry.pixelWidthHeightRatio = 1f

        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaItem(MediaItem.fromUri(hlsUrl))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = isPlaying && isLifecycleStarted
    }

    LaunchedEffect(isPlaying, isLifecycleStarted) {
        exoPlayer.playWhenReady = isPlaying && isLifecycleStarted
    }

    val isReadyToReveal = !hasPlaybackError &&
        hasRenderedFirstFrame &&
        hasValidVideoSize &&
        hasValidSurfaceBounds &&
        isTransformApplied

    LaunchedEffect(isReadyToReveal) {
        onReadyChanged?.invoke(isReadyToReveal)
    }

    DisposableEffect(trackKey, hlsUrl) {
        onDispose {
            onReadyChanged?.invoke(false)
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isReadyToReveal) 1f else 0f,
        animationSpec = tween(durationMillis = if (isReadyToReveal && internalFadeEnabled) 320 else 0),
        label = "animated_cover_fade"
    )

    if (!hasPlaybackError) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    geometry.textureView = this
                    val layoutListener = View.OnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                        val w = right - left
                        val h = bottom - top
                        if (w > 0 && h > 0) {
                            applyCenterCropTransform(v as? TextureView, forcedViewW = w, forcedViewH = h)
                        }
                    }
                    geometry.layoutChangeListener = layoutListener
                    addOnLayoutChangeListener(layoutListener)
                    // Attach TextureView to ExoPlayer (ExoPlayer installs its own SurfaceTextureListener
                    // and forwards surface availability/size changes to Player.Listener.onSurfaceSizeChanged).
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { tv ->
                geometry.textureView = tv
                if (tv.width > 0 && tv.height > 0) {
                    applyCenterCropTransform(tv, forcedViewW = tv.width, forcedViewH = tv.height)
                }
            },
            modifier = modifier.graphicsLayer { alpha = videoAlpha }
        )
    }
}
