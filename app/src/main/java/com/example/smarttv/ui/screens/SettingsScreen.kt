package com.example.smarttv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smarttv.ui.components.CategoryChip

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier
) {
    var selectedQuality by remember { mutableStateOf("Авто (Макс)") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Text(
                text = "Настройки приложения SmartTV",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E1E), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Text(
                    text = "Качество видео по умолчанию",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Выберите максимальное разрешение при просмотре на ТВ",
                    color = Color(0xFFAAAAAA),
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Авто (Макс)", "1080p FHD", "720p HD", "480p SD").forEach { quality ->
                        CategoryChip(
                            text = quality,
                            isSelected = selectedQuality == quality,
                            onClick = { selectedQuality = quality }
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E1E), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Text(
                    text = "Поддерживаемые видеоплатформы",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• VK Video (анонимный доступ, HLS/DASH/MP4)\n" +
                            "• RUTUBE (официальный API поиска и балансировщик)\n" +
                            "• Дзен Видео (поиск и прямые потоки)\n" +
                            "• OK.ru Видео (поиск и HLS/мобильный поток)\n" +
                            "• PeerTube (децентрализованная видеосеть Sepia/PeerSeek)",
                    color = Color(0xFFCCCCCC),
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E1E), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "О приложении",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "SmartTV Multiplatform Video Hub v1.0\nОптимизировано для управления пультом Android TV и касаниями на телефоне.",
                    color = Color(0xFFAAAAAA),
                    fontSize = 14.sp
                )
            }
        }
    }
}
