package com.ytm.client.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytm.client.data.repository.DownloadRepository
import com.ytm.client.data.repository.MusicRepository
import com.ytm.client.data.repository.TrackDownloadProgress
import com.ytm.client.domain.model.Track
import com.ytm.client.media.PlayerConnection
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val results: List<Track> = emptyList(),
    val errorMessage: String? = null,
    val hasSearched: Boolean = false
)

class SearchViewModel(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val playerConnection: PlayerConnection
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val playerState = playerConnection.uiState
    val downloadProgress: StateFlow<Map<String, TrackDownloadProgress>> =
        downloadRepository.downloadProgress

    private var searchJob: Job? = null

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, errorMessage = null) }
    }

    fun clearQuery() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                results = emptyList(),
                isLoading = false,
                errorMessage = null,
                hasSearched = false
            )
        }
    }

    fun performSearch() {
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.isEmpty()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    hasSearched = true
                )
            }

            val result = musicRepository.searchTracks(currentQuery)
            result.fold(
                onSuccess = { tracks ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            results = tracks,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.localizedMessage ?: "Search failed"
                        )
                    }
                }
            )
        }
    }

    fun onTrackSelected(track: Track) {
        val queue = _uiState.value.results.ifEmpty { listOf(track) }
        playerConnection.playTrack(track = track, queue = queue)
    }

    fun onToggleLike(track: Track) {
        viewModelScope.launch {
            musicRepository.toggleLike(track)
            _uiState.update { state ->
                state.copy(
                    results = state.results.map { item ->
                        if (item.videoId == track.videoId) {
                            item.copy(isLiked = !item.isLiked)
                        } else {
                            item
                        }
                    }
                )
            }
        }
    }

    fun onToggleDownload(track: Track) {
        downloadRepository.toggleDownload(track)
    }

    companion object {
        fun provideFactory(
            musicRepository: MusicRepository,
            downloadRepository: DownloadRepository,
            playerConnection: PlayerConnection
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SearchViewModel(
                    musicRepository = musicRepository,
                    downloadRepository = downloadRepository,
                    playerConnection = playerConnection
                ) as T
            }
        }
    }
}
