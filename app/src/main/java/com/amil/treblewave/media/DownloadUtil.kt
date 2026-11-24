package com.amil.treblewave.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.amil.treblewave.data.remote.StreamResolver
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class DownloadUtil(
    context: Context,
    okHttpClient: OkHttpClient,
    private val streamResolver: StreamResolver
) {
    private val appContext = context.applicationContext

    @Volatile
    var onStreamAccessedCallback: (() -> Unit)? = null

    val databaseProvider: DatabaseProvider by lazy {
        StandaloneDatabaseProvider(appContext)
    }

    /**
     * Persistent cache for downloaded and streamed audio tracks, keyed by `videoId`.
     * Uses [NoOpCacheEvictor] so offline downloads and cached streams persist across app restarts.
     */
    val downloadCache: SimpleCache by lazy {
        val cacheDir = File(appContext.filesDir, "ytm_audio_cache")
        SimpleCache(cacheDir, NoOpCacheEvictor(), databaseProvider)
    }

    /**
     * Returns all track `videoId`s (including original OMV IDs mapped to ATV cache keys)
     * that currently have at least [MIN_CACHED_STREAM_BYTES] stored in [downloadCache].
     */
    fun getCachedStreamVideoIds(): Set<String> {
        return runCatching {
            val keys = downloadCache.keys.toList()
            val matchedIds = mutableSetOf<String>()
            for (key in keys) {
                val cachedBytes = downloadCache.getCachedBytes(key, 0L, C.LENGTH_UNSET.toLong())
                if (cachedBytes >= MIN_CACHED_STREAM_BYTES) {
                    matchedIds.addAll(streamResolver.getMatchingVideoIdsForCacheKey(key))
                }
            }
            matchedIds
        }.getOrDefault(emptySet())
    }

    private val cacheKeyFactory = CacheKeyFactory { dataSpec: DataSpec ->
        val rawKey = dataSpec.key
            ?: dataSpec.uri.lastPathSegment
            ?: dataSpec.uri.toString()
        if (dataSpec.uri.host == YTM_VIDEO_HOST || rawKey.startsWith(StreamResolver.RAW_VIDEO_CACHE_PREFIX)) {
            val cleanId = rawKey.removePrefix(StreamResolver.RAW_VIDEO_CACHE_PREFIX)
            "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$cleanId"
        } else {
            streamResolver.getEffectiveCacheKey(rawKey)
        }
    }

    private val okHttpDataSourceFactory: DataSource.Factory by lazy {
        OkHttpDataSource.Factory(okHttpClient)
    }

    /**
     * Resolves `ytm://track/<videoId>` and `ytm://video/<videoId>` URIs into real adaptive audio
     * stream URLs right before network opens.
     */
    val resolvingUpstreamDataSourceFactory: DataSource.Factory by lazy {
        ResolvingDataSource.Factory(
            okHttpDataSourceFactory,
            object : ResolvingDataSource.Resolver {
                override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                    val isExplicitVideo = isExplicitVideoRequest(dataSpec)
                    val videoId = extractVideoId(dataSpec)
                        ?: throw IOException("Missing videoId in DataSpec: ${dataSpec.uri}")

                    val streamInfo = runBlocking {
                        streamResolver.resolveAudioStream(
                            videoId = videoId,
                            allowAtvReplacement = !isExplicitVideo
                        ).getOrElse { error ->
                            throw IOException(
                                "Stream resolution failed for $videoId: ${error.message}",
                                error
                            )
                        }
                    }

                    onStreamAccessedCallback?.invoke()

                    val resolvedCacheKey = if (isExplicitVideo) {
                        "${StreamResolver.RAW_VIDEO_CACHE_PREFIX}$videoId"
                    } else {
                        streamInfo.videoId
                    }

                    return dataSpec.buildUpon()
                        .setUri(Uri.parse(streamInfo.streamUrl))
                        .setKey(resolvedCacheKey)
                        .setHttpRequestHeaders(
                            mapOf("User-Agent" to streamInfo.userAgent)
                        )
                        .build()
                }

                override fun resolveReportedUri(uri: Uri): Uri {
                    // Do not report transient googlevideo redirect URIs back to CacheDataSource
                    return uri
                }
            }
        )
    }

    /**
     * Primary [DataSource.Factory] used by ExoPlayer.
     * Checks [downloadCache] by `videoId` first (allowing 100% offline playback of cached tracks)
     * and falls back to [resolvingUpstreamDataSourceFactory] when streaming online.
     */
    val mediaDataSourceFactory: DataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(downloadCache)
            .setCacheKeyFactory(cacheKeyFactory)
            .setUpstreamDataSourceFactory(resolvingUpstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    val downloadNotificationHelper: DownloadNotificationHelper by lazy {
        DownloadNotificationHelper(appContext, DOWNLOAD_NOTIFICATION_CHANNEL_ID)
    }

    val downloadManager: DownloadManager by lazy {
        DownloadManager(
            appContext,
            databaseProvider,
            downloadCache,
            resolvingUpstreamDataSourceFactory,
            Executors.newFixedThreadPool(2)
        ).apply {
            maxParallelDownloads = 2
        }
    }

    private fun isExplicitVideoRequest(dataSpec: DataSpec): Boolean {
        if (dataSpec.uri.scheme == YTM_URI_SCHEME && dataSpec.uri.host == YTM_VIDEO_HOST) {
            return true
        }
        return dataSpec.key?.startsWith(StreamResolver.RAW_VIDEO_CACHE_PREFIX) == true
    }

    private fun extractVideoId(dataSpec: DataSpec): String? {
        dataSpec.key
            ?.removePrefix(StreamResolver.RAW_VIDEO_CACHE_PREFIX)
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        if (dataSpec.uri.scheme == YTM_URI_SCHEME) {
            return dataSpec.uri.lastPathSegment
                ?.removePrefix(StreamResolver.RAW_VIDEO_CACHE_PREFIX)
                ?.takeIf { it.isNotBlank() }
        }
        return null
    }

    companion object {
        const val YTM_URI_SCHEME = "ytm"
        const val YTM_TRACK_HOST = "track"
        const val YTM_VIDEO_HOST = "video"
        const val DOWNLOAD_NOTIFICATION_CHANNEL_ID = "ytm_download_channel"
        private const val MIN_CACHED_STREAM_BYTES = 32 * 1024L // 32 KB minimum to count as cached audio

        fun buildTrackUri(videoId: String): Uri =
            Uri.parse("$YTM_URI_SCHEME://$YTM_TRACK_HOST/$videoId")

        fun buildVideoUri(videoId: String): Uri =
            Uri.parse("$YTM_URI_SCHEME://$YTM_VIDEO_HOST/$videoId")
    }
}
