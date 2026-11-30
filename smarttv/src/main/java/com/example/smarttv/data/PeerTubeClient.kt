package com.example.smarttv.data

import android.net.Uri
import com.example.smarttv.model.VideoItem
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object PeerTubeClient {
    private const val SEPIA_SEARCH = "https://sepiasearch.org/api/v1/search/videos"
    private const val TIMEOUT_MS = 8000
    private const val USER_AGENT = "SmartTV PeerTube"

    fun search(query: String, limit: Int = 30): List<VideoItem> {
        return try {
            val address = "$SEPIA_SEARCH?search=${Uri.encode(query)}&count=$limit&start=0&nsfw=false"
            val json = getJson(address)
            val data = json.optJSONArray("data") ?: return emptyList()

            val result = mutableListOf<VideoItem>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val name = item.optString("name", "PeerTube Video")
                val url = item.optString("url", "")
                val uuid = item.optString("uuid", "")
                val thumbnail = item.optString("thumbnailUrl", "")
                val durationSec = item.optInt("duration", 0)
                val channel = item.optJSONObject("channel")
                val channelName = channel?.optString("displayName", "") ?: ""

                if (url.isEmpty()) continue

                val apiUrl = if (uuid.isNotEmpty()) {
                    val uri = Uri.parse(url)
                    val origin = "https://" + uri.host
                    "$origin/api/v1/videos/$uuid"
                } else url

                result.add(
                    VideoItem(
                        source = "PEERTUBE",
                        title = name,
                        channelName = channelName,
                        thumbnailUrl = thumbnail,
                        embedUrl = apiUrl,
                        pageUrl = url,
                        durationMs = durationSec * 1000L
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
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
            if (code !in 200..299) throw Exception("PeerTube HTTP $code")
            JSONObject(readText(connection.inputStream))
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}
