package com.example.smarttv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smarttv.ui.MainViewModel
import com.example.smarttv.ui.Screen
import com.example.smarttv.ui.components.SideNavigationRail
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
                    modifier = Modifier.fillMaxSize(),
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

    if (uiState.currentScreen is Screen.Player && uiState.selectedVideo != null) {
        PlayerScreen(
            video = uiState.selectedVideo!!,
            playbackInfo = uiState.playbackInfo,
            isResolvingStream = uiState.isResolvingStream,
            streamErrorMessage = uiState.streamErrorMessage,
            onBack = { viewModel.closePlayer() }
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F0F0F))
        ) {
            SideNavigationRail(
                currentScreen = uiState.currentScreen,
                onNavigate = { screen -> viewModel.navigateTo(screen) }
            )

            when (uiState.currentScreen) {
                is Screen.Home, is Screen.Trending, is Screen.Categories -> {
                    HomeScreen(
                        uiState = uiState,
                        onPlatformSelected = { platform -> viewModel.selectPlatformFilter(platform) },
                        onCategorySelected = { category -> viewModel.selectCategoryFilter(category) },
                        onVideoClick = { video -> viewModel.playVideo(video) },
                        modifier = Modifier.weight(1f)
                    )
                }
                is Screen.Search -> {
                    SearchScreen(
                        uiState = uiState,
                        onQueryChange = { query -> viewModel.updateSearchQuery(query) },
                        onSearch = { query -> viewModel.performSearch(query) },
                        onVideoClick = { video -> viewModel.playVideo(video) },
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
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
