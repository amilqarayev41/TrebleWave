package com.amil.treblewave.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.amil.treblewave.data.repository.DownloadRepository
import com.amil.treblewave.data.repository.MusicRepository
import com.amil.treblewave.data.repository.TrackDownloadProgress
import com.amil.treblewave.domain.model.DownloadState
import com.amil.treblewave.domain.model.Track
import com.amil.treblewave.media.PlayerConnection
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DownloadsViewModel(
    private val downloadRepository: DownloadRepository,
    private val musicRepository: MusicRepository,
    private val playerConnection: PlayerConnection
) : ViewModel() {

    val offlineTracks: StateFlow<List<Track>> = downloadRepository.observeOfflineTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> =
        downloadRepository.downloadProgress

    val cacheSizeBytes: StateFlow<Long> = downloadRepository.cacheSizeBytes

    val playerState = playerConnection.uiState

    fun playTrack(track: Track) {
        val playableQueue = offlineTracks.value
            .filter {
                val state = downloadProgress.value[it.videoId]?.state ?: it.downloadState
                state == DownloadState.DOWNLOADED
            }
            .ifEmpty { listOf(track) }
        playerConnection.playTrack(track = track, queue = playableQueue)
    }

    fun playAllOffline() {
        val playable = offlineTracks.value.filter {
            val state = downloadProgress.value[it.videoId]?.state ?: it.downloadState
            state == DownloadState.DOWNLOADED
        }
        val first = playable.firstOrNull() ?: return
        playerConnection.playTrack(track = first, queue = playable, preserveShuffle = false)
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            musicRepository.toggleLike(track)
        }
    }

    fun toggleDownload(track: Track) {
        downloadRepository.toggleDownload(track)
    }

    fun clearAllDownloads() {
        downloadRepository.removeAllDownloads(offlineTracks.value)
    }

    companion object {
        fun provideFactory(
            downloadRepository: DownloadRepository,
            musicRepository: MusicRepository,
            playerConnection: PlayerConnection
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DownloadsViewModel(
                    downloadRepository = downloadRepository,
                    musicRepository = musicRepository,
                    playerConnection = playerConnection
                ) as T
            }
        }
    }
}
