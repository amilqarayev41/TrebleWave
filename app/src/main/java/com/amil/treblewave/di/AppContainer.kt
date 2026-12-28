package com.amil.treblewave.di

import android.content.Context
import com.amil.treblewave.data.auth.AuthManager
import com.amil.treblewave.data.lastfm.LastFmAuthManager
import com.amil.treblewave.data.lastfm.LastFmClient
import com.amil.treblewave.data.lastfm.LastFmHomeRecommender
import com.amil.treblewave.data.lastfm.LastFmScrobbler
import com.amil.treblewave.data.local.OfflineLyricsStore
import com.amil.treblewave.data.local.YtmDatabase
import com.amil.treblewave.data.preferences.AppPreferences
import com.amil.treblewave.data.remote.AnimatedCoverFetcher
import com.amil.treblewave.data.remote.ArtistMediaFetcher
import com.amil.treblewave.data.remote.InnerTubeClient
import com.amil.treblewave.data.remote.LyricsFetcher
import com.amil.treblewave.data.remote.StreamResolver
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.ListeningStatsRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.spotify.SpotifyAuthManager
import com.amil.treblewave.data.spotify.SpotifyClient
import com.amil.treblewave.data.spotify.SpotifyTransferManager
import com.amil.treblewave.data.update.AppUpdateManager
import com.amil.treblewave.media.ArtworkLoader
import com.amil.treblewave.media.DownloadUtil
import com.amil.treblewave.media.PlayerConnection
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val appPreferences: AppPreferences by lazy {
        AppPreferences(appContext)
    }

    val okHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val database: YtmDatabase by lazy {
        YtmDatabase.build(appContext)
    }

    val authManager: AuthManager by lazy {
        AuthManager(appContext)
    }

    val spotifyAuthManager: SpotifyAuthManager by lazy {
        SpotifyAuthManager(appContext)
    }

    val spotifyClient: SpotifyClient by lazy {
        SpotifyClient(okHttpClient = okHttpClient)
    }

    val lastFmAuthManager: LastFmAuthManager by lazy {
        LastFmAuthManager(appContext)
    }

    val lastFmClient: LastFmClient by lazy {
        LastFmClient(okHttpClient = okHttpClient)
    }

    val lastFmHomeRecommender: LastFmHomeRecommender by lazy {
        LastFmHomeRecommender(
            lastFmClient = lastFmClient,
            innerTubeClient = innerTubeClient
        )
    }

    val innerTubeClient: InnerTubeClient by lazy {
        InnerTubeClient(
            okHttpClient = okHttpClient,
            authManager = authManager
        )
    }

    val streamResolver: StreamResolver by lazy {
        StreamResolver(
            context = appContext,
            innerTubeClient = innerTubeClient,
            appPreferences = appPreferences
        )
    }

    val lyricsFetcher: LyricsFetcher by lazy {
        LyricsFetcher(
            okHttpClient = okHttpClient,
            innerTubeClient = innerTubeClient
        )
    }

    val animatedCoverFetcher: AnimatedCoverFetcher by lazy {
        AnimatedCoverFetcher(
            context = appContext,
            okHttpClient = okHttpClient
        )
    }

    val artistMediaFetcher: ArtistMediaFetcher by lazy {
        ArtistMediaFetcher(
            context = appContext,
            okHttpClient = okHttpClient
        )
    }

    val offlineLyricsStore: OfflineLyricsStore by lazy {
        OfflineLyricsStore(appContext)
    }

    val artworkLoader: ArtworkLoader by lazy {
        ArtworkLoader(
            context = appContext,
            okHttpClient = okHttpClient,
            appPreferences = appPreferences
        )
    }

    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            context = appContext,
            innerTubeClient = innerTubeClient,
            authManager = authManager,
            trackDao = database.trackDao(),
            playlistDao = database.playlistDao(),
            artistDao = database.artistDao(),
            appPreferences = appPreferences,
            lyricsFetcher = lyricsFetcher,
            streamResolver = streamResolver,
            artworkLoader = artworkLoader,
            offlineLyricsStore = offlineLyricsStore,
            lastFmAuthManager = lastFmAuthManager,
            lastFmHomeRecommender = lastFmHomeRecommender,
            onAutoDownloadTracks = { tracks ->
                downloadRepository.downloadTracks(tracks)
            },
            onTrackLikeChanged = { track, liked ->
                lastFmScrobbler.onTrackLoveChanged(track, liked)
            }
        )
    }

    val spotifyTransferManager: SpotifyTransferManager by lazy {
        SpotifyTransferManager(
            spotifyClient = spotifyClient,
            spotifyAuthManager = spotifyAuthManager,
            musicRepository = musicRepository
        )
    }

    val downloadUtil: DownloadUtil by lazy {
        DownloadUtil(
            context = appContext,
            okHttpClient = okHttpClient,
            streamResolver = streamResolver,
            appPreferences = appPreferences
        )
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(
            context = appContext,
            downloadUtil = downloadUtil,
            artworkLoader = artworkLoader,
            streamResolver = streamResolver,
            trackDao = database.trackDao(),
            lyricsFetcher = lyricsFetcher,
            offlineLyricsStore = offlineLyricsStore,
            appPreferences = appPreferences
        )
    }

    val playerConnection: PlayerConnection by lazy {
        PlayerConnection(
            context = appContext,
            artworkLoader = artworkLoader,
            streamResolver = streamResolver,
            appPreferences = appPreferences,
            onTrackPlayed = { track ->
                musicRepository.recordRecentTrack(track)
            },
            onFetchRadioTracks = { seedTrack, excludeIds ->
                musicRepository.fetchRadioTracks(seedTrack, excludeIds).getOrDefault(emptyList())
            }
        )
    }

    val lastFmScrobbler: LastFmScrobbler by lazy {
        LastFmScrobbler(
            authManager = lastFmAuthManager,
            client = lastFmClient,
            playerConnection = playerConnection
        )
    }

    val listeningStatsRepository: ListeningStatsRepository by lazy {
        ListeningStatsRepository(
            context = appContext,
            statsDao = database.listeningStatsDao(),
            artistDao = database.artistDao(),
            playerConnection = playerConnection,
            okHttpClient = okHttpClient,
            artistMediaFetcher = artistMediaFetcher,
            youtubeArtistPhotoResolver = { artistName, artistId ->
                val cleanId = artistId?.removePrefix("MPLA")?.trim()?.takeIf { it.startsWith("UC") }
                val fromPage = if (cleanId != null) {
                    musicRepository.fetchArtistPage(artistId = cleanId).getOrNull()?.bannerUrl
                } else {
                    null
                }
                if (!fromPage.isNullOrBlank()) {
                    fromPage
                } else {
                    val searchRes = musicRepository.searchAll(
                        query = artistName,
                        filter = com.amil.treblewave.domain.model.SearchFilter.ARTISTS
                    ).getOrNull()?.artists.orEmpty()
                    val matched = searchRes.firstOrNull { it.name.equals(artistName, ignoreCase = true) }
                        ?: searchRes.firstOrNull { it.name.contains(artistName, ignoreCase = true) || artistName.contains(it.name, ignoreCase = true) }
                        ?: searchRes.firstOrNull()
                    matched?.thumbnailUrl?.takeIf { it.isNotBlank() }
                }
            }
        )
    }

    val appUpdateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            context = appContext,
            okHttpClient = okHttpClient
        )
    }
}
