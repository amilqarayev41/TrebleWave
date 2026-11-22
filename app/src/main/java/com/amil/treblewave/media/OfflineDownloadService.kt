package com.amil.treblewave.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.annotation.OptIn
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
        private const val FOREGROUND_NOTIFICATION_ID = 2001
    }
}
