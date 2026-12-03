package com.example.smarttv.data

import android.content.Context
import android.content.SharedPreferences
import com.example.smarttv.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

data class WatchProgress(
    val video: VideoItem,
    val positionMs: Long,
    val durationMs: Long,
    val lastUpdated: Long = System.currentTimeMillis()
) {
    val progressPercent: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

object WatchHistoryManager {
    private const val PREF_NAME = "smart_tv_watch_history"
    private const val KEY_HISTORY = "history_list_v1"
    private const val MAX_HISTORY_SIZE = 50

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun addVideo(context: Context, video: VideoItem) {
        val currentHistory = getHistory(context).toMutableList()
        currentHistory.removeAll { it.video.stableKey() == video.stableKey() }

        currentHistory.add(
            0,
            WatchProgress(
                video = video,
                positionMs = 0L,
                durationMs = video.durationMs,
                lastUpdated = System.currentTimeMillis()
            )
        )

        saveHistoryList(context, currentHistory)
    }

    fun saveProgress(context: Context, video: VideoItem, positionMs: Long, durationMs: Long) {
        if (positionMs <= 1000L) return
        val currentHistory = getHistory(context).toMutableList()
        currentHistory.removeAll { it.video.stableKey() == video.stableKey() }

        currentHistory.add(
            0,
            WatchProgress(
                video = video.copy(durationMs = if (durationMs > 0) durationMs else video.durationMs),
                positionMs = positionMs,
                durationMs = if (durationMs > 0) durationMs else video.durationMs,
                lastUpdated = System.currentTimeMillis()
            )
        )

        saveHistoryList(context, currentHistory)
    }

    fun getHistory(context: Context): List<WatchProgress> {
        val rawJson = getPrefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val jsonArray = JSONArray(rawJson)
            val list = mutableListOf<WatchProgress>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val video = VideoItem(
                    source = obj.optString("source", "HDREZKA"),
                    title = obj.optString("title", ""),
                    channelName = obj.optString("channelName", ""),
                    thumbnailUrl = obj.optString("thumbnailUrl", ""),
                    embedUrl = obj.optString("embedUrl", ""),
                    pageUrl = obj.optString("pageUrl", ""),
                    durationMs = obj.optLong("videoDurationMs", 0L)
                )
                list.add(
                    WatchProgress(
                        video = video,
                        positionMs = obj.optLong("positionMs", 0L),
                        durationMs = obj.optLong("durationMs", 0L),
                        lastUpdated = obj.optLong("lastUpdated", 0L)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getHistoryVideos(context: Context): List<VideoItem> {
        return getHistory(context).map { it.video }
    }

    fun removeFromHistory(context: Context, video: VideoItem) {
        val currentHistory = getHistory(context).toMutableList()
        currentHistory.removeAll { it.video.stableKey() == video.stableKey() }
        saveHistoryList(context, currentHistory)
    }

    fun clearHistory(context: Context) {
        getPrefs(context).edit().remove(KEY_HISTORY).apply()
    }

    private fun saveHistoryList(context: Context, history: List<WatchProgress>) {
        val jsonArray = JSONArray()
        for (item in history.take(MAX_HISTORY_SIZE)) {
            val obj = JSONObject().apply {
                put("source", item.video.source)
                put("title", item.video.title)
                put("channelName", item.video.channelName)
                put("thumbnailUrl", item.video.thumbnailUrl)
                put("embedUrl", item.video.embedUrl)
                put("pageUrl", item.video.pageUrl)
                put("videoDurationMs", item.video.durationMs)
                put("positionMs", item.positionMs)
                put("durationMs", item.durationMs)
                put("lastUpdated", item.lastUpdated)
            }
            jsonArray.put(obj)
        }

        getPrefs(context).edit().putString(KEY_HISTORY, jsonArray.toString()).apply()
    }
}
