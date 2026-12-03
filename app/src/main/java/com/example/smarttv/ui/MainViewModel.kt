package com.example.smarttv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smarttv.data.FavoritesManager
import com.example.smarttv.data.SearchRepository
import com.example.smarttv.data.WatchHistoryManager
import com.example.smarttv.model.PlaybackInfo
import com.example.smarttv.model.VideoItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.ArrayDeque

sealed class Screen {
    object Home : Screen()
    object Search : Screen()
    object Favorites : Screen()
    object History : Screen()
    object Settings : Screen()
    data class Player(val video: VideoItem) : Screen()
}

data class UiState(
    val currentScreen: Screen = Screen.Home,
    val searchQuery: String = "",
    val platformFilter: String = "Все",
    val categoryFilter: String = "Главная",
    val videos: List<VideoItem> = emptyList(),
    val favorites: List<VideoItem> = emptyList(),
    val history: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedVideo: VideoItem? = null,
    val playbackInfo: PlaybackInfo? = null,
    val isResolvingStream: Boolean = false,
    val streamErrorMessage: String? = null
) {
    fun isFavorite(video: VideoItem): Boolean {
        return favorites.any { it.stableKey() == video.stableKey() }
    }
}

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: SearchRepository = SearchRepository()
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private val screenHistory = ArrayDeque<Screen>()

    init {
        loadFavorites()
        loadHistory()
        loadHomeFeed()
    }

    fun loadFavorites() {
        val favs = FavoritesManager.getFavorites(getApplication())
        _uiState.update { it.copy(favorites = favs) }
    }

    fun loadHistory() {
        val hist = WatchHistoryManager.getHistoryVideos(getApplication())
        _uiState.update { it.copy(history = hist) }
    }

    fun toggleFavorite(video: VideoItem): Boolean {
        val isFav = FavoritesManager.toggleFavorite(getApplication(), video)
        loadFavorites()
        return isFav
    }

    fun removeFromHistory(video: VideoItem) {
        WatchHistoryManager.removeFromHistory(getApplication(), video)
        loadHistory()
    }

    fun clearHistory() {
        WatchHistoryManager.clearHistory(getApplication())
        loadHistory()
    }

    fun navigateTo(screen: Screen) {
        val currentScreen = _uiState.value.currentScreen
        if (screen != currentScreen && currentScreen !is Screen.Player) {
            screenHistory.addLast(currentScreen)
        }
        _uiState.update { it.copy(currentScreen = screen) }
        when (screen) {
            is Screen.Home -> loadHomeFeed()
            is Screen.Favorites -> loadFavorites()
            is Screen.History -> loadHistory()
            is Screen.Search -> {
                if (_uiState.value.videos.isEmpty()) {
                    loadHomeFeed()
                }
            }
            is Screen.Player -> playVideo(screen.video)
            else -> {}
        }
    }

    fun navigateBack() {
        val previousScreen = if (screenHistory.isEmpty()) {
            Screen.Home
        } else {
            screenHistory.removeLast()
        }
        _uiState.update {
            it.copy(
                currentScreen = previousScreen,
                selectedVideo = null,
                playbackInfo = null,
                isResolvingStream = false,
                streamErrorMessage = null
            )
        }
        when (previousScreen) {
            is Screen.Home -> loadHomeFeed()
            is Screen.Favorites -> loadFavorites()
            is Screen.History -> loadHistory()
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
        val currentScreen = _uiState.value.currentScreen
        if (currentScreen !is Screen.Player) {
            screenHistory.addLast(currentScreen)
        }
        WatchHistoryManager.addVideo(getApplication(), video)
        loadHistory()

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
        navigateBack()
    }
}
