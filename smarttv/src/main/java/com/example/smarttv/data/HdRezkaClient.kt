package com.example.smarttv.data

import android.net.Uri
import android.util.Base64
import com.example.smarttv.model.VideoItem
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object HdRezkaClient {
    private const val MIRROR = "https://hdrzk.org"
    private const val TIMEOUT_MS = 10_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36"

    fun search(query: String, limit: Int = 20): List<VideoItem> {
        return try {
            val address = "$MIRROR/engine/ajax/search.php"
            val body = "q=" + Uri.encode(query)
            val html = postText(address, body, MIRROR)
            parseSearchResults(html, limit)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSearchResults(html: String, limit: Int): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        val marker = "<a href=\""
        var cursor = 0

        while (result.size < limit) {
            val linkIdx = html.indexOf(marker, cursor)
            if (linkIdx < 0) break
            val linkStart = linkIdx + marker.length
            val linkEnd = html.indexOf("\"", linkStart)
            if (linkEnd < 0) break
            val pageUrl = html.substring(linkStart, linkEnd)
            cursor = linkEnd

            val titleStart = html.indexOf("<span class=\"entitle\">", cursor)
            var title = "Фильм / Сериал"
            if (titleStart in 0 until cursor + 300) {
                val titleEnd = html.indexOf("</span>", titleStart)
                if (titleEnd > titleStart) {
                    title = stripTags(html.substring(titleStart + 22, titleEnd)).trim()
                }
            }

            val imgStart = html.indexOf("src=\"", cursor)
            var posterUrl = ""
            if (imgStart in 0 until cursor + 300) {
                val imgEnd = html.indexOf("\"", imgStart + 5)
                if (imgEnd > imgStart) posterUrl = html.substring(imgStart + 5, imgEnd)
            }

            if (pageUrl.startsWith("http")) {
                result.add(
                    VideoItem(
                        source = "HDREZKA",
                        title = title.ifEmpty { "HDRezka Релиз" },
                        channelName = "HDRezka Cinema",
                        thumbnailUrl = posterUrl,
                        embedUrl = pageUrl,
                        pageUrl = pageUrl
                    )
                )
            }
        }
        return result
    }

    fun resolveStream(pageUrl: String): String {
        return try {
            val pageHtml = getText(pageUrl, MIRROR)
            val id = extractValue(pageHtml, "data-id=\"", "\"")
            if (id.isEmpty()) return pageUrl

            val address = "$MIRROR/engine/ajax/get_cdn_series/?t=" + System.currentTimeMillis()
            val body = "id=$id&translator_id=1&action=get_stream"
            val jsonText = postText(address, body, pageUrl)
            val json = JSONObject(jsonText)
            val rawUrl = json.optString("url", "")
            if (rawUrl.isEmpty()) return pageUrl

            val decodedStreams = decodeStreamTrash(rawUrl)
            parseBestStreamUrl(decodedStreams)
        } catch (_: Exception) {
            pageUrl
        }
    }

    private fun decodeStreamTrash(trash: String): String {
        var str = trash
        if (str.startsWith("#h")) {
            str = str.substring(2)
        }
        val garbage = arrayOf("//_//", "$$", "~~", "@@", "!!", "##")
        for (g in garbage) {
            str = str.replace(g, "")
        }
        return try {
            val bytes = Base64.decode(str, Base64.DEFAULT)
            String(bytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            str
        }
    }

    private fun parseBestStreamUrl(decoded: String): String {
        // format: [1080p]https://...m3u8 or [720p]https://...m3u8
        val parts = decoded.split(",")
        var bestUrl = ""
        var highestRes = 0

        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.contains(".m3u8")) {
                val urlStart = trimmed.indexOf("http")
                if (urlStart >= 0) {
                    val url = trimmed.substring(urlStart)
                    val res = when {
                        trimmed.contains("1080p") -> 1080
                        trimmed.contains("720p") -> 720
                        trimmed.contains("480p") -> 480
                        trimmed.contains("360p") -> 360
                        else -> 240
                    }
                    if (res > highestRes) {
                        highestRes = res
                        bestUrl = url
                    }
                }
            }
        }
        return bestUrl.ifEmpty { decoded }
    }

    private fun extractValue(text: String, before: String, after: String): String {
        val start = text.indexOf(before)
        if (start < 0) return ""
        val valueStart = start + before.length
        val end = text.indexOf(after, valueStart)
        return if (end < 0) "" else text.substring(valueStart, end)
    }

    private fun stripTags(value: String): String {
        return value.replace(Regex("<[^>]*>"), "")
    }

    private fun getText(address: String, referer: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", referer)
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("HTTP $code")
            readText(connection.inputStream)
        } finally {
            connection.disconnect()
        }
    }

    private fun postText(address: String, body: String, referer: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", referer)
            setRequestProperty("X-Requested-With", "XMLHttpRequest")
        }
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        connection.setFixedLengthStreamingMode(bytes.size)
        return try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("HTTP $code")
            readText(connection.inputStream)
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}
