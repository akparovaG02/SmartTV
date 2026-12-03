package com.example.smarttv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smarttv.ui.MainViewModel
import com.example.smarttv.ui.Screen
import com.example.smarttv.ui.components.SideNavigationRail
import com.example.smarttv.ui.screens.FavoritesScreen
import com.example.smarttv.ui.screens.HistoryScreen
import com.example.smarttv.ui.screens.HomeScreen
import com.example.smarttv.ui.screens.PlayerScreen
import com.example.smarttv.ui.screens.SearchScreen
import com.example.smarttv.ui.screens.SettingsScreen
import com.example.smarttv.ui.theme.SmartTVTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SmartTVTheme {
                Surface(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(10.dp),
                    color = Color(0xFF0F0F0F)
                ) {
                    MainAppContent()
                }
            }
        }
    }
}

@Composable
fun MainAppContent(viewModel: MainViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    BackHandler(enabled = uiState.currentScreen !is Screen.Home) {
        if (uiState.currentScreen is Screen.Player) {
            viewModel.closePlayer()
        } else {
            viewModel.navigateBack()
        }
    }

    if (uiState.currentScreen is Screen.Player && uiState.selectedVideo != null) {
        val selectedVideo = uiState.selectedVideo!!
        PlayerScreen(
            video = selectedVideo,
            playbackInfo = uiState.playbackInfo,
            isResolvingStream = uiState.isResolvingStream,
            streamErrorMessage = uiState.streamErrorMessage,
            isFavorite = uiState.isFavorite(selectedVideo),
            onToggleFavorite = { viewModel.toggleFavorite(selectedVideo) },
            onBack = { viewModel.closePlayer() }
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp)
                .background(Color(0xFF0F0F0F))
        ) {
            SideNavigationRail(
                currentScreen = uiState.currentScreen,
                onNavigate = { screen -> viewModel.navigateTo(screen) }
            )

            when (uiState.currentScreen) {
                is Screen.Home -> {
                    HomeScreen(
                        uiState = uiState,
                        onPlatformSelected = { platform -> viewModel.selectPlatformFilter(platform) },
                        onCategorySelected = { category -> viewModel.selectCategoryFilter(category) },
                        onVideoClick = { video -> viewModel.playVideo(video) },
                        onToggleFavorite = { video -> viewModel.toggleFavorite(video) },
                        modifier = Modifier.weight(1f)
                    )
                }
                is Screen.Search -> {
                    SearchScreen(
                        uiState = uiState,
                        onQueryChange = { query -> viewModel.updateSearchQuery(query) },
                        onSearch = { query -> viewModel.performSearch(query) },
                        onVideoClick = { video -> viewModel.playVideo(video) },
                        onToggleFavorite = { video -> viewModel.toggleFavorite(video) },
                        modifier = Modifier.weight(1f)
                    )
                }
                is Screen.Favorites -> {
                    FavoritesScreen(
                        uiState = uiState,
                        onVideoClick = { video -> viewModel.playVideo(video) },
                        onToggleFavorite = { video -> viewModel.toggleFavorite(video) },
                        modifier = Modifier.weight(1f)
                    )
                }
                is Screen.History -> {
                    HistoryScreen(
                        uiState = uiState,
                        onVideoClick = { video -> viewModel.playVideo(video) },
                        onToggleFavorite = { video -> viewModel.toggleFavorite(video) },
                        onClearHistory = { viewModel.clearHistory() },
                        modifier = Modifier.weight(1f)
                    )
                }
                is Screen.Settings -> {
                    SettingsScreen(
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    HomeScreen(
                        uiState = uiState,
                        onPlatformSelected = { platform -> viewModel.selectPlatformFilter(platform) },
                        onCategorySelected = { category -> viewModel.selectCategoryFilter(category) },
                        onVideoClick = { video -> viewModel.playVideo(video) },
                        onToggleFavorite = { video -> viewModel.toggleFavorite(video) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
