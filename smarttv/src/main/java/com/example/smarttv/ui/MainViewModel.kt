package com.example.smarttv.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smarttv.data.SearchRepository
import com.example.smarttv.model.PlaybackInfo
import com.example.smarttv.model.VideoItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class Screen {
    object Home : Screen()
    object Search : Screen()
    object Trending : Screen()
    object Categories : Screen()
    object Settings : Screen()
    data class Player(val video: VideoItem) : Screen()
}

data class UiState(
    val currentScreen: Screen = Screen.Home,
    val searchQuery: String = "",
    val platformFilter: String = "Все",
    val categoryFilter: String = "Главная",
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedVideo: VideoItem? = null,
    val playbackInfo: PlaybackInfo? = null,
    val isResolvingStream: Boolean = false,
    val streamErrorMessage: String? = null
)

class MainViewModel(
    private val repository: SearchRepository = SearchRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        loadHomeFeed()
    }

    fun navigateTo(screen: Screen) {
        _uiState.update { it.copy(currentScreen = screen) }
        when (screen) {
            is Screen.Home -> loadHomeFeed()
            is Screen.Trending -> loadCategory("Тренды 2025")
            is Screen.Search -> {
                if (_uiState.value.videos.isEmpty()) {
                    loadHomeFeed()
                }
            }
            is Screen.Player -> playVideo(screen.video)
            else -> {}
        }
    }

    fun selectPlatformFilter(platform: String) {
        _uiState.update { it.copy(platformFilter = platform) }
        loadCurrentQuery()
    }

    fun selectCategoryFilter(category: String) {
        _uiState.update { it.copy(categoryFilter = category) }
        val query = if (category == "Главная") "новые видео 2025" else "$category 2025"
        loadQuery(query)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) {
                performSearch(query)
            } else {
                loadHomeFeed()
            }
        }
    }

    fun performSearch(query: String = _uiState.value.searchQuery) {
        if (query.isBlank()) return
        loadQuery(query)
    }

    private fun loadHomeFeed() {
        val categoryQuery = when (_uiState.value.categoryFilter) {
            "Главная" -> "новые видео 2025"
            else -> "${_uiState.value.categoryFilter} 2025"
        }
        loadQuery(categoryQuery)
    }

    private fun loadCategory(category: String) {
        loadQuery(category)
    }

    private fun loadCurrentQuery() {
        val q = _uiState.value.searchQuery.ifBlank {
            if (_uiState.value.categoryFilter == "Главная") "новые видео 2025"
            else "${_uiState.value.categoryFilter} 2025"
        }
        loadQuery(q)
    }

    private fun loadQuery(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val results = repository.searchVideos(
                    query = query,
                    platform = _uiState.value.platformFilter
                )
                _uiState.update {
                    it.copy(
                        videos = results,
                        isLoading = false,
                        errorMessage = if (results.isEmpty()) "Ничего не найдено по запросу \"$query\"" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Ошибка загрузки: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun playVideo(video: VideoItem) {
        _uiState.update {
            it.copy(
                currentScreen = Screen.Player(video),
                selectedVideo = video,
                isResolvingStream = true,
                streamErrorMessage = null,
                playbackInfo = null
            )
        }
        viewModelScope.launch {
            try {
                val info = repository.resolvePlaybackStream(video)
                _uiState.update {
                    it.copy(
                        isResolvingStream = false,
                        playbackInfo = info
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isResolvingStream = false,
                        streamErrorMessage = "Не удалось воспроизвести поток: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun closePlayer() {
        _uiState.update {
            it.copy(
                currentScreen = Screen.Home,
                selectedVideo = null,
                playbackInfo = null,
                isResolvingStream = false,
                streamErrorMessage = null
            )
        }
    }
}
