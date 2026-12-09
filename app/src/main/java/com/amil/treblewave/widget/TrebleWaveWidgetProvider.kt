package com.amil.treblewave.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.widget.RemoteViews
import com.amil.treblewave.MainActivity
import com.amil.treblewave.R
import com.amil.treblewave.YtmApplication
import com.amil.treblewave.media.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared base & 4×1 Pill Home Screen Widget for TrebleWave.
 * All three widget sizes (4×1 pill, 2×2 full-art square, 4×2 full-art wide card) share
 * centralized HD artwork caching, transport control broadcasts, and live updates from [PlaybackService].
 */
open class TrebleWaveWidgetProvider : AppWidgetProvider() {

    protected open val widgetVariant: WidgetVariant
        get() = WidgetVariant.PILL_4X1

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext as? YtmApplication ?: return
        val state = app.container.playerConnection.uiState.value
        val track = state.currentTrack
        updateVariantAsync(
            context = context.applicationContext,
            variant = widgetVariant,
            title = track?.title,
            artist = track?.cleanArtist,
            videoId = track?.videoId,
            thumbnailUrl = track?.thumbnailUrl,
            isPlaying = state.isPlaying,
            appWidgetIds = appWidgetIds
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == PlaybackService.ACTION_WIDGET_PLAY_PAUSE ||
            action == PlaybackService.ACTION_WIDGET_NEXT ||
            action == PlaybackService.ACTION_WIDGET_PREVIOUS
        ) {
            val serviceIntent = Intent(context.applicationContext, PlaybackService::class.java).apply {
                this.action = action
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.applicationContext.startForegroundService(serviceIntent)
                } else {
                    context.applicationContext.startService(serviceIntent)
                }
            }.onFailure {
                runCatching { context.applicationContext.startService(serviceIntent) }
            }
        }
    }

    enum class WidgetVariant(
        val layoutResId: Int,
        val providerClass: Class<out AppWidgetProvider>
    ) {
        PILL_4X1(R.layout.widget_treblewave, TrebleWaveWidgetProvider::class.java),
        SQUARE_2X2(R.layout.widget_treblewave_2x2, TrebleWaveWidget2x2Provider::class.java),
        WIDE_4X2(R.layout.widget_treblewave_4x2, TrebleWaveWidget4x2Provider::class.java)
    }

    private data class CachedWidgetArtworks(
        val key: String,
        val art4x1: Bitmap,
        val art2x2: Bitmap,
        val art4x2: Bitmap
    ) {
        fun forVariant(variant: WidgetVariant): Bitmap = when (variant) {
            WidgetVariant.PILL_4X1 -> art4x1
            WidgetVariant.SQUARE_2X2 -> art2x2
            WidgetVariant.WIDE_4X2 -> art4x2
        }
    }

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var cachedArtworks: CachedWidgetArtworks? = null

        fun updateAllWidgets(
            context: Context,
            title: String?,
            artist: String?,
            videoId: String?,
            thumbnailUrl: String?,
            isPlaying: Boolean
        ) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val activeVariants = WidgetVariant.entries.mapNotNull { variant ->
                val ids = manager.getAppWidgetIds(ComponentName(appContext, variant.providerClass))
                if (ids.isEmpty()) null else (variant to ids)
            }
            if (activeVariants.isEmpty()) return

            val artKey = "${videoId.orEmpty()}|${thumbnailUrl.orEmpty()}"
            val existingArt = cachedArtworks?.takeIf { it.key == artKey && !videoId.isNullOrBlank() }

            // 1. Push immediate metadata + play/pause + cached HD art across all active widgets
            for ((variant, ids) in activeVariants) {
                val immediateViews = buildRemoteViews(
                    context = appContext,
                    variant = variant,
                    title = title,
                    artist = artist,
                    isPlaying = isPlaying,
                    artworkBitmap = existingArt?.forVariant(variant)
                )
                for (id in ids) {
                    manager.updateAppWidget(id, immediateViews)
                }
            }

            // 2. Load full HD 1080px artwork asynchronously if not cached for this track yet
            if (existingArt == null && (!videoId.isNullOrBlank() || !thumbnailUrl.isNullOrBlank())) {
                widgetScope.launch {
                    val app = appContext as? YtmApplication ?: return@launch
                    val rawBmp = runCatching {
                        app.container.artworkLoader.loadBitmapForTrack(
                            videoId = videoId,
                            remoteUrl = thumbnailUrl,
                            size = 1080
                        )
                    }.getOrNull() ?: return@launch

                    val prepared = buildCachedArtworks(artKey, rawBmp)
                    cachedArtworks = prepared

                    for (variant in WidgetVariant.entries) {
                        val currentIds = manager.getAppWidgetIds(ComponentName(appContext, variant.providerClass))
                        if (currentIds.isEmpty()) continue
                        val refreshedViews = buildRemoteViews(
                            context = appContext,
                            variant = variant,
                            title = title,
                            artist = artist,
                            isPlaying = isPlaying,
                            artworkBitmap = prepared.forVariant(variant)
                        )
                        for (id in currentIds) {
                            manager.updateAppWidget(id, refreshedViews)
                        }
                    }
                }
            }
        }

        private fun updateVariantAsync(
            context: Context,
            variant: WidgetVariant,
            title: String?,
            artist: String?,
            videoId: String?,
            thumbnailUrl: String?,
            isPlaying: Boolean,
            appWidgetIds: IntArray
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val artKey = "${videoId.orEmpty()}|${thumbnailUrl.orEmpty()}"
            val existingArt = cachedArtworks?.takeIf { it.key == artKey && !videoId.isNullOrBlank() }

            val immediateViews = buildRemoteViews(
                context = context,
                variant = variant,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                artworkBitmap = existingArt?.forVariant(variant)
            )
            for (id in appWidgetIds) {
                manager.updateAppWidget(id, immediateViews)
            }

            if (existingArt == null && (!videoId.isNullOrBlank() || !thumbnailUrl.isNullOrBlank())) {
                widgetScope.launch {
                    val app = context.applicationContext as? YtmApplication ?: return@launch
                    val rawBmp = runCatching {
                        app.container.artworkLoader.loadBitmapForTrack(
                            videoId = videoId,
                            remoteUrl = thumbnailUrl,
                            size = 1080
                        )
                    }.getOrNull() ?: return@launch

                    val prepared = buildCachedArtworks(artKey, rawBmp)
                    cachedArtworks = prepared

                    val refreshedViews = buildRemoteViews(
                        context = context,
                        variant = variant,
                        title = title,
                        artist = artist,
                        isPlaying = isPlaying,
                        artworkBitmap = prepared.forVariant(variant)
                    )
                    val currentIds = manager.getAppWidgetIds(ComponentName(context, variant.providerClass))
                    for (id in currentIds) {
                        manager.updateAppWidget(id, refreshedViews)
                    }
                }
            }
        }

        private fun buildCachedArtworks(artKey: String, source: Bitmap): CachedWidgetArtworks {
            val useHardwareOutlineClip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val art4x1 = createCenterCroppedBitmap(
                source = source,
                targetWidthPx = 220,
                targetHeightPx = 220,
                cornerRadiusPx = 44f
            )
            val art2x2 = createCenterCroppedBitmap(
                source = source,
                targetWidthPx = 512,
                targetHeightPx = 512,
                cornerRadiusPx = if (useHardwareOutlineClip) 0f else 64f
            )
            val art4x2 = createCenterCroppedBitmap(
                source = source,
                targetWidthPx = 720,
                targetHeightPx = 360,
                cornerRadiusPx = if (useHardwareOutlineClip) 0f else 52f
            )
            return CachedWidgetArtworks(
                key = artKey,
                art4x1 = art4x1,
                art2x2 = art2x2,
                art4x2 = art4x2
            )
        }

        private fun buildRemoteViews(
            context: Context,
            variant: WidgetVariant,
            title: String?,
            artist: String?,
            isPlaying: Boolean,
            artworkBitmap: Bitmap?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, variant.layoutResId)

            views.setTextViewText(
                R.id.widget_title,
                title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.widget_idle_title)
            )
            views.setTextViewText(
                R.id.widget_artist,
                artist?.takeIf { it.isNotBlank() } ?: context.getString(R.string.widget_idle_subtitle)
            )
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            if (artworkBitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, artworkBitmap)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_music_note)
            }

            // Tapping anywhere on the widget background, artwork, or track info opens Now Playing
            val openNowPlayingIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                1001,
                openNowPlayingIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_artwork, openPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_text_container, openPendingIntent)

            // Transport controls broadcast through TrebleWaveWidgetProvider -> PlaybackService
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                buildActionPendingIntent(context, PlaybackService.ACTION_WIDGET_PREVIOUS, 1002)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                buildActionPendingIntent(context, PlaybackService.ACTION_WIDGET_PLAY_PAUSE, 1003)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                buildActionPendingIntent(context, PlaybackService.ACTION_WIDGET_NEXT, 1004)
            )

            return views
        }

        private fun buildActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, TrebleWaveWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun createCenterCroppedBitmap(
            source: Bitmap,
            targetWidthPx: Int,
            targetHeightPx: Int,
            cornerRadiusPx: Float
        ): Bitmap {
            val srcW = source.width.coerceAtLeast(1)
            val srcH = source.height.coerceAtLeast(1)
            val targetAspect = targetWidthPx.toFloat() / targetHeightPx.toFloat()
            val srcAspect = srcW.toFloat() / srcH.toFloat()

            val srcRect = if (srcAspect > targetAspect) {
                val cropW = (srcH * targetAspect).toInt().coerceIn(1, srcW)
                val left = (srcW - cropW) / 2
                Rect(left, 0, left + cropW, srcH)
            } else {
                val cropH = (srcW / targetAspect).toInt().coerceIn(1, srcH)
                val top = (srcH - cropH) / 2
                Rect(0, top, srcW, top + cropH)
            }

            val dstRect = Rect(0, 0, targetWidthPx, targetHeightPx)
            val output = Bitmap.createBitmap(targetWidthPx, targetHeightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            if (cornerRadiusPx > 0f) {
                val dstRectF = RectF(0f, 0f, targetWidthPx.toFloat(), targetHeightPx.toFloat())
                canvas.drawRoundRect(dstRectF, cornerRadiusPx, cornerRadiusPx, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(source, srcRect, dstRect, paint)
            return output
        }
    }
}

/**
 * 2×2 Full-Cover Square Home Screen Widget for TrebleWave.
 */
class TrebleWaveWidget2x2Provider : TrebleWaveWidgetProvider() {
    override val widgetVariant: WidgetVariant
        get() = WidgetVariant.SQUARE_2X2
}

/**
 * 4×2 Full-Cover Wide Card Home Screen Widget for TrebleWave.
 */
class TrebleWaveWidget4x2Provider : TrebleWaveWidgetProvider() {
    override val widgetVariant: WidgetVariant
        get() = WidgetVariant.WIDE_4X2
}
