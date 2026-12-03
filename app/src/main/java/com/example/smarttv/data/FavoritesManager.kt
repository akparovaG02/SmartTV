package com.example.smarttv.data

import android.content.Context
import android.content.SharedPreferences
import com.example.smarttv.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject

object FavoritesManager {
    private const val PREF_NAME = "smart_tv_favorites"
    private const val KEY_FAVORITES = "favorites_list_v1"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun getFavorites(context: Context): List<VideoItem> {
        val rawJson = getPrefs(context).getString(KEY_FAVORITES, null) ?: return emptyList()
        return try {
            val jsonArray = JSONArray(rawJson)
            val list = mutableListOf<VideoItem>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val video = VideoItem(
                    source = obj.optString("source", ""),
                    title = obj.optString("title", ""),
                    channelName = obj.optString("channelName", ""),
                    thumbnailUrl = obj.optString("thumbnailUrl", ""),
                    embedUrl = obj.optString("embedUrl", ""),
                    pageUrl = obj.optString("pageUrl", ""),
                    durationMs = obj.optLong("durationMs", 0L)
                )
                list.add(video)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isFavorite(context: Context, video: VideoItem): Boolean {
        val key = video.stableKey()
        return getFavorites(context).any { it.stableKey() == key }
    }

    fun addFavorite(context: Context, video: VideoItem) {
        val list = getFavorites(context).toMutableList()
        if (list.none { it.stableKey() == video.stableKey() }) {
            list.add(0, video)
            saveList(context, list)
        }
    }

    fun removeFavorite(context: Context, video: VideoItem) {
        val list = getFavorites(context).toMutableList()
        list.removeAll { it.stableKey() == video.stableKey() }
        saveList(context, list)
    }

    fun toggleFavorite(context: Context, video: VideoItem): Boolean {
        return if (isFavorite(context, video)) {
            removeFavorite(context, video)
            false
        } else {
            addFavorite(context, video)
            true
        }
    }

    private fun saveList(context: Context, list: List<VideoItem>) {
        val jsonArray = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("source", item.source)
                put("title", item.title)
                put("channelName", item.channelName)
                put("thumbnailUrl", item.thumbnailUrl)
                put("embedUrl", item.embedUrl)
                put("pageUrl", item.pageUrl)
                put("durationMs", item.durationMs)
            }
            jsonArray.put(obj)
        }
        getPrefs(context).edit().putString(KEY_FAVORITES, jsonArray.toString()).apply()
    }
}
