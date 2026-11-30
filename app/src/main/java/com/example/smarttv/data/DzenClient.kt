package com.example.smarttv.data

import android.net.Uri
import com.example.smarttv.model.VideoItem
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object DzenClient {
    private const val TIMEOUT_MS = 9000
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36"
    private val cookies = mutableMapOf<String, String>()

    fun search(query: String, limit: Int = 30): List<VideoItem> {
        val initial = "https://dzen.ru/api/web/v1/zen-search" +
                "?country_code=ru" +
                "&forced_request_type=long_video_search" +
                "&query=${Uri.encode(query)}" +
                "&clid=1400" +
                "&type_filter=video" +
                "&lang=ru"

        return try {
            val json = getJsonPage(initial)
            parseJsonItems(json, limit)
        } catch (_: Exception) {
            val fallbackUrl = "https://dzen.ru/search?query=${Uri.encode(query)}&type_filter=video"
            parseHtmlCards(getPage(fallbackUrl), limit)
        }
    }

    private fun parseJsonItems(response: JSONObject, limit: Int): List<VideoItem> {
        val feed = response.optJSONObject("feedData") ?: response
        val items = feed.optJSONArray("items") ?: return emptyList()
        val result = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()

        for (i in 0 until items.length()) {
            if (result.size >= limit) break
            val item = items.optJSONObject(i) ?: continue
            val video = item.optJSONObject("video")
            val link = item.optString("link", "")
            val id = extractVideoId(link)
            if (video == null || id.isEmpty() || !seen.add(id)) continue

            val page = "https://dzen.ru/video/watch/$id"
            val title = item.optString("title", "Видео Дзен")
            val thumbnail = parseThumbnail(item.optJSONObject("image"))
            val durationMs = video.optLong("duration") * 1000L
            val width = video.optInt("width", 0)
            val height = video.optInt("height", 0)

            result.add(
                VideoItem(
                    source = "ДЗЕН",
                    title = title,
                    channelName = item.optString("publisherName", ""),
                    thumbnailUrl = thumbnail,
                    embedUrl = page,
                    pageUrl = page,
                    durationMs = durationMs,
                    maxWidth = width,
                    maxHeight = height
                )
            )
        }
        return result
    }

    private fun extractVideoId(link: String): String {
        val marker = "/video/watch/"
        val start = link.indexOf(marker)
        if (start < 0) return ""
        val idStart = start + marker.length
        var idEnd = idStart
        while (idEnd < link.length && isIdChar(link[idEnd])) {
            idEnd++
        }
        return if (idEnd == idStart) "" else link.substring(idStart, idEnd)
    }

    private fun isIdChar(c: Char): Boolean =
        c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '-' || c == '_'

    private fun parseThumbnail(image: JSONObject?): String {
        if (image == null) return ""
        val direct = image.optString("url", "")
        if (direct.isNotEmpty()) return direct
        val template = image.optString("urlTemplate", "")
        val namespace = image.optString("namespace", "")
        if (template.isEmpty() || namespace.isEmpty()) return ""
        val size = image.optString("sizeName", "scale_1200")
        return template.replace("{namespace}", namespace).replace("{size}", size)
    }

    private fun parseHtmlCards(html: String, limit: Int): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()
        val marker = "https://dzen.ru/video/watch/"
        var cursor = 0

        while (result.size < limit) {
            val linkIndex = html.indexOf(marker, cursor)
            if (linkIndex < 0) break
            val idStart = linkIndex + marker.length
            var idEnd = idStart
            while (idEnd < html.length && isIdChar(html[idEnd])) idEnd++
            val id = html.substring(idStart, idEnd)
            cursor = idEnd
            if (id.isEmpty() || !seen.add(id)) continue

            val page = marker + id
            result.add(
                VideoItem(
                    source = "ДЗЕН",
                    title = "Видео Дзен",
                    thumbnailUrl = "",
                    embedUrl = page,
                    pageUrl = page
                )
            )
        }
        return result
    }

    fun getPage(address: String): String {
        for (attempt in 0 until 4) {
            val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*")
                setRequestProperty("User-Agent", USER_AGENT)
                val cookie = getCookieHeader()
                if (cookie.isNotEmpty()) setRequestProperty("Cookie", cookie)
            }
            try {
                val code = connection.responseCode
                rememberCookies(connection)
                if (code in 300..399) continue
                if (code !in 200..299) throw Exception("Дзен HTTP $code")
                return readText(connection.inputStream)
            } finally {
                connection.disconnect()
            }
        }
        throw Exception("Дзен: не удалось установить сессию")
    }

    private fun getJsonPage(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
            val cookie = getCookieHeader()
            if (cookie.isNotEmpty()) setRequestProperty("Cookie", cookie)
        }
        return try {
            val code = connection.responseCode
            rememberCookies(connection)
            if (code !in 200..299) throw Exception("Дзен HTTP $code")
            JSONObject(readText(connection.inputStream))
        } finally {
            connection.disconnect()
        }
    }

    @Synchronized
    private fun getCookieHeader(): String =
        cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    @Synchronized
    private fun rememberCookies(connection: HttpURLConnection) {
        val headers = connection.headerFields
        for ((key, values) in headers) {
            if (key != null && key.equals("set-cookie", ignoreCase = true)) {
                for (value in values) {
                    val semicolon = value.indexOf(';')
                    val pair = if (semicolon < 0) value else value.substring(0, semicolon)
                    val equals = pair.indexOf('=')
                    if (equals > 0) {
                        cookies[pair.substring(0, equals)] = pair.substring(equals + 1)
                    }
                }
            }
        }
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}
