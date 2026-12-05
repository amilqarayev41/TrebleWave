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
 * Native Material 3 Home Screen Widget for TrebleWave.
 * Displays rounded high-res album artwork, track title, artist, and Previous / Play-Pause / Next
 * buttons synced live with [PlaybackService]. Tapping artwork or track info opens TrebleWave
 * directly into the expanded Now Playing screen.
 */
class TrebleWaveWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext as? YtmApplication ?: return
        val state = app.container.playerConnection.uiState.value
        val track = state.currentTrack
        updateWidgetsAsync(
            context = context.applicationContext,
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

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var lastArtworkKey: String? = null

        @Volatile
        private var lastRoundedBitmap: Bitmap? = null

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
            val component = ComponentName(appContext, TrebleWaveWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            updateWidgetsAsync(
                context = appContext,
                title = title,
                artist = artist,
                videoId = videoId,
                thumbnailUrl = thumbnailUrl,
                isPlaying = isPlaying,
                appWidgetIds = ids
            )
        }

        private fun updateWidgetsAsync(
            context: Context,
            title: String?,
            artist: String?,
            videoId: String?,
            thumbnailUrl: String?,
            isPlaying: Boolean,
            appWidgetIds: IntArray
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val artKey = "${videoId.orEmpty()}|${thumbnailUrl.orEmpty()}"
            val cachedBmp = if (artKey == lastArtworkKey && !videoId.isNullOrBlank()) {
                lastRoundedBitmap
            } else {
                null
            }

            // Apply instant text + play/pause + cached artwork update first
            val immediateViews = buildRemoteViews(
                context = context,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                roundedArtwork = cachedBmp
            )
            for (id in appWidgetIds) {
                manager.updateAppWidget(id, immediateViews)
            }

            // Load high-res artwork asynchronously if not already cached for this track
            if (cachedBmp == null && (!videoId.isNullOrBlank() || !thumbnailUrl.isNullOrBlank())) {
                widgetScope.launch {
                    val app = context.applicationContext as? YtmApplication ?: return@launch
                    val rawBmp = runCatching {
                        app.container.artworkLoader.loadArtwork(
                            videoId = videoId,
                            remoteUrl = thumbnailUrl,
                            requestedSize = 256
                        )
                    }.getOrNull() ?: return@launch

                    val rounded = createRoundedSquareBitmap(rawBmp, targetSizePx = 192, cornerRadiusPx = 36f)
                    lastArtworkKey = artKey
                    lastRoundedBitmap = rounded

                    val refreshedViews = buildRemoteViews(
                        context = context,
                        title = title,
                        artist = artist,
                        isPlaying = isPlaying,
                        roundedArtwork = rounded
                    )
                    val currentIds = manager.getAppWidgetIds(
                        ComponentName(context, TrebleWaveWidgetProvider::class.java)
                    )
                    for (id in currentIds) {
                        manager.updateAppWidget(id, refreshedViews)
                    }
                }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            title: String?,
            artist: String?,
            isPlaying: Boolean,
            roundedArtwork: Bitmap?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_treblewave)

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

            if (roundedArtwork != null) {
                views.setImageViewBitmap(R.id.widget_artwork, roundedArtwork)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_music_note)
            }

            // Tapping artwork or track text launches TrebleWave directly into Now Playing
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
            views.setOnClickPendingIntent(R.id.widget_artwork, openPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_text_container, openPendingIntent)

            // Transport controls broadcast through this provider -> PlaybackService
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

        private fun createRoundedSquareBitmap(
            source: Bitmap,
            targetSizePx: Int,
            cornerRadiusPx: Float
        ): Bitmap {
            val minSide = minOf(source.width, source.height).coerceAtLeast(1)
            val srcLeft = (source.width - minSide) / 2
            val srcTop = (source.height - minSide) / 2
            val srcRect = Rect(srcLeft, srcTop, srcLeft + minSide, srcTop + minSide)
            val dstRect = Rect(0, 0, targetSizePx, targetSizePx)
            val dstRectF = RectF(0f, 0f, targetSizePx.toFloat(), targetSizePx.toFloat())

            val output = Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawRoundRect(dstRectF, cornerRadiusPx, cornerRadiusPx, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(source, srcRect, dstRect, paint)
            return output
        }
    }
}
