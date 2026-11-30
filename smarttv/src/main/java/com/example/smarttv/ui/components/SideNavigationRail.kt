package com.example.smarttv.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smarttv.ui.Screen

@Composable
fun SideNavigationRail(
    currentScreen: Screen,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(if (isExpanded) 200.dp else 72.dp)
            .background(Color(0xFF0F0F0F))
            .padding(vertical = 24.dp, horizontal = 12.dp)
            .onFocusChanged { focusState ->
                isExpanded = focusState.hasFocus
            }
            .animateContentSize(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Top
    ) {
        // App Logo
        Row(
            modifier = Modifier
                .padding(start = 8.dp, bottom = 32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(Color(0xFFE50914), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "TV",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
            if (isExpanded) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "SmartTV",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }
        }

        NavItem(
            icon = Icons.Default.Home,
            label = "Главная",
            isSelected = currentScreen is Screen.Home,
            isExpanded = isExpanded,
            onClick = { onNavigate(Screen.Home) }
        )

        Spacer(modifier = Modifier.height(12.dp))

        NavItem(
            icon = Icons.Default.Search,
            label = "Поиск",
            isSelected = currentScreen is Screen.Search,
            isExpanded = isExpanded,
            onClick = { onNavigate(Screen.Search) }
        )

        Spacer(modifier = Modifier.height(12.dp))

        NavItem(
            icon = Icons.Default.Whatshot,
            label = "В тренде",
            isSelected = currentScreen is Screen.Trending,
            isExpanded = isExpanded,
            onClick = { onNavigate(Screen.Trending) }
        )

        Spacer(modifier = Modifier.height(12.dp))

        NavItem(
            icon = Icons.Default.Category,
            label = "Категории",
            isSelected = currentScreen is Screen.Categories,
            isExpanded = isExpanded,
            onClick = { onNavigate(Screen.Categories) }
        )

        Spacer(modifier = Modifier.weight(1f))

        NavItem(
            icon = Icons.Default.Settings,
            label = "Настройки",
            isSelected = currentScreen is Screen.Settings,
            isExpanded = isExpanded,
            onClick = { onNavigate(Screen.Settings) }
        )
    }
}

@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    isExpanded: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        label = "nav_item_scale"
    )

    val backgroundColor = when {
        isFocused -> Color(0xFF272727)
        isSelected -> Color(0xFF383838)
        else -> Color.Transparent
    }

    val iconColor = when {
        isFocused || isSelected -> Color.White
        else -> Color(0xFFAAAAAA)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .scale(scale)
            .background(backgroundColor, RoundedCornerShape(24.dp))
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(24.dp)
            )
            .focusable()
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(24.dp)
        )
        if (isExpanded) {
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = label,
                color = iconColor,
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Normal,
                fontSize = 15.sp,
                maxLines = 1
            )
        }
    }
}
