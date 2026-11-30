package com.example.smarttv.model

import java.util.Locale

data class VideoItem(
    val source: String,             // e.g. "VK VIDEO", "RUTUBE", "ДЗЕН", "OK", "PEERTUBE"
    val title: String,
    val channelName: String = "",
    val thumbnailUrl: String = "",
    val embedUrl: String = "",
    val pageUrl: String = "",
    val durationMs: Long = 0L,
    val maxWidth: Int = 0,
    val maxHeight: Int = 0
) {
    fun formattedDuration(): String {
        if (durationMs <= 0) return ""
        val totalSeconds = durationMs / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
        }
    }

    val playUrl: String
        get() = pageUrl.ifEmpty { embedUrl }

    fun stableKey(): String = playUrl.ifEmpty { title }
}
