package com.example.smarttv.data

import android.net.Uri
import com.example.smarttv.model.VideoItem
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object RutubeClient {
    private const val TIMEOUT_MS = 8000
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 11; SmartTV) AppleWebKit/537.36"

    fun search(query: String, limit: Int = 30): List<VideoItem> {
        val url = "https://rutube.ru/api/search/video/?query=${Uri.encode(query)}&page=1&limit=$limit"
        val json = getJson(url)
        val items = json.optJSONArray("results") ?: return emptyList()

        val result = mutableListOf<VideoItem>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isEmpty()) continue

            val title = item.optString("title", "Без названия")
            val thumbnail = item.optString("thumbnail_url", "")
            val pageUrl = item.optString("video_url", "https://rutube.ru/video/$id/")
            val embedUrl = item.optString("embed_url", "https://rutube.ru/play/embed/$id")
            val durationSec = item.optInt("duration", 0)
            val author = item.optJSONObject("author")
            val channelName = author?.optString("name", "") ?: ""

            result.add(
                VideoItem(
                    source = "RUTUBE",
                    title = title,
                    channelName = channelName,
                    thumbnailUrl = thumbnail,
                    embedUrl = embedUrl,
                    pageUrl = pageUrl,
                    durationMs = durationSec * 1000L
                )
            )
        }
        return result
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("RUTUBE HTTP $code")
            JSONObject(readText(connection.inputStream))
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}
