package com.amil.treblewave.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.amil.treblewave.R
import com.amil.treblewave.YtmApplication

@OptIn(UnstableApi::class)
class OfflineDownloadService : DownloadService(
    FOREGROUND_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    DownloadUtil.DOWNLOAD_NOTIFICATION_CHANNEL_ID,
    R.string.download_channel_name,
    R.string.download_channel_description
) {
    override fun onCreate() {
        ensureDownloadNotificationChannel()
        super.onCreate()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureDownloadNotificationChannel()
        val action = intent?.action
        val shouldPromoteForeground = intent == null ||
            action == ACTION_ADD_DOWNLOAD ||
            action == ACTION_RESUME_DOWNLOADS ||
            action == ACTION_START_DOWNLOADS ||
            action == ACTION_RESTART_DOWNLOADS ||
            intent.getBooleanExtra(KEY_FOREGROUND, false)

        if (shouldPromoteForeground) {
            promoteToDataSyncForegroundSafely()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun getDownloadManager(): DownloadManager {
        return (application as YtmApplication).container.downloadUtil.downloadManager
    }

    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int
    ): Notification {
        ensureDownloadNotificationChannel()
        val helper = (application as YtmApplication).container.downloadUtil.downloadNotificationHelper
        return helper.buildProgressNotification(
            this,
            R.drawable.ic_music_note,
            null,
            null,
            downloads,
            notMetRequirements
        )
    }

    /**
     * Explicitly promotes this service with [ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC] on
     * Android 14/15+ (API 34+) and HyperOS/MIUI devices so the OS does not throttle or terminate
     * active download sockets mid-transfer. Any permission denial (e.g. denied `POST_NOTIFICATIONS`)
     * or background-start restriction is caught so active downloads are never interrupted.
     */
    private fun promoteToDataSyncForegroundSafely() {
        runCatching {
            val dm = getDownloadManager()
            val notification = getForegroundNotification(
                dm.currentDownloads.toMutableList(),
                dm.notMetRequirements
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            Log.w(TAG, "Non-fatal foreground promotion notice (continuing download): ${err.javaClass.simpleName}: ${err.message}")
        }
    }

    private fun ensureDownloadNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(DownloadUtil.DOWNLOAD_NOTIFICATION_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    DownloadUtil.DOWNLOAD_NOTIFICATION_CHANNEL_ID,
                    getString(R.string.download_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.download_channel_description)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val TAG = "OfflineDownloadService"
        private const val FOREGROUND_NOTIFICATION_ID = 2001
        private const val ACTION_START_DOWNLOADS =
            "androidx.media3.exoplayer.offline.downloadService.action.INIT"
        private const val ACTION_RESTART_DOWNLOADS =
            "androidx.media3.exoplayer.offline.downloadService.action.RESTART"
    }
}
