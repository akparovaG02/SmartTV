package com.example.smarttv.data

import android.net.Uri
import com.example.smarttv.model.VideoItem
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

object OkClient {
    private const val TIMEOUT_MS = 10_000
    const val REFERER = "https://ok.ru/"
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36"

    fun search(query: String, limit: Int = 30): List<VideoItem> {
        return try {
            val address = "https://ok.ru/video/search?st.cmd=anonymVideo" +
                    "&st.ft=search&st.gsq=${Uri.encode(query)}&st.m=SEARCH"
            val html = get(address, REFERER)
            val props = parseSearchProps(html)
            parseSearchItems(props, limit)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSearchProps(html: String): JSONObject {
        val component = html.indexOf("<video-search-result")
        val tagEnd = if (component < 0) -1 else html.indexOf('>', component)
        if (component < 0 || tagEnd < 0) {
            throw Exception("OK: данные поиска не найдены")
        }
        val encoded = extractAttribute(html.substring(component, tagEnd + 1), "data-props")
            ?: throw Exception("OK: отсутствует data-props")

        return JSONObject(decodeHtml(encoded))
    }

    private fun parseSearchItems(props: JSONObject, limit: Int): List<VideoItem> {
        val videos = props.optJSONObject("videos") ?: return emptyList()
        val list = videos.optJSONArray("list") ?: return emptyList()
        val result = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()

        for (i in 0 until list.length()) {
            if (result.size >= limit) break
            val card = list.optJSONObject(i) ?: continue
            val movie = card.optJSONObject("movie") ?: continue
            if (movie.optBoolean("blocked")) continue

            val id = movie.optString("id")
            if (id.isEmpty() || !seen.add(id)) continue

            var title = decodeHtml(card.optString("name", movie.optString("title")))
            if (title.isEmpty()) title = "Видео OK"
            var thumbnail = decodeHtml(card.optString("imageUrl"))
            if (thumbnail.isEmpty()) {
                val thumbnails = movie.optJSONObject("thumbnail")
                if (thumbnails != null) {
                    thumbnail = decodeHtml(thumbnails.optString("big", thumbnails.optString("small")))
                }
            }

            val page = "https://ok.ru/video/$id"
            val embed = "https://ok.ru/videoembed/$id"
            val durationMs = maxOf(0L, movie.optLong("duration"))
            val width = maxOf(0, movie.optInt("width"))
            val height = maxOf(0, movie.optInt("height"))

            result.add(
                VideoItem(
                    source = "OK",
                    title = title,
                    channelName = card.optString("channelName", ""),
                    thumbnailUrl = thumbnail,
                    embedUrl = embed,
                    pageUrl = page,
                    durationMs = durationMs,
                    maxWidth = width,
                    maxHeight = height
                )
            )
        }
        return result
    }

    fun isOkUrl(url: String?): Boolean {
        if (url == null) return false
        val lower = url.lowercase()
        return lower.contains("://ok.ru/") || lower.contains("://www.ok.ru/") ||
                lower.contains("://m.ok.ru/") || lower.contains("://odnoklassniki.ru/")
    }

    fun loadPlayerData(url: String): PlayerData {
        val id = findVideoId(url)
        return try {
            val html = get("https://ok.ru/videoembed/$id", REFERER)
            parseDesktopPlayer(id, html)
        } catch (e: Exception) {
            val mobileHtml = get("https://m.ok.ru/video/$id", REFERER)
            parseMobilePlayer(id, mobileHtml)
        }
    }

    private fun parseDesktopPlayer(id: String, html: String): PlayerData {
        val player = playerOptions(html, id)
        if (player.optBoolean("isExternalPlayer")) {
            val external = httpUrl(player.optString("url"))
            if (external != null) return PlayerData(id, null, external, null)
        }
        val flashvars = player.optJSONObject("flashvars")
            ?: throw Exception("OK: не найдены flashvars")

        var metadata: JSONObject? = null
        val inline = flashvars.opt("metadata")
        if (inline is JSONObject) {
            metadata = inline
        } else if (inline != null) {
            val value = inline.toString()
            if (value.isNotEmpty() && value != "null") metadata = JSONObject(value)
        }

        if (metadata == null) {
            val metadataUrl = flashvars.optString("metadataUrl")
            if (metadataUrl.isEmpty()) throw Exception("OK: не найден metadataUrl")
            val decodedUrl = httpUrl(URLDecoder.decode(metadataUrl.replace("+", "%2B"), StandardCharsets.UTF_8.name()))
                ?: throw Exception("OK: неверный metadataUrl")
            val location = flashvars.optString("location")
            val body = if (location.isEmpty()) "" else "st.location=" + Uri.encode(location)
            metadata = JSONObject(post(decodedUrl, body, REFERER))
        }
        return PlayerData(id, metadata, null, null)
    }

    private fun parseMobilePlayer(id: String, html: String): PlayerData {
        val encoded = extractFirstAttribute(html, "data-video")
            ?: throw Exception("OK: не найден мобильный поток")
        val data = JSONObject(decodeHtml(encoded))
        val stream = httpUrl(data.optString("videoSrc"))
            ?: throw Exception("OK: мобильный видео поток пуст")
        return PlayerData(id, null, null, stream)
    }

    private fun findVideoId(url: String): String {
        val markers = arrayOf("/videoembed/", "/video/", "/web-api/video/moviePlayer/", "/live/", "st.mvId=")
        for (marker in markers) {
            val start = url.indexOf(marker)
            if (start < 0) continue
            val idStart = start + marker.length
            var idEnd = idStart
            while (idEnd < url.length && (url[idEnd] in '0'..'9' || url[idEnd] == '-')) {
                idEnd++
            }
            if (idEnd > idStart) return url.substring(idStart, idEnd)
        }
        throw Exception("OK: ID видео не найден")
    }

    private fun playerOptions(html: String, id: String): JSONObject {
        var cursor = 0
        while (cursor < html.length) {
            val at = html.indexOf("data-options=", cursor)
            if (at < 0) break
            val valueStart = at + "data-options=".length
            if (valueStart >= html.length) break
            val quote = html[valueStart]
            if (quote != '"' && quote != '\'') {
                cursor = valueStart + 1
                continue
            }
            val end = html.indexOf(quote, valueStart + 1)
            if (end < 0) break
            val decoded = decodeHtml(html.substring(valueStart + 1, end))
            if (decoded.contains(id)) {
                return JSONObject(decoded)
            }
            cursor = end + 1
        }
        throw Exception("OK: данные плеера не найдены")
    }

    private fun decodeHtml(value: String?): String {
        if (value.isNullOrEmpty() || !value.contains('&')) return value ?: ""
        return value.replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }

    private fun extractAttribute(tag: String, name: String): String? {
        val marker = "$name="
        val at = tag.indexOf(marker)
        if (at < 0) return null
        val start = at + marker.length
        if (start >= tag.length) return null
        val quote = tag[start]
        if (quote != '"' && quote != '\'') return null
        val end = tag.indexOf(quote, start + 1)
        return if (end < 0) null else tag.substring(start + 1, end)
    }

    private fun extractFirstAttribute(html: String, name: String): String? {
        val marker = html.indexOf("$name=")
        if (marker < 0) return null
        val tagStart = html.lastIndexOf('<', marker)
        val tagEnd = html.indexOf('>', marker)
        if (tagStart < 0 || tagEnd < 0) return null
        return extractAttribute(html.substring(tagStart, tagEnd + 1), name)
    }

    private fun httpUrl(value: String?): String? {
        if (value.isNullOrEmpty()) return null
        if (value.startsWith("//")) return "https:$value"
        return if (value.startsWith("http://") || value.startsWith("https://")) value else null
    }

    private fun get(address: String, referer: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", referer)
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("OK HTTP $code")
            readText(connection.inputStream)
        } finally {
            connection.disconnect()
        }
    }

    private fun post(address: String, body: String, referer: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", referer)
        }
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        connection.setFixedLengthStreamingMode(bytes.size)
        return try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("OK HTTP $code")
            readText(connection.inputStream)
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    data class PlayerData(
        val id: String,
        val metadata: JSONObject?,
        val externalUrl: String?,
        val mobileUrl: String?
    )
}
