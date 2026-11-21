package com.ytm.client.di

import android.content.Context
import com.ytm.client.data.auth.AuthManager
import com.ytm.client.data.local.YtmDatabase
import com.ytm.client.data.remote.InnerTubeClient
import com.ytm.client.data.remote.StreamResolver
import com.ytm.client.data.repository.DownloadRepository
import com.ytm.client.data.repository.MusicRepository
import com.ytm.client.media.ArtworkLoader
import com.ytm.client.media.DownloadUtil
import com.ytm.client.media.PlayerConnection
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val database: YtmDatabase by lazy {
        YtmDatabase.build(appContext)
    }

    val authManager: AuthManager by lazy {
        AuthManager(appContext)
    }

    val innerTubeClient: InnerTubeClient by lazy {
        InnerTubeClient(
            okHttpClient = okHttpClient,
            authManager = authManager
        )
    }

    val streamResolver: StreamResolver by lazy {
        StreamResolver(innerTubeClient = innerTubeClient)
    }

    val artworkLoader: ArtworkLoader by lazy {
        ArtworkLoader(
            context = appContext,
            okHttpClient = okHttpClient
        )
    }

    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            innerTubeClient = innerTubeClient,
            authManager = authManager,
            trackDao = database.trackDao(),
            playlistDao = database.playlistDao()
        )
    }

    val downloadUtil: DownloadUtil by lazy {
        DownloadUtil(
            context = appContext,
            okHttpClient = okHttpClient,
            streamResolver = streamResolver
        )
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(
            context = appContext,
            downloadUtil = downloadUtil,
            artworkLoader = artworkLoader,
            trackDao = database.trackDao()
        )
    }

    val playerConnection: PlayerConnection by lazy {
        PlayerConnection(
            context = appContext,
            artworkLoader = artworkLoader
        )
    }
}
